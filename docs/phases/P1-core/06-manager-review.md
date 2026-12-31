# Phase 1 phase-end fix round: Manager review
**Author:** manager · One part for each decision; the review of the whole round (step 10) comes at the end of this file.
Gate G-1 was closed on 2026-12-28 without a part here: `fix-round-plan.md` sections 3 and 7a.

# Part "Gate G-2": batches 5 and 6, the rework 6b and the repairs B-113 to B-117
**Date:** 2026-12-29 · **Mode:** B · **State:** `4622dbae` (product code `c7d35546`)

## Verdict: APPROVED, gate G-2 is closed
No Critical or High finding and no Critical or Major defect is open. Batches 5 and 6 are closed: 16 items, B-089 to B-092, B-094 to B-098 and B-111 to B-117. **This is not the sign-off of the round or of Phase 1.**

**Not run, by nobody, and not passed:** a real server, a real domain, a public certificate, a real mailbox, the device checks. **D-1 to D-45: Default applied, product owner to review.** None is approved. D-41 is the first to look at.

## 1. Did each stage do what it was given?
| Stage | Handoff followed, input covered | Notes |
|---|---|---|
| Developer (batches 5 and 6, 6b, 7c, rework BUG-6) | Yes | The rework runs the count after the request has given its connection back; it differs from the text of design 15.5, and the tester agrees with it |
| Tester (G-2, two re-checks) | Yes | 42 criteria, then 24. Found BUG-6 (Major) in a repair and sent it back |
| Architect (sections 14 and 15) | Yes | Two points are left for him: AC-B114.5 contradicts 15.8, and 15.5 still describes the first way of counting |
| Security tester (G-2, re-check) | Yes, with one correction (section 3) | No final message, because the round was paused while he waited for CI. His report, tests and plan rows are complete in `4622dbae` |

## 2. Criteria
| Group | Criteria | Met | Partly | Not met |
|---|---|---|---|---|
| Batches 5 and 6, rework 6b | 42 | 42 (AC-B112.1 at the re-check) | 0 | 0 |
| B-113 to B-117 | 24 | 23 | 1 (AC-B114.5) | 0 |
| **Gate G-2** | **66** | **65** | **1** | **0** |

**AC-B114.5** asks for the time of the next try in the notification log. The log shows that the message waits, and each try. Nobody has to act while it waits, so it does not hold the gate. B-114 is closed with this criterion "partly"; the architect corrects the text or designs the field (step 7f).

## 3. What I checked myself
**I started no test and no server on this computer.** I read, and I used the results of CI.
| What | Result |
|---|---|
| Branch | Equal to `origin`; `housing_society_1` has nothing it does not have |
| CI 52429381688 (`4622dbae`), its log | Eight jobs green. 1,782 unit tests; 703 + 1,023 + 687 = 2,413 integration tests, none failed, 2 skipped as before; 71 + 64 browser tests; phone 462; the check of the packages is clean. 2,413 is 2,411 and the 2 tests of the security tester |
| The two tests of the security tester | Read, and found in the log as run and green. They assert what the report says: one mail for each former mailbox, the other society untouched; 40 people counted, 25 records |
| B-113 in the code | The place is asked for first, before the new address is looked at; only the operator's way asks for none; a day is taken all or none |
| B-116 in the code | The five endpoints that invite people on a flat stand inside the wrapper; the count is written after the end of the transaction |
| Tests since the start of the repairs (`c4c52b7e`) | None deleted, none switched off |
| Migrations | V34 to V38. **The next number is V39** |
| Red before the repair | Not repeated by me. It rests on the reports of the tester and the security tester |

**One correction to the security report, part "re-check", section 3 (SEC-G2-3).** The table says that the effect is weak without the login of a Society Admin. I compared it with the measurements outside the repository: other logins have an effect as well that is clearly more than that of ordinary requests, although smaller. **The severity stays Medium:** no stop, no data, it ends by itself, the author can be found, and B-107 is Medium with any login. But the repair must hold **for every role**, not only for a Society Admin.

## 4. Open points and their places
| Item | Severity | Place | Why |
|---|---|---|---|
| B-120 (SEC-G2-3) | Medium | **Batch 7, first run, right after T-7.4.** The architect designs it first (step 7f) | One person must not be able to slow other societies. T-7.4 builds the class it needs, so later it would open and test the same code twice. Batches 8 to 10 add more requests that change data, and the final run then checks it on the whole application. It does not block: ADR-008 |
| B-119 (BUG-8) | Low | Batch 7, with B-120 | The same crowd is the cause. The architect says whether something is left to build afterwards |
| B-121 (SEC-G2-4) | Low | Batch 7, with B-120 | Small, and the class for it exists (`ActionLimiter`) |
| B-118 (BUG-7) | Minor | Batch 9, with T-9.6 (B-105) | The other limit texts in three languages change there |
| B-122 (new): the reason `TIMEOUT` has no plain words in `change-email` | Low | Batch 8, with T-8.6 (B-106) | That task works on the lines of the operator commands |
| AC-B114.5 | none | Architect, step 7f | My advice: correct the text, build nothing |

The places of B-111 to B-117 (batches 5 and 6) are confirmed.

