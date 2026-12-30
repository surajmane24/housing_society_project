# F-025 Login codes by e-mail: Manager review
**Author:** manager · **Date:** 2026-12-27 · **Mode:** C (final sign-off) · **Build:** product code `912d9a79`, tests `39281461`

## Verdict: APPROVED, signed off
**The feature does what was asked, and nothing that blocks a sign-off is open (ADR-008):** 0 Critical or Major defects, 0 Critical or High findings, CI green in four jobs.
- **132 criteria: 124 met, 8 partly (AC-8.3, 8.5, 9.5, 9.6, 10.2, 12.2, 12.3, 14.4), 0 not met.**
- **Three Medium findings stay open, with a fixed place before the first real society:** B-089, B-090, B-091 (section 4.1).
- **F-025 is not a permission to start a server.** The README list "Before any server" is kept by hand.
- Not run, never passed: OC-1 to OC-8 (real mail provider), DC-15 and DC-17 (real phone).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business analyst | Yes | Yes: all 12 entry conditions answered | Yes | 16 stories, 132 criteria. **Slip:** AC-8.3 and AC-8.7 contradict each other (BUG-2) |
| Architect | Yes | Yes: all 132 criteria in the design | Yes | ADR-006, 007, 012 and 016 amended before the code. **Slip:** "up to 24 hours" for E-10 was too low |
| Developer | Yes: 41 of 41 tasks; B-081, then B-086, then B-045 before the sender | Yes | Yes | One counter for all limits, one address rule, one mail path; registry current; deviations written down, all accepted |
| Tester | Yes | Yes: 132 rows, 17 tests of his own | Yes | Upgrade from the main branch with data. **Slip:** wrote out the steps of BUG-1 in a public repository; shortened now |
| Security tester | Yes, after his own correction | Yes, second version | Yes | The first version called checks "run" that were only read. He found and corrected this himself. His red CI run 52102708541 came from his own test and is repaired |

Compared by script: requirements, design, dev notes and test report hold the same 132 criteria, and each of the 64 test classes named in the last parts of the reports exists. Against the main branch 12 test methods are gone and 220 are new. The 12 checked rules that this feature replaced (code valid 5 minutes, address in `PUT /me`, sender guard, mail-catcher sender).

## 2. Traceability
| Request point | US | ACs | Tasks | Code / endpoint | Tests (examples) | Result |
|---|---|---|---|---|---|---|
| Carry-over B-081, B-086 | US-1 | 1.1 to 1.6 | T-0.1 to T-0.3 | `DeliveryWorker.SendTask`, `ci.yml` | `SendTaskOrderTest` | PASS |
| Mail limits (B-045) | US-2 | 2.1 to 2.9 | T-A1 to T-A3 | `MailBudget`; V29 | `MailBudgetIT`, `MailAddressLimitIT` | PASS |
| Code by e-mail | US-3 | 3.1 to 3.11 | T-B2 to T-B5, T-B7 | `/auth/otp`, `/auth/login`; `EmailLoginCodeSender`; V30 | `LoginCodeIT`, `LoginCodeMailTest` | PASS |
| The answer reveals nothing | US-4 | 4.1 to 4.8 | T-B3, T-B8, T-B9 | `LoginCodeDispatcher`, `LoginCodeResolver` | `SameAnswerIT`, `AnswerTimeIT` | PASS |
| Address not confirmed | US-5 | 5.1 to 5.5 | T-B5, T-C5, T-D1 | `confirm_login_email` | `LoginCodeIT`, `CodeMixIT` | PASS |
| Address required | US-6 | 6.1 to 6.9 | T-B1, T-C1 to T-C8 | all forms, import, `setup`; V31 | `EveryWayToCreateAPersonIT` | PASS |
| People without an address | US-7 | 7.1 to 7.8 | T-C5 to T-C7, T-D3 to T-D5 | S-4, S-5, S-8; start report | `LoginReadinessReportIT`, `login-email.spec.ts` | PASS |
| Own address | US-8 | 8.1 to 8.12 | T-D1 to T-D3, T-D6 to T-D8 | `/me/login-email/change`; S-62; V32 | `MyLoginEmailIT`, `ChangeRaceIT` | PASS, 8.3 and 8.5 partly |
| Address set by the Society Admin | US-9 | 9.1 to 9.11 | T-D2, T-D4, T-D6 to T-D8 | `PUT /people/{id}/login-email`; S-7 | `PersonLoginEmailIT`, `LoginEmailMatrixIT` | PASS, 9.5 and 9.6 partly |
| Operator (B-010) | US-10 | 10.1 to 10.7 | T-C4, T-D5 | `change-email`, `renew-invite`, `mail-check` | `OperatorCommandIT`, `FirstSetupIT` | PASS, 10.2 partly |
| Shared address | US-11 | 11.1 to 11.8 | T-C1 to T-C3, T-C6, T-D3 | `LoginAddresses` | `SharingRulesIT`, `CodeMixIT` | PASS |
| Limits: E-10, B-014, B-017 | US-12 | 12.1 to 12.11 | T-E1 to T-E5 | `LoginCodeService`, `KnownDevices`, `ActionLimiter`; V33 | `CodeLimitIT`, `KnownDeviceIT`, `AdminLimitIT`, `FamilyLimitIT` | PASS, 12.2 and 12.3 partly |
| Start-up check | US-13 | 13.1 to 13.8 | T-B6, T-F4 | `StartupSettingsGuard`; README list | `StartupSettingsGuardTest` | PASS |
| No code readable, records | US-14 | 14.1 to 14.7 | T-B9, T-D2 to T-D4, T-D8 | keyed hashes, audit rows | `NoSecretAnywhereIT` | PASS, 14.4 partly |
| Screens, three languages | US-15 | 15.1 to 15.6 | T-B8, T-C6, T-C7, T-D6, T-D7, T-F1, T-F2 | 11 screens; 152 pictures | `login-email.spec.ts`, jest | PASS by tests; phone not tried |
| Proven with a test mail server | US-16 | 16.1 to 16.6 | T-B9, T-F3, T-F4 | README "Mail provider" | `OtherSocietyIT`, `CodeLoadIT` | PASS; OC-1 to OC-8 not run |

