# F-007 Expense management: Developer notes
**Author:** developer · **Date:** 2026-12-23 · **Round:** 1 · **Covers:** slice A (T-A0 to T-A6, file storage; sections 1 to 9) and the backend of slice B (T-B1 to T-B5; section 10). T-B6 to T-B8, slice C and T-END follow.

## 1. Task checklist
- [x] T-A0 `RequestKeys`, `FinancialYear` in common, download headers, request body limit: `ffad701`
- [x] T-A1 V21, `StoredFile`, narrow function: `e26e76c`; its missing line in `PlatformTablesRlsIT`: `be0cc29`
- [x] T-A2 S3 client, settings, start checks, test storage, CI: `7e0d500`
- [x] T-A3 kind by content, picture cleaning, file policy: `0750346`
- [x] T-A4 `FileStorageService`: `897ec31`
- [x] T-A5 `FilePurgeJob`: `2b46611`
- [x] T-A6 build rules, registry, README: `ba7e86f`
- [x] T-B1 V22, entities, permissions, audit actions, error codes, lock: `c428e88`
- [x] T-B2 `ExpenseRules`, `ExpenseStatusPolicy`: `95848a3`
- [x] T-B3 enter, change, cancel, bill files, audit: `c957eea`
- [x] T-B4 list, details, `ExpenseFigures`, summary: `f74f42b`
- [x] T-B5 matrix, isolation, audit and log content: `7eeddc7`
- [ ] T-B6 to T-B8 (shared, web, mobile), T-C1 to T-C4, T-END

## 2. Files changed
- **Backend, new:** `com.hsp.common.storage` (public: `FileStorageService`, `FilePolicy`, `FileKind`, `OwnerRef`, `StoredFileInfo`, `AttachResult`, `FileContent`, `FileRefusal`) and its `internal` package (`StoredFile`, `StoredFileRepository`, `StoredFileStore`, `ObjectStore`, `S3ObjectStore`, `StorageConfig`, `StorageProperties`, `StorageStartupCheck`, `FileUploadCheck`, `FileSniffer`, `PdfCheck`, `JpegSegments`, `ExifOrientation`, `ImageCleaner`, `FilePurgeJob`); `com.hsp.common.web.RequestBodyLimit`, `RequestBodyLimitFilter`.
- **Backend, changed:** `RequestKeys` (now `common.web`), `FinancialYear` (now `common.time`), `FileResponses` (two headers), `StartupSettingsGuard` (storage settings), `ErrorCode` + 3 message files (`FILE_REFUSED`, `FILE_NOT_FOUND`, `FILE_LIMIT_REACHED`, `FILE_STORAGE_UNAVAILABLE`), `ConstraintErrors`, `application*.yml`, `pom.xml` (AWS SDK 2.61.6).
- **Shared, web, mobile:** none. `openapi.json` does not change (no endpoint yet). `web/src/lib/csp.ts` is untouched.
- **Migrations:** `V21__file_storage.sql`.
- **Other:** `.env.example`, `README.md` ("File storage"), `.github/workflows/ci.yml` (e2e job starts the S3 server and proves that the bucket is ready).

## 3. Reuse
- Reused: `AdvisoryLock`, `SocietyContext.runAs`, `CurrentUser`, `HspException.with`, `ValidationFailedException`, `ConstraintErrors`, `HspRepository`, `BaseEntity`, the job pattern of `NotificationCleanupJob`, `TestLogin`, `OwnerJdbc`, `MutableClock`, `RlsInventoryIT`.
- New reusable components (registry updated: yes): see `docs/FEATURE_REGISTRY.md`, rows with F-007.

## 4. How to run & test locally
```
pnpm infra:up                      # PostgreSQL, S3 server, Mailpit
cd backend && ./mvnw verify        # needs Docker; the tests start their own S3 server
./mvnw -Dtest=ImageCleanerTest,FileSnifferTest -Dit.test='FileStorage*IT,FilePurgeJobIT' -Dsurefire.failIfNoSpecifiedTests=false verify
```
Slice A has no endpoint, so there is nothing to click yet. The local backend writes `File storage: bucket hsp-local is ready` at its start.