## 5. What the next batches get
- **Batch 7 is two developer runs. Run 7a: the fourth part of the integration tests (next point), T-7.4 (B-107), then the tasks of B-120, B-119 and B-121. Run 7b: T-7.1 (B-065, V39), T-7.2 (B-084), T-7.3 (B-069).** 7a comes first because it holds the two Medium points about load and the virus scan makes every upload longer: it should be built on the new places. CI is green between them.
- **CI time.** With the same tests `backend-integration-1` and `-2` took between 7:21 and 12:30; the limit is 13:00. The three parts are level already (368, 381 and 397 seconds of tests in 52429381688), so moving a package only moves the problem. **The run of the commit that closed the gate, 52515658056, was green, but `e2e-2` took 13:41 and broke the limit:** the commit changed documents only, and every step of the job was slower than before, so it was a slow computer of CI. **Batch 7 begins with a commit of its own for a fourth integration part, before it adds a test;** `e2e` gets a third part when it happens again, at the latest with batch 11. Figures and proposal: `fix-round-plan.md` section 3. The new names go to the product owner (B-088).
- **The final run** gets two more points: 7 and 8 of section 7a in `fix-round-plan.md`.

## 6. Plan update
Step 7e Done, step 7f (architect) new. 62 items in the round: 26 closed, 36 open. 217 criteria, 111 judged, 106 to go, and the ones the architect adds in step 7f. Next: architect.

## ▶ START NEXT AGENT
See the end of the note "manager → architect (gate G-2 closed)" in `HANDOFF.md`.

# Part "Final sign-off": the whole round (step 10)
**Date:** 2026-12-30 · **Mode:** C · **State:** `3b0f3247` (product code `8e7534b1`, build tool `7fb0e96f`, last changed test `90efffc9`)

## Verdict: APPROVED. The fix round is signed off
No Critical or High finding and no Critical or Major defect is open (ADR-008). **60 of 62 items are closed (34 now), 2 stay open, none is sent back.**

**Condition C-1 is met.** The first run of this review, 52772912093, was red in one unit test, so I held the pull request back and sent B-139 to the developer (section 4.1). It is repaired in `fe6915a3`; CI 52779747619 on that commit is green in all ten jobs. The pull request is opened when the run of the commit with this text is green too. The product owner merges it.

**This is not the sign-off of Phase 1.** That one needs the points of the product owner (`fix-round-plan.md` 8.3).

**Not run, and never to be read as passed:** the load test of 120 minutes for the present code; a real server, a real domain, a public certificate, a real mailbox; the phone checks DC-1 to DC-17 and a push to a real phone; IPv6; two servers behind one proxy.

**D-1 to D-53: Default applied, product owner to review. None is approved** (section 7).

## 1. Did each stage do what it was given? (step 7f to step 9)
| Stage | Input covered | Notes |
|---|---|---|
| Architect, section 16 | Yes | 16 criteria. The corrected text of AC-B107.6 is confirmed: the place is counted before the login check, where only the person is known |
| Developer, batches 7 to 11 | Yes, 121 criteria | Two points for me: 5.4. No release note for V34, V35, V41 and V42 in the README; I added a short one |
| Tester, final run | Yes | 121 of 121 met. Found one old expectation that B-043 should have changed, and repaired it with the criterion. Reports openly what did not run |
| Architect, section 17 | Yes | 5.2 |
| Security tester, final run | Yes, but the raw results of the load points were not saved, and the report was written down by the coordinating session from the hand-back | 5.1 |

## 2. Count
| | Items | Closed before | Closed now | Open |
|---|---|---|---|---|
| Batches 1 to 4 | 10 | 10 | | 0 |
| Batches 5 and 6 | 16 | 16 | | 0 |
| Batches 7, 8, 9, 10 | 7, 7, 8, 8 | | 30 | 0 |
| Batch 11 | 6 | | 4 | **2:** B-024 (a reader of Hindi and Marathi), B-007 (real phones; its point O-4 is done) |
| **Together** | **62** | **26** | **34** | **2** |

**Criteria: 232, not 233.** The five items of gate G-1 brought 19 criteria, and I had added them up as 20. Judged: 45 at G-1, 66 at G-2, 121 in the final run. **231 met, 1 partly: AC-B004.9, accepted.** AC-B114.5 was partly at G-2; with the text the architect corrected (the log shows that a message waits, and each try) it is met.

