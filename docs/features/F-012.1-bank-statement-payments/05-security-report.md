# F-012.1 Bank statement upload and payment matching: Security report

**Author:** security-tester · **Date:** 2027-01-02 · **Build/commit:** `ab4cc7ca` (product unchanged since `55d325b5`) · **Round:** 1

## Verdict: FAIL

One High finding (SEC-1): a payer can bring HSP to match a later payment of **another** resident to the wrong flat. The line is ticked, and one normal press of "Record" books it. Two Medium and two Low findings do not block (ADR-008).

Access control, the separation of societies, recording once, logs, the audit and what residents can read all held.

This repository is public. Open weaknesses are described by their effect only. The steps, the made-up texts and the figures were given to the coordinator and are not written here.

## 1. Checklist

| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | All 25 addresses: six roles and no login (`StatementPermissionMatrixIT`). A real id of another society gets the same answer as an unknown one at each of the 19 addresses that take one, and no row changes. A flat of another society is refused in a choice and in a split. A run belongs to the person who started it |
| 2 | Authentication | Pass | No new way in. Who loses the right between two steps of a run gets 403, and nothing more is recorded |
| 3 | Injection | Pass | One direct SQL call without values; searches are bound and escaped. Formulas are never worked out, outside XML entities are not read, nested entities are refused. Bank texts are text nodes on every screen |
| 4 | Input validation / mass assignment | Pass, SEC-5 | Requests are records of their own; state, amount, society and person cannot be sent. Amounts of a split must add up to the line |
| 5 | Personal data, secrets | Pass, SEC-4 | Section 3 |
| 6 | Payments | **Fail: SEC-1** | Recording once holds (section 4); the flat can be wrong |
| 7 | File uploads | Pass with risks: SEC-2, SEC-3 | Kind by content, real unpacked size counted before opening, never stored, never given out |
| 8 | Rate limiting | Pass | Four limits per person, files also per society; refused files count. They do not soften SEC-2: one file is enough |
| 9 | Headers, CORS, token storage | N/A | Nothing changed. The form for a cheque is handed over inside the tab, section 5 |
| 10 | Dependencies | Pass | No new dependency. `pnpm audit` run by me: clean. osv-scanner: green in the GitHub run of `ab4cc7ca` |
| 11 | Audit trail | Pass | Upload, record, set aside, bring back, delete of statement, account and payer: who, when, counts and codes |

## 2. Findings

| ID | Severity | Title and effect | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** | **High** | **A remembered payer can be made wrong by somebody who controls the text of his own transfer.** In some forms of bank text, a later payment of another resident is then "Matched" and ticked for the wrong flat, with the reason "remembered payer". The dues of one family are paid with the money of another. This also happens when HSP knows from the same line that the payer belongs to another flat | Run from the upload to the books on a test society: the payment stood on the wrong flat after one press. In other forms that I tried HSP asked | Given to the coordinator together with the steps. It only takes sureness away. The rule belongs to design 5.4 and Q16, so the architect confirms it |
| **SEC-2** | Medium | **One file inside all limits can use more memory than the server is given.** The server definition ends the program then, so all societies are without HSP until it has started again. The sentence of the README that the largest allowed file fits is true for ordinary files only. The flat import (F-003) has the same weakness | Run: the reader alone, in a program with the heap of the server definition, ran out of memory, for a statement and for a flat import | Limit the content of the whole table while it is built, not only its single parts; the same in the flat import. Then measure again and correct the README. Details with the coordinator |
| **SEC-3** | Medium | **One small file can keep a processor and the only place for reading statements busy for a long time.** Meanwhile nobody in any society can upload a statement. In a smaller way, many lines with one and the same reference make saving slow for the own society | Run: the reader alone, reading time grows out of proportion to the size of the file, in two independent places; saving measured through the application | Repair the two places and give the reading a time limit as well. Details with the coordinator |
| **SEC-4** | Low | **The note typed when a line is set aside outlives the clean-up.** It can hold the name of a payer. It stays after 12 months and after the statement is deleted, while every other text goes | Run: both cases, the note was still in the row | Empty the note in the clean-up and in the delete. The check for the reason "Other" must then allow an empty note on a line whose texts were removed |
| **SEC-5** | Low | **A spreadsheet with a certain invisible character in its headings cannot be saved.** The answer is a general "conflict" without a reason. Nothing is stored or shown wrongly | Run: preview 200, save 409 | Clean the headings as the other cells are cleaned |

**Why SEC-1 is High.** A resident can start it, no committee right is needed. It moves money between families, which the requirements name as the thing that must not happen (section 1, AC-12.1), and the confirming press does not show that anything is wrong. Against it: it works only under certain conditions, it can be seen afterwards and undone with a reversal. **Not known:** whether the society's bank passes on such a text. Only real statements can tell (T-19). If they show that it does not, Medium is right.

**Why SEC-2 and SEC-3 are Medium.** They need a Society Admin or Treasurer. Findings with the same effect and the same role were Medium before (F-003/SEC-5, F-007/SEC-1).

### Proposal for the backlog

| Proposal | What | When |
|---|---|---|
| B-151 | SEC-2, with the flat import | With the repair of SEC-1, a small change; at the latest before a second society is on one server (as B-137) |
| B-152 | SEC-3 | As B-151 |
| B-153 | SEC-4 and SEC-5 | Phase 2, next batch. SEC-4 needs a migration |
| B-154 | Section 6: a list of payments typed by hand for UPI or bank transfer that no line of a statement confirms | Phase 2, with F-022 |

