# F-010 Notification service: Test report (slice A, core and inbox)
**Author:** tester · **Date:** 2026-12-21 · **Build/commit:** `7b83f2d` (CI run 50740281209 green) + tester tests · **Round:** 1, slice A only (T-A1 to T-A8)
## Verdict: slice A round 1 FAIL (BUG-1 Major), round 2 PASS (section 9). Slices B to D: round 3 FAIL (BUG-2, BUG-3 Major; section 10), round 4 re-check PASS (BUG-2 to BUG-5 closed; section 11). Slice E: round 5 FAIL (BUG-6 Major, AC-1.6 at about 6,000 Recipients; section 12), round 6 re-check PASS (BUG-6 closed; section 13). T-END: round 7 re-check FAIL (every T-END item passes, but BUG-7 Major: `NotificationTimingTesterIT` failed on CI without a code change, 64.0 s > 60 s, so the B-047 trigger fired; section 14); round 8 re-check PASS (BUG-7 closed: CI inbox 4.3 to 4.7 s for 6,000; section 15)
One Major defect (BUG-1, AC-3.1: a NUL character in a Value breaks the request and aborts the caller's transaction). Everything else in slice A passes. Slices B to E are not built; their ACs are not reported.

## 1. AC coverage (slice A, 38 ACs of dev notes 8.1)
Result counts: **35 ✅ verified, 2 ⚠️ (AC-4.6, AC-8.6, partial by design, as the developer said), 1 ❌ (AC-3.1)**. (Dev notes count AC-3.1 ✅; the NUL case shows it is not.)
| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 one Notification per Recipient | dev `NotificationProcessingIT`; TC-1.1-T `twoWorkersOnRequestsWithSeveralRecipients` (60 requests x 3 Recipients, 3 workers: 180 Notifications, none twice, each push sent once) | API | ✅ | run |
| 1.2 rollback leaves nothing | dev tests; TC-1.2-T `rolledBackBatchLeavesNothingAndKeysStayFree` (batch of 2 rolled back: no request, nothing processed, key reusable) | API | ✅ | run |
| 1.3 same key = one | dev tests; TC-1.3-T `sameKeyFromParallelTransactionsIsOneNotification` (8 parallel transactions, 5 rounds: exactly one creator, one Notification, one inbox item, one push) | API | ✅ | run |
| 1.4 template error | dev `brokenTemplateKeeps...` | API | ✅ | read + run |
| 1.5 Recipients | dev `RecipientFinderIT` | API | ✅ | read |
| 2.1 to 2.6 Templates | dev template tests, `I18nTranslationsTest` | unit | ✅ | full run |
| 3.1 control/format chars removed | TC-3.1-T `hostileValuesAreSafeInEveryChannelText` (44 hostile inputs x inbox, push, e-mail, one-line and multi-line field) | API | ❌ for NUL | BUG-1; the rest ✅ |
| 3.2 line breaks | same test (title, push, e-mail subject: no CR/LF/U+2028/9/U+0085; push <= 65/240) | API | ✅ | run |
| 3.5 one warning, no text | dev test | API | ✅ | read |
| 3.6 safe-text.json | dev `SafeMessageTextTest` (52) + all fixture cases end to end (TC-3.1-T) | unit+API | ✅ | run |
| 3.x `$1`, `${x}`, `\1`, `{flat}`, `%s`, `%1$s` kept as plain text | TC-3.1-T | API | ✅ | run |
| 4.1, 4.2 inbox, count | dev `InboxIT`; E2E en/hi/mr: bell shows 16, 20 per page, "23 entries"; mobile component tests | API+E2E | ✅ | screenshots-qa `S-34-inbox-*` |
| 4.3 opening marks read once | dev; E2E: count 16 to 15 after opening one item in en, hi, mr | E2E | ✅ | `S-34-item-*` |
| 4.4 mark all read | dev; E2E button, bell count disappears | E2E | ✅ | `S-34-filter-nomatch-*` |
| 4.5 filters | dev; E2E "Unread only" | E2E | ✅ | same |
| 4.6 Open only while available | dev; billing access is T-E1 | API | ⚠️ | unchanged |
| 4.7 ended link hidden | dev; TC-4.7-T `formerOwnerWhoIsNowTenantOfTheSameFlat` (ended link: nothing; again a current link (tenant): old items of that flat are visible again, per design R-6; the neighbour flat's items and the buyer's inbox never mix) | API | ✅ | run; see Observation 2 |
| 4.8 own inbox only | dev (other person, admin, treasurer, other society); TC-4.8-T `noQueryParameterOpensAnotherInbox` (`memberId=` ignored on list, count, read-all); E2E: resident sees only his item, another's item id gives "not found" and stays unread | API+E2E | ✅ | `S-34-resident-*` |
| 4.9 empty text | component tests (en); E2E "No notifications match the filters." | unit+E2E | ✅ | |
| 4.10 inbox 12 months | dev; TC-4.10-T `retentionBoundariesAcrossSocieties` (11 months stays, 13 goes, two societies) | API | ✅ | run |
| 8.1 to 8.3, 8.7, 8.8 | dev `DeliveryWorkerIT` | API | ✅ | read + run |
| 8.4 restart, interrupted never | dev; TC-8.4-T `expiredLeaseSeenByTwoServersIsInterruptedOnceAndNeverSent` (two servers at once after lease expiry: Failed INTERRUPTED, one attempt row, push never called) | API | ✅ | run |
| 8.5 two servers once | dev (500 requests); TC-1.1-T (3 workers); TC-8.5-T `oneWorkerRoundServesSeveralSocietiesWithoutMixingThem` (6 societies x 10, two `runOnce` in parallel: each society 10 Notifications, nothing crossed, each push once) | API | ✅ | run |
| 8.6 slow provider | dev `SlowProviderIT` | API | ⚠️ | 10 s limits belong to the real senders (B, C) |
| 13.5 log 90 days | dev; TC-13.5-T boundary (89 days stays, 91 goes, two societies) | API | ✅ | run |
| 18.1 role checks | dev `NotificationPermissionMatrixIT`; E2E resident | API | ✅ | |
| 18.2 RLS | dev `RlsInventoryIT`, `NotificationIsolationIT` | API | ✅ | full run |
| 18.3 no names/text in logs | dev `NotificationLogContentIT` | API | ✅ | |
| 18.4 retention | see 4.10, 13.5 | API | ✅ | |
Screens: web inbox, bell and item page at 1280 and 390 px in en, hi, mr: no sideways scroll, no raw translation key, a 70-character word wraps; I read `S-34-inbox-hi-390.png` and `S-34-inbox-en-1280.png`. Mobile: component tests only (DC checks stay in B-007).

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 (CLOSED round 2) | **Major** | A NUL character in a Value breaks the request and aborts the caller's transaction | In a transaction call `NotificationService.request` (or `requestAll`) with `Value.text("Asha\u0000Patil")` (also `multiLineText`) | AC-3.1: NUL "is removed before the Value goes into any Template"; a notification problem never breaks the feature (AC-1.4 spirit) | `DataIntegrityViolationException`: PostgreSQL refuses `\u0000` in the jsonb column `placeholder_values`; the SQL error aborts the caller's whole transaction (a payment or bill would fail). Cleaning happens only later in the processor. Only NUL fails: the other 42 hostile inputs pass. Not reachable today (names are rejected by `@SafeText` upstream and no feature requests yet), but the service is generic and free text (F-008, F-009) will come. Suggested fix: strip NUL (or run `SafeMessageText`) in `NotificationStore.insert`/`RequestCodec` before writing. Manager may downgrade to Minor as nothing can reach it yet | `NotificationStore.insert` (`NotificationStore.java:51`), `RequestCodec`; test `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction` (`@Disabled("BUG-1")`; developer switches it on with the fix) |

## 3. Automated tests added
- `backend/src/test/java/com/hsp/notification/NotificationTesterIT.java`: 10 tests (9 run, 1 `@Disabled` for BUG-1), all 9 green.
- `web/e2e/tester-f010.spec.ts`: 4 Playwright specs (en/hi/mr inbox, bell, item at 1280 and 390 px; filters, mark all, resident isolation). They seed and remove their own inbox rows; green on a new database as `hsp_app`. They also run in the CI `e2e` job.
- Screenshots: `docs/features/F-010-notification-service/screenshots-qa/` (16 files).
- No dev test changed, none weakened. No F-004 or F-005 test touched.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend unit (surefire) | 514 | 514 | 0 |
| Backend integration (failsafe), one full run | 849 | 848 (+1 skipped: F-003 BUG-5, `@Disabled` already on main) | 0 |
| New `NotificationTesterIT` (separate run, after the full run) | 10 | 9 (+1 skipped BUG-1) | 0 |
| Shared vitest / web vitest / mobile jest-expo | 456 / 270 / 190 | all | 0 |
| lint, typecheck, format:check | | clean | 0 |
| Playwright (4 new specs only, new DB `hsp_f010_qa1`, jar as `hsp_app`) | 4 | 4 | 0 (first attempt failed on my own selector, fixed) |
| Full Playwright suite | not run locally (lighter-testing policy: CI e2e job) | | |
| CI | run 50740281209 on `7b83f2d` | success (CI of my commit: see HANDOFF note) | |
Servers I started (backend jar PID 14804, `next start` PID 8492) were stopped by PID; database `hsp_f010_qa1` dropped.

## 5. Notes / observations
1. **Developer's "least sure" items.** (a) Several societies: 6 societies x 10 requests with two workers at once: no mixing, each Delivery once. 3 workers on 60 x 3: fine. No timing problem seen. (b) `ChannelSender` SPI: the shape (exception = permanent `PROVIDER_ERROR`, 30 s without an answer = `INTERRUPTED`, never retried) is safe against double sends; I have no objection. A sender that returns TEMPORARY for something that really was delivered would still duplicate, that is the real senders' contract (slices B, C). (c) Former owner, now tenant: see 2. (d) Small widths: checked at 390 px.
2. **For the Manager (design R-6, not a defect):** a person whose owner link ended and who is again a Tenant (or Family) of the same flat sees the items made while he was owner, because BR-17 keys on "any current link to the flat". Once money types exist (slice E) that can include owner-time amounts (e.g. opening dues) in a tenant's inbox. He received them as owner, but the Manager should confirm this against F-005 SEC-1 / BR-6 before slice E. Test `formerOwnerWhoIsNowTenantOfTheSameFlat` documents today's behaviour.
3. **Rolling deployment, `UNKNOWN_TYPE`:** an old server fails (does not retry) requests of a type it does not know. Not an AC break in slice A (no production type is requested yet); recommend leaving an unknown type `PENDING` before slice E. Observation only.
4. The inbox time column shows only the time for today and the date for older items (by design); hi/mr screens show stored English test text, as expected.
5. The purge job deletes requests older than 90 days regardless of status except `PENDING`; fine for slice A.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` committed and pushed; status Rework – dev (slice A) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Tell the developer whether to go on with slice B after BUG-1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), rework of slice A.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (section 2, BUG-1, and section 5) → the latest note in `HANDOFF.md` (tester → developer, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists and the working tree is clean.
> 4. Task: fix BUG-1 (NUL in a Value breaks `request`/`requestAll`), switch on `NotificationTesterIT.nulInAValueMustNotBreakTheCallersTransaction`, add a row to `03-dev-notes.md` section 9, push, report the CI run id. Then (if the product owner agrees) go on with slice B.
> 5. Do not weaken any test; run `mvn verify` once and `pnpm test`.
> 6. Finish with `plan-check`, `handoff` (next: tester for a short re-check, then security-tester slice A) and your own ▶ START NEXT AGENT block.

## 9. Round 2, slice A: short re-check of BUG-1 (tester, 2026-12-21)
**Build:** `458263d` (CI run 50749508834 green, all jobs) + one new tester test. **Verdict: PASS. BUG-1 is closed.** No new defect.

**Approach checked:** `RequestCodec.storable` stores a NUL as U+0001 in `placeholder_values` (jsonb accepts it); `TextRules.neutralise` removes it at render time. The risk of that design is that U+0001 leaks to a reader, so I tested every place a text goes out.

| Check | Test | Result |
|---|---|---|
| NUL in a Value, `request`: caller's transaction commits, request stored | `nulInAValueMustNotBreakTheCallersTransaction` (developer's, now on), `storedMarkerOfANulIsNeverSeenInAnyOutput` (mine: `request` and `requestAll` in one transaction, returns normally, 2 requests stored, both DONE) | ✅ |
| NUL in `requestAll` and in a multi-line Value | `nulInABatchIsStoredAndEveryWrittenTextIsSafe` (developer's) + mine | ✅ |
| Stored Values hold no NUL (jsonb) | developer's test counts `\u0000` in `placeholder_values` = 0 | ✅ |
| U+0001 from the caller itself (`X\u0001Y`) is also removed | mine: title becomes `NulSecretNameXY` | ✅ |
| Inbox API list and one item, raw JSON: no control character (< 0x20, 0x7f), no `\u0001` / `\u0000` escape | mine, via `GET /api/v1/me/inbox-items` and `/{id}` | ✅ |
| Push and e-mail texts the recording senders receive: safe, no U+0000/U+0001 | mine (2 calls each) | ✅ |
| Every written column (inbox item, Delivery title and body) | developer's + mine | ✅ |
| AC-3.5 warning: logged once per Value, names request id, type and placeholder, never the text | mine, Logback list appender: warning present, `NulSecretName` not in any log message | ✅ |
| Hostile set (safe-text.json incl. NUL cases, 45 inputs, one-line and multi-line, `$1`, `{x}`) | `hostileValuesAreSafeInEveryChannelText` | ✅ |
| Web inbox screen | Renders API text only; API JSON is clean, so no new screenshot run (no servers started) | ✅ by API |
| Log API | Not in slice A (slice D), not reported | n/a |

**Test counts:** `NotificationTesterIT` 12 tests (11 + 1 new), 0 failed, 0 skipped; `NotificationProcessingIT` 8, `NotificationRequestIT` 6, `InboxIT` 7, plus the other notification ITs (isolation 2, log content 1, permission matrix 4, retention 2): all green. No full backend run (lighter testing policy); the CI run on `458263d` ran it: green.
**Front-end:** `pnpm test`: shared 456 passed, mobile 190 passed (27 suites), web 267 passed with 3 timeouts (`FlatFormScreen.test.tsx` x2, `LinkForms.test.tsx` x1, F-003 files, 34 to 42 s under parallel load); both files rerun alone: 15 of 15 green. `pnpm typecheck` green, `pnpm format:check` green. `pnpm lint`: 939 errors, all from three untracked agent worktrees in `.claude/worktrees/` (copies of `test-fixtures`), none in project code; `eslint . --ignore-pattern ".claude/**"` is clean (exit 0). Not an F-010 defect; for the Manager: add `.claude/worktrees` to `.gitignore` and the eslint ignore.
**Automated tests added in round 2:** `backend/src/test/java/com/hsp/notification/NotificationTesterIT.java`: `storedMarkerOfANulIsNeverSeenInAnyOutput`. No test weakened. Servers: none started.
**Remaining for the Manager (unchanged, from round 1):** observation 1 (see section 5), observation 2 (former owner, now tenant of the same flat, sees owner-time items, design R-6) before slice E. A future free-text column in F-010 needs the same NUL check (developer's note).


---
# 10. Round 3: slices B to D (e-mail, push, settings / test message / log), tester, 2026-12-21
**Build:** `66eabb4` (merge of B `ca10364`, C `8ee3d97`, D `d64ba7b`; CI 50774328318 green on `91b85cf`) + tester tests · **Tasks:** T-B1 to T-B4, T-C1 to T-C5 (APNs built), T-D1 to T-D4 · Slice E is not built: its ACs are not reported.

## Verdict: FAIL (2 Major, 2 Minor)
BUG-2 (Major): a slow but working provider makes the worker mark Deliveries `Failed INTERRUPTED` that were never sent or were cut at once (the slice C developer's suspicion about slice A is **confirmed**). BUG-3 (Major): the 14 texts of the e-mail confirmation section in Hindi and Marathi are saved with a broken encoding ("à¤...") and show as garbage on web and phone. Everything else in slices B to D passes. No double send, no secret stored, no token leak, no access hole was found.

## 10.1 AC results (55 ACs of the three slices)
| Slice | ACs | ✅ | ⚠️ | ❌ |
|---|---|---|---|---|
| B (e-mail, confirmation, channel set-up) | 20 | 17 | 2 | 1 |
| C (push, quiet hours) | 15 | 13 | 2 | 0 |
| D (settings, test message, log) | 20 | 19 | 1 | 0 |
| **Total** | **55** | **49** | **5** | **1** |

| AC | Cases (own TC in bold) | Result | Evidence |
|---|---|---|---|
| 3.3, 3.4 secret Values never stored | dev `EmailCodeDispatchIT`, `EmailConfirmationIT`; **TC-B-1** `theTokenIsInDeviceRegistrationAndNowhereElse` style search (token) and **TC-B-4** code still sent with every switch Off | ✅ | run |
| 5.1 to 5.6 e-mail text + HTML, From "<Society> via HSP", no Reply-To, footer, confirmed address only, no mobile number | dev `EmailDeliveryIT`, `EmailComposerTest` (read `via HSP` and no Reply-To in code), Mailpit IT; **TC-B-4** | ✅ | run |
| 6.1 profile shows "Not confirmed" and "Send code" (web, phone) | **E2E TC-6.1** en: shown; hi/mr: the whole section is garbage (BUG-3) | ❌ | `S-F010bd-profile-hi-390.png`, `...-mr-*`; mobile uses the same texts |
| 6.2, 6.3 code 15 min, 5 tries, right/wrong code, "Confirmed" | dev `EmailConfirmationIT` (11); **E2E TC-6.3** wrong code then the right one read from Mailpit, status "Confirmed" (en) | ⚠️ hi/mr texts (BUG-3) | `S-F010bd-profile-confirmed-testmessage-en-*` |
| 6.4 to 6.7 3 per hour (429 + retryAt), address change clears, code only hashed, two persons one address | dev `EmailConfirmationIT`, `PersonEmailTest`; read: change-by-admin path tested via the profile API in the dev test | ✅ | run |
| 18.5, 18.6 audit, daily cap, masked address in log, no address in app log | dev `EmailDeliveryIT`, `EmailSenderTest`; **E2E**: the log entry shows `a***@example.com`, the full address is nowhere on the page | ✅ | `S-F010bd-log-entry-en-*` |
| 19.1 to 19.4 settings by environment, set-up line, strict profile refuses catcher / recording push / quiet hours off, Mailpit | dev `NotificationChannelGuardTest` (4), `PushChannelGuardTest` (2), `ChannelSetupTest`, `NotificationChannelsStartIT`, `NotificationMailpitIT`; read the guard tests: strict start with the catcher or recording sender is refused | ✅ | run |
| Never a double e-mail (R-1), TEMPORARY only when nothing was delivered (dev 6.4) | dev `EmailNoDoubleSendIT` (3, fake SMTP), `EmailErrorsTest`; mid-send timeout is a permanent TIMEOUT | ✅ | run |
| 7.1 registration, 7.7 max 10 | dev `DeviceRegistrationIT`; **TC-C-2** `twoPersonsTakeTheSamePhoneAtOnce` (5 rounds, parallel: always 204 and one owner) | ✅ | run |
| 7.2, 7.5, 7.6, 7.8 payload, per-phone language, gone phone, no phone | dev `PushDeliveryIT` (10), `FcmPushSenderTest`, `ApnsPushSenderTest`, `PushChannelSenderTest` (the answer table of several phones: any accepted = Sent, busy phones retried, a phone that may have it is never retried) | ✅ | run |
| 7.3 tap opens the item (phone) | dev `push.test.ts` (12) | ⚠️ component tests only, real phone = DC-10 | `pnpm test` |
| 7.4 registration released on logout, log out everywhere, deactivation, other person, other society | dev `DeviceRegistrationIT`, `PushDeliveryIT`; **TC-C-2** concurrency | ✅ | run |
| OBS-5 token never in answers, logs, attempts, audit, `toString` | dev tests per answer/log; **TC-C-1** every table of the schema except `device_registration` searched for the token after register, 2 pushes, test message, log list + both details, settings, `/me`, then unregister; the application log too | ✅ | `NotificationSlicesBDTesterIT` |
| 8.3 push permanent / 8.6 push slow provider | dev + **TC-8.6-T** `aSlowButWorkingProviderLosesNoDeliveryToTheWaitLimit` | ⚠️ BUG-2 (the 10 s limit per call exists in the senders; the worker's wait is wrong) | `DeliveryWorkerWaitTesterIT` (`@Disabled`) |
| 10.1 to 10.4 quiet hours (22:00 to 07:00 IST, Held to 07:00, already read, 10 per hour, Urgent bypass) | dev `QuietHoursIT` (5), `QuietHoursTest` (3); **TC-B-4** the code e-mail goes at 23:30 with all switches Off | ✅ | run |
| 9.1 to 9.6 settings per role, Account locked, inbox always on, defaults On, own only, Committee alerts only for Admin/Treasurer | dev `PreferencesIT` (9), matrix; **E2E** profile: In-app "Always on", Account "Needed for your account", one switch off survives a reload | ✅ | `S-F010bd-profile-*` |
| 11.1 to 11.4 society settings, only Admin/Treasurer, audit, channels line | dev `SocietyNotificationSettingsIT`, matrix; **E2E** billing settings at 1280/390 in en, hi, mr: defaults Off / 3 / 7, "E-mail: set up", no raw key, no sideways scroll | ✅ | `S-F010bd-billing-settings-*` |
| 12.1 to 12.3 test message per Channel, 3 per hour (429 + retryAt) | dev `TestNotificationIT` (5, incl. 2 parallel taps); **E2E** real click: "Inbox: Sent, Push: Not sent (No phone registered), E-mail: Sent" | ✅ | `S-F010bd-profile-confirmed-testmessage-en-*` |
| 13.1 log: newest first, filters, search by name | dev `NotificationLogIT`; **TC-D-3** `logSearchNeverFindsAPersonByAddress` (name finds, address part and domain find nothing, list never holds the full address); **E2E** | ⚠️ BUG-4 (390 px layout) | `S-F010bd-log-*-390.png` |
| 13.2, 13.3 Treasurer only money + committee categories, committee/resident 403 | dev `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly` (list, filter, detail 404 for the other category, 403 for the others), matrix | ✅ | run |
| 13.4 details masked, no token | dev `detailMaskedNoToken` (a full address is masked again, a code is dots); **E2E** | ✅ | run |
| 13.5 90 days | slice A TC-13.5-T | ✅ | round 1 |
| 13.6 "Last reminder: date, n people" on the flat account | dev `FlatAccountLastReminderIT`; **E2E** "Last reminder 21-Dec-2026, 1:56 PM, 3 people" (en, mr "3 जण") | ✅ | `S-F010bd-flat-account-*` |
| 18.x texts hi/mr, 390 / 1280 px | **E2E** 3 languages x 4 pages x 2 widths: no raw key, no sideways scroll | ✅ except the section of BUG-3 | 30 screenshots |

## 10.2 Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-2 | **Major** | A slow but working provider loses Deliveries: `Failed INTERRUPTED`, never retried | Slice A worker, 4 send threads, 12 pushes, each call 1.5 s, send wait 2 s (`hsp.notification.send-wait=2s`); in production: batch 50, wait 30 s, so an average call longer than about 2.4 s | Calls well inside their 10 s limit all end `Sent`; at most the call itself is cut | 8 of 12 are `Failed INTERRUPTED`: the wait limit `waitUntil` is computed once per batch after all submits, so every Delivery still waiting for a thread passes it; each is then cancelled and marked INTERRUPTED (queued ones were never sent; a started one is cut right away, and may have been sent). Messages are lost without a retry; never doubled. Affects AC-8.2 / 8.6 for e-mail and push in a degraded-provider hour, and bulk reminders (slice E) | `DeliveryWorker.send` (`waitUntil`, `DeliveryWorker.java:156`); test `DeliveryWorkerWaitTesterIT` (`@Disabled("BUG-2 ...")`, developer switches it on). Suggested fix: wait per Delivery from its own start (record the start time inside the pool task), and put Deliveries that never started back to `Queued` instead of INTERRUPTED |
| BUG-3 | **Major** | Hindi and Marathi texts of "E-mail confirmation" are garbage (double-encoded) | Log in, language Hindi or Marathi, open "My profile" (web and phone use the same bundle) | AC-6.1: readable "Not confirmed" / "Send code" etc. | `emailConfirm.*` (14 keys each) in `hi.json` and `mr.json` read "à¤-à¤®à¥à¤²...": UTF-8 saved as Latin-1. The shared parity test checks keys and placeholders only, so it passed. The en text and all other hi/mr sections are fine | `packages/shared/i18n/locales/hi.json`, `mr.json`, block `emailConfirm` (slice B, commit `18b888b`). Test `packages/shared/i18n/textEncoding.tester.test.ts` (`it.skip` for BUG-3; en passes, hi and mr list the 14 keys; developer switches it on) |
| BUG-4 | Minor | Notification log table at 390 px: type column breaks letter by letter ("Te st me ssa ge"), Recipient column cut off at the right | Web, `/notification-log` at 390 px, any language | A readable list on a phone (cards or a scroll hint, as other lists) | Page itself does not scroll sideways; the table is clipped | `NotificationLogScreen.tsx`; `S-F010bd-log-en-390.png`, `-hi-390.png` |
| BUG-5 | Minor | Notification settings rows are laid out differently: "Account" row wraps at 1280 px and the "Needed for your account" note floats far right | Web profile at 1280 px | Same layout for every row | cosmetic only | `NotificationSettingsSection.tsx`; `S-F010bd-profile-confirmed-testmessage-en-1280.png` |

## 10.3 The DeliveryWorker finding (slice C developer, slice A code): confirmed, Major
Reproduced as BUG-2 above. With a 1.5 s provider and a 2 s wait, 8 of 12 Deliveries end `Failed INTERRUPTED`. The test double returns at once when interrupted, so the cut Deliveries show a recorded call; with a real blocking client a Delivery still queued is simply never handed over. No Delivery was ever sent twice (`callsPerDelivery` is 1 for all). It is a loss, not a duplicate, and shows only when calls average above about 2.4 s for a batch of 50 (or 7.5 s per call for 16 Deliveries). Real senders stop after 10 s, so a bad provider hour is enough.

## 10.4 Tests added by the tester (round 3)
- `backend/src/test/java/com/hsp/notification/NotificationSlicesBDTesterIT.java`: 4 tests, green (token in no table, no answer, no log; two persons one phone at once, 5 rounds; log search never finds by address; code mail with every switch Off at 23:30).
- `backend/src/test/java/com/hsp/notification/DeliveryWorkerWaitTesterIT.java`: 1 test, `@Disabled` for BUG-2 (fails on today's code: 8 of 12).
- `web/e2e/tester-f010-bd.spec.ts`: 4 Playwright specs, green on a new database `hsp_f010_qa3` with the jar as `hsp_app`: real e-mail confirmation with the code from Mailpit, wrong code, switch off, test message, log entry; then profile, billing settings, log, flat account in en/hi/mr at 1280 and 390 px. It cleans up what it makes (including the inbox item of the test message, so `tester-f010.spec.ts` counts stay 16).
- `packages/shared/i18n/textEncoding.tester.test.ts`: 3 tests, all `it.skip` (the hi and mr ones fail today: BUG-3). Switch on with the fix.
- Screenshots: `screenshots-qa/S-F010bd-*.png` (30 files). Read: profile hi 390, log mr 1280, log hi/en 390, billing settings hi 390 and en 1280, flat account en 1280 and mr 390, profile en 1280, log entry en 390.
- No dev test changed. All slice A tests unchanged (diff from `458263d` shows only additions to test files; `GuardRails.java` got three new allowed-list entries for `EmailStore`, `DeviceStore`, `NotificationDispatcher`, plus `releaseTokenElsewhere`; no rule loosened for other classes). F-004 and F-005 tests untouched (`PaymentIT` and the flat account tests green).

## 10.5 Regression
| Suite | Result |
|---|---|
| Backend `mvn -q verify`, one full run on `66eabb4` + my tests | unit 612 run, 0 failed; IT 960 run, 0 failed, 2 skipped (the old F-005 skip and my BUG-2 `@Disabled`) |
| `pnpm test` | shared 473, mobile 214 (31 suites), web 296: all passed (no mobile timeout this run) |
| `pnpm typecheck`, `pnpm lint`, `pnpm format:check` | clean (after Prettier and an import fix in my own spec) |
| Playwright (my 4 specs only, new DB, jar as `hsp_app`) | 4 of 4; the full suite is left to the CI e2e job (lighter-testing policy) |
| CI | see the commit and the HANDOFF note |
Servers started by me (backend jar PID 3820, `next start` PID 15796) were stopped by PID; the database `hsp_f010_qa3` was dropped.

## 10.6 Observations for the Manager
1. BUG-2 sits in slice A code that was approved; it only shows with real senders (slices B, C), which is why it was invisible before. Slice E's bulk reminders make it more likely. The fix is small (about half a day with its test).
2. A person with two phones where one is accepted and the other busy gets one Sent and the busy phone is never retried (dev deviation 11 refines this only for gone phones). Acceptable (never twice), but note it for the product owner.
3. N8 answers 202 even when e-mail is not set up on the server (dev 7); the log then shows `Skipped / Not set up`. Fine.
4. The device token is stored readable in `device_registration` on purpose (needed to send); the OBS-5 rule is about everywhere else, and the new schema-wide search shows it holds.
5. The i18n parity test does not catch a wrong encoding: after the fix, switch on `textEncoding.tester.test.ts`. The hi/mr texts are drafts (dev note); a product owner reading of them is still due.
6. Mobile screens of slices B to D were tested by component tests only (no device); DC-10 and the other device checks stay with B-007.
7. The Treasurer categories and `DUES_*` type codes are string constants until slice E (known).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework of slices B to D: BUG-2 and BUG-3; BUG-4 and BUG-5 are Minor, fix if cheap) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: this report is committed and pushed; status Rework – dev (slices B to D) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), rework of slices B to D.
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 10 (10.2 defects, 10.3) → the latest note in `HANDOFF.md` (tester → developer, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: `04-test-report.md` section 10 exists and the working tree is clean.
> 4. Task: fix BUG-2 (`DeliveryWorker.send`: wait per Delivery from its own start; Deliveries never started go back to Queued, not INTERRUPTED; switch on `DeliveryWorkerWaitTesterIT`) and BUG-3 (rewrite the 14 `emailConfirm` texts of `hi.json` and `mr.json` in proper UTF-8; switch on `textEncoding.tester.test.ts`). BUG-4 (log table at 390 px) and BUG-5 (settings row layout) if cheap. Add rows to `03-dev-notes.md` section 9, push, report the CI run id.
> 5. Do not weaken any test; one full `mvn verify` and `pnpm test`.
> 6. Finish with `plan-check`, `handoff` (next: tester short re-check of BUG-2 to BUG-5, then security-tester slices B to D) and your own ▶ START NEXT AGENT block.


# 11. Round 4: re-check of BUG-2 to BUG-5 (slices B to D), tester, 2026-12-21
**Build:** `94d3319` (CI 50789433636 green) + tester test `DeliveryWorkerRound4TesterIT` · Slice E is not built: its ACs are not reported.

## Verdict: PASS (BUG-2, BUG-3, BUG-4, BUG-5 closed; 0 new defects; 0 Critical, 0 Major open)

## 11.1 Per bug
| Bug | Result | Evidence |
|---|---|---|
| BUG-2 (Major) slow provider loses Deliveries | **Closed** | Read `DeliveryWorker.SendTask`: one atomic state (waiting / started / withdrawn), so a call starts at most once; the wait is counted from the call's own start; a call that never started goes back via `requeueNotStarted` (lease freed only while still held, `attempt_count - 1`, the open attempt soft-deleted); started and silent = Failed INTERRUPTED, never retried. Run: `DeliveryWorkerWaitTesterIT` (now on, 12 x 1.5 s, 0 INTERRUPTED), `DeliveryWorkerWaitIT` (2), `DeliveryWorkerRequeueIT` (2), all green in the full run. **Own cases, `DeliveryWorkerRound4TesterIT` (2, green, 44 s):** (1) one send thread, one call hangs 9 s next to five 400 ms calls, two workers at once: the hung one is Failed INTERRUPTED, the other 5 are Sent, each provider call count exactly 1, 6 live attempt rows; (2) server stop: the worker thread is interrupted while the first of 6 calls (1.5 s each) is running: afterwards exactly 1 Delivery holds its lease (the started one) and 5 are Queued with lease free, attempt count 0, no live attempt; after the 6 s lease expires, two workers: the started one becomes Failed INTERRUPTED (never sent again), the other 5 are Sent once, every call count 1 |
| BUG-3 (Major) hi/mr e-mail confirmation texts garbage | **Closed** | `textEncoding.tester.test.ts` is on (no `it.skip`), covers every `locales/*.json` found on disk (en, hi, mr) and all 6 backend `.properties` bundles plus a Devanagari check of the 14 `emailConfirm` keys; shared 486 passed. Playwright, profile hi 390 px: "ई-मेल की पुष्टि", "पुष्टि हो गई", "आपके ई-मेल पते की पुष्टि हो गई है" readable. The mobile app reads the same bundle (`@hsp/shared`); no separate phone text |
| BUG-4 (Minor) log table at 390 px | **Closed** | Screenshots `S-F010bd-log-{en,hi,mr}-390.png`: the time is the only column; type, Recipient (with its label) and Channels are lines below it, wrapped, nothing cut; the spec asserts no sideways scroll in all three languages. `S-F010bd-log-*-1280.png`: the five columns as before, the name wraps in the narrow Recipient column (as in round 3) |
| BUG-5 (Minor) settings rows | **Closed** | `S-F010bd-profile-confirmed-testmessage-en-1280.png`: both rows are name left and switches right in one line, "Needed for your account" in small text below the Account row; 390 px (en, hi) still fine, the switches wrap under the label in English only where the line is too short |

## 11.2 The developer's two choices
1. **Start limit = lease - 2 x wait (60 s).** Sound: a call that starts has its full 30 s and the result is written before the lease ends, so another server can never claim a Delivery that this server is still sending. The cost is that a very slow provider (average call above 4.8 s with batch 50 and 4 threads) sends fewer per round; the rest are re-queued and sent in the next round (shown by own case 1 and `DeliveryWorkerRequeueIT`), nothing is lost. Accepted.
2. **Soft-deleted unused attempt row.** Never visible: `DeliveryAttempt` carries `@SQLRestriction("deleted_at IS NULL")`, the only native statements on the table (`interruptExpired`, `finish`, `requeueNotStarted`) work by id and by `result is null and deleted_at is null`, and no API or the log reads it another way. Tests check that no live attempt exists for a re-queued Delivery. It is visible to an owner-level SQL query only (`deleted_at` set) and is removed with its request by the 90-day retention (parent delete; `NotificationRetentionIT` green). Observation for the Manager, not a defect.

## 11.3 The two adjusted tests: neither is a weakening
- `NotificationLogScreen.test` `findByText('Asha Rao')` to `findAllByText(...)`, `length > 0`: the name is now in the DOM twice (a column and a line under the time, one hidden by CSS), so `findByText` would throw. The check that the name is shown stays; a new test (BUG-4) checks the stacked lines, the link `/notification-log/n1` and "Recipient: Asha Rao". Not a weakening.
- `TestNotificationIT.fourthInAnHourRefused`: only the lower bound is truncated to microseconds (the database keeps microseconds, Windows gives 100 ns); the upper bound, status codes and every other check are unchanged. The loosening is under 1 microsecond. Not a weakening.
- Diff against `458263d` (slice A base): no deleted or relaxed assertion in a slice A, F-004 or F-005 test; modified test files add lines or move an import/formatting only (the `GuardRails` and permission-matrix edits are the additions I recorded in round 3). Slice A tests are unchanged.

## 11.4 Tests added by the tester (round 4)
- `backend/src/test/java/com/hsp/notification/DeliveryWorkerRound4TesterIT.java`: 2 tests, green (hanging call next to slow ones with two workers; server stop mid-batch, lease expiry, two workers).
- Screenshots `screenshots-qa/S-F010bd-*.png` re-taken on the fixed build (they replace the round 3 files, which show BUG-3, BUG-4, BUG-5 and stay in git history).

## 11.5 Regression (one full run plus CI, lighter testing)
| Suite | Result |
|---|---|
| Backend `mvn -q verify` on `94d3319` + my IT | unit 612 run, 0 failed; IT 966 run, 0 failed, 1 skipped (old F-003 `PeopleTesterIT`); the BUG-2 `@Disabled` is gone |
| `pnpm test` | shared 486, mobile 214 (31 suites), web 298: all passed |
| `pnpm typecheck`, `lint`, `format:check` | clean |
| Playwright `tester-f010-bd.spec.ts`, new database `hsp_f010_qa4`, jar as `hsp_app`, `next start` on a fresh production build | 4 of 4; full suite left to CI e2e |
| CI | run 50789433636 on `94d3319`: success (all three jobs); the CI run of my commit is in the HANDOFF note |
Servers started by me (backend PID 18972, web PID 22444) were stopped by PID; the database was dropped.

## 11.6 Observations for the Manager
1. The log's type text at 390 and 1280 px is not visibly a link (same colour as the text); it is an anchor with the right href (component test). A product-owner look at the styling is enough (Minor, not logged as a bug).
2. A re-queued Delivery leaves one soft-deleted `delivery_attempt` row (app role has no DELETE); hidden everywhere, purged with the request. Tiny growth only in a degraded-provider hour.
3. With a provider that averages above 4.8 s per call, some Deliveries wait a round; production tuning knobs are `send-wait`, `send-threads`, `lease`. Nothing is lost.
4. hi/mr e-mail confirmation texts are still drafts for the product owner (dev Q11); the encoding guard now protects every bundle.
5. Observations 1 to 7 of section 10.6 stand (busy second phone not retried, device token readable in `device_registration` on purpose, DC-10 and mobile device checks with B-007, slice E constants).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (slices B to D) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: this round is committed and pushed; status Testing done (slices B to D) |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing (optional: read the hi/mr e-mail confirmation drafts) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slices B to D (e-mail, push, settings / test message / log).
> 1. Read first: `CLAUDE.md` → `02-design.md` (security sections, 5.4, 9.2 to 9.4) → `03-dev-notes.md` sections 9, 9.1 and 10 → `04-test-report.md` sections 10 and 11 → `05-security-report.md` (slice A) → the latest note in `HANDOFF.md` (tester → security-tester).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Testing done (slices B to D)", the working tree is clean, CI of the head is green. Otherwise stop and report BLOCKED.
> 4. Task: security review of slices B to D, append to `05-security-report.md`. Focus: secrets never stored or logged (push token, e-mail code, SMTP and FCM credentials), the e-mail confirmation (code hashing, 5 tries, 3 per hour, address change, two persons one address), header and text injection in e-mail and push, the strict-profile guards, device registration (other person, other society, logout), the notification log (masked addresses, Treasurer scope, 403 for the others, search never by address), test message limits, the new `requeueNotStarted` SQL and the soft-deleted attempt row (RLS, app role rights), dependency advisories (angus-mail, FCM and APNs clients). The tester tests `NotificationSlicesBDTesterIT` and `DeliveryWorkerRound4TesterIT` can be reused.
> 5. Slice E is not built: do not report its ACs. One full run plus CI (lighter testing); stop any servers you start.
> 6. Finish with `plan-check`, `handoff` (next: manager when PASS, else developer) and your own ▶ START NEXT AGENT block.

# 12. Round 5: slice E (money types), tester, 2026-12-21
**Build:** `74d0a27` (code of `8ffd11f`, CI 50842349793 green) + tester tests · **Scope:** T-E0, T-E0b, T-E1 to T-E6 (31 ACs of dev notes 11.5), rulings R-6a, 4b (UNKNOWN_TYPE), SEC-4, SEC-5, M-1, and the slice A change `NotificationStore.insertAll` (dev notes 11.3 no. 10). T-END is not built: OBS-2 catcher guard and the log link style are not reported.

## Verdict: FAIL (1 Major, 0 Minor)
**BUG-6 (Major):** AC-1.6 asks for "a bill run for 2,000 flats (about 6,000 Recipients)" with every Inbox item within 1 minute on the local set-up. The developer's `NotificationTimingIT` builds only 2,400 Recipients. With 6,000 Recipients, run alone on this machine, the inbox took **63.5 s and 66.4 s** (two runs). Everything else in slice E passes: amounts per person, never twice, 24 h rule, 500 cap, automatic reminders, R-6a with real money items, hostile names, screens, and the `insertAll` change.

## 12.1 AC coverage (31 slice E ACs)
Result counts: **30 ✅, 1 ❌ (AC-1.6)**.
| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.6 bill-run budget | dev `NotificationTimingIT` (2,400 Recipients), run alone: hook 540 ms = 4.0 %, inbox 47.0 s, Deliveries left Queued in 10.3 s; in the full run: 3.6 %, 35.5 s, 10.4 s. **TC-1.6-T1** `NotificationTimingTesterIT` (exactly 6,000 Recipients: 2,000 owners, 400 tenants, 3,600 joint owners), run alone twice: hook 550 / 454 ms = 2.0 / 2.9 %, **inbox 63,542 / 66,441 ms**, Deliveries 25.0 / 24.9 s | API, timing | ❌ | BUG-6. Hook and Delivery limits are met; the inbox limit is not |
| 4.6 Open only while available | dev `BillingNotificationAudienceIT`; TC-R6a-T1 (owner-time items 404 on GET and read) | API | ✅ | full run |
| 10.5 10:00 IST | dev `DuesReminderJobTest.cronIsTenIst`; read `@Scheduled(zone = "Asia/Kolkata")` | unit | ✅ | full run |
| 14.1 button for Admin/Treasurer | dev `DuesReminderIT.onlyAdmin…`, dialog and sheet tests; browser: button next to "Reminder text" (screenshot) | API+UI | ✅ | `QA-F010e-S40-two-people-en-1280.png` |
| 14.2 preview | dev; browser: both people with Owner/Tenant, inbox, push "(no phone registered)", e-mail when confirmed, English text, note | E2E | ✅ | `QA-F010e-S40-*` |
| 14.3 send, "Reminder sent to 2 people" | dev; browser: a **double click** on confirm gives one request, two inbox items, one e-mail each | E2E | ✅ | `tester-f010-e.spec.ts` |
| 14.4 each person's own "My dues" | **TC-14.4-T1** `ownerWithOpeningDuesAndLaterTenantGetTheirOwnFiguresInEveryChannel`: opening dues 1,500.00 + two bills; owner ₹9,175.00, tenant (moved in later) ₹3,837.50; total, overdue and oldest due date equal `/my-dues` of each person in the inbox, push Delivery and e-mail Delivery; after a payment the next reminder follows the new figures; ₹0.00 → no reminder (dev). Browser with real Mailpit: owner e-mail ₹2,500.00 (bill + opening), tenant e-mail ₹1,000.00, push Deliveries the same, tenant inbox at 390 px ₹1,000.00 | API+E2E | ✅ | IT + Mailpit + `QA-F010e-tenant-inbox-en-390.png` |
| 14.5 tenant never opening / advance / other | same tests: tenant texts have no 1,500.00, no owner total, no December date, no "opening", "advance", "other dues" (inbox, push, e-mail, Mailpit) | API+E2E | ✅ | as above |
| 14.6 24 h rule and message | dev; **TC-14.6-T2** to the second: at 24 h - 1 s refused 429 with `retryAt` = sent + 24 h and `retryAfterSeconds` 1, preview `canSend` false; at 24 h + 1 s allowed. Browser: second tab confirms after the first sent: refused, message "Last reminder sent 21-Dec-2026, 10:48 PM; you can send again after 22-Dec-2026, 10:48 PM" (IST), also in hi/mr | API+E2E | ✅ | `QA-F010e-S40-second-tab-24h-en-*.png`, `QA-F010e-S40-24h-{hi,mr}-*.png` |
| 14.7 nobody / no dues | dev `DuesReminderIT.nobodyToReceiveAndNoDues` | API | ✅ | full run |
| 14.8 audit, no text | dev; TC-14.6-T1 (10 flats, 10 audit rows after 100 parallel presses) | API | ✅ | full run |
| 15.1 bulk preview | dev; browser en/hi/mr (skipped "reminded in the last 24 hours: 1") | API+E2E | ✅ | `QA-F010e-S41-*` |
| 15.2 bulk send, skips with reason | dev; browser result lists "BL-102" skipped | E2E | ✅ | `QA-F010e-S41-result-en-*.png` |
| 15.3 500 cap | dev (501 refused); **TC-15.3-T1** exactly 500 flats with 500 owners: preview 500/500/500 people, send reminds all 500, 500 inbox items, one audit row | API | ✅ | full run (preview 4.1 s, send 28.8 s; see 12.5 no. 1) |
| 15.4 no flat twice | dev (one parallel pair); **TC-15.4-T2** 20 rounds (10 with the same form key, 10 with different keys), two presses at once each: same key gives 4/4, different keys 4/0, never a flat twice; browser double click on confirm | API+E2E | ✅ | full run |
| 15.5 one audit row | dev; browser: exactly one new BULK row after a double click | E2E | ✅ | |
| 16.1 due soon once per bill | dev `dueSoonOncePerBillThreeDaysBefore` | API | ✅ | full run |
| 16.2 overdue every N days, not within 24 h | dev; **TC-16.4-T1** 10 days, overdue every 3 days: untouched flats get 17, 20, 23, 26 Dec exactly | API | ✅ | full run |
| 16.3 Off, no catch-up | dev `offSendsNothingAndSwitchingOnSendsNoPastDays` | API | ✅ | full run |
| 16.4 twice a day / two servers | dev (twice); **TC-16.4-T1** each day the job on two "servers" at once plus a manual reminder pressed at the same moment: no society failed, no two Dues requests for a flat within 24 h | API | ✅ | full run |
| 16.5 one society failing | dev `DuesReminderJobTest` | unit | ✅ | |
| 16.6 paid before processing | dev `paidBeforeProcessingMeansNoReminder` | API | ✅ | |
| 16.7 2,000 flats within 5 min | dev `NotificationTimingIT`: job 569 ms, 2,400 items after 44.0 s alone (548 ms / 43.2 s in the full run) | timing | ✅ | |
| 17.1 BILL_ISSUED once per bill | dev; TC-14.4-T1 (owner gets Dec and Jan, tenant only Jan) | API | ✅ | |
| 17.2 PAYMENT_RECORDED | dev; TC-14.4-T1 (tenant gets the ₹4,000.00 payment received after his move-in) | API | ✅ | |
| 17.3 reversal kind, not reason | dev `aPaymentIsAnnouncedOnce…` | API | ✅ | |
| 17.4 BILL_RUN_FAILED automatic only | dev `onlyAnAutomaticRun…`; code read: `recordFailure` alerts only for `BillRunTrigger.SYSTEM` (both manual failure paths pass MANUAL) | API+read | ✅ | |
| 17.5, 17.6 society switches | dev `theSocietySwitchesApply`, preview lists the owner only when tenants are off | API | ✅ | |
| 17.7 family never | dev `BillingNotificationAudienceIT` | API | ✅ | |

**Rulings of T-E0 / T-E0b**
| Ruling | Result | Evidence |
|---|---|---|
| R-6a (4a) with real money types | ✅ | **TC-R6a-T1** `formerOwnerNowTenantSeesOnlyTheMoneyItemsOfHisTenantTime`: Omar owner (opening 777.00, December bill, reminder ₹2,777.00), sells on 5-Dec, rents the flat from 10-Dec. As tenant he sees only January's bill and his tenant reminder (₹2,000.00 = his `/my-dues`); the two owner-time items are 404 on GET and read, not counted, not touched by read-all, not deleted; the buyer's reminder carries the buyer's own figures. Dev tests turned round on purpose (11.4) checked: they now assert the ruling, not less |
| UNKNOWN_TYPE backoff (4b) | ✅ | dev `NotificationRequestRulesIT.anUnknownTypeWaitsLongerEachRoundAndFailsAfterADay` (5 min / 15 min / 1 h / 4 h, never past 24 h, FAILED with Values, log has id and type only), `theWorkerDoesNotSpinOnAnUnknownType`; unknown rule kind and Value kind go the same way (`UnknownKindException` in `RequestCodec`) |
| OBS-2 part of 4e (DONE request keeps no Values) | ✅ | dev `aDoneRequestHoldsNoFigure`; TC-14.4-T1: DONE `DUES_REMINDER` request has no figure |
| SEC-5, SEC-4, M-1 (B4) | ✅ | `DeliveryRequeueSecurityTesterIT` SEC-5 repro now on and green; `StrictMailProfilesTest`, `NotificationPropertiesTest` (lease ≤ 2 x send-wait and send-wait ≤ 0 refused, both settings named) green in the full run |

## 12.2 `NotificationStore.insertAll` (deviation 10)
Read: one `insert … select from unnest(15 arrays) on conflict (society_id, type, request_key) do nothing` per 1,000 rows; the conflict target is the same as the single insert (trap 3); the count is the sum of `executeUpdate`, so only new rows count. New `NotificationStoreBulkTesterIT` (5 tests, green):
| Case | Result |
|---|---|
| 1, 999, 1,000, 1,001, 2,001 rows: count exact, each key once, ids distinct; the same batch again returns 0; empty batch 0 | ✅ |
| duplicates in one chunk (a, a, b → 2); across the chunk border (row 0 = row 1,000, row 1,199 = row 5 → 1,198); overlap with earlier calls (502 new of 1,100); same key with another type and in another society is a new request; the first of a duplicate pair is the one stored | ✅ |
| every column as the single insert writes it: rule, Values, priority, source, flat (null), requested-by (null and set), `not_before` to the microsecond (an IST midnight), `created_at` from the clock, PENDING, version 0; keys `NULL` and `null` and a Value with `"`, `\`, braces, comma, `NULL`, `$1`, `{flat}`, Devanagari arrive unchanged | ✅ |
| two transactions at once with 1,500 rows each, 1,000 overlapping, ten rounds: no error, counts add up to 2,000, no key lost or doubled | ✅ |
| 1,001 requests of one batch processed: 1,001 DONE with 1 Recipient, 1,001 Inbox items, none twice | ✅ |
No defect. (Two callers writing overlapping keys in opposite order could wait on each other like any two inserts; every caller today holds the billing or dues-reminder lock, and the order is the bill or flat order, so I did not log it.)

## 12.3 Defects
| ID | Severity | Title | Steps | Expected | Actual | Where |
|---|---|---|---|---|---|---|
| BUG-6 | Major | AC-1.6: the inbox is not ready within 1 minute for about 6,000 Recipients | Run `NotificationTimingTesterIT` alone (remove its `@Disabled`): 2,000 flats, 2,000 owners, 400 tenants, 3,600 joint owners; a bill run makes 2,000 `BILL_ISSUED` requests; `expandOnly` | All 6,000 Inbox items within 60 s on the local set-up (AC-1.6 says "about 6,000 Recipients") | 63.5 s and 66.4 s (two runs alone, nothing else on the machine). The developer's `NotificationTimingIT` has 2,400 Recipients, so its 45 to 47 s does not show the AC load; about 10 ms per Recipient locally. Hook (2.0 to 2.9 %) and Deliveries (25 s) are within their limits | `NotificationProcessor` expansion (`NotificationWorker` / `processDue`); `NotificationTimingIT` set-up |
Fix options for the developer: make the expansion cheaper per Recipient (batch the `notification` / `inbox_item` / `delivery` inserts per request or per round, as was done for the requests), and raise `NotificationTimingIT` to about 6,000 Recipients (or switch on `NotificationTimingTesterIT`). If the Manager decides that the AC's limit is meant for CI-class hardware, that is a ruling, not a test change.

## 12.4 Tests added by the tester (round 5)
- `backend/src/test/java/com/hsp/notification/NotificationStoreBulkTesterIT.java` (5, green).
- `backend/src/test/java/com/hsp/billing/MoneyTypesTesterIT.java` (8, green): own figures in every Channel; R-6a with real money items; 100 parallel presses on 10 flats (same key / different keys); bulk twice in parallel, 20 rounds; job on two servers plus a manual press, 10 days; 24 h to the second; exactly 500 flats; hostile society name (`U+202E`, zero-width space, CR LF, `$1`, `{flat}`, `{total}`, HTML) in reminder, bill and payment texts of every Channel: titles one line, no format character, placeholders not filled in.
- `backend/src/test/java/com/hsp/billing/NotificationTimingTesterIT.java` (1, `@Disabled` for BUG-6; switch on with the fix).
- `web/e2e/tester-f010-e.spec.ts` (1, green): two tabs, double clicks, Mailpit e-mails, push Deliveries, tenant inbox, S-40/S-41 at 1280 and 390 px in en, hi, mr. Screenshots `screenshots-qa/QA-F010e-*.png` (18).
Nothing in an F-004, F-005 or slice A to D test was changed.

## 12.5 Observations for the Manager (not defects)
1. Bulk reminder to 500 flats runs in one transaction that holds the `dues-reminder:<society>` lock for 28.8 to 31.9 s (preview 4.1 to 8.4 s). No AC sets a limit; the web dialog waits for it. During that time a manual reminder or the job of the same society waits.
2. S-40 at 1280 px: the recipients column is narrow, so "e-mail" breaks after the hyphen and names wrap ("Bela / Joshi"). Readable; cosmetic.
3. Dev notes 11.8 no. 1 says an owner with a since date never sees opening dues; the code and F-005 AC-15.4 give every Owner the opening dues (a buyer since 5-Dec got ₹4,777.00 incl. opening 777.00, equal to his "My dues"). The code is right; only the note's wording is off.
4. The developer's question on the 24 h rule (a reminder that reached nobody counts only while PENDING): this matches AC-14.6 ("a Dues reminder went to the flat"); a request that reached nobody did not go to the flat.
5. The 42 new `sendReminder` hi/mr texts are drafts for the product owner (dev notes 11.1). They fit 390 px in both languages.
6. The phone sheet (`SendReminderSheet`) is covered by component tests only (mobile 219 green); device checks stay with DC-10 / B-007.

## 12.6 Regression (one full run plus CI, lighter testing)
| Suite | Result |
|---|---|
| `NotificationTimingIT` alone (nothing else running) | 2 of 2 green: bill run 13,902 ms, hook 540 ms = 4.0 %, inbox 46,995 ms for 2,400 items, 2,400 Deliveries left Queued in 10,317 ms; reminder job 569 ms, 2,400 items after 44,028 ms |
| Backend `mvn verify` (head + my tests) | unit 662 run, 0 failed; IT 1,024 run, 0 failed, 2 skipped (old `PeopleTesterIT`, my BUG-6 repro). 17.5 min |
| `pnpm test` | shared 503, mobile 219 (32 suites), web 308: all passed |
| New spec: `tsc --noEmit`, eslint, prettier | clean |
| Playwright, new database `hsp_f010_qa_e`, jar as `hsp_app` (`local`), `next start` on a fresh build, real Mailpit | `dev-f010-e.spec.ts` 1 of 1, `tester-f010-e.spec.ts` 1 of 1; full suite left to CI e2e |
| CI | run 50856702430 on `c198450`: frontend and e2e green (incl. `tester-f010-e.spec.ts`), backend red on my own test: `MoneyTypesTesterIT.parallelPressesOfOneFlatSendOneReminder` waited at a 10-party barrier on the common fork-join pool, which has one thread on the CI runner (a tester test bug, not a product defect). Fixed in the next commit (own thread pool, also in `NotificationStoreBulkTesterIT`); both classes re-run green locally. CI 50859291985 on `a2878a6` (the fix): backend, frontend, e2e all green; there `NotificationTimingIT` hook 8.7 %, inbox 16.2 s for 2,400, Deliveries 4.3 s |
Servers I started (backend PID 23660, web PID 3028) were stopped by PID; the database was dropped.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (F-010 slice E rework: BUG-6) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` section 12 and the tester tests are committed and pushed; status "Rework – dev" |
| **Command** | `/next-step F-010` (developer agent) |
| **Waiting on you** | Optional: the Manager or you may rule instead that the AC-1.6 inbox limit is meant for CI-class hardware; then BUG-6 closes by ruling, not by code |

**Copy-paste prompt:**
> Use the **developer** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), slice E rework: **BUG-6** (Major).
> 1. Read first: `CLAUDE.md` → `04-test-report.md` section 12 (12.1 row AC-1.6, 12.3 BUG-6, 12.5) → `01-requirements.md` AC-1.6 → `02-design.md` 5.2, 5.3, D-16, 9.3 traps 1 and 11 → `03-dev-notes.md` 11.3 no. 4 and 10, 11.7 → the latest note in `HANDOFF.md` (tester → developer).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Task: AC-1.6 says "about 6,000 Recipients"; with 6,000 the inbox took 63.5 s and 66.4 s alone on the local set-up (limit 60 s). Make the expansion cheaper per Recipient (for example batch the `notification` / `inbox_item` / `delivery` inserts per request or per round, as was done for the requests) without changing what is written; keep trap 1 (no expansion in the caller's transaction). Then remove the `@Disabled` of `backend/src/test/java/com/hsp/billing/NotificationTimingTesterIT.java` (do not change its numbers or limits) or raise `NotificationTimingIT` to about 6,000 Recipients. Report the timing alone and in CI.
> 4. Do not weaken any F-004, F-005 or slice A to E test, including `MoneyTypesTesterIT` and `NotificationStoreBulkTesterIT`. One full run plus CI; run the timing tests with nothing else on the machine; stop any server you start by PID.
> 5. Finish with `plan-check`, `handoff` (next: tester, short re-check of BUG-6) and your own ▶ START NEXT AGENT block.

# 13. Round 6: re-check of BUG-6 (tester, 2026-12-22)
**Build:** `7a5eb4e` (code of `c25eef5`: BUG-6 fix `2d74bc2`, `aafbacc`, `598a2bc`, `7298710`; Spring Boot 4.2.1; pnpm overrides) · **CI of the build:** `50961376465` on `c25eef5` and `50963296825` on `7a5eb4e`, both green · **Rule:** re-check round (no local full run; CI is the regression run).

## Verdict: PASS (BUG-6 closed; 0 new defects; 0 Critical, 0 Major open)

## 13.1 BUG-6 / AC-1.6
| Check | Result |
|---|---|
| `NotificationTimingTesterIT` (exactly 6,000 Recipients: 2,000 owners, 400 tenants, 3,600 joint owners; numbers and limits unchanged since my round 5, only `@Disabled` removed in `598a2bc`), run once alone (no other Java or Node process; only the idle local containers) | ✅ bill run 31,639 ms, **hook 821 ms = 2.7 %** (limit 20 %), **inbox 37,992 ms for 6,000 items** (limit 60 s; round 5: 63.5 / 66.4 s), **6,000 Deliveries left Queued in 50,782 ms** (limit 15 min). 37 % under the inbox limit, so not repeated (rule: repeat only within 10 %) |
| Same test on CI (dev notes 12.8, run `50961376465`, with the other ITs) | inbox 52.5 s, hook 4.2 %, Deliveries 11.9 s: green but only 12.5 % under the inbox limit (see 13.4 no. 1) |
| AC-1.6 | ✅ all three limits met with 6,000 Recipients locally and on CI |

## 13.2 Is the `ExpansionRowsIT` change a weakening? No
- The removed test `aRoundInsideACallersTransactionLeavesItsFlushModeAlone` was itself added in the fix round (`aafbacc`), to guard the flush-mode change that `aafbacc` made in the worker. `7298710` took that production change out again (no `FlushMode` left in `src/main`), so the assertion guarded a mechanism that no longer exists.
- The new `aRoundInsideACallersTransactionWritesItsRowsThere` keeps both after-commit checks (one inbox item with the right title, request DONE with 1 Recipient) and adds one: before the caller commits, the `inbox_item` rows are invisible to another connection, which proves a round run in a caller's transaction joins it (`TransactionTemplate`, default `REQUIRED`) and does not commit on its own. That is a stronger check of the transaction behaviour than the old flush-mode check.
- `theExpansionWritesTheseRows` (every column of `notification`, `inbox_item`, `delivery`, pinned on the code before the change in `2d74bc2`) is unchanged and green, so the rows written are the same.
- No other test file changed in the fix round (`git diff 2d74bc2^ HEAD -- backend/src/test web mobile packages`: only `ExpansionRowsIT` + its `expansion-rows.txt`, and the one `@Disabled` line). No F-004, F-005, slice A to E or tester test was touched.
- Small gap, not a defect: the Javadoc says the rows "can be read there before the commit", but the test does not read them inside the caller's transaction; the after-commit check covers the outcome.

## 13.3 Tests run (local, `mvn -o verify`, notification package + named classes, timing tests excluded)
| Set | Result |
|---|---|
| Unit tests `com/hsp/notification/**/*Test` | 133 run, 0 failed |
| IT `com/hsp/notification/**/*IT` + `ExpansionRowsIT` (2), `NotificationStoreBulkTesterIT` (5), `MoneyTypesTesterIT` (8) | 195 run, 0 failed, 0 skipped |
| `NotificationTimingTesterIT` alone | 1 of 1 green (13.1) |
| Regression | CI `50963296825` on `7a5eb4e` (backend, frontend, e2e) green; CI of this report's commit: see 13.5 |
Logs: `backend/target/qa-bug6-timing.log`, `backend/target/qa-bug6-pkg.log` (not committed).

## 13.4 Observations (not defects)
1. On CI the 6,000-Recipient inbox took 52.5 s (developer locally 53.1 s), 7.5 s under the limit. My local run was faster (38.0 s), so the figure varies with machine load. If the CI runners slow down, `NotificationTimingTesterIT` may turn red without a code change; the developer's next step (render Templates once per distinct Value set, dev notes 12.5) is the known remedy. For the Manager to keep in mind at phase end.
2. Deliveries left Queued in 50.8 s locally (dev 25.2 s, CI 11.9 s); limit 15 min, far away.
3. For the security-tester (slice E round): Spring Boot 4.2.0 → 4.2.1 (Tomcat 11.0.30, GHSA-hjgg-fgrg-v37h) and root `pnpm.overrides` `plist` ^5.0.1 / `parse5` ^8.1.1 (dev notes 12.7) were made in this round and need a look.

## 13.5 CI of this commit
This round adds only documents (no code or test change), so the regression run is CI `50963296825` on `7a5eb4e` (backend, frontend, e2e green; same code). CI of the commit that adds this section is checked before the hand-off and named in the `HANDOFF.md` note.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (F-010 slice E security round) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` sections 12 and 13 committed and pushed, status "Testing done (slice E, BUG-6 closed)" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Nothing. Do not merge anything: F-010 is not Done |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), **slice E (money types) security round**.
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (slice A SEC-1 R-6 and SEC-2, OBS-2; slices B to D) → `06-manager-review.md` rulings 4a (R-6a), 4b (UNKNOWN_TYPE), 4e, B4 (SEC-4, SEC-5, M-1) → `03-dev-notes.md` sections 11 and 12 (incl. 12.7) → `04-test-report.md` sections 12 and 13 → `01-requirements.md` US-14 to US-17, AC-1.6, AC-4.6 → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-22).
> 2. Work on branch `feature/F-010-notification-service` (`git switch feature/F-010-notification-service`). Never commit to `housing_society_1`, never force-push, never use `--no-verify`.
> 3. Check before starting: the F-010 status is "Testing done (slice E, BUG-6 closed)", the working tree is clean and CI of the head is green (`gh run list --branch feature/F-010-notification-service --limit 2`). Otherwise stop and report BLOCKED.
> 4. Your task: security-test slice E (money types: dues reminders single and bulk, automatic reminders, `BILL_ISSUED`, `PAYMENT_RECORDED`, `BILL_RUN_FAILED`) → add the slice E part to `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: SEC-1 gate (R-6a: money items follow the person's current role; a former owner now tenant never sees owner-time figures), a tenant never sees opening dues, advance or other dues in any Channel (inbox, push, e-mail), Admin/Treasurer only for manual and bulk reminders (other roles, other society, other flat), the 500-flat cap and 24 h rule as abuse limits, hostile names in every Channel text, logs with ids and codes only, Values kept in DONE requests (OBS-2 is T-END, not a finding now). Also check the dependency changes of this round (dev notes 12.7): Spring Boot 4.2.0 → 4.2.1 (Tomcat 11.0.30 for GHSA-hjgg-fgrg-v37h) and the root `pnpm.overrides` `plist` ^5.0.1 / `parse5` ^8.1.1 (ESM packages loaded by `require` in build/test tooling). Watch out: the BUG-6 batching (`RecipientFinder.findAll`, `FlatResidentsResolver.candidatesOfAll`, `NotificationStore.insertExpansion`) must not mix Recipients, contact facts or Preferences between requests, flats or societies of one batch.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

# 14. Round 7: short re-check of T-END with the slice E review additions E5 (tester, 2026-12-22)
**Build:** `30ef1f0` (T-END code `7233902`, `3ba3934`, `c5d6c61`, `3570caa`, `5bc0056`, `a0f6185`) · **CI of the build:** `50989172726` green (attempt 2; attempt 1 failed on a Maven Central 429) · **Rule:** re-check round: affected classes and their packages locally, CI is the full run · **Sources:** `03-dev-notes.md` 13, `06-manager-review.md` "Slice E review" E4 and E5, `05-security-report.md` slice E SEC-7 row.

## Verdict: FAIL (1 Major: BUG-7, the B-047 trigger; 1 Minor test-only BUG-8, fixed by me; every T-END item itself passes)

## 14.1 T-END checks
| Item (source) | Test cases | Result | Evidence |
|---|---|---|---|
| SEC-7 / T-END-S7 (E4 a): a money Delivery whose person no longer holds a current link of a stored relation to the flat is Skipped `NO_LONGER_LINKED` | TC-S7-1 e-mail Queued, then sale (seller stays Active through flat 2) → Skipped, no sender call, attempt `NOT_SENT` + reason, log shows the reason · TC-S7-2 owner → tenant of the same flat: owner-time mail Skipped, the later tenant reminder (stored `TENANT`) Sent · TC-S7-3 push Held in quiet hours over the night of a sale → Skipped at 07:01, his other flat's push Sent · TC-S7-4 retry after `PROVIDER_BUSY`, link ended meanwhile → Skipped, sender saw one call only · TC-S7-5 rule unit: stored relation vs held relation, empty = any link, pair-exact matching, one query per batch, none without a bound Delivery with a flat · TC-S7-6 turned-round `sec7_…IsSkippedAfterIt` | ✅ | `MoneyDeliveryLinkIT` 4/4, `LinkChecksTest` 5/5, `MoneySecurityTesterIT` 5/5 |
| SEC-7 scope: only relation-bound Categories with a flat; still-linked people, notices and items without a flat still sent | TC-S7-7 in the same round as TC-S7-1: Tia (tenant, still linked) Sent, Otto's flat 2 reminder Sent, a notice of flat 1 to Otto Sent, a notice without a flat Sent · TC-S7-8 (unit) `TEST_NOTICES` with a flat, `ACCOUNT`, `COMMITTEE_ALERTS` with and without a flat, bound Category without a flat: never touched · **TC-S7-9 (tester)** two co-owners of one flat, `PAYMENT_RECORDED` on push and e-mail, one sells (Active through flat 2): both his Channels Skipped `NO_LONGER_LINKED`, nothing on his phone or mail; the other co-owner gets both in the same round · **TC-S7-10 (tester)** owner sells and buys the flat back before the round: his Queued reminder is Sent (current link of a stored relation, same answer as the inbox) | ✅ | `MoneyDeliveryLinkIT.anEmailQueuedBeforeTheSale…`, `LinkChecksTest.otherCategories…`, **new `MoneyDeliveryLinkTesterIT` 2/2** |
| SEC-7 same rule as `InboxItemRepository.VISIBLE` | Code read: bound Category + flat → `(flat, member)` must hold a current link (`moved_out_on is null`, same as `findCurrentOfMember`); empty `audience_relations` = any link; else one held relation among the stored ones. Non-bound flat items: the inbox hides them after a move-out, SEC-7 leaves them (as ruled in E4 a no. 4) | ✅ | `LinkChecks.java`, `InboxItemRepository.java` lines 26-34 |
| `NO_LONGER_LINKED` label in en / hi / mr; contract | en "No longer linked to the flat", hi "अब फ़्लैट से जुड़े नहीं", mr "आता फ्लॅटशी जोडलेले नाही" (hi / mr drafts, Q-E1); every reason enum of the contract has a label in all three | ✅ | `deliveryReason.test.ts` 4/4; `NotificationLogScreen.test.tsx` SEC-7 case; screenshots `S-F010end-S39-no-longer-linked-{en,hi,mr}-{390,1280}` (looked at: label whole, nothing cut) |
| AC-5.6 over every money type (T-END-AC56) | `BILL_ISSUED`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED`, `BILL_RUN_FAILED`, `DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE` × en / hi / mr: From, subject, text, HTML, inbox and push texts without a mobile number, placeholders limited to non-personal Values, hostile Values · end to end: owner and tenant with hostile names get all six resident types on IN_APP / PUSH / EMAIL with no mobile and no other resident's name; family gets none; `BILL_RUN_FAILED` to the committee clean | ✅ | `EmailComposerTest` 28/28 (21 `noMobileNoOtherResidentName` cases), `MoneyContactFreeIT` 1/1 |
| OBS-2 guard by address class (B4 e) | loopback / any-local / link-local literals in any spelling (brackets, trailing dots, case, `::ffff:127.0.0.1`, `2130706433`), catcher names, `*.localhost`, names resolving there (also when only one address is local) refused in strict starts; private relay, public host and unresolvable name allowed; local / test / dev start; message never repeats the host | ✅ | `NotificationChannelGuardAddressTest` 6/6, `NotificationChannelGuardTest` 4/4 (unchanged) |
| Log type cell as a link (AC-13.1, B4) | underline, focus ring, `href` to the details, reached with Tab; Playwright: focus + Enter → `/notification-log/<id>` | ✅ | `NotificationLogScreen.test.tsx`; Playwright step; `S-F010end-S39-*` |
| S-40 recipients column at 1280 px (T-END-S40, E4 h 2) | wider dialog (`sm:max-w-xl`), name + relation on one line, each Channel piece unbroken on wide screens | ✅ | `SendReminderDialog.test.tsx` layout test; `S-F010end-S40-hi-1280` looked at: names and Channel pieces on one line each |
| Playwright flow (design 9.1 T-END) on a new empty DB | Treasurer sends the BL-102 reminder (2 people) → log link → details; owner Bela opens it → Open → My dues with the same figure; tenant Vikram sees his own smaller amount, never the owner's and never the 1,500.00 opening dues | ✅ 1/1 (39.6 s) | `web/e2e/dev-f010-end.spec.ts` on new DB `hsp_f010_qa_end` (setup + backend jar as `hsp_app`, profile local, `next start`), 22 screenshots to the session scratchpad; servers stopped by PID, DB dropped |
| Dev notes AC table 13.8 names AC-5.6, AC-18.5, AC-18.7 | AC-18.5: `DuesReminderIT` (`DUES_REMINDER_SENT`), `SocietyNotificationSettingsIT.concurrentChangeAndAudit`, `EmailConfirmationIT.rightWrongAndFiveWrong`; AC-18.7: three 429 tests with `RATE_LIMITED` and `retryAt` | ✅ | test names checked in the code (all exist and assert what the table says) |
| `ExpansionRowsIT` (E4 f) | now reads the row inside the caller's transaction (1) and not from another connection (0) | ✅ | `ExpansionRowsIT` 2/2 |
| `NotificationTimingTesterIT` (B-047 watch) | run once alone, nothing else running | ✅ | bill run 31,209 ms, **hook 761 ms = 2.5 %** (limit 20 %), **inbox 36,982 ms for 6,000** (limit 60 s, 38 % under, not repeated), Deliveries Queued in 49,608 ms (limit 15 min) |

