# F-005 Payments & dues: Technical design
**Author:** architect · **Date:** 2026-12-20 · **Version:** 1 · **Branch:** `feature/F-005-payments-dues`

**Inputs:** `01-requirements.md` (18 stories, **109 ACs**, Q1 to Q18 answered "defaults OK"), F-004 design and code, ADR-005, 007, 012, 013. **New decisions:** ADR-014 (PDF), ADR-015 (dues ledger), amendments to ADR-007 and ADR-013. **SQL, ready to copy:** `design-sql/V16__payments.sql`, `design-sql/V17__late_fee.sql`.

**Where to start reading**
| You are | Read |
|---|---|
| Developer | Section 9 first, then 0 to 8 |
| Tester | Section 10, then 3, 5 and 14 |
| Security tester | Section 11, then 3 and 7 |
| Manager | Sections 12 and 13 |

**The AC count is 109 for everybody:** US-1 5, US-2 3, US-3 10, US-4 5, US-5 6, US-6 4, US-7 9, US-8 8, US-9 6, US-10 5, US-11 13, US-12 5, US-13 8, US-14 2, US-15 6, US-16 5, US-17 3, US-18 6. Section 14 has one row for each.

**Checked during the design (2026-12-20), on a throw-away database and in a scratch folder, both removed:**
- V16 and V17 run after V1 to V15 on PostgreSQL 16; an old bill gets its due; wrong rows are refused by the CHECKs; `hsp_app` without a bound society sees 0 rows and may not delete.
- A small program with the rules of 5.2 and 5.4 gave every row of the worked example 4.1 and the amounts of AC-11.2 to 11.5 to the paisa.
- The sum per flat over 48,000 open dues took 11 ms.
- The PDF library: see ADR-014.
- **Not checked:** the speed of a run with late fees (AC-11.13), and the phone's share sheet.

## 0. Decisions
| ID | Question | Decision |
|---|---|---|
| D-1 | How is settlement stored? | Documents stay as made; a ledger (`flat_due`, `flat_credit`, `money_allocation`) holds what is settled. `origin` `PAYMENT` = allocated when the payment was recorded, `ADVANCE` = later. ADR-015 |
| D-2 | Which lock? | The billing lock of the society, first statement of every write. F-005 writes wait up to 3 seconds (`BillingLock.acquireWaiting()`), then `BILLING_BUSY` |
| D-3 | Same form sent twice | Header `Idempotency-Key` (a UUID made when the form opens). Under the lock: key known with the same content → the same payment is returned; key known with other content → 409 `PAYMENT_ALREADY_SAVED`. A unique index is the second guard |
| D-4 | Rule, breakdown, waiver | Rule: insert-only columns on `bill`. Breakdown: `bill_late_fee`. Waiver: `late_fee_waiver`. A waiver never updates the bill row |
| D-5 | PDF | Apache PDFBox 3.0.8 with the font Mukta, in `com.hsp.common.pdf`. ADR-014 |
| D-6 | Speed | One sum per flat over open dues, then filter, sort and page in Java. Late fee: three read queries per run, no query per bill |
| D-7 | One visibility rule | `BillingVisibility` is the only class that decides what a resident sees of bills, payments, dues and PDFs |
| D-8 | Where are dues opened? | In `ChargeService.issue`, so F-006 and F-015 get dues and advance use without new code |

## 1. Reuse plan
| Need | Existing | How |
|---|---|---|
| Late-fee line, bill numbers | `ChargeService.issue`, `BillDraft`, `BillingPlanner`, `bill_line.source` | Extend (5.3) |
| No parallel money changes | `BillingLock`, `AdvisoryLock.tryLock` | Add `acquireWaiting()` |
| Protect paid bills | `BillCancellationPolicy`, `BILL_HAS_PAYMENT` (its texts exist) | Implement; `check(List<Bill>)` |
| Receipt numbers | `bill_sequence`, `FinancialYear.of` | Column `series`; the code moves out of `ChargeService` into `NumberSeries` |
| Flats, owners, viewers | `FlatBillingFacts` | Add `labels()` and `primaryOwners(ids)`; `billViewerLinks` fills `visibleFrom` for owners too |
| Flat deletion guard | `FlatCommandService.delete`, port pattern `ResidenceLookup` | New port `FlatHistoryLookup` in `flat`, implemented in `billing` |
| Society data on the receipt | `SocietyService.letterhead` | Copied at recording |
| Rights, audit, errors, text, dates | `CallerCheck`, `AuditLog`, `ErrorCode`, `FieldViolation`, `@SafeText`, `BusinessTime.today(clock)` | As they are |
| File answer | `FlatImportController.file(...)` | Moves to `common.web.FileResponses.attachment(...)`, used by both |
| Web | `ListPage`, `DetailsList`, `BillingTabs`, `BillStatusBadge`, `BillLinesTable`, `CancelBillsDialog`, `DateField`, `TextAreaField`, `ConfirmDialog`, `saveDownload` | Extend, do not copy |
| Mobile | `ListScreen`, `DetailsList`, `BillStatusText`, `Share.share` | Extend |
| Shared | `api/files.ts` (`download`), `useAfterBillChange`, `useListState`, `formatInr`, the `buildInviteText` pattern, `visibleMenu` | Extend |
| Tests | `BillingApi`, `BillingTestData`, `BillsApiSupport`, `AbstractPermissionMatrixIT`, `RlsInventoryIT`, `BillingTimingIT`, `MutableClock`, `OwnerJdbc` | Extend |

New because nothing fits: the ledger, payments, opening balances, PDF, amount in words.

## 2. Generic building blocks (add each to `FEATURE_REGISTRY.md`)
| Block | Where | Later users |
|---|---|---|
| `PdfDocument` | `com.hsp.common.pdf` | F-012 |
| `InrFormat`, `RupeeWords` | `com.hsp.common.money` | F-012, F-022 |
| `FileResponses.attachment` | `com.hsp.common.web` | every download |
| `NumberSeries`, `DuesLedger`, `AllocationPlanner`, `PaymentService` | `com.hsp.billing.service` | F-006, F-013, F-015 |
| `newRequestKey()` | `packages/shared/api/requestKey.ts` | every form that must save once |
| `saveOrShareFile` | `mobile/src/lib/shareFile.ts` | every phone download |

## 3. API contract
Base `/api/v1`. Money and rates are decimal strings; dates `YYYY-MM-DD`; months `YYYY-MM`; times ISO UTC. Errors are problem+json. Lists: `page`, `size` (default 20, max 100), `sort`. "Not found" = 404 `NOT_FOUND`, also for another society.

### 3.1 Endpoints
| # | Method and path | Permission | Purpose | Slice |
|---|---|---|---|---|
| E1 | GET `/flat-accounts/{flatId}` | `DUES_VIEW` | Flat account, also feeds the payment form | A |
| E2 | POST `/payments/preview` | `PAYMENTS_MANAGE` | How an amount would be used; saves nothing | A |
| E3 | POST `/payments` + header `Idempotency-Key` | `PAYMENTS_MANAGE` | Record: 201; the same form again: 200 with the same payment | A |
| E4 | GET `/payments` | `DUES_VIEW` | List with totals | A |
| E5 | GET `/payments/{id}` | `DUES_VIEW` | Details | A |
| E6 | POST `/payments/{id}/reverse` | `PAYMENTS_MANAGE` | Reverse | A |
| E7 | GET `/bills`, `/bills/{id}`, `/my-bills`, `/my-bills/{id}` (exist) | as F-004 | + settlement | A |
| E8 | GET, PUT `/opening-balances` | `DUES_VIEW`, `PAYMENTS_MANAGE` | Opening balances | B |
| E9 | GET `/dues` | `DUES_VIEW` | Pending dues | B |
| E10 | GET, PUT `/billing-settings` (exist) | `BILLING_MANAGE` | + `lateFee` | B |
| E11 | POST `/bills/{id}/waive-late-fee` | `BILLING_MANAGE` | Waive | B |
| E12 | GET `/bill-runs/preview` (exists) | `BILLING_MANAGE` | + late fee | B |
| E13 | GET `/payments/{id}/receipt` | `DUES_VIEW` | Receipt PDF | C |
| E14 | GET `/bills/{id}/pdf` | `BILLS_VIEW` | Bill PDF | C |
| E15 | GET `/my-bills/{id}/pdf` | `MY_BILLS` | Own bill PDF | C |
| E16 | GET `/my-dues` | `MY_DUES` | My dues per flat | C |
| E17 | GET `/my-payments`, `/my-payments/{id}` | `MY_DUES` | Own payments | C |
| E18 | GET `/my-payments/{id}/receipt` | `MY_DUES` | Own receipt | C |

There is no PUT, PATCH or DELETE for a payment (AC-5.5).

### 3.2 Requests
**E2** `{ "flatId", "amount" }` → `PaymentPreview { allocations: DueAllocation[], advance, duesAfter }`.

