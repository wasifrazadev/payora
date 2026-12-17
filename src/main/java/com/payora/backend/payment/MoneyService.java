package com.payora.backend.payment;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.linkedcard.CardService;
import com.payora.backend.linkedcard.LinkedCard;
import com.payora.backend.linkedcard.gateway.CardGateway;
import com.payora.backend.linkedcard.gateway.ChargeResult;
import com.payora.backend.linkedcard.gateway.DeclineReason;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.dto.TransactionResponseDto;
import com.payora.backend.wallet.WalletProperties;

@Service
public class MoneyService {

    private static final Logger log = LoggerFactory.getLogger(MoneyService.class);
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private final LedgerService ledger;
    private final CardService cardService;
    private final CardGateway gateway;
    private final WalletProperties props;

    public MoneyService(LedgerService ledger, CardService cardService,
                        CardGateway gateway, WalletProperties props) {
        this.ledger = ledger;
        this.cardService = cardService;
        this.gateway = gateway;
        this.props = props;
    }

    public TransactionResponseDto topUp(Integer userId, Long cardId, BigDecimal rawAmount, String idempotencyKey) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = validateAmount(rawAmount);
        String fingerprint = "TOPUP|" + cardId + "|" + amount.toPlainString();

        // Check if key is being reused
        Optional<Transaction> existing = ledger.findByKey(userId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        LinkedCard card = cardService.getChargeableCard(userId, cardId);

        Transaction pending;
        try {
            pending = ledger.startTopUp(userId, card.getId(), amount, key, fingerprint);
        } catch (DataIntegrityViolationException e) {
            // if two reqs with same key in the same time: db constraint catch it
            Transaction winner = ledger.findByKey(userId, key).orElseThrow(() -> e);
            return replay(winner, fingerprint);
        }

        ChargeResult result;
        try {
            result = gateway.charge(card.getGatewayToken(), amount, pending.getReference());
        } catch (RuntimeException e) {
            // Result unknown: transaction remains PENDING
            log.error("Gateway error for {}", pending.getReference(), e);
            throw new AppException(ErrorCode.GATEWAY_UNAVAILABLE);
        }

        if (!result.approved()) {
            ErrorCode reason = (result.declineReason() == DeclineReason.INSUFFICIENT_FUNDS)
                    ? ErrorCode.CARD_INSUFFICIENT_FUNDS
                    : ErrorCode.CARD_DECLINED;
            ledger.failTransaction(pending.getId(), reason);
            throw new AppException(reason);
        }

        Transaction done = ledger.completeTopUp(pending.getId(), result.gatewayReference());
        return TransactionResponseDto.from(done);
    }

    /** if key is reused, return old transaction result */
    private TransactionResponseDto replay(Transaction existing, String fingerprint) {
        if (!existing.getRequestFingerprint().equals(fingerprint)) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        if (existing.getStatus() == TransactionStatus.PENDING) {
            throw new AppException(ErrorCode.REQUEST_IN_PROGRESS);
        }
        if (existing.getStatus() == TransactionStatus.FAILED) {
            throw new AppException(errorCodeOf(existing), existing.getFailureMessage());
        }
        return TransactionResponseDto.from(existing);
    }

    private ErrorCode errorCodeOf(Transaction txn) {
        try {
            return ErrorCode.valueOf(txn.getFailureCode());
        } catch (IllegalArgumentException e) {
            return ErrorCode.INTERNAL_ERROR;
        }
    }

    private String validateKey(String key) {
        if (key == null || key.isBlank()) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        String trimmed = key.trim();
        if (!KEY_PATTERN.matcher(trimmed).matches()) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        return trimmed;
    }

    private BigDecimal validateAmount(BigDecimal raw) {
        BigDecimal amount = raw.setScale(2, RoundingMode.UNNECESSARY);
        if (amount.compareTo(props.minAmount()) < 0 || amount.compareTo(props.maxAmount()) > 0) {
            throw new AppException(ErrorCode.INVALID_AMOUNT,
                    "Amount must be between " + props.minAmount() + " and " + props.maxAmount() + " " + props.currency());
        }
        return amount;
    }
}