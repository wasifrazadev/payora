package com.payora.backend.refund;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.PaymentStatus;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.refund.dto.CreateRefundRequest;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;
import com.payora.backend.transaction.TransactionType;

class RefundConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Test
    void parallelRefunds_neverRefundMoreThanThePaymentAmount() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");

        // 8 refunds of 100 against a payment of 300: only 3 can fit
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> refund(owner, payment.reference(), "100").reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.REFUND_EXCEEDS_PAYMENT)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(3);
        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.REFUNDED);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("1000");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("0");
        assertLedgerIsSound();
    }

    @Test
    void theSameKeyInParallel_refundsOnlyOnce() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");
        String key = newKey();
        var request = new CreateRefundRequest(money("100"), null);

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> refundService.create(merchantId, payment.reference(), request, key).reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().map(o -> o.value()).distinct().count()).isEqualTo(1);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertThat(scalar("SELECT count(*) FROM refunds WHERE merchant_id = ?", merchantId)).isEqualTo(1);
        assertLedgerIsSound();
    }

    @Test
    void aRefundAndAMerchantWithdrawalRacingForTheSameMoney_cannotBothSucceed() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");      // the merchant wallet holds exactly 300

        var results = Concurrent.runTogether(List.<Callable<String>>of(
                () -> refund(owner, payment.reference(), "300").reference(),
                () -> rawMerchantMove(TransactionType.MERCHANT_WITHDRAWAL, owner, "300")));

        assertThat(Concurrent.unexpected(results,
                ErrorCode.INSUFFICIENT_MERCHANT_BALANCE, ErrorCode.INSUFFICIENT_BALANCE)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(1);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("0");

        boolean refundWon = results.get(0).ok();
        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(refundWon ? PaymentStatus.REFUNDED : PaymentStatus.PAID);
        assertLedgerIsSound();
    }

    @Test
    void refundsOnDifferentPaymentsOfOneMerchant_runInParallelWithoutDeadlock() {
        TestUser owner = newUser();
        registerMerchant(owner);

        List<PaymentDto> payments = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            TestUser customer = newUser();
            topUp(customer, "500");
            payments.add(paidPayment(owner, customer, "300"));
        }

        List<Callable<String>> tasks = new ArrayList<>();
        for (PaymentDto payment : payments) {
            tasks.add(() -> refund(owner, payment.reference(), "300").reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(6);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("0");
        assertLedgerIsSound();
    }
}