**E3** `PaymentCreate`:
```json
{ "flatId": "…", "amount": "2000.00", "mode": "UPI", "receivedOn": "2026-12-10", "reference": "434512345678",
  "chequeNumber": null, "chequeDate": null, "bankName": null, "receivedFrom": "Asha Patil", "remark": null,
  "confirmDuplicateReference": false }
```
→ `PaymentResult { payment: PaymentDetails, lateFeeHints: [{ billId, billNumber, amount }] }`. The hints are AC-12.5; `billId` is the bill that **holds** the late fee.

| Field | Check | Message key (`validation.…`) |
|---|---|---|
| `Idempotency-Key` | present and a UUID; error field `idempotencyKey` | `required`, `invalid` |
| `flatId` | live flat of the society | `flatNotFound` |
| `amount` | 0.01 to 9999999.99, at most 2 decimals | `money`, `min`, `max` |
| `amount` with `CASH` | below 200000.00 | `cashLimit` |
| `receivedOn` | not after today, not before today − 365 days | `dateFuture`, `receivedTooOld` |
| `reference` | UPI and BANK_TRANSFER: required; trimmed, made upper case, then `^[0-9A-Z]{6,35}$` | `required`, `reference` |
| `chequeNumber` | CHEQUE: required, `^[0-9]{6}$` | `required`, `chequeNumber` |
| `chequeDate` | CHEQUE: required, not after `receivedOn`, not before `receivedOn.minusMonths(3)` | `required`, `chequeDate` |
| `bankName` | CHEQUE: required, 2 to 60, `@SafeText` | `required`, `size`, `text` |
| `receivedFrom` | required, 2 to 100, `@SafeText` | same |
| `remark` | at most 200, `@SafeText` | `size`, `text` |
| a field of another mode | null or empty | `fieldNotForMode` |

`@SafeText` accepts `<`, `>` and `&`. Keep it so: the texts of AC-13.4 are valid input.

**E6** `{ "kind": "PAYMENT_FAILED" | "ENTERED_BY_MISTAKE", "reason": "5 to 200 characters", "version": 0 }` → `PaymentDetails`.

**E8 PUT**
```json
{ "asOn": "2026-11-30", "setupVersion": null,
  "rows": [ { "flatId": "…", "owes": "1500.00", "advance": null, "version": null } ] }
```
Only changed rows, at most 5,000. Both amounts empty = clear. `version` null = the flat had no entry. Field errors: `asOn`, `rows[3].owes`, `rows[3].advance` (index in the request). Answer = the GET body.

**E10** `lateFee: { "method": "OFF" | "SIMPLE_INTEREST" | "FIXED_AMOUNT", "rate", "amount", "graceDays" }`. In the PUT, a missing `lateFee` leaves the setting as it is. Values that do not belong to the method must be null.

**E11** `{ "reason": "5 to 200 characters" }` → `BillDetails`.

### 3.3 Answers
DTO names must be unique in the whole backend (springdoc uses the simple class name). New: `DueAllocation`, `PaymentPreview`, `PaymentCreate`, `PaymentResult`, `LateFeeHint`, `PaymentDetails`, `PaymentReversal`, `PaymentReverseRequest`, `PaymentListItem`, `PaymentPage`, `FlatAccount`, `OpenDue`, `BillSettlement`, `BillAllocation`, `LateFeeSettings`, `LateFeeWaiverView`, `LateFeeItemView`, `LateFeeElsewhere`, `OpeningBalances`, `OpeningBalanceRow`, `OpeningBalancesUpdate`, `OpeningBalanceInput`, `DuesPage`, `DuesListItem`, `WaiveLateFeeRequest`, `MyDues`, `MyFlatDues`, `MyPaymentPage`.

- `DueAllocation { kind: OPENING | BILL | ADVANCE, duesBefore, billId, billNumber, billingMonth, dueDate, amount, outstandingAfter }`. One row per due (charges and late fee added). `duesBefore` = "As on" date + 1 day. `outstandingAfter` only in E2.
- `PaymentDetails { id, receiptNumber, receiptDate, receivedOn, flatId, flatLabel, amount, mode, reference, chequeNumber, chequeDate, bankName, receivedFrom, remark, status, recordedByName, recordedAt, receiptAllocations[], currentUse[] | null, reversal { kind, reason, reversedAt, reversedByName } | null, version | null }`.
- `PaymentPage { items, page, size, totalItems, liveCount, liveTotal }`.
- `FlatAccount { flatId, flatLabel, societyName, primaryOwnerName | null, totalDues, overdueAmount, advance, oldestDueDate, daysOverdue, dues: OpenDue[] }`. `OpenDue { kind, duesBefore, billId, billNumber, billingMonth, dueDate, outstanding, overdue }`, in the order of BR-3. The payments of the flat come from E4 with `flatId`.
- `BillListItem` and `MyBillItem` + `paymentStatus` (`UNPAID`, `PARTLY_PAID`, `PAID`; null when cancelled), `overdue`, `outstanding`. `BillPage` + `outstandingTotal`.
- `BillDetails` + `settlement { paymentStatus, overdue, outstanding, lateFeeWaived, allocations: [{ source: PAYMENT | OPENING_ADVANCE, paymentId, receiptNumber, receivedOn, amount }], earlierPayments | null }` (null when cancelled); `lateFeeWaiver { amount, reason, waivedAt, waivedByName } | null`; `lateFeeRule: LateFeeSettings | null`; `lateFeeItems: [{ billNumber, days, countedTo, amount }]`; `lateFeesElsewhere: [{ billId, billNumber, amount }]` (AC-7.7, committee only). `BillLineView` + `source`; `method`, `rate`, `quantity` are null for `PENALTY`.
- `BillPreview` + `lateFeeFlats`, `lateFeeTotal`; `PreviewFlat` + `lateFee`. `grandTotal` includes late fees.
- `DuesPage { items, page, size, totalItems, totalDues, totalOverdue, totalAdvance }`. `DuesListItem { flatId, flatLabel, primaryOwnerName, openingDues, billsOutstanding, totalDues, overdueAmount, oldestDueDate, daysOverdue, advance }`.
- `OpeningBalances { asOn, setupVersion, rows: [{ flatId, wingId, flatLabel, primaryOwnerName, owes, advance, version }] }`: all live flats, no paging (about 2,000 small rows).
- `MyDues { flats: [{ flatId, flatLabel, relation, totalDues, overdueAmount, advance, openingOutstanding, duesBefore, bills: OpenDue[] }] }`. `advance` and `openingOutstanding` are **null for a tenant**.
- PDFs: `application/pdf`, `Content-Disposition: attachment; filename="Receipt-R-2026-27-000001.pdf"` (bill: `Bill-2026-27-000123.pdf`), `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`.

### 3.4 Filters and sorting
| Endpoint | Filters | Sort (default first) |
|---|---|---|
| E4 | `receivedFrom`, `receivedTo` (dates), `wingId`, `flatId`, `mode`, `status`, `search` (flat label, receipt number, reference, cheque number) | `receiptNumber,desc`; `receivedOn`, `amount`, `flatLabel` |
| E7 `/bills` | + `paymentStatus` = `UNPAID`, `PARTLY_PAID`, `PAID`, `OVERDUE` | as F-004 |

> **Manager ruling 2026-12-21 (deviation 11, accepted, no alias):** the bills list takes the Boolean `overdue=true`, combinable with `paymentStatus=UNPAID|PARTLY_PAID|PAID`. `paymentStatus=OVERDUE` is refused with 400 (`OVERDUE` is not a value of `BillPaymentStatus`). AC-7.1: Overdue is an addition to the status, not a fourth status.
| E9 | `view` = `DUES` (default) or `ADVANCE`, `wingId`, `overdueOnly`, `band` = `D1_30`, `D31_60`, `D61_90`, `OVER_90`, `search` (flat label) | `totalDues,desc`; `flatLabel`, `overdueAmount`, `daysOverdue`; with `view=ADVANCE`: `advance,desc` |
| E17 | `flatId` | `receiptNumber,desc` |

### 3.5 New error codes (backend and shared texts, three languages)
| Code | HTTP | Properties | When |
|---|---|---|---|
| `PAYMENT_REFERENCE_USED` | 409 | `receiptNumber`, `flatLabel`, `paymentId` | AC-3.6, until `confirmDuplicateReference` is true |
| `PAYMENT_ALREADY_SAVED` | 409 | `receiptNumber`, `paymentId` | Same key, other content or other person |
| `PAYMENT_ALREADY_REVERSED` | 409 | `receiptNumber` | AC-5.4 |
| `RECEIPT_NUMBER_LIMIT` | 409 | | 999,999 in a year |
| `NO_LATE_FEE` | 409 | | AC-12.3 |
| `LATE_FEE_ALREADY_WAIVED` | 409 | | AC-12.3 |
| `FLAT_HAS_BILLING_HISTORY` | 409 | `flatLabel` | AC-7.9 |
| `DOCUMENT_FAILED` | 500 | | E-16: the PDF could not be made |