## 5. Build & test results
Full backend suite on 2026-12-23, on the working tree with T-A4 to T-A6 (three parallel parts, timing classes alone afterwards):

| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend, unit and integration | 2,030 | 2,029 | 0 | 1 (`PeopleTesterIT.aResidentGets403EvenForABadBody...`, switched off since F-002 for its BUG-5) |
| Backend, the 6 timing classes | 9 | 9 | 0 | 0 |
| `pnpm format:check`, `pnpm lint` | | green | | |

`openapi.json` made by the run is the same as the committed one. Front-end tests were not run locally (no front-end file changed).

**CI is not green yet.** The last run is 51341973310 on `0750346` (T-A3): e2e and frontend green, backend red with 1 failure of 1,184 integration tests, `PlatformTablesRlsIT`. The fix is in the working tree and green locally. The commit and push of the fix and of T-A4 was refused by the permission system of the developer's session, so nothing after `0750346` is committed or pushed.

**Update, 2026-12-23 (main session):** the product owner approved the commit and push; the fix is `be0cc29`, T-A4 to T-A6 are `897ec31`, `2b46611` and `ba7e86f`. Slice B starts only after a green CI run on them.

### The points the architect had not tried
| Point | Result |
|---|---|
| SDK inside the Spring Boot application | Works: `S3ObjectStoreIT` uses the bean of the running application; both profiles (test and production-like) start with it |
| SeaweedFS under Testcontainers | Works: one container per test run (`TestStorage`), keys from a copied file, several buckets |
| SeaweedFS in CI | Works: the e2e job of run 51341973310 (T-A3) is green with the step "the file storage is ready"; the backend job ran the storage tests of T-A1 to T-A3 without a failure in them |
| Exif orientations 5 and 7 | Right. In the tests by explicit pixel maps written from the words of the Exif standard. Independent: `Landscape_5` to `_8` of recurser/exif-orientation-examples (MIT) through our `ImageCleaner`, compared with sample 1: mean difference about 4 of 255 (JPEG noise); Pillow gives the same. The samples are not in the repository |
| Versioned and public bucket (also not tried before) | Both stop a strict start: `StorageStartupCheckIT`, real buckets, versioning on and paused |
| Memory (extra) | Three 50-megapixel progressive JPEGs at once in a 512 MB heap: 4.5 s, 4.6 s and 8.7 s (the third waited for a place) |

## 6. Deviations from design (and why)
1. **V21 has three more `IS NOT NULL`** (`ck_stored_file_picture`: width, height; `ck_stored_file_shape`: position). A CHECK whose answer is NULL lets a row in, so the design's text accepted a JPEG without a size and an attached file without a place. Found by `StoredFileSchemaIT`. `design-sql/V21__file_storage.sql` is the architect's file and still has the old text.
2. **`FilePurgeJob` calls the storage outside the database transaction** (design 5.1.6: "own transaction with the row locked"). Trap 4 says no transaction around storage calls; one call may take 10 s. The status is read again under a lock before `PURGED`; deleting twice is harmless.
3. **The job stops calling a storage that failed 5 times in a row**, rests a failed upload for 1 minute (its bytes may still arrive), and gives an abandoned upload 1 minute more than 12 hours.
4. **Subsampling step** is the smallest step that keeps at most (2 x maxSide)² pixels. The design's formula decodes a 7,999-pixel picture completely (about 150 MB of heap each).
5. **A cut-off JPEG is `UNREADABLE`** by our own look for its end mark: the JDK fills the rest with grey and only warns.
6. **The test profile has an address that never answers** instead of `localhost:9000` (design 5.1.7), so a forgotten test set-up cannot reach the product owner's storage (trap 11).
7. **Error codes and backend texts of files** came with T-A3 instead of T-B1 (needed by the code). The shared front-end texts stay with T-B6.
8. **"Remove" of a never-saved upload** makes the file unusable at once; its bytes go with the next purge run (at most an hour), not in the same request.
9. `StorageStartupCheck` does nothing for the operator commands `setup` and `change-mobile`.
10. `FilePolicy` also limits `maxSide` (4,000), `maxPixels` (50 million) and `maxPendingPerUploader` (100).

