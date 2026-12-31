package com.payora.backend.webhook;

import java.math.BigDecimal;
import java.time.Instant;

public final class JsonObject {

    private final StringBuilder out = new StringBuilder("{");
    private boolean empty = true;

    public JsonObject string(String key, String value) {
        return raw(key, value == null ? "null" : quote(value));
    }

    /** Amounts are strings, like everywhere else in the API: JSON numbers lose trailing zeros. */
    public JsonObject decimal(String key, BigDecimal value) {
        return string(key, value == null ? null : value.toPlainString());
    }

    public JsonObject instant(String key, Instant value) {
        return string(key, value == null ? null : value.toString());
    }

    public JsonObject object(String key, JsonObject value) {
        return raw(key, value == null ? "null" : value.build());
    }

    public String build() {
        return out.toString() + "}";
    }

    private JsonObject raw(String key, String jsonValue) {
        if (!empty) {
            out.append(',');
        }
        out.append(quote(key)).append(':').append(jsonValue);
        empty = false;
        return this;
    }

    static String quote(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 2).append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}