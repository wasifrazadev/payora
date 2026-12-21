package com.payora.backend.payment;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import static org.assertj.core.api.Assertions.assertThat;

class WithdrawIntegrationTest extends AbstractIntegrationTest {

    @Test
    void withdraw_reducesTheBalance() {
        TestUser user = newUser();
        topUp(user, "1000");

        TransactionResponseDto result = withdraw(user, user.cardId(), "400");

        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(balanceOf(user.id())).isEqualByComparingTo("600");
        assertLedgerIsSound();
    }

    @Test
    void withdraw_whenThePayoutFails_refundsWithReverseEntries() {
        TestUser user = newUser();
        topUp(user, "500");
        Long declinedCard = linkCard(user.id(), DECLINED_CARD);

        assertError(ErrorCode.PAYOUT_FAILED, () -> withdraw(user, declinedCard, "300"));

        assertThat(balanceOf(user.id())).isEqualByComparingTo("500"); 
        assertThat(scalar("""
                SELECT count(*) FROM transactions
                WHERE created_by = ? AND type = 'WITHDRAWAL' AND status = 'FAILED'""", user.id())).isEqualTo(1);

        assertThat(scalar("""
                SELECT count(*) FROM ledger_entries le JOIN wallets w ON w.id = le.wallet_id
                WHERE w.user_id = ?""", user.id())).isEqualTo(3);
        assertLedgerIsSound();
    }
}