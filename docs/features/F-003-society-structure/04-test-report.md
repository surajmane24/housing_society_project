# Slice C and End (T-C0, T-29 to T-35): Test report
**Author:** tester · **Date:** 2026-12-16 · **Build:** `e7ae13a` plus tester files · **Round:** 1 (slice C and End, T-C0 included). Older rounds (slices 0, A, B) follow below as history.

## Verdict (slice C and End): PASS WITH MINOR ISSUES
- **0 Critical, 0 Major**, 1 Minor defect (`F-003/BUG-11`, tab or CR at the start of a cell is cut off instead of refused) and 3 cosmetic observations. Nothing blocks the security round.
- I tried to break the import with 20 hostile or odd cases of my own (renamed `.xls`, password file, truncated file, zip bomb, 2,001 flats, 5,001 residents, a formula in all 21 columns, all six leading characters, three parallel imports, a clean check that turns bad before the import) and the export with odd data. Everything was refused with a 4xx and a reason, or saved all-or-nothing. **No 500 anywhere.**
- Mobile: jest and `expo export` only. **No phone check was made and none is claimed** (DC-1 to DC-7, F-002 AC-8.9 stay not passed). F-003 is not Done: Hindi and Marathi approval (Q16, AC-13.3) is the product owner's and stays open.
- New database `hsp_f003_tc` (never `hsp`).

