# F-006 Extra / one-time charges: Technical design
**Author:** architect · **Date:** 2026-12-23 · **Version:** 1 · **Based on:** `01-requirements.md` v1 · **Branch:** `feature/F-006-extra-charges`

**Inputs:** `01-requirements.md` (8 stories, **58 ACs**, Q1 to Q13 with the default applied), F-004, F-005 and F-010 designs and code, ADR-005, 007, 012, 013, 015, 016. **Decision record:** ADR-013 amended 2026-12-23 (no new ADR). **SQL, ready to copy:** `design-sql/V20__one_time_charges.sql`.

**Where to start reading**
| You are | Read |
|---|---|
| Developer | Section 9 first, then 0 to 8 |
| Tester | Section 10, then 3, 5 and 12 |
| Security tester | Section 7 and 10.4, then 3 |
| Manager | Sections 11 and 12 |

**The AC count is 58 for everybody:** US-1 7, US-2 8, US-3 8, US-4 4, US-5 8, US-6 6, US-7 8, US-8 9. Section 12 has one row for each.

**Checked during the design (2026-12-23):**
- **The BA's nine traps were read against the code and are all true** (section 0.3 says where each one is and what the design does).
- `design-sql/V20__one_time_charges.sql` was applied after V1 to V19 on PostgreSQL 16.16 in a throw-away database (removed afterwards). 16 probes: a monthly bill of the old shape and a one-time bill of the new shape pass every CHECK; a one-time bill with a month, with a run or with a late-fee part, a monthly bill without a month or with a title, a due date 61 days after the bill date, a one-time line with a head or with method Per unit, a charge with a rate of 1,000.01 per sq.ft, with "Rented flats" or half cancelled are refused by the named CHECK; `hsp_app` without a bound society sees 0 rows of `one_time_charge` and may not delete.
- **Not checked:** speed (AC-1.7, AC-2.8, AC-7.7) and the late-fee amount of AC-3.5. They are proven by the developer's tests (T-3, T-6).

## 0. Decisions
### 0.1 Design questions D-1 to D-7
| ID | Question | Decision |
|---|---|---|
| D-1 | Where does the charge live, how do bills point to it? | New table `one_time_charge` (title, category, description, method, rate, applies to, charge date, due date, number of flats, total, who and when, request key and hash, whole-charge cancellation). A bill points to it with `bill.one_time_charge_id`. **The flats of a charge are its bills**: no join table. `bill.bill_run_id` becomes nullable; a one-time bill has **no bill run**. A CHECK ties the shape to the kind |
| D-2 | What is `billing_month` of a one-time bill, how is AC-8.7 kept? | **NULL.** A one-time bill has no billing month (AC-4.4). A NULL can never be mistaken for a month: `max(billing_month)` ignores it, and code that forgets the kind fails loudly instead of silently locking a month. Also: `BillRepository.latestMonth` and the "bills exist" check ask for kind `MONTHLY` explicitly. No `bill_run` row is written, so the automatic run and S-22 never see a charge |
| D-3 | Repeated request, and "what I confirmed is what is issued" | Two separate guards. **Repeat:** header `Idempotency-Key` (a UUID made when the form opens, as for payments), stored in `one_time_charge.request_key` with a hash of the content; under the billing lock a known key with the same content returns the same charge, with other content 409 `CHARGE_ALREADY_ISSUED`; `ux_one_time_charge_request` is the second guard. **Confirm:** the preview returns `previewToken` = SHA-256 over the form, the charge date and every flat with its area and amount. Issue plans again under the lock and compares; different → 409 `CHARGE_PREVIEW_STALE`. The token is not a secret: the server always works the plan out itself |
| D-4 | New kind and source | `BillKind.ONE_TIME`, `BillLineSource.ONE_TIME_CHARGE` (the names ADR-013 planned). CHECKs replaced in **V20**; V15 and V17 are not edited. `PENALTY` stays the late fee |
| D-5 | Where a month is printed | One list in 5.6. Bills copy `title`, `charge_category` and `description`, so every list, receipt row and PDF prints the title from the bill alone. `BillingCalendar.toMonth(null)` returns null (eight call sites become safe with one change). Receipts are built from the stored payment plus the bills of its allocations; a bill never changes, so the title on a receipt cannot change |
| D-6 | Permissions | Reuse `BILLING_MANAGE` (preview, issue, cancel) and `BILLS_VIEW` (list, details). Both are held by Society Admin and Treasurer only, which is exactly section 4a. No new permission |
| D-7 | Does the design change the flat module? | **No.** It only calls `FlatBillingFacts.billableFlats()`, `refs()` and `billViewerLinks()` as they are. **B-048 stays in the Phase 1 phase-end fix round** |

### 0.2 Constraints C-1 to C-5
| ID | How the design keeps it |
|---|---|
| C-1 | `OneTimeChargePlanner.plan(command, today)` + `OneTimeChargeIssuer.issue(command, plan, memberId, requestKey, requestHash)` are the one operation. They know nothing of HTTP, preview tokens or screens. F-015 calls them for one flat inside its own transaction after `BillingLock.acquireWaiting()`, with the booking id as request key. F-015 adds a category value (two CHECKs in its migration), not a copy |
| C-2 | Bills and numbers: only `ChargeService.issue`. Ledger: only `DuesLedger` (called by `issue` and `BillCancelService`). Visibility: only `BillingVisibility`; it has no rule by kind, so one-time bills follow the bill rule with no change. The ArchUnit rules of F-004 and F-005 stay as they are |
| C-3 | Nothing is stored on a bill or a charge that can be read: charge status, live and cancelled bills, live total and outstanding come from grouped queries (5.5). The only columns of `one_time_charge` written after issue are the three of "whole charge cancelled" (data 5.1 asks for reason, who, when) |
| C-4 | `CHARGE_ISSUED` is a bean in `BillingNotificationTypes`, three Template keys per language, one case in `BillingNotificationAudience`, one method in `BillingNotifications`. No file in `com.hsp.notification` changes |
| C-5 | Every refinement of 11.2 was checked against section 7; the column "Security" there says what was looked at |

### 0.3 The nine traps (requirements section 13), verified
| # | Found in the code | Design |
|---|---|---|
| 1 | `V15` `ck_bill_kind IN ('MONTHLY')`; `V17` `ck_bill_line_source IN ('CHARGE_HEAD','PENALTY')`, `ck_bill_line_basis`, `ux_bill_line_penalty`. `ChargeService` writes the late fee as `PENALTY` | V20 replaces the three CHECKs. A fine is a `ONE_TIME_CHARGE` line with category `FINE`. `ChargeService` refuses a one-time draft that carries a late fee; `ck_bill_kind_shape` refuses `late_fee_total <> 0` on a one-time bill |
| 2 | `BillDraft.LineDraft(headId, …)`; `ChargeService.issue` sets `chargeHeadId` and leaves the default source | `LineDraft` gets `source` (old constructor = `CHARGE_HEAD`); `issue` writes it |
| 3 | `Bill.billRunId` `nullable = false`; `BillingAutoRun` asks `runs.existsByBillingMonthAndStatus(current, DONE)`; S-22 lists `bill_run` | No `bill_run` row for a charge. `issue(IssueOrigin, …)` takes a run **or** a charge |
| 4 | `BillRepository.latestMonth()` = `max(billingMonth)` over all bills (used by `BillingCalendar.firstOpenMonth`, `billedUpTo`, so by `ChargeHeadService` rate months); `existsBy()` used twice in `BillingSettingsService` (lock of the first month, flag in the view) | D-2 |
| 5 | `BillRepository.lateBills` has no kind filter and needs `lateFeeMethod is not null`; the rule comes only from `IssueRequest.lateFeeRule` | The issuer passes `BillingPlanner.ruleOf(settings)` (null when Off or never saved). `OneTimeLateFeeIT` fails if it is forgotten |
| 6 | `ck_bill_due` 60 days; `bill_line.head_name` 60; `bill.note` 500 = society note | Due date 0 to 60 days; title 3 to 60 is the line name; the description has its own column `bill.description` (200); `note` stays the society note |
| 7 | `BillingNotifications.billsIssued` reads `idsAndFlatsOfRun(runId)` | One-time bills have no run id, so they can never get `BILL_ISSUED`. `chargeIssued` reads the bills of the charge. Template with `{title}` |
| 8 | `BillCancelService.cancelMonth` and `BillingPlanner` pass `BillKind.MONTHLY` | Kept, and a one-time bill has no month to match. But `doCancel` calls `toMonth(b.getBillingMonth())` for the audit row: **it would throw for a one-time bill** (5.4) |
| 9 | `ux_bill_live_month` is `WHERE kind = 'MONTHLY'` | `ux_one_time_charge_request` (one charge per request key) and `ux_bill_charge_flat` (a charge bills a flat once) |

