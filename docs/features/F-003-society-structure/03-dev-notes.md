# F-003 Society structure & residents: dev notes (slices 0 and A)

Developer, 2026-12-12. Branch `feature/F-003-society-structure`. **Scope of this round: slice 0 (T-1 to T-11) and slice A (T-12 to T-18).** Slices B (T-19 to T-28), C (T-29 to T-33) and End (T-34, T-35) are **not built**: there is no recorded Manager slice decision, and D-1, D-2 and the slice split are not yet confirmed (design 9.2). The next step is the Tester for slices 0 + A.

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 BUG-8 test draws a number that no piece finds | done | `5b04066` |
| T-2 SEC-26 `MobileSearch`, no full-number search without the right | done | `cfe7a19` |
| T-3 BUG-4 search with the right (whole number or digits inside the ten) | done | `d791cb7` |
| T-4 SEC-30 random (version 4) ids | done | `da2e9f4` |
| T-5 SEC-28 `ConstraintErrors`, no database text in logs | done | `7b91bcb` |
| T-6 SEC-27 audit row when the flat label changes | done | `bf3dc4a` |
| T-7 BUG-6, BUG-7 long names wrap, columns stack on phones | done | `9131307` (T-7 and T-8 are in one commit, see deviations) |
| T-8 O-B7 README line | done | `9131307` |
| T-9 O-S1 `@SafeText`, `TextRules`, TS twin, one fixture | done | `761e6f9` |
| T-10 B-008 pinned PostgreSQL image, glob/minimatch overrides | done | `c454e68` |
| T-11 B-009 `e2e` CI job | done, CI proof see section 6 | `b970bfc`, `c8ef8e1` |
| T-12 permissions of 7.1, menu `webOnly`/`requiresFlat`, matrix base | done | `4db5d99` |
| T-13 V9 society profile, `GET/PUT /society`, G-F3-1 | done | `8261051` |
| T-14 V10 wings and flats tables, wings API | done | `000bdcc` |
| T-15 flats API, list, `GoodFlatQueries` | done | `000bdcc` and the last commit of this round |
| T-16 shared slice A | done | `e13f961` |
| T-17 web S-10 to S-13 (flat data), Playwright `structure.spec.ts` | done | `42112ce` and the last commit |
| T-18 mobile S-10 to S-13, jest, `expo export` | done | last commit |

## 2. Files created or changed (main ones)
**Backend**
- `common/contact`: `MobileSearch`, `IndianState`, `IndianPhone`, `ValidIndianPhone(+Validator)`. `common/text`: `TextRules`, `SafeText`, `SafeTextValidator`. `common/error`: `ConstraintErrors`, `ErrorCode` (+`DUPLICATE_VALUE`, `WING_HAS_FLATS`, `FLAT_HAS_HISTORY`), `GlobalExceptionHandler`. `common/paging/PageQuery.toPageableByPaths`. `common/time/BusinessTime.today(clock)`. `common/entity/AuditedEntity` (random ids). `common/audit/AuditAction` (+society, wing, flat actions).
- `people`: `PeopleQueryService` (uses `MobileSearch`), `PeopleCommandService` (flat label audit), `CallerCheck`; the four name request DTOs carry `@SafeText`.
- `society`: `Society` (profile fields), `AreaBasis`, `SocietyProfileService`, `SocietyController`, `SocietyProfile`, `SocietyProfileUpdate`.
- `flat`: `Wing`, `Flat`, `FlatType`, `FlatUse`, `WingRepository`, `FlatRepository`, `WingService`, `FlatCommandService`, `FlatQueryService`, `FlatUsage`, `WingController`, `FlatController`, DTOs, `FlatMapper`.
- Flyway: `V9__society_profile.sql`, `V10__wing_flat.sql`. `Permission`, `RolePermissions`. `application.yml` (no server error detail in logs). `messages.properties`.
- Tests: `MobileSearchTest`, `TextRulesTest`, `NameTextRulesIT`, `ConstraintErrorsIT`, `IndianPhoneTest`, `TestImagesTest`, `PeopleSearchTestDataTest`, `SocietyProfileIT`, `WingIT`, `FlatIT`, `FlatPermissionMatrixIT`, `AbstractPermissionMatrixIT` (+`PermissionMatrixIT` now extends it), `RolePermissionsTest`, guard rail tests and examples (`society.badexamples.BadSocietyRepositoryUser`, `goodexamples.GoodSocietyRead`, `goodexamples.GoodFlatQueries`), `HealthAndFlywayIT` (V9, V10, tables). The tester's BUG-4 test is enabled; the three security `knownGap_` tests of SEC-26, SEC-27, SEC-30 are turned round (they now prove the fix). BUG-5 stays `@Disabled` (B-013).

