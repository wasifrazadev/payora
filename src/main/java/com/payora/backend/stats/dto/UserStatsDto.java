package com.payora.backend.stats.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;

public record UserStatsDto(
        String currency,
        String timezone,
        PeriodDto period,
        PeriodDto previousPeriod,
        MoneyMetric income,
        MoneyMetric expense,
        CountMetric transactions,
        CountMetric pending,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal net
) {}