# F-012.1 Bank statement upload and payment matching: Technical design

**Author:** architect · **Date:** 2026-12-31 · **Based on:** `01-requirements.md` v1 (2026-12-26, 12 stories, 77 ACs) and its dated notes of 2026-12-31

**Read with it:** `samples/README.md` (the made-up statement, used here as the worked example), ADR-020 (new), ADR-010 (remark of 2026-12-31).

**What was run for this design:** nothing of the product. The code was read at commit `f392bfe4` of `housing_society_1` (F-012, F-025 and the Phase 1 fix round merged). The two sample files were compared cell by cell with a script, and their sums and balances were worked out again. No timing, no memory figure and no test of this design is measured; every figure below is an estimate until the task named beside it measures it.

**Decided by the product owner on 2026-12-31:** "go with one general reader". One reader in our own Java backend for `.xlsx` and `.csv`; no code for a single bank, no outside service, no AI. HSP finds the heading row and proposes the columns, the Treasurer corrects them once for a bank account, HSP remembers the layout and asks again when the headings change. PDF and `.xls` are not built; the reader is cut so that another file type can be added without touching the matching (D-2).

**Not decided:** Q1 to Q13 are "Default applied, product owner to review". The design uses them. Q12 (two real statements) is missing; section 11.3 says what that means.

**Answers of 2027-01-01 (section 13):** the developer's findings F-1, F-2 and F-5, his twelve deviations and the test set of the matching were judged after part 1. Section 13 goes before sections 5.3 to 5.5 where they differ; the places are marked **[13.n]**. It adds task T-6a, a second migration and the questions Q21 to Q25; ADR-020 is unchanged.

**Answers of 2027-01-01, second round (section 14):** the deviations 13 to 25 of part 2a, the points of T-6a and the findings F-6 to F-8 were judged before the screens are built. Section 14 goes before sections 4, 5.3 to 5.5 and 13 where they differ; the places are marked **[14.n]**. It adds the tasks T-12a to T-12e, the questions Q26 to Q29 and a remark in ADR-013 (bill changes wait for the billing lock); no migration, ADR-020 is unchanged.

**Answers of 2027-01-02, third round (section 15):** the finding F-9 (a payment refused beside the matching of the largest statement), deviation 34 (the link to the cheque form), the deviations 26 to 44 and the shared change of `summaries` were judged after part 2b. Section 15 goes before sections 5.1, 7, 14.1 (row 21), 14.8 (T-18) and 14.9 (R-12) where they differ; the places are marked **[15.n]**. It adds the tasks T-20 and T-21, the questions Q30 to Q33 and a remark in ADR-013 (a reversal takes the lock of the statement lines before the billing lock); no migration, ADR-020 is unchanged.

**Answers of 2027-01-02, seventh round (section 19):** the security test failed with one High finding (SEC-1). Section 19 goes before 5.4, 14, 16.6, 17.1 and 18.1 where they differ; the place is marked **[19.2]**. A remembered payer is a hint and never a proof; a file is limited in what it holds in all and in the time of its reading (SEC-2, SEC-3, SEC-5). It adds the tasks T-36 to T-43, the questions Q48 to Q50 and a third remark in ADR-020; no migration.

## 0. What is different from the requirements (they are older than F-025 and the fix round)

Each point has the smallest correction. The same points are in `01-requirements.md` as dated notes. Nothing else of the scope is changed.

| #    | Requirement                                                       | What is true in the code today                                                                                                                                                                                                                                                                                             | Smallest correction                                                                                                                                                                                                                                                                                                      |
| ---- | ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| C-1  | Section 0.2, Q10: part of Phase 1 and M1, built before F-025      | F-012, F-025 and the fix round are merged. The Manager plans F-012.1 as the next feature of Phase 2 (on his own branch, not merged)                                                                                                                                                                                        | Q10 is answered by events. The plan row is moved by the Manager; this stage changes only its status                                                                                                                                                                                                                      |
| C-2  | Section 6: screens S-62, S-63, S-64                               | S-62 is "Change e-mail address" of F-025                                                                                                                                                                                                                                                                                   | New numbers: **S-63** Bank statements, **S-64** Upload, **S-65** Statement, **S-66** Bank accounts, **S-67** Remembered payers                                                                                                                                                                                           |
| C-3  | AC-11.8: 30 uploads an hour per person                            | A limit of a heavy address is `@RequestLimit`, counted in `action_attempt` for all servers (B-004). `upload_attempt` (60 an hour) counts stored files only. One statement needs the file twice: once to look, once to save (D-3)                                                                                           | **60 sends of a file in an hour per person** (= 30 statements), 240 per society, refused files counted. Beside it: one person has 3 uploads at the same moment on a server, the proxy has 40 places for files and refuses a body above 5.5 MB, and one statement file is read at a time per server (D-13)                |
| C-4  | AC-7.6 and note 2 (B-062)                                         | Opening balances are saved in chunks of 500 (B-062 closed). A payment waits up to 3 s for the billing lock, but only **3 requests of a society wait** at a time; the next is refused at once (B-120)                                                                                                                       | AC-7.6 stays. The recording takes the lock for one line, gives it back, and makes a pause for others (D-5). It uses at most one of the three waiting places                                                                                                                                                              |
| C-5  | AC-7.2, AC-7.5: "ticked lines", one press                         | A JSON body is at most 64 KB (B-004), one person has 4 requests at work (B-120), an answer must come within 150 s at the proxy                                                                                                                                                                                             | The ticks are kept on the server; one press starts a **record run** that the screen moves forward in steps of 25 lines (D-5). No list of 5,000 ids is sent                                                                                                                                                               |
| C-6  | Section 11: "Reuse `SpreadsheetReader`"                           | It reads only HSP's own template: a marker on a hidden sheet, fixed headings in row 1. Its limits hold for the whole Java process (F-012 BUG-4)                                                                                                                                                                            | A second way in, `readGrid`, with the same guards and stricter sizes of its own (section 5.2)                                                                                                                                                                                                                            |
| C-7  | AC-8.1, AC-8.2: a remembered payer **name** is a sure sign        | No real statement has been seen. A general reader cannot know which part of a bank text is the name; a wrongly read "name" (the code of a bank) would match every line of that bank to one flat                                                                                                                            | **A UPI ID is remembered as a sure sign. A name is remembered as a weak sign only** (D-10, Q16). Product owner to review after Q12                                                                                                                                                                                       |
| C-8  | BR-7: received from = the payer's name in the bank text           | Same reason; the name is printed on the receipt of a resident                                                                                                                                                                                                                                                              | **Received from = the primary owner of the flat;** the name read from the text is shown beside it and can be taken with one press (D-11, Q17)                                                                                                                                                                            |
| C-9  | BR-5 (c), AC-5.3: the amount equals the dues of a flat            | In a society where 100 flats owe the same, the amount "suggests" 100 flats and three of them would be shown at random                                                                                                                                                                                                      | The amount is a sign on its own only when **at most 3 flats** owe exactly this amount. With more it only orders flats that another sign found (D-9, Q14). The worked example (3 flats) is unchanged                                                                                                                      |
| C-10 | BR-4 (b): `A302` and `A 302` count like `A-302`                   | A wing code may be digits only (`1`), so flat `1-302` would be found in the number `1302`                                                                                                                                                                                                                                  | The forms without a sign between wing and number, and with a space, count only when a letter meets a digit at the joint. Two digit parts need `-` or `/` (D-8, Q15)                                                                                                                                                      |
| C-11 | AC-10.2: "No statement for 01-Nov to 05-Nov"                      | HSP knows the first and last **row** of a file, not the period the bank was asked for. Days without any transaction look like a gap                                                                                                                                                                                        | The text becomes "No lines between … and …. Check that no statement is missing." Same rule, softer words                                                                                                                                                                                                                 |
| C-12 | AC-6.1: search in payer, text, reference and flat                 | After 12 months the text and the payer are deleted (AC-11.3)                                                                                                                                                                                                                                                               | Search then finds such a line by reference and flat only; the line shows "Text deleted after 12 months"                                                                                                                                                                                                                  |
| C-13 | AC-11.2: only the lines are kept                                  | A file name from a bank often holds the account number                                                                                                                                                                                                                                                                     | The file name is kept with every run of 5 or more digits replaced by `#`, cut to 80 characters                                                                                                                                                                                                                           |
| C-14 | Section 11: "Reference already used: extend" (F-005 AC-3.6)       | The form of F-005 compares inside one mode. A line gets its mode from a word in the bank text (BR-7), a person may choose the other one                                                                                                                                                                                    | For lines: every mode (AC-4.3, done in this feature). For the form of F-005: UPI and Bank transfer become **one** space of references, still with "save anyway" (T-6). This changes F-005 by one warning more; it is the only change of F-005 behaviour                                                                  |
| C-15 | Note 3, AC-6.5, AC-4.6                                            | Unchanged in the code: a cheque needs its date and bank                                                                                                                                                                                                                                                                    | None. A cheque or cash line has a state like every line and is only never ticked                                                                                                                                                                                                                                         |
| C-16 | AC-12.5: 500 payments in 120 s                                    | Nothing is measured. The pause of D-5 costs time on purpose                                                                                                                                                                                                                                                                | Stays. If CI needs longer it is reported as a finding; the pause is not taken away to pass                                                                                                                                                                                                                               |
| C-17 | Section 7, Q6: the usual message for each payment                 | F-025 gave e-mail a daily limit with a share per society                                                                                                                                                                                                                                                                   | Stays. The confirmation names the number of payments. T-10 finds out what happens to the mails above the share and writes it into the README (risk R-5)                                                                                                                                                                  |
| C-18 | Not in the requirements                                           | `QueryValueGuard` refuses a zero byte and a wrong year in every address (B-087); flat labels are in natural order (V42); the migration runs as its own step with the owner's password, the application role owns nothing; PDFs are scanned for viruses when they are **stored**; exports go through `ExportGate` without CSV | Nothing to build: the feature has no export, stores no file and gives no file out, so no scan and no `ExportGate`. Suggested flats are ordered with `FlatLabelOrder.NATURAL`. Every new table follows the rules of ADR-012 as they are today (no `FORCE`, D-8 there). Reading `.csv` is new; ADR-018 "no CSV" is about writing |

## 1. Decisions

