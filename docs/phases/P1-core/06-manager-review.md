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
