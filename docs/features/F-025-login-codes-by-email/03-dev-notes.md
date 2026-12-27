# F-025 Login codes by e-mail: Developer notes

**Author:** developer · **Date:** 2026-12-27 · **Round:** 3 (slice C)

These notes grow by slice (design section 9). Done so far: **slice 0**, **slice A**, **slice B** (section 9) and **slice C** (section 10). Slices D, E and End are open.

## 1. Task checklist

- [x] T-0.1 B-081: the start time of a provider call is set before its state
- [x] T-0.2 B-086: Maven cache with `restore-keys`, the download step in `e2e`
- [x] T-0.3 both pushed in this order, CI green in all four jobs
- [x] T-A1 `V29`, `MailClass`, `MailBudget`, `MailBudgetStore`, settings, guard, build rules
- [x] T-A2 `EmailSender` on `MailBudget`, `.accountMail()`, `SOCIETY_EMAIL_LIMIT`, log lines, place per target address
- [x] T-A3 `MailBudgetIT`, `MailAddressLimitIT`
- [x] T-B1 one rule for an e-mail address on server, web and phone (`f5b50ab`, `e33b6db`)
- [x] T-B2 `V30`: `login_by_mobile`, `confirm_login_email` (`8ccda79`)
- [x] T-B3 the request answers first; two background stages; mail places through `LoginCodePlaces` (`15e691f`, `3f398cd`)
- [x] T-B4 `SmtpMail`, `EmailLoginCodeSender`, texts in three languages (`5fe9abf`)
- [x] T-B5 a code belongs to its address, the login confirms it (`5e83d38`)
- [x] T-B6 strict start, `StartupNotice`, the mail catcher sender deleted (`5a4e1fd`)
- [x] T-B7 every test person has an address; the browser tests read the registered mailbox (`9c69a03`)
- [x] T-B8 S-1 and S-2 on web and phone (`ef29962`)
- [x] T-B9 the tests of the promises, and the two places in the log they found (`1a1670c`)
- [x] AC-3.8 the F-025 mail texts go out in English until they are approved (`6c42e6e`)
- [x] Two login tests no longer depend on rows of other tests (`db2b610`)
- [x] T-C1, T-C2 `V31`, sharing rules, the address in every form request (`5cca925`)
- [x] T-C3 import (`9a53daa`)
- [x] T-C4 `renew-invite`, `mail-check` (`b37c827`)
- [x] T-C5 state of an address, summary, report at the start (`f5472c8`)
- [x] T-C6 web (`a6cbe2f`)
- [x] T-C7 phone (`37829f5`)
- [x] T-C8 every way to create a person (`7f556f0`)
- [ ] Slices D, E, End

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

1. *(answered by the architect, built in T-B3)* **Slice B, `LoginCodeResolver`:** design 5.4 lets this class of `auth` call `MailBudget`, but the build rule `ONLY_THE_NOTIFICATION_API_IS_USED` allows other modules only `com.hsp.notification.api`. Proposal without a new dependency: the port `LoginCodeSender` (in `auth`, implemented in `notification.email`) gets a second method that takes the places. The architect confirms it before T-B3.
2. *(answered by the architect, built in T-B3)* **A used-up share of a society leaves no line in the log** (design 5.3 logs only the limit of the class). For bills the notification log shows the reason. For login codes there is no such log, so nobody would notice that one society cannot log in any more that day. Question for the architect before T-B3.
3. *(done in slice B)* Login codes are not counted yet: the class `LOGIN` gets its first caller in slice B. AC-2.2, AC-2.4 and the 10 an hour of AC-2.5 are proven on the counters only.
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
| T-A2, AC-2.2    | ✅ (slice B, 9.11)     | on the counters: `aFullClassStopsNoOtherClass`; with real mails for the class `ACCOUNT`: `EmailDeliveryIT.theMailClassesDoNotUseEachOthersPlaces`. The login code mail is slice B |
| AC-2.3          | ✅ (slice B, 9.11)     | the same two tests: bills go on when `ACCOUNT` is full. The login code mail is slice B                                                                                              |
| AC-2.4          | ✅ (slice B, 9.11)     | log lines: `MailBudgetIT.oneLineAt80PercentAndOneAtTheLimit`. "The same answer as always" is slice B (`SameAnswerIT`)                                                                |
| AC-2.5          | ✅ (slice B, 9.11)     | confirmation codes: `MailAddressLimitIT` (5 tests). Login codes: only the counter (10 an hour); the mail is slice B                                                                 |
| AC-2.6          | ✅     | `MailBudgetIT` (share, floor, whole limit, number of societies), `EmailDeliveryIT.aSocietyOverItsShareIsSkippedAndTheOthersGoOn`                                                     |
| T-A3, AC-2.7    | ✅     | `twoServersAndARestartCountEveryPlaceOnce`, `twoServersTakeEachPlaceOnceAndThePurposesAreApart`, `EmailDailySlotIT`                                                                 |
| AC-2.8          | ✅     | `theCountersStartAgainAtMidnightInIndia`                                                                                                                                           |
| AC-2.9          | ✅     | `ChannelSetupTest.limitsLineShowsTheThreeLimits`; that the sum fits a provider is OC-3, not run                                                                                     |

**Self-check list:** 1 (viewers): no new view for residents; the notification log keeps its permissions (`*Permission*IT` green). 2 (traps): never edit an applied migration ✅, texts in three languages ✅, address only as keyed hash ✅ (`theAddressIsNeverStoredReadable`). 3: section 6. 4 (inputs): limits `1e2`, `2.5`, `0`, negative, text refused (`mailLimitsAreInRange`); addresses in capital letters and with spaces count as one. 5 (screens): not run, see section 5. 6: section 3.5. 7: `lint`, format check and CI green, run ids in section 5.

## 9. Slice B: login by mail works locally

