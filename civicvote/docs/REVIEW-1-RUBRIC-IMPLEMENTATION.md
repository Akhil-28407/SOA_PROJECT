# Review 1: Architecture, Design & Initial Implementation

**Project:** CivicVote, a tamper-resistant digital election and vote-auditing system
**Stack:** Spring Boot 3.3, Spring Cloud 2023 (Eureka, Gateway, OpenFeign, Resilience4j), Spring Security and JWT, Spring Data JPA, PostgreSQL

This document maps each Review-1 rubric row to the implementation, names the code that proves it, and gives the command to demonstrate it live.

---

## 0. Summary for the panel

| # | Rubric (10-mark criterion) | What we implemented | Live proof |
|---|---|---|---|
| 1 | Modular microservices, reliable discovery, proper configuration, **robust error handling** | 6 independently deployable services. Eureka registration with health checks. Feign clients resolved through Eureka with **circuit breakers and fallbacks**. Gateway returns JSON 503/504 errors. Correlation IDs. | `demo.sh` Rubric 1; stop a service and watch the 503, the rollback and the circuit opening |
| 2 | Complete RESTful API, resource handling, **validation, status codes, standardised responses** | One `ApiResponse` envelope everywhere. Full CRUD with GET/POST/PUT/PATCH/DELETE. `201 + Location`. 400/401/403/404/405/409/415/422/503 mapped centrally. Bean Validation plus a custom `@ValidDateRange`. Pagination and filtering. | `demo.sh` Rubric 2 |
| 3 | JWT validation, **role-based authorization**, protected endpoints, security configuration | JWT signature, expiry and issuer checked at the gateway **and** in every service. URL rules plus `@PreAuthorize`. 4 security holes closed (§3.1). Internal service API key. CORS whitelist. BCrypt(12). | `demo.sh` Rubric 3 |
| 4 | Complete CRUD, entity relationships, query methods, **transaction management** | `@OneToMany`/`@ManyToOne`. Derived, JPQL and native queries. `@EntityGraph`. `@Version` optimistic locking. Atomic upsert. `readOnly` transactions. Rollback on downstream failure. **SHA-256 hash-chained vote ledger.** | `demo.sh` Rubric 4; `DEMO_TAMPER=1 ./demo.sh` |
| 5 | Clear responsibilities, meaningful commits, branch management, conflict resolution | `CONTRIBUTING.md` (ownership table, Git-flow, commit convention, conflict procedure). GitHub Actions CI. PR and issue templates. Build output removed from Git. | GitHub → Actions / PRs / Insights → Contributors |

**Verification:** 106 automated tests (57 before this work), 0 failures. A 41-step live end-to-end demo passes with 0 failures. Failure tests were also run live: the result service down, the election service down, and the circuit breaker opening.

---

## Architecture

```
   Browser / curl
        │  HTTPS-ready, CORS whitelist, X-Correlation-Id assigned
        ▼
 ┌──────────────────┐   1. strip forged X-User-* / X-Internal-* headers
 │   API GATEWAY    │   2. block internal endpoints (/results/vote) → 403
 │  :8080           │   3. verify JWT (signature + expiry + issuer) → 401
 └────────┬─────────┘   4. route lb://SERVICE-ID via Eureka, retry idempotent GETs
          │
 ┌────────┼───────────────┬────────────────────┬─────────────────────┐
 ▼        ▼               ▼                    ▼                     │
AUTH     ELECTION       VOTING ──Feign+CB──► ELECTION (status, candidates)
:8081    :8082          :8083  ──Feign+CB──► RESULT  (/results/vote + internal API key)
 │        │               │                    RESULT :8084 ──Feign+CB──► ELECTION
 ▼        ▼               ▼                    ▼
civicvote_auth  _election  _voting (hash-chain)  _result      ← database-per-service (PostgreSQL)

            EUREKA :8761  ← every service registers, heartbeats every 10s and reports /actuator/health
```

Each service owns its own database. There are no cross-service joins, and services communicate only through REST APIs. This is the **database-per-service** pattern.

---

## 1. Microservices Design & Service Discovery

