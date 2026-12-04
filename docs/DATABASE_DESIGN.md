# Database design

PostgreSQL 17. Flyway owns the schema in `backend/src/main/resources/db/migration` (V1–V7), and Hibernate is
set to `validate` only, so it never alters tables. All timestamps are `TIMESTAMPTZ` (UTC storage); the campus
time zone (`Asia/Kolkata`) is applied only when filtering by calendar date and when displaying.

## Entity–relationship diagram

```mermaid
erDiagram
    users ||--o{ reports : "owns"
    campus_locations ||--o{ reports : "located at"
    reports ||--o{ claims : "claimed via (FOUND only)"
    users ||--o{ claims : "submits"
    reports |o--o{ claims : "linked lost report (optional)"
    claims ||--o{ claim_messages : "conversation"
    users ||--o{ claim_messages : "sends"
    users ||--o{ notifications : "receives"
    reports ||--o{ match_suggestions : "lost side"
    reports ||--o{ match_suggestions : "found side"
    reports ||--o{ report_flags : "flagged"
    users ||--o{ report_flags : "reports / resolves"
    users |o--o{ audit_events : "actor"
    reports |o--o| stored_images : "photo_key"

    users { bigint id PK; varchar email UK; varchar password_hash; varchar role; varchar status }
    reports { bigint id PK; bigint owner_id FK; varchar type; varchar status; varchar category; varchar location_code FK; timestamptz occurred_at; varchar verification_question; varchar private_notes; tsvector search_vector; bigint version }
    claims { bigint id PK; bigint report_id FK; bigint claimant_id FK; varchar status; varchar verification_answer; timestamptz finder_confirmed_at; timestamptz claimant_confirmed_at; timestamptz completed_at; bigint version }
```

## Tables

| Table | Purpose | Notable columns and constraints |
|---|---|---|
| `users` | Accounts | Unique index on `lower(email)` blocks case-variant duplicates. `role ∈ {USER, ADMIN}`, `status ∈ {ACTIVE, SUSPENDED}`. Only a BCrypt hash is stored. |
| `campus_locations` | Fixed list of places | `code` PK; planar `x_meters`/`y_meters` (both or neither, via a CHECK). `collection_point` marks help desks suggested for handover. |
| `reports` | Lost and found reports | `type ∈ {LOST, FOUND}`; `status ∈ {ACTIVE, HANDOVER_PENDING, RETURNED, CLOSED, ARCHIVED, REMOVED}`. CHECK: only FOUND reports may have a `verification_question`. `private_notes` (owner's private notes, or the finder's expected answer) is never serialised to other users. `version` gives optimistic locking on edits. |
| `stored_images` | Photo bytes for the `database` storage backend | Used on hosts without a persistent disk; the `local` backend writes files instead. |
| `claims` | Ownership claims on FOUND reports | `status ∈ {PENDING, APPROVED, REJECTED, WITHDRAWN}`. CHECK `ck_claims_completion`: `completed_at` may be set only when APPROVED **and both** confirmation timestamps exist, so the database itself refuses a half-confirmed "returned". |
| `claim_messages` | Private chat per claim | Index `(claim_id, created_at, id)` for ordered polling. |
| `notifications` | Persistent in-app notifications | `read_at` NULL = unread. |
| `match_suggestions` | Pairs already announced to owners | `UNIQUE (lost_report_id, found_report_id)` makes "notify once per pair" idempotent. Score CHECK `[0,1]`. |
| `report_flags` | Community reports of bad listings | Partial unique index: one OPEN flag per reporter per report. |
| `audit_events` | Append-only audit trail | `actor_id` NULL for system actions (for example ITEM_RETURNED). Never stores verification answers. |

## Report lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE
    ACTIVE --> CLOSED : owner closes
    CLOSED --> ACTIVE : owner reopens
    ACTIVE --> HANDOVER_PENDING : finder approves a claim
    HANDOVER_PENDING --> ACTIVE : claim withdrawn / revoked
    HANDOVER_PENDING --> RETURNED : finder AND claimant confirm
    ACTIVE --> ARCHIVED
    CLOSED --> ARCHIVED
    RETURNED --> ARCHIVED
    ACTIVE --> REMOVED : moderator
    REMOVED --> ACTIVE : moderator restores
```

Transitions live on the `Report` entity (`close()`, `startHandover()`, `markReturned()`, …). An illegal transition
throws `409 INVALID_REPORT_STATUS`, so controllers cannot skip a step. When a found item is returned, the
claimant's linked lost report (if any) is marked RETURNED in the same transaction.

## Claim lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING : claimant answers the finder's question
    PENDING --> APPROVED : finder approves (explicit action only)
    PENDING --> REJECTED : finder declines / item returned to someone else
    PENDING --> WITHDRAWN : claimant withdraws
    APPROVED --> WITHDRAWN : claimant withdraws before handover
    APPROVED --> REJECTED : moderator revokes
    APPROVED --> APPROVED : one side confirms handover
    APPROVED --> [*] : both confirmed → completed_at set, item RETURNED
```

## Integrity guarantees enforced by the database

These hold even if application code has a bug or two requests race:

