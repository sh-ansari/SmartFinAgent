package com.smartfinagent.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/**
 * Thread-safe fixed-window in-memory rate limiter for single-instance protection.
 * For multi-instance production deployments, replace with a distributed limiter (e.g. Redis or API gateway).
 */
@Service
public class RateLimiterService {

    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimiterService(Clock clock) {
        this.clock = clock;
    }

    public RateLimitDecision tryAcquire(String key, int maxRequests, Duration window) {
        Instant now = Instant.now(clock);
        WindowCounter counter = counters.compute(key, (ignored, existing) -> {
            if (existing == null || !now.isBefore(existing.windowEnd)) {
                return new WindowCounter(now.plus(window), new AtomicInteger(0));
            }
            return existing;
        });

        int count = counter.count.incrementAndGet();
        if (count <= maxRequests) {
            return RateLimitDecision.allow();
        }
        long retryAfterSeconds = Math.max(1L, Duration.between(now, counter.windowEnd).toSeconds() + 1L);
        return RateLimitDecision.reject(retryAfterSeconds);
    }

    public void reset() {
        counters.clear();
    }

    private record WindowCounter(Instant windowEnd, AtomicInteger count) {
    }

    public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {
        static RateLimitDecision allow() {
            return new RateLimitDecision(true, 0L);
        }

        static RateLimitDecision reject(long retryAfterSeconds) {
            return new RateLimitDecision(false, retryAfterSeconds);
        }
    }
}
