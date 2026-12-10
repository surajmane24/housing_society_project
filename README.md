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

| Tool              | Version                                                  | Check           |
| ----------------- | -------------------------------------------------------- | --------------- |
| Docker Desktop    | recent, running                                          | `docker ps`     |
| Java (JDK)        | 21                                                       | `java -version` |
| Node.js           | 24 LTS (see `.nvmrc`)                                    | `node -v`       |
| pnpm              | 10 (`corepack enable` or `npm i -g pnpm@10`)             | `pnpm -v`       |
| Mobile (optional) | Android Studio emulator, or a phone with the Expo Go app |                 |

Maven is not needed: the backend has its own wrapper. Run it from the `backend` folder; the file depends on your shell:

| Shell                     | Wrapper command |
| ------------------------- | --------------- |
| macOS / Linux (bash, zsh) | `./mvnw`        |
| PowerShell or cmd         | `.\mvnw.cmd`    |
| Git Bash on Windows       | `./mvnw.cmd`    |

On Windows use `mvnw.cmd` in every shell, Git Bash included. The script `mvnw` is for macOS and Linux only.

## Configuration

Copy `.env.example` to `.env`. Every value in it is a LOCAL ONLY default. `.env` is git-ignored.

```
# bash / macOS / Linux
cp .env.example .env
# PowerShell
Copy-Item .env.example .env
```

## Install dependencies

```
pnpm install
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
./mvnw spring-boot:run        # macOS / Linux
.\mvnw.cmd spring-boot:run    # PowerShell or cmd
./mvnw.cmd spring-boot:run    # Git Bash on Windows
```

(Run the one line for your shell.)

`spring-boot:run` starts the `local` profile (set in `backend/pom.xml`); it reads `../.env`. The built jar has **no default profile**: without `SPRING_PROFILES_ACTIVE` it counts as strict and refuses to start with missing or weak settings (the reasons are printed). Check it: <http://localhost:8080/actuator/health> should answer `{"status":"UP",...}`.
Profiles: `SPRING_PROFILES_ACTIVE` = `local` | `test` | `dev` | `staging` | `prod`. Every value except the `local` defaults comes from environment variables (see `.env.example`). In `staging` and `prod` the API docs are switched off.
API docs (local, dev, test only): <http://localhost:8080/swagger-ui.html>.

## Database migrations

Flyway runs on start-up. Migration files are in `backend/src/main/resources/db/migration` and are named `V<n>__<description>.sql` (two underscores, for example `V2__create_user.sql`).

- **Never edit a migration that has already been applied** (to any shared database). Flyway checks a checksum and the application refuses to start with "Migration checksum mismatch". Fix a mistake with a new `V<n+1>__` file.
- `V1__baseline.sql` has no tables. It holds the column conventions every business table must follow (id, society_id, audit columns, soft delete, version).
- Test-only tables live in `backend/src/test/resources/db/testmigration` (versions from 9000) and never reach the production jar.
- Tests run on a real PostgreSQL 16 started by Testcontainers (Docker must be running): `cd backend`, then `./mvnw verify` (macOS / Linux), `.\mvnw.cmd verify` (PowerShell, cmd) or `./mvnw.cmd verify` (Git Bash).

## Run the web app

```
pnpm dev:web        # http://localhost:3000  (the backend must be running for the API status to say "Connected")
```

The page shows the app name, the API status (through the generated client), the version, a language switch (English, Hindi, Marathi) and a Devanagari test line. The API address is `NEXT_PUBLIC_API_BASE_URL` (default `http://localhost:8080`).

## Run the mobile app

```
pnpm dev:mobile     # starts Expo; scan the QR code with Expo Go, or press "a" for an Android emulator
```

- A **real phone** must be on the same Wi-Fi as your computer. The app finds the API at the computer's address, port 8080 (taken from the Expo host). Windows may ask to allow Node and Java through the firewall: allow it on private networks.
- Emulator: the API is reached through `10.0.2.2:8080`.
- Override with `EXPO_PUBLIC_API_BASE_URL` (for example an HTTPS tunnel). If Expo Go cannot reach the computer, try `npx expo start --tunnel`.
- Check on the device: the status says "Connected", the language switch works, and the Hindi/Marathi lines show the conjuncts (क्षत्रिय, ज्ञान, श्री / ळ, क्ष, ज्ञ) without broken letters.

## API contract and the shared client

The backend publishes its API as OpenAPI. The web and mobile apps never call the network themselves: they use `@hsp/shared/api`, whose types are generated from the contract. After changing any endpoint or DTO:

```
pnpm api:sync       # runs the backend export test, then regenerates packages/shared/api/schema.d.ts
```

Commit `packages/shared/api`. CI fails with "API contract changed but packages/shared/api was not regenerated" when you forget. Money is always a string in JSON (`"1234.50"`); show it with `formatInr` from `@hsp/shared/format`.

## Checks

| Command                             | What it does                                                                           |
| ----------------------------------- | -------------------------------------------------------------------------------------- |
| `pnpm lint`                         | ESLint, including the rule that forbids `fetch`, `axios` and friends in web and mobile |
| `pnpm format` / `pnpm format:check` | Prettier (write / check)                                                               |
| `pnpm typecheck`                    | TypeScript in shared, web and mobile                                                   |
| `pnpm test`                         | Vitest (shared, web) and jest-expo (mobile)                                            |
| `cd backend` then wrapper `verify`  | Backend unit and integration tests (needs Docker)                                      |

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs on every push and on pull requests to `housing_society_1`: a **backend** job (secret scan, `./mvnw verify`, contract-drift check) and a **frontend** job (format, lint, typecheck, tests). Each step is named, so a red run shows which part failed. To make the checks block merging, enable branch protection on `housing_society_1` with both jobs as required checks (a repository owner action).

## Troubleshooting (general)

- **`./mvnw` in Git Bash on Windows fails with "Permission denied" or "fail to move MAVEN_HOME":** use `./mvnw.cmd` instead. Running the same command again does not help: the shell script cannot move the downloaded Maven into your `.m2` folder on Windows.
- **First `mvnw.cmd` run fails with "access denied" while unpacking Maven:** run the same command again. Antivirus software can lock the freshly downloaded files.
- **`mvnw: command not found` (exit 127) in bash or Linux:** type `./mvnw`; the current folder is not on the PATH.
- **`pnpm install` says up to date but a package is missing:** delete `node_modules/.pnpm-workspace-state.json` and run `pnpm install` again.
- **Windows:** all root scripts are Node-based and work in PowerShell, cmd and Git Bash.
- **`git status` shows `web/next-env.d.ts` or `web/AGENTS.md` after `pnpm dev:web` or a web build:** they are generated by Next.js and ignored by git (`.gitignore`, `.prettierignore`). `web/next.config.ts` sets `agentRules: false` and `experimental.agentUpgrade: false`, so `next dev` does not write `AGENTS.md`. `next-env.d.ts` is missing in a fresh clone until the first `dev` or `build`; lint, format check, typecheck and tests do not need it.