### Changed old tests (AC-9.10)
| Test | Change | Why |
|---|---|---|
| `FinancialYearTest`, `BillRunFailureIT`, `LedgerSupport`, `PaymentIT` | import lines (and the package of the first) | the two classes moved |
| `HealthAndFlywayIT` | version 21, table `stored_file` | new migration |
| `RlsInventoryIT` | line `stored_file` | new table |
| `PlatformTablesRlsIT` | `societies_with_file_work` added to the list of narrow functions | new function of V21. The list was 15, the database had 16. The new name gets the same four checks (owner, SECURITY DEFINER, fixed search path, right to run) and the count still must be equal. I missed it in T-A1; CI run 51341973310 found it |
| `GuardRails`, `SqlNameRules`, `GuardRailRulesTest`, `GuardRailBadExamplesTest` | entries for `StoredFileStore` and `FilePurgeJob`; four new rules with bad examples | new narrow path, new rules |
| `StartupSettingsGuardTest`, `StartWithoutSenderIT`, `ProductionLikeConfig` | valid storage settings; 19 new refusals | the guard asks for them now |
| `TestImagesTest`, `AbstractIntegrationTest` | S3 image, `TestStorage` | new container |

No test was removed, disabled or loosened.

## 7. Known limitations
- `RATE_LIMITED` has a text about login codes ("before you ask for a new code"). It is also the answer to the 61st upload in an hour: slice B should give the screen its own text.
- A list of more than 5 file ids answers with the general length text ("Length must be between 0 and 5").
- With three very large pictures at once the third can wait more than 5 seconds and then gets 503 `FILE_STORAGE_UNAVAILABLE`; trying again works.
- SeaweedFS makes a missing bucket on the first write (AWS does not). The strict start check refuses a missing bucket, so this matters only locally.
- Not tried: real AWS S3, HEIC from a phone, a browser (slice B).
- A CMYK JPEG is refused as "cannot be read" (design).

## 8. Self-verification
| ID (AC / T) | Status | Evidence |
|---|---|---|
| T-A0 to T-A6 | ✅ | section 1 and 5 |
| AC-2.2 | ⚠️ | server part done: `FileSnifferTest`, `ImageCleanerTest`, `FileStorageServiceIT.refusedFilesLeaveNothing`; endpoint and screen in slice B |
| AC-2.4 | ⚠️ | `ImageCleanerTest` (segments, marker texts, orientations 1 to 8), `FileStorageServiceIT.aPhotoIsStoredCleanAndComesBackThroughItsOwner`; download over HTTP in slice B |
| AC-2.5 | ⚠️ | `StoredFileSchemaIT.noNameColumn`, `FileStorageServiceIT.theKeyIsMadeOfIds`; made name and logs in slice B |
| AC-2.6 | ⚠️ | `FileResponsesTest` (headers); screens in slice B |
| AC-2.8 | ⚠️ | `S3ObjectStoreIT.unsignedRefused`, `StorageStartupCheckIT.aPublicBucketStopsAStrictStart`; no links exist; HTTP 401 in slice B |
| AC-2.10 | ⚠️ | unreadable at once: `FileStorageServiceIT.aSaveSetsExactlyTheseFilesAndPlacesStay`; really gone: `FilePurgeJobIT`; audit row in slice B |
| AC-2.12 | ⚠️ | `FileStorageFaultIT`; texts on the screens in slice B |
| AC-2.13 | ⚠️ | `FileStorageServiceIT.pendingLimit`, `FileAttachConcurrencyIT.theLimitHoldsForManyUploadsAtOnce`; endpoint in slice B |
| AC-9.1 | ⚠️ | `stored_file`: `RlsInventoryIT`, `PlatformTablesRlsIT`; tables of V22 in slice B |
| AC-9.3 | ⚠️ | `FileStorageIsolationIT`, `FileAttachConcurrencyIT`; through the endpoints in slice B |
| AC-9.7 | ⚠️ | `RequestBodyLimitFilterTest`, `RequestBodyLimitIT`, `FileStorageServiceIT.theListOfFilesIsChecked` (40,000 nulls); the limit beans of the expense paths in slice B |
| AC-9.8 | ✅ | `StartupSettingsGuardTest`, `StorageStartupCheckIT` |
| All other ACs | ❌ | slices B and C |

