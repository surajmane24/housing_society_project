# F-025 Login codes by e-mail: Developer notes

**Author:** developer · **Date:** 2026-12-27 · **Round:** 1

These notes grow by slice (design section 9). Done so far: **slice 0** and **slice A**. Slices B to E and End are open.

## 1. Task checklist

- [x] T-0.1 B-081: the start time of a provider call is set before its state
- [x] T-0.2 B-086: Maven cache with `restore-keys`, the download step in `e2e`
- [x] T-0.3 both pushed in this order, CI green in all four jobs
- [x] T-A1 `V29`, `MailClass`, `MailBudget`, `MailBudgetStore`, settings, guard, build rules
- [x] T-A2 `EmailSender` on `MailBudget`, `.accountMail()`, `SOCIETY_EMAIL_LIMIT`, log lines, place per target address
- [x] T-A3 `MailBudgetIT`, `MailAddressLimitIT`
- [ ] Slices B, C, D, E, End

## 2. Slice 0

### 2.1 B-081 (AC-1.1 to AC-1.3)

**Cause.** `DeliveryWorker.SendTask.call` set the state `STARTED` and only then the start time. A thread that looked in between counted its wait from 0, gave the message up at once and stored `FAILED INTERRUPTED`, which is never sent again.
**Repair.** The time first, then the state. Nothing else changed.

**Proof (AC-1.2), `SendTaskOrderTest`, a hook stops the send thread between the two steps:**

| Code                                     | Result                                                                                                                                                                                                                                                                                                                  |
| ---------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Old order (state, hook, time), in a copy | **red**, 2 of 2 tests: "still waiting, neither an answer nor given up … but was: ExecutionException: TimeoutException" after 0.017 s with a wait of 30 s. The second test (withdrawn between the two steps) is red too, because with the old order the call can no longer be withdrawn there; it is a check of the new order, not of the fault |
| New order (time, hook, state)            | **green**, 2 of 2                                                                                                                                                                                                                                                                                                       |

**Both tests that were red by chance have this one cause.** In the CI logs the line "no answer from the provider in time" stands in the red test each time:

| Test                                                 | Where                                                                    | What the log shows                                                                                                                     |
| ---------------------------------------------------- | ------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------- |
| `EmailNoDoubleSendIT.connectionRefusedIsRetriedLater` | CI 51993262961, attempt 1                                                | Delivery `EMAIL TEST_NOTIFICATION` given up in a test that took 0.066 s in all; the wait is 30 s                                       |
| `NoticeTimingIT.sixThousandReaders`                  | the two red CI runs of F-012, 51945493780 and 51966547012 | one Delivery `PUSH NOTICE_PUBLISHED` given up, then line 131 of the test (every push is `SENT`) fails |

The other lines with this text in the same logs (`PUSH TEST_NOTICE`) belong to tests that make a slow provider on purpose; they are there in green runs too.

**The same mistake elsewhere:** looked for in everything that shares state between threads in the sending code: `DeliveryWorker` (also `withdraw` and the field `future`, which is written before anybody else can wait on it), `NotificationDispatcher`, `NotificationWorker` (`running` before the thread starts), `NotificationProcessor`, `RecordingPushSender`, `LoginCodeDispatcher`, `WrongCodeWatch` (compare-and-set). None found.

### 2.2 B-086 (AC-1.4, AC-1.5)

- The three Java jobs use one `actions/cache` step (v6.1.0, pinned by commit hash) with the key `maven-<os>-<hash of pom.xml>` and `restore-keys: maven-<os>-`.
- `e2e` runs `.github/scripts/maven-download.sh` and builds its jar offline, like the other two jobs.
- Small addition to the design: the cache also holds `~/.m2/wrapper/dists`. `cache: maven` of `setup-java` kept Maven itself in a cache of its own; without this path every job would download it again.

**CI proof with a changed `pom.xml`** (one comment line, commit `780eb5f`, run 52008152128): the new key is `maven-Linux-dfa2fbed…`, and all three Java jobs log "Cache restored from key: maven-Linux-893fb7a4…", the cache of the run before. Each download step passed at its first try, no answer 429 in any of the three logs. **Limit of this proof:** a comment brings no new library. After a real upgrade only the new files are downloaded; that has not been seen yet, and a 429 for such a file is still possible (then the 3 tries help).

### 2.3 AC-1.3: 20 rounds each

