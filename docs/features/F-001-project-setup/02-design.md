# F-001 Project setup: Technical design
**Author:** architect · **Date:** 2026-12-10 · **Based on:** 01-requirements.md v1 (8 stories, 47 ACs) · **Corrected 2026-12-10 (Manager review):** API docs in staging and prod answer 401, not 404, in sections 3 and 10. Text only, no design change
**ADRs written for this design:** ADR-002 (CI), ADR-003 (Spring Boot 4.x), ADR-004 (monorepo and front-end tooling, local services), ADR-005 (society scoping, soft delete, locking, money JSON)

## 0. Assumptions for unanswered open questions
All of Q1–Q8 were answered by the product owner on 2026-12-10. Q1, Q2 and Q6 are explicit answers; Q3, Q4, Q5, Q7 and Q8 accept the BA's proposed defaults "for now". Each one can be changed later at the cost shown.
| Q | Default used | Where it shows up | Cost to change later |
|---|---|---|---|
| Q1 | **Answered:** GitHub + GitHub Actions | ADR-002, T-15 | n/a (confirmed) |
| Q2 | **Answered:** product owner's iPhone 13 with Expo Go (no Mac) | T-14, AC-7.3, AC-7.5 | None |
| Q3 | Android 8+, iOS 15+, last 2 versions of the major browsers | Expo / browserslist defaults | Config only |
| Q4 | Coverage reported, no gate | T-15 | One CI flag |
| Q5 | CI builds and tests only, no deploy | ADR-002 | New job |
| Q6 | **Answered: reject the second save (409)** | `version` column on every table (ADR-005) | n/a (confirmed) |
| Q7 | `10-Dec-2026`, `12:30 PM`, IST | `packages/shared/format` | One function |
| Q8 | App name "HSP" | `i18n` key `app.name`, Expo `app.config.ts` | Config only |

## 1. Reuse plan
Reuse check: `docs/FEATURE_REGISTRY.md` lists only *planned* items. A search of the repo found no `backend/`, `web/`, `mobile/` or `packages/` folders and no migrations. F-001 creates the base pieces.
| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Base fields for every record | none (registry: planned BaseEntity) | **Create new (generic)**: `AuditedEntity` → `BaseEntity` | Every feature extends it |
| Society scoping | none | **Create new (generic)**: `SocietyContext`, `SocietyTenantResolver` | Cross-cutting; ADR-005 |
| Soft delete | none | **Create new (generic)**: `HspRepository` / `HspRepositoryImpl` | Every repository inherits it |
| Error responses | none (planned GlobalExceptionHandler) | **Create new (generic)**: `ErrorCode`, `HspException`, `GlobalExceptionHandler` | One problem+json shape |
| List responses | none (planned PageResponse) | **Create new (generic)**: `PageResponse<T>`, `PageQuery`, `@SortableFields` | Every list endpoint |
| Request id + logs | none | **Create new (generic)**: `RequestIdFilter` | Cross-cutting |
| Translations | none | **Create new (generic)**: backend `messages*.properties`; front `packages/shared/i18n` | B-002 |
| ₹ / date formatting | none | **Create new (generic)**: `packages/shared/format` | Every money or date screen |
| API client | none (planned) | **Create new (generated + thin wrapper)**: `packages/shared/api` | Single source = OpenAPI |
| Paging validation (front) | none (planned validation) | **Create new (generic)**: `packages/shared/validation/paging.ts` | Example + reused by F-003 lists |
| Local DB / mail / S3 | none | Off-the-shelf images in `compose.yaml` | ADR-004 |

## 2. Generic opportunities
Everything F-001 builds is generic. The Developer adds each piece to `FEATURE_REGISTRY.md` (replacing the "_(planned)_" rows) in the task that creates it:
- `com.hsp.common.entity`: `AuditedEntity`, `BaseEntity`, `HspRepository`, `HspRepositoryImpl`
- `com.hsp.common.tenancy`: `SocietyContext`, `SocietyTenantResolver`
- `com.hsp.common.error`: `ErrorCode`, `HspException` (+ `NotFoundException`, `ConflictException`), `GlobalExceptionHandler`, `ProblemFactory`
- `com.hsp.common.paging`: `PageResponse<T>`, `PageQuery`, `@SortableFields`, `PageQueryArgumentResolver`
- `com.hsp.common.web`: `RequestIdFilter`, `CorsConfig`
- `com.hsp.common.security`: `SecurityConfig` (public-path list from config), `ProblemAuthenticationEntryPoint`, `ProblemAccessDeniedHandler`. F-002 extends these, never replaces them.
- `com.hsp.common.json`: `MoneyJacksonConfig` (BigDecimal ↔ string), `OpenApiConfig`
- `com.hsp.common.time`: `BusinessTime` (Clock bean, `ZoneId ASIA_KOLKATA`)
- Test support (`src/test/.../common/testsupport`): `AbstractIntegrationTest`, `ArchitectureRulesTest`. Every later feature's integration tests extend `AbstractIntegrationTest`.
- `packages/shared`: `api/` (`createHspClient`, `ApiError`, `useHealth` as the pattern for every later query hook), `validation/`, `constants/`, `i18n/`, `format/`
- Later (not F-001): F-003 should add a generic `usePagedQuery<T>` hook in `packages/shared/api/hooks` on top of `PageResponse`, used by the web `ListPage` and the mobile `ListScreen`.

## 3. API contract
Base path `/api/v1`. F-001 has **no business endpoints**. The live surface is health plus API docs. Test-only endpoints exist only in the test classpath.

