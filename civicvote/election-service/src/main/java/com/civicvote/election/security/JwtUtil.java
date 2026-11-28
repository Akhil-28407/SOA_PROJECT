package com.civicvote.election.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

/**
 * Verifies ACCESS tokens issued by the Auth Service.
 * Checks, in order: HMAC signature -> expiry -> issuer ("civicvote-auth-service") -> token type ("access").
 * An expired token is reported separately from a forged/invalid one, so clients can refresh instead of re-login.
 */
@Component
public class JwtUtil {

    public static final String ACCESS = "access";

    public enum TokenStatus { VALID, EXPIRED, INVALID }

    /** Outcome of verifying a token. {@code user} is set only when VALID; {@code expiredAt} only when EXPIRED. */
    public record Verification(TokenStatus status, AuthenticatedUser user, Instant expiredAt) {
        static Verification invalid() { return new Verification(TokenStatus.INVALID, null, null); }
    }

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

    public Verification verify(String token) {
        try {
            Claims claims = extractAllClaims(token);
            if (!ACCESS.equals(claims.get("typ", String.class))) {
                return Verification.invalid();          // e.g. a refresh token used as an access token
            }
            Long userId = toLong(claims.get("userId"));
            String role = claims.get("role", String.class);
            if (userId == null || role == null) {
                return Verification.invalid();
            }
            return new Verification(TokenStatus.VALID,
                    new AuthenticatedUser(userId, claims.get("username", String.class), claims.getSubject(), role), null);
        } catch (ExpiredJwtException e) {
            // jjwt verifies the signature BEFORE the expiry, so EXPIRED is only reported for genuine tokens
            return new Verification(TokenStatus.EXPIRED, null, e.getClaims().getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException e) {
            return Verification.invalid();
        }
    }

    /** Returns the authenticated identity, or empty if the token is invalid / expired / forged. */
    public Optional<AuthenticatedUser> authenticate(String token) {
        Verification v = verify(token);
        return v.status() == TokenStatus.VALID ? Optional.of(v.user()) : Optional.empty();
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
