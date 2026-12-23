# F-007 Expense management: Developer notes
**Author:** developer · **Date:** 2026-12-23 and 24 · **Round:** 1 · **Covers:** slice A (T-A0 to T-A6, file storage; sections 1 to 9), the backend of slice B (T-B1 to T-B5; section 10), its screens (T-B6 to T-B8; section 11), slice C and T-END (section 12). **Tester: start with section 12**; 12.5 has all 77 ACs and 12.4 every deviation.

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
- [x] T-B6 shared API, hooks, rules, menu, texts: `d240cba`
- [x] T-B7 web S-45 to S-48: `c239fa6`
- [x] T-B8 mobile S-45, S-47, shared files deleted: `a968b09`
- [x] T-C1 approval setting, S-49, approval line of the form: `ae94dd5`
- [x] T-C2 approve, reject, what waits for me: `dc898c5`
- [x] T-C3 notifications: `ec04e3a`
- [x] T-C4 decision on web and phone, line above the list: `40138b5`
- [x] T-END browser flow, screenshots, registry: `9f3e7cd`; notes and handoff in the commit after it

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

## 11. Slice B, screens (T-B6 to T-B8)
### 11.1 Files
- **Shared, new:** `api/expenses.ts`, `api/hooks/expenses.ts`, `validation/expenses.ts`, `validation/files.ts`, `format/files.ts`, `format/expenses.ts`, `test-fixtures/expense-rules.json`. **Changed:** `api/files.ts` (`multipart` exported, optional file name), `api/hooks/files.ts` (`useFilePicture`), `list/useListState.ts` (`base`), `auth/menu.ts`, the three locale files.
- **Web, new:** `components/expenses/*` (S-45 to S-48), `components/files/*` (`useFileUploads`, `FileUploadList`, `shrinkImage`, `AuthImage`), routes `/expenses`, `/expenses/new`, `/expenses/[id]`, `/expenses/[id]/edit`, `/expenses/summary`. **Changed:** `FileUpload` (`multiple`), `CancelBillsDialog` (`reasonSchema`), `SelectFilter` (`allLabel`), `DateField` (`min`), `vitest.setup.ts` (`Blob.arrayBuffer`, missing in jsdom). `web/src/lib/csp.ts` is unchanged.
- **Mobile, new:** `components/expenses/*`, `components/files/AuthImage`, `DownloadButton`, routes `expenses/index`, `expenses/[id]`. **Changed:** `lib/saveOrShareFile.ts`, `DownloadPdfButton` (uses `DownloadButton`), `SearchFilter` (`maxLength`), both `_layout.tsx`.
- **Backend:** one test only, `ExpenseRulesTest.theFormOfTheWebHasTheSameRules` (reads the same `expense-rules.json` as `expenses.test.ts`).

### 11.2 Test results (2026-12-23)
| Suite | Run | Passed | Failed |
|---|---|---|---|
| shared (Vitest) | 658 | 658 | 0 |
| web (Vitest) | 390 | 390 | 0 |
| mobile (Jest) | 240 | 240 | 0 |
| backend `ExpenseRulesTest` (in a separate copy) | 21 | 21 | 0 |
| lint, typecheck, format check, web production build (separate copy), Android bundle (`expo export`) | | green | |

- In the first full run the three suites, a production build and a browser ran at the same time: `zod.test.ts` (5 s) and one test of `navigation.test.tsx` (15 s) ran into their time limits. Both passed alone and in a second full run of their suite; no limit was changed. After the web run only the cell padding of `ExpenseSummaryScreen` changed; CI covers it.
- **CI run 51403626327 on `a968b09` (last code push): backend, frontend and e2e (104 tests) green.** The run of T-B6 was cancelled by the next push.
- **Real Chrome on a separate stack** (own PostgreSQL, Mailpit, SeaweedFS and backend on other ports, production build; a script outside the repository): a photo of 3,000 × 4,000 pixels and 6.9 MB, a PDF and an HTML file named `bill.jpg` were chosen; the photo is stored as 1,500 × 2,000 and shown from a `data:` address, the PDF comes down as `expense-2026-12-23-2.pdf`, the HTML file is refused. Enter, change, cancel, summary and the link from a row to the list with the same figure. No console error and no violation of the content security policy. S-45 to S-48 at 1280 and 390 px in en, hi and mr: no raw key, nothing wider than the window, a vendor of 100 letters without a space wraps. Two things found and corrected: category words broke in the middle, and then the amounts of the summary were cut off at 390 px.
- **Not tried:** a real phone (share sheet, deletion, full-screen picture), another browser than Chrome, a real camera photo with a turned orientation in the browser.

