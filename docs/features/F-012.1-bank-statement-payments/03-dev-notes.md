# F-012.1 Bank statement upload and payment matching: Developer notes

**Author:** developer · **Date:** 2027-01-01 · **Round:** 1, part 1 (B-143, B-146, T-0 to T-6); part 2a (T-6a to T-12) from section 11 on

The design was approved by the product owner on 2027-01-01, with four choices: a remembered UPI ID is a sure sign and a remembered name only a hint; "received from" is the main owner of the flat; the amount alone is a hint only when at most 3 flats owe it; every recorded payment sends the usual message. The defaults of Q1 to Q20 are used; they were not approved one by one.

## 1. Task checklist

- [x] B-143, B-146 (tests only)
- [x] T-0: B-129, B-131, screens of B-133
- [x] T-1 database, entities, build rules, limits, settings, audit actions
- [x] T-2 bank accounts (E1 to E4)
- [x] T-3 sample moved, table readers, `MoneyText`, `DayFirstDate`
- [x] T-4 `StatementFiles`, `StatementLayouts`, `StatementRows`
- [x] T-5 test set first, then `LineTexts`, `LineMatcher`, `MatchFacts`
- [x] T-6 read methods in `billing` and `flat`, event `PaymentReversed`, one space of references for UPI and Bank transfer
- [x] T-6a (part 2a: two commits, `46ff82a3` and `efa9d05c`)
- [x] T-7 file gate, looking at a file, saving it, V44 (E5 to E7)
- [x] T-8 facts, matching, statements and lines (E8, E9, E11 to E13, E19)
- [x] T-9 changes of a line, deleting a statement (E10, E14 to E18)
- [x] T-10 recording (E20 to E23)
- [x] T-11 remembered payers, reversals (E24, E25)
- [x] T-12 clean-up job, log test, audit test
- [ ] T-13 to T-18: part 2b. T-19 waits for Q12

## 2. The two tests that could hold up a merge

**B-146 (phone tests): cause found and repaired.** The first test of a file paid for compiling all pages of the app: the router loads `app/` when it is drawn, inside the 15 seconds of that test. With an empty store of Jest the first test needed longer. `mobile/src/test/wholeApp.ts` now loads every page when the file is loaded, before any test starts; no limit is longer. Measured with an empty store: before 1 of 18 failed after 15 s, after 18 of 18 green.

**B-143 (`ClamAvScannerIT`): the cause is not proven to the end.** What is known: in the red run (52877016334) the library called the service "started" after 5.3 s, in 26 other runs after 7 to 12 s; 22 ms later the question ended "without an answer". While the service is not listening yet, the port of the container is already open on the host and gives exactly that message (163 of 163 questions during one start, own container). Once it listens, 14,000 questions had no missing answer. So the test most likely asked before the service listened. **Why the library's own check ended too early that one time is not proven** (14 recorded starts did not repeat it; its host check ignores the result of an inner check). Done: the start now waits until the service answers the question of the real client once, at most 4 minutes; the test itself still asks without a second try. When it fails again the message holds the state of the container (running, exit code, out of memory) and the end of its log.

## 3. What each task built

