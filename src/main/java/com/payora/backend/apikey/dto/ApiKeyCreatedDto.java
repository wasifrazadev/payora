package com.payora.backend.apikey.dto;

import java.time.Instant;

import com.payora.backend.apikey.ApiKey;

/** Returned exactly once, when the key is created. */
public record ApiKeyCreatedDto(Long id, String name, String key, Instant createdAt) {

    public static ApiKeyCreatedDto of(ApiKey saved, String rawKey) {
        return new ApiKeyCreatedDto(saved.getId(), saved.getName(), rawKey, saved.getCreatedAt());
    }

    @Override
    public String toString() {
        return "ApiKeyCreatedDto[****]";
    }
}