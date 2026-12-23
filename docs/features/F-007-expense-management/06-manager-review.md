# F-007 Expense management: Manager review
**Author:** manager · **Date:** 2026-12-24 · **Mode:** C (final sign-off), round 1 · **Build:** `39bf9cd` (last code `2c2810d`)

## Verdict: SIGNED OFF, F-007 DONE
- **ACs:** 72 of 77 pass, 5 are partial with a Minor defect (AC-1.8, 1.9, 2.12, 4.5, 6.3), 0 fail. My ruling on BUG-3 settles AC-1.9 (4.2); the other four stay partial until B-057 and B-058.
- **Blocking items (ADR-008):** none. 0 Critical or Major defects, 0 Critical or High security findings.
- **Open:** 1 Medium (SEC-1), 1 Low (SEC-2), 3 Minor defects. Each has a backlog item and a date (section 4).
- **SEC-1 is not fixed.** It must be fixed before F-009 or any other upload by residents, and before any server that other people can reach.
- **Not done:** nothing ran on a real phone (DC-12), and real push was not tried (DC-10). They do not count as passed.
- **Not confirmed:** Q1 to Q19 are built on defaults the product owner has not reviewed (section 6).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: every part of the plan row (requirements 12) | Yes | 9 stories, 77 ACs. **Slip:** AC-1.9 and BR-16 contradict each other about the vendor |
| Architect | Yes | Yes: 77 ACs, D-1 to D-8, C-1 to C-6, twelve traps | Yes | ADR-017; storage and both migrations tried for real. **Slips:** the memory of large pictures was measured on one kind of JPEG only, which led to SEC-1; two CHECKs of V21 and two of V22 let NULL in, found by the developer |
| Developer | Yes: 21 tasks, one commit each | Yes, but four rows marked ✅ were not complete (AC-1.8, 2.12, 4.5, 6.3) | Yes: registry has 25 new rows | Nothing changed inside `com.hsp.notification`; web content security policy unchanged. Reported all deviations |
| Tester | Yes | Yes: 77 rows | Yes | Found the four partial ACs. Broke BR-4 in a copy to prove that the tests can fail. No test of the developer changed |
| Security tester | Yes | Yes, for the scope of ADR-011 | Yes | Found SEC-1 by going beyond the design's own test case. No test recorded for SEC-1 in the repository, so B-056 must bring one |

## 2. Traceability
Test classes per AC are in `04-test-report.md` section 1.

| Request point | US | AC | Task | Code / endpoint | Tests | Result |
|---|---|---|---|---|---|---|
| Enter an expense: date, category, vendor, amount | US-1 | 1.1 to 1.9 | T-B1 to T-B3, T-B6, T-B7 | `ExpenseRules`, `ExpenseCommandService.create`; `POST /expenses`; S-46 | `ExpenseRulesTest`, `ExpenseCreateIT`, `ExpenseConcurrencyIT`, `ExpenseFormScreen.test` | PASS, **1.8 partial** (BUG-2), **1.9 partial** (BUG-3, ruling 4.2) |
| Bill photo or PDF, protected | US-2 | 2.1 to 2.13 | T-A0 to T-A6, T-B3, T-B7, T-B8 | `FileStorageService`, `ImageCleaner`, `FilePurgeJob`; `/expense-files`, `/expenses/{id}/files/{fileId}` | `ImageCleanerTest`, `FileStorage*IT`, `FilePurgeJobIT`, `ExpenseFilesIT` | PASS, **2.12 partial** (BUG-2) |
| Find and open expenses | US-3 | 3.1 to 3.7 | T-B4, T-B7, T-B8 | `ExpenseQueryService`; `GET /expenses`, `/{id}`; S-45, S-47 | `ExpenseListIT`, `ExpenseTimingIT`, screen tests | PASS |
| Change and cancel | US-4 | 4.1 to 4.9 | T-B2, T-B3 | `ExpenseStatusPolicy`, `ExpenseLock`; `PUT /{id}`, `/{id}/cancel` | `ExpenseStatusPolicyTest`, `ExpenseChangeIT`, `ExpenseCancelIT` | PASS, **4.5 partial** (BUG-1) |
| Approval is optional | US-5 | 5.1 to 5.5 | T-C1 | `ExpenseSettingsService`; `/expense-settings`; S-49 | `ExpenseSettingsIT`, `ExpenseSettingsScreen.test` | PASS |
| Approval by a second person | US-6 | 6.1 to 6.9 | T-C2, T-C4 | `mayDecide` and two database CHECKs; `/{id}/approve`, `/reject` | `ExpenseApprovalIT`, `ExpenseApprovalConcurrencyIT`, `ExpenseSchemaIT` | PASS, **6.3 partial** (BUG-1) |
| Monthly summary | US-7 | 7.1 to 7.8 | T-B4, T-B7 | `ExpenseFigures`; `GET /expense-summary`; S-48 | `ExpenseSummaryIT`, `ExpenseSummaryScreen.test` | PASS |
| Messages about approval | US-8 | 8.1 to 8.7 | T-C3 | `ExpenseNotifications`, `ExpenseNotificationAudience` | `ExpenseNotificationsIT`, `ExpenseWordingParityTest` | PASS |
| Protection, audit, isolation | US-9 | 9.1 to 9.10 | T-A1, T-A2, T-B5 | V21, V22, row-level security, `RequestBodyLimit`, start-up checks | `RlsInventoryIT`, `ExpenseIsolationIT`, `ExpensePermissionMatrixIT`, `ExpenseAuditIT`, `StartupSettingsGuardTest` | PASS |

