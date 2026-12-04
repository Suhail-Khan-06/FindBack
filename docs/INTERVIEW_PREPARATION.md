# Interview preparation

A study guide for explaining FindBack in SDE interviews. Every answer points at real code. Before an
interview, open the files listed and make sure you can walk through them without notes.

## The 60-second mental model

> A campus lost-and-found. People post **lost** or **found** reports. A deterministic engine ranks likely
> matches and explains why. The owner **claims** a found item by answering the finder's private question. The
> finder approves explicitly, they chat privately, and the item becomes **RETURNED** only when **both** confirm
> the handover. Moderators handle abuse. One Spring Boot app, one PostgreSQL database, a React SPA served
> from the same origin.

## Files to study, in this order

| # | File | Why |
|---|---|---|
| 1 | `backend/src/main/java/com/findback/claim/ClaimService.java` | The core workflow: locking, state checks, notifications, audit. The most likely deep-dive. |
| 2 | `backend/src/main/resources/db/migration/V5__claims_and_messages.sql` | Partial unique indexes and the completion CHECK: database-level guarantees. |
| 3 | `backend/src/main/java/com/findback/matching/MatchScorer.java` | The scoring formula, neutral handling of unknowns, explanation building. |
| 4 | `backend/src/main/java/com/findback/matching/TextAnalyzer.java`, `Similarity.java` | Normalisation, stemming, synonyms, Dice and Levenshtein. |
| 5 | `backend/src/main/java/com/findback/config/SecurityConfig.java` | Filter chain, CSRF, headers, URL rules. |
| 6 | `backend/src/main/java/com/findback/report/ReportSearchRepository.java` | Dynamic SQL with bound parameters, safe tsquery, pagination. |
| 7 | `backend/src/main/java/com/findback/common/GlobalExceptionHandler.java` | RFC 9457 problem details and error codes. |
| 8 | `backend/src/test/java/com/findback/claim/ClaimConcurrencyTest.java` | How the race condition is proven, not just claimed. |
| 9 | `backend/src/test/java/com/findback/support/IntegrationTest.java`, `TestDatabase.java` | Real PostgreSQL in tests (Testcontainers / embedded). |
| 10 | `frontend/src/lib/api.ts` | CSRF bootstrap, one retry, typed errors. |
| 11 | `frontend/src/pages/ClaimPage.tsx` | Role-based actions, confirmation dialogs, polling chat. |
| 12 | `backend/src/main/java/com/findback/image/ImageProcessor.java` | Upload hardening. |

## Questions and answers

### Architecture and design

**1. Why a modular monolith and not microservices?**
One team, one domain, campus scale. A claim approval changes a claim and a report and creates notifications.
In a monolith that is one ACID transaction; across services it would be a saga with compensations. Packages
(`report`, `matching`, `claim`, …) keep boundaries, so a module could be extracted later if it ever needed
independent scaling. Hosting cost is also one small container.

**2. Walk me through what happens when a user submits a found report.**
`POST /api/reports/found` → security filters (session, CSRF) → `ReportController` validates `ReportForm` →
`ReportService.create` checks the location, the date (not in the future, in campus time) and the
sensitive-data guard, saves, writes an audit event, and publishes `ReportSavedEvent`. After the transaction
commits, `MatchingService.onReportSaved` runs in a new transaction: it loads candidates, scores them, inserts new
pairs into `match_suggestions` (unique per pair) and notifies both owners.

**3. Why run matching after commit instead of inline?**
So a matching failure or slow scoring can never roll back or delay the user's report. `@TransactionalEventListener(AFTER_COMMIT)`
also guarantees matching sees committed data. The trade-off is that suggestions are recorded a few milliseconds
later, which is acceptable here.

**4. Why compute suggestions live instead of storing them?**
Reports get edited, closed and returned. Stored scores would go stale and need invalidation. Live scoring is
cheap (see BENCHMARKS.md), so I store only the fact that a pair was announced, to avoid duplicate
notifications.

**5. Why session cookies instead of JWT?**
Same-origin SPA, so cookies just work. HttpOnly means XSS cannot steal the session. Logout and suspension take
effect immediately because the state is on the server, whereas a JWT stays valid until it expires. Downside:
sessions are per instance. To scale out I'd add Spring Session JDBC (same database, no Redis).

**6. How do you prevent N+1 queries?**
Search returns an id page first, then loads those entities with `@EntityGraph(attributePaths = "owner")` in one
`IN` query. Dashboard and statistics use SQL aggregates via `JdbcTemplate` rather than loading entities and
counting in Java.

