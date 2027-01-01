package com.payora.backend.virtualcard;

import java.security.SecureRandom;

import com.payora.backend.common.Luhn;

public final class VirtualCardNumbers {

    /** Simulation only: a prefix that is not a Visa or Mastercard range, so a Payora card is never taken for a bank card. */
    public static final String BIN = "990011";

    private static final SecureRandom RANDOM = new SecureRandom();

    private VirtualCardNumbers() {}

    /** Removes the spaces and hyphens people type between the digits. */
    public static String normalize(String raw) {
        return raw == null ? "" : raw.replaceAll("[ -]", "");
    }

    /** BIN + 9 random digits + the Luhn check digit: 16 digits in total. */
    public static String generate() {
        StringBuilder sb = new StringBuilder(BIN);
        for (int i = 0; i < 9; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        sb.append(Luhn.checkDigit(sb.toString()));
        return sb.toString();
    }

    public static boolean isWellFormed(String number) {
        return number != null && number.length() == 16 && number.startsWith(BIN) && Luhn.isValid(number);
    }

    public static String last4(String number) {
        return number.substring(12);
    }

    public static String masked(String last4) {
        return "**** **** **** " + last4;
    }
}