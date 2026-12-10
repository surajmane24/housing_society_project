# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 22:32 IST · **Mode:** C (final sign-off), round 4 · **Commit reviewed:** `c00c498`
Earlier rounds are in the git history of this file: round 3 in commit `2bfd09a`, round 2 in `f4cbbb1`, round 1 in `5c68654`. The T-9 review (mode B) is older still.

## Verdict: SIGNED OFF ON CONDITION. Not marked Done yet
The M-6 fix is in place and matches the GitHub documentation. Nothing is left to build. One thing can only be proven on GitHub: that CI works on a pull request (AC-8.1). The pull request can be opened now.

**Conditions for the merge (product owner):**
1. On the pull request, both `CI / backend (pull_request)` and `CI / frontend (pull_request)` are green. The checks that end in `(push)` do not count: they do not use the part that M-6 fixes.
2. PO-3 is settled: the required checks are on, or you chose A, B or C (section 6).

If a `(pull_request)` check is red, do not merge. The sign-off does not apply, and the product owner decides the next step with the Manager, because the limit of three rework loops is reached.

**Why F-001 is not Done:** AC-8.1 has no proof yet. The Manager marks F-001 Done after the merge, with the link to the CI run. This also stops F-002 from starting on a main branch that does not contain F-001.

**ACs: 43 of 47 proven, 3 deferred to F-002 and not tested (1.6, 7.3, phone part of 7.5), 1 fixed but not proven (8.1).** There is no Critical bug and no Critical or High security finding.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 10/10 scope points | ✅ | Q1 to Q8 answered by the product owner |
| Architect | ✅ | ✅ 47/47 ACs mapped | ✅ ADR-002 to ADR-005 | Docs text said 404 for prod; corrected to 401 in this review |
| Developer | ✅ | ⚠️ 16/16 tasks; T-14 and T-16 partly proven, T-15 waits for the pull request run (M-6) | ✅ registry, tests, notes | Round 4 did exactly the fix list and did not claim proof. T-9 commit messages do not follow the rule; history is not rewritten |
| Tester | ✅ | ⚠️ 47 ACs listed | ✅ | Marked AC-1.4 ⚠️ without running the bash commands. Did not run `next build` (M-5). Marked AC-8.1 ✅ from a push run only (M-6); I accepted that too in rounds 1 and 2 |
| Security Tester | ✅ | ✅ 6/6 | ✅ | Strong evidence: real prod jar, two new test classes |

## 2. Traceability
✅ proven · ⏭️ deferred to F-002 by the product owner, not passed · ⚠️ open · ❌ fails. Test cases are `TC-<AC>-n` in `04-test-report.md`. "Mine" means I checked it in this review.

