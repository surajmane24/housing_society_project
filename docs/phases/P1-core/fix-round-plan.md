# Phase 1: phase-end fix round, plan
**Owner:** Manager · **Rules:** ADR-008 (blocking rule), ADR-011 (no stop between stages) · **Backlog and history of each item:** `docs/PROJECT_PLAN.md` section 5
**Planned:** 2026-12-28 · **Start commit:** `53da07e9` (pull request #29, F-025) · **Branch:** `phase/P1-phase-end-fix-round`, one for the whole round

**Order of the product owner, 2026-12-28:** "Set up the Phase 1 fix round, then run it without stopping, with the recommended defaults". The round goes from step to step without asking. Where an item waits for a product decision, the default of section 5 is built and recorded as "Default applied, product owner to review". No default is approved by this.

Status values: `Pending` · `Running` · `Built` · `PASS` · `FAIL` · `Not run`. Nothing is passed until its row says so with evidence. The repository is public: open weaknesses are described by their effect only.

## 1. Where Phase 1 stands
- All nine features of Phase 1 (F-004 to F-010, F-012, F-025) are Done and merged. No Critical or Major defect and no Critical or High finding is open.
- Open backlog items in the whole plan: 58. **45 belong to this round**, 13 do not (section 6). (State at the start of the round.)
- Closed by this comparison with the merged code: **B-023** (tests no longer rely on the order of audit rows, F-024 T-1 `8d77171`; the row was never closed). Every other open item was looked for in the merged code and is still open.
- No server is set up and none may be started for other people (README "Before any server").
- **After gate G-1 (2026-12-28):** the 10 items of batches 1 to 4 are closed. Five findings of the gate join the round (B-102, B-104 to B-107), two go to Phase 2 (B-101, B-103). **40 items are open in batches 5 to 11:** 35 of the 45, and these 5. The pause of the product owner ended on the same day; the round goes on on the first computer.

## 2. Steps of the round
| Step | Who | What | State |
|---|---|---|---|
| 1 | developer | Batch 1 (CI) | Built 2026-12-28 (`03-dev-notes.md`, CI 52158737276 green twice); checked at G-1 |
| 2 | business-analyst | `01-requirements.md` in this folder: a few testable criteria for each item of batches 2 to 11, with the defaults of section 5; corrections to old criteria: F-009 AC-11.2 (B-074), F-005 AC-11.1 with AC-15.4 (B-052), F-007 AC-5.5 (B-060) | Done 2026-12-28 (`01-requirements.md`: 42 items, 166 criteria; the old criteria corrected in their feature files; new defaults D-15 to D-24, none approved; no question held back) |
| 3 | architect | `02-design.md` in this folder: the questions of section 4, ADR amendments, task list per batch, the numbers of the new migrations (the next free one is V34) | Done 2026-12-28 (`02-design.md`: 18 decisions, 56 tasks for batches 2 to 11, all 166 criteria mapped; migrations V34 to V42, none for batch 10; new ADR-019, amended ADR-006, ADR-016, ADR-017, ADR-018; F-025 AC-8.7 corrected for B-092; new defaults D-25 to D-33, none approved; no question held back; B-100 stays in Phase 2; a new CI job `server` comes with batch 4) |
| 4 | developer | Batches 2, 3, 4 (before any server) | **Built** 2026-12-28 (batches 2, 3 and 4): batch 2 Built 2026-12-28 (`03-dev-notes.md`, CI 52180620870); **batch 3 Built** 2026-12-28 (CI 52193378994); **batch 4 Built** 2026-12-28 (`03-dev-notes.md`, "Batch 4", CI 52211074996). Next: tester, gate G-1 |
| 5 | tester, then security-tester | **Gate G-1** over batches 1 to 4 | **Done 2026-12-28.** Tester: PASS WITH MINOR ISSUES (`04-test-report.md`). Security tester: round 1 FAIL (one High, SEC-G1-1), repaired by the developer (`03-dev-notes.md`, "Gate G-1, rework 1"), round 2 PASS WITH RISKS, SEC-G1-1 closed (`05-security-report.md`). Architect: amendments of ADR-012 and ADR-019 ratified, BUG-1 to BUG-3 decided (`02-design.md` section 13). **Manager: gate closed, batches 1 to 4 closed (10 items), B-101 to B-107 placed (section 3), AC-B004.9 closed as "partly met, the rest accepted".** What the next gate and the final run still owe: section 7a. CI 52245576974 green in all eight jobs |
| – | product owner | **Pause.** Planned: batches 5 to 11 on another computer | **Ended 2026-12-28 (product owner): the round goes on on the first computer.** [`pause-handover.md`](pause-handover.md) stays useful for later |
| 6 | developer | Batches 5, 6 (login and address) | **Batches 5 and 6 Built** 2026-12-28 (`03-dev-notes.md`, "Batch 5", CI 52278020249, and "Batch 6", CI 52299124309). Next: tester, gate G-2 |
| 6a | architect | Decisions before gate G-2: the two questions of batch 5, the dated ADR notes and deviations of batches 5 and 6, the message to a former mailbox at a server stop, what changes for batches 7 to 11 | **Done 2026-12-28** (`02-design.md` section 14 and rows 13 to 20 of 13.7): the notes of ADR-006, ADR-007, ADR-012 and ADR-016 ratified; the formula of the kept mail places confirmed; D-26 said exactly (a change takes at most 45 minutes from its first code, the proof 30); two Low points get a repair, **B-111** and **B-112**, 7 criteria; new defaults D-38 to D-40, none approved; nothing changes for batches 7 to 11, the next migration is V39. Neither point blocks the gate (ADR-008) |
| 6b | developer | **Rework before gate G-2:** T-5.6 (B-111) and T-6.7 (B-112), `02-design.md` 14.1, 14.5 and 14.7. No migration | **Built** 2026-12-28 (`03-dev-notes.md`, "Rework before gate G-2", CI 52312414022): 7 of 7 criteria met in the tests. The place was proposed by the architect; the Manager confirms it at the gate. Next: tester, gate G-2 |
| 7 | tester, then security-tester | **Gate G-2** over batches 5 and 6 and the rework 6b, with the points of section 7a | **Tester part done** 2026-12-28: PASS WITH MINOR ISSUES (`04-test-report.md`): 41 of 42 criteria met, AC-B112.1 partly; BUG-4 and BUG-5, both Minor; points 2 and 3 of 7a run. **Security done** 2026-12-28: PASS WITH RISKS (`05-security-report.md`): no Critical/High; SEC-G2-1 Medium, SEC-G2-2 Low; point 1 of 7a green on the started definition. **The gate is not closed yet:** steps 7b to 7e |
| 7b | architect | Decisions after gate G-2: SEC-G2-1, SEC-G2-2, BUG-4, BUG-5, D-7 against D-27, the lines of `change-email`, what changes for batches 7 to 11 | **Done 2026-12-28** (`02-design.md` section 15): all five are repaired inside the round, before the gate closes (decision of the coordinator; the architect agrees). **B-113 to B-117**, tasks T-6.8 to T-6.12, 24 criteria; new defaults D-41 to D-45, none approved (D-41 changes D-7 and D-27, D-44 changes D-18); dated notes in ADR-016 and ADR-019; no migration, the next one stays V39; nothing changes in the tasks of batches 7 to 11 |
| 7c | developer | **Repairs after gate G-2:** T-6.8 (B-113), T-6.9 (B-114), T-6.10 (B-115), T-6.11 (B-116), T-6.12 (B-117), `02-design.md` section 15. No migration | **Built** 2026-12-29 (`03-dev-notes.md`, "Repairs after gate G-2", CI 52379850623). 22 of 24 met, 2 partly (AC-B114.5, AC-B115.3), none not met. Next: tester (step 7d) |
| 7d | tester, then security-tester | **Re-check of the repaired points only:** the 24 criteria of section 15, AC-B112.1 again, the tests that got a new expectation; the security tester SEC-G2-1 and SEC-G2-2 on his own evidence. The points of section 7a are not run again | **Done 2026-12-29. Security tester: PASS WITH RISKS** (`05-security-report.md`, "Gate G-2, re-check"): SEC-G2-1 (B-113) and SEC-G2-2 (B-116) closed; no Critical, no High; new SEC-G2-3 (Medium, B-120) and SEC-G2-4 (Low, B-121); BUG-8 (B-119) is Low and can wait. **Next: manager (7e).** Tester: PASS WITH MINOR ISSUES (`04-test-report.md`, "Gate G-2, re-check of BUG-6"): BUG-6 closed, AC-B116.1 to .4 met; with the first part 23 of 24, AC-B114.5 partly; new Minor BUG-8 (B-119). BUG-6 repaired 2026-12-29 (`03-dev-notes.md`, "Rework after the re-check (BUG-6)", CI 52411896224). First tester part 2026-12-29: **FAIL** (`04-test-report.md`, "Gate G-2, re-check"): 21 of 24 met, AC-B114.5 partly, AC-B116.1 and .2 not met; BUG-6 (Major, B-116), BUG-7 (Minor, architect, B-118); AC-B112.1 met. Order from here: Manager closes G-2 |
| 7e | manager | **Closes gate G-2** | **Done 2026-12-29: gate G-2 closed, batches 5 and 6 closed (16 items)** (`06-manager-review.md`). No Critical, High or Major is open. 65 of 66 criteria met, AC-B114.5 partly. Places of B-111 to B-117 confirmed; B-118 to B-122 placed (section 3) |
| 7f | architect | **A short design, `02-design.md` section 16:** B-120 for batch 7, with B-119 and B-121; the words of B-118 and B-122; AC-B114.5; the text of 15.5 as built. Nothing else | **Done 2026-12-29** (`02-design.md` section 16): one caller has 4 requests at work and 46 that wait, counted before the login check, for every role and for a caller without a login; 3 requests of a society wait for its lock; a refused read is asked again by the app, a change never. B-119: enough is taken away, the rest accepted. B-121: a counted action, no new name. Tasks T-7.5 to T-7.9 for run 7a, 16 criteria, defaults D-46 to D-53, none approved; dated note in ADR-019; **no migration, V39 stays with T-7.1.** Next: developer, batch 7, run 7a |
| 8 | developer | Batches 7 to 11. **Batch 7 in two runs:** 7a (first the fourth part of the integration tests, section 3; then T-7.4, T-7.5 to T-7.9: `02-design.md` 16.10), 7b (T-7.1 with V39, T-7.2, T-7.3) | **Batch 7, run 7a: Built** 2026-12-29 (`03-dev-notes.md`, "Batch 7, run 7a", CI 52549287632): 21 of 21 criteria met in the tests. **Run 7b: Built** 2026-12-29 (`03-dev-notes.md`, "Batch 7, run 7b", CI 52568935558): 12 of 12 criteria met in the tests. **Batch 7: Built.** **Batch 8: Built** 2026-12-30 (`03-dev-notes.md`, "Batch 8", CI 52596126051): all criteria met in the tests. **Batch 9: Built** 2026-12-30 (`03-dev-notes.md`, "Batch 9", CI 52617871034): 25 of 25 criteria met in the tests. **Batch 10: Built** 2026-12-30 (`03-dev-notes.md`, "Batch 10", CI 52632286280): 27 of 27 criteria met in the tests. **Batch 11: Built** 2026-12-30 (`03-dev-notes.md`, "Batch 11", CI 52647358100): 16 of 16 criteria met; B-024 stays open until the texts are read. **All batches are built. Next: step 9** |
| 9 | tester, then security-tester | **Final run** (sections 7 and 7a) | **Tester part done** 2026-12-30: PASS WITH MINOR ISSUES (`04-test-report.md`, "Final run"): 121 of 121 criteria of batches 7 to 11 met; points 2, 3, 5 and 8 of 7a passed on the started server; point 6 partly, measured again on mains power the same day: **AC-B004.9 stays open for the architect** by the first condition of section 3 (one refusal at second 32; 7 of 192 refused, at gate G-1 7 of 191; the tester would keep D-37 with a corrected reason). **Architect 2026-12-30:** the acceptance of D-37 stays with a corrected reason and a corrected first condition, nothing to build (`02-design.md` section 17, and section 3 below); the Manager closes the item; the load test ran 15 minutes on battery, the run of 120 minutes was **stopped after 11 minutes** for lack of memory on the laptop, so P5, G1 and G2 are **not measured** (report, section 9). No Critical or Major defect. **Security tester part done** 2026-12-30: PASS WITH RISKS (`05-security-report.md`, "Final run"): no Critical, no High; points 1, 4 and 7 of 7a hold on the started server, but the raw results were not saved, so the Manager decides on that evidence; new O-F-1 (Low, B-134). **Step 9 closed. Next: manager (step 10)** |
| 10 | manager | Review of the round | **Done 2026-12-30: approved on condition C-1** (`06-manager-review.md`, "Final sign-off"). 34 items closed, 60 of 62 in all; B-007 and B-024 stay open; none sent back. CI 52772912093 of the review was red in one older unit test: steps 10a and 10b |
| 10a | developer | **B-139:** the test measures every try from the beginning of the sending; no lower limit, no other change (`06-manager-review.md`, 4.1) | **Done** 2026-12-30 (`03-dev-notes.md`, "Step 10a"): one test changed, no product code; CI 52779747619 green in all ten jobs; closed by the Manager |
| 10b | manager | B-139 checked; one pull request to `housing_society_1` | **Done 2026-12-30: fix round signed off** (`06-manager-review.md`, 4.2). Five other tests: B-140. The pull request is opened when the run of this commit is green; the product owner merges. **Merged by the product owner on 2026-12-30: pull request #30, `f392bfe4`** |

One developer run for each batch. Each item has its own commit (`P1: dev — B-0XX <what>`), notes go to `03-dev-notes.md` in this folder. CI is green before the next batch starts. If a batch is too large for one run, the developer stops after a finished item and the next run goes on there.

**Why the business analyst and the architect come after batch 1:** B-099 needs neither, and every later batch adds tests.

## 3. Batches
| # | Batch | Items, in this order | Count | Design first? | State |
|---|---|---|---|---|---|
| 1 | CI | B-099, B-015, B-025 | 3 | No | **Closed** |
| 2 | Load and stored data on the server | B-062, B-046, B-093, B-028 | 4 | B-046, B-028 | **Closed** |
| 3 | Request limits (B-004, part 1) | B-004 | 1 | Yes | **Closed** |
| 4 | Server and proxy (B-004, part 2) | B-004 part 2, B-030, B-073 | 2 | Yes | **Closed** |
| | **Gate G-1** | | | | **Done** |
| 5 | Nobody can be kept out | B-089, B-090, B-095, **B-111 (new, architect 2026-12-28)** | 3 + 1 | Done (V37; B-111 no migration) | **Closed** |
| 6 | Messages about an address | B-091, B-092, B-097, B-096, B-094, B-098, **B-112 (new, architect 2026-12-28)**, **B-113 to B-117 (new, architect 2026-12-28 after gate G-2)** | 6 + 1 + 5 | Done (V38; B-112 to B-117 no migration) | **Closed** (B-114 with AC-B114.5 partly) |
| | **Gate G-2** | | | | **Done** 2026-12-29 |
| 7 | Files | B-065, B-084, B-069, **B-107 (new, with SEC-G1-5)**, **B-120, B-119, B-121 (new, gate G-2)** | 3 + 1 + 3 | Done (V39 with T-7.1; B-107 and B-119 to B-121 no migration, section 16) | **Closed** 2026-12-30 |
| 8 | Exports and push tokens | B-082, B-083, B-085, B-044, **B-102 (new), B-106 (new)**, **B-122 (new)** | 4 + 2 + 1 | Done (V40; B-122: section 16.9) | **Closed** 2026-12-30 |
| 9 | Notices and complaints | B-067, B-074, B-075, B-076, B-077, B-072, **B-105 (new)**, **B-118 (new)** | 6 + 1 + 1 | Done (V41; B-118: section 16.9) | **Closed** 2026-12-30 |
| 10 | Billing and expenses | B-048, B-055, B-057, B-050, B-049, B-059, B-052, B-060 | 8 | Done (no migration) | **Closed** 2026-12-30 |
| 11 | Screens | B-043, B-022, B-087, B-024 (part), B-007 point O-4, **B-104 (new)** | 5 + 1 | Done (V42) | **Closed** 2026-12-30, but B-024 (reader) and B-007 (phones) stay open |
| | **Together** | B-004 is counted once | **45 + 5 + 2 + 5 + 5 = 62** | | **60 closed, 2 open** (B-007, B-024) |

### The findings of gate G-1: where they go (Manager, 2026-12-28)
| Item | Severity | Place | Task | Why there |
|---|---|---|---|---|
| B-107, with SEC-G1-5 | Medium, Low | **Batch 7** | T-7.4 | Any resident could stop all file transfers, and no log says who it was. Batch 7 changes and tests the uploads anyway. Not Phase 2: it is due before a society uses a server |
| B-102 (SEC-G1-3) | Low | **Batch 8** | T-8.5 | Batch 8 adds one more secret to the same check |
| B-106 (BUG-3) | Minor | **Batch 8** | T-8.6 | That batch touches the operator commands |
| B-105 (BUG-2) | Minor | **Batch 9** | T-9.6 | With the other limit texts |
| B-104 (BUG-1) | Minor | **Batch 11** | T-11.6 | A screen; due before the first server other people use |
| B-101 (SEC-G1-2) | Low | Phase 2 | | With the review of the figures of D-30 |
| B-103 (SEC-G1-4) | Low | Phase 2, first batch | | Gives nothing away and stores nothing |

**Criteria.** The business analyst is not needed for these five. The conditions of design section 13 are testable, except for B-102, SEC-G1-5 and two points of B-107 and B-106; those are written here. Numbers for the reports:
| Criterion | Text |
|---|---|
| AC-B107.1 to .5 | `02-design.md` 13.5, conditions (1) to (5) |
| AC-B107.6 | Given a person is refused a place, Then the log has one WARN line with the ids of the person and the session, at most once in 10 minutes for that person, without a name, a number or an address. *(Corrected by the architect 2026-12-29, `02-design.md` 16.2: the place is counted before the login check, where the member and the society are not known yet; for the Manager to confirm)* |
| AC-B107.7 (SEC-G1-5) | Given a stored file and somebody who may see it, When he asks the API for it with a slash at the end, a double slash or an encoded slash, Then no file comes back |
| AC-B102.1 | Given a strict start (staging, production, no profile) and two secrets of the server with the same value, Then the start is refused; the line names the two settings and never a value |
| AC-B102.2 | Given a strict start and a secret with a value that the repository publishes (`.env.example`, `.env.smoke`, the local settings, the README), Then the start is refused in the same way |
| AC-B102.3 | Given the local start, the tests and `smoke.sh`, Then they work as before |
| AC-B106.1 | Given a database with V13 or later whose application role may make temporary tables, and a newer migration waiting, When `migrate` runs, Then it ends with code 2 and "NOT DONE. Nothing was changed.", and nothing has changed |
| AC-B106.2 | Given a check that can only fail after the migration, Then the line names the version the database is at, says "NOT READY", and the code is 2 |
| AC-B106.3 | The README part "A new version" names both lines |
| AC-B105.1, .2 | `02-design.md` 13.3, conditions (1) and (2). Texts: default D-35, product owner to review |
| AC-B104.1 to .4 | `02-design.md` 13.2, conditions (1) to (4) |

That is 20 criteria more: 186 in all, 45 judged at G-1, **141 to go**.

**Added by the architect 2026-12-28, before gate G-2** (the Manager confirms at the gate): B-111 with AC-B111.1 to .3 (`02-design.md` 14.1) and B-112 with AC-B112.1 to .4 (14.5), both Low. That is 7 criteria more: **193 in all,** 45 judged at G-1, **148 to go**; gate G-2 judges 35 + 7 = 42.

**Added by the architect 2026-12-28, after gate G-2** (the Manager confirms when he closes the gate): the findings of the gate, repaired in step 7c before it closes. B-113 (SEC-G2-1, Medium) with AC-B113.1 to .7, B-114 (BUG-5 and the question D-7 against D-27, Minor) with AC-B114.1 to .5, B-115 (BUG-4, Minor) with AC-B115.1 to .5, B-116 (SEC-G2-2, Low) with AC-B116.1 to .4, B-117 (two remarks of the tester on the lines of `change-email`) with AC-B117.1 to .3; texts in `02-design.md` 15.1 to 15.6. That is 24 criteria more: **217 in all,** 45 judged at G-1, 42 at G-2, **130 to go, of which the re-check of step 7d judges 24** (and AC-B112.1 again, which was "partly").

**After gate G-2 (Manager, 2026-12-29):** B-111 to B-117 are confirmed. **217 in all, 111 judged** (45 at G-1, 42 at G-2, 24 at the re-check), **106 to go,** and the ones the architect adds in step 7f. He writes the new number here.

**Added by the architect 2026-12-29, step 7f** (`02-design.md` section 16; the Manager confirms at the review of the round): B-120 with AC-B120.1 to .10 (16.7), B-119 with AC-B119.1 and B-121 with AC-B121.1 to .3 (16.8), B-118 with AC-B118.1 and B-122 with AC-B122.1 (16.9). That is 16 criteria more: **233 in all, 111 judged, 122 to go.** The text of AC-B114.5 is corrected (16.9); the Manager sets it again at the review of the round. AC-B107.6 is corrected (16.2).

**Manager 2026-12-30: 232, not 233.** The five items of gate G-1 brought 19 criteria and not 20 (7 + 3 + 3 + 2 + 4); every later sum carried that one along. 45 judged at G-1, 66 at gate G-2, 121 in the final run. The 16 criteria of step 7f and the corrected text of AC-B107.6 are confirmed. **AC-B114.5 is met** with its corrected text. **231 met, 1 partly (AC-B004.9, accepted).**

### The open points of gate G-2: where they go (Manager, 2026-12-29)
| Item | Severity | Place | Why there |
|---|---|---|---|
| B-120 (SEC-G2-3) | Medium | **Batch 7, run 7a, right after T-7.4** | One person must not be able to slow other societies. T-7.4 builds the class it needs. **It must hold for every role** (`06-manager-review.md` section 3) |
| B-119 (BUG-8) | Low | **Batch 7, run 7a** | The same crowd is the cause; the architect says what is left to build |
| B-121 (SEC-G2-4) | Low | **Batch 7, run 7a** | Small, and `ActionLimiter` exists |
| B-122 (the reason `TIMEOUT` without plain words) | Low | **Batch 8, with T-8.6** | With the lines of the operator commands |
| B-118 (BUG-7) | Minor | **Batch 9, with T-9.6** | With the other limit texts |

**Order in batch 7.** Run 7a first: it holds the two Medium points about load, and the virus scan of 7b makes every upload longer, so it is built on the new places. CI is green between the runs. V39 belongs to T-7.1. If 7a needs a migration, it takes V39, all later ones move up by one, and every place that names them is corrected.

**The time of the CI jobs.** With the same tests `backend-integration-1` took 7:48 to 12:30 (eight runs up to 2026-12-29), part 2 7:21 to 12:30, part 3 7:25 to 10:36. **`e2e-2` took 13:41 once** (52515658056, a commit with documents only, green), against 7:39 to 9:38 before: every step of that job was slower, so it was a slow computer of CI and no change of ours. The limit is 13:00; that run broke it. The parts are level (368, 381, 397 seconds of tests), so moving a package does not help any more. **Batch 7, run 7a, begins with a commit of its own that adds a fourth part,** because batches 7 and 8 add to part 2. Proposal, in seconds of tests: part 1 billing (230), part 3 notifications and the proxy tests (335), part 4 complaints, expenses, notices and reports (285), part 2 the rest (295). Batch 9 then adds to part 4, batch 10 to parts 1 and 4. **`e2e`** gets a third part when one goes above 13:00 again, at the latest with batch 11, which adds browser tests. The new names go to B-088. **Built 2026-12-29 (developer, run 7a):** run 52523005410 (documents only) took 13:59 for `backend-integration-1` and 13:53 for `e2e-2`, so `e2e` has its third part now too. Counts before and after: `03-dev-notes.md`, "Batch 7, run 7a". **Batch 11, 2026-12-30:** part 1 was slower in batch 10 because of a slower computer of CI, not because of new tests; `com.hsp.setup` moved to part 2 (`03-dev-notes.md`, "Batch 11", section 10).

**AC-B004.9, closed as "partly met, the rest accepted"** (default D-37, product owner to review). The criterion asked for a measurement and a remedy if others are still refused. Both are there. What is left: 7 of 191 uploads of other people refused, all in the first 20 seconds of an attack; each next try was stored, nothing was lost and the server did not restart. The one stronger remedy costs about 145 MB more memory on every server and would not take the first seconds away. **The final run measures it again,** because batch 7 changes the uploads. It opens again, for the architect, when a refusal comes later than 30 seconds after the start of a scene, when the next try is refused too, when the server restarts, or when clearly more uploads are refused than with the state before batch 7 on the same computer.

**Corrected by the architect 2026-12-30, after the final measurement** (`02-design.md` section 17). The final run opened the item by the first condition: one refusal at second 32, three people with slow pictures; 7 of 192 refused, every next try stored, no restart. **The acceptance of D-37 stays, and nothing has to be built before the pull request.** The reason "all in the first 20 seconds" and the line of 30 seconds were wrong: the limit for slow pictures counts for each person, so two people can keep both picture places busy for about 30 seconds of an hour and three for about 45. **The first condition was changed after the result was known;** it is now computed from the figures of the limit. From now on the item opens again when:
1. with slow pictures a refusal comes later than 15 seconds for each person of the crowd plus 5 seconds after the start of a scene (two people: 35 seconds, three: 50); large photos have no line of time and are judged by 2 to 4;
2. the next try is refused too;
3. the server restarts or leaves its memory limit;
4. more than twice as many uploads are refused as in the run of 2026-12-30 on mains power on the same computer: more than 14 of all, or more than 6 in one scene.

**Closed by the Manager 2026-12-30** as partly met, the rest accepted (`06-manager-review.md`, 5.2). The two proposals of section 17.6 of the design are B-135 and B-136.

**Where the order differs from the plan of 2026-12-27, and why**
- B-015 and B-025 go with B-099 instead of B-004: same file (`ci.yml`), and B-015 allows it.
- B-092, B-094, B-096 and B-098 ("the rest") come before some items of "before the first real society": they change the same code and messages as B-091 and B-097. Doing them later would test that code twice.
- B-044 joins the round. Its deadline is "before the first production deployment if that comes earlier" than Phase 3, and the first real society is that. No list named it.
- B-004 is two batches, because it is by far the largest item.

### Batch 1: CI
| Item | To do | Verified by |
|---|---|---|
| B-099 | Split `backend-integration` into two jobs, each clearly below 15 minutes. A new test class falls into one part by itself. The limit of 30 minutes stays | The test counts of both parts together equal the count of the last run before; every class is in exactly one part; both jobs green, times of two runs written down |
| B-015 | Traces of a failed `e2e` run are kept 7 days | Read in `ci.yml` |
| B-025 | Images for CI without the limit for anonymous downloads. Default D-8 | Two green runs; the images have the same digest |

Watch out: the API contract step needs the file that an integration test writes, so it belongs to the part that runs this test. Do not change `compose.yaml` for the local containers. Tester: at G-1, counts only. Security: at G-1, no secret in the workflow. The new job names go to the product owner for B-088.

### Batch 2: Load and stored data
| Item | To do | Verified by |
|---|---|---|
| B-062 | Opening balances are written in batches, in the same transaction and lock. If the target needs another transaction rule: architect (ADR-015) | Timing test on CI: 2,000 changed rows within 10 s, 5,000 within 30 s; old balance and ledger tests green without a change |
| B-046 | Limited queue of the message sender, test message not in the request thread, strict numbers in request bodies, size of the connection pool and a time limit for statements | Tests for a full queue and for the three odd numbers; a reminder to 500 flats still fits |
| B-093 | No number or address in the log at any root level | `NoSecretAnywhereIT` looks for both and is red without the change |
| B-028 | A person without a membership does not block a number for ever | `RlsSecurityTesterIT.knownGap_sec5_…` turned round |

Security at G-1: B-028 and B-093 tried again.

### Batch 3: Request limits (B-004, part 1)
Limits per person and per society for: flat import (three addresses), preview of a bill run, bulk reminder (preview and send, with "try again in a minute" instead of waiting for the lock), dashboard and reports; the largest size of a JSON request (413) and of one text in it; the cap of audit rows for renewed sessions (SEC-25); at most one export place for one society; a second look at two accounts that upload heavy pictures together (F-009 SEC-2).
Verified by: one test per limit, also with two servers on one database; `ExportGateSecurityIT.knownGap_sec3_…` turned round; the older browser and timing tests stay green without a higher limit. Security at G-1: tries to get around each limit.

### Batch 4: Server and proxy (B-004, part 2)
| Item | To do | Verified by |
|---|---|---|
| B-004 part 2 | The first definition of a server: proxy with TLS and HSTS, the API reachable only through it, the real address of the caller, waiting time above 120 s, memory limit, `-Xmx`, `MALLOC_ARENA_MAX=2`, restart, short database error lines. All limits per network address tested again behind it | Started for a test only, with own container names and ports, and stopped afterwards; an invented caller address has no effect |
| B-030 | Owner of the tables without superuser rights; migration as its own step; the owner password is not in the running application | Start from an empty database and from one with data; the running process does not hold the password |
| B-073 | The operator is warned about a complaint that fails in every run and about memory above 90 % or rising for hours. Default D-10 | Tests for both, also that the warning ends and does not repeat all the time |

What this batch cannot prove: a real server, a real domain and certificate. These stay "not run".

### Batch 5: Nobody can be kept out
| Item | To do | Verified by |
|---|---|---|
| B-089 | A limit that does not punish the owner of the number, and a command for the operator that frees a number, with the call-back rule and a fourth case in the README. Default D-5 | The scene of the finding: the person logs in although somebody else goes on; the command leaves a record without the number |
| B-090 | A shared device keeps a mark for each of its last few people, web and phone | `LoginEmailTesterIT.knownGap_bug1_…` turned round, F-025 AC-12.3 met |
| B-095 | One or two places an hour in a mailbox are kept for known devices | Test: the places of others are used up, the known device still gets its code |
| B-111 (new, Low; architect 2026-12-28) | A code from the reserve of a known device does not delay a request of somebody else, so that nobody else can notice it. Default D-38. Task T-5.6, `02-design.md` 14.1 | AC-B111.1 to .3: the answers for a registered number and for a number nobody has are the same in the minute after such a code |

Security at G-2: the three together, also whether the answer or its time now tells that a number is registered.

### Batch 6: Messages about an address
| Item | To do | Verified by |
|---|---|---|
| B-091 | The message to the old mailbox always has a place or goes out the next day, on all three ways; a share for each society. Default D-7 | `AccountMailLimitSecurityTesterIT.knownGap_…` turned round; F-025 AC-8.5, 9.5, 10.2 met |
| B-092 | As the architect decides | The screen, the mail and the server say the same time; F-025 AC-8.3 and 8.7 agree |
| B-097 | The first mail to a mailbox that nobody confirmed carries no name that another person typed. Default D-11 | Test for each such mail in three languages |
| B-096 | The other Society Admins are told also when a role changed shortly before | Test of the finding's case; F-025 AC-9.6 met |
| B-094 | Refused actions of a Society Admin are counted and recorded | `AdminLimitIT` extended |
| B-098 | People with an address of a wrong format are in the count "cannot log in" | Test with such an old address |
| B-112 (new, Low; architect 2026-12-28) | The message to a former mailbox does not get lost when the server stops right after the change: its address is stored first. Default D-40. Task T-6.7, `02-design.md` 14.5 | AC-B112.1 to .4: after a stop and a start the message goes out once; never twice; the address is gone with the result |
| B-113 (new, Medium; SEC-G2-1; architect 2026-12-28) | The place of the message to a former mailbox is taken with the change, on today or one of the next two days; without a place nothing is changed; the operator's command needs none. Default D-41 (changes D-7 and D-27). Task T-6.8, `02-design.md` 15.1 | AC-B113.1 to .7: every accepted change has its mail whatever happens afterwards; a refused change changed nothing; another society is not touched |
| B-114 (new, Minor; BUG-5 and D-7 against D-27; architect 2026-12-28) | A place belongs to a message, not to a try; the message to a former mailbox is tried for 3 days from the change, 9 times at most. Default D-42. Task T-6.9, `02-design.md` 15.2 | AC-B114.1 to .5: the scene of BUG-5; the mail server back after 40 minutes, 10 hours, 2 days; never twice |
| B-115 (new, Minor; BUG-4; architect 2026-12-28) | An ordinary stop gives back what has not started and waits 15 seconds for what is being sent, before the database closes; the container gets 60 seconds. Default D-43. Task T-6.10, `02-design.md` 15.3 | AC-B115.1 to .5: 20 ordinary stops on the started definition, none lost, none twice; the times fit |
| B-116 (new, Low; SEC-G2-2; architect 2026-12-28) | On the flat screens every new person whose number was looked at counts as one action of the Society Admin, also when nothing is changed. Default D-44 (changes D-18). Task T-6.11, `02-design.md` 15.5 | AC-B116.1 to .4: `AdminLimitIT` and `AdminRefusalsTesterIT` extended |
| B-117 (new; tester's remarks; architect 2026-12-28) | The lines of `change-email`: plain words, and "tell the person yourself" only when nothing waits. Default D-45. Task T-6.12, `02-design.md` 15.6 | AC-B117.1 to .3: `OperatorCommandIT` |

Security at G-2: full look at the change of an address, on all three ways. **Re-check (step 7d):** B-113 and B-116 on his own evidence; whether anybody inside a society can still bring about that a former mailbox is not told.

### Batch 7: Files
| Item | To do | Verified by |
|---|---|---|
| B-065. **Built, run 7b** | Virus scan of PDFs as ADR-017 describes. Default D-6 | Against a real scan service in a test container, with the harmless standard test file; service not reachable: a PDF is refused, pictures go on |
| B-084. **Built, run 7b** | An own text "please try again" when reading a picture takes too long, three languages | Test that forces the time limit |
| B-069. **Built, run 7b** | The files keep the order of the form | `NoticeFilesIT` and the same for expenses |

| B-120, B-119, B-121 (new, 2026-12-29). **Built, run 7a** | T-7.5 to T-7.9: one caller has 4 requests at work and 46 that wait, counted before the login check; 3 requests of a society wait for its lock; a refused read is asked again by the app, a change never; a refused change without a place counts or ends the change. Defaults D-46 to D-50 | AC-B120.1 to .10, AC-B119.1, AC-B121.1 to .3 (`02-design.md` 16.7, 16.8) |
| B-107 (new, 2026-12-28). **Built, run 7a** | T-7.4: a few files at the same time for each person, refused before the body is read; the test for SEC-G1-5. Default D-36 | AC-B107.1 to .7 |

Residents still attach no PDF. Security at the final run: B-065, B-107, B-120.

### Batch 8: Exports and push tokens
| Item | To do | Verified by |
|---|---|---|
| B-082. **Built** | A typed character code stays the typed text in Excel; README line about CSV | Two `knownGap_sec1_` tests turned round; F-012 AC-11.1 met |
| B-083. **Built** | An export over the time limit gets its own text and is counted | `ExportGateSecurityIT.knownGap_sec2_…` turned round; F-012 AC-11.9 met |
| B-085. **Built** | The flat export goes through `ExportGate` | 31st export in an hour refused, one at a time |
| B-044. **Built** | Push tokens are stored encrypted, the key is outside the database | The token is not readable in the database; old rows still work |
| B-102 (new, 2026-12-28). **Built** | T-8.5: no two secrets equal, no published value | AC-B102.1 to .3 |
| B-122 (new, 2026-12-29). **Built** | With T-8.6: the reason `TIMEOUT` in plain words in the lines of `change-email`. Default D-52 | AC-B122.1 (`02-design.md` 16.9): `SetupCommandWordsTest` |
| B-106 (new, 2026-12-28). **Built** | T-8.6: the migration step checks before it changes, and says the truth afterwards | AC-B106.1 to .3 |

### Batch 9: Notices and complaints
| Item | To do | Verified by |
|---|---|---|
| B-067. **Built** | Limit of normal notices for a society in 24 hours. Default D-3 | Two at the same moment take the last place once |
| B-074. **Built** | The place of a complaint can be taken away; hint beside the reason field. Default D-9. **Needs a migration:** the database allows a fixed list of kinds (V25) | The place is gone from the record, the history and the search |
| B-075. **Built** | A removed text cannot be found again from what stays, for every kind of text | One test for each kind |
| B-076. **Built** | Limit of steps that send a message, for a complaint and an hour. Default D-4 | Limit test; the step without a message still works |
| B-077. **Built** | The texts of the two limits name no number | Three languages |
| B-072. **Built** | "1 complaint is", "2 complaints are" in three languages; the text for a refused file names JPEG and PNG only | Template tests for 1 and 2 |
| B-118 (new, 2026-12-29). **Built** | With T-9.6: the text of `account-mail` speaks of changes, not of codes. Default D-51 | AC-B118.1 (`02-design.md` 16.9): three languages, web, phone and server |
| B-105 (new, 2026-12-28). **Built** | T-9.6: the limit text names the real time, three languages. Default D-35 | AC-B105.1, .2 |

### Batch 10: Billing and expenses
| Item | To do | Verified by |
|---|---|---|
| B-048. **Built** | A link without a date of its own shows no bill | `LinkReadsSecurityTesterIT.sec10_…_recorded` turned round |
| B-055, B-057. **Built** | One rule for all reasons: 5 to 200 characters after every kind of space at the ends is removed, server and screens | `ExpenseTesterIT.aReasonPadded…` turned round; F-007 AC-4.5, 6.3 met |
| B-050. **Built** | Titles are counted in characters | `OneTimeTesterIT.aTitleWithEmoji…` turned round; F-006 AC-1.3 met |
| B-049. **Built** | The bill PDF names the category as the screens do | `OneTimeTesterIT.categoryOnThePdf…` turned round; F-006 AC-6.4 met |
| B-059. **Built** | Four small texts | Text tests; three languages |
| B-052. **Built** | Earlier dues of the flat in one row, monthly and one-time bills. Default D-1 | `OneTimeSecurityTesterIT.theLateFeeBreakdown…_recorded` turned round; API, web, phone and PDF |
| B-060. **Built** | Message to every other Society Admin and Treasurer when the approval is switched. Default D-2 | Who gets it and who does not |

Security at the final run: B-048 and B-052 with an owner with and without a date and a tenant.

### Batch 11: Screens
| Item | To do | Verified by |
|---|---|---|
| B-043 | Flat labels in natural order (2 before 10) in every list, done once; no empty "Status" cell | List tests, also across two pages |
| B-022 | Import warnings in the order of the file; no name of a refused file left | Browser test |
| B-087 | Heading "Overdue" on the phone; words not broken at 390 px; 400 instead of 409 for two odd inputs | Tests and pictures |
| B-024 (part) | Pictures of the main screens in Hindi and Marathi for a native reader. The reading itself is the product owner's | Pictures in the phase folder; the item stays open until read |
| B-007, point O-4 only | The code already reads the stored token again before the one retry. Missing is a test for a token that changed in the meantime. DC-1 to DC-17 stay open | The new test |
| B-104 (new, 2026-12-28) | T-11.6: "System status" asks `GET /api/v1/status`, with a login. Default D-34 | AC-B104.1 to .4 |

## 4. What the architect decides (step 3)
1. **B-092:** which criterion gives way: the proof lives as long as the code, or the screen and the mail show the real time.
2. **B-004 with B-028, B-030, B-046 and B-093:** the proxy (an ADR, because it is a new part), where limits are counted so that they hold with two servers, all figures, how B-028 is solved (a clean-up or a check in the same transaction), migration as its own step, sizes of the pool and queue. No hosting provider is chosen, so the definition must not depend on one.
3. **B-089 with B-090 and B-095:** one design. It must not tell a stranger that a number is registered. ADR-006 amended.
4. **B-091 with B-096 and B-097:** the places for the message to the old mailbox, the share per society, how far back a role change counts.
5. **B-065:** the scan service, its image, memory and place in the start-up check; ADR-017 amended.
6. **B-073, B-044, B-072, B-052, B-060:** the way of the warning; key and change of the key; plural in Templates; the API change of the bill breakdown; the new message type (Phase 1 rule for new types).
7. **B-100** may be done with the change of the same code when it costs nothing; otherwise Phase 2.

## 5. Defaults applied (D-1 to D-53)
**APPROVED by the product owner on 2026-12-30, all 53 (D-1 to D-53), in writing: "I accept all".** This line is the state. "None is approved" and "product owner to review" in the table below, and at these 53 in older documents, were true when they were written. The defaults of the features have their own approval (section 8.3). D-14 approves the way (drafts, mails in English), not the Hindi and Marathi texts.

| # | Item | Default |
|---|---|---|
| D-1 | B-052 | One row "Earlier dues of the flat" with the amount only, for monthly and one-time bills |
| D-2 | B-060 (F-007 Q2) | The rule stays; every other Society Admin and Treasurer gets a message when the approval is switched on or off |
| D-3 | B-067 | 20 normal notices for a society in 24 hours |
| D-4 | B-076 | 10 steps that send a message, for a complaint and an hour |
| D-5 | B-089 (F-025 Q9) | A command for the operator with a call back. No button for Society Admins |
| D-6 | B-065 (F-008 Q7) | PDFs stay allowed for the committee and are scanned; without the scan service no PDF is accepted |
| D-7 | B-091 (F-025 N-7) | The message to the old mailbox is always sent, if need be the next day; a share for each society. *Changed 2026-12-28 by D-41 and D-42: its place is taken with the change, and a change without a place on three days is refused* |
| D-8 | B-025 | A public mirror with the same images, no account and no secret |
| D-9 | B-074 | The place of a complaint can be taken away like the other texts |
| D-10 | B-073 | A mail to an operator address from the settings, and a line in the log |
| D-11 | B-097 | The name is left out until the address is confirmed; names are not refused |
| D-12 | B-006, B-013 | Configurable permissions move to Phase 2, first batch; B-013 goes with them because it changes the same checks |
| D-13 | B-044 | Encryption of push tokens is built in this round |
| D-14 | New Hindi and Marathi texts | Drafts, like the ones of F-025; mails go out in English until they are approved |
| D-15 to D-24 | B-090, B-095, B-089, B-094, B-073, B-065, B-097, B-067, B-076, B-052 | Added by the business analyst 2026-12-28; question and default of each in `01-requirements.md` section 5. None is approved |
| D-25 to D-33 | B-089, B-092, B-091, B-096, B-073, B-004, B-065, B-050, B-097 | Added by the architect 2026-12-28; question and default of each in `02-design.md` section 0.3. None is approved. Look first at D-25 (the operator frees a number for one network address that the person reads out), with D-5 and D-17 |
| D-34 to D-37 | B-104, B-105, B-107, AC-B004.9 | Added by the architect 2026-12-28 after gate G-1; question and default of each in `02-design.md` section 13.8. None is approved. D-36 (how many files one person may move at the same time, and that it is built in this round) and D-37 (a short refusal of others during an attack with heavy pictures is accepted; its reason was corrected 2026-12-30, `02-design.md` section 17) are the ones to look at |
| D-38 to D-40, and the wording of D-26 | B-111, B-097, B-112, B-092 | Added by the architect 2026-12-28 before gate G-2; question and default of each in `02-design.md` section 14.8. None is approved. **D-38:** two codes of one number may be less than 60 seconds apart when one is from the reserve of a known device. **D-39:** the text of one code mail (a draft of the developer). **D-40:** the former address of a changed login is stored for every message to the former mailbox until it is sent, 3 days at most (it changes D-27). **D-26, said exactly:** the proof of a change lives at most 30 minutes after step one; a whole change takes at most **45 minutes** from its first code. "Up to 30 minutes in all" was not exact |
| D-41 to D-45 | B-113, B-114, B-115, B-116, B-117 | Added by the architect 2026-12-28 after gate G-2; question and default of each in `02-design.md` section 15.9. None is approved. **Look first at D-41** (it changes D-7 and D-27): a login address is changed only when the message to the former mailbox has its place on today or one of the next two days; otherwise nothing is changed and the person reads when to try again; the operator's command needs no place. **D-42:** such a message is tried for 3 days from the change, 9 times; a place of the day belongs to a message, not to a try. **D-43:** a stop of the server waits up to 15 seconds for e-mails that are being sent; the container gets 60 seconds instead of 40. **D-44** (changes D-18): on the flat screens one action counts for each new person. **D-45:** the lines of `change-email` |
| D-46 to D-53 | B-120, B-119, B-121, B-118, B-122, AC-B114.5 | Added by the architect 2026-12-29 in step 7f; question and default of each in `02-design.md` section 16.10. None is approved. **Look first at D-46:** one person has 4 requests at work on a server and 46 that wait up to 5 seconds, for every role, and the same holds for one network address without a login; what remains possible (several persons of several societies together, many addresses without a login, two servers) is accepted as Low. **D-47:** 3 changes of one society may wait for each other; the next reads "try again in a moment". **D-48:** a refused read is asked again by the app, a change never. **D-49:** the rest of B-119 is accepted. **D-50:** B-121. **D-51, D-52:** words. **D-53:** the notification log need not show the time of the next try |

**Held back, no safe default:** mail provider and sender domain (F-025 Q18), required CI jobs (B-088). F-012.1: answered 2026-12-30, planned as the next feature. Public or private repository: answered 2026-12-30, public for now (section 8.3).

## 6. Not in this round
| Items | Where |
|---|---|
| B-001, B-006, B-013, B-037, B-042, B-053, B-100, B-101, B-103 | Phase 2 |
| B-108, B-109, B-110 (new, proposals of `02-design.md` 11.3) | Phase 2 |
| B-014 (rest) | F-023 (Phase 3) and F-026 (Phase 2) |
| B-021 | First feature that shows or exports the audit log |
| B-031 | Phase 3, F-023 |
| B-036, B-088 | Product owner (section 8) |
| B-041 | Built; closes with the phone checks DC-9 and DC-12 |

Open Dependabot pull requests #10, #11, #13, #14, #15 and #21 are not part of the round. #21 is red. Their checks are older than F-025 and say nothing about today's code.

## 7. How the round ends
1. **Tester, final run** on the last commit: full backend suite, front-end tests and static checks, all browser tests twice on a new database as `hsp_app`, the update from V33 with data, web screenshot checks of Phase 1, the load test again if batches 2 to 4 or 7 changed the memory or the upload code (B-065 does), and the inbox time of `NotificationTimingTesterIT`.
2. **Security tester, final run:** the full checklist over the whole of Phase 1 (ADR-011), first what lies between the features, plus the points of batches 7 to 10.
3. **Manager:** `06-manager-review.md` in this folder: every item closed or sent back, criteria that were "partly" set again, README list and plan in line. Only Critical and High findings and Critical or Major defects block (ADR-008).
4. **One pull request** `phase/P1-phase-end-fix-round` → `housing_society_1`, opened by the Manager after his sign-off, merged by the product owner.

**Why one pull request and not several:** a stack would need the product owner to merge in order while the round runs, or each part would wait. The migrations follow each other, and the final run counts for one state of the code. The price is a large pull request; one commit for each item and the two gates keep it readable. Nothing is lost by the later merge, because no server is in use.

**The sign-off of the round is not the sign-off of Phase 1.** That one needs section 8 done, or moved by the product owner with a date.

## 7a. What gate G-1 did not run on the whole application
**Judgement of the Manager, 2026-12-28: the evidence is enough to close G-1.** In round 2 the security tester ran the real proxy settings against a stand-in for the application, with 50 connections, because memory was short. Alone that would not be enough: the API has 200 threads. But the same case runs against the real application in CI, twice, with more callers than it has threads: `ProxyLimitsIT` (230 slow callers, the whole application behind the real `Caddyfile`, and a permitted slow file arrives meanwhile) and `smoke.sh` (250, the whole server definition). Both are green in 52245576974; the Manager read the tests and the log.

The points below were run only with a stand-in, only by hand by the developer, before the repair, or not at all. **A stand-in does not count for them any more:**
| # | Point | Who, when |
|---|---|---|
| 1 | SEC-G1-1 again on the started server definition with the real application: at least 250 slow callers, HTTP/1.1 and HTTP/2, from at least two network addresses; others are answered within a second | Security tester, G-2 |
| 2 | On the started definition: a login with a code, a login on a known device, and `free-number` as the command in the container (batch 5 changes this way) | Tester, G-2 |
| 3 | On the started definition, because the repair changed the way of a file after the tester had run: a file of 5 MB is stored and fetched, one that is too large is refused, an export arrives | Tester, G-2 |
| 4 | Slow uploads, slow reading of stored files and slow reading of an export, with a login, against the real application, with the places of B-107 | Security tester, final run |
| 5 | Chrome behind the proxy: login, dues, a file up and down, an export, "System status" | Tester, final run |
| 6 | AC-B004.9 measured again (section 3), and the load test | Tester, final run |
| 7 | SEC-G2-3 again with the repair of B-120, on the started definition: one person of each role sends very many requests at the same moment; another society is answered about as fast as before (added 2026-12-29) | Security tester, final run |
| 8 | Normal use of web and phone never meets the new bound of B-120: the screens with the most requests, two tabs, two devices of one person (added 2026-12-29; the phone by its tests) | Tester, final run |

They need about 2.5 GB of free memory for the definition and nothing heavy next to it. A point that cannot be run is "not run" and comes back to the Manager.

**Result (Manager 2026-12-30, `06-manager-review.md`, 5.1 to 5.3):** points 2, 3, 5 and 8 passed. Points 1, 4 and 7 hold by the statement of the security tester and by tests in CI; their raw results were not saved. That is enough for the sign-off of the round, and they are measured again with saved results before other people can reach a server (B-136). Point 6: AC-B004.9 closed as accepted; **the load test of 120 minutes was not run** (B-136).

**Stay "not run", by anybody:** a real server, a real domain, a certificate of a public authority, a real mailbox, the device checks, IPv6, two servers behind one proxy, a strict profile as a whole server (its checks have unit tests).

## 8. Phase-end checks
### 8.1 Confirmed 2026-12-28 by the Manager (read in the code, the history and earlier reports; nothing was run)
| Check | Evidence |
|---|---|
| All Phase 1 features are merged | #19 (F-004), #20 (F-005), #22 (F-010), #23 (F-006), #24 (F-007), #26 (F-008), #27 (F-009), #28 (F-012), #29 (F-025) |
| F-010 T-E0 and T-E0b merged before a real mail host; README line "Set a FAILED request back to PENDING" | #22; README "Notification runbook"; encryption of the mail connection required in `application-staging.yml` and `application-prod.yml` and checked by `StartupSettingsGuard` |
| B-051, B-056, B-061 (#26), B-054, B-063, B-066, B-068 (#27) merged before residents could upload | Residents upload since F-009, which came with #27 |
| README and ADR-017 state the memory that passed the 120-minute load test: heap + 1,200 MB | README "Memory"; ADR-017, remark of 2026-12-26; F-009 sign-off |
| B-078 to B-081 and B-086 done; spreadsheet limits checked with Apache POI 6.0.1 | #28, #29; F-012 and F-025 reviews; ADR-010 |
| F-025 Done with B-010, B-017, B-045 and the limit part of B-014 | F-025 `06-manager-review.md` 4.2 |
| CI on the merge commit | Run 52153391726 on `53da07e9`: four jobs green. 1,624 unit tests, 2,118 integration tests (2 skipped, see below), 135 browser tests; `backend-integration` took 14 min 50 s |
| Inbox time of `NotificationTimingTesterIT` (B-047) | Same run: 3.2 s for 6,000 inbox items (limit 60 s) |

**Skipped tests in that run:** one is B-013. The other is `BillingAutoRunJobIT.notDueBeforeTheBillDay`, which skips itself from the 28th to the end of a month; the run was on the 28th. Compare "Tests run", not the number of skipped tests.

### 8.2 Closed by this round
All items of section 3; the final run of section 7. State 2026-12-28: batches 1 to 4 closed at gate G-1 (10 items); 40 items, gate G-2 and the final run pending. After the reports of gate G-2: five more items (B-113 to B-117), repaired before the gate closes. **State 2026-12-29: gate G-2 closed, batches 1 to 6 closed (26 items), 36 items and the final run open.** **State 2026-12-30: signed off, 60 items closed, B-007 and B-024 open.**

### 8.3 Left after the round: only the product owner can do these. Not run, not passed
State 2026-12-31, after his answers. The check of every phase-end condition: `06-manager-review.md`, part "Sign-off of Phase 1".

| What | Needed before |
|---|---|
| Mail provider and own sender domain (Q18); then OC-1 to OC-8 and a login with a code from a real mailbox | First real society |
| A server with domain and certificate; then the checks of batch 4 on it and the measurements of B-136 (with the load test of 120 minutes) | Anybody else reaches HSP |
| `HSP_OPERATOR_EMAIL` set and a warning seen in that real mailbox (B-073) | Anybody else reaches HSP |
| An e-mail address for every Society Admin | First real society |
| Phone checks: F-001 AC-7.3 and 7.5, DC-1 to DC-5 and DC-7 to DC-17, iPhone check (DC-6 is with F-026); DC-10 also needs a Firebase project and an Apple membership | First mobile release |
| README setup on a clean Windows computer in under 30 minutes (B-036). **Not run, not passed** | **Moved by the product owner on 2026-12-30:** after Phase 1, after the features that are still pending, to be named by him |
| Required CI jobs (B-088), ten names since batch 7: `backend`, `backend-integration-1`, `-2`, `-3`, `-4`, `frontend`, `e2e-1`, `e2e-2`, `e2e-3`, `server`. **Not answered, not set** (read from GitHub 2026-12-30 and 2026-12-31): **the only blocker of the sign-off that is left** | Phase 1 sign-off: set, or refused by him |
| Public or private repository | **Answered 2026-12-30: public for now,** because GitHub restricts CI on private repositories. Proposal: look at it again before the first real society |
| Reading and approval of the Hindi and Marathi texts (F-025 Q19, B-024) | First real society |
| Review of the defaults of F-006 (Q1 to Q13), F-007 (Q1 to Q19), F-008 (Q1 to Q25), F-009 (Q1 to Q32), F-012 (Q1 to Q23), F-025 (Q1 to Q17, Q19, N-1 to N-17). **APPROVED by the product owner on 2026-12-31, all 147:** [`defaults-to-review.md`](defaults-to-review.md). Not covered: the legal meaning of "defaulter" (B-141). Section 5 (D-1 to D-53) is approved since 2026-12-30 | Phase 1 sign-off |
| F-012.1 (bank statement upload): planned or not | **Answered 2026-12-30: planned, the next feature** (`PROJECT_PLAN.md` section 3, Phase 2) |
| Limit of the late fee, asked from the auditor of the society (F-005 Q9) | Late fee switched on |

None of these stops the round.
