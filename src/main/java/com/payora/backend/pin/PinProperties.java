package com.payora.backend.pin;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Validated
@ConfigurationProperties(prefix = "app.pin")
public record PinProperties(
        @NotBlank @Size(min = 16) String pepper,
        @Min(1) int maxAttempts,
        @Min(1) long lockMinutes
) {}
