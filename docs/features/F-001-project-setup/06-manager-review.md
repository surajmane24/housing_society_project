# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 21:57 IST · **Mode:** C (final sign-off), round 3 · **Commit reviewed:** `93cea9b`
Earlier rounds are in the git history of this file: round 2 in commit `f4cbbb1`, round 1 in `5c68654`. The T-9 review (mode B) is older still.

## Verdict: SENT BACK to the developer for M-6. F-001 is NOT signed off
M-5 is closed, and the product owner's answers on PO-1 and PO-2 are recorded. One new problem blocks Done.

**M-6: CI is expected to fail on every pull request now that the repository is private.** The secret scan reads the pull request through the GitHub API, and the workflow does not give it permission to do that. A public repository does not need the permission, a private one does. It is a small change in `.github/workflows/ci.yml` (section 5).

**ACs: 43 of 47 proven, 3 deferred to F-002 (1.6, 7.3, 7.5), 1 open (8.1).** All tests pass. There is no Critical bug and no Critical or High security finding.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 10/10 scope points | ✅ | Q1 to Q8 answered by the product owner |
| Architect | ✅ | ✅ 47/47 ACs mapped | ✅ ADR-002 to ADR-005 | Docs text said 404 for prod; corrected to 401 in this review |
| Developer | ✅ | ⚠️ 16/16 tasks; T-14 and T-16 partly proven, T-15 open for pull requests (M-6) | ✅ registry, tests, notes | Round 3 did what was asked, and its test results hold. T-9 commit messages do not follow the rule; history is not rewritten |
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
| CI on push and pull request | US-8 | 8.1 | T-15 | `ci.yml` | Push: run 48531732676. Pull request: never run, and expected to fail on a private repository (section 3) | ⚠️ M-6 |
| CI failures, time, secrets | US-8 | 8.2 to 8.5 | T-15 | `ci.yml` | Runs 48532125537 and 48532137074 name the failed step; run 48531732676 took under 2 minutes; badge in `README.md` | ✅ |

**Total: 43 of 47 ✅, 3 ⏭️ deferred (1.6, 7.3, 7.5), 1 ⚠️ (8.1), 0 ❌.** BR-11 (a red build must not be merged) is not enforced on GitHub until SEC-3 is settled (PO-3).

## 3. Evidence I checked myself
### Round 3 (commit `93cea9b`)
`web/next.config.ts` changed since `a752239`, so I ran all the tests again. I used a fresh clone in a temporary folder and web port 3200. The product owner's running app was not touched.

| Check | Result |
|---|---|
| Before any dev or build: `pnpm install --frozen-lockfile`, `format:check`, `lint`, `typecheck` | All pass |
| `pnpm test` | 48 shared + 4 web + 10 mobile = 62 tests, 0 failures |
| Backend `./mvnw.cmd -B verify` | 7 + 109 = 116 tests, 0 failures |
| API contract: `gen:api`, then `git diff` on `packages/shared/api` | No difference |
| M-5: dev then build; build first; build then dev | Dev answers HTTP 200, every build passes, `git status` is empty each time, no `AGENTS.md` |
| `format:check`, `lint`, `typecheck` after all of that | All pass |
| `housing_society_1` | No new commits (`5cf8edf`), nothing to merge into the feature branch |

- **CI is not confirmed for `3e5b7b1` and `93cea9b`.** The API needs a login now and the `gh` CLI is not installed. The last confirmed green commit is `f4cbbb1`. My local run covers the steps of both CI jobs except gitleaks, and it ran on Windows, not Linux.
- **M-6, how I found it:** `ci.yml` gives the token `contents: read` only. On a pull request, `gitleaks-action` v2 (commit `ff98106`, `src/gitleaks.js`, `ScanPullRequest`) calls `GET /repos/{owner}/{repo}/pulls/{pull_number}/commits` and does not handle an error. The GitHub REST documentation says this call needs "Pull requests: read", unless the repository is public. I have not seen the failure itself: no pull request has been opened yet.
- **PO-3 and PO-4 affect each other:** the GitHub documentation says rulesets and protected branches work on private repositories only with GitHub Pro, Team or Enterprise. I do not know which plan this account has. On the Free plan the existing rules (pull request required, no force-push) would stop working too, not only the missing CI checks.
- **PO-4:** the main session saw the API answer 404 without a login, which fits a private repository. I did not repeat that check.
- **Not checked by me:** the ruleset itself, gitleaks, macOS, any phone.

