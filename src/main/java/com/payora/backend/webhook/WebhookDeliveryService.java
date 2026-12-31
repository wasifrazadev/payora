package com.payora.backend.webhook;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PreDestroy;

@Service
public class WebhookDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryService.class);

    private record ClaimedEvent(Long id, String eventId, Long merchantId, String type, String payload, int attempt) {}

    private final WebhookEventRepository events;
    private final WebhookEndpointRepository endpoints;
    private final SecretCipher cipher;
    private final WebhookHttpClient http;
    private final WebhookProperties props;
    private final TransactionTemplate tx;
    private final ExecutorService workers;

    public WebhookDeliveryService(WebhookEventRepository events, WebhookEndpointRepository endpoints,
                                  SecretCipher cipher, WebhookHttpClient http, WebhookProperties props,
                                  PlatformTransactionManager transactionManager) {
        this.events = events;
        this.endpoints = endpoints;
        this.cipher = cipher;
        this.http = http;
        this.props = props;
        this.tx = new TransactionTemplate(transactionManager);
        this.workers = Executors.newFixedThreadPool(props.deliveryThreads(), task -> {
            Thread thread = new Thread(task, "webhook-delivery");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** One round of the worker: claim the due events, deliver them in parallel, record the results. */
    public int deliverDue() {
        // Short transaction: lock, count the attempt, push the event behind a lease, commit.
        // The slow part (the HTTP call) then runs without any lock or transaction.
        List<ClaimedEvent> claimed = tx.execute(status -> claimDue());
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        List<Callable<Void>> tasks = new ArrayList<>();
        for (ClaimedEvent event : claimed) {
            tasks.add(() -> {
                process(event);
                return null;
            });
        }
        try {
            workers.invokeAll(tasks);              // waits until every delivery has finished
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return claimed.size();
    }

    private List<ClaimedEvent> claimDue() {
        Instant now = Instant.now();
        Duration lease = Duration.ofSeconds(props.leaseSeconds());
        List<ClaimedEvent> claimed = new ArrayList<>();
        for (WebhookEvent event : events.lockDue(now, props.batchSize())) {
            event.claim(now, lease);
            claimed.add(new ClaimedEvent(event.getId(), event.getEventId(), event.getMerchantId(),
                    event.getType(), event.getPayload(), event.getAttempts()));
        }
        return claimed;
    }

    private void process(ClaimedEvent event) {
        WebhookHttpClient.DeliveryResult result;
        try {
            result = send(event);
        } catch (RuntimeException e) {
            // e.g. a secret that cannot be decrypted: one bad event must never stop the batch
            log.error("Could not prepare webhook {}", event.eventId(), e);
            result = new WebhookHttpClient.DeliveryResult(null, "Could not prepare the webhook request");
        }
        try {
            record(event, result);
        } catch (RuntimeException e) {
            // The event keeps its lease and comes back when the lease runs out
            log.error("Could not record the result of webhook {}", event.eventId(), e);
        }
    }

    private WebhookHttpClient.DeliveryResult send(ClaimedEvent event) {
        WebhookEndpoint endpoint = endpoints.findByMerchantId(event.merchantId()).orElse(null);
        if (endpoint == null || !endpoint.isEnabled()) {
            return new WebhookHttpClient.DeliveryResult(null, "The merchant has no enabled webhook endpoint");
        }
        String secret = cipher.decrypt(endpoint.getSecretEncrypted(), WebhookEndpoint.aad(endpoint.getMerchantId()));
        long timestamp = Instant.now().getEpochSecond();    // fresh on every attempt, so a retry is not a replay

        return http.post(endpoint.getUrl(), Map.of(
                WebhookSigner.HEADER, WebhookSigner.header(secret, timestamp, event.payload()),
                "Payora-Event-Id", event.eventId(),
                "Payora-Event-Type", event.type()), event.payload());
    }

    private void record(ClaimedEvent claimed, WebhookHttpClient.DeliveryResult result) {
        tx.executeWithoutResult(status -> {
            WebhookEvent event = events.findByIdForUpdate(claimed.id()).orElseThrow();
            // The lease ran out and someone else took the event again, or the merchant pressed "send again":
            // this result is stale and must not overwrite the newer state.
            if (event.getStatus() != WebhookEventStatus.PENDING || event.getAttempts() != claimed.attempt()) {
                return;
            }
            Instant now = Instant.now();
            if (result.delivered()) {
                event.markDelivered(result.statusCode(), now);
            } else if (claimed.attempt() >= props.maxAttempts()) {
                event.markFailed(result.statusCode(), errorText(result));
            } else {
                Duration delay = props.retryDelays().get(claimed.attempt() - 1);
                event.markAttemptFailed(result.statusCode(), errorText(result), now.plus(delay));
            }
        });
    }

    private String errorText(WebhookHttpClient.DeliveryResult result) {
        if (result.error() != null) {
            return result.error();
        }
        int code = result.statusCode();
        return (code >= 300 && code < 400)
                ? "Your server answered with HTTP " + code + " (redirects are not followed)"
                : "Your server answered with HTTP " + code;
    }

    @PreDestroy
    void shutdown() {
        workers.shutdownNow();
    }
}