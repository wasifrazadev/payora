package com.payora.backend.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.TransactionType;

public record TransactionResponseDto(
        String reference,
        TransactionType type,
        TransactionStatus status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        Instant createdAt
) {
    public static TransactionResponseDto from(Transaction t) {
        return new TransactionResponseDto(t.getReference(), t.getType(), t.getStatus(),
                t.getAmount(), t.getCurrency(), t.getCreatedAt());
    }
}