## 14.2 Was any test weakened? No (only `sec7_…` turned round, as ruled)
`git diff 0e04ad1..30ef1f0 --numstat` over `*Test*`, `*IT*`, `*.spec.ts`, `*.test.ts*`: 11 files, 1,047 lines added, 11 removed. All 11 removed lines are in `MoneySecurityTesterIT`: the class Javadoc line about SEC-7, the `sec7_…` Javadoc and name, and its `SENT` assertion, replaced by `SKIPPED` + `NO_LONGER_LINKED` + "nothing reached the e-mail sender" (set-up unchanged). `ExpansionRowsIT`, `EmailComposerTest`, `NotificationLogScreen.test.tsx`, `SendReminderDialog.test.tsx` only gained lines; `NotificationChannelGuardTest` is unchanged; the other six are new files.

## 14.3 Tests run (local, `mvn -o verify`, timing tests excluded except the one alone run)
| Set | Result |
|---|---|
| Named T-END classes (`LinkChecksTest`, `EmailComposerTest`, `NotificationChannelGuard*Test`; `MoneyDeliveryLinkIT`, `MoneyContactFreeIT`, `MoneySecurityTesterIT`, `ExpansionRowsIT`) | 43 unit + 12 IT, 0 failed |
| Packages: unit `com.hsp.notification.**`, `com.hsp.flat.**` | 177 run, 0 failed |
| Packages: IT `com.hsp.notification.**`, `com.hsp.flat.**`, `Money*IT`, `DuesReminder*IT`, `BillingNotificationAudienceIT` (incl. my new class) | 386 run, 0 failed, 0 skipped (71 classes) |
| `NotificationTimingTesterIT` alone | 1/1 (14.1) |
| Front end: shared `i18n` (5 files), web `components/notifications` + `components/payments` (16 files) | 33 + 85 passed |
| Playwright `dev-f010-end.spec.ts` | 1/1 |
Logs (not committed): `backend/target/qa-tend-classes.log`, `qa-tend-own.log`, `qa-tend-packages.log`, `qa-tend-timing.log`, `qa-tend-e2e.log`.

