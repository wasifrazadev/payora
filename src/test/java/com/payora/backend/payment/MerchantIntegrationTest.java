package com.payora.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.merchant.MerchantStatus;
import com.payora.backend.merchant.dto.MerchantResponseDto;
import com.payora.backend.merchant.dto.MerchantTransferRequest;
import com.payora.backend.merchant.dto.RegisterMerchantRequest;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;
import com.payora.backend.transaction.FlowDirection;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.transaction.dto.TransactionItemDto;
import com.payora.backend.transaction.dto.TransactionResponseDto;

class MerchantIntegrationTest extends AbstractIntegrationTest {

    @Test
    void register_createsAnActiveMerchantWithItsOwnZeroBalanceWallet() {
        TestUser owner = newUser();
        registerMerchant(owner);

        MerchantResponseDto merchant = merchantService.getMine(owner.id());

        assertThat(merchant.status()).isEqualTo(MerchantStatus.ACTIVE);     // test profile mein auto-approve on hai
        assertThat(merchant.wallet().balance()).isEqualByComparingTo("0");
        assertThat(merchant.wallet().currency()).isEqualTo("PKR");
        // do alag wallet: personal aur merchant
        assertThat(scalar("SELECT count(*) FROM wallets WHERE user_id = ?", owner.id())).isEqualTo(1);
        assertThat(scalar("SELECT count(*) FROM wallets WHERE merchant_id = ? AND type = 'MERCHANT'",
                merchantIdOf(owner))).isEqualTo(1);
    }

    @Test
    void register_rejectsASecondMerchantDuplicateNamesAndReservedNames() {
        TestUser a = newUser();
        TestUser b = newUser();
        String name = "Books " + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        merchantService.register(a.id(), new RegisterMerchantRequest(name, "books@test.com", null, null));

        assertError(ErrorCode.MERCHANT_ALREADY_EXISTS, () -> merchantService.register(a.id(),
                new RegisterMerchantRequest("Another " + name, "x@test.com", null, null)));
        // naam ka case aur extra spaces se farq nahi padta
        assertError(ErrorCode.BUSINESS_NAME_TAKEN, () -> merchantService.register(b.id(),
                new RegisterMerchantRequest(name.toUpperCase().replace(" ", "   "), "y@test.com", null, null)));
        assertError(ErrorCode.BUSINESS_NAME_TAKEN, () -> merchantService.register(b.id(),
                new RegisterMerchantRequest("Payora Official Store", "z@test.com", null, null)));
    }

    @Test
    void deposit_movesMoneyFromThePersonalWalletToTheMerchantWallet() {
        TestUser owner = newUser();
        topUp(owner, "1000");
        registerMerchant(owner);

        TransactionResponseDto result = depositToMerchant(owner, "400");

        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.type()).isEqualTo(TransactionType.MERCHANT_DEPOSIT);
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("600");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("400");

        TransactionItemDto item = history(owner).get(0);
        assertThat(item.direction()).isEqualTo(FlowDirection.OUT);
        assertThat(item.balanceAfter()).isEqualByComparingTo("600");
        assertThat(item.counterparty().type()).isEqualTo("MERCHANT");
        assertThat(item.counterparty().name()).isEqualTo(merchantService.getMine(owner.id()).businessName());
        assertLedgerIsSound();
    }

    @Test
    void withdraw_movesMoneyBack_butNeverMoreThanTheMerchantHas() {
        TestUser owner = newUser();
        topUp(owner, "1000");
        registerMerchant(owner);
        depositToMerchant(owner, "400");

        withdrawFromMerchant(owner, "150");
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("250");
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("750");

        assertError(ErrorCode.INSUFFICIENT_BALANCE, () -> withdrawFromMerchant(owner, "500"));
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("250");
        assertThat(history(owner).get(0).direction()).isEqualTo(FlowDirection.IN);   // nakam wali ka koi nishan nahi
        assertLedgerIsSound();
    }

    @Test
    void deposit_withTheSameKeyTwice_movesMoneyOnlyOnce() {
        TestUser owner = newUser();
        topUp(owner, "1000");
        registerMerchant(owner);
        String key = newKey();
        var request = new MerchantTransferRequest(money("100"), PIN);

        var first = moneyService.depositToMerchant(owner.id(), request, key);
        var second = moneyService.depositToMerchant(owner.id(), request, key);

        assertThat(second.reference()).isEqualTo(first.reference());
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("100");
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("900");
    }

    @Test
    void parallelWithdrawalsFromTheMerchantWallet_neverOverdraw() {
        TestUser owner = newUser();
        topUp(owner, "1000");
        registerMerchant(owner);
        depositToMerchant(owner, "1000");

        // 10 withdrawals, har ek 300: merchant wallet mein sirf 3 ke liye paisa hai
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> rawMerchantMove(TransactionType.MERCHANT_WITHDRAWAL, owner, "300"));
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results, ErrorCode.INSUFFICIENT_BALANCE)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(3);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("100");
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("900");
        assertLedgerIsSound();
    }

    @Test
    void parallelDepositsAndWithdrawals_neverDeadlock() {
        TestUser owner = newUser();
        topUp(owner, "2000");
        registerMerchant(owner);
        depositToMerchant(owner, "1000");

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            tasks.add(() -> rawMerchantMove(TransactionType.MERCHANT_DEPOSIT, owner, "10"));
            tasks.add(() -> rawMerchantMove(TransactionType.MERCHANT_WITHDRAWAL, owner, "10"));
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(30);
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("1000");
        assertThat(balanceOf(owner.id())).isEqualByComparingTo("1000");
        assertLedgerIsSound();
    }
}