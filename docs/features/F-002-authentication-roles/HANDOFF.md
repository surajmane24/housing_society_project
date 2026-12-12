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

---
## 2026-12-11 21:30 — developer → tester
**Feature:** F-002 Authentication & roles, **slice A only** (T-1 to T-12)  **Stage result:** DONE WITH ISSUES (open points below; nothing failed)
**Plan status set to:** Dev done (slice A)
**Branch:** `feature/F-002-authentication-roles`  **Last code commit:** `0424d3c F-002: dev — T-12 CI builds next and expo export, Playwright browser tests with Mailpit login helper, README first login, registry`  **Pushed:** yes. CI run `48814007466` on that commit is green (backend, format, lint, typecheck, tests, `next build`, `expo export` Android and iOS). Later commits change documents only.

### What I did
- T-10 web (`c1f47fb`): CSP with nonce and security headers, form kit, shell, login (number, code), welcome, home, profile (log out, log out of all devices), status, a People placeholder behind the permission check; 28 screenshots (1280 and 390 px) in `screenshots/`.
- T-11 mobile (`defa939`): secure token store, `Stack.Protected` guards, the same screens, 39 jest tests including the real navigation guards.
- T-12 (`0424d3c`): CI builds, Playwright (8 tests, Chrome, production build, Mailpit login helper, test-data reset), README (first society and first login, where the code appears), registry updated.
- Bug found by the browser test and fixed: zod tried `new Function` before `z.config({jitless})` ran, so Chrome reported a CSP `eval` violation. Fixed in `packages/shared/validation/zod.ts`, with a test and an ESLint rule.
- Checked the hand-installed Maven 3.10.3 against the official zip: identical (zip SHA-256 = `distributionSha256Sum`, SHA-512 = Central's, all 90 files identical).
- Results: backend 83 unit + 192 integration, shared 141, web 36, mobile 39, Playwright 8 of 8, all pass. Details in `03-dev-notes.md` sections 4 to 6.

### Self-verification
- Input items covered: all 12 slice A tasks ✅; the table of the slice A ACs is in `03-dev-notes.md` section 6. Slice B ACs are listed there as "not started".
- ⚠️ partial: AC-2.1 and 2.3 on mobile (guards and token handling proven in jest only; mobile lands on the home screen, not on the asked page), AC-3.5 (admin side is slice B), AC-4.5 (People screen is a placeholder), AC-7.3 (Hindi and Marathi texts are not written, Q9 default: fallback to English), AC-8.7 (people screens are slice B).
- ❌ AC-8.9 open, not tested (timed run on a clean machine, Q12). DC-1 to DC-6 deferred, **not passed**. Secure store in Expo Go is unproven.

### Instructions for tester
1. Read: `03-dev-notes.md` (all, sections 3, 5, 6 and 7 first), `01-requirements.md` sections 3, 3a, 4, 4a and 8, `02-design.md` section 10, the screenshots folder.
2. Do: test **slice A only** against the ACs in the table of section 6. Write `04-test-report.md`. Run: backend `./mvnw.cmd -B verify`; `pnpm test`, `pnpm lint`, `pnpm typecheck`; the browser tests (stack set-up in `web/README.md`, own database `hsp_f002_web`, not `hsp`); look at the screenshots; try the screens by hand in Chrome (also keyboard only and a 390 px window). Try the things the tests do not: wrong code five times, resend after 60 s, the 429 message, a number with spaces and `+91`, Hindi and Marathi language switch (English fallback expected), expired session while a form is open, `next dev` with the browser console open, Firefox if you can.
3. Reuse: `web/e2e/support.ts` (`logInWithCode`, `shot`), `web/e2e/reset.sql` and `seed-resident.sql` for test data, `backend` `TestLogin` helpers. Test numbers are invented: admin `9000000101`, resident `9000000102`.
4. Watch out for: (a) Web Locks was tried in Chrome only; (b) the 30-second reuse window hides a missing lock, so the two-tab test also runs with `navigator.locks` removed; (c) one e2e test waits about 50 seconds on purpose (60 s between two codes); (d) the e2e reset talks to Postgres through `docker exec hsp-postgres-1`; (e) write `localhost`, not `127.0.0.1`, in the browser (CORS allow-list); (f) never mark DC-1 to DC-6 or AC-8.9 as passed; (g) do not touch the database `hsp` or the processes of the product owner on ports 3000 and 8080.

### Open questions / blockers
- Q9 Hindi and Marathi texts for the 91 new keys → product owner (default in use: English).
- Mobile AC-2.3 (land on the page that was asked for after login) → Architect or Manager: accept the home screen, or add it.
- Q13 (People and Invite on mobile) before slice B T-18 → product owner.
- The People placeholder pages (web and mobile) are replaced in slice B → none now.
- Slice B must not start before the tester and the security tester of slice A have finished (proposal in the design, Manager decides).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (slice A) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` is written, slice A (T-1 to T-12) is pushed, CI run `48814007466` is green, status Dev done (slice A) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the tester. Open for you: Q9 (Hindi and Marathi texts), Q13 (People and Invite on mobile, before slice B), and whether mobile should open the asked-for page after login |

**Copy-paste prompt:**
> Use the **tester** agent for **F-002 Authentication & roles, slice A** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-002-authentication-roles/01-requirements.md` (sections 3, 3a, 4, 4a, 8) → `02-design.md` (sections 9 and 10) → `03-dev-notes.md` (all) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (developer → tester, 2026-12-11 21:30).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `03-dev-notes.md` exists, the status in `docs/PROJECT_PLAN.md` is Dev done (slice A), the working tree is clean, Docker Desktop is running. If any is false, stop and report BLOCKED.
> 4. Your task: test slice A (T-1 to T-12) against every AC in the table in section 6 of `03-dev-notes.md` → deliver `04-test-report.md` (every AC ✅/❌/⚠️ with evidence, bugs with IDs), committed and pushed on the feature branch.
> 5. Focus on: US-1, US-2, AC-3.2, 3.3, 4.1 to 4.5, 5.6, 7.1, 7.6, US-8 (AC-8.1 to 8.8). Reuse: `web/e2e` (Playwright, Mailpit login helper, `reset.sql`, `seed-resident.sql`), the backend `TestLogin` helpers. Watch out: Web Locks only tried in Chrome; use your own database (`hsp_f002_web`), never `hsp`; do not stop processes on ports 3000 and 8080 that you did not start; read login codes in Mailpit (http://localhost:8025); DC-1 to DC-6 and AC-8.9 are never marked as passed; slice B ACs are out of scope.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: security-tester for slice A, or developer if bugs are found).

---
## 2026-12-11 22:00 — tester → security-tester
**Feature:** F-002 Authentication & roles, **slice A only** (T-1 to T-12)  **Stage result:** DONE WITH ISSUES (PASS WITH MINOR ISSUES; two Minor defects, no Critical or Major)
**Plan status set to:** Testing done (slice A)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see `git log -1` (tester commit on top of `7004c98`)  **Pushed:** yes. CI on `7004c98`: run `48814809539`, green. The run of my commit is documents and one test file only; see `gh run list`.

### What I did
- Re-created the local containers with `pnpm infra:up` (pinned images, ports on `127.0.0.1`; first try failed on port 9000, second worked). Own database `hsp_f002_web`; `hsp` still at V1.
- Ran everything myself: backend 83 + 192 tests, shared 141, web 36, mobile 39, lint, format, typecheck, `next build`, `expo export`, the developer's 8 Playwright tests. All green.
- Followed the README steps for the first society and first login against my own database; AC-4.1 to 4.3 by hand (extra throw-away database, dropped).
- Wrote `web/e2e/explore.spec.ts` (13 new Playwright tests): five wrong codes, resend after 60 s, notations, limit text, language switch, E-8, E-2, keyboard only, 390 px, two-tab overlap proof, AC-7.3, welcome step. 21 of 21 pass together with the developer's tests.
- API checks with real HTTP: codes and limits (hour, day, address), same answers for known and unknown numbers, cookie flags, logout and old token, Origin check, reuse of a renewal token after 32 s, deactivated and soft-deleted persons, logs and audit rows searched for secrets.
- Tried `next dev` with the console (no CSP violation) and Firefox (works, Web Locks present). Report: `04-test-report.md`.

### Self-verification
- Input items covered: every AC of the table in `03-dev-notes.md` section 6 judged (section 1 of the report); slice B not judged.
- ❌/⚠️: BUG-1 (rate-limit message in raw seconds, Minor); BUG-2 (mobile does not open the wanted page after login, AC-2.3, Minor proposed, **Manager ruling needed**); mobile parts of AC-2.1, 2.3, 2.5, 2.8, 3.2, 5.6, 7.3, 8.7 only by jest; AC-3.5 and 4.5 partial (slice B); AC-7.3 partial (no Hindi or Marathi texts, Q9); AC-8.9 open, not tested; DC-1 to DC-6 deferred, not passed. The interactive prompts of `pnpm setup:first-society` could not be tested without a terminal.

### Instructions for security-tester
1. Read: `04-test-report.md` (all), `03-dev-notes.md` sections 5 to 8, `02-design.md` section 7 and 10, ADR-006, ADR-007.
2. Do: security-test slice A and write `05-security-report.md`: login code and limits, token and cookie handling, Origin check, society isolation, guard rails, headers, logs, supply chain (B-003: gitleaks, audit, pinned images, Maven checksum).
3. Reuse: `web/e2e/support.ts`, `web/e2e/explore.spec.ts`, backend `TestLogin` helpers, database `hsp_f002_web` (never `hsp`), Mailpit `http://localhost:8025`.
4. Watch out for: (a) timing of known and unknown numbers only indicated (5 tries, within 2 ms); (b) the address limit uses the socket address, `X-Forwarded-For` made no difference locally, check behind a proxy; (c) `Secure` cookie flag only read from the settings, not seen on https; (d) the replaced-code answer is `OTP_INCORRECT`, intended; (e) do not stop processes on ports 3000 and 8080 you did not start; (f) DC-1 to DC-6 and AC-8.9 never passed.

### Open questions / blockers
- BUG-2: fix or accept mobile "home after login" → Manager.
- BUG-1 → developer (can go with slice B). Favicon 404 and the Firefox "RSC payload" console message (report section 5) → developer, optional.
- Q9 Hindi and Marathi texts → product owner. Q13 before slice B T-18 → product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (slice A) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is written (PASS WITH MINOR ISSUES), status Testing done (slice A) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | BUG-2 (Manager: fix or accept); Q9; nothing blocks the security tester |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-002 Authentication & roles, slice A** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (sections 3, 4, 4a, 8) → `02-design.md` (section 7 security design, section 10) → `docs/decisions/ADR-006-login-sessions-and-tokens.md`, `ADR-007-data-access-guards.md` → `03-dev-notes.md` → `04-test-report.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-11 22:00).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `04-test-report.md` exists, the plan status is Testing done (slice A), the working tree is clean, Docker Desktop is running. If any is false, stop and report BLOCKED.
> 4. Your task: security-test slice A (login code, sessions and tokens, cookie and Origin checks, society isolation, guard rails, security headers, logs, dependency and secret scans) → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1, US-2 (AC-2.6, 2.8), BR-5 to BR-9, BR-14, AC-8.1 to 8.4, SEC-1, SEC-2, SEC-7, SEC-8, SEC-9, SEC-11, B-003. Reuse: `web/e2e/support.ts` and `web/e2e/explore.spec.ts`, the backend `TestLogin` helpers, own database `hsp_f002_web` (never `hsp`), Mailpit `http://localhost:8025` for codes. Watch out: do not stop processes on ports 3000 and 8080 that you did not start; run `pnpm infra:up` first if the containers are not the pinned ones; timing of known and unknown numbers only indicated; address limit and `X-Forwarded-For` behind a proxy; `Secure` cookie flag only read, not seen; DC-1 to DC-6 and AC-8.9 never passed; slice B out of scope.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer for slice B, or the Manager).

---
## 2026-12-11 22:20 — security-tester → manager
**Feature:** F-002 Authentication & roles, **slice A only** (T-1 to T-12)  **Stage result:** DONE WITH ISSUES (PASS WITH RISKS: 0 Critical, 0 High, 4 Medium, 6 Low)
**Plan status set to:** Security done (slice A)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see `git log -1` (security-tester commits on top of `53a8978`)  **Pushed:** yes. CI run `48829388534` on `6d83293` is green; the commit after it changes documents only

### What I did
- Attacked the running system with my own scripts: tokens, sessions, cookie and Origin, CORS, limits, mass assignment, path tricks, 19 forms of `?next=`, storage, injected script, framing.
- Measured answer times (2,000 code requests and 2,000 logins, four groups): known and unknown numbers cannot be told apart.
- Tested the address limit behind a test proxy with four settings, the reuse window in real time, and the `Secure` cookie flag in real answers.
- Tried 18 new bad examples against the build rules in a temporary copy: none was caught (SEC-15).
- Scans: gitleaks (full history and tracked files, clean), osv-scanner (backend 0, npm 9 Moderate), `pnpm audit`, CI action hashes.
- Added 8 integration tests (`LoginSecurityIT`, `ProductionCookieIT`). Full backend run: 83 + 200 tests, 0 failed; 21 of 21 browser tests pass.

### Self-verification
- Input items covered: all focus points of the tester's note (section 8 of the report).
- ⚠️: mobile part of AC-2.8 only by tests and reading; SEC-1 and SEC-11 of F-001 are only partly closed (SEC-15). ⛔ DC-1 to DC-6 and AC-8.9 not passed. Not tested: real https, a real proxy or cloud platform, a phone, Safari.

### Instructions for manager
1. Read: `05-security-report.md` (verdict, section 2), `04-test-report.md` section 2.
2. Do: (a) rule on BUG-2; (b) order one fix round before slice B: SEC-12, SEC-13, SEC-15, BUG-1 and the small SEC-16 to SEC-20; (c) SEC-12 changes the API contract and SEC-13 adds a number to BR-6, so let the architect confirm both first; (d) extend B-004 with SEC-14, add the E-10 review and section 5 of the report to the SMS work, close B-003.
3. Reuse: the `knownGap_` tests; the developer turns them round with each fix.
4. Watch out for: why a fix round now and not with slice B: SEC-15 protects exactly the code slice B will add, and SEC-12 is cheapest while no other client uses the API. SEC-21 can wait. F-002 is not finished: do not mark it Done.

### Open questions / blockers
- BUG-2, and the number for wrong codes per address (my proposal: 20 an hour, 60 a day) → manager, architect.
- `explore.spec.ts` needs eight test people who are not in the seed files → developer, fix round.
- Q9, Q13, DLT registration → product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (check of slice A, not the sign-off of F-002) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done (PASS WITH RISKS, no Critical or High), status Security done (slice A) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the Manager. Before real users: the SMS work and the DLT registration (Q1), review of E-10. Q9 and Q13 stay open |

**Copy-paste prompt:**
> Use the **manager** agent for **F-002 Authentication & roles, slice A** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (sections 3, 4, 8) → `02-design.md` (sections 5.3, 7, 9) → `docs/decisions/ADR-006-login-sessions-and-tokens.md`, `ADR-007-data-access-guards.md` → `03-dev-notes.md` (section 7) → `04-test-report.md` (section 2) → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-11 22:20).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists, the plan status is Security done (slice A), the working tree is clean, CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: decide on slice A and order one short fix round before slice B → deliver `06-manager-review.md` (slice A), the updated `docs/PROJECT_PLAN.md` and the handoff, committed and pushed on the feature branch. Do not mark F-002 Done.
> 5. Focus on: (a) ruling on BUG-2 (mobile opens the home screen after login, AC-2.3); (b) SEC-12 and SEC-13 change the API contract and BR-6: let the architect confirm the request id and the number for wrong codes per address, then the developer builds them; (c) fix round before slice B: SEC-12, SEC-13, SEC-15, BUG-1, and the small ones SEC-16 to SEC-20; (d) plan items: extend B-004 with SEC-14 (forwarded addresses), add the E-10 review and the sender points of section 5 to the SMS work, close B-003. Reuse: the `knownGap_` tests in `backend/src/test/java/com/hsp/auth/LoginSecurityIT.java`, which must be turned round by the fixes. Watch out: SEC-15 must be fixed before slice B, because slice B is the first code that lists people; after the fix round the tester and the security tester re-check only the fixed points; DC-1 to DC-6 and AC-8.9 are not passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: architect for the short decision on SEC-12 and SEC-13, then developer for the fix round, then developer for slice B).

