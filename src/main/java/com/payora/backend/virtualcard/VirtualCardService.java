package com.payora.backend.virtualcard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.PageResponse;
import com.payora.backend.common.References;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.payment.LimitProperties;
import com.payora.backend.paymentrequest.PaymentProperties;
import com.payora.backend.pin.PinVerifier;
import com.payora.backend.transaction.HistoryProperties;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.transaction.TransactionRepository;
import com.payora.backend.user.UserService;
import com.payora.backend.virtualcard.dto.CardPaymentDto;
import com.payora.backend.virtualcard.dto.IssueVirtualCardRequest;
import com.payora.backend.virtualcard.dto.RevealedCardDto;
import com.payora.backend.virtualcard.dto.UpdateLimitsRequest;
import com.payora.backend.virtualcard.dto.VirtualCardDto;
import com.payora.backend.wallet.WalletService;
import com.payora.backend.wallet.WalletStatus;

@Service
public class VirtualCardService {

    private static final Pattern REFERENCE = Pattern.compile("^VC-[A-Z2-9]{12}$");
    private static final BigDecimal MIN_LIMIT = new BigDecimal("1.00");

    private final VirtualCardRepository cards;
    private final TransactionRepository transactions;
    private final VirtualCardSpending spending;
    private final VirtualCardCrypto crypto;
    private final VirtualCardProperties props;
    private final PaymentProperties paymentProps;
    private final LimitProperties limits;
    private final HistoryProperties historyProps;
    private final UserService userService;
    private final WalletService walletService;
    private final MerchantService merchantService;
    private final PinVerifier pinVerifier;
    private final TransactionTemplate tx;

