package com.payora.backend.virtualcard.dto;

import com.payora.backend.virtualcard.CardCredentials;
import com.payora.backend.virtualcard.VirtualCardNumbers;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PayWithCardRequest(

        @NotBlank(message = "Card number must be 16 digits")
        @Pattern(regexp = "^[0-9 \\-]{16,23}$", message = "Card number must be 16 digits")
        String cardNumber,

        @NotNull(message = "Expiry month must be between 1 and 12")
        @Min(value = 1, message = "Expiry month must be between 1 and 12")
        @Max(value = 12, message = "Expiry month must be between 1 and 12")
        Integer expiryMonth,

        @NotNull(message = "Expiry year must be a 4-digit year")
        @Min(value = 2000, message = "Expiry year must be a 4-digit year")
        @Max(value = 2100, message = "Expiry year must be a 4-digit year")
        Integer expiryYear,

        @NotBlank(message = "CVV must be 3 digits")
        @Pattern(regexp = "^\\d{3}$", message = "CVV must be 3 digits")
        String cvv
) {
    public CardCredentials toCredentials() {
        return new CardCredentials(VirtualCardNumbers.normalize(cardNumber), expiryMonth, expiryYear, cvv);
    }

    @Override
    public String toString() {
        return "PayWithCardRequest[****]";
    }
}