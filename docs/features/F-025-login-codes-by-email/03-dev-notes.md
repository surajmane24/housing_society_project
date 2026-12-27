# F-025 Login codes by e-mail: Developer notes

**Author:** developer · **Date:** 2026-12-27 · **Round:** 5 (slice E and the end tasks)

These notes grow by slice (design section 9). Done so far: **slice 0**, **slice A**, **slice B** (section 9), **slice C** (section 10), **slice D** (section 11), **slice E and End** (section 12). All 41 tasks are built. **The table with all 132 criteria is 12.11.**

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
- [x] T-D2 messages to an address that is only in memory; built before T-D1 (`4de7936a`)
- [x] T-D1 `V32`, `AddressProofs`, `ActionLimiter` (`0a9e6493`)
- [x] T-D3 my own address with two codes, `PUT /me` without it (`161b889f`)
- [x] T-D4 a Society Admin sets the address of somebody else (`a24ae912`)
- [x] T-D5 `change-email`, README (`7a0928b4`)
- [x] T-D6 web (`ed15c087`)
- [x] T-D7 phone (`97e1872f`)
- [x] T-D8 races, all codes mixed up, no secret left behind (`5371fd70`)
- [x] A test of the complaint form waits for its uploads (`bc8d46be`)
- [x] T-E1 limit per number and network address (`e2d06cc8`)
- [x] T-E2a, T-E2b known device: server (`e5c42718`), browser and phone (`de928aad`)
- [x] T-E3 administrative actions (`823d9620`)
- [x] T-E4 family members (`1417d32c`, `577fa944`); clean-up of the browser tests (`3ef26441`)
- [x] T-E5 two servers, the same moment (`5f9a65cf`)
- [x] T-F1 browser flows and pictures (`4c2e49fd`)
- [x] T-F2 mails in three languages, bundles (`3e566382`)
- [x] T-F3 permission table, other society (`7136e47f`)
- [x] T-F4 README, registry (`677006ae`), these notes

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

## 11. Slice D: an address changes safely

### 11.1 What was built

1. **My own address (US-8, S-62).** Step 1: a code from the mailbox I have. Step 2: a code from the mailbox I want. The proof of step 1 belongs to this session, to this address and to 15 minutes. A person without an address has only step 2. `PUT /me` has no address any more.
2. **A Society Admin (US-9, S-7)** sets the address of somebody else after he agreed to a text. The address is then "not confirmed". Never his own address there.
3. **The operator (AC-10.2):** `pnpm setup:change-email`, by mobile number, masked summary, asks first. README: "The only Society Admin cannot log in".
4. **What follows every change, in one place (`AddressChanges`):** sharing rules, new address, every open login code and every open change of the person stops, sessions end (only the session of an own change stays), a mail to the old and to the new address, an inbox item, a message to the other Society Admins for a committee person, a record with keyed hashes. All in one transaction, under the locks in the order number, society, member, mailbox.
5. **Limits:** 3 started changes in 24 hours, 3 codes an hour, 5 tries for a code, 50 address changes an hour for a Society Admin. One generic counter (`ActionLimiter`, table `action_attempt`).
6. **`V32`:** purposes `CHANGE_CURRENT` and `CHANGE_NEW` for the codes in `email_confirmation`, table `action_attempt` with row-level security.

### 11.2 No way around the proof

Checked, because this slice carries the protection against a takeover:

| Way | Result |
| --- | --- |
| `PUT /me` with an address, also empty | ignored, nothing changes: `MyLoginEmailIT.savingTheProfileDoesNotTouchTheAddress` |
| Welcome step, invite, flat forms, family form | they make new people only; an address for an existing person is refused (slice C) |
| Import | the address of an existing person is never changed (slice C, `FlatImportAddressIT`) |
| `PUT /people/{id}/login-email` for oneself | 409 `OWN_ACCESS`, recorded: `PersonLoginEmailIT.notHisOwn` |
| Operator commands | only `change-email` changes an address; `setup` creates, `renew-invite` and `mail-check` change none |
| New code later | build rules: only `LoginAddresses` calls `Person.setEmail`, only `AddressChanges` calls `LoginAddresses.replace`, nothing but `com.hsp.setup` may use `com.hsp.account` (`GuardRailRulesTest`) |

### 11.3 Found on the way

- **Two more loggers write personal data at DEBUG or TRACE** (AC-14.4): Hibernate writes every changed object with all fields (number and address of a person), Spring writes every answer. `NoSecretAnywhereIT` was red with the change of an address. Both stay at INFO now, like the six loggers of slice B. At the normal level nothing was written.
- **The two unexplained local failures of slice C (10.9) came again, and this time the text was kept.** Both are time limits, not wrong results: `lint-rule.test.ts > flags fetch, …`: "Test timed out in 30000ms" (46 and 48 s; it is the first test that starts ESLint; 0.7 s in CI), and `navigation.test.tsx > without a stored token only the login screen can be opened`: "Exceeded timeout of 15000 ms for a test" (the first test of the file loads every screen). The computer was slow or busy at that time. With nothing else running both suites were green in full, and they are green in CI. No limit was changed.

### 11.4 Files

- **Backend, new:** `V32`; `com.hsp.account` (controllers, services, 5 request and answer types); `common/limit`; `common/security/KeyedHasher`; `auth/service/LoginGuard`; `notification/api/AddressProofs`, `notification/service/DefaultAddressProofs`; `people/service/PeopleAdminLimit`, `people/event/LoginIdentityChangedByOther`.
- **Backend, changed:** `EmailConfirmation*`, `NotificationRequest`, `NotificationDispatcher`, `EmailSender`, `RecipientFinder`, `NotificationService`, `LoginCodeService`, `SessionService`, `LoginCodeStore`, `SessionStore`, `HmacHasher`, `AuthCleanupJob`, `LoginAddresses`, `ProfileService`, `PeopleCommandService`, `ResidentAccessService`, `SetupCommand`, `FirstSetupService`, `HspApplication`, `AuditAction`, `ErrorCode`, `application.yml`, texts.
- **Shared:** `api/loginEmail.ts`, `api/hooks/loginEmail.ts`, `api/hooks/people.ts`, `api/errors.ts`, `validation/people.ts`, the contract, three language files.
- **Web and phone:** `ChangeEmailScreen`, `ChangeEmailForm`, routes `profile/email`; `ProfileScreen`, `ProfileEditForm`, `PersonScreen`, `NoEmailNotice`, `EmailAddressField`.
- **Tests, new:** `account/*` (6 classes), `loginEmail.test.tsx`, `ChangeEmailScreen.test.tsx` (web, phone), two flows in `login-email.spec.ts`.
- **Operator:** `scripts/setup-command.mjs`, `package.json`, `README.md`.

### 11.5 Reuse

The table and rules of the confirmation codes (F-010), `LoginAddresses.check`, `MailBudget`, `AdvisoryLock`, `SocietyService.lock`, the notification service, `EmailAddressField`, `FormAlert`, `TickField`, `CheckboxGroup`, `useCountdown`, `emailCodeSchema`, `CommandRunner`, `inEveryLanguage`, `checkScreen`. New reusable parts are in `docs/FEATURE_REGISTRY.md` (yes).

