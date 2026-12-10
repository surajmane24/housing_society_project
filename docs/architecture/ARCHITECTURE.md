# HSP — Architecture overview
Owner: Architect agent. Keep it short and current.

## 1. High level
```
 Web (Next.js) ─┐
                ├──► REST API (Spring Boot, /api/v1) ──► PostgreSQL
 Mobile (Expo) ─┘          │        │        │
                           │        │        └──► S3/MinIO (files)
                           │        └──► FCM / Email / SMS (notifications)
                           └──► Razorpay (payments, Phase 2)
```
- **One API for all clients.** The OpenAPI spec is the contract; the TS client in `packages/shared` is generated from it.
- **Modular monolith**: one deployable Spring Boot app, packages by feature (`com.hsp.billing`, `com.hsp.complaint` …). Modules talk via services or Spring application events, never via each other's repositories.
- **Multi-tenant by `societyId`** on every table, enforced in the service layer + a Hibernate filter.

## 2. Why this front-end
- **Next.js (React + TS)** for web: strong admin-dashboard ecosystem (tables, charts, forms), SEO not needed but SSR/route handling helps; huge talent pool.
- **React Native + Expo** for Android + iOS: one codebase, same language (TypeScript) and same React skills as web, OTA updates, easy push notifications.
- Web and mobile share API client, types and validation in `packages/shared`. That is the main "generic code" win.
- Alternative considered: Flutter (one codebase for all three). Rejected because Flutter web is weaker for data-heavy admin screens and could not share code with a React web app. See ADR-001.

## 3. API conventions
- Base path `/api/v1`; resources plural (`/flats/{id}/bills`); JSON camelCase; dates ISO-8601, timezone Asia/Kolkata for business dates.
- List endpoints: `page`, `size`, `sort`, plus filters; response `{ items, page, size, totalItems }`.
- Errors: RFC 7807 `application/problem+json` with `code` field.
- Auth: `Authorization: Bearer <jwt>`; roles in token; authorization checked per endpoint with `@PreAuthorize`.
- Idempotency-Key header on payment-creating endpoints.

## 4. Cross-cutting
| Concern | Approach |
|---|---|
| Audit | `created_by/updated_by` + `audit_log` table for financial/admin actions |
| Money | BigDecimal / numeric(12,2), INR |
| Files | Private bucket, signed URLs, size/type validation |
| Jobs | Spring `@Scheduled` + ShedLock (monthly billing, reminders, late fees) |
| Notifications | `NotificationService` + templates + user preferences |
| i18n | Message keys from day one (English first) |
| Observability | Actuator health, structured JSON logs, request id |

## 5. Environments
local (Docker Compose: postgres, minio, mailhog) → dev → staging → production.
