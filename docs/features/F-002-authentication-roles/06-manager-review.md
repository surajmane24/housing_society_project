# F-002 Authentication & roles, slice A "log in safely": Manager review
**Author:** manager · **Date:** 2026-12-11 · **Mode:** B (stage verification of slice A) · **Commit reviewed:** `aeb38ed` · **Round:** 1

## Verdict: SENT BACK → architect (short decision), then developer (fix round)
- The reports of developer, tester and security tester are accepted. Slice A works, with no Critical or Major defect and no Critical or High security finding.
- **Slice B does not start yet.** The fix round FR-1 to FR-11 (section 5) comes first, then a re-check of only these points.
- **F-002 is not Done.** This is not the sign-off. Slice B, DC-1 to DC-6 and AC-8.9 are open.

Order: architect → developer (fix round) → tester → security tester → developer (slice B) → tester → security tester → manager (one final sign-off).
Estimate: developer 6.25 days, architect 0.5, re-checks 1.0. F-002 grows from 25.5 to about 31.75 developer days.

## 1. Instruction compliance
| Stage | Followed handoff? | Input covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 8 stories, 61 ACs | ✅ | Q6 to Q13 not answered, defaults marked as such |
| Architect | ✅ | ✅ 61 of 61 ACs mapped | ✅ ADR-006, ADR-007 | Trap 7 and section 6.1 put the zod call in a place where it does not work (D-5) |
| Developer | ✅ T-1 to T-12, one or more commits per task | ✅ | ✅ registry, tests, notes | Reported all deviations openly, also the one that became BUG-2 |
| Tester | ✅ | ✅ 42 ACs of slice A | ✅ | Marked AC-8.3 ✅, but see AC-8.3 in section 2. `explore.spec.ts` needs people who are not in the seed files |
| Security Tester | ✅ | ✅ | ✅ | Strong evidence, 8 tests that record the findings |

## 2. Acceptance criteria of slice A: 33 of 42 met
| State | ACs | Remark |
|---|---|---|
| ✅ 33 met | 1.1 to 1.9, 2.1, 2.2, 2.4 to 2.8, 3.2, 3.3, 3.8, 4.1 to 4.4, 5.6, 6.8, 7.1, 7.6, 8.1, 8.2, 8.4 to 8.6, 8.8 | Mobile is proven by automated tests only, as requirements section 3 says. The phone part is DC-1 to DC-6. AC-1.8 works, but see F-002/BUG-1 |
| ⚠️ 3 partly, fixed by the fix round | 3.6, 3.7, 8.3 | **I lowered these three.** 3.6 and 3.7: the build does not stop for ordinary variants (SEC-15). 8.3: without an SMS sender the server does not start, but the message is not clear |
| ⚠️ 3 partly, completed by slice B | 3.5, 4.5, 8.7 | Admin side, People screens |
| ⚠️ 1 partly, waits for texts | 7.3 | Hindi and Marathi texts do not exist (Q9) |
| ❌ 1 not met on mobile | 2.3 | F-002/BUG-2. Met on web |
| ⛔ 1 open, not tested | 8.9 | Nobody has run the setup on a clean machine |

**DC-1 to DC-6: not passed.** No phone was used.