## 1. Reuse plan (reuse-check run on the registry and the code, 2026-12-23)
| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Write bills, numbers, dues, use advances | `ChargeService.issue`, `BillDraft`, `NumberSeries`, `DuesLedger.openForBills` | **Extend** (`IssueOrigin`, `ChargeText`, line `source`); old signature kept | ADR-013, ADR-015; old callers and tests compile unchanged |
| Amount per flat | `ChargeCalculator.amount(method, rate, quantity)` | Reuse as-is | Fixed per flat and Per sq.ft exist, half up |
| Limits of a rate | `ChargeRules` | **New** `OneTimeChargeRules` (pure, static) | Other limits (fixed up to 99,99,999.99, no Per unit, due date, flats); same shape and message keys as `ChargeRules` |
| Lock | `BillingLock.acquireWaiting()` for issue, `acquire()` for cancel | Reuse as-is | ADR-013 amendment |
| Save once | `PaymentService.parseKey` and `hash` (private) | **Extract** to `RequestKeys` (`com.hsp.billing.service`): `parse(header)`, `sha256(parts…)`; `PaymentService` uses it | Second user; no copy. `PaymentIdempotencyIT` stays as it is |
| Flats with use, area, owner names | `FlatBillingFacts.billableFlats()`, `refs()` | Reuse as-is | Selected flats are filtered in Java from the one bulk read (2,000 flats, four queries). No new method in the flat module (D-7) |
| Late-fee rule to copy | `BillingPlanner.ruleOf(BillingSettings)` | Reuse as-is | Null-safe already |
| Late fee of an overdue one-time bill | `LateFeeReader`, `LateFeeCalculator`, `BillingPlanner` | Reuse as-is, **no change** | They read every live bill that carries a rule |
| Cancel one bill | `BillCancelService.cancel`, `BillPaymentPolicy`, `DuesLedger.cancelBills` | Reuse; fix the audit detail for a bill without a month | AC-5.1, 5.2, 5.7 |
| Cancel a whole charge | `BillCancelService.cancelMonth` | **Extend**: private `cancelAll(live, reason, caller)` used by `cancelMonth` and the new `cancelCharge` | One body for "cancel a set of bills" |
| Bill to DTO, lists | `BillMapper`, `BillQueryService`, `MyBillsService`, `BillSettlements` | Extend (fields, two filters, order) | 5.6 |
| Dues, flat account, payment rows | `FlatAccountService`, `MyDuesService`, `PaymentViews`, `DuesListService` | Extend the two row DTOs (`billKind`, `title`); services otherwise unchanged | They work on dues, not on kinds |
| What a resident sees | `BillingVisibility`, `PaymentViews.fold` | Reuse as-is, **no change** | BR-11 |
| PDFs | `DocumentService`, `PdfDocument` | Extend (heading and rows by kind, title in the receipt row) | AC-3.8, AC-6.4 |
| Notification | `BillingNotificationTypes`, `BillingNotifications`, `BillingNotificationAudience`, `BillingSourceAccess` (Source `BILL`), `notificationTarget` | Extend (one type); source access and target unchanged | F-010 recipe 2.3 |
| Names of members | `ResidentAccessService.summaries` | Reuse | "issued by", "cancelled by" |
| Text rules | `@SafeText` (default mode: text may start with `<`), `TextRules` | Reuse | BR-15, AC-6.4 |
| Audit, time, errors, caller check | `AuditLog`, `BusinessTime`, `HspException`, `ConstraintErrors`, `CallerCheck.requireStillAllowed` | Reuse | |
| Web list, form, dialogs | `ListPage`, `DataTable`, `FilterBar`, `FlatPicker`, `TextField`, `TextAreaField`, `NativeSelect`, `FormAlert`, `DetailsList`, `BillingTabs`, `BillStatusBadge`, `BillLinesTable`, `CancelBillsDialog` (already takes a typed confirmation), `ConfirmDialog` | Reuse / extend | Section 6 |
| Mobile | `ListScreen`, `BillScreen`, `BillsListScreen`, `MyBillsScreen`, dues and payment components | Extend (view only) | Q9 |
| Shared | `dueLabel`, `formatInr`, `formatDateOnly`, `formatMonth`, `newRequestKey`, `useListState`, zod helpers | Extend `dueLabel`; new `billLabel` | One place prints "month or title" |
| Tests | `BillingApi`, `BillingTestData`, `PaymentsTestData`, `ResidentWorldSupport`, `TimeTravelSupport`, `LedgerSupport`, `Br5Check`, `LedgerRandomIT`, `BillingTimingIT`, `NotificationTimingIT`, `AbstractPermissionMatrixIT`, `RlsInventoryIT`, `HealthAndFlywayIT` | Extend | US-8 |
| Charge with its own life (list, details, cancel) | none (`BillKind` has only `MONTHLY`; no `OneTime*` class, table or screen exists) | **New**: `one_time_charge`, `OneTimeCharge*` classes, S-42 to S-44 | Nothing existing holds "one decision to charge" |

## 2. Generic building blocks (developer adds each to `FEATURE_REGISTRY.md`)
| Block | Where | Used by |
|---|---|---|
| `ChargeService.issue(IssueOrigin, IssueRequest)` with `IssueOrigin.run(id)` / `IssueOrigin.charge(id)` and `ChargeText` | `com.hsp.billing.service` | F-004, F-006, F-015 |
| `OneTimeChargePlanner` + `OneTimeChargeIssuer`: "charge these flats this amount once" without a screen | `com.hsp.billing.service` | F-006, F-015 (C-1) |
| `RequestKeys` (parse an `Idempotency-Key`, hash the content) | `com.hsp.billing.service` | payments, one-time charges, later F-013 |
| `BillCancelService.cancelAll` (private body for a set of bills) | `com.hsp.billing.service` | month, charge |
| `billLabel(bill, t)` and `dueLabel` with a title | `packages/shared/format` | every web and mobile place that names a bill |
| `ChargePreviewPanel` is **not** generic: it shows one line per flat; the monthly `BillPreviewPanel` shows heads. No shared component is forced | | |

## 3. API contract
Base `/api/v1`. Money is a decimal string, dates `YYYY-MM-DD`, lists `{items, page, size, totalItems}` (ARCHITECTURE section 3). After each API task: `pnpm api:sync`.

### 3.1 Endpoints
| # | Method | Path | Permission | Request | Answer | Errors |
|---|---|---|---|---|---|---|
| E1 | GET | `/one-time-charges/defaults` | `BILLING_MANAGE` | — | `ChargeDefaults` | — |
| E2 | POST | `/one-time-charges/preview` | `BILLING_MANAGE` | `OneTimeChargeForm` | 200 `ChargePreview` | 400 `VALIDATION_FAILED`, 422 `CHARGE_AMOUNT_OUT_OF_RANGE` |
| E3 | POST | `/one-time-charges` | `BILLING_MANAGE` | header `Idempotency-Key`; `OneTimeChargeIssueRequest` | **201** `OneTimeChargeDetails` (new), **200** the same (repeat) | 400, 409 `BILLING_BUSY`, 409 `CHARGE_PREVIEW_STALE`, 409 `CHARGE_ALREADY_ISSUED`, 422 `CHARGE_AMOUNT_OUT_OF_RANGE`, 422 `CHARGE_ISSUE_FAILED` |
| E4 | GET | `/one-time-charges` | `BILLS_VIEW` | `category`, `chargeDateFrom`, `chargeDateTo`, `search`, `page`, `size`, `sort` | `OneTimeChargePage` | 400 |
| E5 | GET | `/one-time-charges/{id}` | `BILLS_VIEW` | — | `OneTimeChargeDetails` | 404 |
| E6 | POST | `/one-time-charges/{id}/cancel` | `BILLING_MANAGE` | `CancelChargeRequest` | 200 `OneTimeChargeDetails` | 400, 404, 409 `BILLING_BUSY`, 409 `BILL_HAS_PAYMENT`, 409 `CHARGE_ALREADY_CANCELLED` |
| E7 | GET | `/bills` (extended) | `BILLS_VIEW` | new: `kind` (`MONTHLY`, `ONE_TIME`), `chargeId`; sort field `billDate` | items get `kind`, `title` | as today |
| E8 | GET | `/bills/{id}`, `/my-bills/{id}` (extended) | as today | — | `BillDetails` gets `title`, `category`, `description`, `oneTimeChargeId`; `billingMonth` is null for a one-time bill | as today |
| E9 | GET | `/my-bills` (extended) | `MY_BILLS` | sort field `billDate` | items get `kind`, `title` | as today |
| E10 | — | Every answer with `OpenDue` or `DueAllocation` (flat account, record payment preview and result, payment details, my dues, my payments) | as today | — | rows get `billKind`, `title` | as today |
| E11 | POST | `/bills/{id}/cancel` | `BILLING_MANAGE` | unchanged | unchanged; works for both kinds | unchanged |
| E12 | GET | bill PDF and receipt PDF endpoints (committee and "my") | as today | — | content by kind (5.7) | as today |

