package com.payora.backend.payment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.transaction.EntryDirection;
import com.payora.backend.transaction.LedgerEntry;
import com.payora.backend.transaction.LedgerEntryRepository;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionRepository;
import com.payora.backend.transaction.TransactionStatus;
import com.payora.backend.wallet.Wallet;
import com.payora.backend.wallet.WalletRepository;
import com.payora.backend.wallet.WalletStatus;

@Service
public class LedgerService {

    private static final String GATEWAY_CODE = "GATEWAY";

    private final TransactionRepository transactions;
    private final LedgerEntryRepository entries;
    private final WalletRepository wallets;

    public LedgerService(TransactionRepository transactions, LedgerEntryRepository entries,
                         WalletRepository wallets) {
        this.transactions = transactions;
        this.entries = entries;
        this.wallets = wallets;
    }

    @Transactional(readOnly = true)
    public Optional<Transaction> findByKey(Integer userId, String idempotencyKey) {
        return transactions.findByCreatedByAndIdempotencyKey(userId, idempotencyKey);
    }

    /** DB transaction #1 */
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

    /** DB transaction #2 */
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

        if (wallets.findStatusById(senderWalletId).orElse(null) != WalletStatus.ACTIVE) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        if (wallets.findStatusById(receiverWalletId).orElse(null) != WalletStatus.ACTIVE) {
            throw new AppException(ErrorCode.RECEIVER_UNAVAILABLE);
        }

        Transaction txn = transactions.save(Transaction.pendingTransfer(
                senderId, receiverId, amount, currency, note, idempotencyKey, fingerprint));

        post(txn, List.of(
                new Leg(senderWalletId, EntryDirection.DEBIT, amount),
                new Leg(receiverWalletId, EntryDirection.CREDIT, amount)));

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

        List<Long> ids = legs.stream().map(Leg::walletId).distinct().sorted().toList();
        Map<Long, Wallet> locked = wallets.findAllByIdForUpdate(ids).stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));
        if (locked.size() != ids.size()) {
            throw new IllegalStateException("Wallet missing while posting " + txn.getReference());
        }

        for (Leg leg : legs) {
            Wallet wallet = locked.get(leg.walletId());
            if (leg.direction() == EntryDirection.DEBIT) {
                wallet.debit(leg.amount());
            } else {
                wallet.credit(leg.amount());
            }
            entries.save(LedgerEntry.of(txn.getId(), wallet.getId(), leg.direction(),
                    leg.amount(), wallet.getBalance()));
        }
    }

    private BigDecimal total(List<Leg> legs, EntryDirection direction) {
        return legs.stream()
                .filter(l -> l.direction() == direction)
                .map(Leg::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private record Leg(Long walletId, EntryDirection direction, BigDecimal amount) {}
}