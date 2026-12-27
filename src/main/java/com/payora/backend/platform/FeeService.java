package com.payora.backend.platform;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeeService {

    private static final int SETTINGS_ID = 1;

    public record FeeQuote(BigDecimal fee, BigDecimal net) {
    }

    private final PlatformSettingsRepository repository;

    public FeeService(PlatformSettingsRepository repository) {
        this.repository = repository;
    }

    /**
     * The fee the merchant pays for a payment of this amount, and what the merchant
     * receives.
     */
    @Transactional(readOnly = true)
    public FeeQuote quotePayment(BigDecimal amount) {
        PlatformSettings settings = repository.findById(SETTINGS_ID)
                .orElseThrow(() -> new IllegalStateException("platform_settings row is missing"));
        return compute(amount, settings.getPaymentFeePercent(), settings.getPaymentFeeFixed());
    }

    static FeeQuote compute(BigDecimal amount, BigDecimal percent, BigDecimal fixed) {
        BigDecimal percentFee = amount.multiply(percent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal fee = percentFee.add(fixed).setScale(2, RoundingMode.HALF_UP);
        return new FeeQuote(fee, amount.subtract(fee));
    }
}