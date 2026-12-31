package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;
import com.payora.backend.support.TestWebhookServer;
import com.payora.backend.webhook.dto.ConfigureWebhookRequest;
import com.payora.backend.webhook.dto.WebhookEndpointDto;
import com.payora.backend.webhook.dto.WebhookEventDto;

class WebhookDeliveryIntegrationTest extends AbstractIntegrationTest {

    private TestWebhookServer server;

    @BeforeEach
    void setUp() {
        server = new TestWebhookServer();
        clearWebhookEvents();
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private record Setup(TestUser owner, TestUser customer, String secret) {}

    private Setup merchantWithWebhook() {
        TestUser owner = newUser();
        registerMerchant(owner);
        String secret = configureWebhook(owner, server.url("/hook"));
        TestUser customer = newUser();
        topUp(customer, "1000");
        return new Setup(owner, customer, secret);
    }

    @Test
    void aPayment_isDeliveredToTheMerchant_withAValidSignature() {
        Setup s = merchantWithWebhook();
        PaymentDto payment = createPayment(s.owner(), "300");

        pay(s.customer(), payment.reference());

        assertThat(eventCount(s.owner(), "payment.succeeded")).isEqualTo(1);   // written with the payment itself
        assertThat(server.requests()).isEmpty();                                // nothing is sent before the worker runs

        webhookDeliveryService.deliverDue();

        TestWebhookServer.Received request = server.onlyRequest();
        String body = request.body();
        String type = JsonPath.read(body, "$.type");
        String reference = JsonPath.read(body, "$.data.reference");
        String amount = JsonPath.read(body, "$.data.amount");
        String eventId = JsonPath.read(body, "$.id");

        assertThat(request.path()).isEqualTo("/hook");
        assertThat(request.header("content-type")).startsWith("application/json");
        assertThat(request.header("payora-event-type")).isEqualTo("payment.succeeded");
        assertThat(request.header("payora-event-id")).isEqualTo(eventId);
        assertThat(type).isEqualTo("payment.succeeded");
        assertThat(reference).isEqualTo(payment.reference());
        assertThat(amount).isEqualTo("300.00");

        // what the merchant does on its own side
        long now = Instant.now().getEpochSecond();
        String signature = request.header("payora-signature");
        assertThat(WebhookSigner.verify(s.secret(), signature, body, 300, now)).isTrue();
        assertThat(WebhookSigner.verify(s.secret(), signature, body + " ", 300, now)).isFalse();      // changed body
        assertThat(WebhookSigner.verify("whsec_wrong", signature, body, 300, now)).isFalse();         // wrong secret

        assertThat(scalar("SELECT count(*) FROM webhook_events WHERE status = 'DELIVERED' AND attempts = 1"))
                .isEqualTo(1);
    }

    @Test
    void refunds_andExpiredPayments_produceTheirOwnEvents() {
        Setup s = merchantWithWebhook();
        PaymentDto paid = paidPayment(s.owner(), s.customer(), "300");
        refund(s.owner(), paid.reference(), "100");
        PaymentDto stale = createPayment(s.owner(), "50");
        jdbc.update("UPDATE payment_requests SET expires_at = now() - interval '1 minute' WHERE reference = ?",
                stale.reference());

        assertThat(paymentRequestService.expireStale()).isEqualTo(1);
        assertThat(paymentRequestService.expireStale()).isZero();            // an expired payment is not expired twice

        webhookDeliveryService.deliverDue();

        List<String> types = server.requests().stream()
                .map(r -> JsonPath.<String>read(r.body(), "$.type")).toList();
        assertThat(types).containsExactlyInAnyOrder("payment.succeeded", "refund.created", "payment.expired");

        String refundBody = server.requests().stream()
                .filter(r -> "refund.created".equals(r.header("payora-event-type"))).findFirst().orElseThrow().body();
        String paymentReference = JsonPath.read(refundBody, "$.data.paymentReference");
        String paymentStatus = JsonPath.read(refundBody, "$.data.paymentStatus");
        String refunded = JsonPath.read(refundBody, "$.data.paymentRefundedAmount");
        assertThat(paymentReference).isEqualTo(paid.reference());
        assertThat(paymentStatus).isEqualTo("PARTIALLY_REFUNDED");
        assertThat(refunded).isEqualTo("100.00");
    }

    @Test
    void noEventIsWritten_withoutAnEnabledWebhook() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "500");

        pay(customer, createPayment(owner, "100").reference());
        assertThat(scalar("SELECT count(*) FROM webhook_events WHERE merchant_id = ?", merchantIdOf(owner))).isZero();

        webhookEndpointService.configure(owner.id(), new ConfigureWebhookRequest(server.url("/hook"), false, PIN));
        pay(customer, createPayment(owner, "100").reference());                 // configured, but switched off
        assertThat(scalar("SELECT count(*) FROM webhook_events WHERE merchant_id = ?", merchantIdOf(owner))).isZero();