**Shared** (`packages/shared`): `api/structure.ts`, `api/hooks/structure.ts`, `validation/structure.ts`, `validation/text.ts`, `format/area.ts`, `auth/menu.ts`, `i18n/locales/en.json`, `test-fixtures/safe-text.json`, regenerated `api/openapi.json` and `schema.d.ts` (committed with every API change; required fields are marked in the contract).

**Web**: `components/society/SocietyScreen`, `components/structure/{WingsScreen,FlatsListScreen,FlatFormScreen,FlatScreen}`, `components/list/DetailsList` (PersonScreen now uses it), `DataTable.stackOnSmall`, `ListPage.loadFailedText`; pages under `app/(app)/{society,wings,flats}`; `vitest.config.ts` (`testTimeout` 15 s); e2e: `structure.spec.ts`, `layout.spec.ts`, `support.ts` helpers, fixes in `people.spec.ts` and `people-tester.spec.ts`.

**Mobile**: `components/society/SocietyScreen`, `components/structure/{WingsScreen,FlatsListScreen,FlatFormScreen,FlatScreen}`, `components/form/ChoiceField`, `components/list/DetailsList`, `components/layout/RequirePermission`; routes `app/(app)/{society,wings,flats/*}` and their declaration in the protected group of `app/(app)/_layout.tsx` (a navigation test found that without it the screens were not reachable).

**CI**: `.github/workflows/ci.yml` (job `e2e`, audit at `moderate`), `compose.yaml` (`postgres:16.16-alpine`), root `package.json` overrides.

## 3. Reused and new reusable components
Reused: `SocietyService.lock`, `PageQuery`, `PageResponse`, `AuditLog`, `RolePermissions`, `HspRepository`, `BaseEntity`, `ListPage`/`ListScreen`, `useListState`, `FilterBar`, `ConfirmDialog`/`confirmAction`, `FormField`/`TextField`/`NativeSelect`, `fieldErrorTexts`, `describeError`, `renderApp`/`fakeServer`, `web/e2e` support. New reusable pieces are in `docs/FEATURE_REGISTRY.md` (**registry updated: yes**; 24 rows).

## 4. How to run and test locally
- Database of this round: `hsp_f003_dev` (first society "Green Meadows Society", admin 9000000101). Never `hsp`.
- Backend: `cd backend; ./mvnw.cmd -B verify` (Testcontainers needs Docker). API: `SPRING_PROFILES_ACTIVE=local DB_URL=jdbc:postgresql://localhost:5432/hsp_f003_dev java -jar backend/target/hsp-backend-0.1.0-SNAPSHOT.jar`.
- Front-end: `pnpm test`, `pnpm lint`, `pnpm format:check`, `pnpm typecheck`; mobile bundle: `cd mobile; pnpm export`; contract: `pnpm api:sync`.
- Browser tests: `pnpm --filter @hsp/web build`, start `next start` and the backend, then `cd web; E2E_DATABASE=hsp_f003_dev pnpm exec playwright test` (login codes are read from Mailpit at `http://localhost:8025`). `structure.spec.ts` empties wings, flats and the address of the e2e database at the start and the end.
- Test users: the admin above; `seed-qa-roles.sql` makes QA Treasurer (9000000301), QA Committee (9000000302) and others; a Treasurer and a Committee member see the structure but cannot change it.
- Screenshots: `docs/features/F-003-society-structure/screenshots/` (`S-10-*`, `S-11-*`, `S-12-*`, `S-13-*`, `S-5-people-long-name-*`, each at 1280 and 390 px).

## 5. Build and test results
| Check | Result |
|---|---|
| `./mvnw.cmd -B verify` | BUILD SUCCESS: 272 unit tests, 316 integration tests, 0 failed, 1 skipped (BUG-5, B-013) |
| `pnpm test` (shared, web, mobile, run one package at a time on a busy machine) | shared 329 passed; web 106 passed; mobile 106 passed (23 of them new) |
| `pnpm lint`, `pnpm format:check`, `pnpm typecheck` | clean |
| `pnpm audit --audit-level moderate` | no known vulnerabilities |
| `expo export` (Android and iOS) | exported |
| Playwright against the local production build | 52 tests, all passed (a full run takes about 5.5 minutes) |
| CI run `49005625869` | success: backend, frontend, e2e (52 browser tests, job 6 min 18 s) |

