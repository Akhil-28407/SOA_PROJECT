package com.civicvote.election.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Verifies JWTs issued by the Auth Service: HMAC-SHA signature, expiry and issuer
 * ("civicvote-auth-service") are all checked. Tokens are only ever trusted after this check.
 */
@Component
public class JwtUtil {

    private final SecretKey secretKey;
    private final String issuer;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.issuer:civicvote-auth-service}") String issuer) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
    }

    /** Parses and fully validates the token. Throws JwtException if anything is wrong. */
    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Returns the authenticated identity, or empty if the token is invalid / expired / forged. */
    public Optional<AuthenticatedUser> authenticate(String token) {
        try {
            Claims claims = extractAllClaims(token);
            Long userId = toLong(claims.get("userId"));
            String role = claims.get("role", String.class);
            if (userId == null || role == null) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedUser(
                    userId, claims.get("username", String.class), claims.getSubject(), role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public boolean isTokenValid(String token) {
        return authenticate(token).isPresent();
    }

    private static Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
