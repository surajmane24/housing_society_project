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

## Amended 2026-12-23 (F-006 design, architect)
Design: `docs/features/F-006-extra-charges/02-design.md` (D-1 to D-4, sections 4 and 5), migration `V20__one_time_charges.sql`.
- **Kind `ONE_TIME`, line source `ONE_TIME_CHARGE`** are added as planned in point 1. `PENALTY` stays the late fee; a fine is a one-time charge of category `FINE`.
- **A one-time bill has no bill run and no billing month:** `bill.bill_run_id` and `bill.billing_month` become nullable, and the CHECK `ck_bill_kind_shape` ties the shape to the kind (monthly = run and month; one-time = charge, title, category, no run, no month, no late-fee part). Reason: a `bill_run` row or a month on a one-time bill would lock the first billing month, shift rate months and stop the automatic run of that month (the same reason opening dues are not a bill, ADR-015). Rules about months ask for kind `MONTHLY` explicitly (`BillRepository.latestMonth(kind)`, `existsByKind(kind)`).
- **The decision to charge is its own document:** `one_time_charge` (never changed after issue; only its "whole charge cancelled" columns are set later). Its bills point to it (`bill.one_time_charge_id`) and copy title, category and description, so a bill stays readable by itself. Charge status, live total and outstanding are read from the bills and the ledger, never stored.
- **`ChargeService.issue(IssueOrigin, IssueRequest)`:** the origin is a bill run or a one-time charge (exactly one). `issue(BillRun, …)` stays for the monthly run. `BillDraft.LineDraft` carries its source. Still the only writer of bills and numbers; one bill series for both kinds.
- **Lock:** issuing a one-time charge uses `BillingLock.acquireWaiting()` (up to 3 seconds, then `BILLING_BUSY`), like a payment, so that a double click on a small charge gets the same answer. Cancelling a charge refuses at once, like every cancellation.
- **Save once:** a one-time charge is issued with an `Idempotency-Key` (`one_time_charge.request_key` + content hash, unique index as the second guard), the pattern of payments. A preview token (hash of the plan the user saw) is compared under the lock: what was confirmed is what is issued.
- **F-015** issues through `OneTimeChargePlanner` + `OneTimeChargeIssuer` (no screen needed) and adds a category value in its own migration; it adds no second bill table and no second writer.

| Option | Why not |
|---|---|
| A `bill_run` row per charge | `BillingAutoRun` would see a finished run for the month; S-22 would list it |
| The month of the charge date in `billing_month` | A forgotten kind filter would silently lock the first billing month or a rate month; NULL fails loudly |
| A separate table for one-time bills | A second number series user, cancel path, ledger door and visibility rule (point 1) |
| Title, category and description only on the charge | Every resident read would need the charge row, which also holds the totals of all flats |

## Amended 2027-01-01 (F-012.1 design, architect)
Design: `docs/features/F-012.1-bank-statement-payments/02-design.md` section 14.5 (decision A-7). Built with task T-12b of F-012.1; proved by `BillingWaitIT`, `RecordLockIT` and `SocietyWaitsIT`.
- **Lock: cancellations and set-up changes wait.** Cancelling a bill, a month or a one-time charge, saving the billing settings and every change of the charge heads (heads, rates, selected flats) use `BillingLock.acquireWaiting()`: up to 3 seconds, then `BILLING_BUSY`. This replaces "busy = 409 at once" of point 3 for these writes, and the sentences "set-up, runs and cancellations still refuse at once" (2026-12-20) and "cancelling a charge refuses at once, like every cancellation" (2026-12-23).
- **Runs do not wait.** A manual bill run still refuses at once, and the automatic run still skips and tries again at its next check: a run is long, and a second one must never queue behind the first.
- **Why:** since F-012.1 a holder of the lock can be a record run that takes and frees the lock once for each line, for a minute or longer. A request that does not wait is refused whenever the lock is held in the moment of the press, and the run cannot pause for somebody it does not see. A request that waits gets the lock after one line (AC-7.6 of F-012.1).
- **What stays:** the same error code and status; only three requests of a society wait on a server and the next is refused at once (B-120, ADR-019); each of these writes still checks the version, the month typed again or the count typed again under the lock.
- **Consequence:** while a bill run of a large society holds the lock, these changes answer `BILLING_BUSY` after up to 3 seconds and no longer at once.

| Alternative | Why not |
|---|---|
| Leave it | A bill change during a record run is refused at the press, several times in a row (AC-7.6 of F-012.1) |
| Manual runs wait as well | A second press on "Generate bills" would start after the first run ended and answer something else than "busy" |
| The record run frees the lock longer | Whoever does not wait cannot say that he is there; slower for everybody and no cure |

## Amended 2027-01-02 (F-012.1 design, architect)
Design: `docs/features/F-012.1-bank-statement-payments/02-design.md` sections 15.1 to 15.3 (decision A-11). Designed; built with task T-20 of F-012.1.
- **A reversal takes the lock of the statement lines before the billing lock.** `PaymentService.reverse` publishes "a reversal starts" as its first statement; `com.hsp.statement` listens and takes its lock of the lines of the society. Then comes the billing lock, as before. This is the one exception to "the billing lock is the first statement of every billing write" of point 3: nothing of billing is read or written before the billing lock, as before.
- **The rule for the two locks:** whoever needs both takes the lock of the lines first. Nobody asks for the lock of the lines while he holds the billing lock. Recording a line of a statement takes the billing lock and the row of its line, never the lock of the lines.
- **Why:** the reversal used to wait for the lines while it held the billing lock. While a very large statement was matched or saved, every payment of the society waited behind that reversal and could be answered `BILLING_BUSY` (finding F-9 of F-012.1). Now a waiting reversal holds nothing that a payment needs.
- **What stays:** the reason for the lock of the lines (a matching that still saw the payment ends first, so its line is opened again); the same codes and statuses; the billing lock is still only tried for 3 seconds and never waited for without an end, so two requests cannot wait for each other for ever.
- **Consequence:** a reversal waits as long as a matching or saving of statement lines that runs at that moment, in one of the few waiting places of the society (B-120); with three already waiting it is refused at once and has changed nothing.

| Alternative | Why not |
|---|---|
| Leave it | A payment refused only because of this feature; the cure is small |
| Matching and saving in steps | Shorter waits but the same cause; a statement could be partly matched. Kept as a backlog proposal |
| The reversal opens the lines in a later transaction | A fault between the two leaves money that is in the bank and not in the books unasked |