## 3. Evidence I checked myself
| Check | Result |
|---|---|
| Git and CI | Branch right, tree clean, HEAD = origin, nothing new on `housing_society_1`. Run 48829897747 on `aeb38ed` is green. Its log shows 83 unit + 200 integration tests, 39 mobile tests, 0 failures |
| Tests I ran | `LoginSecurityIT` (7) and `ProductionCookieIT` (1), so the recorded gaps are real. 45 unit tests for build rules and safe start. `pnpm test`: shared 141, web 36, mobile 39. All pass |
| SEC-12 | `LoginCodeService.login` and `LoginCodeStore.lockNewest`: the number alone selects the code row, and any caller uses up its tries |
| SEC-13, 16, 17, 18, 20 | Read in `LoginCodeService`, `SessionService.renewInTransaction`, `V4__audit_log.sql`, `StartupSettingsGuard`, `JwtConfig`. All as reported |
| SEC-14 | `application.yml` has no `server.forward-headers-strategy` |
| SEC-15 | `GuardRails.java`: `JdbcOperations`, `runAs` and `set` are not listed, and only direct calls count, not method references |
| SEC-19 | Tried in Node: `/apix` and `/api-keys` miss the policy. `safeReturnPath('/..//evil.example')` passes. If any code used only the path part of the repaired address as a link, it would lead to the other site |
| F-002/BUG-1, BUG-2 | `en.json` line 123 prints raw seconds. `mobile/app/_layout.tsx` keeps no wanted page |
| B-003 | `ci.yml`, `compose.yaml`, `maven-wrapper.properties`, line endings of `mvnw.cmd`, mobile tests without the worker warning |
| Screenshots | 2 of 28 opened (wrong code, home). Fine |

**Not checked by me:** the 21 browser tests, the timing measurements, the proxy test, the attack scripts and the 18 bad examples as a run. I rely on the reports for these.

**Two points I found that the reports do not have:**
1. **A request id alone does not close SEC-12.** Only the newest code of a number works (BR-5). A stranger who asks for a code 60 seconds after the victim replaces the victim's code, without one wrong try. See D-1.
2. **The SEC-17 fix breaks `FirstSetupIT`**, because it empties `audit_log` with `TRUNCATE` before each test (line 59).

## 4. Decisions
### Open items
| ID | Type | Decision |
|---|---|---|
| F-002/BUG-1 raw seconds | Minor | Fix now, FR-8. Not the same as **F-001/BUG-1** (mobile test worker warning), which is fixed |
| F-002/BUG-2 mobile lands on home | Minor | **Fix now, FR-9. Not accepted.** AC-2.3 applies to both apps, and only the product owner can change an AC. Minor, because nothing is lost and no data is exposed, so the test verdict stays. Now and not later, because slice B adds screens on the same navigation |
| SEC-12, 13 | Medium | Fix now, after D-1 and D-2: FR-1, FR-2 |
| SEC-14 | Medium at deployment | Setting and start-up check now (FR-6). The rest is in B-004 |
| SEC-15 | Medium | Fix now, FR-3. Entry condition for slice B |
| SEC-16 to SEC-20 | Low | Fix now: FR-4 to FR-7 |
| SEC-21 | Low | Backlog B-008. Only test and build tools, and one image tag |
| Missing test people | Minor | Fix now, FR-10. Without them the re-check cannot run on a fresh database |
| Start-up message without SMS sender | Minor, AC-8.3 | Fix now, FR-6. Same place, very small |
| Favicon 404, and the test watcher that hides every failed request | Minor | Slice B, T-17. No security effect |
| README line about running `infra:up` again | Minor | Slice B, T-19 (README check) |
| Prompts of `pnpm setup:first-society` | Not tested | Slice B, T-19: try them in a real terminal, and make piped input work or fail with a clear text |
| Deactivation must end sessions through `AccessEnded` | Test | Slice B, T-14 |
| Invite of the first admin expires after 30 days, no way to renew | Gap | Backlog B-010, before the first real society |
| Playwright not in CI | Gap | Backlog B-009, with F-003 |

### Points waiting from earlier notes
| Question | Decision |
|---|---|
| Order of testing | Tester and security tester after each slice, one final sign-off |
| Row-level security | New item **F-024** in Phase 0, about 2 days. F-004 depends on it |
| Real SMS | New item **F-025**, before the first real user. Includes the review of E-10 and the sender points of security report section 5 |
| How F-002 can close | Every AC except 8.9 is met after slice B. DC-1 to DC-6 move to B-007; the product owner already decided to do them after the web app. For **AC-8.9** I need either a timed run or the product owner's word that it may stay open. I will ask at the sign-off |
| Configurable permissions (Q5) | Backlog B-006, to be scheduled at M1 |
| B-003 | Closed. One rest, the PostgreSQL image tag, is in B-008 |

