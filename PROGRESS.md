# FindBack — Progress Log

This file is the running log of what has been built, verified, and what remains.
It is updated as work proceeds (newest status at the top of each section).

## Environment (verified 2026-12-04)

| Tool | Status |
| --- | --- |
| JDK | Oracle JDK 21.0.6 at `C:\Program Files\Java\jdk-21` (`JAVA_HOME` set) |
| Maven | Not installed globally → project uses the Maven Wrapper (`backend/mvnw`) |
| Node.js / npm | 22.16.0 / 11.4.1 |
| Git | 2.49 |
| Docker | **Not installed** (no Docker Desktop, no WSL distro) |
| PostgreSQL | No usable binaries on the machine → project-local PostgreSQL 17 in `.tools/` via `scripts/local-postgres.ps1` |

Ports chosen to avoid clashing with other local projects: PostgreSQL **5433**, backend **8088**, Vite dev server **5178**.

## Implementation plan

1. Repository scaffolding, ignore rules, progress log.
2. Backend skeleton: Spring Boot 4.1 (Java 21), Maven Wrapper, Flyway, PostgreSQL, health, OpenAPI, error handling.
3. Authentication: session-based Spring Security, BCrypt, CSRF (SPA cookie), rate-limited login, roles.
4. Reports: CRUD, campus locations, database-side search (PostgreSQL full-text + indexes), pagination, photos.
5. Matching engine: deterministic, explainable scoring (35/25/20/20), candidate filtering, evaluation dataset.
6. Ownership claims: private verification, PENDING→APPROVED/REJECTED/WITHDRAWN, locking + partial unique index, handover confirmation.
7. Notifications, claim conversations, moderation (flags, removals, suspensions), audit log, dashboard, history.
8. Deterministic demo seed + read-only public demo mode.
9. Frontend: React + TS strict + Vite + Tailwind + shadcn/ui, all 12 required pages.
10. Tests: JUnit/Mockito unit, Spring integration on real PostgreSQL, Vitest/RTL, Playwright E2E.
11. Benchmarks, CI (GitHub Actions), Docker, documentation, final report.

## Status

- [x] Step 1 — scaffolding
