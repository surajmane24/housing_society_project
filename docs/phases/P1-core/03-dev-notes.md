# Phase 1 phase-end fix round: Developer notes
**Author:** developer · **Plan:** `fix-round-plan.md` · One section for each batch.

# Batch 1: CI (B-099, B-015, B-025)
**Date:** 2026-12-28 · **Round:** 1 · No design needed (plan section 3)

## 1. Task checklist
- [x] B-099: `backend-integration` is two jobs (`c4b35d14`, balanced again in `0b992d38`)
- [x] B-015: traces of a failed `e2e` run are kept 7 days (`3fdd5663`)
- [x] B-025: the images of CI come from public mirrors, by digest (`2b11f112`)

**Names of the jobs for B-088 (required checks):** `backend`, `backend-integration-1`, `backend-integration-2`, `frontend`, `e2e`. The old name `backend-integration` no longer exists.

## 2. Files changed
- CI: `.github/workflows/ci.yml`, new `.github/scripts/ci-images.sh`
- Backend, tests only: new `backend/src/test/it-part-1.txt`, new `IntegrationPartsTest`, `TestImagesTest` (one check more), `TestImages` (comment)
- Documents: `README.md` (CI), `docs/FEATURE_REGISTRY.md`, `docs/PROJECT_PLAN.md`
- Product code, `backend/pom.xml`, `compose.yaml`, web, mobile, shared, migrations: not changed

## 3. How it works
- **B-099.** `it-part-1.txt` names packages (billing, complaint, expense, notice, report). Part 1 runs only these (`-Dfailsafe.includesFile`), part 2 everything except these (`-Dfailsafe.excludesFile`, the same file). So no class can be in both or in none, and a class of a new package goes into part 2 by itself. The contract step stays in part 2, where `OpenApiSpecExportIT` runs. Both jobs come from one definition (matrix); one red part does not stop the other. The limit is 30 minutes as before.
- **B-015.** `retention-days: 7` on `e2e-failure`. The backlog row speaks of two upload steps; the job has one.
- **B-025, default D-8 applied, product owner to review.** `ci-images.sh` asks for each image by its digest, first from `mirror.gcr.io`, then from a second source (`public.ecr.aws` for PostgreSQL, `ghcr.io` for the S3 server and Mailpit, Docker Hub for the small clean-up helper `ryuk`), 3 rounds with a pause, and gives it the usual name. No account, no secret. The containers of `e2e` start with `--pull never`, and the three Java test steps are followed by a check that is red if a test downloaded an image itself. The job `backend` needed it too: a few of its tests start a database.

## 4. Reuse
- Reused: `maven-download.sh`, `show-failed-backend-tests.sh`, the cache steps, `TestImages`.
- New (registry updated: yes): `ci-images.sh`, `it-part-1.txt` with `IntegrationPartsTest`.

## 5. Results
| CI run | Commit | backend | integration-1 | integration-2 | frontend | e2e | Integration tests |
|---|---|---|---|---|---|---|---|
| 52153391726, before | `53da07e9` | 3:34 | 14:50 (one job) | | 4:46 | 15:21 | 2,118 |
| 52156539945, first split | `c4b35d14` | 3:21 | **14:12** | 9:16 | 4:04 | 13:20 | 1,283 + 835 = 2,118 |
| 52158737276, first attempt | `0b992d38` | 3:24 | 11:46 | 10:22 | 3:52 | 16:15 | 1,088 + 1,030 = 2,118 |
| 52158737276, second attempt | `0b992d38` | 2:29 | 11:34 | 11:48 | 4:08 | 12:58 | 1,088 + 1,030 = 2,118 |

- All runs green. Skipped: 2 in each run (`BillingAutoRunJobIT`, `PeopleTesterIT`), as before the split.
- **Every class once:** the test reports of both parts compared by name with the 353 classes of run 52153391726: none in both, none missing, none new, the same number of tests in each class.
- **Balance:** the first split was right in number but not in time (14:12 on a slow runner), so `flat` and `setup` went to part 2. The class times of eight earlier green runs (13.9 to 21.9 minutes of tests in one job) give 6.1 to 11.3 minutes for part 1 and 7.8 to 10.6 for part 2, plus about 1.5 minutes for the other steps. This is a calculation, not a measured run on the slowest runner.
- Unit tests in CI: 1,627 (1,624 + 3 new). Browser tests: 135.
- Locally: `IntegrationPartsTest` 3 and `TestImagesTest` 2 green, in a copy outside the project folder. No full local run: no migration, `com.hsp.common` product code, security or shared package was touched.
- **Digests:** the digest of each of the four images is the same at Docker Hub and at `mirror.gcr.io`; the second sources were compared too (`docker buildx imagetools inspect`).
- **`ci-images.sh` with a stand-in for docker:** first 3 downloads refused: goes on with the next source and round, exit 0; all refused: 3 rounds, exit 1; unknown name: exit 1. In CI every image came from the first source in round 1, so the second sources have not been used in a real run.

### B-015: what the traces hold
The repository is public, so anyone with a GitHub account can download them.
- All 31 stored traces were read by a script (6,096 files, also inside the zip files). Mail addresses: only test domains (`example.in`, `example.com`, `example.test`, `hsp.local`) and message numbers with the name of the CI machine. Phone numbers: the invented `9000000xxx` / `9000001xxx`, the example in the input field, and three numbers that `people-tester.spec.ts` makes up from the time. Servers: `localhost`, invented names and private addresses of the CI machine.
- Secrets: a search for the usual forms of GitHub, AWS, Google and Razorpay keys and private keys found none. The workflow uses no secret of the repository.
- They do hold login codes and access tokens of the throw-away stack. The tokens (781) last 10 minutes and are signed with the published local-only key, which `StartupSettingsGuard` refuses outside the profiles local, test and dev.
- Limit of this check: a search for patterns. Screenshots were not looked at one by one; they show the same invented data.
- The 7 days apply to new runs. **The 31 old traces keep their 90 days** (the last until 2027-03-27). I deleted none; the product owner may.

## 6. Deviations
- B-099 has two commits: the second balances the parts after the first measurement.
- B-025: Docker Hub is still the second source for `ryuk`, because no second public mirror was looked for.

## 7. Known limitations
- A raised image version needs its new digest in `ci-images.sh`. If it is forgotten, `TestImagesTest` or the check after the tests is red.
- `mirror.gcr.io` is a cache of Google without a promise for every image; that is why there is a second source.
- Seven days were read in `ci.yml`, not seen on a stored file: no `e2e` run has failed since.
- Later batches add tests. If one part comes near 15 minutes, move one line in `it-part-1.txt`.

## 8. Self-verification
| Item | Status | Evidence |
|---|---|---|
| B-099 every class in exactly one part | ✅ | comparison above; `IntegrationPartsTest` |
| B-099 a new class falls into one part by itself | ✅ | same file as list and as exception; not tried with an extra class |
| B-099 each part clearly below 15 minutes | ✅ | 11:46 and 10:22; 11:34 and 11:48 |
| B-099 limit 30 minutes, contract step works | ✅ | `ci.yml`; step green in part 2 |
| B-015 7 days, no real data, no secret | ✅ | `ci.yml`; search above, with its limit |
| B-025 same digests, no account, no secret | ✅ | log of 52158737276, "from mirror.gcr.io … (round 1)" in all four Java jobs |
| B-025 `compose.yaml` unchanged | ✅ | `git diff 6e303620 -- compose.yaml` is empty |

**Self-check list:** 1 viewers, 4 inputs, 5 screens: do not apply, no product code changed. 2 watch-out items: contract step, `compose.yaml`, job names, all above. 3 deviations: section 6. 6 nothing weakened: no test deleted, disabled or loosened. 7 clean push: run in the note of `HANDOFF.md`.

## ▶ START NEXT AGENT
See the end of the note "developer → business-analyst (batch 1)" in `HANDOFF.md`.

# Batch 2: Load and stored data on the server (B-062, B-046, B-093, B-028)
**Date:** 2026-12-28 · **Round:** 1 · Design sections 0, 1, 3, 4, 5.1, 9

## 1. Task checklist
- [x] T-2.1 B-062: opening balances in chunks of 500 (`56669285`, test repaired in `2960c173`)
- [x] T-2.2 to T-2.5 B-046: bounded queue, test message, strict numbers, pool and time limit (`139f0fd7`, repaired in `3f974830`)
- [x] T-2.6 B-093: log categories (`c7a7121e`)
- [x] T-2.7 B-028: V34 (`4a5b90f4`, repaired in `f5168932`)

## 2. Files changed
- **Backend:** `OpeningBalanceService`, `DuesLedger`, `FlatDueRepository`, `FlatCreditRepository`, `MoneyAllocationRepository`; `NotificationDispatcher`, `DeliveryWorker`, `TestNotificationService`, `TestNotificationResult`, `MyTestNotificationController`; new `common/json/StrictNumbersModule`; `GlobalExceptionHandler`, `ErrorCode`, `ConstraintErrors`, `ExportGate`, `ExportTries`; `application.yml`, `messages*.properties`; new `V34__person_needs_membership.sql`
- **Shared:** `api/notificationSettings.ts` with its hook, `openapi.json`, `schema.d.ts`, texts in `en`, `hi`, `mr`
- **Web and phone:** the component `TestMessageSection` did not need a change (hook and texts do it), its tests are extended
- **Test data:** `web/e2e/db.ts` and `tools/load-test/seed.sh` run one call as one transaction (V34)
- **CI:** `e2e` in two halves (`7eb3e848`)
- **Documents:** `README.md`, `.env.example` (three new variables), `FEATURE_REGISTRY.md`, `PROJECT_PLAN.md`

## 3. B-062: measurement
One save of the opening balances of a whole society, one transaction, one lock.

| Rows | Before, laptop | After, laptop | After, CI, slowest of four runs | Limit on CI |
|---|---|---|---|---|
| 2,000 new | 72.6 s | 4.3 s | 2.3 s | |
| 2,000 changed | not measured | 7.0 s | **4.7 s** (others 4.6, 3.1, 2.8) | 10 s |
| 5,000 new | 462.8 s | 15.2 s | 6.3 s | |
| 5,000 changed | not measured by me (F-008: about 224 s) | 22.0 s | **13.1 s** (others 12.8, 9.5, 8.3) | 30 s |

CI runs 52172926294, 52176176263, 52178160175, 52180620870.

**Where the time went** (thread dumps during the save): every row was flushed on its own, and each flush and each query compares every object the transaction has loaded. So the time grew with the square of the rows. "Changed" was not measured on the old code, because the test was already red at the first save.
**No other transaction rule was needed;** ADR-015 is unchanged.

## 4. Reuse
- Reused: `OpeningBalanceService` with `DuesLedger`, `NotificationDispatcher`, `TestNotificationService`, `ConstraintErrors`, `ExportTries`, the schema `hsp_rls`, `RecordingSender`.
- New (registry updated: yes): `StrictNumbersModule`, `NotificationDispatcher.runAfterCommit`, `DuesLedger.replaceOpenings`, `hsp_rls.person_needs_member`; tests: `OwnerJdbc.together`, `BusyDispatcherSupport`, `RecordingSender.holdUntil`.

## 5. Criteria
| ID | Status | Evidence |
|---|---|---|
| AC-B062.1 | ✅ | `OpeningBalanceTimingIT`: 2,000 changed rows 4.7 s on CI at most |
| AC-B062.2 | ✅ | the same: 5,000 changed rows 13.1 s on CI at most |
| AC-B062.3 | ✅ | the same: one audit row for each changed flat; another billing write of the society gets "busy" during the save, another society saves meanwhile |
| AC-B062.4 | ✅ | `OpeningBalancesIT`, `LedgerRandomIT`, `QaLedgerIT`, `PaymentConcurrencyIT`, `PaymentReversalIT`, `LateFeeWaiverIT` green, not changed |
| AC-B046.1 | ✅ | `NotificationDispatcherQueueIT`: full queue is 503 at once, nothing stored, place free again after a roll-back. Texts in three languages; hi and mr are drafts: **Default applied (D-14), product owner to review** |
| AC-B046.2 | ✅ | `TestNotificationIT` (202 at once with a slow mail server, result by id, 404 for others and after one hour), hook test, component tests web and phone |
| AC-B046.3 | ✅ | `StrictNumbersTest`, `StrictNumbersIT` (10 addresses) |
| AC-B046.4 | ✅ | `StatementTimeLimitIT`; `MoneyTypesTesterIT` with the real limits: 500 flats, send 12.5 to 21.5 s on CI (37.7 s on the laptop) for the whole request. **Defaults applied (20 connections, queue 200, 60 s), product owner to review** |
| AC-B046.5 | ✅ | `LoginCodeWhileBusyIT`; code of the login codes not touched |
| AC-B093.1 | ✅ | `NoSecretAnywhereIT`: login, invite, change of an address, their mails |
| AC-B093.2 | ✅ | **red without the change** (2 of 3 scenes, addresses and numbers in the log), green with it |
| AC-B093.3 | ✅ | the test looks for whole numbers and addresses only |
| AC-B028.1 | ✅ | such a record cannot be saved: `RlsSecurityTesterIT.sec5_…` (turned round), `V34PersonNeedsMembershipIT` |
| AC-B028.2 | ✅ | the same test invites the number afterwards |
| AC-B028.3 | ✅ | `EveryWayToCreateAPersonIT`, `FirstSetupIT`, the import tests, all in CI |

## 6. What is worth knowing
- **B-093.** The library asks only once, when it is loaded, whether it is at TRACE. So `NoSecretAnywhereIT`, which sets TRACE later, could not see the finding and would have stayed green. `TestDatabase` now loads the class at TRACE first. The new scene "invite" found two more categories that wrote the request body; both stay at INFO now too.
- **B-028, every place that inserts a person:** `PeopleCommandService` (set-up, invite) and `ResidentAccessService` (flat screens, import) write person and membership in one transaction. Nine test classes, the browser tests and the load test wrote a person alone or one after the other with the membership; they were corrected (the SQL files run in one transaction now), no product code was bent. V34 deletes people without a membership and stops, naming only their number, if other rows refer to one.
- **Test message.** The answer is now 202 with `SENDING` and an id; `GET /api/v1/me/test-notification/{id}` gives the result for one hour, to the person himself only. After 60 seconds without a result the screen says "No answer in time".

## 7. Deviations
- B-062: a chunk is flushed a few times, not once: the unique indexes (one open row for a flat) need the old row closed before the new one is written.
- `StatementTimeLimitIT` uses a limit of 2 seconds instead of a statement of 61 seconds, so the suite does not wait a minute. The real figures are read from `application.yml` by the same test.
- An empty text `""` for a whole number is refused now (before: treated as missing). It follows from "only digits".
- B-093: three categories instead of one (section 6).
- B-028: `GlobalExceptionHandler` also reads the name of a constraint from the text of a refused commit, because such an error does not pass through Hibernate. Only the name is taken.
- Older tests changed: four assertions 200 to 202 for the test message (the contract changed), and the test data of section 6. `PlatformTablesRlsIT` lists the new function; the application may not call it itself. `MemberPersistenceIT` makes its person with a deleted membership. Nothing deleted, disabled or loosened.

## 8. Results
| CI run | Commit | backend | integration-1 | integration-2 | frontend | e2e | Result |
|---|---|---|---|---|---|---|---|
| 52168836412, before | `c097a9e1` | 3:33 | 11:14 | 11:43 | 3:29 | 16:03 | green |
| 52172926294 | `56669285` (B-062) | 3:00 | 8:19 | stopped | 3:51 | stopped | stopped by my next push; the finished jobs were green |
| 52174149629 | `139f0fd7` (B-046) | red | red | 12:18 | 4:24 | 15:45 | red, causes below |
| 52176176263 | `4a5b90f4` (B-093, B-028) | red | 7:47 | 9:12 | 4:53 | 15:48 | red, cause below |
| 52178160175 | `f5168932` | 3:45 | 11:08 | 10:40 | 3:55 | 16:21 | **green** |
| 52180620870 | `7eb3e848` | 3:46 | 10:32 | 9:04 | 3:58 | 8:56 and 8:50 | **green in all six jobs** |

- **52178160175:** 1,656 unit tests, 1,090 + 1,042 integration tests (one skipped in each part, as before), 135 browser tests, contract without a difference.
- **52180620870:** the same numbers; the browser tests are 71 + 64 = 135.
- **e2e was above 13 minutes** (also before this batch). It runs as `e2e-1` and `e2e-2` now, each with its own stack; Playwright divides the files (`--shard`). **The names of the checks for B-088 are now:** `backend`, `backend-integration-1`, `backend-integration-2`, `frontend`, `e2e-1`, `e2e-2`.

**Red on the way, and why**
1. `SqlNameRulesTest`: the time limit of an export was set with `set_config`, which only the society binding may use. Now `SET LOCAL`, as the design says.
2. `OpeningBalanceTimingIT`: a race in my own test. While it waited for "busy" it made charge heads, and on a fast machine reached the 30 that a society may have before the save held the lock. It waits for the lock now; no limit was changed.
3. `GuardRailRulesTest`: the error handler used `SQLException`, which only the approved classes may. It reads the text of the cause now; the list was not extended.
1 and 3 were visible locally, had I run (1) or read to the end (3) the unit tests before the push.

**Local** (a copy outside the project folder): the affected classes, then all unit tests and build rules, green. Migration and `com.hsp.common` ask for a full local run; CI is the full run, as the task says. `pnpm format:check` names one file, in the untracked folder of another matter.

## 9. Known limitations
- The queue counts per server, not over all servers.
- If the server stops between the answer and the send, the test message shows "No answer in time".
- The trigger runs once for each new person. `FlatImportTimingIT` stays within its limit; the time was not compared with the time before.
- `tools/load-test/seed.sh` was changed for V34 but not run.

**Self-check list:** 1 viewers: result of a test message by another person 404, without login 401 (`TestNotificationIT`, matrix). 2 watch-out items: sections 3 and 6. 3 deviations: section 7, none touches a permission. 4 inputs: AC-B046.3. 5 screens: only two texts are new; the component tests cover them in English, **pictures at 390 and 1280 px in three languages were not taken**. 6 nothing weakened: section 7. 7 clean push: section 8.


# Batch 3: Request limits (B-004, part 1)
**Date:** 2026-12-28 · **Round:** 1 · Design sections 0, 1, 3, 4, 5.2, 9

## 1. Task checklist
- [x] T-3.1 `@RequestLimit`, counts for a society, settings, start check, V35, texts (`dcea7ae7`)
- [x] T-3.2 to T-3.4 limits on the import, the bill-run preview, the bulk reminder, the dashboard and the reports (`dcea7ae7`)
- [x] T-3.5 size of a request and of one text (`dcea7ae7`, repaired in `bd7603a4`)
- [x] T-3.6 cap of the audit rows (`dcea7ae7`)
- [x] T-3.7 one export place for one society (`1357a4fc`)
- [x] T-3.8 measured, remedy needed and built (`d53451fa` tool, `e9180acb` remedy)
- [x] CI: a third integration job, because `backend-integration-1` was at 12:43 (`5fa830d7`)
- [x] T-3.9 all suites with the default figures (section 8)

## 2. The limits
**Every figure: Default applied (D-30), product owner to review.** All are settings (README, "Limits for heavy requests").

| Name (`limit` in the answer) | One person | One society | Answer |
|---|---|---|---|
| `flat-import-preview` | 20 in 10 minutes | 60 an hour | 429 |
| `flat-import` | 10 in 10 minutes | 30 an hour | 429 |
| `flat-import-error-file` | 20 in 10 minutes | 60 an hour | 429 |
| `bill-run-preview` | 6 a minute | | 429 |
| `reminder-preview` | 6 a minute | | 429 |
| `reminder-send` | 6 a minute | one at a time | 429; 409 `REMINDERS_BUSY` |
| `reads`: dashboard and reports together | 120 a minute | | 429 |
| `heavy-picture`: pictures that ended at the time limit | 5 an hour | | 429 for pictures, PDFs go on |
| `session-renewed-again`: audit rows | 60 an hour | | nothing is refused |
| Request without a file | 65,536 bytes; 1,048,576 on the large addresses | | 413 `REQUEST_TOO_LARGE` |
| One text in a request | 20,000 characters | | 400 at the field |
| Export files | | one place of each server | 429 `EXPORT_SERVER_BUSY` as before, after the short wait |

**Addresses with one row for every flat**, each measured with 5,000 rows (`JsonBodyLimitIT`):

| Address | Bytes |
|---|---|
| `PUT /opening-balances` | 555,053 |
| `PUT /charge-heads/{id}/flats` (not named in the design) | 305,023 |
| `POST /one-time-charges` | 195,261 |
| `POST /one-time-charges/preview` | 195,168 |

A "reminder for chosen flats" (design 5.2) does not exist; the bulk reminder takes filters only. The test reads the request of every address and is red when one with a list of more than 200 elements is missing from the settings.
**Longest text:** the largest `@Size` of a text is 500; a notice may have 5,000 characters, 10,000 when all are emoji. So 20,000 stays.

## 3. T-3.8: two people upload the heaviest pictures (F-009 SEC-2)
`tools/load-test/HeavyPictures.java`: own server with 1,712 MB and 6 processors on the laptop, on mains power. Another person uploads a phone photo every 4 seconds for 2 minutes. "Slow" is a picture that ends at the time limit of 6 seconds (refused); "large" is a photo of 50 megapixels (stored).

| Scene, 2 minutes each | His uploads refused, before | With the remedy | His slowest stored photo, before / after |
|---|---|---|---|
| Nobody else | 0 of 15 | 0 of 15 | 0.6 s / 0.6 s |
| Two people, slow pictures, one at a time | **8 of 27** | **2 of 29** (seconds 1 and 19) | 5.3 s / 5.0 s |
| Two people, slow pictures, 20 at a time | 1 of 30 | 1 of 30 (second 1) | 5.0 s / 5.2 s |
| Three people, slow pictures, 20 at a time | 2 of 29 | 2 of 29 (seconds 1 and 19) | 5.1 s / 5.0 s |
| Two people, large photos, one at a time | 0 of 30 | 0 of 30 | 2.8 s / 3.2 s |
| Two people, large photos, 20 at a time | 0 of 29 | 0 of 29 | 5.4 s / 5.3 s |
| Three people, large photos, 20 at a time | 0 of 28 | 0 of 29 | 7.8 s / 6.0 s |
| **All** | **11** | **5** | |

- **Another person was still refused, so the remedy of the design is built:** after 5 pictures in an hour that ended at the time limit, a person gets no place for a picture until the oldest is an hour old (429; PDFs go on). `HeavyPictureLimitIT`.
- **What it changes:** the refusals stop after about half a minute (5 pictures of 6 seconds); without it they go on as long as the 60 uploads of the hour last. **What stays:** in that first half minute another person can still be refused (503, "try again"). With 20 at a time the 60 uploads of the hour are used up within seconds, so the remedy changes nothing there.
- The server was not restarted and ran in its memory limit. The figures of F-009 (1 of 14 refused) came from another machine load and cannot be compared one to one.

## 4. Files changed
- **Backend, new:** `common/limit/` `RequestLimit`, `LimitedRequest`, `LimitProperties`, `RequestLimits`, `RequestLimitConfig`; `common/web/JsonLimitProperties`; `common/json/RequestJsonConfig`; `auth/service/RenewedAgainAudit`; `V35__request_limits.sql`
- **Backend, changed:** `ActionLimit`, `ActionLimitReached`, `ActionLimiter`, `ActionTries`, `RequestBodyLimitFilter`, `ErrorCode`, `GlobalExceptionHandler`, `AuditAction`, `StartupSettingsGuard`, `ExportGate`, `SessionService`, `DuesReminderService`, five controllers (annotation only), `FileStorageService`, `FileRefusal`, `FileUploadCheck`, `ImageCleaner`, `UploadTries`, `application.yml`, `messages*.properties`
- **Shared:** `api/errors.ts`, `format/files.ts`, texts in `en`, `hi`, `mr`. **Web:** `BulkReminderDialog`. **Phone:** nothing (it has no bulk reminder and no import). **Contract:** exported again, no difference.
- **CI:** `ci.yml`, `it-part-1.txt`, new `it-part-3.txt`, `IntegrationPartsTest`
- **Tools and documents:** `tools/load-test`, `README.md`, `.env.example`, `FEATURE_REGISTRY.md`

## 5. Reuse
- Reused: `ActionLimiter` and `ActionTries` for every count, also for the pictures; `AdvisoryLock.tryLock`, `ExportGate`, `UploadTries`, `RequestBodyLimitFilter`, `StartupSettingsGuard`, `ProblemFactory`, `describeError`, `TestPhotos`, the load test.
- New (registry updated: yes): `@RequestLimit`, the settings `hsp.limits` and `hsp.web`, `takeAlone`, `takeIfRoom`, `ActionLimit.Scope`; test helper `LimitRows`.

## 6. Criteria
| ID | Status | Evidence |
|---|---|---|
| AC-B004.1 | ✅ | `FlatImportLimitIT`: each of the three addresses, last place and first refusal for the person and for the society; the three do not share places |
| AC-B004.2 | ✅ | `BillRunPreviewLimitIT`: the 7th in a minute refused, a colleague goes on, the bills can be made |
| AC-B004.3 | ✅ | `ReminderLimitIT`: the 7th preview and the 7th send; a second send during a send is 409 within a second, in three languages; another society sends |
| AC-B004.4 | ✅ | `ReadsLimitIT`: seven addresses count together; a new address without the limit makes the test red |
| AC-B004.5 | ✅ | `JsonBodyLimitIT`: one byte too many with and without a length; the answer comes when only the head was sent; an upload of 5 MB passes |
| AC-B004.6 | ✅ | the same: 20,001 characters are 400 at the field, also deep in a list |
| AC-B004.7 | ✅ | `SessionRenewedAgainCapIT`: the 61st row over two sessions is not written, four sessions write 60; the sessions behave as before, the end of a session by a copied token is still recorded |
| AC-B004.8 | ✅ | `ExportGateSecurityIT.sec3_…` (two tests, turned round) |
| AC-B004.9 | ⚠️ partly | Measured and written down (section 3), the remedy named by the architect is built: `HeavyPictureLimitIT`. Another person can still be refused in the first half minute (5 of 191 uploads instead of 11 of 188). Whether that is enough: architect and Manager |
| AC-B004.10 | ✅ | `RequestLimitIT`: two servers on one database, new objects as after a restart, the last place once for six requests at the same moment; `LimitFiguresTest`: figures from the settings |
| AC-B004.11 | ✅ | `RequestLimitIT`: 429 with `Retry-After`, `limit` and the text in three languages; `LimitFiguresTest`: no profile, workflow or browser test sets another figure; all timing and browser tests green (section 8). Hindi and Marathi are drafts: **Default applied (D-14), product owner to review** |

