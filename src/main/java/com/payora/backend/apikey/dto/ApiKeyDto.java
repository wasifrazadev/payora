package com.payora.backend.apikey.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.apikey.ApiKey;
import com.payora.backend.apikey.ApiKeyStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiKeyDto(
        Long id,
        String name,
        String maskedKey,
        ApiKeyStatus status,
        Instant lastUsedAt,
        Instant createdAt,
        Instant revokedAt
) {
    public static ApiKeyDto from(ApiKey k) {
        return new ApiKeyDto(k.getId(), k.getName(), k.masked(), k.getStatus(),
                k.getLastUsedAt(), k.getCreatedAt(), k.getRevokedAt());
    }
}