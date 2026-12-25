package com.chatconnect.security;

import com.chatconnect.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);
    private static final String CLAIM_TOKEN_VERSION = "tv";

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:604800000}")
    private long expirationMs;

    private SecretKey signingKey;

    @PostConstruct
    void init() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("JWT secret must be configured via app.jwt.secret / JWT_SECRET.");
        }
        byte[] keyBytes = decodeSecretBytes(jwtSecret.trim());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes (256 bits) for HS256.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    private byte[] decodeSecretBytes(String secret) {
        try {
            byte[] decoded = Decoders.BASE64.decode(secret);
            if (decoded.length >= 32) {
                return decoded;
            }
        } catch (io.jsonwebtoken.io.DecodingException | IllegalArgumentException ignored) {
            // Fall back to raw UTF-8 bytes when secret is not Base64 encoded.
        }
        return secret.getBytes(StandardCharsets.UTF_8);
    }

    public GeneratedToken generateToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(expirationMs);
        String token = Jwts.builder()
                .setSubject(String.valueOf(user.getId()))
                .claim(CLAIM_TOKEN_VERSION, user.getTokenVersion())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(expiresAt))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
        return new GeneratedToken(token, expiresAt);
    }

    public Optional<ParsedToken> parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            Long userId = Long.parseLong(claims.getSubject());
            Integer tokenVersion = claims.get(CLAIM_TOKEN_VERSION, Integer.class);
            if (tokenVersion == null) {
                return Optional.empty();
            }
            return Optional.of(new ParsedToken(userId, tokenVersion));
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected invalid JWT token.");
            return Optional.empty();
        }
    }

    public record GeneratedToken(String token, Instant expiresAt) {
    }

    public record ParsedToken(Long userId, int tokenVersion) {
    }
}
