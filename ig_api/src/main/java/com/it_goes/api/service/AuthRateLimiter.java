package com.it_goes.api.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * In-memory, per-account rate limiting for auth endpoints.
 *
 * <p>Keyed by username (sign-in) and email (sign-up) rather than client IP: the Next.js proxy forwards
 * client-supplied X-Forwarded-For unchanged, so IPs can't be trusted, and the socket address is always
 * the proxy. Limits reset on restart and are not shared across instances.
 */
@Service
public class AuthRateLimiter {
    /** 5 attempts, refilling to 5 over one minute (one every 12s). */
    private static final Bandwidth SIGNIN_LIMIT = Bandwidth.builder()
            .capacity(5).refillGreedy(5, Duration.ofMinutes(1)).build();

    /** 10 attempts, refilling to 10 over one hour (one every 6 min). */
    private static final Bandwidth SIGNUP_LIMIT = Bandwidth.builder()
            .capacity(10).refillGreedy(10, Duration.ofHours(1)).build();

    /** Idle buckets are evicted once they would have fully refilled anyway. */
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1))
            .maximumSize(100_000)
            .build();

    /** Outcome of a rate-limit check; {@code retryAfterSeconds} is 0 when allowed. */
    public record Decision(boolean allowed, long retryAfterSeconds) {}

    public Decision tryConsumeSignin(String username) {
        return tryConsume("signin:" + normalize(username), SIGNIN_LIMIT);
    }

    public Decision tryConsumeSignup(String email) {
        return tryConsume("signup:" + normalize(email), SIGNUP_LIMIT);
    }

    private Decision tryConsume(String key, Bandwidth limit) {
        final Bucket bucket = buckets.get(key, k -> Bucket.builder().addLimit(limit).build());
        final ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return new Decision(true, 0);
        }
        // Round up so clients never retry a moment too early.
        final long seconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill() + 999_999_999L));
        return new Decision(false, seconds);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
