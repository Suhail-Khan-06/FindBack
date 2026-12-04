# FindBack — final report

Date: 4 December 2026. The work was done autonomously within the permissions granted (local development only;
no remote pushes, no accounts, no billing).

## Summary

FindBack is complete and verified locally. It has a Spring Boot 4.1 / Java 21 backend on PostgreSQL 17 and a
React 19 / TypeScript SPA served from the same origin. Every required role, workflow and page is implemented:

- deterministic, explainable matching with an honest synthetic evaluation;
- race-safe ownership verification and two-sided handover;
- notifications and private conversations;
- moderation with an audit trail;
- a deterministic fictional demo with a read-only public mode and an in-app guided tour.

Everything is tested at three levels. Benchmarks measured at 10k and 100k reports found a real scaling
problem, which was then fixed and re-measured.

**Deployed:** https://findback-pozp.onrender.com (Render free web service + Neon free PostgreSQL, read-only demo
mode, set up by the owner by following `docs/DEPLOYMENT.md`). Verified live:

- readiness UP and demo data present (20 reports);
- full CSP, `X-Frame-Options: DENY`, `nosniff`, HSTS;
- `Secure; HttpOnly; SameSite=Lax` session cookie and `Secure` CSRF cookie;
- Playwright `demo.spec.ts` + `browse.spec.ts` against the live URL: 5/5 passed, including the guided tour,
  private-field checks and `403 DEMO_READ_ONLY` on writes.

## Verification results (this machine)

