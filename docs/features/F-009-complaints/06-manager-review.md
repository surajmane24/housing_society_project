# F-009 Complaints / helpdesk: Manager review
**Author:** manager · **Date:** 2026-12-26 · **Mode:** C (final sign-off), round 1 · **Build:** `0e30725` (last product code `bbfdb03`)

## Verdict: SIGNED OFF, F-009 DONE
- **175 criteria: 173 met, 2 partly** (AC-3.5 and AC-3.6: camera, gallery and shrinking of a photo on a real phone), 0 not met.
- **Blocking items (ADR-008):** none. 0 Critical or Major defects, 0 Critical or High security findings.
- **Open:** 1 Minor defect (B-074) and 4 Low findings (B-075 to B-077; SEC-2 goes to B-004). Each has a phase (section 4).

**Said openly:**
- **Nothing was tried on a real phone or an emulator** (DC-14, B-007). The phone app is tested with stand-ins only.
- **The load run of 25/26 December stays "not passed".** The run of 26 December, 04:43, passed. Its rule was fixed before it started, but after the first run was seen. The old mark P6 would have been missed again (+32.4 MB, at most +20).
- **The lowest memory values creep up by about 3 MB an hour. The cause is unknown.** It is far below the marks (B-073).
- **Q1 to Q32 are defaults. The product owner has approved none of them** (section 6).
- No server that other people can reach may start yet (section 5).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: the plan row and all six entry conditions, the carry-over as US-1 | Yes | 17 stories, 175 ACs, version 2 after my decision. **Slip:** BR-18 says "any text", the list of AC-11.2 leaves out the place (B-074) |
| Architect | Yes | Yes: all 175 ACs mapped to tasks | Yes | One visibility rule, two answer types, ADR-007, 012, 016 and 017 amended. **Slips:** the first design would have shown the raiser hidden steps through `stateVersion` (corrected before slice 2); two criteria were changed without the business analyst (reviewed since) |
| Developer | Yes: T-1 to T-34, own commits. Stopped at stop rule S1 and reported | Yes | Yes | **Slips:** changed the shared name search of the people module without asking (4.3); one test leaves a wrong time zone behind (B-080). 7 red CI runs on the branch, each explained in the notes |
| Tester | Yes | Yes: 175 rows | Yes | 15 new tests, 8 scenes on his own server, old read receipts made before V26. Says which tests he read and which he only ran |
| Security tester | Yes, AC-1.20 included | Yes | Yes | 5,055 checks of who sees what, 0 wrong; 3 new tests. **Slip:** the fix proposed for SEC-1 leaves out some texts (4.1) |

## 2. Traceability
Test classes per AC: `04-test-report.md` section 1.

