package com.civicvote.auth.integration;

import com.civicvote.auth.entity.OtpChallenge;
import com.civicvote.auth.repository.OtpChallengeRepository;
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

import java.util.Map;
import java.util.UUID;

import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** End-to-end passwordless sign-in against the real Auth Service and PostgreSQL. */
@SpringBootTest(properties = {"eureka.client.enabled=false", "app.otp.expose-in-response=true"})
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Auth Service — integration: OTP (one-time code) sign-in")
class OtpFlowIT {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private OtpChallengeRepository challenges;
    @Autowired private UserRepository users;
    @Autowired private JwtUtil jwtUtil;

    private record Res(int status, JsonNode body) {}

    private Res post(String url, Object body) throws Exception {
        MvcResult r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andReturn();
        return new Res(r.getResponse().getStatus(), json.readTree(r.getResponse().getContentAsString()));
    }

    private String newVoter() throws Exception {
        String u = "otp_" + UUID.randomUUID().toString().substring(0, 8);
        assertThat(post("/auth/register", Map.of("username", u, "email", u + "@civicvote.edu", "password", "VoterPass123!")).status()).isEqualTo(201);
        return u + "@civicvote.edu";
    }

    @Test
    @DisplayName("Request -> code stored hashed -> verify issues access+refresh tokens -> code is single-use")
    void fullFlow() throws Exception {
        String email = newVoter();
        Res requested = post("/auth/otp/request", Map.of("email", email));
        assertThat(requested.status()).isEqualTo(202);
        String code = requested.body().at("/data/devCode").asText();
        assertThat(code).matches("\\d{6}");

        Long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        OtpChallenge stored = challenges.findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(userId).orElseThrow();
        assertThat(stored.getCodeHash()).startsWith("$2a$").doesNotContain(code);

        Res verified = post("/auth/otp/verify", Map.of("email", email, "code", code));
        assertThat(verified.status()).isEqualTo(200);
        String access = verified.body().at("/data/token").asText();
        assertThat(jwtUtil.extractType(access)).isEqualTo("access");
        assertThat(verified.body().at("/data/refreshToken").asText()).isNotBlank();
        assertThat(mvc.perform(get("/auth/me").header("Authorization", "Bearer " + access)).andReturn()
                .getResponse().getStatus()).isEqualTo(200);

        assertThat(post("/auth/otp/verify", Map.of("email", email, "code", code)).status()).isEqualTo(401);   // single use
    }

    @Test
    @DisplayName("Wrong codes are counted in the database (no rollback) and lock the code after 5 tries")
    void bruteForceProtection() throws Exception {
        String email = newVoter();
        String code = post("/auth/otp/request", Map.of("email", email)).body().at("/data/devCode").asText();
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 1; i <= 4; i++) {
            Res r = post("/auth/otp/verify", Map.of("email", email, "code", wrong));
            assertThat(r.status()).isEqualTo(401);
            assertThat(r.body().path("message").asText()).contains((5 - i) + " attempt");
        }
        assertThat(post("/auth/otp/verify", Map.of("email", email, "code", wrong)).status()).isEqualTo(429);
        Long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        assertThat(challenges.findTopByUserIdOrderByCreatedAtDesc(userId).orElseThrow().getAttempts()).isEqualTo(5);
        assertThat(post("/auth/otp/verify", Map.of("email", email, "code", code)).status()).isEqualTo(429);  // locked
    }

    @Test
    @DisplayName("Resend cooldown 429; unknown e-mail gets the same 202 answer without a code; bad input 400")
    void cooldownEnumerationValidation() throws Exception {
        String email = newVoter();
        assertThat(post("/auth/otp/request", Map.of("email", email)).status()).isEqualTo(202);
        assertThat(post("/auth/otp/request", Map.of("email", email)).status()).isEqualTo(429);

        Res ghost = post("/auth/otp/request", Map.of("email", "nobody_" + UUID.randomUUID() + "@x.edu"));
        assertThat(ghost.status()).isEqualTo(202);
        assertThat(ghost.body().at("/data/devCode").isMissingNode()).isTrue();

        assertThat(post("/auth/otp/verify", Map.of("email", email, "code", "12ab")).status()).isEqualTo(400);
    }
}
