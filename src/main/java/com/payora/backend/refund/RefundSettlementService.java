package com.payora.backend.refund;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.Fingerprints;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.paymentrequest.PaymentRequest;
import com.payora.backend.paymentrequest.PaymentRequestRepository;
import com.payora.backend.refund.dto.RefundDto;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.webhook.WebhookEventPublisher;
import com.payora.backend.webhook.WebhookEventType;

@Service
public class RefundSettlementService {

    private final PaymentRequestRepository payments;
    private final RefundRepository refunds;
    private final MerchantService merchantService;
    private final LedgerService ledger;
    private final WebhookEventPublisher webhooks;

    public RefundSettlementService(
        PaymentRequestRepository payments, RefundRepository refunds,
        MerchantService merchantService, LedgerService ledger, WebhookEventPublisher webhooks
    ) {
        this.payments = payments;
        this.refunds = refunds;
        this.merchantService = merchantService;
        this.ledger = ledger;
        this.webhooks = webhooks;
    }

    @Transactional
    public RefundDto refund(Long merchantId, String paymentReference, BigDecimal amount, String reason,
                            String idempotencyKey, String fingerprint) {

        // Lock order everywhere: the payment row first, then the wallets (by id, inside LedgerService).
        // A payment of another merchant looks exactly like a payment that does not exist.
        PaymentRequest payment = payments.findByReferenceForUpdate(paymentReference)
                .filter(p -> p.getMerchantId().equals(merchantId))
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));

        // A request with the same key may have finished while we waited for the lock.
        // Returning its result instead of refunding again is what makes retries safe.
        Optional<Refund> already = refunds.findByMerchantIdAndIdempotencyKey(merchantId, idempotencyKey);
        if (already.isPresent()) {
            if (!already.get().getRequestFingerprint().equals(fingerprint)) {
                throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return RefundDto.from(already.get());
        }

        if (!merchantService.isActive(merchantId)) {
            throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, "Your merchant account is not active");
        }

        // Checks the status and the amount that is left. If anything below fails, the whole
        // transaction rolls back and this change to the payment disappears with it.
        payment.applyRefund(amount);

        // The transaction row has its own key, scoped to the merchant: it can never collide with a key
        // the owner used for a personal transfer ("rf_" + 40 hex characters matches the key pattern).
        String transactionKey = "rf_" + Fingerprints.sha256("REFUND-KEY", String.valueOf(merchantId), idempotencyKey)
                .substring(0, 40);

        Transaction txn = ledger.recordRefund(merchantService.getOwnerId(merchantId), payment.getPaidBy(),
                merchantId, amount, transactionKey, fingerprint);

        Refund saved = refunds.save(Refund.create(payment, txn, amount, reason, idempotencyKey, fingerprint));
        webhooks.publish(merchantId, WebhookEventType.REFUND_CREATED, RefundEvents.created(saved, payment));
        return RefundDto.from(saved);
    }
}