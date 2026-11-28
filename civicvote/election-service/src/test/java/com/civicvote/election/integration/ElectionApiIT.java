package com.civicvote.election.integration;

import com.civicvote.election.TestJwt;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.repository.CandidateRepository;
import com.civicvote.election.repository.ElectionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.AutoConfigureEmbeddedDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseProvider.ZONKY;
import static io.zonky.test.db.AutoConfigureEmbeddedDatabase.DatabaseType.POSTGRES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * Integration tests: full Spring Boot context + real security filter chain + REAL PostgreSQL (embedded).
 * Verifies what unit tests with mocks cannot: SQL, constraints, cascades, query methods and locking.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureEmbeddedDatabase(type = POSTGRES, provider = ZONKY)
@DisplayName("Election Service — integration (Spring Boot + PostgreSQL)")
class ElectionApiIT {

    private static final String ADMIN = TestJwt.bearer(1L, "ADMIN");
    private static final String VOTER = TestJwt.bearer(2L, "VOTER");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ElectionRepository elections;
    @Autowired private CandidateRepository candidates;

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private long createElection(LocalDateTime start, LocalDateTime end) throws Exception {
        MvcResult r = mvc.perform(post("/elections").header("Authorization", ADMIN).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", "IT " + UUID.randomUUID(), "description", "integration",
                        "startDate", start.toString(), "endDate", end.toString())))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        assertThat(r.getResponse().getHeader("Location")).matches(".*/elections/\\d+$");
        return body(r).at("/data/electionId").asLong();
    }

    private long addCandidate(long electionId, String name) throws Exception {
        MvcResult r = mvc.perform(post("/elections/" + electionId + "/candidates").header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"candidateName\":\"" + name + "\"}")).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return body(r).at("/data/candidateId").asLong();
    }

    @Test
    @DisplayName("One-to-many relationship is persisted and read back with candidates (entity graph)")
    void createElectionWithCandidates() throws Exception {
        long id = createElection(LocalDateTime.now().minusMinutes(5), LocalDateTime.now().plusDays(1));
        addCandidate(id, "Alice");
        addCandidate(id, "Bob");

        JsonNode e = body(mvc.perform(get("/elections/" + id).header("Authorization", VOTER)).andReturn());
        assertThat(e.at("/data/status").asText()).isEqualTo("ACTIVE");
        assertThat(e.at("/data/candidateCount").asInt()).isEqualTo(2);
        assertThat(e.at("/data/candidates").findValuesAsText("candidateName")).containsExactly("Alice", "Bob");
        assertThat(candidates.findByElectionIdOrderByIdAsc(id)).extracting(Candidate::getName).containsExactly("Alice", "Bob");
    }

    @Test
    @DisplayName("PATCH updates only the given field and increments the @Version column in the database")
    void patchIncrementsVersion() throws Exception {
        long id = createElection(LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));
        long before = elections.findById(id).orElseThrow().getVersion();

        JsonNode r = body(mvc.perform(patch("/elections/" + id).header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"patched\"}")).andReturn());

        Election stored = elections.findById(id).orElseThrow();
        assertThat(stored.getDescription()).isEqualTo("patched");
        assertThat(stored.getTitle()).startsWith("IT ");
        assertThat(stored.getVersion()).isEqualTo(before + 1);
        assertThat(r.at("/data/version").asLong()).isEqualTo(stored.getVersion());
    }

    @Test
    @DisplayName("Optimistic locking: saving a stale copy fails instead of overwriting (lost update prevented)")
    void optimisticLocking() throws Exception {
        long id = createElection(LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));
        Election adminA = elections.findById(id).orElseThrow();
        Election adminB = elections.findById(id).orElseThrow();   // both read version N

        adminA.setDescription("edit by A");
        elections.saveAndFlush(adminA);                             // version N -> N+1

        adminB.setDescription("edit by B");
        assertThatThrownBy(() -> elections.saveAndFlush(adminB))    // still carries version N
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(elections.findById(id).orElseThrow().getDescription()).isEqualTo("edit by A");
    }

    @Test
    @DisplayName("DELETE cascades to candidates (CascadeType.ALL + orphanRemoval)")
    void deleteCascades() throws Exception {
        long id = createElection(LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));
        addCandidate(id, "Alice");
        addCandidate(id, "Bob");
        assertThat(candidates.countByElectionId(id)).isEqualTo(2);

        assertThat(mvc.perform(delete("/elections/" + id).header("Authorization", ADMIN)).andReturn()
                .getResponse().getStatus()).isEqualTo(204);
        assertThat(elections.existsById(id)).isFalse();
        assertThat(candidates.countByElectionId(id)).isZero();
        assertThat(mvc.perform(get("/elections/" + id).header("Authorization", VOTER)).andReturn()
                .getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("Database unique constraint rejects a duplicate candidate even if the service check is bypassed")
    void databaseUniqueConstraint() throws Exception {
        long id = createElection(LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(2));
        addCandidate(id, "Alice");
        Election election = elections.findById(id).orElseThrow();

        assertThatThrownBy(() -> candidates.saveAndFlush(new Candidate("Alice", null, election)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("JPQL status queries: ?status=CLOSED returns closed elections only; CLOSED is immutable (409)")
    void statusQueriesAndImmutability() throws Exception {
        Election closed = new Election();
        closed.setTitle("Closed " + UUID.randomUUID());
        closed.setStartDate(LocalDateTime.now().minusDays(3));
        closed.setEndDate(LocalDateTime.now().minusDays(1));
        long closedId = elections.saveAndFlush(closed).getId();

        JsonNode page = body(mvc.perform(get("/elections?status=CLOSED&size=100").header("Authorization", VOTER)).andReturn());
        assertThat(page.at("/data/content").findValuesAsText("status")).isNotEmpty().allMatch("CLOSED"::equals);
        assertThat(page.at("/data/content").findValues("electionId")).extracting(JsonNode::asLong).contains(closedId);

        assertThat(mvc.perform(patch("/elections/" + closedId).header("Authorization", ADMIN)
                .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}")).andReturn()
                .getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("JWT expiration handling: expired -> 401 TOKEN_EXPIRED + WWW-Authenticate; refresh token -> TOKEN_INVALID")
    void tokenExpiryHandling() throws Exception {
        MvcResult expired = mvc.perform(get("/elections").header("Authorization",
                "Bearer " + TestJwt.token(1L, "ADMIN", "access", -60_000))).andReturn();
        assertThat(expired.getResponse().getStatus()).isEqualTo(401);
        assertThat(body(expired).at("/code").asText()).isEqualTo("TOKEN_EXPIRED");
        assertThat(expired.getResponse().getHeader("WWW-Authenticate")).contains("invalid_token").contains("expired");

        MvcResult refreshAsAccess = mvc.perform(get("/elections").header("Authorization",
                "Bearer " + TestJwt.token(1L, "ADMIN", "refresh", 60_000))).andReturn();
        assertThat(refreshAsAccess.getResponse().getStatus()).isEqualTo(401);
        assertThat(body(refreshAsAccess).at("/code").asText()).isEqualTo("TOKEN_INVALID");

        MvcResult missing = mvc.perform(get("/elections")).andReturn();
        assertThat(body(missing).at("/code").asText()).isEqualTo("TOKEN_MISSING");
    }
}
