# HSP — Architecture overview
Owner: Architect agent. Keep it short and current. Last updated 2026-12-21 (F-010 design: notification service ADR-016, ADR-007/012 amended). Before: 2026-12-20 (F-005 design: dues ledger ADR-015, PDF ADR-014, ADR-007/013 amended). Before: 2026-12-18 (F-004 design: billing module, ADR-013 billing engine, X-9, ADR-006/007/012 amended). Before: 2026-12-17 (F-024 design: row-level security, two database users, ADR-012, ADR-007 amended). Before: 2026-12-12 (F-002 slice B, F-003 design, ADR-009, ADR-010).

## 1. High level
```
 Web (Next.js 16) ─┐
                   ├──► REST API (Spring Boot 4.x, /api/v1) ──► PostgreSQL 16
 Mobile (Expo 58) ─┘          │        │        │
                              │        │        └──► S3-compatible storage (files)
                              │        └──► FCM (Android) / APNs (iOS) / SMTP e-mail (notifications, ADR-016); SMS, WhatsApp later
                              └──► Razorpay (payments, Phase 2)
```
- **One API for all clients.** The OpenAPI spec is the contract. The backend exports it to `packages/shared/api/openapi.json`; openapi-typescript generates the types and openapi-fetch is the runtime client (ADR-004). CI fails if the committed client is out of date.
- **Modular monolith**: one deployable Spring Boot app, packages by feature (`com.hsp.billing`, `com.hsp.complaint` …). Modules talk through services or Spring application events, never through each other's repositories (checked by ArchUnit).
- **Multi-tenant by `societyId`** on every business table, enforced by Hibernate `@TenantId` with a fail-closed `SocietyTenantResolver` and a `SocietyContext` (ADR-005). Cross-society code must use `SocietyContext.runAsPlatform(...)` explicitly. From F-002 every society table has a foreign key to `society`. Platform-level entities: `Society`, `Person` (one per mobile number); `Member` links a person to a society.
- **Direct SQL** bypasses the society filter. It is allowed only in the classes listed in `GuardRails` (ADR-007). The entity manager and changing the society (`runAs`, `set`) have their own short lists there. Features use repository methods with `@Query`. **Second guard (F-024, ADR-012): PostgreSQL row-level security.** The app connects as a role that owns nothing (`hsp_app`); Flyway migrates as the owner. Every transaction is bound to its society by `hsp_rls.bind_society` (key-proved, transaction-bound; `set_config` cannot switch it); no society, `PLATFORM` or a statement outside a transaction sees no society row. `society` and `person` are protected too; cross-society questions (login, set-up, "number in use") go through owner-owned `SECURITY DEFINER` functions in schema `hsp_rls`, one Java caller each. Every repository interface is `@Transactional(readOnly = true)`. **Every new society table** gets `ENABLE ROW LEVEL SECURITY`, policy `society_isolation`, grants to `${approle}` and a line in `RlsInventoryIT` in the same migration. From F-003 every new society table also has `UNIQUE (id, society_id)` and composite foreign keys `(parent_id, society_id)`, so a row cannot point to a parent of another society.

