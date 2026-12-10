# Handoff log — F-002 Authentication & roles

---
## 2026-12-10 23:52 — manager → business-analyst
**Feature:** F-002 Authentication & roles  **Stage result:** DONE (kick-off)
**Plan status set to:** Not started (Owner/Stage: Business Analyst, requirements)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** the `F-002: manager` commit that contains this note  **Pushed:** yes

### What I did
- Closed F-001: it is Done and merged into `housing_society_1` (`e492647`), so the only dependency of F-002 is met.
- Created the branch `feature/F-002-authentication-roles` from the merged `housing_society_1`, and this folder.
- Collected what F-001 hands over to F-002 (below).

### Self-verification
- Plan check: F-002 is in the plan, Phase 0, depends only on F-001 ✅
- No requirements exist yet. `01-requirements.md` is your output.

### Instructions for business-analyst
**1. Read,** in this order: `CLAUDE.md`; `docs/PROJECT_PLAN.md` sections 2 (roles) and 3 (delivery order, F-002 row, "Carried into F-002"); `docs/FEATURE_REGISTRY.md`; `docs/features/F-001-project-setup/05-security-report.md` section 2; `docs/templates/REQUIREMENT_TEMPLATE.md`.

**2. Write `01-requirements.md`.** Cover the five scope points from the plan:
- Login with mobile number and OTP
- Session: JWT and refresh token, logout
- Roles and permissions
- Admin invites a resident
- Profile

**3. Include everything carried over from F-001.** None of these may get lost:

| From F-001 | What to write |
|---|---|
| AC-7.3, AC-7.5 (phone part) | An AC: the starter screen runs on an Android phone or emulator and on the product owner's iPhone 13, shows "Connected", and shows the Hindi and Marathi test lines correctly. Say who does the check. It stays in F-002 whatever the answer on the mobile login screens is |
| AC-1.6 | An AC: a timed README setup on a clean machine, limit 30 minutes. Say who does it |
| SEC-1 | A business rule: nobody sees or changes data of another society, on any path. The Architect must design the rule for native SQL before the first real table, and decide on row-level security before F-004 |
| SEC-2 | A business rule: if a server setting is missing, the system starts in the safe mode. No test shortcut, such as a fixed OTP, may ever work in production |
| SEC-11 | An AC: a deleted or deactivated user cannot log in. The Architect extends the soft-delete rule to `AuditedEntity` before the users table |
| SEC-7 | An AC: the web app sends security headers from the login page on |
| B-003 | No story. Mention it in the handoff to the Architect: the hardening task is proposed as the first developer task |

**4. Put this question to the product owner** (from the plan): are the mobile login screens part of F-002, or do they wait for M2? My proposed default: they wait for M2, and F-002 builds the API and `packages/shared` so that both apps can use them. The reason is the product owner's order "web app first then we do the mobile app".

**5. Check these gaps.** I noticed them in the plan. They are not decided. List each one that you confirm as an open question with a proposed default:
- Who sends the OTP? `CLAUDE.md` plans the SMS provider for "later", and the notification service (F-010) comes after F-002. As far as I know, business SMS in India also needs a DLT registration, which takes time. Please check this with a web search.
- How are the first society and the first admin created? Society profiles come with F-003, and onboarding by a Super Admin comes with F-023 in Phase 3.
- What is an invited resident linked to? Flats do not exist before F-003.
- Can one mobile number have several roles, flats or societies (for example an owner who is also the treasurer)?
- Are the "configurable" permissions for committee members and tenants part of F-002, or is a fixed set enough for now?

**6. Reuse** (run `reuse-check`): `SecurityConfig` and `HspSecurityProperties` (F-002 extends them, never replaces them), `SocietyContext`, `AuditedEntity` and `BaseEntity`, the error and list formats, the API client with its hook for the login token, and the translations in English, Hindi and Marathi.

**7. Watch out for:**
- Out of scope: flats, wings and family records (F-003), notifications in general (F-010), guard screens (F-014), society onboarding (F-023).
- Keep to 8 stories or fewer. If it needs more, propose a split to the Manager.
- OTP needs limits: expiry, wrong attempts, resend and requests per number. Write them as business rules with numbers, so that the Tester can test them.
- You have no shell. The main session commits and pushes your files.

