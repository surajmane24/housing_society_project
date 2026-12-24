# F-008 Notices & news: Developer notes
**Author:** developer · **Date:** 2026-12-24 · **Round:** 1 · **Covers:** slice 0 (US-1: T-1 to T-4), sections 1 to 8, and slice 1 (T-5 to T-9: notices on the server), section 10. No notice file code, no message and no screen exists yet.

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

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice 2, T-10 to T-13) |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 (T-5 to T-9) is built, tested and pushed; CI 51510114295 green |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks slice 2. Q1 to Q25 have their defaults applied for your review; the 9 new error texts in Hindi and Marathi are drafts for you to read. Before slice 4: the Manager accepts gate G-1 and plans SEC-G1-1 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 2 only: T-10 to T-13** (messages and read receipts on the server).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-11, US-12, AC-10.11, AC-13.x) → `02-design.md` (2.2, 5.3, 8, slice 2 in section 9, traps 13 to 16, 10.3, 10.4) → `03-dev-notes.md` section 10 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → developer, slice 1 to slice 2).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: section 10 of `03-dev-notes.md` exists and the plan status of F-008 is "In development". If any is false, stop and report BLOCKED.
> 4. Your task: build T-10 to T-13, one commit per task with its named tests green, pushed on the feature branch; extend `03-dev-notes.md`, the registry and the plan row.
> 5. Focus on: `NotificationSourceGate` and `markRead` in F-010 without changing any existing notification test; the request in the publish transaction, once per notice; the audience through `NoticeReaders.among` minus the publisher; receipts for managers only; the matrix of 10.3 and the timing of N-1. Reuse: `NoticeVisibility.maySee`, `NoticeReaders`, `NoticeReadService`, `NoticeApiSupport`, `ExpenseNotificationTypes` as the example. Watch out: no `.flat(...)` or `.priority(...)` on the request, the Category is not relation-bound, both claim queries of `NotificationStore` need the new columns, no notice file code before T-19, no role named in `com.hsp.notice` (guard rail).
> 6. Finish with `plan-check`, `handoff` (developer → developer for slice 3, T-14 to T-18) and your own ▶ START NEXT AGENT block.
