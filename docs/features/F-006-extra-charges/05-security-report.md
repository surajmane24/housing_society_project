# F-006 Extra / one-time charges: Security report
**Author:** security-tester · **Date:** 2026-12-23 · **Build/commit:** `3dab39c` (product code) + security tests `e68edcf` · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, **1 Medium (SEC-1)**, 3 Low (SEC-2 to SEC-4). Nothing blocks the sign-off (ADR-008).

- Nobody reached a charge, bill or PDF that is not his. The only trace is SEC-2: a late-fee breakdown lets a tenant work out the amount of an earlier one-time bill.
- **SEC-1 needs a date before the first real server:** any logged-in resident can keep the processor busy for minutes with one small request. The weakness is also in three endpoints that are already merged.

Scope is ADR-011: the code of F-006 and the access rules it touches. The full checklist runs at phase end. "Ran" = shown by a test; "Read" = code only.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass, SEC-2 | Section 1.1 |
| 2 | Authentication | N/A | Not changed. The three addresses I called (charge list, form defaults, bill PDF) without a login give 401 (Ran) |
| 3 | Injection | Pass, SEC-4 | Section 1.3 |
| 4 | Input validation / mass assignment | Pass, SEC-1 | Section 1.2 |
| 5 | Sensitive data / PII / secrets | Pass, SEC-2 | No title, description, reason, amount or name in the log for issue, search, PDF, cancel and refused calls (Ran). Secret scan green in CI |
| 6 | Payments | Pass | Amounts, total and charge date come from the server; 8 cancels at the same moment cancel once (Ran). Gateway: N/A (F-013) |
| 7 | File uploads | N/A | None |
| 8 | Rate limiting / heavy requests | SEC-1 | 200,000 valid ids are refused in 0.3 s; empty ids are not |
| 9 | Headers, CORS, tokens on the phone | Pass for PDFs | `attachment`, `no-store`, `nosniff` (Ran). The rest is not changed; phase end |
| 10 | Dependencies | Pass | No dependency changed; `pnpm audit`: none known; OSV scan of the Java libraries is part of the green CI job |
| 11 | Audit trail | Pass | Issue, bill cancel and charge cancel name the person who did it; no resident's name or number (Ran) |

### 1.1 Who reaches what
| Who | Result (all Ran) |
|---|---|
| Owner, tenant, family member, committee member on E1 to E6 | 403, also with a valid preview token or a saved request key |
| Admin of another society | A real id gets the same answer as an invented one for charge and bills; bill PDF 404; lists empty; both cancels 404; nothing changed |
| Treasurer who was deactivated, old login token, same request again | Refused; the answer does not name the charge |
| Owner of another flat, former owner, tenant for a bill before move-in | 404 for bill and PDF |
| Preview token used in another society, or with another amount, title, date or flat | 409 `CHARGE_PREVIEW_STALE`, nothing saved, no flat named |
| Request key of another member | 409; the same key in another society is independent |
| Database role `hsp_app` | Sees only its society; no DELETE or TRUNCATE; cannot tie a bill to another society's charge or move a charge |

### 1.2 Input
Extra fields (`societyId`, `total`, `chargeDate`, `flatCount`, `status`, `issuedByMemberId`, `version`, ...) change nothing. Nine wrong amounts (exponents, `NaN`, 5,000 digits, objects) and control, line-break and direction characters in title, description and cancel reason give 400; the input is not repeated.

