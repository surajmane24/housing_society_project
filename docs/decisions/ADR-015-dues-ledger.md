# ADR-015: Dues ledger: documents stay as made, dues, credits and allocations say what is settled
**Status:** Accepted · **Date:** 2026-12-20 · **Author:** architect · **Feature:** F-005 · **Design:** `docs/features/F-005-payments-dues/02-design.md` (D-1 to D-4, sections 4 and 5)

## Context
Payments settle the oldest dues first, extra money is an advance that is used by itself, payments are reversed and never edited, and bills are never changed (ADR-013). Some facts depend on **when** money was allocated: a bill paid directly cannot be cancelled, one settled from an advance can; a receipt always shows its first allocation. Opening dues are owed but are not a bill.

## Decision
1. **Documents** say what happened and are not rewritten: `bill`, `payment` (only its reversal is added), `opening_balance`, `bill_late_fee`, `late_fee_waiver`.
2. **The ledger** says what is settled:
   - `flat_due`: one row per thing owed (opening dues or a bill), with charges, late fee, waived, paid and outstanding.
   - `flat_credit`: one row per source of money (opening advance or a payment), with used and remaining.
   - `money_allocation`: which credit settled which part of which due. `origin` = `PAYMENT` (made when that payment was recorded) or `ADVANCE` (made later). A row is never changed or split, only released once as a whole, with a reason.
3. **One writer**, `DuesLedger`, called under the billing lock by every payment, reversal, bill issue, cancellation, waiver and opening-balance change. After each change it runs the same `settle` step, so a flat never has an advance and an open due together.
4. Database CHECKs are the second guard: paid never above owed, used never above the amount, outstanding always equal to its parts.
5. **The late-fee rule is copied to each bill** when it is made. A late fee is a `PENALTY` line of the next monthly bill, with one `bill_late_fee` row per late bill. A waiver is its own row and changes only the ledger.
6. Every later charge (F-006, F-015) gets its due through `ChargeService.issue`; every later way to pay (F-013) goes through `PaymentService`.

## Alternatives
| Option | Why not |
|---|---|
| Work out all allocations from the documents on each read | Cannot tell "paid directly" from "from an advance"; slow for 48,000 bills |
| Paid and outstanding columns on `bill` | Rewrites bills (ADR-013); no place for opening dues |
| Opening dues as a special `bill` | Locks the first billing month and shifts rate months (AC-8.7) |
| Full double-entry ledger | Belongs to F-022; it can be fed from these tables |

## Consequences
- The ledger repeats facts of the documents. The balance rule BR-5 is tested by working it out from the documents and comparing it with the ledger, over at least 200 random sequences.
- Reports read `flat_due` and `flat_credit` directly; no sum over bills is needed.
- Bills made before F-005 get their `flat_due` row in V16.
