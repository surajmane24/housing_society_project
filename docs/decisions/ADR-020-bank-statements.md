# ADR-020: Bank statements: one general reader, lines kept, money through the payment service one line at a time

**Status:** Accepted for the design · **Date:** 2026-12-31 · **Author:** architect · **Feature:** F-012.1 · **Design:** `docs/features/F-012.1-bank-statement-payments/02-design.md` (D-1 to D-17) · **Adds a library:** none · **Decided by the product owner (2026-12-31):** "go with one general reader"

## Context

The Treasurer uploads the statement of the society's bank account; HSP suggests the flat for each line of money that came in and records the sure ones as normal payments after one confirming press. Banks print different files, and no real statement has been seen. A wrong match moves the money of one family to another. Bank texts hold names and UPI IDs of people who may not live in the society. ADR-010 keeps nothing at a preview; ADR-015 allows one writer of the ledger; the billing lock must never be held for a whole batch (B-062).

## Decision

1. **One general reader in three layers that do not know each other.** Table readers turn a file into a grid of text cells (`.xlsx` through `SpreadsheetReader.readGrid`, `.csv` through the new `DelimitedTextReader`, both in `com.hsp.common.spreadsheet`). Statement reading turns a grid and a layout (heading row, column per field, form of the amount) into rows. Matching sees only rows. There is no code for a single bank, no outside service and no AI. The words by which headings, cheques and cash are recognised are data in a resource file. A later file type (PDF, `.xls`) is one more table reader.
2. **The layout belongs to the bank account.** HSP proposes it, the Treasurer corrects it once, HSP remembers it and asks again when the headings change.
3. **Looking stores nothing; saving stores the lines of money in and never the file.** The preview follows ADR-010 point 5. The save reads the same file again (SHA-256), and keeps only what the work needs: date, amount, reference, bank text, payer, UPI ID. Money paid out, balances and the rows above the headings are in no table.
4. **A line is known by a keyed hash** (`KeyedHasher`) of bank account, date, amount, reference and bank text, with a counter for equal lines in one file, unique per bank account. The bank text, the payer and the UPI ID are deleted 12 months after the upload by an owner function without parameters; the key stays, so the same file is still recognised.
5. **Money is written only by `PaymentService.record`,** one line per transaction, with the billing lock as the first statement. The link between a line and its payment is in the statement tables and is written in the transaction of the payment; `payment` gets no column. Each part of a line has its own request key, so one part can never give two payments. Between two lines the lock is free, with a short pause so that a waiting request gets it.
6. **The matching is one pure function.** A sure sign is the number of a live bill, a full flat label, or a remembered UPI ID of exactly one flat. Names, amounts and flat numbers without a wing are weak signs and never add up to a sure one. Nothing is recorded without a person's press.
7. **Module `com.hsp.statement`,** on which no module depends. `billing` tells it about a reversal with the event `PaymentReversed`.
8. **No new permission:** every address needs `PAYMENTS_MANAGE`.

## Alternatives

| Option                                                              | Why not                                                                                                           |
| ------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| A reader per bank                                                   | Code for every bank and every change of its file; the product owner decided against it                            |
| An outside service or AI to read or match                           | Statement data would leave HSP; no result that can be repeated and tested                                         |
| A library for `.csv` (Apache Commons CSV)                           | The need is small, every limit must stop the reading early, and it would be one more item for the dependency scan |
| Keep the uploaded file                                              | More personal data than the work needs; a stored file would need the rules of ADR-017                             |
| Keep nothing between upload and recording (as ADR-010 for imports)  | The work on unclear lines takes days, and "already known" needs a memory                                          |
| A column `origin` on `payment`                                      | Changes a table that is written once; a resident's answer could carry it by mistake                               |
| One transaction for all ticked lines                                | Holds the billing lock for minutes (B-062); one bad line would undo all                                           |
| A background job for the recording                                  | A worker, leases and a caller without a login for a task a browser can drive in steps that are safe to repeat     |
| A plain hash of the line                                            | A short text can be found again by trying (B-075)                                                                 |
| Encrypt bank text and payers                                        | Ends the search in lines and payers; names and numbers of residents are stored in clear as well                   |

## Consequences

