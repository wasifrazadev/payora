package com.payora.backend.wallet;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

class WalletTest {

    private Wallet userWallet() {
        return Wallet.forUser(1, "123456789012", "PKR");
    }

    @Test
    void userWallet_cannotGoBelowZero_andBalanceStaysUntouched() {
        Wallet wallet = userWallet();
        wallet.credit(new BigDecimal("100.00"));

        assertThatThrownBy(() -> wallet.debit(new BigDecimal("100.01")))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_BALANCE));
        assertThat(wallet.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void userWallet_canSpendExactlyItsBalance() {
        Wallet wallet = userWallet();
        wallet.credit(new BigDecimal("100.00"));
        wallet.debit(new BigDecimal("100.00"));
        assertThat(wallet.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void amountWithMoreThanTwoDecimals_isRejected() {
        assertThatThrownBy(() -> userWallet().credit(new BigDecimal("1.005")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void frozenWallet_cannotCredit_butAHeldRefundStillComesBack() {
        Wallet wallet = userWallet();
        ReflectionTestUtils.setField(wallet, "status", WalletStatus.FROZEN);

        assertThatThrownBy(() -> wallet.credit(new BigDecimal("10.00")))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.WALLET_NOT_ACTIVE));

        wallet.creditRefund(new BigDecimal("10.00"));          // user ka apna rok kar rakha hua paisa
        assertThat(wallet.getBalance()).isEqualByComparingTo("10.00");
    }

    @Test
    void systemWallet_isAllowedToGoNegative() {
        Wallet gateway = userWallet();
        ReflectionTestUtils.setField(gateway, "type", WalletType.SYSTEM);

        gateway.debit(new BigDecimal("100.00"));
        assertThat(gateway.getBalance()).isEqualByComparingTo("-100.00");
    }

    @Test
    void merchantWallet_cannotGoBelowZero() {
        Wallet wallet = Wallet.forMerchant(1L, "123456789012", "PKR");

        assertThatThrownBy(() -> wallet.debit(new BigDecimal("1.00")))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_BALANCE));
    }
}