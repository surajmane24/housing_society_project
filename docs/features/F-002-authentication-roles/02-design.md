# F-002 Authentication & roles: Technical design
**Author:** architect · **Date:** 2026-12-11 · **Based on:** 01-requirements.md v1.1 (8 stories, 61 ACs, Q1 to Q5 answered) · **Decisions:** ADR-006 (sessions and tokens), ADR-007 (data access guards)

## 0. Summary
- Login with a code, then a 10-minute access token and a rotating renewal token. Every request checks session, status and roles in the database, so changes apply with the next request.
- Web keeps the renewal token in a cookie that scripts cannot read; mobile keeps it in the phone's protected storage.
- One person per mobile number (`person`), one membership per society (`society_member`) with roles. Today one membership per person; the model allows more later (Q4).
- **Estimate: 25.5 developer days. Two slices are needed**, on the same branch: A "log in safely" 16.75 days, B "people" 8.75 days.
- Q6 to Q13 are not answered. The design uses the defaults.

Choices I made that differ from a first reading of the requirements:

| Point | Choice | Why |
|---|---|---|
| `GET /me` and the welcome step (US-7, AC-5.6) | Built in slice A | The first admin is "Invited" and must pass the welcome screen before AC-4.5 |
| Status screen S-9 | Needs a login; link on "My profile" | AC-2.7 allows no other page without login. DC-1 and DC-2 are done after login |
| Code entry S-2 | One field styled as six places, not six fields | Pasting and autofill work, also for screen readers |
| Search by number | People without the right to full numbers find only by the complete number or by its last 4 digits or fewer | Otherwise a committee member could find out a full number digit by digit |
| Email on person details | Not shown to others | Nothing in section 4a or S-7 allows it |
| Change of one's own number by an admin | Refused, another admin does it | BR-11, and "changing one's own number" is out of scope |

## 1. Reuse plan
Searched the registry and `backend/`, `web/`, `mobile/`, `packages/shared/`. No auth, person, society or form code exists.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Default-deny, 401/403 | `SecurityConfig`, problem handlers | Extend | Add the JWT resource server, the society filter and the public auth paths |
| Current society | `SocietyContext`, `SocietyTenantResolver` | Reuse as-is | Filled by `SocietyContextFilter` after login |
| Auditor | `JpaConfig.auditorProvider` | Extend | Person id, `operator` or `system` |
| Entities, soft delete, version | `AuditedEntity`, `BaseEntity`, `HspRepository`, `requireVersion` | Reuse as-is | |
| Errors | `ErrorCode`, `HspException`, `ProblemFactory` | Extend | New codes; optional extra properties such as `triesLeft` |
| Lists | `PageQuery`, `PageResponse`, `@SortableFields` | Extend | `toPageable(Map)` maps the API sort name to the entity path (`name` → `person.name`) |
| CORS | `CorsConfig`, `HspCorsProperties` | Extend | Credentials for auth paths only; validate the setting (SEC-6) |
| API client | `createHspClient`, `ApiError`, `useHealth` pattern | Extend | Renew once on 401; `ApiError.details` |
| Texts, dates | `createI18n`, locale files, `formatDateTime` | Reuse | New keys in `en.json` |
| Starter screen | `StarterStatus` (web, mobile) | Reuse as-is | Moves to `/status` |
| Integration tests | `AbstractIntegrationTest`, `MutableClock` | Reuse | Add login helpers |
| List and form components | None (planned for F-003) | **Create new (generic), in F-002** | People, Invite and Profile need them now; F-003 reuses them |
| Sessions, codes, people, audit log | None | Create new | See sections 4 and 5 |

## 2. Generic opportunities
| Building block | Where | Next users |
|---|---|---|
| `CurrentUser`, `Permission`, `RolePermissions` | `com.hsp.common.security` | All features. A new feature adds permissions and one line per role |
| `@PublicEndpoint` and the build rule "every endpoint has a permission" | `com.hsp.common.security`, `ArchitectureRulesTest` | All |
| `AuditLog` (the `audit_log` planned in ARCHITECTURE section 4) | `com.hsp.common.audit` | F-004 to F-007 |
| `AdvisoryLock` | `com.hsp.common.db` | Jobs in F-004, F-005 |
| `StartupSettingsGuard` | `com.hsp.common.config` | Each feature with new settings |
| `MobileNumber` (Java) and `normalizeMobile` (TS), same test data file | `com.hsp.common.contact`, `packages/shared/validation` | F-003, F-014, F-021 |
| `createSession`, `describeError` | `packages/shared/auth`, `packages/shared/api` | Both apps |
| `ListPage`, `DataTable`, `FilterBar`, `Pagination`, `FormField` set, `ConfirmDialog`, `AppShell` | `web/src/components/{list,form,layout}` | F-003 onwards |
| `ListScreen`, form fields, `AppScreen` | `mobile/src/components/{list,form,layout}` | F-003 onwards |

## 3. API contract
Base `/api/v1`. Errors are problem+json. All answers carry `Cache-Control: no-store` (Spring Security default).