    public VirtualCardService(VirtualCardRepository cards, TransactionRepository transactions,
            VirtualCardSpending spending, VirtualCardCrypto crypto, VirtualCardProperties props,
            PaymentProperties paymentProps, LimitProperties limits, HistoryProperties historyProps,
            UserService userService, WalletService walletService, MerchantService merchantService,
            PinVerifier pinVerifier, PlatformTransactionManager transactionManager) {
        this.cards = cards;
        this.transactions = transactions;
        this.spending = spending;
        this.crypto = crypto;
        this.props = props;
        this.paymentProps = paymentProps;
        this.limits = limits;
        this.historyProps = historyProps;
        this.userService = userService;
        this.walletService = walletService;
        this.merchantService = merchantService;
        this.pinVerifier = pinVerifier;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // Methods that ask for the PIN are not @Transactional on purpose: PinVerifier
    // runs in its own
    // transaction, and the database work that follows uses the TransactionTemplate.

    public VirtualCardDto issue(Integer userId, IssueVirtualCardRequest dto) {
        BigDecimal perTransaction = dto.perTransactionLimit() != null
                ? scaled(dto.perTransactionLimit())
                : props.defaultPerTransactionLimit();
        BigDecimal daily = dto.dailyLimit() != null ? scaled(dto.dailyLimit()) : props.defaultDailyLimit();
        validateLimits(perTransaction, daily);

        pinVerifier.verify(userId, dto.pin());
        String holderName = holderNameFrom(userService.getById(userId).fullname());
        String label = blankToNull(dto.label());

        for (int attempt = 0; attempt < 5; attempt++) {
            String number = VirtualCardNumbers.generate();
            String reference = References.generate("VC-");
            try {
                VirtualCard saved = tx.execute(
                        status -> createCard(userId, reference, number, holderName, label, perTransaction, daily));
                return toDto(saved, BigDecimal.ZERO, Instant.now());
            } catch (DataIntegrityViolationException e) {
                // A number or reference collision is astronomically unlikely, but a retry costs
                // nothing
            }
        }
        throw new IllegalStateException("Could not generate a unique card number");
    }

    @Transactional(readOnly = true)
    public List<VirtualCardDto> list(Integer userId) {
        Instant now = Instant.now();
        return cards.findByUserIdAndStatusNotOrderByIdDesc(userId, VirtualCardStatus.CANCELLED).stream()
                .map(card -> toDto(card, spending.spentToday(card.getId(), now), now))
                .toList();
    }

    @Transactional(readOnly = true)
    public VirtualCardDto get(Integer userId, String rawReference) {
        VirtualCard card = findOwned(userId, rawReference);
        Instant now = Instant.now();
        return toDto(card, spending.spentToday(card.getId(), now), now);
    }

    public RevealedCardDto reveal(Integer userId, String rawReference, String pin) {
        VirtualCard card = findOwned(userId, rawReference);
        pinVerifier.verify(userId, pin);

        if (card.getStatus() == VirtualCardStatus.CANCELLED) {
            throw new AppException(ErrorCode.INVALID_VIRTUAL_CARD_STATE, "This card has been cancelled");
        }
        String number = crypto.decryptNumber(card.getNumberEncrypted(), card.getReference());
        return new RevealedCardDto(number, card.getExpiryMonth(), card.getExpiryYear(),
                crypto.cvv(number, card.getExpiryMonth(), card.getExpiryYear()), card.getHolderName());
    }

    /** Freezing needs no PIN: stopping a card must always be quick. */
    @Transactional
    public VirtualCardDto freeze(Integer userId, String rawReference) {
        VirtualCard card = lockOwned(userId, rawReference);
        card.freeze();
        return toDto(card);
    }

    public VirtualCardDto unfreeze(Integer userId, String rawReference, String pin) {
        String reference = findOwned(userId, rawReference).getReference();
        pinVerifier.verify(userId, pin);
        return tx.execute(status -> {
            VirtualCard card = lockOwned(userId, reference);
            card.unfreeze();
            return toDto(card);
        });
    }

    public VirtualCardDto updateLimits(Integer userId, String rawReference, UpdateLimitsRequest dto) {
        BigDecimal perTransaction = scaled(dto.perTransactionLimit());
        BigDecimal daily = scaled(dto.dailyLimit());
        validateLimits(perTransaction, daily);

        String reference = findOwned(userId, rawReference).getReference();
        pinVerifier.verify(userId, dto.pin());
        return tx.execute(status -> {
            VirtualCard card = lockOwned(userId, reference);
            card.updateLimits(perTransaction, daily);
            return toDto(card);
        });
    }

    /** Permanent. The card can never be used or shown again. */
    public VirtualCardDto cancel(Integer userId, String rawReference, String pin) {
        String reference = findOwned(userId, rawReference).getReference();
        pinVerifier.verify(userId, pin);
        return tx.execute(status -> {
            VirtualCard card = lockOwned(userId, reference);
            card.cancel(Instant.now());
            return toDto(card);
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<CardPaymentDto> payments(Integer userId, String rawReference, int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "page must be 0 or more, and size at least 1");
        }
        VirtualCard card = findOwned(userId, rawReference);
        Pageable pageable = PageRequest.of(page, Math.min(size, historyProps.maxPageSize()),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<Transaction> result = transactions.findByVirtualCardId(card.getId(), pageable);

        Map<Long, String> names = merchantService.findNamesByIds(result.getContent().stream()
                .map(Transaction::getMerchantId).filter(Objects::nonNull).collect(Collectors.toSet()));
        return PageResponse.of(result, result.getContent().stream()
                .map(t -> new CardPaymentDto(t.getReference(), names.get(t.getMerchantId()), t.getAmount(),
                        t.getCurrency(), t.getStatus(), t.getCreatedAt()))
                .toList());
    }

    // ------------------------------------------------------------ helpers

    private VirtualCard createCard(Integer userId, String reference, String number, String holderName,
            String label, BigDecimal perTransaction, BigDecimal daily) {
        // A soft limit: two requests at the very same moment can pass it by one card,
        // which is harmless
        if (cards.countByUserIdAndStatusNot(userId, VirtualCardStatus.CANCELLED) >= props.maxCardsPerUser()) {
            throw new AppException(ErrorCode.VIRTUAL_CARD_LIMIT_REACHED, "You can have at most "
                    + props.maxCardsPerUser() + " Payora cards. Cancel one to create another");
        }
        if (walletService.getMyWallet(userId).status() != WalletStatus.ACTIVE) {
            throw new AppException(ErrorCode.WALLET_NOT_ACTIVE);
        }
        YearMonth expiry = YearMonth.now(ZoneOffset.UTC).plusYears(props.validityYears());
        return cards.save(VirtualCard.issue(reference, userId, label, holderName,
                VirtualCardNumbers.last4(number), crypto.encryptNumber(number, reference),
                crypto.numberHash(number), expiry, perTransaction, daily));
    }

    private void validateLimits(BigDecimal perTransaction, BigDecimal daily) {
        if (perTransaction.compareTo(MIN_LIMIT) < 0 || perTransaction.compareTo(paymentProps.maxAmount()) > 0) {
            throw new AppException(ErrorCode.INVALID_AMOUNT, "The per-payment limit must be between "
                    + MIN_LIMIT + " and " + paymentProps.maxAmount());
        }
        if (daily.compareTo(perTransaction) < 0 || daily.compareTo(limits.dailyTransfer()) > 0) {
            throw new AppException(ErrorCode.INVALID_AMOUNT,
                    "The daily limit must be between the per-payment limit and "
                            + limits.dailyTransfer());
        }
    }

    private VirtualCard findOwned(Integer userId, String rawReference) {
        return cards.findByReferenceAndUserId(normalize(rawReference), userId)
                .orElseThrow(() -> new AppException(ErrorCode.VIRTUAL_CARD_NOT_FOUND));
    }

    private VirtualCard lockOwned(Integer userId, String rawReference) {
        return cards.findForUpdate(normalize(rawReference), userId)
                .orElseThrow(() -> new AppException(ErrorCode.VIRTUAL_CARD_NOT_FOUND));
    }

    private static String normalize(String raw) {
        String reference = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!REFERENCE.matcher(reference).matches()) {
            throw new AppException(ErrorCode.VIRTUAL_CARD_NOT_FOUND);
        }
        return reference;
    }

    private VirtualCardDto toDto(VirtualCard card) {
        Instant now = Instant.now();
        return toDto(card, spending.spentToday(card.getId(), now), now);
    }

    private VirtualCardDto toDto(VirtualCard c, BigDecimal spentToday, Instant now) {
        BigDecimal remaining = c.getDailyLimit().subtract(spentToday).max(BigDecimal.ZERO);
        return new VirtualCardDto(c.getReference(), c.getLabel(), "PAYORA", c.getHolderName(), c.getLast4(),
                VirtualCardNumbers.masked(c.getLast4()), c.getExpiryMonth(), c.getExpiryYear(), c.isExpired(now),
                c.getStatus(), c.getPerTransactionLimit(), c.getDailyLimit(), spentToday, remaining,
                c.isLockedOut(now) ? c.getLockedUntil() : null, c.getCreatedAt());
    }

    private static BigDecimal scaled(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY); // the DTO already allows at most 2 decimals
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /**
     * Card holder names are capital letters and spaces only, at most 26 characters,
     * like on a real card.
     */
    static String holderNameFrom(String fullname) {
        String name = Normalizer.normalize(fullname == null ? "" : fullname, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (name.isEmpty()) {
            return "PAYORA CARDHOLDER";
        }
        return name.length() > 26 ? name.substring(0, 26).trim() : name;
    }
}