package com.payora.backend.wallet;

import java.math.BigDecimal;
import java.time.Instant;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

import jakarta.persistence.*;

@Entity
@Table(name = "wallets")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", updatable = false)
    private Integer userId;

    @Column(name = "merchant_id", updatable = false)
    private Long merchantId;

    @Column(name = "system_code", length = 30, updatable = false)
    private String systemCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private WalletType type;

    @Column(name = "wallet_number", nullable = false, unique = true, length = 20, updatable = false)
    private String walletNumber;

    @Column(nullable = false, length = 10, updatable = false)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WalletStatus status = WalletStatus.ACTIVE;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Wallet() {
    }

    public static Wallet forUser(Integer userId, String walletNumber, String currency) {
        Wallet w = new Wallet();
        w.userId = userId;
        w.type = WalletType.USER;
        w.walletNumber = walletNumber;
        w.currency = currency;
        return w;
    }

    public static Wallet forMerchant(Long merchantId, String walletNumber, String currency) {
        Wallet w = new Wallet();
        w.merchantId = merchantId;
        w.type = WalletType.MERCHANT;
        w.walletNumber = walletNumber;
        w.currency = currency;
        return w;
    }

    public boolean isActive() { 
        return status == WalletStatus.ACTIVE; 
    }

    /** Only method for credit/topup */
    public void credit(BigDecimal amount) {
        checkAmount(amount);
        requireActive();
        balance = balance.add(amount);
    }

    /** Only method for debit */
    public void debit(BigDecimal amount) {
        checkAmount(amount);
        requireActive();
        if (type != WalletType.SYSTEM && balance.compareTo(amount) < 0) {
            throw new AppException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        balance = balance.subtract(amount);
    }

    public void creditRefund(BigDecimal amount) {
        checkAmount(amount);
        if (status == WalletStatus.CLOSED) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        balance = balance.add(amount);
    }

    private void checkAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2) {
            throw new IllegalArgumentException("Amount must be positive with at most 2 decimals");
        }
    }

    private void requireActive() {
        if (status != WalletStatus.ACTIVE) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Integer getUserId() {
        return userId;
    }


    public Long getMerchantId() { 
        return merchantId; 
    }

    public String getSystemCode() {
        return systemCode;
    }

    public WalletType getType() {
        return type;
    }

    public String getWalletNumber() {
        return walletNumber;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public WalletStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
