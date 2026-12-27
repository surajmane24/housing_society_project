# F-025 Login codes by e-mail: Security report
**Author:** security-tester · **Date:** 2026-12-27 · **Build/commit:** product `912d9a79`, tests `5dde6dfb` (CI 52092335293 green on `5dde6dfb`) · **Round:** 1

## Verdict: PASS WITH RISKS
0 Critical, 0 High, 0 Medium, **4 Low**, 2 Info. Nothing blocks the sign-off (ADR-008). I changed no product code and added no test (section 3 says why).

How to read "proof": **run** = I made it happen on my own local stack (a fresh jar of this branch, its own PostgreSQL/Mailpit/S3 containers, the app started as a black box with every network address faked); **read** = seen in the code or the schema only; **reasoned** = a conclusion.

Of the 132 criteria the security part is AC-4.8, AC-12.11, AC-14.2, AC-14.4 and the permission table 4a: all met, except AC-14.4 is **partly** (SEC-1, Low). OC-1 to OC-8, DC-15, DC-17 are **not run** (no real provider, no phone) and are never counted as passed.

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | Pass | Run: resident→`PUT /people/{id}/login-email` 403; Sec-Two admin→Sec-One person 404 (set, read full address, `GET /people/{id}`); resident→`GET /people/{id}` 403, →`/people/email-summary` 403; admin→own address via people endpoint 409 `OWN_ACCESS`. Every cross-society path is scoped by `@TenantId`+RLS; the login path crosses societies only through the narrow definer `login_by_mobile`, restricted to two callers by the GuardRails arch rule (INFO-1) |
| 2 | Authentication | Pass | Run: 3-step own change needs a code from the current mailbox, bound to the session (step skipped → 409 `EMAIL_CHANGE_NOT_PROVED`; proof unusable in a second session); after the change the other sessions get 401 and the new address is confirmed only by a code to it. Admin/operator change: not confirmed, all person sessions end, open login codes die. JWT/refresh/known-device unchanged from F-002/F-024 and re-checked |
| 3 | Injection | Pass | Read: all new DB access is parameterised `JdbcClient`/JPA; the only native `LIKE` (people filter) escapes `\ % _`. Mail: `EmailAddress` is ASCII, no spaces/controls/list syntax; From + subject one line; HTML escaped; header-injection file `EmailHeaderSecurityTest` + `AddressChangedMailpitIT` (hostile name stays text, single HSP link). Log injection: addresses/numbers/codes never in a log line written by HSP code |
| 4 | Input validation / mass assignment | Pass | Run: `PUT /me` with `email`,`role`,`societyId` in the body → 200, stored address unchanged (`email` no longer a field). Admin `confirmed:true` in the body does **not** set the confirmed state (stored NOT_CONFIRMED). DTOs only; `@ValidEmail`/`@ValidMobile`/`@SafeText`; 254-char cap; bad addresses 400 on the field |
| 5 | Sensitive data / PII / secrets | Pass with risks | Run: 11 mailed codes and 4 test addresses searched in a full root=**TRACE** log — **no code, token or device mark appears** (good). But full addresses and numbers DO appear under root=TRACE via two Hibernate statement-dump categories: **SEC-1 (Low)**. Secret scan of the whole branch diff: no secret, only `local-only-*` test values |
| 6 | Payments | N/A | F-025 touches no money |
| 7 | File uploads | N/A | No upload path changed |
| 8 | Rate limiting | Pass with risks | Run: the 429 body (code, retryAfterSeconds, detail) is **identical** for a registered and an unknown number. Per-number / per-number+address / known-device reserve / 50-per-admin / family limits all hold and count in the DB. SEC-2 (admin failed actions not throttled), SEC-3 (BUG-1 reserve), SEC-4 (mailbox flooding) are the documented residuals |
| 9 | Headers, CORS, mobile token storage | Pass | Run: `hsp_device` and `hsp_refresh` cookies are `HttpOnly; SameSite=Strict; Path=/api/v1/auth` (Secure is set in strict mode; `cookie-secure:true` is required by the start-up guard and covered by `ProductionCookieIT`). The device mark is never in the web body; mobile keeps it in `expo-secure-store` (`WHEN_UNLOCKED_THIS_DEVICE_ONLY`), not AsyncStorage. CORS unchanged, no `*`, https-only in strict mode |
| 10 | Dependencies | Pass | Read: the branch adds **no** backend dependency (`pom.xml` diff is one comment) and **no** node package (`package.json` adds scripts only, `pnpm-lock.yaml` unchanged). The surface equals F-012, whose osv-scanner run (167 packages) and `pnpm audit` were clean 2026-12-27 |
| 11 | Audit trail | Pass | Run/read: `EMAIL_SET/EMAIL_CHANGED` (path self/admin/operator, old+new keyed hash, confirmed flag), `EMAIL_CHANGE_REFUSED` (reason), `EMAIL_CONFIRMED` (path), `ADMIN_LIMIT_REACHED`, `FAMILY_ADD_*`, `INVITE_RENEWED` (actor operator). Run (`PersonLoginEmailIT`, read): no `@`, no number, no code in any row; login-code mails leave no notification-log entry (AC-14.3) |

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-1 | Low | Under root `TRACE` logging, full login e-mail addresses and mobile numbers are written to the server log | Run on the local stack with root=TRACE: a changed address and the owner's number appear inline in the SQL dump of the Hibernate categories `org.hibernate.orm.resource.registry` and `org.hibernate.orm.resource.jdbc` (the pooled `PreparedStatement.toString()` renders bound values). No code, refresh token or device mark appears (searched, 0 hits). `application.yml` pins `org.hibernate.orm.jdbc.bind/.core/.jdbc.extract/.jdbc.error` to INFO but **not** `org.hibernate.orm.resource.*`, so the pin-list does not hold "also when somebody sets the root level to TRACE" (AC-14.2/14.4 intent). The dev test `NoSecretAnywhereIT` cannot see it: it raises only chosen loggers, root stays INFO | Add `org.hibernate.orm.resource.registry` and `org.hibernate.orm.resource.jdbc` to the INFO pin-list in `application.yml` (same one-line pattern as the existing pins and the F-010 cookie-at-DEBUG fix); and/or a README line that root=TRACE must not be used on a server with real data |
| SEC-2 | Low | A Society Admin's **failed** actions do not count toward the 50/hour limit (B-014) | Read + reasoned: in `PeopleCommandService.invite`/`changeMobile` and the admin address change, `limiter.take` joins the action transaction, which rolls back on a refusal, so the attempt is un-counted (matches AC-12.7 wording "accepted"). An admin can therefore probe numbers/addresses with unlimited failed tries. Info gained is limited to his own society (already visible to him) plus the pre-existing neutral cross-society "number exists" yes/no; a failed invite sends no mail (no amplification). Serialised by the society lock | B-014: count a bounded number of refused admin actions too, or add a separate low cap on refusals, so the throttle also limits probing |
| SEC-3 | Low | On a shared device only the last person keeps the known-device reserve (= BUG-1) | Run (`knownGap_bug1_…`, and reproduced): one browser holds one `hsp_device` mark; a second login on it replaces the first person's mark, so under an E-10 attack the earlier person — the only Society Admin included — is refused on that device for up to ~23 h although he logged in there within 90 days. My own severity below | Store the mark per (device, number) rather than one per device: issue/keep a mark for each number that logs in on the device, within the 10-per-person cap |
| SEC-4 | Low | A mailbox's HSP login mail can be exhausted for up to an hour by a stranger (E-11 / mail-bombing residual) | Reasoned from `MailBudget` (read) and design 7.2: 10 login-code mails/hour per address, counted by whoever asks and across a second number or society that shares the address; then even a known-device request is accepted but no mail arrives until the hour rolls. Bounded (13/day per number), self-heals, no takeover | Accept as the documented E-11 residual (AC-12.11), or add a per-recipient-domain spread; revisit with a real provider (OC-3, OC-4) |
| INFO-1 | Info | The app DB role can resolve any mobile number to its person name, e-mail, society and roles across all societies via `hsp_rls.login_by_mobile` | Run as `hsp_app`: a direct `select from person` with no society context returns 0 rows (RLS), but `login_by_mobile('<other-society number>')` returns the full address. This is **by design** (design 7.5: login needs it before the society is known) and bounded by the GuardRails rule that only `LoginCodeResolver` and `LoginCodeService` may call it. It is a defence-in-depth exposure if an attacker ever runs arbitrary SQL as the app role; it widens the pre-F-025 `access_by_mobile` (roles/status) with name+email+society_name | None required; keep the caller allow-list and the DEFINER + fixed `search_path`. Noted for AC-12.11 |
| INFO-2 | Info | People with a pre-F-025 badly-formatted address cannot log in and the per-society screen does not show it (= test observation 1) | Read + design N-6: such a person is counted in the start-up line but excluded from "N people cannot log in"; by design, only possible for data from before F-025 (no new person can have a bad-format address — DB check `ck_person_email_required` + `EmailAddress`). Availability only | A README note / a later screen count; backlog |

