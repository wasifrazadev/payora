package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class SecretCipherTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    private final SecretCipher cipher = new SecretCipher(KEY);

    @Test
    void encryptsAndDecrypts_andEveryEncryptionLooksDifferent() {
        String first = cipher.encrypt("whsec_abc", "row-1");
        String second = cipher.encrypt("whsec_abc", "row-1");

        assertThat(first).isNotEqualTo(second).doesNotContain("whsec_abc");
        assertThat(cipher.decrypt(first, "row-1")).isEqualTo("whsec_abc");
        assertThat(cipher.decrypt(second, "row-1")).isEqualTo("whsec_abc");
    }

    @Test
    void aCiphertextCopiedToAnotherRow_doesNotDecrypt() {
        String encrypted = cipher.encrypt("whsec_abc", "row-1");

        assertThatThrownBy(() -> cipher.decrypt(encrypted, "row-2")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aTamperedCiphertext_isRejected() {
        String encrypted = cipher.encrypt("whsec_abc", "row-1");
        char original = encrypted.charAt(20);
        String tampered = encrypted.substring(0, 20) + (original == 'A' ? 'B' : 'A') + encrypted.substring(21);

        assertThatThrownBy(() -> cipher.decrypt(tampered, "row-1")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theKeyMustBeValidBase64_andExactly32Bytes() {
        assertThatThrownBy(() -> new SecretCipher("not base64!!")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretCipher(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }
}