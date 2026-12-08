package edu.usm.ppdk.types.exception;

import java.util.Map;
import java.util.Objects;
import java.time.Duration;

/** Carries safe business codes and field errors. The boundary adapter maps HTTP status codes. */
public final class BusinessException extends RuntimeException {
    private final String code;
    private final Map<String, String> fieldErrors;
    private final Duration retryDelay;
    private final boolean accessDenied;

    public BusinessException(String code, String message) {
        this(code, message, Map.of());
    }

    public BusinessException(String code, String message, Map<String, String> fieldErrors) {
        this(code, message, fieldErrors, null);
    }

    public BusinessException(String code, String message, Duration retryDelay) {
        this(code, message, Map.of(), retryDelay);
    }

    private BusinessException(String code, String message, Map<String, String> fieldErrors, Duration retryDelay) {
        this(code, message, fieldErrors, retryDelay, false);
    }

    private BusinessException(String code, String message, Map<String, String> fieldErrors, Duration retryDelay, boolean accessDenied) {
        super(Objects.requireNonNull(message, "Message is required"));
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Business error code is required");
        }
        this.code = code;
        this.fieldErrors = Map.copyOf(fieldErrors);
        this.retryDelay = retryDelay;
        this.accessDenied = accessDenied;
    }

    public String code() {
        return code;
    }

    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }

    public Duration retryDelay() { return retryDelay; }
    public boolean accessDenied() { return accessDenied; }

    public static BusinessException accessDenied(String code, String message) {
        return new BusinessException(code, message, Map.of(), null, true);
    }

    public static BusinessException invalid(String path, String message) {
        return new BusinessException("VALIDATION_FAILED", message, Map.of(path, message));
    }
}
