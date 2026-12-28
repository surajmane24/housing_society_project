# Phase 1: phase-end fix round, plan
**Owner:** Manager · **Rules:** ADR-008 (blocking rule), ADR-011 (no stop between stages) · **Backlog and history of each item:** `docs/PROJECT_PLAN.md` section 5
**Planned:** 2026-12-28 · **Start commit:** `53da07e9` (pull request #29, F-025) · **Branch:** `phase/P1-phase-end-fix-round`, one for the whole round

**Order of the product owner, 2026-12-28:** "Set up the Phase 1 fix round, then run it without stopping, with the recommended defaults". The round goes from step to step without asking. Where an item waits for a product decision, the default of section 5 is built and recorded as "Default applied, product owner to review". No default is approved by this.

Status values: `Pending` · `Running` · `Built` · `PASS` · `FAIL` · `Not run`. Nothing is passed until its row says so with evidence. The repository is public: open weaknesses are described by their effect only.

## 1. Where Phase 1 stands
- All nine features of Phase 1 (F-004 to F-010, F-012, F-025) are Done and merged. No Critical or Major defect and no Critical or High finding is open.
- Open backlog items in the whole plan: 58. **45 belong to this round**, 13 do not (section 6).
- Closed by this comparison with the merged code: **B-023** (tests no longer rely on the order of audit rows, F-024 T-1 `8d77171`; the row was never closed). Every other open item was looked for in the merged code and is still open.
- No server is set up and none may be started for other people (README "Before any server").

## 2. Steps of the round
| Step | Who | What | State |
|---|---|---|---|
| 1 | developer | Batch 1 (CI) | Built 2026-12-28 (`03-dev-notes.md`, CI 52158737276 green twice); checked at G-1 |
| 2 | business-analyst | `01-requirements.md` in this folder: a few testable criteria for each item of batches 2 to 11, with the defaults of section 5; corrections to old criteria: F-009 AC-11.2 (B-074), F-005 AC-11.1 with AC-15.4 (B-052), F-007 AC-5.5 (B-060) | Done 2026-12-28 (`01-requirements.md`: 42 items, 166 criteria; the old criteria corrected in their feature files; new defaults D-15 to D-24, none approved; no question held back) |
| 3 | architect | `02-design.md` in this folder: the questions of section 4, ADR amendments, task list per batch, the numbers of the new migrations (the next free one is V34) | Done 2026-12-28 (`02-design.md`: 18 decisions, 56 tasks for batches 2 to 11, all 166 criteria mapped; migrations V34 to V42, none for batch 10; new ADR-019, amended ADR-006, ADR-016, ADR-017, ADR-018; F-025 AC-8.7 corrected for B-092; new defaults D-25 to D-33, none approved; no question held back; B-100 stays in Phase 2; a new CI job `server` comes with batch 4) |
| 4 | developer | Batches 2, 3, 4 (before any server) | **Built** 2026-12-28 (batches 2, 3 and 4): batch 2 Built 2026-12-28 (`03-dev-notes.md`, CI 52180620870); **batch 3 Built** 2026-12-28 (CI 52193378994); **batch 4 Built** 2026-12-28 (`03-dev-notes.md`, "Batch 4", CI 52211074996). Next: tester, gate G-1 |
| 5 | tester, then security-tester | **Gate G-1** over batches 1 to 4 | Tester part done 2026-12-28 (PASS WITH MINOR ISSUES, `04-test-report.md`, CI 52218937819). **Security-tester: FAIL** 2026-12-28 (`05-security-report.md`, part "Gate G-1"): 1 High (SEC-G1-1, an unauthenticated resource-exhaustion weakness in the server definition's request handling can make the whole API unavailable for every society; effect only — the method and the regression test are in the security-tester's out-of-band brief to the manager, not in the repository, because the finding is open and the repo is public), 3 Low (SEC-G1-2 to SEC-G1-4), and some points only read or not tested (section 5 of the report). Under ADR-008 the High blocks → **back to the developer**, then the gate again. **Developer, rework 1, 2026-12-28: repair built, gate to be run again** (`03-dev-notes.md`, "Gate G-1, rework 1"; CI 52239053802; server definition and tests only, so the tester does not have to run again). **Security-tester, round 2, 2026-12-28: PASS WITH RISKS** (`05-security-report.md`, part "Gate G-1, round 2", CI 52241541912 green in all eight jobs): SEC-G1-1 re-tested and **CLOSED**; remaining 1 Medium (B-107, accepted residual) and 4 Low (SEC-G1-2 to SEC-G1-5), none blocks. **Gate G-1 DONE.** **Architect, 2026-12-28: done** (`02-design.md` section 13; ADR-012 and ADR-019, "Ratified"): the amendments are ratified; BUG-1 to BUG-3 decided (B-104: `GET /api/v1/status` with a login, `/actuator` stays closed; B-105: the limit text names the real time; B-106: the step checks before it changes); AC-B004.9: the rest is acceptable, **the Manager closes it**; B-107: places for each person in the application, advised with batch 7; five proposed tasks (T-7.4, T-8.5, T-8.6, T-9.6, T-11.6); the design of batches 5 to 11 corrected, next free migration V37; new defaults D-34 to D-37, none approved. Next: manager (place B-101 to B-107, close finished items, hand over). After this gate: a pause; batches 5 to 11 are done on another system |
| 6 | developer | Batches 5, 6 (login and address) | Pending |
| 7 | tester, then security-tester | **Gate G-2** over batches 5 and 6 | Pending |
| 8 | developer | Batches 7 to 11 | Pending |
| 9 | tester, then security-tester | **Final run** (section 7) | Pending |
| 10 | manager | Review of the round, pull request | Pending |

One developer run for each batch. Each item has its own commit (`P1: dev — B-0XX <what>`), notes go to `03-dev-notes.md` in this folder. CI is green before the next batch starts. If a batch is too large for one run, the developer stops after a finished item and the next run goes on there.

**Why the business analyst and the architect come after batch 1:** B-099 needs neither, and every later batch adds tests.

## 3. Batches
| # | Batch | Items, in this order | Count | Design first? |
|---|---|---|---|---|
| 1 | CI | B-099, B-015, B-025 | 3 | No |
| 2 | Load and stored data on the server | B-062, B-046, B-093, B-028 | 4 | B-046, B-028 |
| 3 | Request limits (B-004, part 1) | B-004 | 1 | Yes |
| 4 | Server and proxy (B-004, part 2) | B-004 part 2, B-030, B-073 | 2 | Yes |
| | **Gate G-1** | | | |
| 5 | Nobody can be kept out | B-089, B-090, B-095 | 3 | Yes |
| 6 | Messages about an address | B-091, B-092, B-097, B-096, B-094, B-098 | 6 | Yes, except B-098 |
| | **Gate G-2** | | | |
| 7 | Files | B-065, B-084, B-069 | 3 | B-065 |
| 8 | Exports and push tokens | B-082, B-083, B-085, B-044 | 4 | B-044 |
| 9 | Notices and complaints | B-067, B-074, B-075, B-076, B-077, B-072 | 6 | B-072 |
| 10 | Billing and expenses | B-048, B-055, B-057, B-050, B-049, B-059, B-052, B-060 | 8 | B-052, B-060 |
| 11 | Screens | B-043, B-022, B-087, B-024 (part), B-007 point O-4 | 5 | No |
| | **Together** | B-004 is counted once | **45** | |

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

Security at G-2: full look at the change of an address, on all three ways.

### Batch 7: Files
| Item | To do | Verified by |
|---|---|---|
| B-065 | Virus scan of PDFs as ADR-017 describes. Default D-6 | Against a real scan service in a test container, with the harmless standard test file; service not reachable: a PDF is refused, pictures go on |
| B-084 | An own text "please try again" when reading a picture takes too long, three languages | Test that forces the time limit |
| B-069 | The files keep the order of the form | `NoticeFilesIT` and the same for expenses |

Residents still attach no PDF. Security at the final run: B-065.

### Batch 8: Exports and push tokens
| Item | To do | Verified by |
|---|---|---|
| B-082 | A typed character code stays the typed text in Excel; README line about CSV | Two `knownGap_sec1_` tests turned round; F-012 AC-11.1 met |
| B-083 | An export over the time limit gets its own text and is counted | `ExportGateSecurityIT.knownGap_sec2_…` turned round; F-012 AC-11.9 met |
| B-085 | The flat export goes through `ExportGate` | 31st export in an hour refused, one at a time |
| B-044 | Push tokens are stored encrypted, the key is outside the database | The token is not readable in the database; old rows still work |

### Batch 9: Notices and complaints
| Item | To do | Verified by |
|---|---|---|
| B-067 | Limit of normal notices for a society in 24 hours. Default D-3 | Two at the same moment take the last place once |
| B-074 | The place of a complaint can be taken away; hint beside the reason field. Default D-9. **Needs a migration:** the database allows a fixed list of kinds (V25) | The place is gone from the record, the history and the search |
| B-075 | A removed text cannot be found again from what stays, for every kind of text | One test for each kind |
| B-076 | Limit of steps that send a message, for a complaint and an hour. Default D-4 | Limit test; the step without a message still works |
| B-077 | The texts of the two limits name no number | Three languages |
| B-072 | "1 complaint is", "2 complaints are" in three languages; the text for a refused file names JPEG and PNG only | Template tests for 1 and 2 |

### Batch 10: Billing and expenses
| Item | To do | Verified by |
|---|---|---|
| B-048 | A link without a date of its own shows no bill | `LinkReadsSecurityTesterIT.sec10_…_recorded` turned round |
| B-055, B-057 | One rule for all reasons: 5 to 200 characters after every kind of space at the ends is removed, server and screens | `ExpenseTesterIT.aReasonPadded…` turned round; F-007 AC-4.5, 6.3 met |
| B-050 | Titles are counted in characters | `OneTimeTesterIT.aTitleWithEmoji…` turned round; F-006 AC-1.3 met |
| B-049 | The bill PDF names the category as the screens do | `OneTimeTesterIT.categoryOnThePdf…` turned round; F-006 AC-6.4 met |
| B-059 | Four small texts | Text tests; three languages |
| B-052 | Earlier dues of the flat in one row, monthly and one-time bills. Default D-1 | `OneTimeSecurityTesterIT.theLateFeeBreakdown…_recorded` turned round; API, web, phone and PDF |
| B-060 | Message to every other Society Admin and Treasurer when the approval is switched. Default D-2 | Who gets it and who does not |

Security at the final run: B-048 and B-052 with an owner with and without a date and a tenant.

### Batch 11: Screens
| Item | To do | Verified by |
|---|---|---|
| B-043 | Flat labels in natural order (2 before 10) in every list, done once; no empty "Status" cell | List tests, also across two pages |
| B-022 | Import warnings in the order of the file; no name of a refused file left | Browser test |
| B-087 | Heading "Overdue" on the phone; words not broken at 390 px; 400 instead of 409 for two odd inputs | Tests and pictures |
| B-024 (part) | Pictures of the main screens in Hindi and Marathi for a native reader. The reading itself is the product owner's | Pictures in the phase folder; the item stays open until read |
| B-007, point O-4 only | The code already reads the stored token again before the one retry. Missing is a test for a token that changed in the meantime. DC-1 to DC-17 stay open | The new test |

## 4. What the architect decides (step 3)
1. **B-092:** which criterion gives way: the proof lives as long as the code, or the screen and the mail show the real time.
2. **B-004 with B-028, B-030, B-046 and B-093:** the proxy (an ADR, because it is a new part), where limits are counted so that they hold with two servers, all figures, how B-028 is solved (a clean-up or a check in the same transaction), migration as its own step, sizes of the pool and queue. No hosting provider is chosen, so the definition must not depend on one.
3. **B-089 with B-090 and B-095:** one design. It must not tell a stranger that a number is registered. ADR-006 amended.
4. **B-091 with B-096 and B-097:** the places for the message to the old mailbox, the share per society, how far back a role change counts.
5. **B-065:** the scan service, its image, memory and place in the start-up check; ADR-017 amended.
6. **B-073, B-044, B-072, B-052, B-060:** the way of the warning; key and change of the key; plural in Templates; the API change of the bill breakdown; the new message type (Phase 1 rule for new types).
7. **B-100** may be done with the change of the same code when it costs nothing; otherwise Phase 2.

## 5. Defaults applied, product owner to review (none is approved)
| # | Item | Default |
|---|---|---|
| D-1 | B-052 | One row "Earlier dues of the flat" with the amount only, for monthly and one-time bills |
| D-2 | B-060 (F-007 Q2) | The rule stays; every other Society Admin and Treasurer gets a message when the approval is switched on or off |
| D-3 | B-067 | 20 normal notices for a society in 24 hours |
| D-4 | B-076 | 10 steps that send a message, for a complaint and an hour |
| D-5 | B-089 (F-025 Q9) | A command for the operator with a call back. No button for Society Admins |
| D-6 | B-065 (F-008 Q7) | PDFs stay allowed for the committee and are scanned; without the scan service no PDF is accepted |
| D-7 | B-091 (F-025 N-7) | The message to the old mailbox is always sent, if need be the next day; a share for each society |
| D-8 | B-025 | A public mirror with the same images, no account and no secret |
| D-9 | B-074 | The place of a complaint can be taken away like the other texts |
| D-10 | B-073 | A mail to an operator address from the settings, and a line in the log |
| D-11 | B-097 | The name is left out until the address is confirmed; names are not refused |
| D-12 | B-006, B-013 | Configurable permissions move to Phase 2, first batch; B-013 goes with them because it changes the same checks |
| D-13 | B-044 | Encryption of push tokens is built in this round |
| D-14 | New Hindi and Marathi texts | Drafts, like the ones of F-025; mails go out in English until they are approved |
| D-15 to D-24 | B-090, B-095, B-089, B-094, B-073, B-065, B-097, B-067, B-076, B-052 | Added by the business analyst 2026-12-28; question and default of each in `01-requirements.md` section 5. None is approved |
| D-25 to D-33 | B-089, B-092, B-091, B-096, B-073, B-004, B-065, B-050, B-097 | Added by the architect 2026-12-28; question and default of each in `02-design.md` section 0.3. None is approved. Look first at D-25 (the operator frees a number for one network address that the person reads out), with D-5 and D-17 |
| D-34 to D-37 | B-104, B-105, B-107, AC-B004.9 | Added by the architect 2026-12-28 after gate G-1; question and default of each in `02-design.md` section 13.8. None is approved. D-36 (how many files one person may move at the same time, and that it is built in this round) and D-37 (a short refusal of others during an attack with heavy pictures is accepted) are the ones to look at |

**Held back, no safe default:** mail provider and sender domain (F-025 Q18), F-012.1, public or private repository, required CI jobs (B-088).

## 6. Not in this round
| Items | Where |
|---|---|
| B-001, B-006, B-013, B-037, B-042, B-053, B-100 | Phase 2 |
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
All items of section 3; the final run of section 7. State: Pending.

### 8.3 Left after the round: only the product owner can do these. Not run, not passed
| What | Needed before |
|---|---|
| Mail provider and own sender domain (Q18); then OC-1 to OC-8 and a login with a code from a real mailbox | First real society |
| A server with domain and certificate; then the checks of batch 4 on it | Anybody else reaches HSP |
| An e-mail address for every Society Admin | First real society |
| Phone checks: F-001 AC-7.3 and 7.5, DC-1 to DC-5 and DC-7 to DC-17, iPhone check (DC-6 is with F-026); DC-10 also needs a Firebase project and an Apple membership | First mobile release |
| README setup on a clean Windows computer in under 30 minutes (B-036) | Phase 1 sign-off, or moved by him |
| Required CI jobs (B-088), with the job names from batch 1; public or private repository | Phase 1 sign-off |
| Reading and approval of the Hindi and Marathi texts (F-025 Q19, B-024) | First real society |
| Review of the defaults of F-006 (Q1 to Q13), F-007 (Q1 to Q19), F-008 (Q1 to Q25), F-009 (Q1 to Q32), F-012 (Q1 to Q23), F-025 (Q1 to Q17, Q19, N-1 to N-17) and section 5. First: F-025 Q9 with B-089 | Phase 1 sign-off |
| F-012.1 (bank statement upload): planned or not | Before Phase 2 is planned |
| Limit of the late fee, asked from the auditor of the society (F-005 Q9) | Late fee switched on |

None of these stops the round.