### 11.3 Deviations from design (and why)
1. **No approval line, banner, `/expenses/settings` or decision buttons**, no hooks for E6, E7, E9, E10 and no `notificationTarget` for `EXPENSE`: they need slice C. AC-1.1 is therefore partial.
2. **`fileChoiceProblem` is generic** (`validation/files.ts`, limits as a parameter) instead of a part of `validation/expenses.ts`; upload, remove and picture are plain calls used by `useFileUploads` and `useFilePicture`, not one hook each.
3. **`shrinkImage`:** a picture over 5 MB is written again even when it has fewer than 2,000 pixels a side, and a PNG that is still over 5 MB becomes a JPEG on white (the design keeps the type). Otherwise such a photo could not be attached at all.
4. **A refused file shows its name** as on the person's device, so he knows which one it was. The name is never sent: every upload is called `file` (`expenses.test.ts`).
5. **A failed download** also says "This file cannot be shown right now" (the design names only the picture).
6. **Mobile has the category filter and sorting too** (design 6.3: month, status, search), because AC-3.2 is not limited to the web. The month chips go back 12 months.
7. **B-041 (design deviation 7): built by T-B8.** The shared copy lives in `Paths.cache/shared-files`, is deleted after sharing, also after a failure, and the folder is emptied at the start of the app and at every end of the session. The Manager confirms the closing; the check on a phone (DC-9, DC-12) is open.
8. **Found on the way:** the old `saveOrShareFile` called `blob.arrayBuffer()`, which the blob of React Native 0.88 does not have (read in its source, not tried on a phone), so "Download receipt" and "Download PDF" would have failed on a real phone; Jest did not show it, because Node has it. It now reads the blob through `FileReader`. A phone without a share sheet is now told so instead of nothing happening.

**Changed old tests (AC-9.10)**
| Test | Change | Why |
|---|---|---|
| `saveOrShareFile.test.ts` | new stand-in for the phone's disk; the folder is `shared-files`, the content base64; without a share sheet nothing is written | T-B8 |
| `noOtherStorage.test.ts` | one more check (the copy is deleted) | B-041 |

No test was removed, disabled or loosened.

### 11.4 Known limitations
- **Android:** the share promise can resolve while the receiving app still reads the file; then the deletion could be too early. Check with DC-9 / DC-12 (WhatsApp, "Save to Files", e-mail). If it fails, delete only at the next start and at logout.
- The months offered start in December 2025, the oldest date an expense can have; the list grows by one a month.
- Files that were uploaded and never saved because the form was closed stay until the server deletes them (AC-2.10).
- "This text is too long or too short" does not name the limit (the shared text of `validation.size`, as in every form).