| Request point | US | AC | Task | Code / artefact | Test or evidence | Result |
|---|---|---|---|---|---|---|
| Monorepo | US-1 | 1.1 | T-1, T-16 | Root folders, `README.md` | TC-1.1-1 | ✅ |
| Local services | US-1 | 1.2 | T-2 | `compose.yaml` | TC-1.2-1; mine: 3 services healthy | ✅ |
| No secrets in code | US-1 | 1.3 | T-1, T-15 | `.env.example`, gitleaks | TC-1.3-1; security report section 3 | ✅ |
| Works on every OS | US-1 | 1.4 | T-16 | `README.md` | Mine: README start and test commands work in Git Bash, PowerShell and cmd; the start command works in Linux, where CI runs the tests. macOS not run (same script as Linux) | ✅ |
| Ignored files | US-1 | 1.5 | T-1 | `.gitignore` | TC-1.5-1; mine: outputs are ignored and the tree is clean after a web build | ✅ |
| Onboarding under 30 min | US-1 | 1.6 | T-16 | `README.md` | Only a warm run of about 3 min | ⏭️ Deferred (PO-2) |
| Spring Boot skeleton | US-2 | 2.1, 2.2, 2.5, 2.6 | T-3, T-4 | `HspApplication`, `application*.yml` | `HealthAndFlywayIT`, `ProductionProfileConfigIT`; mine: jar starts, health 200, build green | ✅ |
| Package layout | US-2 | 2.3 | T-3 | `com.hsp.common` | `ArchitectureRulesTest` (7) | ✅ |
| Request id | US-2 | 2.4 | T-5 | `RequestIdFilter` | `RequestIdIT` (6) | ✅ |
| Flyway, PostgreSQL 16 | US-3 | 3.1 to 3.5 | T-3, T-4 | `V1__baseline.sql`, `AbstractIntegrationTest` | `HealthAndFlywayIT`, `FlywayChecksumIT`, TC-3.3-1 to 3.5-1 | ✅ |
| Common base | US-4 | 4.1 to 4.4, 4.6 | T-9 | `AuditedEntity`, `BaseEntity`, `HspRepositoryImpl` | `BaseEntityIT` (15), `SocietyIsolationIT` | ✅ |
| Society isolation | US-4 | 4.5 | T-9 | `SocietyContext`, `SocietyTenantResolver` | `SocietyIsolationIT` (7), `DetachedEntityCrossSocietyIT` (2) | ✅ SEC-1 for native SQL |
| One error format | US-5 | 5.1 to 5.3, 5.5, 5.6 | T-6, T-7 | `GlobalExceptionHandler`, `messages*.properties` | `ErrorHandlingIT` (15); mine: 0 test classes in the jar | ✅ |
| One list format | US-5 | 5.4 | T-8 | `PageQuery`, `PageResponse` | `PagingIT` (14) | ✅ |
| OpenAPI and docs | US-6 | 6.1 | T-6, T-10 | `OpenApiConfig` | `OpenApiSpecExportIT`, `DocsDisabledIT`, `ProductionAttackSurfaceIT` (27) | ✅ |
| Generated client | US-6 | 6.2, 6.3 | T-10, T-15 | `scripts/api-sync.mjs`, `ci.yml` | TC-6.2-1; CI run 48532137074 | ✅ |
| Shared package | US-6 | 6.4 to 6.6 | T-11 | `packages/shared` | Vitest (48) | ✅ |
| Web skeleton | US-7 | 7.1, 7.2 | T-13, T-14 | `web/`, `mobile/` `StarterStatus` | Component tests; mine: web in Chrome 158 shows Connected, then Not reachable | ✅ BUG-3 accepted |
| Mobile on devices | US-7 | 7.3 | T-14 | `mobile/` | Jest (10) and Android bundle only | ⏭️ Deferred (PO-1) |
| Translations | US-7 | 7.4 | T-11, T-13, T-14 | `packages/shared/i18n` | Component tests; mine: hi and mr in Chrome | ✅ |
| Devanagari | US-7 | 7.5 | T-11, T-13, T-14 | Test string, Noto fonts | Mine: web correct (`screenshots/web-chrome-*.png`). Android and iOS not seen | ⏭️ Phone part deferred (PO-1); web part ✅ |
| ₹ and dates, lint | US-7 | 7.6, 7.7 | T-11, T-12 | `format/`, `eslint.config.mjs` | `money.test.ts`, `date.test.ts`, `lint-rule.test.ts`; mine: lint, format and types clean | ✅ |
| CI on push and pull request | US-8 | 8.1 | T-15 | `ci.yml` | Push: run 48531732676. Pull request: fixed in `06cb74f`, never run yet (section 3) | ⚠️ Proof is the CI run on the F-001 pull request |
| CI failures, time, secrets | US-8 | 8.2 to 8.5 | T-15 | `ci.yml` | Runs 48532125537 and 48532137074 name the failed step; run 48531732676 took under 2 minutes; badge in `README.md` | ✅ |

**Total: 43 of 47 ✅, 3 ⏭️ deferred (1.6, 7.3, 7.5), 1 ⚠️ not proven (8.1), 0 ❌.** BR-11 (a red build must not be merged) is not enforced on GitHub until SEC-3 is settled (PO-3).

## 3. Evidence I checked myself
### Round 4 (commit `c00c498`)
Since round 3 only `docs/` and one line in `ci.yml` changed, so the round 3 test results still hold. I did not run the backend tests again.

