package com.payora.backend.refund.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.refund.Refund;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RefundDto(
        String reference,
        String paymentReference,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        String reason,
        Instant createdAt
) {
    public static RefundDto from(Refund r) {
        return new RefundDto(r.getReference(), r.getPaymentReference(), r.getAmount(),
                r.getCurrency(), r.getReason(), r.getCreatedAt());
    }
}