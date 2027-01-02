# F-012.1 Bank statement upload and payment matching: Developer notes

**Author:** developer · **Date:** 2027-01-01 · **Round:** 1, part 1 (B-143, B-146, T-0 to T-6); part 2a (T-6a to T-12) from section 11 on; rework after the test report (T-22 to T-27) from section 38 on; a text that names another wing (T-28 to T-31) from section 47 on; the wing rule turned round (T-32 to T-35) from section 54 on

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
- [x] T-12a to T-15 (part 2b, first half), T-16 to T-18 (second half, sections 23 to 29)
- [ ] T-19: waits for two anonymous statements (Q12)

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
| T-12 | `StatementCleanupJob` (04:15 IST), `StatementLogIT`, registry, these notes | the commit of T-30 |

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

---

# Part 2b, first half: T-12a to T-15

## 17. What each task built

| Task | Status | What | Where |
|---|---|---|---|
| T-12a | ✅ | 20 made-up lines of design 14.4 with their answers (308 to 327), **committed before the rule**; then the rule: a short form glued to letters asks, an initial or a dot before a label asks, a number before a label makes it money for two flats, a flat with a sure sign is suggested first | `match-cases.json`, `LineTexts`, `LineMatcher` |
| T-12b | ✅ | Cancelling a bill, a month or a charge, the billing settings and the charge heads wait up to 3 seconds for the billing lock. A manual bill run still refuses at once | `BillCancelService`, `BillingSettingsService`, `ChargeHeadService`, `BillingLock` (text), `ARCHITECTURE.md`, ADR-013 (word "Built") |
| T-12c | ✅ | A fault of the server at one line: the line is failed with `SERVER_FAULT`, the step ends with `LINE_FAULT`, the next step goes on. The log names the classes of the exceptions and the place, never a value | `RunStop`, `LineFailure`, `RecordRunService`, `LineRecorder` |
| T-12d | ✅ | A receipt is reversed as a mistake after the texts are gone: every remembered payer of that flat is forgotten | `RememberedPayers.forget` |
| T-12e | ✅ | `RecordRun.changedLines`; `failedLines` counts only lines with a reason. The contract says which fields of the 26 answer records are always there (no change of an answer) | `RecordRun`, `StatementLineRepository.outcomes`, `statement/dto` |
| T-13 | ✅ | All addresses in the client with hooks, zod rules, the texts in en, hi and mr. They include the texts for T-16, the six of 13.8 and the six of 14.7 | `packages/shared/api/statements.ts`, `api/hooks/statements.ts`, `validation/statements.ts`, `i18n/locales` |
| T-14 | ✅ except `CountTabs` | Menu item with the number of open lines; S-63, S-66, S-67 | `web/src/components/statements`, `AppShell`, `DataTable.noteBelow` |
| T-15 | ✅ | `StepsCard` taken out of S-17; S-64 in three steps | `web/src/components/form/StepsCard.tsx`, `UploadStatementScreen` and its parts |

**Reused:** `ListPage`, `DataTable`, `FilterBar`, `useListState`, `useSearchText`, `ConfirmDialog`, `FileUpload`, `TickField`, `FormField`, `FormAlert`, `Loaded`, `PlainText`, `describeError`, `describeFailedRead`, `newRequestKey`. **New reusable:** `StepsCard`, `noteBelow`, `WholeDates`, `RunStop` (registry updated: yes).

## 18. Existing tests that changed, and why

| Test | Feature | Change | Why |
|---|---|---|---|
| `OpeningBalanceTimingIT` | F-004 | The probe "another billing write is refused at once" is now a manual bill run, no longer a new charge head | A charge head waits since T-12b; the bill run is the one that still refuses |
| `SocietyWaitsIT` | F-004/F-006 | Added: with three people waiting, a fourth who saves the billing settings is refused at once | The limit of waiting people now covers the new places too |
| `RecordLockIT` | F-012.1 | Added: cancel, settings and charge head beside a run of 500 lines | F-6 |
| `LineRecorderIT` | F-012.1 | 7 failed is now 6 failed and 1 changed | T-12e, design 14.6 |
| `StatementLogIT` (the new test of T-12c) | F-012.1 | Expects the classes of the exceptions, no longer the SQL state as well | The log lost the SQL state, because its class is allowed only in an approved list. The checks that no text, reference, name or amount is logged are unchanged |

Nothing was deleted, switched off or loosened. `OneTimeCancelIT.busyRefused` is unchanged and green; it takes about 6 seconds, because it now really waits.

## 19. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| 26 | A fault **after** the commit ends the step with `LINE_FAULT` too, although the line is recorded (design 14.6 wants it not marked). Then no result of the step is failed. S-65 must not say "could not be recorded" in that case, but read the run again | T-16 |
| 27 | S-64 ends with "The statement is saved" and a link to the list, because S-65 does not exist yet. A row of S-63 has no link to its statement for the same reason | T-16 |
| 28 | `CountTabs` is not built: only S-65 uses it | T-16 |
| 29 | The same press of "Continue" after a broken connection keeps its idempotency key, so a statement is not stored twice; another look at the file makes a new key. The design does not say this | architect, to see |
| 30 | The menu item stands in the main menu after "Billing" and only on the web | architect, to see |
| 31 | The texts of refusals come from the server in the language of the person; they are not repeated in the front-end | – |
| 32 | `S/O: B 302` (with a colon) is unchanged; `D-101, A-102` asks | T-19, real statements |
| 33 | The Hindi and Marathi texts are drafts of the developer. Nobody who speaks them as a first language has read them | product owner |

## 20. Screens looked at

In Chromium against an own server with made-up data. A script opened every state at **1280 and 390 px** and checked each for texts without a translation and for cut tables. The developer looked at the pictures: every state at both widths in at least one language, and most of them in all three. Opened in **en, hi and mr:** S-63 empty and filled with a gap; S-64 without an account, with the columns, with remembered columns, with "choose the row"; S-66 with the form and its errors, and the list; S-67 empty and filled; S-17 after `StepsCard` (its first two steps). **In English only:** S-64 with errors at the columns, another account with the tick, the figures, after saving, a chosen heading row, a refused PDF, "Change columns"; S-63 refused by a limit; S-67 with nothing found; the two questions (delete, switch off; 1280 px only). Bank texts with HTML, a formula, a web address and a very long word are plain text and stay inside the page. The account form was sent with Enter. A whole walk with the Tab key was not done in the browser (T-17).

**Repaired after looking:**
- A date broke after its hyphen on S-63 at 390 px, in the period and in the gap note: `WholeDates`.
- The longest choice of "How the amounts stand in the file" was cut at 390 px: shorter texts in three languages.
- "1 (rows 23)" now says "1 (row 23)".
- Too much room above "Read this row" at 390 px.

## 21. Test results

| Where | What | Result |
|---|---|---|
| Matching | 327 made-up lines, 115 with a sure sign for one flat | **115 Matched, 0 to a wrong flat**; no answer of the 307 older lines changed |
| Local, T-12b | 14 classes of F-004, F-005, F-006 and F-012.1 | 79 green. Beside a run of 500 lines: cancel 43 ms, settings 25 ms, charge head 31 ms, longest 170 ms |
| Local, `com.hsp.statement` and the contract | all integration tests, after the last change | 90 green (`com.hsp.statement` 89, contract 1); the generated contract did not change |
| Local, build rules | `GuardRailRulesTest` was red after T-12c (a SQL class outside the approved list) and is repaired; `RequestListRulesTest`, `ArchitectureRulesTest`, `ResourceRulesTest` | green |
| Local, front-end, full run | shared 1,353, phone 487, web 783; format, lint, types | green |
| GitHub | 53162984383 (T-12a), 53164436428 (T-12b) | ten of ten green |
| GitHub | 53165981273 (T-12d) | **red** in two jobs: the SQL class, and the contract of T-12c that was generated only with T-12e. Both repaired |
| GitHub | 53167890362 (T-12e) | **red** in one test: `StatementLogIT` still expected the SQL state. Repaired, see section 18 |
| GitHub, last commit | | see the report of this stage |