## 3. Evidence I checked myself
**Tests (ADR-011: the feature's own tests, not the full suite), in separate copies with their own containers:**

| Tests | Files | Run | Failed |
|---|---|---|---|
| Backend unit: expense, storage, changed shared pieces, build rules | 18 | 357 | 0 |
| Backend integration: the same, with receipts, bill PDFs and payments | 35 | 253 | 0 |
| `ExpenseTimingIT`, alone | 1 | 1 | 0 |
| Shared | 14 | 190 | 0 |
| Web | 24 | 171 | 0 |
| Mobile | 15 | 105 | 0 (second run) |

- **The first mobile run had 1 failure:** `MyBillsScreen.test.tsx` ran into its 15-second limit. The file took 118 s in a copy with an empty compile cache; F-007 does not change it. Alone it passed (8 of 8), then the whole group passed (105 of 105). Nothing was changed in between.
- **10,000 expenses:** slowest answer 120 ms (limit 3 s).
- **CI:** run `51427039929` on the last code push `2c2810d` and run `51437629567` on `39bf9cd`, all three jobs green, browser tests included. I did not run browser tests myself.

**Read:** the write path, status policy, rules, settings, figures, audit and messages of expenses; the file store with its purge job, start check and picture cleaning; V21 and V22 against `design-sql/`; the form and upload code of the web; `saveOrShareFile`; the removed lines of every changed old test. No check was removed or loosened. Three screenshots seen (390 px English, 1280 px Marathi and English): no raw key, nothing cut off.

**SEC-1 measured again** with my own program around the unchanged `ImageCleaner`, in a container (section 4.1).

## 4. Open items and decisions
### 4.1 SEC-1 (B-056): Medium confirmed, not fixed
A few small pictures, made for the purpose, can use up the memory of the server or keep a processor core busy. All pictures below are within the 50-megapixel limit.

| Picture | Memory of the process at its peak | Time |
|---|---|---|
| The kind the design measured (4:2:0), one / two at once | 265 MB / 462 MB | 1.0 s |
| Full colour detail (4:4:4), one / two at once | 409 MB / 756 MB | 1.2 s |
| 200 passes / 1,000 passes (2 KB / 10 KB file) | 165 MB / 164 MB | 9.6 s / 42.9 s |

- The program itself starts at about 55 MB. Two full-colour pictures need 294 MB more than two of the usual kind. This supports the finding of the security tester, who saw the whole server stopped in a 1 GB container. I did not repeat that stop.
- **Time grows with the number of passes, and nothing limits that number.** Calculated, not tried: a file near 5 MB could occupy one of the two picture places for hours. So the limit on passes is a required part of the fix, not an option.
- **Why not High:** only a Society Admin or Treasurer can upload; nothing is read or changed; no server exists that other people can reach. CVSS 3.1 for a privileged user is 4.9 (Medium). F-003/SEC-5 was the same kind and also Medium.
- **Why it has a hard date:** all societies share one server, and with uploads by residents I would rate it High.
- **Date:** B-056 is the first developer task of **F-008**, the next feature that stores files. **Limits that hold in any case: before F-009 or any other upload by residents, and before any server that other people can reach.**
- **B-051 and B-058 go into the same first task of F-008:** B-051 is the same kind of problem (one small request stops the server) and any logged-in person can cause it; one security re-check covers both. Its old deadlines stay.
- **ADR-017, the README and two comments state too little memory** ("about 145 MB" per picture, "about 300 MB" for two). They are corrected with B-056. **Until then:** `HSP_STORAGE_IMAGE_MAX_CONCURRENT=1` and at least 400 MB of memory on top of what the server uses at rest; this lowers the risk and does not remove it.

### 4.2 Rulings
| Item | Ruling | Planned |
|---|---|---|
| **SEC-2 / O-3:** one Society Admin can switch the approval off and save his own waiting expense | Works as written (AC-5.5), so no defect. **The product owner decides (Q2).** My recommendation: keep the rule, because a society whose second person has left needs a way out (E-2), and tell every other Admin and Treasurer when the switch is changed. Today only the audit log shows it, and no screen shows the audit log | B-060: after the decision, Phase 1 phase-end fix round |
| **BUG-1:** a reason padded with no-break spaces passes | Minor. Every kind of space counts as a space; a reason needs 5 characters without the spaces around it | B-057: Phase 1 phase-end fix round, with B-055 |
| **BUG-2:** "Save" after a failed upload saves without the bill | Minor: the person sees the message at the file, and can add the file with "Change". Fix: "Save" asks to remove the file or choose it again. Early, because F-008 and F-009 reuse the same upload code | B-058: first developer task of F-008 |
| **BUG-3:** AC-1.9 against BR-16 | **BR-16 and the code stay.** AC-1.9 now reads: such text is stored and shown as plain text in description and bill number, and in the vendor after its first letter or digit. That is the rule for every name in HSP. The product owner can overrule this | No code. The message that does not name the first character: B-059 |
| **B-041:** shared PDFs stay on the phone | **Not closed.** The code is there and tested with stand-ins, never on a phone. Android reports "shared" when the chooser closes (read in `expo-sharing`), so the copy may be deleted before the other app has read it | Closes with DC-9 / DC-12 |
| **Receipt and bill PDFs on a phone before T-B8** | Probably never worked: the old code called `arrayBuffer()`, which the blob of React Native 0.88.2 does not have (read in its source). F-005 and F-006 were signed off with this part only tested by stand-ins. Not proven either way | DC-9 now names it |
| **DC-10, DC-11, DC-12** | Not tried, not passed | B-007; DC-12 added |
| **F-012 export** | Description and bill number may hold `=1+1`; the vendor cannot start with it. The export must make such cells harmless: `SpreadsheetWriter` does it for Excel, a CSV export needs the same | F-012 row of the plan |

### 4.3 Backlog
| ID | Item | Rating | Phase |
|---|---|---|---|
| B-056 (new) | SEC-1 | Medium | Phase 1, first developer task of F-008 |
| B-057 (new) | BUG-1 (AC-4.5, 6.3) | Minor | Phase 1 phase-end fix round |
| B-058 (new) | BUG-2 (AC-1.8, 2.12) | Minor | Phase 1, first developer task of F-008 |
| B-059 (new) | Small texts: BUG-3 message, amount `12,500.00` refused without naming the comma (O-4), "file too large" for a large request (O-5), wrong feature number in a comment | Low | Phase 1 phase-end fix round |
| B-060 (new) | SEC-2 / O-3 | Low | Product owner decides, then Phase 1 phase-end fix round |
| B-051 | Heavy request of F-006 | Medium | Moved forward: first developer task of F-008 |

### 4.4 Deviations
**Design 11.1, 1 to 9: all accepted.** 1 (an unused upload lives 12 hours, not 24) is what makes "really gone within 24 hours" true. 7 (B-041): see 4.2. 8 (the server starts when the storage cannot be reached) is right: bills must not stop with the files.

**Developer, slice A (dev notes 6), 1 to 10: all accepted.**
- 1: **V21 is the truth, not `design-sql/`.** The two extra-strict CHECKs close real gaps; I compared the files: apart from comments, nothing else differs.
- 2: the storage is called outside the database transaction. This follows trap 4 against design 5.1.6, and the status is read again under a lock.

**Developer, slice B (10.4, 1 to 8, and 11.3, 1 to 8): all accepted.**
- 10.4 item 1: the same for V22, two CHECKs on the reasons.
- 10.4 item 3: ruled as BUG-3.
- 11.3 items 7 and 8: B-041 above.

**Developer, slice C (12.4), 1 to 9: all accepted.** 3 (the status is looked at before the version) gives a more exact message than the AC asks; nothing is saved in either case. The tester's O-1 and O-2 are accepted for the same reason.

None of them gives anybody more access.

## 5. Fix list
None. Nothing is sent back.

## 6. For the product owner: defaults to review
All 19 are **"default applied, product owner to review"**, not approved. The F-006 defaults Q1 to Q13 are also still open.

| # | Built as |
|---|---|
| **Q1** | **Society Admin and Treasurer enter, change, cancel and approve. Committee members see nothing** |
| **Q2** | **Approval is one switch, Off at the start, changed by a Society Admin alone (B-060)** |
| **Q3** | **Nobody approves what he sent; while it waits, only he can change it** |
| **Q4** | **An approved expense is never changed. Any Admin or Treasurer can cancel it alone, with a reason** |
| **Q5** | **Residents see no expenses, files or summary** |
| **Q14** | **Files stay as long as the expense. A wrong or private file on an approved expense cannot be removed in HSP** |
| Q6 | Fixed list of 14 categories |
| Q7 | Vendor is a typed name, no list |
| Q8 | Full amount with taxes, up to ₹9,99,99,999.99 |
| Q9 | Payment mode and reference as notes; no unpaid bills |
| Q10 | Date from 365 days back to today; a month is never closed |
| Q11 | JPEG, PNG, PDF; up to 5 files of 5 MB; not required |
| Q12 | Photos without location or camera data; PDF stored as it came; no virus scan |
| Q13 | Files only for Admin and Treasurer, never by a link |
| Q15 | Phone: view, approve, reject. Everything else on the web |
| Q16 | Messages to the other approvers and to the sender |
| Q17 | Hindi and Marathi texts are drafts (B-024) |
| Q18 | Summary per category and per month of the financial year, on screen only |
| Q19 | No repeating expenses |

A change after this sign-off is a change request.

## 7. Plan update
Status set to **Done** · B-056 to B-060 added; B-007, B-041 and B-051 updated · F-008, F-009 and F-012 rows extended · Phase 1 phase-end checks extended, none marked as passed · risk of picture memory updated · next feature: **F-008 Notices & news**, after the pull request is merged. Its dependencies F-003 and F-010 are Done.

Pull request: https://github.com/surajmane24/housing_society_project/pull/24

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #24), then `business-analyst` for F-008 |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` (the BA creates it) |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: waiting on you to merge pull request #24, so that F-008 starts from a main branch with the file storage and migrations V21 and V22 |
| **Command** | After the merge: `/feature F-008` (→ business-analyst) |
| **Waiting on you** | 1. Merge https://github.com/surajmane24/housing_society_project/pull/24. 2. B-060: one Society Admin can switch the approval off and save his own waiting expense. Recommended: keep it, and send a message to all other Admins and Treasurers when the switch is changed. 3. Review the defaults of F-007 (Q1 to Q19, first Q1 to Q5 and Q14) and of F-006 (Q1 to Q13, first Q5 and Q6). 4. B-052 of F-006 is still open. Points 2 to 4 do not block the merge; they are needed before the Phase 1 sign-off |

**Copy-paste prompt (after the merge):**
> Use the **business-analyst** agent for **F-008 Notices & news** (Phase 1).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (rows F-008, F-009, F-011, backlog B-051, B-056, B-058, Phase 1 phase-end checks) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-017-file-storage.md` → `docs/features/F-010-notification-service/01-requirements.md` (section 1a, row F-008) → `docs/features/F-007-expense-management/06-manager-review.md` → the latest note in `docs/features/F-007-expense-management/HANDOFF.md` (manager → product owner, 2026-12-24).
> 2. Run `git fetch origin`, then `git switch -c feature/F-008-notices-news origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #24 is merged, F-007 is Done and F-008 is Not started in the plan, F-003 and F-010 are Done, the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: write the requirements of F-008 → deliver `docs/features/F-008-notices-news/01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: notices and news with text, pictures and PDF, categories, pin and expiry, read receipts, news feed for residents; and the carry-over B-056, B-051 and B-058 as the first story (first developer task, with a security re-check). Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService` (`NOTICE_PUBLISHED`, `NOTICE_URGENT`), `ListPage`, `ListScreen`. Watch out: for the first time residents open stored files, so say exactly who may see which notice; a PDF is stored as it came, without a virus scan; residents upload nothing in F-008; give every open question a default.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
