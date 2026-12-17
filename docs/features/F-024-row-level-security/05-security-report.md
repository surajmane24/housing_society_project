# F-024 Row-level security: Security report
**Author:** security-tester · **Date:** 2026-12-17 · **Build/commit:** `f62cb18` + `RlsSecurityTesterIT` · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, 2 Medium, 4 Low, 3 Info. Nothing blocks the sign-off (ADR-008). The core of the second guard held: no form of switching the society, replay, argument abuse or privilege use showed or changed another society's rows through the 9 `hsp_rls` functions or the 7 protected tables. The two Medium findings (SEC-1, SEC-2) are places where an attacker who can already run arbitrary SQL inside the application still gets across societies; both are cheap to fix and I recommend fixing them **before F-004** (money data). All attacks ran on a throwaway PostgreSQL 16.16 container (migrations V1 to V12 + test V9000/V9001, app role from the real init script) and on the backend jar against a new database; container removed afterwards.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass with risks | Policies, grants and switch forms hold (section 4). SEC-1 (temp-table shadowing) and SEC-2 (session tables unprotected) bypass the guard for an attacker with arbitrary SQL; SEC-3, SEC-5 write paths |
| 2 | Authentication | Pass with risks | JWT/OTP unchanged. SEC-2: the refresh token hash is an unkeyed SHA-256, so a row written by the DB role is accepted. Binding proof: 256-bit key (sha256 of 3 `gen_random_uuid()`), nested MAC, no timing difference measurable (INFO-2) |
| 3 | Injection | Pass | Definer functions take typed arguments and use no dynamic SQL; `search_path = pg_catalog, pg_temp`: a temp operator `=(varchar,varchar)` and a temp function did not run inside `access_by_member`/`access_by_mobile` (unqualified names never search `pg_temp`; control with `OPERATOR(pg_temp.=)` fires). Odd arguments (tester's `NarrowPathsEdgeCasesIT`) give nothing |
| 4 | Input validation / mass assignment | N/A | No API change (BR-9); DTOs unchanged |
| 5 | Sensitive data / secrets | Pass with risks | No secret committed (`.env` untracked, `.env.example` LOCAL ONLY defaults, key made inside the database, `.gitleaksignore` = one fingerprint of a made-up test key). 42501 gives generic 500, log has the table only. SEC-4 phone enumeration, INFO-1 superuser owner in app environment. Actuator exposes `health` only |
| 6 | Payments | N/A | Not present |
| 7 | File uploads | N/A | Not touched |
| 8 | Rate limiting | Pass with risks | No limit on failed `bind_society` calls (INFO-2) or on narrow-function calls (SEC-4); needs SQL execution first |
| 9 | Headers, CORS, mobile storage | N/A | No web or mobile change |
| 10 | Dependencies | N/A | No dependency changed (design section 11: no new library) |
| 11 | Audit trail | Pass with risks | `audit_log` INSERT-only, append-only triggers hold. SEC-1 can divert audit rows on a poisoned connection; SEC-3 writes login times with no audit row |

## 2. Findings
| ID | Severity | OWASP | Title | Proof | Recommended fix |
|---|---|---|---|---|---|
| SEC-1 | Medium | A01, A05 | `hsp_app` can create TEMP tables; a temp table named like a real table shadows it for every unqualified query on that pooled connection | As `hsp_app`: `create temp table person (like public.person including defaults)`. Later, on the same connection, a transaction bound to society B ran `insert into person ...` (name, mobile, email): real table 0 rows, temp table 1 row, no error. Temp `audit_log` captured `PAYMENT_RECORDED`; temp `society_member` made B read 0 rows instead of 1. Hibernate and `JdbcClient` use unqualified names; nothing pins `search_path`; the app uses no temp table (grep). Design section 7 called this "harmless" (only functions/operators were considered). Test `knownGap_sec1_...` | `REVOKE TEMPORARY ON DATABASE <db> FROM PUBLIC` and from the app role (init script or migration DO block); `DatabaseRoleCheck` refuses a start where the app role has TEMP. Checked: after the revoke `create temp table` gives "permission denied to create temporary tables". **Before F-004** |
| SEC-2 | Medium | A01, A07 | `login_session` / `refresh_token` (class T, no RLS) are writable by the app role for any society and the renewal token is an unkeyed SHA-256 | As `hsp_app` with no binding: insert a `login_session` for society B's admin and a `refresh_token` with `sha256('attacker-known-token')`. `POST /api/v1/auth/refresh {"refreshToken":"attacker-known-token"}` returned 200 and an access token; `GET /api/v1/me` showed Bob, `SOCIETY_ADMIN`, Soc B; `GET /api/v1/people` listed society B. Login codes use the HMAC, so they cannot be forged this way. Test `knownGap_sec2_...` | Store the refresh token as `HmacHasher.hash` (keyed with `HSP_AUTH_HASH_KEY`), not `sha256` (`SessionService`, 3 places); no server exists, so no migration cost. Add the exposure of the T tables to ADR-012 "Limits". **Before F-004** |
| SEC-3 | Low | A01 | `hsp_rls.record_login(member, time)` writes login times of any member of any society, from any context, with any time, without audit | Unbound `hsp_app`: `select hsp_rls.record_login('<member of B>', '2031-01-01')` = 1; owner sees `last_login_at` 2031, version unchanged. Test `knownGap_sec3_...` | Drop `p_now`, use `now()`; optionally only for `ACTIVE`/`INVITED` members |
| SEC-4 | Low | A01 (enumeration) | `mobiles_in_use` has no cap in SQL (design: "at most 1000 per call"); with `access_by_mobile` all registered numbers of all societies can be enumerated | One call with 1,000,000 candidate numbers: 0.45 s. The Indian space of about 4 x 10^9 numbers takes about 30 minutes; `access_by_mobile` then gives person id, member id, society id, roles. Test `knownGap_sec4_...` | Add `cardinality(p_mobiles) <= 1000` (matches the design); document in ADR-012 "Limits" that the login path is an oracle that cannot be closed at database level; rely on the application's rate limits |
| SEC-5 | Low | A04 | Orphan `person` rows (OBS-4): any bound transaction can insert a person with any number and no membership; invisible, not updatable (0 rows), not deletable, and the number is then "in use" | Bound as A: insert `person` with `+919777777777`, commit: `count(*)` 0, `update ... deleted_at` 0 rows, `delete` "permission denied", `mobile_in_use` = true; only the owner removed it. Test `knownGap_sec5_...` | A cleanup path (owner or definer function for persons without membership older than N hours) or a deferred constraint "person needs a membership in the same transaction" |
| SEC-6 | Low | A05 | The app role can change its own persistent defaults: `ALTER ROLE hsp_app SET ...` and its password | `alter role hsp_app set statement_timeout='1ms'`, `set default_transaction_read_only=on`, `set search_path=pg_temp`, `password '...'` all succeeded; every new connection is then broken or read-only until the owner resets it. Test `knownGap_sec6_...` | `DatabaseRoleCheck` (before Flyway) refuses the start, or resets with the owner connection, when `rolconfig` of the app role is non-empty; monitor |
| INFO-1 | Info | A05 | D-11: locally the owner `hsp` is the PostgreSQL superuser, so a superuser password is in the application environment | `pg_roles`: `hsp` super, createrole, bypassrls. No owner connection stays open after Flyway (`pg_stat_activity`: only `hsp_app`); actuator shows `health` only | Already a named risk for B-004; for the server use a non-superuser owner and a separate migration step |
| INFO-2 | Info | A02 | Proof is a static per-society MAC compared with a plain `bytea` comparison; unlimited failed attempts | 30,000 bad proofs wrong at byte 0 vs byte 31: 1.64 s vs 1.71 s (noise); about 55 microseconds per attempt; 2^256 search infeasible | None needed; optional: log or count refused binds |
| INFO-3 | Info | – | Person policy lets a society attach a membership to a person without a live membership (FK to `person` is not RLS-checked) | With B's membership active the attach fails on `ux_member_person`; the person id is obtainable only through `access_by_mobile`, which hides persons without live membership | None |

## 3. Security tests added
`backend/src/test/java/com/hsp/common/rls/RlsSecurityTesterIT.java`, 8 tests, green (79 tests green with the neighbouring RLS classes). Locked in (hold): `aTemporaryOperatorCannotHijackASecurityDefinerFunction`, `aBindingValueCopiedToAnotherConnectionIsWorthless`. Open findings (assert today's behaviour, turn RED when fixed; the developer then asserts the fixed behaviour and drops the prefix): `knownGap_sec1_...` to `knownGap_sec6_...`. Reused the tester's fixture `RlsFixture`, `OwnerJdbc`. Full backend suite not re-run by me; CI covers it.

## 4. What was attacked and held
- Switch forms: `set_config` (true/false), `pg_catalog.set_config`, `SET`, `SET LOCAL`, forged `<uuid>/<64 zeros>`, copied value to another session or transaction, `bind_society` with a wrong proof: 0 rows or "society binding refused". `ALTER ROLE ... SET hsp.society_id` is refused.
- Privileges against the matrix: tables (no TRUNCATE/REFERENCES/TRIGGER, `audit_log` INSERT only, no `flyway_schema_history`), columns (none), sequences (none), default ACLs (none), PUBLIC (none), schema `public` USAGE only, `hsp_rls` USAGE + 9 functions; `mac` and `binding_key` not accessible; no predefined powerful role; `pg_read_file` denied; `pg_stats` shows nothing for RLS tables.
- Init script, `.env.example`, gitleaks entry, actuator, error answer: see checklist 5. ADR-007 K05 to K12 are build-rule text limits; only their database effect was attacked here.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-024 Row-level security, folder `docs/features/F-024-row-level-security/` |
| **Branch** | `feature/F-024-row-level-security` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done, verdict PASS WITH RISKS, 0 Critical or High, status Security done |
| **Command** | `/next-step F-024` |
| **Waiting on you** | Decide: fix SEC-1 and SEC-2 (about 0.5 day) before F-004, or backlog them |

**Copy-paste prompt:**
> Use the **manager** agent for **F-024 Row-level security** (`docs/features/F-024-row-level-security/`).
> 1. Read `04-test-report.md`, `05-security-report.md`, `HANDOFF.md`.
> 2. Decide on SEC-1 (TEMP revoke) and SEC-2 (keyed refresh token hash): recommended before F-004. SEC-3 to SEC-6 Low to backlog.
> 3. Write `06-manager-review.md`, prepare the pull request on sign-off.
