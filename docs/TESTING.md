# Testing

| Layer | Tool | Where | Runs in CI |
|---|---|---|---|
| Backend unit | JUnit 5, AssertJ, Mockito | `backend/src/test/java/**` (no Spring context) | yes |
| Backend integration | Spring Boot Test, MockMvc, **real PostgreSQL 17** | `*IntegrationTest`, `Claim*Test`, `DemoDataSeederTest` | yes |
| Matching evaluation | JUnit, labelled synthetic data | `MatchingEvaluationTest` → `target/evaluation/` | yes |
| Benchmarks | JUnit (tag `benchmark`) | `PerformanceBenchmarkTest` → `target/benchmarks/` | no (on demand) |
| Frontend unit/component | Vitest, Testing Library, jsdom | `frontend/src/**/*.test.ts(x)` | yes |
| End-to-end | Playwright (Chromium; desktop and Pixel 7) | `frontend/e2e/*.spec.ts` | yes |
| Static checks | `tsc -b` (strict), ESLint, Java compiler | — | yes |

## Running

```bash
# Backend: all unit + integration tests and the matching evaluation
cd backend && ./mvnw verify

# Only the benchmark (writes target/benchmarks/benchmark-results.md)
./mvnw test -Dtest=PerformanceBenchmarkTest -DexcludedTestGroups=none

# Frontend
cd frontend && npm run lint && npm run typecheck && npm test && npm run build

# E2E: start the app with demo data and FINDBACK_SECURITY_REGISTRATIONSPERIPPERHOUR=1000 (see Results below), then
cd frontend && npx playwright install chromium && npx playwright test
#   use an installed Chrome instead of a download:  PW_CHANNEL=chrome npx playwright test
#   another host:                                   E2E_BASE_URL=http://host:port npx playwright test
```

### Which PostgreSQL the backend tests use

`support/TestDatabase` starts **one PostgreSQL 17 per test JVM** and shares it across test classes:

- **Testcontainers** (`postgres:17-alpine`) when Docker is available, which is how CI runs (`FINDBACK_TEST_DB=docker`).
- Otherwise **zonky embedded-postgres**: the official PostgreSQL 17 binaries run as a local process. This is how
  the tests ran on the development machine, which has no Docker.

Either way, Flyway applies the real migrations and the tests exercise genuine PostgreSQL behaviour: full-text
search, partial unique indexes, `SELECT … FOR UPDATE`, CHECK constraints. H2 is not used anywhere.
`IntegrationTest` truncates all tables between tests, so each test starts clean.

## What is covered

### Backend

| Area | Key tests |
|---|---|
| Auth | Registration hashes the password and starts a session; case-insensitive duplicate email; input validation; wrong password does not reveal which field was wrong; login rate limiting (429); CSRF required; JSON 401 for anonymous users; logout ends the session; security headers; `/api/auth/session` |
| Reports | Private notes visible only to the owner; the verification question is hidden from anonymous visitors; phone numbers and emails rejected in public fields; per-field validation errors; only the owner edits or closes; archived reports hidden from others; writes need auth |
| Search | Type filter and inactive exclusion; prefix and stemmed keywords; tsquery operator neutralisation; category, location and date-range filters; deterministic sort and pagination; oversized pages rejected |
| Photos | Re-encoding and downscaling to 1600 px; fake images rejected; only the owner uploads; archived reports' photos not served to others |
| Matching | `TextAnalyzer` (normalisation, stop words, stemming, synonyms); `Similarity` (Dice, typo pairs, determinism); `MatchScorer` (each component, neutral unknowns, related categories, explanations, tier boundaries); `MatchingEngine` (true match above distractors, candidate filter, threshold and limit, deterministic tie-breaking under shuffles); integration (suggestions and one-time notifications after commit, owner-only access) |
| Claims | Full workflow: claim → approve → chat → both confirm → RETURNED; competing claims closed on return; second approval rejected; duplicate open claims rejected; finders cannot claim their own items, and lost reports cannot be claimed; no linking someone else's lost report; answers private to the parties; only the finder decides and only the claimant withdraws; withdrawing an approved claim reopens the item; the conversation is limited to the two parties; daily claim limit |
| Concurrency | Simultaneous approvals of different claims approve exactly one; the database rejects a second APPROVED row and duplicate open claims even when the service is bypassed; approval is atomic under a simulated late failure |
| Moderation | Every admin endpoint returns 403 for users; flag → remove → restore; suspension blocks login and live sessions; admins cannot be suspended; revoke; stats; dashboard and history |
| Web and config | SPA fallback for client routes; root forward; asset caching; missing files and unknown API paths return 404, not HTML; public meta config; `CSRF_INVALID` code; read-only demo blocks every write but allows browsing and sign-in |
| Demo seed | All scenarios exist with the expected states; the keys recovery took 26 h; no messages after completion |

