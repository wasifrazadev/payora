package com.payora.backend.linkedcard.gateway;

public record CardDetails(String number, int expiryMonth, int expiryYear, String cvv, String holderName) {

    @Override
    public String toString() {
        return "CardDetails[****]"; 
    }
}