A person without the permission uses no place (`RequestLimitIT`, `FlatImportLimitIT`, `ReadsLimitIT`). A refusal is recorded once for each window.

## 7. Deviations from the design
1. **Not a `HandlerInterceptor`.** An interceptor runs before `@PreAuthorize`, so a person without the permission would use places. The count is an advisor directly behind the permission check.
2. **No second filter.** `RequestBodyLimitFilter` existed and does the same work; it has the general limit now. A JSON body that is too large is `REQUEST_TOO_LARGE` everywhere (before: `FILE_TOO_LARGE`, a text about files). This also does the server part of B-059 for these requests.
3. **Mapper of the requests.** The limit for one text is on the JSON of requests only. As a general setting it also cut off stored notification values (found by `NotificationSecurityTesterIT`).
4. **SEC-25.** The audit row is written right after the renewal, in a transaction of its own: the society is known only then. If that fails, the renewal still works and an error is logged. `RenewedAgainAudit` is on the list of classes that may choose a society (`GuardRails`): **please review**.
5. **Names.** The record of a refusal for a whole society has a name of its own (`…_SOC_NOTED`), or the record for one person would hide it.
6. **Heavy pictures** are counted in `action_attempt` with `ActionLimiter`, called by `UploadTries`; the table of the uploads allows no change of a row. V35 was completed for it after its first push; no database outside the tests had it.
7. **`BulkReminderDialog`** sends one request for a double click. The second one was answered 409 and hid the result of the first.

## 8. Results
| CI run | Commit | backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | Result |
|---|---|---|---|---|---|---|---|---|---|
| 52182605001, before | `7a53fe06` | 3:30 | 12:22 | 11:44 | | 3:19 | 8:05 | 8:15 | green |
| 52188298449 | `d53451fa` | 2:47 | red, 9:50 | red, 8:47 | | 4:14 | 8:34 | red, 8:06 | red, causes below |
| 52191200102 | `e9180acb` | 3:34 | 12:43 | 11:41 | | 4:45 | 8:09 | 9:42 | **green in all six jobs** |
| 52193378994 | `5fa830d7` (three integration jobs) | 3:25 | 8:42 | 6:47 | 9:28 | 5:10 | 11:09 | 9:18 | **green in all seven jobs** |

- **52191200102:** 1,673 unit tests, 1,096 + 1,065 = 2,161 integration tests (one skipped in each part, as before), 135 browser tests, contract without a difference.
- **52194952748** (`3db13cf2`, documents only): **red** in `backend-integration-3` (8:34), the other six green. Cause 5 below.
- **52197660413** (`3a346386`, repair of cause 5): **red** in `backend-integration-1` (5:56), the other six green, `backend-integration-3` with the repaired test in 8:38. Cause 6 below.
- **After the repair of cause 6** comes one more run, on the commit that adds this line. It is the newest run of the branch; its result is not written here, because a new commit would start the next one.
- **52193378994:** 697 + 820 + 644 = 2,161 integration tests, the same number in three jobs (two skipped, as before). The longest job is `e2e-1` with 11:09; the times of the same job differ by up to three minutes between runs.
- **The integration tests run in three jobs now:** `it-part-1.txt` (billing, complaints), `it-part-3.txt` (expenses, notices, notifications, reports), and the second job takes everything else, also the tests that batch 4 adds. **The names of the checks for B-088 are now:** `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `frontend`, `e2e-1`, `e2e-2`.

**Red on the way, and why** (1 to 4: run 52188298449; 5 and 6 come from older tests, on commits that change no product code)
1. `NotificationSecurityTesterIT`: a real fault of mine, deviation 3. Repaired in the code.
2. Browser test of the bulk reminder with a double click: a real fault for the user, deviation 7. Repaired in the code, with a component test.
3. `ImportExportTesterIT` (two tests) and `MoneySecurityTesterIT`: they ask for more than 20 import previews, or 6 reminder previews, for one person in a few seconds. **No figure was raised.** These are attack tests, not the normal work of a society; the requests are divided between committee members now, every assertion is the same. **To review:** whether 20 import previews in 10 minutes are enough is part of D-30.
4. Three browser tests: the clean-up of the test people did not know the new rows in `action_attempt`, and what was left over disturbed the next two. All 22 clean-ups delete them now.
5. `LoginCodeSendIT`, "Address already in use" (run 52194952748, on a commit with documents only; the test is from F-025): the fake mail server of the tests closed its port and opened the same one again at once, while its own thread still held it. Shown apart from HSP on Linux under load: 944 of 3,000 times without waiting for that thread, 0 of 3,000 with it. `FakeSmtpServer.stop()` waits for the thread now. Test code only.
6. `OneTimeTimingIT.issueWithNotifications` (run 52197660413, F-006 AC-7.7 "at most 20 % longer with notifications"): 21.4 %, measured once: 426 ms of 2,414 ms. The same kind of work was measured three more times in the same run (two other classes) with 6.3, 7.7 and 10.4 %, and in this test with 7.3 to 10.3 % in the four runs before. One pause of the machine is as long as the whole measured step. Why it paused is not known. The step is measured three times now and the middle one counts; **the limit of 20 % is the same**. `NotificationTimingIT` and `NotificationTimingTesterIT` still measure once.

**Older tests changed, with the reason**
- `OneTimeTimingIT`, `FakeSmtpServer`: causes 5 and 6 above.
- `UploadTriesIT`: its 60 pictures are refused for their number of scans now, because after 5 at the time limit the new rule answers. Same assertions.
- `BulkDuesReminderIT`, `MoneyTypesTesterIT`: a press during another send may be 409 (AC-B004.3); in the second one it is pressed again and all totals must be the same as before.
- `HeavyListRequestIT`: 200 KB of nothing is 413 now at five addresses, so as much as fits into 64 KB is sent there too.
- Four tests: the code `REQUEST_TOO_LARGE`. `describeError.test.ts`: the text of a limit without a text of its own.
- `ExportGateSecurityIT.knownGap_sec3_…` turned round. Nothing deleted, disabled or loosened.

**Local** (a copy outside the project folder): all 1,673 unit tests and build rules before the first push, the affected classes before each push, 1,095 shared tests, lint and types. `pnpm format:check` names one file, in the untracked folder of another matter. The full run is CI, as the task says.

## 9. Known limitations
- The text says "wait a minute", also when an import limit lasts up to an hour. The text is the one of the requirements; the exact time is in `Retry-After`.
- `reads` writes one row for each request and keeps it for 48 hours: at most 172,800 rows a day for one person who never stops.
- One reminder for one flat still waits for a running bulk send, as before.
- The export places and the turns of the uploads count for one server.
- Not on a real phone.

**Self-check list:** 1 viewers: resident, treasurer and no login get 403 or 401 and use no place; a refusal names no other person. 2 watch-out items: sections 2, 3, 6. 3 deviations: section 7, none widens a permission. 4 inputs: sizes at the border, a wrong content type, a body without a length. 5 screens: only messages are new; the dialog has a component test in English, **no pictures at 390 and 1280 px in three languages were taken**. 6 nothing weakened: section 8. 7 clean push: section 8.

---

# Batch 4: Server and proxy (B-004 part 2, B-030, B-073)
**Date:** 2026-12-28 · **Round:** 1 · Design sections 0, 5.3, 8.2, 9, 10; ADR-019

**Not run, by nobody, and never to be reported as passed: a real server, a real domain and a certificate of a public authority; a warning in a real mailbox.**

## 1. Task checklist
- [x] T-4.1 command `migrate`, start that only compares, rules of the start check, V36, script for the owner role
- [x] T-4.2 `infra/server/`, stand-alone web build, exactly one trusted proxy, images in `ci-images.sh`, README "Server"
- [x] T-4.3 the real address of the caller; the limits for each network address behind the proxy
- [x] T-4.4 short error lines of the database
- [x] T-4.5 `OperatorWarnings`, the three causes, class `OPERATOR`
- [x] T-4.6 CI job `server`; "not run" here, in the README, in `smoke.sh` and in the workflow

## 2. What was tried behind the proxy
The real `infra/server/Caddyfile` in a container, with a certificate of its own local authority.

| What | Where |
|---|---|
| Codes: 60 seconds apart, 3 an hour and 5 a day for one number and one address, 5 an hour and 10 a day for one number, 30 an hour for one address (F-025 AC-12.1, 12.2) | `ProxyLimitsIT`, the whole application behind the proxy |
| Wrong codes: 20 an hour and 60 a day for one address, also with the right code afterwards (AC-12.6) | the same |
| An invented address in seven headers at once, a new one for each request: the count goes on for the real address | the same, through the proxy **and** straight to the port |
| Six ways to claim an address, one of them asks the proxy to drop its own header | `ProxyIT` |
| A second caller with another real address has a count of his own | `ProxyLimitsIT` (a container), `smoke.sh` |
| Size at the border and one byte more, for all kinds; a body without its length; HTTP/1.1 and HTTP/2 | `ProxyIT`, `smoke.sh` |
| An answer after 4 s passes and one after 8 s is cut when the limit is 6 s; the default is 150 s | `ProxyIT`, `ProxyDefinitionTest` |
| Set-up, a code by mail, a login with the `Secure` cookie, the web page with the address of the API in its policy | `smoke.sh` |
| Google Chrome: login, first set-up of the profile, five lists and the profile, renewal of the session, a body that is too large (the page can read `REQUEST_TOO_LARGE`), a form with a file of 4 MB and a DELETE without a body pass the proxy (both without a login, so 401 from the API) | by hand, once, with the running definition |

In the tests of the limits the older counts of an hour or a day were put into the table; the last allowed and the first refused request went through the proxy.

**Not tried behind the proxy:** the browser test suites, the mobile app, a stored upload, an export that really takes 120 seconds, many callers at once, IPv6, a second server behind one proxy.

## 3. Files
- **Server:** `infra/server/` (`compose.yaml`, `Caddyfile`, `backend.Dockerfile`, `web.Dockerfile`, `.env.example`, `postgres/05-hsp-owner-role.sh`, `smoke.sh`, `compose.smoke.yaml`, `.env.smoke` with invented values)
- **Backend:** `common.tenancy` (`DatabaseStart`, `StartRefusedException`, `StartRefusedAnalyzer`, `DatabaseSocietyBinder`, `RowLevelSecurityConfig`), `setup.MigrateCommand`, `HspApplication`, `StartupSettingsGuard`, `common.ops` (new), `notification.email.SmtpOperatorMail`, `MailClass`, `MailBudget`, `ComplaintClockJob`, `AuthCleanupJob`, settings files, `V36__server_start.sql`
- **Web:** `next.config.ts` (only with `HSP_WEB_STANDALONE=1`). **Mobile, shared:** nothing. No screen and no address of the API changed
- **CI:** job `server`; `caddy`, `temurin` and `node` in `ci-images.sh`
- **Tests:** `MigrationStepIT`, `ProxyIT`, `ProxyLimitsIT`, `ProxyDefinitionTest`, `DatabaseLogIT`, `OperatorWarningsIT`, `OperatorMailIT`, `MemoryWatchTest`, `StartupSettingsGuardTest` (new cases); helpers `TestProxy`, `TestDatabase.newServerContainer()`

## 4. Reuse
- Reused: `StartupSettingsGuard`, `DatabaseRoleCheck`, `10-hsp-app-role.sh`, `hsp.web` as the source of the sizes, `MailBudget`, `SmtpMail`, `EmailComposer`, `ComplaintClockJob`, `ci-images.sh`, `maven-download.sh`, `TestDatabase`, `OwnerJdbc`, `MailpitSupport`.
- New (registry updated: yes): `OperatorWarnings`, `MemoryWatch`, `DatabaseStart`, `MigrateCommand`, the server definition, `TestProxy`.
- `SetupCommand` was not extended: it needs the whole application, and that needs the database to be at its version already.

## 5. Criteria
| ID | Status | Evidence |
|---|---|---|
| AC-B004.12 | ✅ | `smoke.sh`: only the proxy has ports outside; `ProxyDefinitionTest`: no other service may get one |
| AC-B004.13 | ✅ | `ProxyIT`: HSTS exactly once on every answer, also on a refusal; plain HTTP sends a page on (308) and refuses data (403), and nothing reaches HSP. `smoke.sh` the same with the real web app. Public certificate: not run |
| AC-B004.14 | ✅ | `ProxyLimitsIT`, `ProxyIT`, `smoke.sh` (section 2); `StartupSettingsGuardTest`: only one address may be trusted |
| AC-B004.15 | ✅ | `ProxyDefinitionTest`: 150 s is more than the 120 s of an export and the 10 s it may wait for its place; `ProxyIT`: the limit works as set. An export of 120 s itself was not made |
| AC-B004.16 | ✅ | `smoke.sh`, read from the running container: 1,712 MB for a heap of 512 MB, no swap, `-Xmx`, `MALLOC_ARENA_MAX=2`; the process is killed and the server is healthy again by itself |
| AC-B004.17 | ✅ | `DatabaseLogIT`: a second person with the same number; the log has the error without the number. The same with the default setting of PostgreSQL shows the number, so the test would see it |
| AC-B004.18 | ✅ | `ProxyIT`: nothing reaches the server behind; `ProxyLimitsIT`: no line of the application. A file between 5 MB and 5 MB + 256 KB is refused by HSP as before (the proxy sees the whole form, not the file) |
| AC-B004.19 | ✅ | `smoke.sh`: project `hsp-servertest`, ports 18080 and 18443, and nothing is left; README "Server" |
| AC-B004.20 | ✅ | "Not run" here, in the README (twice), in the workflow and in the last line of `smoke.sh` |
| AC-B030.1 | ✅ | `MigrationStepIT`, `smoke.sh`: the owner is no superuser and owns every table; in staging and production the step refuses a superuser |
| AC-B030.2 | ✅ | `MigrationStepIT`: empty, at V33, at V36 with a newer version, a newer database, a changed migration: refused in one line, and columns, rights, functions, history and rows are the same as before |
| AC-B030.3 | ✅ | `smoke.sh`: not in the settings of the container and not in the environment of the process; the start check refuses it in staging and production |
| AC-B030.4 | ✅ | `MigrationStepIT`: both databases, with an owner without superuser rights, and the application works on them. Local start as before: every other integration test and the browser tests (profile `local`) |
| AC-B073.1 | ✅ | `OperatorWarningsIT`: nothing after 11 runs, a warning after 12, ids only; two servers count a run once |
| AC-B073.2, .3 | ✅ | `MemoryWatchTest` (samples and the files of the container). The warning of a real server under load was not produced |
| AC-B073.4 | ✅ | `OperatorWarningsIT`: line and mail without title, name, society name, number and error text; `OperatorMailIT`: the mail as it arrives |
| AC-B073.5 | ✅ | `OperatorWarningsIT`: the second after 24 hours, "ended" once. **Default D-19 applied, product owner to review** |
| AC-B073.6 | ✅ | `OperatorWarningsIT`: without an address only the line; `OperatorMailIT`: 20 places of its own, no row in another class, a login code still gets its place |

## 6. Deviations from the design, and what it did not say
1. **`HSP_DB_BINDING_KEY` (new, required on a server).** The design took the owner away from the running application, but the application read the binding key of ADR-012 as the owner. ADR-012 D-11 names the answer: the operator gives the key to the step and to the application. ADR-012 and ADR-019 have a dated note. **Please review: architect, security tester.**
2. **A database before V36 is refused as "older than V36"**, without its number: the application may not read the history there. From V36 on both numbers are named.
3. **A body without its length gets 411 from the proxy.** Otherwise HSP would have got a part of it before the limit was reached.
4. **Stand-alone web build only with `HSP_WEB_STANDALONE=1`**, so `next start` and the browser tests stay as they were.
5. **The memory is counted without the files that Linux only keeps** (`inactive_file`), as in the load tests of the README; with them there would be false warnings.
6. **The line in the log follows the same rule as the mail**: once in 24 hours for one cause, also without an address. The error of the complaint itself still stands in the log for every run.
7. **`MigrationStepIT` names V9001 as the newest version**: the test application has two test-only migrations after V36.
8. **`internal-proxies` is exactly one address**, stricter than "not a wide range", in every profile.

## 7. Results
| CI run | Commit | backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | server | Result |
|---|---|---|---|---|---|---|---|---|---|---|
| 52199347883, before | `5b4f92cd` | 3:28 | 8:07 | 5:23 | 8:27 | 5:01 | 7:59 | 9:24 | | green |
| 52208409110 | `fc96fa44` | 3:21 | 8:56 | **7:43, red** | 8:20 | 4:35 | 7:36 | 9:26 | 2:32 | red (causes 6 to 8) |
| **52211074996** | `6572a2af` | 3:33 | 10:11 | 5:44 | 9:59 | 4:07 | 9:18 | 8:08 | 3:07 | **green** |

- **No job is above 13 minutes**; the longest took 10:11. The job `server` was green in both runs (T-4.6).
- **52211074996:** 1,701 unit tests; 703 + 855 + 647 = 2,205 integration tests, the 2,161 of batch 3 and the 44 new ones (two skipped, the same as before: `PeopleTesterIT`, `BillingAutoRunJobIT`); every integration class ran, none twice; 71 + 64 = 135 browser tests.

- **The names of the checks for B-088 are now:** `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `frontend`, `e2e-1`, `e2e-2`, `server`.
- **Local** (a copy outside the project folder): all 1,701 unit tests and build rules, green; 22 affected integration classes with 174 tests, green; the eight classes of the causes 6 to 8 in the opposite order, green; `smoke.sh` green twice on Windows (36 checks), and `pnpm lint` green. The full run is CI, as the task says.
- Use of memory of the definition at rest: API 504 MB of 1,712, web app 63 of 512, proxy 19 of 256 (one look, no load).

**Red on the way, and why** (1 to 5 local, before the first push; 6 to 8 in CI 52208409110, job `backend-integration-2`: 6 tests of 855)
1. `smoke.sh`, "Address already in use": Docker gave the fixed address of the proxy to another container that started earlier. **A real fault of the definition**: the other containers get their addresses from a range of their own now.
2. `smoke.sh`, the certificate of the test: Docker on Windows does not know the folder `/tmp` of Git Bash. The work folder lies next to the script now.
3. `MigrationStepIT`: the application of the tests needs the test-only tables, and a person needs a membership (V34); the test was wrong, not the code.
4. `ProxyLimitsIT`: expected the code `RATE_LIMITED` for too many wrong codes; the application says `TOO_MANY_WRONG_CODES`, as before.
5. `StartupSettingsGuardTest`: two of its cases relied on an owner in the settings of a server; they set it themselves now.
6. **CI: `SameAnswerIT`, `ErrorHandlingIT`, `RequestIdIT` (one test each).** They read the log, and `MigrationStepIT` had started an application with the profile `prod`, which switches the whole JVM to JSON lines. It keeps the plain lines now, as `ProductionLikeConfig` always did.
7. **CI: `JvmTimeZoneIT` (2 tests).** `DatabaseLogIT` left a connection pool to a database it had stopped, and that test waits for every known pool. It uses plain connections now.
8. **CI: `ProxyLimitsIT`, straight to the port.** The test called this computer by the address of a Docker bridge, and Docker on Linux rewrites the caller's address of such a call (seen again with a small program on Linux). The test takes only an address now that a server sees unchanged. No expectation was changed.

6 to 8 were faults of my new tests, not of HSP. I had not seen them locally because Windows runs the classes in another order and Docker Desktop has another network. The eight classes were run again in the opposite order (section "Local").

**Older tests changed, with the reason.** `StartupSettingsGuardTest.ownerVariablesAreRequiredOutsideLocalAndTest` is turned round: a server must **not** have the owner's password; whoever migrates still needs it. `ProductionLikeConfig` has no owner and has a binding key; the test databases still migrate at the start. Lists for V36 (`HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`). Nothing deleted, disabled or loosened.

## 8. Known limitations
- **The page "System status" says "Not reachable" behind the proxy** (seen in Chrome), in the web app and by its code in the mobile app too: it asks `/actuator/health`, and the design does not forward `/actuator`. I kept the rule of the design, because it is a decision about security. **Question to the architect:** forward exactly `/actuator/health` (it shows only "UP" outside local, test and dev), or give the page another source, or take the link away?
- A new Flyway version, a changed `compose.yaml` or `Caddyfile` needs a new `smoke.sh`; CI does it.
- The step and the application have the binding key in their environment. Whoever can read the environment of the application can bind any society, as with the memory of the application before.
- The proxy writes no list of requests. README "Server" says how to switch one on for a short time.
- If the server is down, nobody is warned; the operator has to watch from outside too.
- A memory that rises with the working day for 12 hours by 60 MB can give a warning; the figures are D-29. **Default applied, product owner to review.**
- `smoke.sh` uses the profile `dev`; a strict start was tried with settings only (`StartupSettingsGuardTest`, the tests with the profile `prod`) and never as a whole server.

**Self-check list:** 1 viewers: no screen and no right changed; a warning goes to the operator only and names ids. 2 watch-out items: address (section 2), refused start (AC-B030.2), owner password (AC-B030.3), warnings (AC-B073.4, .6), export (AC-B004.15), local development (AC-B030.4). 3 deviations: section 6; number 1 needs a review for security. 4 inputs: sizes at the border, seven invented headers, wrong settings, an operator address with a line break. 5 screens: none changed, so no pictures. 6 nothing weakened: section 7. 7 clean push: section 7.

# Gate G-1, rework 1: SEC-G1-1
**Date:** 2026-12-28 · **Finding:** `05-security-report.md`, part "Gate G-1" · **Commit of repair and tests:** `ea9f5ee9` · **Changed:** the server definition, its settings and tests. **No product code, no migration, no contract, no screen**

## 1. Task checklist
- [x] Reproduced on my own copy of the definition, cause confirmed
- [x] Repaired in `infra/server` (`Caddyfile`, `compose.yaml`)
- [x] Sibling cases looked at (section 4)
- [x] Behavioural tests in CI, red without the repair and green with it
- [x] README, registry, ADR-019 (amendment, **for the architect to ratify**), backlog rows B-101 to B-107

## 2. Cause
**Confirmed with a list of the threads:** all 200 request threads of the API waited for a body that had not arrived. The proxy passed a request on at once and had no useful limit for a slow body, and the limits of HSP count only requests that are complete.

## 3. Repair
The rule: nobody keeps a request thread of the API waiting without a bound. Reasons and rejected ways: ADR-019, amendment "gate G-1 rework 1".
1. **An ordinary body waits at the proxy** and goes to the API when all of it is there.
2. **The login comes first** for a file, a body above 8 KB and a stored file to download. Without a login the 401 of the API comes back before anything large is taken.
3. **Uploads and downloads have 40 places each.** One more waits up to 10 seconds, then 503.
4. **Limits of time and pace** for bodies and for answers that nobody takes; headers at most 16 KB (the default was 1 MB); the proxy has 512 MB instead of 256.

| Measured on my copy of the definition | Before | After |
|---|---|---|
| Another caller's request under the condition | no answer within 8 s, for as long as it lasted | 401 in 0.01 to 0.07 s |
| How long a body that does not come is held | no end seen in 40 s | cut after 15 s |
| The same with a login, by files | not measured on the definition; the test is red with a time-out | others 0.02 to 0.05 s |
| Many downloads at once that nobody reads | **the API ran out of heap and was started again** | API 823 MB of 1,712, no restart, others 0.02 to 0.05 s |
| Many waiting requests at the proxy | the proxy was started again | the same number and a quarter more: no restart, others below 0.05 s |
| A permitted file of 5.1 MB at 14 KB/s | not measured | 201 after 356 s, over HTTP/1.1 and HTTP/2 |

**An error of mine on the way:** with a pace also for the answer, the API stored the slow file and the proxy cut the 201. Seen in the first run at 14 KB/s, repaired before the commit, held by `ProxyIT.onlyABodyThatDoesNotComeIsCut`.

## 4. Sibling cases
| Case | Covered | Evidence |
|---|---|---|
| Slow or missing body, with its length, HTTP/1.1 | yes | `ProxyIT`, `ProxyLimitsIT`, `smoke.sh` |
| The same, HTTP/2 | yes | tried by hand on the definition; no test of its own in CI |
| Body without its length | yes | 411 as before; without a type at most 8 KB, waits at the proxy (tried by hand) |
| A request that asks the proxy not to hold it | yes, refused | `ProxyIT.nobodyCanAskTheProxyNotToWait` |
| Many small slow requests | yes, up to the memory of the proxy | tried by hand |
| Slow uploads and the four large addresses | yes: 401 without a login, 40 places with one | `ProxyIT`, `ProxyLimitsIT` |
| Slow reading of a stored file | yes, 40 places | tried by hand; `ProxyLimitsIT.theProxyKnowsEveryDownload` keeps the list complete |
| Slow reading of an export or a list | partly | read, not tried: 30 exports an hour for one person, a pause of a minute ends it, lists come in pages |
| Slow headers | yes, as before | cut after 10 s (tried by hand) |
| The web app behind the proxy | yes | Node.js has no thread for each request; same limits of time (tried by hand with ordinary slow bodies) |
| Several addresses | same as one: everything is counted over all callers | tried from one address only |

**Still works:** the sizes, 411 and 413 (`ProxyIT`, `smoke.sh`), the export time (`ProxyIT`, `ProxyDefinitionTest`), the true address of the caller (`ProxyLimitsIT`). Local development does not use these files.

## 5. What stays possible
- **One person who is logged in can hold all places for files.** Then nobody else moves a file while it lasts; everything else works. B-107, for the security tester to rate.
- **Very many connections or addresses can fill the proxy itself,** as before, with a higher bar. Caddy has no limit for each address without a plugin. The README names the firewall of the server; not tried.
- An honest rush of more than 40 slow downloads at once: the next ones wait 10 s, then get 503. Before, such a rush could end the API.

