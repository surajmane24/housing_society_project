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