### 1.1 Modules (backend packages)
| Module | What it holds | Talks to |
|---|---|---|
| `common.*` | Base entities, tenancy, security (`CurrentUser`, `Permission`, `RolePermissions`), errors (`ConstraintErrors` from F-003), paging, audit, `AdvisoryLock`, contact (`MobileNumber`, `MobileSearch`, `IndianPhone`), text rules (`SafeText`, F-003), spreadsheet (F-003, ADR-010) | everyone uses it |
| `society` | `Society` (platform-level) with its profile (F-003), `SocietyService.lock` = the **society row lock**: every change of people, links or the import takes it first, then reloads the caller | `people`, `flat` |
| `people` | `Person` (platform-level, one per number), `Member` (roles, status per society), `AccessDirectory` (the only cross-society reads, used at login), people query and command services, `ResidentAccessService` (the one writer of roles and status from links, ADR-009), port `ResidenceLookup` | `society`; publishes `AccessEnded` (→ `auth` ends sessions) |
| `auth` | Login codes, sessions, renewal tokens | `people` through `AccessDirectory` and events |
| `flat` (F-003) | Wings, flats, tenancies, flat links (who lives where, from when to when), My flat, US-10 linking, import and export | `people` services (never `Person` or its repository), `society` |
| `setup` | Operator commands | `people`, `society` |
| `billing` (F-004, ADR-013) | Billing settings, charge heads and rates, selected flats, bill runs, bills and lines, bill numbers; the generic engine (`ChargeCalculator`, `ChargeService.issue`, `BillCancellationPolicy`) that F-005, F-006, F-015 reuse; the automatic monthly run. **F-005 (ADR-015):** payments, receipts, opening balances, the dues ledger (`flat_due`, `flat_credit`, `money_allocation`, one writer `DuesLedger`), late fee and waiver, `BillingVisibility` (what a resident sees) | `flat` through `FlatBillingFacts`, `society` (`areaBasisOf`, `letterhead`), `people` (`CallerCheck`, `ResidentAccessService.summaries`) |
| `notification` (F-010, ADR-016) | The one way to tell people something (BR-1). Other modules use only its `api` package: `NotificationService.request` inside the caller's transaction (an outbox row), `NotificationTypeDefinition` / `NotificationCategory` contributed as beans by the owning module, SPIs `NotificationAudience` (per-recipient values), `NotificationSourceAccess` ("Open"), `RecipientRuleResolver`, `ChannelSender`. Holds Inbox items, Deliveries (push, e-mail; SMS and WhatsApp later), Preferences, Society notification settings, Device registrations, e-mail confirmation; Templates in `notifications*.properties` | `people` (`NotificationContacts`), `flat` (`FlatRecipients`), `auth` (event `SessionsEnded`); `billing` uses its `api` (money types, dues reminders) and implements the SPIs |

**Resident roles follow links (ADR-009):** Owner, Tenant and Family member are stored in `society_member.roles` like every role, but only `ResidentAccessService` writes them, after each link change in the same transaction. The last link ending (with no committee role) deactivates the person and ends the sessions. The login path reads only the member row, as before.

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
| Concurrency (per society) | Every change of people, flat links or an import first takes the society row lock (`SocietyService.lock`), then reloads the caller and checks his rights again. One import per society: `AdvisoryLock.tryLock` (F-003). Every billing write takes the billing lock `AdvisoryLock.tryLock("billing:<society>")` first; busy = 409 `BILLING_BUSY` (F-004, ADR-013). Payments, reversals, waivers and opening balances try for up to 3 seconds first (F-005) |
| Database constraints | Partial unique indexes are the second line behind the service checks; `ConstraintErrors` maps each constraint name to an error code and field (F-003, SEC-28). The JDBC driver runs with `logServerErrorDetail=false`, so no value (e.g. a mobile number) reaches a log |
| Text input | `SafeText` on every name and label: no Unicode Cc, Cf, Zl, Zp or lone surrogates, except ZWJ/ZWNJ between two Devanagari characters; must start with a letter or digit. Java and TS share one fixture file (F-003, O-S1) |
| Number search | `MobileSearch`: without `PEOPLE_VIEW_MOBILE` only the last 4 digits or fewer; with it, the whole number or digits inside the 10 digits (F-003, SEC-26) |
| Spreadsheets | `com.hsp.common.spreadsheet` on Apache POI: formulas never evaluated on import, text cells with a risky first character written with the quote-prefix style on export; preview stores nothing, import re-uploads with the file hash and saves all or nothing (ADR-010) |
| PDF documents | `com.hsp.common.pdf` on Apache PDFBox with the embedded font Mukta: user text is drawn as text, never read as markup; no links, no outside request; made on request, not stored (F-005, ADR-014) |
| Save once | Forms that create money records send `Idempotency-Key` (a UUID per opened form). Same key and content = the same record; same key with other content = 409 (F-005) |
| Lists (UI) | One generic list per app: web `ListPage` + `DataTable` + `FilterBar` + `Pagination`, mobile `ListScreen` + filters, both driven by the shared `useListState` and a query hook. Columns are data (`hideOnSmall`, `stackOnSmall` from F-003); texts such as "could not load" are props |
| Audit | `created_by/updated_by` via JPA auditing (person id, `operator` or `system`) + append-only `audit_log` through `AuditLog.record` (F-002) |
| Money | `BigDecimal` / `numeric(12,2)`, INR, JSON string; aggregates of many records (a bill run total) `numeric(14,2)`. Bill numbers gapless per society and financial year (`bill_sequence`, ADR-013) |
| Files | Private bucket, signed URLs, size/type validation; S3 API only (AWS SDK v2), so any S3-compatible server works (F-007) |
| Jobs | Spring `@Scheduled`. ShedLock is not used: jobs that must not run twice are guarded per society by a database lock (F-004 `BillingAutoRunJob`, daily 06:00 IST and 2 minutes after start, ADR-013). Technical tables (codes, sessions) are cleaned daily. F-010: `NotificationWorker` (every 5 s and woken after commit), `DuesReminderJob` (10:00 IST), `NotificationCleanupJob` (03:45 IST, one parameterless owner function for retention). A job on society data runs per society with `SocietyContext.runAs` outside a transaction (ADR-012); `runAsPlatform` sees no society row |
| Safe start | The jar has no default profile. Without `local`, `test` or `dev`, missing or weak settings stop the start (`StartupSettingsGuard`, ADR-007). In every profile the start stops when `DB_USERNAME` is the table owner, a superuser, has `BYPASSRLS` or owns objects (`DatabaseRoleCheck`, ADR-012) |
| Web headers | Nonce CSP in `web/src/proxy.ts`, other headers in `next.config.ts`. Pages are rendered per request |
| Notifications | F-010, ADR-016: a feature calls `NotificationService.request(...)` in its own transaction (an outbox row, `ON CONFLICT DO NOTHING` on type + request key); a worker per server claims requests and Deliveries with `FOR UPDATE SKIP LOCKED` (leases, retries after 1/5/30 min, an interrupted send is never repeated). Every Notification has an Inbox item; push (FCM for Android, APNs for iOS, a recording stand-in outside staging/prod) and e-mail (SMTP, Mailpit locally) are Deliveries. Values are cleaned by `TextRules.neutralise`; recipient-specific values (tenant amounts) come from the owning feature's `NotificationAudience`. Quiet hours 22:00–07:00 IST for Normal pushes. Recipe for a new type: F-010 design 2.3 |
| i18n | Backend `messages*.properties`; front-end i18next with shared JSON in `packages/shared/i18n`; English first. Hindi and Marathi are loaded (`locales/hi.json`, `locales/mr.json`, `messages_hi/mr.properties`), approved by the product owner on 2026-12-17 (F-003, B-002); tests keep the key sets and placeholders equal to English |
| Observability | Actuator health + liveness/readiness, `X-Request-Id` in MDC on every log line, structured JSON logs outside `local` |
| Errors | One `GlobalExceptionHandler`; `HspException(ErrorCode)`; no stack traces or SQL in responses |
| Architecture rules | ArchUnit tests in the backend build; ESLint rule blocking `fetch` outside `packages/shared/api` |

