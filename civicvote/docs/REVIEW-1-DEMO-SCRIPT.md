# Review 1 — Presenter Script & Runbook

A 12–15 minute walkthrough. **What to click** is in bold, and *what to say* is in italics, so you can read it aloud.
The full technical write-up (file names, design decisions) is in [REVIEW-1-RUBRIC-IMPLEMENTATION.md](REVIEW-1-RUBRIC-IMPLEMENTATION.md).

---

## A. Before the review (do this 10 minutes early)

Open a terminal in `civicvote/` and run **one command** (also after a laptop restart):

```bash
./start-all.sh
```
It starts the private PostgreSQL if needed, builds missing jars, starts all 6 services in order, restarts any service that is frozen, and prints the real error if something fails.

> **Rebuilding?** Run `./stop-all.sh` first, then `mvn -B clean package -DskipTests`, then `./start-all.sh`.
> Replacing a jar while its service is running freezes that service.

Then open these browser tabs:
1. **http://localhost:8080**: the CivicVote console (the main demo)
2. **http://localhost:8761**: the Eureka dashboard
3. **GitHub repo**: Actions tab, Pull requests, `CONTRIBUTING.md`

Rehearsal check: in the console click **Sign in as admin** and then **Rubric live checks → Run all checks**. It must say **35/35 · ALL PASSED**.

> If something fails: `./service.sh status` shows which service is down. Restart it with `./service.sh start <name>` and check `logs/<name>.log`.
> To wipe all demo data and start clean: `./stop-all.sh && ./dev-db.sh reset && ./start-all.sh`.

After the review: `./stop-all.sh --db` (stops the services and the database)

---

## B. The demo, step by step

### 0. Opening (30 s): Overview page
*"CivicVote is a tamper-resistant digital election system built as six Spring Boot microservices. Every button in this console calls the real system through the API Gateway, and the API console at the bottom shows each request, its status code and its JSON response."*

- **Point at the architecture diagram**: browser → gateway → four business services → one database per service, with Eureka on the side.
- **Click "One-click demo setup"**. *"This logs in as the seeded admin and creates an active election with three candidates, an upcoming election, and three voters."*

### 1. Rubric 1: Microservices & service discovery (2–3 min)
**Click "Service registry".**
*"Every service registers itself with Eureka and sends a heartbeat every 10 seconds. The gateway asks Eureka where each service is, so no host or port is hard-coded. Each card shows the Eureka status, the actuator health and the database health. If a service's database goes down, it reports DOWN to Eureka and the gateway stops routing to it."*

- Switch to the **Eureka dashboard tab**: the same 5 instances.
- **Fault tolerance (the strongest moment of the demo).** In the terminal:
  ```bash
  ./service.sh stop result-service
  ```
  Go to **Voting booth**, switch to a voter (top selector) and cast a vote.
  *"The Result Service is down, so we get a clean 503, 'Your vote was NOT recorded'. The vote insert was rolled back by the transaction, so we never store a vote without counting it. Voting calls are protected by a Resilience4j circuit breaker: after repeated failures it opens and calls fail fast instead of piling up."*
  ```bash
  ./service.sh start result-service
  ```
  *"It re-registers automatically, and the same voter can now vote successfully."*

### 2. Rubric 2: REST API & HTTP methods (2–3 min)
**Click "Elections & candidates" and open the API console at the bottom.**
- **Create an election.** *"POST returns 201 Created with a Location header and our standard envelope: success, status, message, data."*
- **Click "Send invalid (400)".** *"Validation errors come back field by field. 'endDate must be after startDate' comes from our custom @ValidDateRange constraint."*
- **Edit → change the description → Save.** *"This is PATCH, a partial update. The version number goes up: that's optimistic locking."*
- **Filter by ACTIVE and use the pager.** *"Pagination and filtering are done by repository query methods."*
- **Delete the UPCOMING election.** *"204 No Content. Deleting an ACTIVE election returns 409: we don't allow it while voting is in progress."*
- *"One GlobalExceptionHandler per service maps every error to the correct code: 400, 401, 403, 404, 405, 409, 415, 422, 503."*

