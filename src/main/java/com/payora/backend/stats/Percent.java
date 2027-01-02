package com.payora.backend.stats;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Percent {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Percent() {}

    /**
     * How much bigger (positive) or smaller (negative) current is than previous, in percent with one decimal.
     * Null when previous is zero: there is nothing to compare with.
     */
    public static BigDecimal change(BigDecimal current, BigDecimal previous) {
        if (previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(HUNDRED).divide(previous.abs(), 1, RoundingMode.HALF_UP);
    }

    public static BigDecimal change(long current, long previous) {
        return change(BigDecimal.valueOf(current), BigDecimal.valueOf(previous));
    }

    /** part as a percentage of total, with one decimal. Null when total is zero. */
    public static BigDecimal share(long part, long total) {
        if (total == 0) {
            return null;
        }
        return BigDecimal.valueOf(part).multiply(HUNDRED).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }
}