**7. How is the SPA served, and why?**
Spring Boot serves the built files: hashed `/assets/**` with a one-year immutable cache, and `index.html` with
`no-cache` as the fallback for client routes (`SpaWebConfig`). Same origin means no CORS, simple CSRF and one
deployable unit.

### Concurrency and data integrity

**8. Two finders click approve on two different claims for the same item at the same time. What happens?**
Each `approve` begins with `SELECT … FOR UPDATE` on the item's report row (`findByIdForUpdate`). The second
transaction blocks until the first commits, then re-checks: the report is now `HANDOVER_PENDING` and an approved
claim exists, so it throws `409 ALREADY_APPROVED`. As a last line of defence, the partial unique index
`ux_claims_one_approved_per_report` makes a second APPROVED row impossible even if someone bypasses the
service. `ClaimConcurrencyTest` fires both approvals behind a `CyclicBarrier`, and the benchmark repeats it
with 8 threads for 30 rounds.

**9. Why lock the report and not the claim?**
The invariant ("one approved claim per item") is about the item. Locking each claim row wouldn't stop two
different claims from being approved concurrently. Locking the report serialises exactly the decisions that
conflict and nothing else.

**10. Why not optimistic locking for approvals?**
I do use `@Version` for report edits. For approvals, contention on the same item is the expected case, not
the exception. A pessimistic lock gives the loser a clean, deterministic `409` after a few milliseconds instead of
a retry loop. Both strategies are backed by the database constraint anyway.

**11. How do you guarantee an item is only RETURNED after both confirmations?**
`Claim.confirmHandover` records the party's timestamp and reports completion only when both exist. The CHECK
constraint `ck_claims_completion` makes `completed_at` impossible without both timestamps and APPROVED status,
so the guarantee holds even against a bug.

**12. What if the same person double-clicks "Send claim"?**
The service checks for an existing open claim, and the partial unique index
`ux_claims_one_open_per_claimant` catches the race. The service turns `DataIntegrityViolationException` into
`409 DUPLICATE_CLAIM`. The UI also disables the button while submitting, but that's convenience, not the control.

**13. How do you test that a failed approval doesn't leave partial state?**
`ClaimRollbackTest` uses a Mockito spy to make the notification step throw after the claim and report were
already modified in memory, then asserts both rows are unchanged in the database: approval is atomic.

### Matching

**14. Explain the matching score.**
`categoryFactor × (0.35 text + 0.25 location + 0.20 time + 0.20 attributes)`. Text is Dice overlap on
normalised tokens (stop words removed, plurals stemmed, synonyms canonicalised, one-typo tolerance), saturating
at 0.6. Location is 1 − distance/800 m. Time decays with a 72 h half-life after a 6 h grace period. Attributes
are 60% colour and 40% brand. Missing information scores a neutral 0.5.

**15. Why is missing information 0.5 and not 0?**
Finders often don't know the brand. Scoring unknown as 0 would punish the true match for missing data. 0.5
means "no evidence either way", while a real contradiction (red vs black) scores 0.

**16. Is the score a probability?**
No. It's a ranking signal; I never calibrated it against real outcomes. The UI says so and shows the reasons
instead. A probability would need labelled real data and calibration (for example Platt scaling).

**17. How did you choose the weights and threshold, and how do you know it works?**
The weights reflect how discriminative each signal is (descriptions are richest; colour and brand are often
missing). I tuned the saturation, half-life and threshold on a synthetic tuning set, froze them, then
evaluated on held-out sets I wrote afterwards. Held-out: R@1 = 1.0. The adversarial hard set: R@1 = 0.58,
R@3 = 1.0. I'm careful to say these are synthetic and small, so they show the rules behave as intended, not
real-world accuracy.

**18. Why not use an LLM or embeddings?**
The requirements asked for deterministic and explainable matching. An LLM adds cost, latency, non-determinism
and data-privacy concerns (sending personal item descriptions to a third party). The rule-based engine is
unit-testable, its output is reproducible, and every point of the score has a human-readable reason.

**19. How does it scale?**
SQL narrows candidates by type, status, compatible category, other owner and a time window, all indexed. Then
scoring is O(candidates × tokens²) in the worst case, on short texts. Measured timings at 10k and 100k reports
are in BENCHMARKS.md. If it got slow, the next steps would be a tighter SQL prefilter (location zone,
full-text pre-ranking) before any caching.

