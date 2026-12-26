# F-009 Complaints / helpdesk: Test report
**Author:** tester · **Date:** 2026-12-26 · **Build/commit:** product code `bbfdb03` (`6fd3720` changes documents only), tests `800ed85` · **Round:** 1

## Verdict: PASS WITH MINOR ISSUES
**175 criteria: 172 pass, 2 partly (AC-3.5, 3.6: no real phone), 0 fail, 1 not tested here by plan (AC-1.20, the security tester).** Defects: 0 Critical, 0 Major, 1 Minor (BUG-1). Nothing blocks (ADR-008).

- **Nothing was tried on a real phone or an emulator** (DC-14, B-007). Every phone result is a test with stand-ins.
- **Q1 to Q32 are defaults; the product owner has approved none.** The Hindi and Marathi texts are drafts (Q22): I checked that they are there and fit, not that they are good language.
- The 120-minute load run was not repeated. I worked its marks out again from the raw files and get the same figures (4.3). The run of 25/26 December stays "not passed".

## 1. AC coverage
**How to read it.** "TC-…-1" are the named existing tests. I ran all of them in this round and checked by script that every named class and method exists. I read the production code of the two views, the visibility rule, the steps, the clock, the removals, the photos and the messages; of the existing tests I read those of the visibility table, the message content, the held pushes and the reminders. For the others I rely on the names and the green result. "TC-…-2" (**Tester**) is my own work: S-1 to S-8 are scenes on my own running server (section 1.2), the named tests are those of section 3. "Dev notes" is `03-dev-notes.md`.

**No defects, as agreed** (design 0.8, handoff of 07:08): 400 or 403 in AC-10.10; "no answer yet" once per complaint (AC-13.8); past the target only after the moment; phone without "Reopen" and without a change of "Work given to" (Q32; AC-7.3 and 8.4 tested on the web); the menu name (Q31); a file above 5 MB is no counted try.

