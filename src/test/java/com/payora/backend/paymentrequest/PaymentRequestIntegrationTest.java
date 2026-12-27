package com.payora.backend.paymentrequest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.PageResponse;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.paymentrequest.dto.CreatePaymentRequest;
import com.payora.backend.support.AbstractIntegrationTest;

class PaymentRequestIntegrationTest extends AbstractIntegrationTest {

    @Test
    void create_withTheSameKeyTwice_returnsTheSamePayment_andADifferentBodyIsRejected() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        String key = newKey();
        var request = new CreatePaymentRequest(money("100"), null, "Order", null);

        var first = paymentRequestService.create(merchantId, request, key);
        var second = paymentRequestService.create(merchantId, request, key);

        assertThat(second.reference()).isEqualTo(first.reference());
        assertThat(scalar("SELECT count(*) FROM payment_requests WHERE merchant_id = ?", merchantId)).isEqualTo(1);
        assertError(ErrorCode.IDEMPOTENCY_KEY_REUSED, () -> paymentRequestService.create(merchantId,
                new CreatePaymentRequest(money("999"), null, "Order", null), key));
    }

    @Test
    void create_rejectsADuplicateOpenOrder_untilTheFirstOneIsCancelled() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        var request = new CreatePaymentRequest(money("100"), "ORDER-1", "Order", null);

        var first = paymentRequestService.create(merchantId, request, newKey());
        assertError(ErrorCode.PAYMENT_ORDER_EXISTS, () -> paymentRequestService.create(merchantId, request, newKey()));

        paymentRequestService.cancel(merchantId, first.reference());
        paymentRequestService.create(merchantId, request, newKey());          // allowed again
    }

    @Test
    void create_validatesTheAmountAndTheReturnUrl() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);

        assertError(ErrorCode.INVALID_AMOUNT, () -> paymentRequestService.create(merchantId,
                new CreatePaymentRequest(money("0.50"), null, "Too small", null), newKey()));
        assertError(ErrorCode.INVALID_AMOUNT, () -> paymentRequestService.create(merchantId,
                new CreatePaymentRequest(money("999999"), null, "Too big", null), newKey()));
        assertError(ErrorCode.INVALID_RETURN_URL, () -> paymentRequestService.create(merchantId,
                new CreatePaymentRequest(money("100"), null, "Bad url", "javascript:alert(1)"), newKey()));
    }

    @Test
    void aMerchantCannotSeeOrCancelAnotherMerchantsPayment() {
        TestUser a = newUser();
        TestUser b = newUser();
        registerMerchant(a);
        registerMerchant(b);
        PaymentDto payment = createPayment(a, "100");

        assertError(ErrorCode.PAYMENT_NOT_FOUND, () -> paymentRequestService.get(merchantIdOf(b), payment.reference()));
        assertError(ErrorCode.PAYMENT_NOT_FOUND, () -> paymentRequestService.cancel(merchantIdOf(b), payment.reference()));
        assertThat(paymentRequestService.get(merchantIdOf(a), payment.reference()).status())
                .isEqualTo(PaymentStatus.CREATED);
    }

    @Test
    void list_isNewestFirst_paginates_andFiltersByStatus() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        TestUser customer = newUser();
        topUp(customer, "500");
        createPayment(owner, "10");
        PaymentDto second = createPayment(owner, "20");
        PaymentDto third = createPayment(owner, "30");
        pay(customer, second.reference());

        PageResponse<PaymentDto> firstPage = paymentRequestService.list(merchantId, null, 0, 2);
        assertThat(firstPage.items()).hasSize(2);
        assertThat(firstPage.items().get(0).reference()).isEqualTo(third.reference());
        assertThat(firstPage.totalItems()).isEqualTo(3);
        assertThat(firstPage.hasNext()).isTrue();

        PageResponse<PaymentDto> paid = paymentRequestService.list(merchantId, PaymentStatus.PAID, 0, 20);
        assertThat(paid.items()).extracting(PaymentDto::reference).containsExactly(second.reference());
    }
}