### Frontend

| File | Covers |
|---|---|
| `lib/api.test.ts` | CSRF header on unsafe requests; token bootstrap when the cookie is missing; one automatic retry on `CSRF_INVALID`; problem-detail parsing into `ApiError`; network errors; repeated query parameters |
| `lib/lib.test.ts` | Open-redirect guard (`safeNext`); client privacy guard parity with the server (including "Sony WH1000XM4" allowed); image scaling maths; campus-time formatting; chart ticks |
| `pages/AuthPages.test.tsx` | Client-side validation; server messages; server field errors mapped to inputs; only safe `next` redirects |
| `pages/ReportFormPage.test.tsx` | Found reports require a question; phone numbers flagged before submit; normalised payload, then redirect to matches |
| `pages/MatchesPage.test.tsx` | Ranked candidates with score, tier and explanation; "This is mine" links the lost report; explained empty state |
| `pages/ClaimPage.test.tsx` | Finder must confirm before approving (never automatic); claimant sees only allowed actions; a party who already confirmed is told the other side still has to (a bug found by E2E); RETURNED shown only after both confirmations |
| `components/RequireAuth.test.tsx` | Redirect to login with `next`; regular users kept out of moderation; content rendered for the right role |

### End-to-end (Playwright)

| Spec | Scenario |
|---|---|
| `recovery.spec.ts` | Two real browser sessions: finder posts a found wallet with a private question; owner posts a lost wallet, sees the explained match, claims (never sees the expected answer); finder is notified and approves; they chat; both confirm; item RETURNED; appears in history. Plus: an impostor's wrong answer is declined and the item stays claimable. |
| `security.spec.ts` | Anonymous redirect to login; `HttpOnly`/`SameSite` session cookie; a POST without a CSRF token gets 403; users cannot reach `/admin` or `/api/admin`; CSP, `X-Frame-Options`, `nosniff` |
| `browse.spec.ts` | Search and filter sync with the URL; empty state; public item pages expose no private fields |
| `moderation.spec.ts` | A user flags a spam listing; the admin removes it; the audit log records it; it disappears from browse; the owner is notified |
| `mobile.spec.ts` | Bottom navigation and the report flow on a Pixel 7 viewport, with no horizontal overflow |
| `demo.spec.ts` | The guided tour signs in as each demo person and lands on the right page; the demo banner states the mode; in read-only mode a write returns `403 DEMO_READ_ONLY` |

## Results (4 December 2026, development machine)

| Suite | Result |
|---|---|
| Backend `./mvnw verify` (embedded PostgreSQL 17) | **118 tests, 0 failures, 0 errors, 0 skipped**, BUILD SUCCESS |
| Frontend `npm test` | **48 tests in 7 files, all passed** |
| Frontend `npm run lint`, `npm run typecheck`, `npm run build` | clean |
| Playwright (`PW_CHANNEL=chrome`, against the packaged jar) | **14 tests, all passed** (13 desktop + 1 mobile). `demo.spec.ts` was also run against a read-only demo instance: 2/2 passed. |

The E2E run found two real issues:

1. Once a party had confirmed the handover, the action panel vanished and nobody was told the other side still
   had to confirm. Fixed in `ClaimPage.tsx`, with a regression unit test.
2. The suite tripped the app's own limit of 10 registrations per IP per hour. That is correct product
   behaviour, so E2E runs start the app with `FINDBACK_SECURITY_REGISTRATIONSPERIPPERHOUR=1000` (set in CI).

See also [../FINAL_REPORT.md](../FINAL_REPORT.md). No test is
skipped or disabled: `-DexcludedTestGroups=benchmark` only keeps the slow benchmark out of the default build,
and it is run and reported separately.

## Writing new tests

- Backend integration tests extend `IntegrationTest` and use `Fixtures` (`fixtures.user(...)`,
  `fixtures.found(owner, form("Title")...)`, `as(user)` for MockMvc authentication, `principal(user)` for
  service calls).
- Frontend page tests use `mockApi({ 'GET /api/…': body })` and `renderAt(<Page />, { route, path })` from
  `src/test/utils.tsx`. Unknown routes fail loudly instead of returning undefined.
- E2E tests register fresh users (`register(browser, name)`), so they can be re-run against the same database.