## 3. Traceability of the 36 items of batches 7 to 11
Design and task: `02-design.md` sections 4, 5, 13 and 16. The test of each criterion: `04-test-report.md`, "Final run", section 5. **S** = I opened code and test myself.
| Item | Criteria | Commit | Main test | Result |
|---|---|---|---|---|
| B-107 **S** | 7 | `0436eca3` | `FileTransferPlacesIT`, `ProxyLimitsIT` | PASS, closed |
| B-120 **S** | 10 | `0436eca3`, `c7331bbe`, `ec082a4d` | `OneCallerFloodIT`, `CallerPlacesIT`, `SocietyWaitsIT`, `retry.test.ts` | PASS, closed |
| B-119, B-121 | 1 + 3 | `d4ce244c`, `730009de` | `AdminLimitIT`, `FormerMailboxPlaceIT` | PASS, closed |
| B-065 **S** | 6 | `9bf460fe` | `FileScanIT`, `ClamAvScannerIT` | PASS, closed |
| B-084, B-069 | 3 + 3 | `e30bfa55`, `37c3466e` | `PictureTimeLimitIT`, `NoticeFilesIT`, `ExpenseFilesIT` | PASS, closed |
| B-082, B-083, B-085 | 3 + 3 + 3 | `9854de3b`, `926ec36d`, `ef3fe746` | `SpreadsheetSecurityTest`, `ExportTimeLimitIT`, `FlatExportGateIT` | PASS, closed |
| B-044 **S** | 4 | `0804bbc5` | `PushTokenCipherIT`, `DataCipherTest` | PASS, closed |
| B-102, B-106, B-122 | 3 + 3 + 1 | `6ee76eff`, `0ce0b793` | `StartupSettingsGuardTest`, `MigrationStepIT`, `SetupCommandWordsTest` | PASS, closed |
| B-067, B-076 | 4 + 4 | `331d02c9`, `e399e6fe` | `NoticeLimitIT`, `ComplaintUpdateLimitIT` | PASS, closed |
| B-074, B-075 **S** (V41) | 4 + 3 | `6c0d7ce6`, `6d6eab91` | `ComplaintRemovedTextIT` | PASS, closed |
| B-077, B-072 | 3 + 4 | `484745f3` | `LimitTextsTest`, `TemplateVariantTest` | PASS, closed |
| B-105, B-118 **S** (test) | 2 + 1 | `9b9e5a48` | `describeError.test.ts`, `LimitTextsTest` | PASS, closed |
| B-048 **S**, B-052 **S** | 2 + 6 | `804e2b53`, `9c71dfe9` | `LinkWithoutDateIT`, `LateFeeDetailsIT`, `LateFeeReadersTesterIT` | PASS, closed |
| B-055, B-057 **S** | 3 + 2 | `96a7599f` | `ReasonFieldsTest`, `ReasonRulesTest`, `reason.test.ts` | PASS, closed |
| B-050, B-049, B-059 | 3 + 2 + 4 | `7f44f602`, `f166f1c3` | `OneTimeTesterIT`, `expenses.test.ts`, `JsonBodyLimitIT` | PASS, closed |
| B-060 | 5 | `0696a998` | `ExpenseApprovalSwitchIT` | PASS, closed |
| B-043 **S** (V42) | 3 | `66cf626c` | `NaturalOrderIT` | PASS, closed |
| B-022, B-087 | 2 + 3 | `bc01f3fa`, `7b654cbe` | `FlatImportIT`, `QueryValueWalkIT` | PASS, closed |
| B-104 **S** | 4 | `f6bd31da` | `StatusIT`, `StatusWithoutDatabaseIT` | PASS, closed |
| B-007, point O-4 | 2 | `a7ad8639` | `renewalAfter429.test.ts` | Point done, **item open** |
| B-024, pictures | 2 | `52a4ae38` | 128 pictures | Pictures made, **item open** |

## 4. What I checked myself
I read code, tests and the results of CI. I started no test, no server and no measurement here.
| What | Result |
|---|---|
| Branch | Equal to `origin`; `housing_society_1` is still at `53da07e9`, where the round began |
| CI | 52770361087 on `3b0f3247`: **green in all ten jobs.** From its log: 1,929 unit tests; 517 + 710 + 426 + 908 = 2,561 integration tests, none failed, 2 skipped as before; browser 54 + 42 + 40 = 136; phone 486; the check with 250 slow callers in the job `server`. Longest job 11:52 (`backend-integration-1`, limit 13:00). The tests I name below ran in it |
| CI of the final run, looked up on GitHub | 52655121339 and 52681461811 green in all ten jobs; 52689035224 red in `backend-integration-4` only, as the tester says |
| Tests against `housing_society_1` | **No test file deleted.** 2,978 test methods in the backend, 2,564 before. The skips and conditions are the same lines as before the round (the one switched-off test is B-013). No `skip`, `only` or `fixme` in web, phone and shared, no retry, no step of CI that may fail |
| Test methods that are gone | 16 names. I looked at each: renamed, turned round because the gap is closed, or moved. The two for reasons went to one table of 38 examples that server and apps share |
| Changed expectations | They follow from criteria. **One change of method, no change of limit:** `OneTimeTimingIT` takes the middle of three measurements instead of one (`5b4f92cd`); a single slow measurement no longer makes it red. I accept it, and name it because it is the only one of its kind I found |
| B-120, B-107 in the code | The place is taken before the login check and given back in every case, also after an answer that goes on. The person comes from a token with a valid signature; every other request counts for its address |
| B-065 | A PDF is stored only after "clean"; every other answer, and none, refuses it. V39 is the second guard in the database |
| B-048, B-052 | A tenant's link without any date gives nothing. The hidden rows are one sum; list, details and PDF use the same rule |
| B-075 | V41 also replaces the values that were made from texts removed earlier |
| B-055 | The test looks at every form of the application, so a new reason field without the rule is red |
| Public repository | In the changes I found no local path, no key and only invented addresses |

### 4.1 The red run 52772912093, and B-139 (Minor)
**What failed:** one of 1,929 unit tests, `LoginCodeDispatcherTest.aTemporaryErrorIsTriedThreeTimesAndGivenUpWithOneLine`, line 153. It wants more than 40 ms between the first and the second try of a mail; it measured 0.12 ms.

**Cause, read in test and code:** HSP plans the tries from the moment the sending begins (in the test after 0, 60 and 180 ms). The test measures from the moment the first try has arrived at the fake sender. When the first try arrives late, the second one is already due and follows at once, and the distance is almost zero. So on that computer the first try ended 60 ms or more after the beginning. **Supposed, not proven:** a pause of the computer; the report of the test does not say what the time went into.

