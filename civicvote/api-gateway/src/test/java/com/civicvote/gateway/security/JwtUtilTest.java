package com.civicvote.gateway.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("API Gateway — JwtUtil Security Tests")
class JwtUtilTest {

    private static final String SECRET = "civicvote-super-secret-key-that-is-at-least-256-bits-long-for-hs256";
    private JwtUtil jwtUtil;
    private SecretKey secretKey;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET);
        secretKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    private String createTestToken(Long userId, String username, String role, long expirationDeltaMs) {
        return Jwts.builder()
                .claims(Map.of("userId", userId, "username", username, "role", role, "typ", "access"))
                .subject(username + "@civicvote.edu")
                .issuer("civicvote-auth-service")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationDeltaMs))
                .signWith(secretKey)
                .compact();
    }

    @Test
    @DisplayName("Valid token is correctly validated and parsed")
    void testValidToken() {
        String token = createTestToken(10L, "admin_user", "ADMIN", 60000);
        assertTrue(jwtUtil.isTokenValid(token));
        assertEquals("admin_user", jwtUtil.extractUsername(token));
        assertEquals("ADMIN", jwtUtil.extractRole(token));
        assertEquals(10L, jwtUtil.extractUserId(token));
    }

    @Test
    @DisplayName("Expired token fails validation")
    void testExpiredToken() {
        String token = createTestToken(10L, "admin_user", "ADMIN", -1000);
        assertFalse(jwtUtil.isTokenValid(token));
    }

    @Test
    @DisplayName("Corrupted token fails validation")
    void testCorruptedToken() {
        assertFalse(jwtUtil.isTokenValid("invalid.token.structure"));
    }

    @Test
    @DisplayName("Token from a different issuer is rejected")
    void testWrongIssuerRejected() {
        String token = Jwts.builder()
                .claims(Map.of("userId", 1L, "username", "x", "role", "ADMIN"))
                .issuer("some-other-system")
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(secretKey)
                .compact();
        assertFalse(jwtUtil.isTokenValid(token));
    }

    @Test
    @DisplayName("Token signed with a different key (forged) is rejected")
    void testForgedSignatureRejected() {
        SecretKey attackerKey = Keys.hmacShaKeyFor(
                "attacker-key-attacker-key-attacker-key-attacker-key-123456".getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .claims(Map.of("userId", 1L, "username", "x", "role", "ADMIN"))
                .issuer("civicvote-auth-service")
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(attackerKey)
                .compact();
        assertFalse(jwtUtil.isTokenValid(token));
    }
}
