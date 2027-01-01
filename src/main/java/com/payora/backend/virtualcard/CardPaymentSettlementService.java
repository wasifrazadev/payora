package com.payora.backend.virtualcard;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.paymentrequest.PaymentEvents;
import com.payora.backend.paymentrequest.PaymentRequest;
import com.payora.backend.paymentrequest.PaymentRequestRepository;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.webhook.WebhookEventPublisher;
import com.payora.backend.webhook.WebhookEventType;

@Service
public class CardPaymentSettlementService {

    private final PaymentRequestRepository payments;
    private final VirtualCardRepository cards;
    private final VirtualCardSpending spending;
    private final MerchantService merchantService;
    private final LedgerService ledger;
    private final WebhookEventPublisher webhooks;

    public CardPaymentSettlementService(PaymentRequestRepository payments, VirtualCardRepository cards,
                                        VirtualCardSpending spending, MerchantService merchantService,
                                        LedgerService ledger, WebhookEventPublisher webhooks) {
        this.payments = payments;
        this.cards = cards;
        this.spending = spending;
        this.merchantService = merchantService;
        this.ledger = ledger;
        this.webhooks = webhooks;
    }

    @Transactional
    public Transaction settle(Long cardId, String paymentReference, String transactionKey, String fingerprint) {
        // Lock order everywhere: the payment row, then the card row, then the wallets (inside LedgerService)
        PaymentRequest payment = payments.findByReferenceForUpdate(paymentReference)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));
        VirtualCard card = cards.findByIdForUpdate(cardId)
                .orElseThrow(() -> new AppException(ErrorCode.VIRTUAL_CARD_NOT_FOUND));
        Integer payerId = card.getUserId();

        // The same request may already have finished while we waited for the locks.
        // Returning its result is what makes a retry safe.
        Optional<Transaction> already = ledger.findByKey(payerId, transactionKey);
        if (already.isPresent()) {
            Transaction txn = already.get();
            if (txn.getType() != TransactionType.PAYMENT || !txn.getRequestFingerprint().equals(fingerprint)) {
                throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return txn;
        }

        Instant now = Instant.now();
        payment.requirePayable(now);
        card.requireUsable(now);

        Long merchantId = payment.getMerchantId();
        if (!merchantService.isActive(merchantId)) {
            throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, "This merchant cannot accept payments right now");
        }
        if (merchantService.getOwnerId(merchantId).equals(payerId)) {
            throw new AppException(ErrorCode.OWN_MERCHANT_PAYMENT);
        }
        enforceCardLimits(card, payment.getAmount(), now);

        Transaction txn = ledger.recordPayment(payerId, merchantId, payment.getAmount(),
                payment.getFeeAmount(), payment.getNetAmount(), transactionKey, fingerprint, card.getId());
        payment.markPaid(payerId, txn.getId(), now);
        webhooks.publish(merchantId, WebhookEventType.PAYMENT_SUCCEEDED, PaymentEvents.succeeded(payment));
        return txn;
    }

    /** Runs under the card's row lock, so payments made at the same moment cannot add up past the daily limit. */
    private void enforceCardLimits(VirtualCard card, BigDecimal amount, Instant now) {
        if (amount.compareTo(card.getPerTransactionLimit()) > 0) {
            throw new AppException(ErrorCode.CARD_PER_TRANSACTION_LIMIT_EXCEEDED,
                    "This card allows at most " + card.getPerTransactionLimit().toPlainString() + " per payment");
        }
        BigDecimal remaining = card.getDailyLimit()
                .subtract(spending.spentToday(card.getId(), now)).max(BigDecimal.ZERO);
        if (amount.compareTo(remaining) > 0) {
            throw new AppException(ErrorCode.CARD_DAILY_LIMIT_EXCEEDED, remaining.signum() == 0
                    ? "This card has reached its daily limit"
                    : "This payment is above what is left of the card's daily limit (" + remaining.toPlainString() + ")");
        }
    }
}