**Judgement:** the product does what it should; the test measures from the wrong point. Line 154 has the same weakness. The test is from F-025 and the same as on `housing_society_1`, so the round did not bring it in. The code is the same as in 52770361087, which was green.

**Repair (developer):** take the time before the sending begins and measure every try from there: the second not before 60 ms, the third not before 180 ms. That is stricter than today and does not depend on the speed of the computer. No limit is lowered, nothing is skipped, and the run is not simply started again. Look for other tests that measure from the first event instead of the beginning.

### 4.2 B-139 checked: CLOSED (2026-12-30, step 10b)
- **The change:** `git diff bdcaeb96..fe6915a3` touches one test method and documents. No product code, no setting, nothing skipped.
- **Stricter, read in the test:** the time is taken just before the sending begins. The second try may not come before 60 ms (was: 40 ms after the first), the third not before 180 ms (was: 160 ms after the first). HSP plans from a later moment, so a right product can never be too early.
- **The proof of the developer fits the code:** with a late first try the old form is red and the new one green; when the product waits 15 ms too little, only the new form sees it. I did not repeat these tries; they rest on his notes ("Step 10a").

**Five other tests with a related weakness: B-140, Low, first batch of Phase 2.** Three in `NotificationStopIT` (they came with B-115 of this round), one in `explore.spec.ts`, one in `auth.spec.ts`. They need a pause of 0.4 to 2 seconds at one certain place to go red. None measures from the wrong point like B-139, and no red run of theirs is known to me, so they do not hold the pull request. **When one goes red before that, it is repaired then; the run is not simply started again.**

## 5. Decisions
### 5.1 Points 1, 4 and 7 of section 7a: enough for this sign-off, not enough for a server
**The gap is real.** Nobody can check the statement of the security tester afterwards, and I only have it at second hand. I do not write "passed with evidence" for these three points.

**Why it carries the sign-off all the same:**
- What the points protect is held by tests in CI on the real application behind the real settings of the proxy: slow callers without and with a login, slow files of one person while another one stores a file (`ProxyLimitsIT`), one caller (Society Admin, Treasurer, resident, or without a login) with very many requests while the connections are counted (`OneCallerFloodIT`), and 250 slow callers against the whole started definition (`smoke.sh`). They run with every push, and I read them.
- Point 1 was also green at gate G-2, with a report of its own.
- The statement says the same as these tests, and nothing contradicts it.
- The sign-off puts nothing into use. No server exists, and none may be opened before the list in the README is done.

**What stays without proof:** how much slower others become on a whole server under points 4 and 7. CI counts places and connections, not that.

**So: measured again, with the raw results saved, before other people can reach a server (B-136).** Not now: a laptop that is short of memory gives figures that say little about a server, and the answer can only change a figure in the settings or the size of the server.

### 5.2 AC-B004.9 and D-37: closed as partly met, the rest accepted
**The condition I had set was met.** The item opened on 2026-12-30, and it does not close because the condition was not met; it closes because I accept the rest. The architect changed the first condition after he knew the result. That is a weakness and stays written down. I accept the new line for these reasons:
- I checked his figures in the code: 2 pictures at a time, 6 seconds for one picture, 5 slow pictures in an hour, counted for each person. That gives 15 seconds for each person of the crowd. The line does not come from the measured second.
- My old line of 30 seconds came from one run and was never computed.
- The other three conditions, which I would call the important ones, were not met: every next try was stored, no restart, 7 of 192 refused against 7 of 191 before.

**Two reservations.** The figure for "clearly more" (twice as many) is chosen and not computed; the conditions 2 and 3 have to catch what it lets through. And that second 32 had this cause is supposed: the tool did not keep the answer code. The tool gets that (B-135).

**D-37 stays a default.** If the product owner does not accept it, the remedies with their sizes are in `02-design.md` 17.5.

### 5.3 The load test of 120 minutes: not run
It was stopped after 11 minutes, because the laptop was short of memory. **It is not passed and not failed.** The run of 15 minutes shows that the memory is not higher than before; it cannot show slow growth. The last complete run is the one of F-009, before batches 2 to 4 and 7.

It does not block: no defect is known, and no server is in use. **It is run before other people can reach a server,** on that server or on a computer of its size (B-136). It stands in the README list, so nobody can overlook it.

### 5.4 Two deviations of run 7a
- **Two more locks of a whole society are counted** (settings of notifications, reminders of dues). **Confirmed.** The design named four places and gave the rule that every lock a whole society waits for goes through the same count; these two are such locks. In normal use nobody notices. ADR-019 names them. It is part of D-47.
- **T-7.4 and T-7.5 in one commit.** The rule of the round was one commit for each item. **Accepted, not repeated:** both tasks are the same new filter, their criteria have separate tests, and pushed history is not rewritten. The price: B-107 and B-120 can only be taken back together.

### 5.5 Smaller deviations of batches 7 to 11
Accepted: a network of its own for the virus check, V41 also cleaning older removals, new bills numbered in natural order, `paymentStatus` as an additional field of the API, the check of odd values at every address. For the product owner, with the defaults: replies count one by one (D-4), words for more reasons of a mail (D-52), no "Open" button in the message of B-060 (D-2).