## 14.4 Tests added by the tester (round 7)
- `backend/src/test/java/com/hsp/billing/MoneyDeliveryLinkTesterIT.java` (2): TC-S7-9 co-owners on push and e-mail with `PAYMENT_RECORDED`; TC-S7-10 sell and buy back before the round.
- `web/e2e/dev-f010-end.spec.ts` (developer spec, test-only fix for BUG-8): the tenant step now waits for the details URL and for `inbox-item-body` to show "… BL-102 are ₹<amount>." before it reads the text. The assertion is stricter than before (it now also needs the amount), nothing was loosened. Passed 3 of 3 locally on another new DB (`hsp_f010_qa_end2`, dropped).

## 14.5 Observations (not defects)
1. The SEC-7 check in `NotificationDispatcher` (dev deviation 1) cannot fire today: the dispatcher sends only types with transient Values (the e-mail code, `ACCOUNT`, no flat); `DuesReminderService.requestNow` leaves its Deliveries Queued for the worker, which is where SEC-7 acts (tests show `QUEUED` after the send). Harmless and defensive; the deviation text "requestNow path" should be read as "the dispatcher path".
2. The S-39 `NO_LONGER_LINKED` screenshots show a Delivery marked by SQL (dev deviation 5); the behaviour itself is proved by `MoneyDeliveryLinkIT` and my class.
3. A non-relation-bound item of a flat (a notice) is hidden in the inbox after a move-out but its push / e-mail still goes out: this is what E4 a no. 4 asks for, recorded so the security tester sees it was checked.
4. hi / mr `NO_LONGER_LINKED` labels are drafts (Q-E1, product owner).

