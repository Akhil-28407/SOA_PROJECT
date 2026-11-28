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
        return Jwts.builder()
                .issuer(ISSUER)
                .subject("user" + userId + "@civicvote.edu")
                .claim("userId", userId)
                .claim("username", "user" + userId)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    public static String bearer(long userId, String role) {
        return "Bearer " + token(userId, role);
    }
}
