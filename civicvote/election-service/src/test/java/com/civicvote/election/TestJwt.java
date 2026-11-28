package com.civicvote.election;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Builds real signed JWTs (same secret + issuer as application.yml) for security slice tests. */
public final class TestJwt {

    public static final String SECRET = "civicvote-super-secret-key-that-is-at-least-256-bits-long-for-hs256";
    public static final String ISSUER = "civicvote-auth-service";

    private TestJwt() {}

    public static String token(long userId, String role) {
        return token(userId, role, "access", 60_000);
    }

    /** Signed token with an explicit type ("access"/"refresh") and lifetime (negative = already expired). */
    public static String token(long userId, String role, String type, long ttlMs) {
        return Jwts.builder()
                .issuer(ISSUER)
                .subject("user" + userId + "@civicvote.edu")
                .claim("userId", userId)
                .claim("username", "user" + userId)
                .claim("role", role)
                .claim("typ", type)
                .issuedAt(new Date(System.currentTimeMillis() - Math.max(0, -ttlMs) - 1_000))
                .expiration(new Date(System.currentTimeMillis() + ttlMs))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    public static String bearer(long userId, String role) {
        return "Bearer " + token(userId, role);
    }
}