### 11.6 Do the tests catch a fault? (changed code in a copy only)

Each protection was taken away alone. Green with it: 11.9.

| Protection taken away | Red test |
| --- | --- |
| the proof of the old mailbox | `MyLoginEmailIT.noStepCanBeSkipped` and four more |
| the proof belongs to one session | `aProofIsWorthNothingInAnotherSession`, `ofTwoChangesOneWins` |
| the 15 minutes | `everythingEndsAfterFifteenMinutes` |
| the 5 tries for a code | `fiveWrongTriesKillEachCode` |
| the profile form cannot change the address | `savingTheProfileDoesNotTouchTheAddress`; the build rule `GuardRailRulesTest.narrowPathsOnlyFromTheirCallers` |
| 3 started changes in 24 hours | `threeStartsInADay` |
| 50 changes an hour for a Society Admin | `PersonLoginEmailIT.fiftyActionsInAnHour` |
| the sharing rules | `theSharingRulesAreToldOnlyAfterTheProof`, `aCommitteePersonNeedsAnAddressOfHisOwn`, `theSharingRulesHoldForTheAdminToo`, `refusedRequestsChangeNothing` |
| the rights of the Society Admin are read again under the lock | `anAdminWhoLosesHisRoleWhileHeWaitsIsRefused` |
| never the own address on S-7 | `notHisOwn` |
| an address set by somebody else is not confirmed | `theNewAddressIsNotConfirmedAndEverythingOfThePersonEnds` |
| the sessions end | `afterBothCodes…`, `ofTwoChangesOneWins`, `theNewAddressIsNotConfirmed…` |
| the open login codes stop | `ChangeRaceIT.aCodeFromBeforeTheChange…`, `aChangeWhileACodeIsBeingMade…` |
| the lock of the logins of a number | `ChangeRaceIT.aLoginAndAChangeByTheSocietyAdmin…` (a session from the old mailbox stayed open in round 6), `aLoginAndTheOwnChange…` |
| a change that somebody else made meanwhile counts | `ofTwoChangesOneWins`, `afterAChangeByAnotherTheOpenChangeIsRefusedAtEveryStep` |
| the mail to the old address | `afterBothCodes…`, `anInvitedOrDeactivatedPersonIsToldByMail`, `theNewAddressIsNotConfirmed…` |
| the mail to the new address | the same three |
| the message to the other Society Admins | `theOtherSocietyAdminsAreToldAboutACommitteePerson` |
| the two loggers of 11.3 at INFO | `NoSecretAnywhereIT.noCodeNoAddressAndNoNumberIsLeftBehindByAChange` (red before the repair, green after) |

### 11.7 Old tests that changed, and why

- `ProfileUpdateIT`, `profileEditSchema` tests, `ProfileScreen.test.tsx` (web, phone), `people.spec.ts`: they changed the address in the profile form. There is no such field now. They check that the address stays, and the new screens have their own tests.
- `EmailConfirmationIT` changes the address through `LoginAddresses.replace` instead of `PUT /me`; its checks of the codes are the same. That an address cannot be emptied is now in `MyLoginEmailIT` and `PersonLoginEmailIT`.
- `SecurityStructureIT`: one body for `PUT /me` without the address.
- `PeopleWriteIT`: "no number in the record" looked for the digit 9. The record of an invite now has the keyed hash of the address (AC-14.6), which has digits. The test leaves out this one value; the rest of the record is searched as before.
- `LoginEmail.test.tsx`: the button of the home notice leads to S-62.
- `LoginCodeIT`, `WrongCodeLimitIT`, `AuthCleanupAcrossSocietiesIT`, `PeopleCommandServiceTest`, `ResidentAccessServiceTest`, `HspApplicationCommandTest`: one more constructor or command argument. `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `SqlNameRules`: they know `V32`.

### 11.8 How to run

```
cd backend && ./mvnw -Dtest='AccountTextsTest,GuardRailRulesTest,SqlNameRulesTest' \
  -Dit.test='MyLoginEmailIT,PersonLoginEmailIT,AddressFromRequestIT,ChangeRaceIT,CodeMixIT,NoSecretAnywhereIT,OperatorCommandIT,EmailConfirmationIT' verify
