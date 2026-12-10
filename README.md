# HSP: Housing Society Platform

[![CI](https://github.com/surajmane24/housing_society_project/actions/workflows/ci.yml/badge.svg)](https://github.com/surajmane24/housing_society_project/actions/workflows/ci.yml)

A platform where a housing society's committee manages money, communication and daily operations, and where
residents pay dues, raise issues and get updates. Web, Android and iOS, on one Java API.

Full scope and phases: [`docs/PROJECT_PLAN.md`](docs/PROJECT_PLAN.md). Team rules: [`CLAUDE.md`](CLAUDE.md).

## Repository layout

| Folder             | What it is                                                                     |
| ------------------ | ------------------------------------------------------------------------------ |
| `backend/`         | Spring Boot API (Java 21, PostgreSQL 16, Flyway)                               |
| `web/`             | Next.js admin and resident portal                                              |
| `mobile/`          | Expo app for Android and iOS                                                   |
| `packages/shared/` | TypeScript shared by web and mobile (API client, validation, i18n, formatting) |
| `docs/`            | Plan, architecture, decisions (ADRs), feature folders                          |

## Prerequisites

Docker Desktop, Java 21, Node 24, pnpm 10. For mobile: Android Studio, or a phone with Expo Go.

## Configuration

Copy `.env.example` to `.env`. Every value in it is a LOCAL ONLY default. `.env` is git-ignored.

```
# bash / macOS / Linux
cp .env.example .env
# PowerShell
Copy-Item .env.example .env
```

## Start local services

Needs Docker Desktop running. From the repository root:

```
pnpm infra:up      # starts PostgreSQL 16, S3-compatible storage and Mailpit, waits until all are healthy
pnpm infra:down    # stops them (data is kept in Docker volumes)
```

(The same works in PowerShell, cmd and bash. Without pnpm: `docker compose up -d --wait`.)

| Service                | Address                                           | Notes                                                                        |
| ---------------------- | ------------------------------------------------- | ---------------------------------------------------------------------------- |
| PostgreSQL 16          | `localhost:5432`                                  | database, user and password from `.env`                                      |
| S3 storage (SeaweedFS) | `http://localhost:9000`                           | master UI on `http://localhost:9001`; keys `S3_ACCESS_KEY` / `S3_SECRET_KEY` |
| Mailpit                | SMTP `localhost:1025`, UI `http://localhost:8025` | catches all local mail                                                       |

### Troubleshooting

- **"Cannot connect to the Docker daemon"**: start Docker Desktop and wait until it says it is running.
- **"port is already allocated"**: another program uses that port. Set a different `POSTGRES_PORT`, `S3_API_PORT`, `S3_CONSOLE_PORT`, `MAIL_SMTP_PORT` or `MAIL_UI_PORT` in `.env` and run `pnpm infra:up` again. If you change `POSTGRES_PORT`, change the port inside `DB_URL` too.
- **Windows firewall prompt**: allow Docker Desktop on private networks.
- **Start from scratch** (deletes local data): `docker compose down -v`.

## Run the backend

Needs the local services (above) and Java 21. From the repository root:

```
cd backend
mvnw spring-boot:run          # Git Bash / macOS / Linux.  PowerShell or cmd: .\mvnw.cmd spring-boot:run
```

The default profile is `local`; it reads `../.env`. Check it: <http://localhost:8080/actuator/health> should answer `{"status":"UP",...}`.
Profiles: `SPRING_PROFILES_ACTIVE` = `local` (default) | `test` | `dev` | `staging` | `prod`. Every value except the `local` defaults comes from environment variables (see `.env.example`). In `staging` and `prod` the API docs are switched off.
API docs (local, dev, test only): <http://localhost:8080/swagger-ui.html>.

## Database migrations

Flyway runs on start-up. Migration files are in `backend/src/main/resources/db/migration` and are named `V<n>__<description>.sql` (two underscores, for example `V2__create_user.sql`).

- **Never edit a migration that has already been applied** (to any shared database). Flyway checks a checksum and the application refuses to start with "Migration checksum mismatch". Fix a mistake with a new `V<n+1>__` file.
- `V1__baseline.sql` has no tables. It holds the column conventions every business table must follow (id, society_id, audit columns, soft delete, version).
- Test-only tables live in `backend/src/test/resources/db/testmigration` (versions from 9000) and never reach the production jar.
- Tests run on a real PostgreSQL 16 started by Testcontainers (Docker must be running): `cd backend && mvnw verify`.

_The sections "Run the backend / web / mobile", "Migrations" and "CI" are added by tasks T-2, T-3, T-13, T-14, T-15 and T-16 of F-001._