**Not run:** the full backend suite locally (GitHub runs it); a real statement (Q12, T-19); time and memory of the largest file (T-18); S-64 with an `.xlsx` in the browser (`.csv` only; both are covered by `StatementPreviewIT`); any other browser than Chromium.

## 22. Self-verification, first half of part 2b

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 to AC-1.3 | ✅ | `StatementLists.test.tsx`, S-66 |
| AC-1.4 | ✅ | `UploadStatementScreen.test.tsx` "has the only account in use chosen already" |
| AC-2.1 to AC-2.7 | ✅ | `UploadStatementScreen.test.tsx`, one test for each |
| AC-3.1, AC-3.4 | ✅ | S-64, step 3: figures and the warning about the balance |
| AC-7.4, AC-7.5 | ✅ API, ⚠️ screen in T-16 | `LineFaultIT`, `LineRecorderIT` |
| AC-7.6 | ✅ (F-6 closed), ⚠️ largest statement in T-18 | `BillingWaitIT`, `RecordLockIT` |
| AC-8.5 | ✅ | S-67, `StatementLists.test.tsx` |
| AC-8.6 | ✅ (F-7 closed) | `RememberedPayerIT` |
| AC-10.1 to AC-10.4 | ✅ | S-63 and the menu, `StatementLists.test.tsx`; the text of a gap is the one of N-11 |
| AC-11.1 | ✅ | Unchanged on the server; without `PAYMENTS_MANAGE` neither the menu item nor its request |
| AC-11.5 | ✅ | `StatementLogIT`, also for a fault of the database |
| AC-11.7 | ✅ for S-63, S-64, S-67; ⚠️ S-65 in T-16 | Component test and browser |
| AC-11.9 | ✅ for the four screens; ⚠️ S-65 in T-16 | Key tests, section 20 |

**Self-check list:** (1) Every viewer: no new address and no new field for a resident; the menu item needs `PAYMENTS_MANAGE`. (2) Trap list: answers of the test set before the rule; only the five places of 14.5 wait; no rule of the matching in the browser; the file is sent in the body, its name never in an address. (3) Deviations: section 19, none against the permission table. (4) Inputs: amounts and references through zod, hostile bank text in tests and in the browser. (5) Screens: section 20. (6) Nothing weakened: section 18. (7) Clean push: section 21.

---

# Part 2b, second half: T-16 to T-18

## 23. What each task built

| Task | Status | What | Where |
|---|---|---|---|
| T-16 | ✅ | S-65: account, period and sum, five tabs with counts, search, every action of a line (choose, divide, reference, name, tick, set aside, bring back, "It is this receipt"), and the recording in steps with its result. One flat in `FlatPicker`. The origin on the payment page. The payment form filled for a cheque. S-64 leads to S-65 after saving, a row of S-63 leads there too | `web/src/components/statements`, `bank-statements/[id]/page.tsx`, `CountTabs`, `FormDialog`, commit `cac982c8` |
| T-17 | ✅ | The worked example in Chromium with an `.xlsx`, at 1280 and at 390 px; the whole way with the keyboard alone, with a Tab walk over every control of S-64 and S-65 | `web/e2e/bank-statements.spec.ts`, `statement-world.ts`, `xlsx.ts`, commit `34c7b5ea` |
| T-18 | ✅, finding F-9 closed by T-20 | Time and memory of the largest statement measured; three slow places repaired without a change of a rule; the README section "Bank statements" | `StatementSpeedIT`, `README.md` |

**Repaired in T-18, the answers stay the same:**

1. `ResidentAccessService.summaries` loaded each person with a query of its own. It is now one query for each 1,000 people. Bills, payments, expenses and flats use it too, so look at the names and numbers there.
2. `MatchFacts` worked out for each line which flats owe its amount and sorted the flats by label. Both are now worked out once.
3. `StatementLineRepository.findWithReference` and `findOpenWithReference` asked for the typed and the read reference in one "or". They are now two questions, one for each index. A typed reference still replaces the read one.

## 24. Existing tests that changed, and why

| Test | Change | Why |
|---|---|---|
| `UploadStatementScreen.test.tsx` | "The statement is saved" is now the way to `/bank-statements/[id]` | S-64 leads to S-65, as the design says |

Nothing was deleted, switched off or loosened.

## 25. Finding for the architect

| # | Finding | For |
|---|---|---|
| F-9 | **CLOSED with T-20 (section 30).** It was: **R-12 is not met for the largest statement (5,000 lines, 2,000 flats).** Matching takes more than the 2 seconds of R-12, also after the repairs. When a receipt is reversed in that moment, the reversal holds the billing lock and waits for the lines; a payment pressed at the same moment can then be refused with "Billing is busy" after 3 seconds. Nothing is lost or counted twice, and the next press works. Without a reversal at that moment payments do not wait. The cure named in the design is a matching in steps of 500 lines; that changes how the lines are locked, so it was not built without the architect. A statement of 1,000 lines in the same society stayed inside both limits and nobody was refused. `StatementSpeedIT` therefore allows that refusal (409) and no other failure. When F-9 is repaired, it must allow 200 and 201 only, and no wait of 3 seconds | architect, then the developer |

F-5 is still open for the product owner, with Q12.

## 26. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| 34 | **Corrected with T-21 (section 30).** It was: the link to the payment form of a cheque holds flat, amount, day, mode and cheque number in the address. The design asks for the filled form, but its rule also says that nothing of a line goes into an address. There is no name, bank text or UPI ID in it | architect, to confirm |
| 35 | The cheque date stays empty on purpose (the statement does not know it), and the form has no way back to the statement | architect, to see |
| 36 | "It is this receipt" is not offered when that receipt was reversed or has another amount | tester |
| 37 | Dividing is offered only for a transfer, and no flat is chosen for cash, because HSP does not record these lines (AC-6.5) | tester |
| 38 | After "changed by someone else" the dialog takes no second press; the line is read again. Every refused press and every change of money reads the statement again | tester |
| 39 | The recording goes on only while the page is open. When it was left, "Record" goes on with what is open | architect, to see |
| 40 | When earlier lines of the same statement already settle the dues of a flat, the line says "Earlier lines of this statement for the flat are counted in." | tester |
| 41 | A file whose lines are all known still becomes a statement with no lines, and S-65 says so | architect, to see |
| 42 | "They are still open" in the result follows AC-7.4, although a line that is refused because it is in the books turns to "Already recorded" at the next matching | tester |
| 43 | The focus stays in the recording panel after each step; the walk with the keyboard showed that it was lost | – |
| 44 | The texts of S-65 in Hindi and Marathi are drafts of the developer, like number 33 | product owner |

## 27. Screens looked at

In Chromium, against an own server with made-up data, at **1280 and 390 px**. In **en, hi and mr:** the tabs of S-65 and the states of the recording. In at least one language: the dialogs for flat, dividing (also with `1e2`), reference, name, name of a divided line, setting aside and recording; a divided and a reversed line; the recording while it goes on, busy, with a fault and a failed line, with a fault and no failed line, without a connection, finished with its three sentences; S-63; the columns of S-64; the filled cheque form; the origin on the payment page.

