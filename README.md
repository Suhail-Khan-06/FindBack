# FindBack: intelligent lost & found for a campus

FindBack helps people on a campus get lost belongings back. Owners report what they lost and finders report
what they found. A **deterministic, explainable matching engine** ranks likely pairs and says why. Ownership is
verified through a **private question** that only the real owner can answer. The item is marked returned only
after **both people confirm the handover**.

**Live demo:** https://findback-pozp.onrender.com · **[Guided tour →](https://findback-pozp.onrender.com/demo)**
(read-only public demo with fictional data; the free server sleeps when idle, so the first visit can take about a minute)

![Suggested matches with explanations](docs/screenshots/06-matches-desktop.png)

<p align="center">
  <img src="docs/screenshots/01-landing-mobile.png" width="200" alt="Landing page on a phone">
  <img src="docs/screenshots/02-browse-mobile.png" width="200" alt="Browse on a phone">
  <img src="docs/screenshots/10-claim-mobile.png" width="200" alt="Claim and private chat on a phone">
</p>

## Features

- **Lost and found reports** with category, colour, brand, campus location, time and an optional photo
  (re-encoded server-side; metadata stripped).
- **Search and filters** that run in PostgreSQL (full-text `tsvector` + GIN, partial indexes), with URL-synced
  filters and pagination.
- **Matching engine**: `category × (0.35 text + 0.25 location + 0.20 time + 0.20 attributes)`. Every suggestion
  lists matching, conflicting and unknown evidence. The score is a ranking signal, not a probability. No ML, no LLM.
- **Ownership claims**: the finder's private question, the claimant's answer, explicit approval, a private
  conversation and two-sided handover confirmation. Concurrency-safe: row lock plus a partial unique index, so
  there can never be two approved claims.
- **Notifications** (persistent, polled), a **dashboard**, and **recovery history** with time to return.
- **Moderation**: community flags, listing removal and restore, user suspension, claim revocation, an audit log,
  and weekly statistics.
- **Security**: session cookies with CSRF, RBAC and ownership checks on every endpoint, rate limiting, CSP and
  security headers, RFC 9457 errors, private fields never public. See [docs/SECURITY.md](docs/SECURITY.md).
- **Accessible and responsive**: keyboard and screen-reader friendly, mobile bottom navigation, skeleton
  loading.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript (strict), Vite 8, Tailwind CSS 4, shadcn/ui on Radix, React Router 7, TanStack Query 5, React Hook Form + Zod, Lucide |
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Actuator), springdoc OpenAPI |
| Database | PostgreSQL 17, Flyway migrations |
| Testing | JUnit 5, Mockito, AssertJ, Spring Boot Test + MockMvc, Testcontainers / embedded PostgreSQL, Vitest, Testing Library, Playwright |
| Delivery | Docker (multi-stage), Docker Compose, GitHub Actions; Render + Neon blueprint |

## Quick start

```bash
docker compose up --build
# open http://localhost:8088 and sign in as asha@findback.demo / findback-demo
```

Without Docker, see [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md#running-locally). Then open **/demo** for a guided tour: one click signs you in as each fictional demo person.
Demo data and scenarios are described in [docs/DEMO_GUIDE.md](docs/DEMO_GUIDE.md).

API docs: <http://localhost:8088/api/docs> (Swagger UI) · overview in [docs/API_DOCUMENTATION.md](docs/API_DOCUMENTATION.md).

## Architecture

```mermaid
flowchart LR
    B["React SPA"] -- "same-origin JSON<br/>session cookie + CSRF header" --> S["Spring Boot<br/>security · reports · matching · claims<br/>notifications · moderation · audit"]
    S --> D[("PostgreSQL 17")]
```

One deployable unit: Spring Boot serves the built SPA. The reasoning behind each decision is in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Quality

| Check | Command | Result |
|---|---|---|
| Backend unit + integration (real PostgreSQL) | `cd backend && ./mvnw verify` | 118 passed, 0 skipped |
| Frontend lint, types, tests, build | `cd frontend && npm run lint && npm run typecheck && npm test && npm run build` | clean; 48 tests passed |
| End-to-end (Playwright) | `cd frontend && npx playwright test` | 14 passed |
| Matching evaluation | `MatchingEvaluationTest` | [docs/results/matching-evaluation.md](docs/results/matching-evaluation.md) |
| Benchmarks | `PerformanceBenchmarkTest` | [docs/BENCHMARKS.md](docs/BENCHMARKS.md) |

## Documentation

| Doc | Contents |
|---|---|
| [ARCHITECTURE](docs/ARCHITECTURE.md) | Modules, request lifecycle, design decisions and trade-offs |
| [DATABASE_DESIGN](docs/DATABASE_DESIGN.md) | ER diagram, lifecycles, constraints, indexes, concurrency |
| [MATCHING_ALGORITHM](docs/MATCHING_ALGORITHM.md) | Formula, explanations, evaluation and its limits |
| [API_DOCUMENTATION](docs/API_DOCUMENTATION.md) | Conventions, endpoint map, worked example |
| [SECURITY](docs/SECURITY.md) | Threat model, controls mapped to tests, known limitations |
| [TESTING](docs/TESTING.md) | Test strategy, coverage by area, how to run |
| [BENCHMARKS](docs/BENCHMARKS.md) | Methodology and measured results |
| [DEPLOYMENT](docs/DEPLOYMENT.md) | Docker, free-hosting investigation, configuration |
| [DEMO_GUIDE](docs/DEMO_GUIDE.md) | Demo accounts, scenarios, walkthrough |
| [INTERVIEW_PREPARATION](docs/INTERVIEW_PREPARATION.md) | Q&A, files to study, learning guide |
| [RESUME_EVIDENCE](docs/RESUME_EVIDENCE.md) | Resume bullets and the evidence for each claim |

## Project status

Feature-complete, with CI green on every push. Deployed as a read-only public demo on Render (app) and Neon
(PostgreSQL) free tiers: https://findback-pozp.onrender.com. See [FINAL_REPORT.md](FINAL_REPORT.md).

All people and items in the demo data are fictional.