## 6. T-11 proof (B-009)
CI run `48980863521` (first push of the `e2e` job): backend and frontend green, `e2e` red with 3 failed browser tests, trace and screenshots kept as the artifact `e2e-failure`; the job took about 5.5 minutes. That is the proof that a failing browser test makes the run red and keeps the trace. After the fixes, CI run `49005625869` (commit `28be06e`) is green in all three jobs: `backend` 2 min 7 s, `frontend` 3 min 42 s, `e2e` 6 min 18 s (Playwright: 52 passed in 4.5 minutes; the rest is set-up and build).

## 7. Deviations from the design and why
1. **T-7 and T-8 are one commit** (`9131307`), not two.
2. **G-F3-1 bad example lives in `society.badexamples`**, not `flat.badexamples`: the existing rule `featuresDoNotTouchEachOthersRepositories` would also flag a class of `com.hsp.flat` that uses the society repository, so the example would fail for two reasons. The rule it proves is the same.
3. **V9 uses `varchar(n)` for PIN, PAN, GSTIN** instead of `char(n)`, so that Hibernate's schema validation matches. The CHECKs are as in the design.
4. **`PUT /society` does not call `forceIncrementVersion`**: the entity version already changes, and the extra call gave +2.
5. **`CallerCheck`** (new, in `com.hsp.people.service`): the caller is checked again after the society lock. A feature may not use the people repositories, so the check lives in the people module and is public.
6. **`FlatUsage`** (new): answers occupancy and history; returns "none" until the links exist (T-19 on, T-23 fills it). `GET /flats` has no `occupancy` filter yet (design 3.3 lists it): it comes with T-23, when there is something to filter by. `FlatListItem.primaryOwnerName`, `tenantName` are empty for the same reason.
7. **Wing form is inline** (a card above the list), not a dialog. The code-change question uses `ConfirmDialog`.
8. **Plural keys avoided in `en.json`** (`wings.relabelText` has `{{count}}` in one text): the key test of the repository does not understand `_one`/`_other`.
9. **Web `testTimeout` 15 s** (was the default 5 s): forms are filled key by key with user-event; with coverage on a busy machine 5 s was too short. Per-test waits in the new tests are longer for the same reason.
10. **No `GET /flats/{id}` households** (`ownerHousehold`, `tenantHousehold`) and no `/flats/{id}/history`: slice B.

## 8. Known limitations
- Slices B, C and End are not built (see the top).
- The `explore.spec.ts` AC-8.6 test waits for `networkidle` on three pages; it is sensitive to the machine. It passed in the complete runs of this round.
- Occupancy columns show "Vacant" until the links exist.
- Mobile: automated tests only; no phone check was made and none is claimed (DC-7 stays not passed).
- The Hindi and Marathi texts are not written (B-002, product owner approves). English only.

