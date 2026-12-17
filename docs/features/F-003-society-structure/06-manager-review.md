# F-003 Society structure & residents, slices 0, A and B: Manager review (slice B from section B.0)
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

## (Slices 0 and A, past) START NEXT AGENT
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

---

# Slice B (T-B0, T-19 to T-28, rework of BUG-6, 7, 9, 10): Manager review
**Author:** manager · **Date:** 2026-12-13 · **Mode:** B (stage verification of slice B, after the security stage) · **Commit reviewed:** `bde6187` (CI run 49096243173 green) · **Round:** 2

## B.0 Verdict: APPROVED (slice B) → developer, slice C (T-C0 first)
- Slice B is accepted. Test round 2: PASS WITH MINOR ISSUES (0 Critical, 0 Major open; BUG-9 and BUG-10 Major fixed and checked by real tests; BUG-6, BUG-7 fixed; BUG-5 Minor open; BUG-8 test-only, fixed). Security: PASS WITH RISKS (0 Critical, 0 High, 1 Medium `F-003/SEC-3`, 1 Low `F-003/SEC-4`). Under ADR-008 nothing blocks.
- `F-003/SEC-1`, `F-003/SEC-2`, BUG-1 to BUG-4, O-F3-3, O-F3-4, O-F3-6 (all placed in round 1) are closed with evidence.
- **F-003 is not Done.** Slice C (T-29 to T-33) and End (T-34, T-35) are not built or tested. DC-1 to DC-7 and F-002 AC-8.9 are not passed (phase-end checks, plan section 3). Hindi and Marathi texts wait for T-34 (B-002).

## B.1 Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Developer (slice B) | Yes: T-B0 first (`a40d5f0`) with every item of round 1 section 4; then T-19 to T-28 in order (commits `7c7a12c`, `33394a8`, `30040b0`, `8cccd9c`, `7d69372`, `ef1b275`, `1c17023`, `a31ca7d`, `a6a626b`, `ac9d916`, all present); O-F3-3 in T-19, O-F3-4 in T-23 as instructed; D-1 and D-2 built as decided | 11 of 11 tasks (dev notes 10.1); every slice B AC in 10.9. **Two ACs were marked ✅ without a test that checks them (AC-7.8, AC-9.1)**: the tester caught them (BUG-9, BUG-10, Major). Fixed in the rework with tests that fail without the fix (dev notes 11) | Reuse list 10.3 (`MobileSearch`, `CallerCheck`, `ConstraintErrors`, `ListPage`/`ListScreen`, `DetailsList`, `AuditLog`, `SocietyService.lock`); registry updated (37 F-003 rows); 11 deviations listed and reasoned (10.6), all accepted, incl. 9 (date correction and agreement edit web only, design 6.2 allows) | **Process note for slice C:** an AC is ✅ only with a test or screenshot that shows the AC itself, not only the API field. The CI was red for several runs before `8a28035` (contract not regenerated, prettier on generated code); fixed and the rule written down (10.5) |
| Tester (round 1 and 2) | Yes: T-B0 item by item, every slice B AC, the four "least sure" points of the developer, own databases (`hsp_f003_recheck`, dropped), never `hsp` | Every slice B AC (round 1 section 1); round 2 limited to the four fixed bugs as instructed; BUG-5 kept open with its asserting test | 2 IT classes (`HouseholdPermissionMatrixIT` 4, `ResidentsTesterIT` 17), `residents-tester.spec.ts` (9), `T-B-*` screenshots; test integrity checked (`git diff 2ff51c7 df81922`: only markers removed, nothing weakened) | Answered the developer's ⚠ on AC-13.2 with real matrix rows. Raised AC-10.4 wording as a product-owner question (B.4) |
| Security tester | Yes: the five focus items of the tester's prompt, each with Test or Read evidence (8.1); checklist items 1, 3, 4, 5, 11 and 10 | 5 of 5 focus items; each finding with proof, fix and "When" (8.2); 7 observations | `com.hsp.flat.SecuritySliceBIT` (8 tests, 1 `knownGap_` for SEC-4); no product code changed; Testcontainers only, no server, `hsp` untouched | Added backlog B-017 itself with a proposed phase; the Manager confirms the placement below |

## B.2 Traceability (slice B; full table at the final sign-off)
| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| Round 1 carry-over | US-1 | AC-1.x (T-B0) | T-B0 | `@SafeText` on e-mail, `application.yml`, `DataTable`, `stackOnSmall`, `E2E_SCREENSHOT_DIR` | `SecurityStructureIT` (former `knownGap_` tests now assert the fix), `DataTable.test.tsx` | PASS |
| Resident roles follow links (ADR-009) | US-5 to US-8 | BR-8, BR-11 | T-19 | V11, `ResidentAccessService`, `AccessEndedListener` | `ResidentAccessServiceTest`, `SecuritySliceBIT.aTransferEndsTheSessions…`, `…aResidentEndingAFamilyMember…` | PASS |
| Owners, transfer | US-5 | AC-5.1 to 5.8 | T-20 | `HouseholdController` owners, transfer, end, make primary, end-preview | `OwnerLinkIT`, `ResidentsTesterIT` (end-preview vs reality) | PASS, BUG-5 Minor open |
| Tenants | US-6 | AC-6.1 to 6.6 | T-21 | tenancy, co-tenant, move-out, agreement | `TenancyLinkIT` | PASS |
| Family | US-7 | AC-7.1 to 7.7 | T-22 | family by admin, `POST /my-flats/{id}/family`, D-1 | `FamilyLinkIT`, `SecuritySliceBIT.aResidentGetsTheSameAnswer…` | PASS, SEC-3 Medium, SEC-4 Low |
| Family added by resident visible | US-7 | AC-7.8 | T-22, T-27, T-28 | `addedByName`, `addedOn`; `HouseholdsSection` (web, mobile) | `HouseholdsSection.test.tsx`, mobile `Households.test.tsx`, e2e AC-7.8 (real check) | PASS after BUG-9 fix |
| History, flat list | US-3, US-4, US-8 | AC-3.5, 4.4, 4.6, 4.7, 8.1 to 8.4 | T-23 | `GET /flats` occupancy, history, correct dates, remove by mistake | `FlatHistoryAndListIT`, `ResidentsTesterIT` (delete race) | PASS (closes the slice A ⚠ rows) |
| F-002 API changes, D-2 | US-10 | AC-10.5, 10.6 | T-24 | people search, invite without flat text | `PeopleListIT`, `PeopleWriteIT`, `MyFlatsAndPeopleIT` | PASS |
| Link residents | US-10 | AC-10.1 to 10.4 | T-25 | `LinkProposalController` | `LinkProposalIT`, `ResidentsTesterIT` (odd labels) | PASS; AC-10.4 wording question Q-M2 |
| My flat | US-9 | AC-9.1 to 9.6 | T-22, T-26 to T-28 | `MyFlatController`, `MyFlatScreen` (web, mobile) | `MyFlatsAndPeopleIT`, `MyFlatScreen.test.tsx`, e2e AC-9.1 (real check) | PASS after BUG-10 fix |
| Permissions, isolation | — | AC-13.2, 13.3, 13.8 | T-19 to T-25 | `@PreAuthorize` on 16 endpoints, `HspRepository` | `HouseholdPermissionMatrixIT`, `SecuritySliceBIT.anIdOfAnotherSociety…`, tester society B test (16 paths) | PASS |
| Screens, texts | US-5 to US-10 | AC-13.5 to 13.7 | T-26 to T-28 | shared hooks, 8 web and 8 mobile routes | `residents.spec.ts`, `residents-tester.spec.ts`, jest, `expo export` | PASS (no phone check; Hindi and Marathi in T-34) |

