# Feature & Component Registry
**Check this before writing any new code** (see the `reuse-check` skill). Whoever creates a reusable piece adds it here in the same stage.

## Backend (`backend/`, package `com.hsp`)
| Component | Location | What it does / how to reuse | Added in |
|---|---|---|---|
| BaseEntity / AuditedEntity | `com.hsp.common.entity` | Extend `BaseEntity` for every society table (id, societyId, audit, soft delete, version; `requireVersion` for client updates). `AuditedEntity` is for platform-level tables only. Add `@SQLRestriction("deleted_at IS NULL")` | F-001 |
| HspRepository | `com.hsp.common.entity` | Extend for every repository: all `delete*` methods are soft deletes. Derived `deleteBy…` and delete queries are forbidden | F-001 |
| SocietyContext | `com.hsp.common.tenancy` | Current society. `runAs(id, …)` for jobs and tests, outside a transaction; `runAsPlatform` to read across societies | F-001 |
| Reference CRUD (test only) | `src/test/java/com/hsp/testrecord` | Copy its shape (controller, service, repository, mapper, DTOs) for a new feature | F-001 |
| GlobalExceptionHandler, HspException, ErrorCode | `com.hsp.common.error` | RFC 7807 errors. Throw `NotFoundException`, `ConflictException`, `ForbiddenException` or `HspException(code, …)` | F-001 |
| PageQuery / PageResponse / @SortableFields | `com.hsp.common.paging` | Standard pagination + sort params, rejected (not clamped) when out of range | F-001 |
| RequestIdFilter, CorsConfig | `com.hsp.common.web` | `X-Request-Id` in/out, MDC `requestId` on every log line. CORS allow-list from `HSP_CORS_ALLOWED_ORIGINS` | F-001 |
| SecurityConfig, HspSecurityProperties, problem handlers | `com.hsp.common.security` | Default-deny; public paths per profile in `hsp.security.public-paths`; 401/403 as problem+json. F-002 extends, never replaces | F-001 |
| MoneyJacksonConfig, OpenApiConfig | `com.hsp.common.json` | BigDecimal is a JSON string and an OpenAPI `string/decimal`; `Problem`, `FieldError`, `Health` schemas | F-001 |
| BusinessTime | `com.hsp.common.time` | Clock bean (UTC) and `ASIA_KOLKATA` zone | F-001 |
| I18nConfig + messages(_hi,_mr).properties | `com.hsp.common.i18n` | Accept-Language en/hi/mr, UTF-8 message bundles for errors | F-001 |
| AbstractIntegrationTest, MutableClock, ArchitectureRulesTest | `src/test/java/com/hsp/common/testsupport`, `com.hsp` | Base class for every integration test (Testcontainers PostgreSQL 16); ArchUnit rules for entities, repositories, money, deletes | F-001 |
| OpenApiSpecExportIT | `src/test/java/com/hsp/common/json` | Writes `packages/shared/api/openapi.json` (run by `pnpm api:sync`) | F-001 |
| _(planned)_ CurrentUser, Permission, RolePermissions, @PublicEndpoint | `com.hsp.common.security` | Current user and permissions; one permission rule per endpoint | F-002 |
| _(planned)_ AuditLog | `com.hsp.common.audit` | Append-only record of admin and financial actions | F-002 |
| _(planned)_ MobileNumber, AdvisoryLock, StartupSettingsGuard | `com.hsp.common.{contact,db,config}` | Number in one format with masking; database lock by key; settings check at start | F-002 |
| _(planned)_ FileStorageService | `com.hsp.common.storage` | Upload/download via S3/MinIO, signed URLs | F-007 |
| _(planned)_ ChargeService (billing engine) | `com.hsp.billing` | Any charge to a flat: maintenance, extra, penalty, amenity | F-004 |
| _(planned)_ NotificationService | `com.hsp.notification` | Push / email / in-app through one API + templates | F-010 |

## Shared front-end (`packages/shared`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| createHspClient, ApiError, useHealth | `packages/shared/api` | The only API client (openapi-fetch + generated `schema.d.ts`). Problem+json and network failures become `ApiError`. `useHealth` is the pattern for every query hook. Regenerate with `pnpm api:sync` | F-001 |
| pageQuerySchema (zod) | `packages/shared/validation` | Same paging rules as the backend. Add zod schemas for forms here | F-001 |
| PAGE_SIZE_*, BUSINESS_TIME_ZONE, SUPPORTED_LANGUAGES, REQUEST_ID_HEADER | `packages/shared/constants` | Shared constants | F-001 |
| createI18n, LANGUAGES, locales/*.json | `packages/shared/i18n` | i18next setup, English fallback, one list of languages. New language = JSON file + one entry | F-001 |
| formatInr, formatDate, formatTime, formatDateTime | `packages/shared/format` | ₹1,23,456.50 from a decimal string; dates in IST (10-Dec-2026, 12:30 PM) | F-001 |
| _(planned)_ createSession, describeError, mobile / invite / profile schemas | `packages/shared/{auth,api,validation}` | Login session with renewal for both apps, error texts, form rules | F-002 |
| ESLint rule "no direct network access" | `eslint.config.mjs` | Web, mobile and shared (except api/) cannot use fetch, axios, ky, openapi-fetch | F-001 |

## Web (`web/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| shadcn card, badge, select; `cn()` | `web/src/components/ui`, `web/src/lib/utils.ts` | Base UI pieces; add more with shadcn | F-001 |
| Providers, useHspClient | `web/src/app/providers.tsx` | Query client, i18n, API client for every page | F-001 |
| _(planned)_ DataTable / ListPage | `web/src/components/list` | Paginated, filterable, sortable list | F-002 (moved from F-003) |
| _(planned)_ FormField set, ConfirmDialog, AppShell | `web/src/components/{form,layout}` | react-hook-form + zod wrappers, page frame with menu | F-002 (moved from F-003) |

## Mobile (`mobile/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| Providers, useHspClient, resolveApiBaseUrl | `mobile/src/providers.tsx`, `mobile/src/config` | Same three providers as web; API address works on a real phone, emulator and tunnel | F-001 |
| _(planned)_ ListScreen, form fields, AppScreen | `mobile/src/components/{list,form,layout}` | Infinite-scroll list with filters, form fields, screen frame | F-002 (moved from F-003) |

## Database tables
| Table | Purpose | Migration | Added in |
|---|---|---|---|
| | | | |
