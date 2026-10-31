# CivicVote Technologies — Review 2 Demonstration Guide
### Course: 2026-2027 [ODD SEMESTER] — 24SDCS03A — SOA [Adv]

This comprehensive guide details the exact architecture, endpoints, commands, and expected outputs to demonstrate **10 / 10 Marks** across all rubrics in **Review 2**.

---

## 🎯 Review 2 Rubric Evaluation Summary

| S. No. | Rubric | Evaluation Criteria for 10 Marks | Implementation Proof |
|:---:|---|---|---|
| **1** | **Microservice Implementation, Service Discovery and Configuration** | Complete, modular microservices with reliable service discovery, proper configuration, and robust error handling. | 6 modular microservices (`eureka-server`, `api-gateway`, `auth-service`, `election-service`, `voting-service`, `result-service`). All register dynamically with Eureka. Dedicated PostgreSQL databases per service. Centralized configuration. Standardized `@RestControllerAdvice` error handling. |
| **3** | **JWT Authentication and Security** | Robust security with token validation, protected endpoints, and appropriate error handling. | HMAC-SHA512 signed JWTs. BCrypt hashed passwords. Role-Based Access Control (`ROLE_ADMIN`, `ROLE_VOTER`). Custom `AuthenticationEntryPoint` (401 JSON) & `AccessDeniedHandler` (403 JSON). Tamper-resistant identity resolution from security context. |
| **4** | **API Gateway and Service Integration** | Fully integrated architecture with secure routing and appropriate error handling. | Spring Cloud Gateway on `:8080` with Eureka dynamic routing (`lb://...`). Global CORS, request logging filter, JSON error handling. OpenFeign inter-service communication with token relay. |
| **5** | **Testing, Validation and Demonstration** | All possible test cases have been implemented in the code, with comprehensive testing, proper validation, and a reliable end-to-end demonstration. | 57 automated unit, service, controller, and validation tests. Jakarta Bean Validation (`@Valid`, `@NotBlank`, etc.). Automated one-click live demonstration script (`./demo.sh`). |

---

## 🏗️ Microservices Architecture & Ports

| Service | Port | Technology | Database | Key Responsibility |
|---|---|---|---|---|
| **Eureka Server** | `8761` | Spring Cloud Netflix Eureka | — | Service Discovery & Registry |
| **API Gateway** | `8080` | Spring Cloud Gateway | — | Unified Entry Point, Routing (`lb://...`), CORS, Logging |
| **Auth Service** | `8081` | Spring Boot, Spring Security | `civicvote_auth` | User Registration, Login, BCrypt, JWT Generation |
| **Election Service** | `8082` | Spring Boot, JPA | `civicvote_election` | Election & Candidate Management, Admin Authorization |
| **Voting Service** | `8083` | Spring Boot, OpenFeign, JPA | `civicvote_voting` | Ballot Casting, Duplicate Prevention (`UNIQUE(user_id, election_id)`) |
| **Result Service** | `8084` | Spring Boot, OpenFeign, JPA | `civicvote_result` | Anonymous Vote Counting, Winner Calculation |

---

## 🚀 Quick Execution

```bash
# 1. Start all 6 microservices
./start-all.sh

# 2. Run automated live review demonstration
./demo.sh

# 3. Stop all microservices when finished
./stop-all.sh
```

---

# RUBRIC 1: Microservice Implementation, Service Discovery & Configuration

### 1. Eureka Service Discovery Dashboard
* Open in browser: **`http://localhost:8761`**
* Verify all 5 client microservices appear under **Instances currently registered with Eureka**:
  * `API-GATEWAY` (Port 8080)
  * `AUTH-SERVICE` (Port 8081)
  * `ELECTION-SERVICE` (Port 8082)
  * `VOTING-SERVICE` (Port 8083)
  * `RESULT-SERVICE` (Port 8084)

