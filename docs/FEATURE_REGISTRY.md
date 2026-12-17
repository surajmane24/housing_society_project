# Feature & Component Registry
**Check this before writing any new code** (see the `reuse-check` skill). Whoever creates a reusable piece adds it here in the same stage.

## Backend (`backend/`, package `com.hsp`)
| Component | Location | What it does / how to reuse | Added in |
|---|---|---|---|
| BaseEntity / AuditedEntity | `com.hsp.common.entity` | Extend `BaseEntity` for every society table (id, societyId, audit, soft delete, version; `requireVersion` for client updates). `AuditedEntity` is for platform-level tables only. Add `@SQLRestriction("deleted_at IS NULL")` | F-001 |
| HspRepository | `com.hsp.common.entity` | Extend for every repository: all `delete*` methods are soft deletes. Derived `deleteBy…` and delete queries are forbidden. `forceIncrementVersion(entity)` raises the version of a row whose own columns did not change (used when only the Person changes) | F-001, F-002 slice B |
| SocietyContext | `com.hsp.common.tenancy` | Current society. `runAs(id, …)` for jobs and tests, outside a transaction; `runAsPlatform` to read across societies | F-001 |
| Reference CRUD (test only) | `src/test/java/com/hsp/testrecord` | Copy its shape (controller, service, repository, mapper, DTOs) for a new feature | F-001 |
| GlobalExceptionHandler, HspException, ErrorCode | `com.hsp.common.error` | RFC 7807 errors. Throw `NotFoundException`, `ConflictException`, `ForbiddenException` or `HspException(code, …)` | F-001 |
| PageQuery / PageResponse / @SortableFields | `com.hsp.common.paging` | Standard pagination + sort params, rejected (not clamped) when out of range. `toPageable(paths, defaultSort, tieBreaker)` maps the public sort names to entity paths; `@PagingParameters` documents page, size and sort in OpenAPI | F-001, F-002 slice B |
| `PageQuery.toPageableByPaths` | `com.hsp.common.paging` | One API sort name stands for several entity paths (flat `label` = `wing.code`, `number`), the direction applies to all | F-003 T-15 |
| MobileSearch | `com.hsp.common.contact` | The one rule for searching by mobile number: without the right only the last 4 digits (`%dddd`), with it the exact number or pieces (SEC-26, BUG-4). Use it in every search that takes a number | F-003 T-2 |
| IndianState, IndianPhone, @ValidIndianPhone | `com.hsp.common.contact` | The 36 state and union territory codes (same list as V9 and `INDIAN_STATES` in shared); phone with area code or `+91` to the stored form `+91…` | F-003 T-13 |
| @SafeText, TextRules | `com.hsp.common.text` | Bean Validation for every free text a person types: no control, format or separator characters; `startsWithLetterOrDigit = true` for names (BR-15, O-S1). Same rules in `packages/shared/validation/text.ts` with a shared fixture | F-003 T-9 |
| ConstraintErrors | `com.hsp.common.error` | Maps a database constraint name to an error code and field (`ux_person_mobile`, `ux_wing_code`, `ux_flat_number`). Add a row for every new unique index. The log keeps only the constraint name (SEC-28) | F-003 T-5 |
| BusinessTime.today(clock) | `com.hsp.common.time` | Today in IST for business dates (a date typed by a person must not be in the future) | F-003 T-13 |
| CallerCheck.requireStillAllowed | `com.hsp.people.service` | After the society lock: re-reads the member, must be ACTIVE and still hold the permission. Every write of another feature calls it, because a feature may not use the people repositories | F-003 T-13 |
| SocietyProfileService, SocietyController | `com.hsp.society` | `GET`/`PUT /api/v1/society`; the only class besides `SocietyService` that uses `SocietyRepository` (guard rail G-F3-1) | F-003 T-13 |
| WingService, FlatCommandService, FlatQueryService, FlatUsage | `com.hsp.flat` | Wings and flats: lock, caller check, version, flush, audit. `FlatUsage` answers occupancy and history, so that the households (slice B) fill in the real values without a change of shape | F-003 T-14, T-15 |
| AbstractPermissionMatrixIT | `com.hsp.common.testsupport` | Base of every permission matrix test: six roles, role unions, no login, invited admin. A feature adds its actions (`FlatPermissionMatrixIT`) | F-003 T-12 |
| TestImages | `com.hsp.common.testsupport` | The one place of the PostgreSQL image name for tests; a test checks that `compose.yaml` and CI use the same | F-003 T-10 |
| RequestIdFilter, CorsConfig | `com.hsp.common.web` | `X-Request-Id` in/out, MDC `requestId` on every log line. CORS allow-list from `HSP_CORS_ALLOWED_ORIGINS` | F-001 |
| SecurityConfig, HspSecurityProperties, problem handlers | `com.hsp.common.security` | Default-deny; public paths per profile in `hsp.security.public-paths`; 401/403 as problem+json. F-002 extends, never replaces | F-001 |
| MoneyJacksonConfig, OpenApiConfig | `com.hsp.common.json` | BigDecimal is a JSON string and an OpenAPI `string/decimal`; `Problem`, `FieldError`, `Health` schemas | F-001 |
| BusinessTime | `com.hsp.common.time` | Clock bean (UTC) and `ASIA_KOLKATA` zone | F-001 |
| I18nConfig + messages(_hi,_mr).properties | `com.hsp.common.i18n` | Accept-Language en/hi/mr, UTF-8 message bundles for errors | F-001 |
| AbstractIntegrationTest, MutableClock, ArchitectureRulesTest | `src/test/java/com/hsp/common/testsupport`, `com.hsp` | Base class for every integration test (Testcontainers PostgreSQL 16); ArchUnit rules for entities, repositories, money, deletes | F-001 |
| OpenApiSpecExportIT | `src/test/java/com/hsp/common/json` | Writes `packages/shared/api/openapi.json` (run by `pnpm api:sync`) | F-001 |
| CurrentUser, Permission, Role, RolePermissions, @PublicEndpoint + PublicApi | `com.hsp.common.security` | Who is asking and what they may do. A new feature adds permissions and one line per role in `RolePermissions`; every handler has `@PreAuthorize` or `@PublicEndpoint` (build rule). `SessionAuthenticator` (in `auth`) checks session, status and roles in the database on every request | F-002 |
| AuditLog, AuditAction | `com.hsp.common.audit` | Append-only `audit_log` (V4): `AuditLog.record(action, societyId, target, detail)`. No codes, tokens or full numbers in `detail` | F-002 |
| MobileNumber, @ValidMobile | `com.hsp.common.contact` | One format (`+919876543210`), masked `toString()`; same test data file as the TS `normalizeMobile` | F-002 |
| AdvisoryLock | `com.hsp.common.db` | Database lock by key inside a transaction (code requests, first set-up) | F-002 |
| StartupSettingsGuard | `com.hsp.common.config` | Refuses weak settings at start in strict profiles. A feature with new settings adds its checks here | F-002 |
| Society, Person, Member, AccessDirectory | `com.hsp.society`, `com.hsp.people` | Person (one per number), membership with roles per society, the only cross-society reads (`findByMobile`, `loadAccess`). `MeController`: `GET /me`, `POST /me/activation` | F-002 |
| Login codes, sessions, refresh tokens | `com.hsp.auth` | `/auth/otp`, `/auth/login`, `/auth/refresh`, `/auth/logout[-all]`; `LoginCodeSender` is the one place to add SMS later (`MailCatcherLoginCodeSender` for local) | F-002 |
| Set-up commands | `com.hsp.setup` | `setup` and `change-mobile` run by the operator (`pnpm setup:first-society`); no endpoint | F-002 |
| Wrong-code limit, `LoginCodeStore.login_failure`, `WrongCodeWatch` | `com.hsp.auth.store`, `com.hsp.auth.service` | BR-6 (fix round): `hsp.auth.wrong-codes-per-address-hour/-day` (20/60) count wrong codes per address (keyed hash); `LoginCodeService.login` takes the address lock after the code-row lock and refuses everything over the limit with `TOO_MANY_WRONG_CODES`. `WrongCodeWatch` writes one WARN line an hour from `wrong-codes-warn-day` (100) wrong codes in the system. Reuse the pattern (store + lock + `waitFor`) for any limit per address | F-002 fix round |
| `codeRequestId` | `OtpResponse`, `LoginRequest`, `LoginCodeStore.lockByIdAndMobile` | A login code belongs to its request: the id (the `login_code` row id) selects the code, so a newer code never cancels it. Never log it | F-002 fix round |
| Renewal reuse limit | `SessionService`, `refresh_token.uses`, `hsp.auth.reuse-max-uses` | At most 10 uses of one renewal token in the window; use 11 gives 429 `RATE_LIMITED` and the session lives; `SESSION_RENEWED_AGAIN` is recorded | F-002 fix round |
| GuardRails (build rules) | `src/test/java/com/hsp/GuardRails.java`, `GuardRailBadExamplesTest`, `GuardRailGoodExamplesTest`, `com.hsp.badexamples`, `com.hsp.goodexamples`, `ResourceRules` | 15 ArchUnit rules (SEC-24 added: merged `@Query`, normalised query text, criteria and `StatementInspector` checks, query files and settings; SEC-22 round: annotations read nested, in containers and composed; query texts incl. `@NamedQuery`, functions, supertypes, rewriter; repository domain type by `ResolvableType`; servlets and old controllers) with the allowed lists of ADR-007 (direct SQL, entity manager, `SocietyContext` calls, platform entities and repositories, `Person`, `@Query` roots, `@SQLRestriction`, `@PreAuthorize`, functional endpoints). Each rule has bad examples that must fail; a new allowed class goes into the list and into the feature design | F-002 fix round |
| TestLogin, AuthApi, RecordingLoginCodeSender | `src/test/java/com/hsp/common/testsupport` | Log a test user in (token for a person with given roles) in integration tests | F-002 |
| `AuthApi` remembers the last `codeRequestId` per number | `src/test/java/com/hsp/common/testsupport` | `api.login(mobile, code, client)` uses the id of the last code request and a new random address; `api.login(..., address)` and `loginWithId(...)` for attacks. Integration tests must not share one address for wrong codes (limit of 20 an hour) | F-002 fix round |
| _(planned)_ FileStorageService | `com.hsp.common.storage` | Upload/download via S3/MinIO, signed URLs | F-007 |
| _(planned)_ ChargeService (billing engine) | `com.hsp.billing` | Any charge to a flat: maintenance, extra, penalty, amenity | F-004 |
| _(planned)_ NotificationService | `com.hsp.notification` | Push / email / in-app through one API + templates | F-010 |
| `ResidentAccessService` | `com.hsp.people.service` | The ONLY writer of `society_member.roles` and `status` for residents (ADR-009): `grant`, `endOfLink` (BR-11: nobody loses access while another link or a committee role remains), `unlinkedResidents`, `requireUnlinked`. Called inside the link transaction, after `saveAndFlush`, with the society lock held. Guard rail G-F3-2 | F-003 T-19 |
| `ResidenceLookup` (`FlatResidenceLookup`) | `com.hsp.people` (interface), `com.hsp.flat.service` | Lets the people module read a person's flats without a `Person` or `Flat` import across modules: `residencesOf`, `flatLabelsOf` | F-003 T-19, T-24 |
| `LinkCommandService` | `com.hsp.flat.service` | Every change of `flat_link` and `tenancy`: add owner, transfer, tenancy, co-tenant, family, end, make primary, correct dates, remove by mistake, end preview. Society lock first. Guard rail G-F3-3: nobody else writes the two repositories | F-003 T-19 to T-23 |
| `LinkQueryService`, `LinkProposalService`, `MyFlatService` | `com.hsp.flat.service` | Households and history of a flat, row facts for the flat list (occupancy, primary owner, tenant, agreement expired); US-10 proposals and all-or-nothing confirm; "My flat" for residents and the family rules (D-1) | F-003 T-22 to T-25 |
| `FlatApi` | `src/test/java/com/hsp/flat/testsupport` | Test helper: create wing and flat, add owner or tenant or family through the API | F-003 T-20 |
| `SpreadsheetReader`, `SpreadsheetWriter`, `SheetSpec`, `SpreadsheetException` | `com.hsp.common.spreadsheet` | The ONLY code that uses Apache POI (guard rail G-F3-4). Reader: password, `.xls` renamed, zip bomb, XXE, formula cells flagged and never evaluated, merged cells, hidden rows, numbers as text, dates both ways. Writer: streaming, every text a string cell, quote prefix for a leading `=`, `+`, `-`, `@`, tab, CR in every column | F-003 T-29 |
| `FlatSheets`, `FlatImportValidator`, `FlatImportService`, `FlatExportService`, `FlatImportController` | `com.hsp.flat` | Sheets and headers of the import/export file, the check of every row (rules of requirement 5.5), the all-or-nothing import (try-lock per society, file hash), the error file, and the export with the filters of the flat list, masked numbers and an `EXPORT` audit row. Exported file imports again (AC-12.3) | F-003 T-30 to T-32 |

