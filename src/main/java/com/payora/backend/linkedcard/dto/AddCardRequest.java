package com.payora.backend.linkedcard.dto;

import jakarta.validation.constraints.*;

public record AddCardRequest(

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
        String cvv,

        @NotBlank(message = "Cardholder name must be 2-50 letters")
        @Pattern(regexp = "^[A-Za-z][A-Za-z .'-]{1,49}$", message = "Cardholder name must be 2-50 letters")
        String holderName
) {
    @Override
    public String toString() {
        return "AddCardRequest[****]";
    }
}