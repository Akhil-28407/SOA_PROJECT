package com.civicvote.auth.security;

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
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues and verifies HMAC-SHA signed JWTs.
 *
 * Two token types (claim "typ"):
 *  - ACCESS  (short-lived, default 15 min): sent on every API call; accepted by the gateway and all services.
 *  - REFRESH (long-lived, default 7 days):  only accepted by POST /auth/refresh to obtain a new token pair.
 * Common claims: sub=email, userId, username, role, iss=civicvote-auth-service, jti (unique id), iat, exp.
 */
@Component
public class JwtUtil {

    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    public enum TokenStatus { VALID, EXPIRED, INVALID }

    /** Outcome of verifying a token. {@code user} is set only when VALID; {@code expiredAt} only when EXPIRED. */
    public record Verification(TokenStatus status, AuthenticatedUser user, Instant expiredAt) {
        static Verification invalid() { return new Verification(TokenStatus.INVALID, null, null); }
    }

    private final SecretKey secretKey;
    private final long expirationMs;
    private final long refreshExpirationMs;
    private final String issuer;

    @Autowired
    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.expiration}") long expirationMs,
                   @Value("${jwt.refresh-expiration:604800000}") long refreshExpirationMs,
                   @Value("${jwt.issuer:civicvote-auth-service}") String issuer) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
        this.issuer = issuer;
    }

    /** Convenience constructor (tests): 7-day refresh tokens. */
    public JwtUtil(String secret, long expirationMs, String issuer) {
        this(secret, expirationMs, 604_800_000L, issuer);
    }

    /** Short-lived ACCESS token. */
    public String generateToken(Long userId, String email, String username, String role) {
        return build(ACCESS, expirationMs, userId, email, username, role);
    }

    /** Long-lived REFRESH token — only valid at POST /auth/refresh. */
    public String generateRefreshToken(Long userId, String email, String username, String role) {
        return build(REFRESH, refreshExpirationMs, userId, email, username, role);
    }

    private String build(String type, long ttlMs, Long userId, String email, String username, String role) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(email)
                .claim("typ", type)
                .claim("userId", userId)
                .claim("username", username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMs))
                .signWith(secretKey)
                .compact();
    }

    public long getExpirationMs() { return expirationMs; }

    public long getRefreshExpirationMs() { return refreshExpirationMs; }

    /** Parses and fully validates the token (signature, expiry, issuer). Throws JwtException if invalid. */
    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Verifies a token of the expected type ("access" or "refresh"). */
    public Verification verify(String token, String expectedType) {
        try {
            Claims claims = extractAllClaims(token);
            if (!expectedType.equals(claims.get("typ", String.class))) {
                return Verification.invalid();
            }
            Object userId = claims.get("userId");
            String role = claims.get("role", String.class);
            if (!(userId instanceof Number) || role == null) {
                return Verification.invalid();
            }
            return new Verification(TokenStatus.VALID, new AuthenticatedUser(((Number) userId).longValue(),
                    claims.get("username", String.class), claims.getSubject(), role), null);
        } catch (ExpiredJwtException e) {
            return new Verification(TokenStatus.EXPIRED, null, e.getClaims().getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException e) {
            return Verification.invalid();
        }
    }

    /** Access-token verification (used by the JWT filter). */
    public Verification verify(String token) {
        return verify(token, ACCESS);
    }

    public Optional<AuthenticatedUser> authenticate(String token) {
        Verification v = verify(token);
        return v.status() == TokenStatus.VALID ? Optional.of(v.user()) : Optional.empty();
    }

    public String extractEmail(String token) { return extractAllClaims(token).getSubject(); }

    public String extractUsername(String token) { return extractAllClaims(token).get("username", String.class); }

    public String extractRole(String token) { return extractAllClaims(token).get("role", String.class); }

    public String extractType(String token) { return extractAllClaims(token).get("typ", String.class); }

    public Long extractUserId(String token) { return extractAllClaims(token).get("userId", Long.class); }

    /** True only for a correctly signed, unexpired ACCESS token from our issuer. */
    public boolean isTokenValid(String token) {
        return authenticate(token).isPresent();
    }
}
