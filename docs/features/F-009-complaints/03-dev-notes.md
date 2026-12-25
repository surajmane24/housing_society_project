# F-009 Complaints / helpdesk: Developer notes
**Author:** developer · **Date:** 2026-12-25 · **Round:** 1 · **Part:** slice 0 (T-1 to T-6, US-1; sections 1 to 10) slice 1 (T-7 to T-10; sections 11 to 19) and slice 2 (T-10a to T-15; sections 20 to 28). Slices 3 to 7 follow; no upload address for complaints exists yet.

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

# Slice 1 (T-7 to T-10): a complaint exists and is seen by the right people
No messages, no photos, no upload address and no screens yet. The defaults Q1 to Q29 are applied, not approved by the product owner.

## 11. Task checklist (slice 1)
| Task | Commit | Result |
|---|---|---|
| [x] T-7 V25, entities, permissions, error codes, build rule | `9b8fde7` | ✅ |
| [x] T-8 pure rules | `10dec8d` | ✅ |
| [x] T-9 visibility, two views, both lists, both details | `e47b66f` | ✅ |
| [x] T-10 raise a complaint | `3a17918` | ✅ |

**What works (API only):** `GET` and `POST /api/v1/my-complaints`, `GET /api/v1/my-complaints/{id}` for residents with a flat; `GET /api/v1/complaints`, `GET /api/v1/complaints/{id}`, `GET /api/v1/complaints/handlers` for Society Admin and Committee member. Filters, search and sorting of the lists come with T-14.

## 12. Files changed (slice 1)
- **Migration:** `V25__complaints.sql`, unchanged copy of the draft (compared with `diff`).
- **Backend, new:** module `com.hsp.complaint` (`controller`, `service`, `store`, `repository`, `dto`, `entity`).
- **Backend, changed:** `Permission`, `RolePermissions`, `AuditAction` (17 actions), `ErrorCode` (14 codes), `ConstraintErrors`, `messages*.properties` in three languages.
- **Shared:** `openapi.json`, `schema.d.ts` generated again. **Web, mobile:** nothing.
- **Documents:** ADR-007 (dated list changes), registry.

## 13. Reuse (slice 1)
- Reused: `PageQuery`, `AdvisoryLock`, `CallerCheck`, `RequestKeys`, `RequestBodyLimit`, `TextRules`, `FlatRecipients`, `NotificationContacts`, `ResidenceLookup`, `AuditLog`, `DateText`, `BusinessTime`, `AbstractPermissionMatrixIT`.
- Taken out for reuse: `ResidentApiSupport` (tests), from `NoticeApiSupport`.
- New in the registry: the module `complaint` and the five tables.

## 14. Existing tests that were changed (slice 1)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT` | version 25, the five tables, the narrow function | V25 |
| `RolePermissionsTest` | the two new permissions in the expected sets | T-7 |
| `GuardRails`, `GuardRailRulesTest`, `GuardRailBadExamplesTest`, `ArchitectureRulesTest`, `SqlNameRules` | four new rules with a bad example each, new list entries | T-7, T-9, T-10 |
| `PageLimitWalkIT` | at least 21 lists (was 19); its person also gets a flat | the two new lists are in the walk; "my complaints" is refused without a flat |
| `NoticeApiSupport` | general helpers moved to `ResidentApiSupport`, the notice tests themselves are unchanged | no second copy |

## 15. Build and test results (slice 1)
"Local" is a copy of the working tree with its own containers; the code is `3a17918`.

| Suite | Where | Run | Passed | Failed |
|---|---|---|---|---|
| Backend unit | local and CI | 1,362 | 1,362 | 0 |
| Backend integration | CI | 1,663 | 1,662 | 0; 1 skipped (`PeopleTesterIT`, not touched) |
| Backend integration | local, two parts next to each other, 8 timing classes alone | 1,657 | 1,656 | 0; 1 skipped |
| Shared / web unit | local | 850 / 514 | all | 0 |
| Phone unit | local | 273 | all | 0 |
| Browser (Playwright) | CI only | 113 | 113 | 0 |
| `format:check`, `lint`, `typecheck` | local | – | ✅ | – |

CI counts 6 more integration tests, because `TestNotificationIT` and `TesterSec4IT` run in both of its phases. The test classes run were compared with the repository and with the CI log: none is missing.