**Self-check list:** 1. Every viewer: no resident sees a file; isolation by society, uploader, purpose and record is tested, roles come with the endpoints of slice B. 2. Traps of design 9.4 that belong to slice A: 3 (`anotherFormatIsNeverDecoded`), 4 (`storageIsNeverCalledInsideATransactionAndAttachNeedsOne`, and `FaultyObjectStore` checks it on every call), 5 (nulls checked in the service), 6 (places never swapped; `twoSavesOfOneRecordNeverShareAPlace`), 9 (`csp.ts` unchanged), 10 (`WHEN_REQUIRED`), 11 (own container), 12 (F-005 document tests run), 14 (V21 free on 2026-12-23), 15 (README). 3. Deviations: none gives anybody more access. 4. Inputs: hostile files, damaged Exif (3,000 random cases), huge pictures. 5. Screens: none in slice A. 6. Nothing weakened: section 6. 7. Clean push: section 5.

## 9. Rework log
| Defect ID | Fix | Test proving the fix |
|---|---|---|
| CI run 51341973310 | name of the new narrow function added to the list | `PlatformTablesRlsIT` |

## 10. Slice B, backend (T-B1 to T-B5)
### 10.1 Files
- **Backend, new:** `com.hsp.expense`: `entity` (`Expense`, `ExpenseSettings`, `ExpenseStatus`, `ExpenseCategory`, `ExpensePaymentMode`), `repository` (`ExpenseRepository`, `ExpenseSettingsRepository`), `service` (`ExpenseLock`, `ExpenseRules`, `ExpenseCommand`, `ExpenseStatusPolicy`, `ExpenseCommandService`, `ExpenseQueryService`, `ExpenseFigures`, `ExpenseSettingsService` (read only), `ExpenseFiles`, `ExpenseViews`, `ExpenseAudit`), `controller` (`ExpenseController` E1 to E5, `ExpenseSummaryController` E8, `ExpenseFileController` E11 to E13, `ExpenseRequestLimits`), `dto`.
- **Backend, changed:** `Permission`, `RolePermissions` (4 permissions), `AuditAction` (6), `ErrorCode` (8), `ConstraintErrors` (4), `HspException.withDetail` and `GlobalExceptionHandler`, `FileStorageService` (own text of the upload limit), `FinancialYear.firstDay`, the 3 message files.
- **Shared:** `api/openapi.json`, `api/schema.d.ts` (generated). springdoc numbers equal method names (`list_6` became `list_7` and so on); no code uses these names.
- **Migration:** `V22__expenses.sql`. It makes no `hsp_rls` function, so `PlatformTablesRlsIT` needs no new line.

### 10.2 How to try it
No seed data and no screen yet. As a Treasurer or Society Admin: `POST /api/v1/expense-files` (part `file`), then `POST /api/v1/expenses` with the header `Idempotency-Key` and the id in `fileIds`, then `GET /api/v1/expenses?month=2026-12` and `GET /api/v1/expense-summary`. The approval setting has no endpoint before slice C; the tests write the row (`ExpenseApiSupport.approval`, `.decided`).
```
cd backend && ./mvnw -Dtest='Expense*Test' -Dit.test='Expense*IT' -Dsurefire.failIfNoSpecifiedTests=false verify
```

### 10.3 Test results
Full backend suite on 2026-12-23 on `7eeddc7` (three parallel parts, the timing classes alone afterwards):

| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend, unit and integration | 2,155 | 2,154 | 0 | 1 (`PeopleTesterIT`, the old one of F-002, see section 5) |
| Backend, the timing classes | 10 | 10 | 0 | 0 |
| `pnpm format:check`, `pnpm lint`, `pnpm typecheck` | | green | | |

- The contract made by each of the three parts is the same as the committed `openapi.json`. Front-end tests ran in CI only.
- `ExpenseTimingIT`, 10,000 expenses: list 45 to 94 ms, last page by amount 82 to 111 ms, search 31 to 34 ms, summary 35 to 50 ms (two runs; the limit is 3,000 ms).
- **CI run 51386764196 on `7eeddc7` (last code push): backend, frontend and e2e green.** The runs of T-B1 to T-B4 were cancelled by the next push.

### 10.4 Deviations from design (and why)
1. **V22 has two more `IS NOT NULL`** (`ck_expense_rejected_shape`: `reject_reason`; `ck_expense_cancelled`: `cancel_reason`), the same gap as in V21: the design's text let in a rejected or cancelled expense without a reason. `ExpenseSchemaIT.theDatabaseRefusesWrongShapesAndMissingParts` fails on the design's text (run) and passes on V22. `design-sql/V22__expenses.sql` still has the old text.
2. **`ExpenseRules` checks every field itself** instead of `@SafeText` on the form, and category and payment mode reach it as text. Otherwise a wrong category or a hidden character would hide the other errors, and AC-1.4 asks for all at once. Only `@Size(max = 5)` on `fileIds` and `@NotNull` on `version` stay in Bean Validation; the number of files is therefore checked first (AC-9.7).
3. **AC-1.9 and BR-16 disagree about the vendor.** AC-1.9 stores `<script>…` or `=1+1` as typed; BR-16 and design 3 say a vendor starts with a letter or digit. The vendor follows BR-16 (`=1+1` is refused, `A<script>…` is stored as typed); description and bill number take both. → business analyst, for review.
4. **List by one JPQL filter constant** used for page, count and sum, instead of a Specification: the three can never differ.
5. **`countedTotal`, `ExpenseFigures`:** a month outside 2000-01 to 2099-12 is a 400 (the design gives no limit).
6. **Left for slice C, only additions:** `waitingForMe` (E1), `allowed.decide` and `waitingFor` (E2), E6, E7, E9, E10. `submission_no` and the "sent" flag of `ExpenseStatusPolicy.afterSave` are ready for the notifications; **no notification is sent yet** (AC-8.x).
7. **The answer to the 61st upload in an hour** keeps the code `RATE_LIMITED` and has its own text (`error.RATE_LIMITED.uploads`) through the new `HspException.withDetail`.
8. **Order of refusals of a change** (design 5.3): status, Sender, age, then version. So a person who is too late may read "This expense is cancelled" instead of "changed by someone else"; nothing is saved in both cases.

**Changed old tests (AC-9.10)**
| Test | Change | Why |
|---|---|---|
| `HealthAndFlywayIT` | version 22, tables `expense`, `expense_settings` | new migration |
| `RlsInventoryIT` | two lines | new tables |
| `RolePermissionsTest` | the new permissions in the expected sets of Admin, Treasurer and the union; one new test | new permissions |

No test was removed, disabled or loosened.

### 10.5 Known limitations, notes for T-B6 to T-B8
- S-46 shows "the approval line from E9" (design 6.2); E9 comes with T-C1. Leave the line, the banner "n expenses wait for your approval" and the decision buttons for slice C.
- Lengths are counted in code points after trimming (an emoji is one character), as the database does; `validation/expenses.ts` must count the same way (B-050).
- The backend text of `FILE_TOO_LARGE` speaks of splitting an import file, and `FILE_REFUSED` needs a text per `reason`: the upload shows its own shared texts (`fileProblemText`). The shared texts of the 8 new error codes are missing as well.
- A failed save does not use up the form key: the same key works for the corrected form. After a successful save another content with the same key is `EXPENSE_ALREADY_SAVED` with `expenseId`.
- A PUT sent twice answers the second time with `CONCURRENT_MODIFICATION` (trap 13): disable Save while saving.
- The summary is read by a few queries without one snapshot; a save in exactly that moment can show in one figure and not yet in the other until the next load.

