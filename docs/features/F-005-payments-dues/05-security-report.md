# F-005 Payments & dues: Security report
**Author:** security-tester · **Date:** 2026-12-21 · **Build/commit:** `8c0b805` (CI 50669529193 green) plus my new test files · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, **1 Medium (SEC-1)**, 2 Low (SEC-2, SEC-3), 3 observations. Nothing blocks the sign-off (ADR-008). The money side is sound: every amount is computed on the server, a payment can only be recorded once per key, reversed once and waived once even with eight requests at the same moment, every decimal of every request refuses exponents without echoing the input, hostile text is printed literally and the PDFs carry no link, action or outside address, and logs and audit rows hold no payer, reference, bank, name or mobile number. The one real defect is a **privacy leak to tenants** (SEC-1): the use of a payment shows a tenant the flat's opening dues, advance and an older bill that design 7.2 and AC-15.2 hide from him, in the JSON and in the receipt PDF. It is a Medium (same flat only, amounts and one bill number of the earlier residents), so it goes to the Manager to fix with BUG-7 and BUG-8 or to plan.

## 0. What I did, and what I only read
Branch `feature/F-005-payments-dues`, head `8c0b805`. I read `CLAUDE.md`, requirements 3, 4, 4a, 10 and the Q12/Q13 rows, ADR-014 and ADR-015, design sections 3, 5.5 to 5.7, 7, 11, `03-dev-notes.md`, `04-test-report.md` round 2, the last HANDOFF note, and the code of `BillingVisibility`, `MyBillsService`, `MyDuesService`, `PaymentViews`, `PaymentService`, `OpeningBalanceService`, `DocumentService`, `FileResponses`, `MoneyJacksonConfig`, `GlobalExceptionHandler`, the controllers, V16 and V17, and on the phone `saveOrShareFile.ts`, `DownloadPdfButton.tsx`, `ProfileScreen.tsx`.

I wrote one new integration class (`PaymentsSecurityTesterIT`, 19 tests, 17 pass, 2 are the disabled repro of SEC-1), one unit test (`BillingVisibilityBothLinksTest`, 2 tests) and one helper (`PdfSafety`, walks a PDF for active content). Every probe went through the real API (MockMvc on the real application and a PostgreSQL 16 container, application role `hsp_app`); the table owner only prepared data (the old data of F-003, an ended link, a deactivated person) and checked results. Each row below says **Ran** (executed by a test of mine or an existing test I re-ran) or **Read** (code reading only).

