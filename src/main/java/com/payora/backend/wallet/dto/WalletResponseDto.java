package com.payora.backend.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.payora.backend.wallet.Wallet;
import com.payora.backend.wallet.WalletStatus;

public record WalletResponseDto(
    String walletNumber,
    @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance,
    String currency,
    WalletStatus status,
    Instant createdAt
) {
    public static WalletResponseDto from(Wallet w) {
        return new WalletResponseDto(
            w.getWalletNumber(), 
            w.getBalance(), 
            w.getCurrency(),
            w.getStatus(),
            w.getCreatedAt()
        );
    }
}