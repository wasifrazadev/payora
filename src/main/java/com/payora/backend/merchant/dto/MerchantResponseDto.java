package com.payora.backend.merchant.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.merchant.MerchantStatus;
import com.payora.backend.wallet.dto.WalletResponseDto;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MerchantResponseDto(
        String businessName,
        String supportEmail,
        String websiteUrl,
        String description,
        MerchantStatus status,
        String statusReason,
        Instant approvedAt,
        Instant createdAt,
        WalletResponseDto wallet
) {}