| Task | Built | Commit |
|---|---|---|
| B-143 | wait and message as above | 91ed481d |
| B-146 | `wholeApp.ts` | 7783833b |
| B-129 | amounts are never cut at 390 px: `DataTable` stacks the last columns of a narrow screen under the first with their names; dues, bills, payments, record payment; browser check `tablesCutOff` in three languages | ff6f7483 |
| B-131 | every screen that is refused for too many requests says how long to wait; `FlatPayments` says that loading failed and no longer "no payments" | 7a5016a7 |
| B-133 | the number of bills has its name at 390 px; "Not given" for an empty address (web and phone); no test line of Phase 0 on "System status"; "1 entry" | 250823d2 |
| T-1 | `V43__bank_statements.sql` (six tables, `purge_statement_texts`), entities and repositories, `StatementStore`, rule `STATEMENT_STAYS_ALONE` and a check of the table names in SQL texts, seven audit actions, four limits, `hsp.statements.*` with ranges. Rest of B-133: report tests in CI part 3, `TesterSec4IT` and `TestNotificationIT` run once | 4d4cd28a |
| T-2 | E1 to E4, `BankAccountService` | d3b4913f |
| T-3 | `readGrid`, `DelimitedTextReader`, `Grid`, `GridLimits`, `MoneyText`, `DayFirstDate`; sample moved to `packages/shared/test-fixtures/bank-statement/`, `expected.json` | cc8227bf |
| T-4 | package `reading`: `StatementFiles` (kind by content, twelve refusals with their text in en, hi, mr), `StatementLayouts` (headings, columns, remembered layout), `StatementRows` (rows, skipped rows with reason, totals, balance check both ways, account digits), words as data in `resources/statement/statement-words.json` | 53564217 |
| T-5, first commit | `match-cases.json`: 258 made-up lines with their right answers, **before** the matcher; `NoRealDataTest`, `MatchSetCoverageTest` | bb86c050 |
| T-5 | package `matching`: `LineTexts`, `MatchFacts`, `LineMatcher`, `LineReadiness`; 5 more lines (a label beside a date), written before the matcher ran for the first time | bd0575de |
| T-6 | the read methods of design 5.6, `LivePayment`, event `PaymentReversed`, UPI and bank transfer as one space of references (C-14) | 40b09ce9 |

**Tests changed because the behaviour changed (none weakened):** the list tests of B-129 find a value twice on a narrow screen (in its column and in the stacked line) and check both; `StarterStatus.test.tsx` (web, phone) checks that the test line of Phase 0 is gone.

## 4. Deviations from the design and why

| # | Design | Built | Why |
|---|---|---|---|
| 1 | `purge_statement_texts()` empties bank text, payer and UPI ID | also "received from" when it was typed or taken from the bank text | It is the name of a payer too (AC-11.3). The owner's name stays. Nobody records such a line any more: it is older than 365 days |
| 2 | Zero is "not readable" | zero in the money-in column is "not readable" only when the row has no money out | Many statements write 0.00 in the column that does not apply (T-4) |
| 3 | A number cell is read exactly | a number of 16 and more digits is an empty cell | A spreadsheet has lost its last digits; two references could look the same |
| 4 | Eight audit actions | seven new ones; the refusal of a limit is the existing `REQUEST_LIMIT_REACHED` | As the design means it |
| 5 | – | deleting a bank account takes the same lock as saving a statement of it (`BankAccountService.lockKey`); T-7 must use this key | Otherwise a statement could be saved to an account that is being deleted |
| 6 | A column that names an unreadable reference leaves the line without one | a reference that is too short, too long or only zeros is taken as "none"; then HSP looks in the text, else a person types it | Banks write `0` or `-` into the empty cell. The same zeros next month would read as "Already recorded" |
| 7 | The first word of 12 to 22 letters and digits with 8 digits is the reference | not when it is a mobile number with `91` in front, and not inside a UPI ID | It is the same every month: the next payment of the same amount would be "Already recorded" and nobody would record it |
| 8 | A label is a sure sign as a whole word | not with more digits behind it (`A-302/303`, `B-302-1`) or before it (`5-1-302`), and not `1/12` of a wing with digits | It may be another flat, perhaps a deleted one (E-10), or a day. Only to the safe side: such a line is "Check" |
| 9 | Dates are removed before labels are looked for | `5 DEC 2026` in `C-5 DEC 2026` stays | else the label was lost |
| 10 | Every word of six digits is a cheque number | not the last part of a bill number | bill `…/000123` and cheque `000123` of the same amount would be "Already recorded" |
| 11 | Classes directly in `com.hsp.statement`, words in `statement-headings.json` | packages `reading` and `matching`; the file is `statement/statement-words.json` | It holds more than headings; the two halves know nothing of each other |
| 12 | `lastOccupancyChange`: started or ended | an owner without "owner since" counts with the day he was entered | His first day is not known; the remembered payer is then only a hint until it is confirmed again |