### 11.5 Self-verification
Tests: `expenses.test` = `packages/shared`; the others in web, "mobile" where named.
| ID (AC / T) | Status | Evidence |
|---|---|---|
| T-B6, T-B7, T-B8 | ✅ | section 1, 11.2 |
| AC-1.1 | ⚠️ | `ExpenseFormScreen.test` "opens with today and nothing else"; the approval line in slice C |
| AC-1.2 | ✅ | browser: saved, in the list and the summary at once |
| AC-1.4, 1.5, 1.6 | ✅ | `expenses.test` and `ExpenseRulesTest` (same file), `ExpenseFormScreen.test` "all errors at once" |
| AC-1.7, 1.8 | ✅ | `ExpenseFormScreen.test` "keeps values, files and the key", "two quick presses", "saved already" |
| AC-1.9 | ✅ | `ExpenseScreen.test`, `ExpensesListScreen.test`, both mobile tests; the notification in slice C |
| AC-2.1, 2.2 | ✅ | `FileUpload.test`, `files.test` (shared, twice) |
| AC-2.3 | ✅ | `shrinkImage.test`; browser with 6.9 MB |
| AC-2.5 | ✅ | `expenses.test` "never sends the name of the file", `FileUpload.test` |
| AC-2.6 | ✅ | `ExpenseScreen.test` web and mobile; browser |
| AC-2.12 | ✅ | `ExpenseFormScreen.test` (storage down on save), `ExpenseScreen.test` web and mobile |
| AC-2.13 | ✅ | server `ExpenseFilesIT.tooManyUploads`; text `files.test`, `expenses.test` |
| AC-3.1, 3.2, 3.3, 3.5 | ✅ | `ExpensesListScreen.test` web and mobile |
| AC-3.4 | ✅ | `ExpenseScreen.test` web and mobile |
| AC-3.6 | ✅ | `menu.test`; mobile `ExpensesListScreen.test` "no access" |
| AC-4.1, 4.5, 4.7 | ✅ | `ExpenseFormScreen.test`, `ExpenseScreen.test`; browser (change, cancel) |
| AC-4.2, 4.3 | ⚠️ | texts and buttons: `ExpenseScreen.test`, `ExpenseFormScreen.test`; the switch comes with slice C |
| AC-4.4, 4.6, 4.9 | ✅ | `ExpenseScreen.test` "says why there is no Change", "no action when it is cancelled" |
| AC-7.1, 7.2, 7.3, 7.4, 7.7 | ✅ | `ExpenseSummaryScreen.test`, `ExpensesListScreen.test`; 7.4 also in the browser |
| AC-9.9 | ⚠️ | `translations.test`, `keys.test`, `expenses.test` (12 codes in 3 languages); texts of slice C open |
| AC-9.10 | ✅ | 11.2, 11.3 |
| US-5, US-6, US-8 | ❌ | slice C |

**Self-check list:** 1. Viewers: the menu item and every page need `EXPENSES_VIEW`, the form `EXPENSES_MANAGE`; the server decides (`ExpensePermissionMatrixIT`). No resident sees anything of an expense. 2. Traps: 9 (`csp.ts` unchanged, `createObjectURL` not called for a picture: `ExpenseScreen.test`), 13 (Save is disabled while saving). 3. Deviations: none gives anybody more access. 4. Inputs: `expense-rules.json` and `expenses.test` (`1e2`, negative, three decimals, comma, Devanagari digits, control characters, emoji, HTML). 5. Screens: 11.2. 6. Nothing weakened: 11.3. 7. CI: 11.2.

## 12. Slice C (T-C1 to T-C4) and T-END
### 12.1 Files
- **Backend, new:** `ExpenseSettingsController`, `ExpenseSettingsService`, `ExpenseApproveRequest`, `ExpenseReasonRequest` (cancel and reject), `ExpenseWaitingFor`, `ExpenseSettingsView`, `ExpenseSettingsUpdate`, `ExpenseNotificationTypes`, `ExpenseNotifications`, `ExpenseNotificationAudience`, `ExpenseSourceAccess`, `ExpenseViewers`. **Changed:** `ExpenseController` (E6, E7), `ExpenseCommandService`, `ExpenseQueryService`, `ExpenseViews`, `ExpenseAudit`, `Expense`, both bundles of texts in three languages. No migration; nothing of `com.hsp.notification` changed.
- **Shared:** `decideExpense`, settings calls, their hooks, `describeExpenseError`, two entries of `NOTIFICATION_TYPES`, `notificationTarget` for `EXPENSE`, texts, `openapi.json`, `schema.d.ts`.
- **Web:** `/expenses/settings`, `ExpenseSettingsScreen`; `ExpenseScreen`, `ExpensesListScreen`, `ExpenseFormScreen`, `CancelBillsDialog` (`reasonLabel`, `onOpen`). `csp.ts` unchanged. **Mobile:** `ExpenseDecisionSection`, `ExpenseScreen`, `ExpensesListScreen`.
- **E2E:** `web/e2e/expenses.spec.ts`; 68 screenshots in `screenshots-dev/`.

