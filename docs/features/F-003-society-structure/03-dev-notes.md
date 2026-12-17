# F-003 Society structure & residents: dev notes (slices 0, A, B and C and End; slice B is section 10, slice C and End section 12)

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

---

# 10. Slice B: T-B0 and T-19 to T-28 (residents)

Developer, 2026-12-13. Same branch. Slices C (T-29 to T-33) and End (T-34, T-35) are **not built**. DC-1 to DC-7 and F-002 AC-8.9 stay **not passed**; no phone was used (mobile is covered by jest tests and `expo export` only). F-003 is not Done.

## 10.1 Task checklist
| Task | Status | Commit |
|---|---|---|
| T-B0 F-003/SEC-1 (`@SafeText` on both email fields and the TS twin), SEC-2 (`org.hibernate.orm.jdbc.error` OFF), the two `knownGap_` tests turned round, BUG-1 (`DataTable wrap`), BUG-2 (name length on the stripped value), BUG-3 (`stackOnSmall`), BUG-4 (screenshots to a git-ignored folder, `E2E_SCREENSHOT_DIR`, README), O-F3-6 (`society-profile-name` test id) | done | `a40d5f0` |
| T-19 V11 (`tenancy`, `flat_link`, `roles_follow_links`), `ResidentAccessService`, `ResidenceLookup`, guard rails G-F3-2 and G-F3-3, O-F3-3 (`CallerCheck.requireStillAllowed` returns nothing) | done | `7c7a12c` |
| T-20 owners, transfer, end link, make primary, end preview (`HouseholdController`) | done | `33394a8` |
| T-21 tenancy, co-tenant, move-out, agreement | done | `30040b0` |
| T-22 family by admin and by resident, `MyFlatService`, `MyFlatController`, D-1 | done | `8cccd9c` |
| T-23 flat history, correction of dates, removal by mistake, flat list (occupancy, owner, tenant, wing counts), O-F3-4 (`MobileSearch.pattern(text, caller.can(PEOPLE_VIEW_MOBILE))` on the flat search) | done | `7d69372` |
| T-24 F-002 API changes of design 3.9, D-2 | done | `ef1b275` |
| T-25 US-10 link residents (proposals, confirm all or nothing) | done | `1c17023` |
| T-26 shared layer (api, hooks, schemas, format, menu, texts) | done | `a31ca7d` |
| T-27 web: households, forms, access-loss list, my flat, link residents, people screens, Playwright `residents.spec.ts` with screenshots | done | `a6a626b`, the closing commit of this round |
| T-28 mobile: the same screens, jest, `expo export` | done | `ac9d916`, closing commit |

## 10.2 Files (main ones)
**Backend** (`com.hsp.flat`): `entity/Tenancy`, `entity/FlatLink`, `service/LinkCommandService`, `LinkQueryService`, `LinkProposalService`, `MyFlatService`, `FlatResidenceLookup`, `controller/HouseholdController`, `MyFlatController`, `LinkProposalController`, DTOs (`LinkView`, `Household`, `MyFlat`, `Proposal`, `ConfirmLinksRequest`, ...), migration `V11__tenancy_flat_link.sql`. `com.hsp.people`: `service/ResidentAccessService`, `ResidenceLookup`, `Residence` DTO; `PersonListItem`, `PersonDetails`, `MeDto` get `flatLabels`; `MemberRepository.search` gets `linked`. `GuardRails` G-F3-2 and G-F3-3 with bad and good examples.
**Shared**: `api/households.ts`, `api/myFlats.ts`, `api/hooks/households.ts`, `validation/households.ts`, `format/flats.ts`, `format/date.ts`, `auth/menu.ts`, `i18n/locales/en.json`, regenerated `openapi.json` and `schema.d.ts`.
**Web**: `components/households/*` (7 components, 4 test files), 8 new routes (`flats/[id]/owners/new`, `tenancy/new`, `tenancy/tenants/new`, `family/new`, `transfer`, `move-out`, `flats/link-residents`, `my-flat`), changed people, profile, flats and home screens, `AppShell`, `e2e/residents.spec.ts`; three older specs adapted (see 10.7).
**Mobile**: `src/components/households/*` (7 files + `Households.test.tsx`), 8 new routes, changed people, profile, flat and home screens.
**Docs**: `FEATURE_REGISTRY.md` updated (yes), 16 new screens as 32 screenshots (1280 and 390 px) in `screenshots/`, each looked at.

## 10.3 Reuse
`MobileSearch`, `CallerCheck`, `ConstraintErrors`, `ListPage`/`ListScreen`, `DetailsList`, `AuditLog`, `SocietyService.lock`, `TextRules`/`SafeText`, `FormAlert`, `ConfirmDialog`, `confirmAction`, `ChoiceField`, `CheckboxGroup`, shared `describeError`/`fieldErrorTexts`. New reusable pieces are in the registry (yes).

## 10.4 How to run
- Backend: `cd backend && ./mvnw.cmd -B verify` (Docker needed). Single IT: `./mvnw.cmd -B verify -Dtest=NoSuch -Dit.test='OwnerLinkIT' -Dsurefire.failIfNoSpecifiedTests=false`.
- Front end: `pnpm --filter @hsp/shared test`, `pnpm --filter @hsp/web test`, `pnpm --filter @hsp/mobile test`, then `pnpm lint`, `pnpm format:check`, `pnpm typecheck`.
- Browser tests: as in `web/README.md` with a NEW database (I used `hsp_f003_devb`, dropped at the end). The residents test needs nothing else: the seed people (Ravi Kulkarni with old flat text B-101, QA Person 201 to 206 with C-201 to C-206) come from `global-setup`. Screenshots go to `web/e2e-screenshots/` unless `E2E_SCREENSHOT_DIR` is set; for the F-003 folder: `E2E_SCREENSHOT_DIR=docs/features/F-003-society-structure/screenshots` and only the F-003 specs.
- Test users: admin `9000000101` Asha Patil, resident `9000000102` Ravi Kulkarni; login codes in Mailpit (`http://localhost:8025`). The residents spec creates `9000000501` to `9000000503` and deletes them again.

