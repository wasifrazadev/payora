package com.payora.backend.paymentrequest;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.security.jwt.JwtService;
import com.payora.backend.support.AbstractIntegrationTest;
import com.payora.backend.user.UserRepository;

class PaymentHttpIntegrationTest extends AbstractIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy securityFilterChain;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    private String tokenOf(TestUser user) {
        return "Bearer " + jwtService.generateAccessToken(userRepository.findById(user.id()).orElseThrow());
    }

    @Test
    void merchantCreatesAPayment_customerPaysIt_merchantSeesItPaid() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String apiKey = "Bearer " + createApiKey(owner).key();
        TestUser customer = newUser();
        topUp(customer, "1000");

        MvcResult created = mvc.perform(post("/api/v1/merchant-api/payments")
                        .header(AUTHORIZATION, apiKey)
                        .header("Idempotency-Key", newKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 250.50, \"orderId\": \"ORDER-1\", \"description\": \"Book\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andExpect(jsonPath("$.data.amount").value("250.50"))
                .andExpect(jsonPath("$.data.checkoutUrl").exists())
                .andReturn();
        String reference = JsonPath.read(created.getResponse().getContentAsString(), "$.data.reference");

        mvc.perform(get("/api/v1/checkout/" + reference).header(AUTHORIZATION, tokenOf(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andExpect(jsonPath("$.data.merchantName").exists())
                .andExpect(jsonPath("$.data.fee").doesNotExist());               // customers never see fees

        mvc.perform(post("/api/v1/checkout/" + reference + "/pay")
                        .header(AUTHORIZATION, tokenOf(customer))
                        .header("Idempotency-Key", newKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\": \"" + PIN + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        mvc.perform(get("/api/v1/merchant-api/payments/" + reference).header(AUTHORIZATION, apiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.checkoutUrl").doesNotExist());
        assertThat(merchantBalanceOf(owner)).isEqualByComparingTo("250.50");
    }

    @Test
    void createPayment_validatesTheBody_andNeedsAnIdempotencyKey() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String apiKey = "Bearer " + createApiKey(owner).key();

        mvc.perform(post("/api/v1/merchant-api/payments")
                        .header(AUTHORIZATION, apiKey)
                        .header("Idempotency-Key", newKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 0, \"description\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.errors.amount").exists());

        mvc.perform(post("/api/v1/merchant-api/payments")
                        .header(AUTHORIZATION, apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 100, \"description\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("IDEMPOTENCY_KEY_REQUIRED"));
    }

    @Test
    void theTwoSecurityChainsStayApart_forPayments() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String apiKey = "Bearer " + createApiKey(owner).key();
        PaymentDto payment = createPayment(owner, "100");

        // a user JWT does not work on the merchant API
        mvc.perform(get("/api/v1/merchant-api/payments/" + payment.reference()).header(AUTHORIZATION, tokenOf(owner)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_API_KEY"));

        // an API key does not work on the checkout endpoints that need a user
        mvc.perform(post("/api/v1/checkout/" + payment.reference() + "/pay")
                .header(AUTHORIZATION, apiKey).header("Idempotency-Key", newKey())
                .contentType(MediaType.APPLICATION_JSON).content("{\"pin\": \"" + PIN + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_TOKEN"));
    }
}