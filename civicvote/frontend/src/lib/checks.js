/**
 * Live rubric checks: each claim is verified against the RUNNING platform through the gateway.
 * Shared with the technical console (public/console.html); Review 3 adds the OTP sign-in group.
 */
import { api, jwtPayload } from "./api";
import { localISO } from "./format";
import { SERVICES } from "./useServices";

export const ADMIN = { email: "admin@civicvote.edu", password: "AdminPass123!" };
const hex64 = (s) => /^[0-9a-f]{64}$/.test(s || "");

export function buildChecks() {
  const now = Date.now();
  const iso = ms => localISO(new Date(now + ms));
  const C = {};
  const as = who => ({ token: C[who]?.token ?? null });
  const check = (rubric, name, expect, run, extra) => ({ rubric, name, expect, run, extra });
  return { C, list: [
    // ---------- setup ----------
    check("SETUP", "Sign in as bootstrap ADMIN", 200, () => api("POST", "/auth/login", ADMIN, { token: null }), r => { C.admin = r.data; return true; }),
    check("SETUP", "Register voter A", 201, () => api("POST", "/auth/register", { username: `va_${C.ts}`, email: `va_${C.ts}@civicvote.edu`, password: "VoterPass123!" }, { token: null }), r => { C.va = r.data; return true; }),
    check("SETUP", "Register voter B", 201, () => api("POST", "/auth/register", { username: `vb_${C.ts}`, email: `vb_${C.ts}@civicvote.edu`, password: "VoterPass123!" }, { token: null }), r => { C.vb = r.data; return true; }),
    check("SETUP", "Create ACTIVE election", 201, () => api("POST", "/elections", { title: `Check Election ${C.ts}`, startDate: iso(-300000), endDate: iso(7 * 864e5) }, as("admin")), r => { C.eid = r.data.electionId; return true; }),
    check("SETUP", "Add candidate 1", 201, () => api("POST", `/elections/${C.eid}/candidates`, { candidateName: "Candidate One" }, as("admin")), r => { C.c1 = r.data.candidateId; return true; }),
    check("SETUP", "Add candidate 2", 201, () => api("POST", `/elections/${C.eid}/candidates`, { candidateName: "Candidate Two" }, as("admin")), r => { C.c2 = r.data.candidateId; return true; }),
    // ---------- R1 ----------
    check("R1", "All 5 services registered in Eureka, UP, healthy", 200, () => api("GET", "/system/services"), r => {
      const bad = SERVICES.filter(id => !(r.data || []).some(s => s.serviceId === id && s.instances.some(i => i.eurekaStatus === "UP" && i.health === "UP")));
      return bad.length ? `Not UP: ${bad.join(", ")}` : true;
    }),
    check("R1", "Gateway routes by service id (lb://) and returns X-Correlation-Id", 200, () => api("GET", "/elections?size=1", undefined, as("admin")), r => r.corr ? true : "missing X-Correlation-Id"),
    check("R1", "Cross-service call: Voting → Election via Feign (candidate check)", 422, () => api("POST", "/votes", { electionId: C.eid, candidateId: 999999 }, as("va"))),
    // ---------- Review 3: passwordless OTP sign-in (new feature) ----------
    check("RV3", "OTP request for a real account → 202 with a 6-digit dev code", 202, () => api("POST", "/auth/otp/request", { email: C.va.email }, { token: null }),
      r => /^\d{6}$/.test(r.data?.devCode || "") ? (C.otp = r.data.devCode, true) : "no devCode (is OTP_DEV_MODE on?)"),
    check("RV3", "OTP request for an unknown e-mail → same 202, no code (no enumeration)", 202, () => api("POST", "/auth/otp/request", { email: `nobody_${C.ts}@x.edu` }, { token: null }),
      r => !r.data?.devCode ? true : "leaked a code"),
    check("RV3", "Immediate resend → 429 (30 s cooldown)", 429, () => api("POST", "/auth/otp/request", { email: C.va.email }, { token: null })),
    check("RV3", "Wrong code → 401 with attempts remaining", 401, () => api("POST", "/auth/otp/verify", { email: C.va.email, code: C.otp === "000000" ? "111111" : "000000" }, { token: null }),
      r => /attempt/.test(r.message || "") ? true : r.message),
    check("RV3", "Malformed code → 400 validation", 400, () => api("POST", "/auth/otp/verify", { email: C.va.email, code: "12ab" }, { token: null })),
    check("RV3", "Correct code → 200 with access + refresh tokens", 200, () => api("POST", "/auth/otp/verify", { email: C.va.email, code: C.otp }, { token: null }),
      r => jwtPayload(r.data?.token).typ === "access" && r.data?.refreshToken ? (C.vaOtp = r.data, true) : "no token pair"),
    check("RV3", "OTP session works on protected APIs (GET /auth/me)", 200, () => api("GET", "/auth/me", undefined, { token: C.vaOtp?.token })),
    check("RV3", "Same code again → 401 (single use)", 401, () => api("POST", "/auth/otp/verify", { email: C.va.email, code: C.otp }, { token: null })),
    // ---------- Review 2: JWT lifecycle, gateway, load balancing ----------
    check("RV2", "Login returns an ACCESS + REFRESH token pair (typ claims)", 200, () => api("POST", "/auth/login", ADMIN, { token: null }),
      r => jwtPayload(r.data?.token).typ === "access" && jwtPayload(r.data?.refreshToken).typ === "refresh" ? (C.admin = r.data, true) : "typ claims missing"),
    check("RV2", "POST /auth/refresh rotates the pair (new access + refresh token)", 200, () => api("POST", "/auth/refresh", { refreshToken: C.admin.refreshToken }, { token: null }),
      r => r.data?.token && r.data.token !== C.admin.token && r.data.refreshToken !== C.admin.refreshToken ? (C.admin = r.data, true) : "tokens not rotated"),
    check("RV2", "Refresh token used as an access token → 401 TOKEN_INVALID", 401, () => api("GET", "/elections", undefined, { token: C.admin.refreshToken }), r => r.code === "TOKEN_INVALID" ? true : `code ${r.code}`),
    check("RV2", "Access token used at /auth/refresh → 401", 401, () => api("POST", "/auth/refresh", { refreshToken: C.admin.token }, { token: null })),
    check("RV2", "Missing token → 401 TOKEN_MISSING + WWW-Authenticate header", 401, () => api("GET", "/elections", undefined, { token: null }),
      r => r.code === "TOKEN_MISSING" && /Bearer/.test(r.www || "") ? true : `code ${r.code}, WWW-Authenticate ${r.www}`),
    check("RV2", "Tampered token → 401 TOKEN_INVALID (signature check)", 401, () => api("GET", "/elections", undefined, { token: C.admin.token.slice(0, -4) + "AAAA" }),
      r => r.code === "TOKEN_INVALID" ? true : `code ${r.code}`),
    check("RV2", "Responses identify the serving instance (X-Served-By)", 200, () => api("GET", "/elections?size=1", undefined, as("admin")),
      r => /ELECTION-SERVICE:\d+/.test(r.servedBy || "") ? true : `X-Served-By: ${r.servedBy}`),
    check("RV2", "Load balancing across registered instances (8 requests)", 200, async () => {
        const seen = new Set(); let last;
        for (let i = 0; i < 8; i++) { last = await api("GET", "/elections?size=1", undefined, as("admin")); if (last.servedBy) seen.add(last.servedBy); }
        C.lb = [...seen]; return last; },
      () => ({ info: C.lb.length > 1 ? `${C.lb.length} instances: ${C.lb.join(", ")}` : `1 instance (${C.lb.join("")}) — start a 2nd: ./service.sh start election-service 8092` })),
    // ---------- R2 ----------
    check("R2", "POST create → 201 Created + Location header + envelope", 201, () => api("POST", "/elections", { title: `Upcoming Check ${C.ts}`, startDate: iso(3 * 864e5), endDate: iso(4 * 864e5) }, as("admin")),
      r => { C.fid = r.data?.electionId; return r.location && r.body?.success === true ? true : "missing Location/envelope"; }),
    check("R2", "GET paged + filtered list", 200, () => api("GET", "/elections?status=ACTIVE&page=0&size=5&sort=id,desc", undefined, as("va")), r => Array.isArray(r.data?.content) && "totalElements" in r.data ? true : "no page object"),
    check("R2", "Validation errors → 400 with field map", 400, () => api("POST", "/elections", { title: "", startDate: iso(864e5), endDate: iso(0) }, as("admin")), r => r.errors ? true : "no errors map"),
    check("R2", "Malformed JSON → 400", 400, () => api("POST", "/elections", '{"title": broken', as("admin"))),
    check("R2", "Wrong Content-Type → 415", 415, () => api("POST", "/elections", "hello", { ...as("admin"), contentType: "text/plain" })),
    check("R2", "Non-numeric id → 400", 400, () => api("GET", "/elections/abc", undefined, as("va"))),
    check("R2", "Negative id (@Positive) → 400", 400, () => api("GET", "/elections/-5", undefined, as("va"))),
    check("R2", "Unknown resource → 404", 404, () => api("GET", "/elections/99999999", undefined, as("va"))),
    check("R2", "Duplicate title → 409 Conflict", 409, () => api("POST", "/elections", { title: `Check Election ${C.ts}`, startDate: iso(0), endDate: iso(864e5) }, as("admin"))),
    check("R2", "PATCH partial update → 200 (version increments)", 200, async () => { const r = await api("PATCH", `/elections/${C.eid}`, { description: "patched" }, as("admin")); C.v1 = r.data?.version; return r; },
      r => r.data?.description === "patched" ? true : "description not updated"),
    check("R2", "DELETE upcoming election → 204 No Content", 204, () => api("DELETE", `/elections/${C.fid}`, undefined, as("admin"))),
    // ---------- R3 ----------
    check("R3", "No token → 401", 401, () => api("GET", "/elections", undefined, { token: null })),
    check("R3", "Forged JWT → 401", 401, () => api("GET", "/elections", undefined, { token: "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiQURNSU4ifQ.forged" })),
    check("R3", "Wrong password → 401 (generic message)", 401, () => api("POST", "/auth/login", { email: ADMIN.email, password: "WrongPassword1" }, { token: null })),
    check("R3", "Self-register as ADMIN → 403 (no privilege escalation)", 403, () => api("POST", "/auth/register", { username: `hx_${C.ts}`, email: `hx_${C.ts}@x.edu`, password: "Hacker123!", role: "ADMIN" }, { token: null })),
    check("R3", "VOTER creates election → 403", 403, () => api("POST", "/elections", { title: `Hack ${C.ts}`, startDate: iso(0), endDate: iso(864e5) }, as("va"))),
    check("R3", "VOTER + forged 'X-User-Role: ADMIN' → still 403", 403, () => api("POST", "/elections", { title: `Hack2 ${C.ts}`, startDate: iso(0), endDate: iso(864e5) }, { ...as("va"), headers: { "X-User-Role": "ADMIN" } })),
    check("R3", "Ballot stuffing: POST /results/vote from outside → 403", 403, () => api("POST", "/results/vote", { electionId: C.eid, candidateId: C.c1 }, as("admin"))),
    check("R3", "VOTER lists all users → 403", 403, () => api("GET", "/users", undefined, as("va"))),
    check("R3", "VOTER reads another user's profile → 403", 403, () => api("GET", `/users/${C.vb.userId}`, undefined, as("va"))),
    check("R3", "VOTER reads own profile → 200", 200, () => api("GET", `/users/${C.va.userId}`, undefined, as("va"))),
    check("R3", "ADMIN tries to vote → 403 (separation of duties)", 403, () => api("POST", "/votes", { electionId: C.eid, candidateId: C.c1 }, as("admin"))),
    // ---------- R4 ----------
    check("R4", "Duplicate candidate name (DB unique constraint) → 409", 409, () => api("POST", `/elections/${C.eid}/candidates`, { candidateName: "candidate one" }, as("admin"))),
    check("R4", "Remove candidate while ACTIVE → 409", 409, () => api("DELETE", `/elections/${C.eid}/candidates/${C.c2}`, undefined, as("admin"))),
    check("R4", "Optimistic lock: second PATCH bumps @Version", 200, () => api("PATCH", `/elections/${C.eid}`, { description: "patched again" }, as("admin")), r => r.data?.version > C.v1 ? true : `version ${C.v1} → ${r.data?.version}`),
    check("R4", "Voter A votes (forged X-User-Id ignored) → 201 + SHA-256 receipt", 201, () => api("POST", "/votes", { electionId: C.eid, candidateId: C.c1 }, { ...as("va"), headers: { "X-User-Id": "1" } }), r => hex64(r.data?.receipt) ? true : "no 64-hex receipt"),
    check("R4", "Voter A votes again → 409 (one voter, one vote)", 409, () => api("POST", "/votes", { electionId: C.eid, candidateId: C.c2 }, as("va"))),
    check("R4", "Voter B votes → 201", 201, () => api("POST", "/votes", { electionId: C.eid, candidateId: C.c2 }, as("vb"))),
    check("R4", "Voter A's ballot is stored under A's id (from JWT)", 200, () => api("GET", "/votes/me", undefined, as("va")), r => (r.data || []).some(v => v.electionId === C.eid) ? true : "vote not found for voter A"),
    check("R4", "VOTER results while ACTIVE → 403 (published after close)", 403, () => api("GET", `/results/${C.eid}`, undefined, as("va"))),
    check("R4", "ADMIN live summary: atomic tally = 2 votes", 200, () => api("GET", `/results/${C.eid}/summary`, undefined, as("admin")), r => r.data?.totalVotes === 2 ? true : `total ${r.data?.totalVotes}`),
    check("R4", "Audit: hash chain verifies (2 ballots)", 200, () => api("GET", `/votes/audit/${C.eid}`, undefined, as("admin")), r => r.data?.chainValid && r.data?.verifiedVotes === 2 ? true : r.data?.message),
  ]};
}