### The criteria I judged myself
| AC | Decision |
|---|---|
| 8.3 | **Partly.** The code can end before the promised 15 minutes (BUG-2; seen by me). B-092 |
| 8.5, 10.2 | **Partly; the other stages had "pass".** I tried it: at the daily limit of the account mails the own change and the change by the operator also go through without a message to the old mailbox. The operator is told that a mail was not sent (README). B-091 |
| 9.5 | **Partly** for the same reason (SEC-6). B-091 |
| 9.6 | **Partly.** The sentence of the criterion holds, its purpose, a second pair of eyes, can be missed (SEC-7; seen by me). B-096 |
| 12.2 | **Partly.** The figures per network address hold; "one connection alone cannot use up the day" does not hold for every line (read in the code). B-089, with B-004 |
| 12.3 | **Partly.** Only the last person of a shared device (BUG-1). B-090 |
| 14.4 | **Partly.** Only with the root log level TRACE (SEC-1). B-093 |
| **12.11** | **Met now.** It asks that what stays possible is written in requirements section 8 and in the security report. The report has it (section 3). E-10 in section 8 was too low; I corrected it, with BUG-1 |
| 13.8 | **Met.** Order of the commits seen by me: B-045 (02:11 to 02:51) before the first sender (04:01) |

## 3. Evidence I checked myself
**Tests in my own copy of the branch:**
| Run | Result |
|---|---|
| 9 unit test classes of the feature | 245 of 245 |
| 25 test classes with a real database, upgrade from V28 included | 171 of 171 |
| Four protections taken away, one test class each | All red: the order of B-081 (2 of 2), the 50 actions (3 of 4), the family limit (3 of 3), the binding of a code to its address (1 of 35) |
| My own checks of SEC-5, SEC-6, SEC-7 and BUG-2 (not in the repository, because they show the steps) | All four are real. SEC-5: after three days in a row still refused; a new address does not lift it, **a new mobile number does**. SEC-7: the records and the message to the old mailbox are there |

**CI 52106464496 on `39281461`:** four jobs green; 1,624 unit, 2,117 of 2,118 integration (1 skipped, as before F-025), 135 browser tests; no secret found, no known weakness in a library. I read the log of 52008152128 for B-086.

**Read:** `LoginCodeService`, `KnownDevices`, `MailBudget`, the module `account`, `ActionLimiter`, the two limits, V29 to V33, `ci.yml`, README. **Seen:** S-2 in Hindi and S-7 in Marathi at 390 px, S-62 in English at 1280 px: complete, no raw key.

**Not repeated by me:** browser tests, web and phone tests (CI only), the time measurements, SEC-1, SEC-2, SEC-4 and SEC-8.

**Public repository:** searched for personal data and secrets: only made-up names, numbers and `example` addresses. Several texts said how an open weakness can be used. They are shortened to the effect in the requirements, design, dev notes, test report, security report, `HANDOFF.md`, ADR-006 and the plan. No result changed. **This does not take back what was published before; only the repairs do.**

## 4. Open items and decisions
### 4.1 SEC-5, SEC-3 = BUG-1, SEC-6: why not now
Together they mean: the only Society Admin can be kept out for as long as an attack goes on, and an address can be changed without a message to the old mailbox once the account mails of the day are used up.
- **Severity: Medium for all three.** As a defect BUG-1 is Minor, because several things must come together. No data is shown, nobody else gets in, and open sessions go on. I see no reason to raise them.
- **No repair now:** no server and no real person exists, and the list keeps it so. The repairs need a design (web, phone, limits, an operator command), and SEC-5 belongs with the proxy (B-004). Waiting would keep a very large branch open.
- **Fixed place:** before the first real society, in the README list and in the Phase 1 phase-end checks. They do not move without a decision of the product owner.

