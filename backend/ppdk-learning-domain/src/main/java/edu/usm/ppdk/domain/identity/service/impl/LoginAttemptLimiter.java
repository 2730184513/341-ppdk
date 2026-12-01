package edu.usm.ppdk.domain.identity.service.impl;

import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Single-process demo rate limiter. Serial verification prevents concurrent sessions from bypassing the ten-failure limit. */
public final class LoginAttemptLimiter {
    private record Window(Instant until, int failures) { }
    private final Map<String, Window> windows = new HashMap<>();
    private final int maxKeys;

    public LoginAttemptLimiter() { this(10_000); }
    public LoginAttemptLimiter(int maxKeys) {
        if (maxKeys < 1) throw new IllegalArgumentException("Positive limiter capacity is required");
        this.maxKeys = maxKeys;
    }

    public synchronized <T> T authenticate(String key, Instant now, Supplier<T> operation) {
        windows.entrySet().removeIf(e -> !e.getValue().until().isAfter(now));
        Window window = windows.get(key);
        if ((window != null && window.failures() >= 10) || (window == null && windows.size() >= maxKeys)) {
            long seconds = window == null ? 300 : Math.max(1, (Duration.between(now, window.until()).toMillis() + 999) / 1000);
            throw new BusinessException("RATE_LIMITED", "Too many login attempts", Duration.ofSeconds(seconds));
        }
        try {
            T result = operation.get();
            windows.remove(key);
            return result;
        } catch (BusinessException failure) {
            if (failure.code().equals("INVALID_CREDENTIALS")) {
                windows.put(key, new Window(window == null ? now.plusSeconds(300) : window.until(),
                        window == null ? 1 : window.failures() + 1));
            }
            throw failure;
        }
    }
}