## 10.5 Build and test results (final run, this branch)
| Check | Result |
|---|---|
| `./mvnw.cmd -B verify` | BUILD SUCCESS: 284 unit tests, 369 integration tests, 0 failed, 1 skipped (BUG-5, B-013) |
| shared / web / mobile tests | 352 / 133 / 123 passed, 0 failed |
| `pnpm lint`, `pnpm format:check`, `pnpm typecheck` | clean |
| `expo export` (Android, iOS) | exported |
| Playwright (local production build, own database) | 57 tests; the full run before the last two spec fixes: 56 passed, 1 failed (`structure-tester` at 390 px, see 10.7); after the fix that test and `residents.spec.ts` pass; people, layout and structure specs pass |
| CI run `49036937339` on `8a28035` | success: backend, frontend, e2e. Note: the CI runs before it were red (contract not regenerated after slice B API changes; I had also reformatted `packages/shared/api` with prettier, which CI treats as drift). Fixed by `pnpm api:sync` output, never run prettier on `packages/shared/api` |
New in slice B: 15 integration test classes or more (`OwnerLinkIT` 8, `TenancyLinkIT` 5, `FamilyLinkIT` 5, `FlatHistoryAndListIT` 5, `LinkProposalIT` 4, `MyFlatsAndPeopleIT` 2, ...), guard rail tests, 23 web and 16 mobile household tests, 20 shared tests.