### 3.1 Auth
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| POST | `/auth/otp` | Public | `{mobile}` | 202 `{maskedMobile, expiresInSeconds, resendAfterSeconds}` | 400 `VALIDATION_FAILED`, 429 `RATE_LIMITED` + `retryAfterSeconds` |
| POST | `/auth/login` | Public | `{mobile, code, client: WEB\|MOBILE}` | 200 `TokenResponse`; WEB: cookie | 400 `VALIDATION_FAILED`, 400 `OTP_INCORRECT` + `triesLeft`, 400 `OTP_NOT_VALID` |
| POST | `/auth/refresh` | Public (needs the renewal token) | WEB: cookie, empty body. MOBILE: `{refreshToken}` | 200 `TokenResponse`; WEB: new cookie | 401 `UNAUTHORIZED` (and the cookie is cleared), 403 `FORBIDDEN` (cookie with a wrong or missing `Origin`) |
| POST | `/auth/logout` | `SESSION_OWN` | none | 204, cookie cleared | 401 |
| POST | `/auth/logout-all` | `SESSION_OWN` | none | 204, cookie cleared | 401 |

`TokenResponse = {accessToken, expiresInSeconds, personId, refreshToken?}`. `refreshToken` is present only for MOBILE. The client type is fixed in the session: a cookie renews only WEB sessions, a body token only MOBILE sessions.

`OTP_NOT_VALID` covers expired, used, replaced, no tries left and never requested. Unknown numbers follow the same path as known ones.

### 3.2 My profile
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/me` | `PROFILE_OWN` | | `Me` | 401 |
| PUT | `/me` | `PROFILE_OWN` | `{name, email?, language, version}` | `Me` | 400, 409 `CONCURRENT_MODIFICATION` |
| POST | `/me/activation` | `PROFILE_OWN` | `{name, language, version}` | `Me`, status ACTIVE | 400, 409 `INVALID_STATE` (not invited) |

`Me = {memberId, personId, name, mobile, email, language, society:{id,name}, flatLabel, roles[], permissions[], status, webAppUrl, version}`. There is no id in the path, so nobody can ask for another person (AC-7.6). Other fields in the body are ignored (AC-7.4).

### 3.3 People
`id` is the member id. A person of another society gives 404.

| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/people` | `PEOPLE_VIEW` | `search, role, status, page, size, sort=name\|flatLabel\|invitedAt` (default `name,asc`) | page of `PersonListItem` | 400 |
| GET | `/people/{id}` | `PEOPLE_VIEW` | | `PersonDetails` | 404 |
| POST | `/people` | `PEOPLE_INVITE` | `{name, mobile, roles[], flatLabel?}` | 201 `PersonDetails` + `Location` | 400, 409 `MOBILE_IN_USE` (name in the text, `existingPersonId`), 409 `MOBILE_NOT_AVAILABLE` (E-4, neutral) |
| PUT | `/people/{id}` | `PEOPLE_EDIT` | `{name, roles[], flatLabel?, version}` | `PersonDetails` | 400, 404, 409 `OWN_ACCESS`, `LAST_ADMIN`, `CONCURRENT_MODIFICATION` |
| PUT | `/people/{id}/mobile` | `PEOPLE_EDIT` | `{mobile, version}` | `PersonDetails` | as POST, 409 `OWN_ACCESS` |
| POST | `/people/{id}/deactivate` | `PEOPLE_DEACTIVATE` | `{version}` | `PersonDetails` | 409 `OWN_ACCESS`, `LAST_ADMIN`, `INVALID_STATE` |
| POST | `/people/{id}/reactivate` | `PEOPLE_DEACTIVATE` | `{version}` | `PersonDetails` | 409 `INVALID_STATE` |
| POST | `/people/{id}/invite/renew` | `PEOPLE_INVITE` | `{version}` | `PersonDetails` | 409 `INVALID_STATE` |
| POST | `/people/{id}/invite/cancel` | `PEOPLE_INVITE` | `{version}` | 204 | 409 `INVALID_STATE` |

- `PersonListItem = {id, name, maskedMobile, flatLabel, roles[], status, invitedAt, invitedByName}`
- `PersonDetails` adds `mobile` (null without `PEOPLE_VIEW_MOBILE`), `inviteValidUntil, firstLoginAt, lastLoginAt, self, version`.
- `status` = `INVITED | INVITE_EXPIRED | ACTIVE | DEACTIVATED`. `INVITE_EXPIRED` is calculated, not stored.

### 3.4 Validation
| Field | Rule |
|---|---|
| mobile | After removing spaces, `-`, and a leading `+91`, `91` (12 digits) or `0` (11 digits): `[6-9][0-9]{9}`. Stored and sent as `+919876543210`. Shown as `+91 ******3210` |
| code | 6 digits |
| name | Trimmed, 2 to 100 characters |
| email | Empty or valid, up to 254 |
| roles | 1 or more of `SOCIETY_ADMIN, TREASURER, COMMITTEE_MEMBER, OWNER, TENANT, FAMILY_MEMBER`. Other values do not exist in the type, so they give 400 (AC-5.3) |
| flatLabel | Trimmed, 1 to 30; required when roles contain `OWNER`, `TENANT` or `FAMILY_MEMBER` |

New `ErrorCode`s: `OTP_INCORRECT` 400, `OTP_NOT_VALID` 400, `RATE_LIMITED` 429, `MOBILE_IN_USE`, `MOBILE_NOT_AVAILABLE`, `OWN_ACCESS`, `LAST_ADMIN`, `INVALID_STATE` 409. Texts in `messages.properties`; Hindi and Marathi fall back (Q9).

