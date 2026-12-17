package com.payora.backend.wallet;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Validated
@ConfigurationProperties(prefix = "app.wallet")
public record WalletProperties(
    @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
    @NotNull @DecimalMin("0.01") BigDecimal minAmount,
    @NotNull @DecimalMin("0.01") BigDecimal maxAmount
) {}