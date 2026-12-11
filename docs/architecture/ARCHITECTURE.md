# HSP — Architecture overview
Owner: Architect agent. Keep it short and current. Last updated 2026-12-11 (F-002 fix round; ADR-006 and ADR-007 amended).

## 1. High level
```
 Web (Next.js 16) ─┐
                   ├──► REST API (Spring Boot 4.x, /api/v1) ──► PostgreSQL 16
 Mobile (Expo 58) ─┘          │        │        │
                              │        │        └──► S3-compatible storage (files)
                              │        └──► FCM / Email / SMS (notifications)
                              └──► Razorpay (payments, Phase 2)
```
- **One API for all clients.** The OpenAPI spec is the contract. The backend exports it to `packages/shared/api/openapi.json`; openapi-typescript generates the types and openapi-fetch is the runtime client (ADR-004). CI fails if the committed client is out of date.
- **Modular monolith**: one deployable Spring Boot app, packages by feature (`com.hsp.billing`, `com.hsp.complaint` …). Modules talk through services or Spring application events, never through each other's repositories (checked by ArchUnit).
- **Multi-tenant by `societyId`** on every business table, enforced by Hibernate `@TenantId` with a fail-closed `SocietyTenantResolver` and a `SocietyContext` (ADR-005). Cross-society code must use `SocietyContext.runAsPlatform(...)` explicitly. From F-002 every society table has a foreign key to `society`. Platform-level entities: `Society`, `Person` (one per mobile number); `Member` links a person to a society.
- **Direct SQL** bypasses the society filter. It is allowed only in the classes listed in `GuardRails` (ADR-007). The entity manager and changing the society (`runAs`, `set`) have their own short lists there. Features use repository methods with `@Query`. PostgreSQL row-level security follows before F-004.

## 2. Why this front-end
- **Next.js (React + TS)** for web: strong admin-dashboard ecosystem (tables, charts, forms); large talent pool.
- **React Native + Expo** for Android + iOS: one codebase, same language and React skills as web, OTA updates, easy push.
- Web and mobile share the API client, types, query hooks, validation, i18n resources and formatting in `packages/shared`. That is the main "generic code" win.
- Flutter was considered and rejected (ADR-001).

## 3. API conventions
- Base path `/api/v1`; resources plural (`/flats/{id}/bills`); JSON camelCase.
- **Time:** instants as ISO-8601 UTC (`2026-12-10T07:00:00Z`); business dates as `YYYY-MM-DD`. Display is always Asia/Kolkata (`packages/shared/format`).
- **Money:** JSON **string** decimal (`"123456.50"`, OpenAPI `type: string, format: decimal`), never a JSON number. INR. Display with `formatInr` → `₹1,23,456.50`.
- **Lists:** `page` (0-based, default 0), `size` (default 20, max 100), `sort=field,asc|desc` (allowed fields per endpoint via `@SortableFields`), plus filters. Response `{ items, page, size, totalItems }`. Out-of-range values give 400; nothing is clamped silently.
- **Errors:** RFC 7807 `application/problem+json` with `type` (`urn:hsp:problem:<code>`), `title`, `status`, `detail`, `instance`, `code` (stable UPPER_SNAKE), `requestId`, `fieldErrors[{field, messageKey, message}]`. Messages are localized by `Accept-Language` (en, hi, mr; fallback en).
- **Updates:** update DTOs carry `version`; a stale version gives 409 `CONCURRENT_MODIFICATION`.
- **Headers:** `Authorization: Bearer <jwt>` (from F-002), `X-Request-Id` (in/out), `Accept-Language`, `Idempotency-Key` on payment-creating endpoints.
- **Auth (ADR-006):** default-deny. Public are health (`hsp.security.public-paths`, per profile) and the three endpoints marked `@PublicEndpoint` (`/auth/otp`, `/auth/login`, `/auth/refresh`). Every other endpoint has `@PreAuthorize("hasAuthority('<PERMISSION>')")`; the build fails without it. Permissions come from the roles through `RolePermissions`. The apps build menus from `me.permissions`, never from role names.
- **Session:** 10-minute JWT without roles + rotating renewal token (web: HttpOnly cookie on `/api/v1/auth`; mobile: secure store). Session, status and roles are read from the database on every request. Web and API must share one site.

## 4. Cross-cutting
| Concern | Approach |
|---|---|
| Base entity | `AuditedEntity` (id UUID, created/updated at/by, deleted at/by, version) → `BaseEntity` (+ `societyId` `@TenantId`). Standard column block in F-001 design §4 |
| Soft delete | `HspRepositoryImpl` turns deletes into updates; `@SQLRestriction("deleted_at IS NULL")` on every entity; partial unique indexes |
| Concurrency | `@Version` optimistic locking on every entity |
| Audit | `created_by/updated_by` via JPA auditing (person id, `operator` or `system`) + append-only `audit_log` through `AuditLog.record` (F-002) |
| Money | `BigDecimal` / `numeric(12,2)`, INR, JSON string |
| Files | Private bucket, signed URLs, size/type validation; S3 API only (AWS SDK v2), so any S3-compatible server works (F-007) |
| Jobs | Spring `@Scheduled`; + ShedLock for jobs that must not run twice (from F-004/F-005). Technical tables (codes, sessions) are cleaned daily |
| Safe start | The jar has no default profile. Without `local`, `test` or `dev`, missing or weak settings stop the start (`StartupSettingsGuard`, ADR-007) |
| Web headers | Nonce CSP in `web/src/proxy.ts`, other headers in `next.config.ts`. Pages are rendered per request |
| Notifications | `NotificationService` + templates + user preferences (F-010) |
| i18n | Backend `messages*.properties`; front-end i18next with shared JSON in `packages/shared/i18n`; English first, hi/mr ready |
| Observability | Actuator health + liveness/readiness, `X-Request-Id` in MDC on every log line, structured JSON logs outside `local` |
| Errors | One `GlobalExceptionHandler`; `HspException(ErrorCode)`; no stack traces or SQL in responses |
| Architecture rules | ArchUnit tests in the backend build; ESLint rule blocking `fetch` outside `packages/shared/api` |

## 5. Tooling & versions (pin exact versions in build files)
Java 21 · Spring Boot 4.2.x (ADR-003) · springdoc 3.x · PostgreSQL 16 · Flyway · Testcontainers · ArchUnit · MapStruct · Node 24 LTS · pnpm 10 workspaces · Next.js 16 · Tailwind 4 · shadcn/ui · TanStack Query · i18next · zod · Expo SDK 58 · Vitest (shared, web) · jest-expo (mobile) · Playwright / Maestro for E2E (from F-002/M2).

## 6. Environments & CI
- **local:** `compose.yaml` → postgres 16, S3-compatible store (ADR-004), Mailpit. One command: `pnpm infra:up`. Then dev → staging → production (not set up in F-001).
- **Profiles:** `SPRING_PROFILES_ACTIVE` = `local | test | dev | staging | prod`. All settings come from env vars; only `local` has defaults. From F-002 there is no default profile; `spring-boot:run` uses `local`. Staging and prod need a real code sender (SMS), which does not exist yet.
- **CI:** GitHub Actions (ADR-002). Parallel `backend` (mvn verify + contract drift check + gitleaks) and `frontend` (format, lint, typecheck, tests) jobs. The merge gate is a manual check for now: the product owner merges only when both jobs are green. GitHub does not enforce it (see the note in ADR-002).
