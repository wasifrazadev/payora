package com.payora.backend.webhook;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, Long> {

    Optional<WebhookEndpoint> findByMerchantId(Long merchantId);
}