## B.3 Evidence I checked myself
- **Preconditions:** branch `feature/F-003-society-structure`, tree clean at start; `05-security-report.md` section 8 has 0 Critical, 0 High; CI run 49096243173 on `bde6187` success (also 49083940628 on `df81922`, 49086305384 on `ac9e5d8`); `origin/housing_society_1` (`9f81118`) is contained in the branch.
- **Commits:** all 15 task and rework commits named in dev notes 10.1 and 11 exist (`git cat-file`).
- **SEC-4 confirmed in code:** `LinkCommandService.addFamilyAsResident` compares `existing` with every link of `links.findCurrentOfFlat(flatId)`, with no household or tenancy filter (`backend/src/main/java/com/hsp/flat/service/LinkCommandService.java`, around lines 438 to 444). `endFamilyAsResident` right below already has the correct `sameHousehold` check, which can be reused.
- **BUG-5 assertions present:** `ResidentsTesterIT.java:176` and `web/e2e/residents-tester.spec.ts:224` assert the current (wrong) behaviour, to be turned round when fixed.
- **Registry:** 37 rows mention F-003 in `docs/FEATURE_REGISTRY.md`.
- **Tests run:** see B.3a.

### B.3a Manager test run
`./mvnw.cmd -B verify -Dtest=NoSuch -Dit.test=<slice B classes>` on `bde6187` (Testcontainers database, never `hsp`), 2026-12-13: **BUILD SUCCESS, 68 tests, 0 failed, 0 skipped**.
- `com.hsp.flat.SecuritySliceBIT` 8 (the `knownGap_` test for SEC-4 passes, so the gap is still open, as reported), `SecurityStructureIT` 11 (former `knownGap_` tests of SEC-1, SEC-2 now assert the fix), `HouseholdPermissionMatrixIT` 4, `ResidentsTesterIT` 16, `FamilyLinkIT` 5, `OwnerLinkIT` 8, `TenancyLinkIT` 5, `FlatHistoryAndListIT` 5, `LinkProposalIT` 4, `MyFlatsAndPeopleIT` 2.
- Small count difference: the test report (round 1 section 3) says `ResidentsTesterIT` has 17 tests; the file has 16 `@Test` methods and 16 ran. No test is missing from any listed AC; the tester corrects the number in the slice C report.
- Full suites (backend 390 integration, shared, web, mobile, Playwright 65) were not repeated by me (ADR-011: the full suite runs at phase end); they are green in CI run 49096243173 on the same commit and in the tester's round 2.

## B.4 Open items and decisions
| ID | Type | Severity | Decision |
|---|---|---|---|
| `F-003/SEC-3` | sec | Medium | **Backlog B-017, Phase 1, together with B-004 / SEC-31** (before the first deployment to any server, at the latest with F-025): per-resident limit on `POST /my-flats/{id}/family` (refused tries and successes per day, per resident and per society), audit row `FAMILY_ADD_REFUSED` (actor, no number), audit row when the limit is hit. Option (c), confirm-by-code before the number is reserved, is reviewed with F-010. D-1 stays. Not blocking: no message is sent to the number yet (BR-17) and the app is not deployed |
| `F-003/SEC-4` | sec | Low | **Fix now in T-C0, the first task of slice C** (same pattern as T-B0): limit the `ALREADY_LINKED` answer to the caller's own household and tenancy (reuse the `sameHousehold` rule of `endFamilyAsResident`); every other existing number gets `MOBILE_NOT_AVAILABLE`. Turn `com.hsp.flat.SecuritySliceBIT.knownGap_aTenantLearnsWhoIsInTheOwnerHouseholdByTryingNumbers` round in the same commit (expect `MOBILE_NOT_AVAILABLE`, rename without `knownGap_`). Check `FamilyLinkIT` and `ResidentsTesterIT` D-1 tests still hold (the tester's round 1 note 3 accepted the old behaviour; it now changes) |
| `F-003/BUG-5` | bug | Minor | **Fix in T-C0** (backlog B-018 for tracking, planned F-003 T-C0). It is F-003's own defect and F-003 is still open, so it is fixed before the feature sign-off rather than carried. Optional field for the chosen new owner(s) in the end-preview request (not in the scope), regenerate the contract with `pnpm api:sync` (never prettier on `packages/shared/api`), web and mobile `TransferForm` send it; turn round `ResidentsTesterIT.java:176` and `residents-tester.spec.ts:224`. About 0.5 day. If it grows beyond 1 day the developer stops and reports; then it moves to Phase 1, first batch |
| O-F3-9 | tidy | — | **T-C0:** in `LinkProposalService.confirm` take the society lock (`begin`) before `requireUnlinked` |
| Tester cosmetic observations (round 1) | cosmetic | — | **T-35** (screenshot pass of every F-003 screen): proposed flat "TB-2" next to the "Choose flat" input, "Tenant:" with no value in the flats list, move-in date without a label |
| O-F3-7 | accepted risk | — | Stays in B-014 (admin "in my society" vs "elsewhere"), as in design 7 |
| O-F3-8, O-F3-10, O-F3-11 | observation | — | No action |
| Q-M2: AC-10.4 vs two resident roles | question | — | **For the product owner** (backlog B-019, not blocking). When the admin confirms a link for a person who had two resident roles in F-002 (for example Owner and Tenant), the link keeps the role of that link and drops the other (design 3.6; the screen says so). AC-10.4 promises "no one loses a role by the upgrade" for people **not yet linked**, which holds. **Manager default:** design 3.6 stays (roles follow links, ADR-009); the admin adds a second link to give the second role back. Answer before the F-003 final sign-off |
| BUG-8 | test flake | Minor | Closed (wait added; runs 3, 4 and round 2 clean) |

## B.5 Fix list
None (not sent back). T-C0 above is the first developer task of slice C.

