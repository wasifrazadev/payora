package com.payora.backend.virtualcard;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Validated
@ConfigurationProperties(prefix = "app.vcard")
public record VirtualCardProperties(
        @NotBlank String encryptionKey,
        @NotBlank @Size(min = 32) String hmacKey,
        @DefaultValue("3") @Min(1) @Max(10) int maxCardsPerUser,
        @DefaultValue("3") @Min(1) @Max(10) int validityYears,
        @DefaultValue("5") @Min(1) int maxFailedAttempts,
        @DefaultValue("30") @Min(1) long lockMinutes,
        @DefaultValue("10") @Min(1) int maxAttemptsPerPayment,
        @DefaultValue("20000.00") @DecimalMin("1.00") BigDecimal defaultPerTransactionLimit,
        @DefaultValue("50000.00") @DecimalMin("1.00") BigDecimal defaultDailyLimit
) {}