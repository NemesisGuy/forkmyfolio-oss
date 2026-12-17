package com.forkmyfolio.cache;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * §27m: single-flight guard for read-through caches (cache-stampede
 * protection). When a hot key expires or is evicted, every concurrent
 * request would otherwise independently run the expensive assembly path
 * against the DB (thundering herd). The first request to win the Redis
 * lock assembles and populates the cache; contenders poll the cache for
 * the winner's value and only fall back to assembling themselves if the
 * winner never lands (lock TTL expiry, crash mid-assembly, Redis outage).
 *
 * <p>Design notes:
 * <ul>
 *   <li>Lock keys live in Redis via {@link StringRedisTemplate} (raw
 *       strings), independent of the JSON-serialized cache values.</li>
 *   <li>Release is a compare-and-delete Lua script — a lock is only ever
 *       removed by its owner token, never by a stale holder.</li>
 *   <li>Every failure mode degrades to the pre-guard behavior (assemble
 *       directly): Redis errors are swallowed, and a short circuit
 *       breaker skips the poll wait entirely while Redis is known-down
 *       so an outage never adds seconds of latency per request.</li>
 * </ul>
 */
@Slf4j
@Component
public class StampedeGuard {

    /** Lock TTL must comfortably exceed one assembly (~tens of ms). */
    private static final Duration LOCK_TTL = Duration.ofSeconds(5);

    /**
     * If Redis ops failed within this window, skip acquire/poll fast-paths
     * so an outage degrades to direct assembly instead of poll latency.
     */
    private static final long FAILURE_COOLDOWN_MS = 2_000;

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;

    private volatile long lastFailureAtMs = 0L;

    public StampedeGuard(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** An acquired lock: key + ownership token for compare-and-delete release. */
    public record LockHandle(String key, String token) {
    }

    private boolean redisRecentlyDown() {
        return System.currentTimeMillis() - lastFailureAtMs < FAILURE_COOLDOWN_MS;
    }

    private void noteFailure(String op, String key, RuntimeException e) {
        lastFailureAtMs = System.currentTimeMillis();
        log.debug("StampedeGuard {} failed for '{}' (degrading to direct assembly): {}", op, key, e.getMessage());
    }

    /**
     * Tries to acquire the single-flight lock for {@code lockKey}.
     *
     * @return a handle when acquired; {@code null} when a contender holds
     *         it, when Redis is in its failure cooldown, or on any Redis
     *         error (callers then poll/fall back — never fail the request).
     */
    public LockHandle tryAcquire(String lockKey) {
        if (redisRecentlyDown()) {
            return null;
        }
        try {
            String token = UUID.randomUUID().toString();
            Boolean acquired = redis.opsForValue().setIfAbsent(lockKey, token, LOCK_TTL);
            return Boolean.TRUE.equals(acquired) ? new LockHandle(lockKey, token) : null;
        } catch (RuntimeException e) {
            noteFailure("acquire", lockKey, e);
            return null;
        }
    }

    /** Releases {@code handle} iff we still own it (Lua compare-and-delete). */
    public void release(LockHandle handle) {
        if (handle == null) {
            return;
        }
        try {
            redis.execute(RELEASE_SCRIPT, List.of(handle.key()), handle.token());
        } catch (RuntimeException e) {
            noteFailure("release", handle.key(), e);
        }
    }

    /**
     * Polls {@code reader} until it yields a non-null value or the attempt
     * budget is exhausted. Returns {@code null} on timeout, on interrupt,
     * or immediately when Redis is in its failure cooldown (the reader is
     * a cache read — when Redis is down it cannot succeed anyway).
     */
    public <T> T awaitValue(Supplier<T> reader, int attempts, long delayMs) {
        if (redisRecentlyDown()) {
            return null;
        }
        for (int i = 0; i < attempts; i++) {
            T value;
            try {
                value = reader.get();
            } catch (RuntimeException e) {
                noteFailure("awaitValue", "?", e);
                return null;
            }
            if (value != null) {
                return value;
            }
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }
}
