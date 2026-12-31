package com.payora.backend.payment;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.payora.backend.apikey.dto.ApiKeyCreatedDto;
import com.payora.backend.security.jwt.JwtService;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.user.UserRepository;

class ApiKeyHttpIntegrationTest extends AbstractIntegrationTest {

    private static final String ACCOUNT = "/api/v1/merchant-api/account";

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy securityFilterChain;   // contains both security chains
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String jwtOf(TestUser user) {
        return jwtService.generateAccessToken(userRepository.findById(user.id()).orElseThrow());
    }

    @Test
    void merchantApi_acceptsAValidKey() throws Exception {
        TestUser owner = newUser();
        topUp(owner, "1000");
        registerMerchant(owner);
        depositToMerchant(owner, "250");
        String key = createApiKey(owner).key();

        mvc.perform(get(ACCOUNT).header(AUTHORIZATION, bearer(key)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.balance").value("250.00"))
                .andExpect(jsonPath("$.data.currency").value("PKR"));
    }

    @Test
    void merchantApi_withoutAKey_isUnauthorized() throws Exception {
        mvc.perform(get(ACCOUNT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.code").value("UNAUTHORIZED"));
    }

    @Test
    void merchantApi_rejectsMalformedKeys_andKeysSentInTheQueryString() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String key = createApiKey(owner).key();

        mvc.perform(get(ACCOUNT).header(AUTHORIZATION, bearer("not-a-real-key")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_API_KEY"));

        mvc.perform(get(ACCOUNT).param("api_key", key))          // URLs end up in logs, so keys are never read from them
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("UNAUTHORIZED"));
    }

    @Test
    void aUserJwtIsNotAnApiKey_andAnApiKeyIsNotAUserJwt() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String key = createApiKey(owner).key();

        mvc.perform(get(ACCOUNT).header(AUTHORIZATION, bearer(jwtOf(owner))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_API_KEY"));

        mvc.perform(get("/api/v1/users/me").header(AUTHORIZATION, bearer(key)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_TOKEN"));

        // sanity check: the same JWT works on a normal endpoint
        mvc.perform(get("/api/v1/users/me").header(AUTHORIZATION, bearer(jwtOf(owner))))
                .andExpect(status().isOk());
    }

    @Test
    void merchantApi_reportsSuspendedMerchantsAndRevokedKeys() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        ApiKeyCreatedDto created = createApiKey(owner);
        Long merchantId = merchantIdOf(owner);

        merchantService.suspend(merchantId, "Under review");
        mvc.perform(get(ACCOUNT).header(AUTHORIZATION, bearer(created.key())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.data.code").value("MERCHANT_NOT_ACTIVE"));

        merchantService.reactivate(merchantId);
        apiKeyService.revoke(owner.id(), created.id());
        mvc.perform(get(ACCOUNT).header(AUTHORIZATION, bearer(created.key())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("API_KEY_REVOKED"));
    }
}