**Repaired after looking:** the rows stand at the top, the buttons of a line are not grey on a phone, the link of a receipt does not break, and a statement without a new line has its own text.

## 28. Test results

| Where | What | Result |
|---|---|---|
| Local, T-16 and T-17 | full runs of web, shared and phone (487); lint, types, format | green |
| Local, browser | `bank-statements` 3, `billing` 3 | green |
| GitHub 53180332657 | T-16 and T-17 | ten of ten green |
| Local, T-18 | all tests of `com.hsp.statement` and `com.hsp.people`, `GuardRailRulesTest`, `RequestListRulesTest`; then the tests of flats, bills, payments and expenses that use `summaries` | green |
| GitHub, last commit | T-18 and these notes | see the report of this stage |

**Not run:** the full backend suite locally (GitHub runs it); a real statement (Q12, T-19); a browser other than Chromium; a screen reader; a real phone; the measurements on a server like the real one.

## 29. Self-verification of the whole feature

"API" = on the server, "screen" = component test or browser test. `Screen` = `StatementScreen.test.tsx`, `Browser` = `bank-statements.spec.ts`.

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 to AC-1.3 | ✅ | `BankAccountIT`; `StatementLists.test.tsx` |
| AC-1.4 | ✅ | `UploadStatementScreen.test.tsx` |
| AC-2.1 to AC-2.7 | ✅ | `StatementPreviewIT`, `StatementKnownLinesIT`, `UploadStatementScreen.test.tsx`; Browser with an `.xlsx` |
| AC-3.1 to AC-3.5 | ✅ | `StatementPreviewIT`; figures and balance warning on S-64 |
| AC-3.6 | ✅ | `StatementMatchIT.otherPaymentsOfTheBooksAsk`, `LineRecorderIT.whatChangedMeanwhileIsNotRecorded` |
| AC-4.1, AC-4.2 | ✅ | `StatementKnownLinesIT`; Screen "a file without a new line" |
| AC-4.3 to AC-4.6 | ✅ | `StatementMatchIT`, `LineRecorderIT`; Screen "a line that is in the books already says so" |
| AC-4.7 | ✅ | `StatementMatchIT`; Screen "matches the lines once before it reads them" |
| AC-5.1 to AC-5.6 | ✅ | `StatementMatchIT.everyLineOfTheSampleIsWhatTheWorkedExampleSays`, `LineMatcherTest`, `LineMatcherSetTest`; Browser |
| AC-5.7 | ✅ | Screen, two tests |
| AC-5.8 | ✅ | `StatementMatchIT.openLinesFollowTheDataOfTheSociety` |
| AC-6.1 to AC-6.4 | ✅ | `StatementLineChangeIT`, `StatementMatchIT`; Screen; Browser |
| AC-6.5 | ✅ | `LineRecorderIT.chequeAndCashLinesAreNeverReady`; Screen; `RecordPaymentScreen.test.tsx` "opened for a cheque of a bank statement" |
| AC-6.6 | ✅ | `StatementLineChangeIT`; Screen, set aside and bring back |
| AC-6.7 | ✅ | `StatementLineChangeIT`: each choice is stored at once |
| AC-6.8 | ✅ | `StatementLineChangeIT`; Screen (number 38) |
| AC-7.1 to AC-7.3 | ✅ | `LineRecorderIT`; Screen, run tests; Browser |
| AC-7.4 | ✅ | `LineRecorderIT`, `LineFaultIT`; Screen, three sentences |
| AC-7.5, AC-7.8 | ✅ | `RecordOnceIT`; Screen, double press and lost connection |
| AC-7.6 | ✅ while lines are recorded, and since T-20 while the largest statement is matched or saved | `RecordLockIT`, `BillingWaitIT`; `ReversalLockIT`, `StatementSpeedIT` |
| AC-7.7 | ✅ | `StatementMatchIT`; `PaymentScreen.test.tsx`; Browser |
| AC-8.1 to AC-8.4, AC-8.6 | ✅ | `RememberedPayerIT` |
| AC-8.5 | ✅ | `RememberedPayerIT`; S-67, `StatementLists.test.tsx` |
| AC-8.7 | ✅ | `StatementSchemaIT.theCleanUpTakesTheTextsAndKeepsTheMoney` |
| AC-9.1 to AC-9.3 | ✅ | `RememberedPayerIT`; Screen, reversed line; Browser |
| AC-9.4 | ✅ | build rule `STATEMENT_STAYS_ALONE` |
| AC-10.1 to AC-10.4 | ✅ | `StatementMatchIT.theListIsNewestFirstWithTheGaps`, `StatementGapsTest`, `StatementLineChangeIT.aStatementIsDeletedWithItsTexts`; `StatementLists.test.tsx` |
| AC-11.1 | ✅ | `StatementPermissionMatrixIT`; `PaymentScreen.test.tsx`: the origin is not asked for without the right |
| AC-11.2 | ✅ | `StatementPreviewIT`, `StatementKnownLinesIT` |
| AC-11.3 | ✅ | `StatementLogIT.withoutItsTextsALineIsStillKnown`, `StatementSchemaIT` |
| AC-11.4 | ✅ | `LineRecorderIT.residentsReadNoBankText` |
| AC-11.5, AC-11.6 | ✅ | `StatementLogIT` |
| AC-11.7 | ✅ | `StatementPreviewIT`; Screen, first line test |
| AC-11.8 | ✅ | `StatementPreviewIT`, `StatementFileGateTest`; the memory was measured and fits (README) |
| AC-11.9 | ✅, texts are drafts (33, 44) | key tests of the texts; sections 20 and 27 |
| AC-12.1, AC-12.2 | ⚠️ **made-up lines only** | `LineMatcherSetTest`; real lines with T-19 |
| AC-12.3, AC-12.4 | ✅ | `MatchSetCoverageTest`, `NoRealDataTest` |
| AC-12.5 | ✅ on a laptop; on GitHub with the run of the last commit | `StatementSpeedIT` |

**Self-check list:** (1) Every viewer: no new address for a resident; the origin of a payment is asked for and shown only to who may record payments. (2) Trap list: after `LINE_FAULT` the run is read again and nothing is asked by itself; failed, changed and taken-over lines are three sentences; a divided line shows no single owner; the hint of Q28 stands before typing; no rule of the matching in the browser. (3) Deviations: section 26, none against the permission table; number 34 needs the word of the architect. (4) Inputs: `1e2`, wrong sums and hostile bank text in the component tests. (5) Screens: section 27. (6) Nothing weakened: section 24; the refusal that `StatementSpeedIT` allowed (F-9) is no longer allowed since T-20. (7) Clean push: see `HANDOFF.md`.

---

# Third round: T-20 and T-21 (2027-01-02)

Design: `02-design.md` section 15. Two commits (T-20 `5024bf65`, T-21 `02abf365`), each with its tests. The tests were written first and seen red.

- [x] T-20 a reversal takes the lock of the statement lines before the billing lock (A-11)
- [x] T-21 the cheque form is filled inside the tab, no address fills it (A-12); the sentence "keep this page open"
- [x] T-22 tests first: eight changed answers, 124 new lines, references, kinds, two property tests (rework of 2027-01-02, from section 38 on)
- [x] T-23 the turned-round rule for a sure sign (BUG-1, BUG-2, BUG-5, O-1 to O-3)
- [x] T-24 the first kind word decides (BUG-4)
- [x] T-25 references through a key, V45, the form of F-005 (BUG-3)
- [x] T-26 three values of the contract, three texts in three languages
- [x] T-27 notes, registry, README
- [x] T-28 to T-31: a text that names another wing asks in every form (from section 47 on)
- [ ] T-19 waits for two anonymous statements (Q12)

