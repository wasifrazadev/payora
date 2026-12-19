package com.payora.backend.linkedcard.gateway;

import java.math.BigDecimal;

public interface CardGateway {

    String tokenize(CardDetails details);
    
    ChargeResult charge(String token, BigDecimal amount, String reference);

    ChargeResult payout(String token, BigDecimal amount, String reference);
}