pnpm setup:change-email     # asks for the mobile number and the new address
cd web && pnpm exec playwright test login-email people
```

`ChangeRaceIT` takes about 3 minutes locally. To try S-62: log in, *My profile → Change*, read both codes in Mailpit (<http://localhost:8025>).

### 11.9 Results

| What | Run | Passed | Failed |
| --- | --- | --- | --- |
| CI 52056620120 (`97e1872f`, T-D7) | four jobs | `backend`, `frontend`, `e2e` | **red:** `backend-integration` 1 of 2,056, `PeopleWriteIT` (11.7) |
| CI 52058797200 (`5371fd70`, T-D8) | 1,614 unit, 2,062 integration (1 skipped as before), 129 browser tests | all | **red:** `frontend`. All 716 web tests passed, then one error after a test: "ReferenceError: window is not defined", from `ComplaintFormScreen.test.tsx` (F-009). Its last test ended while three uploads were on their way. It waits for them now (`bc8d46be`). I could not make the error come again locally, so the cause is read from the trace, not reproduced |
| **CI 52061186776 (`bc8d46be`, last code commit), attempt 1** | four jobs | **green in all four** | 0 |
| Local, changed and affected backend classes | last run of the six most affected classes, after the runs of 11.6: 45 | all | 0. Two older or new tests were red once on the way and are named in 11.3 and 11.7 |
| Local, browser tests `login-email` on an own stack | 5 | all | 0 |
| Local, `shared` / `web` / `mobile`, last state | 1,087 / 716 / 452 | all | 0 in the last run; one time limit each in `shared` and `mobile` before (11.3) |
| `pnpm lint`, `typecheck`, format of the tracked files | | green | 0 |

`backend-integration` took 15.1 and 21.9 minutes in the last two runs with the same tests (limit 30); the difference is the runner. `ChangeRaceIT` takes 53 seconds there. No full local backend run: CI is the full run. The commits T-D1 to T-D7 were pushed together; only the last state was built and tested, not each commit alone.

**Not run:** OC-1 to OC-8 (no mail provider), DC-15 and DC-17 (no device). The phone screens were tested with jest only.

### 11.10 Deviations from the design

1. **T-D2 was committed before T-D1**, because the two code types of T-D1 need the messages to an address of the request.
2. **`AddressProofs` has `changeState`, `cancel` and `cancelOpen`** instead of `holdsProof` and `consume`; the check of a code runs in its own transaction, so a wrong try is always counted.
3. **Open changes are kept per session,** not per member. Two devices can both be in a change; the first one wins, the second gets "this was changed, please reload" (AC-8.12).
4. **The code for the current address also goes to the address of the request,** so a change in between cannot send it elsewhere.
5. **`ActionLimiter` is generic** (`com.hsp.common.limit`) instead of a part of `account`. The address change of a Society Admin counts already in slice D (AC-9.10); invites and number changes join in T-E3.
6. **`LoginGuard.afterAddressChange` has no parameter for the known device** yet; slice E adds it.
7. **`COMMITTEE_LOGIN_CHANGED` is not sent when no other Society Admin exists.**
8. **A limit can have its own text on the screens** (`errors.RATE_LIMITED_<limit>`); the general text speaks of a new code.
9. **After a browser reload in step 2 the new address has to be typed again;** the server keeps only its hash.
10. **AC-8.11, an empty address in `PUT /me`:** the field does not exist any more, so it is ignored like every unknown field (200, the address stays), not answered with an error. In S-62 and in the form of the Society Admin an empty address is refused (400).

### 11.11 Defaults applied, product owner to review

- **N-12** The mails about a changed address begin with "Hello <name>,". AC-8.5 does not mention it; it tells two people with one mailbox whose account it is.
- **N-13** "Send again" on S-62 waits 60 seconds, as at the login.
- **N-14** A stored text that is no e-mail address (from before F-025) cannot be proved: the person is sent to the Society Admin.
- **N-15** An address that differs only in upper and lower case is "nothing to change".

Q1 to Q17, Q19 and N-1 to N-11 stay "Default applied, product owner to review".

### 11.12 Known limits and points for later slices

1. By decision (Q4, ADR-006) a Society Admin or the operator can move an account to another mailbox. It is recorded and told to the old and the new address, and for a committee person to the other Society Admins. **In a society with one Society Admin nobody else is told** besides the person.
2. For the security tester: the address of a person who has not accepted his invite yet is decided by who invites (F-002, recorded). Please look at this part of the life of an invite too.
3. The mails of a change need a mail server. When it fails, the change stays, the person has an inbox item, and `change-email` says which mail was not handed over.
4. `mobile/.../profile/email` and `S-7` were not seen on a real phone (DC-17).
5. Slice E: known devices after a change (T-E2a), the other actions of the limit per Society Admin (T-E3).

### 11.13 Self-verification (slice D)

| ID | Status | Evidence |
| --- | --- | --- |
| T-D1, AC-8.2, 8.3 | ✅ | `MyLoginEmailIT.afterBothCodesTheNewAddressIsTheConfirmedLoginAddress`, `noStepCanBeSkipped`, `fiveWrongTriesKillEachCode`; `ChangeEmailScreen.test.tsx` (web, phone); `login-email.spec.ts` |
| AC-5.5 | ✅ | the codes of F-010 behave as before: `EmailConfirmationIT` |
| AC-8.7 | ✅ | `aProofIsWorthNothingInAnotherSession`, `everythingEndsAfterFifteenMinutes` |
| AC-14.1 | ✅ | only keyed hashes are stored: `MyLoginEmailIT`, `NoSecretAnywhereIT` |
| T-D2, AC-8.5, 15.6 (part) | ✅ | `AccountTextsTest` (texts of the requirements, three languages, hostile name), `AddressFromRequestIT`, `MyLoginEmailIT`. The mails in Mailpit in three languages: T-F2 |
| AC-14.3 | ✅ | the log has the masked address: `AddressFromRequestIT.theMailGoesToTheAddressOfTheRequest…` |
| T-D3, AC-7.4, 8.8 | ✅ | `aPersonWithoutAnAddressProvesOnlyTheNewOne`, `aStoredTextThatIsNoAddressCannotBeProved`, S-62 texts in the screen tests |
| AC-8.1, 8.11 | ✅ | `savingTheProfileDoesNotTouchTheAddress`, `ProfileUpdateIT`, `ProfileScreen.test.tsx` |
| AC-8.4 | ✅ | `aCancelledChangeIsOver`, `everythingEndsAfterFifteenMinutes`, `fiveWrongTriesKillEachCode`: the old address stays |
| AC-8.6 | ✅ | `afterBothCodes…`, `ChangeRaceIT.aLoginAndTheOwnChangeLeaveOnlyTheSessionOfTheChange`, `login-email.spec.ts` (second device) |
| AC-8.9 | ✅ | `threeStartsInADay`, `threeCodesAnHourToNewAddresses`, `describeError.test.ts` |
| AC-8.10, 11.7 | ✅ | `theSharingRulesAreToldOnlyAfterTheProof`, `aCommitteePersonNeedsAnAddressOfHisOwn`, `theSharingRulesHoldForTheAdminToo`; on the field: `ChangeEmailScreen.test.tsx` |
| AC-8.12 | ✅ | `ofTwoChangesOneWins`, `PersonLoginEmailIT.afterAChangeByAnotherTheOpenChangeIsRefusedAtEveryStep` |
| T-D4, AC-9.1 | ✅ | `onlyASocietyAdminOfTheSameSociety`, `anAdminWhoLosesHisRoleWhileHeWaitsIsRefused`, `PermissionMatrixIT` |
| AC-7.6 | ✅ | `login-email.spec.ts` (address set by the admin, then the login), `anInvitedOrDeactivatedPersonIsToldByMail` |
| AC-9.3 | ✅ | `ChangeEmailScreen.test.tsx`, `refusedRequestsChangeNothing` (no confirmation: 400) |
| AC-9.4, 9.5 | ✅ | `theNewAddressIsNotConfirmedAndEverythingOfThePersonEnds`, `ChangeRaceIT` |
| AC-9.6 | ✅ | `theOtherSocietyAdminsAreToldAboutACommitteePerson` (address and number) |
| AC-9.7 | ✅ | `notHisOwn`, `ChangeEmailScreen.test.tsx`, `S-7-own-*` |
| AC-9.8, 9.9 | ✅ | `refusedRequestsChangeNothing`; phone: "a stale page says so" |
| AC-9.10 | ✅ | `fiftyActionsInAnHour`. The other actions of AC-12.7: T-E3 |
| AC-14.6 | ✅ | records of set, changed, refused, confirmed, limit reached: `MyLoginEmailIT`, `PersonLoginEmailIT`, `OperatorCommandIT`; the family limit is T-E4 |
| T-D5, AC-7.8, 10.2 | ✅ | `OperatorCommandIT.theOperatorGivesTheOnlySocietyAdminAnotherAddress` (he logs in afterwards) |
| AC-10.4, 10.6 | ✅ | `changeEmailSaysWhatItDidAndWhatItDidNot`, `HspApplicationCommandTest` |
| AC-10.7 | ✅ | README, section "The only Society Admin cannot log in" |
| T-D6, AC-11.8, 15.1 | ✅ | S-62 says who can log in; three languages in the same commits; hi and mr are drafts |
| AC-15.2 (part) | ⚠️ | S-62 (start, code of the old address with an error, new address, done, no address), S-7 (form with errors, own address), S-8 in `screenshots/`. The full list of the feature is checked in T-F1 |
| T-D7, AC-9.11, 15.3 (part) | ⚠️ | jest for S-62, S-7, S-8. The check of the bundles in T-F2, a real phone DC-17 (not run) |
| AC-15.4 (part) | ⚠️ | own change with both codes; address set by the admin, then the login: `login-email.spec.ts`. All five flows together: T-F1 |
| T-D8, AC-3.4 | ✅ | `ChangeRaceIT` (4 tests, 200 rounds, 50 for the own change) |
| AC-5.4, 11.4 | ✅ | `CodeMixIT`: four codes of one person, each at every other door |
| AC-14.2, 14.4, 14.5 | ✅ | `NoSecretAnywhereIT` with both ways to change an address and a mail that fails |

The ⚠️ of slice C (10.12) for AC-8.11, 9.1, 10.4, 10.6, 11.7 and 11.8 are closed by this table.

**Self-check list**

1. **Every viewer:** a new address is shown to the person himself and to a Society Admin of his society (`theAnswerShowsTheAddressToTheAdminOnly`). Treasurer, Committee member, owner, tenant and family member get 403 for the change, an admin of another society "not found". The other Society Admins read who changed what for whom, never the address or the number. A mail never shows the other address.
2. **Traps:** lock order ✅ `ChangeRaceIT` (no deadlock); texts in the f025 bundle ✅ `AccountTextsTest`; home notice ✅; `V29` to `V31` unchanged ✅; `V32` in `HealthAndFlywayIT` ✅; only `notification.api` ✅ `GuardRailRulesTest`; own rows only ✅; the only Society Admin ✅ `change-email`, tested with a login.
3. **Deviations:** 11.10; none contradicts the permission table (4a).
4. **Inputs:** empty, blank, no address, two addresses, a line break with a second mail header, hidden and direction characters, HTML, a body without the confirmation, a code that is too short, a hostile name in a mail (`savingTheProfileDoesNotTouchTheAddress`, `refusedRequestsChangeNothing`, `ChangeEmailScreen.test.tsx`, `AccountTextsTest`, `people.test.ts`); over 254 characters: `EmailAddressTest`.
5. **Screens:** S-62, S-7, S-8 and the home page at 390 and 1280 px in en, hi, mr by the browser tests (no raw text key, no sideways scrolling), and looked at.
6. **Nothing weakened:** 11.7. No test was skipped or repeated automatically.
7. **Clean push:** 11.9.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` (slice E and the end tasks) |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices 0, A, B, C and D are pushed, CI 52061186776 is green in all four jobs on the last code commit `bc8d46be`, slice E needs nothing else |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. To review, none approved: Q1 to Q17, Q19, N-1 to N-15 (N-12 to N-15 are new: notes 11.11). The Hindi and Marathi texts of slices B to D are drafts: the mails go out in English until you approve them, the screens show the drafts. Q18 (mail provider and sender domain) before the first real person logs in |

