# Architecture

FindBack is a **modular monolith**: one Spring Boot application, one PostgreSQL database and one React
single-page app. In production Spring Boot serves the built SPA itself, so the browser talks to a single origin.
There is no message broker, cache server, search cluster or service mesh. At campus scale (thousands of reports,
hundreds of concurrent users) each would add operational cost without solving a problem this system has.

```mermaid
flowchart LR
    subgraph Browser
        SPA["React SPA<br/>(TanStack Query, RHF + Zod)"]
    end
    subgraph "Spring Boot (one JVM, port 8088)"
        direction TB
        F["Security filter chain<br/>session · CSRF · RBAC · headers<br/>rate limits · read-only demo"]
        C["REST controllers<br/>/api/**"]
        S["Domain services<br/>report · matching · claim · notification<br/>moderation · audit · dashboard"]
        St["Static SPA + assets<br/>(SpaWebConfig)"]
        F --> C --> S
        F --> St
    end
    DB[("PostgreSQL 17<br/>Flyway V1–V6<br/>tsvector + GIN, partial unique indexes")]
    SPA -- "same-origin HTTPS<br/>JSON + session cookie + X-XSRF-TOKEN" --> F
    S -- "JPA / JdbcTemplate" --> DB
```

## Backend modules

Each package under `com.findback` owns its entities, repositories, service and controller. Packages talk to each
other only through services and Spring application events, never by reaching into another package's
repository for writes.

| Package | Responsibility |
|---|---|
| `auth` | Registration, login/logout, session state, BCrypt (cost 12), login and registration rate limiting. |
| `user` | `User` entity, roles (`USER`, `ADMIN`), suspension, admin bootstrap from environment variables. |
| `report` | Lost and found reports: create, edit, close, reopen, archive, photo. DB-side search (`ReportSearchRepository`). Sensitive-data guard. |
| `location` | Fixed campus locations with planar coordinates (metres) used for distance scoring. |
| `image` | Upload validation and re-encoding (`ImageProcessor`). Storage on disk (`local`) or in PostgreSQL (`database`, for hosts without a persistent disk). |
| `matching` | Pure scoring (`MatchScorer`, `TextAnalyzer`, `Similarity`), ranking (`MatchingEngine`), and `MatchingService`, which reacts to `ReportSavedEvent` after commit. |
| `claim` | Ownership claims, the verification answer, approve/reject/withdraw/revoke, two-sided handover, private conversation. |
| `notification` | Persistent in-app notifications and the unread count. |
| `moderation` | Community flags, removal/restore, suspension, admin queues and statistics. |
| `audit` | Append-only audit trail written by the other modules. |
| `dashboard` | Per-user dashboard and recovery history, computed with SQL aggregates. |
| `demo` | Deterministic demo seed (enabled with `FINDBACK_DEMO_SEED=true`). |
| `config` | Security chain, CSRF handler, SPA serving, OpenAPI, read-only demo filter, typed properties. |
| `common` | RFC 9457 problem details, `ApiException`, request-id filter, pagination DTO. |

### Request lifecycle

1. `RequestIdFilter` assigns an `X-Request-Id`, which is added to the log MDC and returned as a response header.
2. The Spring Security chain:
   - restores the session from the `FINDBACK_SESSION` cookie;
   - validates the CSRF token (cookie and header) on unsafe methods;
   - applies URL-level rules (`/api/admin/**` requires `ADMIN`; `/api/**` is authenticated except public reads);
   - sets the security headers.
3. `ActiveUserFilter` rejects suspended accounts mid-session. `DemoReadOnlyFilter` rejects writes when the
   public demo is in read-only mode.
4. Controllers validate DTOs (Jakarta Validation) and delegate to a service. Services enforce
   **ownership** (`report.isOwnedBy(viewer)`) and **state rules** (entity methods such as `startHandover()` that
   throw `409` on an invalid transition).
5. `GlobalExceptionHandler` turns every failure into `application/problem+json` with a stable `code`, so the
   frontend can branch on `ALREADY_APPROVED` rather than parse text.

### Key design decisions

| Decision | Why | Trade-off |
|---|---|---|
| Session cookie + CSRF, not JWT | Same-origin SPA. HttpOnly cookies cannot be read by injected script, and logout/suspension take effect immediately on the server. | Sticky state per instance. Spring Session JDBC would be needed to scale horizontally. |
| Modular monolith | One deployable unit, simple transactions (a claim approval and its report update commit atomically), cheap to host. | Modules share a database; boundaries are enforced by convention and package structure. |
| PostgreSQL full-text search (`tsvector` + GIN) | Search runs where the data is, is ranked (`ts_rank`), and needs no extra service. | English stemming only; no fuzzy or typo-tolerant search in browse (matching handles typos separately). |
| Pessimistic lock plus a partial unique index for approvals | `SELECT … FOR UPDATE` on the report serialises decisions for one item. The index `ux_claims_one_approved_per_report` is a database-level guarantee even if application code regresses. | A second approver waits on the lock (milliseconds), then gets `409`. |
| Matching computed live, with only "already notified" pairs persisted | Suggestions always reflect current edits and statuses; no cache invalidation. | Each matches request re-scores candidates (cheap; see BENCHMARKS.md). |
| After-commit event for matching | A matching bug or slow scoring can never roll back or delay the user's report. | Suggestions for a brand-new report appear a few milliseconds after the response. |
| Polling for notifications and chat (30 s / 10 s) | Works through any proxy and on free hosting; no WebSocket infrastructure. | Up to 10 s latency in chat; small, constant request load, served by a partial index. |
| Images re-encoded server-side | Strips EXIF (including GPS), defeats polyglot files, bounds size. | CPU per upload; JPEG/PNG only. |
| Photos served via an authorising endpoint (`/api/reports/{id}/photo`) | Visibility follows the report: a removed or archived report's photo is not public. | Images are not CDN-cacheable at the edge. |

## Frontend structure

```
frontend/src
├── lib/            API client (CSRF bootstrap + retry, problem details), auth context, formatting, image prep
├── components/     ui/ primitives (shadcn-style on Radix), layout, cards, badges, chart, conversation
├── pages/          one file per route; lazy-loaded except the landing and browse pages
└── test/           Vitest setup, fetch mock, fixtures
```

- **Server state** lives in TanStack Query (keys per resource; mutations invalidate exactly the affected keys).
  There is no global client store.
- **Forms** use React Hook Form + Zod schemas that mirror the server's validation. The server stays
  authoritative, and its field errors are mapped back onto the form.
- **Routing**: React Router 7. `RequireAuth` guards private routes and preserves `?next=`, sanitised by
  `safeNext` against open redirects.
- **Styling**: Tailwind CSS 4 with oklch design tokens in `index.css`, a restrained warm-neutral palette with one
  accent, and semantic hues for lost (amber), found (teal) and returned (violet).
- **Performance**: route-level code splitting. React is in its own long-cached chunk, and images are resized
  in the browser before upload.

## Deployment shape

A multi-stage Dockerfile builds the SPA, copies it into the jar's `static/` resources, and runs the jar on a
non-root JRE image. See [DEPLOYMENT.md](DEPLOYMENT.md).
