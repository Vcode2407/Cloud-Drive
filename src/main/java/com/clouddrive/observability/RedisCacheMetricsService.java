package com.clouddrive.observability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@Profile("!local")
@RequiredArgsConstructor
public class RedisCacheMetricsService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheMetricsService.class);

    private final StringRedisTemplate redisTemplate;
    private final MeterRegistry meterRegistry;
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicReference<Double> hitRatio = new AtomicReference<>(0.0);

    @PostConstruct
    void registerMetrics() {
        Gauge.builder("clouddrive.cache.hits", hits, AtomicLong::get)
                .description("Redis keyspace cache hits reported by Redis INFO stats")
                .register(meterRegistry);
        Gauge.builder("clouddrive.cache.misses", misses, AtomicLong::get)
                .description("Redis keyspace cache misses reported by Redis INFO stats")
                .register(meterRegistry);
        Gauge.builder("clouddrive.cache.hit.ratio", hitRatio, AtomicReference::get)
                .description("Redis cache hit ratio derived from keyspace hits and misses")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${CACHE_METRICS_REFRESH_MS:15000}")
    public void refresh() {
        try {
            Properties stats = redisTemplate.execute((RedisCallback<Properties>) connection ->
                    connection.serverCommands().info("stats"));
            long currentHits = parseLong(stats, "keyspace_hits");
            long currentMisses = parseLong(stats, "keyspace_misses");
            hits.set(currentHits);
            misses.set(currentMisses);
            hitRatio.set(ratio(currentHits, currentMisses));
        } catch (RuntimeException ex) {
            log.warn("Unable to refresh Redis cache metrics", ex);
        }
    }

    private long parseLong(Properties properties, String key) {
        if (properties == null) {
            return 0;
        }
        return Long.parseLong(properties.getProperty(key, "0"));
    }

    private double ratio(long currentHits, long currentMisses) {
        long total = currentHits + currentMisses;
        if (total == 0) {
            return 0.0;
        }
        return currentHits / (double) total;
    }
}