## 4. Data model
"Std" is the standard column block of V1 (id, audit columns, soft delete, version).

| Table | Columns | Constraints and indexes |
|---|---|---|
| `society` (platform-level, Std) | `name varchar(150) NOT NULL` | F-003 adds the rest |
| `person` (platform-level, Std) | `name varchar(100)`, `mobile varchar(16)`, `email varchar(254) NULL`, `language varchar(5) DEFAULT 'en'` | UNIQUE `(mobile) WHERE deleted_at IS NULL` |
| `society_member` (society table, Std) | `person_id uuid`, `roles varchar(32)[]`, `flat_label varchar(30) NULL`, `status varchar(20)`, `invited_by uuid NULL` (person; null = set-up), `invited_at`, `invite_expires_at`, `activated_at NULL`, `first_login_at NULL`, `last_login_at NULL` | FK `society_id → society`, `person_id → person`, `invited_by → person`. CHECK roles not empty and only known values; CHECK status. UNIQUE `(person_id) WHERE deleted_at IS NULL` (**drop this index** when several societies are allowed). INDEX `(society_id, status)` |
| `login_code` (technical) | `id, mobile_hash char(64), address_hash char(64), code_hash char(64), deliverable boolean, attempts smallint DEFAULT 0, created_at, expires_at, used_at NULL` | INDEX `(mobile_hash, created_at DESC)`, `(address_hash, created_at)` |
| `login_session` (technical) | `id, person_id, member_id, society_id, client varchar(10), created_at, last_used_at, expires_at, ended_at NULL, end_reason varchar(30) NULL` | FKs; INDEX `(person_id) WHERE ended_at IS NULL` |
| `refresh_token` (technical) | `id, session_id, token_hash char(64), created_at, used_at NULL` | FK to session with ON DELETE CASCADE; UNIQUE `(token_hash)` |
| `audit_log` (append-only) | `id, occurred_at, society_id NULL, action varchar(50), actor varchar(64), target_type varchar(40) NULL, target_id uuid NULL, request_id varchar(64) NULL, detail jsonb NULL` | INDEX `(society_id, occurred_at DESC)`, `(target_id)` |

Migrations: `V2__society_person_member.sql`, `V3__login_code_session.sql`, `V4__audit_log.sql`. From now on every society table has a foreign key on `society_id`.

- `mobile_hash` and `address_hash` are HMAC-SHA256 with `HSP_AUTH_HASH_KEY`, so numbers of strangers are not stored. `code_hash` is an HMAC over row id and code. IPv6 addresses are cut to /64 first.
- **Roles array:** tested with Hibernate 7 and PostgreSQL 16. Map it as `Set<String>` with `@JdbcTypeCode(SqlTypes.ARRAY)` and `columnDefinition = "varchar(32)[]"`, and expose `Set<Role>` through methods. With an enum element type, `array_contains(m.roles, :role)` fails (`varchar[] @> smallint[]`). An optional parameter needs `cast(:role as String)`.
- **Retention:** `login_code` 48 hours, ended or expired sessions 30 days.

## 5. Backend components

### 5.1 Packages
| Package | Classes |
|---|---|
| `common.config` | `StartupSettingsGuard` (`EnvironmentPostProcessor`, registered in `META-INF/spring.factories`) |
| `common.security` | `CurrentUser` (record: personId, memberId, societyId, sessionId, permissions; static `require()`), `HspAuthentication`, `OperatorAuthentication`, `Role`, `Permission`, `RolePermissions`, `@PublicEndpoint`, `PublicApi` (the three POST paths), `SocietyContextFilter`, `AccessTokenAuthenticator` (interface, implemented in `auth`) |
| `common.audit` | `AuditLog.record(action, societyId, target, detail)`, `AuditAction` |
| `common.db` | `AdvisoryLock.lock(key)` (`pg_advisory_xact_lock`, needs a transaction) |
| `common.contact` | `MobileNumber` (`parse`, `e164()`, `masked()`; `toString()` is masked), `@ValidMobile` |
| `society` | `Society`, `SocietyRepository`, `SocietyStore` (one insert with a given id), `SocietyService` |
| `people` | `Person`, `Member`, repositories, `AccessDirectory`, `PeopleQueryService`, `PeopleCommandService`, `ProfileService`, `PeopleController`, `MeController`, DTOs, mapper |
| `auth` | `LoginCodeService`, `LoginCodeStore`, `LoginCodeSender`, `MailCatcherLoginCodeSender`, `LoginCodeSenderGuard`, `SessionService`, `SessionStore`, `SessionAuthenticator`, `RefreshCookie`, `AuthController`, `AuthCleanupJob`, `HspAuthProperties` |
| `setup` | `SetupCommand`, `ChangeMobileCommand`, `FirstSetupService` |

`people` publishes `AccessEnded(personId, reason)`; `auth` listens in the same transaction and ends the sessions. So `people` does not depend on `auth`.