**CI:** 51732720236 (documents of slice 0) green. **51738056871 (`3a17918`, the last code push): green**, all three jobs. The later commit holds documents only.

**Failures seen while building, all in new tests or the new rule, all fixed before the commit of the task:**
1. `ArchitectureRulesTest.complaintsStayAlone`: "was violated (2 times)", it also read the bad example. The bad examples are left out now.
2. `ComplaintApiShapeTest.noAnswerHasAMobileNumberOrAnEmailAddress`: "Expecting size of: ... to be greater than or equal to 14"; there are 13 types.
3. `ComplaintRaiseIT.aValidComplaint`: "bad SQL grammar", wrong column name of the audit table in the test.
4. `ComplaintReadIT`: `theTwoLists`, `theRaiserGetsNothingInternal`, `theHandlerGetsEverythingWithNames` wrote rows the database refuses (`ck_complaint_targets`, `ck_complaint_entry_text_kind`); `resolvedClosedAndRated` read the clock twice (expected 06:09:01.154, was 06:09:01.121).

**Do the tests notice a mistake?** Three mistakes were put into a copy, one run: "my complaints" without the flat condition, no person lock, the raiser's timeline without its audience. `ComplaintVisibilityIT`, `ComplaintRaiseParallelIT` (13 instead of 5 complaints) and `ComplaintReadIT` failed. With an internal entry in it the resident view answers 500 instead of showing it.

## 16. Deviations from the design (slice 1)
1. **Two view classes instead of one `ComplaintViews`:** `ResidentComplaintViews` and `HandlerComplaintViews`. So a build rule can forbid the first one everything internal.
2. **One more error code, `COMPLAINT_ALREADY_SAVED` (409):** the design asks for 409 for "the same key with other content" but names no code. The answer holds no id.
3. **"Answer by" is cut to whole seconds.** The key of a reminder names the target in seconds; with parts of a second a later comparison would fail.
4. **A person without a flat gets 403 before the form is checked,** not after it.
5. **The refusal of control characters uses the existing text `validation.text`;** the key `validation.safeText` of design 3.3 does not exist.
6. **`raiserActions`** is a field of its own in the handler view (the design says "+ the raiser's actions when isRaiser"). `ResidentEntry` has its own list of kinds, so an internal kind has no name there.
7. **"Past target" and "missed" begin after the target moment,** not at it, because design 5.4.2 counts "now ≤ solve by" as met.
8. **Left for the task that uses them:** `viewsOf(pairs)` and `societiesWithWork` (slice 4), "is Society Admin" in `ComplaintHandlers` (slice 4), marking Inbox items as read (T-20).

## 17. Known limitations and open questions (slice 1)
- **For the architect or Manager, before slice 2:** `stateVersion` is in the resident view and rises with steps the raiser must not see (assign, "Work given to", category). From slice 2 on he could notice that something hidden happened (AC-4.4), and his "Yes, it is solved" could be refused with "changed by someone else" because of a hidden step. No effect in slice 1, because no steps exist.
- The limit of 10 not closed complaints also counts complaints of a flat the person has left. He cannot see or withdraw those any more.
- A field `photoIds` in the form has no effect until slice 3.
- The Hindi and Marathi texts are drafts of the developer.
- Not measured here: the time limits of AC-2.10, AC-4.9 and AC-6.9 (T-15).

