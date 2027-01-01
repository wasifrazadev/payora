package com.payora.backend.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.transaction.EntryDirection;
import com.payora.backend.transaction.LedgerEntry;
import com.payora.backend.transaction.LedgerEntryRepository;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionRepository;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.wallet.Wallet;
import com.payora.backend.wallet.WalletRepository;

@Service
public class LedgerService {

    private static final String GATEWAY_CODE = "GATEWAY";
    private static final String FEE_CODE = "FEE_REVENUE";

    // Money a user sends to other people or merchants shares one daily limit
    private static final List<TransactionType> SPENDING_TYPES = List.of(TransactionType.TRANSFER, TransactionType.PAYMENT);

    private final TransactionRepository transactions;
    private final LedgerEntryRepository entries;
    private final WalletRepository wallets;
    private final LimitProperties limits;

    public LedgerService(TransactionRepository transactions, LedgerEntryRepository entries,
                         WalletRepository wallets, LimitProperties limits) {
        this.transactions = transactions;
        this.entries = entries;
        this.wallets = wallets;
        this.limits = limits;
    }

    @Transactional(readOnly = true)
    public Optional<Transaction> findByKey(Integer userId, String idempotencyKey) {
        return transactions.findByCreatedByAndIdempotencyKey(userId, idempotencyKey);
    }

    /** DB transaction #1 for Topup */
    @Transactional
    public Transaction startTopUp(Integer userId, Long cardId, BigDecimal amount,
                                  String idempotencyKey, String fingerprint) {
        Wallet wallet = wallets.findByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        if (!wallet.isActive()) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        return transactions.save(Transaction.pendingTopUp(
                userId, cardId, amount, wallet.getCurrency(), idempotencyKey, fingerprint));
    }

    /** DB transaction #2 for Topup */
    @Transactional
    public Transaction completeTopUp(Long transactionId, String gatewayReference) {
        Transaction txn = transactions.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalStateException("Transaction not found: " + transactionId));
        if (txn.getStatus() != TransactionStatus.PENDING) {
            return txn;
        }

        Long userWalletId = wallets.findIdByUserId(txn.getCreatedBy())
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long gatewayWalletId = wallets.findIdBySystemCode(GATEWAY_CODE)
                .orElseThrow(() -> new IllegalStateException("GATEWAY wallet is missing"));

        post(txn, List.of(
                new Leg(gatewayWalletId, EntryDirection.DEBIT, txn.getAmount()),
                new Leg(userWalletId, EntryDirection.CREDIT, txn.getAmount())));

