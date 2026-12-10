# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 20:25 IST · **Mode:** C (final sign-off), round 1 · **Commit reviewed:** `0a4f082`
The earlier T-9 review (mode B, APPROVED) is in the git history of this file. Its items are closed: C-1 in `c2dfe0c`, M-2 by `DetachedEntityCrossSocietyIT`, M-3 in the dev notes. M-1 became SEC-1.

## Verdict: SENT BACK → developer (two small fixes). F-001 is not Done
The product code is sound: all tests pass, and there is no Critical or Major bug and no Critical or High security finding. Sign-off is held for two reasons:
1. **AC-1.4 fails.** The README's backend command for Git Bash, macOS and Linux does not work (M-4). I ran it in Git Bash and Linux; macOS was not run but uses the same command. No earlier stage found this.
2. **AC-1.6, AC-7.3 and part of AC-7.5 have no evidence.** They need a person with a phone and a clean machine (section 6).

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 10/10 scope points | ✅ | Q1 to Q8 answered by the product owner |
| Architect | ✅ | ✅ 47/47 ACs mapped | ✅ ADR-002 to ADR-005 | Docs text said 404 for prod; corrected to 401 in this review |
| Developer | ✅ | ⚠️ 16/16 tasks; T-14 and T-16 partly proven | ✅ registry, tests, notes | M-4 and M-5. T-9 commit messages do not follow the rule; history is not rewritten |
| Tester | ✅ | ⚠️ 47 ACs listed | ✅ | Marked AC-1.4 ⚠️ without running the bash commands. Did not run `next build` (M-5) |
| Security Tester | ✅ | ✅ 6/6 | ✅ | Strong evidence: real prod jar, two new test classes |

## 2. Traceability
✅ proven · ⚠️ evidence missing · ❌ fails. Test cases are `TC-<AC>-n` in `04-test-report.md`. "Mine" means I checked it in this review.

| Request point | US | AC | Task | Code / artefact | Test or evidence | Result |
|---|---|---|---|---|---|---|
| Monorepo | US-1 | 1.1 | T-1, T-16 | Root folders, `README.md` | TC-1.1-1 | ✅ |
| Local services | US-1 | 1.2 | T-2 | `compose.yaml` | TC-1.2-1; mine: 3 services healthy | ✅ |
| No secrets in code | US-1 | 1.3 | T-1, T-15 | `.env.example`, gitleaks | TC-1.3-1; security report section 3 | ✅ |
| Works on every OS | US-1 | 1.4 | T-16 | `README.md` | Mine: `mvnw` gives "command not found" in Git Bash and Linux | ❌ M-4 |
| Ignored files | US-1 | 1.5 | T-1 | `.gitignore` | TC-1.5-1; mine: outputs are ignored, but see M-5 | ✅ |
| Onboarding under 30 min | US-1 | 1.6 | T-16 | `README.md` | Only a warm run of about 3 min | ⚠️ PO-2 |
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
| Mobile on devices | US-7 | 7.3 | T-14 | `mobile/` | Jest (10) and Android bundle only | ⚠️ PO-1 |
| Translations | US-7 | 7.4 | T-11, T-13, T-14 | `packages/shared/i18n` | Component tests; mine: hi and mr in Chrome | ✅ |
| Devanagari | US-7 | 7.5 | T-11, T-13, T-14 | Test string, Noto fonts | Mine: web correct (`screenshots/web-chrome-*.png`). Android and iOS not seen | ⚠️ PO-1 |
| ₹ and dates, lint | US-7 | 7.6, 7.7 | T-11, T-12 | `format/`, `eslint.config.mjs` | `money.test.ts`, `date.test.ts`, `lint-rule.test.ts`; mine: lint, format and types clean | ✅ |
| CI | US-8 | 8.1 to 8.5 | T-15 | `ci.yml` | Runs 48531732676, 48532125537, 48532137074; mine: run 48550242934 green on HEAD in 78 s | ✅ |

**Total: 43 of 47 ✅, 3 ⚠️ (1.6, 7.3, 7.5), 1 ❌ (1.4).** BR-11 (a red build must not be merged) is not enforced on GitHub until SEC-3 is done.

