package com.payora.backend.stats.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MerchantStatsDto(
        String currency,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal netRevenue,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal grossSales,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal feesPaid,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refundedAmount,
        long successfulPayments,
        long failedPayments,
        long openPayments,
        BigDecimal successRate          // missing until the first payment has finished
) {}