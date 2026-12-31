package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WebhookSignerTest {

    private static final String SECRET = "whsec_test_secret";
    private static final String BODY = "{\"id\":\"EVT-ABCDEFGHJKLM\"}";
    private static final long T = 1_700_000_000L;

    @Test
    void hmacMatchesTheRfc4231TestVector() {
        assertThat(WebhookSigner.hmacHex("Jefe", "what do ya want for nothing?"))
                .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
    }

    @Test
    void generatedSecrets_haveTheExpectedShape_andAreUnique() {
        String secret = WebhookSigner.generateSecret();

        assertThat(secret).startsWith("whsec_").hasSize(49);
        assertThat(WebhookSigner.last4(secret)).isEqualTo(secret.substring(45));
        assertThat(WebhookSigner.generateSecret()).isNotEqualTo(secret);
    }

    @Test
    void theHeaderCarriesTheTimestampAndTheSignature() {
        String header = WebhookSigner.header(SECRET, T, BODY);

        assertThat(header).isEqualTo("t=" + T + ",v1=" + WebhookSigner.signature(SECRET, T, BODY));
        assertThat(WebhookSigner.verify(SECRET, header, BODY, 300, T)).isTrue();
        assertThat(WebhookSigner.verify(SECRET, header, BODY, 300, T + 299)).isTrue();
    }

    @Test
    void verify_rejectsAChangedBodySecretOrTimestamp() {
        String header = WebhookSigner.header(SECRET, T, BODY);

        assertThat(WebhookSigner.verify(SECRET, header, BODY + " ", 300, T)).isFalse();
        assertThat(WebhookSigner.verify("whsec_other", header, BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, header.replace("t=" + T, "t=" + (T + 1)), BODY, 300, T)).isFalse();
    }

    @Test
    void verify_rejectsOldAndFutureRequests_soAReplayDoesNotWork() {
        String header = WebhookSigner.header(SECRET, T, BODY);

        assertThat(WebhookSigner.verify(SECRET, header, BODY, 300, T + 301)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, header, BODY, 300, T - 301)).isFalse();
    }

    @Test
    void verify_rejectsMalformedHeaders() {
        assertThat(WebhookSigner.verify(SECRET, null, BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, "", BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, "garbage", BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, "t=abc,v1=00", BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, "t=" + T, BODY, 300, T)).isFalse();
        assertThat(WebhookSigner.verify(SECRET, "v1=" + WebhookSigner.signature(SECRET, T, BODY), BODY, 300, T)).isFalse();
    }
}