## 1. AC coverage (slice C and End)
| AC | Test cases | Result | Evidence |
|---|---|---|---|
| AC-11.1 template | TC-11.1-1 download in the browser; sheets, example row, marker; the unchanged template checks clean | ✅ | dev `FlatImportIT`, `import.spec.ts`; `S-17-import-*` |
| AC-11.2 check saves nothing, counts, 5 MB, `.xlsx` | TC-11.2-1 fake `.xlsx` (text), empty, over 5 MB, truncated, `PK` + rubbish, `.xls` renamed, password file, zip bomb 60 MB inside 63 KB; TC-11.2-2 row limits 2,000 / 2,001 flats, 5,001 residents | ✅ | mine: `ImportExportTesterIT` (anOldXlsRenamed…, aPasswordProtected…, aZipBomb…, theRowLimits…), `import-tester.spec.ts`; `T-C-import-fake-xlsx-*`, `T-C-import-too-big-*`, `T-C-import-empty-file-*`: plain message, no code word, no import button. Reasons seen: `NOT_XLSX`, `ENCRYPTED`, `UNREADABLE`, `TOO_MANY_ROWS` |
| AC-11.3 errors, no Import button, error file | TC-11.3-1 file with errors, button absent, error file downloaded, reload leaves no stale result | ✅ | dev `import.spec.ts`; mine `import-tester.spec.ts` (reload); `S-17-import-errors-390.png`, `T-C-import-after-reload-*`. The error file was **not opened in real Excel** |
| AC-11.4 all or nothing, Invited | TC-11.4-1 150 flats + 150 people, three requests at the same moment: statuses `[200, 409, 409]`, 150 flats, 150 links, 151 people, one audit row; TC-11.4-2 the check was clean, then another admin made flat 101 with other details: import answers 422 and saves nothing (not even the second flat); TC-11.4-3 missing `fileHash`, missing file part, wrong content type: 4xx | ✅ | mine `ImportExportTesterIT` (aDoubleClick…, anImportThatFailsLate…, aMissingOrWrongHash…); browser double click on Import: 2 flats, one new audit row, no "already running" text (`T-C-import-double-click-done-390.png`) |
| AC-11.5, 11.6 | TC-11.6-1 the admin's own number with another name: link plus warning; the same file imported twice: all "unchanged", warnings "linked already", nothing doubled | ✅ | mine; `T-C-import-same-file-again-390.png` |
| AC-11.7 formulas, leading characters | TC-11.7-1 a formula cell in **every** column of both sheets (9 + 12): each is an error of its row, `canImport` false; TC-11.7-2 `=` `+` `-` `@` in wing code, wing name, flat number, resident name: all refused; TC-11.7-3 `\t=1+1`, `\r=1+1`, ` \t@x`, NBSP+`=`, zero-width space+`=` in a name: refused; `1=1` as a flat number refused; control characters (NUL, BEL, RTL override) in a name refused | ✅ except tab and CR alone | mine `ImportExportTesterIT`. **Tab or CR as the FIRST character of an otherwise harmless text (`\tabc`) is not an error** (BUG-11) |
| AC-11.8 duplicates | TC-11.8-1 the same number written `9876…` and `+91 9876…` in two rows: both rows error "duplicate mobile" | ✅ | mine (mobileNumberVariants…) |
| AC-11.9 one import at a time | see TC-11.4-1 | ✅ | mine; dev `FlatImportIT` |
| AC-11.10 30 s / 60 s | not re-run; dev's `FlatImportTimingIT` passed in my full verify | ✅ (dev test, rerun green) | verify, 1.5 s check, 27 s import on the developer's PC |
| AC-11.11 audit | TC-11.11-1 file name `=HYPERLINK(...)aaaa…` (430 characters): import works, audit keeps the first 80 characters, no mobile number | ✅ | mine (theFileNameIsKeptSafe…) |
| AC-11.12 not on mobile | jest `HomeScreen.test.tsx`, no route | ✅ | mobile 126 tests |
| Odd cells | numbers typed as numbers (flat 101, mobile as a number), real date cells, 9 bad date forms (`2020-04-01`, `1/4/2020`, `31-02-2020`, `00-00-0000`, `01-13-2020`, text, 2-digit year, year 2999, year 1800): each is one error; Devanagari name saved and read back; 101-letter name and 40-digit flat number are errors; 6 bad mobile forms are errors; merged cells, hidden row and a blank row in the middle read | ✅ | mine |
| AC-12.1 export, filters | TC-12.1-1 empty society: a valid file that checks clean; junk filters: `wingId=not-a-uuid`, `type=NOPE`, `occupancy=X`, `search` of 101 letters answer 400; `%` and `'; --` in the search answer 200 with no rows; unknown `sort` answers 200 | ✅ | mine (exportOfAnEmptySociety…) |
| AC-12.2 formula text | TC-12.2-1 share certificates `=SC-1` and `@x` exported as string cells with the quote prefix | ✅ | mine (exportOfFormulaLikeData…); not opened in real Excel |
| AC-12.3 export imports again | TC-12.3-1 export of society A checked in society B: the flats are fine; **the 3 residents are errors "number not available"** because their people belong to society A | ✅ with a note | Note 1 below. Dev's test (into an empty structure of the same society) is green |
| AC-12.4, 12.5 | dev tests, permission matrix; treasurer allowed, committee and resident 403 | ✅ | `FlatExportIT`, `FlatPermissionMatrixIT` |
| AC-13.2 drafts | key sets and placeholders equal; the drafts are not in the jar (the jar holds only the small F-001 `messages_hi/mr`) and the server still answers Hindi only for F-001 keys | ✅ | `drafts.test.ts`, `I18nDraftsTest`; jar listing |
| AC-13.3 approval | not done, product owner's; nothing loaded | ⚠ open (not a defect) | dev notes 12.7 |
| AC-13.5 screenshots, 1280 and 390 | I looked at: `S-17-import-errors-390`, `S-12-flats-with-export-390`, and my 12 `T-C-*` files (fit the width, no overlap, texts in words, nothing raw like `IMPORT_FILE_INVALID`) | ✅ | folder `screenshots/` |
| AC-13.6 mobile | jest 126, `expo export` (dev); not re-run by me | ✅ | |
| AC-13.7, 13.8 | `keys.test.ts`; `FlatPermissionMatrixIT` (5 new rows), society B test | ✅ | verify green |
| T-C0 (a) SEC-4 | TC-C0a-1 owner probes a tenant-household number and the tenant himself: `MOBILE_NOT_AVAILABLE`; own household: `ALREADY_LINKED`; tenant probes owner: `MOBILE_NOT_AVAILABLE` (the other direction of the dev test) | ✅ | mine `TesterSec4IT` |
| T-C0 (b) BUG-5 | the preview with `newOwnerIds` does not list the son who becomes the new owner; without it he is listed; the seller is listed | ✅ | dev's turned-round `ResidentsTesterIT` (I read the diff: only the assertion changed as I asked, nothing weakened); e2e `residents-tester.spec.ts` green in the full run |
| T-C0 (c) O-F3-9 | lock first | ⚠ by code only (line 91 `commands.lockSociety(caller)` before the check); a race cannot be forced reliably | |

