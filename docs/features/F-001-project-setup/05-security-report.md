# F-001 Project setup: Security report
**Author:** security-tester · **Date:** 2026-12-10 · **Build/commit:** `1af68c2` + two new test files (no product code changed) · **Round:** 1

## Verdict: PASS WITH RISKS
No Critical or High finding. 3 Medium and 8 Low findings. None can be exploited today, because F-001 has no login, no personal data, no business endpoint and no deployment. SEC-1, SEC-2 and SEC-11 must be closed in F-002, before real resident data exists. SEC-3 is a GitHub setting for the product owner.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass, with risk SEC-1 | Default-deny holds on the real prod jar (table in section 4). Society isolation holds for everything that goes through Hibernate. Native SQL and JDBC bypass it. Per-flat and per-role checks: N/A until F-002/F-003 |
| 2 | Authentication | N/A | Arrives with F-002. Checked: Basic, form login and logout are off, no session cookie, no generated password in the log |
| 3 | Injection | Pass | No native SQL in `backend/src/main`. Sort fields are allow-listed. A bad `X-Request-Id` is replaced. An encoded newline in the path stays encoded in the log (`%0a`), so no forged log line |
| 4 | Input validation / mass assignment | Pass (pattern only) | The reference CRUD uses DTOs without `id`, `societyId` or audit fields. Page size above 100 and unknown sort fields give 400. No business endpoint yet |
| 5 | Sensitive data / PII / secrets | Pass | Section 3. No PII exists yet. Error bodies carry no stack trace, SQL or class name |
| 6 | Payments | N/A | F-005 / F-013 |
| 7 | File uploads | N/A | F-007 |
| 8 | Rate limiting | N/A | No input endpoint. Needed in F-002 for OTP |
| 9 | Headers, CORS, mobile token storage | Pass, with risks SEC-6, SEC-7, SEC-10 | API headers and CORS allow-list are right. Web sends no security headers. No token is stored yet; only the language is in `localStorage` |
| 10 | Dependencies | Pass, with risk SEC-5 | 0 High, 0 Critical (section 5) |
| 11 | Audit trail | Pass (base only) | Created/updated/deleted by and at are set on every record; actor is `system` until F-002. No `audit_log` table yet (out of scope) |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-1 (= M-1) | Medium | Native SQL and JDBC bypass the society filter, for reads and writes | `NativeSqlTenancyIT`, running as society A: a native `select` and `JdbcTemplate` return B's row, and a native `update` changes 1 row of B. With no society set, native SQL still returns the row, so it is not fail-closed. Not exploitable now: no native SQL in `src/main`, and no build rule prevents it | In F-002, before the first real table: (a) ArchUnit rule that allows `@Query(nativeQuery = true)`, `@NativeQuery`, `createNativeQuery`, `JdbcTemplate` and `JdbcClient` only in allow-listed classes; (b) a warning line in `FEATURE_REGISTRY.md`; (c) the architect decides whether PostgreSQL row-level security is added before F-004 (money) instead of waiting for F-023 |
| SEC-2 | Medium | A missing `SPRING_PROFILES_ACTIVE` opens the API docs | `application.yml`: `profiles.default: local`. Jar started with no profile: log says `falling back to 1 default profile: "local"`, `/v3/api-docs` and `/swagger-ui/index.html` give 200, health lists components. One forgotten variable on a server has this effect. F-002 must not add local-only shortcuts (such as a fixed OTP) to this profile while it is the default | Make the safe state the default: no default profile in the jar, and let `spring-boot:run` / the README set `local`. Or set `prod` in the deployment image and stop the start-up if `local` is used with a non-local DB URL |
| SEC-3 | Medium | CI does not block a merge into `housing_society_1` (BR-11) | Public GitHub API, `rules/branches/housing_society_1`: the ruleset requires a pull request and blocks deletion and force-push, but has no required status checks and needs 0 approvals. A red build or a gitleaks hit can be merged | Product owner: add required status checks `backend` and `frontend` to ruleset 29180814 |
| SEC-4 | Low | CI gitleaks scans only the pushed commits, not the full history | Design section 7 says full history. The `gitleaks-action@v2` source (`src/index.js`, `src/gitleaks.js`) limits a push to `first^..last --no-merges --first-parent`; `fetch-depth: 0` does not change that. Only `schedule` and `workflow_dispatch` scan everything | Add a weekly `schedule` trigger, or run the gitleaks binary directly with `--log-opts=--all` |
| SEC-5 | Low | CI has no dependency audit; 5 Moderate npm advisories are open | `pnpm audit`: 0 Critical, 0 High; 5 advisories in `glob` and `minimatch` (denial of service through crafted patterns). The paths reported run through jest and the Expo command line, not app code. Dependabot is configured, but it does not fail a build | Add `pnpm audit --audit-level high` and a Maven scan (OWASP Dependency-Check or Trivy) to CI. Take the `glob`/`minimatch` fixes through normal updates |
| SEC-6 | Low | The CORS setting is not validated at start-up | Prod jar with `HSP_CORS_ALLOWED_ORIGINS` unset starts normally and uses the literal text `${HSP_CORS_ALLOWED_ORIGINS}` as the allowed origin, so the web app would be blocked with no clear error. With `*` it starts and answers `Access-Control-Allow-Origin: *`. Credentials are never allowed, which limits the harm | Validate in `HspCorsProperties`: non-empty, no `*`, no `${`, and `https://` only in staging and prod |
| SEC-7 | Low | The web app sends no security headers | `next build` + `next start`, `HEAD /`: no CSP, `X-Frame-Options`, `X-Content-Type-Options` or `Referrer-Policy`, and it shows `X-Powered-By: Next.js` | With F-002 (login page): `headers()` in `web/next.config.ts` with CSP incl. `frame-ancestors 'none'`, `nosniff`, `Referrer-Policy`; `poweredByHeader: false`. Do not keep refresh tokens in `localStorage` |
| SEC-8 | Low | Local services listen on every network interface with published passwords | `docker ps`: 5432, 9000, 9001, 1025 and 8025 on `0.0.0.0`. The default passwords are in `.env.example`, and the repository is public. Someone on the same Wi-Fi may reach them, depending on the PC's firewall | Prefix the ports in `compose.yaml` with `127.0.0.1:`. The phone needs only the API on 8080, not these |
| SEC-9 | Low | CI actions and two local images use movable tags; the Maven download has no checksum | `ci.yml`: `@v4` / `@v2`, including third-party `gitleaks-action` and `pnpm/action-setup`. `compose.yaml`: `seaweedfs:latest`, `mailpit:latest`. `maven-wrapper.properties` has no `distributionSha256Sum`. The workflow token is read-only, which limits the harm | Pin actions to a commit SHA (Dependabot keeps them current) pin the image versions, and add `distributionSha256Sum` |
| SEC-10 | Low | No HSTS header behind a TLS proxy | Prod jar with `X-Forwarded-Proto: https` sends no `Strict-Transport-Security`; `server.forward-headers-strategy` is not set. A direct HTTPS request does get it (`ProductionAttackSurfaceIT`) | At the first deployment: set the strategy with a trusted proxy, or send HSTS from the proxy |
| SEC-11 | Low | The soft-delete rule does not cover platform-level entities | The `AuditedEntity` comment says an ArchUnit rule enforces `@SQLRestriction` on its subclasses. The rule `societyEntitiesCarryTheSoftDeleteRestriction` checks only `BaseEntity` subclasses. A global `users` table would extend `AuditedEntity`, so a deleted user could stay visible to the login code without a failing build | In F-002, before the users table: extend the rule to every `@Entity` assignable to `AuditedEntity` |