## 6. Open points and their places
| Item | Severity | Place |
|---|---|---|
| B-125, B-124 | Medium, Minor | First batch of Phase 2, **fixed before the first real society** (as the security tester proposes) |
| B-129 | Minor | **First screen item of Phase 2** (as the tester proposes); B-131 and the screens of B-133 with it |
| B-123 | Low | Phase 2, first batch, with B-125 |
| B-127, B-128, B-132 | Low | Phase 2, first batch, with B-103 |
| B-130 | Low | With the reading of B-024, before the first real society |
| B-133 | Low | Phase 2, first batch; the CI part with the first feature that adds to part 4. Its README sentence is written |
| B-134 | Low | Phase 2, first batch, **and before other people can reach a server** |
| B-126 | | Closed: the same as B-110 |
| **B-135** (new, design 17.6) | Low | The tool `HeavyPictures`: before its next run |
| **B-136** (new, design 17.6 and 5.1, 5.3) | Medium | The measurements, **before other people can reach a server** |
| **B-137** (new, the rest of B-120 and B-107) | Medium | Phase 2, **before a second society uses one server.** The architect says Low, the security tester Medium; I take the higher one |
| **B-139** (new, 4.1) | Minor | **Closed** (4.2) |
| **B-140** (new, 4.2) | Low | Phase 2, first batch |
| **B-138** (new) | Low | The architect ratifies the developer's notes in ADR-012, ADR-016 and ADR-017 |

## 7. All defaults (D-1 to D-53)
**APPROVED by the product owner on 2026-12-30, all 53: "I accept all".** The next line and "None is approved" in the verdict above are the state before that answer.

Before 2026-12-30: none was approved. Look first at D-46, D-41, D-6, D-4, D-24 and D-37.
| # | In one sentence |
|---|---|
| D-1 | A resident sees the late fee of older bills he may not see as one row, "Earlier dues of the flat", with the amount only |
| D-2 | When somebody switches the approval of expenses on or off, every other Society Admin and Treasurer gets a message; the switch itself stays allowed |
| D-3 | A society can publish 20 normal notices in 24 hours |
| D-4 | The handlers of a complaint can do 10 steps in an hour that send a message |
| D-5 | When a number is blocked by somebody else's requests, the operator frees it with a command after a call back; Society Admins get no button |
| D-6 | The committee may attach PDFs, each one is checked for viruses, and without the check no PDF is accepted |
| D-7 | The former mailbox is always told about a changed login address, if need be on a later day (changed by D-41 and D-42) |
| D-8 | The tests on GitHub fetch their images from a public mirror, without an account |
| D-9 | The place of a complaint can be removed like its other texts |
| D-10 | Warnings to the operator go by mail to an address in the settings, and into the log |
| D-11 | A mail to an address that nobody confirmed names no person |
| D-12 | Configurable permissions come in the first batch of Phase 2 |
| D-13 | The push tokens of the phones are stored encrypted, already in this round |
| D-14 | New Hindi and Marathi texts are drafts, and mails go out in English until they are approved |
| D-15 | A shared device remembers the last 5 people who logged in on it |
| D-16 | Of the 10 login mails an hour of a mailbox, 2 are kept for known devices |
| D-17 | The operator may free the number of any registered person, calls that number back, and a resident asks through his Society Admin |
| D-18 | Refused actions of a Society Admin count in the same 50 an hour as the others (made exact by D-44) |
| D-19 | A warning to the operator is repeated at most once in 24 hours, with one more when it is over, in English |
| D-20 | PDFs that were stored before the virus check are not checked later |
| D-21 | When two people share an unconfirmed mailbox, the mail names neither, and each code works only where it was asked for |
| D-22 | Urgent notices do not count in the 20 and keep their own limit of 3 |
| D-23 | The 10 steps of D-4 count for all handlers of a complaint together, without the person who raised it |
| D-24 | The row "Earlier dues of the flat" is shown to tenants for bills before their move-in and to owners for bills before their date; the committee sees every row. A new resident can roughly estimate the earlier unpaid amount from it where the rate is printed |
| D-25 | The operator frees a number for one network address only, which the person reads out, for 30 minutes |
| D-26 | A change of the login address takes at most 45 minutes from its first code, and its proof lives at most 30 |
| D-27 | 40 of the 200 account mails a day are kept for messages to former mailboxes, each society has a share, and the former address is kept 3 days at most (changed by D-40 to D-42) |
| D-28 | The other Society Admins are told about a changed login when the person had a committee role in the 7 days before or gets one in the 7 days after |
| D-29 | The operator is warned after an hour of failing work on a complaint, at memory above 90 % for 5 minutes, or at memory that rises for 12 hours; 20 mails a day at most |
| D-30 | The figures of the limits for heavy requests are those in the README, and a normal request may have 64 KB |
| D-31 | Without the virus check a server takes no PDF but does everything else, and stored PDFs are not checked again when new signatures come |
| D-32 | A joined emoji counts as its parts in the length of a text |
| D-33 | The name of a society may stand in a mail to an unconfirmed address |
| D-34 | Everybody who is logged in can ask "System status", and the answer is one word |
| D-35 | A person who meets a limit reads how long he really has to wait |
| D-36 | One person can send 3 files and fetch 8 files at the same moment |
| D-37 | While several members upload heavy pictures together on purpose, somebody else may read "try again" now and then, and his next try works; the reason was corrected on 2026-12-30 |
| D-38 | Two codes for one number may be less than 60 seconds apart when one of them is from the reserve of a known device |
| D-39 | The mail with the code for a change says that it confirms a change of the login address at the society, without a name |
| D-40 | HSP keeps the former address of a changed login until the message to it is sent, 3 days at most |
| D-41 | A login address is changed only when the message to the former mailbox has a place today or on one of the next two days; otherwise nothing is changed. The operator's command needs no place |
| D-42 | HSP tries for 3 days, 9 times at most, to tell a former mailbox |
| D-43 | A stop of the server waits up to 15 seconds for mails that are being sent, and the container gets 60 seconds |
| D-44 | On the flat screens each new person whose number was looked at counts as one action of the Society Admin |
| D-45 | The command `change-email` says in plain words what waits and what was not sent |
| D-46 | One person has 4 requests at work and 46 waiting at the same moment, whatever his role; what several people together can still do is accepted |
| D-47 | Up to 3 changes of one society wait for each other, and the next one reads "try again in a moment" |
| D-48 | The app repeats a refused read by itself, twice at most, and never a change |
| D-49 | With very many requests at the same moment a Society Admin may get up to 40 people over his 50, once in the hour, all recorded |
| D-50 | A change of an address that is refused for lack of a place counts as an action of the Society Admin, and an own change starts again |
| D-51 | The words of that refusal: "No more address changes can be made today. Nothing was changed. Please try again in …" |
| D-52 | The words when a mail server does not answer: the message may have arrived and is not sent again |
| D-53 | The notification log does not show the time of the next try |

