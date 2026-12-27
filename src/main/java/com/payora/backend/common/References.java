package com.payora.backend.common;

import java.security.SecureRandom;

public final class References {

    // No I, O, 0 or 1: they are easy to confuse when someone reads a reference aloud
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private References() {}

    /** Example: generate("PAY-") returns PAY-K7M2QX9TWB4D */
    public static String generate(String prefix) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < 12; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}