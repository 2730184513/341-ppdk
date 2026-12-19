package edu.usm.ppdk.domain.identity;

import edu.usm.ppdk.domain.identity.service.impl.LoginAttemptLimiter;
import edu.usm.ppdk.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptLimiterTest {
    private final Instant now = Instant.parse("2026-10-15T00:00:00Z");
    private String fail() { throw new BusinessException("INVALID_CREDENTIALS", "Invalid credentials"); }

    @Test void tenFailuresThenBlockedUntilWindowExpiry() {
        var limiter = new LoginAttemptLimiter();
        for (int i = 0; i < 10; i++) assertEquals("INVALID_CREDENTIALS", assertThrows(BusinessException.class,
                () -> limiter.authenticate("a", now, this::fail)).code());
        var blocked = assertThrows(BusinessException.class, () -> limiter.authenticate("a", now.plusSeconds(299), () -> "success"));
        assertEquals("RATE_LIMITED", blocked.code()); assertEquals(1, blocked.retryDelay().toSeconds());
        assertEquals("success", limiter.authenticate("a", now.plusSeconds(300), () -> "success"));
    }
    @Test void boundedMapDoesNotEvictActiveLimitsAndExpiredKeysAreReclaimed() {
        var limiter = new LoginAttemptLimiter(1);
        assertThrows(BusinessException.class, () -> limiter.authenticate("a", now, this::fail));
        assertEquals("RATE_LIMITED", assertThrows(BusinessException.class,
                () -> limiter.authenticate("b", now, this::fail)).code());
        assertEquals("ok", limiter.authenticate("b", now.plusSeconds(300), () -> "ok"));
    }
    @Test void concurrentAttemptsCannotRacePastTenFailures() throws Exception {
        var limiter = new LoginAttemptLimiter();
        try (var pool = Executors.newFixedThreadPool(5)) {
            var jobs = IntStream.range(0, 20).mapToObj(i -> (Callable<String>) () -> {
                try { return limiter.authenticate("same-key", now, this::fail); }
                catch (BusinessException e) { return e.code(); }
            }).toList();
            var results = pool.invokeAll(jobs);
            int invalid = 0, limited = 0;
            for (var result : results) { if (result.get().equals("INVALID_CREDENTIALS")) invalid++; else if (result.get().equals("RATE_LIMITED")) limited++; }
            assertEquals(10, invalid); assertEquals(10, limited);
        }
    }
    @Test void distinctKeysExecuteConcurrentlyWithoutGlobalLock() throws Exception {
        var limiter = new LoginAttemptLimiter();
        var barrier = new CyclicBarrier(4);
        try (var pool = Executors.newFixedThreadPool(4)) {
            var jobs = IntStream.range(0, 4).mapToObj(i -> (Callable<String>) () ->
                    limiter.authenticate("user-" + i + "\u0000192.0.2." + (i + 1), now, () -> {
                        try { barrier.await(5, TimeUnit.SECONDS); return "ok-" + i; }
                        catch (Exception e) { throw new RuntimeException(e); }
                    })).toList();
            var results = pool.invokeAll(jobs);
            for (int i = 0; i < 4; i++) assertEquals("ok-" + i, results.get(i).get(5, TimeUnit.SECONDS));
        }
    }
    @Test void singleIpRandomUserSpamRateLimitsOnlyThatIpWithoutAffectingOtherIps() {
        var limiter = new LoginAttemptLimiter(100, 3);
        for (int i = 0; i < 3; i++) {
            String key = "rand-" + i + "\u0000192.0.2.10";
            assertEquals("INVALID_CREDENTIALS", assertThrows(BusinessException.class,
                    () -> limiter.authenticate(key, now, this::fail)).code());
        }
        var attackerBlocked = assertThrows(BusinessException.class,
                () -> limiter.authenticate("rand-3\u0000192.0.2.10", now.plusSeconds(10), () -> "ok"));
        assertEquals("RATE_LIMITED", attackerBlocked.code());
        assertEquals(290, attackerBlocked.retryDelay().toSeconds());
        assertEquals("legit-ok", limiter.authenticate("teacher\u0000198.51.100.20", now.plusSeconds(10), () -> "legit-ok"));
    }
    @Test void globalCapacityEvictsLruInsteadOfLockingOutSiteWide() {
        var limiter = new LoginAttemptLimiter(3, 2);
        for (int i = 0; i < 3; i++) {
            int offset = i;
            String key = "u" + offset + "\u0000192.0.2." + (offset + 1);
            assertEquals("INVALID_CREDENTIALS", assertThrows(BusinessException.class,
                    () -> limiter.authenticate(key, now.plusSeconds(offset), this::fail)).code());
        }
        assertEquals("ok", limiter.authenticate("teacher\u0000198.51.100.99", now.plusSeconds(5), () -> "ok"));
        assertEquals("INVALID_CREDENTIALS", assertThrows(BusinessException.class,
                () -> limiter.authenticate("other\u0000198.51.100.98", now.plusSeconds(6), this::fail)).code());
    }
    @Test void customFailureCodeDoesNotClearExistingWindowAndCountsTowardsLimit() {
        var limiter = new LoginAttemptLimiter();
        String key = "teacher-b\u0000192.0.2.50";
        for (int i = 0; i < 9; i++) {
            assertEquals("INVALID_CREDENTIALS", assertThrows(BusinessException.class,
                    () -> limiter.authenticate(key, now, this::fail)).code());
        }
        assertEquals("RESOURCE_NOT_FOUND", assertThrows(BusinessException.class,
                () -> limiter.authenticate(key, now, () -> { throw new BusinessException("RESOURCE_NOT_FOUND", "Context was not found"); },
                        Set.of("INVALID_CREDENTIALS", "RESOURCE_NOT_FOUND"))).code());
        var limited = assertThrows(BusinessException.class, () -> limiter.authenticate(key, now.plusSeconds(1), () -> "ok"));
        assertEquals("RATE_LIMITED", limited.code());
    }
}
