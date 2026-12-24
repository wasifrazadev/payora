package com.payora.backend.apikey;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

public final class ApiKeyCodec {

    public static final String PREFIX = "payora_sk_";

    // 32 random bytes encode to exactly 43 URL-safe base64 characters
    private static final Pattern FORMAT = Pattern.compile("^payora_sk_[A-Za-z0-9_-]{43}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private ApiKeyCodec() {}

    public record GeneratedKey(String raw, String prefix, String last4, String hash) {
        @Override
        public String toString() {
            return "GeneratedKey[****]";
        }
    }

    public static GeneratedKey generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new GeneratedKey(raw, raw.substring(0, PREFIX.length() + 4),
                raw.substring(raw.length() - 4), hash(raw));
    }
    
    public static boolean hasValidFormat(String candidate) {
        return candidate != null && FORMAT.matcher(candidate).matches();
    }

    public static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}