Used as they are: `BILLING_BUSY`, `BILL_HAS_PAYMENT`, `BILL_ALREADY_CANCELLED`, `VALIDATION_FAILED`, the stale-version answer of `requireVersion`.
New validation keys: `cashLimit`, `receivedTooOld`, `reference`, `chequeNumber`, `chequeDate`, `fieldNotForMode`, `openingBoth`, `openingHasPayment` {receiptNumber}, `openingDateBeforeFirstMonth` {month}, `firstMonthAfterOpening` {date}, `lateFeeRate`, `lateFeeAmount`.

## 4. Data model
Copy the two files of `design-sql/` **unchanged** to `backend/src/main/resources/db/migration/`. V1 to V15 are never edited. There are two migrations so that slice A can be finished without slice B.

| Table | One row per | Notes |
|---|---|---|
| `payment` (V16) | payment | Receipt copies: society name, registration number, address, flat label, recorder, "As on" date |
| `opening_balance_setup` (V16) | society | The "As on" date |
| `opening_balance` (V16) | flat | `DUES` or `ADVANCE`; cleared = soft delete |
| `flat_due` (V16) | thing owed | V16 creates one for every existing live bill (AC-7.8) |
| `flat_credit` (V16) | source of money | Opening advance or payment |
| `money_allocation` (V16) | use of money | Released, never changed |
| `bill_late_fee` (V17) | new bill and late bill | Breakdown of the late-fee line |
| `late_fee_waiver` (V17) | bill | |

Changed: `bill_sequence` + `series`; `billing_settings` + 4 columns; `bill` + 5 columns; checks of `bill_line`.

**Entities** extend `BaseEntity` with `@SQLRestriction("deleted_at IS NULL")`. All columns of `Payment` are `updatable = false` except status and the four reversal columns; the new `bill` columns are `updatable = false`. References are plain UUID columns, as in F-004.

`ConstraintErrors` gets: `ux_payment_request`, `ux_payment_number`, `ux_flat_due_bill`, `ux_flat_due_opening`, `ux_flat_credit_payment`, `ux_flat_credit_opening`, `ux_opening_balance_flat`, `ux_opening_balance_setup_society` → `BILLING_BUSY`; `ux_late_fee_waiver_bill` → `LATE_FEE_ALREADY_WAIVED`. Under the lock they cannot fire.

## 5. Backend
All in `com.hsp.billing` unless named. One controller per resource: `PaymentController`, `FlatAccountController`, `OpeningBalanceController`, `DuesController`, `MyDuesController`, `MyPaymentController`.

### 5.1 Classes
| Class | Does |
|---|---|
| `AllocationPlanner` | Pure. Open dues + credits → pieces (5.2). Used by `DuesLedger` **and** by the preview E2 |
| `DuesLedger` | The only writer of the three ledger tables. `MANDATORY` transaction, `lock.requireHeld()` first |
| `NumberSeries` | `take(series, financialYear, count)` → first number |
| `PaymentService` | `record`, `reverse` |
| `PaymentQueryService`, `FlatAccountService`, `DuesListService` | Reads |
| `OpeningBalanceService`, `LateFeeWaiverService` | Writes |
| `LateFeeCalculator` (pure), `LateFeeReader` (queries) | 5.4 |
| `BillSettlements` | Settlement of one bill or of a page of bills, from the ledger |
| `BillPaymentPolicy` | Implements `BillCancellationPolicy` |
| `BillingFlatHistory` | Implements `com.hsp.flat.service.FlatHistoryLookup` |
| `BillingVisibility` | 7.2 |
| `ReceiptDocument`, `BillDocument` | Data → `PdfDocument` |

### 5.2 Ledger rules
**Order of dues (BR-3):** opening first, then `due_date`, then `bill_number` (it starts with the financial year). Inside a due: charges, then late fee.
**Order of credits (BR-4):** opening first, then `received_on`, then `receipt_number`.

**`settle(flatIds, newCreditId)`**: load the open dues and open credits of these flats in two queries, plan per flat, write one allocation per piece, raise `charges_paid`, `late_fee_paid` and `used`, and set `outstanding` and `remaining`. `origin` is `PAYMENT` for pieces of `newCreditId`, else `ADVANCE`. Every operation below ends with it.

| Operation | Steps before `settle` |
|---|---|
| Payment recorded | Insert its `flat_credit` |
| Payment reversed | Release all live allocations of its credit (`PAYMENT_REVERSED`), void the credit |
| Bills issued | Insert one `flat_due` per bill |
| Bills cancelled | Release all allocations of the dues (`BILL_CANCELLED`) and void the dues, **for all bills first**; then one `settle` for all flats |
| Late fee waived | Release the `LATE_FEE` allocations of the due (`LATE_FEE_WAIVED`) and set `late_fee_waived = late_fee` in the same change |
| Opening balance changed or cleared | Release everything from or to the old row (`OPENING_CHANGED`), void it, insert the new one |
| "As on" date changed | Update `due_date` of live opening dues and `received_on` of live opening credits |

"Release" = set `released_at` and `release_reason`, and lower the paid and used amounts. Nothing is deleted.

**Receipt allocation** of a payment = its allocations with `origin = PAYMENT`, **released or not**, added up per due, plus "Advance" = amount − their sum. **Current use** = its live allocations + what remains.

### 5.3 Bill run
`BillRunService.doRun`: lock → plan → `ChargeService.issue` → audit (+ `lateFeeTotal`).
1. `BillingPlanner.plan` asks `LateFeeReader` once for all flats and puts `lateFee` (amount and items, or null) on each `BillDraft`. A flat is skipped only when it has **no line and no late fee**. `BillDraft.total()` includes the late fee, and so does the cap (E-14). `perHead` stays per charge head; the late fee is `lateFeeTotal`.
2. `ChargeService.issue(run, request)`: numbers → bills with the rule of `request.lateFeeRule()` (null when Off) and `late_fee_total` → last line `PENALTY`, head name `Late fee` → `bill_late_fee` rows → `DuesLedger.openForBills(bills)`.
3. Screens translate a `PENALTY` line by its `source`, not by its name.

### 5.4 Late fee (requirements 4.2)
`R` = bill date. Three queries for the whole society, all projections:
- **Late bills:** `ISSUED` bills with a rule: id, flat, number, due date, rule, charges (from `flat_due`).
- **Money on charges:** live `CHARGES` allocations of bills joined to their credit: bill, `received_on`, sum.
- **Already charged:** sum of `bill_late_fee.amount` per late bill, only where the **holder** bill is `ISSUED`. Waived ones count.

For each late bill, with `unpaid(D) = charges − money with received_on <= D`:
```
lastGrace = dueDate + graceDays
if not (R > lastGrace) or unpaid(lastGrace) <= 0: skip this bill
walk the days dueDate+1 .. R-1 in stretches, cut at each received_on:
    sum  += unpaid × days      (exact BigDecimal, only where unpaid > 0)
    days += length of each stretch where unpaid > 0;  countedTo = the last such day
dueSoFar = SIMPLE_INTEREST: sum × rate / 36500, rounded ONCE, half up, 2 decimals
           FIXED_AMOUNT:    amount
now = dueSoFar − alreadyCharged;  now <= 0: nothing
```
A fixed fee can have `days = 0` (run on the day after the due date). Then `countedTo` = the due date and the bill shows the amount without days.

**Hint after a payment (AC-12.5):** for each bill on whose **charges** the new payment was allocated, name the live, unwaived holder bills where `received_on <= counted_to` (interest) or `received_on <= lastGrace` (fixed).

### 5.5 Recording and reversing a payment
`record`, one transaction:
1. `lock.acquireWaiting()` → `callers.requireStillAllowed(caller, PAYMENTS_MANAGE)`.
2. Is there a payment with this key? Same hash → return it (200). Other hash → `PAYMENT_ALREADY_SAVED`. The hash (SHA-256) covers the cleaned fields **and the caller's member id**, but not `confirmDuplicateReference`.
3. Check the fields. The flat must be live (`FlatBillingFacts.refs`).
4. Same reference on a `RECORDED` payment of the same mode (cheque: number and bank, ignoring case) and not confirmed → `PAYMENT_REFERENCE_USED`.
5. `receipt_date` = today IST. Number = `NumberSeries.take(RECEIPT, FinancialYear.of(receiptDate), 1)`. Copies: letterhead, flat label, recorder's name, "As on" date.
6. Save the payment, then `DuesLedger.addPayment`. Audit `PAYMENT_RECORDED`.

`reverse`: lock → caller → load (404) → **already reversed: `PAYMENT_ALREADY_REVERSED`** → `requireVersion` → set the reversal → ledger → audit. The status is checked before the version, so the second of two people gets the clear message.