No endpoint changes an issued charge or a bill other than the two cancels (AC-5.5). `POST /bills/cancel-month` is unchanged and never touches a one-time bill.

### 3.2 Requests
```jsonc
// OneTimeChargeForm (E2, and inside E3)
{ "title": "Lift repair contribution",        // required, 3..60 after strip, @SafeText
  "category": "REPAIRS",                      // REPAIRS | EVENT | FINE | OTHER
  "description": "As decided in the SGM of 12-Dec-2026",   // optional, <= 200, @SafeText; blank = null
  "method": "FIXED_PER_FLAT",                 // FIXED_PER_FLAT | PER_SQFT   (PER_UNIT → validation.methodNotAllowed)
  "rate": "10000.00",                         // the amount per flat, or the rate per sq.ft
  "appliesTo": "ALL_FLATS",                   // ALL_FLATS | SELECTED_FLATS  (RENTED_FLATS → validation.appliesToNotAllowed)
  "flatIds": [],                              // SELECTED_FLATS: 1..5000 ids, no repeats; ALL_FLATS: empty or absent
  "dueDate": "2027-01-07" }                   // today .. today + 60 (IST)
// OneTimeChargeIssueRequest (E3)
{ "charge": { …OneTimeChargeForm… }, "previewToken": "<64 hex characters from E2>" }
// CancelChargeRequest (E6)
{ "reason": "Wrong amount, charge issued again", "confirmLiveBills": 248 }   // reason 5..200 @SafeText
```
The charge date is never sent: it is the server's today in Asia/Kolkata.