## 18. Self-verification (slice 1)
| ID | Status | Evidence |
|---|---|---|
| AC-2.2 | ⚠️ message to the handlers comes in slice 4 | `ComplaintRaiseIT.aValidComplaint`, `numbersRiseInEachSociety`; `ComplaintRaiseParallelIT.manyPeopleGetDifferentNumbers` |
| AC-2.3 | ⚠️ server part | `ComplaintRaiseIT.aFlatThatIsNotMine`, `ComplaintRulesTest.aFlatAndACommonAreaExcludeEachOther` |
| AC-2.4 | ✅ server | `ComplaintRulesTest`, `ComplaintRaiseIT.everyFieldErrorAtOnceAndNothingSaved` |
| AC-2.5 | ⚠️ server part, screens later | `ComplaintRaiseIT.textsAreStoredAsTyped` |
| AC-2.6 | ⚠️ messages later | `ComplaintRaiseIT.theSameFormTwice`, `ComplaintRaiseParallelIT.oneFormTenTimesIsOneComplaint` |
| AC-2.7, AC-2.8 | ✅ server | `ComplaintRaiseIT.aFlatThatIsNotMine`, `withoutAFlatNothing` |
| AC-2.9 | ✅ | no address changes these fields; `ComplaintApiShapeTest` |
| AC-4.1, AC-4.6 | ✅ server | `ComplaintReadIT.theTwoLists` |
| AC-4.3 | ⚠️ photos in slice 3 | `ComplaintReadIT.theRaiserGetsNothingInternal`, `resolvedClosedAndRated` |
| AC-4.4 | ✅ server; see the question in section 17 | `ComplaintReadIT.theRaiserGetsNothingInternal` (text of the answer), `ResidentViewShapeTest`, two build rules |
| AC-4.5 | ⚠️ server gives an empty list, the texts are screens | `ComplaintVisibilityIT` |
| AC-5.1, AC-5.3, AC-5.4, AC-5.8 | ✅ | `ComplaintVisibilityTest.whoSeesWhat` (21 kinds of person), `ComplaintVisibilityIT.theRaiserAndTheHandlers`, `nobodyElse`, `theOwnerDoesNotSeeWhatHisTenantOrFamilyRaised` |
| AC-5.2 | ✅ for the addresses that exist | `ComplaintVisibilityIT.withoutALoginNothing` |
| AC-5.5 to AC-5.7 | ✅ | `ComplaintVisibilityIT.theRaiserMovesOutAndIn`, `theRaiserLeavesTheSociety`, `aDeactivatedPersonSeesNothing` |
| AC-5.9 | ✅ | `ComplaintVisibilityIT.aRoleIsGivenAndTaken`, `ComplaintReadIT.aHandlerWithAComplaintOfHisOwn` |
| AC-5.10 | ✅ for lists and details | `ComplaintVisibilityIT.anotherSocietySeesNothing`, `RlsInventoryIT` |
| AC-5.12, AC-5.13 | ⚠️ photos, search, numbers and messages follow | `ComplaintVisibilityIT`; build rule `COMPLAINT_WHO_ONLY_IN_THE_APPROVED_LIST` |
| AC-6.1, AC-6.5, AC-6.6 | ✅ server | `ComplaintReadIT`, `ComplaintApiShapeTest` |
| AC-6.7 | ⚠️ screens later | – |
| AC-6.8 | ✅ server | `ComplaintPermissionMatrixIT`, `ComplaintReadIT.theHandlerAddressesAreForHandlers` |
| AC-8.6 | ⚠️ the rule; the addresses come in slice 2 | `ComplaintStatusPolicyTest` (every action, status and side) |
| AC-13.1 to AC-13.3 | ✅ | `ComplaintTargetTimesTest`, `ComplaintRaiseIT.aValidComplaint` |
| AC-13.14 | ✅ | `ComplaintTargetsTest` |
| AC-15.1, AC-15.2 | ✅ | `ComplaintLimitsIT`, `ComplaintRaiseParallelIT.twentyOfOnePersonAreFive` |
| AC-15.4 | ⚠️ photo count in slice 3 | `ComplaintBodyLimitIT` |
| AC-16.1, AC-16.9 | ✅ | `RlsInventoryIT`, `ComplaintSchemaIT`, `ArchitectureRulesTest.complaintsStayAlone` |
| AC-16.2 | ⚠️ the 6 addresses of this slice | `ComplaintPermissionMatrixIT` |
| AC-16.8 | ⚠️ page limit yes, words on screens later | `PageLimitWalkIT` |

**Self-check list**
1. Every viewer: 21 kinds of person for a flat complaint and for a common area; the lists, the details and the rule for people who are not the caller must agree (`ComplaintVisibilityIT.sees`). JSON only; there are no messages yet.
2. Traps: 5 build rules and `ComplaintReadIT`; 6 `ComplaintVisibilityTest.aHandlerWhoRaisedItIsBoth`; 7 raising takes the person lock and no complaint row; `ComplaintLock` and `findForUpdate` say the order for slice 2.
3. Deviations against permissions: none widens who sees what.
4. Inputs: empty form, wrong category, control and format characters, HTML, too long texts, a wrong key, a body above 32 KB. There are no amounts.
5. Screens: none changed.
6. Nothing weakened: section 14.
7. Clean push: section 15.

