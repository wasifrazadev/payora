package com.payora.backend.refund;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.apikey.AuthenticatedMerchant;
import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.refund.dto.CreateRefundRequest;
import com.payora.backend.refund.dto.RefundDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchant-api")
public class MerchantRefundApiController {

    private final RefundService refunds;

    public MerchantRefundApiController(RefundService refunds) {
        this.refunds = refunds;
    }

    @PostMapping("/payments/{reference}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<RefundDto> create(
            @AuthenticationPrincipal AuthenticatedMerchant merchant,
            @PathVariable("reference") String paymentReference,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateRefundRequest dto) {
        return JsonResponse.success("Refund created",
                refunds.create(merchant.merchantId(), paymentReference, dto, idempotencyKey));
    }

    @GetMapping("/refunds/{reference}")
    public JsonResponse<RefundDto> get(@AuthenticationPrincipal AuthenticatedMerchant merchant,
                                       @PathVariable("reference") String reference) {
        return JsonResponse.success(refunds.get(merchant.merchantId(), reference));
    }

    @GetMapping("/refunds")
    public JsonResponse<PageResponse<RefundDto>> list(
            @AuthenticationPrincipal AuthenticatedMerchant merchant,
            @RequestParam(value = "payment", required = false) String paymentReference,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return JsonResponse.success(refunds.list(merchant.merchantId(), paymentReference, page, size));
    }
}