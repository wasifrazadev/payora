package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class JsonObjectTest {

    @Test
    void buildsObjects_withStringsDecimalsInstantsNullsAndNesting() {
        String json = new JsonObject()
                .string("a", "x")
                .string("b", null)
                .decimal("amount", new BigDecimal("300.00"))
                .instant("at", Instant.parse("2026-01-02T03:04:05Z"))
                .object("data", new JsonObject().string("k", "v"))
                .build();

        assertThat(json).isEqualTo(
                "{\"a\":\"x\",\"b\":null,\"amount\":\"300.00\",\"at\":\"2026-01-02T03:04:05Z\",\"data\":{\"k\":\"v\"}}");
        assertThat(new JsonObject().build()).isEqualTo("{}");
    }

    @Test
    void escapesEverythingThatWouldBreakTheJson() {
        String json = new JsonObject().string("s", "say \"hi\"\\ \n\t \u0001 \u2028").build();

        assertThat(json).isEqualTo("{\"s\":\"say \\\"hi\\\"\\\\ \\n\\t \\u0001 \\u2028\"}");
    }
}