### 9.1 What was built

1. **The request does nothing that depends on the number.** `/auth/otp` checks the limits, stores hashes and answers. After the commit `LoginCodeDispatcher` works in memory: stage 1 (`LoginCodeResolver`, 2 threads, queue 200) finds the person, reads the address, takes the mail places and arms the row; stage 2 (8 threads, queue 200) sends. A row that was never armed logs nobody in.
2. **Mail places** go through the port `LoginCodePlaces` (`auth`) → `MailLoginCodePlaces` → `MailBudget.takeForLoginCode`, as the architect decided: one own transaction, all places or none. The build rule `ONLY_THE_NOTIFICATION_API_IS_USED` has no exception.
   **Confirmed in the code first:** the application role has no DELETE on `mail_daily_count` and `mail_address_attempt`, so only a roll-back gives a place back. It does have UPDATE on the daily counter (needed to count up); no code lowers it.
3. **A code belongs to the address it was mailed to** (`login_code.mail_hash`). A login with another registered address is "not valid". A login confirms the address and writes `EMAIL_CONFIRMED` with path `login`.
4. **A strict server starts only with a complete mail set-up.** The mail catcher sender, its guard and `deliversToRealPhones()` are deleted. A build rule refuses the words of a second way to a code in the main code and settings.
5. **Screens S-1 and S-2** say where the code went without any part of an address, show the masked number, "Valid for 10 minutes" and the fixed hint.

### 9.2 Files

- **Backend, new:** `auth/service/{LoginCodeMail,LoginCodePlaces,LoginCodeResolver}`, `common/contact/{EmailAddress,ValidEmail}`, `common/config/StartupNotice`, `notification/email/{SmtpMail,EmailLoginCodeSender,MailLoginCodePlaces}`, `V30`.
- **Backend, changed:** `LoginCodeDispatcher`, `LoginCodeService`, `LoginCodeSender`, `LoginCodeStore`, `HspAuthProperties`, `OtpRequest`, `MailBudget`, `EmailSender`, `TemplateRenderer`, `StartupSettingsGuard`, `NotificationChannelGuard`, `FirstSetupService`, `SetupCommand`, `PeopleCommandService`, `AccessDirectory`, `application*.yml`, `notifications*.properties`.
- **Backend, deleted:** `LoginCodeSenderGuard`, `MailCatcherLoginCodeSender`, and the tests of these two (`LoginCodeSenderGuardTest`, `StartWithoutSenderIT`, `MailCatcherIT`).
- **Shared, web, phone:** `validation/email.ts`, `api/hooks/auth.ts`, `i18n/locales/*`, `components/auth/LoginScreen.tsx` (web and mobile).
- **Tools:** `scripts/setup-command.mjs`, `tools/load-test`, `ci.yml` (the address of the first admin).

### 9.3 Reuse

`MailBudget` (one private method for the two counter rows), `HmacHasher`, `TemplateRenderer`, `EmailErrors`, `StartupSettingsGuard`, `FakeSmtpServer`, `MailpitSupport`. New reusable: `SmtpMail`, `EmailAddress` and its TypeScript twin, `TemplateRenderer.plainText`, `TestPeople`. Registry updated: yes.

### 9.4 Do the tests catch a fault? (changed code in a copy only)

| Protection taken away                                  | Red test                                                                                                              |
| ------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------- |
| the roll-back after a refused place                    | `MailBudgetIT.aLoginCodeTakesAllItsPlacesOrNone`, `aSocietyUsesOnlyItsShare`, `twoServersTakeTheLastLoginPlaceOnce` + 1 |
| the lock of the mailbox                                | `MailAddressLimitIT.twoServersTakeTheLoginPlacesOfAMailboxOnce`, `twoServersTakeEachPlaceOnceAndThePurposesAreApart`  |
| the limit in the statement of the counter              | `MailBudgetIT.twoServersTakeTheLastLoginPlaceOnce` + 7 others |
| "once a day" of the line for a society                 | `MailBudgetIT.oneLineWhenASocietyHasUsedItsShare`, `aFullMailboxLeavesNoLine` |
| the check of the address hash in the login             | `LoginCodeIT.aCodeMailedToAnotherAddressIsNotValid` |
| the log levels of T-B9                                 | `NoSecretAnywhereIT` and `LoginCodeMailpitIT.nothingOfTheMailIsInTheLogAtTrace`, both red before the repair (9.5)     |

After putting the code back all are green.

### 9.5 Found by the new tests and repaired

At the log levels `DEBUG` and `TRACE` four libraries wrote SQL values, request bodies and whole mails into the log, and with them codes, numbers and addresses. This was so before F-025 too. HSP never runs at these levels by itself, but AC-14.2 says "at every level". `application.yml` now holds them at `INFO`, also when somebody sets the root level to `TRACE`. An operator who raises one of them by name still can; the comment there says why not to. `OtpRequest` hides its number in `toString`, as `LoginRequest` did.

### 9.6 Old tests that changed, and why

- **Deleted, because what they tested is gone:** `MailCatcherIT` (now `LoginCodeMailpitIT`, real sender, registered address), `LoginCodeSenderGuardTest` and `StartWithoutSenderIT` (now `StartupSettingsGuardTest`, AC-13.1 to 13.3).
- `NotificationChannelsStartIT`: a strict server no longer starts with e-mail switched off (AC-13.1 is stricter than F-010 AC-19.2); the test now starts it with e-mail on.
- `StartupSettingsGuardTest`: the strict examples got the mail settings. New refusals added, none removed.
- `LoginCodeIT`: 10 minutes instead of 5 (AC-3.3); a code is refused after 10 minutes and works after 9.
- 12 test classes, 5 seed files and the browser worlds: people get an address. `EmailConfirmationIT.notConfirmedByDefault` takes the address away for its "no address" case.
- Browser tests: a login now confirms the address, so a test that needs an address that is not confirmed sets it after the login.