## 9. Self-verification
### 9.1 Acceptance criteria of the tasks built
| ID | Status | Evidence |
|---|---|---|
| AC-1.1 (BUG-8) | ✅ | `PeopleSearchTestDataTest`, `PeopleTesterIT.withoutTheRight…` (the number is drawn again while a piece of 4 digits or fewer is its end) |
| AC-1.2 (SEC-26) | ✅ | `MobileSearchTest`, `SecuritySliceBIT.aCommitteeMemberCannotConfirmAGuessedFullNumber`, `PeopleListIT` |
| AC-1.3 (BUG-4) | ✅ | `PeopleTesterIT.anAdminFindsAPersonByTheNumberInEveryFormOfAC13…` (no longer disabled), `MobileSearchTest` |
| AC-1.4 (SEC-30) | ✅ | `SecuritySliceBIT.entityIdsAreRandom…` (1,000 ids, version 4) |
| AC-1.5 (SEC-28) | ✅ | `ConstraintErrorsIT` (race, `MOBILE_NOT_AVAILABLE`, no number and no "Detail" in the log) |
| AC-1.6 (SEC-27, F-002 part) | ✅ | `SecuritySliceBIT.aChangeOfTheFlatLabelAloneWritesAnAuditRowWithFromAndTo`, `PeopleWriteIT`; the link part is T-19 on |
| AC-1.7, 1.8 (BUG-6, BUG-7) | ✅ | `DataTable.test.tsx`, `ListPage.test.tsx`, mobile `PeopleScreen.test.tsx`, Playwright `layout.spec.ts` (390 px, `S-5-people-long-name-*.png`) |
| AC-1.9 (O-B7) | ✅ | `web/README.md` |
| AC-1.10 (O-S1) | ✅ | `TextRulesTest` (48), `text.test.ts`, `NameTextRulesIT`, one fixture `safe-text.json` |
| AC-2.1, 2.2 (profile read and change) | ✅ | `SocietyProfileIT`, web and mobile `SocietyScreen.test.tsx`, `structure.spec.ts`, `S-10-*.png` |
| AC-2.3 (PAN and GSTIN by right) | ✅ | `SocietyProfileIT`, `FlatPermissionMatrixIT` rows, `SocietyScreen.test.tsx` (committee member sees no PAN) |
| AC-2.4 (version) | ✅ | `SocietyProfileIT` (stale version gives 409), `SocietyScreen.test.tsx` conflict test |
| AC-2.5 (audit) | ✅ | `SocietyProfileIT` (`SOCIETY_PROFILE_CHANGED`, field names only) |
| AC-3.1, 3.2 (wing code, unique ignoring case) | ✅ | `WingIT.theCodeFollowsTheRulesOfAC31`, `aCodeIsUniqueIgnoringCase…`, race test, `wingSchema` tests, `structure.spec.ts` |
| AC-3.3 (code change, labels follow) | ✅ | `FlatIT.renamingAWingChangesTheLabel…`, `WingsScreen.test.tsx` (asks first, cancel sends nothing), `S-11-wings-relabel-*.png` |
| AC-3.4 (delete only when empty) | ✅ | `WingIT.aWingThatHasFlatsCannotBeDeleted`, `anEmptyWingCanBeDeleted…`, screen tests |
| AC-3.5 (counts) | ⚠️ | `flatCount` is real (`WingIT`); `occupiedFlatCount` is 0 until the links exist (T-23) |
| AC-4.1 to 4.3 (flat fields, number, area) | ✅ | `FlatIT` (`theAreaFollowsTheRulesOfAC43`, `theOtherFieldRulesGiveFieldErrors`, area as text), `flatSchema` tests, form tests, `S-12-flat-form-errors-*.png` |
| AC-4.4 (list: search, filters, sort) | ⚠️ | `FlatIT.theListFiltersSearchesPagesAndSorts`, `FlatsListScreen.test.tsx`; without the occupancy filter, owner and tenant names (T-23) |
| AC-4.5 (unique number per wing) | ✅ | `FlatIT.aNumberIsUniqueInItsWing…` |
| AC-4.6 (delete, history) | ⚠️ | delete and `FLAT_HAS_HISTORY` are in place; `FlatUsage.hasHistory` is false until T-19 |
| AC-4.8 (area change audited) | ✅ | `FlatIT.aChangeChecksTheVersionAndWritesAnAuditRowWithTheOldAndNewArea` |
| AC-13.1 (e2e in CI) | ✅ | CI job `e2e`; the first run is the red proof, the later run is green (see HANDOFF) |
| AC-13.4 (B-008) | ✅ | `TestImagesTest`, `pnpm audit --audit-level moderate` clean |
| AC-13.5 (Playwright with screenshots, slice A) | ✅ | `structure.spec.ts`, 26 screenshots in the F-003 folder (1280 and 390), each looked at |
| AC-13.6 (jest, `expo export`, slice A) | ✅ | `Structure.test.tsx` (18), `SocietyScreen.test.tsx` (5), `expo export` |
| AC-13.7 (texts, slice A) | ✅ | `en.json`, `messages.properties`; key test of `packages/shared/i18n` |
| AC-13.8 (permission matrix, society B), base | ✅ | `FlatPermissionMatrixIT` (6 roles for the society, wing and flat actions, own and other society), `PermissionMatrixIT` |
| AC-9.5 (menu), base | ✅ | `menu.test.ts` (`webOnly`, `requiresFlat`) |
| AC-13.2, 13.3, 5.x to 12.x | not built | slices B, C, End |

### 9.2 Tasks
All of T-1 to T-18 are ✅ as in section 1. Guard rail G-F3-1: bad example `society.badexamples.BadSocietyRepositoryUser` (test `theSocietyRepositoryOutsideTheSocietyServiceIsRefused`) and good example `GoodSocietyRead`. G-F3-2 to G-F3-4 belong to T-19 and T-29 (not built).