**Copy-paste prompt:**

> Use the **developer** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
>
> 1. Read first: `CLAUDE.md` → `02-design.md` (sections 0, 3, 4, 5.9 to 5.11, 6, 7, 9 slices E and End, 10, 11, 12) → `01-requirements.md` (US-12, US-13 AC-13.6 and 13.8, US-15, US-16, section 4a) → `03-dev-notes.md` (sections 10 and 11) → the latest note in `HANDOFF.md` (developer → developer, slice D).
> 2. Work on branch `feature/F-025-login-codes-by-email` (`git switch feature/F-025-login-codes-by-email`). Never commit to `housing_society_1`.
> 3. Check before starting: `bc8d46be` is in the history, CI 52061186776 is green, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). Look at the CI run of the last documents commit too. If any is false, stop and report BLOCKED.
> 4. Your task: build **slice E** (T-E1 to T-E5: limits against misuse, known device) and the **end tasks** T-F1 to T-F4 → deliver the code, one commit per task, pushed with CI green in all four jobs, `03-dev-notes.md` completed with every AC, status `Dev done`.
> 5. Focus on: T-E1 to T-E5, T-F1 to T-F4. The next migration is V33. Reuse: `ActionLimiter` and `PeopleAdminLimit` (the other actions of a Society Admin join in T-E3), `LoginGuard.afterAddressChange` (known devices are forgotten there), `AccountTestBase`, `codeMailedBy`, `inEveryLanguage`. Watch out: a limit must never lock out the only Society Admin; the lock `otp-mobile` stays first; every new mail text goes into `notifications-f025*.properties`; never edit V29 to V32; a new migration also goes into `HealthAndFlywayIT`; Hindi and Marathi texts in the same commit; a test in the shared database checks its own rows only; `backend-integration` takes 15 to 22 of 30 minutes; never weaken, skip or repeat a test automatically; OC-1 to OC-8, DC-15 and DC-17 are "not run", never "passed".
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: tester).

## 12. Slice E and the end tasks

### 12.1 What was built

- **T-E1:** one network address (an IPv6 /64 counts as one) gets at most 3 codes in 60 minutes and 5 in 24 hours for one number. Counted before anything is known about the number, so the answer is the same for all.
- **T-E2a, T-E2b, the known device:** after a login the device keeps a random mark. Web: cookie `hsp_device` (HttpOnly, SameSite=Strict, only for `/api/v1/auth`, 90 days). Phone: protected storage. The server keeps keyed hashes only (`V33`, table `known_device`). When the limits of the number are used up, a known device still gets 3 codes in 24 hours, **per number over all its devices**. It gives nothing else: no login, no shorter pause, no way around the 30 requests of an address or the limits for wrong codes. The mark is forgotten when somebody else changes the number or the address, and when the access ends. It stays after a log-out (N-9).
- **T-E3:** 50 actions an hour for one Society Admin, counted together: invites (committee form and flat screens), renewed invites, changed numbers, addresses. One record `ADMIN_LIMIT_REACHED` an hour. The import and the operator are not counted.
- **T-E4:** one resident has 5 refused tries and 10 added family members in 24 hours; then every number gets the same answer with the time to try again. Records `FAMILY_ADD_REFUSED` (reason only) and `FAMILY_ADD_LIMIT_REACHED`. The text is on S-18 on web and phone in three languages.
- **T-E5:** all limits count in the database: tested with two sets of services that share nothing else, and at the same moment.
- **T-F1 to T-F4:** the fifth flow in the browser and the missing pictures; the mails about a changed address read from the test mail server; every cell of 4a on real data; another society; README and registry.

**The only Society Admin cannot be locked out by these limits:** the 50 actions do not touch the login, the import or reading (`AdminLimitIT.theOnlySocietyAdminAtTheLimitStillRunsHisSociety`). If strangers use up the codes of his number, his known devices keep the reserve; the operator commands are not limited. On a device he never used, or on a shared one where somebody else logged in last, he can be kept out: that is E-10 (Q9, a default the product owner has not reviewed; corrected by the Manager 2026-12-27).

### 12.2 Files