### Search and database

**20. How does search work?**
A generated `tsvector` column (title weight A, brand B, description C) with a GIN index. User text becomes a
prefix tsquery (`blue wal` → `blue:* & wal:*`) after stripping everything except letters and digits, so
there's no operator injection. Results are ranked with `ts_rank` and filtered by indexed columns; the sort has an `id`
tiebreaker for stable pagination.

**21. Why PostgreSQL full-text search instead of Elasticsearch?**
The data is small and already in PostgreSQL. A generated column can't drift out of sync, while a separate
search cluster needs indexing pipelines and its own operations. If we needed typo-tolerant browse search,
`pg_trgm` would be the next step before a new system.

**22. Your benchmark showed PostgreSQL ignoring the GIN index at 10k rows. Is that a problem?**
No. The planner estimated that reading 415 pages sequentially was cheaper than index lookups plus a
sort, and the query took under 5 ms. Indexes matter as the table grows, which is why the benchmark also
runs at 100k rows and records what the planner chooses there. I report what PostgreSQL chose instead of
forcing it.

**22b. Tell me about a performance problem you found and fixed.**
At 100k reports, unfiltered browse took 77 ms p50 while keyword search took 7 ms. EXPLAIN showed two problems.
`status IN (two values)` stopped the `(type, status, created_at)` index from returning rows in order, so
PostgreSQL sorted 42k rows for every page. And the exact count scanned 85k rows. I added partial indexes whose
`WHERE` clause matches the browse filter, so rows come out pre-sorted and `LIMIT 12` stops early, and capped the
count at 1,000 ("1,000+ items"). Browse dropped to 0.9 ms. My first version capped keyword counts too, and the
benchmark showed keyword search getting 4x slower: the LIMIT made the planner walk the browse index instead of
using GIN. So keyword queries keep an exact count. Lesson: measure after the fix, not just before
(`docs/BENCHMARKS.md`).

**23. Why Flyway with `ddl-auto: validate`?**
The schema is reviewed SQL, versioned in git and identical in every environment. Hibernate only verifies that
the entities match, so it can never silently alter a production table.

**24. What are partial indexes and where do you use them?**
Indexes with a `WHERE` clause. I use them for uniqueness on a subset (one APPROVED claim per item, one OPEN flag
per reporter) and for a small hot index on unread notifications (`WHERE read_at IS NULL`), which the badge
polls every 30 seconds.

### Security

**25. How do you protect against CSRF with a SPA?**
Spring Security's cookie-to-header pattern: the `XSRF-TOKEN` cookie is readable by JS, and the app copies
it into the `X-XSRF-TOKEN` header. An attacker's site can make the browser send cookies but can't read them to
set the header. `SameSite=Lax` adds a second layer. On an expired token the client gets `CSRF_INVALID` and
retries once with a fresh token.

**26. How do you prevent IDOR?**
Every service method loads the row and checks the actor: `isOwnedBy`, `requireFinder`, participant checks for
claims and chats. Reports the caller may not see return 404, not 403, so their existence doesn't leak. There are
integration tests for each rule.

**27. How do you keep personal data private?**
Separate DTOs per audience. Public summaries never include email, private notes or the expected answer. The
verification answer is visible only to the claimant, the finder and moderators. Names show as "First L.". Public
text fields reject emails and long digit sequences (phones, ID numbers), so contact happens only in the private
chat.

**28. How are uploads secured?**
Format detection from magic bytes (JPEG/PNG only), a 5 MB limit, a dimension check before decoding
(decompression bombs), full re-encode (strips EXIF GPS and any appended payload), random UUID filenames, and
serving through an endpoint that applies the report's visibility.

**29. How do you handle brute-force logins?**
Failed attempts are counted per email (5 per 15 minutes) and per IP (30, because campuses sit behind NAT),
returning 429. The error message doesn't reveal whether the email exists. Limits are in memory, which is fine
for one instance; for several I'd move the counters to a PostgreSQL table.

**30. What is in your Content Security Policy and why `'unsafe-inline'` for styles?**
`default-src 'self'`, `script-src 'self'`, `object-src 'none'`, `frame-ancestors 'none'`, etc. Styles allow
inline because Radix UI positions popovers with inline styles. Scripts stay strictly same-origin, which is
where XSS risk is.

### Testing