Numbers 6 to 10 change a rule of the matching only in the direction "ask a person". The architect has not seen them.

## 5. The test set (AC-12.1 to AC-12.4)

263 made-up lines, 6 made-up societies. 100 lines carry a sure sign for one flat: **100 of 100 are Matched, none to a wrong flat.** All 263 have the state, flats, signs, known payment, kind and reference that were written before. Nothing here comes from a real statement, so this proves the rule, not that banks write like this (Q12, T-19).

- The answers were written by the developer agent, **not by a person** as design 12.1 says. A person, or at least the tester, should read `match-cases.json` against BR-4 to BR-6.
- No answer was changed after the matcher existed. The first run had 3 differences; all three were faults of the code (two spaces in a name; a wrong order of suggestions, twice).
- Two flats written as `A-101 & 102` are Matched to A-101: only the first one is a label. The requirement allows it (the text names the flat); the Treasurer can split.

## 6. Findings that somebody has to decide

| # | Finding | For |
|---|---|---|
| F-1 | **Money, before T-7 shows lines:** a statement **without** a reference column, whose text has an account number of 12 to 22 digits in front, gives the same "reference" every month. The next payment of the same amount is then "Already recorded" (AC-4.3) and is missed without a question. Number 7 above stops this for mobile numbers only. Proposal: a reference that was only found in the text makes a line "Check", not "Already recorded", when the other payment is more than 3 days away | architect |
| F-2 | **Before T-10:** two real equal payments (lines 8 and 9 of the sample). Once line 8 is recorded, line 9 has "a payment of the same flat and amount within 3 days" and goes to Check; in one run the second line fails. Built as the design says. Proposal: a payment that came from another line of the same bank account is no reason to ask again, because both lines are in the books of the bank | architect |
| F-3 | `UPI-NAME-name@bank-…` (pieces divided by `-`): the UPI ID takes the word before it with it. Safe (fewer matches). Look at it with real statements | T-19 |
| F-4 | `NoticeTimingIT` was red once on GitHub (run 53075379212, commit bb86c050 that holds only test data): "all notices, first page" took 4,673 ms, the limit is 3,000; in two green runs 352 and 192 ms. Not repaired, not repeated, limit unchanged; the cause is not known. It may be the plan of a query on a table filled moments before, as in BUG-7 of F-010. It can hold up a merge like B-143 | manager |
| F-5 | The cheque check of AC-4.6 looks at no bank and no date, so an old cheque with the same number and amount hides a new one. As written in the requirements | product owner, with Q12 |

## 7. Files, reuse, how to run

**New:** `com.hsp.statement` (`controller`, `service`, `repository`, `entity`, `dto`, `store`, `reading`, `matching`), `V43__bank_statements.sql`, `com.hsp.common.money.MoneyText`, `.time.DayFirstDate`, `.entity.ValuesPerCall`, `.spreadsheet.Grid`, `GridLimits`, `DelimitedTextReader`, `com.hsp.billing.event.PaymentReversed`, `.dto.LivePayment`, `packages/shared/test-fixtures/bank-statement/`. **Changed:** services and repositories of `billing` and `flat` as in T-6, the lists of T-0 on web and phone, `openapi.json` and `schema.d.ts` (T-2). **Registry updated:** yes, section "F-012.1".

**Reused:** `SpreadsheetReader` with its guards, `HspException`, `@RequestLimit`, `AuditLog`, `AdvisoryLock`, `PageQuery`, `TextRules`, `FlatLabelOrder.NATURAL`, `PaymentRules`, `FlatBillingFacts`, `HspRepository`.

