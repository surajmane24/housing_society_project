# F-001 Project setup: Manager review
**Author:** manager · **Date:** 2026-12-10 20:42 IST · **Mode:** C (final sign-off), round 2 · **Commit reviewed:** `a752239`
Round 1 (SENT BACK for M-4 and M-5) is in the git history of this file, commit `5c68654`. The T-9 review (mode B) is older still.

## Verdict: M-4 and M-5 APPROVED. F-001 is NOT signed off: it waits on the product owner
No agent work is left. All tests pass, and there is no Critical or Major bug and no Critical or High security finding.
**44 of 47 ACs are proven.** AC-1.6, AC-7.3 and the phone part of AC-7.5 have no evidence, because they need a person with a phone and a clean machine (PO-1 and PO-2, section 6). The product owner has not answered, deferred or accepted any of PO-1 to PO-4.

## 1. Instruction compliance
| Stage | Followed previous handoff? | Input fully covered? | Golden rules | Notes |
|---|---|---|---|---|
| Business Analyst | ✅ | ✅ 10/10 scope points | ✅ | Q1 to Q8 answered by the product owner |
| Architect | ✅ | ✅ 47/47 ACs mapped | ✅ ADR-002 to ADR-005 | Docs text said 404 for prod; corrected to 401 in this review |
| Developer | ✅ | ⚠️ 16/16 tasks; T-14 and T-16 partly proven | ✅ registry, tests, notes | M-4 and M-5 fixed. The round 2 handoff says every command was run as written, but most had only `-v` runs; I ran the rest (section 3). T-9 commit messages do not follow the rule; history is not rewritten |
| Tester | ✅ | ⚠️ 47 ACs listed | ✅ | Marked AC-1.4 ⚠️ without running the bash commands. Did not run `next build` (M-5) |
| Security Tester | ✅ | ✅ 6/6 | ✅ | Strong evidence: real prod jar, two new test classes |

## 2. Traceability
✅ proven · ⚠️ evidence missing · ❌ fails. Test cases are `TC-<AC>-n` in `04-test-report.md`. "Mine" means I checked it in this review.

| Request point | US | AC | Task | Code / artefact | Test or evidence | Result |
|---|---|---|---|---|---|---|
| Monorepo | US-1 | 1.1 | T-1, T-16 | Root folders, `README.md` | TC-1.1-1 | ✅ |
| Local services | US-1 | 1.2 | T-2 | `compose.yaml` | TC-1.2-1; mine: 3 services healthy | ✅ |
| No secrets in code | US-1 | 1.3 | T-1, T-15 | `.env.example`, gitleaks | TC-1.3-1; security report section 3 | ✅ |
| Works on every OS | US-1 | 1.4 | T-16 | `README.md` | Mine: README start and test commands work in Git Bash, PowerShell and cmd; the start command works in Linux, where CI runs the tests. macOS not run (same script as Linux) | ✅ |
| Ignored files | US-1 | 1.5 | T-1 | `.gitignore` | TC-1.5-1; mine: outputs are ignored and the tree is clean after a web build | ✅ |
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
| CI | US-8 | 8.1 to 8.5 | T-15 | `ci.yml` | Runs 48531732676, 48532125537, 48532137074; mine: run 48575072709 green on `a752239` | ✅ |

**Total: 44 of 47 ✅, 3 ⚠️ (1.6, 7.3, 7.5), 0 ❌.** BR-11 (a red build must not be merged) is not enforced on GitHub until SEC-3 is done.

## 3. Evidence I checked myself
### Round 2 (commit `a752239`)
Each README command was run as written, from the repository root, in its own shell:

| Shell | `spring-boot:run` | `verify` |
|---|---|---|
| Git Bash, `./mvnw.cmd` | Started, health `UP` | 7 + 109 = 116 tests, 0 failures |
| PowerShell, `.\mvnw.cmd` | Started, health `UP` | 116 tests, 0 failures |
| cmd, `.\mvnw.cmd` | Started, health `UP` | 116 tests, 0 failures |
| Linux container, `./mvnw` | Started, health `UP` (empty Maven cache, so the wrapper download works too) | Not run locally; CI runs `./mvnw -B verify` on Linux, green |
| macOS, `./mvnw` | Not run: no machine | Not run |

- **Linux limits:** the container used a copy of the commit with the execute bit set by hand, because the copy came from Windows. Git stores `backend/mvnw` as `100755`, and CI runs it from a normal checkout. The container shared the network of the local PostgreSQL container.
- **Windows limits:** Maven was already downloaded, so this does not test a first run. PO-2 does.
- **M-5:** after `pnpm --filter ./web build`, `git status` is empty and `pnpm format:check` passes.
- **Front-end:** lint and type checks clean; 48 shared + 4 web + 10 mobile tests pass.
- **CI:** run 48575072709 on `a752239` is green.
- **GitHub, public API:** the ruleset on `housing_society_1` still has no required status checks, and the repository is still public.

