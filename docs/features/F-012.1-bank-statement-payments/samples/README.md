# Sample bank statement (made up)

`made-up-statement.xlsx` and `made-up-statement.csv` in `packages/shared/test-fixtures/bank-statement/` hold the same statement in the two file types that HSP reads; they were moved there from this folder in T-3, so there is one copy. `expected.json` beside them holds the table below for the tests, and `SampleReadmeTest` fails when the two differ. **Everything in it is invented.** Never put a real statement into this repository, also not an anonymised one before the product owner has checked it.

It shows a common form: five rows above the headings, day-first dates, amounts as text with commas, separate columns for money out and money in, a balance, an opening row and a total row. Real banks differ; it is **not** proof that a real file is read correctly (Q12 stays open).

## Expected result, written down before any matching exists
Society with flats A-301, A-302 and B-302, dues of ₹3,500.00 each. Raju Patil owns B-302. Bill `2026-27/000123` is a live bill of A-301. No payer is remembered and no payment is recorded yet. The bank account in HSP ends in 4321, as in the file. Each line is judged on its own against this starting state, not after the lines above it were recorded.

| Line | Bank text (short) | Money in | Expected |
|---|---|---|---|
| 1 | SUNITA RAO … A-302 DEC | 3,500.00 | Matched A-302 (flat label) |
| 2 | RAJU PATIL … MAINTENANCE | 3,500.00 | Check: B-302 first (owner's name and amount), then A-301 and A-302 (amount equals the dues) |
| 3 | reference ends in 302, ANIL S | 3,500.00 | Check by amount only: A-301, A-302, B-302; 302 in the reference is no sign |
| 4 | MEENA JOSHI FLAT 302 | 7,000.00 | Check: A-302 and B-302 (flat number without its wing) |
| 5 | INT.PD … | 812.00 | No match (interest); the dates in the text are no sign |
| 6 | CHQ DEP 004512 | 3,500.00 | Cheque line: never ticked and never recorded from the statement; the normal cheque form is offered. State: Check by amount only (A-301, A-302, B-302). Once a live cheque payment 004512 of ₹3,500.00 exists: Already recorded |
| 7 | KIRAN M … B302 DEC MAINT | 3,500.00 | Matched B-302; 302 in the phone number is no sign |
| – | CHQ PAID 000871 LIFT SERVICE | – | Money out, no line |
| 8, 9 | BY TRANSFER MAINT A301 (twice, same day and amount) | 1,000.00 each | Two lines, both Matched A-301; not ticked until a reference is typed |
| 10 | ASHOK K BILL 2026-27/000123 | 3,500.00 | Matched A-301 (bill number) |
| 11 | DEEPA N … A-302 B-302 | 7,000.00 | Check: both flats (two flat labels); can be split |
| 12 | CASH DEP BRANCH 0001 | 2,000.00 | Cash line: No match (no flat has dues of ₹2,000.00); never ticked, cash is not recorded from the statement |
| 13 | PAYMENT GATEWAY SETTLEMENT | 9,840.50 | No match |

Counts: 16 rows below the headings. 14 rows with money: 13 lines with ₹49,652.50 in, 1 row with ₹12,500.00 out. 2 rows skipped: the opening balance (no amount) and the total row (no date). The balance adds up from row to row; the closing balance is ₹1,87,152.50.

**Checked by the architect, 2026-12-31,** against BR-4, BR-5 and US-4 to US-6 and against the design (`02-design.md`, section 5.4). The sums, the balances and the equality of the two files were worked out again; they are right. Changed: line 6 and line 12 now name their state (a cheque or cash line has a state like every line, it is only never ticked); lines 2, 3, 4, 5 and 11 name the flats and the sign; the two skipped rows are counted. Lines 3 and 6 are "Check by amount only" because exactly three flats have these dues; with more than three flats of the same dues the amount alone suggests nobody (design D-9, question Q14).
