# F-012 Admin dashboard & reports: Manager review
**Author:** manager · **Date:** 2026-12-26 · **Mode:** C (final sign-off), round 1 · **Build:** `3ff9544` (product code `61e557b`)

## Verdict: SENT BACK → developer, one item (BUG-4)
**The feature does what was asked. It is not signed off, because its own tests are not reliably green.**
- `ReportSpeedIT`, a test of F-012, is red whenever an import test ran before it in the same process. CI 51978072673 on `3ff9544` is red for this reason, and so was my own run.
- It is a fault of the **test**. The exported files are whole (section 3).
- "Tests green" is a condition of the sign-off. Running CI again until the order happens to fit would hide it, and a merge would carry it to `housing_society_1`.
- No Critical or Major defect, no Critical or High finding. Nothing else has to be repaired now.
- **114 criteria: 111 met, 3 partly (AC-1.4, 11.1, 11.9), 0 not met.**

No pull request was opened.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: the plan row and all 8 entry conditions | Yes | 13 stories, 114 ACs; every figure defined with its source and its list |
| Architect | Yes | Yes: all 114 ACs in the design | Yes | One source per figure, one gate for exports; ADR-018 new |
| Developer | Yes: T-1 to T-28 in order, own commits | Yes | Yes | **Slip:** BUG-4, in the code since slice 4 (`87fc4ad`) at the latest |
| Tester | Yes | Yes: 114 rows, 12 tests of his own | Yes | Found the real cause of the red `NoticeTimingIT`. **Slip:** wrote that the raw data of the load run were not found; they are there |
| Security tester | Yes, with AC-2.6 | Yes | Yes | 20 tests, own hostile files. SEC-2 differs from AC-11.9, but the criterion stayed "pass" |

I compared the lists by script: requirements, dev notes and test report hold the same 114 criteria, the design names each, and every test class named in both reports exists.

## 2. Traceability
"Result" is the state of the criteria; BUG-4 concerns the test of the speed and size limits only.

| Request point | US | ACs | Tasks | Code / address | Tests (examples) | Result |
|---|---|---|---|---|---|---|
| Carry-over B-078 to B-080 | US-1 | 1.1 to 1.11 | T-1 to T-3 | `ci.yml`, `maven-download.sh`, `JvmTimeZone`, `NotificationStore` | `keys.test.ts`, `ZoneOrderCheck`, `NotificationStoreZoneIT` | PASS, 1.4 partly |
| Apache POI 6.0.1 checked again | US-2 | 2.1 to 2.7 | T-4 | `common.spreadsheet`, ADR-010 | `SpreadsheetTest`, `SpreadsheetSecurityTest` | PASS |
| Who sees which part | US-3 | 3.1 to 3.13 | T-9, T-12 to T-14 | `/dashboard/*`; S-59 | `ReportPermissionMatrixIT`, `reports.spec.ts` | PASS |
| Collection against pending | US-4 | 4.1 to 4.11 | T-5, T-10, T-15 | `BillingFigures`; `/reports/collections-expenses`; S-60 | `DashboardMoneyIT`, `ReportWorkedExampleIT` | PASS |
| Expense against income | US-5 | 5.1 to 5.9 | T-6, T-10, T-15 | `ExpenseFigures` | `CollectionsReportIT`, `ReportTesterIT` | PASS |
| Defaulters list | US-6 | 6.1 to 6.7 | T-5, T-13, T-21 | Dues list S-27, "Overdue only" | `DuesListIT`, `reports.spec.ts` | PASS |
| Complaint statistics | US-7 | 7.1 to 7.9 | T-7, T-10, T-15 | `ComplaintFigures`; `/reports/complaint-statistics`; S-61; V27 | `ReportComplaintsIT` | PASS |
| Excel | US-8 | 8.1 to 8.9 | T-16, T-19 to T-21 | `ReportFiles`, `DuesExportService` | `ReportFilesIT`, `DuesExportIT` | PASS |
| PDF | US-9 | 9.1 to 9.6 | T-17, T-19, T-20 | `PdfReportRenderer` | `PdfPageSetupTest`, `DuesExportIT` | PASS |
| Payments and expenses as Excel | US-10 | 10.1 to 10.7 | T-22 to T-24 | `/payments/export`, `/expenses/export` | `PaymentExportIT`, `ExpenseExportIT` | PASS |
| Safe exports | US-11 | 11.1 to 11.11 | T-18, T-26 | `ExportGate`, `ExportTries`; V28 | `ExportGateIT`, `HarmlessCellsCheck` | PASS, 11.1 and 11.9 partly |
| Phone | US-12 | 12.1 to 12.4 | T-25 | `DashboardScreen` (mobile) | `DashboardScreen.test.tsx`, `noExportOnThePhone.test.ts` | PASS by tests; **DC-16 not passed** |
| Protection, one source | US-13 | 13.1 to 13.10 | T-11, T-27 | build rules, row-level security | `OneSourceIT`, `RlsInventoryIT` | PASS |