There is no screen of this feature yet. Tests without a database, in `backend/`: `./mvnw -q verify -DskipITs -Dtest='com.hsp.statement.**' -Dsurefire.failIfNoSpecifiedTests=false`. With a database (Docker): `-DskipUnitTests=true -Dit.test='StatementSchemaIT,BankAccountIT,StatementPermissionMatrixIT,StatementReadsIT,FlatBillingFactsIT'`. After a change of a controller: `OpenApiSpecExportIT`, then `pnpm --filter @hsp/shared gen:api`.

## 8. Test results

| Where | What | Result |
|---|---|---|
| Local, T-1, T-2 | `StatementSchemaIT` 6, `BankAccountIT` 6, `StatementPermissionMatrixIT` 5, inventory and migration tests | green |
| Local, T-3 | `MoneyTextTest` 57, `DayFirstDateTest` 39, `DelimitedTextReaderTest` 13, `ReadGridTest` 7, `SampleReadmeTest` 1 | green |
| Local, T-4 | `StatementRowsTest` 27, `StatementLayoutsTest` 11, `StatementFilesTest` 3, `SampleReadingTest` 2 | green |
| Local, T-5 | `LineTextsTest` 58, `LineMatcherTest` 9, `LineMatcherSetTest` 4, `MatchSetCoverageTest` 3, `NoRealDataTest` 2 | green |
| Local, T-6 | `StatementReadsIT` 4, `FlatBillingFactsIT` 3, `PaymentIT` 7, `PaymentIdempotencyIT` 4, `PaymentReversalIT` 5; build rules `ArchitectureRulesTest` 9, `GuardRailRulesTest` 43, `SqlNameRulesTest` 4 | green |
| GitHub | 53068796032 (T-0), 53072981786 (T-3), 53077302019 (T-5) | ten of ten jobs green |
| GitHub | 53075379212 (test set only) | red in one test, F-4 above |
| GitHub, last commit | see `HANDOFF.md` | |

5,000 long lines against 2,000 flats take about 5 s for the rule alone on a busy laptop (AC-12.5 gives 30 s for the whole answer; the whole answer is measured in T-18).

**Not run:** the full suites locally (left to GitHub); the browser tests locally; a real statement (none exists, Q12); memory of the largest file (T-18).

## 9. Self-verification, part 1

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 to AC-1.3 | ✅ service and API, ⚠️ screen in T-13 | `BankAccountIT` |
| AC-2.2, 2.4 | ✅ rule, ⚠️ address and screen in T-7, T-14 | `StatementLayoutsTest`, `StatementRowsTest.oneAmountColumn` |
| AC-2.3, 2.5, 2.7 | ⚠️ rule only | `StatementLayoutsTest`, `StatementRowsTest.theAccountNumberAboveTheHeadings`; address and screen in T-7, T-14 |
| AC-2.6 | ✅ refusals and texts, ⚠️ address in T-7 | `StatementFilesTest` |
| AC-3.1 to AC-3.5, BR-2 | ✅ rule | `StatementRowsTest`, `SampleReadingTest`, `MoneyTextTest`, `DayFirstDateTest` |
| AC-3.6 | ✅ state, ⚠️ refusal when recording in T-10 | `LineMatcherSetTest` (366 and 365 days ago, tomorrow) |
| AC-4.3 to AC-4.6 | ✅ rule and reads, ⚠️ at the moment of recording in T-10 | `LineMatcherSetTest`, `LineMatcherTest`, `StatementReadsIT` |
| AC-5.1 to AC-5.7, BR-4 to BR-6 | ✅ rule, ⚠️ screen in T-15, T-16 | `LineMatcherSetTest`, `LineTextsTest`, `LineMatcherTest` |
| AC-7.1, AC-6.5 | ⚠️ the rule of the ticks only | `LineMatcherTest.whatIsTicked`, sample: 3 payments, ₹10,500.00 |
| AC-8.2 to AC-8.4 | ⚠️ sure, weak, old as a rule; learning in T-11 | `LineMatcherSetTest`, `FlatBillingFactsIT.payersAndTheirLastChange` |
| AC-9.1 | ⚠️ the event only | `StatementReadsIT.aReversalTellsWhatWasReversed` |
| AC-11.5 | ✅ so far | no logger in `reading` and `matching`, no value in an exception or `toString` (`StatementRowsTest`, `LineTextsTest`) |
| AC-12.1, 12.2 | ⚠️ made-up lines only | section 5 |
| AC-12.3, 12.4 | ✅ | `MatchSetCoverageTest`, `NoRealDataTest` |
| All others | ❌ not built | part 2 |

