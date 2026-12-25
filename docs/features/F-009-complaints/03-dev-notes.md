# F-009 Complaints / helpdesk: Developer notes
**Author:** developer · **Date:** 2026-12-25 · **Round:** 1 · **Part:** slice 0 (T-1 to T-6, US-1). Slices 1 to 7 follow; no complaint code and no upload address for complaints exists yet.

## 1. Task checklist (slice 0)
| Task | Commit | Result |
|---|---|---|
| [x] T-1 B-063 upload tries, V24 | `3b09e65` | ✅ |
| [x] T-2 B-054 page numbers | `c37c87a`, second test `f2848f5` | ✅ |
| [x] T-3 B-066 refuse the start | `be4748c` | ✅ |
| [x] T-4 B-068 failed files stay | `6acfc5c` | ✅ |
| [x] T-5 B-070 release notes, load test tool | `44164bb` | ✅ |
| [x] T-6 exit check on a running server | section 6 | ✅ all three checks passed |

`f2848f5` came after T-5: the full run showed a second test that recorded the old 500 (section 4). It changes one test, no product code.

## 2. Files changed
- **Migration:** `V24__upload_attempts.sql`, unchanged copy of the draft.
- **Backend:** new `UploadTries`, `UploadTurns` (`com.hsp.common.storage.internal`); `FileStorageService`, `StoredFileRepository`, `FilePurgeJob`, `PageQueryArgumentResolver`, `MallocArenaCheck`; texts `validation.page.max` in en, hi, mr; comments in `application.yml`; `pom.xml` sets `MALLOC_ARENA_MAX=2` for the tests.
- **Web:** `useFileUploads.ts`. **Shared, mobile:** nothing.
- **Tools, CI:** `tools/load-test/` (moved from `design-load-tool/`), one compile step in `ci.yml`.
- **Documents:** `README.md`, ADR-007 (one table more on the lists), registry.

## 3. Reuse
- Reused: `FileStorageService`, `AdvisoryLock`, `FilePurgeJob`, `PageQuery`, `StartupSettingsGuard.isStrict`, `useFileUploads`, `TestPhotos`.
- New, in the registry: `UploadTries`, `UploadTurns`, the load test tool. Changed rows: `MallocArenaCheck`, `useFileUploads`.

## 4. Existing tests that were changed (AC-1.19)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `NoticeTesterIT.knownGap_aPageNumberBehindEveryListIsAServerError` | now `aPageNumberBehindEveryListIsRefused`, asserts 400 | AC-1.8 |
| `OneTimeSecurityTesterIT.hostileParametersOfTheLists` | last page number: 500 → 400 with a field error at `page` | it recorded F-006/SEC-4 = B-054 |
| `MallocArenaCheckTest` | "warns" → "refuses" | AC-1.9 |
| `FileStorageServiceIT.sixtyUploadsAnHour` | makes the try older, not the file row | the hour counts tries |
| `ExpenseFilesIT.tooManyUploads` | 39 → 38 uploads before the limit | the refused 21st waiting file is a try too |
| `FileStorageFaultIT` | two more constructor arguments | new parts |
| `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules` | version 24, the new table, the new class | V24 |
| web `FileUpload.test.tsx` | earlier refusals stay in the list | AC-1.12 |
| web `ExpenseFormScreen.test.tsx` | "chosen again" uses the same file name | AC-1.12 |
| e2e `expenses`, `notices` | new step "a failed file blocks the save" | AC-1.14 |
| e2e clean-up of `expenses`, `expenses-tester`, `notices`, `notices-tester`, `notices-security`, `reset.sql` | deletes `upload_attempt` first | the table refers to the member; without it the clean-up failed |

## 5. Build and test results
"Local" is a copy of the working tree on the developer's computer with its own containers.

| Suite | Where | Run | Passed | Failed |
|---|---|---|---|---|
| Backend unit | local, `44164bb` (+ 6 with `f2848f5`) | 1,085 | 1,085 | 0 |
| Backend integration | local, two parts next to each other, timing classes alone | 1,611 | 1,609 | 1, then fixed; 1 skipped (`PeopleTesterIT`, not touched here) |
| Shared / web / phone unit | CI 51728386693 | 850 / 514 / 273 | all | 0 |
| Browser (Playwright) | CI 51728386693 | 113 | 113 | 0 |
| Browser (Playwright) | local, server in a container | 113 | 99 | 1, and 13 not run after it |
| `format:check`, `lint`, `typecheck` | local, `f2848f5` | – | ✅ | – |
| Shared / web / phone unit | local, `f2848f5` | 850 / 514 / 273 | all | 0 |

