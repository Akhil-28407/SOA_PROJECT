package com.civicvote.voting.integration;

import com.civicvote.voting.client.ElectionServiceClient;
import com.civicvote.voting.client.ResultServiceClient;
import com.civicvote.voting.client.dto.CandidateDto;
import com.civicvote.voting.client.dto.ElectionStatusDto;
import com.civicvote.voting.contract.Contract;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * CONSUMER side of the contracts: the Voting Service's real OpenFeign clients are run against WireMock
 * stubs that serve exactly the contract examples. Proves Voting can parse what providers promise and
 * sends exactly what providers expect (and nothing forbidden).
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Voting Service — consumer contract tests (OpenFeign vs contract stubs)")
class VotingContractConsumerIT {

    static final WireMockServer PROVIDER = new WireMockServer(options().dynamicPort());
    static { PROVIDER.start(); }

    @DynamicPropertySource
    static void discovery(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][0].uri", () -> PROVIDER.baseUrl());
        registry.add("spring.cloud.discovery.client.simple.instances[RESULT-SERVICE][0].uri", () -> PROVIDER.baseUrl());
    }

    @AfterAll
    static void stop() { PROVIDER.stop(); }

    @Autowired private ElectionServiceClient electionClient;
    @Autowired private ResultServiceClient resultClient;
    @Value("${app.internal-api-key}") private String internalKey;

    @Test
    @DisplayName("get-election-status.json: request path matches and the response deserialises")
    void electionStatus() {
        Contract c = Contract.load("election-service/get-election-status.json");
        PROVIDER.stubFor(request(c.method(), urlEqualTo(c.path(Map.of("electionId", 1)))).willReturn(okJson(c.responseBodyJson())));

        ElectionStatusDto dto = electionClient.getElectionStatus(1L).getData();

        assertThat(dto.getElectionId()).isEqualTo(1L);
        assertThat(dto.getStatus()).isEqualTo("ACTIVE");
        PROVIDER.verify(getRequestedFor(urlEqualTo("/elections/1/status")));
    }

    @Test
    @DisplayName("get-candidates.json: candidate list deserialises with ids and names")
    void candidates() {
        Contract c = Contract.load("election-service/get-candidates.json");
        PROVIDER.stubFor(request(c.method(), urlEqualTo(c.path(Map.of("electionId", 1)))).willReturn(okJson(c.responseBodyJson())));

        List<CandidateDto> list = electionClient.getCandidates(1L).getData();

        assertThat(list).extracting(CandidateDto::getCandidateId, CandidateDto::getCandidateName)
                .containsExactly(tuple(10L, "Alice"), tuple(11L, "Bob"));
    }

    @Test
    @DisplayName("post-record-vote.json: sends internal key + anonymous body only")
    void recordVote() {
        Contract c = Contract.load("result-service/post-record-vote.json");
        PROVIDER.stubFor(request(c.method(), urlEqualTo(c.path(Map.of()))).willReturn(okJson(c.responseBodyJson())));

        resultClient.recordVote(Map.of("electionId", 1L, "candidateId", 10L));

        LoggedRequest sent = PROVIDER.findAll(postRequestedFor(urlEqualTo("/results/vote"))).get(0);
        assertThat(c.requiredRequestHeaders()).allSatisfy(h -> assertThat(sent.getHeader(h)).as("header " + h).isNotBlank());
        assertThat(sent.getHeader("X-Internal-Api-Key")).isEqualTo(internalKey);
        c.assertRequestMatches(sent.getBodyAsString());
    }

    private static org.assertj.core.groups.Tuple tuple(Object... values) {
        return org.assertj.core.groups.Tuple.tuple(values);
    }
}
