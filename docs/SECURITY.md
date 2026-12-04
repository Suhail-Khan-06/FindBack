# Security

FindBack holds personal belongings data: where someone was, what they carry, how to prove an item is theirs.
The threat model is a campus community with a few bad actors: **impostors** claiming items that are not theirs,
**scrapers** harvesting contact details, **spammers**, and opportunistic attacks on a public web app (CSRF, XSS,
credential stuffing, IDOR). All rules are enforced on the server. The UI hides actions a user cannot take, but
it is never the control.

## Controls and where they are tested

| Area | Control | Implementation | Test |
|---|---|---|---|
| Passwords | BCrypt, cost 12; length 8–72 (BCrypt's input limit) | `SecurityConfig.passwordEncoder`, `AuthRequests` | `AuthIntegrationTest.registerHashesPasswordAndStartsSession` |
| Sessions | Server-side session, cookie `FINDBACK_SESSION`: `HttpOnly`, `SameSite=Lax`, `Secure` in production, 12 h timeout. The session id is rotated at login (fixation protection). Logout invalidates the session and deletes the cookie. | `application.yml`, `AuthService.establishSession` | `logoutEndsTheSession`; E2E `security.spec.ts` (cookie flags) |
| CSRF | Cookie-to-header token (`XSRF-TOKEN` → `X-XSRF-TOKEN`), required on every unsafe method, including login and register. An invalid token returns `403 CSRF_INVALID`, and the SPA retries once with a fresh token. | `SecurityConfig`, `SpaCsrfTokenRequestHandler`, `frontend/src/lib/api.ts` | `stateChangingRequestsRequireCsrfToken`, `WebAndMetaIntegrationTest`, `api.test.ts`, E2E |
| Authorisation (RBAC) | `/api/admin/**` requires `ROLE_ADMIN` at the URL level **and** `@PreAuthorize` on the controller. Admins cannot be suspended, and nobody can suspend themselves. | `SecurityConfig`, `AdminController`, `ModerationService` | `ModerationIntegrationTest` (every admin endpoint returns 403 for users); E2E |
| Ownership (IDOR) | Every mutation checks the actor against the row: only the owner edits or closes a report, only the finder decides a claim, only the claimant withdraws, only the two parties read the claim or its chat. Others get 403; non-visible reports return 404. | Service layer (`isOwnedBy`, `requireFinder`, `loadForParticipant`) | `onlyTheOwnerCanEditOrCloseAReport`, `onlyTheFinderDecidesAndOnlyTheClaimantWithdraws`, `conversationIsLimitedToTheTwoParties`, `claimantsCannotLinkSomeoneElsesLostReport` |
| Suspension | Suspended users cannot sign in (`403 ACCOUNT_SUSPENDED`), and active sessions are cut off on their next request. | `UserPrincipal.isAccountNonLocked`, `ActiveUserFilter` | `ModerationIntegrationTest` |
| Brute force | Failed logins limited per email (5 per 15 min) and per IP (30 per 15 min, allowing for campus NAT); registrations 10 per IP per hour; claims 10 per user per day. Returns `429 RATE_LIMITED`. A wrong email and a wrong password give the same message. | `AttemptRateLimiter`, `AuthRateLimits`, `ClaimService` | `repeatedFailedLoginsAreRateLimited`, `loginWithWrongPasswordFailsWithoutRevealingWhichFieldWasWrong`, `claimSubmissionsAreRateLimitedPerDay` |
| Private data never public | Public report DTOs never carry email, `privateNotes` (owner notes or the finder's expected answer) or `statusNote`. The verification **question** is shown only to signed-in users; the **answer** only to the claimant, the finder and moderators. Other users are shown as "First L." | `ReportDtos`, `ClaimService.detail`, `User.publicName` | `createLostReportPersistsAndShowsPrivateNotesOnlyToOwner`, `foundReportRequiresAVerificationQuestionThatAnonymousVisitorsCannotSee`, `claimDetailsAndAnswersArePrivateToTheParties`; E2E `browse.spec.ts` |
| No contact details in public text | Titles and descriptions containing an email address or a long digit sequence (phone or ID number) are rejected with `SENSITIVE_DATA`. The client mirrors the rule for instant feedback. Contact happens only in the private claim chat. | `SensitiveDataGuard`, `frontend/src/lib/privacy.ts` | `publicFieldsRejectPhoneNumbersAndEmails`, `lib.test.ts` |
| Ownership verification | Claims are never auto-approved. The finder sets a private question and approves explicitly, with a confirmation dialog. Only one claim per item can be approved (row lock plus partial unique index). An item becomes RETURNED only after **both** parties confirm the handover (also a DB CHECK). | `ClaimService`, V5 migration | `ClaimIntegrationTest`, `ClaimConcurrencyTest`, `ClaimRollbackTest`, `ClaimPage.test.tsx` |
| Uploads | Size limit 5 MB; format detected from magic bytes (JPEG/PNG only); dimensions checked before decoding (≤ 40 MP, decompression-bomb guard); re-encoded as a fresh JPEG (strips EXIF/GPS and any appended payload); stored under a random UUID name, never the client's filename. | `ImageProcessor`, `ReportService.uploadPhoto` | `uploadReencodesImageAndServesIt`, `rejectsFilesThatAreNotRealImages`, `onlyOwnerCanUpload` |
| Private images | Photos are served through `/api/reports/{id}/photo`, which applies the report's visibility rules. A removed or archived report's photo is not reachable by others. There is no public bucket URL. | `ReportService.photo` | `photosFollowTheReportsVisibility` |
| Injection | JPA and named parameters everywhere. Free-text search is reduced to `[a-z0-9]` prefix terms before `to_tsquery`. | `ReportSearchRepository.toPrefixTsQuery` | `operatorCharactersInQueriesAreNeutralised` |
| XSS | React escapes all text. CSP `default-src 'self'; script-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'`. No `dangerouslySetInnerHTML` anywhere. | `SecurityConfig` | `securityHeadersArePresent`; E2E |
| Clickjacking and sniffing | `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: same-origin` | `SecurityConfig` | `securityHeadersArePresent` |
| Errors | RFC 9457 problem details with a stable `code` and a request id. Stack traces and SQL are never returned; unexpected errors are logged server-side with the request id. | `GlobalExceptionHandler` | all integration tests assert codes |
| Audit | Security- and workflow-relevant actions (registration, report created/closed/removed, claim submitted/approved/rejected/withdrawn/revoked, item returned, suspensions, flags) go to an append-only table that never stores answers. | `AuditService` | `ModerationIntegrationTest` |
| Public demo | `FINDBACK_DEMO_READ_ONLY=true` rejects every unsafe `/api` request except login and logout with `403 DEMO_READ_ONLY`. | `DemoReadOnlyFilter` | `DemoReadOnlyFilterTest` |
| Secrets | No secrets in the repository. Database credentials and the bootstrap admin come from environment variables; the admin password must be at least 12 characters. Demo accounts exist only when `FINDBACK_DEMO_SEED=true`. | `application.yml`, `AdminBootstrap` | — |

## Same-origin by design

In production Spring Boot serves the SPA, so there is no CORS configuration at all. Cross-origin requests are
simply not allowed. In development the Vite dev server proxies `/api`, which keeps the same cookie and CSRF
behaviour.

## Known limitations and what I would add next

- **Rate limits are in memory**, per instance, and reset on restart. Correct for a single instance; multiple
  instances would need a shared store (a PostgreSQL table, or Bucket4j with JDBC).
- **No email verification or password reset.** These need an email provider account, which was out of scope
  (no paid or credentialed services). A campus deployment should restrict registration to the institute's
  domain and verify addresses.
- **Verification answers are stored in plain text.** The finder must *read* the answer to judge it, which rules
  out hashing. They are visible only to the two parties and moderators, and excluded from logs and the audit
  trail. Encryption at rest is delegated to the database host.
- **No malware scanning** of uploads beyond full re-encoding. Re-encoding means no original bytes are ever
  served.
- `style-src 'unsafe-inline'` is allowed because Radix UI sets inline positioning styles. Scripts remain
  strictly same-origin.
- Behind a reverse proxy, `server.forward-headers-strategy: framework` trusts `X-Forwarded-*` for the client
  IP. Deploy only behind a proxy that overwrites these headers (Render's and most PaaS routers do).