| Request point | US | ACs | Tasks | Code / endpoint | Tests (examples) | Result |
|---|---|---|---|---|---|---|
| Carry-over B-063, B-054, B-066, B-068, B-070 | US-1 | 1.1 to 1.20 | T-1 to T-6, T-16, T-34 | `UploadTries`, `UploadTurns`, `PageQueryArgumentResolver`, `MallocArenaCheck`, `useFileUploads`; V24 | `UploadTriesIT`, `PageLimitWalkIT`, `MallocArenaCheckTest`; security report 2 | PASS |
| Raise: category, flat or common area | US-2 | 2.1 to 2.10 | T-8 to T-10, T-25, T-29 | `POST /my-complaints`; S-56 | `ComplaintRaiseIT`, `ComplaintRaiseParallelIT` | PASS |
| Photo | US-3 | 3.1 to 3.15 | T-16, T-18, T-25, T-28, T-29 | `ComplaintPhotos`; `/complaint-photos` | `ComplaintPhotoUploadIT`, `ComplaintPhotoDownloadIT` | PASS, **3.5 and 3.6 partly** (DC-14) |
| Follow my complaints | US-4 | 4.1 to 4.9 | T-9, T-10a, T-14, T-25, T-29 | `GET /my-complaints`; S-55, S-57 | `ComplaintReadIT`, `ComplaintHiddenStepsIT` | PASS |
| Who may see what | US-5 | 5.1 to 5.14 | T-9, T-15, T-17, T-18 | `ComplaintVisibility` | `ComplaintVisibilityTableIT`, `ComplaintIsolationIT` | PASS |
| The committee's list | US-6 | 6.1 to 6.10 | T-9, T-14, T-26, T-30 | `GET /complaints`, `/figures`; S-58 | `ComplaintListIT`, `ComplaintFiguresIT` | PASS |
| Assign to staff | US-7 | 7.1 to 7.6 | T-11, T-26, T-30 | `/assignee`, `/work-given-to` | `ComplaintAssignIT` | PASS (committee members, no staff list: Q5) |
| Open, In progress, Resolved, Closed | US-8, US-9 | 8.1 to 8.9, 9.1 to 9.10 | T-8, T-11, T-12, T-21, T-25, T-26 | `ComplaintStatusPolicy`, `ComplaintClockJob` | `ComplaintStepsIT`, `ComplaintRaiserStepsIT`, `ComplaintAutoCloseIT` | PASS |
| Comments, internal notes | US-10 | 10.1 to 10.11 | T-13, T-17, T-26, T-30 | `/comments`, `/entries` | `ComplaintEntryIT`, `ComplaintTesterIT` | PASS |
| Take a text or photo away | US-11 | 11.1 to 11.6 | T-14, T-17, T-26 | `/removals` | `ComplaintTextRemovalIT`, `ComplaintPhotoRemovalIT` | PASS as written (B-074, B-075) |
| Resident rating | US-12 | 12.1 to 12.7 | T-12, T-14, T-25, T-29 | `/rating` | `ComplaintRatingIT` | PASS |
| SLA reminders | US-13 | 13.1 to 13.14 | T-8, T-11, T-21 | `ComplaintTargets`, `ComplaintTargetTimes` | `ComplaintReminderIT`, `ComplaintWeeklySummaryIT` | PASS |
| Messages, checked per person | US-14 | 14.1 to 14.13 | T-19, T-20, T-23, T-31 | `ComplaintSourceGate` | `ComplaintNotificationIT`, `ComplaintHeldPushIT` | PASS |
| Limits, how long things are kept | US-15 | 15.1 to 15.6 | T-10, T-13, T-22 | `ComplaintLock`, `ComplaintPhotos.expire` | `ComplaintLimitsIT`, `ComplaintPhotoRetentionIT` | PASS |
| Protection, audit, texts | US-16 | 16.1 to 16.10 | T-7, T-15, T-24, T-27 | V25, row-level security, `ComplaintAudit` | `RlsInventoryIT`, `ComplaintPermissionMatrixIT`, `complaints.spec.ts` | PASS |
| 120-minute load test | US-17 | 17.1 to 17.5 | T-32, T-33 | `tools/load-test/` | run of 26 December 04:43 | PASS |

I compared the lists by script: requirements, design and test report hold the same 175 criteria, and all 94 test methods named in the test report exist.