**31. Why real PostgreSQL in tests instead of H2?**
The features under test are PostgreSQL-specific: `tsvector`, partial unique indexes, `FOR UPDATE`, CHECK
constraints, `generate_series`. H2 would either fail or, worse, pass where PostgreSQL wouldn't. Tests use
Testcontainers when Docker is available and fall back to the real PostgreSQL 17 binaries (zonky) otherwise.

**32. How do you test concurrency deterministically?**
A `CyclicBarrier` releases all threads at once so they really contend. The assertions are about invariants
(exactly one APPROVED row in the database), not timing. A second test bypasses the service and inserts directly,
to prove the constraint itself.

**33. What does your E2E suite cover?**
Playwright against the packaged app: the full recovery journey with two browser contexts (finder and owner),
a declined impostor, cookie flags, CSRF rejection, admin RBAC in UI and API, security headers, search,
private-field exposure, moderation removal, and a mobile layout check.

### Frontend

**34. How is server state managed?**
TanStack Query, with one query key per resource. Mutations invalidate exactly the affected keys (for example,
a claim action invalidates the claims, the item's report, the dashboard and the conversation). There is no global
store, because the server is the source of truth.

**35. How do forms validate?**
React Hook Form with Zod schemas that mirror the server's rules, for instant feedback. The server stays
authoritative: its `errors[{field, message}]` are mapped back onto the form fields.

**36. What did you do for accessibility?**
Semantic landmarks and a skip link; labelled inputs; radio groups with roles for category and colour; focus-
visible rings; dialogs with focus traps (Radix); status conveyed with text and icons, never colour alone; a
data-table alternative for the chart.

### Behavioural and trade-offs

**37. What was the hardest bug?**
The root URL returned 404 in the packaged jar while MockMvc tests passed: Spring's resource resolver drops
empty paths, and the welcome page only looks at default locations. I found it by testing the real jar, fixed it
with a view-controller forward, and added a test. Lesson: test the artifact you ship, not just the slices.

**38. What would you do with another month?**
Email verification and password reset (needs an email provider), Spring Session JDBC for horizontal scaling,
learning the matching weights from real outcomes, image similarity as an extra signal, and WebSocket or SSE
for chat if polling became a measurable load.

**39. What are the limitations you'd mention honestly?**
Synthetic evaluation data, English-only text analysis, in-memory rate limits, no email verification, and no
public deployment yet because it needs account authorisation.

## Java and Spring learning guide

Topics in the order this codebase uses them, each with where to see it:

| Topic | Learn | See it in |
|---|---|---|
| Records, switch expressions, `var`, text blocks | Java 21 language features | DTOs in `*Dtos.java`; SQL text blocks in `StatsService` |
| Dependency injection | Constructor injection, `@Component`/`@Service`, why no field injection | every service |
| Configuration properties | `@ConfigurationProperties` with records, env-var overrides | `FindBackProperties`, `application.yml` |
| Spring MVC | `@RestController`, `@Valid`, `@PathVariable`, `@RequestParam` validation | `ReportController` |
| Bean Validation | `@NotBlank`, `@Size`, custom messages; how errors become 400s | `ReportForm`, `GlobalExceptionHandler` |
| JPA basics | Entities, `@ManyToOne`, fetch types, `@Version`, dirty checking | `Report`, `Claim` |
| Spring Data | Derived queries, `@Query`, `@EntityGraph`, `@Lock(PESSIMISTIC_WRITE)` | `ReportRepository`, `ClaimRepository` |
| Transactions | `@Transactional`, propagation `REQUIRES_NEW`, `readOnly`, rollback rules | `ClaimService`, `MatchingService` |
| Events | `ApplicationEventPublisher`, `@TransactionalEventListener` | `ReportService` → `MatchingService` |
| Spring Security | Filter chain, `SecurityContextRepository`, CSRF, `@PreAuthorize`, `UserDetailsService` | `SecurityConfig`, `AuthService` |
| JDBC | `NamedParameterJdbcTemplate`, mapping rows to records | `ReportSearchRepository`, `StatsService` |
| Flyway | Versioned migrations, never editing applied ones | `db/migration` |
| Testing | JUnit 5, `@Nested`, parameterised tests, MockMvc, AssertJ, Mockito | `src/test` |
| Observability | Actuator health groups, structured logs, MDC | `application*.yml`, `RequestIdFilter` |

Suggested practice: add a small feature end to end. For example, "reports can be bookmarked": a Flyway V7
migration, an entity, a repository, a service with ownership checks, a controller, an integration test, a query
hook and a button. That exercises every layer above.
