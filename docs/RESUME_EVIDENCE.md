# Resume evidence

Everything here can be checked in the repository. Numbers come from test and benchmark output files, not from
memory. If you change the code, re-run the evaluation and benchmarks and update the numbers before reusing a
bullet.

## Resume bullets (pick 3)

**FindBack: Lost & Found Platform** | Java 21, Spring Boot, PostgreSQL, React, TypeScript | [GitHub](https://github.com/Suhail-Khan-06/FindBack) · [Live demo](https://findback-pozp.onrender.com)

1. Built a full-stack lost-and-found platform (Spring Boot 4 + PostgreSQL 17, React 19 + TypeScript) with
   session auth, CSRF, role- and ownership-based access control and private verification claims, backed by
   **118 backend tests on real PostgreSQL**, 48 frontend tests and 14 Playwright E2E tests.
2. Designed a deterministic, explainable matching engine (weighted text, location, time and attribute scores
   with per-signal reasons). On a held-out synthetic set it ranked the true item first in every query
   (R@1 = 1.00) and within the top 3 on an adversarial set (R@3 = 1.00).
3. Made ownership approval race-safe with row-level locking plus a partial unique index. Verified with an
   8-thread contention benchmark (30/30 rounds, exactly one approval). Cut unfiltered browse latency at 100k
   reports from **76.8 ms to 0.9 ms p50** using partial indexes and a capped count,
   found via EXPLAIN ANALYZE.

Alternative bullets:

- Implemented PostgreSQL full-text search (generated weighted `tsvector`, GIN index, injection-safe prefix
  queries) with p50 under 10 ms at 100k reports on a laptop.
- Hardened uploads and privacy: magic-byte validation, decompression-bomb guard, full re-encode to strip EXIF/GPS,
  visibility-checked image serving, and server-side rejection of phone numbers and emails in public text.
- Shipped as one Docker image (SPA served by Spring Boot) with a GitHub Actions pipeline: backend tests on
  Testcontainers, frontend lint/type/test/build, Playwright E2E against the packaged app, and a Docker build.

## Verified tech stack

Only what the code actually uses:

| Area | Verified in |
|---|---|
| Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Actuator) | `backend/pom.xml` |
| PostgreSQL 17, Flyway (7 migrations), full-text search, partial indexes | `backend/src/main/resources/db/migration` |
| springdoc OpenAPI / Swagger UI | `OpenApiConfig`, `/api/docs` |
| JUnit 5, Mockito, AssertJ, MockMvc, Testcontainers, embedded PostgreSQL | `backend/src/test` |
| React 19, TypeScript (strict), Vite 8, Tailwind CSS 4, Radix/shadcn, React Router 7, TanStack Query 5, React Hook Form, Zod | `frontend/package.json`, `frontend/src` |
| Vitest, Testing Library, Playwright | `frontend/src/**/*.test.tsx`, `frontend/e2e` |
| Docker (multi-stage), Docker Compose, GitHub Actions | `Dockerfile`, `docker-compose.yml`, `.github/workflows/ci.yml` |

Do **not** claim: Kubernetes, microservices, Redis, Kafka, machine learning or AI matching, or production users.
You **can** link the live demo: https://findback-pozp.onrender.com (a read-only demo with fictional data, not a
production service with real users).

## Pitches

**30 seconds.**
"FindBack is a lost-and-found platform for a campus. People report lost or found items, and a deterministic
matching engine ranks likely pairs and explains why: same location, found two hours later, same brand. To
prevent impostors, the finder sets a private question, approves claims explicitly, and the item is only marked
returned when both people confirm the handover. It's Spring Boot and PostgreSQL with a React front end. The parts
I'm proudest of are the concurrency safety on approvals and measuring performance at 100k reports, then fixing
what the measurements showed."

**2 minutes.** Add, in this order:
1. *Problem:* campus lost-and-found runs on WhatsApp groups. Posts get buried, anyone can claim anything, and
   people post phone numbers publicly.
2. *Matching:* `category × (0.35 text + 0.25 location + 0.20 time + 0.20 attributes)`. Unknown information
   is neutral, not negative. Each suggestion carries reasons. I evaluated on hand-written synthetic data with
   held-out sets, and I'm explicit that it's synthetic: it shows the rules behave, not real-world accuracy.
3. *Correctness:* two people approving at once. I lock the item row with `SELECT … FOR UPDATE`, and a partial
   unique index makes a second approved claim impossible even if the code regresses. A CyclicBarrier test and an
   8-thread benchmark prove it.
4. *Performance story:* at 100k reports, browse took 76.8 ms because of an exact count and a sort
   over 85k rows. Partial indexes that match the browse predicate, plus a count capped at 1,000, brought it to
   0.9 ms. My first version also capped keyword counts and made them 4x slower, because the LIMIT
   changed the plan; the benchmark caught that.
5. *Security:* session cookies with CSRF, ownership checks in every service, private DTOs, upload
   re-encoding, CSP. Each control is mapped to a test in SECURITY.md.

## Architecture decisions to mention

| Decision | One-line justification |
|---|---|
| Modular monolith | One transaction for approve + report update + notifications; cheap to host |
| Sessions over JWT | Same-origin SPA, HttpOnly cookies, instant logout and suspension |
| PostgreSQL FTS over Elasticsearch | Data is small and already in Postgres; a generated column can't drift |
| Pessimistic lock + DB constraint | Contention on one item is expected; the constraint is the last line of defence |
| Live matching, after-commit events | Always fresh; a matching failure never affects the user's report |
| Polling over WebSockets | Works on any free host and proxy; latency is acceptable for this use |

## Claim → evidence map

| Claim | Evidence |
|---|---|
| Backend tests run on real PostgreSQL | `support/TestDatabase.java`; CI job `backend` with `FINDBACK_TEST_DB=docker` |
| 118 backend tests pass | `./mvnw verify` output in FINAL_REPORT.md |
| 48 frontend tests pass | `npm test` output in FINAL_REPORT.md |
| E2E coverage of the full recovery journey | `frontend/e2e/recovery.spec.ts`; run result in FINAL_REPORT.md |
| Held-out R@1 = 1.00, hard-set R@3 = 1.00 | `docs/results/matching-evaluation.md`, `MatchingEvaluationTest` |
| Exactly one approval under contention | `ClaimConcurrencyTest`; benchmark "Concurrent approval" table in `docs/BENCHMARKS.md` |
| Browse 76.8 → 0.9 ms at 100k | `docs/BENCHMARKS.md` (before/after tables), `V7__browse_indexes.sql` |
| RETURNED only after both confirmations | `ck_claims_completion` in V5; `ClaimIntegrationTest.fullRecoveryWorkflow`; `ClaimPage.test.tsx` |
| Private data never public | `ReportDtos`; `claimDetailsAndAnswersArePrivateToTheParties`; E2E `browse.spec.ts` |
| Upload hardening | `ImageProcessor`; `uploadReencodesImageAndServesIt`, `rejectsFilesThatAreNotRealImages` |
| CSRF, RBAC, headers | `SecurityConfig`; `AuthIntegrationTest`; `ModerationIntegrationTest`; E2E `security.spec.ts` |
| CI pipeline | `.github/workflows/ci.yml`; green on GitHub Actions, including the Docker build and 14/14 E2E |