Run of my tests and of the affected security tests (one `mvnw verify`, 23 classes): **192 tests, 0 failures, 0 errors, 2 skipped** (the disabled SEC-1 tests). Classes: `PaymentsSecurityTesterIT`, `BillingVisibilityBothLinksTest`, `BillingPermissionMatrixIT`, `PaymentsSocietyIT`, `PaymentsRlsIT`, `RlsInventoryIT`, `NoScientificNotationIT`, `QaDecimalInputsIT`, `PaymentIdempotencyIT`, `PaymentConcurrencyIT`, `PaymentsLogIT`, `PaymentsAuditIT`, `PaymentValidationIT`, `OwnerVisibilityIT`, `MyDuesIT`, `MyPaymentsIT`, `BillOverdueFilterIT`, `ReceiptPdfIT`, `BillPdfIT`, `BillingSecurityTesterIT`, `GuardRailRulesTest`, `GuardRailBadExamplesTest`, `PdfDocumentTest`. The full suites were not repeated (CI covers them).

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass with finding** | 1a to 1e. SEC-1 (Medium) is the only gap |
| 2 | Authentication | N/A (no change) | No change to login, OTP, tokens or sessions. A deactivated person is refused on every resident endpoint (Ran, 1b) |
| 3 | Injection | **Pass** | 1f. Sort names are whitelisted, `search` is plain text, the one new filter (`overdue`) is a `Boolean`; JPQL and Specifications only (Read), no native text in F-005 |
| 4 | Input validation / mass assignment | **Pass** | 2a to 2c. DTO records, extra fields change nothing, exponents refused in every decimal, no input echoed |
| 5 | Sensitive data / PII / secrets | **Pass with finding** | SEC-1 (tenant sees earlier residents' money), SEC-2 (PDFs left in the phone cache). Logs and audit rows clean (Ran, 5a). No secret in the diff (Read) |
| 6 | Payments | **Pass** | Amount, allocation, late fee, advance all computed on the server; no client "paid" flag; reversal, waiver and record are once-only under 8 parallel requests (Ran, 3). Gateway, signature and webhook: N/A (F-013) |
| 7 | File uploads | N/A | No upload in F-005. Downloads (PDF): see 4 |
| 8 | Rate limiting and abuse | **Pass with note** | No new unauthenticated endpoint. PDF generation per request has no per-user limit (OBS-1, covered by B-004) |
| 9 | Headers, CORS, token storage | **Pass with finding** | PDF answers `attachment`, `no-store`, `nosniff` (Ran). CORS allows `Idempotency-Key` and exposes `Content-Disposition` (Read). Tokens stay in SecureStore; the new file-system use is the PDF cache only (SEC-2) |
| 10 | Dependencies | **Pass** | Section 6: PDFBox 3.0.8 (three artifacts), expo-file-system 58.0.18, expo-sharing 58.0.24 and their new transitive packages: no published advisory; `pnpm audit --prod`: none |
| 11 | Audit trail | **Pass** | Every action of BR-17 has a row with actor and old/new values; no name, mobile, reference or bank in any row (Ran, 5a) |

### 1a. Access matrix of the 18 endpoints of design 3.1 (Ran)
- `BillingPermissionMatrixIT` (re-run, 4 tests): the 17 F-005 actions (E1 to E6, E8, E9, E11, E13 to E18, with the three PDF endpoints) for **every one of the six roles**, a person with two roles, an invited person before the welcome step, and no login. Result: 401 without a token on every action; 403 exactly where design 7.1 says; `PAYMENTS_MANAGE` and `DUES_VIEW` only for Society Admin and Treasurer; `MY_DUES` only for Owner and Tenant. Committee member and Family member get 403 on all F-005 endpoints.
- **New overdue filter** (`GET /api/v1/bills?overdue=...`): same permission as the list (`BILLS_VIEW`). Owner and Tenant: 403 (also with `paymentStatus` combined). No token: 401. Another society's admin: `totalItems = 0` for `overdue=true` and for `flatId=<this society's flat>`. Junk (`abc`, `maybe`, `' or 1=1--`, `true,true`, `%00`): 400, value not repeated. The committee's result with `overdue=true` holds only overdue bills. (`overdue=1` and `yes` are read as true by Spring; harmless.) A resident's `/my-bills?overdue=false&flatId=<made-up>` returns an empty list.
- Deactivated person (Ran, `PaymentsSecurityTesterIT`): the token that worked before is refused (401 or 403) on `my-dues`, `my-bills`, `my-payments`, one payment, its receipt and a bill PDF.
- Another society's ids (Ran, `PaymentsSecurityTesterIT`, `PaymentsSocietyIT`): payment, receipt, bill PDF, flat account: 404; payments and bills lists with this society's `flatId`: empty.

### 1b. What a new owner, a former owner, a tenant and a person who is both can see (Ran)
Scenario: the world of US-16 (old owner pays December and part of January, new owner "since 10-Jan", tenant "since 15-Jan", more payments).
| Question | Result |
|---|---|
| New owner: paid December bill of the previous owner, list, details, PDF, `size=1` paging, `totalItems` | Not in the list, 404 on details and on `/my-bills/{id}/pdf`; the three pages of `size=1` add up to 2; `totalItems = 2`. Committee endpoints 403 |
| New owner: unpaid or part-paid old bill | Seen. `earlierPayments` is one sum (1,000.00); **no** receipt number, payment id, date (`2027-01-05`) or payer of the earlier payment in the details or in the bill PDF text |
| New owner: previous owner's payment and receipt by id | 404 (`/my-payments/{id}`, `/receipt`); 403 on the committee address; the visible payment's details do not contain the old ids |
| Former owner and former tenant (link ended) | Lists empty, `my-dues` empty, `flatId` filter empty, every payment, receipt, bill and bill PDF of the flat: 404 |
| Tenant: bills before the move-in | 404 on details and PDF, not in list |
| Tenant: `my-dues` | `advance` and `openingOutstanding` absent (null); no opening row in its bills (Ran) |
| **Tenant: the use of a payment received after the move-in** | **Leak, SEC-1** |
| Owner and tenant of the same flat | The flat rules refuse it through the API (409), so it cannot be built by the API; by SQL nothing can be tested without an invalid link. Unit test `BillingVisibilityBothLinksTest` (Ran): payments are the union of both windows and never another flat; the Owner link wins for dues and the opening advance is invisible to a tenant link |
| Owns one flat, rents another | Each flat by its own rule: December of the rented flat 404, of the owned flat 200; the advance of the rented flat is null |
| Stranger of the same society | Lists empty, bill and payment ids 404, `flatId` filter empty |

### 1c. Idempotency-Key (Ran, `theKeyOfOnePersonOrSocietyNeverShowsAnotherPaymentAndAResidentCannotReplayIt`)
- A resident replaying a key and body: 403, the answer holds neither payment id nor receipt number.
- A committee person of another society with this society's key and flat: 400 on `flatId`, no receipt number, payment id or flat label. The same key with that society's own flat: 201, its own payment (the unique index is `(society_id, request_key)`).
- A second committee person of the same society with the same key: 409. The same person with another amount or another reference: 409; the saved payment keeps `250.00`; one row in `payment`.
- The same body again after the payment was reversed: 200, same payment, nothing new booked.
- Header missing, blank, not a UUID: 400 on `idempotencyKey` (`PaymentIdempotencyIT`, re-run).

### 1d. Same request at the same moment (Ran, 8 threads each)
8 identical payment forms with one key: 1 x 201, 7 x 200, one row. 8 reversals of one payment: 1 x 200, 7 x 409, one audit row, no credit left. 8 waivers of one late fee: 1 x 200, none 5xx, one waiver row and one audit row. After each: no negative `outstanding` or `remaining` in the ledger. Also re-run: `PaymentConcurrencyIT` (ten rounds each of the double submit, two payments, payment and bill run, double reversal, reversal and payment, payment and cancel, payment and flat deletion).

### 1e. Opening balances, version token, state errors (Ran, `openingBalanceTokensForeignFlatsSizeAndRefusedStateChangesAnswerCleanly`)
- The 52-bit token is a JSON-safe number below 2^52. The token of flat 1 on the row of flat 2, `0`, `1`, `-1`, `Long.MAX_VALUE` and the right token + 1: all 409, the saved amount (200.00) unchanged, no class name, `com.hsp` or "optimistic" in the body. The token is not a secret: it is read from the same `GET` that needs the same people as the `PUT`.
- A flat of another society: 400 with `rows[0].flatId`, no label of that flat, no row saved. 5,001 rows: 400. Both amounts in one row, a date in the future, a date after the first billing month: 400.
- Reverse with a stale version: 409; reverse twice: 409; unknown kind: 400; waive a bill without late fee: 409 `NO_LATE_FEE`; cancel a bill that has money: 409 `BILL_HAS_PAYMENT`; waive a cancelled bill: refused (4xx).

### 1f. Query parameters of the new lists (Ran, `junkInSortFilterAndSearchOfTheNewListsIsRefusedOrPlainTextAndNeverAServerError`)
About 30 junk values on `/payments`, `/dues`, `/bills`, `/flat-accounts`, `/my-payments`, `/my-bills` (sort by `societyId`, `reference`, `password`, `flatId`, `total`; `; drop table`; `search=%`, `_`; 41 characters; unknown `mode`, `status`, `view`, `band`; bad dates and ids; `size=100000`, `page=-1`): all between 200 and 499, never 500; a sort that is not on the list is 400; `search=%` and `_` match nothing.

## 2. Money and input
### 2a. Exponents in every decimal (Ran, `everyDecimalOfEveryRequestRefusesExponentsAndTheAnswerEchoesNothing`, plus `NoScientificNotationIT`, `QaDecimalInputsIT`)
15 hostile values (`"1e2"`, `"1E2"`, `1e2`, `1E2`, `"1e-2"`, `1e+2`, `"1E+400"`, `"0.5e1"`, `"1e999999999"`, `1e999999999`, `"SENTINELtext"`, `"NaN"`, `"Infinity"`, `"0x10"`, `"1_0"`) on **every** BigDecimal of the request bodies that exist: payment amount, preview amount, opening `owes`, opening `advance`, charge-head `rate.residentialRate`, new rate `residentialRate`, late-fee `rate`, late-fee `amount`. All 8 x 15 answers are 400 (`validation.money` on the field), nothing saved (0 payments, 0 opening rows). The body of every answer holds no `SENTINEL`, `Exception`, `com.hsp`, `jackson` or the exponent text: the new `GlobalExceptionHandler` branch answers with the field path (from the DTO property names or the list index, never from the input) and the fixed message. Numbers of 1,200 digits, 1,200 decimals and a string of 100,000 digits: 400, answer under 2,000 characters. A plain number (`100.5`) and a plain string are still read; `-0.01`, `-5`, `0`, `0.00`, `1.001`, `+5.00x` are refused (4xx). The other BigDecimal fields (flat `area`, commercial and unit rates) use the same reader (Read).

### 2b. Mass assignment and methods (Ran, `extraFieldsAndOtherMethodsOnAPaymentChangeNothing`)
A payment body with `status`, `receiptNumber`, `societyId`, `recordedByName`, `receiptDate`, `id`, `version`, `recordedByMemberId`, `financialYear`: the saved row has status `RECORDED`, a number from the series, the caller's society, the real recorder, today's receipt date, the real financial year. `PUT`, `PATCH`, `DELETE` on `/payments/{id}`: 404 or 405; the amount is unchanged. A payment above what is owed becomes advance; no total, due or advance is negative (`flat_due`, `flat_credit` also carry CHECK constraints, V16).

### 2c. Free text (Ran, `hostileTextIsPrintedLiterallyAndThePdfCanDoNothing`)
Payer and remark: `<b>A & B</b>`, `<img src="http://example.com/x">`, `&lt;script&gt;`, `%s ${x} (a) \`, `=1+1`, 100 characters, Tamil, emoji, Devanagari; remark of 200 characters without a space: all saved (201). Shown as typed. Refused with 400 in payer, remark, bank (cheque) and reversal reason: line feed, carriage return, tab, NUL, ESC, U+0085, U+2028, right-to-left mark U+200F, right-to-left override U+202E, isolate U+2066. 101 characters of payer and 201 of remark: 400. Charge-head names are stricter than the payment texts (`<` is refused: `validation.text`).

## 3. Payments (checklist 6)
Read and Ran: `PaymentService.record` takes the amount, mode and date as data to be checked, never a status, number or "paid" flag; the receipt number comes from `NumberSeries`; the allocation is made by `DuesLedger` under the billing lock; the hash of the key covers the cleaned fields and the caller. There is no endpoint that changes a payment; a reversal needs the version and a reason (5 to 200). The money tables are in RLS with no DELETE grant. Gateway signature, webhook idempotency: N/A until F-013.

## 4. PDF (Ran, section 2c test and `ReceiptPdfIT`, `BillPdfIT`)
- Every receipt (9 hostile payers) and the bill PDF (society name `Green <b>Acres</b> & Co <img src="http://example.com/s">`, bill note with markup, an address and 400 characters without a space, head name `Lift & Co`): `PdfSafety.problems` is **empty**: no `/URI`, `/JavaScript`, `/JS`, `/Launch`, `/OpenAction`, `/AA`, `/EmbeddedFile`, `/AcroForm`, `/XFA`, `/Annots`, `/Names`, no encryption, no annotation on any page, no picture or form object, no `http://`, `https://`, `ftp://` or `file://` in the file bytes, no catalog entry for OpenAction, AA, Names, AcroForm, Metadata. The markup and the address are only text on the page. Document information has no path, host or mail address.
- Headers on every receipt: `Content-Disposition: attachment; filename="Receipt-R-2026-27-000001.pdf"` (plus the `filename*` twin of the same safe name), `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`. The name comes from the number only; `FileResponses` also replaces every character outside letters, digits, dot, dash and underscore (Read).
- A reversed receipt shows `CANCELLED` and the kind, not the reason (`<script>alert(1)</script> secretreason` is not in the PDF).
- No login, a random bearer token, or `?access_token=x&token=x`: 401 on the receipt and the bill PDF.
- ArchUnit: the build rule that keeps PDFBox inside `com.hsp.common.pdf` and the rules against links and actions have failing examples (`GuardRailBadExamplesTest`, 65 tests, green).
- Phone: `saveOrShareFile` cleans the name with the same character rule, writes to `Paths.cache` and shares (Read). See SEC-2 for the cleanup. Web: `saveDownload` uses an object URL released after 10 s (Read); no `dangerouslySetInnerHTML` or `innerHTML` in `web/src` or `mobile/src` (Read, grep).

## 5. Logs, audit, database
### 5a. Logs and audit (Ran, `logsAndAuditRowsOfEveryActionHoldNoPayerReferenceBankAmountMobileOrName`, `PaymentsLogIT`, `PaymentsAuditIT`)
Actions: opening balances (set, change), two bill runs, a cheque payment, the same again (409), a refused amount, a payments search by cheque number, a dues search, a flat account, a waiver, a second waiver (409), a reversal, an opening-balance change with a wrong token, and four resident reads (payment, receipt, bill PDF, dues). The captured application log (all of it) contains **none** of: the payer, the resident's name, the cheque number, the bank, the amounts, the remark, the reasons, a reference, the mobile number (with and without `+91`). The request log writes the path without the query. Audit rows of the society: `PAYMENT_RECORDED`, `PAYMENT_REVERSED`, `LATE_FEE_WAIVED`, `OPENING_DATE_CHANGED`, `OPENING_BALANCE_CHANGED`, `BILL_RUN` all present; actor is a person id; no row holds a name, a mobile number, a reference or a bank; exactly one `PAYMENT_RECORDED` row although the form was sent twice.

### 5b. Database as `hsp_app` (Ran, `PaymentsRlsIT` 4 tests re-run, `RlsInventoryIT`, and a catalogue check of mine over all 8 tables)
- All 8 tables (`payment`, `opening_balance_setup`, `opening_balance`, `flat_due`, `flat_credit`, `money_allocation`, `bill_late_fee`, `late_fee_waiver`): row-level security on, policy `society_isolation`, owner is not `hsp_app`, `has_table_privilege('hsp_app', t, 'DELETE')` and `'TRUNCATE'` false; `hsp_app` is neither superuser nor `BYPASSRLS`.
- Not bound: 0 rows in each table. Bound to A: no row of B; an insert with B's `society_id` fails with 42501; an update of a B row changes 0 rows. `delete` and `truncate` fail with 42501 on all six V16 tables. A composite foreign key to another society's bill or credit is refused (`fk_flat_due_bill`, `fk_money_allocation_credit`).
- The application role may UPDATE every column of `payment` (SEC-3).

## 6. Dependencies (checklist 10)
`osv-scanner` is not installed and I did not install it. I queried the public OSV database (`https://api.osv.dev/v1/query`) with **package name, ecosystem and version only**, and checked the method with known-bad versions (log4j-core 2.14.1 and PDFBox 2.0.20 both returned advisories).
| Package | Version | Advisories |
|---|---|---|
| `org.apache.pdfbox:pdfbox` | 3.0.8 | none |
| `org.apache.pdfbox:fontbox` | 3.0.8 | none |
| `org.apache.pdfbox:pdfbox-io` | 3.0.8 | none |
| `commons-logging:commons-logging` (PDFBox dependency) | 1.3.5 | none |
| `expo-file-system` | 58.0.18 | none |
| `expo-sharing` | 58.0.24 | none |
| `@expo/plist` 0.10.2, `@expo/config-plugins` 58.0.14, `@expo/config-types` 58.0.3 (new transitive of expo-sharing) | | none |
`pnpm audit --prod` at the repository root (it sends names and versions of the lock file): "No known vulnerabilities found". Bouncy Castle is excluded in `pom.xml`, so no encrypted-PDF code is present. OWASP Dependency-Check was not run.

## 7. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** | **Medium** | A tenant sees the flat's opening dues, advance and an older bill in the use of a payment (JSON and receipt PDF) | Ran. `PaymentsSecurityTesterIT` (two tests, disabled until the fix). Flat with opening dues 1,500.00, December bill 3,837.50 (dated 1-Dec), tenant since 20-Dec, payment 6,000.00 on 22-Dec. Tenant `GET /api/v1/my-payments/{id}`: `receiptAllocations = [{kind:OPENING, duesBefore:2026-12-01, amount:1500.00}, {kind:BILL, billId:7436ac20-..., billNumber:2026-27/000001, billingMonth:2026-12, dueDate:2026-12-16, amount:3837.50}, {kind:ADVANCE, amount:662.50}]`. Tenant `GET /api/v1/my-payments/{id}/receipt` text: `Dues before 01-Dec-2026 ₹1,500.00 / 2026-27/000001 · Dec 2026 ₹3,837.50 / Advance ₹662.50`. The same tenant gets 404 on that bill (`/my-bills/{id}`, `/pdf`) and `null` for advance in `/my-dues`. Violates AC-15.2, design 7.2 ("Opening dues, advance: Tenant no") and Q13. Cause: `PaymentViews.resident(p)` returns every allocation row of the payment; `MyDuesService.payment` and `DocumentService.myReceipt` only check that the payment itself may be seen | In `PaymentViews.resident` pass the viewer's links and fold the rows he may not see (OPENING and ADVANCE for a tenant link, BILL rows whose bill fails `BillingVisibility.canSeeBill`) into one row, for example "Other dues of the flat" with the summed amount and no number, date or id (as `earlierPayments` does for bills). `DocumentService.receipt` uses `views.resident(p)` for the committee too: give it the viewer so the committee's receipt stays complete. A new owner needs no change (opening and bills allocated by a live payment after his date are visible by AC-16.1). Then enable the two disabled tests. The product owner or Manager should confirm the wording because AC-15.4 says "allocation as on the receipt" |
| SEC-2 | Low | Receipt and bill PDFs shared on the phone stay in the app cache after sharing and after logout | Read. `mobile/src/lib/saveOrShareFile.ts` writes `new File(Paths.cache, <name>)` and never deletes it; only the same name is replaced on the next share. `ProfileScreen.tsx` logout (`useLogout`, `useLogoutAll`) has no clean-up; `grep` finds no other `File` use. The files hold payer name, flat, amount, reference and (bill) the resident's name. The cache is private to the app on Android and iOS, not backed up, but a rooted or lost phone, or another person who logs in on the same phone, can reach it only outside the app | Delete the file after `Sharing.shareAsync` returns (in a `finally`), write into a sub-folder `Paths.cache/shared-pdfs` and delete that folder on logout and on logout-all and at app start. Add a Jest test with the mocked `expo-file-system` |
| SEC-3 | Low | The money tables have no database-level guard against changing a recorded payment | Read, Ran. V16 grants `SELECT, INSERT, UPDATE` on `payment`, `flat_due`, `flat_credit`, `money_allocation`; there is no trigger (unlike `audit_log`, V4 and V7, which refuses UPDATE and DELETE). `has_table_privilege('hsp_app','payment','UPDATE')` is true (asserted in `theApplicationRoleCannotReachOtherSocietiesOrChangeTheHistory`). Only application code stops an edit of `amount` or `receipt_number`; the only mitigation is that F-005 has no native SQL and no endpoint that edits a payment (2b) | Backlog, Phase 2 with F-013: a `BEFORE UPDATE` trigger on `payment` that allows only the reversal columns, `version` and the audit columns to change, and on `money_allocation` only the release columns. Test: an `UPDATE payment SET amount = ...` as `hsp_app` fails |

### Observations (no fix required in this feature)
- **OBS-1** PDF generation has no per-user rate limit: each receipt or bill PDF is made on request (committee, owner, tenant). Authenticated only; it falls under B-004 (rate limits), which stays open.
- **OBS-2** Residents see the reason text of a reversal and the name of the treasurer who reversed it (`reversal.reason`, `reversedByName`, `recordedByName`). This is BR-19 and the form says so; not a defect.
- **OBS-3** An owner link with no "owner since" date sees every bill and payment of the flat (AC-16.4). New owners must have a date (`AddOwnerRequest.ownerSince` is required); only old data and imports have none. The committee should set the date when an old owner link is edited.

## 8. Security tests added
| File | Tests | What it proves |
|---|---|---|
| `backend/src/test/java/com/hsp/billing/PaymentsSecurityTesterIT.java` | 19 (17 run, 2 `@Disabled` SEC-1) | Sections 1b to 1f, 2a to 2c, 4, 5a, 5b; former owner and tenant, deactivated person, owner and renter of two flats, new owner and PDFs, overdue filter, key reuse across person and society, 8 parallel reversals, waivers and payments, exponents in 8 decimals, mass assignment, hostile text and PDF content, logs and audit, opening-balance token, junk query parameters, 8-table RLS catalogue |
| `backend/src/test/java/com/hsp/billing/BillingVisibilityBothLinksTest.java` | 2 | Owner and tenant link of the same flat: union for payments, Owner wins for dues, opening advance never to a tenant |
| `backend/src/test/java/com/hsp/common/pdf/PdfSafety.java` | helper | Walks a PDF for active content, pictures, outside addresses and document information (PDFBox stays in `com.hsp.common.pdf`) |
The two SEC-1 tests (`aTenantSeesNoOpeningDuesNoAdvanceAndNoOlderBillInAPaymentOfTheFlat`, `aTenantsReceiptPdfShowsNoOpeningDuesNoAdvanceAndNoOlderBill`) were run enabled and **failed** as described in SEC-1; the developer removes the `@Disabled` line with the fix.

## 9. Not covered
Real phones (DC-9, B-007): the share sheet and the cache folder were only read. Online payments and webhooks: F-013. Rate limiting: B-004. The OWASP Dependency-Check run was not done; OSV and `pnpm audit` were used (section 6).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` exists, verdict PASS WITH RISKS (0 Critical, 0 High), status Security done |
| **Command** | `/next-step F-005` (manager) |
| **Waiting on you** | Decide whether SEC-1 (Medium) is fixed now together with BUG-7 and BUG-8, or planned; the wording for the tenant's payment view (AC-15.4 vs AC-15.2) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`). Read `05-security-report.md` (SEC-1 Medium, SEC-2 and SEC-3 Low), `04-test-report.md` round 2 and the last note in `HANDOFF.md`. Decide the fix list (SEC-1, BUG-7, BUG-8) and whether the developer runs again before your sign-off; plan SEC-2 and SEC-3 in the backlog; write `06-manager-review.md`.

