package com.payora.backend.stats;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

/** One calendar month in the platform time zone: from its first moment (included) to the first moment of the next month (excluded). */
public record StatsPeriod(YearMonth month, Instant start, Instant end) {

    public static StatsPeriod of(YearMonth month, ZoneId zone) {
        return new StatsPeriod(month,
                month.atDay(1).atStartOfDay(zone).toInstant(),
                month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant());
    }

    public LocalDate firstDay() { return month.atDay(1); }

    public LocalDate lastDay() { return month.atEndOfMonth(); }
}