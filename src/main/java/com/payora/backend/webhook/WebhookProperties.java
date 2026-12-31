package com.payora.backend.webhook;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "app.webhook")
public record WebhookProperties(
    @NotBlank String encryptionKey,
    @DefaultValue("false") boolean allowLocalTargets,
    @DefaultValue("true") boolean deliveryJobEnabled,
    @DefaultValue("20") @Min(1) @Max(200) int batchSize,
    @DefaultValue("4") @Min(1) @Max(16) int deliveryThreads,
    // Must be longer than the slowest batch: batchSize / deliveryThreads *
    // totalTimeoutSeconds
    @DefaultValue("120") @Min(30) long leaseSeconds,
    @DefaultValue({ "1m", "5m", "30m", "2h", "6h" }) List<Duration> retryDelays,
    @DefaultValue("5") @Min(1) int connectTimeoutSeconds,
    @DefaultValue("10") @Min(1) int responseTimeoutSeconds,
    @DefaultValue("15") @Min(1) int totalTimeoutSeconds
) {
    /** The first try plus one try per retry delay. */
    public int maxAttempts() {
        return retryDelays.size() + 1;
    }
}