### 9.7 How to run

```
pnpm setup:first-society      # now asks for the admin's e-mail address too
cd backend && ./mvnw -Dtest='LoginCode*Test,StartupSettingsGuardTest,ResourceRulesTest' \
  -Dit.test='LoginCode*IT,SameAnswerIT,AnswerTimeIT,CodeLoadIT,CodeMixIT,NoSecretAnywhereIT,MailBudgetIT,MailAddressLimitIT' verify
```

Log in locally: type the number, open Mailpit (<http://localhost:8025>), read the mail at the person's address. **A person without an address cannot log in with a code from this slice on.** This also concerns the people in an existing local database: give them an address there, or set up a new database. People invited in the forms get a required address only in slice C.

### 9.8 Results

| What | Run | Passed | Failed |
| --- | --- | --- | --- |
| Local, T-B1 and T-B2: unit / integration | 115 / 102 | all | 0 |
| Local, all of `auth`, `setup`, `notification`, `people`, `common.rls/db/security` | 71 / 538 | 71 / 536 | 1: `EmailConfirmationIT.notConfirmedByDefault`, its "no address" case (9.6). Repaired, green. 1 skipped as before |
| Local, T-B9, first try | 15 | 13 | 2: `NoSecretAnywhereIT` (a real find, 9.5) and `SameAnswerIT` (the test counted the normal line of every request). Then the mail library, found by a new test in `LoginCodeMailpitIT`. All green after the repair |
| Local, last state: 19 affected classes | 177 / 79 | all | 0 |
| Local, `AnswerTimeIT` and `CodeLoadIT`, alone | 2 | 2 | 0 |
| Local, browser tests (own stack, own ports) | 124 | 124 | 0 |
| Local, `shared` / `web` / `mobile` | 1,075 / 698 / 435 | all | 0. A first run beside a backend run had 2 time-outs (one in `shared`, one in `mobile`); both suites green in full when nothing else ran |
| `pnpm lint`, `typecheck`, format of the tracked files | | green | 0 |
| Local, all unit tests, last state | 1,597 | all | 0 |
| CI 52025117933 (`1a1670c`), attempt 1 | four jobs | `frontend`, `backend-integration` (1,997, 1 skipped as before), `e2e` (124) green | `backend`: 4 of 1,597. Cause: two new test classes looked for a warning by the full name of its class; the log shortens that name when a test with the Spring log pattern ran before in the same process. Search text corrected (`3f398cd`), product code unchanged, checks not loosened |
| CI 52027336245 (`3f398cd`, last code commit), attempt 1 | four jobs | green in all four jobs | |

The commits T-B3 to T-B6 were pushed together with T-B7 to T-B9; each was compiled alone with its tests, the test runs were on the last state.

**Measured (AC-4.3, AC-16.6)** on the developer's computer:

| Test | Figures |
| --- | --- |
| `AnswerTimeIT`, 200 requests of each kind, each mail takes 3 s | median unknown 10.7 ms, no address 9.7 ms, registered 9.6 ms; 95 % under 16.2 / 15.1 / 15.9 ms; longest 23.8 ms |
| `CodeLoadIT`, 50 code requests in one minute, mail server answers after 3 s | 95 % under 31.4 ms, longest 43.6 ms; `GET /me` median 24.7 ms without and 23.9 ms with them (1,145 and 1,172 calls) |

The same tests in CI 52025117933: medians 2.2 / 2.2 / 2.0 ms; codes 95 % under 4.8 ms; `GET /me` 5.0 ms without and 4.7 ms with them.

`AnswerTimeIT` and `CodeLoadIT` make `backend-integration` about 4 minutes longer (19.4 minutes in CI 52027336245, limit 30).

**Not run:** OC-1 to OC-8 (no mail provider), DC-15 and DC-17 (no device). Nothing was sent to a real mailbox. The phone screens were tested with jest only.

### 9.9 Deviations from the design

1. **Deactivated after the code was sent:** the answer stays `OTP_INCORRECT`, as for a wrong code (AC-4.5). Design 5.4 can be read as `OTP_NOT_VALID`, which would tell this kind apart.
2. **The address of the first admin in `setup`** was planned for T-C4. The browser tests need an admin who can log in, so the input came with T-B7. The rest of T-C4 stays there.
3. **Two society e-mail fields** now show one error text for a wrong address (T-B1).
4. **`StartupNotice`** writes at the level `WARN`, so a server that shows only warnings shows it too.
5. **The connect limit of 5 seconds** (AC-3.5) is in `application.yml` from T-B3 on, one commit before the sender.
6. **T-B6 holds `LoginCodeMailpitIT`** (planned in T-B7), because it replaces the test of the class deleted there.
7. **`AnswerTimeIT` and `CodeLoadIT` allow a small absolute difference** (20 ms as in AC-4.3; 5 ms for `GET /me`), because 20 % of a call of a few milliseconds is less than the clock can show.
8. **Changed log levels** (9.5), not in the design.

New defaults: **none.** N-10 and N-11 stay "Default applied, product owner to review".

### 9.10 Known limits and points for later slices

1. The Hindi and Marathi texts of the mail and of the screens are **drafts** (AC-15.1). *Corrected in slice C (10.2): the mail drafts are no longer sent; everybody gets English until the product owner approves them.*
2. The README list "Before any server" that `StartupNotice` names is T-F4.
3. AC-3.4 is proven by changing the address in the database; the change through the app is slice D (`ChangeRaceIT`).
4. AC-4.4: the limits per number count known and unknown numbers alike (`LoginCodeIT`); the new limits of US-12 are slice E (`CodeLimitIT`).
5. A person's name that looks like a web address stays plain text in the mail; some mail programs turn such text into a link. Low; for the security tester.
6. A number of active societies up to 10 minutes old is used for the share (as in slice A).

### 9.11 Self-verification (slice B)

| ID                  | Status | Evidence                                                                                                                                       |
| ------------------- | ------ | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| T-B1, AC-6.7, 11.5  | ✅     | `EmailAddressTest`, `PersonEmailTest`, `email.test.ts` on one fixture file. AC-11.5 in the sharing rules is T-C1                               |
| T-B2                | ✅     | `V30`, `SqlNameRulesTest`, `RlsInventoryIT`, `PlatformTablesRlsIT`                                                                             |
| AC-2.2, 2.3         | ✅     | the same counters with login codes: `MailBudgetIT.aLoginCodeTakesAllItsPlacesOrNone`, `aFullClassStopsNoOtherClass`, `SameAnswerIT` kind (f)  |
| AC-2.4              | ✅     | `SameAnswerIT` (class limit, society share, mailbox, all three): the answer is the same; log lines `MailBudgetIT`                              |
| AC-2.5              | ✅     | `MailAddressLimitIT.aSharedMailboxGetsTenLoginCodesAnHour`, `twoServersTakeTheLoginPlacesOfAMailboxOnce`                                       |
| T-B3, AC-3.1        | ✅     | `LoginCodeMailpitIT` (one mail, one address, no copy), `LoginCodeSendIT.aWorkingServerGetsOneMail`                                             |
| T-B4, AC-3.2        | ✅     | `LoginCodeMailTest.theMailHoldsTheCodeTheNamesAndTheWarningsAndNothingElse`, `LoginCodeMailpitIT`                                              |
| AC-3.3              | ✅     | `LoginCodeIT.aCodeStillWorksAfterNineMinutes`, `aCodeOlderThanTenMinutesIsNotValid`, `aCodeWorksOnceOnly`, `anUnknownOrForeignIdIsNotValid…`   |
| T-B5, AC-3.4        | ✅     | `LoginCodeIT.aCodeMailedToAnotherAddressIsNotValid` (address changed in the database; through the app: slice D)                                |
| AC-3.5              | ✅     | `LoginCodeSendIT` (refused connection, busy server 3 tries, silent server once), `LoginCodeDispatcherTest`                                     |
| AC-3.6              | ✅     | `LoginCodeDispatcherTest.aFullSendQueueDropsTheCodeAndCountsItOnceAMinute`, `SameAnswerIT` kind (g)                                            |
| T-B7, AC-3.7        | ✅     | all tests that log in, `LoginCodeMailpitIT`, browser tests; `ResourceRulesTest.mainCodeAndSettingsHaveNoSecondWayToALoginCode`                 |
| AC-3.8 | ✅ (slice C, 10.2) | the approval was missing in slice B; see 10.2 and 10.10 |
| AC-15.6 | ✅ | `LoginCodeMailTest.everyLanguageHasTheSameParts`, `LoginCodeMailpitIT` in en, hi, mr |
| AC-3.9              | ✅     | `LoginCodeIT.aCodeIsNoNotification`: no request, no Delivery, no inbox item; the path reads no switch                                          |
| AC-3.10             | ✅     | `LoginCodeIT.unknownDeactivatedExpiredAndCancelledNumbersAnswerLikeARegisteredOne`, `SameAnswerIT` kind (d)                                    |
| AC-3.11             | ✅     | `LoginCodeDispatcherTest.aStopEmptiesTheQueues`                                                                                                |
| AC-4.1              | ✅     | `SameAnswerIT`: kinds (a) to (g), status, headers and body, with the resolve stage held until every answer was back                            |
| T-B8, AC-4.2, 4.6   | ✅     | `LoginScreen.test.tsx` (web, mobile), `auth.spec.ts`, screenshots                                                                              |
| AC-4.3              | ✅     | `AnswerTimeIT` (figures in 9.8), `SameAnswerIT` (without a clock)                                                                              |
| AC-4.4              | ⚠️     | today's limits: `LoginCodeIT.atMostFiveCodesPerNumber…`, `atMostThirtyCodesPerAddress…AlsoForUnknownNumbers`. The limits of US-12: slice E     |
| AC-4.5, 4.8         | ✅     | `SameAnswerIT` (wrong code; log lines), `LoginCodeResolverTest.aPersonWithoutAUsableAddressIsLikeAnUnknownNumber`                              |
| AC-5.1, 5.2         | ✅     | `LoginCodeIT.aLoginConfirmsTheAddressOnceAndAWrongCodeDoesNot`                                                                                 |
| AC-5.3              | ✅     | `EmailDeliveryIT.aLoginWithACodeIsTheConfirmation`: skipped before the login, mailed after it |
| AC-5.4, 11.4        | ✅     | `CodeMixIT`, `LoginCodeMailTest`                                                                                                               |
| AC-7.1              | ✅     | `LoginCodeIT.aPersonWithoutAnAddressIsLikeAnUnknownNumber`, `SameAnswerIT` kind (b)                                                            |
| T-B6, AC-13.1, 13.2 | ✅     | `StartupSettingsGuardTest`, `ResourceRulesTest`                                                                                                |
| AC-13.3, 13.4, 13.5 | ✅     | `StartupSettingsGuardTest.anOperatorCommandAndTheRelaxedProfilesNeedNoMailServer`, `ProductionCookieIT` (a strict server that starts)          |
| AC-13.6             | ⚠️     | the line: `NotificationChannelsStartIT.theStrictStartNamesTheListInTheReadme`. The README list is T-F4                                         |
| AC-13.7             | ✅     | `NotificationChannelGuardAddressTest.anUnknownHostNameIsAnErrorLineOfAStrictStart`                                                             |
| AC-13.8             | ✅     | slice A (`3a87ef2` to `de5c50a`) is before `5fe9abf`; the tester confirms                                                                      |
| AC-14.1, 14.2, 14.3 | ✅     | `NoSecretAnywhereIT` (all loggers at TRACE, 8 tables, every answer), `LoginCodeMailpitIT` (the mail library), for a login. Changes: slice D    |
| AC-14.4, 14.5       | ✅     | `EmailAddressTest`, `NoSecretAnywhereIT`, `LoginCodeMailTest.anErrorComesBackAsItsKind`                                                        |
| AC-14.7             | ✅     | `LoginCodeMailTest.oneMailToTheOneAddress`, `LoginCodeMailpitIT` (Cc and Bcc empty)                                                            |
| AC-15.1             | ✅     | en, hi, mr in the same commits, key-set tests; hi and mr are drafts                                                                            |
| AC-15.5             | ⚠️     | number keyboard and one-time-code on S-2 (tests web, mobile). The fields for an address come in slice C                                        |
| T-B9, AC-16.6       | ✅     | `CodeLoadIT` (figures in 9.8)                                                                                                                  |

**Self-check list**

1. **Every viewer:** the login has no roles. The answer is equal for unknown, no address, registered, invited, deactivated, expired and cancelled (`SameAnswerIT`). Nobody sees an address on S-1 or S-2. Owners, tenants, family: no new view.
2. **Traps:** nothing before the answer ✅ `SameAnswerIT` with a latch; `otp-mobile` first and never in the resolve stage ✅ code and `LoginCodeResolverTest`; no import of `notification` in `auth` ✅ `GuardRails`; no second way to a code ✅ `ResourceRulesTest`; limits red without protection ✅ 9.4.
3. **Deviations:** 9.9; none contradicts the permission table.
4. **Inputs:** addresses with control characters, line breaks, HTML, non-ASCII and over 254 characters (fixture file); a name with HTML and line breaks (`aHostileNameStaysText`).
5. **Screens:** S-1 and S-2 at 390 px and 1280 px in en, hi, mr: `screenshots/S-1-*`, `S-2-*`. No sideways scrolling.
6. **Nothing weakened:** 9.6.
7. **Clean push:** 9.8.

## 10. Slice C: every new person has an address

### 10.1 What was built

1. **`V31`.** A new person must have an address; the database refuses anything else (`ck_person_email_required`). People from before without one are marked `email_exempt`; the mark ends with their first address, and the application role cannot insert a marked person.
2. **Sharing rules** in one class, `LoginAddresses`: at most 4 invited or active people of a society share an address (`HSP_PEOPLE_MAX_PER_EMAIL`), a person with a committee role shares with nobody. Checked under the society lock for an invite, each flat form, a new committee role and a reactivation. Other societies are never read.
3. **Import:** the e-mail column is required for a new person; the rules count the society and the file together; the address of an existing person is never changed and never shown, only the number of such rows.
4. **Operator commands** `renew-invite` (B-010) and `mail-check`; no port, no full number or address in the output.
5. **State of an address** (yes, not confirmed, missing) for all who see people, with a filter. The address itself and the number of people who cannot log in: only the Society Admin (`PEOPLE_LOGIN_EMAIL`). Two numbers in the log at the start.
6. **Screens** S-3 to S-8, S-14, S-17 (web only), S-18 on web and phone, texts in en, hi, mr (hi and mr drafts).

### 10.2 AC-3.8: drafts of mails are not sent

Slice B left a gap: `approved-languages` is one switch per language and is on since F-010, so the unapproved drafts of F-025 would have been sent. The texts of F-025 now live in a bundle of their own, `notifications-f025*.properties`, named in `hsp.notification.unapproved-bundles`. A text of such a bundle goes out in English. Texts of earlier features behave as before.

- **Slices D and E:** put every new mail or notification text into `notifications-f025*.properties`; then the same rule covers it.
- **After the approval of the product owner:** `HSP_NOTIFICATION_UNAPPROVED_BUNDLES=` (empty). An unknown bundle name stops the start.
- Red before the change, green after: `LoginCodeMailTest.aDraftIsNotSentUntilItIsApproved`, `TemplateCatalogueTest.theDraftsOfAnUnapprovedBundleStayEnglish`.
- The rule is about mails and notifications. The texts of **screens** are shown in Hindi and Marathi, as drafts (AC-15.1).

### 10.3 CI run 52029623135 was red: two login tests depended on other tests

The handoff of slice B says that two jobs of the run for its last commit (`96083b3`, documents only) were still running. **That run ended red:** `NoSecretAnywhereIT` line 150, 1 of 1,997 integration tests. It was no leak. The last check read every row of `login_code`, and `AuthCleanupAcrossSocietiesIT` leaves two rows there whose code hash is the text `ch`. So the result depended on the order of the test classes.

- **Repair (`db2b610`):** the test checks the rows of its own four requests and that each one exists. `AuthCleanupAcrossSocietiesIT` is unchanged.
- **Shown:** `AuthCleanupAcrossSocietiesIT` first, then the old `NoSecretAnywhereIT`: red at line 150. The repaired one in the same order: green.
- **Other tests of slice B searched for checks over whole shared tables:** one more found, `LoginCodeIT.aCodeIsNoNotification` (it compared the size of three whole tables before and after; a job in the background could add a row). It now requires zero rows in its own society; every row of these tables has a society. `FirstSetupIT` also reads whole tables, but has its own database. `MailBudgetIT` empties the daily counter itself before it counts.

### 10.4 Files

- **Backend, new:** `V31`, `people/service/LoginAddresses`, `people/entity/EmailState`, `people/dto/EmailSummary`, `auth/service/LoginReadinessReport`, `notification/api/MailCheck`, `notification/email/SmtpMailCheck`, `notifications-f025*.properties`.
- **Backend, changed:** `Person`, `MemberRepository`, `PeopleCommandService`, `PeopleQueryService`, `ResidentAccessService`, `ProfileService`, `AccessDirectory`, `InviteRequest`, `PersonChoice`, `MyFamilyRequest`, `LinkCommandService`, `FlatImport*`, `ConstraintErrors`, `ErrorCode`, `Permission`, `SetupCommand`, `TemplateCatalogue`, `messages*`.
- **Backend tests, new:** `SharingRulesIT`, `V31PersonEmailIT`, `FlatImportAddressIT`, `EveryWayToCreateAPersonIT`, `EmailStateIT`, `LoginReadinessReportIT`, `OperatorCommandIT`, `SmtpMailCheckTest`, `CommandRunner` (helper).
- **Shared:** `validation/people.ts`, `validation/households.ts`, `api/people.ts`, `api/hooks/people.ts`, the contract, three language files.
- **Web and phone, new:** `EmailAddressField`, `NoEmailNotice`, `EmailStateText` (web), `LoginEmail.test.tsx`; `web/e2e/login-email.spec.ts`, `flats-no-address.xlsx`.

### 10.5 Reuse

`EmailAddress`, `@ValidEmail`, `emailAddressSchema`, `TestPeople`, `emailOf` and `setAddress`, `SmtpMail`, `MailBudget`, `FormField`, `ListPage`, `ConfirmDialog`, `confirmAction`, the plural texts. New reusable parts are in `docs/FEATURE_REGISTRY.md` (yes).

### 10.6 Do the tests catch a fault? (changed code in a copy only)

| Protection taken away | Red test |
| --- | --- |
| the sharing rules | `SharingRulesIT` (5 of 6), `FlatImportAddressIT.theLimitCountsTheSocietyAndTheFile`, `theAddressOfACommitteePersonIsRefusedAndNobodyIsNamed` |
| the address only for the Society Admin | `EmailStateIT.theCommitteeSeesTheStateAndOnlyTheSocietyAdminTheAddress` |
| the rule in the database and in the insert policy | `V31PersonEmailIT.peopleOfBefore…`, `EveryWayToCreateAPersonIT.theApplicationRoleCannotInsertOrLeaveAPersonWithoutAnAddress` |
| the society lock of the flat forms | `SharingRulesIT.theLastPlaceIsGivenOnce` |
| the list of unapproved bundles | `LoginCodeMailTest.aDraftIsNotSentUntilItIsApproved` (10.2) |

After putting the code back all 41 tests of these classes are green.

### 10.7 Old tests that changed, and why

- About 20 test classes send an address, because a new person needs one. No check was taken out.
- `PersonEmailTest` is rewritten: a person cannot be built without an address any more, and `setEmail` refuses "nothing".
- `ProfileUpdateIT`: an empty e-mail used to delete the address (F-010). It is now refused, because it would lock the person out (BR-10).
- `FlatImportIT` (formula cells): the new people of its file got addresses; it still expects the same 3 errors.
- `FirstSetupIT` starts the commands through the shared helper `CommandRunner`; its checks are the same.
- `NoSecretAnywhereIT`, `LoginCodeIT`: 10.3.
- Front-end tests: the signed-in test person has an address; the test "nothing without an address" now takes it away.
- Browser tests type an address; the import files have addresses.

### 10.8 How to run

```
cd backend && ./mvnw -Dtest='PersonEmailTest,SmtpMailCheckTest,TemplateCatalogueTest,LoginCodeMailTest' \
  -Dit.test='SharingRulesIT,V31PersonEmailIT,FlatImportAddressIT,EveryWayToCreateAPersonIT,EmailStateIT,LoginReadinessReportIT,OperatorCommandIT' verify
pnpm setup:renew-invite     # asks for the number of the Society Admin
pnpm setup:mail-check       # asks for the target address; the mail is in Mailpit
cd web && pnpm exec playwright test login-email import people residents
```

Browser tests need the running stack of `web/README.md`. **An existing local database:** people without an address stay, are marked by `V31`, and are shown as "Missing" in the people list. The people of a new invite need an address.

### 10.9 Results

| What | Run | Passed | Failed |
| --- | --- | --- | --- |
| CI 52029623135 (`96083b3`, slice B notes) | 1,997 integration tests | 1,995, 1 skipped as before | **red:** 1, `NoSecretAnywhereIT` (10.3) |
| CI 52036238946 (`db2b610`, the repair of 10.3) | four jobs | green in all four | 0 |
| CI 52039128766 (`7f556f0`, T-C8) | four jobs | `frontend` | **red:** `backend` 1 of 1,606 (`SetupCommand` used a class of the notification module that is not in its API; now an interface there, `962357f`), `backend-integration` 2 of 2,024 (two older tests did not know `V31` and the refused removal, `cf99944`), `e2e` 1 of 127 (the keyboard test met the new field, `37b61d3`). No rule and no check was loosened |
| **CI 52042090178 (`cf99944`, last code commit), attempt 1** | four jobs: 1,606 / 2,024 / 127 | **green in all four** (1 integration test skipped as before) | 0 |
| Local, all unit tests | 1,606 | all | 0 |
| Local, all integration tests, last state (41 minutes) | 2,024 | 2,023, 1 skipped as before | 0 |
| Local, browser tests on an own stack | 127 | 126, then the keyboard test after its repair | 0 |
| Local, `shared` / `web` / `mobile` | 1,081 / 707 / 446 | all | 0. A first run had one failure each in `shared` (`lint-rule.test.ts`) and `mobile` (`navigation.test.tsx`). Its error text was not kept, so the cause is not proven; a lint and other checks of mine ran on the same computer. Both suites were green in full when nothing else ran, and in CI |
| `pnpm lint`, `typecheck`, format of the tracked files | | green | 0 |

`backend-integration` took 14.4 minutes in the green run (19.4 in slice B, limit 30). The seven new test classes take 13 seconds together; most of the difference is the runner.

The commits T-C1 to T-C7 were pushed together. Shared files were split so that each commit holds its own part, but **only the last state was built and tested,** not each commit alone.

**Not run:** OC-1 to OC-8 (no mail provider), DC-15 and DC-17 (no device). `mail-check` was tried against the test mail server only. The phone screens were tested with jest only.

### 10.10 Deviations from the design

1. **A list of unapproved bundles** (10.2). The design wanted to reuse the approved languages as they are, which cannot hold back one feature. ADR-016 has a remark.
2. **T-C1 and T-C2 are one commit:** a required address breaks every caller until the requests carry it.
3. **One more import error:** the same new number with different addresses in several rows (`emailConflict`). Without it one of them would be taken silently.
4. **A refusal names the field of the form** (`person.email`, `tenants[0].email`, `newOwners[0].email`). A refusal at a role change or a reactivation names no field, because those screens have none for the address.
5. **An empty address in `PUT /me`** is refused for a person who has one; the field may be left out. The full change of this endpoint is T-D3.
6. **An address together with an existing person** in a flat form is refused, so nobody thinks that it was changed.

New defaults: **none.** Q1 to Q17, Q19 and N-1 to N-11 stay "Default applied, product owner to review".

### 10.11 Known limits and points for later slices

1. **`PUT /me` does not check the sharing rules yet,** and the address in "My profile" can still be changed without a proof, as before F-025. T-D3 and T-D6 end that. Do not go live between C and D.
2. The button of the home notice opens "My profile" until S-62 exists (T-D6).
3. An old address of a wrong format is shown as "Not confirmed", but the person cannot get a code. The report at the start counts him as without a usable address; the number above the people list does not.
4. A committee role that somebody has already is not checked again when his name changes, so old data stays editable.
5. The limit and the sharing rules look at invited and active people. A deactivated person is checked when he comes back.

### 10.12 Self-verification (slice C)

| ID | Status | Evidence |
| --- | --- | --- |
| T-C1, AC-11.1, 11.2 | ✅ | `SharingRulesIT.fourResidentsMayShareAndTheFifthMayNot`, `theLastPlaceIsGivenOnce` (two at once); `V31PersonEmailIT` |
| AC-11.3 | ✅ | `SharingRulesIT.aCommitteePersonSharesWithNobody`, `aCommitteeRoleNeedsAnOwnAddress`, `aDeactivatedPersonIsCheckedWhenHeComesBack` |
| AC-11.5 | ✅ | `EmailAddressTest`; `SharingRulesIT` and the browser test use another case |
| AC-8.11 (part) | ⚠️ | an address cannot be emptied: `ProfileUpdateIT`, `PersonEmailTest`. The rest is T-D3 |
| T-C2, AC-6.1 | ✅ | `EveryWayToCreateAPersonIT`, `InviteScreen.test.tsx` (web, phone), `login-email.spec.ts` |
| AC-6.2 | ✅ | the same test (five requests of the flat screens), `anAddressForAnExistingPersonIsRefused`, `LinkForms.test.tsx`, `Households.test.tsx`, `residents.spec.ts` |
| AC-6.3 | ✅ | the same test (family by a resident), `MyFlatScreen.test.tsx`, `residents.spec.ts` |
| AC-4.7 | ✅ | `SharingRulesIT.anotherSocietyIsNeverCompared`: an address used in another society is simply accepted |
| T-C3, AC-6.4 | ✅ | `FlatImportAddressIT.aNewPersonNeedsOneAddressOfTheUsualFormat`, `theAddressOfAnExistingPersonIsNeverChanged`, `import.spec.ts` |
| AC-6.5 | ✅ | `FlatImportAddressIT.theTemplateSaysThatTheAddressIsRequired` |
| AC-11.6 | ✅ | `FlatImportAddressIT.theLimitCountsTheSocietyAndTheFile`, `theAddressOfACommitteePersonIsRefusedAndNobodyIsNamed`, `aNewPersonOnSeveralRowsHasOneAddress`, `anotherSocietyIsNotCompared` |
| T-C4, AC-6.6, 10.1 | ✅ | `FirstSetupIT` (missing or invalid address, masked output, second run) |
| AC-10.3 | ✅ | `OperatorCommandIT.theExpiredInviteOfASocietyAdminIsRenewedAndHeCanLogIn`, `everybodyElseIsRefusedAndNothingChanges` |
| AC-10.4 | ⚠️ | `FirstSetupIT`, `OperatorCommandIT` for the four commands that exist; `change-email` is T-D5 |
| AC-10.5 | ✅ | `OperatorCommandIT.theTestMailIsHandedToTheMailServerWithoutACode`, `SmtpMailCheckTest`. It does not prove that a mail arrives (OC-1, not run) |
| AC-10.6 | ⚠️ | no port and no endpoint: `FirstSetupIT`, `HspApplicationCommandTest`. The part about `change-email` is T-D5 |
| T-C5, AC-7.5 | ✅ | `EmailStateIT`, `LoginEmail.test.tsx` (web, phone), `login-email.spec.ts` |
| AC-7.7 | ✅ | `LoginReadinessReportIT`, `V31PersonEmailIT.theReportCounts…` |
| AC-9.1 (part) | ⚠️ | the permission `PEOPLE_LOGIN_EMAIL` belongs to the Society Admin only: `RolePermissionsTest`, `PermissionMatrixIT`. The change itself is T-D4 |
| AC-9.2 | ✅ | `EmailStateIT.theCommitteeSeesTheStateAndOnlyTheSocietyAdminTheAddress`, `login-email.spec.ts` (Society Admin and Treasurer) |
| T-C6, T-C7, AC-6.9 | ✅ | `inviteText.test.ts` (three languages, no address, no code, no login link), `InviteScreen.test.tsx`, `people.spec.ts` |
| AC-6.7 | ✅ | one rule from T-B1; `people.test.ts`, `households.test.ts`, `EveryWayToCreateAPersonIT` (invalid addresses) |
| AC-7.2, 7.3 | ✅ | `LoginEmail.test.tsx` (web, phone; both log-out buttons, Cancel), `login-email.spec.ts`. The button leads to "My profile" until S-62 exists |
| AC-11.7 (part) | ⚠️ | an admin sees the refusal on the field: `InviteScreen.test.tsx`, `personEmailPath`, `login-email.spec.ts`. The own change is T-D3 |
| AC-11.8 (part) | ⚠️ | S-3 shows the address and the line (web, phone, browser test). S-62 is T-D6 |
| AC-15.1 | ✅ | three languages in the same commits, key-set tests; hi and mr are drafts |
| AC-15.2 (part) | ⚠️ | screenshots of S-3 to S-8, S-14, S-17, S-18 at 390 and 1280 px in en, hi, mr in `screenshots/`. S-62 is slice D |
| AC-15.3 (part) | ⚠️ | jest for the same screens; the bundles are built in CI. S-62 and S-7 are slice D |
| AC-15.4 (part) | ⚠️ | "an invite without an address refused": `login-email.spec.ts`. The address changes are slice D |
| AC-15.5 | ✅ | type `email` on the web, `email-address` keyboard on the phone (`LoginEmail.test.tsx`, `InviteScreen.test.tsx`); seen on a real phone: DC-17, not run |
| T-C8, AC-6.8 | ✅ | `EveryWayToCreateAPersonIT` (invite, family by a resident, five requests of the flat screens, import, direct insert); `setup`: `FirstSetupIT` |
| AC-3.8 | ✅ | 10.2 |

**Self-check list**

1. **Every viewer:** Society Admin sees the address and the state; Treasurer and Committee member the state only; owner, tenant, family member and former resident are refused (`EmailStateIT`, `PermissionMatrixIT`). A resident of another flat sees no address in "My flat"; an admin of another society gets "not found". The PDF, push and inbox texts did not change. The own address is shown to the person only (S-3, S-8).
2. **Traps:** `V29` and `V30` unchanged ✅; other society never named ✅ `anotherSocietyIsNeverCompared`; the refusal in the import names nobody ✅; no full address in a log, record or command output ✅ `OperatorCommandIT`, `LoginReadinessReportIT`; the only Society Admin: `renew-invite` ✅, and no change of slice C can take his address away ✅ `ProfileUpdateIT`.
3. **Deviations:** 10.10; none contradicts the permission table.
4. **Inputs:** empty, two addresses, hidden characters, over 254 characters, formula cells in the import (`EveryWayToCreateAPersonIT`, `FlatImportAddressIT`, `FlatImportIT`, `people.test.ts`).
5. **Screens:** the nine screens at 390 and 1280 px in en, hi, mr by the browser tests (no raw text key, no sideways scrolling). Found by eye and repaired: on a phone the people list showed "Yes" without a label; it now says "E-mail: Yes".
6. **Nothing weakened:** 10.7.
7. **Clean push:** 10.9.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` (slice D) |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices 0, A, B and C are pushed, CI 52042090178 is green in all four jobs on the last code commit `cf99944`, slice D needs nothing else |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. To review, none approved: Q1 to Q17, Q19, N-1 to N-11. The Hindi and Marathi texts of slices B and C are drafts: the mails go out in English until you approve them, the screens show the drafts. Q18 (mail provider and sender domain) before the first real person logs in. In your local database people without an address are shown as "Missing" and cannot log in with a code: give the admin an address before you start this branch |

**Copy-paste prompt:**

> Use the **developer** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md` (sections 0, 3, 4, 5.5 to 5.9, 5.11, 6, 7, 9 slice D, 10.2, 12) → `01-requirements.md` (US-7, US-8, US-9, US-10 AC-10.2, 10.4, 10.6 and 10.7, US-11 AC-11.7 and 11.8, US-14, US-15, section 4a) → `03-dev-notes.md` (sections 9 and 10) → the latest note in `HANDOFF.md` (developer → developer, slice C).
> 2. Work on branch `feature/F-025-login-codes-by-email` (`git switch feature/F-025-login-codes-by-email`). Never commit to `housing_society_1`.
> 3. Check before starting: `cf99944` is in the history, CI 52042090178 is green, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). Look at the CI run of the last documents commit too. If any is false, stop and report BLOCKED.
> 4. Your task: build **slice D** (T-D1 to T-D8: an address changes safely) → deliver the code, one commit per task, pushed with CI green in all four jobs, and `03-dev-notes.md` extended.
> 5. Focus on: T-D1 to T-D8. The next migration is V32. Reuse: `LoginAddresses.check` (sharing rules, needs the society lock), `EmailAddressField`, `EmailStateText`, `NoEmailNotice`, `PEOPLE_LOGIN_EMAIL`, `CommandRunner`, `inEveryLanguage` and `text` in `web/e2e/support.ts`. Watch out: every new mail or notification text goes into `notifications-f025*.properties`, so it stays English until approved; `PUT /me` still takes the address and does not check the sharing rules, T-D3 ends that; the button of the home notice must lead to S-62; never edit V29 to V31; a new migration also goes into `HealthAndFlywayIT`; other modules use only `com.hsp.notification.api` (`GuardRailRulesTest`); a test in the shared database checks its own rows only; the only Society Admin must never be locked out; no full address in a log or record; Hindi and Marathi texts in the same commit; `backend-integration` has a limit of 30 minutes; OC-1 to OC-8, DC-15 and DC-17 are "not run", never "passed"; do not touch the product owner's containers, ports or build folders; the repository is public.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
