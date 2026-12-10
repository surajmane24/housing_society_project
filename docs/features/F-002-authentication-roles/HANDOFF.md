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