| Method | Path | Roles | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/actuator/health` | Public | — | `200 {"status":"UP","components":{"db":{"status":"UP"},…}}`. `components` shown in local/dev/test only. `503` with `DOWN` if the DB is down | — |
| GET | `/actuator/health/liveness`, `/readiness` | Public | — | `200/503` probes (for future deployment) | — |
| GET | `/v3/api-docs`, `/swagger-ui.html` | Public in **local, dev, test**; **disabled** in staging and prod | — | OpenAPI 3.1 JSON / UI | 401 `UNAUTHORIZED` for anonymous callers when disabled (the login check runs first; a signed-in caller gets 404) |
| any | anything else | Authenticated (no login exists until F-002, so 401) | — | — | `401 UNAUTHORIZED` problem+json |
| GET | `/api/v1/_test/records` | **Test classpath only** | `page,size,sort,name` | `PageResponse<TestRecordDto>` | 400 `VALIDATION_FAILED` |
| POST | `/api/v1/_test/records` | Test only | `{name, amount}` | `201 TestRecordDto` | 400 |
| PUT | `/api/v1/_test/records/{id}` | Test only | `{name, amount, version}` | `200` | 404, 409 `CONCURRENT_MODIFICATION` |
| DELETE | `/api/v1/_test/records/{id}` | Test only | — | `204` | 404 |
| GET | `/api/v1/_test/errors/{kind}` | Test only | kind = `not-found, forbidden, conflict, boom` | — | the matching problem+json |

Health is in the OpenAPI spec (`springdoc.show-actuator=true`, actuator group only). That lets the starter screens call it **through the generated client** (AC-7.1). The `/_test/**` paths are excluded from the exported spec (`springdoc.paths-to-exclude`).

**Response shapes (contract for every later feature):**
```jsonc
// problem+json (AC-5.1–5.3)
{ "type": "urn:hsp:problem:validation-failed", "title": "Validation failed", "status": 400,
  "detail": "2 fields are invalid", "instance": "/api/v1/_test/records",
  "code": "VALIDATION_FAILED", "requestId": "c0a8…",
  "fieldErrors": [ { "field": "name", "messageKey": "validation.required", "message": "Name is required" } ] }
// list (AC-5.4); page is 0-based
{ "items": [ … ], "page": 0, "size": 20, "totalItems": 137 }
```
- `ErrorCode` (stable, upper snake case) to HTTP status: `VALIDATION_FAILED` 400, `BAD_REQUEST` 400, `UNAUTHORIZED` 401, `FORBIDDEN` 403, `NOT_FOUND` 404, `CONFLICT` 409, `CONCURRENT_MODIFICATION` 409, `SOCIETY_CONTEXT_MISSING` 500 (a programming error, logged), `INTERNAL_ERROR` 500. `type` = `urn:hsp:problem:<code-kebab>`. `title`/`detail` come from message keys `error.<CODE>.title` / `.detail`, localized by `Accept-Language` (AC-5.5).
- Paging: `page` ≥ 0 (default 0), `size` 1–100 (default 20). `sort=field,asc|desc`, repeatable; allowed fields come from the endpoint's `@SortableFields`. Outside range or unknown field → 400 `VALIDATION_FAILED` with a field error (AC-5.4, E-8). **No silent clamping.**
- Headers: request id is `X-Request-Id` (in and out; exposed to CORS). `Accept-Language: en|hi|mr`. `Authorization: Bearer` (F-002).
- Money: JSON string, `format: decimal` (ADR-005). Time: ISO-8601 UTC.

## 4. Data model
**Main migrations (`backend/src/main/resources/db/migration/`):**
- `V1__baseline.sql`: no tables (AC-3.5). It holds a header comment with the conventions below and one harmless statement (`SELECT 1;`), so Flyway records version 1 (AC-3.1). It is the anchor for F-002's `V2__…`.

**Standard column block. Every business table from F-002 on copies it exactly:**
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | uuid | PK | App-generated (`@UuidGenerator(style = TIME)`) |
| society_id | uuid | NOT NULL, `CHECK (society_id <> '00000000-0000-0000-0000-000000000000')` | `@TenantId`. Omitted only on tables a design names as platform-level |
| created_at | timestamptz | NOT NULL | JPA auditing |
| created_by | varchar(64) | NOT NULL | User id or `system` (BR-3) |
| updated_at | timestamptz | NOT NULL | |
| updated_by | varchar(64) | NOT NULL | |
| deleted_at | timestamptz | NULL | Soft delete (BR-2) |
| deleted_by | varchar(64) | NULL | |
| version | bigint | NOT NULL DEFAULT 0 | Optimistic lock (Q6) |
Indexes: `(society_id)` on every tenant table. Unique business keys are partial: `UNIQUE (society_id, <key>) WHERE deleted_at IS NULL`.
The "deleted" flag in the requirements data table is **derived** (`deleted_at IS NOT NULL`, exposed as `isDeleted()`), not a separate column.

**Test-only migration (`backend/src/test/resources/db/testmigration/`, added to Flyway locations in the `test` profile only):**
- `V9000__test_record.sql`: table `test_record` = the standard block + `name varchar(100) NOT NULL` + `amount numeric(12,2) NOT NULL`, with partial unique `(society_id, name)`. Main migrations stay far below 9000, and the test DB is fresh on every run, so there is no ordering clash. It never reaches a real DB.

## 5. Backend components
Spring Boot **4.2.x** (ADR-003), Java 21, Maven wrapper (`mvnw` + `mvnw.cmd`). One module, `backend/pom.xml`, groupId `com.hsp`, artifactId `hsp-backend`.
Dependencies: web, validation, data-jpa, flyway (+ `flyway-database-postgresql`), postgresql, security, actuator, springdoc-openapi-starter-webmvc-ui 3.x, mapstruct 1.6 (annotation processor; the `mapper` package convention). Test: spring-boot-starter-test, spring-security-test, testcontainers-postgresql (`@ServiceConnection`), archunit-junit5, jacoco plugin (report only).

```
backend/src/main/java/com/hsp/
  HspApplication.java
  common/
    entity/   AuditedEntity, BaseEntity, HspRepository, HspRepositoryImpl, JpaConfig (@EnableJpaAuditing, @EnableJpaRepositories(repositoryBaseClass=HspRepositoryImpl), AuditorAware → "system")
    tenancy/  SocietyContext, SocietyTenantResolver, TenancyHibernateConfig (HibernatePropertiesCustomizer registers the resolver)
    error/    ErrorCode, HspException (+ subclasses), GlobalExceptionHandler (extends ResponseEntityExceptionHandler), ProblemFactory
    paging/   PageResponse<T>, PageQuery, SortableFields, PageQueryArgumentResolver, WebPagingConfig
    web/      RequestIdFilter (Ordered.HIGHEST_PRECEDENCE), CorsConfig
    security/ SecurityConfig, HspSecurityProperties (hsp.security.public-paths), ProblemAuthenticationEntryPoint, ProblemAccessDeniedHandler
    json/     MoneyJacksonConfig (Jackson 3 JsonMapperBuilderCustomizer: BigDecimal → plain string), OpenApiConfig (BigDecimal schema = string/decimal; ProblemDetail schema; actuator group)
    i18n/     I18nConfig (AcceptHeaderLocaleResolver, supported en/hi/mr, default en; MessageSource UTF-8, fallbackToSystemLocale=false)
    time/     BusinessTime (Clock bean UTC, ZoneId ASIA_KOLKATA)
  (features later: com.hsp.<feature>.{controller,service,repository,dto,entity,mapper})
backend/src/main/resources/
  application.yml (+ -local, -test, -dev, -staging, -prod), messages.properties, messages_hi.properties, messages_mr.properties, db/migration/V1__baseline.sql
```
Key behaviours:
- **Profiles (AC-2.5):** `SPRING_PROFILES_ACTIVE` ∈ `local|test|dev|staging|prod`; default `local`. The `local` profile imports `optional:file:../.env[.properties]`, so the root `.env` drives both Docker and the backend. Every value comes from env vars (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `HSP_CORS_ALLOWED_ORIGINS`, …). Only `local` has defaults, and they match `.env.example`.
- **Health (AC-2.2):** expose only `health`. `show-components: always` in local/dev/test, `never` in staging/prod; `show-details: never` everywhere. Probes enabled.
- **Flyway (AC-3.1, 3.2):** `validate-on-migrate=true` (default), so an edited applied migration fails startup with the checksum message. `baseline-on-migrate=false`; `clean-disabled=true` except in `test`.
- **JPA:** `open-in-view=false`; `ddl-auto=validate` (schema only via Flyway, BR-9); JDBC time zone UTC.
- **Request id (AC-2.4):** read `X-Request-Id`; accept it only if it matches `^[A-Za-z0-9._-]{1,64}$` (blocks log injection), else generate a UUID. Put it in MDC `requestId` and the response header; clear it in `finally`. Logs: `local` uses a plain pattern with `%X{requestId}`; dev/staging/prod use Spring Boot structured JSON logging (`logging.structured.format.console=ecs`), which includes MDC.
- **Errors (AC-5.1–5.3):** `GlobalExceptionHandler` maps `MethodArgumentNotValidException`, `ConstraintViolationException`, `HandlerMethodValidationException` → 400 with `fieldErrors` (`messageKey` = the constraint's message template without braces, e.g. `validation.required`; `message` = resolved text). `HspException` → its code. `ObjectOptimisticLockingFailureException` → 409 `CONCURRENT_MODIFICATION`. `DataIntegrityViolationException` → 409 `CONFLICT` (generic detail, never the SQL). `NoResourceFoundException` → 404. `Exception` → 500 `INTERNAL_ERROR`: the full stack trace goes to the log with the request id, and the body carries a generic message. Every problem body gets `code` and `requestId`. `server.error.include-stacktrace=never`.
- **Society context:** see ADR-005. `SocietyContext.runAs(UUID, Supplier)` and `runAsPlatform(Supplier)`. `BaseEntity.@PrePersist` throws `HspException(SOCIETY_CONTEXT_MISSING)` when no real society is set.
- **Audit (AC-4.1, 4.2):** `@CreatedDate/@LastModifiedDate` (Instant), `@CreatedBy/@LastModifiedBy` (String) from `AuditorAware`, which returns `"system"` until F-002 replaces it with the user id. `created_*` columns are `updatable=false`.
- **Soft delete (AC-4.3):** `HspRepositoryImpl` overrides `delete`, `deleteById`, `deleteAll*`, `deleteAllInBatch*` → set `deletedAt=now`, `deletedBy=auditor`, then save (version increments). Bulk-delete JPQL in feature repositories is forbidden (ArchUnit rule: no `@Modifying` query whose text starts with `delete`).
- **Transactions:** read-only by default on query services (`@Transactional(readOnly = true)` at class level, write methods override). Pattern shown in the test-record service.

## 6. Front-end (web + mobile + shared)
### Repo root
```
HSP/
  backend/  web/  mobile/  packages/shared/  docs/  .github/workflows/ci.yml
  compose.yaml  .env.example  .gitignore  .gitattributes (* text=auto eol=lf; *.cmd eol=crlf)  .editorconfig
  package.json (private, scripts)  pnpm-workspace.yaml  .npmrc (node-linker=hoisted)  .nvmrc (24)
  eslint.config.mjs  .prettierrc  scripts/api-sync.mjs  README.md
```
Root scripts (all work in PowerShell, cmd and bash; they are node-based, with no `./` shell paths): `infra:up` (`docker compose up -d --wait`), `infra:down`, `api:sync` (runs `mvnw(.cmd) -Dit.test=OpenApiSpecExportIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false verify` in `backend`, then `pnpm --filter @hsp/shared gen:api`), `lint`, `format`, `format:check`, `typecheck`, `test` (all via `pnpm -r`), `dev:web`, `dev:mobile`.

### packages/shared (`@hsp/shared`, TS source, no build)
```
api/       openapi.json (exported, committed)  schema.d.ts (generated, committed)  client.ts  errors.ts  hooks/useHealth.ts  index.ts
validation/ paging.ts (zod pageQuerySchema)  index.ts
constants/  index.ts (PAGE_SIZE_DEFAULT=20, PAGE_SIZE_MAX=100, BUSINESS_TIME_ZONE='Asia/Kolkata', CURRENCY='INR', SUPPORTED_LANGUAGES=['en','hi','mr'], REQUEST_ID_HEADER='X-Request-Id')
i18n/       locales/en.json (complete)  locales/hi.json, mr.json (test strings only)  languages.ts  createI18n.ts
format/     money.ts (formatInr)  date.ts (formatDate, formatTime, formatDateTime)  index.ts
```
- `createHspClient({ baseUrl, getAccessToken?, getLanguage? })` wraps openapi-fetch with middleware that sets `Authorization: Bearer` when `getAccessToken()` returns a token (AC-6.4, used from F-002) and `Accept-Language`. It also turns any non-2xx `application/problem+json` into a thrown `ApiError { status, code, message, requestId?, fieldErrors[] }`, and any network failure into `ApiError { status: 0, code: 'NETWORK_ERROR' }` (AC-6.5, AC-7.2).
- `useHealth()` is a TanStack Query hook over `GET /actuator/health` (retry 1, refetch every 30 s). It is the pattern every later query hook follows.
- `formatInr("123456.5")` → `₹1,23,456.50`. It works on the decimal **string**, with no float, handles negatives and Indian grouping, and always shows 2 decimals. `formatDate(iso)` → `10-Dec-2026`; `formatTime` → `12:30 PM`. Converting from UTC uses a fixed +330 minutes (ADR-004). Month abbreviations stay English for all languages in F-001 (localized months are a later backlog item).
- `createI18n(lang)` returns an i18next instance with `fallbackLng: 'en'` and the bundled resources. In development a `missingKeyHandler` logs a warning (E-7). `languages.ts` is the single list of `{ code, nativeName }`. Adding a language means adding a JSON file and one entry here, with no logic change.
- `hi.json` / `mr.json` hold `app.name`, `status.connected`, `status.unreachable` and `test.devanagari`, for example `"हिंदी परीक्षण — क्षत्रिय, ज्ञान, श्री"` / `"मराठी चाचणी — ळ, क्ष, ज्ञ"`. The conjuncts are there on purpose to catch broken font shaping (AC-7.5).

### web (`@hsp/web`)
Next.js **16.x** (App Router, TypeScript strict), Tailwind CSS 4, shadcn/ui (`card`, `badge`, `select` only), TanStack Query, react-i18next. `next.config.ts`: `transpilePackages: ['@hsp/shared']`, `env.NEXT_PUBLIC_APP_VERSION` from `package.json`.
```
web/src/app/layout.tsx      fonts: next/font Noto Sans + Noto Sans Devanagari (CSS variable stack)
web/src/app/providers.tsx   'use client': QueryClientProvider, I18nextProvider, HspClientProvider (base URL = NEXT_PUBLIC_API_BASE_URL, default http://localhost:8080)
web/src/app/page.tsx        StarterStatus card
web/src/components/starter/StarterStatus.tsx   app name, API status badge (connected / not reachable / checking), version, language select, Devanagari test line
web/src/lib/i18n.ts         language detection: localStorage 'hsp.lang' → navigator.language → 'en'
```
### mobile (`@hsp/mobile`)
Expo **SDK 58**, Expo Router, TypeScript strict, TanStack Query, react-i18next, `expo-localization`, `expo-constants`.
```
mobile/app/_layout.tsx   providers (same three as web)
mobile/app/index.tsx     StarterStatus screen (same content as web; React Native components)
mobile/src/config/apiBaseUrl.ts   EXPO_PUBLIC_API_BASE_URL, else http://<host of Constants.expoConfig.hostUri>:8080 (the dev machine's LAN IP, so it works from a real phone), else http://10.0.2.2:8080 on an Android emulator
mobile/app.config.ts     name from env/“HSP”, version 0.1.0
```
System fonts render Devanagari on both Android and iOS, so no font bundle is needed in F-001. AC-7.5 is checked on a device.

### Lint rule (AC-7.7, BR-10)
In the root `eslint.config.mjs`, for `web/**` and `mobile/**`:
`no-restricted-globals: ['fetch','XMLHttpRequest']`, `no-restricted-properties` on `window.fetch` / `globalThis.fetch`, and `no-restricted-imports` for `axios`, `ky` and `openapi-fetch` ("use @hsp/shared/api"). Inside `packages/shared` the rule applies to every folder **except** `api/`.

## 7. Security design
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| `/actuator/health*` | Public | Component names only in local/dev/test; no details anywhere |
| `/v3/api-docs`, `/swagger-ui/**` | Public in local/dev/test | Disabled (`springdoc.api-docs.enabled=false`, `swagger-ui.enabled=false`) in staging and prod (AC-6.1) |
| `/api/v1/_test/**` | Test classpath only | Code lives in `src/test`; it cannot exist in the jar (AC-5.6). The Security Tester checks the built jar |
| Everything else | Denied (401) until F-002 | Default-deny `anyRequest().authenticated()` |
| Every tenant table | Current society only | `@TenantId` + fail-closed resolver (ADR-005); proven by AC-4.5 tests |
- `SecurityConfig`: stateless sessions, CSRF disabled (no cookies; bearer tokens from F-002), default security headers kept, HTTP Basic and form login **disabled**. `UserDetailsServiceAutoConfiguration` is excluded so no generated password is printed. Public paths come from `hsp.security.public-paths` per profile: prod = health only.
- CORS: allowlist from `HSP_CORS_ALLOWED_ORIGINS` (local default `http://localhost:3000`). Methods GET/POST/PUT/PATCH/DELETE. Exposed header `X-Request-Id`. Native mobile is not subject to CORS.
- Secrets (AC-1.3, BR-8): only env vars. `.env*` git-ignored except `.env.example`. gitleaks runs in CI over the full history (`fetch-depth: 0`). Local defaults are marked "LOCAL ONLY" in `.env.example`.
- Error leakage: no stack trace, SQL or class names in bodies (AC-5.3); `DataIntegrityViolation` gives a generic message.
- Log injection: request-id pattern check; user input is never logged raw at INFO.
- Supply chain: lockfiles committed (`pnpm-lock.yaml`), `--frozen-lockfile` in CI, Maven versions pinned through the Boot BOM, Dependabot (maven, npm, github-actions).
- Rate limiting: not in F-001 (no public input endpoints); designed in F-002 for OTP.

## 8. Jobs / notifications / integrations
- **Jobs:** none in F-001. ShedLock and its table come with the first scheduled job (F-004 or F-005).
- **Notifications:** none (F-010). Mailpit runs locally only (SMTP :1025, UI :8025) for later features.
- **Local services (`compose.yaml`):** `postgres:16-alpine` (healthcheck `pg_isready`, volume `hsp-pg`, port 5432), the local S3 image chosen in T-2 under ADR-004 (ports 9000/9001, volume `hsp-s3`, healthcheck required), `axllent/mailpit` (healthcheck built in). All credentials come from `.env` (`POSTGRES_*`, `S3_*`). Ports can be overridden through `.env` (E-1).
- **CI (ADR-002):** `.github/workflows/ci.yml`, triggered on `push` (all branches, so `feature/**` runs too) and `pull_request` to `housing_society_1`, with `concurrency: cancel-in-progress`.
  - `backend`: checkout (fetch-depth 0) → gitleaks → setup-java 21 (temurin, maven cache) → `./mvnw -B verify` (unit + Testcontainers ITs, JaCoCo report) → setup-node 24 + pnpm (store cache) → `pnpm install --frozen-lockfile` → `pnpm --filter @hsp/shared gen:api` → `git diff --exit-code -- packages/shared/api`. On a diff it prints `::error::API contract changed but packages/shared/api was not regenerated. Run "pnpm api:sync" and commit.` (AC-6.3, AC-8.3). It uploads the JaCoCo report as an artifact.
  - `frontend` (parallel): setup-node + pnpm → `pnpm install --frozen-lockfile` → `pnpm format:check` → `pnpm lint` → `pnpm typecheck` → `pnpm test` (Vitest with coverage for shared and web, jest-expo for mobile). Coverage is uploaded as an artifact.
  - Each step has a clear `name:` ("backend · mvn verify", "web · lint" …), so a failure names its part (AC-8.2).
  - `.github/dependabot.yml`: maven (`/backend`), npm (`/`), github-actions; weekly.
  - Budget for AC-8.4 (under 15 min): backend about 5–7 min with the Maven cache, frontend about 4–6 min in parallel.

## 9. Task breakdown for developer
Do the tasks in order, and commit after each one: `F-001: dev — T-n <short desc>`. "Est." is ideal developer-days for one person; it is a guide, not a commitment.
| Task | Description | Satisfies (US/AC) | Est. |
|---|---|---|---|
| T-1 | **Repo scaffolding.** Root files from §6 (README skeleton, `.gitignore` covering `target/`, `node_modules/`, `.next/`, `.expo/`, `dist/`, `coverage/`, `.env*` except `.env.example`, IDE folders; `.gitattributes`; `.editorconfig`; `.nvmrc`; `.npmrc`; `pnpm-workspace.yaml`; root `package.json` with `packageManager: pnpm@10.x` and `engines`). Empty `backend/ web/ mobile/ packages/shared/` with READMEs. `.env.example` with every variable, a comment and a LOCAL ONLY default | AC-1.1, 1.3, 1.5 | 0.5 |
| T-2 | **Local services.** `compose.yaml` per §8. Pick the local S3 image by the ADR-004 criteria and write the choice into ADR-004's "Decision" table (one line) and dev notes. Root scripts `infra:up/down`. README "Start local services" and "Troubleshooting" (Docker not running; port in use → override in `.env`; Windows firewall prompt) | AC-1.2, E-1 | 0.5 |
| T-3 | **Backend skeleton.** Spring Initializr equivalent: Boot 4.2.x (ADR-003 fallback 4.1.x if springdoc 3.x does not support 4.2 yet), Java 21, deps per §5, `mvnw`/`mvnw.cmd`. `HspApplication`, the `com.hsp.common` package tree with `package-info.java` describing the feature-package convention. Profiles + env config, actuator health config, Flyway `V1__baseline.sql`, JPA settings, `BusinessTime`, `MoneyJacksonConfig` | AC-2.1, 2.2, 2.3, 2.5, 3.1, 3.4 (README section), BR-4, BR-5, BR-9 | 1 |
| T-4 | **Backend test harness.** `AbstractIntegrationTest` (`@SpringBootTest(webEnvironment=RANDOM_PORT)`, `@ActiveProfiles("test")`, a single shared `PostgreSQLContainer("postgres:16-alpine")` with `@ServiceConnection`, `RestTestClient`/MockMvc). Test Flyway location `db/testmigration`, `V9000__test_record.sql`. `ArchitectureRulesTest` (ArchUnit): entities extend `AuditedEntity`; `BaseEntity` subclasses carry `@SQLRestriction("deleted_at IS NULL")`; controllers do not depend on repositories; `com.hsp.<a>` does not touch `com.hsp.<b>.repository`; no `float`/`double` fields in entities; no `@Modifying` delete queries. Health IT and Flyway-history IT | AC-2.6, 3.3, 3.5, (2.2, 3.1 tests) | 1 |
| T-5 | **Request id + logging.** `RequestIdFilter`, MDC, response header, log patterns, structured JSON for dev/staging/prod. Tests: generated id, reused valid id, rejected malformed id, the same id on every log line of one request (capture with `OutputCaptureExtension`) | AC-2.4 | 0.5 |
| T-6 | **Security baseline.** `SecurityConfig`, `HspSecurityProperties`, problem+json 401/403 handlers, `CorsConfig`. Tests: health public; any other path 401 problem+json; docs public in `test`; docs 404 when `springdoc.api-docs.enabled=false` (as set in staging/prod), via a property override in the test | BR-7, AC-6.1 (prod part), AC-5.1 (401/403) | 0.5 |
| T-7 | **Errors + backend i18n.** `ErrorCode`, `HspException`+subclasses, `ProblemFactory`, `GlobalExceptionHandler`, `I18nConfig`, `messages(_hi,_mr).properties` (English complete; hi/mr hold the validation/error keys used by tests). `TestProbeController` `/_test/errors/{kind}`. Tests for every code, field errors, 500 hygiene, `Accept-Language` hi/mr/unknown→en | AC-5.1, 5.2, 5.3, 5.5, 5.6 | 1 |
| T-8 | **Pagination.** `PageResponse`, `PageQuery`, `@SortableFields`, argument resolver, OpenAPI parameter docs. `/_test/records` GET. Tests: defaults, size 100 ok, 101 → 400, size 1000 → 400, unknown sort → 400, totalItems correct | AC-5.4, E-8 | 0.5 |
| T-9 | **Base entity, society scoping, audit, soft delete, locking.** `AuditedEntity`, `BaseEntity` (`@TenantId`, `@Version`, `@PrePersist` guard), `SocietyContext`, `SocietyTenantResolver` + registration, `HspRepository`/`Impl`, `JpaConfig`. `TestRecord` entity/repo/service/mapper (MapStruct)/controller in `src/test`. **Start with the ADR-005 spike test** (findById across societies). Tests per §10 | AC-4.1–4.6, BR-1–3 | 1.5 |
| T-10 | **OpenAPI + export.** `OpenApiConfig` (info, BigDecimal string schema, ProblemDetail schema with `code/requestId/fieldErrors`, actuator group, `paths-to-exclude=/api/v1/_test/**` in test). `OpenApiSpecExportIT` writes `packages/shared/api/openapi.json` with sorted keys (`springdoc.writer-with-order-by-keys=true`) and a trailing newline. `scripts/api-sync.mjs` (picks `mvnw.cmd` on win32) | AC-6.1, 6.2 | 1 |
| T-11 | **packages/shared.** `package.json` (`@hsp/shared`, exports map per folder, peer deps react + @tanstack/react-query), `gen:api` (openapi-typescript), `client.ts`, `errors.ts`, `hooks/useHealth.ts`, validation, constants, i18n, format. Vitest tests: problem → ApiError mapping (incl. field errors), network error, auth header hook, Accept-Language, formatInr table (0, 5, 99999.9, 123456.5, 10000000, -1500, "1234567.891"→reject), date/time incl. 23:59 UTC → next IST day, zod paging, i18n fallback | AC-6.2, 6.4, 6.5, 6.6, 7.6, E-7 | 1.5 |
| T-12 | **Lint, format, type-check.** Root `eslint.config.mjs` (incl. the restricted-fetch rule), `.prettierrc`, `typecheck` scripts (`tsc --noEmit` per package). One deliberate failing fixture test that proves the fetch rule fires (an ESLint `RuleTester` or a `lint` run on a fixture file in `packages/shared/test-fixtures`) | AC-7.7 | 0.5 |
| T-13 | **Web skeleton.** Per §6 web. shadcn init. Tests (Vitest + RTL + msw or a mocked client): connected, not reachable, language switch to hi changes text, missing key falls back to English | AC-7.1, 7.2, 7.4, 7.5 (web), 6.6 (imports) | 1 |
| T-14 | **Mobile skeleton.** `create-expo-app` SDK 58 template trimmed to one screen, per §6 mobile. Metro config for the monorepo (watchFolders = repo root). jest-expo tests mirroring T-13. Manual check on an Android emulator/phone and an iPhone with Expo Go; screenshots go in dev notes | AC-7.2, 7.3, 7.4, 7.5 (mobile), 6.6 | 1.5 |
| T-15 | **CI.** `ci.yml` and `dependabot.yml` per §8, README CI badge. Prove the gate: a throwaway branch with (a) a failing test and (b) an un-regenerated contract change; both runs fail with the right step named. Link both runs in dev notes | AC-8.1–8.5, 6.3, 1.3 (gitleaks) | 1 |
| T-16 | **Onboarding pass.** README end to end: prerequisites (Docker Desktop, Java 21, Node 24, pnpm 10, Android Studio or a phone with Expo Go), with PowerShell and bash variants where they differ. A timed fresh-clone run on **Windows**, recorded in dev notes. Update `FEATURE_REGISTRY.md` (all §2 items) and the migrations section of the README | AC-1.1, 1.4, 1.6, 3.4 | 0.5 |
Total ≈ 14 ideal dev-days for one developer. With agent-driven implementation this compresses, but T-14 device checks and T-16 Windows timing need a person.

## 10. Test strategy hints (for the Tester)
- **Test against the requirements, through the running system where possible.** Backend ITs use `AbstractIntegrationTest` (real Postgres 16 via Testcontainers, AC-3.3). No H2 anywhere: a dependency-check test or a grep in CI can prove it.
- **Society isolation (AC-4.5):** create records in societies A and B with `runAs`. Under A: `findAll`, paged list, `findById(B's id)`, `existsById`, a derived query (`findByName`), and a JPQL query all exclude B. With no context: list is empty and save throws `SOCIETY_CONTEXT_MISSING` (AC-4.4).
- **Audit (AC-4.1/4.2):** created/updated by `system`; update changes only the `updated_*` fields (compare before and after, with a `Clock` advanced in the test).
- **Soft delete (AC-4.3):** after delete, the row exists via native SQL with `deleted_at/by` set; it is absent from `findAll`, `findById` and the list endpoint; recreating the same name works (partial unique index).
- **Concurrency (AC-4.6):** two loads at version 0; save the first, then save the second → 409 `CONCURRENT_MODIFICATION` through the API.
- **Flyway checksum (AC-3.2):** start a context on a DB already migrated, after editing a copy of the migration in a temp location → context fails with `FlywayValidateException` mentioning the checksum.
- **Not in production (AC-5.6, AC-6.1):** `mvn package`, then list the jar: no `testsupport` classes, no `db/testmigration`. Start the jar with `prod` → `/v3/api-docs` 401 (anonymous), `/actuator/health` 200 with no components, `/api/v1/_test/records` 401.
- **Front-end:** the shared client is tested once in `packages/shared`; the apps only test rendering and states. Device-level checks (AC-7.3, 7.5) are manual with screenshots; iOS is ⚠️ if no iPhone is available (Q2).
- **CI (AC-8.x):** use the two deliberate-failure runs from T-15 as evidence; check the run time against 15 min.
- **Onboarding (AC-1.4, 1.6):** a fresh clone on Windows, following only the README, timed.

## 11. Risks & decisions (ADRs)
| # | Risk / decision | Mitigation |
|---|---|---|
| R-1 | Stack lock said Spring Boot 3.x, which has had no OSS patches since Jun 2026 | **ADR-003**: Boot 4.2.x. `CLAUDE.md` updated. Manager to note in the plan |
| R-2 | MinIO free images withdrawn (Oct 2025) | **ADR-004**: S3-compatible image picked by criteria in T-2; app code uses the S3 API only |
| R-3 | `@TenantId` may not filter load-by-id in Hibernate 7 | Spike first in T-9; documented fallback (ADR-005) |
| R-4 | Expo Go in the stores supports only the latest SDK; a new SDK can break phone testing overnight | Upgrade within weeks of each SDK release; plan EAS development builds before M2 |
| R-5 | Expo Go over plain HTTP to a LAN IP may be blocked by iOS ATS or Android cleartext rules | Expo Go allows dev HTTP today; fallback is `npx expo start --tunnel` plus an HTTPS tunnel for the API. Note it in the README |
| R-6 | iPhone 13 available (Q2), but no Mac | F-001 iOS checks run on the iPhone with Expo Go. iOS store builds for M2 need EAS cloud builds (no Mac needed) |
| R-7 | springdoc 3.x may lag Boot 4.2 by a few weeks | ADR-003 fallback to 4.1.x |
| R-8 | The team must enable branch protection on GitHub for the CI gate to block merges (BR-11) | Product owner action; listed in the handoff |
| R-9 | Hindi/Marathi month names are not localized in F-001 | Accepted. Add a backlog item when real translations start |
ADRs: ADR-002 (CI), ADR-003 (Spring Boot 4.x), ADR-004 (tooling, local services), ADR-005 (data conventions).

## 12. AC → design mapping
| AC | Task(s) | Endpoint / screen / artefact |
|---|---|---|
| AC-1.1 | T-1, T-16 | Root folders + README |
| AC-1.2 | T-2 | `compose.yaml`, `pnpm infra:up` (`up -d --wait`) |
| AC-1.3 | T-1, T-15 | `.env.example`, env-only config, gitleaks |
| AC-1.4 | T-2, T-10, T-16 | Node-based scripts, `mvnw.cmd`, `.gitattributes`, Windows run |
| AC-1.5 | T-1 | `.gitignore` |
| AC-1.6 | T-16 | Timed onboarding |
| AC-2.1 | T-3 | Backend start (`local` profile) |
| AC-2.2 | T-3, T-4 | `GET /actuator/health` |
| AC-2.3 | T-3 | `com.hsp.common` tree + `package-info` |
| AC-2.4 | T-5 | `RequestIdFilter`, `X-Request-Id` |
| AC-2.5 | T-3 | `application-<profile>.yml`, `SPRING_PROFILES_ACTIVE` |
| AC-2.6 | T-4 (all backend tasks add tests) | `mvn verify` |
| AC-3.1 | T-3, T-4 | `V1__baseline.sql`, `flyway_schema_history` IT |
| AC-3.2 | T-3, T-4 | `validate-on-migrate` + checksum test |
| AC-3.3 | T-4 | `AbstractIntegrationTest` (Testcontainers PG16) |
| AC-3.4 | T-3, T-16 | README migrations section |
| AC-3.5 | T-3, T-4 | V1 has no tables; test tables only in `db/testmigration` |
| AC-4.1 | T-9 | `AuditedEntity`, `AuditorAware` → `system` |
| AC-4.2 | T-9 | `updatable=false` created columns |
| AC-4.3 | T-9 | `HspRepositoryImpl`, `@SQLRestriction` |
| AC-4.4 | T-9 | `@PrePersist` guard + DB NOT NULL/CHECK |
| AC-4.5 | T-9 | `@TenantId` + `SocietyTenantResolver` |
| AC-4.6 | T-9, T-7 | `@Version`, 409 `CONCURRENT_MODIFICATION` |
| AC-5.1 | T-6, T-7 | `GlobalExceptionHandler`, problem+json |
| AC-5.2 | T-7 | `fieldErrors[]` |
| AC-5.3 | T-7 | 500 handler |
| AC-5.4 | T-8 | `PageResponse`, `PageQuery`, `@SortableFields` |
| AC-5.5 | T-7 | `I18nConfig`, `messages_*.properties` |
| AC-5.6 | T-7, T-8, T-9 | `/api/v1/_test/**` in `src/test` only |
| AC-6.1 | T-6, T-10 | `/v3/api-docs`, `/swagger-ui.html`; off in staging/prod |
| AC-6.2 | T-10, T-11 | `pnpm api:sync` → `packages/shared/api` |
| AC-6.3 | T-15 | CI `git diff --exit-code` step |
| AC-6.4 | T-11, T-13, T-14 | `createHspClient({ baseUrl, getAccessToken })` |
| AC-6.5 | T-11 | `ApiError` |
| AC-6.6 | T-11, T-13, T-14 | `packages/shared/{api,validation,constants,i18n,format}` + imports |
| AC-7.1 | T-13 | Web starter page |
| AC-7.2 | T-11, T-13, T-14 | `NETWORK_ERROR` → "API: not reachable" |
| AC-7.3 | T-14 | Expo starter screen on Android + iOS |
| AC-7.4 | T-11, T-13, T-14 | i18next resources + language select |
| AC-7.5 | T-11, T-13, T-14 | `test.devanagari` string; Noto fonts on web |
| AC-7.6 | T-11 | `formatInr`, `formatDate/Time` |
| AC-7.7 | T-12 | ESLint restricted-fetch rule, `format:check`, `typecheck` |
| AC-8.1 | T-15 | `backend` + `frontend` jobs |
| AC-8.2 | T-15 | Named steps |
| AC-8.3 | T-15 | Contract drift step |
| AC-8.4 | T-15 | Caches + parallel jobs; run times in dev notes |
| AC-8.5 | T-15 | No secrets in workflow; README badge |
**47 / 47 ACs mapped**, plus BR-1–BR-11 and E-1–E-9 covered in §5–§8.

## 13. Self-verification (against the BA → Architect handoff)
| Instruction | Status | Evidence |
|---|---|---|
| Write 02-design.md covering US-1..US-8 | ✅ | This file; §12 maps 47/47 ACs |
| JS monorepo tooling | ✅ | ADR-004: pnpm 10 workspaces, hoisted, Node 24 |
| OpenAPI generator + "client out of date" check | ✅ | §6 shared, T-10, §8 CI step |
| Society scoping mechanism | ✅ | ADR-005 `@TenantId` + spike/fallback |
| Soft delete mechanism | ✅ | ADR-005, §5 `HspRepositoryImpl` |
| Page numbering | ✅ | 0-based (§3) |
| i18n library web + mobile | ✅ | i18next + react-i18next (ADR-004) |
| Request-id header name | ✅ | `X-Request-Id` (§3, §5) |
| CI platform ADR | ✅ | ADR-002 (default for Q1) |
| Tester asks: test-only endpoint kept out of prod | ✅ | §7, §10 (jar inspection) |
| Tester asks: Testcontainers setup | ✅ | T-4 (Postgres only; S3 Testcontainers arrives with F-007) |
| Tester asks: proof that web and mobile use the generated client | ✅ | §6 (`useHealth` via `createHspClient`), T-12 lint rule, AC-6.6 |
| Keep business tables out | ✅ | §4 (V1 has no tables) |
| Only health (+ docs outside prod) public | ✅ | §7 |
| `createdBy = system` until F-002 | ✅ | §5 audit |
| Windows works | ✅ | §6 node-based scripts, T-16 |
| Generic opportunities section | ✅ | §2 |
| Update ARCHITECTURE.md if cross-cutting changed | ✅ | Updated the same day |
