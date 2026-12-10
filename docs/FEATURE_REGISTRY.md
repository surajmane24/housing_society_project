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
| _(planned)_ CurrentUser / SocietyScope | `com.hsp.common.security` | Current user, role and society/flat scoping helpers | F-002 |
| _(planned)_ FileStorageService | `com.hsp.common.storage` | Upload/download via S3/MinIO, signed URLs | F-007 |
| _(planned)_ ChargeService (billing engine) | `com.hsp.billing` | Any charge to a flat: maintenance, extra, penalty, amenity | F-004 |
| _(planned)_ NotificationService | `com.hsp.notification` | Push / email / in-app through one API + templates | F-010 |

## Shared front-end (`packages/shared`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| _(planned)_ API client | `packages/shared/api` | Generated from OpenAPI, auth token handling | F-001 |
| _(planned)_ Validation schemas | `packages/shared/validation` | zod schemas used by web + mobile | F-001 |

## Web (`web/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| _(planned)_ DataTable / ListPage | `web/src/components/list` | Paginated, filterable, sortable list | F-003 |
| _(planned)_ FormBuilder helpers | `web/src/components/form` | react-hook-form + zod wrappers | F-003 |

## Mobile (`mobile/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| _(planned)_ ListScreen | `mobile/src/components/list` | Infinite-scroll list with filters | F-003 |

## Database tables
| Table | Purpose | Migration | Added in |
|---|---|---|---|
| | | | |