### Rounds 1 and 2 (short; details in commit `f4cbbb1`)
- **M-4:** the README start and test commands work as written in Git Bash, PowerShell and cmd. The start command also works in a Linux container. macOS was not run.
- **Web in a real browser:** Chrome 158 shows "Connected" in English, Hindi and Marathi with whole conjuncts, and "Not reachable" when the backend is stopped.
- **Security findings:** I opened the files behind SEC-1, 2, 3, 6, 8, 9 and 11, and they match the descriptions.

## 4. Open items
These are the Manager's scheduling decisions. The product owner has not commented on them.

| ID | Type | Decision |
|---|---|---|
| M-6 | Major: CI on a pull request fails on a private repository (AC-8.1) | **Open: developer, now** (section 5) |
| M-4 | Minor bug, fails AC-1.4 | **Closed** in `a752239`, verified in round 2 |
| M-5 | Minor: Next.js changes or creates files in `web/`, so the tree is dirty after dev or a build | **Closed** in `3e5b7b1`, verified in round 3. Round 2 closed it too early: only the build was checked, not `next dev` |
| AC-1.6, 7.3, 7.5 (phone part) | Deferred ACs | **F-002:** recorded in the plan under "Carried into F-002" |
| SEC-1 | Medium | **F-002 design entry condition:** build rule for native SQL, registry warning, and a decision on row-level security before F-004 |
| SEC-2 | Medium | **F-002 design entry condition:** no unsafe default profile |
| SEC-11 | Low | **F-002 design entry condition:** soft-delete rule covers `AuditedEntity`, before the users table |
| SEC-3 | Medium | **Product owner, before the F-001 merge** (PO-3). It may need a paid GitHub plan now that the repository is private |
| SEC-4, 5, 6, 8, 9 | Low | **Backlog B-003:** one hardening task, proposed as the first developer task of F-002 |
| SEC-7 | Low | **F-002 scope:** web security headers ship with the login page |
| SEC-10 | Low | **Backlog B-004:** first deployment |
| Docs 401 or 404 | Documentation | **Done:** `02-design.md` sections 3 and 10 now say 401. AC-6.1 is met |
| BUG-1 | Minor | Backlog B-003 |
| BUG-2 | Minor | Accepted: ADR-003 and ADR-004 replace the old wording in AC-1.2 and AC-2.1 |
| BUG-3 | Minor | Accepted: capital letter only |
| BUG-4 | Minor | Product owner deletes the two `throwaway/*` branches when convenient |

## 5. Fix list for the developer
**M-6 only.**
1. In `.github/workflows/ci.yml`, give the `backend` job's token read access to pull requests (`pull-requests: read`) and keep `contents: read`. Do not add any write permission. If you set `permissions` on the job, repeat `contents: read` there, because job permissions replace the ones at the top of the file.
2. Check whether any other step in the two jobs needs a permission that a private repository does not give by default. Write the answer in `03-dev-notes.md` section 12.
3. Do not open a pull request to test it. A green push run does not prove this fix: the proof is the CI run on the F-001 pull request itself.

After the fix only the Manager needs to run again. No product code changes, so the Tester and Security Tester do not. This is the third rework loop on the sign-off. If it fails again, the Manager stops and asks the product owner.

## 6. Product owner answers and what is left
| ID | Answer (2026-12-10) | Recorded as |
|---|---|---|
| PO-1 Phone check (AC-7.3, 7.5) | Defer to F-002. "we now focus on web app first then we do the mobile app" | Deferred, not passed. The delivery order is in the plan; mobile stays in scope |
| PO-2 Clean-machine timing (AC-1.6) | Defer to F-002 | Deferred, not passed |
| PO-3 Required CI checks (SEC-3, BR-11) | Not answered | **Not done. Needed before the merge** |
| PO-4 Repository visibility | Make it private | Looks done (API answers 404 without a login) |

