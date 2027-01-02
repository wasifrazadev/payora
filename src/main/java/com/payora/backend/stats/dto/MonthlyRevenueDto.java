package com.payora.backend.stats.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;

public record MonthlyRevenueDto(
        int month,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal revenue,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal grossSales,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refunded,
        long payments
) {}