### 12.2 How to try it
Start as in `web/README.md` (production build, own database, Mailpit, S3 server). Society Admin `9000000101`; the spec adds a Treasurer, Meera Joshi `9000000701`, and removes her afterwards. Turn the approval on in Expenses → Settings, enter an expense as one person, decide as the other. In automated tests the notification worker is off: `NotificationTestSupport.process(society)` runs it.
```
pnpm --filter @hsp/web e2e expenses.spec.ts      # with the E2E_* variables of your own stack
cd backend && ./mvnw -Dtest='Expense*Test' -Dit.test='Expense*IT' -Dsurefire.failIfNoSpecifiedTests=false verify
```

### 12.3 Test results (2026-12-24)
| Suite | Run | Passed | Failed | Skipped |
|---|---|---|---|---|
| Backend, unit and integration (three parallel parts, separate copies) | 2,207 | 2,206 | 0 | 1 (`PeopleTesterIT`, the old one of F-002) |
| Backend, timing classes | 10 | 10 | 0 | 0 |
| shared (Vitest) | 661 | 661 | 0 | 0 |
| web (Vitest) | 409 | 409 | 0 | 0 |
| mobile (Jest) | 246 | 246 | 0 | 0 |
| `expenses.spec.ts`, own stack, production build | 1 | 1 | 0 | 0 |
| lint, typecheck, format check, web production build, contract the same as the committed one | | green | | |

- **CI run 51419185738 on `9f3e7cd` (last code push): backend, frontend and e2e green.** Also green: 51409415744 (T-C1), 51413995981 (T-C4).
- The first run of the three front-end suites is not counted: they ran together and next to the backend timing classes. Shared had 2 failures and test workers that did not start, mobile 1 time limit (`navigation.test.tsx`), and web said "295 passed" because whole files never ran. One after the other all are green; no limit was changed. The backend timing classes shared the machine with them and still passed.
- The other e2e specs ran in CI only.
- **Found by tests and corrected:** (1) the page took a newer version read behind an open dialog, so a person could have approved, rejected or cancelled something he had not seen; the version is now kept when the dialog opens. (2) The 409 "not waiting" had a property `status`, which replaced the HTTP status of the answer; it is `expenseStatus` now. (3) The line "n expenses wait" did nothing when its address was open already and the filters had been changed by hand.
- **Not tried:** a real phone (buttons, inbox link, share sheet), real push, a real mail server, another browser than Chrome, a photo of a real camera (the turned photo with a place is made by the spec), real AWS S3.

### 12.4 Deviations from design: slices A, B and C
Slice A: section 6, items 1 to 10. Slice B: 10.4, items 1 to 8, and 11.3, items 1 to 8 (11.3 item 1 and 10.4 item 6 are closed by slice C). Slice C:
1. **One request type `ExpenseReasonRequest`** for cancel and reject, instead of a second one with the same fields.
2. **Saving the setting with the value it has** writes no audit row, and Off on a society that never saved makes no row.
3. **The status is looked at before the version** (order of design 5.3): when the expense became Recorded or Cancelled meanwhile, the second person reads "does not wait" or "already cancelled", not "changed by someone else". Nothing is saved in either case.
4. **`EXPENSE_NOT_WAITING` has a text per status** and the property `expenseStatus` ("already approved", AC-6.5).
5. **The approval line also stands on the change form.** If the setting cannot be loaded, the form shows no line; the server decides anyway.
6. **A refusal because somebody was faster closes the dialog** and is shown on the page: the buttons go away with the new state.
7. **"1 expense waits for your approval"** has its own text next to "n expenses wait".
8. **On the phone the reason is typed under the button**, not in a dialog (iOS and Android have no common one with a text field). The phone cannot cancel or change, as designed.
9. `pnpm api:sync` was done in its two steps from a separate copy, so that `backend/target` stayed untouched.

**All changed old tests (AC-9.10):** the tables in sections 6, 10.4 and 11.3; in slice C `notifications.test.ts` and `deliveryReason.test.ts` (shared) got additional checks only. No test was removed, disabled or loosened.

**Known limitations of slice C:** the message "waits for approval" is worked out when it is processed. If the expense was rejected and sent again before the first request was processed, the others get two messages about the same waiting expense. The error under the reason stays until "Reject" is pressed again, as in every use of that dialog.

