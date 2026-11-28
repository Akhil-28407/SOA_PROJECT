package com.civicvote.result.integration;

import com.civicvote.result.TestJwt;
import com.civicvote.result.contract.Contract;
import com.civicvote.result.dto.VoteEvent;
import com.civicvote.result.entity.Result;
import com.civicvote.result.repository.ResultRepository;
import com.civicvote.result.service.ResultService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Result Service — integration: atomic tally, internal auth, visibility, degradation")
class ResultFlowIT {

    static final WireMockServer ELECTION = new WireMockServer(options().dynamicPort());
    static { ELECTION.start(); }

    @DynamicPropertySource
    static void discovery(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][0].uri", () -> ELECTION.baseUrl());
    }

    @AfterAll
    static void stop() { ELECTION.stop(); }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ResultService resultService;
    @Autowired private ResultRepository results;
    @Value("${app.internal-api-key}") private String internalKey;

    private final Contract statusContract = Contract.load("election-service/get-election-status.json");
    private final Contract candidatesContract = Contract.load("election-service/get-candidates.json");
    private long electionId;

    @BeforeEach
    void stubs() {
        electionId = ThreadLocalRandom.current().nextLong(1_000, 1_000_000);
        ELECTION.resetAll();
        stubStatus("ACTIVE");
        ELECTION.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathMatching("/elections/\\d+/candidates"))
                .willReturn(okJson(candidatesContract.responseBodyJson())));
    }

    private void stubStatus(String status) {
        ELECTION.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathMatching("/elections/\\d+/status"))
                .willReturn(okJson(statusContract.responseBodyJson().replace("\"ACTIVE\"", "\"" + status + "\""))));
    }

    private JsonNode getResults(String bearer) throws Exception {
        MvcResult r = mvc.perform(get("/results/" + electionId).header("Authorization", bearer)).andReturn();
        JsonNode body = json.readTree(r.getResponse().getContentAsString());
        ((com.fasterxml.jackson.databind.node.ObjectNode) body).put("_http", r.getResponse().getStatus());
        return body;
    }

    @Test
    @DisplayName("200 concurrent tally increments from 8 threads -> exactly 200 (atomic upsert, no lost updates)")
    void concurrentIncrementsAreAtomic() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                tasks.add(() -> { resultService.recordVote(new VoteEvent(electionId, 10L)); return null; });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }
        assertThat(results.findByElectionIdAndCandidateId(electionId, 10L)).get()
                .extracting(Result::getVoteCount).isEqualTo(200L);
    }

    @Test
    @DisplayName("Internal endpoint: key -> 200, no credentials -> 401, user JWT (even ADMIN) -> 403")
    void internalEndpointProtection() throws Exception {
        String body = "{\"electionId\":" + electionId + ",\"candidateId\":10}";
        assertThat(mvc.perform(post("/results/vote").header("X-Internal-Api-Key", internalKey)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mvc.perform(post("/results/vote").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(post("/results/vote").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(results.findByElectionIdAndCandidateId(electionId, 10L)).get().extracting(Result::getVoteCount).isEqualTo(1L);
    }

    @Test
    @DisplayName("Visibility: VOTER 403 while ACTIVE, 200 once CLOSED (zero-vote candidates included)")
    void resultVisibility() throws Exception {
        resultService.recordVote(new VoteEvent(electionId, 10L));
        String voter = TestJwt.bearer(9L, "VOTER");

        assertThat(getResults(voter).path("_http").asInt()).isEqualTo(403);

        ELECTION.resetAll();
        stubStatus("CLOSED");
        ELECTION.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathMatching("/elections/\\d+/candidates"))
                .willReturn(okJson(candidatesContract.responseBodyJson())));
        JsonNode closed = getResults(voter);
        assertThat(closed.path("_http").asInt()).isEqualTo(200);
        assertThat(closed.path("data").findValuesAsText("candidateName")).containsExactly("Alice", "Bob");
        assertThat(closed.at("/data/0/percentage").asDouble()).isEqualTo(100.0);
        assertThat(closed.at("/data/1/voteCount").asLong()).isZero();
    }

    @Test
    @DisplayName("Election Service down: ADMIN still gets counts (graceful degradation); VOTER gets 503 (fail closed)")
    void degradation() throws Exception {
        resultService.recordVote(new VoteEvent(electionId, 10L));
        ELECTION.resetAll();
        ELECTION.stubFor(any(urlPathMatching("/elections/.*")).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        JsonNode admin = getResults(TestJwt.bearer(1L, "ADMIN"));
        assertThat(admin.path("_http").asInt()).isEqualTo(200);
        assertThat(admin.at("/data/0/candidateName").asText()).isEqualTo("Candidate #10");

        assertThat(getResults(TestJwt.bearer(9L, "VOTER")).path("_http").asInt()).isEqualTo(503);
    }
}
