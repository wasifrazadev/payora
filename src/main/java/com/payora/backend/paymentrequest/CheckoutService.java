package com.payora.backend.paymentrequest;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.IdempotencyKeys;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.pin.PinVerifier;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionType;

@Service
public class CheckoutService {

    private final PaymentRequestService payments;
    private final PaymentSettlementService settlement;
    private final LedgerService ledger;
    private final PinVerifier pinVerifier;

    public CheckoutService(PaymentRequestService payments, PaymentSettlementService settlement,
                           LedgerService ledger, PinVerifier pinVerifier) {
        this.payments = payments;
        this.settlement = settlement;
        this.ledger = ledger;
        this.pinVerifier = pinVerifier;
    }

    // No @Transactional here: the PIN check runs in its own transaction, and the money
    // movement in settle() runs in another one. Neither may be wrapped inside this method.
    public PaymentReceiptDto pay(Integer payerId, String rawReference, String pin, String idempotencyKey) {
        String key = IdempotencyKeys.require(idempotencyKey);
        String reference = PaymentRequestService.normalizeReference(rawReference);
        String fingerprint = "PAY|" + reference;

        // 1) Replay: a retry of a payment that already went through must not ask for the PIN again
        Optional<Transaction> existing = ledger.findByKey(payerId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        // 2) A clear error for dead payments, then the PIN
        payments.requirePayable(reference);
        pinVerifier.verify(payerId, pin);

        // 3) Money moves (one DB transaction)
        try {
            return payments.receiptFor(settlement.settle(payerId, reference, key, fingerprint));
        } catch (DataIntegrityViolationException e) {
            Transaction winner = ledger.findByKey(payerId, key).orElseThrow(() -> e);
            return replay(winner, fingerprint);
        }
    }

    private PaymentReceiptDto replay(Transaction existing, String fingerprint) {
        if (existing.getType() != TransactionType.PAYMENT
                || !existing.getRequestFingerprint().equals(fingerprint)) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return payments.receiptFor(existing);
    }
}