### 2.1 What stays possible after F-025 (AC-12.11 — in effect, not hidden)
- **E-7:** a thief who holds an unlocked phone **with the current mailbox open on it** can change the login address; the old mailbox is still told and the other sessions end. A person who has no address needs only the new mailbox (BR-7) — only pre-F-025 people can be in that state.
- **E-8:** a dishonest or taken-over Society Admin, the operator, or whoever types a new person's address can move an account to another mailbox. It is recorded, both mailboxes and the other admins are told, and sessions end — but it is not prevented. A one-admin society has no second pair of eyes.
- **E-10:** a stranger with two or more network addresses can use up a number's day; the person then cannot log in **on a device he never used** for up to 24 h. SEC-3/BUG-1 is a sub-case that also hits a shared device and the only admin (~23 h). Logged-in people and known devices notice nothing; the operator can always `change-email`/`renew-invite` out of band.
- **E-11 / SEC-4:** a mailbox's login (and up to 3 proof) code mails can be exhausted for an hour, 13 login mails/day per number.
- **A shared mailbox** (≤4 people, never a committee person): everyone who reads it can log in as each of them.
- **INFO-1:** the app DB role is a mobile→address oracle across societies if arbitrary SQL ever runs as it.

## My own severity (not taken from the Tester)
- **BUG-1 (SEC-3): Low.** It denies a *convenience reserve*, not access; no account is taken over and no one else gets in. It needs the conjunction of an active multi-address E-10 attack on that exact number, a shared device where someone else logged in last, no other known device, and the victim logged out. The only-admin lock-out is bounded (~23 h, self-healing) and the operator can resolve it out of band (US-10). It is a strict subset of the already-accepted E-10/Q9 residual — only previously undocumented. Non-blocking; document in AC-12.11 and backlog the per-number mark fix.
- **Test observation 1 (INFO-2): Low/Info.** Availability only, pre-F-025 data only, by design (N-6).
- **Test observation 2 (SEC-4): Low.** The documented E-11 mailbox-flooding residual; bounded and self-healing, no confidentiality/integrity loss.
- **Test observation 3 (SEC-2): Low.** Spec-conformant ("accepted" actions), but the B-014 throttle does not limit failed-attempt probing; limited info, no mail amplification.