### 5.2 Request path after login
1. Resource server filter checks signature (HS256 only), issuer and expiry. The timestamp check uses the Spring `Clock` with zero skew.
2. `SessionAuthenticator` loads the session by `sid` (not ended, `expires_at` in the future), then `AccessDirectory.loadAccess(memberId)`: person, member and society not deleted, status ACTIVE, or INVITED with a valid invite. Anything else is 401.
3. Permissions: union over all roles from `RolePermissions`. An INVITED person gets only `PROFILE_OWN` and `SESSION_OWN` until the welcome step.
4. `SocietyContextFilter` sets the society and restores the previous value in `finally`.
5. `@PreAuthorize("hasAuthority('…')")` on each endpoint.

`AccessDirectory` has two reads, `findByMobile` and `loadAccess`, the only ones that work across societies, and one write, `recordLogin` (the login times).

### 5.3 Codes
**Request**, one transaction:
1. Advisory locks on the number, then on the address (always in this order).
2. Count rows of this number (60 s, 60 min, 24 h) and this address (60 min). Over a limit: 429. `retryAfterSeconds` is the longest wait of all limits that are hit. Refused requests are not stored.
3. Store a row for **every** valid number. `deliverable` is true only if the person may log in. The code comes from `SecureRandom`.
4. After commit and on another thread, send the code if `deliverable`. So the answer time does not depend on it. A failure is logged without number and code (E-1).

**Check**, one transaction:
1. Lock the newest row of the number (`FOR UPDATE`). None, used, expired or 5 attempts: `OTP_NOT_VALID`.
2. Compare in constant time. Success needs a match, `deliverable`, **and** a person who may log in now. Otherwise add 1 to `attempts` and answer `OTP_INCORRECT` with `triesLeft`.
3. On success: set `used_at`, create the session and the first renewal token, write `first_login_at` and `last_login_at`.
4. The method **returns** a result. The controller throws the error after the commit; an exception inside would undo the attempt counter.

### 5.4 Renewal and logout
- Lock the session row, then look at the token: unknown → 401. Unused → mark used, issue a new one. Used up to 30 s ago → issue another new one. Used earlier → end the session (`REUSED`), commit, then 401.
- Each renewal sets `last_used_at` and checks the idle limit (web 7 days, mobile 30 days) and the 90-day limit. The cookie's `Max-Age` is the shorter of the two.
- "Without use" is therefore measured from the last renewal, up to 10 minutes before the last click.

### 5.5 People rules
- Every change runs in this order: lock the `society` row (`PESSIMISTIC_WRITE`), **then** load the member, check that the acting admin is still an active admin, `requireVersion`, rules, change, `audit_log`.
- The lock solves AC-6.5: of two admins who deactivate each other, the second finds itself deactivated and gets 403. `LAST_ADMIN` is the second check: after the change at least one ACTIVE `SOCIETY_ADMIN` remains.
- `version` in the API is the member's version. A change of name, number, email or language touches only `person`, so force the member version with `PESSIMISTIC_FORCE_INCREMENT` and `flush` before mapping the answer. Tested: with `OPTIMISTIC_FORCE_INCREMENT` the answer would hold an old version.
- `first_login_at` and `last_login_at` are written by direct SQL without a version change and mapped as `insertable = false, updatable = false`. Otherwise a login would break an open edit form, or an edit would undo the login time.
- Cancel an invite: soft-delete member and person, so the number is free again.
- Duplicate number: look up first for the good message; the unique index catches the race (409 `CONFLICT`).
- Number search: see section 0. Escape `%` and `_`.

### 5.6 Set-up by the operator
- `java -jar hsp-backend.jar setup` reads `HSP_SETUP_SOCIETY_NAME`, `HSP_SETUP_ADMIN_NAME` and `HSP_SETUP_ADMIN_MOBILE`. Locally: `pnpm setup:first-society` asks for the three values and starts it, so nobody fights with quotes on Windows.
- `main` recognises the first argument, starts with `server.port=-1` (tested: no port is opened), runs the command and exits. Exit code 0 for "created" and "already set up", 2 for invalid input.
- "Already set up" = a society exists, checked under an advisory lock. Inputs are validated with the normal validators first.
- All in one transaction inside `SocietyContext.runAs(newId)`. `SocietyStore` inserts the society with that id by direct SQL first, because Hibernate fixes the society when the transaction starts.
- `change-mobile` (`HSP_SETUP_OLD_MOBILE`, `HSP_SETUP_NEW_MOBILE`) covers E-6 with the same service as the admin function. Both are recorded with actor `operator`.

### 5.7 Settings (`hsp.auth.*`, each with an environment variable)
| Setting | Default | Strict mode |
|---|---|---|
| `code-ttl` 5m, `code-max-tries` 5, `resend-after` 60s, `codes-per-number-hour` 5, `codes-per-number-day` 10, `codes-per-address-hour` 30 | BR-5, BR-6 | Must be positive |
| `access-ttl` 10m, `reuse-window` 30s, `idle-web` 7d, `idle-mobile` 30d, `session-max` 90d, `invite-ttl` 30d | BR-8, BR-12 | Must be positive; `access-ttl` at most 15m |
| `jwt-secret` (`HSP_JWT_SECRET`), `hash-key` (`HSP_AUTH_HASH_KEY`) | None; `local` and `test` have a marked local value | Required in `dev` and strict: 32 bytes or more, not the local value, not equal |
| `cookie-secure` | `true`; `local` and `test`: `false` | Must be `true` |
| `code-delivery` | None; `local`, `test`, `dev`: `mail-catcher` | `mail-catcher` refused |
| `hsp.web-app-url` (`HSP_WEB_APP_URL`) | `local`: `http://localhost:3000` | Required, `https://` |
| `hsp.cors.allowed-origins` | as today | Not empty, no `*`, no `${`, `https://` only (SEC-6) |