## 6. Tests
- **New:** `ProxyIT` 12 cases, `ProxyLimitsIT` 3, `ProxyDefinitionTest` 1, `smoke.sh` 3 checks. The main one is `ProxyLimitsIT.slowCallersWithoutALoginDoNotStopTheApi`: the whole application behind the real `Caddyfile`, two other callers are answered, and a permitted slow file gets its 201 meanwhile.
- **Red without the repair:** the same 44 integration cases with the old `Caddyfile`: the 15 new ones fail, the 29 older ones pass. **Green with it:** 44 of 44.
- **Changed older test:** `ProxyDefinitionTest` reads the large addresses from their new place (they now name their methods). Nothing deleted, disabled or loosened. The server behind the proxy in `ProxyIT` answers the question for the login itself.
- **The test held back by the security tester is not brought in.** It read one setting of the `Caddyfile`; the tests above check the behaviour.
- `smoke.sh` ran in CI only, not on my computer.

**Results.** CI 52239053802 (`ea9f5ee9`), the full run, green in all eight jobs:

| backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | server |
|---|---|---|---|---|---|---|---|
| 3:13 | 12:55 | 9:11 | 8:57 | 3:47 | 9:20 | 9:32 | 2:40 |

- 1,702 unit tests (1,701 before) and 703 + 879 + 647 = 2,229 integration tests (2,214 before, 2 skipped as before): the 16 new ones and nothing less.
- `backend-integration-1` is close to the 13 minutes of the design, with the same 703 tests as before (10:07 in the run before): probably a slower runner. `ProxyIT` takes 65 s instead of 12, because it waits for the real limits of time.
- Local: `ProxyDefinitionTest`, `ProxyIT` and `ProxyLimitsIT` in a copy outside the project folder, green, and the two integration classes red with the old `Caddyfile`.

## 7. Deviations
1. The design says the proxy counts nothing: now it counts the places for files. ADR-019, amendment.
2. A body above 8 KB to an address without a login gets 401 at the proxy. No such address needs more than a few hundred bytes.
3. A caller who is not logged in and wants a file costs one short request (`GET /api/v1/me`); a caller who is logged in one more for each file.

**For the operator:** Docker does not notice a changed `Caddyfile`. README "A new version" names the command that starts the proxy again.

**Self-check list:** 1 viewers: no right and no screen changed. 2 watch-out items: section 4. 3 deviations: section 7, none touches the permission table. 4 inputs: sizes at the border, no length, no type. 5 screens: none. 6 nothing weakened: section 6. 7 clean push: above.

---
# Batch 5: Nobody can be kept out (B-090, B-095, B-089)
**Date:** 2026-12-28 · **Round:** 1 · Design sections 5.4, 5.9, 9, 13.7; ADR-006 "Amended 2026-12-28"

**Defaults D-5, D-15, D-16, D-17 and D-25 applied, product owner to review.** He was asked and has not answered; none is approved.

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

## 1. Task checklist
- [x] T-5.1 B-090: a device keeps a mark for each of its last 5 people, web and phone
- [x] T-5.2 B-095: 2 of the 10 login mails an hour of a mailbox are kept for known requests (V37, column `known`)
- [x] T-5.3 B-089: `operator_pass` (V37), command `free-number`, record `NUMBER_FREED`, clean-up
- [x] T-5.4 B-089: nothing is told
- [x] T-5.5 B-089: README, fourth case; no address in the contract and no button

## 2. How it works
A code request is **known** when a mark of the device belongs to the number, or when the operator opened the number for the network address of the request. Both are always looked up. A known request may use the reserve of the number (3 in 24 hours, over devices and passes together) and the 2 kept mail places. No figure of F-025 AC-12.1 to 12.6 changed.

## 3. Files
- **Backend, new:** `auth.service.OperatorPasses`, `auth.service.NetworkAddress`, `auth.store.OperatorPassStore`, `V37__known_requests.sql`
- **Backend, changed:** `KnownDevices`, `KnownDeviceStore`, `DeviceCookie`, `LoginCodeService`, `AuthController`, `OtpRequest`, `LoginRequest`, `TokenResponse`, `LoginCodePlaces`, `MailBudget`, `MailBudgetStore`, `NotificationEmailProperties`, `StartupSettingsGuard`, `HmacHasher` (`networkHash`), `AuthCleanupJob`, `AuditAction`, `SetupCommand`, `HspApplication`, `application.yml`
- **Operator:** `scripts/setup-command.mjs`, `package.json` (`setup:free-number`), README
- **Shared, mobile:** `openapi.json`, `schema.d.ts`, `api/auth.ts`, `hooks/auth.ts`, `session.ts`, `secureTokenStore.ts`. **Web:** no product code (the browser sends the cookie by itself). No screen changed
- **Tests, new:** `KeptOutIT`, `MailLoginPlacesIT`, `KnownDevicesTest`, `NetworkAddressTest`, `operatorOnly.test.ts`. **Extended:** `KnownDeviceIT`, `KnownDeviceForgottenIT`, `LoginEmailTesterIT`, `SameAnswerIT`, `AnswerTimeIT`, `MailAddressLimitIT`, `MailBudgetIT`, `OperatorCommandIT`, `secureTokenStore.test.ts`, `auth.test.tsx`, `PersonScreen.test.tsx` (web and mobile)

## 4. Reuse
- Reused: `KnownDevices` with its table, `LoginCodeService.turn` and the reserve, `MailBudget`, `HmacHasher`, `SetupCommand` and `CommandRunner`, `AuthCleanupJob`, `AccessDirectory.findForLogin`, `AuditLog`, `AdvisoryLock`, `MutableClock`, `OwnerJdbc`.
- New (registry updated: yes): `OperatorPasses`, `NetworkAddress`, `HmacHasher.networkHash`, table `operator_pass`. A pass is not a row of `known_device`: it belongs to an address and not to a mark, and it ends after 30 minutes.

## 5. Criteria: 14 of 14 met
| ID | Status | Evidence |
|---|---|---|
| AC-B090.1 | ✅ | `LoginEmailTesterIT.bug1_onASharedBrowserEveryPersonKeepsTheReserve`: red on the old code, green now |
| AC-B090.2 | ✅ | `KnownDeviceIT.aDeviceKeepsAMarkForEachOfItsLastFivePeople` (web and phone): the sixth pushes out the one who logged in longest ago. **Default D-15 applied, product owner to review** |
| AC-B090.3 | ✅ | The same test for both clients; `theCookieIsProtectedAndOnlyHashesAreStored` (`HttpOnly`); `secureTokenStore.test.ts` (protected storage; tried with its stand-in, not on a phone); `theMarkIsNoLogin` |
| AC-B090.4 | ✅ | `KnownDeviceIT.aMarkEndsForOnePersonAndTheOthersStay`, `aDeviceIsKnownFor90DaysAfterItsLastLogin`; `KnownDeviceForgottenIT` (number, address, deactivated). The known gap is turned round |
| AC-B095.1 | ✅ | `MailLoginPlacesIT.aKnownDeviceGetsItsCodeWhenOthersUsedUpTheMailbox` |
| AC-B095.2 | ✅ | `atMostTenInAllAndAtMostEightNotKnown`, `twoServersKeepTheTwoPlacesTogether`. **Default D-16 applied, product owner to review** |
| AC-B095.3 | ✅ | The same tests: never more than 8 for requests that are not known. How "a kept place" is read: section 7, point 4 |
| AC-B089.1 | ✅ | `KeptOutIT.aKnownDeviceLogsInHoweverLongTheStrangerGoesOn`: 27 hours of the test clock, a new address for every request |
| AC-B089.2 | ✅ | `KeptOutIT.afterTheCommandHeLogsInFromTheNamedAddressWhileTheStrangerGoesOn` |
| AC-B089.3 | ✅ | `OperatorCommandIT.theOperatorOpensANumberForOneNetworkAddress`: the real command as its own process; masked output; the record has the actor `operator`, the person, and no detail |
| AC-B089.4 | ✅ | `OperatorCommandIT.freeNumberRefusesWhatItCannotDoAndChangesNothing`; `GuardRails`: only `SetupCommand` may open a number; `operatorOnly.test.ts`: nothing in the contract |
| AC-B089.5 | ✅ | README, "The only Society Admin cannot log in", the fourth case. **Defaults D-17 and D-25 applied, product owner to review** |
| AC-B089.6 | ✅ | Section 6. **One narrow case existed before and is open for the architect: section 8, point 1** |
| AC-B089.7 | ✅ | `PersonScreen.test.tsx`, web and mobile: the complete list of the buttons of a Society Admin. **Default D-5 applied, product owner to review** |

## 6. How it was shown that nothing is told (AC-B089.6)
- **The answer:** `SameAnswerIT.theAnswerAndTheStatementsDoNotDependOnNumberMarkOrPass`. Registered and unknown number; no mark, one foreign mark, five foreign marks, a damaged text, a pass for another address; before the limits and with the limits used up. Status, headers and body are equal; the seconds to wait may differ by 5, because the requests come one after the other.
- **The work:** the same test compares the SQL statements of the request, text by text and in their order. Both look-ups are always there, the one for marks always with 5 hashes. The own mark and the own pass run the same statements too.
- **While a pass is open and after it was used:** `aStrangerDoesNotNoticeThatANumberWasOpened`: a stranger from another address reads the same refusal with the same time.
- **The time:** `AnswerTimeIT.marksAndAnOpenPassDoNotChangeTheTime`, 11 ways, 100 requests each. One local run: medians of the accepted ones 11.3 to 12.7 ms, of the refused ones 10.8 to 11.7 ms. The test allows 20 ms or 10 %.
- **What can be seen:** somebody on the same connection as the person sees that requests for this number work again (named in ADR-006).

## 7. Deviations from the design, and what it did not say
1. **`free-number` reads `HSP_SETUP_MOBILE` and `HSP_SETUP_NETWORK_ADDRESS`,** not `--mobile --address`, like the other commands: arguments are in the list of processes.
2. **One address at a time for a number:** the command given again replaces the pass. It refuses a person who may not log in or has no e-mail address, because a code could not help. The 30 minutes are a constant, not a setting.
3. **A mark that has ended leaves the text at the next login,** so it does not take one of the 5 places. The phone sends its text with the login too (`deviceMark` in `LoginRequest`).
4. **"A request that is not known never gets the 9th or 10th place" is built as the design's formula:** at most 10 in all and at most 8 not known, in any order. When known devices already used 2, a request that is not known can be the ninth or tenth of the hour; it never takes a place that is still kept. **Please confirm: architect, tester.**
5. `ADR-006`, `ADR-007` and `ADR-012` have dated notes, for the review at gate G-2.

## 8. Known limitations and open questions
1. **Question to the architect (existed before this batch, same rule for a known device since F-025):** the 60 seconds between two codes of a number (AC-12.1) also count codes from the reserve. For at most one minute after such a code, and only when a general place of the number comes free in that minute, the answer to somebody else can differ. Seen once with a throw-away test; not repaired, because every way changes a figure or a rule of F-025 (AC-12.1 against AC-12.5). For gate G-2.
2. The network address must be the public IPv4 address of the person. Many homes can share one address of their provider; then the pass holds for all of them for 30 minutes, for this one number. Codes go to the registered mailbox only.
3. The server definition is IPv4 only; IPv6 counts as its /64 network and is tested without the proxy.
4. `free-number` was not run inside the server definition (`docker compose run`). It was run as its own process against the database of the tests. The README names the command for a server.

## 9. Results
**CI 52278020249** (`1cb858f3`, all the code of the batch), the full run, green in all eight jobs:

| backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | server |
|---|---|---|---|---|---|---|---|
| 3:17 | 10:07 | 9:01 | 9:48 | 4:24 | 9:14 | 9:00 | 2:55 |

- **No job is above 13 minutes.** 1,758 unit tests (1,702 before); 703 + 894 + 650 = 2,247 integration tests (2,229 before; 2 skipped, as before); 71 + 64 = 135 browser tests; mobile 458.
- `AnswerTimeIT` in CI: medians 2.2 to 3.1 ms for all 11 ways.
- **Local** (a copy outside the project folder): all 1,758 unit tests; the affected integration classes, once in the opposite order too; shared 1,098, web 721, `pnpm lint`, `pnpm typecheck` and `pnpm format:check` green. Mobile: 457 of 458 in the full run, see cause 3. The integration tests as a whole and the browser tests ran in CI only.
- **Red without the protection** (tried and put back): the second look-up only when the first finds nothing → `SameAnswerIT`; no kept places → all 3 tests of `MailLoginPlacesIT`; a pass that holds for every address → `KeptOutIT` (2) and `SameAnswerIT` (2).

**Red on the way, and why** (all local)
1. `OperatorCommandIT`: my test expected an empty detail `{}` in the record; HSP stores no detail at all. The test was wrong.
2. `SameAnswerIT`, the older test, in the opposite order: my new tests left code requests in the queue of the application, and the older test counted them. Mine let them through and wait for them now. No expectation was changed.
3. **Mobile `navigation.test.tsx`: one test reached its limit of 15 s,** in the full run and once alone. The code of this batch is not the cause: on this computer the file took 92, 23 and 78 s with it and 26 s with the code from before, so the time swings with the computer; why, I did not find out. The limit is not raised. At its normal limit the file passed afterwards (18 of 18), and in CI.

**Older tests changed, with the reason.** Nothing deleted, disabled or loosened.
- `LoginEmailTesterIT.knownGap_bug1_…` is turned round and lost `knownGap_`.
- `MailAddressLimitIT` (two tests) expects 8 instead of 10 for devices that are not known: 2 of the 10 are kept now (AC-B095.2). That the total stays 10 is tested in `MailLoginPlacesIT`.
- Lists for V37: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`.

**Self-check list:** 1 viewers: no screen and no right changed; a Society Admin has no such button. 2 watch-out items: nothing told (section 6), figures (`KnownDeviceIT`, `MailLoginPlacesIT`), marks (`KnownDevicesTest`, `KnownDeviceIT`), the command (`OperatorCommandIT`), V37 (`MigrationStepIT`, owner without superuser rights). 3 deviations: section 7; none touches the permission table. 4 inputs: damaged and too long mark texts, names, ranges and special addresses (`NetworkAddressTest`). 5 screens: none changed. 6 nothing weakened: above. 7 clean push: section 9.

---
# Batch 6: Messages about an address (B-091, B-092, B-097, B-096, B-094, B-098)
**Date:** 2026-12-28 · **Round:** 1 · Design sections 5.5, 5.9, 9, 13.7; ADR-006 and ADR-016 "Amended 2026-12-28"

**Defaults D-7, D-11, D-18, D-21, D-26, D-27, D-28 and D-33 applied, product owner to review.** He was asked and has not answered; none is approved.

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.**

## 1. Task checklist
- [x] T-6.1 B-091: the message to a former address is held and goes out the next day; the code of a change takes its mail place in the request; a share for each society (V38)
- [x] T-6.2 B-092: 15 minutes to name the new address, then the code has its own 15
- [x] T-6.3 B-097: texts without a name, in three languages
- [x] T-6.4 B-096: a committee role of the last 7 days counts; a role given within 7 days tells of the changes before it
- [x] T-6.5 B-094: refused tries of a Society Admin count and are recorded
- [x] T-6.6 B-098: the count, the list behind it and the state of a person use one rule

## 2. How it works
- **Places a day:** 1,000 login codes, 160 account mails, **40 messages to a former address** (new class `CHANGED`), 2,000 others. A society has at least 20 account mails and 5 messages to a former address.
- **No place for the message to the former address:** the Delivery waits with the reason "Waiting for the next day", its address goes to `held_mail`, and the worker sends it at 00:05 in India. After 3 days without a place it ends as "Skipped" and the address is deleted (D-27).
- **No place for the code of a change:** 429 with the time, everything is rolled back.
- **May a mail name the person?** `MailNaming`: only at the address he has now and confirmed himself. The code for the new address never names him. The message to the new address names him only after his own change.

## 3. Files
- **Backend, new:** `V38__changed_address_mail.sql`, `notification.delivery.HeldMails`, `common.contact.MailNaming`, `common.audit.AuditTrail`, `people.event.CommitteeRoleGiven`, `notifications-p1.properties` with `_hi` and `_mr`
- **Backend, changed:** `MailBudget`, `MailClass`, `NotificationEmailProperties`, `ChannelSetup`, `StartupSettingsGuard`, `EmailSender`, `EmailLoginCodeSender`, `SmtpMailCheck`, `DeliveryWorker`, `NotificationDispatcher`, `NotificationStore`, `NotificationCleanupJob`, `NotificationProcessor`, `DefaultNotificationService`, `DefaultAddressProofs`, `AddressProofs`, `NotificationRequest`, `NotificationTypeDefinition`, `DeliveryReason`, `TemplateCatalogue`, `TemplateRenderer`, `AddressChangeMessages`, `AddressChanges`, `AccountNotificationTypes`, `LoginEmailChangeService`, `PersonLoginEmailService`, `LoginCodeMail`, `LoginCodeResolver`, `AccessDirectory`, `LoginAddresses`, `PeopleCommandService`, `ResidentAccessService`, `PeopleQueryService`, `PeopleAdminLimit`, `MemberRepository`, `EmailState`, `EmailAddress`, `ActionLimiter`, `HspException`, `AuditLog`, `AuditAction`, `SetupCommand`, `application.yml`, `messages*.properties`
- **Server:** `infra/server/compose.yaml`, `.env.example`, README
- **Shared:** `openapi.json`, `schema.d.ts` (one more value of `DeliveryReason`), the three locale files. **Web, mobile:** no product code; one sentence above the People list and one message on "Change e-mail address" have new texts
- **Tests, new:** `HeldMailIT`, `UnnamedMailIT`, `CommitteeLoginChangedIT`. **Extended:** see section 9

## 4. Reuse
- Reused: `MailBudget`, the lease of `DeliveryWorker`, `NotificationDispatcher`, `AddressProofs`, `ActionLimiter` with the hook after the roll-back, `EmailAddress`, `NotificationCleanupJob`, `BusinessTime`, `MutableClock`, `OwnerJdbc`, `RecordingSender`, `AccountTestBase`. `EmailStateIT` already tested the count, so there is no `EmailSummaryIT`; `MyLoginEmailIT` stands for `LoginEmailChangeIT`.
- New (registry updated: yes): `HeldMails` with `formerAddressMail()`, `MailBudget.takeInRequest`, `MailNaming`, `NotificationRequest.unnamed()`, `AuditTrail`, `CommitteeRoleGiven`, `HspException.recordAfterRollback`, table `held_mail`.

## 5. Criteria: 21 of 21 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B091.1 | ✅ | `HeldMailIT.theMessageGoesOutAfterMidnightInIndiaOnce`; section 6 |
| AC-B091.2 | ✅ | `AccountMailLimitSecurityTesterIT.atTheDailyLimitTheOldMailboxIsToldTheNextDay`, three ways (the known gap turned round); `whoeverThePersonIsNowHisFormerMailboxIsTold` |
| AC-B091.3 | ✅ | `AccountMailLimitSecurityTesterIT.oneSocietyCannotStopTheMessagesOfAnother`; `MailBudgetTest`, `MailBudgetIT` (shares) |
| AC-B091.4 | ✅ | `HeldMailIT.theMessageGoesOutAfterMidnightInIndiaOnce` (the text keeps the time of the change), `twoServersSendEachMessageOnce` |
| AC-B091.5 | ✅ | `AccountMailLimitSecurityTesterIT.withoutAPlaceForItsCodeAChangeDoesNotBegin`; `ChangeEmailScreen.test.tsx`, web and mobile; the inbox item in `atTheDailyLimit…` |
| AC-B092.1 | ✅ | `MyLoginEmailIT`: `newCodeValidUntil` of the server, which the screen shows, is 15 minutes after the code; the mail says "15 minutes" |
| AC-B092.2 | ✅ | `MyLoginEmailIT.aCodeThatIsStillValidIsNeverTooLate`, `LoginEmailTesterIT.theFifteenMinutesOfEachStep` |
| AC-B092.3 | ✅ | Dated note at F-025 AC-8.7 (architect); `anOldProofCountsOnlyForItsOwnChange`. **Default D-26 applied, product owner to review** |
| AC-B097.1 | ✅ | `UnnamedMailIT.theOwnChange`, `theChangeByAnAdmin`; `LoginCodeMailpitIT`, `AddressChangedMailpitIT` with the real sender |
| AC-B097.2 | ✅ | The same tests with a confirmed address; after the first login the next mail names the person again |
| AC-B097.3 | ✅ | `UnnamedMailIT.aNameLikeAWebAddressIsSavedAndNotMailed` |
| AC-B097.4 | ✅ | All of them in English, Hindi and Marathi; `twoPeopleOnOneMailbox`: a code works only with its own number and in its own session |
| AC-B096.1 | ✅ | `CommitteeLoginChangedIT.theRoleWasTakenAwayAnHourBefore`, `theRoleIsGivenTheDayAfter`, `theOperatorDidIt`: address and number |
| AC-B096.2 | ✅ | The same tests; `onceAndNotForAnOldChange` |
| AC-B096.3 | ✅ | `theRoleWasTakenAwayLongAgo`, `anOwnChangeIsNotTold`, `PersonLoginEmailIT.theOtherSocietyAdminsAreToldAboutACommitteePerson` (a resident). **Default D-28 (7 days) applied, product owner to review** |
| AC-B094.1 | ✅ | `AdminLimitIT.refusedTriesCountAndAreRecorded` (invite, invite from the flat, number, address), `fiftyRefusedTriesReachTheLimit`. **Default D-18 applied, product owner to review** |
| AC-B094.2 | ✅ | `refusedTriesCountAndAreRecorded`: the whole detail is `{"kind": …}`, the target is the admin |
| AC-B094.3 | ✅ | `fiftyRefusedTriesReachTheLimit` (one record of the limit), `aMistakeIsNotCounted` |
| AC-B098.1 | ✅ | `EmailStateIT.theSummaryCountsThePeopleOfTheSocietyWhoCannotLogIn`, `theCountTheFilterAndTheStateAgree`: every example of the shared list of addresses |
| AC-B098.2 | ✅ | `LoginEmail.test.tsx`, web and mobile, for 1 and 2 people; the screen in three languages at 390 and 1280 px in `login-email.spec.ts` (CI) |
| AC-B098.3 | ✅ | `EmailStateIT`: the rights as before; a corrected address is one less |

## 6. How it was shown that the message is never lost and never sent twice
- **Not lost:** no place today, the day after, and the day after that (`HeldMailIT`): it waits each time. A passing error of the mail server at the send: the usual tries, to the same address. A server that stops before the send began: the message goes back to the queue. The number of tries is not used up by waiting.
- **Not twice:** two servers that look for waiting messages at the same moment send each once. A server that stops during the send: the mail may have left, so it is not sent again and the notification log says so, as for every e-mail. The row with the address is deleted in the transaction that records the result.
- **Where it can still end without a mail:** after 3 days without a place (D-27), after all tries at a broken mail server, or when the server stopped before or during the first try (section 8, point 3). Each is visible in the notification log.

## 7. Deviations from the design, and what it did not say
1. **"Waiting for the next day" stands on the attempt,** the Delivery itself stays "Queued": a reason on a waiting Delivery does not exist in F-010.
2. **`login_by_mobile` was dropped and created again** with one more column (is the address confirmed). The code mail cannot know it otherwise.
3. **Two narrow functions ask the record of actions** (`AuditTrail`). The application could not read it before, and the roles of the last days are kept nowhere else. The id of the change is the request key, so each change is told once.
4. **`notifications-p1` is a bundle of its own, with the English texts in it;** the design wanted the English ones in the normal bundle. An unapproved bundle needs its English file, and one mail must be in one language. While the drafts are not approved, the whole mail is English.
5. **A text of my own, a draft:** the code to the present address of a person who has not confirmed it. The requirements have none: "{code} confirms the change of the HSP login e-mail address of an account at {society}. Valid for 15 minutes." (hi and mr in the bundle). **Please review: product owner.**
6. **A change can live 45 minutes instead of 30:** three times 15. After the proof has ended, no other address can be named and no new code can be asked for.
7. **`regexp_like` is on the list of functions that a query may use** (`GuardRails`, ADR-007). The design asked for the format check in the query. For the review at gate G-2.
8. **Which refusals count (B-094):** a number or an address that is in use, and the two sharing rules. Not counted: a wrong format, an old version, the same address again, the own access.
9. Dated notes for the review at gate G-2: ADR-006, ADR-007, ADR-012, ADR-016.

## 8. Known limitations
1. A society that changes very many login addresses within a few days can have more waiting messages than places; what waited 3 days ends as "Skipped" (D-27 as designed). The person still has his inbox item and the record stays.
2. Several refused tries of one admin at the same moment, just below the limit, can go over it by a few (B-094): they are counted after the roll-back. The next one is refused.
3. **The first try of these mails is from memory, as before this batch** (F-025 design 5.7): the address of a former mailbox is stored only when there was no place. If the server stops in the short time between the change and this first try, the message is not sent; the notification log shows it, and the person has his inbox item. For the security tester at gate G-2.
4. The two questions of batch 5 (the 60 seconds between two codes; "the 9th or 10th place") are not touched.

## 9. Results
**CI 52299124309** (`d66a21df`, all the code of the batch), the full run, green in all eight jobs:

| backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | server |
|---|---|---|---|---|---|---|---|
| 3:06 | 9:46 | 10:00 | 7:35 | 4:04 | 9:05 | 8:03 | 3:42 |

- **No job is above 13 minutes.** 1,769 unit tests (1,758 before); 703 + 919 + 667 = 2,289 integration tests (2,247 before; 2 skipped, as before); 71 + 64 = 135 browser tests; mobile 460.
- **Local** (a copy outside the project folder): the unit tests of all classes with a name in "Test" (1,762 of the 1,769; the other 7 are in two classes with other names and ran in CI); the affected integration classes, the new ones once in the opposite order too; shared 1,101, web 723, mobile 460; `pnpm lint`, `pnpm typecheck` and `pnpm format:check` green. The integration tests as a whole and the browser tests ran in CI only.
- **Red without the protection** (tried in the copy and put back): the message is not held → `AccountMailLimitSecurityTesterIT` (4); the name is not left out → `UnnamedMailIT`; only the roles of now count → `CommitteeLoginChangedIT.theRoleWasTakenAwayAnHourBefore`; refused tries are not counted → `AdminLimitIT` (2); the code ends with the proof → `MyLoginEmailIT` (9).

**Red on the way, and why** (all local)
1. `MailBudgetIT.aFullMailboxLeavesNoLine`: it looked for a word in the whole output, and the start of the application holds that word when the test runs first in its class. It looks at its own output now.
2. `AccountMailLimitSecurityTesterIT` (3): my test read the inbox before the request was processed.
3. `EmailDeliveryIT.dailyLimitSkipsAndOneLogLine`: three times. The limit is 160 now; a society has a counter of its own for account mails, so the test asks for the one of the installation; and in the opposite order another test of the class had used up "one line a day". It has a day of its own now.
4. `SqlNameRulesTest`: a comment of mine named a database function outside its one class.
5. `LoginEmailTesterIT` (2) and `MyLoginEmailIT` (1): expected what B-092 and B-097 change, see below.
6. `CommitteeLoginChangedIT` (1): my test asked without a transaction, so no society was bound. `AuditTrail` now refuses a call without one.
7. `GuardRailRulesTest`: `regexp_like` was not on the list (section 7, point 7).
8. `LoginCodeResolverTest` (1): only in my copy; the classes of the try without the protection were still there. After a fresh build all 1,762 were green.
9. `OperatorCommandIT` (1): the clean-up at the end of my new test broke a rule of the table.

**Older tests changed, with the reason.** Nothing deleted, disabled or loosened.
- `AccountMailLimitSecurityTesterIT.knownGap_…` is turned round for three ways and lost `knownGap_`.
- `MyLoginEmailIT.everythingEndsAfterFifteenMinutes`, `LoginEmailTesterIT.theFifteenMinutesOfEachStep`: a code that is still valid is accepted after the proof ended (AC-8.7 as corrected); a new address is refused then, as before.
- `LoginEmailTesterIT.theCodesOfOneMailboxAreNotMixedUp`, `MyLoginEmailIT.afterBothCodes…`: the people have confirmed their address now, because the test reads the name. `LoginCodeMailpitIT` and `AddressChangedMailpitIT` read both kinds of mail.
- `AdminLimitIT.refusedActionsAndTheImportAreNotCounted` said the opposite of B-094. It is `theImportIsNotCounted` now, with three new tests for the refusals.
- Figures 200 → 160 and 40: `MailBudgetTest`, `MailBudgetIT`, `ChannelSetupTest`, `StartupSettingsGuardTest`, `EmailDeliveryIT`. The text of B-098: `LoginEmail.test.tsx`, web and mobile.
- Lists for V38: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`.