---
## 2026-12-11 22:32 — manager → architect
**Feature:** F-002 Authentication & roles, **slice A** (T-1 to T-12)  **Stage result:** SENT BACK (short decisions, then a fix round before slice B)
**Plan status set to:** Rework – architect, then developer (slice A fix round)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** the `F-002: manager` commit that contains this note, on top of `aeb38ed`  **Pushed:** yes

### What I did
- Reviewed slice A and wrote `06-manager-review.md`: 33 of 42 ACs of slice A are met, no Critical or High finding.
- Ran `LoginSecurityIT`, `ProductionCookieIT`, 45 unit tests for build rules and safe start, and `pnpm test` (shared 141, web 36, mobile 39): all pass. CI run 48829897747 is green. Read the code behind every finding.
- Lowered AC-3.6, 3.7 and 8.3 to "partly". Ruled on F-002/BUG-2: it is fixed, not accepted.
- Ordered five decisions (D-1 to D-5) and eleven fix tasks (FR-1 to FR-11, 6.25 days), each with an acceptance check.
- Plan: added F-024 (row-level security, before F-004), F-025 (SMS), B-006 to B-010. Extended B-004, closed B-003.

### Self-verification
- Input items covered: all points of the security tester's note, and the waiting questions of the architect, developer and tester (review section 4)
- Plan check: F-002 in scope ✅, F-001 Done ✅, branch ✅, status → Rework
- ⚠️ Not run by me: browser tests, timing, proxy test, the 18 bad examples
- ⛔ AC-8.9 and DC-1 to DC-6 are open, **not passed**. F-002 is not Done, slice B is not started

### Instructions for architect
1. Read: `06-manager-review.md` (sections 3, 4 and 5), `05-security-report.md` (sections 2 and 3.3, 3.4), `02-design.md` (3.1, 5.3, 5.4, 5.7, 6.1, 7, trap 7), ADR-006, ADR-007, `LoginCodeService`, `LoginCodeStore`, `SessionService`.
2. Do: decide **D-1 to D-5** (review section 5.1). Write a new section 14 "Fix round" in `02-design.md`, correct the sections that change, and amend ADR-006 and ADR-007. Put the new rule texts (BR-5, BR-6, AC-1.6 if needed) into `01-requirements.md`, marked "proposed, not answered by the product owner". Set the plan status to "Rework – developer (slice A fix round)". No product code.
3. Reuse: the advisory lock, the address hash (`HmacHasher.addressKey`), the settings in `hsp.auth.*`, the `knownGap_` tests as acceptance checks.
4. Watch out for:
   - The fix must not reveal known numbers (AC-1.4), also not through the new id or the new limit.
   - It must work with the code screen open on two devices and after "Send again".
   - A request id alone is not enough: a stranger can ask for a new code and so replace the person's code.
   - Over the address limit a correct code is refused too, otherwise the limit tells which code is right.
   - Do not widen the round. Change FR-1 to FR-11 only if a decision needs it, and say so.
5. Then the developer builds FR-1 to FR-11, one commit per task. Tester and security tester re-check only the points in review section 5.3. After that slice B starts.

### Open questions / blockers
- None blocks the architect.
- Q13 (People and Invite on mobile now or in M2) → product owner, **before slice B**. Recommendation: now.
- Q7 (10-minute iPhone check) → product owner. Recommendation: yes, after the fix round.
- Q9 (Hindi and Marathi texts) → product owner. Recommendation: after slice B, all at once.
- Which organisation registers for DLT → product owner, before the first real user. Recommendation: the organisation that will send the SMS; start now.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` (five short decisions, about half a day), then `developer` for the fix round |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` with D-1 to D-5 is written, status Rework – architect |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the architect. Please answer Q13 before slice B (People and Invite on mobile: I recommend now). Not blocking: Q7 iPhone check (yes, after the fix round), Q9 Hindi and Marathi texts (after slice B), the organisation for the DLT registration (start now, it takes two to four weeks) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-002 Authentication & roles, slice A fix round** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (sections 3, 4, 5) → `05-security-report.md` (sections 2, 3.3, 3.4) → `02-design.md` (sections 3.1, 5.3, 5.4, 5.7, 6.1, 7, 9 trap 7) → `01-requirements.md` (US-1, US-2, BR-5 to BR-7) → `docs/decisions/ADR-006-login-sessions-and-tokens.md`, `ADR-007-data-access-guards.md` → the latest note in `HANDOFF.md` (manager → architect, 2026-12-11).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. Check before starting: `06-manager-review.md` exists, the plan status is "Rework – architect, then developer (slice A fix round)", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: decide D-1 to D-5 of `06-manager-review.md` section 5.1 → deliver a new section 14 "Fix round" in `02-design.md` with the corrected sections, the amended ADR-006 and ADR-007, and the new rule texts in `01-requirements.md` (marked as proposed), committed and pushed on the feature branch. No product code.
> 5. Focus on: D-1 request id for login codes (SEC-12), D-2 limit for wrong codes per address, default 20 an hour and 60 a day (SEC-13), D-3 reuse window (SEC-16), D-4 allowed lists of the build rules (SEC-15), D-5 corrections (trap 7, settings). Reuse: `AdvisoryLock`, `HmacHasher.addressKey`, `hsp.auth.*` settings. Watch out: never reveal known numbers (AC-1.4); it must work on two devices and after "Send again"; a stranger's code request must not make the person's code useless, so a request id alone is not enough; over the limit a correct code is refused too. Do not plan slice B work, and do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with `plan-check` (status "Rework – developer (slice A fix round)"), `handoff` and your own ▶ START NEXT AGENT block (next: developer for FR-1 to FR-11 of `06-manager-review.md` section 5.2, one commit per task; then tester and security tester for the re-check in section 5.3; then developer for slice B).

---
## 2026-12-11 22:50 — architect → product owner (Q14), then developer
**Feature:** F-002 Authentication & roles, **slice A fix round**  **Stage result:** DONE (the next step waits for one answer)
**Plan status set to:** Rework – developer (slice A fix round)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** the `F-002: design` commit that contains this note, on top of `023b104`  **Pushed:** yes

