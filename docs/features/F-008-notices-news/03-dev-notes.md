# F-008 Notices & news: Developer notes
**Author:** developer · **Date:** 2026-12-24 · **Round:** 1 · **Covers:** slice 0 (US-1: T-1 to T-4), sections 1 to 8, and slice 1 (T-5 to T-9: notices on the server), section 10, and slice 2 (T-10 to T-13: messages and read receipts on the server), section 11. Slice 3 (T-14 to T-18: web and phone) is section 12, the stopped load test section 13, **slice 4 (T-19 to T-23: files of notices, load test passed) section 14, with the check of all 129 acceptance criteria in 14.8**.

**Read first:** section 6, deviation 1. The design's "decode only the last pass" would have stored every progressive photo as a blurred picture. It was left out, and ADR-017 is corrected.

## 1. Task checklist
- [x] T-1 B-056, picture budget, scan limit, time limit: `adc19b9`
- [x] T-2 B-056, measured in a container, four documents: `e57f547`
- [x] T-3 B-051, lists in requests: `c8485ac`
- [x] T-4 B-058, nothing is saved without a file that was not uploaded: `cab6f99`, `7b7fed5` (the F-007 browser test)

T-3 and T-4 were committed before T-2, because the measurement had to run alone. The tasks do not depend on each other.

## 2. Files changed
- **Backend, new:** `common.storage.internal.ImageHeader`; `common.web.RequestListGuard`; `common.validation.NoNullElements` (new package).
- **Backend, changed:** `ImageCleaner`, `JpegSegments` (one constant visible in the package), `GlobalExceptionHandler.keyOf` (public), `OneTimeChargeService.hash` (accepts an empty id); requests `OneTimeChargeForm`, `MyNotificationSettingsUpdate`, `HeadFlatsUpdate`, `ConfirmLinksRequest`, `TransferRequest`, `TenancyRequest`, `OpeningBalancesUpdate`, `InviteRequest`, `UpdatePersonRequest`; the comment in `application.yml`.
- **Shared:** `files.notUploaded` in en, hi and mr; `openapi.json` (size limits of three lists; the generated types do not change).
- **Web:** `useFileUploads`, `FileUploadList`, `ExpenseFormScreen`.
- **Mobile:** one test only (`PersonScreen.test.tsx`, `0487c91`, see 6.9). **Migrations:** none.
- **Documents:** ADR-017 (amendment A), README "File storage", `FEATURE_REGISTRY.md`.

## 3. Reuse
- Reused: `JpegSegments`, `FileSniffer.startsWith`, `FileRefusal`, `ValidationFailedException` and `FieldViolation` (the answer of the guard goes through `GlobalExceptionHandler` like every other field error), `FileStorageServiceIT`, `TestPhotos`, `fileProblemText`, `FormAlert`.
- New reusable components (registry updated: yes): `RequestListGuard`, `@NoNullElements`, `RequestListRulesTest`; `confirmSave` / `saveRefused` of `useFileUploads`; `TestPhotos.tinyJpeg`, `.fullDetailHuge`, `.manyScans`, `.fullDetail`, `.interlacedPng`, `.pngHeader`.

## 4. How to run & test locally
```
cd backend
./mvnw -Dtest='ImageHeaderTest,ImageCleanerTest,RequestListGuardTest,RequestListRulesTest' \
       -Dit.test='FileStorage*IT,HeavyListRequestIT,OneTimeSecurityTesterIT' -Dsurefire.failIfNoSpecifiedTests=false verify
cd ../web && pnpm exec vitest run src/components/files src/components/expenses
pnpm --filter @hsp/web e2e expenses-tester.spec.ts     # needs the stack of web/README.md; own ports with E2E_API_URL, E2E_WEB_URL, E2E_MAILPIT_URL, E2E_DB_CONTAINER
```
Test users / seed data: nothing new. The crafted pictures are made in memory by `TestPhotos`; there is no binary file in the repository.

## 5. Build & test results
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend, local (three parts in parallel, the 7 timing classes alone afterwards; test files checked against the repository: all ran) | 909 unit + 1,398 integration = 2,307 | 2,306, 1 old skip | 0 |
| Backend, CI (its total line counts 915 unit tests; the lines per class add up to 909) | 915 + 1,398 | all, 1 old skip | 0 |
| packages/shared | 56 files, 661 | 661 | 0 |
| web | 65 files, 426 | 426 | 0 |
| mobile, first run in a fresh copy | 34 files, 246 | 245 | 1: `PeopleScreen.test.tsx` "a name of 100 characters…"; the file took 81 s; the message was not kept, so the cause is not proven |
| mobile, second run | 34 files, 246 | 246 | 0 |
| Playwright, own stack: `expenses-tester.spec.ts`, `expenses.spec.ts` | 3 | 3 | 0 |
| Playwright, CI, all specs | 107 | 107 | 0 |
| Contract (`gen:api` without a difference), typecheck, lint, format check, web production build | | green | |

**CI:** run `51469561731` on `0487c91` (last code push): backend, frontend and e2e green. The run before, `51464238534` on `cab6f99`, was red twice: `expenses.spec.ts` still expected the behaviour of B-058 (fixed in `7b7fed5`), and an old phone test pressed too early (6.9).

### 5.1 B-056: before and after
| | Before (F-007 security report and Manager) | After (measured 2026-12-24) |
|---|---|---|
| Crafted picture, full detail, about 50 megapixels, under 1 KB | +330 MB, two at once +660 MB | refused as too large in 23 ms, +0 MB |
| 10 KB file with 1,000 scans | 43 s | refused as unreadable in 19 ms, +0 MB |
| Heaviest accepted picture (75 million samples), 10 scans | | 1.4 s (4:4:4), 2.4 s (4:2:0), 3.0 s (4:2:0 with the detail of a photo) |
| The same with 20 scans / 50 scans | | 4.3 s accepted / refused after 6.1 to 6.2 s |

**Memory of the server** (`eclipse-temurin:21-jre`, real jar, `-Xmx512m`, own database and storage; `VmHWM` of the process, reset before each upload; 1 MB = 1,048,576 bytes; heap filled from the start, so that only memory outside the heap can grow):

| At the same moment | Growth |
|---|---|
| 1 × 4:2:0, 7,071 × 7,071 | 142 MB |
| 1 × 4:4:4, 5,000 × 5,000 | 142 MB |
| 2 × 4:2:0 | 284 and 285 MB |
| 2 × 4:4:4 | 285 MB |
| 2 × 4:2:0 with the detail of a photo | 266 and 290 MB |
| 3 × 4:2:0 (the third waits; in 1,412 MB) | 283 MB |

When the heap is not full yet, the process grows by up to 359 MB for two pictures. The rest is heap, which the operator has already planned.

**Containers with a fixed limit:**
| Limit | Result |
|---|---|
| 812 MB = heap + 300 MB (the figure of design 5.2) | **stopped, out of memory** (exit 137), by the first two pictures at once; the server at rest already used 521 MB |
| 1,412 MB = heap + 900 MB (the figure now in the README) | 50 heavy uploads, two at a time, most of them next to 40 other requests: not stopped, no out-of-memory event, peak 1,327 MB |

Beside a full heap the server alone uses up to about 550 MB (it grows with the number of threads that have worked on pictures). Therefore 600 MB for Java + 300 MB for two pictures. **Two pictures stay below 300 MB, so `max-concurrent` stays 2.** The interim advice of B-056 (1 at a time and 400 MB) is replaced.

### 5.2 B-051: before and after
| Request | Before | After |
|---|---|---|
| 40,000 `null` in a one-time charge | 109 s (F-006) | 400 in 13 to 74 ms, all seven requests |
| 40,000 `{}` | 71.6 s (design trial) | the same |
| Expense with 40,000 file ids | (body limit of F-007) | 413 in 2 to 5 ms |

Largest valid lists, still accepted: 5,000 flats of a charge head 6.6 s; one-time charge for 2,000 flats 4.7 s; 200 links to confirm 6.6 s; 5,000 opening balances (see 7.2).

### 5.3 Request classes checked (AC-1.12)
`RequestListRulesTest` finds them itself from every `@RequestBody` of every controller, 62 classes (it prints the list), and fails for a new class that breaks a rule:
- **auth:** LoginRequest, OtpRequest, RefreshRequest
- **billing:** BillingSettingsUpdate, BulkReminderFilter, CancelBillRequest, CancelChargeRequest, CancelMonthRequest, ChargeHeadCreate, ChargeHeadUpdate, GenerateRequest, HeadFlatInput, HeadFlatsUpdate, HeadVersion, LateFeeSettings, NewRateRequest, OneTimeChargeForm, OneTimeChargeIssueRequest, OpeningBalancesUpdate, OpeningBalanceInput, PaymentCreate, PaymentPreviewRequest, PaymentReverseRequest, RateInput, SendReminderRequest, WaiveLateFeeRequest
- **expense:** ExpenseApproveRequest, ExpenseChange, ExpenseForm, ExpenseReasonRequest, ExpenseSettingsUpdate
- **flat:** AddOwnerRequest, CoTenantRequest, ConfirmLinksRequest, ConfirmLinksRequest.Item, DatedVersionRequest, EndPreviewRequest, FamilyAddRequest, FlatRequest, LinkDatesRequest, MyFamilyRequest, PersonChoice, TenancyRequest, TenancyUpdate, TransferRequest, VersionOnly, WingCreate, WingUpdate
- **notification:** DeviceRegistrationRequest, EmailCodeRequest, MyNotificationSettingsUpdate, PreferenceChange, SocietyNotificationSettingsUpdate
- **people:** ActivationRequest, ChangeMobileRequest, InviteRequest, UpdateMeRequest, UpdatePersonRequest, VersionRequest
- **society:** SocietyProfileUpdate
- **test only:** TestRecordRequest, ProbeBody

