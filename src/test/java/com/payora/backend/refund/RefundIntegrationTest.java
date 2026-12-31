package com.payora.backend.refund;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.PaymentStatus;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.refund.dto.RefundDto;
import com.payora.backend.refund.dto.CreateRefundRequest;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.transaction.FlowDirection;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.transaction.dto.TransactionItemDto;

class RefundIntegrationTest extends AbstractIntegrationTest {

    @Test
    void refund_returnsMoneyFromTheMerchantToTheCustomer() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");

        RefundDto refund = refund(owner, payment.reference(), "100");

        assertThat(refund.reference()).matches("^RFD-[A-Z2-9]{12}$");
        assertThat(refund.paymentReference()).isEqualTo(payment.reference());
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("200");

        PaymentDto after = paymentRequestService.get(merchantIdOf(owner), payment.reference());
        assertThat(after.status()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(after.refundedAmount()).isEqualByComparingTo("100");

        TransactionItemDto item = history(customer).get(0);
        assertThat(item.type()).isEqualTo(TransactionType.REFUND);
        assertThat(item.direction()).isEqualTo(FlowDirection.IN);
        assertThat(item.balanceAfter()).isEqualByComparingTo("800");
        assertThat(item.counterparty().type()).isEqualTo("MERCHANT");

        // the owner's personal history is about personal money, so merchant refunds are not shown there
        assertThat(history(owner)).extracting(TransactionItemDto::type).doesNotContain(TransactionType.REFUND);
        assertLedgerIsSound();
    }

    @Test
    void refunds_canAddUpToTheFullAmount_butNeverBeyondIt() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");

        refund(owner, payment.reference(), "100");
        refund(owner, payment.reference(), "200");

        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.REFUNDED);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("1000");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("0");
        assertError(ErrorCode.REFUND_EXCEEDS_PAYMENT, () -> refund(owner, payment.reference(), "0.01"));
        assertLedgerIsSound();
    }

    @Test
    void refund_cannotExceedThePaymentAmount() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");

        assertError(ErrorCode.REFUND_EXCEEDS_PAYMENT, () -> refund(owner, payment.reference(), "300.01"));

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
        assertThat(scalar("SELECT count(*) FROM refunds WHERE merchant_id = ?", merchantIdOf(owner))).isZero();
    }

    @Test
    void refund_isRejectedWhileTheMerchantWalletIsTooLow_andWorksAfterADeposit() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");
        withdrawFromMerchant(owner, "300");                  // the merchant already took the money out

        assertError(ErrorCode.INSUFFICIENT_MERCHANT_BALANCE, () -> refund(owner, payment.reference(), "100"));

        // a failed refund leaves no trace at all
        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.PAID);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
        assertThat(scalar("SELECT count(*) FROM refunds WHERE merchant_id = ?", merchantIdOf(owner))).isZero();

        depositToMerchant(owner, "100");                     // the owner puts money back to cover the refund
        refund(owner, payment.reference(), "100");
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertLedgerIsSound();
    }

    @Test
    void refund_withTheSameKeyTwice_refundsOnlyOnce() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");
        String key = newKey();
        var request = new CreateRefundRequest(money("100"), "Late delivery");

        var first = refundService.create(merchantId, payment.reference(), request, key);
        var second = refundService.create(merchantId, payment.reference(), request, key);

        assertThat(second.reference()).isEqualTo(first.reference());
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertThat(scalar("SELECT count(*) FROM refunds WHERE merchant_id = ?", merchantId)).isEqualTo(1);
        assertError(ErrorCode.IDEMPOTENCY_KEY_REUSED, () -> refundService.create(merchantId, payment.reference(),
                new CreateRefundRequest(money("200"), "Late delivery"), key));
    }

    @Test
    void refund_needsAPaidPayment_ofTheSameMerchant() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser other = newUser();
        registerMerchant(other);
        TestUser customer = newUser();
        topUp(customer, "500");

        PaymentDto unpaid = createPayment(owner, "100");
        assertError(ErrorCode.PAYMENT_NOT_REFUNDABLE, () -> refund(owner, unpaid.reference(), "50"));

        PaymentDto cancelled = createPayment(owner, "100");
        paymentRequestService.cancel(merchantIdOf(owner), cancelled.reference());
        assertError(ErrorCode.PAYMENT_NOT_REFUNDABLE, () -> refund(owner, cancelled.reference(), "50"));

        PaymentDto paid = paidPayment(owner, customer, "100");
        assertError(ErrorCode.PAYMENT_NOT_FOUND, () -> refund(other, paid.reference(), "50"));
        assertError(ErrorCode.PAYMENT_NOT_FOUND, () -> refund(owner, "PAY-AAAAAAAAAAAA", "50"));
    }

    @Test
    void refund_reachesACustomerWhoseWalletIsFrozen() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");
        jdbc.update("UPDATE wallets SET status = 'FROZEN' WHERE user_id = ?", customer.id());

        refund(owner, payment.reference(), "100");

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertLedgerIsSound();
    }

    @Test
    void refund_doesNotGiveTheFeeBack() {
        TestUser owner = newUser();
        registerMerchant(owner);
        topUp(owner, "100");
        TestUser customer = newUser();
        topUp(customer, "1000");

        PaymentDto payment;
        setPaymentFee("2.50", "1.00");
        try {
            payment = createPayment(owner, "200");           // fee 6.00, the merchant receives 194.00
        } finally {
            setPaymentFee("0", "0");
        }
        pay(customer, payment.reference());
        BigDecimal feeWalletAfterPayment = feeWalletBalance();

        // refunding the full 200 needs 200 in the merchant wallet, but only 194 arrived
        assertError(ErrorCode.INSUFFICIENT_MERCHANT_BALANCE, () -> refund(owner, payment.reference(), "200"));

        depositToMerchant(owner, "10");
        refund(owner, payment.reference(), "200");

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("1000");          // the customer got everything back
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("4.00");          // 194 + 10 - 200
        assertThat(feeWalletBalance()).isEqualByComparingTo(feeWalletAfterPayment); // the platform keeps its fee
        assertLedgerIsSound();
    }

    @Test
    void aRefundKeyNeverCollidesWithTheOwnersPersonalKeys() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        topUp(owner, "100");
        PaymentDto payment = paidPayment(owner, customer, "300");
        String sharedKey = newKey();

        // the owner uses a key for a personal top-up ...
        moneyService.topUp(owner.id(), owner.cardId(), money("50"), sharedKey);

        // ... and the merchant server happens to pick the very same string for a refund
        refundService.create(merchantIdOf(owner), payment.reference(),
                new CreateRefundRequest(money("100"), null), sharedKey);

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("150");

        // and the other way round: the owner can still replay the top-up with the same key
        var replayed = moneyService.topUp(owner.id(), owner.cardId(), money("50"), sharedKey);
        assertThat(replayed.type()).isEqualTo(TransactionType.TOPUP);
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("150");     // not topped up twice
    }
}