## 30. What each task built

| Task | What | Where |
|---|---|---|
| T-20 | `PaymentService.reverse` publishes `PaymentReversalStarts` as its first statement. `PaymentReversedListener` takes the lock of the lines there with `LineChanges.lock`, so a waiting reversal has one of the few waiting places and can be refused by that limit before anything is changed (also when many reversals of one payment are pressed at once). Then comes the billing lock. The listener of `PaymentReversed` keeps its call as a second guard. Matching, saving and recording are not touched | `com.hsp.billing.event`, `PaymentService`, `PaymentReversedListener`; comments of `LineChanges`, `BillingLock`, `PaymentReversed` |
| T-21 | "Record cheque" leads to `/dues/{flatId}/pay` and leaves flat, amount, day, mode and number in the `sessionStorage` of the tab. The form takes them once, removes them, and uses only what passes the checks of before. The page reads nothing from the address; `linkFilters.recordPayment` and the property `filled` are gone. New text of `statements.run.keepOpen` in en, hi, mr | `web/src/lib/paymentHandOver.ts`, `RecordPaymentScreen`, page of S-29, `LineCells`, `lineParts` |

**F-9 is closed and AC-7.6 is met** for the matching and the saving at every size: a payment never waits behind a reversal that waits for the lines.

## 31. Three things checked for T-20

| Question | Answer |
|---|---|
| Does the listener run in the same thread and the same transaction? | Yes. The events are handed over directly: the product has no asynchronous listener and no event publisher of its own. `AdvisoryLock` refuses to work without a running transaction. `ReversalLockIT` shows the lock held while the reversal tries for the billing lock, and free after its end |
| Does the reversal see what the matching committed while it waited? | Yes. The transaction has the usual level of PostgreSQL ("read committed"), so each question sees what is committed when it is asked; only the export uses another level. Before the lock nothing is read: the event is empty, no session of the database layer is open before the transaction, and the right of the person is asked again after both locks. I-2 is the proof |
| Does anything else reverse a payment, or ask for the lock of the lines while it holds the billing lock? | No. `Payment.reverse` and `DuesLedger.reversePayment` are called only by `PaymentService.reverse`, and that only by its address. The lock of the lines is asked for by the matching, the saving, the start of a run, the changes of a line, the deletion of a statement, and the reversal. Only the reversal and `LineRecorder` take the billing lock in this module, and the recorder never asks for the lock of the lines |

## 32. Tests, red before and green after

| Test | Before | After |
|---|---|---|
| I-1 `ReversalLockIT.paymentsDoNotWaitBehindAReversalThatWaitsForTheLines` | red: `BILLING_BUSY` | green |
| I-2 `ReversalLockIT.whatAMatchingHidWhileTheReversalWaitedIsOpenAgain` | green, as the design says: it is the guard of today. Red when both calls for the lock are taken out (tried, not committed) | green |
| I-3 `aReversalHasTheLinesBeforeItTriesForTheBills` | red: the reversal did not have the lines | green |
| I-3 `aReversalThatGivesUpLeavesTheLinesFree` | green: it guards against a lock that is left behind | green |
| I-4 `SocietyWaitsIT.aReversalThatFindsThreeWaitingIsRefusedAtOnce` | red: no answer | green |
| I-5 `ReversalLockIT.everythingAtOnce` | red, but only because the first version of the test asked one person's matching too often (see number 47); so **not** seen red for the old order | green |
| `StatementSpeedIT`, only 200 and 201 | red: payments refused with 409 | green |
| `RecordPaymentScreen.test.tsx`, block "opened for a cheque" (19 cases) | 19 red | green |
| `StatementScreen.test.tsx`, the cheque and the running recording | 2 red | green |
| `translations.test.ts`, the sentence names the button (3 languages) | 3 red | green |
| `bank-statements.spec.ts`, "a cheque fills the payment form inside the tab" | written with the change, not seen red | green |

## 33. Existing tests that changed, and why

| Test | Change | Why |
|---|---|---|
| `StatementSpeedIT` | Only 200 and 201 are allowed, each payment has to answer inside 3 seconds. The matching has the lines first, then the reversal waits, then the payments are pressed | F-9 is closed. Without the fixed order the reversal often came before the matching, and the test showed nothing |
| `SocietyWaitsIT` | Its helper that holds a lock moved to `OwnerJdbc.holding`; one test added | Used by three classes now |
| `RecordPaymentScreen.test.tsx` | The test with the property `filled` became the block for the hand-over | The property is gone (A-12) |
| `StatementScreen.test.tsx` | The address of "Record cheque" holds no value; the new sentence | A-12, 15.8 |
| `linkFilters.test.ts` | The cases of `recordPayment` are gone | The function is gone; its cases are in `RecordPaymentScreen.test.tsx` now |
| `PaymentsSecurityTesterIT.eightReversalsEightWaiversAndEightSameFormsAtOnceChangeTheBooksOnce` (**F-005**) | Eight reversals of one payment at once: still exactly one 200 and one audit row, seven refused. A refusal may now also be 429 "society busy", not only 409. New: the code of each refusal is checked, and the next press says "already reversed" | Since A-11 a reversal waits in one of the three places of the society (15.3 point 2, 15.8). The first GitHub run of T-20 was red here; locally all eight had found a place, so it depends on the moment. I-4 shows the refusal without depending on it |

Nothing was switched off. No other test of F-005 changed.

## 34. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| 45 | "Record cheque" pressed with Ctrl, Shift, Alt or Cmd hands nothing over. Otherwise the entry would stay in this tab, and the form of that flat would be filled later without a reason. The form in the new tab is empty, as Q31 says | architect, to see |
| 46 | The word "all" was let through by `linkFilters.recordPayment`, because it empties a filter of a list. For the hand-over it is no value and is left out | – |
| 47 | One person may open a statement only some times in a minute. I-5 changes the person, the limit is not touched | – |
| 48 | A test in the browser for the cheque was added, although 15.9 asks for it only "if the spec walks the cheque": only there the real address and the history of calls can be seen | tester |
| 49 | The first half of AC-12.5 (from the file to the matched list) has little room on a small computer: `StatementSpeedIT` went over its limit once while other programs of the developer ran beside it, and is green alone and on GitHub. T-20 does not touch this part | tester, Manager |
| 50 | "Record cheque" can be pressed while a recording runs, as before; it leaves the page, so the recording stops. The new sentence says what that means | architect, to see |

**Finding F-10 (Manager, Minor):** the test "zod without eval" of the shared package went over its time once, in the full local run with all files side by side; it loads the whole validation package inside its own time. It is green alone, in the full run with one package after the other, and on GitHub. The same kind as B-146, not caused by T-21, and not changed here.

## 35. Screens looked at

In Chrome, own server, made-up data, **1280 and 390 px, in en, hi and mr:** the filled form of a cheque, and S-65 while it records with the new sentence. Nothing is cut and nothing is wider than the window. In the browser test also: the form loaded again and the form opened with values in its address, both empty. The Hindi and Marathi sentences are drafts.

## 36. Test results

| Where | What | Result |
|---|---|---|
| Local | `ReversalLockIT` 5, `SocietyWaitsIT` 7, `StatementSpeedIT` 1 | green |
| Local | all integration tests of `com.hsp.statement` (without `StatementSpeedIT`, above), payments, reversals, waiting for locks, one-time charges, late fees, opening balances, `SocietyWaitsIT`: 329 in 56 classes | green |
| Local | `GuardRailRulesTest` 43 with its example tests 78, `RequestListRulesTest` 2 | green |
| Local, front-end | shared 1,356, web 849, phone 487; lint, types, format | green, after one red as told in F-10 |
| Local, browser | `bank-statements` 4 of 4 | green |
| GitHub 53202325554 | T-20 and T-21 | nine of ten green; `backend-integration-1` red in the test of F-005 named in section 33, repaired |
| GitHub | the run of the last commit | see the report of this stage |

