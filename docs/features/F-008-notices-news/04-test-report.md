# F-008 Notices & news: Test report
**Author:** tester · **Date:** 2026-12-25 · **Build/commit:** product code `39c8954` (`dac17c1` changes documents only), tests `d73acfd` · **Round:** 1

## Verdict: PASS WITH MINOR ISSUES
**129 criteria: 125 pass, 3 partial (AC-1.13, 3.8, 9.7), 0 fail, 1 not tested by me (AC-1.4, the load test).** Defects: 0 Critical, 0 Major, 3 Minor. Nothing blocks (ADR-008).

## 1. AC coverage
"Own" and "Browser test 1 to 4" are the tests of section 3; "Live" are requests I sent to my own running server. Every other named test is an existing one, and ran green in this round. I read the notice tests of server, web and phone and found that they prove their criteria; of the older shared tests (pictures, long lists, notifications, texts) I read the changes or the names, not every line. "TC-…-1" is the row itself.

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| AC-1.1 | TC-1.1-1 | unit, live | Pass | Live: my own 107-byte progressive 4:4:4 picture of 7,100 x 7,100 refused in 40 ms (`notice-files`) and 38 ms (`expense-files`), 422 `FILE_REFUSED`. `ImageCleanerTest.fullDetailHuge_refusedBeforeDecoding` asserts time and memory; I did not measure the memory of the running server |
| AC-1.2 | TC-1.2-1 | unit, live | Pass | Live: my own 10,092-byte JPEG of 1,000 passes refused in 37 and 40 ms. `ImageCleanerTest.manyScans_refused` |
| AC-1.3 | TC-1.3-1 | unit | Pass | `ImageCleanerTest.theHeaviestAllowedPicturesEndInTime`, `.aPictureThatTakesTooLongIsRefused` |
| AC-1.4 | TC-1.4-1 | document | Not tested | Not repeated, as agreed: the load test T-23b of the developer passed (notes 14.2), the security tester repeats it |
| AC-1.5 | TC-1.5-1 | unit | Pass | `ImageCleanerTest` (12 megapixels, turned, progressive, full detail, transparency); no F-007 file test was loosened (section 4) |
| AC-1.6 | TC-1.6-1 | unit, document | Pass | Both tests exist and ran green. That they fail on the old code is taken from notes 5.1 and gate G-1; I did not rebuild the old code |
| AC-1.7 | TC-1.7-1 | review | Pass | README, ADR-017, `application.yml`, `ImageCleaner`: all four say heap + 1,050 MB, two pictures at a time, `MALLOC_ARENA_MAX=2` |
| AC-1.8 | TC-1.8-1 | integration, live | Pass | Live, 40,000 empty elements: the six kinds of request plus opening balances, 20 to 122 ms, 400; expenses and notices 413 in 5 to 6 ms. `HeavyListRequestIT` |
| AC-1.9 | TC-1.9-1 | integration | Pass | `HeavyListRequestIT` |
| AC-1.10 | TC-1.10-1 | integration | Pass | `HeavyListRequestIT` |
| AC-1.11 | TC-1.11-1 | integration | Pass | `OneTimeSecurityTesterIT` asserts the fast refusal |
| AC-1.12 | TC-1.12-1 | unit | Pass | `RequestListRulesTest` reads every request class and finds its own bad examples |
| AC-1.13 | TC-1.13-1 | browser, live | **Partial** | `expenses-tester.spec.ts` (storage down). **BUG-1**: after another file is chosen the failed one is gone from the list and "Save" works |
| AC-1.14 | TC-1.14-1 | browser | Pass | `expenses-tester.spec.ts`; notice form: `notices-tester.spec.ts` test 1 (chosen again, published with 1 file) |
| AC-1.15 | TC-1.15-1 | unit | Pass | `useFileUploads.test.ts` "says no while a file is on its way" |
| AC-1.16 | TC-1.16-1 | browser, unit | Pass | One shared rule: both forms ask `confirmSave`; both behave the same in my browser tests, **also in the gap of BUG-1**, whose fix therefore belongs in the shared piece |
| AC-1.17 | TC-1.17-1 | browser | Pass | `expenses-tester.spec.ts`, last step turned round: no expense saved. Live: with the S3 container really stopped the expense upload gives 503 |
| AC-1.18 | TC-1.18-1 | document | Pass | `05-security-report.md` section G-1: PASS, accepted by the Manager |
| AC-2.1 | TC-2.1-1 | unit, browser | Pass | `NoticeFormScreen.test.tsx`; screenshot of my run (all fields, "Pin to the top", the line about personal data) |
| AC-2.2 | TC-2.2-1 | integration, browser | Pass | `NoticeDraftIT.aDraftIsSavedWithItsAuthorAndAnAuditRow`; browser test 1: a draft makes no message |
| AC-2.3 | TC-2.3-1 | integration | Pass | `NoticeDraftIT.allFieldErrorsAtOnce`; own: `requestsThatNoFormSends`, `theFirstHoursOfADayInIndia` (yesterday and day 366 refused at 00:10 IST) |
| AC-2.4 | TC-2.4-1 | integration, browser | Pass | `NoticeDraftIT.nothingInTheTextIsInterpreted`; browser test 3 compares every character |
| AC-2.5 | TC-2.5-1 | browser, integration | Pass | Browser test 2: two managers with the same draft open; the second reads the message, nothing of it is stored |
| AC-2.6 | TC-2.6-1 | integration | Pass | `NoticeDraftIT.aDraftIsDeleted`, `NoticeFilesIT.aDeletedDraftLosesItsFiles` |
| AC-2.7 | TC-2.7-1 | browser, live | Pass | Browser test 1: double click and lost answer make one notice. Live: the same form 8 times at once: one 201, seven 200, one id |
| AC-2.8 | TC-2.8-1 | browser, integration | Pass | Browser test 3 (Treasurer, Owner: no button, page refused); `NoticePermissionMatrixIT` |
| AC-3.1 | TC-3.1-1 | live, browser | Pass | Live: a PDF of exactly 5 MB is accepted, 5 MB + 1 byte 413. `NoticeFilesIT.fiveFilesOfThreeKinds`. Order after a change: BUG-2 |
| AC-3.2 | TC-3.2-1 | integration, live | Pass | Live: HTML named PDF, SVG, empty, 7 MB, 40 MB refused with a reason. `NoticeFilesIT.refusedByContent`; sixth file: `NoticeFormScreen.test.tsx` |
| AC-3.3 | TC-3.3-1 | browser, unit | Pass | `notices.spec.ts` (3,000 x 2,000 arrives as 2,000 x 1,333), `shrinkImage.test.ts` |
| AC-3.4 | TC-3.4-1 | integration | Pass | `NoticeFilesIT.noMetadataNoName`, `NoticeLogIT` |
| AC-3.5 | TC-3.5-1 | integration | Pass | `NoticeFilesIT.onlyManagersUpload`, `NoticePermissionMatrixIT` |
| AC-3.6 | TC-3.6-1 | integration | Pass | `NoticeFilesIT.foreignFileIds`; own: `oneUploadIsNeverOnTwoNoticesNorLostInASave` (8 rounds of races) |
| AC-3.7 | TC-3.7-1 | integration | Pass | `NoticeFilesIT.aFileIsTakenAwayInEveryStatus`; own: `theRoleIsCheckedAfterTheLockAlsoForAFile` |
| AC-3.8 | TC-3.8-1 | browser | **Partial** | Browser test 1: storage down and connection lost, "Save as draft" and "Publish": nothing saved, no question, values stay. **BUG-1** |
| AC-3.9 | TC-3.9-1 | live, browser | Pass | Live with the S3 container really stopped: upload 503 on both addresses, the notice text 200 with its file listed, the file 503, all well again after the start. A save itself never needs the storage (design R-4) |
| AC-3.10 | TC-3.10-1 | browser | Pass | `notices.spec.ts`; the text stands in the page of browser test 3 |
| AC-3.11 | TC-3.11-1 | integration | Pass | `NoticeFilesIT.abandonedUploads` |
| AC-4.1 | TC-4.1-1 | browser, integration | Pass | `notices.spec.ts` (question with the number); `NoticePublishIT.aDraftIsPublished` |
| AC-4.2 | TC-4.2-1 | browser | Pass | Browser tests 1 to 4 publish straight from the form |
| AC-4.3 | TC-4.3-1 | integration | Pass | `NoticePublishIT.aDraftWhoseLastDayIsOverIsNotPublished` |
| AC-4.4 | TC-4.4-1 | browser, integration | Pass | Browser test 2: both managers had the question open; "This notice is already published." and one message. `NoticeConcurrencyIT.twoManagersPublishOneDraft` |
| AC-4.5 | TC-4.5-1 | browser | Pass | Browser test 2: exact words, mark in the details; mark in the feed: `NoticesFeedScreen.test.tsx` |
| AC-4.6 | TC-4.6-1 | live, browser | Pass | Live: 12 Urgent at once: exactly 3 stored, 9 refused with the time. Browser test 2: the text, then published without the mark |
| AC-4.7 | TC-4.7-1 | integration | Pass | `NoticePublishIT.theMarkUrgentIsFixed` |
| AC-4.8 | TC-4.8-1 | integration | Pass | `NoticePublishIT.whoLostTheRoleOrWasDeactivatedPublishesNothing`, `NoticeConcurrencyIT.theRoleIsCheckedAgainAfterTheLock` |
| AC-4.9 | TC-4.9-1 | timing | Pass | `NoticeTimingIT.sixThousandReaders`, run alone |
| AC-4.10 | TC-4.10-1 | integration | Pass | `NoticeSchemaIT`, `NoticePublishIT`, `NoticeDraftIT.aDraftIsDeleted` (a published one is refused) |
| AC-5.1 | TC-5.1-1 | browser, integration | Pass | Browser test 2: order Three, Two, One, Four; `NoticeFeedIT.theOrder` |
| AC-5.2 | TC-5.2-1 | live, browser | Pass | Live: 10 pins at once: exactly 3 pinned, 7 refused. Browser test 2: the text |
| AC-5.3 | TC-5.3-1 | browser | Pass | Browser test 2: back at its place by the time of publishing |
| AC-5.4 | TC-5.4-1 | integration, browser | Pass | `NoticePinExpiryIT`, `NoticeNotificationIT.onlyOnceForEver`; browser test 2: no "Updated" |
| AC-5.5 | TC-5.5-1 | integration, browser | Pass | Own: `theFirstHoursOfADayInIndia` (live at 00:10 and 23:59:59, gone at 00:00:01); browser test 3 |
| AC-5.6 | TC-5.6-1 | integration | Pass | `NoticePinExpiryIT.withoutALastDayItNeverExpires` |
| AC-5.7 | TC-5.7-1 | integration | Pass | `NoticePinExpiryIT.theLastDayEndsAtMidnightInIndia`, `NoticeChangeWithdrawIT.anExpiredNoticeCanBeCorrected` |
| AC-5.8 | TC-5.8-1 | integration | Pass | `NoticePinExpiryIT.aWithdrawnNoticeFreesItsPin`, `NoticeListIT.aPinOfAnExpiredNoticeIsNoPin` |
| AC-5.9 | TC-5.9-1 | integration | Pass | `NoticeFilesIT.aKeptAddressGivesNothing` (23:58 and 00:01) |
| AC-6.1 | TC-6.1-1 | integration, browser | Pass | `NoticeChangeWithdrawIT`, `NoticeNotificationIT.onlyOnceForEver`; `notices.spec.ts` |
| AC-6.2 | TC-6.2-1 | integration | Pass | `NoticeChangeWithdrawIT.titleOrTextMakeItUpdatedTheRestDoesNot`, `NoticeFilesIT.aChangeOfTheFilesIsAContentChange` |
| AC-6.3 | TC-6.3-1 | integration | Pass | `NoticeChangeWithdrawIT.theRulesOfADraftHold`; own: `twoManagersChangeTheFilesAtOnce` (8 rounds: one 200, one 409, the list is the winner's) |
| AC-6.4 | TC-6.4-1 | browser, integration | Pass | Browser test 2: 4 characters do not withdraw, 5 or more do; `NoticeChangeWithdrawIT.theReasonNeedsFiveCharacters` |
| AC-6.5 | TC-6.5-1 | integration | Pass | `NoticeChangeWithdrawIT.aWithdrawnNoticeIsFinal` |
| AC-6.6 | TC-6.6-1 | browser | Pass | Browser test 4: "This is no longer available.", no "Open", no text |
| AC-6.7 | TC-6.7-1 | integration | Pass | `NoticeChangeWithdrawIT`, `NoticeFilesIT` (audit rows read) |
| AC-6.8 | TC-6.8-1 | browser, integration | Pass | Browser test 2: a change typed while the notice was withdrawn; `NoticeConcurrencyIT.aChangeAndAWithdrawal` |
| AC-7.1 | TC-7.1-1 | integration, unit | Pass | `NoticeListIT.everyStatusWithFiltersAndSort`, `AllNoticesScreen.test.tsx` |
| AC-7.2 | TC-7.2-1 | integration | Pass | `NoticeListIT.everyStatusWithFiltersAndSort`, `.theSearchTakesEverythingAsTyped` |
| AC-7.3 | TC-7.3-1 | integration, unit | Pass | `NoticeDetailsIT.aManagerOpensEveryStatus`, `NoticeScreen.test.tsx` |
| AC-7.4 | TC-7.4-1 | unit | Pass | `AllNoticesScreen.test.tsx` (automatic only) |
| AC-7.5 | TC-7.5-1 | browser, integration | Pass | Browser test 3; phone: `NoticeLists.test.tsx`; `NoticePermissionMatrixIT` |
| AC-7.6 | TC-7.6-1 | timing | Pass | `NoticeTimingIT` |
| AC-8.1 | TC-8.1-1 | integration, browser | Pass | `NoticeFeedIT.theOrder`, `.whatAnItemHolds`; browser test 3 |
| AC-8.2 | TC-8.2-1 | integration | Pass | `NoticeFeedIT.theSearchTakesEverythingAsTyped`, `.newAndUnreadOnlyAreAboutTheCaller` |
| AC-8.3 | TC-8.3-1 | integration | Pass | `NoticeFeedIT.onlyLiveNotices`, `NoticeVisibilityMatrixIT` |
| AC-8.4 | TC-8.4-1 | unit | Pass | `NoticesFeedScreen.test.tsx`, phone `NoticeLists.test.tsx` (automatic only) |
| AC-8.5 | TC-8.5-1 | integration | Pass | `NoticeFeedIT.severalFlatsSeeItOnceAndAJoinerSeesOldNotices` |
| AC-8.6 | TC-8.6-1 | integration | Pass | the same test |
| AC-8.7 | TC-8.7-1 | integration, browser | Pass | `NoticeFeedIT.newAndUnreadOnlyAreAboutTheCaller`, `notices.spec.ts` |
| AC-8.8 | TC-8.8-1 | browser | Pass | `notices.spec.ts` in my copy: S-50 to S-54 at 390 and 1280 px in en, hi, mr |
| AC-8.9 | TC-8.9-1 | timing | Pass | `NoticeTimingIT` |
| AC-9.1 | TC-9.1-1 | browser, unit | Pass | Browser test 3 (every line break), `notices.spec.ts` |
| AC-9.2 | TC-9.2-1 | browser | Pass | Browser test 3 on feed, all notices, details, change and receipts: no element, no link, no dialog ran |
| AC-9.3 | TC-9.3-1 | browser | Pass | Browser test 3: "From the committee of Green Meadows Society", no name |
| AC-9.4 | TC-9.4-1 | browser, integration | Pass | Browser test 4: the Inbox item alone makes no receipt, "Open" makes one and reads the item |
| AC-9.5 | TC-9.5-1 | browser | Pass | Browser test 3 |
| AC-9.6 | TC-9.6-1 | unit, browser | Pass | `NoticeScreen.test.tsx`, `notices.spec.ts` |
| AC-9.7 | TC-9.7-1 | unit (Jest) | **Partial** | `NoticeScreen.test.tsx` (phone): enlarge and share sheet with stand-ins. **Not tried on a device** (DC-13) |
| AC-9.8 | TC-9.8-1 | integration, browser | Pass | `NoticeFilesIT.downloadHeaders`; `notices.spec.ts` (only the web app and the API are asked) |
| AC-9.9 | TC-9.9-1 | live, integration | Pass | Live with the storage stopped: the text 200, the file 503; the receipt: `NoticeFilesIT.whenTheStorageIsDown` |
| AC-9.10 | TC-9.10-1 | browser, unit | Pass | Browser test 4: a kept address leads to the login with `next=`; `push.test.ts`, `InboxItemScreen.test.tsx`. A real push tap needs a device |
| AC-10.1 | TC-10.1-1 | integration | Pass | `NoticeVisibilityMatrixIT` (16 kinds of person, 4 states), `NoticeReadersIT.bothRulesAgree` |
| AC-10.2 | TC-10.2-1 | integration, live, browser | Pass | The matrix; live: 401 without a login; browser test 4 shows nothing before the login |
| AC-10.3 | TC-10.3-1 | integration, browser | Pass | Own: `whoIsMovedOutByTheCommitteeLosesEveryDoorWithTheNextRequest`: the real "End link", same login, first flat then second. Browser test 3 with an open page |
| AC-10.4 | TC-10.4-1 | browser, integration | Pass | Browser test 3 (not linked, feed and kept address); the matrix (deactivated) |
| AC-10.5 | TC-10.5-1 | integration, browser | Pass | The matrix; browser test 3 (expired for the owner) |
| AC-10.6 | TC-10.6-1 | integration | Pass | The matrix, `NoticeDetailsIT.aManagerOpensEveryStatus` |
| AC-10.7 | TC-10.7-1 | integration | Pass | `NoticeIsolationIT` (API and database role) |
| AC-10.8 | TC-10.8-1 | integration | Pass | `NoticeFilesIT.aFileOnlyThroughItsOwnNotice` |
| AC-10.9 | TC-10.9-1 | browser, integration | Pass | Browser test 3: the page was open, then the download gives nothing (moved out, expired); own server test: notice, file and Inbox item by kept address |
| AC-10.10 | TC-10.10-1 | integration | Pass | `NoticeDetailsIT.aManagerWhoLosesTheRoleIsAResidentOrNothing` |
| AC-10.11 | TC-10.11-1 | integration | Pass | `NoticeVisibilityMatrixIT.everyDoorGivesTheSameAnswer`: all seven doors, both files |
| AC-11.1 | TC-11.1-1 | browser, integration | Pass | Browser test 3: "Read by 3 of n people · 2 of 2 flats"; own server test follows the numbers through two move-outs |
| AC-11.2 | TC-11.2-1 | browser, integration | Pass | Browser test 3: rows, both flats, "—" and Committee, filter "Not read"; `NoticeReadReceiptIT` (no contact data) |
| AC-11.3 | TC-11.3-1 | integration | Pass | `NoticeReadReceiptIT.beforeTheLastUpdate`; own: `whoReadTheOldTextIsMarkedAlsoAtTheSameMoment` (15 races) |
| AC-11.4 | TC-11.4-1 | browser, integration | Pass | Browser test 3 (Rohan Pai: one row, NQ-201, NQ-202) |
| AC-11.5 | TC-11.5-1 | integration | Pass | Own move-out test; `NoticeReadReceiptIT.peopleWhoComeAndGoAndTheEndOfTheNotice` |
| AC-11.6 | TC-11.6-1 | browser, integration | Pass | Browser test 3; `NoticeReadReceiptIT.nothingAboutOthersForAnybodyElse` |
| AC-11.7 | TC-11.7-1 | integration | Pass | `NoticeReadReceiptIT.peopleWhoComeAndGoAndTheEndOfTheNotice`, `NoticeDetailsIT.theNumbersBeforePublishing` |
| AC-11.8 | TC-11.8-1 | integration | Pass | `NoticeDetailsIT.twoDevicesMakeOneReceipt` |
| AC-11.9 | TC-11.9-1 | timing | Pass | `NoticeTimingIT` |
| AC-11.10 | TC-11.10-1 | integration, review | Pass | `NoticeLogIT`; no export address exists |
| AC-12.1 | TC-12.1-1 | integration, browser | Pass | `NoticeNotificationIT.everyReaderButThePublisher`; own: `theLimitOfPushesIsTheOneOfF010` (12 notices: 12 Inbox items, 10 pushes) |
| AC-12.2 | TC-12.2-1 | integration | Pass | `NoticeNotificationIT.atNightUrgentGoesAndNormalWaits`; own: Urgent goes above the push limit |
| AC-12.3 | TC-12.3-1 | integration, unit | Pass | `NoticeNotificationIT.settingsAndLog` |
| AC-12.4 | TC-12.4-1 | browser, integration | Pass | Browser test 4; `NoticeNotificationIT.openFromTheInbox` |
| AC-12.5 | TC-12.5-1 | integration, browser | Pass | `NoticeNotificationIT.onlyOnceForEver`; browser tests 1 and 2 count one message |
| AC-12.6 | TC-12.6-1 | integration | Pass | `NoticeNotificationIT.peopleWhoComeAndGo` |
| AC-12.7 | TC-12.7-1 | integration | Pass | `NoticeNotificationIT`, `NoticeLogIT` |
| AC-12.8 | TC-12.8-1 | integration | Pass | `SourceGateIT`, `NoticeNotificationIT.aWaitingPushOfANoticeThatIsOverIsNotSent` |
| AC-12.9 | TC-12.9-1 | unit, integration | Pass | `NoticeNotificationIT.languagesAndTheTitleAsItIs`; Hindi and Marathi are drafts |
| AC-12.10 | TC-12.10-1 | timing | Pass | `NoticeTimingIT` |
| AC-13.1 | TC-13.1-1 | integration | Pass | `RlsInventoryIT`, `NoticeSchemaIT` |
| AC-13.2 | TC-13.2-1 | integration, browser | Pass | `NoticePermissionMatrixIT` (17 addresses, 6 roles); browser test 3 |
| AC-13.3 | TC-13.3-1 | integration | Pass | Audit rows read in the test of each action |
| AC-13.4 | TC-13.4-1 | integration | Pass | `NoticeLogIT.theLogSaysNothingAboutANotice` |
| AC-13.5 | TC-13.5-1 | live, integration | Pass | Live: 40,000 file ids 413 in 5 ms, 70 KB body 413 in 4 ms; `NoticeDraftIT.theLongestTextIsSaved` |
| AC-13.6 | TC-13.6-1 | unit | Pass | `RequestListRulesTest` |
| AC-13.7 | TC-13.7-1 | unit, browser | Pass | Text tests of the shared package; no raw key in my browser runs |
| AC-13.8 | TC-13.8-1 | live, browser | Pass | Live: the policy of `/notices` and `/expenses` is the same without the nonce; no change of `proxy.ts` or `next.config.ts` in the branch |
| AC-13.9 | TC-13.9-1 | review, all suites | Pass | Section 4: suites green; I read the differences of every changed old test: none removed or loosened |

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | A file that failed to upload leaves the list when another file is chosen, and the notice or expense is saved without it | 1. Open "New notice" (or "New expense"), fill it in. 2. Choose `A.pdf` while the upload fails: its line shows the reason. 3. The upload works again: choose `B.pdf`. 4. "Save as draft" | AC-1.13, 3.8: nothing is saved while a chosen file was not uploaded; I am asked to remove it or choose it again | The line of `A.pdf` disappears at step 3 without a word. Step 4 saves the notice with `B.pdf` only. Seen in the browser on the notice form through the save, on the expense form up to the missing line | `web/src/components/files/useFileUploads.ts`, `add`: `all.filter((i) => !i.problem)` |
| BUG-2 | Minor | The files are not in the order chosen after a change | 1. Publish a notice with files A, B, C. 2. Change it: take A away, add D, save | 5.1: "in the order chosen": B, C, D, as the form showed | D, B, C: the new file takes the free place. Live request, 200 | `FileStorageService.attach` (F-007 code, so expenses too); `NoticeFilesIT.aChangeOfTheFilesIsAContentChange` expects today's order |
| BUG-3 | Minor | A very large page number is a server error | `GET /api/v1/notices?page=2147483647&size=100` with a login | 400, or an empty page as for `page=21474836` | 500 `INTERNAL_ERROR`; the log says "Page offset exceeds Integer.MAX_VALUE (2147483647)". Nothing leaks. The same on `all-notices`, `me/inbox-items`, `notifications`, `expenses`, `bills`, `flats`, `payments`, `one-time-charges`, `flat-link-proposals`, `bill-runs`, `wings`: older than F-008 | The shared page parameters of all lists |

**Why BUG-1 is Minor:** the person sees the refusal when it happens, and the same loss without any refusal (F-007/BUG-2, B-058) was rated Minor. It is still the case B-058 was meant to end, and a published notice without its circular reaches the whole society. The design (6.1) keeps this behaviour of the hook on purpose, so the Manager should decide whether it is fixed now or planned. The repair is small and in one place.

## 3. Automated tests added
| File | Tests |
|---|---|
| `backend/src/test/java/com/hsp/notice/NoticeTesterIT.java` | 9: move-out through the real "End link"; two managers change the files at once; one upload for two notices, or discarded during a save; opening while the text changes; the role after the lock for a file; the push limit of F-010; requests no form sends; the first hours of a day in India; `knownGap_` for BUG-3, to be turned round with the fix |
| `web/e2e/notices-tester.spec.ts` | 4: (1) uploads that fail, lost answer, double click; (2) two managers with one page, pins, Urgent; (3) hostile text, who reads and who does not, an open page after the access ended, receipts; (4) Inbox, login, a reader in New York sees the times of India, withdrawn, Hindi and Marathi |

BUG-1 and BUG-2 have no test of mine: a test that expects the fault would have to be turned round, and the fix should bring its own.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend, without timing | My computer, own copies, 3 parts at the same time, `d30d37f`: 328 classes, 2,637 tests | 2,635 | 1, in my own new test (below); 1 old test skipped (`PeopleTesterIT.aResidentGets403EvenForABadBodyABadPageSizeOrABadId`) |
| Backend, 8 timing classes | My computer, alone after the others, 7 minutes; no sleep of the computer in that time | 11 | 0 |
| Shared | My computer: 60 files | 850 | 0 |
| Web | My computer: 71 files | 509 | 0 |
| Phone (Jest) | My computer, while the backend parts ran: 38 files | 267 | 6 (below) |
| Phone (Jest) | My computer again, nothing else running: 38 files, 64 s | 273 | 0 |
| Browser | My own server, web app, database and storage: the 4 tests of `notices-tester.spec.ts`, then `notices.spec.ts`, `expenses-tester.spec.ts` and `import.spec.ts` (5 tests) | 9 | 0 |
| Browser, all 112 tests | CI 51649156387 only: **the other 103 were not run on my computer** (it was on battery, 10 % left) | 112 | 0 |
| CI 51649156387 (`d30d37f`) | Backend 2,648 tests, front end 1,632, browser 112 | all others | 1, in my own new test |
| CI 51651309795 (`d73acfd`, last push with tests) | Everything | green | 0 |

I compared the classes that ran with the files in the repository: none is missing except one abstract base class and three helpers that hold no test of their own.

**Failures, with their messages**
| Where | Message | Cause |
|---|---|---|
| `NoticeTesterIT.knownGap_aPageNumberBehindEveryListIsAServerError` (local and CI) | "Status expected:<500> but was:<403>" | My test asked for the list of expenses as a Committee member, who may not see it. Corrected in `d73acfd` |
| Phone: `LoginScreen`, `BillScreen`, `ExpenseScreen`, `NoticeLists`, `PersonScreen`, one test each | "Exceeded timeout of 15000 ms for a test." | Busy computer: the files took 43 to 108 s while three backend parts ran. All passed in the second full run on the quiet computer (64 s in all) |
| Phone: `PeopleScreen.test.tsx`, "a name of 100 characters without a space can shrink and wrap …" | "Unable to find an element with text: SubramaniamSubramaniam…X" | The one-off the developer saw too. It came again in the loaded run and not in the quiet one, which speaks for the load as cause; not proven |
| Backend part, first version of `NoticeTesterIT.requestsThatNoFormSends` | "Expecting actual: 500 to be less than: 500" | A real fault: BUG-3 |

**Changed old tests (AC-13.9, notes 14.5):** I read the differences of every changed backend and front-end test against `feacfee`. None was deleted, skipped or loosened. The changes are new cases, the tests US-1 turns round, helpers that moved, and numbers that follow from the new tables and permissions.

## 5. Notes / observations
- **Phone:** tested with Jest only. Not tried on a device (DC-13): full-screen picture, share sheet, PDF viewer, a real push tap.
- **Automatic only on the web:** the empty and failed states of the lists (AC-7.4, 8.4) and every screenshot except the nine I looked at (refused upload, Urgent limit and "no longer available"; S-50 to S-54 once each at 390 px in Hindi or Marathi; the feed at 1280 px in English); the others passed the check for sideways scrolling and raw text keys.
- **Not tested:** the load test (AC-1.4) and the memory of a running server for AC-1.1; that the tests of B-056 fail on the old code (AC-1.6) is taken from the notes and gate G-1; real pushes to phones; B-062 to B-065, known and planned.
- **Storage really stopped (hint a of the developer):** done with my own container; the server came back by itself after the start.
- **A save does not need the storage** once its files have arrived: with the storage stopped, a draft with an uploaded file is saved (201). This follows design R-4 and loses nothing.
- Hindi and Marathi texts are drafts and were not judged.
- Mistakes in my own first tests, corrected before the commit: "element(s) not found" for the marks of a notice without marks; `Expected substring: "Notice"` where the page says "notices"; a 5 MB PDF whose end mark was not at the end (422, rightly); 403 for the administrator, because the setup of a browser run sets the account back to "invited".

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: 0 Critical and 0 Major defects, plan status "Testing done", CI 51651309795 green |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Open, defaults are built: Q1 to Q25, B-052, B-060, the Hindi and Marathi texts. The Manager decides when BUG-1 to BUG-3 (Minor) are fixed |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0.5, 7, 10) → `03-dev-notes.md` (section 14) → `04-test-report.md` → `05-security-report.md` (gate G-1) → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-25).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists with the verdict "PASS WITH MINOR ISSUES", the plan status of F-008 is "Testing done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: the security test of the whole feature, and the load test of T-23b again (AC-1.4) → extend `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: who can read notices and files (US-10), files of notices against expense bills, PDF downloads, read receipts, notice text as stored script, the 60-minute load test at the memory of the README. Reuse: `NoticeApiSupport`, `NoticeVisibilityMatrixIT`, `NoticeTesterIT`, the `t23` folder of the scratchpad. Watch out: own containers and ports, never 8080, 3000, 5432, 9000, 1025, 8025 (Windows also refuses 58927 to 59026); set all `E2E_*` variables; B-062 to B-065 and BUG-1 to BUG-3 are known.
> 6. Finish with `plan-check`, `handoff` (security-tester → manager) and your own ▶ START NEXT AGENT block.