**Self-check list:** 1 viewers: the owner, a resident without a role, the person himself, the maker, the other Society Admins, another society (`CommitteeLoginChangedIT`, `UnnamedMailIT`, `HeldMailIT`); no right changed. 2 watch-out items: section 6 and the criteria; V38 by an owner without superuser rights (`MigrationStepIT`, CI job `server`). 3 deviations: section 7; none touches the permission table. 4 inputs: addresses of the shared list, a name like a web address, HTML in a name. 5 screens: "People" at 390 and 1280 px in three languages in CI; the refusal on "Change e-mail address" by component test only, no picture taken. 6 nothing weakened: above. 7 clean push: above.

---
# Rework before gate G-2 (B-111, B-112)
**Date:** 2026-12-28 · **Round:** 1 · Design section 14 (14.1, 14.5, 14.7); ADR-006 point 6, ADR-016 point 6

**Defaults D-38 and D-40: Default applied, product owner to review.** Neither is approved.

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.** For this rework also not run: `change-email` inside the server definition (`docker compose run`); a real process that is killed. The stop is made in the tests (section 4).

## 1. Task checklist
- [x] T-5.6 B-111: the 60 seconds of a request that is not known count from the general codes only
- [x] T-6.7 B-112: the address of a message to a former mailbox is stored with the change, the worker sends it

No migration (the next one is V39), no endpoint, no screen, no setting, no change of the contract.

## 2. How it works
- **B-111:** one rule in `LoginCodeService.turn`: the pause is read from `general` for a request that is not known and from `asked` for a known one. No statement changed.
- **B-112:** `NotificationDispatcher` writes the address to `held_mail` in the transaction of the change and leaves the Delivery Queued and due. After the commit one of its threads asks the worker for this one Delivery (`DeliveryWorker.sendIfDue`, the way of the test message). Any round of any server finds it too; the lease lets one of them have it. The text was stored before already, with or without the name, and it is the text that is sent.
- **When the mail server fails for a while:** the tries of every e-mail of the worker, **4 in all: at once, then after 1, 5 and 30 minutes** (about 36 minutes). Before it were 3 within 25 seconds, and then the message was lost. After the fourth it is "Failed" with the reason. A code of a change and the message to the **new** address keep their 3 quick tries from memory.

## 3. Files
- **B-111:** `LoginCodeService`; tests in `SameAnswerIT`, `KnownDeviceIT`
- **B-112:** `NotificationDispatcher`, `DeliveryWorker`, `HeldMails`, `NotificationStore` (`keepAddress`, `claimDueDeliveriesOf`), `NotificationService.MailOutcome` with `DefaultNotificationService`, `SetupCommand`, README; tests: new `FormerMailboxIT`, more in `HeldMailIT` and `OperatorCommandIT`
- **Reuse:** `held_mail`, `forgetHeldMail`, the lease, `runAfterCommit`, `RetryPolicy`, `AccountTestBase`, `RecordingSender`, `MutableClock`, `CommandRunner`. **Registry updated:** yes (`held_mail`, `HeldMails`, `NotificationDispatcher`)

## 4. Criteria: 7 of 7 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B111.1 | ✅ | `SameAnswerIT.aCodeFromTheReserveDoesNotDelayAStranger`, three states: status, headers, body, seconds and statements. **Red on the code of before** for "one comes free" (60 against 30 seconds) and "not used up" (429 against 202); "used up" was the same before |
| AC-B111.2 | ✅ | `KnownDeviceIT.aKnownRequestWaitsAfterACodeOfAnyKind`: after a general code and after one from the reserve |
| AC-B111.3 | ✅ | The same test of `SameAnswerIT` and its older ones compare the statements; `KnownDeviceIT`, `KeptOutIT`, `MailLoginPlacesIT`, `AnswerTimeIT` green, no expectation changed |
| AC-B112.1 | ✅ | `FormerMailboxIT.aServerThatStopsRightAfterTheChangeLosesNothing`: own change, by an admin, by the operator, each with a confirmed and an unconfirmed address; `HeldMailIT.aServerThatIsStoppingGivesTheMessageBack`; `OperatorCommandIT.theRunningServerSendsWhatTheCommandCouldNot` (the command as an application of its own, in the process of the test) |
| AC-B112.2 | ✅ | `HeldMailIT.messagesThatWereNeverTriedGoOutOnceWithTwoServers`, `theFirstTryAndARoundOfAnotherServerNeverSendTwice`, `aServerThatStopsWhileSendingNeverSendsTwice` ("Interrupted") |
| AC-B112.3 | ✅ | `HeldMailIT.theAddressIsGoneWithEveryResultOfTheFirstTry`, `withoutEmailNoAddressIsKept`, `afterThreeDaysWithoutAPlaceItEndsAsSkipped`, `theMessageGoesOutAfterMidnightInIndiaOnce` (no other table, no log line); `FormerMailboxIT.afterFourTriesTheMessageIsFailedAndTheAddressIsGone` |
| AC-B112.4 | ✅ | `FormerMailboxIT.theMessageIsOutAtOnceAndOnce`, three ways: sent right after the commit, without a round of the worker and without moving the clock. In the tests the answer waits for this send; on a server a thread does it. All tests of batch 6 for B-091 green, no expectation changed. **Not measured with a clock on a started server** |

**The name (B-097):** `UnnamedMailIT` is unchanged and green in three languages; `FormerMailboxIT` shows the same after a stop: named with a confirmed address, not named without.

**How the stop is made:** the change commits, and nothing that would run after a commit runs. A second case is a worker whose threads are closed already.

**Red without the protection** (tried in the copy and put back)
- The main code of before: `FormerMailboxIT` 10 of 13 red (all six stops, all tests of the tries).
- The worker does not take back a send it cannot start: `aServerThatIsStoppingGivesTheMessageBack` red. The first try takes a message that already waits: `theFirstTryLeavesAMessageThatWaitsAlready` red.

## 5. Deviations from the design, and what it did not say
1. **The first try is asked for by a thread of the dispatcher** and not left to the next round only. It is the path of the worker (lease, stored address and text, result), nothing comes from memory. Why: no wait behind a long round of other societies, and the operator command has no worker loop, so its message would wait although it can go out.
2. **One line of the operator command is new.** `change-email` would have said "the e-mails of today are used up" for a message that waits for its next try. It says now: "not sent yet (NO_CONNECTION). The running server tries again within the next minutes." English, for the operator only. The design said that no text changes.
3. **A stopping server gives a message back** that it had taken and could not start (`RejectedExecutionException`). Without it the message would have ended as "Interrupted" although nothing had reached the mail server. It holds for every Channel.

## 6. Known limitations
1. A process that is killed between taking the Delivery and handing it to the mail server leaves it as "Interrupted", not sent: nobody can know then whether it went out, and AC-B112.2 forbids a second send. AC-B112.1 holds up to this moment, not in it; it is a few milliseconds long. An ordinary stop is covered (section 5, point 3).
2. Each try takes a place of the day, as for every e-mail of the worker. When the mail server fails for a while, the 40 places are used up sooner; the messages then wait for the next day.
3. A message that waits 3 days because no server ran ends with the reason "daily limit", as in batch 6. The reason is not exact then.
4. When all 200 places of the message queue are taken, a change is refused with 503 and nothing is changed, as before (B-046).

## 7. Results
**CI 52312414022** (`ccd9b6e4`, all the product code of the rework), the full run, green in all eight jobs:

| backend | integration-1 | integration-2 | integration-3 | frontend | e2e-1 | e2e-2 | server |
|---|---|---|---|---|---|---|---|
| 2:35 | 7:11 | 10:06 | 7:42 | 3:57 | 8:06 | 9:30 | 2:41 |

- **No job is above 13 minutes.** 703 + 937 + 673 = 2,313 integration tests (2,289 before, 24 new; 2 skipped, as before); 71 + 64 = 135 browser tests; shared 1,101, web 723, mobile 460.
- The commit with these notes also changes one test: `OperatorCommandIT` clears what its two tests leave in the queue. Its CI run is in my report.
- **Local** (a copy outside the project folder): all 1,769 unit tests; the affected integration classes; the packages `notification`, `account` and `setup` with `SameAnswerIT`, `KnownDeviceIT` and `NoSecretAnywhereIT` once in the opposite order (77 classes, 427 tests, green).
- **Red on the way:** nothing except the tests that were red on purpose (section 4).

**Older tests changed:** none lost an expectation. `OperatorCommandIT`: the clean-up of two tests is one method now.

**Self-check list:** 1 viewers: no right and no screen changed; what somebody else reads in the minute after a code from the reserve is AC-B111.1; the former mailbox by all three ways, named and not named; another society reads no address (`HeldMailIT.theAddressBelongsToItsSocietyAndCannotBeChanged`). 2 watch-out items: statements and order (`SameAnswerIT`), never twice, the row gone with the result, no log line, 10 seconds, `MailNaming`, codes in memory only (`HeldMailIT.aCodeCanNeverWait`), no migration. 3 deviations: section 5, none touches the permission table. 4 inputs: no new input. 5 screens: none changed. 6 nothing weakened: above. 7 clean push: above.

---
# Repairs after gate G-2 (B-113 to B-117)
**Date:** 2026-12-29 · **Round:** 1 · Design section 15; ADR-006, ADR-016 points 7 to 9, ADR-019 (amended 2026-12-28)

**Defaults D-41 to D-45: Default applied, product owner to review.** None is approved. D-41 changes D-7 and D-27, D-44 changes D-18.

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks.** The 20 stops of AC-B115.3 are the tester's; what I ran of them is in section 5.

## 1. Task checklist
- [x] T-6.8 B-113: the place of the message to a former mailbox is taken with the change
- [x] T-6.9 B-114: one place for a message; 3 days of tries for a former mailbox
- [x] T-6.10 B-115: the ordered stop; 60 seconds for the API container
- [x] T-6.11 B-116: one action for each new person on the flat screens
- [x] T-6.12 B-117: the lines of `change-email`

No migration (the next one is V39), no endpoint, no field, no error code, no new text of a screen.

## 2. How it works
- **B-113.** `NotificationService.bookFormerAddressMail()` asks `MailBudget.bookInRequest`, in the transaction of the change and before anything else of it: today, tomorrow, the day after. A day needs a place of the installation and of the share of the society; when the share refuses, the place of the installation is given back by a savepoint (the application may not lower a counter). The answer is the time of the send (now, or 00:05 of that day). No place: `429` with `limit: account-mail`, and the transaction ends before the address, a session, a message or an Inbox item is touched. The new code of an own change is checked in that same transaction, so the refusal leaves it valid. The part of the worker that waited for a place is gone. The operator takes no place.
- **B-114.** The number of a send counts the sends of the message, not the rounds; only number 1 asks for a place. `RetryPolicy.retryHeldAt` has the pauses 1, 5, 30 minutes, 2, 6, 12, 24, 24 hours, and no try after `held_mail.created_at` + 3 days.
- **B-115.** `NotificationStop`, a lifecycle step below the web server: take nothing, give back, wait 15 seconds in all, end the rest. The answer of a call that was ended is not written as a result.
- **B-116.** `PeopleAdminLimit.takeOnFlat` counts in the transaction and remembers it; when the transaction ends without a commit, for whatever reason, that many are counted in a transaction of their own, with the one record when the refusal is about stored data. *(When and where it counts changed with BUG-6, see "Rework after the re-check (BUG-6)".)*
- **B-117.** `SetupCommand`: one line for each mail, one last line by what became of both.

## 3. Files
- **Backend:** `notification/email/MailBudget`, `MailBudgetStore`, `EmailSender`; `notification/api/NotificationService`, `ChannelSender`, `NotificationTypeDefinition`, `MailClass`, `DeliveryReason`; `notification/service/DefaultNotificationService`, `DefaultAddressProofs`, `NotificationWorker`, **`NotificationStop` (new)**; `notification/delivery/DeliveryWorker`, `NotificationDispatcher`, `RetryPolicy`, `HeldMails`; `notification/store/NotificationStore`; `notification/config`; `account/service/AddressChangeMessages`, `AddressChanges`, `LoginEmailChangeService`; `people/service/PeopleAdminLimit`, `ResidentAccessService`; `setup/SetupCommand`; `application.yml`
- **Server definition:** `compose.yaml` (60 s), `smoke.sh` (an ordinary stop ends by itself). README.
- **Web, mobile, shared:** tests only. Both screens of an address change showed the text of AC-B091.5 already.
- **New tests:** `FormerMailboxPlaceIT`, `NotificationStopIT`, `RetryPolicyTest`, `SetupCommandWordsTest`; more cases in `FormerMailboxIT`, `HeldMailIT`, `MailBudgetIT`, `EmailDailySlotIT`, `AdminLimitIT`, `OperatorCommandIT`, `ProxyDefinitionTest`, `describeError.test.ts`, `ChangeEmailScreen.test.tsx` (web, mobile)

**Reuse:** the counters and locks of `takeInRequest`, `held_mail`, the lease and `SendTask.withdraw`, `ActionLimiter.countRefused`, the refusal and text of AC-B091.5. **New and reusable:** `NotificationStop`, `PeopleAdminLimit.takeOnFlat`, `MailBudget.bookInRequest`. Registry updated: yes.

## 4. Criteria: 22 of 24 met, 2 partly (AC-B114.5, AC-B115.3), none not met
| ID | Status | Evidence |
|---|---|---|
| AC-B113.1 | ✅ | `FormerMailboxPlaceIT.theMessageHasItsPlaceOnTheFirstDayThatHasOne` (both ways, each of the three days; not at 00:04, once at 00:05, the real time), `midnightPassesDuringTheChange`; `MailBudgetIT.aMessageToAFormerMailboxIsBookedOnTheFirstOfThreeDaysWithAPlace` |
| AC-B113.2 | ✅ | `FormerMailboxPlaceIT.aRefusedChangeLeavesNothingBehind` (both ways, share and installation: every table a change writes, the sessions, the codes and all counters are equal before and after; accepted one second after midnight in India with the same code), `aWrongCodeIsCountedAsBefore`, `midnightPassesDuringTheChange` |
| AC-B113.3 | ✅ | `FormerMailboxPlaceIT.everyAcceptedChangeHasItsMailWhateverIsChangedAfterwards`; **red on the code before**, at the check that each accepted change has its mail on its day |
| AC-B113.4 | ✅ | The same test (another society each day; the share of no day is passed); `theLastPlaceIsTakenOnce`; `MailBudgetIT.twoServersBookEachPlaceOnce`; `AccountMailLimitSecurityTesterIT.oneSocietyCannotStopTheMessagesOfAnother` |
| AC-B113.5 | ✅ | `FormerMailboxPlaceIT.theOperatorNeedsNoPlace`; `OperatorCommandIT.theMessageOfTheOperatorNeedsNoPlace` (the command itself, a real mail server) |
| AC-B113.6 | ✅ | `FormerMailboxPlaceIT.withoutAFormerMailboxNoPlaceIsNeeded` |
| AC-B113.7 | ✅ | `ChangeEmailScreen.test.tsx` web and mobile (own change and Society Admin), `describeError.test.ts` (en, hi, mr); `FormerMailboxPlaceIT` counts one place for each message; `HeldMailIT.withoutAPlaceOnThreeDaysNothingIsAskedFor` |
| AC-B114.1 | ✅ | `FormerMailboxPlaceIT.triesThatFailTakeNoPlaceFromTheOthers` (the scene of BUG-5); `EmailDailySlotIT.aMessageHasOneSlotHoweverManyTriesItNeeds` (`ACCOUNT` and `OTHER`, over midnight, a real SMTP talk), `aRoundThatSentNothingTakesNoSlotAndTheNextOneDoes`, `aSlowMailServerTakesOneSlotPerEMailReallySent`; red on the code before |
| AC-B114.2 | ✅ | `RetryPolicyTest`; `FormerMailboxIT.theMessageGoesOutWhenTheMailServerIsBack` (40 minutes, 10 hours, 2 days), `afterNineTriesTheMessageIsFailedAndTheAddressIsGone`, `theLastTryIsTheOneBeforeTheBorder`, `nothingIsTriedWhenTheChangeIsThreeDaysOld`; red on the code before |
| AC-B114.3 | ✅ | `EmailDailySlotIT` (4 tries), `RetryPolicyTest.everyOtherMessageHasFourTries`; `DeliveryWorkerIT`, `EmailCodeDispatchIT`, `SourceGateIT` unchanged and green |
| AC-B114.4 | ✅ | `FormerMailboxIT.withTwoServersEachTryIsMadeOnce`, `aRefusalForGoodAndAnUnknownResultEndIt`, `afterNineTries…` (no line of the log holds the address); `HeldMailIT` "never twice" unchanged |
| AC-B114.5 | ⚠️ partly | `change-email` says it in the words of 15.6 (`OperatorCommandIT.theRunningServerSendsWhatTheCommandCouldNot`). The notification log shows "Queued" and every try with its time and reason. **It does not show the time of the next try:** the contract has no field for it, and section 15.8 says that no field is new. The time is in the database only. Question for the architect in section 7 |
| AC-B115.1 | ✅ | `NotificationStopIT.whatIsBeingSentIsRecordedAndTheRestIsGivenBack`, `theLoopOfTheWorkerEndsAfterItsResults`, `theFirstTryAfterACommitIsWaitedFor`, `aMessageFromMemoryThatWaitsForItsNextTryEndsWithItsResult` |
| AC-B115.2 | ✅ | `NotificationStopIT.whatStillRunsAfterTheWaitIsInterruptedAndNeverSentAgain` |
| AC-B115.3 | ⚠️ partly | **12 stops after an accepted change**, by me on the started definition, each message once and recorded as sent (section 5). The 20 and the killed processes are the tester's |
| AC-B115.4 | ✅ | `ProxyDefinitionTest.anOrdinaryStopHasEnoughTime`; `smoke.sh` in the CI job `server` ("an ordinary stop ends by itself", exit code 143, "after the running requests"); section 5 |
| AC-B115.5 | ✅ | One stop for every Channel (they share the pool) and for the command (the same lifecycle step when its application closes; `OperatorCommandIT` ends as before). `HeldMailIT.aServerThatStopsWhileSendingNeverSendsTwice` and `aServerThatIsStoppingGivesTheMessageBack` unchanged and green. README "A new version" |
| AC-B116.1 | ✅ | `AdminLimitIT.everyPersonLookedAtCountsWhenOneIsRefused` (tenancy and transfer; refused at the first, the second and the last of four; a number of this and of another society); `AdminRefusalsTesterIT` for all five screens |
| AC-B116.2 | ✅ | `AdminLimitIT.everyPersonLookedAtCountsWhateverEndsTheRequest` (three later reasons on both screens: a person who does not exist, one without an address, the same person twice), `everyPersonLookedAtCountsWhenTheProgramFails` |
| AC-B116.3 | ✅ | `AdminLimitIT.everyPersonLookedAtCountsWhenOneIsRefused` (saved: one for each), `fewerActionsLeftThanPeople` |
| AC-B116.4 | ✅ | The same tests (one record, the kind only; nothing looked at, nothing counted); the older tests of `AdminLimitIT` and `AdminRefusalsTesterIT` without a changed expectation; the limit of a resident: the tests of `com.hsp.flat` |
| AC-B117.1 | ✅ | `OperatorCommandIT.theRunningServerSendsWhatTheCommandCouldNot` |
| AC-B117.2 | ✅ | `OperatorCommandIT.withoutMailSettingsNobodyIsTold`, `changeEmailSaysWhatItDidAndWhatItDidNot` (a mail server that gives no answer; as before); `SetupCommandWordsTest` (each reason) |
| AC-B117.3 | ✅ | README, "The only Society Admin cannot log in"; the same tests look for the full number and address in the output |

**AC-B112.1 again:** `FormerMailboxIT.aServerThatStopsRightAfterTheChangeLosesNothing` (three ways) is unchanged and green, and an ordinary stop during the send is AC-B115.1. The tester judges it with his stops.

## 5. The stops on the started definition
My own names, ports and volumes, removed afterwards; the image of this code, a mail server of my own that needs 250 ms for each answer; no proxy and no web app (3.6 and 3.8 GB of memory were free before the two runs). A Society Admin changes the login address of one person again and again; `docker compose stop api`, then a start.

| Stops | When | Result |
|---|---|---|
| 8 | 0, 0.3, 0.6, 0.9, 1.2, 1.5, 1.8 and 2.2 s after the change | Each message to the former mailbox arrived exactly once and is "Sent" with one try |
| 4 | Asked for together with the change, which came 0 to 0.9 s later and was still answered | The same |
| 4 | Before the change arrived | The change was not made, its caller got no answer, no message, nothing left behind |

Every stop ended by itself in 1.3 to 3.6 s (exit code 143). `held_mail` was empty at the end. The stops were set by the clock and not by the state of the message, so the latest ones may have come after the send. In a first attempt my script was not logged in after a restart (a new code within a minute is refused): two stops without any change, not counted here. **Not run by me:** the other 8 of the 20, a killed process, the web app next to it.

## 6. Older tests with a changed expectation, for the re-check
Nothing is deleted, switched off or loosened. Each change follows from the rule named.

| Class | Test | Before | Now | Rule |
|---|---|---|---|---|
| `HeldMailIT` | `afterThreeDaysWithoutAPlaceItEndsAsSkipped`, now `withoutAPlaceOnThreeDaysNothingIsAskedFor` | A message without a place waits and ends as "Skipped" after 3 days | Without a place on three days the change is refused; nothing is written | 15.1 |
| `HeldMailIT` | `theFirstTryLeavesAMessageThatWaitsAlready` | The first round finds no place, then the message waits | Its place is one of the next day from the beginning; the one attempt "Waiting for the next day" is written with it | 15.1 |
| `MailBudgetIT` | `theLinesOfTheMessagesToAFormerAddressSayThatTheyWait`, now `theLinesOfTheMessagesToAFormerAddress` | The line says that messages wait | It names the next day that has a place; one line a day says that a society has none and that changes are refused | 15.1 |
| `AccountMailLimitSecurityTesterIT` | `atTheDailyLimitTheOldMailboxIsToldTheNextDay`, the case "operator" | The former mailbox is told the next day | It is told at once. The two other ways: as before | 15.1 (AC-B113.5) |
| `FormerMailboxTesterIT` | `manyChangesAtOnce` | More changes in one moment than the share: every former mailbox has its mail on the same day | Those above the share have it on the next day, still each exactly one | 15.1 |
| `OperatorCommandIT` | `theOperatorReadsThatTheMessageToTheOldAddressWaits`, now `theMessageOfTheOperatorNeedsNoPlace` | "waits, because the e-mails of today are used up" | "accepted by the mail server", and no place is used | 15.1, 15.6 |
| `OperatorCommandIT` | `theRunningServerSendsWhatTheCommandCouldNot` | "tries again within the next minutes"; "no message was sent" while one waits | The lines of 15.6 | 15.6 (T-6.12) |
| `FormerMailboxIT` | `afterFourTriesTheMessageIsFailedAndTheAddressIsGone`, now `afterNineTries…` | Failed after 4 tries | Failed after 9 | 15.2 |

`OperatorCommandIT` changes by 15.6 too; the order of the coordinator names 15.1, 15.2 and 15.5 only. The old lines and the new ones of 15.6 cannot both be true, so I took 15.6 as the rule.

**Only the set-up changed, the expectation is the same:** the other tests of `HeldMailIT` (the place of the next day comes with the request), two tests of `FormerMailboxTesterIT` and `NoSecretAnywhereIT` (the counters are used up; before, the test sender said so). `ChangeRaceIT`: each round has places, because 200 changes in one day are more than there are. `NotificationPropertiesTest`: one more argument.
**No older test of B-116 changed:** no request in `AdminRefusalsTesterIT` or `AdminLimitIT` named several people.

## 7. Deviations from the design, and what it did not say
1. **The place is asked for first**, before the new address is looked at. Asked for later, the refusal would depend on whether that address is free.
2. **A round that could not ask whether a message is still wanted** (the check of its Source failed) is recorded as "not sent" and not as a try that failed. It never reached the mail server, so the next one takes the place. The number of tries and their reason are as before.
3. **A message from memory whose first try failed** ends with that result when the server stops. Before, it waited for its pause and ended as "Interrupted".
4. **`@PreDestroy` stays** in the three classes as the last net, for a start that failed before the lifecycle began; it does the end of the same stop.
5. **B-116: withdrawn 2026-12-29, it was the cause of BUG-6.** The count ran while the transaction that failed was being closed, so the request needed a second connection. Now it runs after that transaction has ended and its connection is back, see "Rework after the re-check (BUG-6)".
6. **Places after failed tries** are tested in `EmailDailySlotIT`, not in `EmailDeliveryIT`: it has the mail server that answers "later".
7. **ADR-007** has a dated line for `bookInRequest`, the second way to take a place inside a request.

