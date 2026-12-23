# F-007 Expense management: Developer notes
**Author:** developer · **Date:** 2026-12-23 · **Round:** 1 · **Covers:** slice A only (T-A0 to T-A6, file storage). Slices B, C and T-END follow.

## 1. Task checklist
- [x] T-A0 `RequestKeys`, `FinancialYear` in common, download headers, request body limit: `ffad701`
- [x] T-A1 V21, `StoredFile`, narrow function: `e26e76c`; its missing line in `PlatformTablesRlsIT`: `be0cc29`
- [x] T-A2 S3 client, settings, start checks, test storage, CI: `7e0d500`
- [x] T-A3 kind by content, picture cleaning, file policy: `0750346`
- [x] T-A4 `FileStorageService`: `897ec31`
- [x] T-A5 `FilePurgeJob`: `2b46611`
- [x] T-A6 build rules, registry, README: `ba7e86f`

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

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**, then `developer` (slice B) |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, when CI is green on the last push: slice A is committed (`be0cc29` T-A1 fix, `897ec31` T-A4, `2b46611` T-A5, `ba7e86f` T-A6) |
| **Command** | after that: `/next-step F-007` (→ developer, slice B) |
| **Waiting on you** | Nothing: the commit and push were approved on 2026-12-23. Q1 to Q19 and the deviations: for review, not blocking |

**Copy-paste prompt (use it when slice A is pushed and CI is green):**
> Use the **developer** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`), **slice B only: T-B1 to T-B8**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (all; sections 2.2, 3, 5.2 to 5.4, 9 closely) → `03-dev-notes.md` (sections 6 and 7) → `design-sql/V22__expenses.sql` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean, T-A6 is committed, CI is green on it, and V22 is still free on `origin/housing_society_1`. If any is false, stop and report BLOCKED.
> 4. Your task: build T-B1 to T-B8 of design 9.1, one commit per task with its named tests green → deliver the code and slice B in `03-dev-notes.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-4, US-7, US-9. Reuse: `FileStorageService`, `FilePolicy`, `RequestBodyLimit`, `RequestKeys`, `FileResponses`, `FinancialYear`, `AdvisoryLock`, `CallerCheck`, `AuditLog`, `TestPhotos`, `FaultyObjectStore`. Watch out: AC-4.2 (status after a change), check V22 for CHECKs that become NULL, add every new `hsp_rls` function to `PlatformTablesRlsIT`, no `@NotNull` on list elements, `csp.ts` unchanged.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
