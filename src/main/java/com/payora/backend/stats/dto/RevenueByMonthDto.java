package com.payora.backend.stats.dto;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;

public record RevenueByMonthDto(
        int year,
        String currency,
        String timezone,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalRevenue,
        List<MonthlyRevenueDto> months
) {}