- **Backend:** `V33__known_device.sql`; `auth`: `KnownDevices`, `KnownDeviceStore`, `AuthCookie`, `DeviceCookie`, `LoginCodeStore`, `LoginGuard`, `AccessEndedListener`, `AuthCleanupJob`; `common.limit`: `ActionLimiter`, `ActionLimitReached`; `HspException.afterRollback`; `people`: `PeopleAdminLimit`, `PeopleCommandService`, `ResidentAccessService`, `LoginAddresses`; `flat`: `FamilyAddLimit`, `FamilyTry`, `LinkCommandService`; `StartupSettingsGuard`, `application.yml`, `messages*.properties`.
- **Shared, web, phone:** `auth/session.ts` (`DeviceMarkStore`), `api/auth.ts`, contract and types, three languages; `mobile/src/lib/secureTokenStore.ts`. The web app needed no code for the cookie.
- **New tests:** `CodeLimitIT`, `KnownDeviceIT`, `KnownDeviceForgottenIT`, `AdminLimitIT`, `FamilyLimitIT`, `LimitsAcrossServersIT`, `AddressChangedMailpitIT`, `LoginEmailMatrixIT`, `OtherSocietyIT`.

### 12.3 Reuse

`ActionLimiter` and `PeopleAdminLimit` (extended, no second counter), `LoginGuard.afterAddressChange`, `HmacHasher`, the renewal cookie (its look moved to `AuthCookie`), `AccountTestBase`, `codeMailedBy`, `inEveryLanguage`. Registry updated: yes.

### 12.4 Do the tests catch a fault? (changed code in a copy only)

Each protection was taken away alone. Every one of these runs was red; with the protection all are green.

| Taken away | Red |
| --- | --- |
| Limit per number and address | 3 of 4 tests in `CodeLimitIT` |
| The most of the reserve | `aPhoneAndABrowserShareTheThree`, `whenStrangersUsedUpTheDayAKnownBrowserStillGetsThreeCodes` |
| The reserve itself | 5 tests in `KnownDeviceIT` |
| Pause and address limit for a known device | `theOtherLimitsHoldForAKnownDevice` |
| "The reserve does not count for the number" | `whenStrangersUsedUpTheDayAKnownBrowserStillGetsThreeCodes` |
| The mark belongs to one number; allowed origin only (two runs) | `anyOtherMarkIsLikeNoMark` |
| 90 days | `aDeviceIsKnownFor90DaysAfterItsLastLogin` |
| Ten devices of a person | `tenDevicesOfAPersonAreKept` |
| Forgotten after a changed address | 2 tests in `KnownDeviceForgottenIT` |
| Forgotten after a changed number or an end of access | 2 tests in `KnownDeviceForgottenIT` |
| 50 actions: the limit; then invite and number (two runs) alone | `AdminLimitIT` (3, 3 and 1 tests) |
| 50 actions: renewal alone; flat forms alone (two runs) | `invitesNumbersAddressesAndRenewalsCountTogether` in both runs |
| One record in a window | 4 tests in `AdminLimitIT` and `FamilyLimitIT` |
| 5 refused tries; 10 additions (two runs) | `fiveRefusedTriesInADay`, `theLastPlaceIsTakenOnce`; `tenAddedPeopleInADay` |

### 12.5 Found on the way

1. **The web server library wrote every cookie into the log at DEBUG** (found by `NoSecretAnywhereIT`). It stays at INFO now. That protects the renewal cookie too.
2. **CI 52072620635, `e2e` red (23 tests):** the clean-up of the browser tests deletes people from the database, and a known device now belongs to a person. The clean-up deletes the devices first. In the app a person is only marked as deleted, so nothing there fails.
3. **CI 52074965468, `backend-integration` red (2 tests in `ResidentsTesterIT`):** one resident made more tries than the new limit allows; see 12.6.
4. One new browser test of my own expected the wrong text for a broken connection; the app was right.

### 12.6 Old tests that changed, and why

No test was deleted, disabled or loosened.

- `LoginCodeIT` (5 an hour, 10 a day), `explore.spec.ts` (hour limit): the requests come from different addresses, because one address gets 3. The figures are the same.
- `SecuritySliceBIT` (F-003 SEC-3): it recorded that a resident can try numbers without a limit. Now it expects the limit. A free number is added first, because after five refused tries even that one is refused.
- `ResidentsTesterIT`: two owners of the flat share the 8 refused tries and the 13 additions. 20 added, 6 refused and one answer for every number stay as they were.
- `auth.spec.ts`, `fixround-tester.spec.ts`: they looked for "the" HttpOnly cookie; there are two now, so the name is used. The first also checks the new one.
- `web/e2e/db.ts`: the reset before a login also clears the counted actions: all specs share one Society Admin.
- `WrongCodeLimitIT`, `AuthCleanupAcrossSocietiesIT`, `PeopleCommandServiceTest`, `ResidentAccessServiceTest`: only a new parameter.

### 12.7 How to run

- Test data and logins: section 9.7 (`pnpm db:seed`; codes in Mailpit). Known device: log in once, then ask for codes until the limit; a private window has no mark.
- Affected tests: `mvn -q -Dit.test='CodeLimitIT,KnownDevice*IT,AdminLimitIT,FamilyLimitIT,LimitsAcrossServersIT,LoginEmailMatrixIT,OtherSocietyIT,AddressChangedMailpitIT' -Dsurefire.failIfNoSpecifiedTests=false verify`; browser: `login-email`, `auth`, `residents`, `import`, `explore`, `fixround`.
- To try the limits by hand: the settings in the README, release notes of F-025, point 5.

### 12.8 Results

| Run | Commit | Result |
| --- | --- | --- |
| CI 52072620635 | `de928aad` | red: `e2e` 23 failed (12.5, 2); the other three green, `backend-integration` 2,083 tests, 20:16 |
| CI 52074965468 | `5f9a65cf` | red: `backend-integration` 2 of 2,094 (12.5, 3); the other three green |
| CI 52077936246 | `577fa944` | **slice E green in all four jobs:** 1,624 unit, 2,094 integration (1 skipped: the known one, not of this slice), 1,089 + 717 vitest, 454 jest, 129 browser |
| CI 52080504297 | `677006ae` | **the last code commit, green in all four jobs:** 1,624 unit, 2,101 integration (1 skipped, as before), 1,089 + 717 vitest, 454 jest, 131 browser |

- **Time of `backend-integration`: 18:01 to 20:16 of 30 minutes.** The limit was not changed.
- Answer time with the new statements (CI 52077936246, 200 requests of each kind): middle values unknown 2.0 ms, no address 1.9 ms, registered 1.8 ms. 50 requests in a minute: 95 % under 4.3 ms, other requests not slower.
- Local, in a copy: every new class green; browser: six spec groups, 62 passed and one of my own new tests red (12.5, 4), green after the repair.
- **Not run, not passed:** OC-1 to OC-8 (no mail provider), DC-15 and DC-17 (no phone). No full backend run on this computer: CI is the full run.

### 12.9 What stays possible (AC-12.11, for the security tester)

In general words; the figures are in the requirements, section 8, and in design 7.2.

