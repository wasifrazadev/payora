package com.payora.backend.paymentrequest.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.paymentrequest.PaymentStatus;

/** What the customer sees on the checkout page (no fee, no internal ids). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CheckoutDto(
        String reference,
        String merchantName,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant expiresAt,
        String returnUrl
) {}