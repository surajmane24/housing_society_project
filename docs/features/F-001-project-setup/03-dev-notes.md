# F-001 Project setup: Developer notes
**Author:** developer · **Date:** 2026-12-10 · **Round:** 1 · **State:** DEV DONE (T-1 to T-16 implemented). Open items for people are in §7.

## 1. Task checklist
- [x] T-1 Repo scaffolding (`87c280c`)
- [x] T-2 Local services (`3f8eda3`). Now verified: `docker compose` stack (PostgreSQL, SeaweedFS, Mailpit) was running and `healthy` on this PC (see §5)
- [x] T-3 Backend skeleton (`3fe0ce5`)
- [x] T-4 Backend test harness (`dd55e29`)
- [x] T-5 Request id and logging (`4c87048`)
- [x] T-6 Security baseline (`c96dc0b`)
- [x] T-7 Error model (`940cbdc`)
- [x] T-8 Pagination (`07078f3`)
- [x] T-9 Base entity, society scoping, audit, soft delete, locking (`c2dfe0c`, committed under the message "commit 1 - Developer-1"; Manager condition C-1 is met, no rewrite)
- [x] T-10 OpenAPI + export (`551a687`)
- [x] T-11 packages/shared (`957a211`)
- [x] T-12 Lint, format, typecheck (`3871513`)
- [x] T-13 Web skeleton (`17a3e88`)
- [x] T-14 Mobile skeleton (`1d1b763`, `c9c2e92`). Device checks are open (see §7)
- [x] T-15 CI (`239d89a` … `4312891`, test-order fix `96ef21a`)
- [x] T-16 Onboarding pass (`240e847`). Timed run on this Windows PC is done; a run by a person on a clean machine is still open (see §7)

M-3 (Manager review): this file's T-9 line and the stale `HANDOFF.md` note are corrected.

## 2. Files created / changed (T-10 to T-16)
**Backend**
- `common/json/OpenApiConfig` (BigDecimal = string/decimal, `Problem`, `FieldError`, `Health` schemas, API info)
- Tests: `OpenApiSpecExportIT` (writes `packages/shared/api/openapi.json`, asserts health present and no `_test` path), `OpenApiMoneySchemaIT`
- `ProductionProfileConfigIT`: now keeps the plain log format (found by CI, see §6)
- `backend/mvnw` marked executable in git (needed on the Linux CI runner)

**Shared (`packages/shared`)**: `package.json`, `tsconfig.json`, `vitest.config.ts`; `api/` (`openapi.json`, `schema.d.ts`, `client.ts`, `errors.ts`, `hooks/useHealth.ts`, `index.ts`); `validation/paging.ts`; `constants/`; `i18n/` (`createI18n`, `languages`, `locales/en|hi|mr.json`); `format/` (`money.ts`, `date.ts`); tests next to each; `test/lint-rule.test.ts` + `test-fixtures/uses-fetch.ts`.

**Web (`web/`)**: Next 16 App Router, Tailwind 4, shadcn-style `card`, `badge`, `select`, `providers.tsx`, `StarterStatus`, `lib/i18n.ts`, Vitest + RTL tests.

**Mobile (`mobile/`)**: Expo SDK 58 + Expo Router, `app.config.ts`, `metro.config.js`, `providers.tsx`, `StarterStatus`, `config/apiBaseUrl.ts`, `lib/language.ts`, jest-expo tests.

**Root**: `scripts/api-sync.mjs`, `eslint.config.mjs`, `.prettierrc`, `.prettierignore`, `package.json` scripts (`api:sync`, `lint`, `format`, `format:check`, `typecheck`, `test`, `dev:web`, `dev:mobile`) and a pnpm override that pins one React version (19.3.0) for web, mobile and shared. `.github/workflows/ci.yml`, `.github/dependabot.yml`, README (all sections), `docs/FEATURE_REGISTRY.md`.

## 3. Reuse
- Reused: `HspException`/`ProblemFactory` shape (the TS `ApiError` mirrors it), `PageQuery` rules (zod `pageQuerySchema` mirrors them), `AbstractIntegrationTest` for the new ITs, `MoneyJacksonConfig` (the OpenAPI schema now matches it).
- New reusable components: all rows added to `docs/FEATURE_REGISTRY.md` (shared client, `useHealth` pattern, i18n, format, validation, lint rule, web/mobile providers, backend OpenAPI config). **Registry updated: yes.**