## 5. Tooling & versions (pin exact versions in build files)
Java 21 · Spring Boot 4.2.x (ADR-003) · springdoc 3.x · PostgreSQL 16 (one pinned 16.x image, F-003) · Apache POI 5.4+ (ADR-010) · Apache PDFBox 3.0 (ADR-014) · Flyway · Testcontainers · ArchUnit · MapStruct · Node 24 LTS · pnpm 10 workspaces · Next.js 16 · Tailwind 4 · shadcn/ui · TanStack Query · i18next · zod · Expo SDK 58 · Vitest (shared, web) · jest-expo (mobile) · Playwright / Maestro for E2E (from F-002/M2).

## 6. Environments & CI
- **local:** `compose.yaml` → postgres 16 (two users: owner `hsp` for Flyway and tooling, application role `hsp_app` created by `infra/postgres/initdb/10-hsp-app-role.sh`; existing volume: `pnpm db:app-role`, F-024), S3-compatible store (ADR-004), Mailpit. One command: `pnpm infra:up`. Then dev → staging → production (not set up in F-001).
- **Profiles:** `SPRING_PROFILES_ACTIVE` = `local | test | dev | staging | prod`. All settings come from env vars; only `local` has defaults. From F-002 there is no default profile; `spring-boot:run` uses `local`. Staging and prod need a real code sender (SMS), which does not exist yet.
- **CI:** GitHub Actions (ADR-002). Parallel `backend` (gitleaks, osv-scanner, mvn verify, pnpm audit, contract drift check), `frontend` (format, lint, typecheck, tests, `next build`, `expo export`) and, from F-003 (B-009), `e2e` (compose PostgreSQL and Mailpit, database `hsp_e2e_ci`, backend jar, production web build, Playwright; traces and screenshots kept on failure) jobs. The merge gate is a manual check for now: the product owner merges only when all jobs are green. GitHub does not enforce it (see the note in ADR-002).