| #    | Decision                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         | Why                                                                                                                                                                                                                                                                              |
| ---- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D-1  | **New module `com.hsp.statement`.** It uses `billing` (`PaymentService`, `BillingLock`, read methods), `flat` (`FlatBillingFacts`), `people` (`CallerCheck`), `common`. No module depends on it. `billing` tells it about a reversal with a Spring event                                                                                                                                                                                                                                                                                                                                                                          | `billing` is large already; the build rule "modules talk through services or events" stays true                                                                                                                                                                                  |
| D-2  | **Three layers that do not know each other.** (1) _Table readers_ turn a file into a grid of text cells (`SpreadsheetReader.readGrid`, `DelimitedTextReader`). (2) _Statement reading_ turns a grid and a layout into rows with date, text, money in, money out, reference, balance. (3) _Matching_ sees only such rows. A later file type is one more table reader                                                                                                                                                                                                                                                               | The decision of the product owner; a PDF reader later changes neither layer 2 nor 3                                                                                                                                                                                              |
| D-3  | **Looking stores nothing; saving stores the lines, never the file.** `preview` reads the file and answers what HSP sees. `save` gets the same file again with its SHA-256 and the confirmed layout, reads it again and stores the money-in lines. The first 10 lines after a changed column come from a small JSON call with the sample cells the preview gave, so the file is not sent again for every change                                                                                                                                                                                                                    | ADR-010 point 5 unchanged for the preview. Lines must be kept because the work on them takes days (AC-6.7) and because "already known" needs a memory (AC-4.1). ADR-020                                                                                                          |
| D-4  | **A line is known by a keyed hash, not by its text.** `line_key` = HMAC (the existing `KeyedHasher`) over bank account, date, amount, reference as read, and the bank text in capitals with single spaces. Equal lines in one file get `occurrence` 1, 2, …. A unique index on (bank account, `line_key`, `occurrence`) is the database guard; one upload per bank account at a time (`AdvisoryLock`) keeps the counting right                                                                                                                                                                                                   | BR-9, AC-4.1, AC-4.2. After 12 months the text is deleted and the key stays, so the same file is still recognised (AC-11.3). A plain hash of a short text can be found by trying (B-075); a keyed one cannot without the key of the server                                       |
| D-5  | **Money is written only by `PaymentService.record`, one line per transaction.** Each line: billing lock (waiting up to 3 s) → the line row `FOR UPDATE` → the checks of that moment → one payment per part → the line and its parts marked → commit. A part has its own `request_key`, made when the part is made, so the same part can never give two payments. One press makes a **record run**; the screen asks for the next 25 lines until none is left. Between two lines the lock is free: 120 ms pause when somebody of the society waits on this server, and after every fifth line in any case                           | AC-7.3 to AC-7.8, C-4, C-5. The lock is held for one payment (some hundredths of a second), never for the batch. A waiting request tries every 100 ms; without a pause the run could take the lock back each time before the other one tries                                     |
| D-6  | **The link between a line and its payment lives in the statement tables** (`statement_line_part.payment_id`, unique), written in the transaction of the payment. `payment` gets no new column. The payment page asks one address for the origin                                                                                                                                                                                                                                                                                                                                                                                   | Note 4, AC-7.7, AC-7.8. `payment` is written once and never changed; residents never get this field (AC-11.4)                                                                                                                                                                    |
| D-7  | **The matching is one pure function**, `LineMatcher.match(line, facts)`, without database, clock or Spring. Its result is stored on the line and worked out again for open lines when the statement is opened and before a run (`POST …/match`); from 2027-01-01 also for lines "Already recorded" **[13.4]**. The decisive checks are done once more under the lock when a line is recorded                                                                                                                                                                                                                                                                                                   | BR-4, BR-5, AC-4.7, AC-5.8, US-12: the 200 test lines run in milliseconds without a server                                                                                                                                                                                       |
| D-8  | Label forms: see C-10                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | No wrong sure match (AC-12.1)                                                                                                                                                                                                                                                    |
| D-9  | Amount as a sign: see C-9                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | BR-6                                                                                                                                                                                                                                                                             |
| D-10 | Remembered payers: UPI ID sure, name weak: see C-7. A payer key with exactly one flat is sure; with two or more flats (also by a split) weak for all (AC-8.3); weak too when an owner or tenant of the flat started or ended after its last use (AC-8.4)                                                                                                                                                                                                                                                                                                                                                                          | AC-12.1 before convenience                                                                                                                                                                                                                                                       |
| D-11 | Received from: see C-8. A flat without a current owner needs a name typed, like a missing reference                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              | AC-11.4                                                                                                                                                                                                                                                                          |
| D-12 | **Own small reader for `.csv`, no new library.** `DelimitedTextReader` in `com.hsp.common.spreadsheet`: quotes as in RFC 4180, delimiter found among `,` `;` tab `\|`, encodings by rule, hard limits while reading (section 5.2)                                                                                                                                                                                                                                                                                                                                                                                                | The need is about 150 lines with tests; every limit must stop the reading early; no new item for the dependency scan. Looked at and not taken: Apache Commons CSV (1.14.1 in public listings on 2026-12-31, no advisory seen; not checked further because it is not used)        |
| D-13 | **Memory:** a statement file is read **one at a time per server** (`StatementFileGate`, waits up to 10 s, then 429). An `.xlsx` for a statement may unpack to at most 3 MiB a part and 4 MiB in all (HSP's own count before the library opens it), at most 5,040 rows and 40 columns, a cell at most 2,000 characters                                                                                                                                                                                                                                                                                                            | The server definition gives the API 512 MB of heap in a container of 1,712 MB, beside the scan service with its own 2 GB. Estimate, not measured: at most 150 MB of heap for the largest allowed `.xlsx`, 40 MB for a `.csv`. T-18 measures it; if it is more, the sizes go down |
| D-14 | **Personal data of outsiders.** Bank text, payer name and UPI ID are stored in clear, like names and mobile numbers of residents, protected by row level security and one permission. They are never written to a log, an audit row, an error text or a message; they leave the database 12 months after the upload (lines) and 24 months after the last use (payers) through one owner function without parameters. A deleted statement or payer loses its texts at once                                                                                                                                                         | Notes 6 and 7, AC-11.2 to AC-11.5. Encrypting them would end the search of AC-6.1 and AC-8.5                                                                                                                                                                                     |
| D-15 | **No new permission:** every address needs `PAYMENTS_MANAGE` (today Society Admin and Treasurer), also the reading ones                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          | Q8. `DUES_VIEW` would not do: bank texts are not for everyone who sees dues                                                                                                                                                                                                      |
| D-16 | **Cheque and cash lines** are found by words in the bank text (a list in a resource file). They get a state like every line, are never ticked and never recorded from the statement. A cheque line opens the normal form filled in                                                                                                                                                                                                                                                                                                                                                                                               | AC-6.5, Q7. The word list is a guess until Q12                                                                                                                                                                                                                                   |
| D-17 | **Web only, no export, no stored file, no new notification type, no job on the billing lock**                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | Q11, AC-11.2, section 7 of the requirements                                                                                                                                                                                                                                      |

## 2. Reuse plan

| Need                                              | Existing component                                                                                                             | Decision                     | Reason                                                                                                                                                                                                      |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ | ---------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Record a payment, receipt, settlement, message    | `PaymentService.record`, `PaymentRules`, `DuesLedger`, `NumberSeries`, `BillingNotifications`                                  | Reuse as it is               | One writer of money. Called directly, so the caller validates the form with the `Validator` first (the annotations of `PaymentCreate` are otherwise checked only at the controller)                         |
| Billing lock                                      | `BillingLock.acquireWaiting`, `SocietyWaits.waiting`                                                                           | Reuse                        | D-5                                                                                                                                                                                                         |
| Save once                                         | `RequestKeys`, `Idempotency-Key`, `newRequestKey()`                                                                            | Reuse                        | Save of a statement, start of a run; a part's key inside                                                                                                                                                    |
| Reference already used                            | `PaymentService.sameReference`                                                                                                 | Extend (C-14)                | UPI and Bank transfer as one space                                                                                                                                                                          |
| Reversal tells the line                           | none (`PaymentService.reverse` tells nobody)                                                                                   | Extend: event `PaymentReversed` | US-9, AC-8.6; `billing` must not know `statement`                                                                                                                                                        |
| Dues of a flat now, bill numbers, payments to compare | `FlatDueRepository`, `BillRepository`, `PaymentRepository` behind `DuesListService`, `BillQueryService`, `PaymentQueryService` | Extend with read methods     | Section 5.6; same figures as the dues list                                                                                                                                                                  |
| Flats, labels, owners, tenants                    | `FlatBillingFacts` (`allRefs`, `primaryOwners`, `refs`)                                                                        | Extend                       | Names of current owners **and tenants**, and the day of the last change of owner or tenant per flat                                                                                                         |
| Read `.xlsx` safely                               | `SpreadsheetReader`, `CellValue`, `RowData`, `SpreadsheetException` (ADR-010)                                                  | Extend: `readGrid`           | C-6. Apache POI stays in `com.hsp.common.spreadsheet` only                                                                                                                                                  |
| Read `.csv`                                       | none                                                                                                                           | New (generic), D-12          | In the same package, same result type                                                                                                                                                                       |
| Bytes of an upload                                | `UploadBytes.read`                                                                                                             | Reuse                        | Build rule                                                                                                                                                                                                  |
| Limits of heavy requests                          | `@RequestLimit`, `LimitedRequest`, `ActionLimiter`, `StartupSettingsGuard`                                                     | Extend with four kinds       | C-3                                                                                                                                                                                                         |
| One reader at a time                              | `ExportGate` has its own semaphore                                                                                             | New (specific), small        | Different waiting rule; see section 3                                                                                                                                                                       |
| One upload per bank account                       | `AdvisoryLock.tryLock`                                                                                                         | Reuse                        | As the flat import                                                                                                                                                                                          |
| Keyed hash                                        | `KeyedHasher`                                                                                                                  | Reuse                        | D-4                                                                                                                                                                                                         |
| Still allowed?                                    | `CallerCheck.requireStillAllowed`                                                                                              | Reuse                        | Every write                                                                                                                                                                                                 |
| Audit                                             | `AuditLog.record`, `AuditAction`                                                                                               | Extend with eight actions    | AC-11.6                                                                                                                                                                                                     |
| Text rules                                        | `TextRules.strip/length`, `SafeText`, `@ReasonText`, `SearchText.contains`                                                     | Reuse                        | Account name, reason "Other", search                                                                                                                                                                        |
| Paging, natural order                             | `PageQuery`, `@SortableFields`, `FlatLabelOrder.NATURAL`                                                                       | Reuse                        |                                                                                                                                                                                                             |
| Retention                                         | pattern of `hsp_rls.purge_*` functions, called from a daily job                                                                | Reuse the pattern            | D-14                                                                                                                                                                                                        |
| Web: list, filters, pages                         | `ListPage`, `DataTable`, `FilterBar`, `Pagination`, `useListState`, `useSearchText`, `Loaded`                                  | Reuse                        |                                                                                                                                                                                                             |
| Web: file, dialogs, flat choice, texts            | `FileUpload`, `ConfirmDialog`, `FlatPicker`, `PlainText`, `formatInr`, date formats, `describeFailedRead`                      | Reuse; `FlatPicker` extended | A one-flat mode with suggested flats first                                                                                                                                                                  |
| Web: upload in steps                              | `ImportFlatsScreen` (S-17)                                                                                                     | Extend into a general part   | `StepsCard` (numbered steps, one open) taken out of S-17 and used by S-64; S-17 keeps its look and tests                                                                                                    |
| Web: tabs with counts                             | `BillingTabs` is a row of links                                                                                                | New (generic) `CountTabs`    | Tabs that filter one list and show a number                                                                                                                                                                 |
| Matching, statements, bank accounts, payers       | none in the registry or the code                                                                                               | New                          |                                                                                                                                                                                                             |

## 3. Generic opportunities

| Piece                                                 | Where                                              | Who else will use it                                                             |
| ----------------------------------------------------- | -------------------------------------------------- | -------------------------------------------------------------------------------- |
| `SpreadsheetReader.readGrid`, `DelimitedTextReader`, `Grid` | `com.hsp.common.spreadsheet`                  | Any later import of a file HSP did not make (vendors, meter readings)            |
| `MoneyText.parse`, `DayFirstDate.parse`               | `com.hsp.common.money`, `com.hsp.common.time`      | Every import with amounts and dates typed by people                              |
| `PaymentReversed` event                               | `com.hsp.billing.service`                          | F-013 (a refund), F-022                                                          |
| `StepsCard`, `CountTabs`, `FlatPicker` one-flat mode  | `web/src/components/form`, `web/src/components/list` | F-013, F-015                                                                   |
| `packages/shared/test-fixtures/bank-statement/`       | shared fixtures                                    | Java tests, web tests and the browser test read the same sample                  |

Not made generic now: a general "places per server" class. `ExportGate`, the picture cleaner and the new gate differ in what they do while waiting; three users with three rules are not one component yet.

## 4. API contract

Base `/api/v1`. **Every address: permission `PAYMENTS_MANAGE`**, society from the login, an id of another society = 404. Money is a JSON string, dates `YYYY-MM-DD`. Updates carry `version`; a stale one is 409 `CONCURRENT_MODIFICATION`. Texts of the bank are answered as plain strings and shown as text nodes.

### 4.1 Bank accounts (US-1)

| #   | Method, path                         | Request                               | Response                                                     | Errors                                                                                    |
| --- | ------------------------------------ | ------------------------------------- | ------------------------------------------------------------ | ----------------------------------------------------------------------------------------- |
| E1  | GET `/bank-accounts`                 | –                                     | `{items:[BankAccount]}` (at most 20, active first, by name)  | –                                                                                         |
| E2  | POST `/bank-accounts`                | `{name, last4}`                       | 201 `BankAccount`                                            | 400 fields; 409 `BANK_ACCOUNT_NAME_USED` (field `name`); 409 `BANK_ACCOUNT_LIMIT` (20)    |
| E3  | PUT `/bank-accounts/{id}`            | `{name, last4, active, version}`      | `BankAccount`                                                | as E2; 409 `CONCURRENT_MODIFICATION`                                                      |
| E4  | DELETE `/bank-accounts/{id}?version` | –                                     | 204                                                          | 409 `BANK_ACCOUNT_HAS_STATEMENTS`                                                         |

`BankAccount`: `id, name, last4, active, hasLayout, statements (count), version`. `name`: 2 to 40 characters after `TextRules.strip`, `SafeText`, unique ignoring case among live accounts. `last4`: exactly 4 digits.

### 4.2 Looking at a file and saving it (US-2, US-3, US-4)

| #   | Method, path                               | Limit                                | Request                                                                                                                             | Response             | Errors                                                                                                                                                                                                                         |
| --- | ------------------------------------------ | ------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| E5  | POST `/bank-statements/preview`            | `statement-file`                     | multipart: `file`, `bankAccountId`, `layout` (JSON text, optional)                                                                  | `StatementPreview`   | 400 `STATEMENT_FILE_REFUSED` with `reason`; 409 `BANK_ACCOUNT_INACTIVE`; 413; 429 `RATE_LIMITED`; 429 `STATEMENT_READER_BUSY`                                                                                                 |
| E6  | POST `/bank-statements/preview-rows`       | `statement-rows`                     | `{layout, headings:[text], rows:[[text]]}` (at most 10 rows, 40 cells a row, 120 characters a cell)                                 | `{lines:[ReadRow]}`  | 400 fields                                                                                                                                                                                                                     |
| E7  | POST `/bank-statements`                    | `statement-file`, `Idempotency-Key`  | multipart: `file`, `bankAccountId`, `fileHash`, `layout` (JSON text), `accountDigitsConfirmed` (true/false)                         | 201 `Statement` (200 for the same key again) | as E5; 409 `STATEMENT_FILE_CHANGED`; 400 `STATEMENT_LAYOUT_INVALID` (fields); 409 `STATEMENT_ACCOUNT_DIGITS` (confirm first); 409 `STATEMENT_UPLOAD_BUSY`                                                   |

`reason` of `STATEMENT_FILE_REFUSED`: `XLS`, `PDF`, `PICTURE`, `ENCRYPTED`, `EMPTY`, `TOO_LARGE`, `TOO_MANY_ROWS`, `TOO_MANY_COLUMNS`, `UNPACKED_TOO_LARGE`, `NOT_TEXT`, `UNREADABLE`, `NO_HEADINGS` (only at E7; E5 answers 200 and asks for the row). Each has its own text that says what to do (AC-2.6). The kind of a file is decided by its content, never by its name.

`Layout`: `{headingRow (1-based), columns:{date, text, moneyIn, moneyOut?, reference?, balance?, amount?, drCr?} (0-based column numbers), amountForm: "TWO_COLUMNS" | "ONE_COLUMN_DRCR_COLUMN" | "ONE_COLUMN_CR_SUFFIX"}`. Required: `date`, `text`, and `moneyIn` or (`amount` with its form). No column twice.

`StatementPreview`: `fileHash`, `fileType`, `layout`, `layoutSource` (`REMEMBERED`, `PROPOSED`, `GIVEN`, `CHOOSE_ROW`), `headings` (texts of the heading row), `firstRows` (the first 40 rows as cells cut to 120 characters, only when `CHOOSE_ROW`), `sampleRows` (the first 10 rows below the headings, raw, cut), `sampleLines` (the same 10 as `ReadRow`), `counts {rowsRead, moneyIn, moneyInSum, moneyOut, moneyOutSum, skipped:[{reason, rows, firstRowNumbers}], alreadyKnown, newLines}`, `periodFrom`, `periodTo`, `warnings:[{code, rowNumber?}]` with codes `BALANCE_BREAK`, `ACCOUNT_DIGITS_DIFFER`, `OTHER_SHEETS_IGNORED`, `NO_MONEY_IN`, `LAYOUT_CHANGED`, and `REFERENCE_REPEATS` with a count **[13.2]**.

`ReadRow`: `rowNumber, date?, text?, moneyIn?, moneyOut?, reference?, balance?, problem?` with `problem` one of `NO_DATE`, `TOTAL_ROW`, `NO_AMOUNT`, `NOT_READABLE`, `FORMULA`.

E7 reads the file again, refuses another file than the one looked at, stores the statement and its new lines, remembers the layout for the bank account, matches the lines (section 5.4) and writes one audit row. A file with only money out gives a statement with 0 lines (E-12).

### 4.3 Statements and lines (US-5, US-6, US-10)

| #   | Method, path                                    | Limit             | Request                                                                                                               | Response                                                     | Errors                                                                                                                         |
| --- | ----------------------------------------------- | ----------------- | --------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ |
| E8  | GET `/bank-statements`                          | –                 | `bankAccountId?`, `page`, `size`                                                                                      | `{items:[StatementListItem], gaps:[{bankAccountId, from, to}], page, size, totalItems}`, newest first | 400                                                                                   |
| E9  | GET `/bank-statements/{id}`                     | –                 | –                                                                                                                     | `Statement`                                                  | 404                                                                                                                            |
| E10 | DELETE `/bank-statements/{id}?version`          | –                 | –                                                                                                                     | 204                                                          | 409 `STATEMENT_HAS_RECORDED_LINES`                                                                                             |
| E11 | POST `/bank-statements/{id}/match`              | `statement-match` | –                                                                                                                     | `Statement` (new counts)                                     | 429                                                                                                                            |
| E12 | GET `/bank-statements/{id}/lines`               | –                 | `tab` (`MATCHED`, `CHECK`, `NO_MATCH`, `DONE`, `SET_ASIDE`), `search?` (max 40), `page`, `size`, `sort` (`date`, `amount`; default date then row) | `{items:[Line], page, size, totalItems}`  | 400                                                                                         |
| E13 | GET `/bank-statements/open-count`               | –                 | –                                                                                                                     | `{openLines}`                                                | –                                                                                                                              |
| E14 | PUT `/bank-statement-lines/{id}/flats`          | –                 | `{version, parts:[{flatId, amount}]}` (1 to 10; one part = "chosen by hand", more = split)                            | `Line`                                                       | 400 `LINE_PARTS_SUM`, fields (`validation.flatNotFound`, a flat twice); 409 `LINE_NOT_OPEN`; 409 `CONCURRENT_MODIFICATION`     |
| E15 | DELETE `/bank-statement-lines/{id}/flats?version` | –               | –                                                                                                                     | `Line` (back to what HSP suggests)                           | 409 as E14                                                                                                                     |
| E16 | PATCH `/bank-statement-lines/{id}`              | –                 | `{version, reference?, receivedFrom?, hold?}`                                                                         | `Line`                                                       | 400 fields; 409 `LINE_REFERENCE_ON_OTHER_LINE`; 409 as E14                                                                     |
| E17 | POST `/bank-statement-lines/{id}/set-aside`     | –                 | `{version, reason, note?}`; `reason`: `INTEREST`, `CASH_OR_CHEQUE_RECORDED`, `PAYMENT_GATEWAY`, `OTHER_INCOME`, `ALREADY_RECORDED` **[13.4]**, `OTHER` (then `note` 5 to 200, `@ReasonText`) | `Line`               | 400; 409 as E14                                                                                                                |
| E18 | POST `/bank-statement-lines/{id}/bring-back`    | –                 | `{version}`                                                                                                           | `Line` (matched again)                                       | 409 as E14                                                                                                                     |
| E19 | GET `/bank-statement-lines/by-payment/{paymentId}` | –              | –                                                                                                                     | `{statementId, lineId, bankAccountName, last4, date}`        | 404 when the payment came from no line                                                                                         |

`StatementListItem` / `Statement`: `id, bankAccount {id, name, last4}, periodFrom, periodTo, fileName, uploadedByName, uploadedAt, lines, linesSum, alreadyKnownAtUpload, counts {matched, check, noMatch, done, setAside, recorded, alreadyRecorded, open}, ready {payments, total, flats, needReference}, version`. The counts are counted from the lines at each request, nothing is stored twice.

`Line`: `id, version, rowNumber, date, amount, reference, referenceTyped, bankText, payerName, upiId, textsRemoved, kind` (`TRANSFER`, `CHEQUE`, `CASH`), `mode`, `state` (the seven of AC-5.1), `flat {id, label}?`, `reasons:[{sign, detail}]`, `suggestions:[{flat, reasons}]` (at most 3), `parts:[{flat, amount, status, receiptNumber?, paymentId?}]`, `chosenByName?`, `effect {duesNow, kind: "SETTLES" | "LEAVES_OPEN" | "ADVANCE", amount}?`, `known {paymentId, receiptNumber, flatLabel, amount, why}?`, `receivedFrom, receivedFromSource` (`OWNER`, `TYPED`, `BANK_TEXT`), `needs` (a list of `REFERENCE`, `RECEIVED_FROM`, `FLAT`), `ticked`, `hold`, `chequeNumber?`, `setAside {reason, note, byName, at}?`, `lastFailure?`.

`sign` values: `BILL_NUMBER`, `FLAT_LABEL`, `REMEMBERED_UPI`, `FLAT_NUMBER`, `NAME`, `AMOUNT`, `REMEMBERED_NAME`, `REMEMBERED_SEVERAL`, `REMEMBERED_OLD`. `why` of `known`: `SAME_REFERENCE`, `REFERENCE_OTHER_AMOUNT`, `SAME_FLAT_AMOUNT_NEAR`, `CHEQUE_NUMBER`, `RECEIPT_REVERSED`. **[13.8]** From 2027-01-01 also `REFERENCE_ON_OTHER_LINE` and `REFERENCE_OTHER_DATE`, and `known` has the form given there.

A line under the tab `NO_MATCH` includes the state "Date not allowed"; `DONE` = Recorded and Already recorded (AC-6.1). The search looks in payer, bank text, both references and the labels of the flats of the line.

### 4.4 Recording (US-7)

| #   | Method, path                                   | Limit              | Request                                             | Response                                                                                                    | Errors                                                                                   |
| --- | ---------------------------------------------- | ------------------ | --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| E20 | GET `/bank-statements/{id}/record-summary`     | –                  | –                                                   | `{payments, lines, total, flats, stamp}`                                                                    | –                                                                                        |
| E21 | POST `/bank-statements/{id}/record-runs`       | `statement-record`, `Idempotency-Key` | `{payments, total, stamp}` (what the person saw) | 201 `RecordRun` (200 for the same key)                                                         | 409 `STATEMENT_SELECTION_CHANGED` with the new summary; 409 `NOTHING_TO_RECORD`          |
| E22 | POST `/bank-statement-record-runs/{id}/next`   | –                  | –                                                   | `RecordRun` with `results:[{lineId, outcome, receiptNumbers, reason?}]` of this step                         | 404 for a run of another person                                                          |
| E23 | GET `/bank-statement-record-runs/{id}`         | –                  | –                                                   | `RecordRun`                                                                                                 | 404                                                                                      |

`RecordRun`: `id, statementId, lines, payments, total, recordedLines, recordedPayments, recordedTotal, failedLines, remaining, stopped?` (`BILLING_BUSY`), `finished`. `outcome`: `RECORDED`, `ALREADY_DONE` (somebody else recorded it meanwhile; not a failure), `FAILED` with `reason`: `FLAT_GONE`, `REFERENCE_USED`, `ALREADY_RECORDED`, `MAYBE_RECORDED`, `DATE_NOT_ALLOWED`, `NEEDS_REFERENCE`, `NEEDS_RECEIVED_FROM`, `CHANGED_MEANWHILE`, `PAYMENT_RULE` (with the code of F-005), `RECEIPT_NUMBER_LIMIT`.

**[14.7]** `RecordRun` also has `otherLines` and `changedLines`; `stopped` may be `LINE_FAULT`; the eleventh reason is `SERVER_FAULT`.

A step takes at most 25 lines. When the billing lock is busy for 3 s the step ends at once with `stopped`, and the screen offers "Continue" (E-6). The screen calls E22 one after the other, never two at once, and does not ask again by itself after a refusal (the rule of B-120 for changes); asking again is always safe.

### 4.5 Remembered payers (US-8)

| #   | Method, path                            | Request                              | Response                                                                 | Errors |
| --- | --------------------------------------- | ------------------------------------ | ------------------------------------------------------------------------ | ------ |
| E24 | GET `/remembered-payers`                | `search?` (max 40), `flatId?`, paging | `{items:[{id, kind, payer, flat {id, label}, lastUsedOn, sure, version}], …}` | 400 |
| E25 | DELETE `/remembered-payers/{id}?version` | –                                    | 204                                                                      | 409    |

No address of F-005 changes its contract. `openapi.json` and `schema.d.ts` are generated again in the task that adds a controller.

## 5. Backend components

Package `com.hsp.statement` with `controller`, `service`, `repository`, `dto`, `entity`, `store`. **[13.6]** As built, also `reading` and `matching`; the word file is `statement/statement-words.json`.

### 5.1 Classes

| Class                                                                              | Responsibility                                                                                                                                                                                                                                                         | Transaction                                             |
| ---------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------- |
| `BankAccountController`, `StatementController`, `StatementLineController`, `RecordRunController`, `RememberedPayerController` | The 25 addresses                                                                                                                                                                              | none                                                    |
| `BankAccountService`                                                               | US-1                                                                                                                                                                                                                                                                   | one per call, society lock not needed                   |
| `StatementFileGate`                                                                | One file read at a time per server; a waiting call holds no database connection                                                                                                                                                                                        | **outside** any transaction                             |
| `StatementFiles`                                                                   | Kind by content → `Grid` through the table readers; turns their refusals into `STATEMENT_FILE_REFUSED`                                                                                                                                                                 | none, pure                                              |
| `StatementLayouts`                                                                 | Finds the heading row in the first 40 rows, proposes the columns from `statement-headings.json` (words for each field, data not code), compares with the remembered layout of the account                                                                              | pure                                                    |
| `StatementRows`                                                                    | Grid + layout → `ReadRow`s: amounts, dates, Dr/Cr, counts, skipped rows, the balance check in both orders, the last 4 digits above the headings                                                                                                                        | pure                                                    |
| `LineTexts`                                                                        | One bank text → cleaned words, reference, UPI ID, payer name (best effort), kind, mode, cheque numbers (section 5.3)                                                                                                                                                   | pure                                                    |
| `LineMatcher`                                                                      | **The rule** (section 5.4)                                                                                                                                                                                                                                             | pure                                                    |
| `MatchFacts`, `MatchFactsLoader`                                                   | What the rule needs, read once per statement: flats, labels, names, dues, bill numbers found in the texts, payments with the references and cheque numbers of the lines, payments of the suggested flats near the dates, remembered payers                             | read only                                               |
| `StatementUploadService`                                                           | `preview` (reads, counts known lines, stores nothing) and `save` (advisory lock of the account, statement, new lines in batches of 50, layout, match, audit)                                                                                                           | reading under the gate first, then one transaction      |
| `StatementMatchService`                                                            | Matches the open lines of a statement again and saves only the rows that changed                                                                                                                                                                                       | one, in steps of 500 rows                               |
| `StatementQueryService`                                                            | List with gaps, details, lines, counts, open count, origin of a payment                                                                                                                                                                                                | read only                                               |
| `StatementLineService`                                                             | Choose, split, back to suggestion, reference, received from, hold, set aside, bring back; delete a statement                                                                                                                                                           | one per call; line row by version                       |
| `RecordRunService`                                                                 | Summary and stamp, start of a run (marks the ticked lines with the run), `next` (loop over 25 lines, pause rule, stop when busy)                                                                                                                                       | **no transaction around the loop**                      |
| `LineRecorder`                                                                     | One line (section 5.5)                                                                                                                                                                                                                                                 | **one per line; the billing lock is its first statement** |
| `RememberedPayers`                                                                 | Learn after a recorded line, forget, list, the sure/weak rule                                                                                                                                                                                                          | inside the caller's                                     |
| `PaymentReversedListener`                                                          | US-9 and AC-8.6, in the transaction of the reversal                                                                                                                                                                                                                    | the caller's                                            |
| `StatementCleanupJob`, `StatementStore`                                            | Daily 04:15 Asia/Kolkata: `hsp_rls.purge_statement_texts()`. `StatementStore` is the only class with direct SQL (one call) and goes on the list of ADR-007                                                                                                             | own                                                     |

Changes outside the module, all small: `billing`: event `PaymentReversed(paymentId, kind, receiptNumber)` published in `PaymentService.reverse` after the ledger; `sameReference` over both reference modes (C-14); read methods of section 5.6. `flat`: two read methods on `FlatBillingFacts`. `common`: the readers, `MoneyText`, `DayFirstDate`, four values of `LimitedRequest`, eight of `AuditAction`, the settings and their checks in `StartupSettingsGuard`.

### 5.2 Reading a file safely

**Kind by the first bytes:** zip → `.xlsx`; the old Office container → "password" when it holds an encrypted package, else `XLS`; `%PDF` → `PDF`; JPEG, PNG, GIF, WebP → `PICTURE`; nothing → `EMPTY`; everything else is tried as text.

**`.xlsx` (`SpreadsheetReader.readGrid(bytes, GridLimits)`):** the guards of ADR-010 in the same order (size, real unpacked bytes counted by HSP before the library opens the file, no outside entity, encrypted refused). No marker sheet. The first visible sheet that has a heading row is read; other visible sheets give the warning `OTHER_SHEETS_IGNORED`. A formula or error cell is never worked out: its row is `FORMULA` (AC-3.5). A date cell gives a date, a number cell an exact decimal (`BigDecimal.valueOf` of the stored number: exact up to 2 decimals in the range of an amount).

**`.csv` (`DelimitedTextReader.read(bytes, GridLimits)`):**

| Point       | Rule                                                                                                                                                                                                                                                                                     |
| ----------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Encoding    | A byte order mark decides (UTF-8, UTF-16 little or big end). Without one: strict UTF-8; if that fails, windows-1252. A zero byte after decoding, or a control character other than tab, line feed and carriage return → `NOT_TEXT`                                                       |
| Delimiter   | The one of `,` `;` tab `\|` that gives the same number of cells (at least 3) in the most of the first 40 non-empty lines, counted outside quotes                                                                                                                                         |
| Quotes      | RFC 4180: a cell in double quotes may hold the delimiter, a line break and `""` for a quote. A quote that never closes ends at the cell limit and the file is `UNREADABLE`                                                                                                               |
| Formulas    | A `.csv` has no formula; every cell is text and nothing is worked out. The one form `="text"`, which some programs write to keep leading zeros, is read as `text`. Any other cell that begins with `=`, `+`, `-` or `@` stays text: in the bank text it is shown as plain text (AC-11.7), in a date, amount or reference column the row is `NOT_READABLE` unless it is a plain number with a sign |
| Line ends   | CR LF, LF or CR                                                                                                                                                                                                                                                                          |

**Limits for both (`GridLimits`, settings under `hsp.statements`):** file 5 MB (the multipart limit of the server is 5 MB a file already); at most 40 rows down to the heading row and 5,000 rows below it; 40 columns; a cell 2,000 characters; `.xlsx` unpacked 3 MiB a part and 4 MiB in all. One more row, column or byte refuses the file; nothing is cut silently. The bank text is cut to 500 characters **after** the key of the line was made.

**Amounts (`MoneyText.parse`):** optional `₹`, `Rs`, `Rs.`, `INR`; commas in the Indian or the western grouping; at most 2 decimals; an optional `Cr`/`Dr` behind it in the suffix form. More than 2 decimals, zero, a minus sign in the money-in column, brackets or any other character → `NOT_READABLE` (AC-3.2).

**Dates (`DayFirstDate.parse`):** always day first: `03/04/2026`, `03-04-2026`, `03.04.2026`, `03-04-26` (20yy), `03-Apr-2026`, `3 Apr 2026`, `03-APR-26`, a date cell; a time behind the date is ignored. A year outside 2000 to 2099 or a day that does not exist → `NO_DATE` (AC-3.3).

**Heading row (`StatementLayouts`):** the first of the first 40 rows in which a date word, a text word and a money word of `statement-headings.json` stand in three different cells (compared in small letters without dots and double spaces). None found → the screen shows the 40 rows and the Treasurer chooses the row and the columns (AC-2.2). The remembered layout is used when the heading row holds the same words in the same columns; otherwise `LAYOUT_CHANGED` and the step is shown again (AC-2.5).

**Rows:** a row without a date whose text cell begins with `TOTAL`, or whose amounts equal the sums so far, is `TOTAL_ROW`; a dated row without money in and out is `NO_AMOUNT` (an opening balance). The balance check walks the rows in file order, tries "oldest first" and "newest first", and names the first row that fits neither (AC-3.4). Money out, balances and the rows above the headings are used for the counts, the warning of AC-2.7 and the period, and are in no table (AC-11.2).

**Logs:** no exception text is built from a cell. Refusals carry a reason and row numbers. `LineTexts`, `StatementRows` and the readers have no logger (AC-11.5).

### 5.3 What is taken out of a bank text (`LineTexts`)

**[13.6, 13.7]** Read with the deviations 6, 7, 9 and 10 that section 13.6 accepts, and with X-2 and X-5 of section 13.7. **[14.4]** A short form also counts when a digit stands directly behind it (Y-1). **[16.3, 16.9, 16.10]** From 2027-01-02: P-1 to P-6 of section 16.3; the kind of a line is given by its first kind word (16.10), which replaces the first sentence of point 4.

In this order, on the text in capitals:

1. **Reference:** the value of the reference column, letters and digits only; valid when 6 to 35 long (F-005). Without a column or value: the first word of 12 to 22 letters and digits that holds at least 8 digits. It is removed from the text wherever it stands.
2. **UPI ID:** a word of the form `name@handle` (2 to 60 letters, digits, `.`, `_`, `-` before the `@`, 2 to 30 letters after it). Kept in small letters, removed from the text.
3. **Removed without being kept:** IFSC codes (4 letters, `0`, 6 letters or digits), phone numbers (10 digits beginning with 6 to 9, also behind `+91`, `91` or `0`), dates (the forms of 5.2), and every run of 7 or more digits.
4. **Kind:** `CHEQUE` when a whole word of the cheque list stands in the text (`CHQ`, `CHEQUE`, `CLG`, `CLEARING`, `MICR`), `CASH` for the cash list (`CASH`, `CDM`), else `TRANSFER`. **Mode:** `UPI` when the whole word `UPI` stands in the text, else Bank transfer (BR-7). **Cheque numbers:** every whole word of exactly 6 digits in the raw text and the reference column.
5. **Payer name (best effort, never a sure sign):** only in a text divided by `/`: the first part that is 2 to 60 letters, spaces and dots, has at least two words or one word of 4 letters and more, and is not on the word list of `statement-headings.json` (`UPI`, `CR`, `NEFT`, `IMPS`, `RTGS`, `TRANSFER`, `PAYMENT`, …). Otherwise there is no payer name.

The word lists are data in one resource file. They are a guess until real statements are seen (section 11.3).

### 5.4 The matching rule (`LineMatcher.match`)

Input: one line (date, amount, the result of 5.3, a flat chosen by hand or not) and `MatchFacts`. Output: state, flat, reasons, up to 3 suggestions, the known payment. Pure, total, the same answer for the same input.

**[13.2 to 13.5] From 2027-01-01:** the table of step 1 below is replaced by the table of section 13.2 (A-1, A-6); step 4 does not look at a payment from another line of the same statement (A-2); the row "The Treasurer chose the flat" of step 3 and the last sentence of step 4 are replaced by A-3; a line "Already recorded" is worked out again (A-4); sure signs are read with X-1, X-3, X-4 and X-6 of section 13.7. **[14.4]** Sure signs are also read with Y-1 to Y-3, and the suggestions are ordered with Y-4. **[14.1]** After a receipt of the line was reversed as a mistake, HSP's own answer only suggests (deviation 23). **[16.4 to 16.6, 16.9]** From 2027-01-02: a label or a bill number is a sure sign only when the label is whole and the text is explained (A-13). Sections 16.4 to 16.6 replace (b) of step 2, the rows of step 3 for HSP's own answer, X-1, X-3, X-4 and Y-1 to Y-3; references are compared by 16.9 (A-14). **[19.2]** From section 19: a remembered payer is a hint and never makes a line "Matched" (A-22, SEC-1); (c) of step 2 and the words "a sure remembered UPI ID" of 16.6 are read with P-1 to P-5 of 19.2.

**Step 1, already in the books (US-4), before everything else:**

| Check                                                                                                                                                                                          | Result                                                                              |
| ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| Live payments with the line's reference (typed one first), **any mode**, not from this line, add up to the amount                                                                              | **Already recorded** (`SAME_REFERENCE`) (AC-4.3)                                    |
| Such payments exist with another sum                                                                                                                                                           | **Check** (`REFERENCE_OTHER_AMOUNT`), not ticked (AC-4.4)                           |
| A live cheque payment has one of the line's cheque numbers and the same amount                                                                                                                 | **Already recorded** (`CHEQUE_NUMBER`) (AC-4.6)                                     |
| The date is in the future or more than 365 days before today                                                                                                                                   | **Date not allowed** (AC-3.6)                                                       |

**Step 2, signs.** Sure signs (BR-4), each gives one or more flats:

- (a) `BILL_NUMBER`: `YYYY-YY` then `/`, `-` or a space, then 6 digits, as a whole word, and it is the number of a live bill. A cancelled bill is no sign (E-11). The found number is removed from the text.
- (b) `FLAT_LABEL`: the label of a live flat as a whole word in one of the forms of D-8: `A-302`, `A/302`; and `A302`, `A 302` only when a letter meets a digit at the joint. Compared without regard to capitals. A flat number that itself holds `-` or `/` is compared as written.
- (c) `REMEMBERED_UPI`: the UPI ID is remembered for exactly one flat, and no owner or tenant of that flat started or ended after its last use.

Weak signs (BR-5): (a) `FLAT_NUMBER`: the number of a flat without its wing, as a whole word; (b) `NAME`: the full name of a current owner or tenant stands in the text as whole words; (c) `AMOUNT`: the amount equals the total dues of the flat **and at most 3 flats owe exactly that** (D-9); (d) `REMEMBERED_NAME`, `REMEMBERED_SEVERAL`, `REMEMBERED_OLD`: a remembered payer that is not sure (D-10).

**Step 3, the state:**

| Case                                                                                              | State                                                                                                                                      |
| ------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| The Treasurer chose the flat or split the line                                                    | The choice stays (AC-5.8); the line is ready; step 1 is still applied                                                                      |
| All sure signs name the same one flat                                                             | **Matched** to it, with the signs as reasons (AC-5.2). Weak signs for other flats do not change it; a different amount does not (AC-5.7)   |
| Sure signs name two or more flats                                                                 | **Check** with up to 3 of them (AC-5.3, E-2)                                                                                               |
| No sure sign, at least one weak sign                                                              | **Check** with up to 3 flats: most weak signs first, then natural order of the label. `AMOUNT` alone counts under the rule of D-9          |
| No sign                                                                                           | **No match** (AC-5.4)                                                                                                                      |

**Step 4, maybe already recorded (AC-4.5):** when the line has no hand choice and a flat of its result (the matched one, or a suggested one) has a live payment of the same amount received within 3 days before or after, the state is **Check** with `SAME_FLAT_AMOUNT_NEAR` and the receipt. A line with a hand choice shows the hint and stays ready; only a payment recorded **after** the choice sends it back to Check.

**Ticked** (worked out, not a state): the line is ready (Matched, or flats chosen by hand), its kind is `TRANSFER`, it has a valid reference and a received-from name, the amount is at most ₹99,99,999.99, and `hold` is off (AC-7.1). **Effect** (AC-5.7): the dues of the flat now, less the ticked lines of the same statement for that flat that come before it by date and row.

**The made-up sample as the worked example** (starting state of `samples/README.md`; 16 rows below the headings, 13 lines, 1 money out, 2 skipped):

| Line   | After 5.3                                                                  | Signs                                                         | Result                                                                                                          |
| ------ | -------------------------------------------------------------------------- | ------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| 1      | reference and `sunita@bank` out; words `… SUNITA RAO ABCD A-302 DEC`       | sure: label A-302                                             | Matched A-302, "settles all dues", ticked                                                                       |
| 2      | `… RAJU PATIL ABCD MAINTENANCE`                                            | weak: name → B-302; amount → all three                        | Check: B-302 (2 signs), A-301, A-302                                                                            |
| 3      | the reference that ends in 302 is out                                      | weak: amount → three flats                                    | Check: A-301, A-302, B-302                                                                                      |
| 4      | `NEFT CR MEENA JOSHI FLAT 302`                                             | weak: number 302 → A-302, B-302                               | Check: A-302, B-302                                                                                             |
| 5      | the two dates are out; `INT.PD TO`                                         | none                                                          | No match                                                                                                        |
| 6      | kind `CHEQUE`, cheque number 004512                                        | weak: amount → three flats                                    | Check by amount; never ticked; the cheque form is offered. Already recorded once that cheque payment exists     |
| 7      | reference and the phone number are out; `IMPS KIRAN M ABCD B302 DEC MAINT` | sure: label B-302 (`B302`, letter meets digit)                | Matched B-302, ticked                                                                                           |
| –      | money out                                                                  | –                                                             | no line                                                                                                         |
| 8, 9   | no reference; `BY TRANSFER MAINT A301`                                     | sure: label A-301                                             | Two lines (`occurrence` 1 and 2), both Matched A-301, not ticked: each needs a reference typed, and not the same |
| 10     | reference out; bill number found and removed                               | sure: bill → A-301                                            | Matched A-301, ticked                                                                                           |
| 11     | `… DEEPA N ABCD A-302 B-302`                                               | sure: labels A-302 and B-302                                  | Check with both; can be split                                                                                   |
| 12     | kind `CASH`                                                                | none (no flat owes ₹2,000.00)                                 | No match; never ticked                                                                                          |
| 13     | `PAYMENT GATEWAY SETTLEMENT 11DEC`                                         | none                                                          | No match                                                                                                        |

Ticked at once: lines 1, 7, 10 = 3 payments, ₹10,500.00, 3 flats. Uploading the file again adds 0 lines and says 13 were known.

### 5.5 Recording one line (`LineRecorder`)

```
record(caller, runId, lineId)                       one transaction for one line
 1  BillingLock.acquireWaiting()                    first statement; busy after 3 s -> the step stops, nothing changed
 2  CallerCheck.requireStillAllowed(PAYMENTS_MANAGE)
 3  line = lock the row FOR UPDATE                  gone or deleted -> FAILED CHANGED_MEANWHILE
 4  recorded in full already?                       -> ALREADY_DONE
 5  still ticked on the stored row?                 (state, hold, kind, reference, received from, date against today)
 6  the checks of step 1 and step 4 of 5.4 against the payments of THIS moment (AC-4.7)
                                                    [13.4] by one call of LineMatcher.match with fresh facts, no second copy of the rule
                                                    -> state saved as Already recorded or Check, outcome FAILED with the reason
 7  every flat still live (FlatBillingFacts.refs)   -> FAILED FLAT_GONE
 8  a Matched line gets its one part now; each open part:
        form = flat, part amount, mode, receivedOn = date of the line, reference, receivedFrom,
               confirmDuplicateReference = true     (a person saw every other use of the reference: 13.2, 13.4)
        Validator.validate(form)                    the annotations of PaymentCreate
        PaymentService.record(caller, part.requestKey, form)
        part: RECORDED, paymentId
 9  line: recordedAmount, state Recorded, run outcome;  RememberedPayers.learn
 commit                                             the lock is free again
any refusal of F-005 in 8 -> the whole line rolls back (all its parts), outcome FAILED PAYMENT_RULE;
the reason is stored on the line in a second short transaction without the billing lock
```

Why "at most once" holds (AC-7.5, AC-7.8, BR-10):

| Case                                              | What stops a second payment                                                                                                                                              |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Two presses, two tabs, two Treasurers             | The second one waits at the billing lock, then at the row, and finds the line recorded (step 4)                                                                          |
| The same press sent again                         | `Idempotency-Key` of the run: the same run comes back                                                                                                                    |
| A step asked for again after a lost connection    | It takes the lines of the run that have no outcome; a line done meanwhile is step 4                                                                                      |
| The server stops in the middle                    | The payment, its ledger rows, the part and the line are one transaction: all or nothing. The run simply has lines left                                                   |
| A fault in this code                              | `payment.request_key` is unique per society and the key belongs to the part; `statement_line_part.payment_id` is unique; `recorded_amount <= amount` is a CHECK          |
| The same file twice, overlapping files            | `line_key` + `occurrence` unique per bank account (D-4)                                                                                                                  |
| The bank reworded an old line (E-8)               | **[13.2]** A new line with the reference of a recorded line: Check (`REFERENCE_ON_OTHER_LINE`), never recorded without a person                                                                                     |
| The same payment typed by hand                    | Step 6 at the moment of recording, not at the upload                                                                                                                     |

**The lock and other people (AC-7.6):** the lock is held from step 1 to the commit of one line (one to ten payments). After each line, outside any transaction and without a connection: when `SocietyWaits.waiting(society) > 0`, or after every fifth line, the thread sleeps `hsp.statements.record-pause` (120 ms), longer than the 100 ms between two tries of a waiting request. So a request on the same server gets the lock after one line, one on another server after five at most. The run itself waits like everybody (step 1) and holds one waiting place at most.

**Lock order, the same everywhere:** billing lock, then line row. A reversal holds the billing lock when the listener takes the line row. Changes of a line (E14 to E18) take only the line row. Nobody takes the billing lock while holding a line row.

**[14.1, 14.5, 14.6]** As built, a change of a line also takes one lock of the society for lines, after the billing lock and never before it (deviation 21). Cancellations and set-up changes of billing wait for the billing lock like payments (A-7). A fault of the server at one line marks the line and ends the step (A-8).

### 5.6 Read methods added to other modules

| Module, class                         | Method                                                                                                    | For                 |
| ------------------------------------- | --------------------------------------------------------------------------------------------------------- | ------------------- |
| `billing`, `DuesListService`          | `outstandingByFlat()`: total dues now of every flat that owes                                             | sign (c), effect    |
| `billing`, `BillQueryService`         | `flatsOfLiveBills(numbers)`                                                                               | sign (a)            |
| `billing`, `PaymentQueryService`      | `liveByReferences(references)` (every mode), `liveChequesByNumbers(numbers)`, `liveOfFlatsBetween(flatIds, from, to)`; each answers id, receipt number, flat, amount, received on, recorded at | US-4 |
| `flat`, `FlatBillingFacts`            | `payerNames()`: names of current owners and tenants per flat; `lastOccupancyChange(flatIds)`              | sign (b), AC-8.4    |

Each takes at most 1,000 values a call; the loader asks in steps.

## 6. Data model

Migration: **`V43__bank_statements.sql`** (one file). **[13.8]** A second one, `V44__statement_known_payment.sql` (or the next free number), adds one column and two indexes to `statement_line`. Six society tables, each with the standard column block of `BaseEntity`, `UNIQUE (id, society_id)`, composite foreign keys, `ENABLE ROW LEVEL SECURITY`, policy `society_isolation`, grants to `${approle}` and a line in `RlsInventoryIT` (ADR-012; no `FORCE`, as decided there). Grants: `SELECT, INSERT, UPDATE` on all six; no `DELETE` (deletes are soft, texts are emptied).

| Table                  | Column                                                              | Type                           | Constraints, notes                                                                                                                                   |
| ---------------------- | ------------------------------------------------------------------- | ------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------- |
| `bank_account`         | `name`                                                              | varchar(40)                    | unique index on (`society_id`, `lower(name)`) where live                                                                                             |
|                        | `last4`                                                             | char(4)                        | CHECK four digits                                                                                                                                    |
|                        | `active`                                                            | boolean                        |                                                                                                                                                      |
|                        | `layout`                                                            | jsonb NULL                     | heading words and columns as confirmed; no cell of a statement                                                                                       |
| `bank_statement`       | `bank_account_id`                                                   | uuid                           | FK                                                                                                                                                   |
|                        | `file_name`                                                         | varchar(80)                    | digit runs masked (C-13)                                                                                                                             |
|                        | `period_from`, `period_to`                                          | date NULL                      | first and last dated row                                                                                                                             |
|                        | `rows_read`, `rows_skipped`, `known_lines`                          | integer                        | counts of the upload                                                                                                                                 |
|                        | `uploaded_by_member_id`, `uploaded_at`                              | uuid, timestamptz              |                                                                                                                                                      |
|                        | `request_key`                                                       | uuid                           | unique per society: the same save twice is one statement                                                                                             |
| `statement_line`       | `statement_id`, `bank_account_id`                                   | uuid                           | FKs                                                                                                                                                  |
|                        | `row_no`                                                            | integer                        | row in the file                                                                                                                                      |
|                        | `txn_date`, `amount`                                                | date, numeric(12,2)            | CHECK amount > 0                                                                                                                                     |
|                        | `line_key`, `occurrence`                                            | char(64), smallint             | **unique (`bank_account_id`, `line_key`, `occurrence`) where live** (D-4)                                                                            |
|                        | `reference`, `reference_typed`                                      | varchar(35) NULL               | capitals, letters and digits                                                                                                                         |
|                        | `bank_text`, `payer_name`, `upi_id`                                 | varchar(500), (100), (100) NULL | emptied after 12 months                                                                                                                              |
|                        | `texts_removed_at`                                                  | timestamptz NULL               |                                                                                                                                                      |
|                        | `kind`, `mode`                                                      | varchar(10), varchar(15)       | CHECK lists                                                                                                                                          |
|                        | `state`                                                             | varchar(20)                    | CHECK the seven of AC-5.1                                                                                                                            |
|                        | `flat_id`                                                           | uuid NULL                      | the matched flat                                                                                                                                     |
|                        | `match`                                                             | jsonb NULL                     | reasons, suggestions, known payment: codes and ids only, no text of the bank                                                                         |
|                        | `chosen_by_member_id`, `chosen_at`                                  | uuid, timestamptz NULL         | AC-6.2                                                                                                                                               |
|                        | `received_from`, `received_from_source`                             | varchar(100), varchar(10) NULL |                                                                                                                                                      |
|                        | `hold`                                                              | boolean                        | "not now"                                                                                                                                            |
|                        | `recorded_amount`                                                   | numeric(12,2)                  | CHECK `0 <= recorded_amount <= amount`                                                                                                               |
|                        | `set_aside_reason`, `set_aside_note`, `set_aside_by_member_id`, `set_aside_at` | varchar(30), varchar(200), uuid, timestamptz NULL | CHECK: all or none; note required for `OTHER`                                                              |
|                        | `run_id`, `run_outcome`, `last_failure`                             | uuid, varchar(15), varchar(40) NULL |                                                                                                                                                 |
| `statement_line_part`  | `line_id`, `part_no`                                                | uuid, smallint                 | unique where live                                                                                                                                    |
|                        | `flat_id`, `amount`                                                 | uuid, numeric(12,2)            | CHECK amount > 0                                                                                                                                     |
|                        | `request_key`                                                       | uuid                           | unique per society; the `Idempotency-Key` of its payment                                                                                             |
|                        | `payment_id`                                                        | uuid NULL                      | FK (`payment_id`, `society_id`) → `payment`; **unique**                                                                                              |
|                        | `status`                                                            | varchar(20)                    | `PLANNED`, `RECORDED`, `REVERSED_MISTAKE`, `REVERSED_FAILED`; CHECK: a payment exactly when not `PLANNED`                                             |
| `remembered_payer`     | `kind`                                                              | varchar(10)                    | `UPI_ID`, `NAME`                                                                                                                                     |
|                        | `payer_key`                                                         | char(64)                       | keyed hash of kind and payer; unique (`payer_key`, `flat_id`) where live                                                                             |
|                        | `payer_text`                                                        | varchar(100) NULL              | shown and searched; emptied when forgotten, and the key replaced by a random one                                                                     |
|                        | `flat_id`, `last_used_on`, `uses`                                   | uuid, date, integer            |                                                                                                                                                      |
| `statement_record_run` | `statement_id`, `started_by_member_id`                              | uuid                           |                                                                                                                                                      |
|                        | `lines`, `payments`, `total`                                        | integer, integer, numeric(14,2) | what was confirmed                                                                                                                                  |
|                        | `request_key`, `request_hash`                                       | uuid, char(64)                 | unique per society                                                                                                                                   |
|                        | `finished_at`                                                       | timestamptz NULL               | the results are counted from the lines                                                                                                               |

Indexes: `statement_line (society_id, statement_id, state, txn_date, row_no)`; `statement_line (society_id, run_id) where run_outcome is null`; `statement_line (society_id, reference)`; `bank_statement (society_id, bank_account_id, period_from)`; `remembered_payer (society_id, flat_id)`; partial index for the open count on `statement_line (society_id) where state in ('MATCHED','CHECK','NO_MATCH','DATE_NOT_ALLOWED')`.

Also in V43: the action names of the four limits in the CHECK of `action_attempt` (`STMT_FILE`, `STMT_ROWS`, `STMT_MATCH`, `STMT_RECORD`, each with `_NOTED`, and `STMT_FILE_SOC_NOTED`); the function `hsp_rls.purge_statement_texts()`, owner-owned, without parameters, the ages fixed in it: texts of lines whose statement was uploaded more than 12 months ago, and of lines of deleted statements, set to NULL; payers not used for 24 months or whose flat is deleted are forgotten (text NULL, key random, soft-deleted). `EXECUTE` to `${approle}` only.

The key of the hash is the existing key of the server for keyed hashes. If it is ever changed, old lines are no longer recognised as the same (AC-4.1); the reference check (AC-4.3) still protects recorded money. This is said in the README (T-18).

## 7. Front-end

**Web only** (Q11). Nothing on the phone, nothing for residents. All calls through `packages/shared/api/statements.ts` and `api/hooks/statements.ts`; validation `packages/shared/validation/statements.ts` (zod: account name, last 4 digits, reference with the pattern of F-005, parts that add up); formats from `packages/shared/format`.

| Screen                     | Route                              | Built from                                                                                                    | Does                                                                                                                                                                                                                                                                                                                         |
| -------------------------- | ---------------------------------- | ------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Menu                       | `AppShell`                         | existing menu, by `PAYMENTS_MANAGE`                                                                           | "Bank statements" beside "Payments", with the number of open lines (E13, read again after a run and at most once a minute)                                                                                                                                                                                                   |
| **S-63** Bank statements   | `/bank-statements`                 | `ListPage`, `FilterBar` (account)                                                                             | E8; a gap is a note row between two statements (C-11); buttons "Upload statement", "Bank accounts", "Remembered payers"; delete with `ConfirmDialog`                                                                                                                                                                         |
| **S-64** Upload            | `/bank-statements/upload`          | `StepsCard` (new, from S-17), `FileUpload`                                                                    | 1 account (already chosen when only one is active) and file → 2 columns: the heading row, a select per field, the first 10 lines beside it, changed at once through E6 (shown only the first time or when the headings changed; "Change columns" opens it) → 3 counts, warnings, the confirmation of AC-2.7 → "Continue" = E7 |
| **S-65** Statement         | `/bank-statements/[id]`            | `CountTabs` (new), `ListPage` + `DataTable` (`stackOnSmall`), `useSearchText`, `FlatPicker` (one-flat mode), `ConfirmDialog`, `PlainText` | Calls E11 when it opens. Head: account, period, lines, sum. Per line: date, amount, payer, bank text, state, flat, reason, effect. Actions by state: choose flat, split (dialog with 2 to 10 rows and the rest to place), type reference, received from, hold, set aside, bring back, "Record payment" form for a cheque line, receipt link. "Record": E20 → confirmation (payments, total, flats, "residents get a message") → E21 → E22 in a loop with a progress bar → result with the reasons of the lines that did not work |
| **S-66** Bank accounts     | `/bank-statements/accounts`        | `ListPage`, form pieces                                                                                       | US-1                                                                                                                                                                                                                                                                                                                         |
| **S-67** Remembered payers | `/bank-statements/payers`          | `ListPage`, `useSearchText`                                                                                   | US-8: payer, flat, last use, sure or weak, delete                                                                                                                                                                                                                                                                            |
| Payment details (S of F-005) | `/payments/[id]`                 | `PaymentScreen`                                                                                               | With `PAYMENTS_MANAGE`: asks E19 and shows "From bank statement <account> ··<last4>, line of <date>" with a link (AC-7.7)                                                                                                                                                                                                    |
| Record payment (F-005)     | `/payments/new`                    | `RecordPaymentScreen`                                                                                         | **[15.5]** Filled for a cheque of a statement line inside the tab, not from the address (AC-6.5, A-12). Before 2027-01-02: reads `flatId`, `amount`, `receivedOn`, `mode`, `chequeNumber` from the address                                                                                                                                                                                   |

Rules for the screens: a bank text is always a text node in `PlainText` (AC-11.7); nothing of a line is put into the address of a page, the title of the tab or a console message; at 390 px a line is a card with the amount on its own row (the pieces repaired by B-129 are used), at 1280 px a table (AC-11.9); a refusal by a limit shows the waiting time (B-131).

### 7.1 Texts (English final; Hindi and Marathi are drafts for the product owner)

All keys under `statements.*` in `en.json`, `hi.json`, `mr.json`, and the error and reason texts in `messages*.properties`, in the same commit (the key tests fail otherwise). The table holds the texts a person reads most; the full key list is made in T-13 from sections 4 and 5 with the same wording.

| Key                         | English                                                                     | Hindi (draft)                                                                 | Marathi (draft)                                                                |
| --------------------------- | --------------------------------------------------------------------------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| `menu`                      | Bank statements                                                             | बैंक स्टेटमेंट                                                                | बँक स्टेटमेंट                                                                  |
| `upload.button`             | Upload statement                                                            | स्टेटमेंट अपलोड करें                                                          | स्टेटमेंट अपलोड करा                                                            |
| `upload.nothingRecorded`    | Nothing is recorded yet. First check how HSP read the file.                 | अभी कुछ दर्ज नहीं हुआ है। पहले देखें कि HSP ने फ़ाइल कैसे पढ़ी।               | अजून काहीही नोंदवलेले नाही. आधी HSP ने फाइल कशी वाचली ते तपासा.                |
| `columns.date`              | Date                                                                        | तारीख                                                                         | तारीख                                                                          |
| `columns.text`              | Bank text                                                                   | बैंक का विवरण                                                                 | बँकेचा तपशील                                                                   |
| `columns.moneyIn`           | Money in                                                                    | जमा राशि                                                                      | जमा रक्कम                                                                      |
| `columns.moneyOut`          | Money out                                                                   | निकासी राशि                                                                   | काढलेली रक्कम                                                                  |
| `columns.reference`         | Reference                                                                   | संदर्भ संख्या                                                                 | संदर्भ क्रमांक                                                                 |
| `columns.balance`           | Balance                                                                     | शेष राशि                                                                      | शिल्लक                                                                         |
| `refused.XLS`               | Open the file in Excel and save it as .xlsx                                 | फ़ाइल को Excel में खोलें और .xlsx के रूप में सहेजें                           | फाइल Excel मध्ये उघडा आणि .xlsx म्हणून जतन करा                                 |
| `refused.PDF`               | A PDF cannot be read. Download the statement from the bank as Excel or CSV. | PDF नहीं पढ़ा जा सकता। बैंक से स्टेटमेंट Excel या CSV में डाउनलोड करें।       | PDF वाचता येत नाही. बँकेकडून स्टेटमेंट Excel किंवा CSV मध्ये डाउनलोड करा.      |
| `refused.ENCRYPTED`         | The file has a password. Save a copy without a password and upload that.    | फ़ाइल पर पासवर्ड है। बिना पासवर्ड की प्रति सहेजें और उसे अपलोड करें।          | फाइलला पासवर्ड आहे. पासवर्डशिवाय प्रत जतन करा आणि ती अपलोड करा.                |
| `refused.TOO_MANY_ROWS`     | The file has more than 5,000 rows. Download a shorter period.               | फ़ाइल में 5,000 से अधिक पंक्तियाँ हैं। कम अवधि का स्टेटमेंट डाउनलोड करें।     | फाइलमध्ये 5,000 पेक्षा जास्त ओळी आहेत. कमी कालावधीचे स्टेटमेंट डाउनलोड करा.    |
| `warning.ACCOUNT_DIGITS`    | The file seems to be of an account ending in {{found}}, not {{expected}}.   | यह फ़ाइल {{found}} पर समाप्त होने वाले खाते की लगती है, {{expected}} की नहीं। | ही फाइल {{found}} ने संपणाऱ्या खात्याची दिसते, {{expected}} ची नाही.           |
| `warning.BALANCE_BREAK`     | The balance does not add up at row {{row}}. Rows may be missing.            | पंक्ति {{row}} पर शेष राशि नहीं मिलती। कुछ पंक्तियाँ छूटी हो सकती हैं।        | ओळ {{row}} वर शिल्लक जुळत नाही. काही ओळी राहिल्या असू शकतात.                   |
| `counts.known`              | {{count}} lines were already known and are not added again.                 | {{count}} पंक्तियाँ पहले से ज्ञात थीं, दोबारा नहीं जोड़ी गईं।                 | {{count}} ओळी आधीच माहीत होत्या, पुन्हा जोडल्या नाहीत.                         |
| `state.MATCHED`             | Matched                                                                     | मिलान हुआ                                                                     | जुळले                                                                          |
| `state.CHECK`               | Check                                                                       | जाँचें                                                                        | तपासा                                                                          |
| `state.NO_MATCH`            | No match                                                                    | कोई मिलान नहीं                                                                | जुळणी नाही                                                                     |
| `state.ALREADY_RECORDED`    | Already recorded                                                            | पहले से दर्ज                                                                  | आधीच नोंदवलेले                                                                 |
| `state.RECORDED`            | Recorded                                                                    | दर्ज किया गया                                                                 | नोंदवले                                                                        |
| `state.SET_ASIDE`           | Set aside                                                                   | अलग रखा गया                                                                   | बाजूला ठेवले                                                                   |
| `state.DATE_NOT_ALLOWED`    | Date not allowed                                                            | तारीख मान्य नहीं                                                              | तारीख मान्य नाही                                                               |
| `tab.DONE`                  | Done                                                                        | पूर्ण                                                                         | पूर्ण                                                                          |
| `sign.FLAT_LABEL`           | Flat {{flat}} in the bank text                                              | बैंक के विवरण में फ़्लैट {{flat}}                                             | बँकेच्या तपशिलात फ्लॅट {{flat}}                                                |
| `sign.BILL_NUMBER`          | Bill {{bill}} in the bank text                                              | बैंक के विवरण में बिल {{bill}}                                                | बँकेच्या तपशिलात बिल {{bill}}                                                  |
| `sign.REMEMBERED_UPI`       | Remembered payer                                                            | याद रखा गया भुगतानकर्ता                                                       | लक्षात ठेवलेला भरणारा                                                          |
| `sign.FLAT_NUMBER`          | Flat number {{number}} without its wing                                     | बिना विंग के फ़्लैट नंबर {{number}}                                           | विंगशिवाय फ्लॅट क्रमांक {{number}}                                             |
| `sign.NAME`                 | Name of an owner or tenant                                                  | मालिक या किरायेदार का नाम                                                     | मालक किंवा भाडेकरूचे नाव                                                       |
| `sign.AMOUNT`               | Amount equals the dues                                                      | राशि बकाया के बराबर है                                                        | रक्कम थकबाकीइतकी आहे                                                           |
| `effect.SETTLES`            | settles all dues                                                            | पूरा बकाया चुकता                                                              | संपूर्ण थकबाकी फेडली जाते                                                      |
| `effect.LEAVES_OPEN`        | leaves {{amount}} open                                                      | {{amount}} बकाया रहेगा                                                        | {{amount}} थकबाकी राहील                                                        |
| `effect.ADVANCE`            | {{amount}} becomes advance                                                  | {{amount}} अग्रिम बनेगा                                                       | {{amount}} आगाऊ जमा होईल                                                       |
| `known.SAME_FLAT_AMOUNT_NEAR` | Maybe already recorded: receipt {{receipt}}                               | शायद पहले से दर्ज: रसीद {{receipt}}                                           | कदाचित आधीच नोंदवलेले: पावती {{receipt}}                                       |
| `known.RECEIPT_REVERSED`    | Receipt {{receipt}} was reversed                                            | रसीद {{receipt}} रद्द की गई थी                                                | पावती {{receipt}} रद्द केली होती                                               |
| `needs.REFERENCE`           | Type the reference before this line can be recorded                         | इस पंक्ति को दर्ज करने से पहले संदर्भ संख्या लिखें                            | ही ओळ नोंदवण्यापूर्वी संदर्भ क्रमांक लिहा                                      |
| `chosenBy`                  | Chosen by {{name}}                                                          | {{name}} द्वारा चुना गया                                                      | {{name}} यांनी निवडले                                                          |
| `record.confirm`            | Record {{payments}} payments of {{total}} for {{flats}} flats? The residents get a message for each payment. | {{flats}} फ़्लैटों के {{total}} के {{payments}} भुगतान दर्ज करें? हर भुगतान पर निवासियों को संदेश जाएगा। | {{flats}} फ्लॅटसाठी {{total}} चे {{payments}} भरणे नोंदवायचे? प्रत्येक भरण्यासाठी रहिवाशांना संदेश जाईल. |
| `record.progress`           | {{done}} of {{all}} recorded                                                | {{all}} में से {{done}} दर्ज                                                  | {{all}} पैकी {{done}} नोंदवले                                                  |
| `record.result`             | {{recorded}} payments recorded, {{failed}} lines not recorded               | {{recorded}} भुगतान दर्ज, {{failed}} पंक्तियाँ दर्ज नहीं हुईं                 | {{recorded}} भरणे नोंदवले, {{failed}} ओळी नोंदवल्या नाहीत                      |
| `record.busy`               | Billing is busy, try again                                                  | बिलिंग व्यस्त है, फिर से प्रयास करें                                          | बिलिंग व्यस्त आहे, पुन्हा प्रयत्न करा                                          |
| `setAside.INTEREST`         | Interest                                                                    | ब्याज                                                                         | व्याज                                                                          |
| `setAside.PAYMENT_GATEWAY`  | Payment gateway                                                             | पेमेंट गेटवे                                                                  | पेमेंट गेटवे                                                                   |
| `gap`                       | No lines between {{from}} and {{to}}. Check that no statement is missing.   | {{from}} और {{to}} के बीच कोई पंक्ति नहीं। देखें कि कोई स्टेटमेंट छूटा तो नहीं। | {{from}} ते {{to}} दरम्यान एकही ओळ नाही. एखादे स्टेटमेंट राहिले नाही ना ते तपासा. |
| `origin`                    | From bank statement {{account}}, line of {{date}}                           | बैंक स्टेटमेंट {{account}} से, {{date}} की पंक्ति                             | बँक स्टेटमेंट {{account}} मधून, {{date}} ची ओळ                                 |
| `textsRemoved`              | Text deleted after 12 months                                                | विवरण 12 महीने बाद हटा दिया गया                                               | तपशील 12 महिन्यांनंतर काढला                                                    |
| `payers.title`              | Remembered payers                                                           | याद रखे गए भुगतानकर्ता                                                        | लक्षात ठेवलेले भरणारे                                                          |

## 8. Security design

| Endpoint / data                               | Who                                                                                 | Scoping and protection                                                                                                                                                                                                                             |
| --------------------------------------------- | ----------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| E1 to E25                                     | `PAYMENTS_MANAGE` (Society Admin, Treasurer). Everyone else 403, no login 401       | `@PreAuthorize` on every method (build rule). Society by `@TenantId` and row level security; an id of another society is 404, the same answer as an unknown id (AC-11.1). Every write calls `CallerCheck.requireStillAllowed`                      |
| A record run                                  | Only the person who started it                                                      | Another person gets 404; he starts his own run                                                                                                                                                                                                     |
| Bank text, payer, UPI ID, remembered payers   | The same two roles                                                                  | Never in an answer of a resident address, a receipt, a notification, an export or a report: no class outside `com.hsp.statement` reads these tables (build rule, T-1). `receivedFrom` of the payment is the owner's name unless a person chose otherwise (D-11) |
| Logs                                          | Nobody                                                                              | No text, name, UPI ID, reference or amount of a line in a log line or an exception text; a test uploads the sample and searches the captured log for each of its values (AC-11.5)                                                                  |
| Audit                                         | As today                                                                            | Eight actions with ids, counts and totals only: `STATEMENT_UPLOADED`, `STATEMENT_DELETED`, `STATEMENT_RECORD_STARTED`, `STATEMENT_LINE_SET_ASIDE`, `STATEMENT_LINE_BROUGHT_BACK`, `BANK_ACCOUNT_CHANGED`, `REMEMBERED_PAYER_DELETED`, and the refusal of a limit as today. Payments write their F-005 rows |
| Files                                         | –                                                                                   | Kind by content; read once in memory under the gate; never stored, never given out, so nothing to scan and nothing to download. Formulas are never worked out; outside entities of the XML are off; real unpacked size counted before opening      |
| Limits                                        | Per person and society, all servers                                                 | `statement-file` 60 an hour a person, 240 a society; `statement-rows` 120 in 10 minutes; `statement-match` 20 a minute; `statement-record` 10 a minute (starts of a run). Refused files count. Beside them the places of B-107 and B-120 and the gate of D-13 |
| Texts on the screen                           | –                                                                                   | Text nodes only; nothing is read as HTML, Markdown or a link (AC-11.7)                                                                                                                                                                             |
| Retention                                     | –                                                                                   | D-14; fixed in the database function, no caller can shorten or lengthen it                                                                                                                                                                         |
| Wrong match                                   | –                                                                                   | Nothing is recorded without a press (Q1); a sure sign is only a bill number, a full label or a remembered UPI ID; every reason is shown; a wrong one is undone with the reversal of F-005 (US-9)                                                   |

For the security tester, by effect: try to reach lines of another society; to make one line pay twice (two sessions, repeated steps, a second run, a reversal in between); to get a bank text into a resident's answer, a log or an audit row; to hold the billing lock of a society with a long run; to fill the memory with files; to make HSP work out or pass on a formula; to make a line "Matched" to a flat its text does not name.

## 9. Jobs, notifications, integrations

- **Job:** `StatementCleanupJob`, daily 04:15 Asia/Kolkata, one call of `hsp_rls.purge_statement_texts()`; safe to run twice and on two servers.
- **Notifications:** none new. `PaymentService.record` asks for "payment recorded" as for a typed payment (Q6).
- **Event:** `PaymentReversed`, published by `billing` inside the transaction of the reversal, heard by `statement` in the same transaction: "Entered by mistake" → the part is `REVERSED_MISTAKE`, the line is Check again with "Receipt … was reversed", only that part is open (AC-9.1, AC-9.3), the payer is forgotten for that flat (AC-8.6); "Payment failed" → the part is `REVERSED_FAILED`, the line stays Recorded with the mark "Reversed" (AC-9.2).
- **Integrations:** none. No statement data leaves HSP.
- **Settings** (`hsp.statements.*`, all with defaults, ranges checked at the start): `max-file-bytes` 5242880, `max-rows` 5000, `max-columns` 40, `max-cell-chars` 2000, `xlsx-max-part-bytes` 3145728, `xlsx-max-total-bytes` 4194304, `reads-at-a-time` 1, `read-wait` 10s, `record-step` 25, `record-pause` 120ms, `record-pause-every` 5; and the four limits under `hsp.limits`. No change of the proxy: a file goes the way of every multipart request (login first, 5.5 MB, the 40 places).

## 10. Task breakdown for the developer

In this order; each task ends with its tests green and its own commit `F-012.1: dev — T-n …`. Sizes are developer days and are estimates.

| Task | Description                                                                                                                                                                                                                                                                                                                                             | Satisfies                                                        | Est. |
| ---- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- | ---- |
| T-0  | **Proposal of the Manager, see 11.4:** B-129 (amounts at 390 px), B-131 (waiting time when a list is refused), the screens of B-133. Own commits named after the items                                                                                                                                                                                  | AC-11.9 uses the result                                          | 1.5  |
| T-1  | `V43__bank_statements.sql`, the six entities and repositories, `RlsInventoryIT`, the lists of ADR-007 (`StatementStore`), build rule "only `com.hsp.statement` reads these tables", `AuditAction` and `LimitedRequest` values, settings with `StartupSettingsGuard`                                                                                     | BR-1, AC-11.1, AC-11.3, AC-11.6, AC-11.8                         | 2    |
| T-2  | Bank accounts: E1 to E4                                                                                                                                                                                                                                                                                                                                 | AC-1.1 to AC-1.4                                                 | 1    |
| T-3  | The sample moves to `packages/shared/test-fixtures/bank-statement/` with `expected.json` (11.5). `SpreadsheetReader.readGrid`, `DelimitedTextReader`, `GridLimits`, `MoneyText`, `DayFirstDate`, with hostile files made in the tests; the remark of ADR-010 filled with results                                                                        | AC-2.6, AC-3.2, AC-3.3, AC-3.5, AC-11.7, AC-11.8                 | 3    |
| T-4  | `StatementFiles`, `StatementLayouts` with `statement-headings.json`, `StatementRows`                                                                                                                                                                                                                                                                    | AC-2.2 to AC-2.5, AC-2.7, AC-3.1, AC-3.4, AC-3.6, BR-2           | 2.5  |
| T-5  | `LineTexts`, `LineMatcher`, `MatchFacts`; the test set of at least 200 made-up lines with the right answer written first (12.1)                                                                                                                                                                                                                         | AC-4.3 to AC-4.6, AC-5.1 to AC-5.7, BR-4 to BR-6, AC-12.1 to AC-12.4 | 3.5 |
| T-6  | `billing` and `flat`: the read methods of 5.6, the event `PaymentReversed`, references of UPI and Bank transfer as one space (C-14) with the F-005 tests adjusted                                                                                                                                                                                       | AC-4.3, AC-9.1, base of US-5                                     | 1.5  |
| T-6a | **New, 2027-01-01, the first task of part 2 (section 13.9).** First commit: the changed and new answers of `match-cases.json` with the new fields of `MatchSet`. Second commit: the rule of section 13 (A-1, A-2, A-3, A-6, X-1 to X-6) in the classes of T-5 and the word file | AC-4.3 to AC-4.6, AC-5.2, AC-5.3, AC-6.2, AC-8.4, AC-12.1 | 2 |
| T-7  | **[+ 13.9]** `StatementFileGate`, `StatementUploadService`: E5, E6, E7; line keys, known lines, one upload per account, limits                                                                                                                                                                                                                                       | AC-2.1, AC-2.5, AC-4.1, AC-4.2, AC-11.2, AC-11.8, BR-9           | 3    |
| T-8  | **[+ 13.9]** `MatchFactsLoader`, `StatementMatchService`, `StatementQueryService`: E8 to E13, E19; gaps; counts                                                                                                                                                                                                                                                      | AC-4.7, AC-5.8, AC-6.1, AC-7.7, AC-10.1 to AC-10.4               | 3    |
| T-9  | **[+ 13.9]** `StatementLineService`: E14 to E18                                                                                                                                                                                                                                                                                                                      | AC-6.2 to AC-6.8                                                 | 2    |
| T-10 | **[+ 13.9]** `RecordRunService`, `LineRecorder`: E20 to E23, the pause rule, the tests of "at most once" and of the lock; what happens to mails above the share of a society (C-17)                                                                                                                                                                                  | AC-7.1 to AC-7.8, BR-3, BR-7, BR-8, BR-10, BR-11                 | 3.5  |
| T-11 | **[+ 13.9]** `RememberedPayers`, `PaymentReversedListener`: E24, E25, learn, sure and weak, forget                                                                                                                                                                                                                                                                   | AC-8.1 to AC-8.7, AC-9.1 to AC-9.4                               | 2    |
| T-12 | `StatementCleanupJob` and the function with its tests; the log test; the audit rows                                                                                                                                                                                                                                                                     | AC-8.7, AC-11.3, AC-11.5, AC-11.6                                | 1    |
| T-12a to T-12e | **New, 2027-01-01, the first tasks of part 2b (section 14.8).** T-12a: the new answers of `match-cases.json`, then Y-1 to Y-4. T-12b: bill changes wait for the billing lock (A-7, ADR-013). T-12c: a faulty line is marked and the step stops (A-8). T-12d: payers of a flat forgotten when the texts are gone (A-9). T-12e: `changedLines` (A-10) | AC-5.2, AC-5.3, AC-7.4, AC-7.6, AC-8.6, AC-12.1 | 3 |
| T-13 | **[+ 13.9]** Shared: API client and hooks, zod, all texts in three languages, generated contract                                                                                                                                                                                                                                                                     | AC-11.9                                                          | 1.5  |
| T-14 | Web: menu with the count, S-63, S-66, S-67; `CountTabs`                                                                                                                                                                                                                                                                                                 | US-1, US-8, US-10                                                | 2    |
| T-15 | **[+ 13.9]** Web: `StepsCard` out of S-17, S-64                                                                                                                                                                                                                                                                                                                      | US-2, US-3                                                       | 2    |
| T-16 | **[+ 13.9]** Web: S-65 with all actions and the run; `FlatPicker` one-flat mode; origin on the payment page; the filled cheque form                                                                                                                                                                                                                                  | US-5, US-6, US-7, US-9, AC-11.4, AC-11.7                         | 4    |
| T-17 | **[+ 13.9]** Browser test of the worked example with the sample (upload, columns, the 13 lines, choose, split, record, reverse), at 390 px and 1280 px                                                                                                                                                                                                               | 4.1 of the requirements, AC-11.9                                 | 1.5  |
| T-18 | Measured: the list within 30 s and 500 payments within 120 s on CI, the heap of the largest file, other people saving during a run. README (settings, memory, retention, the key), `FEATURE_REGISTRY.md`, `03-dev-notes.md`                                                                                                                             | AC-7.6, AC-12.5, AC-11.8                                         | 2    |
| T-19 | **[+ 13.9]** **Waits for Q12.** The real, anonymous statements are read on the developer's computer, outside the repository; what differs becomes made-up lines of the test set and words of the resource file                                                                                                                                                       | AC-12.1, AC-12.2 on real forms                                   | 1    |

Sum without T-0 and T-19: about 42 days (39, and 3 for section 13). Slices for commits and reviews: A = T-1 to T-6 (nothing visible), B = T-6a to T-12 (the API), C = T-13 to T-18 (the screens and the proof).

## 11. Risks, limits and decisions

### 11.1 ADRs

- **ADR-020 (new):** bank statements: one general reader in three layers, lines are kept and the file is not, a line is known by a keyed hash, money through `PaymentService` one line at a time.
- **ADR-010, remark of 2026-12-31:** the second way into `SpreadsheetReader`, the reader for `.csv` in the same package, and why a statement keeps its lines although point 5 keeps nothing at a preview.
- `ARCHITECTURE.md`: module `statement`, and the line "Bank statements" in the cross-cutting table.
- Not changed: ADR-007 gets its list entries in T-1 with the code; ADR-012, ADR-013, ADR-015, ADR-017, ADR-018 and ADR-019 are followed as they are.

### 11.2 Risks

| #   | Risk                                                                                                                             | What is done                                                                                                                                                    |
| --- | -------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| R-1 | No real statement was seen. Headings, the place of the reference, cheque and cash words and the form of UPI texts are guesses    | Words are data in one file; the Treasurer can always set the columns by hand; nothing unsure is a sure sign (D-9 to D-11); T-19                                 |
| R-2 | The memory of a file read is an estimate                                                                                         | One at a time, small unpacked sizes, measured in T-18 before the feature is called done                                                                         |
| R-3 | 500 payments in 120 s with the pause of D-5 is not measured                                                                      | T-18; a longer time is a finding, the pause stays                                                                                                               |
| R-4 | A label that is also a word of a bank (`A 1`, `CR-1`) gives a wrong sure match                                                   | Whole words only, the reason is always shown, nothing is recorded unseen; the test set holds such cases; undone by US-9                                         |
| R-5 | The first upload of old months sends a message for each old payment and may use the e-mail share of the society for the day      | The confirmation names the number; T-10 writes down what happens above the share. A choice "no messages" is Q6 and not built                                    |
| R-6 | A changed key of the server for keyed hashes makes old lines look new                                                            | The reference check still protects recorded money; README                                                                                                       |
| R-7 | The feature branch will meet the Manager's change of `PROJECT_PLAN.md` (the row moves to Phase 2)                                | This stage changes only the status cells of the row and adds one log line                                                                                       |

### 11.3 Q12: what can be built and what cannot be proven

Every task T-1 to T-18 can be built and tested with made-up files. **Not proven until two real statements were read (T-19):** that the heading row and the columns of the society's banks are found without help (AC-2.2); that the reference is where 5.3 looks for it; that UPI IDs are printed whole; the words for cheque and cash (AC-6.5); the `.csv` details of a real bank (encoding, `="…"`, a delimiter in the text); and AC-12.1 and AC-12.2 for real forms of bank texts. The test report must say "made-up lines only" until then. D-10 and D-11 are reviewed again after T-19.

**For the product owner, in plain words:** please download from the internet banking of the society's bank account two statements of about one month each, one as Excel (`.xlsx`) and one as CSV if the bank offers both, and tell us the name of each bank. Before you give them to anyone, open each file and replace by hand: every person's name with an invented name, every account number with other digits (keep the length and the last four `0000`), every UPI ID with an invented one of the same form (`name@bank`), every phone number with other digits, and every reference or UTR number with other digits of the same length. Leave the headings, the dates, the amounts, the order of the columns and words like UPI, NEFT, IMPS, CHQ exactly as the bank printed them, and keep one flat number per line where a resident wrote one. Do not put the files into the repository, a chat or an e-mail to more people than needed; hand them to the developer directly, who uses them only on his computer and deletes them afterwards.

### 11.4 The Manager's proposal: B-129, B-131 and the screens of B-133 as the first task

It fits, as T-0, with two conditions. For it: S-65 is a list with amounts that must work at 390 px, and it shows refusals by a limit; it should be built on the repaired pieces, not copy the fault. The three items touch only screen code and no file of this feature, so they can be reviewed alone. Conditions: own commits named after the items, before T-1; and if F-012.1 is delayed, the Manager may ask for them as a pull request of their own, which the separate commits allow. The move of `com.hsp.report` in the CI lists (the rest of B-133) belongs to T-1, the first task that adds integration tests: the new package goes into the part of CI with the most room, and the lists `it-part-*.txt` are updated in the same commit.

### 11.5 The sample: one copy

Today the sample is in `samples/` of this folder. T-3 **moves** (not copies) `made-up-statement.xlsx` and `made-up-statement.csv` to `packages/shared/test-fixtures/bank-statement/`, where Java and TypeScript tests already share fixtures, and writes the expected result of each line once as `expected.json` beside them (state, flats, signs, ticked, counts). `samples/README.md` stays as the explanation for people and points to that folder; its table is checked by a test that reads the README and compares each row with `expected.json`, so the two cannot drift apart. The unit tests of T-4 and T-5, the upload test of T-7 and the browser test of T-17 read the same files. A test asserts that the two files give the same grid.

### 11.6 New questions (default applied, product owner to review; none approved, none blocks)

| #   | Question                                                                                                      | Default in this design                                                    | Effect of the other answer                                                              |
| --- | ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| Q14 | When many flats owe the same amount, should the amount alone suggest flats?                                   | Only when at most 3 flats owe exactly it (C-9)                            | More "Check" lines with flats picked without a reason                                   |
| Q15 | Are `A302` and `A 302` as good as `A-302`, also for wings named with digits?                                  | Only when a letter meets a digit (C-10)                                   | A wrong sure match from a number such as `1302`                                         |
| Q16 | May HSP treat a remembered **name** as a sure sign?                                                           | No, only a UPI ID is sure (C-7); review after Q12                         | Fewer lines to check, with the risk of one wrong name matching many lines               |
| Q17 | Whose name is "received from" on the receipt?                                                                 | The primary owner; the name from the bank can be taken with a press (C-8) | The receipt shows what the bank printed, right or wrong                                 |
| Q18 | How many file sends in an hour?                                                                               | 60 a person, 240 a society (C-3)                                          | —                                                                                       |
| Q19 | Wording of the gap note                                                                                       | "No lines between … and …" (C-11)                                         | —                                                                                       |
| Q20 | Should the form of F-005 warn when a reference was used with the other of the two modes UPI / Bank transfer?  | Yes (C-14)                                                                | The same reference could be typed twice under two modes without a warning, as today     |

Q21 to Q25 (2027-01-01) are in section 13.10, with the risks R-8 to R-11.

### 11.7 What was checked and what was not

Checked by reading the code at `f392bfe4`: `PaymentService`, `PaymentRules`, `PaymentCreate`, `BillingLock`, `SocietyWaits`, `SpreadsheetReader`, `UploadBytes`, `RequestKeys`, `FlatBillingFacts`, `RolePermissions`, `LimitedRequest` and the limit settings, the proxy definition, the migrations V25, V28, V33, V35 and V42, the CI workflow. Checked by a script: the two sample files hold the same cells; sums and balances. **Not checked:** any timing or memory; how Apache POI behaves with a real bank file; how the mail limit treats 500 messages; `MailBudget`; the phone (not touched); any real statement.

## 12. Test strategy and AC → design mapping (77 of 77)

Levels: **U** = unit test without a server (pure classes), **I** = integration test on PostgreSQL through the address, **W** = web component test, **E** = browser test. Names are proposals.

### 12.1 The test set of US-12

`packages/shared/test-fixtures/bank-statement/match-cases.json`: at least 200 made-up lines, each with a small made-up society, the expected state, flats and signs, written by a person **before** `LineMatcher` exists and reviewed in the pull request of T-5 as its first commit. `LineMatcherSetTest` (U) fails when a line is Matched to another flat than written (AC-12.1) and prints the share of lines with a sure sign that are Matched (AC-12.2, at least 95 % expected). `MatchSetCoverageTest` (U) fails when one of the kinds of AC-12.3 is missing. `NoRealDataTest` (U) searches the fixtures for forms that only real data has: an account number without `X` or `0000`, a UPI handle of a real bank, a mobile number outside the made-up range `555…` (AC-12.4). Property tests: a text without any label, bill number or remembered UPI ID is never Matched; removing a weak sign never turns a line into Matched; the result does not depend on the order of the flats.

### 12.2 Mapping

| AC      | Task(s)        | Endpoint / screen           | Test                                                                                                                         |
| ------- | -------------- | --------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| AC-1.1  | T-2, T-14      | E2; S-66                    | I `BankAccountIT`: name and 4 digits, no field for a full number; W                                                          |
| AC-1.2  | T-2            | E2, E3                      | I: same name in other capitals → 409 on `name`; two at the same moment → one wins                                            |
| AC-1.3  | T-2, T-7       | E3, E4                      | I: delete without statements; with one → 409; switched off → not offered at E5, E7                                           |
| AC-1.4  | T-15           | S-64                        | W: one active account is chosen                                                                                              |
| AC-2.1  | T-7, T-15      | E5; S-64                    | I `StatementPreviewIT`: no row in any table, no payment; answer shows row and columns. Size and row limits at the border     |
| AC-2.2  | T-4            | E5                          | U `StatementLayoutsTest`: 0 to 39 rows above; none found → `CHOOSE_ROW`                                                      |
| AC-2.3  | T-4, T-7, T-15 | E6; S-64                    | I: E6 answers 10 lines for a changed layout; required fields; W: change of a select calls E6                                 |
| AC-2.4  | T-4            | E5, E6                      | U `StatementRowsTest`: Dr/Cr column, `Cr` behind the amount                                                                  |
| AC-2.5  | T-4, T-7       | E5, E7                      | I: second file with the same headings → `REMEMBERED`; other headings → `LAYOUT_CHANGED`                                      |
| AC-2.6  | T-3, T-7       | E5                          | U `StatementFilesTest`, I: `.xls`, PDF, picture, password, empty, 5 MB + 1, 5,001 rows, 41 columns, each with its reason     |
| AC-2.7  | T-4, T-7, T-15 | E5, E7                      | I: other last 4 digits → warning; E7 without the confirmation → 409                                                          |
| AC-3.1  | T-4            | E5                          | U, I: the counts of the sample (16, 13, ₹49,652.50, 1, 2 skipped with reasons)                                               |
| AC-3.2  | T-3            | E5                          | U `MoneyTextTest`: the four forms, 3 decimals, zero, minus, a number cell                                                    |
| AC-3.3  | T-3            | E5                          | U `DayFirstDateTest`: `03/04/2026` is 3 April; the other forms; a date cell                                                  |
| AC-3.4  | T-4            | E5                          | U: a removed row is named, oldest first and newest first                                                                     |
| AC-3.5  | T-3, T-4       | E5                          | U: formula cell → `FORMULA`; the `.csv` forms of 5.2; nothing is worked out (a cell that would give another value)           |
| AC-3.6  | T-4, T-5, T-10 | E7, E22                     | U, I: tomorrow and 366 days ago → Date not allowed, not ticked, refused at recording                                         |
| AC-4.1  | T-7            | E5, E7                      | I `StatementKnownLinesIT`: same file again, overlapping file; two uploads at the same moment                                 |
| AC-4.2  | T-7            | E7                          | I: lines 8 and 9 of the sample are two lines; again → 0 new                                                                  |
| AC-4.3  | T-5, T-6, T-10 | E11, E22                    | U, I: same reference in another mode; several payments adding up                                                             |
| AC-4.4  | T-5            | E11                         | U, I: other amount → Check with both amounts                                                                                 |
| AC-4.5  | T-5            | E11                         | U, I: −3, +3, +4 days; not ticked; with a hand choice (5.4 step 4)                                                           |
| AC-4.6  | T-5            | E11                         | U, I: line 6 after the cheque payment exists                                                                                 |
| AC-4.7  | T-8, T-10      | E11, E22                    | I: a payment typed after the upload changes the state at E11 and stops the line at E22                                       |
| AC-5.1  | T-1, T-5       | E12                         | U: every result is one of seven; the CHECK of the table                                                                      |
| AC-5.2  | T-5            | E12                         | U: sample lines 1, 7, 10; the set                                                                                            |
| AC-5.3  | T-5            | E12                         | U: sample lines 2, 3, 11; at most 3; nothing chosen                                                                          |
| AC-5.4  | T-5            | E12                         | U: sample lines 5, 13                                                                                                        |
| AC-5.5  | T-5            | E12                         | U: `MAINT 302` → Check with A-302 and B-302                                                                                  |
| AC-5.6  | T-5            | E12                         | U `LineTextsTest`: 302 in a reference, phone number, UPI ID, IFSC code, long number                                          |
| AC-5.7  | T-5, T-8       | E12; S-65                   | U, I: the three effects; a different amount keeps Matched; two lines for one flat                                            |
| AC-5.8  | T-8            | E11                         | I: a renamed flat, a new owner, a cancelled bill change open lines; a hand choice stays                                      |
| AC-6.1  | T-8, T-16      | E9, E12; S-65               | I: tabs with counts, Date not allowed under No match, search in the four fields; W                                           |
| AC-6.2  | T-9, T-16      | E14                         | I: one part → ready, "Chosen by"; W                                                                                          |
| AC-6.3  | T-9, T-10      | E14, E22                    | I: 2 and 10 parts, 1 and 11 refused, sum off by a paisa refused, a flat twice refused; each part its own receipt             |
| AC-6.4  | T-9, T-10      | E16, E22                    | I: not ticked without a reference; wrong form refused; the same reference on two lines refused                               |
| AC-6.5  | T-5, T-10, T-16 | E12, E22; S-65             | U, I: cheque and cash lines never ticked, refused at E22 even when sent; W: the form opens filled                            |
| AC-6.6  | T-9            | E17, E18                    | I: each reason, `OTHER` needs a note, bring back matches again                                                               |
| AC-6.7  | T-9            | E12                         | I: choices of one person are read by another after a new login                                                               |
| AC-6.8  | T-9            | E14 to E18                  | I: stale version → 409 for each action                                                                                       |
| AC-7.1  | T-5, T-8, T-16 | E12, E20                    | U, I: the sample gives 3 ticked; hold; a hand choice ticks                                                                   |
| AC-7.2  | T-10, T-16     | E20, E21                    | I: summary; other figures than seen → 409 with the new ones; nothing saved before E21; W: the confirmation                   |
| AC-7.3  | T-10           | E22                         | I `LineRecorderIT`: the payment equals one typed by hand with the same values (ledger, receipt number, audit row, notification request) |
| AC-7.4  | T-10           | E22                         | I: one flat deleted, one reference used meanwhile → the others recorded, reasons stored, counts right                        |
| AC-7.5  | T-10           | E21, E22                    | I `RecordOnceIT`: two runs of two people on the same lines at the same moment, the same key twice, a step repeated → one payment a part |
| AC-7.6  | T-10, T-18     | E22                         | I `RecordLockIT`: while 500 lines are recorded another person saves 50 payments and a bill change; none waits 3 s, none is refused |
| AC-7.7  | T-8, T-16      | E19; payment page           | I, W: receipt link on the line, origin on the payment; a Committee member and a resident get nothing                         |
| AC-7.8  | T-10           | E22                         | I: a fault thrown after the payment and before the commit → no payment, line open; after the commit → both there; no payment without a part (a query over both tables) |
| AC-8.1  | T-11           | E22, E24                    | I: recorded for one flat with a UPI ID → remembered, also after a hand choice; a name → remembered as weak (C-7)             |
| AC-8.2  | T-5, T-11      | E11                         | U, I: the January line of the worked example is Matched by the remembered UPI ID                                             |
| AC-8.3  | T-11           | E11                         | U, I: two flats, a split → weak for all                                                                                      |
| AC-8.4  | T-6, T-11      | E11                         | I: a tenant ends after the last use → weak; recorded again → sure                                                            |
| AC-8.5  | T-11, T-14     | E24, E25; S-67              | I: list, search, delete → not used; W                                                                                        |
| AC-8.6  | T-11           | reversal of F-005           | I: reversed as a mistake → forgotten for that flat only                                                                      |
| AC-8.7  | T-12           | job                         | I: 24 months and one day; a deleted flat                                                                                     |
| AC-9.1  | T-11           | reversal of F-005           | I: line Check again with the receipt; recorded for another flat with a new key                                               |
| AC-9.2  | T-11           | reversal of F-005           | I: stays Recorded, marked, not ticked                                                                                        |
| AC-9.3  | T-11           | reversal of F-005           | I: one part of three open, the amount to place is that part                                                                  |
| AC-9.4  | T-10           | –                           | Build rule: `statement` calls only `record` of `PaymentService`; no address changes a payment                                |
| AC-10.1 | T-8, T-14      | E8; S-63                    | I: every figure, newest first, 20 a page, the filter                                                                         |
| AC-10.2 | T-8            | E8                          | U `StatementGapsTest`, I: a gap, touching periods, overlapping periods                                                       |
| AC-10.3 | T-9            | E10                         | I: deleted with its lines and their texts emptied; with a recorded line → 409; the same file can be uploaded again           |
| AC-10.4 | T-8, T-14      | E13; menu                   | I, W                                                                                                                         |
| AC-11.1 | T-1 and every API task | E1 to E25           | I `StatementSecurityIT`: each address with each role and without a login; ids of another society → 404                       |
| AC-11.2 | T-7            | E7                          | I: after a save no file in the storage and no table; no money out, no balance in any column                                  |
| AC-11.3 | T-12           | job                         | I: 12 months and one day → the three texts NULL; the same file is still known; AC-4.3 still works                            |
| AC-11.4 | T-10, T-16     | resident addresses          | I: the answers of my payments, receipt PDF and notification of a statement payment hold no bank text and no UPI ID           |
| AC-11.5 | T-12           | –                           | I `StatementLogIT`: the log of an upload, a refused file, a match and a run holds no value of the sample                     |
| AC-11.6 | T-12           | –                           | I: one audit row per action with counts only                                                                                 |
| AC-11.7 | T-3, T-16      | S-65                        | U, W, E: `=1+1` and `<script>` as text in the list and the dialogs                                                           |
| AC-11.8 | T-1, T-7, T-18 | E5, E7                      | I: the 61st send in an hour is 429, refused files count; a second read waits and is then 429; T-18 measures the heap         |
| AC-11.9 | T-13, T-17     | all screens                 | The key tests of the three languages; E at 390 px and 1280 px                                                                |
| AC-12.1 | T-5 (T-19)     | –                           | 12.1; "made-up lines only" until T-19                                                                                        |
| AC-12.2 | T-5 (T-19)     | –                           | 12.1                                                                                                                         |
| AC-12.3 | T-5            | –                           | 12.1                                                                                                                         |
| AC-12.4 | T-3, T-5       | –                           | 12.1 `NoRealDataTest`                                                                                                        |
| AC-12.5 | T-18           | E7, E22                     | I `StatementSpeedIT` on CI: 5,000 rows and 2,000 flats saved and matched within 30 s; 500 payments within 120 s              |

**[13.9] From 2027-01-01:** AC-4.3 to AC-4.7, AC-6.2, AC-6.6, AC-8.4, AC-9.1 and the edge case E-8 are also tested as section 13.9 says, and T-6a is one more task for AC-4.3 to AC-4.6, AC-5.2, AC-5.3 and AC-12.1. The count stays 77 of 77.

Also to cover: every business rule BR-1 to BR-12 (BR-8: a line dated before the due date is on time; BR-12: no account for unknown money), the edge cases E-1 to E-15 as lines of the test set or integration tests, and the worked example of 4.1 of the requirements as the browser test of T-17.

## 13. Answers of 2027-01-01 (architect): F-1, F-2, F-5, the deviations and the test set

Asked by the developer after part 1 (`03-dev-notes.md` sections 4 and 6). This section goes before sections 5.3 to 5.5 wherever they differ; the places are marked **[13.n]** there. Everything here is designed, not built.

**What was run for it:** one throwaway test put 23 made-up bank texts through `LineMatcher` and `LineTexts` at commit `2fee913c` and was deleted again. Where this section says "(run)", the answer of the code as it is today was seen there. Nothing else was run; no real statement was seen (Q12).

**The line that decides every answer:** where HSP cannot know, it asks. A missed payment without a question and a payment counted twice are both worse than one more line under "Check". With one named exception (13.3) no answer below turns a line that was "Check" into "Matched" or "Already recorded". The four choices of the product owner are untouched: a remembered UPI ID is sure and a name a hint, "received from" is the main owner, the amount hints for at most 3 flats, every payment sends the usual message.

### 13.1 Words

| Word                 | Meaning                                                                                                                          |
| -------------------- | -------------------------------------------------------------------------------------------------------------------------------- |
| Payment **by hand**  | A live payment that came from no statement line (no `statement_line_part` points to it)                                          |
| Payment from a line  | A live payment that HSP recorded from a statement line                                                                           |
| **Near**             | Received within 3 days before or after the date of the line (the number of AC-4.5)                                               |
| **Twin**             | Another live line of the same bank account, not set aside, that has the same reference (the typed one first, else the read one)   |
| Same statement       | The same upload (`statement_id`): two rows of one file                                                                           |

### 13.2 F-1: a "reference" that is not unique (A-1)

**What is wrong today (run).** Step 1 trusts every reference. Three made-up examples, each "Already recorded" today although the money is new:

| Bank text, reference column                                                                                   | In the books                                                                    | Why the reference repeats                                                |
| ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| `NEFT 55500001234501 SUNIL A-101`, no column, ₹3,500.00 on 10-Dec                                             | last month's payment of this payer, recorded from a line, same "reference"      | It is the payer's account number, the first long word of the text        |
| `UPI/CR/…/x@bank/B-101`, column `TRANSFER FROM 55500004897`, ₹777.00                                          | a payment of **another** payer of the same day, recorded from a line            | The bank writes the same words into its reference column for many rows   |
| two rows of one file with the same reference and amount, the first one recorded                               | the payment of the first row                                                    | Two payments of one payer on one day, or the same row twice in the file  |

So the fault is not limited to a reference found in the text: a reference column can repeat as well. And once such a reference is in the books (because HSP itself recorded the first line with it), every later line with it and the same amount is hidden.

**Alternatives.**

| Option                                                                                                | The same "reference" next month | Two equal payments within 3 days | A real reference, typed by hand with another date | Judged                                                                                                         |
| ----------------------------------------------------------------------------------------------------- | ------------------------------- | -------------------------------- | -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| A. As built (AC-4.3 as written)                                                                       | hidden                          | hidden                           | hidden, which is right                             | Not safe                                                                                                       |
| B. The developer's proposal: found only in the text and more than 3 days away → Check                 | asked                           | **hidden**                       | hidden for a column, asked for the text            | Closes one hole of three; a column that repeats stays open; the date alone cannot tell two payments of one day |
| C. A reference never hides a line, it always asks                                                     | asked                           | asked                            | asked, every time                                  | Safe, but every payment typed before asks, also the hundreds of the first upload of old months                 |
| D. A person confirms every reference that was found in the text                                       | asked                           | asked                            | as A                                               | Much typing, and nothing for a column that repeats                                                             |
| **E. Chosen: one payment stands for one line, and a payment by hand must be near**                    | asked                           | asked                            | hidden when near, asked beyond 3 days              | Safe in all three; asks only where two lines or two dates disagree                                             |

**Decision A-1. Step 1 of section 5.4 is replaced by this table.** R is the reference of the line, the typed one first. The first row that fits gives the answer.

| #   | Check                                                                                                                                                                     | Result                                                                                       |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| 1a  | The line has no twin, no live payment with R came from another line, and the live payments **by hand** with R that are **near** add up to the amount                      | **Already recorded** (`SAME_REFERENCE`) (AC-4.3)                                             |
| 1b  | The kind of the line is `CHEQUE` and a live cheque payment has one of its cheque numbers and the same amount, received from 100 days before to 3 days after the line (13.5) | **Already recorded** (`CHEQUE_NUMBER`) (AC-4.6)                                              |
| 1c  | The date is in the future or more than 365 days before today                                                                                                              | **Date not allowed** (AC-3.6)                                                                |
| 1d  | The line has a twin, or a live payment with R came from another line                                                                                                      | **Check** (`REFERENCE_ON_OTHER_LINE`), not ticked                                            |
| 1e  | The live payments by hand with R add up to the amount, but those that are near do not                                                                                     | **Check** (`REFERENCE_OTHER_DATE`), not ticked                                               |
| 1f  | There are other live payments by hand with R                                                                                                                              | **Check** (`REFERENCE_OTHER_AMOUNT`), not ticked (AC-4.4)                                    |
| 1g  | A live cheque payment has one of the cheque numbers and the same amount, but the line is no cheque line or the days of 1b do not fit                                      | **Check** (`CHEQUE_NUMBER`), not ticked                                                      |

A line of 1d to 1g keeps the flats that steps 2 and 3 find, as suggestions with their reasons. The payment shown (`known`) is the one closest in date, then the lowest receipt number; for 1d also the twin (date and row), which may have no payment yet.

**Why this is safe.** A payment that HSP recorded from a line stands for that line and for no other: a second line with its reference is either the same row again (the bank changed its text, the layout changed, a file put together by hand) or new money with a reference that repeats. HSP cannot know which, so it asks, and the Treasurer sees both lines and the receipt. A payment typed by hand carries a reference that a person read from the payer's proof; it hides one line when amount and day fit. **What the date costs:** a payment typed by hand with a date more than 3 days away from the bank date is asked once ("Same reference and amount as receipt … of …"), and one press sets it aside (13.4). **What is still not asked:** a payment typed by hand **with** a repeating reference, and a second equal payment of the same payer within 3 days of it. It needs a person who typed the repeating value as the reference; it is named here so that nobody calls the rule complete.

**Edge case E-8 changes with it.** A line whose text the bank changed in a later file is no longer "Already recorded" by itself when its first form was recorded from a line: it is "Check" with the first line and its receipt shown. This asks more often than the requirements say (note N-17 there). A statement that was uploaded twice by mistake is deleted as a whole (AC-10.3), not line by line.

**Two small things with it.** (1) The preview (E5) warns with `REFERENCE_REPEATS` and a count when lines of the file share a reference, so that the Treasurer can choose another reference column, or none, before anything is saved. (2) A reference cell that a spreadsheet wrote as `6.337E+11` is "none" (today it is read as the reference `6337E11`, the same for many rows (run)).

### 13.3 F-2: two real equal payments in one file (A-2)

**Decision A-2. Step 4 of section 5.4 does not look at a payment that came from another line of the same statement.** It still looks at every payment by hand and at every payment from a line of **another** statement.

This is the one place where this section asks less. It is right because two rows of one file are two entries in the books of the bank: the first being recorded says nothing about the second. Lines 8 and 9 of the sample are then recorded in one run, as the worked example of 5.4 always meant.

**Why not the developer's wider form** ("another line of the same bank account"):

| Case                                                                                                   | With "same bank account"                                                                                      | With "same statement" (chosen)                                                     |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| The same file again, overlapping periods                                                               | No new line (`line_key`, D-4), so no difference                                                               | The same                                                                           |
| Overlapping periods after the reference column of the layout was changed                               | The old rows are new lines with other references; step 4 is their only guard and would be off: **counted twice** | Asked: the payment came from a line of another statement                           |
| The bank changed the text of an old line (E-8), the line has no reference                              | Matched again without a hint; only the missing reference stops it                                             | Asked                                                                              |
| The key of the server changed (R-6)                                                                    | As the row above, for every old line without a reference                                                      | Asked                                                                              |
| A payment from the other line was reversed                                                             | Not live, never looked at                                                                                     | The same                                                                           |
| A line was recorded, its payment reversed as a mistake, the statement deleted and uploaded again       | New lines, no live payment                                                                                    | The same                                                                           |
| Two equal payments on the last day of one statement and the first day of the next                      | Both matched                                                                                                  | The second is asked once; a hand choice records it                                 |

**Known limit, unchanged by this answer:** two equal rows **without** a reference in one file are two lines (AC-4.2). If a person put two downloads with the same days into one file, both can be recorded after a reference was typed for each. The balance warning of AC-3.4 is the guard for that; with references 1d asks.

### 13.4 A choice by hand, "Already recorded" is not final, and the way out of a question (A-3 to A-5)

**Decision A-3. A choice by hand answers every question HSP had at that moment.** This replaces the row "The Treasurer chose the flat" of step 3 and the last sentence of step 4. With a choice, 1a and 1b still win. A result of 1d to 1g or of step 4 is shown as a hint and the line stays ready. It goes back to "Check" only when a payment that causes one of them was recorded **after** the choice and did not come from another line of the same statement. Today a chosen line with `REFERENCE_OTHER_AMOUNT` stays "Check" for ever (read in `LineMatcherTest.theReferenceGoesBeforeAChoice`, which asserts it), which contradicts AC-6.2 and would leave a payer whose "reference" repeats with no way to be recorded.

**Decision A-4. "Already recorded" is worked out again like an open line,** at E11 and before a run (D-7). And when a payment by hand is reversed (either kind), every line that it hid is "Check" at once with `RECEIPT_REVERSED`, in the transaction of the reversal, so that the number in the menu goes up without anybody opening an old statement. Today such a line stays under "Done" and points to a reversed receipt: money that is in the bank and in no flat's account, without a question. For this a line keeps the payment it points to in a column of its own (`known_payment_id`, 13.8). The listener only changes state and hint with one update; the matching itself runs at the next E11.

**Decision A-5. One more reason to set a line aside: `ALREADY_RECORDED` ("Already recorded").** A line with a hint gets the press "It is this receipt", which is E17 with that reason. Without it the only honest way out of "Maybe already recorded" is "Other" with a typed note. Setting a line aside, or bringing it back, matches its twins again in the same transaction: a twin that was set aside no longer makes the other line "Check".

**Recording (5.5, step 6)** calls the same `LineMatcher.match` for the one line with the facts of that moment: payments with its reference and its cheque numbers, payments of its flats near its date, its twins. Anything but "Matched and ticked" is saved and the line fails: `ALREADY_RECORDED` for 1a and 1b, `REFERENCE_USED` for 1d to 1f, `MAYBE_RECORDED` for 1g and step 4. There is no second copy of the rule in `LineRecorder`.

### 13.5 F-5: the cheque check (A-6)

**A safe default exists, so nothing waits for the product owner.** It only asks more often and never records more:

- "Already recorded" by a cheque number needs three things: the line is a cheque line, number and amount are equal, and the cheque payment was received from 100 days before to 3 days after the date of the line. A cheque is paid in within three months of its date and clears some days later; 100 days covers that.
- Number and amount equal, but the payment is older, or later, or the line is not a cheque line: "Check" with the receipt ("Cheque number and amount as receipt … of …"), row 1g. Run: today a line `UPI MAINT A-101 004512` is hidden by a cheque payment of the year before.
- The bank of the cheque is not compared: the statement does not print it.

A cheque line is never recorded from the statement (AC-6.5), so "Check" cannot count money twice by itself; a person opens the form with the hint in front of him. What changes for the product owner is only the wording of AC-4.6 (note N-18 in the requirements) and the number of days, which is question Q22.

**Not decided here, left as it is:** a post-dated cheque that was typed months before it clears is asked, not hidden. That is the safe side.

### 13.6 The twelve deviations of `03-dev-notes.md` section 4

| #   | Verdict                    | Remark                                                                                                                                                                                                                                                       |
| --- | -------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | Accepted                   | A typed "received from" is the name of a payer (AC-11.3). The payment and its receipt keep their name                                                                                                                                                        |
| 2   | Accepted                   | `0.00` in the column that does not apply is how banks write a row of money out. AC-3.2 is read so                                                                                                                                                            |
| 3   | Accepted                   | A number of 16 and more digits has lost its end in the spreadsheet. Extended by 13.2: a cell in the form `6.337E+11` is "none" as well                                                                                                                       |
| 4   | Accepted                   | Seven new actions and the existing `REQUEST_LIMIT_REACHED` are the eight of section 8                                                                                                                                                                        |
| 5   | Accepted                   | T-7 takes `BankAccountService.lockKey(accountId)` for the save                                                                                                                                                                                               |
| 6   | Accepted, not enough alone | A cell of zeros is "none". Every other value that repeats is caught by 1d                                                                                                                                                                                    |
| 7   | Accepted, not enough alone | A mobile number is only one kind of number that repeats; A-1 is the general answer. The rule of 5.3 for the first long word stays, with these two exceptions                                                                                                 |
| 8   | Accepted and extended      | By X-3 and X-4 of 13.7                                                                                                                                                                                                                                       |
| 9   | Accepted, with a correction of the note | **This one does not go to the safe side:** it keeps a label (`C-5 DEC 2026` is Matched) that the design would have lost. It is right, because a letter with `-` or `/` in front of the number is how a label is written and not how a date is written. The sentence "6 to 10 only ask more" in the notes is wrong for 9 |
| 10  | Accepted                   | The last part of a bill number is no cheque number                                                                                                                                                                                                           |
| 11  | Accepted                   | Packages `reading` and `matching`; the word file is `statement/statement-words.json`. Where sections 5.1 to 5.3 say `statement-headings.json` or put these classes directly into `com.hsp.statement`, the built names count                                  |
| 12  | Accepted, with two additions | (a) **The same day counts as "after":** an owner or tenant who started or ended on the day the payer was last used makes the payer a hint (X-6; today it is sure). (b) "Last used" is the **bank date of the recorded line**, the latest one, never the day of recording: otherwise a statement of old months uploaded after a tenant left would make his UPI ID sure again (T-11) |

### 13.7 The test set, read by someone who did not write the matcher

All 263 cases of `match-cases.json` were read against BR-4 to BR-6, US-4 and this section, group by group. The file is not changed by this stage; the developer changes it in the first commit of T-6a.

| Group (cases)                                            | Read | Verdict                                                                                                                                       |
| -------------------------------------------------------- | ---- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| Flat labels in the forms of D-8 (1 to 55)                | 55   | 54 agreed. **24 is wrong** (X-4). Missing kinds: X-1, X-2, X-3                                                                                |
| Almost a label (56 to 84)                                | 29   | Agreed. 68 (`A-101/102`) suggests A-101, A-102, B-101: right by the rule, it asks                                                             |
| Flat number without the wing (85 to 108)                 | 24   | Agreed                                                                                                                                        |
| Digits that are a part of something else (109 to 136)    | 28   | Agreed. Missing: a reference cell in the form `6.337E+11`                                                                                     |
| Bill numbers (137 to 158)                                | 22   | Agreed                                                                                                                                        |
| The amount and the name are never sure (159 to 180)      | 22   | Agreed                                                                                                                                        |
| The amount never takes a sure sign away (181 to 186)     | 6    | Agreed                                                                                                                                        |
| Two flats (187 to 196)                                   | 10   | Agreed. Missing: two flats of one wing written with one wing letter (X-3)                                                                     |
| Remembered payers (197 to 211)                           | 15   | 14 agreed. **207 changes** (X-6)                                                                                                              |
| Already in the books (212 to 231)                        | 20   | **212, 213, 214 and 217 change** (A-1: the payment by hand is 4 or 5 days away). No case has a payment that came from a line, a twin, a choice by hand or an old cheque: the holes of F-1, F-2 and F-5 could not show |
| Dates that are not allowed (232 to 236)                  | 5    | **236 changes**                                                                                                                               |
| Two equal lines on one day (237, 238)                    | 2    | Agreed; what F-2 is about needs a payment from the other line                                                                                 |
| Cheque, cash, interest, gateway, other (239 to 253)      | 15   | Agreed                                                                                                                                        |
| Reference in the text (254 to 258)                       | 5    | **256 changes** (A-1)                                                                                                                         |
| Labels beside a date (259 to 263)                        | 5    | Agreed; see deviation 9                                                                                                                       |

**Lines that are wrongly "Matched" or "Already recorded" today and are in no case (all run):**

| #   | Made-up text                                                                        | Today                   | Why it is wrong                                                                                               | Rule from now on                                                                                                                                                                                                                                    |
| --- | ----------------------------------------------------------------------------------- | ----------------------- | ------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| X-1 | `NEFT CR … SUNIL B 302 MAINT`                                                       | Matched B-302           | `B` is the initial of the payer, who may live in A-302                                                        | The form with a space (`B 302`) of a wing of **one letter** is a sure sign only when in front of the letter stands nothing, a sign other than a space, something that was removed, or a word of the new list `beforeLabel` of the word file (`FLAT`, `FLT`, `NO`, `WING`, `BLOCK`, `BLDG`, `TOWER`, `ROOM`, `UNIT`, `MAINT`, `MAINTENANCE`, `FOR`, `OF`, `TRANSFER`, `PAYMENT`, `DUES`, `RENT`, `NEFT`, `IMPS`, `RTGS`, `UPI`, `CR`, the months). Otherwise the number counts as a flat number without its wing |
| X-2 | `TRF FROM A/C 101`, `BY TRANSFER A/C 1204`, `S B A/C 5 INT`                         | Matched C-101, C-1204, C-5 | `A/C` means account                                                                                        | The short forms with a slash in the new list `shortForms` (`A/C`, `S/B`, `C/A`, `C/O`, `S/O`, `D/O`, `W/O`) are removed in step 3 of 5.3, before labels are looked for                                                                              |
| X-3 | `A-101 & 102`, `A-101,102`, `A101 AND 102`, `A-101 + 102`                           | Matched A-101           | The money is for two flats; the whole amount would go to the first. (The notes, section 5, call this allowed) | A label that is followed by `&`, `+`, `,` or the word `AND` and then the number of a live flat is no sure sign. Check with the flat of the label (`FLAT_LABEL`) and the flats of that number (`FLAT_NUMBER`). A number that no live flat has changes nothing |
| X-4 | `A-101-B MAINT` (case 24), `A-101/B`                                                | Matched A-101           | It may name flat `101-B` or `101B`, perhaps a deleted one (E-10); deviation 8 says so for digits              | A label with `-` or `/` and **one letter alone** behind it is no sure sign; the number counts as a flat number without its wing. A longer word behind it (`A-101/MAINTENANCE`, `B-201-MAINT`) changes nothing                                       |
| X-5 | reference column `6.337E+11`                                                        | reference `6337E11`     | The same for many rows                                                                                        | "None", as deviation 3                                                                                                                                                                                                                              |
| X-6 | a remembered UPI ID last used on the day a tenant ended (case 207)                  | Matched                 | AC-8.4: he may pay for another flat now                                                                       | A hint (`REMEMBERED_OLD`)                                                                                                                                                                                                                           |
| –   | `NEFT 55500001234501 SUNIL A-101`; `TRANSFER FROM 55500004897` in the column        | Already recorded        | 13.2                                                                                                          | 1d                                                                                                                                                                                                                                                  |
| –   | `UPI MAINT A-101 004512` beside an old cheque 004512 of the same amount             | Already recorded        | 13.5                                                                                                          | 1g                                                                                                                                                                                                                                                  |

**Looked at and left as it is, so that it is known:** `PAID ON 1-12` in a society whose wings are digits is Matched to flat 1-12 (run); it is the label exactly as HSP writes it, and a day written `1/12` is already no label (deviation 8). The reason is shown on the line. Case 217: a payment by hand on A-102 hides a line whose text names B-101 when reference, amount and day fit; the money is counted once, the flat was a person's choice.

**Expected answers that change (first commit of T-6a, before any code):**

| Case                                   | From                                   | To                                                                                                                            |
| -------------------------------------- | -------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 24 `A-101-B MAINT`                     | Matched A-101                          | Check: A-101, B-101, C-101, each `FLAT_NUMBER`                                                                                |
| 207 `same.day@bank`                    | Matched C-101                          | Check: C-101 `REMEMBERED_OLD`                                                                                                 |
| 212 (label A-102, payment 5 days away) | Already recorded                       | Check: A-102 `FLAT_LABEL`; known `REFERENCE_OTHER_DATE`, receipt `R/2026-27/000031`                                           |
| 213, 256                               | Already recorded                       | Check without a flat; known `REFERENCE_OTHER_DATE`, `R/2026-27/000031`                                                        |
| 214 (two payments, 4 days away)        | Already recorded                       | Check without a flat; known `REFERENCE_OTHER_DATE`, `R/2026-27/000032`                                                        |
| 217 (label B-101)                      | Already recorded                       | Check: B-101 `FLAT_LABEL`; known `REFERENCE_OTHER_DATE`, `R/2026-27/000031`                                                   |
| 236 (366 days old)                     | Already recorded                       | Date not allowed, nothing known (the payment is a year away from the line)                                                    |

No other of the 263 answers changes: 215 and 216 stay `REFERENCE_OTHER_AMOUNT`, 218, 219 and 231 stay "Already recorded" (8 and 3 days), and no existing text has an initial in front of a label, `A/C`, or a joined second number. `expected.json` of the sample does not change.

**New cases (same commit; at least these 34).** They need facts the file cannot say today; `MatchSet` gets optional fields: for a payment `fromLine` (`SAME_STATEMENT`, `OTHER_STATEMENT`) and `recordedAt`; for a case `twins` (a list of `{statement, setAside, receipt?}`), `chosen` (flats with amounts) and `chosenAt`. A new made-up society keeps the 263 old answers apart from the new payments. Numbers follow the rules of `NoRealDataTest`. Each new group gets a kind that `MatchSetCoverageTest` demands.

| Group                           | Cases and expected answer                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| ------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A reference that repeats (8)    | The first two rows of the table in 13.2 → Check, the flat of the label, `REFERENCE_ON_OTHER_LINE` with the receipt. The first again with another amount → the same (1d goes before 1f). A twin without a payment → Check, `REFERENCE_ON_OTHER_LINE` without a receipt. A twin that is set aside → Matched. A payment from a line of another bank account with R → Check. The column `6.337E+11` and `6.33700000913E+11` → reference none, Matched by the label                                                   |
| By hand and the date (5)        | Same reference and amount, 3 days before and 3 days after → Already recorded. 4 days → Check `REFERENCE_OTHER_DATE`. Two payments by hand of the same day that add up, near → Already recorded. One near and one far that add up only together → Check `REFERENCE_OTHER_DATE`                                                                                                                                                                                                                                    |
| A choice by hand (6)            | Chosen, then: a twin's payment from before the choice → ready with the hint. `REFERENCE_OTHER_AMOUNT` from before the choice → ready with the hint. A payment with R from a line of another statement recorded after the choice → Check. The same from a line of the same statement → ready. A payment by hand, near, same amount and R, recorded after the choice → Already recorded. A payment by hand for the chosen flat, near, same amount, another reference, recorded after the choice → Check `SAME_FLAT_AMOUNT_NEAR` |
| Two rows of one file (3)        | A payment of the same flat, amount and day from a line of the same statement → Matched, nothing known. The same from a line of another statement → Check `SAME_FLAT_AMOUNT_NEAR`. The same by hand → Check (as case 223)                                                                                                                                                                                                                                                                                        |
| Cheques (6)                     | Cheque line, payment 100 days before → Already recorded; 101 days → Check `CHEQUE_NUMBER`; 3 days after → Already recorded; 4 days after → Check; more than a year before → Check. A line that is no cheque line (`UPI MAINT <label> <number>`) with a payment 9 days before → Check with the flat of the label, `CHEQUE_NUMBER`                                                                                                                                                                                  |
| Labels (6 and more)             | X-1: `… SUNIL B 302 MAINT` → Check, the flats numbered 302 as `FLAT_NUMBER`; `… MEENA JOSHI FLAT A 302`, `A 302 MAINT` at the start and `…/x@bank/A 302` → Matched. X-2: the three texts → Check by `FLAT_NUMBER`. X-3: the four texts → Check; `A-101 & 999` → Matched A-101. X-4: `A-101/B` → Check. `PAID ON 1-12` with digit wings → Matched 1-12, kept as a known limit                                                                                                                                       |

The unit tests that say the old rule are changed with the rule and named in the notes: `LineMatcherTest.theReferenceGoesBeforeAChoice` (second half) and `aPaymentNearAChoice`.

### 13.8 What changes in the contract, the data and the facts

| Where                         | Change                                                                                                                                                                                                                                                                                                                       |
| ----------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `why` of `known` (4.3)        | New: `REFERENCE_ON_OTHER_LINE`, `REFERENCE_OTHER_DATE`. `CHEQUE_NUMBER` can now stand on a "Check" line as well                                                                                                                                                                                                              |
| `Line.known` (4.3)            | `{why, paymentId?, receiptNumber?, flatLabel?, amount?, receivedOn?, otherLine {lineId, statementId, date, rowNumber}?}`; `otherLine` only for a twin. No bank text in it                                                                                                                                                     |
| E17                           | Reason `ALREADY_RECORDED`, without a note                                                                                                                                                                                                                                                                                    |
| E5, `warnings`                | `REFERENCE_REPEATS` with `count`                                                                                                                                                                                                                                                                                             |
| `RecordRun`, failure reasons  | No new code (13.4)                                                                                                                                                                                                                                                                                                           |
| Database                      | **`V44__statement_known_payment.sql`** (or the next free number; V43 is not edited): `statement_line.known_payment_id uuid NULL` with the composite foreign key to `payment`, an index on (`society_id`, `known_payment_id`) where it is not null, and an index on (`society_id`, `reference_typed`) where it is not null. No new table, no new grant |
| `MatchFacts`, `MatchLine`     | A payment knows the line and the statement it came from (`KnownPayment.lineId` exists; the statement is new). A line knows its statement. New: the twins of a reference (line, statement, date, row, payment). The rule stays one pure function (D-7, ADR-020 point 6)                                                       |
| `MatchResult.Known`           | `paymentId` may be empty, `lineId` of the twin is new                                                                                                                                                                                                                                                                        |
| Word file                     | Lists `beforeLabel` and `shortForms`                                                                                                                                                                                                                                                                                         |
| ADR-020                       | **Not changed.** Its eight points hold: the rule is still pure, a line is still known by its keyed hash, money still goes through `PaymentService` one line at a time                                                                                                                                                        |

Texts (English final; Hindi and Marathi are drafts, as in 7.1):

| Key                               | English                                                                                                                                                              | Hindi (draft)                                                                                                                                                       | Marathi (draft)                                                                                                                                             |
| --------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `known.REFERENCE_ON_OTHER_LINE`   | The same reference stands on another line ({{date}}, row {{row}}). Two payments, or the same row twice?                                                              | यही संदर्भ संख्या एक और पंक्ति ({{date}}, पंक्ति {{row}}) पर भी है। दो भुगतान हैं, या एक ही पंक्ति दो बार?                                                            | हाच संदर्भ क्रमांक आणखी एका ओळीवर ({{date}}, ओळ {{row}}) आहे. दोन भरणे आहेत, की तीच ओळ दोनदा?                                                               |
| `known.REFERENCE_OTHER_DATE`      | Same reference and amount as receipt {{receipt}} of {{date}}. Maybe already recorded.                                                                                | संदर्भ संख्या और राशि {{date}} की रसीद {{receipt}} जैसी है। शायद पहले से दर्ज।                                                                                       | संदर्भ क्रमांक आणि रक्कम {{date}} च्या पावती {{receipt}} सारखी आहे. कदाचित आधीच नोंदवलेले.                                                                   |
| `known.CHEQUE_NUMBER`             | Cheque number and amount as receipt {{receipt}} of {{date}}. Maybe already recorded.                                                                                 | चेक नंबर और राशि {{date}} की रसीद {{receipt}} जैसी है। शायद पहले से दर्ज।                                                                                            | चेक क्रमांक आणि रक्कम {{date}} च्या पावती {{receipt}} सारखी आहे. कदाचित आधीच नोंदवलेले.                                                                      |
| `known.itIsThis`                  | It is this receipt                                                                                                                                                   | यही रसीद है                                                                                                                                                         | हीच पावती आहे                                                                                                                                               |
| `setAside.ALREADY_RECORDED`       | Already recorded                                                                                                                                                     | पहले से दर्ज                                                                                                                                                        | आधीच नोंदवलेले                                                                                                                                              |
| `warning.REFERENCE_REPEATS`       | {{count}} lines share their reference with another line. HSP will ask about each of them. If the reference column is not the right one, choose another one or none.  | {{count}} पंक्तियों की संदर्भ संख्या किसी और पंक्ति जैसी है। HSP हर एक के बारे में पूछेगा। अगर संदर्भ का कॉलम सही नहीं है, तो दूसरा कॉलम चुनें या कोई नहीं।           | {{count}} ओळींचा संदर्भ क्रमांक दुसऱ्या ओळीसारखा आहे. HSP प्रत्येकाबद्दल विचारेल. संदर्भाचा स्तंभ योग्य नसेल तर दुसरा स्तंभ निवडा किंवा कोणताही नको.           |

### 13.9 Where each change is built

| Task             | What is added to it                                                                                                                                                                                                                                                                                                                                                                                 | Tests that must exist                                                                                                                                                                                                                                                     |
| ---------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **T-6a** (new, first task of part 2) | Two commits, pushed together so that GitHub never runs on the first alone. (1) `match-cases.json` and `MatchSet`: the 8 changed answers and the new cases of 13.7, nothing else. (2) The rule: A-1, A-2, A-3, 1b and 1g of A-6, X-1 to X-6 in `LineMatcher`, `LineTexts`, `FlatWords`, `MatchFacts`, `MatchLine`, `MatchResult` and the word file                               | U: `LineMatcherSetTest` green with every old and new case; no line Matched to another flat than written; the changed tests of `LineMatcherTest`; property: adding a payment or a twin to the facts never turns a line into "Matched"                                       |
| T-7              | V44. The save takes `BankAccountService.lockKey` (deviation 5). `REFERENCE_REPEATS` in the preview                                                                                                                                                                                                                                                                                                  | I: two rows with one reference in a file → the warning with its count, both lines "Check" after the save; the same file after the reference column was changed and an overlapping period → the old rows are new lines and are asked when their first form was recorded    |
| T-8              | `MatchFactsLoader` gives the statement of a payment's line and the twins (one question per 1,000 references, through the existing index on `reference` and the new one). "Already recorded" lines are matched again at E11. `known_payment_id` is written with every result. `known.otherLine` in E12                                                                                               | I: a payment by hand is reversed and typed again for another flat → the line is open in between and "Already recorded" after; a twin appears with a later upload → both lines "Check"                                                                                     |
| T-9              | Reason `ALREADY_RECORDED`; twins matched again after set aside and bring back                                                                                                                                                                                                                                                                                                                       | I: one twin set aside → the other is Matched again; brought back → both "Check"                                                                                                                                                                                           |
| T-10             | Step 6 calls the rule (13.4); reasons as there                                                                                                                                                                                                                                                                                                                                                      | I: lines 8 and 9 of the sample, each with its typed reference, are two payments after **one** run. Two chosen twins of one statement → two payments. A payment by hand typed during the run for a chosen line → that line fails with `MAYBE_RECORDED`, the others go on    |
| T-11             | `PaymentReversedListener` also for a payment by hand (A-4), one update, never a throw for "no line". "Last used" is the bank date (deviation 12 b)                                                                                                                                                                                                                                                  | I: a reversal of a payment by hand raises E13 at once. A line of October recorded in December leaves a payer "old" when the tenant ended in November                                                                                                                      |
| T-13             | The six texts of 13.8 in three languages                                                                                                                                                                                                                                                                                                                                                            | The key tests                                                                                                                                                                                                                                                             |
| T-15             | The warning on S-64, beside the column choice                                                                                                                                                                                                                                                                                                                                                       | W                                                                                                                                                                                                                                                                         |
| T-16             | The hints on S-65 with the other line and the receipt; the press "It is this receipt"                                                                                                                                                                                                                                                                                                               | W; the hint never shows a bank text of the other line                                                                                                                                                                                                                     |
| T-17             | The browser test types two references for lines 8 and 9 and records all ready lines in one run                                                                                                                                                                                                                                                                                                      | E                                                                                                                                                                                                                                                                         |
| T-19             | With the real statements: does the reference column repeat, is the reference in the text where 5.3 looks, which words mark a cheque line, F-3                                                                                                                                                                                                                                                       | Made-up lines of what was found                                                                                                                                                                                                                                           |

T-12, T-14 and T-18 do not change. About 3 days more: T-6a 2, and half a day each in T-8 and T-11.

### 13.10 Questions and risks that are new

Defaults applied, product owner to review; **none blocks and none needs his decision before part 2**, because each only asks the Treasurer more often.

| #   | Question                                                                                                                  | Default in this section                                                                       | Effect of the other answer                                                                                      |
| --- | ------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| Q21 | When does the same reference hide a line as "Already recorded"?                                                           | Only against a payment typed by hand, within 3 days, with no second line of that reference (A-1) | As AC-4.3 was written: fewer questions, and a bank whose "reference" repeats hides real payments without a word |
| Q22 | How old may a cheque payment be to hide a cheque line?                                                                    | Received from 100 days before to 3 days after the line (A-6)                                  | Without a limit an old cheque with the same number and amount hides a new one                                   |
| Q23 | May the Treasurer close a question with "Already recorded"?                                                               | Yes, a sixth reason to set a line aside (A-5)                                                 | He types "Other" and a note each time                                                                           |
| Q24 | `B 302` behind a name, `A/C 101`, `A-101 & 102`, `A-101-B`                                                                | Ask (X-1 to X-4)                                                                              | More lines are matched by themselves, some of them to the wrong flat                                            |
| Q25 | An owner or tenant changed on the very day a remembered payer last paid                                                   | The payer is a hint until he is confirmed again (X-6)                                         | Sure, also for a tenant who left that day                                                                       |

| #    | Risk                                                                                                                                                                                       | What is done                                                                                                                                       |
| ---- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| R-8  | A reference that HSP read from the text may be a number of the payer (an account number). It becomes the reference of the payment and is shown wherever a payment shows its reference       | Not solved without real statements. T-19 looks at it; the security tester checks what a resident sees of such a reference (AC-11.4)                |
| R-9  | With a bank whose reference repeats on every row, every line is "Check" until the Treasurer changes the reference column                                                                    | The warning of the preview says so before the save. Safe, but slow for him; Q12 shows how real it is                                               |
| R-10 | Changing the reference column of a layout makes the rows of an overlapping period new lines                                                                                                 | They are asked by step 4 or 1d when their first form was recorded; "0 lines were already known" on the preview is the sign. README (T-18)           |
| R-11 | This section was checked by reading and one small run, not by the 34 new cases                                                                                                              | T-6a writes the cases first; a case that the rule of this section cannot meet is reported to the architect, not bent                               |

## 14. Answers of 2027-01-01 (architect), second round: the deviations 13 to 25, the points of T-6a, F-6, F-7 and F-8

Asked by the developer after part 2a (`03-dev-notes.md` sections 13 and 14). This section goes before sections 4, 5.3 to 5.5 and 13 wherever they differ; the places are marked **[14.n]** there. Everything here is designed, not built.

**What was run for it:** nothing. The code was read at commit `15a5d8c4` (`LineMatcher`, `FlatWords`, `LineTexts`, the word file, `LineRecorder`, `RecordRunService`, `StatementLineService`, `StatementMatchService`, `PaymentReversedListener`, `RememberedPayers`, `LineChanges`, `BillingLock` and its callers, the receipt and the message of a payment). Where this section says "(read)", the answer of the code is what the code says when it is read, not what a test showed. No real statement was seen (Q12).

**The line that decides every answer** is the one of section 13: where HSP cannot know, it asks; a wrong flat is worse than one question more. The four choices of the product owner are untouched.

**Changes the screens must know** carry the mark **[screen]**. They are collected in 14.7.

### 14.1 The deviations 13 to 25

| #   | Verdict | Checked against | What the Treasurer notices |
| --- | ------- | --------------- | -------------------------- |
| 13  | Accepted | V44 extends the CHECK, V43 is not edited | Nothing |
| 14  | Accepted | The same key with another file or other figures is another press and is checked like a new one; the same key with the same content is the same answer | Nothing |
| 15  | Accepted | `rows: [{cells: [...]}]` is the contract of E6 from now on (4.2 is read so). The build rule of B-051 stays whole | Nothing **[screen]** |
| 16  | Accepted | `openAmount`, and the other line in `known` | After one payment of a split was reversed he sees the open part, not the whole line |
| 17  | **Accepted, with two texts (14.2)** | The receipt, the payment as a resident reads it, the message | See 14.2 **[screen]** |
| 18  | Accepted, and extended by A-10 (14.6) | | He is told in words that a colleague recorded or took over lines **[screen]** |
| 19  | **Accepted** | Two people at once, a run left behind (14.3) | See 14.3 **[screen]** |
| 20  | **Accepted**, with A-10 (14.6) | A changed line (14.3) | A line that he or a colleague changes during a run is not recorded by that run **[screen]** |
| 21  | Accepted, with one measurement (R-12) | The order is: billing lock, then the lock of the lines, then a line row; nobody takes the billing lock while holding one of the other two. A reversal waits for the lock of the lines while it holds the billing lock, so a long matching makes every payment of the society wait | Nothing, unless R-12 shows a long wait. **[15.3]** The order is changed by A-11: the lock of the lines comes before the billing lock |
| 22  | **Accepted** | Two payments by hand with one reference add up to a line and the line stores only the nearest: without the reference the reversal of the other one would leave the line hidden. A line that is opened without need is "Already recorded" again at the next matching when another payment still hides it. The money cannot be counted twice by it: the reversed payment is no longer live | A line under "Done" comes back under "Check" with "Receipt … was reversed", and the number in the menu goes up |
| 23  | **Accepted; stricter than AC-9.1 on purpose** (note N-25 in the requirements) | A choice by hand ends it; "forget my choice" (E15) makes it ask again; a payment typed by hand for the right flat (same reference, near) makes it "Already recorded". HSP's own answer is what was wrong before, so it must not tick the line again | After "Entered by mistake" the line shows the old flat only as a suggestion, and he chooses **[screen]** |
| 24  | Accepted | A deleted flat takes HSP's answer and the choice back; the next matching looks again | The line is "No match" or "Check" again and says that the flat is gone |
| 25  | Accepted | The digits that were found are not stored, so no text may promise them | The warning names only the account he chose (new words in 14.7) **[screen]** |

### 14.2 Deviation 17: "received from" of a split

**What the resident of each flat sees (read).** The receipt (PDF) and the payment in his account print "Received from" and the reference. The message of a recorded payment holds the amount, the flat and the receipt number; no name and no reference.

| Case | Receipt of flat 1 | Receipt of flat 2 | Verdict |
| ---- | ----------------- | ----------------- | ------- |
| Nobody typed a name, both flats have a main owner | its own main owner | its own main owner | Right: the choice of the product owner (D-11) holds for each flat, and no family reads the name of another |
| One flat has no main owner | – | – | The line is not ticked and asks for a name before the run (`StatementMatchService.apply` (read)); it does not fail in the run by surprise |
| The Treasurer typed a name, or took the name of the bank text with one press | that name | **the same name** | Accepted: one bank line has one payer, and a person decided to print his name. But the Treasurer must know it before he types (below) |

**Two texts beside the field, when the line is a split [screen]:** with the source `OWNER` the field shows "Each receipt carries the main owner of its own flat." in the place of one name (`receivedFrom` of the line is the owner of the first flat and must not be shown as if it stood on every receipt). As soon as a name is typed or taken from the bank text: "This name is printed on the receipt of every flat of this line." No change of the server. Whether a name per flat is wanted is question Q28; the default is what is built.

### 14.3 Deviations 19 and 20: two people, a run left behind, a changed line

| Case | What happens (read in the code; the tests of `03-dev-notes.md` section 12 name the proof) | Verdict |
| ---- | ------------------------------------------------------------------------------------------ | ------- |
| Two people confirm the same statement | The first run raises the version of its lines. If the second person saw his figures before that, they no longer fit: 409 `STATEMENT_SELECTION_CHANGED` with the new figures, and he confirms again. His run then takes over the lines that still wait in the first one | Right. He confirmed exactly what his run records |
| A run takes a line over while the other run is recording it | The recorder holds the row; the take-over fails on the version and reads again: the line is recorded and no longer ready. The other way round the recorder reads the row under its lock, finds the line in another run and leaves it | One payment. The row lock and the version are the guard, not the lock of the lines |
| The first person goes on pressing | His steps find nothing that waits; his run ends with `otherLines` | Right |
| A run was left behind (browser closed) | Its lines stay ready; the next run of anybody takes them over. The old run can still be moved on by the person who started it, also days later | Accepted: each line is judged again under the lock at that moment (still ticked, the rule with the payments of that moment, the flats live), and a line that was changed meanwhile has left the run. "Received from" is the main owner of the moment of recording |
| A person changes a line that waits in a run (E14 to E18) | The line leaves the run in the same transaction. If the recorder has the row at that moment, the change waits, then fails on the version he saw (409) | Right: only what was confirmed is recorded |
| A matching changes state or flat of a waiting line | The line leaves the run. A changed hint alone does not; the recorder asks the rule again anyway | Right |
| A reversal opens a line that waits in a run | The line is "Check", the recorder finds it not ticked and fails it with `CHANGED_MEANWHILE` | Right |

No second payment and no payment that nobody confirmed was found by reading. **Not accepted as it is:** a line that left a run counts under "failed" without a reason and appears in no result of a step; that is A-10 in 14.6.

### 14.4 The points of T-6a

**(a) A doubtful label beside a sure sign for another flat keeps the line "Check": accepted.** `… RAO B 302` from a UPI ID remembered for A-302 may be Mr Rao with the initial B, or Mr Rao paying for B-302 this time. HSP cannot know. Cost: a payer whose initial is the letter of another wing is asked every month until he writes his flat in another way (Q26).

**(b) A number added to a label asks, also in a chain: accepted.** It is X-3.

**(c) The same risk of a wrong flat exists in two of the four forms, and in a third one the whole amount goes to one of two flats.** All four are "Matched" today (read), and none is in the test set.

| #   | Made-up text | Today (read) | Why it is wrong | Rule from now on |
| --- | ------------ | ------------ | --------------- | ---------------- |
| Y-1 | `TRF FROM A/C101`, `BY TRANSFER S/B302` | Matched C-101, B-302 | The same as X-2: `A/C` is an account and `S/B` a savings account; the bank only left the space out. A short form was removed only when a space or a sign followed | A short form of the list `shortForms` also counts when a **digit** stands directly behind it. The short form is removed, the number stays and counts as a flat number without its wing. And a label in the form with a space (`B 302`) directly behind a removed short form is doubtful as in X-1 (`A/C B 302`, `S/O B 302`): a short form announces an account or a person, not a flat. A label written with `-` or `/`, or glued, of its own stays sure (`A/C 55 C-101`, `C/O A-101`) |
| Y-2 | `… RAO M. B 302 MAINT`, `SUNIL M.B 302`, `TRF A.C 101` | Matched B-302, B-302, C-101 | The same as X-1: a dot is how an initial is written (`M. B. PATIL`), and X-1 took every sign other than a space as "no initial" | A dot in front of the letter is no such sign. The word in front of the dot is looked at as if the dot were a space: `M. B 302`, `M.B 302`, `SUNIL. B 302`, `A.C 101` are doubtful; `FLAT NO. B 302` and `MAINT. B 302` stay sure, because `NO` and `MAINT` are on the list `beforeLabel` |
| Y-3 | `101 & A-102`, `101, A-102`, `101 AND A-102`, `101 + A-102` | Matched A-102 | The mirror of X-3: the money is for two flats and the whole amount would go to the second | A label that stands behind the number of a live flat and `&`, `+`, `,` or the word `AND` is no sure sign. The number must stand alone: it is not the number of another label (`B-102, B-102` and `C-12, B-101` are two labels) and was not removed by 5.3. Check with the flat of the label (`FLAT_LABEL`) and the flats of that number (`FLAT_NUMBER`). A number that no live flat has changes nothing |
| Y-4 | `C-102 & 101` in a society with A-101, B-101 and C-101 | Check: A-101, B-101, C-101; the flat of the label is cut off (read) | Four flats are named and three are shown in the order of their labels | Among the suggestions a flat with a sure sign comes before a flat with weak signs only; then the order of today |
| –   | `A-101 102` | Matched A-101 | Not changed, **a known limit**: nothing in the text says "and", and a bare number behind a label is more often a month, a year or a part of an amount than a second flat. The flat of the label is right in any case. One case pins the answer; T-19 looks at real texts | – |

`A/C-101`, `A/C:101` and `A/C NO 101` are already numbers only (read), and `RAO M B 302` without dots is already asked (read). **Known limit, unchanged:** an initial glued to a label without a space (`M.B302`, `SUNIL M B302`) is Matched; who writes `B302` in one word means a flat.

**Expected answers, first commit of T-12a, before any code.** Same rules as in 13.7: numbers and names follow `NoRealDataTest`, each new group gets a kind that `MatchSetCoverageTest` demands, and the society of the new cases of 13.7 is used. At least these 20:

| Group | Cases and expected answer |
| ----- | ------------------------- |
| Y-1 (6) | `TRF FROM A/C101` → the answer of the existing case `TRF FROM A/C 101`. `BY TRANSFER A/C1204` → the answer of `BY TRANSFER A/C 1204`. `BY TRANSFER S/B302 MAINT` → Check, the flats numbered 302 as `FLAT_NUMBER` (with the other weak signs that the made-up society gives, here and below). `NEFT A/C B 302` → the same. `TRF A/C 55 C-101` → Matched C-101. `MAINT C/O A-101` → Matched A-101 |
| Y-2 (5) | `NEFT CR RAO M. B 302 MAINT`, `SUNIL M.B 302` → Check, the flats numbered 302 as `FLAT_NUMBER`. `TRF A.C 101` → Check, the flats numbered 101. `FLAT NO. B 302` and `MAINT. B 302` → Matched B-302 |
| Y-3 (6) | The four texts → Check: A-102 `FLAT_LABEL`, the flats numbered 101 `FLAT_NUMBER`. `999 & A-102` → Matched A-102. `B-102, B-102 NOV AND DEC` (an existing case) keeps its answer |
| Y-4 (1) | `C-102 & 101` → Check; C-102 is the first of the three suggestions |
| Known limits (2) | `A-101 102` → Matched A-101. `SUNIL M B302` → Matched B-302 |

No existing answer of the 307 should change. If one does, it is named in the first commit and in the notes; if the rule of this section cannot meet a case, it goes back to the architect and is not bent. The property test of T-6a still holds.

### 14.5 F-6: a bill change during a record run (A-7)

**What is wrong.** AC-7.6 says that another person can still save "a payment or a bill change" while 500 lines are recorded. A run holds the billing lock for most of the time of each line and frees it between two lines. Payments, reversals, waivers, charges and opening balances wait up to 3 seconds and get it after one line. Cancelling a bill, a month or a charge, the billing settings and the charge heads (heads, rates, selected flats) do not wait (F-004 D-2, ADR-013 point 3): they are refused whenever the lock is held in the moment of the press, and a run does not know that somebody was refused, so it does not pause for him. During a run of a minute the Treasurer may have to press several times.

**Alternatives.**

| Option | AC-7.6 | Risk for F-004, which is Done | Judged |
| ------ | ------ | ----------------------------- | ------ |
| A. Leave it | Not met for bill changes | None | A fault that a person sees, in a feature that is not signed off |
| B. The developer's proposal: all four kinds wait, also a manual bill run | Met | A second press on "Generate bills" would wait and then start after the first run, instead of being refused; what it answers then is another code, and a failed run might be stored for a double click | Too wide |
| **C. Chosen: changes wait, runs do not** | Met | Below | |
| D. The run frees the lock longer or more often | Not met: whoever does not wait cannot say that he is there | None | Slower for everybody and no cure |

**Decision A-7.** `BillCancelService.cancel`, `cancelMonth` and `cancelCharge`, `BillingSettingsService.save` and `ChargeHeadService` (every change that enters through `enter`) take the lock with `BillingLock.acquireWaiting()`: up to 3 seconds, then 409 `BILLING_BUSY`, as payments do. `BillRunService.generate` (a manual run) still refuses at once, and the automatic run still skips: a run is long, a second one must never queue behind the first, and "Billing is busy" is the true answer for it. AC-7.6 is read so: a bill change is a cancellation or a change of the billing set-up (note N-24 in the requirements).

**This changes a decision of F-004 (D-2), of ADR-013 point 3 and of its remarks of F-005 and F-006** ("set-up, runs and cancellations still refuse at once"; "cancelling a charge refuses at once"). ADR-013 carries a remark of 2027-01-01 with this decision; `ARCHITECTURE.md` (concurrency) is changed with it. No contract changes: the same code, the same status, the same screens.

**Risk for F-004 and F-006, named so that the tester and the Manager can look:**

| Risk | Why it is small |
| ---- | --------------- |
| An answer that came at once now comes up to 3 seconds later while a long holder (a bill run of 2,000 flats) has the lock | The same answer; payments have waited so since F-005 |
| A waiting request holds a connection and one of the three waiting places of the society (B-120); a fourth request, also a payment, is refused at once | Bounded by B-120 exactly as today; a bill change is rare |
| The request acts on what is there after the wait | Each of them checks a version, a month typed again or a count typed again under the lock, as before. A second press on "Cancel" finds the bill cancelled or the version old and says so |
| Tests of F-004 and F-006 that say "refused at once" | They change with the rule and are named in the notes; none is weakened. Where a test holds the lock longer than 3 seconds the answer is still `BILLING_BUSY` |
| Two servers | A waiting request on another server gets the lock after five lines at most (5.5), well inside 3 seconds |

### 14.6 F-8, F-7 and a line that leaves a run (A-8 to A-10)

**F-8, decision A-8: one faulty line is marked and skipped, and the step stops there. Built in this feature,** because the screen of part 2b would otherwise be built around an error that repeats for ever.

- A fault of the server at one line (not a rule, not `BILLING_BUSY`, not a refusal of the caller) has rolled its transaction back. In a second short transaction without the billing lock, exactly like the one for a refusal of F-005, the line is marked `FAILED` with the new reason `SERVER_FAULT`, but only when it still waits in this run. A line whose commit went through is recorded and is not touched; its result says what the row says.
- **The step ends at that line** with `stopped: LINE_FAULT` (the second value of `stopped`; the name follows the error codes) and the results so far. The screen does not go on by itself; "Continue" takes the next line. **[screen]**
- Why stop: a fault of everything (the database is away) must not mark 500 lines one after the other. It costs one line for each press, and when the mark itself cannot be written the answer is the error of today and nothing has changed.
- The line stays "Matched" and ready, with the reason on it. The next run tries it again; "not now" or a payment by hand ends it.
- One ERROR in the log with the run, the line id and the fault, never a text of the line (AC-11.5).

**F-7, decision A-9: when the texts of the line are gone, every remembered payer of that flat is forgotten. Built in this feature,** because what is left otherwise is a UPI ID that stays a sure sign for a flat after the payment that taught it was called a mistake, and that puts the next payment on the wrong flat without a question. Which payer it was cannot be known any more, and storing his key on the line beyond the 12 months is what AC-11.3 forbids. The others of the flat are learnt again with their next recorded line. One audit row with the flat and the count, no payer text. (Q29.)

**A line that leaves a run, decision A-10.** `RecordRun` gets `changedLines`: the lines of the run that left it because a person or the matching changed them while they waited. `failedLines` no longer counts them; every failed line then has a reason. Both figures are counted from the lines as they are now, like the others. **[screen]**

### 14.7 What changes in the contract, and the texts

| Where | Change |
| ----- | ------ |
| E6 (4.2) | `rows: [{cells: [...]}]` (deviation 15, built) |
| `RecordRun` (4.4) | `otherLines` (deviation 18, built); **new:** `changedLines` (A-10); `stopped` may be `LINE_FAULT` (A-8) |
| Failure reasons (4.4) | **New:** `SERVER_FAULT`, the eleventh |
| `Line` (4.3) | `openAmount` (built). `receivedFrom` of a split with the source `OWNER` is the owner of the first flat and is not shown as a name (14.2) |
| `warnings` of E5 | `ACCOUNT_DIGITS_DIFFER` carries no digits that were found |
| Billing (F-004, F-006) | No contract change; `BILLING_BUSY` comes after up to 3 seconds for the changes of A-7 |
| Database | Nothing. No migration in this section |
| ADR | ADR-013: remark of 2027-01-01. ADR-020 is not changed |

Texts (English final; Hindi and Marathi are drafts, as in 7.1). `warning.ACCOUNT_DIGITS` replaces the text of 7.1.

| Key | English | Hindi (draft) | Marathi (draft) |
| --- | ------- | ------------- | --------------- |
| `warning.ACCOUNT_DIGITS` | The file seems to be of another account, not of the one ending in {{expected}}. | यह फ़ाइल किसी और खाते की लगती है, {{expected}} पर समाप्त होने वाले खाते की नहीं। | ही फाइल दुसऱ्या खात्याची दिसते, {{expected}} ने संपणाऱ्या खात्याची नाही. |
| `receivedFrom.splitOwners` | Each receipt carries the main owner of its own flat. | हर रसीद पर उसी फ्लैट के मुख्य मालिक का नाम रहेगा। | प्रत्येक पावतीवर त्याच फ्लॅटच्या मुख्य मालकाचे नाव असेल. |
| `receivedFrom.splitTyped` | This name is printed on the receipt of every flat of this line. | यह नाम इस पंक्ति के हर फ्लैट की रसीद पर छपेगा। | हे नाव या ओळीतील प्रत्येक फ्लॅटच्या पावतीवर छापले जाईल. |
| `failure.SERVER_FAULT` | HSP could not record this line. Nothing was recorded for it. Try again; if it fails again, record the payment by hand. | HSP यह पंक्ति दर्ज नहीं कर सका। इसके लिए कुछ भी दर्ज नहीं हुआ। फिर कोशिश करें; फिर भी न हो तो भुगतान हाथ से दर्ज करें। | HSP ही ओळ नोंदवू शकले नाही. तिच्यासाठी काहीही नोंदवले गेले नाही. पुन्हा प्रयत्न करा; पुन्हा न झाल्यास भरणा हाताने नोंदवा. |
| `run.stopped.LINE_FAULT` | Stopped at a line that could not be recorded. The other lines are untouched. Press "Continue" to go on. | एक पंक्ति दर्ज नहीं हो सकी, इसलिए काम रुका है। बाकी पंक्तियाँ जैसी थीं वैसी हैं। आगे बढ़ने के लिए "जारी रखें" दबाएँ। | एक ओळ नोंदवता आली नाही, म्हणून काम थांबले आहे. बाकीच्या ओळी जशाच्या तशा आहेत. पुढे जाण्यासाठी "सुरू ठेवा" दाबा. |
| `run.changedLines` | {{count}} lines were changed during the run and were not recorded. Look at them and record again. | {{count}} पंक्तियाँ इस दौरान बदली गईं और दर्ज नहीं हुईं। उन्हें देखें और फिर दर्ज करें। | {{count}} ओळी या दरम्यान बदलल्या गेल्या आणि नोंदवल्या गेल्या नाहीत. त्या पाहा आणि पुन्हा नोंदवा. |

### 14.8 Tasks, built first in part 2b

In this order, before T-13; one commit each (T-12a two, pushed together so that GitHub never runs on the first alone).

| Task | What | Satisfies | Tests that must exist |
| ---- | ---- | --------- | --------------------- |
| **T-12a** | Commit 1: the new cases of 14.4 in `match-cases.json`, nothing else. Commit 2: Y-1 to Y-4 in `LineTexts`, `FlatWords`, `LineMatcher` | AC-5.2, AC-5.3, AC-12.1, BR-4 | U: `LineMatcherSetTest` green with every old and new case; no line Matched to another flat than written; the property test of T-6a |
| **T-12b** | A-7: `acquireWaiting()` in the five places of 14.5; the comment of `BillingLock`; the registry row | AC-7.6 | I: `RecordLockIT`, during the run of 500 lines: one bill cancelled, the settings saved, one charge head changed, each at the first press and in less than 3 seconds. I: with the lock held for longer, each of them answers `BILLING_BUSY` after about 3 seconds and has changed nothing; a manual run answers at once. `SocietyWaitsIT`: the fourth waiting request is refused at once, also when it is a bill change. The tests of F-004 and F-006 that change are named in the notes |
| **T-12c** | A-8: `SERVER_FAULT`, `LINE_FAULT` in `RecordRunService` and `LineRecorder` | AC-7.4, AC-7.5, AC-7.8 | I: a fault at one of 12 lines → the step ends there, the line is failed with the reason, it has no payment, the next step records the rest. A fault after the commit → the line is recorded and not marked. The mark cannot be written → the error of today, nothing changed. `booksAreRight()` after each. `StatementLogIT`: the log entry holds no text of the line |
| **T-12d** | A-9 in `RememberedPayers` and `PaymentReversedListener` | AC-8.6 | I: a line recorded, its texts removed by the clean-up, the receipt reversed as a mistake → no payer of that flat is left, the payers of other flats are; the next line of that UPI ID is not Matched by it. With the texts still there nothing changes |
| **T-12e** | A-10: `changedLines` | AC-7.4 | I: a line changed by a colleague during a run is counted there and not under failed; a line taken over by another run stays under `otherLines` |
| T-13 | **[+ 14.7]** The six texts, the two new fields and the two new values in the client and in zod | AC-11.9 | The key tests |
| T-16 | **[+ 14.2, 14.6]** The two texts of a split beside "received from"; the run screen with `changedLines`, `otherLines` and `LINE_FAULT` with "Continue" | US-6, US-7 | W: a split with the source `OWNER` shows no single name; `LINE_FAULT` does not ask again by itself |
| T-18 | **[+ R-12]** Measured: matching the largest statement (5,000 lines, 2,000 flats) while a receipt is reversed and payments are saved | AC-7.6 | The reversal and the payments answer within 3 seconds, none is refused. **[15.4]** Read so since A-11: the payments inside 3 seconds and none refused; the reversal is not refused and answers when the matching has ended |

About 3 days more: T-12a 1, T-12b 1, T-12c half, T-12d and T-12e a quarter each. The mapping of the 77 criteria (12.2) is unchanged; AC-7.6, AC-7.4, AC-8.6 and AC-5.2 are tested additionally as above. T-14, T-15, T-17 and T-19 do not change.

### 14.9 Questions and risks that are new

Defaults applied, product owner to review; **none blocks and none needs his decision before part 2b.** Q26, Q27 and Q29 only ask the Treasurer more often.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q26 | A remembered UPI ID says one flat, and the text holds a letter and a number that may be another flat or the payer's initial (`RAO B 302`) | Ask (14.4 a) | Matched to the remembered flat; wrong when he pays for the other flat this time |
| Q27 | `A/C101`, `M. B 302`, `101 & A-102` | Ask (Y-1 to Y-3) | More lines are matched by themselves, some of them to the wrong flat |
| Q28 | One bank line is divided over two flats and the Treasurer types who paid: on which receipts does the name stand? **Recommended: as built** | On the receipt of every flat of the line, and the screen says so before he types. Without a typed name each receipt carries its own main owner | A name for each flat: more typing, a change of contract and data, about 2 days |
| Q29 | A receipt is reversed as a mistake more than 12 months after the upload | Every remembered payer of that flat is forgotten (A-9) | Nothing is forgotten; a wrong payer stays a sure sign until somebody deletes it in the list |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-12 | A reversal holds the billing lock while it waits for the lock of the lines (deviation 21). A matching of a very large statement could make payments wait longer than 3 seconds | T-18 measures it. Above 2 seconds for the matching it is a finding for the architect; the cure would be a matching in steps of 500 lines. **[15.2]** Measured, finding F-9; closed by A-11, not by steps |
| R-13 | A-7 changes the behaviour of F-004 and F-006, which are Done | The risks are listed in 14.5; their tests run in the same CI; the Manager is told in the handoff note; the phase-end run covers billing again |
| R-14 | This section was checked by reading the code, not by a run; the 20 new cases do not exist yet | T-12a writes the cases first. A case that the rule cannot meet is reported, not bent |
| R-15 | With A-8 a line whose fault repeats fails in every run | The reason stands on the line; "not now" or a payment by hand ends it. The fault is in the log with the line id |

## 15. Answers of 2027-01-02 (architect), third round: F-9, deviation 34, the deviations 26 to 44 and the shared change of `summaries`

Asked by the developer after part 2b (`03-dev-notes.md` sections 19, 25 and 26). This section goes before sections 5.1, 7, 14.1 (row 21) and 14.9 (R-12) wherever they differ; the places are marked **[15.n]** there. Everything here is designed, not built.

**What was run for it:** nothing. The code was read at commit `663aef5c`: `StatementMatchService`, `LineChanges`, `PaymentReversedListener`, `LineRecorder`, `RecordRunService`, `StatementUploadService`, `StatementLineService`, `MatchFactsLoader`, `MatchFacts`, `LineMatcher` (the twins), `BillingLock`, `AdvisoryLock`, `SocietyWaits`, `PaymentService.reverse`, `StatementSpeedIT`, `ResidentAccessService.summaries` with `MemberRepository`, the cheque link (`lineParts.ts`, the page of S-29, `linkFilters`), `RecordPanel`, the texts, and the log settings of the proxy. Where this section says "(read)", the answer is what the code says when it is read, not what a test showed. The developer's measurements were seen; no figure of them is repeated here.

**The line that decides every answer** is the one of sections 13 and 14: money is counted once, and money that is in the bank and not in the books is asked for. A change that makes a wait shorter must not touch either.

### 15.1 F-9: the cause, as read

Three locks are involved: the **billing lock** of the society (tried every 100 ms, given up after 3 seconds with `BILLING_BUSY`), the **lock of the lines** of the society (`LineChanges`, waited for without an end) and the row of one line.

| Who | Takes, in this order | Holds it for |
| --- | -------------------- | ------------ |
| Matching a statement (E11, before a run), a change of a line, starting a run, deleting a statement | lock of the lines, then rows | one transaction: the whole matching of the statement |
| Saving a statement (E7) | lock of the account (tried once), lock of the lines, then rows | one transaction: the known lines, all new lines, their matching. Longer than a matching alone |
| Recording one line (`LineRecorder`) | billing lock, then the row of the line. **Never the lock of the lines** | one line |
| A payment by hand | billing lock | one payment |
| **Reversing a receipt** | billing lock, the payment, the ledger, then in `PaymentReversedListener` **the lock of the lines** | the billing lock is held all the time it waits for the lines |

**The cause is the last row, not the length of the matching alone.** The matching holds the lock of the lines for as long as it works, which is seconds for the largest statement in the largest society. A reversal that comes in then has already taken the billing lock and now waits for the lines. Every payment of the society waits behind it for the billing lock and gives up after 3 seconds. So a wait that belongs to the statements becomes a wait of the whole billing. Without a reversal at that moment nobody waits: the matching never touches the billing lock. Saving the largest file holds the lock of the lines longer still and has the same effect; `StatementSpeedIT` does not try that place.

**Why the reversal takes the lock of the lines at all.** A matching that still saw the payment as live writes "Already recorded" on a line when it ends. A reversal that looked for the lines of its payment before that moment would find none, and the line would stay hidden although its money is no longer in the books. The lock makes the matching end first. This guard must stay exactly as strong as it is.

**What does not depend on the lock of the lines:** that a line becomes a payment once. That is the billing lock, the row of the line, its version, and the rule asked again under the lock with the payments of that moment (5.5).

### 15.2 F-9: the alternatives and the decision (A-11)

| Option | Payments beside a matching | What it changes | Danger for "counted once" and "opened again" | Judged |
| ------ | -------------------------- | --------------- | -------------------------------------------- | ------ |
| A. Leave it, backlog | Refused once in the case of 15.1 | Nothing | None | Possible under ADR-008: one press again, nothing lost, and it needs the largest statement, a reversal and a payment in the same seconds. But it is a refusal that exists only because of this feature (AC-7.6 says "because of this feature he never waits longer"), and the cure below is small |
| B. Matching in steps of 500 lines (named with R-12) | Wait for one step at most | The matching is no longer one transaction; for the same effect saving a file must be cut too: the statement and its lines first, their matching afterwards | "Counted once" is untouched. "Opened again" holds for each step. New states that do not exist today: a statement whose lines are partly matched, and a saved statement whose matching failed. The whole feature would be tested again | Not now. It makes the wait shorter but leaves its cause, and how short depends on the speed of the server. Kept as a backlog item (15.4) |
| **C. Chosen: the reversal takes the lock of the lines first, before the billing lock** | **Never wait because of a matching or a saving**, whatever its length | One new first step in `PaymentService.reverse`; no transaction is cut, no rule of the matching changes | None found: the reversal holds the lock of the lines from an earlier moment than today, so everything it protected is still protected (15.3). The order of two locks changes; the cases are gone through in 15.3 | |
| D. The reversal does not wait for the lines and opens them later | Never wait | A second transaction after the reversal | A fault between the two leaves a line hidden: exactly the loss the lock prevents | Refused |
| E. The matching checks at its end whether a receipt was reversed meanwhile and starts again | Never wait | A new counter in the database, a migration | A new guard beside a proven one | Too much for the effect |

**Decision A-11.** Whoever needs both locks takes **the lock of the lines first, then the billing lock**. Only a reversal needs both. While it waits for the lines it holds nothing that a payment needs. The matching, the saving of a file and the recording of a line stay as they are.

**Likelihood and weight, for the record.** Before the change: the largest statement HSP allows, in a society near the largest HSP allows, is matched or saved; a receipt is reversed in those seconds; a payment is pressed in those seconds too. The developer measured that a statement of 1,000 lines in the same society refuses nobody. Most societies never come near it. Effect: one press is answered "Billing is busy", nothing is saved twice or lost, the next press works. Under ADR-008 that is Minor and would not block a sign-off. It is repaired all the same, because the repair is smaller and safer than carrying the exception in `StatementSpeedIT`.

### 15.3 F-9: the change in full

**What is built (task T-20).**

1. `PaymentService.reverse` publishes a new event of `com.hsp.billing.event` as its **first statement, before `BillingLock.acquireWaiting()`**: "a reversal starts" (proposed name `PaymentReversalStarts`; it carries nothing, because nothing is read yet). Billing still knows nothing of statements.
2. `com.hsp.statement` listens and takes the lock of the lines with `LineChanges.lock(societyId)`: the same call as a matching, so a waiting reversal takes one of the few waiting places of the society (B-120). When three requests of the society already wait, the reversal is refused at once with the answer of that limit and has changed nothing.
3. The listener of `PaymentReversed` keeps its call for the lock of the lines. The lock is held by then, so the call costs nothing; it stays as a second guard for a reversal that some later code starts in another way.
4. The sentences that name the order are corrected: the comments of `LineChanges`, `PaymentService` and `PaymentReversed`, the registry rows of `LineChanges` and `BillingLock`. ADR-013 and `ARCHITECTURE.md` carry the remark of 2027-01-02 already.
5. `StatementSpeedIT` loses its exception (15.9).

**The order of the locks after the change.**

| Who | Order |
| --- | ----- |
| Matching, change of a line, start of a run, delete, saving a file | (lock of the account,) lock of the lines, rows |
| Recording one line | billing lock, row of the line |
| Payment by hand, waiver, charge, opening balance, bill change, bill run | billing lock |
| Reversal | **lock of the lines, billing lock**, payment, ledger, rows of lines |

Rule for all code: **nobody asks for the lock of the lines while he holds the billing lock** (the second call of point 3 is not asking: the lock is his). The sentence of 14.1, row 21 ("billing lock, then the lock of the lines") is replaced by this one.

**Can two requests wait for each other for ever? No (read).** A cycle needs somebody who holds the billing lock and waits for something that a holder of the lock of the lines has. The holders of the billing lock wait for nothing of the statements, except the recorder, which waits for the row of its one line; a row of a line is held only for the moment of a commit or by the recorder itself. And nobody waits for the billing lock without an end: it is tried for 3 seconds and then given up, and giving up ends the transaction and frees the lock of the lines with it.

**The cases.**

| Case | What happens | Why it is right |
| ---- | ------------ | --------------- |
| A matching or a saving runs, a receipt is reversed, payments are pressed | The reversal waits for the lines and holds nothing else. The payments take the billing lock at once. When the matching has ended the reversal takes the billing lock and does its work | The effect of F-9 is gone, for the matching and for the saving, at every size |
| The matching saw the payment as live and hides a line behind it | It commits before the reversal gets the lock of the lines. Everything the reversal reads comes after that, so it finds the line and opens it | The guard of today, unchanged: the reversal holds the lock from an earlier moment, never from a later one |
| A matching starts after the reversal has the lock | It waits until the reversal has committed and reads the payment as reversed | As today |
| The billing lock is held when the reversal has the lines (a record run, a bill run) | The reversal tries for 3 seconds while it holds the lock of the lines. A record run frees the billing lock after each line, so the reversal gets it. Behind a bill run it answers `BILLING_BUSY`, has changed nothing, and the lock of the lines is free again | Statement screens of colleagues can wait up to those 3 seconds. Nobody is refused by it unless three already wait |
| A record run records lines while a receipt is reversed | The recorder never takes the lock of the lines. Reversal and recorder take the billing lock one after the other, as today | Unchanged |
| The reversed receipt came from a line of that run | As today: the part is reversed, the line is open again, and the run fails it with "changed meanwhile" when it still waits (14.3) | Unchanged |
| Two reversals at once | Both wait for the lines one after the other, each in a waiting place | Before, the second waited for the billing lock; the answers are the same |
| A reversal that is refused (wrong version, already reversed, no right any more) | It ends; both locks are free | Unchanged. The right is still checked again under both locks |
| A payment typed by hand during a matching | Unchanged: nothing of the statements is touched. A line that it makes "Already recorded" is found at the next matching and always under the lock when the line is recorded | As today |

**What does not arise, because the matching stays one transaction:** a matching that stops between two steps, a reversal or a payment between two steps, and a repeated reference whose lines fall into different steps. For the day somebody builds option B, what was read: the answer for a line depends on its own row, the books and the stored facts of the other lines with its reference (date, row number, payment, set aside), never on the answer that the same matching gives to another line. So lines can be matched in any grouping with the same result when nothing else happens between the groups. "Earlier lines of this statement are counted in" is worked out when the list is read, not by the matching.

### 15.4 F-9: what stays, and the backlog item

- **A reversal can take as long as the matching or the saving that runs at that moment**: seconds for the largest statement, not noticeable below that. It is not refused because of it. The same is true, as before, for a colleague who changes a line or opens another statement in those seconds. This is question Q30.
- The expectation of T-18 in 14.8 is read so from now on: **the payments answer within 3 seconds and none is refused; the reversal is not refused and answers when the matching has ended.**
- **R-12 is closed by A-11.** The sentence "the cure would be a matching in steps of 500 lines" no longer stands.
- **Proposed backlog item, for the Manager to number** (Low; when a society near the limits uses the feature, or with the next change of the matching): match and save a very large statement in steps, so that a reversal and the statement screens of colleagues do not wait for the whole of it. It is option B of 15.2 with its cost: about 3 days, and a statement can then be partly matched.

### 15.5 Deviation 34: the link to the cheque form (A-12)

**What is built.** "Record cheque" on a line leads to S-29, `/dues/{flatId}/pay?amount=…&receivedOn=…&mode=CHEQUE&chequeNumber=…`. Section 7 of this design says both things: the row of S-29 says the form reads these values from the address, and the rule under the table says that nothing of a line is put into an address. The developer built the row. **The fault is in the design; the rule is the one that counts.**

**Where such an address goes.**

| Place | What is there today | Judged |
| ----- | ------------------- | ------ |
| Log of the proxy | Nothing: it drops the address and the headers of every request (read in the `Caddyfile`) | Safe on our own server. Another proxy in front of HSP, at a host or in an office network, is not ours to set |
| Log of the web server and of the API | The web server logs no requests; the API never sees the address of a page | Safe |
| `Referer` | Inside HSP the whole address is sent with the calls of the page; to other sites only the origin (`strict-origin-when-cross-origin`) | Stays inside HSP, and the proxy drops headers from its log |
| **History of the browser**, its suggestions in the address bar, a history that the browser keeps in an account of its maker, a bookmark, a copied link | Amount, day and cheque number of a payment, with the id of the flat, for as long as the history lives; on a computer of the society office for everybody who sits down at it | **This is what the rule is for.** No name, no bank text and no UPI ID, but money of a flat outside HSP |
| A link made by somebody else | An address can fill the money form with an amount and a cheque number before the Treasurer has typed anything | He must still press "Save", but a money form should not be filled by whoever wrote the link |

**Decision A-12: the values are handed over inside the tab, not in the address.**

- "Record cheque" stays a link, now to `/dues/{flatId}/pay` without anything behind it. The press writes one entry into the `sessionStorage` of the tab: flat, amount, day, mode and cheque number.
- The form reads the entry once when it opens, removes it at once, and uses it only when its flat is the flat of the page and every value passes the checks that `linkFilters.recordPayment` has today. Anything else is ignored without a message.
- The page of S-29 no longer reads the address, and `linkFilters.recordPayment` is removed: **no address fills the form.** The row of S-29 in section 7 is read so.
- Opened in a new tab, or loaded again, the form is open for the flat and empty; the Treasurer types the four values he sees on the line. This is question Q31.
- Not chosen: the id of the line in the address with a new read address for one line. It would survive a new tab, but it is a new address with its permission test and contract for a convenience that is seldom needed.

### 15.6 The deviations 26 to 44

| #   | Verdict | Checked against | What the Treasurer notices |
| --- | ------- | --------------- | -------------------------- |
| 26  | Accepted | After `LINE_FAULT` the screen reads the run again and says "could not be recorded" only for a line that failed (state "a fault and no failed line", notes section 27) | Nothing wrong is said |
| 27, 28 | Closed by T-16 | S-64 leads to S-65, a row of S-63 too, `CountTabs` exists | – |
| 29  | **Confirmed** | The key stands for one press and what was sent with it (deviation 14): the same press again is the same answer, a new look at the file is a new press | A broken connection never stores a statement twice |
| 30  | **Confirmed** | Web only is Q11. The item needs `PAYMENTS_MANAGE`; its place in the menu is free | "Bank statements" after "Billing" |
| 31  | Confirmed | One text for a refusal, from the server, in the language of the person | – |
| 32  | Stays with T-19 | Real statements | – |
| 33, 44 | Product owner | Somebody who speaks Hindi and Marathi as a first language reads the texts | – |
| 34  | **Corrected: A-12 (15.5)**, task T-21 | The rule of section 7 | The address of the cheque form shows nothing of the payment |
| 35  | **Confirmed** | The statement does not know the date on the cheque, and a guessed date on a receipt would be wrong. The way back is the browser's "Back"; the statement matches again when it opens | He types the cheque date and the bank. Back on the statement the line asks "maybe recorded" with "It is this receipt". **Tester:** try exactly this way |
| 36  | **Confirmed** | A reversed receipt is not in the books, and a receipt of another amount is not this line | The button is not there; he chooses a flat or sets the line aside |
| 37  | Confirmed | AC-6.5: HSP records neither. A cheque keeps its flat because the form needs it | No "Divide" and no flat for cash |
| 38  | Confirmed | AC-6.8 | After "changed by someone else" he sees the line as it is now |
| 39  | **Confirmed, with a clearer sentence (15.8)** | The server records only when it is asked for the next step (D-5), so a closed page ends the recording. Nothing is lost: the lines stay ready and "Record" goes on with them (14.3) | **He is told while it runs** ("keep this page open"). He is not told that leaving stops it and loses nothing; the new sentence says both. Back on the page he sees what is recorded under "Done" and what is left under "Matched" with its sum, which is true. Q32 |
| 40  | Confirmed | Worked out when the list is read (15.3) | The hint about earlier lines |
| 41  | **Confirmed** | AC-4.1 and AC-10.2: the statement says which days were uploaded, so they are not shown as a gap, and how many lines were known. It can be deleted (E10) | **He is told twice:** before saving the figures show 0 new lines and how many were known; on S-65 "This file has no new line: no money came in, or HSP knew every line already." Q33 |
| 42  | Confirmed | AC-7.4; the sentence is true until the next matching | – |
| 43  | Confirmed | The keyboard walk of T-17 | – |

### 15.7 The shared change in `ResidentAccessService.summaries`

`findAllById` with one more query for each person became `findWithPersonByIdIn` (the query F-010 uses since its first day), asked for 1,000 people at a time. Used by bills, payments, expenses, flats, notices and statements.

| Question | Answer (read) |
| -------- | ------------- |
| Separation of societies | Unchanged. Both ways ask for memberships, which carry the society of the login through the tenant filter, and the database refuses rows of another society as the second guard (F-024). A person has no society and is reached only through a membership that passed both |
| Deleted people | Unchanged. The membership is asked with its "not deleted" rule in both ways. A person is deleted only together with the membership (`PeopleCommandService`), so no live membership points to a deleted person |
| Masking of mobile numbers | Unchanged: the lines that build the answer are the same. The masked number always, the whole number only when the caller of `summaries` says that this viewer may see it |
| Order and doubles | The answer is looked up by id; it had no promised order before. A membership has one person, so the join gives no row twice |
| More than 1,000 people | New and right: the limit of values in one question (`ValuesPerCall`) is kept |

**Confirmed.** Proven so far by the tests of the callers, which are green. One direct test is asked from the tester (15.9), because the method is shared by six modules: a membership of another society and a deleted one are absent, the number is masked without the right and whole with it, and 1,001 ids give 1,001 answers.

### 15.8 What changes in the contract, the data and the texts

| Where | Change |
| ----- | ------ |
| `POST /payments/{id}/reverse` (F-005) | No new field. It can now answer with the refusal of the limit "society busy" when three requests of the society already wait, before anything is changed. The generated contract changes only if it lists that answer for each address |
| S-29, `/dues/{flatId}/pay` | Reads nothing from the address any more (A-12) |
| `linkFilters.recordPayment` | Removed; its checks move to the reading of the hand-over |
| Database | Nothing. No migration |
| ADR | ADR-013: remark of 2027-01-02 (the order of the two locks). ADR-020 is not changed |
| `ARCHITECTURE.md` | The row "Bank statements": the order of the locks |

Text (English final; Hindi and Marathi are drafts, as in 7.1). It replaces the text of the key; the words for the button are those of the button in each language.

| Key | English | Hindi (draft) | Marathi (draft) |
| --- | ------- | ------------- | --------------- |
| `statements.run.keepOpen` | Keep this page open until it is finished. If you leave it, the recording stops. What is recorded stays, and "Record" goes on with the rest. | पूरा होने तक यह पेज खुला रखें। पेज छोड़ने पर दर्ज करना रुक जाता है। जो दर्ज हो चुका है वह बना रहता है, और "दर्ज करें" बाकी पंक्तियों से आगे बढ़ता है। | पूर्ण होईपर्यंत हे पान उघडे ठेवा. पान सोडल्यास नोंदणी थांबते. जे नोंदवले आहे ते तसेच राहते, आणि "नोंदवा" उरलेल्या ओळींपासून पुढे चालते. |

### 15.9 Tasks and tests

Two tasks for the developer, in this order, one commit each, **the tests first and red, then the change**. Nothing else is built. T-19 still waits for Q12.

| Task | What | Satisfies | Tests that must exist first |
| ---- | ---- | --------- | --------------------------- |
| **T-20** | A-11 (15.3, points 1 to 5) | AC-7.6, AC-9.1 to AC-9.3 | **I-1** (red today): another transaction holds the lock of the lines of the society, as a long matching does (held the way `BillingWaitIT` holds the billing lock). A reversal is started and does not answer. Two payments by hand are saved at the first press, each well inside 3 seconds. The lock is freed: the reversal answers 200. `booksAreRight()`. **I-2** (the guard): the holding transaction also writes what a matching that saw the payment writes, a line "Already recorded" behind that payment, and commits only after the reversal has started. Afterwards the line is "Check" with "Receipt … was reversed" and the number of open lines is one higher. **I-3**: the billing lock is held by another transaction for less than 3 seconds while a receipt is reversed: 200. Held longer: `BILLING_BUSY`, the payment is still live, and a change of a line directly afterwards answers at once (the lock of the lines was not left behind). **I-4** (`SocietyWaitsIT`): with three requests of the society waiting, a reversal is refused at once and the payment is still live. **I-5** (`RecordLockIT` or beside it): a run of lines, a matching again and again, reversals of receipts of that run and of payments by hand, and changes of lines, all at once: no answer of the 500 family, no request that hangs, every line whose receipt was reversed as a mistake is open again, `booksAreRight()`. **`StatementSpeedIT`:** beside the matching only 200 and 201; each of the two payments inside 3 seconds; the comment about F-9 goes. The tests of US-9 and of F-005 for a reversal stay green unchanged; a test of F-005 that must change is named in the notes with its reason |
| **T-21** | A-12 (15.5) and the sentence of 15.8, in en, hi and mr | AC-6.5, the rule of section 7, AC-7.2 | **W** `RecordPaymentScreen.test.tsx`: with the hand-over for its flat the form shows amount, day, mode and cheque number, and the entry is gone afterwards; a hand-over for another flat fills nothing and is gone; a value that fails its check is left out; **an address with `amount`, `mode` and the others fills nothing**; without `sessionStorage` the form opens empty and shows no error. **W** `StatementScreen.test.tsx`: the link of "Record cheque" holds no `?`; after the press the entry is there. `linkFilters.test.ts` loses the case of `recordPayment` (named in the notes). **E** `bank-statements.spec.ts`, if it walks the cheque: the address of the form holds only the flat. Key tests of the text in three languages. React runs an effect twice in development: the entry is read once |

About 1.5 days: T-20 one, T-21 half. The mapping of the 77 criteria (12.2) is unchanged; AC-7.6 and AC-6.5 are tested additionally as above.

**For the tester, beside the points of the developer's note:** (1) one direct test of `summaries` (15.7); (2) the way of deviation 35: record a cheque from a line, go back, the line asks "It is this receipt"; (3) leave S-65 during a recording and come back: nothing is recorded twice, the rest is ready, the figures are true (39); (4) save a file whose lines are all known and read both texts (41); (5) after T-21, look into the history of the browser: no address of HSP holds an amount, a day or a cheque number of a line.

### 15.10 Questions and risks that are new

Defaults applied, product owner to review; **none blocks, none needs his decision before the developer starts, and none of them is a question about money without a safe default:** in every one of them no payment is recorded, changed or left out by either answer.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q30 | While a very large statement is matched or saved, how long may a reversal of a receipt wait? | Until the matching or saving has ended (seconds at the largest size). Payments never wait because of it (A-11) | Matching and saving in steps: about 3 days, and a statement can be seen partly matched (15.4) |
| Q31 | The cheque form opened from a line in a new tab, or loaded again | Empty for that flat; it is filled only in the tab where "Record cheque" was pressed (A-12) | The id of the line in the address and a new read address: about half a day |
| Q32 | The recording stops when the page is closed (39) | As built; the page says so, and "Record" goes on with the rest | The server goes on alone: recording that nobody watches, which Q1 keeps out of this feature |
| Q33 | A file whose lines are all known (41) | It is kept as a statement without lines and can be deleted | Not kept: the days of the file would be shown as a gap although they were uploaded |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-12 | Closed by A-11 | See 15.4 |
| R-16 | A-11 changes the order of two locks and the first statement of `PaymentService.reverse`, which belongs to F-005 (Done) | The cases are gone through in 15.3; the billing lock is never waited for without an end, so a missed case ends in "Billing is busy" after 3 seconds and not in a request that hangs; I-1 to I-5; ADR-013 carries the remark; the Manager is told in the handoff note |
| R-17 | This section was checked by reading, not by a run | The tests of T-20 are written first and I-1 must be red before the change. A case that the order of 15.3 cannot meet goes back to the architect, it is not bent |
| R-18 | A reversal during the largest matching or saving waits for all of it | Q30 and the backlog item of 15.4 |
| R-19 | Later code that reverses a payment without the new first step | The second call in the listener of `PaymentReversed` keeps the guard for the lines; the cost would be the wait of F-9 again, not a wrong line |

## 16. Answers of 2027-01-02 (architect), fourth round: when a text is a sure sign (BUG-1, BUG-2, BUG-5, O-1 to O-3), references (BUG-3), the kind of a line (BUG-4)

Asked by the tester's report (`04-test-report.md`, verdict FAIL). This section goes before sections 5.3, 5.4, 13 and 14 wherever they differ; the places are marked **[16.n]** there. Everything here is designed, not built.

**What was run for it:** one throw-away script outside the repository, deleted again. It is a copy of `LineTexts` and of the search for labels in another language, with the rule of this section on top, and it was run over the 327 lines of `match-cases.json`, the 74 lines of the tester and 124 new made-up lines. **It is not the product:** borders of words and dates are copied by hand and may differ in rare texts, and it does not work out the books (step 1) or the exact list of signs. Where this section says "(counted)", the number comes from that script and has to be confirmed by the tests of T-22. No real statement was seen (Q12).

**The line that decides every answer** is the one of sections 13 and 14: where HSP cannot know, it asks. The four choices of the product owner are untouched.

### 16.1 The decision in short (A-13): the rule is turned round

Sections 13 and 14 listed forms that must ask (X-1 to X-4, Y-1 to Y-3). Three readers in a row found more. The cause is the shape of the rule: a label was sure **unless** a listed thing stood beside it, so every form nobody had thought of was sure.

From now on a label or a bill number is sure only when HSP can say of **every piece of the text** what it is. Two checks, both by class and not by example:

1. **The label is whole** (16.4): it is written in one of the four forms of D-8, and what touches it on the left and on the right is on a short list of things that may stand there.
2. **The text is explained** (16.5): beside the label it holds no second label, no number that could be a flat or a bill, no wing, no piece of a UPI ID, and no word for money that came back. A number is "explained" only when it is one of six named things (a year, a day beside a month, a long code and so on). **Every other number asks.**

What fails either check is at most a hint: the line is "Check", with the flat of the label as the first suggestion.

**Is the turned rule better than the present one with repairs? Yes, with the same evidence:**

| Evidence | Present rule, with BUG-1, BUG-2 and BUG-5 repaired one by one | Turned rule |
| -------- | ------------------------------------------------------------- | ----------- |
| The 17 lines of the tester that are wrongly sure today (BUG-1, BUG-2, BUG-5, O-1, O-2, O-3) | 11 repaired; O-1 to O-3 need three more lists | All 17 ask (counted) |
| 124 new made-up lines written to break the rule (16.8): 90 must ask, 32 a person calls sure, 2 pin a known limit **[17.4: it said 88 and 34]** | Not run. Read in the code: nothing in it looks at `A-101 102`, `101 A-102`, `A-101 / 102`, `A-101 3500`, `B-A-101`, `b302 meena@bank`, `SECTOR C-12` or `A-1 TRADERS`, so these are "Matched" today, and each would need a repair of its own | The 90 ask and the 32 stay sure (counted; three answers of mine were wrong at first, 16.8) |
| Sure lines that stay sure | 115 of 115 and 20 of 20 | 107 of 115 and 19 of 20 (16.7) |
| The next unknown form | Sure until somebody finds it | Asks until somebody allows it |

The price is nine lines of 135, each gone through in 16.7. Four of them a person would call sure. No line that is "Check" or "No match" by its text today becomes sure (counted over both sets); it cannot, because every row of 16.4 and 16.5 only takes away, and P-1 and P-3 only remove more.

### 16.2 Words

| Word | Meaning |
| ---- | ------- |
| **Word** | A run of letters, signs of letters and digits, as in `LineTexts` |
| **Number** | A word of the digits `0` to `9` only |
| **Single letter** | A word of one letter |
| **Removed piece** | What 5.3 took out: reference, whole UPI ID, phone number, IFSC code, date, run of 7 or more digits, masked number (16.3). It leaves a mark, so its neighbours never become neighbours of each other. A removed **short form** (`A/C`) and a removed **UPI ID** each leave a mark of their own |
| **Candidate** | A place in the text where the label of a live flat stands in a form of D-8 as a whole word, the longest one at that place (today's `FlatWords.find`). Its **form** is `-`, `/`, glued or space, after the sign between wing and number |
| **Short label** | A candidate whose flat number is one or two digits and nothing else (`C-5`, `A 10`, `SHOP5`, `1-12`) |
| **Month word** | `JAN` to `DEC`, `SEPT`, `JANUARY` to `DECEMBER` |
| **Year** | A number from 1990 to 2099 |

**Lists, all data in `statement/statement-words.json`** (guesses until real statements are seen, as before):

| List | Entries |
| ---- | ------- |
| `labelWords` (the list `beforeLabel`, renamed) | Its entries of today, and `NUMBER`, `SOCIETY`, `CHARGES`, `BILL`, `FEE`, `FEES`, `ARREARS`, `ADVANCE`, `PART`, `OFFICE`, `SHOP`, `GALA` |
| `flatWords` | `FLAT`, `FLT`, `ROOM`, `UNIT`, `SHOP`, `OFFICE`, `GALA` |
| `wingWords` | `WING`, `BLOCK`, `BLDG`, `BUILDING`, `TOWER`, `PHASE` |
| `countWords` | `MONTH`, `MONTHS`, `MTH`, `MTHS`, `DAY`, `DAYS`, `YEAR`, `YEARS`, `YR`, `YRS`, `QTR`, `AM`, `PM`, `HRS`, `HOURS`, `TIMES`, `NOS`, `PERCENT` |
| `joinWords` | `AND`, `PLUS`, `WITH`, `ALSO`, `TO`, `और`, `आणि`, `व`, `तथा`. The signs `&` and `+` always join |
| `moneyBack` | `REV`, `REVERSAL`, `REVERSED`, `REVERSE`, `RETURN`, `RETURNED`, `RET`, `RTN`, `REFUND`, `REFUNDED`, `REJECT`, `REJECTED`, `CHARGEBACK`, `BOUNCE`, `BOUNCED`, `FAILED` |
| `electronic` | `UPI`, `NEFT`, `IMPS`, `RTGS` |
| `noPayerName` | One more entry: `P2M` |

### 16.3 What changes in 5.3 (`LineTexts`)

| #   | Change | Why |
| --- | ------ | --- |
| P-1 | A whole UPI ID may have **one** character before the `@` (today two) | `x@bank` is a whole ID; today its `@` stays in the text |
| P-2 | A removed UPI ID leaves its own mark | For W-8 |
| P-3 | **Masked number:** a whole word of two or more `X` or `*` followed only by digits (`XXXXXXXX0302`) is removed, before the runs of 7 digits | It is an account; AC-5.6 |
| P-4 | The reference is taken out of the text in both forms: as read, and without its zeros in front | 16.9 |
| P-5 | The kind of the line: 16.10 | BUG-4 |
| P-6 | Cheque numbers found by taking zeros away: 16.9 | BUG-3 |

Nothing else of 5.3 changes. X-2 and Y-1 (short forms) stay.

### 16.4 Check 1: the label is whole

A candidate is **whole** when every row holds. The rows replace X-1, X-4, Y-1 (its second half) and Y-2, and the sentence "in one of the forms of D-8" of 5.4 (b).

| #   | Row | Examples that fail |
| --- | --- | ------------------ |
| W-1 | Its text is not a day and a month written `d/m` (as today) | `1/12` |
| W-2 | **The character directly before it** is: nothing, a space, a removed piece, or one of `/ - , : ; ( [ # = > * "`. A dot is allowed only when the word that ends directly before the dot is on `labelWords` (`NO.B-101`). **The character directly behind it** is: nothing, a space, a removed piece, or one of `/ - , . : ; ) ] < * " & +`; a dot must not be followed by a letter or a digit | `b302@b`, `meena.b302`, `a-101.meena`, `B_302`, `A-101'S`, `A-101%`, `A-101.5` |
| W-3 | **[17.1: (e) has one exception]** **Nothing hangs on it.** (a) Behind it `-` or `/` and then a digit (today). (b) It begins with a digit, and before it stand a digit and `-` or `/` (today). (c) Behind it `-` or `/` and then a single letter that does not begin another candidate (X-4). (d) New, the mirror of (c): directly before it `-` or `/`, and before that a single letter or a number. (e) New: the next word, reached over spaces only, is a single letter that is the wing of a live flat and does not begin another candidate | `A-101/102`, `5-1-302`, `A-101-B`, `B-A-101`, `5-A-101`, `K-A-101`, `A-101 B` |
| W-4 | **The word in front**, for (i) the space form of a wing of one letter and (ii) every form of a short label. Go back from the candidate over spaces and the signs `. / - , : ; ( [ # = >`. What is met first decides: **nothing** or a **removed piece** other than a short form: whole. A removed **short form**: not whole. A word of `labelWords`: whole. A **single letter**: not whole. **Any other word**: whole only when at least one of `/ - , : ; ( [ # = >` was passed and no dot | `SUNIL B 302`, `M. B 302`, `A / C 302`, `N/A 302`, `A/C B 302`, `DR A 302`, `TDS 194 A 101`, `SECTOR C-12`, `SUNIL C-5`, `PAID ON 1-12` |
| W-5 | **The word behind a short label,** reached over spaces only, is: nothing (the end, a sign, a removed piece), a word of `labelWords`, a year, or the beginning of another candidate of the same flat | `A-1 TRADERS`, `C5 MOTORS`, `C-5 SUNIL`, `C-12 12 DEC`, `SHOP 5 STORES` |
| W-6 | The word behind it, reached over spaces only, is not on `countWords`, and the character behind it is not `%` | `SHOP 5 MONTHS`, `B 10 DAYS`, `2-3 MONTHS`, `11-12 AM` |
| W-7 | **Wing and number are both numbers** (O-1, 16.11): whole only when (i) the flat number has three or more digits and is not a year, or (ii) a word of `flatWords` stands in front of it, reached over spaces, the signs `. : / - #` and at most one word `NO` or `NUMBER` | `PAID ON 1-12`, `RENT FOR 11-12 2026`, `q@bank/13-02`. Whole: `FLAT 1-12`, `FLAT NO. 11-12`, `ROOM 2-3`, `MAINT 1-302`, `MAINT NOV 1-101` |
| W-8 | It does not stand directly before a removed **UPI ID**: between the two there is something other than spaces and the signs `. _ -` | `a-302 .meena@bank`, `b302 meena@bank`. Whole: `A-302/meena@bank` |
| W-9 | It does not end at character 500 of the text (HSP cuts a stored text there) | |

Read with it: a candidate that is not whole gives **no** sign by itself. Its flat number counts as before (`FLAT_NUMBER` for every flat with that number, when it stands as a whole word).

### 16.5 Check 2: the text is explained

Take the text as 5.3 leaves it. F is the one flat that the sure signs name (16.6). **The rest** is that text without the candidates of F and without the live bill numbers of F.

**O: another flat is named.** Any of:

| #   | What | Suggested with |
| --- | ---- | -------------- |
| O-1 | A candidate of another flat, whole or not | Whole: it is a second sure sign (as today). Not whole: `FLAT_NUMBER`, as `doubtfulIn` today |
| O-2 | **[17.1: the exception is narrower]** A number of a live flat stands in the rest as a whole word (today's `numbers.in`, so `101A` and `12/B` count where such flats exist). It names every flat with that number except F. **One exception:** when F is named by a remembered UPI ID and by nothing in the text, its own number names nobody | `FLAT_NUMBER` |
| O-3 | **[17.1: replaced]** A single letter, or a number, stands directly before or behind a word of `wingWords` (spaces or one dot between) and is not the wing of F; or the single letter of W-3 (e) stands behind a candidate of F | none; F gets `TEXT_NOT_CLEAR` |
| O-4 | The number of a live bill of another flat (as today) | `BILL_NUMBER` |

O-2 takes the place of X-3 and Y-3 and ends the known limit `A-101 102`: the number no longer needs `&`, `+`, a comma or "and" beside it.

**U: something is not explained.** Looked at only when F is named by the text (a label or a bill number). Any of:

| #   | What |
| --- | ---- |
| U-1 | An `@` is left in the text |
| U-2 | A number in the form of a bill number (`YYYY-YY`, then `/`, `-` or a space, then 6 digits) that is no live bill |
| U-3 | **[17.1: (g) reads "beside" as O-3 does; 17.3: deviations 52 and 54]** A number in the rest that is not the number of a live flat and is **not explained**. Explained is only: (a) zeros only; (b) five or more digits, unless it is the last part of a live bill of another flat; (c) a year; (d) two digits directly behind a year and `-` (`2026-27`); (e) 1 to 31, or two digits, directly beside a month word, with at most two of space, `-`, `/`, `.`, `'` between; (f) directly behind a removed short form, with at most `NO`, `NO.` or `:` between (`A/C 55`); (g) the wing of F, directly beside a word of `wingWords` (`TOWER 1 FLAT 1-101`). **Never explained:** a number directly behind `&`, `+` or a word of `joinWords` |
| U-4 | A word that holds a digit of another script (`३०२`) |
| U-5 | A word of letters and digits in the shape of a label: one or two letters, one to four digits, at most one letter (`D101`, `X2`, `Q3`), or one to four digits and one letter (`101B`); not the number of a live flat, not on `noPayerName`, not a counting word (`1ST`, `2ND`, `3RD`, `4TH`) |
| U-6 | A single letter directly behind `&`, `+` or a word of `joinWords` |

**B: money that came back (O-2, 16.11).** A word of `moneyBack` stands in the text as a whole word.

Plain words of two or more letters are always explained: names are plain words, and HSP does not know names. A single letter that is none of the above is an initial.

### 16.6 The state (replaces the rows of step 3 of 5.4 for HSP's own answer)

E is the set of flats with a sure sign: a **whole** candidate (`FLAT_LABEL`), a live bill number (`BILL_NUMBER`), a sure remembered UPI ID (`REMEMBERED_UPI`).

| Case | State |
| ---- | ----- |
| E is empty | Weak signs as today: "Check" or "No match" |
| E holds two or more flats | "Check" as today |
| E is the one flat F, O is empty, B is not there, and (F has `REMEMBERED_UPI`, or U is empty) | **Matched** to F |
| E is the one flat F, anything else | **Check.** First F with its sure signs, then the flats of O-1 and O-2, ordered as Y-4, at most 3 |

Two new weak signs say why a line with one clear label asks. They are never the only sign of a flat and they never make a suggestion by themselves:

- `TEXT_NOT_CLEAR` is added to F when U holds something and F has no `REMEMBERED_UPI`, or when O-3 holds.
- `MONEY_BACK` is added to every flat of the result that has a sure sign, when B holds.

Steps 1 and 4, a choice by hand (A-3), the ticking and everything else of 5.4, 13 and 14 are unchanged. A choice by hand still makes every such line ready: the Treasurer is the one who knows.

**Worked examples** (made-up society with A-101, A-102, A-302, B-101, B-302, C-5, C-12, C-101, C-302; bill `2026-27/000411` of A-101):

| Text | Check 1 | Check 2 | Result |
| ---- | ------- | ------- | ------ |
| `UPI/CR/<reference>/MEENA/ABCD/meena@bank/A-101 DEC` | whole | `DEC` is a word | Matched A-101 |
| `…/ABCD/b302@b/MAINT` | W-2: `@` behind it | | No sign from the label |
| `MAINT A-101 AND FLAT NO 102` | whole | O-2: 102 is the number of A-102 | Check: A-101 `FLAT_LABEL`, A-102 `FLAT_NUMBER` |
| `A-101 & 999` | whole | U-3: 999 behind `&` | Check: A-101 `FLAT_LABEL`, `TEXT_NOT_CLEAR` |
| `BILL 2026-27/000411 AND 000412` | | U-3: behind a joiner, and the last part of another bill | Check: A-101 `BILL_NUMBER`, `TEXT_NOT_CLEAR` |
| `BY TRF A / C 302` | W-4: the single letter `A` in front | | Check by the number 302 |
| `NEFT RETURN <reference> B-101 ACCOUNT CLOSED` | whole | B | Check: B-101 `FLAT_LABEL`, `MONEY_BACK` |
| `…/sunita@bank/302 B WING` (remembered for A-302) | | O-3: wing B | Check: A-302 `REMEMBERED_UPI`, `TEXT_NOT_CLEAR` |
| `…/sunita@bank/3500` | | U is not looked at | Matched A-302 |
| `NEFT A-101 K RAO` | whole; `K` is no wing | | Matched A-101 |

### 16.7 Counts, and the lines that change

"Sure" means: Matched by HSP's own answer, without a choice by hand.

| Set | Sure today | Sure after | Lost |
| --- | ---------- | ---------- | ---- |
| `match-cases.json` (327 lines) | 115 | 107 (counted) | 22, 47, 156, 158, 305, 307, 324, 326 |
| The tester's 74 lines, those he answered "M" | 20 | 19 (counted) | 49 |
| Together | 135 | 126, that is 93 % | 9 |

Today 17 more lines of the tester are Matched against his answer or without one; all 17 ask afterwards (counted): 20, 53 (BUG-5), 34 to 37 (BUG-1), 39, 40, 41, 45, 46 (BUG-2), 70 to 73 (O-1), 32, 33 (O-2). Line 63 (O-3) asks as well. Lines 66 and 67 (BUG-3) are answered by 16.9, line 60 (BUG-4) by 16.10.

**AC-12.2 asks for 95 % and says that fewer is a finding, not a reason to loosen AC-12.1. This is that finding:** against the answers written before the rule changed, 93 % stay sure, which is below the 95 %. Of the nine lost lines the tester had read two as "Check" already (307, 326). In three the text names something beside the label that HSP cannot place (22: a second wing; 305, 324: "& 999"), and the answer of section 13 and 14 is withdrawn here. Four are the honest price, lines a person would call sure: 47, 49, 156, 158. With the new answers of this section as the measure, every line that is sure by the rule is Matched; that says nothing new and is not claimed as the 95 %.

**Expected answers of `match-cases.json` that change** (first commit of T-22, before any code). Where "the other weak signs" are not written, the developer writes them by hand from 16.6 and the made-up society:

| Case | Text | From | To | Reason |
| ---- | ---- | ---- | -- | ------ |
| 22   | `A-101:B WING NOT` | Matched A-101 | Check: A-101 `FLAT_LABEL`, `TEXT_NOT_CLEAR` | O-3: the text names wing B beside A-101 |
| 47   | `…/q@bank/13-02`, wings are numbers | Matched 13-02 | Check: 13-02 `FLAT_NUMBER` | W-7: `13-02` without a flat word can be a day and a month (O-1) |
| 156  | `CANCELLED BILL 2026-27/000125 A-302` | Matched A-302 | Check: A-302 `FLAT_LABEL`, `TEXT_NOT_CLEAR` | U-2: HSP does not know whose bill that number was |
| 158  | `BILL 2026-27/000302 2-302` | Matched 2-302 | Check: 2-302 `FLAT_LABEL`, `TEXT_NOT_CLEAR` | U-2 |
| 305  | `A-101 & 999` | Matched A-101 | Check: A-101 `FLAT_LABEL`, `TEXT_NOT_CLEAR` | U-3: "and" something HSP cannot place; the sentence "a number that no live flat has changes nothing" of X-3 is withdrawn |
| 324  | `999 & A-102` | Matched A-102 | Check: A-102 `FLAT_LABEL`, `TEXT_NOT_CLEAR` | U-3; the same sentence of Y-3 is withdrawn |
| 326  | `A-101 102` | Matched A-101 | Check: A-101 `FLAT_LABEL`, A-102 `FLAT_NUMBER` | O-2; the known limit of 14.4 ends. The tester read it as "Check" |
| 307  | `PAID ON 1-12`, wings are numbers | Matched 1-12 | Check: 1-12 `FLAT_NUMBER` | W-7 (and W-4); the known limit of 13.7 ends. The tester read it as "Check" |

No other state or flat of the 327 changes (counted). If the list of signs of a line that stays "Check" changes, the developer names it in the first commit and in the notes; a line whose state would change and that is not in this table goes back to the architect. Case 327 (`SUNIL M B302`) stays Matched: a glued label of three digits behind a space is whole. Cases 312 and 313 stay Matched (U-3 f, and a label with `-` behind a short form).

**One answer of the tester that this rule does not meet: line 49, `MAINT A-101 + PARKING 12`, his answer "Matched A-101".** The rule says "Check: A-101 `FLAT_LABEL`, C-12 `FLAT_NUMBER`". Reason: the society has a flat numbered 12, and HSP does not know the word "parking"; it cannot tell "and parking place 12" from "and flat 12", and in another society `PARKING-12` may be a unit. A list of words that explain a number ("parking", "rupees", "GST") would be the first list of the old kind again; it can come with real statements (T-19). **The developer does not change the answer.** He gives the case the field `"defect": "design 16.7, line 49"`, so that `TesterLinesTest` shows it as open, and the tester decides at the re-check whether he changes his answer or reports it.

The tester's other answers are met (counted): 68 (`MAINT NOV 1-101`) and 69 stay Matched, 1, 4, 14, 15, 16 and 26 (the space form behind a removed piece or a word of `labelWords`) stay Matched.

### 16.8 New made-up lines, written to break the rule

124 lines that are in neither set, each with the answer of a person. **M** = Matched to that flat, **ASK** = "Check" or "No match". Societies: **Y** as the example of 16.6 with `sunita@bank` remembered for A-302 and the bills `2026-27/000411` of A-101 and `2026-27/000412` of A-102; **N** with the flats 1-5, 1-12, 2-3, 11-12, 1-101; `odd` and `many` of `match-cases.json`. `<r>` is a made-up reference, also given in the reference column.

| Group | Lines and answer |
| ----- | ---------------- |
| A second number (Y) | ASK: `MAINT A-101 PARKING 12`, `A-101 FLAT 102`, `A-101 N 102`, `A-101 PLUS 102`, `A-101 WITH 102`, `A-101 ALSO 102`, `A-101 & 103`, `A-101 103`, `A-101 3500`, `A-101 RS.3500/-`, `A-101 12 DEC`, `A-101 OLD FLAT 7`, `A-101 FLOOR 1`, `A-101;102`, `A-101 (102)`, `101 A-102`, `A-101 / 102`, `A-101 - 102`, `A-101 TO 102`, `C-5 12`, `A-302 302`, `A-101 + 50 LATE FEE`, `A-101 H NO 12`, `FLAT A 302 2 MONTHS`, `A-101 और 102`, `A-101 ३०२`. **M A-101:** `A-101 DEC 26`, `A-101 26 DEC`, `A-101 2026-27`, `FLAT A-101 2ND FLOOR`, `A-101 TWO MONTHS`, `A-101 NOV-DEC`, `A-101 OCT NOV DEC`, `A-101 + LATE FEE`, `MAINT A-101 AND PARKING` |
| A second letter, wing or label (Y) | ASK: `A-101 B`, `A-101 B WING`, `B WING A-101`, `A-101 AND B`, `A-101 आणि B`, `A-101 D-101`, `A-101 A-999`, `A-101 D101`, `A-101 X2`, `A-101 Q3`, `B-A-101 MAINT`, `5-A-101 MAINT`, `MEENA K-A-101`, `B-302-1 MAINT`, `AB-302`, `B - 302`, `A-101.5`, `A-101%`, `A-101'S`. **M A-101:** `NEFT A-101 K RAO`, `A WING A-101`, `WING A 101`, `MAINT "A-101"`, `MAINT-A-101`, `IMPS P2A A-101`, `A-101 P2A` |
| Pieces of a UPI ID (Y) | ASK: `UPI/CR/<r>/MEENA/ABCD/a-101.meena @bank/MAINT`, `…/a-302 .meena@bank/MAINT`, `MAINT b302 meena@bank`, `…/ABCD/b-302@/`, `MAINT B_302` |
| The word in front (Y) | ASK: `PAID BY S / O B 302`, `DR A 302`, `MRS B 302`, `TO A 302`, `TDS 194 A 101`, `VITAMIN B 12`, `TYPE C 5`, `SECTOR C-12 MEENA`, `SUNIL C-5`. **M:** `TRF A/C B-302` (B-302), `BLOCK C 5` (C-5), `MAINT C-5 NOV` (C-5) |
| Short labels (Y, `many`, `odd`) | ASK: `C5 MOTORS`, `C-5 SUNIL`, `C-12 12 DEC`, `FLAT C-5 FLOOR 5`, `A-1 TRADERS`, `A1 ENTERPRISES`, `SHREE A-1 CATERERS`, `A-1 0 DEC`, `B 10 DAYS`, `SHOP 5 MONTHS RENT`, `WEST 7 DAYS`, `SHOP 5 STORES`. **M:** `FLAT A-1` (A-1), `A-1 DEC 2026` (A-1), `MAINT A-1 A-1` (A-1), `A-10-DEC` (A-10), `MAINT SHOP-5` (SHOP-5) |
| Wings that are numbers (N) | ASK: `1-12 DEC`, `RENT 1-5 FLOOR`, `1-5 DAYS`, `MAINT 1-101 1-5`, `FLAT 1-5 TO 1-12`. **M:** `FLAT NO 1-12` (1-12), `FLAT NO. 11-12` (11-12), `ROOM 2-3` (2-3), `1-101 MAINT` (1-101), `TOWER 1 FLAT 1-101` (1-101) |
| Bill numbers (Y) | ASK: `BILL 2026-27/000411 000412`, `BILL 2026-27/000411 TO 000412`, `BILL 2026-27/000411-12`, `BILL 2026-27/000411/412`, `BILL 2026-27/000411,000412`, `2026-27/000411 2026-27/000499`. **M A-101:** `BILL NO 2026-27/000411 FLAT A-101` |
| Money back (Y) | ASK: `REFUND A-101`, `A-101 RETURNED`, `NEFT CR <r> MEENA CHQ RETURN CHARGES A-101` (kind `TRANSFER`), `…/sunita@bank/REFUND` |
| A remembered payer (Y) | ASK: `…/sunita@bank/FLAT 101`, `…/sunita@bank/B WING`, `…/sunita@bank/C 5`, `…/sunita@bank/A-302 B`. **M A-302:** `…/sunita@bank/MAINT 302`, `…/sunita@bank/3500` |
| Known limits, pinned so that nobody takes them for proof (16.13) | **M B-302:** `UPI/CR/<r>/MEENA/ABCD/b302` (L-1). **M A-1:** `A-1/TRADERS` (L-3) |

All 124 were put through the throw-away script (90 ASK, 32 M, 2 limits; **[17.4]** it said 88 and 34): 121 got the answer above at the first run. Three answers were my mistake, not the rule's, and are corrected above: `C-12 12 DEC` and `FLAT C-5 FLOOR 5` ask by W-5, and `…/sunita@bank/A-302 B` asks by the second half of O-3, which the script did not hold yet.

### 16.9 BUG-3: how references are compared (A-14)

**One normal form, worked out when it is compared. Nothing that is stored is changed.**

| Word | Definition |
| ---- | ---------- |
| Plain form | Capitals, letters and digits only. This is what `payment.reference`, `statement_line.reference` and `reference_typed` hold today; they stay as they are, also the zeros, and are shown as the bank or the person wrote them |
| **The same** | Two references whose plain forms are equal after the zeros in front are taken away: `0000633700000501` and `633700000501` |
| **Key** | The run of digits at the end of the plain form, without zeros in front, when that has 8 or more digits; otherwise the plain form without zeros in front. If that is empty, the plain form itself |
| **Alike** | Two references with the same key that are not the same: `UTR633700000302` and `633700000302`; `ABCDN52026120000512` and `52026120000512` |

Upper and lower case and blanks are gone in the plain form already. A bank prefix is what "alike" is for: HSP does not keep a list of prefixes, it looks at the digits at the end.

**What happens when two really different references become equal.** "The same" differs only in zeros in front; two payments whose references differ in nothing else are not known to exist, and such a payment hides a line only under all conditions of row 1a (typed by hand, same amount, within 3 days, no second line). "Alike" can be two different payments (the same digits behind the letters of two banks). So **alike never hides and never records: it asks.**

**Step 1 of the matching** (the table of 13.2) is read so. R is the reference of the line, the typed one first. P = the live payments whose reference has the key of R, not from this line. The twins of the line are the other live lines of the bank account, not set aside, whose used reference has the key of R.

| #   | Check | Result |
| --- | ----- | ------ |
| 1a  | No twin, no payment of P came from another line, **no payment of P is only alike,** and the payments by hand of P that are near add up to the amount | **Already recorded** (`SAME_REFERENCE`) |
| 1b, 1c | As in 13.2 | |
| 1d  | A twin, or a payment of P that came from another line (the same or alike) | **Check** (`REFERENCE_ON_OTHER_LINE`) |
| 1d′ | New: a payment by hand of P is only alike | **Check** (`REFERENCE_ALIKE`) with the closest such payment, not ticked, whatever its amount and day |
| 1e, 1f | As in 13.2, over the payments by hand that are the same | |
| 1g  | As in 13.2, and new: the line is a cheque line and a cheque number was found only by taking zeros away (below) | **Check** (`CHEQUE_NUMBER`) |

A choice by hand (A-3) treats `REFERENCE_ALIKE` like the other hints. At recording, `REFERENCE_ALIKE` fails the line with the existing reason `REFERENCE_USED`.

**Where the key is used, and nowhere else:**

| Place | Today | From now on |
| ----- | ----- | ----------- |
| `MatchFactsLoader`: payments and twins of the references of the lines | Equal text | Equal key; `LineMatcher` then tells "the same" from "alike" |
| `StatementMatchService.rematchWithTwins`, `PaymentReversedListener` (lines hidden by a payment) | Equal text | Equal key |
| A reference typed on a line: "stands on another line" | Equal text | Equal key |
| The preview: `REFERENCE_REPEATS` | Equal text | Equal key |
| **`PaymentService.sameReference` (F-005, the form "Record payment")** | Equal text | Equal key: the same first, then alike, then the lowest receipt number. The answer is the existing 409 `PAYMENT_REFERENCE_USED` with receipt and flat, and the person can confirm as today. **It only asks more often; it refuses nothing** |
| `LineKeys` (how a line is known again, D-4) | The reference as read | **Unchanged.** A key over the normal form would make every stored line a new one |
| The reference of the payment that HSP records from a line | As read | Unchanged |
| The search of payments and lines | Part of the text | Unchanged |

**Data.** `V45__reference_key.sql` (or the next free number): one SQL function `hsp_reference_key(text)`, immutable, that gives the key; an index on `payment (society_id, hsp_reference_key(reference))` for live payments with a reference, and on `statement_line` for `reference` and for `reference_typed`. **[17.2: the key stands in a stored generated column, confirmed]** No column, no change of a stored row, no backfill: the old rows are found through the index. The function follows the rules of ADR-019 for owner and rights. The Java side is one class `ReferenceKey` in `com.hsp.billing.service` (public: `key`, `same`), used by `billing` and `statement`; `billing` still does not depend on `statement`. **One test holds the two together:** the SQL function and `ReferenceKey.key` give the same answer for at least 30 made-up references.

**Cheque numbers keep their zeros.** They are never compared through the key: `004512` is a text of six digits, as today, in the matching and in the form of F-005. One addition for cheque lines: when the reference column holds digits only, more than six of them, and all before the last six are zeros (`0000000004712`), the last six are a cheque number **for row 1g only**. It asks with the receipt; it never says "Already recorded". The tester's line 23 stays "ASK".

The tester's lines: 64 and 65 "Already recorded" (1a), 66 "Already recorded" (1a: the payment by hand is the same, near, same amount; the label for another flat does not matter, as case 217 of 13.7), 67 "Check" (`REFERENCE_OTHER_DATE`, 1e).

### 16.10 BUG-4: what makes a line a cheque (A-15)

**The first kind word decides.** Go through the words of the text from the left. The first word that is on the list `cheque`, `cash` or `electronic` gives the kind: `CHEQUE`, `CASH`, or `TRANSFER`. Without such a word: `TRANSFER`. The mode (UPI when the whole word `UPI` stands in the text) is unchanged.

| Text | Today | From now on |
| ---- | ----- | ----------- |
| `UPI/CR/<r>/MEENA/ABCD/meena@bank/CLEARING DUES B-101` | Cheque | Transfer (`UPI` comes first) |
| `UPI/CR/<r>/…/CASH PAID BACK` | Cash | Transfer |
| `CHQ DEP 004712 CTS CLG`, `MICR CLEARING 004513 A-302`, `CLG/004998/ABCD BANK/A-101` | Cheque | Cheque |
| `BY TRANSFER CHQ 004712` | Cheque | Cheque: `TRANSFER` and `TRF` are **not** on `electronic`, because a cheque of the same bank is credited "by transfer" |
| `NEFT CR <r> MEENA CHQ RETURN CHARGES A-101` | Cheque | Transfer, and "Check" by `MONEY_BACK` |

**Why this side.** A transfer taken for a cheque is never ticked: safe, and the defect of today. A cheque taken for a transfer could be recorded as a bank transfer beside the cheque payment that was typed by hand; row 1g still asks then when number and amount fit. The words of a payer stand behind the words of the bank, so the first word is the bank's. No kind of the 327 lines changes, and of the tester's lines that carry a kind only line 60 (counted).

### 16.11 O-1 to O-5

| Point | Decision |
| ----- | -------- |
| **O-1** wings that are numbers (A-16, Q34) | **"Check", with one reasoned limit.** A label of two numbers is sure only behind a flat word (`FLAT 1-12`) **or** when the flat number has three or more digits and is not a year (`1-302`, `1-101`). Reason against asking for all of them: a number of three digits behind a wing cannot be a day, a month, a year of two digits, an hour or a count of months, which is all O-1 is about; and without it every payer of such a society who writes `1-302` would be asked every month. The four lines of the tester (70 to 73) ask; his lines 68 and 69 stay Matched |
| **O-2** money of the society that came back (A-17, Q35) | **"Check."** A word of `moneyBack` anywhere in the text: HSP's own answer is never "Matched", whatever the sign (label, bill number, remembered payer). The flat is suggested with `MONEY_BACK`. "Already recorded" (step 1) is not touched. No reason against it was found: such a line is rare, and the money is not a payment of the flat |
| **O-3** a remembered payer whose text names another wing (A-18, Q36) | **Decided: "Check",** beyond the letter of AC-5.2. A remembered UPI ID stays sure against words and numbers HSP cannot place (`3500`), but not when the text names a flat number that is not his, a label of another flat, or another wing (O-1 to O-3 of 16.5). He may pay for a relative this time (AC-8.3) |
| **O-4** | Cosmetic, for the developer; not part of this round |
| **O-5** a date written `2026-12-05`, one amount column with plus and minus | **Confirmed as built for this round:** both are shown with their reason and nothing is recorded wrongly. Reading a date with the year first cannot be mistaken and is proposed as backlog item B-147; the signed column goes with it (Q40) |

### 16.12 What changes in the contract, the data and the texts

| Where | Change |
| ----- | ------ |
| `sign` of a reason (E12) | Two new values: `TEXT_NOT_CLEAR`, `MONEY_BACK`. Weak, without a detail |
| `why` of `known` | One new value: `REFERENCE_ALIKE` |
| `kind` of a line | Values unchanged; worked out by 16.10. A stored line gets its kind again at the next matching, as its signs do |
| Database | `V45__reference_key.sql` (16.9). **[17.2]** One stored generated column `reference_key` on `payment` and on `statement_line`; no stored value changes |
| Word file | 16.2 |
| `openapi.json`, `schema.d.ts`, zod | The three enum values |
| F-005 | The duplicate check of the form compares by key (16.9). No new field, no new code |
| ADR-020 | Remark of 2027-01-02: point 6 is read with this section |

Texts (English final; Hindi and Marathi are drafts, as in 7.1):

| Key | English | Hindi (draft) | Marathi (draft) |
| --- | ------- | ------------- | --------------- |
| `sign.TEXT_NOT_CLEAR` | The bank text holds more that HSP cannot read for sure | बैंक के विवरण में और भी कुछ है जिसे HSP पक्के तौर पर नहीं पढ़ सकता | बँकेच्या मजकुरात आणखी काही आहे जे HSP खात्रीने वाचू शकत नाही |
| `sign.MONEY_BACK` | The bank text says that money came back (return, refund or reversal) | बैंक के विवरण के अनुसार यह लौटाई गई रकम है (रिटर्न, रिफंड या रिवर्सल) | बँकेच्या मजकुरानुसार ही परत आलेली रक्कम आहे (रिटर्न, रिफंड किंवा रिव्हर्सल) |
| `known.REFERENCE_ALIKE` | The reference of receipt {{receipt}} of {{date}} is almost the same as this one. Maybe already recorded. | {{date}} की रसीद {{receipt}} की संदर्भ संख्या लगभग यही है। शायद पहले से दर्ज। | {{date}} च्या पावती {{receipt}} चा संदर्भ क्रमांक जवळजवळ हाच आहे. कदाचित आधीच नोंदवलेले. |

### 16.13 Known limits, named so that nobody calls the rule complete

| #   | Limit | Why it stays | Who looks |
| --- | ----- | ------------ | --------- |
| L-1 | A UPI ID that the bank cut **exactly before its `@`** and that is the label of a flat (`…/ABCD/b302`) is a whole label | Nothing in the text tells it from a remark. A rule that asks for every label in a UPI line without a whole UPI ID would ask for every line of a bank that prints none | T-19: how real banks cut the fields |
| L-2 | A label that the bank cut at the end of the text (`A-1` of `A-10`) is whole when the shorter label is a live flat | Needs to know that the bank cuts and where. A guard over the longest texts of a file is sketched as backlog item B-148; with made-up lines its numbers would be a guess | T-19, B-148 |
| L-3 | A label of three or more digits with `-`, `/` or glued may have any plain word beside it (`PLOT A-101`, `BHAVNA SHAH A-102`); a short label behind a sign (`A-1/TRADERS`) too | Names are plain words. Asking for every label behind a name would end most sure lines of a bank that writes name and remark with a space | T-19 |
| L-4 | The lists of 16.2 are English and four Hindi and Marathi joining words | No native reader yet (AC-11.9) | With the texts |
| L-5 | The counts of this section come from a copy of the rule in another language | The opening of this section | T-22 confirms or reports |

### 16.14 Tasks and tests

For the developer, in this order. **Tests first and red, then the change;** T-22 and T-23 are pushed together so that GitHub never runs on the first alone. A case that the rule of this section cannot meet goes back to the architect, it is not bent.

| Task | What | Repairs | Tests that must exist first |
| ---- | ---- | ------- | --------------------------- |
| **T-22** | Tests only. (1) `match-cases.json`: the eight changed answers of 16.7; two new made-up societies for Y and N of 16.8; **all 124 lines of 16.8** as new cases in groups with kinds that `MatchSetCoverageTest` demands, the full expected answer written by hand from 16.4 to 16.6; the note of the file says which answers changed and why. (2) `LineTextsTest`: P-1 to P-4 and the kinds of 16.10. (3) `ReferenceKeyTest`: the same, alike, neither; at least 30 made-up references, among them zeros only, letters at the end, a short run of digits, 35 characters. (4) A test that runs over every line of both sets that is Matched and puts each of at least 25 pieces behind and in front of its text (` 102`, ` & 102`, ` AND FLAT 999`, ` B WING`, ` REFUND`, ` 3500`, `@x`, ` B`, ` 12`, `-B`, `/102`, ` TO C-12`, ` 000412`, ` D-101`, ` X2`, ` ३०२` and their mirrors): the result is never Matched to **another** flat, and for the pieces that name a flat, a number or money back it is not Matched at all. (5) A test that every line of both sets that is Matched after the change was Matched before it (the list of today is written into the test) | AC-12.1, AC-12.3 | These are the tests |
| **T-23** | A-13: 16.2 to 16.6 in `LineTexts`, `FlatWords`, `LineMatcher`, `Sign` and the word file. `addedTo`, `inFrontOf` and `isInitial` are replaced, not kept beside the new rule. In `tester-match-cases.json` only the field `defect` is removed, for 20, 34 to 37, 39, 40, 41, 45, 46, 53 and 70 to 73; line 49 gets the field of 16.7 | BUG-1, BUG-2, BUG-5, O-1, O-2, O-3; AC-5.3, AC-5.6, AC-12.1 | `LineMatcherSetTest`, `TesterLinesTest`, the tests of T-22 green; the property test of T-6a still holds. I: the tester's proof through the server, repeated: the lines of BUG-1 and BUG-2 are uploaded with sure ones, only the sure ones are ticked, one press records only them |
| **T-24** | A-15 (16.10); the field `defect` of line 60 goes | BUG-4; AC-6.5 | `LineTextsTest` of T-22; `TesterLinesTest` |
| **T-25** | A-14 (16.9): `ReferenceKey`, V45, the places of the table, rows 1a, 1d and 1d′, the cheque number without its zeros, `REFERENCE_ALIKE`. The field `defect` of 66 and 67 goes | BUG-3; AC-4.3, AC-4.4, AC-4.7 | U: new cases in `match-cases.json`: the same with zeros, near → Already recorded; far → `REFERENCE_OTHER_DATE`; alike by hand, same amount and day → Check `REFERENCE_ALIKE`; alike from another line → `REFERENCE_ON_OTHER_LINE`; a twin that differs in zeros; a padded cheque number → Check `CHEQUE_NUMBER`. I: the steps of BUG-3 through the server (a payment by hand, then the line with zeros, near and far, with and without a flat in the text): nothing is ticked, one press records nothing of it. I: two lines of one file whose references differ only in zeros are both "Check". I (F-005): the form with a reference that differs in zeros, and one that is alike, answers 409 with the receipt; with the confirmation it is saved. I: the SQL function and `ReferenceKey` agree. `StatementSchemaIT` for V45 |
| **T-26** | 16.12: the three enum values in the contract, the client and zod; the three texts in en, hi and mr; S-65 shows the two signs and the hint like the others | AC-5.3, AC-11.9 | The key tests; W: a "Check" line with one suggested flat shows `TEXT_NOT_CLEAR` or `MONEY_BACK` as its reason |
| **T-27** | `03-dev-notes.md`, `docs/FEATURE_REGISTRY.md` (`ReferenceKey`, the word lists), README: what "Check" with "cannot read for sure" means for the Treasurer | | |

About 4 days: T-22 one, T-23 one and a half, T-24 a quarter, T-25 one, T-26 a quarter. The mapping of the 77 criteria (12.2) is unchanged. T-19 still waits for Q12 and gets three more points: L-1 to L-3.

**For the tester at the re-check:** his 74 lines with the fields `defect` gone; line 49 (16.7); the 124 lines of 16.8 read blind as he read the first set; the steps of BUG-3 and the form of F-005; a statement of a bank that pads every reference, recorded after ten payments were typed by hand.

### 16.15 Questions and risks that are new

Defaults applied, product owner to review. **None blocks and none needs his decision before the developer starts:** every one of them only asks the Treasurer more often, and no payment is recorded, changed or left out by either answer. Q34 and Q35 are the careful defaults he asked for.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q34 | O-1: in a society whose wings are numbers, is `1-12` without the word "flat" a sure sign? | No. Sure only behind "flat", "room", "unit", or when the flat number has three or more digits (A-16) | Sure always: dates, periods and times are recorded on flats. Never sure without "flat": every payer of such a society is asked each month |
| Q35 | O-2: a line with "REV", "RETURN", "REFUND" and a flat | Ask (A-17) | Matched: money of the society that came back is recorded as a payment of that flat |
| Q36 | O-3: a remembered payer whose text names another flat number, label or wing | Ask (A-18) | Matched to the remembered flat, also when he pays for another one this time |
| Q37 | A label with something beside it that HSP cannot place: a number (`A-101 102`, `A-101 & 999`, `A-101 3500`, `A-101 + PARKING 12`), a bill number HSP does not know, a second wing | Ask (A-13). Nine of 135 made-up sure lines ask because of it | More lines are matched by themselves, some of them to the wrong flat or wholly to one of two flats |
| Q38 | A short label (`C-5`, `A-1`) beside a name or another word HSP does not know (`SUNIL C-5`, `A-1 TRADERS`) | Ask; sure at the start, behind a sign, or beside words such as "flat", "maint", a month | Matched; wrong when the letters and digits belong to a name or an address |
| Q39 | Two references that are equal except for letters in front (`UTR633700000302`, `633700000302`) | Ask on the line and in the form of F-005; never "Already recorded" by itself (A-14). Zeros in front make no difference at all | Not compared: a transfer typed by hand and read from the statement can be counted twice. Treated as the same: two payments of two banks with the same digits would hide each other |
| Q40 | O-5: a date with the year first, one amount column with plus and minus | Not read, shown with the reason; backlog B-147 | Read: about one day, with the tests of the reader |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-20 | The rule asks more. With real texts the share of sure lines may be far below the 93 % of the made-up sets, for example when a bank prints a number in every text | The remembered UPI ID (US-8) does not depend on the text and makes a payer sure after his first recorded line. T-19 measures the share on real statements; lists that explain more numbers are data |
| R-21 | L-1 to L-3 | 16.13; two of them are pinned as cases so that the set does not hide them |
| R-22 | This section was checked with a copy of the rule, not with the product | T-22 writes every case first. A case the rule cannot meet is reported, not bent |
| R-23 | A-14 changes the duplicate question of the payment form of F-005, which is Done | It only asks more often and the confirmation is unchanged; its integration tests run in the same CI; the Manager is told in the handoff note |
| R-24 | The SQL function and the Java class for the key are two copies of one rule | One test compares them on a list; the function is four lines |
| R-25 | Stored lines that are "Matched" today by a text that the new rule asks about | They are open lines, so the next matching (E11, and before every run) gives them the new answer; a recorded line is not touched. The feature has not been released |

## 17. Answers of 2027-01-02 (architect), fifth round: a wing named beside a label or a remembered payer (deviation 55), the stored key (deviation 51), the deviations 52 to 56

Asked by `03-dev-notes.md` sections 38 to 46. This section goes before 16.4, 16.5, 16.9 and 16.12 where they differ; the places are marked **[17.n]** there. Everything in 17.1 is designed, not built. **Section 18 goes before 17.1 where they differ; the places are marked [18.n] here.**

**What was run for it:** the matcher of the product at commit `85f68e22`, over 150 of the 151 made-up lines of 17.1 and some forty beside them, in a throw-away test that was deleted again (the working tree was clean afterwards). Every "today" in 17.1 is what that run gave, except one line that is marked. **The answers "after" are mine, read from the rule, and not run:** T-28 writes them as tests first. The code of `SureSigns`, `LineTexts`, `LineMatcher`, `FlatWords`, `ReferenceKey` and V45 was read; every query on a reference was searched. No real statement was seen (Q12).

### 17.1 Deviation 55: a text that names another wing asks, in every written form (A-19)

**Decision: it must ask.** `B-WING A-301` recorded for A-301 is the fault this rework was meant to end: the text names two places and HSP takes one. The developer was right not to build it without a row.

**The cause** is my row O-3 of 16.5: it knew "spaces or one dot" between the letter and the word, and only a single letter or a number as the name of a wing. That is a list of forms again. Found with it, all confirmed by the run:

| #   | Relative | Example, matched today |
| --- | -------- | ---------------------- |
| 1   | A sign between the name and the wing word | `B-WING A-101`, `WING-B A-101`, `WING: B A-101`, `B/WING A-101`, `WING (B) A-101` |
| 2   | `NO` between | `BLDG NO B A-101`, and behind a remembered payer `TOWER NO 7` |
| 3   | Glued | `BWING A-101`, `TOWER2 A-101`, `2WING 1-101` |
| 4   | A wing of several letters | `WEST WING B-302`, `SHOP WING WEST-7` |
| 5   | A wing word that is on no list | `BLK B A-101`, `TWR B A-101`, `A-101 बी विंग`. **No Hindi or Marathi wing word is on a list today,** in Latin or in Devanagari letters |
| 6   | **New, not in deviation 55:** a remembered payer writes his own number with the wing of another flat that has this number | `…/sunita@bank/302 B`, `302-B`, `302/B`, `302B`, `B. 302` are matched to A-302, although B-302 is a live flat. The exception of O-2 ("his own number names nobody") lets it through |
| 7   | The other side: **the same wing asks today** in some forms | `B-302 B WING`, `A-101 A-WING` (W-3 e), `1-WING 1-101`, `TOWER-1 FLAT 1-101` (U-3 g), `…/sunita@bank/A WING 302` (the number 302 is read as the name of a wing) |

**Words**

| Word | Meaning |
| ---- | ------- |
| **Wing name** | A word of the rest that is (a) a single letter; (b) a number, unless it is the number of another live flat that is not also a wing (that one names the flat, O-2); the number of F itself is a wing name, except when the wing of F stands on the other side of the same wing word (`A WING 302`) **[18.5: corrected, deviation 57]**; (c) the wing of a live flat, of any length (`T1`, `WEST`); (d) a word of one to three characters that holds a letter outside `A` to `Z` (`बी`, `ए`): HSP cannot read it |
| **Beside** a word of `wingWords` | **[18.1: any characters that are neither letters nor digits, no list of signs]** On its left or on its right, with nothing between but spaces and the signs `- . : / # ( ) [ ] _ =`; on the right also one word `NO` or `NUMBER`. A removed piece and the place of a label of F end the way |
| **Glued** | One word that is a word of `wingWords` with the wing of a live flat or a number directly in front of it, or a number directly behind it: `BWING`, `WESTWING`, `2WING`, `TOWER2` |

`wingWords` gets ten more entries, guesses like the others (L-4): `BLK`, `BLD`, `TWR`, `IMARAT`, `विंग`, `ब्लॉक`, `बिल्डिंग`, `इमारत`, `टॉवर`, `टावर`. `labelWords` does not change.

**The rule.** Four rows of section 16 are read so from now on:

| Row | New text |
| --- | -------- |
| **O-3** (16.5) | **[18.1: O-4 stands beside it: every wing word must be explained]** A word of `wingWords` in the rest has a wing name **beside it or glued to it** that is not the wing of F (letters without upper and lower case); or the single letter of W-3 (e) stands behind a candidate of F. As before: no suggestion, F gets `TEXT_NOT_CLEAR`, and it holds for a remembered payer too |
| **O-2** (16.5), its exception | **[18.1: written anew]** The own number of a remembered payer names nobody, **unless the wing of another live flat that has this number stands directly before or behind it** (between them only spaces and at most one of `-`, `/`, `.`), or is glued behind it. Then it names that flat, with `FLAT_NUMBER` |
| **U-3 (g)** (16.5) | The wing of F, **beside** a word of `wingWords` or **glued** to it, in the same meaning as in O-3 |
| **W-3 (e)** (16.4) | Not applied when the letter is the wing of the flat of this candidate **and** a word of `wingWords` stands beside the letter on its other side (`B-302 B WING`). `B-302 B` alone still asks |

**The same wing stays sure.** `B WING B-302`, `B-WING B-302`, `WING: B B-302`, `BWING B-302`, `…/sunita@bank/302 A-WING` are matched today and stay so. Thirteen lines of the table below that name only the own wing ask today and are matched afterwards. **This is the one place of this section that gives sureness; every other row only takes it away.** It is narrow on purpose: the name must be the wing of F itself, and a wing word must stand beside it. `B-302 B` and `A-101 A` (a letter without a wing word) keep asking.

**One method in `SureSigns`** finds the wing names of a wing word; O-3 and U-3 (g) both use it. `LineTexts`, `LineMatcher`, `FlatWords`, the contract, the database and the texts do not change.

**The made-up lines, with their answers.** Societies of `match-cases.json`: **Y** = `yard` (A-101, A-102, A-302, B-101, B-302, C-5, C-12, C-101, C-302), **N** = `numbers`, **D** = `digits`, **O** = `odd` (wings A, B, T1, SHOP, WEST, 1). `<p>` = `UPI/CR/<r>/SUNITA/ABCD/sunita@bank/`, remembered for A-302; `<r>` is a made-up reference. **ASK** = "Check" or "No match", **M** = Matched to the flat of the label or of the payer.

| Group | Today | After | Lines |
| ----- | ----- | ----- | ----- |
| Another wing before the label (Y) | ASK | ASK | `B.WING A-101`, `WING B A-101`, `(B WING) A-101`, `BLDG. B A-101`, `TOWER 2 A-101`, `PHASE-2 A-101`, `TOWER NO 2 A-101` |
|       | **M** | **ASK** | `B-WING A-101`, `BWING A-101`, `B_WING A-101`, `B/WING A-101`, `WING-B A-101`, `WING: B A-101`, `WING:B A-101`, `WING - B A-101`, `WING NO B A-101`, `WING (B) A-101`, `B-BLOCK A-101`, `BLOCK-B A-101`, `TOWER-B A-101`, `BLDG-B A-101`, `BLDG NO B A-101`, `TOWER2 A-101`, `2TOWER A-101`, `BLK B A-101`, `TWR B A-101`, `BLD B A-101` |
| Another wing behind the label (Y) | ASK | ASK | `A-101 WING B`, `A-101 TOWER B`, `A-101 BLDG B`, `A-101 B-WING`, `A-101 B BLOCK`, `A-101 TOWER-2`, `A-101/B-WING`, `A-101 K WING` |
|       | **M** | **ASK** | `A-101 WING-B`, `A-101 WING: B`, `A-101 TOWER-B`, `A-101 BLDG-B`, `A-101 BWING`, `A-101 TOWER2`, `A-101, B-WING`, `A-101 K-WING`, `A-101 WING (B)`, `A-101 BLOCK NO. B`, `A-101 बी विंग`, `बी विंग A-101`, `A-101 विंग B`, `A-101 IMARAT B`, `A-101 ए विंग` (the own wing in Devanagari, which HSP cannot read; "today" read in the code, not run) |
| A remembered payer, another wing (Y) | ASK | ASK | `<p>B.WING`, `<p>WING B`, `<p>B BLOCK`, `<p>TOWER B`, `<p>BLDG B`, `<p>TOWER 2`, `<p>302, B WING`, `<p>B-WING 302` |
|       | **M** | **ASK** | `<p>302 B-WING`, `<p>B-WING`, `<p>BWING`, `<p>WING-B`, `<p>WING: B`, `<p>B-BLOCK`, `<p>TOWER-B`, `<p>BLDG-B`, `<p>BLDG NO B`, `<p>TOWER-2`, `<p>TOWER2`, `<p>TOWER NO 7`, `<p>BLK B`, `<p>बी विंग`, `<p>B विंग`, `<p>ब्लॉक B` |
| A remembered payer, his number with the wing of another flat (Y) | **M** | **ASK** | `<p>302 B`, `<p>302-B`, `<p>302/B`, `<p>302B`, `<p>B. 302`, `<p>B.302`, `<p>302 B SHARMA` |
| Wings that are numbers, another wing | ASK | ASK | N: `2 WING 1-101`, `2-WING 1-101`, `WING-2 1-101`, `TOWER-11 1-101`, `3-WING 1-101`. D: `13 WING 1-302` |
|       | **M** | **ASK** | N: `TOWER2 1-101`, `2WING 1-101`. D: `TOWER2 1-302` |
| Wings of several letters, another wing (O) | ASK | ASK | `T1 WING WEST-7`, `WING-T1 B-302` |
|       | **M** | **ASK** | `SHOP WING WEST-7`, `WEST WING B-302`, `WEST-WING B-302`, `B-302 WEST WING`, `B-302 WING WEST`, `WESTWING B-302`, `T1TOWER B-302` |
| The same wing, or no wing at all | M | M | Y, B-302: `B WING B-302`, `B-WING B-302`, `WING-B B-302`, `WING: B B-302`, `BWING B-302`, `WING B B-302`, `TOWER-B B-302`, `B-302 WING B`, `B-302 WING-B`, `B-302, B WING`, `B-302 BWING`. Y, A-101: `A-WING A-101`, `WING-A 101`, `A-101 WING A`, `A-101 GREEN TOWERS`, `SWING A-101`, `A-101 TOWER VIEW` **[18.2: asks]**. Y, A-302: `<p>A WING`, `<p>A-WING`, `<p>302 A-WING`, `<p>WING A`, `<p>302 A`, `<p>302A`, `<p>302 K` **[18.2: asks]**. N: `1 WING 1-101`, `TOWER1 1-101`. D: `WING 1 1-302`. O: `WEST WING WEST-7`, `WEST-WING WEST-7`, `WEST-7 WING WEST` |
|       | **ASK** | **M** | Y: `B-302 B WING`, `B-302 B-WING`, `A-101 A WING`, `A-101 A-WING`, `<p>A WING 302`, `<p>302 WING A`, `<p>A-302 A WING`. N: `1-WING 1-101`, `TOWER-1 FLAT 1-101`, `WING: 1 1-101`, `TOWER NO 1 FLAT 1-101`, `1-101 TOWER-1`. D: `1-WING 1-302` |
|       | ASK | ASK | Y: `B-302 B`, `A-101 A`, `<p>A-302 B WING` |
| Limits, pinned (L-6, L-7) | M | M | Y: `A-101 WINGB`, `<p>WINGB`, `B A-101`, `<p>B`. O: `WEST B-302`, `EAST WING WEST-7` |

**Counts:** 151 lines. 68 are matched today and must ask; 34 ask and keep asking; 30 are matched and stay so; 13 ask today and are matched afterwards; 6 pin a limit. Of the 68, 61 name another wing and 7 another flat by the payer's number.

**No older answer changes** (read, not run): the only lines of both sets that hold a wing word and are matched are 383, 384, 404 and 432; each names the own wing or is a label. Line 63 of the tester keeps asking. If the tests of T-28 show another line whose state changes, it goes back to the architect.

**Limits that stay, named:**

| #   | Limit | Why it stays |
| --- | ----- | ------------ |
| L-6 | A letter glued **behind** a wing word (`WINGB`) is not read | `TOWERS`, `BLOCKS`, `WINGS` are plain words; in a society with a wing S every text with the name of a building would ask. A number glued behind is read |
| L-7 | **[18.4: narrower]** A wing named **without a wing word** before a label (`B A-101`, `WEST B-302`), and a wing word beside a plain word that is no wing of the society (`EAST WING`, `GREEN TOWER`) | The first is an initial or a name (16.5); the second is the name of a building. HSP does not know names. T-19 looks at both |
| L-8 | A wing word in Devanagari with a short word beside it asks also when that word is the own wing (`A-101 ए विंग`) | HSP does not read letters of one script as those of another. The safe side; for the native reader (L-4, B-024) |

### 17.2 Deviation 51: the key in a stored generated column: confirmed (A-20)

**Confirmed. V45 stays as built.** My sentence "no column" in 16.9 and 16.12 and the row "A stored column" of ADR-020 are corrected (remark in the ADR). What I had refused was a column that code fills and that needs a backfill; this one is made by the database, changes no stored value and cannot differ from the reference.

| Checked | Result |
| ------- | ------ |
| The claim about leakproof functions | **Right for PostgreSQL 16.** Under row level security a condition of the asker may be used as an index condition, before the policy is checked, only when every function in it is leakproof. `hsp_reference_key(reference) IN (…)` holds our function, so an index over it is not used for the role of the application; `reference_key IN (…)` holds only the comparison of two texts, which is leakproof. A function is marked leakproof by a superuser only, and the owner of the tables is none (ADR-019). The developer's test shows the plan for the role of the application with row level security on. The other way, a function that goes round row level security, is refused for his reason |
| Who may compute the key | The function runs with the rights of its caller, reads no table and answers from its argument alone: whoever calls it learns nothing he did not pass in. `EXECUTE` is taken from `PUBLIC` and given to the role of the application, which needs it because the column is computed with the rights of whoever writes the row. The column is part of its table, so the rights and the policy of the table cover it. The same as `hsp_natural_key` of V42 |
| Typed before read | Right: `coalesce(reference_typed, reference)` is the "used reference" of 16.9 and of the entity and the matcher. A typed reference is stored only when it differs from the read one, so a corrected line is found under what the person typed and no longer under what the bank printed; that is what the correction means |
| The three dropped indexes | **Unused, confirmed by a search of every query.** Equality on a reference exists only through the key (`PaymentRepository`, three queries of `StatementLineRepository`). The two searches by a part of the text (`PaymentQueryService`, `StatementQueryService`) use `LIKE` with a sign in front, which those indexes never served. No SQL outside the migrations names a reference |
| The release step | V45 writes the table `payment` anew, once, with its indexes, under a lock that stops every read and write; `statement_line` is new with V43 and empty at the first release. Nothing of a row changes. The rule of ADR-019 and of the README for V42 holds: the server is stopped while `migrate` runs, free disk of about the size of the table, a longer stop from about a million payments on. The README says it in one sentence under the heading of the Phase 1 fix round; **T-31 moves it into a release note of F-012.1** |

**One rule that follows, for whoever changes the key later:** the database does not compute stored values again when a function is replaced. `hsp_reference_key` is never changed in place; a new rule is a new migration that takes the two columns away and adds them again (the tables are written anew once more), together with `ReferenceKey` and `ReferenceKeyIT`. T-31 writes this sentence into the registry row of `ReferenceKey`.

### 17.3 The other deviations, and the signs of lines 189 and 190

| #   | Decision |
| --- | -------- |
| 52  | **Confirmed.** The form without zeros is taken out only when six or more characters are left. Taking less out leaves more in the text, so it can only ask more; P-4 of 16.3 is read so |
| 53  | **Confirmed.** A sign that no row allows in front of a short label asks; that is A-13 itself. `MAINT "A-101"` is no short label and stays matched |
| 54  | **Accepted.** `TEXT_NOT_CLEAR` beside two suggested flats is true and no state depends on it. U-3 and U-5 of 16.5 are read so |
| 56  | **Accepted.** T-26 as a commit of its own, pushed with T-23 and T-25; the run of the last commit is green |
| 189 | `A101+A102`: **accepted.** "Check" as before. A-101 is the label, A-102 is suggested by its number, because `+` may stand behind a label and not in front of one (W-2) |
| 190 | `A-101/A-102`: **accepted.** "Check" as before, A-101 first, then A-102, then B-102 by the number (W-3 d). The third suggestion is weak and records nothing; to leave it out when the number is the end of a label that stands there is cosmetic and not part of this round |

### 17.4 Correction of section 16: the split of the 124 lines

**Yes.** The table of 16.8 holds 90 lines that must ask, 32 that a person calls sure and 2 limits, as the product counts. The two sentences in 16.1 and at the end of 16.8 said "88, 34, 2": they were written before three of my answers were corrected and not counted again. Both are corrected in place. No answer and no other count changes.

### 17.5 Tasks and tests

For the developer, in this order. **Tests first and red, then the change;** T-28 and T-29 are pushed together. A line that the rule of 17.1 cannot meet goes back to the architect, it is not bent.

| Task | What | Serves | Tests that must exist first |
| ---- | ---- | ------ | --------------------------- |
| **T-28** | Tests only. (1) The 151 lines of 17.1 as new cases of `match-cases.json` from 471 on, in groups with kinds that `MatchSetCoverageTest` demands, the full expected answer written by hand; the note of the file says that no older answer changed. (2) `OnlySaferTest`: the pieces ` B-WING`, ` WING-B`, ` WING: B`, ` BWING`, ` TOWER-B`, ` BLK B` and their mirrors in the kind that never matches unless B is the wing of the flat; `WING-`, `B-WING ` and `WING NO ` among the hostile texts. (3) A test that each of the 13 lines that become sure stops being sure when the letter or number is changed to another wing | AC-12.1, AC-12.3 | These are the tests; 68 lines red |
| **T-29** | A-19: the four rows of 17.1 in `SureSigns`, one method for the wing names; ten words in `statement-words.json` | Deviation 55; AC-5.2, AC-5.3, AC-12.1 | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest` green |
| **T-30** | Through the server, in `StatementSureSignIT`: `B-WING A-301`, `<p>302 B-WING` and `<p>302 B` are uploaded with sure lines; only the sure ones are ticked, one press records only them | AC-12.1 | Red before T-29 |
| **T-31** | `03-dev-notes.md`; README: a release note "F-012.1 (V43 to V45)" with the sentence of 17.2 about the table of the payments, taken out of the note of the Phase 1 fix round; the registry row of `ReferenceKey` with the rule of 17.2; the count of AC-12.2 again | | |

About one day. No address, no field, no migration, no text and no screen changes. The mapping of the 77 criteria (12.2) is unchanged.

**For the tester at the re-check,** beside the points of 16.14: the lines from 471 on read blind, first the 13 that become sure; own forms of a wing that this section does not list.

### 17.6 Questions and risks that are new

Defaults applied, product owner to review. **None blocks:** Q41, Q42 and Q44 only ask the Treasurer more often.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q41 | A text with a sure label or a remembered payer names another wing, in any written form (`B-WING`, `WING: B`, `BWING`, `TOWER2`) | Ask (A-19) | Matched to the label or the remembered flat, also when the money is for the other wing |
| Q42 | A remembered payer writes his flat number with the wing of another flat that has this number (`302 B`, and B-302 exists) | Ask | Matched to his own flat; wrong when he pays for the other one |
| Q43 | The text names the wing of the label itself (`B-302 B WING`, `TOWER-1 FLAT 1-101`) | Sure. 13 made-up lines that ask today are matched | They keep asking: safe, and a payer who writes his wing in words is asked every month |
| Q44 | Wing words in Hindi and Marathi (`विंग`, `ब्लॉक`, `इमारत`, `IMARAT`) and short forms (`BLK`, `TWR`, `BLD`): guesses without a native reader | On the list; a short word in Devanagari beside one always asks | Not on the list: `A-101 बी विंग` is matched to A-101 |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-26 | The rule for a sure sign was found incomplete a fifth time, and again by a form nobody had listed. O-3 was the last row that named forms instead of a class; other rows may still hide one | O-3 now names a class (a wing name beside or glued to a wing word). The tester reads the new lines blind and writes own forms. L-6 to L-8 are named and pinned. Nothing is recorded without a press, and a remembered payer does not depend on the text |
| R-27 | 17.1 gives sureness in one place (the own wing beside a wing word) | Narrow condition, 13 lines, and a test that each stops being sure with another wing (T-28) |
| R-28 | The answers "after" of 17.1 are read from the rule, not run | T-28 writes every line first; a line the rule cannot meet is reported, not bent |
| R-29 | V45 writes the table of the payments anew at the release | The server is stopped for the step (ADR-019); release note by T-31; tested on a filled database by the developer |
| R-30 | A stored key does not follow a changed function | The rule of 17.2, in the registry |

## 18. Answers of 2027-01-02 (architect), sixth round: a wing word must be explained, a letter beside the own number asks (deviation 59), the deviations 57, 58 and 60

Asked by `03-dev-notes.md` sections 47 to 53. This section goes before 17.1 where they differ; the places are marked **[18.n]** there. Everything in 18.1 is designed, not built. **It is meant as the last change of this rule before the tester's re-check:** a further rare form goes to the backlog or waits for real statements (T-19), unless it is Critical or Major.

**What was run for it:** the matcher of the product at commit `e359b586`, once as it is and once with the two rows of 18.1 put into `SureSigns` for the run, over all 695 lines of both sets and 100 own lines (18.2). The change and the throw-away test were taken out again; the working tree was clean afterwards. **Every "today" and every "after" of 18.2 is what these two runs gave,** with one difference that is named in 18.2. With the rows in, `OnlySaferTest` (all its tests) and `TesterLinesTest` were green and `LineMatcherSetTest` was red for the lines named in 18.2 and no other. No real statement was seen (Q12).

### 18.1 Deviation 59: the rule for wings is turned round (A-21)

**Decision: the proposal is confirmed, with two changes.** The developer is right: (a) and (b) of deviation 59 are the fault of deviation 55 with one more sign, and my 17.1 was a list again (of signs, and of what may be the name of a wing). As A-13 did for labels, the rule no longer says what must ask; it says what may stand there.

**Words**

| Word | Meaning |
| ---- | ------- |
| **Beside** | Two words are beside each other when nothing stands between them but characters that are neither letters nor digits, **whichever and however many**. No list of signs. As before, a removed piece (a bill number, a UPI ID, a telephone number, a short form, the mark of a cut text) and the place of a label of F end the way, and on the right of a wing word one word `NO` or `NUMBER` may stand between. This one meaning holds for O-3, O-4, U-3 (g), W-3 (e) and O-2 |
| **Glued** | As in 17.1, unchanged |
| **Neighbour** of a number | The nearest word on its left and the nearest on its right, beside it, where words of `labelWords` are passed over, however many (`302 FLAT NO B`) |

**The rule.** One row is new, one is written anew; O-3, U-3 (g) and W-3 (e) of 17.1 stay and only read "beside" in the new meaning.

| Row | Text |
| --- | ---- |
| **O-4** (new, 16.5) | A word of `wingWords` stands in the rest as a whole word and is **not explained**. It is explained only when (1) the wing of F stands beside it, on its left or on its right, or (2) a whole label of F that begins with the wing of F stands beside it on its right (`WING A-101`, `BLOCK C 5`, `WING NO A-101`). Nothing else explains it: not a label of F on its left (`A-101 WING`), not a plain word (`TOWER VIEW`, `TOWER TWO`), not a number. F gets `TEXT_NOT_CLEAR`, no flat is suggested by it, and it holds for a remembered payer too. A flat without a wing explains no wing word |
| **O-2** (16.5), its exception | The own number of a remembered payer names nobody **only when neither neighbour is** (1) the wing of another live flat that has this number: then it names that flat with `FLAT_NUMBER`, as today, and adds nothing else; or (2) any other single letter, or a short word of 17.1 (d), that is not the wing of F: then F gets `TEXT_NOT_CLEAR`. One letter directly in front of or behind the number in one word counts the same (`302K`, `K302`); `302B` with a live B-302 stays as it is. The own wing never asks (`302 A`, `302, A`, `302A`) |

**The two changes to the proposal.** (1) A label of F directly behind a wing word explains it. Without this `WING A 101` and `BLOCK C 5` would ask, which are matched since section 16 and are the most usual way to write a wing word. (2) In (b) "a single letter" means every letter, also one that is no wing of the society (`302 K`, `302 D`): HSP cannot know that D-302 does not exist outside its own data, and a list of "letters that are wings" would be the next list.

**What stays from 17.1.** The definition of a wing name, the glued forms, the ten words of Q44, and the place that gives sureness (the own wing beside a wing word). Because "beside" no longer names signs, that place is met in more written forms: `B-302 B, WING` and `TOWER, 1 FLAT 1-101` ask today and are sure afterwards. No line of the two sets is one of them. It is the same narrow condition as Q43, and `OnlySaferTest` stayed green with it.

**One method** says whether a character may stand between; the constant with the signs goes. `LineTexts`, `LineMatcher`, `FlatWords`, `statement-words.json`, the contract, the database, the texts and the screens do not change. The time of the search must still grow with the length of the text and not with its square, also over a long run of signs and of label words.

### 18.2 What it costs, and the made-up lines with their answers

**In the two sets (695 lines):**

| What | Count |
| ---- | ----- |
| Lines matched to a wrong flat | 0, as before |
| Lines whose state changes | **2, both from matched to "Check":** 586 `A-101 TOWER VIEW` (O-4) and 593 `<p>302 K` (O-2). Both are in the group "the same wing, or no wing at all" of 17.1; their answers are rewritten by T-32 |
| Lines that ask today and are sure afterwards | 0 |
| Lines whose signs change, state "Check" as before | 2: 527 `<p>302, B WING` and 528 `<p>B-WING 302` now also suggest B-302 (O-2) |
| The 470 older lines of `match-cases.json` and the 74 of the tester | **nothing changes,** no state and no sign. AC-12.2 stays at 126 of 135 (93 %, the finding of 16.7) |
| Matched lines that hold a wing word | older lines 4 of 14, unchanged; cases 471 to 621: 36 of 110 before, 35 after; tester 0 of 3 |

**The one difference between the run and this design:** in the run the cases 545 to 551 (`<p>302 B` and its forms) also got `TEXT_NOT_CLEAR` on A-302. O-2 above says "adds nothing else" so that their answers stay as written. Read, not run in this form; T-32 shows it.

**The 100 own lines.** Societies and `<p>` as in 17.1 (**Y** = `yard`, **N** = `numbers`, **O** = `odd`; `<p>` is a payer remembered for A-302). **ASK** = "Check" or "No match", **M** = matched to the flat of the label or of the payer. 46 are matched today and ask afterwards, 44 are matched and stay so, 8 ask and keep asking, 2 ask today and are sure afterwards.

| Group | Today | After | Lines |
| ----- | ----- | ----- | ----- |
| Another wing, another sign or a word between (deviation 59 a, c) | **M** | **ASK** | Y: `WING, B A-101`, `WING "B" A-101`, `A-101 WING*B`, `WING NAME B A-101`, `BLOCK IS B A-101`, `<p>WING, B`, `<p>WING NAME B`. O: `WEST, WING B-302`, `WING "WEST" B-302` |
|       | ASK | ASK | N: `TOWER, 2 1-101` |
| The name of a wing written as a word (deviation 59 d) | **M** | **ASK** | Y: `A-101 TOWER TWO`, `A-101 TOWER II`, `<p>TOWER TWO`, `<p>TOWER II`, `<p>2ND TOWER`, `<p>SECOND TOWER`. N: `TOWER TWO 1-101`, `TOWER II 1-101` |
| A remembered payer, his number with the wing of another flat (deviation 59 b) | **M** | **ASK** | Y: `<p>302,B`, `<p>302 (B)`, `<p>302_B`, `<p>302 -- B`, `<p>B:302`, `<p>302 FLAT B`, `<p>302 FOR B`, `<p>302 NO B`, `<p>302 MAINT FOR DEC B` |
|       | ASK | ASK | Y: `<p>302 B`, `<p>B 302`, `<p>302 C` |
| **Price 1:** a remembered payer, his number with a letter that is not his wing | **M** | **ASK** | Y: `<p>302 K`, `<p>302K`, `<p>K302`, `<p>302-K`, `<p>K 302`, `<p>302 D`, `<p>302 K SHARMA`, `<p>302 MAINT K`, `<p>302 बी` |
| **Price 2:** a wing word in the name of a building or in a plain phrase | **M** | **ASK** | Y: `A-101 TOWER VIEW`, `A-101 GREEN TOWER CHS`, `GREEN TOWER CHS A-101 MAINT`, `<p>GREEN TOWER MAINT`, `<p>302 GREEN TOWER`, `A-101 EAST WING`, `A-101 BUILDING FUND`, `<p>BUILDING FUND`, `A-101 WING`, `MAINT A-101 TOWER`. N: `1-101 TOWER VIEW` |
|       | ASK | ASK | Y: `<p>302 WING`, `<p>TOWER 302` (the own number beside a wing word, deviation 57) |
| Must stay sure | M | M | Y, A-101: `WING A-101`, `WING NO A-101`, `BLOCK A 101`, `TOWER A-101 MAINT DEC`, `A WING A-101`, `WING, A A-101`, `WING "A" A-101`, `A-101 WING*A`, `A-101 WING, A`, `A-101 MAINT DEC 2026`, `A-101 GREEN TOWERS`, `SWING A-101`, `A-101 TWO`. Y, B-302: `B-302 B WING`. Y, A-302: `<p>302`, `<p>302 A`, `<p>302, A`, `<p>302 (A)`, `<p>302/A`, `<p>302 FLAT A`, `<p>302 A WING`, `<p>A WING 302`, `<p>WING, A`, `<p>302 MAINT DEC`, `<p>MAINT DEC`, `<p>302 SHARMA`, `<p>302 MAINT SHARMA`, `<p>302 TWO`, `<p>A-302`, `<p>A-302 MAINT`, `<p>FLAT 302`, `<p>FLAT NO 302 JAN`, `<p>GREEN TOWERS MAINT`. N: `TOWER 1 FLAT 1-101`. O: `WEST WING WEST-7` |
| The own wing beside a wing word, another sign | **ASK** | **M** | Y: `B-302 B, WING`. N: `TOWER, 1 FLAT 1-101` |
| Limits, pinned (18.4) | M | M | Y: `BLCK B A-101`, `<p>BLCK B`, `BLOCKNO B A-101`, `A-101 WINGB`, `B A-101`, `<p>B`, `2ND TOWER A-101`. O: `EAST WING WEST-7`, `WEST B-302` |
| Asked before for another reason | ASK | ASK | Y: `A-101 B TOWERS` (W-3 e). O: `WING "WEST" WEST-7` (W-2) |

### 18.3 The name or address of the society on a line

**What the rule does.** A line that holds a wing word as part of a name (`GREEN TOWER CHS`, `PHASE 2`, `BUILDING FUND`) asks, unless the own wing stands beside that word. A remembered payer who writes such a name every month is asked every month; his flat is still suggested first, and one tick records it. `GREEN TOWERS` (the plural is no wing word) stays sure.

**If a bank printed such a name on every line,** every line of that society would ask. The feature would not be useless, but it would lose what it is for there: it would still read the file, find the flat, skip what is recorded and record after a tick, and nothing would be ticked for the Treasurer. **Whether any bank does this is not known.** In a statement of the society's own account the text names the payer and his remark, not the receiver; no real statement was seen (Q12).

**The limit, named (Q47).** T-19 counts on the two real statements the lines that ask **only** because of O-4. More than one in ten of the lines that are sure without O-4: backlog **B-149** is built before the sign-off of the feature, and the Manager is told. At or below it, B-149 stays in the backlog. B-149 in one sentence: a wing word that stands in the text with the same neighbouring word as in the stored name or address of the society is explained, unless a wing name stands beside it; that is data HSP holds, not a list. It is not built now because it needs the name of the society in `MatchFacts` and a new read, and nobody knows yet whether it is needed.

### 18.4 The limits that remain after this

| #   | Limit | Why it stays |
| --- | ----- | ------------ |
| L-6 | A wing word inside a longer word is read only as 17.1 says (a wing of the society or a number in front, a number behind): `WINGB`, `BLOCKNO B`, `TOWERS` are plain words | Unchanged. The plural of every wing word is a plain word |
| L-7 | **(a) A wing without a wing word:** `B A-101`, `<p>B`, `WEST B-302`, `A-101 TWO`, `<p>302 TWO` are matched. **(b) A wing word directly in front of the whole label of F** is the word of that label; a plain word in front of it is not read: `EAST WING WEST-7` and `2ND TOWER A-101` are matched, and so is `GREEN TOWER A-101` (read from the rule, not run). **[18.1: the rest of the old L-7, a wing word beside a plain word anywhere else, asks now]** | (a) A single letter beside a name is an initial, and bank texts are full of initials; HSP cannot tell them apart without a wing word. (b) The bank prints the name of the payer in front of his remark (`SHARMA/WING A 101`): to ask there would take away the most usual sure form, for a wing that the society does not have |
| L-8 | A wing word in Devanagari with a short word beside it asks also when that word is the own wing | Unchanged (L-4, B-024) |
| L-9 | **A misspelt or unknown wing word** (`BLCK B`, a word of another language that is not in `wingWords`) is a plain word; the letter beside it is read as in L-7 (a) | HSP cannot know that a word it does not know means "wing". **No list of misspellings.** A word that real statements show goes into `wingWords` (T-19) |
| L-10 | The prices of 18.2: a wing word in a name or plain phrase, and a letter that is no wing beside the own number of a remembered payer, ask | The safe side. Measured at T-19; B-149 for the first |

As before: the rule is proven on made-up lines only (L-1 to L-5), nothing is recorded without a press, and the text of every line is on the screen beside the tick.

### 18.5 The deviations 57, 58 and 60

| #   | Decision |
| --- | -------- |
| 57  | **Confirmed, the developer's reading is right and my half-sentence was wrong.** Corrected in the row "Wing name" of 17.1: (b) reads "a number, unless it is the number of another live flat that is not also a wing (that one names the flat, O-2). The number of F itself is a wing name, except when the wing of F stands on the other side of the same wing word (`A WING 302`)". So `C-5 TOWER 5`, `A-102 TOWER 102` and `<p>TOWER 302` ask. With O-4 they ask for a second reason; the sentence "only the own wing beside a wing word gives sureness" holds without exception |
| 58  | **Confirmed.** `BWING` is read only in a society that has a wing B; the piece ` BWING` of `OnlySaferTest` must ask only there, and the sentence of T-28 is read so |
| 60  | **Accepted.** `C-5 C WING` keeps asking (W-5, a short label and a letter behind it). Safe; pinned by one line in T-32, no change |

### 18.6 Tasks and tests

For the developer, in this order. **Tests first and red, then the change;** T-32 and T-33 are pushed together. A line that the rule of 18.1 cannot meet, or a line of the older 470 or of the tester whose state changes, goes back to the architect; it is not bent.

| Task | What | Serves | Tests that must exist first |
| ---- | ---- | ------ | --------------------------- |
| **T-32** | Tests only. (1) The lines of 18.2 as cases of `match-cases.json` from 622 on, the full expected answer written by hand, in kinds that `MatchSetCoverageTest` demands (the two lines that become sure in a kind of their own, exactly twice; the limits of 18.4 in a kind of their own); a line that is already a case is not written twice; `C-5 C WING` (deviation 60) is one more. (2) The answers of 586 and 593 become "Check" with `TEXT_NOT_CLEAR`, 527 and 528 also suggest B-302; the note of the file names these four and says that no other older answer changed. (3) `OnlySaferTest`: the pieces ` WING, B`, ` WING "B"`, ` WING*B`, ` TOWER TWO`, ` TOWER VIEW` and their mirrors never leave a line sure unless the own wing stands beside the wing word; **made by a loop, not written out:** `WING<sign>B` beside a sure line of A-101 and `<p>302<sign>B` ask for every sign of a set of at least thirty, with signs outside ASCII and runs of two and three signs; `<p>302<sign>A` stays matched for the same set. (4) Each of the two lines that become sure asks with every other wing. (5) The test of the time, with a long run of signs and of label words | AC-12.1, AC-12.3 | These are the tests; 46 lines red |
| **T-33** | A-21: O-4 and the new O-2 in `SureSigns`; one method for "may stand between", the constant of signs removed; the Javadoc of the wing names says what deviation 57 decided. No word is added to `statement-words.json` | Deviation 59; AC-5.2, AC-5.3, AC-12.1 | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest` green |
| **T-34** | Through the server, in `StatementSureSignIT`: `WING, B A-301`, `A-301 TOWER TWO` and `<p>302,B` are uploaded between sure lines; only the sure ones are ticked, one press records only them | AC-12.1 | Red before T-33 |
| **T-35** | `03-dev-notes.md` with the counts made with the product (18.2 again, AC-12.2); the registry row of `SureSigns`. B-149 is not built | | |

Under one day. No address, no field, no migration, no text and no screen changes. The mapping of the 77 criteria (12.2) is unchanged: AC-5.2, AC-5.3 and AC-12.1 to AC-12.3 are served by T-32 to T-34.

**For the tester at the re-check,** beside the points of 16.14 and 17.5: the cases from 622 on read blind, first the two that become sure; own forms of a wing with signs and words that this section does not use; the prices of 18.2 judged as a person who does the ticking.

### 18.7 Questions and risks that are new

Defaults applied, product owner to review. **None blocks:** each only asks the Treasurer more often.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q45 | A text with a sure label or a remembered payer holds a wing word without the own wing beside it (`TOWER TWO`, `WING, B`, and also `TOWER VIEW`, `BUILDING FUND`, `GREEN TOWER CHS`) | Ask (O-4) | Matched as today; HSP would again need a list of what may name a wing, and `TOWER TWO` beside A-101 is recorded for A-101 |
| Q46 | A remembered payer writes his flat number with a single letter that is not his wing and not the wing of a flat with this number (`302 K`, `302 D`) | Ask | Matched to his own flat, also when he means a flat that HSP does not hold |
| Q47 | From where on the name of a society that holds a wing word is built as an exception (B-149) | When T-19 shows more than one in ten of the otherwise sure lines asking only for this reason | Build it now (about one day more, unmeasured need), or never (such a society ticks every line itself) |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-31 | The rule for a sure sign was found incomplete a sixth time (deviation 59), again by a form outside a list of mine | The wing rule names no sign and no form on the asking side any more: a wing word is explained or the line asks. What is left are lists of words (`wingWords`, `labelWords`); a word that is not on them is limit L-9. The tests are made by a loop over signs, not written out |
| R-32 | The rule asks more, and nobody knows how often on real statements (names of societies with `TOWER`, `BLOCK`, `PHASE`, `BUILDING`) | Two lines of 695 change; the limit of Q47 is measured at T-19; B-149 is sketched |
| R-33 | "Beside" without a list of signs gives sureness to the own wing in more written forms (2 of 100 own lines) | The same narrow condition as R-27; `OnlySaferTest` green in the run; T-32 (4) |

## 19. Answers of 2027-01-02 (architect), seventh round: a remembered payer is a hint and never a proof (SEC-1), how much a file may hold and how long it may be read (SEC-2, SEC-3, SEC-5)

Asked by `05-security-report.md` (round 1, FAIL). This section goes before 5.4, 14, 16.6, 17.1 and 18.1 where they differ; the place is marked **[19.2]** in 5.4. Everything here is designed, not built. **This repository is public: the steps, texts and files of the open weaknesses are not written here.** The developer has them from the coordinator. The tests that show the way are pushed only together with the repair.

**What was run for it:** the matcher of the product at commit `05edd220`, unchanged, over all 930 lines of the three sets and seven own lines, once with the facts as they are and once with every remembered UPI ID taken out of the facts (a throw-away program outside the repository; no file of the repository was changed). Every count of 19.3 is what these two runs gave. The rule of 19.2 itself was not built, so the new answers are read from the two runs, not produced by a changed matcher. Nothing of SEC-2 and SEC-3 was run by me: the laptop was on battery, and the security tester had shown them. No real statement was seen (Q12).

### 19.1 SEC-1: what is wrong, said as a class (A-22)

A sure sign so far came in two kinds. A flat label or a bill number is **what the payer of this line says about this money**; who writes another flat there gives his own money away, and sections 16 to 18 made sure that HSP reads it only when it is whole and clear. A remembered payer is of another kind: **an earlier line decides about a later line**, and the two are tied together by a piece of text. HSP has one text for each line. It cannot tell which part of it the bank wrote and which part the payer wrote: that differs from bank to bank and from one way of paying to another, and no real statement has been seen. So anything HSP takes from a text as "who paid" can have been written by somebody else than the one it names.

**That is the class, and no rule about where a piece stands in the text closes it.** Three narrower rules were looked at and refused:

| Rule | Why it does not close the class |
| ---- | ------------------------------- |
| Learn a payer only from certain places of a text, or not beside a label | It needs to know which part of a text is the payer's. A choice by hand learns too, and there no label says where the remark is. It would be the list of forms that sections 16 to 18 gave up |
| Keep the name of the payer with the UPI ID, and be sure only when both come back | HSP takes the name from the same text. Some banks print no name or cut it; then an honest payer is never sure, and where the bank prints none, both pieces can be written by the payer |
| Be sure only when the text also holds the name of an owner or tenant of the remembered flat | Every resident can change his own name in HSP (the profile, `ProfileService.update`). The name in the books of HSP is not proof either |

What HSP would need is something that only the bank can have written, or something the society has checked (a UPI ID that a resident registered after logging in). It has neither today.

### 19.2 The rule (A-22)

**A remembered payer never makes a line "Matched". It is a hint.** Only what the text of the line itself says for sure (a whole flat label, a live bill number, sections 16 to 18) can make a line "Matched"; only such a line is ticked.

| #   | Rule |
| --- | ---- |
| P-1 | HSP works out its own answer exactly as before (5.4, 16.6, 17.1, 18.1), with the remembered UPI ID as before. **If that answer is "Matched" and `REMEMBERED_UPI` is one of its reasons, it stays "Matched" only when the same line is "Matched" also without any remembered payer.** Then the flat and the reasons are as before (`FLAT_LABEL` or `BILL_NUMBER`, and `REMEMBERED_UPI` beside it) |
| P-2 | Otherwise the line is **"Check"**. Its flats and signs are those that the same line has without any remembered payer (the weak signs of BR-5, or a label with `TEXT_NOT_CLEAR` and what stands beside it), and the flat of the payer gets `REMEMBERED_UPI` in addition. Order: as Y-4, with the flat of the payer first, **except** that a flat whose owner's or tenant's name stands in the text (`NAME`) goes in front of it when the flat of the payer has no `NAME` itself. At most 3, and the flat of the payer is always one of them |
| P-3 | **Everything that takes sureness away today stays.** A remembered payer whose flat is another one than the label or the bill number names still makes the line "Check" (two flats). A text that names another wing or number beside a remembered payer still asks with the same signs as today. No line that asks today is "Matched" afterwards |
| P-4 | **Learning, forgetting and the list do not change.** A payer is learnt from every recorded line of one flat, also after a choice by hand (AC-8.1); several flats, a split, a change of owner or tenant and 24 months work as before (AC-8.3, AC-8.4, AC-8.7); a receipt reversed as a mistake forgets the payer for that flat (AC-8.6, 14.6). What is learnt is only ever a hint, so a wrong entry can suggest a flat and can never tick it |
| P-5 | A choice by hand, "Already recorded", the date, the ticking and the recording are unchanged. A remembered name was never a sure sign (D-10) and stays so. There is no other kind of remembered payer in the code (`PayerKind` has `UPI_ID` and `NAME`) |

**Why at this end only.** P-1 looks at the later line alone. Whatever was learnt before, and however, cannot make it "Matched". So the rule does not need to know how a wrong entry came to be, and it holds for the entries that exist already.

**What a person sees.** The line stands under "Check" with its text, the flat of the payer as a suggestion with the reason "Remembered payer: a hint, not a proof", and, when the text names an owner or tenant of another flat, that flat in front of it. One choice and the usual press record it. The flat is still found for the Treasurer; it is no longer ticked for him.

**Checked against the rule:**

| Question | Answer |
| -------- | ------ |
| HSP was brought to remember, for one flat, a payer who pays for another (SEC-1), by whatever way | It may be learnt as before. The later line of that payer is "Check", never ticked by HSP |
| The Treasurer chose the flat by hand | Learnt as before (AC-8.1), a hint as every other |
| A split, one payer for several flats | `REMEMBERED_SEVERAL`, a weak sign, as before |
| Payers remembered before the repair | The same rule. **No migration, no row is changed or deleted** |
| A reversal as a mistake, a corrected flat | Forgotten for the old flat, learnt for the new one with the next recorded line, as before |
| Can somebody use the rule to spoil the remembered payer of another person? | The rule gives no new way: it reads nothing but the line itself. The old way stays (AC-8.3): who gets a UPI ID recorded for a second flat turns it into `REMEMBERED_SEVERAL` for both. Since a remembered payer is only a hint now, that costs the other person nothing but the first place among the suggestions. It is seen and deleted under "Remembered payers" |
| Can a line be surer than today? | No. P-1 only adds a condition to "Matched"; P-3 keeps every case that asks. T-36 proves it over all lines |
| The order of the suggestions | A wrongly remembered flat can still stand among the suggestions of another person's line. A person decides there, with the text in front of him; P-2 puts a flat that the text names by a name in front. This is limit L-11 |

### 19.3 What it costs

**The requirement changes.** AC-8.2 and BR-4 (c) said that a remembered payer is a sure sign; that is withdrawn (N-38, Q48). US-8 keeps this much: the flat of a known payer is suggested, so the Treasurer chooses with one press and does not search. It loses the tick without a look.

**In the three sets (930 lines), counted:**

| Set | "Matched" by HSP today | with `REMEMBERED_UPI` among the reasons | stay "Matched" (P-1) | become "Check" | "Matched" afterwards |
| --- | ---- | ---- | ---- | ---- | ---- |
| `match-cases.json` (707) | 225 | 34 | 4: 199, 606, 693, 694 | **30** | 195 |
| `tester-match-cases.json` (74) | 19 | 1 | 0 | **1:** 61 | 18 |
| `tester-match-cases-round-2.json` (149) | 66 | 19 | 2: 187, 189 | **17** | 49 |
| Together | 310 | 54 | 6 | **48, that is 15 %** | 262 |

No line changes its flat. No line that asks today is "Matched" afterwards. No other answer of the 930 changes, no state and no sign (read from P-3; T-36 shows it).

**Against the answers of the tester:** of his 72 answers "Matched", 62 are met today. Nine of them are not met afterwards: 61, 182 to 186, 188, 219, 220. He wrote them from AC-8.2, which is withdrawn; the developer does not change an answer, he marks them (T-36), and the tester decides at the re-check. Nine other lines (198 to 206) are "Matched" today against his answer "ASK" (BUG-8 of the test report); they ask afterwards, so their mark `defect` goes. **AC-12.2:** in `LineMatcherSetTest` the 95 % hold by construction once the answers are rewritten; measured against the answers of the tester, 53 of 72 are "Matched" afterwards (74 %). That is the price of this finding and is not claimed as the 95 %.

**In an ordinary month, not measured:** a payment whose text holds the whole flat label or the bill number is "Matched" as today. A payment whose text names no flat (`MAINT DEC`, `3500`, only the flat number without the wing) was ticked from the second month on and now asks every month, with the right flat first. How many these are in a real society nobody knows (Q12); in the tester's lines written as "what residents type" (182 to 189) it is 6 of 8. **For such a society the Treasurer chooses once per line and month what HSP ticked before.** What he does not lose: the reading, the search for the flat, "Already recorded", and the recording in one run.

**The expected answers that change** (first commit of T-36, before any code). Nothing else in these cases changes:

| New answer: "Check", flat none, suggestions in this order | `match-cases.json` | Lines of the tester (state only) |
| ---- | ---- | ---- |
| A-101 `REMEMBERED_UPI`, `AMOUNT` | 197 | |
| A-101 `REMEMBERED_UPI` | 198 | |
| A-302 `REMEMBERED_UPI` | 449, 587, 588, 590, 592, 617, 619, 687, 689, 697, 704 | 61; 182 to 186, 204 to 206 |
| A-302 `REMEMBERED_UPI`, `FLAT_NUMBER`; B-302 `FLAT_NUMBER`; C-302 `FLAT_NUMBER` | 448, 589, 591, 604, 605, 681 to 686, 688, 690, 691, 692, 695, 696 | 188, 198 to 203 |
| A-5 `REMEMBERED_UPI`, `FLAT_NUMBER`, `AMOUNT`; SHOP-5 `FLAT_NUMBER`, `AMOUNT`; B-7 `AMOUNT` | | 219, 220 |

A case whose state would change and that is not in this table, or one of the 30 that the rule cannot give this answer, goes back to the architect; it is not bent. The kinds of the cases stay (`WING_STAYS_SURE`, `SAME_WING_SURE` and the others are names of groups; the counts of `MatchSetCoverageTest` do not change), and the note of the file says that since section 19 "sure" in these names means "asks for no other reason than the payer".

**New made-up lines** (cases 708 to 713; `hill` has `son@bank` remembered for A-101, whose owner is Asha Nair, and Esha Gupta owns B-101; `yard` has `sunita@bank` remembered for A-302). Today's answer is what the run gave:

| Case | Society | Text | Today | Answer, fixed here |
| ---- | ------- | ---- | ----- | ------------------ |
| 708 | hill | `UPI/CR/<r>/ESHA GUPTA/ABCD/son@bank/MAINTENANCE` | Matched A-101 | Check: B-101 `NAME`; A-101 `REMEMBERED_UPI` |
| 709 | hill | `UPI/CR/<r>/ASHA NAIR/ABCD/son@bank/MAINTENANCE` | Matched A-101 | Check: A-101 `REMEMBERED_UPI`, `NAME`. The name in the books of HSP does not make it sure (19.1) |
| 710 | yard | `UPI/CR/<r>/SUNITA/ABCD/sunita@bank/A-302 & 999` | Matched A-302 | Check: A-302 `FLAT_LABEL`, `REMEMBERED_UPI`, `TEXT_NOT_CLEAR`. A remembered payer no longer excuses a text that is not clear (16.6) |
| 711 | yard | `UPI/CR/<r>/SUNITA/ABCD/sunita@bank/B-302 DEC` | Check | Check, unchanged: A-302 `REMEMBERED_UPI`; B-302 `FLAT_LABEL` (P-3) |
| 712 | hill | `UPI/CR/<r>/ROHAN N/ABCD/son@bank/BILL 2026-27/000201` | Matched A-101 | Matched A-101: `BILL_NUMBER`, `REMEMBERED_UPI` (P-1) |
| 713 | hill | `UPI/CR/<r>/ROHAN N/ABCD/son@bank/BILL 2026-27/000202` | Check | Check, unchanged: A-101 `REMEMBERED_UPI`; A-102 `BILL_NUMBER` (P-3) |

Amount ₹1,234.00, date 10 December 2026, `<r>` a made-up reference of the usual form, also in the reference column. Kinds: `REMEMBERED_ONLY_A_HINT` for 708 to 710, `REMEMBERED_STILL_ASKS` for 711 and 713, `REMEMBERED_BESIDE_A_SURE_SIGN` for 712 and for 199, 606, 693, 694; `MatchSetCoverageTest` demands the three.

### 19.4 What changes in the contract, the data and the texts

- **No address, no field, no value of a list and no migration.** V46 is not used. `REMEMBERED_UPI` stays a value of the signs; the field `sure` of a remembered payer (E24) stays and is worked out as before. It now means "one flat, and nobody of it changed since: suggested first"; it no longer means that a line is ticked. The description of the field in the OpenAPI file says so.
- **`Sign.REMEMBERED_UPI` keeps its place in the order of the suggestions** (Y-4), so that no answer of a line that asks today changes. Its Javadoc and that of `PayerKind` and `LineMatcher.isSure` say what 19.2 says.
- **Texts,** English final, Hindi and Marathi drafts for the product owner as before: `statements.sign.REMEMBERED_UPI` "Remembered payer: a hint, not a proof"; `statements.payers.intro` "HSP learns from each recorded line who pays for which flat. A remembered payer is a hint: HSP suggests the flat, and you choose it. Only a flat label or a bill number in the bank text ticks a line."; `statements.payers.certainty` "Kind of hint"; `statements.payers.sure` "Suggested first"; `statements.payers.hint` "One hint among others".
- **The worked example** of the requirements (4.1, last sentence) and of `samples/README.md`, if it says the same: in January the line of the remembered payer is "Check" with B-302 first.

### 19.5 SEC-2: how much text a file may hold in all (A-23)

Every limit so far counted one thing: the bytes of the file, the unpacked bytes, the rows, the columns, the characters of one cell. None counted what the whole table holds once it is built. **One new limit counts it while the table is built, in both readers of spreadsheets and in the reader of `.csv`.**

| What | Decision |
| ---- | -------- |
| The count | `ReadBudget` in `com.hsp.common.spreadsheet`: every text of a cell is counted **at the moment it is taken out of the file, before it is kept**, over all sheets and all passes of one call. One more than the figure refuses the file at once; nothing is cut and nothing more is read |
| The figure for a statement | `hsp.statements.max-total-chars`, default **4,194,304**, the same number as `xlsx-max-total-bytes`: the table of an honest file holds no more text than the file has unpacked bytes. `StartupSettingsGuard` checks the range (1 to 16,777,216). A `.csv` is below it by its size; it is counted all the same, so there is one rule |
| The figure for the flat import (F-003) | A constant, **8,388,608** (`MAX_TOTAL_BYTES`). The largest valid file, every cell at its longest, has 6.16 MB unpacked (Javadoc of `SpreadsheetReader`), so no valid file is refused |
| The refusal | The existing `UNPACKED_TOO_LARGE`, with its existing text, for both. No new reason, no new text |
| What the library has copied before HSP can count | At most one cell. That is part of the measurement below |

**Proof (T-40):** hostile files are built inside the tests, never kept as files. The developer then measures by hand, as the security tester did: each reader by itself in a program with the heap of the server definition, once with the file that is refused and once with the largest made-up file that is allowed. The sentence of the README about the largest allowed file is written again from that measurement and says what was measured and what was not. If the largest allowed file does not fit, the developer stops and comes back; the figure is not raised to make it fit.

### 19.6 SEC-3 and SEC-5: time (A-24)

| Place | Decision |
| ----- | -------- |
| The headings (`StatementLayouts.normalise`) | A heading is brought to its plain form in passes that cannot go back, none of them with a pattern that can be tried in more than one way (the order of the steps is with the coordinator). The time grows with the length of the cell and not faster. The remembered headings are made ready once for a file, not once for each row |
| The headings, SEC-5 | `StatementLayouts.headings` cleans a cell as the cells below are cleaned (`TextRules`, the same call as in `StatementRows`): what is not a visible character goes, before the text is compared, shown or remembered. A file that could be looked at can be saved. The same small place as the row above, so it is repaired with it; the rest of B-153 (SEC-4) needs a migration and stays in the backlog |
| The sheets of a workbook | Refused before a sheet is read, with the existing `UNREADABLE`: a workbook with more than **20** sheets, visible or not (a statement has one to three, the template of the flat import four), and a workbook whose list of sheets does not name a part of its own for each sheet. In both readers. What a sheet costs is counted by `ReadBudget` anyway, over all sheets |
| A limit on the time | `ReadBudget` also holds the moment at which the reading must be over: `hsp.statements.read-time-limit`, default **20 s**, checked at each row of a sheet and each record of a `.csv`; the flat import uses the same figure as a constant. After it the file is refused with `UNREADABLE`. The clock is given to it, so a test can move it. It is a second guard: after the rows above no known file comes near it. It does not cover the opening of the file by the library, whose work is bounded by the unpacked bytes |
| Lines with one and the same reference | The lines of one reference are put in order once, when the facts are made (by date, row and id; those set aside left out). For one line HSP then asks three things without going through the group again: is there another line, is a given line one of them, and which is the nearest. The answers are the same as today for every line (no expected answer changes); the time for a group grows with its size, not with its square |

The place for reading statements stays one per server (D-13). With these repairs one file holds it for as long as a large honest file does.

### 19.7 Limits that remain

| #    | Limit | Why it stays |
| ---- | ----- | ------------ |
| L-11 | A wrongly remembered flat can stand among the suggestions of another person's line, first when the text names no owner or tenant | A suggestion is a question to a person, who has the text before him; the reason says that it is a hint. Not suggesting it at all would take US-8 away for the honest payer too |
| L-12 | One payer can still turn the remembered payer of another person into "more than one flat" (AC-8.3) | It changes the order of suggestions only. Seen and deleted in the list |
| L-13 | The name of an owner or tenant in the text is a weak sign as before, and residents choose their names in HSP themselves | Never more than a suggestion (BR-5) |
| L-14 | HSP ticks fewer lines than the requirements promised, and nobody knows how many fewer in a real society | Measured at T-19: the lines that ask only because of 19.2. B-155 is the way back |

**B-155 (proposal for the Manager, not built): a remembered payer that may tick again.** Only with something that the payer of another line cannot write: either the place where the society's bank itself prints the payer's UPI ID, learnt per bank account from real statements as the columns are (it needs T-19), or a UPI ID that a resident or the Treasurer has entered for a flat in HSP. Both are designs of their own. Until then 19.2 holds.

### 19.8 Tasks and tests

For the developer, in this order. **Tests first and red, then the change; the tests of T-36 and T-38 and the change of T-37 are pushed together, in one push,** and so are the tests and the change of T-40 to T-42: a test of an open weakness alone in the public repository shows the way. No commit message, test name or note names a step before the repair is in the same push.

| Task | What | Serves | Tests that must exist first |
| ---- | ---- | ------ | --------------------------- |
| **T-36** | Tests only. (1) `match-cases.json`: the 30 answers of 19.3 rewritten by hand from its table, the cases 708 to 713 with the full answers of 19.3, the three new kinds, the note of the file. (2) The two files of the tester: no `answer` changes; 61, 182 to 186, 188, 219 and 220 get `"defect": "price of N-38 (design 19.3)"`, and `defect` goes from 198 to 206. (3) `OnlySaferTest`, over every line of the three sets and with every flat of the society remembered in turn for the UPI ID of the line: **a line that is not "Matched" without remembered payers is never "Matched" with them,** and a line that is "Matched" keeps its flat or asks. Every older assertion that a line with only a remembered payer is "Matched" becomes "it asks, and the flat of the payer is among the suggestions"; those that say a line asks stay. (4) `LineMatcherTest`: P-1 to P-3, one test each | AC-12.1, AC-12.3, AC-8.2 as N-38 | These are the tests; red for 33 cases of the set and the lines of the tester named above |
| **T-37** | A-22 in `LineMatcher` only: P-1 and P-2 around the existing answer. `SureSigns`, `LineTexts`, `FlatWords`, `RememberedPayers`, `MatchFactsLoader` and `statement-words.json` do not change. Javadoc of `Sign`, `PayerKind`, `LineMatcher.isSure`, `RememberedPayers` | SEC-1; AC-5.2, AC-8.2 as N-38, AC-12.1 | `LineMatcherSetTest`, `OnlySaferTest`, `TesterLinesTest`, `MatchSetCoverageTest` green |
| **T-38** | Through the server, from the upload to the books, in a test class of its own: the cases that the coordinator hands over (two statements each: the first is recorded, the second must ask, must not be ticked, and one press of "Record" must leave the dues of both flats as they were), a payer remembered before the repair (a row written by the test), a payer whose own second line is chosen with one press and recorded, the reversal that forgets. `RememberedPayerIT`, `StatementMatchIT` and the browser tests (`bank-statements.spec.ts`) are brought to N-38: where they expected "Matched" from a remembered payer alone, they expect "Check" with the flat suggested | SEC-1; AC-8.1 to AC-8.6, AC-7.1 | Red before T-37 |
| **T-39** | The texts of 19.4 in three languages, the description of `sure` in the OpenAPI file, the screen test of "Remembered payers", the worked example in `samples/README.md` if it names it | AC-8.5, AC-11.x (texts) | Screen test first |
| **T-40** | A-23: `ReadBudget` (characters), used by `SpreadsheetReader.readGrid`, `SpreadsheetReader.read` and `DelimitedTextReader`; the property, its guard, `application.yml`; the measurement of 19.5 and the sentence of the README | SEC-2 (B-151); AC-2.6 as N-40 | In `SpreadsheetSecurityTest` and the test of the flat import: the files that the coordinator hands over, built inside the test and inside every older limit, are refused with `UNPACKED_TOO_LARGE`, and no more than the figure and one cell was taken out; the largest allowed made-up file is read; a `.csv` at its largest is read |
| **T-41** | A-24, the reader: `normalise` in one pass, the headings cleaned (SEC-5), the sheets, the time limit in `ReadBudget` | SEC-3 (B-152), SEC-5 (from B-153); AC-2.2, AC-2.5, AC-2.6 | Heading cells at their longest in the forms that the coordinator hands over: read, and four times the length takes less than eight times the work (as the existing tests of time do; no measured time in the repository). 20 sheets are read, 21 are refused, a list of sheets that names one part twice is refused. A clock moved past the limit refuses. A heading with characters that are not visible: preview, save, and the next file of the account finds the remembered columns |
| **T-42** | A-24, lines with one reference: the group in order once in `MatchFacts`, the three questions; `LineMatcher` asks them | SEC-3 (B-152); AC-4.2, AC-4.4 | Every answer of the three sets unchanged; a group of five lines with dates on both sides gets the same "nearest" as before, pinned by hand; four times the lines of one reference take less than eight times the work |
| **T-43** | `03-dev-notes.md` (the counts of 19.3 made with the product, the measurement of 19.5, every deviation), `docs/FEATURE_REGISTRY.md` (`ReadBudget`, the rows of `LineMatcher`, `SpreadsheetReader`, `DelimitedTextReader`), the README | | |

About one and a half days. The mapping of the 77 criteria (12.2) changes in one row: **AC-8.2** now reads as N-38 and is served by T-36 to T-38; AC-2.6 (a refused file says why) is also served by T-40 and T-41. Every other row is unchanged.

**For the security tester at the re-check:** SEC-1 again with own texts, in every form he finds, with and without a choice by hand, and with a changed name in HSP; the order of the suggestions (L-11) judged as a person who ticks; SEC-2 and SEC-3 with own files against the new figures, and the largest allowed file in the heap of the server definition. **For the tester:** the nine answers of 19.3, and the price of 19.3 judged as a Treasurer.

### 19.9 Questions and risks that are new

Defaults applied, product owner to review. **None blocks:** each is the safe side.

| #   | Question | Default in this section | Effect of the other answer |
| --- | -------- | ----------------------- | -------------------------- |
| Q48 | May a remembered payer tick a line by itself (AC-8.2)? | **No.** It suggests the flat; a person chooses | As before: fewer lines to choose each month, and SEC-1 stays open, a High finding that blocks the sign-off (ADR-008) |
| Q49 | How much text may one file hold in all, and how long may it be read? | 4,194,304 characters for a statement, 8,388,608 for a flat import, 20 seconds | Larger figures need a larger server; they are settings for the statement and constants for the flat import |
| Q50 | When may a remembered payer tick again (B-155)? | Not before real statements are there (T-19), and only by a design of its own | Earlier: built on guesses about what a bank prints |

| #    | Risk | What is done |
| ---- | ---- | ------------ |
| R-34 | The feature ticks clearly fewer lines than planned; in a society whose residents write no flat label, most lines ask | Said in 19.3, measured at T-19 (L-14), B-155 sketched. The matching is still right: AC-12.1 goes before AC-12.2 |
| R-35 | The rule for a sure sign was found wrong a seventh time, this time not by a form but by what a sign is | The rule no longer rests on who a text says the payer is. `OnlySaferTest` proves over every line and every flat that memory never ticks |
| R-36 | The figures of 19.5 and 19.6 are set from made-up files | The largest made-up honest file is a test; T-19 compares with real ones. The figures are settings |

## ▶ START NEXT AGENT

|                     |     |
| ------------------- | --- |
| **Next agent**      | `developer` (T-36 to T-43), then `tester` (the answers of 19.3), then `security-tester` (re-check of SEC-1 to SEC-3 and SEC-5) |
| **Feature**         | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch**          | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: section 19 of `02-design.md` decides SEC-1, SEC-2, SEC-3 and SEC-5. The developer needs the details of the findings from the coordinator (they are not in this repository) and checks first that the GitHub run of the last commit of the branch is green |
| **Command**         | `/next-step F-012.1` (→ developer) |
| **Waiting on you**  | Nothing blocks. To review when you like: Q48 to Q50 (section 19.9); Q48 takes the tick without a look away from remembered payers. Still open: two real statements, made anonymous, for T-19 |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching**, tasks T-36 to T-43 (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `05-security-report.md` → `02-design.md`, **section 19** (it goes before 5.4, 14 and 16 to 18 where they differ) → the last note in `HANDOFF.md` (architect → developer, 2027-01-02). The steps, texts and files of SEC-1 to SEC-3 come from the coordinator with this start; they are not in the repository.
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. `git fetch origin` and merge `origin/housing_society_1` first if it moved. Never commit to `housing_society_1`.
> 3. Check before starting: section 19 exists in `02-design.md`, the last GitHub run of the branch is green, the working tree is clean, the status is "Rework – developer", and you have the details from the coordinator. If not, stop and report.
> 4. Your task: **T-36** (tests only: the 30 answers and the cases 708 to 713 of 19.3, the marks in the lines of the tester, the property in `OnlySaferTest`), **T-37** (P-1 and P-2 in `LineMatcher`, nothing else of the matching), **T-38** (from the upload to the books), **T-39** (texts), **T-40** (`ReadBudget`, characters, in three readers; the measurement; the README), **T-41** (headings, sheets, the limit on the time, SEC-5), **T-42** (lines with one reference), **T-43** (notes, registry). **Tests first and red, then the change.**
> 5. Watch out: **one push for the tests and the change of a weakness;** no step of an open weakness in a commit message, a test name or a note before that push. Only take sureness away: a line that asks today never becomes "Matched" (711 and 713 pin it). `SureSigns` does not change, and there is no new rule about wings or labels. Never change an `answer` of the tester's files. A case of the 930 whose state changes and that 19.3 does not name goes back to the architect. No migration; V46 stays free; SEC-4 stays in the backlog. If the largest allowed file does not fit into the heap of the server definition, stop and come back; do not raise a figure. No measured time, no local path and no real bank data in the repository.
> 6. Add sections to `03-dev-notes.md`, update `docs/FEATURE_REGISTRY.md` and the README, finish with `plan-check`, `handoff` (→ tester for the nine answers of 19.3, then security-tester for the re-check, with the points of 19.8) and your own ▶ START NEXT AGENT block.
