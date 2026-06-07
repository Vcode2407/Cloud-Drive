package com.clouddrive.security;

import com.clouddrive.config.CloudDriveProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final CloudDriveProperties properties;
    private final Clock clock = Clock.systemUTC();

    public JwtService(CloudDriveProperties properties) {
        this.properties = properties;
    }

    public String generateAccessToken(AppUserPrincipal principal) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(properties.security().accessTokenTtl());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(principal.getUsername())
                .claim("userId", principal.getId().toString())
                .claim("role", principal.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey())
                .compact();
    }

    public String extractUsername(String token) {
        return claims(token).getSubject();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        try {
            Claims claims = claims(token);
            return claims.getSubject().equals(userDetails.getUsername())
                    && claims.getExpiration().after(Date.from(Instant.now(clock)));
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public long accessTokenTtlSeconds() {
        return properties.security().accessTokenTtl().toSeconds();
    }

    private Claims claims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.security().jwtSecret()));
    }
}