---

# Round 2 (2026-12-21): SEC-1 re-check only
**Author:** security-tester · **Build:** head `ca99972` (tester round 3 PASS; CI runs 50715004949 and 50715989455 green, as reported by the tester) plus my new class · **Scope:** SEC-1 only (Manager ruling 2); SEC-2 (B-041) and SEC-3 (B-042) stay in the backlog and were not re-tested.

## Verdict: PASS (SEC-1 closed; 0 Critical, 0 High, 0 Medium open; one residual Low)
A tenant, a family member, a former owner, a new owner with a "since" date after the payment and a resident of another flat can no longer read opening dues, advance or an older bill number in a payment, in the JSON or in the receipt PDF. The committee's receipt and an owner's view are complete and unchanged.

## What I did
Read `PaymentViews.resident/fold`, `DocumentService.receipt/myReceipt`, `MyDuesService.payment`, `BillingVisibility`, `FlatBillingFacts.billViewerLinks`, `BillSettlements.details`. Wrote `backend/src/test/java/com/hsp/billing/PaymentsRound2SecurityIT.java` (6 tests, all **Ran** on PostgreSQL 16 Testcontainers as `hsp_app`, one run: 6 run, 0 failed, 0 skipped). I also read the tester's `PaymentsRound3TesterIT` (5 tests) and the enabled SEC-1 tests of `PaymentsSecurityTesterIT`; I did not re-run them (the tester's full run and CI cover them).

