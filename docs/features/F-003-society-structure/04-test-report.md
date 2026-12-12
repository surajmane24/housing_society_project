# F-003 Society structure & residents: Test report (slices 0 and A, T-1 to T-18)
**Author:** tester · **Date:** 2026-12-12/13 · **Build/commit:** `9019a3b` (CI green on it, run 49006927890) plus tester files · **Round:** 1 (slices 0 and A)

## Verdict: PASS WITH MINOR ISSUES
- 0 Critical, 0 Major, 4 Minor defects (BUG-1 to BUG-4, ids `F-003/BUG-n`). Nothing blocks the security round.
- Every AC of slices 0 and A is met, except AC-3.5, AC-4.4 and AC-4.6, which are ⚠ partial **only because occupancy and links are slice B** (not a defect).
- Scope: slices 0 and A. **Slices B (T-19 to T-28), C (T-29 to T-33) and End (T-34, T-35) are not built and not tested** (see section 6).
- Mobile: automated tests only (jest, `expo export`). **No phone check was made and none is claimed** (DC-7 not passed).

## 1. AC coverage
Test cases are named `TC-<AC>-<n>`. "Dev" = test written by the developer, which I ran; "Tester" = written by me (section 3).

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| AC-1.1 BUG-8 | TC-1.1-1 the test 60 times in a row (a temporary `@RepeatedTest(60)` subclass, not committed); TC-1.1-2 `PeopleSearchTestDataTest` | API/unit | ✅ | 60 of 60 passed, `BUILD SUCCESS`. The test redraws the number while any piece of 4 digits or fewer is its end; it no longer depends on luck |
| AC-1.2 SEC-26 | TC-1.2-1 `SecuritySliceBIT.aCommitteeMemberCannotConfirmAGuessedFullNumber` (read: asserts `hits` is empty, the fixed behaviour); TC-1.2-2 live API, Committee: `9000000201`, `+91 90000 00201`, `09000000201`, `919000000201`, 5+ digit pieces find 0; `0201`, `201`, `01` find the person; TC-1.2-3 `/flats?search=<10 digits>` as Committee finds nothing (Tester IT) | API | ✅ | `MobileSearchTest`, `PeopleListIT`, live probe, `StructureTesterIT.theFlatListRefuses…` |
| AC-1.3 BUG-4 | TC-1.3-1 `PeopleTesterIT…AC13…` no longer `@Disabled`; TC-1.3-2 live API, Admin and Treasurer: all forms find exactly one person; `91` finds 0 (only digits inside the ten count); `01` finds 4, not everybody | API | ✅ | Same runs |
| AC-1.4 SEC-30 | TC-1.4-1 `entityIdsAreRandom…` (1,000 ids, version 4, variant 2); TC-1.4-2 read: one generator in `AuditedEntity` (`Style.RANDOM`), other ids are `UUID.randomUUID()` | API/read | ✅ | Asserts the fixed behaviour |
| AC-1.5 SEC-28 | TC-1.5-1 `ConstraintErrorsIT`; TC-1.5-2 live: 16 parallel invites of one new number from two admins gave 1×201 and 15×`409 MOBILE_IN_USE`, never 500; the backend log has neither the number, nor `Detail:`, nor `Key (` | API/ran | ✅ | probe, `backend.log` |
| AC-1.6 SEC-27 | TC-1.6-1 `aChangeOfTheFlatLabelAloneWritesAnAuditRowWithFromAndTo` (asserts the row, from and to; same label writes nothing) | API | ✅ (F-002 part; link part is slice B) | `SecuritySliceBIT` |
| AC-1.7 BUG-6 | TC-1.7-1 Playwright `layout.spec` 100 character name at 390 px; TC-1.7-2 my `structure-tester.spec` 390 px for society, wings, flats, new flat, flat, edit flat: no sideways scroll; TC-1.7-3 `DataTable.test.tsx` | E2E/unit | ✅ | `S-5-people-long-name-390.png`, `T-390-*` |
| AC-1.8 BUG-7 | TC-1.8-1 people list at 390 px shows masked number and roles under the name; mobile `PeopleScreen.test.tsx` | E2E/unit | ✅ | `S-5-people-long-name-390.png` (see BUG-1 for the flat column) |
| AC-1.9 O-B7 | TC-1.9-1 read `web/README.md` | read | ✅ | `/people` is described as the real screen; the e2e section matches what I ran |
| AC-1.10 O-S1 | TC-1.10-1 `NameTextRulesIT`, `TextRulesTest` (48 cases); TC-1.10-2 Tester IT: 17 kinds of refused character (NUL, tab, LF, DEL, NEL, ZWSP, LRM, RLM, RLO, BOM, LS, PS, word joiner, soft hyphen, lone surrogate, ZWJ and ZWNJ outside Devanagari) on **every name field**: invite name and flat label, person edit, `PUT /me`, welcome step, wing name and code, flat number and share certificate, society name, registration no, address 2, locality, city: always 400 with a field error; TC-1.10-3 ZWJ and ZWNJ between two Devanagari letters accepted (person, wing name), at the start, end or next to Latin refused; Marathi, Chinese, Arabic, accents accepted; names starting with `= + - @ '` refused; TC-1.10-4 one fixture `safe-text.json` used by Java and TypeScript; TC-1.10-5 browser: invite name and wing name and city with hidden characters show the field error, a Devanagari wing name with ZWJ is saved | API/E2E | ✅ | `StructureTesterIT`, `structure-tester.spec.ts`, `T-invite-hidden-character-*.png` |
| AC-2.1, 2.2 profile | TC-2.x-1 dev `SocietyProfileIT`, web and mobile `SocietyScreen.test`; TC-2.2-2 my live probe of 30 field cases: PIN leading 0, 5 digits, full-width digits refused; phone: STD landline, `+91`, `0`+10, punctuation accepted and stored `+91…`, short and full-width refused; PAN, GSTIN lower case upper-cased, bad refused; state `XX`, `mh` refused; city 81, address 151, email 255 refused | API | ✅ | probe output in my notes; BUG-2 found here |
| AC-2.3 PAN/GSTIN | TC-2.3-1 Treasurer sees both, Committee and Tenant do not (API in `SocietyProfileIT`; browser in my spec with screenshots); Committee, Tenant have no "Edit profile" | API/E2E | ✅ | `T-committee-society-*.png` |
| AC-2.4 version | TC-2.4-1 `SocietyProfileIT` stale version 409; screen conflict test | API/unit | ✅ | |
| AC-2.5 audit | TC-2.5-1 `SocietyProfileIT`; live: last row `{"fields":["addressLine1"]}`, no values | API | ✅ | |
| AC-2 dates (IST) | TC-2.x-2 registration date: today accepted, tomorrow refused. Run at 00:00 to 00:30 IST while UTC was still 12 Dec: `2026-12-13` (IST today) accepted, `2026-12-14` refused. Code uses `BusinessTime.today(clock)` | API/ran | ✅ | probe |
| AC-3.1, 3.2 wing code | TC-3.1-1 code 10 chars ok, 11, empty, blank, `A-1`, `A 1`, `अ`, missing refused; ` b2 ` stored `b2`; name 50 ok, 51 refused; `b2`/`B2` duplicate 409 with field `code`; dev race test for two admins | API | ✅ | `StructureTesterIT.aWingCodeHasOneToTen…` |
| AC-3.3 code change | TC-3.3-1 dev `FlatIT.renamingAWing…`; browser: dialog "Flats in this wing: 2" then labels follow | API/E2E | ✅ | `S-11-wings-relabel-*.png` |
| AC-3.4 delete | TC-3.4-1 dev `WingIT`; browser delete refused with flats; TC-3.4-2 delete and edit of one wing at once: exactly one wins, never 500 | API/E2E | ✅ | |
| AC-3.5 counts | `flatCount` real; `occupiedFlatCount` always 0 until slice B | API | ⚠ slice B | and see BUG-3 |
| AC-4.1 to 4.3 flat | TC-4.x-1 dev `FlatIT`; TC-4.3-2 area `1000`→`1000.00`, `99999.99` ok, `0.001`, `-0`, `1,000.50` refused; number ` g-1 ` trimmed, case kept, `G-1` duplicate; `s/4` ok | API | ✅ | |
| AC-4.4 list | TC-4.4-1 filters, search (label with and without dash, any case, spaces), sort, paging; bad `sort`, `size` 0 and 101, page −1, bad `wingId`, search of 101 characters: 400; `%` and `_` are not wildcards; TC-4.4-2 browser list | API/E2E | ⚠ | owner and tenant names and the occupancy filter come with slice B; see BUG-3 |
| AC-4.5 unique number | dev `FlatIT`; two admins saving one flat with one version: 200 and 409 | API | ✅ | |
| AC-4.6 delete | delete works and the number is free; `FLAT_HAS_HISTORY` exists but cannot be triggered before links | API | ⚠ slice B | |
| AC-4.8 version, audit | dev `FlatIT` (old and new area) | API | ✅ | |
| AC-13.1 B-009 | TC-13.1-1 read both CI logs | CI | ✅ | section 5 |
| AC-13.4 B-008 | `TestImagesTest`; compose and tests use `postgres:16.16-alpine`; `pnpm audit` clean (dev) | unit | ✅ | |
| AC-13.5 screenshots | the developer's 26 plus my 22 `T-*` (1280 and 390), all looked at | E2E | ✅ | `screenshots/` |
| AC-13.6 mobile | jest 16 suites passed twice; `expo export` ok | unit | ✅ | no phone check |
| AC-13.7 texts | English complete; key test in shared (329 passed) | unit | ✅ | |
| AC-13.8 matrix, society B | TC-13.8-1 dev `FlatPermissionMatrixIT` covers 6 roles for every slice A endpoint (checked against design 7.1 and `RolePermissions`); TC-13.8-2 Tester IT: society B admin gets 404 (same body as a missing id) for GET, PUT, DELETE of A's wing and flat, cannot create a flat in A's wing or move B's flat into it, lists show only own data, `wingId` and search of A find nothing, `PUT /society` by B changes only B, the A row is unchanged; TC-13.8-3 every endpoint without login: 401; TC-13.8-4 deactivated admin's old token cannot write; TC-13.8-5 browser: Tenant gets 403 on the API and "You do not have access" on `/flats`, `/wings` (no menu links), Treasurer and Committee see lists but no add, edit, delete buttons, society B admin sees only Blue Hills and "This flat does not exist" for A's flat id | API/E2E | ✅ | `T-*` screenshots |
| AC-9.5 menu (base) | `menu.test.ts`; browser menus of Admin, Treasurer, Committee, Tenant, society B admin | unit/E2E | ✅ | |
| F-002 changes still behave | people list and number search for Admin, Treasurer, Committee, Tenant (403); F-002 browser suites all pass | API/E2E | ✅ | section 4 |

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| F-003/BUG-1 | Minor | Short values break in the middle of a word on phone width in every list | 390 px. People list: a flat `C-501` shows as `C-` over `501`. Wings list: a 10 character code `WING012345` shows as `WING0` over `12345`. (The flats list is fine: the label is the first column.) Screenshots `S-5-people-long-name-390.png`, `T-390-wings-390.png` | A flat label or wing code is one piece of text | Cause: `DataTable` gives every cell `[overflow-wrap:anywhere]`, so every column may shrink to one character and break anywhere. It was added for BUG-6 (long names) | `web/src/components/list/DataTable.tsx` (cell class). Suggested fix: add a column option (for example `nowrap` or `wrap: 'anywhere'`), put `anywhere` only on name-like columns and `whitespace-nowrap` on label, code and number columns |
| F-003/BUG-2 | Minor | Society name is trimmed after the length check | `PUT /society` with `name` `"  A  "` (3 characters) | 400, the name must have 2 to 150 characters (AC-2.1, section 5.1) | 200, stored as `A` (1 character). A blank name and `AB` behave. Person names with the same input are refused (400), wing name of 1 character is allowed (rule 1 to 50) | `SocietyProfileUpdate` / `SocietyProfileService.clean`: strip before validating (or `@Size` on the stripped value) |
| F-003/BUG-3 | Minor | Web lists on a phone hide fields that AC-3.5 and AC-4.4 name | 390 px. Flats list shows label, type, area only: floor, use and occupancy are hidden (not stacked). Wings list hides "occupied flats". The mobile app screen shows floor and occupancy. Same kind of loss as BUG-7 | Occupancy (and floor, use) visible per flat, also on a phone; once slice B is built occupancy is the main information of the list | Hidden by `hideOnSmall` | `web/src/components/structure/FlatsListScreen.tsx` (use `stackOnSmall` for occupancy, floor, use), `WingsScreen.tsx` (occupied) |
| F-003/BUG-4 | Minor (evidence integrity) | Every full e2e run rewrites the signed-off F-002 screenshots | Follow `web/README.md`, run `pnpm --filter @hsp/web e2e` on the new database `hsp_f003_qa`: 79 tracked files under `docs/features/F-002-authentication-roles/screenshots/` change (`git status`). I restored them with `git checkout --` | Evidence of a signed-off feature stays as signed off | `SCREENSHOTS` in `web/e2e/support.ts` defaults to the F-002 folder; the README does not mention `E2E_SCREENSHOT_DIR`. Root cause of the 81 overwritten files the main session saw | `web/e2e/support.ts`, `web/README.md`. Suggested fix: default to a git-ignored folder (for example `web/test-results/screenshots`), and let a spec write into a feature folder only when `E2E_SCREENSHOT_DIR` is set on purpose (document it); or make `shot()` refuse a signed-off feature folder |

