package com.civicvote.result.integration;

import com.civicvote.result.client.ElectionServiceClient;
import com.civicvote.result.client.dto.CandidateDto;
import com.civicvote.result.contract.Contract;
import com.civicvote.result.repository.ResultRepository;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Result Service as PROVIDER of post-record-vote.json and as CONSUMER of the Election Service contracts.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Result Service — provider + consumer contract tests")
class ResultContractIT {

    static final WireMockServer ELECTION = new WireMockServer(options().dynamicPort());
    static { ELECTION.start(); }

    @DynamicPropertySource
    static void discovery(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances[ELECTION-SERVICE][0].uri", () -> ELECTION.baseUrl());
    }

    @AfterAll
    static void stop() { ELECTION.stop(); }

    @Autowired private MockMvc mvc;
    @Autowired private ElectionServiceClient electionClient;
    @Autowired private ResultRepository results;
    @Value("${app.internal-api-key}") private String internalKey;

    @Test
    @DisplayName("PROVIDER post-record-vote.json: the contract request is accepted and the tally stored")
    void recordVoteProvider() throws Exception {
        Contract c = Contract.load("result-service/post-record-vote.json");
        MvcResult r = mvc.perform(request(HttpMethod.valueOf(c.method()), c.path(Map.of()))
                .header("X-Internal-Api-Key", internalKey)
                .contentType(MediaType.APPLICATION_JSON).content(c.requestBodyJson())).andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(c.responseStatus());
        c.assertResponseMatches(r.getResponse().getContentAsString());
        assertThat(results.findByElectionIdAndCandidateId(1L, 10L)).isPresent();
    }

    @Test
    @DisplayName("CONSUMER get-candidates.json + get-election-status.json deserialise into Result's DTOs")
    void electionContractsConsumer() {
        Contract candidates = Contract.load("election-service/get-candidates.json");
        Contract status = Contract.load("election-service/get-election-status.json");
        ELECTION.stubFor(get(urlEqualTo(candidates.path(Map.of("electionId", 1)))).willReturn(okJson(candidates.responseBodyJson())));
        ELECTION.stubFor(get(urlEqualTo(status.path(Map.of("electionId", 1)))).willReturn(okJson(status.responseBodyJson())));

        assertThat(electionClient.getCandidates(1L).getData())
                .extracting(CandidateDto::getCandidateName).containsExactly("Alice", "Bob");
        assertThat(electionClient.getElectionStatus(1L).getData().getStatus()).isEqualTo("ACTIVE");
    }
}
