package com.payora.backend.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // 400
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request"),
    TOO_MANY_FILES(HttpStatus.BAD_REQUEST, "Too many files"),
    INVALID_PIN(HttpStatus.BAD_REQUEST, "Incorrect PIN"),
    PIN_NOT_SET(HttpStatus.BAD_REQUEST, "Please set your transaction PIN first"),
    WEAK_PIN(HttpStatus.BAD_REQUEST, "PIN is too easy to guess. Avoid repeated or sequential digits"),
    PIN_SAME_AS_OLD(HttpStatus.BAD_REQUEST, "New PIN must be different from the current PIN"),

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
    WALLET_NOT_FOUND(HttpStatus.NOT_FOUND, "Wallet not found"),

    // 405 / 415
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not supported"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type not supported"),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "File is too large"),

    // 409
    EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "Email already registered"),
    USERNAME_TAKEN(HttpStatus.CONFLICT, "Username already exists"),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Resource already exists"),
    PIN_ALREADY_SET(HttpStatus.CONFLICT, "PIN is already set. Use change PIN instead"),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "Your request conflicted with another update. Please try again"),

    // 429
    PIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect attempts. Please try again later"),

    // card
    INVALID_CARD(HttpStatus.BAD_REQUEST, "Invalid card details"),
    CARD_EXPIRED(HttpStatus.BAD_REQUEST, "This card has expired"),
    CARD_NOT_FOUND(HttpStatus.NOT_FOUND, "Card not found"),
    CARD_ALREADY_LINKED(HttpStatus.CONFLICT, "This card is already linked to your account"),
    CARD_LIMIT_REACHED(HttpStatus.BAD_REQUEST, "Card limit reached. Remove a card to add a new one"),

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
