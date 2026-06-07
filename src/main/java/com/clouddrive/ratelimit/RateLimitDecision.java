package com.clouddrive.ratelimit;

public record RateLimitDecision(
        boolean allowed,
        String scope,
        int limit,
        long remaining,
        long retryAfterSeconds
) {
    static RateLimitDecision allowed(String scope, int limit, long remaining) {
        return new RateLimitDecision(true, scope, limit, Math.max(remaining, 0), 0);
    }

    static RateLimitDecision rejected(String scope, int limit, long retryAfterSeconds) {
        return new RateLimitDecision(false, scope, limit, 0, Math.max(retryAfterSeconds, 1));
    }
}
