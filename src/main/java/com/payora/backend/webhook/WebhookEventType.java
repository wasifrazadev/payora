package com.payora.backend.webhook;

public enum WebhookEventType {
    PAYMENT_SUCCEEDED("payment.succeeded"),
    PAYMENT_EXPIRED("payment.expired"),
    REFUND_CREATED("refund.created"),
    WEBHOOK_TEST("webhook.test");

    private final String value;

    WebhookEventType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}