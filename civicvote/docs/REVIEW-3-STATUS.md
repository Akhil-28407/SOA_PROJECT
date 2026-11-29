# Review 3 — Complete Implementation, Deployment & Demonstration (status)

| # | Rubric | Status | What exists |
|---|---|---|---|
| 1 | Complete end-to-end application | ✅ | 6 microservices + a full React frontend covering every workflow: register / sign in (password or OTP) → browse → vote → receipt → results; admin: elections, candidates, users, audit, system health, live checks |
| 2 | New feature, integrated and validated end to end | ✅ | **Passwordless OTP sign-in** (below) |
| 3 | Code quality, testing and validation | ✅ | 162 automated tests (unit, integration on embedded PostgreSQL, contract, gateway), plus 51 live UI checks; JaCoCo coverage |
| 4 | Cloud deployment (Docker, AWS/Azure, Terraform), live URL | ⏳ next step | Not started yet |
| 5 | Demo, GitHub, documentation, viva | ✅ / team | Docs in `docs/`, presenter script, CI; individual commits per member |

## New feature: passwordless sign-in with a one-time code (OTP)
**Why it fits the domain:** voters often forget passwords on election day. A one-time code lets them sign in with only their e-mail, while issuing exactly the same JWT pair as a password login, so every microservice accepts the session unchanged.

| Aspect | Implementation |
|---|---|
| API | `POST /auth/otp/request {email}` → 202 · `POST /auth/otp/verify {email, code}` → 200 with access + refresh tokens |
| Data | New `OtpChallenge` entity (many → one `User`), BCrypt-hashed code, expiry, attempts, consumed time |
| Security | SecureRandom 6-digit code · 5-minute expiry · single use · newer code voids older ones · **5 wrong attempts lock the code** · 30 s resend cooldown and 5 codes per 15 min · identical answer for unknown e-mails (no enumeration) |
| Transactions | Verification uses `@Transactional(noRollbackFor = ApiException.class)`, so wrong attempts are **counted even though the request fails** (otherwise brute force would be unlimited) |
| Delivery | Strategy pattern (`OtpSender`): SMTP e-mail when `MAIL_HOST` is set. Otherwise dev mode returns the code in the response (`OTP_DEV_MODE=true`, demo only) |
| Gateway | `/auth/otp/**` added to the public paths; the rest of the security chain is unchanged |
| Tests | `OtpServiceTest` (7 unit tests), `OtpFlowIT` (3 integration tests on PostgreSQL), 2 controller slice tests, and 8 live checks in the UI |
| Bug found by the integration test | Re-using a code worked, because the bulk `updateLastLogin` query cleared the persistence context *before* `consumedAt` was flushed. Fixed with `@Modifying(flushAutomatically = true)` |
| UI | Login → "One-time code" tab: e-mail step, six auto-advancing digit boxes (paste supported), expiry and resend countdowns, auto-submit |
