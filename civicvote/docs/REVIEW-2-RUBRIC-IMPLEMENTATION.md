# Review 2 — Advanced Implementation, Integration & Testing

This builds on [Review 1](REVIEW-1-RUBRIC-IMPLEMENTATION.md). For each rubric row: what was added, where it is in the code, and how to demonstrate it.
Presenter flow: [REVIEW-1-DEMO-SCRIPT.md](REVIEW-1-DEMO-SCRIPT.md), section **"Review 2 additions"**.

## 0. Summary

| # | Rubric (10-mark criterion) | Implemented | Proof |
|---|---|---|---|
| 1 | Complete modular microservices, reliable discovery, proper config, robust error handling | Six independent services. Eureka with health-aware registration. Every service can run **multiple instances** (`SERVER_PORT`) and identifies itself with `X-Served-By`. Feign + Resilience4j circuit breakers and fallbacks. All configuration comes from environment variables (`.env.example`). | Console → *Service registry*; `./service.sh start election-service 8092` |
| 2 | JWT generation, validation, **expiration handling**, role-based authorization, protected endpoints, error handling | **Access token (15 min) + refresh token (7 days)** with rotation (`POST /auth/refresh`). A `typ` claim stops one token type being used as the other. Expired, invalid and missing tokens are reported separately (`TOKEN_EXPIRED` / `TOKEN_INVALID` / `TOKEN_MISSING`) with an RFC 6750 `WWW-Authenticate` header. The console refreshes transparently. | Console → *Rubric live checks → Review 2* |
| 3 | Secure routing, discovery, **load balancing**, reliable inter-service communication, error handling | `lb://` **round-robin** across Eureka instances (cache 5 s). **Per-route circuit breaker + retry** in the gateway, connect/response timeouts, JSON fallback `503 SERVICE_UNAVAILABLE`. Correlation IDs end to end. | Console → *Load balancing* panel; stop a service |
| 4 | Unit, **integration and contract** testing with **JUnit 5, AssertJ, Spring Boot Test**, validation, coverage, end-to-end demo | Unit tests (JUnit 5, Mockito, AssertJ). **Integration tests on a real embedded PostgreSQL** (`@SpringBootTest`, `@DataJpaTest`). **Consumer + provider contract tests** from shared JSON contracts with WireMock. Gateway integration with `WebTestClient`. **JaCoCo** coverage. CI runs everything. | `mvn verify`; `target/site/jacoco/index.html`; GitHub Actions |
| 5 | All Review-1 tasks implemented, integrated, tested, on GitHub | Every Review-1 item is done and covered by tests, plus the CI pipeline. | Console *Rubric live checks*; GitHub commits/Actions |

---

## 1. Microservice implementation, discovery & configuration
- **Multiple instances per service.** `server.port: ${SERVER_PORT:808x}` and a unique Eureka `instance-id` (`SERVICE:port`).
  `./service.sh start voting-service 8093` starts a second Voting instance, which registers itself in about 10 s.
- **Instance visibility.** `config/ServedByHeaderFilter` in every service adds `X-Served-By: VOTING-SERVICE:8093`.
- **Health-aware discovery.** Actuator health, including the database, is sent to Eureka. The gateway's `/system/services` shows each instance's Eureka status, health, DB status and latency.
- **Configuration.** Everything is externalised through environment variables with safe defaults. `civicvote/.env.example` lists all of them.
- **Error handling.** One global exception handler per service and the standard `ApiResponse` envelope. Feign errors are decoded into domain errors. Fallbacks answer **fail-closed** (voting) or **degrade gracefully** (result names).

## 2. JWT authentication & security
| Feature | Where |
|---|---|
| Token pair on login/register: `token` (typ `access`, 15 min) + `refreshToken` (typ `refresh`, 7 days) | `auth-service/.../security/JwtUtil.java` |
| `POST /auth/refresh`: validates the refresh token, **re-reads role and enabled status from the DB**, issues a **new pair** (rotation) | `AuthService.refresh` |
| Every verifier (gateway + 4 services) returns **VALID / EXPIRED / INVALID**, and only accepts `typ=access` | `security/JwtUtil.verify` |
| 401 bodies carry `code` = `TOKEN_MISSING` / `TOKEN_EXPIRED` / `TOKEN_INVALID` plus a `WWW-Authenticate: Bearer error="invalid_token"` header; 403 bodies carry `ACCESS_DENIED` | `RestSecurityHandlers`, gateway `JwtAuthenticationFilter` |
| Console: on `TOKEN_EXPIRED` it calls `/auth/refresh` and retries automatically; the Sessions table shows a live expiry countdown | `static/index.html` → `api()` |

*Why two tokens?* A short access token limits the damage if one is stolen. The long refresh token is sent only to `/auth/refresh`, so it travels far less. Because the role is re-read at every refresh, a demotion or disable takes effect within 15 minutes.

