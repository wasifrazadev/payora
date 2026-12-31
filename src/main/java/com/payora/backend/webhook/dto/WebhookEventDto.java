package com.payora.backend.webhook.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.webhook.WebhookEvent;
import com.payora.backend.webhook.WebhookEventStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookEventDto(
        String eventId,
        String type,
        WebhookEventStatus status,
        int attempts,
        Integer lastStatusCode,
        String lastError,
        Instant lastAttemptAt,
        Instant nextAttemptAt,     // only while the event is waiting
        Instant deliveredAt,
        Instant createdAt,
        String payload             // only when a single event is requested
) {
    public static WebhookEventDto of(WebhookEvent e, boolean withPayload) {
        return new WebhookEventDto(e.getEventId(), e.getType(), e.getStatus(), e.getAttempts(), e.getLastStatusCode(),
                e.getLastError(), e.getLastAttemptAt(),
                e.getStatus() == WebhookEventStatus.PENDING ? e.getNextAttemptAt() : null,
                e.getDeliveredAt(), e.getCreatedAt(), withPayload ? e.getPayload() : null);
    }
}