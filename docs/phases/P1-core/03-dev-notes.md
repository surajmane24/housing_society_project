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