**What you must do for PO-3, before the merge.** It does not hold up the developer.
1. Open GitHub → Settings → Rules → Rulesets → `protected`.
2. If the rules are active: turn on "Require status checks to pass", add `backend` and `frontend`, and save. Then SEC-3 is closed.
3. If GitHub says the rules are not enforced, or asks you to upgrade, your plan does not cover private repositories. Choose one and tell the Manager:
   - **A. Upgrade to GitHub Pro** and do step 2. It is the only choice that keeps the repository private and also enforces the rule.
   - **B. Make the repository public again** and do step 2. The security report with its open findings is then readable by anyone.
   - **C. Stay private on the free plan and check by hand:** you merge only when `backend` and `frontend` are both green on the pull request. GitHub will not stop a mistake, so SEC-3 stays open as a risk you accept.

I recommend C for now if you are the only person who can merge, and A before anyone else gets write access.

## 7. Plan update
Status set to: **Rework – developer** (M-6). Added to the plan: delivery order web first, then mobile; the list of items carried into F-002; two risks (M-6, phone checks moved later). The SEC-3 risk is updated. Next feature after sign-off: F-002 Authentication & roles.

One small leftover: the "Current status" section of `docs/PROJECT_CONTEXT.md` still says the Developer is about to start. The Manager corrects it at sign-off.

## 8. Pull request text (draft: do not open before sign-off)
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
> | US-8 Continuous integration | 8.1 to 8.5 | 8.2 to 8.5 pass. 8.1 passes for pushes; this pull request's own CI run is the proof for pull requests |
>
> The product owner deferred 1.6, 7.3 and the phone part of 7.5 on 2026-12-10: the web app comes first, then the mobile app. They have not been tested.
>
> ## Verdicts
> - **Test:** PASS WITH MINOR ISSUES. 116 backend and 62 front-end tests pass.
> - **Security:** PASS WITH RISKS. 0 Critical, 0 High, 3 Medium, 8 Low. SEC-1, SEC-2 and SEC-11 are entry conditions for F-002.
>
> ## Before merging
> 1. The `backend` and `frontend` checks are both green on this pull request.
> 2. SEC-3 is settled: both are required checks on `housing_society_1`, or the product owner has chosen another option in `06-manager-review.md` section 6.
>
> ## Documents
> `docs/features/F-001-project-setup/`: `01-requirements.md`, `02-design.md`, `03-dev-notes.md`, `04-test-report.md`, `05-security-report.md`, `06-manager-review.md`
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework, third loop: M-6 only) |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the fix list is in `06-manager-review.md` section 5, status Rework – developer |
| **Command** | `/next-step F-001` |
| **Waiting on you** | Nothing for the developer. **Before the merge:** PO-3, required CI checks. Your GitHub plan may not support them on a private repository; steps and choices are in `06-manager-review.md` section 6 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` sections 3 and 5 → `.github/workflows/ci.yml` → the latest note in `HANDOFF.md` (manager → developer, 2026-12-10 21:57).
> 2. Work on branch `feature/F-001-project-setup` (`git switch feature/F-001-project-setup`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status is Rework – developer and the working tree is clean. If not, stop and report BLOCKED.
> 4. Your task: fix M-6, so that CI also works for pull requests on a private repository → update `.github/workflows/ci.yml` and `03-dev-notes.md` (section 12), committed and pushed on the feature branch.
> 5. Focus on: M-6 only. Add `pull-requests: read`, keep `contents: read`, add no write permission. Watch out: permissions set on a job replace the ones at the top of the file. Do not open a pull request. A green push run does not prove the fix, so do not claim it does. Do not start the SEC items. The product owner may be running the app on ports 3000 and 8080: do not stop it.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager`, final sign-off round 4).