### 12.5 All 77 acceptance criteria
Screen tests (`*.test`) are web; "phone" = the test of the same name in mobile; "e2e" = `expenses.spec.ts`.
| AC | Status | Evidence |
|---|---|---|
| 1.1 | ✅ | `ExpenseFormScreen.test` "opens with today and nothing else" and the approval line; e2e |
| 1.2 | ✅ | `ExpenseCreateIT.recordedWhenOff`; e2e |
| 1.3 | ✅ | `ExpenseCreateIT.waitingWhenOn`; e2e |
| 1.4 | ✅ | `ExpenseRulesTest`, `ExpenseCreateIT.everyFieldErrorAtOnce`, `ExpenseFormScreen.test` |
| 1.5 | ✅ | `ExpenseRulesTest`, `ExpenseCreateIT.exponentRefused`, `expenses.test` |
| 1.6 | ✅ | `ExpenseRulesTest`, `expenses.test` |
| 1.7 | ✅ | `ExpenseCreateIT.sameKey*`, `ExpenseConcurrencyIT.twoSaves`, `ExpenseFormScreen.test` |
| 1.8 | ✅ | `ExpenseCreateIT.nothingSavedOnError`, `ExpenseNotificationsIT.noneWhenRecorded`, `ExpenseFormScreen.test` |
| 1.9 | ⚠️ | `ExpenseCreateIT.hostileTextIsOnlyText`, `ExpenseNotificationsIT.plainText`, e2e. **Partial:** a vendor that begins with `<` or `=` is refused (BR-16); the two rules disagree → business analyst |
| 2.1 | ✅ | `FileUpload.test`, `files.test`; e2e |
| 2.2 | ✅ | `ExpenseFilesIT.refusals`, `FileSnifferTest`, `files.test`; e2e (HTML named `bill.jpg`) |
| 2.3 | ✅ | `shrinkImage.test`; e2e (4,000 × 3,000 becomes 2,000 × 1,500) |
| 2.4 | ✅ | `ImageCleanerTest`, `ExpenseFilesIT.downloadHasNoMetadata`; e2e (upright, no Exif) |
| 2.5 | ✅ | `StoredFileSchemaIT.noNameColumn`, `ExpenseFilesIT.madeName`, `ExpenseLogIT`; e2e |
| 2.6 | ✅ | `ExpenseFilesIT.headers`, `ExpenseScreen.test`, phone; e2e |
| 2.7 | ✅ | `ExpensePermissionMatrixIT`, `ExpenseIsolationIT`, `ExpenseFilesIT.noLogin401` |
| 2.8 | ✅ | `S3ObjectStoreIT.unsignedRefused`, `ExpenseFilesIT.noLogin401`; there are no links |
| 2.9 | ✅ | `ExpenseFilesIT.afterDeactivation` |
| 2.10 | ✅ | `ExpenseChangeIT.removedFile`, `FilePurgeJobIT` |
| 2.11 | ✅ | `ExpenseChangeIT.approvedLocked`, `ExpenseFilesIT.cancelledStillReadable` |
| 2.12 | ✅ | `FileStorageFaultIT`, `ExpenseFilesIT.whenTheStorageIsDown`, `ExpenseScreen.test`, phone |
| 2.13 | ✅ | `ExpenseFilesIT.tooManyUploads`, `FileStorageServiceIT.pendingLimit` |
| 3.1 | ✅ | `ExpenseListIT`, `ExpensesListScreen.test`, phone |
| 3.2 | ✅ | `ExpenseListIT.filtersAndCountedTotal`, `ExpensesListScreen.test`, phone; e2e |
| 3.3 | ✅ | `ExpenseListIT.search`, `ExpensesListScreen.test`, phone |
| 3.4 | ✅ | `ExpenseListIT.details`, `ExpenseScreen.test`, phone |
| 3.5 | ✅ | `ExpensesListScreen.test`, phone |
| 3.6 | ✅ | `menu.test`, phone "no access" |
| 3.7 | ✅ | `ExpenseTimingIT` (10,000 expenses) |
| 4.1 | ✅ | `ExpenseChangeIT`, `ExpenseFormScreen.test`; e2e |
| 4.2 | ✅ | `ExpenseChangeIT.recordedOnWaitsAgain`, `ExpenseSettingsIT.onKeepsRecorded` |
| 4.3 | ✅ | `ExpenseChangeIT.senderOnly`, `ExpenseApprovalIT.offKeepsWaiting`; e2e (rejected, corrected, sent again) |
| 4.4 | ✅ | `ExpenseChangeIT.approvedLocked`, `ExpenseScreen.test` |
| 4.5 | ✅ | `ExpenseCancelIT`, `ExpenseScreen.test`; e2e |
| 4.6 | ✅ | `ExpenseCancelIT.cancelledIsFinal`, `ExpenseApprovalIT.notWaiting` |
| 4.7 | ✅ | `ExpenseConcurrencyIT`, `ExpenseApprovalConcurrencyIT.approveAgainstTheChangeOfTheSender`, `.approveAgainstCancel` (ten rounds each), `ExpenseScreen.test` |
| 4.8 | ✅ | `ExpenseSummaryIT.dateMoves` |
| 4.9 | ✅ | `ExpenseChangeIT.tooOld`, `ExpenseScreen.test` |
| 5.1 | ✅ | `ExpenseSettingsIT.offByDefault` |
| 5.2 | ✅ | `ExpenseSettingsIT.aSocietyAdminSwitchesIt`, `.aTreasurerOnlySeesIt`, `ExpenseSettingsScreen.test`; e2e |
| 5.3 | ✅ | `ExpenseSettingsIT.needsTwo`, `ExpenseSettingsScreen.test` |
| 5.4 | ✅ | `ExpenseSettingsIT.onKeepsRecorded`; e2e |
| 5.5 | ✅ | `ExpenseApprovalIT.offKeepsWaiting`, `ExpenseSettingsIT.offNeedsNobodyElse` |
| 6.1 | ✅ | `ExpenseApprovalIT.approve`, `ExpenseScreen.test`, phone; e2e |
| 6.2 | ✅ | `ExpenseApprovalIT.ownRefused`, `.theOneWhoChangedItIsTheSender`, `ExpenseApprovalConcurrencyIT.theSenderNeverWins`, `ExpenseScreen.test`, phone; e2e |
| 6.3 | ✅ | `ExpenseApprovalIT.reject`, `.aReasonThatIsNone` (one letter padded with spaces), `ExpenseScreen.test`, phone; e2e |
| 6.4 | ✅ | `ExpenseApprovalIT.staleVersion`, `.aChangedFileIsANewVersion`, `ExpenseScreen.test` "sends the version behind the open dialog", phone |
| 6.5 | ✅ | `ExpenseApprovalConcurrencyIT.twoApprovers`, `.approveAgainstReject`, `ExpenseScreen.test`, phone |
| 6.6 | ✅ | `ExpenseApprovalIT.deactivatedCaller`, `ExpenseApprovalConcurrencyIT.theRoleIsCheckedAgainAfterTheLock` |
| 6.7 | ✅ | `ExpenseApprovalIT.notWaiting` |
| 6.8 | ✅ | `ExpenseApprovalIT.waitingForMe`, `ExpensesListScreen.test`, phone; e2e |
| 6.9 | ✅ | `ExpenseChangeIT.approvedLocked`, `ExpenseApprovalIT.approvedIsOnlyCancelled` |
| 7.1 | ✅ | `ExpenseSummaryIT.december`, `ExpenseSummaryScreen.test`; e2e |
| 7.2 | ✅ | `ExpenseSummaryIT.waitingApart`, `ExpenseSummaryScreen.test` |
| 7.3 | ✅ | `ExpenseSummaryIT.financialYear`, `ExpenseSummaryScreen.test` |
| 7.4 | ✅ | `ExpenseSummaryIT.december`, `ExpensesListScreen.test`; e2e |
| 7.5 | ✅ | `ExpenseSummaryIT.exactSum` |
| 7.6 | ✅ | `ExpenseSummaryIT.monthAndYearEdges` |
| 7.7 | ✅ | `ExpenseSummaryScreen.test` |
| 7.8 | ✅ | `ExpenseSummaryIT.alwaysCurrent` |
| 8.1 | ✅ | `ExpenseNotificationsIT.approvalNeeded`, `.noSecondOnChange`; e2e (inbox) |
| 8.2 | ✅ | `ExpenseNotificationsIT.decided`, `.theSenderIsNotToldWhenHeMayNotSeeExpenses`; e2e |
| 8.3 | ✅ | `ExpenseNotificationsIT.open`, `notifications.test` (shared); e2e |
| 8.4 | ✅ | `ExpenseNotificationsIT.sameSaveOnce` |
| 8.5 | ✅ | `ExpenseNotificationsIT.noneWhenRecorded` and the check that nobody else got anything in the other tests |
| 8.6 | ✅ | `ExpenseNotificationsIT.everyLanguage`, `.plainText`, `ExpenseWordingParityTest`, `I18nTranslationsTest` |
| 8.7 | ✅ | `ExpenseNotificationsIT.settingsAndLog`, `deliveryReason.test` (names in the log) |
| 9.1 | ✅ | `RlsInventoryIT`, `PlatformTablesRlsIT` |
| 9.2 | ✅ | `ExpenseIsolationIT` (approve and reject too), `ExpenseSettingsIT.anotherSocietyIsUntouched` |
| 9.3 | ✅ | `ExpenseFilesIT.aFileIsUsedOnceByItsUploader`, `FileStorageIsolationIT` |
| 9.4 | ✅ | `ExpensePermissionMatrixIT`: six roles, every endpoint of the module |
| 9.5 | ✅ | `ExpenseAuditIT` (approve, reject and the setting too) |
| 9.6 | ✅ | `ExpenseLogIT` (decisions and processed messages too) |
| 9.7 | ✅ | `ExpenseCreateIT.manyFileIdsFast`, `RequestBodyLimitIT` |
| 9.8 | ✅ | `StartupSettingsGuardTest`, `StorageStartupCheckIT` |
| 9.9 | ✅ | `translations.test`, `keys.test`, `I18nTranslationsTest`; e2e: no raw key on any screen |
| 9.10 | ✅ | 12.3, 12.4 |

