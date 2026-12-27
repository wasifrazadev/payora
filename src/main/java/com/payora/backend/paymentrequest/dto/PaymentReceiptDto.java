package com.payora.backend.paymentrequest.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.payora.backend.paymentrequest.PaymentStatus;

public record PaymentReceiptDto(
        String paymentReference,
        PaymentStatus status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        String merchantName,
        String transactionReference,
        Instant paidAt,
        String returnUrl
) {}