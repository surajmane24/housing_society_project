# F-004 Maintenance billing: Technical design
**Author:** architect · **Date:** 2026-12-18 · **Based on:** `01-requirements.md` v1 with the product owner's answers (Q1 to Q18 "Defaults OK", commit `fdbdaa6`) · **ADRs:** ADR-013 (new: billing engine), ADR-012 amended (B-027 limits, B-029, X-9), ADR-006 amended (B-032 seal), ADR-007 amended (lists)

Everything a developer needs is in this file: exact migrations (verified on PostgreSQL 16.16, section 13), endpoints with DTOs and errors, classes per task, algorithms, tests per task, and the AC → task → test table (section 10.2). Nothing is left for the developer to decide. Where the requirements were ambiguous, the decision is written as **D-n** (section 0) or as a refinement **R-n** for the Manager (section 11.2). One item needs the product owner's attention, not an answer: B-032 forces every user to log in once (section 11.3).

## 0. Decisions at a glance
| ID | Question (requirements 13) | Decision | Reason |
|---|---|---|---|
| **D-1** | Automatic run under RLS | New narrow function `hsp_rls.societies_with_auto_billing()` (X-9, ids only), called only by `BillingSocietyStore`, called only by `BillingAutoRunJob`. The job runs **daily at 06:00 IST** and **once 2 minutes after the application is ready**; per society `SocietyContext.runAs(id, …)` outside a transaction; inside, a bound transaction checks: auto On, first billing month ≤ current month, today's day ≥ bill day, no **DONE** run for the current month. Then it generates the current month only. A failure of one society is caught and logged; the next society continues. No ShedLock: the per-society billing lock (D-2) makes a double run harmless | ADR-012 rules 2 and 3; daily + start-up check gives "at the latest the next day" (AC-10.2) without 24 failed rows a day |
| **D-2** | One live bill per flat and month, gapless numbers, parallel runs | Every billing write (settings, heads, rates, selected flats, generate, cancel) first takes `AdvisoryLock.tryLock("billing:" + societyId)` in its transaction; busy = **409 `BILLING_BUSY`** (the automatic run skips and retries at the next check). Under the lock the run reads, plans and inserts all bills **in one transaction**; numbers come from the `bill_sequence` row of the financial year, raised by N in the same transaction. Rollback = no bill, no number used. Second line in the database: `ux_bill_live_month` (partial unique), `ux_bill_number`, `ck_bill_number` (number text = year + padded number). A FAILED run row is written afterwards in its own transaction | One mechanism for every race (BR-19, AC-9.5, AC-9.6, AC-6.2 vs a running run). Verified in section 13 |
| **D-3** | Generic charge model (`ChargeService`) | `bill` has a `kind` (`MONTHLY` now; F-006 adds `ONE_TIME`), `bill_line` has a `source` (`CHARGE_HEAD` now; F-005 `PENALTY`, F-006 `ONE_TIME_CHARGE`). `ChargeCalculator` (pure: method, rate, basis → amount), `ChargeService.issue(...)` (the only writer of bills and numbers; takes `BillDraft`s from any planner), `BillCancellationPolicy` (extension point; F-005 adds "has a payment"). The monthly planner (`BillingPlanner`) is F-004-specific; F-006 writes its own planner and reuses the rest. Every bill copies flat label, use, area, area basis, billed-to names, note; every line copies head name, method, rate, quantity | ADR-013; a new charge kind is a new enum value and planner, not a copy |
| **D-4** | Reading flats, occupancy, owners; what is locked | New `FlatBillingFacts` in `com.hsp.flat.service` (billing may not touch flat repositories): `billableFlats()`, `refs(ids)`, `billViewerLinks(memberId)`. Occupancy via `LinkQueryService.occupancy` (BR-9 not copied). The run reads **after** taking the billing lock, `READ COMMITTED`, and locks no flat: a flat changed during the run is billed as read (snapshot at the moment of reading; E-3, E-18). The bill's foreign key to `flat` takes only `KEY SHARE`, compatible with flat edits | No 60-second block of flat and people changes; reading after the lock prevents duplicates |
| **D-5** | Permissions, tenant rule | `BILLING_MANAGE` (settings, heads, rates, selected flats, preview, generate, cancel), `BILLS_VIEW` (all bills, runs): Society Admin, Treasurer. `MY_BILLS`: Owner, Tenant. Owner: all bills of flats with a current Owner link. Tenant: bills of flats with a current Tenant link whose `bill_date ≥ visibleFrom`, where `visibleFrom` = the tenant's own link `moved_in_on`, else the tenancy's `moved_in_on`. Family-only: **403** (R-1) | Section 4a; one rule in one place (`MyBillsService` + `FlatBillingFacts`) |
| **D-6** | 2,000 flats | About 9 bulk reads (flats with wings, current links, current tenancies, names, heads, rates, selected flats, live bills of the month, settings), planning in memory, inserts batched (`batch_size 50`, `order_inserts`, ids made in Java), one sequence update, one audit row per run. Preview writes nothing and returns the whole list (web pages it). Proven by `BillingTimingIT` | AC-8.4 ≤ 30 s, AC-9.8 ≤ 60 s |
| **D-7** | B-029, B-032 | **B-029: refuse the start** (`DatabaseRoleCheck`, before and after Flyway) when `pg_db_role_setting` has a row for the app role (all databases or this one); the message names the reason and the fix `ALTER ROLE <role> RESET ALL` (as the owner), never a password. Resetting at start was rejected: the owner may lack `CREATEROLE`. **B-032:** session seal v2 = MAC of `session2|id|person|member|society|client|expiresAtMicros|lastUsedAtMicros`; an **ended** session has seal `NULL` (so un-ending fails); the seal is checked on **every request** (`SessionAuthenticator`) and at renewal; `touch` writes a new seal. `V14` clears all seals: one forced re-login (README release note) | AC-3.3, AC-3.4; verified that the app role can `ALTER ROLE … SET` itself, also `IN DATABASE` (section 13) |
| **D-8** | US-2 limits, rate limit | Before POI opens the file, `SpreadsheetReader` streams the zip once (commons-compress `ZipArchiveInputStream`, the same reader POI uses) counting **real** unpacked bytes: at most **40 parts**, **6 MiB per part**, **8 MiB in total**; `ZipSecureFile.setMaxEntrySize` and `IOUtils.setByteArrayMaxOverride` set to 6 MiB. Refusal = existing **400 `IMPORT_FILE_INVALID`**, new reason `UNPACKED_TOO_LARGE`. **Rate limit of the three admin file endpoints: not built now**; it goes with B-004 (application rate limits, before the first deployment), dated line added to B-004 | Measured: the largest valid file with every cell at its maximum length unpacks to 5.12 MB (Residents sheet) and 6.16 MB in total, so the requirement's "about 3 MB per part" would refuse valid files (R-3). Memory is bounded by the limits; a rate limit needs B-004's infrastructure |
| D-9 | Months | Database: `date`, always the 1st of the month (CHECK). Java entities: `LocalDate`. DTOs: `YearMonth`, JSON `"2026-12"` (`@Schema(type="string", pattern="^[0-9]{4}-(0[1-9]|1[0-2])$")`); query parameter `month` with `@DateTimeFormat(pattern = "yyyy-MM")` | No Hibernate `YearMonth` mapping risk; one form on the wire |
| D-10 | "First month without bills" | `firstOpenMonth` = (latest `billing_month` of any bill of the society, live or cancelled) + 1; with no bill: the first billing month; with no first billing month: the current month (IST). A new head's first rate starts there (AC-5.2). A new rate with `effectiveFrom ≤ latest billed month` is refused (`RATE_MONTH_HAS_BILLS`, AC-6.2); without bills any month within ±24 months of today is allowed | Bills already made never change and a month between two billed months cannot get a rate that differs from its neighbours' history |
| D-11 | A line that rounds to ₹0.00 | Left out (like an empty rate). A flat whose lines are all left out is skipped `NOTHING_TO_CHARGE` | BR-10 rounding of tiny areas × tiny rates; AC-8.3 "not a ₹0.00 bill" |
| D-12 | Run total column | `bill_run.total` is `numeric(14,2)` (sum of up to 2,000 bills of at most ₹99,99,999.99); every bill and line amount stays `numeric(12,2)` | An aggregate, not a money amount of one record (CLAUDE.md rule kept for records) |
| D-13 | Run errors | Manual: not ready (no first month / no active head) → **409 `BILLING_NOT_READY`** (no run row; E-8 "refused with the reason"); month outside the window → **400 `BILL_MONTH_NOT_ALLOWED`**; an error during the run (total over the cap, number limit, constraint, anything) → FAILED row + **422 `BILL_RUN_FAILED`** (`runId`, `failureCode`, `flatLabel`), unexpected exceptions → FAILED row (`INTERNAL_ERROR`) + 500. System: not ready → FAILED row (`NO_FIRST_BILLING_MONTH` / `NO_ACTIVE_HEAD`, AC-10.6) | AC-9.6, AC-10.6, E-8, E-14 |
| D-14 | "Cancel all bills of <month>" confirmation | The UI shows the month label (`Dec 2026`, the English short form used for every date) and enables Confirm only when the typed text equals it (trimmed, ignoring case). The API requires `confirmMonth` equal to `month` | Typing is a UI safety; the API still refuses a careless call |
| D-15 | Method and "applies to" changes | Method change only when the head is on no bill (`CHARGE_METHOD_LOCKED` otherwise); it needs a new `rate`, replaces every rate by one rate from `firstOpenMonth`; to Per unit: selected flats without units get units 1 (shown for editing); from Per unit: units are cleared. "Applies to" may change any time; away from Selected flats the selected rows are removed (one audit row per flat) | BR-9; no half-valid rate rows |
| D-16 | Removing the last rate | Refused **409 `LAST_RATE`** ("deactivate or delete the head instead") | A head always has a rate history |
| D-17 | Society name and address on a bill | Read live from the society profile (`SocietyService.letterhead`); the note is copied at the bill date (AC-12.2 says only the note is "as it was") | PDF with copies comes with F-005 (Q13) |
| D-18 | Menu | One item "Billing" → `/bills` (`BILLS_VIEW`, web and mobile). On web the bills page has tabs Bills · Bill runs · Charge heads · Settings (`BILLING_MANAGE` for the last three). "My bills" → `/my-bills` (`MY_BILLS`, `requiresFlat`) | Section 6 "Menu: Billing (S-19 to S-24)" |
| D-19 | B-035 | Root script `pnpm -r --workspace-concurrency=1 --if-present test`; mobile `jest.config.js` `testTimeout: 15000` (same as web) | Test settings only (AC-1.1) |
| D-20 | Multi-line note | `@SafeText(allowLineBreaks = true)` (new attribute): U+000A and U+000D allowed, all other control/format characters refused; the service stores `\r\n` as `\n`. Same option in `isSafeText(text, { allowLineBreaks })` with new fixture cases | BR-15 of F-003 "except line breaks" in one place |
| D-21 | Run states | Only `DONE` and `FAILED` are stored; a running run is invisible (it holds the lock; a second gets `BILLING_BUSY`) | No stuck "Running" rows after a crash |

## 1. Reuse plan
| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Charge any amount to a flat | registry: _(planned)_ `ChargeService` `com.hsp.billing` | **Create new (generic)**: `ChargeCalculator`, `ChargeService`, `BillCancellationPolicy`, `bill.kind`, `bill_line.source` | Planned engine for F-004/F-005/F-006/F-015 (ADR-013) |
| Flats, area, use, occupancy, owners, tenants | `FlatRepository.findAllWithWing`, `FlatLinkRepository.findCurrentOfFlats/findCurrentOfMember`, `TenancyRepository.findCurrentOf`, `LinkQueryService.occupancy`, `ResidentAccessService.summaries` | **Extend** the flat module with `FlatBillingFacts` (uses those, no new query) | Billing may not use flat repositories (`featuresDoNotTouchEachOthersRepositories`); BR-9 stays in `LinkQueryService` |
| Area basis, letterhead | `SocietyService.areaBasisOf` | Reuse; **extend** with `letterhead(societyId)` | `SocietyRepository` only in `com.hsp.society.service` (G-F3-1) |
| Caller re-check | `CallerCheck.requireStillAllowed` | Reuse | Every billing write after the lock |
| Names of who ran / cancelled | `ResidentAccessService.summaries(ids, false)` | Reuse | No `Person` outside `people` |
| Lock | `AdvisoryLock.tryLock` | Reuse (`BillingLock` wraps the key) | BR-19 |
| Society isolation | RLS (ADR-012), `RlsInventoryIT`, `SocietyBindingJpaDialect` | Reuse; 9 new lines in `EXPECTED` | US-14 |
| Job per society | `AuthCleanupJob` pattern, `SocietyContext.runAs`, ADR-012 rule 2 | Reuse pattern; new narrow function X-9 | D-1 |
| Audit | `AuditLog.record`, `AuditAction` | **Extend** (13 actions) | BR-17 |
| Errors | `HspException.with`, `ErrorCode`, `ConstraintErrors`, `FieldViolation` | **Extend** (12 codes, 7 constraint rows) | RFC 7807 |
| Paging | `PageQuery`, `PageResponse`, `@SortableFields`, `@PagingParameters` | Reuse | Lists |
| Text rules | `@SafeText`, `isSafeText`, `test-fixtures/safe-text.json` | **Extend** (`allowLineBreaks`, D-20) | Note on every bill |
| Money and dates | `MoneyJacksonConfig`, `BusinessTime.today`, `formatInr`, `formatDateOnly`, `MONTHS` | Reuse; **extend** shared with `formatMonth`, `currentMonthIst`, `addMonths` | D-9 |
| Permissions and menu | `Permission`, `RolePermissions`, `MENU`, `visibleMenu`, `AbstractPermissionMatrixIT` | Extend | D-5, D-18 |
| Web lists, details, forms | `ListPage`, `DataTable`, `FilterBar`, `Pagination`, `DetailsList`, `FormField`, `TextField`, `NativeSelect`, `ConfirmDialog`, `FormAlert`, `RequirePermission` | Reuse | S-19 to S-26 |
| Flat chooser | `PersonPicker` pattern, `useFlats` | **Create new (generic)** `web/src/components/form/FlatPicker.tsx` | F-006 charges selected flats with the same chooser |
| Mobile lists, details | `ListScreen`, `SearchFilter`, `ChoiceFilter`, `DetailsList`, `RequirePermission`, `AppScreen` | Reuse | S-24 to S-26 on mobile |
| Spreadsheet limits | `SpreadsheetReader` | Extend in place (AC-2.4) | One place for every spreadsheet |
| Session seal | `SessionService.sessionSeal`, `SessionStore`, `HmacHasher` | Extend | B-032 |
| Start-up role check | `DatabaseRoleCheck.PROBLEMS_SQL` | Extend (one more line) | B-029 |
| Playwright | `logInAsAdmin`, `shot`, `fitsTheWidth`, `db.ts sql()`, `global-setup.ts` seeds | Reuse; new `seed-billing.sql` | Section 10.4 |

## 2. Generic opportunities
1. **Billing engine (ADR-013):** `ChargeCalculator`, `ChargeService.issue`, `BillDraft`/`LineDraft`, `BillCancellationPolicy`, `bill.kind`, `bill_line.source`, `FinancialYear`, `BillNumbers`. F-005 penalties and F-006 one-time charges add enum values, a planner and (F-005) a cancellation policy.
2. **`FlatPicker`** (web, `components/form`): search + wing filter, multi-select, optional per-row number input (units). F-006 reuses it.
3. **`FlatBillingFacts`**: "every live flat with use, area, occupancy, owner names" and "which flats may this member see as Owner/Tenant, from when" are needed again by F-005 (dues), F-006, F-012 (reports).
4. **`formatMonth` / `monthSchema` / `currentMonthIst` / `addMonths`** in `packages/shared` (F-005, F-012 use months).
5. **`@SafeText(allowLineBreaks = true)`** for every multi-line text (notices F-008, complaints F-009).
6. **`BillLinesTable`** (web) used by the preview, the bill details and later the F-005 receipt.

## 3. API contract
Base `/api/v1`. All endpoints authenticated; every handler has exactly one `@PreAuthorize("hasAuthority('X')")`. Money fields are JSON strings with 2 decimals (`"2337.50"`, ADR-005); months `"YYYY-MM"`; dates `"YYYY-MM-DD"`; instants ISO UTC. All errors are RFC 7807 with `type = urn:hsp:problem:<code-in-kebab-case>` and `code`. A record of another society, a deleted record or an id that does not exist is **404 `NOT_FOUND`** everywhere. Writes that carry `version` refuse a stale one with **409 `CONCURRENT_MODIFICATION`**. Every billing write answers **409 `BILLING_BUSY`** when the society's billing lock is held.