76 of 77 ✅, 1 ⚠️ (1.9). This table replaces the partial ones in 8, 10.6 and 11.5. All tasks T-A0 to T-END: ✅, section 1.

**Self-check list:** 1. Every viewer: Sender, second Admin, second Treasurer, a person with both roles, a deactivated one, one who lost the role; Owner, Tenant, Family, Committee member and another society get 403 or 404 and no message (`ExpensePermissionMatrixIT`, `ExpenseIsolationIT`, `ExpenseNotificationsIT`). The reason of a rejection is in no inbox text, push or e-mail. 2. Traps: 2 (BR-4 through the endpoint: `ownRefused`), 13 (versions), the rest in 8, 10.6 and 11.5. 3. Deviations: none gives anybody more access. 4. Inputs: reason of one letter in spaces, control characters, 201 characters, missing version. 5. Screens: S-45 to S-49 at 1280 and 390 px in en, hi, mr, in `screenshots-dev/`; the phone app only in Jest. 6. Nothing weakened: 12.4. 7. Clean push: 12.3.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: all tasks are committed and pushed, `03-dev-notes.md` is complete, status Dev done, CI 51419185738 is green on the last code push `9f3e7cd` |
| **Command** | `/next-step F-007` (→ tester) |
| **Waiting on you** | Nothing blocks. For review: Q1 to Q19 (requirements 10) and the deviations in `03-dev-notes.md` 12.4 |

**Copy-paste prompt:**
> Use the **tester** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 3, 5.3, 8, 9) → `03-dev-notes.md` (first section 12) → the latest note in `HANDOFF.md` (developer → tester).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, `9f3e7cd` (T-END) is on the branch, CI is green on it, status is Dev done. If any is false, stop and report BLOCKED.
> 4. Your task: test all 77 acceptance criteria independently → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: nobody decides on what he sent (BR-4), the version that was seen (AC-6.4), two people at once (AC-4.7, 6.5), status after a change when the setting is On (AC-4.2, 4.3), who gets which message (US-8), files (US-2), exact sums (US-7). Reuse: `ExpenseApiSupport`, `NotificationTestSupport`, `TestPhotos`, `web/e2e/expenses.spec.ts`. Watch out: use your own stack on other ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025); run the front-end suites one after the other, not next to the backend timing classes; AC-1.9 disagrees with BR-16 for a vendor beginning with `<` or `=`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
