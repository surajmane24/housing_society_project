# F-025 Login codes by e-mail: Technical design
**Author:** architect · **Date:** 2026-12-27 · **Based on:** 01-requirements.md v1 (16 stories, 132 ACs)

**ADRs changed by this design (written before the task list):** ADR-006 (amendment 2026-12-27: what the second step proves, the mailbox as the key, 10 minutes, a code bound to the address, the known device, what ends sessions), ADR-016 (amendment 2026-12-27: login codes are sent by the e-mail channel code without a Notification; mail classes; an address that exists only in memory; account types for people who are not Active), ADR-012 (amendment 2026-12-27: new tables and narrow functions), ADR-007 (amendment 2026-12-27: lists of direct SQL and narrow callers). No new ADR: no stack change.

**Nothing in this document was run or measured.** Every figure for a limit, a time or an estimate is a design value. The developer and the tester prove them.

**Defaults.** The product owner decided four points on 2026-12-26 (requirements, top). Q1 to Q17 and Q19 are "Default applied, product owner to review". This design adds the defaults N-1 to N-11 (section 11.2) with the same status. **None is approved.**

**Clarification of 2026-12-27, after slices 0 and A** (questions of the developer, `03-dev-notes.md` sections 6 and 7): who takes the mail places of a login code and in which transaction (5.3, 5.4, 7.3), the log line for a society that has used its share (5.3), and the answer when a mailbox has had its confirmation codes (5.3, N-11). Changed: sections 1, 2, 5.3, 5.4, 7.2, 7.3, 9 (T-B3, T-B9, T-F4), 10.2, 11.2, 12. No decision D-1 to D-10 changes. Nothing of it was run.

## 0. Decisions in one view
| # | Decision | Why |
|---|---|---|
| D-1 | **Login codes do not go through the notification service.** They are sent by a new class in the e-mail channel code (`EmailLoginCodeSender`, package `com.hsp.notification.email`) that implements the port `LoginCodeSender` of `auth`. It uses the same mail building blocks as `EmailSender` (one mail path), but writes **no** request, Notification, Delivery, attempt or Inbox item | The notification service sends only to Active people of a bound society, stores a Delivery per mail (that would be the line in S-39 that AC-14.3 forbids), obeys switches and quiet hours (AC-3.9), and its work would have to run before the answer or be rebuilt beside it. An invited person could not get a code at all |
| D-2 | **The request for a code does nothing that depends on the number.** It checks the limits (counts of hashes), stores a row that cannot be used yet, and answers. Two background stages follow: **resolve** (who is it, has he an address, mail limits, "arm" the row with the hash of the address) and **send** | AC-4.3 literally: no look-up of the person, the address or a mail limit before the answer. A row that was never armed cannot log anybody in, so a stop of the server or a full queue is safe (AC-3.11, AC-3.6) |
| D-3 | **A code is bound to the address it was mailed to** (`login_code.mail_hash`), and every change of an address also cancels the open codes of the number. Login and address change take the same lock for a number (`otp-mobile:<hash>`), always **before** the society lock | AC-3.4, AC-8.6, AC-9.4; no session can slip through between "address changed" and "sessions ended" (section 7.3) |
| D-4 | **Three mail classes** `LOGIN`, `ACCOUNT`, `OTHER` in one new counter table, with a share per society for `LOGIN` and `OTHER`, and a limit per target address (keyed hash) for login codes and for proof codes | US-2 (B-045) |
| D-5 | **The database refuses a new person without an address.** People from before get the mark `email_exempt` by the migration. No production code can set the mark | AC-6.8, requirements 13 point 11. Test data without an address is made by SQL of the table owner, as the old rows are |
| D-6 | **One "prove this address" service** (`AddressProofs`, the generalised `EmailConfirmationService`) for the old confirm function and both steps of S-62. The code mails of a change and the messages "address changed" go **through** the notification service (listed in S-39, AC-14.3), with two small additions: an address that exists only in memory (the old or the new mailbox), and account types that also reach people who are not Active | Requirements 13 point 6: a person has one address, and the mail to the old one must not be read from the person row at sending time |
| D-7 | **New module `com.hsp.account`** for the change of a login address (own change, admin change, operator change). `people` keeps the one writer of `person.email` and the sharing rules; `auth` keeps codes, sessions and the lock; `notification` keeps proofs and mails | `people` must not depend on `notification` (the other direction exists). Nothing depends on `account` except `setup` |
| D-8 | **One generic counter of actions per person** (`com.hsp.common.limit.ActionTries`, table `action_attempt`) for B-014, B-017 and the own-change limit | Third use of the pattern of `UploadTries` and `ExportTries`; no third copy |
| D-9 | **The known device** is a random mark, stored on the server only as a keyed hash with the hash of the number. Web: an HttpOnly cookie on `/api/v1/auth`. Phone: secure store. It gives 3 more code requests a day per number, nothing else | AC-12.3. Cost: 1.75 developer days (section 9, tasks T-E2a and T-E2b). It is the cut option |
| D-10 | **No sender for a mail catcher exists any more.** One sender, one setting value (`hsp.auth.code-delivery=email`). Locally and in CI its mail host is Mailpit; a strict start refuses a local host. Tests read the code **at the person's registered address** | AC-3.7 without a production back door: no fixed code, no "show me the code", no address built from a number |

## 1. Reuse plan
Searched: `docs/FEATURE_REGISTRY.md` and the code of `auth`, `people`, `notification`, `setup`, `flat`, `common`, `web/e2e`, `.github/workflows`.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Code rows, limits per number and network address, wrong-code limit | `LoginCodeService`, `LoginCodeStore`, `WrongCodeWatch`, `HspAuthProperties` | Extend | Same rules; the request path loses `findByMobile`; new columns; new limits per number and network address |
| Sending after the answer | `LoginCodeDispatcher` (queue 200, silent discard) | Extend to two stages, with counted drops | AC-3.6, D-2 |
| The port for senders | `LoginCodeSender.send(MobileNumber, code)`, `deliversToRealPhones()` | Change the signature to `send(LoginCodeMail)`; remove `deliversToRealPhones()`. It keeps **one** method: the mail places are taken through a second port, `LoginCodePlaces` (5.4) | The number is not needed; F-026 adds a second implementation. A sender is replaced by a stand-in in tests and exists only with certain settings; the limits must not depend on which sender is there |
| Local sender | `MailCatcherLoginCodeSender` | **Delete** | D-10 |
| Build and send a mail, map errors, mask an address | `EmailSender`, `EmailComposer`, `EmailErrors` | Extract the SMTP call of `EmailSender.send` into `SmtpMail` (same package); `EmailSender` and `EmailLoginCodeSender` both use it | One mail path |
| Texts in three languages, approved languages | `TemplateCatalogue.text(key, language)`, `notifications*.properties` | Reuse; new keys `logincode.*`, `mailcheck.*` and the new types | AC-3.8, AC-15.1 |
| Daily cap | `EmailStore.takeDailySlot`, table `email_daily_count` | Replace by `MailBudget` and table `mail_daily_count`; the old table is no longer written (not dropped: its purge function names it) | US-2 |
| Prove a mailbox with a code | `EmailConfirmationService`, `EmailConfirmation`, table `email_confirmation` | Extend to `AddressProofs` with a purpose; the old N8/N9 endpoints call it | D-6 |
| A secret that is never stored, sending after commit | `Value.secret`, `NotificationService.requestNow`, `NotificationDispatcher` | Reuse; add the in-memory address | D-6 |
| Inbox items, committee alerts | `NotificationService.request`, Categories `ACCOUNT`, `COMMITTEE_ALERTS` | Reuse; new types contributed by `account` | ADR-016 point 3 |
| Cross-society read at login | `AccessDirectory.findByMobile`, function `hsp_rls.access_by_mobile` | Replace by `findForLogin` and `hsp_rls.login_by_mobile` (also name, language, address, society name) | The resolve stage and the login check need the address |
| Ending sessions | `SessionService.endAllSessions`, `AccessEnded`, `SessionsEnded` | Reuse; add `endOtherSessions(personId, keepSessionId, reason)` | AC-8.6 |
| Admin functions on people | `PeopleCommandService` (lock, reload, check, change, audit), `ResidentAccessService.inviteResident(…, email)`, `inviteResidentUnchecked` | Extend: the address is required; the overload without an address is removed | US-6 |
| Import | `FlatImportValidator` (own `EMAIL` pattern), `FlatSheets`, `FlatImportPlan.Link.email` | Extend; the pattern is replaced by the shared rule | AC-6.4 |
| Operator commands | `SetupCommand`, `FirstSetupService`, `OperatorAuthentication` | Extend with `change-email`, `renew-invite`, `mail-check` | US-10 |
| Start-up checks | `StartupSettingsGuard`, `LoginCodeSenderGuard`, `NotificationChannelGuard`, `ChannelSetup` | Extend `StartupSettingsGuard` (settings) and `NotificationChannelGuard` (host); `LoginCodeSenderGuard` is deleted | US-13 |
| Keyed hashes | `HmacHasher` | Reuse; one domain prefix per use (section 7.4) | |
| Number value, masking | `MobileNumber`, `IndianPhone` | Model for the new `EmailAddress` | |
| Limits per person across servers | `UploadTries` / `upload_attempt`, `ExportTries` / `export_attempt` | New generic `ActionTries`; the two old ones stay (moving them is not F-025 scope) | D-8 |
| Text rules | `SafeText`, `TextRules`, shared fixture files | Reuse; new fixture `test-fixtures/email-addresses.json` | AC-6.7 |
| Forms, lists | `FormBuilder`, `ListPage` / `ListScreen`, `FilterBar`, `useListState`, `emailCodeSchema`, `EmailConfirmSection` | Reuse | |
| Test help | `AuthApi`, `TestLogin`, `RecordingLoginCodeSender`, `RecordingSender`, `MutableClock`, `web/e2e/support.ts` (`mailsTo`, `newLoginCode`) | Extend (section 10.2) | AC-3.7 |

**New, because nothing fits:** `EmailAddress` (no address value class exists; three different patterns do), `MailBudget` (classes, shares, target limits), `ActionTries`, `KnownDevices`, the module `account`, screen S-62.

## 2. Generic opportunities
| Building block | Where | Used now by | Later |
|---|---|---|---|
| `EmailAddress` (parse, normalise, mask, hash key) and `@ValidEmail` | `com.hsp.common.contact`; `packages/shared/validation/email.ts` (`emailAddressSchema`, `normaliseEmail`, `maskEmail`); fixture `packages/shared/test-fixtures/email-addresses.json` read by Java and TS tests | Invite, flat forms, family, import, profile change, admin change, `setup`, society profile e-mail (F-003), `EmailSender`, start-up guard (From address) | Every later address field |
| `MailBudget` (`take(MailClass, societyId)`, `takeForAddress(purpose, addressHash)`, `takeForLoginCode(addressHash, societyId)`) | `com.hsp.notification.email`, used by `EmailSender`, `EmailConfirmationService` (later `AddressProofs`) and `MailLoginCodePlaces` (the implementation of the port `LoginCodePlaces` of `auth`) | All mails | F-026 adds an SMS budget in the same shape |
| `ActionTries` (`count`, `add`, `waitFor`) | `com.hsp.common.limit` | Admin people actions, family tries, own address changes | B-004 limits; `UploadTries` and `ExportTries` can move to it later (backlog note for the Manager, not in F-025) |
| `AddressProofs` | `com.hsp.notification.api` | Confirm (S-37), change step 1 and 2 | A later "prove this phone number" with SMS (F-026) follows the same shape |
| `SmtpMail` (one MIME mail to one address, error kind back) | `com.hsp.notification.email` | `EmailSender`, `EmailLoginCodeSender`, `mail-check` | |
| `NoEmailNotice`, `EmailAddressField` | web `components/form`, mobile `components/form` | Six forms | |

## 3. API contract
Base `/api/v1`. Errors are RFC 7807 with `code`. New permission: **`PEOPLE_LOGIN_EMAIL`** (Society Admin only): see the full address of a person and change it.