## 8. Plan update
`fix-round-plan.md` step 10 done; `PROJECT_PLAN.md`: 34 items closed, B-123 to B-138 placed, B-139 closed, B-140 new, milestone M1, the phase-end checks, a risk and the status log. README: the list "Before any server" is in line with the state, and the release notes of V34, V35, V41 and V42 are there.

**Next:** the product owner reviews and merges the pull request. Then his points of `fix-round-plan.md` 8.3, then the sign-off of Phase 1, then Phase 2.

## ▶ START NEXT AGENT
See the end of the note "manager → product owner (B-139 closed, pull request)" in `HANDOFF.md`.

---
# Part "Sign-off of Phase 1"
**Date:** 2026-12-30, second check 2026-12-31, third and fourth check 2027-01-01 · **Mode:** phase sign-off (ADR-008) · **State:** `f392bfe4` on `housing_society_1`, plus the raised packages of `7875f8aa`, checked at `340d177a` · **Branch:** `phase/P1-sign-off`

## Verdict (fourth check, 2027-01-01): PHASE 1 SIGNED OFF
The one blocker of the third check, B-142, is gone. Every condition for the sign-off is met, and Phase 1 is closed.

| Condition (ADR-008, `PROJECT_PLAN.md` section 3) | State | Evidence |
|---|---|---|
| All features of the phase Done and merged | Met | Section 2, row 1 |
| No open Critical or High finding | **Met** | B-142, below. The copy of `ws` in Next.js is published as High; the security tester rates it Low here, because production neither loads nor reaches it (B-144). I follow that |
| No open Critical or Major defect | Met | Backlog; B-143 and B-146 are Minor and concern tests |
| Conditions of the product owner: B-088, the 147 defaults, B-036, public or private | Met, B-036 moved by him | Section 1 |
| All ten CI jobs green | **Met** | Run 53038812145 on `340d177a`: ten of ten, looked up on GitHub |

**B-142, checked and closed:**
- The change is three lines of `pnpm.overrides` in `package.json` and the lock file. No exception, no lower level of the audit, no product code.
- I ran `pnpm audit --audit-level moderate` myself: no known weakness.
- `glob` 15 is a new major version for test tools of the phone app: unit tests, lint, type check, web build and phone export are green (`03-dev-notes.md`, step 10b). I did not repeat these; CI ran the tests again.
- Security tester: PASS WITH RISKS, two Low points (`05-security-report.md`, "Re-check of B-142"). What was not checked is in section 4 of that part.
- The red run 53033359528 on `c8a6f136`: one job, `backend-integration-2`, in the step of the audit, with exactly these 4 High, 1 Moderate and 1 Low. The other nine jobs were green.

**New numbers:** B-144 (SEC-B142-1, Low, Phase 2, first batch), B-145 (SEC-B142-2, Low, before other people can reach a server), B-146 (the slow first phone test, Minor).

**Can a test hold up a merge now? Yes, two can.** B-143 was red once in CI. B-146 was never red in the 11 CI runs I looked at, but CI always starts without stored results, and the whole file took 9 to 16 s there, with a limit of 15 s for each test. Both become the first developer task of F-012.1, before T-0. They do not block this sign-off: the product is not at fault. If one is red on this pull request, the repair comes here first.

**Signed off does not mean checked everywhere.** Not run and not passed: the load test of 120 minutes for the present code and the repeated load checks of security (B-136); a real server, domain, certificate and mailbox; the phone checks (B-007); the timed setup (B-036). Open: the Hindi and Marathi texts (B-024) and the legal meaning of "defaulter" (B-141). Nobody else may reach a server, and no real society may start, before the points of `PROJECT_PLAN.md` section 3 are done.

**Next:** the pull request is opened when the ten jobs are green on the commit of this review; the product owner merges it; then the developer starts F-012.1.

### State of the third check, 2027-01-01 (kept as it was): NOT SIGNED OFF, one new blocker: B-142
**All four conditions of the product owner are met.** B-088 is set and closed. What stops the sign-off is new and is not his:

