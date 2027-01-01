# Phase 1 phase-end fix round: Security report
**Author:** security-tester · **Plan:** `fix-round-plan.md` · One part for each gate.

# Part "Gate G-1": batches 1 to 4
**Date:** 2026-12-28 · **Round:** 1 · **Tested state:** `5252e821` (branch `phase/P1-phase-end-fix-round`) · **CI of the tested state:** 52222898257, green in all eight jobs

## Verdict: FAIL
One High finding (**SEC-G1-1**, an unauthenticated availability weakness that can make the whole API unavailable). Under ADR-008 a High finding blocks, so the gate goes back to the **developer**. Everything else held: no Critical, and the rest is one Low and observations.

**The repository is public and SEC-G1-1 is open.** It is named here by its effect, severity, the affected part and the condition the repair must meet only. The steps, the figures and the way to reproduce it are **not** in any tracked file; they are in the security-tester's hand-back to the manager, together with the suggested repair and a regression test that is delivered out of band (see section 5). Do not add the method to a tracked file while the finding is open.

### Not run, by nobody, and never counted as passed
A real server, a real domain, a certificate of a public authority, a real mailbox, the device checks DC-1 to DC-17, the browser suites and the mobile app behind the proxy, IPv6, two servers behind one proxy, a strict profile (`staging`, `prod`) as a whole server. **"A real server, a real domain and a certificate" stay not run** (ADR-019, AC-B004.20).