## 3. Evidence I checked myself
**Tests** (ADR-011: the feature's own tests, not the full suite):

| Tests | Result |
|---|---|
| Backend unit tests of the feature and of what it touches | 664 of 664 |
| Backend tests with a real database, 81 classes | **First run 566 of 577: 11 red**, in `NoticeNotificationIT` (4), `NoticeTesterIT` (1), `SourceGateIT` (3), `SourceGatePerPersonIT` (3). These four classes run alone: 29 of 29. Cause below |
| Time tests, run alone (`Complaint*TimingIT`, `NoticeTimingIT`) | 4 of 4 |
| Shared code, chosen files | 122 of 122 |
| Web, chosen files | **First two runs 243 of 244.** I had used Node 22; the project asks for Node 24. With Node 24.24, as in CI: 244 of 244 |
| Phone, chosen files | **First run 175 of 181**, at the same time as the backend tests. Again without them: 181 of 181. I did not keep the full output of the first run; the one failure I saw was the login screen in `navigation.test.tsx` |

**Cause of the 11 red tests (B-080):** `ComplaintWeeklySummaryIT` switches the whole test process to UTC. If a database connection is opened in that time, it stays on UTC, and later tests write times that are 5:30 hours off: a push held until 07:00 was held until 12:30. I showed it in a copy: with a connection opened in that time, the tests after it fail in the same way; when the connections are given back, all 13 pass. It is not a fault of a running server, because its time zone never changes. CI runs in UTC and cannot see it.

**CI:** run 51895432894 on `0e30725`, all three jobs green. Run 51892697258 on `ab0c8e4` green at the second attempt; the first ended on a Maven download answered 429, before any test. The 7 red runs of the branch each have a cause that the notes explain. I ran no browser test, no server and no load test myself.

**Load run, worked out again from the raw samples with a new script:** 1,416 samples, highest 1,363.4 MB, no out-of-memory stop, slope +1.54 with a standard error of 4.64, so G1 is +10.8 (at most +20); G2 is +6.1 (at most +15); minutes 60 to 120 alone +16.9. No answer 500, no `OutOfMemoryError` in 1,528,041 lines. The same figures as the developer and the tester. The highest value would also have met the limit of the smaller server of the first run (1,405.8 MB).

**Read:**
- the visibility rule, all 25 complaint endpoints with their permission, photos, removals, the view of the raiser, the steps of the committee, the clock, the check of waiting pushes;
- upload tries and turns, all changes to shared code and to notices;
- V26; V24 and V25 are the same as `design-sql/`;
- the removed lines of the changed older tests: turned round on purpose, or made safe against chance. No check was loosened and no test switched off.

**Seen:** 4 screenshots of the tester's run (390 px Marathi, English and Hindi, 1280 px English): no raw key, nothing cut off. The registry has a row for everything I looked for.

## 4. Open items and decisions
### 4.1 The four new backlog items and SEC-2
| Item | Decision | Reason |
|---|---|---|
| **B-074** place cannot be taken away | **Minor, Phase 1 phase-end fix round**, before the first real society | AC-11.2 is met as written, so it is a gap between two lines of the requirements. The business analyst adds the place to AC-11.2; the developer adds `PLACE`, plus a short hint beside the reason field (the reason is kept for good) |
| **B-075** hash stays after a removal | **Low, same round and same task as B-074.** The scope is wider than reported | Found while reading: the hashes of the rating (also when it is given with "Yes, it is solved"), of a resolution note, of the reasons and of "Work given to" hold their text too. The fix covers every row whose hash was made from the removed text; a test goes through all kinds of text |
| **B-076** a handler can fill an Inbox | **Low, same round, with B-067.** Default 10 steps that send a message per complaint and hour | Trusted role, in the audit log, pushes are limited already |
| **B-077** limit texts show that notes exist | **Low, same round** | A new wording takes away the number, not the hint itself: a refusal with 1 visible photo still says something. That rest is accepted |
| **SEC-2** two accounts slow down uploads | **Low, added to B-004** | Others waited 3 to 5 seconds, 1 upload of 14 was refused. To be looked at again with the general request limits |

### 4.2 Closed
| Item | Evidence |
|---|---|
| **B-063, B-054, B-066** | Tried on a running server by the security tester (report section 2) |
| **B-068** | A failed file stays in the list, web and phone. F-007 AC-1.8 and AC-2.12 and F-008 AC-1.13 and AC-3.8 are now met |
| **B-070, B-071** | Release notes and load tool are in the repository; the read receipts compare versions (V26), also right with old rows |
| **B-064** | **Closed for complaints.** Notices still ask only whether the notice is live, not the person. That stays accepted: every reader of the notice had the same title in the Inbox already |

### 4.3 Points of design 0.8 and shared code
| Point | Judgement |
|---|---|
| ADR-007: two upload addresses show `PROFILE_OWN`, the service decides | **Accepted.** I read the check: it comes before the file is looked at. 12 kinds of person were tried live. A third address of this kind needs its own line in the ADR |
| Shared code changed in slice 2 (name search, also used by the message log) | **Accepted**, same results, tested by the tester. Next time ask first |
| Files above 5 MB are no counted try | Accepted (decided 2026-12-26), rest in B-004 |
| "1 complaints are past …", an operator is not warned | B-072 and B-073, unchanged. The wording of a refused photo that names a PDF (tester's O-3) joins B-072 |
| All other deviations A-4 to A-11 | Accepted; none gives anybody more access |

### 4.4 CI and tests
| Point | Decision |
|---|---|
| **O-1** The backend job may take 20 minutes. Of the 24 green runs I looked at, 9 took more than 15 and the longest 17.6 | **New B-078, first developer task of F-011:** limit 30 minutes, as the browser job has, and look at splitting the job. Not changed now, because no run was stopped by it |
| Maven Central answered 429 once | Part of B-078: try the download again. No test ran in that attempt, so it says nothing about the product |
| **O-2** `packages/shared/i18n/keys.test.ts` close to 5 seconds on a busy computer | **New B-079, Low, same task:** the test builds the list of all keys again for every key; build it once. Do not raise the time limit |
| My 11 red tests (section 3) | **New B-080, Low, same task.** A fault of a test, not of the product; it does not block. The build is not changed now |

## 5. What must be done before a server, and before the first real society
| Item | State today |
|---|---|
| **Before any server that other people can reach** | |
| B-054, B-063, B-066 | Done with this feature, in force after the merge |
| B-004 with B-017, B-028, B-030 and B-045 (proxy, request limits, database owner, mail limits) | **Open.** No server definition exists in the repository |
| B-062 (5,000 opening balances take 224 seconds) | **Open**, phase-end fix round |
| B-073 (warning for memory and for a failing complaint job) | **Open**, with B-004; more important because of the creeping memory |
| F-025 (login codes by SMS) | **Open.** Without it a strict server does not start; DLT registration not started |
| **Before the first real society, in addition** | |
| B-065 (virus scan of PDFs) | **Open.** Until then residents attach JPEG and PNG only |
| B-067, B-074, B-075, B-076 | **Open**, phase-end fix round |
| B-010 (invite of the first admin) | **Open**, with F-025 |
| Defaults of F-006 to F-009, Hindi and Marathi texts (B-024) | **Not reviewed** by the product owner |
| **Before any mobile release** | B-007 with DC-14 and the older phone checks: **not run** |

## 6. For the product owner: defaults to review
All 32 are "default applied", **none is approved**. With F-006 (13), F-007 (19) and F-008 (25) that makes 89. Look at these first:

| # | Built as |
|---|---|
| **Q1** | **Only the person who raised a complaint sees it, nobody else of the flat, not even the owner of a rented flat** |
| **Q2** | **Society Admin and every Committee member read all complaints with name and flat, also a complaint about one of them. The Treasurer reads none** |
| **Q5** | **"Assign" means a committee member. The worker is only a text, seen by the committee** |
| **Q6** | **The resident closes. Without an answer a complaint closes by itself after 7 days; "not solved" at most 2 times** |
| **Q9** | **Target times: answer in 4 or 12 helpdesk hours, solve in 2, 3, 7 or 15 days, by category** |
| **Q16** | **Texts are kept, photos are deleted 12 months after closing** |
| **Q17** | **The committee can take away a resident's text or photo, with a reason** |
| Q3, Q7, Q10 | Residents do not see complaints of others, names of committee people or target times |
| Q12 | Inbox and push, no e-mail; a message never holds the title or a text |
| Q15 | 5 new complaints in 24 hours, 10 not closed |
| Q18, Q32 | The phone has everything for residents; for the committee "Reopen", "Work given to", the category and taking a text away are web only |
| Q22 | Hindi and Marathi texts are drafts |

The full list is in `01-requirements.md` section 10. **New (B-076):** how many steps with a message per complaint and hour? Default 10. **Still open from before:** B-052, B-060, the number of B-067 (default 20). A change after this sign-off is a change request.

## 7. Fix list
None. Nothing is sent back.

## 8. Plan update
Status **Done** · B-054, B-063, B-064, B-066, B-068, B-070 and B-071 closed · B-074 to B-077 planned · B-078 to B-080 added · SEC-2 added to B-004 · Phase 1 phase-end checks extended, none marked as passed · risks updated.

**Next feature: F-011 Advertisements**, the next one in the plan; F-008 is Done. F-012 follows (it needs this feature merged). Entry conditions of F-011, also in the plan:
1. The pull request of F-009 is merged.
2. First developer task: B-078 to B-080.
3. Pictures through `FileStorageService`, JPEG and PNG only, no PDF; the picture is read through `UploadBytes.read`.
4. The link of an advertisement is `https` only and is opened outside HSP; the design says how a resident sees where it leads. No tracking of residents unless the product owner asks for it.
5. The new upload address gets a line in the load tool. The 120-minute run is repeated only if the upload path, its limits or the number of pictures at a time change.
6. No message to residents by default; if one is wanted, through F-010 with its own category that people can switch off.

**Raw files no longer needed after this sign-off** (nothing was deleted): in `C:\Users\suraj.mane\AppData\Local\Temp\claude\s\990314158383\scratchpad\` the folders `f9s7`, `f9t`, `sec9`, `mgr` and `mgr9`. The record of both runs is in `03-dev-notes.md` sections 66 and 77; without `f9s7` nobody can work it out again.

The pull request is opened after the last push of this review: `gh pr list --head feature/F-009-complaints`.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request of F-009), then `business-analyst` for F-011 |
| **Feature** | F-011 Advertisements, folder `docs/features/F-011-advertisements/` (the business analyst creates it) |
| **Branch** | `feature/F-011-advertisements` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge the pull request `feature/F-009-complaints` → `housing_society_1` |
| **Command** | After the merge: `/feature F-011` (→ business-analyst) |
| **Waiting on you** | 1. Merge the pull request (only this blocks F-011). 2. Review the defaults of F-009 (first Q1, Q2, Q5, Q6, Q9, Q16, Q17), then of F-008, F-007 and F-006. 3. Decide B-052, B-060 and the numbers of B-067 (default 20) and B-076 (default 10). 4. Read the Hindi and Marathi drafts. Points 2 to 4 are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-011 Advertisements** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-011 with its entry conditions, backlog B-065, B-078 to B-080) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-008-notices-news/01-requirements.md` (model) → `docs/features/F-009-complaints/06-manager-review.md` → the latest note in `docs/features/F-009-complaints/HANDOFF.md` (manager → product owner, 2026-12-26).
> 2. Run `git fetch origin`, then `git switch -c feature/F-011-advertisements origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: the pull request of F-009 is merged, F-008 and F-009 are Done and F-011 is Not started in the plan, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-011 → deliver `docs/features/F-011-advertisements/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: picture, link, validity period and placement of an advertisement; who writes it and who sees it; where it appears in the feed and in the app; the first story is the carry-over B-078 to B-080. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `PlainText`, `ListPage`, `ListScreen`, the visibility and expiry pattern of notices. Watch out: JPEG and PNG only; links `https` only and shown honestly; no tracking of residents; no message to residents by default; nothing can be tried on a real phone now; give every open question a safe default, and call no default approved.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
