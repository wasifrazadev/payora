package com.payora.backend.payment;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import static org.assertj.core.api.Assertions.assertThat;

class TopUpIntegrationTest extends AbstractIntegrationTest {

    @Test
    void topUp_increasesBalance_andWritesABalancedLedger() {
        TestUser user = newUser();

        TransactionResponseDto result = topUp(user, "1000");

        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(balanceOf(user.id())).isEqualByComparingTo("1000");
        // one top-up = ledger rows: GATEWAY debit, user credit
        assertThat(scalar("""
                SELECT count(*) FROM ledger_entries le JOIN transactions t ON t.id = le.transaction_id
                WHERE t.created_by = ?""", user.id())).isEqualTo(2);
        assertLedgerIsSound();
    }

    @Test
    void topUp_withTheSameKeyTwice_movesMoneyOnlyOnce() {
        TestUser user = newUser();
        String key = newKey();

        var first = moneyService.topUp(user.id(), user.cardId(), money("500"), key);
        var second = moneyService.topUp(user.id(), user.cardId(), money("500"), key);

        assertThat(second.reference()).isEqualTo(first.reference());
        assertThat(balanceOf(user.id())).isEqualByComparingTo("500");
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ?", user.id())).isEqualTo(1);

        // same key diff amount
        assertError(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                () -> moneyService.topUp(user.id(), user.cardId(), money("999"), key));
    }

    @Test
    void topUp_withADeclinedCard_failsWithoutMovingMoney() {
        TestUser user = newUser();
        Long declinedCard = linkCard(user.id(), DECLINED_CARD);
        String key = newKey();

        assertError(ErrorCode.CARD_DECLINED,
                () -> moneyService.topUp(user.id(), declinedCard, money("500"), key));

        assertThat(balanceOf(user.id())).isEqualByComparingTo("0");
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ? AND status = 'FAILED'",
                user.id())).isEqualTo(1);
        assertThat(scalar("""
                SELECT count(*) FROM ledger_entries le JOIN wallets w ON w.id = le.wallet_id
                WHERE w.user_id = ?""", user.id())).isZero();

        // same key again: same replay
        assertError(ErrorCode.CARD_DECLINED,
                () -> moneyService.topUp(user.id(), declinedCard, money("500"), key));
        assertThat(scalar("SELECT count(*) FROM transactions WHERE created_by = ?", user.id())).isEqualTo(1);
    }
}