## Results per viewer (flat with opening dues 1,500.00, December bill 3,837.50 dated 1-Dec, payment 6,000.00 on 22-Dec)
| Viewer | JSON `/my-payments/{id}` | Receipt PDF `/my-payments/{id}/receipt` | Direct ids and committee endpoints | Result |
|---|---|---|---|---|
| Tenant since 20-Dec | one row `OTHER` 6,000.00; `billId`, `billNumber`, `billingMonth`, `dueDate`, `duesBefore`, `outstandingAfter` all null; `currentUse` and `version` null; same with the extra parameters `?view=committee`, `?relation=OWNER&asOwner=true`, `?flatId=..&role=ADMIN`, `?include=currentUse,allocations` (ignored) | "Other dues of the flat"; no "opening", "advance", "dues before", bill number, 1,500.00, 3,837.50 or 662.50; `?full=true` ignored | bill `/my-bills/{id}` and `/pdf` 404; `/payments/{id}`, `/payments/{id}/receipt`, `/flat-accounts/{flat}`, `/payments`, `/dues` all 403; the list `/my-payments` carries no allocation rows | Pass |
| Tenant since 1-Nov (sees the December bill) | `BILL` 3,837.50 then one `OTHER` 2,162.50; sum 6,000.00 | bill number shown (his own), "Other dues of the flat", no "opening", no "advance" | | Pass |
| Former owner (link ended 23-Dec) | 404 | 404 | | Pass (links of ended tenures give no right: `findCurrentOfMember`) |
| New owner "since" a day after the payment | 404 | 404 | | Pass |
| New owner since the payment day | `OPENING`, `BILL`, `ADVANCE`, sum 6,000.00, no `OTHER` (AC-16.1) | not asked (tester and `PaymentsSecurityTesterIT` cover the owner PDF) | | Pass |
| Owner of flat A and tenant of flat B (`PaymentsRound3TesterIT`, both directions) | rows follow the link of the payment's own flat: `OTHER` as tenant of the flat, every row as owner of the flat | PDF as tenant: no "opening", "advance", bill number | | Pass (read and relied on the tester's run) |
| Family member (role) | 403 | 403 | `/payments/{id}` and `/receipt` 403 | Pass |
| Owner and tenant of another flat | 404 | 404 | `/my-bills/{decBill}` and `/pdf` 404; `/my-payments?flatId=<this flat>` gives `totalItems` 0 | Pass |
| Committee | every row (`OPENING`, `BILL`, `ADVANCE`), sum 6,000.00; PDF has the bill number, "Dues before", "Advance", no "Other dues" | | | Pass (`PaymentsRound3TesterIT`, `PaymentsSecurityTesterIT` `anOwnerAndTheCommitteeStillSeeEveryRow`) |

