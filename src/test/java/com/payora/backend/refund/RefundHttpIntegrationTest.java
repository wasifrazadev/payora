package com.payora.backend.refund;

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

class RefundHttpIntegrationTest extends AbstractIntegrationTest {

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
    void merchantRefundsThroughTheApi_andTheCustomerSeesItInTheirHistory() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String apiKey = "Bearer " + createApiKey(owner).key();
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");

        MvcResult created = mvc.perform(post("/api/v1/merchant-api/payments/" + payment.reference() + "/refunds")
                .header(AUTHORIZATION, apiKey)
                .header("Idempotency-Key", newKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 120.50, \"reason\": \"Damaged item\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.paymentReference").value(payment.reference()))
                .andExpect(jsonPath("$.data.amount").value("120.50"))
                .andExpect(jsonPath("$.data.reason").value("Damaged item"))
                .andReturn();
        String refundReference = JsonPath.read(created.getResponse().getContentAsString(), "$.data.reference");

        mvc.perform(get("/api/v1/merchant-api/refunds/" + refundReference).header(AUTHORIZATION, apiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reference").value(refundReference));

        mvc.perform(get("/api/v1/merchant-api/payments/" + payment.reference()).header(AUTHORIZATION, apiKey))
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_REFUNDED"))
                .andExpect(jsonPath("$.data.refundedAmount").value("120.50"));

        mvc.perform(get("/api/v1/transactions").header(AUTHORIZATION, tokenOf(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].type").value("REFUND"))
                .andExpect(jsonPath("$.data.items[0].direction").value("IN"))
                .andExpect(jsonPath("$.data.items[0].amount").value("120.50"));
    }

    @Test
    void refundRequests_areValidated_andStayWithinTheMerchantsOwnPayments() throws Exception {
        TestUser owner = newUser();
        registerMerchant(owner);
        String apiKey = "Bearer " + createApiKey(owner).key();
        TestUser other = newUser();
        registerMerchant(other);
        String otherKey = "Bearer " + createApiKey(other).key();
        TestUser customer = newUser();
        topUp(customer, "1000");
        PaymentDto payment = paidPayment(owner, customer, "300");
        String url = "/api/v1/merchant-api/payments/" + payment.reference() + "/refunds";

        mvc.perform(post(url).header(AUTHORIZATION, apiKey) // no Idempotency-Key
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("IDEMPOTENCY_KEY_REQUIRED"));

        mvc.perform(post(url).header(AUTHORIZATION, apiKey).header("Idempotency-Key", newKey())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.errors.amount").exists());

        mvc.perform(post(url).header(AUTHORIZATION, apiKey).header("Idempotency-Key", newKey())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 301}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.code").value("REFUND_EXCEEDS_PAYMENT"));

        mvc.perform(post(url).header(AUTHORIZATION, otherKey).header("Idempotency-Key", newKey()) // someone else's
                                                                                                  // payment
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.data.code").value("PAYMENT_NOT_FOUND"));

        mvc.perform(post(url).header(AUTHORIZATION, tokenOf(customer)).header("Idempotency-Key", newKey()) // a user JWT
                                                                                                           // is not an
                                                                                                           // API key
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data.code").value("INVALID_API_KEY"));
    }
}