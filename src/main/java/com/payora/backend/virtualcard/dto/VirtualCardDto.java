package com.payora.backend.virtualcard.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.virtualcard.VirtualCardStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record VirtualCardDto(
        String reference,
        String label,
        String brand,                    // always PAYORA
        String holderName,
        String last4,
        String maskedNumber,             // **** **** **** 1234
        int expiryMonth,
        int expiryYear,
        boolean expired,
        VirtualCardStatus status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal perTransactionLimit,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal dailyLimit,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal spentToday,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal remainingToday,
        Instant lockedUntil,             // only while the card is locked after wrong attempts
        Instant createdAt
) {}