### 3.1 New error codes (`ErrorCode`, `messages*.properties` title + detail in en/hi/mr, `errors.<CODE>` in the three locale JSON files)
| Code | HTTP | Properties | When |
|---|---|---|---|
| `BILLING_BUSY` | 409 | – | The billing lock of the society is held (a run, a cancel or a set-up change). Text: "Billing is busy (a bill run or another change is in progress). Try again in a moment." |
| `BILLING_NOT_READY` | 409 | `missing`: array of `FIRST_BILLING_MONTH`, `ACTIVE_HEAD` | Auto billing On, preview or generate without a first billing month or an active head (AC-4.5, E-8) |
| `BILL_MONTH_NOT_ALLOWED` | 400 | `earliest`, `latest` (`YYYY-MM`) | Preview / generate month outside BR-14 (AC-9.4) |
| `FIRST_MONTH_LOCKED` | 409 | – | First billing month changed while any bill exists (AC-4.4) |
| `RATE_MONTH_HAS_BILLS` | 409 | `billedUpTo`, `firstOpenMonth` (`YYYY-MM`) | New or removed rate for a month ≤ the latest billed month (AC-6.2, D-10) |
| `LAST_RATE` | 409 | – | Removing the only rate of a head (D-16) |
| `CHARGE_HEAD_IN_USE` | 409 | – | Delete of a head that is on a bill (AC-5.7). Text "Used on bills: deactivate it instead." |
| `CHARGE_METHOD_LOCKED` | 409 | – | Method change of a head that is on a bill (AC-5.8). Text "Create a new head and deactivate this one." |
| `ACTIVE_HEAD_LIMIT` | 409 | `limit` = 30 | Add or activate the 31st active head (AC-5.10) |
| `BILL_ALREADY_CANCELLED` | 409 | – | Cancel of a cancelled bill (AC-11.4) |
| `BILL_HAS_PAYMENT` | 409 | `billNumber` | Reserved for F-005: thrown by a `BillCancellationPolicy` (AC-11.5). F-004 has no policy that throws it |
| `BILL_RUN_FAILED` | 422 | `runId`, `failureCode`, `flatLabel` (or null) | A manual run stopped; nothing saved; the FAILED run is listed (AC-9.6) |

Failure codes of a run (`bill_run.failure_code`, `failureCode`; texts `billing.failure.<CODE>`): `NO_FIRST_BILLING_MONTH`, `NO_ACTIVE_HEAD` (system runs only), `TOTAL_TOO_LARGE` (with `flatLabel`, E-14), `BILL_NUMBER_LIMIT`, `CONCURRENT_CHANGE` (a unique index fired), `INTERNAL_ERROR`.

New field-error message keys (`messages*.properties` and `validation.*` in the locale JSON): `validation.monthRange` {min, max}, `validation.rateRange` {min, max}, `validation.rateRequired`, `validation.rateNotForMethod`, `validation.money` (more than 2 decimals or not a number), `validation.perUnitNeedsSelected`, `validation.duplicate`, `validation.flatNotFound`, `validation.unitsRequired`, `validation.unitsNotAllowed`, `validation.confirmMonth`.

### 3.2 Billing settings (US-4) — `BillingSettingsController`, `/api/v1/billing-settings`
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/billing-settings` | `BILLING_MANAGE` | – | 200 `BillingSettingsView` (defaults when never saved: `autoBilling=false`, `firstBillingMonth=null`, `billDay=1`, `dueDays=15`, `billNote=null`, `version=null`) | 403 |
| PUT | `/billing-settings` | `BILLING_MANAGE` | `BillingSettingsUpdate` | 200 `BillingSettingsView` | 400 `VALIDATION_FAILED` (fields), 409 `CONCURRENT_MODIFICATION`, `FIRST_MONTH_LOCKED`, `BILLING_NOT_READY`, `BILLING_BUSY`, 403 |

```
BillingSettingsView { autoBilling: boolean, firstBillingMonth: "YYYY-MM"|null, billDay: int, dueDays: int, billNote: string|null,
                      version: long|null, billsExist: boolean, firstOpenMonth: "YYYY-MM", activeHeadCount: int }
BillingSettingsUpdate {
  autoBilling: boolean           @NotNull
  firstBillingMonth: "YYYY-MM"   nullable; service: within [current−12, current+12] months else field error validation.monthRange
  billDay: int                   @NotNull @Min(1) @Max(28)          (the @Min/@Max messages already used by F-003, e.g. FlatRequest.floor)
  dueDays: int                   @NotNull @Min(0) @Max(60)
  billNote: string               @Size(max = 500) @SafeText(allowLineBreaks = true); blank → null; "\r\n" → "\n"
  version: long                  null only for the very first save (no row); otherwise must equal the row's version
}
```
Service order (`BillingSettingsService.save`, `@Transactional`): `BillingLock.acquire` → `callers.requireStillAllowed(caller, BILLING_MANAGE)` → load row (or none) → version check (row exists and `version == null` → `CONCURRENT_MODIFICATION`; no row and `version != null` → `CONCURRENT_MODIFICATION`) → window check of the month → if `billsExist` and the first month differs → `FIRST_MONTH_LOCKED` → if `autoBilling` collect missing (`FIRST_BILLING_MONTH` when the new value is null, `ACTIVE_HEAD` when no active head) → `BILLING_NOT_READY` with `missing` → save + `saveAndFlush` → audit `BILLING_SETTINGS_CHANGED` {fields: [...], from: {...}, to: {...}} (only the changed fields; the note text is stored as it is, it holds no personal data) → return view.

### 3.3 Charge heads, rates, selected flats (US-5, US-6, US-7) — `ChargeHeadController`, `/api/v1/charge-heads`
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/charge-heads` | `BILLING_MANAGE` | query `active` (true/false, optional), paging, `@SortableFields({"displayOrder","name"})`, default `displayOrder,asc` then `name` then `id` | 200 `PageResponse<ChargeHeadListItem>` | 400 paging, 403 |
| POST | `/charge-heads` | `BILLING_MANAGE` | `ChargeHeadCreate` | 201 `ChargeHeadDetails`, `Location: /api/v1/charge-heads/{id}` | 400 `VALIDATION_FAILED`, 409 `DUPLICATE_VALUE` (field `name`), `ACTIVE_HEAD_LIMIT`, `BILLING_BUSY` |
| GET | `/charge-heads/{id}` | `BILLING_MANAGE` | – | 200 `ChargeHeadDetails` | 404 |
| PUT | `/charge-heads/{id}` | `BILLING_MANAGE` | `ChargeHeadUpdate` | 200 `ChargeHeadDetails` | 400, 404, 409 `CONCURRENT_MODIFICATION`, `DUPLICATE_VALUE`, `CHARGE_METHOD_LOCKED`, `BILLING_BUSY` |
| POST | `/charge-heads/{id}/activate` | `BILLING_MANAGE` | `HeadVersion {version @NotNull}` | 200 `ChargeHeadDetails` | 404, 409 `CONCURRENT_MODIFICATION`, `ACTIVE_HEAD_LIMIT`, `BILLING_BUSY` |
| POST | `/charge-heads/{id}/deactivate` | `BILLING_MANAGE` | `HeadVersion {version @NotNull}` | 200 `ChargeHeadDetails` | 404, 409 |
| DELETE | `/charge-heads/{id}?version=` | `BILLING_MANAGE` | – | 204 | 404, 409 `CHARGE_HEAD_IN_USE`, `CONCURRENT_MODIFICATION`, `BILLING_BUSY` |
| POST | `/charge-heads/{id}/rates` | `BILLING_MANAGE` | `NewRateRequest` | 201 `ChargeHeadDetails` | 400, 404, 409 `RATE_MONTH_HAS_BILLS`, `DUPLICATE_VALUE` (field `effectiveFrom`), `CONCURRENT_MODIFICATION`, `BILLING_BUSY` |
| DELETE | `/charge-heads/{id}/rates/{rateId}?version=` (head version) | `BILLING_MANAGE` | – | 200 `ChargeHeadDetails` | 404, 409 `RATE_MONTH_HAS_BILLS`, `LAST_RATE`, `CONCURRENT_MODIFICATION`, `BILLING_BUSY` |
| GET | `/charge-heads/{id}/flats` | `BILLING_MANAGE` | – | 200 `HeadFlatsView` | 404 |
| PUT | `/charge-heads/{id}/flats` | `BILLING_MANAGE` | `HeadFlatsUpdate` | 200 `HeadFlatsView` | 400 (fields `flats[i].flatId`, `flats[i].units`), 404, 409 `INVALID_STATE` (`reason: NOT_SELECTED_FLATS`), `CONCURRENT_MODIFICATION`, `BILLING_BUSY` |

```
ChargeMethod = FIXED_PER_FLAT | PER_SQFT | PER_UNIT ;  AppliesTo = ALL_FLATS | RENTED_FLATS | SELECTED_FLATS
RateInput   { residentialRate: money|null, commercialRate: money|null, unitRate: money|null }   each @Digits(integer = 7, fraction = 2) @DecimalMin("0.01")
ChargeHeadCreate { name @NotBlank @Size(min=2,max=60) @SafeText(startsWithLetterOrDigit = true); description @Size(max=200) @SafeText (blank → null);
                   method @NotNull; appliesTo @NotNull; displayOrder @NotNull @Min(1) @Max(99); rate @NotNull @Valid RateInput }
ChargeHeadUpdate { name, description, method, appliesTo, displayOrder (as create); rate @Valid RateInput (required only when method changes); version @NotNull }
NewRateRequest   { effectiveFrom "YYYY-MM" @NotNull; residentialRate, commercialRate, unitRate (as RateInput); version @NotNull (head) }
HeadFlatsUpdate  { version @NotNull (head); flats @NotNull @Size(max = 5000) List<HeadFlatInput> }   HeadFlatInput { flatId @NotNull uuid; units Integer @Min(1) @Max(99) }
RateView         { id, effectiveFrom "YYYY-MM", residentialRate, commercialRate, unitRate (money|null), removable: boolean }
ChargeHeadListItem { id, name, method, appliesTo, displayOrder, active, currentRate: RateView|null, nextRate: RateView|null, selectedFlatCount, version }
ChargeHeadDetails  { id, name, description, method, appliesTo, displayOrder, active, onBills: boolean, rates: RateView[] (newest effectiveFrom first),
                     currentRate, nextRate, selectedFlatCount, firstOpenMonth "YYYY-MM", activeHeadCount, version }
HeadFlatsView    { headVersion, method, flats: [{ flatId, label, wingId, units|null }] (ordered by label, deleted flats left out) }
```
**Rate rules (`ChargeRules.checkRate(method, RateInput)`, field errors, nothing saved):**
- `FIXED_PER_FLAT`: `unitRate` must be null (`validation.rateNotForMethod`); at least one of residential/commercial (`validation.rateRequired` on `residentialRate`, AC-5.4); each 0.01 to 10,00,000.00 (`validation.rateRange` {min: "0.01", max: "1000000.00"}).
- `PER_SQFT`: same, each 0.01 to 1,000.00.
- `PER_UNIT`: `unitRate` required, 0.01 to 1,00,000.00; residential and commercial must be null; `appliesTo` must be `SELECTED_FLATS` (`validation.perUnitNeedsSelected` on `appliesTo`, AC-5.5).
- More than 2 decimals or not a number → `validation.money` (bean validation `@Digits`).

**`current` and `next` rate:** current = the not-deleted rate with the greatest `effective_from ≤ current month (IST)`; next = the smallest `effective_from > current month`. `removable` = `effective_from > billedUpTo` (or no bill) and the head has at least 2 rates.

**Head rules:** create: active heads < 30 else `ACTIVE_HEAD_LIMIT`; first rate `effective_from = firstOpenMonth` (D-10). Update: name/description/order/appliesTo free; method change → `onBills` ⇒ `CHARGE_METHOD_LOCKED`, else D-15. Activate: count < 30. Delete: `onBills` (any `bill_line.charge_head_id = id`) ⇒ `CHARGE_HEAD_IN_USE`; else soft-delete head, its rates and its selected flats. `onBills` = `BillLineRepository.existsByChargeHeadId(id)`.

**Selected flats (`ChargeHeadService.saveFlats`):** head must be `SELECTED_FLATS` else `INVALID_STATE` (`reason: NOT_SELECTED_FLATS`). Duplicate `flatId` → `validation.duplicate` on `flats[i].flatId`. Unknown or deleted flat (`FlatBillingFacts.refs`) → `validation.flatNotFound`. `PER_UNIT`: `units` required (`validation.unitsRequired`); other methods: `units` must be null (`validation.unitsNotAllowed`). Diff against the stored rows **whose flat still exists**: new → insert + audit `CHARGE_HEAD_FLAT_ADDED` {head, flatLabel, units}; missing → soft delete + `CHARGE_HEAD_FLAT_REMOVED` {head, flatLabel, units}; units changed → update + `CHARGE_HEAD_FLAT_UNITS_CHANGED` {head, flatLabel, from, to}. Rows of deleted flats are left untouched (AC-7.4). Then `forceIncrementVersion(head)`.

### 3.4 Bill runs: preview, generate, list (US-8, US-9, US-12) — `BillRunController`, `/api/v1/bill-runs`
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/bill-runs/preview?month=YYYY-MM` | `BILLING_MANAGE` | – | 200 `BillPreview` | 400 `BILL_MONTH_NOT_ALLOWED` / bad month, 409 `BILLING_NOT_READY`, 403 |
| POST | `/bill-runs` | `BILLING_MANAGE` | `{ month: "YYYY-MM" @NotNull }` | 201 `BillRunDetails`, `Location` | 400 `BILL_MONTH_NOT_ALLOWED`, 409 `BILLING_NOT_READY`, `BILLING_BUSY`, 422 `BILL_RUN_FAILED`, 500 (FAILED row written) |
| GET | `/bill-runs` | `BILLS_VIEW` | query `month` (opt.), `status` (`DONE`/`FAILED`, opt.), paging, sort `startedAt` (default desc) | 200 `PageResponse<BillRunListItem>` | 400, 403 |
| GET | `/bill-runs/{id}` | `BILLS_VIEW` | – | 200 `BillRunDetails` | 404 |

```
BillPreview { month, billDate "YYYY-MM-DD", dueDate, flatsToBill, flatsSkipped, flatsAlreadyBilled, grandTotal: money,
              heads:   [{ headId, name, lines: int, total: money }]   (display order),
              skipped: [{ flatId, label, reason: "NOTHING_TO_CHARGE" }],
              problems:[{ flatId, label, code: "TOTAL_TOO_LARGE", total: money }],   (generate would fail; shown in red)
              flats:   [{ flatId, label, billedTo: string[], total: money,
                          lines: [{ lineNo, headId, headName, method, rate, quantity, amount }] }] }   (ordered by label)
BillRunListItem { id, month, trigger: MANUAL|SYSTEM, startedByName|null, startedAt, finishedAt, status: DONE|FAILED,
                  failureCode|null, failureFlatLabel|null, billsMade, flatsSkipped, flatsAlreadyBilled, total }
BillRunDetails  = BillRunListItem + { skipped: [{ flatId, label, reason }] }
```
`quantity` is `"1.00"` for Fixed per flat, the area for Per sq.ft, the units (`"2.00"`) for Per unit. `billedTo` empty = the UI shows "Owner not recorded" (`billing.ownerNotRecorded`).

### 3.5 Bills (US-11, US-12) — `BillController`, `/api/v1/bills`
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/bills` | `BILLS_VIEW` | query `month`, `wingId`, `flatId`, `status` (`ISSUED`/`CANCELLED`), `search` (flat label or bill number, contains, ignoring case, max 30 chars), paging (size 20 default), `@SortableFields({"billingMonth","billNumber","flatLabel","total","dueDate"})`, default `billingMonth,desc` then `flatLabel,asc` then `id` | 200 `BillPage` | 400, 403 |
| GET | `/bills/{id}` | `BILLS_VIEW` | – | 200 `BillDetails` | 404 |
| POST | `/bills/{id}/cancel` | `BILLING_MANAGE` | `{ reason @NotBlank @Size(min=5,max=200) @SafeText; version @NotNull }` | 200 `BillDetails` | 400, 404, 409 `BILL_ALREADY_CANCELLED`, `BILL_HAS_PAYMENT` (F-005), `CONCURRENT_MODIFICATION`, `BILLING_BUSY` |
| POST | `/bills/cancel-month` | `BILLING_MANAGE` | `{ month @NotNull, confirmMonth @NotNull, reason (as above) }`; `confirmMonth != month` → 400 field `confirmMonth` `validation.confirmMonth` | 200 `{ month, cancelled: int }` | 400, 409 `BILL_HAS_PAYMENT`, `BILLING_BUSY` |

```
BillPage     { items: BillListItem[], page, size, totalItems, liveTotal: money }   (liveTotal = sum of ISSUED bills matching the filters, AC-12.1)
BillListItem { id, billNumber, flatId, flatLabel, billedTo: string[], billingMonth, billDate, dueDate, total, status: ISSUED|CANCELLED }
BillDetails  { id, billNumber, kind, billingMonth, billDate, dueDate, flatId, flatLabel, flatUse, area, areaBasis, billedTo: string[],
               lines: [{ lineNo, headName, method, rate, quantity, amount }], total, note|null, status,
               cancelReason|null, cancelledAt|null, cancelledByName|null,
               society: { name, registrationNo|null, addressLine1|null, addressLine2|null, locality|null, city|null, stateCode|null, pinCode|null },
               version }
```

### 3.6 My bills (US-13) — `MyBillController`, `/api/v1/my-bills`
| Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/my-bills` | `MY_BILLS` | query `flatId` (opt.), paging (size 20), sort fixed `billingMonth,desc` then `flatLabel` then `id` (`@SortableFields({"billingMonth"})`) | 200 `MyBillPage { items: MyBillItem[], page, size, totalItems, flats: [{ flatId, label, relation: OWNER|TENANT }] }`; `MyBillItem { id, billNumber, flatId, flatLabel, billingMonth, total, dueDate, status }` | 400, 403 |
| GET | `/my-bills/{id}` | `MY_BILLS` | – | 200 `BillDetails` | 404 for any bill outside the caller's scope (AC-13.4) |
A `flatId` filter for a flat that is not one of the caller's gives an empty page (no 404: it leaks nothing).

## 4. Data model
### 4.1 Migrations
| File | Slice | Content |
|---|---|---|
| `V14__rls_hardening_and_session_seal.sql` | 0 (T-3) | B-026, B-027, B-032 (4.2). Exact text below |
| `V15__billing.sql` | A (T-4) | 9 tables, RLS, grants, X-9 (4.3). Exact text below |

Both verified on PostgreSQL 16.16 on top of V1 to V13 (section 13). `HealthAndFlywayIT` list gets `"14", "15"` between `"13"` and `"9000"`. Never edit V1 to V13.

### 4.2 `V14__rls_hardening_and_session_seal.sql` (copy exactly)
```sql
-- F-004 slice 0, US-3 (B-026, B-027, B-032). V12 and V13 are applied and never edited. B-029 is a start-up check (no SQL here).

