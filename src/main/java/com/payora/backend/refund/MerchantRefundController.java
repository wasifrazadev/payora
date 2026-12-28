package com.payora.backend.refund;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.refund.dto.RefundDto;
import com.payora.backend.security.jwt.AuthenticatedUser;

/** Owner dashboard (JWT): read-only view of the merchant's refunds. */
@RestController
@RequestMapping("/api/v1/merchants/me/refunds")
public class MerchantRefundController {

    private final RefundService refunds;
    private final MerchantService merchantService;

    public MerchantRefundController(RefundService refunds, MerchantService merchantService) {
        this.refunds = refunds;
        this.merchantService = merchantService;
    }

    @GetMapping
    public JsonResponse<PageResponse<RefundDto>> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(value = "payment", required = false) String paymentReference,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        Long merchantId = merchantService.getMerchantId(principal.id());
        return JsonResponse.success(refunds.list(merchantId, paymentReference, page, size));
    }
}