**Defaults applied, product owner to review:** D-8, D-10, D-14, D-19, D-29, D-30 (and every default of section 5 of the plan touched by these batches). None is approved.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | Limits scoped per member and society in `action_attempt` (RLS on); a person without the permission is counted after `@PreAuthorize`, so uses no place and hears 403, not 429 (`RequestLimitIT`, read and reasoned). On the live definition the app role cannot read `hsp_rls.binding_key` (permission denied), cannot execute the owner-only `person_needs_member()`, and cannot disable the V34 trigger (not owner). `GET /me/test-notification/{id}` gives 404 for another person's id (read). |
| 2 | Authentication | Pass | JWT/refresh/OTP limits intact; the renewal seal is checked before the society is used (SessionService, read). An invented caller address has no effect, through the proxy (tried: two code requests claiming different addresses were stored under one address, the second was refused). Straight to the port: read, not tried by me (`ProxyLimitsIT`, green in CI). SEC-G1-1 needs no login (area 8). |
| 3 | Injection | Pass | `StrictNumbersModule` refuses `3.5`, `1e1`, `"3\u0000"`; money stays a string (ADR-005). `GlobalExceptionHandler` takes only the constraint **name** from a refused-commit text via a tight regex, never the value. DB runs with `log_error_verbosity=terse`; request bodies are no longer logged at INFO (B-093). No new native string-concatenation SQL. |
| 4 | Input validation / mass assignment | Pass | DTOs on the API; `413 REQUEST_TOO_LARGE` before the body is read, `400` for one text over 20,000 chars, at the field (`JsonBodyLimitIT`, read). Tried through the proxy: a body without a length is refused; the proxy lets a larger body through for one content type, and HSP then refuses it with 415. One malformed request is answered with 500 instead of 4xx (SEC-G1-4). |
| 5 | Sensitive data / PII / secrets | Pass | `gitleaks` over 762 commits of the branch: no leaks (the four historical test-data hits stay in `.gitleaks*`, listed, not secrets). On the live definition at root level TRACE, the logs of the API, the database and the proxy held no full mobile number, no e-mail address and no person name across a full OTP + login + `/me` flow. No owner password or name in the settings, environment, command line or log of the API; the memory of the process was not searched. The application's own secrets, among them `HSP_DB_BINDING_KEY`, are in its environment (see 3(a)). `.env`/`.env.*` are git-ignored; `.env.smoke` holds invented values only. |
| 6 | Payments | N/A | Batches 1 to 4 change no payment code; Razorpay is Phase 2. |
| 7 | File uploads | Partly / deferred | Only the heavy-picture limit of AC-B004.9 touches upload code; the remedy is built (`HeavyPictureLimitIT`), but a person can still be refused in the first ~half minute (tester's AC-B004.9 "partly", for the architect/Manager). The virus scan is batch 7; the full upload checklist is the final run. |
| 8 | Rate limiting & abuse | **Fail** | The per-address / per-person / per-society limits hold in the existing tests, also with two servers (read, not tried by me), and against invented addresses through the proxy (tried). But **SEC-G1-1** (High): the request limits do not protect against an unauthenticated resource-exhaustion weakness in the server definition's request handling that can make the whole API unavailable. **SEC-G1-2** (Low): the per-society import cap can be used up by a single authorised member. |
| 9 | Headers, CORS, mobile token storage | Pass | HSTS `max-age=31536000` on every answer, including refusals (live). The web pages carry a CSP with a per-request nonce and `connect-src` pinned to the API host, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, no `X-Powered-By`/`Server`/`Via`. Refresh cookie `Secure` (live). CORS origins must be `https://` and carry no `*` (`StartupSettingsGuard`). Mobile token storage unchanged in this gate. |
| 10 | Dependencies | Pass | New images pinned by digest with two public mirrors (`caddy` 2.11.9, `eclipse-temurin` 21 JRE, `node` 24) in `.github/scripts/ci-images.sh`; `gitleaks` pinned by sha256. `pnpm audit --audit-level moderate` runs in CI (contract step) and was green in 52222898257. No High/Critical introduced. |
| 11 | Audit trail | Pass | Operator commands (`migrate`, free-number) have no endpoint and are audited as `operator` with no number/address (design 7). A request-limit refusal is recorded once per window (`REQUEST_LIMIT_REACHED`, member target, `limit`/`most`, no PII). `SESSION_RENEWED_AGAIN` is capped at 60/hour/person over all sessions (`RenewedAgainAudit`), so a reused token cannot flood the append-only log. Operator warnings hold ids and figures only. |

## 2. Findings
| ID | Severity | Title | Proof (effect only) | Recommended fix |
|---|---|---|---|---|
| **SEC-G1-1** | **High** | An unauthenticated caller can make the whole API unavailable for every society | **Effect only (the finding is open; method withheld from this public file — see the hand-back to the manager).** Without any login, a caller can drive the server definition's request handling into resource exhaustion, so that the whole API becomes unreachable for every society while the condition lasts; normal API requests then do not get through. The existing request limits do not prevent it. The web shell (its own proxy site) stays up, but everything that needs the API — login, dues, payments, lists — does not work. The API recovers by itself once the condition ends, and no data is changed. This defeats the stated goal of B-004 ("one person must not slow the server down for the others"). Affected part: the proxy / request handling of `infra/server`. | The suggested repair is in the hand-back. **Acceptance:** under the condition named in the hand-back, one caller without a login cannot stop the API from answering others, a permitted 5 MB upload over a poor line still works, and a behavioural test shows both. The developer commits the test together with the repair. |
| **SEC-G1-2** | Low | One authorised member can use up a society's hourly import places | Worked out from the figures, not tried. A single member with the `FLATS_IMPORT` permission can, on his own, reach the per-society import cap, after which every admin of that society is refused imports until the hour's places free up. It stops imports only (not other work), recovers by itself, and every attempt is counted. This is the accepted trade-off of a society-wide cap (design 5.2); the figures are the ones already in the design, README and plan. A single member cannot reach the server-wide effect of SEC-G1-1. | Backlog. If the product owner wants colleagues shielded from one member, raise the per-society cap above a single member's hourly reach, or give each member a smaller slice of the society cap. Planned phase: Phase 2 backlog (with the review of D-30). |
| **SEC-G1-3** | Low | The check at the start does not refuse every unsuitable secret | Read, not tried. The check looks at the length and at one published marker. It does not notice every published example value, or a binding key that equals another secret. Needs a mistake of the operator. | Backlog: refuse all published example values and equal secrets. Proposed: this fix round if there is room, at the latest before the first real server. |
| **SEC-G1-4** | Low | One malformed request is answered with 500 and an error entry in the log | Tried: no login needed, nothing stored, nothing given away; it can fill the log with false errors. | Backlog: answer 400. Proposed: Phase 2. |

## 3. The points I was asked to judge
**(a) `HSP_DB_BINDING_KEY` (new, not in the design; ADR-012 and ADR-019 amended). Reviewed; acceptable, architect to ratify.**
- *Derivation and strength:* the stored key is `SHA-256(strip(value))`, 32 bytes. `StartupSettingsGuard` requires the raw value to be at least 32 bytes and refuses the published local marker, like the other secrets. The strength is that of the operator's value: hashing adds none. The check has gaps (SEC-G1-3). The migration step stores the SHA-256 as the owner; the application derives the same value from its environment and verifies it once at start with a dummy `bind_society()` on its own connection (SQLSTATE 42501 on a mismatch → the start is refused with a line that names no value). The start with the right value was tried; the refusal of a wrong one is read, not tried (`MigrationStepIT`).
- *Where it can be read:* the application role **cannot** read `hsp_rls.binding_key` (confirmed: permission denied). The value lives in the environment of the running application (and of the step). So whoever can read the application container's environment gets it, together with the database password and the token secret of the application — the same exposure the application had before, when it could read the key from the database as part of its own memory. Recorded in the dev notes and the two ADR amendments.
- *What it grants:* the key alone grants nothing. To read another society's rows an attacker also needs the application's database credentials **and** network access to the database (internal-only network). It is a defence-in-depth secret, equivalent to the earlier model; the change actually **removes** the owner password from the running application. 
- *Change of the key:* stop the application, change the value, run the step (`STORE_SQL` updates only when the value differs), start the application; old binding values become worthless. Sound (read, not tried).
- *Judgement:* acceptable. It is a deviation from `02-design.md` (the design did not say how the application gets the key), but it is sound and is written into ADR-012 and ADR-019. **For the architect: ratify the amendment.** One note for the product owner: the guard enforces length, not entropy, for this key as for `jwt-secret`/`hash-key` — consistent, and the README says "a secret: `openssl rand -base64 48`".

**(b) `RenewedAgainAudit`, which chooses a society by itself. Acceptable, architect to ratify.** It runs after the renewal transaction, in its own, as `SocietyContext.runAs(use.societyId(), …)`. The `societyId` comes from the **session row that was just renewed** (its seal is verified before use in `renewInTransaction`), never from caller input. It is on the `GuardRails` allow-list because it must bind a society to write the audit row. Worst case, an attacker reusing a stolen refresh token adds audit rows for the member the token belongs to, capped at 60/hour (exactly SEC-25). No cross-society reach found. Read, not tried with a changed session row.

**(c) BUG-1 — would forwarding exactly `/actuator/health` be acceptable?** Yes, with care. Live, the proxy answers 404 to `/actuator` and `/actuator/health` and to most other spellings I tried; a few reached the API, which refused them with 401. No health data came back. Outside local/dev/test the health endpoint is set to `show-details: never` and `show-components: never` and the exposure is `health` only, so it returns just the status (settings read, not tried in a strict profile). Each call may ask the database, so a short cache is worth having (not measured). So forwarding **exactly** `/actuator/health` (an exact-path match, never the `/actuator/*` prefix, or the other endpoints would be exposed) would be acceptable for the "System status" page. Cleaner still, and my recommendation to the architect: give the page a small public endpoint of its own under `/api` that returns "UP", and leave `/actuator` unforwarded. BUG-1 stays Minor.

**(d) Can an operator warning hold anything but ids and figures?** No. `OperatorWarnings` builds its text from a complaint id, a society id, the operator-set server name (sanitised to `[A-Za-z0-9._-]`, ≤40 chars), memory figures and counts; `operator_warning` stores two uuids, counts and timestamps. Read, not tried by me; the tester saw a warning mail in the catcher. It meets AC-B073.4 (no name, number, address or complaint text). The only free-form part is the server name, which the operator sets, not a person — not a leak.

**(e) Do the society-wide limits let one member keep a whole society from importing, and how severe?** Yes for imports, Low — this is **SEC-G1-2** above. One member with `FLATS_IMPORT` can consume the society's 30 imports/hour and block colleagues for the rest of the hour, again and again; it needs a committee permission, stops imports only, recovers by itself and is audited. The per-person caps stop a single member from reaching the far worse server-wide effect; SEC-G1-1 is the one that does, and it needs no login.

**(f) What the traces of a failed browser test in the public repository can give away.** I downloaded the one stored `e2e` artifact (7-day retention, B-015). It holds, for a **throw-away CI stack with invented data**: JWTs and `Authorization`/`Set-Cookie` headers, a few six-digit login codes, masked numbers in page text (`+91 ******0855`), `@example.in`/`@hsp.local` test addresses, and the GitHub runner's internal AWS hostname (`ip-10-0-…compute.internal`). It belongs to a stack and a database that end with the job (read from the workflow; I did not try the tokens); the numbers and addresses are invented; the hostname is GitHub's runner, not the owner's. So the exposure is of no use to an attacker. **The 7-day retention (B-015) is the right mitigation and I confirm it holds.** One point for the record: because the repository is public, anyone can download these artifacts for 7 days — acceptable only as long as this job never runs against a shared or real stack, which `ci.yml` states and I confirm.

## 4. Scope items I was asked to try, and the result
- **Around each limit of batch 3** (two sessions, two people, the society count, a body without a length, another content type): read, not tried by me: the limits hold in `RequestLimitIT`/`FlatImportLimitIT`/`ReminderLimitIT`/`SessionRenewedAgainCapIT`/`JsonBodyLimitIT` (green in CI). Tried through the proxy: a body without a length is refused; another content type passes the size limit of the proxy and is refused by HSP (415).
- **An invented caller address, through the proxy and straight to the port:** no effect. Through the proxy: tried. Straight to the port: read, not tried (`ProxyLimitsIT`).
- **B-028 and B-093 again:** B-028 — read, not tried: a person without a membership cannot be inserted (existing tests); tried: the application role cannot switch the trigger off. The trigger looks at new rows only; whether a later change could leave a person without a membership was **not tested**; B-093 — no number/address/name in the logs at TRACE across code request, login, `/me` and a refused invite (tried). An accepted invite and a change of address were not tried.
- **No secret in the workflow and the repository:** `gitleaks` clean over 762 commits; the workflow has no repository secret; images by digest.
- **The owner password nowhere in the running process, its settings, its log, its errors:** tried: environment, command line, container settings and log. The memory of the process was not searched.
- **What the proxy lets through (paths, headers, sizes, HTTP):** `/actuator*` not forwarded (404), traversal/encoding tricks do not expose it, methods `TRACE`/`CONNECT`/`PROPFIND` give 401/501 with no body echo, a forged `X-Forwarded-Host` does not reach the page, oversized headers → 431, two `Content-Length`/odd `Transfer-Encoding` → 400/501 (no smuggling), plain HTTP sends a page to HTTPS and refuses data (403). All as designed, **except the resource-exhaustion weakness SEC-G1-1** (effect, part and repair condition in section 2; method withheld).
- **Rights of the application role on the new tables and functions of V34 to V36:** `action_attempt` SELECT,INSERT (RLS on); `operator_warning` SELECT,INSERT,UPDATE (platform table, no RLS, ids only); `flyway_schema_history` SELECT only; `binding_key` not readable; owner-only functions not executable; `purge_operator_warnings()` executable (for the cleanup job). All minimal and as designed.

## 5. Security tests added
A `knownGap_` test for SEC-G1-1 (a `…SecurityTesterIT`) has been **written and run green in a copy outside the project folder, but is not committed here**: its name and body would describe the method, and SEC-G1-1 is an open finding in a public repository. It is handed to the manager out of band, and the **developer commits it together with the repair**, so the test and the fix arrive in one push. It is green today and turns red when the bound is in place (the developer then turns it round). It checks a setting only, not the behaviour, so the repair needs a behavioural test as well.

**Gaps left without a test of mine:** two sessions of one person over HTTP, one member using up the import places of a society, a session row with a changed society, changes to a person after the insert (B-028), the start check with unsuitable secrets. They belong to the repeat of gate G-1.

**Counts.** CI 52222898257 (the state tested): 1,701 unit, 2,214 integration (703 + 864 + 647, 2 skipped as before), 135 browser, all eight jobs green. This report adds no test to the repository, so the counts are unchanged. No test was deleted, disabled or weakened. The full suite runs in CI; locally I ran only the withheld class (green, in a copy outside the project folder).

# Part "Gate G-1, round 2": batches 1 to 4 after rework 1 (SEC-G1-1)
**Date:** 2026-12-28 · **Round:** 2 · **Tested state:** `0fbf7770` (branch `phase/P1-phase-end-fix-round`) · **CI of the tested state:** 52241541912, green in all eight jobs · **Scope of the rework:** only the server definition (`infra/server`), its settings and its tests changed (`git diff a84dca6a..0fbf7770`: no product code, no migration, no contract, no screen), so the functional tester is not re-run.

## Verdict: PASS WITH RISKS
**SEC-G1-1 (High) is CLOSED** — verified on my own copy of the proxy definition with my own method (section 1). No Critical or High finding is open, so the gate passes. What remains is one Medium (**B-107**, an accepted design residual) and four Low (SEC-G1-2, SEC-G1-3, SEC-G1-4 carried over; SEC-G1-5 new). None blocks under ADR-008. The next agent is the **architect** (ratify the ADR-012/ADR-019 amendments, decide BUG-1), then the **manager** (place B-101 to B-107, close the finished items, prepare the hand-over to another system). After this gate the product owner wants a pause: batches 5 to 11 are done on another system, so nobody starts batch 5 here.

### Not run, by nobody, and never counted as passed
A real server, a real domain, a certificate of a public authority, a real mailbox, the device checks DC-1 to DC-17, the browser suites and the mobile app behind the proxy, IPv6, two servers behind one proxy, a strict profile as a whole server. The full server stack (API + web + migrate + db + proxy, ~2.5 GB) was **not** started by me this round: with the three user containers up and the laptop at 2.98 GB free, building and running it alongside would have risked overloading the machine. Because the whole SEC-G1-1 repair lives in the proxy layer, I reproduced it faithfully and memory-safely with the project's real `Caddyfile` in a Caddy container (`caddy:2.11.9-alpine`) in front of a small stub upstream; the full-stack behavioural proof is `ProxyLimitsIT.slowCallersWithoutALoginDoNotStopTheApi` and `smoke.sh`, green in CI job `server` (52241541912).

## 1. SEC-G1-1 re-tested with my own method — CLOSED
**My harness (own folder `…/scratchpad/g1sec2`, own ports 19443/19080, own network alias ports 29080-29083, all removed at the end):** the real `infra/server/Caddyfile` in a Caddy container, in front of a Python stub that imitates the API — a small fixed worker pool (stand-in for Tomcat's 200 threads, sized so exhaustion is quick to see), logging every request that reaches a worker and the high-water mark of concurrent requests. Attack adapted from the round-1 `slow3.py`: N connections send complete headers then stall mid-body; a `GET /api/v1/me` probe measures whether the API stays reachable.

| Test | Pre-fix model (`Caddyfile` with a streaming `reverse_proxy`, no body timeout) | Repaired `Caddyfile` (state `0fbf7770`) |
|---|---|---|
| 50 stalled slow bodies to `/api/v1/auth/otp` (no login) | worker pool exhausted (46 "pool exhausted" events); `GET /api/v1/me` → **502/503** during the flood (API unavailable); recovers after the sockets close | the API stays reachable: `GET /api/v1/me` → **401 in 0.01–0.03 s** throughout; **zero** stalled bodies ever reach a worker (buffered at the proxy) |
| How long a stalled body is held | no end seen | **cut at exactly 15.0 s** (`read_body_idle 15s 1024`), the proxy answers 499 and the API thread is never involved |

So the finding is confirmed reproducible against a pre-fix model with my own method, and confirmed **closed** against the repaired definition: a caller without a login can no longer keep the API from answering others. The repair (ADR-019 amendment, rework 1) buffers an ordinary body at the proxy (`request_buffers`, `import whole`), cuts a stalled body at 15 s, requires a login before any large body/file/download (`forward_auth` to `/api/v1/me`), and gives files and downloads 40 places each on their own upstream aliases. The fix is public in the `Caddyfile` and ADR-019, so the method is described here openly (the finding is no longer open).

*Note on the round-1 withheld test (`ProxySlowBodySecurityTesterIT`): it asserted the Caddyfile `doesNotContain("read_body")`. The chosen repair spells the timeout `read_body_idle`, which contains that substring, so that config-string assertion is now obsolete; the behavioural `ProxyLimitsIT`/`ProxyIT`/`ProxyDefinitionTest` cases committed with the fix replace it. The withheld test is correctly not brought in.*

## 2. Sibling cases (section 4 of the dev notes) and the new protections
| Case | Result | Evidence |
|---|---|---|
| Slow/partial body, with a length, HTTP/1.1, no login | **Tried, protected** | my harness: buffered, cut at 15 s, API stays up; `ProxyLimitsIT.slowCallersWithoutALoginDoNotStopTheApi` (CI) |
| The same over **HTTP/2** | **Tried (negotiation + login-first over h2); slow-body reasoned** | my harness: `--http2` negotiates h2 (`http_version=2`), a normal POST → 200, an unauth file upload over h2 → 401 (login-first works on h2). `read_body_idle` and the body buffering are Caddy server-level and protocol-independent; no h2 slow-body tool was available to me, the developer tried it by hand |
| **Login-first** for a file / a body > 8 KB / a download, without a login | **Tried, 401 before the body** | my harness: unauth 20 KB POST → 401 (and `size_upload=20000`, so the body was sent but the API never saw it); unauth multipart upload → 401; unauth download → 401 |
| **40 places** for downloads (authenticated slow reads) | **Tried, exactly 40** | my harness: 60 concurrent authenticated slow downloads → **exactly 40 served, 20 refused with 503** after a ~10 s queue (`lb_try_duration 10s`); `GET /api/v1/me` stayed at 0.03 s throughout. `ProxyDefinitionTest` also pins files(40)+downloads(40) ≤ half the 200 API threads |
| Can the **login check itself** overload the API? | **Tried, no** | each `forward_auth` is a quick `GET /api/v1/me` with no body; it holds no thread. Through every flood the probe stayed at 0.01–0.03 s. An unauth caller's large body is dropped at the proxy (401), never read by the API. This is ordinary request rate, not a thread tie-up (the "very many connections" residual below) |
| **Several addresses** | **Reasoned, same as one** | the body buffering and `read_body_idle` are per-connection, independent of source address; the 40 places are counted over all callers. I tried from one address; the mechanism does not depend on the address |
| Slow reading of an **export or a list** | **Read, not tried** | not file endpoints, so not on the 40-place downloads path; bounded instead by the export place (30/hour/person, `ExportGate`) and by pages for lists (`03-dev-notes` section 4). Needs the full app; `ProxyIT`/`ProxyLimitsIT` in CI |
| Slow **headers** | **Read** | `read_header 10s`, `max_header_size 16KiB`; `ProxyIT` |

## 3. Findings
| ID | Severity | Title | Proof (effect) | Recommended fix |
|---|---|---|---|---|
| **SEC-G1-1** | ~~High~~ **CLOSED** | An unauthenticated caller could make the whole API unavailable | Re-tested (section 1): with the repair a caller without a login cannot stop the API from answering others; a stalled body is cut at 15 s and never reaches an API thread. | Done in `infra/server` (ADR-019 amendment, rework 1); regression in `ProxyLimitsIT`/`ProxyIT`/`ProxyDefinitionTest`/`smoke.sh`, green in CI. |
| **B-107** | **Medium** | One logged-in person can hold all 40 upload or all 40 download places | Tried (section 2). Any **authenticated** user — a resident is enough, `/api/v1/me` is open to every role — can hold all 40 upload and all 40 download places at once (slow transfers), so **no file upload or download works for anyone, in any society,** while it lasts. Everything that is not a file (login, dues, lists, payments) keeps working; `ProxyDefinitionTest` pins the two file pools to ≤ half the 200 API threads, so the main API always keeps ≥ 100 threads. It needs a login, is confined to file transfer, recovers by itself when the caller stops, and is the trade-off ADR-019 names (no per-client cap without a Caddy plugin). | Backlog B-107. If the product owner wants one member not to block file transfer for everyone, add a per-client / per-person cap (Caddy plugin or a small own image) and/or keep the per-society reach below one member, as for SEC-G1-2. The README already names the server firewall for the raw-connection case. Planned phase: Phase 2 backlog. |
| **SEC-G1-5** | Low | The proxy's file/download routing is bypassed by alternate path spellings | Tried. A trailing slash (`…/files/b/`), a double slash (`/notices//files/b`) or an encoded separator (`…/files/..%2f..%2fx`) does not match the `@download`/`@large`/`@file` matchers, so the request skips the proxy's `login-first` and the 40-place pool and goes to the main pool via the general `whole` handler. **Harmless in practice:** the API is Spring Boot 4.2.1 with `PathPatternParser` (trailing-slash matching off) and Tomcat rejects `%2f`, so every such spelling gets a fast 400/401/404 — no file is streamed, so the 40-place cap cannot be bypassed to tie up threads, and the general handler still buffers the body and applies `read_body_idle`. Reasoned from the framework defaults, not tried against the running API. | Backlog: tighten the matchers (match `/files/*` and a few spellings) or add a proxy test that feeds the alternate spellings. Low because the API already rejects them. Planned phase: Phase 2 backlog. |
| **SEC-G1-2** | Low | One authorised member can use up a society's hourly import places | Carried over, unchanged (part "Gate G-1" section 2). Backlog, Phase 2 with the review of D-30. | As before. |
| **SEC-G1-3** | Low | The start check does not refuse every unsuitable secret | Carried over. Re-read this round: `StartupSettingsGuard.checkSecret` checks only that a secret is ≥ 32 bytes and does not start with the `local-only-` marker; it does not refuse other published example values, and it compares only `jwt-secret` vs `hash-key`, not `binding-key` against the others. Product code, not touched by this round's server-only rework. Needs an operator mistake. | Backlog: refuse all published examples and equal secrets; proposed before the first real server. |
| **SEC-G1-4** | Low | One malformed request is answered with 500 | Carried over, unchanged. Backlog, Phase 2. | Answer 400. |

## 4. Gaps of round-1 section 5, closed as far as they can be tried here
- **A forged address straight to the port:** **closed by CI** — `ProxyLimitsIT.straightToThePortAnInventedAddressChangesNothingEither` and `anInventedAddressIsThrownAway` run in CI (green). The API port is not published by `compose.yaml` (only the proxy publishes 80/443) and `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES` is exactly the proxy address, so Tomcat trusts `X-Forwarded-For` only from the proxy. Read by me, run in CI; not tried by me directly (needs the full app).
- **Limits with two sessions and two people over HTTP:** read — `RequestLimitIT`, `SessionRenewedAgainCapIT`, `FlatImportLimitIT` (CI green). The counts are in `action_attempt` (RLS on), per person and per society, so two sessions of one person share one person-count.
- **The import cap of a society:** SEC-G1-2 — one member can reach the society cap; `FlatImportLimitIT` (CI). Read, backlog.
- **A changed society in a session row (`RenewedAgainAudit`):** read, reasoned (part "Gate G-1" 2(b)): the `societyId` is taken from the just-renewed session row whose seal is verified before use, never from caller input; worst case an audit row for the token's own member, capped 60/hour. Not tried with a hand-changed row (needs the app).
- **Changes to a person after the insert (B-028, around V34):** read — the V34 trigger is `AFTER INSERT ON person` only, so a later removal of a person's last membership is **not** guarded by it. Mitigated because memberships are soft-deleted (rows remain, so the check still sees a membership) and no endpoint hard-deletes a membership alone. This is a B-028 data-integrity edge, not a new security finding; it is the "not tested" item of round 1, now read and reasoned.
- **The start-up check with unsuitable secrets:** SEC-G1-3 above — read the code.

## 5. Tests
No test is added to the repository this round. The behavioural regression for SEC-G1-1 and its siblings already lives in the repo (`ProxyLimitsIT`, `ProxyIT`, `ProxyDefinitionTest`, `smoke.sh`) and is green in CI; my own reproduction (the real `Caddyfile` + a stub) lives only in my scratch folder and was removed. I deliberately did not add a backend integration test for SEC-G1-5 (Low): it needs the full server stack, which I could not run locally within the memory budget, and an unrunnable-here test would risk destabilising CI for a finding the API already neutralises. No test was deleted, disabled or weakened.

**Counts.** CI 52241541912 (the tested state `0fbf7770`), green in all eight jobs: 1,702 unit, 2,229 integration (703 + 879 + 647, 2 skipped as before), 135 browser. Unchanged from the rework-1 run 52239053802; this report adds no test. I ran no full suite locally; the full suites run in CI.

## ▶ START NEXT AGENT
See the end of the note "security-tester → architect (gate G-1, round 2 PASS)" in `HANDOFF.md`.

# Part "Gate G-2": batches 5 and 6 and the rework before the gate (6b)
**Date:** 2026-12-28 · **Round:** 1 · **Tested state:** `ca4c59e5` (branch `phase/P1-phase-end-fix-round`; product code as in `ccd9b6e4`) · **CI of that state:** 52341472529, green in all eight jobs. The run with my one added test is in the hand-back.

## Verdict: PASS WITH RISKS
No Critical and no High finding. Under ADR-008 nothing here blocks, so the gate goes on to the architect (for BUG-4, BUG-5 and the open points) and then to the manager. What remains: one **Medium** (SEC-G2-1, the shared budget for the former-mailbox warning) and one **Low** (SEC-G2-2, the number-presence check on the flat screens), plus observations. Point 1 of section 7a was run on the started definition and is **green**.

**The repository is public.** No finding here is an open Critical or High, so none is withheld from the tracked file on that ground; but the exact steps of SEC-G2-1 and SEC-G2-2 are kept out of the tracked files, the test names and the commit message, and are in the hand-back to the coordinator only. My added test asserts the defensive property (a request that is not known gets the same answer), not any abuse.

### Not run, by nobody, and never counted as passed
A real server, a real domain, a certificate of a public authority, a real mailbox, the device checks DC-1 to DC-17, IPv6, two servers behind one proxy, a strict profile as a whole server. The mobile app was not started (its part is read in its tests and in CI).

**No default is approved** (D-1 to D-40): **Default applied, product owner to review.** The Hindi and Marathi mail texts of `notifications-f025` and `notifications-p1` are drafts.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | `operator_pass` and `held_mail` are keyed-hash / society-scoped; `held_mail` has RLS by society and cannot be read or sent by another society (`HeldMailIT.theAddressBelongsToItsSocietyAndCannotBeChanged`, read; my `G2` scratch check: a second society is untouched). The two audit-trail functions answer only for the bound society (row 11, B-096). No new endpoint; the three address-change paths keep their role checks (`@PreAuthorize`, `activeAdmin`, operator command). |
| 2 | Authentication | Pass | B-089/B-090/B-095/B-111: a code request that is **not known** is answered only from rows every number can have; a reserve code, a device mark and an operator pass never enter it. Shown by my own `StrangerAfterAChangeSecurityTesterIT` (green) across every state a person can be put in, and by `StrangerNoticesNothingTesterIT`/`SameAnswerIT`/`KeptOutIT` (read). A pass is no login; it ends with the first login and after 30 minutes; a forged `operator_pass` row grants code requests only, never a session. |
| 3 | Injection | Pass | B-098/ADR-007: `regexp_like` uses a **constant** pattern (`EmailAddress.SQL_FORMAT`); the text matched is the stored `person.email` column, length-capped at 254; no user value reaches the pattern. PostgreSQL's regex engine is NFA/DFA (not a backtracking engine), so a damaged stored address cannot drive catastrophic backtracking. New SQL in V37/V38 and `NotificationStore`/`AuditTrail` is parameterised. |
| 4 | Input validation / mass assignment | Pass | DTOs on every path; a resident cannot name the person in a mail, set `confirmed`, or reach another society. `NetworkAddress.parse` accepts only a single host address (no range, group, port or name); `free-number` reads its two values from the environment, not the command line. |
| 5 | Sensitive data / PII | Pass | B-097: every mail to an unconfirmed address names no person — the `.unnamed` templates in all three languages hold no `{name}`, and `TemplateCatalogue` refuses to start if one did. The former-mailbox address lives only in `held_mail` (never a log line: `EmailSender` logs the masked address only; `MailBudget` warns with the society id and figures only; `HeldMailIT.theAddressIsGoneWithEveryResultOfTheFirstTry`). |
| 6 | Payments | N/A | Batches 5 and 6 change no payment code. |
| 7 | File uploads | N/A | Not touched by these batches (files are batch 7). |
| 8 | Rate limiting & abuse | **Pass with risks** | B-094 now counts refused admin tries (an improvement: before this round they were uncounted, SEC-2). Residual SEC-G2-2 (Low): the flat screens take up to 10 people per request and count the request once. Residual SEC-G2-1 (Medium): the former-mailbox warning shares the CHANGED mail budget. |
| 9 | Headers, CORS | Pass | On the started definition the API answers carry HSTS, `nosniff`, `X-Frame-Options: DENY`, no `Server`/`Via`; `/actuator*` → 404 (`smoke.sh` on this build). No CORS or token-storage change in these batches. |
| 10 | Dependencies | N/A | No dependency changed in batches 5 and 6 (`git diff` of `pom.xml`/lockfiles: none). `pnpm audit` runs in CI, green in 52341472529. |
| 11 | Audit trail | Pass | `NUMBER_FREED` (operator, no number/address), `ADMIN_ACTION_REFUSED` (admin, kind only — `AdminRefusalsTesterIT`), `EMAIL_CHANGED`/`EMAIL_SET`/`EMAIL_CHANGE_REFUSED` (keyed hashes only). `member_had_role_since` and `login_changes_by_others` are `SECURITY DEFINER`, `MANDATORY`-transactional, scoped to `hsp_rls.current_society()`, and return ids/booleans only. |

## 2. Point 1 of section 7a — slow callers on the started server definition (SEC-G1-1 again): GREEN
Run on my own copy of the definition (project `hsp-secg2`, own ports 28080/28443, own subnet, own volumes; the real application image built from `ca4c59e5`; taken down with `-v` afterwards, no leftovers; the product owner's `hsp-*` containers untouched).

| What | Result |
|---|---|
| 300 stalled callers held at once (over the 250 asked): 150 over **HTTP/1.1** from one source address, 150 over **HTTP/2** from a second source address, each sending complete headers that promise a body and then sending none | the API stayed reachable throughout |
| `GET /api/v1/me` probe while the stalls were held, over HTTP/1.1 | **401 in 8–37 ms** (three probes) |
| the same over HTTP/2 | **401 in 10–14 ms** (three probes) |
| a normal `POST /auth/otp` from a **third** address while the stalls were held | **202 in 107 ms** |

So on the whole started application, over HTTP/1.1 and HTTP/2, from more than two network addresses, others are answered well within a second while 300 callers are stalled. SEC-G1-1 stays closed on the real application. (Slow uploads/downloads with a login and the 40-place pools are the final run's point 4, not this gate.)

## 3. Findings
| ID | Severity | Title | Proof (effect only) | Recommended fix |
|---|---|---|---|---|
| **SEC-G2-1** | **Medium** | The former-mailbox warning shares the ordinary CHANGED mail budget | Measured on a test clock (figures in the hand-back). The e-mail to the **old** mailbox (F-025 AC-8.5 a) is the out-of-band signal of a login-address change. When the day has no CHANGED place it waits (B-091) and, after the 3-day cap (D-27/D-40), is Skipped — not sent. Because a Society Admin both performs address changes and generates account mail, the same society's CHANGED budget (40/day, society floor 5) can stay used up across the 3 days, so the warning is not delivered. **Controls already in place:** needs the `SOCIETY_ADMIN` role; the address change and the mail volume are both in the audit log and under the 50/hour admin limit; other societies are unaffected (measured); for a committee-role person the other admins are still told (B-096); the change stays in the record. This is a residual of D-7 ("the old mailbox is always told") meeting the shared daily budget; the enabling power (an admin changing a member's login e-mail) is the accepted E-8 residual of F-025. **My rating: Medium, not High** — bounded, audited, same-society, and the record remains. | Backlog, with the architect. Options: give a held CHANGED warning priority over fresh account/CHANGED mail of the same society (a reserved slice), or do not count a held former-mailbox warning against the daily budget, or raise the per-society CHANGED floor. Proposed phase: before the first real society (with BUG-5 and D-7/D-27). |
| **SEC-G2-2** | Low | The flat screens let one admin action check several numbers for presence in HSP | Measured (figures in the hand-back). B-094 now counts a refused admin try (good — before this round refused tries were free, SEC-2). Residual: a tenancy/transfer request carries up to 10 people and counts as **one** action even when refused, so one of the 50 hourly actions can still confirm several numbers as free-in-the-society; a taken number returns the neutral "in HSP" bit (F-002 E-4/SEC-29). Effective rate on these screens is about ten times the People screen's one-number-per-action. Own-society membership is already visible to the admin; cross-society answers stay neutral; everything is counted and audited. | Backlog: count one action per person resolved on the multi-person screens, or cap the people a refused request may probe. Lower than before the round. Proposed phase: Phase 2 backlog, with D-18. |

**BUG-4 and BUG-5 (the tester's two Minor defects), judged from an attacker's view (coordinator's request):**
- **BUG-4** (an ordinary stop while the former-mailbox mail is being sent loses it): **not attacker-controllable** — the moment of a server stop is not in a caller's hands and cannot be forced. A race at a restart, already Low/Minor; the change, the record and the in-app item all remain. No new severity.
- **BUG-5** (each retry uses a place of the day while the mail server is down): the self-inflicted, mail-server-down case is Minor as the tester found. The budget-sharing concern it points to is raised above as **SEC-G2-1 (Medium)**; the two share a cause (the held former-mailbox mail competes for the ordinary CHANGED budget).

## 4. The points I was asked to judge
1. **B-089/B-090/B-095/B-111 together — does the answer or its time tell that a number is registered?** No. For a request that is not known, `LoginCodeService.turn` reads the pause from the general (non-reserve) codes only and the number/address limits from non-reserve rows; the mark and the pass look-ups run for every request but change nothing on the not-known path. My `StrangerAfterAChangeSecurityTesterIT` put the registered number through: a code / reserve code, an address change by the admin and by the person, a number change, access ended, access ended-and-restored, a pass, a pass replaced, a pass with a code, a pass gone over — each with 0, 4 and 5 general codes, at 2 s / 31 s / 2 min / 47 min after. In every case the status, the seconds (±3), the problem fields and the headers matched those for a number nobody has. **`free-number`:** output and record are masked and hold no number/address; the pass ends at the first login and after 30 min; a forged row gives code requests only.
2. **The change of an address on all three ways (B-091/B-092/B-112):** codes and the proof belong to one session (`EmailConfirmation.sessionId`, checked at each step); steps cannot be skipped (`requireProof`/`requireOpenProof`); the former mailbox is stored in `held_mail` in the change transaction and sent by the worker with a lease (never twice: `interruptExpired`/`finish` delete the row with the result). `held_mail`: RLS by society, `GRANT SELECT, INSERT, DELETE` and `UPDATE(send_after)` only, purged after 3 days, in no log line. The one way the warning may fail to be delivered is the shared budget — SEC-G2-1.
3. **B-097:** no name reaches an unconfirmed address, in any of the three languages or in what is stored of the mail — the `.unnamed` templates carry no `{name}`, the catalogue refuses to start otherwise, and `MailNaming.mayName` needs the stored, confirmed address to equal the target.
4. **B-096 / ADR-012 — the two record-of-actions questions:** both filter on `hsp_rls.current_society()` and the member; without a bound society they return nothing (`@Transactional(MANDATORY)`); they return ids/booleans only. `CommitteeLoginChangedIT.theRecordOfAnotherSocietySaysNothing` (read) confirms the cross-society isolation and the column set.
5. **B-094 — what the 50/hour lets an admin learn:** on the People screen, one number per action. On the flat screens, several per action — SEC-G2-2. E-mail addresses are checked within the own society only (committee-share rule), which the admin can already see; cross-society addresses are never evaluated.
6. **B-098 / ADR-007 — `regexp_like`:** fixed pattern, length-capped stored text, NFA engine — no injected pattern and no runaway time. See row 3.
7. **Rights of the application role on V37/V38:** `operator_pass` SELECT/INSERT/DELETE (no UPDATE); `held_mail` SELECT/INSERT/DELETE + UPDATE(send_after only); the purge functions `SECURITY DEFINER`, EXECUTE to the app role only; the login/record functions REVOKE from PUBLIC, GRANT EXECUTE to the app role. These match `RlsInventoryIT`'s design matrix (green in CI).

## 5. Tests
### Added
| Class | Tests | What |
|---|---|---|
| `account/StrangerAfterAChangeSecurityTesterIT` | 1 | A registered number and one nobody has, side by side: whatever an admin, the operator or the person does to the registered one (address, number, access, operator pass in every state), a request that is not known gets the same answer — status, time, problem fields, headers — with the general codes free, almost used up and used up, at four moments after. |

- Green on this computer in a copy outside the project folder, including once with `-Dfailsafe.runOrder=reversealphabetical`. It lands in `com/hsp/account` → CI job `backend-integration-2` (about 10 min in the tester's run; one ~70 s class keeps it under 13).
- **I did not commit a test for SEC-G2-1 or SEC-G2-2:** both are below the blocking line and their figures are in the hand-back; a tracked test would spell out the method in a public repository.
- On the way my own test failed twice — both faults in the test, not the product: it compared the per-request `X-Request-Id` header (random for everyone) and used a test helper that returns no society object. Fixed (the id is treated as equal; the society comes from the admin). No product code was changed in the copy.
- No test was deleted, disabled or weakened.

## 6. Observations
1. **Memory:** I measured free memory before each heavy step and kept to the rule — the definition ran with ~4 GB free and no backend test part beside it. The user's three containers were never touched; everything I started under project `hsp-secg2` was removed (no container, volume or network of that project remains).
2. SEC-G2-1 and SEC-G2-2 are each a residual of batch 6 doing the right thing (D-7 "always told" and B-094 "refused tries count"), not a regression; I raise them so the architect can weigh the trade-offs named in the fixes.

## ▶ START NEXT AGENT
See the end of the note "security-tester → architect (gate G-2)" in `HANDOFF.md`.

---
# Part "Gate G-2, re-check": SEC-G2-1 (B-113) and SEC-G2-2 (B-116), step 7d
**Date:** 2026-12-29 · **Round:** 2 · **Tested state:** `4f953e1d` (product code `c7d35546`) · **CI of the tested state:** 52420612036 and 52422192163, green in all eight jobs. The run with my two tests is in the note in `HANDOFF.md` or in the hand-back

## Verdict: PASS WITH RISKS
**SEC-G2-1 and SEC-G2-2 are closed.** No Critical, no High. New: one Medium (SEC-G2-3), one Low (SEC-G2-4). BUG-8 is Low and can wait. Next: the manager closes gate G-2.

**The repository is public:** what is open stands here by its effect. The way and the figures are with the coordinator.

**Not run, by nobody, and not counted as passed:** a real server, a real domain, a certificate of a public authority, a real mailbox, the device checks. **Not run by me:** the whole started server definition (section 3 used its real proxy in front of the application of the tests); a run with several callers on several networks. **D-41 and D-44: Default applied, product owner to review.** Not approved.

## 1. Checklist, the two points and what they touch
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control | Pass | No new address and no new right. The society comes from the login on both ways; the count and the record belong to the person who asked. The places of a society are its own (tried) |
| 3 | Injection | Pass | The new SQL has parameters only (read) |
| 4 | Input | Pass | No new field. A caller cannot choose the day, the place or the count |
| 5 | Personal data | Pass | The refusal for a missing place comes before the new address is looked at. Records: the kind or the reason only |
| 8 | Limits and abuse | **Pass with risks** | SEC-G2-1, SEC-G2-2 closed; SEC-G2-3, SEC-G2-4, BUG-8 below |
| 11 | Record of actions | Pass | Every refusal of both kinds is recorded, with who and when |
| 10 | Packages | Pass | `node-forge` 1.5.0 is the only change; the check of the packages is green in CI |
| 2, 6, 7, 9 | Login, payments, files, headers | N/A | Not touched by B-113 and B-116 |

## 2. The two findings
**SEC-G2-1 (Medium): CLOSED.**
- **Tried** (`FormerMailboxSecurityTesterIT`): messages that wait for the next day, and meanwhile a second Society Admin ends the access of one person, changes the number of another, sets the address of a third back, and changes a fourth until he is refused. On the day every former mailbox has exactly one mail, also the address in between. Another society changes an address at the same time and its mail goes out at once.
- **Read:** a message that has its place is not asked again whether the person is active, linked or wants mails, and no later change takes its place. The only ways to change a stored address are the three with this rule; a new person and an invitation have no former mailbox. The place is asked for first, so a refusal is the same for every new address. The operator's command asks for none.
- **Can anybody inside a society still bring about that a former mailbox is not told?** I found no way. What is left are the cases of `02-design.md` 15.4 (the mail server of the receiver, no mail server for 3 days, a server that is killed); none is in the hands of a member.
- **Accepted before and unchanged (Low):** a Society Admin can use up the places of his own society; then changes are refused, loudly.

**SEC-G2-2 (Low): CLOSED.**
- **Tried** (`FlatPeopleSecurityTesterIT`): one Society Admin, all five screens at the same moment, 25 refused requests with one to three people: 40 looked at, 40 counted, 25 records, nothing for another society. Under far more requests in section 3 the count and the records agreed every time, also for two admins of two societies, and no count was lost.
- **Read:** the five endpoints are the only callers, each inside `countingWhatWasLookedAt`; the count comes before the number is looked at; outside the wrapper it refuses. The answers at the limit do not depend on the number (test of the tester).

**Both tests are red on the code before the repairs** (`c4c52b7e`) and green now.

## 3. Findings
| ID | Severity | Title | Effect | Recommended repair |
|---|---|---|---|---|
| **SEC-G2-3** (B-120) | **Medium** | Many requests of one person at the same moment make the API slow for every society | See below. Not new and not caused by B-113 or B-116 | One person gets only a few places for requests at the same moment, refused at once and before a database connection is taken: the class `PersonPlaces` that T-7.4 (B-107) builds anyway. And a bound for the changes of one society that wait for each other, so that several persons cannot do it together. Conditions: while one person sends very many requests, others are answered about as fast as before; no screen of web or phone is refused in normal use |
| **SEC-G2-4** (B-121) | Low | Changes of an address that are refused for a missing place are recorded without a limit | Tried: each one leaves a record and counts nowhere, for a Society Admin and for a person with a valid new code. It works only while his society or the installation has no place. It fills the table of records slowly and hides nothing; nothing is learned by it | Record it once in the hour, as `ActionLimiter` does for a limit that is reached, or count it as an action |
| **BUG-8** (B-119) | Low | A Society Admin can pass his limit of 50 under many requests at the same moment | Seen again. Every person is counted and recorded, afterwards he is stopped for the hour, and the answers about other societies stay neutral. So he learns about some hundred numbers at most, once in the hour, and leaves a record of every refusal | The repair of SEC-G2-3 takes the crowd away, and with it most of this. **It can wait for the architect** |

**SEC-G2-3, judged by the measure of SEC-G1-1:**
| Question | SEC-G1-1 (High, closed) | SEC-G2-3 |
|---|---|---|
| Which login? | None | The strong effect needs a Society Admin. With the login of a resident, or without a login, it is weak: about the slowness that the same number of ordinary requests makes |
| Full stop or slowness? | Full stop of the API | Slowness, of seconds, in the worst case near half a minute. Everybody was still answered; no request ended with an error of the application |
| What does it cost the caller? | Almost nothing, idle connections | A steady stream of many requests with his own login |
| Does it end by itself? | When the caller stops | Yes, the next answer after the end was fast again |
| Data | None | None |
| Can he be found? | No | Yes, the requests carry his login; there is no warning of its own |

**Cause, measured:** nearly all database connections of the server were held by requests that waited for each other in one society, while all others waited for a connection. The tester's suspicion is right.
**Do the general limits help? No.** The proxy limits sizes, slow bodies and the places for files, not ordinary requests; the limits of D-30 are for a few heavy requests. Tried through the real `Caddyfile`: nothing was refused by a limit there.
**Why Medium:** it crosses the border between societies, which speaks against Low. It is no stop, it needs a trusted role, it ends at once and its author can be found, which speaks against High. B-107 has the same severity: there a resident is enough, but only files stand still.
**Place:** batch 7, next to T-7.4. In any case before a second society uses one server.

## 4. Tests and runs
**Added:** `account/FormerMailboxSecurityTesterIT` (1), `account/FlatPeopleSecurityTesterIT` (1), a few seconds without the start of a server, in `backend-integration-2`. They assert the protection only. **Not committed:** the measurements of section 3.
**Runs here,** one part at a time and with at least 3.0 GB of memory free before each start: my two tests on both states, one probe for SEC-G2-4, three runs of the measurement (one through the proxy, two straight to the port).
**Two faults of my own measurement, no findings:** a reader that did not take the end of an answer, and a first connection that did not try again. In the run through the proxy a part of the answers was 502, also for harmless requests: new connections from the container to this computer took longer than 5 seconds. That comes from the arrangement on this computer, so the figures come from the runs straight to the port.
No test was deleted, disabled or weakened; no product code was changed.

## 5. Observations
1. The share of a society is computed from the number of active societies at that moment (read, not tried). While there is only one, it may book every place of three days; a second society that joins then waits for the next free day. Only the operator adds a society, and his command needs no place. For F-023.
2. A place that is refused at the end of a request does not say anything about the new address, neither in the text nor by the order of the work.

## ▶ START NEXT AGENT
See the end of the note "security-tester → manager (gate G-2, re-check)" in `HANDOFF.md`.

---
# Part "Final run": the whole of Phase 1, step 9

**Tested state:** `90efffc9`, 2026-12-30, on mains power. **Tester:** security-tester, on a clean clone and on an own copy of the started server definition with two societies and one person for each role.
**How this part was written:** the security tester could not save the report. The coordinating session wrote it down from the hand-back, after the product owner agreed. See section 6 for what that means for the evidence.

## Verdict: PASS WITH RISKS
No Critical and no High finding. By ADR-008 nothing here blocks the sign-off. One finding is new (O-F-1, Low).

### Not run, and never counted as passed
- A real server with its domain, public certificate and mailbox; IPv6; two servers behind one proxy.
- The checks on real phones (DC-1 to DC-17).
- The points of section 7a ran with the virus scan service switched off. The tester's half of the final run tried the real scan service apart from that.
- No new security test was added to the code in this part.

## 1. Checklist
| # | Area | Result | Evidence |
|---|---|---|---|
| 1 | Access control, other flat, role or society | Pass | Queries are bound to society and flat; bills, payments, complaints, files, exports and messages of another society or role were refused; the application role reads no row of another society; row level security on the tables tried; the role is no superuser and cannot bypass it; tests for each role in CI, `RlsInventoryIT` |
| 2 | Login and sessions | Pass | One-time code, short-lived access token, rotation of the refresh token, revocation, limits |
| 3 | Injection | Pass | Bound parameters; `QueryValueGuard`; escaping in exports (ADR-010) |
| 4 | Input checks, mass assignment | Pass | Role, society, paid amount and status cannot be set by the caller; totals are computed on the server |
| 5 | Personal data and secrets | Pass | Notification keys are stored encrypted (B-044); secrets of the server are checked at the start (B-102); none found in code, history or pictures |
| 6 | Payments | N/A | Phase 2 |
| 7 | Uploads | Pass | Limits for type and size; private storage; residents attach no PDF; a PDF is stored only after a clean scan (B-065); login comes first; places for each person (B-107) |
| 8 | Limits for requests | Pass | See section 2; the rest is in section 4 |
| 9 | Headers, CORS, storage on the phone | Pass | Safe headers, exact origins, tokens in the secure store; the technical addresses are not reachable through the proxy |
| 10 | Dependencies | Pass | The package checks report nothing; `minimatch` 11.0.31. The container images are not checked, see O-F-1 |
| 11 | Audit trail | Pass | Stated by the security tester; no detail was handed back |

## 2. The points of section 7a, on the started server definition
| Point | Result | Effect seen |
|---|---|---|
| 1 | Holds | The other society was answered every time; the API did not stop |
| 4 | Holds | With slow transfers under a login the residents were still served fast; an upload without a login is refused before its content is read |
| 7 | Holds | A burst of one person is capped with a clear "too many at the same time"; the other society was always answered. It is a bounded slowdown, never a stop |

## 3. The new pieces of batches 7 to 11, tried live
- **System status:** without a login refused; with a login one word only.
- **`QueryValueGuard`:** an unfit value gives 400 with the name of the field and does not repeat the value; normal values pass.
- **V42:** the function for the natural order belongs to the owner role, runs with the rights of the caller and may be used by the application role. Row level security is on for the five tables it touches.
- **B-044:** the functions for the notification keys may be used by the application role only, and that role cannot read the table of the keys.

## 4. Findings
| ID | Severity | Finding | Place |
|---|---|---|---|
| B-125 | Medium | Nobody is warned when the virus signatures are old or the scan is away for long | Warn the operator, before the first real society |
| SEC-G2-3 / B-120, the rest | Medium | Several callers together can still slow the server. Known, accepted as a default (`02-design.md` 16.6, D-46), not approved by the product owner | Phase 2 |
| B-123 | Low | The number of scans at the same moment has no limit for the whole server | Phase 2 |
| B-128 | Low | While the database is down the API answers "not logged in" instead of a server error. Nobody is logged out, but monitoring may misread it, and places for requests may stay counted for a while after the recovery | Backlog |
| B-107, the rest | Low | The places for files are counted for each person, not for each society | Phase 2 |
| **O-F-1 (B-134), new** | Low | CI does not check the container images of the server definition for known weaknesses, and Dependabot does not watch them | Phase 2 |

**B-124** (two texts still say that PDFs are not checked) is a wrong text, not a weakness.

## 5. Points for others
- **Product owner, D-24 (Low, information):** the sum "Earlier dues of the flat" shows no number, date or title. Where the interest rule and its rate are printed on a bill, a new resident can still roughly estimate the earlier unpaid amount.
- **Architect:** a dated note on ADR-012 for the function that reads the notification keys, and the rights of the V42 function.

## 6. Limits of the evidence
- **The raw results of the load measurements were not saved,** only the scripts. The results of section 2 rest on the security tester's statement and cannot be checked afterwards. The figures are left out here on purpose.
- The coordinating session confirmed itself: the clean clone, the clean package checks in the CI logs, and that the test copy of the server was taken down.
- The Manager decides whether this is enough for section 7a, or whether the points are measured once more with saved results.

## ▶ START NEXT AGENT
See the end of the note "security-tester → manager (final run)" in `HANDOFF.md`.

# Part "Re-check of B-142": new advisories in `ws` and `glob`
**Date:** 2027-01-01 · **Tested state:** `7875f8aa`, a finished install and build in an own copy, Node 24.24.0 · **Tester:** security-tester · Narrow check, not a repeat of the audit.

## Verdict: PASS WITH RISKS
No open Critical or High that can be reached in the product. For security, nothing in B-142 blocks the sign-off (ADR-008). Two Low points are new.

## 1. The three questions
| # | Question | Answer | Evidence |
|---|---|---|---|
| 1 | High or Critical left in the audit? | **No** | `pnpm audit --audit-level low`: "No known vulnerabilities found", 1,152 packages, no exception set. Installed: `ws` 7.5.16 and 8.23.4, `glob` 15.0.20, `path-scurry` 4.1.8, no older one beside them. Their checksums in the lock file are the ones of the npm registry. Difference of the lock file read in full: only these packages, `minipass` gone; no install script in them |
| 2 | Do the packages `ws` or `glob` reach the shipped web or phone app? | **No** | Phone: no file of them among the 1,633 (Android) and 1,639 (iOS) sources of the exported bundles. Web: no built file list names them, and none of the 654 built JavaScript files for browser and server has code of `ws` |
| 3 | The copy of `ws` inside Next.js 16.5.1 | **Weak version, not reachable in production** | Section 2 |

## 2. The copy inside Next.js
- **Version:** 8.2.3, from the package list of Next.js for 16.5.1. The copy itself carries no number. By that version both advisories of 2026-12-31 cover it (GHSA-25qv-j4h4-x525, GHSA-8862-65x6-997w), and so do older ones, five of them High. The second one needs compression, which Next.js leaves off for its development connection.
- **Production: not loaded, not reachable.** Both ways to start were run with a recorder for loaded modules: `next start`, and the start call that the stand-alone server makes. Six addresses were asked for a WebSocket: none was opened, and the copy was never loaded. In the code only the development part uses it as a server. The one other place takes it as a client, only if Node has no `WebSocket` of its own; Node 24 has one, and our code opens none.
- **`next dev`: loaded and reachable.** The same recorder saw it load, and a connection was opened. Pages of other websites are refused by their origin. A program in the same network is not, because `next dev` listens on all network addresses by default.
- **A newer Next.js does not help yet.** 16.5.3 (latest) and 16.6.0-canary.41 carry the identical file. An override cannot change it.

## 3. Findings
| ID | Severity | Finding | Recommended |
|---|---|---|---|
| SEC-B142-1 | **Low** (published as High) | Somebody in the same network can make the development server of a developer hang or stop. No data of residents and no server of ours is touched | Let `next dev` listen on the own computer only; take the Next.js release that renews the copy. Until then keep production on Node 24 and never run `next dev` on a server |
| SEC-B142-2 | **Low** | The production web server neither answers nor closes a request for a WebSocket on an address it does not know; still open after 6 s. Such connections can pile up. No crash and no data. By its settings our proxy ends them after 60 s; read, not tried | Refuse these requests at the proxy, together with the rest of SEC-G2-3 (B-120) |

## 4. Not checked
- The two weaknesses were not tried out against the copy; the judgement rests on its version and on whether it can be reached.
- The real stand-alone image and the way through the proxy. The same start call was run on the normal build instead.
- Copies inside test tools (Playwright, Vite, Vitest, React DevTools) and the copy of `glob` inside Next.js: seen, not judged. The audit cannot see any of them.
- The app on a phone, and the CI run of this commit.
- No automated test was added: the change has no code of ours.

## ▶ START NEXT AGENT
See the end of the note "security-tester → manager (B-142)" in `HANDOFF.md`.