**Self-check list:** (1) Every viewer: nothing of this feature can be seen by a resident; the addresses so far (E1 to E4) need `PAYMENTS_MANAGE`, tested for every role in `StatementPermissionMatrixIT`. (2) Trap list: money only through `PaymentService.record` is a build rule; sample moved, not copied; test set before the matcher; no bank text in logs; the other traps belong to part 2. (3) Deviations: none gives anyone more rights; 6 to 10 go to the safe side. (4) Inputs: `1e2`, negative, three decimals, empty, HTML, direction and zero-width characters, `=`, `@`: `StatementRowsTest`, `MoneyTextTest`. (5) Screens of T-0 at 390 and 1280 px in en, hi and mr by the browser tests on GitHub; no person looked at them. (6) Nothing weakened: one test of F-005 was changed because its rule changed (a used reference of the other mode is refused now, C-14). (7) Clean push: see `HANDOFF.md`.

## 10. Known limitations

- No screen yet (part 2b).
- Headings, bank words and the place of a reference are guesses until real statements were seen (Q12).
- Both points for T-7 (safe file name, a layout that a person sends) are done, part 2a.

# Part 2a (T-6a to T-12, backend)

**Date:** 2027-01-01 · **Round:** 1, part 2a. Everything of this feature can be done through the API now; there is no screen yet (part 2b).

## 11. What each task built

| Task | Built | Commit |
|---|---|---|
| T-6a, first commit | the 8 changed answers of design 13.7 and the new cases in `match-cases.json`, `MatchSet` only | 46ff82a3 |
| T-6a | the rule of 13.2 to 13.5: one payment stands for one line; a second line with the reference asks; a choice answers the questions of its moment; the cheque check with days | efa9d05c |
| T-7 | `V44` (`known_payment_id`, `ALREADY_RECORDED` as a reason to set aside), `StatementFileGate`, E5 to E7, the layout remembered per bank account, every line once per bank account | d7755ad0 |
| T-8 | `MatchFactsLoader`, `StatementMatchService`, `LineChanges`, `StatementLineViews`, `StatementGaps`; E8, E9, E11 to E13, E19 | 60ef624a |
| T-9 | `StatementLineService`: E10, E14 to E18 | 5cc3b563 |
| T-10 | `RecordRunService`, `LineRecorder`: E20 to E23; README: what happens to e-mails above the share of a society | 29263e11 |
| T-11 | `RememberedPayers` (E24, E25), `PaymentReversedListener` | 465f2408 |
| T-12 | `StatementCleanupJob` (04:15 IST), `StatementLogIT`, registry, these notes | the commit after it |

**C-17, mails above the share of a society (read in the code of F-025, not tried with a mail server):** each recorded line makes the usual message. When the society has used its e-mails of the day (at least 200), the rest is skipped for good with "limit of this society" in the notification log; it is not sent the next day. The message in the app is there for everybody. The payments do not depend on it.

**Tests changed because the rule changed (named by the design, none weakened):** `LineMatcherTest.theReferenceGoesBeforeAChoice`, `aPaymentNearAChoice`, `paymentsOfTheLineItselfDoNotCount` (T-6a). `ArchitectureRulesTest` knows the two new upload addresses; `HealthAndFlywayIT` expects V44.

## 12. Money is counted once: which test proves what

All of them are real requests on several threads with a real database. After each round `StatementWorld.booksAreRight()` asks the database: no payment without its part, no part without its payment, every line says exactly what its payments say.

