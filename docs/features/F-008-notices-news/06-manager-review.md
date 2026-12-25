# F-008 Notices & news: Manager review
**Author:** manager · **Date:** 2026-12-25 · **Mode:** C (final sign-off), round 1 · **Build:** `40613c2` (last product code `39c8954`)

## Verdict: SIGNED OFF, F-008 DONE
- **ACs:** 126 of 129 pass, 3 are partial, 0 fail. AC-1.13 and AC-3.8 are partial through one Minor defect (BUG-1); AC-9.7 is partial because no phone was used (DC-13). AC-1.4, which the tester left open, passed in the security tester's load test.
- **Blocking items (ADR-008):** none. 0 Critical or Major defects, 0 Critical or High security findings.
- **Open:** 3 Medium (SEC-1, SEC-2, B-065), 1 Low (SEC-3), 2 further Minor defects (BUG-1, BUG-2). Each has a backlog number and a phase (section 4).
- **No server that other people can reach** may start before B-054, B-062, B-063 and B-066 are done, besides the older conditions (B-004).
- **Not done:** nothing ran on a real phone (DC-13) and no real push was sent (DC-10). They do not count as passed.
- **Not confirmed:** Q1 to Q25 are built on defaults the product owner has not reviewed (section 6).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: every part of the plan row, with the carry-over B-056, B-051 and B-058 as US-1 | Yes | 13 stories, 129 ACs, 20 questions with defaults. Said clearly that residents open files for the first time |
| Architect | Yes | Yes: 129 ACs mapped, D-1 to D-10, C-1 to C-7 | Yes | Found that B-051 was wider than recorded. **Slips:** "only the last pass" blurs a progressive picture (5.2 point 3); the hook was designed to drop failed files on a new choice (6.1), which became BUG-1 |
| Developer | Yes: 23 tasks, one or more commits each. Stopped at my stop rule for T-23 and reported, as asked | Yes | Yes, except one registry gap (section 3) | Found and corrected an own fault of slice 3 (read line). Wrote down the load runs that did not count, too |
| Tester | Yes | Yes: 129 rows | Yes | 9 server and 4 browser tests of his own. No old test changed. Found BUG-1 to BUG-3 |
| Security tester | Yes: gate G-1 and the final run | Yes, for the scope of ADR-011 | Yes | 314 access checks on a running server. Proved B-063. Load test with both addresses. **Slip:** did not notice, like the tester, that BUG-3 is already in the backlog as B-054 |

## 2. Traceability
Test classes per AC are in `04-test-report.md` section 1.

