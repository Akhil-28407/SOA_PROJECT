# CivicVote — React frontend

React 18 · Vite · React Router · Framer Motion · Tailwind CSS · Lucide icons (Inter font bundled, works offline).

| Route | Page |
|---|---|
| `/` | Landing page: animated hero, live platform status, features, workflow, architecture |
| `/login` | Sign in with **password** or **one-time code (OTP)** |
| `/register` | Voter registration with password-strength meter |
| `/app` | Dashboard (role-aware) |
| `/app/elections`, `/app/elections/:id` | Browse / filter / search elections; admin CRUD + candidates |
| `/app/vote/:id` | Voting booth → confirmation → receipt (confetti) |
| `/app/results` | Animated tallies (live for admins, sealed for voters until close) |
| `/app/receipts`, `/app/profile` | SHA-256 receipts; profile, password, token lifetimes |
| `/app/admin/*` | Users, audit ledger (tamper demo), system health & load balancing, live rubric checks |
| `/console.html` | Previous technical console (kept for demos) |

## Develop
```bash
npm install
npm run dev          # http://localhost:5173 — API calls are proxied to the gateway on :8080
```

## Build (what the gateway serves)
```bash
npm run build        # writes into ../api-gateway/src/main/resources/static
cd .. && ./stop-all.sh && (cd api-gateway && mvn -B -q package -DskipTests) && ./start-all.sh
```
The built files are committed, so the platform runs without Node.js installed. Rebuild only after changing the UI.
