package com.payora.backend.pin.dto;

public record PinStatusDto(
    boolean hasPin, 
    boolean locked
) {}