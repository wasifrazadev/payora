package com.payora.backend.transaction;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "transactions")
public class Transaction {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // O, 0, I, 1 (not added)
    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, updatable = false)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Integer createdBy;

    @Column(name = "idempotency_key", nullable = false, length = 64, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 200, updatable = false)
    private String requestFingerprint;

    @Column(name = "card_id", updatable = false)
    private Long cardId;

    @Column(name = "gateway_reference", length = 100)
    private String gatewayReference;

    @Column(name = "failure_code", length = 50)
    private String failureCode;

    @Column(name = "failure_message", length = 255)
    private String failureMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "receiver_id", updatable = false)
    private Integer receiverId;

    @Column(name = "merchant_id", updatable = false)
    private Long merchantId;

    @Column(length = 100, updatable = false)
    private String note;

    @Column(name = "virtual_card_id", updatable = false)
    private Long virtualCardId;

    protected Transaction() {
    }

    public static Transaction pendingTopUp(Integer userId, Long cardId, BigDecimal amount, String currency,
            String idempotencyKey, String fingerprint) {
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = TransactionType.TOPUP;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = userId;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        t.cardId = cardId;
        return t;
    }

    public static Transaction pendingWithdrawal(Integer userId, Long cardId, BigDecimal amount, String currency,
            String idempotencyKey, String fingerprint) {
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = TransactionType.WITHDRAWAL;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = userId;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        t.cardId = cardId;
        return t;
    }

    public static Transaction pendingTransfer(Integer senderId, Integer receiverId, BigDecimal amount,
            String currency, String note, String idempotencyKey, String fingerprint) {
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = TransactionType.TRANSFER;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = senderId;
        t.receiverId = receiverId;
        t.note = note;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        return t;
    }

    public static Transaction pendingMerchantMovement(TransactionType type, Integer ownerId, Long merchantId,
            BigDecimal amount, String currency, String idempotencyKey, String fingerprint) {
        if (type != TransactionType.MERCHANT_DEPOSIT && type != TransactionType.MERCHANT_WITHDRAWAL) {
            throw new IllegalArgumentException("Not a merchant movement: " + type);
        }
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = type;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = ownerId;
        t.merchantId = merchantId;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        return t;
    }

    public static Transaction pendingPayment(Integer payerId, Long merchantId, BigDecimal amount, String currency,
            String idempotencyKey, String fingerprint, Long virtualCardId) {
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = TransactionType.PAYMENT;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = payerId;
        t.merchantId = merchantId;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        t.virtualCardId = virtualCardId; // null when the payment came from the wallet
        return t;
    }

    public static Transaction pendingRefund(Integer ownerId, Integer customerId, Long merchantId,
            BigDecimal amount, String currency, String idempotencyKey, String fingerprint) {
        Transaction t = new Transaction();
        t.reference = generateReference();
        t.type = TransactionType.REFUND;
        t.status = TransactionStatus.PENDING;
        t.amount = amount;
        t.currency = currency;
        t.createdBy = ownerId;          // a transaction needs a user: the merchant owner stands for the merchant
        t.receiverId = customerId;      // the customer who gets the money back
        t.merchantId = merchantId;
        t.idempotencyKey = idempotencyKey;
        t.requestFingerprint = fingerprint;
        return t;
    }

    private static String generateReference() {
        StringBuilder sb = new StringBuilder("TXN-");
        for (int i = 0; i < 12; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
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

    public void markCompleted(String gatewayReference) {
        requirePending();
        this.status = TransactionStatus.COMPLETED;
        this.gatewayReference = gatewayReference;
    }

    public void markFailed(String code, String message) {
        requirePending();
        this.status = TransactionStatus.FAILED;
        this.failureCode = code;
        this.failureMessage = (message != null && message.length() > 255) ? message.substring(0, 255) : message;
    }

    private void requirePending() {
        if (status != TransactionStatus.PENDING) {
            throw new IllegalStateException("Transaction " + reference + " is already " + status);
        }
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public TransactionType getType() {
        return type;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Integer getCreatedBy() {
        return createdBy;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public Long getCardId() {
        return cardId;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getFailureMessage() {
        return failureMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Integer getReceiverId() {
        return receiverId;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public String getNote() {
        return note;
    }

    public Long getVirtualCardId() { 
        return virtualCardId; 
    }
}