- Until two real statements were read, the reading of real bank files and the matching of real bank texts are not proven (design 11.3). The word lists are a guess; the Treasurer can always set the columns by hand.
- A file is read in memory, one at a time per server; the figures are estimates until measured (design D-13).
- If the key of the server for keyed hashes changes, old lines are no longer recognised as the same; the reference check still protects recorded money.
- F-022 (bank reconciliation) and F-013 (pay-outs of a gateway) can read the statement lines; they must go through services of this module.

## Remark of 2027-01-02 (F-012.1 design section 16, architect)

Point 6 is read more narrowly; the decision itself stands (one pure function, three kinds of sure sign, nothing without a person's press).

- **A label or a bill number is a sure sign only when the label stands whole and the rest of the text is explained** (design 16.4 to 16.6, A-13). Before, a label was sure unless one of a list of forms stood beside it; three rounds of reading found forms that were on no list. Now the rule says what may stand beside a label, and everything else asks. Cost on the made-up sets: 126 of 135 sure lines stay sure. A remembered UPI ID stays sure unless the text names another flat or wing, or says that money came back.
- **References are compared through a key that is worked out at reading** (design 16.9, A-14): the same when only zeros in front differ, alike when only letters in front differ. Alike never hides a line and never records; it asks. No stored reference is changed, and the key of a line (point 4) still uses the reference as it was read. The same comparison is used by the duplicate question of the payment form of F-005, which only asks more often.
- **The kind of a line is given by its first kind word** (design 16.10, A-15).

| Alternative | Why not |
| ----------- | ------- |
| Keep the list of forms that must ask and add the new ones | The next form nobody listed is sure again; it was tried three times |
| Ask for every label that is not the whole text | Safe, but ends most sure lines: a name or a month beside the label is the usual case |
| A stored column with the normal form of a reference | Changes `payment`, a table that is written once (see the alternatives above), and needs a backfill; an index over a function gives the same look-up |
| A list of bank prefixes for references | One more list that is a guess without real statements; the digits at the end need none |

## Second remark of 2027-01-02 (F-012.1 design section 17, architect)

- **The key of a reference stands in a stored generated column** `reference_key` on `payment` and on `statement_line` (V45; design 17.2, A-20). The first remark and the row "A stored column" above said "an index over a function gives the same look-up". It does not: under row level security PostgreSQL uses a condition as an index condition only when every function in it is leakproof, and only a superuser can mark a function so; the owner of the tables is none (ADR-019). What stays refused is a column that code fills and that needs a backfill. This column is made by the database, changes no stored value and cannot differ from the reference. The price is that V45 writes the table of the payments anew once, while the server is stopped for the migration step.
- **The function of the key is never changed in place:** the database does not compute stored values again. A new rule is a new migration that takes the columns away and adds them again, together with `ReferenceKey` and the test that holds the two together.
- **A text that names another wing asks, in every written form** (design 17.1, A-19): the row that knew only a blank or a dot between the letter and the word "wing" now names a class (a wing name beside a wing word or glued to it). The own wing of the label stays sure.

## Third remark of 2027-01-02 (F-012.1 design section 19, architect; after the security test)

The decision "three kinds of sure sign" is narrowed to two. The rest stands.

- **A remembered payer is a hint and never a sure sign** (design 19.2, A-22; finding SEC-1). A flat label or a bill number is what the payer of a line says about his own money. A remembered payer lets an earlier line decide about a later one, tied together by a piece of a bank text, and HSP cannot know who wrote which part of a bank text. So memory suggests a flat and never ticks a line; a line is "Matched" only by what its own text says for sure. Refused: rules about the place of a piece in the text (a list of forms again), a name kept with the UPI ID (taken from the same text), the name of an owner or tenant as a second proof (residents choose their names themselves). The way back is data that only the bank or the society can have written (backlog B-155).
- **A table of somebody else is limited in what it holds in all and in the time of its reading** (design 19.5, 19.6, A-23, A-24; findings SEC-2, SEC-3): one `ReadBudget` in `com.hsp.common.spreadsheet` for `SpreadsheetReader.readGrid`, `SpreadsheetReader.read` (the flat import, ADR-010) and `DelimitedTextReader`. It counts every text at the moment it is taken out of the file and holds the moment at which the reading must be over. The limits on the parts of a file (bytes, rows, columns, one cell) stay; they did not bound the whole.
- **No migration.** The rule reads the later line alone, so it holds for what was remembered before.
