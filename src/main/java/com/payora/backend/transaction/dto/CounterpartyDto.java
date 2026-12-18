package com.payora.backend.transaction.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CounterpartyDto(
        String type,        // USER ya CARD
        String name,        // "Ali Khan" ya "VISA ****4242"
        String username,    // sirf USER ke liye
        String avatar       // sirf USER ke liye, full URL
) {}