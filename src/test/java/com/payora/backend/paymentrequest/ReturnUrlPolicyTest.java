package com.payora.backend.paymentrequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

class ReturnUrlPolicyTest {

    private final ReturnUrlPolicy strict = new ReturnUrlPolicy(false);
    private final ReturnUrlPolicy dev = new ReturnUrlPolicy(true);

    private void assertInvalid(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RETURN_URL));
    }

    @Test
    void noUrl_isFine() {
        assertThat(strict.validate(null)).isNull();
        assertThat(strict.validate("   ")).isNull();
    }

    @Test
    void httpsUrls_areAcceptedAndTrimmed() {
        assertThat(strict.validate(" https://shop.example/thanks?order=1 ")).isEqualTo("https://shop.example/thanks?order=1");
    }

    @Test
    void plainHttp_isOnlyAllowedForLocalhostInDevelopment() {
        assertThat(dev.validate("http://localhost:3000/done")).isEqualTo("http://localhost:3000/done");
        assertInvalid(() -> strict.validate("http://localhost:3000/done"));
        assertInvalid(() -> dev.validate("http://shop.example/done"));
    }

    @Test
    void dangerousOrMalformedUrls_areRejected() {
        assertInvalid(() -> dev.validate("javascript:alert(1)"));
        assertInvalid(() -> dev.validate("ftp://shop.example/file"));
        assertInvalid(() -> dev.validate("/relative/path"));
        assertInvalid(() -> dev.validate("https:///no-host"));
        assertInvalid(() -> dev.validate("https://user:secret@shop.example/"));
        assertInvalid(() -> dev.validate("https://shop.example/a b"));
    }
}