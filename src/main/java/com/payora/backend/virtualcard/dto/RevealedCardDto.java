package com.payora.backend.virtualcard.dto;

/** Returned only after the PIN check. Never log it, never cache it. */
public record RevealedCardDto(String cardNumber, int expiryMonth, int expiryYear, String cvv, String holderName) {
    @Override
    public String toString() {
        return "RevealedCardDto[****]";
    }
}