## 3. Personal data

- **Log:** the test at the finest log level passes (texts, names, references, a fault of the database in the middle). The proxy leaves the address of a request out of its log, so the search text of the lines is not there either.
- **Audit:** ids, counts, codes and the total of a run only.
- **Residents:** bill, dues, payment, printed receipt and messages of the flat hold no bank text, UPI ID, bank account or hint at a statement. The neighbour gets "not found". If a person chooses the name from the bank text as "received from", the resident reads it on the receipt, as designed (N-8).
- **Exports:** no export reads the tables of this feature.
- **Clean-up:** both sides of 12 and 24 months, a deleted statement and a deleted flat pass in `StatementSchemaIT`. What stays is the note, SEC-4.
- **Repository:** `NoRealDataTest` passes; my texts are made up.

## 4. Money and database

- **Once only:** two people at the same moment, the same press again, a lost answer, a fault before and after the commit, a payment typed during a run and a changed line (`RecordOnceIT`, `LineRecorderIT`): one payment for each part, and never more than the amount of the line.
- **Changed at the confirmation:** the server compares number, sum and a stamp over line, version, flat and amount. A line whose flat changes after the confirmation leaves the run.
- **Reversal and locks:** `ReversalLockIT` passes; the lock order is the same everywhere I read.
- **V43, V44, V45:** row level security on all six tables. The application role has no delete, truncate, trigger or references right and owns none of them. Nobody else may run the two functions. The one with the rights of the owner takes no values and has a fixed search path.
- **F-004, F-005, F-006:** cancelling a bill and changing the billing set-up wait for the lock up to three seconds, no right changed. The form of F-005 asks more often and refuses nothing new.

## 5. The question of the payment form, and the hand-over in the browser

- The question names a receipt and a flat of the own society, only to those who may open both anyway. Comparing references without zeros in front finds more payments, but shows nobody anything new.
- The hand-over holds the flat's id, amount, day, mode and cheque number, no name and no bank text. It is taken once, thrown away for another flat, and each value is checked. No address fills the form.

## 6. BUG-6 to BUG-8 (B-150) in the hands of a payer

- **BUG-7 and BUG-8:** the text moves only the payer's own money, away from where he wants it. No gain, **Minor stays right.**
- **BUG-6:** a payment that was typed by hand from wrong statements of the payer can be counted a second time from the bank statement. BUG-6 makes that a little easier, but it does not depend on BUG-6, so repairing it does not close the case. What protects today is that the Treasurer types only what he sees at the bank, and the three days of AC-4.5. **Minor stays right;** B-154 is the real answer.
- SEC-1 is another matter than these three: it touches the money of somebody else.

## 7. Regular expressions and long texts

The patterns for bank texts, amounts and dates have fixed upper limits or cannot go back; the test with hostile texts of full length (`OnlySaferTest`) passes. The exception is part of SEC-3.

## 8. Security tests added

`backend/src/test/java/com/hsp/statement/StatementSecurityTesterIT.java`, five tests, all green:

| Test | What it proves |
|---|---|
| `anIdOfAnotherSocietyIsLikeOneThatWasNeverGivenOut` | 19 addresses, lists and filters, no row changed, a foreign flat in a split |
| `aResidentReadsNothingOfTheBank` | Five addresses and the text of the printed receipt; the neighbour |
| `hiddenCharactersOfASpreadsheetAreTakenOut` | Invisible characters in cells, a heading and the file name; a formula text and HTML stay text |
| `aRunEndsWithTheRightOfItsPerson` | A right that is taken away during a run |
| `theDatabaseGivesTheApplicationNoMoreThanItNeeds` | Rights on the six tables and the two functions |

SEC-1 to SEC-5 have **no** test in the repository, because a test would show the way. The developer adds one with each repair.

## 9. What was run

| Checks | Result |
|---|---|
| Seven unit test classes, run by me: `SpreadsheetSecurityTest`, `ReadGridTest`, `OnlySaferTest`, `StatementFileGateTest`, `GuardRailRulesTest`, `ArchitectureRulesTest`, `NoRealDataTest` | 84 tests, all green |
| Eleven integration test classes, run by me on own containers: `StatementSecurityTesterIT`, `StatementPermissionMatrixIT`, `StatementLogIT`, `StatementSchemaIT`, `RecordOnceIT`, `LineRecorderIT`, `ReversalLockIT`, `ReferenceKeyIT`, `PaymentsSecurityTesterIT`, `RlsInventoryIT`, `PlatformTablesRlsIT` | 77 tests, all green. The rest of the suite: by GitHub only |
| Throw-away tests through the application, not kept: SEC-1, SEC-4, SEC-5, the saving part of SEC-3. The measurement with four files of equal references was stopped by me after two, because it took too long | findings above |
| The file reader by itself with hostile files, in a program of its own with the heap of the server definition | SEC-2, SEC-3; everything else refused or read in short time |
| GitHub run 53271264066 of `ab4cc7ca` | ten of ten jobs green |

## 10. Not run

- Real bank statements (T-19, Q12), so nobody knows which texts a bank passes on. This matters for SEC-1.
- SEC-2 against a whole running server: shown with the reader alone.
- Many uploads at once as a load test; that one file is read at a time is proven by `StatementFileGateTest` only. The repeated load checks of B-136.
- A real server with its proxy, a real mailbox, a real phone.
- The browser tests: the screens were read, not attacked in a browser. GitHub runs the tests of the tester.
- V45 on a large database.