**CI:** 51721188414 (design, `afd00e0`) green. 51728386693 (`44164bb`): frontend and e2e green, backend red with one failure (below). **51730605369 (`f2848f5`, the last code push): green**, all three jobs. The later commit holds documents only.

All 253 integration and 89 unit test files of the repository were run, compared by class with the CI log.

**Failures seen, with their message:**
1. `OneTimeSecurityTesterIT.hostileParametersOfTheLists`: `[recorded] expected: 500 but was: 400`, local and in CI. It pinned the fault B-054 removes. Fixed in `f2848f5`, then 12 of 12.
2. Browser, `fixround-tester.spec.ts:202`, last check "another address is not limited": `Expected: 200, Received: 429`. Only local: the server ran in a container, which probably sees `localhost` and `127.0.0.1` as one address. 13 later tests of that file did not run locally. In CI all of them passed.
3. While building: the list of tables in `HealthAndFlywayIT` lacked the new table; the clean-up of `notices.spec.ts` failed on the foreign key of `upload_attempt`; `ExpenseFormScreen.test.tsx:148` pinned the old list. All fixed, see section 4.

**Smoke run of the load test tool** (T-5; 120 s, 1,562 MB, 6 processors, 20 accounts): 109 pictures accepted (53 expenses, 56 notices), 18,379 reads with 200, 0 answers 500, 0 % 429, highest memory 1,274 MB of 1,562 MB, not restarted. P1 to P3 pass; P4 to P6 need the long run (T-34). Afterwards the way `run.sh` ends its sampler was changed (it printed "Terminated") and tried with a 30-second run. `watch.py` and the control run without the variable were not tried.

## 6. T-6: exit check on a running server (design 7.5)
Own containers (PostgreSQL, S3, mail; ports 48xxx), server with 1,562 MB, 6 processors, `MALLOC_ARENA_MAX=2`. The jar was built at T-3; no backend product code changed after it.

**(a) Scene of AC-1.4: PASS.** One account sends the refused picture with 50 scans, 20 at a time; a second person uploads 13 ordinary photos.

| Run | Second person | First person, not 429 | First person, 429 | Last answer that is not 429 |
|---|---|---|---|---|
| Expenses, 90 s | **13 of 13 accepted**, 0.3 to 2.9 s each | **60** (3 refused after work, 57 busy) | 21,596 | after 19.1 s |
| Notices, 90 s | **13 of 13 accepted**, 0.3 to 3.1 s | **60** (3, 57) | 18,694 | after 18.6 s |
| Expenses, 40 s, the 13 photos without a pause, all inside the attack | **13 of 13 accepted**, 0.3 to 1.5 s | **60** (3, 57) | 7,220 | after 19.0 s |

F-008 measured 4 of 13 accepted and no 429 at all. The median 429 took about 0.07 s, the slowest 0.54 s. The third run is stricter than the design: in the first two only the first 3 photos met the attacker's pictures, because the attack is over after about 19 s.

**(b) `page=2147483647`: PASS.** 400 with a field error at `page` in 0.01 to 0.07 s in seven lists (people, expenses, notices, all notices, flats, bills, inbox); page 21,474,836 with size 100 gives 200 and an empty page. 50 requests in a row: 50 times 400, the log grew by 11 KB (F-008: 1,408 KB), no stack trace and no error line for them.

**(c) Strict start on Linux: PASS.** `prod` without the variable: exit 1, "The server does not start: the environment variable MALLOC_ARENA_MAX must be 1 or 2 (recommended 2). See README, "File storage"." `staging` with 8: the same. Operator command (`change-mobile`) in `prod` without the variable: not refused. `prod` with 2: this check lets it pass; the server then stops for another, known reason (no login code sender that reaches real phones exists yet), so **a complete strict start could not be shown**.

## 7. Deviations from the design
1. `PageLimitWalkIT` asserts "at least 19 lists" and compares the lists with the handlers in the code, instead of a fixed number (trap 3). AC-1.7 wants a later list covered without a change of the test.
2. The Maven test runs set `MALLOC_ARENA_MAX=2` themselves: some tests start the `prod` profile, and CI runs on Linux.
3. ADR-007 got a dated line for the new table (the design decided it, the ADR did not say it).
4. CI compiles the tool in the backend job as designed; the tool also got `up.sh`, `down.sh`, `seed.sh`, `env.sh`, because the old scripts needed files of the temporary folder.

## 8. Known limitations
- **A file above 5 MB is refused by the web server (`max-file-size`) before HSP code runs, so it writes no try** (read in the settings, not tried). Nothing is decoded for it. AC-1.1 names "too large" as a counted reason; that holds for files that reach the file store. For the Manager to accept or not.
- Two accounts together can still keep both picture places busy for some minutes of an hour (accepted rest, ADR-017 C).
- The Hindi and Marathi texts of `validation.page.max` are drafts of the developer.
- `UploadTurns` works per server; with two servers one person can have one file on each. The count of 60 holds over all servers.