1. **E-10:** the codes of a number can be used up by somebody else. People who are logged in and people on a known device notice nothing; on a new device the person waits as long as the requests go on (corrected by the Manager 2026-12-27, SEC-5). Nobody in the society can lift it.
2. **E-11:** the login mails of one society can be used up for a day. A log line says so; the README says what to do.
3. **A mailbox shared by up to four people** can get the codes of each of them, at most 10 an hour in all.
4. **Whoever holds the device** can ask for 3 more codes a day. The code still goes to the registered mailbox only.
5. **A resident** can still learn from 5 refused tries a day that a number cannot be used, not why. Each try is recorded.
6. **A Society Admin or the operator** can move an account to another mailbox (Q4): recorded and told, not prevented.

### 12.10 Deviations from the design, defaults, known limits

**Deviations**

1. The names are `FamilyAddLimit` and `FamilyTry` instead of `FamilyAddGate`. There is no lock of its own: the lock of the society is already held.
2. A refused family try comes back as a result, and the error is thrown after the transaction. So one transaction keeps the counter and the record.
3. The record "limit reached" is written after the rollback of the refused action (`HspException.afterRollback`). If it cannot be written, the answer stays 429.
4. The second server in `LimitsAcrossServersIT` is a second set of the services on the same database, not a second process.
5. The matrix of 4a is `LoginEmailMatrixIT`; `PermissionMatrixIT` keeps the list of all endpoints.
6. A phone gets a new mark at each login; the ten newest of a person are kept.

**Defaults applied, product owner to review**

- **N-16** Refusals because of the address (used by four people or by a committee person) count as refused tries of a resident too. A form that is not complete and a full household do not count.
- **N-17** A person keeps the ten newest known devices.

Q1 to Q17, Q19 and N-1 to N-15 stay "Default applied, product owner to review". Q18 is open.

**Known limits**

1. A changed number does not take the lock `otp-mobile`. A login at the same moment can leave a mark that belongs to the old number. It is worth nothing for the new one.
2. A refusal that comes only from the unique index of the database (two people add the same number at the same moment) is not counted.
3. All limits per network address need the real address of the caller behind a proxy: B-004.
4. The Hindi and Marathi texts are drafts.

### 12.11 Self-verification: all 132 criteria

**130 met, 2 partly met, 0 not met.** The two partly met ones need an act of another stage. This table replaces the ⚠️ of the tables in 8, 9.11, 10.12 and 11.13. Tasks: 41 of 41 built (section 1).

