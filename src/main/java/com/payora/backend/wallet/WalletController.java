package com.payora.backend.wallet;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.wallet.dto.WalletResponseDto;

@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public JsonResponse<WalletResponseDto> me(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(walletService.getMyWallet(usr.id()));
    }
}