### 5.6 Other services
- **Cancel a bill:** `BillPaymentPolicy.check(bills)` refuses when a bill has an allocation with `origin = PAYMENT` (**released or not**) whose credit is not voided. One query for all bills; the message names the one with the lowest bill number. Then cancel, then ledger.
- **Flat deletion:** `FlatCommandService.delete` asks every `FlatHistoryLookup` after its own check. `BillingFlatHistory` first takes `BillingLock.acquireWaiting()`, so no payment slips in, then looks for a bill, payment or opening balance, also cancelled, reversed or cleared. `FlatDetails.hasHistory` keeps its meaning.
- **Opening balances:** lock → caller → "As on" rules (AC-8.4) → check every row and collect all errors → versions → write. A row whose amount did not change is ignored. A changed row is refused with `openingHasPayment` when its dues have an allocation with `origin = PAYMENT` and a credit that is not voided. One audit row per changed flat, one for the date.
- **`BillingSettingsService.save`:** the first billing month must start after the "As on" date (R-1).
- **Dues list:** one JPQL sum per flat with an **interface projection**, labels from `FlatBillingFacts.labels()`; filter, sort (then by label) and page in Java; owner names only for the rows shown.
- **Bill list:** payment-status filter with an `exists` subquery on `FlatDue`; the settlements of one page in one query.

### 5.7 PDF (`com.hsp.common.pdf`)
`PdfDocument.create(title, pageMark)` → `heading`, `rows(label, value)`, `table(columns, rows)`, `note`, `stamp("CANCELLED")` → `byte[]`.
1. Clean every text once: NFC, then replace each code point without a glyph by `?` (leave out ZWJ and ZWNJ instead). Do it **before** measuring.
2. Wrap at the column width, also inside a word that is too long.
3. A table row never splits over two pages. The table header and the page mark (receipt or bill number) repeat on every page.
4. A4, margin 40 pt, "Page x of y". Document title = the number. No links, no actions, no pictures.
5. Fonts are read once at the start as bytes; each document embeds its own subset.

**Receipt** (content: requirements 5.4, English): all from the `payment` row and its allocations. Reversed: stamp "CANCELLED" and "Reversed on <date>: Cheque or payment failed" (or "Entered by mistake"). The reason text is not printed.
**Bill:** society, bill number, month, dates, flat, use, area, billed to, lines, late-fee breakdown, total, late fee waived, paid, outstanding "as on <dd-MMM-yyyy HH:mm> IST", rule in words, note. Rule in words: "Late fee: simple interest 12.00 % a year, counted per day from the day after the due date, 5 grace days" / "Late fee: ₹100.00 once, when unpaid after 5 grace days" / "No late fee".
**`RupeeWords`:** `105000.50` → `Rupees One Lakh Five Thousand and Fifty Paise Only`; `2000.00` → `Rupees Two Thousand Only`; `0.50` → `Fifty Paise Only`; `101.00` → `Rupees One Hundred One Only`.

## 6. Front-end
### 6.1 Shared (`packages/shared`)
| File | Content |
|---|---|
| `api/payments.ts`, `api/hooks/payments.ts` | All new calls and hooks. `useAfterBillChange` also refreshes payments, dues, accounts and my dues; every money change calls it |
| `api/requestKey.ts` | `newRequestKey()`: `crypto.randomUUID` when it exists, else a v4 UUID from `getRandomValues`, else from `Math.random` (React Native and plain http have no `randomUUID`; the key is not a secret) |
| `validation/payments.ts` | Payment form by mode, opening-balance row, late fee, reversal reason (reuse the rule of `cancelReasonSchema`) |
| `format/dues.ts` | Payment-status words, `dueLabel` ("Dues before 01-Dec-2026", "2026-27/000123 · Dec 2026"), late-fee rule in words |
| `format/reminderText.ts` | `buildReminderText(i18n.getFixedT(language), account)`: society, flat, total, overdue (only above 0), oldest due date. No name, number or link |
| `auth/menu.ts` | `{ labelKey: 'menu.myDues', path: '/my-dues', permission: 'MY_DUES', requiresFlat: true }` after My bills |
| `i18n/locales` | All texts in en, hi and mr in the same commit |

### 6.2 Screens
| ID | Web route | Phone route | Built from |
|---|---|---|---|
| S-27 Dues | `/dues` | `dues/index` | `ListPage`, `ListScreen` |
| S-28 Flat account | `/dues/[flatId]` | `dues/[flatId]/index` | `OpenDuesList` (new), reminder dialog or sheet |
| S-29 Record payment | `/dues/[flatId]/pay` | `dues/[flatId]/pay` | `AllocationList` (new), also on S-31 |
| S-30 Payments | `/payments` | `payments/index` | list kits |
| S-31 Payment details | `/payments/[id]`, `/my-payments/[id]` | `payments/[id]`, `my-payments/[id]` | one component, `scope="all"` or `"own"` |
| S-32 Opening balances | `/billing/opening-balances` | none | table; edits survive paging and filters |
| S-33 My dues & payments | `/my-dues` | `my-dues` | `OpenDuesList` |
| S-19, S-24 to S-26 | exist | exist (not S-19) | extended; "Waive late fee", "Cancel bill" and "Reverse payment" only on the web |

- **Tabs:** web `BillingTabs`: Dues, Bills, Payments, Opening balances, Bill runs, Charge heads, Settings. Phone: a small `BillingNav` (Dues, Bills, Payments) on top of these three lists. Register every new phone route in `mobile/app/(app)/_layout.tsx`.
- **`CancelBillsDialog`** becomes the general `ReasonDialog` with optional extra content. It says that residents can see the reason (BR-19), which dues open again (from `currentUse`), and which bill holds a late fee (AC-7.7).
- **Payment form:** the key is made when the form opens and kept for every try until a payment is saved; "Record another" makes a new one. The preview is asked 300 ms after the last change; an old answer never replaces a newer one. A failed save keeps all values. `PAYMENT_REFERENCE_USED` opens a confirm dialog and sends the same key with `confirmDuplicateReference: true`.
- **After saving**, the page shows the real allocation from the answer, the hints of AC-12.5 and "Download receipt". In slice A, before E13 exists, the button is left out and AC-3.3 stays ⚠️ until slice C.
- **Phone download** (`saveOrShareFile`): blob → `FileReader.readAsDataURL` → base64 → file in the cache folder (`expo-file-system`) → `expo-sharing`; delete the file afterwards. Tests mock both modules.
- The reminder screen says "HSP does not send this message."
- Links to the flat account from flat details and from a bill only with `DUES_VIEW` (AC-6.4).

## 7. Security design
### 7.1 Permissions
| New permission | Society Admin | Treasurer | Committee | Owner | Tenant | Family |
|---|---|---|---|---|---|---|
| `PAYMENTS_MANAGE` (record, reverse, opening balances) | Yes | Yes | No | No | No | No |
| `DUES_VIEW` (payments, dues, accounts, receipts) | Yes | Yes | No | No | No | No |
| `MY_DUES` | No | No | No | Yes | Yes | No |

Late-fee settings and waiver use `BILLING_MANAGE`. A committee person linked to a flat has the Owner or Tenant role too and gets `MY_DUES` through it.

### 7.2 What a resident sees (`BillingVisibility`)

> **Manager ruling 2026-12-21 (ruling 2, SEC-1, AC-15.4):** in the use of a payment (`GET /my-payments/{id}` and the resident receipt PDF) the rows the viewer may not see are folded into ONE last row of kind `OTHER`, "Other dues of the flat", amount = their sum, no bill number, month or due date. Hidden: `OPENING` and `ADVANCE` without a current Owner link on the flat; a `BILL` row that `BillingVisibility.canSeeBill` refuses. The committee (`GET /payments/{id}`, its receipt PDF) always sees every row. Built in `PaymentViews.resident(payment, viewerLinks)`.
From `FlatBillingFacts.billViewerLinks`: `visibleFrom` is "owner since" for an owner (null = no limit) and the move-in date for a tenant. With several links, one that allows is enough; for dues, an Owner link wins over a Tenant link on the same flat.

| Thing | Owner, no date | Owner since S | Tenant since S |
|---|---|---|---|
| Bill | all | bill date ≥ S, **or** live and outstanding > 0, **or** live with an allocation from a live payment received ≥ S | bill date ≥ S |
| Payment, receipt | all | received ≥ S | received ≥ S |
| Opening dues, advance | yes | yes | no |
| Money on a visible bill from something he may not see | not applicable | one sum `earlierPayments`, without number or date | the same, also for an opening advance |

Everything else is 404, also for PDFs. The extra bill ids of an owner come from two small queries per flat; the list adds them to its filter, so paging and counts stay right. `lateFeesElsewhere`, `currentUse` and `version` are never sent to residents.

