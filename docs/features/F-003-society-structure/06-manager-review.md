# F-003 Society structure & residents, slices 0 and A: Manager review
**Author:** manager · **Date:** 2026-12-13 · **Mode:** B (stage verification of slices 0 and A, after the security stage) · **Commit reviewed:** `a49eeb2` · **Round:** 1

## Verdict: APPROVED (slices 0 and A) → developer, slice B
- Slices 0 (T-1 to T-11) and A (T-12 to T-18) are accepted. Test: PASS WITH MINOR ISSUES (0 Critical, 0 Major, 4 Minor). Security: PASS WITH RISKS (0 Critical, 0 High, 0 Medium, 2 Low). Under ADR-008 nothing blocks.
- **B-012 is closed**, except the residual `F-003/SEC-2` (Low), which is fixed in task T-B0 below. B-008 and B-009 are closed.
- **Slice decision, D-1 and D-2 are recorded in section 6.** They are **Manager decisions on the defaults**. The product owner has **not** explicitly confirmed them; he can override any of them before the developer starts T-B0 / T-19 (D-1 at the latest before T-22, D-2 before T-24).
- **F-003 is not Done.** Slices B, C and End are not built or tested. DC-1 to DC-7 and F-002 AC-8.9 are not passed (phase-end checks, section 3 of the plan).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Developer (slices 0, A) | Yes: stopped after T-18 because no slice decision was recorded (dev notes, top); B-012 done first and in its order (T-1 to T-6 commits `5b04066` … `bf3dc4a`) | 18 of 18 tasks (dev notes 1, 9.2); AC-3.5, 4.4, 4.6 ⚠ only for parts that belong to slice B | Reuse list (dev notes 3); generic pieces (`MobileSearch`, `TextRules`/`@SafeText` with one fixture for Java and TS, `ConstraintErrors`, `DetailsList`, `DataTable.stackOnSmall`); registry updated (24 rows); 10 deviations listed and explained (dev notes 7) | Deviations accepted: 1 (T-7/T-8 one commit), 2 (G-F3-1 bad example package, confirmed by the security tester), 3 (`varchar` + CHECK), 4, 5 (`CallerCheck`, see O-F3-3), 6 (`FlatUsage` until T-23), 7 to 10 |
| Tester | Yes: slices 0 and A only, own database `hsp_f003_qa`, BUG-8 repeated 60 times (more than the 30 asked in design 10) | Every AC of slices 0 and A (report section 1); B-012 items each with a test case | 13 backend tests (`StructureTesterIT`), 4 Playwright tests with 22 `T-*` screenshots; no developer test weakened; self-verified per AC | Found BUG-4 (root cause of the overwritten F-002 screenshots, restored in `9019a3b`) |
| Security tester | Yes: everything the tester's prompt listed (SEC-26 to 30, O-S1, PAN/GSTIN, isolation, G-F3-1, audit) | 11 of 11 instructions (report section 7), each finding with "When" | 9 tests in `SecurityStructureIT` (2 `knownGap_`, 7 protective); own database `hsp_f003_sec`, dropped; no product code changed | O-F3-6 found in CI and reported to the developer, not fixed in product code (correct) |