| Case | Test | Seen |
|---|---|---|
| The same file saved twice at the same moment | `StatementKnownLinesIT` | 10 rounds, 13 lines each time |
| Two Treasurers press "Record" for the same statement at the same moment | `RecordOnceIT.twoPeoplePressAtTheSameMoment` | 8 rounds of 12 lines, every line one payment; in 6 of 8 rounds both had recorded some of them |
| The same press three times at once, then the same step three times at once | `RecordOnceIT.theSamePressTwiceIsOneRun` | 6 rounds: one run, one payment a line |
| A colleague types the same payments by hand during the run | `RecordOnceIT.aPaymentTypedDuringTheRun` | 5 rounds: the line or the hand, never both |
| A colleague changes the lines during the run | `RecordOnceIT.aLineIsChangedDuringTheRun` | 5 rounds; a changed line leaves the run |
| The run is stopped (billing is busy before and in the middle) and goes on | `RecordOnceIT.aStoppedRunGoesOn` | stopped after 3 of 12, then 12 of 12 |
| A fault inside a split; a fault in the commit itself; the answer is lost after the commit | `LineRecorderIT.aSplitIsRecordedAsAWholeOrNotAtAll`, `aFaultInTheCommitLeavesNothing` | nothing half done; the next step goes on |
| Another person starts a run while one was left behind | `LineRecorderIT.aRunBelongsToThePersonWhoStartedIt` | the lines move to the new run |
| Two people choose flats for one line at the same moment | `StatementLineChangeIT.whoeverComesSecondIsTold` | 10 rounds: one 200, one 409, one choice |
| A receipt is reversed while the statement is matched | `RememberedPayerIT.aReversalWhileTheStatementIsOpened` | 8 rounds: the line always asks again |
| 500 lines while a colleague works (AC-7.6) | `RecordLockIT` | 500 lines in 23 s on GitHub and 47 s on a laptop; beside it 50 payments and a charge, none refused, the longest 129 ms (GitHub) and 221 ms (laptop) |

## 13. Deviations and decisions of part 2a

| # | Design | Built | Why |
|---|---|---|---|
| 13 | 13.8 does not name it | V44 also extends the CHECK of the reasons to set aside | `ALREADY_RECORDED` (13.4) would be refused by V43 |
| 14 | E7, E21: `Idempotency-Key` | the stored key is made of the sent key and of what is saved or confirmed with it | The same key with another file or other figures is another press and never a silent "saved" |
| 15 | E6: rows as lists in a list | `rows: [{cells: [...]}]` | The build rule of B-051 (`RequestListRulesTest`) allows no list directly in a list, because its length cannot be checked |
| 16 | `Line` of 4.3 | also `openAmount` and, in `known`, the other line | After one payment of a split was reversed only that part is open; 13.8 |
| 17 | "received from" is the main owner (D-11), nothing about a split | each payment of a split gets the main owner of **its own** flat; the line shows the first; one flat without an owner: a person types a name | Otherwise the name of one family stands on the receipt of another (privacy) |
| 18 | `RecordRun` has recorded, failed, remaining | also `otherLines` | A line that another run took over is none of the three |
| 19 | Nothing about two runs | a new run takes over the lines that wait in an older one | A run that somebody left behind must not block a statement. Only one run at a time has a line |
| 20 | Nothing about a change during a run | a line that a person or a new matching changes leaves the run | Only what was confirmed is recorded |
| 21 | 5.5: changes of a line take only the line row | they also take one lock of the society for lines (`LineChanges`), a reversal takes it after the billing lock; recording never takes it | A change matches its twins too; without the lock two changes could wait for each other |
| 22 | A-4: one update for the lines with `known_payment_id` | also lines "Already recorded" with the **reference** of the reversed payment | Several payments can add up to one line, and the line stores only the nearest |
| 23 | AC-9.1: "Check" after a reversal | it stays "Check" until a person chooses; HSP's own proposal is only a suggestion then (`RECEIPT_REVERSED` in `LineMatcher`) | The next matching would else put the money back on the same wrong flat, ticked |
| 24 | 5.5 step 7 | a flat that is gone also takes the choice back | Else the line stays ready and fails every time |
| 25 | `ACCOUNT_DIGITS_DIFFER` with the digits | the warning does not give the digits that were found | They are not stored and not needed: the screen says that they differ. Part 2b: a text without {{found}} |

