package com.payora.backend.paymentrequest;

import java.math.BigDecimal;
import java.time.Instant;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.References;
import com.payora.backend.common.exception.AppException;

import jakarta.persistence.*;

@Entity
@Table(name = "payment_requests")
public class PaymentRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, updatable = false)
    private String reference;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private Long merchantId;

    @Column(name = "order_id", length = 100, updatable = false)
    private String orderId;

    @Column(nullable = false, length = 255, updatable = false)
    private String description;

    @Column(name = "return_url", length = 500, updatable = false)
    private String returnUrl;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "fee_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal feeAmount;

    @Column(name = "net_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal netAmount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 64, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "paid_by")
    private Integer paidBy;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "refunded_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @Column(name = "card_attempts", nullable = false)
    private int cardAttempts;

    protected PaymentRequest() {
    }

    public static PaymentRequest create(Long merchantId, String orderId, String description, String returnUrl,
            BigDecimal amount, BigDecimal fee, BigDecimal net, String currency,
            String idempotencyKey, String fingerprint, Instant expiresAt) {
        PaymentRequest p = new PaymentRequest();
        p.reference = References.generate("PAY-");
        p.merchantId = merchantId;
        p.orderId = orderId;
        p.description = description;
        p.returnUrl = returnUrl;
        p.amount = amount;
        p.feeAmount = fee;
        p.netAmount = net;
        p.currency = currency;
        p.status = PaymentStatus.CREATED;
        p.idempotencyKey = idempotencyKey;
        p.requestFingerprint = fingerprint;
        p.expiresAt = expiresAt;
        return p;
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

    /**
     * CREATED turns into EXPIRED the moment the expiry time passes, even before any
     * job has written it to the DB.
     */
    public PaymentStatus effectiveStatus(Instant now) {
        return (status == PaymentStatus.CREATED && !expiresAt.isAfter(now)) ? PaymentStatus.EXPIRED : status;
    }

    /**
     * Throws the specific error that explains why this payment cannot be paid right
     * now.
     */
    public void requirePayable(Instant now) {
        switch (effectiveStatus(now)) {
            case CREATED -> {
            }
            case PAID, PARTIALLY_REFUNDED, REFUNDED -> throw new AppException(ErrorCode.PAYMENT_ALREADY_PAID);
            case CANCELLED -> throw new AppException(ErrorCode.PAYMENT_CANCELLED);
            case EXPIRED -> throw new AppException(ErrorCode.PAYMENT_EXPIRED);
        }
    }

    public void markPaid(Integer payerId, Long transactionId, Instant now) {
        requirePayable(now);
        this.status = PaymentStatus.PAID;
        this.paidAt = now;
        this.paidBy = payerId;
        this.transactionId = transactionId;
    }

    /**
     * Called by the expiry worker, under the payment's row lock, once the time is
     * up.
     */
    public void markExpired(Instant now) {
        if (status != PaymentStatus.CREATED || expiresAt.isAfter(now)) {
            throw new IllegalStateException("Payment " + reference + " cannot be expired now");
        }
        status = PaymentStatus.EXPIRED;
    }

    /**
     * Cancelling twice, or cancelling an expired payment, does nothing. Only a paid
     * payment cannot be cancelled.
     */
    public void cancel(Instant now) {
        switch (effectiveStatus(now)) {
            case CREATED -> {
                this.status = PaymentStatus.CANCELLED;
                this.cancelledAt = now;
            }
            case CANCELLED, EXPIRED -> {
            }
            case PAID, PARTIALLY_REFUNDED, REFUNDED -> throw new AppException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
    }

    /**
     * Records a refund. Throws unless the payment was paid and the amount fits in
     * what is left.
     */
    public void applyRefund(BigDecimal refundAmount) {
        switch (status) {
            case PAID, PARTIALLY_REFUNDED -> {
            }
            case REFUNDED -> throw new AppException(ErrorCode.REFUND_EXCEEDS_PAYMENT,
                    "This payment has already been fully refunded");
            case CREATED, CANCELLED, EXPIRED -> throw new AppException(ErrorCode.PAYMENT_NOT_REFUNDABLE);
        }
        BigDecimal remaining = getRefundableAmount();
        if (refundAmount.compareTo(remaining) > 0) {
            throw new AppException(ErrorCode.REFUND_EXCEEDS_PAYMENT,
                    "You can refund at most " + remaining.toPlainString() + " " + currency + " more on this payment");
        }
        refundedAmount = refundedAmount.add(refundAmount);
        status = refundedAmount.compareTo(amount) == 0 ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Long getMerchantId() {
        return merchantId;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getDescription() {
        return description;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getFeeAmount() {
        return feeAmount;
    }

    public BigDecimal getNetAmount() {
        return netAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Integer getPaidBy() {
        return paidBy;
    }

    public BigDecimal getRefundedAmount() {
        return refundedAmount;
    }

    public BigDecimal getRefundableAmount() {
        return amount.subtract(refundedAmount);
    }

    /** One wrong card guess against this payment. */
    public void registerCardFailure() {
        cardAttempts++;
    }

    public int getCardAttempts() {
        return cardAttempts;
    }
}