## 9. Self-verification
| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ⚠️ | `UploadTriesIT.the61stTryAfter60RefusedPicturesNeverReachesTheDecoder`, `everyTryCountsOnceWhateverBecomesOfIt`; open point: files above 5 MB (section 8) |
| AC-1.2 | ✅ | `UploadTriesIT.allPurposesShareOneCount`, `theLimitOf20UnattachedFilesStaysAndSuchATryCounts` |
| AC-1.3 | ✅ | `UploadTriesParallelIT` (100 requests, 60 reach the check; two servers on one database) |
| AC-1.4 | ✅ | section 6 (a) |
| AC-1.5 | ✅ | file tests of F-007 and F-008 green; changes in section 4 |
| AC-1.6 | ✅ | `PageLimitWalkIT.aPageBehindTheLimitIsA400AtPageInEveryList`; section 6 (b) |
| AC-1.7 | ✅ | `PageLimitWalkIT.theDescriptionShowsEveryList` |
| AC-1.8 | ✅ | `PageLimitWalkIT.aPageAtTheLimitIsEmpty`, `NoticeTesterIT.aPageNumberBehindEveryListIsRefused` |
| AC-1.9 | ✅ | `MallocArenaCheckTest`; section 6 (c), with its remark on the complete start |
| AC-1.10 | ✅ | `MallocArenaCheckTest`; section 6 (c); the local profile runs in CI e2e |
| AC-1.11 | ✅ | `MallocArenaCheckTest` (26), README "File storage", ADR-017 amendment D |
| AC-1.12 | ✅ | `useFileUploads.test.ts`; e2e |
| AC-1.13 | ✅ | e2e step in both forms |
| AC-1.14 | ✅ | the hook, its tests and the two e2e steps; F-007 AC-1.8, AC-2.12 and F-008 AC-1.13, AC-3.8 now hold in every order of choosing |
| AC-1.15 | ✅ | README "Release notes", F-007 and F-008 |
| AC-1.16 | ✅ | `tools/load-test/README.md`; it reads `/api/v1/me/inbox-items`; smoke run |
| AC-1.17 | ✅ | section 1; section 5 |
| AC-1.18 | ✅ for the two addresses that exist | build rule unchanged and green; the complaint address comes in slice 3 |
| AC-1.19 | ✅ | section 4 |
| AC-1.20 | ❌ not yet | the security tester's part, later stage |

**Self-check list**
1. Every viewer: not relevant, no answer shows more or other data. The tries of another society cannot be read (`UploadTriesIT.theCountOfAnotherSocietyIsNotVisible`).
2. Traps 1 to 4: 1 `UploadTriesIT` (empty and too large files count); 2 `UploadTurnsTest` (errors, stopped waiting, no leak); 3 see deviation 1; 4 `MallocArenaCheckTest` and section 6 (c).
3. Deviations against permissions: none touches them.
4. Inputs: page and size negative, empty, too large (`PageQueryArgumentResolverTest`).
5. Screens: expense and notice form with a failed and a good file at 390 and 1280 px in en, hi, mr (12 pictures, no sideways scroll, no raw text key; all texts read, two pictures looked at).
6. Nothing weakened: section 4.
7. Clean push: `format:check` and `lint` green, CI 51730605369 green.

## 10. How to run and test
```
cd backend && ./mvnw -Dtest='UploadTurnsTest,PageQueryArgumentResolverTest,MallocArenaCheckTest' -Dit.test='UploadTries*IT,PageLimitWalkIT' -Dsurefire.failIfNoSpecifiedTests=false verify
pnpm --filter @hsp/web exec vitest run src/components/files
tools/load-test/README.md        # the load test
```
`TestNotificationIT` and `TesterSec4IT` run with the unit tests (their names begin with "Test"); a filter on `*IT` for the integration tests misses them.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 0 is built, the exit check T-6 passed, CI 51730605369 green, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q29 have their defaults applied for your review; none is approved |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 1 only (T-7 to T-10)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0 to 5, 7, 9 slice 1 and traps 5 to 7) → `design-sql/V25__complaints.sql` → `03-dev-notes.md` (slice 0) → the latest note in `HANDOFF.md` (developer → developer, 2026-12-25).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` section 6 says PASS three times, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build T-7 to T-10, one commit per task → code, the tests named in design 9 and the slice 1 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: the visibility rule (US-5), tests first. Reuse: `PageQuery`, `AdvisoryLock`, the table of design 1. Watch out: never build a resident answer from the full timeline; person lock before the complaint row; no upload address before slice 3; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 2).