Numbers 17, 19, 20, 22 and 23 touch money or privacy. Each goes to the careful side; the architect has not seen them.

**From T-6a, also not seen by the architect:** (a) a doubtful label beside a sure sign for another flat keeps the line "Check"; (b) the number that is added to a label (`A-101 & 102`) makes the line ask, also in a chain; (c) silent in the design: a number **before** a label (`101 & A-102`), `A-101 102`, a label glued to other letters (`A/C101` is still C-101), `M. B 302` counts as a label.

## 14. Findings that somebody has to decide

| # | Finding | For |
|---|---|---|
| F-6 | **AC-7.6 and F-004 contradict each other.** Payments, reversals, charges and opening balances wait up to 3 s for the billing lock. Cancelling a bill, the billing settings, the charge heads and a manual bill run do **not** wait (F-004, D-2): when a run holds the lock at that moment they say "Billing is busy" at once. During a long run somebody may have to press again. Seen in `RecordLockIT`: cancelling a bill during the run was refused once before it worked on GitHub (run 53155635404), not at all in the local run. Not changed, because it is a decision of F-004. Proposal: these four wait like payments do (`acquireWaiting`) | architect |
| F-7 | A receipt is reversed "by mistake" more than 12 months after the upload: the texts of the line are gone, so the remembered payer cannot be found and is **not** forgotten for that flat (AC-8.6). The Treasurer can delete it in the list (E25) | architect, low |
| F-8 | An unknown fault at one line (not a rule, a fault of the server) stops the step with an error, and the same line comes first again. A person can put the line on "not now"; then the run goes on. Nothing is recorded twice | architect, low |
| F-4 | `NoticeTimingIT`: green in every run of this part; "all notices, first page" 297 and 252 ms in 53155635404 and 53153906498 (limit 3,000). It was not red again, so the cause of the one red run is still not known | manager |

## 15. Test results of part 2a

| Where | What | Result |
|---|---|---|
| Local, unit | build rules, messages, matching (307 made-up lines: 108 with a sure sign for one flat, **108 Matched, 0 to a wrong flat**) | 434 green |
| Local, database | `StatementPreviewIT` 9, `StatementKnownLinesIT` 8, `StatementMatchIT` 10, `StatementLineChangeIT` 10, `LineRecorderIT` 12, `RecordOnceIT` 5, `RecordLockIT` 1, `RememberedPayerIT` 10, `StatementLogIT` 2, `StatementPermissionMatrixIT` 5, `StatementSchemaIT` 6, `SocietyWaitsIT` 6, `FlatImport*IT` 30 | green |
| GitHub | 53084589812 (T-6a), 53153906498 (T-9) ten of ten jobs green; 53149605852 (T-7) and 53151762530 (T-8) **red** in `RequestListRulesTest`: number 15 above, repaired in T-9 | |
| GitHub, last commit | see `HANDOFF.md` | |

**Not run:** the full suites locally (GitHub runs them); any screen; a real statement (Q12); a mail server for C-17; time and memory of the largest file (T-18). The time of 500 lines was seen on a laptop only.

## 16. Self-verification, part 2a

"API" means: done and tested through the address, the screen comes in part 2b.

