package com.payora.backend.payment;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.InputNormalizer;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.linkedcard.CardService;
import com.payora.backend.linkedcard.LinkedCard;
import com.payora.backend.linkedcard.gateway.CardGateway;
import com.payora.backend.linkedcard.gateway.ChargeResult;
import com.payora.backend.linkedcard.gateway.DeclineReason;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.merchant.dto.MerchantTransferRequest;
import com.payora.backend.payment.dto.TransferRequest;
import com.payora.backend.payment.dto.WithdrawRequest;
import com.payora.backend.pin.PinVerifier;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.transaction.dto.TransactionResponseDto;
import com.payora.backend.user.UserService;
import com.payora.backend.wallet.WalletProperties;

@Service
public class MoneyService {

    private static final Logger log = LoggerFactory.getLogger(MoneyService.class);
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private final UserService userService;
    private final LedgerService ledger;
    private final CardService cardService;
    private final MerchantService merchantService;
    private final CardGateway gateway;
    private final PinVerifier pinVerifier;
    private final WalletProperties props;
    private final LimitProperties limits;

    public MoneyService(UserService user, LedgerService ledger, CardService cardService,
                        MerchantService merchantService, CardGateway gateway, PinVerifier verifier,
                        WalletProperties props, LimitProperties limits) {
        this.userService = user;
        this.ledger = ledger;
        this.cardService = cardService;
        this.merchantService = merchantService;
        this.gateway = gateway;
        this.pinVerifier = verifier;
        this.props = props;
        this.limits = limits;
    }

    public TransactionResponseDto topUp(Integer userId, Long cardId, BigDecimal rawAmount, String idempotencyKey) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = validateAmount(rawAmount);
        String fingerprint = "TOPUP|" + cardId + "|" + amount.toPlainString();

        // Check if transaction with same key exists, if yes, replay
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

    public TransactionResponseDto transfer(Integer senderId, TransferRequest dto, String idempotencyKey) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = validateAmount(dto.amount());
        String receiverUsername = InputNormalizer.username(dto.username());
        String note = cleanNote(dto.note());
        String fingerprint = "TRANSFER|" + receiverUsername + "|" + amount.toPlainString()
                + "|" + (note == null ? "" : note);

        // Check if transaction with same key exists, if yes, replay
        Optional<Transaction> existing = ledger.findByKey(senderId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        // Receiver
        Integer receiverId = userService.findIdByUsername(receiverUsername)
                .orElseThrow(() -> new AppException(ErrorCode.RECEIVER_NOT_FOUND));
        if (receiverId.equals(senderId)) {
            throw new AppException(ErrorCode.SELF_TRANSFER_NOT_ALLOWED);
        }

        // Check pin
        pinVerifier.verify(senderId, dto.pin());

        try {
            Transaction txn = ledger.transfer(senderId, receiverId, amount, props.currency(), note, key, fingerprint);
            return TransactionResponseDto.from(txn);
        } catch (DataIntegrityViolationException e) {
            // if 2 reqs simultenously hit with the same key
            Transaction winner = ledger.findByKey(senderId, key).orElseThrow(() -> e);
            return replay(winner, fingerprint);
        }
    }

    public TransactionResponseDto withdraw(Integer userId, WithdrawRequest dto, String idempotencyKey) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = validateAmount(dto.amount());
        String fingerprint = "WITHDRAW|" + dto.cardId() + "|" + amount.toPlainString();

        // check for replay first. i.e same key
        Optional<Transaction> existing = ledger.findByKey(userId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        // check for card and cooldown period
        LinkedCard card = cardService.getChargeableCard(userId, dto.cardId());
        enforceCardCooldown(card);

        // verify pin 
        pinVerifier.verify(userId, dto.pin());

        // Hold amount
        Transaction held;
        try {
            held = ledger.startWithdrawal(userId, card.getId(), amount, key, fingerprint);
        } catch (DataIntegrityViolationException e) {
            Transaction winner = ledger.findByKey(userId, key).orElseThrow(() -> e);
            return replay(winner, fingerprint);
        }

        ChargeResult result;
        try {
            result = gateway.payout(card.getGatewayToken(), amount, held.getReference());
        } catch (RuntimeException e) {
            // Result unknown: transaction remains PENDING and amount remain hold
            log.error("Gateway error for {}", held.getReference(), e);
            throw new AppException(ErrorCode.GATEWAY_UNAVAILABLE);
        }

        if (!result.approved()) {
            ledger.refundWithdrawal(held.getId(), ErrorCode.PAYOUT_FAILED);
            throw new AppException(ErrorCode.PAYOUT_FAILED);
        }
        return TransactionResponseDto.from(ledger.completeWithdrawal(held.getId(), result.gatewayReference()));
    }

    // MERCHANT MONEY FLOW
    public TransactionResponseDto depositToMerchant(Integer ownerId, MerchantTransferRequest dto, String idempotencyKey) {
        return moveMerchantMoney(TransactionType.MERCHANT_DEPOSIT, ownerId, dto, idempotencyKey);
    }

    public TransactionResponseDto withdrawFromMerchant(Integer ownerId, MerchantTransferRequest dto, String idempotencyKey) {
        return moveMerchantMoney(TransactionType.MERCHANT_WITHDRAWAL, ownerId, dto, idempotencyKey);
    }

    // ---------------------------------------------------------
    /** if key is being reused, return old transaction result */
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

    private void enforceCardCooldown(LinkedCard card) {
        Instant allowedAt = card.getCreatedAt().plus(Duration.ofHours(limits.newCardWithdrawCooldownHours()));
        Instant now = Instant.now();
        if (allowedAt.isAfter(now)) {
            long hours = Duration.between(now, allowedAt).plusMinutes(59).toHours();   // oopar round
            throw new AppException(ErrorCode.CARD_COOLING_OFF,
                    "For your security, you can withdraw to this new card in about "
                            + hours + (hours == 1 ? " hour" : " hours"));
        }
    }

    private TransactionResponseDto moveMerchantMoney(
        TransactionType type, Integer ownerId, MerchantTransferRequest dto, String idempotencyKey
    ) {
        String key = validateKey(idempotencyKey);
        BigDecimal amount = validateAmount(dto.amount());
        String fingerprint = type + "|" + amount.toPlainString();

        // 1) Replay
        Optional<Transaction> existing = ledger.findByKey(ownerId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        // 2) Merchant should be ACTIVE
        Long merchantId = merchantService.requireActiveMerchantId(ownerId);

        // 3) PIN verification
        pinVerifier.verify(ownerId, dto.pin());

        // 4) Start transaction
        try {
            return TransactionResponseDto.from(
                    ledger.merchantMovement(type, ownerId, merchantId, amount, key, fingerprint));
        } catch (DataIntegrityViolationException e) {
            Transaction winner = ledger.findByKey(ownerId, key).orElseThrow(() -> e);
            return replay(winner, fingerprint);
        }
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

    private String cleanNote(String note) {
        if (note == null) return null;
        String cleaned = note.replaceAll("\\p{Cntrl}", " ").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

}