## 4. How to run / test locally
```
copy .env.example .env            # PowerShell: Copy-Item .env.example .env
pnpm install
pnpm infra:up                     # PostgreSQL 16, S3 (SeaweedFS), Mailpit
cd backend && .\mvnw.cmd spring-boot:run     # bash: ./mvnw spring-boot:run   -> http://localhost:8080/actuator/health
pnpm dev:web                      # http://localhost:3000
pnpm dev:mobile                   # Expo: scan the QR code with Expo Go
pnpm api:sync                     # after any API change; commit packages/shared/api
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test
cd backend && .\mvnw.cmd verify   # needs Docker (Testcontainers)
```
No seed data and no users exist yet (F-002). The ITs create their own records through `/api/v1/_test/records` (test classpath only).

## 5. Build and test results (2026-12-10, Windows, Java 21, Node 24.11, pnpm 10.0.0)
| Part | Command | Result |
|---|---|---|
| Backend | `mvn verify` (also in a Linux container with `TZ=UTC`, and on GitHub Actions) | **BUILD SUCCESS, 82 tests, 0 failed** (7 ArchUnit + 75 integration on PostgreSQL 16). Also passes in reverse class order |
| shared | `vitest run --coverage` | 48 passed. Coverage 95.3% statements, 98.7% lines |
| web | `vitest run --coverage` | 4 passed. 80.5% statements (shadcn `ui/` files excluded) |
| mobile | `jest --coverage` | 10 passed. 94.1% statements |
| Lint / format / types | `pnpm lint`, `format:check`, `typecheck` | all clean |
| Web production build | `next build` | success (static `/`) |
| Mobile bundle | `expo export --platform android` | success (Metro resolves `@hsp/shared` in the monorepo) |
| Live check | backend `spring-boot:run` against the compose stack | `/actuator/health` = `UP` with `db: UP`; response has `X-Request-Id` and `Access-Control-Allow-Origin: http://localhost:3000` for that origin |
| Local services | `pnpm infra:up` | postgres, s3 (SeaweedFS), mailpit all `healthy` (the stack was already up for 57 min; `up --wait` returned in 1.5 s). This resolves the "S3 image unverified" point of T-2 |
| CI (GitHub Actions) | run on `96ef21a` | **green: backend 81 s, frontend 31 s** (budget 15 min). Link: https://github.com/surajmane24/housing_society_project/actions/runs/48531732676 |

**CI gate proof (AC-8.2, 8.3, 6.3).** Two throwaway branches were pushed, from the green commit:
- (a) `throwaway/F-001-ci-proof-failing-test`: one expected value changed in `money.test.ts`. CI-A: failed at the test step (§8).
- (b) `throwaway/F-001-ci-proof-contract-drift`: API title changed in `OpenApiConfig` without `pnpm api:sync`. CI-B: failed at the contract step (§8).
The branches stay on the remote (CLAUDE.md forbids deleting branches); the product owner can delete them.

**Fresh-clone run on this Windows PC (AC-1.4, 1.6), timed:** clone 2 s, `pnpm install --frozen-lockfile` 87 s, lint + format check + typecheck 16 s, `pnpm test` 20 s, backend start about 25 s. Total about 3 minutes on a machine that already has Java, Maven and Docker images cached. It is not a clean-machine time.

## 6. Deviations from the design, and findings
- **S3 image: SeaweedFS** (from T-2, now verified healthy). Unchanged.
- **T-9 `HspRepositoryFactoryBean` instead of `repositoryBaseClass`**, plus three extra safety guards. Already accepted by the Manager.
- **Actuator group in the OpenAPI spec:** the design said "actuator group only". Springdoc 3 puts `/actuator` and `/actuator/health` in the one default spec, so there is no separate group. The `Health` response is documented by `OpenApiConfig` so the generated client is typed. Harmless; the `/actuator` root link is also in the spec.
- **`api:sync` runs the full export IT through failsafe** (`-Dit.test=OpenApiSpecExportIT`, `-Dsurefire.skip`). On Windows it goes through `cmd.exe /c .\mvnw.cmd`; Node cannot spawn `.cmd` files directly.
- **Versions:** the tool versions in the design were "expected" ones; real ones are Next 16.5, Expo SDK 58.1 (React Native 0.88, React 19.3.0), Vitest 5, TypeScript 5.9 (TypeScript 7 exists but `openapi-typescript` and the Expo and Next toolchains expect 5.x), Zod 4, i18next 27, react-i18next 18.
- **React pinned to one version** by a root `pnpm.overrides`; two copies break React Native.
- **Web `select` is hand-written in the shadcn new-york style** on `radix-ui` (the CLI needs an interactive terminal). Same code the CLI would generate; `components.json` is present so `shadcn add` works.
- **Mobile language switch is a row of buttons**, not a dropdown (there is no native select in React Native). Same behaviour.
- **"API: connected" text** is "API: Connected" (translation key, capitalised).
- **Web language starts in English on the first render** and switches to the saved or browser language in an effect, to avoid a hydration mismatch.
- **Bug found by CI, fixed (`96ef21a`):** `ProductionProfileConfigIT` starts a context with the `prod` profile, which switches the whole JVM to JSON logging. When it ran before `ErrorHandlingIT` in the CI file order, that test (which reads the plain log) failed. It passed locally because of the local class order. The prod IT now overrides the log format; verified in reverse class order. CI now prints failing tests and Maven errors as annotations so a red run can be read without downloading logs.
- **M-1 (Manager), native SQL bypasses `@TenantId`:** not done here; it is for the F-002 design as the Manager decided.

