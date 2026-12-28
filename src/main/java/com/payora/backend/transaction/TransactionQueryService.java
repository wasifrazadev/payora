package com.payora.backend.transaction;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.PageResponse;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.linkedcard.CardService;
import com.payora.backend.linkedcard.CardSummary;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.transaction.dto.CounterpartyDto;
import com.payora.backend.transaction.dto.TransactionItemDto;
import com.payora.backend.user.UserService;
import com.payora.backend.user.dto.UserLookupDto;
import com.payora.backend.wallet.WalletService;

@Service
public class TransactionQueryService {

    private static final Pattern REFERENCE = Pattern.compile("^TXN-[A-Z2-9]{12}$");

    private final TransactionRepository transactions;
    private final LedgerEntryRepository ledgerEntries;
    private final WalletService walletService;
    private final UserService userService;
    private final CardService cardService;
    private final MerchantService merchantService;
    private final HistoryProperties props;
    private final ZoneId zone;

    public TransactionQueryService(
        TransactionRepository transactions, LedgerEntryRepository ledgerEntries,
        WalletService walletService, UserService userService,
        CardService cardService, MerchantService merchantService, HistoryProperties props
    ) {
        this.transactions = transactions;
        this.ledgerEntries = ledgerEntries;
        this.walletService = walletService;
        this.userService = userService;
        this.cardService = cardService;
        this.merchantService = merchantService;
        this.props = props;
        this.zone = ZoneId.of(props.zone());
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionItemDto> history(Integer userId, TransactionFilter filter, int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "page must be 0 or more, and size at least 1");
        }
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "'from' date must not be after 'to' date");
        }

        Specification<Transaction> spec = TransactionSpecs.visibleTo(userId);
        if (filter.type() != null) {
            spec = spec.and(TransactionSpecs.hasType(filter.type()));
        }
        if (filter.status() != null) {
            spec = spec.and(TransactionSpecs.hasStatus(filter.status()));
        }
        if (filter.direction() != null) {
            spec = spec.and(TransactionSpecs.flow(userId, filter.direction()));
        }
        if (filter.from() != null) {
            spec = spec.and(TransactionSpecs.createdFrom(filter.from().atStartOfDay(zone).toInstant()));
        }
        if (filter.to() != null) {
            spec = spec.and(TransactionSpecs.createdBefore(filter.to().plusDays(1).atStartOfDay(zone).toInstant()));
        }

        // sorted by ids
        Pageable pageable = PageRequest.of(page, Math.min(size, props.maxPageSize()),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<Transaction> result = transactions.findAll(spec, pageable);

        if (result.isEmpty()) {
            return PageResponse.of(result, List.of());
        }
        Long walletId = walletService.getWalletId(userId);
        return PageResponse.of(result, toDtos(userId, walletId, result.getContent()));
    }

    @Transactional(readOnly = true)
    public TransactionItemDto detail(Integer userId, String rawReference) {
        String reference = rawReference.trim().toUpperCase(Locale.ROOT);
        if (!REFERENCE.matcher(reference).matches()) {
            throw new AppException(ErrorCode.TRANSACTION_NOT_FOUND);
        }

        Transaction txn = transactions
                .findOne(TransactionSpecs.visibleTo(userId).and(TransactionSpecs.hasReference(reference)))
                .orElseThrow(() -> new AppException(ErrorCode.TRANSACTION_NOT_FOUND));

        return toDtos(userId, walletService.getWalletId(userId), List.of(txn)).get(0);
    }

    // ------------------------------------------------------------------
    // ------------------------------------------------------------------
    private List<TransactionItemDto> toDtos(Integer me, Long myWalletId, List<Transaction> txns) {
        Set<Long> txnIds = txns.stream().map(Transaction::getId).collect(Collectors.toSet());
        Map<Long, BigDecimal> balanceAfter = ledgerEntries.findByTransactionIdInAndWalletId(txnIds, myWalletId)
                .stream()
                .collect(Collectors.toMap(LedgerEntry::getTransactionId, LedgerEntry::getBalanceAfter, (a, b) -> a));

        Set<Integer> otherUserIds = txns.stream()
                .filter(t -> t.getType() == TransactionType.TRANSFER)
                .map(t -> otherParty(t, me))
                .collect(Collectors.toSet());
        Map<Integer, UserLookupDto> users = userService.findSummariesByIds(otherUserIds);

        Set<Long> cardIds = txns.stream().map(Transaction::getCardId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, CardSummary> cards = cardService.findSummariesByIds(cardIds);

        Set<Long> merchantIds = txns.stream().map(Transaction::getMerchantId).filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Long, String> merchantNames = merchantService.findNamesByIds(merchantIds);

        return txns.stream().map(t -> new TransactionItemDto(
                t.getReference(),
                t.getType(),
                t.getStatus(),
                flowOf(t, me),
                t.getAmount(),
                t.getCurrency(),
                t.getStatus() == TransactionStatus.COMPLETED ? balanceAfter.get(t.getId()) : null,
                counterpartyOf(t, me, users, cards, merchantNames),
                t.getNote(),
                t.getStatus() == TransactionStatus.FAILED ? t.getFailureMessage() : null,
                t.getCreatedAt())).toList();
    }

    private Integer otherParty(Transaction t, Integer me) {
        return t.getCreatedBy().equals(me) ? t.getReceiverId() : t.getCreatedBy();
    }

    private FlowDirection flowOf(Transaction t, Integer me) {
        return switch (t.getType()) {
            case TOPUP, MERCHANT_WITHDRAWAL, REFUND -> FlowDirection.IN;
            case WITHDRAWAL, MERCHANT_DEPOSIT, PAYMENT  -> FlowDirection.OUT;
            case TRANSFER -> t.getCreatedBy().equals(me) ? FlowDirection.OUT : FlowDirection.IN;
            case REVERSAL -> throw new IllegalStateException("REVERSAL history is not implemented yet");
        };
    }

    private CounterpartyDto counterpartyOf(Transaction t, Integer me, Map<Integer, UserLookupDto> users,
                Map<Long, CardSummary> cards, Map<Long, String> merchantNames) {
                    
        return switch (t.getType()) {
            case TRANSFER -> {
                UserLookupDto other = users.get(otherParty(t, me));
                yield other == null ? null
                        : new CounterpartyDto("USER", other.fullname(), other.username(), other.avatar());
            }
            case TOPUP, WITHDRAWAL -> {
                CardSummary card = cards.get(t.getCardId());
                yield card == null ? null
                        : new CounterpartyDto("CARD", card.brand() + " ****" + card.last4(), null, null);
            }
            case MERCHANT_DEPOSIT, MERCHANT_WITHDRAWAL, PAYMENT, REFUND -> {
                String name = merchantNames.get(t.getMerchantId());
                yield name == null ? null : new CounterpartyDto("MERCHANT", name, null, null);
            }
            case REVERSAL -> null;
        };
    }
}