## 6. Deviations from design (and why)
1. **All passes of a progressive JPEG are decoded, not "only the last" (design 5.2 point 3; point 3 of ADR-017 amendment A).** With `setSourceProgressivePasses(last, 1)` the JDK returns the *first*, blurred pass. Tried with a detailed picture: the text of a bill is illegible. For a picture of one colour there is no difference, which may be why the trial did not show it. **For the architect to confirm;** ADR-017 is corrected with a dated remark. Effect: time grows with the number of scans, bounded by the budget, 50 scans and 6 seconds.
2. **The time limit is also checked at the start of each pass.** The JDK stops reporting progress after about 15 passes; 50 scans ran 11.9 s with `imageProgress` alone, 6.2 s now.
3. **The memory for a server is heap + 900 MB, not heap + 300 MB** (5.1). The 300 MB for the pictures are right, but Java itself needs memory beside the heap.
4. **Samples are not rounded up.** The formula of the design put a 7,071 × 7,071 4:2:0 picture (inside the 50 megapixels) 5,633 samples above the budget.
5. **Scans are counted mark by mark to the end-of-image mark,** not as raw `FF DA` to the end of the file: a film or second picture that a phone adds behind the photo would have been counted. Marks that no real picture has (reserved, a second frame, marks without length before the first scan) are refused, because the decoder reads on behind them. Found by comparing random files with the real decoder: one kind of mark hid 5 scans from my first version. The committed test does 6,000 rounds; 600,000 rounds ran once outside the repository.
6. **"Save" checks the files and the fields together,** so that both answers show at once (design: files first).
7. **`InviteRequest.roles` and `UpdatePersonRequest.roles` changed too** (at most 6, no empty element): the build rule of design 5.1 found them. Side effect in the contract: `minItems` of `InviteRequest.roles` is 0 instead of 1, as for the other lists; an empty list is still refused.
8. **Order of tasks:** T-3 and T-4 before T-2.
9. **One line in an old phone test (`PersonScreen.test.tsx`), outside slice 0:** it pressed "Cancel invite" before the answer to "Renew" was on the screen and then sent the old version; red by chance in CI `51464238534`. It now waits for the status. No assertion was removed.

## 7. Known limitations
1. A 50-megapixel progressive photo needs 3.0 s here. On a server less than half as fast it could reach the 6 seconds and be refused. The web app makes photos smaller first, so this concerns only an app that sends the original (F-009).
2. **Old code, not changed:** saving 5,000 real opening balances in one request took **224 s** (F-005, `OpeningBalanceService`, one write per row). It was accepted. `HeavyListRequestIT` therefore sends 5,000 valid rows without an amount. Only a Society Admin or Treasurer can send it; for the Manager to rate.
3. The memory was measured with `-Xmx512m` only. "Heap + 750 MB with one picture at a time" in ADR-017 is calculated, not tried.
4. The body limit for all requests stays with B-004 (design 5.1 point 5).

## 8. Self-verification
| ID | Status | Evidence |
|---|---|---|
| AC-1.1 | ✅ | `ImageCleanerTest.fullDetailHuge_refusedBeforeDecoding` (within 1 s; on Linux less than 50 MB growth, ran in CI), `FileStorageServiceIT.refusedFilesLeaveNothing`; on the server 23 ms, +0 MB |
| AC-1.2 | ✅ | `ImageCleanerTest.manyScans_refused`, `.theLimitsAreInclusive`, `ImageHeaderTest.everyScanCounts`; on the server 19 ms |
| AC-1.3 | ✅ | `ImageCleanerTest.theHeaviestAllowedPicturesEndInTime` (4 kinds, less than 10 s, CI), `.aPictureThatTakesTooLongIsRefused` |
| AC-1.4 | ✅ | 5.1: container of exactly the README memory not stopped, 290 MB for two. The README asks for heap + 900 MB, not the 300 MB of the design (6.3) |
| AC-1.5 | ✅ | `ImageCleanerTest.aTwelveMegapixelPhonePhotoIsStoredUprightAndSharp`, `.fiftyMegapixelsOfAPhoneAreAccepted`, `.anOrdinaryFullDetailPhotoIsAccepted`, `.transparencyStaysInAPng`; all F-007 file tests unchanged and green |
| AC-1.6 | ✅ | The new `ImageCleanerTest` against the old `ImageCleaner`: 5 of 47 fail, among them both cases (Windows and Linux) |
| AC-1.7 | ✅ | ADR-017 amendment A, README "File storage", `application.yml`, `ImageCleaner`: about 145 MB for one, 290 MB for two, heap + 900 MB, default 2 |
| AC-1.8 | ✅ | `HeavyListRequestIT.fortyThousandEmptyElementsAreRefusedAtOnce`; also as a Tenant in `OneTimeSecurityTesterIT` |
| AC-1.9 | ✅ | `HeavyListRequestIT.oneEmptyElementIsAFieldErrorAtTheList`, `.errorsOfALargeListHaveTheirTexts` |
| AC-1.10 | ✅ | `HeavyListRequestIT.largestValidList_*` (3 tests); opening balances with rows without an amount (7.2) |
| AC-1.11 | ✅ | `OneTimeSecurityTesterIT.emptyFlatIdsAreOneErrorAndAreRefusedAtOnceAlsoForATenant` |
| AC-1.12 | ✅ | `RequestListRulesTest`, 62 classes (5.3) |
| AC-1.13 | ✅ | `ExpenseFormScreen.test.tsx`, `useFileUploads.test.ts`, `expenses-tester.spec.ts` (approval Off and On); by hand with my storage container really stopped, in en, hi and mr |
| AC-1.14 | ✅ | `ExpenseFormScreen.test.tsx` "is saved without the failed file only after it was removed…", `expenses-tester.spec.ts` (removed; chosen again) |
| AC-1.15 | ✅ | `useFileUploads.test.ts` "says no while a file is on its way…" |
| AC-1.16 | ⚠️ | Rule in `useFileUploads` / `FileUploadList`, proven on the expense form. The notice form does not exist yet (AC-3.8, T-20) |
| AC-1.17 | ✅ | `expenses-tester.spec.ts`, first test turned round; real stop of the storage by hand |
| AC-1.18 | open | Gate G-1, security tester |
| T-1 to T-4 | ✅ | Section 1 |

**Old tests turned round** (each because the behaviour changed on purpose; nothing deleted or disabled):
- `OneTimeSecurityTesterIT`: the recorded slow answer is now the fast refusal.
- `expenses-tester.spec.ts`: "Save" with the storage down saves nothing; the refused sixth file must be removed before "Save".
- `expenses.spec.ts`: the refused fourth file must be removed before "Save".
- `FileUpload.test.tsx`: one new required property. `PersonScreen.test.tsx`: see 6.9.

**Self-check list**
1. Every viewer: no resident screen or answer changed. The heavy request was tried as a Tenant too.
2. Traps of the requirements (section 13): 5, `HeadFlatsUpdate` with 5,000 flats is accepted; 6, phone photos are accepted (AC-1.5); 13, the approval On case is in the browser test.
3. Deviations against permissions and security: none widens access. 6.1 keeps more decoding time, bounded by 6 seconds.
4. Inputs: `null`, `{}`, one bad element, cut-off files, random files, hidden frames and marks.
5. Screens: the expense form at 390 and 1280 px. Marathi 390, Hindi 1280 and English 390 were looked at; the texts were read in all three languages.
6. Nothing weakened: see the list above.
7. Clean push: format check and lint green, CI `51469561731` green.

## 9. Rework log (if sent back)
None.

---

# 10. Slice 1: notices on the server, without files (T-5 to T-9)

## 10.1 Task checklist
- [x] T-5 migration V23, entities, permissions, audit actions, error codes: `c929e77`
- [x] T-6 text rules on server and in the shared code, body limit: `5d56b81`
- [x] T-7 drafts, "save once", audit, list of all notices: `aad86d4`
- [x] T-8 publish, Urgent limit, pin, last day, change, withdraw: `52ed8af`
- [x] T-9 visibility rule, feed, one notice, read receipt, numbers before publishing: `2c4098b`

## 10.2 Files
- **Backend, new:** package `com.hsp.notice` (controller, dto, entity, repository, service); `V23__notices.sql`, the same file as `design-sql/`.
- **Backend, changed:** `Permission`, `RolePermissions`, `AuditAction`, `ErrorCode`, `ConstraintErrors`, `TextRules` (three new methods), `messages*.properties`.
- **Shared:** `validation/notices.ts`, `validation/text.ts`, `constants`, texts of 9 error codes in en, hi and mr, `test-fixtures/text-spaces.json` and `notice-rules.json`, `openapi.json` and generated types.
- **Mobile:** one test (`src/lib/textRules.test.ts`). **Web:** nothing.
- **Endpoints now there:** N1 to N10 of design 3.1. Not yet: files (N11 to N14, T-19) and the committee's view of the receipts (N15, N16, T-12).

## 10.3 Reuse
- Reused: `AdvisoryLock`, `CallerCheck`, `RequestKeys`, `AuditLog`, `SearchText`, `PageQuery` / `PageResponse`, `BusinessTime`, `DateText`, `RequestBodyLimit`, `@NoNullElements`, `ResidentAccessService.summaries`, `NotificationContacts`, `ResidenceLookup`, and the module `com.hsp.expense` as the model.
- New reusable components (registry updated: yes): `NoticeVisibility`, `NoticeReaders`, `NoticeRepository.LIVE`, `TextRules.strip` / `.length` / `.lines` with `stripSpaces` / `textLength` / `normaliseLineBreaks`, the notice schemas, `NoticeApiSupport`.

## 10.4 How to run and test locally
```
cd backend
./mvnw -Dtest='Notice*Test,TextRulesTest,GuardRail*Test,RequestListRulesTest,RolePermissionsTest' -Dit.test='Notice*IT,RlsInventoryIT,HealthAndFlywayIT' -Dsurefire.failIfNoSpecifiedTests=false verify
cd ../packages/shared && pnpm exec vitest run validation
```
No seed data: every test makes its own society. By hand: log in as Society Admin or Committee member, `POST /api/v1/notices` with header `Idempotency-Key`.

