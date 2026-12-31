package com.payora.backend.webhook;

import java.time.Duration;
import java.time.Instant;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

import jakarta.persistence.*;

@Entity
@Table(name = "webhook_events")
public class WebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 20, updatable = false)
    private String eventId;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private Long merchantId;

    @Column(nullable = false, length = 40, updatable = false)
    private String type;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WebhookEventStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "last_status_code")
    private Integer lastStatusCode;

    @Column(name = "last_error", length = 255)
    private String lastError;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WebhookEvent() {
    }

    public static WebhookEvent create(Long merchantId, String eventId, String type, String payload) {
        WebhookEvent e = new WebhookEvent();
        e.merchantId = merchantId;
        e.eventId = eventId;
        e.type = type;
        e.payload = payload;
        e.status = WebhookEventStatus.PENDING;
        e.nextAttemptAt = Instant.now();
        return e;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /**
     * The worker takes the event: counts the attempt and hides the event behind a
     * lease until it reports back.
     */
    public void claim(Instant now, Duration lease) {
        attempts++;
        lastAttemptAt = now;
        nextAttemptAt = now.plus(lease);
    }

    public void markDelivered(int statusCode, Instant now) {
        status = WebhookEventStatus.DELIVERED;
        deliveredAt = now;
        lastStatusCode = statusCode;
        lastError = null;
    }

    /**
     * The attempt failed but more attempts are allowed: the event stays PENDING and
     * comes back later.
     */
    public void markAttemptFailed(Integer statusCode, String error, Instant nextAttempt) {
        lastStatusCode = statusCode;
        lastError = clip(error);
        nextAttemptAt = nextAttempt;
    }

    /** Out of attempts. */
    public void markFailed(Integer statusCode, String error) {
        status = WebhookEventStatus.FAILED;
        lastStatusCode = statusCode;
        lastError = clip(error);
    }

    /** Back to the start: used by the merchant's "send again" button. */
    public void resend(Instant now) {
        if (status == WebhookEventStatus.PENDING) {
            throw new AppException(ErrorCode.INVALID_WEBHOOK_STATE, "This event is still being delivered");
        }
        status = WebhookEventStatus.PENDING;
        attempts = 0;
        nextAttemptAt = now;
        deliveredAt = null;
        lastStatusCode = null;
        lastError = null;
    }

    private String clip(String text) {
        return (text == null || text.length() <= 255) ? text : text.substring(0, 255);
    }

    public Long getId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public String getType() {
        return type;
    }

    public String getPayload() {
        return payload;
    }

    public WebhookEventStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public Integer getLastStatusCode() {
        return lastStatusCode;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}