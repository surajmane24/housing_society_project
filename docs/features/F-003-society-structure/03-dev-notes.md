# F-003 Society structure & residents: dev notes (slices 0, A and B; slice B is section 10)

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