## 5. Fix list
### 5.1 Architect: five short decisions (0.5 day)
Write them in a new section 14 of `02-design.md` and correct the sections they change.

**D-1, request id (SEC-12).** Confirm that `/auth/otp` returns a random request id and `/auth/login` requires it. The decision must meet these conditions:
1. The answers never reveal a known number (AC-1.4). Every valid number gets an id. A wrong, missing or foreign id gives the same answer for known and unknown numbers.
2. A call without the right id uses up no try.
3. **A code request by a stranger must not make the person's own code useless.** So decide whether the id selects the code row, instead of "only the newest". That changes AC-1.6 and BR-5: write the new text in the requirements, marked "proposed, not answered by the product owner".
4. It keeps working for a person with the code screen open on two devices, and after "Send again". Say what happens when the code of one device is typed on the other.
5. No more guesses than today: at most 10 codes × 5 tries a day per number.
6. Say what happens to other open codes of the number after a login. Keep the id out of logs and addresses.

**D-2, limit for wrong codes per address (SEC-13).** My default is 20 an hour and 60 a day, as settings. Confirm or correct it, and think of many people behind one address (mobile operators). Conditions:
1. Over the limit a correct code is refused too, otherwise the limit tells which code is right. Same answer for known and unknown numbers.
2. It holds for parallel requests and after a restart, and the clean-up job covers it. Keep the lock order (number, then address).
3. Its own message. "Before you ask for a new code" is wrong here.
4. Decide whether `OTP_NOT_VALID` answers count, how the address is stored in `LOGIN_FAILED` (hash only), and from which number on the system writes a warning.

**D-3, reuse window (SEC-16).** At most 3 uses per token: check this against many open tabs without Web Locks (AC-2.2). Add the limit, the new audit event and the 90 days to ADR-006.
**D-4, build rules (SEC-15).** Fix the allowed lists in ADR-007: who may use `runAs` and `set`, and which entities are platform-level.
**D-5, corrections.** Trap 7 and section 6.1 (`import z` from the shared file `validation/zod.ts`). Section 5.7: upper limits for strict mode and `server.forward-headers-strategy`.

### 5.2 Developer: fix round (6.25 days), one commit per task
| Task | What | Accepted when | Days |
|---|---|---|---|
| FR-1 | SEC-12 as decided in D-1: backend, contract, shared `useLoginFlow`, both apps | The `knownGap_` test is turned round: after 5 rounds of wrong codes by a stranger the person still logs in. New tests: a stranger's code request does not break the person's code; two devices; "Send again"; same answers for known and unknown numbers. `pnpm api:sync` gives no difference | 1.0 |
| FR-2 | SEC-13 as decided in D-2 | The `knownGap_` test is turned round: the first wrong code over the limit gives 429, and a correct one too. A parallel test holds the limit. `LOGIN_FAILED` has the address hash and no full address. The warning is tested and holds no personal data | 1.0 |
| FR-3 | SEC-15: extend `GuardRails` | Each of the 18 cases of security report 3.4 has a bad example that fails the build. Production classes pass with only the lists of D-4 | 1.5 |
| FR-4 | SEC-16 as decided in D-3 | The `knownGap_` test is turned round: reuse inside the window is recorded, and one use more than allowed is refused. Both two-tab browser tests pass | 0.5 |
| FR-5 | SEC-17 (new migration, V4 unchanged) and SEC-20 (`exp` required) | Both `knownGap_` tests are turned round. `FirstSetupIT` passes without weakening the trigger | 0.25 |
| FR-6 | Safe start: SEC-18, the SEC-14 setting, and the AC-8.3 message | Tests: too high limits and extra public paths are refused in strict mode; `framework` is refused; `forward-headers-strategy: none` is set. Started with the prod profile and no sender, the server shows the text of `LoginCodeSenderGuard` | 0.5 |
| FR-7 | SEC-19, web | `/apix` and `/api-keys` have the policy. `safeReturnPath` refuses `/..//evil.example` and `/.//evil.example` (cases in `returnPath.test.ts`) | 0.25 |
| FR-8 | F-002/BUG-1: one shared formatter for waiting times | 2999 s shows as 50 minutes and 81419 s as about 23 hours, always rounded up, on web and mobile. Texts are translation keys | 0.25 |
| FR-9 | F-002/BUG-2: mobile opens the wanted page after login. Reuse `safeReturnPath` | jest with the real navigation guards: session ends on Profile → login → Profile. After a normal logout → home. An invited person sees the welcome step first | 0.5 |
| FR-10 | Test people of `explore.spec.ts` in the seed files; `reset.sql` covers new tables | All browser tests pass on a **newly created** database by following only `web/README.md` | 0.25 |
| FR-11 | `03-dev-notes.md` (section "Fix round"), registry, README if needed, all tests | No `knownGap_` test left in `LoginSecurityIT`; everything green locally and in CI | 0.25 |

