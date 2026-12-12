# Handoff log — F-003 Society structure & residents

---
## 2026-12-12 — business-analyst → product owner (blocking questions), then architect
**Feature:** F-003 Society structure & residents  **Stage result:** DONE WITH ISSUES (7 open questions block the design; git steps not run by this agent, see below)
**Plan status set to:** Requirements done
**Branch:** `feature/F-003-society-structure`  **Last commit:** none yet: this agent had no shell. The main session must create the branch, commit `F-003: requirements — 01-requirements.md` and push  **Pushed:** no (no shell in this agent run)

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