Observations, not defects: GSTIN `00ABCDE1234F1Z5` and email `a@b` are accepted (the design pattern has no state-code list or checksum); registration date 1850 accepted; `area` `1e2` is read as 100; a wing code in Devanagari is refused (rule says letters or digits, design regex is Latin only; confirm with the product owner if Hindi wing codes are wanted).

## 3. Automated tests added
- `backend/src/test/java/com/hsp/flat/StructureTesterIT.java` (13 tests): login needed on all endpoints; society B against A for every path; 17 refused characters on every name field; Devanagari joiners; names starting with a symbol; wing limits; malformed bodies; bad list parameters and search symbols; area and number rules; two admins on one flat; delete against edit on one wing; deactivated admin.
- `web/e2e/structure-tester.spec.ts` (4 tests, 22 screenshots `T-*` at 1280 and 390): Treasurer and Committee, Tenant and society B, hidden characters in forms, phone width of every new screen and the one-line label check. It makes its own wings and flats through the API, removes them, and sets the first admin back to Invited.
- No developer test was changed, weakened or deleted. A temporary 60-repeat subclass for BUG-8 was run and deleted.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| `./mvnw.cmd -B verify` | 1 (before my tests) | 272 unit, 316 integration | 0 (1 skipped = BUG-5, B-013) |
| `./mvnw.cmd -B verify` | 2 (with my 13) | 272 unit, 329 integration | 0 (1 skipped) |
| BUG-8 test repeated | 60 times | 60 | 0 |
| `pnpm --filter` shared / web / mobile `test` | 2 runs | shared 329, web 106, mobile 16 suites | 0 |
| `pnpm lint`, `typecheck`, `format:check` | after my spec was formatted | clean | 0 |
| `expo export` | 1 | exported | 0 |
| Playwright, new database `hsp_f003_qa`, only `web/README.md` | run 1 | 52 | 0 |
| Playwright, same database, again, plus my 4 | run 2 | 56 | 0 |
| CI run 49006927890 on `9019a3b` | | backend, frontend, e2e success | 0 |

