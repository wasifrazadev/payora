package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

class WebhookEventTest {

    private final Instant now = Instant.now();

    private WebhookEvent event() {
        return WebhookEvent.create(1L, "EVT-ABCDEFGHJKLM", "payment.succeeded", "{}");
    }

    private void assertInvalidState(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_WEBHOOK_STATE));
    }

    @Test
    void aNewEvent_isPendingAndDueRightAway() {
        WebhookEvent event = event();

        assertThat(event.getStatus()).isEqualTo(WebhookEventStatus.PENDING);
        assertThat(event.getAttempts()).isZero();
        assertThat(event.getNextAttemptAt()).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    void claim_countsTheAttempt_andHidesTheEventBehindALease() {
        WebhookEvent event = event();

        event.claim(now, Duration.ofSeconds(120));

        assertThat(event.getAttempts()).isEqualTo(1);
        assertThat(event.getLastAttemptAt()).isEqualTo(now);
        assertThat(event.getNextAttemptAt()).isEqualTo(now.plusSeconds(120));
    }

    @Test
    void aFailedAttempt_keepsTheEventPending_untilItIsMarkedFailed() {
        WebhookEvent event = event();
        event.claim(now, Duration.ofSeconds(120));

        event.markAttemptFailed(500, "Your server answered with HTTP 500", now.plusSeconds(60));
        assertThat(event.getStatus()).isEqualTo(WebhookEventStatus.PENDING);
        assertThat(event.getLastStatusCode()).isEqualTo(500);
        assertThat(event.getNextAttemptAt()).isEqualTo(now.plusSeconds(60));

        event.markFailed(500, "x".repeat(400));
        assertThat(event.getStatus()).isEqualTo(WebhookEventStatus.FAILED);
        assertThat(event.getLastError()).hasSize(255);               // clipped to the column size
    }

    @Test
    void deliveredAndFailedEventsCanBeResent_butAPendingOneCannot() {
        WebhookEvent event = event();
        assertInvalidState(() -> event.resend(now));

        event.claim(now, Duration.ofSeconds(120));
        event.markDelivered(200, now);
        assertThat(event.getDeliveredAt()).isEqualTo(now);

        event.resend(now);
        assertThat(event.getStatus()).isEqualTo(WebhookEventStatus.PENDING);
        assertThat(event.getAttempts()).isZero();
        assertThat(event.getDeliveredAt()).isNull();
        assertThat(event.getLastError()).isNull();
    }
}