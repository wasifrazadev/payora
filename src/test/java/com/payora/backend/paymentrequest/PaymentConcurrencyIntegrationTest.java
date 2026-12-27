package com.payora.backend.paymentrequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;

class PaymentConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Test
    void manyCustomersPayTheSamePayment_onlyOneSucceeds() {
        TestUser owner = newUser();
        registerMerchant(owner);
        PaymentDto payment = createPayment(owner, "300");

        List<TestUser> customers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            TestUser customer = newUser();
            topUp(customer, "500");
            customers.add(customer);
        }

        List<Callable<String>> tasks = new ArrayList<>();
        for (TestUser customer : customers) {
            tasks.add(() -> checkoutService.pay(customer.id(), payment.reference(), PIN, newKey()).paymentReference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.PAYMENT_ALREADY_PAID)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(1);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("300");
        BigDecimal customersTotal = customers.stream().map(c -> balanceOf(c.id())).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(customersTotal).isEqualByComparingTo("2700");          // 6 x 500 minus the one payment
        assertLedgerIsSound();
    }

    @Test
    void theSameKeyInParallel_chargesTheCustomerOnce_andEveryoneGetsTheSameReceipt() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = createPayment(owner, "300");
        String key = newKey();

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> checkoutService.pay(customer.id(), payment.reference(), PIN, key).transactionReference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().map(o -> o.value()).distinct().count()).isEqualTo(1);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo("700");
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND type = 'PAYMENT'",
                customer.id())).isEqualTo(1);
        assertLedgerIsSound();
    }

    @Test
    void payingAndCancellingAtTheSameTime_neverEndsHalfWay() {
        TestUser owner = newUser();
        registerMerchant(owner);
        Long merchantId = merchantIdOf(owner);
        TestUser customer = newUser();
        topUp(customer, "1000");

        int paidRounds = 0;
        for (int round = 0; round < 5; round++) {
            PaymentDto payment = createPayment(owner, "100");
            var results = Concurrent.runTogether(List.<Callable<String>>of(
                    () -> pay(customer, payment.reference()).status().name(),
                    () -> paymentRequestService.cancel(merchantId, payment.reference()).status().name()));

            assertThat(Concurrent.unexpected(results,
                    ErrorCode.PAYMENT_CANCELLED, ErrorCode.PAYMENT_NOT_CANCELLABLE)).isEmpty();

            PaymentStatus finalStatus = paymentRequestService.get(merchantId, payment.reference()).status();
            assertThat(finalStatus).isIn(PaymentStatus.PAID, PaymentStatus.CANCELLED);
            if (finalStatus == PaymentStatus.PAID) {
                paidRounds++;
            }
        }

        // Money moved exactly for the payments that ended as PAID, and for no others
        BigDecimal expected = new BigDecimal(paidRounds * 100);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo(expected);
        assertThat(balanceOf(customer.id())).isEqualByComparingTo(new BigDecimal(1000).subtract(expected));
        assertLedgerIsSound();
    }
}