### 3. Rubric 3: Security (2–3 min)
**Click "Sign in / register".**
- Register with **Requested role = ADMIN**. *"403: public registration can only create voters. The first admin is seeded at startup, and admins promote others."*
- **Try wrong password.** *"401, with the same message for an unknown email so attackers can't discover accounts."*
- **Decode JWT** on a session. *"The token carries userId, role, issuer and expiry. It's only Base64, but it's signed with HMAC. Change one character and every service rejects it."*
- **Click "User management"** as admin, then switch to a voter. *"Only ADMIN can manage users. That's enforced by @PreAuthorize and by URL rules."*
- *"We found and fixed four real holes during this review: self-registration as ADMIN, a spoofable X-User-Role header, a spoofable X-User-Id header, and the internal vote-tally endpoint being public. The live checks prove each one is closed."*

### 4. Rubric 4: Database & transactions (2–3 min)
**Voting booth (as a voter):**
- Tick **"also send forged X-User-Id: 1"** and cast a vote. *"201. The forged header is ignored and the voter id comes from the JWT. The voter gets a SHA-256 receipt."*
- Vote again → *"409. One voter, one vote, enforced by a database unique constraint, so it holds even under concurrent requests."*

**Results:** as a voter you get *"403: results are published to voters only after the election closes."* Switch to admin and the live tally appears. *"The count uses a single atomic SQL upsert, so simultaneous votes never overwrite each other."*

**Audit ledger (as admin):**
- **Choose the election → Verify hash chain** → *"Ledger intact."*
- *"Each vote stores the hash of the previous vote, like a blockchain. Now I'll tamper with the database directly, bypassing every API."* **Copy the "Tamper" command**, run it in the terminal, then click **Verify** again → *"TAMPERING DETECTED at vote #N."*
- Run the **Revert** command and verify again → intact.

*"Relationships: Election to Candidate is a bidirectional one-to-many with cascade. Read methods use @Transactional(readOnly = true), and writes are transactional with rollback."*

### 5. Rubric 5: Team coordination (1–2 min)
**GitHub tab:**
- **Actions**: *"CI builds and tests all 6 services on every push and PR."*
- **CONTRIBUTING.md**: *"Module ownership, Git-flow branching, commit convention and our conflict-resolution procedure."*
- **Pull requests / Insights → Contributors**: each member shows their own branch and commits.

### 6. Close (30 s): Rubric live checks
**Click "Run all checks".** *"This runs 35 rubric claims live against the running system. Every one passes, and you can click any row to see the exact response."*
Mention: *"There are also 106 automated unit and security tests, run with `mvn verify` and in CI."*

---

## C. Likely viva questions (short answers)