### API docs in prod answer 401, the design says 404: accepted, not a finding
- **Requirement met.** AC-6.1 says docs are "switched off or require login" in production. Both are true: an anonymous caller gets 401 and a signed-in user gets 404 (`ProductionAttackSurfaceIT`).
- **The design contradicts itself.** Section 3 says "404 when disabled", but section 3 also says "anything else" gives 401, and section 7 makes only health public in prod. The login check runs first, so 401 follows from those rules. `DocsDisabledIT` sees 404 because the `test` profile lists the docs paths as public.
- **401 is the better answer.** It is the same as for any unknown path, so it does not show that docs exist. Getting 404 would mean making these paths public in prod.
- **Action:** correct the text in `02-design.md` sections 3 and 10 (architect; documentation only). The test report should have listed the difference.

## 3. Secrets (E-9, AC-1.3, BR-8)
| Check | Result |
|---|---|
| gitleaks 8.28.0 over all branches, incl. the two `throwaway/*` branches | No leaks. 30 of 31 commits counted; the other one (`c9c2e92`) only deletes a file |
| gitleaks over the tracked files at `1af68c2` plus the two new tests | No leaks |
| Manual search of the history for password, secret, key and token assignments | Only the LOCAL ONLY defaults, variable references and test strings |
| `.env` or key files ever committed | Only `.env.example`. `.env` is ignored at the root, in `web/` and in `mobile/` |
| CI workflow | Uses only the built-in `GITHUB_TOKEN`, `contents: read` |

Note for the product owner: the repository is **public**, so this report and all design documents can be read by anyone. If that is not intended, make it private before F-002.