**Question for the architect (does not block):** AC-B114.5 wants the time of the next try in the notification log, 15.8 wants no new field. I did not add one. With batch 8 or later, or the sentence of the criterion is corrected.

**Remark for the architect:** a mail server that takes the connection and never answers gives the reason `TIMEOUT`. 15.6 has no plain words for it, so it stands by its word alone. The message ends then, because it may have gone out.

**The points of 15.10:** the wait of the web server was 30 seconds by default already and is written down now; the screen of a Society Admin had the text; the number of a send is not the number of rounds (point 2 above).

## 8. Known limitations
- A refusal for places leaves one record `EMAIL_CHANGE_REFUSED` each time, as the refusals of a change do since F-025. There is no limit of its own for these records.
- A place is taken also when e-mail is switched off on the server.
- The stop waits for a running step of the worker that writes many messages for the Inbox, too, 15 seconds at most; the step is undone then and done again after the start.
- Login codes have queues of their own and end at a stop as before; the person asks again.
- The clean-up of V38 writes "daily limit" for a message no server looked at for 3 days, as before.

## 9. Results
**CI 52379850623**, all the code of the repairs, the full run, green in all eight jobs:

| Job | Result | Time |
|---|---|---|
| backend (unit tests) | 1,782 passed | 2 min 40 s |
| backend-integration-1 | 703 run, 1 skipped | 10 min 52 s |
| backend-integration-2 | 1,009 run, 1 skipped | 9 min 37 s |
| backend-integration-3 | 687 passed | 9 min 33 s |
| frontend | shared 1,104, mobile 462, web 725 passed | 3 min 10 s |
| e2e-1 | 71 passed | 8 min 26 s |
| e2e-2 | 64 passed | 8 min 51 s |
| server (`smoke.sh`) | passed | 3 min 51 s |

- **No job is above 13 minutes.** 2,399 integration tests, none failed; the 2 skipped ones were skipped before, too (`BillingAutoRunJobIT` on the last days of a month, `PeopleTesterIT`).
- The commit with these notes changes documents only. Its CI run is in my report.
- **Local** (a copy outside the project folder, one test part at a time, 3.6 to 4.6 GB of memory free): all 1,782 unit tests; the affected integration classes; `com.hsp.flat`; `pnpm lint`, `pnpm typecheck`, `pnpm format:check`; the changed test files of web, mobile and shared. The full integration suite, the full web, mobile and shared suites and the browser tests ran in CI only.
- **Red without the repair** (a second copy at the commit before, with the new tests): B-113 `FormerMailboxPlaceIT` 15 of 22, among them the test of AC-B113.3 at the check that an accepted change has its mail; B-114 12 tests in `FormerMailboxIT`, `FormerMailboxPlaceIT` and `EmailDailySlotIT`; B-116 9 cases of `AdminLimitIT`. For B-115 the tests need classes that did not exist before; the state before is BUG-4 of the tester.

**Red on the way, and why**
1. **CI 52372961788, `ChangeRaceIT` (3 tests):** 200 changes of a login address in one day are more than one installation has places for in three days, so the changes after the last place were refused, as 15.1 says. The set-up gives the places back before each round; the expectations are the same.
2. **CI 52376177448, 4 tests in integration part 3** (`NotificationStopIT.theLoopOfTheWorkerEndsAfterItsResults`, then `NotificationProcessingIT`, `DeliveryRequeueSecurityTesterIT`, `NoticeTimingIT`); all four were green in the run before. Cause: my test started a real loop of the worker, which takes the work of every society in the shared database. When earlier classes had left messages there, it did not reach its own count, failed and left the loop running, and the loop took messages of the next classes. Shown locally: with messages of other societies the test fails at the same line. The loop sees the society of the test only now, and every server of the class is stopped after each test, also after a failure. A fault of the test, not of the product.
3. `MyLoginEmailIT.ofTwoChangesOneWins`: my first order checked the new code before the address, so the loser of two changes read "code not valid" and not "somebody else changed it". The order in `LoginEmailChangeService.finish` is repaired.
4. `FormerMailboxTesterIT.manyChangesAtOnce`, `OperatorCommandIT`: section 6.
5. `NotificationStopIT` (2, first run) and `OperatorCommandIT.changeEmailSaysWhatItDidAndWhatItDidNot`: my new expectations were wrong (the reason of a waiting message is in its try, not in the message; a mail server that never answers ends the message). The older expectation of `OperatorCommandIT` stays.

**Self-check list:** 1 viewers: no right changed; own change, Society Admin, operator, another society (`FormerMailboxPlaceIT`); the refusal says nothing about the new address (`theRefusalSaysNothingAboutTheNewAddress`); a resident who adds a family member is not counted as an admin. 2 watch-out items of the prompt: never twice, a day all or none, two servers, India, the operator, 10 tries, one count for each person: sections 4 to 6. 3 deviations: section 7, none touches the permission table. 4 inputs: no new input. 5 screens: none changed; the refusal in en, hi and mr by component tests, not looked at in a browser. 6 nothing weakened: section 6. 7 clean push: above.

# Rework after the re-check (BUG-6)
**Date:** 2026-12-29 · **Round:** step 7d, rework · **Design:** `02-design.md` 15.5 · **Commits:** `f0c5f99b` (`node-forge`), `c7d35546` (B-116)

## 1. Task checklist
- [x] `node-forge` raised, a commit of its own: the check of the packages is clean, its limit is the same
- [x] BUG-6 (B-116): the count waits until the request has given its connection back
- [x] The test of the tester is in the repository, in the same commit as the repair

No migration, no change of the contract, no text, no new setting. Not touched: BUG-7, AC-B114.5.

## 2. How it works now
- **The rule: a request never waits for a second database connection while it holds one.** When its transaction ends without a commit, `PeopleAdminLimit` only remembers how many people were looked at. It asks the database for nothing at that moment.
- **The count comes after it.** The five endpoints of `HouseholdController` that can invite a person run inside `PeopleAdminLimit.countingWhatWasLookedAt(…)`. It stands outside the transaction, so the connection is back when it counts, and the count is written before the answer goes out. It does not matter what ended the request: a refusal, a mistake, a failure of the program.
- **Why not the hook of `HspException` itself:** it knows our own refusals only. This one works at the same moment (after the transaction, before the answer) for every error.
- **Inside another transaction:** when one inside the request surrounds the work, the count waits for the end of that one, too. Around the whole wrapper no transaction is allowed: it refuses to begin, as `ActionLimiter.takeAlone` does, and `takeOnFlat` refuses outside the wrapper. So a caller in the wrong place is seen in its first test, before any number is looked at, and no count can be lost that way. No such caller exists.
- **Never twice:** each transaction is remembered once and leaves the list when it is counted. One exception on the safe side: when the connection breaks exactly while the database confirms the commit, nobody knows whether it was saved; the people are counted then, so they can count twice.
- **The database fails at the moment of the count:** the answer stays the refusal; these people are not counted, the record is not written either (all or nothing), and the log has one error line with their number, without a name or a number. The hook of B-094 does the same. The next request counts again.

## 3. Files
- `people/service/PeopleAdminLimit`, `flat/controller/HouseholdController`; `package.json`, `pnpm-lock.yaml`
- Tests: `account/FlatPeopleTesterIT` (the tester's, 3 tests; the one that was here is in it unchanged), **`account/FlatPeopleOneConnectionIT` (new, 5 tests)**: a server with one single connection, where a request that wants a second one can never get it
- **Older tests changed: none.** Reuse: `ActionLimiter.count` and `countRefused`. Registry updated: yes (`PeopleAdminLimit`)

## 4. Criteria: 4 of 4 met
| ID | Status | Evidence |
|---|---|---|
| AC-B116.1 | ✅ | `AdminLimitIT.everyPersonLookedAtCountsWhenOneIsRefused`; at the same moment: `FlatPeopleTesterIT.refusedRequestsOfManyAdminsAtTheSameMomentAreAllCounted`, `refusedRequestsOfOneAdminHoldUpNobodyElse`; mixtures: `onlyThePeopleWhoWereLookedAtCount`; all five endpoints: `FlatPeopleOneConnectionIT.everyScreenCountsBeforeItsAnswer` |
| AC-B116.2 | ✅ | `AdminLimitIT.everyPersonLookedAtCountsWhateverEndsTheRequest`, `everyPersonLookedAtCountsWhenTheProgramFails`; `FlatPeopleOneConnectionIT.whateverEndsTheRequestItCountsWithoutASecondConnection`, `insideAnotherTransactionItCountsAfterTheEndOfThatOne` |
| AC-B116.3 | ✅ | `AdminLimitIT.fewerActionsLeftThanPeople`; saved requests in `AdminLimitIT` and `FlatPeopleOneConnectionIT` |
| AC-B116.4 | ✅ | One record with the kind only, by the person who asked: the same tests; `AdminLimitIT` and `AdminRefusalsTesterIT` unchanged |

## 5. Red before, green after (this computer, the same tests)
| | Before the repair (`f980e33d`) | After |
|---|---|---|
| 20 Society Admins, one refused request each at the same moment | 30 s, 1 of 20 counted | 0 s, 20 of 20, three rounds |
| One Society Admin, 40 refused requests at once | ended after 34 s: the check of another society got an error | 4 s, 50 counted (his limit), the other society waited at most 0.7 s |
| A server with one connection (`FlatPeopleOneConnectionIT`) | The 3 tests over HTTP red: nothing is counted, each request takes 3 s longer (the time limit of that test) | 5 green (the 2 others call the new method and cannot run on the old code) |

The size of the pool, its time limit and the tests are as they were.

## 6. The same pattern in other places
| Place | Does a request wait for a second connection while it holds one? | Since |
|---|---|---|
| `NotificationDispatcher`, end of a transaction | **No.** After a commit the work is handed to another thread and nobody waits for it; after a roll-back only the place of the queue is given back, in memory. The switch `hsp.notification.async=false` does wait: tests, and the operator commands, which are one process with one user | F-010; not changed in this round |
| `BillingLock`, end of a transaction | **No.** It takes a mark off the thread; the lock itself ends with the transaction in the database | F-004 |
| `MailBudget`, transactions of its own (`take`, `takeForLoginCode`) | **No.** The callers hold no transaction: the worker and the dispatcher (threads of their own, between two short transactions), the login code (background thread), the warnings to the operator, `mail-check`. Inside a request the ways are `takeInRequest`, `takeForAddress` and `bookInRequest` (B-113), and they use the transaction that is there | F-025; `bookInRequest` in this round |
| Everything else that asks for a transaction of its own | There is no other in the code. The records of `HspException` (B-094, limits) run after the transaction | |

`MailBudget.take` says "call it outside a transaction" in words only; nothing stops a later caller. A remark, not a defect.

## 7. Packages
`node-forge` 1.4.4 → 1.5.0 by a new entry in `pnpm.overrides` (`"node-forge@<1.4.6": "^1.4.6"`), in the style of the others. In the lock file only that entry, that package and its two users (`@expo/cli`, `@expo/code-signing-certificates`) changed. Checked: `pnpm audit` finds nothing; `expo export` for Android and iOS; the signing part of the Expo tools makes a key, a certificate and a signature with it and checks them.

## 8. Results
- **Local** (a copy outside the project folder, one test part at a time, at least 3.0 GB of memory free before each): all 1,782 unit tests; `FlatPeopleTesterIT`, `FlatPeopleOneConnectionIT`, `AdminLimitIT`, `AdminRefusalsTesterIT`, `NotificationDispatcherQueueIT` and the whole package `com.hsp.flat`, 215 integration tests, none failed or skipped
- **CI: the full run,** 52411896224 (`ae20856d`), green in all eight jobs, the check of the packages and the two steps after it (types, contract) among them. 1,782 unit tests; 703 + 1,019 + 687 = 2,409 integration tests, none failed, 2 skipped as before (2,402 and the 7 new ones); shared 1,104, mobile 462, web 725; 71 + 64 browser tests; `smoke.sh`; the phone app for Android and iOS. Job times: backend 3:44, integration 12:30, 10:26 and 9:08, frontend 3:55, e2e 9:19 and 7:39, server 3:53. `backend-integration-1` is near the 13 minutes; nothing of this rework runs in it. The commit with this line changes documents only
- **Red on the way:** my first version counted on another thread when a transaction surrounded the whole request. The rule `societyContextChangedOnlyInTheApprovedList` refused it, because that thread had to be given its society. I did not add the class to the list; that way is gone and the wrapper refuses to begin there.

**Self-check list:** 1 viewers: no right and no answer changed. 2 watch-out items of the prompt: sections 2, 4 and 6. 3 deviations: the wrapper instead of the hook of `HspException`, section 2; a new endpoint that invites people must stand inside it, else it refuses every new person. 4 inputs: none new. 5 screens: none changed. 6 nothing weakened: no older test changed. 7 clean push: above.

---

# Batch 7, run 7a (B-107, B-120, B-121, B-119, and the CI parts)
**Date:** 2026-12-29 · **Round:** step 8, run 7a · **Design:** `02-design.md` 13.5 and section 16 · **Commits:** `3e02cdf3` (CI), `0436eca3` (B-107 and B-120 a, c), `c7331bbe` (B-120 b), `ec082a4d` (B-120 d), `730009de` (B-121), `d4ce244c` (B-119), `a217115d` (balance of the CI parts), `262bcb06` and `c992488a` (older tests), and the last one with a repair of the log line and these notes

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] A fourth integration part and a third browser part, every class and every browser file in exactly one part, the counts equal (1,782 unit, 2,413 integration, 135 browser)
- [x] T-7.4 (B-107), T-7.5 (B-120 a, c), T-7.6 (B-120 b), T-7.7 (B-120 d), T-7.8 (B-121), T-7.9 (B-119)

No migration, no change of the contract. V39 stays with T-7.1.

## 2. How it works now
- **One filter before the login check.** `CallerPlacesFilter` takes a place for every request and gives it back when the request has really ended, also for a streamed answer and a broken connection. A caller is the person of a token with a valid signature and time; every other request counts for its network address, as the proxy reports it (ADR-006). No right follows from it; the login check decides as before.
- **The figures** (defaults D-36, D-46): 4 ordinary requests at work and 46 that wait at most 5 seconds in memory, without a database connection; 3 uploads and 8 downloads, without waiting. The next one is refused at once, for a file before its body is read.
- **A session that has ended:** its token has a valid signature for some minutes, and only the database knows. The filter remembers a session as soon as the login check refused it once; from then on it counts for the address. Until then it can take places of its own person only.
- **One society (16.1, bound 4; D-47):** `SocietyWaits`. At most 3 requests wait for the lock of the society; the next is refused with `society-busy`, for bills `BILLING_BUSY`. Jobs and operator commands are not counted.
- **The app (D-48):** one rule in `packages/shared/api/retry.ts`. A refused read is asked again twice at most, a change never. A screen with a text of its own for "could not be loaded" says the words of the refusal in this case. Pictures are loaded four at a time.
- **B-121:** a refused change of an address without a place counts as an action of the admin; an own change is ended in the same transaction that writes the record, and the screen goes back to its first step.

## 3. The open checks of the design (16.11)
| Question | Answer |
|---|---|
| Does a request outside the five flat endpoints hold two connections? | None found. The only transaction of its own inside another one is `MailBudget`, and its callers are background threads without a transaction. A detector in an own copy saw no request with two in 271 of the classes (accounts, login, bills, flats, the common package, and most of complaints, expenses, notices and reports; notifications and the set-up only in part). It did see the tests that hold two on purpose, so it works |
| Does a download give its connection back before the file is streamed? | Yes. The file is read outside a transaction, and the session of the database is not kept open for the answer. `FaultyObjectStore` fails every call of the store inside a transaction |
| Can the own change end in the transaction that writes the record? | Yes: `AddressChanges.endForNoPlace` |

**Health and status checks.** The check of the container asks `127.0.0.1` from inside: an address of its own and no database. "Who am I" of the proxy counts for the person or for the caller's own address. So a crowd without a login from another address takes nothing from them: `ProxyLimitsIT.aCrowdWithoutALoginTakesNoPlaceOfAPersonOrOfTheHealthCheck`, `CallerPlacesIT`. The smoke test comes through the proxy with the address of the server itself. One address uses at most 50 of the 200 threads. Many addresses together stay possible, as 16.6 accepts.

## 4. Files
- **Backend, new:** `common/limit/` `PersonPlaces`, `CallerPlaces`, `CallerPlacesProperties`, `SocietyWaits`; `common/web/CallerPlacesFilter`; `common/security/NetworkHasher`
- **Backend, changed:** `SecurityConfig`, `StartupSettingsGuard`, `ProblemFactory`, `RequestBodyLimitFilter`, `UploadTurns` (uses `PersonPlaces`, its tests unchanged), `HmacHasher`; the locks in `SocietyService`, `ExpenseLock`, `NoticeLock`, `BillingLock`, `SocietyNotificationSettingsService`, `DuesReminderService`; `AddressChanges`, `LoginEmailChangeService`, `PersonLoginEmailService`, `PeopleAdminLimit`, `AddressProofs`; `application.yml`, server texts
- **Shared, web, phone:** `api/retry.ts`, `api/atOnce.ts`, texts in `en`, `hi`, `mr` (drafts, D-14), both `providers.tsx`, both `Loaded.tsx` and the screens with a load text of their own
- **Tests, new:** `PersonPlacesTest`, `CallerPlacesTest`, `CallerPlacesIT`, `OneCallerFloodIT`, `SocietyWaitsIT`, `FileTransferPlacesIT`, `retry.test.ts`, `atOnce.test.ts`, `refusedForAMoment.test.tsx` (web and phone), `requestsAtOnce.test.tsx` (phone), `web/e2e/many-tabs.spec.ts`
- Registry updated: yes. Settings: `README.md` "Limits for heavy requests", `.env.example`

## 5. Criteria: 21 of 21 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B107.1 | ✅ | `FileTransferPlacesIT.theFourthUploadIsRefusedBeforeItsBodyAndAnotherPersonIsServed` |
| AC-B107.2 | ✅ | `FileTransferPlacesIT.theNinthDownloadIsRefusedAndTheOthersAreServed` |
| AC-B107.3 | ✅ | `ProxyLimitsIT.slowFilesOfOnePersonLeavePlacesForTheOthers`, behind the real definition of the proxy |
| AC-B107.4 | ✅ | `FileTransferPlacesIT`: a streamed answer, one that fails later, a caller who goes away |
| AC-B107.5 | ✅ | `atOnce.test.ts`, `files.test.tsx`, `many-tabs.spec.ts` (a complaint with 11 pictures); both apps upload one file after the other (`useFileUploads`, `usePhotoUploads`, not changed) |
| AC-B107.6 | ✅ | `FileTransferPlacesIT.theLogNamesAPersonAgainAfterTenMinutes` |
| AC-B107.7 | ✅ | `FileTransferPlacesIT.anotherSpellingOfAnAddressGivesNoFile` |
| AC-B120.1, .2 | ✅ | `OneCallerFloodIT.nobodyElseWaitsForAConnection`: counts connections and waiting requests, no time |
| AC-B120.3 | ✅ | `CallerPlacesIT.theFifthToTheFiftiethWaitWithoutAConnectionAndTheNextIsRefusedAtOnce`, with every connection held by the test; `PersonPlacesTest` (the order) |
| AC-B120.4 | ✅ | `CallerPlacesIT.twoPersonsBehindOneAddressHaveTheirOwnAndTwoSessionsOfOnePersonShare` |
| AC-B120.5 | ✅ | `SocietyWaitsIT` for each lock; another society; a request that is refused leaves nothing |
| AC-B120.6 | ✅ | `CallerPlacesIT.everyEndGivesThePlaceBack`, `PersonPlacesTest` |
| AC-B120.7 | ✅ | `many-tabs.spec.ts` (web), `requestsAtOnce.test.tsx` (phone), section 7 |
| AC-B120.8 | ✅ | `CallerPlacesIT.theLogNamesACallerOnceInTenMinutesWithIdsOnly`, `CallerPlacesTest.refusalsAtTheSameMomentAreOneLineInTheLog` |
| AC-B120.9 | ✅ | `retry.test.ts`, `refusedForAMoment.test.tsx` in both apps; the renewal: `session.test.ts` ("a 429 on renewal does not sign out") |
| AC-B120.10 | ✅ | `StartupSettingsGuardTest` |
| AC-B119.1 | ✅ | `AdminLimitIT.manyRequestsAtOnceGoLittleOverTheLimit` |
| AC-B121.1 | ✅ | `FormerMailboxPlaceIT.refusalsWithoutAPlaceReachTheLimitOfTheAdmin`. As with B-094, refusals at the same moment can go slightly over the 50 |
| AC-B121.2 | ✅ | `FormerMailboxPlaceIT.anOwnChangeWithoutAPlaceNeedsANewStart` |
| AC-B121.3 | ✅ | `FormerMailboxPlaceIT.aRefusedChangeLeavesNothingBehind`, `ChangeEmailScreen.test.tsx` web and phone |

The caller without a valid login (expired, ended, damaged, another key, none) and the address that only the proxy names: `CallerPlacesIT.aTokenThatIsNotValidCountsForTheAddressAndNeverForThePerson`, `onlyTheProxySaysWhoTheCallerIs`.

## 6. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `FormerMailboxTesterIT.manyChangesAtOnce`, `FormerMailboxDaysTesterIT.ofManyChangesAtOnceOnlyThoseWithAPlaceAreMade`, `ResidentsTesterIT.manyFamilyMembersAddedAtOnceNeverPassTheLimitOfTwenty`, `MoneyTypesTesterIT.parallelPressesOfOneFlatSendOneReminder`, `AdminRefusalsTesterIT.refusedTriesAtTheSameMomentAreAllCounted`, `FlatPeopleTesterIT` (its requests) | They send more changes of one society at the same moment than may wait. Whoever is refused with `society-busy` presses again (`PressAgain`); what they expect at the end is the same | 16.1, bound 4 |
| `ComplaintPhotoUploadIT.tenAtTheSameMoment` | Ten uploads of one person at the same moment: whoever is refused with `file-transfers` presses again; all ten are stored, none twice, as before | 13.5 (1), D-36 |
| `FormerMailboxPlaceIT.aRefusedChangeLeavesNothingBehind`, `.aWrongCodeIsCountedAsBefore` | The own change is ended; the admin's try is counted | 16.8, D-50 |
| `ChangeEmailScreen.test.tsx` (web and phone), "no place for the message to the old mailbox" | The screen goes back to its first step instead of taking the same code again | 16.8, D-50 |

No figure was raised, no test was removed or switched off. One older test met a bound of one caller (three uploads); no older test met the 50 ordinary requests. Two of these tests were red only in CI, because it depends on the moment. So I ran the older tests that send many changes at once with one waiting place instead of three: every one that can meet the real bound is in the table.

**One caller alone can read `society-busy`, rarely:** four of his changes are at work, one holds the lock and three wait. When the first ends and the fifth arrives in the moment in which the lock changes hands, it is the one too many. Nothing is lost; he presses again.

**Two defects of my own, found and repaired.** The line in the log could be written more than once when refusals came at the same moment; I saw it in the log of a green CI run. The new test forces that moment and was red before.

**The other, found by an older test:** a change that was refused only because the society was busy used up its code. Repaired: nothing is used up (`FormerMailboxPlaceIT.aCodeIsNotUsedUpWhileTheSocietyIsBusy`).

## 7. Requests of the screens at the same moment
Phone, first wave of a cold screen with "who am I": dashboard 4, bills 3, flats 3, one flat 2, complaints 3, one complaint 2, my dues 2, profile 2. Web, highest number of one window: 4 ordinary requests and 4 files, the same in all three windows, none refused (`many-tabs.spec.ts`, here and in CI). The bound of the criterion is 15; four at work and 46 waiting hold for all of them.

## 8. Deviations from the design, and what it did not say
1. **T-7.4 and T-7.5 are one commit,** not two: the same filter and the same class, and I had lost the state in between.
2. The setting is `hsp.limits.society-waits.waiting`.
3. **Two more locks of a whole society** are counted: the settings of notifications and of the reminders. The design named four.
4. `NetworkHasher` is new, because `KeyedHasher` has one method and is used as a function.
5. The check "three quarters of the pool" refuses the start in staging and production only, like the other ranges.
6. The apps load pictures four at a time; screens with a text of their own say the words of the refusal.
7. After a refusal the answer is sent at once; without that the server first waited for the rest of a refused body.

## 9. Known limitations
- As 16.6: several persons together, many addresses without a login, and twice the figures with two servers.
- A family behind one address shares the places while nobody of them has a login; with a login each has his own.
- The first requests of an ended session take places of its own person until the login check has refused one.

## 10. Results
- **Local** (own copy, one test part at a time, more than 3 GB free before each): all new classes, and the older classes that send several requests at the same moment. Not a full run.
- **CI, the full run: 52549287632** (`c992488a`), green in all ten jobs. 1,796 unit tests; 453 + 873 + 461 + 657 = 2,444 integration tests, none failed, 2 skipped as before; 136 browser tests (54 + 42 + 40); shared 1,118, web 729, phone 474. The last commit changes one class of the backend, one unit test and documents; its run is the run of the newest commit.
- **Red on the way:** 52542738227: `MoneyTypesTesterIT` and `ComplaintPhotoUploadIT` met the new bounds (section 6), and my own browser test put too many pictures into a complaint. All three were test code.

| Job | Before (52523005410) | After the CI split (52527582685) | With all tasks (52549287632) |
|---|---|---|---|
| `backend` | 3:50 | 4:57 | 3:21 |
| `backend-integration-1` | **13:59** | 9:00 | 9:10 |
| `backend-integration-2` | 12:30 | 12:43 | 10:04 |
| `backend-integration-3` | 9:20 | 8:15 | 11:34 |
| `backend-integration-4` | none | 10:41 | 10:15 |
| `frontend` | 8:31 | 9:10 | 9:00 |
| `e2e-1` | 10:07 | 9:51 | 8:37 |
| `e2e-2` | **13:53** | 9:28 | 9:59 |
| `e2e-3` | none | 8:37 | 7:52 |
| `server` | 4:52 | 5:12 | 4:40 |

The limit is 13:00.

