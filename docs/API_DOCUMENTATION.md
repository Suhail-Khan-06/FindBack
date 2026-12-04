# API documentation

The REST API lives under `/api`. The machine-readable contract is generated from the code by springdoc:

- **OpenAPI JSON:** `GET /api/openapi`
- **Swagger UI:** `GET /api/docs` (with the app running: <http://localhost:8088/api/docs>)

This page is the human overview: conventions, the endpoint map, and worked examples of the main workflow.

## Conventions

| Topic | Rule |
|---|---|
| Format | JSON in and out. Timestamps are ISO-8601 instants in UTC (`2026-11-28T09:30:00Z`); calendar dates are `YYYY-MM-DD` in campus time (Asia/Kolkata). |
| Authentication | Session cookie `FINDBACK_SESSION`, set by `POST /api/auth/login` or `/register`. |
| CSRF | Every `POST`/`PUT`/`DELETE` must send the `XSRF-TOKEN` cookie's value in the `X-XSRF-TOKEN` header. `GET /api/auth/csrf` issues the cookie if it is missing. |
| Paging | `?page=0&size=12`. Response: `{ content, page, size, totalElements, totalPages }`. Maximum `size` is 50. |
| Errors | `application/problem+json` (RFC 9457), always with a stable `code`. |
| Visibility | Anonymous users can read public reports and locations. Everything else requires a session; `/api/admin/**` requires the `ADMIN` role. |

### Error format

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Another claim for this item has already been approved",
  "instance": "/api/claims/17/approve",
  "code": "ALREADY_APPROVED"
}
```

Every response also carries an `X-Request-Id` header. The same id appears in the server log line for that request.

Validation failures add per-field errors:

```json
{ "status": 400, "code": "VALIDATION_FAILED", "detail": "Some fields need attention",
  "errors": [ { "field": "description", "message": "Description must be 10–2000 characters" } ] }
```

Common codes:

| Status | Codes |
|---|---|
| 400 | `VALIDATION_FAILED`, `SENSITIVE_DATA`, `QUESTION_REQUIRED`, `UNKNOWN_LOCATION`, `INVALID_DATE_RANGE`, `UNSUPPORTED_IMAGE`, `INVALID_IMAGE`, `IMAGE_TOO_LARGE`, `FILE_TOO_LARGE`, `NOT_CLAIMABLE`, `INVALID_LOST_REPORT` |
| 401 | `UNAUTHENTICATED`, `INVALID_CREDENTIALS` |
| 403 | `FORBIDDEN`, `CSRF_INVALID`, `ACCOUNT_SUSPENDED`, `CANNOT_SUSPEND`, `DEMO_READ_ONLY` |
| 404 | `NOT_FOUND` (also returned for reports you are not allowed to see) |
| 409 | `ALREADY_APPROVED`, `DUPLICATE_CLAIM`, `INVALID_REPORT_STATUS`, `INVALID_CLAIM_STATUS`, `ALREADY_FLAGGED`, `FLAG_CLOSED`, `HANDOVER_IN_PROGRESS`, `CONVERSATION_CLOSED`, `EMAIL_TAKEN`, `CONCURRENT_MODIFICATION` |
| 429 | `RATE_LIMITED` |

## Endpoints

### Auth and meta

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/auth/csrf` | – | Issue the CSRF cookie |
| POST | `/api/auth/register` | – | `{displayName, email, password}`; starts a session |
| POST | `/api/auth/login` | – | `{email, password}`; rotates the session id |
| POST | `/api/auth/logout` | user | Ends the session |
| GET | `/api/auth/session` | – | `{authenticated, user}`; always 200, used by the SPA on boot |
| GET | `/api/auth/me` | user | Current user (401 if anonymous) |
| GET | `/api/locations` | – | Campus locations (cached for 1 h) |
| GET | `/api/meta/config` | – | `{demoReadOnly, demoAccounts}` |
| GET | `/api/meta/stats` | – | Public counters for the landing page |

