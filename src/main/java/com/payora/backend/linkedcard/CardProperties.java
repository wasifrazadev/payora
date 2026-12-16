package com.payora.backend.linkedcard;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

@Validated
@ConfigurationProperties(prefix = "app.card")
public record CardProperties(@Min(1) int maxCardsPerUser) {}