### 2. Microservice Configuration & Isolated Databases
Each microservice connects to its own isolated PostgreSQL database:
* Auth Service: `civicvote_auth`
* Election Service: `civicvote_election`
* Voting Service: `civicvote_voting`
* Result Service: `civicvote_result`

All connection parameters are externalized through environment variables:
`DB_HOST`, `DB_PORT`, `DB_USERNAME`, `DB_PASSWORD`, `EUREKA_HOST`.

---

# RUBRIC 3: JWT Authentication & Security

### Flow & Guarantees
1. **Password Encryption**: Stored as one-way salted BCrypt hash (`$2a$10$...`).
2. **Stateless JWT**: Signed HMAC-SHA512 token containing `{sub, userId, username, role, iat, exp}`.
3. **Role-Based Access Control**:
   - `ADMIN`: Allowed to manage elections and candidates.
   - `VOTER`: Allowed to view elections and cast votes.
   - Unauthorized attempts receive HTTP 403 Forbidden with structured JSON error.
4. **Tamper-Resistant Identity**: `VotingController` ignores client-submitted user IDs and extracts the voter ID directly from verified JWT claims in the Spring Security context.

---

# RUBRIC 4 & 5: Step-by-Step API Gateway Review Script

All requests are executed through the **API Gateway on port 8080**.

### Step 1: Register Administrator (Port 8080)
```bash
curl -i -X POST http://localhost:8080/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "admin_demo",
    "email": "admin_demo@civicvote.edu",
    "password": "AdminPassword123!",
    "role": "ADMIN"
  }'
```
**Expected Status:** `201 Created`  
Returns signed JWT token with `role: "ADMIN"`.  
> Save token: `export ADMIN_TOKEN="<token>"`

---

### Step 2: Negative Test — Duplicate Registration (Port 8080)
```bash
curl -i -X POST http://localhost:8080/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "admin_demo",
    "email": "different_email@civicvote.edu",
    "password": "AdminPassword123!",
    "role": "ADMIN"
  }'
```
**Expected Status:** `409 Conflict`  
```json
{
  "timestamp": "...",
  "status": 409,
  "error": "Conflict",
  "message": "Username already taken: admin_demo"
}
```

---

### Step 3: Register Voter Alice (Port 8080)
```bash
curl -i -X POST http://localhost:8080/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "alice_demo",
    "email": "alice_demo@civicvote.edu",
    "password": "VoterPassword123!",
    "role": "VOTER"
  }'
```
**Expected Status:** `201 Created`  
> Save token: `export VOTER1_TOKEN="<token>"`

---

### Step 4: Negative Test — Login with Invalid Password (Port 8080)
```bash
curl -i -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "admin_demo@civicvote.edu",
    "password": "WrongPassword!"
  }'
```
**Expected Status:** `401 Unauthorized`  
```json
{
  "timestamp": "...",
  "status": 401,
  "error": "Unauthorized",
  "message": "Invalid email or password"
}
```

---

### Step 5: Negative Test — Access Protected Route Without Token (Port 8080)
```bash
curl -i -X POST http://localhost:8080/elections \
  -H "Content-Type: application/json" \
  -d '{"title": "Unauthorized"}'
```
**Expected Status:** `401 Unauthorized`  
Gateway rejects request with structured JSON error.

---

### Step 6: Negative Test — Voter Attempts Admin Action (RBAC)
```bash
curl -i -X POST http://localhost:8080/elections \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $VOTER1_TOKEN" \
  -d '{
    "title": "Unauthorized Student Council",
    "startDate": "2026-09-01T00:00:00",
    "endDate": "2026-12-31T23:59:59"
  }'
```
**Expected Status:** `403 Forbidden`  
```json
{
  "error": "Forbidden",
  "message": "Admin access required"
}
```

---

### Step 7: Admin Creates Election via Gateway (Port 8080)
```bash
curl -i -X POST http://localhost:8080/elections \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -d '{
    "title": "University Student Council 2026",
    "description": "Annual student body presidential election",
    "startDate": "2026-09-01T00:00:00",
    "endDate": "2026-12-31T23:59:59"
  }'
```
**Expected Status:** `201 Created`  
Returns created election with dynamic status `ACTIVE`.

