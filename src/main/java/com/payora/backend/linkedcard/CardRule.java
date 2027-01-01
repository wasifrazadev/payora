package com.payora.backend.linkedcard;

import java.util.Optional;

import com.payora.backend.common.Luhn;

final class CardRules {

    private CardRules() {}

    static boolean passesLuhn(String number) {
        return Luhn.isValid(number);
    }

    static Optional<CardBrand> detectBrand(String number) {
        if (number.startsWith("4")) {
            return Optional.of(CardBrand.VISA);
        }
        int firstTwo = Integer.parseInt(number.substring(0, 2));
        int firstFour = Integer.parseInt(number.substring(0, 4));
        if ((firstTwo >= 51 && firstTwo <= 55) || (firstFour >= 2221 && firstFour <= 2720)) {
            return Optional.of(CardBrand.MASTERCARD);
        }
        return Optional.empty();
    }
}