- Strict = the active profiles contain none of `local`, `test`, `dev`. `local` or `test` together with `staging` or `prod` is refused. The guard reports all problems in one message.
- Remove `spring.profiles.default: local` from `application.yml`. Set `<profiles><profile>local</profile></profiles>` for the `run` goal of `spring-boot-maven-plugin`, so the README command stays the same.
- `LoginCodeSenderGuard`: in strict mode there must be a `LoginCodeSender` with `deliversToRealPhones() == true`. F-002 has none, so staging and production **do not start** until the SMS work is done. This is AC-8.3 as written. The production tests use a recording sender that exists only in `src/test`.

## 6. Front-end (web + mobile)

### 6.1 Shared (`packages/shared`)
| Part | Content |
|---|---|
| `auth/session.ts` | `createSession({client, refreshTokenStore?, lock?, onSignedOut})`. States `starting, signedIn, signedOut, unreachable`. Access token in memory, one renewal at a time, renews 30 s before expiry |
| `api/client.ts` | New option `session`. On 401 for a request **that carried a token**: renew once, send the cloned request again. `credentials: 'include'` only for auth paths on web. No `Authorization` header on public auth calls |
| `api/hooks` | `useRequestCode, useLogin, useLogout, useLogoutAll, useMe, useUpdateMe, useActivate, usePeople, usePerson, useInvite, useUpdatePerson, useChangeMobile, usePersonAction` |
| `api/errors.ts` | `ApiError.details`; `describeError(error, t)`: translation key `errors.<CODE>`, then the server text |
| `validation` | `mobileSchema, codeSchema, inviteSchema, personSchema, profileSchema`. Call `z.config({ jitless: true })` once, see traps |
| `auth/returnPath.ts` | `safeReturnPath(next)`: accepts only a path that starts with one `/`; no `//`, no `\` |
| `auth/inviteText.ts` | Text from a translation key, society name and `webAppUrl` |

**When renewal fails:** 401 → signed out. No network or 5xx → stay signed in and show the error with "Try again" (E-2).

### 6.2 Web (`web/`)
| Route | Screen | Notes |
|---|---|---|
| `/login` | S-1, S-2 | `?next=`; goes home when already signed in (E-9) |
| `/welcome` | S-3 | Every other page leads here while the status is INVITED |
| `/` | S-4 | Menu from one list `{labelKey, path, permission}` |
| `/people`, `/people/invite`, `/people/[id]` | S-5, S-6, S-7 | Slice B |
| `/profile` | S-8 | Slice A: view, log out, log out everywhere. Slice B: edit |
| `/status` | S-9 | `StarterStatus` |

- Route group `(app)` with `RequireSession`, `RequirePermission` ("You do not have access") and `AppShell`.
- **Session start:** on page load call `/auth/refresh`. Show a neutral loading state, no flash of the login page.
- **Two tabs:** renewal runs inside `navigator.locks.request('hsp-refresh', …)`. If the browser has no Web Locks, the 30 s window covers it.
- **Logout:** call the API, then broadcast on `BroadcastChannel('hsp-auth')`, clear the query cache and `location.replace('/login')`. On `pageshow` with `persisted`, reload. If the API is not reachable, stay signed in and say so, because the cookie cannot be removed by the page.
- **Another person logs in in a second tab:** if `personId` of a renewal differs from the current one, reload the page.
- Search text stays out of the page address, because it can be a mobile number.
- **Headers (SEC-7):** `web/src/proxy.ts` (Next 16 name for middleware) sets a nonce CSP: `default-src 'self'; script-src 'self' 'nonce-…' 'strict-dynamic'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' <API origin>; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'`. Development adds `'unsafe-eval'` and `ws:`. `next.config.ts`: `poweredByHeader: false`, `nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `X-Frame-Options: DENY`.
- The root layout must call `await connection()`. Tested: without it the pages are static and get no nonce, so scripts are blocked; with it all 11 script tags have one. `'unsafe-inline'` is for styles only, because Radix sets inline styles.
- New packages: `react-hook-form`, `@hookform/resolvers`, shadcn `button, input, label, table, dialog, alert-dialog, checkbox, dropdown-menu`.

### 6.3 Mobile (`mobile/`)
- Same screens with expo-router: `(auth)/login`, `(app)/{index, welcome, profile, status, people/index, people/invite, people/[id]}`. Guard with `Stack.Protected`.
- `expo-secure-store` and `expo-clipboard`, both in the SDK 58 list for Expo Go (`~58.0.4`). Install with `npx expo install`. Use `WHEN_UNLOCKED_THIS_DEVICE_ONLY`.
- **Save the new renewal token before using the new access token.** Delete it on logout.
- Code field: `textContentType="oneTimeCode"`, `autoComplete="sms-otp"`, number pad. `KeyboardAvoidingView` on forms.
- Language choice: saved profile language after login, device language before.

### 6.4 Language
Login screen choice, then after login `me.language` wins on both apps (AC-7.3). The welcome step saves the language chosen there.