## 3. Evidence I checked myself
- **Backend:** `mvn clean verify` on Windows: 116 tests, 0 failures (7 architecture + 109 integration).
- **116 against 117:** the security report is right. `backend/target` still held a report from 18:12 for a class named `TenantBypassIT`. That class is not in the code or in the git history. After a clean build the report is gone and the files add up to 116.
- **Front-end:** format, lint and type checks clean; 48 shared + 4 web + 10 mobile tests pass. The BUG-1 warning is still there.
- **Web in a real browser:** `next build` and `next start` with the backend jar, headless Chrome 158. English, Hindi and Marathi show "Connected" in under 1 second, and the conjuncts are whole. With the backend stopped the page shows "Not reachable". This was the production build, not `pnpm dev:web`.
- **CI:** run 48550242934 on `0a4f082` is green. The failed run on `381fee3` has the same code; only two documents changed after it. Its cause is not confirmed.
- **GitHub, public API:** the ruleset has no required status checks, and the repository is public.
- **README:** `mvnw` in Git Bash and in a Linux container gives exit 127. `./mvnw` in Git Bash on this PC failed 4 times out of 4 with "Permission denied". `.\mvnw.cmd` works.
- **Files opened:** `SecurityConfig`, `AuditedEntity`, `HspCorsProperties`, the `application*.yml` files, `ArchitectureRulesTest`, `NativeSqlTenancyIT`, `DocsDisabledIT`, `ci.yml`, `compose.yaml`. They match the SEC-1, 2, 3, 6, 8, 9 and 11 descriptions.
- **Not checked by me:** the prod-profile probing, the gitleaks and Trivy scans, and any phone.

## 4. Open items
These are the Manager's scheduling decisions. The product owner has not accepted any of them yet.

| ID | Type | Decision |
|---|---|---|
| M-4 | Minor bug, fails AC-1.4 | **Fix now** (developer) |
| M-5 | Minor: `next build` rewrites the tracked file `web/next-env.d.ts` (quote style), so the tree is dirty after a build | **Fix now** (developer) |
| SEC-1 | Medium | **F-002 design entry condition:** build rule for native SQL, registry warning, and a decision on row-level security before F-004 |
| SEC-2 | Medium | **F-002 design entry condition:** no unsafe default profile |
| SEC-11 | Low | **F-002 design entry condition:** soft-delete rule covers `AuditedEntity`, before the users table |
| SEC-3 | Medium | **Product owner, before the F-001 merge** (PO-3) |
| SEC-4, 5, 6, 8, 9 | Low | **Backlog B-003:** one hardening task, proposed as the first developer task of F-002 |
| SEC-7 | Low | **F-002 scope:** web security headers ship with the login page |
| SEC-10 | Low | **Backlog B-004:** first deployment |
| Docs 401 or 404 | Documentation | **Done:** `02-design.md` sections 3 and 10 now say 401. AC-6.1 is met |
| BUG-1 | Minor | Backlog B-003 |
| BUG-2 | Minor | Accepted: ADR-003 and ADR-004 replace the old wording in AC-1.2 and AC-2.1 |
| BUG-3 | Minor | Accepted: capital letter only |
| BUG-4 | Minor | Product owner deletes the two `throwaway/*` branches when convenient |

## 5. Fix list for the developer
1. **M-4, `README.md` lines 79, 93 and 132.** Give a command that works for each shell: `./mvnw` for macOS and Linux, `.\mvnw.cmd` for PowerShell and cmd, and one that works in Git Bash on this PC. Correct the troubleshooting line 140: running the command again does not help in Git Bash. Run each command as written and record the output in the dev notes.
2. **M-5, `web/next-env.d.ts`.** Commit the file as Next.js generates it and exclude it from Prettier. Proof: `git status` is clean after `next build`, and `pnpm format:check` passes.

Both fixes are small, so I will check them myself; the Tester and Security Tester do not need to run again unless product code changes.

## 6. Waiting on the product owner
| ID | What | How |
|---|---|---|
| PO-1 | Phone check (AC-7.3, 7.5) | `pnpm infra:up`, start the backend with `.\mvnw.cmd spring-boot:run` in `backend`, then `pnpm dev:mobile`. Open it in Expo Go on an Android phone or emulator and on the iPhone 13. Check "Connected", then the Hindi and Marathi lines. Put the screenshots in `screenshots/` |
| PO-2 | Clean-machine timing (AC-1.6) | Someone with only Docker, Java 21 and Node follows the README with a timer. Best done after M-4 is fixed |
| PO-3 | Required CI checks (SEC-3, BR-11) | GitHub → Settings → Rules → Rulesets → the `housing_society_1` ruleset → "Require status checks to pass" → add `backend` and `frontend` |
| PO-4 | Should the repository be public? | It is public now, including the security report. Decide before F-002 |

