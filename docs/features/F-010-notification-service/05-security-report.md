# F-010 Notification service: Security report (slice A, core and inbox)
**Author:** security-tester · **Date:** 2026-12-21 · **Build/commit:** `7e35ada` plus my new test file · **Round:** 1 (slice A only)

## Verdict: PASS WITH RISKS
0 Critical, 0 High, 0 Medium, **3 Low** (SEC-1 R-6, SEC-2 UNKNOWN_TYPE, SEC-3 no database guard against UPDATE of sent texts), 5 observations. Nothing blocks the sign-off (ADR-008). Slice A is sound: a person reads only his own inbox (all six roles, other society, ended link, guessed ids, extra parameters: the same 404 as for a made-up id), the V18 tables and the four functions as `hsp_app` behave as designed, no request of one society is processed or shown under another society, hostile and very long texts come out safe in every Channel text, the NUL marker (U+0001) is never shown, and logs carry ids and codes only. Two points need a ruling of the Manager before slice E (money types): **R-6** (SEC-1) and the behaviour for an unknown type during a rolling deployment (**SEC-2**). Both are Low today because no production type is requested yet; SEC-1 becomes a Medium gate for slice E.

## 0. What I did, and what I only read
Branch `feature/F-010-notification-service`, head `7e35ada` (status "Testing slice A done", tree clean). Read: `CLAUDE.md`, design 4, 5.2 to 5.5, 5.10, 7, 8, 11, 13.1, `03-dev-notes.md` 4 to 9, `04-test-report.md` 5 and 9, last HANDOFF note. Code read: `InboxService`, `MyInboxController`, `InboxItemRepository`, `FlatRecipients.currentFlatIds`, `NotificationStore`, `NotificationProcessor`, `NotificationWorker`, `DeliveryWorker`, `DefaultNotificationService`, `RecipientFinder` and the three resolvers, `RequestCodec`, `TemplateRenderer`, `PushText`, `RolePermissions`, V18 (tables, policies, grants, functions), `SocietyContext`, the web and phone inbox screens and `notificationTarget`.
**Ran** = executed by a test (mine or an existing one I re-ran); **Read** = code reading only.
Tests: one new class `NotificationSecurityTesterIT` (**16 tests, all green**, application role `hsp_app`, real API on a PostgreSQL 16 container, table owner only prepares and checks). Affected classes re-run in one `mvn verify` (`Notification*IT`, `InboxIT`, `RecipientFinderIT`, `DeliveryWorker*IT`, `SlowProviderIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`): green, 0 failures, 0 errors. The full suite was not repeated (CI).