## 14.6 CI of this commit
Regression is CI (re-check round, no local full run). CI `51000778626` on `905d065` (this section's first commit, with my new test): **backend, frontend, e2e green**; IT 1,038 run, 0 failed, 1 skipped (the old `PeopleTesterIT` skip; 1,036 + my 2), `MoneyDeliveryLinkTesterIT` 2/2.

In that run `NotificationTimingTesterIT` took **59.1 s** for the 6,000-item inbox (limit 60 s, hook 4.4 %, Deliveries 12.0 s): green, but over the 54 s line of ruling E4 (d) / B-047. The next CI run, `51003087369` on `02d1fbb` (a documents-only commit that records the figure above), **failed** in the backend job on exactly this test: inbox **64.0 s** for 6,000 (hook 4.7 %, Deliveries 14.9 s); all other tests green (IT 1,038 run, 1 failed, 1 old skip); frontend and e2e green. See BUG-7.

I did not re-run the failed job to get it green: B-047 names "fails once without a code change" as its trigger, so a re-run would only hide it.

The run after that, `51005655909` on `2b1df49` (documents only), had the backend job **green** but `NotificationTimingTesterIT` again over the line (inbox **55.9 s**, hook 4.0 %), and the **e2e job red**: `dev-f010-end.spec.ts` failed at "the tenant figure" (101 other e2e tests passed). That is BUG-8 (a race in the spec, not in the product), fixed by me test-only. CI `51009379895` on `4143907` (with the fix): **backend, frontend, e2e green**; unit 661, IT 1,038 (0 failed, 1 old skip), e2e 102 passed incl. `dev-f010-end.spec.ts`; `NotificationTimingTesterIT` inbox 48.2 s. CI timing over the last six runs: 15.7, 49.1, 59.1, 64.0 (red), 55.9, 48.2 s.

## 14.7 Defects
| ID | Severity | Title | Steps | Expected | Actual | Where |
|---|---|---|---|---|---|---|
| BUG-7 | **Major** | AC-1.6 inbox timing fails on CI without a code change: the B-047 trigger fired | Push any commit; CI backend job runs `NotificationTimingTesterIT` (6,000 Recipients) inside the full IT suite | Inbox of 6,000 Recipients within 60 s (AC-1.6), with the margin B-047 asks for (at most 54 s on CI) | CI inbox figures on the same expansion code: 15.7 s (`50986653009`), 49.1 s (`50989172726`), **59.1 s** (`51000778626`), **64.0 s, red** (`51003087369`, documents-only commit), **55.9 s** (`51005655909`, documents-only commit). Both B-047 conditions are met: over 54 s on CI twice in a row, and a failure without a code change. Locally alone: 37.0 s (mine), 51.6 to 57.6 s (developer). T-END did not cause it (SEC-7 acts at send time, not in the expansion) | `NotificationProcessor` / `NotificationStore.insertExpansion` / `TemplateRenderer` (expansion path); `backend/src/test/java/com/hsp/billing/NotificationTimingTesterIT.java:111` |
| BUG-8 | Minor (test only) · **fixed by the tester** | The T-END Playwright flow is flaky: the tenant step can read the page before the details are shown | CI `51005655909` e2e: Tenant opens "Dues reminder for BL-102" from the inbox; the spec checked `main` for "… BL-102 are " (words that the inbox list preview also has), then read `main` once | The tenant's own figure is read from the details page | `tenantAmount` empty → "the tenant figure" failed; the check passed on the list and the read happened while the details were loading. Product behaviour is right (my local runs and earlier CI runs show the tenant's own amount) | `web/e2e/dev-f010-end.spec.ts` line 175 (now waits for the URL and `inbox-item-body` with the amount) |