| Check | Result |
|---|---|
| Backend `./mvnw verify` (unit + integration on embedded PostgreSQL 17.12, matching evaluation) | **118 tests, 0 failures, 0 errors, 0 skipped**, BUILD SUCCESS |
| Frontend `npm run lint` / `npm run typecheck` (strict) / `npm run build` | clean / clean / built |
| Frontend `npm test` (Vitest + Testing Library) | **48 passed** (7 files) |
| Playwright E2E against the packaged jar (installed Chrome) | **14 passed** (13 desktop + 1 Pixel 7). The demo specs also passed against a read-only instance (2/2). |
| Benchmark (`PerformanceBenchmarkTest`, on demand) | Completed; results in `docs/BENCHMARKS.md` and `docs/results/` |
| Concurrent approvals (8 threads × 30 rounds) | 30/30 rounds with exactly one approval, 0 anomalies |
| Browser inspection | 15 pages × desktop (1440×900) + mobile (390×844) captured in `docs/screenshots/`; no console errors |
| Docker image | Built successfully in GitHub Actions (not locally: Docker is not installed on this machine). Compose itself has not been run. |
| GitHub Actions | **All 4 jobs green** on `main` ([run](https://github.com/Suhail-Khan-06/FindBack/actions/runs/47379113563)): backend 1m, frontend 30s, Docker build 2m21s, E2E 14/14 passed. The first run failed because `mvnw` lacked the executable bit (committed from Windows); fixed in one commit. |

Nothing was skipped or disabled to get these results. The benchmark tag is excluded from the default build only
because of its run time, and it was run separately.

## Requirements checklist

| Requirement | Status | Where |
|---|---|---|
| Stack: React/TS strict/Vite/Tailwind/shadcn/Router/Query/RHF/Zod/Lucide; Java 21/Spring Boot/Security/JPA/Validation/PostgreSQL/Flyway/Maven Wrapper/OpenAPI | Done | `frontend/package.json`, `backend/pom.xml` |
| Modular monolith; no Redis/Kafka/ES/K8s/microservices | Done | `docs/ARCHITECTURE.md` |
| User role: register/login, lost/found reports with photos, edit/close/archive, browse/filter, matches, claims, review claims, notifications, handover, history | Done | pages + `report`, `claim`, `notification`, `dashboard` |
| Admin: moderation, disputes (claim review/revoke), audit, user restrictions (suspend), stats | Done | `AdminPage`, `moderation`, `audit` |
| Backend-enforced permissions | Done, tested | `SECURITY.md` control → test map |
| Sessions, BCrypt, CSRF, RBAC, ownership, rate limits, central errors, validation, secure cookies, same-origin | Done | `SecurityConfig`, `AuthService`, `GlobalExceptionHandler` |
| No public addresses, IDs, contacts or answers | Done, tested | `ReportDtos`, `SensitiveDataGuard`, E2E `browse.spec.ts` |
| Matching 35/25/20/20, ranked with score and explanation, not a probability, no LLM | Done | `docs/MATCHING_ALGORITHM.md` |
| Labelled synthetic evaluation with held-out sets, P@K/R@K, honest | Done | `docs/results/matching-evaluation.md` |
| DB-side search with indexes | Done, measured | `ReportSearchRepository`, V2 + V7, `docs/BENCHMARKS.md` |
| Claims PENDING→APPROVED/REJECTED/WITHDRAWN, private question, handover, RETURNED after both, no double approval, never auto-approve | Done; DB constraints + tests for duplicates, concurrency and unauthorized access | V5, `ClaimIntegrationTest`, `ClaimConcurrencyTest` |
| Persistent notifications, private conversation (polling) | Done | `notification`, `ClaimConversation` |
| Images: validated, safe names, metadata stripped, no private images via public URLs | Done, tested | `ImageProcessor`, `photosFollowTheReportsVisibility` |
| Dashboard, history, admin stats from the DB | Done | `DashboardService`, `StatsService` |
| UI: 12 pages, responsive, accessible, skeletons, restrained palette, original logo | Done, plus the `/demo` tour | `docs/screenshots/` |
| Deterministic fictional seed: wallet pair, two bags, earphones with candidates, incorrect claim, returned keys | Done, plus a half-confirmed handover and a flagged listing | `DemoDataSeeder`, `DemoDataSeederTest` |
| Public demo read-only with a guided walkthrough | Done | `DemoReadOnlyFilter`, `/demo`, `docs/DEMO_GUIDE.md` |
| Unit, integration, frontend and E2E tests; lint/typecheck/builds pass | Done | above |
| Benchmarks with methodology, no invented numbers | Done | `docs/BENCHMARKS.md` + raw outputs |
| Incremental commits, GitHub Actions | Done (see `git log`); CI configured | `.github/workflows/ci.yml` |
| Free hosting investigated, Compose provided, blocker documented | Done | `docs/DEPLOYMENT.md` |
| Docs: README, CLAUDE.md, PROGRESS.md and the 11 docs/ files; screenshots and diagrams (Mermaid) | Done | repository root, `docs/` |
| Resume deliverables (3 bullets, verified stack, pitches, decisions, claim → evidence) | Done | `docs/RESUME_EVIDENCE.md` |

## Notable findings during verification

1. **Browse did not scale.** At 100k reports, unfiltered browse took 76.8 ms p50, because of an exact count
   over 85k rows and a sort of every public row. Partial indexes matching the browse predicate (V7) and a count
   capped at 1,000 brought it to **0.9 ms**.
2. **The first fix regressed keyword search 4×.** A LIMIT inside the count changed the plan. The benchmark caught
   it; keyword queries now keep exact counts. All three raw runs are committed.
3. **Planner honesty.** At 10k rows PostgreSQL correctly prefers a sequential scan for keyword search. The
   benchmark reports the chosen plans rather than asserting index use.
4. **E2E found a UX bug.** After one party confirmed the handover, the page stopped saying that the other party
   still had to. Fixed, with a regression test.
5. **Packaged-jar-only bug.** `/` returned 404 from the real jar while MockMvc passed. Fixed with a
   view-controller forward and a test.

## Deviations and limitations (honest list)

- The live demo runs on free tiers: the app sleeps after 15 minutes idle (about a minute to wake), and the free
  database is limited to 1 GB.
- **Matching evaluation is synthetic and small** (25 + 15 held-out queries, written by the same author as the
  rules). It shows the rules behave as designed, not real-world accuracy.
- **Rate limits are in memory** (single instance). There is no email verification or password reset (it needs
  an email provider account).
- **Benchmarks are single-machine** (PostgreSQL on the same laptop, no network). There are no multi-user
  throughput numbers.
- Matching latency grows with candidates in the time window: 111 ms p50 at 100k reports, about 18 ms at 10k.
  Fine for campus scale; a tighter SQL prefilter is the documented next step.
- The development machine had about 1 GB of free RAM. One background app run was stopped by the harness under
  memory pressure, so heavy steps were run one at a time. This had no effect on results.

## How to continue

1. Done: pushed to https://github.com/Suhail-Khan-06/FindBack, and CI is green.
2. Done: live at https://findback-pozp.onrender.com. Turn on Render auto-deploy so pushes to `main` update it.
3. Optional next features: email verification, Spring Session JDBC for multiple instances, a tighter matching
   prefilter, image similarity.

## Where things are

- Run it: `docker compose up --build`, or the no-Docker steps in `docs/DEPLOYMENT.md`. Then open `/demo`.
- Learn it: `docs/INTERVIEW_PREPARATION.md` (files to study, 40 Q&A, Spring learning guide).
- Claim it: `docs/RESUME_EVIDENCE.md`.
- History: `PROGRESS.md` and `git log`.