### 3.1 Changed endpoints
| Method | Path | Roles | Request | Response | Errors |
|---|---|---|---|---|---|
| POST | `/auth/otp` | public | `{mobile, deviceMark?}` (`deviceMark`: phone only, 43 characters base64url; web sends the cookie `hsp_device`) | 202 `OtpResponse` **unchanged**: `{codeRequestId, maskedMobile, expiresInSeconds (600), resendAfterSeconds}`. No address, no part of one, no hint of the kind | 400 invalid number; 429 `RATE_LIMITED` / `TOO_MANY_WRONG_CODES` with `retryAfterSeconds`, the same for every number |
| POST | `/auth/login` | public | unchanged `{codeRequestId, mobile, code, client}` | 200 `TokenResponse` + `deviceMark` (phone only; web gets `Set-Cookie: hsp_device`, HttpOnly, Secure, SameSite=Strict, Path=/api/v1/auth, 90 days) | unchanged: 400 `OTP_INCORRECT` (`triesLeft`), 400 `OTP_NOT_VALID`, 429 `TOO_MANY_WRONG_CODES`. A code whose address changed: `OTP_NOT_VALID` |
| GET | `/me` | `PROFILE_OWN` | — | `MeDto` unchanged (`email`, `emailConfirmed`) | |
| PUT | `/me` | `PROFILE_OWN` | `{name, language, version}`. **`email` is no longer a field**; one in the body is ignored like any unknown field | `MeDto` | The address never changes here (AC-8.1, AC-8.11) |
| POST | `/people` | `PEOPLE_INVITE` | `InviteRequest` + **`email` (required)** | 201 `PersonDetails` | 400 field `email` (`validation.required`, `validation.email`); 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED` (field `email`); 429 `RATE_LIMITED` (`limit=ADMIN_ACTIONS`) |
| GET | `/people` | `PEOPLE_VIEW` | + filter `emailState=MISSING\|NOT_CONFIRMED\|CONFIRMED` | `PersonListItem` + `emailState` | 400 unknown value |
| GET | `/people/{id}` | `PEOPLE_VIEW` | — | `PersonDetails` + `emailState`; + `email` (full) **only** for a caller with `PEOPLE_LOGIN_EMAIL`, else `null` | 404 other society |
| PUT | `/people/{id}` (roles) | `PEOPLE_EDIT` | unchanged | unchanged | new: 409 `EMAIL_COMMITTEE_SHARED` when a committee role is given to a person whose address is shared (AC-11.3) |
| PUT | `/people/{id}/mobile`, POST `/people/{id}/invite/renew` | as today | unchanged | unchanged | new: 429 `RATE_LIMITED` (`limit=ADMIN_ACTIONS`) |
| POST | `/people/{id}/reactivate` | `PEOPLE_DEACTIVATE` | unchanged | unchanged | new: 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED` (N-8) |
| POST | flat endpoints that take a `PersonChoice` (owner, tenancy, co-tenant, family by admin, transfer, confirm links) | as today | `PersonChoice` + `email`: **required with `name` and `mobile`** (a new person); **must be absent with `memberId`** | unchanged | 400 field `person.email`; 400 `validation.personChoice` when an address comes with `memberId`; 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED`; 429 `RATE_LIMITED` (`limit=ADMIN_ACTIONS`) when a new person is invited |
| POST | `/my-flats/{flatId}/family` | `HOUSEHOLD_FAMILY` | `MyFamilyRequest` + **`email` (required)** | unchanged | 400 field `email`; 409 as today (D-1 of F-003 stays); 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED`; **429 `RATE_LIMITED` (`limit=FAMILY_ADD`, `retryAfterSeconds`)**, checked before the number is looked at |
| POST | `/flat-imports/preview`, `/flat-imports` | as today | file | `ImportPreview` + `ImportCounts.existingPeopleAddressUnchanged` | row errors `email.required`, `email` (format), `email.shareLimit`, `email.committeeShared` |

### 3.2 New endpoints
| Method | Path | Roles | Request | Response | Errors |
|---|---|---|---|---|---|
| GET | `/me/login-email/change` | `PROFILE_OWN` | — | `EmailChangeState {step: NONE\|PROVE_CURRENT\|ENTER_NEW\|PROVE_NEW, hasAddress, currentCodeValidUntil?, proofValidUntil?, newCodeValidUntil?}` for **this session** | |
| POST | `/me/login-email/change` | `PROFILE_OWN` | — | With an address: a code goes to the **current** address; `{step: PROVE_CURRENT, currentCodeValidUntil}`. Without an address: `{step: ENTER_NEW}`, no mail | 429 `RATE_LIMITED` (`limit=EMAIL_CHANGE`: 3 starts in 24 hours; or the mail limits of AC-2.5), with `retryAfterSeconds` |
| POST | `/me/login-email/change/current-code` | `PROFILE_OWN` | `{code}` | `{step: ENTER_NEW, proofValidUntil}` (15 minutes, this session only) | 400 `EMAIL_CODE_WRONG` (`triesLeft`), 400 `EMAIL_CODE_NOT_VALID` |
| POST | `/me/login-email/change/new-address` | `PROFILE_OWN` | `{email}` | A code goes to the **new** address; `{step: PROVE_NEW, newCodeValidUntil}` | 400 field `email`; 409 `EMAIL_UNCHANGED` (no mail); 409 `EMAIL_CHANGE_NOT_PROVED` (step 1 missing or older than 15 minutes; not for a person without an address); 429 `RATE_LIMITED`. **The sharing rules are not checked here** (AC-8.10) |
| POST | `/me/login-email/change/new-code` | `PROFILE_OWN` | `{email, code}` (the address again: the server keeps only its hash) | 200 `MeDto` (new address, confirmed) | 400 `EMAIL_CODE_WRONG`, `EMAIL_CODE_NOT_VALID`; 409 `EMAIL_CHANGE_NOT_PROVED`; 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED` (only now, after the proof); 409 `CONCURRENT_MODIFICATION` ("this was changed, please reload") |
| DELETE | `/me/login-email/change` | `PROFILE_OWN` | — | 204; the open codes of this change stop working | |
| PUT | `/people/{id}/login-email` | `PEOPLE_LOGIN_EMAIL` | `{email, version, confirmed: true}` | 200 `PersonDetails` | 400 field `email` (empty, invalid); 400 `validation.required` on `confirmed`; 403; 404 other society; 409 `OWN_ACCESS` (own address: use "My profile"); 409 `EMAIL_UNCHANGED`; 409 `EMAIL_SHARE_LIMIT`, `EMAIL_COMMITTEE_SHARED` (field `email`); 409 `CONCURRENT_MODIFICATION`; 429 `RATE_LIMITED` (`limit=ADMIN_ACTIONS`) |
| GET | `/people/email-summary` | `PEOPLE_LOGIN_EMAIL` | — | `{cannotLogIn: n}` = invited (not expired) or active people without an address | |

The old endpoints `POST /me/email-confirmation` and `/verify` (N8, N9) stay, unchanged in contract (AC-5.5).

**No endpoint** exists for `setup`, `change-email`, `renew-invite`, `mail-check` (AC-10.6). No endpoint returns a code. No endpoint returns the address of another person except `GET /people/{id}` for `PEOPLE_LOGIN_EMAIL`.

New error codes: `EMAIL_UNCHANGED` (409), `EMAIL_SHARE_LIMIT` (409), `EMAIL_COMMITTEE_SHARED` (409), `EMAIL_CHANGE_NOT_PROVED` (409). Limits reuse `RATE_LIMITED` (429) with the properties `limit` and `retryAfterSeconds`. The texts of `EMAIL_SHARE_LIMIT` and `EMAIL_COMMITTEE_SHARED` name no person and no address, and are the same whether the other people are visible to the caller or not (AC-4.7).

## 4. Data model
Five migrations, one per slice, so that each slice can be pushed alone. Never edit an applied migration.

| Table | Column | Type | Constraints | Notes |
|---|---|---|---|---|
| **`mail_daily_count`** (new, class T: technical, no society data) | `day` | date | PK part | Asia/Kolkata day, as today |
| | `mail_class` | varchar(8) | PK part; CHECK in (`LOGIN`,`ACCOUNT`,`OTHER`) | |
| | `scope_id` | uuid | PK part | the society, or the zero UUID for the whole installation |
| | `sent` | integer | NOT NULL, >= 0 | |
| **`mail_address_attempt`** (new, class T) | `id` | uuid | PK | |
| | `address_hash` | char(64) | NOT NULL, hex CHECK | HMAC of `email:<normalised address>`; never the address |
| | `purpose` | varchar(8) | CHECK in (`LOGIN`,`PROOF`) | |
| | `created_at` | timestamptz | NOT NULL | index `(address_hash, purpose, created_at DESC)`, index `(created_at)` |
| **`login_code`** (changed) | `mail_hash` | char(64) | NULL | set when the row is armed: the address the code was mailed to |
| | `reserve` | boolean | NOT NULL DEFAULT false | the request used the reserve of a known device (V33) |
| | index | | `(mobile_hash, address_hash, created_at)` | limit per number and network address (V33) |
| **`person`** (changed) | `email_exempt` | boolean | NOT NULL DEFAULT false | true only for people from before F-025 without an address |
| | | | `ck_person_email_required`: `email_exempt OR (email IS NOT NULL AND btrim(email) <> '')` | a new person without an address is refused by the database |
| | | | `ck_person_email_exempt`: `NOT email_exempt OR email IS NULL` | the mark ends with the first address |
| | index | | `ix_person_email_norm` on `(lower(btrim(email)))` WHERE `deleted_at IS NULL AND email IS NOT NULL` | sharing rules, filter |
| **`email_confirmation`** (changed; the proof table) | `purpose` | varchar(16) | NOT NULL DEFAULT `'CONFIRM'`, CHECK in (`CONFIRM`,`CHANGE_CURRENT`,`CHANGE_NEW`) | |
| | `session_id` | uuid | NULL | the session that asked (change proofs) |
| | `proved_at` | timestamptz | NULL | `CHANGE_CURRENT`: when step 1 succeeded; usable 15 minutes |
| | `base_hash` | char(64) | NULL | hash of the address the person had when the change started (zero hash = none); the final step compares it (AC-8.12) |
| **`action_attempt`** (new, society table, RLS) | `id`, `society_id`, `member_id` | uuid | FK `(member_id, society_id)`; `society_isolation` policy; GRANT SELECT, INSERT only | |
| | `action` | varchar(24) | CHECK in (`PEOPLE_ADMIN`,`PEOPLE_ADMIN_NOTED`,`FAMILY_ADDED`,`FAMILY_REFUSED`,`FAMILY_NOTED`,`EMAIL_CHANGE`,`EMAIL_CHANGE_NOTED`) | data, not an enum in many places |
| | `attempted_at` | timestamptz | NOT NULL | index `(society_id, member_id, action, attempted_at DESC)`, `(attempted_at)` |
| **`known_device`** (new, class T like `login_session`) | `id` | uuid | PK | |
| | `mark_hash` | char(64) | UNIQUE | HMAC of `device:<mark>`; the mark itself is on the device only |
| | `mobile_hash` | char(64) | NOT NULL | the number that logged in; compared with the request without a person look-up |
| | `person_id` | uuid | NOT NULL REFERENCES person | to forget the devices of a person |
| | `client` | varchar(10) | `WEB` / `MOBILE` | |
| | `created_at`, `last_login_at` | timestamptz | NOT NULL | 90 days after `last_login_at` the row is deleted |

Functions in schema `hsp_rls` (owner-owned, `SECURITY DEFINER`, fixed `search_path`, EXECUTE to `${approle}` only; ADR-012):
| Function | Returns | One Java caller |
|---|---|---|
| `login_by_mobile(p_mobile, p_now)` (replaces `access_by_mobile`, which is dropped) | person, member, society, roles, status, **person name, language, e-mail address, society name** of the one person who may log in | `AccessDirectory.findForLogin` ← `LoginCodeResolver`, `LoginCodeService` |
| `confirm_login_email(p_person, p_email)` | 1 when `email_confirmed_at` was set (address still the same, not yet confirmed), else 0 | `AccessDirectory.confirmLoginEmail` ← `LoginCodeService` |
| `active_society_count()` | number of societies that are not deleted | `MailBudgetStore` ← `MailBudget` |
| `login_email_report()` | two counts: invited or active people without a usable address; societies without an invited or active Society Admin who has one | `AccessDirectory.loginEmailReport` ← `LoginReadinessReport` |
| `society_of_mobile` (exists) | | also `SetupCommand` for `change-email` and `renew-invite` |
| `purge_mail_counters()`, `purge_action_attempts()`, `purge_known_devices()` | rows deleted (parameterless; `mail_daily_count` older than 7 days, `mail_address_attempt` and `action_attempt` older than 48 hours, `known_device` 90 days after the last login) | `NotificationCleanupJob`, `AuthCleanupJob` |

Migration(s):
- **`V29__mail_classes.sql`** (slice A): `mail_daily_count`, `mail_address_attempt`, `active_society_count()`, `purge_mail_counters()`, grants. `email_daily_count` stays and is no longer written.
- **`V30__login_code_mail.sql`** (slice B): `login_code.mail_hash`; `DROP FUNCTION hsp_rls.access_by_mobile`; `login_by_mobile`, `confirm_login_email`.
- **`V31__person_email_required.sql`** (slice C): blank addresses become NULL; `email_exempt = true` for every person without an address; the two checks; the index; `login_email_report()`.
- **`V32__address_proofs_action_attempts.sql`** (slice D): the four columns of `email_confirmation` (existing rows are `CONFIRM`); `action_attempt` with RLS, policy, grants and a line in `RlsInventoryIT`; `purge_action_attempts()`.
- **`V33__known_device.sql`** (slice E): `known_device`, `login_code.reserve`, the index, `purge_known_devices()`.

**Existing data.** No real person exists (requirements section 0). After V31: people with an address keep it, confirmed or not (E-17); people without one are exempt and cannot log in until an address is set (US-7). An address from before that breaks the format rule or BR-11 stays as it is until it is next changed; a code is not mailed to an address that fails the format rule (E-14), and such people are counted by the start-up report (N-6). **Every session stays valid** (no seal changes). Release note: give every Society Admin an address before the update (E-6); if not, `change-email`.

## 5. Backend components
### 5.1 Slice 0: B-081 (`DeliveryWorker.SendTask`)
**The race.** `SendTask.call()` runs on a send thread:
```
if (!state.compareAndSet(WAITING, STARTED)) return null;   // step 1: other threads now see STARTED
startedAt = System.nanoTime();                              // step 2
decided.countDown();
```
`SendTask.await()` runs on the worker thread: `while (state.get() == WAITING) { … }` ends as soon as step 1 is done, then computes `left = startedAt + waitNanos - System.nanoTime()`. Between step 1 and step 2 `startedAt` is still 0, so `left` is hugely negative, `future.get(0, …)` throws `TimeoutException` at once, and the worker writes "no answer from the provider in time", `FAILED INTERRUPTED`, never sent again.

**The repair.** The start time is written before the state: `startedAt = System.nanoTime();` and only then `compareAndSet(WAITING, STARTED)`. `startedAt` is `volatile`, so every thread that reads `STARTED` also reads the time. A call that loses the race to `withdraw()` has written a time nobody reads (`await` throws `NotStarted` for `WITHDRAWN`). Nothing else changes.

**The test that shows it reliably** (`SendTaskOrderTest`, a unit test, no database): `SendTask` gets a package-private constructor with a hook `Runnable betweenStartSteps` (the public constructor passes a no-op), called between the two steps of the start. The test's hook blocks the send thread on a latch. A second thread calls `await(30 s)`. The test asserts that `await` has **not** returned or thrown after 300 ms, opens the latch, and asserts the result of the call. With the old order (state, hook, time) `await` throws `TimeoutException` at once: **red**. With the new order (time, hook, state) the state is still `WAITING`, `await` waits: **green**. The developer runs the test once against the old order (the two lines swapped back, the hook in place) and records both results (AC-1.2). AC-1.3 is the watch: `NoticeTimingIT` and `EmailNoDoubleSendIT#connectionRefusedIsRetriedLater` 20 times in a row each, on the developer's own Testcontainers database.

