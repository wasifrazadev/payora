package com.payora.backend.wallet;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Validated
@ConfigurationProperties(prefix = "app.wallet")
public record WalletProperties(
    @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency
) {}