### 7.3 Other rules
- RLS on all 8 new tables, no DELETE grant; 8 lines `new Line("S", true, Set.of("society_isolation"), "SIU")` in `RlsInventoryIT.EXPECTED`.
- Guards: the ADR-007 amendment of 2026-12-20 (three new ArchUnit rules, each with a bad and a good example).
- CORS: add `Idempotency-Key` to the allowed headers.
- **Audit** (`AuditAction`): `PAYMENT_RECORDED` (receipt number, flat label, amount, mode, received on), `PAYMENT_REVERSED` (+ kind, reason), `OPENING_BALANCE_CHANGED` (flat label, from, to), `OPENING_DATE_CHANGED` (from, to), `LATE_FEE_WAIVED` (bill number, flat label, amount, reason), `BILLING_SETTINGS_CHANGED` (+ late fee), `BILL_RUN` (+ `lateFeeTotal`). **Never** the payer's name or a reference.
- **Logs:** no payer, reference, amount or request body. The request log writes the path without the query; keep it so.
- Rate limits: B-004, unchanged.

## 8. Jobs and events
No new job. The automatic monthly run adds late fees and uses advances through the same `ChargeService.issue`. No notification is sent.

## 9. Instructions for the developer
**The stage is "Dev done" only when every task below is finished, with web and mobile screens.** A finished backend without screens is not Dev done. If you have to stop early, finish the task you are in, commit, leave the status as `Design done`, and write in `HANDOFF.md` which task is next.

**Rules for every task**
1. Order: T-1 to T-20. One commit per task: `F-005: dev — T-n <what>`. Push after each slice.
2. A task is done when its "Done when" is true **and** its tests of section 14 are green. Write the tests in the same task.
3. After an API change run `pnpm api:sync` with the backend running, and commit the new contract.
4. New texts in en, hi and mr in the same commit, in backend and shared files.
5. Something missing or contradictory here? Write it under "Deviations" in `03-dev-notes.md` and take the smallest safe choice. A change of API, schema or scope goes to the architect first.

### 9.1 Tasks
**Slice 0: carry-over**
| Task | What | Files | Done when |
|---|---|---|---|
| **T-1** (US-1) | Unique mobile numbers: one shared counter with a random start, in a range no other test uses (not `+916…`, `+9190000…`), used by `TestLogin.randomMobile()` and `MemberPersistenceIT`. Run-failure tests for **all three** codes. `BillingPlannerTest` with mocks for the 9 rules of AC-1.3. Job off in all tests: `registry.add("hsp.billing.auto-run-enabled", () -> "false")` in `TestDatabase.register`, because the tests with the `prod` profile start it today | `backend/src/test/**` only | 100,000 numbers without a repeat; the log of a full `verify` has no `CannotCreateTransactionException`; `git diff --stat` shows test files only |
| **T-2** (US-2) | The document corrections of AC-2.1 to 2.3 | F-004 `03-dev-notes.md`, `docs/FEATURE_REGISTRY.md`, `web/README.md` | Read once against the three ACs |

How to provoke the three failures without mocks: `BILL_NUMBER_LIMIT`: set `last_number = 999999` through `OwnerJdbc`. `CONCURRENT_CHANGE`: insert, as owner, a bill with the next number while the sequence is behind. `INTERNAL_ERROR`: a temporary trigger on `bill` made by the owner, only for this test's society, raising an error that is not class 23, dropped in `finally`. Each test checks: no bill, `last_number` unchanged, one run `FAILED` with the code.

**Slice A: payments**
| Task | What | Done when |
|---|---|---|
| **T-3** Schema and ledger | V16, entities, repositories, `NumberSeries` (and `ChargeService` uses it), `AllocationPlanner`, `DuesLedger` with **all** operations of 5.2 except the waiver, `BillingLock.acquireWaiting()`, RLS inventory, `HealthAndFlywayIT` list, ArchUnit rule for the ledger | `AllocationPlannerTest`, `NumberSeriesIT`, `V16BackfillIT`, `PaymentsRlsIT` green; all F-004 tests green |
| **T-4** Dues from bills | `issue` opens dues and uses advances; cancel with `BillPaymentPolicy` and ledger; flat deletion port | `BillSettlementIT`, `BillCancelIT`, `FlatDeletionIT` green |
| **T-5** Payments API | E1 to E6, permissions, audit, errors, texts, CORS header | `PaymentIT`, `PaymentValidationIT`, `PaymentIdempotencyIT`, `PaymentReversalIT`, `PaymentsQueryIT`, `PaymentConcurrencyIT`, permission matrix green |
| **T-6** Bills with settlement | E7 fields, filter, totals | `BillSettlementIT` green; contract synced |
| **T-7** Web A | Shared API, hooks, validation, texts; S-28, S-29, S-30, S-31, reverse, extended S-24 to S-26, tabs, links | Screen tests green; flow by hand: pay → result → details → reverse |
| **T-8** Mobile A | The same screens without reverse; `BillingNav` | Screen tests green; `expo export` works |

**Slice B: opening balances, dues list, late fee**
| Task | What | Done when |
|---|---|---|
| **T-9** Opening balances | E8, R-1 rule in billing settings | `OpeningBalancesIT`, `LedgerRandomIT` (200 sequences) green |
| **T-10** Dues list | E9 | `DuesListIT`, `DuesTimingIT` green |
| **T-11** Late-fee settings and engine | V17, E10, `LateFeeCalculator`, `LateFeeReader`, planner, `issue`, preview E12, audit | `LateFeeCalculatorTest`, `LateFeeRunIT`, `BillingSettingsIT`, **`WorkedExampleIT`**, `BillingTimingIT` green |
| **T-12** Waiver and hints | E11, waiver operation in the ledger (also added to `LedgerRandomIT`), AC-12.5, AC-7.7 | `LateFeeWaiverIT` green |
| **T-13** Web B | S-27, S-32, S-19 late fee, waive, late fee in preview and bill, reminder text (US-17) | Screen tests green; opening balances typed on two pages are saved together |
| **T-14** Mobile B | S-27, late fee on the bill, reminder with the share sheet | Screen tests green |

**Slice C: documents and residents**
| Task | What | Done when |
|---|---|---|
| **T-15** PDF component | PDFBox, fonts with licence file, `common.pdf`, `common.money`, two ArchUnit rules, `FileResponses` | `PdfDocumentTest`, `InrFormatTest`, `RupeeWordsTest` green; one page rendered to PNG and looked at |
| **T-16** Visibility | `BillingVisibility`, `MyBillsService` uses it, `earlierPayments`, E16, E17 | `OwnerVisibilityIT`, `MyDuesIT`, `MyPaymentsIT`, `MyBillsIT` green |
| **T-17** PDFs | E13, E14, E15, E18 | `ReceiptPdfIT`, `BillPdfIT` green |
| **T-18** Web C | S-33, own payment details, all download buttons | Screen tests green |
| **T-19** Mobile C | S-33, own payment details, `saveOrShareFile` with the two Expo modules (`npx expo install`) | Screen tests green; `expo export` works |

**End**
| Task | What | Done when |
|---|---|---|
| **T-20** | Merge `origin/housing_society_1`; `payments.spec.ts`, `my-dues.spec.ts`, `seed-payments.sql`; new tables in `reset.sql`, children first; new pages in `loaded-texts.spec.ts`; screenshots; registry; README release notes; `03-dev-notes.md` with the 109-row table | All commands of 10.1 green twice; CI green |

### 9.2 Size and time per slice (requirements section 13)
| Slice | ACs | Work | Rough agent time |
|---|---|---|---|
| 0 | 8 | Tests and documents | 20 to 30 minutes |
| A | 34 | E1 to E7, 4 new screens, ledger | 1 to 1.5 hours |
| B | 37 | E8 to E12, 2 new screens, late fee, reminder text | 1 to 1.5 hours |
| C + End | 30 (US-17 is built in B, US-18 runs through all) | PDF, visibility, browser tests | 1.5 to 2 hours |

The times are for the developer agent: code output plus test runs (a full backend run took 10 minutes in Phase 0). Failures that need several repair rounds come on top and cannot be foreseen. Time of the product owner for questions is not included.

### 9.3 Traps
| # | Trap | What to do |
|---|---|---|
| 1 | Opening dues stored as a `bill` | Never. It locks the first billing month and shifts rate months |
| 2 | Waiver writes to `bill` | Never. Only `late_fee_waiver` and `flat_due` |
| 3 | Late fee counts from zero at each run | Subtract what is already charged on live holder bills; round the **sum** once |
| 4 | Using the day of allocation | Use the credit's `received_on`, and allocations as they are now |
| 5 | Hibernate writes inserts before updates | `saveAndFlush` the voided opening due **before** inserting the new one, or `ux_flat_due_opening` fires |
| 6 | Plain UUID references: Hibernate does not know the order of the foreign keys | Flush in this order: payment → credit → allocations; bills → dues → allocations; bills → `bill_late_fee` |
| 7 | CHECKs on `flat_due` and `flat_credit` | Change paid, waived and outstanding together, without a flush in between |
| 8 | Settling after each cancelled bill of a month | Void all first, then settle once |
| 9 | Policy looks only at live allocations | `origin = PAYMENT` counts **also when released** (a waiver may have released part of it) |
| 10 | Receipt built from current allocations | Use `origin = PAYMENT`, released or not |
| 11 | Year of the receipt number | By **receipt date**, in IST. Bill: by bill date |
| 12 | Waiting on the lock with `pg_advisory_xact_lock` | No. Try every 100 ms for at most 3 seconds |
| 13 | Reading before the lock | Read flats, dues and payments only after it |
| 14 | `IllegalArgumentException` from PDFBox | Clean the text first (5.7) |
| 15 | `new Dto(...)` or other functions in JPQL | The build guard allows only a short list; use interface projections, `sum`, `case`, `coalesce` |
| 16 | `findBy…IN` with all bills of the society | Use society-wide projections (5.4) |
| 17 | Tests that move the clock | Add `MutableClock.setToday(LocalDate)` (noon IST); log in again after moving it; reset in `@AfterEach` |
| 18 | `crypto.randomUUID` on the phone | `newRequestKey()` |

