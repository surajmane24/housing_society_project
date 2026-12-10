# F-001 Project setup: Requirements
**Author:** business-analyst · **Date:** 2026-12-10 · **Version:** 1.1 (wording of AC-7.1, AC-7.3, AC-7.6, E-6 aligned with answers Q2, Q7, Q8; no scope change)

## 1. Goal & business value
Give the team (people and agents) one repository, one local environment and one set of shared building blocks, so that every later feature (F-002 onwards) is built the same way, reuses the same base code, and is checked automatically on every change.
Business value: faster and cheaper feature delivery, fewer inconsistencies between web and mobile, and a platform ready for Indian languages (English first, Hindi/Marathi later) and for many societies.

## 2. Roles affected
This is a foundation feature. No society role (Admin, Treasurer, Resident…) sees anything new. The "users" are:
| Actor | Interest |
|---|---|
| Developer (person or Developer agent) | Clone, start, build and test everything with documented commands |
| Front-end developer (web + mobile) | One API client, one error shape, one list shape, one translation mechanism |
| Tester / Security Tester agents | Repeatable environment, real PostgreSQL in tests, no secrets in code |
| CI pipeline | Builds and tests all four parts on every change |
| Product owner | Sees a running starter page on web, Android and iOS as proof the foundation works |

## 3. User stories & acceptance criteria

