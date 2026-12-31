package com.payora.backend.webhook;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.pin.PinVerifier;
import com.payora.backend.webhook.dto.ConfigureWebhookRequest;
import com.payora.backend.webhook.dto.WebhookEndpointDto;

@Service
public class WebhookEndpointService {

    private final WebhookEndpointRepository repository;
    private final MerchantService merchantService;
    private final PinVerifier pinVerifier;
    private final SecretCipher cipher;
    private final WebhookUrlPolicy urlPolicy;

    public WebhookEndpointService(WebhookEndpointRepository repository, MerchantService merchantService,
                                  PinVerifier pinVerifier, SecretCipher cipher, WebhookProperties props) {
        this.repository = repository;
        this.merchantService = merchantService;
        this.pinVerifier = pinVerifier;
        this.cipher = cipher;
        this.urlPolicy = new WebhookUrlPolicy(props.allowLocalTargets());
    }

    // Not @Transactional on purpose: PinVerifier runs in its own transaction.
    /** Creates the endpoint (the response then carries the signing secret, once) or updates its URL. */
    public WebhookEndpointDto configure(Integer ownerId, ConfigureWebhookRequest dto) {
        Long merchantId = merchantService.requireActiveMerchantId(ownerId);
        String url = urlPolicy.validate(dto.url());
        pinVerifier.verify(ownerId, dto.pin());

        Optional<WebhookEndpoint> existing = repository.findByMerchantId(merchantId);
        if (existing.isPresent()) {
            WebhookEndpoint endpoint = existing.get();
            endpoint.update(url, dto.enabled() == null ? endpoint.isEnabled() : dto.enabled());
            return WebhookEndpointDto.of(repository.save(endpoint), null);
        }

        String secret = WebhookSigner.generateSecret();
        WebhookEndpoint created = WebhookEndpoint.create(merchantId, url,
                cipher.encrypt(secret, WebhookEndpoint.aad(merchantId)), WebhookSigner.last4(secret));
        if (dto.enabled() != null && !dto.enabled()) {
            created.update(url, false);
        }
        return WebhookEndpointDto.of(repository.save(created), secret);
    }

    /** The old secret stops working immediately. */
    public WebhookEndpointDto rotateSecret(Integer ownerId, String pin) {
        Long merchantId = merchantService.requireActiveMerchantId(ownerId);
        pinVerifier.verify(ownerId, pin);

        WebhookEndpoint endpoint = find(merchantId);
        String secret = WebhookSigner.generateSecret();
        endpoint.replaceSecret(cipher.encrypt(secret, WebhookEndpoint.aad(merchantId)), WebhookSigner.last4(secret));
        return WebhookEndpointDto.of(repository.save(endpoint), secret);
    }

    @Transactional(readOnly = true)
    public WebhookEndpointDto get(Integer ownerId) {
        return WebhookEndpointDto.of(find(merchantService.getMerchantId(ownerId)), null);
    }

    @Transactional
    public void remove(Integer ownerId) {
        repository.delete(find(merchantService.getMerchantId(ownerId)));
    }

    private WebhookEndpoint find(Long merchantId) {
        return repository.findByMerchantId(merchantId)
                .orElseThrow(() -> new AppException(ErrorCode.WEBHOOK_NOT_CONFIGURED));
    }
}