## 7. Known limitations / open items for a person
1. **AC-7.3 and AC-7.5 on devices are not done.** I cannot run an emulator or a phone. Needed: open the app in Expo Go on the Android phone/emulator and the iPhone 13 (`pnpm dev:mobile`), confirm "Connected" and the Devanagari lines (क्षत्रिय, ज्ञान, श्री / ळ, क्ष, ज्ञ) without broken letters, take screenshots, and put them in this folder (`screenshots/`). Also check the web page in a real browser (Chrome) the same way. The component tests and the Android Metro export pass, but only a device proves the font shaping.
2. **Branch protection (BR-11, R-8)** on `housing_society_1`: owner action on GitHub (require checks `backend` and `frontend`).
3. **gitleaks** runs in CI (green). It uses the free action; if the repository moves to an organisation it needs a licence key.
4. **AC-1.6 (under 30 minutes, clean machine):** only a warm-machine run (about 3 min) was measured. A real first-time install by a person is still worth timing.
5. Maven wrapper first download can fail once with "access denied" on this PC (antivirus); the README troubleshooting says "run it again" for `mvnw.cmd` only. In Git Bash use `./mvnw.cmd`: `./mvnw` always fails there (round 2, M-4).
6. No `gh` CLI: CI results were read through the unauthenticated GitHub API (60 requests/hour; the limit was hit once, so the two proof runs were read about 30 minutes late).
7. A record deleted earlier in the same transaction is still returned by `findById` until the transaction ends. Jobs for several societies must call `runAs` per society outside a transaction. (From T-9, unchanged.)

## 8. CI gate evidence
| Proof | Branch / commit | Run | Result |
|---|---|---|---|
| (a) failing test | `throwaway/F-001-ci-proof-failing-test` @ ce30221 | https://github.com/surajmane24/housing_society_project/actions/runs/48532125537 | **frontend job failed at the step named "test · vitest (shared, web) and jest-expo (mobile)"**; backend job green |
| (b) contract not regenerated | `throwaway/F-001-ci-proof-contract-drift` @ 4741813 | https://github.com/surajmane24/housing_society_project/actions/runs/48532137074 | **backend job failed at "contract · API contract must be committed"** with the message: API contract changed but packages/shared/api was not regenerated. Run "pnpm api:sync" and commit.; frontend job green |
| green reference | `feature/F-001-project-setup` @ 96ef21a | https://github.com/surajmane24/housing_society_project/actions/runs/48531732676 | backend 81 s, frontend 31 s |