### Round 1 (commit `0a4f082`)
- **Backend:** `mvn clean verify` on Windows: 116 tests, 0 failures (7 architecture + 109 integration).
- **116 against 117:** the security report is right. `backend/target` still held a report from 18:12 for a class named `TenantBypassIT`. That class is not in the code or in the git history. After a clean build the report is gone and the files add up to 116.
- **Front-end:** format, lint and type checks clean; 48 shared + 4 web + 10 mobile tests pass. The BUG-1 warning is still there.
- **Web in a real browser:** `next build` and `next start` with the backend jar, headless Chrome 158. English, Hindi and Marathi show "Connected" in under 1 second, and the conjuncts are whole. With the backend stopped the page shows "Not reachable". This was the production build, not `pnpm dev:web`.
- **CI:** run 48550242934 on `0a4f082` is green. The failed run on `381fee3` has the same code; only two documents changed after it. Its cause is not confirmed.
- **GitHub, public API:** the ruleset has no required status checks, and the repository is public.
- **README (before the fix):** `mvnw` in Git Bash and in a Linux container gives exit 127. `./mvnw` in Git Bash on this PC failed 4 times out of 4 with "Permission denied". `.\mvnw.cmd` works.
- **Files opened:** `SecurityConfig`, `AuditedEntity`, `HspCorsProperties`, the `application*.yml` files, `ArchitectureRulesTest`, `NativeSqlTenancyIT`, `DocsDisabledIT`, `ci.yml`, `compose.yaml`. They match the SEC-1, 2, 3, 6, 8, 9 and 11 descriptions.
- **Not checked by me:** the prod-profile probing, the gitleaks and Trivy scans, and any phone.

## 4. Open items
These are the Manager's scheduling decisions. The product owner has not accepted any of them yet.

| ID | Type | Decision |
|---|---|---|
| M-4 | Minor bug, fails AC-1.4 | **Closed** in `a752239`, verified in round 2 |
| M-5 | Minor: `next build` rewrites the tracked file `web/next-env.d.ts` (quote style), so the tree is dirty after a build | **Closed** in `a752239`, verified in round 2 |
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
None. M-4 and M-5 are closed. Only documents, the Prettier ignore list and a generated type file changed, so the Tester and Security Tester do not need to run again.

## 6. What the product owner must still do
| ID | Needed before | What | How |
|---|---|---|---|
| PO-1 | Done | Phone check (AC-7.3, 7.5) | 1. Run `pnpm infra:up`. 2. In a second terminal: `cd backend`, then `.\mvnw.cmd spring-boot:run`. 3. In a third terminal: `pnpm dev:mobile`. 4. Put the phones on the same Wi-Fi and allow Node and Java on private networks if Windows asks. 5. Open the app in Expo Go on an Android phone or emulator **and** on the iPhone 13. 6. Check that it says "Connected" and that the Hindi and Marathi test lines have no boxes or broken letters. 7. Save one screenshot per device in `docs/features/F-001-project-setup/screenshots/`, for example `android.png` and `iphone.png` |
| PO-2 | Done | Clean-machine timing (AC-1.6) | Someone whose PC has only Docker, Java 21 and Node clones the branch and follows `README.md` from the top with a timer, until backend, web and mobile run. Send the minutes, the operating system and any step that got stuck. The limit is 30 minutes |
| PO-3 | Merge | Required CI checks (SEC-3, BR-11) | GitHub → Settings → Rules → Rulesets → `protected` → "Require status checks to pass" → add `backend` and `frontend` → Save |
| PO-4 | F-002 | Should the repository be public? | It is public now, including the security report with its open findings. Answer "keep public", or go to GitHub → Settings → General → Danger Zone → Change visibility |

**The choice you have on PO-1 and PO-2:** do the check, or tell the Manager in writing to move it to F-002. A moved AC is recorded as deferred, not as passed. I recommend doing PO-1 now, because a font or network problem is cheapest to fix on this one screen. PO-2 is the easier one to defer.

## 7. Plan update
Status set to: **Blocked** (waiting on the product owner). Backlog and risks: nothing new. Next feature after sign-off: F-002 Authentication & roles.

## 8. Pull request text (draft: do not open before sign-off)
**Title:** `F-001: Project setup`

**Body:**

> ## Summary
> Foundation for HSP: a monorepo with a Spring Boot 4 API, a Next.js web app, an Expo mobile app and a shared TypeScript package. It includes society isolation, soft delete, audit fields, one error format, one list format, a generated API client, English/Hindi/Marathi support and CI. There are no business features or tables.
>
> ## Traceability
> | Story | ACs | Result |
> |---|---|---|
> | US-1 Monorepo and local environment | 1.1 to 1.6 | _fill in at sign-off (1.6 open)_ |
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
| **Next agent** | **You, the product owner** |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ❌ No agent can start yet: sign-off waits on you for PO-1 and PO-2. No developer work is open |
| **Command** | After your answers, run: `/next-step F-001` (→ `manager`, final sign-off round 3) |
| **Waiting on you** | **Before Done:** PO-1 phone check, PO-2 clean-machine timing (do them, or tell the Manager in writing to defer them to F-002). **Before the merge:** PO-3 required CI checks. **Before F-002:** PO-4 public or private repository. Steps: `06-manager-review.md` section 6 |

**Copy-paste prompt (after you have acted; fill in the brackets):**
> Use the **manager** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> My answers: PO-1: [screenshots are in `screenshots/` / defer to F-002]. PO-2: [minutes, operating system, where it got stuck / defer to F-002]. PO-3: [done / not yet]. PO-4: [keep public / made private].
> 1. Read first: `CLAUDE.md` → `06-manager-review.md` → the latest note in `HANDOFF.md` (manager → product owner, 2026-12-10 20:42).
> 2. Work on branch `feature/F-001-project-setup` (`git switch feature/F-001-project-setup`). Never commit to `housing_society_1`.
> 3. Check before starting: PO-1 and PO-2 are both answered above, and the working tree has no changes except new screenshots. If not, stop and report BLOCKED.
> 4. Your task: final sign-off round 3 → update `06-manager-review.md`, the plan and `HANDOFF.md`, committed and pushed on the feature branch; then prepare the pull request from section 8. Never merge it.
> 5. Focus on: AC-1.6, AC-7.3 and AC-7.5 only; check PO-3 in the GitHub ruleset. A deferred AC is recorded as deferred, not as passed. M-4 and M-5 are closed. Watch out: if product code or `housing_society_1` changed since `a752239`, re-run the tests.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