The `OTHER` row: amount only, no bill number, month or date; the rows add up to the payment in every case I built (6,000.00; 3,837.50 + 2,162.50; 1,000.00).

## Other endpoints that could expose allocation rows
| Endpoint | Finding |
|---|---|
| `GET /my-payments` (list) | `PaymentListItem` has no allocation rows. Ran. |
| `GET /my-dues` | A tenant gets no advance and no opening row (Read, `MyDuesService.dues`; Ran in `PaymentsSecurityTesterIT.aTenantsDuesHaveNoAdvance...`). |
| `GET /my-bills/{id}` (a bill the tenant may see) | `BillSettlements.details` with `BillingVisibility.credits`: an OPENING credit is named only for an Owner link; money from credits before the move-in is one sum `earlierPayments`. Read. A tenant link always has a move-in date (`addTenant` requires it), so the "no date sees all" branch does not apply to tenants. |
| `GET /flat-accounts/{flat}`, `/payments`, `/dues`, `/payments/{id}`, receipt of the committee | Committee permission; a tenant and a family member get 403 (Ran). |
| Phone app | Uses the same endpoints (`packages/shared`), so there is no second path. Read. |

## Residual risk (new, Low): the folded amount can disclose the hidden figure
**SEC-4, Low (accepted by ruling 2, recorded for the Manager).** `OTHER` is the sum of everything hidden. When a payment settles only one hidden kind, the sum is that kind. Ran (`theFoldedAmountEqualsTheHiddenKindWhenOnlyOneKindIsHidden`): after all dues are paid, a payment of 1,000.00 shows a tenant one row `OTHER 1,000.00` while `/my-dues` shows no advance; the tenant can conclude that 1,000.00 of that payment was not for his dues, so it is the flat's advance (or an older bill). In the same way a payment of exactly the opening dues shows `OTHER` = the opening dues. He cannot separate opening dues from older bills or from the advance when two or more kinds are mixed (the 6,000.00 example gives 2,162.50 or 6,000.00, not 1,500.00 and 662.50), and he never gets a bill number, month, date or the flat's current balance. The tenant already sees the payment amount, the date and who paid, so what he learns is one past amount, not the flat's standing. Impact: low, same flat, only for payments received after his move-in. **Recommendation (optional, for the product owner):** accept as is (ruling 2 chose "one row with its amount"); a stricter variant would show the tenant no `OTHER` amount, only the text "Other dues of the flat", but then the rows would not add up to the payment, which the ruling wanted. No fix required; no backlog item unless the product owner wants the stricter variant.