### 4.2 All items
| ID | Severity | Decision |
|---|---|---|
| SEC-5 | Medium | **B-089**, before the first real society |
| SEC-3 = BUG-1 | Medium | **B-090**, before the first real society |
| SEC-6 | Medium | **B-091**, before the first real society |
| BUG-2 | Minor | **B-092: the architect decides** whether AC-8.3 or AC-8.7 gives way; phase-end fix round |
| SEC-1 | Low | **B-093**, with B-004, before any server |
| SEC-2 | Low | **B-094**, phase-end fix round |
| SEC-4 | Low | **B-095**, before the first real society, with B-090 |
| SEC-7 | Low | **B-096**, phase-end fix round |
| SEC-8 | Low | **B-097**, before the first real society |
| INFO-2 | Info | **B-098**, phase-end fix round |
| INFO-1 | Info | Accepted: needed for the login, two callers only, held by a build rule |
| `backend-integration` 18 to 22 of 30 minutes | Medium | **B-099: split the job, first task of the phase-end fix round;** at once if a run takes more than 25 minutes. The limit is not raised |
| Small clean-ups (design 11.4) | Low | **B-100**, Phase 2 |
| DC-17 | not run | **B-007** |

**Closed (in force after the merge):** B-010, B-017, B-045, B-081, B-086, and the limit part of B-014. **Still open in B-014:** the "hold" part (F-023) and the review with the SMS budget (F-026).

## 5. For the product owner
**No default is approved by this sign-off.** Q1 to Q17, Q19 and N-1 to N-17 stay "Default applied, product owner to review" (requirements section 10, design 11.2, dev notes 12.10).
1. **Q9 together with SEC-5.** The question said that a stranger can keep somebody out on a new device for 24 hours. In truth it lasts as long as he goes on. Is the rest risk acceptable until B-089 and B-090 are built, and do you want a button for Society Admins besides the operator command?
2. **Q18, open:** which mail provider, which sender domain? Needed before the first real person logs in.
3. **Then:** Q1 (shared mailboxes), Q2 (no hint of the address), Q3 and Q4 (who may change an address), Q5, Q7 (mail limits), Q11, N-7 (one figure of account mails for all societies; B-091 changes it).
4. **Q19:** read the Hindi and Marathi texts. Until then the mails go out in English.
5. **Public repository:** every open weakness can be worked out from the code by anybody. Keep it public or make it private? Still open since F-012.
6. **B-088:** require the four CI jobs before a merge. **F-012.1** (bank statement upload): planned or not?

## 6. Plan update
Status set to: **Done** · Backlog: B-089 to B-100 new, six items closed, DC-17 into B-007 · Phase-end checks and README list "Before any server" in line; B-082 to B-085 were missing in both and are added · Risk added: signed off with three Medium findings open · **Next: F-025 is the last feature of Phase 1.** After the merge comes the Phase 1 phase-end fix round, B-099 first.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge the pull request of F-025), then `manager` for the Phase 1 phase-end fix round |
| **Feature** | Phase 1 phase end. F-025 was the last feature of Phase 1; there is no next `/feature` before the phase is closed |
| **Branch** | Now: `feature/F-025-login-codes-by-email` → `housing_society_1`. The branch of the fix round is made after the merge |
| **Ready to start?** | ❌ No: waiting on you to merge the pull request `feature/F-025-login-codes-by-email` → `housing_society_1` when all four CI jobs are green |
| **Command** | After the merge: `/status` (→ manager, sets up the fix round) |
| **Waiting on you** | 1. Merge (only this blocks). 2. Q9 together with SEC-5 (review section 5). 3. Q18: mail provider and sender domain, before the first real person logs in. 4. Review Q1 to Q17, Q19, N-1 to N-17; none is approved. 5. Public or private repository, required CI jobs (B-088), F-012.1 planned or not |

**Copy-paste prompt (after the merge):**
> Use the **manager** agent to set up the **Phase 1 phase-end fix round** (no new feature).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (Phase 1 phase-end checks, backlog, risks) → `docs/features/F-025-login-codes-by-email/06-manager-review.md` (sections 4 and 5) → the latest note in its `HANDOFF.md` (manager → product owner, 2026-12-27).
> 2. Run `git fetch origin` and work from the latest `origin/housing_society_1`, on a branch of its own. Never commit to `housing_society_1`.
> 3. Check before starting: the pull request of F-025 is merged, F-025 is Done in the plan, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: cut the open phase-end items of the plan into batches with an order, an owner and a branch → written in `docs/PROJECT_PLAN.md`, then hand the first batch over.
> 5. Focus on: B-099 first (split `backend-integration`); then before any server B-004 (with B-015, B-028, B-030, B-046, B-093), B-062, B-073; then before the first real society B-089, B-090, B-091, B-095, B-097, B-065, B-067, B-074 to B-077, B-082 to B-085; then the rest, with B-092 decided by the architect. Watch out: B-089 to B-091 keep their fixed place; no default is approved; OC-1 to OC-8 and DC-1 to DC-17 are not run; no server is started. The repository is public: open weaknesses by effect only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
