package com.payora.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.payora.backend.apikey.ApiKeyCodec;
import com.payora.backend.apikey.ApiKeyProperties;
import com.payora.backend.apikey.ApiKeyStatus;
import com.payora.backend.apikey.AuthenticatedMerchant;
import com.payora.backend.apikey.dto.ApiKeyCreatedDto;
import com.payora.backend.apikey.dto.ApiKeyDto;
import com.payora.backend.apikey.dto.CreateApiKeyRequest;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.support.Concurrent;

class ApiKeyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ApiKeyProperties props;

    private Timestamp lastUsed(Long keyId) {
        return jdbc.queryForObject("SELECT last_used_at FROM api_keys WHERE id = ?", Timestamp.class, keyId);
    }

    @Test
    void create_returnsTheKeyOnce_andStoresOnlyItsHash() {
        TestUser owner = newUser();
        registerMerchant(owner);

        ApiKeyCreatedDto created = createApiKey(owner);

        assertThat(ApiKeyCodec.hasValidFormat(created.key())).isTrue();
        assertThat(scalar("SELECT count(*) FROM api_keys WHERE key_hash = ?",
                ApiKeyCodec.hash(created.key()))).isEqualTo(1);
        assertThat(scalar("SELECT count(*) FROM api_keys WHERE key_hash = ?", created.key())).isZero();

        ApiKeyDto listed = apiKeyService.list(owner.id()).get(0);
        assertThat(listed.maskedKey()).startsWith("payora_sk_").contains("...").isNotEqualTo(created.key());
        assertThat(listed.status()).isEqualTo(ApiKeyStatus.ACTIVE);
    }

    @Test
    void authenticate_identifiesTheMerchant_andWritesUsageAtMostOncePerThrottleWindow() {
        TestUser owner = newUser();
        registerMerchant(owner);
        ApiKeyCreatedDto created = createApiKey(owner);

        AuthenticatedMerchant merchant = apiKeyService.authenticate(created.key());

        assertThat(merchant.merchantId()).isEqualTo(merchantIdOf(owner));
        assertThat(merchant.apiKeyId()).isEqualTo(created.id());
        Timestamp first = lastUsed(created.id());
        assertThat(first).isNotNull();

        apiKeyService.authenticate(created.key());
        assertThat(lastUsed(created.id())).isEqualTo(first);     // throttled: no second write in the window
    }

    @Test
    void authenticate_rejectsUnknownAndRevokedKeys() {
        TestUser owner = newUser();
        registerMerchant(owner);
        ApiKeyCreatedDto created = createApiKey(owner);
        String unknown = ApiKeyCodec.generate().raw();

        assertError(ErrorCode.INVALID_API_KEY, () -> apiKeyService.authenticate(unknown));

        apiKeyService.revoke(owner.id(), created.id());
        assertError(ErrorCode.API_KEY_REVOKED, () -> apiKeyService.authenticate(created.key()));
        apiKeyService.revoke(owner.id(), created.id());          // revoking twice is harmless
    }

    @Test
    void authenticate_failsWhileTheMerchantIsSuspended_andWorksAgainAfterReactivation() {
        TestUser owner = newUser();
        registerMerchant(owner);
        ApiKeyCreatedDto created = createApiKey(owner);
        Long merchantId = merchantIdOf(owner);

        merchantService.suspend(merchantId, "Under review");
        assertError(ErrorCode.MERCHANT_NOT_ACTIVE, () -> apiKeyService.authenticate(created.key()));

        merchantService.reactivate(merchantId);
        assertThat(apiKeyService.authenticate(created.key()).merchantId()).isEqualTo(merchantId);
    }

    @Test
    void create_needsTheCorrectPin_andCreatesNothingOtherwise() {
        TestUser owner = newUser();
        registerMerchant(owner);

        assertError(ErrorCode.INVALID_PIN,
                () -> apiKeyService.create(owner.id(), new CreateApiKeyRequest("Server", "111222")));

        assertThat(apiKeyService.list(owner.id())).isEmpty();
    }

    @Test
    void create_stopsAtTheKeyLimit_untilOneIsRevoked() {
        TestUser owner = newUser();
        registerMerchant(owner);
        for (int i = 0; i < props.maxKeysPerMerchant(); i++) {
            createApiKey(owner);
        }

        assertError(ErrorCode.API_KEY_LIMIT_REACHED, () -> createApiKey(owner));

        apiKeyService.revoke(owner.id(), apiKeyService.list(owner.id()).get(0).id());
        createApiKey(owner);                                     // a revoked key frees a slot
    }

    @Test
    void anotherMerchantCannotRevokeMyKey() {
        TestUser a = newUser();
        TestUser b = newUser();
        registerMerchant(a);
        registerMerchant(b);
        ApiKeyCreatedDto created = createApiKey(a);

        assertError(ErrorCode.API_KEY_NOT_FOUND, () -> apiKeyService.revoke(b.id(), created.id()));

        assertThat(apiKeyService.authenticate(created.key()).merchantId()).isEqualTo(merchantIdOf(a));
    }

    @Test
    void aUserWithoutAMerchant_cannotCreateKeys() {
        TestUser user = newUser();

        assertError(ErrorCode.MERCHANT_NOT_FOUND, () -> createApiKey(user));
    }

    @Test
    void parallelAuthentications_allSucceed() {
        TestUser owner = newUser();
        registerMerchant(owner);
        String key = createApiKey(owner).key();

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> apiKeyService.authenticate(key).merchantId().toString());
        }
        var results = Concurrent.runTogether(tasks);

        assertThat(Concurrent.unexpected(results)).isEmpty();
        assertThat(results.stream().filter(o -> o.ok()).count()).isEqualTo(20);
    }
}