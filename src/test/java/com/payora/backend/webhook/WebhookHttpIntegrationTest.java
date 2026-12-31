package com.payora.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import com.payora.backend.security.jwt.JwtService;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.user.UserRepository;

class WebhookHttpIntegrationTest extends AbstractIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy securityFilterChain;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
        clearWebhookEvents();
    }

    private String tokenOf(TestUser user) {
        return "Bearer " + jwtService.generateAccessToken(userRepository.findById(user.id()).orElseThrow());
    }

    @Test
    void ownerSetsUpAWebhook_seesTheSecretOnce_sendsATestEvent_andReadsIt() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String token = tokenOf(owner);

        MvcResult created = mvc.perform(put("/api/v1/merchants/me/webhook")
                        .header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://shop.example.com/hooks\", \"pin\": \"" + PIN + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andReturn();
        String secret = JsonPath.read(created.getResponse().getContentAsString(), "$.data.signingSecret");
        assertThat(secret).startsWith("whsec_");

        mvc.perform(get("/api/v1/merchants/me/webhook").header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.signingSecret").doesNotExist())
                .andExpect(jsonPath("$.data.secretHint").value("whsec_..." + WebhookSigner.last4(secret)));

        MvcResult test = mvc.perform(post("/api/v1/merchants/me/webhook/test").header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("webhook.test"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        String eventId = JsonPath.read(test.getResponse().getContentAsString(), "$.data.eventId");

        mvc.perform(get("/api/v1/merchants/me/webhook/events").header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].eventId").value(eventId))
                .andExpect(jsonPath("$.data.items[0].payload").doesNotExist());

        mvc.perform(get("/api/v1/merchants/me/webhook/events/" + eventId).header(AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.payload").exists());
    }

    @Test
    void theWebhookEndpoints_validateInput_needThePin_andStayWithTheOwner() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        TestUser plainUser = newUser();
        String token = tokenOf(owner);

        mvc.perform(put("/api/v1/merchants/me/webhook").header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\": \"https://shop.example.com/h\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors.pin").exists());

        mvc.perform(put("/api/v1/merchants/me/webhook").header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"ftp://shop.example.com/h\", \"pin\": \"" + PIN + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("INVALID_WEBHOOK_URL"));

        mvc.perform(put("/api/v1/merchants/me/webhook").header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"https://shop.example.com/h\", \"pin\": \"111222\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("INVALID_PIN"));

        mvc.perform(get("/api/v1/merchants/me/webhook").header(AUTHORIZATION, token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.data.code").value("WEBHOOK_NOT_CONFIGURED"));

        mvc.perform(get("/api/v1/merchants/me/webhook").header(AUTHORIZATION, tokenOf(plainUser)))   // not a merchant
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.data.code").value("MERCHANT_NOT_FOUND"));

        String apiKey = "Bearer " + createApiKey(owner).key();                                         // an API key is not a user JWT
        mvc.perform(get("/api/v1/merchants/me/webhook").header(AUTHORIZATION, apiKey))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_TOKEN"));
    }
}