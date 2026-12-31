package com.payora.backend.paymentrequest;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.webhook.WebhookEventPublisher;
import com.payora.backend.webhook.WebhookEventType;

@Service
public class PaymentExpiryService {

    private final PaymentRequestRepository repository;
    private final WebhookEventPublisher webhooks;

    public PaymentExpiryService(PaymentRequestRepository repository, WebhookEventPublisher webhooks) {
        this.repository = repository;
        this.webhooks = webhooks;
    }

    /**
     * Expires one payment in its own transaction. Returns false when there was nothing to do:
     * the payment was paid or cancelled in the meantime.
     */
    @Transactional
    public boolean expire(String reference) {
        Instant now = Instant.now();
        PaymentRequest payment = repository.findByReferenceForUpdate(reference).orElse(null);   // same lock as paying
        if (payment == null || payment.getStatus() != PaymentStatus.CREATED || payment.getExpiresAt().isAfter(now)) {
            return false;
        }
        payment.markExpired(now);
        webhooks.publish(payment.getMerchantId(), WebhookEventType.PAYMENT_EXPIRED, PaymentEvents.expired(payment));
        return true;
    }
}