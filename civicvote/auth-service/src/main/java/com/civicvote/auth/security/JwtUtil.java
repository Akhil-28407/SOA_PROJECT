package com.civicvote.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues and verifies HMAC-SHA signed JWTs.
 *
 * Claims: sub=email, userId, username, role, iss=civicvote-auth-service, jti (unique id), iat, exp.
 * Every other service verifies signature + expiry + issuer with the shared secret.
 */
@Component
public class JwtUtil {

    private final SecretKey secretKey;
    private final long expirationMs;
    private final String issuer;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.expiration}") long expirationMs,
                   @Value("${jwt.issuer:civicvote-auth-service}") String issuer) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
        this.issuer = issuer;
    }

    public String generateToken(Long userId, String email, String username, String role) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(email)
                .claim("userId", userId)
                .claim("username", username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(secretKey)
                .compact();
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    /** Parses and fully validates the token (signature, expiry, issuer). Throws JwtException if invalid. */
    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Optional<AuthenticatedUser> authenticate(String token) {
        try {
            Claims claims = extractAllClaims(token);
            Object userId = claims.get("userId");
            String role = claims.get("role", String.class);
            if (!(userId instanceof Number) || role == null) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedUser(((Number) userId).longValue(),
                    claims.get("username", String.class), claims.getSubject(), role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public String extractEmail(String token) {
        return extractAllClaims(token).getSubject();
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).get("username", String.class);
    }

    public String extractRole(String token) {
        return extractAllClaims(token).get("role", String.class);
    }

    public Long extractUserId(String token) {
        return extractAllClaims(token).get("userId", Long.class);
    }

    /** True only for a correctly signed, unexpired token from our issuer. */
    public boolean isTokenValid(String token) {
        return authenticate(token).isPresent();
    }
}
