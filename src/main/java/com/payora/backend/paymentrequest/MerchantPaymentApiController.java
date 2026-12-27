package com.payora.backend.paymentrequest;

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
import com.payora.backend.paymentrequest.dto.CreatePaymentRequest;
import com.payora.backend.paymentrequest.dto.PaymentDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchant-api/payments")
public class MerchantPaymentApiController {

    private final PaymentRequestService payments;

    public MerchantPaymentApiController(PaymentRequestService payments) {
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<PaymentDto> create(
            @AuthenticationPrincipal AuthenticatedMerchant merchant,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest dto) {
        return JsonResponse.success("Payment created", payments.create(merchant.merchantId(), dto, idempotencyKey));
    }

    @GetMapping("/{reference}")
    public JsonResponse<PaymentDto> get(@AuthenticationPrincipal AuthenticatedMerchant merchant,
                                        @PathVariable("reference") String reference) {
        return JsonResponse.success(payments.get(merchant.merchantId(), reference));
    }

    @GetMapping
    public JsonResponse<PageResponse<PaymentDto>> list(
            @AuthenticationPrincipal AuthenticatedMerchant merchant,
            @RequestParam(value = "status", required = false) PaymentStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return JsonResponse.success(payments.list(merchant.merchantId(), status, page, size));
    }

    @PostMapping("/{reference}/cancel")
    public JsonResponse<PaymentDto> cancel(@AuthenticationPrincipal AuthenticatedMerchant merchant,
                                           @PathVariable("reference") String reference) {
        return JsonResponse.success("Payment cancelled", payments.cancel(merchant.merchantId(), reference));
    }
}