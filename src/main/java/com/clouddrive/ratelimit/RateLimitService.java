package com.clouddrive.ratelimit;

import com.clouddrive.config.CloudDriveProperties;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final StringRedisTemplate redisTemplate;
    private final CloudDriveProperties properties;

    public boolean enabled() {
        return properties.rateLimit().enabled();
    }

    public RateLimitDecision checkUser(String userId) {
        CloudDriveProperties.RateLimit rateLimit = properties.rateLimit();
        return check("user", userId, rateLimit.userCapacity(), rateLimit.userWindow());
    }

    public RateLimitDecision checkIp(String ipAddress) {
        CloudDriveProperties.RateLimit rateLimit = properties.rateLimit();
        return check("ip", ipAddress, rateLimit.ipCapacity(), rateLimit.ipWindow());
    }

    private RateLimitDecision check(String scope, String identity, int capacity, Duration window) {
        long windowSeconds = Math.max(1, window.toSeconds());
        long now = Instant.now().getEpochSecond();
        long windowId = now / windowSeconds;
        String key = "rate-limit:%s:%s:%d".formatted(scope, identity, windowId);

        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1) {
                redisTemplate.expire(key, Duration.ofSeconds(windowSeconds + 1));
            }
            long current = count == null ? 0 : count;
            if (current > capacity) {
                long retryAfter = ((windowId + 1) * windowSeconds) - now;
                return RateLimitDecision.rejected(scope, capacity, retryAfter);
            }
            return RateLimitDecision.allowed(scope, capacity, capacity - current);
        } catch (RuntimeException ex) {
            log.warn("Redis rate limiter unavailable; allowing request for {} {}", scope, identity, ex);
            return RateLimitDecision.allowed(scope, capacity, capacity);
        }
    }
}
