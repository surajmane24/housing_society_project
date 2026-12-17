# Handoff log — F-003 Society structure & residents

---
## 2026-12-12 — business-analyst → product owner (blocking questions), then architect
**Feature:** F-003 Society structure & residents  **Stage result:** DONE WITH ISSUES (7 open questions block the design; git steps not run by this agent, see below)
**Plan status set to:** Requirements done
**Branch:** `feature/F-003-society-structure`  **Last commit:** `fa2c648` (committed and pushed by the main session; the business-analyst run had no shell)  **Pushed:** yes

### What I did
- Checked the start conditions: F-002 is Done in `PROJECT_PLAN.md`; local `origin/housing_society_1` is at `9f81118` (merge of pull request #9). The `git merge-base --is-ancestor` check was run by the main session (facts in the start prompt); I could not run git myself.
- Wrote `docs/features/F-003-society-structure/01-requirements.md`: 13 user stories, 91 ACs, 1 new deferred device check (DC-7), 18 business rules, permission table additions (section 4a), data, screens S-10 to S-18, 20 edge cases, 18 open questions with defaults.
- US-1 is the F-002 carry-over B-012 (BUG-8, SEC-26, BUG-4, SEC-30, SEC-28 application part, SEC-27, BUG-6, BUG-7, O-B7, O-S1) as the **first developer task**. US-13 holds B-009 (Playwright in CI), B-002 (Hindi and Marathi drafts, confirmed default), B-008 and the per-feature quality ACs.
- US-10 covers the migration of the F-002 free flat labels to real flats; nobody loses access by the upgrade.
- Updated `docs/PROJECT_PLAN.md`: F-003 row to "Requirements done"; one risk row (size and blocking questions).

### Self-verification
- Input items covered: 19 / 19 request points (`01-requirements.md` section 12, self-check in section 14).
- ⚠️ No technical design was written, except names of tests and methods that B-012 already gives.
- ⚠️ Not committed and not pushed by me (no shell). DC-1 to DC-6 and F-002 AC-8.9 are not passed and are not touched.

### Instructions for the product owner, then the architect
1. **Product owner:** answer Q1, Q2, Q3, Q4, Q5, Q7 and Q9 in `01-requirements.md` section 10, or say "defaults OK". The others (Q6, Q8, Q10 to Q18) have defaults that apply if you say nothing; Q17 (who runs F-002 AC-8.9, on which PC) has no default and only affects the Phase 0 sign-off.
2. **Architect, read:** `CLAUDE.md` → `docs/features/F-003-society-structure/01-requirements.md` (sections 3, 4, 4a, 5, 10 with the answers, 13) → `docs/PROJECT_PLAN.md` (B-012, B-002, B-008, B-009, "Carried into F-003 and F-010") → F-002 `02-design.md` section 0 → F-002 `06-manager-review.md` round 3 section 4 → `docs/FEATURE_REGISTRY.md` → ADR-007 (with "Limits") and ADR-008 → `docs/architecture/ARCHITECTURE.md`.
3. **Architect, do:**
   - Design US-1 (B-012) as the first task(s), in the order of B-012; add the dated note on F-002 `02-design.md` section 0 for SEC-26 (AC-1.2); decide the Devanagari joiner exception of O-S1 (AC-1.10).
   - Design wings, flats, links (households, primary person, history), the society profile fields, BR-8 (resident roles follow links) and BR-11 (access ends on the last move-out), the upgrade of `society_member.flat_label` (US-10), the import and export (BR-13 to BR-15, one generic spreadsheet component also for F-012), B-009 in CI.
   - Update `docs/architecture/ARCHITECTURE.md` (people module, `SocietyService.lock`, list kits; then the F-003 parts).
   - Give the estimate per slice of section 13, so the Manager can decide the split.
4. **Reuse:** `ListPage`/`DataTable`/`FilterBar` and `ListScreen` with `useListState`, `PageQuery`/`PageResponse`, people module and invite rules, `AuditLog`, `RolePermissions`/`MENU`, `requireVersion`/`forceIncrementVersion`, `SocietyService.lock`/`AdvisoryLock`, `buildInviteText`, the Playwright set-up in `web/e2e`.
5. **Watch out for:**
   - `Society` and `Person` are platform-level (ADR-007): profile fields on `Society` stay inside its own repository; new tables are society tables and must fit F-024 (row-level security, right after F-003). No new direct SQL outside the ADR-007 list.
   - BR-8 changes how resident roles are set in F-002 (invite form, person edit, `needsFlatLabel`); people not yet linked keep their F-002 roles (AC-10.4).
   - BR-11 deactivates people automatically on their last move-out; F-002 BR-11 (last active admin) must still hold.
   - The number search on flat screens must follow the SEC-26 rule (E-17).
   - Import is all or nothing with up to 7,000 rows; one import per society at a time; formulas never run (BR-15) but `+91…` numbers are accepted.
   - Never use the database `hsp` for tests.

### Open questions / blockers
- Q1, Q2, Q3, Q4, Q5, Q7, Q9 → for the product owner; **they block the design.**
- Q6, Q8, Q10 to Q16, Q18 → for the product owner; defaults apply if not answered. Q16 (B-002) recorded as confirmed default.
- Q17 (F-002 Q12, AC-8.9 clean machine) → for the product owner; no default; blocks only the Phase 0 sign-off.
- Git: branch `feature/F-003-society-structure` not yet created, files not committed or pushed → for the main session (this agent had no shell).
- DC-7 (new deferred device check) → Manager adds it to B-007.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**: answer Q1, Q2, Q3, Q4, Q5, Q7, Q9 (or "defaults OK"). After that, run: `/next-step F-003` (→ `architect`) |
| **Feature** | F-003 Society structure & residents, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for you: `01-requirements.md` exists, status Requirements done (after the main session commits and pushes it on the feature branch). ❌ Not yet for the architect: waiting on your answers to Q1, Q2, Q3, Q4, Q5, Q7, Q9 and on the commit of `01-requirements.md` |
| **Command** | `/next-step F-003` (after your answers) |
| **Waiting on you** | Q1, Q2, Q3, Q4, Q5, Q7, Q9 (block the design; "defaults OK" is enough). Q6, Q8, Q10 to Q16, Q18: defaults OK to use. Q17: no default, needed only for the Phase 0 sign-off |

**Copy-paste prompt (for the architect, after the answers):**
> Use the **architect** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-003-society-structure/01-requirements.md` (sections 3, 4, 4a, 5, 10 with the product owner's answers, 13) → `docs/PROJECT_PLAN.md` (F-003 row, B-012, B-002, B-008, B-009, "Carried into F-003 and F-010") → `docs/features/F-002-authentication-roles/02-design.md` section 0 → `docs/features/F-002-authentication-roles/06-manager-review.md` round 3 section 4 → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-007-data-access-guards.md` and `ADR-008-phase-delivery-and-blocking-rule.md` → `docs/architecture/ARCHITECTURE.md` → the latest note in `docs/features/F-003-society-structure/HANDOFF.md` (business-analyst → product owner, then architect, 2026-12-12).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` is committed on the branch, the F-003 status is "Requirements done", and Q1, Q2, Q3, Q4, Q5, Q7, Q9 have an answer (or "defaults OK") in section 10. If any is false, stop and report BLOCKED.
> 4. Your task: design F-003 → deliver `docs/features/F-003-society-structure/02-design.md` with tasks and estimates per slice, the dated SEC-26 note on F-002 `02-design.md` section 0, and the `ARCHITECTURE.md` update, committed and pushed on the feature branch.
> 5. Focus on: US-1 (B-012) as the first tasks, in B-012 order; US-2 to US-13; BR-8 (roles follow links), BR-11 (access ends on last move-out), US-10 (upgrade of the F-002 flat labels), BR-13 to BR-15 (import all or nothing, formula rules, one generic spreadsheet component), B-009 in CI. Reuse: `ListPage`/`ListScreen`, `useListState`, `PageQuery`, people module, `AuditLog`, `RolePermissions`, `SocietyService.lock`. Watch out: `Society`/`Person` are platform-level (ADR-007); new tables must fit F-024; the SEC-26 search rule also on flat screens; do not mark DC-1 to DC-6 or F-002 AC-8.9 as passed; never use the database `hsp`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-12 18:32 — architect → developer
**Feature:** F-003 Society structure & residents  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-003-society-structure`  **Last commit:** `ed96a98` F-003: design — 02-design.md, ADR-009, ADR-010, ADR-007 amended, ARCHITECTURE.md, SEC-26 note  **Pushed:** yes

### What I did
- Wrote `docs/features/F-003-society-structure/02-design.md`: reuse plan, generic pieces, API (sections 3.1 to 3.10, F-002 changes marked ⚠), data model V9 to V11 with composite society keys (F-024 ready), backend, web and mobile, security (permission table, scoping, 4 new guard rails with bad and good examples), CI job for B-009, **35 tasks, 35.85 developer days**: slice 0 4.6, A 7.75, B 14.75, C 6.0, end 2.75; cut options in 9.2.
- New ADRs: ADR-009 (resident roles follow flat links, one writer, port for flat labels), ADR-010 (spreadsheets: Apache POI ≥ 5.4.0, no formulas, quote prefix, stateless preview, all or nothing). ADR-007 amended (G-F3-1 to G-F3-4; no new allowed entry, no direct SQL, no new query function).
- Dated SEC-26 / BUG-4 note on F-002 `02-design.md` section 0 (old row struck through, new rule below the table).
- `docs/architecture/ARCHITECTURE.md`: modules table (people module, society row lock, flat module), list kits, constraint mapping, text rules, number search, spreadsheets, i18n drafts, CI `e2e` job.
- `docs/PROJECT_PLAN.md`: F-003 → Design done; Phase-end checks: phone checks moved from Phase 0 to Phase 1 (product owner "defaults OK" to Q18); two risk rows (estimate, decisions D-1/D-2); the Q18 risk row resolved.

### Self-verification
- Input items covered: 91 / 91 ACs mapped to tasks and endpoints, screens or rules (`02-design.md` section 12); all 18 BRs and 20 edge cases mapped below the table; self-check in section 13.
- ⚠ Not verified by running code: POI limits against a crafted zip bomb (T-29 proves it) and the Chrome channel on the CI runner (T-11 proves it).
- DC-1 to DC-6, DC-7 and F-002 AC-8.9 are not passed and not touched.

### Instructions for the developer
1. **Read:** `CLAUDE.md` → `docs/features/F-003-society-structure/02-design.md` (sections 0, 3, 4, 5, 7.3, 9 with the traps) → `01-requirements.md` (sections 3, 4, 4a, 5) → ADR-009, ADR-010, ADR-007 (last section) → F-002 `02-design.md` section 0 note → `docs/FEATURE_REGISTRY.md`.
2. **Do:** T-1 to T-35 in order, one commit per task (`F-003: dev — T-n <what>`), push after each. **Slice 0 first, in the B-012 order:** T-1 BUG-8, T-2 SEC-26, T-3 BUG-4, T-4 SEC-30, T-5 SEC-28, T-6 SEC-27, T-7 BUG-6/BUG-7 (+ `ListPage.loadFailedText`), T-8 O-B7, T-9 O-S1, T-10 B-008, T-11 B-009. Then slice A (T-12 to T-18), stop and hand over if the Manager splits the stages there (design 9.2).
3. **Reuse:** `SocietyService.lock`, `AdvisoryLock` (+`tryLock`), `PageQuery`/`PageResponse` (+ several paths per sort name), `ListPage`/`DataTable`/`FilterBar`, `ListScreen`, `useListState`, `requireVersion`/`forceIncrementVersion`, `AuditLog`, `RolePermissions`/`MENU`, `buildInviteText`, `MobileNumber`, the people invite rules (through the new `ResidentAccessService`), the `web/e2e` set-up and `shot()`.
4. **Watch out for:** design 9.3 (15 traps). The most important: role sync in the same transaction after `flush` and only through `LinkCommandService`; society lock first; `Person` never in `com.hsp.flat`; composite FKs need `UNIQUE (id, society_id)` first; Excel numbers as plain strings; multipart limit 5 MB; IST dates from the `Clock`; tests independent of order and of random numbers (BUG-8); never the database `hsp`; F-002 API changes of section 3.9 change web and mobile in the same task.

### Open questions / blockers
- D-1 and D-2 (design section 11) → for the Manager to confirm; the design uses them, they are reversible.
- Slices and stage order (design 9.2) → Manager. The developer starts with slice 0 either way.
- Q17 (who runs F-002 AC-8.9, on which PC) → product owner; only the Phase 0 sign-off.
- DC-7 → Manager adds it to B-007 (business analyst's request; not done by me).
- B-002 approval of the Hindi and Marathi drafts → product owner, after T-34.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 Society structure & residents, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` committed and pushed, status Design done |
| **Command** | `/next-step F-003` |
| **Waiting on you** | none to start. Later: Q17 (Phase 0 sign-off), approval of the Hindi and Marathi drafts (after T-34). The Manager may confirm D-1, D-2 and the slice split (design 9.2) at any time |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-003-society-structure/02-design.md` (sections 0, 3, 4, 5, 7.3, 9 with the traps in 9.3) → `01-requirements.md` (sections 3, 4, 4a, 5) → `docs/decisions/ADR-009-resident-roles-follow-flat-links.md`, `ADR-010-spreadsheet-import-export.md`, `ADR-007-data-access-guards.md` (section "Amended 2026-12-12 (F-003 design)") → F-002 `02-design.md` section 0 (note of 2026-12-12) → `docs/FEATURE_REGISTRY.md` → the latest note in `docs/features/F-003-society-structure/HANDOFF.md` (architect → developer, 2026-12-12 18:32).
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists and the F-003 status in `docs/PROJECT_PLAN.md` is "Design done"; the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: build F-003 by the task list of design section 9.1, starting with slice 0 in the B-012 order (T-1 BUG-8, T-2 SEC-26, T-3 BUG-4, T-4 SEC-30, T-5 SEC-28, T-6 SEC-27, T-7 BUG-6/BUG-7, T-8 O-B7, T-9 O-S1, T-10 B-008, T-11 B-009), then slice A (T-12 to T-18) and onwards as the Manager's slice decision allows → deliver code, tests and `docs/features/F-003-society-structure/03-dev-notes.md`, one commit per task (`F-003: dev — T-n <what>`), pushed, CI green.
> 5. Focus on: every AC of the tasks you build (design section 12); the ⚠ F-002 changes (design 3.9, 4.1, 4.3) with web and mobile changed in the same task; the four guard rails G-F3-1 to G-F3-4 each with a bad and a good example. Reuse: `SocietyService.lock`, `AdvisoryLock`, `PageQuery`, `ListPage`/`ListScreen`, `useListState`, `AuditLog`, `RolePermissions`, people invite rules, `buildInviteText`, `web/e2e`. Watch out: role sync only through `LinkCommandService` after `flush`; society lock first; `Person` never in `com.hsp.flat`; tests independent of order and random data; never the database `hsp`; DC-1 to DC-7 and F-002 AC-8.9 are not passed. Add every reusable piece to `docs/FEATURE_REGISTRY.md`.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.


---
## Developer to tester, 2026-12-12 (slices 0 and A of F-003)

**What is done.** T-1 to T-18 (slice 0 carry-over B-012 with O-S1, B-008, B-009; slice A: society profile, wings, flats, web and mobile). One commit per task except T-7 and T-8 (one commit). Last commit `28be06e`, pushed; CI run `49005625869` green (backend, frontend, e2e with 52 browser tests, e2e job 6 min 18 s). Details, files, deviations and the AC table: `03-dev-notes.md`.

**What is not done (by design of this round).** Slice B (T-19 to T-28: households, links, tenancies, family, my flat, upgrade of F-002 people), slice C (T-29 to T-33: import and export), End (T-34 texts, T-35 phase checks). There is no recorded Manager slice decision, so the developer stopped after slice A. D-1, D-2 and the slice split (design 9.2) are still open for the Manager.

**How to run it.** See `03-dev-notes.md` section 4. `./mvnw.cmd -B verify` (272 unit, 316 integration, 1 skipped = BUG-5, B-013); `pnpm test`, `pnpm lint`, `pnpm format:check`, `pnpm typecheck`; browser tests need the backend, `next start` and your own database (`E2E_DATABASE=<name> pnpm exec playwright test`). Do not use the database `hsp`. My database `hsp_f003_dev` is dropped; `hsp_f002_dev` and `hsp_f002_web` are untouched. Test data: the first admin of your database; `web/e2e/seed-qa-roles.sql` for Treasurer, Committee and others. Screenshots are in `screenshots/` (S-10 to S-13, S-5 long name; 1280 and 390 px).

**What to check first (tester).** (1) The B-012 items again with the F-002 tester's and security tester's own tests: BUG-4 test is enabled; the three `knownGap_` tests of SEC-26, SEC-27, SEC-30 are turned round (now named for the fix). BUG-5 is still `@Disabled`. (2) Search by number with and without `PEOPLE_VIEW_MOBILE` (all forms of AC-1.2, AC-1.3). (3) Names with control, format and separator characters on invite, edit, profile and welcome (400 with a field error, never 409 or 500). (4) Society profile: every field rule, PAN and GSTIN hidden from a Committee member, stale version, a future registration date, PIN with a leading 0, a phone with area code. (5) Wings and flats: the rules of AC-3.1, AC-4.1 to 4.3, E-19 (`A 302`), unique ignoring case, two admins at once, society B for every path with an id, the list with filters and sorting, the delete rules. (6) People list on a phone width with a 100 character name.

**What I am least sure about.** (a) `FlatUsage` returns "vacant" and "no history" until slice B: the wing list `occupiedFlatCount` is always 0 and a flat can always be deleted; tests must not expect the final behaviour. (b) The area is stored as `numeric(7,2)` and serialised as text with 2 decimals (`850.50`); an input such as `850.5` is shown as `850.50`. (c) `explore.spec.ts` AC-8.6 waits for `networkidle` on three pages and is sensitive to a busy machine. (d) The mobile screens have jest tests only, no phone check (DC-7 not passed). (e) The wing sort and the flat label sort use the database collation for the wing code; mixed case codes sort ignoring case for wings (`lower`), but the flat list sorts `wing.code` as stored.

**Deviations from the design** (also in the dev notes): T-7 and T-8 in one commit; G-F3-1 bad example in `society.badexamples`; `varchar` instead of `char` in V9; no `forceIncrementVersion` on `PUT /society`; `CallerCheck` and `FlatUsage` are new; no `occupancy` filter and no owner or tenant names on `GET /flats` until T-23; wing form inline.

**Not passed, still open (not touched):** DC-1 to DC-7, F-002 AC-8.9, the phone parts of F-001 AC-7.3 and AC-7.5, the iPhone check.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-003 Society structure & residents, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes for slices 0 and A: `03-dev-notes.md` exists, code pushed (`28be06e` and the handoff commit), CI green. Slices B, C and End are not built |
| **Command** | `/next-step F-003` |
| **Waiting on you** | The Manager (or the product owner) should record the slice decision (design 9.2: one test and security round after slices 0 + A, then B, then C) and confirm D-1 and D-2, so that the developer can continue with slice B (T-19 onwards) after this round. Still open for the Phase 0 sign-off: Q17, the Hindi and Marathi approval (after T-34) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`), **slices 0 and A only** (T-1 to T-18).
> 1. Read first: `CLAUDE.md` → `docs/features/F-003-society-structure/01-requirements.md` (sections 3, 4, 5) → `02-design.md` (3.1 to 3.3, 7.1, 9.1 tasks T-1 to T-18, 12) → `03-dev-notes.md` → the latest note in `HANDOFF.md` → `docs/features/F-002-authentication-roles/04-test-report.md` and `05-security-report.md` (the B-012 items).
> 2. Work on branch `feature/F-003-society-structure`. Use your own new database; never `hsp`; leave `hsp_f002_dev` and `hsp_f002_web`. Stop only processes you started.
> 3. Test every AC of slices 0 and A, the B-012 items (BUG-4, BUG-6, BUG-7, BUG-8, SEC-26, SEC-27, SEC-28, SEC-30, O-S1, O-B7), the permission matrix and society B isolation, web at 1280 and 390 px (screenshots into the F-003 folder), mobile by automated tests only. Do not claim a phone check.
> 4. Write `04-test-report.md` for slices 0 and A, say what remains for slices B, C and End, and end with the handoff block (next: security tester).


---
## Tester to security tester, 2026-12-13 (slices 0 and A of F-003)

**Verdict: PASS WITH MINOR ISSUES.** `04-test-report.md`. No Critical or Major; 4 Minor: BUG-1 short values (flat `C-501`, wing code) break mid-word on phones (`DataTable` `overflow-wrap:anywhere`), BUG-2 society name `"  A  "` stored as `A`, BUG-3 web lists hide occupancy, floor, use on phones, BUG-4 every full e2e run rewrites the signed-off F-002 screenshots (`web/e2e/support.ts` default folder; use `E2E_SCREENSHOT_DIR`). All B-012 items verified (BUG-8 60/60, SEC-26/27/30 tests assert the fix, SEC-28 live race clean log, O-S1 on all name fields, B-009 proven by both CI logs). AC-3.5, 4.4, 4.6 are ⚠ for slice B only. Tests added: `StructureTesterIT` (13), `structure-tester.spec.ts` (4, 22 screenshots). Backend 272+329 tests twice, front-end and Playwright 52 then 56, all green. No phone check. Slices B, C and End untested (not built).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Ready to start?** | ✅ Yes (slices 0 and A) |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Slice decision and D-1, D-2 (Manager); BUG-1 to BUG-4 for the developer |

Prompt: see the end of `04-test-report.md`.

---
## 2026-12-13 01:10 — security-tester → manager
**Feature:** F-003 Society structure & residents (slices 0 and A, T-1 to T-18)  **Stage result:** DONE WITH ISSUES (2 Low, nothing blocks)
**Plan status set to:** Security done for slices 0 and A (test: PASS WITH MINOR ISSUES, 4 Minor; security: PASS WITH RISKS, 0 Critical or High, 2 Low); B, C and End not built
**Branch:** `feature/F-003-society-structure`  **Last commit:** `f5b1c21 F-003: security — slices 0 and A: 05-security-report …` (this note follows in the next commit)  **Pushed:** yes; CI run 49014229682 on `f5b1c21`: green on attempt 2 (attempt 1: one timing failure in `structure.spec.ts`, O-F3-6; backend with my tests green on both)

### What I did
- `05-security-report.md`: **PASS WITH RISKS**. 0 Critical, 0 High, 0 Medium, 2 Low. Numbering per feature: `F-003/SEC-n`.
- **F-003/SEC-1 (Low):** `SocietyProfileUpdate.email` and `UpdateMeRequest.email` have no `@SafeText`: right-to-left override, zero-width, isolate, soft hyphen and NEL (a control character) are stored and shown to every member. Fix: `@SafeText` on both, plus the TS twin.
- **F-003/SEC-2 (Low):** SEC-28's `SqlExceptionHelper: OFF` names a logger Hibernate 7 no longer uses; the database text of every duplicate is logged under `org.hibernate.orm.jdbc.error` (60 lines in my live race run). No value leaks today only because of `logServerErrorDetail=false`. Fix: `logging.level.org.hibernate.orm.jdbc.error: "OFF"`.
- B-012 closed: SEC-26, SEC-27, SEC-30, O-S1 (names), SEC-28 for the application (residual SEC-2). Society isolation, PAN/GSTIN by role (also not in audit, logs, errors, OpenAPI), G-F3-1, V9/V10 and F-024 fit, dependency audit (pnpm all levels, osv-scanner in CI): all clean.
- Test `backend/src/test/java/com/hsp/flat/SecurityStructureIT.java` (9 tests: 2 `knownGap_` for SEC-1 and SEC-2, 7 that protect what holds). Live probes on my database `hsp_f003_sec` (created, dropped; server stopped). No browser run, no screenshot changed; `hsp`, `hsp_f002_dev`, `hsp_f002_web` untouched. No product code changed.

### Self-verification
- Input items covered: 11 / 11 (report section 7). ⚠ SEC-26 on the flat search: nothing to find in slice A; to repeat in slice B (O-F3-4). Flat delete with history: slice B.

### Instructions for manager
1. Read: `05-security-report.md` (verdict, section 2 "When", observations O-F3-1 to O-F3-5) → `04-test-report.md` → design 9.2.
2. Do: record the slice decision and D-1, D-2; place `F-003/SEC-1`, `F-003/SEC-2` (my recommendation: first slice B task, with BUG-1 to BUG-4), O-F3-1 (slice C export: neutralise a leading `=`, `+`, `-`, `@` in every text column), O-F3-2 (`retention-days: 7` on the e2e artifacts, backlog), O-F3-3 and O-F3-4 (slice B).
3. Watch out for: F-003 is not Done; DC-1 to DC-7 and F-002 AC-8.9 not passed. When SEC-1 and SEC-2 are fixed, the two `knownGap_` tests of `SecurityStructureIT` turn red: turn them round in the same commit.

### Open questions / blockers
- Slice decision (design 9.2), D-1, D-2 → for the manager and the product owner.
- O-F3-6: the developer's `web/e2e/structure.spec.ts:28` is timing-dependent (`society-name` test id is in the header and the profile); it failed once in CI on `f5b1c21` → developer, with BUG-1 to BUG-4.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-003 Society structure & residents, slices 0 and A, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` (PASS WITH MINOR ISSUES) and `05-security-report.md` (PASS WITH RISKS, 0 Critical or High) exist, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | The slice decision (design 9.2) and D-1, D-2, so that the developer can start slice B; whether `F-003/SEC-1`, `F-003/SEC-2` and BUG-1 to BUG-4 go into the first slice B task (my recommendation) |

**Copy-paste prompt:** see the end of `05-security-report.md`.

---
## 2026-12-13 01:05 — manager → developer
**Feature:** F-003 Society structure & residents (slices 0 and A reviewed)  **Stage result:** DONE (APPROVED)
**Plan status set to:** Security done for slices 0 and A, approved by the Manager (…); slice B in Dev next; B, C and End not built
**Branch:** `feature/F-003-society-structure`  **Last commit:** see the next commit `F-003: manager — slices 0 and A: 06-manager-review (APPROVED), slice decision, D-1, D-2, plan`  **Pushed:** yes

### What I did
- `06-manager-review.md` round 1: slices 0 and A **APPROVED**. 18 of 18 tasks; tester 4 Minor, security 2 Low; nothing blocks under ADR-008.
- Re-ran 63 unit and 66 integration tests of slices 0 and A myself: all green (`BUILD SUCCESS`); CI 49015732178 on `a49eeb2` green. Confirmed SEC-1, SEC-2, BUG-1, BUG-4, O-F3-3, O-F3-6 in the code.
- **Slice decision, D-1 yes, D-2 yes** (review section 6): Manager decisions on the defaults; the product owner has not explicitly confirmed them and can override before T-B0 / T-19.
- Placed every open item (review section 4): T-B0 (SEC-1, SEC-2, BUG-1 to BUG-4, O-F3-6), T-19 (O-F3-3), T-23 (O-F3-4), slice C (O-F3-1), B-015 (O-F3-2), B-006 note (O-F3-5), B-016 (Q-M1).
- `PROJECT_PLAN.md`: F-003 row, B-006, B-007 (DC-7), B-008 and B-009 closed, B-012 closed except SEC-2, B-015, B-016, two risk rows decided, one new risk row, status log.

### Self-verification
- Input items covered: 12 / 12 (verdict, SEC-1, SEC-2, BUG-1 to BUG-4, O-F3-1 to O-F3-6, slice decision, D-1, D-2) → review sections 4 and 6.
- Not done on purpose: F-003 not Done; no full-suite re-run by me (CI covers it).

### Instructions for developer
1. Read: `06-manager-review.md` (4, 6) → `05-security-report.md` (2, O-F3-3, O-F3-4, O-F3-6) → `04-test-report.md` (BUG-1 to BUG-4) → `02-design.md` (9.1 T-19 to T-28, 9.3) → ADR-009.
2. Do: T-B0 first, then T-19 to T-28, one commit per task, push after each.
3. Reuse: `MobileSearch`, `CallerCheck`, `ConstraintErrors`, `ListPage`/`ListScreen`, `DetailsList`, `AuditLog`.
4. Watch out for: turning the two `knownGap_` tests round in the same commit as the SEC-1 and SEC-2 fixes; never `hsp`; F-002 screenshots until BUG-4 is fixed.

### Open questions / blockers
- Slice decision, D-1, D-2: Manager defaults, product owner may override (not blocking).
- Q-M1 (B-016) Devanagari wing codes → product owner, default no (not blocking).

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

---

## Handoff: developer → tester (2026-12-13), F-003 slice B

**Done:** T-B0 and T-19 to T-28, committed per task and pushed on `feature/F-003-society-structure`. Details, files, results, deviations and the AC table: `03-dev-notes.md` section 10. Registry updated. Slices C and End are **not** built. F-003 is **not Done**. DC-1 to DC-7 and F-002 AC-8.9 stay **not passed**; no phone was used.

**Results:** `./mvnw.cmd -B verify` BUILD SUCCESS (284 unit, 369 integration, 1 skipped); shared 352, web 133, mobile 123 passed; lint, format and typecheck clean; `expo export` ok; Playwright 57 tests (see notes 10.5 and 10.7 for the three older specs I had to adapt).

**Instructions for tester**
1. Read `03-dev-notes.md` section 10, then `02-design.md` 3.4 to 3.6, 3.9, 4.3, 5.2 to 5.4, 7 and ADR-009.
2. Test slice B: T-B0 items (SEC-1, SEC-2, BUG-1 to BUG-4, O-F3-6) and T-19 to T-28 against AC-3.5, 4.4, 4.6, 4.7, 5.x to 10.x, 13.2, 13.3, 13.5 to 13.8, plus D-1 and D-2. Write `04-test-report.md` (a slice B part).
3. Run: backend `./mvnw.cmd -B verify`; front end as in 10.4; browser tests against a NEW database (never `hsp`), with `E2E_SCREENSHOT_DIR` only if you want evidence in the feature folder.
4. Test data: admin `9000000101`, resident Ravi Kulkarni `9000000102` (old flat text B-101), QA Person 201 to 206 (C-201 to C-206); codes in Mailpit.
5. Least sure about: US-10 matching with unusual labels; the access-loss list on transfer, move-out, end and removal; `PersonPicker` with a deactivated person; two admins changing one flat at once; mobile screens (jest only); the permission matrix rows for the new endpoints (AC-13.2 is ⚠️ in my table).

### Open questions / blockers
- None blocking. Hindi and Marathi texts for the new keys wait for B-002. Phone checks stay with B-007.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-003 Society structure & residents, slice B (T-B0 included), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: slice B is built, pushed and documented (`03-dev-notes.md` section 10) |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing blocking |

**Copy-paste prompt:**
> Use the **tester** agent for **F-003 Society structure & residents**, **slice B** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `03-dev-notes.md` section 10, `02-design.md` (3.4 to 3.6, 3.9, 4.3, 5.2 to 5.4, 7), ADR-009 and the latest `HANDOFF.md` note. Work on branch `feature/F-003-society-structure`. Test T-B0 and T-19 to T-28 against the ACs and D-1, D-2; use a new database, never `hsp`; look at every screenshot you make. Write the slice B part of `04-test-report.md`, then run `plan-check` and `handoff` (next: security tester). DC-1 to DC-7 and F-002 AC-8.9 stay not passed; slices C and End are not built.

---

## Handoff: tester → developer (2026-12-13), F-003 slice B: FAIL

**Done:** T-B0 and T-19 to T-28 tested. Report: `04-test-report.md` (slice B part). Backend verify x3 green (389 integration), shared 352, web 133, mobile 123, lint/typecheck/format clean, Playwright on a new database: runs 1, 3, 4 green, run 2 one flake (BUG-8, test only, fixed by a wait). Mobile: jest only, no phone check (DC-1 to DC-7, F-002 AC-8.9 not passed).

**Defects:** Major `F-003/BUG-9` (AC-7.8 "added by" not shown on web or mobile), Major `F-003/BUG-10` (AC-9.1 status Invited / Active not shown on My flat). Minor: BUG-5 (end-preview over-warns for a family member who becomes the new owner), BUG-6 (native date field shows `12/10/2026` in en-US), BUG-7 (`{min}` `{max}` not filled in the message), BUG-8 (test flake, fixed).

**Instructions for developer**
1. Fix BUG-9 and BUG-10 on web and mobile; add tests that check the texts (the dev tests did not). BUG-5, 6, 7 if cheap.
2. Remove the `test.fail` markers in `web/e2e/residents-tester.spec.ts` (AC-7.8, AC-9.1); if BUG-5 is fixed, turn round the assertions in `ResidentsTesterIT` and the e2e test.
3. Hand back to the tester for a re-check. Security round waits.

### Open questions
- AC-10.4 wording vs two resident roles (product owner). Hindi and Marathi texts wait for B-002.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 slice B rework, `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 slice B rework** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, the slice B part of `04-test-report.md` and the last `HANDOFF.md` note. Fix **F-003/BUG-9** (AC-7.8) and **F-003/BUG-10** (AC-9.1) on web and mobile; BUG-5, 6, 7 if cheap. Remove the `test.fail` markers in `web/e2e/residents-tester.spec.ts`. Hand back to the tester.

---

## Handoff: developer → tester (2026-12-13), F-003 slice B rework

**Done (commits `2dcad13`, `3afc4af`, `5d0dd85`, `56b3287`, plus notes):** BUG-9 (AC-7.8, "Added by <name> on <date>" on the flat, web and mobile), BUG-10 (AC-9.1, Invited / Active on My flat, web and mobile), BUG-6 (web date field writes the day as `10-Dec-2026`; stored value and API unchanged; mobile keeps `yyyy-mm-dd`), BUG-7 (limits filled in the length message). The `test.fail` markers of the two e2e tests are removed; they pass as real checks. BUG-5 not fixed (needs an API change in the end-preview request; backlog); its assertions are unchanged. Details: `03-dev-notes.md` section 11.

**Results:** backend verify green (786 tests), shared 352, web 136, mobile 17 suites, lint, format, typecheck clean, Playwright 65 passed on a new database.

**Re-check only these (tester):** AC-7.8 on `/flats/{id}` after a resident adds a family member; AC-9.1 on `/my-flat`; date field under en-US (`T-B-date-en-US-*`); `PUT /society` name `"  A  "` and `GET /flats?search=` with 101 characters now say "between 2 and 150" / "between 0 and 100". Mobile by jest only (`Households.test.tsx`).

**Least sure about:** the `DateField` reads the field's value through its ref (to show a date set by the form); the "Added by <admin>" line also appears for people the admin added.

### Open questions
- None new. AC-10.4 wording vs two resident roles still with the product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-003 slice B re-check, `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **tester** agent for the **F-003 slice B re-check** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `03-dev-notes.md` section 11 and the last `HANDOFF.md` note. Re-check only BUG-9, BUG-10, BUG-6, BUG-7 on a new database (never `hsp`); BUG-5 stays open (backlog). Update the slice B part of `04-test-report.md`, then hand off to the security tester if there are no Critical or Major defects.

---

## Handoff: tester → security-tester (2026-12-13), F-003 slice B re-check: PASS WITH MINOR ISSUES

**Done:** re-checked BUG-9, BUG-10, BUG-6, BUG-7 on a new database (`hsp_f003_recheck`, dropped; never `hsp`). Report: `04-test-report.md`, "Round 2" at the top of the slice B part.
- BUG-9 fixed (Major): "Added by <name> on <date>" on the flat details, web and mobile. Judged to meet AC-7.8, which says "flat details or the people list". The e2e test runs as a real check (marker removed) and passes.
- BUG-10 fixed (Major): My flat shows Active / Invited. Real e2e check passes; jest on web and mobile checks the texts.
- BUG-6 fixed (Minor): the chosen day is written as `10-Dec-2026` under every date field (new e2e test over all slice B date fields, en-US, 1280 and 390 px). The native control still shows month-first; judged enough, since the day is confirmed in words before saving and the API refuses other forms.
- BUG-7 fixed (Minor): no `{min}`, `{max}` or `{value}` left in any field error (live probes).
- BUG-5 stays open, Minor, backlog.
- No assertion of mine was weakened (`git diff 2ff51c7 df81922 -- web/e2e backend/src/test`).

**Results:** backend verify green (390 integration, 0 failed), shared, web, mobile (17 suites, 125 tests), lint, format, typecheck clean; Playwright whole suite 65 passed on a new database; `residents-tester.spec.ts` 9 passed with my new test. No product code changed. Mobile: jest only, no phone check (DC-1 to DC-7 and F-002 AC-8.9 stay not passed). F-002 screenshots unchanged.

**For the security tester:** new fields in responses are `addedByName`, `addedOn` (flat links) and `memberStatus` (My flat household): check that the resident side does not show them for another household, and that the My flat "other household" still shows only the primary name and masked number.

### Open questions
- Product owner: AC-10.4 wording vs two resident roles; B-002 Hindi and Marathi texts.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-003 slice B, `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: no Critical or Major defect is open |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-003 slice B** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, the slice B part of `04-test-report.md` (round 2), `03-dev-notes.md` sections 10 and 11, `02-design.md` and the last `HANDOFF.md` note. Work on branch `feature/F-003-society-structure`; use a new database, never `hsp`. Focus: the household, transfer, end-preview, My flat and link endpoints, BR-11 session end, D-1 neutral answers, society isolation, and the `addedByName`, `addedOn`, `memberStatus` fields (nothing of other households). Write the slice B part of `05-security-report.md`, then `plan-check` and `handoff` (next: manager).

## Handoff: security-tester → manager (2026-12-13), F-003 slice B: PASS WITH RISKS

**Done:** security review of slice B (code and integration tests on a throw-away Testcontainers database; `hsp` untouched; no server started). Report: `05-security-report.md` section 8.
- **0 Critical, 0 High, 1 Medium (`F-003/SEC-3`), 1 Low (`F-003/SEC-4`). Nothing blocks (ADR-008).**
- Focus items: authentication and role on every endpoint, own household only, society isolation, BR-11 session end (old web and mobile tokens give 401, renewal refused) and the new fields `addedByName`, `addedOn`, `memberStatus` all hold. D-1 neutral answers hold for identity (five kinds of existing number give the identical 409) but not for the registered/unregistered bit (SEC-3) and the other household of the same flat (SEC-4).
- `F-003/SEC-1`, `F-003/SEC-2` (slice A) are fixed and verified. O-F3-3 and O-F3-4 closed.
- New test file `backend/src/test/java/com/hsp/flat/SecuritySliceBIT.java` (8 tests, pass; one `knownGap_` test for SEC-4). Backlog B-017 added to `PROJECT_PLAN.md`.

**For the manager:** decide the phase of SEC-3 (my proposal: Phase 1 end with B-004 rate limiting) and SEC-4 (next developer task, one line). Slice C and End are not built or tested. DC-1 to DC-7 and F-002 AC-8.9 still not passed.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-003 Society structure & residents, slice B, `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: `04-test-report.md` (round 2, PASS WITH MINOR ISSUES) and `05-security-report.md` section 8 (PASS WITH RISKS, 0 Critical or High) exist |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing |

**Copy-paste prompt:**
> Use the **manager** agent for **F-003 Society structure & residents**, review of **slice B** after the security stage (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `05-security-report.md` section 8, `04-test-report.md` (round 2), `03-dev-notes.md` sections 10 and 11, the last `HANDOFF.md` note. Branch `feature/F-003-society-structure`. Review slice B, place `F-003/SEC-3` (Medium) and `F-003/SEC-4` (Low) and BUG-5 (backlog B-017 is the proposal), write `06-manager-review.md` for slice B, update `PROJECT_PLAN.md`, commit and push. Next after that: developer for slice C.

---
## 2026-12-13 15:40 — manager → developer
**Feature:** F-003 Society structure & residents  **Stage result:** DONE (slice B APPROVED)
**Plan status set to:** Slices 0, A and B approved by the Manager; next: developer, slice C (T-C0 first, then T-29 to T-33), then End
**Branch:** `feature/F-003-society-structure`  **Last commit:** see the commit `F-003: manager — slice B review`  **Pushed:** yes

### What I did
- Reviewed slice B against its inputs: developer (11 of 11 tasks, 15 commits present), tester (rounds 1 and 2, test integrity diff clean), security tester (5 of 5 focus items, 2 findings with "When"). Verdict APPROVED, `06-manager-review.md` sections B.0 to B.6.
- Re-ran the slice B integration tests on `bde6187` (Testcontainers): 68 tests, 0 failed. CI 49096243173 green on the same commit.
- Confirmed SEC-4 in `LinkCommandService.addFamilyAsResident` (no household filter) and the BUG-5 assertions (`ResidentsTesterIT.java:176`, `residents-tester.spec.ts:224`).
- Placed open items: `F-003/SEC-3` (Medium) → B-017, Phase 1 with B-004 / SEC-31; `F-003/SEC-4` (Low), BUG-5 (Minor, B-018) and O-F3-9 → **T-C0**, first task of slice C; tester cosmetic observations → T-35; Q-M2 (AC-10.4 vs two resident roles) → product owner, B-019, default design 3.6.
- `PROJECT_PLAN.md`: F-003 row, B-004 note, B-017 confirmed, B-018 and B-019 added, one risk row (ACs marked ✅ without a test of the AC itself), status log line.

### Self-verification
- Input items covered: 6 / 6 tasks of the review request (review, placement of SEC-3, SEC-4, BUG-5, review file, plan, plan-check and handoff, commit and push).
- ⚠️ Small count difference: test report says `ResidentsTesterIT` has 17 tests; the file has 16 and 16 ran (B.3a). Not a defect; the tester corrects it in the slice C report.
- Plan check: F-003 in scope ✅, deps ✅ (F-002 Done), branch `feature/F-003-society-structure` ✅, status → slices 0, A and B approved; slice C next. F-003 not Done.

### Instructions for developer
1. Read: `CLAUDE.md` → `06-manager-review.md` B.0 and B.4 → `05-security-report.md` 8.2 → `04-test-report.md` slice B (BUG-5) → `02-design.md` 2.3, 4.4, 5.5, 7, 9.1 (T-29 to T-33), ADR-010 → `03-dev-notes.md` 10 and 11.
2. Do: **T-C0** (SEC-4 with the `knownGap_` test turned round, BUG-5 with its two assertions turned round, O-F3-9), then **T-29 to T-33**.
3. Reuse: the `sameHousehold` rule of `endFamilyAsResident` for SEC-4; `CallerCheck`, `SocietyService.lock`, `AuditLog`, `TextRules`/`@SafeText`, `ListPage`/`ListScreen`.
4. Watch out for: an AC is ✅ only with a test or screenshot of the AC itself; `pnpm api:sync` after any API change, never prettier on `packages/shared/api`; never the database `hsp`; SEC-3 is not part of this task.

### Open questions / blockers
- Q-M2 (B-019): AC-10.4 vs two resident roles → product owner, not blocking, default design 3.6, answer before the F-003 final sign-off.
- Still open: Q-M1 (B-016), Q17 (F-002 AC-8.9), approval of Hindi and Marathi drafts after T-34 → product owner.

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
## 2026-12-16 21:50 — developer → tester
**Feature:** F-003 Society structure & residents  **Stage result:** DONE (slice C and End built; T-C0 included)
**Plan status set to:** Slices 0, A, B approved; slice C and End built, next tester; F-003 not Done
**Branch:** `feature/F-003-society-structure`  **Last commit:** `F-003: dev — T-35 close …` (see `git log`)  **Pushed:** yes

### What I did
- Pushed the two earlier local commits. Finished the half-written `FlatExportIT` and did T-32, T-33, T-34, T-35 (T-C0, T-29, T-30, T-31 were already committed and were not redone). Details, commits and the AC table: `03-dev-notes.md` section 12.
- Found and fixed three real defects on the way: the export answered 500 (audit row in a read-only transaction), a share certificate starting with `=` could not be imported again (AC-12.3), and the browser could not read a download's file name (CORS did not expose `Content-Disposition`).

### Self-verification
- Input items covered: T-32, T-33, T-34, T-35, push, `03-dev-notes.md` section 12, plan-check, handoff: 8 / 8. ACs of slice C and End: 22 ✅, 1 ⚠️ (AC-13.3, approval is the product owner's), 0 ❌ (12.10).
- Results: backend `verify` 887 test cases, 0 failed; shared 366, web 145 (alone), mobile 126, all green; lint, typecheck, format clean; `expo export` ok; Playwright 69 passed on a new database `hsp_f003_c`. CI of the branch not looked at.
- Plan check: F-003 in scope ✅, deps ✅, branch ✅, status line updated, not Done.

### Instructions for tester
1. Read: `CLAUDE.md` → `03-dev-notes.md` section 12 (12.10 table, 12.6 deviations, 12.7, 12.9) → `01-requirements.md` US-11, US-12, AC-13.x → `02-design.md` 3.7, 3.8, 5.5, 6.
2. Test slice C (import, export, spreadsheet component), End (drafts, matrix, society B) and T-C0 (SEC-4, BUG-5, O-F3-9) with new tests of your own, not only mine. Pay most attention to: the import rules of 5.5 step 3 with files of your own (also an `.xls` renamed, a password file, a file of 2,001 flats, a formula in every column), the all-or-nothing rule under a double click, the export with a leading `=` in a flat number or wing name, the exported file imported into a second society, and the screens at 390 px.
3. Least sure about: (a) the file with errors opened in real Excel (never opened by hand), (b) the quote prefix in a real Excel, (c) the Hindi and Marathi wording (drafts, not a native speaker), (d) O-F3-9 has no timing test, (e) web tests run in parallel with a heavy build time out (12.8).
4. Browser tests need a new database (`web/README.md`, never `hsp`); `E2E_DATABASE=hsp_f003_c` was used. Test users in 12.4.

### Open questions / blockers
- Approval of the Hindi and Marathi drafts (Q16) → product owner, procedure in 12.7. Not blocking.
- Still open: Q-M2 (B-019), Q-M1 (B-016), Q17 (F-002 AC-8.9), DC-1 to DC-7.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` |
| **Feature** | F-003 Society structure & residents, slice C and End (T-C0, T-29 to T-35), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` section 12 exists, code and tests are pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Not blocking: approval of the Hindi and Marathi drafts (Q16, procedure in `03-dev-notes.md` 12.7); Q-M2 (B-019), Q-M1 (B-016), Q17 |

**Copy-paste prompt:**
> Use the **tester** agent for **F-003 Society structure & residents**, **slice C and End, T-C0 included** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `03-dev-notes.md` section 12, `01-requirements.md` (US-11, US-12, AC-13.x), `02-design.md` (3.7, 3.8, 5.5, 6), the last `HANDOFF.md` note. Branch `feature/F-003-society-structure`. Write your own tests (not only the developer's), try to break import and export, check the screens at 1280 and 390 px, add a round to `04-test-report.md` with a verdict. Never use the database `hsp`.

---
## 2026-12-16 23:00 — tester → security-tester
**Feature:** F-003 Society structure & residents, slice C and End (T-C0 included)  **Stage result:** PASS WITH MINOR ISSUES
**Plan status set to:** slice C and End tested, next security tester; F-003 not Done
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes (see `git log`)

### What I did
- Read the requirements, design and dev notes section 12. Wrote 21 own integration tests (`ImportExportTesterIT` 20, `TesterSec4IT` 1) and one browser test (`web/e2e/import-tester.spec.ts`, 12 screenshots `T-C-*`). Tried to break the import (renamed `.xls`, password file, truncated, zip bomb, row limits, formula in all 21 columns, all leading characters, parallel imports, late conflict) and the export (formula-like data, empty society, junk filters). Looked at the screens at 1280 and 390 px.
- Full regression: backend verify 440 integration tests green, shared 366, web 145, mobile 126, lint, typecheck, format clean, Playwright 70 (69 + 1 login-limit failure that passed alone).
- Report: top part of `04-test-report.md`.

### Self-verification
- Input items: read the six documents; own tests; try to break import and export; screens at 1280 and 390; report round with verdict; no database `hsp`: 6 / 6.
- ACs: 11.1 to 11.12, 12.1 to 12.5, 13.2, 13.5 to 13.8, T-C0 a, b ✅; T-C0 c ⚠ by code only; AC-13.3 ⚠ open (product owner). **0 Critical, 0 Major, 1 Minor (BUG-11), 3 cosmetic notes.**
- Not tested: real Excel, a phone, a real race on O-F3-9, the Hindi and Marathi wording.

### Instructions for security-tester
1. Read: `CLAUDE.md`, top part of `04-test-report.md`, `03-dev-notes.md` section 12, `02-design.md` 3.7, 3.8, 5.5, ADR-010.
2. Look hard at: XML attacks inside the `.xlsx` (XXE, billion laughs, external links), the zip limits (my zip bomb was refused as UNREADABLE), file name in the audit row and the `Content-Disposition` header, the CORS exposure, role checks on the five new endpoints, society isolation, O-F3-9, SEC-4 in both directions.
3. Use a new database, never `hsp`.

### Open questions / blockers
- BUG-11 (Minor): developer or manager decides; AC-12.3 wording (Observation 1): manager. Q16, Q-M2, Q-M1, Q17: product owner. Not blocking.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-003 slice C and End (T-C0, T-29 to T-35), folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: no Critical or Major defect is open |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Nothing blocking: Q16, Q-M2, Q-M1, Q17 |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-003 slice C and End** (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, the top part of `04-test-report.md` (slice C and End), `03-dev-notes.md` section 12, `02-design.md` 3.7, 3.8, 5.5 and ADR-010, the last `HANDOFF.md` note. Branch `feature/F-003-society-structure`; use a new database, never `hsp`. Focus: import and export (zip bomb, formula injection, XXE in the xlsx XML, file name, audit content, society isolation, roles, parallel imports), T-C0 (SEC-4, O-F3-9), the CORS header `Content-Disposition`, the drafts not being loaded. Write the slice C and End part of `05-security-report.md`, then `plan-check` and `handoff` (next: manager).

---
## 2026-12-16 — security-tester → manager
**Feature:** F-003 Society structure & residents, slice C and End (T-C0 included)  **Stage result:** PASS WITH RISKS
**Plan status set to:** slice C and End security-tested, next final Manager sign-off; F-003 not Done
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes (see `git log`)

### What I did
- Read the tester's report, dev notes 12, design 3.7, 3.8, 5.5 and the code (`SpreadsheetReader`, `SpreadsheetWriter`, `FlatImportService`, `FlatExportService`, controller, CORS, link code). Wrote 4 test classes (11 active tests, 2 measurement tests behind `-Dhsp.secLoad=true`). Report: `05-security-report.md` section 9.
- Results: XXE, billion laughs and external links all refused with no outgoing request; formula injection safe both ways; roles and society isolation hold on all 5 endpoints; SEC-4 and O-F3-9 closed; drafts not loaded; CORS header fine.
- Findings: **F-003/SEC-5 (Medium)** a 3.7 MB valid-looking `.xlsx` ends in `OutOfMemoryError` at 512 MB heap (no limit on parts or total size, 20 MB per part); fix about 20 lines (zip pre-scan, lower entry limit). **F-003/SEC-6 (Low)** the upload name is kept as text in the audit row (matters only when an audit viewer or export exists).
- `mvn dependency-check` could not run (empty NVD data base); I used OSV for the 9 new Maven coordinates (none known) and `pnpm audit` (none).

### Self-verification
- Input items: 8 of 8 (see 9.7). 0 Critical, 0 High, 1 Medium, 1 Low. No database `hsp`.

### Instructions for manager
1. Read `05-security-report.md` section 9 (9.0, 9.2), `04-test-report.md` top part.
2. Decide: SEC-5 into the backlog (suggested: Phase 1, with B-004; or a small developer task before sign-off, your call) and SEC-6 into the backlog with the audit viewer. Nothing blocks under ADR-008. Also decide BUG-11 and AC-12.3 wording (tester), Q16, Q-M2, Q-M1, Q17 (product owner).
3. Add backlog rows for F-003/SEC-5 and F-003/SEC-6 in `PROJECT_PLAN.md` (the Manager owns the backlog).

### Open questions / blockers
- None blocking. Not passed: DC-1 to DC-7, F-002 AC-8.9, Hindi and Marathi approval.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-003 final review and sign-off, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` section 9 exists, no Critical or High finding is open |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Not blocking: Q16, Q-M2, Q-M1, Q17, DC-1 to DC-7 |

**Copy-paste prompt:**
> Use the **manager** agent for **F-003 Society structure & residents**, final review of slice C and End (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `04-test-report.md` (top part), `05-security-report.md` section 9, `03-dev-notes.md` section 12, the last `HANDOFF.md` note. Decide on F-003/SEC-5 (Medium) and SEC-6 (Low) for the backlog, BUG-11 and the AC-12.3 wording, write the review round in `06-manager-review.md`, and prepare the sign-off and the pull request if everything is in order.

---

## 2026-12-17 01:20 — manager → developer
**Feature:** F-003 Society structure & residents, final review round 1  **Stage result:** SENT BACK (two test-only fixes); slice C and End accepted on content
**Plan status set to:** Rework – developer (F-003/BUG-12, BUG-13); F-003 not Done
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes

### What I did
- Read the slice C and End test report (top), security report section 9, dev notes section 12 and the security tester's note. Checked CI with `gh`: the `e2e` job is red on every completed push since T-32 (last run 49856889304): `layout.spec.ts:17` gets no admin login code after `import-tester.spec.ts` and `import.spec.ts` (BR-6 hourly limit). Developer and tester had not looked at CI. **F-003/BUG-12, Major.**
- Ran 20 unit + 60 integration tests of slice C myself: 1 failure, `FlatExportIT` at 01:00 IST, because `MutableClock.withZone` stays UTC while the test sends `LocalDate.now()` in IST. 6 of 6 with `-Duser.timezone=UTC`. Production not affected. **F-003/BUG-13, Minor**, fixed in the same rework.
- Decisions: SEC-5 → B-020 (Phase 1, first batch, before any deployment); SEC-6 → B-021 (with the audit viewer); S-17 cosmetic → B-022; BUG-11 closed by a ruling on AC-11.7 (trim first, then the first-character rule); AC-12.3 ruling ("format fits"; numbers of another society are the isolation rule). Both rulings are dated notes in `01-requirements.md`.
- Full traceability table and the pull request text are ready in `06-manager-review.md` C.2 and C.7; the pull request is opened in round 2 when CI is green.

### Instructions for developer
1. Read `06-manager-review.md` C.0, C.3, C.3a and C.5.
2. Fix BUG-12 (C.5 items 1 to 6) and BUG-13 (C.5 item 7), test code only; two commits; push; wait for CI on your last commit and write its run id and all three job results in `03-dev-notes.md` section 13.
3. If anything outside `web/e2e/` and `backend/src/test/` must change, stop and report.

### Open
- Product owner: Q-M2 (B-019) before round 2 (default: design 3.6 stays); Q16 (drafts approval, Phase 0 sign-off item); Q17; Q-M1.
- DC-1 to DC-7 and F-002 AC-8.9 not passed (phase-end checks).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-003 Society structure & residents, final review fixes F-003/BUG-12 and BUG-13, folder `docs/features/F-003-society-structure/` |
| **Branch** | `feature/F-003-society-structure` (base `housing_society_1`, already contained) |
| **Ready to start?** | ✅ Yes: fix list C.5 is written, the failing CI run 49856889304 and its artifact exist, plan updated, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Not blocking the fix, but please answer before round 2: **Q-M2 (B-019)**: keep design 3.6 (a person linked by the admin keeps only the role of that link; the admin adds a second link for the second role)? Default: yes. Also open: Q16 (Hindi and Marathi drafts approval, needed for the Phase 0 sign-off), Q17 (who runs F-002 AC-8.9, which PC), Q-M1 (Devanagari wing codes, default no) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-003 Society structure & residents**, final review fixes **F-003/BUG-12** and **F-003/BUG-13** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` sections C.0, C.3, C.3a and C.5 → the latest note in `HANDOFF.md` (manager → developer, 2026-12-17) → `web/e2e/support.ts`, `web/e2e/layout.spec.ts`, `web/e2e/import.spec.ts`, `web/e2e/import-tester.spec.ts`, `web/playwright.config.ts`, `backend/src/test/java/com/hsp/common/testsupport/MutableClock.java`, `backend/src/main/java/com/hsp/common/time/BusinessTime.java`.
> 2. Work on branch `feature/F-003-society-structure` (`git switch feature/F-003-society-structure`, working tree clean). Never commit to `housing_society_1`. `git fetch origin`; if `origin/housing_society_1` moved, merge it first.
> 3. Check before starting: `06-manager-review.md` has section C.0 with verdict SENT BACK (BUG-12, BUG-13). If not, stop and report BLOCKED.
> 4. Your task: fix list C.5 items 1 to 7. BUG-12: confirm the cause from the CI artifact of run 49856889304, clear the login limit in one shared place for every spec that logs in, keep the limit tests working, no product code change and no higher limit, two full green Playwright runs in a row on a new database (never `hsp`). BUG-13: `MutableClock.withZone` keeps the zone, unit test at 20:00 UTC, `FlatExportIT` green in IST and in UTC, one backend `verify` with the JVM in IST. Push and wait for the CI run of your last commit. → deliver both fixes (two commits), `03-dev-notes.md` section 13 with the CI run id and the result of all three jobs, pushed.
> 5. Focus on: the fixes are done only when CI is green on your pushed commit; "not looked at" is not accepted. Watch out: never the database `hsp`; SEC-5, SEC-6, BUG-11 and the cosmetic notes are NOT in this task (backlog B-020 to B-022, BUG-11 closed by a ruling); if anything outside `web/e2e/` and `backend/src/test/` must change, stop and report (then the tester re-checks); F-003 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, final review round 2 of F-003; or `tester` if product code changed).

---

## 2026-12-17 01:40 — manager → developer (addendum: product owner answers)
**Feature:** F-003 Society structure & residents, final review round 1  **Stage result:** SENT BACK, unchanged; one item added
**Plan status set to:** Rework – developer (BUG-12, BUG-13, load the approved texts); F-003 not Done
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes

### What changed since the note above
- Product owner answers: **Q16 approved** (recorded as `Approved by: product owner, date: 2026-12-17`), **Q-M2 "YES"** = design 3.6 stays (B-019 closed), **Q-M1 "NO"** (B-016 closed), **Q17** not understood, explained again in `06-manager-review.md` C.4, still open (Phase 0 item).
- New fix list item C.5 item 8: load the approved Hindi and Marathi texts (dev notes 12.7 steps 3 and 4). It changes product files, so the **tester re-checks before Manager round 2**. This note and its block replace the block of the note above.

### Instructions for developer
1. Read `06-manager-review.md` C.0, C.3, C.3a, C.4, C.5 and dev notes 12.7.
2. Items 1 to 7 as in the note above; item 8 in its own commit; CI green on your last commit, run id in dev notes section 13.

## ▶ START NEXT AGENT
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
## developer → tester, 2026-12-17: final review round 1 rework done
**Feature:** F-003 Society structure & residents  **Stage result:** BUG-12, BUG-13 and the approved Hindi and Marathi texts done; CI green  **Plan status set to:** Dev done (rework), tester re-check then manager round 2
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes
**Commits:** `c5cbd89` BUG-12, `82ed1af` BUG-13, `e23713d` T-34 load the texts, then a docs commit with section 13 and the four screenshots
**CI:** run 49903539551 on `e23713d`, attempt 4: backend, frontend, e2e all success (attempts 1 to 3: Docker Hub 429/401 at image pull, no test ran)

### What was done (details: `03-dev-notes.md` section 13)
- BUG-12: cause confirmed from the artifact: the one-code-a-minute wait (BR-6), not the hourly limit. `clearLoginLimits()` in `web/e2e/db.ts`, called by `logInAsAdmin`. Two full Playwright runs on a new database: 72/72 twice.
- BUG-13: `MutableClock.withZone` keeps the zone; `MutableClockTest`; `FlatExportIT` 6/6 in IST and UTC (also sends the India date now). Full backend verify in IST: only the two Hindi/Marathi `ErrorHandlingIT` tests (item 8, fixed) and one flaky `SecurityStructureIT.aDeletedWingOrFlat…` (audit rows ordered by timestamp, passed alone 3 of 3 and in CI; not fixed, not in scope).
- Item 8: approval line in 12.7; drafts moved over `locales/hi.json`, `mr.json`, `messages_hi/mr.properties`; tests renamed to `translations.test.ts`, `I18nTranslationsTest` and check the loaded files; tests that wanted the English fallback now want Hindi/Marathi; new `loaded-texts.spec.ts` and screenshots `screenshots/T-34-home-{hi,mr}-{1280,390}.png`.

### Instructions for tester (short re-check)
1. Confirm CI green on the last commit (run id in section 13.1 and `gh run list`).
2. BUG-12: on a new database run `pnpm --filter @hsp/web e2e` twice (README steps); both green.
3. BUG-13: `./mvnw.cmd verify -Dtest=MutableClockTest -Dit.test=FlatExportIT -Duser.timezone=Asia/Kolkata` and with `UTC`.
4. AC-13.3: open the login, home and a form screen in Hindi and Marathi; look for raw keys, cut-off text, wrong placeholders; check the Hindi word "लोग" for People.
5. Least sure about: the `SecurityStructureIT` ordering flake; Docker Hub rate limits in CI.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (short re-check), then `manager` (final review round 2) |
| **Feature** | F-003 Society structure & residents, rework check: BUG-12, BUG-13, AC-13.3 loaded texts, CI green |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: section 13 of `03-dev-notes.md` exists, CI green on `e23713d` (run 49903539551), pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Q17 only (not blocking F-003). Optional: a native Hindi/Marathi reader for the word "लोग" (People) |

**Copy-paste prompt:**
> Use the **tester** agent for **F-003 Society structure & residents**, short re-check of the rework (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `06-manager-review.md` C.5, `03-dev-notes.md` section 13 and the last `HANDOFF.md` note. Check: CI green on the last commit; BUG-12 (two full Playwright runs on a new database, never `hsp`); BUG-13 (`MutableClockTest`, `FlatExportIT` in IST and UTC); AC-13.3 (Hindi and Marathi screens, no raw keys, placeholders). Branch `feature/F-003-society-structure`. Write the result in `04-test-report.md`, then hand off to the manager for round 2.


---
## tester → manager, 2026-12-17: rework re-check round 2 PASS
**Feature:** F-003 Society structure & residents  **Stage result:** PASS, 0 new defects  **Plan status set to:** Testing done (rework re-check), manager round 2
**Branch:** `feature/F-003-society-structure`  **Pushed:** yes
- CI run 49909992698 on head `28750e4`: backend, frontend, e2e success.
- BUG-12 fixed: Playwright 72/72 twice, each on a new database (`hsp_e2e_retest_1`, `_2`, dropped).
- BUG-13 fixed: `MutableClockTest` 2/2 and `FlatExportIT` 6/6 in IST and UTC.
- AC-13.3: hi and mr have all 633 keys, same placeholders, no raw keys; screenshots checked.
- Open, not blocking: `SecurityStructureIT` audit-order flake (Minor, backlog), native-speaker view on "लोग", Q17.
- Details: `04-test-report.md` last section.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (final review round 2) |
| **Feature** | F-003 Society structure & residents |
| **Branch** | `feature/F-003-society-structure` |
| **Ready to start?** | ✅ Yes: re-check report written, CI green, pushed |
| **Command** | `/next-step F-003` |
| **Waiting on you** | Q17 only (not blocking) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-003 Society structure & residents**, final review round 2 (`docs/features/F-003-society-structure/`). Read `CLAUDE.md`, `06-manager-review.md` C.0 to C.7, the last section of `04-test-report.md` and the last `HANDOFF.md` note. BUG-12 and BUG-13 are confirmed fixed and CI is green; if you agree, sign off and open the pull request to `housing_society_1` (C.7).

---
## 2026-12-17 19:15 — manager → product owner, then business-analyst (F-024)
**Feature:** F-003 Society structure & residents  **Stage result:** DONE (final review round 2: APPROVED, signed off)
**Plan status set to:** Done
**Branch:** `feature/F-003-society-structure`  **Last commit:** `F-003: manager — final review round 2, sign-off`  **Pushed:** yes

### What I did
- Verified round 1 blockers myself: BUG-12 (`c5cbd89`, e2e only) and BUG-13 (`82ed1af`, test only) fixed; AC-13.3 texts loaded (`e23713d`).
- CI: run 49909992698 on `28750e4` (backend, frontend, e2e success) and run 49966931792 on head `454b3fa` success; 49966916072 cancelled (superseded).
- `origin/housing_society_1` has not moved (ancestor of the head): no merge needed.
- Manager run in IST: `MutableClockTest` 2/2, `I18nTranslationsTest` 4/4, `FlatExportIT` 6/6, `SecurityStructureIT` 11/11, `ErrorHandlingIT` 15/15; shared i18n vitest 16/16.
- `06-manager-review.md` D.0 to D.7; plan: F-003 Done, B-002 and B-018 closed, B-023 to B-025 added, risk resolved, status log.
- Pull request #16 opened: https://github.com/surajmane24/housing_society_project/pull/16 (not merged).

### Self-verification
- Traceability: every row of C.2 PASS, AC-13.1 and AC-13.3 now PASS (D.2).
- 0 Critical or Major defects, 0 Critical or High findings open; Minor, Medium and Low items all in the backlog with a phase (D.4).

### Instructions for the product owner
1. Review and merge pull request #16 (plain merge keeps the per-stage commits).
2. Answer Q17 (who runs the timed 30-minute clean-machine setup, and on which computer); needed for the Phase 0 sign-off.
3. Optional: name a native Hindi/Marathi reader (B-024).

### Open questions / blockers
- Q17 → product owner (Phase 0 sign-off, not F-003).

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