**Not run:** the full backend suite locally (GitHub runs it); the other browser tests locally (GitHub); I-5 against the old order of the locks with the corrected test; the saving of the largest file beside a reversal (I-1 stands for it, because it holds the same lock); a real statement (Q12, T-19); another browser, a screen reader, a real phone.

## 37. Self-verification of T-20 and T-21

| ID | Status | Evidence |
|---|---|---|
| T-20, 15.3 points 1 to 5 | ✅ | sections 30 to 32 |
| AC-7.6 | ✅ | `ReversalLockIT`, `StatementSpeedIT`, `RecordLockIT`, `BillingWaitIT` |
| AC-9.1 to AC-9.3 | ✅ | `RememberedPayerIT` unchanged and green; I-2, I-5 |
| T-21, 15.5 and 15.8 | ✅ | `RecordPaymentScreen.test.tsx`, `StatementScreen.test.tsx`, `translations.test.ts`, `bank-statements.spec.ts` |
| AC-6.5, the rule of section 7, AC-7.2 | ✅ | the same |
| The other criteria | unchanged | section 29 |

**Self-check list:** (1) Every viewer: no address, no right and no field changed; the right is asked again after both locks. (2) Trap list: order of the locks (section 31), the second call stays, one read of the entry also when React runs an effect twice. (3) Deviations 45 to 50: none against the permission table. (4) Inputs: `1e2`, negative, too many decimals, empty, HTML, a number instead of a text, "all". (5) Screens: section 35. (6) Nothing weakened: section 33. (7) Clean push: see the report of this stage.

# Rework of 2027-01-02: T-22 to T-27 (BUG-1 to BUG-5)

## 38. What each task built

| Task | What | Where |
|---|---|---|
| T-22 | Tests only, red first. `match-cases.json` has 451 lines: eight answers changed as 16.7 says, 124 new lines of 16.8 with their answers written by hand, two new made-up societies. `ReferenceKeyTest`, `OnlySaferTest` (two property tests), kinds and pieces of 16.3 in `LineTextsTest` | `f2c88c0f` |
| T-23 | The whole rule for a sure sign in one class, `SureSigns`: is the label whole (16.4), is the rest of the text explained (16.5). `FlatWords` only finds now; `addedTo`, `inFrontOf`, `isInitial` and the lists they used are gone. Words are data in `statement-words.json`. A bill that is named only by its last part is looked up (`BillQueryService.flatsOfLiveBillsInAnyYear`) | `3431d708` |
| T-24 | The first word on `cheque`, `cash` or `electronic` gives the kind | `5aba6d64` |
| T-25 | `ReferenceKey` and `hsp_reference_key` (V45), used at every place of the table in 16.9; rows 1a, 1d, 1d′ and 1g; `REFERENCE_ALIKE`; the question of the payment form (F-005). 19 new lines in `match-cases.json` (470 now) | `e4af025d` |
| T-26 | `TEXT_NOT_CLEAR`, `MONEY_BACK`, `REFERENCE_ALIKE` in contract, client and three languages | `ca2d92cc` |

## 39. Counts, made with the product

"Sure" means Matched by HSP's own answer. The old numbers come from the code of `c631f267`, the new ones from this code; both read every line of both sets.

| Set | Sure before | Sure after | What changed |
|---|---|---|---|
| The 327 older lines of `match-cases.json` | 115 | 107 | The eight of 16.7: 22, 47, 156, 158, 305, 307, 324, 326 |
| The 74 lines of the tester | 40 | 19 | 20 of his "M" lines were sure, 19 are (49 is the one of 16.7). The 20 others ask now: 20, 32 to 37, 39, 40, 41, 45, 46, 53, 63, 66, 67, 70 to 73. His lines 65 and 66 are "Already recorded", 67 is "Check" |
| The 124 new lines | 110 | 34 | **76 of the 90 lines that must ask were wrongly sure in the old code.** All ask now |
| Matched to a wrong flat, all 470 and 74 lines | | **0** | |
| Lines that asked and are sure now | | **0** | |

The counts of the design are right, except the split of the 124 lines: 90 must ask, 32 are sure and 2 are the pinned limits (the design says 88, 34 and 2). **AC-12.2 stays at 126 of 135, 93 %,** the finding of 16.7. No older line changed its state outside the table. Signs changed on two lines that stay "Check": 189 and 190.

## 40. Tests, red before and green after

| Test | Before the change | After |
|---|---|---|
| `LineMatcherSetTest` with the new lines | red | green |
| `OnlySaferTest`: 32 pieces beside every sure line of both sets | red, many thousand texts stayed sure | green |
| `OnlySaferTest`: a line that is sure now was sure before; hostile texts | green, as it must be | green |
| `LineTextsTest`, kinds and pieces | 20 of 106 red | green |
| `LineMatcherTest`, labels at their borders and at the cut | 2 red | green |
| `ReferenceKeyTest` | 8 of 15 red | green |
| `StatementSureSignIT` (BUG-1, BUG-2, BUG-5, O-2 through the server) | written with the change, not seen red; the same texts are red in the sets above | green |
| `StatementReferenceIT` (BUG-3 through the server) | 6 of 7 red. The seventh, a bank that pads every reference, was green because the payments were near; it was made harder (typed two weeks earlier) and then only run with the new code | green |
| `ReferenceKeyIT` (SQL and Java, the form of F-005) | 3 of 3 red | green |
| `MigrationStepIT.referencesFromBeforeV45GetTheirKey` | written with V45 | green |
| `StatementScreen.test.tsx`, two signs and the hint | 3 red without the texts | green |

**Slow patterns:** `OnlySaferTest` and `LineTextsTest` read texts of the full length made of digits, labels, signs, joining words and half UPI IDs; each has to answer in a few milliseconds.

## 41. Existing tests that changed, and why

| Test | Change | Why |
|---|---|---|
| `LineMatcherTest.labelsAtTheBorder` | Three lists now: matched, asked, nothing | The rule of 13 and 14 that it held is withdrawn (16.4, 16.5) |
| `StatementMoneyTesterIT`, `StatementSpeedIT`, `bank-statements-tester.spec.ts` | The made-up texts of their many sure lines hold no running number any more (`A-302 PART 7`, `OWNER 7/S-7`) | A number HSP cannot place asks (U-3). The tests are about recording, locks and time and need sure lines; their checks and limits are as before |
| `OnlySaferTest` (new in T-22, changed in T-23) | Two of its expectations were mine and wrong: `12` behind a day and a month is a year, and a remembered payer who writes the number of his own flat names nobody else (16.5 O-2) | The rule was not bent: both are in the design |
| `MigrationStepIT.labelsFromBeforeV42GetTheirOrder` | Leaves the new made column out when it compares the rows | V45 adds it |
| `HealthAndFlywayIT` | V45 in the list | |
| Three expected lists of signs of T-22 (47, 190, 369) | 47 also has `NAME`, 190 also names B-102, 369 has three flats with that number | I had written them wrongly; 16.6 gives the other weak signs. State and flat are as the design says |
| `ComplaintScreen.resident.test.tsx` (phone, F-009) | Waits until the button is closed | Finding F-12 |

Nothing was switched off or made weaker.