### 5.2 Slice 0: B-086 (CI)
`setup-java` with `cache: maven` uses the hash of `pom.xml` as the whole key, so a changed `pom.xml` starts empty. Change in `ci.yml`: remove `cache: maven` from the three Java jobs and add one `actions/cache` step (pinned by commit hash like every action here) for `~/.m2/repository` with `key: maven-${{ runner.os }}-${{ hashFiles('backend/pom.xml') }}` and `restore-keys: maven-${{ runner.os }}-`. The `e2e` job runs `.github/scripts/maven-download.sh` before it builds the jar, and builds offline (`-o`), like the two backend jobs. Evidence: a run after a `pom.xml` change (the first one of slice A or B) whose log shows "Cache restored from key: maven-…" under a different key; any 429 is reported as it is (AC-1.5).

### 5.3 Mail classes (`com.hsp.notification.email`, slice A)
- `enum MailClass { LOGIN, ACCOUNT, OTHER }`. `NotificationTypeDefinition` gets `mailClass()` (default `OTHER`; builder `.accountMail()`). `ACCOUNT`: `EMAIL_CONFIRMATION_CODE`, `TEST_NOTIFICATION`, the two change codes, the two "address changed" mails, and `mail-check`. `LOGIN`: only `EmailLoginCodeSender`.
- `MailBudget.take(MailClass, societyId)` in **one short transaction of its own**: (1) upsert the installation row of the day (`scope_id` = zero UUID) `… DO UPDATE SET sent = sent + 1 WHERE sent < :limit RETURNING sent`; no row back = refused; (2) for `LOGIN` and `OTHER` the same for the society row with the share; no row back = roll back (the installation place is given back). Each place is taken once, before the mail is handed over; two servers cannot both take the last one (AC-2.7).
- Share = `min(limit, max(200, limit / activeSocieties))`; `activeSocieties` from `active_society_count()`, kept 10 minutes in memory. One society: the whole limit (AC-2.6).
- `MailBudget.takeForAddress(purpose, addressHash)`: advisory lock `mail-address:<hash>`, count rows of the last 60 minutes, insert when under the limit (`LOGIN` 10, `PROOF` 3). Used by `AddressProofs.issue` (all three proof purposes together). It joins the transaction of the caller. Login codes do not call it directly: they use `takeForLoginCode`.
- **`MailBudget.takeForLoginCode(String addressHash, UUID societyId)` → `MailBudget.LoginPlace { TAKEN, ADDRESS_LIMIT, INSTALLATION_LIMIT, SOCIETY_LIMIT }`** (slice B, T-B3). All places of one login code are taken in **one transaction of its own** (`REQUIRES_NEW`, the existing `ownTx`), all or none: (1) advisory lock `mail-address:<hash>`; (2) the `LOGIN` rows of the address in the last 60 minutes are counted; 10 or more: `ADDRESS_LIMIT`, nothing is written; (3) the address row is inserted; (4) the installation row of the day is taken; no row back: roll back, `INSTALLATION_LIMIT`; (5) the society row is taken with the share; no row back: roll back, `SOCIETY_LIMIT`; (6) commit: `TAKEN`. The roll-back gives back everything taken before (the application role cannot delete a counter row, so a roll-back is the only way back). So a refused code uses no place of the mailbox, and a request over the mailbox limit uses no place of the society. The day, the limit, the share and the number of active societies are read **before** the transaction, as in `take`. Steps 4 and 5 are the same private method that `take` uses (no second copy of the two statements). The log lines are written after the transaction. One code takes its places once: the tries of the send stage take none. A code whose row could not be armed afterwards (cancelled in between) keeps its places: rare, and on the safe side.
- **Lock order inside it:** `mail-address:<hash>`, then the installation row, then the society row. `take` locks the two rows in the same order and never asks for `mail-address`, so the two cannot wait for each other. Call it **outside a transaction and with no lock held** (the resolve stage has neither).
- Settings `hsp.notification.email.limits.login-per-day` (1000), `.account-per-day` (200), `.other-per-day` (2000; the old `daily-limit` and `HSP_MAIL_DAILY_LIMIT` are read as this value), `.society-floor` (200), `.login-codes-per-address-hour` (10), `.proof-codes-per-address-hour` (3). `StartupSettingsGuard` refuses non-positive values and, in strict mode, values above 100 times the default.
- Refusals: Deliveries are `SKIPPED` with `DAILY_EMAIL_LIMIT` (installation) or the new reason `SOCIETY_EMAIL_LIMIT`. Log: one line at 80 % and one at 100 %, per class, day and server, with the class and the limit only (AC-2.4). `ChannelSetup` logs the three limits at start (AC-2.9).
- **A society that has used its share** (slice B, T-B3; N-10): `MailBudget` writes one `WARN` line the first time a place is refused with `SOCIETY_LIMIT`, **once per class, society, day (Asia/Kolkata) and server**, for both shared classes (`LOGIN` and `OTHER`), from `take` and from `takeForLoginCode`: `The society {societyId} has used its share of {share} e-mails of the class {class} for today: its further e-mails of this class are skipped until midnight`. Fields: the id of the society (a UUID, as other operator lines have it), the class, the share. Nothing else: no number of refused requests, no person, no phone number, no address, no hash of either, no code. It is remembered in memory like the class lines (key: class and society; an entry of an earlier day is replaced). No line at 80 % per society, and no second line that day: with many societies the log would fill. The line is for the operator only. No audit row, no Delivery and no item for a Society Admin is written: AC-14.6 does not list it, and AC-14.3 forbids a record of login codes in the notification log. For bills the notification log keeps showing the reason `SOCIETY_EMAIL_LIMIT` per Delivery, as built.
- **A mailbox that has had its login codes** (10 an hour) writes **no** line and no record: a line per mailbox would be a trace of when codes were asked for one person (AC-14.3), and the answer to the person is the same as always (AC-4.1 f).
- **A mailbox that has had its confirmation codes** (3 an hour, `PROOF`): the person who asks gets 429 `RATE_LIMITED` with `retryAt` and `retryAfterSeconds`, the same answer as for his own limit of 3 an hour (built in slice A). AC-8.9 asks for it: "the mail limits of AC-2.5 apply to both codes; over a limit I see when I can try again". What it tells a person who typed the address of somebody else: at least 3 codes of this kind were asked for that mailbox in the last 60 minutes, by whoever, and when the oldest of them was. It does not tell whether the address is registered in HSP or in which society (anybody may ask for a code to any address he types), so AC-4.7 holds. Only a logged-in person can ask, at most 3 times an hour. **Default applied, product owner to review (N-11); not approved.** This is different for login codes, where no limit is ever shown.

### 5.4 Login codes (`com.hsp.auth`, slice B)
**Request (`LoginCodeService.requestCode`), the same statements for every number:**
1. Hashes of the number, the network address, the device mark (a fixed dummy when none came).
2. One transaction: locks `otp-mobile:<hash>`, then `otp-address:<hash>` (order unchanged); wrong-code limit; the limits of section 5.9; insert `login_code` with `deliverable = false`, `mail_hash = NULL`.
3. After the commit: `dispatcher.resolve(new Pending(codeRequestId, mobile, code))`. Answer `OtpResponse`.
No call to `AccessDirectory`, `MailBudget` or a sender happens on the request thread. `LoginCodeService` no longer has `findByMobile` in `requestCode` (GuardRails list changed).

**`LoginCodeDispatcher`, two stages, both in memory only:**
- **Resolve** (2 threads, queue `hsp.auth.resolve-queue` 1000): `LoginCodeResolver.resolve(pending)`: (a) `directory.findForLogin(mobile, now)`; nobody, or no address, or an address that fails `EmailAddress.parse`: stop, nothing is logged that tells the kinds apart; (b) `places.take(mailHash, societyId)` on the port `LoginCodePlaces` (below), with `mailHash = hasher.hash("email:" + address.normalised())` (7.4); any result but `TAKEN`: stop, and `auth` logs nothing (the lines of 5.3 are written by `MailBudget`); an exception (database not reachable): stop, one `WARN` with the class name of the exception only, the row stays unarmed, no mail without a place; (c) `store.arm(id, mailHash)` = `UPDATE login_code SET deliverable = true, mail_hash = :h WHERE id = :id AND used_at IS NULL`; 0 rows: stop; (d) hand `LoginCodeMail(toAddress, personName, societyName, societyId, language, code, validFor)` to the send stage. `LoginCodeMail.toString()` shows nothing.
- **Send** (2 to 8 threads, queue `hsp.auth.send-queue` 200): `LoginCodeSender.send(mail)`; tries at 0, 5 and 20 seconds, only after an answer `TEMPORARY` (the server certainly did not take the mail: no connection, or a 4xx answer; `EmailErrors`); each try is given up after 10 seconds (the call runs as a `Future`, `get(10 s)`; a time-out is "may have been sent" and is never tried again). SMTP time-outs: connect 5 s, read 10 s, write 10 s (`mail.smtp.connectiontimeout` changes from 10000 to 5000 for all mails). After the last try: one `WARN` with the kind of error only.
- **The port `LoginCodePlaces`** (`com.hsp.auth.service`, an interface beside `LoginCodeSender`):
  ```java
  public interface LoginCodePlaces {
      enum Result { TAKEN, ADDRESS_LIMIT, SOCIETY_LIMIT, INSTALLATION_LIMIT }
      /** Takes every mail place of one login code, all or none. Only the keyed hash of the address comes in. */
      Result take(String mailHash, UUID societyId);
  }
  ```
  Implemented by `com.hsp.notification.email.MailLoginCodePlaces`, a plain `@Component` **without a condition** (it exists whatever the sender is), which calls `MailBudget.takeForLoginCode` (5.3) and maps the result one to one. `auth` never names a class of `com.hsp.notification`; the build rule `ONLY_THE_NOTIFICATION_API_IS_USED` stays as it is, with no exception (`notification` already uses `auth`: `HmacHasher`, `SessionsEnded`). **Not** a second method on `LoginCodeSender`: tests replace the sender by a stand-in (`RecordingLoginCodeSender`, the delayed sender of `AnswerTimeIT`), and the real sender is a bean only with `code-delivery=email` and `sender=smtp`; every stand-in would have to copy the limits or would switch them off, and F-026 adds another sender that would have to decide about mail places.
- **Transaction and locks of the resolve stage:** it runs on its own thread (or, with `async-send=false`, on the calling thread **after** the request transaction has committed), with **no transaction and no lock** of its own. `findForLogin`, `places.take` and `store.arm` are three short transactions one after the other. It never takes `otp-mobile` (7.3; ADR-007: only `LoginCodeService` and `LoginGuard` do). The race with a change of the address is closed by arming and by the binding to `mail_hash`, not by a lock (7.2). The places are taken **before** arming, so a code that got no place can never be used.
- A full queue (either stage): the code is dropped, a counter is raised, and at most once a minute one `WARN` says "N login codes were not sent: the queue was full" (AC-3.6).
- A stop of the server empties both queues. Nothing is stored that could be sent later (AC-3.11).
- `hsp.auth.async-send=false` (tests) runs both stages on the calling thread, as today.

**`EmailLoginCodeSender`** (`com.hsp.notification.email`, bean when `hsp.auth.code-delivery=email` and `hsp.notification.email.sender=smtp`): texts `logincode.subject` and `logincode.body` from `TemplateCatalogue.text(key, templates.language(language))` with `{code}`, `{minutes}`, `{name}`, `{society}`; values cleaned by `TextRules.neutralise`; `EmailComposer.compose(society, subject, body, reasonLine, "", "")`, so the mail has **no link** (AC-3.2); `SmtpMail.send`. It reads no preference, no quiet hours, no society switch, and writes nothing (AC-3.9, AC-14.7). No `Bcc`, no copy.

**Login (`LoginCodeService.login`):** lock `otp-mobile:<hash>` first (new; same first lock as the request), then the code row, then `otp-address`. After the code matched and `deliverable` is true: `findForLogin`; the person must exist and `hash(email:<normalised current address>)` must equal `mail_hash` in constant time, else the row is marked used and the answer is `NotValid` (AC-3.4). Success: as today, plus `confirmLoginEmail(personId, address)`; when it returns 1 the audit row `EMAIL_CONFIRMED` with `path=login` is written (AC-5.2); plus the device mark (5.9). A wrong code confirms nothing.

