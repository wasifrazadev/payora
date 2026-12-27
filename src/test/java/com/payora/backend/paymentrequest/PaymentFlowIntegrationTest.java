package com.payora.backend.paymentrequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.transaction.FlowDirection;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.transaction.dto.TransactionItemDto;

class PaymentFlowIntegrationTest extends AbstractIntegrationTest {

    @Test
    void pay_movesMoneyFromTheCustomerToTheMerchant_andMarksThePaymentPaid() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = createPayment(owner, "300");

        PaymentReceiptDto receipt = pay(customer, payment.reference());

        assertThat(receipt.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(receipt.paymentReference()).isEqualTo(payment.reference());
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("300");
        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.PAID);

        TransactionItemDto item = history(customer).get(0);
        assertThat(item.type()).isEqualTo(TransactionType.PAYMENT);
        assertThat(item.direction()).isEqualTo(FlowDirection.OUT);
        assertThat(item.balanceAfter()).isEqualByComparingTo("700");
        assertThat(item.counterparty().type()).isEqualTo("MERCHANT");
        assertLedgerIsSound();
    }

    @Test
    void pay_withAFee_sendsTheFeeToTheFeeWallet_usingTheFeeFromCreationTime() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");

        PaymentDto payment;
        setPaymentFee("2.50", "1.00");
        try {
            payment = createPayment(owner, "200");
        } finally {
            setPaymentFee("0", "0");               // the fee changes before the customer pays
        }
        assertThat(payment.fee()).isEqualByComparingTo("6.00");
        assertThat(payment.netAmount()).isEqualByComparingTo("194.00");

        BigDecimal feeWalletBefore = feeWalletBalance();
        pay(customer, payment.reference());

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("800");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("194.00");
        assertThat(feeWalletBalance().subtract(feeWalletBefore)).isEqualByComparingTo("6.00");
        assertThat(scalar("""
                SELECT count(*) FROM ledger_entries le JOIN transactions t ON t.id = le.transaction_id
                WHERE t.created_by = ? AND t.type = 'PAYMENT'""", customer.id())).isEqualTo(3);
        assertLedgerIsSound();
    }

    @Test
    void createPayment_rejectsAmountsThatTheFeeWouldSwallow() {
        TestUser owner = newUser();
        registerMerchant(owner);

        setPaymentFee("0", "5.00");
        try {
            assertError(ErrorCode.INVALID_AMOUNT, () -> createPayment(owner, "5"));
        } finally {
            setPaymentFee("0", "0");
        }
    }

    @Test
    void pay_withTheSameKeyTwice_chargesOnlyOnce() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = createPayment(owner, "300");
        String key = newKey();

        var first = checkoutService.pay(customer.id(), payment.reference(), PIN, key);
        var second = checkoutService.pay(customer.id(), payment.reference(), PIN, key);

        assertThat(second.transactionReference()).isEqualTo(first.transactionReference());
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND type = 'PAYMENT'",
                customer.id())).isEqualTo(1);
    }

    @Test
    void aPaidPayment_cannotBePaidAgain() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = createPayment(owner, "300");
        pay(customer, payment.reference());

        assertError(ErrorCode.PAYMENT_ALREADY_PAID, () -> pay(customer, payment.reference()));

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
    }

    @Test
    void theOwner_cannotPayTheirOwnMerchant() {
        TestUser owner = newUser();
        registerMerchant(owner);
        topUp(owner, "500");
        PaymentDto payment = createPayment(owner, "100");

        assertError(ErrorCode.OWN_MERCHANT_PAYMENT, () -> pay(owner, payment.reference()));

        assertThat(balanceOf(owner.id())).isEqualByComparingTo("500");
    }

    @Test
    void anExpiredPayment_cannotBePaid_andTheJobWritesTheStatus() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "500");
        PaymentDto payment = createPayment(owner, "100");

        jdbc.update("UPDATE payment_requests SET expires_at = now() - interval '1 minute' WHERE reference = ?",
                payment.reference());

        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.EXPIRED);                       // visible immediately
        assertError(ErrorCode.PAYMENT_EXPIRED, () -> pay(customer, payment.reference()));

        paymentRequestService.expireStale();                             // what the background job does
        assertThat(scalar("SELECT count(*) FROM payment_requests WHERE reference = ? AND status = 'EXPIRED'",
                payment.reference())).isEqualTo(1);
    }

    @Test
    void aCancelledPayment_cannotBePaid_andAPaidOneCannotBeCancelled() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        TestUser customer = newUser();
        topUp(customer, "500");

        PaymentDto toCancel = createPayment(owner, "100");
        paymentRequestService.cancel(merchantId, toCancel.reference());
        assertError(ErrorCode.PAYMENT_CANCELLED, () -> pay(customer, toCancel.reference()));

        PaymentDto toPay = createPayment(owner, "100");
        pay(customer, toPay.reference());
        assertError(ErrorCode.PAYMENT_NOT_CANCELLABLE, () -> paymentRequestService.cancel(merchantId, toPay.reference()));
    }

    @Test
    void pay_withTooLittleBalance_leavesThePaymentOpenForALaterTry() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "100");
        PaymentDto payment = createPayment(owner, "300");

        assertError(ErrorCode.INSUFFICIENT_BALANCE, () -> pay(customer, payment.reference()));

        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.CREATED);
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND type = 'PAYMENT'",
                customer.id())).isZero();

        topUp(customer, "500");
        pay(customer, payment.reference());                              // now it works
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("300");
        assertLedgerIsSound();
    }

    @Test
    void pay_withAWrongPin_changesNothing() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "500");
        PaymentDto payment = createPayment(owner, "100");

        assertError(ErrorCode.INVALID_PIN,
                () -> checkoutService.pay(customer.id(), payment.reference(), "111222", newKey()));

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("500");
        assertThat(paymentRequestService.get(merchantIdOf(owner), payment.reference()).status())
                .isEqualTo(PaymentStatus.CREATED);
    }
}