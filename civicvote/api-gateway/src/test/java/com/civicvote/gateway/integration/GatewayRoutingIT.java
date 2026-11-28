package com.civicvote.gateway.integration;

import com.civicvote.gateway.TestJwt;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.ArrayList;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration: the real API Gateway on a random port, with the microservices replaced by WireMock servers
 * registered in (simple) service discovery. ELECTION-SERVICE has TWO instances to prove load balancing;
 * VOTING-SERVICE points at a closed port to prove the circuit-breaker fallback.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "eureka.client.enabled=false")
@AutoConfigureWebTestClient
@DisplayName("API Gateway — integration: secure routing, load balancing, fallback")
class GatewayRoutingIT {

    static final WireMockServer ELECTION_1 = new WireMockServer(options().dynamicPort());
    static final WireMockServer ELECTION_2 = new WireMockServer(options().dynamicPort());
    static final WireMockServer AUTH = new WireMockServer(options().dynamicPort());
    static final WireMockServer RESULT = new WireMockServer(options().dynamicPort());
    static {
        ELECTION_1.start();
        ELECTION_2.start();
        AUTH.start();
        RESULT.start();
    }

    @DynamicPropertySource
    static void discovery(DynamicPropertyRegistry r) {
        r.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][0].uri", ELECTION_1::baseUrl);
        r.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][1].uri", ELECTION_2::baseUrl);
        r.add("spring.cloud.discovery.client.simple.instances[AUTH-SERVICE][0].uri", AUTH::baseUrl);
        r.add("spring.cloud.discovery.client.simple.instances[RESULT-SERVICE][0].uri", RESULT::baseUrl);
        r.add("spring.cloud.discovery.client.simple.instances[VOTING-SERVICE][0].uri", () -> "http://localhost:1");
    }

    @AfterAll
    static void stop() {
        List.of(ELECTION_1, ELECTION_2, AUTH, RESULT).forEach(WireMockServer::stop);
    }

    @Autowired private WebTestClient web;

    @BeforeEach
    void stubs() {
        for (WireMockServer s : List.of(ELECTION_1, ELECTION_2, AUTH, RESULT)) {
            s.resetAll();
            s.stubFor(any(anyUrl()).willReturn(okJson("{\"success\":true,\"status\":200}")));
        }
    }

    private List<LoggedRequest> electionRequests() {
        List<LoggedRequest> all = new ArrayList<>(ELECTION_1.findAll(anyRequestedFor(anyUrl())));
        all.addAll(ELECTION_2.findAll(anyRequestedFor(anyUrl())));
        return all;
    }

    @Test
    @DisplayName("401 codes: TOKEN_MISSING / TOKEN_EXPIRED / TOKEN_INVALID (refresh token) + WWW-Authenticate")
    void jwtErrorHandling() {
        web.get().uri("/elections").exchange().expectStatus().isUnauthorized()
                .expectHeader().valueMatches("WWW-Authenticate", "Bearer realm=.*")
                .expectBody().jsonPath("$.code").isEqualTo("TOKEN_MISSING");

        web.get().uri("/elections").header("Authorization", "Bearer " + TestJwt.token(1L, "ADMIN", "access", -5_000))
                .exchange().expectStatus().isUnauthorized()
                .expectHeader().valueMatches("WWW-Authenticate", ".*expired.*")
                .expectBody().jsonPath("$.code").isEqualTo("TOKEN_EXPIRED");

        web.get().uri("/elections").header("Authorization", "Bearer " + TestJwt.token(1L, "ADMIN", "refresh", 60_000))
                .exchange().expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.code").isEqualTo("TOKEN_INVALID");

        assertThat(electionRequests()).isEmpty();          // nothing reached the service
    }

    @Test
    @DisplayName("Routing: /api prefix rewritten; forged identity headers replaced by verified ones; correlation id added")
    void secureRouting() {
        web.get().uri("/api/elections?size=1")
                .header("Authorization", TestJwt.bearer(42L, "VOTER"))
                .header("X-User-Role", "ADMIN")                 // forged by the client
                .header("X-Internal-Api-Key", "guess")          // forged by the client
                .exchange().expectStatus().isOk()
                .expectHeader().exists("X-Correlation-Id");

        assertThat(electionRequests()).singleElement().satisfies(req -> {
            assertThat(req.getUrl()).isEqualTo("/elections?size=1");
            assertThat(req.getHeader("X-User-Role")).isEqualTo("VOTER");
            assertThat(req.getHeader("X-User-Id")).isEqualTo("42");
            assertThat(req.containsHeader("X-Internal-Api-Key")).isFalse();
            assertThat(req.getHeader("X-Correlation-Id")).isNotBlank();
            assertThat(req.getHeader("Authorization")).startsWith("Bearer ");
        });
    }

    @Test
    @DisplayName("Client-side load balancing: 10 requests are spread across BOTH Election instances")
    void loadBalancing() {
        for (int i = 0; i < 10; i++) {
            web.get().uri("/elections").header("Authorization", TestJwt.bearer(1L, "ADMIN")).exchange().expectStatus().isOk();
        }
        int one = ELECTION_1.findAll(anyRequestedFor(anyUrl())).size();
        int two = ELECTION_2.findAll(anyRequestedFor(anyUrl())).size();
        assertThat(one + two).isEqualTo(10);
        assertThat(one).as("instance 1 requests").isPositive();
        assertThat(two).as("instance 2 requests").isPositive();
    }

    @Test
    @DisplayName("Internal endpoint /results/vote is blocked at the edge (403) and never forwarded")
    void internalEndpointBlocked() {
        web.post().uri("/results/vote").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"electionId\":1,\"candidateId\":1}")
                .exchange().expectStatus().isForbidden();
        assertThat(RESULT.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("Public endpoints (login/refresh) are routed without a token")
    void publicEndpoints() {
        web.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isOk();
        web.post().uri("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isOk();
        assertThat(AUTH.findAll(anyRequestedFor(anyUrl()))).extracting(LoggedRequest::getUrl)
                .containsExactly("/auth/login", "/auth/refresh");
    }

    @Test
    @DisplayName("Service down -> circuit-breaker fallback answers JSON 503 SERVICE_UNAVAILABLE")
    void circuitBreakerFallback() {
        web.get().uri("/votes/me").header("Authorization", TestJwt.bearer(7L, "VOTER"))
                .exchange().expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.message").value(m -> assertThat((String) m).contains("VOTING-SERVICE"));
    }
}