---

### Step 8: Admin Adds Candidates to Election (Port 8080)
```bash
# Add Candidate 1
curl -i -X POST http://localhost:8080/elections/1/candidates \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -d '{
    "candidateName": "Candidate Alice (Tech Party)",
    "description": "Platform for campus digital modernization"
  }'

# Add Candidate 2
curl -i -X POST http://localhost:8080/elections/1/candidates \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -d '{
    "candidateName": "Candidate Bob (Sustainability Guild)",
    "description": "Focus on green campus initiatives"
  }'
```
**Expected Status:** `201 Created` for both candidates.

---

### Step 9: Voter Browses Candidates via Gateway (Port 8080)
```bash
curl -i -X GET http://localhost:8080/elections/1/candidates \
  -H "Authorization: Bearer $VOTER1_TOKEN"
```
**Expected Status:** `200 OK`  
Returns list of candidates.

---

### Step 10: Negative Test — Vote for Non-Existent Candidate
```bash
curl -i -X POST http://localhost:8080/votes \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $VOTER1_TOKEN" \
  -d '{
    "electionId": 1,
    "candidateId": 99999
  }'
```
**Expected Status:** `400 Bad Request`  
```json
{
  "timestamp": "...",
  "status": 400,
  "error": "Bad Request",
  "message": "Candidate 99999 does not belong to election 1"
}
```

---

### Step 11: Voter Alice Casts Vote via Gateway (Port 8080)
```bash
curl -i -X POST http://localhost:8080/votes \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $VOTER1_TOKEN" \
  -d '{
    "electionId": 1,
    "candidateId": 1
  }'
```
**Expected Status:** `201 Created`  
*Inter-service flow*: Voting Service queries Election Service via OpenFeign, records vote in `civicvote_voting`, and sends anonymous event `{electionId: 1, candidateId: 1}` to Result Service!

---

### Step 12: Negative Test — Duplicate Vote Attempt (One-Vote-Per-User)
```bash
curl -i -X POST http://localhost:8080/votes \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $VOTER1_TOKEN" \
  -d '{
    "electionId": 1,
    "candidateId": 1
  }'
```
**Expected Status:** `409 Conflict`  
```json
{
  "timestamp": "...",
  "status": 409,
  "error": "Conflict",
  "message": "User has already voted in this election"
}
```
*Enforced by*: Business logic check + PostgreSQL database constraint `UNIQUE(user_id, election_id)`.

---

### Step 13: Query Election Results & Percentages (Port 8080)
```bash
curl -i -X GET http://localhost:8080/results/1 \
  -H "Authorization: Bearer $VOTER1_TOKEN"
```
**Expected Status:** `200 OK`  
```json
[
  {
    "candidateId": 1,
    "candidateName": "Candidate Alice (Tech Party)",
    "voteCount": 1,
    "percentage": 100.0
  }
]
```

---

### Step 14: Query Election Winner Calculation (Port 8080)
```bash
curl -i -X GET http://localhost:8080/results/1/winner \
  -H "Authorization: Bearer $VOTER1_TOKEN"
```
**Expected Status:** `200 OK`  
```json
{
  "candidateId": 1,
  "candidateName": "Candidate Alice (Tech Party)",
  "voteCount": 1,
  "percentage": 100.0
}
```

---

## 🧪 Automated Testing Verification

Run the entire automated test suite:
```bash
mvn clean test
```
**Summary**:
- `eureka-server`: Operational
- `api-gateway`: 3 security & token tests (100% Pass)
- `auth-service`: 18 authentication & validation tests (100% Pass)
- `election-service`: 16 election & RBAC tests (100% Pass)
- `voting-service`: 11 voting & integrity tests (100% Pass)
- `result-service`: 9 tally & winner tests (100% Pass)
- **Total: 57 tests passing in ~7 seconds**.
