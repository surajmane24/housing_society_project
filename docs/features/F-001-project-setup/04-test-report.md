# F-001 Project setup: Test report
**Author:** tester · **Date:** 2026-12-10 · **Build/commit:** `da5ec62` + one new test file · **Round:** 1

## Verdict: PASS WITH MINOR ISSUES
No Critical or Major defect. Open items: device-only ACs (7.3, 7.5) and the clean-machine timing (1.6) need a person; 4 minor observations (section 2).

## 1. AC coverage
Legend: Auto = automated test I re-ran, Manual = checked by me by command, Dev-evidence = taken from the developer's recorded CI runs (not re-run by me).

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| 1.1 | TC-1.1-1 root folders + README | manual | ✅ | `backend web mobile packages/shared docs README.md` present |
| 1.2 | TC-1.2-1 3 services healthy | manual | ✅ | `docker ps`: postgres, s3 (SeaweedFS, ADR-004 replaces MinIO), mailpit all healthy |
| 1.3 | TC-1.3-1 no secrets; `.env.example` | manual + CI | ✅ | regex scan of config/source finds none; `.env.example` has local-only defaults; gitleaks green in dev run |
| 1.4 | TC-1.4-1 Windows | manual | ⚠️ | Whole run on Windows (PowerShell + Git Bash). macOS/Linux: only CI (Linux). Not run by me on mac |
| 1.5 | TC-1.5-1 git status after build | manual | ✅ | `git status` after verify, pnpm test, api:sync: only my new test file |
| 1.6 | TC-1.6-1 under 30 min clean machine | manual | ⚠️ | Only warm run (~3 min, dev). Needs a person on a clean machine |
| 2.1 | TC-2.1-1 start, connects to DB, no errors | manual | ✅ | prod jar started against compose DB; log has 0 "error" lines |
| 2.2 | TC-2.2-1 health without token | API | ✅ | `HealthAndFlywayIT`; live prod: `GET /actuator/health` 200 `{"status":"UP"}` |
| 2.3 | TC-2.3-1 package layout | auto | ✅ | `ArchitectureRulesTest` 7/7 |
| 2.4 | TC-2.4-1 request id generated/reused/in log | auto + live | ✅ | `RequestIdIT` 6/6; live: sent `X-Request-Id: abc-123`, got the same back |
| 2.5 | TC-2.5-1 profile by env var | auto + live | ✅ | `ProductionProfileConfigIT`; live jar with `SPRING_PROFILES_ACTIVE=prod` (JSON logs) |
| 2.6 | TC-2.6-1 `mvn verify` | auto | ✅ | BUILD SUCCESS, 7 unit + 77 IT = 84 tests, 0 failed |
| 3.1 | TC-3.1-1 Flyway on empty DB | auto | ✅ | `HealthAndFlywayIT` |
| 3.2 | TC-3.2-1 edited migration fails | auto | ✅ | `FlywayChecksumIT` |
| 3.3 | TC-3.3-1 real PostgreSQL 16, no H2 | auto + grep | ✅ | Testcontainers in all ITs; no `h2` in `pom.xml` |
| 3.4 | TC-3.4-1 naming rule in README | manual | ✅ | README migrations section (dev T-16); read |
| 3.5 | TC-3.5-1 no business tables | manual | ✅ | only `V1__baseline.sql` in jar; test table lives in test classpath only |
| 4.1 | TC-4.1-1 id, timestamps, `system` actor | auto | ✅ | `BaseEntityIT` 15/15 |
| 4.2 | TC-4.2-1 update changes only updated_* | auto | ✅ | `BaseEntityIT` |
| 4.3 | TC-4.3-1 soft delete | auto | ✅ | `BaseEntityIT` |
| 4.4 | TC-4.4-1 no society refused | auto | ✅ | `SocietyIsolationIT.withoutASociety...` |
| 4.5 | TC-4.5-1..3 isolation; M-2 detached | auto | ✅ | `SocietyIsolationIT` 7/7; NEW `DetachedEntityCrossSocietyIT` 2/2 (save and delete of a society-B entity under society A leave B's row unchanged) |
| 4.6 | TC-4.6-1 concurrent edit 409 | auto | ✅ | `BaseEntityIT` / `ErrorHandlingIT` |
| 5.1 | TC-5.1-1 problem+json shape, code | auto + live | ✅ | `ErrorHandlingIT` 15/15; live 401 body has type/title/status/detail/instance/code/requestId |
| 5.2 | TC-5.2-1 field errors | auto | ✅ | `ErrorHandlingIT` |
| 5.3 | TC-5.3-1 500 generic, no stack | auto | ✅ | `ErrorHandlingIT` |
| 5.4 | TC-5.4-1 page shape, size 100, bad sort, size 1000 | auto | ✅ | `PagingIT` 14/14 |
| 5.5 | TC-5.5-1 hi/mr and fallback | auto | ✅ | `ErrorHandlingIT` |
| 5.6 | TC-5.6-1 test endpoint absent in prod | auto + live | ✅ | jar has 0 `testsupport/testmigration/testrecord/TestProbe` entries; live prod `/api/v1/_test/records` = 401 (no route) |
| 6.1 | TC-6.1-1 docs on in dev, off/login in prod | auto + live | ✅ | `DocsDisabledIT`; live prod `/v3/api-docs` and `/swagger-ui` = 401 |
| 6.2 | TC-6.2-1 `pnpm api:sync` | manual | ✅ | ran on Windows, success |
| 6.3 | TC-6.3-1 re-sync leaves no diff; CI fails on drift | manual + dev-evidence | ✅ | `git status` clean after `pnpm api:sync`; CI run 48532137074 (dev-recorded) failed at contract step |
| 6.4 | TC-6.4-1 base URL, bearer hook | auto | ✅ | shared `client.test.ts` |
| 6.5 | TC-6.5-1 typed ApiError | auto | ✅ | shared `client.test.ts` |
| 6.6 | TC-6.6-1 five folders, tests, web+mobile import | auto | ✅ | shared 48 tests pass; folders present |
| 7.1 | TC-7.1-1 web shows HSP + connected | auto | ⚠️ | `StarterStatus.test.tsx` passes (4); not opened in a real browser by me |
| 7.2 | TC-7.2-1 not reachable, no crash | auto | ✅ | web + mobile tests |
| 7.3 | TC-7.3-1 Android + iPhone via Expo Go | manual | ⚠️ | No device and no screenshots. Only jest and Android Metro export (dev) |
| 7.4 | TC-7.4-1 keys, hi/mr switch, fallback | auto | ✅ | shared i18n + web/mobile tests |
| 7.5 | TC-7.5-1 Devanagari rendering | manual | ⚠️ | strings are tested; visual check on web/Android/iOS not done |
| 7.6 | TC-7.6-1 ₹ grouping, `10-Dec-2026` IST | auto | ✅ | `money.test.ts`, `date.test.ts` pass |
| 7.7 | TC-7.7-1 lint/format/typecheck; fetch lint rule | auto | ✅ | `pnpm lint`, `format:check`, `typecheck` clean; `lint-rule.test.ts` |
| 8.1 | TC-8.1-1 CI builds all four parts | dev-evidence | ✅ | `ci.yml` read; green run 48531732676 |
| 8.2 | TC-8.2-1 failed step is named | dev-evidence | ✅ | run 48532125537 |
| 8.3 | TC-8.3-1 contract failure fails CI | dev-evidence | ✅ | run 48532137074 |
| 8.4 | TC-8.4-1 under 15 min | dev-evidence | ✅ | 81 s + 31 s. My local full backend verify: about 4 min |
| 8.5 | TC-8.5-1 no prod secrets; badge | manual | ✅ | workflow read, README badge present |

Edge cases: E-2 (DB down), E-1 (port busy) were not exercised by me; E-8 (size 1000) covered by `PagingIT`.

## 2. Defects
No Critical or Major. Minor observations (no BUG blocking):
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor | Mobile jest worker does not exit cleanly | `pnpm test` | clean exit | "A worker process has failed to exit gracefully" warning (tests pass) | `mobile/` jest tests, open timer/handle |
| BUG-2 | Minor | Requirement wording says MinIO and Spring Boot 3.x | read AC-1.2, AC-2.1 | as written | Implementation uses SeaweedFS (ADR-004) and Boot 4 (ADR-003). Decisions are recorded; requirements text is stale, not the code | `01-requirements.md` |
| BUG-3 | Minor | "API: Connected" capitalisation | AC-7.1 says "API: connected" | exact text | "API: Connected" (translation key); already in dev notes | web/mobile en.json |
| BUG-4 | Minor | Gate-proof branches remain on remote | n/a | cleanup | 2 `throwaway/F-001-ci-proof-*` branches, owner to delete | GitHub |

## 3. Automated tests added
- `backend/src/test/java/com/hsp/common/tenancy/DetachedEntityCrossSocietyIT.java` (M-2): `saveOfDetachedEntityFromAnotherSocietyDoesNotChangeIt`, `deleteOfDetachedEntityFromAnotherSocietyDoesNotDeleteIt`. Both pass (the repository safety guards hold). No dev test was changed.
- No Playwright/Maestro added: the only screen is the starter page and there is no running mobile/browser environment here; component tests exist. Recommend a Playwright smoke test when F-002 adds real flows.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend `mvnw.cmd verify` (Windows, Docker Testcontainers) | 84 (7 ArchUnit + 77 IT) | 84 | 0 |
| shared vitest | 48 | 48 | 0 |
| web vitest | 4 | 4 | 0 |
| mobile jest | 10 | 10 | 0 |
| lint / format:check / typecheck | 3 commands | 3 | 0 |
| `pnpm api:sync` | diff check | no diff | - |
| Prod-profile jar start | live | health 200 UP (no components), docs 401, test endpoint 401, error body problem+json, request id echoed | - |
No earlier features exist; nothing else to regress.

## 5. Notes / observations
- Not re-run by me: `next build`, `expo export`, the CI runs (read from developer's links).
- Safe default: M-1 (native SQL bypasses `@TenantId`) stays an F-002 design item for the Security Tester to look at.
- Outstanding for a person: AC-7.3/7.5 device screenshots (`screenshots/` folder), AC-1.6 clean-machine timing, branch protection, branch cleanup.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-001 Project setup, `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` |
| **Ready to start?** | ✅ Yes |
| **Command** | `/next-step F-001` |
| **Waiting on you** | Device screenshots for AC-7.3/7.5 (not blocking security review) |

**Copy-paste prompt:**
> Use the **security-tester** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> 1. Read `CLAUDE.md`, `01-requirements.md`, `02-design.md` §7, `03-dev-notes.md`, `04-test-report.md`, last `HANDOFF.md` note.
> 2. Branch `feature/F-001-project-setup`. Focus: security baseline (public endpoints, CORS, headers), prod profile, secrets in tree and git history (E-9), tenant isolation incl. M-1 native SQL, dependency audit, gitleaks/CI.
> 3. Write `05-security-report.md`, run `plan-check` and `handoff`, end with your own START NEXT AGENT block (next: manager).