### What I did
- Decided D-1 to D-5: new section 14 "Fix round" in `02-design.md`, corrected points marked (FR) in sections 3 to 9.
- Amended ADR-006 (reuse window; login codes as a proposal) and ADR-007 (new lists for the build rules).
- `01-requirements.md` 1.2: new texts for AC-1.6, AC-1.8, BR-5, BR-6 and E-10 next to the old ones, marked as proposed. New question Q14.
- Two try-outs in throwaway copies, deleted afterwards: many tabs with and without Web Locks; the new build rules on the 18 cases and on the production classes.
- **Changed against the review:** the reuse limit is 10, not 3, and does not end the session. With 3, a browser without Web Locks would log people out when four tabs open at once. FR-2 and FR-4 grow by 0.25 days each, so the round is 6.75 days.

### Self-verification
- Input items covered: D-1 to D-5, 5 of 5, with all conditions of review section 5.1 (design 14.10). FR-1 to FR-11 checked, changes in 14.8
- Plan check: F-002 in scope ✅, F-001 Done ✅, branch ✅, status → Rework – developer (slice A fix round)
- ⚠️ Not tried: parallel wrong codes at the new limit (same lock as `/auth/otp`; FR-2 must test it). The `server.tomcat.remoteip` behaviour was read in the class file, not run
- ⚠️ **SEC-12 is only partly solved by this round.** Using up the code requests of a number (E-10) stays in F-025
- ⛔ DC-1 to DC-6 and AC-8.9 are open, **not passed**. No product code was changed. Slice B is not started

### Instructions for developer (only after a yes to Q14)
1. Read: design section 14 first, then ADR-006 and ADR-007 ("Amended"), then review section 5.2.
2. Do: record the answer to Q14, then FR-1 to FR-11 in this order, one commit per task. The order matters for the migration numbers V5, V6, V7.
3. Reuse: `AdvisoryLock`, `HmacHasher.addressKey`, `LoginCodeStore` (also for `login_failure`), `AuthCleanupJob`, `StartupSettingsGuard`, `GuardRails`, `useLoginFlow`, `safeReturnPath`, the `knownGap_` tests as acceptance checks.
4. Watch out for: the seven new traps in 14.8. The most expensive one: all integration tests log in from `127.0.0.1` and would reach the limit of 20 wrong codes together.
5. Then: tester and security tester re-check only the points of review section 5.3. After that slice B starts.

### Open questions / blockers
- **Q14 (two changed login rules) → product owner. Blocks the developer.** Recommendation: yes to both.
- Q13 (People and Invite on mobile now or in M2) → product owner, before slice B. Recommendation: now.
- Q7, Q9 and the organisation for DLT → product owner, not blocking now.
- For the Manager, at the next review: the fix round is 6.75 instead of 6.25 days. For F-025: a short mark in the SMS that also shows on the code screen would help people who get several codes.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (one yes or no), then `developer` for the fix round |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ❌ No: the developer waits for **your answer to Q14**. Everything else is ready: design section 14 is written, status Rework – developer (slice A fix round) |
| **Command** | Answer first. After that, run: `/next-step F-002` (→ `developer`), with your answer in the message |
| **Waiting on you** | **Q14** (below). Not blocking now: Q13 (before slice B), Q7, Q9, the organisation for the DLT registration |

**Q14, yes or no: may we change two login rules?**
1. **A code works only on the screen where it was asked for, and a newer code no longer cancels it.** Today a stranger who knows a resident's number can make that resident's code useless. For residents: with two devices open, each device needs its own code.
2. **After 20 wrong codes in an hour (60 in a day) from one internet connection, nobody on that connection can log in with a code until the waiting time is over.** Today somebody can guess codes for many residents without a limit per connection. For residents: rarely, they wait because of somebody else on the same Wi-Fi; mobile data works at once, and people already logged in notice nothing.

**My recommendation: yes.** If you say no to one of them, run the `architect` again instead of the developer. Also with yes, a stranger can still block new logins of a number for up to 24 hours by asking for codes. That is planned with the real SMS (F-025), before the first real user.

**Copy-paste prompt (write your answer into point 3):**
> Use the **developer** agent for **F-002 Authentication & roles, slice A fix round** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` (section 5.2) → `02-design.md` (section 14, then the points marked (FR) in sections 3 to 9) → `01-requirements.md` (AC-1.4 to 1.9, AC-2.2, 2.3, 2.6, BR-5, BR-6, Q14) → `docs/decisions/ADR-006-login-sessions-and-tokens.md`, `ADR-007-data-access-guards.md` (sections "Amended") → `05-security-report.md` (sections 2, 3.3, 3.4) → the latest note in `HANDOFF.md` (architect → product owner / developer, 2026-12-11).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`). Never commit to `housing_society_1`.
> 3. The product owner's answer to Q14 is: **[write yes or no here]**. Check before starting: the answer is yes, section 14 of `02-design.md` exists, the plan status is "Rework – developer (slice A fix round)", the working tree is clean. If any is false, or no answer is written here, stop and report BLOCKED.
> 4. Your task: record the answer word for word in Q14 of `01-requirements.md` and mark the proposed rule texts as accepted, then build **FR-1 to FR-11** in this order → deliver the code, the tests and a section "Fix round" in `03-dev-notes.md`, one commit per task, pushed on the feature branch.
> 5. Focus on: SEC-12 to SEC-20, F-002/BUG-1, F-002/BUG-2 only. The acceptance checks are in review section 5.2, **changed by design section 14.8** (FR-4: 10 uses, not 3; 429 does not end the session). New migrations V5 (FR-2), V6 (FR-4), V7 (FR-5); never edit V1 to V4. Reuse: `AdvisoryLock`, `HmacHasher`, `LoginCodeStore`, `AuthCleanupJob`, `StartupSettingsGuard`, `GuardRails`, `useLoginFlow`, `safeReturnPath`, `describeError`, the `knownGap_` tests in `LoginSecurityIT`. Watch out: over the limit a right code is refused too; compare a typed code with one code only; never throw inside the login transaction; all integration tests log in from `127.0.0.1` and would reach the new limit together; the answers must not show which numbers are known. Do not start slice B, and do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with all tests green locally and in CI, `plan-check` (status "Dev done (slice A fix round)"), `handoff` and your own ▶ START NEXT AGENT block (next: tester, then security tester, for the re-check of review section 5.3 only; then developer for slice B).

---
## 2026-12-12 · developer · F-002 slice A fix round (FR-1 to FR-11) → tester

**Status: Dev done (slice A fix round).** Slice B is not started. DC-1 to DC-6 and AC-8.9 are NOT passed. Branch `feature/F-002-authentication-roles`, last code commit `ab95d4e`, CI run `48848639398` green. Details and the table FR-1 to FR-11 with evidence: `03-dev-notes.md` section 11 (also "iPhone check").

### What was done
All eleven fixes, one commit each (FR-4 and FR-5 share one commit, a9c87f7): `codeRequestId` and the hint (FR-1), wrong codes per address with V5 (FR-2), complete build rules with 19 bad examples (FR-3), reuse limit 10 uses with V6 (FR-4), audit log truncate trigger V7 and tokens need `exp` (FR-5), start-up guard and `remoteip` run (FR-6), CSP matcher and return path (FR-7), one waiting-time formatter and the new text (FR-8), mobile wanted page (FR-9), browser tests on a new database, seed files and `fixround.spec.ts` (FR-10), notes, registry, plan (FR-11). The four `knownGap_` tests of `LoginSecurityIT` were turned round, not deleted.

### Results
Backend verify: unit 136, integration 219, 0 failed. Shared 170, web 52, mobile 46 tests; lint, format, typecheck, `next build`, `expo export` clean. Browser tests: 24 of 24 on a new empty database (`hsp_f002_fix2`), only `web/README.md` followed. My three scratch databases (`hsp_f002_fix`, `hsp_f002_fix2`, plus the older ones) can be dropped. `hsp` is still at V1. All processes I started (ports 3000 and 8080) are stopped.

### How to run
`web/README.md` (browser tests), `03-dev-notes.md` section 3 and section 11. Test people (invented): admin `9000000101`, resident `9000000102`, "QA Person 201" to "206" `9000000201` to `9000000206`; all created by the seed files in `web/e2e`.

### What I am least sure about (look here first)
1. **Timing and parallel tests:** the 40-parallel-wrong-codes test (`WrongCodeLimitIT`) and tests that depend on a shared audit log. CI found one order dependency (fixed in `ab95d4e`); there may be others. Run the backend tests twice, in another order if you can.
2. **`remoteip`:** I only ran it from loopback; a request from a non-internal address behind a proxy is untried.
3. **Mobile wanted page (FR-9):** proven in jest with real navigation guards only; the detection of "asked for at the start without a session" uses the path at that moment. Not on a phone.
4. **Client wait on 429 (FR-4):** the shared session waits `retryAfterSeconds` (limited to 1 to 5 s) and renews once more; a second 429 gives "unreachable", never a sign-out. Try a very slow network and two tabs.
5. In tests for unregistered numbers the wrong code is wrong with probability 1 minus 1e-6.

### Deviations / open
FR-4 and FR-5 in one commit; extra browser spec and QA seed file (see notes). Questions: none open for the product owner except the optional iPhone check (Q7, steps in the notes). Q13, Q9 and the DLT organisation are answered and recorded. For the Tester: check review section 5.2 as changed by design 14.8. For the Security Tester afterwards: only review section 5.3.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (then `security-tester` for a re-check of review section 5.3 only, then `developer` for slice B) |
| **Feature** | F-002 Authentication & roles, slice A fix round, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (last code commit `ab95d4e`, CI run `48848639398` green) |
| **Ready to start?** | ✅ Yes. Input exists: `03-dev-notes.md` section 11, this note, code and tests on the branch |
| **Command** | `/next-step F-002` (→ `tester`) |
| **Waiting on you** | Nothing blocks. Optional: the iPhone check (Q7), steps in `03-dev-notes.md` section 11 "iPhone check" |

**Copy-paste prompt:**
> Use the **tester** agent for **F-002 Authentication & roles, slice A fix round** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md`, `06-manager-review.md` (sections 5.2 and 5.3), `02-design.md` section 14 (especially 14.8: FR-4 means 10 uses and a 429 does not end the session), `03-dev-notes.md` section 11 and the last note in `HANDOFF.md`.
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`. Never use the database `hsp`; use your own new database. Stop only processes you started.
> 3. Task: re-test the fix round FR-1 to FR-11 against review section 5.2 (changed by design 14.8) and the acceptance criteria they touch (AC-1.4 to 1.9, AC-2.2 to 2.5, AC-8.x). Run the backend tests at least twice (parallel timing; one order dependency was found by CI), the web tests, and the whole Playwright suite on a newly created database following only `web/README.md`. Try the spots the developer is least sure about (notes of the handoff: parallel timing, `remoteip`, mobile wanted page, client wait on 429). Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 4. Write the result into `04-test-report.md` (a new section for the fix round), list defects with ids, run `plan-check`, append your handoff note to `HANDOFF.md` and end with your own ▶ START NEXT AGENT block (next: `security-tester` for review section 5.3 only if there are no open defects, else `developer`).

---
## 2026-12-12 · tester → developer (then security-tester) · F-002 slice A fix round, round 2
**Feature:** F-002 Authentication & roles (slice A fix round)  **Stage result:** DONE WITH ISSUES (PASS WITH MINOR ISSUES, one Minor defect open)
**Plan status set to:** Testing done (slice A fix round), one Minor defect open
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see `git log -1` (the commit "F-002: test — fix round re-test"; its CI run id is in the reply and in the plan note)  **Pushed:** yes

