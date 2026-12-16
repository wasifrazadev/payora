package com.payora.backend.linkedcard.gateway;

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
}