### What we implemented
| Concern | Implementation | File |
|---|---|---|
| Decomposition by business capability | auth (identity), election (elections and candidates), voting (ballots and ledger), result (tallies), gateway (edge), eureka (registry) | `civicvote/*-service` |
| Registration | `@EnableDiscoveryClient`. Unique `instance-id`. Heartbeat every 10s, lease expires after 30s | `*/application.yml` → `eureka.instance` |
| **Health-aware discovery** | `eureka.client.healthcheck.enabled=true` + Actuator. If a service's DB goes down, the service reports DOWN to Eureka and the gateway stops routing to it | `application.yml` |
| Fast failure detection | Eureka evicts dead instances every 5s. Gateway re-fetches the registry every 5s | `eureka-server/application.yml` |
| Discovery-based calls | `@FeignClient(name="ELECTION-SERVICE")` and `uri: lb://…`. No hard-coded hosts or ports, client-side load balancing | `voting-service/.../client/*` |
| **Circuit breaker** | Resilience4j on every Feign method: opens at a 50% failure rate over 5+ calls, stays open 15s, then half-open with 3 trial calls. Business errors (404/422) are *ignored* so they don't trip it | `voting-service/application.yml`, `result-service/application.yml` |
| **Fallbacks** | Voting **fails closed** (no vote without verification, returns 503). Results **degrade gracefully** (served with generic candidate names when Election Service is down) | `*ClientFallbackFactory.java` |
| Error translation | `FeignErrorDecoder` maps a remote 404 to our 404, 400/409/422 to 422, other failures to 503, and keeps the remote message | `client/FeignErrorDecoder.java` |
| Gateway errors | No instance → 503, connection refused → 503, timeout → 504. All JSON | `api-gateway/.../JsonErrorWebExceptionHandler.java` |
| Traceability | Gateway assigns `X-Correlation-Id`. Feign forwards it, so one request can be traced across all service logs | `LoggingFilter.java`, `FeignConfig.java` |
| Configuration | Every secret or host comes from an env var with a dev default (`DB_*`, `JWT_SECRET`, `INTERNAL_API_KEY`, `EUREKA_HOST`, `CORS_ALLOWED_ORIGINS`, `BOOTSTRAP_ADMIN_*`) | `application.yml` |

### Verified live
- Result service stopped → `POST /votes` returns **503** *"Result Service is currently unavailable. Your vote was NOT recorded"*. The DB vote count stays at 2, so **the vote insert was rolled back**. After the restart the same voter votes successfully (201).
- Election service stopped → voting returns **503** (fails closed). Admin results still return **200** with *"Candidate #1"* labels (graceful degradation). Gateway → **503** JSON.
- After repeated failures the log shows `CircuitBreaker 'ElectionServiceClientgetElectionStatusLong' is OPEN`, and calls fail fast in about 8 ms.

### Talking points
- *Why Eureka?* Instances come and go. Clients ask the registry instead of hard-coding addresses, and the load balancer spreads calls across instances.
- *Why a circuit breaker?* Without one, a dead dependency makes every caller wait for timeouts and threads pile up (cascading failure). An open circuit fails fast and gives the dependency time to recover.
- *Fail-closed vs fail-open:* we chose per use-case. Security-critical checks (is the election active?) fail closed. Cosmetic data (candidate names) fails open.

---

## 2. REST API Development & HTTP Methods

### Standardised response envelope (every endpoint, success and error)
```json
{ "success": true,  "status": 201, "message": "Election created", "data": { ... }, "timestamp": "..." }
{ "success": false, "status": 400, "message": "Validation failed",
  "errors": { "title": "Title is required", "electionRequest": "endDate must be after startDate" },
  "path": "/elections", "timestamp": "..." }
```
Code: `dto/ApiResponse.java`, which is identical in each service. Pages use `PageResponse {content, page, size, totalElements, totalPages, first, last}`.

