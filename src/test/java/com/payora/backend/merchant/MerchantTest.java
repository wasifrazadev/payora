package com.payora.backend.merchant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

class MerchantTest {

    private Merchant pending() {
        return Merchant.apply(1, "Test Shop", "shop@test.com", null, null);
    }

    private void assertInvalidState(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_MERCHANT_STATE));
    }

    @Test
    void newApplicationsStartPending_andApprovalActivatesThem() {
        Merchant merchant = pending();
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.PENDING);
        assertThat(merchant.getApprovedAt()).isNull();

        merchant.approve();

        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.ACTIVE);
        assertThat(merchant.getApprovedAt()).isNotNull();
        assertInvalidState(merchant::approve);                     // dobara approve nahi hota
    }

    @Test
    void suspendAndReactivate_workOnlyInTheRightState() {
        Merchant merchant = pending();
        assertInvalidState(() -> merchant.suspend("too early"));   // PENDING ko suspend nahi kar sakte

        merchant.approve();
        merchant.suspend("Under review");
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.SUSPENDED);
        assertThat(merchant.getStatusReason()).isEqualTo("Under review");

        merchant.reactivate();
        assertThat(merchant.isActive()).isTrue();
        assertInvalidState(merchant::reactivate);
    }

    @Test
    void aRejectedApplication_canOnlyBeResubmitted() {
        Merchant merchant = pending();
        merchant.reject("Website missing");

        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.REJECTED);
        assertInvalidState(merchant::approve);

        merchant.resubmit();
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.PENDING);
        assertThat(merchant.getStatusReason()).isNull();
    }

    @Test
    void anActiveMerchantCannotBeRejectedOrResubmitted() {
        Merchant merchant = pending();
        merchant.approve();

        assertInvalidState(() -> merchant.reject("late"));
        assertInvalidState(merchant::resubmit);
    }
}