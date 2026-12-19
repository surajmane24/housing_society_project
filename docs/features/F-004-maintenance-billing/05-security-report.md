# F-004 Maintenance billing: Security report
**Author:** security-tester · **Date:** 2026-12-19 · **Build/commit:** `7eb261c` plus the new file `BillingSecurityTesterIT.java` · **Round:** 1

## Verdict: PASS
No Critical, High or Medium finding. Two Low findings and three observations go to the backlog (section 2). The nine new tables are isolated by row-level security as `hsp_app`, the narrow function returns ids only, every one of the 23 billing endpoints is role-checked and answers 401 without a token, other societies' and other flats' bills are 404, and session seal v2 refuses rows changed by SQL. Dependencies did not change in this feature (item 10 not applicable).

## 0. What I did
- Read `CLAUDE.md`, requirements, design sections 3, 4, 7, 9.1, 10.5, dev notes, test report and the last HANDOFF note. Branch `feature/F-004-maintenance-billing`, head `7eb261c`.
- Probed the real database as `hsp_app` (psql, database `hsp_f004_t1` left by the tester), read the code of all 23 endpoints, `MyBillsService`, `BillQueryService`, `BillingSocietyStore`, `BillingAutoRunJob`, `SessionService` and `SpreadsheetReader`, and wrote a new integration test class (8 tests, all green).
- Re-ran the existing security-relevant ITs (`SessionSealCoverageIT`, `BillingRlsIT`, `BillingPermissionMatrixIT`, `PlatformTablesRlsIT`, `RlsInventoryIT`, `MyBillsIT`, `RlsSecurityTesterIT`), result in section 3.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass** | See 1a to 1c |
| 2 | Authentication (seal v2, B-032) | **Pass** | See 1d. No change to login, OTP or tokens in this feature |
| 3 | Injection | **Pass** | JPQL and Specifications only; the one native text is `select s from hsp_rls.societies_with_auto_billing() s` (no input). `search` escapes `\`, `%`, `_` and is lower-cased; sort names come from a whitelist (`SORT_PATHS`, `@SortableFields`); proofs in `SEC-T7` |
| 4 | Input validation / mass assignment | **Pass** | DTO records, no entity on the API. Extra JSON fields (`societyId`, `id`, `status`, `total`, `version`, `createdBy`, `cancelledByMemberId`) change nothing (`SEC-T5`). Money, names, notes, reasons, months, paging: see 1e |
| 5 | Sensitive data, PII, secrets | **Pass** | Bills, lines, runs and audit rows hold no phone or e-mail (`SEC-T8`). Application log lines of a whole test run contain no phone number, token or `Authorization` (0 hits in 5,905 lines). Job log has society id and exception class only. No secrets in the diff |
| 6 | Payments | N/A | F-005. Only the hook `BillCancellationPolicy` (`BILL_HAS_PAYMENT`) exists; no payment flag is accepted from a client |
| 7 | File uploads | **Pass** | Spreadsheet limits (US-2) checked, see 1f. No new upload endpoint |
| 8 | Rate limiting and abuse | **Pass with note** | No new unauthenticated endpoint. Preview and generate are admin/treasurer only and serialised by the billing lock (`BILLING_BUSY`). `/flat-imports` rate limit stays open as B-004 (planned, line exists in `PROJECT_PLAN.md`) |
| 9 | Headers, CORS, token storage | **Pass** | No change. No `dangerouslySetInnerHTML` or `innerHTML` in `web/src`, `mobile/src`; web `localStorage` holds only a "has session" hint and the language; mobile tokens in SecureStore (`secureTokenStore.ts`) |
| 10 | Dependencies | N/A | `git diff origin/housing_society_1` shows no change in `pom.xml`, `pnpm-lock.yaml` or the package files (only the root `package.json` script line) |
| 11 | Audit trail | **Pass** | Settings, heads, rates, flats, runs (actor `system` for the job) and cancels write audit rows with actor and old/new values (dev IT evidence, AC-14.5); rows hold labels, numbers and amounts only |

### 1a. Row-level security of the 9 new tables (as `hsp_app`, psql, probe 10.5)
| Probe | Result |
|---|---|
| `hsp_app` is not superuser, `rolbypassrls = f`, no `rolconfig` | confirmed |
| Unbound `select count(*)` of `billing_settings`, `charge_head`, `charge_rate`, `charge_head_flat`, `bill_run`, `bill_run_skip`, `bill_sequence`, `bill`, `bill_line` | **0 rows each** (database holds 2 societies) |
| All 9 tables: RLS on, owner `hsp`, `hsp_app` is not the owner (so no bypass through ownership) | `relrowsecurity = t` (checked bill, bill_line, charge_head, bill_run; `RlsInventoryIT` checks all 9) |
| Grants: `hsp_app` has `SELECT, INSERT, UPDATE` only; `delete from bill` and `truncate bill` | `permission denied for table bill` both |
| Forged binding: `set_config('hsp.society_id', '<society>/aaaa...64', true)` then `select count(*) from bill` and an insert into `billing_settings` | binding ignored (`current_society()` = NULL), insert refused by the policy (`new row violates row-level security policy`) |
| `select hsp_rls.mac('x')` | `permission denied for function mac` (the binding key is not usable by the app role) |

### 1b. Narrow function `societies_with_auto_billing`
`SECURITY DEFINER`, owner `hsp`, `search_path = pg_catalog, pg_temp` (fixed), result type `SETOF uuid` (ids only, no other column possible), `EXECUTE` revoked from PUBLIC (`has_function_privilege('public', ...)` = f) and granted to the app role only. The only caller is `BillingSocietyStore`; the guard rails (`GuardRails`, `SqlNameRules`, `PlatformTablesRlsIT`) pin it. `BillingAutoRunJob` binds each society with `runAs` and has no transaction around it; a failing society is logged with id and class name and does not stop the next.

### 1c. Billing permissions (6 roles) and cross-flat / cross-society
- 23 mappings, 23 `@PreAuthorize` (counted in `billing/controller`): `BILLING_MANAGE` for settings, heads, rates, flats, preview, generate, cancel; `BILLS_VIEW` for bills and runs; `MY_BILLS` for my-bills. Role matrix: `BillingPermissionMatrixIT` (24 actions, 6 roles); re-run green.
- `SEC-T4` (new): all 23 endpoints without a token answer 401.
- `SEC-T1` (new): a society admin who is also treasurer of society A calls 9 write and read endpoints with the ids of society B's head, rate and bill: every one is **404**, and B's bill stays `ISSUED` and B's head keeps its name.
- `SEC-T2` (new): a selected-flats head cannot select a flat of another society (400 with field `flats[0].flatId`, nothing stored).
- `SEC-T3` (new): an owner of flat 1 gets **404** on the bill of flat 2 through `/my-bills/{id}`, **403** on `/bills/{id}`, cancel, generate, settings and heads, and an empty page when filtering `/my-bills?flatId=<flat 2>`; flat 2's label is not in his list.
- `MyBillsService` scope comes from `FlatBillingFacts.billViewerLinks(memberId)` (current links of the caller), never from the request. A tenant link always has a tenancy, so the move-in date is never null (`ck_link_tenancy` in V11), the "from move-in" rule cannot open to all history by a missing date.

### 1d. Session seal v2 (B-032)
`SessionService.sessionSeal` is an HMAC (key `HSP_AUTH_HASH_KEY`) over id, person, member, society, client, `expires_at` and `last_used_at` in microseconds, prefix `session2|`. `SessionAuthenticator` filters every request with `sessionSealHolds` (ended or NULL seal is refused), renewal checks it again and ends the session as `TAMPERED`. Times are truncated to microseconds before store and seal (trap 3). Ending a session sets `seal = null`. `SessionSealCoverageIT` (5 tests: longer expiry by SQL, earlier last use by SQL, ended session cannot be un-ended, NULL seal refused after V14, an untouched session renews twice) green again in my run. One forced re-login for everyone at deployment is documented (README release note).

### 1e. Money and input validation (new `SEC-T6`, `SEC-T7`)
- 19 hostile rate values on `POST /charge-heads` (`-1.00`, `0`, `0.001`, `1.005`, `1e4`, `abc`, empty, `99999999.00`, `1000.01`, `-5`, `1e400`, `[]`, `{}`, `true`, `NaN`, `Infinity`, `1,00`, Devanagari digits) all answer **400** with a field error; no row stored; the maximum `1000.00` is accepted. (`"1e3"` and `" 1.00"` are accepted as 1000.00 and 1.00: valid numbers inside the range, stored as two-decimal values; not a defect.)
- Names with NUL, line feed, a leading `=` (spreadsheet formula), blank, one letter, 61 letters: 400. Cancel reason with NUL, 201 characters: 400. Bill note with a bidi-override character and 501 characters: 400.
- Query parameters: `sort=total;drop table bill`, `sort=societyId`, `sort=password`, `month=2026-13`, `month=' or 1=1 --`, `flatId=notauuid`, `status=PAID`, `page=-1`, `search` of 31 characters, preview month 1900-01: all 400; `size=100000` is a 4xx. `search=%`, `_` and `' OR '1'='1` are plain text and match nothing.
- Cancel-month with a typed month that differs: 400, nothing cancelled.
- Money is `BigDecimal` and `numeric(12,2)` with CHECK constraints (`amount BETWEEN 0.01 AND 9999999.99`, `rate > 0`) in V15: the database refuses what the service would miss. Totals and rates reach the client as strings.
- Amounts are computed on the server from stored rate and area; no endpoint takes a total, line amount or status from the client (the three cancel fields that are accepted are `reason`, `version`, and in the month form `month`, `confirmMonth`).