### Endpoint catalogue
| Method | Endpoint | Role | Success | Notable errors |
|---|---|---|---|---|
| POST | `/auth/register` | public | 201 + Location | 400, 403 (role=ADMIN), 409 |
| POST | `/auth/login` | public | 200 | 401, 403 (disabled) |
| GET | `/auth/me` | any | 200 | 401 |
| GET | `/users?role=&search=&page=&size=&sort=` | ADMIN | 200 (paged) | 403 |
| GET | `/users/{id}` | ADMIN or self | 200 | 403, 404 |
| POST | `/users` | ADMIN | 201 | 409 |
| PATCH | `/users/{id}/role`, `/users/{id}/status` | ADMIN | 200 | 422 (self / last admin) |
| DELETE | `/users/{id}` | ADMIN | 204 | 422 |
| PUT | `/users/me/password` | any | 200 | 401, 422 |
| GET | `/elections?status=ACTIVE&search=&page=&size=&sort=` | any | 200 (paged) | 400 |
| GET | `/elections/{id}` | any | 200 | 404 |
| POST | `/elections` | ADMIN | 201 + Location | 400, 409, 422 |
| PUT | `/elections/{id}` (full replace) | ADMIN | 200 | 409 (closed/concurrent) |
| PATCH | `/elections/{id}` (partial) | ADMIN | 200 | 409 |
| DELETE | `/elections/{id}` | ADMIN | 204 | 409 (ACTIVE) |
| GET | `/elections/{id}/status` | public (service-to-service) | 200 | 404 |
| GET/POST | `/elections/{id}/candidates` | any / ADMIN | 200 / 201 | 409 duplicate |
| GET/PUT/DELETE | `/elections/{id}/candidates/{cid}` | any / ADMIN / ADMIN | 200 / 200 / 204 | 404, 409 |
| POST | `/votes` | VOTER | 201 + Location + receipt | 409, 422, 503 |
| GET | `/votes/status/{eid}`, `/votes/me`, `/votes/{id}` | any / any / owner or ADMIN | 200 | 403 |
| GET | `/votes/election/{eid}/count`, `/votes/audit/{eid}` | ADMIN | 200 | 403 |
| GET | `/results/{eid}`, `/winner`, `/summary` | ADMIN anytime, VOTER after CLOSED | 200 | 403, 404 |
| POST | `/results/vote` | **internal only** | 200 | 401/403 |

### Status codes: one central `GlobalExceptionHandler` per service
`400` validation, malformed JSON, bad types or bad sort field · `401` missing or invalid JWT · `403` wrong role · `404` unknown resource or endpoint · `405` wrong verb · `409` duplicate, immutable state or concurrent edit · `415` non-JSON body · `422` business-rule violation · `503` downstream down · `500` unexpected (logged, never leaked).
Domain exceptions extend `ApiException(HttpStatus)`, so one handler covers them all.

### Validation
- Bean Validation on every DTO (`@NotBlank`, `@Size`, `@Email`, `@Pattern` for password strength and username, `@Positive`).
- **Custom class-level constraint** `@ValidDateRange` (`election/validation/`) ensures `endDate > startDate`.
- `@Positive` on path variables: `/elections/-3` → 400.
- Business rules in the service layer: closed elections are immutable, candidates are frozen once voting starts, an election cannot be deleted while ACTIVE, titles and candidate names are unique.

### Talking points
- *PUT vs PATCH:* PUT replaces the whole resource (all fields required), while PATCH changes only the fields sent (`ElectionPatchRequest`).
- *Why 422 vs 400?* 400 means the request is malformed. 422 means it is well-formed but breaks a rule (e.g. voting for a candidate from another election).
- *Why `Location`?* REST convention for `201 Created`: it tells the client the URI of the new resource.

---

## 3. Security Implementation

### 3.1 Vulnerabilities found and fixed (good to mention: shows a security review)
| # | Vulnerability in the earlier version | Impact | Fix |
|---|---|---|---|
| 1 | `POST /auth/register` accepted `"role":"ADMIN"` | Anyone could become an admin | Public registration creates VOTER only (ADMIN request → **403**). First admin is seeded at startup (`AdminBootstrap`). Admins promote others via `PATCH /users/{id}/role` |
| 2 | Election service trusted a client header `X-User-Role: ADMIN` | Any voter could create or delete elections | Header ignored. Role comes only from the verified JWT (`@PreAuthorize`). Gateway strips the header |
| 3 | Voting service trusted `X-User-Id` (fallback user 0) | Vote as someone else | Voter id taken only from the JWT principal (`@AuthenticationPrincipal`) |
| 4 | `POST /results/vote` was **public through the gateway** | Anyone could inflate vote counts with curl | Gateway blocks it (403). Result service requires `ROLE_INTERNAL_SERVICE`, granted only by the `X-Internal-Api-Key` that Voting Service sends (constant-time comparison) |
| 5 | CORS `allowedOrigins: "*"` | Any website could call the API from a browser | Explicit origin whitelist (`CORS_ALLOWED_ORIGINS`) |