| Question | Answer |
|---|---|
| Why microservices instead of a monolith? | Independent deployment and scaling, isolated failures (a Result Service outage doesn't stop elections), and a separate database per service. |
| How do services find each other? | Eureka. Each service registers on startup and heartbeats every 10 s. Feign and the gateway use `lb://SERVICE-NAME`, so the address comes from the registry with client-side load balancing. |
| What if Eureka itself goes down? | Clients keep a cached copy of the registry, so existing routes keep working. New instances can't register until Eureka is back. |
| What does the circuit breaker do? | It counts failures. At 50% failures over 5+ calls it OPENs and fails fast for 15 s, then lets 3 trial calls through (HALF_OPEN) before closing again. |
| How does JWT authentication work here? | Login returns a token signed with HMAC-SHA. The gateway and every service verify the signature, expiry and issuer. The role inside the token drives `@PreAuthorize`. |
| Why verify the JWT in every service if the gateway already does? | Defence in depth: someone who reaches a service port directly still can't get in. |
| How is the vote tally protected? | `/results/vote` is blocked at the gateway and needs an internal API key that only the Voting Service has. |
| How do you prevent double voting? | A check in the service, plus a database unique constraint on `(user_id, election_id)` that catches concurrent requests. |
| What is optimistic locking? | A `@Version` column. An update only succeeds if the version hasn't changed since it was read; otherwise it returns 409. |
| PUT vs PATCH? | PUT replaces the whole resource; PATCH changes only the fields sent. |
| Why 422 and not 400? | 400 means the request is malformed. 422 means it is valid but breaks a business rule. |
| How does the hash chain detect tampering? | Each hash covers the previous hash plus the vote data. Editing any vote changes its hash, and deleting one breaks the next link. |
| What if the Result Service saves the tally but the vote commit fails? | Rare, but it would overcount by 1. The next step is the Outbox/Saga pattern with a message broker. |
| Is the voter identity sent to the Result Service? | No. Only `{electionId, candidateId}`, so the tally stays anonymous. |

---

## D. Review 2 additions (about 8 extra minutes)

Details: [REVIEW-2-RUBRIC-IMPLEMENTATION.md](REVIEW-2-RUBRIC-IMPLEMENTATION.md)

**1. Load balancing (Rubric 3)**
```bash
./service.sh start election-service 8092
```
Wait ~10 s → **Service registry** shows two ELECTION-SERVICE cards → **Load balancing → Send 12 requests**.
*"Each response carries X-Served-By. The gateway resolves `lb://ELECTION-SERVICE` from Eureka and spreads requests round-robin across both instances, with no configuration change."*

**2. Gateway circuit breaker (Rubrics 1 & 3)**
```bash
./service.sh stop election-service 8092
```
```bash
./service.sh stop election-service
```
Open **Elections**. *"With no instance left, the gateway's circuit breaker answers a clean JSON 503 SERVICE_UNAVAILABLE instead of a connection error. Retry sits inside the breaker, so one failed instance is retried on another before we give up."* Then `./service.sh start election-service`.

**3. JWT expiration handling (Rubric 2)**
- **Sign in / register → Decode JWT**: show `typ: access`, `exp`, and the countdown in the Sessions table.
- For a live expiry: `./service.sh stop auth-service && JWT_EXPIRATION=60000 ./service.sh start auth-service`, sign in again, wait 1 minute, then click anything. A toast appears: *"Access token expired → renewed automatically"*. The API console shows `401 TOKEN_EXPIRED` → `POST /auth/refresh` → retried `200`.
- **Rubric live checks → Review 2 group**: refresh rotation, a refresh token rejected as an access token, `WWW-Authenticate`, tampered token.

**4. Testing (Rubric 4)**: in the terminal:
```bash
mvn -B verify
```
*"Unit tests use JUnit 5, Mockito and AssertJ. The integration tests boot the real Spring Boot service against an embedded PostgreSQL. The contract tests check providers and consumers against the same JSON contracts in `contracts/`. JaCoCo reports coverage."*
Open `voting-service/target/site/jacoco/index.html`, and point at `VotingFlowIT.resultFailureRollsBack` and `ResultFlowIT.concurrentIncrementsAreAtomic`.

**5. Review-1 tasks (Rubric 5)**: GitHub → Actions (green run), commit history per member, `docs/REVIEW-2-RUBRIC-IMPLEMENTATION.md` §5.

### Extra viva questions for Review 2
| Question | Answer |
|---|---|
| Why refresh tokens? | A short-lived access token limits what a stolen token can do. The refresh token renews it without asking for the password again, and rotation means each refresh token is replaced on use. |
| How does the service tell "expired" from "forged"? | jjwt checks the signature **before** the expiry, so `ExpiredJwtException` only happens for genuine tokens → `TOKEN_EXPIRED`. Anything else → `TOKEN_INVALID`. |
| What load-balancing algorithm? | Spring Cloud LoadBalancer round-robin over the healthy instances Eureka reports, cached for 5 s. |
| Unit vs integration vs contract test? | Unit: one class with mocks. Integration: the real Spring context with a real DB and HTTP stack. Contract: provider and consumer verified against the same agreed request/response shape. |
| Why embedded PostgreSQL and not H2? | It's the same engine as production. The atomic `INSERT … ON CONFLICT` upsert and the constraint names only exist in PostgreSQL. |
| What does Failsafe add over Surefire? | It runs `*IT` tests in the `integration-test`/`verify` phases, after packaging, and still lets clean-up run when a test fails. |