## 2. Traceability (slices 0 and A only; full table at the final sign-off)
| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| B-012 (1) BUG-8 | US-1 | AC-1.1 | T-1 | `PeopleTesterIT` helper | `PeopleSearchTestDataTest`, 60× repeat | PASS |
| B-012 (2) SEC-26 | US-1 | AC-1.2 | T-2 | `MobileSearch`, `GET /people` | `SecuritySliceBIT.aCommitteeMemberCannotConfirmAGuessedFullNumber` (Manager re-run) | PASS |
| B-012 (3) BUG-4 | US-1 | AC-1.3 | T-3 | `MobileSearch` | `PeopleTesterIT…AC13…` (CI), `MobileSearchTest` (Manager re-run) | PASS |
| B-012 (4) SEC-30 | US-1 | AC-1.4 | T-4 | `AuditedEntity` | `SecuritySliceBIT.entityIdsAreRandom…` | PASS |
| B-012 (5) SEC-28 app | US-1 | AC-1.5 | T-5 | `ConstraintErrors`, `application.yml` | `ConstraintErrorsIT` (Manager re-run) | PASS, residual `F-003/SEC-2` |
| B-012 (6) SEC-27 | US-1 | AC-1.6 | T-6 | `PeopleCommandService` | `SecuritySliceBIT.aChangeOfTheFlatLabelAlone…` | PASS (F-002 part; link part slice B) |
| B-012 (7) BUG-6, BUG-7 | US-1 | AC-1.7, 1.8 | T-7 | `DataTable`, `ListPage`, `ListScreen` | `DataTable.test.tsx`, `layout.spec.ts` | PASS (side effect BUG-1) |
| B-012 (8) O-B7 | US-1 | AC-1.9 | T-8 | `web/README.md` | read | PASS |
| O-S1 | US-1 | AC-1.10 | T-9 | `TextRules`, `@SafeText`, `safe-text.json` | `TextRulesTest` (Manager re-run), `NameTextRulesIT`, `StructureTesterIT` | PASS for names; e-mail `F-003/SEC-1` |
| B-008 | — | AC-13.4 | T-10 | `TestImages`, `compose.yaml` | `TestImagesTest` | PASS |
| B-009 | — | AC-13.1 | T-11 | `.github/workflows/ci.yml` `e2e` | red run 48980863521, green runs since | PASS (flake O-F3-6) |
| Society profile | US-2 | AC-2.1 to 2.5 | T-13 | `GET/PUT /society` | `SocietyProfileIT` (Manager re-run), `SecurityStructureIT` | PASS (BUG-2 Minor) |
| Wings | US-3 | AC-3.1 to 3.4 | T-14 | `/wings` | `WingIT` (Manager re-run), `StructureTesterIT` | PASS (BUG-1 Minor on phone) |
| Wings counts | US-3 | AC-3.5 | T-14 → T-23 | `occupiedFlatCount` | — | ⚠ slice B |
| Flats | US-4 | AC-4.1 to 4.3, 4.5, 4.8 | T-15 | `/flats` | `FlatIT` (Manager re-run) | PASS |
| Flat list | US-4 | AC-4.4 | T-15 → T-23 | `GET /flats` | `FlatIT.theListFilters…` | ⚠ slice B (occupancy, residents; BUG-3) |
| Flat delete | US-4 | AC-4.6 | T-15 → T-23 | `DELETE /flats/{id}` | `FlatIT` | ⚠ slice B (history) |
| Permissions, menu, society B | — | AC-13.8 base, AC-9.5 base | T-12 | `RolePermissions`, `menu.ts` | `FlatPermissionMatrixIT`, `RolePermissionsTest` (Manager re-run) | PASS |
| Screens web, mobile, texts | US-2 to US-4 | AC-13.5 to 13.7 (slice A) | T-16 to T-18 | S-10 to S-13 | `structure.spec.ts`, jest, `expo export`, key test | PASS (no phone check) |

## 3. Evidence I checked myself
- **Preconditions:** `05-security-report.md` has 0 Critical, 0 High; the plan row of F-003 starts with "Security done for slices 0 and A"; CI run 49015732178 on `a49eeb2` green (backend, frontend, e2e), run 49014229682 on `f5b1c21` green on attempt 2. `origin/housing_society_1` (`9f81118`) is contained in the branch.
- **Tests run (own run, Testcontainers, never `hsp`):** see section 3a.
- **Findings confirmed in the code:**
  - `F-003/SEC-1`: `SocietyProfileUpdate.email` (line 30) has `@Size` and `@Email`, no `@SafeText`.
  - `F-003/SEC-2`: `application.yml` line 39 turns off `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` only; line 15 `logServerErrorDetail: false` is the only protection in effect.
  - BUG-1: `DataTable.tsx` line 80 gives every cell `[overflow-wrap:anywhere]`.
  - BUG-4: `web/e2e/support.ts` line 6 defaults `SCREENSHOTS` to the F-002 folder unless `E2E_SCREENSHOT_DIR` is set.
  - O-F3-6: test id `society-name` in both `AppShell.tsx:25` and `SocietyScreen.tsx:96`.
  - O-F3-3: `CallerCheck.requireStillAllowed` returns the `Member` entity (line 32).

### 3a. Manager test run
`./mvnw.cmd -B verify` on `a49eeb2`, limited to the slice 0 and A tests (Testcontainers database, never `hsp`), 2026-12-13: **BUILD SUCCESS**.
- Unit: `MobileSearchTest` 5, `RolePermissionsTest` 10, `TextRulesTest` 48: **63 passed, 0 failed**.
- Integration: `ConstraintErrorsIT` 2, `FlatIT` 13, `FlatPermissionMatrixIT` 4, `SecurityStructureIT` 9 (the two `knownGap_` tests pass, so both gaps are still open, as reported), `StructureTesterIT` 13, `WingIT` 10, `SecuritySliceBIT` 5, `SocietyProfileIT` 10: **66 passed, 0 failed, 0 skipped**.
- Full suites (272 unit, 329 + 9 integration, shared, web, mobile, Playwright 56) were not repeated by me; they are green in CI run 49015732178 on the same commit.

