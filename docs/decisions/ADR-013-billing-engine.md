# ADR-013: Billing engine: one bill and line model, a billing lock per society, gapless numbers per financial year
**Status:** Accepted · **Date:** 2026-12-18 · **Author:** architect · **Feature:** F-004 · **Design:** `docs/features/F-004-maintenance-billing/02-design.md` (D-1 to D-3, sections 4.3, 5.3 to 5.6)

## Context
F-004 brings the first money data. The registry plans one `ChargeService` for every charge to a flat: monthly maintenance (F-004), penalties and late fees (F-005), one-time charges (F-006), amenity charges (F-015). Bills must have gapless numbers per society and Indian financial year (BR-12), at most one live monthly bill per flat and month (BR-3), and all-or-nothing runs (AC-9.6), also when two people or a person and the automatic job start a run at the same moment (AC-9.5). The automatic run must work under row-level security (ADR-012).

## Decision
1. **One model for every charge.** A `bill` (kind `MONTHLY` now; F-006 adds `ONE_TIME`) has `bill_line`s (source `CHARGE_HEAD` now; F-005 adds `PENALTY`, F-006 `ONE_TIME_CHARGE`). A bill copies what it was based on (flat label, use, area and basis, billed-to names, note); a line copies head name, method, rate and quantity. Bills are never deleted or changed, only cancelled with a reason. A new charge kind = a new enum value (plus the CHECK in its migration) and its own planner; never a second bill table.
2. **Three generic pieces** in `com.hsp.billing.service`: `ChargeCalculator` (pure: method, rate, quantity → amount, half up to the paisa), `ChargeService.issue(run, request)` (the only writer of bills and bill numbers), `BillCancellationPolicy` (beans asked before any cancel; F-005 adds "has a payment" → `BILL_HAS_PAYMENT`).
3. **One billing lock per society:** `AdvisoryLock.tryLock("billing:" + societyId)` is the first statement of every billing write (settings, heads, rates, selected flats, generate, cancel). Busy = 409 `BILLING_BUSY`; the automatic run skips and retries at its next check.
4. **Gapless numbers:** `bill_sequence (society, financial_year, last_number)` is raised by the number of bills of a run, in the same transaction as the bills, under the lock. A failed run rolls both back. The database is the second guard: `ux_bill_number`, `ck_bill_number` (text = year + padded number), `ux_bill_live_month` (one live monthly bill per flat and month).
5. **Runs are all or nothing**; a failed run is recorded afterwards in its own transaction (status `FAILED` with a code). No "running" state is stored.
6. **Automatic run under RLS:** the narrow function `hsp_rls.societies_with_auto_billing()` (X-9, ids only) lists the societies; the job works one society at a time with `SocietyContext.runAs` outside a transaction (ADR-012 rule 2). Daily at 06:00 IST and 2 minutes after the start. No ShedLock: the lock of point 3 makes a second instance harmless.

## Alternatives
| Option | Why not |
|---|---|
| PostgreSQL `SEQUENCE` per society and year | Sequences are not transactional: a rolled-back run leaves gaps (BR-12) |
| `max(number) + 1` per bill | Needs the same lock anyway and one query per bill; the sequence row is simpler and faster |
| Society row lock (`SocietyService.lock`) for runs | Blocks every flat and people change of the society for up to a minute |
| `SERIALIZABLE` / `REPEATABLE READ` runs | The snapshot starts with the binding statement, before the lock; a run could read stale data and fail with a serialization error instead of waiting cleanly |
| Separate tables per charge kind | Copies of the same lifecycle (cancel, number, view) in F-005, F-006, F-015 |
| ShedLock for the job | Not needed with one instance and the per-society lock; can be added when there are several instances |

## Consequences
- Every later money feature reuses `ChargeService.issue` and `BillCancellationPolicy`; reviews reject a second writer of `bill`.
- While a run holds the lock (up to about a minute for 2,000 flats), set-up changes of that society get `BILLING_BUSY`.
- Run totals are `numeric(14,2)` (aggregate of up to 2,000 bills); amounts of records stay `numeric(12,2)`.

## Amended 2026-12-20 (F-005 design, architect)
- **Numbers:** `bill_sequence` gets a column `series` (`BILL`, `RECEIPT`). `NumberSeries.take(series, financialYear, count)` is the only writer, used by `ChargeService.issue` and by payments.
- **Lines:** source `PENALTY` = the late fee. It has no head, method, rate or quantity; its basis is in `bill_late_fee`. `BillDraft` carries an optional late fee; `issue` writes it as the last line.
- **`ChargeService.issue` also opens the dues** of the new bills and uses advances (ADR-015), in the same transaction.
- **Lock:** payments, reversals, waivers and opening balances use `BillingLock.acquireWaiting()`: it tries for up to 3 seconds, then answers `BILLING_BUSY`. Set-up, runs and cancellations still refuse at once.
- **`BillCancellationPolicy.check` takes a list of bills**, so that cancelling a month asks the database once and not once per bill. All bills are still checked before the first one is cancelled.
- Bills still never change: payment status, waiver and late-fee use are read from the ledger.
