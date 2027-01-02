package com.payora.backend.stats.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.stats.Percent;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MoneyMetric(
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal current,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal previous,
        BigDecimal changePercent        // missing when there is nothing to compare with
) {
    public static MoneyMetric of(BigDecimal current, BigDecimal previous) {
        return new MoneyMetric(current, previous, Percent.change(current, previous));
    }
}