### What I did
- Re-tested FR-1 to FR-11 against review 5.2 as changed by design 14.8, and AC-1.4 to 1.9, 2.2, 2.3, 2.6, 8.3, plus one regression run. Section "Round 2" of `04-test-report.md`.
- Backend `verify` three times (default, reversed order, default): 136 unit + 219 integration, 0 failures each time. `pnpm test`: shared 188 (+1 expected failure), web 52, mobile 55; lint, format, typecheck clean.
- Playwright, whole suite on a NEW database from the README steps, twice in a row: 43 of 43 each time (8 + 13 + 3 + my 19).
- Tried the developer's weak spots: stranger and two-device cases with real browsers, the wrong-code limit for an honest person (right code refused, other address works, spoofed headers ignored, 60 parallel calls → exactly 20 counted), waiting-time edge values on web and mobile (jest), the 10-use limit on the renewal token, the built jar without a code sender (AC-8.3).
- Found **F-002/BUG-3 (Minor)**: web does not renew again after a 429 because `navigator.locks` passes the Lock object into `renewOnce(afterRateLimit)`.
- New tests: `web/e2e/fixround-tester.spec.ts` (19), `packages/shared/format/wait.edges.test.ts`, `packages/shared/auth/session.weblock429.test.ts` (`it.fails`), 9 tests at the end of `mobile/src/components/auth/LoginScreen.test.tsx`, 2 screenshots.

### Self-verification
- Items covered: all AC groups named by the Manager (review 5.3) and by the task: see the table R2.2. ⚠️ mobile parts (AC-2.3, 2.4, 2.5 on mobile) are "jest only, no phone". ❌ F-002/BUG-3. DC-1 to DC-6 and AC-8.9 not tested and not marked.
- BUG-1 closed. BUG-2: web ✅, mobile ⚠️ tests only.

### Instructions for developer
1. Read: `04-test-report.md` (Round 2, F-002/BUG-3, R2.7).
2. Do: fix F-002/BUG-3 only (call `renewOnce()` without argument inside the lock), then remove the two markers (`it.fails` in `session.weblock429.test.ts`, `test.fail` in `fixround-tester.spec.ts`). Run all tests, push, CI green.
3. Reuse: `browserLikeLock` in the new unit test.
4. Watch out: my Playwright spec needs a NEW database name (README); `hsp_f002_dev` and `hsp_f002_web` exist; never `hsp`. O-1 to O-8 are observations for the product owner and the Manager, not for the developer (O-4 may be noted).

### Open questions / blockers
- None blocking. For the Manager: BUG-3 is Minor because it needs more than 10 uses of one token and nobody is logged out. For the product owner: O-1 ("about 2 hours" for 91 minutes) and the iPhone check later.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (fix F-002/BUG-3 only), then `security-tester` for review section 5.3 |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` has the round 2 section (PASS WITH MINOR ISSUES, no Critical or Major defect, one open Minor defect F-002/BUG-3), my tests are committed and pushed |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks. Not blocking: the iPhone check (Q7, `03-dev-notes.md` section 11), AC-8.9 (timed run or your word that it stays open), Q9 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles, slice A fix round, defect F-002/BUG-3 only** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (section "Round 2", defect F-002/BUG-3 and R2.7 observations) → `02-design.md` section 14.4 point 5 → the latest note in `HANDOFF.md` (tester → developer, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`.
> 3. Check before starting: the status in `docs/PROJECT_PLAN.md` is "Testing done (slice A fix round), one Minor defect open". Docker Desktop is running. If either is false, stop and report BLOCKED.
> 4. Your task: fix F-002/BUG-3. In `packages/shared/auth/session.ts` the function `renewOnce(afterRateLimit = false)` is handed to `options.lock(...)`, and the web lock `navigator.locks.request(name, work)` calls `work(lock)` with the Lock object as first argument, so `afterRateLimit` is truthy on the web and the wait and second renewal after a 429 never happen. Make the lock call `renewOnce()` without an argument (and keep the mobile path as is). Then remove the two proof markers: `it.fails` in `packages/shared/auth/session.weblock429.test.ts` (make it a normal `it`) and `test.fail(...)` in the first test of the last block of `web/e2e/fixround-tester.spec.ts`. Do not weaken any other test.
> 5. Focus on: only BUG-3. Run `pnpm test`, `pnpm lint`, `pnpm format:check`, `pnpm typecheck`, and the browser test `fixround-tester` (README steps on a NEW database name; `hsp_f002_web` and `hsp_f002_dev` exist; never use `hsp`). Add a line to `03-dev-notes.md` and the registry if needed. Commit `F-002: dev — BUG-3 ...`, push, wait for CI green. Reuse: the `browserLikeLock` helper in the new unit test. Watch out: the observation O-4 (mobile retry uses the same token) is only to be noted, not fixed, unless you see a simple correct way.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `security-tester`, review section 5.3 only: SEC-12 to SEC-20, round 2 of `05-security-report.md`).

---
## 2026-12-12 · developer → security-tester · F-002 slice A fix round, BUG-3
**Stage result:** DONE. F-002/BUG-3 fixed (`options.lock(() => renewOnce())`), both proof markers removed. Plan status: Dev done (slice A fix round, BUG-3 fixed; security re-check of 5.3 pending). Details: `03-dev-notes.md` section 12.
**Checks:** `pnpm test` all green (shared 189, web 52, mobile 55), lint, format, typecheck clean; browser tests 43 of 43 on a new database (dropped). Backend not touched.
**Open:** O-4 only noted (mobile retry uses same token). DC-1 to DC-6, AC-8.9 not passed.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (review section 5.3 only: SEC-12 to SEC-20, round 2 of `05-security-report.md`) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` |
| **Ready to start?** | ✅ Yes (once CI is green on the BUG-3 commit, run id in the reply) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks. iPhone check (Q7) and AC-8.9 stay open |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-002 Authentication & roles, slice A fix round, re-check of review section 5.3 only** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md`, `06-manager-review.md` section 5.3, `02-design.md` section 14, `04-test-report.md` (Round 2), `03-dev-notes.md` sections 11 and 12, the last note in `HANDOFF.md`.
> 2. Work on branch `feature/F-002-authentication-roles` (working tree must be clean). Never commit to `housing_society_1`. Never use database `hsp`; use your own new database. Stop only processes you started.
> 3. Task: re-check SEC-12 to SEC-20 and write round 2 into `05-security-report.md` with ids for any finding. Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 4. Run `plan-check`, append your handoff note to `HANDOFF.md`, end with your own ▶ START NEXT AGENT block (next: `manager` for the sign-off of the fix round, or `developer` if findings are open).

---
## 2026-12-12 08:45 — security-tester → developer (then security-tester, then manager)
**Feature:** F-002 Authentication & roles (slice A fix round, re-check of review section 5.3)  **Stage result:** DONE WITH ISSUES (PASS WITH RISKS: no Critical or High; SEC-22 Medium and SEC-23 Low open)
**Plan status set to:** Rework – developer (SEC-22 before slice B; slice A fix round re-checked)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** `cc2423c` F-002: security — round 2 re-check of SEC-12 to SEC-20 (CI run `48922448991` green, backend and frontend; the next commit adds only this run id)  **Pushed:** yes

