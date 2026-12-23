# F-006 Extra / one-time charges: Developer notes
**Author:** developer · **Date:** 2026-12-23 · **Round:** 1, backend only (T-1 to T-6)

T-7 (shared), T-8 (web), T-9 (mobile) and T-10 (end tasks) are for the next developer run. The feature is **not** ready for the tester yet.

## 1. Task checklist
| Task | Status | Commit |
|---|---|---|
| T-1 Schema and engine | ✅ done | `b571d30` |
| T-2 Preview and issue API | ✅ done | `8d3d65b` |
| T-3 Dues, late fee, speed | ✅ done (tests only, no gap found in the code) | `0432298` |
| T-4 Reads | ✅ done | `312d781` |
| T-5 Cancel | ✅ done | `a9634df` |
| T-6 `CHARGE_ISSUED` | ✅ done | `3546bac` |
| T-7 to T-10 | not started | |

## 2. Files changed
- **Migration:** `V20__one_time_charges.sql` (the design's file, unchanged).
- **Backend, new in `com.hsp.billing`:** `OneTimeCharge`, `ChargeCategory`, `OneTimeChargeRepository`; `RequestKeys`, `ChargeCommand`, `OneTimeChargeRules`, `OneTimeChargePlanner`, `OneTimeChargeIssuer`, `OneTimeChargeService`, `OneTimeChargeController` (E1 to E6); DTOs `OneTimeCharge*`, `Charge*`, `CancelChargeRequest`. New in `com.hsp.common.text`: `SearchText`.
- **Backend, changed:** `ChargeService` (`IssueOrigin`, guards), `Bill`, `BillKind`, `BillLineSource`, `BillDraft`, `BillRepository`, `FlatDueRepository`, `BillingCalendar`, `BillingSettingsService`, `BillCancelService` (`cancelAll`, `cancelCharge`), `BillQueryService` and `MyBillsService` (filters, order), `BillMapper`, `PaymentViews`, `FlatAccountService`, `PaymentQueryService`, `DocumentService`, the three billing notification classes, `BillDetails`, `BillListItem`, `MyBillItem`, `OpenDue`, `DueAllocation`, error codes, audit actions, message and notification texts (en, hi, mr).
- **Shared, only what the contract and T-6 need:** `openapi.json`, `schema.d.ts`, `NOTIFICATION_TYPES`, the label `notificationType.CHARGE_ISSUED` (en, hi, mr).
- **Web, mobile:** nothing. **`com.hsp.flat`, `com.hsp.notification`:** nothing.

## 3. Reuse
- Reused: `ChargeService`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancellationPolicy`, `ChargeCalculator`, `BillingPlanner.ruleOf`, `FlatBillingFacts`, `BillingVisibility` (unchanged), `PdfDocument`, `PageResponse`, `BillingNotificationAudience`.
- New reusable pieces (registry updated: yes): `ChargeService.issue(IssueOrigin, …)`, `OneTimeChargePlanner` + `OneTimeChargeIssuer`, `RequestKeys`, `BillCancelService.cancelAll`, `SearchText`, `DueAllocation.of`, test helpers `ChargesApi`, `OneTimeSupport`.

## 4. How to run and test locally
```
cd backend
./mvnw -q -Dtest=NoSuch -Dit.test='OneTime*IT,ChargeIssued*IT,MonthlyUntouchedIT' -Dsurefire.failIfNoSpecifiedTests=false verify
./mvnw -q -Dtest=NoSuch -Dit.test=OneTimeTimingIT -Dsurefire.failIfNoSpecifiedTests=false verify   # alone: it measures time
```
Test users and data: every test makes its own society; `ChargesApi.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", due))` issues a charge. There is no browser seed yet (T-10).

## 5. Build and test results
| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend unit | 674 | 674 | 0 | 0 |
| Backend integration, all packages, without the timing classes | 1,126 | 1,125 | 0 | 1 (`PeopleTesterIT`, skipped before F-006 too) |
| The six timing classes, run alone | 8 | 8 | 0 | 0 |

Speed, 2,000 flats, each class run alone: preview 3.6 s, issue 7.8 to 8.0 s, notification requests 7.0 % of the issue, 2,400 inbox items in 5.6 s

`pnpm format:check`, `pnpm lint`, `pnpm typecheck`: green. Shared, web and mobile unit tests ran in CI only (frontend job green); this run changed no screen.

CI: run `51233311868` on `3546bac` (all code of T-1 to T-6): backend, frontend and e2e (102 browser tests) green.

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

### 6.2 Old tests changed on purpose (design 9.4). None was removed, disabled or loosened
| Test | Change | Why |
|---|---|---|
| `RlsInventoryIT` | table `one_time_charge` added | new table |
| `HealthAndFlywayIT` | version 20 and the table | new migration |
| `BillingEntitiesIT` | `latestMonth(BillKind.MONTHLY)` | the method has a parameter now; same assertion |
| `BillingPermissionMatrixIT` | six rows for E1 to E6 | new endpoints |
| `LedgerRandomIT` | new steps issue, cancel bill, cancel charge; 220 steps a round instead of 160, so the old steps keep their number | AC-3.4 |
| `BillingCalendarTest`, `DuesReminderIT`, `ReceiptPdfIT`, `NoScientificNotationIT`, `MoneyTextsHostileTest` | cases added only | new behaviour |
No test that asserts the default order of a bills list had to change (R-2).

## 7. Known limitations and what I am least sure about
- The breakdown of a late fee on a monthly bill names the late bill by its **number**. A tenant can therefore see the number (never the title or amount due) of a one-time bill from before his move-in, exactly as today for monthly bills. No rule was changed; the security tester may want to look at it.
- The PDF of a cancelled one-time bill has no "Paid" and "Outstanding" rows, as for a monthly bill.
- `web/e2e/reset.sql` does not delete `one_time_charge` yet (T-10). No browser test creates a charge today.
- Hindi and Marathi texts are drafts like the earlier ones; "charge" is शुल्क.

## 8. Self-verification
35 of 58 ACs are complete in this run, 23 are proven in the backend and wait for their screen or shared part (T-7 to T-10).

| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ⚠️ backend ✅ | `OneTimeChargePreviewIT.defaults`; form screen: T-8 |
| AC-1.2 | ⚠️ backend ✅ | `OneTimeChargePreviewIT.previewSavesNothing`; screen: T-8 |
| AC-1.3 | ⚠️ backend ✅ | `OneTimeChargeRulesTest`, `OneTimeChargePreviewIT.fieldErrors`; shared rules: T-7 |
| AC-1.4 | ✅ | `OneTimeChargePlannerTest.amounts` |
| AC-1.5 | ⚠️ backend ✅ | `OneTimeChargePreviewIT.allFlatsAndSelected`; `FlatPicker` on the screen: T-8 |
| AC-1.6 | ✅ | `OneTimeChargePlannerTest.outOfRange`, `OneTimeChargePreviewIT.tooLargeNamesFlat` |
| AC-1.7 | ✅ | `OneTimeTimingIT.twoThousandFlatsPreviewIn30SecondsAndIssueIn60`: preview 3.6 s (limit 30 s) |
| AC-2.1 | ⚠️ backend ✅ | `OneTimeChargeIssueIT.issue`; screen: T-8 |
| AC-2.2 | ✅ | `OneTimeChargeIssueIT.billKeepsItsCopy` |
| AC-2.3 | ✅ | `OneTimeChargeIssueIT.failureSavesNothing` |
| AC-2.4 | ⚠️ backend ✅ | `OneTimeChargeIdempotencyIT` (5), `OneTimeChargeConcurrencyIT.sameRequestTwice`; the form keeps its key: T-8 |
| AC-2.5 | ✅ | `OneTimeChargeConcurrencyIT.withBillRun`, `.withAutoRun`, `.withAPayment`, `.busyKeepsNothing` |
| AC-2.6 | ⚠️ backend ✅ | `OneTimeChargeIssueIT.staleAfterFlatDeleted`, `.staleAfterFlatAdded`, `.staleAfterAreaChanged`; "Preview again" on the screen: T-8 |
| AC-2.7 | ✅ | `MonthlyUntouchedIT.monthlyBillStillMade`, `OneTimeChargeIssueIT.secondChargeSameFlat` |
| AC-2.8 | ✅ | `OneTimeTimingIT`: issue 7.8 s (limit 60 s), notifications included |
| AC-3.1 | ✅ | `OneTimeDuesIT.opensDue`, `.overdueFromDayAfter` |
| AC-3.2 | ✅ | `OneTimeDuesIT.advancePaysBill` |
| AC-3.3 | ✅ | `OneTimeDuesIT.allocationOrder` |
| AC-3.4 | ✅ | `LedgerRandomIT` with the steps "issue a charge", "cancel a one-time bill" and "cancel the whole charge" |
| AC-3.5 | ✅ | `OneTimeLateFeeIT.chargedOnNextMonthlyBill` (₹78.90 for 24 days), `.aFixedLateFeeIsChargedOnce`, `.noRuleWhenOff`, `.noRuleWithoutSettings` |
| AC-3.6 | ✅ | `OneTimeEngineIT.noLateFeeOnOneTimeBill`, `OneTimeLateFeeIT.waiverOnHolder` |
| AC-3.7 | ✅ | `DuesReminderIT.countsOneTimeBill` (by hand and by the job) |
| AC-3.8 | ⚠️ backend ✅ | `OneTimeBillsQueryIT.paymentRowHasTitle`, `ReceiptPdfIT.oneTimeRow`; `dueLabel` in shared: T-7 |
| AC-4.1 | ⚠️ backend ✅ | `OneTimeChargeQueryIT.list`; S-42: T-8 |
| AC-4.2 | ⚠️ backend ✅ | `OneTimeChargeQueryIT.details`; S-44: T-8 |
| AC-4.3 | ⚠️ backend ✅ | `OneTimeBillsQueryIT.kindFilterAndSummary`; S-24: T-8, T-9 |
| AC-4.4 | ⚠️ backend ✅ | `OneTimeBillsQueryIT.details`; S-25: T-8, T-9 |
| AC-5.1 | ⚠️ backend ✅ | `OneTimeCancelIT.cancelOneBill`; S-25: T-8 |
| AC-5.2 | ✅ | `OneTimeCancelIT.paidDirectlyRefused`, `.paidFromAdvanceAllowed` |
| AC-5.3 | ⚠️ backend ✅ | `OneTimeCancelIT.cancelWholeCharge`, `.audit`; S-44: T-8 |
| AC-5.4 | ✅ | `OneTimeCancelIT.wholeChargeRefusedNamesBill` |
| AC-5.5 | ✅ | `OneTimeCancelIT.cancelledStaysCancelled` (PUT, PATCH and DELETE refused) |
| AC-5.6 | ✅ | `OneTimeCancelIT.monthCancelKeepsOneTime`, `.chargeCancelKeepsOthers` |
| AC-5.7 | ⚠️ backend ✅ | `OneTimeCancelIT.lateFeeElsewhereShown`; the dialog: T-8 |
| AC-5.8 | ✅ | `OneTimeCancelIT.busyRefused` |
| AC-6.1 | ⚠️ backend ✅ | `OneTimeResidentIT.ownerList`; S-26: T-8, T-9 |
| AC-6.2 | ✅ | `OneTimeResidentIT.tenantFromMoveIn`, `.earlierBillFoldedWithoutTitle` |
| AC-6.3 | ⚠️ backend ✅ | `OneTimeResidentIT.myDues`; S-33: T-8, T-9 |
| AC-6.4 | ⚠️ backend ✅ | `OneTimeBillPdfIT` (content, cancelled, hostileText, devanagari); screens: T-8, T-9 |
| AC-6.5 | ✅ | `OneTimeResidentIT.notFoundCases`, `.familyMemberRefused`; no menu item for family: existing guard, checked again in T-8 |
| AC-6.6 | ✅ | `OneTimeResidentIT`: owner with a date, owner without a date, tenant |
| AC-7.1 | ✅ | `ChargeIssuedNotificationIT.oncePerBill` (inbox, push, e-mail; en, hi, mr) |
| AC-7.2 | ⚠️ backend ✅ | `ChargeIssuedNotificationIT.openAfterCancel`, `.cancelSendsNothing`; the phone opens the bill: T-9 |
| AC-7.3 | ✅ | `ChargeIssuedNotificationIT.recipients` |
| AC-7.4 | ✅ | `ChargeIssuedNotificationIT.exactlyOneType` |
| AC-7.5 | ✅ | `ChargeIssuedNotificationIT.rollbackAndRepeat` |
| AC-7.6 | ✅ | `MoneyTextsHostileTest.chargeTitle` (en, hi, mr), `ChargeIssuedNotificationIT.titleAsTyped` |
| AC-7.7 | ✅ | `OneTimeTimingIT.issueWithNotifications`: the requests add 7.0 % (limit 20 %), 2,400 inbox items in 5.6 s |
| AC-7.8 | ⚠️ backend ✅ | Type and labels in shared (en, hi, mr), template start check; the screens show it without a change, to be seen in T-8 |
| AC-8.1 | ✅ | `RlsInventoryIT` |
| AC-8.2 | ✅ | `OneTimeRlsIT`, `OneTimeChargeQueryIT.otherSocietyNotFound` |
| AC-8.3 | ⚠️ backend ✅ | `BillingPermissionMatrixIT` (E1 to E6 for every role); menu and page guards: T-8 |
| AC-8.4 | ✅ | `OneTimeChargeIssueIT.audit`, `OneTimeCancelIT.audit` |
| AC-8.5 | ✅ | `NoScientificNotationIT`, `OneTimeChargeIssueIT.logsHoldNoText` |
| AC-8.6 | ⚠️ backend ✅ | `I18nTranslationsTest`; `errors.*` and screen texts: T-7 |
| AC-8.7 | ✅ | `MonthlyUntouchedIT` (6) |
| AC-8.8 | ✅ | `OneTimeDuesIT.flatWithOneTimeBillNotDeleted` |
| AC-8.9 | ⚠️ backend ✅ | Every old billing test is green; the changed ones are listed in section 6.2. The web and mobile tests again after T-8, T-9 |
| T-1 | ✅ | `OneTimeEngineIT`, `OneTimeRlsIT`, `BillingCalendarTest`, V20 in `HealthAndFlywayIT` |
| T-2 | ✅ | `OneTimeChargeRulesTest`, `OneTimeChargePlannerTest`, `OneTimeChargePreviewIT`, `OneTimeChargeIssueIT`, `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT`, `MonthlyUntouchedIT` |
| T-3 | ✅ | `OneTimeDuesIT`, `OneTimeLateFeeIT`, `LedgerRandomIT`, `DuesReminderIT`, `OneTimeTimingIT` |
| T-4 | ✅ | `OneTimeChargeQueryIT`, `OneTimeBillsQueryIT`, `OneTimeResidentIT`, `OneTimeBillPdfIT`, `ReceiptPdfIT` |
| T-5 | ✅ | `OneTimeCancelIT`, `BillCancelIT` unchanged |
| T-6 | ✅ | `ChargeIssuedNotificationIT`, `MoneyTextsHostileTest`, `OneTimeTimingIT.issueWithNotifications` |
| T-7 to T-10 | ❌ not started | next developer run |

### Self-check list
1. **Every viewer:** `OneTimeResidentIT` for owner with a date, owner without a date, tenant, former owner, owner of another flat, family member and a person of another society; committee in `OneTimeBillsQueryIT`; JSON, PDF and receipt. Push, e-mail and inbox: `ChargeIssuedNotificationIT.recipients`. `oneTimeChargeId` is null for every resident.
2. **Traps 1 to 16 (design 9.3):** 1, 2, 3, 13, 15: `OneTimeEngineIT`, guard rails; 4: `OneTimeLateFeeIT`; 5: `.noRuleWithoutSettings`, `MonthlyUntouchedIT`; 6, 7: `OneTimeChargeIdempotencyIT`, `OneTimeChargeConcurrencyIT`; 9: `OneTimeEngineIT`; 10: `.exactlyOneType`; 11: `OneTimeBillPdfIT`; 12, 16: test helpers; 14: `OneTimeResidentIT.ownerList`. Trap 8 belongs to the form (T-8).
3. **Refinements R-1 to R-7** checked against the permission table: no contradiction.
4. **Inputs:** exponent, negative, three decimals, empty, control characters, HTML: `NoScientificNotationIT`, `OneTimeChargePreviewIT.fieldErrors`, `OneTimeChargeRulesTest`, `OneTimeBillPdfIT.hostileText`.
5. **Screens:** not in this run (T-8, T-9).
6. **Nothing weakened:** see 6.2.
7. **Clean push:** see section 5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the backend (T-1 to T-6) is built, tested and pushed; `openapi.json` and `schema.d.ts` are current; `03-dev-notes.md` exists; no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 are built on their defaults; look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`), **T-7 to T-10 only**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/03-dev-notes.md` (sections 6, 7 and 8 first) → `02-design.md` (sections 6, 9 and 12) → `01-requirements.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer, 2026-12-23).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` shows T-1 to T-6 done and the plan status of F-006 is In development. If any is false, stop and report BLOCKED.
> 4. Your task: build T-7 shared → T-8 web → T-9 mobile → T-10 end tasks, one commit per task, with the tests of design section 12 → complete `03-dev-notes.md` (58-row table, screens, end-to-end results) and set the plan status to Dev done, committed and pushed on the feature branch.
> 5. Focus on: the ⚠️ rows of `03-dev-notes.md` section 8. Reuse: the generated types in `packages/shared/api/schema.d.ts`, `FlatPicker`, `ListPage`, `CancelBillsDialog`, `dueLabel`, `newRequestKey()`. Watch out: a one-time bill has a title and no month (never print an empty month); field errors of the issue call start with `charge.`; the money format key is `validation.money`; keep the request key after `BILLING_BUSY` or a lost connection; `web/e2e/reset.sql` must delete `one_time_charge` after `bill`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: tester).