### Open questions / blockers
- Mobile login screens in F-002 or at M2 → for the product owner. It does not block the requirements; it should be answered before the design
- Dependabot pull requests #2 to #8 (backlog B-005) → for the product owner. Nothing for you to do

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `business-analyst` |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: F-001 is Done and merged, the F-002 branch is pushed, and the start note is in `HANDOFF.md` |
| **Command** | `/feature F-002` |
| **Waiting on you** | Nothing that blocks the start. 1. Are the mobile login screens part of F-002, or do they wait for M2? If you do not answer, the business analyst lists it as an open question and you answer before the design. 2. Dependabot pull requests #2 to #8 (backlog B-005): I recommend that you merge none of them now |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-002 Authentication & roles** (`docs/features/F-002-authentication-roles/`).
> My answer on the mobile login screens (optional): <part of F-002, or wait for M2>.
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (sections 2 and 3, with "Carried into F-002") → `docs/FEATURE_REGISTRY.md` → `docs/features/F-001-project-setup/05-security-report.md` section 2 (SEC-1, SEC-2, SEC-7, SEC-11) → `docs/templates/REQUIREMENT_TEMPLATE.md` → the latest note in `HANDOFF.md` (manager → business-analyst, 2026-12-10 23:52).
> 2. Work on branch `feature/F-002-authentication-roles`. Never commit to `housing_society_1`. You have no shell: check the branch by reading `.git/HEAD`. The main session commits and pushes your files as `F-002: requirements — 01-requirements.md`.
> 3. Check before starting: F-001 is Done in the plan, and the F-002 `HANDOFF.md` has the start note. If not, stop and report BLOCKED.
> 4. Your task: turn the F-002 scope into clear, testable requirements → deliver `01-requirements.md` in the F-002 folder.
> 5. Focus on: the five scope points (OTP login, JWT and refresh, roles and permissions, invite resident, profile) and every row of "Carried into F-002". Reuse: the F-001 pieces listed in the start note. Watch out: do not decide the open business questions yourself; list them with a proposed default. Keep to 8 stories or fewer, or propose a split.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-11 00:06 — manager → business-analyst (correction to the start note)
**Feature:** F-002 Authentication & roles  **Stage result:** DONE (kick-off, corrected)
**Plan status set to:** Not started (unchanged)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** the `F-002: manager` commit that contains this note  **Pushed:** yes

### What changed since 23:52
- Dependabot pull requests #2 to #8 were merged into `housing_society_1` from the product owner's GitHub account between 23:56 and 23:59. Backlog item B-005 is decided. CI on `housing_society_1` is green with all of them (run 48616716774, commit `7273c37`).
- New minor issue M-8: #8 committed `backend/mvnw.cmd` with the wrong line endings. A fresh checkout of `housing_society_1` shows this file as changed, and git then refuses to switch branches. The F-002 branch does not contain #8 yet, so it is clean.

### Self-verification
- Checked in a scratch clone: the problem on `housing_society_1`, and that the fix below leaves a clean tree ✅
- Not merged into F-002 on purpose. `CLAUDE.md` section 3a asks for that merge before testing

### Instructions for business-analyst
1. The start note above is still valid. Only its last line about Dependabot is out of date.
2. Pass this on to the Architect, for the first developer task (B-003): run `git merge origin/housing_society_1`, then `git add --renormalize backend/mvnw.cmd`, and commit.