## 4. Open items
| ID | Type | Severity | Decision |
|---|---|---|---|
| `F-003/SEC-1` | sec | Low | **Fix in T-B0** (first task of slice B): `@SafeText` on `SocietyProfileUpdate.email` and `UpdateMeRequest.email` and the TS twin; turn `knownGap_theSocietyEmailAccepts…` round in the same commit. Must be closed before F-010 sends e-mail |
| `F-003/SEC-2` | sec | Low | **Fix in T-B0:** `logging.level.org.hibernate.orm.jdbc.error: "OFF"`; turn `knownGap_theDatabaseErrorText…` round. This closes the last piece of B-012. Database part stays in B-004 |
| `F-003/BUG-1` | bug | Minor | **Fix in T-B0:** column option in `DataTable` (`anywhere` only on name columns, `whitespace-nowrap` on label, code, number) |
| `F-003/BUG-2` | bug | Minor | **Fix in T-B0:** society name length checked on the stripped value; test `"  A  "` → 400 |
| `F-003/BUG-3` | bug | Minor | **Fix in T-B0** for floor, use, wing "occupied" (`stackOnSmall`); occupancy column itself is checked again in T-23/T-27 when it has real values |
| `F-003/BUG-4` | bug | Minor (evidence) | **Fix in T-B0:** default screenshot folder git-ignored, feature folder only with `E2E_SCREENSHOT_DIR`, documented in `web/README.md`. Until fixed every agent restores F-002 screenshots before committing |
| O-F3-6 | test flake | Minor | **Fix in T-B0:** scope the selector to the main region (or a separate test id). A red e2e run on this test alone is re-run, never ignored |
| O-F3-3 | design | — | **Slice B, T-19:** `CallerCheck.requireStillAllowed` returns nothing (preferred) or G-F3-2 covers `Member` setters through the return value |
| O-F3-4 | security | — | **Slice B, T-23:** flat search by resident number uses `MobileSearch.pattern(text, caller.can(PEOPLE_VIEW_MOBILE))`; the slice B security round repeats the SEC-26 guess test on `/flats?search=` as a Committee member |
| O-F3-1 | security | — | **Slice C, T-29 and T-32:** every text cell written as text, a leading `=`, `+`, `-`, `@`, tab, CR neutralised in every column; the slice C security test exports a flat with share certificate `=1+1` |
| O-F3-2 | CI hygiene | Low | **Backlog B-015** (new): `retention-days: 7` on the two `upload-artifact` steps of the `e2e` job; never run that job against a shared or real environment with artifacts on. Planned with B-004 at the latest (Phase 1); may be done earlier when `ci.yml` is touched |
| O-F3-5 | design | — | Recorded in B-006: `SOCIETY_EDIT` is never given without `SOCIETY_VIEW_TAX` (else the profile form clears PAN/GSTIN) |
| Tester observation: Devanagari wing codes refused | question | — | Design rule (Latin letters and digits) stays. **Question Q-M1 for the product owner** (backlog B-016), not blocking: are wing codes in Devanagari wanted? Default: no |
| Tester observations: GSTIN checksum, e-mail domain, registration year 1850 | data quality | — | No change in F-003 |

## 5. Fix list
None (not sent back). The fixes above are task **T-B0** of slice B (section 6).

## 6. Decisions (Manager, on the defaults; not explicitly confirmed by the product owner)
**Slice decision (design 9.2).** Keep the full scope; no cut option taken.
1. **T-B0** (new, first task of slice B, about 0.75 day, one commit per item or one commit for the group): `F-003/SEC-1`, `F-003/SEC-2`, BUG-1 to BUG-4, O-F3-6. Then **T-19 to T-28** (slice B), with O-F3-3 in T-19 and O-F3-4 in T-23.
2. Tester and security tester once after slice B (T-B0 included).
3. Developer **slice C (T-29 to T-33) and End (T-34, T-35)** together → tester and security tester once → Manager final sign-off of F-003.
4. Slice C stays in F-003: the product owner kept import and export with "defaults OK" to Q9 and Q10 (2026-12-12). Cut option 3 (rare admin flows web only) is not taken.
5. Remaining estimate: T-B0 0.75 + B 14.75 + C 6.0 + End 2.75 = **24.25 developer days**, plus three test and security rounds.

**D-1: yes.** A resident (owner or tenant) cannot add a family member whose number is already in HSP; the answer is the neutral `MOBILE_NOT_AVAILABLE` ("ask your Society Admin"), except `ALREADY_LINKED` for a person already linked to this flat (design 3.5). The admin links existing people. Reason: otherwise any resident could attach any person to his household and learn who is in the society. Reversible by a setting later, no schema change.

