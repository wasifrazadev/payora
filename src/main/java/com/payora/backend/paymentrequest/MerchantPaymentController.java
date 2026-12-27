package com.payora.backend.paymentrequest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.security.jwt.AuthenticatedUser;

@RestController
@RequestMapping("/api/v1/merchants/me/payments")
public class MerchantPaymentController {

    private final PaymentRequestService payments;
    private final MerchantService merchantService;

    public MerchantPaymentController(PaymentRequestService payments, MerchantService merchantService) {
        this.payments = payments;
        this.merchantService = merchantService;
    }

    @GetMapping
    public JsonResponse<PageResponse<PaymentDto>> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(value = "status", required = false) PaymentStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        Long merchantId = merchantService.getMerchantId(principal.id());
        return JsonResponse.success(payments.list(merchantId, status, page, size));
    }
}