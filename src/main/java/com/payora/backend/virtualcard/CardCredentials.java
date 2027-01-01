package com.payora.backend.virtualcard;

/**
 * What a customer types on the checkout page. The number and CVV never reach a
 * log.
 */
public record CardCredentials(String number, int expiryMonth, int expiryYear, String cvv) {
    @Override
    public String toString() {
        return "CardCredentials[****]";
    }
}