| ID | Status | Evidence |
|---|---|---|
| AC-1.4 | ⚠️ screen only | T-14 |
| AC-2.1 to AC-2.7 | ✅ API | `StatementPreviewIT`, `StatementKnownLinesIT` |
| AC-3.1 to AC-3.5 | ✅ API | `StatementPreviewIT` |
| AC-3.6 | ✅ API | `StatementMatchIT.otherPaymentsOfTheBooksAsk`, `LineRecorderIT.whatChangedMeanwhileIsNotRecorded` (365 days ago is recorded) |
| AC-4.1, AC-4.2 | ✅ API | `StatementKnownLinesIT` |
| AC-4.3 to AC-4.7 | ✅ API | `StatementMatchIT`, `LineRecorderIT.whatChangedMeanwhileIsNotRecorded` |
| AC-5.1 to AC-5.8 | ✅ API | `StatementMatchIT.everyLineOfTheSampleIsWhatTheWorkedExampleSays`, `openLinesFollowTheDataOfTheSociety` |
| AC-6.1 to AC-6.4, AC-6.6 to AC-6.8 | ✅ API | `StatementMatchIT`, `StatementLineChangeIT` |
| AC-6.5 | ✅ API (never recorded), ⚠️ the filled form is T-16 | `LineRecorderIT.chequeAndCashLinesAreNeverReady` |
| AC-7.1 to AC-7.5, AC-7.7, AC-7.8 | ✅ API | `LineRecorderIT`, `RecordOnceIT`, `StatementMatchIT.anotherSocietySeesNothing` |
| AC-7.6 | ⚠️ payments and charges yes; four changes of bills do not wait (F-6) | `RecordLockIT` |
| AC-8.1 to AC-8.6 | ✅ API (F-7) | `RememberedPayerIT` |
| AC-8.7 | ✅ | `StatementSchemaIT.theCleanUpTakesTheTextsAndKeepsTheMoney`, `StatementCleanupJob` |
| AC-9.1 to AC-9.3 | ✅ API | `RememberedPayerIT` |
| AC-9.4 | ✅ | rule `STATEMENT_STAYS_ALONE` |
| AC-10.1 to AC-10.4 | ✅ API | `StatementMatchIT.theListIsNewestFirstWithTheGaps`, `StatementGapsTest`, `StatementLineChangeIT.aStatementIsDeletedWithItsTexts` |
| AC-11.1 | ✅ | `StatementPermissionMatrixIT` (every address, every role), 404 for another society in each test class |
| AC-11.2 | ✅ | `StatementPreviewIT`, `StatementKnownLinesIT`: nothing of the file is stored |
| AC-11.3 | ✅ | `StatementLogIT.withoutItsTextsALineIsStillKnown`, `StatementSchemaIT` |
| AC-11.4 | ✅ API | `LineRecorderIT.residentsReadNoBankText` |
| AC-11.5, AC-11.6 | ✅ | `StatementLogIT` (log at TRACE) |
| AC-11.7 | ⚠️ screen only | T-15 |
| AC-11.8 | ✅ limits, ⚠️ memory in T-18 | `StatementPreviewIT`, `StatementFileGateTest` |
| AC-11.9 | ⚠️ the error texts are there in en, hi, mr (drafts) | T-13 |
| AC-12.1, 12.2 | ⚠️ made-up lines only | `LineMatcherSetTest` |
| AC-12.3, 12.4 | ✅ | `MatchSetCoverageTest`, `NoRealDataTest` |
| AC-12.5 | ⚠️ seen once on a laptop, measured in T-18 | `RecordLockIT` |

**Self-check list:** (1) Every viewer: no address of this feature is open to a resident; what he reads of such a payment holds no bank text (`residentsReadNoBankText`); the receipts of a split carry the owner of their own flat (number 17). (2) Trap list of the design: money only through `PaymentService.record` (build rule); the form is validated by the recorder; the billing lock is the first statement of the transaction of a line; `next` refuses to run inside a transaction; the pause is outside; the reason of a refusal is stored in a second transaction; V43 is untouched; a reversal without a line works as before. (3) Deviations: section 13. (4) Inputs: amounts with three decimals, zero, negative, empty, too large; references and names with control and direction characters, line breaks, HTML, other digits (`StatementLineChangeIT`). (5) Screens: none yet. (6) Nothing weakened: section 11. (7) Clean push: see `HANDOFF.md`.
