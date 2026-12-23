# F-006 Extra / one-time charges: Developer notes
**Author:** developer · **Date:** 2026-12-23 · **Round:** 1, complete (T-1 to T-10)

All ten tasks are done; the feature is ready for the tester.

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 Schema and engine | ✅ done | `b571d30` |
| T-2 Preview and issue API | ✅ done | `8d3d65b` |
| T-3 Dues, late fee, speed | ✅ done (tests only, no gap found in the code) | `0432298` |
| T-4 Reads | ✅ done | `312d781` |
| T-5 Cancel | ✅ done | `a9634df` |
| T-6 `CHARGE_ISSUED` | ✅ done | `3546bac` |
| T-7 Shared: API client, rules, labels, texts | ✅ done | `7a546f4` |
| T-8 Web screens | ✅ done | `493861e` |
| T-9 Mobile screens | ✅ done | `f4c9c13` |
| T-10 End tasks | ✅ done | the commit "T-10 …" after `f4c9c13` |

## 2. Files changed
- **Migration:** `V20__one_time_charges.sql` (the design's file, unchanged).
- **Backend, new in `com.hsp.billing`:** `OneTimeCharge`, `ChargeCategory`, `OneTimeChargeRepository`; `RequestKeys`, `ChargeCommand`, `OneTimeChargeRules`, `OneTimeChargePlanner`, `OneTimeChargeIssuer`, `OneTimeChargeService`, `OneTimeChargeController` (E1 to E6); DTOs `OneTimeCharge*`, `Charge*`, `CancelChargeRequest`. New in `com.hsp.common.text`: `SearchText`.
- **Backend, changed:** `ChargeService` (`IssueOrigin`, guards), `Bill`, `BillKind`, `BillLineSource`, `BillDraft`, `BillRepository`, `FlatDueRepository`, `BillingCalendar`, `BillingSettingsService`, `BillCancelService` (`cancelAll`, `cancelCharge`), `BillQueryService` and `MyBillsService` (filters, order), `BillMapper`, `PaymentViews`, `FlatAccountService`, `PaymentQueryService`, `DocumentService`, the three billing notification classes, `BillDetails`, `BillListItem`, `MyBillItem`, `OpenDue`, `DueAllocation`, error codes, audit actions, message and notification texts (en, hi, mr).
- **Shared, only what the contract and T-6 need:** `openapi.json`, `schema.d.ts`, `NOTIFICATION_TYPES`, the label `notificationType.CHARGE_ISSUED` (en, hi, mr).
- **Shared (T-7):** new `api/charges.ts`, `api/hooks/charges.ts`, `validation/charges.ts`, `format/bills.ts`; changed `format/dues.ts`, `api/billing.ts`, the billing and payment hooks (they refresh charges and dues too), `validation/billing.ts`, texts in en, hi, mr.
- **Web (T-8):** new pages `/billing/charges`, `/billing/charges/new`, `/billing/charges/[id]`; `OneTimeChargesScreen`, `OneTimeChargeFormScreen`, `ChargePreviewPanel`, `OneTimeChargeScreen`, `ChargeStatusBadge`; changed `BillingTabs`, `BillsListScreen`, `BillScreen`, `MyBillsScreen`, `CancelBillsDialog`, `FilterBar`, `/bills` (`?chargeId=`).
- **Mobile (T-9):** `BillsListScreen`, `BillScreen`, `MyBillsScreen`. My dues, payments and the inbox needed tests only.
- **End tasks (T-10):** `web/e2e/one-time-charges.spec.ts`, `loaded-texts.spec.ts`, `support.ts`, `reset.sql`, addresses in five older specs, root `README.md` (release note), `FEATURE_REGISTRY.md`.
- **`com.hsp.flat`, `com.hsp.notification`:** nothing.

## 3. Reuse
- Reused: `ChargeService`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancellationPolicy`, `ChargeCalculator`, `BillingPlanner.ruleOf`, `FlatBillingFacts`, `BillingVisibility` (unchanged), `PdfDocument`, `PageResponse`, `BillingNotificationAudience`.
- Reused in the screens: generated types, `FlatPicker`, `ListPage`, `FilterBar`, `DetailsList`, `ConfirmDialog`, `CancelBillsDialog`, `newRequestKey()`, `useListState`. New for the screens: `billLabel`, `billHeading`, `cancelTypedSchema`, charge hooks, `logIn` / `setLanguage` / `checkScreen` for browser tests.
- New reusable pieces (registry updated: yes): `ChargeService.issue(IssueOrigin, …)`, `OneTimeChargePlanner` + `OneTimeChargeIssuer`, `RequestKeys`, `BillCancelService.cancelAll`, `SearchText`, `DueAllocation.of`, test helpers `ChargesApi`, `OneTimeSupport`.

## 4. How to run and test locally
```
cd backend
./mvnw -q -Dtest=NoSuch -Dit.test='OneTime*IT,ChargeIssued*IT,MonthlyUntouchedIT' -Dsurefire.failIfNoSpecifiedTests=false verify
./mvnw -q -Dtest=NoSuch -Dit.test=OneTimeTimingIT -Dsurefire.failIfNoSpecifiedTests=false verify   # alone: it measures time
```
Test users and data: every test makes its own society; `ChargesApi.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", due))` issues a charge. In the browser: `web/e2e/seed-billing.sql` (wing BL with four flats).

```
pnpm --filter @hsp/shared exec vitest run      # shared
pnpm --filter @hsp/web exec vitest run         # web
pnpm --filter @hsp/mobile exec jest            # mobile
pnpm --filter @hsp/web e2e one-time-charges    # browser; needs the stack of web/README.md and its own database
```
Browser users of `seed-billing.sql` (login code in Mailpit): admin 9000000101; Bela Joshi 9000000702 (owner of BL-102 and BL-103); Vikram Shah 9000000703 (tenant of BL-102 since the 1st of this month); Meera Joshi 9000000704 (family member, BL-103); Asha Rao 9000000701 (owner of BL-101). BL-G01 has no owner. On other ports set `E2E_API_URL`, `E2E_WEB_URL`, `E2E_MAILPIT_URL`, `E2E_DATABASE` and `E2E_DB_CONTAINER`.

## 5. Build and test results
| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend unit | 674 | 674 | 0 | 0 |
| Backend integration, all packages, without the timing classes | 1,126 | 1,125 | 0 | 1 (`PeopleTesterIT`, skipped before F-006 too) |
| The six timing classes, run alone | 8 | 8 | 0 | 0 |
| Shared (vitest) | 530 | 530 | 0 | 0 |
| Web (vitest) | 345 | 345 | 0 | 0 |
| Mobile (jest) | 226 | 226 | 0 | 0 |
| Browser (Playwright, own stack on other ports) | 103 | 103 | 0 | 0 |

Speed, 2,000 flats, each class run alone: preview 3.6 s, issue 7.8 to 8.0 s, notification requests 7.0 % of the issue, 2,400 inbox items in 5.6 s

The backend rows are from the first run (T-1 to T-6); no backend file changed since, CI runs them again.

`pnpm format:check`, `pnpm lint`, `pnpm typecheck`, `next build`: green. `expo export` (Android and iOS): green. `housing_society_1` had not moved, so nothing was merged.

Failures on the way, all solved: 7 mobile tests ran into their 15 s limit while three suites ran at the same time, all 226 pass when run alone; one new web test had a missing import; the first full browser run was stopped with 4 failed tests, because older specs used fixed ports (section 7). After the full browser run the notification log step was added to `one-time-charges.spec.ts` and that spec was run again: passed.

CI of the backend part: run `51233311868` on `3546bac`, all green. The push of T-7 (`7a546f4`, run `51258436075`) was red: one unused variable in a new test; fixed in T-8. All code of T-1 to T-10: run `51266180312` on `7932019`, backend, frontend and e2e green.

## 6. Deviations from the design and old tests changed
### 6.1 Deviations
1. **`validation.decimals` is not added.** The existing `validation.money` ("at most 2 decimals") says the same. T-7 uses `validation.money` too.
2. **Field errors of the issue call (E3) start with `charge.`** (`charge.title`), because the form is nested there; the preview (E2) has no prefix. The web form must strip it.
3. **A selected flat that is gone at issue time gives `CHARGE_PREVIEW_STALE`,** not a field error (E-7, AC-2.6: preview again).
4. **Lengths of title and description are checked after trimming in `OneTimeChargeRules`,** not by `@Size` on the DTO, so spaces around a text never count.
5. **The five error codes with their backend texts came in T-1** (the entity needs one of them). The `errors.<CODE>` texts in the shared locale files stay with T-7.
6. **E4 answers with the existing `PageResponse`,** not with a new `OneTimeChargePage`: the JSON is the same, the name in the contract is `PageResponseOneTimeChargeListItem`.
7. **`SearchText.contains` is new in `com.hsp.common.text`.** The same escape line was already in five places and would have been copied again. Billing uses it now; `com.hsp.flat` and `com.hsp.people` still have their own copies, because the flat module must not change in this feature.
8. **`OneTimeTimingIT` has two test methods:** preview and issue are measured in one society (design name `.preview` and `.issue`), the notifications in `.issueWithNotifications`.

9. **`billHeading`** was added next to the designed `billLabel`, because web and mobile need the same heading.
10. **Two old texts changed:** the column "Month" of the bills list is "Month / charge", and the dialog of "Cancel all bills of a month" says that one-time bills stay.
11. **`CancelBillsDialog`:** the property `typedLabel` became `typed={{ label, schema }}`, so one dialog serves the month and the whole charge.
12. **The result of an issue** is shown in place of the form (count, total, link to the charge, "New one-time charge"), not on a page of its own.
13. **AC-7.8:** the settings screen (S-36) shows categories, not single types, so `CHARGE_ISSUED` is there only through its category "Bills & payments". Its label shows in the log (S-39).

### 6.2 Old tests changed on purpose (design 9.4). None was removed, disabled or loosened
| Test | Change | Why |
|---|---|---|
| `RlsInventoryIT` | table `one_time_charge` added | new table |
| `HealthAndFlywayIT` | version 20 and the table | new migration |
| `BillingEntitiesIT` | `latestMonth(BillKind.MONTHLY)` | the method has a parameter now; same assertion |
| `BillingPermissionMatrixIT` | six rows for E1 to E6 | new endpoints |
| `LedgerRandomIT` | new steps issue, cancel bill, cancel charge; 220 steps a round instead of 160, so the old steps keep their number | AC-3.4 |
| `BillingCalendarTest`, `DuesReminderIT`, `ReceiptPdfIT`, `NoScientificNotationIT`, `MoneyTextsHostileTest` | cases added only | new behaviour |
| Web `BillingGuards`, `BillsListScreen`, `BillScreen`, `MyBillsScreen`, `MyDuesScreen`, `PaymentScreen`; mobile twins and `InboxItemScreen` | cases added only | new screens and one-time bills |
| `loaded-texts.spec.ts` | two more pages | AC-8.6 |
| `dev-f010-end.spec.ts` | its helpers moved to `support.ts` | reused; same checks |
| `auth`, `explore`, `fixround`, `fixround-tester`, `tester-f010-e` specs | fixed `localhost` addresses replaced by `API` and `WEB`; same defaults, no assertion changed | on other ports they called the backend on 8080, see section 7 |
No test that asserts the default order of a bills list had to change (R-2).

## 7. Known limitations and what I am least sure about
- The breakdown of a late fee on a monthly bill names the late bill by its **number**. A tenant can therefore see the number (never the title or amount due) of a one-time bill from before his move-in, exactly as today for monthly bills. No rule was changed; the security tester may want to look at it.
- The PDF of a cancelled one-time bill has no "Paid" and "Outstanding" rows, as for a monthly bill.
- On a phone (390 px) the last column of My bills and My dues needs a sideways swipe inside the table, as before F-006. The page itself does not scroll sideways.
- Month names stay English in Hindi and Marathi ("December 2026"), as before.
- Mobile was tested with unit tests and `expo export`, not on a device or emulator.
- **Incident in this run:** my first full browser run used other ports, but `explore.spec.ts` and `fixround-tester.spec.ts` had the address `localhost:8080` built in, where the product owner's own backend was running. It got a few login-code requests for the invented number 9000000206 (the second one or a later one was refused with 429) and one refused login. At most a few login-code rows and mails for that number can be left there; no SQL ran on that database and nothing there was cleaned up. The run was stopped and the specs were corrected.
- Least sure about: the wording in Hindi and Marathi, and the form when the server answers with an unexpected error (the preview stays open and the same key is used again).
- Hindi and Marathi texts are drafts like the earlier ones; "charge" is शुल्क.

## 8. Self-verification
58 of 58 ACs are complete.

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ✅ | `OneTimeChargePreviewIT.defaults`; `OneTimeChargeFormScreen.test` "starts with the dates of the server" |
| AC-1.2 | ✅ | `OneTimeChargePreviewIT.previewSavesNothing`; `OneTimeChargeFormScreen.test` "previews every flat with its basis"; e2e (no row in the table) |
| AC-1.3 | ✅ | `OneTimeChargeRulesTest`, `OneTimeChargePreviewIT.fieldErrors`; `charges.test.ts`; `OneTimeChargeFormScreen.test` "shows an error on each wrong field" |
| AC-1.4 | ✅ | `OneTimeChargePlannerTest.amounts` |
| AC-1.5 | ✅ | `OneTimeChargePreviewIT.allFlatsAndSelected`; `OneTimeChargeFormScreen.test` "chooses flats with the flat chooser"; e2e (owner not recorded, two chosen flats) |
| AC-1.6 | ✅ | `OneTimeChargePlannerTest.outOfRange`, `OneTimeChargePreviewIT.tooLargeNamesFlat` |
| AC-1.7 | ✅ | `OneTimeTimingIT.twoThousandFlatsPreviewIn30SecondsAndIssueIn60`: preview 3.6 s (limit 30 s) |
| AC-2.1 | ✅ | `OneTimeChargeIssueIT.issue`; `OneTimeChargeFormScreen.test` "issues what was previewed after a confirm"; e2e |
| AC-2.2 | ✅ | `OneTimeChargeIssueIT.billKeepsItsCopy` |
| AC-2.3 | ✅ | `OneTimeChargeIssueIT.failureSavesNothing` |
| AC-2.4 | ✅ | `OneTimeChargeIdempotencyIT` (5), `OneTimeChargeConcurrencyIT.sameRequestTwice`; `OneTimeChargeFormScreen.test` (same key after busy and after a lost connection; one call while it runs) |
| AC-2.5 | ✅ | `OneTimeChargeConcurrencyIT.withBillRun`, `.withAutoRun`, `.withAPayment`, `.busyKeepsNothing` |
| AC-2.6 | ✅ | `OneTimeChargeIssueIT.staleAfterFlatDeleted`, `.staleAfterFlatAdded`, `.staleAfterAreaChanged`; `OneTimeChargeFormScreen.test` "when the flats changed" |
| AC-2.7 | ✅ | `MonthlyUntouchedIT.monthlyBillStillMade`, `OneTimeChargeIssueIT.secondChargeSameFlat` |
| AC-2.8 | ✅ | `OneTimeTimingIT`: issue 7.8 s (limit 60 s), notifications included |
| AC-3.1 | ✅ | `OneTimeDuesIT.opensDue`, `.overdueFromDayAfter` |
| AC-3.2 | ✅ | `OneTimeDuesIT.advancePaysBill` |
| AC-3.3 | ✅ | `OneTimeDuesIT.allocationOrder` |
| AC-3.4 | ✅ | `LedgerRandomIT` with the steps "issue a charge", "cancel a one-time bill" and "cancel the whole charge" |
| AC-3.5 | ✅ | `OneTimeLateFeeIT.chargedOnNextMonthlyBill` (₹78.90 for 24 days), `.aFixedLateFeeIsChargedOnce`, `.noRuleWhenOff`, `.noRuleWithoutSettings` |
| AC-3.6 | ✅ | `OneTimeEngineIT.noLateFeeOnOneTimeBill`, `OneTimeLateFeeIT.waiverOnHolder` |
| AC-3.7 | ✅ | `DuesReminderIT.countsOneTimeBill` (by hand and by the job) |
| AC-3.8 | ✅ | `OneTimeBillsQueryIT.paymentRowHasTitle`, `ReceiptPdfIT.oneTimeRow`; `dues.test.ts`; `PaymentScreen.test` (web), `PaymentsScreens.test` (mobile); e2e receipt |
| AC-4.1 | ✅ | `OneTimeChargeQueryIT.list`; `OneTimeChargesScreen.test`; e2e S-42 |
| AC-4.2 | ✅ | `OneTimeChargeQueryIT.details`; `OneTimeChargeScreen.test`, `BillsListScreen.test` (chip); e2e |
| AC-4.3 | ✅ | `OneTimeBillsQueryIT.kindFilterAndSummary`; `BillsListScreen.test` (web, mobile); e2e |
| AC-4.4 | ✅ | `OneTimeBillsQueryIT.details`; `BillScreen.test` (web, mobile); e2e S-25 |
| AC-5.1 | ✅ | `OneTimeCancelIT.cancelOneBill`; `BillScreen.test`; e2e (BL-G01 cancelled) |
| AC-5.2 | ✅ | `OneTimeCancelIT.paidDirectlyRefused`, `.paidFromAdvanceAllowed` |
| AC-5.3 | ✅ | `OneTimeCancelIT.cancelWholeCharge`, `.audit`; `OneTimeChargeScreen.test`; e2e |
| AC-5.4 | ✅ | `OneTimeCancelIT.wholeChargeRefusedNamesBill` |
| AC-5.5 | ✅ | `OneTimeCancelIT.cancelledStaysCancelled` (PUT, PATCH and DELETE refused) |
| AC-5.6 | ✅ | `OneTimeCancelIT.monthCancelKeepsOneTime`, `.chargeCancelKeepsOthers` |
| AC-5.7 | ✅ | `OneTimeCancelIT.lateFeeElsewhereShown`; `BillScreen.test` "the cancel dialog says how to correct it" |
| AC-5.8 | ✅ | `OneTimeCancelIT.busyRefused` |
| AC-6.1 | ✅ | `OneTimeResidentIT.ownerList`; `MyBillsScreen.test` (web, mobile); e2e |
| AC-6.2 | ✅ | `OneTimeResidentIT.tenantFromMoveIn`, `.earlierBillFoldedWithoutTitle` |
| AC-6.3 | ✅ | `OneTimeResidentIT.myDues`; `MyDuesScreen.test` (web), `MyDuesAndPdf.test` (mobile); e2e |
| AC-6.4 | ✅ | `OneTimeBillPdfIT` (content, cancelled, hostileText, devanagari); `BillScreen.test` (web, mobile), resident view; e2e |
| AC-6.5 | ✅ | `OneTimeResidentIT.notFoundCases`, `.familyMemberRefused`; no menu item for family: existing guard, checked again in T-8 |
| AC-6.6 | ✅ | `OneTimeResidentIT`: owner with a date, owner without a date, tenant |
| AC-7.1 | ✅ | `ChargeIssuedNotificationIT.oncePerBill` (inbox, push, e-mail; en, hi, mr) |
| AC-7.2 | ✅ | `ChargeIssuedNotificationIT.openAfterCancel`, `.cancelSendsNothing`; `InboxItemScreen.test` (mobile); e2e: the owner opens the bill from her inbox |
| AC-7.3 | ✅ | `ChargeIssuedNotificationIT.recipients` |
| AC-7.4 | ✅ | `ChargeIssuedNotificationIT.exactlyOneType` |
| AC-7.5 | ✅ | `ChargeIssuedNotificationIT.rollbackAndRepeat` |
| AC-7.6 | ✅ | `MoneyTextsHostileTest.chargeTitle` (en, hi, mr), `ChargeIssuedNotificationIT.titleAsTyped` |
| AC-7.7 | ✅ | `OneTimeTimingIT.issueWithNotifications`: the requests add 7.0 % (limit 20 %), 2,400 inbox items in 5.6 s |
| AC-7.8 | ✅ | type and labels in shared (en, hi, mr), template start check; e2e: the notification log shows and filters the type in en, hi and mr; settings: see 6.1 item 13 |
| AC-8.1 | ✅ | `RlsInventoryIT` |
| AC-8.2 | ✅ | `OneTimeRlsIT`, `OneTimeChargeQueryIT.otherSocietyNotFound` |
| AC-8.3 | ✅ | `BillingPermissionMatrixIT` (E1 to E6 for every role); `BillingGuards.test` (pages and tab, no call made), `OneTimeChargesScreen.test`, `OneTimeChargeScreen.test`; e2e (tenant, family member) |
| AC-8.4 | ✅ | `OneTimeChargeIssueIT.audit`, `OneTimeCancelIT.audit` |
| AC-8.5 | ✅ | `NoScientificNotationIT`, `OneTimeChargeIssueIT.logsHoldNoText` |
| AC-8.6 | ✅ | `I18nTranslationsTest`; shared i18n key and placeholder test; `loaded-texts.spec.ts` (hi, mr); screenshots in en, hi, mr |
| AC-8.7 | ✅ | `MonthlyUntouchedIT` (6) |
| AC-8.8 | ✅ | `OneTimeDuesIT.flatWithOneTimeBillNotDeleted` |
| AC-8.9 | ✅ | Every old billing test is green; full web, mobile and e2e suites (section 5); changed tests in 6.2 |
| T-1 | ✅ | `OneTimeEngineIT`, `OneTimeRlsIT`, `BillingCalendarTest`, V20 in `HealthAndFlywayIT` |
| T-2 | ✅ | `OneTimeChargeRulesTest`, `OneTimeChargePlannerTest`, `OneTimeChargePreviewIT`, `OneTimeChargeIssueIT`, `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT`, `MonthlyUntouchedIT` |
| T-3 | ✅ | `OneTimeDuesIT`, `OneTimeLateFeeIT`, `LedgerRandomIT`, `DuesReminderIT`, `OneTimeTimingIT` |
| T-4 | ✅ | `OneTimeChargeQueryIT`, `OneTimeBillsQueryIT`, `OneTimeResidentIT`, `OneTimeBillPdfIT`, `ReceiptPdfIT` |
| T-5 | ✅ | `OneTimeCancelIT`, `BillCancelIT` unchanged |
| T-6 | ✅ | `ChargeIssuedNotificationIT`, `MoneyTextsHostileTest`, `OneTimeTimingIT.issueWithNotifications` |
| T-7 | ✅ | `charges.test.tsx`, `charges.test.ts`, `bills.test.ts`, `dues.test.ts`, i18n key test |
| T-8 | ✅ | `OneTimeCharge*.test.tsx`, `BillingGuards.test`, bill and dues screen tests, `next build` |
| T-9 | ✅ | mobile bill, dues, payment and inbox screen tests, `expo export` |
| T-10 | ✅ | `one-time-charges.spec.ts`, screenshots, registry, README, this file |

### Self-check list
1. **Every viewer:** `OneTimeResidentIT` for owner with a date, owner without a date, tenant, former owner, owner of another flat, family member and a person of another society; committee in `OneTimeBillsQueryIT`; JSON, PDF and receipt. Push, e-mail and inbox: `ChargeIssuedNotificationIT.recipients`. `oneTimeChargeId` is null for every resident.
2. **Traps 1 to 16 (design 9.3):** 1, 2, 3, 13, 15: `OneTimeEngineIT`, guard rails; 4: `OneTimeLateFeeIT`; 5: `.noRuleWithoutSettings`, `MonthlyUntouchedIT`; 6, 7: `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT`; 9: `OneTimeEngineIT`; 10: `.exactlyOneType`; 11: `OneTimeBillPdfIT`; 12, 16: test helpers; 14: `OneTimeResidentIT.ownerList`. 8 (the key belongs to the form): `OneTimeChargeFormScreen.test`.
3. **Refinements R-1 to R-7** checked against the permission table: no contradiction.
4. **Inputs:** on the form `charges.test.ts`; a title with HTML is shown as typed in unit tests and in the browser. Backend: exponent, negative, three decimals, empty, control characters, HTML: `NoScientificNotationIT`, `OneTimeChargePreviewIT.fieldErrors`, `OneTimeChargeRulesTest`, `OneTimeBillPdfIT.hostileText`.
5. **Screens:** `screenshots-dev/F006-*`, taken by `one-time-charges.spec.ts` at 1280 and 390 px; the spec also checks that no raw text key shows and the page does not scroll sideways. In en, hi and mr: S-42 list, S-43 form, S-44 details and cancelled charge, S-24 bills of a charge, S-25 bill (committee and resident), S-26 My bills, S-33 My dues, S-39 log. In en: S-43 errors, flats and preview, S-31 payment, S-44 cancel refused. Mobile screens: unit tests only.
6. **Nothing weakened:** see 6.2.
7. **Clean push:** see section 5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-1 to T-10 done, `03-dev-notes.md` complete, status Dev done, pushed, CI green |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `03-dev-notes.md` (sections 4 to 8) → `02-design.md` (sections 3, 9 and 12) → the latest note in `HANDOFF.md` (developer → tester, 2026-12-23 11:58).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-1 to T-10 done and the plan status of F-006 is Dev done. If any is false, stop and report BLOCKED.
> 4. Your task: test all 58 acceptance criteria on backend, web and mobile → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who sees what (owner with and without a date, tenant, family member, former owner), the request key of the form after "Billing is busy", a lost connection and an unexpected server error, cancel of one bill and of a whole charge with payments, late fee on the next monthly bill, Hindi and Marathi texts. Reuse: `ChargesApi`, `OneTimeSupport`, `web/e2e/one-time-charges.spec.ts`, `seed-billing.sql`, `logIn`, `checkScreen`. Watch out: use your own database and ports; the owner's local backend may run on 8080; in browser tests use `API` and `WEB`, never a fixed address; run timing tests alone.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
