package com.payora.backend.refund;

import java.math.BigDecimal;
import java.time.Instant;

import com.payora.backend.common.References;
import com.payora.backend.paymentrequest.PaymentRequest;
import com.payora.backend.transaction.Transaction;

import jakarta.persistence.*;

@Entity
@Table(name = "refunds")
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, updatable = false)
    private String reference;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private Long paymentId;

    @Column(name = "payment_reference", nullable = false, length = 20, updatable = false)
    private String paymentReference;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private Long merchantId;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private Long transactionId;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(length = 255, updatable = false)
    private String reason;

    @Column(name = "idempotency_key", nullable = false, length = 64, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Refund() {
    }

    public static Refund create(PaymentRequest payment, Transaction txn, BigDecimal amount, String reason,
            String idempotencyKey, String fingerprint) {
        Refund r = new Refund();
        r.reference = References.generate("RFD-");
        r.paymentId = payment.getId();
        r.paymentReference = payment.getReference();
        r.merchantId = payment.getMerchantId();
        r.transactionId = txn.getId();
        r.amount = amount;
        r.currency = payment.getCurrency();
        r.reason = reason;
        r.idempotencyKey = idempotencyKey;
        r.requestFingerprint = fingerprint;
        return r;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getReason() {
        return reason;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}