**Why Major and not a watch item any more:** AC-1.6 is not reliably met on CI: of the last six CI runs on the same expansion code, three were over 54 s and one failed (on a documents-only commit). A gate that turns red without a code change can block the pull request and every later stage at random, and the Manager's ruling E4 (d) / B-047 names exactly this case and its remedy: render each Template once per distinct Value set (dev notes 12.5), before the work continues. The developer must not change the test's numbers or limits.

# 15. Round 8: short re-check of BUG-7 (B-047 remedy, AC-1.6 inbox timing) (tester, 2026-12-22)
**Build:** `7ff4db3` (BUG-7 code `ce9ffc5`, `ca9a958`, `778ab03`) · **CI of the build:** `51035777619` green · **Rule:** re-check round: affected classes and their packages locally, CI is the full run (no local full run) · **Sources:** `03-dev-notes.md` 14, sections 14.6 / 14.7 above, `docs/PROJECT_PLAN.md` B-047.

## Verdict: PASS (BUG-7 closed; 0 new defects; 0 Critical, 0 Major open)

## 15.1 BUG-7 / AC-1.6 timing (limit 60 s; B-047 line 54 s on CI)
| Run | `NotificationTimingTesterIT` (6,000 Recipients) | `NotificationTimingIT` (2,400) |
|---|---|---|
| Local, alone, nothing else running (tester) | run 19.7 s, **hook 606 ms = 3.2 %** (limit 20 %), **inbox 12,514 ms**, 6,000 Deliveries out of Queued in 27.5 s | not run (dev 11.5 s; CI below) |
| CI `51028522416` on `778ab03` (read from the log) | hook 4.3 %, **inbox 4,252 ms**, Deliveries 11.7 s | hook 8.9 %, **inbox 2,466 ms**; reminder items after 8.4 s |
| CI `51031217518` on `0179995` (attempt 2 after a Maven Central 429 at osv-scanner) | hook 4.3 %, **inbox 4,261 ms**, Deliveries 11.6 s | hook 7.6 %, **inbox 2,490 ms**; reminder items after 8.5 s |
| CI `51035777619` on `7ff4db3` | hook 4.9 %, **inbox 4,652 ms**, Deliveries 11.6 s | hook 9.7 %, **inbox 2,735 ms**; reminder items after 8.0 s |
| CI `51047631721` on `93ff058` (this round) | hook 6.1 %, **inbox 3,588 ms**, Deliveries 8.5 s | hook 9.2 %, **inbox 1,921 ms**; reminder items after 5.8 s |