        txn.markCompleted(gatewayReference);
        return txn;
    }

    @Transactional
    public void failTransaction(Long transactionId, ErrorCode reason) {
        Transaction txn = transactions.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalStateException("Transaction not found: " + transactionId));
        if (txn.getStatus() == TransactionStatus.PENDING) {
            txn.markFailed(reason.name(), reason.getDefaultMessage());
        }
    }

    @Transactional
    public Transaction transfer(Integer senderId, Integer receiverId, BigDecimal amount, String currency,
                                String note, String idempotencyKey, String fingerprint) {

        Long senderWalletId = wallets.findIdByUserId(senderId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long receiverWalletId = wallets.findIdByUserId(receiverId)
                .orElseThrow(() -> new AppException(ErrorCode.RECEIVER_UNAVAILABLE));

        // 1) both wallets locked by id. sender other transaction is not allowed.
        Map<Long, Wallet> locked = lockWallets(senderWalletId, receiverWalletId);
        if (!locked.get(senderWalletId).isActive()) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        if (!locked.get(receiverWalletId).isActive()) {
            throw new AppException(ErrorCode.RECEIVER_UNAVAILABLE);
        }

        // check daily limits
        enforceDailyLimit(senderId, SPENDING_TYPES, amount, limits.dailyTransfer(), currency, "spend");

        Transaction txn = transactions.save(Transaction.pendingTransfer(
                senderId, receiverId, amount, currency, note, idempotencyKey, fingerprint));

        post(txn, List.of(
                new Leg(senderWalletId, EntryDirection.DEBIT, amount),
                new Leg(receiverWalletId, EntryDirection.CREDIT, amount)));

        txn.markCompleted(null);
        return txn;
    }

    /** Phase 1 */
    @Transactional
    public Transaction startWithdrawal(Integer userId, Long cardId, BigDecimal amount,
                                    String idempotencyKey, String fingerprint) {
        Long userWalletId = wallets.findIdByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long gatewayWalletId = wallets.findIdBySystemCode(GATEWAY_CODE)
                .orElseThrow(() -> new IllegalStateException("GATEWAY wallet is missing"));

        Map<Long, Wallet> locked = lockWallets(userWalletId, gatewayWalletId);
        Wallet wallet = locked.get(userWalletId);
        if (!wallet.isActive()) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }

        enforceDailyLimit(userId, List.of(TransactionType.WITHDRAWAL), amount, limits.dailyWithdraw(),
                wallet.getCurrency(), "withdraw");

        Transaction txn = transactions.save(Transaction.pendingWithdrawal(
                userId, cardId, amount, wallet.getCurrency(), idempotencyKey, fingerprint));

        post(txn, List.of(
                new Leg(userWalletId, EntryDirection.DEBIT, amount),
                new Leg(gatewayWalletId, EntryDirection.CREDIT, amount)));
        return txn;
    }

    /** Phase 3a */
    @Transactional
    public Transaction completeWithdrawal(Long transactionId, String gatewayReference) {
        Transaction txn = transactions.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalStateException("Transaction not found: " + transactionId));
        if (txn.getStatus() == TransactionStatus.PENDING) {
            txn.markCompleted(gatewayReference);
        }
        return txn;
    }

    /** Phase 3b */
    @Transactional
    public void refundWithdrawal(Long transactionId, ErrorCode reason) {
        Transaction txn = transactions.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalStateException("Transaction not found: " + transactionId));
        if (txn.getStatus() != TransactionStatus.PENDING) {
            return;
        }

        Long userWalletId = wallets.findIdByUserId(txn.getCreatedBy())
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long gatewayWalletId = wallets.findIdBySystemCode(GATEWAY_CODE)
                .orElseThrow(() -> new IllegalStateException("GATEWAY wallet is missing"));

        post(txn, List.of(
                new Leg(gatewayWalletId, EntryDirection.DEBIT, txn.getAmount()),
                new Leg(userWalletId, EntryDirection.CREDIT, txn.getAmount(), true)));

        txn.markFailed(reason.name(), reason.getDefaultMessage());
    }

    @Transactional
    public Transaction merchantMovement(TransactionType type, Integer ownerId, Long merchantId,
            BigDecimal amount, String idempotencyKey, String fingerprint) {

        Long ownerWalletId = wallets.findIdByUserId(ownerId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long merchantWalletId = wallets.findIdByMerchantId(merchantId)
                .orElseThrow(() -> new IllegalStateException("Merchant wallet is missing for merchant " + merchantId));

        Map<Long, Wallet> locked = lockWallets(ownerWalletId, merchantWalletId);
        Wallet ownerWallet = locked.get(ownerWalletId);
        if (!ownerWallet.isActive() || !locked.get(merchantWalletId).isActive()) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }

        Transaction txn = transactions.save(Transaction.pendingMerchantMovement(
                type, ownerId, merchantId, amount, ownerWallet.getCurrency(), idempotencyKey, fingerprint));

        List<Leg> legs = (type == TransactionType.MERCHANT_DEPOSIT)
                ? List.of(new Leg(ownerWalletId, EntryDirection.DEBIT, amount),
                        new Leg(merchantWalletId, EntryDirection.CREDIT, amount))
                : List.of(new Leg(merchantWalletId, EntryDirection.DEBIT, amount),
                        new Leg(ownerWalletId, EntryDirection.CREDIT, amount));
        post(txn, legs);

        txn.markCompleted(null);
        return txn;
    }

    /**
     * Moves money for a merchant payment: payer pays {@code amount}, merchant receives {@code net},
     * the platform fee wallet receives {@code fee} (only when the fee is above zero).
     * Must run inside the caller's transaction, which has already locked the payment row.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Transaction recordPayment(Integer payerId, Long merchantId, BigDecimal amount, BigDecimal fee,
                BigDecimal net, String idempotencyKey, String fingerprint, Long virtualCardId) {

        Long payerWalletId = wallets.findIdByUserId(payerId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));
        Long merchantWalletId = wallets.findIdByMerchantId(merchantId)
                .orElseThrow(() -> new IllegalStateException("Merchant wallet is missing for merchant " + merchantId));

        boolean hasFee = fee.signum() > 0;
        Long feeWalletId = hasFee
                ? wallets.findIdBySystemCode(FEE_CODE)
                        .orElseThrow(() -> new IllegalStateException("FEE_REVENUE wallet is missing"))
                : null;

        Map<Long, Wallet> locked = hasFee
                ? lockWallets(payerWalletId, merchantWalletId, feeWalletId)
                : lockWallets(payerWalletId, merchantWalletId);

        Wallet payer = locked.get(payerWalletId);
        if (!payer.isActive()) {
                throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        if (!locked.get(merchantWalletId).isActive()) {
                throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, "This merchant cannot accept payments right now");
        }

        enforceDailyLimit(payerId, SPENDING_TYPES, amount, limits.dailyTransfer(), payer.getCurrency(), "spend");

        Transaction txn = transactions.save(Transaction.pendingPayment(
                payerId, merchantId, amount, payer.getCurrency(), idempotencyKey, fingerprint, virtualCardId
        ));

        List<Leg> legs = new ArrayList<>();
        legs.add(new Leg(payerWalletId, EntryDirection.DEBIT, amount));
        legs.add(new Leg(merchantWalletId, EntryDirection.CREDIT, net));
        if (hasFee) {
                legs.add(new Leg(feeWalletId, EntryDirection.CREDIT, fee));
        }
        post(txn, legs); // checks that debits equal credits

        txn.markCompleted(null);
        return txn;
    }

    /**
     * Moves money back from the merchant wallet to the customer wallet. Must run inside the caller's
     * transaction, which has already locked the payment row (lock order: payment first, then wallets).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Transaction recordRefund(Integer ownerId, Integer customerId, Long merchantId, BigDecimal amount,
                 String idempotencyKey, String fingerprint) {

        Long merchantWalletId = wallets.findIdByMerchantId(merchantId)
                .orElseThrow(() -> new IllegalStateException("Merchant wallet is missing for merchant " + merchantId));
        Long customerWalletId = wallets.findIdByUserId(customerId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        Map<Long, Wallet> locked = lockWallets(merchantWalletId, customerWalletId);
        Wallet merchantWallet = locked.get(merchantWalletId);
        if (!merchantWallet.isActive()) {
                throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        // The wallets are locked, so this check cannot be beaten by a parallel withdrawal
        if (merchantWallet.getBalance().compareTo(amount) < 0) {
                throw new AppException(ErrorCode.INSUFFICIENT_MERCHANT_BALANCE);
        }

        Transaction txn = transactions.save(Transaction.pendingRefund(
                ownerId, customerId, merchantId, amount, merchantWallet.getCurrency(), idempotencyKey, fingerprint));

        post(txn, List.of(
                new Leg(merchantWalletId, EntryDirection.DEBIT, amount),
                // refund = true: money going back to a customer is accepted even by a frozen wallet
                new Leg(customerWalletId, EntryDirection.CREDIT, amount, true)
        ));

        txn.markCompleted(null);
        return txn;
    }

    // ---------------------------------------------------------------------
    // Double-entry in ledger
    // ---------------------------------------------------------------------
    private void post(Transaction txn, List<Leg> legs) {
        BigDecimal debits = total(legs, EntryDirection.DEBIT);
        BigDecimal credits = total(legs, EntryDirection.CREDIT);
        if (debits.compareTo(credits) != 0) {
            throw new IllegalStateException("Unbalanced posting: debits " + debits + " != credits " + credits);
        }

        Map<Long, Wallet> locked = lockWallets(legs.stream().map(Leg::walletId).toArray(Long[]::new));

        for (Leg leg : legs) {
            Wallet wallet = locked.get(leg.walletId());
            if (leg.direction() == EntryDirection.DEBIT) {
                wallet.debit(leg.amount());
            } else if (leg.refund()) {
                wallet.creditRefund(leg.amount());
            } else {
                wallet.credit(leg.amount());
            }
            entries.save(LedgerEntry.of(txn.getId(), wallet.getId(), leg.direction(),
                    leg.amount(), wallet.getBalance()));
        }
    }

    /** Wallets always get locked order by ids. */
    private Map<Long, Wallet> lockWallets(Long... walletIds) {
        List<Long> ids = Arrays.stream(walletIds).distinct().sorted().toList();
        Map<Long, Wallet> locked = wallets.findAllByIdForUpdate(ids).stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));
        if (locked.size() != ids.size()) {
            throw new IllegalStateException("Wallet missing while locking " + ids);
        }
        return locked;
    }

    private void enforceDailyLimit(Integer userId, Collection<TransactionType> types, BigDecimal amount,
                                BigDecimal limit, String currency, String verb) {
        ZoneId zone = limits.zoneId();
        Instant since = LocalDate.now(zone).atStartOfDay(zone).toInstant();

        BigDecimal used = transactions.sumAmountSince(userId, types,
                List.of(TransactionStatus.PENDING, TransactionStatus.COMPLETED), since);
        BigDecimal remaining = limit.subtract(used == null ? BigDecimal.ZERO : used).max(BigDecimal.ZERO);

        if (amount.compareTo(remaining) > 0) {
            throw new AppException(ErrorCode.DAILY_LIMIT_EXCEEDED, remaining.signum() == 0
                    ? "You have reached today's " + verb + " limit. Please try again tomorrow"
                    : "Daily limit exceeded. You can " + verb + " " + currency + " " + remaining.toPlainString() + " more today");
        }
    }

    private BigDecimal total(List<Leg> legs, EntryDirection direction) {
        return legs.stream()
                .filter(l -> l.direction() == direction)
                .map(Leg::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private record Leg(Long walletId, EntryDirection direction, BigDecimal amount, boolean refund) {
        Leg(Long walletId, EntryDirection direction, BigDecimal amount) {
            this(walletId, direction, amount, false);
        }
    }
}