| Check | Result |
|---|---|
| M-6 fix: `ci.yml` | `pull-requests: read` is next to `contents: read` at the top. No job has its own `permissions`, so both jobs get it. No write permission |
| Is the permission the right one? | Yes. The GitHub REST documentation asks for "Pull requests: read" on the call that `gitleaks-action` makes (`src/gitleaks.js`, `ScanPullRequest`, v2 = `ff98106`) |
| Do other steps need more? | No. I agree with the developer. The action also tries to post a comment when it finds a secret. That needs write permission, but it only gives a warning and the check still goes red, which is what we want |
| Workflow syntax (`actionlint`) | No errors |
| Secret scan, run locally with the same gitleaks version as CI (8.24.3) | No leaks in the pull request range, the whole branch or the full history |
| `frontend` job steps in a Linux container (Node 24, pnpm 10) | Install, format, lint and types pass; 48 + 4 + 10 = 62 tests, 0 failures |
| `housing_society_1` | No new commits (`5cf8edf`), nothing to merge into the feature branch |

- **CI is not confirmed for any commit after `f4cbbb1`.** The repository is private and the `gh` CLI is not installed. No backend file changed since `f4cbbb1`, so I expect the `backend` job to pass. That is an expectation, not proof.
- **M-7, new, minor:** on a pull request the secret scan checks only the first 30 commits. The action reads one page of the commit list, and GitHub returns 30 per page unless asked for more. This branch has more than 30, so the pull request run skips everything after `0a4f082`. My local scan covered those commits and found nothing. The fix is the same as for SEC-4, so it goes into B-003.

### Round 3 (commit `93cea9b`; details in commit `2bfd09a`)
- In a fresh clone: 116 backend and 62 front-end tests, format, lint, types and the API contract check all pass.
- M-5: `git status` stays empty after dev then build, build first, and build then dev.
- **PO-3 and PO-4 affect each other:** the GitHub documentation says rulesets and protected branches work on private repositories only with GitHub Pro, Team or Enterprise. I do not know which plan this account has. On the Free plan the existing rules (pull request required, no force-push) would stop working too, not only the missing CI checks.
- **Not checked by me in any round:** the ruleset itself, macOS, any phone.

### Rounds 1 and 2 (short; details in commit `f4cbbb1`)
- **M-4:** the README start and test commands work as written in Git Bash, PowerShell and cmd. The start command also works in a Linux container. macOS was not run.
- **Web in a real browser:** Chrome 158 shows "Connected" in English, Hindi and Marathi with whole conjuncts, and "Not reachable" when the backend is stopped.
- **Security findings:** I opened the files behind SEC-1, 2, 3, 6, 8, 9 and 11, and they match the descriptions.

## 4. Open items
These are the Manager's scheduling decisions. The product owner has not commented on them.

| ID | Type | Decision |
|---|---|---|
| M-6 | Major: CI on a pull request fails on a private repository (AC-8.1) | **Fixed** in `06cb74f`. Closed when the `(pull_request)` checks on the F-001 pull request are green |
| M-7 | Minor: the pull request secret scan covers only the first 30 commits | **Backlog B-003**, together with SEC-4 |
| M-4 | Minor bug, fails AC-1.4 | **Closed** in `a752239`, verified in round 2 |
| M-5 | Minor: Next.js changes or creates files in `web/`, so the tree is dirty after dev or a build | **Closed** in `3e5b7b1`, verified in round 3. Round 2 closed it too early: only the build was checked, not `next dev` |
| AC-1.6, 7.3, 7.5 (phone part) | Deferred ACs | **F-002:** recorded in the plan under "Carried into F-002" |
| SEC-1 | Medium | **F-002 design entry condition:** build rule for native SQL, registry warning, and a decision on row-level security before F-004 |
| SEC-2 | Medium | **F-002 design entry condition:** no unsafe default profile |
| SEC-11 | Low | **F-002 design entry condition:** soft-delete rule covers `AuditedEntity`, before the users table |
| SEC-3 | Medium | **Open: product owner, before the F-001 merge** (PO-3). It may need a paid GitHub plan now that the repository is private |
| SEC-4, 5, 6, 8, 9 | Low | **Backlog B-003:** one hardening task, proposed as the first developer task of F-002 |
| SEC-7 | Low | **F-002 scope:** web security headers ship with the login page |
| SEC-10 | Low | **Backlog B-004:** first deployment |
| Docs 401 or 404 | Documentation | **Done:** `02-design.md` sections 3 and 10 now say 401. AC-6.1 is met |
| BUG-1 | Minor | Backlog B-003 |
| BUG-2 | Minor | Accepted: ADR-003 and ADR-004 replace the old wording in AC-1.2 and AC-2.1 |
| BUG-3 | Minor | Accepted: capital letter only |
| BUG-4 | Minor | Product owner deletes the two `throwaway/*` branches when convenient |