**D-2: yes.** People search no longer matches current flat labels (only the old label of people not yet linked); flat search is on the Flats screen (design 3.9). Reason: no query from the people module over flat tables. Reversible later without a schema change.

**Who decided:** the Manager, on the main session's recommended defaults, because the product owner gave no explicit answer (the same practice as earlier Manager defaults in this project). **The product owner can override any of these before the developer starts T-B0 / T-19**; D-1 can still change until T-22 and D-2 until T-24 without rework.

## 7. Plan update
Status set to: "Security done for slices 0 and A; Manager APPROVED, slice decision recorded; next: developer slice B (T-B0, then T-19)". Backlog: B-012, B-008, B-009 closed; B-015 (O-F3-2) and B-016 (Q-M1) added; B-006 note (O-F3-5); B-007 extended with DC-7. Risks: slice decision and D-1/D-2 rows resolved (Manager defaults); new row for the e2e flake (O-F3-6) and the screenshot overwrite (BUG-4) until T-B0. Next feature: F-003 continues; F-024 waits for F-003.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 Society structure & residents, slice B (T-B0, then T-19 to T-28), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slices 0 and A approved (`06-manager-review.md` round 1), slice decision and D-1, D-2 recorded (section 6), plan status updated, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Optional, not blocking: the slice decision, D-1 (yes) and D-2 (yes) are **Manager decisions on the defaults**; you have not explicitly confirmed them. Override before the developer starts T-B0 / T-19 if you disagree (D-1 can still change until T-22, D-2 until T-24). Q-M1 (B-016): are wing codes in Devanagari wanted? Default: no. Still open from before: Q17 (who runs AC-8.9, which PC), approval of the Hindi and Marathi drafts after T-34 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents**, **slice B** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 4 and 6: T-B0 list, slice decision, D-1, D-2) → `05-security-report.md` (section 2, F-003/SEC-1 and SEC-2; O-F3-3, O-F3-4, O-F3-6) → `04-test-report.md` (BUG-1 to BUG-4) → `02-design.md` sections 3.4 to 3.6, 3.9, 4.3, 5.2 to 5.4, 7, 9.1 (T-19 to T-28), 9.3 → ADR-009 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-13).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`, working tree clean). Never commit to `housing_society_1`. `git fetch origin`; if `origin/housing_society_1` moved, merge it first.
> 3. Check before starting: `06-manager-review.md` exists with verdict APPROVED and section 6 filled; plan status of F-003 says "approved by the Manager … slice B in Dev next". If any is false, stop and report BLOCKED.
> 4. Your task: first **T-B0** (one commit per item or one for the group, `F-003: dev — T-B0 …`): F-003/SEC-1 (`@SafeText` on `SocietyProfileUpdate.email`, `UpdateMeRequest.email` and the TS twin), F-003/SEC-2 (`logging.level.org.hibernate.orm.jdbc.error: "OFF"`), turning the two `knownGap_` tests of `SecurityStructureIT` round in the same commit; BUG-1 (`DataTable` column wrap option), BUG-2 (society name length on the stripped value), BUG-3 (`stackOnSmall` for floor, use, wing occupied), BUG-4 (screenshots default to a git-ignored folder, feature folder only with `E2E_SCREENSHOT_DIR`, README), O-F3-6 (scope the `society-name` selector). Then **T-19 to T-28** with O-F3-3 in T-19 (`CallerCheck.requireStillAllowed` returns nothing, or G-F3-2 covers it) and O-F3-4 in T-23 (`MobileSearch.pattern(text, caller.can(PEOPLE_VIEW_MOBILE))` on the flat search). D-1 = yes (T-22), D-2 = yes (T-24). → deliver code, tests, screenshots and an updated `03-dev-notes.md` (slice B section), committed per task and pushed.
> 5. Focus on: design 9.3 traps (role sync in the same transaction after flush, society lock first, no `Person` in the flat module, `saveAndFlush` before the role sync), BR-8, BR-11, US-10 (nobody loses access), the F-002 API changes of design 3.9. Reuse: `MobileSearch`, `CallerCheck`, `ConstraintErrors`, `ListPage`/`ListScreen`, `DetailsList`, `AuditLog`. Watch out: never the database `hsp`; restore F-002 screenshots before committing until BUG-4 is fixed; slices C and End are not part of this round; DC-1 to DC-7 and F-002 AC-8.9 stay not passed; F-003 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `tester` for slice B, T-B0 included).