### Open questions / blockers
- Mobile login screens in F-002 or at M2 → for the product owner. It does not block the requirements; it should be answered before the design

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `business-analyst` |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: F-001 is Done and merged, the F-002 branch is pushed, and the start note is in `HANDOFF.md` |
| **Command** | `/feature F-002` |
| **Waiting on you** | Nothing that blocks the start. One question: are the mobile login screens part of F-002, or do they wait for M2? If you do not answer now, the business analyst lists it as an open question and you answer before the design |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-002 Authentication & roles** (`docs/features/F-002-authentication-roles/`).
> My answer on the mobile login screens (optional): <part of F-002, or wait for M2>.
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (sections 2 and 3, with "Carried into F-002") → `docs/FEATURE_REGISTRY.md` → `docs/features/F-001-project-setup/05-security-report.md` section 2 (SEC-1, SEC-2, SEC-7, SEC-11) → `docs/templates/REQUIREMENT_TEMPLATE.md` → both manager notes in `HANDOFF.md`: the start note (2026-12-10 23:52) and the correction (2026-12-11 00:06).
> 2. Work on branch `feature/F-002-authentication-roles`. Never commit to `housing_society_1`. You have no shell: check the branch by reading `.git/HEAD`. The main session commits and pushes your files as `F-002: requirements — 01-requirements.md`.
> 3. Check before starting: F-001 is Done in the plan, and the F-002 `HANDOFF.md` has the start note. If not, stop and report BLOCKED.
> 4. Your task: turn the F-002 scope into clear, testable requirements → deliver `01-requirements.md` in the F-002 folder.
> 5. Focus on: the five scope points (OTP login, JWT and refresh, roles and permissions, invite resident, profile) and every row of "Carried into F-002". Reuse: the F-001 pieces listed in the start note. Watch out: do not decide the open business questions yourself; list them with a proposed default. Keep to 8 stories or fewer, or propose a split.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-11 (time not recorded, no clock available) — business-analyst → product owner, then architect
**Feature:** F-002 Authentication & roles  **Stage result:** DONE WITH ISSUES (requirements complete; Q1 to Q5 need answers before the design)
**Plan status set to:** Requirements done
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** `c622ee5` before this stage; the main session commits these files as `F-002: requirements — 01-requirements.md`  **Pushed:** not by me (no shell)

### What I did
- Wrote `01-requirements.md`: 8 stories, 61 ACs, 14 business rules, a permission table, 9 screens, 13 open questions with defaults.
- Recorded the product owner's answer of 2026-12-11 word for word: mobile and web are built together, web is verified with screenshots, phone checks come after the web app.
- Moved every check that needs a phone to section 3a (DC-1 to DC-6), marked deferred, not passed. This includes F-001 AC-7.3 and the phone part of AC-7.5.
- Checked the SMS question by web search: a DLT registration is needed before business SMS can be sent in India. I saw search summaries, not the full pages.
- Updated `PROJECT_PLAN.md`: status, delivery order, answered question, three new risks.

### Self-verification
- Input items covered: all five scope points and every row of "Carried into F-002" (table in section 12). Plan check: in scope ✅, F-001 Done ✅, branch checked in `.git/HEAD` ✅
- ⚠️ DC-1 to DC-6: deferred by the product owner's decision
- ⚠️ AC-8.9 (timed README setup): open until someone has a clean machine (Q12)
- ⚠️ ACs that rest on an unanswered question are marked with its number. If an answer differs from the default, those ACs must be corrected first

### Instructions for architect
1. Read: `01-requirements.md` (all), `05-security-report.md` of F-001 section 2, ADR-005, `docs/FEATURE_REGISTRY.md`.
2. First check the answers to Q1 to Q5. Write them word for word into section 10 of `01-requirements.md`. If an answer differs from the default and changes stories or ACs, stop and send it back to the business-analyst.
3. Design US-1 to US-8 for backend, shared, web and mobile. Give an estimate, and say whether the split into slices A and B (section 13) is needed.
4. Decide the F-001 entry conditions in the design: the rule for native SQL and whether row-level security comes before F-004 (SEC-1), no unsafe default profile (SEC-2), soft-delete rule for `AuditedEntity` before the users table (SEC-11).
5. Make B-003 (hardening) the first developer task, as proposed by the Manager. It starts with M-8: `git merge origin/housing_society_1`, then `git add --renormalize backend/mvnw.cmd`, and commit.
6. Reuse: section 11 lists the candidates. `DataTable / ListPage`, `FormBuilder` and `ListScreen` are planned for F-003 but the People screen needs them now: decide where the generic version is built.
7. Watch out for:
   - **Renewal token on web.** It must not be readable by page scripts (AC-2.8). If you use a cookie, the "no CSRF because no cookies" comment in `SecurityConfig` and the CORS setting without credentials are no longer right.
   - **Renewal in two tabs at once** (AC-2.2) against detection of a stolen token (AC-2.6). These two pull in opposite directions.
   - **Effect with the next request** (BR-9). A token that is trusted until it expires does not meet this.
   - **Same answers for unknown numbers** (AC-1.4), also for tries and limits. Response times are for the Security Tester.
   - **Limits used as an attack** (E-10). Someone can use up another person's 10 codes a day and keep them from logging in. Say how far this is accepted.
   - **Login happens before the society is known.** The lookup by number works across societies and must be the only such path.
   - **AC-8.3 and production.** With no SMS provider, staging and production must refuse to start. Existing tests that start the production profile (`ProductionAttackSurfaceIT`) need a stand-in sender.
   - **Native modules on mobile.** The iPhone check uses Expo Go, so every mobile library must work there.
   - **Status screen of F-001** must stay reachable for DC-1 and DC-2.