## 9. Self-verification
| ID | Status | Evidence |
|---|---|---|
| T-1 … T-9 | ✅ | §1; Manager review of T-9 approved |
| T-10 | ✅ | `OpenApiConfig`, `OpenApiSpecExportIT` (spec exported, no `_test` path, health present), `OpenApiMoneySchemaIT` (BigDecimal = string/decimal), `scripts/api-sync.mjs` run on Windows: `pnpm api:sync` OK |
| T-11 | ✅ | 48 Vitest tests: ApiError mapping with field errors, NETWORK_ERROR, Authorization header, Accept-Language, formatInr table incl. rejects, IST date rollover, zod paging, i18n fallback, useHealth |
| T-12 | ✅ | `eslint.config.mjs`; `packages/shared/test/lint-rule.test.ts` proves fetch, window.fetch, globalThis.fetch, XMLHttpRequest, axios are flagged and `api/` is not |
| T-13 | ✅ | `StarterStatus.test.tsx` (4 tests: connected, not reachable, Hindi switch with fallback, saved language); `next build` OK |
| T-14 | ⚠️ | jest-expo tests (10) and `expo export` pass; device checks (Android, iPhone) not done: §7.1 |
| T-15 | ✅ | `ci.yml`, `dependabot.yml`, badge; CI green on `96ef21a`; both failing-branch proofs in §8 |
| T-16 | ⚠️ | README complete, registry updated, timed warm run; clean-machine run by a person open (§7.4) |
| AC-1.1 | ✅ | root folders + README |
| AC-1.2 | ✅ | `pnpm infra:up`: 3 services healthy |
| AC-1.3 | ✅ | `.env.example`; gitleaks step green in CI |
| AC-1.4 | ⚠️ | everything run on Windows via PowerShell/Git Bash; macOS/Linux covered by CI (Linux) only |
| AC-1.5 | ✅ | `.gitignore`; `git status` clean after builds |
| AC-1.6 | ⚠️ | about 3 min warm; see §7.4 |
| AC-2.x, 3.x, 4.x, 5.x | ✅ | backend ITs, see earlier notes and the Manager's T-9 review; full build green on Windows, Linux container and CI |
| AC-6.1 | ✅ | `OpenApiSpecExportIT`, `DocsDisabledIT`, `ProductionProfileConfigIT` |
| AC-6.2 | ✅ | `pnpm api:sync` produces `openapi.json` + `schema.d.ts` |
| AC-6.3 | ✅ | run 48532137074 failed with the regenerate message (§8) |
| AC-6.4 | ✅ | `client.test.ts` (token, no token, base URL, language) |
| AC-6.5 | ✅ | `client.test.ts` (problem+json, non-JSON, network) |
| AC-6.6 | ✅ | all five folders with tests; web and mobile import `@hsp/shared/*` |
| AC-7.1 | ✅ | `StarterStatus.test.tsx` (web) through `createHspClient` |
| AC-7.2 | ✅ | web and mobile tests "Not reachable" |
| AC-7.3 | ⚠️ | Android bundle builds; device run open (§7.1) |
| AC-7.4 | ✅ | tests: Hindi/Marathi switch, English fallback; no hard-coded text |
| AC-7.5 | ⚠️ | strings present and tested; visual check on devices open (§7.1) |
| AC-7.6 | ✅ | `money.test.ts`, `date.test.ts` |
| AC-7.7 | ✅ | `pnpm lint`, `format:check`, `typecheck` clean; lint-rule test |
| AC-8.1 | ✅ | `ci.yml` backend + frontend jobs, green run |
| AC-8.2 | ✅ | run 48532125537 names the failed step (§8) |
| AC-8.3 | ✅ | run 48532137074 (§8) |
| AC-8.4 | ✅ | 81 s backend, 31 s frontend |
| AC-8.5 | ✅ | no secrets in the workflow; badge in README |

## 10. Rework round 2 (2026-12-10): M-4 and M-5

| ID | Status | Evidence |
|---|---|---|
| M-4 | ✅ | README now has a wrapper table per shell (Prerequisites) and explicit commands at the run, test and command-table places; troubleshooting corrected (3 lines) |
| M-5 | ✅ | `web/next-env.d.ts` committed as Next writes it (double quotes); `web/next-env.d.ts` added to `.prettierignore`. After `pnpm --filter ./web build`, `git status` shows no change to it; `pnpm format:check` passes |

**Cause of the Git Bash failure.** `./mvnw` (a shell script) downloads Maven to a temp folder and `mv`s it into `~/.m2/wrapper/dists/...`. On Windows that `mv` fails with "Permission denied" and "fail to move MAVEN_HOME". `mvnw.cmd` uses a different folder hash and works. Not a file-mode problem (`backend/mvnw` is `100755` in git). Fix is documentation: on Windows use `mvnw.cmd` in every shell.

**Commands run as written (each in its own shell):**

| Shell | Command | Result |
|---|---|---|
| PowerShell | `.\mvnw.cmd -v` (in `backend`) | Apache Maven 3.9.11 |
| Git Bash (Windows) | `./mvnw.cmd -v` | Apache Maven 3.9.11, Java 21.0.9 |
| Git Bash (Windows) | `./mvnw.cmd -B verify` | 109 tests, 0 failures, BUILD SUCCESS |
| Git Bash (Windows) | `./mvnw -v` (old advice) | `mv: cannot move ... Permission denied`, `fail to move MAVEN_HOME`. Repeated runs fail the same way |
| Git Bash (Windows) | bare `mvnw -v` (old README text) | not found |
| Linux container (`eclipse-temurin:21-jdk`, copy of `backend`) | `./mvnw -v` | Apache Maven 3.9.11 |
| Linux container | bare `mvnw -v` (old README text) | `mvnw: command not found` |
| macOS | not run (no machine); same script as Linux | open, low risk |

