package com.payora.backend.paymentrequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.Fingerprints;
import com.payora.backend.common.IdempotencyKeys;
import com.payora.backend.common.PageResponse;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.paymentrequest.dto.CheckoutDto;
import com.payora.backend.paymentrequest.dto.CreatePaymentRequest;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.platform.FeeService;
import com.payora.backend.transaction.HistoryProperties;
import com.payora.backend.transaction.Transaction;
import com.payora.backend.wallet.WalletProperties;

@Service
public class PaymentRequestService {

    
    private static final Logger log = LoggerFactory.getLogger(PaymentRequestService.class);
    private static final Pattern REFERENCE = Pattern.compile("^PAY-[A-Z2-9]{12}$");
    private static final BigDecimal MIN_NET = new BigDecimal("0.01");

    private final PaymentRequestRepository repository;
    private final MerchantService merchantService;
    private final FeeService feeService;
    private final PaymentProperties props;
    private final WalletProperties walletProps;
    private final HistoryProperties historyProps;
    private final ReturnUrlPolicy returnUrls;
    private final PaymentExpiryService expiry;

    public PaymentRequestService(
            PaymentRequestRepository repository, MerchantService merchantService,
            FeeService feeService, PaymentProperties props, PaymentExpiryService expiry,
            WalletProperties walletProps, HistoryProperties historyProps) {
        this.repository = repository;
        this.merchantService = merchantService;
        this.feeService = feeService;
        this.props = props;
        this.walletProps = walletProps;
        this.historyProps = historyProps;
        this.expiry = expiry;
        this.returnUrls = new ReturnUrlPolicy(props.allowInsecureReturnUrls());
    }

    // ------------------------------------------------------------ merchant side

    // Not @Transactional on purpose: a unique-constraint violation must surface
    // right here,
    // where it can be turned into a replay or a clear error, instead of at some
    // later commit.
    public PaymentDto create(Long merchantId, CreatePaymentRequest dto, String rawKey) {
        String key = IdempotencyKeys.require(rawKey);
        BigDecimal amount = validateAmount(dto.amount());
        String returnUrl = returnUrls.validate(dto.returnUrl());
        String orderId = blankToNull(dto.orderId());
        String description = dto.description().trim();
        String fingerprint = Fingerprints.sha256("PAYMENT", amount.toPlainString(),
                orderId == null ? "" : orderId, description, returnUrl == null ? "" : returnUrl);

        // Replay first: a retry of a request that already succeeded returns the same
        // payment
        Optional<PaymentRequest> existing = repository.findByMerchantIdAndIdempotencyKey(merchantId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        FeeService.FeeQuote quote = feeService.quotePayment(amount);
        if (quote.net().compareTo(MIN_NET) < 0) {
            throw new AppException(ErrorCode.INVALID_AMOUNT, "Amount is too small to cover the platform fee");
        }

        Instant now = Instant.now();
        if (orderId != null) {
            // an expired payment must not block its order id
            for (String reference : repository.findStaleReferencesForOrder(merchantId, orderId, now)) {
                expiry.expire(reference);
            }
        }

        try {
            PaymentRequest saved = repository.save(PaymentRequest.create(
                    merchantId, orderId, description, returnUrl, amount, quote.fee(), quote.net(),
                    walletProps.currency(), key, fingerprint, now.plus(Duration.ofMinutes(props.expiryMinutes()))));
            return toMerchantDto(saved, now);

        } catch (DataIntegrityViolationException e) {
            // Two identical requests at the same time: the loser of the race gets the
            // winner's payment
            Optional<PaymentRequest> winner = repository.findByMerchantIdAndIdempotencyKey(merchantId, key);
            if (winner.isPresent()) {
                return replay(winner.get(), fingerprint);
            }
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("uq_payment_requests_open_order")) {
                throw new AppException(ErrorCode.PAYMENT_ORDER_EXISTS);
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public PaymentDto get(Long merchantId, String rawReference) {
        // Looked up by reference AND merchant: another merchant's payment looks like it
        // does not exist
        PaymentRequest payment = repository
                .findByReferenceAndMerchantId(normalizeReference(rawReference), merchantId)
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));
        return toMerchantDto(payment, Instant.now());
    }

    /**
     * Newest first. A payment whose time is up shows as EXPIRED right away, but the
     * status filter only sees it once the job has run.
     */
    @Transactional(readOnly = true)
    public PageResponse<PaymentDto> list(Long merchantId, PaymentStatus status, int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "page must be 0 or more, and size at least 1");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, historyProps.maxPageSize()),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<PaymentRequest> result = (status == null)
                ? repository.findByMerchantId(merchantId, pageable)
                : repository.findByMerchantIdAndStatus(merchantId, status, pageable);