**Self-check list:** 1 viewers: Society Admin, Treasurer, resident and caller without a login in `OneCallerFloodIT`; no right changed. 2 traps of 16.10: sections 3 and 5. 3 deviations: section 8, none touches a right. 4 inputs: figures of the settings (`StartupSettingsGuardTest`), damaged tokens and spellings of addresses. 5 screens: no layout changed, the texts are checked in three languages; I did not look at 390 and 1280 px by eye. 6 nothing weakened: section 6. 7 clean push: section 10.

# Batch 7, run 7b (B-065 with V39, B-084, B-069)
**Date:** 2026-12-29 · **Round:** step 8, run 7b · **Design:** `02-design.md` 5.6, 8.3, 13.7 rows 3, 8 and 13 · **Commits:** `9bf460fe` (B-065), `e30bfa55` (B-084), `37c3466e` (B-069), `4dd1b95c` (release note, balance of the CI parts), and the last one with these notes

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] T-7.1 (B-065): `FileScanner` with two implementations, V39, guard of the settings, check at the start, audit row, texts, image, compose profile `scan`, memory measured
- [x] T-7.2 (B-084) · [x] T-7.3 (B-069)

## 2. How it works now
- **A PDF is stored only after the answer "nothing found" to the whole file.** Everything else is "not available": no connection within 2 seconds, no answer within 30, a service that ends half way, an error, nonsense, half an answer, two answers, an answer before the file was sent. Then the person reads that PDFs cannot be checked at the moment, and nothing is stored. The table is the second guard: from V39 on it takes no PDF without a clean check.
- **The check runs outside a transaction and without a database connection.** It keeps the turn of the person and one of his three places.
- **The service** (ClamAV 1.4.7, fetched by digest) runs with the profile `scan`, without a port outside, in a network with the application only. When its program ends, the container ends and starts again. New signatures at the start and every 6 hours.
- **Without a way out for the service** it goes on with the signatures it has. HSP does not notice it: a PDF with a newer virus is then stored as clean. Only the log of the service says that the signatures are old. README, "Virus check of PDFs".
- B-084: the reason `TOOK_TOO_LONG`. The phone keeps the small copy, so "Try again" sends it again. The sixth such picture in an hour reads the text of the limit.
- B-069: the place of a file is its place in the list that was sent.

## 3. Memory of the scan service
| | On this computer (limit 2,048 MB, no swap) | In CI, inside the server definition |
|---|---|---|
| At rest | 949 MB | 1,015 and 1,026 MB after the checks (two runs) |
| 40 files of 4.9 MB at once | 1,144 MB, 2.0 s for all | not run |
| New signatures fetched, tried and loaded (highest) | 1,764 MB | 1,731 and 1,542 MB |

No stop for lack of memory. 2,048 MB of the design is enough and stays. A PDF waits about 20 seconds while new signatures are loaded. The signatures grow with the years.

## 4. Files
- **Backend, new:** `common/storage/FileScanner`, `internal/ClamAvScanner`, `EicarStubScanner`, `FileScannerConfig`; `V39__file_scan.sql`
- **Backend, changed:** `FileStorageService`, `FileRefusal`, `AttachResult`, `FilePolicy` (a comment), `StoredFile`, `StorageProperties`, `StorageStartupCheck`, `ImageCleaner`, `StartupSettingsGuard`, `ErrorCode`, `AuditAction`, settings and texts
- **Shared, web, phone:** `format/files.ts`, texts in `en`, `hi`, `mr` (drafts, D-14), `usePhotoUploads.ts`
- **Server and CI:** `infra/server/compose.yaml`, `clamav/clamd.conf`, `clamav/freshclam.conf`, `.env.example`, `.env.smoke`, `smoke.sh`, `ci-images.sh`, `ci.yml`, `it-part-4.txt`
- **Tests, new:** `ClamAvScannerTest`, `ClamAvScannerIT` (the real service), `FileScanIT`, `PictureTimeLimitIT`, `ScriptedScanner`
- Registry updated: yes. ADR-017 has a dated note. The addresses and the generated types of the API did not change; there are two new reasons of `FILE_REFUSED` and one new code

## 5. Criteria: 12 of 12 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B065.1 | ✅ | `FileScanIT.aCleanPdfIsCheckedAndStored` (notices and expenses), `ClamAvScannerIT` (real service, also 5 MB), `smoke.sh` (through the proxy) |
| AC-B065.2 | ✅ | `FileScanIT.anInfectedPdfLeavesOnlyARecord` (three languages, nothing in the table or the store), `ClamAvScannerIT`, `smoke.sh`, `files.test.ts`, `NoticeFormScreen.test.tsx` |
| AC-B065.3 | ✅ | `FileScanIT.withoutTheScanServiceNoPdfButPictures`, `ClamAvScannerIT` (service stopped), `ClamAvScannerTest` (every way to fail), `smoke.sh` |
| AC-B065.4 | ✅ | `FileScanIT.anInfectedPdfLeavesOnlyARecord` |
| AC-B065.5 | ✅ | `FileScanIT.aResidentAttachesNoPdfAnywhere`: owner, family member, tenant at all three addresses |
| AC-B065.6 | ✅ | The tries in `FileScanIT`; `StoredFileSchemaIT.theDatabaseTakesNoPdfWithoutACleanCheck`; an old PDF: `FileScanIT.aPdfFromBeforeTheCheckStays` |
| AC-B084.1 | ✅ | `PictureTimeLimitIT` (a manager and a resident), `HeavyPictureLimitIT` |
| AC-B084.2 | ✅ | `PictureTimeLimitIT` and `files.test.ts` in three languages, `FileUpload.test.tsx` (web), `usePhotoUploads.test.ts` (phone) |
| AC-B084.3 | ✅ | `PictureTimeLimitIT`: tries counted, the sixth reads the limit, a broken picture keeps its reason |
| AC-B069.1 | ✅ | `NoticeFilesIT.theFilesStandInTheOrderOfTheForm` (committee and resident); web and phone show the list as the API gives it |
| AC-B069.2 | ✅ | `ExpenseFilesIT.theFilesStandInTheOrderOfTheForm`, `FileStorageServiceIT.everyOrderCanBeSaved` |
| AC-B069.3 | ✅ | Both tests above |

**Slow scans keep nobody else away:** `FileScanIT.slowScansHoldNoConnectionAndNobodyElse`. Five more people than the pool has connections wait for a scan at the same moment; no connection is in use, and others of the same and of another society upload pictures and PDFs and read. It counts connections, not time.

## 6. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `HealthAndFlywayIT`, `StoredFileSchemaIT` (list of columns), `TestImagesTest`, `ProxyDefinitionTest` (list of services) | They know V39, two columns, one image, one service | 5.6, 13.7 row 13 |
| `StoredFileSchemaIT`, `ExpenseExportIT` | PDFs that the test writes into the table itself have a clean check | V39 |
| `StartupSettingsGuardTest`, `ProductionLikeConfig` | The good settings name a scan service | 5.6 |
| `HeavyPictureLimitIT`, `ImageCleanerTest` (time limit only) | `TOOK_TOO_LONG` instead of `UNREADABLE` | AC-B084.1 |
| `NoticeFilesIT.aChangeOfTheFilesIsAContentChange`, `ExpenseChangeIT.removedFile`, `FileStorageServiceIT.aSaveSetsExactlyTheseFilesInThisOrder` (new name) | The order of the form | AC-B069.1 to .3 |

No test was removed, switched off or loosened. `FileStorageFaultIT`, `S3ObjectStoreIT`, `UploadTriesSupport` and `StorageStartupCheckIT` only build the changed classes.

## 7. Deviations from the design, and what it did not say
1. **The service has a network of its own** with the application, not the internal one (13.7 row 8): it must fetch signatures, and the internal network has no way out.
2. **`AlertExceedsMax yes`:** a file that ClamAV could not read to its end counts as a find. By default it would answer "nothing found".
3. **The check in V39 knows the moment of the migration.** A check that skips old rows (`NOT VALID`) would refuse every later change of an old PDF, also taking it away.
4. **A file that is only taken away leaves the numbers of the others as they are;** their order is the same. An older test holds that for "remove this file", which sends no form. The numbers are used in the names of downloads.
5. **Another order alone counts as a change of the files** (the notice shows "changed"). No screen can do that without taking a file away first.
6. **A small defect repaired on the way:** too many files at the same moment said "too many files in one hour" in the upload forms. They say the words of that refusal now.
7. In the server definition the application does not wait for the service at the start.

8. **A changed order always finds a free place.** Every policy allows at most 5 files (notices and expenses 5, complaints 3, answers 2), and files that were taken away are out of the unique index before the others move, so at least 15 of the 20 places are free.

## 8. Known limitations and open points
- **The number of scans at the same moment has no limit of its own.** One person has one at a time, and the proxy lets 40 uploads in; ClamAV works on 10 and lets the others wait. **Proposal, not built:** at most 3 at once for one society and 10 on a server, the next one reads "cannot be checked at the moment". A figure for the architect: B-123.
- **Two texts of F-008 are not true any more** (AC-3.10 and AC-9.6, `notices.files.pdfWarning` and `pdfNote`: HSP does not check PDFs). I left them, because their words belong to the product owner. B-124.
- A PDF locked with a password cannot be looked into. Stored PDFs are not checked again (B-109).
- The second PDF of a person waits 5 seconds for the first; after that he reads "cannot be saved right now" (`UploadTurns`, not changed).
- Nobody is warned when the signatures are old or the service is away for long, except in the logs: B-125.

## 9. Results
- **Local** (own copy, one part at a time, more than 3 GB free before each): all new classes and the classes around files, notices, expenses, complaint photos and migrations; the real service once, not beside another part. **Not a full run:** not enough memory beside the installation of the product owner. CI is the full run.
- **CI, the full run: 52568935558** (`4dd1b95c`, all code of this run), green in all ten jobs. 1,831 unit tests; 453 + 695 + 461 + 852 = 2,461 integration tests, none failed, 2 skipped as before; 136 browser tests (54 + 42 + 40); shared 1,122, web 734, phone 475. The last commit changes documents only; its run is the run of the newest commit.
- **CI 52565642233** (`9bf460fe`, B-065 alone) was green too. Part 2 took 12:12 there, so the tests of the flats moved to part 4.

| Job | Run 7a (52549287632) | B-065 (52565642233) | All tasks (52568935558) |
|---|---|---|---|
| `backend` | 3:21 | 4:47 | 5:02 |
| `backend-integration-1` | 9:10 | 9:00 | 6:24 |
| `backend-integration-2` | 10:04 | 12:12 | 10:33 |
| `backend-integration-3` | 11:34 | 10:20 | 11:20 |
| `backend-integration-4` | 10:15 | 8:33 | 8:12 |
| `frontend` | 9:00 | 7:43 | 7:36 |
| `e2e-1` | 8:37 | 11:01 | 8:21 |
| `e2e-2` | 9:59 | 10:29 | 9:52 |
| `e2e-3` | 7:52 | 7:04 | 9:25 |
| `server` | 4:40 | 4:30 | 4:17 |

The limit is 13:00.

**Self-check list:** 1 viewers: manager, treasurer, owner, family member, tenant, another society (`FileScanIT`, `NoticeFilesIT`); who may see a file did not change; a former resident and an owner with a since date only in the older tests. 2 traps: 13.7 rows 3, 8, 13 in sections 2, 5 and 6. 3 deviations: section 7, none touches a right. 4 inputs: every kind of wrong answer of the service, hostile files. 5 screens: no layout changed, texts checked in three languages; I did not look at 390 and 1280 px by eye. 6 nothing weakened: section 6. 7 clean push: the run above.

# Batch 8 (B-082, B-083, B-085, B-044 with V40, B-102, B-106, B-122)
**Date:** 2026-12-30 · **Round:** step 8, batch 8 · **Design:** `02-design.md` 4, 5.7, 13.4, 13.6, 13.7 rows 9, 10, 13, 15, 17 and 26, 16.9 · **Commits:** `9854de3b` (B-082), `926ec36d` (B-083), `ef3fe746` (B-085), `0804bbc5` (B-044), `6ee76eff` (B-102), `0ce0b793` (B-106 and B-122), and the last one with these notes

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] T-8.1 (B-082) · [x] T-8.2 (B-083) · [x] T-8.3 (B-085)
- [x] T-8.4 (B-044): `DataCipher`, V40, the step for old rows, `rekey-data`, the guard, the server definition
- [x] T-8.5 (B-102) · [x] T-8.6 (B-106, B-122)

## 2. How it works now
- **Excel (B-082):** a typed text that looks like a character code of the format is written so that Excel shows what was typed. The quote prefix is decided by the typed text. Every file goes through this one place.
- **Time limit of an export (B-083):** both ends are caught, the time-out of the transaction and a statement the database cancelled. The answer is `422 EXPORT_TOOK_TOO_LONG` with a text of its own; the try is counted after the roll-back with the hook of B-094 (`HspException.recordAfterRollback`).
- **Flat export (B-085):** it goes through `ExportGate.guard`. Who may make it, its content and its audit row stay.
- **Push tokens (B-044):** AES-256-GCM of the JDK with a random nonce for each value, so two equal tokens never look equal. Table, column and id of the row are bound in, so a value copied to another row does not open. Beside each value stands the number of its key. A token is found by its keyed hash, as before.
  - **Rows from before V40** work before the step and after it. The step runs at the start of the application and once an hour, 200 rows in one transaction, one server at a time. A stop loses nothing; the next run goes on. A row that a phone is just registering anew is passed over, never waited for.
  - **A wrong key** (the number is known, the key opens none of the stored tokens) refuses the start and changes nothing. **A missing key** does not stop the server: one line in the log says how many phones get no push and which number is missing; the rows stay, and the phone works again with the key or when its app registers again.
  - **`rekey-data`** writes every token with the current key, prints counts only, says what stays and why, ends with 0 or 2, and leaves an audit row of `operator` with counts.
- **Secrets (B-102):** staging, production and a start without a profile refuse two equal secrets of the four and every value that a file of the repository publishes. Published values begin with one of two markers; a test reads the files and tries each value it finds.
- **The step `migrate` (B-106):** a database that has V13 is checked in full before anything is changed ("NOT DONE. Nothing was changed."). A fault that shows only afterwards names the version and says "NOT READY". Both end with 2.

## 3. Files
- **Backend, new:** `common/security/DataCipher`, `DataKeys`; `notification/device/PushTokenEncryption`, `notification/api/DeviceTokenKeys`; `common/export/TimeLimitReached`; `common/tenancy/MigrationRefusedException`; `V40__push_token_cipher.sql`
- **Backend, changed:** `SpreadsheetWriter`, `ExportGate`, `ExportKind`, `ExportTries`, `FlatExportService`, `DeviceStore`, `DeviceRegistrationService`, `PushChannelSender`, `StartupSettingsGuard`, `DatabaseStart`, `MigrateCommand`, `SetupCommand`, `HspApplication`, `ErrorCode`, `AuditAction`, settings and texts
- **Shared, web:** `format/files.ts`, texts in `en`, `hi`, `mr` (drafts, D-14), `FlatsListScreen.tsx`. The phone has no export
- **Server and CI:** `infra/server/compose.yaml`, `.env.example`, `.env.smoke`, `smoke.sh`; `.env.example` (a comment); `it-part-1.txt`, `it-part-3.txt`
- **Tests, new:** `DataCipherTest`, `PushTokenCipherIT`, `ExportTimeLimitIT`, `FlatExportGateIT`; helpers `DeviceTokens`, `RefusalRecords`
- Registry updated: yes. ADR-012 and ADR-016 have a dated note

## 4. Criteria: 20 of 20 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B082.1 | ✅ | `SpreadsheetSecurityTest.sec1_aTypedCharacterCodeStaysTheTypedText`, `aLongTextFullOfCodesStillFitsIntoACell`. Read back with the library, not with the program Excel |
| AC-B082.2 | ✅ | `ReportSecurityIT.sec1_typedCharacterCodesStayTheTypedTextInTheFiles` (payments, expenses, dues), `FlatExportIT.aTypedCharacterCodeStaysTheTypedText` |
| AC-B082.3 | ✅ | README, "Exports", "Excel, not CSV" |
| AC-B083.1 | ✅ | `ExportGateSecurityIT.sec2_aFileOverTheTimeLimitHasItsOwnAnswerAndIsCounted`, `ExportTimeLimitIT` (both ends, real addresses) |
| AC-B083.2 | ✅ | The same two |
| AC-B083.3 | ✅ | `ExportTimeLimitIT`, `files.test.ts` (three languages), `FlatsListScreen.test.tsx` |
| AC-B085.1, .2 | ✅ | `FlatExportGateIT`, `FlatsListScreen.test.tsx` |
| AC-B085.3 | ✅ | `FlatExportGateIT`; `FlatExportIT`, `FlatPermissionMatrixIT`, `ImportExportTesterIT`, `SecurityImportExportIT` unchanged and green |
| AC-B044.1 | ✅ | `PushTokenCipherIT.theDatabaseHoldsNoToken` (as the owner and as the application role), `aTokenCopiedToAnotherRowGetsNothing`; `DataCipherTest` |
| AC-B044.2 | ✅ | `PushTokenCipherIT.aPhoneFromBeforeTheChangeStillGetsItsPush`, `aRowFromBeforeIsFoundAgain`, `aStopInTheMiddleLosesNothing`, `twoServersAtOnce`; `MigrationStepIT.aPhoneFromBeforeV40IsEncryptedAtTheFirstStart` (from V39, a real start) |
| AC-B044.3 | ✅ | `StartupSettingsGuardTest` (missing, short, long, no base64, local value, wrong number), `PushTokenCipherIT.aWrongKeyStopsTheStart`, `aMissingKeyIsSaidAndNothingIsDeleted`; `smoke.sh` |
| AC-B044.4 | ✅ | `NoSecretAnywhereIT.noPushTokenIsLeftBehind` (every logger at TRACE, answers, tables, the key too), `NotificationSlicesBDTesterIT`, `OperatorCommandIT.rekeyDataWritesTheTokensWithTheNewKey` (output of the command) |
| AC-B102.1 | ✅ | `StartupSettingsGuardTest.noTwoSecretsAreEqual`: all six pairs in staging, production and without a profile |
| AC-B102.2 | ✅ | `StartupSettingsGuardTest.noSecretIsAPublishedValue` |
| AC-B102.3 | ✅ | The same test (profile `dev`), the browser tests of CI (start with the values of `.env.example`), `smoke.sh` |
| AC-B106.1 | ✅ | `MigrationStepIT.aRoleWithTooManyRightsIsRefusedBeforeTheMigration` |
| AC-B106.2 | ✅ | `MigrationStepIT.aFaultThatShowsAfterTheMigrationNamesTheVersion` (empty, and at V12) |
| AC-B106.3 | ✅ | README, "A new version" |
| AC-B122.1 | ✅ | `SetupCommandWordsTest` |

## 5. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `SpreadsheetSecurityTest.sec1_aTypedCharacterCodeStaysTheTypedText` (was `knownGap_sec1_aCodeForACharacterIsReadAsTheCharacterAndHasNoQuotePrefix`) | Turned round | AC-B082.2 |
| `ReportSecurityIT.sec1_typedCharacterCodesStayTheTypedTextInTheFiles` (was `knownGap_sec1_theRemarkOfAPaymentAsAnExcelProgramReadsIt`) | Turned round, more files | AC-B082.2 |
| `ExportGateSecurityIT.sec2_aFileOverTheTimeLimitHasItsOwnAnswerAndIsCounted` (was `knownGap_sec2_aFileOverTheTimeLimitIsAServerErrorAndIsNotCounted`) | Turned round | AC-B083.2 |
| `DeviceRegistrationIT.registers` and its two helpers; `NotificationSlicesBDTesterIT` (2 places) | The readable column is empty; the token is read with the key and found by its hash | AC-B044.1 |
| `HealthAndFlywayIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules` | They know V40, one narrow function with one caller, and the class that works inside each society in turn | 13.7 row 13 |
| `NoSecretAnywhereIT` | It searches `device_registration` too | AC-B044.4 |
| `StartupSettingsGuardTest` | The good settings have a data key; the words for a published value: "has a value that the repository publishes" instead of "has the published local value" | AC-B044.3, AC-B102.2 |
| `ProductionLikeConfig` | A data key with a number of its own, because its classes share a database with the test profile | 13.7 row 9 |
| `SetupCommandWordsTest.everyReasonOfAMailHasPlainWords` (was `anyOtherReasonByItsWordAlone`) | `PROVIDER_BUSY` and `SOCIETY_EMAIL_LIMIT` have plain words now | AC-B122.1 |
| `OperatorCommandIT`, `LimitRows` | Build the changed classes only | none |

Web, phone, shared: no older test changed; `files.test.ts` and `FlatsListScreen.test.tsx` have new cases. No test was removed, switched off or loosened.

## 6. Deviations from the design, and what it did not say
1. **One narrow function more:** `hsp_rls.push_token_keys()` (society, number of the key, count). Row-level security lets the application see no other society, so the step could not know where work is. No id of a person or phone and no token. Dated note in ADR-012, for the review at the next gate.
2. **A missing former key does not stop the start;** the design is silent. Stopping the whole server for some pushes is worse, and nothing is lost. A wrong key under a known number does stop it, because new tokens would get a number that has two keys.
3. **The local value of the data key is allowed in the profile `dev`,** as design 5.7 says; the token secret and the hash key are refused there as before.
4. **The yearly report and the dues read the second text of B-083** (without "choose a shorter period"), like the flat export: they have no shorter period to choose.
5. **Words for five more reasons of a mail** (`PROVIDER_BUSY`, `SOCIETY_EMAIL_LIMIT`, `HELD_FOR_NEXT_DAY`, `NO_CONFIRMED_EMAIL`, `PERSON_NOT_ACTIVE`): AC-B122.1 asks for words for every reason, the design names one. For review with D-52.
6. **"Nothing was changed." also stands in the line when the older check before the migrations refuses,** because it is as true there.
7. A row in the running step is passed over when it is locked. `rekey-data` looks again up to three times and says `IN_USE` if something is left.

## 7. Known limitations and open points
- The readable column stays empty in the table until a later release drops it: **B-126**, Phase 2 (design 11.3).
- Backups from before V40 and deleted row versions in the files of the database still hold readable tokens until they are gone (README, "The data key").
- Whoever has the settings of the server and the database can read the tokens. That is the limit of this protection.
- An `HSP_DATA_KEY=` that is empty in a local `.env` stops the local start with "HSP_DATA_KEY is required"; leave the line out.

## 8. Results
- **Local** (own copy, one run at a time, more than 3 GB free before each): all new and changed classes and the classes around exports, flats, devices, notifications, row-level security, migrations and operator commands; the guard rails, format, lint and type check. **Not a full run:** not enough memory beside the installation of the product owner. `smoke.sh` ran in CI only. CI is the full run.
- **CI, the full run: 52596126051** (`0ce0b793`, all code of this batch), green in all ten jobs. 1,851 unit tests; 532 + 667 + 426 + 857 = 2,482 integration tests, none failed, 2 skipped as before; 136 browser tests (54 + 42 + 40); shared 1,122, web 738, phone 475. The last commit changes documents only; its run is the run of the newest commit.
- The tests of `com.hsp.server` (from part 3) and `com.hsp.setup` (from part 2) run in part 1 now.
- **The secret scan was run before the push.** It took invented data keys for real ones, so three commits that were not pushed yet were made again with values that show what they are. Nothing that was pushed was changed.

| Job | Batch 7 (52568935558) | Batch 8 (52596126051) |
|---|---|---|
| `backend` | 5:02 | 3:49 |
| `backend-integration-1` | 6:24 | 8:35 |
| `backend-integration-2` | 10:33 | 5:29 |
| `backend-integration-3` | 11:20 | 7:43 |
| `backend-integration-4` | 8:12 | 6:48 |
| `frontend` | 7:36 | 4:01 |
| `e2e-1` | 8:21 | 7:11 |
| `e2e-2` | 9:52 | 5:59 |
| `e2e-3` | 7:52 | 5:46 |
| `server` | 4:40 | 4:03 |

The limit is 13:00.

**Self-check list:** 1 viewers: the flat export by every role (`FlatPermissionMatrixIT`, `FlatExportGateIT`); no right changed; no person sees a token. 2 traps of the design (13.7 rows 9, 10, 13, 15, 17, 26): sections 2, 4 and 5. 3 deviations: section 6, none gives a person more to see; the narrow function gives counts to the application only. 4 inputs: numbers and keys of the settings (`1e2`, 0, too large, no base64), codes and long texts in Excel. 5 screens: no layout changed, one more message on the flat list, its text checked in three languages; I did not look at 390 and 1280 px by eye. 6 nothing weakened: section 5. 7 clean push: format, lint and type check green, CI 52596126051.

# Batch 9 (B-067, B-074 with V41, B-075, B-076, B-077, B-072, B-105, B-118)
**Date:** 2026-12-30 · **Round:** step 8, batch 9 · **Design:** `02-design.md` 4, 5.8, 13.3, 13.7 rows 13, 14, 16, 17, 19 and 25, 16.9 · **Commits:** `331d02c9` (B-067), `6c0d7ce6` (B-074), `6d6eab91` (B-075), `e399e6fe` (B-076), `484745f3` (B-077 and B-072), `9b9e5a48` (B-105 and B-118), `bc1dc5de` (the test of B-075), and the last one with these notes

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] T-9.1 (B-067) · [x] T-9.2 (B-074, V41) · [x] T-9.3 (B-075)
- [x] T-9.4 (B-076) · [x] T-9.5 (B-077, B-072) · [x] T-9.6 (B-105, B-118)