## 3. Security tests added
**None.** The dev/tester suite already covers these properties and I independently confirmed each reproduces the real running behaviour by black-box tests against a fresh jar of this branch: same answer/headers/429 for every account kind (`SameAnswerIT`, `AnswerTimeIT`, `CodeLimitIT`), cross-society 403/404 and the permission matrix (`PersonLoginEmailIT`, `OtherSocietyIT`, `LoginEmailMatrixIT`, `PlatformTablesRlsIT`), mass-assignment (`MyLoginEmailIT`, `ProfileUpdateIT`), takeover/session/race (`MyLoginEmailIT`, `ChangeRaceIT`, `KnownDeviceForgottenIT`), no secret in logs/DB/answers (`NoSecretAnywhereIT`), DB rights and RLS (`PlatformTablesRlsIT`), mail injection (`EmailHeaderSecurityTest`, `AddressChangedMailpitIT`). The one new gap (SEC-1) only shows under root=TRACE; a reliable CI assertion needs a bespoke root-logger harness the existing `NoSecretAnywhereIT` does not have, and the finding is Low and non-blocking, so I did not add a fragile test or spend a full ~20-minute CI cycle for it. I must not repair product code.

### 3.1 Checks I ran that held
- DB grants: `mail_address_attempt`/`action_attempt` = SELECT,INSERT only (no UPDATE/DELETE — a count cannot be un-done; confirmed `delete`/`update` → permission denied); `mail_daily_count` has no DELETE; `action_attempt` has RLS enabled; `known_device` is class-T (hashes only, no society data). The three new definers are `SECURITY DEFINER` with `search_path=pg_catalog,pg_temp`.
- Same `/auth/otp` response (status, four keys, every header) and same 429 body across registered / unknown / deactivated / expired / no-address / bad-address; same `OTP_INCORRECT triesLeft` for a wrong code on a non-loggable number (AC-4.5).
- `confirm_login_email` confirms only when the address still matches and is not yet confirmed (read + `PlatformTablesRlsIT`).

