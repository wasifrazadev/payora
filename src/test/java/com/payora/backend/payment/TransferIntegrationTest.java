package com.payora.backend.payment;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.payment.dto.TransferRequest;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.transaction.FlowDirection;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.dto.TransactionItemDto;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import static org.assertj.core.api.Assertions.assertThat;

class TransferIntegrationTest extends AbstractIntegrationTest {

    @Test
    void transfer_movesMoney_andBothHistoriesAgreeWithTheWalletBalance() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "1000");

        TransactionResponseDto result = transfer(a, b, "300");

        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(balanceOf(a.id())).isEqualByComparingTo("700");
        assertThat(balanceOf(b.id())).isEqualByComparingTo("300");

        TransactionItemDto fromA = history(a).get(0);
        assertThat(fromA.direction()).isEqualTo(FlowDirection.OUT);
        assertThat(fromA.balanceAfter()).isEqualByComparingTo("700");
        assertThat(fromA.counterparty().username()).isEqualTo(b.username());

        TransactionItemDto fromB = history(b).get(0);
        assertThat(fromB.direction()).isEqualTo(FlowDirection.IN);
        assertThat(fromB.balanceAfter()).isEqualByComparingTo("300");

        assertLedgerIsSound();
    }

    @Test
    void transfer_withInsufficientBalance_leavesNoTrace() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "100");

        assertError(ErrorCode.INSUFFICIENT_BALANCE, () -> transfer(a, b, "500"));

        assertThat(balanceOf(a.id())).isEqualByComparingTo("100");
        assertThat(balanceOf(b.id())).isEqualByComparingTo("0");

        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND type = 'TRANSFER'",
                a.id())).isZero();
        assertLedgerIsSound();
    }

    @Test
    void aWrongPin_isCounted_evenThoughTheRequestFailed() {
        TestUser a = newUser();
        TestUser b = newUser();
        topUp(a, "100");

        for (int i = 0; i < 3; i++) {
            assertError(ErrorCode.INVALID_PIN, () -> moneyService.transfer(
                    a.id(), new TransferRequest(b.username(), money("10"), null, "111222"), newKey()));
        }

        assertThat(scalar("SELECT failed_attempts FROM user_pins WHERE user_id = ?", a.id())).isEqualTo(3);

        transfer(a, b, "10");
        assertThat(scalar("SELECT failed_attempts FROM user_pins WHERE user_id = ?", a.id())).isZero();
    }

    @Test
    void transfer_rejectsYourselfAndUnknownReceivers() {
        TestUser a = newUser();
        topUp(a, "100");

        assertError(ErrorCode.SELF_TRANSFER_NOT_ALLOWED, () -> transfer(a, a, "10"));
        assertError(ErrorCode.RECEIVER_NOT_FOUND, () -> moneyService.transfer(
                a.id(), new TransferRequest("nobody_here_123", money("10"), null, PIN), newKey()));
    }
}