## 7. Security design
| Endpoint / data | Who | Scoping rule |
|---|---|---|
| `/auth/otp`, `/auth/login`, `/auth/refresh`, health | Public (BR-14) | Limits of BR-6; `Origin` check for the cookie |
| `/auth/logout*`, `/me*` | Every logged-in person | Session, person and member come from the token, never from the request |
| `/people` read | Society Admin, Treasurer, Committee member | `@TenantId` on `Member`; full number only with `PEOPLE_VIEW_MOBILE` |
| `/people` write | Society Admin | Same, plus the rules in 5.5 |
| Set-up | Operator with access to the server | No endpoint |

| Role | Permissions |
|---|---|
| All six | `PROFILE_OWN, SESSION_OWN` |
| Committee member | + `PEOPLE_VIEW` |
| Treasurer | + `PEOPLE_VIEW, PEOPLE_VIEW_MOBILE` |
| Society Admin | + `PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, PEOPLE_INVITE, PEOPLE_EDIT, PEOPLE_DEACTIVATE` |

- **Build rules (ArchUnit, production classes):** every handler method has `@PreAuthorize` or `@PublicEndpoint` (AC-3.6); direct SQL only in the approved list (AC-3.7); `@SQLRestriction` on every entity (AC-6.8); `PersonRepository` only in `people.service`. Each rule has a small bad example in `src/test` that proves it fails. A test compares `@PublicEndpoint` with `PublicApi`.
- **Caller address:** `request.getRemoteAddr()` only. `X-Forwarded-For` is not trusted. A trusted proxy is set up at the first deployment, together with B-004; without it all users would share one address behind a proxy.
- **Logs:** value types mask themselves in `toString()`. The request log has no query string, so a searched number is not in it. No code, token or full number in `audit_log`.

**Accepted risks:**

| Risk | Size | Why accepted |
|---|---|---|
| E-10: someone uses up the 10 codes a day of another number | That person cannot start a new login for up to 24 hours | Existing sessions work (mobile 30 days). Needs the number; 30 requests per address and hour. Review with the SMS work |
| Guessing | At most 10 codes × 5 tries a day per number: 0.005 % | Limits cannot be lower without hurting real users |
| Many people behind one address (mobile operators share addresses) | More than 30 codes an hour are refused | Setting can be raised without new code |

## 8. Jobs / notifications / integrations
| What | Design |
|---|---|
| Clean-up | `AuthCleanupJob`, daily 03:30 Asia/Kolkata, deletes by the retention times in section 4. Safe to run twice, so no ShedLock yet. Off in tests |
| Code delivery | `LoginCodeSender.send(MobileNumber, code)`. F-002: mail to `<number>@otp.hsp.local` on Mailpit, text from section 7 of the requirements, English only. SMS later adds one class |
| Invite | No message by the system (Q6) |
| Audit events | `SETUP, INVITE, INVITE_RENEWED, INVITE_CANCELLED, ACTIVATED, ROLES_CHANGED, PERSON_CHANGED, DEACTIVATED, REACTIVATED, MOBILE_CHANGED, LOGIN, LOGIN_FAILED, LOGOUT, LOGOUT_ALL, SESSION_REUSED`. A failed login of an unknown number is stored with the masked number only |

## 9. Task breakdown for developer
One commit per task. **Slice A** is T-1 to T-12, **slice B** is T-13 to T-19.

| Task | Description | Satisfies | Est. (days) |
|---|---|---|---|
| T-1 | **B-003 hardening.** First `git merge origin/housing_society_1`, `git add --renormalize backend/mvnw.cmd`, commit (M-8). Then: gitleaks over the full history with a pinned binary (SEC-4, M-7); `pnpm audit --audit-level high` and a Maven dependency scan (SEC-5); compose ports on `127.0.0.1` (SEC-8); pin actions by SHA, images by version, Maven `distributionSha256Sum` for the merged version (SEC-9); BUG-1. SEC-6 is in T-2 | B-003 | 1.5 |
| T-2 | **Guard rails before the first table.** No default profile, `local` for `spring-boot:run`, `StartupSettingsGuard`, CORS validation, ArchUnit rules with bad examples, registry warning on direct SQL | AC-8.2, 8.3 (settings), 3.6, 3.7, 6.8 (rule), BR-1, BR-2 | 1.0 |
| T-3 | V2, `Society`, `Person`, `Member`, `Role`, `Permission`, `RolePermissions`, `MobileNumber` with the shared test data file. Update `HealthAndFlywayIT`, which expects only V1 | AC-1.3, 3.3, BR-4 | 1.0 |
| T-4 | V3 (session part), V4, `AuditLog`, `CurrentUser`, JWT, `SessionAuthenticator`, `SocietyContextFilter`, auditor, CORS with credentials on auth paths, test login helpers | AC-2.7, 3.5, 3.8, BR-9, BR-13, BR-14 | 2.0 |
| T-5 | `/auth/otp`, `/auth/login`, limits, mail catcher sender, sender guard, clean-up job | AC-1.1 to 1.9, 8.3 to 8.5, BR-5 to BR-7 | 2.0 |
| T-6 | `/auth/refresh`, `/auth/logout`, `/auth/logout-all`, cookie and `Origin` check | AC-2.1 to 2.6, 2.8, BR-8 | 1.25 |
| T-7 | `setup` and `change-mobile` commands, `pnpm setup:first-society` | AC-4.1 to 4.4, E-6 | 0.75 |
| T-8 | `GET /me`, `POST /me/activation` | AC-1.2, 5.6, 7.1, 7.6 | 0.5 |
| T-9 | Shared: session, client renewal, hooks, schemas, errors, return path. `pnpm api:sync` | AC-2.2, 2.3, 1.3, 8.8 | 1.5 |
| T-10 | Web: headers, form kit, shell, login, welcome, home, profile (view, log out), status | US-1, US-2, AC-3.2, 5.6, 8.1 | 2.5 |
| T-11 | Mobile: secure store, navigation, the same screens | US-1, US-2, AC-3.2, 5.6, 8.7 | 2.0 |
| T-12 | CI: `next build`, `expo export` for Android and iOS. Playwright set-up with a login helper that reads Mailpit. README: set-up step, first login | AC-8.5 to 8.7, 8.9 (prepared) | 0.75 |
| T-13 | People read: list, search, filters, details | AC-6.1, 3.4 | 1.0 |
| T-14 | People write: invite, renew, cancel, edit, number, deactivate, reactivate. Permission matrix test | AC-5.1 to 5.5, 5.7, 5.8, 6.2 to 6.8, 3.1, BR-10 to BR-12 | 2.0 |
| T-15 | `PUT /me` | AC-7.2, 7.4, 7.5 | 0.25 |
| T-16 | Shared: people and profile hooks, schemas, invite text | AC-5.5, 8.8 | 0.5 |
| T-17 | Web: `ListPage` kit, People, Invite, Details, profile edit | US-5, US-6, US-7, AC-4.5 | 2.5 |
| T-18 | Mobile: `ListScreen` kit, the same screens | US-5, US-6, US-7, AC-8.7 | 2.0 |
| T-19 | Registry, `03-dev-notes.md`, README check, all tests | AC-8.8, 8.9 (prepared) | 0.5 |
| | **Slice A 16.75 + slice B 8.75** | | **25.5** |

