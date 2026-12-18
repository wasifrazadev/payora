package com.payora.backend.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.transaction.FlowDirection;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.TransactionType;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransactionItemDto(
        String reference,
        TransactionType type,
        TransactionStatus status,
        FlowDirection direction,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balanceAfter,
        CounterpartyDto counterparty,
        String note,
        String failureMessage,
        Instant createdAt
) {}