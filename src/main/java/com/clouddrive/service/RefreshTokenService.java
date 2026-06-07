package com.clouddrive.service;

import com.clouddrive.config.CloudDriveProperties;
import com.clouddrive.domain.entity.RefreshToken;
import com.clouddrive.domain.entity.User;
import com.clouddrive.exception.UnauthorizedException;
import com.clouddrive.repository.RefreshTokenRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final String SESSION_KEY_PREFIX = "sessions:refresh:";

    private final RefreshTokenRepository refreshTokenRepository;
    private final CloudDriveProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final Environment environment;

    @Transactional
    public RefreshToken create(User user) {
        byte[] bytes = new byte[64];
        RANDOM.nextBytes(bytes);
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(ENCODER.encodeToString(bytes))
                .expiresAt(Instant.now().plus(properties.security().refreshTokenTtl()))
                .revoked(false)
                .build();

        RefreshToken saved = refreshTokenRepository.save(refreshToken);
        cacheSession(saved);
        return saved;
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RefreshToken rotate(String token) {
        RefreshToken current = refreshTokenRepository.findByTokenAndRevokedFalse(token)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        if (current.getExpiresAt().isBefore(Instant.now())) {
            current.setRevoked(true);
            evictSession(current.getToken());
            throw new UnauthorizedException("Refresh token expired");
        }
        current.setRevoked(true);
        evictSession(current.getToken());
        return create(current.getUser());
    }

    private void cacheSession(RefreshToken token) {
        if (!redisSessionCacheEnabled()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(
                    SESSION_KEY_PREFIX + token.getToken(),
                    token.getUser().getId().toString(),
                    properties.security().refreshTokenTtl()
            );
        } catch (RuntimeException ex) {
            log.warn("Unable to cache refresh token session in Redis", ex);
        }
    }

    private void evictSession(String token) {
        if (!redisSessionCacheEnabled()) {
            return;
        }
        try {
            redisTemplate.delete(SESSION_KEY_PREFIX + token);
        } catch (RuntimeException ex) {
            log.warn("Unable to evict refresh token session from Redis", ex);
        }
    }

    private boolean redisSessionCacheEnabled() {
        return !environment.acceptsProfiles(Profiles.of("local"));
    }
}