        webhookEndpointService.configure(owner.id(), new ConfigureWebhookRequest(server.url("/hook"), true, PIN));
        pay(customer, createPayment(owner, "100").reference());
        assertThat(eventCount(owner, "payment.succeeded")).isEqualTo(1);
    }

    @Test
    void aPaymentThatFails_leavesNoEventBehind() {
        Setup s = merchantWithWebhook();
        TestUser poor = newUser();
        topUp(poor, "50");
        PaymentDto payment = createPayment(s.owner(), "300");

        assertError(ErrorCode.INSUFFICIENT_BALANCE, () -> pay(poor, payment.reference()));

        assertThat(eventCount(s.owner(), "payment.succeeded")).isZero();       // the event shares the payment's fate
    }

    @Test
    void aFailingEndpoint_isRetried_thenMarkedFailed_andCanBeSentAgain() {
        Setup s = merchantWithWebhook();
        server.respondWith(500);
        pay(s.customer(), createPayment(s.owner(), "100").reference());
        String eventId = latestEventId(s.owner());

        for (int round = 0; round < 5; round++) {
            webhookDeliveryService.deliverDue();                                // the test profile allows 3 attempts
        }

        WebhookEventDto failed = webhookEventService.get(s.owner().id(), eventId);
        assertThat(failed.status()).isEqualTo(WebhookEventStatus.FAILED);
        assertThat(failed.attempts()).isEqualTo(3);
        assertThat(failed.lastStatusCode()).isEqualTo(500);
        assertThat(failed.lastError()).contains("500");
        assertThat(server.requests()).hasSize(3);                               // no attempts after FAILED

        server.respondWith(200);
        webhookEventService.resend(s.owner().id(), eventId);
        webhookDeliveryService.deliverDue();

        assertThat(webhookEventService.get(s.owner().id(), eventId).status()).isEqualTo(WebhookEventStatus.DELIVERED);
        assertThat(server.requests()).hasSize(4);
    }

    @Test
    void redirectsAreNotFollowed() {
        Setup s = merchantWithWebhook();
        try (TestWebhookServer internal = new TestWebhookServer()) {
            server.redirectTo(internal.url("/secret"));
            pay(s.customer(), createPayment(s.owner(), "100").reference());

            webhookDeliveryService.deliverDue();

            assertThat(internal.requests()).isEmpty();
            WebhookEventDto event = webhookEventService.get(s.owner().id(), latestEventId(s.owner()));
            assertThat(event.lastStatusCode()).isEqualTo(302);
            assertThat(event.lastError()).contains("redirects are not followed");
        }
    }

    @Test
    void aServerThatAnswersTooSlowly_countsAsAFailedAttempt() {
        Setup s = merchantWithWebhook();
        server.respondAfter(Duration.ofSeconds(4));                             // the test timeout is 2 seconds
        pay(s.customer(), createPayment(s.owner(), "100").reference());

        webhookDeliveryService.deliverDue();

        WebhookEventDto event = webhookEventService.get(s.owner().id(), latestEventId(s.owner()));
        assertThat(event.status()).isEqualTo(WebhookEventStatus.PENDING);
        assertThat(event.lastStatusCode()).isNull();
        assertThat(event.lastError()).contains("too long");
    }

    @Test
    void twoWorkersAtTheSameTime_deliverEveryEventExactlyOnce() {
        Setup s = merchantWithWebhook();
        for (int i = 0; i < 12; i++) {
            pay(s.customer(), createPayment(s.owner(), "10").reference());
        }

        List<Callable<String>> workers = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            workers.add(() -> String.valueOf(webhookDeliveryService.deliverDue()));
        }
        var results = Concurrent.runTogether(workers);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(server.requests()).hasSize(12);
        assertThat(server.requests().stream().map(r -> r.header("payora-event-id")).distinct().count()).isEqualTo(12);
        assertThat(scalar("SELECT count(*) FROM webhook_events WHERE status = 'DELIVERED' AND attempts = 1"))
                .isEqualTo(12);
    }

    @Test
    void aTestEvent_isDeliveredAndSigned() {
        Setup s = merchantWithWebhook();

        WebhookEventDto queued = webhookEventService.sendTest(s.owner().id());
        webhookDeliveryService.deliverDue();

        TestWebhookServer.Received request = server.onlyRequest();
        assertThat(request.header("payora-event-id")).isEqualTo(queued.eventId());
        assertThat(request.header("payora-event-type")).isEqualTo("webhook.test");
        assertThat(WebhookSigner.verify(s.secret(), request.header("payora-signature"), request.body(), 300,
                Instant.now().getEpochSecond())).isTrue();
    }

    @Test
    void secrets_areStoredEncrypted_shownOnce_andRotationInvalidatesTheOldOne() {
        TestUser owner = newUser();
        registerMerchant(owner);

        WebhookEndpointDto created = webhookEndpointService.configure(owner.id(),
                new ConfigureWebhookRequest(server.url("/hook"), true, PIN));
        String secret = created.signingSecret();

        assertThat(secret).startsWith("whsec_");
        assertThat(scalar("SELECT count(*) FROM webhook_endpoints WHERE secret_encrypted LIKE ?",
                "%" + secret + "%")).isZero();
        assertThat(webhookEndpointService.get(owner.id()).signingSecret()).isNull();
        assertThat(webhookEndpointService.get(owner.id()).secretHint()).isEqualTo("whsec_..." + WebhookSigner.last4(secret));

        WebhookEndpointDto rotated = webhookEndpointService.rotateSecret(owner.id(), PIN);

        assertThat(rotated.signingSecret()).isNotEqualTo(secret);
        String header = WebhookSigner.header(rotated.signingSecret(), 1_700_000_000L, "{}");
        assertThat(WebhookSigner.verify(secret, header, "{}", 300, 1_700_000_000L)).isFalse();
    }

    @Test
    void anotherMerchantCannotSeeOrResendMyEvents() {
        Setup s = merchantWithWebhook();
        TestUser other = newUser();
        registerMerchant(other);
        pay(s.customer(), createPayment(s.owner(), "100").reference());
        String eventId = latestEventId(s.owner());

        assertError(ErrorCode.WEBHOOK_EVENT_NOT_FOUND, () -> webhookEventService.get(other.id(), eventId));
        assertError(ErrorCode.WEBHOOK_EVENT_NOT_FOUND, () -> webhookEventService.resend(other.id(), eventId));
    }
}