### Reports

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/reports` | – | Search. Query: `type` (LOST/FOUND), `q`, `category` (repeatable), `location`, `from`, `to`, `sort` (NEWEST, OLDEST, RECENTLY_OCCURRED, RELEVANCE), `page`, `size`. The page also has `totalIsLowerBound`: broad queries stop counting at 1,000. |
| GET | `/api/reports/{id}` | – | Detail. Private fields are included only for the owner or an admin. |
| POST | `/api/reports/lost` | user | Create a lost report |
| POST | `/api/reports/found` | user | Create a found report (`verificationQuestion` required, ≥ 10 characters) |
| PUT | `/api/reports/{id}` | owner | Edit |
| POST | `/api/reports/{id}/close` · `/reopen` · `/archive` | owner | Lifecycle |
| POST | `/api/reports/{id}/photo` | owner | `multipart/form-data` `file`: JPEG/PNG ≤ 5 MB, re-encoded server-side |
| DELETE | `/api/reports/{id}/photo` | owner | Remove the photo |
| GET | `/api/reports/{id}/photo` | visibility | The photo, if the report is visible to the caller |
| GET | `/api/me/reports` | user | My reports. `group=active` (default), `resolved`, `archived` or `all` |
| GET | `/api/reports/{id}/matches` | owner/admin | Ranked suggestions with score, tier and explanation |
| POST | `/api/reports/{id}/flags` | user | Flag a listing: `{reason, details}` |

Report form body:

```json
{
  "title": "Black leather wallet",
  "category": "WALLETS",
  "brand": "Woodland",
  "color": "BLACK",
  "description": "Bi-fold wallet, worn corners, metro card inside",
  "locationCode": "LIBRARY",
  "locationDetail": "2nd floor reading room",
  "occurredDate": "2026-11-27",
  "occurredTime": "14:30",
  "verificationQuestion": "What is tucked behind the card slots?",
  "privateNotes": "A folded bus pass"
}
```

### Claims and conversation

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/reports/{reportId}/claims` | user (not the finder) | `{verificationAnswer, supportingDetails?, lostReportId?}` |
| GET | `/api/reports/{reportId}/claims` | finder/admin | Claims on my found item |
| GET | `/api/me/claims` | user | Claims I submitted |
| GET | `/api/claims/{id}` | parties/admin | Claim detail (includes the answer) |
| POST | `/api/claims/{id}/approve` | finder | `{note?}`. Item → HANDOVER_PENDING. `409 ALREADY_APPROVED` if another claim won. |
| POST | `/api/claims/{id}/reject` | finder | `{note?}` |
| POST | `/api/claims/{id}/withdraw` | claimant | Pending or approved, before completion |
| POST | `/api/claims/{id}/confirm-handover` | finder or claimant | Item becomes RETURNED when both have confirmed |
| GET | `/api/claims/{id}/messages` | parties | Conversation (polled every 10 s by the UI) |
| POST | `/api/claims/{id}/messages` | parties | `{body}` (≤ 1000 characters) |
| GET | `/api/conversations` | user | My conversations with the latest message |

### Notifications, dashboard and history

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/notifications` | user | Paged, newest first |
| GET | `/api/notifications/unread-count` | user | `{count}`; polled every 30 s |
| POST | `/api/notifications/{id}/read` · `/read-all` | user | Mark read |
| GET | `/api/me/dashboard` | user | Counters, active reports with match and claim counts, recent activity |
| GET | `/api/me/history` | user | Completed recoveries (as finder or owner) with time to recovery |

### Moderation (`ADMIN` only)

| Method | Path | Description |
|---|---|---|
| GET | `/api/admin/stats` | Totals, 8-week weekly series, categories, average hours to recovery |
| GET | `/api/admin/flags?status=OPEN` | Flag queue |
| POST | `/api/admin/flags/{id}/dismiss` | `{note?}` |
| GET | `/api/admin/reports` | All reports, including removed ones |
| POST | `/api/admin/reports/{id}/remove` · `/restore` | `{reason}`; removal rejects pending claims and notifies the owner |
| GET | `/api/admin/users` | Users |
| POST | `/api/admin/users/{id}/suspend` · `/reinstate` | `{reason}` |
| GET | `/api/admin/claims?status=…` | Claims by status (dispute review) |
| POST | `/api/admin/claims/{id}/revoke` | `{reason}`; revokes an approved claim before handover and reopens the item |
| GET | `/api/admin/audit` | Audit trail, newest first |

## Worked example: from a lost report to a return (curl)

```bash
B=http://localhost:8088
# 1. Get a CSRF cookie and sign in as the owner (demo data)
curl -s -c owner.txt $B/api/auth/csrf > /dev/null
T=$(grep XSRF-TOKEN owner.txt | awk '{print $7}')
curl -s -b owner.txt -c owner.txt -H "X-XSRF-TOKEN: $T" -H 'Content-Type: application/json' \
     -d '{"email":"asha@findback.demo","password":"findback-demo"}' $B/api/auth/login

# 2. Ranked suggestions for one of my lost reports
curl -s -b owner.txt $B/api/me/reports | jq '.content[] | {id, title}'
curl -s -b owner.txt $B/api/reports/<lostId>/matches | jq '.[] | {title: .report.title, score, tier, summary}'

# 3. Claim the found item by answering the finder's question
curl -s -b owner.txt -H "X-XSRF-TOKEN: $T" -H 'Content-Type: application/json' \
     -d '{"verificationAnswer":"A metro card with a cat sticker","lostReportId":<lostId>}' \
     $B/api/reports/<foundId>/claims

# 4. The finder (another session) approves; then both confirm the handover
curl -s -b finder.txt -H "X-XSRF-TOKEN: $TF" -X POST $B/api/claims/<claimId>/approve
curl -s -b finder.txt -H "X-XSRF-TOKEN: $TF" -X POST $B/api/claims/<claimId>/confirm-handover
curl -s -b owner.txt  -H "X-XSRF-TOKEN: $T"  -X POST $B/api/claims/<claimId>/confirm-handover   # → item RETURNED
```

A match entry looks like this:

```json
{
  "report": { "id": 12, "type": "FOUND", "title": "Black wallet near library", "category": "WALLETS", "...": "..." },
  "score": 0.8123,
  "tier": "STRONG",
  "tierLabel": "Strong match",
  "components": { "text": 0.83, "location": 1.0, "time": 1.0, "attributes": 0.6, "categoryFactor": 1.0 },
  "summary": "Strong match: same location, found within 3 hours and similar description.",
  "matching": ["Same category (Wallets)", "Same location (Central Library)", "Found 3 hours after it was lost"],
  "conflicting": [],
  "unknown": ["Brand not given on one report"]
}
```

(Illustrative values; see [MATCHING_ALGORITHM.md](MATCHING_ALGORITHM.md) for how each is computed.)