## 4. Production profile (real jar, own temporary PostgreSQL)
| Request | Result |
|---|---|
| `/actuator/health`, `/liveness`, `/readiness` | 200, status only, no components |
| `/actuator/health/db`, `/diskSpace` | 404 |
| `/actuator`, `/env`, `/heapdump`, `/loggers`, `/mappings`, `/info` | 401 |
| `/v3/api-docs` (+ `.yaml`, `/swagger-config`), `/swagger-ui*`, `/webjars/swagger-ui/*` | 401 |
| `/`, `/error`, `/login`, `/logout`, `/api/v1/**`, `/api/v1/_test/**` | 401 |
| Path tricks: `/actuator/health/../env`, `..;`, `%2e%2e`, `//v3/api-docs`, `;x=.js`, upper case | 401 |
| CORS: allowed origin | Allowed, `X-Request-Id` exposed, no credentials header |
| CORS: other domain, `null`, `http://` version, look-alike domain | 403 |
| Headers | `nosniff`, `X-Frame-Options: DENY`, `no-store`, no `Server` header, no cookie |
| Jar content | 0 entries for `testsupport`, `testrecord`, `testmigration`, `TestProbe` |

## 5. Society isolation and dependencies
| Access from society A to a record of B | Result |
|---|---|
| Load by id, lists, count, derived and JPQL queries, API (`SocietyIsolationIT`) | Blocked |
| Save or delete a detached entity (`DetachedEntityCrossSocietyIT`) | Blocked |
| Bulk JPQL `update` / `delete`, `getReferenceById` (`NativeSqlTenancyIT`) | Blocked |
| Entity loaded with native SQL, changed and saved | Read succeeds, save is blocked (the `UPDATE` carries `society_id`) |
| Native SQL and JDBC, read and write | **Not blocked: SEC-1** |

Not tested, for the F-003 design: a new record that points to another society's flat by id. The foreign key alone would accept it, so load the target with `findById` first or use a composite key `(society_id, id)`.

Dependencies: backend jar 99 libraries, 0 known vulnerabilities (Trivy 0.69.3, database of 2026-12-10). npm: 0 Critical, 0 High, 5 Moderate advisories; `pnpm audit` and Trivy report the same two packages. OWASP Dependency-Check was not run; Trivy did that job.

## 6. Security tests added
- `backend/src/test/java/com/hsp/common/security/ProductionAttackSurfaceIT.java` (27 cases): prod profile, anonymous 401, signed-in 404 for docs and actuator, headers, CORS refusals.
- `backend/src/test/java/com/hsp/common/tenancy/NativeSqlTenancyIT.java` (5 tests): 3 prove blocked paths; 2 named `knownGap_…` record SEC-1 and must be turned round if a database-level guard is added.
- Full `mvn verify` on Windows: **116 tests, 0 failed** (7 architecture + 109 integration).
- Same commit in a Linux container (`maven:3.9-eclipse-temurin-21`, `TZ=UTC`): 116 tests, 0 failed.
- **CI:** run 48549236412 on `381fee3` failed. The step `mvn verify` ended after 1 second, so no test had run. The likely cause is the Maven wrapper download, but this is not confirmed: the log needs a GitHub login. The result of the next run is in the security-tester reply and on the Actions page; check it before sign-off.
- Not covered: web and mobile tests were not re-run (no change there; CI was green on `1af68c2`), and no device was used.

## 7. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Security baseline (public endpoints, CORS, headers) | ✅ | Section 4 |
| Prod profile | ✅ | Section 4, SEC-2, SEC-6, docs 401/404 assessment |
| Secrets in tree and history (E-9) | ✅ | Section 3 |
| Tenant isolation incl. M-1 | ✅ | Section 5, SEC-1 |
| Dependency audit | ✅ | Section 5, SEC-5 |
| gitleaks / CI | ✅ | SEC-3, SEC-4, SEC-9 |

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-001 Project setup, folder `docs/features/F-001-project-setup/` |
| **Branch** | `feature/F-001-project-setup` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` is done, status Security done |
| **Command** | `/next-step F-001` |
| **Waiting on you** | SEC-3: add required checks `backend` and `frontend` to the `housing_society_1` ruleset. Confirm the repository should be public. Device screenshots (AC-7.3, 7.5) and clean-machine timing (AC-1.6). The review can start without these; the Manager decides whether they block Done |

**Copy-paste prompt:**
> Use the **manager** agent for **F-001 Project setup** (`docs/features/F-001-project-setup/`).
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` → `03-dev-notes.md` → `04-test-report.md` → `05-security-report.md` → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-001-project-setup` (`git switch feature/F-001-project-setup`). Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists and the plan status is Security done. If not, stop and report BLOCKED.
> 4. Your task: final review and sign-off decision for F-001 → update `06-manager-review.md`, committed and pushed on the feature branch.
> 5. Focus on: accept or schedule SEC-1 to SEC-11 (SEC-1, SEC-2, SEC-11 as entry conditions for the F-002 design); the open ACs 1.6, 7.3, 7.5; correcting the docs 404 text in `02-design.md` sections 3 and 10 to 401. Watch out: the ruleset on `housing_society_1` does not require CI to pass yet (SEC-3).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