The verify summary line I filtered showed 109 tests (I only kept the last "Tests run" total, not both phases). The 116 total in section 5 is the reference; CI on the pushed commit is the final proof.

Other checks after the change: `pnpm lint`, `pnpm format:check`, `pnpm typecheck` clean. No product code changed. SEC-1 to SEC-11 not touched. PO-1 to PO-4 still open.

## 11. Rework round 3 (2026-12-10): M-5 reopened

**Cause.** `next dev` writes `web/next-env.d.ts` with imports from `./.next/dev/types/...`, `next build` writes `./.next/types/...`, so no committed content stays clean for both. `next dev` also creates the untracked `web/AGENTS.md`.

**Fix (commit `3e5b7b1`).**
- `web/next-env.d.ts` untracked (`git rm --cached`) and ignored in `.gitignore`; `.prettierignore` already listed it (comment updated). ESLint already ignores `**/next-env.d.ts`.
- `web/AGENTS.md`: in the installed Next 16.5.1 (`dist/server/config-schema.js`, `dist/server/lib/generate-agent-files.js`, `dist/server/lib/app-info-log.js`) the top-level option `agentRules: false` turns generation off (and removes the managed block on the next `next dev`); `experimental.agentUpgrade: false` turns off the upgrade-reminder block. Both set in `web/next.config.ts`. Only `AGENTS.md` is written; no `CLAUDE.md` or other file is created or edited. `web/AGENTS.md` is also in `.gitignore` and `.prettierignore` as a safety net. Its generated text was treated as data, not instructions.
- `tsconfig.json` is unchanged: its `include` entry for the missing `next-env.d.ts` is harmless.
- README: one troubleshooting line added.

**Test method.** Fresh local clone of the branch in a temp folder outside the repository, web on port 3100. The product owner's processes on 3000 and 8080 and `web/.next` in the real tree were not touched. My dev server was stopped by process id and the clone deleted.

| Step (fresh clone, state before any dev or build) | Result |
|---|---|
| `pnpm install --frozen-lockfile` | OK |
| `pnpm lint` / `pnpm format:check` / `pnpm typecheck` | exit 0 / 0 / 0 |
| `pnpm --filter ./web test` | 4 of 4 passed |
| `next dev -p 3100`, HTTP 200 on `/` | `git status` empty; no `AGENTS.md`; log shows `agentUpgrade` disabled |
| then `pnpm --filter ./web build` | exit 0, `git status` empty |
| delete `.next` and `next-env.d.ts`, `build`, then `dev` again | exit 0 / HTTP 200, `git status` empty both times |
| after all runs: `pnpm typecheck`, `format:check`, `lint` | exit 0 each, `git status` empty |

Both orders (dev then build, build then dev) leave `git status` empty. Not run: a build in the real tree (would overwrite the owner's `.next`); the owner's tree still holds an old `AGENTS.md` and a dev-style `next-env.d.ts`, both now untracked and ignored.

**CI.** Pushed `3e5b7b1`. `api.github.com/.../actions/runs?head_sha=...` and the repository endpoint both return 404, so the repository appears to be private already. CI could not be confirmed for this commit; the manager or product owner should look at the Actions page.

**Product owner answers (recorded, no AC marked by me):** PO-1 "Defer to F-002" (note: "we now focus on web app first then we do the mobile app"); PO-2 "Defer to F-002"; PO-4 "Make it private" (owner does it on GitHub); PO-3 not answered.

## 12. Rework round 4 (2026-12-10): M-6 CI on pull requests in a private repository

**Cause.** `gitleaks-action` v2 calls `GET /repos/{owner}/{repo}/pulls/{n}/commits` on a pull request. On a private repository that call needs "Pull requests: read"; the workflow token only had `contents: read`.

**Fix.** `ci.yml`: added `pull-requests: read` to the top-level `permissions`. No job sets its own `permissions`, so this applies to both jobs. No write permission added. Checked the other steps (checkout, setup-*, upload-artifact, contract check): none calls the pull request API.

**Proof.** Not proven yet. A push run does not exercise the pull-request path. It is proven by the first pull request into `housing_society_1`: the `secrets · gitleaks` step must be green there.
