package com.payora.backend.apikey;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ApiKeyCodecTest {

    @Test
    void generatedKeys_haveTheExpectedShape() {
        ApiKeyCodec.GeneratedKey key = ApiKeyCodec.generate();

        assertThat(key.raw()).startsWith("payora_sk_").hasSize(53);
        assertThat(ApiKeyCodec.hasValidFormat(key.raw())).isTrue();
        assertThat(key.prefix()).isEqualTo(key.raw().substring(0, 14));
        assertThat(key.last4()).isEqualTo(key.raw().substring(49));
        assertThat(key.hash()).matches("^[0-9a-f]{64}$").isNotEqualTo(key.raw());
    }

    @Test
    void everyGeneratedKeyIsDifferent() {
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            keys.add(ApiKeyCodec.generate().raw());
        }
        assertThat(keys).hasSize(1000);
    }

    @Test
    void hashing_isDeterministic_andDependsOnTheWholeKey() {
        String key = ApiKeyCodec.generate().raw();
        String changed = key.substring(0, key.length() - 1) + (key.endsWith("A") ? "B" : "A");

        assertThat(ApiKeyCodec.hash(key)).isEqualTo(ApiKeyCodec.hash(key));
        assertThat(ApiKeyCodec.hash(changed)).isNotEqualTo(ApiKeyCodec.hash(key));
    }

    @Test
    void malformedKeys_areRejectedWithoutTouchingTheDatabase() {
        String valid = ApiKeyCodec.generate().raw();

        assertThat(ApiKeyCodec.hasValidFormat(null)).isFalse();
        assertThat(ApiKeyCodec.hasValidFormat("")).isFalse();
        assertThat(ApiKeyCodec.hasValidFormat("sk_test_" + valid.substring(10))).isFalse();   // wrong prefix
        assertThat(ApiKeyCodec.hasValidFormat(valid.substring(0, 52))).isFalse();             // too short
        assertThat(ApiKeyCodec.hasValidFormat(valid + "x")).isFalse();                        // too long
        assertThat(ApiKeyCodec.hasValidFormat(valid.substring(0, 52) + "!")).isFalse();       // illegal character
        assertThat(ApiKeyCodec.hasValidFormat(valid + "\n")).isFalse();                       // trailing newline
    }
}