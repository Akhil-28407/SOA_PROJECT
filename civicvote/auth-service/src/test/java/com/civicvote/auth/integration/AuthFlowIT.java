package com.civicvote.auth.integration;

import com.civicvote.auth.TestJwt;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.repository.UserRepository;
import com.civicvote.auth.security.JwtUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * End-to-end JWT lifecycle against the real Auth Service + PostgreSQL:
 * register -> login -> access protected API -> refresh (rotation) -> expiry & misuse handling.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Auth Service — integration: JWT generation, validation, expiration and refresh")
class AuthFlowIT {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private UserRepository users;
    @Autowired private JwtUtil jwtUtil;

    private record Result(int status, JsonNode body, String wwwAuthenticate) {}

    private Result call(MockHttpServletRequestBuilder req) throws Exception {
        MvcResult r = mvc.perform(req).andReturn();
        String text = r.getResponse().getContentAsString();
        return new Result(r.getResponse().getStatus(), text.isBlank() ? json.createObjectNode() : json.readTree(text),
                r.getResponse().getHeader("WWW-Authenticate"));
    }

    private MockHttpServletRequestBuilder postJson(String url, Object body) throws Exception {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private JsonNode register() throws Exception {
        String u = "it_" + UUID.randomUUID().toString().substring(0, 8);
        Result r = call(postJson("/auth/register", Map.of("username", u, "email", u + "@civicvote.edu", "password", "VoterPass123!")));
        assertThat(r.status()).isEqualTo(201);
        return r.body().path("data");
    }

    @Test
    @DisplayName("Bootstrap ADMIN exists and login issues an ACCESS + REFRESH token pair")
    void loginIssuesTokenPair() throws Exception {
        Result r = call(postJson("/auth/login", Map.of("email", "admin@civicvote.edu", "password", "AdminPass123!")));

        assertThat(r.status()).isEqualTo(200);
        JsonNode d = r.body().path("data");
        assertThat(d.path("role").asText()).isEqualTo("ADMIN");
        assertThat(jwtUtil.extractType(d.path("token").asText())).isEqualTo("access");
        assertThat(jwtUtil.extractType(d.path("refreshToken").asText())).isEqualTo("refresh");
        assertThat(d.path("refreshExpiresInMs").asLong()).isGreaterThan(d.path("expiresInMs").asLong());
        assertThat(users.findByEmailIgnoreCase("admin@civicvote.edu")).get().extracting(User::getLastLoginAt).isNotNull();
    }

    @Test
    @DisplayName("Registration stores a BCrypt hash (never the plain password) and a VOTER role")
    void registrationPersists() throws Exception {
        JsonNode d = register();
        User stored = users.findById(d.path("userId").asLong()).orElseThrow();
        assertThat(stored.getRole()).isEqualTo(Role.VOTER);
        assertThat(stored.getPassword()).startsWith("$2a$12$").doesNotContain("VoterPass123!");
    }

    @Test
    @DisplayName("Refresh rotates tokens; a refresh token is rejected as an access token and vice versa")
    void refreshFlowAndMisuse() throws Exception {
        JsonNode d = register();
        String access = d.path("token").asText(), refresh = d.path("refreshToken").asText();

        assertThat(call(get("/auth/me").header("Authorization", "Bearer " + access)).status()).isEqualTo(200);

        Result refreshed = call(postJson("/auth/refresh", Map.of("refreshToken", refresh)));
        assertThat(refreshed.status()).isEqualTo(200);
        assertThat(refreshed.body().at("/data/token").asText()).isNotBlank().isNotEqualTo(access);
        assertThat(refreshed.body().at("/data/refreshToken").asText()).isNotEqualTo(refresh);

        Result refreshAsAccess = call(get("/auth/me").header("Authorization", "Bearer " + refresh));
        assertThat(refreshAsAccess.status()).isEqualTo(401);
        assertThat(refreshAsAccess.body().path("code").asText()).isEqualTo("TOKEN_INVALID");

        Result accessAsRefresh = call(postJson("/auth/refresh", Map.of("refreshToken", access)));
        assertThat(accessAsRefresh.status()).isEqualTo(401);
    }

    @Test
    @DisplayName("Expired access token -> 401 TOKEN_EXPIRED with RFC 6750 WWW-Authenticate header")
    void expiredAccessToken() throws Exception {
        Result r = call(get("/auth/me").header("Authorization", "Bearer " + TestJwt.token(1L, "ADMIN", "access", -5_000)));
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.body().path("code").asText()).isEqualTo("TOKEN_EXPIRED");
        assertThat(r.body().path("message").asText()).contains("/auth/refresh");
        assertThat(r.wwwAuthenticate()).contains("error=\"invalid_token\"");
    }

    @Test
    @DisplayName("Expired refresh token -> 401 'sign in again'")
    void expiredRefreshToken() throws Exception {
        Result r = call(postJson("/auth/refresh", Map.of("refreshToken", TestJwt.token(1L, "ADMIN", "refresh", -5_000))));
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.body().path("message").asText()).contains("sign in again");
    }

    @Test
    @DisplayName("Role changes take effect at the next refresh (role is re-read from the database)")
    void promotionAppliesOnRefresh() throws Exception {
        JsonNode voter = register();
        String admin = call(postJson("/auth/login", Map.of("email", "admin@civicvote.edu", "password", "AdminPass123!")))
                .body().at("/data/token").asText();

        Result promote = call(patch("/users/" + voter.path("userId").asLong() + "/role").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"));
        assertThat(promote.status()).isEqualTo(200);

        Result refreshed = call(postJson("/auth/refresh", Map.of("refreshToken", voter.path("refreshToken").asText())));
        assertThat(refreshed.body().at("/data/role").asText()).isEqualTo("ADMIN");
        assertThat(jwtUtil.extractRole(refreshed.body().at("/data/token").asText())).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Disabled account can neither log in nor refresh (403)")
    void disabledAccount() throws Exception {
        JsonNode voter = register();
        User u = users.findById(voter.path("userId").asLong()).orElseThrow();
        u.setEnabled(false);
        users.saveAndFlush(u);

        assertThat(call(postJson("/auth/refresh", Map.of("refreshToken", voter.path("refreshToken").asText()))).status()).isEqualTo(403);
        assertThat(call(postJson("/auth/login", Map.of("email", u.getEmail(), "password", "VoterPass123!"))).status()).isEqualTo(403);
    }

    @Test
    @DisplayName("Role-based access: VOTER 403 on /users, ADMIN 200; database rejects duplicate e-mail (409)")
    void roleBasedAccessAndDuplicates() throws Exception {
        JsonNode voter = register();
        String admin = call(postJson("/auth/login", Map.of("email", "admin@civicvote.edu", "password", "AdminPass123!")))
                .body().at("/data/token").asText();

        assertThat(call(get("/users").header("Authorization", "Bearer " + voter.path("token").asText())).status()).isEqualTo(403);
        Result list = call(get("/users?size=100").header("Authorization", "Bearer " + admin));
        assertThat(list.status()).isEqualTo(200);
        assertThat(list.body().at("/data/content").findValuesAsText("email")).contains(voter.path("email").asText());

        Result dup = call(postJson("/auth/register", Map.of("username", "other_" + UUID.randomUUID().toString().substring(0, 6),
                "email", voter.path("email").asText(), "password", "VoterPass123!")));
        assertThat(dup.status()).isEqualTo(409);
    }
}
