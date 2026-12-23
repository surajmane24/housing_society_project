# F-007 Expense management: Test report
**Author:** tester · **Date:** 2026-12-24 · **Build/commit:** `5ced2ee` (product code `9f3e7cd`) + tester tests `2c2810d` · **Round:** 1, full round

## Verdict: PASS WITH MINOR ISSUES
72 of 77 ACs pass, 5 are partial (AC-1.8, 1.9, 2.12, 4.5, 6.3), 0 fail. No Critical or Major defect; 3 Minor.
The phone app was tested with unit tests only. The device check DC-12 is deferred and **not passed**.

## 1. AC coverage
"dev" = a test of the developer that I read against the AC and ran again. "QA" = my test (section 3); "random" = `aRandomHistoryFollowsTheRequirements`, 260 steps by three people compared with a model written from the requirements. "live" = calls over HTTP to my own running backend. Tests named `*.test` are web, "phone" the same in mobile.

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1 today, empty form, approval line on and off | unit, E2E | ✅ | dev `ExpenseFormScreen.test`, `expenses.spec` |
| 1.2 | TC-1.2 Recorded, by, at, list, summary, audit | API, E2E | ✅ | dev `ExpenseCreateIT.recordedWhenOff`; QA random |
| 1.3 | TC-1.3 Waiting, Sender, in no total | API, E2E | ✅ | dev `.waitingWhenOn`; QA random |
| 1.4 | TC-1.4 all errors at once; every limit with emoji; half an emoji in 4 fields | API, unit | ✅ | dev `ExpenseRulesTest`, `.everyFieldErrorAtOnce`; QA `lengthsAreCharactersAlsoWithEmoji` (the F-006 defect is not here) |
| 1.5 | TC-1.5 16 texts and 5 JSON values: `1e3`, `NaN`, `1,000`, Arabic digits, `0x10` | API, live | ✅ | dev `.exponentRefused`; live |
| 1.6 | TC-1.6 00:30 and 23:59 IST around 01-Jan-2027; 365 and 366 days | API | ✅ | QA `aroundMidnightInIndia` |
| 1.7 | TC-1.7 double save, lost answer, one key with two contents at once, `12500` = `12500.00` | API, E2E | ✅ | dev `ExpenseConcurrencyIT.twoSaves`; QA `oneKeyWithTwoContentsAtOnce`, E2E 1 |
| 1.8 | TC-1.8 field error, bad file id, server error: nothing saved, values and files stay | API, E2E | ⚠️ | dev `.nothingSavedOnError`; QA E2E 1. After a failed upload "Save" saves without the file: **BUG-2** |
| 1.9 | TC-1.9 HTML and formulas in every text, in list, details, message | API, E2E | ⚠️ | description and bill number as asked; a vendor that begins with `<` or `=` is refused: **BUG-3** |
| 2.1 | TC-2.1 five kinds of choice, remove, no file; a colleague keeps four files and adds one | unit, API, E2E | ✅ | dev `FileUpload.test`; QA `aColleagueKeepsTheFilesAndAddsOne`, E2E 1 |
| 2.2 | TC-2.2 HTML, SVG, GIF, EXE, HEIC, WebP, BMP, TIFF, ZIP, cut-off files, 50 million pixels; exactly 5 MB and one byte more; sixth file | API, live, E2E | ✅ | dev `ExpenseFilesIT.refusals`, `ImageCleanerTest`; QA `moreFilesThatAreNotWhatTheySay`; live 5, 7 and 40 MB: 413 |
| 2.3 | TC-2.3 noisy photo of 12 megapixels, over 5 MB, 40 lines of small print | E2E | ✅ | stored as 1,500 × 2,000; I read the text in the screenshot |
| 2.4 | TC-2.4 turned photo with place, camera, comment, thumbnail and an archive behind the picture; PNG text chunks; the object in the storage itself | API, E2E | ✅ | dev `ImageCleanerTest` (orientations 1 to 8); QA `whatIsStoredHasNothingButThePicture` |
| 2.5 | TC-2.5 name not stored, logged or shown; made name | API, live | ✅ | dev `.madeName`, `ExpenseLogIT`; live |
| 2.6 | TC-2.6 picture on the page, PDF only as download, headers | unit, live, E2E | ✅ | dev `ExpenseScreen.test`, phone; live |
| 2.7 | TC-2.7 401, 403 for four roles, 404 for another society | API, live, E2E | ✅ | QA `nobodyElseSeesAnything` |
| 2.8 | TC-2.8 address without login, with a wrong token, token in the address; storage without a key | live, E2E | ✅ | 401, 401, 401, 403; there are no links |
| 2.9 | TC-2.9 deactivated, role lost | API | ✅ | dev `.afterDeactivation` |
| 2.10 | TC-2.10 file taken from a rejected expense: not found at once, object gone after the job; never saved: 12 hours | API | ✅ | QA `aFileTakenAwayIsReallyDeleted`; dev `FilePurgeJobIT`, `ExpenseChangeIT.removedFile` |
| 2.11 | TC-2.11 Approved and Cancelled keep their files; still readable | API | ✅ | dev `ExpenseChangeIT.approvedLocked`, `.cancelledStillReadable` |
| 2.12 | TC-2.12 storage really stopped; upload, details, list, download | live, unit, E2E | ⚠️ | details and list work, file 503 in 0.1 s, texts right. "Nothing is saved" does not hold: **BUG-2** |
| 2.13 | TC-2.13 21st upload | API | ✅ | dev `.tooManyUploads`, `FileStorageServiceIT.pendingLimit` |
| 3.1 | TC-3.1 current month, columns, order, pages | API, unit, E2E | ✅ | dev `ExpenseListIT`, `ExpensesListScreen.test`, phone |
| 3.2 | TC-3.2 filters, sort, number, counted sum | API, unit | ✅ | dev `.filtersAndCountedTotal`; QA random |
| 3.3 | TC-3.3 case, `%`, `_`, `\`, Devanagari, emoji | API, unit | ✅ | dev `.search`; QA `lengthsAreCharactersAlsoWithEmoji` |
| 3.4 | TC-3.4 all fields and the history | API, unit | ✅ | dev `.details`, `ExpenseScreen.test`, phone |
| 3.5 | TC-3.5 empty, no match, failure | unit | ✅ | dev screen tests, phone |
| 3.6 | TC-3.6 no menu item; a resident types six addresses | unit, E2E | ✅ | dev `menu.test`, phone; QA E2E 2 |
| 3.7 | TC-3.7 10,000 expenses | timing, alone | ✅ | dev `ExpenseTimingIT` (limit 3 s), green |
| 4.1 | TC-4.1 change with Off, audit | API, unit, E2E | ✅ | dev `ExpenseChangeIT.recordedOff`, `ExpenseAuditIT` |
| 4.2 | TC-4.2 change with On waits, new Sender, leaves the totals | API | ✅ | dev `.recordedOnWaitsAgain`; QA random, `theDecisionIsToldToTheOneWhoSentIt` |
| 4.3 | TC-4.3 only the Sender; On and Off; rejection stays | API, E2E | ✅ | dev `.senderOnly`, `.rejectedSentAgain`; QA random |
| 4.4 | TC-4.4 Approved is locked | API, unit | ✅ | dev `.approvedLocked`; QA random |
| 4.5 | TC-4.5 cancel, reason, totals, audit | API, unit, E2E | ⚠️ | works; one letter, or nothing visible, padded with no-break spaces passes: **BUG-1** |
| 4.6 | TC-4.6 Cancelled is final | API | ✅ | dev `ExpenseCancelIT.cancelledIsFinal`; QA random |
| 4.7 | TC-4.7 two people, ten rounds; four people at once, twelve rounds | API, E2E | ✅ | dev `ExpenseConcurrencyIT`; QA `fourPeopleAtOnce`; see O-1 |
| 4.8 | TC-4.8 date moves the month | API | ✅ | dev `ExpenseSummaryIT.dateMoves`; QA random |
| 4.9 | TC-4.9 365 and 366 days | API, unit | ✅ | dev `.tooOld` |
| 5.1 | TC-5.1 Off by default | API | ✅ | dev `ExpenseSettingsIT.offByDefault` |
| 5.2 | TC-5.2 Society Admin only, audit, Treasurer 403 | API, unit, E2E | ✅ | dev `.aSocietyAdminSwitchesIt`, `.aTreasurerOnlySeesIt` |
| 5.3 | TC-5.3 one person with both roles, deactivated, Committee member | API, unit | ✅ | dev `.needsTwo` |
| 5.4 | TC-5.4 On keeps Recorded | API | ✅ | dev `.onKeepsRecorded`; QA random |
| 5.5 | TC-5.5 Off keeps Waiting and Rejected | API | ✅ | dev `ExpenseApprovalIT.offKeepsWaiting`; QA random |
| 6.1 | TC-6.1 approve: by, at, totals, audit | API, unit, E2E | ✅ | dev `.approve`; QA random |
| 6.2 | TC-6.2 the Sender never, with any roles; he changed what somebody else entered | API, unit, E2E | ✅ | dev `.ownRefused`, `.theOneWhoChangedItIsTheSender`; QA random |
| 6.3 | TC-6.3 reject with a reason | API, unit, E2E | ⚠️ | works; same gap as 4.5: **BUG-1** |
| 6.4 | TC-6.4 page from before a rejection; dialog open while the amount becomes 37 times larger | API, unit, E2E | ✅ | QA `aPageFromBeforeTheRejectionCannotApproveTheCorrection`, E2E 2 (screenshot read) |
| 6.5 | TC-6.5 two decisions at once | API, unit | ✅ | dev `ExpenseApprovalConcurrencyIT`; QA `fourPeopleAtOnce` |
| 6.6 | TC-6.6 role lost before and while waiting for the lock | API | ✅ | dev `.deactivatedCaller`, `.theRoleIsCheckedAgainAfterTheLock` |
| 6.7 | TC-6.7 the four other statuses | API | ✅ | dev `.notWaiting`; QA random |
| 6.8 | TC-6.8 number, own ones not counted, link | API, unit, E2E | ✅ | dev `.waitingForMe`; QA random |
| 6.9 | TC-6.9 nothing changes after approval | API | ✅ | dev `.approvedIsOnlyCancelled`; QA random |
| 7.1 | TC-7.1 example of the AC | API, unit, E2E | ✅ | dev `ExpenseSummaryIT.december` |
| 7.2 | TC-7.2 waiting apart | API, unit | ✅ | dev `.waitingApart`; QA random |
| 7.3 | TC-7.3 twelve months, year total | API, unit | ✅ | dev `.financialYear`; QA random (year total) |
| 7.4 | TC-7.4 row and list have the same figure | API, unit, E2E | ✅ | dev; QA random (every category and month) |
| 7.5 | TC-7.5 example; random amounts from ₹0.01 to ₹2 crore against whole paise | API | ✅ | dev `.exactSum`; QA random |
| 7.6 | TC-7.6 typed later, 31 March and 1 April | API | ✅ | dev `.monthAndYearEdges` |
| 7.7 | TC-7.7 empty month | unit | ✅ | dev `ExpenseSummaryScreen.test` |
| 7.8 | TC-7.8 figures after every kind of action | API | ✅ | dev `.alwaysCurrent`; QA random |
| 8.1 | TC-8.1 all but the Sender, once per submission; an invited Admin gets nothing | API, E2E | ✅ | dev `ExpenseNotificationsIT.approvalNeeded`, `.noSecondOnChange`; QA random (exact numbers per person), `theDecisionIsToldToTheOneWhoSentIt`; see O-2 |
| 8.2 | TC-8.2 told to the Sender, not to who entered it; no reason in it | API, E2E | ✅ | dev `.decided`; QA as 8.1 |
| 8.3 | TC-8.3 "Open", role lost | API, unit, E2E | ✅ | dev `.open` |
| 8.4 | TC-8.4 same save twice | API | ✅ | dev `.sameSaveOnce` |
| 8.5 | TC-8.5 silence; Committee member and Owner get nothing in 260 steps | API | ✅ | dev `.noneWhenRecorded`; QA random |
| 8.6 | TC-8.6 three languages, hostile vendor, no file or link | API, unit | ✅ | dev `.everyLanguage`, `.plainText` |
| 8.7 | TC-8.7 settings and log | API, unit | ✅ | dev `.settingsAndLog` |
| 9.1 | TC-9.1 inventory of row-level security | API | ✅ | dev `RlsInventoryIT` |
| 9.2 | TC-9.2 other society: details, file, change, cancel, search, sums | API | ✅ | dev `ExpenseIsolationIT` (also as `hsp_app`); QA `nobodyElseSeesAnything` |
| 9.3 | TC-9.3 foreign, used and other people's file ids | API | ✅ | dev `.aFileIsUsedOnceByItsUploader`, `FileStorageIsolationIT`; QA as 9.2 |
| 9.4 | TC-9.4 13 endpoints, six roles | API, unit | ✅ | dev `ExpensePermissionMatrixIT` |
| 9.5 | TC-9.5 content of the audit rows | API | ✅ | dev `ExpenseAuditIT` |
| 9.6 | TC-9.6 decimal strings, logs | API, live | ✅ | dev `ExpenseLogIT`; live |
| 9.7 | TC-9.7 6 ids, 1,500 and 40,000 empty ids | API, live | ✅ | live: 0.09 s, 0.03 s, 0.01 s |
| 9.8 | TC-9.8 the real jar in staging and production: no settings, local keys | live | ✅ | refuses to start, names the settings, no secret in the output |
| 9.9 | TC-9.9 texts in three languages | unit, read | ✅ | 1,608 keys in each file; I read all new ones |
| 9.10 | TC-9.10 full suites; list of changed old tests | all | ✅ | section 4; the changes in the dev notes weaken nothing |

## 2. Defects
None blocks. For the backlog; the Manager plans the phase.

| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | A reason of one letter, or of nothing visible, passes when it is padded with no-break spaces | Reject or cancel with the reason `x` + 4 × U+00A0, or 5 × U+00A0 (a copy from Word or a web page can bring them) | AC-4.5, 6.3: fewer than 5 characters after trimming is refused | 200; the history shows an empty reason. Ordinary and wide spaces are refused. Web and phone have the same gap on purpose (`expense-rules.json`: "a no-break space is no space to trim"), so optional texts can be "empty" too | `ExpenseRules.text` (`strip`), `clean` in `packages/shared/validation/expenses.ts` |
| BUG-2 | Minor | After a failed upload, "Save" saves the expense without its bill | New expense, choose a file while the storage is down ("Files cannot be saved right now. Please try again."), press "Save" | AC-2.12, 1.8: nothing is saved | The expense is saved with "No bill attached"; with the approval On the others are told. The message was visible at the file before, and the file can be added with "Change". Same for a refused file. Suggestion: "Save" asks for the file to be removed or chosen again first | `ExpenseFormScreen.submit`, `useFileUploads` |
| BUG-3 | Minor (two rules disagree) | A vendor that begins with `<` or `=` is refused | Paid to `<script>alert(1)</script>` or `=1+1`, "Save" | AC-1.9: stored and shown as text | Field error, nothing saved, as BR-16 asks (letter or digit first) | `ExpenseRules.validate` |

**Recommendation for BUG-3:** keep the code and BR-16, and let the business analyst correct AC-1.9 (vendor: such text after the first letter). It is the rule of every name in HSP, no real vendor is lost, and it helps the Excel export of F-012. One small improvement: the message "This text contains characters that are not allowed" does not say that the first character is the problem. Description and bill number do take `=1+1`, so **F-012 must make such cells harmless in its export**.

After a fix, turn round the parts that record today's behaviour: `aReasonPaddedWithNoBreakSpaces_acceptedRecorded` and the last step of the first test in `expenses-tester.spec.ts`.

## 3. Automated tests added
- `backend/src/test/java/com/hsp/expense/ExpenseTesterIT.java`: 13 tests.
- `web/e2e/expenses-tester.spec.ts`: 2 browser tests (E2E 1: failures while entering; E2E 2: approval too late, large photo, no access). Addresses only from `support.ts`; own phone number 9000000721.

No test of the developer was changed.

## 4. Regression
| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend, unit and integration (three parallel parts, own copy) | 2,207 | 2,206 | 0 | 1 (`PeopleTesterIT`, the old one of F-002) |
| Backend, 7 timing classes, alone | 10 | 10 | 0 | 0 |
| shared (Vitest), 56 files | 661 | 661 | 0 | 0 |
| web (Vitest), 64 files | 409 | 409 | 0 | 0 |
| mobile (Jest), 34 files | 246 | 246 | 0 | 0 |
| Playwright, all specs, own stack, production build | 107 | 107 | 0 | 0 |
| lint, typecheck, format check | | green | | |

- The backend figures are different tests: 2,217 in all, 13 of them mine. The raw counters say 2,230 here and 2,223 in CI, because some tests run twice: `SecuritySliceBIT` exists in two packages and fell into two of my parts (13 more here); `TestNotificationIT` and `TesterSec4IT` run in both Maven phases in CI (6 more there).
- **The first run of shared and mobile was red and is not counted.** Shared: 4 of 56 files never ran ("Timeout waiting for worker to respond"; 636 tests passed). Mobile: 1 failure, `PeopleScreen.test.tsx` "long names on the phone" (the file took 99 s). Neither is code of F-007. The suites ran one after the other, but the machine also carried my servers. The second run of both was green with nothing changed, and CI is green. I take it for slowness of the machine; I did not prove the cause.
- **CI run 51427039929 on `2c2810d` (last code push): backend, frontend and e2e green**, with my 13 and 2 tests in it.
- Receipts, bill PDFs and notifications (reused): their classes and specs are in the runs above, all green.
- **Can my tests fail?** Three trials in separate copies, never in the repository:
  1. A changed Recorded expense no longer counted as a new submission (AC-4.2): 6 of my 13 tests fail.
  2. "Never your own" (BR-4) taken out of the service only: **none of my 13 fails**, because the database refuses it too (`ck_expense_not_self_approved`, `_rejected`). The developer's `ExpenseApprovalIT.ownRefused` does fail.
  3. BR-4 taken out of the service and the database: my random history fails (200 instead of 409).

## 5. Notes / observations
- **O-1 (AC-4.7):** when the expense was approved, cancelled or sent by a colleague meanwhile, the slower person reads "This expense is cancelled", "An approved expense cannot be changed" or "Only … can change this expense now" instead of "changed by someone else". Nothing is saved; the text says more than the AC asks. Accepted.
- **O-2 (AC-8.1):** a rejection and a new submission before the first message is processed give two messages about the same expense, as the developer says. Each belongs to one submission. Accepted.
- **O-3 (for the product owner, Q2):** one Society Admin alone can turn the approval Off and save his own waiting expense, which is then Recorded and counted. This is AC-5.5 as written; both steps are in the audit log.
- **O-4:** the amount field refuses `12,500.00`, although the drawing of S-46 shows it so. The message names the allowed range, not the comma.
- **O-5:** a JSON request that is too large (40,000 empty file ids) is refused correctly, but with the text "The file is larger than the limit". No screen can send one.
- **Hindi and Marathi:** I looked at the Marathi screens at 390 px (list, details, form); they fit. The texts are drafts for the native review (B-024).

**Environment:** Windows 11, own copy of the repository, PostgreSQL 16, Mailpit and S3 server in own containers on own ports, installed Chrome. The product owner's servers were not used.

**Not tested:** a real phone or emulator (DC-12: share sheet, picture, buttons), real push and a real mail server, a photo of a real camera, another browser than Chrome, real AWS S3, three 50-megapixel uploads at once (left to the security tester, design 10.2).