### 3.3 Validation (`OneTimeChargeRules`, the same keys in `packages/shared/validation/charges.ts`)
| Field | Rule | Key |
|---|---|---|
| `title` | required; 3 to 60; `@SafeText` | `validation.required`, `validation.size`, `validation.text` |
| `category`, `method`, `appliesTo`, `dueDate`, `rate` | required | `validation.required` |
| `description` | at most 200; `@SafeText` | `validation.size`, `validation.text` |
| `method` | not `PER_UNIT` | `validation.methodNotAllowed` |
| `appliesTo` | not `RENTED_FLATS` | `validation.appliesToNotAllowed` |
| `rate` | at most 2 decimals; Fixed per flat 0.01 to 9999999.99; Per sq.ft 0.01 to 1000.00 | `validation.decimals`, `validation.rateRange` (`min`, `max`) |
| `dueDate` | today to today + 60 | `validation.dateRange` (`min`, `max`) |
| `flatIds` | Selected flats: at least 1, at most 5000, no repeat, every id a live flat of the society (another society's or a deleted flat is the same "not found") | `validation.flatsRequired`, `validation.size`, `validation.duplicate`, `validation.flatNotFound` |
| `flatIds` | All flats: must be empty | `validation.flatsNotForAll` |
| `appliesTo` | All flats in a society without flats | `validation.noFlats` |
| `previewToken` | required, `^[0-9a-f]{64}$` | `validation.required`, `validation.invalid` |
| `Idempotency-Key` | required, a UUID (field name `idempotencyKey`, as for payments) | `validation.required`, `validation.invalid` |
| `confirmLiveBills` | required; must equal the number of live bills read under the lock | `validation.required`, `validation.confirmBills` |
Reuse existing keys where they exist; add the missing ones in en, hi and mr.

### 3.4 Answers
```jsonc
// ChargeDefaults (E1)
{ "chargeDate": "2026-12-23", "dueDate": "2027-01-07", "maxDueDate": "2027-02-21", "areaBasis": "CARPET" }
// ChargePreview (E2); nothing is saved, no number is used
{ "chargeDate": "2026-12-23", "dueDate": "2027-01-07", "flatCount": 248, "total": "2480000.00", "previewToken": "9f…",
  "flats": [ { "flatId": "…", "label": "A-101", "billedTo": ["Asha Patil"], "method": "FIXED_PER_FLAT", "rate": "10000.00", "quantity": "1.00", "amount": "10000.00" } ] }
// OneTimeChargeListItem (E4)
{ "id": "…", "title": "…", "category": "REPAIRS", "chargeDate": "…", "dueDate": "…", "flatCount": 248, "total": "2480000.00",
  "status": "ISSUED",                          // ISSUED | PARTLY_CANCELLED | CANCELLED, read from the bills
  "issuedByName": "Meera Joshi", "issuedAt": "2026-12-23T07:00:00Z" }
// OneTimeChargeDetails (E3, E5, E6) = the list item plus
{ "description": "…", "method": "FIXED_PER_FLAT", "rate": "10000.00", "appliesTo": "ALL_FLATS",
  "liveBills": 248, "cancelledBills": 0, "liveTotal": "2480000.00", "outstanding": "2480000.00",
  "cancellation": null }                       // or { "reason": "…", "cancelledAt": "…", "cancelledByName": "…" } after E6
```
- `flats` of the preview are ordered by wing code and flat number (the order of `billableFlats()`); `billedTo` empty = "Owner not recorded".
- Basis text on screens: `quantity` and `rate` are printed as "fixed" or "850.00 sq.ft × ₹20.00" by the existing line renderer.
- **Bills list (E7):** `month` keeps working for both kinds: a monthly bill matches by its billing month, a one-time bill by the month of its bill date (R-3). `chargeId` of another society or an unknown id gives an empty list. **Default order of `/bills` and `/my-bills`: `billDate` desc, `billingMonth` desc, `flatLabel` asc** (R-2); `billingMonth` stays a sort field.
- Sort fields of E4: `chargeDate`, `title`, `total`, `dueDate`; default `chargeDate` desc, then `issuedAt` desc. Search: title contains, case-insensitive, `%`, `_` and `\` escaped as in `BillQueryService.filters`.

### 3.5 New error codes (`ErrorCode`, `messages*.properties` title and detail, `errors.<CODE>` in the three locale files)
| Code | HTTP | Properties | English text |
|---|---|---|---|
| `CHARGE_PREVIEW_STALE` | 409 | — | The flats changed. Please preview again. |
| `CHARGE_ALREADY_ISSUED` | 409 | `chargeId` | This form was already used for another charge. |
| `CHARGE_AMOUNT_OUT_OF_RANGE` | 422 | `flatLabel`, `amount` | The amount for flat {flatLabel} is outside ₹0.01 to ₹99,99,999.99. |
| `CHARGE_ISSUE_FAILED` | 422 | `failureCode` (`BILL_NUMBER_LIMIT`, `CONCURRENT_CHANGE`) | The charge could not be issued. Nothing was saved. |
| `CHARGE_ALREADY_CANCELLED` | 409 | — | This charge has no bill left to cancel. |
`ConstraintErrors`: `ux_one_time_charge_request` and `ux_bill_charge_flat` → `BILLING_BUSY` (as `ux_payment_request`).

## 4. Data model
Migration: **`V20__one_time_charges.sql`** = `design-sql/V20__one_time_charges.sql`, copied unchanged. `RlsInventoryIT.EXPECTED` gets `Map.entry("one_time_charge", new Line("S", true, Set.of("society_isolation"), "SIU"))`; `HealthAndFlywayIT` gets the table name; `web/e2e/reset.sql` deletes `bill` rows before `one_time_charge`.

### 4.1 New table `one_time_charge` (standard column block of ADR-005)
| Column | Type | Constraints | Notes |
|---|---|---|---|
| `title` | varchar(60) | NOT NULL, 3 to 60 | |
| `category` | varchar(20) | NOT NULL, `REPAIRS`, `EVENT`, `FINE`, `OTHER` | Q4 |
| `description` | varchar(200) | NULL | |
| `method` | varchar(20) | NOT NULL, `FIXED_PER_FLAT`, `PER_SQFT` | |
| `rate` | numeric(12,2) | NOT NULL; fixed 0.01 to 9999999.99, per sq.ft 0.01 to 1000.00 | BR-5 |
| `applies_to` | varchar(20) | NOT NULL, `ALL_FLATS`, `SELECTED_FLATS` | |
| `charge_date`, `due_date` | date | NOT NULL; due 0 to 60 days after the charge date | BR-6 |
| `flat_count` | integer | NOT NULL, ≥ 1 | fact of the issue |
| `total` | numeric(14,2) | NOT NULL, ≥ 0.01 | aggregate, as `bill_run.total` |
| `issued_at`, `issued_by_member_id` | timestamptz, uuid | NOT NULL; FK `society_member (id, society_id)` | |
| `request_key`, `request_hash` | uuid, varchar(64) | NOT NULL; `ux_one_time_charge_request (society_id, request_key)` | AC-2.4 |
| `cancel_reason`, `cancelled_at`, `cancelled_by_member_id` | varchar(200), timestamptz, uuid | all NULL or all set | whole-charge cancel only |
Indexes: `ux_one_time_charge_request`, `ix_one_time_charge_society_date (society_id, charge_date DESC, issued_at DESC)`. RLS `society_isolation`, grants SELECT, INSERT, UPDATE.

### 4.2 Changes to `bill` and `bill_line`
| Table | Change |
|---|---|
| `bill` | `bill_run_id` and `billing_month` nullable. New: `one_time_charge_id` (FK), `title` varchar(60), `charge_category` varchar(20), `description` varchar(200), all NULL for a monthly bill |
| `bill` | `ck_bill_kind` allows `ONE_TIME`. New `ck_bill_kind_shape`: monthly = run and month, nothing of a charge; one-time = charge, title, category, no run, no month, `late_fee_total = 0` |
| `bill` | `ux_bill_charge_flat (one_time_charge_id, flat_id)`; `ix_bill_society_date (society_id, bill_date DESC)` |
| `bill_line` | `ck_bill_line_source` allows `ONE_TIME_CHARGE`; `ck_bill_line_basis`: such a line has no head, a method of Fixed per flat or Per sq.ft, rate and quantity; `ux_bill_line_one_time` (one such line per bill) |
`flat_due`, `flat_credit`, `money_allocation`, `bill_sequence`, `bill_late_fee`: unchanged.

### 4.3 Entities
- `OneTimeCharge extends BaseEntity` (`@SQLRestriction`), every business column `updatable = false` except the three cancel columns; `cancel(reason, at, memberId)`.
- `ChargeCategory { REPAIRS, EVENT, FINE, OTHER }`, `ChargeStatus { ISSUED, PARTLY_CANCELLED, CANCELLED }` (DTO only).
- `Bill`: `billRunId` and `billingMonth` nullable; new `oneTimeChargeId`, `title`, `chargeCategory`, `description` (`updatable = false`). `BillKind` + `ONE_TIME`. `BillLineSource` + `ONE_TIME_CHARGE`.
- `OneTimeChargeRepository`: `findByRequestKey`, `JpaSpecificationExecutor`. `BillRepository`: `latestMonth(kind)`, `existsByKind(kind)` (replace the two old methods), `findByOneTimeChargeIdAndStatus`, `chargeBills(chargeId)` (id, flat, total; for the notification), `chargeCounts(chargeIds)` (charge, status, count, sum of total; interface projection, `group by`). `FlatDueRepository`: `outstandingOfCharge(chargeId, issued)`.

## 5. Backend components (`com.hsp.billing`)
### 5.1 Classes
| Class | Kind | Does |
|---|---|---|
| `OneTimeChargeController` | controller | E1 to E6 |
| `OneTimeChargeForm`, `OneTimeChargeIssueRequest`, `CancelChargeRequest`, `ChargeDefaults`, `ChargePreview`, `ChargePreviewFlat`, `OneTimeChargeListItem`, `OneTimeChargeDetails`, `ChargeCancellation` | dto | 3.2, 3.4 |
| `OneTimeChargeRules` | pure, static | 3.3: `clean(form)` (strip, blank description = null), `validate(form, today)` |
| `OneTimeChargePlanner` | read only | `plan(ChargeCommand, today)` → `ChargePlan(chargeDate, dueDate, drafts, rows, total, token)`. Reads `billableFlats()`, checks the selected ids, works out each amount with `ChargeCalculator`, refuses an amount below 0.01 or above 9999999.99 (`CHARGE_AMOUNT_OUT_OF_RANGE`, first flat in list order), builds the token |
| `OneTimeChargeIssuer` | `@Transactional(MANDATORY)`, needs the lock | Saves the charge, calls `ChargeService.issue`, requests the notifications, writes the audit row (C-1) |
| `OneTimeChargeService` | use cases | `defaults`, `preview`, `issue` (lock, caller, repeat, token), `list`, `get` |
| `BillCancelService` | extended | `cancelCharge` |
| `RequestKeys` | static | `parse`, `sha256` |

### 5.2 `ChargeService.issue`
```java
public record IssueOrigin(UUID billRunId, UUID oneTimeChargeId) { static run(UUID), static charge(UUID) }   // exactly one id
public record ChargeText(String title, ChargeCategory category, String description) {}
// IssueRequest gets a ninth component `ChargeText text`; the two existing constructors stay and pass null
public List<Bill> issue(BillRun run, IssueRequest r) { return issue(IssueOrigin.run(run.getId()), r); }       // unchanged for F-004
public List<Bill> issue(IssueOrigin origin, IssueRequest r)
```
First lines of the new method, each an `IllegalArgumentException` (a programming error, never a user error):
- `MONTHLY`: run id set, `month` set, `text` null, every line source `CHARGE_HEAD`.
- `ONE_TIME`: charge id set, `month` null, `text` set, every draft has **exactly one** line of source `ONE_TIME_CHARGE` and **no** late fee.
Then as today, plus: `setBillRunId` or `setOneTimeChargeId`, `setTitle`, `setChargeCategory`, `setDescription`, `line.setSource(l.source())`. Numbers, late-fee rule, `openForBills` and the catch of `DataIntegrityViolationException` are unchanged.

### 5.3 Preview and issue
**Preview (E2), read-only transaction, no lock:** `clean` → `validate` → `planner.plan` → `ChargePreview`. Nothing is written; `NumberSeries` is not touched (AC-1.2).

**Token:** SHA-256 hex over, joined with U+001F: `"v1"`, charge date, due date, title, category, description or "", method, rate (2 decimals), applies to, then for every flat **in flat id order**: flat id, area, amount. Owner names are not in it: a changed name does not block the issue, and the bill copies the names of the moment of issue (AC-2.1).

**Issue (E3), one transaction:**
1. `key = RequestKeys.parse(header)`.
2. `lock.acquireWaiting()` (up to 3 seconds, then `BILLING_BUSY`). **Nothing is read before this line.**
3. `callers.requireStillAllowed(caller, BILLING_MANAGE)`.
4. `form = clean(request.charge())`; `hash = sha256(form fields, flat ids sorted, previewToken, memberId)`.
5. `charges.findByRequestKey(key)`: found with the same hash → return its details, **200**, nothing else happens. Found with another hash → `CHARGE_ALREADY_ISSUED`.
6. `validate(form, today)`; `plan = planner.plan(command, today)`.
7. `plan.token()` ≠ `request.previewToken()` → `CHARGE_PREVIEW_STALE` (AC-2.6).
8. `issuer.issue(command, plan, caller.memberId(), key, hash)`:
   a. save and flush `OneTimeCharge` (charge date = today, `flat_count`, `total`, `issued_at = clock.instant()`);
   b. `ChargeService.issue(IssueOrigin.charge(id), new IssueRequest(ONE_TIME, null, today, dueDate, settings bill note or null, societies.areaBasisOf(society), plan.drafts(), BillingPlanner.ruleOf(settings or null), new ChargeText(…)))`;
   c. `notifications.chargeIssued(chargeId, title, dueDate)` (T-6);
   d. audit `ONE_TIME_CHARGE_ISSUED`.
9. A `BillingFailure` from 8b → `CHARGE_ISSUE_FAILED` with `failureCode`; the transaction rolls back, so no charge, bill, number, due or notification stays (AC-2.3). Unlike a bill run, **no failure row is written**: there is nothing like a run to record.
Answer **201**. Each draft: `new BillDraft(flatId, wingId, label, use, area, ownerNames, List.of(new LineDraft(null, title, method, rate, quantity, amount, ONE_TIME_CHARGE)))`, quantity `1.00` for Fixed per flat, the area for Per sq.ft.

Settings may not exist (E-10): `settings.findFirstBy().orElse(null)`; due period 15, no note, no late-fee rule. `BillingPlanner.ready()` is **not** called: a charge needs no first billing month and no head (BR-14).

### 5.4 Cancel
- **One bill (E11):** `BillCancelService.cancel` as it is. Change in `doCancel`: the audit detail gets `month` only for a monthly bill; a one-time bill gets `kind = ONE_TIME` and `chargeId`. No title in this row.
- **Whole charge (E6), `cancelCharge(caller, chargeId, reason, confirmLiveBills)`:** `lock.acquire()` (refuses at once, AC-5.8) → `requireStillAllowed` → charge or 404 → `live = bills.findByOneTimeChargeIdAndStatus(id, ISSUED)` → empty: `CHARGE_ALREADY_CANCELLED` → `confirmLiveBills != live.size()`: field error `confirmLiveBills` → `cancelAll(live, reason, caller)` = policies (all bills checked before the first is cancelled; `BILL_HAS_PAYMENT` names the lowest number, AC-5.4), `doCancel` each with `bulk = true`, `ledger.cancelBills(live)` once → `charge.cancel(reason, now, member)` → audit `ONE_TIME_CHARGE_CANCELLED`. `cancelMonth` calls the same `cancelAll`.
- A charge whose bills were cancelled one by one shows "Cancelled" too (status is read), with no whole-charge reason.

### 5.5 Reading a charge
- List: one page of charges, then **one** `chargeCounts(ids)` query for the page; status = no cancelled bill → `ISSUED`, no live bill → `CANCELLED`, else `PARTLY_CANCELLED`. Names with one `summaries` call.
- Details: `chargeCounts` for the one charge (live and cancelled count, live total) and `outstandingOfCharge`.

### 5.6 Every place that prints a month for a bill (D-5)
| Place | Today | Change |
|---|---|---|
| `BillingCalendar.toMonth(LocalDate)` | throws for null | returns null for null (test in `BillingCalendarTest`) |
| `BillListItem`, `MyBillItem` | `billingMonth` | + `kind`, `title` |
| `BillDetails` | `kind`, `billingMonth` | + `title`, `category`, `description`, `oneTimeChargeId` (**only** when `committee` is true, like `lateFeesElsewhere`) |
| `OpenDue`, `DueAllocation` (their `kind` is the allocation kind) | `billingMonth` | + `billKind`, `title`; filled in `FlatAccountService`, `MyDuesService`, `PaymentViews.row` from the bill they already load |
| `BillQueryService`, `MyBillsService` | default order by `billingMonth` | 3.4; filters `kind`, `chargeId`; month rule R-3 |
| `BillCancelService.doCancel` | `month` in the audit row | 5.4 |
| `DocumentService.bill` | "Maintenance bill for <month>" | 5.7 |
| `DocumentService.allocationText` | number · month | number · title for a one-time bill |
| `BillingNotifications.billsIssued` | `month` Value | untouched; `chargeIssued` is new |
| Web and mobile `BillScreen`, `BillsListScreen`, `MyBillsScreen`; shared `dueLabel` | `formatMonth(billingMonth)` | `billLabel` / `dueLabel` (section 6) |
`BillRunService`, `BillingAutoRun`, `BillingPlanner`, `LateFeeReader`, `DuesListService`, `DuesReminderService`, `DuesReminderJob`, `BillingVisibility`, `BillingSourceAccess`, `BillingFlatHistory`: **no change**. If the developer finds another place, it goes into the dev notes.

**Tenant views (AC-6.2):** `PaymentViews.fold` hides a row when `canSeeBill` refuses the bill and adds it to "Other dues of the flat". The new `title` is on the row object that is dropped, so a hidden bill's title never leaves the server. `OneTimeResidentIT` asserts the title text is absent from the whole JSON and from the PDF text.

### 5.7 PDFs (`DocumentService`, English as today)
Bill PDF of a one-time bill: heading `One-time charge`; rows `Bill number`, `Charge` (title), `Category` (English label), `Charge date`, `Due date`, `Flat`, `Billed to`, `Flat use`, `Area`; the line table (name = title, basis, amount); the late-fee rule in words as today; `Paid` and `Outstanding`; the description as a note, then the society note; stamp `CANCELLED`. No month anywhere. Title and description go through `PdfDocument`, which prints text literally.

### 5.8 Audit (`AuditAction`)
| Action | Target | Detail |
|---|---|---|
| `ONE_TIME_CHARGE_ISSUED` | `one_time_charge` | `title`, `category`, `method`, `rate`, `appliesTo`, `flatCount`, `total`, `dueDate` (BR-13) |
| `BILL_CANCELLED` (existing) | `bill` | `billNumber`, `flatLabel`, `reason`, `bulk`, and `month` **or** `kind` + `chargeId` |
| `ONE_TIME_CHARGE_CANCELLED` | `one_time_charge` | `reason`, `bills` |
No member name and no mobile number in any of them. The description is not audited.

## 6. Front-end (web + mobile)
### 6.1 Shared (`packages/shared`)
- `api/charges.ts` + hooks in `api/hooks`: `useChargeDefaults`, `usePreviewCharge`, `useIssueCharge` (sends `Idempotency-Key`), `useCharges`, `useCharge`, `useCancelCharge`; `billing.ts` list parameters `kind`, `chargeId`. Issue and cancel invalidate bills, dues, flat accounts and charges.
- `validation/charges.ts`: `chargeFormSchema`, `cancelChargeSchema` with the keys of 3.3; tests against the same cases as `OneTimeChargeRulesTest`.
- `format/bills.ts`: `billLabel(bill)` = title for `ONE_TIME`, `formatMonth(billingMonth)` otherwise. `format/dues.ts`: `dueLabel` takes `title` and prints `2026-27/000512 · Lift repair contribution`.
- i18n en, hi, mr: `billing.tabs.charges`, `billing.charges.*` (screens, method labels, "Residents who may see the bill will see title and description."), `billing.chargeCategory.{REPAIRS,EVENT,FINE,OTHER}` = Repairs and works, Event or festival, Fine / penalty, Other; `billing.kind.{MONTHLY,ONE_TIME}`; `errors.*` of 3.5; `notificationType.CHARGE_ISSUED` = "New charge".

### 6.2 Web
| Screen | Route | Component | Uses |
|---|---|---|---|
| S-42 One-time charges | `/billing/charges` | `OneTimeChargesScreen` | `ListPage`, `FilterBar` (category, from, to, search), `BillingTabs` (new tab, shown with `BILLS_VIEW`); button "New one-time charge" with `BILLING_MANAGE` |
| S-43 New one-time charge | `/billing/charges/new` | `OneTimeChargeFormScreen`, `ChargePreviewPanel` | `TextField`, `TextAreaField`, `NativeSelect`, `FlatPicker` (without units), `FormAlert`, `ConfirmDialog`. Three steps on one page: form → preview (count, total, due date, a row per flat, "Back", "Issue n bills") → result (bills made, total, link to S-44) |
| S-44 Charge details | `/billing/charges/[id]` | `OneTimeChargeScreen` | `DetailsList`; "Show bills" → `/bills?chargeId=<id>`; "Cancel whole charge" = `CancelBillsDialog` with the number of live bills as the typed value |
| S-24 Bills | `/bills` | `BillsListScreen` | filter "Kind"; column "Month / charge" = `billLabel`; reads `chargeId` from the address and shows a chip with the charge title |
| S-25 Bill | `/bills/[id]`, `/my-bills/[id]` | `BillScreen` | by kind: "One-time charge · <category>", title, charge date, description; committee: link to the charge; "Cancel bill" unchanged |
| S-26, S-27 to S-31, S-33 | — | `MyBillsScreen`, `OpenDuesList`, `AllocationList`, … | through `billLabel` / `dueLabel` only |
Rules of S-43: the request key is made when the form opens and **kept** after `BILLING_BUSY`, a network error or `CHARGE_PREVIEW_STALE` is not the end of the form (stale → back to the form with the values, a new preview is needed); a new key only after a 201 or 200 or when the form is opened again. The Issue button is disabled while the request runs. Any change of a field drops the preview. On `BILLING_BUSY` the values stay (AC-2.5).

### 6.3 Mobile (view only, Q9)
`BillsListScreen` (Kind filter, label), `BillScreen` (one-time header, no cancel as today), `MyBillsScreen`, the dues, flat account and payment components through `billLabel` / `dueLabel`. No new screen, no new menu item. "Open" of a `CHARGE_ISSUED` item goes to `/my-bills/<id>` through the existing `notificationTarget` (Source `BILL`).

## 7. Security design
### 7.1 Access and scoping
| Endpoint / data | Who | Scoping rule |
|---|---|---|
| E1, E2, E3, E6 | `BILLING_MANAGE` (Society Admin, Treasurer) | Society from the session (`@TenantId`, RLS). E3 and E6 check the caller again under the lock (`requireStillAllowed`) |
| E4, E5 | `BILLS_VIEW` (the same two roles) | Another society's id = 404 |
| `flatIds` of the form | — | Resolved only through `FlatBillingFacts` in the caller's society; an unknown, deleted or foreign id gives the same `validation.flatNotFound` |
| One-time bills for residents | `MY_BILLS`, `MY_DUES` | `BillingVisibility` only (owner by "owner since", tenant from move-in by bill date = charge date). No new rule, no parameter decides the scope |
| `oneTimeChargeId`, charge totals, number of flats | committee only | Never in a resident answer (5.6) |
| `one_time_charge` in the database | `hsp_app` bound to the society | RLS policy in V20, no DELETE grant |
| Family member, Committee member | none | 403, no menu item (permission matrix) |

### 7.2 Other rules
- **Charge date and amounts are never taken from the client.** The server sets today, works out every amount and the total.
- **`previewToken` proves nothing about rights**; it only says which plan the user saw. Forging it can only make the issue fail.
- **Request key:** unique per society; the hash contains the member id, so another member with a guessed key gets `CHARGE_ALREADY_ISSUED`, never the first member's action repeated as his own.
- **Free text** (title, description, cancel reason): `@SafeText` on input; React and React Native print text; PDFs through `PdfDocument`; notification Values through `TextRules.neutralise` (F-010). No `dangerouslySetInnerHTML`, no Markdown.
- **Logs** hold ids and counts, never title, description or amount (AC-8.5). `CHARGE_AMOUNT_OUT_OF_RANGE` is a response, not a log line.
- **Notifications in bulk:** a Treasurer can message every resident by issuing charges. This is his role's right (as bill runs); the F-010 limits (10 Normal pushes per person per hour, 2,000 e-mails per day, quiet hours) apply unchanged.
- No new rate limit: issue and cancel are serialised by the billing lock.

## 8. Jobs / notifications / integrations
- **No new job.** The monthly run charges the late fee of overdue one-time bills (unchanged code); the reminder job counts them (unchanged code).
- **`CHARGE_ISSUED`** (`BillingNotificationTypes`): Category `BILLS_PAYMENTS`, Channels IN_APP, PUSH, EMAIL, Placeholders `flat`, `title`, `total`, `dueDate`, switches `TENANTS`, `RESIDENT_BILL_PAYMENT`; added to `RESIDENT_TYPES`.
- **Request** (`BillingNotifications.chargeIssued`): one per bill of the charge, in one `requestAll`, key `bill:<billId>`, Source `BILL`, `flat`, rule `flatResidents(flat, OWNER, TENANT)`, Values `title = Value.text(title)`, `total = Value.money`, `dueDate = Value.date`. Same transaction as the issue.
- **Audience:** `BillingNotificationAudience.valuesFor`: `case BILL_ISSUED, CHARGE_ISSUED ->` the existing `canSeeBill` check. `flat` comes from the link as today.
- **Templates** (`notifications.properties`, `_hi`, `_mr`; same three keys as `BILL_ISSUED`): `notification.CHARGE_ISSUED.title` = `New charge for {flat}`; `.email.subject` = `New charge for {flat}: {title}`; `.body` = `New charge for {flat}: {title}, {total}, due {dueDate}`.
- Cancelling sends nothing.

## 9. Instructions for the developer
**"Dev done" = every task below finished, web and mobile.** If you must stop early: finish the task you are in, commit, leave the status `Design done`, and write in `HANDOFF.md` which task is next.

**Rules for every task**
1. Order T-1 to T-10. One commit per task: `F-006: dev — T-n <what>`. Each task leaves the build green by itself. Push after each slice.
2. A task is done when its tests (column "Proven by") are green **and** the F-004, F-005 and F-010 tests it could touch are green. Write the tests in the same task.
3. After an API change: `pnpm api:sync` with the backend running; commit the contract.
4. New texts in en, hi and mr in the same commit (backend and shared).
5. Something missing or contradictory: smallest safe choice, written under "Deviations" in `03-dev-notes.md`. A change of API, schema or scope goes to the architect first.

### 9.1 Tasks
**Slice A: issue (US-1, US-2, US-3)**
| Task | What | Proven by | Size |
|---|---|---|---|
| **T-1** Schema and engine | V20 (copy), `OneTimeCharge`, `ChargeCategory`, repositories of 4.3, `Bill` / `BillLine` fields, `BillKind.ONE_TIME`, `BillLineSource.ONE_TIME_CHARGE`, `LineDraft.source`, `IssueOrigin`, `ChargeText`, `ChargeService.issue(IssueOrigin, …)` with its guards, `BillingCalendar.toMonth(null)`, `latestMonth(kind)` and `existsByKind(kind)` with their four call sites (`BillingCalendar` twice, `BillingSettingsService` twice), `doCancel` audit detail, `RlsInventoryIT`, `HealthAndFlywayIT`, `ConstraintErrors` | New `OneTimeEngineIT` (a charge row + `issue` gives a bill without run and month, one line, a due, advance used; every guard throws; each new CHECK refuses its wrong row), `OneTimeRlsIT`, `BillingCalendarTest`; **all existing billing tests unchanged and green** | M |
| **T-2** Preview and issue API | `RequestKeys` (and `PaymentService` uses it), `OneTimeChargeRules`, `OneTimeChargePlanner`, `OneTimeChargeIssuer` (without the notification call), `OneTimeChargeService`, E1 to E3, error codes and texts, audit, permission matrix rows | `OneTimeChargeRulesTest`, `OneTimeChargePlannerTest`, `OneTimeChargePreviewIT`, `OneTimeChargeIssueIT`, `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT` (ten rounds), `MonthlyUntouchedIT`, `BillingPermissionMatrixIT`, `PaymentIdempotencyIT` (unchanged) | L |
| **T-3** Dues, late fee, speed | Tests first; code only where a test shows a gap. `LedgerRandomIT` and `Br5Check` get the two new steps | `OneTimeDuesIT`, `OneTimeLateFeeIT`, `LedgerRandomIT` (200 sequences), `DuesReminderIT` (one new case), `OneTimeTimingIT` (2,000 flats: preview ≤ 30 s, issue ≤ 60 s) | M |

**Slice B: view and cancel (US-4, US-5, US-6)**
| Task | What | Proven by | Size |
|---|---|---|---|
| **T-4** Reads | E4, E5, E7 to E10, E12: DTO fields, `BillMapper`, filters, order, `PaymentViews`, `FlatAccountService`, `MyDuesService`, `DocumentService` | `OneTimeChargeQueryIT`, `OneTimeBillsQueryIT`, `OneTimeResidentIT` (three resident kinds), `OneTimeBillPdfIT`, `ReceiptPdfIT` (one new case), `NoScientificNotationIT` (new endpoints added) | L |
| **T-5** Cancel | `cancelAll`, `cancelCharge`, E6, audit | `OneTimeCancelIT`, `BillCancelIT` (unchanged), `LedgerRandomIT` | M |

**Slice C: notification (US-7)**
| Task | What | Proven by | Size |
|---|---|---|---|
| **T-6** `CHARGE_ISSUED` | Section 8; the call in `OneTimeChargeIssuer`; shared label | `ChargeIssuedNotificationIT`, `MoneyTextsHostileTest` (title case), `OneTimeTimingIT` (with notifications: ≤ 60 s, at most 20 % slower, every Inbox item within 1 minute), catalogue and `I18nTranslationsTest` | M |

**Screens and end**
| Task | What | Proven by | Size |
|---|---|---|---|
| **T-7** Shared | 6.1 | `charges` validation tests, `dues.test.ts`, `bills.test.ts`, i18n key-set tests | S |
| **T-8** Web | 6.2 | Screen tests `OneTimeChargesScreen`, `OneTimeChargeFormScreen`, `OneTimeChargeScreen`, `BillsListScreen`, `BillScreen`, `MyBillsScreen`, `MyDuesScreen`, `BillingGuards`; `next build` | L |
| **T-9** Mobile | 6.3 | Screen tests of the four extended screens; `expo export` | S |
| **T-10** End | Merge `origin/housing_society_1`; `web/e2e/one-time-charges.spec.ts` + seed; `reset.sql`; new pages in `loaded-texts.spec.ts`; screenshots of S-42 to S-44 and a one-time S-25; registry; README release note; `03-dev-notes.md` with the 58-row table and the list of changed old tests | All commands of 10.1 green; CI green | M |

### 9.2 Size per slice (requirements section 13)
| Slice | ACs | Tasks | Rough agent time |
|---|---|---|---|
| A issue | 23 | T-1 to T-3 | 1.5 to 2 hours |
| B view and cancel | 18 | T-4, T-5 | 1 to 1.5 hours |
| C notification | 8 | T-6 | 30 minutes |
| Screens and end (US-8 runs through all, 9 ACs) | — | T-7 to T-10 | 1.5 to 2 hours |
S = under 30 minutes, M = 30 to 45, L = 45 to 75, for the developer agent with test runs. Repair rounds come on top.

### 9.3 Traps
| # | Trap | What to do |
|---|---|---|
| 1 | A `bill_run` row "to keep `bill_run_id` filled" | Never. It stops the automatic run of that month and shows on S-22 |
| 2 | A month in `billing_month` of a one-time bill | Never. `ck_bill_kind_shape` refuses it |
| 3 | A fine as a `PENALTY` line | Never. `PENALTY` is the late fee; a fine is category `FINE` |
| 4 | Forgetting `lateFeeRule` in the `IssueRequest` | The bill silently gets no late fee. `OneTimeLateFeeIT` must go red without it |
| 5 | `BillingPlanner.ready()` or any "billing not ready" check in the charge path | A society without first billing month, heads or settings must be able to issue (E-10) |
| 6 | Reading flats, the known key or settings before the lock | Lock first (5.3 step 2) |
| 7 | Checking the token before the repeat | A repeat after the flats changed must still return the charge: step 5 before step 7 |
| 8 | A new request key after `BILLING_BUSY` or a lost connection | Keep the key; only then is a repeat safe |
| 9 | Hibernate order with plain UUID references | Flush the charge **before** `ChargeService.issue`; bills before dues is already done there |
| 10 | Requesting `BILL_ISSUED` "as well" | Exactly one type per bill. `ChargeIssuedNotificationIT` counts both types |
| 11 | `toMonth(bill.getBillingMonth())` in new code | It returns null now; print the title by kind, never an empty month |
| 12 | Helpers that take the first bill of `/bills?month=…` (`TimeTravelSupport` line 94) | In tests with one-time bills add `&kind=MONTHLY` in the **new** test, do not change the helper's meaning for old tests |
| 13 | `new Dto(…)` or functions in JPQL | Interface projections, `count`, `sum`, `coalesce`, `group by` only (build guard) |
| 14 | `oneTimeChargeId` in a resident answer | Only when `committee` is true |
| 15 | Exhaustive `switch` over `BillKind` / `BillLineSource` in TypeScript and Java | Add the new value everywhere the compiler points to; a one-time line is drawn like a head line |
| 16 | Late-fee test dates | `MutableClock.setToday`, log in again after moving the clock (F-005 trap 17) |

### 9.4 Old tests that may change on purpose
List each one in the dev notes with the reason; none is removed or weakened (AC-8.9). Expected: `RlsInventoryIT`, `HealthAndFlywayIT`, `BillingPermissionMatrixIT` (new rows), `BillingEntitiesIT` (if it lists the CHECK names), `LedgerRandomIT` / `Br5Check` (two new steps), tests that assert the **default** order of `/bills` or `/my-bills` across months generated out of order (R-2; none was found by reading, the full run decides). **Any other F-004, F-005 or F-010 test that turns red is a bug in the new code.**

## 10. Instructions for the tester
### 10.1 What to run
Backend: `mvn -pl backend verify` (all), or the classes of section 12. Front-end: `pnpm --filter @hsp/shared test`, `pnpm --filter web test`, `pnpm --filter mobile test`, `pnpm lint`, `pnpm typecheck`. Browser: `web/e2e/one-time-charges.spec.ts`, `billing.spec.ts`, `payments.spec.ts`, `my-dues.spec.ts` on a new database as `hsp_app`.

### 10.2 Check by hand, with your own numbers
1. AC-1.4: `612.75 × 12.35 → 7,567.46`; a rate and area of your own that ends in exactly half a paisa.
2. AC-3.2 and AC-3.3 with the numbers of the requirements, then with your own.
3. AC-3.5: ₹10,000.00, due 07-Jan-2027, 12 %, 0 grace days, run on 01-Feb-2027 → ₹78.90 in the "Late fee" line of the February bill, breakdown names the one-time bill. Then with 5 grace days, with a fixed late fee, and with late fee Off on the charge date and switched On afterwards (no late fee for that bill).
4. AC-8.7 on a new society: issue a charge first; set and change the first billing month; add a rate for the current month; save opening balances; switch automatic billing on before the bill day and move the clock to the bill day: the run happens. S-22 shows no row for the charge.
5. E-8: one charge on 31-Mar and one on 01-Apr: numbers of two financial years.

### 10.3 Concurrency (ten rounds each)
- The same E3 request twice at the same moment: one charge; the answers are 201 + 200, or 201 + 409 `BILLING_BUSY` and then 200 on sending it again (R-1).
- E3 and a manual bill run; E3 and the automatic run; E3 and a payment; E6 and a payment on one of its bills: bill numbers without gap or repeat, BR-5 holds, nothing half done.

### 10.4 For the security tester
Access matrix of 7.1 for six roles and two societies; database as `hsp_app` bound to society A (no row of B's `one_time_charge`, no DELETE); a tenant who moved in after the charge date: the title is in no answer and no PDF (bills, dues, payments, receipts, notifications, inbox "Open"); `flatIds` of society B; a foreign `chargeId` filter; hostile title and description in web, mobile, both PDFs, inbox, push and e-mail; logs after issue, failure and cancel; a forged `previewToken`; a request key of another member.

### 10.5 Manager's sign-off checklist
58 of 58 ACs with evidence; AC-8.7 seen by hand (10.2 item 4); `LedgerRandomIT` with the new steps green; old tests changed = the list of 9.4 only; R-1 to R-7 accepted or sent back; Q5 and Q6 seen by the product owner; DC-11 added to B-007; B-048 still planned for the phase-end fix round.

## 11. Risks & decisions
### 11.1 ADRs
**ADR-013 amended 2026-12-23** (one-time bills without run and month, `IssueOrigin`, the lock mode of issue, save once for charges). No new ADR: the stack, ADR-015 and ADR-016 are unchanged.

### 11.2 Refinements for the Manager (no product-owner question needed)
| ID | Refinement | Why | Security (C-5) |
|---|---|---|---|
| R-1 | AC-2.4 "both answers show it": a repeat that arrives while the first request is still running for more than 3 seconds gets `BILLING_BUSY`; sent again with the same key it gets the charge. A repeat after the first has finished gets the charge at once | The lock cannot be waited on for a minute (ADR-013); exactly one charge exists in every case | The hash holds the member id; no second action possible |
| R-2 | Default order of the bills lists: bill date, newest first (then billing month, then flat) instead of billing month | A one-time bill has no month. Same order as today for monthly bills made in month order | Order only; scope unchanged |
| R-3 | The "Month" filter of S-24 shows one-time bills by the month of their charge date | AC-4.3: the existing filters work for both kinds | Committee list only |
| R-4 | An amount that rounds to ₹0.00 (per sq.ft, tiny area) is refused like one above the limit (AC-1.6), naming the flat | A bill of ₹0.00 cannot exist (`ck_bill_total`); skipping the flat silently would break "what I confirmed" | — |
| R-5 | "All flats" in a society without flats, and repeated flat ids, are field errors | Nothing to issue; nothing is dropped silently | — |
| R-6 | E1 gives today and the proposed due date from the server | The browser's clock and time zone may differ near midnight | No data of a flat or person |
| R-7 | S-44 shows "Selected flats" as a count; the flats are seen with "Show bills". The audit row of a cancelled one-time bill has `kind` and `chargeId` where a monthly bill has `month` | The bills are the list of flats; a one-time bill has no month | The charge id is committee-only data |

### 11.3 For the product owner (information; nothing blocks)
Q1 to Q13 are built as the defaults say. **Q5** (an unpaid one-time bill gets the society's late fee on the next monthly bill) costs residents money and **Q6** (tenants see one-time bills dated from their move-in) is a privacy choice: say so before the developer finishes slice A if either should change. Changing Q5 to "no late fee" is one line (pass no rule in 5.3 step 8b).

### 11.4 Risks
| Risk | Effect | Answer |
|---|---|---|
| `bill.billing_month` and `bill_run_id` become nullable in the core of F-004 and F-005 | A forgotten place throws for a one-time bill | 5.6 lists every place found; `toMonth` is null-safe; T-1 runs all old billing tests unchanged; `MonthlyUntouchedIT` |
| Speed of issue with notifications for 2,000 flats | AC-2.8, AC-7.7 | One line per bill (a monthly bill has several); one `requestAll`; `OneTimeTimingIT` |
| The late fee on one-time bills surprises residents | Complaints | Q5 is shown to the product owner; the bill and its PDF print the rule in words |
| Default order change (R-2) turns an old test red | Rework in T-4 | 9.4 |

## 12. AC → task → place → test (58 rows)
| AC | Task | Endpoint / screen | Test |
|---|---|---|---|
| 1.1 | T-2, T-8 | E1, S-43 | `OneTimeChargePreviewIT.defaults`, `OneTimeChargeFormScreen.test` |
| 1.2 | T-2, T-8 | E2, S-43 | `OneTimeChargePreviewIT.previewSavesNothing` (no row, sequence unchanged) |
| 1.3 | T-2, T-7 | E2, S-43 | `OneTimeChargeRulesTest`, `charges.test.ts`, `OneTimeChargePreviewIT.fieldErrors` |
| 1.4 | T-2 | E2 | `OneTimeChargePlannerTest.amounts` (both worked examples) |
| 1.5 | T-2, T-8 | E2, S-43 `FlatPicker` | `OneTimeChargePreviewIT.allFlatsAndSelected` (vacant, no owner) |
| 1.6 | T-2 | E2, E3 | `OneTimeChargePlannerTest.outOfRange`, `OneTimeChargePreviewIT.tooLargeNamesFlat` |
| 1.7 | T-3 | E2 | `OneTimeTimingIT.preview` |
| 2.1 | T-1, T-2, T-8 | E3, S-43 | `OneTimeChargeIssueIT.issue` (numbers, dates, billed to, one line, audit) |
| 2.2 | T-1, T-2 | E3, E8 | `OneTimeChargeIssueIT.billKeepsItsCopy` (flat, owner and settings changed afterwards) |
| 2.3 | T-2 | E3 | `OneTimeChargeIssueIT.failureSavesNothing` (number limit; a failing trigger) |
| 2.4 | T-2, T-8 | E3 | `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT.sameRequestTwice` |
| 2.5 | T-2 | E3 | `OneTimeChargeConcurrencyIT.withBillRun`, `.withAutoRun`, `.busyKeepsNothing` |
| 2.6 | T-2, T-8 | E3 | `OneTimeChargeIssueIT.staleAfterFlatDeleted`, `.staleAfterFlatAdded`, `.staleAfterAreaChanged` |
| 2.7 | T-2 | E3 | `MonthlyUntouchedIT.monthlyBillStillMade`, `OneTimeChargeIssueIT.secondChargeSameFlat` |
| 2.8 | T-3, T-6 | E3 | `OneTimeTimingIT.issue` |
| 3.1 | T-3 | dues, flat account, record payment | `OneTimeDuesIT.opensDue`, `.overdueFromDayAfter` |
| 3.2 | T-1, T-3 | E3 | `OneTimeDuesIT.advancePaysBill` |
| 3.3 | T-3 | payments | `OneTimeDuesIT.allocationOrder` |
| 3.4 | T-3, T-5 | — | `LedgerRandomIT` with "issue charge", "cancel bill or charge" |
| 3.5 | T-3 | bill run | `OneTimeLateFeeIT.chargedOnNextMonthlyBill` (₹78.90), `.noRuleWhenOff` |
| 3.6 | T-1, T-3 | — | `OneTimeEngineIT.noLateFeeOnOneTimeBill`, `OneTimeLateFeeIT.waiverOnHolder` |
| 3.7 | T-3 | reminders | `DuesReminderIT.countsOneTimeBill` |
| 3.8 | T-4, T-7 | payment details, receipt PDF | `OneTimeBillsQueryIT.paymentRowHasTitle`, `ReceiptPdfIT.oneTimeRow` |
| 4.1 | T-4, T-8 | E4, S-42 | `OneTimeChargeQueryIT.list`, `OneTimeChargesScreen.test` |
| 4.2 | T-4, T-8 | E5, S-44 | `OneTimeChargeQueryIT.details`, `OneTimeChargeScreen.test` |
| 4.3 | T-4, T-8, T-9 | E7, S-24 | `OneTimeBillsQueryIT.kindFilterAndSummary`, `BillsListScreen.test` (web, mobile) |
| 4.4 | T-4, T-8, T-9 | E8, S-25 | `OneTimeBillsQueryIT.details`, `BillScreen.test` (web, mobile) |
| 5.1 | T-1, T-5, T-8 | E11, S-25 | `OneTimeCancelIT.cancelOneBill` |
| 5.2 | T-5 | E11 | `OneTimeCancelIT.paidDirectlyRefused`, `.paidFromAdvanceAllowed` |
| 5.3 | T-5, T-8 | E6, S-44 | `OneTimeCancelIT.cancelWholeCharge` (audit rows), `OneTimeChargeScreen.test` |
| 5.4 | T-5 | E6 | `OneTimeCancelIT.wholeChargeRefusedNamesBill` |
| 5.5 | T-5 | E6, E11 | `OneTimeCancelIT.cancelledStaysCancelled`; no update endpoint in the contract |
| 5.6 | T-5 | E6, cancel month | `OneTimeCancelIT.monthCancelKeepsOneTime`, `.chargeCancelKeepsOthers` |
| 5.7 | T-5, T-8 | E8, S-25 | `OneTimeCancelIT.lateFeeElsewhereShown` |
| 5.8 | T-5 | E6, E11 | `OneTimeCancelIT.busyRefused` |
| 6.1 | T-4, T-8, T-9 | E9, S-26 | `OneTimeResidentIT.ownerList` |
| 6.2 | T-4 | E8, E9, E10 | `OneTimeResidentIT.tenantFromMoveIn`, `.earlierBillFoldedWithoutTitle` |
| 6.3 | T-4, T-8, T-9 | my dues, S-33 | `OneTimeResidentIT.myDues` |
| 6.4 | T-4, T-8, T-9 | E8, E12 | `OneTimeBillPdfIT` (content, CANCELLED, hostile and Devanagari text) |
| 6.5 | T-4 | E8, E9, E12 | `OneTimeResidentIT.notFoundCases`, `.familyMemberRefused` |
| 6.6 | T-4 | — | `OneTimeResidentIT` runs 6.1 to 6.5 for owner with date, owner without date, tenant |
| 7.1 | T-6 | E3 | `ChargeIssuedNotificationIT.oncePerBill` (inbox, push, e-mail, language) |
| 7.2 | T-6, T-9 | inbox "Open" | `ChargeIssuedNotificationIT.openAfterCancel`, `.cancelSendsNothing` |
| 7.3 | T-6 | — | `ChargeIssuedNotificationIT.recipients` (owner since, tenant, family, switches) |
| 7.4 | T-6 | — | `ChargeIssuedNotificationIT.exactlyOneType` (both kinds of bill) |
| 7.5 | T-6 | — | `ChargeIssuedNotificationIT.rollbackAndRepeat` |
| 7.6 | T-6 | — | `MoneyTextsHostileTest.chargeTitle`, `ChargeIssuedNotificationIT.titleAsTyped` |
| 7.7 | T-6 | E3 | `OneTimeTimingIT.issueWithNotifications` |
| 7.8 | T-6, T-7 | S-36, S-39 | catalogue test, `I18nTranslationsTest`, shared i18n key test |
| 8.1 | T-1 | — | `RlsInventoryIT` |
| 8.2 | T-1, T-4 | E4 to E8 | `OneTimeRlsIT`, `OneTimeChargeQueryIT.otherSocietyNotFound` |
| 8.3 | T-2, T-5, T-8 | E1 to E6 | `BillingPermissionMatrixIT`, `BillingGuards.test` |
| 8.4 | T-2, T-5 | — | `OneTimeChargeIssueIT.audit`, `OneTimeCancelIT.audit` (no name, no number) |
| 8.5 | T-2, T-4 | all | `NoScientificNotationIT`, `OneTimeChargeIssueIT.logsHoldNoText` |
| 8.6 | T-2, T-6, T-7 | all | `I18nTranslationsTest`, shared i18n key test |
| 8.7 | T-1, T-2 | settings, heads, opening balances, auto run, S-22 | `MonthlyUntouchedIT` (five cases) |
| 8.8 | T-3 | flat delete | `OneTimeDuesIT.flatWithOneTimeBillNotDeleted` (live and cancelled) |
| 8.9 | T-1 to T-10 | — | full `verify`; list in `03-dev-notes.md` |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` and `design-sql/V20__one_time_charges.sql` done, status Design done, no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in). Refinements R-1 to R-7 (section 11.2) are for the Manager |

**Copy-paste prompt:**
> Use the **developer** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/02-design.md` (section 9 first, then 0 to 8 and 12) → `design-sql/V20__one_time_charges.sql` → `01-requirements.md` → `docs/decisions/ADR-013-billing-engine.md` (amendment of 2026-12-23) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-23 01:35).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the plan status of F-006 is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build T-1 to T-10 in order, one commit per task, web and mobile, with the tests of section 12 → deliver the code and `03-dev-notes.md` (58-row AC table, deviations, changed old tests), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8 (58 ACs). Reuse: `ChargeService.issue` (new `IssueOrigin`), `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService`, `ChargeCalculator`, `FlatBillingFacts` (read only), `BillingVisibility` (unchanged), `DocumentService`, `BillingNotificationTypes`, `FlatPicker`, `ListPage`, `CancelBillsDialog`. Watch out: a one-time bill has no bill run and no billing month (never write either); pass the late-fee rule in the `IssueRequest`; a fine is never a `PENALTY` line; lock first, then the repeat check, then the preview token; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill; no change in `com.hsp.flat` or `com.hsp.notification`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
