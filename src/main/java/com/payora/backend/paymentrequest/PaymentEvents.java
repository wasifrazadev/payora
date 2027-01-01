package com.payora.backend.paymentrequest;

import com.payora.backend.webhook.JsonObject;

/** The "data" part of payment webhooks. Amounts travel as strings, like in the REST API. */
public final class PaymentEvents {

    private PaymentEvents() {}

    public static JsonObject succeeded(PaymentRequest p) {
        return new JsonObject()
                .string("reference", p.getReference())
                .string("orderId", p.getOrderId())
                .string("description", p.getDescription())
                .decimal("amount", p.getAmount())
                .decimal("fee", p.getFeeAmount())
                .decimal("netAmount", p.getNetAmount())
                .string("currency", p.getCurrency())
                .string("status", p.getStatus().name())
                .instant("paidAt", p.getPaidAt());
    }

    static JsonObject expired(PaymentRequest p) {
        return new JsonObject()
                .string("reference", p.getReference())
                .string("orderId", p.getOrderId())
                .decimal("amount", p.getAmount())
                .string("currency", p.getCurrency())
                .string("status", p.getStatus().name())
                .instant("expiredAt", p.getExpiresAt());
    }
}