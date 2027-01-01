package com.payora.backend.virtualcard.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.transaction.TransactionStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CardPaymentDto(
        String transactionReference,
        String merchantName,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        TransactionStatus status,
        Instant createdAt
) {}