### What I did
- Re-ran the attack of every finding SEC-12 to SEC-20 myself against the jar of `bd0ce16` (local profile, own database `hsp_f002_sec2` with 40 invented residents, dropped at the end), the production web build in Chrome, and strict starts of the jar; results per finding in `05-security-report.md` section "Round 2", R2.1 (Ran / Test / Read and Closed / Partly).
- SEC-13, 15 to 20 closed. SEC-12 closed for the round-1 attack (stranger without the id cannot touch the person's code; ids not in logs, audit, addresses, storage), **E-10 stays open (F-025)**. SEC-14 setting closed; **B-004 must also refuse `internal-proxies`/`trusted-proxies` that match everything** (with `native`, 30 wrong codes with invented `X-Forwarded-For` from one loopback source were all counted, none refused).
- 22 new bad examples in a temporary copy of the backend: 21 pass `GuardRails`; minus reflection (declared limit) and `delete Person` (caught by `ArchitectureRulesTest`) → **SEC-22 (Medium), 19 gaps**. **SEC-23 (Low):** one session writes about one `SESSION_RENEWED_AGAIN` row per request (300 requests → 270 rows).
- New tests: `GuardRailKnownGapsTest` (19 `knownGap_` cases) with `knowngaps/Round2Examples.java` and `people/knowngaps/Round2PeopleExamples.java`; `auth/SecurityRound2IT.java` (SEC-23 `knownGap_`, SEC-12 protection). Full `./mvnw.cmd -B verify`: 155 unit + 221 integration, 0 failures.
- Plan: F-002 status and notes updated, one risk row added (SEC-22, and the B-004 addition).

### Self-verification
- Input items covered: 9 / 9 findings (SEC-12 to SEC-20) and the 10 focus points of the task: table R2.7 of `05-security-report.md`.
- ⚠️ SEC-12 partly (E-10, F-025), SEC-14 partly (B-004). Not tried: a non-private source address behind a real proxy. DC-1 to DC-6 and AC-8.9 not passed.

### Instructions for developer
1. Read: `05-security-report.md` "Round 2" (R2.2, R2.4) → ADR-007 "Amended" → `GuardRails.java` → the known-gap tests and examples named above → this note.
2. Do: make the 19 SEC-22 examples fail the build without catching production classes; move each caught one to `com.hsp.badexamples` (G14 to `com.hsp.people.badexamples`) with a failing-rule test in `GuardRailBadExamplesTest`, and take it out of `GuardRailKnownGapsTest`. G11 and G12 may go into ADR-007 "Limits" instead, if the architect agrees. SEC-23 optional: cap the reuse audit rows, then turn `SecurityRound2IT.knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal` round. Update ADR-007, the registry, `03-dev-notes.md`.
3. Reuse: `GuardRails` structure, `GuardRailBadExamplesTest` pattern (one example per case).
4. Watch out for: `ArchitectureRulesTest` also checks test classes; examples must never be created by Spring (no `@Entity`, no `@Component`, `@NoRepositoryBean`); run the full `./mvnw.cmd -B verify`; never the database `hsp`.

### Open questions / blockers
- Whether SEC-22 must be fixed before slice B → for the Manager (my recommendation: yes, same reason as SEC-15). Nothing blocks the developer.
- O-4 (mobile retry with the same stored token): no security weakness, fails closed; may end a session as `REUSED` with a false theft signal → design decision for the architect/Manager, not urgent.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (fix SEC-22 before slice B; SEC-23 optional), then `security-tester` (re-check SEC-22 and SEC-23 only), then `developer` for slice B |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` has round 2 (PASS WITH RISKS, no Critical or High, SEC-22 Medium and SEC-23 Low open), the `knownGap_` tests are committed and pushed, CI green on my commit `cc2423c` (run `48922448991`), plan status "Rework – developer (SEC-22 before slice B; slice A fix round re-checked)" |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the developer. If you or the Manager prefer to accept SEC-22 and start slice B, say so; my recommendation is to fix it first (same reason as SEC-15). Still open, not blocking: E-10 with real SMS (F-025), the iPhone check (Q7), AC-8.9, Q9 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles, slice A fix round, security findings SEC-22 (and SEC-23 if small)** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` section "Round 2" (R2.2 SEC-22 and SEC-23, R2.4) → `docs/decisions/ADR-007-data-access-guards.md` (section "Amended") → `backend/src/test/java/com/hsp/GuardRails.java` → `backend/src/test/java/com/hsp/GuardRailKnownGapsTest.java`, `backend/src/test/java/com/hsp/knowngaps/Round2Examples.java`, `backend/src/test/java/com/hsp/people/knowngaps/Round2PeopleExamples.java`, `backend/src/test/java/com/hsp/auth/SecurityRound2IT.java` → the latest note in `HANDOFF.md` (security-tester → developer, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`. Never use the database `hsp`; use your own new database for any run.
> 3. Check before starting: `05-security-report.md` has the section "Round 2", the plan status of F-002 is "Rework – developer (SEC-22 before slice B; slice A fix round re-checked)", CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: extend `GuardRails` so that the 19 examples of SEC-22 fail the build, while all production classes still pass → for each caught example move it to `com.hsp.badexamples` (or `com.hsp.people.badexamples` for G14) with a test in `GuardRailBadExamplesTest` that expects the failure, and remove it from `GuardRailKnownGapsTest` (delete the known-gap files when the list is empty). Fix list in R2.2: nested, container and composed annotations (`@NamedNativeQueries`, `@JoinColumnOrFormula`, meta-annotated `@Query(nativeQuery = true)`), forbid `@SQLDeleteAll`, `@SQLOrder`, `@View`, `@Filter`, `@FilterDef`, `@Procedure`, `@NamedStoredProcedureQuery`; read `@NamedQuery` texts; Person/Society pattern also for `insert into` and a comma without a space; forbid `function(` and `sql(` in query texts and `queryRewriter` outside a list; find the domain type of a repository whatever the order of the generics; forbid `HttpServlet`, `@WebServlet`, the old `Controller` and `HttpRequestHandler` in production code. G11 (query rewriter) and G12 (implicit polymorphism) may instead be written into ADR-007 "Limits" if the architect agrees; say which you chose. SEC-23 (Low, optional in this round): cap the `SESSION_RENEWED_AGAIN` rows per token or per session, then turn `SecurityRound2IT.knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal` round. Update ADR-007 "Amended" (lists), the registry, `03-dev-notes.md` (new section), commit `F-002: dev — SEC-22 ...`, push, CI green.
> 5. Focus on: SEC-22 only (and SEC-23 if you do it). Reuse: the structure of `GuardRails` and `GuardRailBadExamplesTest` (one bad example per case). Watch out: examples in test sources are seen by `ArchitectureRulesTest` (it includes test classes) and must never be created by Spring (no `@Entity`, no `@Component`, `@NoRepositoryBean`); a new rule must not catch production classes (run `GuardRailRulesTest`); run the whole backend `./mvnw.cmd -B verify` (Git Bash: `./mvnw` does not work). Do not mark DC-1 to DC-6 or AC-8.9 as passed. Slice B does not start in this task.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `security-tester`, re-check of SEC-22 and SEC-23 only).

---
## 2026-12-12 · developer → security-tester · F-002 slice A, SEC-22 and SEC-23 fix
**Done:** SEC-22 (all 19 cases caught by the build, none moved to "Limits") and SEC-23 (cap). Details: `03-dev-notes.md` section 13; ADR-007 "Amended 2026-12-12 (SEC-22)".
**Build:** `./mvnw.cmd -B verify` green: 158 unit, 221 integration, 0 failed. `GuardRailRulesTest` 15/15 on production, `GuardRailBadExamplesTest` 43/43 (19 new `sec22_` cases), new control `GuardRailGoodExamplesTest`.
**Where:** `GuardRails.java` (new rules `NO_OTHER_ENDPOINT_TYPES`, `QUERY_TEXTS_ARE_PLAIN_ENTITY_QUERIES`; `expand` reads nested, container and composed annotations), examples in `com.hsp.badexamples` and `com.hsp.people.badexamples`. SEC-23: V8, `SessionStore.claimReuseAuditRow`, `SessionService.recordReuse`, `SecurityRound2IT.oneSessionWritesAtMostTwentyReuseRowsAnHourButEveryRenewalWorks`.

### Instructions for security-tester
1. Re-check **only SEC-22 and SEC-23**. Repeat your 22 examples (your temporary copy outside the repository) against the new `GuardRails`; every one that is not reflection must fail the build; try new variants of each case (other order of attributes, container written by hand, composed annotation of a composed annotation, `@NamedQuery` from Hibernate, upper/lower case, line breaks and tabs in query texts, a function name in capitals, `Person` after a comment in the text, a text from a constant, a repository two levels deep, `JpaRepository` instead of `Repository`).
2. SEC-23: from one session, renew many times (10 uses per token, take a new token, repeat), also with 20 tabs: nobody must be refused or logged out because of the cap, the first reuse must be a row, at most 20 rows an hour per session, and one more hour later again.
3. Confirm or reject the two points in `03-dev-notes.md` section 13 "Deviations": (1) every unlisted name before a bracket in a query text is refused (wider than the report); (2) G11 and G12 are fixed by rules, not listed as limits.
4. Do not mark DC-1 to DC-6 or AC-8.9 as passed. Slice B does not start before your re-check and the Manager's decision.

### Least sure about
- The query-text rules read texts, not JPQL; a legal query that the function list does not know will be refused when slice B writes its first `@Query` (one line in `QUERY_WORDS_BEFORE_BRACKET` and a review).
- Whether Hibernate 7 really passes unknown function names on; I closed it on the safe side without running it.
- Annotation meta-reading depends on ArchUnit finding the annotation type on the classpath; tested for a composed annotation in the same module only.

### Open questions / blockers
None for the next step. Still open, not blocking: E-10 (F-025), the iPhone check (Q7), AC-8.9, Q9, O-4.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (re-check of SEC-22 and SEC-23 only), then the Manager decides on slice B |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: code, tests, ADR-007, registry and notes are committed and pushed; CI green on `0bf7b5b` (run `48924288835`); local `./mvnw.cmd -B verify` green (158 unit, 221 integration) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks. Two points are for the security tester and the Manager to confirm (notes section 13, "Deviations": unlisted function names refused; G11 and G12 fixed by rules, not listed as limits). Still open, not blocking: E-10 (F-025), iPhone check (Q7), AC-8.9, Q9, O-4 |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-002 Authentication & roles, re-check of SEC-22 and SEC-23 only** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `03-dev-notes.md` section 13 → `docs/decisions/ADR-007-data-access-guards.md` (section "Amended 2026-12-12 (SEC-22)") → `backend/src/test/java/com/hsp/GuardRails.java`, `GuardRailBadExamplesTest.java` (cases `sec22_`), `GuardRailGoodExamplesTest.java` → `backend/src/test/java/com/hsp/auth/SecurityRound2IT.java` → the latest note in `HANDOFF.md` (developer → security-tester, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (working tree must be clean). Never commit to `housing_society_1`. Never use the database `hsp`; use your own new database.
> 3. Check before starting: CI is green on the last commit (run `48924288835` on `0bf7b5b`); plan status of F-002 is "Rework – security re-check of SEC-22 and SEC-23". If not, stop and report BLOCKED.
> 4. Your task: (a) repeat your 22 examples of round 2 against the new rules (all except reflection must fail the build) and try new variants of each case; (b) check that the rules do not stop ordinary queries (`GuardRailGoodExamplesTest`) in a way that would block slice B; (c) SEC-23: from one session renew many times, also with many tabs: nobody refused or logged out because of the cap, first reuse recorded, at most 20 rows an hour per session; (d) confirm or reject the two points in notes section 13 "Deviations". Write the result as "Round 3" in `05-security-report.md`.
> 5. Focus on SEC-22 and SEC-23 only. Do not mark DC-1 to DC-6 or AC-8.9 as passed. Slice B does not start in this task.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: Manager decision, then developer for slice B).

---
## 2026-12-12 09:35 — security-tester → manager (then developer for slice B)
**Feature:** F-002 Authentication & roles (re-check of SEC-22 and SEC-23, round 3)  **Stage result:** DONE WITH ISSUES (PASS WITH RISKS: no Critical or High; SEC-22 and SEC-23 closed; new SEC-24 Medium, SEC-25 Low)
**Plan status set to:** Security done (round 3, re-check of SEC-22 and SEC-23, 2026-12-12; Manager decides on SEC-24, then slice B)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** `ec82922` F-002: security — round 3 re-check of SEC-22 and SEC-23 (CI run `48928791207` green, backend and frontend; the next commit adds only this run id)  **Pushed:** yes

### What I did
- SEC-22: ran my 22 round-2 examples against the new `GuardRails` (each alone, every rule, temporary copy outside the repository): **21 of 21 non-reflection examples fail the build**; reflection stays a declared limit. 38 new variants: 21 caught, **17 pass, plus 2 resource forms** (`META-INF/orm.xml`, `jpa-named-queries.properties`) → **SEC-24 (Medium)**; the important forms Ran against Hibernate 7.4.15 / Spring Data (composed `@Query` with `@AliasFor` read 3 people of all societies, `'#{'` and `"'"` tricks ran `set_config`, an `AbstractController` bean answered 200 to a resident without a permission rule).
- Deviation 1 proven: Hibernate 7 passes an unknown function name (`set_config(...)`) to PostgreSQL. But 10 of 45 ordinary slice-B queries are refused by the list (`year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id`). All four deviations confirmed (report R3.4).
- SEC-23 against the jar of `c002f7f` on my own database: 300 mobile renewals and 225 web renewals with 9 tabs, all 200; first reuse is row 1; 20 rows per session, 1 `capped`; next hour records again; 20 tabs at once give 10 × 429 from the old 10-use limit, not the cap; a theft cannot hide (late reuse → `SESSION_REUSED`, session ended). **Closed.** SEC-25 (Low): the cap is per session, a person can hold many sessions.
- V8 only adds two columns; V1 to V7 unchanged; `hsp` still V1; `hsp_f002_sec3` dropped.
- New tests: `GuardRailRound3KnownGapsTest` (17 `knownGap_`) with `knowngaps/Round3Examples.java` and `people/knowngaps/Round3PeopleExamples.java`; `HibernateQueryFactsIT` (3); `auth/SecurityRound3IT` (1). Full `./mvnw.cmd -B verify`: 175 unit + 225 integration, 0 failures.

### Self-verification
- Input items covered: 4 / 4 task points (a to d) and the F-024 rating: table R3.9 of `05-security-report.md`.
- ⚠️ (b) partial: `GoodQueries` passes, but the list blocks 10 of 45 ordinary slice-B queries (fix: longer list, R3.4). Read only (not run): `@Generated(sql)`, `@HQLSelect`, `StatementInspector`, `cb.function`, `JpaSort.unsafe`. DC-1 to DC-6 and AC-8.9 not passed.

### Instructions for manager
1. Read: `05-security-report.md` "Round 3" (R3.0, R3.2, R3.3, R3.4, R3.5) → `03-dev-notes.md` section 13 → ADR-007 "Amended 2026-12-12 (SEC-22)" → this note.
2. Do: decide SEC-24: (A, recommended) the developer does the short fix of R3.2 points 1 to 3 plus the longer function list of R3.4 as the first task of slice B, proven by bad examples, no new security round, the rest to ADR-007 "Limits"; or (B) accept it as a risk. Decide where SEC-25 goes (B-004 or F-010). Record it, then hand off to the developer for slice B (T-13 to T-19).
3. Reuse: the `knownGap_` → `badexamples` pattern (`GuardRailRound3KnownGapsTest`, `GuardRailBadExamplesTest`).
4. Watch out for: F-024 does not cover `Person`/`Society`, and any SQL that calls `set_config` can switch the RLS society; the architect of F-024 should decide how that is prevented or detected (R3.5).

### Open questions / blockers
- SEC-24 handling (A or B) → for the Manager and the product owner. Nothing else blocks.
- Still open, not blocking: E-10 (F-025), iPhone check (Q7), AC-8.9, Q9, O-4, SEC-25.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (decide how SEC-24 is handled before slice B), then `developer` for slice B "people" (T-13 to T-19), starting with the short SEC-24 fix if the Manager agrees |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` has "Round 3" (PASS WITH RISKS, no Critical or High; SEC-22 and SEC-23 closed; new SEC-24 Medium and SEC-25 Low), my tests are committed and pushed, CI green on my commit `ec82922` (run `48928791207`), plan status "Security done (round 3 …)" |
| **Command** | `/next-step F-002` |
| **Waiting on you** | One decision, for you and the Manager: (A, my recommendation) the developer does the short SEC-24 fix of report R3.2 (ordinary group, cheap normalisation, longer function list; about half a day) as the first task of slice B, with no further security round for it, and the rest goes to ADR-007 "Limits"; or (B) accept SEC-24 as a risk and start slice B directly, relying on review and F-024. Still open, not blocking: E-10 (F-025), iPhone check (Q7), AC-8.9, Q9, O-4, SEC-25 (B-004 or F-010) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-002 Authentication & roles, decision after security round 3 (SEC-22, SEC-23 re-check)** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` section "Round 3" (R3.0 verdict, R3.2 SEC-24, R3.3 SEC-23/SEC-25, R3.4 deviations, R3.5 advice) → `03-dev-notes.md` section 13 → `docs/decisions/ADR-007-data-access-guards.md` (section "Amended 2026-12-12 (SEC-22)") → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has the section "Round 3"; plan status of F-002 starts with "Security done (round 3"; CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: decide how SEC-24 (Medium) is handled before slice B: (A) the developer first does the short fix of R3.2 points 1 to 3 plus the longer function list of R3.4 row 1, as the first task of slice B, verified by the developer's own bad examples, no new security round; the rest named in ADR-007 "Limits"; or (B) accept SEC-24 as a risk for slice B. Also confirm the four deviations of the developer (R3.4: all confirmed by the security tester) and where SEC-25 (Low) goes (B-004 or F-010). Record the decision in `06-manager-review.md` and `docs/PROJECT_PLAN.md` (status, risk row), then hand off to the developer for slice B "people" (T-13 to T-19).
> 5. Focus on: SEC-24 and SEC-25 decision only; SEC-22 and SEC-23 are closed. Do not mark DC-1 to DC-6 or AC-8.9 as passed. Do not mark F-002 Done: slice B is not built.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer`, slice B, starting with the SEC-24 fix if decided).

---
## 2026-12-12 11:50 — manager → developer
**Feature:** F-002 Authentication & roles (decision after security round 3; start of slice B)  **Stage result:** DONE (security round 3 APPROVED; SEC-24 option A; SEC-25 into B-004)
**Plan status set to:** Design done (slice B next: developer, S24-1 then T-13 to T-19; slice A security round 3 approved by the Manager 2026-12-12)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see the commit `F-002: manager — decision after security round 3 (SEC-24 option A, SEC-25 to B-004)`  **Pushed:** yes

### What I did
- Verified security round 3 and wrote `06-manager-review.md` "Round 2": **APPROVED**, no Critical or High; SEC-22 and SEC-23 closed; the developer's four deviations confirmed.
- Re-ran the guard-rail tests myself: `GuardRailBadExamplesTest` 43/43, `GuardRailRulesTest` 15/15, `GuardRailGoodExamplesTest` 1/1, `GuardRailRound3KnownGapsTest` 17/17, `ArchitectureRulesTest` 7/7. CI on `83f095a` green (run `48938111379`).
- Recorded the product owner's choices: **SEC-24 option A** (short fix S24-1 as the first task of slice B, no further hunting round, rest to ADR-007 "Limits" written by the developer); **SEC-25 into B-004** (default fix: 60 audit rows per person and hour over all sessions).
- `PROJECT_PLAN.md`: F-002 status; B-011 planned (Phase 0, F-002 slice B, S24-1); B-004 planned (Phase 1, before the first deployment, at the latest with F-025) with SEC-25; F-024 row carries the R3.5 design question (`Person`/`Society` not under RLS, `set_config` can switch `hsp.society_id`); round-3 risk row decided; new risk row (B-001, B-002 have no planned phase); status log row.

### Self-verification
- Input items covered: 6 / 6 task points (verdict, SEC-24, SEC-25, B-011 date, status log, developer handoff) and the four carried points (a) to (d): `06-manager-review.md` round 2, sections 3 to 6.
- ⚠️ Not done by me: the "10 of 45" queries and the database runs of K01, K02, K08, R1, R2, K14 (they ran only in a deleted copy); S24-1 steps 1 and 3 make them provable in the repo. DC-1 to DC-6 and AC-8.9 not passed.

### Instructions for developer
1. Read: `06-manager-review.md` "Round 2" (sections 4 and 5) → `05-security-report.md` R3.2 and R3.4 → ADR-007 (both "Amended" sections) → `backend/src/test/java/com/hsp/GuardRails.java` → `GuardRailRound3KnownGapsTest.java`, `knowngaps/Round3Examples.java`, `people/knowngaps/Round3PeopleExamples.java`, `goodexamples/GoodQueries.java` → `02-design.md` section 9 (T-13 to T-19) and sections 3.3, 5.5, 6.
2. Do, in order:
   - **S24-1 (first, about half a day; stop at 1 day and report):** (1) extend `QUERY_WORDS_BEFORE_BRACKET` with Hibernate's standard functions (list in review section 5 step 1) and **prove it in the repo** with good examples using `year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id` plus a people list with search and role filter; (2) ordinary group K01 to K04, K11, K13 to K17; (3) a resource check for `META-INF/orm.xml`, `*.orm.xml`, `*.hbm.xml`, `META-INF/jpa-named-queries.properties` and the three settings, **with its own failing example** (R1 and R2 have no known-gap test today); (4) cheap normalisation K05 to K09; (5) move each caught case from the known-gap files to `com.hsp.badexamples` (K17 to `com.hsp.people.badexamples`) with a failing-rule test; (6) ADR-007 "Amended 2026-12-12 (SEC-24)" with the rules and the "Limits" (at least reflection, run-time text, `JpaSort.unsafe`, any form not fixed); registry; `03-dev-notes.md` section 14. Commit `F-002: dev — S24-1 SEC-24 guard rules`, push, CI green.
   - **Then T-13 to T-19** as in `02-design.md` section 9, one commit per task. Product-owner decisions that apply: Q13 People and Invite on mobile now (T-18); Q14 new login rules (already built in slice A); Q9 Hindi and Marathi texts after slice B (English keys now).
3. Reuse: the `knownGap_` → `badexamples` pattern; `GuardRailGoodExamplesTest`; the `ListPage`/`ListScreen` kit and shared hooks of `02-design.md` section 2.
4. Watch out for: R3.5 review points — (a) list every query or `Specification` that touches `Person` or `Society` in `03-dev-notes.md` so the tester and security tester read them; (b) no database function outside the list. A new function name or a K17 exception needs a line in the design and the list, never a silent change. Examples must never be created by Spring. Run the whole `./mvnw.cmd -B verify` (Git Bash: `./mvnw` does not work). Never the database `hsp`; do not stop processes you did not start. Do not mark DC-1 to DC-6 or AC-8.9 as passed.

### Open questions / blockers
- None block the developer.
- Still open, not blocking: E-10 (F-025), O-4 (decided at the F-002 sign-off), Q9 (after slice B), B-001/B-002 phases (next Manager status review). Phase-end checks of Phase 0: AC-7.3, AC-7.5 phone part, AC-1.6, AC-8.9, DC-1 to DC-6, Q7 iPhone check, browser tests (B-009).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (slice B "people": S24-1 first, then T-13 to T-19), then `tester`, `security-tester`, `manager` (final F-002 sign-off) |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `06-manager-review.md` "Round 2" (APPROVED, fix list S24-1) and this note are committed and pushed; `02-design.md` section 9 has T-13 to T-19; the known-gap files and `GoodQueries` exist; plan status "Design done (slice B next …)" |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the developer. Not blocking: E-10 (F-025), Q9 texts after slice B, phases for B-001 and B-002 at the next status review |

**Copy-paste prompt:**
> Use the **developer** agent for **F-002 Authentication & roles, slice B "people" (S24-1 first, then T-13 to T-19)** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` section "Round 2" (sections 4 and 5) → `05-security-report.md` R3.2 and R3.4 → `docs/decisions/ADR-007-data-access-guards.md` (both "Amended" sections) → `backend/src/test/java/com/hsp/GuardRails.java`, `GuardRailRound3KnownGapsTest.java`, `knowngaps/Round3Examples.java`, `people/knowngaps/Round3PeopleExamples.java`, `goodexamples/GoodQueries.java` → `02-design.md` section 9 (T-13 to T-19) → the latest note in `HANDOFF.md` (manager → developer, 2026-12-12 11:50).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`. Never use the database `hsp`; use your own new database for any run.
> 3. Check before starting: `06-manager-review.md` has "Round 2" with verdict APPROVED; the plan status of F-002 starts with "Design done (slice B next"; CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: first S24-1 (review round 2 section 5, steps 1 to 7: longer function list proven by good examples in the repo including `year`, `month`, `day`, `left`, `position`, `truncate`, `greatest`, `array_contains`, `array_length`, `id`; ordinary group K01 to K04, K11, K13 to K17; resource check with its own failing example; normalisation K05 to K09; each caught case moved from the known-gap files to `com.hsp.badexamples` with a failing-rule test; ADR-007 "Amended 2026-12-12 (SEC-24)" with "Limits"), commit `F-002: dev — S24-1 SEC-24 guard rules`, push, CI green. Then build slice B T-13 to T-19 as in `02-design.md`, one commit per task → `03-dev-notes.md` (sections 14 and 15), registry, all tests green locally and in CI.
> 5. Focus on: S24-1, then AC-3.1, 3.4, 3.5, 4.5, 5.1 to 5.5, 5.7, 5.8, 6.1 to 6.8, 7.2, 7.4, 7.5, 8.7, 8.8 (`02-design.md` section 12). Reuse: the `knownGap_` → `badexamples` pattern, `ListPage`/`ListScreen`, shared API hooks. Watch out: list every query or `Specification` touching `Person` or `Society` in the notes; no database function outside the list; a new list entry needs a design line; People and Invite on mobile now (Q13); English texts only (Q9). Do not mark DC-1 to DC-6 or AC-8.9 as passed; F-002 is not Done.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `tester` for slice B).

---
## developer -> tester, 2026-12-12 (slice B "people": S24-1 and T-13 to T-19 done)

**Done:** S24-1 (SEC-24 guard rules, commit `0e1ad6e`, CI green), T-13 to T-19 (one commit each, see `03-dev-notes.md` sections 14 and 15). Plan status set to "Dev done, slice B". F-002 is **not Done**: DC-1 to DC-6 and AC-8.9 are not passed.
**Results:** backend `./mvnw.cmd -B verify` BUILD SUCCESS (190 unit, 258 integration, 0 failures); shared 208, web 76, mobile 79 tests pass; lint, format:check, typecheck clean; Playwright 44 passed on a fresh database.
**Where to look:** `03-dev-notes.md` section 15 (task list, files, the list of every query touching `Person` or `Society` in 15.3, AC table with evidence in 15.6, deviations in 15.7). Screenshots `docs/features/F-002-authentication-roles/screenshots/S-5-*` to `S-8-*`.
**Least sure about (please attack):** (1) the people search with and without `PEOPLE_VIEW_MOBILE` (digits, `%` and `_`, last 4 digits rule); (2) two admins changing the same person or deactivating each other (society row lock, version rules); (3) cancel invite soft-deletes the person (bug fixed in `HspRepositoryImpl.delete`: lazy proxy); (4) the phone screens (tests only, no device); (5) `MOBILE_IN_USE` shows the name of an existing person of the same society only, a person of another society gets the neutral message; (6) the guard rules of S24-1 (ADR-007 "Limits" lists what they do not catch).
**How to run:** `web/README.md` for the browser stack (new database name, never `hsp`); codes via Mailpit `http://localhost:8025`; test users: admin `9000000101`, resident `9000000102`, "QA Person 201" to "206" with `9000000201` to `9000000206`. The Playwright spec `people.spec.ts` creates and cancels one invite per run.
**Open:** the stray file `D:\tmp_verify.log` (a log of mine) could not be deleted by me; please delete it. Hindi and Marathi texts of the new keys wait for Q9.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `tester` (slice B), then `security-tester`, `manager` |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (pushed) |
| **Ready to start?** | ✅ Yes: `03-dev-notes.md` sections 14 and 15 and this note are committed and pushed |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks the tester. Phone checks (DC-1 to DC-6) need a device and stay open |

**Copy-paste prompt:**
> Use the **tester** agent for **F-002 Authentication & roles, slice B "people"** (`docs/features/F-002-authentication-roles/`). Read `CLAUDE.md`, `01-requirements.md`, `02-design.md` section 12, `03-dev-notes.md` sections 14 and 15, and the last note in `HANDOFF.md`. Work on branch `feature/F-002-authentication-roles`, use your own new database (never `hsp`). Test AC-3.1, 3.4, 3.5, 4.5, 5.1 to 5.5, 5.7, 5.8, 6.1 to 6.8, 7.2, 7.4, 7.5, 8.7, 8.8 on the API, web (screenshots at 1280 and 390 px) and mobile (automated tests only). Write `04-test-report.md` (slice B part) and end with the START NEXT AGENT block (next: `security-tester`). Do not mark DC-1 to DC-6 or AC-8.9 as passed.

---
## 2026-12-12 14:10 — tester → security-tester
**Feature:** F-002 Authentication & roles (slice B "people")  **Stage result:** DONE WITH ISSUES (PASS WITH MINOR ISSUES; no Critical or Major defect, four Minor)
**Plan status set to:** Testing done, slice B (PASS WITH MINOR ISSUES, F-002/BUG-4 to BUG-7 Minor open; next: security-tester)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see `F-002: test — slice B ...` (the commit that carries this note)  **Pushed:** yes (CI on `a4350ac`: run `48950403259` green)

### What I did
- Tested 25 ACs (AC-3.1, 3.4, 3.5, 4.5, 5.1 to 5.5, 5.7, 5.8, 6.1 to 6.8, 7.2, 7.4, 7.5, 8.7, 8.8) on the API (own scripts, 8 roles, second society "Blue Hills"), the web (Chrome, production build, 1280 and 390 px) and mobile (jest only). Details in `04-test-report.md` section "Slice B".
- Runs: backend `verify` three times green (190 unit + 258 then 268 integration, 2 skipped = my switched-off bug tests); shared 208, web 76, mobile 82; lint, format, typecheck clean; Playwright 50 of 50 on the new database `hsp_f002_qa8` (clean twice in a row after I fixed a repeat-run bug in my own spec). Dropped my databases; `hsp` untouched (Flyway V1).
- New tests: `backend/.../people/PeopleTesterIT.java` (10), `web/e2e/people-tester.spec.ts` (6) + `web/e2e/seed-qa-roles.sql`, `mobile/.../PersonScreen.roles.test.tsx` (3), 28 screenshots `tb-*`.
- Defects (all Minor): **F-002/BUG-4** admin search by number (leading 0 finds nobody; "91" finds everybody); **F-002/BUG-5** 400 before 403 for a logged-in person without the right; **F-002/BUG-6** long name without spaces runs out of the screen at 390 px; **F-002/BUG-7** web list at 390 px hides masked number and roles. BUG-4 and BUG-5 have switched-off tests (`@Disabled`) ready.
- Developer's doubts: search rule works as designed; mutual deactivate ×5, mutual demote ×3, parallel same-version edits: always exactly one winner and one active admin; cancel-invite soft delete works; `LAST_ADMIN` is really unreachable through the API (I tried every entry point); phone screens only by jest.

### Self-verification
- ACs covered: 25 / 25 asked. ✅ for 22, ⚠️ AC-3.1 (BUG-5), AC-6.1 (BUG-4, BUG-7), AC-8.7 (jest only, no device). DC-1 to DC-6 and AC-8.9 **not passed**.
- Not tested: real phone, Firefox/Safari for the new screens, timing of known vs unknown numbers, bypass of the guard rules.

### Instructions for security-tester
1. Read: `05-security-report.md` (rounds 1 to 3), `02-design.md` sections 3.3, 5.5, 7, 12, `03-dev-notes.md` sections 14 and 15 (15.3 lists every query on `Person` or `Society`), `04-test-report.md` "Slice B" (BUG-4 to BUG-7, O-B6, O-B10), ADR-007 "Limits".
2. Do: security test of slice B (people endpoints, `PUT /me`, society isolation with a second society, number oracle, society lock and versions, last admin / own access, session end on deactivate / number change / cancel / role change, injection and stored text, bypass of the S24-1 guard rules, audit rows). Decide the security severity of BUG-5. New finding ids start at SEC-26.
3. Reuse: my bearer-token approach in `PeopleTesterIT` and `people-tester.spec.ts`; seed file `web/e2e/seed-qa-roles.sql` (second society).
4. Watch out: use your own database (never `hsp`); codes in Mailpit; the login limits (60 s per number, 30 per address per hour) slow scripted logins: `DELETE FROM login_code` in your own database like `global-setup.ts` does.

### Open questions / blockers
- Whether BUG-4 to BUG-7 are fixed before the sign-off or go to the backlog → for the product owner and the Manager (ADR-008: Minor does not block).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` (slice B), then `manager` for the final F-002 sign-off |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` has the section "Slice B" (PASS WITH MINOR ISSUES, no Critical or Major defect), my tests and screenshots are committed and pushed |
| **Command** | `/next-step F-002` |
| **Waiting on you** | Nothing blocks. Four Minor defects (BUG-4 to BUG-7): you or the Manager decide whether they are fixed before the F-002 sign-off or go to the backlog. DC-1 to DC-6, AC-8.9, Q7 iPhone check and Q9 texts stay open |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-002 Authentication & roles, slice B "people"** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (rounds 1 to 3) → `02-design.md` sections 3.3, 5.5, 7 and 12 → `03-dev-notes.md` sections 14 and 15 (15.3) → `04-test-report.md` section "Slice B" (BUG-4 to BUG-7, O-B6, O-B10) → `docs/decisions/ADR-007-data-access-guards.md` ("Limits") → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`. Use your own new database (never `hsp`).
> 3. Check before starting: `04-test-report.md` has "Slice B" with no Critical or Major defect; plan status of F-002 starts with "Testing done, slice B"; CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: security test of slice B: people endpoints and `PUT /me`, permission matrix and masked numbers, society isolation with a second society (ids, search, `MOBILE_IN_USE` vs `MOBILE_NOT_AVAILABLE` as an oracle), society lock and versions, last-admin and own-access rules, sessions ending on deactivation, number change, cancel and role change, injection in search and names, the S24-1 guard rules (try to bypass, ADR-007 "Limits"), audit rows, O-B6 and O-B10; decide the severity of BUG-5 from the security side. Write the slice B part of `05-security-report.md`.
> 5. Focus on: new finding ids from SEC-26; SEC-22 to SEC-25 stay as decided. Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` if findings or Minor defects are to be fixed first, else `manager`).

---
## 2026-12-12 — security-tester → manager
**Feature:** F-002 Authentication & roles  **Stage result:** DONE WITH ISSUES (PASS WITH RISKS, no Critical or High)
**Plan status set to:** Security done, slice B (PASS WITH RISKS; SEC-26 Medium, SEC-27 to SEC-31 Low; next: manager)
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** see `F-002: security — slice B ...` (the commits that carry this note)  **Pushed:** yes (CI on `4142b3c`: run `48952421282` green)

### What I did
- Security test of slice B against the jar of `1962a6d` on my own database `hsp_f002_sec4` (two societies, 7 invented people, about 1,500 requests; dropped afterwards; `hsp` untouched, Flyway V1). Details: `05-security-report.md` section "Slice B".
- Holds: society isolation (21 × 404 cross-society, search finds nobody of the other society, also for a Committee member), neutral `MOBILE_NOT_AVAILABLE` for every state, sessions end on deactivate / number change / cancel, role change applies on the next request, no injection, no mass assignment, races give 409 not 500, audit rows with masked numbers only. S24-1: every round-3 case is a failing bad example or an ADR-007 limit (B.5); slice B's new code opens no cross-society path (B.4).
- Findings: **SEC-26 (Medium)** a Committee member gets a neighbour's full number by guessing through the search (Ran: 219 guesses a second, found in 4.9 s; about 30 minutes per person); **SEC-27** flat label change not audited; **SEC-28** full numbers in the backend and database log on the unique-index race; **SEC-29** invite oracle, no invite limit, numbers held by expired invites; **SEC-30** time-based ids show the server's LAN address (O-B10); **SEC-31** no request body size limit (all Low). BUG-5: Low from the security side.
- New test `backend/src/test/java/com/hsp/people/SecuritySliceBIT.java` (5: three `knownGap_` for SEC-26, SEC-27, SEC-30; two protection tests for E-4 and O-B6). Backend verify: run 1 had one random failure in the tester's `PeopleTesterIT` (O-S4), run 2 BUILD SUCCESS (190 unit, 273 integration, 2 skipped).

### Self-verification
- Instructions covered: 15 / 15 (table B.11). ⚠️ audit rows (SEC-27), invite rate (SEC-29). DC-1 to DC-6 and AC-8.9 **not passed**.
- Not tested: phone, browser screens (read for HTML sinks only), full role × action matrix again (tester did it), timing of known vs unknown numbers, ZAP, a proxy.

### Instructions for manager
1. Read: `05-security-report.md` "Slice B" (B.0, B.6 with the column "When", B.7), `04-test-report.md` "Slice B", ADR-008.
2. Do: decide with the product owner whether a short fix round comes before the sign-off. My recommendation: SEC-26 with BUG-4 (same method `PeopleQueryService.mobilePattern`; design section 0 needs one line: without `PEOPLE_VIEW_MOBILE` search only by the last 4 digits), plus SEC-27, the application part of SEC-28 and SEC-30 (a few lines each). Place the rest: SEC-29 with F-025, SEC-31 and the database part of SEC-28 in B-004, O-S2 as a note for the F-003 and F-010 designs, BUG-5 in the backlog.
3. Reuse: the `knownGap_` tests in `SecuritySliceBIT` turn red when fixed; the developer turns them round.
4. Watch out: `PeopleTesterIT.withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson` is flaky (about 1 in 10, O-S4); fix it in the fix round or by the tester, else CI fails at random.

### Open questions / blockers
- Fix round before the sign-off (A) or SEC-26 to Phase 1 (B)? → for the product owner and the Manager.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slice B review; decide whether a short fix round for SEC-26 with BUG-4, and the small ones, comes before the sign-off), then `developer` if a fix round is decided |
| **Feature** | F-002 Authentication & roles, folder `docs/features/F-002-authentication-roles/` |
| **Branch** | `feature/F-002-authentication-roles` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` has the section "Slice B" (PASS WITH RISKS, no Critical or High; SEC-26 Medium, SEC-27 to SEC-31 Low), my test `SecuritySliceBIT` is committed and pushed, plan status "Security done, slice B", CI green on `4142b3c` (run `48952421282`) |
| **Command** | `/next-step F-002` |
| **Waiting on you** | One decision for you and the Manager: (A, my recommendation) a short fix round before the sign-off: SEC-26 together with BUG-4 (same method; needs one line in design section 0: without the right to see numbers, search only by the last 4 digits), plus SEC-27, the application part of SEC-28 and SEC-30 (each a few lines), BUG-5 to BUG-7 as you decide; or (B) sign off and plan SEC-26 for Phase 1 before the first real user. SEC-29 (F-025), SEC-31 and the database part of SEC-28 (B-004) wait in any case. Still open, not blocking: DC-1 to DC-6, AC-8.9, iPhone check (Q7), Hindi and Marathi texts (Q9), E-10 (F-025) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-002 Authentication & roles, review of slice B "people" after the security stage** (`docs/features/F-002-authentication-roles/`).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` section "Slice B" (B.0 verdict, B.6 findings with "When", B.5 S24-1) → `04-test-report.md` section "Slice B" (BUG-4 to BUG-7) → `03-dev-notes.md` section 15 → `docs/decisions/ADR-008-phase-delivery-and-blocking-rule.md` → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-12).
> 2. Work on branch `feature/F-002-authentication-roles` (`git switch feature/F-002-authentication-roles`, working tree must be clean). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` has the section "Slice B" with no Critical or High; plan status of F-002 starts with "Security done, slice B"; CI is green on the last commit. If any is false, stop and report BLOCKED.
> 4. Your task: review slice B and decide, with the product owner, whether a short fix round comes before the F-002 sign-off: SEC-26 (Medium, recommended before the sign-off together with BUG-4, needs a note on design section 0), SEC-27, SEC-28 (application part), SEC-30, and BUG-4 to BUG-7; place everything not fixed now in `PROJECT_PLAN.md` with a phase (SEC-29 with F-025; SEC-31 and the database part of SEC-28 in B-004; O-S2 as a note for the F-003 and F-010 designs). Record the decision in `06-manager-review.md` and `PROJECT_PLAN.md`, then hand off (developer for the fix round, or the final sign-off steps).
> 5. Focus on: SEC-26 to SEC-31 and BUG-4 to BUG-7 only; SEC-22 to SEC-25 stay as decided; S24-1 is complete (B.5). Watch out: the tester's test `PeopleTesterIT.withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson` fails at random (about 1 run in 10: its search for "9" matches a random number that ends in 9); hand it to the tester or the developer of the fix round. Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer` if a fix round is decided, else the sign-off steps).

