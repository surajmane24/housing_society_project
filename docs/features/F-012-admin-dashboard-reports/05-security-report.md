# F-012 Admin dashboard & reports: Security report
**Author:** security-tester · **Date:** 2026-12-26 · **Build/commit:** product code `61e557b`, my tests `544d180` · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, 0 Medium, 5 Low, 3 Info. Nothing blocks the sign-off (ADR-008). I changed no product code.

**AC-2.6: ✅ met** (section 3). With it, of the 114 ACs: **111 pass, 3 partly (AC-1.4, 11.1, 11.10), 0 fail, 0 not run.** The check on a real phone (DC-16) was not made and is **not passed**.

How to read "proof": **run** = I made it happen; **read** = seen in the code only; **reasoned** = a conclusion, neither run nor directly visible.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | Run: 14 requests (10 addresses, their formats) by six roles, against a table I typed from requirements 4a, not from `RolePermissions`. Exactly 200 or 403; HEAD, POST and a trailing slash give nothing either. Read: every query of the exports uses the society filter, with row-level security behind it. Ids of another society: the tester's `ReportTesterIT`, read, green in CI |
| 2 | Authentication | Pass | Run: after the session has ended, the same token gets 401 on every figure and file |
| 3 | Injection | Pass with risks | Run: SQL text in search, sort, wing and year: 200 or 400, no extra header. Excel cells: SEC-1. PDF: read, plus the developer's tests |
| 4 | Input validation / mass assignment | Pass | GET with scalar values only. INFO-2: two odd values answer 409 instead of 400 |
| 5 | Sensitive data / PII / secrets | Pass | The dues file: section 2.4. The secret scan of CI is green |
| 6 | Payments | N/A | No payment is made or changed; F-012 only reads |
| 7 | File uploads | Pass | No new upload. The spreadsheet reader was attacked again: section 3 |
| 8 | Rate limiting | Pass with risks | The limits hold; SEC-2, SEC-3, SEC-5 |
| 9 | Headers, CORS, mobile token storage | Pass | `no-store`, `nosniff`, attachment. No change of CORS or token storage. The phone has no export |
| 10 | Dependencies | Pass | Run: osv-scanner 2.7.1 on a list I made from the current `pom.xml`: 167 packages, no issue. `pnpm audit`: none known. SEC-4 |
| 11 | Audit trail | Pass | One `EXPORT` row for each file, codes only. A failed export leaves only a log line |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-1 (= BUG-1) | Low | `_x003D_1+1` typed into a free text is read as `=1+1` from the Excel file, without the quote prefix | Run, through the API and in LibreOffice 26.2: section 2.1 | In `SpreadsheetWriter`, write `_xHHHH_` as `_x005F_xHHHH_`. That covers F-012 and the flat export of F-003 |
| SEC-2 | Low | A file that needs more than 120 s ends in a general 500 and is not counted | Run with the limit set to 2 s and the payment table locked: 500 `INTERNAL_ERROR` after 2.0 s, no count, no audit row; three in a row are accepted. Differs from AC-11.9 ("never ends in a server error") | Catch the time-out in `ExportGate`: own code and text ("Please choose a shorter period"), and count the try |
| SEC-3 | Low | The two places of a server are shared by all societies | Run: two people of society A hold both places, a person of society B gets 429 `EXPORT_SERVER_BUSY` | At most one place for one society; or decide it with the number of servers (B-004) |
| SEC-4 | Low | GitHub does not require the CI jobs for a merge | Run (read-only question to GitHub): the active rule of `housing_society_1` asks for a pull request, 0 approvals and **no status check**. After the split of B-078 a red `backend-integration` is one more thing a person must see | Repository owner: require `backend`, `backend-integration`, `frontend`, `e2e`. The repository is **public** today; the note of 2026-12-10 in the plan ("private, free plan") no longer fits, so the rule should be available now |
| SEC-5 | Low (F-003, older) | The flat export, which holds full mobile numbers, does not pass the new gate | Read: `FlatExportService` does not call `ExportGate`: no 30 an hour, no "one at a time", no place. It does leave an audit row with counts | Send it through the gate, or give it the same hourly count |
| INFO-1 | Info | A file saved as CSV by a person loses the protection of **every** text | Run in LibreOffice: section 2.1 | None in the code. One line in the README; keep "no CSV export" (AC-11.2) |
| INFO-2 | Info (older) | A zero byte in the search of payments, and a year of 9 digits, answer 409 "conflict" | Run; the payments list does the same | 400 for both |
| INFO-3 | Info | With two servers a 31st file may slip through | Reasoned: the count is read in the snapshot that begins just before the lock of the person. A window of milliseconds, one file more | None |

