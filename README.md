# Tamper-Resistant Digital Election & Vote Auditing System

## 📌 Project Overview

The **Tamper-Resistant Digital Election & Vote Auditing System** is a Service-Oriented Architecture (SOA) project designed to provide a secure and modular platform for conducting digital elections.

The system uses a **microservice architecture** where authentication, election management, voting, and result management are separated into independent services.

## 🎯 Objectives

- Provide secure user authentication using JWT.
- Manage elections through dedicated services.
- Allow authenticated users to cast votes.
- Maintain election and voting data securely.
- Generate and manage election results.
- Use service discovery for communication between microservices.
- Provide a modular and maintainable SOA-based architecture.

## 🏗️ System Architecture

```text
                         ┌───────────────────┐
                         │      Client       │
                         └─────────┬─────────┘
                                   │
                                   ▼
                         ┌───────────────────┐
                         │    API Gateway    │
                         └─────────┬─────────┘
                                   │
              ┌────────────────────┼────────────────────┐
              │                    │                    │
              ▼                    ▼                    ▼
       ┌─────────────┐      ┌──────────────┐     ┌──────────────┐
       │ Auth Service│      │Election      │     │Voting Service│
       │    JWT      │      │Service       │     │              │
       └─────────────┘      └──────────────┘     └──────┬───────┘
              │                    │                    │
              └────────────────────┼────────────────────┘
                                   ▼
                         ┌───────────────────┐
                         │  Result Service   │
                         └───────────────────┘

                         ┌───────────────────┐
                         │   Eureka Server   │
                         │ Service Discovery │
                         └───────────────────┘

                         ┌───────────────────┐
                         │    PostgreSQL     │
                         │     Database      │
                         └───────────────────┘

## ✅ Review 1 — Rubric Implementation

See **[civicvote/docs/REVIEW-1-RUBRIC-IMPLEMENTATION.md](civicvote/docs/REVIEW-1-RUBRIC-IMPLEMENTATION.md)** for how each rubric row is implemented, where the code is, and how to demo it.

- Default admin (seeded at startup): `admin@civicvote.edu` / `AdminPass123!` — public registration creates VOTER accounts only.
- All responses use one envelope: `{success, status, message, data | errors, path, timestamp}`.
- **Run it:** `cd civicvote && ./dev-db.sh start && mvn -B clean package -DskipTests && ./start-all.sh`, then open http://localhost:8080
- Presenter script for the review: [civicvote/docs/REVIEW-1-DEMO-SCRIPT.md](civicvote/docs/REVIEW-1-DEMO-SCRIPT.md)
- Terminal demo: `cd civicvote && ./demo.sh` (add `DEMO_TAMPER=1` to show vote-ledger tamper detection).
- Team workflow: [CONTRIBUTING.md](CONTRIBUTING.md) · CI: `.github/workflows/ci.yml`
