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
