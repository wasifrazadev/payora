package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.TestWebhookServer;
import com.payora.backend.webhook.dto.ConfigureWebhookRequest;
import com.payora.backend.webhook.dto.WebhookEventDto;

@TestPropertySource(properties = "app.webhook.allow-local-targets=false")
class WebhookSsrfIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private SecretCipher cipher;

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

    @Test
    void configuring_aWebhookThatPointsInsideTheNetwork_isRefused() {
        TestUser owner = newUser();
        registerMerchant(owner);

        for (String url : List.of(server.url("/hook"), "https://127.0.0.1/hook", "https://localhost/hook",
                "https://10.0.0.5/hook", "https://169.254.169.254/latest/meta-data")) {
            assertError(ErrorCode.INVALID_WEBHOOK_URL, () -> webhookEndpointService.configure(owner.id(),
                    new ConfigureWebhookRequest(url, true, PIN)));
        }
    }

    /** Even when a row is written straight into the database, the delivery itself still refuses local targets. */
    @Test
    void delivery_refusesToCallLoopback_whetherTheHostIsAnAddressOrAName() {
        for (String host : List.of("127.0.0.1", "localhost")) {
            TestUser owner = newUser();
            registerMerchant(owner);
            Long merchantId = merchantIdOf(owner);
            String secret = WebhookSigner.generateSecret();
            jdbc.update("""
                    INSERT INTO webhook_endpoints (merchant_id, url, secret_encrypted, secret_last4, enabled)
                    VALUES (?, ?, ?, ?, TRUE)""",
                    merchantId, "http://" + host + ":" + server.port() + "/hook",
                    cipher.encrypt(secret, WebhookEndpoint.aad(merchantId)), WebhookSigner.last4(secret));
            TestUser customer = newUser();
            topUp(customer, "200");
            pay(customer, createPayment(owner, "100").reference());

            webhookDeliveryService.deliverDue();

            WebhookEventDto event = webhookEventService.get(owner.id(), latestEventId(owner));
            assertThat(event.attempts()).isEqualTo(1);
            assertThat(event.lastStatusCode()).isNull();
            assertThat(event.lastError()).contains("blocked network address");
            assertThat(server.requests()).isEmpty();                         // nothing reached the server
        }
    }
}