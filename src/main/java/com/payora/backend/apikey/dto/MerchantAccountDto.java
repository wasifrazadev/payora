package com.payora.backend.apikey.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.payora.backend.merchant.MerchantStatus;

public record MerchantAccountDto(
        String businessName,
        MerchantStatus status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance,
        String currency
) {}