## B.6 Plan update
Status set to: "Slice B approved by the Manager; next: developer, T-C0 then T-29 to T-33". Backlog: B-017 confirmed (SEC-3 Phase 1 with B-004; SEC-4 now T-C0), B-018 (BUG-5, T-C0), B-019 (Q-M2). Risk added: ACs marked done without a test of the AC itself (BUG-9, BUG-10). Remaining estimate: T-C0 about 0.6 + C 6.0 + End 2.75 = **about 9.35 developer days**, plus one test and security round and the final sign-off.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 Society structure & residents, slice C and End (T-C0, then T-29 to T-35), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice B approved (`06-manager-review.md` section B.0 to B.6), T-C0 defined (B.4), plan updated, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Not blocking: **Q-M2 (B-019)**: when the admin links a person who had two resident roles in F-002, they keep only the role of that link (design 3.6). Default: keep design 3.6; the admin adds a second link to give the second role back. Answer before the F-003 final sign-off. Still open from before: Q-M1 (B-016, Devanagari wing codes, default no), Q17 (who runs F-002 AC-8.9, which PC), approval of the Hindi and Marathi drafts after T-34 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents**, **slice C** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` sections B.0 and B.4 (T-C0 list) → `05-security-report.md` section 8.2 (`F-003/SEC-4`, O-F3-9) → `04-test-report.md` slice B (BUG-5) → `02-design.md` sections 2.3, 4.4, 5.5, 7, 9.1 (T-29 to T-33), ADR-010 → `03-dev-notes.md` sections 10 and 11 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-13).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`, working tree clean). Never commit to `housing_society_1`. `git fetch origin`; if `origin/housing_society_1` moved, merge it first.
> 3. Check before starting: `06-manager-review.md` has section B.0 with verdict APPROVED (slice B); the F-003 plan row starts with "Slices 0, A and B approved by the Manager". If any is false, stop and report BLOCKED.
> 4. Your task: first **T-C0** (about 0.6 day, commit `F-003: dev — T-C0 …`): (a) **F-003/SEC-4**: in `LinkCommandService.addFamilyAsResident` answer `ALREADY_LINKED` only for a person in the caller's own household and tenancy (reuse the `sameHousehold` rule of `endFamilyAsResident`), every other existing number gets `MOBILE_NOT_AVAILABLE`; turn `com.hsp.flat.SecuritySliceBIT.knownGap_aTenantLearnsWhoIsInTheOwnerHouseholdByTryingNumbers` round in the same commit and drop the `knownGap_` prefix; (b) **BUG-5** (B-018): optional new owner(s) in the end-preview request, `pnpm api:sync` (never prettier on `packages/shared/api`), web and mobile `TransferForm` send it, turn round `ResidentsTesterIT.java:176` and `web/e2e/residents-tester.spec.ts:224`; if BUG-5 grows beyond 1 day, stop it and report (it then moves to Phase 1); (c) **O-F3-9**: `LinkProposalService.confirm` takes the society lock before `requireUnlinked`. Then **T-29 to T-33** (import and export, ADR-010), with O-F3-1 in T-29 and T-32 (every text cell written as text; a leading `=`, `+`, `-`, `@`, tab, CR neutralised in every column). → deliver code, tests, screenshots and `03-dev-notes.md` section 12 (slice C), committed per task and pushed.
> 5. Focus on: an AC is ✅ only with a test or screenshot that shows the AC itself, not only the API field (slice B lesson, BUG-9, BUG-10). Reuse: `MobileSearch`, `CallerCheck`, `ConstraintErrors`, `ListPage`/`ListScreen`, `AuditLog`, `SocietyService.lock`, `TextRules`/`@SafeText`. Watch out: never the database `hsp`; F-003/SEC-3 is NOT in this task (Phase 1, B-017); End (T-34, T-35) follows slice C in the same developer round (section 6 item 3 of this review), before the tester; DC-1 to DC-7 and F-002 AC-8.9 stay not passed; F-003 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block after End T-34, T-35 (next: `tester` for slice C and End, T-C0 included).

---

# Slice C and End (T-C0, T-29 to T-35): final review of F-003, round 1
**Author:** manager · **Date:** 2026-12-17 · **Mode:** C (final sign-off of the feature), after the slice C and End security stage · **Commit reviewed:** `b4b947f` (CI run 49856889304: **failure**) · **Round:** 1 of the final review

## C.0 Verdict: SENT BACK → developer (two test-only fixes, F-003/BUG-12 Major and BUG-13 Minor); sign-off prepared
- Slice C and End are accepted on content. Test: PASS WITH MINOR ISSUES (0 Critical, 0 Major; BUG-11 Minor, 3 cosmetic notes). Security: PASS WITH RISKS (0 Critical, 0 High; `F-003/SEC-5` Medium, `F-003/SEC-6` Low). Under ADR-008 none of these blocks; all are placed in C.4.
- **What blocks: the CI of the branch is red.** The `e2e` job failed on every completed push since T-32 (runs 49834696478, 49839809424, 49846235042, 49856889304; 49829898650 failed the contract check of T-32, fixed later). Every e2e failure is the same: `layout.spec.ts:17` cannot log the admin in (`getByTestId('code-sent-to')` not found, `support.ts:55`). New defect **`F-003/BUG-12` (Major, test infrastructure)**, C.5. The pull request to `housing_society_1` is not opened with a red CI: it would turn the main branch red and AC-13.1 (CI runs the browser tests and they pass) is not met in fact.
- **Product owner answers (2026-12-17, during this review):** Q16 approved (drafts load in C.5 item 8, then a tester re-check), Q-M2 "YES" = design 3.6 stays, Q-M1 "NO", Q17 still open (explained again in C.4).
- **My own run found a second, smaller defect:** `FlatExportIT` fails between 00:00 and 05:30 IST because the test clock is always in UTC (`F-003/BUG-13`, Minor, test support, C.3a). Fixed in the same rework (C.5 item 7).
- Both the developer (dev notes 12.5, 12.8) and the tester (test report section 4) wrote "CI not looked at" and explained the same local failure as the login limit of the day. CI starts on a fresh database every run, so that explanation does not hold there.
- **F-003 is not Done.** After BUG-12 and BUG-13 are fixed and CI is green, round 2 of this review signs off and opens the pull request (C.7 is ready). No tester or security round is needed for these test-only fixes unless product code changes (C.5).

