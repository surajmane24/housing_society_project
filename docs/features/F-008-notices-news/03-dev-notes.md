# F-008 Notices & news: Developer notes
**Author:** developer · **Date:** 2026-12-24 · **Round:** 1 · **Covers:** slice 0 only (US-1: T-1 to T-4). No notice code and no notice file code exists yet.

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

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 0 (T-1 to T-4) is built, tested and pushed, `03-dev-notes.md` exists, CI 51469561731 green. This run is **gate G-1 only** (AC-1.18) |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q25 have their defaults applied for your review |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **gate G-1 only: the re-check of slice 0 (AC-1.18)**.
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` (sections 5 to 7) → `02-design.md` (7.5 "G-1", 5.1, 5.2) → `01-requirements.md` (US-1) → `docs/decisions/ADR-017-file-storage.md` (amendment A) → F-007 and F-006 `05-security-report.md` (section 2.1 of each) → the latest note in `HANDOFF.md` (developer → security-tester, 2026-12-24 05:57).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` exists and the plan note of F-008 says "slice 0 built, waiting for the security re-check G-1". If any is false, stop and report BLOCKED.
> 4. Your task: re-check B-056, B-051 and B-058 on a running server → deliver `05-security-report.md`, section "G-1", with PASS or FAIL, committed and pushed on the feature branch.
> 5. Focus on: the five points of G-1. Reuse: `TestPhotos`, `HeavyListRequestIT`, `web/e2e/expenses-tester.spec.ts`. Watch out: the container gets heap + 900 MB (README), with the heap filled first; a third picture normally waits and gets 201, 503 only after 5 seconds; 50 scans end by the time limit after about 6.2 seconds; look for files where `ImageHeader` and the JDK decoder disagree; use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`), nor `backend/target` or `web/.next`.
> 6. PASS → next is the developer with slice 1. FAIL → back to the developer with the finding IDs, then G-1 again. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