### 1.3 Hostile text
- **PDF:** bill and receipt with links, `javascript:` and PDF operators in title and description hold no link, action or outside object; the text is printed as typed (Ran).
- **E-mail:** the HTML part escapes the body; the subject stays one line (Ran, tests of F-010). **Push and inbox:** as typed (Ran).
- **Web and phone:** React text only; no `dangerouslySetInnerHTML` in the changed screens (Read; the title case is in the developer's browser test).
- **Lists:** 25 hostile parameters give no server error and show no SQL. The exception is SEC-4.

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| **SEC-1** | **Medium** | One small request keeps a processor core busy for minutes; any logged-in person can send it | 2.1 | 2.1. **Phase 1 phase-end fix round, in any case before the first server that residents can reach** (B-051) |
| SEC-2 | Low | A late-fee breakdown tells a tenant about a one-time bill from before his move-in (O-1) | 2.2 | Product decision, then 2.2. Phase 1 phase-end fix round (B-052) |
| SEC-3 | Low | Only the code, not the database, keeps an issued charge and bill unchanged | As `hsp_app`: `update one_time_charge set total = 1.00, title = 'Changed'` changes 1 row (rolled back). No endpoint does this | With B-042, Phase 2: trigger that allows only the cancel columns, for `one_time_charge` and `bill` (B-053) |
| SEC-4 | Low | The largest page number gives a server error | `GET /one-time-charges?page=2147483647` → 500 with the general text, nothing shown. The same on bills, payments, people and flats: older than F-006 | Upper limit in `PageQuery`, 400. Phase 1 phase-end fix round (B-054) |

### 2.1 SEC-1
`POST /one-time-charges/preview` with `"flatIds":[null,null,...]`, sent by a **tenant**:

| Empty ids | Size of the request | Time | Answer |
|---|---|---|---|
| 5,000 | 25 KB | 0.6 to 1.4 s | 400, 0.5 MB |
| 10,000 | 50 KB | 2.6 to 5.7 s | 400, 1.0 MB |
| 20,000 | 100 KB | 16 to 17 s | 400, 1.9 MB |
| 40,000 | 200 KB | **109 s** | 400, 3.9 MB |

- **Effect on others:** 24 such requests of 100 KB over HTTP on 12 cores: another user's bills list went from about 25 ms to 560 to 920 ms. The clients gave up after 3 s; the server worked on, 7.6 minutes in total.
- **Cause:** `@NotNull` on the list element in `OneTimeChargeForm` makes one error per empty id, and Hibernate Validator compares each with the earlier ones. This runs before the role check (B-013) and before the limit of 5,000 flats. No limit on the request size exists (SEC-31 in B-004). The issue request holds the same form (Read).
- **Older than F-006:** `PUT /me/notification-settings`, `PUT /charge-heads/{id}/flats` and `POST /flat-link-proposals/confirm` take 5.4 to 6.5 s for 10,000 empty elements, also as a tenant. `@Size` on the list does not help. Transfer and tenancy requests have the same annotation (Read, not measured).
- **Why Medium:** it needs a login, reads and changes nothing, and nothing is deployed. CVSS 3.1 is 6.5, and F-003/SEC-5 (one admin could stop the service) was Medium too. It is at the upper end: here any resident can do it. The Manager may rate it higher.
- **Fix, tried in a copy:** remove the element `@NotNull`, check for empty ids in `OneTimeChargeRules` after the size check: 40,000 ids then take **51 ms** and the tenant gets 403. In `issue`, `hash()` reads the ids before `validate`, so it must accept an empty id. Do the same in the older requests, or use one shared rule. A size limit alone is not enough: 64 KB still holds about 12,000 empty ids.

### 2.2 SEC-2 (observation O-1)
A tenant moved in on 15-Jan; a one-time bill of ₹10,000.00 was due on 07-Jan. He gets 404 for it. His February bill shows, in the app and partly in the PDF, its number, internal id, 24 days, counted to 31-Jan and the late fee.
- With the 12 % on the same bill he can work out the **due date exactly** and the **amount to within ₹5** (with no part payment). The dev notes say he never sees the amount; it is not printed, but it can be worked out.
- Title, category and description do not reach him.
- **Why Low:** same flat only, and he is billed this late fee, so F-005 AC-11.1 and AC-14.1 want it explained. It does conflict with F-005 AC-15.4 ("never sees ... a bill from before his move-in"). Monthly bills behave the same.
- **Suggestion:** for bills he may not see, one row "Earlier dues of the flat" with the amount only, decided by `BillingVisibility.canSeeBill`, in the details and the PDF.

## 3. Security tests added
`backend/src/test/java/com/hsp/billing/OneTimeSecurityTesterIT.java`: **12 tests**. Three hold today's behaviour of a finding and must be turned round with the fix: `everyEmptyFlatIdIsAnErrorOfItsOwnAlsoForATenant_recorded`, `theLateFeeBreakdownTellsATenantAboutAnEarlierCharge_recorded`, and the page-number lines of `hostileParametersOfTheLists`. The update of SEC-3 is in `theDatabaseKeepsChargesOfSocietiesApart`.

| Run | Tests | Failed |
|---|---|---|
| 15 classes with F-006 access, issue, cancel, PDF and notification tests, my class included | 92 | 0 |
| Text, e-mail and rule unit tests (4 classes) | 66 | 0 |
| CI run `51287085419` on `e68edcf`, all three jobs green: backend 680 unit and 1,157 integration (1 old skip), browser 104 | 1,941 | 0 |

My first complete run had 2 failures in 12: a wrong status name in my test, and SEC-4.

**Do the existing tests prove what they claim?** I broke the code in a copy, eight ways. Seven were caught by the tests of the developer or tester:
| Broken on purpose | Caught by |
|---|---|
| Charge id sent to residents | `OneTimeResidentIT` |
| Member left out of the request hash | `OneTimeChargeIdempotencyIT` |
| Token not compared | `OneTimeChargeIssueIT` (5 tests) |
| List and details open to every role | `BillingPermissionMatrixIT`, `OneTimeResidentIT` |
| Policy of `one_time_charge` open | `OneTimeRlsIT` |
| Earlier bills not folded for tenants | `OneTimeResidentIT` |
| Notification sent without the visibility check | Only the tester's `theDayOfMovingInIsTheBoundary`; `ChargeIssuedNotificationIT` stays green |
| Element `@NotNull` removed (the fix of SEC-1) | Only my recorded test, as intended |

## 4. Not tested
- Phone or emulator, real push. Mobile code was read only.
- No new browser test; web was read, and the browser tests run in CI.
- SEC-1 above 200 KB, and the issue request itself.
- Cancel reason: the length is checked before spaces are removed, so spaces plus one letter should pass, as for bills in F-004 (Read, not tried).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done (PASS WITH RISKS, no Critical or High), status Security done, pushed |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in). Later: B-052, what a tenant may see in a late-fee breakdown |

**Copy-paste prompt:**
> Use the **manager** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-23 14:03).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has no Critical or High finding and the plan status of F-006 is Security done. If any is false, stop and report BLOCKED.
> 4. Your task: final review and sign-off of F-006 → deliver `06-manager-review.md`, committed and pushed on the feature branch; if signed off, the pull request to `housing_society_1`.
> 5. Focus on: SEC-1 (B-051): confirm or change the rating Medium and its date; then plan B-049, B-050, B-052 to B-054. Watch out: SEC-1 is also in three endpoints that are already merged; use your own database and ports, the owner's servers may run on 8080 and 3000.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