## C.1 Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules (reuse, generic, self-verify, registry, handoff) | Notes |
|---|---|---|---|---|
| Developer (slice C and End) | Yes: T-C0 first (`b57e4e7`, SEC-4, BUG-5, O-F3-9 exactly as B.4 asked; `knownGap_` test turned round and renamed), then T-29 to T-35 in order, one commit per task (`9d30f70`, `75f69fa`, `e8522fd`, `8f851f2`, `5538642`, `28ba84d`); End in the same round before the tester, as asked | 11 of 11 tasks (12.1); every AC of US-11, US-12, US-13 in 12.10. Applied the slice B lesson: each AC row names a test or screenshot of the AC itself. AC-13.3 honestly ⚠ (approval is the product owner's) | Reuse list 12.3 (`SpreadsheetReader/Writer`, `AuditLog`, `AdvisoryLock`, `ListPage`, `AbstractPermissionMatrixIT`); registry updated (42 F-003 rows, incl. `api/files.ts`, `saveDownload`, `FileUpload`, `ImportFlatsScreen`); 3 own defects found and fixed (12.6). **Gap:** CI of the last push not looked at (12.5 "Not claimed green here") | The red e2e run of `5538642` (49834696478) was already there when the developer wrote 12.5 |
| Tester | Yes: T-C0 item by item, every slice C and End AC, own hostile cases (20), own database `hsp_f003_tc`, never `hsp` | Every AC in section 1; BUG-11 and the AC-12.3 note raised for a decision instead of being glossed over | `ImportExportTesterIT` (20), `TesterSec4IT` (1), `import-tester.spec.ts`, 12 `T-C-*` screenshots; nothing of the developer's weakened | **Gap:** "CI of the branch: not looked at by me"; the local `layout.spec.ts` failure was explained, not investigated |
| Security tester | Yes: all focus items of the tester's prompt (zip bomb, XXE, formula, file name, audit, isolation, roles, parallel imports, T-C0, CORS, drafts), each with Test, Read or Measured evidence (9.1) | 17 rows, checklist 11 items, each finding with proof, fix and "When" (9.2) | 4 test classes (11 active tests, 2 measurement tests behind `-Dhsp.secLoad=true`); no product code changed; Testcontainers only. `dependency-check` not runnable offline: OSV and `pnpm audit` used instead and said so | Good finding SEC-5 with a measured threshold |

## C.2 Traceability (whole feature)
Slices 0 and A in detail: section 2 above; slice B in detail: section B.2. Summary for the whole feature, with slice C and End in detail:

| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| F-002 carry-over B-012, O-S1 | US-1 | AC-1.1 to 1.10 | T-1 to T-9, T-B0 | `MobileSearch`, `ConstraintErrors`, `TextRules`/`@SafeText`, `DataTable` | section 2 rows; `SecurityStructureIT` (SEC-1, SEC-2 fixed in T-B0) | PASS |
| Society profile | US-2 | AC-2.1 to 2.5 | T-13 | `GET/PUT /society` | `SocietyProfileIT`, `SecurityStructureIT` | PASS |
| Wings | US-3 | AC-3.1 to 3.5 | T-14, T-23 | `/wings` | `WingIT`, `StructureTesterIT`, `FlatHistoryAndListIT` | PASS |
| Flats | US-4 | AC-4.1 to 4.8 | T-15, T-23 | `/flats` | `FlatIT`, `FlatHistoryAndListIT`, `ResidentsTesterIT` | PASS |
| Owners, transfer | US-5 | AC-5.1 to 5.8 | T-20, T-C0 (b) | owners, transfer, end-preview with `newOwnerIds` | `OwnerLinkIT`, `ResidentsTesterIT` (BUG-5 assertion turned round), `residents-tester.spec.ts` | PASS (BUG-5 fixed) |
| Tenants | US-6 | AC-6.1 to 6.6 | T-21 | tenancy, move-out | `TenancyLinkIT` | PASS |
| Family | US-7 | AC-7.1 to 7.8 | T-22, T-C0 (a) | family by admin and by resident | `FamilyLinkIT`, `SecuritySliceBIT.aTenantCannotLearnWhoIsInTheOwnerHousehold…`, `TesterSec4IT`, e2e AC-7.8 | PASS (SEC-4 fixed; SEC-3 → B-017) |
| History | US-8 | AC-8.1 to 8.4 | T-23 | history, correct dates, remove by mistake | `FlatHistoryAndListIT` | PASS |
| My flat | US-9 | AC-9.1 to 9.6 | T-26 to T-28 | `MyFlatController`, `MyFlatScreen` | `MyFlatsAndPeopleIT`, e2e AC-9.1 | PASS |
| Old labels become flats | US-10 | AC-10.1 to 10.6 | T-24, T-25, T-C0 (c) | `LinkProposalController`, lock before `requireUnlinked` | `LinkProposalIT`, `ResidentsTesterIT` | PASS; O-F3-9 by code only; Q-M2 (B-019) default applied |
| Import: template | US-11 | AC-11.1 | T-30, T-33 | `GET /flat-imports/template`, S-17 | `FlatImportIT`, `import.spec.ts`, `S-17-import-*` | PASS |
| Import: check | US-11 | AC-11.2 | T-29, T-30 | `POST /flat-imports/preview`, `SpreadsheetReader` | `FlatImportIT`, `ImportExportTesterIT` (fake, `.xls`, password, truncated, zip bomb, row limits), `SpreadsheetHostileXmlSecTest` (XXE) | PASS (SEC-5 → B-020) |
| Import: errors | US-11 | AC-11.3 | T-31, T-33 | error file `GET …/errors` | `FlatImportIT`, `import.spec.ts`, `import-tester.spec.ts`, `SecurityImportExportIT` (no formula cell) | PASS (not opened in real Excel) |
| Import: all or nothing | US-11 | AC-11.4, 11.9 | T-31 | `POST /flat-imports`, `AdvisoryLock` per society | `FlatImportAtomicIT`, `ImportExportTesterIT` (`[200, 409, 409]`, late failure 422), `SecurityImportExportIT` (two societies) | PASS |
| Import: existing data | US-11 | AC-11.5, 11.6, 11.8 | T-30 | `FlatImportValidator` | `FlatImportIT`, `ImportExportTesterIT` | PASS |
| Import: formulas | US-11 | AC-11.7 | T-30 | `FlatImportValidator`, `SpreadsheetReader.text` | `FlatImportIT`, `ImportExportTesterIT` (21 columns, 6 characters) | PASS with the ruling of C.4 (BUG-11) |
| Import: time, audit | US-11 | AC-11.10, 11.11 | T-31 | `IMPORT` audit row | `FlatImportTimingIT` (1.5 s / 27.4 s), `SecurityImportExportIT.theAuditRowKeepsACleanFileName…` | PASS (SEC-6 → B-021) |
| Import not on mobile | US-11 | AC-11.12 | T-33 | `menu.ts` `webOnly` | `HomeScreen.test.tsx`, `menu.test.ts` | PASS |
| Export | US-12 | AC-12.1, 12.2 | T-32, T-33 | `GET /flats/export`, `SpreadsheetWriter` quote prefix | `FlatExportIT`, `ImportExportTesterIT` (junk filters, formula-like data), `import.spec.ts` | PASS (not opened in real Excel) |
| Export imports again | US-12 | AC-12.3 | T-32 | same columns as the template | `FlatExportIT.anExportedFileImportsAgainWithoutErrors`; tester TC-12.3-1 | PASS with the ruling of C.4 |
| Export: masking, roles | US-12 | AC-12.4, 12.5 | T-32 | `FLATS_EXPORT`, `PEOPLE_VIEW_MOBILE` | `FlatExportIT`, `FlatPermissionMatrixIT`, `SecurityImportExportIT` | PASS |
| CI browser tests | US-13 | AC-13.1 | T-11 | `ci.yml` `e2e` job | CI runs | **FAIL now: BUG-12** (was PASS until `b57e4e7`, run 49100147449) |
| Hindi and Marathi drafts | US-13 | AC-13.2 | T-34 | `drafts/hi.json`, `mr.json`, `i18n-drafts/*.properties` | `drafts.test.ts`, `I18nDraftsTest` | PASS |
| Drafts approved and loaded | US-13 | AC-13.3 | T-34 | procedure dev notes 12.7 | — | **Approved by the product owner 2026-12-17** (Q16); loading them is C.5 item 8, checked by the tester before round 2 |
| Dependencies, images | US-13 | AC-13.4 | T-10 | `TestImages` | `TestImagesTest`; OSV, `pnpm audit` (security 9.1 row 14) | PASS |
| Screenshots, mobile, texts, permissions | US-13 | AC-13.5 to 13.8 | T-16 to T-18, T-26 to T-28, T-33, T-35 | every F-003 screen; `RolePermissions` | `screenshots/` (S-10 to S-18, normal and error state, 1280 and 390), jest 126, `expo export`, `keys.test.ts`, `FlatPermissionMatrixIT` | PASS (no phone check; DC-7 Phase 1) |

## C.3 Evidence I checked myself
- **Preconditions:** branch `feature/F-003-society-structure`, tree clean at the start; `origin/housing_society_1` (`9f81118`) is contained in the branch (`git merge-base --is-ancestor`), so no merge is needed.
- **CI:** `gh run list` for the branch: last green run 49100147449 (`b57e4e7`, T-C0). Since then: 3 cancelled (superseded), 5 failed. `gh run view 49856889304 --log-failed`: backend and frontend jobs green, `e2e` 69 passed, 1 failed (`layout.spec.ts:17`, test 48 of 70). Runs 49834696478, 49839809424, 49846235042: the same test, the same line.
- **Cause (read):** `playwright.config.ts` runs one worker in file order. `import-tester.spec.ts` and `import.spec.ts` (new in T-33 and in the tester's round) clear `login_code`/`login_failure` in `beforeAll` and then log the admin in several times; `layout.spec.ts` runs right after them, does not clear, and its `logInAsAdmin` gets no code (BR-6 hourly limit per number). `close-states.spec.ts`, `explore.spec.ts`, `fixround*.spec.ts` already clear. The developer should confirm this from the trace artifact of run 49856889304 before fixing.
- **Rulings written into the requirements:** AC-11.7 and AC-12.3 in `01-requirements.md` carry a dated Manager note (C.4).
- **Registry and architecture:** `docs/FEATURE_REGISTRY.md` has 42 F-003 rows including `com.hsp.common.spreadsheet`, `api/files.ts`, `saveDownload`, `FileUpload`, `ImportFlatsScreen`. `docs/architecture/ARCHITECTURE.md` describes the `flat` module, the society row lock and the spreadsheet rule (ADR-010). The CORS change (`Content-Disposition` exposed) is small and needs no ADR. No decision change without an ADR.
- **Tests run:** C.3a.

### C.3a Manager test run
`./mvnw.cmd -B verify -Dtest=SpreadsheetTest,SpreadsheetHostileXmlSecTest,I18nDraftsTest -Dit.test=FlatImportIT,FlatImportAtomicIT,FlatExportIT,ImportExportTesterIT,SecurityImportExportIT,FlatPermissionMatrixIT,TesterSec4IT,SecurityBaselineIT` on `b4b947f` (Testcontainers database, never `hsp`), 2026-12-17 at 01:00 IST: unit 20 of 20 green (`SpreadsheetTest` 11, `SpreadsheetHostileXmlSecTest` 4, `I18nDraftsTest` 5); integration **59 of 60, 1 failure**: `FlatExportIT.theExportHasTheTemplateColumnsTheFiltersOfTheListAndCurrentLinksOnly:104`, 400 `validation.dateFuture` on ending a link with `LocalDate.now()`. All others green: `FlatImportIT` 14, `FlatImportAtomicIT` 1, `ImportExportTesterIT` 20, `SecurityImportExportIT` 7, `FlatPermissionMatrixIT` 4, `TesterSec4IT` 1, `SecurityBaselineIT` 7, `FlatExportIT` 5 of 6.
- **Cause (read and proven):** the test clock `MutableClock` (`backend/src/test/java/com/hsp/common/testsupport/MutableClock.java`) returns itself from `withZone`, always in UTC. So in tests `BusinessTime.today(clock)` gives the **UTC** date, while the test sends `LocalDate.now()` in the PC's zone (IST). Between 00:00 and 05:30 IST these differ by one day and the server sees a future date. Re-run of `FlatExportIT` with `-Duser.timezone=UTC`: **6 of 6 green** (failsafe report shows `user.timezone=UTC`). CI runs in UTC, so it never shows there. Production is not affected: the real bean is `Clock.systemUTC()`, whose `withZone(Asia/Kolkata)` is correct, and no product code calls `LocalDate.now()` (grep over `src/main/java`). New defect **`F-003/BUG-13` (Minor, test support)**; it is fixed in this rework because the phase-end full suite is run on a PC in India (C.5 item 7).
- Full suites were not repeated by me (ADR-011: the full suite runs at phase end). The backend and frontend CI jobs are green on `b4b947f` (run 49856889304).

## C.4 Open items and decisions
| ID | Type | Severity | Decision |
|---|---|---|---|
| `F-003/BUG-12` | bug (test infrastructure) | **Major** | **Fix now**, C.5. Blocks the sign-off because CI is red and AC-13.1 is not met |
| `F-003/BUG-13` | bug (test support) | Minor | **Fix now with BUG-12** (C.5 item 7): about 10 lines in test code, and the phase-end full suite runs on a PC in India. Does not block by itself |
| `F-003/SEC-5` | sec | Medium | **Backlog B-020: Phase 1, first developer task of the first Phase 1 batch, and in any case before the first deployment to any server (with B-004).** Not in this rework: the API is not deployed, the attack needs a Society Admin token, and putting it in now would add a security re-check to the close of F-003. The security tester's measurement tests become the asserts of the fix |
| `F-003/SEC-6` | sec | Low | **Backlog B-021: with the first feature that shows or exports the audit log.** No code change now |
| `F-003/BUG-11` | bug | Minor | **Accepted as built; AC-11.7 wording amended** (dated note in `01-requirements.md`). Spaces, tab and CR around a cell are trimmed before the first-character rule. Reason: no formula can pass (`\t=1+1` is refused after the trim, confirmed by the security tester, 9.1 row 3), and trimming pasted whitespace is kinder to the admin than refusing it. Closed, no code change. The product owner can ask for the strict reading as a change request |
| Observation 1, AC-12.3 | wording | — | **AC-12.3 reads "the format fits"**: an export imports again without errors into a society where its numbers are free; a number of another society is "number not available" (F-002 E-4), which is the isolation rule. Dated note in `01-requirements.md`. No code change |
| Observations 2 and 3 (S-17) | cosmetic | — | Backlog B-022, Phase 1 with the web screenshot checks |
| O-F3-12 to O-F3-16 | observation | — | Accepted as written in security 9.2. **O-F3-13** (Treasurer exports every full number, by design AC-12.5, audited): stays; the product owner can take `PEOPLE_VIEW_MOBILE` from the Treasurer later as a change request |
| Rate limit on the admin file endpoints | sec note | — | Reviewed with B-020 (security 9.1 row 17) |
| AC-13.3 / Q16 | product owner | — | **Answered 2026-12-17: approved** by the product owner (message in this review session: "Q16 is approved"). Recorded as `Approved by: product owner, date: 2026-12-17`; the developer writes this line into dev notes 12.7 and loads the drafts (procedure 12.7 step 3 and 4) in this rework, C.5 item 8. The drafts were written by a non-native speaker (12.7); the product owner approved them as they are |
| Q-M2 (B-019) | product owner | — | **Answered 2026-12-17: "YES"** to the question in the round 1 block ("keep design 3.6?"). So design 3.6 stays: a person the admin links keeps only the role of that link; the admin adds a second link for a second role (ADR-009). No change, B-019 closed. *If "YES" was meant as "yes, change it", the product owner says so and it becomes a change request* |
| Q-M1 (B-016) | product owner | — | **Answered 2026-12-17: NO.** Devanagari wing codes are not wanted; the rule (Latin letters and digits) stays. B-016 closed |
| Q17 | product owner | — | **Still open; explained again in plain words** (product owner: "didn't get it"). F-002 AC-8.9 (= F-001 AC-1.6) is a timed setup test: a person who never had the project on their PC installs only the basics (Docker, Java 21, Node 24, pnpm), follows `README.md` from the start, and the backend, the web app and the mobile development server must run in under 30 minutes, with start and end time written down. The question is only: **who does it (you or a helper) and on which computer** (one that never had HSP on it, for example another laptop or a fresh Windows user account). Needed for the Phase 0 sign-off, not for F-003 |
| DC-1 to DC-7, F-002 AC-8.9 | phase-end checks | — | Not passed and not claimed. Phone checks are Phase 1 (plan section 3); AC-8.9 is Phase 0 |

## C.5 Fix list (developer)
1. **F-003/BUG-12.** Open the `e2e-failure` artifact of run 49856889304 and confirm why `logInAsAdmin` in `layout.spec.ts` gets no code (expected: the BR-6 hourly code limit of the admin, used up by `import-tester.spec.ts` and `import.spec.ts`).
2. Fix it once for every spec, not by one more copy of the reset line: for example a helper in `web/e2e/support.ts` (or `db.ts`) that clears `login_code` and `login_failure`, called by `logInAsAdmin`/`logInWithCode` (or a `beforeAll` in every spec that logs in). Keep the specs that test the limits themselves (`explore.spec.ts`, `fixround*.spec.ts`) working: they must not be cleared halfway through a test. **No change to product code, and no higher login limit in the backend.**
3. Run the whole Playwright suite twice in a row on one new database (never `hsp`): both runs green, without a manual reset in between.
4. Push and wait for CI. Record the run id and the result of **all three jobs** in `03-dev-notes.md` (new section 13, short). The fix is done only when the CI run of the pushed commit is green.
5. Restore any committed screenshot that a local full run rewrote (as before).
6. If anything outside `web/e2e/` and `backend/src/test/` needs to change, stop and report: then the tester re-checks before round 2.
7. **F-003/BUG-13.** Make `MutableClock.withZone(zone)` return a clock in that zone that keeps the same offset (so `BusinessTime.today(clock)` in tests is the India date, as in production), instead of `this`. Prove it: a small unit test of `MutableClock` with a fixed instant at 20:00 UTC (01:30 IST the next day) that expects the IST date from `BusinessTime.today`; and `FlatExportIT` green with `-Duser.timezone=Asia/Kolkata` **and** with `-Duser.timezone=UTC`. Then run the whole backend `verify` once with the JVM in IST to find other tests that relied on the UTC date, and fix only test code. Own commit `F-003: dev — BUG-13 test clock keeps the zone`.
Estimate: about 0.5 day for both. Commit BUG-12 as `F-003: dev — BUG-12 e2e login limit between specs`.
8. **AC-13.3, approved drafts (added 2026-12-17 after the product owner's answer to Q16).** Write `Approved by: product owner, date: 2026-12-17` into dev notes 12.7, then follow 12.7 steps 3 and 4 exactly: move the front-end drafts over `packages/shared/i18n/locales/hi.json` and `mr.json` (the F-001 lines `app.name`, `status.*`, `test.devanagari` stay as they are), move the server drafts over `backend/src/main/resources/messages_hi.properties` and `messages_mr.properties`, delete the drafts, change `drafts.test.ts` and `I18nDraftsTest` to check the loaded files (same key list as English, same placeholders), and take a screenshot of one screen in Hindi and one in Marathi at 1280 and 390 px. Run shared, web, mobile tests, `pnpm lint`, `typecheck`, `format:check`. Own commit `F-003: dev — T-34 load the approved Hindi and Marathi texts`. This changes product files, so **the tester re-checks before round 2** (item 6 does not apply to item 8). About 0.5 day.

## C.6 Plan update
F-003 status: "Final review round 1: SENT BACK to developer for F-003/BUG-12 (CI e2e red) and BUG-13 (test clock in UTC); slice C and End accepted on content". Backlog: B-020 (SEC-5, Phase 1 first batch, before any deployment), B-021 (SEC-6, with the audit viewer), B-022 (S-17 cosmetic, Phase 1). BUG-11 closed by the AC-11.7 ruling; AC-12.3 ruling. Risk added: CI not looked at by the stages that end a feature. Status log line added. **Addendum 2026-12-17 (product owner answers):** Q16 approved (B-002, AC-13.3 → C.5 item 8), Q-M2 "YES" = design 3.6 stays (B-019 closed), Q-M1 "NO" (B-016 closed), Q17 still open (explained again in C.4).

## C.7 Pull request, prepared for round 2 (not opened)
- **Title:** `F-003: Society structure & residents`
- **Base / head:** `housing_society_1` ← `feature/F-003-society-structure`
- **Body:** summary (society profile, wings, flats, owners, tenants, family, history, My flat, linking of old labels, import and export from Excel, Hindi and Marathi texts approved and loaded, F-002 carry-over B-012); the traceability table C.2; test verdicts per slice (all PASS WITH MINOR ISSUES, 0 Critical or Major open); security verdicts per slice (all PASS WITH RISKS, 0 Critical or High open; SEC-3 B-017, SEC-5 B-020, SEC-6 B-021); product owner answers (Q16 approved, Q-M2 design 3.6 stays, Q-M1 no) and the open Q17; not passed: DC-1 to DC-7, F-002 AC-8.9; links to `docs/features/F-003-society-structure/01` to `06`. Round 2 fills in the green CI run id and opens it with `gh pr create`.

## (Final review round 1, past) START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (then `tester` for a short re-check, then `manager` for round 2) |
| **Feature** | F-003 Society structure & residents, final review fixes F-003/BUG-12, BUG-13 and loading the approved Hindi and Marathi texts (AC-13.3), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`, already contained) |
| **Ready to start?** | ✅ Yes: fix list C.5 items 1 to 8 is written, the failing CI run 49856889304 and its artifact exist, Q16 approval recorded, plan updated, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Only **Q17** (not blocking F-003, needed for the Phase 0 sign-off): who does the timed 30-minute setup from `README.md` on a computer that never had HSP (you or a helper), and which computer. Q16, Q-M2 and Q-M1 are answered and recorded |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents**, final review fixes **F-003/BUG-12**, **F-003/BUG-13** and **loading the approved Hindi and Marathi texts** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` sections C.0, C.3, C.3a, C.4 and C.5 → `03-dev-notes.md` section 12.7 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-17) → `web/e2e/support.ts`, `web/e2e/layout.spec.ts`, `web/e2e/import.spec.ts`, `web/e2e/import-tester.spec.ts`, `web/playwright.config.ts`, `backend/src/test/java/com/hsp/common/testsupport/MutableClock.java`, `backend/src/main/java/com/hsp/common/time/BusinessTime.java`.
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`, working tree clean). Never commit to `housing_society_1`. `git fetch origin`; if `origin/housing_society_1` moved, merge it first.
> 3. Check before starting: `06-manager-review.md` has section C.0 with verdict SENT BACK (BUG-12, BUG-13) and C.4 records Q16 as approved. If not, stop and report BLOCKED.
> 4. Your task: fix list C.5 items 1 to 8. BUG-12: confirm the cause from the CI artifact of run 49856889304, clear the login limit in one shared place for every spec that logs in, keep the limit tests working, no product code change and no higher limit, two full green Playwright runs in a row on a new database (never `hsp`). BUG-13: `MutableClock.withZone` keeps the zone, unit test at 20:00 UTC, `FlatExportIT` green in IST and in UTC, one backend `verify` with the JVM in IST. Item 8: approval line in 12.7, drafts moved over the loaded files as 12.7 steps 3 and 4, tests changed to check the loaded files, one screenshot in Hindi and one in Marathi at 1280 and 390 px. Push and wait for the CI run of your last commit. → deliver three commits, `03-dev-notes.md` section 13 with the CI run id and the result of all three jobs, pushed.
> 5. Focus on: the work is done only when CI is green on your last pushed commit; "not looked at" is not accepted. Watch out: never the database `hsp`; SEC-5, SEC-6, BUG-11 and the cosmetic notes are NOT in this task (backlog B-020 to B-022, BUG-11 closed by a ruling); for BUG-12 and BUG-13, if anything outside `web/e2e/` and `backend/src/test/` must change, stop and report; F-003 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `tester`, short re-check of CI green, BUG-12, BUG-13 and AC-13.3 loaded texts; then `manager`, final review round 2).

---

# Final review of F-003, round 2 (sign-off)
**Author:** manager · **Date:** 2026-12-17 · **Mode:** C (final sign-off) · **Commit reviewed:** `454b3fa` (CI run 49966931792: success; last code commit `28750e4`, run 49909992698: success) · **Round:** 2 of the final review

## D.0 Verdict: APPROVED, F-003 is Done
- Every blocker of round 1 is gone. **F-003/BUG-12 (Major)** fixed in `c5cbd89` (`clearLoginLimits()` in `web/e2e/db.ts`, called by `logInAsAdmin` in `web/e2e/support.ts`; limit specs use `logInWithCode` and are unchanged). **F-003/BUG-13 (Minor)** fixed in `82ed1af` (`MutableClock.withZone` returns a zoned view; `MutableClockTest`). Test code only, as C.5 item 6 asked.
- **AC-13.3** met: the approved Hindi and Marathi texts are loaded (`e23713d`), drafts removed, tests check the loaded files. Tester re-check: PASS, 0 new defects (`04-test-report.md` last section).
- Blocking rule (ADR-008): 0 Critical or Major defects and 0 Critical or High security findings open. Every Minor, Medium and Low item has a backlog row with a planned phase (D.4).
- Pull request opened: https://github.com/surajmane24/housing_society_project/pull/16 (not merged; the product owner merges).

## D.1 Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Developer (rework) | Yes: C.5 items 1 to 8 in order, three commits with the asked messages (`c5cbd89`, `82ed1af`, `e23713d`) | 8 of 8 (dev notes 13.6) | Cause of BUG-12 confirmed from the CI artifact (one-code-a-minute rule, not the hourly one: the round 1 guess corrected with evidence); fix in one place; CI run id and all three jobs reported (13.1), as the new risk rule asks; registry and ARCHITECTURE.md lines updated; side finding (audit-order flake) reported, not hidden and not fixed out of scope | `explore.spec.ts`, `ErrorHandlingIT`, `StarterStatus.test.tsx` (web, mobile), `createI18n.test.ts` changed only because item 8 changed the expected texts |
| Tester (re-check) | Yes: CI, BUG-12, BUG-13, AC-13.3, as the handoff asked | 4 of 4 checks with evidence | Own new databases `hsp_e2e_retest_1`, `_2`, dropped; `hsp` untouched; limits of the check written down (only the home screen in hi/mr viewed) | CI run looked at and reported |

## D.2 Traceability (whole feature)
Table C.2 stands, with these two rows now changed:

| Request point | US | AC | Task | Code / endpoint | Test case | Result |
|---|---|---|---|---|---|---|
| CI browser tests | US-13 | AC-13.1 | T-11, BUG-12 | `ci.yml` `e2e` job; `clearLoginLimits` | CI runs 49909992698 (`28750e4`) and 49966931792 (`454b3fa`): `e2e` success; Playwright 72/72 twice locally (developer and tester) | **PASS** |
| Drafts approved and loaded | US-13 | AC-13.3 | T-34 | `packages/shared/i18n/locales/hi.json`, `mr.json`; `backend/src/main/resources/messages_hi.properties`, `messages_mr.properties` | `translations.test.ts`, `I18nTranslationsTest`, `loaded-texts.spec.ts`, tester key scan 633/633 and 142/142 | **PASS** (approved by the product owner 2026-12-17; native wording review B-024) |

All other rows of C.2 are PASS. Every request point → US → AC → task → code → test → PASS.

## D.3 Evidence I checked myself
- **Branch and tree:** `feature/F-003-society-structure`, clean, head `454b3fa` = `origin/feature/F-003-society-structure`.
- **Main branch:** after `git fetch origin`, `origin/housing_society_1` is an ancestor of the head (`git merge-base --is-ancestor`): it has not moved, no merge and no re-test needed (CLAUDE.md rule 7).
- **CI:** `gh run view 49909992698`: `backend` 3m26s, `frontend` 2m14s, `e2e` 7m9s, all success, commit `28750e4`. The tester's docs-only commits: `9e1b3cf` run 49966916072 **cancelled** (superseded by the next push, normal), `454b3fa` run 49966931792 **success**. So CI is green on the exact head that goes into the pull request. `git diff --stat 28750e4 454b3fa`: only `PROJECT_PLAN.md`, `04-test-report.md`, `HANDOFF.md`.
- **Diffs read:** `c5cbd89` touches only `web/e2e/db.ts`, `web/e2e/support.ts`; `82ed1af` only `backend/src/test/`. `git diff --stat a38dfbf 28750e4`: product files changed only for item 8 (locales, `messages_hi/mr.properties`), drafts deleted.
- **Screenshot:** `screenshots/T-34-home-mr-1280.png` viewed: menu, greeting "नमस्कार, Asha Patil", roles all in Devanagari, no raw key, nothing cut off; data stays Latin.

### D.3a Manager test run
- `./mvnw.cmd -B verify -Dtest=MutableClockTest,I18nTranslationsTest -Dit.test=FlatExportIT,SecurityStructureIT,ErrorHandlingIT -Duser.timezone=Asia/Kolkata` on `454b3fa` (Testcontainers, never `hsp`), 2026-12-17 about 19:00 IST: **BUILD SUCCESS**, `MutableClockTest` 2/2, `I18nTranslationsTest` 4/4, `FlatExportIT` 6/6 (failsafe report `user.timezone=Asia/Kolkata`), `SecurityStructureIT` 11/11, `ErrorHandlingIT` 15/15. Not in the 00:00 to 05:30 IST window; `MutableClockTest` covers that window with a fixed instant.
- `npx vitest run i18n` in `packages/shared`: 3 files, **16/16**.
- Full suites not repeated (ADR-011: the full suite runs at phase end). CI ran the backend, frontend and e2e suites green on the head.

## D.4 Open items and decisions
| ID | Type | Severity | Decision |
|---|---|---|---|
| `F-003/BUG-12` | bug | Major | **Closed**, fixed `c5cbd89`, confirmed by the tester and CI |
| `F-003/BUG-13` | bug | Minor | **Closed**, fixed `82ed1af`, confirmed by the tester and the Manager run |
| `SecurityStructureIT` audit-order flake (dev notes 13.3) | test flake | Minor | **Backlog B-023: Phase 0, before the phase-end full suite** (first developer task of F-024). Passed 11/11 in my run and in CI |
| "लोग" and other wording by a native reader | text | Low | **Backlog B-024: Phase 1**, with the web screenshot checks. The product owner approved the texts as they are |
| Docker Hub 401 / 429 on CI image pulls (dev notes 13.1) | CI | Low | **Backlog B-025: Phase 1, with B-015**; needs a Docker Hub token from the product owner |
| B-018 (`F-003/BUG-5`) | bug | Minor | **Closed**: fixed in T-C0 (`b57e4e7`) |
| B-002 (Hindi and Marathi texts) | backlog | — | **Closed**: loaded and checked; Phase 0 item met |
| SEC-3, SEC-5, SEC-6, B-022 | backlog | Medium / Low | Unchanged: B-017, B-020, B-021, B-022 with their planned phases |
| Q17 | product owner | — | **Still open**: who runs the timed 30-minute setup from `README.md` on a computer that never had HSP, and which computer. Needed for the Phase 0 sign-off, not for F-003 |
| DC-1 to DC-7, F-002 AC-8.9 | phase-end checks | — | Not passed and not claimed. Phone checks Phase 1; AC-8.9 Phase 0 |

## D.5 Fix list
None.

## D.6 Plan update
F-003 → **Done** (2026-12-17). Backlog: B-002 and B-018 closed; B-023, B-024, B-025 added. Risk "CI not looked at" resolved (the rule stays). Status log line added. Phase 0 stays open: F-024, AC-1.6 and AC-8.9 (Q17), B-023, then the phase-end full suite and the phase sign-off.

## D.7 Pull request
- https://github.com/surajmane24/housing_society_project/pull/16, `F-003: Society structure & residents`, `housing_society_1` ← `feature/F-003-society-structure`. Body: summary, traceability, test and security verdicts, open items, links to `01` to `06`. **Not merged by the Manager.** Plain merge, not squash, keeps the per-stage commits (the choice is the product owner's).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (review and merge pull request #16), then `business-analyst` for F-024 Row-level security |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` (created by the BA) |
| **Branch** | `feature/F-024-row-level-security` (base `housing_society_1`, created after the merge of #16) |
| **Ready to start?** | ✅ Yes for you: pull request #16 is open, CI green on its head. ❌ Not yet for the BA: F-024 depends on F-003, so it starts after #16 is merged into `housing_society_1` |
| **Command** | Merge https://github.com/surajmane24/housing_society_project/pull/16, then `/feature F-024` |
| **Waiting on you** | (1) Review and merge #16. (2) **Q17**: who runs the timed 30-minute setup from `README.md` (you or a helper) and on which computer that never had HSP on it; needed for the Phase 0 sign-off. (3) Optional: name a native Hindi/Marathi reader (B-024) |

After that, run: `/feature F-024` (→ business-analyst)

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (Phase 0 row F-024, backlog B-023, phase-end checks) → `docs/decisions/ADR-007*` section 5 → `docs/features/F-002-authentication-roles/05-security-report.md` (R3.5) → `docs/architecture/ARCHITECTURE.md` → the latest note in `docs/features/F-003-society-structure/HANDOFF.md` (manager, 2026-12-17).
> 2. `git fetch origin`, then create the branch from the latest main: `git switch -c feature/F-024-row-level-security origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: pull request #16 (F-003) is merged into `origin/housing_society_1` and F-003 is Done in the plan. If not, stop and report BLOCKED.
> 4. Your task: write the requirements for F-024 (separate database user for the app, one policy per society table, `knownGap_` tests of `NativeSqlTenancyIT` turned round, and the two design questions of the plan row: protection of `Person` and `Society`, and preventing a change of `hsp.society_id` inside a transaction) → deliver `01-requirements.md`, committed and pushed on the feature branch.
> 5. Focus on: technical item without screens; include B-023 (the `SecurityStructureIT` audit-order flake) as the first developer task, since it must be fixed before the Phase 0 phase-end full suite. Watch out: do not pull in Phase 1 items (B-017, B-020 are Phase 1); Q17 is a Phase 0 sign-off item for the product owner, not F-024 scope.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
