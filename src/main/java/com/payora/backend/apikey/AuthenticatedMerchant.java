package com.payora.backend.apikey;

/**
 * The merchant behind a valid API key. Plays the same role for the merchant API
 * that AuthenticatedUser plays for JWT.
 */
public record AuthenticatedMerchant(Long merchantId, Long apiKeyId) {
}