## 10.5 Build and test results
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend, local, whole suite (three parts in parallel, the 7 timing classes alone afterwards) | 2,506 | 2,505, 1 old skip | 0 |
| Backend, CI | 1,025 + 1,474 = 2,499 | all, 1 old skip | 0 |
| packages/shared, first run | 57 files, 819 | 818 | 1: `lint-rule.test.ts` "flags fetch…"; the message was not kept, so the cause is not proven |
| packages/shared, that file alone and then the whole suite again | 2, then 819 | all | 0 |
| mobile | 35 files, 248 | 248 | 0 |
| web, CI only (no web file changed) | 65 files | all | 0 |
| Playwright, CI only | 107 | 107 | 0 |
| Contract (`gen:api` without a difference), typecheck, lint, format check | | green | |

All backend test classes of the repository ran (names compared with the reports; the three left over are two abstract classes and an annotation). The local and the CI number differ because two classes of the same name ran in two local parts, and CI runs two classes both as unit and as integration test.

**CI:** run `51510114295` on `2c4098b` (last code push): backend, frontend and e2e green. The runs of the pushes of T-7 and T-8 were cancelled by the next push.

## 10.6 Deviations from the design (and why)
1. **`NoticeVisibility` asks `ResidenceLookup.currentFlatLabels`, not `FlatRecipients.currentFlatIds`,** the same question as `NoticeReaders`. One source for one person and for many cannot drift apart. The meaning is the same: a link without a move-out date.
2. **`NoticeViews` may read the status too** (design 5.5 names four classes). It only shows the state and the possible actions to a manager who has already been let in. Written down in the guard rail `NOTICE_STATE_ALLOWED`.
3. **An extra guard rail `NOTICE_NAMES_NO_ROLE`:** no class of the module uses a constant of `Role`.
4. **A list of files that is too long answers `validation.fileCount`** ("at most {max} files"), as expenses do; design 3.3 says `validation.size`, whose text speaks of characters.
5. **The reason in the audit row goes through `TextRules.neutralise`, not `replaceUnsafe`,** which would turn the joiner of a Marathi word into "?". The reason was already checked, so nothing unsafe can be in it.
6. **Pin a pinned notice, or unpin one that is not pinned: 200, nothing changes, no audit row.** The design does not name the case.
7. **A withdrawn or expired notice cannot be unpinned (`NOTICE_NOT_LIVE`).** A withdrawal clears the pin; an expired pin does not count.
8. **`NoticeVisibility` and `NoticeReaders` came with T-8,** because the audit row of a publish holds the number of readers. Their endpoints and tests are in T-9.
9. **`NoticeListItem` has no `read` yet** (T-12), and `addFiles` / `removeFiles` are always false until T-19.

## 10.7 Known limitations
1. **No message is sent yet** (T-11). Publishing on this state of the branch tells nobody, and a reader's Inbox item is not marked Read.
2. A person whose move-in date is in the future counts as current, as everywhere in HSP. The product refuses such dates; only a direct change of the database makes one. Both rules agree on it.
3. Two managers can still both see a free place in "Urgent" (N10). The limit itself is checked under the lock, so the slower one is refused with the time of the next one.
4. Not measured yet: 6,000 readers and 2,000 notices (AC-4.9, 7.6, 8.9; T-13). `NoticeLogIT` and the full matrix are T-13 too; the text forms of all records hide the title, the text and the reason already.

## 10.8 Self-verification
Server side only; the screens are T-14 to T-18.
| ID | Status | Evidence |
|---|---|---|
| AC-2.2, 2.3, 2.4, 2.5, 2.7, 2.8 | ✅ server | `NoticeDraftIT`; `NoticeRulesTest` and `notices.test.ts` on the same file; `NoticeConcurrencyIT.twoSavesOfOneForm` |
| AC-2.6 | ⚠️ | `NoticeDraftIT.aDraftIsDeleted`; its files come with T-19 |
| AC-4.2, 4.3, 4.6, 4.7, 4.8, 4.10 | ✅ server | `NoticePublishIT`, `NoticeConcurrencyIT.twoUrgentNoticesForOnePlace`, `.tenAtOnce`, `.theRoleIsCheckedAgainAfterTheLock` |
| AC-4.1, 4.4 | ⚠️ | Published once, also by two at once; the message is T-11 |
| AC-4.9, 7.6, 8.9 | open | T-13 |
| AC-5.1 to 5.8 | ✅ server | `NoticePinExpiryIT`, `NoticeStateTest` (last nanosecond before midnight IST, fixed clock), `NoticeConcurrencyIT.twoPinsForOnePlace`, `NoticeFeedIT.theOrder` |
| AC-5.9 | ⚠️ | The notice itself: `NoticeDetailsIT.theLastDayEndsAtMidnightInIndia`; the file is T-19 |
| AC-6.1 to 6.5, 6.7, 6.8 | ✅ server | `NoticeChangeWithdrawIT`, `NoticeConcurrencyIT.aChangeAndAWithdrawal` |
| AC-6.6 | open | T-11 |
| AC-7.1 | ⚠️ | `NoticeListIT`; "Read by" is T-12 |
| AC-7.2, 7.3, 7.5 | ✅ server | `NoticeListIT`, `NoticeDetailsIT.aManagerOpensEveryStatus`, `NoticeDraftIT.onlyManagersWrite` |
| AC-8.1 to 8.3, 8.5 to 8.7 | ✅ server | `NoticeFeedIT` (pictures and PDFs are 0 until T-19) |
| AC-9.1, 9.3, 9.4 | ⚠️ | `NoticeDetailsIT`; files T-19, Inbox item T-11 |
| AC-10.1 to 10.7, 10.10 | ✅ without files | `NoticeReadersIT.bothRulesAgree`, `NoticeFeedIT.whoIsNotLinkedGetsOneAnswer`, `NoticeDetailsIT`, `NoticeIsolationIT` |
| AC-10.9 | ⚠️ | The address of a notice; the address of a file is T-19 |
| AC-10.8, 10.11 | open | T-19, T-13 |
| AC-11.7, 11.8 | ✅ | `NoticeDetailsIT.aManagerOpensEveryStatus`, `.nobodyElseFindsWhatIsNotLive`, `.twoDevicesMakeOneReceipt` |
| AC-13.1 | ✅ | `RlsInventoryIT`, `NoticeSchemaIT` |
| AC-13.3 | ✅ for slice 1 | The audit asserts in `NoticeDraftIT`, `NoticePublishIT`, `NoticeChangeWithdrawIT`; no row for an opening |
| AC-13.5, 13.6 | ✅ for slice 1 | `NoticeDraftIT.aListOfFilesIsRefusedByItsSizeAlone`, `.aBodyThatIsTooLargeIsNotRead`, `RequestListRulesTest` |
| AC-13.7 | ✅ error texts | `I18nTranslationsTest` and the key tests of the shared package |
| AC-13.9 | ✅ | List below |
| T-5 to T-9 | ✅ | 10.1 |

**Old tests changed on purpose** (each only got new lines; nothing removed or loosened): `RlsInventoryIT` (2 tables), `HealthAndFlywayIT` (version 23, 2 tables), `RolePermissionsTest` (4 permissions per role), `TextRulesTest` and `text.test.ts` (new cases), `GuardRails`, `GuardRailRulesTest`, `GuardRailBadExamplesTest` (2 new rules).