`NoticeTimingIT` and `EmailNoDoubleSendIT#connectionRefusedIsRetriedLater`, 20 rounds in a row, each round in a new Java process with a new database, on this computer, on the repaired code of slice 0: **20 of 20 green for both**, "no answer from the provider in time" 0 times in the 20 logs. One round of `NoticeTimingIT` took 106.9 to 148.2 s. This is the watch, not the proof (the fault was about 1 in a million calls); the proof is 2.1.

### 2.4 CI of slice 0

Run 52003308521 on `077fe4c`, attempt 1: **green in all four jobs.** Slice A was started after that.

## 3. Slice A: mail limits (US-2, B-045)

### 3.1 What was built

- `V29__mail_classes.sql`: `mail_daily_count`, `mail_address_attempt`, `hsp_rls.active_society_count()`, `hsp_rls.purge_mail_counters()`. `email_daily_count` stays and is no longer written.
- `MailBudget.take(class, society)`: the place of the installation and the share of the society in one short transaction; a refused share gives the place of the installation back.
- `MailBudget.takeForAddress(purpose, hash)`: 3 proof codes and 10 login codes an hour per mailbox, in the transaction of the caller, under a lock for the address.
- `EmailSender` asks by the class of the type. `EMAIL_CONFIRMATION_CODE` and `TEST_NOTIFICATION` are account mails. New reason `SOCIETY_EMAIL_LIMIT` (en, hi, mr; contract regenerated).
- Log lines at 80 % and at the limit; the three limits at the start.
- Settings `hsp.notification.email.limits.*`; `HSP_MAIL_LOGIN_PER_DAY`, `HSP_MAIL_ACCOUNT_PER_DAY`, `HSP_MAIL_OTHER_PER_DAY`; the old `HSP_MAIL_DAILY_LIMIT` still sets the last one. The start-up guard refuses values that are not positive and, in strict mode, more than 100 times the default.

### 3.2 Files

- **Backend, new:** `V29__mail_classes.sql`, `notification/api/MailClass`, `notification/email/MailBudget`, `MailBudgetStore`; tests `MailBudgetTest`, `MailBudgetIT`, `MailAddressLimitIT`, `SendTaskOrderTest`.
- **Backend, changed:** `DeliveryWorker`, `EmailSender`, `EmailStore`, `EmailConfirmationService`, `NotificationCleanupJob`, `NotificationEmailProperties`, `ChannelSetup`, `F010NotificationTypes`, `NotificationTypeDefinition`, `DeliveryReason`, `StartupSettingsGuard`, `application.yml`, `pom.xml` (comment); build rules and inventories (`GuardRails`, `SqlNameRules`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `HealthAndFlywayIT`).
- **Shared:** `api/openapi.json`, `api/schema.d.ts`, three language files. **Web, mobile:** no file; the notification log shows the new label through the shared texts.
- **Other:** `ci.yml`, `README.md`, `.env.example`, `docs/FEATURE_REGISTRY.md`.

### 3.3 Reuse

Reused: `AdvisoryLock`, `BusinessTime`, `HmacHasher`, `RATE_LIMITED` with `retryAt`, the pattern of the narrow functions, `checkRange` of the guard, `RecordingSender`, `MailpitSupport`, `NotificationWorld`. New and reusable: `MailBudget`, `MailClass` (registry updated: yes).

### 3.4 Do the tests catch a fault? (changed code in a copy only)

| Change in `MailBudget`                              | Result                                                                                                                                                                                                          |
| --------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| No roll-back when the share is refused              | red, 3 tests                                                                                                                                                                                                    |
| All classes on one counter                          | red, 3 tests                                                                                                                                                                                                    |
| Day in UTC instead of India                         | red, 4 tests                                                                                                                                                                                                    |
| No lock for the address                             | **first green: the test was too weak.** It now has a pause between "count" and "insert"; red without the lock, green with it                                                                                    |

The code of slice A was written before these tests, not after them; the changes above stand in for "red first".

### 3.5 Old tests that changed

| Test                                    | Change                                                                             | Why                                                                                                                                  |
| --------------------------------------- | ---------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| `EmailDeliveryIT.dailyLimitSkipsAndOneLogLine` | counts in `mail_daily_count`, starts at 199 of 200 instead of 1,999 of 2,000 | it sends the test message, which is now an account mail (AC-2.1). It still asks for one sent, two skipped, one line, no address |
| `EmailDailySlotIT`                      | reads the new counter of the class `ACCOUNT`                                       | same reason; the numbers asked for are the same                                                                                      |
| `EmailSenderTest`, `ChannelSetupTest`   | new constructor arguments, more checks                                             | the sender asks `MailBudget`                                                                                                         |

