package com.payora.backend.stats.dto;

import com.payora.backend.stats.StatsPeriod;

public record PeriodDto(String month, String from, String to) {

    public static PeriodDto of(StatsPeriod period) {
        return new PeriodDto(period.month().toString(), period.firstDay().toString(), period.lastDay().toString());
    }
}