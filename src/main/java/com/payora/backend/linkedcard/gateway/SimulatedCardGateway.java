package com.payora.backend.linkedcard.gateway;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

@Component
public class SimulatedCardGateway implements CardGateway {

    // Only these test cards are allowed
    private static final Map<String, String> TEST_CARDS = Map.of(
            "4242424242424242", "ok",
            "5555555555554444", "ok",
            "4000000000000002", "declined",
            "4000000000009995", "nofunds"
    );

    @Override
    public String tokenize(CardDetails details) {
        String scenario = TEST_CARDS.get(details.number());
        if (scenario == null) {
            throw new AppException(
                ErrorCode.INVALID_CARD, 
                "Simulated mode: use a test card such as 4242 4242 4242 4242"
            );
        }
        
        return "tok_sim_" + scenario + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    @Override
    public ChargeResult charge(String token, BigDecimal amount, String reference) {
        // token format: tok_sim_<scenario>_<random>
        if (token == null || !token.startsWith("tok_sim_")) {
            return ChargeResult.declined(DeclineReason.DECLINED);
        }
        String scenario = token.split("_")[2];

        return switch (scenario) {
            case "declined" -> ChargeResult.declined(DeclineReason.DECLINED);
            case "nofunds" -> ChargeResult.declined(DeclineReason.INSUFFICIENT_FUNDS);
            default -> ChargeResult.ok("sim_ch_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        };
    }

    @Override
    public ChargeResult payout(String token, BigDecimal amount, String reference) {
        if (token == null || !token.startsWith("tok_sim_")) {
            return ChargeResult.declined(DeclineReason.DECLINED);
        }
        String scenario = token.split("_")[2];

        // 4000 0000 0000 0002: this card fails payout too, for testing purpose
        if ("declined".equals(scenario)) {
            return ChargeResult.declined(DeclineReason.DECLINED);
        }
        return ChargeResult.ok("sim_po_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
    }
}