### For the manager
- The plan has no item for sending real SMS. Please add one after the answer to Q1.
- "Configurable" permissions (plan section 2) need a place in the plan if Q5 is answered with the default.
- Please decide at sign-off how F-002 can be closed while DC-1 to DC-6 are deferred.

### Open questions / blockers
- Q1 to Q5 → for the product owner, **before the design**
- Q6 to Q13 → for the product owner; the defaults are used until answered

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (answer Q1 to Q5), then `architect` |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: `01-requirements.md` is done, but the architect needs your answers to Q1 to Q5 first |
| **Command** | After you answer, use the prompt below. `/next-step F-002` stops here as long as this block is the latest one |
| **Waiting on you** | **Answer "defaults OK", or correct single ones:** Q1 codes by SMS, sent only locally for now, and you choose the organisation for the DLT registration. Q2 first society and admin through a one-time set-up step. Q3 residents get a text label such as `A-302` until F-003. Q4 several roles per person, but one society. Q5 a fixed permission table for now. **Optional:** Q6 to Q13, defaults apply until you answer |

**Copy-paste prompt (fill in your answers first):**
> Use the **architect** agent for **F-002 Authentication & roles** (`docs/features/F-002-authentication-roles/`).
> My answers to Q1 to Q5: <defaults OK, or your corrections>. My answers to Q6 to Q13 (optional): <defaults OK, or your corrections>.
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` → `docs/features/F-002-authentication-roles/01-requirements.md` → `docs/architecture/ARCHITECTURE.md` and ADR-005 → `docs/features/F-001-project-setup/05-security-report.md` section 2 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → product owner, then architect, 2026-12-11).
> 2. Work on branch `feature/F-002-authentication-roles`. Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, the status is Requirements done, and Q1 to Q5 are answered above. Write the answers word for word into section 10 of `01-requirements.md`. If one is missing, or differs from the default so that stories or ACs change, stop and report BLOCKED (back to the business-analyst).
> 4. Your task: design F-002 for backend, shared, web and mobile → deliver `02-design.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8, BR-1 to BR-14, the entry conditions SEC-1, SEC-2 and SEC-11, and SEC-7. Make B-003 with M-8 the first developer task. Give an estimate and say whether slices A and B are needed. Reuse: section 11 of the requirements. Watch out: the traps in the handoff note, mainly the renewal token on web, two tabs renewing at once, and changes that apply with the next request. Device checks DC-1 to DC-6 stay deferred, never passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.

---
## 2026-12-11 00:42 — architect → developer
**Feature:** F-002 Authentication & roles  **Stage result:** DONE
**Plan status set to:** Design done
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** the `F-002: design` commit that contains this note  **Pushed:** yes

### What I did
- Wrote the product owner's answers to Q1 to Q5 into section 10 of `01-requirements.md`. All match the defaults, so no story or AC changed. Q6 to Q13 are not answered; the defaults apply.
- Wrote `02-design.md`: 19 tasks, 17 endpoints, 7 tables, 3 migrations, and a mapping of all 61 ACs.
- Wrote ADR-006 (sessions and tokens) and ADR-007 (direct SQL list, soft-delete rule, row-level security, safe start). Updated `ARCHITECTURE.md`, the registry and the plan.
- Tried the risky points in a throwaway copy: roles array, version behaviour, JWT expiry, start without profile, set-up mode without a port, CSP with Next 16. The results are in the design. No product code changed.

### Self-verification
- Input items covered: 61 / 61 ACs (section 12), SEC-1, SEC-2, SEC-7, SEC-11 and B-003 designed
- Plan check: F-002 in scope ✅, F-001 Done ✅, branch ✅, status → Design done
- ⚠️ DC-1 to DC-6 are deferred, not passed. AC-8.9 stays open until someone has a clean machine (Q12)
- ⚠️ Not tried: two tabs with Web Locks in a browser, secure store in Expo Go, the security chain with the JWT converter

