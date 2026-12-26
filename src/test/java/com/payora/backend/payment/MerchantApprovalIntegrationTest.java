package com.payora.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.merchant.MerchantStatus;
import com.payora.backend.merchant.dto.MerchantResponseDto;
import com.payora.backend.merchant.dto.UpdateMerchantRequest;
import com.payora.backend.support.AbstractIntegrationTest;

@TestPropertySource(properties = "app.merchant.auto-approve=false")
class MerchantApprovalIntegrationTest extends AbstractIntegrationTest {

    @Test
    void aMerchantCannotMoveMoneyUntilApproved_andIsBlockedAgainWhenSuspended() {
        TestUser owner = newUser();
        topUp(owner, "500");
        registerMerchant(owner);

        assertThat(merchantService.getMine(owner.id()).status()).isEqualTo(MerchantStatus.PENDING);
        assertError(ErrorCode.MERCHANT_NOT_ACTIVE, () -> depositToMerchant(owner, "100"));

        Long id = merchantIdOf(owner);
        merchantService.approve(id);
        depositToMerchant(owner, "100");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("100");

        merchantService.suspend(id, "Under review");
        assertError(ErrorCode.MERCHANT_NOT_ACTIVE, () -> withdrawFromMerchant(owner, "50"));

        merchantService.reactivate(id);
        withdrawFromMerchant(owner, "50");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("50");
        assertLedgerIsSound();
    }

    @Test
    void aRejectedApplication_isResubmittedByEditingTheProfile() {
        TestUser owner = newUser();
        registerMerchant(owner);

        merchantService.reject(merchantIdOf(owner), "Website is missing");
        MerchantResponseDto rejected = merchantService.getMine(owner.id());
        assertThat(rejected.status()).isEqualTo(MerchantStatus.REJECTED);
        assertThat(rejected.statusReason()).isEqualTo("Website is missing");

        MerchantResponseDto resubmitted = merchantService.updateProfile(owner.id(),
                new UpdateMerchantRequest("support@test.com", "https://shop.example", "We sell books"));
        assertThat(resubmitted.status()).isEqualTo(MerchantStatus.PENDING);
        assertThat(resubmitted.statusReason()).isNull();
    }

    @Test
    void aPendingMerchantCannotCreateApiKeys_untilItIsApproved() {
        TestUser owner = newUser();
        registerMerchant(owner);

        assertError(ErrorCode.MERCHANT_NOT_ACTIVE, () -> createApiKey(owner));

        merchantService.approve(merchantIdOf(owner));
        assertThat(createApiKey(owner).key()).startsWith("payora_sk_");
    }
}