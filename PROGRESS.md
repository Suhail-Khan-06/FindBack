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

- [x] 1. Scaffolding, ignore rules, progress log
- [x] 2. Backend skeleton: Spring Boot 4.1, Flyway, health, OpenAPI, problem-details errors
- [x] 3. Session auth, BCrypt, CSRF (SPA cookie), login/registration rate limits, roles
- [x] 4. Reports, campus locations, PostgreSQL full-text search with indexes, photo upload (re-encoded)
- [x] 5. Matching engine (35/25/20/20, explanations) and synthetic evaluation with held-out sets
- [x] 6. Claims: private verification, row lock + partial unique index, two-party handover, conversation
- [x] 7. Notifications, moderation (flags, removal, suspension, revoke), audit log, dashboard, history, stats
- [x] 8. Deterministic demo seed + read-only public demo mode
- [x] 9. Frontend: all 12 required pages plus the /demo guided tour, responsive, accessible, screenshots at desktop and mobile
- [x] 10. Tests: backend unit + integration (real PostgreSQL), Vitest/RTL, Playwright specs
- [x] 11. Benchmarks (10k and 100k reports), V7 browse indexes from benchmark findings, Docker, Compose, CI, docs
- [ ] Public deployment: blocked on account authorisation (see docs/DEPLOYMENT.md)

## Final verification (2026-12-04)

Backend 118 tests passing (0 skipped). Frontend: lint, typecheck and build clean, 48 tests. Playwright: 14
passing (the demo specs also passed against a read-only instance). Screenshots of 15 pages at desktop and mobile
sizes. See FINAL_REPORT.md.

## Log

- **Guided tour.** Added `/demo`: one click signs in as each fictional demo person and opens the right page.
  Works in read-only mode.
- **E2E findings.** After one party confirmed the handover, the waiting message disappeared (fixed, with a
  regression test). The suite also tripped the per-IP registration limit, which is correct behaviour, so E2E
  runs lift it via an environment variable.
- **Benchmarks.** The first run at 100k reports showed unfiltered browse at 77 ms p50: an exact count and a
  sort over all public rows. Added partial browse indexes (V7) and a capped count (`totalIsLowerBound`). Before
  and after numbers are in docs/BENCHMARKS.md.
- **Benchmark honesty.** At 10k rows PostgreSQL chose sequential scans for keyword search (415 pages, < 5 ms).
  The benchmark now records the planner's choice instead of asserting an index.
- **Memory.** The development machine runs with about 1 GB of free RAM. A background app run was stopped by
  the harness under memory pressure, so heavy steps (Maven, the app, Playwright) run one at a time.
- **SPA root 404.** The packaged jar returned 404 for `/` while MockMvc passed. Fixed with a view-controller
  forward; covered by a test.
- **Console noise.** Anonymous `/api/auth/me` returned 401 on every page load. Added an always-200
  `/api/auth/session`.
