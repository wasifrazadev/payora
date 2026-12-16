package com.payora.backend.linkedcard.dto;

import java.time.Instant;

import com.payora.backend.linkedcard.CardBrand;
import com.payora.backend.linkedcard.LinkedCard;

public record CardResponseDto(
        Long id,
        CardBrand brand,
        String last4,
        int expiryMonth,
        int expiryYear,
        String holderName,
        boolean expired,
        Instant createdAt
) {
    public static CardResponseDto from(LinkedCard c) {
        return new CardResponseDto(c.getId(), c.getBrand(), c.getLast4(), c.getExpiryMonth(),
                c.getExpiryYear(), c.getHolderName(), c.isExpired(), c.getCreatedAt());
    }
}