| AC | Test cases | Type (unit/API/E2E/manual) | Result | Evidence |
|---|---|---|---|---|
| AC-1.1 | TC-AC-1.1-1, -2 | API, manual | ✅ | `UploadTriesIT.the61stTryAfter60RefusedPicturesNeverReachesTheDecoder`, `everyTryCountsOnceWhateverBecomesOfIt`, `ComplaintPhotoUploadIT.the61stTryInAnHour`. File above 5 MB: tried on a running server (dev notes section 78): 413, no try written. **Tester:** S-6 (60 refused tries, the 61st 429 in 0.04 s) |
| AC-1.2 | TC-AC-1.2-1 | API | ✅ | `UploadTriesIT.allPurposesShareOneCount`, `theLimitOf20UnattachedFilesStaysAndSuchATryCounts` |
| AC-1.3 | TC-AC-1.3-1 | API | ✅ | `UploadTriesParallelIT` |
| AC-1.4 | TC-AC-1.4-1, -2 | API, manual | ✅ | dev notes section 6 (a), running server, expenses and notices. At the complaint address the scene was not repeated on a server; same service, `ComplaintPhotoUploadIT.tenAtTheSameMoment`; the security tester repeats it at every address. **Tester:** S-6: at the complaint address, 30 uploads of one person, ten at a time (10 stored, 20 answered 503), while 13 of 13 of the second person were stored |
| AC-1.5 | TC-AC-1.5-1 | manual | ✅ | file tests of F-007 and F-008 green; changed tests in dev notes section 4 |
| AC-1.6 | TC-AC-1.6-1, -2 | API, manual | ✅ | `PageLimitWalkIT.aPageBehindTheLimitIsA400AtPageInEveryList`; dev notes section 6 (b). **Tester:** S-7 (400) |
| AC-1.7 | TC-AC-1.7-1 | API | ✅ | `PageLimitWalkIT.theDescriptionShowsEveryList` |
| AC-1.8 | TC-AC-1.8-1 | API | ✅ | `PageLimitWalkIT.aPageAtTheLimitIsEmpty`, `NoticeTesterIT.aPageNumberBehindEveryListIsRefused` |
| AC-1.9 | TC-AC-1.9-1 | unit, manual | ✅ | `MallocArenaCheckTest`; dev notes section 6 (c). A complete strict start could not be shown (no login code sender for real phones exists yet) |
| AC-1.10 | TC-AC-1.10-1 | unit, manual | ✅ | `MallocArenaCheckTest`; dev notes section 6 (c); README "File storage", ADR-017 amendment D |
| AC-1.11 | TC-AC-1.11-1 | unit, manual | ✅ | `MallocArenaCheckTest`; dev notes section 6 (c); README "File storage", ADR-017 amendment D |
| AC-1.12 | TC-AC-1.12-1 | web/phone unit | ✅ | `useFileUploads.test.ts` |
| AC-1.13 | TC-AC-1.13-1 | E2E | ✅ | the hook, its tests, one browser step each in `expenses.spec.ts` and `notices.spec.ts` |
| AC-1.14 | TC-AC-1.14-1 | E2E | ✅ | the hook, its tests, one browser step each in `expenses.spec.ts` and `notices.spec.ts` |
| AC-1.15 | TC-AC-1.15-1 | manual | ✅ | README "Release notes", F-007 and F-008 |
| AC-1.16 | TC-AC-1.16-1 | manual | ✅ | `tools/load-test/README.md`; CI compiles the tool |
| AC-1.17 | TC-AC-1.17-1 | manual | ✅ | dev notes section 1 and 5: T-1 to T-6 green before the first commit of slice 3 |
| AC-1.18 | TC-AC-1.18-1 | unit | ✅ | upload rule in `ArchitectureRulesTest`, unchanged and green with the complaint address |
| AC-1.19 | TC-AC-1.19-1 | manual | ✅ | dev notes section 4, 14, 23, 32, 41, 50, 59; slice 7 changed no test |
| AC-1.20 | TC-AC-1.20-1 | unit | ➖ not tested here: work of the security tester | the security tester checks AC-1.1 to 1.4, 1.6 and 1.9 on a running server and writes `05-security-report.md` |
| AC-2.1 | TC-AC-2.1-1 | web/phone unit | ✅ | `ComplaintFormScreen.test.tsx` (web, phone) |
| AC-2.2 | TC-AC-2.2-1, -2 | API, manual | ✅ | `ComplaintRaiseIT.aValidComplaint`, `numbersRiseInEachSociety`, `ComplaintNotificationIT.raisedGoesToEveryHandler`. **Tester:** S-2 |
| AC-2.3 | TC-AC-2.3-1, -2 | unit, API, manual | ✅ | `ComplaintRaiseIT.aFlatThatIsNotMine`, `ComplaintRulesTest.aFlatAndACommonAreaExcludeEachOther`; form tests. **Tester:** S-2 (flat of somebody else 400) |
| AC-2.4 | TC-AC-2.4-1, -2 | unit, API, web/phone unit, manual | ✅ | `ComplaintRulesTest`, `ComplaintRaiseIT.everyFieldErrorAtOnceAndNothingSaved`, `complaints.schema.test.ts`. **Tester:** S-2 (10 wrong forms) |
| AC-2.5 | TC-AC-2.5-1, -2 | API, web/phone unit, E2E, manual | ✅ | `ComplaintRaiseIT.textsAreStoredAsTyped`, `complaints.spec.ts`, `noHtmlInComplaints.test.ts`. **Tester:** S-2 (Hindi, emoji, HTML as text) |
| AC-2.6 | TC-AC-2.6-1, -2 | API, manual | ✅ | `ComplaintRaiseIT.theSameFormTwice`, `ComplaintRaiseParallelIT.oneFormTenTimesIsOneComplaint`. **Tester:** S-2; `ComplaintTesterIT.theSameFormAgainDoesNotBringARemovedTextBack` |
| AC-2.7 | TC-AC-2.7-1 | API | ✅ | `ComplaintRaiseIT.aFlatThatIsNotMine` |
| AC-2.8 | TC-AC-2.8-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintRaiseIT.withoutAFlatNothing`, `MyComplaintsScreen.test.tsx`. **Tester:** S-2 (403 `COMPLAINTS_NOT_LINKED`) |
| AC-2.9 | TC-AC-2.9-1 | unit | ✅ | `ComplaintApiShapeTest` (no such address) |
| AC-2.10 | TC-AC-2.10-1 | API | ✅ | `ComplaintTimingIT`, `ComplaintNotificationTimingIT` |
| AC-3.1 | TC-AC-3.1-1, -2 | API, manual | ✅ | `ComplaintPhotoAttachIT.threePhotosInTheOrderOfTheForm`, `wrongLists`; form tests. **Tester:** S-5 |
| AC-3.2 | TC-AC-3.2-1, -2 | API, manual | ✅ | `ComplaintPhotoUploadIT.refusedByContent`; form tests. **Tester:** S-5 (GIF, SVG, HTML, HEIC, WebP, empty, cut off, above 5 MB; also named `photo.jpg`) |
| AC-3.3 | TC-AC-3.3-1, -2 | API, manual | ✅ | `ComplaintPhotoUploadIT.refusedByContent`; form tests. **Tester:** S-5; the web form shows the text of the AC (screenshots of my run), the phone uses the same text; see O-3 |
| AC-3.4 | TC-AC-3.4-1 | web/phone unit, E2E | ✅ | `complaints.spec.ts` (3000 × 2000 becomes 2000 × 1333), `ComplaintFormScreen.test.tsx` |
| AC-3.5 | TC-AC-3.5-1 | web/phone unit | ⚠️ partly: no real phone | `pickPhoto.test.ts`, `ComplaintFormScreen.test.tsx` with stand-ins; the real permission windows are DC-14 |
| AC-3.6 | TC-AC-3.6-1 | web/phone unit | ⚠️ partly: no real phone | `shrinkPhoto.test.ts`, `usePhotoUploads.test.ts`, `files.multipart.test.ts` with stand-ins; real photos of 12 and 50 megapixels and HEIC were never tried, DC-14 |
| AC-3.7 | TC-AC-3.7-1 | web/phone unit | ✅ (phone parts with stand-ins) | `photoCache.test.ts`, `usePhotoUploads.test.ts`, `noOtherStorage.test.ts` |
| AC-3.8 | TC-AC-3.8-1, -2 | API, manual | ✅ | `ComplaintPhotoDownloadIT.noLocationNoCameraNoNameAndUpright`. **Tester:** S-5 (JPEG with GPS and camera name; script behind the picture is gone) |
| AC-3.9 | TC-AC-3.9-1 | web/phone unit, E2E | ✅ | `ComplaintFormScreen.test.tsx` (web, phone), `usePhotoUploads.test.ts`, `complaints.spec.ts` |
| AC-3.10 | TC-AC-3.10-1, -2 | API, manual | ✅ | `ComplaintPhotoAttachIT.everyWrongIdIsNotFound`, `onePhotoForTwoComplaints`, `ComplaintEntryPhotoIT.wrongIds`. **Tester:** S-5 (upload of somebody else 404) |
| AC-3.11 | TC-AC-3.11-1 | API | ✅ | `ComplaintPhotoStorageDownIT`; form tests |
| AC-3.12 | TC-AC-3.12-1 | API | ✅ | `ComplaintPendingPhotosIT` |
| AC-3.13 | TC-AC-3.13-1, -2 | API, manual | ✅ | `ComplaintPhotoUploadIT.whoMayUpload`, `ComplaintPermissionMatrixIT`. **Tester:** S-5; `ComplaintTesterIT.aPhotoThatWaitsAfterMovingOut` |
| AC-3.14 | TC-AC-3.14-1, -2 | API, manual | ✅ | `ComplaintPhotoDownloadIT.headersAndTheMadeName`. **Tester:** S-5 (headers, `complaint-C-11-1.jpg`) |
| AC-3.15 | TC-AC-3.15-1 | manual | ✅ | ADR-017 amendment E (design); option names in dev notes section 57, `maxWidth` and `maxHeight` among them |
| AC-4.1 | TC-AC-4.1-1 | API, web/phone unit | ✅ | `ComplaintReadIT.theTwoLists`, `MyComplaintsScreen.test.tsx` |
| AC-4.2 | TC-AC-4.2-1, -2 | API, manual | ✅ | `ComplaintListIT.myComplaintsShowNotClosedFirst`, `searchInMyComplaints`. **Tester:** S-2 |
| AC-4.3 | TC-AC-4.3-1 | API, web/phone unit | ✅ | `ComplaintReadIT.resolvedClosedAndRated`, `ComplaintScreen.resident.test.tsx` (web, phone) |
| AC-4.4 | TC-AC-4.4-1, -2 | unit, API, E2E, manual | ✅ | `ComplaintReadIT.theRaiserGetsNothingInternal`, `ComplaintHiddenStepsIT`, `ResidentViewShapeTest`. **Tester:** S-1; `ComplaintTesterIT.hisOwnInternalNoteIsNotInHisViewAsRaiser`; `complaints-tester.spec.ts` |
| AC-4.5 | TC-AC-4.5-1 | web/phone unit | ✅ | `MyComplaintsScreen.test.tsx` (web, phone) |
| AC-4.6 | TC-AC-4.6-1 | API | ✅ | `ComplaintReadIT.theTwoLists` |
| AC-4.7 | TC-AC-4.7-1, -2 | E2E | ✅ | `complaints.screens.spec.ts`. **Tester:** screenshots of my run looked at: en, hi, mr at 390 and 1280 px |
| AC-4.8 | TC-AC-4.8-1 | API, web/phone unit, E2E | ✅ (a real push was not tried) | `ComplaintOpenIT.openingItMarksHisItemsRead`, `complaints.spec.ts`, `pushTarget.test.ts`; a real push is DC-10 and DC-14 |
| AC-4.9 | TC-AC-4.9-1 | API | ✅ | `ComplaintTimingIT` |
| AC-5.1 | TC-AC-5.1-1, -2 | unit, API, manual | ✅ | `ComplaintVisibilityTest.whoSeesWhat`, `ComplaintVisibilityIT.theRaiserAndTheHandlers`, `nobodyElse`. **Tester:** S-3 |
| AC-5.2 | TC-AC-5.2-1, -2 | API, manual | ✅ | `ComplaintVisibilityIT.withoutALoginNothing`, `ComplaintPermissionMatrixIT`. **Tester:** S-3 |
| AC-5.3 | TC-AC-5.3-1, -2 | API, manual | ✅ | `ComplaintVisibilityIT.theOwnerDoesNotSeeWhatHisTenantOrFamilyRaised`, `ComplaintVisibilityTableIT`. **Tester:** S-3; `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus` |
| AC-5.4 | TC-AC-5.4-1, -2 | unit, API, manual | ✅ | `ComplaintVisibilityTest.whoSeesWhat`, `ComplaintVisibilityIT.theRaiserAndTheHandlers`, `nobodyElse`. **Tester:** S-3 |
| AC-5.5 | TC-AC-5.5-1, -2 | API | ✅ | `ComplaintVisibilityIT.theRaiserMovesOutAndIn`, `theRaiserLeavesTheSociety`, `aDeactivatedPersonSeesNothing`. **Tester:** `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus`, `aTenantWhoBuysTheFlatKeepsHisComplaint` |
| AC-5.6 | TC-AC-5.6-1, -2 | API | ✅ | `ComplaintVisibilityIT.theRaiserMovesOutAndIn`, `theRaiserLeavesTheSociety`, `aDeactivatedPersonSeesNothing`. **Tester:** `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus`, `aTenantWhoBuysTheFlatKeepsHisComplaint` |
| AC-5.7 | TC-AC-5.7-1 | API | ✅ | `ComplaintVisibilityIT.theRaiserMovesOutAndIn`, `theRaiserLeavesTheSociety`, `aDeactivatedPersonSeesNothing` |
| AC-5.8 | TC-AC-5.8-1, -2 | unit, API, manual | ✅ | `ComplaintVisibilityTest.whoSeesWhat`, `ComplaintPermissionMatrixIT`. **Tester:** S-3 (Treasurer 403 at 7 addresses) |
| AC-5.9 | TC-AC-5.9-1, -2 | API, E2E, manual | ✅ | `ComplaintVisibilityIT.aRoleIsGivenAndTaken`, `ComplaintReadIT.aHandlerWithAComplaintOfHisOwn`. **Tester:** S-1; `complaints-tester.spec.ts` (role taken while the page is open) |
| AC-5.10 | TC-AC-5.10-1 | API | ✅ | `ComplaintIsolationIT`, `RlsInventoryIT` |
| AC-5.11 | TC-AC-5.11-1, -2 | API, manual | ✅ | `ComplaintPhotoCrossIT`, `ComplaintEntryPhotoIT.thePhotoOfANoteDoesNotExistForTheRaiser`. **Tester:** S-5 |
| AC-5.12 | TC-AC-5.12-1 | API | ✅ | `ComplaintPhotoRemovalIT.afterTheAccessEnded`, `ComplaintVisibilityIT` |
| AC-5.13 | TC-AC-5.13-1 | unit | ✅ | build rules in `GuardRailRulesTest` |
| AC-5.14 | TC-AC-5.14-1 | API | ✅ | `ComplaintVisibilityTableIT` |
| AC-6.1 | TC-AC-6.1-1 | API, web/phone unit | ✅ | `ComplaintReadIT.theTwoLists`, `AllComplaintsScreen.test.tsx` (web, phone) |
| AC-6.2 | TC-AC-6.2-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintListIT`, `AllComplaintsScreen.test.tsx`. **Tester:** S-7; `ComplaintTesterIT.theTargetsAroundMidnightAndNewYear` (days in India) |
| AC-6.3 | TC-AC-6.3-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintListIT`, `AllComplaintsScreen.test.tsx`. **Tester:** S-7 |
| AC-6.4 | TC-AC-6.4-1 | API | ✅ | `ComplaintFiguresIT.theNumbersAreWhatTheListShows` |
| AC-6.5 | TC-AC-6.5-1 | unit, API, web/phone unit | ✅ | `ComplaintReadIT`, `ComplaintApiShapeTest`, `ComplaintScreen.handler.test.tsx` |
| AC-6.6 | TC-AC-6.6-1 | unit, API, web/phone unit | ✅ | `ComplaintReadIT`, `ComplaintApiShapeTest`, `ComplaintScreen.handler.test.tsx` |
| AC-6.7 | TC-AC-6.7-1 | web/phone unit | ✅ | `AllComplaintsScreen.test.tsx` (web, phone) |
| AC-6.8 | TC-AC-6.8-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintPermissionMatrixIT`, `ComplaintReadIT.theHandlerAddressesAreForHandlers`, `menu.test.ts`. **Tester:** S-3 |
| AC-6.9 | TC-AC-6.9-1 | API | ✅ | `ComplaintTimingIT` |
| AC-6.10 | TC-AC-6.10-1 | web/phone unit | ✅ | `AllComplaintsScreen.test.tsx`; no such address in the API description |
| AC-7.1 | TC-AC-7.1-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintAssignIT`, `ComplaintNotificationIT.assignedGoesToTheNewAssignee`, `AssignDialog.test.tsx`. **Tester:** S-4 |
| AC-7.2 | TC-AC-7.2-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintAssignIT`, `ComplaintNotificationIT.assignedGoesToTheNewAssignee`, `AssignDialog.test.tsx`. **Tester:** S-4 (Treasurer refused) |
| AC-7.3 | TC-AC-7.3-1, -2 | unit, API, web/phone unit, manual | ✅ | `ComplaintAssignIT`, `ResidentViewShapeTest`, `ComplaintScreen.handler.test.tsx`. **Tester:** S-4 (not in the answer to the raiser) |
| AC-7.4 | TC-AC-7.4-1 | API, web/phone unit | ✅ | `ComplaintAssignIT`, `ComplaintNotificationIT.assignedGoesToTheNewAssignee`, `AssignDialog.test.tsx` |
| AC-7.5 | TC-AC-7.5-1 | API | ✅ | `ComplaintAssignIT.anAssigneeWhoLostTheRole`, `ComplaintListIT.assignedTo`, `ComplaintNotificationIT` |
| AC-7.6 | TC-AC-7.6-1 | API | ✅ | `ComplaintStepsRaceIT.ofTwoHandlersOneWins` |
| AC-8.1 | TC-AC-8.1-1, -2 | unit, API, web/phone unit, manual | ✅ | `ComplaintStepsIT`, `ComplaintRulesTest`, `ComplaintNotificationIT`, `ComplaintScreen.handler.test.tsx`. **Tester:** S-4 |
| AC-8.2 | TC-AC-8.2-1, -2 | unit, API, web/phone unit, manual | ✅ | `ComplaintStepsIT`, `ComplaintRulesTest`, `ComplaintNotificationIT`, `ComplaintScreen.handler.test.tsx`. **Tester:** S-4 |
| AC-8.3 | TC-AC-8.3-1 | unit, API, web/phone unit | ✅ | `ComplaintStepsIT`, `ComplaintRulesTest`, `ComplaintNotificationIT`, `ComplaintScreen.handler.test.tsx` |
| AC-8.4 | TC-AC-8.4-1 | API, web/phone unit | ✅ | `ComplaintStepsIT`, `ComplaintScreen.handler.test.tsx` |
| AC-8.5 | TC-AC-8.5-1 | API | ✅ | `ComplaintHiddenStepsIT.aCategoryChangeShowsTheCategoryOnly`, `ComplaintTargetsIT` |
| AC-8.6 | TC-AC-8.6-1 | unit, API | ✅ | `ComplaintStatusPolicyTest`, `ComplaintStepsIT.whatIsNotPossible`, `ComplaintRaiserStepsIT.whatIsNotPossible` |
| AC-8.7 | TC-AC-8.7-1, -2 | API, E2E, manual | ✅ | `ComplaintStepsIT.anOldPage`, `ComplaintRaiserStepsIT.atTheSameMomentAsAHandler`. **Tester:** S-4 (409); `complaints-tester.spec.ts` |
| AC-8.8 | TC-AC-8.8-1 | API | ✅ | `ComplaintStepsRaceIT.aHandlerWhoLosesHisRightWhileHeWaits`, `ComplaintStepsIT.whoIsNoHandler` |
| AC-8.9 | TC-AC-8.9-1 | API | ✅ | `ComplaintStepsIT.theSameRequestTwice`, `ComplaintStepsRaceIT.oneRequestTenTimesIsOneStep` |
| AC-9.1 | TC-AC-9.1-1 | web/phone unit | ✅ | `ComplaintScreen.resident.test.tsx` (web, phone) |
| AC-9.2 | TC-AC-9.2-1, -2 | API, manual | ✅ | `ComplaintRaiserStepsIT.yesItIsSolved`, `noItIsNotSolved`, `withdraw`, `ComplaintNotificationIT.whatTheRaiserDoesGoesToTheAssigneeOrToEverybody`. **Tester:** S-4 |
| AC-9.3 | TC-AC-9.3-1, -2 | API, E2E, manual | ✅ | `ComplaintRaiserStepsIT.yesItIsSolved`, `noItIsNotSolved`, `withdraw`, `ComplaintNotificationIT.whatTheRaiserDoesGoesToTheAssigneeOrToEverybody`. **Tester:** S-4; `complaints-tester.spec.ts` |
| AC-9.4 | TC-AC-9.4-1 | API, manual | ✅ | `ComplaintRaiserStepsIT.yesItIsSolved`, `noItIsNotSolved`, `withdraw`, `ComplaintNotificationIT.whatTheRaiserDoesGoesToTheAssigneeOrToEverybody` |
| AC-9.5 | TC-AC-9.5-1, -2 | API, manual | ✅ | `ComplaintAutoCloseIT.oneMinuteBeforeAndAfterTheEnd`, `theRaiserIsGone`, `eachRoundHasItsOwnWeek`; "within 1 hour" by the run every 5 minutes. **Tester:** S-8 |
| AC-9.6 | TC-AC-9.6-1 | API | ✅ | `ComplaintAutoCloseIT.oneMinuteBeforeAndAfterTheEnd`, `theRaiserIsGone`, `eachRoundHasItsOwnWeek`; "within 1 hour" by the run every 5 minutes |
| AC-9.7 | TC-AC-9.7-1, -2 | unit, API, manual | ✅ | `ComplaintStatusPolicyTest`, `ComplaintRaiserStepsIT.whatIsNotPossible`. **Tester:** S-4 |
| AC-9.8 | TC-AC-9.8-1, -2 | API | ✅ | `ComplaintRaiserStepsIT.onlyTheRaiser`, `aHandlerWhoIsTheRaiser`. **Tester:** `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus` |
| AC-9.9 | TC-AC-9.9-1 | API | ✅ | `ComplaintAutoCloseIT.whoHoldsTheRowWins`, `atTheSameMoment` |
| AC-9.10 | TC-AC-9.10-1 | API | ✅ | `ComplaintClockTwoRunnersIT`, `ComplaintClockIsolationIT` |
| AC-10.1 | TC-AC-10.1-1, -2 | API, E2E, manual | ✅ | `ComplaintEntryIT`, both `ComplaintScreen` tests, `complaints.spec.ts`. **Tester:** S-4 |
| AC-10.2 | TC-AC-10.2-1 | API | ✅ | `ComplaintEntryPhotoIT.twoPhotosForACommentAndForANote`, `theSixteenthPhoto` |
| AC-10.3 | TC-AC-10.3-1, -2 | API, manual | ✅ | `ComplaintEntryIT.notes`, `ComplaintHiddenStepsIT.aNoteIsNotNoticed`. **Tester:** S-1, S-4 |
| AC-10.4 | TC-AC-10.4-1 | web/phone unit | ✅ | `HandlerEntryBox.test.tsx`, `ComplaintScreen.handler.test.tsx` (phone) |
| AC-10.5 | TC-AC-10.5-1 | unit | ✅ | `ComplaintApiShapeTest` (no such address) |
| AC-10.6 | TC-AC-10.6-1 | API, E2E | ✅ | `ComplaintEntryIT`, both `ComplaintScreen` tests, `complaints.spec.ts` |
| AC-10.7 | TC-AC-10.7-1 | API, E2E | ✅ | `ComplaintEntryIT`, both `ComplaintScreen` tests, `complaints.spec.ts` |
| AC-10.8 | TC-AC-10.8-1 | API | ✅ | `ComplaintEntryIT.twentyInAnHour`, `aHundredOnOneComplaint`, `theSameRequestTwice` |
| AC-10.9 | TC-AC-10.9-1 | API | ✅ | `ComplaintEntryIT.twentyInAnHour`, `aHundredOnOneComplaint`, `theSameRequestTwice` |
| AC-10.10 | TC-AC-10.10-1, -2 | API, manual | ✅ | `ComplaintEntryIT.wrongTextsAndKinds` (400), `whoMayNotWrite` (403); a handler who is the raiser writes a note: `ComplaintEntryPhotoIT.thePhotoOfANoteDoesNotExistForTheRaiser` (dev notes section 78). **Tester:** S-4 (400 and 403) |
| AC-10.11 | TC-AC-10.11-1 | API | ✅ | `ComplaintNotificationIT.comments`, `ComplaintCommentThrottleIT` |
| AC-11.1 | TC-AC-11.1-1, -2 | API, manual | ✅ | `ComplaintPhotoRemovalIT.aHandlerTakesAnyAwayWithAReason`, `theRaiserTakesHisOwnAwayWithoutAReason`. **Tester:** S-5 |
| AC-11.2 | TC-AC-11.2-1, -2 | API, E2E, manual | ✅ as written; see BUG-1 (BR-18) | `ComplaintTextRemovalIT`. **Tester:** S-4; `complaints-tester.spec.ts`; see BUG-1 |
| AC-11.3 | TC-AC-11.3-1 | API | ✅ | `ComplaintPhotoRemovalIT.aHandlerTakesAnyAwayWithAReason`, `theRaiserTakesHisOwnAwayWithoutAReason` |
| AC-11.4 | TC-AC-11.4-1, -2 | API, manual | ✅ | `ComplaintAuditIT`, `ComplaintLogIT`, `ComplaintTextRemovalIT`. **Tester:** S-4 (looked for in the tables); `ComplaintTesterIT.theSameFormAgainDoesNotBringARemovedTextBack` |
| AC-11.5 | TC-AC-11.5-1, -2 | API | ✅ | `ComplaintPhotoRemovalIT.whatTheRaiserCannotTakeAway`, `ComplaintTextRemovalIT`. **Tester:** `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus` |
| AC-11.6 | TC-AC-11.6-1 | API | ✅ | `ComplaintPhotoRemovalIT`, `ComplaintTextRemovalIT`, `ComplaintNotificationIT.whatNobodyIsToldAbout` |
| AC-12.1 | TC-AC-12.1-1, -2 | API, web/phone unit, manual | ✅ | `ComplaintRatingIT`, `StarRating.test.tsx`, `ComplaintScreen.resident.test.tsx`. **Tester:** S-4 |
| AC-12.2 | TC-AC-12.2-1 | API, web/phone unit | ✅ | `ComplaintRatingIT`, `StarRating.test.tsx`, `ComplaintScreen.resident.test.tsx` |
| AC-12.3 | TC-AC-12.3-1 | API, web/phone unit | ✅ | `ComplaintRatingIT`, `StarRating.test.tsx`, `ComplaintScreen.resident.test.tsx` |
| AC-12.4 | TC-AC-12.4-1, -2 | API, web/phone unit | ✅ | `ComplaintRatingIT`, `StarRating.test.tsx`, `ComplaintScreen.resident.test.tsx`. **Tester:** `ComplaintTesterIT.whoIsNotTheRaiserOfNowDoesNothingInAnyStatus` |
| AC-12.5 | TC-AC-12.5-1 | API | ✅ | `ComplaintRatingIT`, `ComplaintNotificationIT.whatNobodyIsToldAbout` |
| AC-12.6 | TC-AC-12.6-1 | API | ✅ | `ComplaintFiguresIT.theAverageOfNinetyDays` |
| AC-12.7 | TC-AC-12.7-1 | API | ✅ | `ComplaintTextRemovalIT.theTextOfARating` |
| AC-13.1 | TC-AC-13.1-1 | unit, API | ✅ | `ComplaintTargetTimesTest`, `ComplaintRaiseIT.aValidComplaint` |
| AC-13.2 | TC-AC-13.2-1, -2 | unit, API | ✅ | `ComplaintTargetTimesTest`, `ComplaintRaiseIT.aValidComplaint`. **Tester:** `ComplaintTesterIT.theTargetsAroundMidnightAndNewYear` |
| AC-13.3 | TC-AC-13.3-1, -2 | unit, API | ✅ | `ComplaintTargetTimesTest`, `ComplaintRaiseIT.aValidComplaint`. **Tester:** `ComplaintTesterIT.theTargetsAroundMidnightAndNewYear` |
| AC-13.4 | TC-AC-13.4-1 | API | ✅ | `ComplaintTargetsIT` |
| AC-13.5 | TC-AC-13.5-1 | API | ✅ | `ComplaintTargetsIT` |
| AC-13.6 | TC-AC-13.6-1, -2 | API | ✅ | `ComplaintTargetsIT`, `ComplaintReminderIT.aNewTargetIsANewReminder`. **Tester:** `ComplaintTesterIT.aCategoryOneMinuteBeforeTheAnswerIsDue` |
| AC-13.7 | TC-AC-13.7-1 | unit, API | ✅ | `ResidentViewShapeTest`, `ComplaintReminderIT.aRaiserIsNotRemindedAsARaiser` |
| AC-13.8 | TC-AC-13.8-1, -2 | API, manual | ✅ | `ComplaintReminderIT.noAnswerYet`, `noReminderWithoutAReason`. **Tester:** S-8; `aCategoryOneMinuteBeforeTheAnswerIsDue`, `theLastHandlerIsGoneWhenAReminderIsDue` |
| AC-13.9 | TC-AC-13.9-1 | API | ✅ | `ComplaintReminderIT.theDayBefore`, `pastTheTarget` |
| AC-13.10 | TC-AC-13.10-1, -2 | API, manual | ✅ | `ComplaintReminderIT.theDayBefore`, `pastTheTarget`. **Tester:** S-8 |
| AC-13.11 | TC-AC-13.11-1 | API, web/phone unit | ✅ | `ComplaintWeeklySummaryIT`, `AllComplaintsScreen.test.tsx` (web, phone) |
| AC-13.12 | TC-AC-13.12-1 | API | ✅ | `ComplaintReminderIT.answeredBeforeTheMessageWasMade`, `ComplaintHeldPushIT.theReasonOfAReminderIsGone`, `ComplaintClockTwoRunnersIT` |
| AC-13.13 | TC-AC-13.13-1 | API | ✅ | `ComplaintReminderIT.theServerWasDown`, `ComplaintClockTimingIT`, `ComplaintClockIsolationIT`; "within 15 minutes" by the run every 5 minutes, not measured on a server |
| AC-13.14 | TC-AC-13.14-1 | unit | ✅ | `ComplaintTargetsTest` |
| AC-14.1 | TC-AC-14.1-1 | API, web/phone unit | ✅ | `ComplaintNotificationIT.theCategoryIsInTheSettingsAndTheTypesAreInTheLog`, `NotificationSettingsSection.test.tsx` |
| AC-14.2 | TC-AC-14.2-1, -2 | API, manual | ✅ | `ComplaintNotificationIT`, one test per row; automatic closing in `ComplaintAutoCloseIT`. **Tester:** S-4 |
| AC-14.3 | TC-AC-14.3-1, -2 | API, manual | ✅ | `ComplaintNotificationIT`, one test per row; automatic closing in `ComplaintAutoCloseIT`. **Tester:** S-4 |
| AC-14.4 | TC-AC-14.4-1, -2 | API | ✅ | `ComplaintNotificationIT`, one test per row; automatic closing in `ComplaintAutoCloseIT`. **Tester:** `ComplaintTesterIT.theLastDayToAnswerIsADayInIndia` |
| AC-14.5 | TC-AC-14.5-1 | API | ✅ | `ComplaintCommentThrottleIT`, `ComplaintNotificationIT.comments` |
| AC-14.6 | TC-AC-14.6-1 | API | ✅ | `ComplaintNotificationIT.theRaiserIsNotToldWhatHeDidHimself`, `oneCommentIsOneMessageForWhoIsBoth` |
| AC-14.7 | TC-AC-14.7-1, -2 | API, manual | ✅ | `ComplaintMessageContentIT`. **Tester:** S-4 (looked for in the tables); the marker test of the developer read |
| AC-14.8 | TC-AC-14.8-1 | API | ✅ | `ComplaintNotificationIT.whoMayNotSeeItAnyMoreGetsNothing` |
| AC-14.9 | TC-AC-14.9-1, -2 | API | ✅ | `ComplaintHeldPushIT`, `SourceGatePerPersonIT`. **Tester:** the first half of the test read |
| AC-14.10 | TC-AC-14.10-1 | API | ✅ | `ComplaintOpenIT.afterTheAccessEnded`, `ComplaintVisibilityTableIT` |
| AC-14.11 | TC-AC-14.11-1 | unit | ✅ | `ComplaintTemplatesTest`, `I18nTranslationsTest` |
| AC-14.12 | TC-AC-14.12-1 | API, web/phone unit | ✅ | `ComplaintNotificationIT.theCategoryIsInTheSettingsAndTheTypesAreInTheLog`, `NotificationSettingsSection.test.tsx` |
| AC-14.13 | TC-AC-14.13-1 | API | ✅ | `ComplaintNotificationTimingIT` |
| AC-15.1 | TC-AC-15.1-1, -2 | API | ✅ | `ComplaintLimitsIT.complaintsOfAFlatHeLeftDoNotCount`, `ComplaintRaiseParallelIT.twentyOfOnePersonAreFive`; form tests. **Tester:** `ComplaintTesterIT.theSixthNamesTheNextMomentInIndia` |
| AC-15.2 | TC-AC-15.2-1 | API | ✅ | `ComplaintLimitsIT.complaintsOfAFlatHeLeftDoNotCount`, `ComplaintRaiseParallelIT.twentyOfOnePersonAreFive`; form tests |
| AC-15.3 | TC-AC-15.3-1 | API | ✅ | `ComplaintEntryIT`, `ComplaintEntryPhotoIT`, `ComplaintPendingPhotosIT` |
| AC-15.4 | TC-AC-15.4-1 | API | ✅ | `ComplaintBodyLimitIT` |
| AC-15.5 | TC-AC-15.5-1 | unit, API | ✅ | `ComplaintPhotoRetentionIT`, `ComplaintTargetTimesTest.photosAreKept12Months` |
| AC-15.6 | TC-AC-15.6-1 | web/phone unit | ✅ | `ComplaintFormScreen.test.tsx`, `ComplaintScreen.resident.test.tsx` (web, phone) |
| AC-16.1 | TC-AC-16.1-1 | API | ✅ | `RlsInventoryIT`, `ComplaintSchemaIT` |
| AC-16.2 | TC-AC-16.2-1 | API, web/phone unit | ✅ | `ComplaintPermissionMatrixIT`, `menu.test.ts` |
| AC-16.3 | TC-AC-16.3-1 | API | ✅ | `ComplaintAuditIT`, `ComplaintLogIT` |
| AC-16.4 | TC-AC-16.4-1 | API | ✅ | `ComplaintAuditIT`, `ComplaintLogIT` |
| AC-16.5 | TC-AC-16.5-1 | unit | ✅ | `RequestListRulesTest` |
| AC-16.6 | TC-AC-16.6-1 | unit | ✅ | `I18nTranslationsTest`, `ComplaintTemplatesTest`, key-parity test of `packages/shared` |
| AC-16.7 | TC-AC-16.7-1, -2 | web/phone unit | ✅ | `noHtmlInComplaints.test.ts` (web, phone); no change of the content security policy. **Tester:** no violation of the content security policy in any browser test |
| AC-16.8 | TC-AC-16.8-1 | API, E2E | ✅ | `PageLimitWalkIT`, `complaints.screens.spec.ts` |
| AC-16.9 | TC-AC-16.9-1 | unit, manual | ✅ | `ArchitectureRulesTest.complaintsStayAlone`. Named for the Manager: a query of the people module was changed in slice 2 (dev notes section 25 points 7 and 11, same result) |
| AC-16.10 | TC-AC-16.10-1 | E2E | ✅ | `complaints.spec.ts` |
| AC-17.1 | TC-AC-17.1-1, -2 | manual | ✅ | dev notes section 77: one new full run, 120 minutes, 1,712 MB, three addresses, complaints as residents, B-071 in the code. **Tester:** raw files, section 4.3 |
| AC-17.2 | TC-AC-17.2-1, -2 | manual | ✅ | dev notes section 77: P1, P2, P3, P5, G1 and G2 all met. The run of 25/26 December stays not passed (dev notes section 66). **Tester:** raw files worked out again with my own script, section 4.3 |
| AC-17.3 | TC-AC-17.3-1, -2 | manual | ✅ | dev notes section 77. **Tester:** raw files, section 4.3 |
| AC-17.4 | TC-AC-17.4-1, -2 | manual | ✅ | dev notes section 77: 0 of 7,396 uploads answered 429. **Tester:** raw log: 0 answers 429 of 7,396 uploads |
| AC-17.5 | TC-AC-17.5-1, -2 | manual | ✅ | dev notes section 77: a run has passed, so README, `application.yml`, ADR-017 and B-004 say heap + 1,200 MB, and the feature goes to the tester. **Tester:** README, `application.yml`, ADR-017 and B-004 read: all say heap + 1,200 MB |