## 2. How it works now
- **Notices (B-067, default D-3 and D-22):** `NoticePublishLimits` counts under `NoticeLock` the normal notices published in the last 24 hours, against `hsp.notice.normal-per-day` (20, allowed 1 to 200; `HSP_NOTICE_NORMAL_PER_DAY`). The refusal is `409 NOTICE_LIMIT` with the figure and the time from which the next one is possible; the notice stays a draft. Publishing is the **only** step of a notice that makes an Inbox item for every reader: a change, a pin and a withdrawal send nothing, so nothing else counts. A withdrawn notice keeps its place. Urgent ones have their own 3.
- **Place of a complaint (B-074, default D-9):** a removal like the others, with the kind `PLACE`. The details say "Common area (Removed by the committee on <date>)", to the raiser and to the handlers; a list says "Common area". The raiser never reads why or who. The hint stands at the reason field of every removal dialog and is read out with the field.
- **What stays after a removal (B-075):** the value that was made from the text is replaced by a random one, for every kind of text. The request key stays, so the same request sent again is refused (`COMPLAINT_ALREADY_SAVED`), makes no entry and brings nothing back. "Work given to" has no removal of its own: the Committee writes something else or nothing, and the text before is gone in the same way.
- **Steps with a message (B-076, default D-4 and D-23):** `ComplaintRules.NOTIFYING_HANDLER_KINDS` (assigned, started, resolved, opened again, reply). `ComplaintNotifications.sends` answers for one step; the notifier and the limit both ask it. The limit stands in `ComplaintSteps.save`, which every step goes through, under the lock of the complaint: `429 COMPLAINT_UPDATE_RATE` with `retryAfterSeconds`; the whole step is rolled back.
- **Texts (B-077, B-072, B-105, B-118):** as the design words them. `NotificationTypeDefinition.pluralBy("count")` with `<key>.one`. A refused file names only the kinds its place accepts (`FileRefusal.at`). `RATE_LIMITED_REQUESTS` names the wait that is really left.

## 3. The places where a copy of a removed text could stay (B-074, B-075)
Kinds: title, description, place, comment of the resident, reply, internal note, resolution note, reason (not solved, opened again, withdrawn), text of a rating (with the confirmation, alone), "Work given to" (changed, emptied). One test runs for each of these 14 ways: `ComplaintRemovedTextIT.isNowhereAnyMore`, called "each kind" here.

| Place | Finding | Test |
|---|---|---|
| Tables `complaint`, `complaint_entry` | The text is deleted | Each kind: every column of every table of the database is searched |
| Value made from the request (complaint and entry) | Replaced by a random value | Each kind; `theOtherTextsKeepTheirs` (the others keep theirs) |
| Removals from before V41 | V41 does the same for them; who, when, what and why stay | `MigrationStepIT.removalsFromBeforeV41StayAsTheyWere` |
| Statistics that the database keeps about a column | V41 empties them for these columns and keeps none any more | `ComplaintSchemaIT.noSampleOfAText` |
| Search | The text for the search is made from title and description only and changes with them; the place was never in it | Each kind (search of both lists); `ComplaintSchemaIT.aRemovedTextIsNotInTheSearchAnyMore` |
| Lists and details, resident and handler | Nothing; the details say that something was removed | Each kind; `ComplaintTextRemovalIT.thePlace`, `titleAndDescription`, `theTextOfAnEntry` |
| History | The entry stays with "removed"; the line of the removal names the kind and the reason | The same |
| Messages: waiting, sent, stored in the Inbox, pushes | Never held a text a person wrote, only number, category and event | Each kind (messages made before and after); `ComplaintMessageContentIT` |
| Mails | No type about a complaint has a mail | `ComplaintNotificationTypes` (Inbox and push only) |
| Exports and reports | Hold figures of complaints, no texts | Read in the code: `ComplaintFigures` is the only door |
| Audit rows | The kind and the reason, never the text | Each kind; `ComplaintTextRemovalIT.thePlace` |
| Log | Nothing | Each kind; `ComplaintLogIT` |
| Web and phone | Answers are kept in the memory of the open app only, never on the disk | `noOtherStorage.test.ts` (phone); web: read in the code |

**Reads of the place found:** `HandlerComplaintListItem`, `HandlerComplaintView`, `ResidentComplaintListItem`, `ResidentComplaintView`, the comparison of the raise request, and `complaintAbout` in shared (both lists and both details, web and phone).

**Who:** only a handler of the society removes (403 for the raiser and a neighbour, 404 for a handler of another society). Only the raiser and the handlers see the line "Removed by the committee"; a neighbour and another society get 404 for the complaint (`ComplaintTextRemovalIT.whoTakesThePlaceAway`).
**At the same moment:** one removes and the same request comes again (`theSameRequestAtTheSameMoment`, each kind); one removes and another changes the complaint (`aChangeAtTheSameMomentBringsNothingBack`).
**What cannot be taken back, plainly:** what somebody has read or copied, or has on a screen that is open; what the files and backups of the database hold from before, until they are overwritten or deleted. A backup that is restored brings the text back: take it away again.

## 4. Files
- **Backend, new:** `notice/service/NoticePublishLimits`; `V41__complaint_place_removal.sql`
- **Backend, changed:** `NoticeCommandService`, `NoticeQueryService`, `NoticeRepository`; `Complaint`, `ComplaintEntry`, `RemovedKind`, `ComplaintEntryRepository`, `ComplaintSteps`, `ComplaintHandlerService`, `ComplaintRemovalService`, `ComplaintNotifications`, `ComplaintNotificationTypes`, `ComplaintRules`, the two views and the form of a removal; `RequestKeys`, `ErrorCode`, `FileRefusal`, `FileStorageService`; `NotificationTypeDefinition`, `TemplateCatalogue`, `TemplateRenderer`; settings and texts
- **Shared, web:** `api/notices.ts`, `api/complaints.ts`, `format/complaints.ts`, the contract (`placeRemovedAt`, the target `PLACE`), texts in `en`, `hi`, `mr` (drafts, D-14), `HandlerView.tsx`. The phone removes no texts of complaints; it shows what is removed
- **Tests, new:** `NoticeLimitIT`, `NoticePublishLimitsTest`, `ComplaintRemovedTextIT`, `ComplaintUpdateLimitIT`, `TemplateVariantTest`, `LimitTextsTest`
- README (the setting of the notices); registry updated: yes

## 5. Criteria: 25 of 25 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B067.1 | ✅ | `NoticeLimitIT.theTwentyFirstIsRefusedAndStaysADraft` (with the edge of the 24 hours); `NoticeFormScreen.test.tsx` (what was typed stays) |
| AC-B067.2 | ✅ | `NoticeLimitIT.oneOfManyTakesTheLastPlace` (8 presses of two managers) |
| AC-B067.3 | ✅ | `NoticeLimitIT.urgentNoticesHaveTheirOwnPlaces` |
| AC-B067.4 | ✅ | `NoticePublishLimitsTest`, `notices.test.ts` |
| AC-B074.1 | ✅ | `ComplaintTextRemovalIT.thePlace`, `ComplaintScreen.handler.test.tsx`, `ComplaintScreen.resident.test.tsx` (web and phone), `format/complaints.test.ts` |
| AC-B074.2 | ✅ | `ComplaintRemovedTextIT` (PLACE), `ComplaintTextRemovalIT.thePlace` |
| AC-B074.3 | ✅ | `ComplaintScreen.handler.test.tsx`, "taking away a text or a photo": title, description, place, rating, comment, photo |
| AC-B074.4 | ✅ | `ComplaintTextRemovalIT.whoTakesThePlaceAway`, `thePlace`; `MigrationStepIT.removalsFromBeforeV41StayAsTheyWere` |
| AC-B075.1, .2, .3 | ✅ | `ComplaintRemovedTextIT`, each kind; section 3 |
| AC-B076.1 | ✅ | `ComplaintUpdateLimitIT.theEleventhIsRefused`, `oneHourAfterTheFirst`, `oneOfManyTakesTheLastPlace` (8 handlers) |
| AC-B076.2 | ✅ | `ComplaintUpdateLimitIT.whatSendsNothingOrIsNotOfAHandlerStillWorks`, `everyKindSendsExactlyWhenItIsInTheList` |
| AC-B076.3 | ✅ | The same, and `theStepsOfTheRaiserAreNotCounted`. That a step of HSP itself is not counted: the count reads steps of handlers only (read in the code) |
| AC-B076.4 | ✅ | `ComplaintUpdateLimitIT.oneHourAfterTheFirst`, `complaints.test.ts`; web and phone keep the note that was typed |
| AC-B077.1 to .3 | ✅ | `ComplaintEntryPhotoIT`, `ComplaintEntryIT`, `LimitTextsTest`, `complaints.test.ts` (three languages) |
| AC-B072.1 to .3 | ✅ | `ComplaintTemplatesTest.theEnglishTexts`, `TemplateVariantTest`, `ComplaintHeldPushIT` |
| AC-B072.4 | ✅ | `ComplaintPhotoUploadIT.refusedByContent`, `LimitTextsTest` |
| AC-B105.1, .2 | ✅ | `describeError.test.ts` (9 minutes, 50 minutes, 40 seconds, three languages); `LimitTextsTest.onlyAWaitOfOneMinuteIsCalledAMinute` |
| AC-B118.1 | ✅ | `describeError.test.ts`, `LimitTextsTest`, `ChangeEmailScreen.test.tsx` (web and phone) |

## 6. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `ComplaintTesterIT.theSameFormAgainDoesNotBringARemovedTextBack` | The same form or comment sent again after the removal is refused (409); before, it was answered with the complaint (200) | AC-B075.3, design 5.8 |
| `ComplaintTextRemovalIT.whatCannotBeTakenAway` | `PLACE` is a valid target now; the wrong value in the list is `Place` | B-074 |
| `ResidentViewShapeTest` | The raiser gets one field more: `placeRemovedAt` | AC-B074.1 |
| `HealthAndFlywayIT` | Knows V41 | 13.7 row 13 |
| `ComplaintHeldPushIT` (2 places) | "1 complaint is past its target date" | AC-B072.1 |
| `ComplaintEntryIT`, `ComplaintEntryPhotoIT` | The texts of the two limits | AC-B077.1, .2 |
| `ComplaintPhotoUploadIT.refusedByContent` | Checks the text too | AC-B072.4 |
| `RequestLimitIT`, `ReadsLimitIT`; shared `describeError.test.ts`, `files.test.ts` | The text of the request limit | 13.3 |
| Shared `describeError.test.ts`; `ChangeEmailScreen.test.tsx` (web and phone) | The text of `account-mail`; the test in three languages compares the whole text now | AC-B118.1 |
| Web `ComplaintScreen.handler.test.tsx`, `ComplaintScreen.resident.test.tsx`; phone `ComplaintScreen.resident.test.tsx` | The complaint of the test has a place; new checks, no old one changed | AC-B074.1, .3 |
| `NoticeTimingIT` | **Test data, no expectation:** its 2,000 notices are two hours apart instead of one, else the society is at its limit and cannot publish | B-067 |

No test was removed, switched off or loosened.

## 7. Deviations from the design, and what it did not say
1. **V41 also cleans what was taken away before it** (the values made from those texts) **and the statistics of the database.** The design names new removals only; AC-B075.1 says "nothing that stays".
2. **The place in a list:** "Common area", without "removed". The list has no time of the removal; the details have it.
3. **B-076, a step without anybody to tell is not counted:** a handler who takes the complaint himself, or works on his own complaint. The design counts by kind; AC-B076.1 says "that each sent a message".
4. **B-076, replies count one by one,** although several replies in ten minutes are one message. So a handler can be refused after ten quick replies. The design counts entries; for the product owner with D-4.
5. `ComplaintSteps.save` holds the limit, not each step, so a later step cannot forget it.
6. A type with `pluralBy` whose text for one uses an unknown Placeholder stops the start, like every other Template.

## 8. Known limitations and open points
- Section 3, "What cannot be taken back". The dialog says that a removal cannot be undone; it does not speak of copies already read, and the design does not ask for it.
- Old notices and the other forms with a request key (payments, charges, expenses, notices) keep the value made from their content. They have no removal of a text, so B-075 does not name them.
- The screens were checked by component tests and the browser tests of CI. **Nobody looked by eye** at the new button and hint at 390 and 1280 px in Hindi and Marathi.

## 9. Results
- **Local** (own copy, one run at a time, more than 3 GB free before each): the notice package, the complaint package, and the classes around migrations, storage, limits, former mailboxes, the import and the texts; guard rails; all tests of shared; web and phone in full once and the changed folders again; format, lint, type check. **Not a full run of the backend,** although V41, `com.hsp.common` and shared changed: not enough memory beside the installation of the product owner. CI was the full run.
- **One slip, repaired before the push:** the commit of B-067 was first made while a run was red (`NoticeTimingIT`, see section 6). The cause was found, the class run again alone and green, and the commit made again. Nothing pushed was changed.
- **CI, the full run: 52617871034** (`bc1dc5de`, all code of this batch), green in all ten jobs. 1,869 unit tests; 533 + 667 + 426 + 901 = 2,527 integration tests, none failed, 2 skipped as before; shared 1,128, web 741, phone 476. The browser tests are green; in the run before, with the same product code, they were 136 (54 + 42 + 40). The last commit changes documents only.

| Job | Batch 8, last run (52598079492) | Batch 9, first run (52614530559) | Batch 9 (52617871034) |
|---|---|---|---|
| `backend` | 2:49 | 2:24 | 2:59 |
| `backend-integration-1` | 10:34 | 11:37 | 8:20 |
| `backend-integration-2` | 5:50 | 5:10 | 6:14 |
| `backend-integration-3` | 7:49 | 7:44 | 6:31 |
| `backend-integration-4` | 10:14 | 14:02 | 11:12 |
| `frontend` | 4:17 | 4:35 | 3:14 |
| `e2e-1` | 7:01 | 7:15 | 7:03 |
| `e2e-2` | 6:41 | 5:57 | 5:50 |
| `e2e-3` | 4:57 | 5:15 | 6:36 |
| `server` | 3:16 | 3:39 | 3:43 |

The limit is 13:00. **`backend-integration-4` was above it once (14:02, all green):** the new test of B-075 read every row of every table, also the many rows that other classes leave. It reads the rows of its own society and those of no society now; what it finds is the same. Part 4 is still the longest: put new classes of notices, complaints, flats, expenses and reports there with care.

**Self-check list:** 1 viewers: raiser, neighbour, handler, handler of another society and a stranger for the place (section 3); a tenant, a family member and a former resident only in the older tests, their rights did not change. 2 traps of the design (13.7 rows 13, 14, 16, 17, 19, 25): sections 2, 5 and 6; no text of this batch goes out as a mail. 3 deviations: section 7, none gives a person more to see. 4 inputs: reasons too short, too long, with control characters; hostile files. 5 screens: not by eye, see section 8. 6 nothing weakened: section 6. 7 format, lint and CI green.

---
# Batch 10 (B-048, B-055, B-057, B-050, B-049, B-059, B-052, B-060)
**Date:** 2026-12-30 · **Round:** step 8, batch 10 · **Design:** `02-design.md` 5.8, 8.1, 13.7 rows 2, 14, 16 and 18, D-32 · **Commits:** `804e2b53` (B-048), `96a7599f` (B-055, B-057), `7f44f602` (B-050), `f166f1c3` (B-049, B-059), `9c71dfe9` (B-052), `0696a998` (B-060), and the last one with these notes. **No migration.**

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] T-10.1 (B-048) · [x] T-10.2 (B-055, B-057) · [x] T-10.3 (B-050)
- [x] T-10.4 (B-049, B-059) · [x] T-10.5 (B-052) · [x] T-10.6 (B-060)

## 2. How it works now
- **A link without a date (B-048):** a tenant's link that has no date of its own and whose tenancy is deleted gives no bill, payment, due, receipt or money message. One such link also no longer disturbs the messages of the other people of the flat. `FlatBillingFacts` has one rule for one person and for many.
- **Reasons (B-055, B-057):** `ReasonRules` with `@ReasonText` on the server, `reasonSchema` in shared for web and phone, both proved by the same 38 cases of `reason-rules.json`. Every kind of space, and the five signs that cannot be seen (U+200B to U+200D, U+2060, U+FEFF), are taken off both ends; then 5 to 200 characters are counted; the cleaned text is stored.
- **Characters (B-050, default D-32):** a character is a code point, on the server, on the web and on the phone. An emoji is one, a Devanagari letter and its vowel sign are two. Title 3 to 60, description up to 200 as before.
- **Texts (B-049, B-059):** the bill PDF names the category as the English screens do (the test reads the words from `en.json`). "Paid to must start with a letter or a digit." and "Type the amount without commas, for example 12500.00." in three languages, on the server and in the form.
- **Earlier dues of the flat (B-052, defaults D-1, D-24):** `BillMapper.forResident` asks `BillingVisibility` which late bills the reader may see. Those keep their row; the others are one sum, `earlierDuesAmount`, the last row of the table. It is absent when nothing is hidden. The committee answer (`forCommittee`) is as before.
- **The approval of expenses (B-060, default D-2):** in the transaction that saves the switch, a message (Inbox and push, no e-mail) to every other Active Society Admin and Treasurer: who, on or off, when, and what it means. Its key is the audit row of the change.

## 3. Every reason field found
| Place | Length | Checked by | Test |
|---|---|---|---|
| Cancel a bill | 5 to 200 | `@ReasonText` | `ReasonPlacesIT.cancelABill` |
| Cancel a one-time charge | 5 to 200 | `@ReasonText` | `ReasonPlacesIT.cancelACharge` |
| Cancel the bills of a month | 5 to 200 | `@ReasonText` | `ReasonPlacesIT.reverseAPaymentWaiveAFeeCancelAMonth` |
| Reverse a payment | 5 to 200 | `@ReasonText` | The same |
| Waive a late fee | 5 to 200 | `@ReasonText` | The same |
| Cancel an expense, reject an expense | 5 to 200 | Service, `ReasonRules.require` | `ExpenseTesterIT.aReasonPaddedWithNoBreakSpaces_refused` |
| Withdraw a notice | 5 to 200 | Service, `ReasonRules.require` | `NoticeChangeWithdrawIT` |
| Take away a text or a photo of a complaint | 5 to 200 | Service, `ComplaintRules` | `ComplaintTextRemovalIT` |
| A handler opens a complaint again | 5 to 200 | Service, `ComplaintRules` | `ComplaintStepsIT` |
| The resident says "not solved" | 5 to **500** (F-009) | Service, same cleaning | `ComplaintRaiserStepsIT` |
| The resident withdraws a complaint | **0** to 200 (F-009) | Service, same cleaning; only invisible signs count as no reason | `ComplaintRaiserStepsIT.withdraw` |

`ReasonFieldsTest` finds a new form with a field `reason` that follows no rule. **Old reasons stay as they are stored** and are shown as before: no reason can be edited in HSP, so none is checked again. The hint of B-074 beside the reason of a removal is still there.

## 4. Who sees what
**B-048 (`LinkWithoutDateIT`, `LinkReadsSecurityTesterIT.sec10_…_givesNoBill`)**

| Reader | List, bill, PDF, dues, payments, receipts, messages |
|---|---|
| Tenant whose link has no date and whose tenancy is deleted | Nothing; a bill or payment by its address is 404 |
| Tenant with a date, of his own or of his tenancy | From his move-in, as before |
| Owner without a date | Everything of the flat, as before |
| Owner with a date | From his date, the open ones and those paid since, as before |
| Former tenant, owner of another flat, another society | Nothing, 404, as before |
| Family member | 403, as before |
| Society Admin, Treasurer | Everything, as before |

**B-052 (`LateFeeDetailsIT`; the same check on the API and on the PDF of every reader)**

| Reader | Rows of the late fee |
|---|---|
| Society Admin, Treasurer, owner without a date | One for each late bill, no sum |
| Owner with a date | His own; also an older bill that is still open or was paid since his date, because he sees that bill (F-005 US-16). The rest is one sum |
| Tenant | Bills from his move-in; the rest is one sum |
| Nothing of the late bills is his | The sum alone |
| Committee member without the right to see bills, family member | 403 |
| Former tenant, another flat, another society | 404 |

**What can be worked out from the sum.** It is the line "Late fee" less the rows shown, so it tells nothing that the bill does not say already. Number, id, month, days, due date, title and amount of an earlier bill are in no answer and on no PDF of his. What remains: that the flat had late dues before his time and how much fee they made on this bill; from month to month, whether they still make one; and where the society takes a **fixed** fee, a guess how many earlier bills were late. The guess cannot be avoided as long as the rows add up to the line (AC-B052.4).

**Other ways that speak of a bill:** the lists, "My dues", payments, receipts and messages never held the late-fee details; `LateFeeDetailsIT.theOtherWaysNameNoHiddenBill` proves it for a tenant. Dashboard, reports and exports are for the committee only; they were not changed.

**Bills that exist already:** nothing stored changes, no total and no line. A bill PDF is made at each download and never stored, so the **next download of an old bill shows the new row and the new category words**. A copy that somebody saved before stays as it is.

## 5. Files
- **Backend, new:** `common/text/ReasonText`, `ReasonTextValidator`, `ReasonRules`
- **Backend, changed:** `FlatBillingFacts`, `FlatRecipients`; the five billing requests with a reason and their services; `BillDetails`, `BillMapper`, `MyBillsService`, `BillQueryService`, `DocumentService`, `OneTimeChargeRules`; `ExpenseRules`, `ExpenseCommandService`, `ExpenseSettingsService`, `ExpenseAudit`, `ExpenseNotifications`, `ExpenseNotificationTypes`, `ExpenseNotificationAudience`, `ExpenseFigures` (comment); `NoticeRules`, `NoticeCommandService`; `ComplaintRules`; `GlobalExceptionHandler`; `TextRules`; texts
- **Shared, web, phone:** `validation/reason.ts` and the schemas that use it, `charges.ts`, `expenses.ts`, the contract (`earlierDuesAmount`), texts in `en`, `hi`, `mr` (drafts, D-14); `CancelBillsDialog`, `StepDialog`, `ExpenseScreen`, `NoticeScreen`, `LateFeeDetails` (web and phone), `ExpenseDecisionSection` (phone)
- **Tests, new:** `LinkWithoutDateIT`, `ReasonRulesTest`, `ReasonFieldsTest`, `ReasonPlacesIT`, `LateFeeDetailsIT`, `ExpenseApprovalSwitchIT`, `reason.test.ts`
- Registry updated: yes

## 6. Criteria: 27 of 27 met in the tests
| ID | Status | Evidence |
|---|---|---|
| AC-B048.1 | ✅ | `LinkWithoutDateIT.nothingOnEveryWay`; `LinkReadsSecurityTesterIT.sec10_…_givesNoBill` |
| AC-B048.2 | ✅ | `LinkWithoutDateIT.everybodyElseSeesWhatHeSaw` |
| AC-B055.1, .2 | ✅ | `ReasonRulesTest`, `ReasonFieldsTest`, and the test of each place in section 3 |
| AC-B055.3 | ✅ | `reason.test.ts` with the same file as `ReasonRulesTest`; web and phone use `reasonSchema` |
| AC-B057.1, .2 | ✅ | `ExpenseTesterIT.aReasonPaddedWithNoBreakSpaces_refused` |
| AC-B050.1, .3 | ✅ | `OneTimeTesterIT.aTitleWithEmoji_countedInCharacters` |
| AC-B050.2 | ✅ | `OneTimeChargeRulesTest.anEmojiIsOneCharacterAndADevanagariSignToo`, `charges.test.ts` |
| AC-B049.1, .2 | ✅ | `OneTimeTesterIT.categoryOnThePdf_asOnTheScreens`, `OneTimeBillPdfIT` |
| AC-B059.1, .2 | ✅ | `ExpenseCreateIT.theFirstSignAndTheCommasAreNamed` (three languages), `ExpenseRulesTest`, `expenses.test.ts`, `ExpenseFormScreen.test.tsx` |
| AC-B059.3 | ✅ | Was built in batch 3 (13.7 row 2): `JsonBodyLimitIT`, `describeError.test.ts` |
| AC-B059.4 | ✅ | Read in the code: `ExpenseFigures` |
| AC-B052.1, .2, .3 | ✅ | `LateFeeDetailsIT.everyReader`, `everythingIsFromBefore` |
| AC-B052.4 | ✅ | Every check of `LateFeeDetailsIT` adds the rows up; `paymentsAndAWaiverChangeNoRow` (part payment, waiver, full payment with an advance), `withoutAFeeAndWithAFixedOne` |
| AC-B052.5 | ✅ | `LateFeeDetailsIT` (API and PDF); `BillLateFee.test.tsx` (web), `BillScreen.test.tsx` (phone) |
| AC-B052.6 | ✅ | `LateFeeDetailsIT` has monthly and one-time bills among the late ones; `OneTimeSecurityTesterIT.theLateFeeBreakdownTellsATenantNothingAboutAnEarlierCharge`. A one-time bill has no late fee of its own |
| AC-B060.1 to .4 | ✅ | `ExpenseApprovalSwitchIT.whoIsToldWhat`, `inMarathi`, `oneForEachRealChange`, `nobodyLeftToTell` |
| AC-B060.5 | ✅ | `ExpenseApprovalSwitchIT.theExpensesStayAsTheyWere`, `ExpenseSettingsIT` |

The tests of `LateFeeDetailsIT` were run against the old code first and failed as they should; then the code was written.

## 7. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `LinkReadsSecurityTesterIT.sec10_…_recorded`, now `…_givesNoBill` | The link gives no bill; before, the test recorded what happened | AC-B048.1 |
| `FlatLinkRowsIT` | The row of a link has no date field any more (nobody used it) | B-048 |
| `ExpenseTesterIT.aReasonPaddedWithNoBreakSpaces_acceptedRecorded`, now `…_refused` | Refused | AC-B057.2 |
| `ExpenseRulesTest`, `NoticeRulesTest`; shared `expenses.test.ts`, `notices.test.ts`; `expense-rules.json`, `notice-rules.json` | The cases of the reason moved to `ReasonRulesTest`, `reason.test.ts` and `reason-rules.json`. **One case is the other way round:** a reason with a tab at its end was refused and is accepted and cleaned now | AC-B055.1 |
| `ComplaintStepsIT` (opened again) | The accepted reason has invisible signs at its ends; stored without them | AC-B055.1 |
| `ComplaintTextRemovalIT`, `ComplaintRaiserStepsIT`, `NoticeChangeWithdrawIT` | More refused reasons; nothing taken away | AC-B055.2 |
| Shared `billing.test.ts` | Uses `reasonSchema`; same expectation | AC-B055.3 |
| `OneTimeTesterIT.aTitleWithEmoji_shortOneRecorded`, now `…_countedInCharacters` | Two characters are refused by the preview; up to 60 emoji are allowed (30 before) | AC-B050.3 |
| `OneTimeTesterIT.categoryOnThePdf_recorded`, now `…_asOnTheScreens`; `OneTimeBillPdfIT` | The words of the screens | AC-B049.2 |
| `ExpenseRulesTest` (vendor), `expense-rules.json` (5 cases), shared `expenses.test.ts` (`12,500`) | The same values are refused with the new texts | AC-B059.1, .2 |
| `OneTimeSecurityTesterIT.theLateFeeBreakdownTellsATenantAboutAnEarlierCharge_recorded`, now `…TellsATenantNothingAboutAnEarlierCharge` | One sum and nothing else | AC-B052.6 |
| `ExpenseNotificationsIT.noneWhenRecorded` | Its switch makes one message of the new type; those about expenses are counted as before | AC-B060.1 |