No test was deleted, skipped, repeated or loosened.

## 4. How to run and test

```
cd backend
./mvnw -Dtest='SendTaskOrderTest,MailBudgetTest,EmailSenderTest,ChannelSetupTest,StartupSettingsGuardTest' \
       -Dit.test='MailBudgetIT,MailAddressLimitIT,EmailDeliveryIT,EmailConfirmationIT,EmailDailySlotIT' verify
```

Needs Docker (own PostgreSQL and Mailpit containers). No seed data: the tests make their own societies and people.

## 5. Results

| What                                                                                 | Run         | Passed                                                | Failed |
| ------------------------------------------------------------------------------------ | ----------- | ----------------------------------------------------- | ------ |
| Local, unit tests and build rules after T-A1                                         | 236         | 236                                                   | 0      |
| Local, unit tests and build rules after T-A2                                         | 136         | 136                                                   | 0      |
| Local, 9 affected integration classes, first try                                     | 50          | 48                                                    | 2: wrong expectations in the new `MailBudgetIT` (a limit of 4 has no 80 % step; the installation limit comes before the share of the third society). Test corrected, product code unchanged |
| Local, all of `com.hsp.notification`, contract export, permission tests              | 260         | 260                                                   | 0      |
| Local, `pnpm lint`, `typecheck`; Vitest i18n of `shared`                             | 39 tests    | 39                                                    | 0      |
| CI 52003308521 (`077fe4c`, slice 0), attempt 1                                       | four jobs   | green                                                 | 0      |
| CI 52008152128 (`780eb5f`, slice A), attempt 1                                       | 1,480 unit + 1,969 integration | green in all four jobs, 1 integration test skipped as before | 0      |

CI 52010610143 (`b68a81d`, holds the last code commit `de5c50a`), attempt 1: green in all four jobs. No local full run: CI is the full run. `backend-integration` took 18.1 minutes in 52008152128 (limit 30).

**Not run:** screenshots of the new label in the notification log (no screen changed; AC-15.2 is T-F1), OC-1 to OC-8 (no mail provider), DC-15 and DC-17 (no device).

## 6. Deviations from the design

1. `MailClass` is in `com.hsp.notification.api`, not in `.email`: `NotificationTypeDefinition` (api) uses it, and other modules may use only the api package.
2. The Maven cache also holds the wrapper folder (2.2).
3. The answer when a mailbox had its 3 codes is the same `RATE_LIMITED` with `retryAt` as for the person's own limit. The design did not name one. **Default applied, product owner to review:** a person who typed the address of somebody else can see from it that this mailbox got codes in the last hour, nothing more.

## 7. Known limits and points for later slices

1. **Slice B, `LoginCodeResolver`:** design 5.4 lets this class of `auth` call `MailBudget`, but the build rule `ONLY_THE_NOTIFICATION_API_IS_USED` allows other modules only `com.hsp.notification.api`. Proposal without a new dependency: the port `LoginCodeSender` (in `auth`, implemented in `notification.email`) gets a second method that takes the places. The architect confirms it before T-B3.
2. **A used-up share of a society leaves no line in the log** (design 5.3 logs only the limit of the class). For bills the notification log shows the reason. For login codes there is no such log, so nobody would notice that one society cannot log in any more that day. Question for the architect before T-B3.
3. Login codes are not counted yet: the class `LOGIN` gets its first caller in slice B. AC-2.2, AC-2.4 and the 10 an hour of AC-2.5 are proven on the counters only.
4. The number of active societies is kept for 10 minutes per server, so a new society changes the shares after at most 10 minutes.

## 8. Self-verification (slices 0 and A)