**Proposal for the slices:** developer A → tester A → security tester A → developer B → tester B → security tester B → one Manager sign-off. Login code gets its security check before more is built on it. The Manager decides. T-1 starts the same way in every case.

**Traps:**
1. **Throwing inside the code-check transaction** undoes the attempt counter and the failed-login record. Same for ending a session on token reuse.
2. **Direct SQL ignores `@SQLRestriction`.** `AccessDirectory` must check `deleted_at` on person, member **and** society.
3. **Pass the time from `Clock`** into SQL; no `now()`. Otherwise `MutableClock` tests do not work.
4. **`new SocietyContextFilter()` inside `SecurityConfig`.** As a `@Component`, Spring Boot would register it a second time outside the security chain. It must leave the context alone when nobody is logged in, or the `X-Test-Society` tests break.
5. **A bad `Authorization` header gives 401 also on public paths.** Never send one to `/auth/otp`, `/auth/login` or `/auth/refresh`.
6. **CORS:** register `/api/v1/auth/**` before `/**`; the first match wins. `credentialedCorsIsNotAllowed` must stay green.
7. **zod tries `new Function`** once, which the browser reports as a CSP error (AC-8.1). `jitless` prevents it.
8. **All integration tests share one database and `127.0.0.1`.** Use a random address and number per test, or the limit of 30 is reached.
9. **`mailpit` ports** are bound to `127.0.0.1` after T-1. Good: codes cannot be read from the Wi-Fi.
10. `docker compose up` re-creates the local containers after T-1. Data stays in the volumes. Do not run `down -v`.
11. Do not stop processes on ports 3000 and 8080 that you did not start.

## 10. Test strategy hints
| Level | Must cover |
|---|---|
| Unit | `MobileNumber` and `normalizeMobile` against the same file; `RolePermissions`; `StartupSettingsGuard` (each refusal); `safeReturnPath`; `createSession` (one renewal for parallel calls, 401 against network error) |
| Integration | Every endpoint. Same answers for unknown, deactivated, expired and cancelled numbers (compare whole bodies and headers, 5 wrong tries, limits). Parallel: same code twice, two renewals, two admins. Time limits with `MutableClock`. One matrix test over section 4a. Society B for each `/people` endpoint. Role change and deactivation with a still valid access token |
| Logs | Capture the log in a full login: no code, token or full number (AC-8.4) |
| Web | React tests per screen. Playwright on the production build: login, two tabs, logout and Back button, console free of CSP errors, screenshots at 1280 and 390 px into `screenshots/` |
| Mobile | jest-expo per screen with a mocked secure store; check that nothing is written to other storage; `expo export` |
| Security | Response times of known and unknown numbers; token reuse; cookie flags; `Origin` checks; set-up not reachable; jar without a profile |

- Wait 31 seconds or move the clock before testing AC-2.6. Within 30 seconds reuse is allowed on purpose.
- AC-8.3: no strict profile starts in F-002, so test production behaviour with the stand-in sender in `src/test`.
- **DC-1 to DC-6 are deferred, never passed.** AC-8.9 stays "open, not tested" until someone has a clean machine (Q12).