For PO-1 and PO-2 you can instead tell the Manager in writing to move the check to F-002. The AC is then recorded as deferred, not as passed. I recommend doing PO-1 now, because a font or network problem is cheapest to fix on this one screen.

## 7. Plan update
Status set to: **Rework – developer**. Backlog added: B-003, B-004. Risks added: none new; the SEC-1/2/11 and SEC-3 rows have their decisions. Next feature after sign-off: F-002 Authentication & roles.

## 8. Pull request text (draft: do not open before sign-off)
**Title:** `F-001: Project setup`

**Body:**

> ## Summary
> Foundation for HSP: a monorepo with a Spring Boot 4 API, a Next.js web app, an Expo mobile app and a shared TypeScript package. It includes society isolation, soft delete, audit fields, one error format, one list format, a generated API client, English/Hindi/Marathi support and CI. There are no business features or tables.
>
> ## Traceability
> | Story | ACs | Result |
> |---|---|---|
> | US-1 Monorepo and local environment | 1.1 to 1.6 | _fill in at sign-off (1.4, 1.6 open)_ |
> | US-2 Backend skeleton | 2.1 to 2.6 | Pass |
> | US-3 Database migrations | 3.1 to 3.5 | Pass |
> | US-4 Common base for every record | 4.1 to 4.6 | Pass |
> | US-5 Error and list format | 5.1 to 5.6 | Pass |
> | US-6 API contract and shared client | 6.1 to 6.6 | Pass |
> | US-7 Web and mobile skeletons | 7.1 to 7.7 | _fill in at sign-off (7.3, 7.5 open)_ |
> | US-8 Continuous integration | 8.1 to 8.5 | Pass |
>
> ## Verdicts
> - **Test:** PASS WITH MINOR ISSUES. 116 backend and 62 front-end tests pass.
> - **Security:** PASS WITH RISKS. 0 Critical, 0 High, 3 Medium, 8 Low. SEC-1, SEC-2 and SEC-11 are entry conditions for F-002.
>
> ## Before merging
> Add `backend` and `frontend` as required checks on `housing_society_1` (SEC-3).
>
> ## Documents
> `docs/features/F-001-project-setup/`: `01-requirements.md`, `02-design.md`, `03-dev-notes.md`, `04-test-report.md`, `05-security-report.md`, `06-manager-review.md`
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` (rework round 1: M-4 and M-5 only) |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: the fix list is in `06-manager-review.md` section 5, status Rework – developer |
| **Command** | `/next-step F-001` |
| **Waiting on you** | Does not block the developer, but blocks Done: PO-1 phone check (AC-7.3, 7.5), PO-2 clean-machine timing (AC-1.6), PO-3 required CI checks (SEC-3), PO-4 public or private repository. Details: `06-manager-review.md` section 6 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` sections 4 and 5 → `README.md` → the latest note in `HANDOFF.md` (manager → developer, 2026-12-10 20:25).
> 2. Work on branch `feature/F-001-project-setup` (`git switch feature/F-001-project-setup`). Never commit to `housing_society_1`.
> 3. Check before starting: the plan status is Rework – developer and the working tree is clean. If not, stop and report BLOCKED.
> 4. Your task: fix M-4 (README Maven wrapper commands) and M-5 (`web/next-env.d.ts` changes on every web build) → update `README.md`, the Prettier setup and `03-dev-notes.md` (round 2), committed and pushed on the feature branch.
> 5. Focus on: M-4 and M-5 only. Do not start SEC-1 to SEC-11 (scheduled for F-002, B-003 and B-004). Watch out: run every changed command as written, in PowerShell, in Git Bash and in a Linux container; in Git Bash on this PC `./mvnw` fails with "Permission denied" every time, while `mvnw.cmd` works. CI must be green.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `manager` for final sign-off; say Ready ❌ while PO-1 to PO-4 are open).