## 5. Fix list
None. Nobody in the team has work on F-001 unless a `(pull_request)` check is red.

## 6. Product owner answers and what is left
| ID | Answer (2026-12-10) | Recorded as |
|---|---|---|
| PO-1 Phone check (AC-7.3, 7.5) | Defer to F-002. "we now focus on web app first then we do the mobile app" | Deferred, not passed. The delivery order is in the plan; mobile stays in scope |
| PO-2 Clean-machine timing (AC-1.6) | Defer to F-002 | Deferred, not passed |
| PO-3 Required CI checks (SEC-3, BR-11) | Not answered | **Not done. Needed before the merge** |
| PO-4 Repository visibility | Make it private | Looks done (API answers 404 without a login) |

**What you must do for PO-3, before the merge.** You can open the pull request first.
1. Open GitHub → Settings → Rules → Rulesets → `protected`.
2. If the rules are active: turn on "Require status checks to pass", add `backend` and `frontend`, and save. Then SEC-3 is closed.
3. If GitHub says the rules are not enforced, or asks you to upgrade, your plan does not cover private repositories. Choose one and tell the Manager:
   - **A. Upgrade to GitHub Pro** and do step 2. It is the only choice that keeps the repository private and also enforces the rule.
   - **B. Make the repository public again** and do step 2. The security report with its open findings is then readable by anyone.
   - **C. Stay private on the free plan and check by hand:** you merge only when both `(pull_request)` checks are green. GitHub will not stop a mistake, so SEC-3 stays open as a risk you accept.

I recommend C for now if you are the only person who can merge, and A before anyone else gets write access.

## 7. Plan update
Status set to: **Security done**, with the note "signed off on condition". It is not Done and no longer in rework. M-7 is added to B-003, and the M-6 risk is updated. The SEC-3 risk stays open. `docs/PROJECT_CONTEXT.md` now has the right current status.

After the merge, the Manager marks F-001 Done as the first commit on the F-002 branch, because nobody commits to `housing_society_1` directly. Next feature: F-002 Authentication & roles.

## 8. Pull request text (final: ready to open)
**Open it here:** https://github.com/surajmane24/housing_society_project/compare/housing_society_1...feature/F-001-project-setup?expand=1
**Base:** `housing_society_1` · **Compare:** `feature/F-001-project-setup`

**Title:** `F-001: Project setup`

**Body:**

