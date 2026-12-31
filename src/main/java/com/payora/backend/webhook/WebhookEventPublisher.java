package com.payora.backend.webhook;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.References;

@Service
public class WebhookEventPublisher {

    private final WebhookEndpointRepository endpoints;
    private final WebhookEventRepository events;

    public WebhookEventPublisher(WebhookEndpointRepository endpoints, WebhookEventRepository events) {
        this.endpoints = endpoints;
        this.events = events;
    }

    /**
     * Writes the event row. MANDATORY: it only runs inside the transaction that moves the money, which is
     * the whole point. Nothing is written when the merchant has no enabled webhook at this moment.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<WebhookEvent> publish(Long merchantId, WebhookEventType type, JsonObject data) {
        boolean listening = endpoints.findByMerchantId(merchantId).map(WebhookEndpoint::isEnabled).orElse(false);
        if (!listening) {
            return Optional.empty();
        }
        String eventId = References.generate("EVT-");
        String payload = new JsonObject()
                .string("id", eventId)
                .string("type", type.value())
                .instant("createdAt", Instant.now())
                .object("data", data)
                .build();
        return Optional.of(events.save(WebhookEvent.create(merchantId, eventId, type.value(), payload)));
    }
}