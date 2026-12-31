package com.payora.backend.refund;

import com.payora.backend.paymentrequest.PaymentRequest;
import com.payora.backend.webhook.JsonObject;

public class RefundEvents {

    private RefundEvents() {}

    static JsonObject created(Refund refund, PaymentRequest payment) {
        return new JsonObject()
                .string("reference", refund.getReference())
                .string("paymentReference", refund.getPaymentReference())
                .decimal("amount", refund.getAmount())
                .string("currency", refund.getCurrency())
                .string("reason", refund.getReason())
                .string("paymentStatus", payment.getStatus().name())
                .decimal("paymentRefundedAmount", payment.getRefundedAmount())
                .instant("createdAt", refund.getCreatedAt());
    }
}