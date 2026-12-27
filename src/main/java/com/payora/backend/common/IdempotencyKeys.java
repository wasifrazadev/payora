package com.payora.backend.common;

import java.util.regex.Pattern;

import com.payora.backend.common.exception.AppException;

public final class IdempotencyKeys {

    private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private IdempotencyKeys() {}

    /** Returns the trimmed key, or throws the matching 400 error. */
    public static String require(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        String key = raw.trim();
        if (!PATTERN.matcher(key).matches()) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        return key;
    }
}