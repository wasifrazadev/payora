package com.payora.backend.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.webhook.delivery-job-enabled", havingValue = "true", matchIfMissing = true)
public class WebhookDeliveryJob {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryJob.class);

    private final WebhookDeliveryService delivery;

    public WebhookDeliveryJob(WebhookDeliveryService delivery) {
        this.delivery = delivery;
    }

    @Scheduled(fixedDelayString = "${app.webhook.delivery-interval-ms:5000}")
    public void run() {
        try {
            delivery.deliverDue();
        } catch (RuntimeException e) {
            log.error("Webhook delivery round failed", e);
        }
    }
}