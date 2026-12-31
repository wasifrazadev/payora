package com.payora.backend.webhook.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payora.backend.webhook.WebhookEndpoint;
import com.payora.backend.webhook.WebhookSigner;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookEndpointDto(
        String url,
        boolean enabled,
        String secretHint,         // whsec_...abcd
        String signingSecret,      // only in the response that creates or rotates the secret
        Instant createdAt,
        Instant updatedAt
) {
    public static WebhookEndpointDto of(WebhookEndpoint e, String signingSecret) {
        return new WebhookEndpointDto(e.getUrl(), e.isEnabled(), WebhookSigner.SECRET_PREFIX + "..." + e.getSecretLast4(),
                signingSecret, e.getCreatedAt(), e.getUpdatedAt());
    }

    @Override
    public String toString() {
        return "WebhookEndpointDto[****]";
    }
}