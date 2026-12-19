package com.smartfinagent.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class RateLimiterServiceTest {

    @Test
    void enforcesWindowLimitIsolatesKeysAndResetsAfterWindow() {
        AtomicReference<Instant> current = new AtomicReference<>(Instant.parse("2026-12-20T00:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return current.get();
            }
        };

        RateLimiterService limiter = new RateLimiterService(mutableClock);
        Duration window = Duration.ofMinutes(1);

        assertThat(limiter.tryAcquire("user-a", 2, window).allowed()).isTrue();
        assertThat(limiter.tryAcquire("user-a", 2, window).allowed()).isTrue();
        RateLimiterService.RateLimitDecision blocked = limiter.tryAcquire("user-a", 2, window);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isGreaterThanOrEqualTo(1L);

        // Separate key unaffected
        assertThat(limiter.tryAcquire("user-b", 2, window).allowed()).isTrue();

        // Advance past window -> allowed again
        current.set(current.get().plusSeconds(61));
        assertThat(limiter.tryAcquire("user-a", 2, window).allowed()).isTrue();
    }
}