## 2. Defects (slice C and End)
| ID | Severity | Where | Steps | Expected | Actual |
|---|---|---|---|---|---|
| **F-003/BUG-11** | **Minor** | `FlatImportValidator` (the cell is trimmed before the leading-character rule) | Put `<TAB>abc` or `<CR>abc` in wing code, wing name, flat number or a resident name and check the file | AC-11.7: "a text cell that starts with `=`, `+`, `-`, `@`, **tab or carriage return** … is an error on that cell" | No error; the value is stored without the tab or CR (`abc`). No formula can get through (`\t=1+1` is refused after the trim), so there is **no security effect**; it is a gap against the letter of the AC. Either refuse such a cell, or the AC wording is changed (BA / manager decision) |
| Observation 1 | Note | AC-12.3 wording | Export society A, check the file in society B | "no errors" | The residents are errors because a mobile number belongs to one society (F-002 E-4). The flats and the format are fine. Only a file for a society where the numbers are free checks clean. Suggest the manager reads AC-12.3 as "format fits"; no code change |
| Observation 2 | Cosmetic | S-17 warnings table | Check a file whose people are already linked | rows in file order | Rows come as 2, 5, 3, 4 |
| Observation 3 | Cosmetic | S-17 | choose a file that is refused | "Chosen file:" line | The line `Chosen file: fake.xlsx` stays under "No file chosen" after a refusal |

## 3. Automated tests added (slice C and End)
- `backend/src/test/java/com/hsp/flat/ImportExportTesterIT.java` (20 tests, all green): hostile files, row limits, formulas in every column, leading characters, odd cells and dates, three parallel imports, a late failure, missing parts, long file name, export with formula-like data, export of an empty society, junk filters, control characters.
- `backend/src/test/java/com/hsp/flat/TesterSec4IT.java` (1 test): SEC-4 in the other direction and the honest answer for the own household.
- `web/e2e/import-tester.spec.ts` (1 test, long): fake, over-size and empty file, double click on Import, same file again, reload, no sideways scrolling at 1280 and 390 px (screenshots `T-C-import-*`, 12 files).
- Nothing of the developer's was changed, weakened or deleted. The `System.out.println("TESTER …")` lines in my IT print what was seen; they do no harm.