## 19. How to run and test (slice 1)
```
cd backend && ./mvnw -Dtest='Complaint*Test,ResidentViewShapeTest,GuardRail*Test' -Dit.test='Complaint*IT,PageLimitWalkIT' -Dsurefire.failIfNoSpecifiedTests=false verify
```
Test data: `ComplaintApiSupport` writes complaints in any state. After a change of an address: `OpenApiSpecExportIT`, then `pnpm --filter @hsp/shared gen:api`.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 is built, CI 51738056871 green, status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q29 have their defaults applied for your review; none is approved. For the Manager or architect: the question about `stateVersion` (`03-dev-notes.md` section 17), best answered before T-11 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 2 only (T-11 to T-15)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-6 to US-13) → `02-design.md` (sections 3, 5.4.2, 5.4.3, 7, 9 slice 2 and traps 6 to 9) → `03-dev-notes.md` (sections 11 to 19) → the latest note in `HANDOFF.md` (developer → developer, slice 1).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `com.hsp.complaint` exists with `ComplaintVisibility`, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build T-11 to T-15, one commit per task → code, the tests named in design 9 and the slice 2 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: a hidden step must not show in the resident view (`stateVersion`, ask first), tests first. Reuse: `ComplaintVisibility.findForUpdate`, `ComplaintStatusPolicy`, `ComplaintLock`, `ComplaintRules.require`, `ComplaintApiSupport`. Watch out: person lock before the complaint row; a note changes nothing the raiser gets; no upload address and no messages in this slice; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 3).

## 20. Task checklist (slice 2)
| Task | Commit | Result |
|---|---|---|
| [x] T-10a amendment 0.7 in the slice 1 code | `807eaee` | ✅ |
| [x] T-11 steps of the committee | `4fb6829` | ✅ |
| [x] T-12 steps of the raiser, rating | `2117c0e` | ✅ |
| [x] T-13 comments, replies, notes | `7c66d2f` | ✅ without photos |
| [x] T-14 filters, search, figures, taking a text away | `ad9b8c2` | ✅ |
| [x] Extra, asked by the coordinator: four tests that could fail by chance | `00eb8fc` | ✅ |
| [x] T-15 matrices, isolation, audit, log, timing | `2407492`, `a6680fe` | ✅ |
| [x] After T-15: `NoticeTimingIT` red by chance; a sharper test for the lock of the person | `4335b67`, `5e8f573` | ✅ |

**What works (API only):** everything of US-7 to US-13 that needs no photo, message or job. New addresses for residents: `comments`, `confirm`, `not-solved`, `withdraw`, `rating`, and `show` and `q` on "my complaints". For handlers: `assignee`, `work-given-to`, `start`, `resolve`, `reopen`, `category`, `entries`, `removals`, `figures`, and the filters, search and sorting of the list. No upload address, no message, no job, no screen.