Out of scope: slice B, SEC-21, HSTS and proxy set-up, translations.

### 5.3 Re-check (about 1 day)
Tester: F-002/BUG-1, F-002/BUG-2, AC-1.4 to 1.9, 2.2, 2.3, 2.6, 8.3, and one full regression run. Security tester: SEC-12 to SEC-20. Nothing else is repeated. Both update their existing reports (round 2).

## 6. Plan update
Status set to: **Rework – architect, then developer (slice A fix round)** · Added: F-024, F-025, B-006 to B-010 · B-003 closed, B-004 extended · Recommended next: architect.

**Not decided by the product owner:**
| Question | My recommendation | Needed |
|---|---|---|
| Q13: People and Invite on mobile now or in M2? | Now, as designed. Leaving them out saves about 1.5 days | Before slice B |
| Q7: 10-minute iPhone check? | Yes, after the fix round | Not blocking |
| Q9: Hindi and Marathi texts | Keep English until the screens of slice B are stable, then approve all texts at once | Not blocking |
| Who registers for DLT? | The organisation that will send the SMS. Start now, it takes two to four weeks | Before the first real user |

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md`. Next: `architect` (D-1 to D-5), then `developer` (FR-1 to FR-11).

---

# Round 2: decision after security round 3 (SEC-24, SEC-25)
**Author:** manager · **Date:** 2026-12-12 · **Mode:** B (stage verification of security round 3) and D (decision under ADR-008) · **Commit reviewed:** `83f095a` (security round 3 at `ec82922`/`b3d8029`, ADR-008 at `83f095a`) · **Round:** 2

## Verdict: APPROVED → developer (slice B, first task S24-1)
- **Security round 3 is APPROVED** (my stage verification of 2026-12-12). PASS WITH RISKS, no Critical, no High. **SEC-22 and SEC-23 are closed.** The developer's four deviations of `03-dev-notes.md` section 13 are **confirmed** (security report R3.4), deviation 1 with the change below (longer function list).
- **SEC-24 (Medium): option A**, chosen by the product owner (relayed to me by the main session on 2026-12-12). It does not block under ADR-008, but it is fixed as the **first task of slice B (S24-1)**, before any slice-B query or endpoint is written.
- **SEC-25 (Low): into B-004**, chosen by the product owner. Placed as a concrete item there (section 4).
- **F-002 is not Done.** Slice B (T-13 to T-19) is not built. **DC-1 to DC-6 and AC-8.9 are not passed**; under ADR-008 they are phase-end checks of Phase 0 (PROJECT_PLAN.md §3).

## 1. Instruction compliance (security round 3)
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Developer (SEC-22, SEC-23, `0bf7b5b`, `c002f7f`) | ✅ handoff of security round 2 | ✅ 19/19 SEC-22 cases as bad examples, SEC-23 capped | ✅ ADR-007 "Amended", registry, notes section 13, CI `48924288835` | Deviation 1 widened the rule without running it on Hibernate 7; now proven by the security tester |
| Security tester (round 3, `ec82922`) | ✅ task points (a) to (d) | ✅ table R3.9 | ✅ known-gap tests committed, CI `48928791207` | ⚠️ several proofs ran only in a deleted temporary copy (see 3, point b) |

## 2. Traceability
Not applicable: this is not the final sign-off. The full table is built at the F-002 sign-off after slice B.

## 3. Evidence I checked myself
- Git: branch `feature/F-002-authentication-roles`, tree clean, HEAD `83f095a` = origin; `origin/housing_society_1` (`7273c37`) is already contained.
- CI: run `48938111379` on `83f095a` success; `48928791207` on `ec82922` success.
- Tests I ran (`./mvnw.cmd -B -q test -Dtest='GuardRail*Test'`, 2026-12-12 11:35): `GuardRailBadExamplesTest` 43/43, `GuardRailRulesTest` 15/15, `GuardRailGoodExamplesTest` 1/1, `GuardRailRound3KnownGapsTest` 17/17 (so the 17 gaps are real: each known-gap case still passes every rule), `ArchitectureRulesTest` 7/7. 0 failures.
- Files opened: `GuardRails.java` (`QUERY_WORDS_BEFORE_BRACKET`, lines 116-123: `year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id` are indeed missing), `goodexamples/GoodQueries.java`, `knowngaps/Round3Examples.java`, `people/knowngaps/Round3PeopleExamples.java`, ADR-007 (both "Amended" sections), ADR-008.

**Points from my verification that the reports do not fully cover (carried into the fix list):**
- (a) The two query-file gaps R1 (`META-INF/jpa-named-queries.properties`) and R2 (`META-INF/orm.xml`) have **no** known-gap test in the repo. The new resource check needs its own failing example.
- (b) Several round-3 proofs ran only in a deleted temporary copy: the "10 of 45" ordinary queries, the database runs of K01, K02, K08, the query files and `AbstractController`. The extended function list must be **proven in the repo** by a good-example test, not only extended.

## 4. Open items and decisions
| ID | Type | Decision |
|---|---|---|
| SEC-22 | sec (Medium) | **Closed** (round 3, R3.1) |
| SEC-23 | sec (Low) | **Closed** (round 3, R3.3) |
| Deviations 1 to 4 (notes section 13) | design | **Confirmed.** Deviation 1 kept (allow-list, unknown names refused), with the longer list of S24-1 step 1 |
| SEC-24 | sec (Medium) | **Option A. Fix now as S24-1**, the first task of slice B, time-box about half a day (stop at 1 day and report). Planned: Phase 0, F-002 slice B (backlog B-011). Forms not fixed in S24-1 are named in ADR-007 "Limits" by the developer (decision below). **No further build-rule hunting round for SEC-24.** The normal slice-B security stage still runs; for SEC-24 it only checks that each case of `Round3Examples`/`Round3PeopleExamples` and R1/R2 is a failing bad example or a named limit |
| Who writes ADR-007 "Limits" for SEC-24 | decision | **The developer**, as a new section "Amended 2026-12-12 (SEC-24)" at the end of ADR-007, the same way as for SEC-22. The Manager checks it at the F-002 sign-off. No architect round needed: no new allowed class, the lists only get stricter |
| SEC-25 | sec (Low) | **Into B-004** (product owner). Concrete fix there: a second cap of 60 `SESSION_RENEWED_AGAIN` rows per person and hour over all sessions (no change for the user). A limit of live sessions per person changes login behaviour and needs the product owner, so it is not the default. Planned with B-004: Phase 1, before the first deployment to any server, at the latest with F-025 |
| R3.5 for F-024 | design input | Recorded in the F-024 row: RLS does not cover `Person` and `Society`, and any statement that can call `set_config` can switch `hsp.society_id`. The F-024 design must decide how both are protected (for example a value only a `SECURITY DEFINER` function can set, or a check at the end of each transaction) |
| R3.5 review points (a), (b) | process | Apply in slice B: (a) every query or `Specification` that touches `Person` or `Society` is listed in `03-dev-notes.md` and read by the tester and the security tester of slice B; (b) no database function outside `QUERY_WORDS_BEFORE_BRACKET` |
| O-4 (mobile retry with the same stored token) | design | Unchanged, not urgent; decided at the F-002 sign-off |
| E-10, Q7, Q9, AC-8.9, DC-1 to DC-6 | open | Unchanged: E-10 in F-025; Q7 iPhone check and DC-1 to DC-6, AC-8.9 are Phase 0 phase-end checks; Q9 Hindi and Marathi texts after slice B |

## 5. Fix list: S24-1, first task of slice B (developer, about half a day)
Commit as `F-002: dev — S24-1 SEC-24 guard rules`, before T-13.
1. **Function list (R3.4 row 1).** Add Hibernate's standard functions to `GuardRails.QUERY_WORDS_BEFORE_BRACKET`, at least: `year month day hour minute second week quarter epoch left right position truncate trunc greatest least array_contains array_length array_position id fk local_date local_datetime instant format collate`. Keep `function`, `sql`, `column`, `native` and unknown names out. **Proof in the repo:** extend `goodexamples/GoodQueries.java` (or add a second good-example class) with ordinary slice-B queries that use each of `year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id`, plus a people list with search and a role filter, and make `GuardRailGoodExamplesTest` check that each passes every rule. If one of these must stay refused, say why in the notes.
2. **Ordinary group (R3.2 point 1).** Read `@Query` as Spring Data does (merged annotation on each method: K01, K02); add Hibernate `@Generated` with `sql` and `@HQLSelect` (K03, K04); `@RepositoryDefinition` counts as a repository (K13); endpoint types by `isAssignableTo` (K14 to K16); refuse calls to `CriteriaBuilder.function` and `HibernateCriteriaBuilder.sql` (K11); refuse `from(...)` on a criteria query or subquery with a platform entity outside an (empty) allow-list (K17). If slice B needs K17, it needs a line in the design and a list entry, not a silent exception.
3. **Resource check (R1, R2, K10).** A test that fails when `src/main/resources` has `META-INF/orm.xml`, `*.orm.xml`, `*.hbm.xml` or `META-INF/jpa-named-queries.properties`, or when any `application*.yml` sets `spring.jpa.mapping-resources`, `hibernate.session_factory.statement_inspector` or `namedQueriesLocation`. **It needs its own failing example** (for example a check run on a test resource folder that holds each forbidden file and setting), because R1 and R2 have no known-gap test today.
4. **Trick group (R3.2 point 2).** Cheap normalisation before the text checks: remove `/* ... */` comments and back-ticks, treat double-quoted strings as literals, cut string literals before SpEL, SpEL only after `:#{` or `?#{`, refuse any dotted name before a bracket other than `new X(` (K05 to K09).
5. **Move each case (R3.2 point 3).** Each caught case moves from `GuardRailRound3KnownGapsTest` / `Round3Examples` / `Round3PeopleExamples` to `com.hsp.badexamples` (K17 to `com.hsp.people.badexamples`) with a test in `GuardRailBadExamplesTest` that expects the failure. Delete the known-gap files when empty. Production classes must still pass `GuardRailRulesTest`.
6. **ADR-007 "Amended 2026-12-12 (SEC-24)".** The new rules, and under "Limits" every SEC-24 form not fixed (at least reflection, text built at run time, `JpaSort.unsafe` K12, a `StatementInspector` set in Java code if the resource check cannot see it, and K17 if not refused). Update `FEATURE_REGISTRY.md` and `03-dev-notes.md` (new section 14).
7. Full `./mvnw.cmd -B verify` green, CI green. Never the database `hsp`.

Then T-13 to T-19 as in `02-design.md` section 9, with the review points (a) and (b) of section 4.

## 6. Plan update
Status set to: **Design done (slice B next: developer, S24-1 then T-13 to T-19; slice A security round 3 approved)** · B-011: planned Phase 0, F-002 slice B task S24-1; SEC-25 moved to B-004 · B-004: planned Phase 1, before the first deployment, at the latest with F-025 · F-024 row: R3.5 design question added · Risk row of round 3: decision recorded · Status log row added · Next: developer, slice B.

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md` (manager → developer, 2026-12-12). Next: `developer`, slice B, first task S24-1, then T-13 to T-19.