### 3.2 How a request is secured (defence in depth)
1. **Gateway** (`JwtAuthenticationFilter`): strips forged identity headers, blocks internal paths, verifies the JWT **signature, expiry and issuer**, and forwards the trusted identity.
2. **Each service** (`security/JwtAuthenticationFilter`) **re-verifies the JWT itself**, so a service is safe even if someone bypasses the gateway and calls its port directly.
3. **URL rules** in `SecurityConfig` (coarse-grained, by method and path).
4. **Method rules** with `@EnableMethodSecurity` and `@PreAuthorize("hasRole('ADMIN')")` or `"hasRole('ADMIN') or #id == principal.userId"` (fine-grained, ownership checks).
5. **Service-layer rules**: a voter can only read their own ballot. Voters see results only after the election is CLOSED, to prevent bandwagon influence.

### 3.3 Other controls
- JWT: HMAC-SHA, claims `sub, userId, username, role, iss, jti, iat, exp`, 24h expiry.
- Passwords: **BCrypt strength 12**, policy of at least 8 characters with a letter and a digit, and never returned in responses.
- Login gives the same message for an unknown email and a wrong password (no user enumeration). Disabled accounts get 403.
- Stateless sessions, CSRF disabled (no cookies), JSON 401/403 bodies from `RestSecurityHandlers`.
- **Separation of duties:** ADMIN cannot vote (`POST /votes` is `hasRole('VOTER')`). Admins cannot demote, disable or delete themselves or the last active admin.

### Demo
```bash
./demo.sh     # Rubric 3 section: 403 on admin self-registration, 401 forged token,
              # 403 voter → admin endpoint, 403 forged X-User-Role, 403 ballot stuffing
```

---

## 4. Database Integration & CRUD Operations

### Entities & relationships
| Service DB | Entity | Relationship / constraints |
|---|---|---|
| civicvote_election | `Election` 1 ⟶ N `Candidate` | Bidirectional `@OneToMany(mappedBy, cascade=ALL, orphanRemoval)` / `@ManyToOne(LAZY)` with a named FK. Helper methods `addCandidate/removeCandidate` keep both sides in sync. Unique `(election_id, name)`. `@Version` |
| civicvote_auth | `User` | Unique email and username, index on role, `created_at/updated_at/last_login_at` via `@PrePersist/@PreUpdate` |
| civicvote_voting | `Vote` | **Unique `(user_id, election_id)`**: one voter, one vote, enforced by the DB even under concurrent requests. Unique `(election_id, previous_hash)`: no forks in the ledger. Columns `updatable=false` |
| civicvote_result | `Result` | Unique `(election_id, candidate_id)`, used by the atomic upsert |

### Query methods (all three styles)
- **Derived:** `findByTitleContainingIgnoreCase(…, Pageable)`, `existsByElectionIdAndNameIgnoreCase`, `findTopByElectionIdAndVoteHashIsNotNullOrderByIdDesc`, `countByRoleAndEnabledTrue`.
- **JPQL:** `findActive/findUpcoming/findClosed(now, Pageable)` (status is derived from dates), user `search`, `GROUP BY` vote count per candidate, bulk `@Modifying UPDATE` of `lastLoginAt`.
- **Native SQL:** PostgreSQL `INSERT … ON CONFLICT DO UPDATE SET vote_count = vote_count + 1`.
- **Fetch tuning:** `@EntityGraph(attributePaths="candidates")` for one-query detail loads and `@BatchSize(50)` for lists (avoids N+1). `open-in-view: false`.

### Transaction management
| Technique | Where | Why |
|---|---|---|
| `@Transactional(readOnly = true)` at class level, `@Transactional` on writes | every service class | read-only optimisation, and an explicit write boundary |
| **Rollback on downstream failure** | `VotingService.castVote` | Vote INSERT → `saveAndFlush` → notify Result Service. If that call fails, the exception rolls back the insert, so **there is never a vote without a tally** (verified live) |
| `saveAndFlush` before the remote call | `castVote` | unique-constraint violations surface *before* the tally is sent, so a duplicate is never counted |
| **Optimistic locking** `@Version` | `Election` | two admins editing at once: the second gets **409** instead of silently overwriting the first (lost update) |
| **Atomic upsert** | `ResultRepository.incrementVote` | read, increment and write in **one SQL statement**, so no lost updates when many votes arrive at the same time (the old code did read-modify-write in Java) |
| DB constraints as the last line of defence | `uk_user_election`, `uk_election_prev_hash` | a concurrent race is caught by PostgreSQL and mapped to 409 |