## 42. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| **51** | **V45 has a stored generated column `reference_key` on `payment` and on `statement_line`; 16.9 says "no column".** An index over the function alone is not used: under row level security PostgreSQL uses an own function in an index only when it is marked leakproof, which needs a superuser. Every question would read all payments of the society. The column follows V42 (`flat_label_sort`); no stored value changes and no code fills it. The other way would be functions that go round row level security; that widens a protected list, so I did not take it. The three indexes on the whole reference are dropped, nothing uses them any more | **architect, to confirm** |
| 52 | P-4 taken word for word would remove a short rest (`5` of `000005`) from other numbers and could make a line sure. The form without zeros is removed only when six or more characters are left | architect, to see |
| 53 | A sign that is on no list (`"`, `*`, `&`, `)`) directly in front of a short label asks | architect, to see |
| 54 | U-3 and U-5 also count pieces of the label of another flat, so `TEXT_NOT_CLEAR` may stand beside two suggested flats. No state depends on it | – |
| 55 | **Possible gap, not built:** O-3 knows only blanks or one dot between a letter and the word "wing". `B-WING A-101`, and `302 B-WING` behind a remembered payer, stay Matched. Of two places the text may name, the money goes to the one written as a label, or to the remembered flat | **architect, to decide** |
| 56 | T-26 is a commit of its own, as 16.14 orders it, so the contract follows T-23 and T-25 in the next commit. They were pushed together | – |

**F-11:** see 51. **F-12 (Manager, Minor):** the GitHub run of the commit before this stage (53229408966, documents only) was red in one phone test of F-009, "closed meanwhile". The message comes with the refused send, the button closes with the complaint that is read again after it, and the test looked at the button without waiting. Repaired in the test (`90db4d96`); the red moment could not be produced again on purpose, the cause is read from the code. The product is right.

**F-13 (Manager, Minor; not from this stage, not repaired):** `OperatorWarningsIT.aComplaintThatFailsInEveryRunIsToldOnceADayAndWhenItEnds` is red when all integration tests run one after the other on one database. It plays one day in steps of five minutes, and the clock of the tests goes on with the real time as well. With the more than 3,000 societies that the earlier classes leave behind, each step takes seconds, so the day is over a few steps too early and the second mail comes before the test expects it (after 297 runs, not 300). Alone, on an empty database, all 6 tests are green, and so they are on GitHub, which divides the classes. The product is right; the test needs a clock that stands still between two steps. This stage changes nothing in complaints or warnings.

## 43. V45 and the real server

- **V45 on a filled database** (`MigrationStepIT.referencesFromBeforeV45GetTheirKey`): a database of V44 with about 20,000 payments and 10,000 lines, among them the 34 made-up references of `ReferenceKeyTest`, is migrated by an owner without superuser rights. Every row gets the key that Java gives, and no other value changes. The application starts on it, and for its own role, with row level security on, the database uses both new indexes without any help.
- **BUG-1, BUG-2, BUG-4, BUG-5, O-2 and BUG-3 once more on an own running server** with the built web app: 14 lines uploaded, three payments typed by hand before. Three sure lines were ticked, one press recorded exactly these three. Nothing of the others was recorded: a cut UPI ID gives "No match", a second number, a second bill and a return ask, the reference with zeros is "Already recorded" (typed the day before) or "Check" (typed earlier), the one with another prefix asks.
- The same run showed deviation 55: `B-WING A-301` was matched and recorded for A-301.

## 44. Screens looked at

S-65, tab "Check", in Chrome at **1280 and 390 px, in en, hi and mr:** a line with one suggested flat shows "cannot read for sure" or "money came back" as its reason, a line with a receipt shows "almost the same". Nothing is cut and nothing is wider than the window. The Hindi and Marathi texts are drafts; for the reader of the texts (B-024): the Marathi ones say "मजकूर" for the bank text, the older texts of the same screen say "तपशील".

## 45. Test results

| Where | What | Result |
|---|---|---|
| Local | all backend unit tests, 2,249 | green |
| Local | all integration tests without `StatementSpeedIT`, one after the other on one database: 2,685 | **2,682 green, 2 skipped as before (`ClamAvScannerIT`, one of `PeopleTesterIT`), 1 red: `OperatorWarningsIT`, see F-13** |
| Local, with nothing beside it | `StatementSpeedIT`, twice, the second time to read its figures | green, inside every limit |
| Local, front-end | shared 1,356, web 852, mobile 487; lint, types, format | green |
| Local, browser | `bank-statements`, `bank-statements-tester`, `payments`: 13 of 13 | green |
| GitHub | run 53239659436 of the last code commit (`ca2d92cc`), ten jobs | green |

**Not run:** the other browser tests locally (GitHub runs them); a real statement (Q12, T-19); V45 on a database of a million payments; another browser, a screen reader, a real phone.

## 46. Self-verification of T-22 to T-27