| Request point | US | AC | Task | Code / endpoint | Tests | Result |
|---|---|---|---|---|---|---|
| Carry-over: safe pictures (B-056) | US-1 | 1.1 to 1.7 | T-1, T-2, T-23 | `ImageHeader`, `ImageCleaner`, `UploadBytes`, `MallocArenaCheck` | `ImageCleanerTest`, `ImageHeaderTest`, `UploadBytesTest`, load test | PASS |
| Carry-over: safe lists (B-051) | US-1 | 1.8 to 1.12 | T-3 | `RequestListGuard`, `@NoNullElements` | `HeavyListRequestIT`, `RequestListRulesTest` | PASS |
| Carry-over: an honest "Save" (B-058), gate G-1 | US-1 | 1.13 to 1.18 | T-4, T-20 | `useFileUploads.confirmSave` | `useFileUploads.test`, `expenses-tester.spec` | PASS, **1.13 partial** (BUG-1) |
| Write a notice | US-2 | 2.1 to 2.8 | T-5 to T-7, T-16 | `NoticeCommandService`, `NoticeRules`; `POST /notices`, `PUT`, `DELETE`; S-53 | `NoticeDraftIT`, `NoticeRulesTest` | PASS |
| Pictures and PDF | US-3 | 3.1 to 3.11 | T-19 to T-21 | `NoticeFiles`; `/notice-files`, `/notices/{id}/files/{fileId}` | `NoticeFilesIT`, `notices.spec` | PASS, **3.8 partial** (BUG-1) |
| Publish, Urgent | US-4 | 4.1 to 4.10 | T-8, T-16 | `/notices/{id}/publish`, `/notices/audience` | `NoticePublishIT`, `NoticeConcurrencyIT` | PASS |
| Pin and last day | US-5 | 5.1 to 5.9 | T-8, T-15 | `/pin`, `/unpin`; `Notice.stateOn` | `NoticePinExpiryIT` | PASS |
| Correct or withdraw | US-6 | 6.1 to 6.8 | T-8, T-15 | `PUT /notices/{id}`, `/withdraw` | `NoticeChangeWithdrawIT` | PASS |
| The committee's list | US-7 | 7.1 to 7.6 | T-7, T-16, T-18 | `GET /all-notices`; S-52 | `NoticeListIT`, `NoticeTimingIT` | PASS |
| News feed for residents | US-8 | 8.1 to 8.9 | T-9, T-15, T-18 | `GET /notices`; S-50 | `NoticeFeedIT`, `NoticeTimingIT` | PASS |
| Read a notice | US-9 | 9.1 to 9.10 | T-9, T-15, T-18, T-21 | `GET /notices/{id}`; S-51 | `NoticeDetailsIT`, screen tests | PASS, **9.7 partial** (DC-13) |
| Who may see what | US-10 | 10.1 to 10.11 | T-9, T-13, T-19 | `NoticeVisibility`, `NoticeReaders` | `NoticeVisibilityMatrixIT`, `NoticeIsolationIT` | PASS |
| Read receipts | US-11 | 11.1 to 11.10 | T-12, T-17 | `NoticeReadService`; `/notices/{id}/reads`; S-54 | `NoticeReadReceiptIT` | PASS |
| Messages | US-12 | 12.1 to 12.10 | T-10, T-11 | `NoticeNotifications`, `NotificationSourceGate` | `NoticeNotificationIT`, `SourceGateIT` | PASS |
| Protection, audit, texts | US-13 | 13.1 to 13.9 | T-5, T-13 | V23, row-level security, `NoticeAudit` | `NoticeSchemaIT`, `RlsInventoryIT`, `NoticePermissionMatrixIT`, `NoticeLogIT` | PASS |