### US-1 Monorepo and one-command local environment
As a developer I want one repository with a fixed layout and a local environment I can start with one command so that everyone works on the same setup.
- **AC-1.1** Given a fresh clone, When I list the root folder, Then `backend/`, `web/`, `mobile/`, `packages/shared/` and `docs/` exist, and a root `README.md` explains how to start each part.
- **AC-1.2** Given Docker is running, When I run the one start command documented in the README, Then PostgreSQL 16, MinIO and a local mail catcher start and report healthy within 2 minutes.
- **AC-1.3** Given the repository, When I search all tracked files, Then no real passwords, keys or tokens are present; every setting comes from environment variables, and a committed `.env.example` lists each variable with a safe local default.
- **AC-1.4** Given a developer on Windows (the product owner's machine), macOS or Linux, When they follow the README, Then the setup works (no step requires one specific OS, or every step has a Windows variant).
- **AC-1.5** Given a build has run, When I check `git status`, Then build outputs, dependency folders, `.env` files and IDE files are ignored.
- **AC-1.6** Given a new developer with the prerequisites installed (Docker, Java 21, Node LTS), When they follow the README from start to finish, Then backend, web and mobile are running in under 30 minutes.

### US-2 Backend skeleton
As a developer I want a running Spring Boot application with a fixed package structure so that each feature is added the same way.
- **AC-2.1** Given the local environment is up, When I run the documented Maven start command, Then the backend (Java 21, Spring Boot 3.x) starts, connects to PostgreSQL and logs no errors.
- **AC-2.2** Given the backend is running, When I call the health endpoint without a token, Then it answers 200 with status UP, including the database check. This is the only business-free public endpoint (plus API docs outside production, see AC-6.1).
- **AC-2.3** Given the source code, When I look at the packages, Then there is `com.hsp.common` and the documented convention `com.hsp.<feature>` with `controller / service / repository / dto / entity / mapper`.
- **AC-2.4** Given any request, When it is logged, Then every log line for that request carries one request id, the response returns that id in a header, and an id sent by the client is reused.
- **AC-2.5** Given the environments local, test, dev, staging and production, When I set one environment variable, Then the matching configuration profile is used.
- **AC-2.6** Given the backend code, When I run `mvn verify`, Then unit and integration tests run and pass.

### US-3 Database migrations
As a developer I want every database change to go through versioned migrations so that every environment has exactly the same schema.
- **AC-3.1** Given an empty database, When the backend starts, Then Flyway applies all migrations in order and records them in its history table.
- **AC-3.2** Given a migration that was already applied has been edited, When the backend starts, Then startup fails with a clear checksum error.
- **AC-3.3** Given the integration tests, When they run (locally or in CI), Then they use a real PostgreSQL 16 started by Testcontainers, not an in-memory database.
- **AC-3.4** Given the migrations folder, When I read the README, Then the naming rule `V<n>__<description>.sql` and the rule "never edit an applied migration" are documented.
- **AC-3.5** Given F-001 is finished, When I list the database tables, Then no business tables exist (no society, flat, user or bill tables); only what the common base needs.

### US-4 Common base for every record
As a developer I want every business record to get its id, society, audit fields and soft delete automatically so that no feature re-implements them.
- **AC-4.1** Given a test record type built on the common base, When I save a new record, Then it gets a UUID id, created and updated timestamps, and created-by / updated-by set to the logged-in user or to `system` when nobody is logged in (login arrives in F-002).
- **AC-4.2** Given a saved record, When I update it, Then updated-at and updated-by change and created-at and created-by do not.
- **AC-4.3** Given a saved record, When I delete it through the standard delete path, Then it stays in the database marked as deleted (with when and by whom) and no longer appears in standard queries or lists.
- **AC-4.4** Given a record without a society id, When I save it, Then saving is refused with a clear error (unless the design marks that record type as platform-level).
- **AC-4.5** Given records of society A and society B, When standard queries run in the context of society A, Then they never return society B records (proven by a test that sets the society context explicitly; F-002 will fill it from the login).
- **AC-4.6** Given two people edit the same record at the same time, When the second one saves, Then the save is rejected with a conflict error (HTTP 409) instead of silently overwriting the first change. *(Q6 answered 2026-12-10: confirmed.)*

### US-5 One error format and one list format
As a front-end developer I want every API error and every list response to have the same shape so that web and mobile handle them with one piece of code.
- **AC-5.1** Given any failing request (validation, not found, forbidden, conflict, unexpected), When the response comes back, Then it is `application/problem+json` with `type`, `title`, `status`, `detail`, `instance` and a stable machine-readable `code`.
- **AC-5.2** Given validation fails on several fields, When the response comes back, Then it lists each field with its message key and its message.
- **AC-5.3** Given an unexpected server error, When the response comes back, Then it is 500 with a generic message and the request id, and contains no stack trace, SQL or class names.
- **AC-5.4** Given a list endpoint, When I call it with `page`, `size` and `sort`, Then the response is `{ items, page, size, totalItems }`; default size is 20, maximum is 100, and a larger size or an unknown sort field returns a 400 validation error.
- **AC-5.5** Given an error message, When the request carries `Accept-Language: hi` or `mr` and that translation exists, Then the message is in that language; otherwise English. Adding a language needs only a new message file, no code change.
- **AC-5.6** Given F-001 has no business endpoints, When the Tester checks AC-5.1 to AC-5.5, Then automated tests prove them (through a test-only endpoint that is not available in production).

### US-6 API contract and shared client
As a front-end developer I want a TypeScript client generated from the backend's API contract so that web and mobile never write API calls by hand and never drift from the backend.
- **AC-6.1** Given the backend runs locally or in dev, When I open the documented URL, Then I get the OpenAPI 3 spec and an interactive API page; in production both are switched off or require login.
- **AC-6.2** Given the spec, When I run one documented command, Then a typed TypeScript client is generated into `packages/shared/api`.
- **AC-6.3** Given a backend change alters the API contract, When CI runs and the committed client was not regenerated, Then CI fails with a message saying to regenerate it.
- **AC-6.4** Given the shared client, When web or mobile uses it, Then the API base URL is set per environment and there is a hook to add the `Authorization: Bearer` header (used from F-002).
- **AC-6.5** Given the API returns a problem+json error, When the shared client receives it, Then it gives the screen one typed error object (code, message, field errors).
- **AC-6.6** Given `packages/shared`, When I look inside, Then `api/`, `validation/` (zod), `constants/`, `i18n/` and `format/` exist, each with at least one example and a passing test, and both web and mobile import from it (no copied code).

### US-7 Web and mobile skeletons, ready for Indian languages
As the product owner I want a starter screen on web, Android and iOS that talks to the backend so that I can see the foundation works on every platform.
- **AC-7.1** Given the local environment, When I run the documented command in `web/`, Then the Next.js app (TypeScript, Tailwind, shadcn/ui, TanStack Query) opens on localhost and shows the app name "HSP" and "API: connected", fetched through the shared client.
- **AC-7.2** Given the backend is stopped, When I open the web or mobile starter screen, Then it shows "API: not reachable" and does not crash or show a blank page.
- **AC-7.3** Given the Expo app, When I start it, Then it runs on an Android emulator or phone and on iOS through Expo Go on the product owner's iPhone 13 (Q2: no Mac), showing the same status through the shared client.
- **AC-7.4** Given the starter screens, When I look at the code, Then every visible text comes from a translation key; the English file is complete; adding a Hindi or Marathi file and switching language changes the text with no code change; a missing key falls back to English.
- **AC-7.5** Given a Devanagari test string (Hindi and Marathi), When it is shown on web, Android and iOS, Then it renders correctly (no boxes or broken characters).
- **AC-7.6** Given the shared format helpers, When an amount or date is formatted, Then amounts use rupees with Indian grouping (`₹1,23,456.00`) and dates use the Asia/Kolkata time zone in the format `10-Dec-2026` (Q7); unit tests cover both.
- **AC-7.7** Given web, mobile and shared code, When I run the documented lint, format-check and type-check commands, Then they pass, and a lint rule blocks direct `fetch` / HTTP calls outside `packages/shared/api`.

### US-8 Continuous integration
As the team I want every change built and tested automatically so that broken code is caught before it is merged.
- **AC-8.1** Given a push or pull request, When CI runs, Then it builds and tests all four parts: backend (`mvn verify` including Testcontainers tests), shared, web and mobile (lint, type-check, unit tests; no store build).
- **AC-8.2** Given any step fails, When I open the CI run, Then the run is marked failed and shows which part failed.
- **AC-8.3** Given the contract check of AC-6.3, When it fails, Then the CI run fails.
- **AC-8.4** Given a normal change, When CI runs, Then it completes in under 15 minutes.
- **AC-8.5** Given the CI configuration, When I read it, Then it needs no production secrets, and the README shows the current CI status.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Every business record belongs to exactly one society (`societyId`); data of one society is never visible in another society's context. |
| BR-2 | Records are never physically deleted through the normal path; they are soft-deleted and keep who/when. |
| BR-3 | Every record keeps who created it and who last changed it, and when. Before login exists (F-002) the actor is `system`. |
| BR-4 | Money is always exact (no floating point), currency INR, shown as `₹` with Indian digit grouping (lakh / crore). |
| BR-5 | Business dates use the Asia/Kolkata time zone. |
| BR-6 | English is the default language. Every user-facing text (screens and API error messages) uses a translation key so Hindi and Marathi can be added without code changes. |
| BR-7 | Every endpoint requires login unless the design explicitly marks it public. In F-001 only the health endpoint is public (API docs too, outside production). |
| BR-8 | No secret is ever stored in the repository. |
| BR-9 | The database changes only through migrations; an applied migration is never edited. |
| BR-10 | Web and mobile call the API only through `packages/shared/api`. |
| BR-11 | A change that breaks the build or any test must not be merged (CI is the gate). |

## 5. Data (business view)
F-001 has no business data. It defines the fields every later record gets, and two standard response shapes.

**Common fields on every business record**
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| id | Yes | UUID, system-generated | Never reused |
| societyId | Yes | UUID | Exceptions only for platform-level records, named in the design |
| createdAt / updatedAt | Yes | Timestamp, system-set | Shown to users in Asia/Kolkata time |
| createdBy / updatedBy | Yes | User id or `system` | System-set |
| deleted, deletedAt, deletedBy | — | System-set on soft delete | Hidden from standard queries |
| version | Yes | System-set | Only if Q6 is answered "reject the second save" |

**Error response:** type, title, status, detail, instance, code, requestId, fieldErrors[] (field, messageKey, message).
**List response:** items[], page (starts at 0 or 1, Architect decides and documents), size (default 20, max 100), totalItems.

## 6. Screens & flows
- **Web (admin + resident, same app for now):** one starter page — app name (translated), "API: connected / not reachable", app version. No login, no menu.
- **Web (resident):** same page; separate resident area starts in F-002.
- **Mobile (Android + iOS):** one starter screen with the same three items.
```
+--------------------------------+
|  <App name>                    |
|  API: ● connected              |
|  Version 0.1.0                 |
+--------------------------------+
```

## 7. Notifications
None. Notifications are F-010. The local mail catcher runs only so later features can test email locally.

## 8. Edge cases & errors
| # | Case | Expected |
|---|---|---|
| E-1 | Docker not running or a port already in use | The start command fails with a readable message naming the service/port; README has a troubleshooting section. |
| E-2 | Database unreachable at backend start | Backend exits with a clear error (or health shows DOWN); no half-started state. |
| E-3 | Backend down while web/mobile run | Starter screen shows "not reachable" (AC-7.2). |
| E-4 | Developer edits an applied migration | Startup fails (AC-3.2). |
| E-5 | Generated client out of date | CI fails (AC-6.3). |
| E-6 | Developer on Windows without a Mac | iOS is checked through Expo Go on the product owner's iPhone 13 (Q2). iOS store builds need EAS cloud builds later (M2). |
| E-7 | Translation key missing in hi/mr | English text shown, warning logged in development. |
| E-8 | Client sends page size 1000 | 400 validation error (AC-5.4). |
| E-9 | `.env` accidentally added | Ignored by git (AC-1.5); Security Tester checks history. |

## 9. Out of scope
- Login, OTP, JWT, roles and permissions (F-002). F-001 only leaves a hook for the token.
- Society, wing, flat, owner, tenant, family records (F-003).
- Notifications of any kind (F-010); file upload service (planned with F-007). MinIO only runs locally.
- Deployment to any server, domains, app-store or Play-store builds.
- Hindi and Marathi translations themselves (only the mechanism and one test string).
- Real UI design / design system beyond the starter screen.
- Redis, Razorpay, SMS/WhatsApp.
- Background jobs (ShedLock) and the `audit_log` table for financial actions, unless the Architect decides the common base needs them now.

## 10. Open questions (for product owner)
| # | Question | Proposed default if no answer | Answer |
|---|---|---|---|
| Q1 | Where is the code hosted and which CI should we use? | GitHub + GitHub Actions | Product owner, 2026-12-10: GitHub (GitHub Actions per ADR-002) |
| Q2 | Developers work on Windows. Does anyone have an iPhone (for Expo Go) or a Mac (for the iOS simulator)? | iPhone with Expo Go; Mac/EAS cloud builds needed only from M2 | Product owner, 2026-12-10: yes, an iPhone 13 (Expo Go). No Mac |
| Q3 | Minimum supported versions: Android, iOS, browsers? | Android 8+, iOS 15+, last 2 versions of Chrome, Edge, Safari, Firefox | Product owner, 2026-12-10: default accepted (for now) |
| Q4 | Should CI block merges below a test-coverage level? | Report coverage only in F-001; set a gate later | Product owner, 2026-12-10: default accepted (for now) |
| Q5 | Should CI also deploy to a dev server? | No; build and test only in F-001 | Product owner, 2026-12-10: default accepted (for now) |
| Q6 | When two committee members edit the same record at the same time, should the second save be rejected ("someone changed this, please reload") or should the last save win? | Reject the second save (safer for money records) | Product owner, 2026-12-10: agreed, reject the second save |
| Q7 | Date format on screens? | `10-Dec-2026`; time as `12:30 PM` | Product owner, 2026-12-10: default accepted (for now) |
| Q8 | App display name (starter screen, app icon later)? | "HSP" until branding is decided | Product owner, 2026-12-10: default accepted (for now) |

## 11. Reuse notes
Reuse-check result: the registry lists only *planned* items and the repository has no code yet (no `backend/`, `web/`, `mobile/`, `packages/` folders; git has no commits). Nothing to reuse; F-001 **creates** the base pieces everyone else reuses.
| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Base fields for every record | Registry: BaseEntity (planned, F-001) | Create new (generic) | Used by every feature |
| Standard error response | Registry: GlobalExceptionHandler (planned, F-001) | Create new (generic) | One shape for web + mobile |
| Standard list response | Registry: PageResponse / filters (planned, F-001) | Create new (generic) | Reused by every list (F-003 ListPage, ListScreen) |
| API client | Registry: API client (planned, F-001) | Create new (generated) | Single source: OpenAPI |
| Validation schemas | Registry: validation (planned, F-001) | Create new (generic) | Shared by web + mobile |
| Translations, ₹/date formatting | Not in registry | Create new (generic) `packages/shared/i18n`, `packages/shared/format` | Every screen needs them; Developer must add them to the registry |
| Request id + logging | Not in registry | Create new (generic) in `com.hsp.common` | Cross-cutting; add to registry |

## 12. Traceability (request → stories)
Request = F-001 "Key scope" in `docs/PROJECT_PLAN.md` plus the Manager's handoff of 2026-12-10.
| Request point | Covered by |
|---|---|
| Monorepo backend / web / mobile / packages/shared | US-1 (AC-1.1, 1.5, 1.6) |
| Spring Boot skeleton | US-2 |
| `com.hsp.common`: BaseEntity (UUID, societyId, audit, soft delete) | US-4 |
| `com.hsp.common`: RFC 7807 errors, pagination | US-5 |
| Flyway | US-3 |
| PostgreSQL 16 + MinIO via Docker Compose | US-1 (AC-1.2), US-3 (AC-3.3) |
| Next.js and Expo skeletons using `packages/shared` | US-7, US-6 (AC-6.6) |
| OpenAPI → generated TS client | US-6 |
| CI: build + tests for all four parts | US-8 |
| i18n groundwork (B-002), English first | US-7 (AC-7.4, 7.5, 7.6), US-5 (AC-5.5), BR-6 |
| No secrets in code (golden rule 8) | US-1 (AC-1.3), BR-8 |
| CI platform undecided | Q1 |

## 13. Self-verification (against the Manager's handoff)
| Instruction | Status | Evidence |
|---|---|---|
| Write 01-requirements.md from the template | ✅ | This file, sections 1–12 follow the template |
| Cover each F-001 key-scope point | ✅ | Section 12, 10/10 points mapped |
| Users = developers / CI / team; every AC checkable | ✅ | Section 2; each AC names a command, file, endpoint or screen |
| i18n groundwork (B-002) | ✅ | AC-5.5, AC-7.4–7.6, BR-6 |
| Run reuse-check (registry expected empty) | ✅ | Section 11 |
| Auth, society entities, notifications out of scope | ✅ | Section 9 |
| ≤ 8 stories | ✅ | 8 stories, 47 ACs |
| CI platform as open question | ✅ | Q1 |