## 21. Files changed (slice 2)
- **Migration:** none; `V25__complaints.sql` is not touched, there is no V26.
- **Backend, new:** `ComplaintSteps`, `ComplaintHandlerService`, `ComplaintRaiserService`, `ComplaintEntryService`, `ComplaintRemovalService`, `ComplaintFigures`, `ComplaintSpecifications`, `ComplaintListFilter`, `ComplaintNumbers` and the forms in `dto`.
- **Backend, changed:** the rest of `com.hsp.complaint`; `ConstraintErrors`; `FlatRecipients`, `FlatRepository` (`flatIdsByLabel`); `NotificationContacts` (`memberIdsByName` with a limit of the caller's choice); **`MemberRepository.findIdsByNamePattern` (written again, same result, see section 24)**; `messages*.properties` (`complaint.status.*`, `validation.range`).
- **Shared:** `openapi.json`, `schema.d.ts` generated again. **Web, mobile:** nothing.

## 22. Reuse (slice 2)
- Reused: `ComplaintVisibility`, `ComplaintStatusPolicy`, `ComplaintLock`, `RequestKeys`, `CallerCheck`, `SearchText`, `PageQuery.toPageable`, `TextRules`, `AuditLog`, `AbstractPermissionMatrixIT`.
- New in the registry: the services above, `FlatRecipients.flatIdsByLabel`, `memberIdsByName(text, max)`.

## 23. Existing tests that were changed (slice 2)
None was removed, skipped or loosened.

| Test | Change | Reason |
|---|---|---|
| `ResidentViewShapeTest`, `GuardRails`, `GuardRailBadExamplesTest` with `ResidentBadViews` | `statusVersion` in, `stateVersion` out and forbidden | amendment 0.7 |
| `ComplaintReadIT`, `ComplaintLimitsIT`, `ComplaintStatusPolicyTest` | cases added | amendment 0.7 |
| `ComplaintRaiseIT` | two helper methods moved to `ComplaintApiSupport`, no check changed | no second copy |
| `ComplaintPermissionMatrixIT`, `ComplaintApiShapeTest` | new addresses and a new case added | T-11 to T-15 |
| `NoticeFilesIT.noMetadataNoName` | looks for "flat", "302 legal", "legal", "img_1", ".pdf" and more, any case, instead of "302"; also checks that there are two rows | "302" can stand in an id, a hash or a time: CI 51744560711 was red because of `stored_at` "...00.030214". No name had leaked. The check of the upload answer had the same flaw |
| `NotificationRequestRulesIT` (OBS-2) | "12345.67" and "12,345" instead of "12345" | the whole row holds ids, a hash and times |
| `OneTimeSecurityTesterIT` (hidden bill) | ids and times are cut out before "10000" is looked for | the same |
| `NoticeTimingIT` | `analyze` of two tables after the load; limits and checks unchanged | CI 51761305555 was red, "feed, first page" 3,162 ms (11 to 49 ms in earlier runs). Tried in my copy: when the database gathers its statistics in the middle of the load, it plans for 0 rows and the feed takes 3.8 to 4.0 s; with fresh statistics 0.06 s |
| `PaymentsSecurityTesterIT` (exponents) | the request id is cut out before "e999" is looked for | `e999` is also four hex digits |

**Looked for the same pattern in all backend tests, and in web, phone and shared tests.** Left as they are: checks of texts that hold no ids or times, and the checks that a 6-digit login or confirmation code is in no log or row (`LoginCodeIT`, `EmailConfirmationIT`). A chance hit there is possible but very rare (estimated well below 1 in 100 for the whole log of a test, not measured), and cutting ids out of a log would weaken a security check.

## 24. Build and test results (slice 2)
"Local" is my own copy of the working tree with its own containers.

| Suite | Run | Result |
|---|---|---|
| Unit | local, `2407492` | 1,358, 0 failures (the 6 more of CI are two classes named `Test...`, which CI runs in both phases; every class has the same number) |
| Integration without timing | local, `2407492` | 0 failures, 2 skipped: the known one of `PeopleTesterIT`, and `E2eFixtureFiles`, which is no test of the suite and came in through my filter |
| Timing, 9 classes alone | local, `2407492` | 12, 0 failures |
| Name lookup: `people`, `notification`, list and timing of complaints, 52 classes | local, `a6680fe` | 270, 0 failures, 1 skipped (known) |
| **Backend, whole suite** | **CI 51772894904, `a6680fe`** | **1,364 unit and 1,755 integration, 0 failures, 1 skipped (known)** |
| Shared; web | local | 850; 514, 0 failures |
| Phone | local | 273, 0 failures, in the third run (below); CI 273 |
| Playwright | CI | 113, 0 failures |
| `typecheck`, `lint`, `format:check` | local and CI | clean |

No test class of the repository was left out: compared by name. The whole backend suite did not run locally again after `a6680fe`; CI did that.

**CI runs:** 51758056153 (`7c66d2f`) and 51759881189 (`00eb8fc`) were replaced by the next push; 51761305555 (`2407492`) red, `NoticeTimingIT` (section 23); 51767348785 (`5e8f573`) red, `ComplaintListIT` (failure 5 below); **51772894904 (`a6680fe`) green.**

**Phone tests on this computer:** the first run had 4 failures and the second 1, each time other tests: `BillScreen`, `LoginScreen`, `NoticeLists` and the navigation guards with "Exceeded timeout of 15000 ms", `PeopleScreen` with "Unable to find an element with text". No phone file changed in this slice, the four files passed alone (52), and the whole suite passed with two workers.

**Timing** (`ComplaintTimingIT`; 50,000 complaints with the text profile of design 10.4; limit 3,000 ms each; code `a6680fe`). "Local" is the class first in a fresh database, nothing else running; "CI" is run 51772894904, inside the whole suite:
| What | Local ms | CI ms |
|---|---|---|
| Raise a complaint (AC-2.10; the first request of a cold server) | 543 | 15 |
| "My complaints" of a person with 200; with search | 128; 53 | 7; 3 |
| One complaint with 100 comments, as raiser; as handler (AC-4.9) | 44; 109 | not noted |
| List, first page; last page of 100 | 104; 68 | not noted |
| Each filter alone (14 cases) | 54 to 83 | not noted |
| Sorted by "Solve by", up; down | 115; 108 | 65; 66 |
| Search: word in 1,000 rows; in none; two letters | 290; 130; 142 | 143; 72; 75 |
| Search: a name that all 6,000 residents have (before the change below: **3,975 to 5,802** local) | 220 | 103 |
| Search: flat label; number; with two filters and sorting | 152; 148; 95 | 74; 72; 38 |
| Figures; who can be assigned | 62; 25 | 10; not noted |

Each figure is one request. The highest value seen for the first search of a run was 1,115 ms, once, with the recording of plans switched on. The 1.0 s of the architect was for 50,000 descriptions of 2,000 characters; the test has the 1,000 long ones of the design's profile.

**Failures seen while building:**
1. **A real one: `ComplaintTimingIT`, a name that all residents have: 4,390 ms.** My first diagnosis was wrong. I blamed the 6,000 ids that went to the database as 6,000 parameters and changed them to one array (`2407492`); the next run was fast, but only because other classes had run before in the same database. Alone in a fresh database it was 4,039 ms again. The recorded plan showed the cause: `MemberRepository.findIdsByNamePattern` expects one person, finds 6,000, and reads all members once for each (36 million comparisons). A production database with one big society can choose the same plan. The query now reads each name by the key of its member. It also serves the search of the message log (F-010); the result is the same. The array stays, because a list of parameters is slow too once the database reuses a plan (5.6 s, tried on a separate database).
   The first form of the new query started from `Person` and was refused by `GuardRailRulesTest.noQueryFromAPlatformEntityOutsideItsRepository`. It starts from `Member` now; the rule is not changed.
2. **A real one: `ComplaintRatingIT.starsAndText`, "expected 400 but was 200":** 4.5 stars were saved as 4, because the JSON reader cuts decimals. The form reads a decimal now and refuses it.
3. `ComplaintHiddenStepsIT` (`NullPointerException` in a helper), `ComplaintStepsIT.startResolveReopenResolve` (a start has no text, the test expected no entry for it), `ComplaintListIT` (8), `ComplaintAuditIT`, `ComplaintVisibilityTableIT.theTableForTheRaiserHimself`, `ComplaintTimingIT` ("409", the person with 200 already had more than 10 open): test data the database or a limit rightly refused.
4. `ComplaintLogIT`: the marker was in the address of my own request, and the address is logged. No text of a complaint was in the log.
5. CI 51767348785: `ComplaintListIT.aNameThatManyHave`, `DuplicateKeyException` `+917700000001`: a mistake of mine, the same made-up mobile numbers as in `ComplaintTimingIT`, seen only when that class runs first. The list test has its own numbers now.
6. Two builds did not compile (a missing import, an unclear type in a test).

**Mistakes put in on purpose** (in my copy): a hidden step that moves the date the raiser sees; a removal that raises `stateVersion`; the raiser compared with `stateVersion`: all three noticed. Comments without the lock of the person were **not** noticed at first, because the test used two complaints and their row locks hid it. `ComplaintEntryIT.theTwentiethOnTenComplaintsAtTheSameMoment` closes the gap: without the lock it lets 3 through instead of 1.

## 25. Deviations from the design (slice 2)
1. **What is there already changes nothing:** the same assignee, the same "Work given to", the same category, or taking off an assignee when there is none is answered with 200, without an entry, a new number or an audit row.
2. **A handler with a flat who is not the raiser gets 403 on every step of the raiser** (AC-9.8), other residents 404. A handler without a flat gets 403 as well.
3. **`COMPLAINT_STEP_NOT_POSSIBLE` carries `complaintStatus`,** not `status`: `status` is the HTTP status of every problem answer.
4. **A second guard for the same key on two complaints at the same moment:** the row locks do not meet there, so the unique index decides. `ConstraintErrors` turns it into 409 `COMPLAINT_ALREADY_SAVED`, never a 500.
5. **The answer of `figures` is called `HandlerComplaintFigures`,** not `ComplaintFiguresView`, because a build test asks for the prefix `Handler` on every handler answer.
6. **`assigned=NONE` finds complaints that are not closed,** so that it is what the number "Unassigned" counts (AC-6.4).
7. **`memberIdsByName` got a version with a larger limit** (20,000). The existing one stops at 500 names and would have lost complaints.
8. **A new text `validation.range`** ("Must be between 1 and 5"). A decimal number of stars is refused.
9. **Days of the filter** must lie between 2000 and 2099; `to` before `from` is an error at `to`.
10. **AC-10.10 and the design differ:** the raiser who sends a note to his own address gets 400 (design 9, T-13), at the handler address 403. Built as the design says; nothing is stored in either case.
11. **A query of another module was changed:** `MemberRepository.findIdsByNamePattern` (section 24, failure 1). Same result, other way of reading; the message log of F-010 uses it too.

None of them widens who sees what.

## 26. Known limitations and open questions (slice 2)
- Photos, messages, the automatic closing and the screens are missing by plan. `photoIds` and the removal target `PHOTO` do not exist yet.
- Accepted rest R-8: at 100 comments and notes the raiser reads the text of the limit and can conclude that notes exist. The button does not show it.
- The Hindi and Marathi texts (`complaint.status.*`, `validation.range`) are drafts of the developer.
- For the business analyst or Manager, not blocking: point 10 of section 25, whether AC-10.10 is met by 400.
- Q1 to Q30 have their defaults applied; none is approved.

## 27. Self-verification (slice 2)
"Server" means: the screens follow in slices 5 and 6.

| ID | Status | Evidence |
|---|---|---|
| AC-2.6 | ⚠️ messages later | `ComplaintRaiseIT.theSameFormTwice` |
| AC-2.10, AC-4.9, AC-6.9 | ✅ | `ComplaintTimingIT` |
| AC-4.2 | ✅ server | `ComplaintListIT.myComplaintsShowNotClosedFirst`, `searchInMyComplaints`, `myComplaintsKeepTheirOrder` |
| AC-4.4 | ✅ server | `ComplaintHiddenStepsIT` (byte for byte), `ResidentViewShapeTest`, build rules |
| AC-5.10 | ✅ | `ComplaintIsolationIT` |
| AC-5.14 | ⚠️ photo columns in slice 3, "Open" in slice 4 | `ComplaintVisibilityTableIT` |
| AC-6.2, AC-6.3 | ✅ server | `ComplaintListIT` |
| AC-6.4 | ✅ server | `ComplaintFiguresIT.theNumbersAreWhatTheListShows` |
| AC-7.1 to AC-7.4 | ⚠️ the message to the assignee in slice 4 | `ComplaintAssignIT` |
| AC-7.5 | ⚠️ reminders in slice 4 | `ComplaintAssignIT.anAssigneeWhoLostTheRole`, `ComplaintListIT.assignedTo`, `ComplaintFiguresIT` |
| AC-7.6 | ✅ | `ComplaintStepsRaceIT.ofTwoHandlersOneWins`, `aHandlerNoticesTheHiddenStepOfAnother` |
| AC-8.1 to AC-8.5 | ⚠️ messages later | `ComplaintStepsIT`, `ComplaintHiddenStepsIT.aCategoryChangeShowsTheCategoryOnly` |
| AC-8.6 | ✅ server | `ComplaintStepsIT.whatIsNotPossible`, `ComplaintRaiserStepsIT.whatIsNotPossible` |
| AC-8.7 | ✅ server | `ComplaintStepsIT.anOldPage`, `ComplaintRaiserStepsIT.anOldPage`, `hisStepIsNoticedByTheHandlers`, `atTheSameMomentAsAHandler` |
| AC-8.8 | ✅ | `ComplaintStepsRaceIT.aHandlerWhoLosesHisRightWhileHeWaits`, `ComplaintStepsIT.whoIsNoHandler` |
| AC-8.9 | ✅ server | `ComplaintStepsIT.theSameRequestTwice`, `ComplaintStepsRaceIT.oneRequestTenTimesIsOneStep`, `oneKeyForTwoComplaintsAtTheSameMoment` |
| AC-9.2 to AC-9.4 | ⚠️ messages later | `ComplaintRaiserStepsIT.yesItIsSolved`, `noItIsNotSolved`, `withdraw` |
| AC-9.7 to AC-9.9 | ✅ server | `ComplaintRaiserStepsIT.whatIsNotPossible`, `onlyTheRaiser`, `aHandlerWhoIsTheRaiser`, `atTheSameMomentAsAHandler` |
| AC-10.1, AC-10.3 to AC-10.7 | ⚠️ messages later | `ComplaintEntryIT`, `ComplaintHiddenStepsIT.aNoteIsNotNoticed` |
| AC-10.8, AC-10.9 | ✅ server | `ComplaintEntryIT.twentyInAnHour`, `aHundredOnOneComplaint`, `thirtyAtTheSameMoment`, `theSameRequestTwice` |
| AC-10.10 | ⚠️ section 25 point 10 | `ComplaintEntryIT.wrongTextsAndKinds`, `whoMayNotWrite` |
| AC-11.2, AC-11.4 to AC-11.6 | ⚠️ for texts; photos in slice 3 | `ComplaintTextRemovalIT` |
| AC-12.1 to AC-12.3 | ✅ server | `ComplaintRatingIT` |
| AC-12.6, AC-12.7 | ✅ server | `ComplaintFiguresIT.theAverageOfNinetyDays`, `ComplaintTextRemovalIT.theTextOfARating` |
| AC-13.4 to AC-13.6 | ✅ server | `ComplaintTargetsIT` |
| AC-15.2 | ✅ (Q30 default) | `ComplaintLimitsIT.complaintsOfAFlatHeLeftDoNotCount` |
| AC-15.3 | ⚠️ photos in slice 3 | `ComplaintEntryIT` |
| AC-16.2 to AC-16.5 | ⚠️ for the 20 addresses of slices 1 and 2 | `ComplaintPermissionMatrixIT`, `ComplaintAuditIT`, `ComplaintLogIT` |

**Self-check list**
1. Every viewer: 21 kinds of person, against flat and common area in four statuses (`ComplaintVisibilityTableIT`). JSON only.
2. Traps: 7 person lock first (`ComplaintEntryService`), 8 `ComplaintEntryIT.notes`, 9 `ComplaintAssignIT.anAssigneeWhoLostTheRole`, 16 `ComplaintApiShapeTest.twoNumbersForTwoFamilies`, 17 `ComplaintRaiserStepsIT.hisStepIsNoticedByTheHandlers`, 18 `ComplaintStepsIT.whatEachStepMoves`, 19 `ComplaintStepsIT.aKeyThatWasUsedForSomethingElse`, 20 `ComplaintHiddenStepsIT` and `ResidentViewShapeTest`. The number of the raiser rises on both ways of reopening: `ComplaintRaiserStepsIT.noItIsNotSolved` (2, 3, 4, 5, 6, 7).
3. Deviations against permissions: none widens who sees what.
4. Inputs: empty, too long, control and format characters, HTML, `=1+1`, 4.5 stars, `1e999`, negative numbers, extreme days.
5. Screens: none changed.
6. Nothing weakened: section 23.
7. Clean push: section 24.

## 28. How to run and test (slice 2)
```
cd backend && ./mvnw -Dtest='Complaint*Test,ResidentViewShapeTest,GuardRail*Test' -Dit.test='Complaint*IT,!ComplaintTimingIT' -Dsurefire.failIfNoSpecifiedTests=false verify
cd backend && ./mvnw -Dtest=NoSuch -Dit.test=ComplaintTimingIT -Dsurefire.failIfNoSpecifiedTests=false verify   # alone
```
`ComplaintApiSupport`: `done` and `act` are steps of a handler, `answered` and `answer` steps of the raiser, each with the right number.
