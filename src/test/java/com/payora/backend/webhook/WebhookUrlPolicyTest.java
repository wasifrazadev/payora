package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

class WebhookUrlPolicyTest {

    private final WebhookUrlPolicy strict = new WebhookUrlPolicy(false);
    private final WebhookUrlPolicy dev = new WebhookUrlPolicy(true);

    @Test
    void strictMode_acceptsPublicHttpsDomains() {
        assertThat(strict.validate("https://shop.example.com/hooks/payora")).isEqualTo("https://shop.example.com/hooks/payora");
        assertThat(strict.validate("  https://api.shop.pk:8443/x?y=1 ")).isEqualTo("https://api.shop.pk:8443/x?y=1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://shop.example.com/hook", "https://127.0.0.1/hook", "https://10.0.0.5/hook",
            "https://169.254.169.254/latest/meta-data", "https://[::1]/hook", "https://2130706433/hook",
            "https://localhost/hook", "https://shop/hook", "https://db.internal/hook", "https://printer.local/hook",
            "https://shop.example.com:22/hook", "https://shop.example.com:6379/hook",
            "https://user:secret@shop.example.com/hook", "https://shop.example.com/hook#frag",
            "ftp://shop.example.com/hook", "javascript:alert(1)", "/relative/path", "https://",
            "https://shop.example.com/a b"
    })
    void strictMode_rejectsEverythingElse(String url) {
        assertThatThrownBy(() -> strict.validate(url)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_WEBHOOK_URL));
    }

    @Test
    void developmentMode_allowsLocalTargets_butStillRejectsNonsense() {
        assertThat(dev.validate("http://127.0.0.1:4000/hook")).isEqualTo("http://127.0.0.1:4000/hook");
        assertThat(dev.validate("http://localhost:3000/webhooks")).isEqualTo("http://localhost:3000/webhooks");

        for (String url : List.of("ftp://localhost/x", "javascript:alert(1)", "https://user:pw@localhost/", "", "  ")) {
            assertThatThrownBy(() -> dev.validate(url)).isInstanceOf(AppException.class);
        }
    }
}