No test was removed without its cases standing somewhere else, none was switched off or loosened.

## 8. Deviations from the design, and what it did not say
1. **B-060, one value more:** `effect`, a fixed text ("Every expense now needs a second person." or the one for off). The design lists `who`, `state` and `when`; the texts of the requirements have a second sentence that differs.
2. **B-060, without "Open":** the message has no place it leads to; the design names none.
3. **B-060, who lost the right before the message goes out** gets none, as with the other messages about expenses.
4. **B-059, the comma:** the server answers with the new text at every field that is an amount (payments and charges too, not only expenses). The forms of web and phone changed for the expense only, as asked.
5. **B-055:** "not solved" and "withdrawn" keep their own lengths of F-009. They are cleaned the same way.

## 9. Known limitations and open points
- The name of a charge head still counts storage units: a two-character name with an emoji can end in the general "conflict". Not in B-050; for the backlog.
- A joined emoji, and a joiner beside letters that are not Devanagari, are refused inside a reason, as in every other text. Hindi and Marathi with joiners are accepted (`reason-rules.json`).
- A few signs look empty and are neither a space nor in the list of the design; they still count as a character.
- In an expense or a notice a wrong reason is reported by the service after the other errors of the request, as before.
- **Nobody looked by eye** at the new row and texts at 390 and 1280 px in Hindi and Marathi. Component tests and the browser tests of CI only.

## 10. Results
- **Local** (own copy, one run at a time, more than 3 GB free before each start): the billing classes of payments, dues, one-time charges, late fees and PDFs; the expense and notification packages; the reports; the classes of notices and complaints with a reason; the guard rails; the unit tests of every rule that changed. All tests of shared (1,307), web (744) and phone (479), lint, type check, format. **Not a full run of the backend,** although `com.hsp.common` and shared changed: not enough memory beside the installation of the product owner. CI was the full run.
- Red on the way, each repaired by its cause: the new `LateFeeDetailsIT` took a one-time bill for the monthly one, took a receipt number for a bill number, and expected a Committee member to see bills (he has no such right); `ExpenseNotificationsIT.noneWhenRecorded` counted the new message (section 7).
- **CI, the full run: 52632286280** (`0696a998`, all product code of this batch), green in all ten jobs. 1,929 unit tests; 543 + 667 + 426 + 907 = 2,543 integration tests, none failed, 2 skipped as before; shared 1,307, web 744, phone 479; browser 54 + 42 + 40 = 136. The last commit has these documents and one more case in an old test (`ComplaintRaiserStepsIT.withdraw`, run alone, 13 of 13).

| Job | Batch 9, last run (52620127998) | Batch 10 (52632286280) |
|---|---|---|
| `backend` | 2:48 | 3:12 |
| `backend-integration-1` | 8:20 | 11:07 |
| `backend-integration-2` | 5:41 | 5:46 |
| `backend-integration-3` | 6:53 | 6:17 |
| `backend-integration-4` | 6:37 | 11:39 |
| `frontend` | 3:39 | 4:56 |
| `e2e-1` | 6:49 | 7:01 |
| `e2e-2` | 6:45 | 5:49 |
| `e2e-3` | 6:32 | 5:54 |
| `server` | 3:45 | 3:31 |

No job is above the limit of 13:00. Parts 1 and 4 took longer than in the run before, although this batch adds only 10 and 6 short tests to them; part 4 was at 11:12 in batch 9 too, so the computer of CI makes the difference. **`backend-integration-2` and `-3` have the most room.**

**Self-check list:** 1 viewers: section 4, every reader on the API and the PDF. 2 traps of the design (13.7 rows 2, 14, 16, 18): sections 2, 6 and 8; no text of this batch goes out as a mail. 3 deviations: section 8, none gives a person more to see. 4 inputs: reasons and titles with every kind of space, invisible signs, control characters, Hindi, Marathi and emoji; amounts with commas, `1e2`. 5 screens: not by eye, section 9. 6 nothing weakened: section 7. 7 format, lint and CI green.

# Batch 11 (B-043, B-022, B-087, B-024 part, B-007 point O-4, B-104)
**Date:** 2026-12-30 · **Round:** step 8, batch 11, the last one · **Design:** `02-design.md` 4 (V42), 5.8, 6, 13.2, 13.7 rows 4, 13, 20 and 24, D-34 · **Commits:** `66cf626c` and `5960939f` (B-043), `bc01f3fa` (B-022), `7b654cbe` (B-087), `52a4ae38` (B-024), `a7ad8639` (B-007), `f6bd31da` (B-104), and the last one with these notes. **One migration: V42.**

**Not run, by nobody, and never to be reported as passed: a real server, a real domain, a public certificate, a real mailbox, the device checks, two servers behind one proxy.**

## 1. Task checklist
- [x] T-11.1 (B-043) · [x] T-11.2 (B-022) · [x] T-11.3 (B-087)
- [x] T-11.4 (B-024, the pictures; **the item stays open**, nobody has read the texts) · [x] T-11.5 (B-007, O-4 only; DC-1 to DC-17 open, not run) · [x] T-11.6 (B-104)

## 2. How it works now
- **Natural order (B-043).** `hsp_natural_key` makes small letters and fills every run of digits up to 30 digits. The key stands beside the label in a stored generated column (`wing.code_sort`, `flat.number_sort`, `bill`, `payment` and `bill_run_skip.flat_label_sort`), so no code fills it. `FlatLabelOrder` is the same rule in Java for lists that are not sorted by the database; `NaturalOrderIT` compares the two.
- **Two labels with the same key** (`A-7` and `A-007`): a second fixed order decides, so no row is lost or doubled between two pages.
- **What V42 does to a big society's tables:** each of the five `ALTER TABLE` writes its table anew, once, and nobody can read or write that table meanwhile. The time grows with the number of bills and payments, and the disk needs room for a second copy of the table while its step runs. The migration step runs while the server is stopped (ADR-019), so nobody waits for a lock; the stop is longer. **How long on a big society was not measured**; the final run updates a large database.
- **Rights:** the owner of the tables without superuser rights runs V42. The application role may use the function and the new columns; row level security is unchanged (`RlsInventoryIT`, `PlatformTablesRlsIT`).
- **"Status" of a due:** "Unpaid", "Partly paid" or "Overdue"; "-" for a row without a state. The API gives `paymentStatus` in an open due (new, nothing taken away).
- **Flat import (B-022):** errors and warnings stand in the order of the file. A refused file leaves no name on the screen.
- **Zero byte and long year (B-087):** refused once for every address in `QueryValueGuard`, as 400 with the field: a zero byte in any value, and a day or month whose year has not one to four digits. `QueryValueWalkIT` takes the addresses and their parameters from the running application, so a new search or date field is covered by itself. No other search or year field in an address was left with the fault; dates in a JSON body go another way (section 9).
- **Payment and status words** break only between words, never inside one (`DataTable`, `wrap: 'words'`).
- **System status (B-104, default D-34, product owner to review):** `GET /api/v1/status`, with a login, answers `{"status":"UP"}` and `Cache-Control: no-store`. Web and phone ask it. `/actuator` stays closed at the proxy.
- **The one more renewal on the phone after a 429 (B-007, O-4):** the code was right already; now a test proves it. With the old behaviour put back for a try, two of its three tests failed.

## 3. Every list that sorts by flat label
| List | Sorted by | Pages |
|---|---|---|
| Flats, and every flat picker that uses this list | Database | Yes |
| Flats export | Database | No |
| Bills (sort "flat", and third key of the usual order) | Database | Yes |
| Payments, and their export | Database | Yes / no |
| Dues list | `FlatLabelOrder`, the whole list before it is cut into pages | Yes |
| Dues export, flats of a reminder | `FlatLabelOrder` | No |
| Preview of the monthly bills and of a one-time charge; the new bills get their numbers in this order | `FlatLabelOrder` | No |
| Skipped flats of a bill run | Database | No |
| Flats of a charge head, opening balances | `FlatLabelOrder` | No |
| My bills (choice of the flat), my dues, my payments | `FlatLabelOrder` | No |
| Flats of a person (people, a person), flats of the person who raised a complaint | `FlatLabelOrder` | No |

**Not by flat label, unchanged:** the wings (by their code as text), the late-fee rows of a bill (by bill number), my flats (no order of its own).

## 4. Files
- **Backend, new:** `V42__natural_label_order.sql`, `common/paging/FlatLabelOrder`, `common/web/QueryValueGuard`, `common/web/StatusController`
- **Backend, changed:** the entities `Wing`, `Flat`, `Bill`, `Payment`, `BillRunSkip`; the billing services of the lists in section 3; `FlatImportValidator`, `FlatQueryService`, `FlatResidenceLookup`, `HandlerComplaintViews`; `it-part-1.txt`
- **Shared, web, phone:** `useHealth`, the contract; `DataTable`, `OpenDuesList`, `billPaymentColumns`, `ImportFlatsScreen`; `DuesListScreen` (phone)
- **Tests, new:** `NaturalOrderIT`, `PaymentSearchIT`, `QueryValueWalkIT`, `StatusIT`, `StatusWithoutDatabaseIT`, `renewalAfter429.test.ts`
- **Tool, new:** `web/e2e/language.pictures.ts` with `pnpm --filter @hsp/web e2e:pictures`; `infra/server/smoke.sh` asks the new address with and without a login
- Registry updated: yes

## 5. Criteria: 16 of 16 met; AC-B024.2 keeps its item open
| ID | Status | Evidence |
|---|---|---|
| AC-B043.1 | ✅ | `NaturalOrderIT.theListsOfTheCommittee`, `theSkippedFlatsOfARun`, `theListsOfAPerson`, `oneRuleInTheDatabaseAndInJava`; labels stored before V42: `MigrationStepIT.labelsFromBeforeV42GetTheirOrder` (30 digits, zeros in front, no digit, capitals, Hindi letters, the longest label; every other column as before) |
| AC-B043.2 | ✅ | `NaturalOrderIT.theListsOfTheCommittee` across pages, with two labels of the same key |
| AC-B043.3 | ✅ | `DuesListIT`, `FlatAccountScreen.test.tsx`; `payments.spec.ts` at 390 px in three languages. On the phone a due has no cell "Status" |
| AC-B022.1 | ✅ | `FlatImportIT.theMessagesStandInTheOrderOfTheFile` |
| AC-B022.2 | ✅ | `ImportFlatsScreen.test.tsx`, `import-tester.spec.ts` |
| AC-B087.1 | ✅ | `DuesAndReminder.test.tsx`, three languages |
| AC-B087.2 | ✅ | `payments.spec.ts`, `DataTable.test.tsx`; with the old breaking put back for a try the browser check failed |
| AC-B087.3 | ✅ | `PaymentSearchIT`, `QueryValueWalkIT` |
| AC-B024.1 | ✅ | `docs/phases/P1-core/pictures/<hi or mr>/<1280 or 390>/`: 32 screens, 128 pictures, 9.2 MB |
| AC-B024.2 | ✅ invented data; **item open** | Every picture was looked at; the files hold no data beside the picture. **Nobody has read the texts for the product owner.** The phone app waits for the device checks |
| AC-B007.1 | ✅ | `renewalAfter429.test.ts` |
| AC-B007.2 | ✅ | DC-1 to DC-17 stay open and not run |
| AC-B104.1 | ✅ | `smoke.sh` behind the proxy (the address); `auth.spec.ts` in the browser without the proxy (the page says "Connected"). **The page in a browser behind the proxy is point 5 of the final run** |
| AC-B104.2 | ✅ | `StatusIT`: every role, no login, a wrong, an expired and an ended one. The database away: `StatusWithoutDatabaseIT` |
| AC-B104.3 | ✅ | `smoke.sh`: still 404 |
| AC-B104.4 | ✅ | `StarterStatus.test.tsx` on web and phone |

## 6. Older tests with a changed expectation
| Test | Change | Rule |
|---|---|---|
| `HealthAndFlywayIT` | V42 is in the list of the versions | AC-B043.1 |
| `useHealth.test.tsx` | Expects the new address too | AC-B104.1 |

**Only more checks, nothing changed:** `DuesListIT`, `FlatImportIT`, `MigrationStepIT`, `import-tester.spec.ts`, `payments.spec.ts`, `FlatAccountScreen.test.tsx`, `ImportFlatsScreen.test.tsx`, `DataTable.test.tsx`, `StarterStatus.test.tsx` (web, phone), `DuesAndReminder.test.tsx`, `smoke.sh`. None was removed, renamed, skipped or loosened.

## 7. Deviations from the design, and what it did not say
1. **New bills get their numbers in natural order.** The run used the order of the labels before too; so the bills of the next month are numbered A-2 before A-10. Bills that exist keep their number.
2. **`paymentStatus` in an open due** is a new field of the API; the cell needs it.
3. **The guard refuses a zero byte and a long year on every address,** not only in the payments: one correction at the shared place.
4. **`com.hsp.setup` runs in part 2 of the CI tests,** no longer in part 1 (section 10).
5. **`/actuator/health` stays in the contract;** no screen asks it any more.

## 8. What the pictures show
**Repaired, because it belongs to this batch:** the word in the cell "Status" of a due was cut in two at 390 px.

**Complete and readable in both languages and at both widths:** the row "Earlier dues of the flat", the errors of the expense form (vendor, amount without commas), the text of a limit with its waiting time, the card for recording a payment, the change of the address. No raw key and no English sentence was found, except what is listed here.

**Listed, not repaired:**
| # | What | Where |
|---|---|---|
| 1 | "Unpaid" and "Outstanding" are the same word in Hindi and in Marathi, so a bill says it twice in one line | A bill |
| 2 | Months, dates and AM/PM stay English ("December 2026", "30-Dec-2026"); `sq.ft` too | Everywhere |
| 3 | At 390 px a column is hidden or an amount runs out of the card; one must scroll sideways. "Status" is hidden, "Still to pay" is cut, "Outstanding" is hidden | My dues, account of a flat, bills, my bills |
| 4 | One thing has several names. Hindi: four wordings for "overdue", "तिथि" and "तारीख", "फ़्लैट" and "फ्लैट", "ईमेल" and "ई-मेल". Marathi: three for "overdue", for "payment" and for "category", two for "optional" | Several |
| 5 | A plural for one entry ("1 प्रविष्टियाँ") | Lists, Hindi |
| 6 | At 1280 px a date breaks after its hyphen, and the name of the society takes three lines in the header; at 390 px the menu takes three to four lines | Bills lists, header |
| 7 | A **list** that is refused by a limit says only that it could not be loaded, without the waiting time; forms and parts of a page do say it | List screens |
| 8 | "Choose Files" and "dd-mm-yyyy" come from the browser in its own language | Import, date fields |

## 9. Known limitations and open points
- **When the database is down, the check of the login fails first, and every address answers "not logged in" instead of a server error.** Effect: "System status" says "Not reachable", which is right; the answer tells nothing. The same can happen to one request in the first half second after the database is back. Found with `StatusWithoutDatabaseIT`; it was so before this batch. Not repaired, proposed as B-128.
- **The end of a rental agreement** has no latest day, so a year of many digits may end in the general "conflict" answer. Read in the code, not tried; it is no field of the shared code of B-087.
- Items 1 to 7 of section 8 are proposed as B-129 to B-131; the words need the reader of B-024.
- The pictures show the web only. The Hindi and Marathi texts are drafts (D-14).

## 10. Results
- **Local** (own copy): the test classes of this batch and the seven that follow a migration; the guard rules; all tests of shared (1,312), web (748) and phone (486), lint, type check, format; in the browser on a stack of its own `payments`, `auth` and `import-tester`. **Not a full run of the backend here**; that is CI.
- Red on the way, each repaired by its cause: three times a mistake in the new test itself (a column that does not exist, two names for one number in a file, the expected answer when the database is down: section 9).
- **CI, the full run: 52647358100** (`f6bd31da`, all product code of this batch), green in all ten jobs. 1,929 unit tests; 516 + 710 + 426 + 908 = 2,560 integration tests, none failed, 2 skipped as before; shared 1,312, web 748, phone 486; browser 54 + 42 + 40 = 136. After it came documents and one repaired test (next point).
- **Red once: 52649445480** (`0c239d54`, documents only), one test of this batch: `StatusIT.withoutTheDatabaseItIsAnErrorWithoutADetail`. **Cause, read in the log:** the test cut the connections to the database and asked again within a tenth of a second; the pool gives out a connection that was used in the last half second without a check, so the test could get a dead one. A mistake in the time of the test, not in the address. The first repair showed a second weakness of the same test: it shortened the wait of a running pool, which takes that over only after a while. Now the case has a class of its own, `StatusWithoutDatabaseIT`, with a short wait from its start. It asks twice while the database is away (just cut, and with no connection at all) and once after it is back; no answer is tried again. With the wait of a real server it was run once here too: refused after the wait, and right again by itself afterwards.

| Job | Batch 10, last run (52634684959) | Batch 11 (52647358100) |
|---|---|---|
| `backend` | 3:17 | 3:39 |
| `backend-integration-1` | 11:23 | 7:15 |
| `backend-integration-2` | 5:14 | 6:13 |
| `backend-integration-3` | 7:36 | 6:03 |
| `backend-integration-4` | 6:46 | 11:49 |
| `frontend` | 4:58 | 4:22 |
| `e2e-1` | 7:10 | 6:51 |
| `e2e-2` | 7:24 | 6:19 |
| `e2e-3` | 7:12 | 6:16 |
| `server` | 4:04 | 3:24 |

No job is above the limit of 13:00. `backend-integration-4` has the same 138 classes and one test more; it swings between 6:46 and 11:49. Its slow runs have nearly every class slower, and `OperatorWarningsIT` alone takes about two minutes more in them (162 and 169 seconds against 38). **It is the job nearest to the limit on a slow computer**; that class does the same work in both (as many lines in the log, spread evenly over its tests), so no single wait was found; why it slows down more than the others is open.

**Why `backend-integration-1` was slower in batch 10.** The same 95 classes took 433 seconds of tests in the last run of batch 9 (52620127998), 596 in 52632286280 and 613 in 52634684959. The three new classes of batch 10 add about 4 seconds. The split and the number of application starts (12) were the same; nearly every class was slower by about a quarter, and in the first of the two slow runs `DuesTimingIT` alone waited about a minute more. **So it was a slower computer of CI, no new test and no other split.** Because the update test of V42 would have added to part 1, `com.hsp.setup` moved to part 2, which had room. Nothing was dropped or shortened.

**Self-check list:** 1 viewers: the lists show each person the same rows as before, in another order (`NaturalOrderIT.theListsOfAPerson`, the older tests of each list unchanged); the status address: every role. 2 traps (13.7 rows 4, 13, 20, 24): sections 2, 5 and 6. 3 deviations: section 7, none gives a person more to see. 4 inputs: zero byte, long year, odd labels. 5 screens: by eye at 390 and 1280 px in Hindi and Marathi (section 8); English by the browser tests. 6 nothing weakened: section 6. 7 clean push: format, lint and CI green.

# Step 10a: B-139, a test that measured from the wrong point
**Date:** 2026-12-30 · **Task:** `06-manager-review.md`, "Final sign-off", 4.1 · **Changed:** one test, `LoginCodeDispatcherTest.aTemporaryErrorIsTriedThreeTimesAndGivenUpWithOneLine`. No product code, no other test, no setting.

- [x] Every try is measured from a moment taken just before the sending begins: the second not before 60 ms (was: more than 40 ms after the first), the third not before 180 ms (was: more than 160 ms after the first). No slack, no limit lower.
- [x] **Can a try come slightly early?** No. The waiting is worked out in nanoseconds from the beginning of the sending, which is after the moment of the test; `TimeUnit.NANOSECONDS.sleep` of Java 21 hands the full nanoseconds on without rounding down (read in the source of the JDK). Tried: 200 repetitions in a row on Windows, none early.

**Proof** (each change for the proof was temporary; `git diff` afterwards shows only the repaired test)
| Test | What was changed for the try | Result |
|---|---|---|
| old form | the first try arrives 80 ms late | **red**: 2.5 ms between the first and the second try, at the line of CI 52772912093 |
| new form | the first try arrives 80 ms late | green |
| new form | the product does not wait | **red**: second try after 1.6 ms |
| new form | every wait of the product 15 ms too short | **red**: second try after 46 ms |
| old form | every wait of the product 15 ms too short | green, so the old form did not see it: the new one is stricter |
| new form | nothing | green, 7 of 7 tests of the class |

**Other tests with the same weakness.** Searched the tests of backend, web, shared and phone for real time with a lower limit and for sends that are slowed down, and read the hits. None is the same small thing, so nothing else was changed. For the Manager, no number given yet:
| Test | Weakness | Why not repaired here |
|---|---|---|
| `NotificationStopIT.whatIsBeingSentIsRecordedAndTheRestIsGivenBack` | the closest one: a stop must take at least 300 ms, but the sends of 1,000 ms have begun before the stop is called. A pause of more than 700 ms in between makes it red | It measures how long the stop takes. Measured from the beginning of the sends it would say something else; the better way is a send held by a latch |
| `NotificationStopIT.theLoopOfTheWorkerEndsAfterItsResults`, `.theFirstTryAfterACommitIsWaitedFor` | no measured time, the same cause: the stop must come within the 700 ms of the running sends, or more is sent than expected | the same latch |
| `web/e2e/explore.spec.ts`, two tabs without Web Locks | two renewals must overlap within 400 ms | the overlap needs another way of holding the first renewal |
| `web/e2e/auth.spec.ts`, AC-2.3 | waits 62 s from the click on "Send code", not from the moment the server stored the code; more than 2 s in between makes the wait too short | a wait, no measured distance; a longer one costs time in each run |

Right already, the time is taken before the beginning: `NumberSeriesIT`, `ExportGateSecurityIT`, `ClamAvScannerTest`, `aTryThatIsGivenUpIsNotRepeated`, `NotificationStopIT.whatStillRunsAfterTheWaitIsInterruptedAndNeverSentAgain`. Tests with only an upper limit ("faster than ...") can be red on a slow computer too; that is another matter and was not looked at one by one. The tests of shared and phone use a clock of their own or no lower limit.

**Results.** Local, own copy: the class 7 of 7; all unit tests once, 1,929, none failed, none skipped (a few of them start a throwaway database of their own). **Not run here:** integration and browser tests; the full run is CI on the commit of this note.

**Self-check list:** 1, 4 and 5 (viewers, inputs, screens): nothing of the product changed. 2 and 3: the task of the review, no deviation. 6 nothing weakened: both limits are higher and count from the true beginning. 7 clean push: the format hook and CI.

# Step 10b: B-142, new advisories in `ws` and `glob`
**Date:** 2027-01-01 · **Task:** note of the Manager of 2027-01-01, instructions 1 to 3 · **Changed:** three lines of `pnpm.overrides` in `package.json`, and `pnpm-lock.yaml`. No product code, no test, no setting.

| Package | Before | After | Fixes | Used by |
|---|---|---|---|---|
| `ws`, line 7 | 7.5.15 | 7.5.16 | 2 High | `react-native`, `react-devtools-core`, `@react-native/dev-middleware`, `metro` (tools of the phone app) |
| `ws`, line 8 | 8.23.2 | 8.23.4 | 2 High | `@expo/cli`, `@expo/ws-tunnel` (tools of the phone app); `jsdom` 26 and 27 (tests) |
| `glob` | 14.0.9 | 15.0.20 | 1 Moderate (from 15.0.5), 1 Low (from 15.0.14) | `jest-config`, `jest-runtime`, `@jest/reporters`, `test-exclude` 6 and 7 (tests of the phone app) |

- [x] Each `ws` line has its own override; no user of it moved to another major version.
- [x] The difference of the lock file, read in full: only these packages and what `glob` needs (`path-scurry` 3.0.3 to 4.1.8; `minipass` is gone, nobody else used it). The overrides also show in the `ws` peer range of `@expo/ws-tunnel`.
- [x] **`glob` 15 with its users.** It wants Node 20 or from 22 on; we use 24. The three Jest packages call `glob.sync`, `test-exclude` 7 calls `glob` and `glob.sync`; all are there. Seven calls with the options of these users, on our own folders, give the same files with 14.0.9 and 15.0.20.
- **`test-exclude` 6 cannot be loaded, before and after.** It wants `glob` to be a function, which 14.0.9 was not either (tried with both). Only `babel-jest` 29 of the React Native preset leads to it, and `jest-expo` uses `babel-jest` 30 instead. Not caused by this change, no effect today.

**Does it reach the user?**
- Phone: no. In the source maps of the exported Android and iOS bundles there is no file of `ws`, `glob`, `path-scurry` or `react-devtools-core`.
- Web: not these packages; no file list of the built server names them, and no built file has WebSocket code.
- **For the security tester:** Next.js 16.5.1 carries a copy of `ws` of its own (`next/dist/compiled/ws`, no version given). It is in the file lists of the built server. The audit does not see it and an override does not change it. The production server loads it only when Node has no `WebSocket`; Node 24 has one, and our code opens none. `next dev` does use it, on a developer's computer. Whether this copy has the two weaknesses was not checked.

**Results** (own copy, one after the other)
| Check | Result |
|---|---|
| install with the frozen lock file | green |
| `pnpm audit --audit-level moderate` | green, "No known vulnerabilities found", no exception |
| unit tests | shared 1,312, web 748: green. Phone: **first run 485 of 486**, see below; second run 486 of 486 |
| lint, type check, format | green |
| web build, phone export (Android and iOS) | green |

**The red phone test, cause found, not repaired:** `navigation.test.tsx`, "without a stored token only the login screen can be opened", went over its 15 s. It is the first test that opens the whole app, so on a new copy, where Jest has nothing stored yet, the app is compiled inside its time. Tried with this file alone:
| Packages | Nothing stored | Stored |
|---|---|---|
| old (`glob` 14.0.9, `ws` 7.5.15) | **red**, same test, same reason | 18 of 18 |
| new | **red**, same test, same reason | 18 of 18 |

So it comes from an empty store on this computer, not from the packages. It can hit anybody after a fresh clone (B-036). Proposed to the Manager, no number given: compile the app before the time of the first test begins, not a longer limit.

**Not run:** backend and browser tests (nothing of them changed; CI runs them), the app on a phone, `expo start` and `next dev`.
