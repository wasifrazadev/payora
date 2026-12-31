package com.payora.backend.paymentrequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.Fingerprints;
import com.payora.backend.common.exception.AppException;

class PaymentRequestTest {

    private final Instant now = Instant.now();

    private PaymentRequest payment(Instant expiresAt) {
        return PaymentRequest.create(1L, null, "Test", null, new BigDecimal("100.00"), BigDecimal.ZERO.setScale(2),
                new BigDecimal("100.00"), "PKR", "key-12345678", Fingerprints.sha256("x"), expiresAt);
    }

    private void assertError(ErrorCode expected, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void aNewPayment_isCreatedAndPayable() {
        PaymentRequest p = payment(now.plusSeconds(600));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CREATED);
        assertThat(p.getReference()).matches("^PAY-[A-Z2-9]{12}$");
        p.requirePayable(now); // does not throw
    }

    @Test
    void markPaid_recordsThePayer_andCannotBeRepeated() {
        PaymentRequest p = payment(now.plusSeconds(600));

        p.markPaid(7, 99L, now);

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p.getPaidAt()).isEqualTo(now);
        assertError(ErrorCode.PAYMENT_ALREADY_PAID, () -> p.markPaid(8, 100L, now));
    }

    @Test
    void anExpiredPayment_reportsExpired_andCannotBePaid() {
        PaymentRequest p = payment(now.minusSeconds(1));

        assertThat(p.effectiveStatus(now)).isEqualTo(PaymentStatus.EXPIRED);
        assertError(ErrorCode.PAYMENT_EXPIRED, () -> p.markPaid(7, 99L, now));
    }

    @Test
    void cancelling_worksOnlyBeforePayment_andIsRepeatable() {
        PaymentRequest cancelled = payment(now.plusSeconds(600));
        cancelled.cancel(now);
        cancelled.cancel(now); // second cancel does nothing

        assertThat(cancelled.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertError(ErrorCode.PAYMENT_CANCELLED, () -> cancelled.markPaid(7, 99L, now));

        PaymentRequest paid = payment(now.plusSeconds(600));
        paid.markPaid(7, 99L, now);
        assertError(ErrorCode.PAYMENT_NOT_CANCELLABLE, () -> paid.cancel(now));
    }

    @Test
    void cancellingAnExpiredPayment_isHarmless() {
        PaymentRequest p = payment(now.minusSeconds(1));

        p.cancel(now);

        assertThat(p.effectiveStatus(now)).isEqualTo(PaymentStatus.EXPIRED);
    }

    @Test
    void applyRefund_tracksPartialAndFullRefunds() {
        PaymentRequest p = payment(now.plusSeconds(600));
        p.markPaid(7, 99L, now);

        p.applyRefund(new BigDecimal("30.00"));
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(p.getRefundedAmount()).isEqualByComparingTo("30.00");
        assertThat(p.getRefundableAmount()).isEqualByComparingTo("70.00");

        p.applyRefund(new BigDecimal("70.00"));
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertError(ErrorCode.REFUND_EXCEEDS_PAYMENT, () -> p.applyRefund(new BigDecimal("0.01")));
    }

    @Test
    void applyRefund_cannotExceedWhatIsLeft_andLeavesThePaymentUntouched() {
        PaymentRequest p = payment(now.plusSeconds(600));
        p.markPaid(7, 99L, now);

        assertError(ErrorCode.REFUND_EXCEEDS_PAYMENT, () -> p.applyRefund(new BigDecimal("100.01")));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p.getRefundedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void applyRefund_needsAPaidPayment() {
        PaymentRequest unpaid = payment(now.plusSeconds(600));
        assertError(ErrorCode.PAYMENT_NOT_REFUNDABLE, () -> unpaid.applyRefund(new BigDecimal("10.00")));

        PaymentRequest cancelled = payment(now.plusSeconds(600));
        cancelled.cancel(now);
        assertError(ErrorCode.PAYMENT_NOT_REFUNDABLE, () -> cancelled.applyRefund(new BigDecimal("10.00")));
    }

    @Test
    void aRefundedPayment_cannotBePaidAgainOrCancelled() {
        PaymentRequest p = payment(now.plusSeconds(600));
        p.markPaid(7, 99L, now);
        p.applyRefund(new BigDecimal("40.00")); // partially refunded

        assertError(ErrorCode.PAYMENT_ALREADY_PAID, () -> p.requirePayable(now));
        assertError(ErrorCode.PAYMENT_NOT_CANCELLABLE, () -> p.cancel(now));
    }

    @Test
    void markExpired_worksOnlyWhenTheTimeIsUp() {
        PaymentRequest open = payment(now.plusSeconds(600));
        assertThatThrownBy(() -> open.markExpired(now)).isInstanceOf(IllegalStateException.class);

        PaymentRequest stale = payment(now.minusSeconds(1));
        stale.markExpired(now);
        assertThat(stale.getStatus()).isEqualTo(PaymentStatus.EXPIRED);

        PaymentRequest paid = payment(now.plusSeconds(600));
        paid.markPaid(7, 99L, now);
        assertThatThrownBy(() -> paid.markExpired(now.plusSeconds(1000))).isInstanceOf(IllegalStateException.class);
    }
}