### The criteria I judged myself
| AC | Decision |
|---|---|
| **1.4** | **Partly, accepted as it is.** A key missing in Hindi turns `translations.test.ts` red in the same step, not `keys.test.ts`. Nothing can slip through; no repair |
| **11.1** | **Partly.** The dangerous beginnings are harmless; one rare kind of text changes (BUG-1). B-082 |
| **11.9** | **Partly; the tester and the security tester had "pass".** The limits hold, but a file that needs more than 120 s ends in a server error (SEC-2). B-083 |
| **11.10** | **Met; it was "partly".** I worked the run out again from the raw samples: 192 samples in 977 s, longest gap 6 s, highest 1,391.1 MB (mark 1,540.8 MB), 1,454.1 MB with the file cache, no stop, no answer 500, no `OutOfMemoryError` in 159,540 lines, 148 of 148 files made with the largest allowed number of rows, mains power all the time |
| **12.4** | **Met as written** ("proven by automated tests"). DC-16, a real phone, stays open |

## 3. Evidence I checked myself
**Tests** (the feature's own, ADR-011; backend in a copy of the branch):

| Tests | Result |
|---|---|
| Backend unit tests and build rules | 277 of 277 |
| Backend with a real database, 34 classes | **164 of 165: `ReportSpeedIT` red** (BUG-4). Alone: green, 2 of 2 runs |
| B-080: `ZoneOrderCheck` in the time zone of India | 36 of 36 green |
| Shared, all | **1,012 of 1,013 in the first run:** `lint-rule.test.ts` needed more than its 30 seconds while the backend was being built beside it. Alone: green |
| Web, the folders of F-012 | 396 of 396 |
| Phone, the files of F-012 | 174 of 174 |

I ran no browser test, no server and no load test.

**CI:** 51975905371 on `544d180` green in all four jobs, first attempt. **51978072673 on `3ff9544`, which changed only documents, is red** in `backend-integration` (1 of 1,954); the other three jobs green. I did not run it again.

### BUG-4: why the test is red
| Shown | How |
|---|---|
| The error is the same in CI (Linux) and on this computer | "XML document structures must start and end within the same entity" in `ReportSpeedIT.listFile`, when the test opens the payments file |
| It depends on the order of the test classes | In three green CI runs `ReportSpeedIT` is number 21, before the first import test (109 to 111). In the red one it is number 196, after them (67 to 88) |
| The cause | `SpreadsheetReader` sets the limits of Apache POI (6 MiB) for the whole Java process when it is first used. The payments file has a sheet of about 25 MB. From then on POI gives `HarmlessCellsCheck` only the first part of it |
| **The file is whole** | I made files of 50,000 rows with `SpreadsheetWriter`, with and without the limits: same size to the byte, all 50,001 rows, closed correctly, read with Java's own zip reader. Only the reading with POI failed |
| No danger for the import | `SpreadsheetReader` counts the unpacked bytes itself and refuses above 6 MiB before POI opens the file. POI 5.5.1 behaves the same, so ADR-010 stays right |

**Read:** the controllers, `DashboardService`, both report services, `ReportFiles`, `ExportGate`, `ExportTries`, V27, V28, `SpreadsheetWriter`, the renderer, the changes to shared code (`HspRepository.inChunks`, paging, `NotificationStore`, purge job, settings), `ci.yml`, and the lines taken out of older tests: replaced by a shared helper, none loosened, none switched off. BUG-2 read in `DeliveryWorker`: the tester's cause is right.

**Seen:** 3 of the tester's pictures (dashboard in Hindi at 390 px and English at 1280 px, the year report in Marathi at 390 px): amounts whole, no raw key. The four "days overdue" rows add up to the Overdue figure (₹99,04,170.81). Month names stay English, as in earlier features.

## 4. Open items and decisions
| Item | Severity | Decision |
|---|---|---|
| **BUG-4** test depends on the order | Minor (test) | **Fix now**, section 7 |
| **BUG-2** message given up at once (F-010) | Minor | **B-081: first developer task of F-025**, before any F-025 code |
| **BUG-1 = SEC-1** character codes in Excel texts | Low | **B-082:** Phase 1 phase-end fix round |
| **SEC-2** file above 120 s | Low | **B-083:** same round |
| **BUG-3** large good picture refused (F-008/F-009), with the developer's item "heavy pictures beside exports" | Minor | **B-084:** same round |
| **SEC-5** flat export without a limit for each hour (F-003) | Low | **B-085:** same round, with B-083 |
| **SEC-3** export places shared by all societies | Low | **B-004**, before any server that others can reach |
| **SEC-4** CI jobs not required | Low | **B-088:** product owner, a setting on GitHub |
| INFO-1 README line about CSV · INFO-2 400 instead of 409 · INFO-3 a 31st file with two servers | Info | B-082 · B-087 · accepted |
| Maven cache (rest of B-078) | Low | **B-086:** F-025, right after B-081 |
| Bills list at 390 px; the line of AC-6.4 on the phone's dues list | Low | **B-087:** phase-end fix round |
| Phone's title "Pending dues" with "Overdue only" | not a defect | I agree with the tester: the requirements (section 6) put the changed heading on the web |
| Request limit for the dashboard and report addresses; proxy limit above 120 s | — | **B-004** |
| DC-16 | not run | **B-007** |

**Closed:** B-078, B-079 and B-080 (evidence in the plan; in force after the merge), and three risks: Apache POI 6.0.1, memory with exports, time of the backend job.

The four `knownGap_` tests stay until B-082, B-083 and SEC-3 are done; then they are turned round.

## 5. Not run by anybody
A real phone (DC-16, **not passed**), Microsoft Excel, two real servers, a 120-minute load run with exports (not asked for: the upload path did not change).

## 6. For the product owner
1. **The repository is public.** The plan says private (2026-12-10). Everybody can read the code and the security reports. Keep it public, or make it private? No setting was changed.
2. **Required CI jobs (B-088):** require `backend`, `backend-integration`, `frontend`, `e2e` before a merge. On the free plan GitHub enforces this only while the repository is public.
3. **`Claude outputs/F-012.1-requirements.md`** (bank statement upload) quotes you as wanting it after F-012. It is not in the plan and was not touched. Is it planned, and before or after F-025? My advice: F-025 first, because nobody can log in to a real server without it, and F-012.1 needs two real statements from you.
4. **Defaults Q1 to Q23: applied, product owner to review; none is approved.** First Q1 to Q5, Q11, Q13:

| # | Question | Default |
|---|---|---|
| **Q1** | What is "income"? | Money received from flats; billed stands beside it |
| **Q2** | Who sees which part? | Society Admin all; Treasurer money; Committee member complaints; residents nothing |
| **Q3** | Do Committee members see collection totals? | No |
| **Q4** | Who is a defaulter? | Every flat with dues past the due date, from ₹0.01 and day 1; the page says the committee decides |
| **Q5** | Who exports the defaulters list, with what? | Society Admin and Treasurer; owner's name and amounts, no mobile number, no e-mail |
| Q6 | Periods | A month or a financial year, 60 months back |
| Q7 | Month of a bill | The bill date |
| Q8 | "Pending" | As of today only |
| Q9 | Language of files | English labels |
| Q10 | Formats | Excel and PDF, no CSV |
| **Q11** | Which lists can be exported? | Dues, payments, expenses; not complaints, not bills |
| Q12 | Phone | Dashboard only; reports and files on the web |
| **Q13** | Monthly summary by e-mail? | No |
| Q14 | Charts? | No, figures and tables |
| Q15 | Place of the dashboard | Own menu item; home page unchanged |
| Q16 | Complaint statistics | Counts only, no names, nothing per handler |
| Q17 | Residents see figures? | No |
| Q18 | Other income, such as bank interest | Not included; the report says so |
| Q19 | Limits | Payments 366 days and 50,000 rows; expenses one year and 20,000; PDF 2,000 rows; one file at a time, 30 an hour |
| Q20 | Hindi and Marathi texts | Drafts (B-024) |
| Q21 | Audit row | For every file |
| Q22 | Files at once on a server | 2; the next person waits up to 10 seconds, then "try again in a minute" |
| Q23 | "Financial year" filter on expenses | Yes, on the web |

## 7. Fix list (developer)
1. **BUG-4.** Make the large-file check of the tests independent of what ran before it.
   - **Where:** `HarmlessCellsCheck` (`each`, and the check with the same way of reading above it), used by `ReportSpeedIT`; look at every other test that opens a written file with POI.
   - **How:** your choice, for example lift the limits only while the helper reads and put them back, or read the sheet without POI. **Test code only.** The limits in `SpreadsheetReader` stay, and the import tests must still run under them.
   - **Not allowed:** a fixed order of the classes, a smaller file, a skipped or repeated test.
   - **Proof:** a test in the normal build that uses `SpreadsheetReader` first and then reads a sheet above 6 MiB with the helper; red before the repair, green after it. `ReportSpeedIT` behind an import test: green. CI green in all four jobs.
   - **Records:** "Rework 1" in `03-dev-notes.md`, the registry row of `HarmlessCellsCheck`, one sentence in ADR-010 that these limits hold for the whole Java process.

**Afterwards:** Manager, round 2: only BUG-4 and the CI run of the last commit, then sign-off and pull request. No new tester or security round if only test code changes.

## 8. Plan update
Status **"Rework – developer"** · B-078 to B-080 closed · B-081 to B-088 added · B-004, B-007 and F-025 extended · Phase 1 phase-end checks extended, none marked as passed · risks updated. Next feature after the sign-off: F-025, unless the product owner decides otherwise (section 6, point 3).

My working files are in `C:\Users\suraj.mane\AppData\Local\Temp\claude\s\739431952496\scratchpad\mgrF012\`. Keep `t26` beside it (raw data of the load run) until the sign-off.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework, BUG-4 only) |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` section 7 describes the one item, status "Rework – developer" |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. When it suits you: section 6 of the review (public repository, F-012.1, required CI jobs, defaults Q1 to Q23, none approved) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 3 and 7) → `backend/src/test/java/com/hsp/common/spreadsheet/HarmlessCellsCheck.java`, `backend/src/test/java/com/hsp/report/ReportSpeedIT.java`, `backend/src/main/java/com/hsp/common/spreadsheet/SpreadsheetReader.java` → the latest note in `HANDOFF.md` (manager → developer).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Rework – developer", no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: repair BUG-4 as section 7 of the review says (test code only) → a new part "Rework 1" in `03-dev-notes.md`, committed and pushed on the feature branch, CI green in all four jobs.
> 5. Focus on: BUG-4 only. Watch out: do not change the limits in `SpreadsheetReader`, do not fix an order of the test classes, do not skip or shrink the test; show it red before and green after with an import test first. If you find that product code must change, stop and report to the Manager. A red `NoticeTimingIT` is B-081: run the failed job again once and say so.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, final review round 2, who then opens the pull request; no tester or security round when only test code changed).