### 9.4 F-004 tests that change on purpose
Change them, do not delete them, and list them in the dev notes: `BillCancelIT.policyRefusal` (list of bills), `FlatBillingFactsIT` (owner link has a date), `MyBillsIT` (owner scope), `BillingEntitiesIT` (line checks, sequence), `BillRunIT` (a flat with only a late fee is billed), `RlsInventoryIT`, `HealthAndFlywayIT`, `BillingPermissionMatrixIT`. **Any other F-004 test that turns red is a bug in the new code.**

### 9.5 Sub-cases that must have a test (missed in F-004)
- Concurrency tests run **ten rounds** each, in the normal build.
- **Every** failure code, not only the first.
- A clock set to a **given day**: due date, day after, last grace day, 31 March and 1 April, 29 February.
- A setting that changes **later**: late-fee rule changed between two runs; the old bill keeps its rule.

## 10. Instructions for the tester
Write `04-test-report.md` with one row for each of the **109 ACs** (table 14 gives the test names). ✅ needs a test you ran or a screen you saw.

### 10.1 What to run
```
cd backend; .\mvnw.cmd -B verify                          # full suite, twice
pnpm format:check; pnpm lint; pnpm typecheck; pnpm test   # from the root
pnpm --filter @hsp/web build; pnpm --filter @hsp/mobile export
docker exec hsp-postgres-1 psql -U hsp -d postgres -c "create database hsp_f005_e2e_1"
```
Playwright twice, each time on a **new** database, backend as `hsp_app` (`web/README.md`, "Browser tests"). Afterwards drop only the databases you made. A test that fails once is a defect, also when it passes alone.

### 10.2 Check by hand, with your own numbers
1. **Worked example 4.1**, every row, through the API with the clock set to each date. Compare all six amounts per row. `WorkedExampleIT` must do the same.
2. **Late fee**, calculate yourself with a calculator and compare:

| Case | Expected |
|---|---|
| AC-11.2 unpaid, run on 01-Jan | 15 days, ₹18.92 |
| AC-11.3 next run 01-Feb | 46 days = ₹58.04, minus 18.92 = ₹39.12 (the January bill adds its own late fee) |
| AC-11.4 ₹2,000.00 on 24-Dec | ₹13.66 |
| AC-11.5 paid in full on 28-Dec / on the due date | ₹13.88 / no line |
| 5 grace days, paid on 21-Dec / on 22-Dec | nothing / counted from 17-Dec |
| Fixed ₹100.00, three runs unpaid | ₹100.00 once |
| Fixed, run on the day after the due date | ₹100.00, bill readable without days |
| Payment recorded on 03-Jan, received 10-Dec | late fee stays, hint names the bill |
| Cheque reversed after the late-fee run | the next run charges the missing days |
| Rule 12 % → Off → 10 % over three months | each bill keeps its own rule |

3. **BR-5** for five flats after your own mix of at least ten actions.
4. **PDFs:** open a receipt and a bill. Render a page with a Devanagari name and ₹ and look at it. Extracted Devanagari text is not proof (ADR-014).

### 10.3 Edge cases
- Amount: 0.00, 0.01, 0.001, 9999999.99, 10000000.00; cash 199999.99 and 200000.00.
- Dates: today, tomorrow, 365 and 366 days back; cheque date one day after receipt, exactly 3 months before, one day more; receipt date 1 April with date received 30 March (E-7).
- Cheque number `000123`, 5 and 7 digits; reference in small letters, 5 and 36 characters.
- Same cheque number with the same bank in other letters, and with another bank.
- All 18 cases of requirements section 8.
- Opening balances: one wrong row among ten (nothing saved); both columns filled; date on the first day of the first billing month; clear after a direct payment and after an advance.
- A receipt with 40 allocations (pages, receipt number on each).
- Waive a late fee that is partly paid; cancel the bill and generate again (AC-11.12).

### 10.4 Concurrency (each ten rounds)
| Two at the same moment | Expected |
|---|---|
| Payments for the same flat | Both saved or one "busy"; two receipt numbers; BR-5 |
| The same form twice (same key) | One payment, both answers show it |
| Payment and bill run | One after the other or "busy"; advance right |
| Two reversals of one payment | One reversal; the other `PAYMENT_ALREADY_REVERSED` |
| Reversal and new payment | BR-5 |
| Payment and cancelling a bill it would settle | Never money on a cancelled bill |
| Payment and changed opening balance | BR-5 |
| Payment and deletion of the flat | Never a payment on a deleted flat |

### 10.5 Screens
Web: screenshots of S-19, S-24 to S-33, also at phone width, in English and one other language. Phone: automated tests only; **DC-9 stays "not run"** and is never reported as passed.

## 11. Instructions for the security tester
Write `05-security-report.md`. Only Critical and High findings block (ADR-008).

### 11.1 Access matrix
For **every** endpoint of 3.1 (18 lines): not logged in → 401; each of the six roles → as in 7.1 (403 when refused); a person before the welcome step → 403; a deactivated person → refused; another society's id → 404.

People to prepare: owner without a date, owner with a date, former owner, co-owner added later, tenant, former tenant, family member, a person who owns one flat and rents another.

| Try | Expected |
|---|---|
| New owner asks for a paid bill of the previous owner: list, details, PDF | 404, not in the list, not in `totalItems` |
| New owner asks for an unpaid old bill | Allowed, with `earlierPayments` and **no** receipt number, date or payer of the previous owner |
| New owner asks for the previous owner's payment or receipt | 404 |
| Tenant asks for opening dues or advance | Null; not derivable from the other numbers shown |
| Former owner or tenant | 404 for everything of the flat |
| Resident calls the committee endpoints | 403 |
| A foreign `flatId` in a filter, preview, payment, or opening-balance row | Empty list, 404 or field error; nothing saved and no label shown |

### 11.2 Database, as `hsp_app`
- Not bound: 0 rows in all 8 new tables. Bound to society A: no row of B; an insert or update with B's `society_id` is refused.
- `DELETE` and `TRUNCATE` refused on all 8.
- A composite foreign key to a flat, bill or payment of another society is refused.

### 11.3 Money tampering
- Negative, zero, exponent (`1e3`), `NaN`, very long numbers, a number instead of a string.
- Extra fields in the body: `status`, `receiptNumber`, `societyId`, `recordedByName`, `receiptDate` have no effect.
- `PUT`, `PATCH`, `DELETE` on a payment: 404 or 405.
- One `Idempotency-Key` with another amount, by another person, in another society.
- Reverse twice; reverse with an old version; waive twice; waive a cancelled bill.
- Raise the amount above what is owed: the rest is advance, never a negative due.

