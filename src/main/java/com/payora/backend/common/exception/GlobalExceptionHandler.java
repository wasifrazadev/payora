package com.payora.backend.common.exception;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.ErrorData;
import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.TraceIdFilter;

import jakarta.validation.ConstraintViolationException;

@RestControllerAdvice
public class GlobalExceptionHandler {

        private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

        @Value("${app.error.include-stacktrace:false}")
        private boolean includeStackTrace;

        // Core Builder
        private ResponseEntity<JsonResponse<ErrorData>> build(
                HttpStatusCode status, String code, String message, Map<String, String> errors, Throwable ex
        ) {

                if (status.is5xxServerError()) {
                        log.error("{} - {}", code, message, ex); // poora stack trace sirf server log mein
                } else {
                        log.warn("{} - {}", code, message);
                }

                List<String> stack = (includeStackTrace && ex != null)
                                ? Arrays.stream(ex.getStackTrace()).limit(10).map(StackTraceElement::toString).toList()
                                : null;

                ErrorData data = new ErrorData(code, errors, currentTraceId(), stack);
                return ResponseEntity.status(status).body(JsonResponse.error(message, data));
        }

        private ResponseEntity<JsonResponse<ErrorData>> build(
                        ErrorCode ec, String message, Map<String, String> errors, Throwable ex) {
                return build(ec.getStatus(), ec.name(), message, errors, ex);
        }

        private String currentTraceId() {
                String id = MDC.get(TraceIdFilter.TRACE_ID);
                return id != null ? id : UUID.randomUUID().toString().substring(0, 8);
        }

        private static final Map<String, ErrorCode> CONSTRAINT_ERRORS = Map.of(
                "uq_users_username", ErrorCode.USERNAME_TAKEN,
                "uq_users_email", ErrorCode.EMAIL_ALREADY_EXISTS,
                "pk_user_pins", ErrorCode.PIN_ALREADY_SET,
                "uq_cards_active_card", ErrorCode.CARD_ALREADY_LINKED,
                "uq_transactions_idempotency", ErrorCode.REQUEST_IN_PROGRESS,
                "uq_merchants_owner", ErrorCode.MERCHANT_ALREADY_EXISTS,
                "uq_merchants_business_name", ErrorCode.BUSINESS_NAME_TAKEN,
                "uq_webhook_endpoints_merchant", ErrorCode.CONCURRENT_UPDATE
        );

        // Custom Exception
        @ExceptionHandler(AppException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleApp(AppException ex) {
                return build(ex.getErrorCode(), ex.getMessage(), null, ex);
        }

        // Validation Exception
        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleValidation(MethodArgumentNotValidException ex) {
                Map<String, String> errors = new TreeMap<>();
                ex.getBindingResult().getFieldErrors()
                                .forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
                return build(ErrorCode.VALIDATION_FAILED, firstOrDefault(errors), errors, ex);
        }

        // @RequestParam / @PathVariable Validation Exception
        @ExceptionHandler(ConstraintViolationException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleConstraint(ConstraintViolationException ex) {
                Map<String, String> errors = new TreeMap<>();
                ex.getConstraintViolations().forEach(v -> {
                        String path = v.getPropertyPath().toString();
                        errors.putIfAbsent(path.substring(path.lastIndexOf('.') + 1), v.getMessage());
                });
                return build(ErrorCode.VALIDATION_FAILED, firstOrDefault(errors), errors, ex);
        }

        // TO FETCH FIRST ERROR
        private String firstOrDefault(Map<String, String> errors) {
                return errors.values().stream().findFirst().orElse(ErrorCode.VALIDATION_FAILED.getDefaultMessage());
        }

        // Bad Request Exceptions
        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleUnreadable(HttpMessageNotReadableException ex) {
                return build(ErrorCode.INVALID_REQUEST, "Invalid or missing request body", null, ex);
        }

        @ExceptionHandler(MissingServletRequestParameterException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleMissingParam(MissingServletRequestParameterException ex) {
                return build(ErrorCode.INVALID_REQUEST, "Missing parameter: " + ex.getParameterName(), null, ex);
        }

        @ExceptionHandler(MethodArgumentTypeMismatchException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
                return build(ErrorCode.INVALID_REQUEST, "Invalid value for parameter: " + ex.getName(), null, ex);
        }

        @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
                return build(ErrorCode.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED.getDefaultMessage(), null, ex);
        }

        @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleMediaType(HttpMediaTypeNotSupportedException ex) {
                return build(ErrorCode.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE.getDefaultMessage(),
                                null, ex);
        }

        @ExceptionHandler(NoResourceFoundException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleNoResource(NoResourceFoundException ex) {
                return build(ErrorCode.RESOURCE_NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND.getDefaultMessage(), null, ex);
        }

        // Unauthorize Error
        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleAccessDenied(AccessDeniedException ex) {
                return build(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.getDefaultMessage(), null, ex);
        }

        @ExceptionHandler(AuthenticationException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleAuthentication(AuthenticationException ex) {
                return build(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getDefaultMessage(), null, ex);
        }

        // For Database Error
        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleDataIntegrity(DataIntegrityViolationException ex) {
                Throwable root = ex.getMostSpecificCause();
                String sqlState = (root instanceof SQLException sql) ? sql.getSQLState() : null;

                // for unique constraint
                if ("23505".equals(sqlState)) { 
                        String detail = String.valueOf(root.getMessage());
                        for (Map.Entry<String, ErrorCode> entry : CONSTRAINT_ERRORS.entrySet()) {
                                if (detail.contains(entry.getKey())) {
                                        ErrorCode code = entry.getValue();
                                        return build(code, code.getDefaultMessage(), null, ex);
                                }
                        }
                        return build(ErrorCode.DUPLICATE_RESOURCE, ErrorCode.DUPLICATE_RESOURCE.getDefaultMessage(), null, ex);
                }

                return build(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getDefaultMessage(), null, ex);
        }

        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleResponseStatus(ResponseStatusException ex) {
                HttpStatusCode status = ex.getStatusCode();
                String message = ex.getReason() != null ? ex.getReason() : "Request failed";
                return build(status, "HTTP_" + status.value(), message, null, ex);
        }

        @ExceptionHandler(MaxUploadSizeExceededException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleMaxUpload(MaxUploadSizeExceededException ex) {
                return build(ErrorCode.FILE_TOO_LARGE, ErrorCode.FILE_TOO_LARGE.getDefaultMessage(), null, ex);
        }

        @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
                return build(ErrorCode.CONCURRENT_UPDATE, ErrorCode.CONCURRENT_UPDATE.getDefaultMessage(), null, ex);
        }

        // General Error Handling
        @ExceptionHandler(Exception.class)
        public ResponseEntity<JsonResponse<ErrorData>> handleGeneral(Exception ex) {
                return build(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getDefaultMessage(), null, ex);
        }
}
