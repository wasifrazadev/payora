package com.payora.backend.support;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payora.backend.apikey.ApiKeyService;
import com.payora.backend.apikey.dto.ApiKeyCreatedDto;
import com.payora.backend.apikey.dto.CreateApiKeyRequest;
import com.payora.backend.auth.AuthService;
import com.payora.backend.auth.dto.SignupRequest;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.linkedcard.CardService;
import com.payora.backend.linkedcard.dto.AddCardRequest;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.merchant.dto.MerchantTransferRequest;
import com.payora.backend.merchant.dto.RegisterMerchantRequest;
import com.payora.backend.payment.LedgerService;
import com.payora.backend.payment.MoneyService;
import com.payora.backend.payment.dto.TransferRequest;
import com.payora.backend.payment.dto.WithdrawRequest;
import com.payora.backend.paymentrequest.CheckoutService;
import com.payora.backend.paymentrequest.PaymentRequestService;
import com.payora.backend.paymentrequest.dto.CreatePaymentRequest;
import com.payora.backend.paymentrequest.dto.PaymentDto;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.pin.PinService;
import com.payora.backend.pin.dto.SetPinRequest;
import com.payora.backend.refund.RefundService;
import com.payora.backend.refund.dto.CreateRefundRequest;
import com.payora.backend.refund.dto.RefundDto;
import com.payora.backend.transaction.TransactionFilter;
import com.payora.backend.transaction.TransactionQueryService;
import com.payora.backend.transaction.TransactionType;
import com.payora.backend.transaction.dto.TransactionItemDto;
import com.payora.backend.transaction.dto.TransactionResponseDto;
import com.payora.backend.user.dto.UserResponseDto;
import com.payora.backend.wallet.WalletService;
import com.payora.backend.webhook.WebhookDeliveryService;
import com.payora.backend.webhook.WebhookEndpointService;
import com.payora.backend.webhook.WebhookEventService;
import com.payora.backend.webhook.dto.ConfigureWebhookRequest;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestPasswordEncoderConfig.class)
public abstract class AbstractIntegrationTest {

    protected static final String PIN = "482916";
    protected static final String PASSWORD = "Password123";
    protected static final String GOOD_CARD = "4242424242424242";
    protected static final String DECLINED_CARD = "4000000000000002";

    private static final String EXTERNAL_DB_URL = System.getenv("PAYORA_TEST_DB_URL");
    private static final PostgreSQLContainer POSTGRES;

    static {
        if (EXTERNAL_DB_URL == null) {
            POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:19"));
            POSTGRES.start();
        } else {
            POSTGRES = null;
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        } else {
            registry.add("spring.datasource.url", () -> EXTERNAL_DB_URL);
            registry.add("spring.datasource.username", () -> envOr("PAYORA_TEST_DB_USER", "postgres"));
            registry.add("spring.datasource.password", () -> envOr("PAYORA_TEST_DB_PASSWORD", ""));
        }
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return value != null ? value : fallback;
    }

    @Autowired protected AuthService authService;
    @Autowired protected PinService pinService;
    @Autowired protected CardService cardService;
    @Autowired protected MoneyService moneyService;
    @Autowired protected LedgerService ledgerService;
    @Autowired protected WalletService walletService;
    @Autowired protected TransactionQueryService queryService;
    @Autowired protected MerchantService merchantService;
    @Autowired protected ApiKeyService apiKeyService;
    @Autowired protected PaymentRequestService paymentRequestService;
    @Autowired protected CheckoutService checkoutService;
    @Autowired protected RefundService refundService;
    @Autowired protected WebhookEndpointService webhookEndpointService;
    @Autowired protected WebhookEventService webhookEventService;
    @Autowired protected WebhookDeliveryService webhookDeliveryService;
    @Autowired protected JdbcTemplate jdbc;

    // ------------------------------------------------------------------ helpers

    public record TestUser(Integer id, String username, Long cardId) {}

