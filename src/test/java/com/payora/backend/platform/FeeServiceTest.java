package com.payora.backend.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class FeeServiceTest {

    @Test
    void zeroFees_leaveTheWholeAmountToTheMerchant() {
        FeeService.FeeQuote quote = FeeService.compute(new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(quote.fee()).isEqualByComparingTo("0.00");
        assertThat(quote.net()).isEqualByComparingTo("100.00");
    }

    @Test
    void percentAndFixedFeesAreAddedTogether() {
        FeeService.FeeQuote quote = FeeService.compute(new BigDecimal("200.00"), new BigDecimal("2.50"), new BigDecimal("1.00"));

        assertThat(quote.fee()).isEqualByComparingTo("6.00");      // 5.00 + 1.00
        assertThat(quote.net()).isEqualByComparingTo("194.00");
    }

    @Test
    void feesAreRoundedHalfUpToTwoDecimals() {
        FeeService.FeeQuote quote = FeeService.compute(new BigDecimal("0.50"), new BigDecimal("1.00"), BigDecimal.ZERO);

        assertThat(quote.fee()).isEqualByComparingTo("0.01");      // 0.005 rounds up
        assertThat(quote.net()).isEqualByComparingTo("0.49");
    }
}