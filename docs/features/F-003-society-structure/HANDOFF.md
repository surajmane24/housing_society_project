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
**Branch:** `feature/F-003-society-structure`  **Last commit:** see the commit "F-003: design — 02-design.md, ADR-009, ADR-010, ADR-007 amended, ARCHITECTURE.md, SEC-26 note" (hash in the git log; this note is part of that commit)  **Pushed:** yes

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