## 5. Notes
- **B-009 proven by the logs.** Red run 48980863521: `e2e` job ran 51 real tests in Chrome, 3 failed (Treasurer menu link not found), "Process completed with exit code 1", run conclusion failure, artifact `e2e-failure` (2.2 MB) uploaded. Green run 49005625869: "52 passed (4.5m)", run success, no failure artifact; the job builds the production build, starts the jar and `next start`, uses a new database `hsp_e2e_ci`.
- Looked at every screenshot of mine and the developer's S-5, S-12 (390). Pages fit the width everywhere; error states are readable.
- Developer's doubts: area `850.5` shown `850.50` is correct and consistent (list, details, API). Wing sort uses `lower` for wings; flat list sorts by stored `wing.code`: not tested for mixed case, low risk. The `explore.spec` `networkidle` waits passed in both runs.
- Cannot test with the machine clock: the 18:30 UTC window was run live (see AC-2 dates).

## 6. What remains
- **Slice B** (T-19 to T-28): households, links, tenancies, family, my flat, upgrade of people. To test: AC-3.5 occupied count, AC-4.4 owner, tenant and occupancy filter, AC-4.6 history refusal, AC-1.6 link audit, BR-8 roles by links, BR-11, my-flat isolation (AC-9.4), D-1 and D-2 once confirmed, the F-002 changes of design 3.9 (people list `flatLabels`).
- **Slice C** (T-29 to T-33): import and export (formulas, zip limits, all or nothing, masking).
- **End** (T-34 texts Hindi and Marathi, T-35 phase checks). AC-13.2, 13.3 not testable yet.
- Not passed, untouched: DC-1 to DC-7, F-002 AC-8.9.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-003 slices 0 and A, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` exists, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Manager or product owner: slice decision (design 9.2), D-1, D-2. Developer to fix BUG-1 to BUG-4 (Minor, backlog or with slice B) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`), **slices 0 and A only** (T-1 to T-18).
> 1. Read first: `CLAUDE.md` → `docs/features/F-003-society-structure/04-test-report.md` → `02-design.md` (7, ADR-007 amended) → `03-dev-notes.md` → F-002 `05-security-report.md` (SEC-26, 27, 28, 30, O-S1).
> 2. Branch `feature/F-003-society-structure`. Own new database, never `hsp`. Restore F-002 screenshots before committing (BUG-4); set `E2E_SCREENSHOT_DIR`.
> 3. Check: SEC-26 on people and flats search, SEC-27, SEC-28 log, SEC-30 ids, O-S1 in every name field, PAN/GSTIN exposure, society isolation, guard rails G-F3-1, dependency audit.
> 4. Write `05-security-report.md` for slices 0 and A.
