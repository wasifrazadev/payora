package com.payora.backend.paymentrequest;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.webhook.WebhookEventPublisher;
import com.payora.backend.webhook.WebhookEventType;

@Service
public class PaymentSettlementService {

    private final PaymentRequestRepository repository;
    private final MerchantService merchantService;
    private final LedgerService ledger;
    private final WebhookEventPublisher webhooks;

    public PaymentSettlementService(
        PaymentRequestRepository repository, MerchantService merchantService, 
        LedgerService ledger, WebhookEventPublisher webhooks
    ) {
        this.repository = repository;
        this.merchantService = merchantService;
        this.ledger = ledger;
        this.webhooks = webhooks;
    }

    @Transactional
    public Transaction settle(Integer payerId, String reference, String idempotencyKey, String fingerprint) {
        // Lock order everywhere: the payment row first, then the wallets (by id, inside LedgerService).
        PaymentRequest payment = repository.findByReferenceForUpdate(reference)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));

        // A request with the same key may have finished while we waited for the lock.
        // Returning its result (instead of "already paid") is what makes retries safe.
        Optional<Transaction> already = ledger.findByKey(payerId, idempotencyKey);
        if (already.isPresent()) {
            Transaction txn = already.get();
            if (txn.getType() != TransactionType.PAYMENT || !txn.getRequestFingerprint().equals(fingerprint)) {
                throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return txn;
        }

        Instant now = Instant.now();
        payment.requirePayable(now);

        Long merchantId = payment.getMerchantId();
        if (!merchantService.isActive(merchantId)) {
            throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, "This merchant cannot accept payments right now");
        }
        if (merchantService.getOwnerId(merchantId).equals(payerId)) {
            throw new AppException(ErrorCode.OWN_MERCHANT_PAYMENT);
        }

        Transaction txn = ledger.recordPayment(payerId, merchantId, payment.getAmount(),
                payment.getFeeAmount(), payment.getNetAmount(), idempotencyKey, fingerprint, null);
        payment.markPaid(payerId, txn.getId(), now);
        webhooks.publish(merchantId, WebhookEventType.PAYMENT_SUCCEEDED, PaymentEvents.succeeded(payment));
        return txn;
    }
}