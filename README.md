# HSP: Housing Society Platform

A platform where a housing society's committee manages money, communication and daily operations, and where
residents pay dues, raise issues and get updates. Web, Android and iOS, on one Java API.

Full scope and phases: [`docs/PROJECT_PLAN.md`](docs/PROJECT_PLAN.md). Team rules: [`CLAUDE.md`](CLAUDE.md).

## Repository layout
| Folder | What it is |
|---|---|
| `backend/` | Spring Boot API (Java 21, PostgreSQL 16, Flyway) |
| `web/` | Next.js admin and resident portal |
| `mobile/` | Expo app for Android and iOS |
| `packages/shared/` | TypeScript shared by web and mobile (API client, validation, i18n, formatting) |
| `docs/` | Plan, architecture, decisions (ADRs), feature folders |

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

_The sections "Start local services", "Run the backend / web / mobile", "Migrations" and "CI" are added by tasks T-2, T-3, T-13, T-14, T-15 and T-16 of F-001._
