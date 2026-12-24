package com.payora.backend.apikey;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.apikey.dto.ApiKeyCreatedDto;
import com.payora.backend.apikey.dto.ApiKeyDto;
import com.payora.backend.apikey.dto.CreateApiKeyRequest;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.pin.PinVerifier;

@Service
public class ApiKeyService {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyService.class);

    private final ApiKeyRepository repository;
    private final MerchantService merchantService;
    private final PinVerifier pinVerifier;
    private final ApiKeyProperties props;

    public ApiKeyService(ApiKeyRepository repository, MerchantService merchantService,
            PinVerifier pinVerifier, ApiKeyProperties props) {
        this.repository = repository;
        this.merchantService = merchantService;
        this.pinVerifier = pinVerifier;
        this.props = props;
    }

    // ------------------------------------------------------------ 
    // Dashboard (JWT, owner)
    // ------------------------------------------------------------ 

    // Not @Transactional: PinVerifier runs in its own transaction and must commit
    // (including failed-attempt counters) independently of anything around it.
    public ApiKeyCreatedDto create(Integer ownerId, CreateApiKeyRequest dto) {
        Long merchantId = merchantService.requireActiveMerchantId(ownerId);
        pinVerifier.verify(ownerId, dto.pin());

        // Soft limit: two simultaneous requests can exceed it by one, which is harmless.
        if (repository.countByMerchantIdAndStatus(merchantId, ApiKeyStatus.ACTIVE) >= props.maxKeysPerMerchant()) {
            throw new AppException(ErrorCode.API_KEY_LIMIT_REACHED,
                    "You can have at most " + props.maxKeysPerMerchant()
                            + " active API keys. Revoke one to create another");
        }

        ApiKeyCodec.GeneratedKey generated = ApiKeyCodec.generate();
        ApiKey saved = repository.save(ApiKey.issue(merchantId, dto.name().trim(), generated));
        return ApiKeyCreatedDto.of(saved, generated.raw());
    }

    @Transactional(readOnly = true)
    public List<ApiKeyDto> list(Integer ownerId) {
        Long merchantId = merchantService.getMerchantId(ownerId);
        return repository.findByMerchantIdOrderByIdDesc(merchantId).stream().map(ApiKeyDto::from).toList();
    }

    @Transactional
    public void revoke(Integer ownerId, Long keyId) {
        Long merchantId = merchantService.getMerchantId(ownerId);
        // Looked up by id AND merchant, so one merchant can never touch another merchant's key
        ApiKey key = repository.findByIdAndMerchantId(keyId, merchantId)
                .orElseThrow(() -> new AppException(ErrorCode.API_KEY_NOT_FOUND));
        key.revoke();
    }

    // ------------------------------------------------------------ 
    // Merchant API 
    // ------------------------------------------------------------ 

    // Not @Transactional: touchLastUsed is a write and must not run inside a read-only transaction.
    public AuthenticatedMerchant authenticate(String rawKey) {
        ApiKey key = repository.findByKeyHash(ApiKeyCodec.hash(rawKey))
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_API_KEY));

        // A hash match means the caller really holds this key, so saying "revoked" leaks nothing.
        if (!key.isActive()) {
            throw new AppException(ErrorCode.API_KEY_REVOKED);
        }
        merchantService.requireActive(key.getMerchantId());

        markUsed(key.getId());
        return new AuthenticatedMerchant(key.getMerchantId(), key.getId());
    }

    private void markUsed(Long keyId) {
        try {
            Instant now = Instant.now();
            repository.touchLastUsed(keyId, now, now.minusSeconds(props.lastUsedThrottleSeconds()));
        } catch (RuntimeException e) {
            // Usage tracking is best-effort and must never fail an authenticated request.
            log.warn("Could not update last_used_at for API key {}", keyId, e);
        }
    }
}