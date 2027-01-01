package com.payora.backend.virtualcard;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

import jakarta.persistence.*;

@Entity
@Table(name = "virtual_cards")
public class VirtualCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, updatable = false)
    private String reference;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Integer userId;

    @Column(length = 30)
    private String label;

    @Column(name = "holder_name", nullable = false, length = 26, updatable = false)
    private String holderName;

    @Column(nullable = false, length = 4, updatable = false)
    private String last4;

    @Column(name = "number_encrypted", nullable = false, length = 255, updatable = false)
    private String numberEncrypted;

    @Column(name = "number_hash", nullable = false, length = 64, updatable = false)
    private String numberHash;

    @Column(name = "expiry_month", nullable = false, updatable = false)
    private int expiryMonth;

    @Column(name = "expiry_year", nullable = false, updatable = false)
    private int expiryYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VirtualCardStatus status;

    @Column(name = "per_transaction_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal perTransactionLimit;

    @Column(name = "daily_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyLimit;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VirtualCard() {
    }

    public static VirtualCard issue(String reference, Integer userId, String label, String holderName, String last4,
            String numberEncrypted, String numberHash, YearMonth expiry,
            BigDecimal perTransactionLimit, BigDecimal dailyLimit) {
        VirtualCard c = new VirtualCard();
        c.reference = reference;
        c.userId = userId;
        c.label = label;
        c.holderName = holderName;
        c.last4 = last4;
        c.numberEncrypted = numberEncrypted;
        c.numberHash = numberHash;
        c.expiryMonth = expiry.getMonthValue();
        c.expiryYear = expiry.getYear();
        c.status = VirtualCardStatus.ACTIVE;
        c.perTransactionLimit = perTransactionLimit;
        c.dailyLimit = dailyLimit;
        return c;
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

    // ---------------- state changes ----------------

    /** Freezing a frozen card changes nothing. */
    public void freeze() {
        requireNotCancelled();
        status = VirtualCardStatus.FROZEN;
    }

    public void unfreeze() {
        requireNotCancelled();
        status = VirtualCardStatus.ACTIVE;
    }

    /** Final. Cancelling a cancelled card changes nothing. */
    public void cancel(Instant now) {
        if (status != VirtualCardStatus.CANCELLED) {
            status = VirtualCardStatus.CANCELLED;
            cancelledAt = now;
        }
    }

    public void updateLimits(BigDecimal perTransaction, BigDecimal daily) {
        requireNotCancelled();
        this.perTransactionLimit = perTransaction;
        this.dailyLimit = daily;
    }

    // ---------------- checks ----------------

    /** Throws the error that explains why this card cannot pay right now. */
    public void requireUsable(Instant now) {
        switch (status) {
            case CANCELLED -> throw cancelled();
            case FROZEN -> throw new AppException(ErrorCode.VIRTUAL_CARD_FROZEN);
            case ACTIVE -> {
            }
        }
        if (isExpired(now)) {
            throw new AppException(ErrorCode.CARD_EXPIRED);
        }
    }

    public boolean isExpired(Instant now) {
        return YearMonth.of(expiryYear, expiryMonth).isBefore(YearMonth.from(now.atZone(ZoneOffset.UTC)));
    }

    public boolean matchesExpiry(int month, int year) {
        return expiryMonth == month && expiryYear == year;
    }

    // ---------------- brute force protection ----------------

    public boolean isLockedOut(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void registerFailure(int maxAttempts, Duration lockFor, Instant now) {
        failedAttempts++;
        if (failedAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockFor);
            failedAttempts = 0; // after the lock ends the card gets a fresh set of tries
        }
    }

    public void registerSuccess() {
        failedAttempts = 0;
        lockedUntil = null;
    }

    private void requireNotCancelled() {
        if (status == VirtualCardStatus.CANCELLED) {
            throw cancelled();
        }
    }

    private static AppException cancelled() {
        return new AppException(ErrorCode.INVALID_VIRTUAL_CARD_STATE, "This card has been cancelled");
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getLabel() {
        return label;
    }

    public String getHolderName() {
        return holderName;
    }

    public String getLast4() {
        return last4;
    }

    public String getNumberEncrypted() {
        return numberEncrypted;
    }

    public int getExpiryMonth() {
        return expiryMonth;
    }

    public int getExpiryYear() {
        return expiryYear;
    }

    public VirtualCardStatus getStatus() {
        return status;
    }

    public BigDecimal getPerTransactionLimit() {
        return perTransactionLimit;
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}