**Self-check list**
1. Every viewer: 15 kinds of person, one by one, in the feed, the search, the details and the two rules (`NoticeReadersIT`). A reader's answer is compared field by field (`NoticeDetailsIT.whatAReaderGets`, also as Treasurer).
2. Traps of design 9.1: 1 no file code; 7 a repeat opening writes nothing; 8 the feed of a manager; 9 the status before the version; 10 the clock; 11 and 12 the text rules; 16 no NULL gap (`NoticeSchemaIT` tries each shape with each value missing). 13 to 15 are slice 2.
3. Deviations: none widens who sees what.
4. Inputs: HTML, Markdown, `=1+1`, SQL, control and format characters, 25 kinds of space, emoji at the limits, `%`, `_`, `\` and NUL in the search.
5. Screens: none in this slice.
6. Nothing weakened.
7. Clean push: see 10.5.

---

# 11. Slice 2: messages and read receipts on the server (T-10 to T-13)
**Date:** 2026-12-24 · Server only, no screen. **Read first:** 11.5 (what happens when a gate fails) and 11.7, point 1 (open question).

## 11.1 Task checklist
- [x] T-10 Source gate and `markRead` in the notification module: `c5a59ff`
- [x] T-11 one message to every reader when a notice is published: `e40db21`
- [x] T-12 read receipts for the committee: `de33cf5`
- [x] T-13 matrix, permissions, log, timing: `634bb06`, `8f56f12` (test data)

## 11.2 Files
- **Backend, new, `com.hsp.notification`:** `api/NotificationSourceGate`, `delivery/SourceChecks`.
- **Backend, changed, `com.hsp.notification`** (only what design 2.2 lists): `DeliveryReason` (`SOURCE_CLOSED`), `NotificationReadState` and `InboxService` (`markRead`), `InboxItemRepository` (`markReadOfSource`), `NotificationStore` (`ClaimedDelivery` with the Source; one shared select serves both claim queries), `DeliveryWorker`, `NotificationDispatcher`.
- **Backend, new, `com.hsp.notice`:** `NoticeNotificationTypes`, `NoticeNotifications`, `NoticeNotificationAudience`, `NoticeSourceAccess`, `NoticeReadController` (N15, N16) and its five DTOs.
- **Backend, changed, `com.hsp.notice`:** `NoticeCommandService` (the message, in `create` and `publish`), `NoticeQueryService`, `NoticeReadService`, `NoticeReadRepository`, `NoticeViews`, `NoticeListItem.read`, `AllNoticesController`.
- **Backend, changed, other modules:** `FlatResidenceLookup`, `FlatLinkRepository` (11.5, point 6); `notifications*.properties`.
- **Shared:** the label `deliveryReason.SOURCE_CLOSED` in en, hi and mr; `openapi.json` and generated types.
- **Migrations, web, mobile:** none.
- **Tests, new:** `SourceGateIT`, `InboxSourceReadIT` (with `TestSourceGate`, `SourceTestSupport`), `NoticeNotificationIT`, `NoticeReadReceiptIT`, `NoticeVisibilityMatrixIT`, `NoticePermissionMatrixIT`, `NoticeTimingIT`, `NoticeLogIT`.

## 11.3 Reuse
- Reused: `NoticeReaders.among`, `NoticeVisibility`, `NotificationTestSupport`, `RecordingPushSender`, `PushTest`, `AbstractPermissionMatrixIT`, `SearchText`, `PageQuery`; `ExpenseNotificationTypes` as the model.
- New reusable (registry updated: yes): `NotificationSourceGate`, `NotificationReadState.markRead`, `NoticeReadService`, `AbstractPermissionMatrixIT.prepare`.

## 11.4 How to run
```
cd backend
./mvnw -Dtest='GuardRail*Test,LinkChecksTest' -Dit.test='Notice*IT,SourceGateIT,InboxSourceReadIT,InboxIT,QuietHoursIT,PushDeliveryIT' -Dsurefire.failIfNoSpecifiedTests=false verify
```
Run `NoticeTimingIT` alone when the figures matter.

## 11.5 Deviations and choices (and why)
1. **A gate that throws or gives no answer** (the design does not say): only the Deliveries of that Source kind wait; the rest of the batch goes out. The worker counts it as a temporary failure (`PROVIDER_ERROR`): Queued again after 1, 5 and 30 minutes, then Failed. The dispatcher, which never queues again, sets it to Failed. Nothing is sent without an answer. A kind without a gate behaves as before; two gates for one kind stop the start of the server.
2. **A notice that was withdrawn or expired before the worker made the messages gives nobody a message,** so no Inbox item for it either.
3. **`markReadOfSource` does not raise the version of the Inbox item,** so a person who has the inbox open gets no conflict.
4. **The relation in a receipt row comes from the roles.** Every role that is not a resident role shows as "Committee", so the Treasurer does too.
5. **Hindi and Marathi say "नोटिस" / "नोटीस",** because "सूचना" already means a notification in the app. Drafts for the product owner.
6. **`FlatResidenceLookup.currentFlatLabels` reads links and flats in two queries, not one join** (F-003 code, outside the slice). First measurement of T-13: "all notices" took 5,305 ms, over the 3,000 ms of AC-7.6. Cause: this join alone took 4.1 s for 6,000 people while the tables had no statistics (58 ms after `ANALYZE`), the same cause as F-010 BUG-7. After the change: 926 ms. The target is unchanged. People, profile and the visibility rule use the same method.
7. **The matrix has 16 kinds of person instead of 11:** also a login that is still valid after moving out, a manager who lost the role and has no flat, and the other society as manager and as owner.

## 11.6 Build and test results
| Suite | Run | Result |
|---|---|---|
| Backend, local, whole suite without the timing classes (three parts in parallel) | 1,573 + 505 + 515 = 2,593 | 0 failed, 1 old skip |
| Backend, local, the 8 timing classes alone | 11 | 10 green, `NoticeTimingIT` failed on its test data (below); green after the fix together with four classes that use fixed numbers or RLS (25 tests) |
| Backend, CI | 1,025 + 1,572 = 2,597 | 0 failed, 1 old skip |
| packages/shared, local and CI | 57 files, 819 | all green |
| mobile and web, CI only (no file changed there) | 35 files, 248; 65 files, 426 | all green |
| Playwright, CI only | 107 | all green |
| Contract against a fresh export, typecheck, lint, format check | | green |

All backend test classes ran (names compared with the reports; the three left over are two abstract classes and an annotation). The three big parts were not repeated after the fix of the test data: only that one test file had changed. CI ran everything together on the final state.

**CI:** run `51526849707` on `8f56f12` (last code push): backend, frontend, e2e green. The run before, `51521476405` on `634bb06`, was **red**: 1 error, `NoticeTimingIT`, "duplicate key … ux_person_mobile". Cause: the test loaded people with mobile numbers of `MoneyTypesTesterIT`, and CI runs all classes in one database. The first correction hit `NotificationTimingTesterIT`; the numbers are now 7_4xx to 7_6xx. No product code was involved. The runs of T-10 to T-12 were cancelled by the next push.

**Timing** (`NoticeTimingIT`: 2,000 flats, 6,000 residents and 2 more readers, 2,000 live notices of 5,000 characters, 120,000 receipts; milliseconds):
| What | Target | Local, alone | CI |
|---|---|---|---|
| Feed, first page | 3,000 | 57 | 28 |
| Feed, last page of 100 | 3,000 | 85 | 37 |
| Feed, unread only | 3,000 | 52 | 35 |
| Feed, search in the text | 3,000 | 101 | 93 |
| All notices, first page (5,305 before 11.5, point 6) | 3,000 | 926 | 492 |
| All notices, search | 3,000 | 613 | 471 |
| One notice, first opening | 3,000 | 132 | 42 |
| Read receipts, line | 3,000 | 368 | 298 |
| Read receipts, first page | 3,000 | 350 | 293 |
| Read receipts, search and filter | 3,000 | 298 | 179 |
| Numbers before publishing | 3,000 | 265 | 199 |
| Publish | 3,000 | 930 | 347 |
| Inbox items of all 6,001 after the publish | 60,000 | 3,844 | 2,320 |
| All pushes gone (F-010 target, 15 minutes) | 900,000 | 39,089 | 8,707 |

Every target is met; the 45 s of B-047 is far away. The notification timing classes stayed inside their limits with the new check (Inbox for 6,000 people 6.0 to 7.2 s local).

**Failures on the way, all explained:** `NoticeNotificationIT` 2 (wrong field name and wrong SQL in the test); `NoticeReadReceiptIT` 3 (the test expected a missing key, the API sends `null` as everywhere); `NoticeLogIT` 1 (push token in the test too short); `NoticeTimingIT` 1 (real: 11.5, point 6) and the number collision above.

## 11.7 Known limitations and open questions
1. **For the architect or Manager: a held push of a person who stays Active but is no longer a reader is still sent** (for example, a Committee member without a flat who loses the role between 23:30 and 07:00). The gate of design 2.2 asks per Source, not per person. The push holds the title only, the Inbox item made at the publish holds it already, and "Open" says "no longer available". Who moves out through the product is deactivated and gets nothing (`whoMovesOutWhileThePushIsHeldGetsNone`). Closing it needs a change of F-010 beyond 2.2.
2. A notice opened before the worker made its Inbox item leaves that item unread until the next opening.
3. The notification settings show the e-mail switch of F-010 for "Notices" too, although no notice e-mail exists.
4. The names of the Category and of the two types for the screens come with T-14.
5. An Inbox item keeps its title after a withdrawal (E-5, as required).

## 11.8 Self-verification
| ID | Status | Evidence |
|---|---|---|
| AC-4.1, 4.4 (message) | ✅ server | `NoticeNotificationIT.everyReaderButThePublisher`, `.onlyOnceForEver` |
| AC-6.6 | ✅ server | `NoticeNotificationIT.openFromTheInbox`, `.aWaitingPushOfANoticeThatIsOverIsNotSent` |
| AC-7.1 | ✅ server | `NoticeReadReceiptIT.theColumnInTheListOfAllNotices` |
| AC-9.4 | ✅ server | `NoticeNotificationIT.openingTheNoticeReadsTheInboxItem`, `InboxSourceReadIT` |
| AC-4.9, 7.6, 8.9, 11.9, 12.10 | ✅ local and CI | `NoticeTimingIT`, figures above |
| AC-10.11 | ⚠️ | `NoticeVisibilityMatrixIT`, 16 × 4 cells, five doors; the file door is T-19 |
| AC-11.1 to 11.5 | ✅ server | `NoticeReadReceiptIT.peopleAndFlats`, `.beforeTheLastUpdate`, `.peopleWhoComeAndGoAndTheEndOfTheNotice` |
| AC-11.6 | ✅ server | `NoticeReadReceiptIT.nothingAboutOthersForAnybodyElse`, `NoticePermissionMatrixIT` |
| AC-11.10 | ✅ | `NoticeLogIT`; no export exists |
| AC-12.1, 12.2, 12.5 to 12.7, 12.9 | ✅ | `NoticeNotificationIT`: `.everyReaderButThePublisher`, `.atNightUrgentGoesAndNormalWaits`, `.onlyOnceForEver`, `.nothingWithoutAPublish`, `.peopleWhoComeAndGo`, `.languagesAndTheTitleAsItIs` |
| AC-12.3 | ⚠️ | Server: `NoticeNotificationIT.settingsAndLog`; the labels are T-14 |
| AC-12.4 | ⚠️ | Server: `.openFromTheInbox`; the way to the screen is T-14 |
| AC-12.8 | ✅ | `SourceGateIT`, `NoticeNotificationIT.aWaitingPushOfANoticeThatIsOverIsNotSent` |
| AC-13.2 | ✅ server, without files | `NoticePermissionMatrixIT`: six roles, all 13 endpoints |
| AC-13.4 | ✅ without files | `NoticeLogIT` |
| AC-13.7 | ✅ Templates, label | `TemplateCatalogueTest`, the key tests of the shared package |
| AC-13.9 | ✅ | No old test case was changed. Two test base classes got additions: `AbstractPermissionMatrixIT.prepare` (does nothing by default), `NoticeApiSupport` (two static helpers) |
| T-10 to T-13 | ✅ | 11.1 |

**Self-check list**
1. Every viewer: the matrix above, over HTTP; receipts as Treasurer, Owner, Tenant, Family member.
2. Traps: 13 (`everyReaderButThePublisher`, "Not linked"), 14 (nothing set; at night and with the switch Off), 15 (11.2), 7 and 8 (still green).
3. Deviations: none widens who sees what; 11.7, point 1 is a limit of the design, reported.
4. Inputs: `NoticeReadReceiptIT.wrongParameters`; titles with joiners and markup in the message.
5. Screens: none.
6. Nothing weakened; no target changed.
7. Clean push: 11.6.

---

# 12. Slice 3 (T-14 to T-18): web and phone, without files

**Date:** 2026-12-24. No file upload or download of a notice exists on any layer; `fileIds` is not sent. No backend file was changed.

## 12.1 Task checklist
- [x] T-14 shared api, hooks, menu, labels, texts: `b03617a`
- [x] T-15 web S-50 and S-51: `3874885`
- [x] T-16 web S-52 and S-53: `927789b`
- [x] T-17 web S-54 and the read line: `db77ba4`
- [x] T-18 phone S-50, S-51, S-52, push forward: `ddce71d`

## 12.2 Files
- **Shared, new:** `api/notices.ts`, `api/hooks/notices.ts`, `format/notices.ts`. **Changed:** `api/errors.ts` (`fieldErrorKeys`, taken out of `api/expenses.ts`), `auth/menu.ts`, `format/notifications.ts` (`NOTICE` → `/notices/<id>`), `constants/index.ts`, `validation/notices.ts` (`noticeSearch`, `checkNotice`), `i18n/locales/{en,hi,mr}.json`.
- **Web, new:** `components/notices/*`, `components/form/TickField.tsx`, five pages under `app/(app)/notices`. **Changed:** `ListPage` (`renderRows` instead of `columns`), `DateField` (`max`), `app/layout.tsx` (`formatDetection`).
- **Phone, new:** `components/notices/*`, three routes under `app/(app)/notices`. **Changed:** `lib/push.ts`, `InboxItemScreen` (`fromPush`), `notifications/[id].tsx`, `_layout.tsx`.

## 12.3 Reuse
- Reused: `validation/notices.ts`, `ListPage` / `ListScreen`, `DataTable`, `FilterBar`, `CancelBillsDialog` (`reasonSchema`), `ConfirmDialog`, `DetailsList`, `RequirePermission`, `useListState`, `newRequestKey`.
- New reusable (registry updated: yes): `fieldErrorKeys`, `TickField`, `ListPage renderRows`, `DateField max`, the notice api, hooks and components, `FeedList` with one card per `type` (F-011).

## 12.4 How to run
```
(cd packages/shared && pnpm exec vitest run api/notices.test.ts api/hooks/notices.test.tsx format/notices.test.ts validation/notices.test.ts)
(cd web && pnpm exec vitest run src/components/notices)
(cd mobile && pnpm exec jest src/components/notices src/components/notifications src/navigation src/lib/push.test.ts)
```
By hand: log in as Asha Patil (Society Admin) and write a notice under "Notices". People with flats: `web/e2e/seed-billing.sql` (Bela Joshi, +91 90000 00702, owner of two flats). Ravi Kulkarni (+91 90000 00102) has a role but no flat: he sees the "not linked" text.

## 12.5 Deviations and choices (and why)
1. **A push goes on to its target only for a notice** (design 6.4 says for every target). For bills and payments F-010 AC-7.3 asks for the Inbox item to open, so those stay there.
2. **The upload and download helpers named in design 6.2 are not built.** They come with T-19 (gate G-1).
3. **The publish question has a second sentence:** "You can correct the notice later, but no second message is sent." AC-4.1 has only the first; the task of this slice asked for it. The number does not count the publisher (Q21) and is asked fresh each time.
4. **At the Urgent limit the person reads the limit text instead of the question.** The server decides again at the publish.
5. **Publishing a changed draft takes up to three requests** (save, publish, pin), because the publish request has no pin. If a later one fails, the form says how far it got. A new notice is one request, all or nothing. A draft that nobody touched is published without a save, so nobody appears as "last changed by".
6. **S-51 has the tick "Publish as Urgent" next to "Publish" of a draft.** "Pin" follows after publishing.
7. **S-54 shows the title only when the person comes from the notice.** Asking the server for it would record a reading.
8. **The line "The committee can see that you opened this notice." is always there** (design 6.3), so also on a draft, where nothing is recorded.
9. **A refusal of the server wins over what was read before:** a withdrawn notice leaves the page with the next request.
10. **Hindi and Marathi texts are drafts** for the product owner to read.

## 12.6 Build and test results
| Suite | Where | Result |
|---|---|---|
| packages/shared | local, on `ddce71d` | 60 files, 846 tests, all green |
| web | local, on `ddce71d` | 71 files, 493 tests, all green |
| mobile | local, on `ddce71d` | 38 files, 271 tests, all green |
| typecheck, lint, format check | local | green |
| Production build of the web app | local, in a separate copy | green |
| CI, run `51532747647` on `ddce71d` (last code push) | GitHub | backend 1,025 + 1,572 = 2,597 (1 old skip), shared 846, web 493, mobile 271, Playwright 107: all green |

The CI runs of T-14 to T-17 were cancelled by the next push. The backend suite and the old Playwright tests ran in CI only.

The number of files run equals the number of test files in the repository (60, 71, 38).

**Browser check** (own copy, own ports and containers, Chrome, not in the repository): one script writes, publishes, pins, reads, changes and withdraws a notice, and opens S-50 to S-54 at 390 px and 1280 px in en, hi and mr, with a long Marathi title and hostile text: nothing scrolls sideways, no raw text key, no console error, no policy violation. The `Content-Security-Policy` of `/notices` equals the one of `/expenses` (nonce aside). I looked at the pictures of all 390 px screens and at a part of the 1280 px ones. T-22 writes the lasting `notices.spec.ts` and collects the screenshots.

**Failures on the way, all explained:** typecheck of `api/notices.ts`, TS2367 (a needless comparison, removed); `NoticeFormScreen.test.tsx` "sends the same key again …", `notice-failure` not found (the stand-in server answered between the two clicks of the double click, so a second try was sent; it now takes 100 ms, the assertion is unchanged); the browser script, "Expected substring: Read by 1 of, Received: Read by 2 of 5 people" (wrong expectation: the committee member is a reader too, BR-4). `PeopleScreen.test.tsx` and `lint-rule.test.ts` did not fail.

**Existing tests changed because behaviour changed by design:** `mobile/src/lib/push.test.ts`, five expectations: the target of a push is now `/notifications/<id>?open=1` (R-6, design 9.2). In `InboxItemScreen.test.tsx` the stand-in router got `replace`. All other changes to old test files are additions.

## 12.7 Known limitations and open questions
1. **The phone screens were tested with Jest only, never on a device or emulator.** DC-13 stays open and is not passed.
2. Notification settings and log show the new labels through the shared keys (unit tests); those two screens were not opened in the browser for this slice.
3. The defaults in `web/e2e/support.ts`, `db.ts` and `playwright.config.ts` still point at the ports and the container of the product owner's own stack; CI needs them. Whoever runs the browser tests locally has to set all `E2E_*` variables.
4. **Still open from slice 2, for the Manager:** 11.7, point 1 (held push of a person who stays Active but is no longer a reader).

## 12.8 Self-verification
| ID | Status | Evidence |
|---|---|---|
| AC-2.1 | ⚠️ | `NoticeFormScreen.test.tsx`; the files part is T-20 |
| AC-2.2 to 2.8 (web) | ✅ | `NoticeFormScreen.test.tsx`, `NoticeScreen.test.tsx` (delete), `NoticesFeedScreen.test.tsx` (2.8) |
| AC-4.1 to 4.7 (web) | ✅ | `NoticeScreen.test.tsx` "publishing a draft from its page", `NoticeFormScreen.test.tsx`; browser |
| AC-5.1 to 5.3, 5.7 (web) | ✅ | `NoticeScreen.test.tsx` (pin, unpin, limit; "Change" of an expired one); order and going live again: server, slice 1 |
| AC-6.1 to 6.5, 6.8 (web) | ✅ | `NoticeScreen.test.tsx`, `NoticeFormScreen.test.tsx`; browser |
| AC-6.6, 10.5, 10.9 | ✅ | `NoticeScreen.test.tsx` (web, mobile), `InboxItemScreen.test.tsx`; browser |
| AC-7.1, 7.2, 7.4, 7.5 | ✅ | `AllNoticesScreen.test.tsx`, `NoticeLists.test.tsx` |
| AC-7.3 | ⚠️ | `NoticeScreen.test.tsx` (web, mobile); files are T-20, T-21 |
| AC-8.1 to 8.4, 8.7 | ✅ | `NoticesFeedScreen.test.tsx`, `NoticeLists.test.tsx`, hook test (New goes away); browser |
| AC-8.8 | ⚠️ | Checked in the browser for this slice; the kept screenshots are T-22 |
| AC-9.1 | ⚠️ | `NoticeScreen.test.tsx` (web, mobile); pictures and downloads are T-20, T-21 |
| AC-9.2 | ✅ | `NoticeScreen.test.tsx`, `noHtmlInNotices.test.ts` (web, mobile); browser |
| AC-9.3, 9.5 | ✅ | `NoticeScreen.test.tsx` (web, mobile) |
| AC-9.4 | ✅ | Hook test, `NoticeReadsScreen.test.tsx` (S-54 asks for no notice) |
| AC-9.6 to 9.9 | ❌ not in this slice | T-19 to T-21 |
| AC-9.10, 12.4 | ✅ | `InboxItemScreen.test.tsx`, `push.test.ts`, `navigation.test.tsx` (phone, also after the login); browser (web: Inbox "Open", and the login page keeps the address) |
| AC-10.4 | ✅ | feed, notice and all-kinds tests (web, mobile); browser |
| AC-11.1 to 11.3, 11.6, 11.7 | ✅ | `NoticeReadsScreen.test.tsx`, `NoticeScreen.test.tsx`, `AllNoticesScreen.test.tsx`, mobile `NoticeScreen.test.tsx` |
| AC-12.3 | ✅ labels | `menu.test.ts`, `deliveryReason.test.ts`, key tests; 12.7, point 2 |
| AC-13.7 | ✅ | Key and placeholder tests in three languages; browser |
| AC-13.8 | ✅ | Policy compared in the browser; `proxy.ts` and `next.config.ts` unchanged |
| AC-13.9 | ✅ | 12.6, last paragraph |
| T-14 to T-18 | ✅ | 12.1 |

**Self-check list**
1. Every viewer: manager, Treasurer, owner, person without a flat, manager without `NOTICE_READS_VIEW`; the other kinds of person are the server matrix (slice 2).
2. Traps: 1 (no file code), text never HTML and never a link, no receipt from S-54.
3. Deviations: 12.5; none widens who sees what.
4. Inputs: control characters, wide spaces, emoji, line breaks, markup, a day in the past.
5. Screens: 12.6, browser check. The phone screens were not seen (12.7, point 1).
6. Nothing weakened: 12.6, last paragraph.
7. Clean push: 12.6.

# 13. Slice 4: T-23 stopped at the Manager's stop rule (T-19 to T-22 not started in the repository)

**Result: T-23 is NOT done.** Heap + 1,200 MB with one picture at a time still fails the pass mark, so the work stopped as `HANDOFF.md` (2026-12-24 12:57, item 2d) says. No code, no setting, no README and no ADR was changed; only these notes, the handoff and the plan. The cause is known now, and it is another one than B-061 assumed.

## 13.1 The load test
Own containers and ports, server jar of `a69e05a`, `eclipse-temurin:21-jre`, `-Xmx512m -Xms512m -XX:+AlwaysPreTouch`, 6 processors, 6 upload threads without a pause, 200 reading threads (10 s of every minute without a pause, otherwise 1 to 2.5 s between two requests; 200 threads without any pause slowed the decoder so much that most heavy pictures met the 6 s limit). Mix of 20 uploads: 4 at the budget 4:2:0, 4 at the budget 4:4:4, 11 phone photos, 1 with 50 scans. `anon` sampled every 5 s; 1 MB = 1,048,576 bytes. The upload address was the one of expenses.

| Step | `MALLOC_ARENA_MAX` | Pictures at once | Limit (90 %) | Time under load | Accepted | Highest `anon` | `memory.peak` | Result |
|---|---|---|---|---|---|---|---|---|
| Run A | not set | 2 | 1,412 (1,270) | about 40 s | 21 | 1,376 | 1,403 | **stopped, out of memory** (exit 137), as expected |
| Run B | 2 | 2 | 1,412 (1,270) | about 90 s | 69 | 1,399 | 1,412 | **stopped, out of memory** (exit 137) |
| Fallback 1 | 2 | 1 | 1,412 (1,270) | 145 s | 81 | 1,357 | 1,386 | failed: over the mark; ended by me |
| Fallback 2 | 2 | 1 | 1,562 (1,406) | 241 s | 121 | 1,430 | 1,459 | failed: over the mark; ended by me |
| Fallback 3, the last one allowed | 2 | 1 | 1,712 (1,541) | 802 s | 327 | **1,643** | 1,673 | **failed: over the mark**; `oom_kill` 0; 42 uploads got HTTP 500 (see 13.2); ended by me |

Highest and peak in MB. No step reached 15 minutes or 1,000 pictures, because each had failed before.

## 13.2 The cause
After about 8 minutes of fallback 3 uploads began to fail with HTTP 500: `java.lang.OutOfMemoryError: Cannot reserve 3470237 bytes of direct buffer memory (allocated: 517246188, limit: 518979584)`. The stack trace names the place: `MultipartFile.getBytes()` in `ExpenseFileController.upload` → `ChannelInputStream.readAllBytes` → `sun.nio.ch.Util.getTemporaryDirectBuffer`.

- `getBytes()` reads the temporary file of the upload in one piece. Java makes a buffer of the size of the file outside the heap for that and **keeps it for the thread**. The server has up to 200 request threads and a file may have 5 MB, so this grows with every new thread that handles an upload, until Java's own limit (here 495 MB, about as much as the heap).
- So the memory did not grow because of the pictures being decoded, nor mainly because of the C library. Fewer pictures at a time cannot help, and `MALLOC_ARENA_MAX=2` helps only partly.
- **Two effects:** the server needs up to about one heap more than README says, and after enough uploads by many threads (here after 8 minutes) **uploads fail with HTTP 500 again and again until a restart**.
- The same call stands in `FlatImportController` (three times, Excel import of flats). F-007 code; nothing of F-008 adds to it yet.

## 13.3 Trial of a correction (only in my own copy, not in the repository)
One change in `ExpenseFileController`: the upload is read in pieces of 8 KB into one array of its size. Settings of the original run B: **1,412 MB, two pictures at a time, `MALLOC_ARENA_MAX=2`.**

| Time under load | Accepted | Highest `anon` | Highest of minutes 5 to 10 / of the last 5 minutes | `memory.peak` | `oom_kill` | HTTP 500 |
|---|---|---|---|---|---|---|
| 1,427 s | 1,006 | 1,334 MB | 1,287 / 1,334 MB | 1,367 MB | 0 | 0 |

The server survived the whole time and far more pictures than in any other step, and the steep growth is gone. **It still misses two of the three marks:** the highest value is 64 MB over 1,270 MB, and the last 5 minutes are 47 MB above minutes 5 to 10 (allowed: 30). So this is not a passed run B either; between minute 5 and the end the highest value of each 2 minutes went up and down between 1,286 and 1,334 MB. Whether a slow growth is left cannot be said from one run. 1,334 MB would be within 90 % of a limit of 1,562 MB (heap + 1,050 MB; mark 1,406): calculated, not run.
Not tried: the correction without `MALLOC_ARENA_MAX`, the correction at 1,562 MB, the Java setting `-Djdk.nio.maxCachedBufferSize`, the notice upload address.

## 13.4 Acceptance criteria
| ID | Status | Evidence |
|---|---|---|
| AC-1.4 | ❌ | Holds for a burst only (5.1). With continuous uploads a container of the README size is stopped after 40 to 90 s, with and without `MALLOC_ARENA_MAX=2` (13.1) |
| AC-1.7 | ⚠️ | The four places still agree with each other, but the figure in them (heap + 900 MB) is a burst figure. Not corrected: which figure and which settings are right depends on the decision |
| T-19 to T-22: AC-1.16 (notice form), US-3, AC-8.8, 9.6 to 9.9, 10.8, 13.8 and the file parts of AC-2.6, 5.9, 9.1, 10.9, 10.11, 13.7, 13.9 | ❌ | Not in the repository. The check of all 129 criteria follows with the end of slice 4 |

## 13.5 What was not run
No unit, integration, front-end or browser test and no CI run belongs to this section: no code changed. T-19 to T-21 and the browser test are written as a draft outside the repository (a patch in the temporary folder of the session, may be deleted at any time). **The draft has never been compiled or run**, so it counts as nothing done.

---

# 14. Slice 4 (T-23a to T-23c, T-19 to T-22): uploads in pieces, load test, files of notices

**Date:** 2026-12-24. Decision of the Manager for T-23: `HANDOFF.md`, 2026-12-24 14:13. It replaces the fallback of section 13.

## 14.1 Task checklist
- [x] T-23a helper `UploadBytes.read`, build rule, start warning: `a3a7042`
- [x] T-19 server: files of notices: `3b0f40f`
- [x] T-20 web: `b8c1112`
- [x] T-21 phone: `a12a29d`
- [x] Correction of T-15, found by the browser test: `968ed1a` (14.4)
- [x] T-22 browser test, screenshots, registry: `cc5c2f7`
- [x] T-23b load test (14.2) and T-23c README, comments, ADR-017 remark: `39c8954`

**Files.** Server, new: `common/web/UploadBytes`, `common/storage/internal/MallocArenaCheck`, `notice/controller/NoticeFileController`, `notice/service/NoticeFiles`, `notice/dto/UploadedNoticeFile`; changed: `FileStorageService` (`countsByKind`), `ExpenseFileController`, `FlatImportController`, `NoticeCommandService`, `NoticeQueryService`, `NoticeViews`, `NoticeAudit`, `NoticeForm`, `NoticeChange`. Shared: `api/notices.ts`, `api/hooks/notices.ts`, `validation/files.ts`, contract. Web, new: `files/StoredFile`, `notices/NoticeFilesList`, `e2e/notices.spec.ts`; changed: `NoticeFormScreen`, `NoticeScreen`, `ExpenseFormScreen`, `ExpenseScreen`. Phone, new: `files/StoredFile`; changed: `NoticeScreen`, `ExpenseScreen`. No migration, no new library.

**Reused:** `FileStorageService`, `FilePolicy`, `useFileUploads` with `confirmSave`, `FileUploadList`, `AuthImage`, `DownloadButton`, `ConfirmDialog`, `TestPhotos`, `FaultyObjectStore`. **New reusable, in the registry:** `UploadBytes.read`, `MallocArenaCheck`, `countsByKind`, `NoticeFiles`, `StoredFile` (web, phone), `DOCUMENT_FILE_LIMITS`, `acceptOf`, e2e `picture` and `PDF`.

## 14.2 Load test (T-23b)
Jar built from the pushed `a3a7042` (T-23a). Same tool, mix, processors and Java settings as 13.1; own containers and ports; limit **1,562 MB**, two pictures at a time, 6 upload threads without a pause, 200 reading threads. Upload address: expenses. `anon` every 5 s; 1 MB = 1,048,576 bytes. No build and no test ran next to the second and third start and the control run.

| Run | `MALLOC_ARENA_MAX` | Under load | Accepted | Highest `anon` | `memory.peak` | `oom_kill` | HTTP 500 | Result |
|---|---|---|---|---|---|---|---|---|
| B, first start | 2 | about 50 min | about 2,300 | 1,344 | 1,374 | 0 | 0 | **Does not count:** the computer went to sleep (battery empty) at 15:28. Repeated, as the Manager's note says |
| B, second start | 2 | 60 min | 3,144 | 1,328 | 1,376 | 0 | 0 | All figures inside the marks, **but not counted as the pass:** Docker had thrown away the server log of the first 37 minutes, so "no `OutOfMemoryError` in the log" (P2) was shown for the last 24 minutes only |
| **B, third start** | 2 | **60 min** (3,609 s) | **3,059** | **1,352** | **1,389** | **0** | **0** | **PASS, all five marks,** complete log |
| Control | not set | about 40 s | 26 | 1,474 | 1,524 | stopped | 0 | Not a mark. **Stopped, out of memory** (exit 137, `OOMKilled` true). So README says the variable **must** be set |

**Medians of `anon` in windows of 10 minutes (MB)**

| Run | 0–10 | 10–20 | 20–30 | 30–40 | 40–50 | 50–60 |
|---|---|---|---|---|---|---|
| B, first start | 1,160 | 1,165 | 1,166 | 1,167 | 1,201 | – |
| B, second start | 1,229 | 1,205 | 1,231 | 1,208 | 1,209 | 1,185 |
| **B, third start** | 1,203 | 1,211 | 1,222 | 1,233 | 1,208 | 1,230 |

**The marks, third start**

| Mark | Required | Measured | |
|---|---|---|---|
| P1 | `oom_kill` 0, not restarted | 0, restarts 0 | ✅ |
| P2 | no HTTP 500, no `OutOfMemoryError` in the log | 0 of about 769,000 answers; 0 lines. The log is complete: 703 answers "busy" (503) counted by the client, 703 in the log | ✅ |
| P3 | highest `anon` at most 1,406 | 1,352 (54 MB below) | ✅ |
| P4 | median 50–60 at most 15 MB above 20–30 | +8.7 | ✅ |
| P5 | 60 minutes and 2,000 pictures | 60 minutes and 3,059 | ✅ |

- **The cause is gone:** Java's direct memory after the third start was **1.6 MB** (after the second 0.1 MB); in 13.2 it was 493 MB. Read after the load with a helper container (JDK, same process space), no change of the product. Highest number of server threads: 234.
- The other answers are intended: 503 when both picture places stay busy for 5 seconds, 422 for the picture with 50 scans and for heavy pictures that meet the limit of 6 seconds on the busy machine.
- **Both corrections are needed.** The control run had the corrected upload code and was still stopped; 13.1 had the variable without the correction and was stopped too. The server can only warn about the missing variable (T-23a). **For the Manager:** whether a strict profile should refuse to start instead.
- P3 has little air: 54 MB. **Not measured:** uploads to the notice address (same helper, same service; the security tester's final run uses both addresses), another heap than 512 MB, more than two pictures at a time, a run of more than 60 minutes.
- Load in total for T-23 so far: about 3.6 hours of the 6 hours allowed.

## 14.3 Test results
**Full runs at the end of the slice.** Local runs used my own copies of the repository, never `backend/target` or `web/.next`.

| Suite | Where | Result |
|---|---|---|
| Backend, every class | CI 51638752772 | 1,052 + 1,587 = **2,639 run, 0 failed, 1 skipped** (the old `PeopleTesterIT` BUG-5 test of F-003) |
| Backend, the same classes | local, 3 parts at the same time, the 8 timing classes alone afterwards | 1,569 + 528 + 538 + 11 = 2,646 run, 0 failed, the same 1 skipped |
| `packages/shared` | local and CI | 60 files, 850 green |
| Web | local and CI | 71 files, 509 green |
| Phone | local and CI | 38 files, 273 green |
| Lint, types, formatting | local and CI | green |
| Browser tests, all | CI 51638752772 | **108 green** |
| `notices.spec.ts`, `expenses.spec.ts`, `expenses-tester.spec.ts` | local, own server, database, storage, mail and ports | 1 + 1 + 2 green |

**There are 2,633 different backend tests in 333 classes; all ran on CI and locally.** The two sums differ because some ran twice: on CI `TestNotificationIT` and `TesterSec4IT` (6 tests; their names begin with "Test", so the unit step takes them too), locally the two classes named `SecuritySliceBIT` (13 tests; the name stood in two parts). Classes and files run were compared with the repository by name: none is missing. CI of the code pushes: 51551803683 (`a3a7042`), 51612175488 (`3b0f40f`), 51615797976 (`cc5c2f7`), **51638752772 (`39c8954`, the last code push)**, all green; 51615391193 (`968ed1a`) was cancelled by the next push.

**Timing of notices on CI** (6,000 readers, 2,000 notices): feed 37 ms, last page 57 ms, search 100 ms, "All notices" 665 ms, first opening 82 ms, read line 563 ms, list of readers 555 ms, publish 531 ms, Inbox items for everybody 4.1 s (limit 60 s), all pushes 15.2 s.

**Failures seen on the way, with their messages**
| Where | Message | Cause |
|---|---|---|
| Phone suite, first full run: `PeopleScreen.test.tsx`, "a name of 100 characters without a space can shrink and wrap …" | "Unable to find an element with text: Subramaniam…" (the class took 50 s) | Passed alone (9 of 9) and in the second full run (273 of 273). Not a screen of this feature and not changed. Probably the busy computer: not proven |
| Backend part 2, first start | "Could not find a valid Docker environment. Please see logs and check configuration" for all 81 classes | Docker did not answer at that moment. The whole part was run again: green |
| `NoticeFilesIT.abandonedUploads`, `.aFileIsTakenAwayInEveryStatus`, first version | "p_pending_before must be at least one hour ago" | The clock of the test stood in the future; the test was wrong, corrected before the commit |
| `notices.spec.ts` | 'Expected pattern: /^Read by 1 of \d+ people …/ Received string: "Read by 0 of 4 people · 0 of 1 flats"' | **A real fault of slice 3**, corrected in `968ed1a` (14.4) |
| `notices.spec.ts` | "Expected substring: "Updated" … element(s) not found" | The test's Marathi title had 125 characters, the limit is 120. The test was wrong |

## 14.4 Deviations and choices (and why)
| Subject | What and why |
|---|---|
| Rule for uploads | The rule is in `GuardRails` with its bad example in `GuardRailBadExamplesTest`, where the other rules of this kind are, not in `ArchitectureRulesTest`. It also covers the servlet `Part`, method references and `write`. `UploadBytesTest` was seen failing with `readAllBytes()`: "Expecting actual: 125829120L to be less than: 2097152L" |
| `FileStorageService.countsByKind` | A small addition to the storage API: the feed shows pictures and PDFs apart (AC-8.1) and one query for a page is needed. `countsOf` now uses it. **For the Manager to confirm** |
| `fileIds` missing in a change | Takes away all files, the same meaning as in `ExpenseChange`. The web app always sends the list |
| Read line showed 0 instead of 1 right after publishing (`968ed1a`) | Fault of slice 3, found by the browser test: the numbers were asked for before the own reading was recorded, and that late answer stayed. `useNotice` now stops that request before it asks again; a new hook test failed before and passes now |
| Storage down in the browser test | The server side is proven in `NoticeFilesIT.whenTheStorageIsDown` with a storage that fails. `notices.spec.ts` replaces the answer in the browser with a 503, because stopping the storage would disturb the other tests of the same run |
| `useDownloadExpenseFile` removed | No screen used it any more after `StoredFile`. Two texts moved from `expenses.form` to `files`, because both forms show them |
| Screenshots | In `screenshots-dev/`, 58 pictures, made by `notices.spec.ts`. File names: `f008-<screen>-<language>-<width>.png` |

## 14.5 Old tests changed by design (none deleted, skipped or loosened)
| Test | Change and reason |
|---|---|
| `NoticeDraftIT` | Expected that no file id at all is accepted (`@Size(max = 0)` until T-19). Now up to 5; one unknown id is 404 instead of a size error; more cases for lists that are too long |
| `NoticePermissionMatrixIT` | Four more endpoints (N11 to N14); the check that a refusal writes nothing now covers `stored_file` too |
| `NoticeVisibilityMatrixIT` | One more door: both files of each notice, for all 16 kinds of person |
| `NoticeLogIT` | Also looks for file name, file content and storage address |
| `NoticeDetailsIT`, `NoticePinExpiryIT` | Only `timeInIndia` moved to `NoticeApiSupport` |
| `NoticeFormScreen.test.tsx`, `NoticeScreen.test.tsx` | "There is no files part yet" became the tests of the files part; bodies now hold `fileIds` |
| `expenses.spec.ts` | `picture` and `PDF` moved to `support.ts`; same steps and checks |

## 14.6 How to run
```
(cd backend && ./mvnw -q -Dtest='UploadBytesTest,MallocArenaCheckTest,GuardRail*Test' -Dit.test='Notice*IT,FileStorageServiceIT,RlsInventoryIT' -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify)
pnpm --filter @hsp/web test && pnpm --filter @hsp/mobile test
(cd web && pnpm exec playwright test e2e/notices.spec.ts)   # own database and addresses: web/README.md, all E2E_* variables
```
Test people of the browser test, made by the test itself: Kiran Desai 9000000801 (Committee member), Neha Rane 9000000802 (Owner), Omar Shaikh 9000000803 (Tenant).

## 14.7 Known limitations and open questions
- **The phone was not tried on a device** (DC-13): pictures, share sheet and PDF viewer are proven with Jest only.
- Hindi and Marathi texts are drafts for the product owner.
- PDFs are not scanned for viruses (Q7, B-065). Q1 to Q6 and Q8 to Q25, B-052 and B-060 are unanswered; the defaults are built.
- B-062 to B-065 are not built, as told. Until B-063 is built, a refused picture does not count towards the 60 uploads an hour; a notice upload has the same gap as an expense upload.

## 14.8 Self-verification: all 129 acceptance criteria
| ID | Status | Evidence |
|---|---|---|
| AC-1.1, 1.2, 1.3, 1.5, 1.6 | ✅ | Section 8: `ImageCleanerTest`, `ImageHeaderTest`, `FileStorageServiceIT` |
| AC-1.4 | ✅ | 14.2: 60 minutes of uploads without a pause at the memory of the README (1,562 MB): all five marks passed, highest 1,352 MB. The burst figures of 5.1 stay |
| AC-1.7 | ✅ | ADR-017, README "File storage", `application.yml`, `ImageCleaner`: the same figure, heap + 1,050 MB with `MALLOC_ARENA_MAX=2` (14.2) |
| AC-1.8 to 1.12 | ✅ | Section 8: `HeavyListRequestIT`, `OneTimeSecurityTesterIT`, `RequestListRulesTest` |
| AC-1.13 to 1.15, 1.17 | ✅ | Section 8: `ExpenseFormScreen.test.tsx`, `useFileUploads.test.ts`, `expenses-tester.spec.ts` |
| AC-1.16 | ✅ | Both forms ask `confirmSave`: section 8 and `NoticeFormScreen.test.tsx` "does nothing without the chosen file"; `notices.spec.ts` |
| AC-1.18 | ✅ | Gate G-1: `05-security-report.md` 2.1, accepted by the Manager in `a69e05a` |
| AC-2.1 | ✅ | `NoticeFormScreen.test.tsx` "opens empty …", now with the files part |
| AC-2.2 to 2.5, 2.7, 2.8 | ✅ | 10.8, 12.8: `NoticeDraftIT`, `NoticeRulesTest`, `NoticeFormScreen.test.tsx` |
| AC-2.6 | ✅ | `NoticeDraftIT.aDraftIsDeleted`, `NoticeFilesIT.aDeletedDraftLosesItsFiles` (also gone from the storage) |
| AC-3.1 | ✅ | `NoticeFilesIT.fiveFilesOfThreeKinds`; `NoticeFormScreen.test.tsx` "uploads at once …", "a change keeps the files …"; `notices.spec.ts` |
| AC-3.2 | ✅ | `NoticeFilesIT.refusedByContent` (HTML, SVG, GIF, HEIC, program, empty, too large, both pictures of B-056), sixth file in `.fiveFilesOfThreeKinds` |
| AC-3.3 | ✅ | `notices.spec.ts`: 3,000 × 2,000 arrives as 2,000 × 1,333; the rules in `FileUpload.test.tsx` |
| AC-3.4 | ✅ | `NoticeFilesIT.noMetadataNoName`; `notices.test.ts` "never sends the name" |
| AC-3.5 | ✅ | `NoticeFilesIT.onlyManagersUpload`, `NoticePermissionMatrixIT` |
| AC-3.6 | ✅ | `NoticeFilesIT.foreignFileIds` (six kinds of wrong id) |
| AC-3.7 | ✅ | `NoticeFilesIT.aFileIsTakenAwayInEveryStatus` (unreadable at once, gone from the storage after the job); `NoticeScreen.test.tsx` |
| AC-3.8 | ✅ | `NoticeFormScreen.test.tsx` "does nothing without the chosen file" (4 cases) |
| AC-3.9 | ✅ | `NoticeFilesIT.whenTheStorageIsDown`; `NoticeScreen.test.tsx` (web, mobile); `notices.spec.ts` with the answer replaced in the browser (14.4) |
| AC-3.10 | ✅ | `NoticeFormScreen.test.tsx` "warns about a PDF"; `notices.spec.ts` |
| AC-3.11 | ✅ | `NoticeFilesIT.abandonedUploads` |
| AC-4.1 to 4.8, 4.10 | ✅ | 10.8, 11.8, 12.8: `NoticePublishIT`, `NoticeConcurrencyIT`, `NoticeNotificationIT`, screen tests |
| AC-4.9 | ✅ | `NoticeTimingIT` (14.3) |
| AC-5.1 to 5.8 | ✅ | 10.8, 12.8: `NoticePinExpiryIT`, `NoticeStateTest`, `NoticeConcurrencyIT`, `NoticeScreen.test.tsx` |
| AC-5.9 | ✅ | `NoticeDetailsIT.theLastDayEndsAtMidnightInIndia`, `NoticeFilesIT.aKeptAddressGivesNothing` (23:58 and 00:01) |
| AC-6.1, 6.2, 6.7 | ✅ | `NoticeChangeWithdrawIT`; files: `NoticeFilesIT.aChangeOfTheFilesIsAContentChange` |
| AC-6.3 to 6.6, 6.8 | ✅ | 10.8, 11.8, 12.8: `NoticeChangeWithdrawIT`, `NoticeConcurrencyIT`, `NoticeNotificationIT.openFromTheInbox` |
| AC-7.1 to 7.5 | ✅ | 10.8, 11.8, 12.8; the number of files: `NoticeFilesIT.fiveFilesOfThreeKinds`; files of a withdrawn notice: `.aKeptAddressGivesNothing`, `NoticeScreen.test.tsx` |
| AC-7.6, 8.9 | ✅ | `NoticeTimingIT` (14.3) |
| AC-8.1 to 8.7 | ✅ | 10.8, 12.8: `NoticeFeedIT`, screen tests; the counts of pictures and PDFs: `NoticeFilesIT.fiveFilesOfThreeKinds` |
| AC-8.8 | ✅ | `notices.spec.ts`: S-50 to S-54 at 390 and 1280 px in en, hi, mr with a long Marathi title; pictures in `screenshots-dev/` |
| AC-9.1 | ✅ | `NoticeScreen.test.tsx` (web, mobile), `notices.spec.ts` |
| AC-9.2 to 9.5 | ✅ | 10.8, 11.8, 12.8; `notices.spec.ts` (text as typed, no element in it) |
| AC-9.6 | ✅ | `NoticeScreen.test.tsx` (web, mobile): the PDF line, no address, frame or link of a file; `notices.spec.ts` |
| AC-9.7 | ⚠️ | Jest only: enlarge, share sheet, storage down. Not tried on a device: DC-13 stays open |
| AC-9.8 | ✅ | `NoticeFilesIT.downloadHeaders`; `notices.spec.ts` (only the web app and the API are asked) |
| AC-9.9 | ✅ | `NoticeFilesIT.whenTheStorageIsDown` (text and receipt), screen tests |
| AC-9.10 | ✅ | 12.8 |
| AC-10.1 to 10.7, 10.10, 10.11 | ✅ | `NoticeVisibilityMatrixIT`: 16 kinds of person × 4 states, now with both files; `NoticeIsolationIT`, `NoticeReadersIT` |
| AC-10.8 | ✅ | `NoticeFilesIT.aFileOnlyThroughItsOwnNotice` (bill through a notice and the reverse, other notice, other society, own waiting upload) |
| AC-10.9 | ✅ | `NoticeFilesIT.aKeptAddressGivesNothing` (expired, withdrawn, moved out), `.aFileIsTakenAwayInEveryStatus`; `notices.spec.ts` |
| AC-11.1 to 11.8 | ✅ | 10.8, 11.8, 12.8: `NoticeReadReceiptIT`, `NoticeConcurrencyIT`, `NoticeReadsScreen.test.tsx` |
| AC-11.9 | ✅ | `NoticeTimingIT` (14.3) |
| AC-11.10 | ✅ | `NoticeLogIT`; no export exists |
| AC-12.1 to 12.9 | ✅ | 11.8, 12.8: `NoticeNotificationIT`, `SourceGateIT`, `TemplateCatalogueTest`, label tests |
| AC-12.10 | ✅ | `NoticeTimingIT` (14.3) |
| AC-13.1 | ✅ | `RlsInventoryIT`, `NoticeSchemaIT` |
| AC-13.2 | ✅ | `NoticePermissionMatrixIT`: six roles, all 17 endpoints |
| AC-13.3 | ✅ | The audit asserts of each action; files: `NoticeFilesIT` (added, removed, file removed, without a name) |
| AC-13.4 | ✅ | `NoticeLogIT`, now with file name, content and storage address |
| AC-13.5, 13.6 | ✅ | `NoticeDraftIT.aListOfFilesIsRefusedByItsSizeAlone`, `.aBodyThatIsTooLargeIsNotRead`, `RequestListRulesTest` |
| AC-13.7 | ✅ | Key and placeholder tests in three languages; `notices.spec.ts` finds no raw key. Hindi and Marathi are drafts |
| AC-13.8 | ✅ | `notices.spec.ts`: the policy of `/notices` equals the one of `/expenses`; `proxy.ts` and `next.config.ts` unchanged |
| AC-13.9 | ✅ | 14.3, 14.5 |

**128 of 129 done, 1 partial (AC-9.7: the phone was not tried on a device), 0 not done.** "10.8", "11.8" and "12.8" are the self-verification tables of the earlier slices, where each criterion has its own row; section 8 is the one of slice 0. Checked by a script: the table names each of the 129 criteria once, and every test it names is in the repository.

## 14.9 Self-check list
| # | Check | Result |
|---|---|---|
| 1 | Every viewer | ✅ `NoticeVisibilityMatrixIT`: 16 kinds of person × Draft, Published, Expired, Withdrawn, through feed, search, details, both files; former resident and other society too. Push and Inbox hold the title only (`NoticeNotificationIT`); no PDF export or e-mail with content exists |
| 2 | Trap list of the design | ✅ The tests of 14.8; the ones of this slice: old address, bill through a notice, file of another notice, failed upload on "Save", file of a deleted draft |
| 3 | Deviations against the permissions | ✅ 14.4: none widens who sees or does something |
| 4 | Inputs | ✅ HTML, SVG, GIF, HEIC, program, empty and too large files with a false type; 6 files; foreign, repeated and unknown ids; hostile title and text (`NoticeRulesTest`). No amounts in this feature |
| 5 | Screens | ✅ S-50 to S-54 at 390 and 1280 px in en, hi, mr (`screenshots-dev/`). Looked at by me: the nine narrow pictures in Hindi and Marathi and one wide in English; all others only passed the automatic check for sideways scrolling and raw text keys |
| 6 | Nothing weakened | ✅ 14.5 |
| 7 | Clean push | ✅ `pnpm format:check` and `pnpm lint` green; CI 51638752772 green on the last code push (`39c8954`). After it only documents changed |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: all 23 tasks built, load test passed, CI 51638752772 green on the last code push, plan status "Dev done" |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks the tester. Open, defaults are built: Q7 (PDFs without a virus scan), Q1 to Q6 and Q8 to Q25, B-052, B-060, the Hindi and Marathi texts |

**Copy-paste prompt:**
> Use the **tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 10 and 12) → `03-dev-notes.md` (section 14, then 10 to 12) → the latest note in `HANDOFF.md` (developer → tester, 2026-12-24 23:58).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 14 of `03-dev-notes.md` exists, the plan status of F-008 is "Dev done" and the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: test all 129 acceptance criteria on server, web and phone → deliver `04-test-report.md`, committed and pushed on the feature branch.
> 5. Focus on: US-3, AC-1.16, 9.1 to 9.9, 10.1 to 10.11, 11.1. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT`, `TestPhotos`, `FaultyObjectStore`, `web/e2e/support.ts`. Watch out: use your own containers and ports, never 8080, 3000, 5432, 9000, 1025, 8025; set all `E2E_*` variables; the phone cannot be tried on a device (DC-13); do not test B-062 to B-065 as defects.
> 6. Finish with `plan-check`, `handoff` (tester → security-tester) and your own ▶ START NEXT AGENT block.
