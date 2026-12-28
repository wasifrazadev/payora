package com.payora.backend.refund;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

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
import com.payora.backend.paymentrequest.PaymentRequestService;
import com.payora.backend.refund.dto.CreateRefundRequest;
import com.payora.backend.refund.dto.RefundDto;
import com.payora.backend.transaction.HistoryProperties;

@Service
public class RefundService {

    private static final Pattern REFERENCE = Pattern.compile("^RFD-[A-Z2-9]{12}$");

    private final RefundRepository repository;
    private final RefundSettlementService settlement;
    private final HistoryProperties historyProps;

    public RefundService(RefundRepository repository, RefundSettlementService settlement,
                         HistoryProperties historyProps) {
        this.repository = repository;
        this.settlement = settlement;
        this.historyProps = historyProps;
    }

    // Not @Transactional on purpose: a unique-constraint violation must surface here,
    // where it can be turned into a replay, instead of at some later commit.
    public RefundDto create(Long merchantId, String rawPaymentReference, CreateRefundRequest dto, String rawKey) {
        String key = IdempotencyKeys.require(rawKey);
        String paymentReference = PaymentRequestService.normalizeReference(rawPaymentReference);
        // The DTO allows at most 2 decimals, so this never rounds anything
        BigDecimal amount = dto.amount().setScale(2, RoundingMode.UNNECESSARY);
        String reason = (dto.reason() == null || dto.reason().isBlank()) ? null : dto.reason().trim();
        String fingerprint = Fingerprints.sha256("REFUND", paymentReference, amount.toPlainString(),
                reason == null ? "" : reason);

        Optional<Refund> existing = repository.findByMerchantIdAndIdempotencyKey(merchantId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        try {
            return settlement.refund(merchantId, paymentReference, amount, reason, key, fingerprint);
        } catch (DataIntegrityViolationException e) {
            // The same key arrived twice at the same moment: the loser gets the winner's refund
            Optional<Refund> winner = repository.findByMerchantIdAndIdempotencyKey(merchantId, key);
            if (winner.isPresent()) {
                return replay(winner.get(), fingerprint);
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public RefundDto get(Long merchantId, String rawReference) {
        String reference = rawReference == null ? "" : rawReference.trim().toUpperCase(Locale.ROOT);
        if (!REFERENCE.matcher(reference).matches()) {
            throw new AppException(ErrorCode.REFUND_NOT_FOUND);
        }
        return repository.findByReferenceAndMerchantId(reference, merchantId)
                .map(RefundDto::from)
                .orElseThrow(() -> new AppException(ErrorCode.REFUND_NOT_FOUND));
    }

    /** Newest first. Pass a payment reference to see the refunds of one payment only. */
    @Transactional(readOnly = true)
    public PageResponse<RefundDto> list(Long merchantId, String rawPaymentReference, int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "page must be 0 or more, and size at least 1");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, historyProps.maxPageSize()),
                Sort.by(Sort.Direction.DESC, "id"));

        Page<Refund> result = (rawPaymentReference == null || rawPaymentReference.isBlank())
                ? repository.findByMerchantId(merchantId, pageable)
                : repository.findByMerchantIdAndPaymentReference(
                        merchantId, PaymentRequestService.normalizeReference(rawPaymentReference), pageable);

        return PageResponse.of(result, result.getContent().stream().map(RefundDto::from).toList());
    }

    private RefundDto replay(Refund existing, String fingerprint) {
        if (!existing.getRequestFingerprint().equals(fingerprint)) {
            throw new AppException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return RefundDto.from(existing);
    }
}