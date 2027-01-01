package com.payora.backend.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // 400
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request"),
    TOO_MANY_FILES(HttpStatus.BAD_REQUEST, "Too many files"),

    // 401
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "Invalid or malformed token"),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Token has expired"),

    // 403
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to do this"),

    // 404
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "User not found"),
    TRANSACTION_NOT_FOUND(HttpStatus.NOT_FOUND, "Transaction not found"),

    // 405 / 415
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not supported"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type not supported"),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "File is too large"),

    // 409
    EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "Email already registered"),
    USERNAME_TAKEN(HttpStatus.CONFLICT, "Username already exists"),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Resource already exists"),

    // pin
    PIN_NOT_SET(HttpStatus.BAD_REQUEST, "Please set your transaction PIN first"),
    PIN_ALREADY_SET(HttpStatus.CONFLICT, "PIN is already set. Use change PIN instead"),
    INVALID_PIN(HttpStatus.BAD_REQUEST, "Incorrect PIN"),
    PIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect attempts. Please try again later"),
    WEAK_PIN(HttpStatus.BAD_REQUEST, "PIN is too easy to guess. Avoid repeated or sequential digits"),
    PIN_SAME_AS_OLD(HttpStatus.BAD_REQUEST, "New PIN must be different from the current PIN"),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "Your request conflicted with another update. Please try again"),

    // card
    INVALID_CARD(HttpStatus.BAD_REQUEST, "Invalid card details"),
    CARD_EXPIRED(HttpStatus.BAD_REQUEST, "This card has expired"),
    CARD_NOT_FOUND(HttpStatus.NOT_FOUND, "Card not found"),
    CARD_ALREADY_LINKED(HttpStatus.CONFLICT, "This card is already linked to your account"),
    CARD_LIMIT_REACHED(HttpStatus.BAD_REQUEST, "Card limit reached. Remove a card to add a new one"),

    // wallet
    WALLET_NOT_FOUND(HttpStatus.NOT_FOUND, "Wallet not found"),
    INSUFFICIENT_BALANCE(HttpStatus.BAD_REQUEST, "Your balance is too low for this payment"),
    WALLET_NOT_ACTIVE(HttpStatus.FORBIDDEN, "This wallet is not active"),
    INVALID_AMOUNT(HttpStatus.BAD_REQUEST, "Invalid amount"),

    // idempotency
    IDEMPOTENCY_KEY_REQUIRED(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required"),
    IDEMPOTENCY_KEY_INVALID(HttpStatus.BAD_REQUEST, "Idempotency-Key must be 8-64 characters: letters, numbers, hyphen or underscore"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "This Idempotency-Key was already used with a different request"),
    REQUEST_IN_PROGRESS(HttpStatus.CONFLICT, "This request is still being processed. Please check your transactions"),

    // card payments
    CARD_DECLINED(HttpStatus.PAYMENT_REQUIRED, "Your card was declined"),
    CARD_INSUFFICIENT_FUNDS(HttpStatus.PAYMENT_REQUIRED, "Your card has insufficient funds"),
    GATEWAY_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "We could not confirm the payment. Please check your transactions before trying again"),

    // reciever
    RECEIVER_NOT_FOUND(HttpStatus.NOT_FOUND, "Receiver not found. Please check the username"),
    RECEIVER_UNAVAILABLE(HttpStatus.UNPROCESSABLE_ENTITY, "This user cannot receive payments right now"),
    SELF_TRANSFER_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "You cannot send money to yourself"),

    DAILY_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Daily limit exceeded"),
    CARD_COOLING_OFF(HttpStatus.UNPROCESSABLE_ENTITY, "This card was added recently. Please try again later"),
    PAYOUT_FAILED(HttpStatus.UNPROCESSABLE_ENTITY, "We could not send money to this card. Your balance has not changed"),
    
    // merchant
    MERCHANT_NOT_FOUND(HttpStatus.NOT_FOUND, "You do not have a merchant account yet"),
    MERCHANT_ALREADY_EXISTS(HttpStatus.CONFLICT, "You already have a merchant account"),
    BUSINESS_NAME_TAKEN(HttpStatus.CONFLICT, "This business name is not available"),
    MERCHANT_NOT_ACTIVE(HttpStatus.FORBIDDEN, "Your merchant account is not active"),
    INVALID_MERCHANT_STATE(HttpStatus.CONFLICT, "This action is not allowed in the merchant's current state"),
    
    // api keys
    INVALID_API_KEY(HttpStatus.UNAUTHORIZED, "Invalid API key"),
    API_KEY_REVOKED(HttpStatus.UNAUTHORIZED, "This API key has been revoked"),
    API_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, "API key not found"),
    API_KEY_LIMIT_REACHED(HttpStatus.BAD_REQUEST, "API key limit reached. Revoke an unused key to create a new one"),

    // payments
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Payment not found"),
    PAYMENT_ALREADY_PAID(HttpStatus.CONFLICT, "This payment has already been paid"),
    PAYMENT_CANCELLED(HttpStatus.CONFLICT, "This payment was cancelled"),
    PAYMENT_EXPIRED(HttpStatus.GONE, "This payment has expired"),
    PAYMENT_NOT_CANCELLABLE(HttpStatus.CONFLICT, "A paid payment cannot be cancelled. Refund it instead"),
    PAYMENT_ORDER_EXISTS(HttpStatus.CONFLICT, "A payment for this order already exists"),
    OWN_MERCHANT_PAYMENT(HttpStatus.BAD_REQUEST, "You cannot pay your own merchant account"),
    INVALID_RETURN_URL(HttpStatus.BAD_REQUEST, "Return URL must be a valid https URL"),

    // refunds
    REFUND_NOT_FOUND(HttpStatus.NOT_FOUND, "Refund not found"),
    PAYMENT_NOT_REFUNDABLE(HttpStatus.CONFLICT, "Only a paid payment can be refunded"),
    REFUND_EXCEEDS_PAYMENT(HttpStatus.UNPROCESSABLE_ENTITY, "The refund is more than what is left to refund on this payment"),
    INSUFFICIENT_MERCHANT_BALANCE(HttpStatus.UNPROCESSABLE_ENTITY, "Your merchant wallet balance is too low for this refund. Deposit funds and try again"),

    // webhooks
    WEBHOOK_NOT_CONFIGURED(HttpStatus.NOT_FOUND, "Webhook is not set up yet"),
    INVALID_WEBHOOK_URL(HttpStatus.BAD_REQUEST, "Invalid webhook URL"),
    WEBHOOK_EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Webhook event not found"),
    INVALID_WEBHOOK_STATE(HttpStatus.CONFLICT, "This event cannot be resent right now"),

    // virtual cards
    VIRTUAL_CARD_NOT_FOUND(HttpStatus.NOT_FOUND, "Card not found"),
    VIRTUAL_CARD_LIMIT_REACHED(HttpStatus.BAD_REQUEST, "You have reached the maximum number of Payora cards. Cancel one to create another"),
    VIRTUAL_CARD_FROZEN(HttpStatus.FORBIDDEN, "This card is frozen"),
    INVALID_VIRTUAL_CARD_STATE(HttpStatus.CONFLICT, "This action is not allowed in the card's current state"),
    CARD_DETAILS_INVALID(HttpStatus.PAYMENT_REQUIRED, "The card details are incorrect"),
    CARD_TEMPORARILY_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "This card is temporarily locked after too many incorrect attempts"),
    TOO_MANY_CARD_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS,
            "Too many incorrect card attempts for this payment. Pay from your wallet or ask the merchant for a new payment"),
    CARD_PER_TRANSACTION_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "This amount is above the card's per-payment limit"),
    CARD_DAILY_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "This payment is above the card's daily limit"),

    // 500
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong. Please try again later");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