**B-142: four High advisories in one package (`ws`), published on 2026-12-31 between 00:19 and 00:23 UTC,** after the last green run of this branch (52832726440, 2026-12-30). ADR-008 says that an open High finding blocks, and nobody has assessed or repaired this one yet.

| What I looked at, 2027-01-01 | Result |
|---|---|
| `pnpm audit --audit-level moderate` on this branch (packages are the same as on `housing_society_1`) | **Red:** 4 High (`ws` 7.5.15 and 8.23.2, two advisories each), 1 Moderate and 1 Low (`glob` 14.0.9) |
| Where the packages are used | `ws`: the tools of the phone app (Expo, Metro, React Native) and, in web and shared, the test tool jsdom only. The audit of the production packages lists no path from web. `glob`: tools of the phone app. I read the list of paths; I did not check the finished phone app |
| Fixed versions | `ws` 7.5.16 and 8.23.4, `glob` 15.0.14; all three are published |
| CI | The audit is a step of `backend-integration-2`, which is a required job since today. All eight runs of the update robot of 2026-12-31 are red in this job, seven of them in the audit (in the four whose output I read, with the Moderate one only). **The next run of this branch is expected to be red, so its pull request could not be merged** |

The real danger is probably small, because no server of HSP uses these packages. That is my reading and not an assessment: the security tester makes it. I do not wave a High through on a guess, and the repair is small. The earlier ones (`plist`, `parse5`, `node-forge`, `minimatch`) were repaired at once in the same way.

**To sign off:** the developer raises the versions, all ten CI jobs are green, the security tester confirms that no High is open, then the Manager signs off. No question to the product owner is open for it.

### State of the second check, 2026-12-31 (kept as it was, only row 1 is updated)
Nothing technical blocks: no Critical or High finding and no Critical or Major defect is open, and all nine features are Done and merged. The plan asks for four things of the product owner before this sign-off. On 2026-12-31 three were settled and one was not:
| # | Condition of the plan | State | Who can remove it |
|---|---|---|---|
| 1 | B-088: the ten CI jobs are required for a merge, or he refuses it | **Met 2027-01-01.** Set by the product owner. I read the rule of `housing_society_1` on GitHub myself: all ten names are required, next to the pull request and the ban on deleting and force-pushing | |
| 2 | Review of the 147 feature defaults (F-006, F-007, F-008, F-009, F-012, F-025) | **Approved by him on 2026-12-31,** all 147: [`defaults-to-review.md`](defaults-to-review.md) | |
| 3 | B-036: timed setup on a clean Windows computer | **Moved by him on 2026-12-30.** Not run, not passed, blocks no longer | |
| 4 | Public or private repository | **Answered 2026-12-30:** public for now | |


## 1. Answers of the product owner, 2026-12-30 to 2027-01-01
As the coordinating session passed them on.

| Question | Answer | Effect |
|---|---|---|
| Defaults D-1 to D-53 | "I accept all" | Approved, all 53. **The question named only these** |
| B-036 | "this we will do after the phase 1 and there are some 2-3 feature are pendding after doing that" | Moved: after Phase 1, after the features that are still pending, to be named by him |
| Public or private | He keeps it public for now, because GitHub restricts CI on private repositories | Decided. The rules for public texts stay: no personal data, no secrets, weaknesses by their effect only. **Proposal:** look at it again before the first real society |
| F-012.1 (bank statement upload) | "yes for now will focus on the F-012.1" | Planned, the next feature; row in `PROJECT_PLAN.md`, Phase 2 |
| The 147 feature defaults (2026-12-31) | "yes, accept all 147 feature defaults as they are" | Approved, all 147. Not covered: the legal meaning of "defaulter" (F-012 Q4), which nobody has checked (new **B-141**, before the first real society); the Hindi and Marathi texts themselves (B-024); F-012.1 Q1 to Q13 |
| Approach of F-012.1 (2026-12-31) | "yes, go with one general reader" | One reader for `.xlsx` and `.csv`; the layout is remembered for each bank account; no code for a single bank. PDF and `.xls` are not in the first version. **The design runs on its own branch before the sign-off of Phase 1, at his request** |
| B-088 (2027-01-01) | Done: he set the ten required jobs | Closed |
| Design of F-012.1 (2027-01-01) | Approved, with four choices that were shown to him: a remembered UPI ID is a sure sign and a remembered name only a hint; "received from" is the main owner of the flat; the amount alone is a hint only when at most 3 flats owe it; every recorded payment sends the usual message | Building starts after this sign-off. **He was not asked about Q1 to Q20 one by one**; apart from these four choices they stay defaults |
| The reader for B-024 | none yet | Open |

