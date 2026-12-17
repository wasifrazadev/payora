package com.payora.backend.common;

import java.util.Locale;

public final class InputNormalizer {

    private InputNormalizer() {}

    public static String email(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    public static String username(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}