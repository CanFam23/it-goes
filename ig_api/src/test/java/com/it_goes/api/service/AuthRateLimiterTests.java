package com.it_goes.api.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRateLimiterTests {
    @Test
    void signinAllowsFiveAttemptsThenBlocksWithRetryAfter() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryConsumeSignin("friend").allowed()).isTrue();
        }

        AuthRateLimiter.Decision blocked = limiter.tryConsumeSignin("friend");

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isBetween(1L, 12L);
    }

    @Test
    void signinLimitsAreIndependentPerUsername() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        for (int i = 0; i < 5; i++) {
            limiter.tryConsumeSignin("friend");
        }

        assertThat(limiter.tryConsumeSignin("other").allowed()).isTrue();
    }

    @Test
    void signinKeyIgnoresCaseAndWhitespace() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        for (int i = 0; i < 5; i++) {
            limiter.tryConsumeSignin("Friend");
        }

        assertThat(limiter.tryConsumeSignin("  friend ").allowed()).isFalse();
    }

    @Test
    void signupAllowsTenAttemptsPerEmailAndIsSeparateFromSignin() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryConsumeSignup("friend@test.com").allowed()).isTrue();
        }

        assertThat(limiter.tryConsumeSignup("friend@test.com").allowed()).isFalse();
        assertThat(limiter.tryConsumeSignin("friend@test.com").allowed()).isTrue();
    }
}