---
## 2026-12-12 — manager → product owner (merge the pull request), then business-analyst (F-003)
**Feature:** F-002 Authentication & roles  **Stage result:** DONE (final sign-off, `06-manager-review.md` round 3)
**Plan status set to:** Done
**Branch:** `feature/F-002-authentication-roles`  **Last commit:** `F-002: manager — final sign-off ...` (the commits that carry this note)  **Pushed:** yes

### What I did
- Reviewed slice B (developer, tester, security tester): APPROVED. 0 Critical or Major defects, 0 Critical or High findings. Product owner's instruction: "if all ok provide the sign-off". Under ADR-008 nothing blocks, so **F-002 is Done**.
- **SEC-26 (Medium): no fix round now.** Reasoning in `06-manager-review.md` round 3: ADR-008 blocks only Critical and High; demo data only and no real user can log in before F-025; only a Committee member of the same society can do it; fixed in Phase 0 anyway as **B-012, the first developer task of F-003**, before the Phase 0 sign-off. Fix decided: without `PEOPLE_VIEW_MOBILE`, number search only by the last 4 digits or fewer (design section 0 note by the F-003 architect), together with BUG-4.
- Ran myself: backend `./mvnw.cmd -B verify`: 190 unit, 273 integration, **1 failure = the known flake, now F-002/BUG-8** (number `98…69`, search "9"), 2 skipped; people tests re-run 43/43 green; `pnpm test` shared 208, web 76, mobile 82 (2 mobile failures once under load, M-9); lint, typecheck, format clean. CI `48952746717` green.
- Placed everything open: B-012 (F-003 carry-over: BUG-8, SEC-26, BUG-4, SEC-30, SEC-28 app part, SEC-27, BUG-6, BUG-7, O-B7, O-S1/O-S2, ARCHITECTURE.md), B-013 (BUG-5, Phase 1), B-014 (SEC-29, F-025), B-004 (SEC-28 database part, SEC-31), B-007 (O-4 decided: re-read the stored token before the retry), B-002 (Q9 texts, Phase 0), B-001 (Phase 2), B-011 closed. "Carried into F-003 and F-010" table in `PROJECT_PLAN.md`.
- Prepared the pull request `feature/F-002-authentication-roles` → `housing_society_1` (#9, https://github.com/surajmane24/housing_society_project/pull/9). I did not merge it.

### Self-verification
- Mode C items: traceability 58/61 ACs met, 2 partly (AC-7.3, AC-8.7), 1 open (AC-8.9) ✅ table in round 3 section 2; no Critical/Major or Critical/High open ✅; registry and ADR-007 "Limits" ✅, `ARCHITECTURE.md` ⚠️ not updated for slice B (in B-012 for the F-003 architect); tests green ⚠️ except the known flake BUG-8 (re-run green); PR prepared ✅.
- Task items: SEC-26 to SEC-31 and BUG-4 to BUG-7 each decided ✅; SEC-29 with F-025, SEC-31 and SEC-28 database part in B-004, O-S2 for F-003 and F-010 ✅; flaky test handed on (B-012 item 1) ✅; O-4 decided ✅; Q9 planned ✅; B-001/B-002 dated ✅; internal address note ✅ (round 3 section 4, last row).
- **Not passed, not marked passed:** DC-1 to DC-6, AC-8.9, AC-7.3 texts, phone part of AC-8.7, iPhone check (Q7).

### Instructions for the product owner, then business-analyst
1. Product owner: review pull request "F-002: Authentication & roles" and merge it when both CI checks are green. If only `PeopleTesterIT.withoutTheRight…` is red, it is the known flake BUG-8: re-run the job, do not merge red.
2. Product owner, three answers (defaults apply if you say nothing): (a) B-002: the developer drafts Hindi and Marathi texts in F-003 and you (or someone you name) approve them; (b) Phase 0 phase-end checks list the device checks that you deferred to the end of Phase 1: should the Phase 0 sign-off wait for them, or do they move to Phase 1? (default: move to Phase 1, Manager records it at the next status review); (c) Q12: who runs the clean-machine setup AC-8.9, on which PC.
3. Business analyst, F-003: after the merge, branch `feature/F-003-society-structure` from the latest `origin/housing_society_1`. Include B-012 and the rows of "Carried into F-003 and F-010" in `PROJECT_PLAN.md` §3 in the requirements (B-012 is the first developer task).
4. Watch out: B-012 changes F-002 code (`PeopleQueryService`, `AuditedEntity`, list components). F-003 lists (flats, residents) reuse `ListPage`/`ListScreen`; fix BUG-6 and BUG-7 there once. Never use the database `hsp`.

### Open questions / blockers
- (a), (b), (c) above → for the product owner. None blocks the merge or the start of F-003.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner**: review and merge pull request #9 (`feature/F-002-authentication-roles` → `housing_society_1`). Then `business-analyst` for F-003 Society structure & residents |
| **Feature** | F-003 Society structure & residents, folder `docs/features/F-003-society-structure/` (created by the business analyst) |
| **Branch** | `feature/F-003-society-structure` (create from the latest `origin/housing_society_1` after the merge) |
| **Ready to start?** | ✅ Yes for you: F-002 is Done and the pull request exists. ❌ Not yet for the business analyst: waiting on your merge of the F-002 pull request |
| **Command** | `/feature F-003` (after the merge) |
| **Waiting on you** | Merge the F-002 pull request (re-run CI if only BUG-8 is red). Answers (a) Hindi/Marathi texts, (b) device checks in Phase 0 or Phase 1, (c) Q12; the defaults apply if you say nothing |

**Copy-paste prompt:**
> Use the **business-analyst** agent for **F-003 Society structure & residents** (`docs/features/F-003-society-structure/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (F-003 row, "Carried into F-003 and F-010", backlog B-012, B-002, B-009, B-008) → `docs/features/F-002-authentication-roles/06-manager-review.md` round 3 → `docs/features/F-002-authentication-roles/01-requirements.md` (BR, section 4a permissions) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-007-data-access-guards.md` and `ADR-008-phase-delivery-and-blocking-rule.md` → the latest note in `docs/features/F-002-authentication-roles/HANDOFF.md` (manager → product owner, then business-analyst, 2026-12-12).
> 2. Work on branch `feature/F-003-society-structure`: `git fetch origin`, then `git switch -c feature/F-003-society-structure origin/housing_society_1`. Never commit to `housing_society_1`.
> 3. Check before starting: F-002 is Done in `PROJECT_PLAN.md` and the F-002 pull request is merged (`origin/housing_society_1` contains the F-002 commits, e.g. `git merge-base --is-ancestor origin/feature/F-002-authentication-roles origin/housing_society_1`). If not, stop and report BLOCKED.
> 4. Your task: write `docs/features/F-003-society-structure/01-requirements.md` (society profile, wings/blocks, flats with area and type, owners/tenants, family members, move-in/move-out, bulk import from Excel), committed and pushed on the feature branch.
> 5. Focus on: the F-003 scope of the plan, plus B-012 as the first developer task (SEC-26 first, BUG-8, BUG-4, SEC-30, SEC-28 application part, SEC-27, BUG-6, BUG-7, O-B7), O-S1/O-S2 for names, flat labels and the Excel import/export, B-009 (Playwright in CI), B-002 (Hindi and Marathi texts, if the product owner confirms). Reuse: `ListPage`/`ListScreen`, people module, `AuditLog`, `PageQuery`. Watch out: flats replace the free flat label of F-002 (migration of existing labels), residents see only their own flat's data, F-024 (row-level security) follows F-003. Do not mark DC-1 to DC-6 or AC-8.9 as passed.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