### 2.1 SEC-1 / BUG-1: what the risk is
**Low.** The text stays a text cell and nothing is worked out on opening.
- **Who can type it:** only the committee. Open fields: payment remark, "Received from", bank; expense description, bill number, payment reference (read); share certificate number of a flat (F-003). The names of people, wings, vendors and the society must start with a letter or a digit, so **a resident cannot plant it** (a person's name `_x003D_1+1`: 400, run).
- **What a spreadsheet program makes of it**, tried with LibreOffice 26.2 on real files of the payments and the flat export:

| Step | `_x003D_1+1` (BUG-1) | `=1+1` (protected) |
|---|---|---|
| Open the file | text `=1+1` | text `=1+1` |
| Save again as `.xlsx` | text, no prefix | text, **the prefix is lost too** |
| Save as CSV | `=1+1` | `=1+1` |
| Open that CSV (LibreOffice, from the command line) | **formula** | **formula** |

- So BUG-1 adds nothing to the CSV way: that danger exists for every text (INFO-1). What it adds: the typed characters change (`Flat _x0041_ paid` becomes `Flat A paid`), and a person who edits the cell in Excel and presses Enter could turn it into a formula (**reasoned**).
- **Microsoft Excel was not run.** That it reads the code the same way follows from the file format.
- **Flat export of F-003:** the same writer, the same result (run with a share certificate number set in the database).

### 2.2 The limits as protection against overload
**Good enough for sign-off.** They hold where they count: memory (2 at once), one person (1 at once, 30 an hour) and rows.
- **What one person can do:** 30 files of 55.4 s (the developer's slowest measured file) are 27.7 minutes, about half of one place for an hour. To keep both places busy without a break takes four to five people with money rights. All of it is in the audit log.
- **What is left:** refused and failed tries are not counted (SEC-2), and the places are shared by all societies (SEC-3). Both need a committee login, stop only other exports, and end by themselves. Hence Low.
- **The tester's reading of the 120 s is right:** now run, see SEC-2. The connection, the place and the lock are free again afterwards.
- Nothing measured comes near 120 s (at most 55.4 s, under load), so a person will rarely meet it.
- **For B-004:** a proxy limit above 120 s, and a general request limit also for the dashboard and report addresses, which have none.

### 2.3 The table `export_attempt`, V27 and V28
**Pass.** V27 is one index. V28, run as the application role bound to society A:
- rows of society B are not visible; a row for B, or for a member of B under A, is refused (nobody can lock a colleague of another society out of his exports);
- UPDATE, DELETE, TRUNCATE, DROP and switching row security off are refused; the grants are exactly SELECT and INSERT;
- the purge takes no parameter, has a fixed `search_path`, is not open to PUBLIC, and leaves everything younger than 24 hours.

### 2.4 The dues file (names and debts)
**Pass.**
| Point | Result |
|---|---|
| Who gets it | Society Admin and Treasurer; Committee member, Owner, Tenant, Family member 403; ended session 401 (run) |
| What is in it | The primary owner's name and the amounts; no mobile number (run, Excel) |
| Cache | `no-store`, `nosniff`; read: also a sandbox policy. Not kept on the server |
| File name | `HSP-overdue-dues-2026-12-26.xlsx`: no name of a person or a society (run) |
| Audit row | One for each file: format, filters as codes, "search used"; no name, search text or amount (run) |
| Log | Kind, rows, time, size; no name, number or amount (run). The log of a time-out holds the SQL without values (run) |

After the download HSP cannot protect the file any more. That is the business decision of Q5 (default applied, product owner to review).

### 2.5 The CI changes of B-078
**Pass; the dependency scan still works.**
- The list of packages is now written in the download step; the scan reads it before the tests. CI 51966547012: 167 packages, the number I get from the current `pom.xml`, with POI 6.0.1.
- The scan still turns red (run on my computer with the same version): a list with `log4j-core` 2.14.1 gives exit code 1, an empty list 128, a missing file 127.
- A download that fails three times ends the job red. The tests run offline and once. The scanner and gitleaks keep their pinned checksums. The new actions are pinned to a commit.
- No new product library; `junit-platform-suite` is for tests only.

## 3. AC-2.6: AC-2.1 and AC-2.2 again with my own files (Apache POI 6.0.1)
**Every guard holds.** `SpreadsheetSecurityTest`, 12 tests. The hostile files are built by hand, not by POI (except the password files and the `.xls`).

| Guard | My file | Result |
|---|---|---|
| Control | a good hand-made file | read |
| File size | exactly the limit; one byte more | read; refused |
| Parts | 40; 41 | read; refused |
| Unpacked size | a part of 6 MiB; one byte more; more than 8 MiB in all, with bytes that do not pack | passes; refused; refused |
| Bomb that lies | 30 MB in a part whose directory entry says 0 | refused |
| Password | both ways of encryption | refused as encrypted |
| Not an `.xlsx` | `.xls` with a formula; a zip with a text file | refused |
| Outside entities | 4 kinds in each of 8 parts, as a file and over the network | nothing read, **0 requests** at my listener |
| Growing entities | "billion laughs" | refused |
| Formula cells | plain, text, shared, array, program start, web call, error cell | all flagged, no value read |
| Hidden rows, merged cells | also a hidden column | read as described |
| Writer (AC-2.2) | the six beginnings with my own texts, plain and bold, as a heading, with XML inside, at 32,000 characters | text cell, same value, quote prefix, no formula |

SEC-1 is outside AC-2.2 (the text starts with `_`), but inside AC-11.1 ("exactly the typed characters"), which therefore stays "partly".

## 4. Security tests added
| Class | Tests | Holds |
|---|---|---|
| `backend/src/test/java/com/hsp/common/spreadsheet/SpreadsheetSecurityTest.java` | 12 | section 3 |
| `backend/src/test/java/com/hsp/report/ReportSecurityIT.java` | 5 | roles and addresses, ended session, traces of the dues file, odd values |
| `backend/src/test/java/com/hsp/common/export/ExportGateSecurityIT.java` | 3 | V28, time limit, places |

Four of them are named `knownGap_sec1_` (two), `knownGap_sec2_` and `knownGap_sec3_`. They hold what happens today and turn red when the gap is closed; then they are turned round. No existing test was changed.

**Runs:** local: my 20 tests and the 118 build-rule tests green. CI: run 51975905371 on `544d180`, green in all four jobs on the **first attempt**: 1,463 unit tests, 1,953 of 1,954 integration tests (1 skipped, as before), 124 browser tests.

## 5. Not run
Microsoft Excel; a real phone (DC-16, **not passed**); the 15-minute load run (AC-11.10 stays "partly"); a natural export of more than 120 s (I lowered the limit); two real servers; the browser flow on my computer (green in CI).

New business questions: none. New defaults: none. Q1 to Q23 stay "Default applied, product owner to review".

## 6. Proposed backlog items (the Manager decides)
1. SEC-1 with BUG-1: escape `_xHHHH_` in `SpreadsheetWriter` (small; good to do with the next change of exports).
2. SEC-2: own text for the time limit, and count failed tries.
3. SEC-3: one place for each society; at the latest with B-004.
4. SEC-4: required CI jobs. An action of the repository owner, no code.
5. SEC-5: flat export through the gate.
6. For B-004: proxy limit above 120 s, request limit for the dashboard and report addresses.
7. INFO-1, INFO-2: a README line about CSV; 400 instead of 409.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done, verdict PASS WITH RISKS, 0 Critical or High, status "Security done" |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q23 have the default applied, product owner to review, none approved. Your action as repository owner, when it suits you: make the four CI jobs required for a merge (SEC-4) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012, Phase 1 phase-end checks) → `01-requirements.md` → `03-dev-notes.md` → `04-test-report.md` (sections 1, 2, 5) → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-012 is "Security done", `05-security-report.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another feature: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: review the feature and decide on the sign-off → deliver `06-manager-review.md`, committed and pushed on the feature branch; on sign-off prepare the pull request to `housing_society_1`.
> 5. Focus on: the 3 ACs that are partly met (AC-1.4, 11.1, 11.10); a planned phase for BUG-1 to BUG-3 and SEC-1 to SEC-5 (BUG-2 before F-025); the proposed items in section 6 of the security report. Watch out: DC-16 is open and never reported as passed; `NoticeTimingIT` can turn CI red by BUG-2; Q1 to Q23 are applied, not approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