`hsp.auth.code-ttl` becomes `10m` (guard maximum stays 15 minutes).

### 5.5 Addresses of people (`com.hsp.people`, slice C)
- `Person`: `emailExempt` (read-only for inserts: `insertable = false`); `setEmail(EmailAddress)` refuses `null` (BR-10) and sets `emailExempt = false`; the constructor takes the address: `Person(name, mobile, EmailAddress)`. There is no way in production code to make an exempt person.
- **`LoginAddresses`** (new service in `people.service`, with `ProfileService` and `PeopleCommandService` one of the classes that may use `PersonRepository`): the **one writer** of `person.email` after a person exists.
  - `check(EmailAddress, UUID exceptPersonId, Set<Role> rolesAfter)`: BR-11 under the society lock: count invited (also expired) and active people of the society with the same normalised address. More than 3 others: `EMAIL_SHARE_LIMIT`. The person has or gets a committee role and anybody else uses the address, or anybody with a committee role uses it: `EMAIL_COMMITTEE_SHARED`. Row-level security limits the count to the own society (AC-11.7).
  - `replace(memberId, EmailAddress, boolean confirmed, Instant now)` → `Replaced(oldAddress, oldHash, newHash, personId, mobile, roles, status)`; `MANDATORY` transaction.
  - `facts(memberId)` for `account`; `emailStates(memberIds)` for lists.
- Creation paths call `check` and pass the address: `PeopleCommandService.invite`, `createFirstAdmin(name, mobile, email)`, `ResidentAccessService.inviteResident(…, EmailAddress)` (the overload without an address is removed), `inviteResidentUnchecked` (the import validator has applied the rules to the whole file first, including rows against each other, AC-11.6). `PeopleCommandService.update` (a committee role is given) and `reactivate` call `check`.
- `PeopleQueryService`: `emailState` in list and details; the filter; `email` in details only with `PEOPLE_LOGIN_EMAIL`; `emailSummary()`.
- `PeopleCommandService.changeMobile` (admin) publishes `LoginIdentityChangedByOther(memberId, actorPersonId, MOBILE)` for AC-9.6; `account` listens. `renewInviteAsOperator(mobile)`: only a person with the role Society Admin and the status Invited (open or expired); audit `INVITE_RENEWED` with the actor `operator` (AC-10.3).
- `LoginReadinessReport` (`auth`, on `ApplicationReadyEvent`, not for commands): one `INFO` line with the first count and, when the second is above 0, one `ERROR` line with it (AC-7.7). Numbers only.

### 5.6 Proofs (`com.hsp.notification`, slice D)
`com.hsp.notification.api.AddressProofs` (implemented by the reworked `EmailConfirmationService`):
- `issue(Purpose, memberId, sessionId, EmailAddress target, String baseHash)` → `Issued(validUntil)`; `MANDATORY`; lock `notify-member:<id>`; at most 3 an hour per member and purpose (as today) and `MailBudget.takeForAddress(PROOF, hash(target))`; the open proofs of the same purpose and member are replaced; the mail goes with `requestNow`, the code as `Value.secret`, for `CHANGE_NEW` to the in-memory address (5.7).
- `check(Purpose, memberId, sessionId, code, EmailAddress target)` → `Proved | Wrong(triesLeft) | NotValid`; a wrong try is counted in its own committed step (pattern of `LoginCodeService`: the outcome is returned, the error is thrown after the transaction). The code hash has the purpose in its domain: `emailcode:<purpose>:<rowId>:<code>`, so a code of one purpose never passes for another.
- `holdsProof(CHANGE_CURRENT, memberId, sessionId, now)`: a proved row of this session, not used, `proved_at` within 15 minutes.
- `consume(memberId, sessionId)`, `cancelOpen(memberId)`.
`CONFIRM` behaves exactly as before (code hash domain included, so open codes survive the update).

### 5.7 Notification service additions (slice D; ADR-016 amendment)
1. `NotificationRequest.Builder.toAddress(EmailAddress)`: an address that exists **only in memory**, accepted only by `requestNow` and only for a type built with `.addressFromRequest()`. `NotificationDispatcher` carries it like the secret Values and gives it to `EmailSender` in `OutgoingMessage.addressOverride` (masked in `toString`). `EmailSender.prepare` uses it instead of the person's address; the stored Delivery gets only `address_masked`. Such a Delivery is never queued for the worker (the worker could only read the person's current address): a failure is final, as for secret Values.
2. `NotificationTypeDefinition.Builder.anyStatus()`: the type also reaches a person who is Invited or Deactivated (`RecipientFinder`, `EmailSender.prepare`). Only for the e-mail-only account types below.
3. New types, contributed by `account` (ADR-016 point 3), all with texts in en, hi, mr:

| Type | Category | Channels | Flags | To |
|---|---|---|---|---|
| `EMAIL_CHANGE_CODE_CURRENT` | `ACCOUNT` | EMAIL | secret, unconfirmed allowed, any status, account mail | the current address |
| `EMAIL_CHANGE_CODE_NEW` | `ACCOUNT` | EMAIL | secret, address from request, unconfirmed allowed, any status, account mail | the new address |
| `LOGIN_EMAIL_CHANGED_OLD` | `ACCOUNT` | EMAIL | address from request, unconfirmed allowed, any status, account mail | the old address; values `society`, `when`, `by` (label: you / your Society Admin / the platform operator). Never the new address |
| `LOGIN_EMAIL_CHANGED_NEW` | `ACCOUNT` | EMAIL | address from request, unconfirmed allowed, any status, account mail | the new address. Never the old address |
| `LOGIN_EMAIL_CHANGED` | `ACCOUNT` | IN_APP | — | the person (Active people only; N-2) |
| `COMMITTEE_LOGIN_CHANGED` | `COMMITTEE_ALERTS` | IN_APP, PUSH | — | every Active Society Admin except the one who acted; values `who`, `person`, `what` (label: address / number). No address, no number |

Login-code mails create none of this, so S-39 never shows them (AC-14.3). The four e-mail types are listed in S-39 like other account messages, with the masked address.

### 5.8 Changing an address (`com.hsp.account`, slice D)
`LoginEmailChangeService` with two controllers in `account`: `MyLoginEmailController` (`/me/login-email/change/**`) and `PersonLoginEmailController` (`PUT /people/{id}/login-email`). The second is not in `PeopleController`, so `people` does not depend on `account`.

**The lock order of every address change (and of nothing else):** (1) read the mobile number of the target without a lock; (2) `LoginGuard.lock(mobile)` = advisory lock `otp-mobile:<hash>`; (3) `SocietyService.lock`; (4) reload caller and target, check rights, version, that the number is still the one locked (else `CONCURRENT_MODIFICATION`); (5) rules; (6) write; (7) `LoginGuard.afterAddressChange(...)`; (8) notifications and audit. A login takes `otp-mobile` first and never takes it after any other lock, so the two cannot wait for each other. `LoginGuard` is a new service in `auth.service`; it is the only way from `account` into `auth`.

`LoginGuard.afterAddressChange(personId, mobile, keepSessionId, byOther)` in the caller's transaction: `LoginCodeStore.cancelOpen(mobileHash)` (every open code is marked used); `SessionService.endOtherSessions(personId, keepSessionId, "EMAIL_CHANGED")` or `endAllSessions` when `keepSessionId` is null; `KnownDevices.forget(personId)` when `byOther`.