## 4. Regression (slice C and End)
| Suite | Result |
|---|---|
| `./mvnw.cmd -B verify` (with my 21 tests) | BUILD SUCCESS, 440 integration tests, 0 failed, 1 skipped (generator `E2eFixtureFiles`) |
| shared / web / mobile `test` | 366 / 145 / 126, 0 failed (web run alone, as dev notes 12.8) |
| `pnpm lint`, `typecheck`, `format:check` | clean (after I formatted my own spec) |
| Playwright, whole suite, new database `hsp_f003_tc`, production build | 70 tests: 69 passed on the first run; 1 failed (`layout.spec.ts`) on the login limit of the day (BR-6, the same as the developer's run 1); passed alone after `delete from login_code; delete from login_failure` |
| CI of the branch | not looked at by me |
| Screenshot folders | the full run re-shot `S-15-transfer-errors-*`; I put the committed files back. Only `T-C-*` files are new |

## 5. Notes
1. **Tab and CR (BUG-11).** Safe in effect, wrong against the AC text. Cheap to fix in `FlatImportValidator` (look at the raw value before trimming) or to accept by changing AC-11.7.
2. **Not tested and said so:** the error file and the quote prefix in a real Excel; the Hindi and Marathi wording; the lock order of O-F3-9 under a real race; a phone.
3. The import of 2,000 flats and 5,000 residents was not repeated; I relied on the developer's timing test (green in my verify).
4. An import started in one tab while another admin changes a flat (clean check, then a conflict) answers 422 with the new check and saves nothing; this is the behaviour the design asks for.

## 6. What remains
- Developer (optional, Minor): BUG-11. Manager: read Observation 1 (AC-12.3) and decide the wording.
- Security tester next: import and export (zip bomb limits, formula injection in real files, file name in audit and response header, society isolation, role checks), SEC-4 and O-F3-9.
- Product owner: Q16 (Hindi and Marathi approval), Q-M2, Q-M1, Q17. DC-1 to DC-7 and F-002 AC-8.9 not passed.

## ▶ START NEXT AGENT (slice C and End)
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-003 slice C and End (T-C0, T-29 to T-35), `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: no Critical or Major defect is open |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing blocking: Q16 (drafts approval), Q-M2, Q-M1, Q17 |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-003 slice C and End** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, the top part of `04-test-report.md` (slice C and End), `03-dev-notes.md` section 12, `02-design.md` 3.7, 3.8, 5.5 and ADR-010, the last `HANDOFF.md` note. Branch `feature/F-003-society-structure`; use a new database, never `hsp`. Focus: import and export (zip bomb, formula injection, XXE in the xlsx XML, file name, audit content, society isolation, roles, parallel imports), T-C0 (SEC-4, O-F3-9), the CORS header `Content-Disposition`, the drafts not being loaded. Write the slice C and End part of `05-security-report.md`, then `plan-check` and `handoff` (next: manager).

---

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

## ▶ START NEXT AGENT (slices 0 and A, done earlier; slice B is below)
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

---

# Slice B (T-B0, T-19 to T-28): Test report
**Author:** tester · **Date:** 2026-12-13 · **Round 2 (re-check) build:** `df81922` (CI green: 49083940628) plus tester files · Round 1 build: `4d1ba62`

## Round 2 re-check: verdict PASS WITH MINOR ISSUES
Scope: only BUG-9, BUG-10, BUG-6, BUG-7 (BUG-5 stays open, backlog). New database `hsp_f003_recheck` (dropped after the run; never `hsp`).

- **0 Critical, 0 Major open.** BUG-9 and BUG-10 (Major) are fixed and checked as real tests; BUG-6 and BUG-7 (Minor) are fixed. **BUG-5 stays open, Minor, backlog** (end-preview over-warns for a family member who becomes the new owner; needs the new owner in the end-preview request).
- Round 1 content follows below as history; the verdict of round 1 (FAIL) is replaced by this one.
- Mobile: **jest only, no phone check** (DC-1 to DC-7 and F-002 AC-8.9 stay not passed).

| Bug | Round 2 result | Evidence |
|---|---|---|
| **BUG-9** (Major, AC-7.8) | ✅ fixed. The flat page shows "Added by QA Person 204 on 13-Dec-2026" under each person (web `HouseholdsSection`, mobile `HouseholdsSection`). **AC-7.8 says "the flat details or the people list": the flat details meet it** (the people list has no link data in the API and is not required). Note: the line also shows for people the admin added ("Added by Asha Patil"); true, harmless. The admin can still remove the person (Remove button on the same row) | e2e AC-7.8 passes with the `test.fail` marker removed (a real check); `T-B-flat3-added-by-1280/390.png`; web `HouseholdsSection.test.tsx`; mobile `Households.test.tsx` "shows who added a family member and when" (`Added by Asha Patil on 11-Dec-2026`, and none for a link without the name) |
| **BUG-10** (Major, AC-9.1) | ✅ fixed. My flat shows Active / Invited next to each person of my household (badge, same texts as the people list); the other household still shows only the primary name and masked number (AC-9.3 intact) | e2e AC-9.1 real check; `T-B-my-flat-status-1280/390.png` (QA Person 204 Primary Active, "Added By Owner" Invited); web `MyFlatScreen.test.tsx`; mobile test "shows the status of every person of my household" (`Active`, `Invited`) |
| **BUG-6** (Minor) | ✅ fixed, judged enough. The native control still shows `12/10/2026` in en-US, but the chosen day is written under the field as `10-Dec-2026` at once, follows a changed value, disappears when the field is cleared, and shows the existing date in "Correct dates". An Indian user sees "10-Dec-2026" before saving, so a month-first misread is caught. Residual: someone who never reads the line can still mistype in the browser's order; the API refuses other forms (400), never reads another day. All fields use the one `DateField`, so every field has it. Mobile keeps typed `yyyy-mm-dd` (no locale ambiguity) | new e2e test (below): move-in, move-out, owner since, transfer, move-out and end dialogs, correct dates, agreement start / end / police verified on, family move-in, My flat add family and remove, at 1280 and 390 px, no horizontal overflow; `T-B-date-hint-*-1280/390.png` (18 files), looked at |
| **BUG-7** (Minor) | ✅ fixed. Live probes (new DB): wing name 51 chars "Length must be between 0 and 50"; `/people?search=` and `/flats?search=` with 101 chars "between 0 and 100"; person name 1 char "between 2 and 100"; `PUT /me` name "between 2 and 100"; share certificate 31 chars "between 0 and 30"; floor -4 "Must be at least -3"; floor 201 "Must be at most 200"; society name `"  A  "` "between 2 and 150" (dev IT). No `{min}`, `{max}`, `{value}` left in any `fieldErrors` message; the remaining braces in `messages*.properties` are `{0}` arguments that the code fills. Hindi falls back to the English text for these keys (B-002) | live probes; `SecurityStructureIT` (two assertions) |
| BUG-5 (Minor) | open, backlog | `T-B-transfer-to-family-member-*`; assertions in `ResidentsTesterIT` and e2e unchanged |

**Test integrity:** `git diff 2ff51c7 df81922 -- web/e2e backend/src/test` shows only: two `test.fail` markers removed, two `shot` lines added, two assertions added in `SecurityStructureIT`. No assertion of mine was weakened or deleted.

### Round 2 regression
| Suite | Result |
|---|---|
| `./mvnw.cmd -B verify` | BUILD SUCCESS, 390 integration tests, 0 failed, 1 skipped (F-002 BUG-5) |
| shared / web / mobile `test` | passed (mobile 17 suites, 125 tests); lint, `format:check`, `typecheck` clean |
| Playwright, whole suite, new database, `web/README.md` steps | 65 passed, 0 failed |
| Playwright `residents-tester.spec.ts` after my new test (twice, with and without `E2E_SCREENSHOT_DIR`) | 9 passed |
| F-002 screenshot folders | unchanged (`git status` shows only `T-B-*` files of F-003 and my spec) |
| CI | see the commit line in `HANDOFF.md` |

### Round 2: automated test added
- `web/e2e/residents-tester.spec.ts`: `BUG-6: every date field of slice B shows the chosen day as 10-Dec-2026 (en-US, 1280 and 390 px)` (checks every `input[type=date]` of owners/new, transfer, family/new, tenancy/new, End, Correct dates, agreement dialogs and the resident's My flat add and remove; the hint changes with the value and is gone when the field is cleared; fit of the page width). Screenshots `T-B-date-hint-*` and the refreshed `T-B-*` are in the F-003 screenshots folder.
- No product code changed.

### Round 2: open items
- BUG-5 (Minor, backlog). Product owner: AC-10.4 wording vs two resident roles. B-002 Hindi and Marathi texts. DC-1 to DC-7 and F-002 AC-8.9 not passed. Slices C and End not built.

---
## Round 1 (history, build `4d1ba62`)

## Round 1 verdict (slice B): FAIL (replaced by round 2 above)
- **0 Critical, 2 Major, 4 Minor** defects (`F-003/BUG-5` to `BUG-10`). Two acceptance criteria are not met although the developer marked them done: **AC-7.8** (the admin does not see "added by <resident>") and **AC-9.1** (My flat does not show Invited / Active). Both Major (an AC is not met). They block the security round.
- Everything else of slice B works: the access-loss list is right on every ending, BR-11 (login ends at once on the last move-out) holds in the API and in the browser, US-10 nobody loses access, D-1 and D-2 hold, society B isolation holds on every new endpoint, two admins at once never give a 500, the 20 family limit holds under 26 parallel adds.
- All of T-B0 is fixed (SEC-1, SEC-2, BUG-1 to BUG-4; the text of the BUG-2 message is BUG-7). O-F3-6: the e2e flake was seen once more (BUG-8, test only).
- Mobile: **automated tests only (jest). No phone check was made and none is claimed** (DC-1 to DC-7 and F-002 AC-8.9 stay not passed).
- Slice C and End are not built and not tested.

## 1. AC coverage (slice B)
Screenshots are in `docs/features/F-003-society-structure/screenshots/` (`T-B-*`, 1280 and 390); I looked at each.

| AC | Test cases | Result | Evidence |
|---|---|---|---|
| AC-3.5 occupancy from links | TC-3.5-1 Owner-occupied, Rented, Vacant after add, move-out, transfer | ✅ | dev `FlatOccupancyIT`; `T-B-flat3-*`, `S-13-flat-*` |
| AC-4.4, 4.6 delete, filter | TC-4.4-1 delete with a current link refused 409, allowed after end; end-vs-delete race gives one winner | ✅ | `ResidentsTesterIT` |
| AC-4.7 history | TC-4.7-1 history endpoint, past residents block | ✅ | `T-B-flat1-history-*` |
| AC-5.x owners, transfer | TC-5.1 add owner, primary rules, `PRIMARY_MUST_CHANGE`; TC-5.2 transfer; TC-5.3 end-preview equals reality on 4 endings; TC-5.4 transfer to a current family member | ✅ with BUG-5 | `ResidentsTesterIT`, `T-B-transfer-*` |
| AC-6.x tenancy | TC-6.1 dates, police verification, co-tenant, move-out; TC-6.2 expired agreement badge | ✅ | `T-B-tenancy-new-*`, `S-13-flat-tenant-390.png` |
| AC-7.1 to 7.7 family | TC-7.x add by admin and by resident, limit 20 (26 parallel adds: 20 created, 6 `FAMILY_LIMIT`), dates | ✅ | `FamilyLinkIT`, tester IT, `T-B-family-new-*` |
| **AC-7.8 added by** | TC-7.8-1 resident adds a family member, admin opens the flat | **❌ BUG-9** | API sends `addedByName`, `addedOn`; no screen shows them (tester e2e) |
| **AC-9.1 My flat** | TC-9.1-1 label, wing, floor, type, area, relation, household with status | **⚠ BUG-10**: status not shown | `T-B-my-flat-owner-*`; tester e2e |
| AC-9.2, 9.3 | TC-9.2-1 own household with full numbers; TC-9.3-1 other household only primary name and masked number, nothing of other flats | ✅ | `T-B-my-flat-tenant-*` |
| AC-8.x people and links | TC-8.x flats from links, old label only while not linked; `sort=flatLabel`, old `flatLabel`, OWNER role on POST /people give 400 | ✅ | dev IT, live probes |
| AC-10.1 to 10.5 US-10 | TC-10.1 only exact matches (lower case, no spaces, `-`, `/`): `  A-302  `, `a/S/4`, `TOWER1 / 12`, `A-0302` match; `Flat 302, Wing A`, `A.302`, en dash, NBSP, `A`, `A_302`, `%`, null give none; TC-10.2 nobody linked without confirm; TC-10.3 committee roles kept; TC-10.4 two resident roles keep the first (note 2); TC-10.5 deactivated F-002 person stays deactivated; "Not linked" filter | ✅ | `ResidentsTesterIT`, `T-B-link-residents-odd-labels-*`, `T-B-people-not-linked-*` |
| AC-13.2, 13.8 matrix | TC-13.2-1 every slice B endpoint x 6 roles, role unions, 401 without login, invited admin | ✅ | `HouseholdPermissionMatrixIT` 4/4 |
| AC-13.3 | TC-13.3-1 resident sees only own flat(s); "You do not have access" on admin routes | ✅ | `T-B-resident-denied-*` |
| AC-13.5, 13.6 | audit rows hold no full numbers; society B admin gets 404 on every new endpoint, nothing changes | ✅ | `ResidentsTesterIT` |
| AC-13.7 texts | Hindi and Marathi for new keys missing (B-002) | ⚠ planned in End | |
| BR-8 | resident roles cannot be set by hand (400); committee roles stay manual | ✅ | tester IT |
| BR-11 | last move-out gives DEACTIVATED at once; session ends, refresh and access tokens give 401; admin who moves out keeps access; reactivation needs `reactivate:true` | ✅ | `T-B-after-move-out-login-*`, `T-B-login-after-deactivation-*` |
| D-1 | same body for every number not on the flat; `ALREADY_LINKED` only for someone on the same flat; no name, no id, nothing of other flats or societies | ✅ (note 3) | tester IT |
| D-2 | people search no longer finds by current flat label | ✅ | dev IT |
| Dates (IST) | API accepts only `yyyy-mm-dd`: `12/10/2026`, `10-12-2026`, `2026-12-1`, `2026-02-30`, empty, 1949-12-31, tomorrow IST give 400; 1950-01-01 and today fine | ✅ API; **BUG-6** web field | tester IT/e2e, `T-B-date-en-US-*` |

### T-B0 item by item
| Item | Result | Evidence |
|---|---|---|
| SEC-1 hidden characters in email | ✅ `PUT /society` email with ZWSP, RLO or TAB gives 400 on `email`; `PUT /me` ZWSP 400. A leading `=` is accepted (outside SEC-1; for the slice C export, O-F3-1) | live, `SecurityStructureIT` |
| SEC-2 constraint text in log | ✅ 16 parallel invites: 1 x 201, 15 x 409; log has no full number, no `Detail:`, no `Key (` | live, log |
| BUG-1 mid-word break at 390 px | ✅ `TB-1` and `WING012345` stay whole, long name wraps | `T-390-wings-390.png` |
| BUG-2 name `"  A  "` | ✅ 400 (message text: BUG-7) | live |
| BUG-3 lists at 390 px | ✅ flats and wings lists stack | `T-B-flats-390.png` |
| BUG-4 F-002 screenshots | ✅ full Playwright runs without `E2E_SCREENSHOT_DIR` left `docs/` unchanged | git status |
| O-F3-6 flake | ⚠ 5 full runs: 4 clean, 1 failed in `structure.spec.ts` (BUG-8) | logs |

## 2. Defects (slice B)
| ID | Severity | Where | Steps | Expected | Actual |
|---|---|---|---|---|---|
| **F-003/BUG-9** | **Major** | `web/src/components/households/HouseholdsSection.tsx` (`MemberRow`), mobile households | A resident adds a family member (`POST /my-flats/{id}/family`); admin opens `/flats/{id}` | AC-7.8: "added by <resident name>" with the date (flat and people list) | API returns `addedByName`, `addedOn`; no screen shows them. Dev notes 10.9 say ✅, but no test checks it |
| **F-003/BUG-10** | **Major** | `web/src/components/households/MyFlatScreen.tsx`, mobile `MyFlatScreen.tsx` | Resident opens My flat | AC-9.1: status Invited / Active of household people | Names and relations only |
| F-003/BUG-5 | Minor | end-preview (`HouseholdController`, only the scope in the request), `TransferForm`, `AccessLossSummary.tsx` | Transfer a flat, choose a current family member (or the same owner) as new owner | He is not listed as losing access | He is listed but keeps access (`T-B-transfer-to-family-member-1280.png`). Over-warning only |
| F-003/BUG-6 | Minor | web native `<input type=date>`; mobile `DateField` | Open move-out or transfer in an en-US browser | Date looks like the rest of the app (`10-Dec-2026`) | Shows `12/10/2026` (month first) for 10 Dec; an Indian user reads 12 October. Stored value is correct ISO. Mobile uses typed `yyyy-mm-dd` (clear, no picker). Suggest showing `10-Dec-2026` next to the field |
| F-003/BUG-7 | Minor | `PUT /society` name; `GET /flats?search=` and `/people?search=` over 100 characters | `search=` 101 letters | "between 2 and 150" style text | `"Length must be between {min} and {max}"` (params not filled; `FieldViolation(..., "validation.size")`) |
| F-003/BUG-8 | Minor (test) | `web/e2e/structure.spec.ts` after "Change the code" | Full run 2 | passes | `Open flat N-302` not found: the test left the page before the save finished. I added a wait for the dialog and new code (test-only); runs 3 and 4 clean |
| Observation | Cosmetic | link residents, flats list, flat page | | | Proposed flat "TB-2" sits next to the "Choose flat" input; flats list shows "Tenant:" with no value; move-in date has no label |

## 3. Automated tests added (slice B)
- `backend/src/test/java/com/hsp/flat/HouseholdPermissionMatrixIT.java` (4 tests): AC-13.2, 13.8 rows for every slice B endpoint.
- `backend/src/test/java/com/hsp/flat/ResidentsTesterIT.java` (17 tests): end-preview vs reality, BR-11, US-10 labels and deactivated person, society B, races, family limit, dates, D-1, audit. One asserts BUG-5 (turn it round when fixed).
- `web/e2e/residents-tester.spec.ts` (8 tests): BR-11 in the browser, BUG-5 on screen, dates, 390 px fit of every new screen (admin and resident), US-10 odd labels, `PersonPicker` with a deactivated person, and two tests for BUG-9 and BUG-10 marked `test.fail` (they pass while the gap exists; run with `E2E_KNOWN_GAPS=off` to see them fail; remove the marker when fixed).
- Test-only wait in `web/e2e/structure.spec.ts` (BUG-8). No developer test weakened or deleted.
- Screenshots `T-B-*`. The `T-B-date-en-IN-*` pair equals en-US (the browser control ignores the Playwright locale).

## 4. Regression (slice B)
| Suite | Run | Passed | Failed |
|---|---|---|---|
| `./mvnw.cmd -B verify` | 1 (developer's code) | 284 unit, 369 integration | 0 (1 skipped = F-002 BUG-5) |
| `./mvnw.cmd -B verify` | 2 (+19 mine) | 284 unit, 388 integration | 0 |
| `./mvnw.cmd -B verify` | 3 (+1 more) | 284 unit, 389 integration | 0 |
| shared / web / mobile `test` | 2 runs (mobile 2) | 352 / 133 / 123 (17 suites) | 0 |
| `pnpm lint`, `typecheck`, `format:check` | | clean | 0 |
| Playwright, new database, only `web/README.md` | run 1 | 62 | 0 |
| same database | run 2 | 61 | 1 (BUG-8) |
| same database, after the wait | runs 3 and 4 | 63; 65 (2 marked expected failures) | 0 |
| F-002 and other features' screenshot folders after full runs | | unchanged | |
| CI `4d1ba62` run 49037613522 | | success | |

## 5. Notes
1. **Dates.** Lists and details show `10-Dec-2026`; the entry control on web is the browser's native field (BUG-6); mobile types `yyyy-mm-dd`. The API stores exactly the ISO date and refuses other forms.
2. **Two resident roles.** The upgrade keeps the first of Owner / Tenant / Family and drops the rest; the screen says so and design 3.6 allows it, but AC-10.4 reads wider. Product owner to confirm.
3. **D-1.** `ALREADY_LINKED` also appears for a number on the other household of the same flat. It names nobody and nothing of other flats; accepted.
4. Two admins on one flat (primary owner, tenancy, end vs delete): one winner and a 409, never a 500.
5. A deactivated person in `PersonPicker` shows "This person was deactivated. Give access back."; the server refuses until it is ticked (`T-B-picker-deactivated-*`).

## 6. What remains
- Developer: BUG-9 and BUG-10 (Major), then BUG-5, 6, 7 (Minor, may go to backlog). Tester re-checks, runs the two e2e tests with `E2E_KNOWN_GAPS=off` and removes the `test.fail` markers.
- Slice C (T-29 to T-33) and End (T-34, T-35) not built.
- Not passed, untouched: DC-1 to DC-7, F-002 AC-8.9. Mobile screens tested with jest only.

## ▶ START NEXT AGENT (slice B, round 2)
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-003 slice B, `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: no Critical or Major defect is open |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-003 slice B** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, the slice B part of `04-test-report.md` (round 2), `03-dev-notes.md` sections 10 and 11, `02-design.md` and the last `HANDOFF.md` note. Work on branch `feature/F-003-society-structure`; use a new database, never `hsp`. Focus: the new household, transfer, end-preview, My flat and link endpoints, BR-11 session end, D-1 neutral answers, society isolation, the "added by" and member status fields (no personal data of other flats). Write the slice B part of `05-security-report.md`, then `plan-check` and `handoff` (next: manager).

---

## Rework re-check, round 2 (2026-12-17)
**Tester:** short re-check of the rework in `03-dev-notes.md` section 13 (manager C.5). Branch `feature/F-003-society-structure`, head `28750e4`, tree clean. **Verdict: PASS. 0 new defects; BUG-12 and BUG-13 confirmed fixed.**

| # | Check | Result | Evidence |
|---|---|---|---|
| 1 | CI green on the last commit | ✅ | `gh run list`: run **49909992698**, commit `28750e4` (head), CI, success. Jobs: `backend` success (3m26s), `frontend` success (2m14s), `e2e` success (7m9s). Earlier code commit `e23713d`: run 49903539551 success (after Docker Hub 429/401 retries, per dev notes 13.1) |
| 2 | BUG-12: two full Playwright runs, each on a NEW database | ✅ | Backend jar rebuilt from the branch (`mvnw package -DskipTests`), production web build, `next start :3000`. New empty databases `hsp_e2e_retest_1` and `hsp_e2e_retest_2` (never `hsp`), each set up with `pnpm setup:first-society`, backend restarted per run. Run 1: **72 passed (6.2m)**, exit 0. Run 2: **72 passed (5.9m)**, exit 0. No login-code / login-limit failure. The only "429" lines in the logs are the passing tests `fixround-tester.spec.ts` "a 429 on the renewal does not sign the person out" (tests 40, 41). Both databases dropped afterwards |
| 3 | BUG-13: test clock keeps the zone | ✅ | `./mvnw.cmd -B verify -Dtest=MutableClockTest -Dit.test=FlatExportIT -Duser.timezone=Asia/Kolkata`: MutableClockTest 2/2, FlatExportIT 6/6, BUILD SUCCESS. Same with `-Duser.timezone=UTC`: 2/2, 6/6, BUILD SUCCESS |
| 4 | AC-13.3 Hindi and Marathi texts loaded | ✅ | Key scan (own script) of `packages/shared/i18n/locales`: `en` 633 keys; `hi` 633 and `mr` 633, **0 missing, 0 extra, 0 `{{placeholder}}` mismatches, 0 empty, 0 values identical to English**. Server `messages_hi/mr.properties`: 142 keys each, 0 missing, 0 extra. Draft folders no longer exist. `vitest run i18n` in shared: 16/16 (same keys, placeholders, 95 percent Devanagari). `loaded-texts.spec.ts` (no raw `login.`/`common.`/`home.`/`menu.`/`roles.` keys on screen, greeting "नमस्ते, Asha Patil" / "नमस्कार, Asha Patil" with the name filled) passed in both runs. I looked at `screenshots/T-34-home-hi-1280.png` and `T-34-home-mr-390.png`: Devanagari everywhere, no raw key, no literal `{name}`, nothing cut off; data (society name, person) stays Latin |

**Limits of the check (not defects):** fresh screenshots of other screens (forms, login) in hi/mr were not taken; coverage is the full key and placeholder scan plus the home page in both languages. "लोग" for People is the approved text (a native reader may still prefer another word; product owner decision). The `SecurityStructureIT` audit-order flake reported by the developer (13.3) was not seen in this re-check (not run in full); it stays a Minor backlog item.

**New defects:** none. **Regression:** the 72 browser tests passed twice, `FlatExportIT` and `MutableClockTest` green in two time zones, i18n tests green. Full backend verify not repeated (test-only fix; CI run 49909992698 green).

**Cleanup:** `next start` (PID 27276) and the backend jars stopped; databases `hsp_e2e_retest_1`, `_2` dropped; `hsp` untouched.