| ID | Status | Evidence |
| --- | --- | --- |
| AC-1.1 | ✅ | `SendTaskOrderTest` (2.1) |
| AC-1.2 | ✅ | red on the old order, green on the new one (2.1) |
| AC-1.3 | ✅ | 20 of 20 rounds for `NoticeTimingIT` and `EmailNoDoubleSendIT` (2.3) |
| AC-1.4 | ✅ | CI 52008152128: the cache was restored under another key in all three Java jobs (2.2) |
| AC-1.5 | ✅ | the same run: `e2e` uses the download step, no 429 (2.2) |
| AC-1.6 | ✅ | `422298b`, then `077fe4c`; CI 52003308521 green; slice A after it (2.4) |
| AC-2.1 | ✅ | `MailBudgetIT.aFullClassStopsNoOtherClass`, `EmailSenderTest.theClassComesFromTheType` |
| AC-2.2 | ✅ | `MailBudgetIT.aFullClassStopsNoOtherClass`, `EmailDeliveryIT.theMailClassesDoNotUseEachOthersPlaces` |
| AC-2.3 | ✅ | the same two tests; `SameAnswerIT` kind (f) |
| AC-2.4 | ✅ | `MailBudgetIT.oneLineAt80PercentAndOneAtTheLimit`, `SameAnswerIT` (same answer) |
| AC-2.5 | ✅ | `MailAddressLimitIT.aSharedMailboxGetsTenLoginCodesAnHour`; proof codes: `MyLoginEmailIT.threeCodesAnHourToNewAddresses` |
| AC-2.6 | ✅ | `EmailDeliveryIT.aSocietyOverItsShareIsSkippedAndTheOthersGoOn`, `MailBudgetIT` |
| AC-2.7 | ✅ | `MailBudgetIT.twoServersAndARestartCountEveryPlaceOnce` |
| AC-2.8 | ✅ | `MailBudgetIT.theCountersStartAgainAtMidnightInIndia` |
| AC-2.9 | ✅ | `ChannelSetupTest.limitsLineShowsTheThreeLimits`. That the sum fits the plan of a provider is OC-3, not run |
| AC-3.1 | ✅ | `LoginCodeMailpitIT`, `LoginCodeSendIT.aWorkingServerGetsOneMail` |
| AC-3.2 | ✅ | `LoginCodeMailTest.theMailHoldsTheCodeTheNamesAndTheWarningsAndNothingElse` |
| AC-3.3 | ✅ | `LoginCodeIT.aCodeStillWorksAfterNineMinutes`, `LoginCodeIT.aCodeOlderThanTenMinutesIsNotValid`, `LoginCodeIT.aCodeWorksOnceOnly` |
| AC-3.4 | ✅ | `LoginCodeIT.aCodeMailedToAnotherAddressIsNotValid`; through the app: `ChangeRaceIT` |
| AC-3.5 | ✅ | `LoginCodeSendIT`, `LoginCodeDispatcherTest` |
| AC-3.6 | ✅ | `LoginCodeDispatcherTest.aFullSendQueueDropsTheCodeAndCountsItOnceAMinute` |
| AC-3.7 | ✅ | every test that logs in; `ResourceRulesTest.mainCodeAndSettingsHaveNoSecondWayToALoginCode` |
| AC-3.8 | ✅ | section 10.2. The Hindi and Marathi mail texts are drafts, so the mails go out in English |
| AC-3.9 | ✅ | `LoginCodeIT.aCodeIsNoNotification` |
| AC-3.10 | ✅ | `LoginCodeIT.unknownDeactivatedExpiredAndCancelledNumbersAnswerLikeARegisteredOne` |
| AC-3.11 | ✅ | `LoginCodeDispatcherTest.aStopEmptiesTheQueues` |
| AC-4.1 | ✅ | `SameAnswerIT`, kinds (a) to (g); with a device mark: `KnownDeviceIT.theLookUpAndTheAnswerDoNotDependOnTheNumber` |
| AC-4.2 | ✅ | `LoginScreen.test.tsx` (web, phone), `auth.spec.ts` |
| AC-4.3 | ✅ | `AnswerTimeIT` (figures in 9.8); with the statements of the known device in every request: green in the CI run of slice E |
| AC-4.4 | ✅ | `CodeLimitIT.everyRefusalIsTheSameForKnownAndUnknownNumbers`, `LoginCodeIT.atMostThirtyCodesPerAddress` |
| AC-4.5 | ✅ | `SameAnswerIT` (wrong code, log lines) |
| AC-4.6 | ✅ | `LoginScreen.test.tsx`, `login-email.spec.ts` (the same screen for both numbers) |
| AC-4.7 | ✅ | `SharingRulesIT.anotherSocietyIsNeverCompared` |
| AC-4.8 | ✅ | `LoginCodeResolverTest.aPersonWithoutAUsableAddressIsLikeAnUnknownNumber` |
| AC-5.1 | ✅ | `LoginCodeIT.aLoginConfirmsTheAddressOnceAndAWrongCodeDoesNot` |
| AC-5.2 | ✅ | the same test |
| AC-5.3 | ✅ | `EmailDeliveryIT.aLoginWithACodeIsTheConfirmation` |
| AC-5.4 | ✅ | `CodeMixIT`, `LoginCodeMailTest` |
| AC-5.5 | ✅ | `EmailConfirmationIT` |
| AC-6.1 | ✅ | `EveryWayToCreateAPersonIT`, `InviteScreen.test.tsx`, `login-email.spec.ts` |
| AC-6.2 | ✅ | `EveryWayToCreateAPersonIT`, `LinkForms.test.tsx`, `Households.test.tsx`, `residents.spec.ts` |
| AC-6.3 | ✅ | `EveryWayToCreateAPersonIT`, `MyFlatScreen.test.tsx` |
| AC-6.4 | ✅ | `FlatImportAddressIT.aNewPersonNeedsOneAddressOfTheUsualFormat`, `FlatImportAddressIT.theAddressOfAnExistingPersonIsNeverChanged` |
| AC-6.5 | ✅ | `FlatImportAddressIT.theTemplateSaysThatTheAddressIsRequired` |
| AC-6.6 | ✅ | `FirstSetupIT` |
| AC-6.7 | ✅ | `EmailAddressTest`, `PersonEmailTest`, `email.test.ts` |
| AC-6.8 | ✅ | `EveryWayToCreateAPersonIT` |
| AC-6.9 | ✅ | `inviteText.test.ts`, `people.spec.ts` |
| AC-7.1 | ✅ | `LoginCodeIT.aPersonWithoutAnAddressIsLikeAnUnknownNumber` |
| AC-7.2 | ✅ | `LoginEmail.test.tsx` (web, phone), `login-email.spec.ts` |
| AC-7.3 | ✅ | the same tests |
| AC-7.4 | ✅ | `MyLoginEmailIT.aPersonWithoutAnAddressProvesOnlyTheNewOne` |
| AC-7.5 | ✅ | `EmailStateIT`, `LoginEmail.test.tsx` |
| AC-7.6 | ✅ | `login-email.spec.ts`, `PersonLoginEmailIT.anInvitedOrDeactivatedPersonIsToldByMail` |
| AC-7.7 | ✅ | `LoginReadinessReportIT` |
| AC-7.8 | ✅ | `OperatorCommandIT.theOperatorGivesTheOnlySocietyAdminAnotherAddress` |
| AC-8.1 | ✅ | `MyLoginEmailIT.savingTheProfileDoesNotTouchTheAddress`, `ProfileScreen.test.tsx` |
| AC-8.2 | ✅ | `MyLoginEmailIT.afterBothCodesTheNewAddressIsTheConfirmedLoginAddress` |
| AC-8.3 | ✅ | `MyLoginEmailIT.noStepCanBeSkipped`, `MyLoginEmailIT.fiveWrongTriesKillEachCode` |
| AC-8.4 | ✅ | `MyLoginEmailIT.aCancelledChangeIsOver`, `MyLoginEmailIT.everythingEndsAfterFifteenMinutes` |
| AC-8.5 | ✅ | `AccountTextsTest`, `AddressFromRequestIT`, `AddressChangedMailpitIT` |
| AC-8.6 | ✅ | `ChangeRaceIT.aLoginAndTheOwnChangeLeaveOnlyTheSessionOfTheChange`, `login-email.spec.ts` |
| AC-8.7 | ✅ | `MyLoginEmailIT.aProofIsWorthNothingInAnotherSession` |
| AC-8.8 | ✅ | `MyLoginEmailIT.aPersonWithoutAnAddressProvesOnlyTheNewOne`, `ChangeEmailScreen.test.tsx` |
| AC-8.9 | ✅ | `MyLoginEmailIT.threeStartsInADay`, `describeError.test.ts` |
| AC-8.10 | ✅ | `MyLoginEmailIT.theSharingRulesAreToldOnlyAfterTheProof` |
| AC-8.11 | ✅ | `ProfileUpdateIT`, `MyLoginEmailIT.savingTheProfileDoesNotTouchTheAddress` (see 11.10, point 10) |
| AC-8.12 | ✅ | `MyLoginEmailIT.ofTwoChangesOneWins` |
| AC-9.1 | ✅ | `PersonLoginEmailIT.onlyASocietyAdminOfTheSameSociety`, `LoginEmailMatrixIT` |
| AC-9.2 | ✅ | `EmailStateIT.theCommitteeSeesTheStateAndOnlyTheSocietyAdminTheAddress` |
| AC-9.3 | ✅ | `ChangeEmailScreen.test.tsx`, `PersonLoginEmailIT.refusedRequestsChangeNothing` |
| AC-9.4 | ✅ | `PersonLoginEmailIT.theNewAddressIsNotConfirmedAndEverythingOfThePersonEnds` |
| AC-9.5 | ✅ | `ChangeRaceIT` |
| AC-9.6 | ✅ | `PersonLoginEmailIT.theOtherSocietyAdminsAreToldAboutACommitteePerson` |
| AC-9.7 | ✅ | `PersonLoginEmailIT.notHisOwn` |
| AC-9.8 | ✅ | `PersonLoginEmailIT.refusedRequestsChangeNothing` |
| AC-9.9 | ✅ | the same test; `ChangeEmailScreen.test.tsx` (a stale page says so) |
| AC-9.10 | ✅ | `PersonLoginEmailIT.fiftyActionsInAnHour`, `AdminLimitIT.invitesNumbersAddressesAndRenewalsCountTogether` |
| AC-9.11 | ✅ | jest: `ChangeEmailScreen.test.tsx`, `LoginEmail.test.tsx`. On a real phone: DC-17, not run |
| AC-10.1 | ✅ | `FirstSetupIT` |
| AC-10.2 | ✅ | `OperatorCommandIT.theOperatorGivesTheOnlySocietyAdminAnotherAddress` |
| AC-10.3 | ✅ | `OperatorCommandIT.theExpiredInviteOfASocietyAdminIsRenewedAndHeCanLogIn` |
| AC-10.4 | ✅ | `FirstSetupIT`, `OperatorCommandIT.changeEmailSaysWhatItDidAndWhatItDidNot` |
| AC-10.5 | ✅ | `OperatorCommandIT.theTestMailIsHandedToTheMailServerWithoutACode`. That a mail arrives is OC-1, not run |
| AC-10.6 | ✅ | `HspApplicationCommandTest` |
| AC-10.7 | ✅ | README, "The only Society Admin cannot log in" |
| AC-11.1 | ✅ | `SharingRulesIT.fourResidentsMayShareAndTheFifthMayNot` |
| AC-11.2 | ✅ | `SharingRulesIT.theLastPlaceIsGivenOnce`, `V31PersonEmailIT` |
| AC-11.3 | ✅ | `SharingRulesIT.aCommitteePersonSharesWithNobody`, `SharingRulesIT.aCommitteeRoleNeedsAnOwnAddress` |
| AC-11.4 | ✅ | `CodeMixIT` |
| AC-11.5 | ✅ | `EmailAddressTest`, `SharingRulesIT` |
| AC-11.6 | ✅ | `FlatImportAddressIT.theLimitCountsTheSocietyAndTheFile` |
| AC-11.7 | ✅ | `InviteScreen.test.tsx`, `ChangeEmailScreen.test.tsx` |
| AC-11.8 | ✅ | `LoginEmail.test.tsx`, `ChangeEmailScreen.test.tsx` |
| AC-12.1 | ✅ | `LoginCodeIT.atMostFiveCodesPerNumber`, `LoginCodeIT.atMostThirtyCodesPerAddress` |
| AC-12.2 | ✅ | `CodeLimitIT.oneAddressGetsThreeCodesOfANumberInAnHour`, `CodeLimitIT.oneAddressCannotUseUpTheDayOfANumber` |
| AC-12.3 | ✅ | `KnownDeviceIT` (12 tests), `KnownDeviceForgottenIT` (5), `auth.spec.ts` (cookie), `secureTokenStore.test.ts` (phone) |
| AC-12.4 | ✅ | `KnownDeviceIT.aPhoneAndABrowserShareTheThree` (10 + 3), `MailAddressLimitIT.aSharedMailboxGetsTenLoginCodesAnHour` |
| AC-12.5 | ✅ | `CodeLimitIT.everyRefusalIsTheSameForKnownAndUnknownNumbers` |
| AC-12.6 | ✅ | `WrongCodeLimitIT`, unchanged |
| AC-12.7 | ✅ | `AdminLimitIT` (4 tests) |
| AC-12.8 | ✅ | `FamilyLimitIT` (3 tests), `MyFlatScreen.test.tsx`, `Households.test.tsx` |
| AC-12.9 | ✅ | `FamilyLimitIT.fiveRefusedTriesInADay` |
| AC-12.10 | ✅ | `LimitsAcrossServersIT` (4 tests) |
| AC-12.11 | ⚠️ | written here (12.9) and in requirements section 8 (E-10). The part "in the security report" belongs to the security tester |
| AC-13.1 | ✅ | `StartupSettingsGuardTest`, `ResourceRulesTest` |
| AC-13.2 | ✅ | the same tests |
| AC-13.3 | ✅ | `StartupSettingsGuardTest`, `ProductionCookieIT` |
| AC-13.4 | ✅ | `StartupSettingsGuardTest.anOperatorCommandAndTheRelaxedProfilesNeedNoMailServer` |
| AC-13.5 | ✅ | the same tests |
| AC-13.6 | ✅ | `NotificationChannelsStartIT.theStrictStartNamesTheListInTheReadme`; README, "Before any server" |
| AC-13.7 | ✅ | `NotificationChannelGuardAddressTest.anUnknownHostNameIsAnErrorLineOfAStrictStart` |
| AC-13.8 | ⚠️ | slice A (`3a87ef2` to `de5c50a`) is before the sender (`5fe9abf`); the criterion asks the tester to confirm it |
| AC-14.1 | ✅ | `MyLoginEmailIT`, `NoSecretAnywhereIT`; the device mark too: `KnownDeviceIT.theCookieIsProtectedAndOnlyHashesAreStored` |
| AC-14.2 | ✅ | `NoSecretAnywhereIT` (all loggers at TRACE, also the device mark) |
| AC-14.3 | ✅ | `AddressFromRequestIT` |
| AC-14.4 | ✅ | `NoSecretAnywhereIT`, `EmailAddressTest` |
| AC-14.5 | ✅ | `LoginCodeMailTest.anErrorComesBackAsItsKind` |
| AC-14.6 | ✅ | `MyLoginEmailIT`, `PersonLoginEmailIT`, `OperatorCommandIT`; limits: `AdminLimitIT`, `FamilyLimitIT` |
| AC-14.7 | ✅ | `LoginCodeMailTest.oneMailToTheOneAddress` |
| AC-15.1 | ✅ | the three languages in the same commits, key-set tests; hi and mr are drafts |
| AC-15.2 | ✅ | pictures in `screenshots/`: normal state and main error of all eleven screens at 1280 and 390 px, looked at (12.6) |
| AC-15.3 | ✅ | jest: `LoginScreen.test.tsx`, `InviteScreen.test.tsx`, `LoginEmail.test.tsx`, `ChangeEmailScreen.test.tsx`, `Households.test.tsx`; CI builds the bundles for Android and iOS, also done locally. A real phone: DC-15 and DC-17, not run |
| AC-15.4 | ✅ | `login-email.spec.ts` (all five flows, codes read from the mail server); CI `e2e` |
| AC-15.5 | ✅ | `LoginScreen.test.tsx`, `LoginEmail.test.tsx`, `InviteScreen.test.tsx`; seen on a real phone: DC-17, not run |
| AC-15.6 | ✅ | `LoginCodeMailpitIT`, `AddressChangedMailpitIT`, `AccountTextsTest` |
| AC-16.1 | ✅ | every test above runs without a provider, a domain or a phone |
| AC-16.2 | ✅ | OC-1 to OC-8, DC-15 and DC-17 are listed as "not run" (README, 12.8) |
| AC-16.3 | ✅ | README, "Mail provider (F-025)" |
| AC-16.4 | ✅ | `LoginEmailMatrixIT`, `PermissionMatrixIT` |
| AC-16.5 | ✅ | `OtherSocietyIT` |
| AC-16.6 | ✅ | `CodeLoadIT` (figures in 9.8) |

