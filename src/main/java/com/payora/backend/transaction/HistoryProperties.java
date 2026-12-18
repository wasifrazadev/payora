package com.payora.backend.transaction;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "app.history")
public record HistoryProperties(
        @NotBlank String zone,
        @Min(1) @Max(200) int maxPageSize
) {}