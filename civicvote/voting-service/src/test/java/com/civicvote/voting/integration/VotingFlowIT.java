package com.civicvote.voting.integration;

import com.civicvote.voting.TestJwt;
import com.civicvote.voting.contract.Contract;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.ledger.VoteHasher;
import com.civicvote.voting.repository.VoteRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Integration: real Voting Service + PostgreSQL; Election & Result services are WireMock stubs reached
 * through service discovery (lb://SERVICE-ID) by the real OpenFeign clients with circuit breakers.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Voting Service — integration: inter-service calls, transactions, hash-chain ledger")
class VotingFlowIT {

    static final WireMockServer ELECTION = new WireMockServer(options().dynamicPort());
    static final WireMockServer RESULT = new WireMockServer(options().dynamicPort());
    static {
        ELECTION.start();
        RESULT.start();
    }

    @DynamicPropertySource
    static void discovery(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][0].uri", () -> ELECTION.baseUrl());
        registry.add("spring.cloud.discovery.client.simple.instances[RESULT-SERVICE][0].uri", () -> RESULT.baseUrl());
    }

    @AfterAll
    static void stop() {
        ELECTION.stop();
        RESULT.stop();
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private VoteRepository votes;
    @Autowired private VoteHasher hasher;
    @Autowired private JdbcTemplate jdbc;

    private final Contract statusContract = Contract.load("election-service/get-election-status.json");
    private final Contract candidatesContract = Contract.load("election-service/get-candidates.json");
    private final Contract tallyContract = Contract.load("result-service/post-record-vote.json");
    private long electionId;

    @BeforeEach
    void stubs() {
        electionId = ThreadLocalRandom.current().nextLong(1_000, 1_000_000);   // fresh hash chain per test
        ELECTION.resetAll();
        RESULT.resetAll();
        stubStatus("ACTIVE");
        ELECTION.stubFor(WireMock_get("/elections/\\d+/candidates")
                .willReturn(okJson(candidatesContract.responseBodyJson())));
        RESULT.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo("/results/vote"))
                .willReturn(okJson(tallyContract.responseBodyJson())));
    }

    private static com.github.tomakehurst.wiremock.client.MappingBuilder WireMock_get(String regex) {
        return com.github.tomakehurst.wiremock.client.WireMock.get(urlPathMatching(regex));
    }

    private void stubStatus(String status) {
        ELECTION.stubFor(WireMock_get("/elections/\\d+/status")
                .willReturn(okJson(statusContract.responseBodyJson().replace("\"ACTIVE\"", "\"" + status + "\""))));
    }

    private MvcResult vote(long userId, long candidateId) throws Exception {
        return mvc.perform(post("/votes").header("Authorization", TestJwt.bearer(userId, "VOTER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"electionId\":" + electionId + ",\"candidateId\":" + candidateId + "}")).andReturn();
    }

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Two votes form a SHA-256 chain in PostgreSQL; tallies sent anonymously with the internal key")
    void votesFormHashChain() throws Exception {
        MvcResult first = vote(101, 10);
        MvcResult second = vote(102, 11);
        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(second.getResponse().getStatus()).isEqualTo(201);

        List<Vote> chain = votes.findByElectionIdOrderByIdAsc(electionId);
        assertThat(chain).hasSize(2);
        assertThat(chain.get(0).getPreviousHash()).isEqualTo(hasher.genesisHash(electionId));
        assertThat(chain.get(1).getPreviousHash()).isEqualTo(chain.get(0).getVoteHash());
        assertThat(chain).allSatisfy(v -> assertThat(v.getVoteHash()).isEqualTo(hasher.hash(v)).matches("[0-9a-f]{64}"));
        assertThat(body(first).at("/data/receipt").asText()).isEqualTo(chain.get(0).getVoteHash());

        List<LoggedRequest> tallies = RESULT.findAll(postRequestedFor(urlEqualTo("/results/vote")));
        assertThat(tallies).hasSize(2).allSatisfy(req -> {
            assertThat(req.getHeader("X-Internal-Api-Key")).isNotBlank();
            tallyContract.assertRequestMatches(req.getBodyAsString());     // no voter identity leaves the service
        });
    }

    @Test
    @DisplayName("Second vote by the same voter -> 409, still exactly one row")
    void duplicateVote() throws Exception {
        assertThat(vote(201, 10).getResponse().getStatus()).isEqualTo(201);
        assertThat(vote(201, 11).getResponse().getStatus()).isEqualTo(409);
        assertThat(votes.countByElectionId(electionId)).isEqualTo(1);
    }

    @Test
    @DisplayName("Result Service fails -> 503 and the vote INSERT is rolled back; the voter can retry")
    void resultFailureRollsBack() throws Exception {
        RESULT.resetAll();
        RESULT.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo("/results/vote"))
                .willReturn(serverError()));

        MvcResult failed = vote(301, 10);
        assertThat(failed.getResponse().getStatus()).isEqualTo(503);
        assertThat(body(failed).path("message").asText()).contains("NOT recorded");
        assertThat(votes.countByElectionId(electionId)).isZero();          // transaction rolled back

        RESULT.resetAll();
        RESULT.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo("/results/vote"))
                .willReturn(okJson(tallyContract.responseBodyJson())));
        assertThat(vote(301, 10).getResponse().getStatus()).isEqualTo(201);
        assertThat(votes.countByElectionId(electionId)).isEqualTo(1);
    }

    @Test
    @DisplayName("Election Service connection reset -> 503 via circuit-breaker fallback, nothing stored")
    void electionServiceDown() throws Exception {
        ELECTION.resetAll();
        ELECTION.stubFor(WireMock_get("/elections/\\d+/status").willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        MvcResult r = vote(401, 10);
        assertThat(r.getResponse().getStatus()).isEqualTo(503);
        assertThat(body(r).path("message").asText()).contains("Election Service is currently unavailable");
        assertThat(votes.countByElectionId(electionId)).isZero();
    }

    @Test
    @DisplayName("Remote 404 from Election Service is propagated as 404 with the provider's message")
    void electionNotFoundPropagates() throws Exception {
        ELECTION.resetAll();
        ELECTION.stubFor(WireMock_get("/elections/\\d+/status").willReturn(aResponse().withStatus(404)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"success\":false,\"status\":404,\"message\":\"Election not found with id: 7\"}")));

        MvcResult r = vote(501, 10);
        assertThat(r.getResponse().getStatus()).isEqualTo(404);
        assertThat(body(r).path("message").asText()).isEqualTo("Election not found with id: 7");
    }

    @Test
    @DisplayName("CLOSED election -> 422; candidate of another election -> 422")
    void businessRules() throws Exception {
        assertThat(vote(601, 99).getResponse().getStatus()).isEqualTo(422);
        ELECTION.resetAll();
        stubStatus("CLOSED");
        assertThat(vote(602, 10).getResponse().getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("Audit detects a ballot edited directly in PostgreSQL at the exact vote")
    void auditDetectsTampering() throws Exception {
        vote(701, 10);
        vote(702, 11);
        vote(703, 10);
        String admin = TestJwt.bearer(1L, "ADMIN");
        assertThat(body(mvc.perform(get("/votes/audit/" + electionId).header("Authorization", admin)).andReturn())
                .at("/data/chainValid").asBoolean()).isTrue();

        long secondId = votes.findByElectionIdOrderByIdAsc(electionId).get(1).getId();
        jdbc.update("UPDATE votes SET candidate_id = 10 WHERE id = ?", secondId);   // attacker moves ballot 2 (cand 11) to cand 10

        JsonNode report = body(mvc.perform(get("/votes/audit/" + electionId).header("Authorization", admin)).andReturn()).path("data");
        assertThat(report.path("chainValid").asBoolean()).isFalse();
        assertThat(report.path("firstInvalidVoteId").asLong()).isEqualTo(secondId);
        assertThat(report.path("verifiedVotes").asLong()).isEqualTo(1);
    }

    @Test
    @DisplayName("Security: ADMIN may not vote (403); expired token -> 401 TOKEN_EXPIRED")
    void security() throws Exception {
        MvcResult adminVote = mvc.perform(post("/votes").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"electionId\":" + electionId + ",\"candidateId\":10}")).andReturn();
        assertThat(adminVote.getResponse().getStatus()).isEqualTo(403);

        MvcResult expired = mvc.perform(get("/votes/me").header("Authorization",
                "Bearer " + TestJwt.token(5L, "VOTER", "access", -10_000))).andReturn();
        assertThat(expired.getResponse().getStatus()).isEqualTo(401);
        assertThat(body(expired).path("code").asText()).isEqualTo("TOKEN_EXPIRED");
    }
}