| ID | Status | Evidence |
|---|---|---|
| T-22 | ✅ | `f2c88c0f`, section 40 |
| T-23: BUG-1, BUG-2, BUG-5, O-1 to O-3 | ✅ | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest`, `StatementSureSignIT`, section 43 |
| T-24: BUG-4 | ✅ | `LineTextsTest`, `TesterLinesTest` line 60 |
| T-25: BUG-3 | ⚠️ built and tested; deviation 51 waits for the architect | `StatementReferenceIT`, `ReferenceKeyIT`, `ReferenceKeyTest`, `MigrationStepIT` |
| T-26 | ✅ | `StatementScreen.test.tsx`, section 44 |
| T-27 | ✅ | this part, registry, README |
| AC-4.3, AC-4.4, AC-4.6, AC-4.7 | ✅ | `StatementReferenceIT`, lines 452 to 470 |
| AC-5.3, AC-5.6, AC-6.5 | ✅ | the sets, `StatementSureSignIT`, `StatementScreen.test.tsx` |
| AC-12.1 | ⚠️ 0 of 544 made-up lines go to a wrong flat; deviation 55 and the limits of 16.13 stay | section 39 |
| AC-12.2 | ⚠️ 93 %, the finding of 16.7 | section 39 |
| AC-12.3 | ✅ | `MatchSetCoverageTest` |
| The other criteria | unchanged | section 29 |

**Self-check list:** (1) Every viewer: no address, right or field is new; only three more values. The question of the payment form shows what it showed before, to the same people. (2) Traps of the handoff note: the answers of the tester are untouched (compared by a script), nothing stored is rewritten, `LineKeys` is not touched, cheque numbers keep their zeros (`StatementReferenceIT.aPaddedChequeNumberAsks`), `billing` does not use `statement` (build rule). (3) Deviations 51 and 55 go to the architect. (4) Inputs: hostile and very long texts, zeros only, 35 characters, no digits. (5) Screens: section 44. (6) Nothing weakened: section 41. (7) Clean push: run 53239659436 green; the commit after it holds documents only.

## 47. What T-28 to T-31 built (design section 17)

| Task | What | Where |
|---|---|---|
| T-28 | Tests only, red first: the 151 lines of 17.1 as cases 471 to 621 with their answers written by hand from the rule; six new pieces with a wing B in `OnlySaferTest`; the test that each of the 13 lines that become sure asks with every other wing; the time of the new search | `628edba9`, tests of the time and of point 57 in `2ef7a365` |
| T-29 | The four rows of 17.1 in `SureSigns`. `wingNames` is the one method that says what a wing word names; O-3 and U-3 (g) use it. Ten words in `statement-words.json` (`wingWords` only). Nothing else of the product changed | `2ef7a365` |
| T-30 | `StatementSureSignIT.aTextThatNamesAnotherWingIsNotTicked`: the three lines of the design between four sure ones, for a payer whom HSP remembers from a statement recorded before. One press records only the four | the commit of T-30 |
| T-31 | These sections, the release note "F-012.1 (V43 to V45)" in the README (the sentence on V45 is taken out of the Phase 1 note), registry rows of `ReferenceKey` and `SureSigns` | |

Not touched: V45, every address, field, contract, text and screen, `LineTexts`, `LineMatcher`, `FlatWords`, and `tester-match-cases.json`.

## 48. Counts, made with the product

The state of every line of both sets was written out with the code of `85f68e22` and with the new code, and compared.

| What | Count |
|---|---|
| Lines matched to a wrong flat, all 621 and 74 | **0** |
| Of the 151 new lines: matched before, ask now | 68, as the design says |
| Asked before, ask now | 34 |
| Matched before and now | 30, and the 6 pinned limits |
| **Asked before, sure now** | **13, exactly the lines the design names** (600 to 612) |
| Older lines (470 and 74) whose state or flat changed | **0** |
| Older lines whose signs changed | 1: line 63 of the tester, `.../302 B WING`, stays "Check" and now also suggests B-302 (O-2). His answer is untouched and met |
| AC-12.2 on the older sets | **126 of 135, 93 %, unchanged:** the finding of 16.7 stays |

Every "today" and every "after" of 17.1 came out as written, also `A-101 ए विंग`, which the architect had only read.

## 49. Tests, red before and green after

| Test | Before T-29 | After |
|---|---|---|
| `LineMatcherSetTest.everyLineGetsTheAnswerThatWasWrittenFirst` | red: 68 lines matched although the text names another place, 180 of 193 sure lines matched | green: 0 and 193 of 193 |
| `OnlySaferTest.aPieceBesideASureLineNeverMovesTheMoney` | red: about 2,200 texts stayed sure beside another wing | green |
| `OnlySaferTest.theOwnWingGivesSurenessAndNoOtherDoes` | red | green |
| `OnlySaferTest.noLineThatAskedIsSureNow` | green, as it must be; its list now goes to case 621 and lets only the 13 lines through | green |
| `OnlySaferTest.theNumberOfTheFlatBesideAWingWordAsks` | written with the change; red with the wording of the design (point 57) | green |
| `OnlySaferTest.manyWingWordsAreNotSlow` | new with the new search | green. The time of the search grows with the length of the text, not with its square (looked at from 500 to 40,000 characters) |
| `StatementSureSignIT.aTextThatNamesAnotherWingIsNotTicked` | red: 6 lines ticked instead of 4 | green |

## 50. Existing tests that changed, and why

| Test | Change | Why |
|---|---|---|
| `OnlySaferTest` | The list of lines that were sure before has the cases 452 to 621, read with the code of `85f68e22`; without it the test did not look at them. The 13 lines of 17.1 are let through by their kind `SAME_WING_SURE` | 17.1 gives sureness there, on purpose |
| `MatchSetCoverageTest` | Nine kinds more, `SAME_WING_SURE` exactly 13 times | AC-12.3 |
| `match-cases.json` | 151 lines more and one sentence in the note | No older answer changed |

Nothing was switched off or made weaker.

## 51. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| **57** | **One half-sentence of 17.1 would have given sureness in a second place, so I did not build it word for word.** A wing name is "the number of a live flat only when a live flat has it as its wing". When that number is the one of the flat itself, nothing else asks: `C-5 TOWER 5`, `A-102 TOWER 102` and a remembered payer with `TOWER 302` ask today and would have become sure (run, five of seven texts). 17.1 also says that only the own wing beside a wing word gives sureness, and I followed that: the own number beside a wing word is still read as a wing, unless the own wing stands on the other side of the same word (`A WING 302`). It only asks more; all 151 answers are met | **architect, to confirm** |
| 58 | `BWING` glued is read only in a society that has a wing B, as 17.1 defines "glued" (`SWING` is a plain word). So the piece ` BWING` of `OnlySaferTest` must ask only there; T-28 says "never matches unless B is the wing of the flat" | – |
| **59** | **Forms outside the class of 17.1 that are still matched,** found with forty own texts after the change; not built, because the design names the signs and words. (a) Another sign between name and wing word: `WING, B A-101`, `WING "B" A-101`, `A-101 WING*B`. (b) A remembered payer: `302,B`, `302 (B)`, `302_B`, `302 -- B`, `B:302`, `302 FLAT B`. (c) A word between, or the word glued or misspelt: `WING NAME B`, `BLOCK IS B`, `BLOCKNO B`, `BLCK B`. (d) The name as a word: `TOWER TWO`, `TOWER II`, `2ND TOWER`. (a) and (b) are the same fault as deviation 55 with one more sign; (c) and (d) are like L-7 | **tester, to judge; then architect** |
| 60 | `C-5 C WING` (a flat number of one or two digits) keeps asking: W-5 does not know the letter behind a short label. Safe, and no line of 17.1 | – |

## 52. Test results

| Where | What | Result |
|---|---|---|
| Local | all unit tests of `com.hsp.statement`, `GuardRailRulesTest`, `RequestListRulesTest`: 228 | green |
| Local | all integration tests of `com.hsp.statement` without `StatementSpeedIT` | 107 green |
| Local, with nothing of mine beside it | `StatementSpeedIT` | green, inside every limit |
| GitHub | run 53255627463 of T-28 and T-29 (`2ef7a365`, all code of the product), ten jobs | green. T-30 and T-31 add one integration test and documents; their run is the last one of the branch |

**Not run:** the full suites locally (GitHub runs them); the screens, because no text, field or screen changed; a real statement (Q12, T-19).

## 53. Self-verification of T-28 to T-31

| ID | Status | Evidence |
|---|---|---|
| T-28 | ✅ | cases 471 to 621, `OnlySaferTest`, `MatchSetCoverageTest`, section 49 |
| T-29 (A-19) | ✅ with point 57 | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest` |
| T-30 | ✅ | `StatementSureSignIT` |
| T-31 | ✅ | README, registry, this part |
| AC-5.2, AC-5.3 | ✅ | the sets, `StatementSureSignIT` |
| AC-12.1 | ⚠️ 0 of 695 made-up lines go to a wrong flat; the forms of point 59 and the limits L-1 to L-8 stay | section 48 |
| AC-12.2 | ⚠️ 93 %, the finding of 16.7 | section 48 |
| AC-12.3, AC-12.4 | ✅ | `MatchSetCoverageTest`, `NoRealDataTest` |
| The other criteria | unchanged | sections 29 and 46 |

**Self-check list:** (1) Every viewer: no address, right or field is new. (2) Traps of the handoff note: one place gives sureness (point 57), `WINGB` stays a limit, `labelWords` and V45 untouched. (3) Deviations: section 51. (4) Inputs: hostile and very long texts, letters of other scripts, signs in every place. (5) Screens: none changed. (6) Nothing weakened: section 50. (7) Clean push: section 52.

## 54. What T-32 to T-35 built (design section 18)