## Findings after round 2
| ID | Severity | Status |
|---|---|---|
| SEC-1 | Medium | **Closed** (fixed by commits `97cf3fc`, `770837e`; proof above) |
| SEC-2 | Low | Open in backlog B-041 (Phase 1) |
| SEC-3 | Low | Open in backlog B-042 (Phase 2, F-013) |
| SEC-4 | Low | New, residual, accepted by ruling 2 (above); no fix required |

No new Critical, High or Medium finding. Dependencies did not change in the fix round (no `pom.xml` or lock-file change, `git diff 1afe64a..ca99972` shows no change in `pom.xml` or `pnpm-lock.yaml`), so the round 1 audit stands.

## Tests added in round 2
`backend/src/test/java/com/hsp/billing/PaymentsRound2SecurityIT.java`, 6 tests: `aTenantCannotWidenTheViewByParametersAndTheOtherRowHasNoDetail`, `aFamilyMemberIsRefused`, `aResidentOfAnotherFlatGetsNotFound`, `formerOwnerAndNewOwnerSinceDates`, `anEarlierTenantSeesHisBillAndOneOtherRow`, `theFoldedAmountEqualsTheHiddenKindWhenOnlyOneKindIsHidden`. Result: 6 run, 0 failed.

## Not covered
Real phones (DC-9, B-007). The full backend suite was not re-run by me (the tester's run and CI cover it).
