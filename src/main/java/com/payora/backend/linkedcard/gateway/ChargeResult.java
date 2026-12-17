package com.payora.backend.linkedcard.gateway;

public record ChargeResult(boolean approved, String gatewayReference, DeclineReason declineReason) {

    public static ChargeResult ok(String gatewayReference) {
        return new ChargeResult(true, gatewayReference, null);
    }

    public static ChargeResult declined(DeclineReason reason) {
        return new ChargeResult(false, null, reason);
    }
}