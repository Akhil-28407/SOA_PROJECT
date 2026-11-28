package com.civicvote.auth.security;

import com.civicvote.auth.TestJwt;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Auth Service — JWT Utility Tests")
class JwtUtilTest {

    private static final long EXPIRATION_MS = 3_600_000;

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(TestJwt.SECRET, EXPIRATION_MS, TestJwt.ISSUER);
    }

    @Test
    @DisplayName("Generated token carries userId, email, username, role, issuer and a unique id")
    void generateToken_ContainsAllClaims() {
        String token = jwtUtil.generateToken(42L, "alice@civicvote.com", "alice", "VOTER");

        Claims claims = jwtUtil.extractAllClaims(token);
        assertEquals(42L, jwtUtil.extractUserId(token));
        assertEquals("alice@civicvote.com", claims.getSubject());
        assertEquals("alice", jwtUtil.extractUsername(token));
        assertEquals("VOTER", jwtUtil.extractRole(token));
        assertEquals(TestJwt.ISSUER, claims.getIssuer());
        assertNotNull(claims.getId(), "jti must be present");
        assertTrue(jwtUtil.isTokenValid(token));
    }

    @Test
    @DisplayName("Two tokens for the same user have different ids (jti)")
    void generateToken_UniqueJti() {
        String a = jwtUtil.generateToken(1L, "a@x.com", "a", "VOTER");
        String b = jwtUtil.generateToken(1L, "a@x.com", "a", "VOTER");
        assertNotEquals(jwtUtil.extractAllClaims(a).getId(), jwtUtil.extractAllClaims(b).getId());
    }

    @Test
    @DisplayName("authenticate() maps a valid token to an AuthenticatedUser principal")
    void authenticate_ValidToken() {
        String token = jwtUtil.generateToken(7L, "admin@civicvote.com", "admin", "ADMIN");
        AuthenticatedUser user = jwtUtil.authenticate(token).orElseThrow();
        assertEquals(7L, user.getUserId());
        assertTrue(user.isAdmin());
    }

    @Test
    @DisplayName("Expired token is rejected")
    void expiredToken_Rejected() {
        JwtUtil shortLived = new JwtUtil(TestJwt.SECRET, -1000, TestJwt.ISSUER);
        String token = shortLived.generateToken(1L, "a@x.com", "a", "VOTER");
        assertFalse(jwtUtil.isTokenValid(token));
    }

    @Test
    @DisplayName("Token with tampered payload/signature is rejected")
    void tamperedToken_Rejected() {
        String token = jwtUtil.generateToken(1L, "a@x.com", "a", "VOTER");
        String tampered = token.substring(0, token.length() - 3) + "abc";
        assertFalse(jwtUtil.isTokenValid(tampered));
        assertTrue(jwtUtil.authenticate(tampered).isEmpty());
    }

    @Test
    @DisplayName("Token from a different issuer is rejected")
    void wrongIssuer_Rejected() {
        JwtUtil otherIssuer = new JwtUtil(TestJwt.SECRET, EXPIRATION_MS, "evil-issuer");
        String token = otherIssuer.generateToken(1L, "a@x.com", "a", "ADMIN");
        assertFalse(jwtUtil.isTokenValid(token));
    }

    @Test
    @DisplayName("Garbage input is rejected without throwing")
    void garbage_Rejected() {
        assertFalse(jwtUtil.isTokenValid("not.a.jwt"));
        assertFalse(jwtUtil.isTokenValid(""));
    }
}
