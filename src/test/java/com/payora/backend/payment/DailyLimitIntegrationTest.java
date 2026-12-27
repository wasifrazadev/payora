package com.payora.backend.payment;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;

@TestPropertySource(properties = {
        "app.limits.daily-transfer=1000.00",
        "app.limits.daily-withdraw=1000.00"
})
class DailyLimitIntegrationTest extends AbstractIntegrationTest {

    @Test
    void transfers_stopAtTheDailyLimit() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "3000");

        transfer(a, b, "600");
        assertError(ErrorCode.DAILY_LIMIT_EXCEEDED, () -> transfer(a, b, "600"));
        transfer(a, b, "400");
        assertError(ErrorCode.DAILY_LIMIT_EXCEEDED, () -> transfer(a, b, "10"));

        assertThat(balanceOf(a.id())).isEqualByComparingTo("2000");
        assertLedgerIsSound();
    }

    @Test
    void parallelTransfers_cannotCrossTheDailyLimit() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "5000");

        // 5 transfers, each 300, limit 1000
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> rawTransfer(a, b, "300"));
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.DAILY_LIMIT_EXCEEDED)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(3);
        assertThat(balanceOf(a.id())).isEqualByComparingTo("4100");
    }

    @Test
    void failedWithdrawals_doNotUseUpTheLimit() {
        TestUser user = newUser();
        topUp(user, "1500");
        Long declinedCard = linkCard(user.id(), DECLINED_CARD);

        assertError(ErrorCode.PAYOUT_FAILED, () -> withdraw(user, declinedCard, "800"));

        withdraw(user, user.cardId(), "1000");
        assertThat(balanceOf(user.id())).isEqualByComparingTo("500");
        assertLedgerIsSound();
    }

    @Test
    void payments_shareTheDailyLimitWithTransfers() {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser customer = newUser();
        TestUser friend = newUser();
        topUp(customer, "3000");

        transfer(customer, friend, "600");
        PaymentDto tooMuch = createPayment(owner, "600");
        assertError(ErrorCode.DAILY_LIMIT_EXCEEDED, () -> pay(customer, tooMuch.reference()));

        PaymentDto fits = createPayment(owner, "400");
        pay(customer, fits.reference());                         // exactly the remaining limit

        assertThat(balanceOf(customer.id())).isEqualByComparingTo("2000");
        assertLedgerIsSound();
    }
}