| Guarantee | Mechanism |
|---|---|
| At most one approved claim per item | `CREATE UNIQUE INDEX ux_claims_one_approved_per_report ON claims (report_id) WHERE status = 'APPROVED'` |
| One open claim per person per item | `ux_claims_one_open_per_claimant ON claims (report_id, claimant_id) WHERE status IN ('PENDING','APPROVED')` |
| "Returned" only after both confirmations | `ck_claims_completion` CHECK |
| One notification per suggested pair | `ux_match_pair` UNIQUE |
| One open flag per reporter per report | `ux_flags_one_open_per_reporter` partial unique index |
| No case-variant duplicate emails | `ux_users_email_lower` on `lower(email)` |
| Valid enums | CHECK constraints on every status, type, role, category, colour and flag reason |

`ClaimConcurrencyTest` bypasses the service layer and inserts conflicting rows directly, proving the first two
rows of this table at the database level.

## Concurrency control

- **Claim decisions** (`approve`, `reject`, `withdraw`, `revoke`, `confirmHandover`) start with
  `lockForUpdate`, a `SELECT … FOR UPDATE` on the item's report row. Concurrent decisions on one item therefore
  run one after another; the second sees the first's result and gets a `409`. Decisions on *different* items
  never block each other.
- **Report edits** use JPA optimistic locking (`version`). A stale edit gets `409` instead of silently
  overwriting.
- The benchmark runs 8 threads approving 8 different claims on the same item at the same instant, for 30 rounds,
  and asserts exactly one approval per round (see [BENCHMARKS.md](BENCHMARKS.md)).

## Search and indexes

`search_vector` is a **generated column**: title weighted A, brand B, description C, using the `english`
configuration. Because PostgreSQL maintains it on every write, search can never drift from the data.

| Index | Serves |
|---|---|
| `ix_reports_search` GIN (`search_vector`) | Keyword search: `search_vector @@ to_tsquery(...)`, ranked by `ts_rank` |
| `ix_reports_public_created (created_at DESC, id DESC) WHERE status IN ('ACTIVE','HANDOVER_PENDING')` | Browse all types newest-first: rows come out pre-sorted, so `LIMIT 12` stops after 12 index entries. The `id` tiebreaker gives stable pagination. |
| `ix_reports_public_type_created (type, created_at DESC, id DESC) WHERE status IN (…)` | The same with a Lost/Found filter (V7 replaced the earlier `(type, status, created_at)` index; see below) |
| `ix_reports_browse_occurred (type, status, occurred_at DESC)` | "Recently lost/found" sort and date-range filters |
| `ix_reports_category (category, type, status)` | Category filters and matching candidate generation |
| `ix_reports_location (location_code)` | Location filter |
| `ix_reports_owner (owner_id, created_at DESC)` | "My reports" and the dashboard |
| `ix_notifications_unread` partial `WHERE read_at IS NULL` | Unread badge, polled every 30 s; stays small as history grows |
| `ix_notifications_user_created`, `ix_claim_messages_claim`, `ix_claims_report`, `ix_claims_claimant`, `ix_flags_status`, `ix_audit_created`, `ix_audit_target` | Their respective lists, in display order |

Free text is converted to a **safe prefix tsquery** (`blue wal` → `blue:* & wal:*`). Only letters and digits
survive, so user input cannot inject tsquery operators, and all values are bound parameters. The query plans
captured by the benchmark confirm the GIN, browse and partial indexes are used: see
[BENCHMARKS.md](BENCHMARKS.md).

Search is two queries: a **capped** count and an id page (`ORDER BY … LIMIT/OFFSET`). The page's
entities are then loaded with their owners in one `IN (…)` query (entity graph), so there is no per-row owner
load. Campus locations (18 rows) are resolved through the persistence context, at most once each per request.

### What the benchmark changed (V7)

The first benchmark run at 100,000 reports showed unfiltered browse at 77 ms p50, against 7 ms for keyword
search. EXPLAIN showed two causes:

1. **Exact `count(*)`** for "N items" had to visit every public row (85k).
2. With `status IN ('ACTIVE','HANDOVER_PENDING')` (two values), the `(type, status, created_at)` index could not
   return rows in `created_at` order, so PostgreSQL fetched all 42k matching found reports and top-N sorted them.

The fixes: partial indexes whose predicate *is* the browse filter, so rows come out already sorted, and a count
that stops at 1,000 (`SELECT count(*) FROM (SELECT 1 … LIMIT 1001)`). The API reports
`totalIsLowerBound: true` and the UI shows "1,000+ items". Narrow searches still get exact counts. Before and
after numbers are in [BENCHMARKS.md](BENCHMARKS.md).

## Migrations

| Version | Content |
|---|---|
| V1 | `users` |
| V2 | `campus_locations` (seeded with 18 places), `reports`, search vector and indexes |
| V3 | `stored_images` |
| V4 | `notifications`, `match_suggestions` |
| V5 | `claims`, `claim_messages`, integrity indexes |
| V6 | `report_flags`, `audit_events` |
| V7 | Partial browse indexes; drops the superseded `ix_reports_browse_created` |

Migrations are append-only. A change to a released schema is a new `V7__…` file, never an edit.