### 10.6 Self-verification
| ID (AC / T) | Status | Evidence |
|---|---|---|
| T-B1 to T-B5 | ✅ | section 1, 10.3 |
| AC-1.2, 1.3 | ✅ | `ExpenseCreateIT.recordedWhenOff`, `.waitingWhenOn` |
| AC-1.4, 1.5, 1.6 | ⚠️ | server: `ExpenseRulesTest`, `ExpenseCreateIT.everyFieldErrorAtOnce`, `.exponentRefused`; screen T-B7 |
| AC-1.7 | ⚠️ | `ExpenseCreateIT.sameKey*`, `ExpenseConcurrencyIT.twoSaves` (ten rounds); the screen's key T-B7 |
| AC-1.8 | ⚠️ | `ExpenseCreateIT.nothingSavedOnError`; form keeps its values T-B7 |
| AC-1.9 | ⚠️ | `ExpenseCreateIT.hostileTextIsOnlyText`; vendor see deviation 3; screens T-B7, T-B8 |
| AC-2.2 | ⚠️ | `ExpenseFilesIT.refusals`; messages T-B6, T-B7 |
| AC-2.4, 2.5 | ✅ | `ExpenseFilesIT.downloadHasNoMetadata`, `.madeName`, `ExpenseLogIT` |
| AC-2.6 | ⚠️ | `ExpenseFilesIT.headers`; screens |
| AC-2.7, 2.8, 2.9 | ✅ | `ExpensePermissionMatrixIT`, `ExpenseIsolationIT.theApiAnswersNotFound`, `ExpenseFilesIT.noLogin401`, `.aFileIsUsedOnceByItsUploader`, `.afterDeactivation` |
| AC-2.10 | ✅ | `ExpenseChangeIT.removedFile` (unreadable at once, audit row), `FilePurgeJobIT` (really deleted) |
| AC-2.11 | ✅ | `ExpenseChangeIT.approvedLocked`, `ExpenseFilesIT.cancelledStillReadable` |
| AC-2.12, 2.13 | ⚠️ | `ExpenseFilesIT.whenTheStorageIsDown`, `.tooManyUploads`; texts on the screens |
| AC-3.1 to 3.4 | ⚠️ | server: `ExpenseListIT`; screens T-B7, T-B8 |
| AC-3.7 | ✅ | `ExpenseTimingIT`: slowest answer 111 ms of 3,000 |
| AC-4.1, 4.2, 4.3, 4.5 | ⚠️ | server: `ExpenseStatusPolicyTest` (every cell), `ExpenseChangeIT`, `ExpenseCancelIT`; screens T-B7 |
| AC-4.4 | ⚠️ | `ExpenseChangeIT.approvedLocked`; no "Change" button T-B7 |
| AC-4.6 | ✅ | `ExpenseCancelIT.cancelledIsFinal`; approve of a cancelled one: `ExpenseStatusPolicyTest`, endpoint in slice C |
| AC-4.7 | ⚠️ | `ExpenseConcurrencyIT` (change against change and cancel); approve against change in slice C |
| AC-4.8, 4.9 | ✅ | `ExpenseSummaryIT.dateMoves`, `ExpenseChangeIT.tooOld` |
| AC-5.4, 5.5 | ⚠️ | `ExpenseChangeIT.recordedOnWaitsAgain`, `.senderOnly`; the switch itself T-C1 |
| AC-6.9 | ✅ | `ExpenseChangeIT.approvedLocked` |
| AC-7.1 to 7.3 | ⚠️ | server: `ExpenseSummaryIT.december`, `.waitingApart`, `.financialYear`; screen T-B7 |
| AC-7.5, 7.6, 7.8 | ✅ | `ExpenseSummaryIT.exactSum`, `.monthAndYearEdges`, `.alwaysCurrent` |
| AC-9.1 | ✅ | `RlsInventoryIT` |
| AC-9.2, 9.3 | ⚠️ | `ExpenseIsolationIT`, `ExpenseFilesIT.aFileIsUsedOnceByItsUploader`; the setting endpoints in slice C |
| AC-9.4, 9.5, 9.6 | ⚠️ | `ExpensePermissionMatrixIT` (6 roles, 9 actions, and every expense endpoint must be in it), `ExpenseAuditIT`, `ExpenseLogIT`; approve, reject and setting in slice C |
| AC-9.7 | ✅ | `ExpenseCreateIT.manyFileIdsFast` (3,000 nulls, 40,000 nulls, 17 KB; together under 1 s) |
| AC-9.9 | ⚠️ | backend texts: `I18nTranslationsTest`; shared texts T-B6 |
| AC-9.10 | ✅ | 10.3, 10.4 |
| AC-1.1, 2.1, 2.3, 3.5, 3.6, 7.4, 7.7 | ❌ | screens, T-B6 to T-B8 (the figures of 7.4 are tested in `ExpenseSummaryIT.december`) |
| US-5, US-6, US-8, the rest | ❌ | slice C |

