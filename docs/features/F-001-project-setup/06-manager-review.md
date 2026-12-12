# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 23:52 IST · **Mode:** C (final sign-off), round 5: closing · **Commit reviewed:** `e492647` (pull request #1 merged into `housing_society_1`)
Earlier rounds are in the git history of this file: round 4 in commit `0d9d5d5`, round 3 in `2bfd09a`, round 2 in `f4cbbb1`, round 1 in `5c68654`. The T-9 review (mode B) is older still.

## Verdict: SIGNED OFF. F-001 is Done
Both conditions from round 4 are met:
1. **CI works on a pull request (AC-8.1, M-6).** In [run 48610435727](https://github.com/surajmane24/housing_society_project/actions/runs/48610435727) `backend` and `frontend` are green, including the secret scan that M-6 was about.
2. **PO-3 is answered: choice C.** The repository stays private on the free plan, and the product owner merges only when both checks are green. SEC-3 is an accepted risk. It is not fixed.

The product owner merged [pull request #1](https://github.com/surajmane24/housing_society_project/pull/1) on 2026-12-10 at 23:42 IST.

**ACs: 44 of 47 proven, 3 deferred to F-002 and not tested (1.6, 7.3, phone part of 7.5).** There is no Critical or Major bug open and no Critical or High security finding.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 10/10 scope points | ✅ | Q1 to Q8 answered by the product owner |
| Architect | ✅ | ✅ 47/47 ACs mapped | ✅ ADR-002 to ADR-005 | Docs text said 404 for prod; corrected to 401 in this review |
| Developer | ✅ | ⚠️ 16/16 tasks; T-14 and T-16 partly proven (deferred ACs) | ✅ registry, tests, notes | Rework round 4 did exactly the fix list and did not claim proof. T-9 commit messages do not follow the rule; history is not rewritten |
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
| CI on push and pull request | US-8 | 8.1 | T-15 | `ci.yml` | Push: run 48531732676. Pull request: run 48610435727, both jobs green (section 3) | ✅ |
| CI failures, time, secrets | US-8 | 8.2 to 8.5 | T-15 | `ci.yml` | Runs 48532125537 and 48532137074 name the failed step; run 48531732676 took under 2 minutes; badge in `README.md` | ✅ |

**Total: 44 of 47 ✅, 3 ⏭️ deferred (1.6, 7.3, 7.5), 0 ⚠️, 0 ❌.** BR-11 (a red build must not be merged) is a working rule that the product owner follows by hand. GitHub does not enforce it (SEC-3, accepted).

## 3. Evidence I checked myself
### Round 5 (merge commit `e492647`)
I read everything below from GitHub and git myself. I did not run the tests locally again, because the merged content is identical to the branch that CI tested.

| Check | Result |
|---|---|
| Pull request #1 | Merged by `surajmane24`, head `0d9d5d5`, base `housing_society_1` |
| `housing_society_1` | Contains `06cb74f`; no difference to `feature/F-001-project-setup` |
| Run 48610435727: is it the right run? | Yes: event `pull_request`, commit `0d9d5d5` |
| `backend` job | Green in under 2 minutes. Secret scan: "no leaks found". 116 tests (7 + 109), 0 failures. Contract check green |
| `frontend` job | Green in about 6 minutes. Format, lint and types pass; 48 + 4 + 10 = 62 tests |
| CI on `housing_society_1` after the merge | [Run 48613383507](https://github.com/surajmane24/housing_society_project/actions/runs/48613383507): both jobs green |
| M-7 | Confirmed by the log: the scan covered 29 commits and stopped at `0a4f082`, although the pull request has 39. My local scan in round 4 covered the rest and found nothing |
| SEC-3 | The GitHub API refuses to show rulesets: "Upgrade to GitHub Pro or make this repository public to enable this feature" |

### Round 4 (commit `c00c498`; details in commit `0d9d5d5`)
- M-6 fix: `pull-requests: read` is the permission GitHub asks for, both jobs get it, and there is no write permission. `actionlint` finds no errors.
- Secret scan with the gitleaks version CI uses: no leaks in the pull request range, the whole branch or the full history.

### Round 3 (commit `93cea9b`; details in commit `2bfd09a`)
- In a fresh clone: 116 backend and 62 front-end tests, format, lint, types and the API contract check all pass.
- M-5: `git status` stays empty after dev then build, build first, and build then dev.
- **Not checked by me in any round:** macOS, any phone.

### Rounds 1 and 2 (short; details in commit `f4cbbb1`)
- **M-4:** the README start and test commands work as written in Git Bash, PowerShell and cmd. The start command also works in a Linux container. macOS was not run.
- **Web in a real browser:** Chrome 158 shows "Connected" in English, Hindi and Marathi with whole conjuncts, and "Not reachable" when the backend is stopped.
- **Security findings:** I opened the files behind SEC-1, 2, 3, 6, 8, 9 and 11, and they match the descriptions.

## 4. Open items
SEC-3 is the product owner's decision. The others are the Manager's scheduling decisions; the product owner has not commented on them.

| ID | Type | Decision |
|---|---|---|
| M-6 | Major: CI on a pull request fails on a private repository (AC-8.1) | **Closed.** Fixed in `06cb74f`, proven by run 48610435727 |
| M-7 | Minor: the pull request secret scan covers only the first 30 commits | **Backlog B-003**, together with SEC-4. Confirmed by the CI log in round 5 |
| M-4 | Minor bug, fails AC-1.4 | **Closed** in `a752239`, verified in round 2 |
| M-5 | Minor: Next.js changes or creates files in `web/`, so the tree is dirty after dev or a build | **Closed** in `3e5b7b1`, verified in round 3. Round 2 closed it too early: only the build was checked, not `next dev` |
| AC-1.6, 7.3, 7.5 (phone part) | Deferred ACs | **F-002:** recorded in the plan under "Carried into F-002" |
| SEC-1 | Medium | **F-002 design entry condition:** build rule for native SQL, registry warning, and a decision on row-level security before F-004 |
| SEC-2 | Medium | **F-002 design entry condition:** no unsafe default profile |
| SEC-11 | Low | **F-002 design entry condition:** soft-delete rule covers `AuditedEntity`, before the users table |
| SEC-3 | Medium | **Risk accepted by the product owner** (PO-3, choice C). Not fixed; it stays in the plan's risk table. See section 6 |
| SEC-4, 5, 6, 8, 9 | Low | **Backlog B-003:** one hardening task, proposed as the first developer task of F-002 |
| SEC-7 | Low | **F-002 scope:** web security headers ship with the login page |
| SEC-10 | Low | **Backlog B-004:** first deployment |
| Docs 401 or 404 | Documentation | **Done:** `02-design.md` sections 3 and 10 now say 401. AC-6.1 is met |
| BUG-1 | Minor | Backlog B-003 |
| BUG-2 | Minor | Accepted: ADR-003 and ADR-004 replace the old wording in AC-1.2 and AC-2.1 |
| BUG-3 | Minor | Accepted: capital letter only |
| BUG-4 | Minor | Product owner deletes the two `throwaway/*` branches when convenient |

## 5. Fix list
None.

## 6. Product owner answers
| ID | Answer (2026-12-10) | Recorded as |
|---|---|---|
| PO-1 Phone check (AC-7.3, 7.5) | Defer to F-002. "we now focus on web app first then we do the mobile app" | Deferred, not passed. The delivery order is in the plan; mobile stays in scope |
| PO-2 Clean-machine timing (AC-1.6) | Defer to F-002 | Deferred, not passed |
| PO-3 Required CI checks (SEC-3, BR-11) | C: stay private on the free plan and check by hand | Risk accepted. ADR-002 has a note, because it said GitHub enforces the merge gate |
| PO-4 Repository visibility | Make it private | Done: GitHub reports the repository as private |

**What choice C means in practice:**
- On the free plan GitHub does not apply the branch rules, so nothing stops a merge with a red check, a direct push or a force-push to `housing_society_1`. I conclude this from the GitHub answer in section 3; I did not try a push. Only the written rules in `CLAUDE.md` section 3a protect the branch.
- Before every merge, look at the two checks that end in `(pull_request)`. Merge only if both are green.
- My recommendation: switch to choice A (GitHub Pro, with `backend` and `frontend` as required checks) before anyone else gets write access.

## 7. Plan update
F-001 is set to **Done**. M-6 is closed in the risk table, and SEC-3 is recorded there as accepted. The deferred ACs and the SEC conditions stay under "Carried into F-002". After the merge, Dependabot opened pull requests #2 to #8, and they were merged from the product owner's account the same evening (B-005, decided). CI on `housing_society_1` is green with all of them (run 48616716774). They are not part of this review. Pull request #8 brought one minor issue, M-8, which is now in B-003. Next feature: F-002 Authentication & roles.

## 8. Pull request
[Pull request #1](https://github.com/surajmane24/housing_society_project/pull/1), `F-001: Project setup`, merged. Its text is also in this file in commit `0d9d5d5`.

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