| ID              | Status | Evidence                                                                                                                                                                           |
| --------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| T-0.1, AC-1.1   | ✅     | `DeliveryWorker.SendTask`; `SendTaskOrderTest`                                                                                                                                     |
| AC-1.2          | ✅     | red on the old order, green on the new one (2.1)                                                                                                                                   |
| AC-1.3          | ✅     | 20 of 20 rounds for both (2.3)                                                                                                                                                     |
| T-0.2, AC-1.4   | ✅     | CI 52008152128: "Cache restored from key" under another key in all three Java jobs                                                                                                 |
| AC-1.5          | ✅     | the same run: `e2e` uses the download step; no 429. Only a comment had changed (2.2)                                                                                                |
| T-0.3, AC-1.6   | ✅     | `422298b`, then `077fe4c`, pushed; CI 52003308521 green; first slice A commit `3a87ef2` after it                                                                                    |
| T-A1, AC-2.1    | ✅     | `MailBudgetIT.aFullClassStopsNoOtherClass`, `MailBudgetTest.defaults`, `EmailSenderTest.theClassComesFromTheType`                                                                  |
| T-A2, AC-2.2    | ⚠️     | on the counters: `aFullClassStopsNoOtherClass`; with real mails for the class `ACCOUNT`: `EmailDeliveryIT.theMailClassesDoNotUseEachOthersPlaces`. The login code mail is slice B |
| AC-2.3          | ⚠️     | the same two tests: bills go on when `ACCOUNT` is full. The login code mail is slice B                                                                                              |
| AC-2.4          | ⚠️     | log lines: `MailBudgetIT.oneLineAt80PercentAndOneAtTheLimit`. "The same answer as always" is slice B (`SameAnswerIT`)                                                                |
| AC-2.5          | ⚠️     | confirmation codes: `MailAddressLimitIT` (5 tests). Login codes: only the counter (10 an hour); the mail is slice B                                                                 |
| AC-2.6          | ✅     | `MailBudgetIT` (share, floor, whole limit, number of societies), `EmailDeliveryIT.aSocietyOverItsShareIsSkippedAndTheOthersGoOn`                                                     |
| T-A3, AC-2.7    | ✅     | `twoServersAndARestartCountEveryPlaceOnce`, `twoServersTakeEachPlaceOnceAndThePurposesAreApart`, `EmailDailySlotIT`                                                                 |
| AC-2.8          | ✅     | `theCountersStartAgainAtMidnightInIndia`                                                                                                                                           |
| AC-2.9          | ✅     | `ChannelSetupTest.limitsLineShowsTheThreeLimits`; that the sum fits a provider is OC-3, not run                                                                                     |

**Self-check list:** 1 (viewers): no new view for residents; the notification log keeps its permissions (`*Permission*IT` green). 2 (traps): never edit an applied migration ✅, texts in three languages ✅, address only as keyed hash ✅ (`theAddressIsNeverStoredReadable`). 3: section 6. 4 (inputs): limits `1e2`, `2.5`, `0`, negative, text refused (`mailLimitsAreInRange`); addresses in capital letters and with spaces count as one. 5 (screens): not run, see section 5. 6: section 3.5. 7: `lint`, format check and CI green, run ids in section 5.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice B) |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for T-B1 and T-B2: slices 0 and A are pushed and CI is green. T-B3 waits for the architect's answer to two short questions (notes section 7, points 1 and 2) |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. To review, none approved: Q1 to Q17, Q19, N-1 to N-9 and the new default on a full mailbox. Q18: mail provider and sender domain before the first real person logs in |

**Copy-paste prompt:**
> Use the **developer** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
> 1. Read first: `CLAUDE.md` → `02-design.md` (sections 0, 5.4, 5.10, 7, 9 slice B, 10.2) → `01-requirements.md` (US-3 to US-5, US-7, US-13, US-14) → `03-dev-notes.md` (sections 6 and 7) → ADR-006 and ADR-016 (amendments of 2026-12-27) → the latest note in `HANDOFF.md` (developer → developer, 2026-12-27 03:11).
> 2. Work on branch `feature/F-025-login-codes-by-email` (`git switch feature/F-025-login-codes-by-email`). Never commit to `housing_society_1`.
> 3. Check before starting: slices 0 and A are committed (`de5c50a` is in the history), CI 52010610143 is green, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: build **slice B** (T-B1 to T-B9: login by mail works locally) → deliver the code, one commit per task, pushed with CI green in all four jobs, and `03-dev-notes.md` extended.
> 5. Focus on: T-B1 to T-B9. Before T-B3 get the architect's answer to the two questions in `03-dev-notes.md` section 7 (points 1 and 2). Reuse: `MailBudget`, `EmailSender` (extract `SmtpMail`), `LoginCodeService`, `HmacHasher`, `TemplateCatalogue`, `StartupSettingsGuard`. Watch out: nothing that depends on the number runs before the answer of `/auth/otp`; the lock `otp-mobile` first; no production back door for codes; no code and no full address in any log, record or answer; Hindi and Marathi texts in the same commit; the next migration is V30; OC-1 to OC-8, DC-15 and DC-17 are "not run", never "passed"; do not touch the product owner's containers, ports or build folders; the repository is public.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