## 4. Not run (never reported as passed)
OC-1 to OC-8 (real mail provider, sender domain, SPF/DKIM/DMARC, provider limits/retention), DC-15, DC-17 (real phone). A real two-server deployment and the proxy/`X-Forwarded-For` handling (B-004).

## 5. Proposed backlog (the Manager decides the phase)
1. SEC-1: add the two `org.hibernate.orm.resource.*` categories to the INFO pin-list; README line on TRACE. (Small.)
2. SEC-3 / BUG-1: per-(device,number) mark. Document the residual in AC-12.11 now.
3. SEC-2: count/limit refused admin actions (B-014).
4. SEC-4: per-recipient-domain mail spread; revisit with a real provider (B-045/OC-3/OC-4).
5. INFO-2: show pre-F-025 un-loggable people somewhere in the society UI.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` done, verdict PASS WITH RISKS, 0 Critical or High, status "Security done" |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. The Manager confirms the severity of BUG-1 (I rate it Low, non-blocking). SEC-1 to SEC-4 and INFO-2 are Low/Info for the backlog. Q1 to Q19, N-1 to N-17 stay applied, product owner to review; Q18 (mail provider + sender domain) and the hi/mr drafts before the first real society; OC-1 to OC-8, DC-15, DC-17 not run |

**Copy-paste prompt:**
> Use the **manager** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-025, Phase 1 phase-end checks) → `01-requirements.md` → `03-dev-notes.md` (12.9, 12.10) → `04-test-report.md` → `05-security-report.md` → the latest `HANDOFF.md` note (security-tester → manager).
> 2. Work on branch `feature/F-025-login-codes-by-email`. Never commit to `housing_society_1`.
> 3. Check before starting: the plan status of F-025 is "Security done", `05-security-report.md` exists, no uncommitted change in tracked files (the untracked `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: review the feature and decide the sign-off → `06-manager-review.md`, committed and pushed; on sign-off prepare the pull request to `housing_society_1` (stacked after F-012 if not yet merged, ADR-011).
> 5. Focus on: confirm your severity for BUG-1 (security rates it Low, non-blocking); place SEC-1 to SEC-4 and INFO-2 (all Low/Info) and BUG-2 in a backlog phase; the 3 partly-met ACs (AC-8.3, AC-12.3, AC-12.11) and AC-14.4 partly (SEC-1). Watch out: OC-1 to OC-8, DC-15, DC-17 are not run and never passed; the hi/mr texts are drafts.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