Demo: restart auth-service with 1-minute tokens, `JWT_EXPIRATION=60000 ./service.sh start auth-service`, and watch the console renew the token by itself.

## 3. API gateway & service integration
- **Load balancing.** `lb://SERVICE-ID` uses Spring Cloud LoadBalancer **round-robin** over the instances Eureka knows about. `spring.cloud.loadbalancer.cache.ttl: 5s` makes new or removed instances take effect quickly. The same applies to Feign calls between services.
- **Resilience at the edge.** Each route runs `CircuitBreaker (outer) → Retry (inner, GET only, 1 retry) → service`.
  - Retry sends the request to the next instance when one fails.
  - When all instances fail, `FallbackController` returns JSON `503 SERVICE_UNAVAILABLE` (with "circuit breaker OPEN", "timed out" or "unreachable") instead of a raw connection error.
  - Breaker settings: 50% failure rate over at least 5 calls, then **open for 15 s**, then 3 trial calls (`GatewayResilienceConfig`).
- **Timeouts.** Connect 2 s, response 10 s (gateway); Feign 2 s / 5 s (services).
- **Secure routing.** Forged identity headers are stripped, internal paths blocked, and the JWT checked before routing (Review 1).
- **A bug found by the integration tests:** with a gateway-wide Retry outside the circuit breaker, the fallback's 503 was retried *after* the response was already written. Retry now sits inside the breaker on every route.

## 4. Testing, validation & demonstration

### Test pyramid
| Level | Tooling | What it proves | Count |
|---|---|---|---|
| Unit | JUnit 5, Mockito, AssertJ | Business rules, hash chain, guard rails, JWT utilities | 106 |
| Web slice | `@WebMvcTest` + **real** security filter chain + real signed JWTs | Status codes, validation, 401/403, spoofed headers ignored | (included above) |
| **Integration** | `@SpringBootTest` / `@DataJpaTest` + **embedded PostgreSQL 16** (no Docker) + MockMvc | Real SQL, constraints, cascades, optimistic locking, transactions, **200 concurrent tally increments = 200** | 31 |
| **Contract** | Shared JSON contracts (`civicvote/contracts/`) + WireMock | Provider responses and consumer Feign clients agree. **No voter identity is ever sent to the Result Service.** | 7 |
| Gateway integration | `@SpringBootTest(RANDOM_PORT)` + `WebTestClient` + WireMock | Routing and rewrites, header stripping, **load balancing across 2 instances**, fallback 503, token error codes | 6 |
| End to end | `./demo.sh` (curl) and the console's **Rubric live checks** | The whole running system, all 6 services | ~45 checks |

**Totals:** 150 automated tests (106 unit/slice + 44 integration/contract/gateway), 0 failures.
**Line coverage (JaCoCo, unit + integration):** auth 76%, election 77%, voting 76%, result 69%, gateway 66%.

### Highlights worth showing
- `VotingFlowIT.resultFailureRollsBack`: Result Service returns 500, the API answers 503, the **database has 0 votes** (rollback), and a retry succeeds.
- `VotingFlowIT.auditDetectsTampering`: a raw SQL `UPDATE` bypassing the API is caught at the exact vote.
- `ResultFlowIT.concurrentIncrementsAreAtomic`: 8 threads × 25 increments gives exactly **200** (no lost updates).
- `ElectionApiIT.optimisticLocking`: a stale copy can't overwrite a newer edit.
- `AuthFlowIT.promotionAppliesOnRefresh`: a role change appears in the next refreshed token.
- `GatewayRoutingIT.loadBalancing`: 10 requests are spread over two backend instances.

### Running
```bash
cd civicvote
mvn -B test                 # unit + slice tests only (fast)
mvn -B verify               # + integration & contract tests (*IT) + JaCoCo report
open election-service/target/site/jacoco/index.html
```
Unit tests (`*Test`) run in Surefire; integration and contract tests (`*IT`) run in **Failsafe** during `verify`. CI runs `mvn verify` for every module and uploads the reports.

## 5. Review-1 tasks: status
| Review-1 task | Status | Proof |
|---|---|---|
| Service discovery + robust error handling | ✅ | Registry page, fault demo, `VotingFlowIT` |
| Full REST API, validation, envelope | ✅ | `*ControllerTest`, `ElectionApiIT`, live checks R2 |
| JWT + role-based security, 4 holes fixed | ✅ | Live checks R3, `AuthFlowIT`, `GatewayRoutingIT` |
| JPA relationships, query methods, transactions, ledger | ✅ | `ElectionApiIT`, `UserRepositoryIT`, `VotingFlowIT` |
| Team workflow: CI, templates, CONTRIBUTING | ✅ | `.github/`, GitHub Actions |
| **Pushed to GitHub with commits per member** | ⏳ team | Each member commits their module on a feature branch (see CONTRIBUTING.md) |
