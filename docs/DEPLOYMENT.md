# Deployment

FindBack deploys as **one container** (Spring Boot serving the built React app) plus **one PostgreSQL
database**. No other infrastructure is needed.

## Status

| Target | Status |
|---|---|
| Local, Docker Compose | Ready: `docker compose up --build`. Not executed on the development machine because Docker is not installed there; the image build runs in CI (`docker` job). |
| Local, no Docker | Verified on Windows 11 with a project-local PostgreSQL 17 (`scripts/local-postgres.ps1`) and `java -jar`. Used for all manual and E2E testing. |
| Public demo (free hosting) | **Not deployed: blocked on account authorisation.** Every free host requires the owner to sign up, connect a GitHub repository and accept terms. Pushing to a remote also needs the owner's confirmation of the destination. The configuration is ready (`render.yaml`, `Dockerfile`); the steps are below. |

## Free hosting investigation (checked December 2026)

| Option | Fit | Notes |
|---|---|---|
| **Render** (web service, free) + **Neon** (Postgres, free) | **Recommended** | Render free web services run Docker images with 512 MB RAM. They spin down after 15 minutes without traffic, and the first request then takes about a minute (Spring Boot cold start included). The filesystem is ephemeral, which is why production stores photos in PostgreSQL (`FINDBACK_STORAGE=database`). Render's own free Postgres expires after 30 days, so the database goes to Neon: free plan, 1 GB storage per project, scales to zero, no credit card. |
| Koyeb (free instance) | Alternative | One small instance (reported 512 MB, 0.1 vCPU). Reports differ on whether it sleeps. Same Neon database. |
| Fly.io | Not free | Pay-as-you-go for new accounts; needs a credit card. Excluded: no billing may be enabled. |
| Railway | Not free in practice | A small monthly credit only; not enough for an always-on JVM. |
| Oracle Cloud Always Free VM | Possible, more work | Generous resources, but it needs a credit card for identity verification and self-managed hosting (OS, TLS, updates). |

Sources: [Render free tier docs](https://render.com/docs/free), [Neon free plan limits](https://neon.com/faqs/free-plan-limits-and-quotas),
[Fly.io Docker hosting](https://fly.io/learn/docker-hosting/), [Spring Boot free hosting notes](https://docs.bswen.com/blog/2026-02-28-springboot-free-hosting).
Free-tier terms change often; re-check them before deploying.

## Deploying the public demo (owner steps)

1. Push the repository to GitHub (the owner chooses the destination).
2. Create a Neon project (free). Copy the connection details and convert them to JDBC form:
   `jdbc:postgresql://<host>/<db>?sslmode=require`, plus a separate user and password.
3. On Render: **New → Blueprint**, select the repository. Render reads `render.yaml`. Fill in
   `FINDBACK_DB_URL`, `FINDBACK_DB_USER` and `FINDBACK_DB_PASSWORD` when prompted.
4. The first boot runs the Flyway migrations and seeds the demo data. The demo runs in **read-only mode**
   (`FINDBACK_DEMO_READ_ONLY=true`): visitors can sign in with the demo accounts and explore, but cannot change
   anything.
5. Optional: set `FINDBACK_ADMIN_EMAIL` and `FINDBACK_ADMIN_PASSWORD` (12+ characters) to bootstrap a real
   moderator account.

The health check path is `/actuator/health/readiness`. Render terminates TLS, and the app trusts its
`X-Forwarded-*` headers (`server.forward-headers-strategy: framework`), so secure cookies and client IPs work
behind the proxy.

## Configuration reference

| Variable | Default | Purpose |
|---|---|---|
| `FINDBACK_DB_URL` / `_USER` / `_PASSWORD` | local dev DB on 5433 | JDBC connection |
| `FINDBACK_DB_POOL_SIZE` | 10 | Hikari pool size; use 5 on free databases |
| `PORT` | 8088 | HTTP port (set automatically by most PaaS) |
| `SPRING_PROFILES_ACTIVE` | `prod` in the image | Enables secure cookies, ECS JSON logs, database image storage |
| `FINDBACK_SECURE_COOKIES` | `true` in `prod` | Set `false` only for plain-HTTP local use (Docker Compose does) |
| `FINDBACK_STORAGE` | `database` in `prod`, `local` otherwise | Photo storage backend |
| `FINDBACK_UPLOAD_DIR` | `../.data/uploads` | Directory for the `local` backend |
| `FINDBACK_DEMO_SEED` | `false` | Seed the fictional demo data into an empty database |
| `FINDBACK_DEMO_READ_ONLY` | `false` | Refuse all writes except sign-in and sign-out |
| `FINDBACK_ADMIN_EMAIL` / `_PASSWORD` | unset | Create a moderator account at startup if it does not exist |
| `FINDBACK_STATIC_LOCATIONS` | `classpath:/static/` | Where the SPA is served from (e.g. `file:../frontend/dist/` in development) |

## Running locally

**Docker:**

```bash
docker compose up --build        # app on http://localhost:8088, Postgres in a named volume
docker compose down -v           # stop and wipe the data
```

**Without Docker (Windows, as used during development):**

```powershell
scripts/local-postgres.ps1 setup     # downloads PostgreSQL 17 binaries into .tools/, initialises .data/postgres on port 5433
scripts/local-postgres.ps1 start
cd frontend; npm ci; npm run build; cd ..
cd backend; ./mvnw -DskipTests package
$env:FINDBACK_DEMO_SEED="true"; $env:FINDBACK_STATIC_LOCATIONS="file:../frontend/dist/"
java -jar target/findback.jar        # http://localhost:8088
```

For frontend development with hot reload, run `npm run dev` in `frontend/` (port 5178, proxying `/api` to 8088).

## Image details

- Stage 1 (`node:22-alpine`): `npm ci && npm run build`.
- Stage 2 (`eclipse-temurin:21-jdk-alpine`): Maven dependency cache layer; SPA copied into
  `src/main/resources/static/`; `package -DskipTests` (tests run in CI against real PostgreSQL, not during
  image builds).
- Stage 3 (`eclipse-temurin:21-jre-alpine`): non-root `findback` user, the jar only, a `HEALTHCHECK` on
  readiness, `-XX:MaxRAMPercentage=75 -XX:+UseSerialGC` for small containers.

## CI/CD

`.github/workflows/ci.yml` runs on every push and pull request:

1. **backend**: `./mvnw verify`. Unit and integration tests on PostgreSQL 17 via Testcontainers, including the
   synthetic matching evaluation. Reports are uploaded as artifacts.
2. **frontend**: `npm ci`, lint, typecheck, Vitest, production build.
3. **e2e** (after 1 and 2): packages the jar with the SPA, starts it against a PostgreSQL service container with
   demo data, and runs Playwright (Chromium). The report and app log are uploaded.
4. **docker**: builds the image with layer caching (not pushed).

Continuous deployment is intentionally not wired: it would need a deploy hook secret from the owner's Render
account. Render's GitHub integration can auto-deploy `main` once the owner connects it.