| Task | What | Where |
|---|---|---|
| T-32 | Tests only, red first: 86 new cases, 622 to 707. Section 18.2 lists 100 lines; 16 were cases already and are not written twice; `GREEN TOWER A-101` (L-7 b) and `C-5 C WING` (deviation 60), which the architect had only read, are two more. The answers of 586, 593, 527 and 528 as 18.2 says. In `OnlySaferTest` the loop over signs, a test of what ends the way, eight new pieces, the two lines that become sure with every other wing, eleven more texts for the time | `37c00017` |
| T-33 | In `SureSigns`: O-4 (a wing word must be explained), the new O-2 (the neighbour of the own number, the letter glued to it), and `mayStandBetween`, the one method for "beside". The constant with the signs and the second way over "at most one sign" are gone. Nothing else of the product changed | `64179f54` |
| T-34 | `StatementSureSignIT.aWingWordThatIsNotExplainedIsNotTicked`: `WING, B A-301`, `A-301 TOWER TWO` and `302,B` of a remembered payer between four sure lines; one press records only the four | `f184a2aa` |
| T-35 | These sections, the registry row of `SureSigns`, plan, handoff | |

Not touched: `statement-words.json`, `LineTexts`, `LineMatcher`, `FlatWords`, V45, every address, field, text and screen, and `tester-match-cases.json`. B-149 is not built.

## 55. Counts, made with the product

| What | Count |
|---|---|
| Lines matched to a wrong flat, all 707 and 74 | **0** |
| Matched before, ask now | 46: 44 of the 86 new lines, and 586 and 593 |
| **Asked before, sure now** | **2, exactly the two the design names:** `B-302 B, WING` and `TOWER, 1 FLAT 1-101` |
| Older lines (621) whose state changed | **2:** 586 and 593, from "Matched" to "Check" |
| Older lines whose signs changed, state as before | 2: 527 and 528 also suggest B-302 |
| The 470 oldest lines, and the 74 of the tester with state, flat, reason and suggestions | nothing changed |
| AC-12.2 on the older sets | **126 of 135, 93 %, unchanged:** the finding of 16.7 stays |
| Lines of `match-cases.json` whose answer is "Matched" | 225 of 225 are matched |

The cases 545 to 551 keep their signs, `GREEN TOWER A-101` is matched and `C-5 C WING` asks, as the architect had read from the rule. Every "today" and "after" of 18.2 came out as written.

## 56. Tests, red before and green after

| Test | Before T-33 | After |
|---|---|---|
| `LineMatcherSetTest.everyLineGetsTheAnswerThatWasWrittenFirst` | red: 46 lines matched that must ask, 223 of 225 sure lines matched | green |
| `OnlySaferTest.aPieceBesideASureLineNeverMovesTheMoney` | red | green |
| `OnlySaferTest.anySignMayStandBetween` (new) | red. More than fifty signs, 22 of them outside ASCII, every pair of them and as many runs of three, in 14 texts | green |
| `OnlySaferTest.aRemovedPieceEndsTheWay` (new) | red | green |
| `OnlySaferTest.theOwnWingGivesSurenessAndNoOtherDoes` | red for the two lines | green |
| `OnlySaferTest.noLineThatAskedIsSureNow`, `manyWingWordsAreNotSlow` | green, as they must be | green |
| `StatementSureSignIT.aWingWordThatIsNotExplainedIsNotTicked` (new) | red: 7 lines matched instead of 4 | green |

## 57. Existing tests that changed, and why

| Test | Change | Why |
|---|---|---|
| `match-cases.json` | 86 lines more; four answers (586, 593, 527, 528); the note names them | 18.2 |
| `OnlySaferTest` | The list of lines matched before has the cases 622 to 704, taken from "Today" in 18.2 and confirmed by the red run; the two lines of the kind `SAME_WING_ANY_SIGN_SURE` are let through | 18.1 gives sureness there, on purpose |
| `MatchSetCoverageTest` | Nine kinds more, `SAME_WING_ANY_SIGN_SURE` exactly twice | AC-12.3 |

**Two expectations in the new tests were mine and wrong; both were corrected in T-33, after the change.** (1) `302 (A) TOWER TWO`: the own wing stands beside `TOWER`, so it is explained. (2) In texts that the design does not ask for (the mirrors, `302 FLAT B`), `B@WING` is a whole UPI ID and `**302` a masked account; `LineTexts` takes both out before this rule, as before. The loop leaves out only these, checks that it is nothing else, and never leaves out one of the forms of 18.6. Nothing was switched off or made weaker.

## 58. Deviations and points for the next stages

| # | What | For |
|---|---|---|
| 61 | A wing can be called like a word of `labelWords` (`SHOP`). "Words of `labelWords` are passed over" would pass over it, and `5 SHOP` of a payer remembered for A-5 would become sure although SHOP-5 exists; it asks today. So a word that is the wing of another flat with this number is not passed over. It only asks more; no line of the sets is one, and no test holds it | **architect, to confirm** |
| **62** | **Forms that are still matched,** found with 45 own texts after the change; written down, not built, as agreed for this round. Of a remembered payer of A-302 where B-302 exists: (a) a word or number that is no `labelWord` between: `302 DEC 2026 B`, `302 SHARMA B`, `302 DUE B`, `302 TOWERS B`; (b) a second letter behind the own one: `302 A/B`, `302 A B`, and with a label `A-101 WING A/B`; (c) the bank itself writes one of the marks that stand for a removed piece: `302 \| B`; (d) more than one letter glued: `302KB`, `K302B`, `302बी`; (e) a number with a zero in front or glued to a word: `0302 B`, `FLAT302 B`; (f) a picture sign glued between: `302😀B`, `WING😀B A-101` (with spaces it asks); (g) `B@WING` is read as a UPI ID; (h) plural or unknown wing words: `WINGS B A-101`, `AB WING A-101` (L-6, L-7, L-9). **(a) and (b) look the most likely on real statements** | **tester, to judge** |
| 63 | The price, seen from the other side: `WING FLAT A-101`, `BLOCK MAINT A-101` and `TOWER FLAT NO A-101` ask, because only `NO` or `NUMBER` may stand between a wing word and the own label | tester, with the prices of 18.2 |

## 59. Test results

| Where | What | Result |
|---|---|---|
| Local | all tests of `com.hsp.statement.matching`: 138; `GuardRailRulesTest` and `RequestListRulesTest`: 45 | green |
| Local | `StatementSureSignIT`: 3 | green |
| GitHub | the run of the last commit of the branch, ten jobs, with `StatementSpeedIT` and the full suites | the number stands in the report of the stage; a document cannot name its own run |

**Not run:** the full suites and `StatementSpeedIT` locally (GitHub runs them); the screens, because no text, field or screen changed; a real statement (Q12, T-19).

## 60. Self-verification of T-32 to T-35

| ID | Status | Evidence |
|---|---|---|
| T-32 | ✅ | cases 622 to 707, `OnlySaferTest`, `MatchSetCoverageTest`, section 56 |
| T-33 (A-21) | ✅ with point 61 | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest` |
| T-34 | ✅ | `StatementSureSignIT` |
| T-35 | ✅ | registry, this part |
| AC-5.2, AC-5.3 | ✅ | the sets, `StatementSureSignIT` |
| AC-12.1 | ⚠️ 0 of 781 made-up lines go to a wrong flat; the forms of point 62 and the limits L-1 to L-10 stay | section 55 |
| AC-12.2 | ⚠️ 93 %, the finding of 16.7 | section 55 |
| AC-12.3, AC-12.4 | ✅ | `MatchSetCoverageTest`, `NoRealDataTest` |
| The other criteria | unchanged | sections 29, 46 and 53 |

**Self-check list:** (1) Every viewer: no address, right or field is new. (2) Traps of the handoff note: a label explains only on its right (`WING A-101`, `A-101 WING`), cases 545 to 551 unchanged, limits pinned (cases of the kind `WING_LIMIT_LEFT`), no new word. (3) Deviations: section 58. (4) Inputs: signs of other scripts, runs of signs, very long texts. (5) Screens: none changed. (6) Nothing weakened: section 57. (7) Clean push: section 59.