## 3. Evidence I checked myself
**Tests (ADR-011: the feature's own tests, not the full suite), in separate copies with their own containers, all in the first run:**

| Tests | Files | Run | Failed |
|---|---|---|---|
| Backend unit: notice, storage, uploads, request lists, texts, permissions, build rules | 21 | 467 | 0 |
| Backend integration: notice, storage, lists, message gate, isolation, expense files, flat import | 38 | 372 | 0 |
| `NoticeTimingIT`, alone | 1 | 1 | 0 |
| Shared | 20 | 431 | 0 |
| Web | 24 | 202 | 0 |
| Phone | 13 | 86 | 0 |

- **6,000 readers, 2,000 notices:** publish 0.7 s, all Inbox items after 3.5 s (limit 60 s), slowest list 0.8 s (limit 3 s).
- **CI:** run 51702311905 on `267b32e` and run 51710630492 on `40613c2`, all three jobs green, browser tests included. I ran no browser test, no server and no load test myself.
- **Load test, worked out again from the raw samples of both runs:** the figures of both reports are right (section 4.3).
- **SEC-2 seen in my own test log:** one request with the very large page number wrote about 40 KB (the security tester measured 28 KB on a server).

**Read:** the write path, the one visibility rule, files, read receipts and the message gate of notices; the upload helper; the page parameters; the start check; the upload hook of the web; the permissions of all 17 endpoints; V23, which is the same as `design-sql/`; the removed lines of every changed old test. No check was removed or loosened, and no test was switched off. Four screenshots seen (390 px Marathi, Hindi and English; 1280 px English): no raw key, nothing cut off.

**Registry:** the table row for V23 (`notice`, `notice_read`) was missing; I added it. Everything else I looked for is there.

## 4. Open items and decisions
### 4.1 Security findings
| Finding | Decision | Reason |
|---|---|---|
| **SEC-1** (B-063): refused pictures do not count towards 60 uploads an hour | **Medium confirmed. First developer task of F-009**, before the first upload address for residents exists | Proven on a server: 9 of 13 uploads of another person refused. Today only three trusted roles can do it; with residents it would be High |
| **SEC-2** (= BUG-3, = **B-054** since F-006): log flood through a very large page number | **B-054 raised from Low to Medium and moved forward: first developer task of F-009** | Every resident can do it today, without a limit. The fix is one check in `PageQueryArgumentResolver`, so waiting for the phase-end round saves nothing. The offset (page × size) must stay below 2,147,483,647 for every list |
| **SEC-3**: no limit for normal notices | **Low, new B-067: Phase 1 phase-end fix round**, before the first real society | Trusted role, recorded, pushes are limited already. The number is a product decision: **default 20 published notices per society in 24 hours**, counted under `NoticeLock` like Urgent |
| **B-065**: PDFs are not scanned | **Medium, plan unchanged:** before the first real society, at the latest with F-025 | **New condition for F-009:** residents attach JPEG and PNG only, no PDF, while B-065 is open |

### 4.2 Defects
| Defect | Decision | Reason |
|---|---|---|
| **BUG-1**: a failed file leaves the list without a word when another file is chosen | **Minor, new B-068: first developer task of F-009.** A failed or refused file stays in the list until the person removes it or chooses a file with the same name again | F-009 uses the same hook, and a complaint without its photo is worse than an expense without its bill |
| **BUG-2**: order of files after a change | **Minor, new B-069: Phase 1 phase-end fix round.** The saved order becomes the order of the list the form sends | Nothing is lost; only the numbers of the files differ |
| **B-058** | **Closed.** What it asked for works and is tested (AC-1.14 to AC-1.17); the rest is B-068 | F-007 AC-1.8 and AC-2.12 stay partial until B-068, for the same reason as AC-1.13 |

### 4.3 The load test and B-061
**B-061 is closed.** The cause is known and gone, a build rule keeps it away, and the server passed all five marks twice: 60 minutes, 3,059 and 3,126 pictures, no stop, no HTTP 500. Two limits stay: only `-Xmx512m` was measured, and without `MALLOC_ARENA_MAX=2` the server still stops (B-066).

**P4 passed by 2.2 MB only.** I worked out the trend from minute 20 to the end from the raw samples of all three full runs:

| Run | P4 (at most +15 MB) | Trend from minute 20 |
|---|---|---|
| Developer, second start (not counted as the pass) | −46 MB | −16 MB an hour |
| Developer, third start | +8.7 MB | −13 MB an hour |
| Security tester, both addresses | +12.8 MB | **+62 MB an hour** |

Two of three runs do not grow, so I agree with "noise". But the run with both addresses does grow, and 60 minutes cannot decide it. It does not block: the mark was set in advance and is met, 252 MB were left at the highest point, and 3,126 pictures an hour need more than 50 accounts at their limit.

**So F-009 repeats the test before its handoff to the tester, with these rules:**
1. **120 minutes**, not 60. Marks P1 to P5 of `HANDOFF.md` 2026-12-24 14:13, and in addition: median of minutes 110 to 120 at most 20 MB above that of minutes 50 to 60.
2. Uploads to all three addresses: expenses, notices and complaints, the last one as residents. Memory as the README states it then.
3. Record Java's direct memory at the start and at the end. Keep the complete server log.
4. After B-063 refused pictures count too, so the tool needs more accounts or older rows; otherwise it measures 429 answers.
5. Correct the sixth reading address of the tool (`/me/notifications` does not exist).
6. The tool is not in the repository, only in a temporary folder. The developer puts it into the repository first (B-070).

If a mark is missed, fallback F1, F2 and the stop rule of the same note apply.

### 4.4 Start without `MALLOC_ARENA_MAX=2`: refuse
**Decided: the server refuses to start; new B-066, Medium, first developer task of F-009.** Until then it only warns.
- **Why:** without the variable the server was stopped after about 40 seconds of uploads, for all societies. A line in the log is easily missed; a server that does not start is not. Other weak settings are refused the same way.
- **Where it applies:** strict profiles on Linux, when the variable is missing, not a number or above 2. Not for `local`, `test` and `dev`, not on Windows or macOS, and not for the operator commands (`hsp.command`).
- **When:** not in F-008, because no server is in use and the change would need a new test and security round. It must be there before residents upload and before B-004.
- This note is the approval for a dated remark in ADR-017.

### 4.5 Deviations: all accepted
| Where | Judgement |
|---|---|
| **Slice 1** (notes 10.6, 1 to 9) | None gives anybody more access. 1: one source for both visibility rules is better than the design. 7: a withdrawn or expired notice cannot be unpinned, as AC-5.8 makes it needless |
| **Slice 2** (11.5, 1 to 7) | 1: when the gate fails, nothing is sent without an answer; the push can be lost after three tries, the Inbox item stays. 4: the Treasurer shows as "Committee" in the receipts. 6: the flat labels are read in two queries; same result, four seconds faster for a large society |
| **Slice 4** (14.4) | **`FileStorageService.countsByKind`: accepted.** One query for a page, and `countsOf` now uses it. `fileIds` missing in a change takes all files away: accepted, as for expenses; every client must send the list |
| **Changed old tests** (14.5) | **Accepted.** I read the removed lines: new cases, helpers that moved, numbers that follow from new tables and permissions, and the tests US-1 turns round on purpose |
| B-048 (tenant link of a deleted tenancy) | Was planned for the next feature that changes the flat module. F-008 changed one method there and did not do it: B-048 goes to the Phase 1 phase-end fix round, its latest date |

### 4.6 Backlog
| ID | Item | Rating | Phase |
|---|---|---|---|
| B-051, B-056, B-061 | Heavy lists, crafted pictures, memory under continuous uploads | – | **Closed** |
| B-058 | "Save" after a failed upload | – | **Closed**, rest is B-068 |
| B-063 | SEC-1 | Medium | Phase 1, first developer task of F-009 |
| B-054 | SEC-2 / BUG-3 | **Medium** (was Low) | Phase 1, first developer task of F-009 (was phase-end) |
| B-066 (new) | Refuse to start without `MALLOC_ARENA_MAX=2` | Medium | Phase 1, first developer task of F-009 |
| B-068 (new) | BUG-1 | Minor | Phase 1, first developer task of F-009 |
| B-070 (new) | README release notes for F-007 and F-008 (V21 to V23, storage settings, memory); the load test tool in the repository | Low | Phase 1, first developer task of F-009 |
| B-067 (new) | SEC-3 | Low | Phase 1 phase-end fix round |
| B-069 (new) | BUG-2 | Minor | Phase 1 phase-end fix round |
| B-062, B-064, B-065 | Opening balances, held push, virus scan | Medium, Low, Medium | Unchanged |

## 5. Fix list
None. Nothing is sent back.

## 6. For the product owner: defaults to review
All 25 are **"default applied, product owner to review"**, not approved. The defaults of F-006 (Q1 to Q13) and F-007 (Q1 to Q19) are also still open.

| # | Built as |
|---|---|
| **Q7** | **A PDF is not scanned for viruses, and every resident can download it. Only managers upload, both sides are warned, a file can be taken away at once** |
| **Q13** | **Society Admin and Committee member see by name who has read a notice. Nobody else sees anything about it** |
| **Q12** | **Opening a notice counts as reading; the notice tells people so** |
| **Q3** | **Every notice is for the whole society; no wing or owner-only notice** |
| **Q11** | **A published notice can be changed; no second message; it shows "Updated"** |
| **Q2** | **Society Admin and Committee member write and publish; the Treasurer only reads** |
| Q1, Q4 | One kind of post, fixed list of 9 categories |
| Q5 | Plain text, no links |
| Q6 | JPEG, PNG, PDF; up to 5 files of 5 MB |
| Q8 | Drafts yes, publishing at a set time no |
| Q9, Q10 | Optional last day; at most 3 pinned |
| Q14 | New residents see all live notices; who moved out sees nothing |
| Q15 | Inbox and push, no e-mail |
| Q16, Q25 | At most 3 Urgent notices in 24 hours; a withdrawn one still counts |
| Q17 | On the phone reading only; writing on the web |
| Q18 | Residents read "From the committee of …", no name |
| Q19 | Nothing is deleted by itself |
| Q20 | Hindi and Marathi texts are drafts (B-024) |
| Q21 | The question before publishing shows the people who get the message, without the publisher |
| Q22 | A draft does not remember "Pin to the top" |
| Q23 | An expired notice can be corrected without going live again |
| Q24 | The committee's own reading counts |

**New (B-067):** how many normal notices may a society publish in 24 hours? Default 20.
**Still open from before:** B-052 (F-006: does a tenant see the breakdown of a late fee from before he moved in?) and B-060 (F-007: one Society Admin can switch the approval off for his own expense).

A change after this sign-off is a change request.

## 7. Plan update
Status set to **Done** · B-051, B-056, B-058, B-061 closed; B-054 raised and moved; B-063 confirmed; B-066 to B-070 added · F-009 entry conditions rewritten · Phase 1 phase-end checks extended, none marked as passed · risks updated · next feature: **F-009 Complaints / helpdesk**, after the pull request is merged. Its dependencies F-003 and F-010 are Done.

Pull request: https://github.com/surajmane24/housing_society_project/pull/26

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #26), then `business-analyst` for F-009 |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` (the BA creates it) |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge pull request #26, so that F-009 starts from a main branch with notices, migration V23 and the corrected upload code |
| **Command** | After the merge: `/feature F-009` (→ business-analyst) |
| **Waiting on you** | 1. Merge https://github.com/surajmane24/housing_society_project/pull/26. 2. Review the defaults of F-008 (Q1 to Q25, first Q7: PDFs without a virus scan, then Q13, Q12, Q3, Q11, Q2), of F-007 (Q1 to Q19) and of F-006 (Q1 to Q13). 3. Decide B-052, B-060 and the number of normal notices in 24 hours (B-067, default 20). 4. Read the Hindi and Marathi drafts. Only point 1 blocks F-009; the others are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-009 Complaints / helpdesk** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-009 with its entry conditions, backlog B-054, B-063 to B-068, B-070, Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-010-notification-service/01-requirements.md` (section 1a, row F-009) → `docs/features/F-008-notices-news/06-manager-review.md` → the latest note in `docs/features/F-008-notices-news/HANDOFF.md` (manager → product owner, 2026-12-25).
> 2. Run `git fetch origin`, then `git switch -c feature/F-009-complaints origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #26 is merged, F-008 is Done and F-009 is Not started in the plan, F-003 and F-010 are Done, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-009 → deliver `docs/features/F-009-complaints/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: raising a complaint with a photo, status flow, comments, assignment, rating, SLA reminders; exactly who may see which complaint and its photos; and the carry-over as the first story, in this order: B-063 (refused pictures count), B-054 (page numbers), B-066 (refuse to start without `MALLOC_ARENA_MAX=2`), B-068 (failed files stay in the list), B-070 (README, load test tool). Reuse: `FileStorageService`, `useFileUploads`, `StoredFile`, `AuthImage`, `NotificationService`, `NotificationSourceGate`, `ListPage`, `ListScreen`. Watch out: residents upload for the first time, JPEG and PNG only, no PDF while B-065 is open; the phone has no photo chooser yet; the 120-minute load test before the tester is an acceptance criterion; give every open question a default.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
