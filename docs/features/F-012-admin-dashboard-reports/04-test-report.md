# F-012 Admin dashboard & reports: Test report
**Author:** tester · **Date:** 2026-12-26 · **Build/commit:** code `61e557b`, tester tests `9228592` · **Round:** 1 (full)

## Verdict: PASS WITH MINOR ISSUES
0 Critical, 0 Major, 3 Minor. BUG-2 and BUG-3 are in older code (F-010, F-008/F-009), not in F-012.

**114 ACs: 110 pass · 3 partly (AC-1.4, 11.1, 11.10) · 0 fail · 1 not run (AC-2.6, the security tester's part).** The check on a real phone (DC-16) was not made and is **not passed**.

## 1. AC coverage
How to read "Evidence": **own** = made or run by me: `ReportTesterIT` (RT, 12 new tests), a live server with 50,000 payments, 20,000 expenses and 10,000 flats (LIVE), the browser flow on my own servers (WEB), the files opened with another reader (openpyxl, PDFBox). **CI** = the developer's test, read by me against the AC and green in CI.

### US-1 and US-2
| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1-1 limits in `ci.yml` | review | ✅ | own: `backend` 30 minutes; `frontend` 20 and `e2e` 30 not changed |
| 1.2 | TC-1.2-1 download step, test step | review | ✅ | own: `maven-download.sh`, 3 tries; the test step runs once, offline. Seen: my red test stayed red |
| 1.3 | TC-1.3-1 split, same tests | review | ✅ | own: every test in one of two jobs; dev notes hold the times and the counts |
| 1.4 | TC-1.4-1 a Hindi key taken away; TC-1.4-2 limit, one list | own copy | ⚠️ partly | `keys.test.ts` stays green (5 of 5); `translations.test.ts` of the same run turns red and names `dues.overdueOnly`. See 5.5 |
| 1.5 | TC-1.5-1 ten runs beside another run | own | ✅ | 10 of 10 green while the 1,013 shared tests ran |
| 1.6, 1.7 | TC-1.7-1 the order with the JVM in Asia/Kolkata | own | ✅ | `ZoneOrderCheck` with `-Pzone-ist`: 36 of 36; command in the README. The red order before the fix was not repeated |
| 1.8, 1.9 | TC-1.8-1 the list; TC-1.9-1 the changed store | review, CI | ✅ | own: diff of `NotificationStore` changes only how a time is written; `NotificationStoreZoneIT` |
| 1.10 | TC-1.10-1 order of commits | review | ✅ | own: T-1 to T-4 and CI 51915860952 (green) come before `0c991c4`, the first commit after them |
| 1.11 | TC-1.11-1 diff of all old tests | review | ✅ | own: no test removed, skipped or made weaker (5.3) |
| 2.1, 2.3, 2.4, 2.7 | TC-2.x existing spreadsheet, rule and import tests | CI | ✅ | unchanged tests green; scan green |
| 2.2 | TC-2.2-1 the six beginnings, read back | CI, own | ✅ | `SpreadsheetTest`; LIVE with openpyxl. Another kind of text fails: BUG-1 |
| 2.5 | TC-2.5-1 remark in ADR-010 | review | ✅ | own |
| 2.6 | — | — | not run | security tester |

### US-3 to US-7
| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 3.1 to 3.4 | TC-3.x six roles, unions, fields in the answer | API, WEB | ✅ | own: RT `aRoleThatWasTakenAwayWorksNoMore`; WEB; CI: `ReportPermissionMatrixIT` |
| 3.5 | TC-3.5-1 Owner; TC-3.5-2 no login | API, WEB | ✅ | own: RT `withoutALoginNothing`, WEB; CI: `menu.test.ts` |
| 3.6 | TC-3.6-1 each address, each role | API | ✅ | CI: matrix; own: code read, one permission per address, checked before a second figure |
| 3.7 | TC-3.7-1 future month, too old, nonsense | API | ✅ | own: RT `madeUpValuesAreRefusedAndLeaveNoTrace`; LIVE (400) |
| 3.8 | TC-3.8-1 turn of the year in India | API | ✅ | CI (runs in UTC): `ReportPeriodTest`, `period.test.ts`; own: RT `theTurnOfTheFinancialYear`, `theLeapDay` |
| 3.9 | TC-3.9-1 every link pressed | WEB | ✅ | own run of `reports.spec.ts`: 21 links of the dashboard, 11 of the statistics |
| 3.10, 3.11 | TC-3.10-1 after a change; TC-3.11-1 empty society | API | ✅ | CI: `OneSourceIT` second round, `DashboardMoneyIT` |
| 3.12 | TC-3.12-1 one part fails | unit | ✅ | own local run: `DashboardScreen.test.tsx` |
| 3.13, 7.9 | TC-3.13-1 size of the AC | API | ✅ | CI: `ReportSpeedIT` |
| 4.1 to 4.7 | TC-4.x figures against my own SQL over the tables | API | ✅ | own: RT `theFiguresAreTheSumsOfTheTables`; WEB |
| 4.8, 5.3 | TC-4.8-1 the two lines | WEB | ✅ | own: seen on the pictures (en, hi, mr) and in the files |
| 4.9, 5.5 | TC-4.9-1 rows, total = sum of the rows | API, WEB | ✅ | own: RT; WEB |
| 4.10 | TC-4.10-1 31 March and 1 April | API | ✅ | own: RT `theTurnOfTheFinancialYear` |
| 4.11, 5.7 | TC-4.11-1 worked examples | API | ✅ | CI: `ReportWorkedExampleIT`, numbers compared with the AC |
| 5.1, 5.2, 5.4, 5.6, 5.9 | TC-5.x spent, waiting, difference, categories | API, WEB | ✅ | own: RT; pictures: −₹58,450.25 = 5,000.50 − 63,450.75 |
| 5.8 | TC-5.8-1 only one of two permissions | unit | ✅ | CI: `DashboardServiceTest`; code read |
| 6.1 to 6.3 | TC-6.x four rows add up; press | API, WEB | ✅ | own: RT, WEB (6 + 6 + 6 + 6 = 24 flats; the amounts add up to ₹99,04,170.81) |
| 6.4 | TC-6.4-1 heading and line | WEB | ✅ | own: pictures. Phone list: 5.4 |
| 6.5 to 6.7 | TC-6.5-1 no owner, sold flat; TC-6.7-1 403 | API | ✅ | CI: `DuesListIT`, `BillingPermissionMatrixIT` |
| 7.1 to 7.5 | TC-7.x numbers, periods, 11 categories | API, WEB | ✅ | own: RT, WEB, picture of S-61; CI: `ReportComplaintsIT` |
| 7.6 | TC-7.6-1 no name, no amount in the answer | API | ✅ | own: RT `theStatisticsNameNoResidentAndNoAmount` |
| 7.7 | TC-7.7-1 23:50 and 00:10 | API | ✅ | CI in UTC: `ReportComplaintsIT` |
| 7.8 | TC-7.8-1 Treasurer | API | ✅ | CI: matrix; code read: one place counts |

### US-8 to US-13
| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 8.1, 8.2, 8.5 | TC-8.x file against the answer | API, LIVE | ✅ | own: RT; no formula in 5 files (about 890,000 cells) |
| 8.3, 8.4, 8.7, 8.8 | TC-8.3-1 all rows; no numbers of people | API, LIVE | ✅ | own: 10,000 rows; CI: `DuesExportIT` |
| 8.6, 8.9 | TC-8.6-1 names of the files, English labels | LIVE | ✅ | own: 8 names seen |
| 9.1, 9.2, 9.6 | TC-9.x look of the PDF | LIVE | ✅ | own: rendered; Devanagari readable, ₹15,54,260.00, last line there |
| 9.3 | TC-9.3-1 HTML in a name | API | ✅ | CI: `DuesExportIT`; own: no link in 167 pages |
| 9.4 | TC-9.4-1 2,000 flats | LIVE, CI | ✅ | own: 167 pages, each with headings and number; 18.9 s on this laptop. The limit of 20 s is for the CI machine, where `ReportSpeedIT` is green |
| 9.5, 10.5 | TC-9.5-1 one row more | API | ✅ | CI with the real limits |
| 10.1 | TC-10.1-1 0, 365, 366, 367 days apart, no days | LIVE | ✅ | own: 366 apart accepted, 367 refused, no days refused |
| 10.2 | TC-10.2-1 50,000 payments added up | LIVE | ✅ | own: ₹7,43,55,377.00 = total row = database; reversed: CI |
| 10.3, 10.4 | TC-10.3-1 20,000 expenses added up | LIVE | ✅ | own: ₹1,16,51,450.00 = total row = database |
| 10.6, 10.7 | TC-10.6-1 roles; the rules for these files | API | ✅ | CI: three matrices; own: LIVE |
| 11.1 | TC-11.1-1 the listed beginnings; TC-11.1-2 `_x003D_1+1` | API, LIVE | ⚠️ partly | listed ones: text, unchanged, quoted. The second: **BUG-1** |
| 11.2 | TC-11.2-1 csv; pdf where not offered | LIVE | ✅ | own: 400 |
| 11.3 | TC-11.3-1 one row per file, codes only; none when refused | API, LIVE | ✅ | own: 8 files, 8 rows, read; RT `madeUpValues…`, `manyPressesAtOnce` |
| 11.4, 11.6 | TC-11.6-1 nothing kept, no address for later | review, CI | ✅ | code read; `ExportGateIT` |
| 11.5 | TC-11.5-1 names of another society; headers | API, LIVE | ✅ | own: RT `namesOfAnotherSocietyInTheAddress`; `no-store`, `nosniff` |
| 11.7 | TC-11.7-1 20 presses at once; same person again | API, LIVE | ✅ | own: 200 or 409 with the text |
| 11.8 | TC-11.8-1 the 31st file, all kinds mixed | API | ✅ | own: RT `theThirtyFirstFile`: 429; refused ones do not count |
| 11.9 | TC-11.9-1 two largest and a third person | LIVE | ✅ | own: the third gets 429 "The server is making other files" after 10.0 s; a list beside them answers in 0.5 s. See 5.2 |
| 11.10 | TC-11.10-1 the record of the run | review | ⚠️ partly | the developer's record meets the marks (1,391.1 MB of at most 1,540.8 MB; no 500). **Not repeated by me** (about 2 GB free memory, 4 GB needed), and its raw data were not found |
| 11.11 | TC-11.11-1 the log | LIVE | ✅ | own: kind, rows, time and size only |
| 12.1 to 12.3 | TC-12.x parts, links, no export | unit | ✅ | own local run: 126 phone tests; tests only |
| 12.4 | TC-12.4-1 390 px, three languages | unit | ✅ by tests | the AC asks for automated tests; **DC-16 is open and not passed** |
| 13.1 | TC-13.1-1 two societies | API | ✅ | own: RT; CI |
| 13.2 | TC-13.2-1 the new table | CI | ✅ | V28 read: row security, policy, grants; `RlsInventoryIT` |
| 13.3 | TC-13.3-1 six roles and unions | API | ✅ | CI |
| 13.4 | TC-13.4-1 large sums | API | ✅ | own: RT `largeSumsLoseNoPaisa` |
| 13.5 | TC-13.5-1 my own sums beside the developer's | API | ✅ | own: RT; `OneSourceIT` |
| 13.6 | TC-13.6-1 three languages | unit | ✅ | own local run; drafts (B-024) |
| 13.7, 13.8 | TC-13.7-1 54 pictures | WEB | ✅ | own run made all 54; I looked at the dashboard (hi 390, en 1280), S-60 (mr 390) and S-61 (en 1280) |
| 13.9 | as 1.11 | review | ✅ | own |
| 13.10 | TC-13.10-1 | WEB | ✅ | own run: 6 of 6 |

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | A typed text such as `_x003D_1+1` becomes `=1+1` in the Excel file, without the quote prefix | Record a payment with the remark `_x003D_1+1`, export the payments, read cell "Remark" with Apache POI | The typed characters (AC-11.1) | POI reads `=1+1`, not quoted; `Flat _x0041_ paid` becomes `Flat A paid`. In xlsx, `_xHHHH_` stands for a character. It stays a text cell and nothing is worked out when it is opened, hence Minor. openpyxl shows it as typed; not tried in Excel. Also in the flat export of F-003 | `backend/src/main/java/com/hsp/common/spreadsheet/SpreadsheetWriter.java`. Idea: write `_xHHHH_` as `_x005F_xHHHH_` |
| BUG-2 | Minor (F-010, older) | A push or e-mail is sometimes given up at once with "no answer from the provider in time" and is never sent again | Many sends; seen in CI 51966547012 in `NoticeTimingIT`. Alone: 6 million calls of `SendTask` gave 5 false time-outs, the longest after 0.25 ms, with a limit of 10 s | A call is given up only after `send-wait` (30 s) | `call()` sets the state STARTED first and `startedAt` one line later. If the waiting thread looks in between, `startedAt` is 0 and the time seems used up. The delivery is marked FAILED and not tried again. With the two lines the other way round: 0 in 6 million | `backend/src/main/java/com/hsp/notification/delivery/DeliveryWorker.java`, `SendTask.call` / `await` |
| BUG-3 | Minor (F-008/F-009, older) | A good, very large picture is refused as "cannot be read" when reading takes longer than 6 s | Upload `budget420` (50 megapixels, progressive) straight to the API | Accepted, or "please try again" | "Cannot be read". See 5.1 | `ImageCleaner`, time limit |

**Why BUG-2 is not Major:** very rare (2 of 22 finished CI runs of this feature, 1 of 6,001 pushes in each), the entry in the person's inbox is there, and it is not made by F-012. **It should be repaired before F-025**, which sends login codes by e-mail, if codes use this way; and it will turn CI red again.

## 3. Automated tests added
`backend/src/test/java/com/hsp/report/ReportTesterIT.java` (12 tests, green locally and in CI). No test was changed. For BUG-1 and BUG-2 no red test was committed; the steps are above.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend unit | CI 51966547012 (`9228592`) | 1,451 | 0 |
| Backend integration | the same, first try | 1,944 of 1,946 (1 skipped, as before F-012) | **1: `NoticeTimingIT` = BUG-2** |
| Backend integration | the same, second try, same commit | 1,945 of 1,946 (1 skipped) | 0 |
| Shared, web, phone | the same | all (434 phone) | 0 |
| Browser | the same | 124 | 0 |
| Shared, all | local | 1,013 | 0 |
| Web, seven folders of F-012 | local | 276 | 0 |
| Phone, 10 files of F-012 | local | 126 | 0 |
| Browser, F-012 | local, own servers | 6 | 0 |
| Order of tests in Asia/Kolkata | local | 36 | 0 |

## 5. Notes / observations
### 5.1 Good pictures refused beside large exports
- **The cause is proven now.** The same file under the same load, only the limit changed:

| Picture | Computer idle, 6 s | 12 busy threads, 6 s | 48 busy threads, 6 s | Any load, 600 s |
|---|---|---|---|---|
| Phone photos 1 and 3 | accepted | accepted | accepted | accepted |
| Phone photo 2 | accepted, 3 s | accepted | **refused** | accepted |
| 25 megapixels, progressive | accepted, 5.4 s | once refused, once accepted | **refused** | accepted |
| 50 megapixels, progressive | **refused**, 6.4 s | **refused** | **refused** | accepted, 9 to 36 s |

- **Not a regression of F-008/F-009:** F-012 did not touch the reading of pictures, the 50-megapixel one is refused without any export, and F-009 had such refusals too. F-012 adds a new way to keep the processor busy.
- **Unlikely in real use:** web and phone make a picture smaller before they send it, so 25 or 50 megapixels arrive only when the browser cannot do it or somebody calls the API directly. In the load run no phone photo was refused with this text. It needs two of the largest files at the same time, without a pause.
- **Severity Minor, backlog.** Ideas: an own text with "please try again" for the time limit; one export at a time on a small server.

### 5.2 Does a time-out cut an export of 55.4 s?
**No, nothing in HSP does.** The server's limit for one export is 120 s, the web client has none, and there is no proxy in the repository. On my live server the same file took 23.7 s, and two at once about 21 s each. Two notes, both Low:
- **For deployment (B-004):** a proxy often gives up after 60 s without data, and HSP sends the first byte when the file is ready. Its limit must be above 120 s.
- After 120 s the person would get the general error 500 instead of a clear text (read in the code, not run).

### 5.3 The two changed tests
- `ComplaintPermissionMatrixIT`: nothing lost. The report addresses with "complaint" in their path are held by the same check in `ReportPermissionMatrixIT`, and a build rule asks every address for a permission.
- `PageLimitWalkIT`: a small gap, closed. It left out every address marked as a file; a list marked so by mistake would have escaped. My test holds that exactly the three file addresses carry the mark and that they ignore page and size.

### 5.4 The phone's title "Pending dues" with "Overdue only"
**Not a defect.** Requirements section 6 puts the changed list (S-27) on the web, and the phone's dashboard has the heading and the line. A suggestion for the backlog (Low): the same line on the phone's list.

### 5.5 AC-1.4 and AC-12.4
- **AC-1.4: partly, not a defect that blocks.** A missing key cannot slip through: the neighbouring test in the same CI step finds it. Only the file named in the AC is not the one that turns red, and it was so before. The Manager may accept it as it is.
- **AC-12.4: passed as written** ("Proven by automated tests"). The developer's "partly" is about DC-16, which stays open.

### 5.6 `NoticeTimingIT`
**Not a slow computer, but a fault in the product (BUG-2).** The dev notes say the push "was waiting for its next try"; it was given up for good. In CI the "time-out" came about 0.03 s after the sending began. F-012 did not cause it: its only change in this package is how a time is written.

### 5.7 Not run
AC-2.6; the load run of AC-11.10; a real phone (DC-16); Microsoft Excel; the red order of AC-1.7 before the fix; no full local run (CI is the full run).

New business questions: none. New defaults: none. Q1 to Q23 stay "Default applied, product owner to review".

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: verdict PASS WITH MINOR ISSUES, status "Testing done", no Critical or Major defect |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012) → `01-requirements.md` (section 4a, US-2, US-11, US-13) → `02-design.md` (sections 3, 7, 10) → `docs/decisions/ADR-010`, `ADR-018` → `04-test-report.md` (section 2, 5) → the latest note in `HANDOFF.md` (tester → security-tester).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Testing done", `04-test-report.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: the security test of F-012, with AC-2.6 (repeat AC-2.1 and AC-2.2 with your own files) → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: AC-2.6; BUG-1 (`_x003D_...` in Excel files: judge the risk, also for the flat export of F-003); who sees what on every address and file (AC-3.2 to 3.6, 11.5, 13.1 to 13.3); limits of exports (AC-11.7 to 11.9); audit rows and log without names (AC-11.3, 11.11). Reuse: `ReportSupport`, `ReportTesterIT`, `HarmlessCellsCheck`, `PoisonedDocument`. Watch out: `NoticeTimingIT` can turn CI red by BUG-2 (F-010); DC-16 is never reported as passed; do not touch the user's containers and ports.
> 6. Business defaults Q1 to Q23 are applied, not approved. A new question gets the recommended default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, or `developer` when a Critical or High finding exists).
