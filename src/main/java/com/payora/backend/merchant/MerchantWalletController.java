package com.payora.backend.merchant;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.merchant.dto.MerchantTransferRequest;
import com.payora.backend.payment.MoneyService;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchants/me/wallet")
public class MerchantWalletController {

    private final MoneyService moneyService;

    public MerchantWalletController(MoneyService moneyService) {
        this.moneyService = moneyService;
    }

    @PostMapping("/deposit")
    public JsonResponse<TransactionResponseDto> deposit(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody MerchantTransferRequest dto
    ) {
        return JsonResponse.success("Deposited to merchant wallet",
                moneyService.depositToMerchant(usr.id(), dto, idempotencyKey));
    }

    @PostMapping("/withdraw")
    public JsonResponse<TransactionResponseDto> withdraw(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody MerchantTransferRequest dto
    ) {
        return JsonResponse.success("Withdrawn from merchant wallet",
                moneyService.withdrawFromMerchant(usr.id(), dto, idempotencyKey));
    }
}