    protected TestUser newUser() {
        String username = "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        UserResponseDto auth = authService.createUser(
                new SignupRequest("Test User", username, username + "@test.com", PASSWORD));
        Integer id = auth.id();
        pinService.setPin(id, new SetPinRequest(PASSWORD, PIN));
        return new TestUser(id, username, linkCard(id, GOOD_CARD));
    }

    protected Long linkCard(Integer userId, String cardNumber) {
        int year = YearMonth.now().plusYears(3).getYear();
        return cardService.addCard(userId, new AddCardRequest(cardNumber, 12, year, "123", "Test User")).id();
    }

    protected BigDecimal money(String amount) { return new BigDecimal(amount); }

    protected String newKey() { return "it-" + UUID.randomUUID(); }

    protected BigDecimal balanceOf(Integer userId) { return walletService.getMyWallet(userId).balance(); }

    protected TransactionResponseDto topUp(TestUser user, String amount) {
        return moneyService.topUp(user.id(), user.cardId(), money(amount), newKey());
    }

    protected TransactionResponseDto transfer(TestUser from, TestUser to, String amount) {
        return moneyService.transfer(from.id(), new TransferRequest(to.username(), money(amount), null, PIN), newKey());
    }

    protected TransactionResponseDto withdraw(TestUser user, Long cardId, String amount) {
        return moneyService.withdraw(user.id(), new WithdrawRequest(cardId, money(amount), PIN), newKey());
    }

    protected String rawTransfer(TestUser from, TestUser to, String amount) {
        ledgerService.transfer(from.id(), to.id(), money(amount), "PKR", null, newKey(), "fp");
        return "ok";
    }

    protected List<TransactionItemDto> history(TestUser user) {
        return queryService.history(user.id(), new TransactionFilter(null, null, null, null, null), 0, 50).items();
    }

    protected long scalar(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    protected static void assertError(ErrorCode expected, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    protected void assertLedgerIsSound() {
        BigDecimal total = jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM wallets", BigDecimal.class);
        assertThat(total).as("saare wallets ka jod").isEqualByComparingTo("0");

        List<Long> unbalanced = jdbc.queryForList("""
                SELECT transaction_id FROM ledger_entries GROUP BY transaction_id
                HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0
                """, Long.class);
        assertThat(unbalanced).as("jin transactions mein debit != credit").isEmpty();

        List<Long> drifted = jdbc.queryForList("""
                SELECT w.id FROM wallets w
                LEFT JOIN (SELECT wallet_id, SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE -amount END) s
                           FROM ledger_entries GROUP BY wallet_id) l ON l.wallet_id = w.id
                WHERE w.balance <> COALESCE(l.s, 0)
                """, Long.class);
        assertThat(drifted).as("jin wallets ka balance unke ledger se alag hai").isEmpty();

        List<Long> refundDrift = jdbc.queryForList("""
                SELECT p.id FROM payment_requests p
                LEFT JOIN (SELECT payment_id, SUM(amount) s FROM refunds GROUP BY payment_id) r ON r.payment_id = p.id
                WHERE p.refunded_amount <> COALESCE(r.s, 0)
                """, Long.class);
        assertThat(refundDrift).as("payments whose refunded amount differs from the sum of their refunds").isEmpty();
    }

    protected void registerMerchant(TestUser owner) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        merchantService.register(owner.id(),
                new RegisterMerchantRequest("Shop " + suffix, "support@" + suffix + ".test", null, null));
    }

    protected Long merchantIdOf(TestUser owner) {
        return scalar("SELECT id FROM merchants WHERE owner_id = ?", owner.id());
    }

    protected BigDecimal merchantBalanceOf(TestUser owner) {
        return merchantService.getMine(owner.id()).wallet().balance();
    }

    protected TransactionResponseDto depositToMerchant(TestUser owner, String amount) {
        return moneyService.depositToMerchant(owner.id(), new MerchantTransferRequest(money(amount), PIN), newKey());
    }

    protected TransactionResponseDto withdrawFromMerchant(TestUser owner, String amount) {
        return moneyService.withdrawFromMerchant(owner.id(), new MerchantTransferRequest(money(amount), PIN), newKey());
    }

    protected String rawMerchantMove(TransactionType type, TestUser owner, String amount) {
        ledgerService.merchantMovement(type, owner.id(), merchantIdOf(owner), money(amount), newKey(), "fp");
        return "ok";
    }

    protected ApiKeyCreatedDto createApiKey(TestUser owner) {
        return apiKeyService.create(owner.id(), new CreateApiKeyRequest("Test key", PIN));
    }

    protected PaymentDto createPayment(TestUser merchantOwner, String amount) {
        return paymentRequestService.create(merchantIdOf(merchantOwner),
                new CreatePaymentRequest(money(amount), null, "Test order", null), newKey());
    }

    protected PaymentReceiptDto pay(TestUser customer, String paymentReference) {
        return checkoutService.pay(customer.id(), paymentReference, PIN, newKey());
    }

    protected BigDecimal feeWalletBalance() {
        return jdbc.queryForObject("SELECT balance FROM wallets WHERE system_code = 'FEE_REVENUE'", BigDecimal.class);
    }

    protected void setPaymentFee(String percent, String fixed) {
        jdbc.update("UPDATE platform_settings SET payment_fee_percent = ?, payment_fee_fixed = ? WHERE id = 1",
                new BigDecimal(percent), new BigDecimal(fixed));
    }

    protected RefundDto refund(TestUser merchantOwner, String paymentReference, String amount) {
        return refundService.create(merchantIdOf(merchantOwner), paymentReference,
                new CreateRefundRequest(money(amount), "Test refund"), newKey());
    }

    /** Creates a payment for the merchant and lets the customer pay it. */
    protected PaymentDto paidPayment(TestUser merchantOwner, TestUser customer, String amount) {
        PaymentDto payment = createPayment(merchantOwner, amount);
        pay(customer, payment.reference());
        return payment;
    }

    /** Returns the signing secret. */
    protected String configureWebhook(TestUser owner, String url) {
        return webhookEndpointService.configure(owner.id(), new ConfigureWebhookRequest(url, true, PIN)).signingSecret();
    }

    protected long eventCount(TestUser owner, String type) {
        return scalar("SELECT count(*) FROM webhook_events WHERE merchant_id = ? AND type = ?", merchantIdOf(owner), type);
    }

    protected String latestEventId(TestUser owner) {
        return jdbc.queryForObject("SELECT event_id FROM webhook_events WHERE merchant_id = ? ORDER BY id DESC LIMIT 1",
                String.class, merchantIdOf(owner));
    }

    /** The delivery worker takes every due event in the database, so webhook tests start from an empty outbox. */
    protected void clearWebhookEvents() {
        jdbc.update("DELETE FROM webhook_events");
    }
}