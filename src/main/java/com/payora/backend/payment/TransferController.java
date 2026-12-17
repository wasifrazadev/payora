package com.payora.backend.payment;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.payment.dto.TransferRequest;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.transaction.dto.TransactionResponseDto;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    private final MoneyService moneyService;

    public TransferController(MoneyService moneyService) {
        this.moneyService = moneyService;
    }

    @PostMapping
    public JsonResponse<TransactionResponseDto> transfer(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody TransferRequest dto
    ) {
        return JsonResponse.success("Transfer successful", moneyService.transfer(usr.id(), dto, idempotencyKey));
    }
}