### 11.4 Free text and PDF
In payer, bank, remark, reasons and society name: `<b>A & B</b>`, `<img src="http://example.com/x">`, `&lt;`, `%s ${x} (a) \`, `=1+1`, 200 characters without a space, emoji, Tamil. Expected: shown as typed on screens and PDF (a character without a glyph as `?`), **no** request to an outside address, no link or action in the PDF, no 500. Control characters, line breaks and right-to-left marks are refused. The file name has only the number. PDF answers have `no-store` and `nosniff`; there is no address that works without a login.

### 11.5 Logs and audit
Record, reverse, waive, save opening balances, provoke each error, search by reference. Then search the **logs** for payer, reference, cheque number, bank, amount and mobile number: none. In **audit rows**: no mobile number, no resident's name, no reference; every action of BR-17 has its row.

### 11.6 Also
`osv-scanner` on the new dependencies (PDFBox, the two Expo modules); the three new ArchUnit rules have a failing example; `@SafeText` and length limits on every new text; a large `PUT /opening-balances` (5,001 rows) is refused.

## 12. Manager's sign-off checklist
1. 109 of 109 ACs with evidence in `03-dev-notes.md` **and** `04-test-report.md`; the same count in both.
2. Slice 0 changed only tests and documents (AC-1.5); B-039 and B-040 can be closed.
3. Web **and** mobile screens exist for every row of 6.2.
4. Backend suite green twice; `pnpm test`, lint, types, builds green; Playwright green twice on new databases as `hsp_app`; CI green on the last commit.
5. `WorkedExampleIT`, `LedgerRandomIT` (200 or more sequences), `PaymentConcurrencyIT` (ten rounds) green.
6. `DuesTimingIT` below 3 s; `BillingTimingIT` below 30 s and 60 s on CI.
7. The access matrix and the new-owner cases of 11.1 are in the security report; no Critical or High finding, no Critical or Major defect open.
8. V16 and V17 equal the files in `design-sql/` (or the difference is explained); V1 to V15 unchanged.
9. Hindi and Marathi texts complete; screenshots in the feature folder; registry updated.
10. ADR-014 and ADR-015 followed; amendments to ADR-007 and ADR-013 present. Decide on R-1 to R-7.
11. Backlog: DC-9 into B-007; sent reminders into the F-010 scope; B-038 closed by US-16.
12. Tell the product owner: check the late-fee limit with the auditor (Q9) **before** switching the late fee on; native check of the Hindi and Marathi texts stays with B-024.

## 13. Risks and refinements
### 13.1 Refinements for the Manager (no product-owner question)
| ID | About | Refinement | Why |
|---|---|---|---|
| R-1 | AC-8.4, 8.7 | The first billing month must start after the "As on" date, also when it is changed later | Otherwise one month could be in the opening dues and in a bill |
| R-2 | Deleted flats | A flat deleted before F-005 that still has live bills keeps their status, but is not in the dues list and cannot take a payment | Flats with billing history can no longer be deleted (AC-7.9), so no new case can arise |
| R-3 | AC-13.4, 13.5 | Characters outside Latin and Devanagari appear as "?" in PDFs | The embedded font has no glyph for them. "Shows exactly these characters" holds for the texts of AC-13.4 |
| R-4 | AC-7.3, US-16 | On a bill, a resident sees money from payments he may not see as one sum "Earlier payments" | Without it the receipt numbers and dates of the previous owner would be visible, against AC-16.2 |
| R-5 | AC-15.4 | The allocation on a payment is shown as on the receipt, also for a due the resident may not open; then without a link | The AC asks for "as on the receipt" | **Manager ruling 2026-12-21: R-5 rejected and replaced by ruling 2** (06-manager-review.md): rows the viewer may not see are folded into one `OTHER` row "Other dues of the flat" (see 7.2 note).
| R-6 | AC-15.5 | A Family-only member gets 403 on all "my" endpoints | As F-004 R-1 |
| R-7 | AC-3.7 | The same form sent again with changed values is refused with the number of the saved receipt | Otherwise a change would be lost without a word |

### 13.2 Risks
| Risk | What helps |
|---|---|
| Size: 109 ACs, two apps | Slices that can be finished alone; the rule at the top of section 9 |
| Money errors after long sequences | `LedgerRandomIT`, CHECKs in the database, one writer |
| Runs become too slow | Three queries instead of one per bill; `BillingTimingIT` in T-11, not at the end |
| Two new Expo modules | Only used in `saveOrShareFile`; checked on real phones with DC-9 |
| Late-fee limit by law | Not enforced; hint of Q9 on the settings screen |


## 14. Every AC: task, place, test (109 rows)
Test names are the ones to use. `web:` and `mobile:` are screen tests; `e2e:` is Playwright. An AC is done when **every** test of its row is green.

| AC | Task | Endpoint or screen | Test |
|---|---|---|---|
| 1.1 | T-1 | tests | `UniqueMobileTest` (100,000 numbers) |
| 1.2 | T-1 | tests | `BillRunFailureIT` (3 codes) |
| 1.3 | T-1 | tests | `BillingPlannerTest` (9 rules) |
| 1.4 | T-1 | tests | Search in the log of a full `verify` |
| 1.5 | T-1 | tests | `git diff --stat` of the T-1 commit |
| 2.1 | T-2 | F-004 `03-dev-notes.md` | Reading |
| 2.2 | T-2 | `FEATURE_REGISTRY.md` | Reading |
| 2.3 | T-2 | `web/README.md` | Reading |
| 3.1 | T-5, T-7, T-8 | E1, S-29 | `PaymentIT.account…`; web + mobile: `RecordPaymentScreen` |
| 3.2 | T-5, T-7, T-8 | E2, S-29 | `PaymentIT.previewEqualsTheLaterResult`; web + mobile: `RecordPaymentScreen` |
| 3.3 | T-5, T-7, T-17 | E3, E13, S-29 | `PaymentIT.record…`, `PaymentsAuditIT`; e2e: `payments` |
| 3.4 | T-5, T-7 | E3 | `PaymentValidationIT`; shared `payments.test.ts` |
| 3.5 | T-5 | E3 | `PaymentValidationIT.cashLimit` (199999.99 and 200000.00) |
| 3.6 | T-5, T-7, T-8 | E3, S-29 | `PaymentIT.duplicateReference…` (UPI, cheque, other mode, reversed one); web + mobile |
| 3.7 | T-5, T-7, T-8 | E3 | `PaymentIdempotencyIT`, `PaymentConcurrencyIT.sameForm`; shared `requestKey.test.ts` |
| 3.8 | T-5, T-7, T-8 | E3 | `PaymentConcurrencyIT.paymentAndRun`; web + mobile: values stay after "busy" |
| 3.9 | T-5 | E3 | `PaymentIT.duesChangedAfterThePreview` |
| 3.10 | T-5 | E3 | `PaymentIT.noDuesGivesAdvance` |
| 4.1 | T-3, T-9 | ledger | `AllocationPlannerTest`, `WorkedExampleIT` (10-Dec) |
| 4.2 | T-3 | ledger | `AllocationPlannerTest`, `WorkedExampleIT` (12-Dec) |
| 4.3 | T-4 | run | `BillSettlementIT.advanceUsedByManualAndSystemRun`, `WorkedExampleIT` (01-Jan) |
| 4.4 | T-9, T-12 | ledger | `LedgerRandomIT` (200 or more sequences, seed printed) |
| 4.5 | T-5 | E3 | `PaymentConcurrencyIT.twoPayments` (ten rounds) |
| 5.1 | T-5, T-7 | E6, S-31 | `PaymentReversalIT`, `PaymentsAuditIT`; web: `PaymentScreen` |
| 5.2 | T-5, T-11 | E6 | `PaymentReversalIT`, `WorkedExampleIT` (05-Jan) |
| 5.3 | T-5 | E6 | `PaymentReversalIT.otherAdvanceIsUsed` |
| 5.4 | T-5 | E6 | `PaymentReversalIT.twice`, `PaymentConcurrencyIT.twoReversals` |
| 5.5 | T-5 | E3 to E6 | `PaymentReversalIT.noChangeEndpoint` (405 or 404), `updatable=false` in `PaymentsEntitiesIT` |
| 5.6 | T-11 | run | `LateFeeRunIT.reversedPaymentCountsAsNeverReceived` |
| 6.1 | T-5, T-7, T-8 | E4, S-30 | `PaymentsQueryIT`; web + mobile: `PaymentsListScreen` |
| 6.2 | T-5, T-7, T-8 | E4, S-30 | `PaymentsQueryIT.totalsWithoutReversed` |
| 6.3 | T-5, T-7, T-8 | E5, S-31 | `PaymentsQueryIT.receiptAllocationAndCurrentUse`; web + mobile: `PaymentScreen` |
| 6.4 | T-7, T-8 | S-13, S-25 | web + mobile: link only with `DUES_VIEW` |
| 7.1 | T-6, T-7, T-8 | E7, S-24 to S-26 | `BillSettlementIT.status…`; web + mobile: `BillScreen` |
| 7.2 | T-6, T-7, T-8 | E7, S-24 | `BillSettlementIT.filterAndOutstandingTotal` |
| 7.3 | T-6, T-7, T-8 | E7, S-25 | `BillSettlementIT.details` |
| 7.4 | T-4 | cancel | `BillCancelIT.refusedWithADirectPayment`, `…afterReversalAllowed` |
| 7.5 | T-4 | cancel | `BillCancelIT.advanceComesBack` |
| 7.6 | T-4 | cancel month | `BillCancelIT.monthIsAllOrNothing` |
| 7.7 | T-12, T-13 | E7, S-25 | `LateFeeWaiverIT.lateFeesElsewhere`; web: cancel dialog |
| 7.8 | T-3 | V16 | `V16BackfillIT` (Flyway to 15, rows, then 16) |
| 7.9 | T-4 | flat deletion | `FlatDeletionIT` (bill, payment, opening balance; live and ended) |
| 8.1 | T-9, T-13 | E8, S-32 | `OpeningBalancesIT.list`; web: `OpeningBalancesScreen` |
| 8.2 | T-9, T-13 | E8, S-32 | `OpeningBalancesIT.allOrNothing`, `PaymentsAuditIT`; web |
| 8.3 | T-9, T-13 | E8 | `OpeningBalancesIT.amounts`, `.bothValues` |
| 8.4 | T-9 | E8 | `OpeningBalancesIT.asOnDate` (3 cases) |
| 8.5 | T-9 | E8 | `OpeningBalancesIT.changesDuesAndAdvanceAtOnce` |
| 8.6 | T-9 | E8 | `OpeningBalancesIT.refusedAfterADirectPayment`, `.acceptedOtherwise` |
| 8.7 | T-9 | E10 | `OpeningBalancesIT.isNotABill` |
| 8.8 | T-9, T-13 | E8 | `OpeningBalancesIT.staleVersion`; web: message |
| 9.1 | T-10, T-13, T-14 | E9, S-27 | `DuesListIT`; web + mobile: `DuesListScreen` |
| 9.2 | T-10, T-13, T-14 | E9, S-27 | `DuesListIT.filters` (band edges 30, 31, 60, 61, 90, 91) |
| 9.3 | T-10 | E9 | `DuesListIT.totalsOfTheFilter` |
| 9.4 | T-5, T-7, T-8 | E1, S-28 | `PaymentIT.account…`; web + mobile: `FlatAccountScreen` |
| 9.5 | T-10 | E9 | `DuesListIT.overdueFromTheNextDay` (bill and opening dues) |
| 9.6 | T-10 | E9 | `DuesTimingIT` (2,000 × 24, below 3 s) |
| 10.1 | T-11 | E10 | `BillingSettingsIT.lateFeeIsOffAtFirst` |
| 10.2 | T-11, T-13 | E10, S-19 | `BillingSettingsIT.interestLimits`; web: 12.00 proposed, hint |
| 10.3 | T-11, T-13 | E10, S-19 | `BillingSettingsIT.fixedLimits` |
| 10.4 | T-11 | E10 | `BillingSettingsIT.lateFeeErrorsAuditAndVersion` |
| 10.5 | T-11, T-17 | E7, E14 | `LateFeeRunIT.billKeepsItsRule`, `BillPdfIT.ruleInWords` |
| 11.1 | T-11, T-13, T-14 | run, S-25 | `LateFeeRunIT.lineAndItems` (by hand and system); web + mobile |
| 11.2 | T-11 | run | `LateFeeCalculatorTest` |
| 11.3 | T-11 | run | `LateFeeCalculatorTest`, `LateFeeRunIT.cumulative` |
| 11.4 | T-11 | run | `LateFeeCalculatorTest` |
| 11.5 | T-11 | run | `LateFeeCalculatorTest` (late, on time, in grace) |
| 11.6 | T-11 | run | `LateFeeCalculatorTest.grace` |
| 11.7 | T-11 | run | `LateFeeCalculatorTest.fixed`, `LateFeeRunIT.fixedOnce` |
| 11.8 | T-11 | run | `LateFeeRunIT.notOnLateFeeOpeningOrOldBills` |
| 11.9 | T-11, T-13 | E12, S-23 | `LateFeeRunIT.previewEqualsRunAndSavesNothing`; web: preview |
| 11.10 | T-11 | run | `LateFeeRunIT.billWithOnlyALateFee`, `BillingPlannerTest` |
| 11.11 | T-11 | run | `LateFeeRunIT.twoMonthsOnOneDay` |
| 11.12 | T-12 | run | `LateFeeWaiverIT.cancelAndGenerateAgain` |
| 11.13 | T-11 | run | `BillingTimingIT` (late fees on half, advances on a quarter) |
| 12.1 | T-12, T-13 | E11, S-25 | `LateFeeWaiverIT.waive` (bill row unchanged), `PaymentsAuditIT`; web |
| 12.2 | T-12 | E11 | `LateFeeWaiverIT.paidPartIsUsedAgain` |
| 12.3 | T-12 | E11 | `LateFeeWaiverIT.refused` (3 cases) |
| 12.4 | T-12 | run | `LateFeeWaiverIT.daysNotChargedAgain` |
| 12.5 | T-12, T-13, T-14 | E3, S-29 | `LateFeeWaiverIT.hintForABackdatedPayment`; web + mobile |
| 13.1 | T-17, T-18, T-19 | E13, E18 | `ReceiptPdfIT.contentAndName`; e2e: download |
| 13.2 | T-17 | E13 | `ReceiptPdfIT.staysTheSame` (society, flat, reversal of another payment, waiver) |
| 13.3 | T-17 | E13 | `ReceiptPdfIT.cancelled` |
| 13.4 | T-15, T-17 | E13 | `PdfDocumentTest.textIsTakenLiterally`, `.noLinksOrActions`, ArchUnit, `ReceiptPdfIT.freeText` |
| 13.5 | T-15 | E13 | `PdfDocumentTest.devanagariAndRupeeHaveGlyphs`, rendered page |
| 13.6 | T-15 | E13 | `InrFormatTest`, `RupeeWordsTest` |
| 13.7 | T-15, T-17 | E13 | `PdfDocumentTest.longTable`, `ReceiptPdfIT.fortyAllocations` |
| 13.8 | T-17 | E13, E18 | `ReceiptPdfIT.access`, permission matrix |
| 14.1 | T-17, T-18, T-19 | E14, E15 | `BillPdfIT.content`; web + mobile: button |
| 14.2 | T-17 | E14, E15 | `BillPdfIT.cancelled` |
| 15.1 | T-16, T-18, T-19 | E16, S-33 | `MyDuesIT.owner`; web + mobile: `MyDuesScreen`; e2e: `my-dues` |
| 15.2 | T-16 | E16, S-33 | `MyDuesIT.tenant` |
| 15.3 | T-16, T-18, T-19 | E17, S-33 | `MyPaymentsIT.list` |
| 15.4 | T-16, T-18, T-19 | E17, S-31 | `MyPaymentsIT.details`; web + mobile: `PaymentScreen` own |
| 15.5 | T-16, T-18 | E17, E18 | `MyPaymentsIT.notFoundAndFamily`; `menu.test.ts` |
| 15.6 | T-18, T-19 | S-33 | web + mobile: `MyDuesScreen` "No dues" |
| 16.1 | T-16 | E7 | `OwnerVisibilityIT` (each of the 3 reasons alone) |
| 16.2 | T-16 | E17 | `OwnerVisibilityIT.payments` |
| 16.3 | T-16 | E7 | `OwnerVisibilityIT.stillVisibleAfterPaying` |
| 16.4 | T-16 | E7, E17 | `OwnerVisibilityIT.withoutDate` |
| 16.5 | T-16, T-17 | E7, E15 | `OwnerVisibilityIT.notFoundInListDetailsAndPdf` |
| 17.1 | T-13, T-14 | S-28 | shared `reminderText.test.ts` (3 languages); web: copy; mobile: share sheet |
| 17.2 | T-13, T-14 | S-28 | `reminderText.test.ts` (no number, name, link); web + mobile: hint |
| 17.3 | T-13, T-14 | S-28 | web + mobile: `FlatAccountScreen` without dues |
| 18.1 | T-3, T-11 | V16, V17 | `RlsInventoryIT` (8 tables) |
| 18.2 | T-3, T-5, T-17 | all | `PaymentsRlsIT`, `PaymentsSocietyIT` |
| 18.3 | T-5, T-9 to T-17 | all | `BillingPermissionMatrixIT` (6 roles × E1 to E18), `menu.test.ts` |
| 18.4 | T-5, T-9, T-12 | all writes | `PaymentsAuditIT` (every action of BR-17; no name or number) |
| 18.5 | T-5, T-17 | all | `PaymentsLogIT`; money as string in `PaymentIT` |
| 18.6 | every | all | i18n key test (exists); e2e: `loaded-texts` |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V16__payments.sql`, `design-sql/V17__late_fee.sql`, ADR-014, ADR-015 exist; status Design done |
| **Command** | `/next-step F-005` |
| **Waiting on you** | Nothing |

After that, run: `/next-step F-005` (→ tester), only when the status is Dev done.

**Copy-paste prompt:**
> Use the **developer** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`).
> 1. Read first: `CLAUDE.md` → `02-design.md` section 9, then sections 0 to 8 and 14 → `01-requirements.md` (sections 3, 4.1, 4.2, 5) → ADR-014, ADR-015 and the 2026-12-20 amendments of ADR-007 and ADR-013 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md`.
> 2. Work on branch `feature/F-005-payments-dues`. Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` and both files in `design-sql/` exist, status is Design done, the working tree is clean. If not, stop and report BLOCKED.
> 4. Your task: build T-1 to T-20 in this order, one commit per task, push after each slice → deliver code, tests, web and mobile screens and `03-dev-notes.md` with one row for each of the 109 ACs.
> 5. Focus on: the traps of 9.3 and the sub-case tests of 9.5. Reuse: `ChargeService.issue`, `BillingLock`, `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage`/`ListScreen`. Watch out: the stage is not Dev done until the web and mobile screens exist; opening dues are not a bill; a waiver never changes the bill; the late fee is cumulative.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
