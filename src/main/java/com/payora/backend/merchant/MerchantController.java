package com.payora.backend.merchant;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.merchant.dto.MerchantResponseDto;
import com.payora.backend.merchant.dto.RegisterMerchantRequest;
import com.payora.backend.merchant.dto.UpdateMerchantRequest;
import com.payora.backend.security.jwt.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchants")
public class MerchantController {

    private final MerchantService merchantService;

    public MerchantController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<MerchantResponseDto> register(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody RegisterMerchantRequest dto
    ) {
        MerchantResponseDto created = merchantService.register(usr.id(), dto);
        String message = created.status() == MerchantStatus.ACTIVE
                ? "Merchant account created"
                : "Application submitted. We will review it shortly";
        return JsonResponse.success(message, created);
    }

    @GetMapping("/me")
    public JsonResponse<MerchantResponseDto> me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return JsonResponse.success(merchantService.getMine(principal.id()));
    }

    @PutMapping("/me")
    public JsonResponse<MerchantResponseDto> update(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody UpdateMerchantRequest dto
    ) {
        return JsonResponse.success("Merchant profile updated", merchantService.updateProfile(usr.id(), dto));
    }
}