## 11. Risks & decisions (ADRs)
| Item | Where |
|---|---|
| Sessions, tokens, cookie, reuse window | ADR-006 |
| Direct SQL list, technical tables, RLS before F-004, safe start | ADR-007 |
| Staging and production cannot start before the SMS work. Needs a plan item and the DLT registration | Manager, product owner |
| RLS needs a plan item (about 2 days) as entry condition of F-004 | Manager |
| 25.5 days is almost twice F-001. Leaving People and Invite out of mobile (Q13) would save about 1.5 days | Product owner |
| Mobile is not tried on a phone. Most likely problems: keyboard, secure store, network address | Q7; 10-minute iPhone check recommended after slice A |
| Playwright does not run in CI yet | Tester; plan for F-003 |

**Checked by a spike (deleted afterwards):** roles array, version behaviour, JWT expiry with a test clock, start without profile, `server.port=-1`, CSP nonce with Next 16.5.1. **Not checked:** two tabs with Web Locks in a browser, secure store in Expo Go, the security chain with the JWT converter.

## 12. AC → design mapping
| AC | Task(s) | Endpoint / screen |
|---|---|---|
| 1.1, 1.2 | T-5, 8, 10, 11 | `/auth/otp`, `/auth/login`, `/me`; S-1, S-2, S-4 |
| 1.3 | T-3, 9 | `MobileNumber`, `mobileSchema`; S-1 |
| 1.4, 1.5, 1.6, 1.8, 1.9 | T-5, 10, 11 | `/auth/otp`, `/auth/login`; S-1, S-2 |
| 1.7 | T-5, 10, 11 | `/auth/otp`; S-2 countdown |
| 2.1, 2.2 | T-6, 9, 10, 11 | `/auth/refresh` |
| 2.3 | T-9, 10, 11 | S-1 with `next` |
| 2.4, 2.5 | T-6, 10, 11 | `/auth/logout`, `/auth/logout-all`; S-8 |
| 2.6 | T-6 | `/auth/refresh` |
| 2.7 | T-4, 10, 11 | All endpoints; `RequireSession`, `Stack.Protected` |
| 2.8 | T-6, 10, 11 | Cookie; secure store |
| 3.1 | T-14 | Matrix test over all endpoints |
| 3.2 | T-10, 11 | S-4, `RequirePermission` |
| 3.3 | T-3, 4 | `RolePermissions` |
| 3.4 | T-13, 14 | `/people/**` |
| 3.5 | T-4, 14 | `SessionAuthenticator` |
| 3.6, 3.7 | T-2 | Build rules |
| 3.8 | T-4 | Auditor |
| 4.1, 4.2, 4.3, 4.4 | T-7 | `setup` command |
| 4.5 | T-7, 10, 11, 17, 18 | S-4. Complete in slice B, when the People screen exists |
| 5.1, 5.2, 5.3, 5.4 | T-14, 16, 17, 18 | `POST /people`; S-6 |
| 5.5 | T-16, 17, 18 | S-6 copy button |
| 5.6 | T-8, 10, 11 | `/me/activation`; S-3 |
| 5.7, 5.8 | T-5, 14, 17, 18 | `/invite/renew`, `/invite/cancel`; S-7 |
| 6.1 | T-13, 17, 18 | `GET /people`; S-5 |
| 6.2 | T-14, 17, 18 | `PUT /people/{id}`; S-7 |
| 6.3, 6.4, 6.5 | T-14, 17, 18 | `/deactivate`, `/reactivate`; S-7 |
| 6.6 | T-14, 17, 18 | `PUT /people/{id}/mobile`; S-7 |
| 6.7 | T-14, 17, 18 | `version` on every change |
| 6.8 | T-2, 4, 5 | Build rule, `AccessDirectory` |
| 7.1, 7.6 | T-8, 10, 11 | `GET /me`; S-8 |
| 7.2, 7.4, 7.5 | T-15, 17, 18 | `PUT /me`; S-8 |
| 7.3 | T-9, 10, 11 | `me.language` |
| 8.1 | T-10 | `proxy.ts`, `next.config.ts` |
| 8.2, 8.3 | T-2, 5 | `StartupSettingsGuard`, `LoginCodeSenderGuard` |
| 8.4 | T-3, 5, 6 | Masking types |
| 8.5 | T-5 | Mailpit |
| 8.6 | T-12, then Tester | Playwright |
| 8.7 | T-11, 12, 18 | CI |
| 8.8 | T-9, 16, 19 | `en.json` |
| 8.9 | T-12, 19 prepare | README. Timed run open (Q12) |
| DC-1 to DC-6 | None in F-002 | Deferred |

BR-1 T-2, 13; BR-2 T-2; BR-3 T-5; BR-4 T-3; BR-5 to 7 T-5; BR-8, 9 T-4, 6; BR-10 to 12 T-14; BR-13 T-4 and every change; BR-14 T-2, 4.

## 13. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Q1 to Q5 recorded | ✅ | Requirements section 10 |
| 61 of 61 ACs have a task and an endpoint, screen or rule | ✅ | Section 12. AC-8.6 and 8.9 also need a person |
| SEC-1, SEC-2, SEC-11, SEC-7 | ✅ designed | ADR-007, T-2; section 6.2, T-10 |
| B-003 with M-8 first | ✅ | T-1 |
| Estimate and slices | ✅ | Sections 0 and 9 |
| DC-1 to DC-6 not passed | ✅ | Section 10 |

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md`. Next: `developer`, slice A (T-1 to T-12).