**Self-check list**

1. **Every viewer:** `LoginEmailMatrixIT` has a row for each action of 4a and a column for each role; a resident of another flat and an admin of another society get nothing (`OtherSocietyIT`). The refusal of a family try names nobody and is the same for every number (`FamilyLimitIT`).
2. **Traps:** the only Society Admin ✅ 12.1; the same answer and time ✅ `CodeLimitIT`, `KnownDeviceIT.theLookUpAndTheAnswerDoNotDependOnTheNumber`, `AnswerTimeIT`; `otp-mobile` first ✅; each limit red without it ✅ 12.4; three languages in the same commit ✅; `V29` to `V32` unchanged, `V33` in `HealthAndFlywayIT` ✅; no code, address, number or mark in a log ✅ `NoSecretAnywhereIT`; build rules without an exception ✅.
3. **Deviations:** 12.10; none contradicts the permission table.
4. **Inputs:** a mark that is too long, empty or not a mark counts as none (`anyOtherMarkIsLikeNoMark`); a hostile name in a mail (`AddressChangedMailpitIT`); limits outside their range stop the start (`StartupSettingsGuardTest`).
5. **Screens:** eleven screens at 390 and 1280 px in en, hi, mr; the normal state of S-6, S-14, S-17 and S-18 in English only. No raw text key, no sideways scrolling; looked at.
6. **Nothing weakened:** 12.6.
7. **Clean push:** 12.8.