> ## Summary
> Foundation for HSP: a monorepo with a Spring Boot 4 API, a Next.js web app, an Expo mobile app and a shared TypeScript package. It includes society isolation, soft delete, audit fields, one error format, one list format, a generated API client, English/Hindi/Marathi support and CI. There are no business features or tables.
>
> ## Traceability
> | Story | ACs | Result |
> |---|---|---|
> | US-1 Monorepo and local environment | 1.1 to 1.6 | 1.1 to 1.5 pass. 1.6 (clean-machine timing) deferred to F-002 |
> | US-2 Backend skeleton | 2.1 to 2.6 | Pass |
> | US-3 Database migrations | 3.1 to 3.5 | Pass |
> | US-4 Common base for every record | 4.1 to 4.6 | Pass |
> | US-5 Error and list format | 5.1 to 5.6 | Pass |
> | US-6 API contract and shared client | 6.1 to 6.6 | Pass |
> | US-7 Web and mobile skeletons | 7.1 to 7.7 | 7.1, 7.2, 7.4, 7.6, 7.7 and the web part of 7.5 pass. 7.3 and the phone part of 7.5 deferred to F-002 |
> | US-8 Continuous integration | 8.1 to 8.5 | 8.2 to 8.5 pass. 8.1 passes for pushes; the proof for pull requests is the CI run on this one |
>
> The product owner deferred 1.6, 7.3 and the phone part of 7.5 on 2026-12-10: the web app comes first, then the mobile app. They have not been tested.
>
> ## Verdicts
> - **Test:** PASS WITH MINOR ISSUES. 116 backend and 62 front-end tests pass.
> - **Security:** PASS WITH RISKS. 0 Critical, 0 High, 3 Medium, 8 Low. SEC-1, SEC-2 and SEC-11 are entry conditions for F-002.
> - **Manager:** signed off on the two conditions below.
>
> ## Before merging
> 1. `CI / backend (pull_request)` and `CI / frontend (pull_request)` are both green. The `(push)` checks do not count.
> 2. SEC-3 is settled: both are required checks on `housing_society_1`, or the product owner has chosen another option in `06-manager-review.md` section 6.
>
> ## Documents
> `docs/features/F-001-project-setup/`: `01-requirements.md`, `02-design.md`, `03-dev-notes.md`, `04-test-report.md`, `05-security-report.md`, `06-manager-review.md`
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: signed off on condition, branch pushed, pull request text ready in `06-manager-review.md` section 8 |
| **Command** | None yet: the steps below are yours. `/feature F-002` works only after the Manager has marked F-001 Done |
| **Waiting on you** | 1. Open the pull request. 2. Settle PO-3 (`06-manager-review.md` section 6). 3. Merge only if both `(pull_request)` checks are green |

**Your steps:**
1. Open https://github.com/surajmane24/housing_society_project/compare/housing_society_1...feature/F-001-project-setup?expand=1 and paste the title and body from `06-manager-review.md` section 8.
2. Wait for `CI / backend (pull_request)` and `CI / frontend (pull_request)`. Ignore the checks that end in `(push)`.
3. Settle PO-3: GitHub → Settings → Rules → Rulesets → `protected`. The choices are in `06-manager-review.md` section 6.
4. Both green: merge, and copy the link of the CI run. One red: do not merge, and copy the name of the failed step.
5. Fill in the prompt below and run it. After that, run: `/feature F-002` (→ business-analyst).

**Copy-paste prompt (after step 4, fill in the three answers):**
> Use the **manager** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> My answers: CI on the pull request: <green or red, link to the run, name of the failed step>. Merged: <yes or no>. PO-3: <required checks are on, or A, B or C>.
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` → the latest note in `HANDOFF.md` (manager → product owner, 2026-12-10 22:32).
> 2. Branch: if merged, run `git fetch origin`, then `git switch -c feature/F-002-authentication-roles origin/housing_society_1`. If not merged, stay on `feature/F-001-project-setup`. Never commit to `housing_society_1`.
> 3. Check before starting: all three answers are filled in and the working tree is clean. If merged, `origin/housing_society_1` contains commit `06cb74f` or its changes. If not, stop and report BLOCKED.
> 4. Your task: close F-001. If both checks were green and the pull request is merged, record the CI run as the proof for AC-8.1, close M-6, record PO-3 for SEC-3, mark F-001 Done in the plan, and create `docs/features/F-002-authentication-roles/HANDOFF.md` with the start note for the business analyst. Commit and push on the F-002 branch.
> 5. Focus on: M-6, AC-8.1 and SEC-3 only. Watch out: if a check was red, do not mark F-001 Done and do not start another rework loop without asking me. Put the plan section "Carried into F-002" and its question about the mobile login screens into the note for the business analyst.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