**Self-check list:** 1. Every viewer: all six roles, two mixed ones, an invited Admin and nobody (`ExpensePermissionMatrixIT`); Owner, Tenant, Family and Committee members get 403 everywhere; other society 404; a removed role from the next request, and also when it is lost while the request waits for the lock (`ExpenseConcurrencyIT.theRoleIsCheckedAgainAfterTheLock`). 2. Traps: 1 (`ExpenseStatusPolicyTest`, `recordedOnWaitsAgain`), 2 (`ExpenseSchemaIT.nobodyDecidesOnWhatHeSentEvenInTheDatabase`, `mayDecide`; the 409 through an endpoint in slice C), 4 (`FaultyObjectStore` checks every call), 5 (`manyFileIdsFast`), 6 (`removedFile`), 7 (`exactSum`, total over 100 million), 8 (`ExpenseAuditIT`), 13 (`staleVersionIsRefused`). 3. Deviations: none gives anybody more access. 4. Inputs: `1e3`, negative, three decimals, 400 digits, empty, tab, NUL, right-to-left mark, HTML, `=1+1`, `%`, `_`, `\`. 5. Screens: none changed. 6. Nothing weakened: 10.4. 7. Clean push: 10.3.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice B, screens) |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: T-B1 to T-B5 are committed and pushed, CI 51386764196 is green on the last code push |
| **Command** | `/next-step F-007` (→ developer, T-B6 to T-B8) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the deviations in `03-dev-notes.md` sections 6 and 10.4 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`), **rest of slice B only: T-B6 to T-B8 (shared, web, mobile)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 3, 6, 9 closely) → `03-dev-notes.md` (section 10, first 10.4 and 10.5) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `7eeddc7` (T-B5) is on the branch and CI is green on it. If any is false, stop and report BLOCKED.
> 4. Your task: build T-B6, T-B7 and T-B8 of design 9.1, one commit per task with its named tests green → deliver the code and an extended `03-dev-notes.md`, committed and pushed on the feature branch. Slice C (T-C1 to T-C4) and T-END follow in later runs.
> 5. Focus on: US-1 to US-4 and US-7 on the screens, AC-3.6, AC-9.9, B-041. Reuse: `ListPage`, `ListScreen`, `DetailsList`, `CancelBillsDialog`, `saveDownload`, `newRequestKey`, `FileUpload`, the generated types in `packages/shared/api/schema.d.ts`. Watch out: `web/src/lib/csp.ts` must not change and no `blob:` address; E9 (approval setting) and `waitingForMe`, `allowed.decide`, `waitingFor` do not exist before slice C; lengths are counted in code points; the texts of `RATE_LIMITED` and `FILE_TOO_LARGE` need their own words on the upload.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
