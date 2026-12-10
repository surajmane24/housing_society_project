# Feature & Component Registry
**Check this before writing any new code** (see the `reuse-check` skill). Whoever creates a reusable piece adds it here in the same stage.

## Backend (`backend/`, package `com.hsp`)
| Component | Location | What it does / how to reuse | Added in |
|---|---|---|---|
| _(planned)_ BaseEntity | `com.hsp.common.entity` | UUID id, societyId, audit columns, soft delete | F-001 |
| _(planned)_ GlobalExceptionHandler | `com.hsp.common.error` | RFC 7807 errors | F-001 |
| _(planned)_ PageResponse / filters | `com.hsp.common.paging` | Standard pagination + filter/sort params | F-001 |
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
