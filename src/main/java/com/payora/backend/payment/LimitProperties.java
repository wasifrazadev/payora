package com.payora.backend.payment;

import java.math.BigDecimal;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties(prefix = "app.limits")
public record LimitProperties(
        @NotBlank String zone,
        @NotNull @DecimalMin("0.01") BigDecimal dailyTransfer,
        @NotNull @DecimalMin("0.01") BigDecimal dailyWithdraw,
        @Min(0) int newCardWithdrawCooldownHours
) {
    public ZoneId zoneId() {
        return ZoneId.of(zone);
    }
}