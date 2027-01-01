# F-012.1 Bank statement upload and payment matching: Developer notes

**Author:** developer · **Date:** 2027-01-01 · **Round:** 1, part 1 (B-143, B-146, T-0 to T-6)

The design was approved by the product owner on 2027-01-01, with four choices: a remembered UPI ID is a sure sign and a remembered name only a hint; "received from" is the main owner of the flat; the amount alone is a hint only when at most 3 flats owe it; every recorded payment sends the usual message. The defaults of Q1 to Q20 are used; they were not approved one by one.

## 1. Task checklist

- [x] B-143, B-146 (tests only)
- [x] T-0: B-129, B-131, screens of B-133
- [x] T-1 database, entities, build rules, limits, settings, audit actions
- [x] T-2 bank accounts (E1 to E4)
- [x] T-3 sample moved, table readers, `MoneyText`, `DayFirstDate`
- [ ] T-4 `StatementFiles`, `StatementLayouts`, `StatementRows`
- [ ] T-5 test set first, then `LineTexts`, `LineMatcher`, `MatchFacts`
- [ ] T-6 read methods in `billing` and `flat`, event `PaymentReversed`, one space of references for UPI and Bank transfer
- [ ] T-7 to T-18: part 2. T-19 waits for Q12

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
| T-3 | `readGrid`, `DelimitedTextReader`, `Grid`, `GridLimits`, `MoneyText`, `DayFirstDate`; sample moved to `packages/shared/test-fixtures/bank-statement/`, `expected.json` | this commit |

**Tests changed because the behaviour changed (none weakened):** the list tests of B-129 find a value twice on a narrow screen (in its column and in the stacked line) and check both; `StarterStatus.test.tsx` (web, phone) checks that the test line of Phase 0 is gone.

## 4. Deviations from the design and why

| # | Design | Built | Why |
|---|---|---|---|
| 1 | `purge_statement_texts()` empties bank text, payer and UPI ID | also "received from" when it was typed or taken from the bank text | It is the name of a payer too (AC-11.3). The owner's name stays. Nobody records such a line any more: it is older than 365 days |
| 2 | Zero is "not readable" | zero in the money-in column is "not readable" only when the row has no money out | Many statements write 0.00 in the column that does not apply (T-4) |
| 3 | A number cell is read exactly | a number of 16 and more digits is an empty cell | A spreadsheet has lost its last digits; two references could look the same |
| 4 | Eight audit actions | seven new ones; the refusal of a limit is the existing `REQUEST_LIMIT_REACHED` | As the design means it |
| 5 | – | deleting a bank account takes the same lock as saving a statement of it (`BankAccountService.lockKey`); T-7 must use this key | Otherwise a statement could be saved to an account that is being deleted |