## 2. Every phase-end check of Phase 1 (`PROJECT_PLAN.md` section 3)
States: **Met** (with evidence) · **Open** · **Not run** · **Moved**. I read documents, code and GitHub; I started no test and no server for this check.
| # | Check | State | Evidence |
|---|---|---|---|
| 1 | All nine features Done and merged (F-011 and F-026 not needed) | **Met** | #19, #20, #22, #23, #24, #26, #27, #28, #29; plan table |
| 2 | Fix round signed off and merged | **Met** | Part "Final sign-off"; #30 merged 2026-12-30, `f392bfe4` |
| 3 | Browser end-to-end tests over F-004 to F-010, F-012, F-025 | **Met** | Final run of the tester: 136 of 136, twice; CI 52779747619 green in ten jobs. The run of the merge commit: section 4 |
| 4 | Web screenshot checks | **Met** | Final run: 60 screens in three languages at two widths, 360 pictures. Found B-129 to B-131 and B-133 (Minor and Low, Phase 2) |
| 5 | F-010 T-E0 and T-E0b merged before a real mail host; README line for a FAILED request; B-045, B-048 | **Met** | #22, #29; `fix-round-plan.md` 8.1; B-048 closed in batch 10 |
| 6 | Inbox time of `NotificationTimingTesterIT` recorded (B-047) | **Met** | 3.2 s, limit 60 s (CI 52153391726) |
| 7 | F-006: B-051 merged; B-048, B-049, B-050, B-054, B-055 done; B-052 decided | **Met** | #26, #27, batch 10; B-052 decided with D-1 and D-24 |
| 8 | F-007: B-056 and B-051 merged before residents upload; README and ADR-017 name the memory; B-057 to B-059 done; B-060 decided | **Met** | #26 before #27; heap + 1,200 MB in both; batch 10; B-060 decided with D-2 |
| 9 | F-008: B-054, B-061, B-063, B-066, B-068 merged; B-062, B-065, B-067, B-069 done; Q7 answered | **Met** | #26, #27, batches 2, 7 and 9; Q7 replaced by the approved D-6 |
| 10 | F-009: merged; B-072, B-073, B-074 to B-077 done | **Met** | #27; batches 4 and 9. That a warning arrives in a real mailbox: row 18 |
| 11 | Load test of 120 minutes with uploads to three addresses | **Met for the code of F-009** (26 December 2026). **For the present code: not run**, B-136 | F-009 sign-off; stopped after 11 minutes on 2026-12-30. Needed before other people reach a server, not for this sign-off (part "Final sign-off", 5.3) |
| 12 | F-012: B-078 to B-087 done, the four `knownGap_` tests turned round, limits checked with POI 6.0.1, the proxy waits longer than 120 s, request limits | **Met** | #28, #29, batches 3, 4, 7, 8 and 11. Searched today: none of the four is left in the code. The one test of that name that remains belongs to F-002 (SEC-24) |
| 13 | F-025: merged; B-010, B-017, B-045 and the limit part of B-014; B-089 to B-099 done | **Met** | #29; batches 1, 4, 5 and 6 |
| 14 | B-004 with B-015, B-028, B-030, B-046, B-093 | **Met** in tests; on a real server **not run** | Batches 2 to 4, job `server`; row 18 |
| 15 | B-013 (one switched-off test), with B-006 | **Moved to Phase 2, first batch,** by the product owner: D-12, approved 2026-12-30 | `PeopleTesterIT`, the only switched-off test |
| 16 | Defaults of the features reviewed | **Met** 2026-12-31 | `defaults-to-review.md`: all 147 approved. The law behind "defaulter" is not checked (B-141, before the first real society) |
| 17 | B-088 set or refused | **Met** 2027-01-01 | The rule read on GitHub: ten required jobs |
| 17a | No open Critical or High finding (ADR-008) | **Met** 2027-01-01 (was open since 2026-12-31) | B-142 closed, see the verdict |
| 18 | Mail provider (Q18), OC-1 to OC-8, a login from a real mailbox, a warning in a real mailbox (B-073), a real server with domain and certificate | **Not run** | The plan needs them before a server or the first real society, not for this sign-off |
| 19 | Phone checks: F-001 AC-7.3 and 7.5, DC-1 to DC-5, DC-7 to DC-17, iPhone (B-007, B-041); DC-6 went to F-026 | **Not run** | The plan runs them after the web app is complete, before any mobile release (F-003 Q18, M2) |
| 20 | Timed setup, AC-1.6 = AC-8.9 (B-036) | **Moved** by the product owner 2026-12-30. Not run, not passed | Section 1 |
| 21 | Hindi and Marathi texts read (B-024, B-130, Q19) | **Open** | Pictures made; no reader named. Needed before the first real society |

## 3. What does not block, and why
- **Rows 11, 14, 18, 19 and 21** have their own place in the plan (before a server, before the first real society, before a mobile release). They stay "not run" or "open" and are not passed by a sign-off.
- **Open Medium items** B-125, B-136 and B-137 do not block (ADR-008); each has a place.
- **F-012.1** (bank statement upload) does not block this sign-off: it is the first feature of Phase 2.

**B-088 is done** (2027-01-01). A red pull request can no longer be merged.

**Seen on the way, does not block: B-143.** `ClamAvScannerIT` was red once on 2026-12-31 (run 52877016334, an update of `mapstruct`): the virus check gave no answer directly after its start. The other run of the same commit (52877010354) passed that step. The cause is not proven. It matters more now, because the job is required: first developer task of F-012.1, with B-146.

## 4. CI of the merge commit
Run 52787048789 on `housing_society_1` (`f392bfe4`): **green in all ten jobs** (looked up on GitHub, 2026-12-30).

## 5. First batch of Phase 2
F-012.1 first (decided by the product owner); the rest is a proposal. The design of F-012.1 is done and approved; the developer starts after the merge of this sign-off: `PROJECT_PLAN.md` section 3, Phase 2.

## ▶ START NEXT AGENT
See the end of the newest note in `HANDOFF.md`.
