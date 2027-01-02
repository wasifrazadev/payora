package com.payora.backend.stats.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.stats.Percent;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CountMetric(long current, long previous, BigDecimal changePercent) {

    public static CountMetric of(long current, long previous) {
        return new CountMetric(current, previous, Percent.change(current, previous));
    }
}