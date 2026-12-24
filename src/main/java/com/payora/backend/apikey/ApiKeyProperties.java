package com.payora.backend.apikey;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

@Validated
@ConfigurationProperties(prefix = "app.apikey")
public record ApiKeyProperties(
        @DefaultValue("5") @Min(1) int maxKeysPerMerchant,
        @DefaultValue("60") @Min(0) long lastUsedThrottleSeconds
) {}