package com.civicvote.election.integration;

import com.civicvote.election.contract.Contract;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.repository.ElectionRepository;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.http.HttpMethod.valueOf;

/**
 * PROVIDER side of the contracts in civicvote/contracts/election-service/.
 * The real Election Service must return what Voting & Result services rely on.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Election Service — provider contract tests")
class ElectionContractProviderIT {

    @Autowired private MockMvc mvc;
    @Autowired private ElectionRepository elections;
    private long electionId;

    @BeforeEach
    void seed() {
        Election e = new Election();
        e.setTitle("Contract " + UUID.randomUUID());
        e.setStartDate(LocalDateTime.now().minusHours(1));
        e.setEndDate(LocalDateTime.now().plusDays(1));
        e.addCandidate(new Candidate("Alice", "Tech Party", e));
        e.addCandidate(new Candidate("Bob", "Green Party", e));
        electionId = elections.saveAndFlush(e).getId();
    }

    private MvcResult call(Contract c) throws Exception {
        return mvc.perform(request(valueOf(c.method()), c.path(Map.of("electionId", electionId)))).andReturn();
    }

    @Test
    @DisplayName("GET /elections/{id}/status honours get-election-status.json (no auth needed for services)")
    void electionStatusContract() throws Exception {
        Contract contract = Contract.load("election-service/get-election-status.json");
        MvcResult r = call(contract);
        assertThat(r.getResponse().getStatus()).isEqualTo(contract.responseStatus());
        contract.assertResponseMatches(r.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("GET /elections/{id}/candidates honours get-candidates.json")
    void candidatesContract() throws Exception {
        Contract contract = Contract.load("election-service/get-candidates.json");
        MvcResult r = call(contract);
        assertThat(r.getResponse().getStatus()).isEqualTo(contract.responseStatus());
        contract.assertResponseMatches(r.getResponse().getContentAsString());
    }
}