### Instructions for developer
1. Read: `02-design.md` (all), ADR-006, ADR-007, then `01-requirements.md` sections 3, 4, 4a and 8.
2. Build **slice A only: T-1 to T-12, in this order**, one commit per task. Then stop and hand off. Slice B (T-13 to T-19) follows after the checks of slice A, unless the Manager decides otherwise.
3. T-1 starts with M-8: `git fetch origin`, `git merge origin/housing_society_1`, `git add --renormalize backend/mvnw.cmd`, commit. After that `git status` must be clean.
4. T-2 comes before the first table. This is an entry condition from F-001.
5. Reuse: design section 1. Extend `SecurityConfig`, `createHspClient` and `ProblemFactory`; do not replace them. Copy the shape of `com.hsp.testrecord`.
6. Watch out for the 11 traps at the end of design section 9. The most expensive ones:
   - An exception inside the code-check transaction undoes the attempt counter.
   - Direct SQL does not see the soft-delete rule.
   - Pass the time from `Clock`, never `now()`.
   - Never send an `Authorization` header to the public auth paths.
   - Without `await connection()` in the root layout, the CSP blocks the scripts.
7. If the JWT converter or the Web Locks do not work as designed, write it in `03-dev-notes.md`. A change of ADR-006 needs a note to the Manager first.
8. Never mark DC-1 to DC-6 or AC-8.9 as passed.

### For the manager
- Decide on the order of the slices: my proposal is tester and security tester after each slice, and one sign-off at the end. This does not block slice A.
- Add two items to the plan: the SMS connection, and row-level security (about 2 days) before F-004.
- Decide at sign-off how F-002 closes while DC-1 to DC-6 are deferred.

### Open questions / blockers
- Which organisation registers for DLT → for the product owner. Not needed for the code in F-002, but nobody outside the team can log in before it is done
- Q6 to Q13 → for the product owner; the defaults are used until answered. Q13 (People and Invite on mobile) matters before T-18

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` is done and pushed, status Design done |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing that blocks the start. 1. Which organisation registers for business SMS (DLT)? Please start early; it can take two to four weeks. 2. Optional: Q6 to Q13, mainly Q13 (should People and Invite also be on mobile now?) and Q7 (may we do a 10-minute check on your iPhone after slice A?) |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles** (`docs/features/F-002-authentication-roles/`), **slice A: tasks T-1 to T-12**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-002-authentication-roles/02-design.md` → `docs/decisions/ADR-006-login-sessions-and-tokens.md` and `ADR-007-data-access-guards.md` → `01-requirements.md` sections 3, 4, 4a and 8 → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-11 00:42).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, the status is Design done, the working tree is clean and Docker is running. If any is false, stop and report BLOCKED.
> 4. Your task: build slice A "log in safely" for backend, shared, web and mobile, with tests → deliver the code and `03-dev-notes.md`, one commit per task, pushed on the feature branch.
> 5. Focus on: T-1 to T-12 in order. T-1 begins with `git merge origin/housing_society_1` and `git add --renormalize backend/mvnw.cmd` (M-8). T-2 (guard rails) comes before the first table. Do not start slice B. Reuse: design section 1. Watch out: the 11 traps at the end of design section 9. Do not stop processes on ports 3000 and 8080 that you did not start. DC-1 to DC-6 and AC-8.9 are never marked as passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: tester for slice A, unless the Manager decided otherwise).

## Developer, slice A partial (T-1 to T-9 done, T-10 to T-12 open)
Backend and shared parts are complete and green locally; web, mobile and CI-build tasks (T-10, T-11, T-12) are not started. See `03-dev-notes.md`. Next: a developer session to do T-10 to T-12, then the tester.

▶ START NEXT AGENT
Next agent: developer (continue). Ready: ✅
Command: use the developer agent for F-002 slice A, tasks T-10 to T-12 only.
Read first: 03-dev-notes.md, 02-design.md sections for T-10 to T-12, packages/shared/auth and api/hooks/auth.ts.
Waiting on the product owner: nothing.
