package com.payora.backend.virtualcard;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.paymentrequest.PaymentRequest;
import com.payora.backend.paymentrequest.PaymentRequestRepository;

@Service
public class VirtualCardAuthorizer {

    private final VirtualCardRepository cards;
    private final PaymentRequestRepository payments;
    private final VirtualCardCrypto crypto;
    private final VirtualCardProperties props;

    public VirtualCardAuthorizer(VirtualCardRepository cards, PaymentRequestRepository payments,
                                 VirtualCardCrypto crypto, VirtualCardProperties props) {
        this.cards = cards;
        this.payments = payments;
        this.crypto = crypto;
        this.props = props;
    }

    /**
     * Checks the card details against one payment.
     *
     * REQUIRES_NEW: its own transaction, so the counters of wrong attempts are committed even when
     * the payment itself fails afterwards.
     * noRollbackFor: the AppException that reports a wrong attempt must not undo the counter that was just raised.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = AppException.class)
    public AuthenticatedCard authenticate(String paymentReference, CardCredentials credentials) {
        Instant now = Instant.now();

        // Lock order everywhere: the payment row, then the card row, then the wallets
        PaymentRequest payment = payments.findByReferenceForUpdate(paymentReference)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));

        switch (payment.effectiveStatus(now)) {
            case CANCELLED, EXPIRED -> payment.requirePayable(now);    // throws the matching error
            default -> { }   // CREATED goes on. PAID goes on too, so a retry with the same key gets its receipt back
        }
        if (payment.getCardAttempts() >= props.maxAttemptsPerPayment()) {
            throw new AppException(ErrorCode.TOO_MANY_CARD_ATTEMPTS);
        }

        VirtualCard card = cards.findByNumberHashForUpdate(crypto.numberHash(credentials.number())).orElse(null);
        if (card == null) {
            payment.registerCardFailure();
            throw new AppException(ErrorCode.CARD_DETAILS_INVALID);     // the same answer as for a wrong CVV
        }
        if (card.isLockedOut(now)) {
            throw new AppException(ErrorCode.CARD_TEMPORARILY_LOCKED, lockedMessage(card, now));
        }

        boolean expiryOk = card.matchesExpiry(credentials.expiryMonth(), credentials.expiryYear());
        boolean cvvOk = crypto.cvvMatches(credentials.number(), credentials.expiryMonth(),
                credentials.expiryYear(), credentials.cvv());
        if (!(expiryOk & cvvOk)) {                                      // single &: both checks always run
            card.registerFailure(props.maxFailedAttempts(), Duration.ofMinutes(props.lockMinutes()), now);
            payment.registerCardFailure();
            throw new AppException(ErrorCode.CARD_DETAILS_INVALID);
        }

        card.registerSuccess();
        return new AuthenticatedCard(card.getId(), card.getUserId());
    }

    private String lockedMessage(VirtualCard card, Instant now) {
        long minutes = Duration.between(now, card.getLockedUntil()).plusSeconds(59).toMinutes();   // round up
        return "This card is temporarily locked after too many incorrect attempts. Try again in "
                + minutes + (minutes == 1 ? " minute" : " minutes");
    }
}