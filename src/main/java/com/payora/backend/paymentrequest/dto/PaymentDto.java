package com.payora.backend.paymentrequest.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.paymentrequest.PaymentStatus;

/** What the merchant sees. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentDto(
        String reference,
        String orderId,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal fee,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refundedAmount,
        String currency,
        PaymentStatus status,
        String checkoutUrl,          // only while the payment can still be paid
        String returnUrl,
        Instant expiresAt,
        Instant paidAt,
        Instant cancelledAt,
        Instant createdAt
) {}