### 1.2 Scenes on a running server (own containers, ports and database; built jar)
| Scene | What was done | Result |
|---|---|---|
| S-1 | A Committee member with a flat raises a complaint and writes internal notes on it as a handler | Both notes are in the handler view. In his view as raiser: no text, no kind, no count, nothing in the search. The same with a photo of a note, on a closed complaint and after he lost the role (`ComplaintTesterIT`, browser test) |
| S-2 | Raise: same key twice, same key with other content, flat of somebody else, no flat, 10 wrong forms, Hindi, emoji, HTML | One complaint; 409; 400; 403; 400 with the field (unknown photo 404); the text is shown as typed |
| S-3 | Raiser, family member of the same flat, tenant and owner of another flat, Treasurer, person without a flat, no login: the raiser's address and 7 handler addresses | 404 or 403 and 401 everywhere as in US-5 |
| S-4 | Whole flow with assign, work given to, start, note, reply, comment, resolve, not solved, resolve, confirm, rate, removal; old version numbers | All as required; an old version 409; the removed text is in no table; no text, name or flat in the messages; no text in the audit log |
| S-5 | Photos: 13 kinds of files, GPS and camera data, script behind a picture, somebody else's upload, 6 people at the raiser's address and 4 at the handlers', photo of a note, removal | All as required |
| S-6 | 61 tries in an hour; a file above 5 MB; 30 uploads of one person, ten at a time, beside 13 of another | The 61st is 429 in 0.04 s; 413 and not counted; 13 of 13 stored |
| S-7 | Page 2,147,483,647, size 0 and 101, wrong sort, status, date and rating, a search of 1 and of 300 characters, `%` `_` `'` `\` in it; both lists of complaints and the message log | 400 or a right answer, never a 500 |
| S-8 | The clock job of the running server with complaints made 7 days older | Closed automatically at the next run; "no answer yet" and "past its target date" sent once; a new complaint not touched |

### 1.3 B-071, read receipts of F-008 (V26)
| F-008 | Result |
|---|---|
| Old data | **Real rows, not invented ones:** 4 notices, 4 changes and 9 receipts were made through the API of the server **before** V26 (built from `767eb21`), then the present server was started on the same database. Summary and all four lists (all, read, not read, read before the update) are **byte for byte the same** |
| AC-11.3 after V26 | An old reader opens the changed notice: the mark goes. An old notice is changed for the first time: its old readers are marked |
| AC-11.1 to 11.8 | `NoticeReadVersionTesterIT` (several changes, a pin is no change, two servers with different clocks), `NoticeConcurrencyIT`, `NoticeTesterIT`, `V26BackfillIT` and the browser tests of notices: all green |

**B-071 is fixed.** The search of the message log (F-010) is right too: `MessageLogSearchTesterIT` (capital letters, part of a name, `%`, `_`, `\`, Devanagari, apostrophe, deactivated person, other society, with other filters).

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | The place of a complaint cannot be taken away | 1. A resident raises a complaint about the common area with the place "Ravi Patil, 9811100000". 2. A handler wants to take this text away | BR-18: "a handler can take away any photo and **any text** of a complaint" | `POST /complaints/{id}/removals` with `PLACE` is 400, and there is no button. The place (up to 80 free characters) stays in both views and in the search for good. "Work given to" cannot be removed either, but a handler can empty it | `ComplaintRemovalForm.target`. The list of AC-11.2 does not name the place, so the developer built what the AC says: the two lines of the requirements differ. **Default used:** no rework now; business analyst and Manager decide, proposal: add `PLACE` in the phase-end fix round |

## 3. Automated tests added
No product code and no existing test was changed (commit `800ed85`).

| File | Tests |
|---|---|
| `backend/src/test/java/com/hsp/complaint/ComplaintTesterIT.java` | 10: own internal note of a handler who is the raiser; everybody who is not the raiser of now, in every status, 7 steps each; a tenant who buys the flat; a waiting photo after moving out; the same form again after a removal; target times at midnight and New Year; a category change one minute before the answer is due; no handler left when a reminder is due; the last day in the message is a day in India; the sixth complaint names the next moment |
| `backend/src/test/java/com/hsp/notification/MessageLogSearchTesterIT.java` | 1 |
| `backend/src/test/java/com/hsp/notice/NoticeReadVersionTesterIT.java` | 2 |
| `web/e2e/complaints-tester.spec.ts` | 2 browser flows: the handler who loses the role while his complaint is open; not solved, description taken away, and a page that is out of date |

## 4. Regression
### 4.1 Suites
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend, all unit and integration classes (own copy, without my new tests) | 3,220 | 3,217 | 0 failures, **1 error of my copy**, 2 skipped |
| Backend, my 3 classes and `TestImagesTest` again | 15 | 15 | 0 |
| `packages/shared` | 913 | 913 (third run) | see 4.2 |
| Web | 622 | 622 | 0 |
| Phone (stand-ins) | 397 | 397 (second run) | see 4.2 |
| Browser tests, production build | 117 | 117 | 0 |
| **CI 51884643458 on `800ed85`** | 3,238 backend, 117 browser, shared, web, phone | all three jobs green, 1 skipped | 0 |

- The classes run were compared with the repository: none is missing. The 10 timing classes ran beside other work, not alone, and were green all the same.
- Skipped: `PeopleTesterIT.aResidentGets403EvenForABadBodyABadPageSizeOrABadId` (known, `@Disabled` since F-002) and `E2eFixtureFiles.writeFixtures`, which is no test but writes files.
- All 35 older test files that F-009 changed are named in the dev notes. I read the changes of those with removed lines in the areas billing, notices, storage and roles: turned round or made safe against chance, none weakened.

### 4.2 Failures seen, with their text
All happened while the backend suite, a server and the browser tests ran at the same time on this computer. On a quiet computer and in CI the same tests are green.
- `TestImagesTest.composeAndTheCiJobUseTheSameImage`: `NoSuchFileException: ..\compose.yaml`. My copy had no `compose.yaml`; green in a complete copy.
- `i18n/keys.test.ts` "Hindi and Marathi have no key that English lacks": `Test timed out in 5000ms` (5.9 s, then 5.6 s). In the second run also "never tries `new Function` while the schemas of the package are built and used" (5.0 s). See O-2.
- `navigation.test.tsx` "without a stored token only the login screen can be opened, whatever the address": `Exceeded timeout of 15000 ms`.

### 4.3 The load run of 26 December, from the raw files
Worked out with my own script, not with `win.py`:

| P1 | P2 | P3 | P5 | G1 | G2 |
|---|---|---|---|---|---|
| no restart, 0 out-of-memory stops | 0 HTTP 500, 0 `OutOfMemoryError` in 1,528,041 lines | 1,363.4 of 1,540.8 MB | 5,288 pictures (1,761, 1,745, 1,782), 0 of 7,396 uploads 429 | +1.54 + 2 × 4.64 = +10.8 of +20 MB an hour | +6.1 of +15 MB |

1,416 samples in the 120 minutes, longest gap 6 s; power on all the time. The record of the developer is right (one trivial difference: the highest value is at minutes 94 and 98, the notes say 94 and 99). Said openly: minutes 60 to 120 alone give +16.9 MB an hour (standard error 9.9); this is no mark, and the cause is unknown (B-073).

## 5. Notes / observations
None of these blocks.
- **O-1, CI time:** the backend job took 17 minutes on `6fd3720` and 11 on my push; its limit is 20. A slow runner can soon turn it red. For the Manager.
- **O-2:** `i18n/keys.test.ts` compares every key with every key, and F-009 added about 300 texts in each of three languages. It is close to its 5 seconds on a busy computer. For the developer, Low.
- **O-3:** the `detail` of a refused file at `/complaint-photos` says "Use a photo (JPEG or PNG) or a PDF …", although PDFs are not accepted there. People do not read it: web and phone show the text of AC-3.3 (design 5, accepted). Low.
- **O-4, for the security tester:** after a text was removed, `request_hash` (SHA-256 of the whole form) stays in the row. Somebody with access to the database could confirm a guess of the whole text. Very low.
- **O-5:** the known rest R-8 stays: the limit texts of 100 entries and 15 photos can tell a raiser that notes exist.
- **Not tested:** a real phone; a real push; how good the Hindi and Marathi texts are; two servers at once outside the automated tests; AC-1.9 with a complete strict start (no login code sender for real phones exists yet).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is done (PASS WITH MINOR ISSUES), CI is green on the last push with tests (`800ed85`), status "Testing done" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q32 have their defaults applied for your review; none is approved. A real phone is needed for DC-14 (B-007) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-26) → `01-requirements.md` (version 2, 175 ACs; US-1, US-3, US-5, US-14, US-16) → `02-design.md` with sections 0.8 and 7 → `03-dev-notes.md` sections 69 to 80 → `04-test-report.md`.
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`, never force-push, never rewrite history.
> 3. Check before starting: the plan status of F-009 is "Testing done", `04-test-report.md` exists with the verdict PASS WITH MINOR ISSUES, the tree is clean, CI 51884643458 on `800ed85` is green. If any is false, stop and report BLOCKED.
> 4. Your task: the security test of F-009 on a running server of your own → `05-security-report.md`, committed and pushed on the feature branch. AC-1.20 is yours: check AC-1.1 to 1.4, 1.6 and 1.9 on the running server.
> 5. Focus on: who may see what (the two address families `/my-complaints` and `/complaints`, internal notes and their photos, other people of the same flat, former residents, Treasurer, other society); residents uploading photos (limits, kinds, location data, two people at once at every upload address, two accounts together: ADR-017 amendment C); texts and photos that were taken away (tables, storage, search, audit log; `request_hash` stays, test report O-4); messages and held pushes per person (B-064); known rest R-8; V24 to V26 and row level security; the new phone packages. Watch out: do not repeat the 120-minute load run (the run of 25/26 December stays "not passed"); never touch the product owner's ports 8080, 3000, 5432, 9000, 1025, 8025, the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`, `backend/target` or `web/.next`; own copies, ports and containers; unused mobile numbers; no skipped or loosened test; do not change product code; Q1 to Q32 are defaults, not approved; nothing was tried on a real phone (DC-14).
> 6. Finish with `plan-check` (status "Security done", or "Rework – Developer" when a Critical or High finding blocks, ADR-008), `handoff` and your own ▶ START NEXT AGENT block (next: **manager**, or **developer** for rework).
