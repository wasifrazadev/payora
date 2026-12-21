package com.payora.backend.payment;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.payment.dto.TransferRequest;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;

class ConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Test
    void parallelTransfers_neverSpendMoreThanTheBalance() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "1000");

        // 10 transfers, each 300: sufficent balance for 3 only
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> rawTransfer(a, b, "300"));
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.INSUFFICIENT_BALANCE)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(3);
        assertThat(balanceOf(a.id())).isEqualByComparingTo("100");
        assertThat(balanceOf(b.id())).isEqualByComparingTo("900");
        assertLedgerIsSound();
    }

    @Test
    void parallelOppositeTransfers_neverDeadlock() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "1000");
        topUp(b, "1000");

        // 15 transfers A->B and 15 B->A, simultenously
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            tasks.add(() -> rawTransfer(a, b, "10"));
            tasks.add(() -> rawTransfer(b, a, "10"));
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(30);
        assertThat(balanceOf(a.id())).isEqualByComparingTo("1000");
        assertThat(balanceOf(b.id())).isEqualByComparingTo("1000");
        assertLedgerIsSound();
    }

    @Test
    void parallelTopUps_allSucceed_andTheBalanceAddsUp() {
        TestUser user = newUser();

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> moneyService.topUp(user.id(), user.cardId(), money("100"), newKey()).reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(20);
        assertThat(balanceOf(user.id())).isEqualByComparingTo("2000");
        assertLedgerIsSound();
    }

    @Test
    void sameKeyInParallel_movesMoneyOnlyOnce() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "1000");
        String key = newKey();

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> moneyService.transfer(
                    a.id(), new TransferRequest(b.username(), money("100"), null, PIN), key).reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().map(o -> o.value()).distinct().count()).isEqualTo(1);
        assertThat(balanceOf(a.id())).isEqualByComparingTo("900");
        assertThat(balanceOf(b.id())).isEqualByComparingTo("100");
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND type = 'TRANSFER'",
                a.id())).isEqualTo(1);
        assertLedgerIsSound();
    }

    @Test
    void parallelWrongPins_lockTheAccountAfterExactlyFiveAttempts() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "100");

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> moneyService.transfer(
                    a.id(), new TransferRequest(b.username(), money("10"), null, "111222"), newKey()).reference());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.INVALID_PIN, ErrorCode.PIN_LOCKED)).isEmpty();
        assertThat(results.stream().filter(o -> o.code() == ErrorCode.INVALID_PIN).count()).isEqualTo(4);
        assertThat(results.stream().filter(o -> o.code() == ErrorCode.PIN_LOCKED).count()).isEqualTo(16);
        assertThat(scalar("SELECT count(*) FROM user_pins WHERE user_id = ? AND locked_until IS NOT NULL",
                a.id())).isEqualTo(1);

        assertError(ErrorCode.PIN_LOCKED, () -> transfer(a, b, "10"));
        assertThat(balanceOf(a.id())).isEqualByComparingTo("100");
    }
}