| Path | Steps |
|---|---|
| **Own** (`SELF`) | `start`: counts `EMAIL_CHANGE` (3 in 24 hours), issues `CHANGE_CURRENT` to the current address with `base_hash` = its hash; a person without an address gets no mail and no proof row. `proveCurrent`. `newAddress`: needs `holdsProof` (not for a person without an address); same address: `EMAIL_UNCHANGED`; issues `CHANGE_NEW` to the new address. `finish(email, code)`: `check(CHANGE_NEW …)` first (wrong tries are counted even when rules would refuse); then the lock order above; `base_hash` must equal the hash of the address the person has now, and `holdsProof` must still be true, else `CONCURRENT_MODIFICATION` or `EMAIL_CHANGE_NOT_PROVED`; `LoginAddresses.check` (refusal → audit `EMAIL_CHANGE_REFUSED` in its own transaction); `replace(confirmed = true)`; `AddressProofs.cancelOpen(member)` (the other device's codes die); `afterAddressChange(keep = this session, byOther = false)`; mails old and new, inbox item; audit |
| **Admin** (`ADMIN`) | caller must be an active Society Admin (checked again under the lock); target = caller: `OWN_ACCESS` and audit `EMAIL_CHANGE_REFUSED`; `ActionTries` `PEOPLE_ADMIN`; `check`; `replace(confirmed = false)`; `AddressProofs.cancelOpen(target)` (AC-9.4); `afterAddressChange(keep = null, byOther = true)`; mails old (if any) and new, inbox item for the person, `COMMITTEE_LOGIN_CHANGED` when the target has a committee role; audit |
| **Operator** (`OPERATOR`, command `change-email`) | as admin without the caller checks and the limit; `by` = platform operator; `COMMITTEE_LOGIN_CHANGED` goes to every Active Society Admin except the target (N-5) |

Audit rows (AC-14.6), all without a code and without an address: `EMAIL_SET` (first address) and `EMAIL_CHANGED` with `path`, `oldHash`, `newHash`, `confirmed`; `EMAIL_CHANGE_REFUSED` with `path` and `reason`; `EMAIL_CONFIRMED` with `path` (`login`, `code`, `change`); `ADMIN_LIMIT_REACHED`, `FAMILY_ADD_REFUSED`, `FAMILY_ADD_LIMIT_REACHED`, `EMAIL_CHANGE_LIMIT_REACHED`; `INVITE_RENEWED` (actor `operator`); the address given at creation is part of `INVITE` / `SETUP` / `IMPORT` as `emailHash` and `path`.

`ProfileService.update` no longer touches the address; `UpdateMeRequest` loses the field.

### 5.9 Limits (slice E)
**Code requests, all inside the request transaction, all on hashes:**
| Limit | Setting (`hsp.auth.`) | Default |
|---|---|---|
| per number in 60 minutes / 24 hours, 60 seconds apart | `codes-per-number-hour`, `-day`, `resend-after` | 5 / 10 / 60 s (unchanged) |
| per network address in 60 minutes over all numbers | `codes-per-address-hour` | 30 (unchanged) |
| **per number and network address** in 60 minutes / 24 hours | `codes-per-number-address-hour`, `-day` | 3 / 5 |
| **reserve of a known device** per number in 24 hours, over all devices of the number (N-3) | `device-reserve-per-day` | 3 |
| a device is known for | `device-ttl` | 90 d |
The reserve is asked only when a limit **per number** (hour, day) or **per number and network address** stopped the request; the 60 seconds, the limit per network address over all numbers and the wrong-code limit always hold. A reserve row has `reserve = true` and does not count for the general limits of the number. So one number gets at most 10 + 3 = 13 code mails in 24 hours (AC-12.4), and one mailbox at most 10 an hour (5.3).

**`KnownDevices`** (`auth`): `issueOrRefresh(markFromClient, mobileHash, personId, client)` at a successful login (new mark = 256 random bits; an existing one for the same number keeps its value and gets a new `last_login_at`; at most 10 per person, the oldest goes); `isKnown(markHash, mobileHash, now)` = one statement, always run, with a dummy hash when no mark came; `forget(personId)` on `AccessEnded` (deactivated, number changed, invite cancelled) and on an address change by somebody else. Web: the cookie counts only when the request has an `Origin` from the CORS allow-list. The mark is accepted nowhere else: not at login, not at renewal.

**`ActionTries`** (`com.hsp.common.limit`): `count(memberId, action, since)`, `add(memberId, action)`, `waitSeconds(...)` (the `waitFor` rule of `LoginCodeService`).
- **B-014:** `PeopleCommandService.invite`, `renewInvite`, `changeMobile`, `ResidentAccessService.inviteResident` when the caller acts as admin, and the admin address change add `PEOPLE_ADMIN` in their own transaction, under the society lock; 50 in 60 minutes (`hsp.people.admin-actions-per-hour`). The next one: 429, and one audit row `ADMIN_LIMIT_REACHED` per hour (deduplicated by a `PEOPLE_ADMIN_NOTED` row, both written in a separate transaction because the request fails). The import is not counted.
- **B-017:** `FamilyAddGate` around `LinkCommandService.addFamilyAsResident`: lock `family-add:<member>`; 5 `FAMILY_REFUSED` or 10 `FAMILY_ADDED` in 24 hours (`hsp.flat.family-refused-per-day`, `-added-per-day`): 429 before the number is read, the same answer for every number, one audit `FAMILY_ADD_LIMIT_REACHED` per 24 hours. A refusal by the number (`MOBILE_NOT_AVAILABLE`, `MOBILE_IN_USE`, `ALREADY_LINKED`) writes `FAMILY_REFUSED` and the audit row `FAMILY_ADD_REFUSED` (no number) in a separate transaction while the lock is still held. Decision D-1 of F-003 (409 for a number that is in HSP) stays.
- **Own change:** `EMAIL_CHANGE`, 3 starts in 24 hours (`hsp.account.email-changes-per-day`).
All counters are rows in PostgreSQL: they hold after a restart and with two servers (AC-12.10).

### 5.10 Start-up (slice B)
`StartupSettingsGuard.checkLoginMail(env, out)`, strict mode only, **not** when `hsp.command` is set (AC-13.5); every message names the variable, never a value:
- `hsp.auth.code-delivery` must be `email` (`mail-catcher` and any other value are refused);
- `hsp.notification.email.enabled` is `true` and `sender` is `smtp`;
- `spring.mail.host` is present; `hsp.notification.email.from-address` passes `EmailAddress.parse`;
- encryption: `mail.smtp.starttls.enable` and `mail.smtp.starttls.required` are `true`, or `mail.smtp.ssl.enable` is `true`; `mail.smtp.ssl.checkserveridentity` is `true`;
- `spring.mail.username` and `spring.mail.password` are present;
- the three mail limits are positive.
`NotificationChannelGuard` still refuses a catcher name or a local address (unchanged rule), and now logs `ERROR "login codes cannot be sent: mail host not found"` when the name does not resolve (the start goes on, AC-13.7). A missing SMS sender stops nothing: `LoginCodeSenderGuard` and `deliversToRealPhones()` are deleted (AC-13.3). `StartupNotice` logs the fixed line of AC-13.6 after a strict start. No setting for a fixed code or for showing a code exists; `ResourceRulesTest` gets a rule that `otp.hsp.local`, `mail-catcher` as an accepted value, and the words `fixed-code` / `show-code` do not appear in main code or main resources (AC-13.2).

### 5.11 Operator commands (`com.hsp.setup`)
| Command | Variables | Does |
|---|---|---|
| `setup` | + `HSP_SETUP_ADMIN_EMAIL` | as today with the address; output: number and address masked |
| `change-email` | `HSP_SETUP_MOBILE`, `HSP_SETUP_NEW_EMAIL` | `LoginEmailChangeService.changeAsOperator`; the command waits for the two mails (`hsp.notification.async=false` in command mode) and prints for each "accepted" or "not sent (kind)"; with e-mail off: "no message was sent" |
| `renew-invite` | `HSP_SETUP_MOBILE` | `PeopleCommandService.renewInviteAsOperator` |
| `mail-check` | `HSP_SETUP_MAIL_TO` | one fixed mail without a code through `SmtpMail`, class `ACCOUNT`; prints "accepted" or the kind of error; says that this does not prove arrival |
All: no port, exit code 2 and "NOT DONE. <reason>" on any refusal, masked values only (AC-10.4).

## 6. Front-end (web + mobile)
Shared (`packages/shared`): `validation/email.ts`; hooks `useLoginEmailChange` (state, start, proveCurrent, newAddress, finish, cancel), `useChangePersonEmail`, `usePeopleEmailSummary`; `PersonChoice`, invite and family schemas with the address; `api` regenerated from OpenAPI; i18n keys in `locales/en.json`, `hi.json`, `mr.json` in the same commit (hi and mr marked as drafts in the list of AC-15.1); the client sends cookies to `/auth/otp` and `/auth/login` already (`credentialsForAuthPaths`); the phone keeps `deviceMark` in `expo-secure-store` and sends it with `/auth/otp`.

| Screen | Web | Mobile | Change |
|---|---|---|---|
| S-1, S-2 | `components/auth/LoginScreen.tsx` | `components/auth/LoginScreen.tsx` | fixed hint (AC-4.6); text of AC-4.2 with the masked number; "Valid for 10 minutes"; no address anywhere; code field `inputMode="numeric"` / `keyboardType="number-pad"` |
| S-3 | welcome step | same | my address and "Everyone who can read this mailbox can log in as you." |
| S-4 | home | home | `NoEmailNotice` when `me.email` is empty; cannot be closed; button to S-62 |
| S-5 | people `ListPage` | `ListScreen` | column / line "E-mail: yes / not confirmed / missing"; filter "No e-mail address"; banner from `email-summary` for `PEOPLE_LOGIN_EMAIL` |
| S-6 | invite form | same | `EmailAddressField` (required); new invitation text (AC-6.9) |
| S-7 | person details | same | with `PEOPLE_LOGIN_EMAIL`: full address, state, "Change e-mail address" → dialog with the confirm text and a checkbox; others: state only |
| S-8 | profile | same | address read-only with "Change" → S-62; `EmailConfirmSection` unchanged; the log-out question for a person without an address (both log-out buttons) |
| S-14, S-18 | `components/households` person fields, family form | same | address field only for a new person; the line of E-4 on the family form; limit message with the time |
| S-17 | import (web only) | — | new row errors; "N existing people: address unchanged"; template and instructions mark the column as required |
| **S-62** | route `/profile/email`, `components/profile/ChangeEmailScreen.tsx` | `app/(app)/profile/email.tsx` | step machine from `GET /me/login-email/change`; step 1 code; step 2 address and code; done screen; "Ask your Society Admin…"; the address field uses the e-mail keyboard (`type="email"`, `autoComplete="email"` / `keyboardType="email-address"`, `autoCapitalize="none"`) |

S-62 keeps the step on the server and the typed address in component state. After the app was closed by the system the screen opens at the right step again and the person types the address again (the same address matches the stored hash, so no new code is needed).

## 7. Security design
### 7.1 Access
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| `/auth/otp`, `/auth/login` | public | hashes only; the same answer for every number; limits of 5.9 |
| `/me/login-email/change/**` | `PROFILE_OWN` | the person, member and session come from the token; no id in any path or body |
| `PUT /people/{id}/login-email`, `GET /people/email-summary`, `email` in `GET /people/{id}` | `PEOPLE_LOGIN_EMAIL` (Society Admin) | own society by `@TenantId` and row-level security; another society's id: 404; the caller is checked again under the society lock; never the caller himself |
| `emailState` in list and details, filter | `PEOPLE_VIEW` (Society Admin, Treasurer, Committee member) | own society; never the address |
| address of a new person | `PEOPLE_INVITE` (forms, import: Society Admin); `HOUSEHOLD_FAMILY` (household head, own household) | as the existing endpoints |
| operator commands | whoever can start the jar with the database owner's settings | no endpoint; audit actor `operator` |
| a code | nobody | memory and the mail only; stored as a keyed hash |
| a full address | the person; a Society Admin of the society; the mail server | never in a log, an audit row, a Delivery, an attempt, an error text |

### 7.2 Threats, measures, tests, and what stays possible
| Threat | Measure | Test | Stays possible |
|---|---|---|---|
| **Takeover by changing the own address** (stolen open session, unlocked phone) | `PUT /me` cannot set an address. S-62 needs a code from the current mailbox, bound to the session, 15 minutes, 5 tries, 3 starts a day. The old mailbox is told; other sessions end | `MyLoginEmailIT`: every step skipped, replayed in another session, after 15 minutes; `PUT /me` with `email` changes nothing; the mail to the old address exists and holds no new address | E-7: the mailbox is open on the same phone. A person without an address needs only the new mailbox (BR-7): a thief with such a session takes the account; only people from before F-025 can be in that state |
| **A dishonest or taken-over Society Admin** | Not prevented (Q4). Recorded with hashes and the admin's id; old and new mailbox told; all sessions of the person end; every other Active Society Admin gets an Inbox item for a committee person; 50 actions an hour; an admin cannot change his own address this way | `PersonLoginEmailIT`: audit row, two mails, sessions ended, alert to the other admin, `OWN_ACCESS`; limit 51st action | **E-8:** it works. A society with one Society Admin has no second pair of eyes. The same holds for the operator and for whoever types the address of a new person (BR-3) |
| **Enumeration by the answer** | The request path does nothing that depends on the number (D-2); `OtpResponse` has no address; refusals depend on counts of hashes only; a wrong code for an unknown number answers like any wrong code | `SameAnswerIT`: kinds (a) to (g) of AC-4.1 compared in status, headers and body (ids aside); the resolve stage is **blocked by a latch** while all answers come back, which proves that nothing kind-dependent ran before them; log capture shows no line that differs by kind | A person who holds a device mark for a number learns that the number is registered (he logged in with it) |
| **Enumeration by time** | Same statements for every kind; background stages on their own threads | `AnswerTimeIT` (method of AC-4.3, refined: 50 warm-up requests thrown away, then 200 of each kind in turn a, b, c, each from its own number and network address, the stand-in sender delayed by 3 s; every answer under 1 s; the three medians within 20 ms or 10 %). The figures are recorded | Load from the background stages can move all answers a little; it does not depend on the number asked |
| **Enumeration through address fields** | The sharing rules look only at the own society (RLS); the refusal text names nobody; a person changing his own address sees a refusal only after he proved the mailbox | `SharingRulesIT`: same address in society B is invisible; refusal body compared | An admin learns that an address is used by 4 people or by a committee person **of his own society** (he may see their addresses anyway) |
| **Mail bombing of one mailbox** | 10 login codes an hour and 3 proof codes an hour per target address, whoever asks; 13 codes a day per number; change mails only follow limited actions | `MailAddressLimitIT`: four numbers that share a mailbox (the 11th code of the hour: no mail, the row not armed, the same answer, no place of the society used); several people asking for proofs to one address | Up to 10 login-code mails an hour to a mailbox whose number(s) a stranger knows, as long as the number limits allow: 13 a day per number, so 52 a day for a mailbox shared by four. A logged-in person who types somebody else's address 3 times in an hour keeps that mailbox from getting a confirmation or change code for up to an hour, and learns from his own 429 that the mailbox had 3 such codes in the last hour (N-11) |
| **One society or one sender uses up the mail limits** | Three classes; shares per society for `LOGIN` and `OTHER`; places taken atomically | `MailBudgetIT`: `OTHER` full, login mail goes; `ACCOUNT` full, bills and codes go; society A's share used, B's mails go; two threads, last place taken once; restart; day change; a login code takes all its places or none; one line per class, society and day when a share is used up | **E-11:** with about 100 known numbers and several network addresses a stranger uses up the `LOGIN` share of **that** society for the day: no new login there until midnight; people who are logged in notice nothing. One line at 80 % of the class warns, and one line names the society (by id) whose share is used up; nobody in the society is told. `ACCOUNT` has no share per society (N-7) |
| **A stranger blocks a person's logins** | 3 an hour and 5 a day per number and network address; reserve of 3 on a known device | `CodeLimitIT`: one address cannot use more than 5 of the 10; with the day used up a known device still gets 3; an unknown device gets the same 429 as for an unknown number | **E-10:** two or more network addresses use up the day of a number; the person cannot log in on a device he never used for up to 24 hours. Nobody in the society can lift it (Q9) |
| **A shared mailbox** | At most 4 people of a society; never a committee person; each mail names the person; a code works only with the `codeRequestId` and the number that asked | `SharingRulesIT`; `LoginCodeIT`: code of person A with the request id of B, and the reverse | Everybody who reads the mailbox can log in as each of the up to four people (Q1; said on S-3 and S-62) |
| **A code mixed up between numbers or purposes** | Login: the row is selected by `codeRequestId` **and** the hash of the number; the code hash contains the row id. Proofs: own table, hash domain with the purpose, member, session and target address. A login code is never accepted by a proof endpoint and the reverse | `CodeMixIT`: each kind of code tried at each other entry point | — |
| **Race: address change against an open code** | `mail_hash` binding and `cancelOpen`; arming refuses a cancelled row | `ChangeRaceIT` (200 rounds each): change committed between arming and login; change during the resolve stage; change back to the old address within 10 minutes | — |
| **Race: address change against a login or a session** | The lock `otp-mobile` taken first by both; sessions are ended after the lock is held | `ChangeRaceIT`: a login and an admin change of the same person started together, 200 rounds: afterwards no open session exists that was created with a code from the old address, and no deadlock error (SQLSTATE 40P01) is in the log | — |
| **Race: two changes** | `base_hash`, the member version, the society lock; the winner cancels all open proofs of the person | `MyLoginEmailIT`: two sessions finish together; admin change while an own change is open | — |
| **A forged device mark** | 256 random bits; keyed hash; bound to the hash of the number; gives 3 code requests a day and nothing else; counted cookie needs an allowed `Origin`; forgotten when somebody else changes the number or address, or the person is deactivated | `KnownDeviceIT` | Whoever holds the device (and so the mark) can ask for 3 more codes a day for that number; the codes still go only to the registered mailbox |
| **A code or address in a place where it can be read later** | 7.4; `toString` of every carrier masked; mail errors by kind only | `NoSecretAnywhereIT`: after logins, both change paths and a failed send, the six digits of every code and every full address are searched in all captured log lines (level TRACE), in every text column of `audit_log`, `notification`, `inbox_item`, `delivery`, `delivery_attempt`, `notification_request`, `login_code`, `email_confirmation`, and in every API answer of the run | The mail itself stays in the mailbox and at the provider (OC-7) |
| **Header or text injection through a name or an address** | `EmailAddress` allows one ASCII address without spaces, control characters or list syntax; names are `SafeText`; values are neutralised; the HTML part is escaped; the subject is one line | `LoginCodeMailTest`: names with markup, quotes, line breaks; three languages (AC-15.6) | A name that looks like a web address may be shown as a link by the reader's mail program (as in F-010) |

### 7.3 Lock order (new rule for ARCHITECTURE.md)
`otp-mobile:<hash>` → `otp-address:<hash>` → code row (login and request); `otp-mobile:<hash>` → society row → rows (address change). No other code path takes `otp-mobile`. The society lock is never held when `otp-mobile` is asked for.

**`mail-address:<hash>` is always the last advisory lock** (added 2026-12-27). After it only the counter rows are locked (installation row, then society row) and rows are inserted; no code asks for `otp-mobile`, `otp-address`, `notify-member` or a society lock while it holds `mail-address`. Login codes: `MailBudget.takeForLoginCode` takes it in a transaction of its own, called from the resolve stage, which holds nothing. Proofs: `takeForAddress` joins the transaction of the caller, after the locks of the caller (`notify-member:<id>`; in slice D possibly `otp-mobile` and the society lock before that). The rule "`otp-mobile` first" is unchanged: the resolve stage does not take `otp-mobile` at all.

### 7.4 Keyed hashes (`HmacHasher`, key `HSP_AUTH_HASH_KEY`)
| Domain | Input | Where |
|---|---|---|
| `mobile:` | E.164 number | `login_code.mobile_hash`, `known_device.mobile_hash` |
| `address:` | network address key | `login_code.address_hash`, `login_failure` |
| `code:<rowId>:` | login code | `login_code.code_hash` |
| `email:` | `EmailAddress.normalised()` (spaces at both ends removed, lower case, `Locale.ROOT`) | `login_code.mail_hash`, `email_confirmation.address_hash` and `base_hash`, `mail_address_attempt.address_hash`, audit `oldHash` / `newHash` |
| `emailcode:<rowId>:` (purpose `CONFIRM`, unchanged), `emailcode:<purpose>:<rowId>:` (change purposes) | proof code | `email_confirmation.code_hash` |
| `device:` | device mark | `known_device.mark_hash` |
A change of the key ends every open code, proof and known device, and makes old audit hashes incomparable with new ones (README note).

### 7.5 Checks of earlier features that change (nothing may get lost unnoticed)
| Feature | Check today | After F-025 | Protection kept by |
|---|---|---|---|
| F-002 AC-8.3 | `LoginCodeSenderGuard`: no strict start without a sender that `deliversToRealPhones()` | deleted; `StartupSettingsGuard.checkLoginMail` asks for real e-mail delivery | AC-13.1; the unit tests of every refusal; **the guard no longer keeps a server from starting**: README list "Before any server", fixed log line |
| F-002 AC-8.5 | `hsp.auth.code-delivery=mail-catcher` refused in strict mode; codes at `<number>@otp.hsp.local` | the value and the sender no longer exist; the only value is `email`; a catcher **host** is refused | `NotificationChannelGuard` (unchanged rule), `ResourceRulesTest` |
| F-002 BR-7 | the row is stored for every valid number; `findByMobile` runs inside the request | no person look-up in the request at all | `SameAnswerIT`, `AnswerTimeIT` |
| F-002 BR-5 | code valid 5 minutes | 10 minutes | guard maximum 15 minutes unchanged; tries unchanged |
| F-002 BR-6, SEC-13 | limits per number, per network address, wrong codes | unchanged, plus per number and network address, plus the reserve | `CodeLimitIT`, `WrongCodeLimitIT` unchanged |
| F-002 AC-7.2 | `PUT /me` sets name, e-mail, language | name and language only | `ProfileIT` changed; the old test "e-mail saved" becomes "e-mail not changed" |
| F-002 AC-6.6, E-6 | number change ends all sessions | unchanged; the code then goes to the same address; known devices are forgotten; other admins are told for a committee person | existing tests + `KnownDeviceIT` |
| F-002 SEC-29 (B-014) | no limit per admin | 50 an hour | `AdminLimitIT` |
| F-003 D-1, SEC-3 (B-017) | 409 for a number in HSP; no limit | 409 stays; limit and audit added | `FamilyLimitIT`; the `knownGap_` test of SEC-3 is turned round |
| F-003 import | e-mail column optional; the import sets the address of a new person | required for a new person; never changes an existing person | `FlatImportIT` additions |
| F-010 BR-9, Q3 | only a confirmed address gets mails; only the confirmation code goes to an unconfirmed one | unchanged for all existing types; the six new account types are flagged; confirmation also by login | `EmailSender` tests per type; `EmailConfirmationIT` unchanged |
| F-010 BR-4 | only Active people are Recipients | unchanged, except types with `anyStatus()` (four e-mail-only account types) | `RecipientFinder` test: every existing type still skips a person who is not Active |
| F-010 AC-18.6 | one daily cap (2,000) | three classes; `OTHER` keeps 2,000 and the reason `DAILY_EMAIL_LIMIT` | `MailBudgetIT`; `EmailNoDoubleSendIT` unchanged |
| F-010 AC-19.1, 19.3 | a missing mail host never stops a start; a catcher host stops a strict start | a missing host, missing encryption or missing credentials **stop** a strict start; an unknown host name still starts | `StartupSettingsGuardTest` |
| F-010 AC-8.7, 18.3 | no address in a Delivery, attempt or log | unchanged; the in-memory address is stored only masked | `NoSecretAnywhereIT` |
| F-024 (ADR-012) | every society table has RLS and a line in `RlsInventoryIT`; cross-society reads only through narrow functions with one caller | `action_attempt` follows the rule; three class T tables without society data; `access_by_mobile` replaced by `login_by_mobile`, which also returns the name and the address of the one person behind a number | `RlsInventoryIT`, `GuardRails` caller lists, `DatabaseRoleCheck` unchanged. **New exposure to name:** the application role can read the address behind a number through that function (it could not before); it is needed to send the code and is called from two classes only |
| F-024 session seals | seals on `login_session`, `refresh_token` | unchanged; `known_device` has no seal because a forged row gives only 3 code requests a day | ADR-006 amendment |

## 8. Jobs / notifications / integrations
- No new scheduled job. `NotificationCleanupJob` also calls `purge_mail_counters()`; `AuthCleanupJob` also calls `purge_known_devices()` and `purge_action_attempts()`.
- Events: `LoginIdentityChangedByOther` (`people` → `account`), `AccessEnded` (exists; `auth` also forgets known devices).
- Notifications: section 5.7. A login code is not a Notification.
- Integration: SMTP only. Locally and in CI the mail host is Mailpit. **No real provider exists; nothing here needs one.**
- Memory (N-4): two small thread pools and two bounded queues of small objects; no new load run.

## 9. Task breakdown for developer
One branch, seven slices. **Each slice is built, tested, committed per task and pushed on its own; CI must be green before the next slice starts.** Estimates are developer days and are not measured.

| Task | Description | Satisfies (US/AC) | Est. |
|---|---|---|---|
| **Slice 0** | **Carry-over. Own commits, before any F-025 code** | | **1.0** |
| T-0.1 | B-081: repair of `SendTask` (5.1), `SendTaskOrderTest` red on the old order and green on the new one, both recorded; the two integration tests 20 times each, count recorded. Commit `F-025: dev — T-0.1 B-081 …` | AC-1.1, 1.2, 1.3 | 0.5 |
| T-0.2 | B-086: `ci.yml` cache with `restore-keys`, the download step in `e2e` (5.2). Own commit | AC-1.4, 1.5 | 0.25 |
| T-0.3 | Push both in this order; CI green in all four jobs; run ids in the notes. The evidence for AC-1.4 and 1.5 comes with the first `pom.xml` change or, if no slice changes `pom.xml`, with a one-line comment change in it | AC-1.6 | 0.25 |
| **Slice A** | **Mail limits (B-045)** | | **1.75** |
| T-A1 | `V29`; `MailClass`, `MailBudget`, `MailBudgetStore`; settings and guard ranges; GuardRails lists | AC-2.1, 2.5, 2.6, 2.7, 2.8 | 0.75 |
| T-A2 | `EmailSender.skipBeforeSend` on `MailBudget` by `mailClass()`; `.accountMail()` on the two existing account types; reason `SOCIETY_EMAIL_LIMIT` with texts ×3; 80 % and 100 % lines; start log; `EmailConfirmationService` takes the per-address place | AC-2.2, 2.3, 2.4, 2.9 | 0.5 |
| T-A3 | `MailBudgetIT`, `MailAddressLimitIT` (the proof part) | AC-2.2 to 2.8 | 0.5 |
| **Slice B** | **Login by mail works locally** | | **5.5** |
| T-B1 | `EmailAddress`, `@ValidEmail`, shared `email.ts`, the fixture file; replace the patterns in `EmailSender`, `FlatImportValidator`, `UpdateMeRequest`, `people.ts`, `structure.ts` | AC-6.7, 11.5, 14.4 | 0.5 |
| T-B2 | `V30`; `AccessDirectory.findForLogin`, `confirmLoginEmail`; GuardRails | AC-3.1 | 0.25 |
| T-B3 | Request path without a person look-up; two-stage `LoginCodeDispatcher`; `LoginCodeResolver`; arming; drop counter and line; `code-ttl` 10 m. **Mail places (5.3, 5.4, clarification 2026-12-27):** `MailBudget.takeForLoginCode` with `LoginPlace`, sharing the two counter statements with `take`; the port `LoginCodePlaces` in `auth` and `MailLoginCodePlaces` in `notification.email`; the `WARN` line for a society that has used its share (both shared classes). **Tests in this task:** `MailBudgetIT` gets `aLoginCodeTakesAllItsPlacesOrNone` (mailbox full: no counter moves; share used: the address row and the installation place are given back; class full: the same), `twoServersTakeTheLastLoginPlaceOnce`, `oneLineWhenASocietyHasUsedItsShare` (one line per class, society, day and server; a second refusal and a second class of the same society; another society; the next day; the line holds the class, the share and the society id and no hash); `MailAddressLimitIT`, the login part (four numbers share a mailbox: 10 mails in an hour, the 11th gives no mail, an unarmed row, the same answer and no place of the society; the two purposes count apart); `LoginCodeResolverTest` (each result but `TAKEN`: not armed, not sent, no line from `auth`; an exception of the port: not armed, not sent, one `WARN` without a message text); `GuardRails`: `ONLY_THE_NOTIFICATION_API_IS_USED` green **without an exception**, and `MailBudget.takeForLoginCode` on the list of narrow callers (only `MailLoginCodePlaces`). Each limit test is shown red once with the protection taken away (lock, roll-back), as in slice A | AC-2.4, 2.5, 2.6, 2.7, 3.1, 3.6, 3.10, 3.11, 4.1, 4.4, 4.5, 7.1 | 1.25 |
| T-B4 | `SmtpMail` extracted; `EmailLoginCodeSender`; texts `logincode.*` ×3; time limits and tries; `LoginCodeMailTest` | AC-3.2, 3.5, 3.8, 3.9, 11.4, 14.5, 14.7, 15.6 | 0.75 |
| T-B5 | Login check: `otp-mobile` lock, binding to `mail_hash`, confirmation by login with audit | AC-3.3, 3.4, 5.1, 5.2, 5.3, 5.4 | 0.5 |
| T-B6 | `StartupSettingsGuard.checkLoginMail`, `NotificationChannelGuard` line, `StartupNotice`; delete `LoginCodeSenderGuard`, `MailCatcherLoginCodeSender`, `deliversToRealPhones`; `ResourceRulesTest` rule; profile files (`code-delivery: email`) | AC-13.1 to 13.5, 13.7, 13.6 (the line) | 0.5 |
| T-B7 | Test support (section 10.2): `RecordingLoginCodeSender` by address, `AuthApi`, `TestLogin` and every test that makes a person; `web/e2e/support.ts`, the five seed files, the ten spec and world files with `INSERT INTO person`, `reset.sql`, the `setup` call in `ci.yml` and `web/README.md`. **All existing tests green** | AC-3.7 | 0.75 |
| T-B8 | S-1, S-2 on web and phone; texts ×3 | AC-4.2, 4.6, 15.1, 15.5 | 0.5 |
| T-B9 | `SameAnswerIT`, `AnswerTimeIT`, `CodeLoadIT`, `NoSecretAnywhereIT` (login part), `CodeMixIT` (login part). `SameAnswerIT` kind (f) has four cases: mailbox limit, share of the society, class limit, and all three with real counters and the recording sender; the answers are equal to kind (c), and the only log lines that differ are the lines of 5.3, which name no number, address or person. `NoSecretAnywhereIT` also searches the society line for codes, addresses, numbers and their hashes | AC-2.2, 2.3, 2.4, 4.1, 4.3, 4.8, 14.1, 14.2, 14.3, 16.6 | 0.5 |
| **Slice C** | **Addresses exist** | | **4.75** |
| T-C1 | `V31`; `Person` with the address; `LoginAddresses` with the sharing rules; `ConstraintErrors` for `ck_person_email_required`; migration test (a person without an address before V31 is exempt after it) | AC-6.8, 8.11, 11.1, 11.2, 11.3, 11.5, 11.7 | 0.75 |
| T-C2 | `InviteRequest`, `PersonChoice`, `MyFamilyRequest`, `inviteResident`; checks at role change and reactivation | AC-6.1, 6.2, 6.3, 11.3, 4.7 | 0.5 |
| T-C3 | Import: required column, rules across rows, `existingPeopleAddressUnchanged`, template and instructions | AC-6.4, 6.5, 11.6 | 0.5 |
| T-C4 | `setup` with the address; `renew-invite`; `mail-check`; README commands | AC-6.6, 10.1, 10.3, 10.4, 10.5, 10.6 | 0.5 |
| T-C5 | `emailState`, filter, `email` with `PEOPLE_LOGIN_EMAIL`, `email-summary`; `LoginReadinessReport` and `login_email_report()` | AC-7.5, 7.7, 9.1, 9.2, 5.5 | 0.5 |
| T-C6 | Web: S-3, S-4, S-5, S-6, S-7 (read), S-8 (log-out question), S-14, S-17, S-18; texts ×3 | AC-6.1 to 6.5, 6.9, 7.2, 7.3, 7.5, 9.2, 11.7, 11.8, 15.1, 15.5 | 1.0 |
| T-C7 | Phone: the same screens without the import | AC-6.1 to 6.3, 6.9, 7.2, 7.3, 7.5, 11.8, 15.3, 15.5 | 0.75 |
| T-C8 | `EveryWayToCreateAPersonIT` (invite, each flat endpoint with a new person, family by admin and by resident, import, `setup`, a direct insert as the application role): none makes a person without a valid address | AC-6.8 | 0.25 |
| **Slice D** | **Changes** | | **5.0** |
| T-D1 | `V32`; `AddressProofs`; the two code types with texts ×3; N8/N9 on top of it, behaviour unchanged | AC-8.2, 8.3, 8.7, 5.5, 14.1 | 0.75 |
| T-D2 | `toAddress`, `addressFromRequest`, `anyStatus`; the four other types with texts ×3 | AC-8.5, 9.5, 9.6, 14.3, 15.6 | 0.75 |
| T-D3 | `LoginGuard`, `endOtherSessions`, `cancelOpen`; module `account`: own change with its six endpoints; `ActionTries` (table from T-D1) for `EMAIL_CHANGE`; `PUT /me` without the address; ArchUnit: nothing depends on `account` but `setup` | AC-7.4, 8.1 to 8.12, 14.6 | 1.0 |
| T-D4 | Admin change; `LoginIdentityChangedByOther` from the number change; audit rows | AC-7.6, 9.1, 9.3 to 9.10, 14.6 | 0.5 |
| T-D5 | `change-email`; README "The only Society Admin cannot log in" | AC-7.8, 10.2, 10.4, 10.6, 10.7 | 0.25 |
| T-D6 | Web: S-62, S-8 (read-only address, "Change"), S-7 dialog | AC-8.1, 8.8, 9.3, 11.8, 15.1 | 0.75 |
| T-D7 | Phone: S-62, S-8, S-7 | AC-9.11, 8.8, 15.3 | 0.75 |
| T-D8 | `ChangeRaceIT`, `MyLoginEmailIT` (races), `NoSecretAnywhereIT` and `CodeMixIT` completed | AC-3.4, 8.12, 9.9, 14.2 | 0.25 |
| **Slice E** | **Limits** | | **3.25** |
| T-E1 | Limit per number and network address; settings and guard maxima | AC-12.1, 12.2, 12.5, 12.6 | 0.25 |
| T-E2a | **Known device, server:** `V33`, `KnownDevices`, cookie, `deviceMark` in the two DTOs, reserve, forgetting; `KnownDeviceIT`. **Cut option together with T-E2b** | AC-12.3, 12.4 | 1.25 |
| T-E2b | Known device, clients: phone secure store and `/auth/otp` body; web needs no code beyond a test that the cookie is not readable by script | AC-12.3 | 0.5 |
| T-E3 | `ActionTries` for `PEOPLE_ADMIN` (B-014); `AdminLimitIT` | AC-9.10, 12.7 | 0.5 |
| T-E4 | `FamilyAddGate` (B-017); `FamilyLimitIT`; limit message on S-18 (web and phone) | AC-12.8, 12.9 | 0.5 |
| T-E5 | Restart and two-thread tests of every limit; what stays possible written into the developer notes for the security tester | AC-12.10, 12.11 | 0.25 |
| **Slice End** | **Screens proven, documents** | | **2.5** |
| T-F1 | Browser tests of AC-15.4 (five flows, codes read from Mailpit at the person's address); screenshots of AC-15.2 at 1280 and 390 px into `screenshots/` | AC-15.2, 15.4 | 1.0 |
| T-F2 | Phone: tests of all changed screens; `expo export` for Android and iOS; mails in three languages checked in Mailpit by a test | AC-15.3, 15.6 | 0.5 |
| T-F3 | `PermissionMatrixIT` (every cell of 4a), `OtherSocietyIT` | AC-16.4, 16.5 | 0.5 |
| T-F4 | README: "Mail provider" (settings, three limits, the three log lines of the limits and what the operator does when the line of a society appears, SPF/DKIM/DMARC, OC-1 to OC-8 as "not run"), "Before any server", release notes; `docs/FEATURE_REGISTRY.md`; `03-dev-notes.md` with every AC | AC-13.6, 13.8, 16.1, 16.2, 16.3 | 0.5 |
| | **Total** | 132 ACs | **23.75** |

**The known device (AC-12.3) costs 1.75 days** (T-E2a, T-E2b); the BA's rough view was 2. Without it the Manager must also strike AC-12.3 and change AC-12.4 to "10".
**Order inside the commits (AC-13.8):** slice A is pushed before T-B4 adds the sender for real mailboxes.

## 10. Test strategy hints
### 10.1 Levels
- **Unit:** `SendTaskOrderTest`; `EmailAddressTest` and the TS twin on one fixture; `StartupSettingsGuardTest` (one test per refusal, no value in any message); `LoginCodeMailTest`; share arithmetic of `MailBudget`; `waitSeconds` of `ActionTries`; the step machine of S-62 (web and phone).
- **Integration (Testcontainers PostgreSQL; a real Mailpit container where a mail is read):** the classes named in 7.2, plus `MyLoginEmailIT`, `PersonLoginEmailIT`, `OperatorCommandIT`, `EveryWayToCreateAPersonIT`, `PermissionMatrixIT`, `OtherSocietyIT`, `LoginReadinessReportIT`, and one test per endpoint of section 3.
- **Browser (Playwright, CI job `e2e`):** the five flows of AC-15.4; screenshots of AC-15.2.
- **Phone (jest-expo):** every changed screen; no device.
- **Security tester:** 7.2 column "stays possible" is the list to confirm; AC-4.8, AC-14.2; the commit order of AC-13.8; the cookie flags; OC-1 to OC-8 as "not run".

### 10.2 How every test that logs in gets its code (AC-3.7), without a production back door
| Kind of test | Today | After T-B7 |
|---|---|---|
| Backend tests that skip the code step | `TestLogin` makes a session directly; `new Person(name, mobile)` | unchanged, but every person gets `TestPeople.emailOf(mobile)` = `t<10 digits>@example.in`, because the database refuses a person without an address |
| Backend tests of the code step (about ten classes) | `RecordingLoginCodeSender.lastCode(mobile)` (test code, `@Primary`) | the same test class records `LoginCodeMail` objects **by address**: `lastCodeTo(address)`; the helper `lastCode(mobile)` stays in test code and calls `lastCodeTo(TestPeople.emailOf(mobile))`. `MailCatcherIT` becomes `LoginCodeMailpitIT`: the real `EmailLoginCodeSender` against a Mailpit container |
| People without an address (US-7 tests) | — | `TestPeople.withoutAddress()`: an insert by the **table owner** with `email_exempt = true`, exactly as the old rows are after V31 |
| Browser tests | `mailsTo(digits)` searches `to:<digits>@otp.hsp.local` | `mailsTo(address)`; `ADMIN.email`, `RESIDENT.email`; `emailOf(digits)` = `u<10 digits>@example.in` for seeded people; forms in the specs type an address; the `setup` call gets `HSP_SETUP_ADMIN_EMAIL` |
| Strict-profile tests (`ProductionCookieIT` and others) | pass the guard because the test sender says `deliversToRealPhones()` | set the mail settings of a strict start with the invented host `smtp.example.in`; the recording sender still replaces the real one, so nothing is sent |
**The mail places are real in every test.** `RecordingLoginCodeSender` replaces only the sender. `MailLoginCodePlaces` and `MailBudget` are the production beans, so a test that asks for many codes for one mailbox or one society meets the limits of 5.3 (the defaults are high enough for the existing tests: 10 an hour per mailbox, 1,000 a day; a test that needs more sets the limits by properties or uses its own addresses).

What production code does **not** have: a fixed code, an endpoint or log line that shows a code, an address built from a number, a setting that sends codes anywhere but to the registered address.

### 10.3 What runs on the phone and what cannot be tried there
| Runs in CI (jest-expo, bundles) | Cannot be tried without a device: **DC-15, DC-17, deferred, never passed** |
|---|---|
| All changed screens render, validate and call the right endpoint; the step machine of S-62 including "resume at the right step"; the e-mail and number keyboard **properties** are set; the device mark is written to and read from the secure-store mock; the log-out question; `expo export` for Android and iOS | A code read in a real mail app and typed in HSP; switching to the mail app and back keeps the screen and the typed address (DC-17); the e-mail keyboard really opens; the secure store keeps the device mark across restarts and loses it on reinstall; the system's own code suggestion from a mail; a real push for `COMMITTEE_LOGIN_CHANGED` (DC-10) |

### 10.4 What needs a real provider: OC-1 to OC-8, NOT RUN, never passed
OC-1 arrival in the inbox, OC-2 SPF, DKIM and DMARC, OC-3 the provider's limits against the sum of the three classes (3,200), OC-4 answers for an address that does not exist, OC-5 a full login with a real mailbox, OC-6 Hindi and Marathi in real mail programs, OC-7 the provider's contract, OC-8 the real certificate (a wrong one refused). The design contains no code path that can only be reached with a real provider: encryption settings are checked as settings (AC-13.1); the connection itself is OC-8.

## 11. Risks & decisions (ADRs)
### 11.1 Risks
| # | Risk | Action |
|---|---|---|
| R-1 | **Size:** 23.75 developer days (23.5 before the clarification of 2026-12-27), the largest feature so far, and it touches the login of every test | Seven slices that are pushed alone; the Manager may review after slice B (login works locally) and after slice D. Cut option: the known device (1.75 days) |
| R-2 | T-B7 touches about 25 test files and the seeds; a missed one fails loudly (the database refuses a person without an address) | Done in one task before any screen work; the developer searches for `otp.hsp.local`, `new Person(` and `INSERT INTO person` |
| R-3 | The timing test (AC-4.3) can be unstable on a busy CI machine | The latch test of `SameAnswerIT` is the deterministic proof; `AnswerTimeIT` records its figures and is repeated before it is called a failure; the tester reports a real difference, never hides it |
| R-4 | The lock order of 7.3 rests on no other path taking `otp-mobile`; whether the society lock blocks the insert of a session depends on the lock mode Hibernate uses | `ChangeRaceIT` looks for deadlocks; a GuardRails rule lists the callers of `LoginGuard.lock` |
| R-5 | `hsp_rls.login_by_mobile` gives the application role the address behind a number | Needed to send the code; two callers on the GuardRails list; named for the security tester (7.5) |
| R-6 | With F-025 a strict server can start. The guard checks settings only | AC-13.6: README list kept by hand, fixed log line; **F-025 is not a permission to start a server** |
| R-7 | The in-memory address (5.7) must never reach the worker | The Delivery is claimed in the request transaction and finished by the dispatcher (existing rule for secrets); a test queues such a Delivery by SQL and checks that the worker refuses it |
| R-8 | No provider: OC-1 to OC-8 are open; the limits (3,200 a day) are placeholders | Q18, product owner |

### 11.2 New defaults of this design: **Default applied, product owner to review** (none approved)
| # | Question | Default applied | If you choose otherwise |
|---|---|---|---|
| N-1 | May an address hold letters outside ASCII (for example Devanagari)? | No. One address in ASCII, usual format | Such addresses need a provider that supports them and can look like another address; possible later |
| N-2 | Does an invited person (before the welcome step) get an inbox item when his address is changed? | No: he has no inbox yet. He gets the two mails | An item kept for later needs new storage |
| N-3 | Is the reserve of a known device per device or per number? | Per number: 3 a day over all his devices | Per device raises the mails a day above 13 (AC-12.4) |
| N-4 | Does a refused try of a wrong proof code count against the 3 changes a day? | No, only a started change does | — |
| N-5 | Who is told when the **operator** changes the address of a committee person? | Every Active Society Admin except that person | Nobody: the operator's work would be invisible to the society |
| N-6 | What happens to an address from before that breaks the new rules? | It stays until it is next changed; a code is not mailed to an address that fails the format rule; such people are counted at the start | Clearing them would lock people out silently |
| N-7 | Do "other account mails" have a share per society? | No (AC-2.6 names only the two other classes); 200 a day for the installation, 3 an hour per target address | A share is two lines of settings later |
| N-8 | Are the sharing rules checked when a deactivated person is reactivated? | Yes; deactivated people do not count towards the 4 | Without the check a fifth person could come back to a full mailbox |
| N-9 | Does the mark of a known device survive "Log out" and "Log out of all devices"? | Yes: it says "this device was used", not "is logged in". It ends 90 days after the last login, or when somebody else changes the number or the address | Removing it at log-out makes the reserve useless for people who log out |
| N-10 | Is anything recorded when one society has used its share of a mail class (login codes or all other mails)? (added 2026-12-27) | One `WARN` line for the operator, once per class, society, day and server, with the id of the society, the class and the share (5.3). No record in the product and nobody in the society is told | An item for the Society Admins, or a line on an operator page, needs a new story: a person who cannot log in cannot read an inbox item, and the notification log must not list login codes (AC-14.3) |
| N-11 | What does a person see when the **mailbox** he asks a confirmation or change code for has had its 3 codes in the hour? (added 2026-12-27; built in slice A) | The same 429 with the time to try again as for his own limit (AC-8.9). A person who typed somebody else's address can tell that this mailbox had 3 such codes in the last hour, not whether it is registered | Answer "code sent" and send nothing: nothing is told, but the owner of a mailbox waits for a mail that never comes and is not told when to try again; AC-8.9 would have to change. A middle way: the same 429 with the time rounded up to the next quarter of an hour |

### 11.3 Deviations from the requirements (for the Manager and the BA)
| AC | Deviation | Why |
|---|---|---|
| AC-9.5 | "the person finds an inbox item at his next login": not for a person who is still Invited (N-2) | No inbox exists before the welcome step |
| AC-4.3 | Method refined: warm-up, the kinds in turn, each request from its own number and network address | The limits per number and network address would refuse 200 requests otherwise. The check is not dropped |
| AC-3.4 | A changed address answers `OTP_NOT_VALID` (not `OTP_INCORRECT`) | "refused like any code that is not valid" |
None changes scope.

### 11.4 For the Manager
DC-17 into B-007. The README list "Before any server" (T-F4) must match the Phase 1 phase-end checks. A backlog note: `UploadTries` and `ExportTries` can move to `ActionTries` later (no deadline). `email_daily_count` is unused after V29 and can be dropped with its purge line in a later migration.

## 12. AC → design mapping
| AC | Task(s) | Endpoint / screen / component | Test |
|---|---|---|---|
| 1.1 | T-0.1 | `DeliveryWorker.SendTask` | `SendTaskOrderTest` |
| 1.2 | T-0.1 | same | red and green recorded |
| 1.3 | T-0.1 | same | 2 ITs × 20 |
| 1.4 | T-0.2, T-0.3 | `ci.yml` | CI log |
| 1.5 | T-0.2, T-0.3 | `ci.yml` `e2e` | CI log |
| 1.6 | T-0.3 | — | CI runs, commit order |
| 2.1 | T-A1 | `MailClass`, `mail_daily_count` | `MailBudgetIT` |
| 2.2 | T-A2, T-A3 | `MailBudget` | `MailBudgetIT` |
| 2.3 | T-A2, T-A3 | same | `MailBudgetIT` |
| 2.4 | T-A2, T-B3, T-B9 | `MailBudget.takeForLoginCode`, `LoginCodePlaces`, `LoginCodeResolver` | `MailBudgetIT`, `LoginCodeResolverTest`, `SameAnswerIT` (f) |
| 2.5 | T-A1, T-A2, T-B3 | `takeForAddress` (proofs), `takeForLoginCode` (login codes) | `MailAddressLimitIT` (proof part slice A, login part T-B3) |
| 2.6 | T-A1, T-B3 | society share; the line of 5.3 (N-10) | `MailBudgetIT` |
| 2.7 | T-A1, T-A3 | atomic upsert | `MailBudgetIT` (two threads, restart) |
| 2.8 | T-A1 | day in Asia/Kolkata | `MailBudgetIT` |
| 2.9 | T-A2 | `ChannelSetup` | log test |
| 3.1 | T-B2, T-B3 | `POST /auth/otp` | `LoginCodeIT`, `LoginCodeMailpitIT` |
| 3.2 | T-B4 | `EmailLoginCodeSender` | `LoginCodeMailTest` |
| 3.3 | T-B5 | `POST /auth/login`, S-2 | `LoginCodeIT` |
| 3.4 | T-B5, T-D8 | `mail_hash`, `cancelOpen` | `ChangeRaceIT` |
| 3.5 | T-B4 | send stage | `LoginCodeSendIT` (refused connection, slow server) |
| 3.6 | T-B3 | dispatcher queues | `LoginCodeDispatcherTest` |
| 3.7 | T-B7 | test support | all existing tests; `LoginCodeMailpitIT`; e2e |
| 3.8 | T-B4 | `TemplateCatalogue` | `LoginCodeMailTest` |
| 3.9 | T-B4 | no preference read | `LoginCodeIT` (switches off, quiet hours) |
| 3.10 | T-B3 | `login_by_mobile` | `LoginCodeIT` |
| 3.11 | T-B3 | in-memory queues | `LoginCodeDispatcherTest` |
| 4.1 | T-B3, T-B9 | `OtpResponse` | `SameAnswerIT` |
| 4.2 | T-B8 | S-2 | screen tests, e2e |
| 4.3 | T-B3, T-B9 | request path | `SameAnswerIT` (latch), `AnswerTimeIT` |
| 4.4 | T-B3 | limits on hashes | `CodeLimitIT` |
| 4.5 | T-B3 | `POST /auth/login` | `SameAnswerIT` |
| 4.6 | T-B8 | S-1, S-2 | screen tests |
| 4.7 | T-C2, T-C6 | refusal texts | `SharingRulesIT` |
| 4.8 | T-B9 | logs and answers | `SameAnswerIT`, security tester |
| 5.1 | T-B5 | resolve stage | `LoginCodeIT` |
| 5.2 | T-B5 | `confirm_login_email` | `LoginCodeIT` |
| 5.3 | T-B5 | `EmailSender` (confirmed) | `LoginCodeIT` + bill mail |
| 5.4 | T-B5 | `codeRequestId` + number | `CodeMixIT` |
| 5.5 | T-C5, T-D1 | S-37, N8/N9 | `EmailConfirmationIT` |
| 6.1 | T-C2, T-C6, T-C7 | `POST /people`, S-6 | `PeopleIT`, screen tests |
| 6.2 | T-C2, T-C6, T-C7 | `PersonChoice`, S-14 | `HouseholdIT` |
| 6.3 | T-C2, T-C6, T-C7 | `POST /my-flats/{id}/family`, S-18 | `MyFlatIT` |
| 6.4 | T-C3, T-C6 | import, S-17 | `FlatImportIT` |
| 6.5 | T-C3, T-C6 | template | `FlatImportIT` |
| 6.6 | T-C4 | `setup` | `OperatorCommandIT` |
| 6.7 | T-B1 | `EmailAddress`, `email.ts` | fixture tests (Java, TS) |
| 6.8 | T-C1, T-C8 | `ck_person_email_required` | `EveryWayToCreateAPersonIT` |
| 6.9 | T-C6, T-C7 | S-6, S-14 text | screen tests |
| 7.1 | T-B3 | resolve stage | `SameAnswerIT` (b) |
| 7.2 | T-C6, T-C7 | S-4 `NoEmailNotice` | screen tests |
| 7.3 | T-C6, T-C7 | S-8 log-out | screen tests |
| 7.4 | T-D3 | `/me/login-email/change/**` | `MyLoginEmailIT` |
| 7.5 | T-C5, T-C6, T-C7 | `GET /people`, `email-summary`, S-5 | `PeopleIT` |
| 7.6 | T-D4 | `PUT /people/{id}/login-email` | `PersonLoginEmailIT`, e2e |
| 7.7 | T-C5 | `LoginReadinessReport` | `LoginReadinessReportIT` |
| 7.8 | T-D5 | `change-email`, README | `OperatorCommandIT` |
| 8.1 | T-D3, T-D6 | `PUT /me`, S-8 | `ProfileIT` |
| 8.2 | T-D1, T-D3 | `POST …/change`, `…/current-code` | `MyLoginEmailIT` |
| 8.3 | T-D1, T-D3 | `…/new-address`, `…/new-code` | `MyLoginEmailIT` |
| 8.4 | T-D3 | nothing written before the end | `MyLoginEmailIT` |
| 8.5 | T-D2, T-D3 | three types | `MyLoginEmailIT` |
| 8.6 | T-D3 | `LoginGuard.afterAddressChange` | `MyLoginEmailIT` |
| 8.7 | T-D1, T-D3 | `holdsProof` | `MyLoginEmailIT` |
| 8.8 | T-D6, T-D7 | S-62 | screen tests |
| 8.9 | T-D3 | `ActionTries`, `takeForAddress` | `MyLoginEmailIT` |
| 8.10 | T-D3 | `EMAIL_UNCHANGED`; rules at the end | `MyLoginEmailIT` |
| 8.11 | T-C1, T-D3 | `Person.setEmail`, no field | `ProfileIT` |
| 8.12 | T-D3, T-D8 | `base_hash`, version | `MyLoginEmailIT` (races) |
| 9.1 | T-C5, T-D4 | `PEOPLE_LOGIN_EMAIL` | `PermissionMatrixIT` |
| 9.2 | T-C5, T-C6 | `GET /people/{id}`, S-7 | `PeopleIT` |
| 9.3 | T-D4, T-D6 | `confirmed`, dialog | `PersonLoginEmailIT`, screen tests |
| 9.4 | T-D4 | `afterAddressChange`, `cancelOpen` | `PersonLoginEmailIT` |
| 9.5 | T-D2, T-D4 | types | `PersonLoginEmailIT` |
| 9.6 | T-D2, T-D4 | `COMMITTEE_LOGIN_CHANGED` | `PersonLoginEmailIT`, number change |
| 9.7 | T-D4 | `OWN_ACCESS` | `PersonLoginEmailIT` |
| 9.8 | T-D4 | validation | `PersonLoginEmailIT` |
| 9.9 | T-D4, T-D8 | version | `PersonLoginEmailIT` |
| 9.10 | T-D4, T-E3 | `ActionTries`, audit | `AdminLimitIT` |
| 9.11 | T-D7 | phone S-7 | screen tests |
| 10.1 | T-C4 | `setup` | `OperatorCommandIT` |
| 10.2 | T-D5 | `change-email` | `OperatorCommandIT` |
| 10.3 | T-C4 | `renew-invite` | `OperatorCommandIT` |
| 10.4 | T-C4, T-D5 | all commands | `OperatorCommandIT` |
| 10.5 | T-C4 | `mail-check` | `OperatorCommandIT` |
| 10.6 | T-C4, T-D5 | no endpoint | `HspApplicationCommandTest`, OpenAPI check |
| 10.7 | T-D5 | README | read by the tester |
| 11.1 | T-C1 | `LoginAddresses.check` | `SharingRulesIT` |
| 11.2 | T-C1 | same | `SharingRulesIT` |
| 11.3 | T-C1, T-C2 | same, role change | `SharingRulesIT` |
| 11.4 | T-B4 | mail names the person | `LoginCodeMailTest`, `CodeMixIT` |
| 11.5 | T-B1, T-C1 | `normalised()` | fixture tests |
| 11.6 | T-C3 | import validator | `FlatImportIT` |
| 11.7 | T-C1, T-C6, T-D3 | field error; after the proof | `SharingRulesIT`, `MyLoginEmailIT` |
| 11.8 | T-C6, T-C7, T-D6 | S-3, S-62 | screen tests |
| 12.1 | T-E1 | settings | `CodeLimitIT` |
| 12.2 | T-E1 | limit per number and network address | `CodeLimitIT` |
| 12.3 | T-E2a, T-E2b | `KnownDevices` | `KnownDeviceIT` |
| 12.4 | T-E2a | reserve per number | `KnownDeviceIT`, `MailAddressLimitIT` |
| 12.5 | T-E1 | same 429 | `CodeLimitIT` |
| 12.6 | T-E1 | unchanged | `WrongCodeLimitIT` |
| 12.7 | T-E3 | `PEOPLE_ADMIN` | `AdminLimitIT` |
| 12.8 | T-E4 | `FamilyAddGate` | `FamilyLimitIT` |
| 12.9 | T-E4 | audit rows | `FamilyLimitIT` |
| 12.10 | T-E5 | rows in PostgreSQL, settings | restart and two-thread tests |
| 12.11 | T-E5 | section 7.2 | developer notes, security report |
| 13.1 | T-B6 | `checkLoginMail` | `StartupSettingsGuardTest` |
| 13.2 | T-B6 | guard, `ResourceRulesTest` | unit tests |
| 13.3 | T-B6 | guard deleted | `StartupSettingsGuardTest` |
| 13.4 | T-B6 | profiles | context tests |
| 13.5 | T-B6 | `hsp.command` | `HspApplicationCommandTest` |
| 13.6 | T-B6, T-F4 | `StartupNotice`, README | log test |
| 13.7 | T-B6 | `NotificationChannelGuard` | unit test |
| 13.8 | T-F4 | commit order | tester reads `git log` |
| 14.1 | T-B9, T-D1 | keyed hashes | `NoSecretAnywhereIT` |
| 14.2 | T-B9, T-D8 | everywhere | `NoSecretAnywhereIT` |
| 14.3 | T-B9, T-D2 | no Delivery; masked address | `NoSecretAnywhereIT`, `NotificationLogIT` |
| 14.4 | T-B1 | `EmailAddress.masked()` | unit test, `NoSecretAnywhereIT` |
| 14.5 | T-B4 | `EmailErrors` | `LoginCodeSendIT` |
| 14.6 | T-D3, T-D4 | audit rows | `MyLoginEmailIT`, `PersonLoginEmailIT` |
| 14.7 | T-B4 | no copy | `LoginCodeMailTest` |
| 15.1 | T-B8, T-C6, T-D6 | i18n ×3 | key-set tests |
| 15.2 | T-F1 | screenshots | files in `screenshots/` |
| 15.3 | T-C7, T-D7, T-F2 | phone | jest, bundles |
| 15.4 | T-F1 | browser | five e2e flows |
| 15.5 | T-B8, T-C6, T-C7 | keyboards | screen tests |
| 15.6 | T-B4, T-D2, T-F2 | three mails | `LoginCodeMailTest`, Mailpit test |
| 16.1 | T-F4 | — | section 10.4 |
| 16.2 | T-F4 | — | every report lists OC-1 to OC-8 "not run" |
| 16.3 | T-F4 | README | read by the tester |
| 16.4 | T-F3 | section 4a | `PermissionMatrixIT` |
| 16.5 | T-F3 | RLS, tenancy | `OtherSocietyIT` |
| 16.6 | T-B9 | two stages | `CodeLoadIT` |

132 of 132 ACs have a task, a place in the design and a test.

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md` (architect → developer, 2026-12-27). Next: `developer`. Ready: yes.
