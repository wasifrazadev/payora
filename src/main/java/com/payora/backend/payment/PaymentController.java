package com.payora.backend.payment;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.payment.dto.TopUpRequest;
import com.payora.backend.payment.dto.WithdrawRequest;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/wallet")
public class PaymentController {

    private final MoneyService moneyService;

    public PaymentController(MoneyService moneyService) {
        this.moneyService = moneyService;
    }

    @PostMapping("/topup")
    public JsonResponse<TransactionResponseDto> topUp(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody TopUpRequest dto
    ) {
        return JsonResponse.success("Top-up successful", moneyService.topUp(usr.id(), dto.cardId(), dto.amount(), idempotencyKey));
    }

    @PostMapping("/withdraw")
    public JsonResponse<TransactionResponseDto> withdraw(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody WithdrawRequest dto
    ) {
        return JsonResponse.success("Withdrawal successful", moneyService.withdraw(usr.id(), dto, idempotencyKey));
    }
}