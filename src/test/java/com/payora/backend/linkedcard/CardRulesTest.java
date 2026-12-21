package com.payora.backend.linkedcard;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CardRulesTest {
    @Test
    void luhn_acceptsValidNumbers() {
        assertThat(CardRules.passesLuhn("4242424242424242")).isTrue();
        assertThat(CardRules.passesLuhn("5555555555554444")).isTrue();
    }

    @Test
    void luhn_catchesTypos() {
        assertThat(CardRules.passesLuhn("4242424242424241")).isFalse(); 
        assertThat(CardRules.passesLuhn("4242424242424224")).isFalse();
    }

    @Test
    void detectsOnlyVisaAndMastercard() {
        assertThat(CardRules.detectBrand("4242424242424242")).contains(CardBrand.VISA);
        assertThat(CardRules.detectBrand("5555555555554444")).contains(CardBrand.MASTERCARD);
        assertThat(CardRules.detectBrand("2221000000000009")).contains(CardBrand.MASTERCARD);
        assertThat(CardRules.detectBrand("378282246310005")).isEmpty();    // Amex
        assertThat(CardRules.detectBrand("6011111111111117")).isEmpty();   // Discover
    }
}