package com.payora.backend.linkedcard;

import java.util.Optional;

final class CardRules {

    private CardRules() {}

    static boolean passesLuhn(String number) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = number.length() - 1; i >= 0; i--) {
            int digit = number.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) digit -= 9;
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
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