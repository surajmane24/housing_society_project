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
