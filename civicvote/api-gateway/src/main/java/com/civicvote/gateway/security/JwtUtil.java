package com.civicvote.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Verifies ACCESS tokens at the edge of the system: signature, expiry, issuer and token type.
 * Expired tokens are distinguished from invalid ones so the client knows to refresh.
 */
@Component
public class JwtUtil {

    public enum TokenStatus { VALID, EXPIRED, INVALID }

    public record Verification(TokenStatus status, Claims claims, Instant expiredAt) {}

    private final SecretKey secretKey;
    private final String issuer;

    @Autowired
    public JwtUtil(@Value("${jwt.secret:civicvote-super-secret-key-that-is-at-least-256-bits-long-for-hs256}") String secret,
                   @Value("${jwt.issuer:civicvote-auth-service}") String issuer) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
    }

    public JwtUtil(String secret) {
        this(secret, "civicvote-auth-service");
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Verification verify(String token) {
        try {
            Claims claims = extractAllClaims(token);
            if (!"access".equals(claims.get("typ", String.class))) {
                return new Verification(TokenStatus.INVALID, null, null);
            }
            return new Verification(TokenStatus.VALID, claims, null);
        } catch (ExpiredJwtException e) {
            return new Verification(TokenStatus.EXPIRED, null, e.getClaims().getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException e) {
            return new Verification(TokenStatus.INVALID, null, null);
        }
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).get("username", String.class);
    }

    public String extractRole(String token) {
        return extractAllClaims(token).get("role", String.class);
    }

    public Long extractUserId(String token) {
        Object val = extractAllClaims(token).get("userId");
        return val instanceof Number number ? number.longValue() : null;
    }

    /** True only for a correctly signed, unexpired ACCESS token from our issuer. */
    public boolean isTokenValid(String token) {
        return verify(token).status() == TokenStatus.VALID;
    }
}
