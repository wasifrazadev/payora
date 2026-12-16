package com.payora.backend.linkedcard.gateway;

public interface CardGateway {

    String tokenize(CardDetails details);
    
}