## Shared front-end (`packages/shared`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| createHspClient, ApiError, useHealth | `packages/shared/api` | The only API client (openapi-fetch + generated `schema.d.ts`). Problem+json and network failures become `ApiError`. `useHealth` is the pattern for every query hook. Regenerate with `pnpm api:sync` | F-001 |
| pageQuerySchema (zod) | `packages/shared/validation` | Same paging rules as the backend. Add zod schemas for forms here | F-001 |
| PAGE_SIZE_*, BUSINESS_TIME_ZONE, SUPPORTED_LANGUAGES, REQUEST_ID_HEADER | `packages/shared/constants` | Shared constants | F-001 |
| createI18n, LANGUAGES, locales/*.json | `packages/shared/i18n` | i18next setup, English fallback, one list of languages. New language = JSON file + one entry | F-001 |
| formatInr, formatDate, formatTime, formatDateTime | `packages/shared/format` | ₹1,23,456.50 from a decimal string; dates in IST (10-Dec-2026, 12:30 PM) | F-001 |
| createSession, useLoginFlow, useCountdown, safeReturnPath, MENU / visibleMenu / hasPermission, buildInviteText | `packages/shared/auth`, `api/hooks/auth.ts` | Login session with renewal (memory token, one renewal at a time, Web Locks hook, secure store hook), the state of the login screens, resend countdown, safe `?next=`, the one menu list with permissions | F-002 |
| `waitAmount`, `formatWait` | `packages/shared/format/wait.ts` | The one formatter for waiting times (seconds in steps of 5, minutes, "about N hours", always rounded up). `describeError` gives it to every message as `{{wait}}` (`RATE_LIMITED`, `TOO_MANY_WRONG_CODES`) | F-002 fix round |
| Auth calls and hooks (`requestCode`, `loginWithCode`, `renewWithToken`, `useMe`, `useActivate`, `useLogout[All]`…) | `packages/shared/api/auth.ts`, `hooks/auth.ts` | Typed login/profile API for both apps | F-002 |
| describeError, fieldErrorTexts, ApiError.details | `packages/shared/api/errors.ts` | Error text from `errors.<CODE>` (with `triesLeft`…) and field errors as texts | F-002 |
| mobileSchema, codeSchema, nameSchema, profileSchema, `z` | `packages/shared/validation` | Form rules as translation keys. **Import `z` from here, never from `zod`** (jitless, no CSP error; ESLint enforces it in apps) | F-002 |
| People calls and hooks (`listPeople`, `usePeople`, `usePerson`, `useInvite`, `useUpdatePerson`, `useChangeMobile`, `usePersonAction`, `useUpdateMe`), `ROLES`, `PERSON_STATUSES` | `packages/shared/api/people.ts`, `hooks/people.ts` | Typed people API for both apps; every write sends the version (AC-6.7) | F-002 slice B |
| useListState, nextSort, pageCount | `packages/shared/list` | State of any list: filters, sort, page (back to page 0 on a filter or sort change), the query for the API. Not in the page address | F-002 slice B |
| inviteSchema, personSchema, profileEditSchema, changeMobileSchema, needsFlatLabel | `packages/shared/validation/people.ts` | Same people form rules as the server (flat needed for resident roles) | F-002 slice B |
| Society, wing and flat calls and hooks (`useSociety`, `useSaveSociety`, `useWings`, `useCreateWing`, `useUpdateWing`, `useDeleteWing`, `useFlats`, `useFlat`, `useCreateFlat`, `useUpdateFlat`, `useDeleteFlat`), `FLAT_TYPES`, `FLAT_USES`, `AREA_BASES`, `INDIAN_STATES`, `defaultUseFor` | `packages/shared/api/structure.ts`, `hooks/structure.ts` | Typed API of slice A for both apps; a wing change makes the flat lists stale (labels follow the code) | F-003 T-16 |
| wingSchema, flatSchema, areaSchema, societySchema, isIndianPhone | `packages/shared/validation/structure.ts` | Same rules as the server for wing code, flat number, floor, area (2 decimals), PIN, PAN, GSTIN, phone | F-003 T-16 |
| isSafeText, startsWithLetterOrDigit | `packages/shared/validation/text.ts` | Same text rules as `@SafeText`, proven by `test-fixtures/safe-text.json` which the Java test reads too | F-003 T-9 |
| formatArea | `packages/shared/format/area.ts` | "850.00" gives "850.00 sq.ft" | F-003 T-16 |
| `visibleMenu(permissions, { platform, hasFlat })`, menu options `webOnly`, `requiresFlat` | `packages/shared/auth/menu.ts` | The one menu list per platform: import and export are web only, "My flat" needs a flat | F-003 T-12 |
| ESLint rule "no direct network access" | `eslint.config.mjs` | Web, mobile and shared (except api/) cannot use fetch, axios, ky, openapi-fetch | F-001 |
| `api/households.ts`, `api/myFlats.ts`, `api/hooks/households.ts` | `packages/shared/api` | Calls and TanStack hooks for owners, transfer, tenancy, co-tenant, family, end, correct dates, remove, end preview, history, my flats, proposals. One `useAfterLinkChange` refreshes flat, list, people and me | F-003 T-26 |
| `api/files.ts`, `api/hooks/files.ts` | `packages/shared/api` | Calls for the template, the check, the import, the error file and the export (`DownloadedFile`, `fileNameFrom`, `importFileProblem`, `IMPORT_MAX_BYTES`); hooks `useImportPreview`, `useRunImport` (reloads flats, wings, people), `useExportFlats`. Reuse for every later download or upload | F-003 T-33 |
| `personChoiceSchema`, `ownerSchema`, `tenancySchema`, `familySchema`, `transferSchema`, `endSchema`, `linkDatesSchema`, `myFamilySchema`, `toChoice` | `packages/shared/validation/households.ts` | The rules of every household form, the same on web and phone | F-003 T-26 |
| `i18n/locales/hi.json`, `i18n/locales/mr.json` and `backend/src/main/resources/messages_hi/mr.properties` | `packages/shared/i18n`, `backend` | Hindi and Marathi texts of every key, LOADED, approved by the product owner 2026-12-17 (B-002, AC-13.3); `translations.test.ts` and `I18nTranslationsTest` keep keys and placeholders equal to English. A new English key needs its two translations in the same commit | F-003 T-34 |
| `residenceText`, `formatDateOnly`, `formatMovedIn`, `todayIst` | `packages/shared/format` | "A-302, B-101" or "Not linked: old text"; business dates as dd-MMM-yyyy; "before 13-Dec-2026" for an unknown move-in | F-003 T-26 |

## Web (`web/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| shadcn card, badge, select; `cn()` | `web/src/components/ui`, `web/src/lib/utils.ts` | Base UI pieces; add more with shadcn | F-001 |
| Providers, useHspClient | `web/src/app/providers.tsx` | Query client, i18n, API client for every page | F-001 |
| ListPage, DataTable, FilterBar (SearchFilter, SelectFilter), Pagination | `web/src/components/list` | One generic list page for every list: title with action, filters, sortable table (columns as data, `hideOnSmall`), paging, loading / error with "Try again" / empty / no-match states. Use with `useListState` and a query hook (see `PeopleListScreen`) | F-002 slice B |
| CheckboxGroup, NativeSelect | `web/src/components/form` | Several-choices group with legend, hint and error; plain select with the form look | F-002 slice B |
| PersonStatusBadge, PeopleListScreen, InviteScreen, PersonScreen, ProfileEditForm | `web/src/components/people`, `components/profile` | The people screens S-5 to S-8 (list, invite, person with edit / number change / deactivate / renew / cancel, profile edit) | F-002 slice B |
| shadcn table | `web/src/components/ui/table.tsx` | Base table pieces | F-002 slice B |
| FormField, TextField, FormAlert, LanguageSelect, ConfirmDialog | `web/src/components/form` | react-hook-form + zod form pieces: label, control, error with `aria-*`; `ConfirmDialog` takes any trigger button | F-002 |
| AppShell, RequireSession, RequirePermission | `web/src/components/layout` | Page frame with the menu of allowed items; login guard (also the welcome step and the language of the profile); permission guard ("You do not have access") | F-002 |
| shadcn button, input, label, alert-dialog | `web/src/components/ui` | More base UI pieces | F-002 |
| Providers, useAuth, useSessionState, broadcastLogout | `web/src/app/providers.tsx` | API client with session and cookie, Web Locks, tab sync on logout (`BroadcastChannel('hsp-auth')`) | F-002 |
| proxy.ts, buildCsp | `web/src/proxy.ts`, `web/src/lib/csp.ts` | Content security policy with a nonce per request. Root layout must keep `await connection()` | F-002 |
| Playwright set-up: login helper reading Mailpit, `shot()`, console and CSP watcher | `web/e2e` | Browser tests on the production build; `shot(page, name)` writes 1280 and 390 px screenshots | F-002 |
| renderApp, fakeServer (tests) | `web/src/test`, `mobile/src/test` | Render a screen with a session on a fake server | F-002 |
| DataTable `stackOnSmall`, ListPage `loadFailedText` | `web/src/components/list` | A column hidden on a phone is shown as a second line in the first cell (BUG-7); every list gives its own load-failed text | F-003 T-7 |
| DetailsList, DetailsRow | `web/src/components/list/DetailsList.tsx` | Labelled values in two columns: society, flat, person | F-003 T-17 |
| SocietyScreen, WingsScreen, FlatsListScreen, FlatFormScreen, FlatScreen | `web/src/components/society`, `structure` | S-10 to S-13 (flat data part); pages under `web/src/app/(app)/society`, `wings`, `flats` | F-003 T-17 |
| e2e helpers `logInAsAdmin`, `fitsTheWidth`, `SCREENSHOTS_F003`, `shot(page, name, dir)` | `web/e2e/support.ts` | Log in as the first admin, check that nothing scrolls sideways, screenshots into a feature folder. The `e2e` job of `.github/workflows/ci.yml` runs them on every push | F-003 T-7, T-11 |
| `saveDownload`, `FileUpload`, `ImportFlatsScreen` (S-17), Export and Import buttons of `FlatsListScreen` | `web/src/lib`, `web/src/components/form`, `web/src/components/imports` | `saveDownload(file)` hands a downloaded file to the browser; `FileUpload` is the one file chooser (label, file name, error line); S-17 has the four steps. Web only (AC-11.12) | F-003 T-33 |
| `HouseholdsSection`, `LinkFormScreen`, `PersonPicker`, `DateField`, `AccessLossSummary`, `MyFlatScreen`, `LinkResidentsScreen` | `web/src/components/households` | Households, history and actions of a flat; one form screen for every household form; person chooser (existing or new, reactivate); "these people lose access" list from the server; S-18; S-16 | F-003 T-27 ; BUG-6: `DateField` also writes the day as `10-Dec-2026` under the field; BUG-7: `FieldViolation.size(field, min, max)` fills the limits in the text |
| DataTable `wrap`, `stackLabel` | `web/src/components/list/DataTable.tsx` | `wrap="nowrap"` keeps a short value in one piece; `stackLabel` shows the header before a stacked value | F-003 T-B0 |

## Mobile (`mobile/`)
| Component | Location | What it does | Added in |
|---|---|---|---|
| Providers, useHspClient, resolveApiBaseUrl | `mobile/src/providers.tsx`, `mobile/src/config` | Same three providers as web; API address works on a real phone, emulator and tunnel | F-001 |
| wantedPage | `mobile/src/navigation/wantedPage.ts`, used in `app/_layout.tsx` and `app/(app)/_layout.tsx` | Remembers in memory (never stored) the page a person was on when the session ended or that was asked for at the start; opens it after login (after the welcome step for an invited person). Uses `safeReturnPath`. A normal logout forgets it | F-002 fix round |
| TextField, Button, FormAlert, LanguageChoice | `mobile/src/components/form` | Form pieces for react-hook-form `Controller` | F-002 |
| AppScreen, Loading | `mobile/src/components/layout` | Safe area, scrolling, keyboard avoiding; neutral loading state | F-002 |
| createSecureTokenStore | `mobile/src/lib/secureTokenStore.ts` | The only code that uses expo-secure-store (renewal token, this device only). A test blocks other storage | F-002 |
| Providers, useAuth, useSessionState; route guards | `mobile/src/providers.tsx`, `mobile/app/_layout.tsx` | Session for mobile; `Stack.Protected` for logged out / invited / active | F-002 |
| ListScreen, SearchFilter, ChoiceFilter | `mobile/src/components/list` | The phone twin of ListPage: title with action, filters (search with pause, chips), sort buttons, rows by `renderRow`, previous / next paging, the same states. Same `useListState` as the web | F-002 slice B |
| CheckboxGroup, confirmAction | `mobile/src/components/form` | Several-choices group; "Are you sure?" through `Alert.alert` (twin of the web `ConfirmDialog`) | F-002 slice B |
| PeopleScreen, InviteScreen, PersonScreen, PersonStatusBadge, ProfileEditForm | `mobile/src/components/home`, `people`, `profile` | People list, invite (share sheet for the invitation text), person with actions, profile edit | F-002 slice B |
| ChoiceField, DetailsList, RequirePermission | `mobile/src/components/form`, `list`, `layout` | One choice in a form (chips; a long list collapses to "Change"), labelled values, a screen that needs one permission | F-003 T-18 |
| SocietyScreen, WingsScreen, FlatsListScreen, FlatFormScreen, FlatScreen | `mobile/src/components/society`, `structure` | S-10 to S-13 (flat data part); routes `mobile/app/(app)/society`, `wings`, `flats` | F-003 T-18 |
| `HouseholdsSection`, `LinkFormScreen`, `PersonPicker`, `DateField`, `AccessLossSummary`, `MyFlatScreen`, `LinkResidentsScreen`, `useSimpleForm` | `mobile/src/components/households` | Phone twins of the web households screens; `useSimpleForm` runs a shared zod schema for small forms | F-003 T-28 |

## Database tables
| Table | Purpose | Migration | Added in |
|---|---|---|---|
| society | The society (platform-level). F-003 adds its details | V2 | F-002 |
| person | One person per mobile number (platform-level) | V2 | F-002 |
| society_member | Membership of a person in a society: roles, flat label, status, invite times | V2 | F-002 |
| login_code, login_session, refresh_token | Login codes (hashed), sessions, renewal tokens (hashed). Technical tables, cleaned by `AuthCleanupJob` | V3 | F-002 |
| login_failure | One row per wrong login code (keyed hash of the address, time), deleted after 48 hours by `AuthCleanupJob`; only `LoginCodeStore` touches it | V5 | F-002 fix round |
| refresh_token.uses | How often a renewal token was used (column) | V6 | F-002 fix round |
| audit_log trigger | `BEFORE TRUNCATE` trigger: the audit log cannot be emptied either | V7 | F-002 fix round |
| login_session.reuse_audit_count, reuse_audit_window_start | At most 20 `SESSION_RENEWED_AGAIN` audit rows per session and hour (`SessionStore.claimReuseAuditRow`); the renewal is never refused because of it | V8 | F-002 SEC-23 |
| audit_log | Append-only record of who did what | V4 | F-002 |
| society (columns) | Registration, address, contact, PAN, GSTIN, area basis; CHECKs for PIN, PAN, GSTIN, state | V9 | F-003 T-13 |
| wing, flat | Wings (unique code ignoring case) and flats (unique number per wing ignoring case); composite foreign keys keep a flat in the society of its wing | V10 | F-003 T-14 |
| tenancy, flat_link | Tenancy (agreement, police verification) and the links person-flat-household with move-in and move-out dates; `society_member.roles_follow_links` | V11 | F-003 T-19 |
