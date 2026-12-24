package com.payora.backend.apikey;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.apikey.dto.MerchantAccountDto;
import com.payora.backend.common.JsonResponse;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.merchant.dto.MerchantResponseDto;

@RestController
@RequestMapping("/api/v1/merchant-api")
public class MerchantApiController {

    private final MerchantService merchantService;

    public MerchantApiController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    /** Smoke-test endpoint: proves that a key works and shows which merchant it belongs to. */
    @GetMapping("/account")
    public JsonResponse<MerchantAccountDto> account(@AuthenticationPrincipal AuthenticatedMerchant merchant) {
        MerchantResponseDto m = merchantService.getById(merchant.merchantId());
        return JsonResponse.success(new MerchantAccountDto(
                m.businessName(), m.status(), m.wallet().balance(), m.wallet().currency()));
    }
}