### 1f. Spreadsheet limits (US-2)
`SpreadsheetReader.read`: size check (`maxBytes`, multipart 5 MB / 6 MB in `application.yml`, guarded at start-up by `StartupSettingsGuard`), magic bytes, then `checkZipLimits` streams the zip once and counts the REAL unpacked bytes (at most 40 parts, 6 MB per part, 8 MB in total), then POI with `ZipSecureFile` (min inflate ratio 0.01, max entry 6 MB, max text 10 MB) and `IOUtils` byte-array override. Header sizes cannot lie because bytes are counted, not read from headers. Evidence: `SpreadsheetLimitsTest`, `SpreadsheetManySheetsSecTest`, `SpreadsheetManyRowsSecTest`, `SecurityImportExportIT.zipBombIsAnswered400AndTheApiStaysUp` (all in the tester's full runs, green). Remaining gap, already planned: no request rate limit on `/flat-imports` and the error file (B-004).

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-1 | Low | An owner sees all bills of the flat, including those before his ownership began | `MyBillsService.scope`: `OWNER` links get `cb.equal(flatId)` with no date; `billedTo` of an old bill holds the earlier owner's name. Accepted by the product owner (Q4, BR-16, "Defaults OK" 2026-12-18) | Backlog: when F-005 adds payments, consider limiting an owner to bills dated on or after `ownerSince`, as is done for tenants. No change now |
| SEC-2 | Low | Preview is a heavy GET with no rate limit | `GET /bill-runs/preview` takes 4.3 to 4.9 s for 2,000 flats (`BillingTimingIT`); only `BILLING_MANAGE` users can call it, and writes are serialised by the billing lock | Backlog with B-004: add the same per-user limit to preview as to the import endpoints |
| OBS-1 | Info | Free text may contain `<` and `>` | The project rule (`SafeText`) refuses control and format characters only; names, notes and cancel reasons are stored as text. `web/src` and `mobile/src` have no `innerHTML` / `dangerouslySetInnerHTML`, so React escapes them. Future e-mail or PDF output of bills (F-005 and later) must escape them too | Remember in the design of bill e-mails and PDFs |
| OBS-2 | Info | Automatic-run errors at JVM shutdown in a test run | `BillingAutoRunJob` logged `CannotCreateTransactionException` for several society ids while the Spring test context was closing (`scheduling-1`). Only ids and class name are logged (no personal data) | Optional: stop the scheduler first on shutdown; not a security issue |
| OBS-3 | Info | Preview and bill lists are not cached | None | None |

Nothing in this report blocks the sign-off (blocking rule: Critical and High only).

## 3. Security tests added
`backend/src/test/java/com/hsp/billing/BillingSecurityTesterIT.java` (8 tests, API only, owner JDBC only to read and check; green):
`everyBillingEndpointAnswers404ForAnotherSocietysIds` (SEC-T1), `aFlatOfAnotherSocietyCannotBeSelected` (SEC-T2), `ownerOfOneFlatCannotReadOrCancelTheBillOfAnother` (SEC-T3), `withoutATokenEveryBillingEndpointIs401` (SEC-T4), `extraFieldsInTheBodyChangeNothing` (SEC-T5), `badMoneyIsRefusedWithA400` (SEC-T6), `hostileInputIsRefusedOrHarmless` (SEC-T7), `auditAndBillsHoldNoPhoneOrEmail` (SEC-T8).
Re-runs (existing tests): see the line below.

Re-run in this round, all green: `SessionSealCoverageIT` 5, `BillingRlsIT` 3, `BillingPermissionMatrixIT` 4, `PlatformTablesRlsIT` 6, `RlsInventoryIT` 4, `MyBillsIT` 5, `RlsSecurityTesterIT` 12.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-004 Maintenance billing, `docs/features/F-004-maintenance-billing/` |
| **Branch** | `feature/F-004-maintenance-billing` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS, no Critical, High or Medium), all pushed |
| **Command** | `/next-step F-004` |
| **Waiting on you** | none |

**Copy-paste prompt:**
> Use the **manager** agent for **F-004 Maintenance billing** (`docs/features/F-004-maintenance-billing/`). Read `CLAUDE.md`, `01-requirements.md`, `03-dev-notes.md`, `04-test-report.md` (PASS WITH MINOR ISSUES: BUG-1 to BUG-3 Minor), `05-security-report.md` (PASS; SEC-1 and SEC-2 Low to the backlog) and the latest `HANDOFF.md` note. Review against the sign-off checklist of `02-design.md` section 10.6, write `06-manager-review.md`, update the plan, and prepare the pull request `feature/F-004-maintenance-billing` to `housing_society_1`.
