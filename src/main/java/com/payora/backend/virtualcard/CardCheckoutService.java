package com.payora.backend.virtualcard;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.Fingerprints;
import com.payora.backend.common.IdempotencyKeys;
import com.payora.backend.common.Luhn;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.paymentrequest.PaymentRequestService;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionType;

@Service
public class CardCheckoutService {

    private final VirtualCardAuthorizer authorizer;
    private final CardPaymentSettlementService settlement;
    private final PaymentRequestService payments;
    private final LedgerService ledger;

    public CardCheckoutService(VirtualCardAuthorizer authorizer, CardPaymentSettlementService settlement,
                               PaymentRequestService payments, LedgerService ledger) {
        this.authorizer = authorizer;
        this.settlement = settlement;
        this.payments = payments;
        this.ledger = ledger;
    }

    // No @Transactional here: the card check runs in its own transaction, and the money
    // movement in settle() runs in another one. Neither may be wrapped inside this method.
    public PaymentReceiptDto pay(String rawReference, CardCredentials credentials, String rawKey) {
        String key = IdempotencyKeys.require(rawKey);
        String reference = PaymentRequestService.normalizeReference(rawReference);

        // Cheap checks first: no database, and they never count as a wrong guess against anybody
        if (!Luhn.isValid(credentials.number())) {
            throw new AppException(ErrorCode.INVALID_CARD, "Card number is invalid");
        }
        if (!VirtualCardNumbers.isWellFormed(credentials.number())) {
            throw new AppException(ErrorCode.INVALID_CARD, "Only Payora cards can be used on this page");
        }

        AuthenticatedCard card = authorizer.authenticate(reference, credentials);

        // The key is scoped to the card, so it can never collide with a key the owner uses for something else
        String transactionKey = "vc_" + Fingerprints.sha256("CARD-KEY", String.valueOf(card.cardId()), key)
                .substring(0, 40);
        String fingerprint = "CARDPAY|" + reference;

        try {
            return payments.receiptFor(settlement.settle(card.cardId(), reference, transactionKey, fingerprint));
        } catch (DataIntegrityViolationException e) {
            // The same request arrived twice at the same moment: the loser gets the winner's receipt
            Transaction winner = ledger.findByKey(card.userId(), transactionKey).orElseThrow(() -> e);
            if (winner.getType() != TransactionType.PAYMENT || !winner.getRequestFingerprint().equals(fingerprint)) {
                throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
            }
            return payments.receiptFor(winner);
        }
    }
}