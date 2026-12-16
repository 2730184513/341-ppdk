package edu.usm.ppdk.domain.identity.service.impl;

import edu.usm.ppdk.types.exception.BusinessException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 单进程演示限流：按 key 细粒度串行以防同键穿透第 10 次失败，绝不在全局锁内执行 DB/BCrypt；
 * 按 IP 分桶限额并采用有界 LRU 驱逐，避免单 IP 随机用户名打满容量引发全站 DoS。
 */
public final class LoginAttemptLimiter {
    private static final int MAX_FAILURES_PER_KEY = 10;
    private static final long WINDOW_SECONDS = 300;
    private static final int DEFAULT_MAX_KEYS = 10_000;
    private static final int DEFAULT_MAX_KEYS_PER_IP = 64;
    private static final Set<String> DEFAULT_FAILURE_CODES = Set.of("INVALID_CREDENTIALS");

    private record Entry(String ip, Instant until, int failures) { }
    private static final class KeyLock {
        final ReentrantLock lock = new ReentrantLock();
        int waiters;
    }

    private final Object stateLock = new Object();
    private final Object lockTable = new Object();
    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<String, Set<String>> keysByIp = new HashMap<>();
    private final Map<String, KeyLock> inFlight = new HashMap<>();
    private final int maxKeys;
    private final int maxKeysPerIp;

    public LoginAttemptLimiter() { this(DEFAULT_MAX_KEYS, DEFAULT_MAX_KEYS_PER_IP); }

    public LoginAttemptLimiter(int maxKeys) { this(maxKeys, maxKeys); }

    public LoginAttemptLimiter(int maxKeys, int maxKeysPerIp) {
        if (maxKeys < 1 || maxKeysPerIp < 1) {
            throw new IllegalArgumentException("Positive limiter capacity is required");
        }
        this.maxKeys = maxKeys;
        this.maxKeysPerIp = Math.min(maxKeys, maxKeysPerIp);
    }

    public <T> T authenticate(String key, Instant now, Supplier<T> operation) {
        return authenticate(key, now, operation, DEFAULT_FAILURE_CODES);
    }

    public <T> T authenticate(String key, Instant now, Supplier<T> operation, Set<String> failureCodes) {
        KeyLock keyLock = acquireKeyLock(key);
        try {
            String ip = extractIp(key);
            checkAllowed(key, ip, now);
            try {
                T result = operation.get();
                clearKey(key);
                return result;
            } catch (BusinessException failure) {
                if (failureCodes.contains(failure.code())) {
                    recordFailure(key, ip, now);
                }
                throw failure;
            }
        } finally {
            releaseKeyLock(key, keyLock);
        }
    }

    private void checkAllowed(String key, String ip, Instant now) {
        synchronized (stateLock) {
            purgeExpiredKey(key, now);
            Entry existing = entries.get(key);
            if (existing != null) {
                if (existing.failures() >= MAX_FAILURES_PER_KEY) {
                    throw rateLimited(now, existing.until());
                }
                return;
            }
            purgeExpiredForIp(ip, now);
            Set<String> ipKeys = keysByIp.get(ip);
            if (ipKeys != null && ipKeys.size() >= maxKeysPerIp) {
                Instant earliest = null;
                for (String member : ipKeys) {
                    Entry memberEntry = entries.get(member);
                    if (memberEntry != null && (earliest == null || memberEntry.until().isBefore(earliest))) {
                        earliest = memberEntry.until();
                    }
                }
                throw rateLimited(now, earliest == null ? now.plusSeconds(WINDOW_SECONDS) : earliest);
            }
        }
    }

    private void clearKey(String key) {
        synchronized (stateLock) {
            removeEntry(key);
        }
    }

    private void recordFailure(String key, String ip, Instant now) {
        synchronized (stateLock) {
            purgeExpiredKey(key, now);
            Entry existing = entries.get(key);
            if (existing != null) {
                entries.put(key, new Entry(ip, existing.until(), existing.failures() + 1));
                return;
            }
            if (entries.size() >= maxKeys) {
                purgeAllExpired(now);
            }
            while (entries.size() >= maxKeys) {
                evictLeastRecentlyUsed();
            }
            entries.put(key, new Entry(ip, now.plusSeconds(WINDOW_SECONDS), 1));
            keysByIp.computeIfAbsent(ip, ignored -> new HashSet<>()).add(key);
        }
    }

    private void purgeExpiredKey(String key, Instant now) {
        Entry entry = entries.get(key);
        if (entry != null && !entry.until().isAfter(now)) {
            removeEntry(key);
        }
    }

    private void purgeExpiredForIp(String ip, Instant now) {
        Set<String> ipKeys = keysByIp.get(ip);
        if (ipKeys == null) {
            return;
        }
        var iterator = ipKeys.iterator();
        while (iterator.hasNext()) {
            String member = iterator.next();
            Entry entry = entries.get(member);
            if (entry == null || !entry.until().isAfter(now)) {
                iterator.remove();
                entries.remove(member);
            }
        }
        if (ipKeys.isEmpty()) {
            keysByIp.remove(ip);
        }
    }

    private void purgeAllExpired(Instant now) {
        var iterator = entries.entrySet().iterator();
        while (iterator.hasNext()) {
            var item = iterator.next();
            if (!item.getValue().until().isAfter(now)) {
                String member = item.getKey();
                String ip = item.getValue().ip();
                iterator.remove();
                removeFromIpIndex(ip, member);
            }
        }
    }

    private void evictLeastRecentlyUsed() {
        String candidate = null;
        for (var item : entries.entrySet()) {
            if (item.getValue().failures() < MAX_FAILURES_PER_KEY) {
                candidate = item.getKey();
                break;
            }
        }
        if (candidate == null && !entries.isEmpty()) {
            candidate = entries.keySet().iterator().next();
        }
        if (candidate != null) {
            removeEntry(candidate);
        }
    }

    private void removeEntry(String key) {
        Entry removed = entries.remove(key);
        if (removed != null) {
            removeFromIpIndex(removed.ip(), key);
        }
    }

    private void removeFromIpIndex(String ip, String key) {
        Set<String> ipKeys = keysByIp.get(ip);
        if (ipKeys != null) {
            ipKeys.remove(key);
            if (ipKeys.isEmpty()) {
                keysByIp.remove(ip);
            }
        }
    }

    private KeyLock acquireKeyLock(String key) {
        KeyLock keyLock;
        synchronized (lockTable) {
            keyLock = inFlight.computeIfAbsent(key, ignored -> new KeyLock());
            keyLock.waiters++;
        }
        keyLock.lock.lock();
        return keyLock;
    }

    private void releaseKeyLock(String key, KeyLock keyLock) {
        keyLock.lock.unlock();
        synchronized (lockTable) {
            if (--keyLock.waiters == 0) {
                inFlight.remove(key, keyLock);
            }
        }
    }

    private static String extractIp(String key) {
        int sep = key.indexOf('\u0000');
        return sep >= 0 ? key.substring(sep + 1) : "";
    }

    private static BusinessException rateLimited(Instant now, Instant until) {
        long seconds = Math.max(1, Math.min(WINDOW_SECONDS, (Duration.between(now, until).toMillis() + 999) / 1000));
        return new BusinessException("RATE_LIMITED", "Too many login attempts", Duration.ofSeconds(seconds));
    }
}
