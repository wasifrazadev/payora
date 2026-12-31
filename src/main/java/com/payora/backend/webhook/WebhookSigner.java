package com.payora.backend.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class WebhookSigner {

    public static final String SECRET_PREFIX = "whsec_";
    public static final String HEADER = "Payora-Signature";

    private static final SecureRandom RANDOM = new SecureRandom();

    private WebhookSigner() {}

    /** whsec_ followed by 43 URL-safe characters (256 random bits). */
    public static String generateSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return SECRET_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String last4(String secret) {
        return secret.substring(secret.length() - 4);
    }

    public static String signature(String secret, long timestamp, String body) {
        return hmacHex(secret, timestamp + "." + body);
    }

    /** The value of the Payora-Signature header. */
    public static String header(String secret, long timestamp, String body) {
        return "t=" + timestamp + ",v1=" + signature(secret, timestamp, body);
    }

    /** What a merchant does when a webhook arrives. It is also what our tests use to check our own requests. */
    public static boolean verify(String secret, String header, String body,
                                 long toleranceSeconds, long nowEpochSeconds) {
        if (header == null) {
            return false;
        }
        Long timestamp = null;
        String received = null;
        for (String part : header.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            if (pair[0].equals("t")) {
                try {
                    timestamp = Long.parseLong(pair[1]);
                } catch (NumberFormatException e) {
                    return false;
                }
            } else if (pair[0].equals("v1")) {
                received = pair[1];
            }
        }
        if (timestamp == null || received == null || Math.abs(nowEpochSeconds - timestamp) > toleranceSeconds) {
            return false;
        }
        byte[] expected = signature(secret, timestamp, body).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, received.getBytes(StandardCharsets.UTF_8));   // constant time
    }

    static String hmacHex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}