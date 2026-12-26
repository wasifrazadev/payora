package com.payora.backend.apikey;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ApiKeyTest {

    @Test
    void revoking_isIdempotent() {
        ApiKey key = ApiKey.issue(1L, "Server", ApiKeyCodec.generate());

        key.revoke();
        Instant firstRevocation = key.getRevokedAt();
        key.revoke();

        assertThat(key.getStatus()).isEqualTo(ApiKeyStatus.REVOKED);
        assertThat(key.isActive()).isFalse();
        assertThat(key.getRevokedAt()).isEqualTo(firstRevocation);
    }

    @Test
    void maskedKey_neverContainsTheSecretPart() {
        ApiKeyCodec.GeneratedKey generated = ApiKeyCodec.generate();
        ApiKey key = ApiKey.issue(1L, "Server", generated);

        assertThat(key.masked()).isEqualTo(generated.prefix() + "..." + generated.last4());
        assertThat(key.masked()).doesNotContain(generated.raw()).hasSizeLessThan(generated.raw().length());
    }
}