# F-010 Notification service: Test report (slice A, core and inbox)
**Author:** tester · **Date:** 2026-12-21 · **Build/commit:** `7b83f2d` (CI run 50740281209 green) + tester tests · **Round:** 1, slice A only (T-A1 to T-A8)
## Verdict: round 1 FAIL (BUG-1 Major), round 2 PASS (BUG-1 closed, see section 9)
## Verdict: FAIL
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