### The "Tamper-Resistant" feature: hash-chained vote ledger
Each vote stores `previousHash` and `voteHash = SHA-256(previousHash | electionId | candidateId | userId | castAt)`. The first vote of each election links to a genesis hash. The voter gets `voteHash` back as a **receipt**.
`GET /votes/audit/{electionId}` (ADMIN) recomputes the chain:
- an **edited** vote → its hash no longer matches → *"TAMPERING DETECTED at vote #N (stored data no longer matches its hash)"*
- a **deleted or re-ordered** vote → the next link breaks → *"chain link broken"*

Live demo: `DEMO_TAMPER=1 ./demo.sh` changes a ballot directly in PostgreSQL, shows the audit detecting it at that exact vote, then reverts it.

---

## 5. Team Coordination & Code Management

### Added to the repository
- **`CONTRIBUTING.md`**: module ownership and reviewer table, Git-flow branching (`main` ← `develop` ← `feature/*`), Conventional Commits, step-by-step **merge-conflict resolution**, definition of done, and recommended branch-protection settings.
- **`.github/workflows/ci.yml`**: GitHub Actions builds and tests all 6 services (matrix job) on every push and PR, and uploads the test reports.
- **`.github/pull_request_template.md`** and **`.github/ISSUE_TEMPLATE/task.md`**: every change is traceable to an issue, an owner and a reviewer.
- **Repository hygiene:** 103 compiled `.class` and surefire files had been committed inside `target/`. They were removed from version control (`.gitignore` already covered them).

### What the team must do (cannot be automated)
1. Fill in names and GitHub handles in the `CONTRIBUTING.md` ownership table.
2. Enable branch protection on `main` and `develop` (require a PR, 1 approval and green CI).
3. Each member opens issues for their module and works on `feature/<service>-<topic>` branches, with PRs reviewed by their listed reviewer. **The Insights → Contributors graph is what the panel checks for individual contributions**, so every member needs their own commits.

---

## 6. Verification evidence

| Check | Result |
|---|---|
| `mvn clean verify` (all 6 modules) | BUILD SUCCESS: **106 tests, 0 failures** (auth 39, election 27, voting 21, result 14, gateway 5) |
| Security slice tests | Real security filter chain plus real signed JWTs: forged role header → 403, forged token → 401, ballot stuffing → 401/403, admin vote → 403 |
| Ledger tests | Intact chain verifies. An edited vote and a deleted vote are each detected at the right vote id |
| `DEMO_TAMPER=1 ./demo.sh` on the running platform | **41/41 checks passed**, tampering detected and cleared after the revert |
| Fault injection | 503 plus rollback with Result Service down, fail-closed and graceful degradation with Election Service down, circuit breaker OPEN, recovery after restart |
| Frontend | Admin login, paged election list, results with a 0-vote candidate and the winner banner, all through the gateway |

## 7. Known limitations (honest answers for viva)
- **Distributed transaction:** if the Result Service records the tally but the Voting DB commit then fails (e.g. the DB crashes at commit), the count could be 1 too high. Next step: the **Transactional Outbox / Saga** pattern with a message broker.
- JWT uses a **shared HMAC secret** across services. Next step: RS256 (Auth Service signs with a private key, others verify with the public key via JWKS).
- `ddl-auto: update` is fine for development. Production should use **Flyway** migrations.
- Bootstrap admin credentials have a dev default. Set `BOOTSTRAP_ADMIN_PASSWORD` and change the password after the first login (`PUT /users/me/password`).
- Votes cast before this version have no hash. The audit reports them as `legacyUnhashedVotes` and verifies the chain from the first hashed vote.

## 8. How to run
```bash
cd civicvote
./dev-db.sh start            # private PostgreSQL on port 5433 + the 4 civicvote_* databases
mvn -B clean verify          # build + 106 tests
./start-all.sh               # then open http://localhost:8080 (CivicVote console)
./demo.sh                    # Review-1 rubric walkthrough
DEMO_TAMPER=1 ./demo.sh      # + live tamper detection
./stop-all.sh && ./dev-db.sh stop
```
Step-by-step presenter script: [REVIEW-1-DEMO-SCRIPT.md](REVIEW-1-DEMO-SCRIPT.md)
Default admin: `admin@civicvote.edu` / `AdminPass123!` (override with `BOOTSTRAP_ADMIN_*`). Dashboard: http://localhost:8080 · Eureka: http://localhost:8761
