# CLAUDE.md — working on FindBack

Guidance for AI assistants and new contributors. Read `docs/ARCHITECTURE.md` first.

## Layout

- `backend/`: Spring Boot 4.1 (Java 21), Maven Wrapper. Package per module under `com.findback`.
- `frontend/`: React 19 + TypeScript (strict) + Vite 8 + Tailwind 4. Pages are in `src/pages`, the API client in
  `src/lib/api.ts`.
- `scripts/local-postgres.ps1`: project-local PostgreSQL 17 on port 5433 (no Docker needed).
- `docs/`: design, security, testing and benchmark documentation. Keep it in sync with code changes.

## Commands

```bash
# backend (from backend/)
./mvnw verify                                   # all tests (real PostgreSQL: Testcontainers or embedded)
./mvnw -DskipTests package && java -jar target/findback.jar
./mvnw test -Dtest=PerformanceBenchmarkTest -DexcludedTestGroups=none   # benchmarks, on demand

# frontend (from frontend/)
npm run dev          # :5178, proxies /api to :8088
npm run lint && npm run typecheck && npm test && npm run build
npx playwright test  # app on :8088 with FINDBACK_DEMO_SEED=true and FINDBACK_SECURITY_REGISTRATIONSPERIPPERHOUR=1000 (PW_CHANNEL=chrome for local Chrome)
```

On Windows Git Bash `java` may not be on PATH: use `"$JAVA_HOME/bin/java"`.
Run locally with `FINDBACK_DEMO_SEED=true FINDBACK_STATIC_LOCATIONS=file:../frontend/dist/` to serve the built SPA.

## Rules that must not be broken

- **Authorisation lives in services.** Every mutation checks ownership or role server-side; the UI only hides
  buttons. Add an integration test for each new rule (403 or 404 for the wrong user).
- **Never expose private fields publicly**: email, `privateNotes` (the finder's expected answer), verification
  answers, status notes. Public DTOs are separate from owner/admin DTOs.
- **Claims are never auto-approved.** Only the finder approves (or a moderator revokes). RETURNED requires both
  handover confirmations. These are backed by DB constraints in V5; don't weaken them.
- **Schema changes go in a new Flyway migration** (`V8__…`). Never edit an applied migration. Hibernate is
  `validate` only.
- **Matching stays deterministic and explainable.** No randomness, no external AI calls. If you change weights
  or rules, re-run `MatchingEvaluationTest` and update `docs/MATCHING_ALGORITHM.md` and
  `docs/results/matching-evaluation.md` with the new numbers. Never tune on the held-out sets.
- **Errors** are RFC 9457 problem details with a stable `code`. Throw `ApiException`; don't return ad-hoc maps.
- **No invented numbers** in docs. Benchmarks and evaluation results come from the test output files.
- Tests use real PostgreSQL, never H2.

## Conventions

- Backend: constructor injection, records for DTOs, `@Transactional` on service methods, `Clock` injected for
  time (tests control it), campus time zone from `FindBackProperties`.
- Frontend: TanStack Query for all server state. Forms use RHF + Zod mirroring server validation. Components in
  `components/ui` follow the shadcn pattern. Import routing from `react-router`. Use the `@/` path alias.
- Commits: small and descriptive, ending with the co-author line used in history.