-- B-026 (F-024/SEC-3): no time parameter, the database's own time (transaction start); only ACTIVE or INVITED members.
DROP FUNCTION hsp_rls.record_login(uuid, timestamptz);
CREATE FUNCTION hsp_rls.record_login(p_member uuid) RETURNS integer
    LANGUAGE sql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    WITH changed AS (
        UPDATE public.society_member SET first_login_at = coalesce(first_login_at, now()), last_login_at = now()
        WHERE id = p_member AND deleted_at IS NULL AND status IN ('ACTIVE', 'INVITED')
        RETURNING 1
    )
    SELECT count(*)::integer FROM changed
$$;
REVOKE ALL ON FUNCTION hsp_rls.record_login(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.record_login(uuid) TO ${approle};

-- B-027 (F-024/SEC-4): at most 1000 numbers per call, enforced by the database. Same signature and result type, so the
-- privileges of V12 stay (CREATE OR REPLACE keeps them).
CREATE OR REPLACE FUNCTION hsp_rls.mobiles_in_use(p_mobiles text[]) RETURNS SETOF text
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF coalesce(cardinality(p_mobiles), 0) > 1000 THEN
        RAISE EXCEPTION 'mobiles_in_use: at most 1000 numbers per call' USING ERRCODE = '22023';
    END IF;
    RETURN QUERY SELECT p.mobile::text FROM public.person p WHERE p.mobile = ANY (p_mobiles) AND p.deleted_at IS NULL;
END
$$;

-- B-032 (F-024/INFO-4): the session seal now also covers expires_at and last_used_at, and an ended session has no seal.
-- Seals of the old form are refused anyway; clearing them makes the one forced re-login explicit (README "Release notes").
UPDATE login_session SET seal = NULL;
```

### 4.3 `V15__billing.sql` (copy exactly; `${approle}` is the Flyway placeholder of ADR-012)
```sql
-- F-004 maintenance billing (design 4.3, ADR-013). Nine society tables. Each has the standard column block (ADR-005), the
-- zero-UUID check, UNIQUE (id, society_id) as the target of composite foreign keys, row-level security with the policy
-- society_isolation and the grants the code uses (ADR-012 rules 1 to 3), and a line in RlsInventoryIT.EXPECTED.
-- Money is numeric(12,2); a run total is numeric(14,2) (sum of up to 2,000 bills of at most 99,99,999.99).
-- Months are stored as the first day of the month (date). Nothing in this file is ever hard-deleted (no DELETE grant).

-- 1. Settings, charge heads, rates, selected flats (slice A)
CREATE TABLE billing_settings (
    id                   uuid          PRIMARY KEY,
    society_id           uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                       REFERENCES society (id),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(64)   NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(64)   NOT NULL,
    deleted_at           timestamptz   NULL,
    deleted_by           varchar(64)   NULL,
    version              bigint        NOT NULL DEFAULT 0,
    auto_billing         boolean       NOT NULL DEFAULT false,
    first_billing_month  date          NULL,
    bill_day             smallint      NOT NULL DEFAULT 1,
    due_days             smallint      NOT NULL DEFAULT 15,
    bill_note            varchar(500)  NULL,
    CONSTRAINT ck_billing_settings_first_month CHECK (first_billing_month IS NULL OR extract(day FROM first_billing_month) = 1),
    CONSTRAINT ck_billing_settings_bill_day CHECK (bill_day BETWEEN 1 AND 28),
    CONSTRAINT ck_billing_settings_due_days CHECK (due_days BETWEEN 0 AND 60),
    CONSTRAINT ck_billing_settings_auto CHECK (NOT auto_billing OR first_billing_month IS NOT NULL),
    CONSTRAINT uq_billing_settings_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_billing_settings_society ON billing_settings (society_id) WHERE deleted_at IS NULL;

CREATE TABLE charge_head (
    id             uuid          PRIMARY KEY,
    society_id     uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                 REFERENCES society (id),
    created_at     timestamptz   NOT NULL,
    created_by     varchar(64)   NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(64)   NOT NULL,
    deleted_at     timestamptz   NULL,
    deleted_by     varchar(64)   NULL,
    version        bigint        NOT NULL DEFAULT 0,
    name           varchar(60)   NOT NULL,
    description    varchar(200)  NULL,
    method         varchar(20)   NOT NULL,
    applies_to     varchar(20)   NOT NULL,
    display_order  smallint      NOT NULL,
    active         boolean       NOT NULL DEFAULT true,
    CONSTRAINT ck_charge_head_name CHECK (char_length(name) BETWEEN 2 AND 60),
    CONSTRAINT ck_charge_head_method CHECK (method IN ('FIXED_PER_FLAT', 'PER_SQFT', 'PER_UNIT')),
    CONSTRAINT ck_charge_head_applies_to CHECK (applies_to IN ('ALL_FLATS', 'RENTED_FLATS', 'SELECTED_FLATS')),
    CONSTRAINT ck_charge_head_unit_selected CHECK (method <> 'PER_UNIT' OR applies_to = 'SELECTED_FLATS'),
    CONSTRAINT ck_charge_head_order CHECK (display_order BETWEEN 1 AND 99),
    CONSTRAINT uq_charge_head_id_society UNIQUE (id, society_id)
);
-- BR-8: unique ignoring case among heads that are not deleted (active and inactive)
CREATE UNIQUE INDEX ux_charge_head_name ON charge_head (society_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE charge_rate (
    id                uuid           PRIMARY KEY,
    society_id        uuid           NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                     REFERENCES society (id),
    created_at        timestamptz    NOT NULL,
    created_by        varchar(64)    NOT NULL,
    updated_at        timestamptz    NOT NULL,
    updated_by        varchar(64)    NOT NULL,
    deleted_at        timestamptz    NULL,
    deleted_by        varchar(64)    NULL,
    version           bigint         NOT NULL DEFAULT 0,
    charge_head_id    uuid           NOT NULL,
    effective_from    date           NOT NULL,
    residential_rate  numeric(12, 2) NULL,
    commercial_rate   numeric(12, 2) NULL,
    unit_rate         numeric(12, 2) NULL,
    CONSTRAINT fk_charge_rate_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT ck_charge_rate_month CHECK (extract(day FROM effective_from) = 1),
    CONSTRAINT ck_charge_rate_kind CHECK (
        (unit_rate IS NOT NULL AND residential_rate IS NULL AND commercial_rate IS NULL)
        OR (unit_rate IS NULL AND (residential_rate IS NOT NULL OR commercial_rate IS NOT NULL))),
    -- BR-7 outer bounds; the per-method limits are checked by the service (ChargeRules)
    CONSTRAINT ck_charge_rate_range CHECK (
        (residential_rate IS NULL OR residential_rate BETWEEN 0.01 AND 1000000.00)
        AND (commercial_rate IS NULL OR commercial_rate BETWEEN 0.01 AND 1000000.00)
        AND (unit_rate IS NULL OR unit_rate BETWEEN 0.01 AND 100000.00)),
    CONSTRAINT uq_charge_rate_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_charge_rate_month ON charge_rate (charge_head_id, effective_from) WHERE deleted_at IS NULL;

CREATE TABLE charge_head_flat (
    id              uuid          PRIMARY KEY,
    society_id      uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                  REFERENCES society (id),
    created_at      timestamptz   NOT NULL,
    created_by      varchar(64)   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(64)   NOT NULL,
    deleted_at      timestamptz   NULL,
    deleted_by      varchar(64)   NULL,
    version         bigint        NOT NULL DEFAULT 0,
    charge_head_id  uuid          NOT NULL,
    flat_id         uuid          NOT NULL,
    units           smallint      NULL,
    CONSTRAINT fk_charge_head_flat_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT fk_charge_head_flat_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_charge_head_flat_units CHECK (units IS NULL OR units BETWEEN 1 AND 99),
    CONSTRAINT uq_charge_head_flat_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_charge_head_flat ON charge_head_flat (charge_head_id, flat_id) WHERE deleted_at IS NULL;

-- 2. Runs, bills, lines, numbers (slice B)
CREATE TABLE bill_run (
    id                    uuid           PRIMARY KEY,
    society_id            uuid           NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                         REFERENCES society (id),
    created_at            timestamptz    NOT NULL,
    created_by            varchar(64)    NOT NULL,
    updated_at            timestamptz    NOT NULL,
    updated_by            varchar(64)    NOT NULL,
    deleted_at            timestamptz    NULL,
    deleted_by            varchar(64)    NULL,
    version               bigint         NOT NULL DEFAULT 0,
    billing_month         date           NOT NULL,
    trigger_kind          varchar(10)    NOT NULL,
    started_by_member_id  uuid           NULL,
    started_at            timestamptz    NOT NULL,
    finished_at           timestamptz    NOT NULL,
    status                varchar(10)    NOT NULL,
    failure_code          varchar(40)    NULL,
    failure_flat_label    varchar(30)    NULL,
    bills_made            integer        NOT NULL DEFAULT 0,
    flats_skipped         integer        NOT NULL DEFAULT 0,
    flats_already_billed  integer        NOT NULL DEFAULT 0,
    total                 numeric(14, 2) NOT NULL DEFAULT 0,
    CONSTRAINT fk_bill_run_member FOREIGN KEY (started_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_bill_run_month CHECK (extract(day FROM billing_month) = 1),
    CONSTRAINT ck_bill_run_trigger CHECK (trigger_kind IN ('MANUAL', 'SYSTEM')),
    CONSTRAINT ck_bill_run_by CHECK ((trigger_kind = 'MANUAL') = (started_by_member_id IS NOT NULL)),
    CONSTRAINT ck_bill_run_status CHECK (status IN ('DONE', 'FAILED')),
    CONSTRAINT ck_bill_run_failure CHECK ((status = 'FAILED') = (failure_code IS NOT NULL)),
    CONSTRAINT ck_bill_run_failed_empty CHECK (status = 'DONE' OR (bills_made = 0 AND total = 0)),
    CONSTRAINT ck_bill_run_counts CHECK (bills_made >= 0 AND flats_skipped >= 0 AND flats_already_billed >= 0 AND total >= 0),
    CONSTRAINT ck_bill_run_times CHECK (finished_at >= started_at),
    CONSTRAINT uq_bill_run_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_bill_run_society_month ON bill_run (society_id, billing_month DESC, started_at DESC);

CREATE TABLE bill_run_skip (
    id           uuid          PRIMARY KEY,
    society_id   uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                               REFERENCES society (id),
    created_at   timestamptz   NOT NULL,
    created_by   varchar(64)   NOT NULL,
    updated_at   timestamptz   NOT NULL,
    updated_by   varchar(64)   NOT NULL,
    deleted_at   timestamptz   NULL,
    deleted_by   varchar(64)   NULL,
    version      bigint        NOT NULL DEFAULT 0,
    bill_run_id  uuid          NOT NULL,
    flat_id      uuid          NOT NULL,
    flat_label   varchar(30)   NOT NULL,
    reason       varchar(30)   NOT NULL,
    CONSTRAINT fk_bill_run_skip_run FOREIGN KEY (bill_run_id, society_id) REFERENCES bill_run (id, society_id),
    CONSTRAINT fk_bill_run_skip_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_bill_run_skip_reason CHECK (reason IN ('NOTHING_TO_CHARGE')),
    CONSTRAINT uq_bill_run_skip_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_bill_run_skip_run ON bill_run_skip (bill_run_id);

CREATE TABLE bill_sequence (
    id              uuid          PRIMARY KEY,
    society_id      uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                  REFERENCES society (id),
    created_at      timestamptz   NOT NULL,
    created_by      varchar(64)   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(64)   NOT NULL,
    deleted_at      timestamptz   NULL,
    deleted_by      varchar(64)   NULL,
    version         bigint        NOT NULL DEFAULT 0,
    financial_year  varchar(7)    NOT NULL,
    last_number     integer       NOT NULL DEFAULT 0,
    CONSTRAINT ck_bill_sequence_year CHECK (financial_year ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_bill_sequence_last CHECK (last_number BETWEEN 0 AND 999999),
    CONSTRAINT uq_bill_sequence_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bill_sequence_year ON bill_sequence (society_id, financial_year) WHERE deleted_at IS NULL;

CREATE TABLE bill (
    id                      uuid            PRIMARY KEY,
    society_id              uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                            REFERENCES society (id),
    created_at              timestamptz     NOT NULL,
    created_by              varchar(64)     NOT NULL,
    updated_at              timestamptz     NOT NULL,
    updated_by              varchar(64)     NOT NULL,
    deleted_at              timestamptz     NULL,
    deleted_by              varchar(64)     NULL,
    version                 bigint          NOT NULL DEFAULT 0,
    bill_run_id             uuid            NOT NULL,
    kind                    varchar(20)     NOT NULL DEFAULT 'MONTHLY',
    flat_id                 uuid            NOT NULL,
    wing_id                 uuid            NOT NULL,
    flat_label              varchar(30)     NOT NULL,
    flat_use                varchar(20)     NOT NULL,
    area                    numeric(7, 2)   NOT NULL,
    area_basis              varchar(20)     NOT NULL,
    billing_month           date            NOT NULL,
    financial_year          varchar(7)      NOT NULL,
    number_in_year          integer         NOT NULL,
    bill_number             varchar(20)     NOT NULL,
    bill_date               date            NOT NULL,
    due_date                date            NOT NULL,
    billed_to               varchar(100)[]  NOT NULL,
    total                   numeric(12, 2)  NOT NULL,
    note                    varchar(500)    NULL,
    status                  varchar(10)     NOT NULL DEFAULT 'ISSUED',
    cancel_reason           varchar(200)    NULL,
    cancelled_at            timestamptz     NULL,
    cancelled_by_member_id  uuid            NULL,
    CONSTRAINT fk_bill_run FOREIGN KEY (bill_run_id, society_id) REFERENCES bill_run (id, society_id),
    CONSTRAINT fk_bill_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_bill_wing FOREIGN KEY (wing_id, society_id) REFERENCES wing (id, society_id),
    CONSTRAINT fk_bill_cancelled_by FOREIGN KEY (cancelled_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_bill_kind CHECK (kind IN ('MONTHLY')),
    CONSTRAINT ck_bill_use CHECK (flat_use IN ('RESIDENTIAL', 'COMMERCIAL')),
    CONSTRAINT ck_bill_area CHECK (area > 0),
    CONSTRAINT ck_bill_area_basis CHECK (area_basis IN ('CARPET', 'BUILT_UP', 'SUPER_BUILT_UP')),
    CONSTRAINT ck_bill_month CHECK (extract(day FROM billing_month) = 1),
    CONSTRAINT ck_bill_year CHECK (financial_year ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_bill_number_in_year CHECK (number_in_year BETWEEN 1 AND 999999),
    CONSTRAINT ck_bill_number CHECK (bill_number = financial_year || '/' || lpad(number_in_year::text, 6, '0')),
    CONSTRAINT ck_bill_due CHECK (due_date >= bill_date AND due_date <= bill_date + 60),
    CONSTRAINT ck_bill_total CHECK (total BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT ck_bill_status CHECK (status IN ('ISSUED', 'CANCELLED')),
    CONSTRAINT ck_bill_cancel CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL)),
    CONSTRAINT uq_bill_id_society UNIQUE (id, society_id)
);
-- BR-12: a number is used once per society and financial year (cancelled bills keep theirs; bills are never deleted)
CREATE UNIQUE INDEX ux_bill_number ON bill (society_id, financial_year, number_in_year);
-- BR-3: at most one live monthly bill per flat and month (the second guard behind the billing lock)
CREATE UNIQUE INDEX ux_bill_live_month ON bill (flat_id, billing_month)
    WHERE kind = 'MONTHLY' AND status = 'ISSUED' AND deleted_at IS NULL;
CREATE INDEX ix_bill_society_month ON bill (society_id, billing_month DESC, number_in_year DESC);
CREATE INDEX ix_bill_flat_month ON bill (flat_id, billing_month DESC);
CREATE INDEX ix_bill_run ON bill (bill_run_id);

CREATE TABLE bill_line (
    id              uuid            PRIMARY KEY,
    society_id      uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                    REFERENCES society (id),
    created_at      timestamptz     NOT NULL,
    created_by      varchar(64)     NOT NULL,
    updated_at      timestamptz     NOT NULL,
    updated_by      varchar(64)     NOT NULL,
    deleted_at      timestamptz     NULL,
    deleted_by      varchar(64)     NULL,
    version         bigint          NOT NULL DEFAULT 0,
    bill_id         uuid            NOT NULL,
    line_no         smallint        NOT NULL,
    source          varchar(20)     NOT NULL,
    charge_head_id  uuid            NULL,
    head_name       varchar(60)     NOT NULL,
    method          varchar(20)     NOT NULL,
    rate            numeric(12, 2)  NOT NULL,
    quantity        numeric(9, 2)   NOT NULL,
    amount          numeric(12, 2)  NOT NULL,
    CONSTRAINT fk_bill_line_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT fk_bill_line_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT ck_bill_line_source CHECK (source IN ('CHARGE_HEAD')),
    CONSTRAINT ck_bill_line_head CHECK (source <> 'CHARGE_HEAD' OR charge_head_id IS NOT NULL),
    CONSTRAINT ck_bill_line_method CHECK (method IN ('FIXED_PER_FLAT', 'PER_SQFT', 'PER_UNIT')),
    CONSTRAINT ck_bill_line_no CHECK (line_no BETWEEN 1 AND 99),
    CONSTRAINT ck_bill_line_values CHECK (rate > 0 AND quantity > 0 AND amount BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT uq_bill_line_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bill_line_no ON bill_line (bill_id, line_no);
CREATE INDEX ix_bill_line_head ON bill_line (charge_head_id) WHERE charge_head_id IS NOT NULL;

-- 3. Row-level security and privileges (ADR-012 rule 1; RlsInventoryIT.EXPECTED gets the nine lines, kind S, "SIU")
ALTER TABLE billing_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON billing_settings FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_head ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_head FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_rate ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_rate FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_head_flat ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_head_flat FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_run ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_run FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_run_skip ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_run_skip FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_sequence ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_sequence FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_line ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_line FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON billing_settings, charge_head, charge_rate, charge_head_flat, bill_run, bill_run_skip,
    bill_sequence, bill, bill_line TO ${approle};

-- 4. X-9: the societies whose automatic billing is On (AC-14.3, D-1). Only the ids. Called only by BillingSocietyStore.
CREATE FUNCTION hsp_rls.societies_with_auto_billing() RETURNS SETOF uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT b.society_id
    FROM public.billing_settings b
    JOIN public.society s ON s.id = b.society_id
    WHERE b.auto_billing AND b.deleted_at IS NULL AND s.deleted_at IS NULL
    ORDER BY b.society_id
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_auto_billing() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_auto_billing() TO ${approle};
```

### 4.4 Table inventory (`RlsInventoryIT.EXPECTED`, one line each)
`billing_settings`, `charge_head`, `charge_rate`, `charge_head_flat`, `bill_run`, `bill_run_skip`, `bill_sequence`, `bill`, `bill_line`: `new Line("S", true, Set.of("society_isolation"), "SIU")`. `RlsInventoryIT.EXPECTED` uses `Map.ofEntries` already (no 10-entry limit).

### 4.5 Entities (`com.hsp.billing.entity`, each `extends BaseEntity`, `@SQLRestriction("deleted_at IS NULL")`, enums `@Enumerated(STRING)`)
| Entity | Table | Notes |
|---|---|---|
| `BillingSettings` | `billing_settings` | `LocalDate firstBillingMonth` (day 1), `short billDay`, `short dueDays`, `String billNote` |
| `ChargeHead` | `charge_head` | `ChargeMethod method`, `AppliesTo appliesTo`, `short displayOrder`, `boolean active` |
| `ChargeRate` | `charge_rate` | `UUID chargeHeadId` (plain column, `@Column(name="charge_head_id")`; no JPA relation), `LocalDate effectiveFrom`, three `BigDecimal` |
| `ChargeHeadFlat` | `charge_head_flat` | `UUID chargeHeadId`, `UUID flatId`, `Short units` |
| `BillRun` | `bill_run` | `BillRunTrigger triggerKind`, `UUID startedByMemberId`, `Instant startedAt/finishedAt`, `BillRunStatus status`, `String failureCode`, `String failureFlatLabel`, ints, `BigDecimal total` |
| `BillRunSkip` | `bill_run_skip` | `UUID billRunId`, `UUID flatId`, `String flatLabel`, `SkipReason reason` |
| `BillSequence` | `bill_sequence` | `String financialYear`, `int lastNumber` |
| `Bill` | `bill` | `@OneToMany(mappedBy="bill", cascade=PERSIST) @OrderBy("lineNo") List<BillLine> lines`; `List<String> billedTo` mapped like `Member.roles` (`@JdbcTypeCode(SqlTypes.ARRAY)`, `columnDefinition = "varchar(100)[]"`); `FlatUse flatUse` (reuse `com.hsp.flat.entity.FlatUse`), `AreaBasis areaBasis` (reuse `com.hsp.society.entity.AreaBasis`); method `cancel(String reason, Instant at, UUID memberId)` throws `BILL_ALREADY_CANCELLED` when not ISSUED |
| `BillLine` | `bill_line` | `@ManyToOne(fetch = LAZY) @JoinColumn(name = "bill_id", nullable = false) Bill bill` (the composite foreign key `(bill_id, society_id)` is enforced by the database; `society_id` is filled by `@TenantId` as for every entity); `BillLineSource source`, `UUID chargeHeadId`, `String headName`, `ChargeMethod method`, `BigDecimal rate, quantity, amount`, `short lineNo` |
Enums (`com.hsp.billing.entity`): `ChargeMethod`, `AppliesTo`, `BillKind {MONTHLY}`, `BillStatus {ISSUED, CANCELLED}`, `BillRunTrigger {MANUAL, SYSTEM}`, `BillRunStatus {DONE, FAILED}`, `BillLineSource {CHARGE_HEAD}`, `SkipReason {NOTHING_TO_CHARGE}`, `RunFailure {NO_FIRST_BILLING_MONTH, NO_ACTIVE_HEAD, TOTAL_TOO_LARGE, BILL_NUMBER_LIMIT, CONCURRENT_CHANGE, INTERNAL_ERROR}`.

### 4.6 Repositories (`com.hsp.billing.repository`, each `extends HspRepository<…>`, interface annotated `@Transactional(readOnly = true)`, JPQL only, no new function name)
- `BillingSettingsRepository`: `Optional<BillingSettings> findFirstBy()` (one per society; the tenant filter scopes it).
- `ChargeHeadRepository`: `Page<ChargeHead> findByActive(Boolean active, Pageable)` (null = all via `@Query("select h from ChargeHead h where (:active is null or h.active = :active)")`), `long countByActiveTrue()`, `List<ChargeHead> findByActiveTrueOrderByDisplayOrderAscNameAsc()`.
- `ChargeRateRepository`: `List<ChargeRate> findByChargeHeadIdOrderByEffectiveFromDesc(UUID)`, `List<ChargeRate> findByChargeHeadIdIn(Collection<UUID>)`.
- `ChargeHeadFlatRepository`: `List<ChargeHeadFlat> findByChargeHeadId(UUID)`, `List<ChargeHeadFlat> findByChargeHeadIdIn(Collection<UUID>)`, `@Query("select f.chargeHeadId, count(f) from ChargeHeadFlat f group by f.chargeHeadId") List<Object[]> countPerHead()` (the service subtracts deleted flats through `FlatBillingFacts.refs`).
- `BillRunRepository`: `boolean existsByBillingMonthAndStatus(LocalDate, BillRunStatus)`, `@Query` page with optional month/status.
- `BillRunSkipRepository`: `List<BillRunSkip> findByBillRunIdOrderByFlatLabel(UUID)`.
- `BillSequenceRepository`: `Optional<BillSequence> findByFinancialYear(String)`.
- `BillRepository` (+ `JpaSpecificationExecutor<Bill>`): `@Query("select b.flatId from Bill b where b.billingMonth = :m and b.kind = :kind and b.status = :status") List<UUID> liveFlatIds(LocalDate m, BillKind kind, BillStatus status)`; `@Query("select max(b.billingMonth) from Bill b") Optional<LocalDate> latestMonth()`; `boolean existsBy()`; `List<Bill> findByBillingMonthAndStatusAndKind(...)`; list page `@Query` with `(:month is null or b.billingMonth = :month) and (:wingId is null or b.wingId = :wingId) and (:flatId is null or b.flatId = :flatId) and (:status is null or b.status = :status) and (:pattern is null or lower(b.flatLabel) like :pattern or lower(b.billNumber) like :pattern)`; `@Query("select coalesce(sum(b.total), 0) from Bill b where <same filters> and b.status = :issued") BigDecimal liveTotal(..., BillStatus issued)`; `@EntityGraph(attributePaths = "lines") Optional<Bill> findWithLinesById(UUID)`. Enum values are always passed as parameters, never as string literals in JPQL.
- `BillLineRepository`: `boolean existsByChargeHeadId(UUID)`.

## 5. Backend components
### 5.1 Packages and classes
```
com.hsp.billing
 ├ controller  BillingSettingsController, ChargeHeadController, BillRunController, BillController, MyBillController
 ├ dto         records of section 3 (BillingSettingsView, BillingSettingsUpdate, RateInput, RateView, ChargeHeadCreate, ChargeHeadUpdate,
 │             ChargeHeadListItem, ChargeHeadDetails, NewRateRequest, HeadFlatInput, HeadFlatsUpdate, HeadFlatsView, HeadVersion,
 │             GenerateRequest, BillPreview (+ nested), BillRunListItem, BillRunDetails, BillPage, BillListItem, BillDetails (+ Letterhead),
 │             CancelBillRequest, CancelMonthRequest, CancelMonthResult, MyBillPage, MyBillItem)
 │             springdoc names schemas by the simple class name: every DTO and nested record gets a name used nowhere else in the
 │             backend (nested: PreviewHead, PreviewFlat, PreviewLine, SkippedFlat, RunProblem, BillLineView, MyBillFlat, Letterhead)
 ├ entity      section 4.5
 ├ repository  section 4.6
 ├ mapper      BillingMapper (static methods; money via BigDecimal as is; months via BillingCalendar)
 ├ store       BillingSocietyStore           ← direct SQL (ADR-007 list), the ONLY caller of hsp_rls.societies_with_auto_billing
 └ service
     BillingLock            acquire(): AdvisoryLock.tryLock("billing:" + SocietyContext.require()) else HspException(BILLING_BUSY); tryAcquire(): boolean (job)
     BillingCalendar        currentMonth(clock), toMonth(LocalDate), toDate(YearMonth), firstOpenMonth(), billedUpTo(), windows (BR-14)
     FinancialYear          of(LocalDate billDate) → "2026-27"; format(fy, n) → "2026-27/000123"   (pure, static)
     ChargeRules            rate checks of 3.3 (pure, static; returns List<FieldViolation>)
     ChargeCalculator       amount(method, rate, quantity) (pure, static; 5.3)
     BillingSettingsService get, save
     ChargeHeadService      list, get, create, update, activate, deactivate, delete, addRate, removeRate, flats, saveFlats
     BillingPlanner         plan(YearMonth month, LocalDate billDate) → Plan   (5.3; reads only)
     ChargeService          issue(BillRun run, IssueRequest request) → List<Bill>   (the generic engine, 5.4; propagation MANDATORY)
     BillCancellationPolicy interface: void check(Bill bill)  (Spring beans; F-004 has none; F-005 adds the payment check)
     BillRunService         preview(caller, month), generate(caller, month), generateSystem(month), list, get   (5.5)
     BillingAutoRun         runFor(LocalDate today) → Outcome   (one society, inside runAs; 5.6)
     BillingAutoRunJob      @Scheduled cron + start-up run; loops societies (5.6)   ← SocietyContext.runAs (ADR-007 list)
     BillCancelService      cancel(caller, id, request), cancelMonth(caller, request)
     BillQueryService       list (BillPage), get (BillDetails), letterhead via SocietyService
     MyBillsService         list, get (Specification over the caller's flats, D-5)
```
New in other modules: `com.hsp.flat.service.FlatBillingFacts` (5.2), `com.hsp.society.service.SocietyService.letterhead(UUID)` (returns `Letterhead(name, registrationNo, addressLine1, addressLine2, locality, city, stateCode, pinCode)` in `com.hsp.society.dto`), `com.hsp.common.text.SafeText.allowLineBreaks` (D-20).

### 5.2 `FlatBillingFacts` (`com.hsp.flat.service`, `@Service`, all methods `@Transactional(readOnly = true)`, join the caller's transaction)
```java
public record BillableFlat(UUID flatId, UUID wingId, String label, FlatUse use, BigDecimal area, Occupancy occupancy, List<String> ownerNames) {}
public record FlatRef(UUID flatId, UUID wingId, String label) {}
public record BillViewerLink(UUID flatId, String label, LinkRelation relation, LocalDate visibleFrom) {}  // relation OWNER or TENANT; visibleFrom null for OWNER

List<BillableFlat> billableFlats();           // flats.findAllWithWing() → links.findCurrentOfFlats(ids) → tenancies.findCurrentOf(ids)
                                              // → access.summaries(owner member ids, false); occupancy = LinkQueryService.occupancy(f.isOwnerLivesHere(),
                                              // hasOwner, hasTenancy); ownerNames: current OWNER links, primary first, then name (case-insensitive), then memberId
                                              // ordered by label (wing code, then number, both case-insensitive)
Map<UUID, FlatRef> refs(Collection<UUID> ids); // not-deleted flats only (the @SQLRestriction does it)
List<BillViewerLink> billViewerLinks(UUID memberId); // links.findCurrentOfMember(memberId) with relation OWNER or TENANT;
                                              // TENANT visibleFrom = link.movedInOn, else the tenancy's movedInOn (tenancies.findCurrentOf / link.getTenancy())
```
`ids` lists of 2,000 are fine as `IN` parameters. No new repository method is needed.

### 5.3 Money and planning (`ChargeCalculator`, `BillingPlanner`)
**ChargeCalculator.amount(method, rate, quantity)** (pure):
1. `FIXED_PER_FLAT`: `quantity` is `1.00`; result `rate`.
2. `PER_SQFT`: `rate.multiply(area)` (exact, scale 4) → `setScale(2, RoundingMode.HALF_UP)`.
3. `PER_UNIT`: `rate.multiply(BigDecimal.valueOf(units))` (exact, scale 2).
4. Never `double`, never `BigDecimal.valueOf(double)`, never `MathContext`. Return scale 2.

Examples (unit test `ChargeCalculatorTest`, parameterised): `850.00 × 2.75 = 2337.50` (AC-9.7); `2 × 500.00 = 1000.00`; `333.33 × 1.15 = 383.3295 → 383.33`; `0.50 × 0.01 = 0.0050 → 0.01` (half up); `0.40 × 0.01 = 0.0040 → 0.00` (left out, D-11); `9999.99 × 1000.00 = 9999990.00`; fixed `10,00,000.00`.

**BillingPlanner.plan(month M, billDate D)** (reads only; the caller holds the lock for generate):
1. `settings` (must exist with a first billing month, else `NOT_READY`), `heads = active heads ordered by displayOrder, lower(name), id`; empty → `NOT_READY (ACTIVE_HEAD)`.
2. For each head the rate valid in M: greatest `effectiveFrom ≤ M` among not-deleted rates (one query for all heads, choose in Java). No rate → the head adds nothing.
3. `flats = facts.billableFlats()`; `already = billRepository.liveFlatIds(M, MONTHLY, ISSUED)` (set); `selected = head → (flatId → units)` (one query).
4. For each flat in label order, skipping those in `already`:
   - for each head in order: applies? (`ALL_FLATS` yes; `RENTED_FLATS` `occupancy == RENTED`; `SELECTED_FLATS` `flatId ∈ selected[head]`). Rate for the flat: Fixed/Per sq.ft → `use == RESIDENTIAL ? residentialRate : commercialRate`, null → no line; Per unit → `unitRate`, quantity = units (null units → no line). Amount by `ChargeCalculator`; `0.00` → no line (D-11). Line numbers 1, 2, 3 … in head order (AC-5.9).
   - no line → `skipped(NOTHING_TO_CHARGE)` (AC-8.3).
   - total = sum of line amounts (no rounding of the total, BR-10); total > `9999999.99` → `problem(TOTAL_TOO_LARGE, label)` (preview lists it; generate fails the run, E-14).
   - draft: `BillDraft(flatId, wingId, label, use, area, billedTo = ownerNames, lines)`.
5. Result `Plan(month, billDate, dueDate = D + dueDays, drafts, skipped, problems, alreadyBilledCount, perHead totals, grandTotal)`.

### 5.4 Issuing and numbering (`ChargeService.issue`, `@Transactional(propagation = MANDATORY)`)
Input `IssueRequest(BillKind kind, LocalDate month, LocalDate billDate, LocalDate dueDate, String note, AreaBasis areaBasis, List<BillDraft> drafts)`; the caller holds `BillingLock` in the same transaction: `issue` first calls `billingLock.requireHeld()`, which throws `IllegalStateException` unless `TransactionSynchronizationManager.hasResource(BillingLock.class)`; `acquire()` binds that resource after the lock is granted and registers a `TransactionSynchronization` whose `afterCompletion` unbinds it.
1. `fy = FinancialYear.of(billDate)`: `billDate.getMonthValue() >= 4 ? y : y - 1` → `"%d-%02d".formatted(start, (start + 1) % 100)` (`2026-12-01 → 2026-27`, `2027-03-31 → 2026-27`, `2027-04-01 → 2027-28`, `2099-04-01 → 2099-00`).
2. `seq = sequences.findByFinancialYear(fy)` or a new `BillSequence(fy, 0)`; `first = seq.lastNumber + 1`; `n = drafts.size()`; `seq.lastNumber + n > 999999` → `BillingFailure(BILL_NUMBER_LIMIT)`.
3. Drafts are already in label order; bill `i` (0-based) gets `numberInYear = first + i`, `billNumber = FinancialYear.format(fy, first + i)` (`"%s/%06d"`).
4. `seq.lastNumber += n`; `sequences.saveAndFlush(seq)`.
5. Build `Bill`s with copies (label, use, area, area basis, billed-to, note, dates, run id) and `BillLine`s (`source CHARGE_HEAD`, head id, head name, method, rate, quantity, amount); `bills.saveAll(...)`; `bills.flush()`.
6. A `DataIntegrityViolationException` on `ux_bill_live_month`, `ux_bill_number` or `ux_bill_sequence_year` (impossible under the lock; second guard) → `BillingFailure(CONCURRENT_CHANGE)`.
Gapless proof: numbers inside a run are consecutive; the sequence row and the bills commit or roll back together; the lock serialises runs of one society; cancelled bills keep their numbers (BR-12, Q10).

### 5.5 `BillRunService`
- `preview(caller, M)` (`@Transactional(readOnly = true)`, no lock, no CallerCheck): window `firstBillingMonth ≤ M ≤ current + 1` else `BILL_MONTH_NOT_ALLOWED {earliest, latest}`; planner; map to `BillPreview`. Not ready → `BILLING_NOT_READY {missing}`.
- `generate(caller, M)` (not transactional itself):
  ```
  startedAt = clock.instant(); today = BusinessTime.today(clock)
  try {
    return tx.execute(s -> {
      lock.acquire();                                            // 409 BILLING_BUSY, no row
      callers.requireStillAllowed(caller, BILLING_MANAGE);       // 403, no row
      readiness → BILLING_NOT_READY (409, no row);  window firstBillingMonth ≤ M ≤ current → else BILL_MONTH_NOT_ALLOWED (400, no row)
      plan = planner.plan(M, today);  if plan.problems not empty → throw new BillingFailure(TOTAL_TOO_LARGE, firstProblem.label)
      run = runs.save(BillRun.done(M, MANUAL, caller.memberId(), startedAt, clock.instant(), counts, total))
      skips.saveAll(plan.skipped → BillRunSkip)
      chargeService.issue(run, IssueRequest(MONTHLY, M, today, plan.dueDate, settings.note, societies.areaBasisOf(society), plan.drafts))
      audit BILL_RUN {month, trigger, status: DONE, billsMade, flatsSkipped, flatsAlreadyBilled, total}
      return details(run)
    })
  } catch (BillingFailure f) { UUID id = recordFailure(M, MANUAL, caller, startedAt, f); throw new HspException(BILL_RUN_FAILED, …).with("runId", id).with("failureCode", f.code()).with("flatLabel", f.flatLabel()); }
    catch (HspException | AccessDeniedException e) { throw e; }      // busy, not ready, month, forbidden: nothing recorded
    catch (RuntimeException e) { recordFailure(M, MANUAL, caller, startedAt, INTERNAL_ERROR); throw e; }   // 500
  ```
  `recordFailure` = new `TransactionTemplate` transaction (`REQUIRES_NEW` not needed: the first one is finished): insert `BillRun.failed(...)` + audit `BILL_RUN {status: FAILED, failureCode, flatLabel}`.
- `generateSystem(M)`: the same steps with `trigger SYSTEM`, no CallerCheck, `lock.tryAcquire()` false → return `BUSY` (no row); not ready → **FAILED row** with `NO_FIRST_BILLING_MONTH` / `NO_ACTIVE_HEAD`; problems → FAILED row; exceptions → FAILED row with `INTERNAL_ERROR`, logged with the society id and exception class only.

### 5.6 Automatic run (`BillingAutoRunJob`, `BillingAutoRun`, `BillingSocietyStore`)
```java
@Component @EnableScheduling            // always a bean; @Value("${hsp.billing.auto-run-enabled:true}") boolean enabled
class BillingAutoRunJob {
  @Scheduled(cron = "${hsp.billing.auto-run-cron:0 0 6 * * *}", zone = "Asia/Kolkata") void scheduled() { if (enabled) runOnce(); }
  @EventListener(ApplicationReadyEvent.class) void afterStart() { if (enabled) scheduler.schedule(this::runOnce, clock.instant().plus(Duration.ofMinutes(2))); }
  /** Returns the outcome per society (tests call it directly). */
  Map<UUID, Outcome> runOnce() {
    LocalDate today = BusinessTime.today(clock);
    for (UUID id : store.societiesWithAutoBilling()) {          // X-9, no transaction, no society bound
      try { out.put(id, SocietyContext.runAs(id, () -> autoRun.runFor(today))); }
      catch (RuntimeException e) { log.error("Automatic bill run failed for society {}: {}", id, e.getClass().getSimpleName()); out.put(id, Outcome.ERROR); }
    }
  }
}
```
`BillingAutoRun.runFor(today)` (outside a transaction; reads in its own read-only transaction): settings missing or `autoBilling` false → `OFF`; `firstBillingMonth > current month` or `today.getDayOfMonth() < billDay` → `NOT_DUE`; `runs.existsByBillingMonthAndStatus(current, DONE)` → `ALREADY_RUN` (AC-10.3); else `billRuns.generateSystem(current)` → `DONE` / `FAILED` / `BUSY`. Only the current month (AC-10.5). Bill date = today (AC-10.2). Settings: `hsp.billing.auto-run-enabled` (default true; **false** in `application-test.yml`), `hsp.billing.auto-run-cron` (default `0 0 6 * * *`). The `TaskScheduler` is Spring Boot's auto-configured one (present with `@EnableScheduling`).

`BillingSocietyStore.societiesWithAutoBilling()`: `jdbc.sql("select s from hsp_rls.societies_with_auto_billing() s").query(UUID.class).list()`.

### 5.7 Cancel (`BillCancelService`, `@Transactional`)
- one: `lock.acquire()` → `callers.requireStillAllowed(caller, BILLING_MANAGE)` → `bills.findById` (404) → `requireVersion` → not `ISSUED` → `BILL_ALREADY_CANCELLED` → every `BillCancellationPolicy.check(bill)` → `bill.cancel(reason.strip(), clock.instant(), caller.memberId())` → `saveAndFlush` → audit `BILL_CANCELLED {billNumber, month, flatLabel, reason, bulk: false}` → `BillDetails`.
- month: `confirmMonth.equals(month)` checked first (400) → lock → caller check → live `MONTHLY` bills of the month → policies for **all** first (any refusal = nothing cancelled) → cancel each, one audit row each (`bulk: true`) → `{month, cancelled}`. No live bill → `{month, cancelled: 0}`.

### 5.8 Audit (`AuditAction` additions; `target` in brackets)
`BILLING_SETTINGS_CHANGED` (billing_settings), `CHARGE_HEAD_CREATED`, `CHARGE_HEAD_CHANGED` (fields, from/to), `CHARGE_HEAD_ACTIVATED`, `CHARGE_HEAD_DEACTIVATED`, `CHARGE_HEAD_DELETED` (charge_head; detail has the name), `CHARGE_RATE_ADDED`, `CHARGE_RATE_REMOVED` (charge_head; detail effectiveFrom and rates), `CHARGE_HEAD_FLAT_ADDED`, `CHARGE_HEAD_FLAT_REMOVED`, `CHARGE_HEAD_FLAT_UNITS_CHANGED` (charge_head; detail flatLabel, units/from/to), `BILL_RUN` (bill_run; month, trigger, status, counts, total, failureCode), `BILL_CANCELLED` (bill; number, month, flatLabel, reason, bulk). No mobile number, no names of residents in any detail (BR-17). Actor: person id, or `system` for the job (AC-10.1).

### 5.9 Slice 0 changes (exact)
**US-1 (T-1)**
- `package.json`: `"test": "pnpm -r --workspace-concurrency=1 --if-present test"`.
- `mobile/jest.config.js`: add `testTimeout: 15000` with the comment `// B-035: the default 5 s is too short on a small computer with coverage on`.
- `docs/FEATURE_REGISTRY.md` "Database tables": `| login_session.seal, refresh_token.seal | Keyed MAC (HSP_AUTH_HASH_KEY) of the session identity (and, from V14, expires_at and last_used_at; NULL once ended) and of token hash + session; a row written or changed by SQL is refused at the next request or renewal. Only SessionService computes them | V13, V14 | F-024, F-004 |`; "Backend": `| HmacHasher | com.hsp.auth.service | HMAC-SHA256 with HSP_AUTH_HASH_KEY: hashed addresses and numbers, renewal-token MACs, session seals; constantTimeEquals; addressKey (IPv6 /64). Reuse for any keyed hash; never a plain SHA-256 for secrets | F-002, F-024 |`.
- `README.md` "CI" paragraph replaced by: "GitHub Actions (`.github/workflows/ci.yml`) runs on every push and on pull requests to `housing_society_1`. Three jobs run in parallel: **backend** (secret scan, dependency scan, `./mvnw verify`, contract-drift check), **frontend** (format, lint, typecheck, unit tests, `next build`, `expo export` for Android and iOS) and **e2e** (PostgreSQL and Mailpit from `compose.yaml`, the backend jar as `hsp_app`, the production web build, then the Playwright browser tests in Chrome; traces and screenshots are kept when a test fails). Each step is named, so a red run shows which part failed. To make the checks block merging, enable branch protection on `housing_society_1` with the three jobs as required checks (a repository owner action)." "Prerequisites" table: new first row `| Git | 2.40 or later | \`git --version\` |`. New section "Release notes" (after "Database migrations"): "**F-004 (V14):** every user logs in once again after this update: the session seal now also covers the end date and the last use of a session (B-032). Nothing else is needed."
- `web/README.md`: `# 5. the tests (about 6 to 8 minutes on a small local computer: one test waits for the 60 seconds between two codes)`.

**US-2 (T-2)** `SpreadsheetReader`:
- Constants `MAX_PARTS = 40`, `MAX_PART_BYTES = 6 * 1024 * 1024`, `MAX_TOTAL_BYTES = 8 * 1024 * 1024`; the static block uses `MAX_PART_BYTES` for `ZipSecureFile.setMaxEntrySize` and `IOUtils.setByteArrayMaxOverride` (was 20 MB).
- New private `static void checkZipLimits(byte[] data)`, called right after the magic-byte check and before `new XSSFWorkbook(...)`: `new ZipArchiveInputStream(new ByteArrayInputStream(data), "UTF-8", true, true)`; for each entry `parts++` (> 40 → refuse), read the entry with an 8 KiB buffer counting bytes (> 6 MiB → refuse; running total > 8 MiB → refuse), discard the bytes. An `IOException` or `ZipException` → `Reason.UNREADABLE`. Refusal = `new SpreadsheetException(Reason.UNPACKED_TOO_LARGE, "zip limits")`.
- `SpreadsheetException.Reason` gets `UNPACKED_TOO_LARGE`; the existing mapping to `IMPORT_FILE_INVALID` (400, property `reason`) covers it; the front-end shows the existing text of `IMPORT_FILE_INVALID` (no new key).
- `commons-compress` is already on the classpath through `poi-ooxml`; add it as a direct dependency in `pom.xml` **without a version** only if `mvn dependency:analyze` reports it as "used undeclared" (do not pin a second version).
- The class Javadoc lists the limits and "measured: largest valid file 5.12 MB per part, 6.16 MB total (design D-8)".
- Rate limit decision (AC-2.5): add to B-004 in `PROJECT_PLAN.md` backlog: "F-004 D-8 (2026-12-18): rate limit of `/flat-imports/preview`, `/flat-imports`, `/flat-imports/error-file` per admin and per society, with the other application rate limits, before the first deployment" (the Manager confirms at sign-off).

**US-3 (T-3)**
- `V14` (4.2).
- `AccessDirectory.recordLogin(UUID memberId)` (drop the `Instant` parameter): `select hsp_rls.record_login(:id)`; `LoginCodeService` call updated.
- `SessionStore`: `insert(...)` unchanged signature (seal computed by the caller); `touch(UUID id, Instant now, String seal)` → `update login_session set last_used_at = :now, seal = :seal where id = :id`; `end(...)` and `endAllOfPerson(...)` also `set seal = null`.
- `SessionService`: `Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS)` in `create` and `renewInTransaction`; `sessionSeal(id, person, member, society, client, expiresAt, lastUsedAt)` = `hasher.hash("session2|" + id + "|" + person + "|" + member + "|" + society + "|" + client + "|" + micros(expiresAt) + "|" + micros(lastUsedAt))` with `micros(t) = ChronoUnit.MICROS.between(Instant.EPOCH, t)`; `sealsHold` uses the v2 seal with the row's `expiresAt`, `lastUsedAt`, requires `endedAt == null`; renewal `touch(s.id(), now, sessionSeal(..., s.expiresAt(), now))`. A new `public boolean sessionSealHolds(SessionStore.Session s)`.
- `SessionAuthenticator.authenticate`: after `findActive`, `.filter(sessionService::sessionSealHolds)` (constructor gets `SessionService`; no cycle: `SessionService` does not depend on the authenticator). A mismatch answers like an unknown session (401); the session is ended with `TAMPERED` at its next renewal.
- `DatabaseRoleCheck.PROBLEMS_SQL` new branch: `UNION ALL SELECT 'has persistent settings of its own (ALTER ROLE ... SET); as the table owner run "ALTER ROLE ' || current_user || ' RESET ALL" (and "ALTER ROLE ' || current_user || ' IN DATABASE ' || pg_catalog.current_database() || ' RESET ALL")' WHERE EXISTS (SELECT 1 FROM pg_catalog.pg_db_role_setting s WHERE s.setrole = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user) AND s.setdatabase IN (0, (SELECT oid FROM pg_catalog.pg_database WHERE datname = pg_catalog.current_database())))`. It runs before and after Flyway (the same SQL).
- ADR-006 and ADR-012 amendments (written by the architect in this stage; the developer checks the code matches).

## 6. Front-end (web + mobile)
### 6.1 Shared (`packages/shared`)
| File | Content |
|---|---|
| `api/billing.ts` | Types from `schema.d.ts` (`BillingSettingsView`, `ChargeHeadDetails`, `BillPreview`, `BillDetails`, …) and the calls of section 3, one function per endpoint: `getBillingSettings`, `saveBillingSettings`, `listChargeHeads`, `getChargeHead`, `createChargeHead`, `updateChargeHead`, `activateChargeHead`, `deactivateChargeHead`, `deleteChargeHead`, `addChargeRate`, `removeChargeRate`, `getHeadFlats`, `saveHeadFlats`, `previewBills`, `generateBills`, `listBillRuns`, `getBillRun`, `listBills`, `getBill`, `cancelBill`, `cancelMonth`, `listMyBills`, `getMyBill`. Constants `CHARGE_METHODS`, `APPLIES_TO`, `BILL_STATUSES`, `RUN_FAILURES`, `MAX_ACTIVE_HEADS = 30`, `RATE_LIMITS = { FIXED_PER_FLAT: ['0.01','1000000.00'], PER_SQFT: ['0.01','1000.00'], PER_UNIT: ['0.01','100000.00'] }` |
| `api/hooks/billing.ts` | TanStack hooks for each call; keys under `['billing', …]`; every billing write invalidates `['billing']`; `useBillPreview(client, month, enabled)` runs only on click (`enabled` false until "Preview"); `useGenerateBills` invalidates runs, bills, preview |
| `validation/billing.ts` | `monthSchema` (`/^\d{4}-(0[1-9]|1[0-2])$/`), `moneySchema(min, max)` (string, `/^\d{1,7}(\.\d{1,2})?$/`, compared as decimal text, never `Number` for the value), `billingSettingsSchema`, `chargeHeadSchema` (method-dependent `superRefine`: the rules of 3.3 with the same keys), `newRateSchema`, `headFlatsSchema`, `cancelBillSchema` (reason 5 to 200, `isSafeText`), `cancelMonthSchema(label)` (typed text equals `label` trimmed, ignoring case) |
| `format/month.ts` | `formatMonth('2026-12') → 'Dec 2026'` (uses `MONTHS` of `date.ts`), `currentMonthIst(now?)`, `addMonths('2026-12', 1) → '2027-01'`; exported from `format/index.ts` |
| `validation/text.ts` | `isSafeText(text, { allowLineBreaks })` (D-20); `test-fixtures/safe-text.json` gets cases with `\n`, `\r\n` (allowed only with the option) and U+2028 (refused) |
| `auth/menu.ts` | `{ labelKey: 'menu.billing', path: '/bills', permission: 'BILLS_VIEW' }` after `menu.wings`; `{ labelKey: 'menu.myBills', path: '/my-bills', permission: 'MY_BILLS', requiresFlat: true }` after `menu.myFlat` |
| `i18n/locales/{en,hi,mr}.json` | `menu.billing`, `menu.myBills`, a `billing` block (all screen texts of S-19 to S-26, `billing.failure.*`, `billing.method.*`, `billing.appliesTo.*`, `billing.status.*`, `billing.ownerNotRecorded`, `billing.rentedHint` = "HSP does not check the legal limit of non-occupancy charges (in Maharashtra 10 % of the service charges)." (Q8)), `errors.<12 new codes>`, `validation.<new keys>`. Hindi and Marathi drafted by the developer (Q16), same keys and placeholders (`translations.test.ts`) |
After the backend endpoints exist: `pnpm api:sync` (commit `openapi.json` and `schema.d.ts`).

### 6.2 Web (`web/`)
| Route (`src/app/(app)/…/page.tsx`) | Component (`src/components/billing/…`) | Screen | Guard |
|---|---|---|---|
| `bills` | `BillsListScreen` (`ListPage`: columns bill number, flat, billed to (`stackOnSmall`), month, total (right-aligned, `formatInr`), due date, status badge; filters month (`NativeSelect` of the last 24 months + next), wing, status, search; summary line "N bills · live total ₹…"; initial `flatId` from `?flatId=` shown as a removable chip; button "Cancel all bills of <month>" (`BILLING_MANAGE`, only when a month filter is set) → `ConfirmDialog` with reason and the typed month) | S-24 | `RequirePermission BILLS_VIEW` |
| `bills/[id]` | `BillScreen` (letterhead, `DetailsList` of the bill facts, `BillLinesTable`, total, note (line breaks kept, `whitespace-pre-line`), status; cancelled: reason, who, when; buttons Print (`window.print()`) and Cancel bill (`BILLING_MANAGE`, `ConfirmDialog` with reason) inside `data-print-hide`) | S-25 | `BILLS_VIEW` |
| `billing/runs` | `BillRunsScreen` (month picker: first billing month … next month; "Preview", "Generate" (disabled for next month); automatic billing line from settings; `ListPage` of runs: month, run by (name or "System"), started, result (Done / Failed + `billing.failure.<code>` + flat label), bills, skipped, total; row → run details) + `BillPreviewPanel` (summary, per-head totals, skipped, problems in red, per-flat table paged client-side 50 per page; "Generate N bills" → `ConfirmDialog` with the summary) | S-22, S-23 | `BILLING_MANAGE` |
| `billing/runs/[id]` | `BillRunScreen` (run details, skipped list, link "Bills of this month" → `/bills?month=`) | S-23 | `BILLS_VIEW` |
| `billing/heads` | `ChargeHeadsScreen` (`ListPage`: name, method, current rate(s), applies to, next rate (`from Jan 2027: ₹3.00`), status; filter active/inactive/all; action "Add head") | S-20 | `BILLING_MANAGE` |
| `billing/heads/new`, `billing/heads/[id]/edit` | `ChargeHeadFormScreen` (name, description, method, applies to (hint for Rented, Q8), display order, rate fields per method (create; edit only when the method changes); method select disabled with the hint "Used on bills" when `onBills`) | S-21 | `BILLING_MANAGE` |
| `billing/heads/[id]` | `ChargeHeadScreen` (facts, rate history table with "Remove" when `removable`, form "New rate from month", `SelectedFlatsSection` (when Selected flats: list with label and units, "Add flats" opens `FlatPicker`, units inputs for Per unit, Save), Activate / Deactivate / Delete with `ConfirmDialog`) | S-21 | `BILLING_MANAGE` |
| `billing/settings` | `BillingSettingsScreen` (fields of 5.1; first month disabled with hint when `billsExist`; `BILLING_NOT_READY` shows the missing items) | S-19 | `BILLING_MANAGE` |
| `my-bills`, `my-bills/[id]` | `MyBillsScreen` (`ListPage`, flat filter only with 2+ flats), `BillScreen` with `mode="mine"` (no cancel button) | S-26, S-25 | `MY_BILLS` |
Shared web pieces: `BillingTabs` (Bills · Bill runs · Charge heads · Settings, the last three only with `BILLING_MANAGE`; shown on `bills`, `billing/*`), `BillStatusBadge`, `BillLinesTable` (columns head, basis text (`850.00 sq.ft × ₹2.75`, `2 × ₹500.00`, `fixed`), amount), `web/src/components/form/FlatPicker.tsx` (props `value: {flatId,label,units?}[]`, `onChange`, `withUnits: boolean`; uses `useFlats(client, {search, wingId})` and `useWings`; checkbox list, 50 per page; registry entry). Flat details: `web/src/components/structure/FlatScreen.tsx` gets a "Bills" link (`/bills?flatId=<id>`) shown with `BILLS_VIEW` (AC-12.5). Print (`web/src/app/globals.css`): `@media print { [data-print-hide], nav, header { display: none !important } } @page { size: A4; margin: 12mm }`; `AppShell` navigation elements get `data-print-hide`.

### 6.3 Mobile (`mobile/`)
| Route (`app/(app)/…`) | Component (`src/components/billing/…`) | Screen |
|---|---|---|
| `bills/index.tsx` | `BillsListScreen` (`ListScreen`, filters month and status (`ChoiceFilter`), search; rows: flat, month, number, total, status; summary line) | S-24 |
| `bills/[id].tsx` | `BillScreen` (`DetailsList` + lines list; no cancel, no print) | S-25 |
| `my-bills/index.tsx`, `my-bills/[id].tsx` | `MyBillsScreen`, `BillScreen mode="mine"` | S-26, S-25 |
Guards: `RequirePermission` (`BILLS_VIEW`, `MY_BILLS`). Menu from the shared `MENU` (`menu.billing` path `/bills`, `menu.myBills`). Amount texts wrap (long head names wrap, DC-8).

## 7. Security design
### 7.1 Permissions (`Permission`, `RolePermissions`)
| Permission | Society Admin | Treasurer | Committee | Owner | Tenant | Family |
|---|---|---|---|---|---|---|
| `BILLING_MANAGE` | ✓ | ✓ | – | – | – | – |
| `BILLS_VIEW` | ✓ | ✓ | – | – | – | – |
| `MY_BILLS` | – | – | – | ✓ | ✓ | – |
A committee member or admin linked to a flat as Owner/Tenant also holds the `OWNER`/`TENANT` role (ADR-009) and so `MY_BILLS` (section 4a row 5).

### 7.2 Endpoint access and scoping
| Endpoint / data | Who | Scoping |
|---|---|---|
| Settings, heads, rates, selected flats, preview, generate, cancel | `BILLING_MANAGE` + `CallerCheck` after the lock on every write | Society of the token (tenant filter) + RLS |
| Bills list and details, runs | `BILLS_VIEW` | Society + RLS; other society's id = 404 |
| My bills | `MY_BILLS` | Society + RLS + `MyBillsService` Specification: `flatId ∈ ownerFlats OR (flatId = t AND billDate ≥ visibleFrom(t))` for each current tenant link; anything else 404 (AC-13.4) |
| Automatic run | System | X-9 lists ids only; work per society bound by `runAs` (AC-14.3) |
| Selected flats | `BILLING_MANAGE` | Flat ids checked through `FlatBillingFacts.refs` (own society, not deleted) and by the composite FK `(flat_id, society_id)` |

### 7.3 Guard rails (ADR-007 amendment)
| List / rule | Change |
|---|---|
| `GuardRails.DIRECT_SQL_ALLOWED` | + `com.hsp.billing.store.BillingSocietyStore` |
| `GuardRails` narrow paths (`NARROW_PATHS_ONLY_FROM_THEIR_CALLERS`) | + `com.hsp.billing.store.BillingSocietyStore.societiesWithAutoBilling` → `Set.of("com.hsp.billing.service.BillingAutoRunJob")` |
| `GuardRails.SOCIETY_CONTEXT_ALLOWED` | + `"com.hsp.billing.service.BillingAutoRunJob", Set.of("runAs")` |
| `SqlNameRules.ONLY_IN` | + `Map.entry("societies_with_auto_billing", "BillingSocietyStore.java")`; `record_login` and `mobiles_in_use` stay in `AccessDirectory.java` |
| `PlatformTablesRlsIT.narrowFunctionsAreOwnerOwnedSecurityDefinerWithAFixedSearchPath` | `narrow` list + `"societies_with_auto_billing"` (11 functions) |
| Query texts | No new function name (`sum`, `coalesce`, `lower`, `max` are listed). `Specification` in `MyBillsService` names no platform entity (K17 rule passes) |
| Entity manager | No new entry |

### 7.4 Sensitive data
Bills hold names of owners (billed-to), labels and amounts; no mobile number, no e-mail. Audit details hold no resident names (labels, numbers, amounts only). Logs of the job hold society id and exception class only. `BILL_RUN_FAILED` reveals only a flat label of the caller's own society.

## 8. Jobs / notifications / integrations
- `BillingAutoRunJob` (5.6): daily 06:00 IST and 2 minutes after start; off in tests.
- No notifications (Q17; F-010 adds "new bill" and "automatic run failed").
- No new integration.

## 9. Task breakdown for the developer
Order is binding: slice 0 first (T-1 to T-3), then A (T-4 to T-10), B (T-11 to T-16), C (T-17 to T-21), End (T-22). Commit per task: `F-004: dev — T-<n> <what>`; push after each task. Windows: `.\mvnw.cmd` wherever `./mvnw` is written. Every new English text gets its Hindi and Marathi text in the same commit. **IT** = integration test (`*IT`, `AbstractIntegrationTest`); single class run: `.\mvnw.cmd -B verify -Dit.test=<Class> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`.

| Task | What (files) | Tests to add / change | Done when | Closes | Est. |
|---|---|---|---|---|---|
| **T-1** US-1 (B-035, B-033, B-034) | First: full `.\mvnw.cmd -B verify` at the branch base, numbers (unit, IT, skipped, time) into `03-dev-notes.md`. Then 5.9 US-1 files: `package.json`, `mobile/jest.config.js`, `FEATURE_REGISTRY.md`, `README.md`, `web/README.md` | – | `pnpm test` from the root 3× in a row green, times recorded; CI `frontend` green, duration recorded | AC-1.1 to 1.5 | 0.5 |
| **T-2** US-2 (B-020) | `SpreadsheetReader` (5.9), `SpreadsheetException.Reason.UNPACKED_TOO_LARGE`; B-004 line in `PROJECT_PLAN.md` | `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest`: remove `@EnabledIfSystemProperty`, rename the method to `refusedBeforeTheWorkbookIsOpened`, assert `SpreadsheetException` with `UNPACKED_TOO_LARGE`. New `SpreadsheetLimitsTest` (unit): 41 tiny parts → refused; one part 6 MiB + 1 byte → refused; parts of 5 MiB + 4 MiB (total > 8 MiB) → refused; entry with data descriptor and a header size of 0 but 7 MiB content → refused (real bytes counted); largest valid file with every cell at maximum length (2,000 flats, 5,000 residents, names 100 chars, e-mail 252 chars) → read without error. `SecurityImportExportIT` + `zipBombIsAnswered400AndTheApiStaysUp` (POST preview → 400 `IMPORT_FILE_INVALID` `reason UNPACKED_TOO_LARGE`, then `/actuator/health` UP). Heap of the largest valid file and of a file at the limits measured (like `FlatImportTimingIT`) and written into the dev notes | All listed tests green; `FlatImportTimingIT`, `FlatImportIT`, `ImportExportTesterIT` green unchanged | AC-2.1 to 2.5 | 0.75 |
| **T-3** US-3 (B-026, B-027, B-029, B-032) | `V14` (4.2), `AccessDirectory`, `LoginCodeService`, `SessionStore`, `SessionService`, `SessionAuthenticator`, `DatabaseRoleCheck` (5.9); `HealthAndFlywayIT` + `"14"`; README "Release notes" | `RlsSecurityTesterIT`: `knownGap_sec3_…` → `sec3_recordLoginTakesNoTimeAndChangesOnlyActiveOrInvitedMembers` (the 2-argument call fails with SQLSTATE 42883; 1-argument call on a DEACTIVATED member returns 0 and `last_login_at` unchanged; on ACTIVE returns 1 with `last_login_at` within 5 s of the database `now()`); `knownGap_sec4_…` → `sec4_mobilesInUseRefusesMoreThan1000Numbers` (1001 → SQLSTATE 22023; 1000 → works); `knownGap_sec6_…` → `sec6_aStartIsRefusedWhileTheAppRoleHasOwnSettings` (`alter role … set application_name`, then `new DatabaseRoleCheck().afterMigration(appDataSource)` throws `IllegalStateException` whose message contains "persistent settings" and "RESET ALL" and not the password; same with `IN DATABASE`; `finally` owner `reset all` both forms); `knownGap_sec5_` unchanged (AC-3.6). `NarrowPathsEdgeCasesIT`: record_login calls with one argument; the 20,000-number line moves out (now refused, covered by sec4). New `SessionSealCoverageIT`: for each of `expires_at + 1 day`, `last_used_at − 1 minute`, (ended session) `ended_at = null` changed by `OwnerJdbc` → `GET /api/v1/me` with the access token 401 and `POST /auth/refresh` refused, the session row ends with `TAMPERED` after the renewal; an untouched session works and renews twice (seal rewritten by `touch`); a row with `seal = NULL` (as after V14) → 401 and refused. `SessionAuthenticationIT`, `RefreshAndLogoutIT`, `LoginCodeIT` green | Full backend suite green; Playwright 72/72 twice on a new database as `hsp_app` | AC-3.1 to 3.6 | 1.25 |
| **T-4** Schema and shared backend lists | `V15__billing.sql` (4.3); `RlsInventoryIT.EXPECTED` 9 lines; `HealthAndFlywayIT` + `"15"`; `PlatformTablesRlsIT` narrow list; `GuardRails` and `SqlNameRules` (7.3); `ErrorCode` + 12 codes; `messages*.properties` (titles, details, new `validation.*`) en/hi/mr; `ConstraintErrors` → **switch `Map.of` to `Map.ofEntries`** (more than 10 entries) and add `ux_charge_head_name` (DUPLICATE_VALUE, `name`), `ux_charge_rate_month` (DUPLICATE_VALUE, `effectiveFrom`), `ux_charge_head_flat` (CONCURRENT_MODIFICATION), `ux_billing_settings_society` (CONCURRENT_MODIFICATION), `ux_bill_live_month`, `ux_bill_number`, `ux_bill_sequence_year` (BILLING_BUSY); `Permission` + 3, `RolePermissions` (7.1); `AuditAction` + 13; `@SafeText.allowLineBreaks` + `TextRules`/validator + shared `isSafeText` option + fixture | `RlsInventoryIT`, `HealthAndFlywayIT`, `PlatformTablesRlsIT`, `GuardRailRulesTest`, `SqlNameRulesTest`, `I18nTranslationsTest`, `SafeTextValidatorTest` (+ line-break cases), shared `text.test.ts`; `ConstraintErrorsIT` unchanged green; `RolePermissionsTest` (if present) updated | All green | AC-14.1 (schema part), 14.5 (actions), 14.7 (permissions exist) | 1.0 |
| **T-5** Entities and repositories | `com.hsp.billing.entity` and `repository` (4.5, 4.6); `BillingLock`, `BillingCalendar`, `FinancialYear` | `FinancialYearTest` (unit: 4 cases of 5.4 step 1, `format` padding, 999999); `BillingCalendarTest` (unit: windows, `firstOpenMonth` 3 cases of D-10 with a fixed clock); `BillingEntitiesIT` (save and read every entity as `hsp_app`, `billedTo` array round-trip, `Bill` with lines by `findWithLinesById`) | Green; `ArchitectureRulesTest` and `GuardRail*Test` green | – (base of A, B, C) | 0.75 |
| **T-6** `FlatBillingFacts` | `com.hsp.flat.service.FlatBillingFacts` (5.2); `SocietyService.letterhead` + `Letterhead` | `FlatBillingFactsIT`: occupancy of an owner-occupied, a rented and a vacant flat equals the flat list's; owners primary first; a deleted flat absent from `billableFlats` and `refs`; tenant `visibleFrom` = own link date, and the tenancy date when the link has none; ended link and family link not in `billViewerLinks` | Green | AC-7.3 (facts), 7.4 (facts), 13.1, 13.2 (facts) | 0.5 |
| **T-7** Billing settings | `BillingSettingsService`, `BillingSettingsController`, DTOs | `BillingSettingsIT`: defaults when never saved (AC-4.1, JSON `firstBillingMonth` null, `version` null); save + audit row with from/to (AC-4.2); field errors for bill day 0 and 29, due 61, month +13, note 501 chars, note with U+202E, each leaves the row unchanged (AC-4.3); note with line breaks kept; first month change after a bill exists → 409 `FIRST_MONTH_LOCKED`, bill day still changes (AC-4.4); auto On without month / without active head → 409 `BILLING_NOT_READY` `missing` (AC-4.5); stale version → 409 (AC-4.6); JSON month is `"2026-12"` | Green | AC-4.1 to 4.6 | 0.75 |
| **T-8** Charge heads, rates, selected flats | `ChargeRules`, `ChargeHeadService`, `ChargeHeadController`, DTOs | `ChargeRulesTest` (unit, every rule of 3.3); `ChargeHeadIT`: list in display order with current and next rate (AC-5.1); create, first rate from `firstOpenMonth`, audit (AC-5.2); duplicate name ignoring case, also against an inactive head → 409 `DUPLICATE_VALUE` field `name` (AC-5.3); no rate → `validation.rateRequired`; empty commercial rate allowed (AC-5.4); Per unit needs Selected flats and a unit rate (AC-5.5); deactivate/activate + audit (AC-5.6); delete unused → 204 + audit, delete used → 409 `CHARGE_HEAD_IN_USE` (AC-5.7; the "used" bill is inserted by the new test helper `src/test/java/com/hsp/billing/BillingTestData.insertBill(societyId, flatId, headId, month, number)` through `OwnerJdbc`, because generation comes with T-12); method change on a used head → 409 `CHARGE_METHOD_LOCKED`, name change allowed and old bill keeps its line name (AC-5.8); 31st active → 409 `ACTIVE_HEAD_LIMIT` on create and on activate (AC-5.10). `ChargeRateIT`: rate history and the valid rate per month (AC-6.1); rate for a billed month → 409 `RATE_MONTH_HAS_BILLS` with `billedUpTo`, `firstOpenMonth` (AC-6.2); remove a scheduled rate → earlier rate applies + audit (AC-6.3); remove the last rate → 409 `LAST_RATE`. `ChargeHeadFlatsIT`: add flats with units, list with count (AC-7.1); remove and change units + one audit row each with flat, old and new units (AC-7.2); deleted flat disappears from the list and stays untouched on save (AC-7.4); duplicate/unknown flat/units rules | Green | AC-5.1 to 5.8, 5.10, 6.1 to 6.3, 7.1, 7.2, 7.4 | 2.0 |
| **T-9** Shared front-end | 6.1: `api/billing.ts`, `api/hooks/billing.ts`, `validation/billing.ts`, `format/month.ts`, `menu.ts`, locales; `pnpm api:sync` | `billing.test.ts` (validation: every rule of 3.3 with the server's keys; money never through `Number`), `month.test.ts`, `menu.test.ts` (Billing for Admin/Treasurer web and mobile; My bills for Owner/Tenant with a flat, not without a flat, not for Family or Committee), `hooks/billing.test.tsx` (invalidation), `translations.test.ts` green | `pnpm --filter @hsp/shared test`, `typecheck`, `lint` green | AC-14.6 (texts), AC-4.7 (menu part), AC-13.5 | 0.75 |
| **T-10** Web set-up screens | 6.2: `BillingTabs`, `BillingSettingsScreen`, `ChargeHeadsScreen`, `ChargeHeadFormScreen`, `ChargeHeadScreen`, `SelectedFlatsSection`, `FlatPicker`, pages under `billing/settings`, `billing/heads/**` | Vitest + RTL: `BillingSettingsScreen.test.tsx` (defaults, field errors, `FIRST_MONTH_LOCKED` disabled month, `BILLING_NOT_READY` missing list, conflict shows current values), `ChargeHeadsScreen.test.tsx`, `ChargeHeadFormScreen.test.tsx` (method-dependent fields, Rented hint), `ChargeHeadScreen.test.tsx` (rate history, remove, new rate, activate/deactivate/delete messages), `FlatPicker.test.tsx` (search, wing filter, units); a Committee member gets "You do not have access" on each page | `pnpm --filter @hsp/web test`, `typecheck`, `lint`, `build` green | AC-4.7 (web), 5.1, 7.1 (web) | 1.75 |
| **T-11** Calculator, planner, preview | `ChargeCalculator`, `BillingPlanner`, `BillRunService.preview`, `BillRunController` preview endpoint, DTOs | `ChargeCalculatorTest` (5.3 table); `BillingPlannerTest` (unit with fakes: line order by display order (AC-5.9), Rented only (AC-7.3), selected and units, empty use rate → no line, all empty → skipped (AC-8.3), 0.00 line left out, total over cap → problem, owners order and empty, inactive head ignored (AC-5.6), scheduled rate used for a later month (AC-6.4)); `BillPreviewIT`: summary, skipped, per flat, nothing saved and `bill_sequence` unchanged (AC-8.1); a month with some live bills → only the others + `flatsAlreadyBilled` (AC-8.2); month next+2 and before the first month → 400 `BILL_MONTH_NOT_ALLOWED`; no head → 409 `BILLING_NOT_READY` | Green | AC-5.9, 6.4, 7.3, 8.1 to 8.3 | 1.25 |
| **T-12** Issue and generate | `ChargeService`, `BillCancellationPolicy`, `BillRunService.generate/generateSystem/list/get`, `BillRunController` | `BillRunIT`: generate current month → bills with numbers `2026-27/000001…` in label order, bill date today, due = +15, billed-to, lines with copies; run result and audit row (AC-9.1); change head name, rate, flat area and use, owners afterwards → the bill is unchanged (AC-9.2); generate again → "0 new bills", run DONE with `billsMade 0` (AC-9.3); future month and month before the first month → 400 (AC-9.4); `850.00 × 2.75` and `2 × 500.00` lines and total (AC-9.7); E-1 no owner → empty billed-to; E-17 due period 0. `BillRunFailureIT`: a flat over the cap → 422 `BILL_RUN_FAILED` with `flatLabel`, no bill, `bill_sequence` unchanged, FAILED run listed with the reason; fix and run again → numbers start at the next free number (AC-9.6, E-14). `BillRunConcurrencyIT` (10 rounds, two threads released by a `CountDownLatch`: two Treasurers; a Treasurer and `generateSystem`): each round one answer 201 and the other 201 with 0 bills or 409 `BILLING_BUSY`; afterwards per flat and month at most one ISSUED bill, and `number_in_year` of the year is exactly `1..N` without gap or repeat (AC-9.5, BR-12); FY boundary with `MutableClock`: 31-Mar-2027 run → `2026-27/…`, 01-Apr-2027 run → `2027-28/000001` (E-11) | Green | AC-9.1 to 9.7, BR-12, E-1, E-11, E-14, E-17 | 1.5 |
| **T-13** Automatic run | `BillingSocietyStore`, `BillingAutoRun`, `BillingAutoRunJob`, settings in `application.yml` / `application-test.yml` | `BillingAutoRunJobIT` (calls `runOnce()` with `MutableClock`): On + day ≥ bill day → current month generated, run `SYSTEM`, audit actor `system` (AC-10.1); clock 3 days after the bill day with no run → generated with that date (AC-10.2); Treasurer ran first → `ALREADY_RUN`, no new bill (AC-10.3); Off → nothing (AC-10.4); earlier months without bills stay empty (AC-10.5); two societies, the first without an active head → its FAILED run with `NO_ACTIVE_HEAD` listed, the second generated; next call tries again (AC-10.6); the job runs with no society bound between societies (`SocietyContext.current()` null after each) and `BillingSocietyStore` returns ids only (AC-14.3); a FAILED-only month is retried | Green | AC-10.1 to 10.6, AC-14.3 | 1.0 |
| **T-14** Cancel | `BillCancelService`, `BillController` cancel endpoints | `BillCancelIT`: cancel with reason → Cancelled, keeps number, reason/who/when, audit (AC-11.1); generate again → new bill, new number, current rates and owners (AC-11.2); cancel month with `confirmMonth` → all live bills cancelled, one audit row each; `confirmMonth` different → 400 (AC-11.3); cancel a cancelled bill → 409 `BILL_ALREADY_CANCELLED`; no endpoint changes a bill (AC-11.4); a test `BillCancellationPolicy` bean (in `src/test`, `@TestConfiguration`) that throws `BILL_HAS_PAYMENT` → 409 and nothing cancelled, also for the month action (AC-11.5) | Green | AC-11.1 to 11.5 | 0.5 |
| **T-15** Web runs and preview | 6.2: `BillRunsScreen`, `BillPreviewPanel`, `BillRunScreen`, `BillLinesTable`, pages `billing/runs/**` | `BillRunsScreen.test.tsx` (month window, preview summary, skipped, problems, generate confirm, `BILLING_BUSY` and `BILL_RUN_FAILED` messages, runs list with System and Failed reason) | web checks green | AC-8.1 (web), 9.1 (web), 12.4 (web) | 1.25 |
| **T-16** Performance | `BillingTimingIT`: test data as owner through `OwnerJdbc` (one wing, 2,000 flats, 2,000 owners with person, member, link, 400 tenancies) in set-up; 5 active heads through the API (fixed, per sq.ft, rented only, selected 300 flats per unit, commercial only); preview < 30 s; generate < 60 s; bills 2,000 minus skipped; times printed | Green on the CI machine (times in dev notes and in the CI log) | AC-8.4, 9.8 | 0.5 |
| **T-17** Bills query and My bills | `BillQueryService`, `MyBillsService`, `BillController` (GET), `MyBillController`, `BillRunController` (GET), DTOs | `BillsQueryIT`: list fields, 20 per page, newest month first, filters month, wing, status, `flatId`, search by label and by number, `liveTotal` excludes cancelled (AC-12.1); details with letterhead, area and basis, lines, note as on the bill date (settings note changed later), cancelled facts (AC-12.2); runs list fields (AC-12.4); every money field is a JSON string with 2 decimals (AC-14.4). `MyBillsIT`: owner of two flats sees both, flat filter, newest first (AC-13.1); tenant sees only bills dated on or after his move-in (AC-13.2); details equal to AC-12.2 (AC-13.3); other flat, ended link, before tenancy → 404 (AC-13.4); Family-only and a person without link → 403 (R-1); cancelled bill shown with status Cancelled (AC-13.6); E-4 flat sold: new owner sees, old owner 404; E-15 owner of one and tenant of another | Green | AC-12.1, 12.2, 12.4, 13.1 to 13.4, 13.6, 14.4 | 1.25 |
| **T-18** Web bills screens | 6.2: `BillsListScreen`, `BillScreen`, `MyBillsScreen`, `BillStatusBadge`, cancel dialogs, print CSS, `FlatScreen` "Bills" link, pages `bills/**`, `my-bills/**` | `BillsListScreen.test.tsx` (columns, filters, summary, flat chip, cancel-month dialog needs the typed month), `BillScreen.test.tsx` (all facts, cancelled facts, print button, cancel only with `BILLING_MANAGE`), `MyBillsScreen.test.tsx` (flat filter only with 2+ flats), `FlatScreen.test.tsx` + Bills link | web checks green | AC-11.3 (web), 12.1 to 12.3, 12.5, 13.1 to 13.3, 13.6 (web) | 1.5 |
| **T-19** Mobile screens | 6.3 | jest-expo + RNTL: `BillsListScreen.test.tsx`, `BillScreen.test.tsx`, `MyBillsScreen.test.tsx` (same facts as the web tests, cancelled not in totals, long head names wrap), menu shows Billing / My bills per role | `pnpm --filter @hsp/mobile test`, `typecheck`, `export` green | AC-12.1, 12.2, 13.1 to 13.6 (mobile) | 1.5 |
| **T-20** Permission matrix and RLS | `BillingPermissionMatrixIT extends AbstractPermissionMatrixIT` with every endpoint of section 3 (25 actions) and its permission; `BillingRlsIT` | Matrix: six roles, unions, 401 without login, invited admin (AC-4.7, AC-14.7). `BillingRlsIT`: society A's user asks for B's bill, run, head, rate and my-bill ids → 404 (AC-14.2, E-16); as `hsp_app` bound to A (`SocietyContext.runAs(A, () -> tx.execute(...))` with `appJdbc`) `select count(*)` of B's rows in each of the 9 tables = 0; unbound = 0; insert with B's `society_id` while bound to A → SQLSTATE 42501; a second ISSUED bill for the same flat and month by direct SQL as owner → `ux_bill_live_month` | Green | AC-4.7, 14.1, 14.2, 14.7 | 0.5 |
| **T-21** Browser tests | `web/e2e/seed-billing.sql` (10.4), `global-setup.ts` runs it after `seed-qa-people.sql`; `reset.sql` + billing tables (10.4); `billing.spec.ts`, `my-bills.spec.ts`; screenshots `SCREENSHOTS_F004` → `docs/features/F-004-maintenance-billing/screenshots/` | Specs of 10.4 | `pnpm --filter @hsp/web e2e` green twice on a new database with the backend as `hsp_app`; CI `e2e` green | AC-12.3, all web flows | 1.0 |
| **T-22** End | `FEATURE_REGISTRY.md` (billing engine, `FlatBillingFacts`, `FlatPicker`, `formatMonth`, `allowLineBreaks`, tables V15, X-9 function, `BillingSocietyStore`); `03-dev-notes.md` with every AC ✅/❌ and evidence; full backend suite ×2, front-end tests ×1 from the root, Playwright ×2 on new databases as `hsp_app`; durations vs the Phase 0 baseline (`mvn verify` 10:23 min locally, PE-2); CI green on the last commit (3 jobs) | – | Every AC has evidence | all | 1.0 |
| | | | | **Total** | **22.75** |

**Estimate per slice (honest):** slice 0 = 2.5 days (T-1 to T-3); A = 7.5 (T-4 to T-10); B = 6.0 (T-11 to T-16); C = 5.75 (T-17 to T-21); End = 1.0. **Total 22.75 developer days.** Tester about 3 days (two Playwright runs, concurrency and RLS probes, CI); security tester about 1.5 days (first money data).

### 9.1 Traps (read before T-3, T-4, T-12)
1. `ConstraintErrors.KNOWN` is `Map.of(...)`, which has no overload for more than 10 pairs: with 13 entries it does not compile. Switch to `Map.ofEntries(Map.entry(...), ...)`.
2. `PlatformTablesRlsIT` counts the functions of `hsp_rls`: V14 must **drop** the old `record_login(uuid, timestamptz)` (it does), and the list gets `societies_with_auto_billing`.
3. Seals: Postgres keeps microseconds; Java `Instant` may have nanoseconds. Truncate `now` to micros **before** storing and sealing, else every renewal fails.
4. `SessionAuthenticator` now refuses sessions with a NULL seal: all test helpers that insert sessions directly (search `insert into login_session` under `src/test`) must compute a v2 seal through `SessionService` or log in through `AuthApi`.
5. `AdvisoryLock.tryLock` needs a running transaction: call `BillingLock.acquire()` as the first statement inside `tx.execute` / `@Transactional`.
6. The automatic run must not run inside a transaction when it calls `SocietyContext.runAs` (ADR-012 rule 2); the job class has no `@Transactional`.
7. Never compute money with `double`; `BigDecimal.valueOf(int)` for units is fine; `new BigDecimal("2.75")` in tests.
8. `YearMonth` only in DTOs (D-9); entities keep `LocalDate` day 1. Query parameter `month` needs `@DateTimeFormat(pattern = "yyyy-MM")`.
9. `billed_to` is a `varchar(100)[]`: map like `Member.roles` (`@JdbcTypeCode(SqlTypes.ARRAY)`), as a `List<String>` (order matters).
10. A FAILED run row is written **after** the failed transaction, in a new one; do not write it inside the transaction that rolls back.
11. Tests that use `MutableClock` across the 1st of April and IST midnight: use `ZoneId.of("Asia/Kolkata")`-based dates (F-003/BUG-13).
12. `BillingAutoRunJob` is always a bean; the property `hsp.billing.auto-run-enabled` (false in `application-test.yml`) only stops `scheduled()` and `afterStart()` from doing anything. Tests autowire the job and call `runOnce()` directly.

## 10. Test strategy (for the tester)
### 10.1 Rules
- The backend runs as `hsp_app` everywhere (Testcontainers, Playwright). A test that proves isolation never asserts a read made through `OwnerJdbc`.
- A test that fails once is a defect even if it passes alone (Phase 0 rule). Concurrency tests run 10 rounds per execution.
- `knownGap_sec5_` stays a known gap (AC-3.6); every other `knownGap_` of `RlsSecurityTesterIT` is turned round by T-3.

### 10.2 AC → task → test (all 82 ACs)
| AC | Task | Test(s) |
|---|---|---|
| 1.1 | T-1 | root `pnpm test` ×3 (tester re-runs ×3) |
| 1.2 | T-1 | CI `frontend` job green, duration in dev notes |
| 1.3 | T-1 | review of `FEATURE_REGISTRY.md` rows |
| 1.4 | T-1 | review of `README.md` "CI", "Prerequisites" |
| 1.5 | T-1 | review of `web/README.md` |
| 2.1 | T-2 | `SpreadsheetLimitsTest`, `SecurityImportExportIT.zipBombIsAnswered400AndTheApiStaysUp` |
| 2.2 | T-2 | `SpreadsheetLimitsTest` (largest valid, max lengths), `FlatImportTimingIT` |
| 2.3 | T-2 | `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest` in the normal build |
| 2.4 | T-2 | review: checks only in `SpreadsheetReader.read` (every caller passes through) |
| 2.5 | T-2 | this design D-8 + B-004 line |
| 3.1 | T-3 | `RlsSecurityTesterIT.sec3_recordLoginTakesNoTimeAndChangesOnlyActiveOrInvitedMembers`, `NarrowPathsEdgeCasesIT`, `LoginCodeIT` |
| 3.2 | T-3 | `RlsSecurityTesterIT.sec4_mobilesInUseRefusesMoreThan1000Numbers`; ADR-012 amendment |
| 3.3 | T-3 | `RlsSecurityTesterIT.sec6_aStartIsRefusedWhileTheAppRoleHasOwnSettings` |
| 3.4 | T-3 | `SessionSealCoverageIT` (5 tests); README release note |
| 3.5 | T-3 | V14 is new; full suite; Playwright ×2 as `hsp_app` |
| 3.6 | T-3 | `RlsSecurityTesterIT.knownGap_sec5_…` unchanged and green |
| 4.1 | T-7, T-10 | `BillingSettingsIT.defaults…`, `BillingSettingsScreen.test.tsx` |
| 4.2 | T-7 | `BillingSettingsIT.saveWritesAuditWithOldAndNew` |
| 4.3 | T-7, T-10 | `BillingSettingsIT.fieldErrors…` (6 cases), screen test |
| 4.4 | T-7 | `BillingSettingsIT.firstMonthLockedOnceBillsExist` |
| 4.5 | T-7 | `BillingSettingsIT.autoOnNeedsMonthAndActiveHead` |
| 4.6 | T-7 | `BillingSettingsIT.staleVersionIsRefused` |
| 4.7 | T-9, T-10, T-20 | `BillingPermissionMatrixIT`, `menu.test.ts`, screen tests "no access" |
| 5.1 | T-8, T-10 | `ChargeHeadIT.listInDisplayOrderWithRates`, `ChargeHeadsScreen.test.tsx` |
| 5.2 | T-8 | `ChargeHeadIT.createStartsAtFirstOpenMonth` |
| 5.3 | T-8 | `ChargeHeadIT.duplicateNameIgnoringCaseAlsoInactive` |
| 5.4 | T-8 | `ChargeRulesTest`, `ChargeHeadIT.atLeastOneRate` |
| 5.5 | T-8 | `ChargeRulesTest`, `ChargeHeadIT.perUnitNeedsSelectedFlats` |
| 5.6 | T-8, T-11 | `ChargeHeadIT.deactivateActivate`, `BillingPlannerTest.inactiveHeadIgnored` |
| 5.7 | T-8 | `ChargeHeadIT.deleteUnusedAndRefuseUsed` |
| 5.8 | T-8 | `ChargeHeadIT.methodLockedNameFree` |
| 5.9 | T-11 | `BillingPlannerTest.linesInDisplayOrder`, `BillRunIT` line numbers |
| 5.10 | T-8 | `ChargeHeadIT.thirtyActiveHeadsAtMost` |
| 6.1 | T-8 | `ChargeRateIT.historyAndRateOfAMonth` |
| 6.2 | T-8 | `ChargeRateIT.rateForABilledMonthIsRefused` |
| 6.3 | T-8 | `ChargeRateIT.removeScheduledRate` |
| 6.4 | T-11 | `BillingPlannerTest.scheduledRateUsedLater`, `BillPreviewIT.previewUsesScheduledRate` |
| 7.1 | T-8, T-10 | `ChargeHeadFlatsIT.addWithUnits`, `FlatPicker.test.tsx` |
| 7.2 | T-8 | `ChargeHeadFlatsIT.removeAndChangeUnitsAudited` |
| 7.3 | T-6, T-11 | `FlatBillingFactsIT`, `BillingPlannerTest.rentedOnly`, `BillRunIT.rentedOnlyLine` |
| 7.4 | T-6, T-8, T-11 | `ChargeHeadFlatsIT.deletedFlatDisappears`, `BillPreviewIT.deletedFlatNotBilled` |
| 8.1 | T-11, T-15 | `BillPreviewIT.summaryAndNothingSaved`, `BillRunsScreen.test.tsx` |
| 8.2 | T-11 | `BillPreviewIT.onlyFlatsWithoutLiveBill` |
| 8.3 | T-11 | `BillingPlannerTest.nothingToCharge`, `BillPreviewIT` |
| 8.4 | T-16 | `BillingTimingIT` (preview < 30 s) |
| 9.1 | T-12, T-15 | `BillRunIT.generateCurrentMonth` |
| 9.2 | T-12 | `BillRunIT.billKeepsItsBasis` |
| 9.3 | T-12 | `BillRunIT.secondRunBillsOnlyNewFlats` |
| 9.4 | T-12 | `BillRunIT.futureAndEarlyMonthsRefused` |
| 9.5 | T-12 | `BillRunConcurrencyIT` (2 scenarios × 10 rounds) |
| 9.6 | T-12 | `BillRunFailureIT` |
| 9.7 | T-11, T-12 | `ChargeCalculatorTest`, `BillRunIT.amounts` |
| 9.8 | T-16 | `BillingTimingIT` (generate < 60 s) |
| 10.1 | T-13 | `BillingAutoRunJobIT.generatesOnTheBillDayAsSystem` |
| 10.2 | T-13 | `BillingAutoRunJobIT.catchUpLaterInTheMonth` |
| 10.3 | T-13 | `BillingAutoRunJobIT.monthWithARunIsLeftAlone` |
| 10.4 | T-13 | `BillingAutoRunJobIT.offMakesNothing` |
| 10.5 | T-13 | `BillingAutoRunJobIT.onlyTheCurrentMonth` |
| 10.6 | T-13 | `BillingAutoRunJobIT.oneSocietyFailsTheOtherIsBilled` |
| 11.1 | T-14, T-18 | `BillCancelIT.cancelOne`, `BillScreen.test.tsx` |
| 11.2 | T-14 | `BillCancelIT.regenerateGivesNewNumber` |
| 11.3 | T-14, T-18 | `BillCancelIT.cancelMonth`, `BillsListScreen.test.tsx`, `billing.spec.ts` |
| 11.4 | T-14 | `BillCancelIT.cancelledCannotBeCancelledAgain` |
| 11.5 | T-14 | `BillCancelIT.policyRefusal` |
| 12.1 | T-17, T-18, T-19 | `BillsQueryIT.listFiltersSummary`, `BillsListScreen.test.tsx` (web, mobile) |
| 12.2 | T-17, T-18, T-19 | `BillsQueryIT.details`, `BillScreen.test.tsx` (web, mobile) |
| 12.3 | T-18, T-21 | `billing.spec.ts` "bill prints on one A4 page" |
| 12.4 | T-17, T-15 | `BillsQueryIT.runsList`, `BillRunsScreen.test.tsx` |
| 12.5 | T-18 | `FlatScreen.test.tsx`, `billing.spec.ts` |
| 13.1 | T-17, T-18, T-19 | `MyBillsIT.ownerSeesAllBillsOfHisFlats`, screen tests |
| 13.2 | T-17 | `MyBillsIT.tenantFromMoveIn` |
| 13.3 | T-17 | `MyBillsIT.detailsAsCommittee` |
| 13.4 | T-17 | `MyBillsIT.outOfScopeIsNotFound` (+ R-1 403 for Family-only) |
| 13.5 | T-9, T-19 | `menu.test.ts`, mobile menu test, `my-bills.spec.ts` |
| 13.6 | T-17, T-18, T-19 | `MyBillsIT.cancelledShown`, screen tests |
| 14.1 | T-4, T-20 | `RlsInventoryIT` |
| 14.2 | T-20 | `BillingRlsIT` |
| 14.3 | T-13 | `BillingAutoRunJobIT.noPlatformReadOfBillingData`, review of X-9 |
| 14.4 | T-17 | `BillsQueryIT.moneyIsAString` |
| 14.5 | T-7, T-8, T-12, T-14 | audit assertions in each IT (list in 5.8) |
| 14.6 | T-9 | `translations.test.ts`, `I18nTranslationsTest`, `loaded-texts.spec.ts` |
| 14.7 | T-20 | `BillingPermissionMatrixIT` |

### 10.3 Commands
```
cd backend; .\mvnw.cmd -B verify                                  # full suite (×2 at the end)
.\mvnw.cmd -B verify -Dit.test='Billing*IT,Bill*IT,Charge*IT,MyBillsIT,FlatBillingFactsIT,SessionSealCoverageIT,RlsSecurityTesterIT,RlsInventoryIT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false
pnpm format:check; pnpm lint; pnpm typecheck; pnpm test          # root, 3× for AC-1.1
pnpm --filter @hsp/web build; pnpm --filter @hsp/mobile export
# Playwright: new database each time (never "hsp"), backend as hsp_app (web/README "Browser tests")
docker exec hsp-postgres-1 psql -U hsp -d postgres -c "create database hsp_f004_e2e_1"
```

### 10.4 Browser tests (T-21)
`seed-billing.sql` (as owner `hsp`, invented people, mobiles `+9190000005xx`): wing `BL`; flats `BL-101` (850.00 sq.ft, Residential, owner Asha Rao `…0501`, primary), `BL-102` (900.00, Residential, owner `…0502`, tenant Vikram Shah `…0503` with tenancy and link moved in on the 1st of the current month), `BL-G01` (300.00, Commercial, no owner), `BL-103` (700.00, owner `…0502`, family member Meera `…0504`). Members with `roles_follow_links = true` and roles OWNER / TENANT / FAMILY_MEMBER. `reset.sql` adds (owner only): `DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence; DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;`.
- `billing.spec.ts` (admin): settings (first month = current month, bill day 1, due 15, note with two lines) → heads "Maintenance" per sq.ft 2.75 residential / 5.00 commercial, "Sinking fund" fixed 500.00 residential, "Parking (four-wheeler)" per unit 500.00 with `BL-101` × 2, "Non-occupancy charges" fixed 300.00 rented only → preview (4 flats to bill, `BL-101` total ₹3,837.50 = 2,337.50 + 500.00 + 1,000.00) → generate → bills list (4 bills, numbers `<fy>/000001…`, live total) → bill details of `BL-101` (lines as the wireframe, note with two lines) → **print**: `page.emulateMedia({ media: 'print' })`, no menu and no buttons visible, `page.pdf({ format: 'A4' })` has exactly one page (count `/Type /Page` objects) (AC-12.3) → cancel `BL-G01` with a reason → generate again → new number `…/000005` → "Cancel all bills of <month>" with the typed month → all cancelled, live total ₹0.00 → flat `BL-101` details "Bills" link → list filtered. Screenshots (1280 and 390 px): S-19 to S-26.
- `my-bills.spec.ts`: owner `…0502` sees `BL-102` and `BL-103` bills with a flat filter; tenant `…0503` sees the `BL-102` bill (dated today ≥ move-in) and not `BL-103`; a bill URL of `BL-101` gives "not found"; family member `…0504` has no "My bills" in the menu and gets "You do not have access" on `/my-bills`.
- `loaded-texts.spec.ts` (exists): add the billing pages to its page list (hi and mr texts are loaded, no raw keys).

### 10.5 Probes for the tester and the security tester
- Concurrency: run `BillRunConcurrencyIT` 3 times; additionally two browser tabs pressing Generate together (one gets "Billing is busy").
- RLS: as `hsp_app` (`docker exec -i hsp-postgres-1 psql -U hsp_app -d <db>`): unbound `select count(*) from bill` = 0; `select * from hsp_rls.societies_with_auto_billing()` gives ids only; `select hsp_rls.mobiles_in_use(<1001 numbers>)` refused; `alter role hsp_app set statement_timeout='1s'` then restart the backend → refused with the message, `alter role hsp_app reset all` as `hsp` → starts.
- B-032: after V14 every logged-in browser is sent to login once.

### 10.6 Manager sign-off checklist
1. 82/82 ACs ✅ with evidence in `03-dev-notes.md` and `04-test-report.md` (table 10.2).
2. Full backend suite green twice; `pnpm test` from the root green 3× (AC-1.1); Playwright green twice on new databases as `hsp_app`; CI green on the last commit (3 jobs).
3. `BillRunConcurrencyIT` and `BillingRlsIT` green; `RlsInventoryIT` has the 9 tables; `knownGap_sec3/4/6` turned round, `knownGap_sec5` unchanged.
4. `BillingTimingIT` times within 30 s / 60 s on CI.
5. No Critical/Major defect, no Critical/High security finding open (ADR-008).
6. Hindi and Marathi texts loaded for every new key; screenshots of S-19 to S-26 in the feature folder.
7. Registry updated (T-22); ADR-013 accepted; ADR-006, 007, 012 amendments present.
8. Product owner informed of the one forced re-login (B-032) before the pull request is merged; DC-8 added to B-007; B-004 line for the file-endpoint rate limit; R-1 to R-4 accepted.

## 11. Risks & decisions
### 11.1 ADRs
- **ADR-013 (new):** billing engine: generic bill and line model, per-society billing lock, gapless numbering per financial year, automatic run per society.
- **ADR-012 amended:** X-9 `societies_with_auto_billing`; B-027 cap and "Limits: the login path stays an oracle the database cannot close; application rate limits come with B-004"; B-029 start refusal.
- **ADR-006 amended:** session seal v2 (B-032), seal checked on every request.
- **ADR-007 amended:** list changes of 7.3.

### 11.2 Requirement refinements for the Manager (no product-owner question)
| ID | AC | Refinement | Reason |
|---|---|---|---|
| R-1 | AC-13.4 | A Family-only member (no `MY_BILLS`) gets **403** on `/my-bills` endpoints and "You do not have access" on the page; "not found" holds for every Owner/Tenant asking for a bill outside his scope | Section 4a says Family member "No", AC-13.5 hides the menu, and AC-4.7 uses 403 for the same situation; giving Family members the permission would show them the menu |
| R-2 | AC-6.2 | Message "Bills already exist up to <latest billed month>; choose <first month without bills> or later" | The refused month may itself have no bills when a later month has (D-10) |
| R-3 | BR-21 | Limits 40 parts, 6 MiB per part, 8 MiB in total (not about 30 / 3 MB / 8 MB) | Measured worst valid file 5.12 MB per part, 6.16 MB total; 3 MB would refuse valid files (AC-2.2) |
| R-4 | AC-11.3 | The month to type is the English short form `Dec 2026` in every language | Dates and months are shown in that one form everywhere (F-001 format rules) |

### 11.3 For the product owner (information, no answer needed)
- **B-032 forces every user to log in once** when V14 is deployed (README "Release notes"). Same kind as OBS-6 of F-024.

### 11.4 Risks
| Risk | Mitigation |
|---|---|
| 22.75 developer days is a large feature (carry-over + billing) | Slices give review points; slice 0 can be reviewed on its own after T-3 |
| A long run (up to 60 s) holds the billing lock; set-up edits get `BILLING_BUSY` meanwhile | Clear message; runs are rare; set-up edits are short |
| `bill_sequence` row is a hot row | Only touched under the society's billing lock; one update per run |
| The job and a manual run at the same moment | Lock + `ALREADY_RUN` check; covered by `BillRunConcurrencyIT` scenario 2 |
| A flat changed during a run | Snapshot semantics (D-4), documented; E-18 |
| Heap of large spreadsheets | Limits (D-8) + measured heap in the dev notes; rate limit with B-004 |

## 12. AC → design mapping
| ACs | Tasks | Endpoints / screens |
|---|---|---|
| 1.1 to 1.5 | T-1 | – (scripts, docs) |
| 2.1 to 2.5 | T-2 | `/flat-imports/preview`, `/flat-imports`, `/flat-imports/error-file` (existing) |
| 3.1 to 3.6 | T-3 | V14, `/auth/refresh`, every authenticated request |
| 4.1 to 4.7 | T-7, T-9, T-10, T-20 | `GET/PUT /billing-settings`; S-19 |
| 5.1 to 5.10 | T-8, T-10, T-11 | `/charge-heads/**`; S-20, S-21 |
| 6.1 to 6.4 | T-8, T-11 | `/charge-heads/{id}/rates/**`, preview; S-21 |
| 7.1 to 7.4 | T-6, T-8, T-10, T-11 | `/charge-heads/{id}/flats`; S-21 `FlatPicker` |
| 8.1 to 8.4 | T-11, T-15, T-16 | `GET /bill-runs/preview`; S-22, S-23 |
| 9.1 to 9.8 | T-12, T-15, T-16 | `POST /bill-runs`; S-22, S-23 |
| 10.1 to 10.6 | T-13 | `BillingAutoRunJob`, X-9 |
| 11.1 to 11.5 | T-14, T-18 | `POST /bills/{id}/cancel`, `POST /bills/cancel-month`; S-24, S-25 |
| 12.1 to 12.5 | T-15, T-17, T-18, T-19 | `GET /bills`, `GET /bills/{id}`, `GET /bill-runs`; S-22, S-24, S-25, S-13 link |
| 13.1 to 13.6 | T-9, T-17, T-18, T-19 | `GET /my-bills`, `GET /my-bills/{id}`; S-26, S-25 |
| 14.1 to 14.7 | T-4, T-9, T-13, T-17, T-20 | all |

## 13. What was verified before writing (2026-12-18)
- **Spike 1 (largest import file):** a scratch unit test built the template file with `ImportFiles.file` (2,000 flats, 5,000 residents) and streamed it with commons-compress: normal cells 0.75 MB (Flats) / 2.62 MB (Residents) / 3.38 MB total, 11 parts; every cell at its maximum length 1.03 MB / **5.12 MB** / **6.16 MB** total, 11 parts. `java.util.zip.ZipInputStream` **fails** on these files ("invalid entry size", data descriptors), so the scan must use commons-compress with `allowStoredEntriesWithDataDescriptor = true`. Spike deleted.
- **Spike 2 (migrations):** a scratch database `hsp_f004_arch_spike` on `postgres:16.16-alpine` with V1 to V13 (placeholder replaced), then the V14 and V15 of this design: both apply. As `hsp_app`: `mobiles_in_use` with 1,000 numbers works, 1,001 raises `22023`, `null` gives nothing; `record_login(uuid)` works, the old signature is gone; the 11 `hsp_rls` functions are owner-owned `SECURITY DEFINER` with the fixed `search_path`; `societies_with_auto_billing()` returns only the society with auto billing On while **no society is bound**; unbound `select count(*) from bill` = 0; bound to society A: a second live bill for the same flat and month → `ux_bill_live_month`; a repeated number → `ux_bill_number`; a wrong number text → `ck_bill_number`; after cancelling, a new live bill for the month is accepted; `DELETE` → permission denied. `hsp_app` **can** run `ALTER ROLE hsp_app SET …` and `ALTER ROLE hsp_app IN DATABASE … SET …`, and can read `pg_db_role_setting`; the B-029 query finds both. Role settings reset and database dropped afterwards.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-004 Maintenance billing, folder `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` done (22 tasks, migrations verified), ADR-013 written, status Design done |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none (information only: B-032 forces one re-login for every user when V14 is deployed) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-004-maintenance-billing/01-requirements.md` → `02-design.md` (all; sections 0, 3, 4, 5, 9 and 9.1 traps before coding) → `docs/decisions/ADR-013-billing-engine.md` and the 2026-12-18 amendments of ADR-006, ADR-007, ADR-012 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-18).
> 2. Work on branch `feature/F-004-maintenance-billing` (`git switch feature/F-004-maintenance-billing`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the F-004 status in `docs/PROJECT_PLAN.md` is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build T-1 to T-22 in order (slice 0 T-1 to T-3 first, then A, B, C, End), one commit per task (`F-004: dev — T-<n> <what>`), pushed → deliver `03-dev-notes.md` with every one of the 82 ACs ✅ with evidence, committed and pushed on the feature branch.
> 5. Focus on: copy V14 and V15 exactly (design 4.2, 4.3); the billing lock first in every billing write; numbers only through `ChargeService.issue`; seals truncated to microseconds; RLS lines for the 9 tables. Reuse: `AdvisoryLock`, `AuditLog`, `CallerCheck`, `LinkQueryService.occupancy` through the new `FlatBillingFacts`, `ListPage`/`ListScreen`, `DetailsList`, `ConfirmDialog`. Watch out: traps 1 to 12 of section 9.1; Hindi and Marathi texts in the same commit; Playwright twice on a new database with the backend as `hsp_app`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