Before the fix on CI: 15.7, 49.1, 59.1, 64.0 (red), 55.9, 48.2 s. Every CI run since the fix is under 5 s, more than 10 times below the 54 s line; the spread has gone (4.25 to 4.65 s), which fits the developer's cause (plans on fresh statistics, 14.2 no. 3). Both timing test files are unchanged (numbers and limits).

## 15.2 Checks
| Item (focus) | Test cases | Result | Evidence |
|---|---|---|---|
| Same rows | `ExpansionRowsIT.theExpansionWritesTheseRows` (every column of every Notification, Inbox item, Delivery) and trap 1 (`aRoundInsideACallersTransaction…`), file and `expansion-rows.txt` unchanged | ✅ | `ExpansionRowsIT` 2/2 |
| Render once per (language, Values) of a request; per-person Values and languages keep their own text; hostile Value cleaned for all, warned once per request; a Template error fails only its own request | dev `RenderOnceIT` (five requests, two flats, one batch) · code read: `RenderKey(language, merged Values)` is a map local to `expandOne` (one request), `Value` types are records (content equality), `cleanedPlaceholders` still collected per Recipient | ✅ | `RenderOnceIT` 1/1, `NotificationProcessing*IT` in the package run |
| No mixing of requests, flats, relations, societies in one batch | dev/sec `MoneySecurityTesterIT.oneBatchNever…` (owner of one flat, tenant of another, same batch, own figures) · **TC-B7-1 (tester, new `MoneyBatchTesterIT`)**: one batch of 12 requests: 6 `BILL_ISSUED` (December and January, three flats), 1 `PAYMENT_RECORDED`, 3 `DUES_REMINDER`, 1 `DUES_OVERDUE`, 1 `TEST_NOTICE` (no audience) · each of 6 people × 6 bills + the payment: an inbox item exists **exactly when** his own `GET /api/v1/my-bills/{id}` / `my-payments/{id}` opens it (Pia owner of flat 1 and tenant of flat 2 from 10-Dec: not flat 2's December bill, her flat 2 items marked `TENANT`; Sia owner since 15-Dec: the still-open December bill, as US-15 shows her; Tej tenant whose link has no own date: the tenancy's 10-Dec counts; Eli's ended link: nothing; Fay family: only the notice) · Recipients and relations per reminder = the single-request preview · every reminder carries the person's own "My dues" total for that flat (Pia's in Hindi, Raj's in English, Pia's tenant figure never in Raj's text and the reverse) · the notice reaches Pia and Fay with its own Value and no ₹ figure · a second society's notice pending at the same time stays PENDING during this batch, then reaches only its own owner; no row of one society carries the other's text | ✅ | `MoneyBatchTesterIT` 1/1. Mutation check: with the flat filter of `refineOne` removed (temporary, reverted, not committed) the test fails at the per-request Recipients assertion |
| One-table link reads give the same answers (planner cause) | dev `FlatLinkRowsIT` (owner with since date, tenant with no own date → tenancy date, family left out, ended link left out, deleted flat, deleted wing, other society; batch = one-member read), green on old and new code per the developer · code read: `FlatLink.flatId` / `tenancyId` are `insertable=false, updatable=false` copies; `FlatLink`, `Flat`, `Tenancy` keep their `@SQLRestriction` in the new one-table queries; a deleted tenancy gives no date as the left join did · my TC-B7-1 covers the same cases through the money audience end to end | ✅ | `FlatLinkRowsIT` 1/1, `FlatBillingFactsIT` 2/2, `BillingNotificationAudienceIT` 5/5 |
| `NotificationAudience.refineAll`: each Recipient gets exactly the figures of his own "My dues" | Code read: bills / payments read by the ids the batch's Sources name, viewer links keyed by member and filtered to the request's own flat; the default `refineAll` calls `refine` one by one; `RecipientFinder` checks the audience answered every request (else the batch fails and is retried one by one) · TC-B7-1 figures vs `/api/v1/my-dues` | ✅ | `MoneyBatchTesterIT`, `MoneySecurityTesterIT` 5/5, `MoneyTypesTesterIT` 8/8 |
| Bulk store and SEC-7 untouched | `NotificationStoreBulkTesterIT`, `MoneyDeliveryLinkIT`, `MoneyDeliveryLinkTesterIT` | ✅ | 5/5, 4/4, 2/2 |

## 15.3 Was any existing test changed? No
`git diff 695425b..HEAD --stat -- backend/src/test web/e2e`: only the two new files `FlatLinkRowsIT.java` (134 lines) and `RenderOnceIT.java` (137 lines); nothing changed, deleted or disabled. My commit adds one new file only.

## 15.4 Tests run (local, `mvn -o verify`)
| Set | Result |
|---|---|
| `NotificationTimingTesterIT` alone | 1/1 (15.1) |
| Packages: unit `com.hsp.notification.**`, `com.hsp.flat.**`, `com.hsp.billing.**` | **268 run, 0 failed** |
| Packages: IT `com.hsp.notification.**`, `com.hsp.flat.**`, `com.hsp.billing.**` (both timing tests excluded; incl. every named class and my new one) | **652 run, 0 failed, 0 skipped** |
Logs (not committed): `backend/target/qa-bug7-timing.log`, `qa-bug7-packages.log`, `qa-bug7-own.log`, `qa-bug7-mut.log`.

## 15.5 CI of this round
Regression is CI (re-check round, no local full run). CI `51047631721` on `93ff058` (my test, report, plan, handoff): **backend, frontend, e2e green** at the first attempt; unit 661, IT 1,041 run (0 failed, 1 skipped: the old `PeopleTesterIT` skip; 1,040 + my 1), `MoneyBatchTesterIT` 1/1; front end 311 + 219 passed; e2e 102 passed. `NotificationTimingTesterIT` inbox 3.6 s: four CI runs in a row under 5 s since the fix.

## 15.6 Tests added by the tester (round 8)
- `backend/src/test/java/com/hsp/billing/MoneyBatchTesterIT.java` (1): TC-B7-1 (15.2).

## 15.7 Observations (not defects)
1. B-047 named rendering as the remedy; the measured cause was elsewhere (dev deviation 14.9). Rendering once per (language, Values) is done as asked; the timing gain comes from the batched audience and the one-table link reads. Same rows, so nothing for the product owner.
2. A big society right after a flat import (F-003) could have hit the old planner state in production; the one-table reads remove that exposure too (dev 14.2 no. 3). For the security tester: `NotificationAudience.refineAll` is a new SPI default and `FlatLink` has two new read-only column copies; neither widens who sees what in my checks.
3. `FlatRecipients.currentLinks` still reads a tenant's tenancy date through the lazy `tenancy` of the entity when the link has no own date (one query per such link, as before). Not part of BUG-7; it did not show in the timing.