## 10.6 Deviations from the design
1. `FlatLink` has a split mapping: a writable `memberId` column plus a read-only `Member` relation (the flat module must not import `Person`).
2. `MyFlat.household` is `List<LinkView>` (one type for admin and resident views; the number is masked by the caller's right).
3. `hsp.flat.max-family-per-household` default 20, clamped to 1..50 in code.
4. `CallerCheck.requireStillAllowed` returns void (O-F3-3).
5. A committee member without a resident role gets 403 on `/my-flats` (AC-7.3, AC-9.5).
6. US-10: a tenant is confirmed into the current tenancy of the flat, or a new one starting today; links are created with `moved_in_on` null ("before <date>").
7. The tenancy form takes one tenant person; more tenants are added with the co-tenant form (S-14 co-tenant).
8. `PersonChoice` error paths are at the root of `person` in the zod schemas.
9. **Phone limits:** correcting dates and editing the agreement are web only (design 6.2 allows the rare admin flows to be cut on the phone); the mobile flat screen offers end, make primary, remove by mistake, and the add and transfer forms.
10. `MyFlatScreen` (web and phone) shows the other household's primary person only; the backend returns both primaries, the screens hide the caller's own household (found in the screenshot).
11. Defect found and fixed in my own T-27: the menu was built without `hasFlat`, so "My flat" never showed; web and phone now pass `me.flatLabels.length > 0`.

## 10.7 Older tests changed because of the API changes (not new scope)
`people.spec.ts`, `people-tester.spec.ts`, `layout.spec.ts`: the invite and edit forms have committee roles only and no flat field; the search label is "Search by name or mobile number"; `people-tester` puts QA Person 201 back with SQL after it gave it a committee role. `structure-tester.spec.ts` (390 px): with `stackOnSmall` (BUG-3) the wing code cell also holds the stacked counts, so the test finds the cell by its start and measures only the code. F-002 screenshots are untouched.

## 10.8 Known limitations
- Mobile screens are checked by jest only; no phone check (DC-1 to DC-7, iPhone, F-002 AC-8.9 stay not passed).
- Hindi and Marathi texts for the new keys are missing (B-002); English only.
- The date fields on the phone are typed `yyyy-mm-dd` (no date picker).
- US-10 matches the normalised wing code plus flat number against the normalised old text; two matches give no proposal (the admin chooses).
- `mobile` coverage of `PersonPicker` is through the owner and transfer form tests only.

## 10.9 Self-verification (slice B)
| ID | Status | Evidence |
|---|---|---|
| AC-1.x (T-B0): SEC-1, SEC-2, BUG-1 to 4, O-F3-6 | ✅ | `SecurityStructureIT` (the two former `knownGap_` tests now assert the fix), `SocietyProfileIT`, `DataTable.test.tsx`, `web/README.md`, `society-profile-name` in `structure.spec.ts` |
| AC-3.5 occupied counts | ✅ | `FlatHistoryAndListIT` (wing counts), `WingIT` |
| AC-4.4 list: occupancy, owner, tenant | ✅ | `FlatHistoryAndListIT`, `FlatsListScreen.test.tsx`, `S-12-flats-residents-*.png` |
| AC-4.6 delete refused with history | ✅ | `FlatHistoryAndListIT`, `Structure.test.tsx` |
| AC-4.7 flat details with households | ✅ | `OwnerLinkIT`, `TenancyLinkIT`, `HouseholdsSection.test.tsx`, `S-13-flat-households-*.png` |
| AC-5.1 to 5.4 owners (existing or new person, co-owner, other society refused) | ✅ | `OwnerLinkIT`, `LinkForms.test.tsx`, `Households.test.tsx` (mobile) |
| AC-5.5 occupancy follows owner lives here | ✅ | `OwnerLinkIT`, `FlatHistoryAndListIT` |
| AC-5.6, 5.7 transfer, co-owner leaves | ✅ | `OwnerLinkIT` (transfer, end, make primary), `S-15-transfer-*.png` |
| AC-5.8, BR-11 last link, nobody loses access | ✅ | `OwnerLinkIT`, `LinkProposalIT`, `ResidentAccessServiceTest`, `AccessLossSummary` in `S-15-*.png` |
| AC-6.1 to 6.6 tenancy, move-out, dates, agreement expired | ✅ | `TenancyLinkIT`, `LinkForms.test.tsx`, `S-14-tenancy-form-*.png`, `S-13-flat-tenant-*.png` |
| AC-7.1, 7.2 family by resident and admin | ✅ | `FamilyLinkIT`, `MyFlatScreen.test.tsx`, `S-14-family-invited-*.png` |
| AC-7.3, 7.4 who may add or remove | ✅ | `FamilyLinkIT` (family member, treasurer, tenant-household rule), `MyFlatsAndPeopleIT` |
| AC-7.5 remove with a date | ✅ | `FamilyLinkIT`, `MyFlatScreen.test.tsx`, mobile `Households.test.tsx` |
| AC-7.6 number already linked to this flat | ✅ | `FamilyLinkIT` (`ALREADY_LINKED`); other numbers give `MOBILE_NOT_AVAILABLE` (D-1) |
| AC-7.7 maximum family | ✅ | `FamilyLinkIT` |
| AC-7.8 admin sees resident-added family | ✅ | `FamilyLinkIT`, `HouseholdsSection.test.tsx` |
| AC-8.1 past residents | ✅ | `FlatHistoryAndListIT`, `S-13-flat-history-*.png` |
| AC-8.2 correct dates | ✅ | `FlatHistoryAndListIT`, `HouseholdsSection.test.tsx` (web only) |
| AC-8.3 remove by mistake | ✅ | `FlatHistoryAndListIT`, `HouseholdsSection.test.tsx`, mobile `Households.test.tsx` |
| AC-8.4 past flats on the person | ✅ | `MyFlatsAndPeopleIT`, `PersonScreen.test.tsx` (web, mobile) |
| AC-9.1 to 9.3 my flat, numbers, other household | ✅ | `MyFlatsAndPeopleIT`, `FamilyLinkIT`, `MyFlatScreen.test.tsx`, `S-18-my-flat-*.png` |
| AC-9.4 no other flat | ✅ | `MyFlatsAndPeopleIT`, `SecuritySliceBIT` (404 for a flat of another household or society) |
| AC-9.5 menu | ✅ | `menu.test.ts`, mobile `Households.test.tsx` (menu), `residents.spec.ts` |
| AC-9.6 profile flat labels | ✅ | `MeIT`, `ProfileScreen.test.tsx` (web, mobile) |
| AC-10.1 to 10.3 proposals, not linked text | ✅ | `LinkProposalIT`, `LinkResidentsScreen.test.tsx`, `S-16-*.png` |
| AC-10.4 nobody loses access | ✅ | `LinkProposalIT` (roles and status unchanged) |
| AC-10.5 filter "Not linked" | ✅ | `PeopleListIT`, `MyFlatsAndPeopleIT`, `PeopleListScreen.test.tsx`, `S-5-people-flats-*.png` |
| AC-10.6 invite and edit without flat text | ✅ | `PeopleWriteIT`, `InviteScreen.test.tsx`, `S-6-invite-committee-only-*.png` |
| AC-13.2 permission matrix and society B for slice B endpoints | ⚠️ | `FlatPermissionMatrixIT` covers flats, wings, society; the new endpoints are checked in `OwnerLinkIT`, `TenancyLinkIT`, `FamilyLinkIT`, `LinkProposalIT`, `MyFlatsAndPeopleIT`, `SecuritySliceBIT` (role and other-society cases), not as rows of the matrix class. Tester to confirm or ask for the rows |
| AC-13.3 guard rails | ✅ | G-F3-2, G-F3-3 in `GuardRails` with bad and good examples |
| AC-13.5 Playwright with screenshots, slice B | ✅ | `residents.spec.ts` (1 long test), 32 screenshots at 1280 and 390 px, each looked at |
| AC-13.6 jest, `expo export`, slice B | ✅ | `Households.test.tsx` (16), changed people, profile and flat tests; `expo export` |
| AC-13.7 texts | ⚠️ | English texts and `messages.properties` done; Hindi and Marathi only with B-002 |
| AC-13.8 residents see only their flat | ✅ | `MyFlatsAndPeopleIT`, `SecuritySliceBIT` |
| D-1, D-2 | ✅ | `FamilyLinkIT` (neutral answer), `MyFlatsAndPeopleIT` / `PeopleListIT` (current labels not searched) |
| AC-11.x, 12.x (import, export) | not built | slice C |

Tasks T-B0 and T-19 to T-28: all ✅ as in 10.1.
**Least sure about (for the tester):** the US-10 matching rule with unusual labels; the access-loss list on every ending (transfer, move-out, end, remove); `PersonPicker` with a deactivated person ("give access back"); concurrency of two admins on one flat (society lock and versions); the mobile screens (tests only).

## 11. Slice B rework (BUG-9, BUG-10, BUG-6, BUG-7)

| Bug | Status | What was done | Test that fails without the fix |
|---|---|---|---|
| F-003/BUG-9 (Major, AC-7.8) | ✅ fixed | `HouseholdsSection` (web `MemberRow`, mobile `MemberRow`) shows "Added by <name> on <date>" for a link that has `addedByName` (text `households.addedBy`, date from `addedOn` in IST). It is shown on the flat details, which AC-7.8 allows ("flat details or the people list"). The people list has no link data in the API, so it is not changed | web `HouseholdsSection.test.tsx`, mobile `Households.test.tsx` (added-by), e2e `residents-tester.spec.ts` AC-7.8 (marker removed) |
| F-003/BUG-10 (Major, AC-9.1) | ✅ fixed | My flat shows the status of each person of the household (Active / Invited) with the existing `PersonStatusBadge` (web and mobile twin) and the existing `member.status.*` texts | web `MyFlatScreen.test.tsx`, mobile `Households.test.tsx`, e2e AC-9.1 (marker removed) |
| F-003/BUG-6 (Minor) | ✅ fixed (web) | `DateField` writes the chosen day under the field as `10-Dec-2026`, whatever order the browser shows. Stored value and API unchanged (`yyyy-mm-dd`). Mobile keeps typed `yyyy-mm-dd` (clear, no locale) | web `DateField.test.tsx` |
| F-003/BUG-7 (Minor) | ✅ fixed | `FieldViolation` has optional `params`; `FieldViolation.size(field, min, max)` fills `{min}` / `{max}` in the text (`GlobalExceptionHandler.filled`). Used for society name, person name, `search` on flats and people. Also `filled` for Bean Validation messages that still carried braces | `SecurityStructureIT` (name: "Length must be between 2 and 150", search: "between 0 and 100") |
| F-003/BUG-5 (Minor) | not fixed, backlog | needs a new field in the end-preview request (the chosen new owner) in the API, the contract, web and mobile `TransferForm`; it only over-warns and is not cheap. `ResidentsTesterIT` and the e2e BUG-5 assertions are left as the tester wrote them | |

The `test.fail` markers of the two e2e tests are removed; they run as real checks.

### 11.1 Results of the rework
- `./mvnw.cmd -B -q verify`: exit 0, 786 tests, 0 failed (two new assertions in `SecurityStructureIT`).
- `pnpm --filter` shared 352, web 136 (+3), mobile 17 suites (+2 tests) all passed; `pnpm lint`, `pnpm format:check`, `pnpm typecheck` clean. The API contract did not change (no `pnpm api:sync` needed).
- Playwright on a new database: 65 passed, including the two former `test.fail` tests as real checks. Screenshots looked at, 1280 and 390 px: `T-B-flat3-added-by`, `T-B-my-flat-status`, `T-B-date-en-US` (in the git-ignored `web/e2e-screenshots/`; I added the two `shot` lines to the tester spec, nothing weakened).
- Mobile: jest only, no phone check.
- Note: the admin sees "Added by <admin>" for people he added himself too, because the API fills `addedByName` for every link. Left as is (it is true and AC-7.8 only asks for the resident case).
- Note: BUG-5 stays: the preview over-warns only; `ResidentsTesterIT` and the e2e BUG-5 assertions are unchanged. Proposed for the backlog (needs the new owner in the end-preview request).

---

# 12. Slice C (import and export) and End (texts, close), T-C0 to T-35

Developer, 2026-12-16. Same branch. Commits (all end with the `Co-Authored-By: Claude Opus 5.5` trailer except the first three, which an earlier run made): `b57e4e7` T-C0, `9d30f70` T-29, `75f69fa` T-30 and T-31 (these three were already done when this run started and are not redone), `e8522fd` T-32, `8f851f2` T-33, `5538642` T-34, and the commit of this section (T-35). **F-003 is not Done.** DC-1 to DC-7 and F-002 AC-8.9 stay not passed (no phone used; mobile = jest and `expo export` only). `F-003/SEC-3` (Medium, B-017) is not in scope and not touched.

## 12.1 Task checklist
| Task | Status | Commit |
|---|---|---|
| T-C0 (a) SEC-4 neutral answer, (b) BUG-5 new owners in the end preview, (c) O-F3-9 lock first | done | `b57e4e7` |
| T-29 `common.spreadsheet` (Apache POI 5.5.1), guard rail G-F3-4 | done | `9d30f70` |
| T-30 `FlatSheets`, template, `FlatImportValidator`, `POST /flat-imports/preview` | done | `75f69fa` |
| T-31 `POST /flat-imports`, error file, `IMPORT` audit, timing test | done | `75f69fa` |
| T-32 `GET /flats/export` (O-F3-1), round trip | done (service and controller were in `75f69fa`; this run finished the test and fixed two defects, see 12.6) | `e8522fd` |
| T-33 shared `files.ts`, hooks, web S-17, export and import buttons, `FileUpload`, `saveDownload`, mobile "no import" test, Playwright `import.spec.ts` | done | `8f851f2` |
| T-34 Hindi and Marathi drafts, not loaded, equality tests, approval procedure | done (approval pending, 12.7) | `5538642` |
| T-35 matrix rows, society B test, registry, screenshots of the missing error states, notes, suites | done | the commit of this section |

## 12.2 Files (main ones)
- **Backend**: `flat/service/FlatExportService.java` (transaction no longer read-only: it writes the audit row), `FlatImportValidator.java` (`safe(col, required, max, letterFirst)`: the share certificate number follows the rule of the API, only `@SafeText`), `common/web/CorsConfig.java` (exposes `Content-Disposition`), tests `FlatExportIT` (6 tests), `FlatPermissionMatrixIT` (5 rows), `AbstractPermissionMatrixIT` (a row may be a multipart request), `I18nDraftsTest`, `E2eFixtureFiles` (writes the two files of the browser test; only with `-Dhsp.writeE2eFixtures=true`), `SecurityBaselineIT` (CORS header).
- **Drafts**: `packages/shared/i18n/drafts/hi.json`, `mr.json` (633 keys each), `backend/src/main/i18n-drafts/messages_hi.properties`, `messages_mr.properties` (142 keys each).
- **Shared**: `api/files.ts`, `api/files.test.ts`, `api/hooks/files.ts`, `api/openapi.json` and `schema.d.ts` (`pnpm api:sync`, never prettier on them), `auth/menu.ts` (`menu.importFlats`, `webOnly`), `i18n/locales/en.json` (menu, flats, `import.*`, five error codes), `i18n/drafts.test.ts`.
- **Web**: `components/imports/ImportFlatsScreen.tsx` (+ test), `app/(app)/flats/import/page.tsx`, `components/form/FileUpload.tsx`, `lib/saveDownload.ts`, `components/structure/FlatsListScreen.tsx` (+ test: Export and Import by permission), `test/renderApp.tsx` (the fake server no longer reads a file upload), `e2e/import.spec.ts`, `e2e/close-states.spec.ts`, `e2e/fixtures/flats-ok.xlsx`, `flats-errors.xlsx`.
- **Mobile**: `components/home/HomeScreen.test.tsx` (AC-11.12 test). No mobile import or export screen, by design.

## 12.3 Reuse and new reusable pieces
Reused: `SpreadsheetReader/Writer`, `AuditLog`, `AdvisoryLock`, `ResidentAccessService`, `FlatQueryService.all`, `MobileSearch`, `ListPage`, `FormAlert`, `describeError`, `useHspClient`, `AbstractPermissionMatrixIT`, `TestLogin`, `ImportFiles`, e2e `shot()`. New (registry updated: **yes**): `api/files.ts` + hooks, `saveDownload`, `FileUpload`, `ImportFlatsScreen`, the drafts and their tests.

## 12.4 How to run and test locally
- Backend: `cd backend && ./mvnw.cmd -B verify` (Docker for Testcontainers). Only the export: `mvn -o test -Dtest=FlatExportIT`. New fixture files for the browser test: `mvn -o test -Dtest=E2eFixtureFiles -Dhsp.writeE2eFixtures=true`.
- Front-end: `pnpm --filter @hsp/shared test`, `pnpm --filter @hsp/web test`, `pnpm --filter @hsp/mobile test`; `pnpm lint`, `pnpm typecheck`, `pnpm format:check`; `cd mobile && pnpm export`.
- Browser tests: as `web/README.md` (new database, never `hsp`): create `hsp_f003_c`, run `pnpm setup:first-society`, start the backend with `DB_URL=jdbc:postgresql://localhost:5432/hsp_f003_c`, `pnpm --filter @hsp/web build` and `next start -p 3000`, then `E2E_DATABASE=hsp_f003_c pnpm --filter @hsp/web e2e`. Screenshots into this feature: add `E2E_SCREENSHOT_DIR=<path>/docs/features/F-003-society-structure/screenshots` and run only `import.spec.ts` and `close-states.spec.ts`.
- Test users: the admin Asha Patil `9000000101` (code from Mailpit at `localhost:8025`), the resident Ravi Kulkarni `9000000102`. The import fixture creates Meera Joshi, Kiran Rao, Sunil Das and Anita Joshi (`9000000301` to `9000000304`); both specs remove them afterwards.
- Number of logins per hour is limited (BR-6): after many runs on one database run `delete from login_code; delete from login_failure;` (the global set-up of Playwright does it).

## 12.5 Build and test results (this branch, 2026-12-16)
| Suite | Result |
|---|---|
| `./mvnw.cmd -B -q verify` | exit 0. 887 test cases in the reports (467 unit + 420 integration), 0 failed, 0 errors, 1 skipped (`E2eFixtureFiles`, a generator that runs only with its property) |
| `FlatExportIT` | 6 / 6 (template columns and filters, formula text, round trip, masking and audit, roles, society B) |
| `FlatPermissionMatrixIT` | 4 test methods over all actions incl. the 5 new rows, all roles, union, 401, invited admin |
| `I18nDraftsTest` | 5 / 5; `i18n/drafts.test.ts` (shared) 12 tests |
| shared (vitest) | 32 files, 366 tests, 0 failed |
| web (vitest) | 24 files, 145 tests, 0 failed when run alone (`pnpm --filter @hsp/web test`); see limitation 12.8 about running everything at once |
| mobile (jest) | 17 suites, 126 tests, 0 failed |
| `pnpm lint`, `pnpm typecheck`, `pnpm format:check` | clean |
| `expo export` (android and ios) | exported |
| Playwright (new database `hsp_f003_c`, production build) | 69 passed, 0 failed in the full run (one login-limit failure of `layout.spec.ts` in the first run came from the many logins of the day and passed after the reset, see 12.4) |
| Timing test (AC-11.10) | 2,000 flats + 5,000 residents (298 KB): check 1.5 s, import 27.4 s on this PC; heap 156 / 240 / 587 MB (before / after check / after import) |
| CI | not run by this agent; push of the branch starts it. **Not claimed green here.** |

## 12.6 Deviations, defects found and what was done
1. **Defect found in T-32 (fixed):** `FlatExportService.export` was `@Transactional(readOnly = true)` but writes the `EXPORT` audit row, so every export answered 500. Now a normal transaction. Found by the unfinished `FlatExportIT`.
2. **Defect found (fixed):** the import refused a share certificate number that starts with `=` (the rule for names), but the flat API accepts it, so an exported file of such a flat would not import again (AC-12.3). The import now applies the rule of the API to this one column (`@SafeText` only). AC-11.7 names "name, wing or flat field" only, so nothing it asks for changes; the formula cells stay errors in every column.
3. **Defect found in T-33 (fixed):** the browser could not read the file name of a download because CORS did not expose `Content-Disposition`; the file was saved with the fallback name. `CorsConfig` now exposes it; `SecurityBaselineIT` checks the header and `import.spec.ts` checks the name of the export (`flats-<date>.xlsx`).
4. `fileHash` of `POST /flat-imports` is a query parameter in the contract (`@RequestParam`), so `runImport` sends it in the query and the file as multipart. The hash is not secret.
5. The fake server of the web tests (`fakeServer`) does not read a multipart body: reading a file body hangs in jsdom. Real behaviour is covered by the shared test (node environment) and by the Playwright test.
6. The leading-character rule (O-F3-1, AC-12.2) is tested for all six characters in `SpreadsheetTest` (writer, generic) and in a real export column (share certificate) in `FlatExportIT`. Other text columns of the export cannot hold a leading `=`, `+`, `-` or `@` through the API today (names must start with a letter or digit), so a column-by-column test would only repeat the writer test.
7. The generator of the two browser-test files is a test class that does nothing unless run on purpose (`E2eFixtureFiles`). The two `.xlsx` files are committed (5 KB each, invented data).

## 12.7 T-34: Hindi and Marathi drafts and the approval procedure (AC-13.2, AC-13.3)
- Drafts exist for **every** key of the English files: front-end 633 keys in `packages/shared/i18n/drafts/hi.json` and `mr.json`; server 142 keys in `backend/src/main/i18n-drafts/messages_hi.properties` and `messages_mr.properties`. They are **not loaded**: `createI18n` reads only `locales/`, and `src/main/i18n-drafts` is not a resource folder. Tests: key sets equal to English (both directions), the same placeholders (`{{name}}`, `{0}`, `{min}`) in every text, a Devanagari text for 95 percent of the keys at least, and "no source imports a draft" and "the loaded files keep only their approved keys". A new English key without its two drafts fails the tests.
- **The drafts were written by the developer, who is not a native speaker.** Terms used: Hindi "सोसाइटी, फ़्लैट, विंग, मालिक, किरायेदार, कोषाध्यक्ष, समिति सदस्य, निवासी"; Marathi "सोसायटी, फ्लॅट, विंग, मालक, भाडेकरू, खजिनदार, समिती सदस्य, रहिवासी". The three role words in `roles.*` and the words for the import sheet names (kept in English because the file uses English sheet and column names) deserve the product owner's attention.
- **Approved by: product owner, date: 2026-12-17** (Q16, recorded by the manager in `06-manager-review.md` C.4; approved as the drafts are). **Steps 3 and 4 done in the rework of 2026-12-17 (section 13):** the drafts are now `locales/hi.json`, `locales/mr.json`, `messages_hi.properties`, `messages_mr.properties`; the draft folders are gone; the tests are `translations.test.ts` and `I18nTranslationsTest` and check the loaded files. The text below is the original procedure, kept for the record.
- **Approval procedure (original text; done as written above):** (1) the product owner or the person they name reads the two drafts, ideally one native speaker for each language, and corrects them in the draft files; (2) they give their name and the date, which the developer writes here: `Approved by: ______, date: ______`; (3) in one commit the developer moves `drafts/hi.json` and `drafts/mr.json` over `locales/hi.json` and `locales/mr.json` (the lines `app.name`, `status.*`, `test.devanagari` of the F-001 test stay as they are in the draft), moves the two server drafts over `src/main/resources/messages_hi.properties` and `messages_mr.properties`, deletes the drafts and changes `drafts.test.ts` and `I18nDraftsTest` so they check `locales/` and `src/main/resources` instead; (4) tests and a screenshot of one screen in each language. Until then the apps and the server answer in English (AC-13.3, AC-7.3 of F-002 stays "partly", which does not block under ADR-008).

## 12.8 Known limitations
- `pnpm test` at the repository root runs shared, web and mobile at the same time; on this PC with a backend build running at the same time, six slow web tests (5 s limit) timed out. Run alone, web passes 145 / 145. Not a product defect; the CI jobs run them separately.
- The export has no e-mail column content (the flat module never reads a person's e-mail), as the design says; the column exists and is empty, so the file imports again.
- The check shows at most 100 messages on the screen; the file with the errors has all of them.
- (Old, 2026-12-16) The Hindi and Marathi texts were drafts; loaded on 2026-12-17, see 13.4.
- Import and export are not on the phone (Q10, AC-11.12).
- (Old) CI not looked at in 12.5; looked at in 13.1. DC-1 to DC-7, F-002 AC-8.9, Q-M2, Q-M1, Q17 stay open.

## 12.9 T-C0 (done in `b57e4e7`, listed here for the tester)
| Item | Evidence |
|---|---|
| F-003/SEC-4: `addFamilyAsResident` answers `ALREADY_LINKED` only for a person of the caller's own household and tenancy, every other existing number `MOBILE_NOT_AVAILABLE` | `SecuritySliceBIT.aTenantCannotLearnWhoIsInTheOwnerHouseholdByTryingNumbers` (the `knownGap_` test turned round) |
| BUG-5 (B-018): the end preview takes the new owners | `ResidentsTesterIT` (assertion turned round), `residents-tester.spec.ts`, `LinkForms.test.tsx`; web and mobile `TransferForm` send them |
| O-F3-9: `LinkProposalService.confirm` takes the society lock before `requireUnlinked` | code (`b57e4e7`); no timing-dependent test (a race cannot be forced reliably) |

## 12.10 Self-verification (slice C and End)
Rule of the manager: ✅ only with a test or a screenshot that shows the AC itself.

| ID | Status | Evidence |
|---|---|---|
| AC-11.1 template download, instructions sheet and two sheets | ✅ | `FlatImportIT.theTemplateHasInstructionsTwoSheets…`; `import.spec.ts` downloads it from S-17 (`S-17-import-1280.png`) |
| AC-11.2 preview, nothing saved, counts, warnings, errors in words, 5 MB and `.xlsx` checks | ✅ | `FlatImportIT.thePreviewCountsEverythingAndSavesNothing`, `aFileThatIsNoTemplate…`, `aFileOverTheLimitIsRefusedAs413`; `ImportFlatsScreen.test.tsx`; `S-17-import-checked-*.png`, `S-17-import-wrong-type-*.png`; `files.test.ts` (browser check) |
| AC-11.3 with errors no import button, file with the Errors column | ✅ | `FlatImportIT.theErrorFileHas…`, `aFileWithErrorsSavesNothing…`; `import.spec.ts` (no Import button, error file download); `S-17-import-errors-*.png`. The downloaded file was not opened in Excel by hand |
| AC-11.4 all or nothing, result counts, new people Invited, no message | ✅ | `FlatImportIT.theImportSavesEverythingTogether…`, `FlatImportAtomicIT`; `S-17-import-done-*.png` |
| AC-11.5 existing flat unchanged / differs | ✅ | `FlatImportIT.rowsAgainstRowsAndAgainstTheSociety` |
| AC-11.6 known number links the person, name differs is a warning, other society neutral | ✅ | `FlatImportIT.aKnownNumberLinksThePerson…`, other society block at line 191 |
| AC-11.7 formulas and leading `=` `+` `-` `@` in name, wing, flat | ✅ | `FlatImportIT.formulasAndTextThatLooksLikeFormulas…`, `SpreadsheetTest`; `S-17-import-errors-*.png` (a name `=cmd…` is refused) |
| AC-11.8 duplicate number or flat in the file | ✅ | `FlatImportIT.rowsAgainstRows…` |
| AC-11.9 one import at a time | ✅ | `FlatImportIT.aSecondImportOfTheSameSocietyIsRefusedAtOnce…`, `ImportFlatsScreen.test.tsx` (IMPORT_RUNNING text) |
| AC-11.10 30 s / 60 s with a waiting indicator | ✅ | `FlatImportTimingIT` (1.5 s, 27.4 s); the screen shows "Importing" (`ImportFlatsScreen.test.tsx`). Times are from this PC |
| AC-11.11 one `IMPORT` audit row, link audit rows | ✅ | `FlatImportIT.theImportSavesEverythingTogether…` (audit rows) |
| AC-11.12 not on mobile | ✅ | `HomeScreen.test.tsx` (mobile) and `menu.test.ts`; no route `flats/import` in `mobile/app` |
| AC-12.1 export with the columns of the template and the filters of the list | ✅ | `FlatExportIT.theExportHasTheTemplateColumns…`; `import.spec.ts` (filter Type, export file); `FlatsListScreen.test.tsx`; `S-12-flats-with-export-*.png` |
| AC-12.2 text never run as a formula | ✅ | `FlatExportIT.textThatLooksLikeAFormula…` (string cell and quote prefix), `SpreadsheetTest`. A real Excel was not opened |
| AC-12.3 export imports again | ✅ | `FlatExportIT.anExportedFileImportsAgainWithoutErrors` (into a society with no flats: 0 errors, same counts, tenancy and police value kept) |
| AC-12.4 masked numbers without the right, one audit row with counts and no number | ✅ | `FlatExportIT.numbersAreMaskedWithoutTheRightAndTheExportIsAudited` (the masked case calls the service with a caller who has no `PEOPLE_VIEW_MOBILE`; no role has this combination today) |
| AC-12.5 committee member and resident refused, also by API | ✅ | `FlatExportIT.onlyAdminAndTreasurerMayExport`, `FlatPermissionMatrixIT` |
| AC-13.2 texts for every key, same key list, placeholders | ✅ | `translations.test.ts` (shared), `I18nTranslationsTest` (before 2026-12-17: `drafts.test.ts`, `I18nDraftsTest`) |
| AC-13.3 approval recorded, then loaded | ✅ (2026-12-17, section 13) | approval line in 12.7; files loaded; `translations.test.ts`, `I18nTranslationsTest`, `ErrorHandlingIT`, `loaded-texts.spec.ts`, `screenshots/T-34-home-hi-*.png`, `T-34-home-mr-*.png` |
| AC-13.5 screenshots of every F-003 screen, normal and main error state, 1280 and 390 | ✅ | folder `screenshots/`: S-10 (form errors), S-11 (duplicate), S-12 (form errors, empty), S-13 (`S-13-flat-not-found`), S-14 (`S-14-tenancy-form-errors`), S-15 (`S-15-transfer-errors`), S-16 (`S-16-link-residents-error`), S-17 (errors, wrong type, no access), S-18 (`S-18-my-flat-form-errors`); I looked at `S-17-import-errors-1280` and `S-12-flats-with-export-390` myself. The other screenshots are older and were not looked at again |
| AC-13.6 mobile tests and bundle | ✅ | mobile jest 126 tests; `pnpm export` exported for android and ios |
| AC-13.7 every text from a key, English complete | ✅ | `keys.test.ts` (shared) green with the new keys |
| AC-13.8 permission matrix over every new endpoint, society B test | ✅ | `FlatPermissionMatrixIT` (export, template, preview, error file, import rows), `FlatExportIT.societyBGetsNothingOfSocietyA…` |
| T-C0 (a), (b), (c) | ✅ | 12.9 (O-F3-9 by code only) |
| T-29, T-30, T-31 | ✅ | `SpreadsheetTest`, `GuardRailBadExamplesTest`, `FlatImportIT`, `FlatImportAtomicIT`, `FlatImportTimingIT` (done earlier, rerun green in the full verify) |
| T-32 to T-35 | ✅ | 12.1 |

## 13. Final review round 1 rework (2026-12-17): BUG-12, BUG-13, approved texts (manager C.5 items 1 to 8)
Commits: `c5cbd89` BUG-12, `82ed1af` BUG-13, `e23713d` T-34 load the texts. Only `web/e2e/` and `backend/src/test/` changed for BUG-12 and BUG-13 (item 6 not triggered). Product files changed only for item 8, as the manager wrote.

### 13.1 CI of the last pushed code commit (`e23713d`): GREEN
Run **49903539551**, attempt 4: `backend` success, `frontend` success, `e2e` success. Attempts 1 to 3 failed only at "pull image": Docker Hub answered 401 / 429 (`failed to fetch oauth token ... 429 Too Many Requests`) to the GitHub runner for `postgres`, `mailpit` and `testcontainers/ryuk`; no test ran. Re-run of the failed jobs, spaced by several minutes, gave attempt 4. Not a product or test fault; if it repeats, the fix is a Docker Hub login with a secret in `ci.yml` (a product-owner decision, not done here).

### 13.2 BUG-12 (e2e `layout.spec.ts` gets no login code)
- **Cause confirmed** from the artifact `e2e-failure` of run 49856889304 (`error-context.md`): the screen shows "Please wait 55 seconds before you ask for a new code." It is the **one code a minute** rule (BR-6) of the admin number, left by the spec before, not the hourly limit. No product fault.
- **Fix, one place:** `clearLoginLimits()` in `web/e2e/db.ts` (deletes `login_code`, `login_failure`), called at the start of `logInAsAdmin` in `web/e2e/support.ts`. Every spec that only needs the admin logged in gets it. `logInWithCode` is untouched, so the specs that test the limits (`auth`, `explore`, `fixround*`) keep their own control. No product code, no higher limit. The old `beforeAll` clear lines in other specs stay (harmless, not needed any more).
- **Proof:** two full Playwright runs in a row on a **new database** `hsp_f003_bug12c` (never `hsp`; backend jar of this commit, production web build): run 1 **72 passed** (7.7 min), run 2 **72 passed** (7.5 min), no manual reset between. Earlier runs on `hsp_f003_bug12b` found three of my own expectations that still wanted the English fallback (explore AC-5.6 greeting, AC-7.3, language switch) and were fixed in item 8; `layout.spec.ts` passed in every run after the fix. No committed screenshot was rewritten (default screenshot folder is git-ignored).

### 13.3 BUG-13 (test clock always UTC)
- `MutableClock.withZone(zone)` now returns a view in that zone with the same instant and offset. New `MutableClockTest` (2 tests): at 20:10 UTC `LocalDate.now(clock)` is the UTC day and `BusinessTime.today(clock)` is the next day (IST).
- Proof: `FlatExportIT` 6 of 6 with `-Duser.timezone=Asia/Kolkata` and 6 of 6 with `-Duser.timezone=UTC` (failsafe report shows the property). **Side finding:** with the clock fixed, `FlatExportIT` line 104 (`LocalDate.now()` = PC zone) failed in UTC between 00:00 and 05:30 IST in the other direction (end date before the start date, which is the India date), so it now sends `LocalDate.now(Asia/Kolkata)` like `LinkProposalIT` and `SecuritySliceBIT` do. Test code only.
- **Full backend `verify` with the JVM in IST** (`-Duser.timezone=Asia/Kolkata`, 01:3x IST, the window where BUG-13 showed): unit 312 run, 0 failed, 2 skipped; integration 448 run, **3 failed, 1 skipped**: two were `ErrorHandlingIT` tests that wanted the English fallback for Hindi/Marathi (item 8, updated, now green, 15 of 15) and one `SecurityStructureIT.aDeletedWingOrFlat…:230` (audit rows came back `FLAT_CREATED, WING_CREATED` in the wrong order) that passed 3 of 3 times when run alone in IST, UTC and IST again and passed in CI: an **order-by-timestamp tie in a fast test**, unrelated to the clock zone (the audit clock is the UTC view, which I did not change). Not fixed here (not in this task); to the manager as a Minor test flake. No test relied on the UTC date apart from `FlatExportIT`.

### 13.4 Item 8: approved Hindi and Marathi texts loaded (AC-13.3)
- Approval line in 12.7: **Approved by: product owner, date: 2026-12-17**. Steps 3 and 4 done: `drafts/hi.json`, `drafts/mr.json` moved over `locales/hi.json`, `locales/mr.json` (the F-001 lines `app.name`, `status.api/connected/unreachable/checking`, `test.devanagari` are identical to before); `i18n-drafts/messages_*.properties` moved over `src/main/resources/messages_hi.properties`, `messages_mr.properties` (the "DRAFT, not loaded" comment line removed); both draft folders deleted. The texts are as the product owner approved them; I changed no wording.
- Tests changed to check the loaded files: `packages/shared/i18n/translations.test.ts` (was `drafts.test.ts`; same key list as English both ways, same `{{placeholders}}`, 95 percent Devanagari; the two "not loaded" tests removed because they would now fail by design) and `I18nTranslationsTest` (was `I18nDraftsTest`; classpath `messages_hi/mr.properties`, same keys, same `{0}` / `{min}` placeholders). Tests that expected the English fallback now expect the loaded text: `createI18n.test.ts` (fallback shown with an emptied Hindi bundle), `StarterStatus.test.tsx` web and mobile, `ErrorHandlingIT` (Hindi, Marathi, French = English), `explore.spec.ts` (3 places).
- Screenshots (home page of the first admin, language set on the person, as in AC-7.3): `screenshots/T-34-home-hi-1280.png`, `-390.png`, `T-34-home-mr-1280.png`, `-390.png`, made by `web/e2e/loaded-texts.spec.ts`. I looked at the Hindi 1280 and Marathi 390 pictures: all texts in Devanagari, no raw key, nothing cut off; "Green Meadows Society" and "Asha Patil" are data and stay Latin.
- Registry and ARCHITECTURE.md lines updated (drafts to loaded).
- **Not done / for the tester:** no native-speaker review beyond the product owner's approval; the Hindi word for People is "लोग" (generic "people") in the menu, which a native speaker may want to change; PDF/e-mail/SMS server texts were not checked in Hindi or Marathi on a phone (DC-7, Phase 1).

### 13.5 Results of this rework
| Check | Result |
|---|---|
| shared (vitest) | 364 / 364 |
| web (vitest) | 145 / 145 |
| mobile (jest) | 126 / 126 |
| `pnpm lint`, `pnpm typecheck`, `pnpm format:check` | clean |
| backend unit (IST JVM) | 312 run, 0 failed, 2 skipped |
| backend integration (IST JVM, before the `ErrorHandlingIT` update) | 448 run, 3 failed (2 = item 8, fixed; 1 = flake above) |
| Playwright, new database, twice in a row | 72 / 72 and 72 / 72 |
| CI run 49903539551 attempt 4 on `e23713d` | backend, frontend, e2e: success |

### 13.6 Self-verification
| ID | Status | Evidence |
|---|---|---|
| C.5 1 cause confirmed | ✅ | 13.2 (artifact of run 49856889304) |
| C.5 2 one place, limit tests keep working | ✅ | `clearLoginLimits`, `logInAsAdmin`; `explore`, `fixround*`, `auth` green twice |
| C.5 3 two green runs on a new database | ✅ | 72 / 72 twice on `hsp_f003_bug12c` |
| C.5 4 push, CI all three jobs, run id | ✅ | 13.1 |
| C.5 5 committed screenshots restored | ✅ | `git status` clean after runs; only the four new T-34 files added |
| C.5 6 nothing outside `web/e2e/` and `backend/src/test/` for BUG-12 and BUG-13 | ✅ | commits `c5cbd89`, `82ed1af` |
| C.5 7 BUG-13 | ✅ | `MutableClockTest`; `FlatExportIT` 6/6 IST and UTC; full IST verify 13.3 (one unrelated flake reported) |
| C.5 8 approved texts | ✅ | 13.4; AC-13.3 row of 12.10 |