        Instant now = Instant.now();
        return PageResponse.of(result, result.getContent().stream().map(p -> toMerchantDto(p, now)).toList());
    }

    @Transactional
    public PaymentDto cancel(Long merchantId, String rawReference) {
        // Lock first (same order as paying), then check the owner
        PaymentRequest payment = repository.findByReferenceForUpdate(normalizeReference(rawReference))
                .filter(p -> p.getMerchantId().equals(merchantId))
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));
        Instant now = Instant.now();
        payment.cancel(now);
        return toMerchantDto(payment, now);
    }

    // ------------------------------------------------------------ customer side

    @Transactional(readOnly = true)
    public CheckoutDto getForCheckout(String rawReference) {
        PaymentRequest p = findByReference(rawReference);
        String merchantName = merchantService.findNamesByIds(Set.of(p.getMerchantId())).get(p.getMerchantId());
        return new CheckoutDto(p.getReference(), merchantName, p.getDescription(), p.getAmount(), p.getCurrency(),
                p.effectiveStatus(Instant.now()), p.getExpiresAt(), p.getReturnUrl());
    }

    /**
     * A clear error before the customer's PIN is checked. The binding check happens
     * again under a lock.
     */
    @Transactional(readOnly = true)
    public void requirePayable(String rawReference) {
        findByReference(rawReference).requirePayable(Instant.now());
    }

    @Transactional(readOnly = true)
    public PaymentReceiptDto receiptFor(Transaction txn) {
        PaymentRequest p = repository.findByTransactionId(txn.getId())
                .orElseThrow(() -> new IllegalStateException("No payment found for transaction " + txn.getReference()));
        String merchantName = merchantService.findNamesByIds(Set.of(p.getMerchantId())).get(p.getMerchantId());
        return new PaymentReceiptDto(p.getReference(), p.getStatus(), p.getAmount(), p.getCurrency(),
                merchantName, txn.getReference(), p.getPaidAt(), p.getReturnUrl());
    }

    // ------------------------------------------------------------ housekeeping

    /**
     * Marks payments whose time is up as EXPIRED and queues their webhook events
     * (up to 500 per run).
     */
    public int expireStale() {
        int expired = 0;
        for (String reference : repository.findStaleReferences(Instant.now(), PageRequest.of(0, 500))) {
            try {
                if (expiry.expire(reference)) {
                    expired++;
                }
            } catch (RuntimeException e) {
                log.error("Could not expire payment {}", reference, e); // one bad row must not block the others
            }
        }
        return expired;
    }

    // ------------------------------------------------------------ helpers

    public static String normalizeReference(String raw) {
        String reference = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!REFERENCE.matcher(reference).matches()) {
            throw new AppException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        return reference;
    }

    private PaymentRequest findByReference(String rawReference) {
        return repository.findByReference(normalizeReference(rawReference))
                .orElseThrow(() -> new AppException(ErrorCode.PAYMENT_NOT_FOUND));
    }

    private PaymentDto replay(PaymentRequest existing, String fingerprint) {
        if (!existing.getRequestFingerprint().equals(fingerprint)) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return toMerchantDto(existing, Instant.now());
    }

    private BigDecimal validateAmount(BigDecimal raw) {
        // The DTO already allows at most 2 decimals, so this never rounds anything
        BigDecimal amount = raw.setScale(2, RoundingMode.UNNECESSARY);
        if (amount.compareTo(props.minAmount()) < 0 || amount.compareTo(props.maxAmount()) > 0) {
            throw new AppException(ErrorCode.INVALID_AMOUNT, "Amount must be between "
                    + props.minAmount() + " and " + props.maxAmount() + " " + walletProps.currency());
        }
        return amount;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private PaymentDto toMerchantDto(PaymentRequest p, Instant now) {
        PaymentStatus effective = p.effectiveStatus(now);
        String checkoutUrl = effective == PaymentStatus.CREATED
                ? props.checkoutBaseUrl() + "/" + p.getReference()
                : null;
        return new PaymentDto(p.getReference(), p.getOrderId(), p.getDescription(), p.getAmount(),
                p.getFeeAmount(), p.getNetAmount(), p.getRefundedAmount(), p.getCurrency(), effective, checkoutUrl,
                p.getReturnUrl(),
                p.getExpiresAt(), p.getPaidAt(), p.getCancelledAt(), p.getCreatedAt());
    }
}