## 1. Checklist
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass with finding** | 1a to 1d. SEC-1 (R-6, Low) is the only gap |
| 2 | Authentication | N/A | No change to login, tokens or sessions; the inbox endpoints need a valid session (Ran: 401 for no token, garbage token, unsigned token, empty bearer, on all five endpoints) |
| 3 | Injection | **Pass** | 3a. JPQL with bound parameters; the only native SQL (`NotificationStore`) is bound parameters or fixed text (Read); category is whitelisted; hostile Values are plain text in every Channel text (Ran) |
| 4 | Input validation / mass assignment | **Pass** | No request body at all on N1 to N5; the member comes from the session (Ran: `memberId`, `recipientMemberId`, `societyId` in the query have no effect); paging capped; `unreadOnly=maybe`, `page=-1`, `size=1000000` are 400 |
| 5 | Sensitive data / PII / secrets | **Pass with observations** | Answers show only the designed fields (Ran); logs: ids and codes only (Ran, tester's `NotificationLogContentIT` re-run); no secret in the diff (Read, pattern scan); OBS-2 values kept 90 days |
| 6 | Payments | N/A | No money type in slice A (slice E). R-6 is assessed for it in section 4 |
| 7 | File uploads | N/A | None |
| 8 | Rate limiting | **Pass with note** | No unauthenticated endpoint; inbox reads have no per-user limit (OBS-4, B-004) |
| 9 | Headers, CORS, token storage | **Pass** | N1 and N3 answer `Cache-Control: no-store` (Ran). No new CORS rule; no new token storage (Read) |
| 10 | Dependencies | **Pass** | Section 6 |
| 11 | Audit trail | N/A | Slice A has no admin or financial action (settings and reminders come in D and E). Marking read is the person's own data |

### 1a. Access matrix and guessing (Ran)
| Case | Test | Result |
|---|---|---|
| No login, made-up bearer, unsigned JWT, empty bearer × 5 endpoints | `withoutAValidLoginEveryInboxEndpointAnswers401` | 401, no class names, no table names |
| Six roles (Society Admin, Treasurer, Committee member, Owner, Tenant, Family member): own item | `everyRoleGuessingAnotherItemGetsTheSame404AsForAMadeUpId` | 200 |
| Same six roles: another person's item, the all-zero id, a random id: GET and read | same | 404 with an **identical** body (apart from `instance` and `requestId`): no oracle for "exists for somebody else"; the other item stays unread |
| Another society (its admin and its resident) with society A's item id | `anotherSocietyGetsNothingAndSameAnswer` | 404, same body; A's item stays unread; `read-all` of B changes nothing of A |
| Ended link, item of an old flat | `InboxIT.itemsOfAnEndedLinkAreHidden`, `NotificationTesterIT.formerOwnerWhoIsNowTenantOfTheSameFlat` (re-run) | hidden while he has no current link |
| `memberId`, `recipientMemberId`, `societyId`, `sort` in the query | `hostileParametersAreRefusedWithoutLeakingAnything`, `NotificationTesterIT.noQueryParameterOpensAnotherInbox` | no effect, no other person's text |
| Permission matrix of the 5 new permissions, six roles, no login, two roles, invited person | `NotificationPermissionMatrixIT` (re-run, 4 tests) | `NOTIFICATIONS_OWN` for all six roles, not before the welcome step; the other four permissions exist in `RolePermissions` as in design 7.1 (Society Admin: all five; Treasurer: all but `NOTIFICATION_LOG_VIEW_ALL`; others none). Their endpoints do not exist yet (slices D, E) |

### 1b. What the inbox answer shows (Ran: `inboxAnswersShowOnlyTheDesignedFieldsAndAreNotCacheable`)
List item: `id, type, category, title, bodyStart, createdAt, read, flatLabel`. Details add `body, readAt, source{kind,id,available}`. No member id, society id, notification id, request key, address or recipient field. The `source.available` flag is fail-closed: with no access bean (slice A) every Source is "no longer available" (Read, `InboxService.details`). The "Open" link goes only to routes of a fixed list of Source kinds (`notificationTarget`, Read): no open redirect, no free URL.

### 1c. Own-inbox rule in code (Read)
Every query filters `recipient_member_id = session member` and `(flat_id is null or flat_id in current flats)`; the id of the member never comes from a parameter; `markAllRead` is the same filter; the committee has no endpoint to another inbox; `counts(source)` returns two numbers only.

### 1d. Other society inside a request (Ran: `aRequestOfOneSocietyNeverReachesPeopleOrFlatsOfAnother`, `NotificationIsolationIT.theWorkerOfOneSocietyNeverTouchesAnother`, `NotificationTesterIT.oneWorkerRoundServesSeveralSocietiesWithoutMixingThem`)
A request of society A that names a member of B or a flat of B reaches nobody in B (zero recipients for the flat rule, one for the member rule: only A's person); a flat id of B on the request is refused at once by the composite foreign key `fk_notification_request_flat`, in the caller's transaction, nothing stored. The worker binds each society with `SocietyContext.runAs` outside a transaction; a worker bound to society B leaves A's PENDING request alone; the sender threads run `runAs(society)` and restore it in `finally` (Read).

## 2. Findings
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-1 | **Low** now; **Medium gate for slice E** | R-6: a former owner who is now a tenant of the same flat still sees the items made while he was the owner | `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime`: after the owner link ended and a tenancy began, `GET /me/inbox-items` returns "OWNER-TIME FIGURE 12,000" and the item opens (200); the new owner's item is 404. `InboxItemRepository` filters only by "any current link" (`FlatRecipients.currentFlatIds`) | Ruling in section 4 (rule R-6a): money items stay visible only while the person still holds the link relation he was selected by. Not needed before the first money type; needed before slice E sends one |
| SEC-2 | **Low** now; Medium before the first production type if not decided | An unknown type (or rule kind, or Value kind) during a rolling deployment fails the request for good | `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound`: type `FUTURE_TYPE…` → FAILED `UNKNOWN_TYPE`; unknown rule kind and Value kind → FAILED `INTERNAL_ERROR`; nothing created, no inbox item, never tried again; the other requests of the round are processed. A bad request of a batch costs one rolled-back batch and up to 50 single transactions per round (bounded). No confidentiality effect: a notification is lost, silently for the person | Rule in section 5 (leave PENDING with a delay up to 24 hours, then FAILED); deployment rule meanwhile |
| SEC-3 | **Low** (same class as F-005 SEC-3, B-042) | The application role may UPDATE every column of sent texts and of Deliveries; no database guard | `theApplicationRoleCannotWeakenOrBypassTheTables` shows DELETE and TRUNCATE are refused and RLS cannot be switched off, but GRANT is `SELECT, INSERT, UPDATE`; no trigger makes `title`, `body`, `recipient_member_id`, `request_id` unchangeable after insert (Read, V18) | Add to B-042 (same trigger idea for F-005 payments and F-010 Notification, inbox item text, Delivery text). Phase 2 with F-013. No change now |

### Observations (no action required for the sign-off)
- **OBS-1 (functions).** `societies_with_notification_work()` and `societies_with_auto_dues_reminders()` return only society ids (`SETOF uuid`); they are executable by `hsp_app` only, SECURITY DEFINER, `search_path = pg_catalog, pg_temp`, no PUBLIC entry in the ACL; the first returns a society only with a due PENDING request or a due unclaimed Delivery (not for a future `not_before`, not for DONE) and the second only with the switch On and a live setting and society (Ran, `theFourFunctionsAreNarrowAndLockedDown`, `theWorkFunctionGivesIdsOfSocietiesWithDueWorkOnly`, `theAutoRemindersFunctionGivesOnlySocietiesWithTheSwitchOn`). `purge_old_notifications()` has no parameter, so a caller cannot choose an age; it keeps a waiting PENDING request of any age and a finished one of 89 days and removes one of 91 days with its notification (Ran, `thePurgeFunctionCannotBeSteeredByTheCaller`); `hsp_app` has no TEMP privilege and the function sets its own search path, so nothing can hide in `pg_temp` (Ran). `release_push_token(text)` needs a bound society (`42501`-style refusal "no society is bound"), accepts only 64 lower-case hex characters (null, empty, upper case, 63 and 65 characters, an SQL string: refused), removes only rows of other societies and leaves a different hash alone (Ran, `releasePushTokenNeedsASocietyAGoodHashAndTouchesOnlyOtherSocieties`). It has no caller in slice A. For slice C: the hash must be computed on the server from the presented token, never taken from the request, otherwise whoever knows a victim's hash could release the victim's registration in another society.
- **OBS-2 (data kept).** `notification_request.placeholder_values` keeps the common Values (for money types: figures of a flat) for 90 days although the texts are stored in `notification` and the request is DONE. Only the application can read it (RLS, no endpoint). Suggest the developer clears the Values of a DONE request when slice E adds money types (data minimisation). Not a finding now.
- **OBS-3 (BUG-1 marker).** U+0001 is never visible: not in the inbox JSON, push or e-mail text, any written column or the log (tester's `storedMarkerOfANulIsNeverSeenInAnyOutput` and `nulInAValueMustNotBreakTheCallersTransaction`, both re-run green). Only `RequestCodec.values()` reads `placeholder_values` and it is used only by the processor, which renders through `TemplateRenderer` and the Safe message text rule (Read). **Rule for later features:** nothing may read `placeholder_values` to show it; a new reader must go through `SafeMessageText`.
- **OBS-4 (rate).** The five inbox endpoints have no per-user limit. They read only the caller's rows with a page size of at most 100; covered by the general rate limit B-004.
- **OBS-5 (slice C hint).** `device_registration.push_token` is stored readable (varchar 512) and the app role can read it. The design forbids the token in answers, logs, attempts and audit; slice C must prove that. Encryption at rest is not required now.

## 3. Detailed checks
### 3a. Hostile text, in every Channel text (Ran)
- Tester's `hostileValuesAreSafeInEveryChannelText` (every case of `safe-text.json`, line breaks in one-line fields, `$1`, `${x}`, `\1`, `{flat}`, `%s`, a header-injection line) re-run green: Values are inserted once, with `Matcher.quoteReplacement`, never re-expanded (Read, `TemplateRenderer.fill`); titles and subjects have no line break; the push text is one line within 65 and 240 characters.
- Mine, `veryLongAndUnusualValuesAreCutSafelyInEveryChannelText`: a 100,000-character Value, 5,000 emoji, 5,000 combining marks, 20,000 lines, a long Devanagari text with conjuncts: every request is DONE (no column overflow, no exception in the caller's transaction); every stored text is within 300 / 4,000 characters; no cut splits a surrogate pair and no lone surrogate is stored; push texts keep 65 / 240 and have no line break.
- A sender that fails with a message containing an address, a Value with a line break and a fake log line: the log carries the class name, ids and codes only (`NotificationLogContentIT`, re-run green; code read: no `getMessage()` of a sender or a Value is logged anywhere in `com.hsp.notification`).
- Web and phone screens render title and body as text (`grep` for `dangerouslySetInnerHTML` and `innerHTML`: none in `web/src`, `mobile`, `packages/shared`).

### 3b. Double sends and the lease (Read, plus the tester's tests re-run green)
A Delivery is claimed with `FOR UPDATE SKIP LOCKED` and `claimed_until is null`, the claim commits before the provider is called, and the result is written only `where claimed_until = <my lease>` (`NotificationStore.finish`). A Delivery whose lease ran out becomes `FAILED INTERRUPTED` and is never claimed again (the claim requires `claimed_until is null`); a slow server that returns late finds the lease gone and records nothing (warning without text). A sender that throws or does not answer in 30 s is a permanent failure, never retried. Same key twice and parallel transactions give one request (`ON CONFLICT DO NOTHING` on the unique index); two workers share rows without overlap (`NotificationTesterIT`, `DeliveryWorkerTwoServersIT` re-run green). No path I found sends one Delivery twice.

### 3c. Retention (Read, tests re-run)
12 months for inbox items, 90 days for requests and, through the cascade, Notifications, Deliveries and attempts, 2 days for e-mail confirmations, 60 days for device rows, 7 days for the daily counter, all inside `purge_old_notifications()`. A PENDING request is never removed. Boundaries tested by `NotificationRetentionIT` and `NotificationTesterIT.retentionBoundariesAcrossSocieties`.

### 3d. V18 as `hsp_app` (Ran, `NotificationSecurityTesterIT`, plus `NotificationIsolationIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`)
`hsp_app` is no superuser, has no BYPASSRLS, CREATEROLE or CREATEDB; on the eight society tables it cannot DELETE, TRUNCATE, DISABLE ROW LEVEL SECURITY or DROP POLICY (`permission denied` / `must be owner`); it cannot create a table in `public`; it cannot DELETE from `email_daily_count`. With society A bound it cannot insert a row for B and cannot move its own row to B (`new row violates row-level security policy`); an UPDATE of B's rows touches 0 rows. Without a bound society every table gives 0 rows (`NotificationIsolationIT`).

## 4. R-6 assessment and recommended rule (for the Manager)
**What happens.** BR-17 shows an inbox item of a flat while the person has any current link to that flat. A person who was an owner, received owner items (bills, payments, reminders), sold, and is now a tenant of the same flat (a real case: he stays as the new owner's tenant) keeps seeing, and can open, the owner-time texts.
**What it can leak.** Nothing he was not sent: the items were made for him as the owner. The texts of slice E money types will carry owner-side figures (total dues with opening dues and advance, older bills, F-005 SEC-1 / BR-6). The new owner's items are never shown to him (tested). The risks are (1) a text snapshot of owner-side figures stays on the tenant screen of a person whose role has changed, and the screen of a tenant is the one that F-005 BR-6 promises never shows these figures; (2) after F-005 SEC-1 and the 2026-12-21 ruling the principle is "what a person sees follows his role now, not what he was once"; (3) a shared phone or a tenant's family can read owner figures of the flat's earlier time. "Open" is safe: the Source page applies the F-004/F-005 rules for the current role (`NotificationSourceAccess.available`, fail-closed).
**Severity.** Low in slice A (no money type exists, no exploit path). It is the same class as F-005 SEC-1 and F-004 SEC-1 (accepted Q4: an owner sees bills from before his ownership). It becomes **Medium** when slice E sends owner-side money texts and the rule below is not in place, because then it is the exact leak that F-005 SEC-1 closed.
**Recommended rule R-6a (Manager to decide before slice E, developer builds it in T-E1).**
1. Store with each Notification and inbox item the **relations the person was selected by** (`OWNER`, `TENANT`, `FAMILY`), taken from `Candidate.relations`, which `RecipientFinder` already computes and drops today. One small column (`audience_relations`) on `notification` and `inbox_item`; no change for rules that name persons (empty set means "any link").
2. For items of money categories (`BILLS_PAYMENTS`, dues reminders) with a flat: visible only while the person has a **current link to that flat with one of the stored relations**. For all other categories keep the BR-17 rule (any current link), so a family member who stays after a sale still sees notices.
3. Items without a flat (committee alerts, test messages) keep the rule "own item".
4. No data is deleted: the item reappears if the same link returns.
5. Test (mine, to turn round when it is built): `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime` becomes "not visible for money categories, visible for notices".
Alternative with less work: hide all flat items on a change of relation. Rejected: it hides notices a family member still needs.

## 5. UNKNOWN_TYPE assessment and recommended rule
**Current behaviour (Ran).** `NotificationProcessor.processClaimed` marks a request with an unknown type FAILED `UNKNOWN_TYPE` at once and for good (nothing created; the row stays 90 days). An unknown Recipient rule kind or Value kind throws, the batch of up to 50 is rolled back and each request is retried alone, the bad one FAILED `INTERNAL_ERROR`. Other requests of the round are not harmed.
**Why it matters.** During a rolling deployment the new server creates a request of a new type (slice E types, later feature types) and any old server may claim it (`SKIP LOCKED` hands rows to whichever server asks first). The notification (for example "payment received") is lost: no inbox item, no push, no e-mail, and nobody is told. It is availability and integrity only; there is no way to read data. A client cannot cause it (types come from code), so it is not an attack path. It stays Low only if the rule below or a deployment rule exists before real types are sent.
**Recommended rule.**
1. A request whose type, Recipient rule kind or Value kind the server does not know stays **PENDING**, and the server sets `not_before = now + 5 minutes` (then 15 minutes, 1 hour, 4 hours; the step can be derived from `created_at`, no new column). It is logged once per round with id and type only. After **24 hours** from `created_at` it becomes FAILED `UNKNOWN_TYPE`.
2. The `not_before` step is mandatory: without it `societies_with_notification_work()` returns the society in every round and the worker spins ten rounds every five seconds (self-inflicted load).
3. Until that is built, the **deployment rule**: no feature that requests a new type goes to production unless all servers of the deployment run the new version first (for one server: no gap), and the Manager's checklist asks for it.
4. A FAILED request keeps its row 90 days, so an operator can set it back to PENDING after a mistaken deployment (a short runbook note, no new endpoint).
Test to write when built: an unknown type with `created_at` 1 hour ago stays PENDING with a later `not_before`, one of 25 hours is FAILED; my test `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` is then changed on purpose.

## 6. Dependencies (Ran)
- Backend: `backend/pom.xml` unchanged since `f2999bf` (merge of F-005); slice A adds no Java dependency. The existing OSV/Dependency-Check results of the earlier features stand.
- Front-end: `pnpm audit --prod` and `pnpm audit`: **No known vulnerabilities found**. New packages in this branch since `f2999bf`: `husky 9.1.7`, `lint-staged 17.7.1` (with `string-argv`, `yaml` as transitive), development tooling only (commit `1184fbf`, "pre-commit format check"); they are not part of the shipped web or mobile bundle. They run a script on commit; `lint-staged` runs `prettier --write` on staged files (no network, no lifecycle script other than husky's `prepare`).

## 7. Security tests added (`backend/src/test/java/com/hsp/notification/NotificationSecurityTesterIT.java`, 16 tests, green)
| Test | Proves |
|---|---|
| `withoutAValidLoginEveryInboxEndpointAnswers401` | 401 for no, forged, unsigned, empty token on five endpoints |
| `everyRoleGuessingAnotherItemGetsTheSame404AsForAMadeUpId` | six roles: own 200, others 404 with no oracle, other item unread |
| `anotherSocietyGetsNothingAndSameAnswer` | another society: same 404, no effect |
| `hostileParametersAreRefusedWithoutLeakingAnything` | 12 hostile parameters: no 500, no stack, no data |
| `inboxAnswersShowOnlyTheDesignedFieldsAndAreNotCacheable` | exact field sets, `no-store` |
| `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime` | R-6 current behaviour recorded (SEC-1) |
| `theApplicationRoleCannotWeakenOrBypassTheTables` | role flags, no DELETE/TRUNCATE/DDL, RLS stays on |
| `aBoundSocietyCannotWriteOrMoveRowsIntoAnotherSociety` | WITH CHECK on insert and update |
| `theFourFunctionsAreNarrowAndLockedDown` | owner, SECURITY DEFINER, search path, ACL, result and argument types |
| `theWorkFunctionGivesIdsOfSocietiesWithDueWorkOnly` | ids only, due work only |
| `theAutoRemindersFunctionGivesOnlySocietiesWithTheSwitchOn` | switch On, live rows only |
| `thePurgeFunctionCannotBeSteeredByTheCaller` | no parameter, no TEMP, own search path, PENDING kept, 89 vs 91 days |
| `releasePushTokenNeedsASocietyAGoodHashAndTouchesOnlyOtherSocieties` | society needed, hash format, other societies only |
| `aRequestOfOneSocietyNeverReachesPeopleOrFlatsOfAnother` | a foreign member, flat or flat id reaches nobody |
| `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` | UNKNOWN_TYPE behaviour recorded (SEC-2) |
| `veryLongAndUnusualValuesAreCutSafelyInEveryChannelText` | very long, emoji, combining marks, many lines |

No existing test was changed or weakened. Not done (out of slice A): e-mail headers on a real SMTP send (slice B), push payloads (slice C), settings, log and test endpoints (D), reminders and money visibility (E). Residual risk: R-6 and the rolling-deployment loss (above); the lease and `FOR UPDATE SKIP LOCKED` logic is proven by tests against one database, not by a multi-node run.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slice A review and the two rulings) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (slice A) committed and pushed; status Security slice A done; no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | none (the Manager rules on R-6 and UNKNOWN_TYPE; slices B to E are built in parallel and wait for their own stages) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), review of slice A (core and inbox).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (sections 2, 4, 5) → `04-test-report.md` (sections 5 and 9) → `03-dev-notes.md` (sections 6 to 8) → the latest note in `HANDOFF.md` (security-tester → manager, 2026-12-21).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`.
> 3. Check before starting: `05-security-report.md` exists and the status is Security slice A done. If not, stop and report BLOCKED.
> 4. Your task: review slice A against its ACs and decide (a) rule R-6a for money items before slice E (SEC-1), (b) the rule for an unknown type in a rolling deployment (SEC-2), (c) whether SEC-3 joins B-042. Write the ruling in `06-manager-review.md` (slice A part).
> 5. Focus on: SEC-1 to SEC-3 (all Low, none blocks), observations OBS-1 to OBS-5 (OBS-2 and OBS-5 are hints for slices E and C). Reuse: the tests `r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime` and `aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound` are turned round on purpose when a rule is built.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.


---
# Slices B to D (e-mail, push, settings / test message / log)
**Author:** security-tester · **Date:** 2026-12-21 · **Build/commit:** `66a6dd2` (CI run `50794729090` green, all three jobs) plus my new test files · **Round:** 1 (slices B to D)

## Verdict (slices B to D): PASS WITH RISKS
0 Critical, 0 High, 0 Medium, **3 Low** (SEC-4 STARTTLS is optional, SEC-5 a Delivery put back unsent burns a daily e-mail slot, SEC-6 the confirmation mail can be aimed at any address and shares the daily cap), 5 observations. Nothing blocks the sign-off (ADR-008). The parts the brief asked about are sound: the push token lives only in `device_registration` and is nowhere else (answers, logs, attempt rows, audit, every table, `toString`: OBS-5 is proven closed); the e-mail code and the address are stored only as keyed HMACs and the code only in memory and in the mail; every log and the log screen show masked addresses and dots for codes; the Treasurer sees money and committee categories only; residents and others get 403; ids of another society or category are 404; the new `requeueNotStarted` SQL works only for the server that holds the lease, in its own society, and never goes below zero; no path to a double send was found. Slice E is not built and is not reported.

## 0. What I did, and what I only read
Branch `feature/F-010-notification-service`, head `66a6dd2`, status "Testing done (slices B to D, round 4 re-check)", tree clean. Read (docs): `CLAUDE.md`, design 5.4, 5.6, 5.7, 5.10 to 5.12, 7, 9.2 to 9.4, 11, dev notes 9, 9.1, 10, test report 10 and 11, slice A report and manager rulings (R-12 / OBS-1, OBS-5 / B-044), last HANDOFF note. Read (code): `DeviceRegistrationService`, `DeviceStore`, `MyDeviceController`, `DeviceRegistrationRequest`, `EmailConfirmationService`, `EmailStore`, `NotificationDispatcher`, `EmailSender`, `EmailComposer`, `SafeMessageText`, `PushChannelSender`, `PushChecks`, `PushHttp`, `FcmPushSender`, `ApnsPushSender` (log lines, answers), `NotificationChannelGuard`, `PushChannelGuard`, `QuietHours`, `NotificationLogController`, `NotificationLogService`, `NotificationRepository.findLog`, `NotificationContacts.memberIdsByName`, `PreferenceService`, `SocietyNotificationSettingsService` and its DTOs, `TestNotificationService`, `DeliveryWorker` (claim, send, requeue), `NotificationStore` (`requeueNotStarted`, `claimDeliveriesOf`, `finish`), V18 (`release_push_token`, grants), `Person.setEmail` and every caller, `application*.yml`, `.env.example`, `.gitignore`, `.gitleaksignore`, the mobile `push.ts`.
**Ran** = executed by a test; **Read** = code reading only.

## 1. Checklist (slices B to D)
| # | Area | Result | Notes |
|---|---|---|---|
| 1 | Access control / IDOR | **Pass** | Log: 401 / 403 / 404 matrix (section 3a). Devices: session member only (3b). Settings: roles (3e). No endpoint takes a member or society from the request |
| 2 | Authentication | **Pass with finding** | No change to login. The e-mail code: keyed HMAC, 15 min, 5 tries, 3 per hour, constant-time compare (3c). SEC-4 (SMTP login over STARTTLS that is only optional) |
| 3 | Injection | **Pass** | Header and text (3d, Ran); log filters are whitelists, search escapes wildcards, JPQL has bound parameters (Ran, Read) |
| 4 | Input validation / mass assignment | **Pass** | DTOs only; extra fields (`memberId`, `societyId`, `sessionId`, `pushTokenHash`, `provider`, `id`) change nothing (Ran); hostile token and body shapes are 400 (Ran) |
| 5 | Sensitive data / PII / secrets | **Pass** | Token, code, address, SMTP / FCM / APNs credentials (section 2); no secret in git; `.gitleaksignore` additions are test fixtures only |
| 6 | Payments | N/A | Money types are slice E |
| 7 | File uploads | N/A | None |
| 8 | Rate limiting / abuse | **Pass with finding** | Code 3/hour, test 3/hour hold across sessions and societies (Ran). SEC-6 (aim of the code mail, shared cap), OBS-4 (no general per-user limit, B-004) |
| 9 | Headers, CORS, token storage | **Pass** | Mobile: installation id in SecureStore (Read, `secureTokenStore`); the push token is not kept on the phone (Read, `push.ts`); a tap opens only a valid UUID route (Read, `pushTarget`). No new CORS rule |
| 10 | Dependencies | **Pass** | Section 5 |
| 11 | Audit trail | **Pass** | `NOTIFICATION_SETTINGS_CHANGED` per field with from / to, `EMAIL_CONFIRMED` without the address (Read, tester tests re-run); caller re-checked after the lock (`requireStillAllowed`) |

## 2. Secrets (Ran and Read)
| Secret | Where it may be | Result |
|---|---|---|
| Push token | `device_registration.push_token` only (OBS-5, B-044 for encryption at rest) | Ran: tester `theTokenIsInDeviceRegistrationAndNowhereElse` re-run (every table except the registration, every API answer incl. log list and details, the application log); mine: hostile and forged requests store nothing and echo nothing. Read: `DeviceRegistration`, `DeviceRegistrationRequest`, `PushMessage`, `RecordedPush`, `ClaimedDelivery` have a `toString` without the token or text; the log lines of `DeviceRegistrationService`, `PushChannelSender`, `FcmPushSender`, `ApnsPushSender`, `PushHttp` carry ids, status and reason codes only. The token travels only in the JSON body of the FCM call and in the APNs request path (HTTPS) |
| E-mail code | memory and the mail only | Ran: `EmailConfirmationIT.codeNeverStoredLoggedOrAudited` re-run, `EmailCodeDispatchIT` by CI; mine: the stored hash is not an unkeyed SHA-256 of the code in any of the three forms for all 10^6 codes. Read: the Delivery body stores `••••••`; the dispatcher renders the real text after the commit on its own thread; the log service also replaces any 6-digit run for a secret type |
| E-mail address | person row; Delivery keeps `a***@domain` | Ran: log search by address finds nothing; the log detail shows the masked form only. Read: `EmailSender.send` logs the exception class, not its text; `address_hash` is an HMAC (mine: not an unkeyed SHA-256) |
| SMTP user / password | environment | Read: `application-prod.yml` / `-staging.yml` take `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` from the environment with empty defaults; `.env.example` has them commented out; nothing in code |
| FCM service-account file, APNs `.p8` key | file named by `HSP_FCM_CREDENTIALS_FILE`, `HSP_APNS_KEY_FILE` | Read: loaded from the path only; the record that holds them has a `toString` without the key; error lines name the setting, never the content; `.gitignore` now ignores `*.p8`, `firebase-service-account*.json`, `google-services.json`, `GoogleService-Info.plist`; `git ls-files` shows none of them; `git grep` for key blocks, `AIza`, `AKIA`, `ya29.` outside test fixtures: nothing |
| `.gitleaksignore` (slice C additions) | test fixtures only | Checked each entry against the commit: `FcmPushSenderTest:75` and `ApnsPushSenderTest:70` are the PEM header lines that wrap a key pair made by `KeyPairGenerator` at run time (no key text in the file); `ApnsPushSenderTest:43` is a 64-hex made-up phone token; `mobile/src/lib/push.test.ts:76,84` is a made-up `fcm-token:APA91b_0123456789`. Each entry is a commit + file + rule + line, so it cannot hide a later line or another file. Sound, justified in the file |

## 3. Detailed checks
### 3a. Notification log (N15, N16) (Ran: `theLogIsForAdminAndTreasurerOnlyAndNeverAcrossSocieties`, `logSearchTakesNoWildcardAndNoPhoneNumber`, plus tester `NotificationLogIT`, `NotificationSlicesBDTesterIT.logSearchNeverFindsAPersonByAddress` re-run)
No login, garbage token: 401. Committee member, Owner, Tenant, Family member, the person himself: 403 on the list, a log row and the search. Treasurer: 404 for a row of another category, 0 items in the list. Another society's Society Admin: 404 for the row, 0 for the same search and for a flat id of the first society. A guessed id: 404; a bad id: 400. The Admin's detail contains neither the full address nor the mobile number. Search is by name only: `%`, `_`, `\`, quotes, an SQL tail, a mobile number: no hit (wildcards are escaped in `memberIdsByName`); `type`, `category`, `status` are whitelisted, a bad date is 400.
### 3b. Phones (N11, N12) (Ran: `theRegistrationBelongsToTheSessionNotToTheBody`, `hostileTokensAndBodiesAreRefusedAndNothingIsStored`, `takingOverATokenNeedsTheTokenAndRemovesOnlyThatRegistration`, `atMostTenPhonesPerPersonAcrossSessions`, `aPhoneOfAnEndedSessionGetsNothing`; tester `twoPersonsTakeTheSamePhoneAtOnce`, `DeviceRegistrationIT` re-run)
- Owner, society, session and provider come from the session and the platform; a body that names another member, society, session, hash or provider is ignored (row checked as the table owner).
- **R-12 / OBS-1 proven:** the hash for `release_push_token` is `HmacHasher.hash("push-token|" + token)` computed in `DeviceRegistrationService.tokenHash`; it is never read from the request and is not a plain SHA-256 of the token (a client cannot compute it without the server key). The function itself needs a bound society and a 64-hex string (slice A test).
- Token shape `[A-Za-z0-9:_\-.]{16,512}`: CR/LF, space, `../`, `%0d%0a`, U+202E, quotes, `;`, 513 characters, 5 characters, a bad platform or language, `{}`, `[]`, `null`, a non-UUID installation id: 400 or 415, nothing stored.
- Another person cannot remove my registration (`DELETE` by my installation id: 204, nothing happens, own rows only) and a take-over needs the token string (the same installation id and society goes to the newest login; the token is the secret; accepted, OBS-3).
- 13 sessions of one person: 10 registrations stay, the newest is kept. A session ended in any way (`ended_at`): the phone gets nothing (`NO_DEVICE`) although the row is still there (`OPEN_SESSION` in `DeviceStore`).
- Logout, log out everywhere, deactivation: tester `DeviceRegistrationIT` re-run, green.
### 3c. E-mail confirmation (N8, N9) (Ran: `theStoredCodeHashNeedsTheServerKey`; tester `EmailConfirmationIT` re-run, `EmailCodeDispatchIT` and `EmailDeliveryIT` by CI)
Code and address are `HmacHasher` values (the key is the installation's `HSP_AUTH_HASH_KEY`, required by the strict profiles); 6 digits from `SecureRandom`; 15 minutes; 5 wrong tries kill the row (also when the right code comes after); 3 codes per hour per person with `retryAt`; asking again replaces the open codes; a changed address makes the code worthless (the `address_hash` no longer matches) and `Person.setEmail` clears the confirmation for any different address, the only callers being the person's own profile and the two invite paths (Read, grep: no admin path sets another person's address); two persons with one address confirm independently; compare is constant-time; the error for "not valid" is one code for expired, used, replaced, other address, so there is no oracle. Guess odds: 15 tries an hour against 10^6, only for an address the person already typed himself (OBS-1). The dispatcher path: the claimed Delivery carries the masked text; a worker can never pick it up (claimed in the transaction); the secret Value lives in a `Map.copyOf` in memory until the send ends; a failure ends `FAILED`, never `QUEUED`, so the masked text is never sent; the log lines name the type and class only.
### 3d. Header and text injection (Ran: `EmailHeaderSecurityTest`, 3 tests; tester `EmailComposerTest`, `EmailSenderTest` re-run)
11 hostile society names and subjects (CRLF, LF, CR, U+2028, U+0085, VT/FF, an encoded word that decodes to `Bcc:`, `%0d%0a`, a 400-character line, bidi override and NUL, markup) are serialised the way the SMTP client writes them; the header block holds only `from`, `to`, `subject`, `message-id`, `mime-version`, `content-type`, never `bcc`, `cc`, `reply-to`; exactly one recipient. The HTML part shows markup, quotes and `&amp;` as escaped text, no `<img>`, `<script>`, `<link>`, `<iframe>`, no remote resource; the only anchor is the server's own settings link. The recipient address must match a strict pattern (no whitespace, control, quote, comma, semicolon, angle brackets) before the mail library sees it (tester unit test, 7 hostile forms). Push: title and body come from the stored, already cleaned and cut text; the payload is title, body and the item id only (Read, `FcmPushSender`, `ApnsPushSender`); a tap opens only a UUID route (Read).
### 3e. Preferences, society settings, test message (Ran: `switchesAndSettingsIgnoreExtraFieldsAndRolesAreChecked`, `theTestMessageLimitHoldsAcrossSessionsAndTheBodyCannotNameAnotherPerson`; tester `PreferencesIT`, `SocietyNotificationSettingsIT`, `TestNotificationIT` re-run, `NotificationSettingsPermissionMatrixIT` by CI)
A body with another person's `memberId` and a foreign `societyId` writes only the caller's own row; the mandatory Category, an unknown Category, the committee Category for an Owner and the inbox Channel are refused with nothing saved. Society settings: Committee member, Owner, Tenant, Family member: 403 on read and write; no login: 401; the Treasurer may; a `societyId` or `id` in the body writes nothing for that society; 99 days is 400; a stale version is 409. Test message: the body cannot name another person (nothing created or mailed for him); the 4th in an hour is 429 with `retryAt` even when each call uses a new session (the count is by person and type); another person and another society are not affected.
### 3f. Strict-profile guards (Read; tester `NotificationChannelGuardTest`, `PushChannelGuardTest` re-run, `NotificationChannelsStartIT` by CI)
A strict start (staging, production, no profile) refuses `mode=recording`, `quiet-hours-enabled=false` and a mail host in the catcher list; the message does not repeat the host. The recording / scripted senders exist only in test code, so no setting can switch them on in a deployed jar. See OBS-2 for the host list.
### 3g. `requeueNotStarted`, the soft-deleted attempt row and the worker (Ran: `DeliveryRequeueSecurityTesterIT.requeueChangesADeliveryOnlyForTheServerThatHoldsTheLeaseInItsOwnSociety`; tester `DeliveryWorkerRequeueIT`, `DeliveryWorkerRound4TesterIT` re-run, `DeliveryWorkerWaitIT` and `DeliveryWorkerTwoServersIT` by CI)
As `hsp_app`: a server bound to another society changes nothing (RLS); a server with a different lease value changes nothing; the right server gets the Delivery back (`claimed_until` null, count 0) and the open attempt is only soft-deleted (the row stays, hidden by `@SQLRestriction`; the role has no DELETE, slice A test); a second call returns false and the count never goes below 0; a Delivery that was SENT is never put back and its finished attempt is not hidden. The attempt update runs only after the Delivery update matched in the same transaction, so a lost lease leaves both untouched. Read: `SendTask` starts a call once (a compare-and-set on `WAITING`), a withdrawn task can never start, so a requeued Delivery has had no provider call; started calls are never requeued (timeout and stop paths mark `INTERRUPTED` or leave the lease for the interruption rule); a worker works inside `SocietyContext.runAs(society)`. No path to a double send and none to another society was found. The stop handler may call `requeue` twice for one Delivery; the second does nothing because the lease is gone. Side effect found: SEC-5.

## 4. Findings (slices B to D)
| ID | Severity | Title | Proof | Recommended fix |
|---|---|---|---|---|
| SEC-4 | **Low** | SMTP over STARTTLS is optional, so a man in the middle can strip it and read the SMTP login and every mail | `application-prod.yml` and `-staging.yml` set only `mail.smtp.starttls.enable` (default `true`); there is no `mail.smtp.starttls.required` and no `mail.smtp.ssl.checkserveridentity`. With `enable` alone Jakarta Mail continues in plain text when the server does not offer STARTTLS, and then sends `AUTH` and the mail unencrypted; the server certificate name is not checked | In both strict profiles set `mail.smtp.starttls.required: true` and `mail.smtp.ssl.checkserveridentity: true` (env switches only for a deliberate local override), and add the two lines to the README mail table. Two lines of configuration; before the first real mail host |
| SEC-5 | **Low** | A Delivery put back unsent takes a second daily e-mail slot; a slow mail server can use up the day's limit without sending | `EmailSender.skipBeforeSend` takes the slot (`email_daily_count`) at claim time, before the call is handed to a send thread; `DeliveryWorker` then puts a call that never started back in the queue (BUG-2) and the next round takes a slot again. Repro `aDeliveryPutBackUnsentDoesNotCountTwiceAgainstTheDailyLimit` (`@Disabled`, enabled once to confirm): 4 calls, **6** slots. With SMTP answering in about 10 s, one batch of 50 puts about 26 back, so about 2,000 slots go in a few rounds and later mails, also confirmation codes, are skipped `DAILY_EMAIL_LIMIT`. Only e-mails are lost for the day; no confidentiality effect | Take the slot where the call starts (inside `send`, after the task has started), or give the slot back in `requeueNotStarted` (`email_daily_count.sent - 1` for today's row). Then enable the repro test. Before e-mail is switched on in production (not before: with the catcher or no host nothing is counted) |
| SEC-6 | **Low** | The confirmation mail can be aimed at any address, and these mails share the installation-wide daily cap | `PUT /me` accepts any address and `POST /me/email-confirmation` mails the code there (`EmailSender.prepare` allows an unconfirmed address for this one type): 3 mails an hour per person with fixed text and the society name. Many accounts (every invited resident can log in) can send 3 an hour each; the daily cap (default 2,000) is for the whole installation, so the same accounts can use it up and block bill and reminder mails for all societies for the rest of the day. The stuffing of one address is limited (3 an hour per person, text is fixed, no free text) | Not before the first real mail host: a second limit by target address (for example 3 an hour per address hash, installation-wide, using the existing `address_hash`) and a separate, smaller daily cap for `ACCOUNT` mails so they cannot use up the cap of the bills. Part of B-004 (general rate limit); to be planned there |

### Observations (no action needed for the sign-off)
- **OBS-1 (guessing odds).** Right code needs 1 in 10^6 per try; 5 tries per code and 3 codes an hour give 15 tries an hour, about 0.04 % a day, for a person who typed an address he does not own. Impact: his notifications go to a stranger's address (they were his notifications). Accepted by design (D-17). A second factor is not needed; if the Manager wants it, SEC-6's per-address limit also cuts it.
- **OBS-2 (catcher host list).** `NotificationChannelGuard` refuses `localhost`, `127.0.0.1`, `::1`, `[::1]`, `mailpit` only. `localhost.`, `127.0.0.2`, `0.0.0.0`, `host.docker.internal`, `mailhog` pass. A production setting error, not an attack; suggest an `InetAddress` check (loopback / any-local / link-local) as defence in depth.
- **OBS-3 (token takeover).** A person who knows another person's token string can register it and take the phone over in the same society or release it from another society (R-12). The token is a high-entropy secret known to the phone, FCM and APNs only, so this needs the secret first. B-044 (encryption at rest) lowers the chance that a database reader learns the tokens.
- **OBS-4 (dispatcher and test message threads).** The dispatcher has 2 threads and an unbounded queue; a confirmation mail can take about 25 s of sleep and 10 s timeouts per attempt when the mail server is down, so many requests in that time queue up (they are 3 an hour per person). The test message sends in the request thread, up to about 12 s plus the provider wait. Both are bounded by the per-person limits; no data effect. A bounded queue would be tidy.
- **OBS-5 (lock screen).** A push shows its title and body (a bill amount for a later money type) on a locked phone. Designed (AC-7.8); the phone setting "hide content on lock screen" is the person's. For slice E: keep money figures out of push bodies if the Manager wants no figure on a lock screen (the Treasurer-visible text is unchanged).

## 5. Dependencies (Ran)
- Backend: new in `pom.xml` since slice A: `org.eclipse.angus:angus-mail` (version from the Spring Boot BOM: **2.0.5**; it was already on the runtime classpath through the mail starter, now compile scope). Direct OSV query (public API, package and version only): `angus-mail 2.0.5`, `jakarta.mail-api 2.1.5`, `nimbus-jose-jwt 10.9.1` (already used by the resource server, now also signs the FCM and APNs tokens): **no known vulnerability**. The CI job "osv-scanner on the Maven dependency list (SBOM)" is part of the green run `50794729090` (it fails on any known vulnerability).
- Front-end: `pnpm audit --prod`: **No known vulnerabilities found**. New in the lock file since slice A: `expo-notifications 58.1.12` (OSV: none) with `expo-application 58.1.2`, `badgin 1.2.3`, `abort-controller 3.0.0`, `event-target-shim 5.0.1` (none from audit). The web app has no new package.
- Not run: Maven OWASP Dependency-Check (not configured in the project; OSV on the SBOM is the project's tool).

## 6. Security tests added (15 tests, 14 active + 1 disabled repro, all green; no existing test changed)
| File | Test | Proves |
|---|---|---|
| `NotificationSlicesBDSecurityTesterIT` (10) | `theLogIsForAdminAndTreasurerOnlyAndNeverAcrossSocieties` | 401 / 403 / 404 matrix of the log, other society, guessed and bad ids, no address or phone in the detail |
| | `logSearchTakesNoWildcardAndNoPhoneNumber` | name-only search, wildcards and SQL text find nothing, filters are whitelists |
| | `theRegistrationBelongsToTheSessionNotToTheBody` | forged body fields ignored; keyed token hash |
| | `hostileTokensAndBodiesAreRefusedAndNothingIsStored` | CRLF, `../`, bidi, quotes, length, bad shapes: 400 / 415, nothing stored |
| | `takingOverATokenNeedsTheTokenAndRemovesOnlyThatRegistration` | no removal of another person's phone by id |
| | `atMostTenPhonesPerPersonAcrossSessions` | the limit of 10 across sessions |
| | `aPhoneOfAnEndedSessionGetsNothing` | an ended session gets no push |
| | `switchesAndSettingsIgnoreExtraFieldsAndRolesAreChecked` | own switches only; roles for society settings; mass assignment; ranges; version |
| | `theTestMessageLimitHoldsAcrossSessionsAndTheBodyCannotNameAnotherPerson` | 3 an hour across sessions; own address only; other person and society unaffected |
| | `theStoredCodeHashNeedsTheServerKey` | no unkeyed SHA-256 of any of the 10^6 codes matches; address hash keyed |
| `DeliveryRequeueSecurityTesterIT` (2) | `requeueChangesADeliveryOnlyForTheServerThatHoldsTheLeaseInItsOwnSociety` | RLS, lease, never below zero, soft delete only, finished work untouched |
| | `aDeliveryPutBackUnsentDoesNotCountTwiceAgainstTheDailyLimit` (`@Disabled`) | repro of SEC-5 |
| `email/EmailHeaderSecurityTest` (3) | `hostileSocietyNameAndSubjectNeverCreateAHeader`, `thereIsExactlyOneRecipientAndNoCopy`, `markupInAnyValueStaysTextInTheHtmlPart` | what really goes on the wire |

Affected classes re-run green (no failure): `NotificationSlicesBDTesterIT`, `DeviceRegistrationIT`, `EmailConfirmationIT`, `NotificationLogIT`, `TestNotificationIT`, `SocietyNotificationSettingsIT`, `PreferencesIT`, `DeliveryWorkerRequeueIT`, `DeliveryWorkerRound4TesterIT`, `NotificationIsolationIT`, `RlsInventoryIT`, `EmailSenderTest`, `EmailComposerTest`, `NotificationChannelGuardTest`, `PushChannelGuardTest`. The full suite is left to CI (lighter testing).
Residual risk: the SMTP and push provider behaviour was proven against local fakes (a fake SMTP server, fake HTTP servers for FCM and APNs), not against the real services; real-device checks (DC-10) and the iOS / Android token formats are outside this review.


## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `manager` (slices B to D review) |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` |
| **Ready to start?** | ✅ Yes: `05-security-report.md` (slices B to D) committed and pushed; status Security done (slices B to D); no Critical or High finding |
| **Command** | `/next-step F-010` |
| **Waiting on you** | nothing (optional: read the hi/mr e-mail confirmation drafts) |

**Copy-paste prompt:**
> Use the **manager** agent for **F-010 Notification service** (`docs/features/F-010-notification-service/`), review of slices B to D (e-mail, push, settings / test message / log).
> 1. Read first: `CLAUDE.md` → `05-security-report.md` (section "Slices B to D": verdict, findings SEC-4 to SEC-6, observations) → `04-test-report.md` (sections 10 and 11) → `03-dev-notes.md` (sections 9, 9.1, 10) → `06-manager-review.md` (slice A rulings) → the latest note in `HANDOFF.md` (security-tester → manager).
> 2. Work on branch `feature/F-010-notification-service`. Never commit to `housing_society_1`, never force-push, never `--no-verify`.
> 3. Check before starting: status is "Security done (slices B to D)", the working tree is clean, CI of the head is green. Otherwise stop and report BLOCKED.
> 4. Task: review slices B to D against their ACs and decide: (a) SEC-4 (two SMTP settings) before the first real mail host, (b) SEC-5 (daily e-mail slot counted for a Delivery put back unsent; disabled repro test `DeliveryRequeueSecurityTesterIT`) fix before e-mail goes live, (c) SEC-6 (confirmation mail aim and shared daily cap) with B-004 or sooner, (d) whether OBS-2 (catcher host list) and OBS-4 (bounded dispatcher queue) go to the backlog. Write the ruling in `06-manager-review.md` (slices B to D part).
> 5. Focus on: none of SEC-4 to SEC-6 blocks (all Low); OBS-5 of slice A (push token) is proven closed by test; B-044 (token at rest) stays in the backlog. Slice E is not built: do not review its ACs.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
