# ADR-016: Notification service: outbox in PostgreSQL, types contributed by features, recipient values from the owning feature, native push (FCM + APNs)
**Status:** Accepted · **Date:** 2026-12-21 · **Author:** architect · **Feature:** F-010 · **Design:** `docs/features/F-010-notification-service/02-design.md` (D-1 to D-20, sections 2, 4, 5) · **Builds on:** ADR-005, ADR-007, ADR-012 · **Changes:** the "Notifications" row of the stack (CLAUDE.md section 2) is read as "Firebase Cloud Messaging for Android, Apple Push Notification service for iOS, e-mail (SMTP)"

## Context
Every later feature (F-008, F-009, F-014, F-019 and more) must tell people what happened, in an in-app inbox, by push and by e-mail, in three languages, with each person's switches (BR-1). The first users are money messages: a tenant must never see opening dues, an advance or bills from before his move-in (F-005 ruling 2, SEC-1). A Notification must exist only when the change that caused it was saved, exactly once per Recipient, also with two servers and after a restart, and a slow provider must never slow a payment or a bill run (2,000 flats, at most +20 %). There is no Redis or message broker, and real push cannot be tried on a phone yet (Expo Go has no remote push on Android since SDK 53; no Firebase project, no Apple membership).

Facts checked (2026-12-21): `expo-notifications` `getDevicePushTokenAsync` gives an FCM registration token on Android and an APNs device token on iOS (Expo "Send notifications with FCM and APNs"); FCM HTTP v1 sends to FCM tokens only. On PostgreSQL 16.16: `INSERT … ON CONFLICT DO NOTHING`, `FOR UPDATE SKIP LOCKED`, and `ON DELETE SET NULL (column)` on a composite foreign key work as needed (design 4.4).

## Decision
1. **Transactional outbox.** A feature calls `NotificationService.request(NotificationRequest)` inside its own transaction (`MANDATORY`); the service writes one `notification_request` row with `ON CONFLICT (society_id, type, request_key) DO NOTHING` and nothing else. Rolled back = no row; repeated key = no second row. After commit a worker is woken.
2. **Workers on PostgreSQL only.** Requests and Deliveries are claimed with `FOR UPDATE SKIP LOCKED` in short transactions; a Delivery carries `next_attempt_at` (Held, retries) and a 2-minute lease `claimed_until`. A send whose result was not recorded (the server stopped) is `FAILED INTERRUPTED` and never sent again (at most once). A narrow function lists the societies with work; each society runs with `SocietyContext.runAs` outside a transaction (ADR-012 rule 2).
3. **Types and Categories are definitions contributed as beans** by the module that owns the event (`NotificationTypeDefinition`, `NotificationCategory`), checked at start against the Templates. Templates are files (`notifications*.properties`, en / hi / mr), not code. A later feature adds a type, its Templates and labels, and calls `request`; no F-010 code path changes (design 2.3).
4. **Recipients are found when the request is processed** (sealed `RecipientRule` kinds, each with a resolver bean), only Active persons, one Notification per person. **Recipient-specific Values come from the owning feature** through the SPI `NotificationAudience`, using its own visibility code: money types use `BillingVisibility` and the same method as "My dues & payments" (`MyDuesService.flatDues`). F-010 never computes money.
5. **Every Notification has an Inbox item** (except e-mail-only account types); push and e-mail are Deliveries with one status each. Quiet hours, Preferences, limits and the daily e-mail cap are decided per Delivery.
6. **Values are cleaned, never refused**, at render time (`TextRules.neutralise`: Cc, Cf, Zl, Zp removed, Devanagari joiners kept); HTML escaped in e-mail; headers one line; push texts cut at 65 / 240.
7. **Native push, no Expo push service.** Android through FCM HTTP v1 (service account, OAuth2 JWT signed with nimbus-jose-jwt, already in the build), iOS through APNs (token auth). Local, test, dev and CI use a recording stand-in; strict profiles refuse it and the mail catcher. Device registrations are tied to the login session and removed on logout.
8. **Secrets stay out of storage**: push tokens never leave the server; the e-mail confirmation code is a `Value.secret` kept only in memory (sent after commit by a dispatcher) and stored only as an HMAC.
9. **Retention by one parameterless owner function** (`hsp_rls.purge_old_notifications()`: inbox 12 months; requests, Notifications, Deliveries, attempts 90 days), so the application role needs no DELETE on these tables.

## Alternatives
| Option | Why not |
|---|---|
| Spring `@TransactionalEventListener(AFTER_COMMIT)` with in-memory sending | Lost on restart (AC-8.4); two servers cannot share work |
| Redis or a message broker | New infrastructure; PostgreSQL `SKIP LOCKED` is enough for the volumes (6,000 Recipients per bill run) |
| Expo push service | A third party between HSP and FCM/APNs that also sees message texts; two-step receipts for errors; the stack names FCM |
| FCM for iOS through the Firebase iOS SDK (`@react-native-firebase/messaging`) | A second native SDK and config files in every build only to wrap APNs; APNs needs the Apple key anyway |
| Types as a Java enum in F-010 | Every later feature would edit F-010 code (C-11) |
| F-010 computes tenant amounts itself | A second copy of the visibility rules: the F-005 SEC-1 mistake waiting to happen |
| Templates in `messages.properties` / `MessageFormat` | Error texts and messages mixed; `MessageFormat` quoting rules break texts with `'` |
| Retry an interrupted send | Can send twice (providers have no idempotency key); the Inbox item already informs the person |

## Consequences
- One extra insert in each causing transaction (one JDBC batch of 2,000 rows in a bill run, about 0.3 s).
- Messages arrive within seconds (worker poll 5 s, woken after commit on the same server).
- Two push providers to configure on a real server (FCM for Android, APNs for iOS); without one, those Deliveries are `Skipped NOT_SET_UP`. Real push is proven only by DC-10 (B-007).
- Hindi and Marathi Templates are used only once approved (`hsp.notification.approved-languages`, F-010 Q11). *Remark of 2026-12-27 (F-025 AC-3.8, Q19):* that switch is per language and covers the texts approved with F-010. Texts that are not approved yet live in a bundle of their own, named in `hsp.notification.unapproved-bundles` (today `notifications-f025`); a type or text of such a bundle goes out in English until the product owner approves it.
- New rows in `DIRECT_SQL_ALLOWED` (`NotificationStore`, `DeviceStore`), four narrow functions (ADR-012 amendment), five permissions.
- Later: F-014 adds action buttons (a column and an SPI); F-025 / B-001 add `ChannelSender`s for SMS and WhatsApp; scheduled sends use `notBefore`, already built.

## Amended 2026-12-24 (F-008 design, architect)
Design: `docs/features/F-008-notices-news/02-design.md` (D-1, D-2, D-3, section 2.2). The first feature outside money and expenses uses the service. Three small additions to `com.hsp.notification.api`; the decision above stands.
1. **"Everybody who may read a notice" needs no new Recipient rule kind.** F-010 planned a kind `AllResidents` for F-008. Instead the request uses `RecipientRule.societyRoles` with all roles, and the owning feature's `NotificationAudience` keeps the people its own visibility rule allows (decision 4: the owning feature decides). `RecipientRule` stays sealed with three kinds and `RequestCodec` is unchanged. A later audience of a part of the society (a wing, owners only) is the place for a new kind.
2. **`NotificationSourceGate` (new SPI).** A feature may say, for its Source kinds, which Sources are closed (a withdrawn or expired notice; later a closed complaint, a cancelled event). `DeliveryWorker` asks once per claimed batch, next to the link check, and a Delivery of a closed Source is `SKIPPED` with the new reason `SOURCE_CLOSED` ("No longer available"), whether it was Queued, Held for the quiet hours or waiting for a retry. A Source kind without a gate bean is never asked: every existing type behaves as before. `ClaimedDelivery` carries the Source kind and id (two more columns of the claim query). The Inbox item is not changed or removed (F-010 has no way to take an Inbox item back; "Open" answers "no longer available" through `NotificationSourceAccess`).
3. **`NotificationReadState.markRead(memberId, source)`.** Opening the Source itself (the notice) marks that person's Inbox items of the Source Read. `counts(source)` stays, but F-008 does not use it for read receipts: an Inbox item is not a reading of the notice (people who joined later have none, items are removed after 12 months, reading the item is not opening the notice). Read receipts are F-008's own table.

Quiet hours, the personal switches, the push limit and the meaning of Urgent are unchanged; `NOTICE_URGENT` is the first type with `Priority.URGENT` outside the tests.

## Amended 2026-12-25 (F-009 design, architect)
Design: `docs/features/F-009-complaints/02-design.md` (D-3, section 2.2). A complaint is private to the person who raised it and to the handlers, so "is the Source closed" (amendment of 2026-12-24, point 2) is not enough: a push that waits (held for the quiet hours, queued, waiting for a retry) must not go to a person who may no longer see that complaint, and a reminder must not go out when its reason is gone (F-009 AC-14.9, AC-13.12; backlog B-064).

**Decision: the Source gate may answer per waiting Delivery. One default method; every existing gate and every Source kind without a gate behaves exactly as before.**
1. `NotificationSourceGate` gets
   `default Set<Waiting> closedFor(String sourceKind, Collection<Waiting> waiting)` with `record Waiting(UUID sourceId, UUID memberId, String type, String requestKey)`.
   The default answers with every `Waiting` whose Source is in `closed(sourceKind, ids)`. So `NoticeSourceGate` is not touched and answers as today (B-064 stays accepted for notices: a notice is not private).
2. `SourceChecks.round` asks `closedFor` once per claimed batch and Source kind (not once per Delivery) and keeps the answer per Delivery. A closed Delivery is `SKIPPED` with the existing reason `SOURCE_CLOSED` ("No longer available"). A gate that throws still means "not now, try again", as before.
3. `ClaimedDelivery` gets `requestKey` (one more join to `notification_request` in the two claim queries). `memberId`, `type`, `sourceKind` and `sourceId` are there already.
4. A feature that overrides `closedFor` decides with its own visibility rule, for each person, at that moment. F-009: `ComplaintSourceGate` asks `ComplaintVisibility` for each recipient and, for the reminders, whether the reminder named by the request key is still due.

Cost: one query of the feature per claimed batch and kind (for complaints three small reads for a batch of up to 50 Deliveries). No migration. No change of quiet hours, switches, limits, the Inbox item or "Open".

| Alternative | Why not |
|---|---|
| A second SPI next to the gate | Two hooks for the same moment and the same reason code; every later private Source (visitor, booking) would have to know both |
| Make the Category relation-bound and give the request the flat (`LinkChecks`) | Covers the raiser of a flat complaint only: not a handler who lost the role, not a common-area complaint, not a reminder whose reason is gone. And a flat on the request hides the Inbox item from every handler who does not live in that flat (`InboxItemRepository.VISIBLE`) |
| Check when the push is made and not again | That is the gap of B-064 |
| Give the gate the whole `ClaimedDelivery` | Opens title, body and internal ids of F-010 to every feature; four values are enough |

## Amended 2026-12-27 (F-025 design, architect)
Design: `docs/features/F-025-login-codes-by-email/02-design.md` (D-1, D-4, D-6, sections 5.3, 5.6, 5.7). The decision above stands. Four additions.

**1. Login codes are sent by the e-mail channel code, but they are not Notifications.** `EmailLoginCodeSender` (package `com.hsp.notification.email`) implements the port `LoginCodeSender` of `auth` (ADR-006). It uses the same building blocks as `EmailSender` (`TemplateCatalogue.text`, `EmailComposer`, `EmailErrors`, the extracted `SmtpMail`, `MailBudget`) and writes **nothing**: no request, no Notification, no Delivery, no attempt, no Inbox item, no line in the notification log, no copy. It reads no preference, no quiet hours and no society switch. Reasons: a Recipient must be Active in a bound society (an invited person could never log in); a Delivery row would show an admin when each person asked for a code; the work must run after the answer of `/auth/otp` in any case. The sentence "F-025 / B-001 add `ChannelSender`s for SMS and WhatsApp" under Consequences now reads "F-026 / B-001". *Remark of 2026-12-27 (F-025 design clarification; the decision is unchanged):* the sender itself does not call `MailBudget`. The places are taken before the code is armed, through a second port of `auth`, `LoginCodePlaces`, implemented in the same package by `MailLoginCodePlaces` on `MailBudget.takeForLoginCode`; `auth` still uses no class of `com.hsp.notification`.

**2. Mail classes replace the one daily cap (decision 5, AC-18.6 of F-010; backlog B-045).** Every e-mail belongs to one class: `LOGIN` (login codes), `ACCOUNT` (confirmation and change codes, "address changed", the test message, the operator's check mail), `OTHER` (everything else; the default of a type). Each class has its own daily limit (1,000 / 200 / 2,000; settings) in the table `mail_daily_count`; `LOGIN` and `OTHER` also have a share per society (limit ÷ active societies, at least 200, at most the limit). A place is taken in one short transaction just before the mail is handed over; a class never uses a place of another. A target address (keyed MAC) gets at most 10 login codes and 3 proof codes an hour, whoever asks. `NotificationTypeDefinition` gets `mailClass()`; the Delivery reasons are `DAILY_EMAIL_LIMIT` and the new `SOCIETY_EMAIL_LIMIT`. `email_daily_count` is no longer written.

**3. An address that exists only in memory (extends decision 8).** `NotificationRequest.toAddress(...)` is accepted only by `requestNow` and only for a type built with `addressFromRequest()`. The dispatcher carries it like a secret Value and the e-mail sender uses it instead of the person's address; the Delivery stores only the masked form. Such a Delivery is finished by the dispatcher and never queued for the worker. Use: the code to a **new** address before it is the person's address, and the message "your login address was changed" to the **old** address after it was replaced.

**4. Account types for people who are not Active (narrows decision 4 for four types).** A type built with `anyStatus()` also reaches an Invited or Deactivated person. Only e-mail-only account types may use it: the two change codes and the two "address changed" mails. Every other type keeps "only Active persons".

`EmailConfirmationService` becomes the implementation of `com.hsp.notification.api.AddressProofs` ("prove this address": purposes `CONFIRM`, `CHANGE_CURRENT`, `CHANGE_NEW`, each with its own domain in the code MAC). The module `account` contributes the types `EMAIL_CHANGE_CODE_CURRENT`, `EMAIL_CHANGE_CODE_NEW`, `LOGIN_EMAIL_CHANGED_OLD`, `LOGIN_EMAIL_CHANGED_NEW`, `LOGIN_EMAIL_CHANGED` (Inbox) and `COMMITTEE_LOGIN_CHANGED` (Inbox and push for the other Society Admins), with Templates in en, hi, mr.

| Alternative | Why not |
|---|---|
| Login codes as a Notification type with `requestNow` | See point 1; and the Delivery would have to be hidden from the log by a special rule |
| A second, independent mail sender in `auth` | Two copies of composing, error mapping, limits and Templates |
| Store the old address in the Delivery | A full address in a table that F-010 keeps free of addresses (AC-8.7, AC-18.3) |
| One counter with reserved parts | A reservation is a second counter in disguise; three rows are simpler to read and to test |

## Amended 2026-12-28 (Phase 1 fix round, architect): mail classes, held mail, bounded dispatcher, Template variants
Design: `docs/phases/P1-core/02-design.md` (A-6, A-8, A-10, A-12, A-14). Defaults applied, not approved: D-7, D-10, D-27, D-29.
1. **Two more mail classes.** `CHANGED`: the message to the old mailbox about a changed login address, 40 a day, taken out of the account mails (now 160). `OPERATOR`: warnings to the operator, 20 a day, sent outside the Notification service. A class never uses a place of another. `ACCOUNT` and `CHANGED` now have a share for each society, with the formula of the other classes.
2. **Held mail.** When `CHANGED` has no place, the message is not skipped: the Delivery waits with the reason `HELD_FOR_NEXT_DAY`, and the old address is kept in `held_mail` until the send, at most 3 days. This is the one case in which an address from a request is stored.
3. **A place inside the request.** The code of an address change takes its mail place in the request, all or none, so the person is told at once when none is left.
4. **The dispatcher is bounded:** 4 threads and 200 waiting sends for each server. A full queue refuses the action with 503 before anything is stored. Login codes keep their own queues (amendment of 2026-12-27).
5. **Template variants.** A Template may have variants: `<key>.one` is used when the type names a count (`pluralBy`) and the count is 1; `<key>.unnamed` when the request says that the mail must not name the person (an address that is not confirmed). Without the variant the base text is used. The catalogue refuses an `unnamed` text that uses `{name}`.

**As built (developer, 2026-12-28, V38), for the review at gate G-2:**
- `HELD_FOR_NEXT_DAY` stands on the attempt and the Delivery waits; the attempts of a held message are not used up. While the message waits, its address is in `held_mail` only.
- **Never lost:** the message is held in the transaction that gives its Delivery back. **Never sent twice:** the worker takes a held Delivery with the lease of every other one, and deletes the row together with the result; a send whose result is not known (the server stopped during it) ends as `INTERRUPTED`, as for every e-mail, and is not repeated.
- The unnamed texts are in a bundle of their own, `notifications-p1`, with the English ones, because `notifications-f025` waits for an approval of its own. While one text of a mail is a draft the whole mail is English. A request that names nobody is only possible for types that are expanded at once.
- The start check refuses a type that may go to an unconfirmed address and whose text for it uses `{name}`, in every language.

## Ratified and amended 2026-12-28 (architect, before gate G-2 of the P1 fix round)
Design: `docs/phases/P1-core/02-design.md` sections 14.3 and 14.5. Default applied and **not approved**: D-40 (it changes D-27).

**Ratified as built (the note "As built" above):** `HELD_FOR_NEXT_DAY` stands on the attempt and the Delivery stays Queued; `notifications-p1` is a bundle of its own with its English texts, and a mail with one draft text is English as a whole; the server definition passes `HSP_NOTIFICATION_UNAPPROVED_BUNDLES` on, and without the variable both bundles count as unapproved. **Rule:** a text that can go out as a mail and is a draft stands in an unapproved bundle in all three languages; a key stands in one bundle only.

**6. Store first: the message to a former mailbox does not depend on the memory of a server (B-112; changes point 2; built 2026-12-28, task T-6.7).** The address of a message of the class `CHANGED` is written to `held_mail` in the transaction of the change, for every such message, and deleted in the transaction that records the result of the send. The worker sends it with its lease, the way it sends a held message; the dispatcher makes no try from memory for this class. The 3 days stay the longest time, and `held_mail` stays the one place where an address from a request is stored. Before this rule a server that stopped between the change and the first try lost the message (Low: nobody outside can choose the moment, but every new version stops the server).

| Alternative | Why not |
|---|---|
| Accept it and name it | D-7 promises the former mailbox "always", and it is the one message a person gets when somebody else changed his login address |
| The server waits at a stop until the dispatcher has sent everything | Helps for an ordinary stop only, not when the process ends at once |
| Store the address of every mail with an address from a request | The codes of a change need no such care: a lost code is asked for again. Only this message cannot be asked for |

**As built (developer, 2026-12-28, B-112), for the review at gate G-2:** after the commit a thread of the dispatcher asks the worker for this one Delivery (`DeliveryWorker.sendIfDue`, the way of the test message), so nobody waits for the next round and nothing is in memory only. The tries are those of every e-mail of the worker: 4, after 1, 5 and 30 minutes; before it were 3 within 25 seconds. Each try takes a place of the day. A worker that is stopping and cannot start a send any more gives the Delivery back to the queue (for every Channel).

**What stays:** a send whose result is not known ends as `INTERRUPTED` and is not repeated, as for every e-mail. At that one point "never twice" comes before "never lost".

## Amended 2026-12-28 (architect, after gate G-2 of the P1 fix round): the place of a message, its tries, the stop
Design: `docs/phases/P1-core/02-design.md` section 15. Gate G-2 passed; its findings SEC-G2-1 (Medium), BUG-4 and BUG-5 (Minor) are repaired before the gate closes (backlog B-113 to B-115). Defaults applied and **not approved**: D-41 (it changes D-7 and D-27), D-42, D-43. Not built yet when this note was written; **built 2026-12-29** (T-6.8 to T-6.10, `docs/phases/P1-core/03-dev-notes.md`, "Repairs after gate G-2").

**7. The place of a message to a former mailbox is taken with the change (B-113; changes points 2 and 3).** Before: the place was taken at the send, and a message without one waited for the next day, 3 days at most. A message that waited had no right before a newer one, so it could end without a mail. Now: the transaction that changes a login address takes the place, on the earliest of today and the next two days (India) that has one for the installation and for the share of the society; the Delivery waits for 00:05 of that day. With no place on the three days the change is refused and nothing is changed, the way point 3 refuses the code of a change. The sender takes no place for this class. The operator's command takes no place and is never refused for one: it is the way back for a person whose address was changed against his will. The 40 a day, the share of at least 5 and the 3 days stay.

| Alternative | Why not |
|---|---|
| The oldest waiting message first | A newer change no longer passes an older message, but changes made before it still fill the line, and a message at its end waits longer than 3 days |
| A limit on how often the address of one person can be changed | The next person has a limit of his own |
| The first message of a person is not counted | Every person has a first one, so the day has no limit any more; these mails go to an address that somebody typed |
| A few places kept for messages that wait | They fill up the same way, a day later |
| A place of today only, and no waiting at all | Simpler still, but a society with more changes on one day than its share would be refused although the next day is free |

**What stays possible (Low, accepted):** a Society Admin can use up the places of his own society, and then its people cannot change their login address until the next day. Every such change is recorded, counts in his actions and tells a former mailbox; the operator's way stays open; another society is not touched.

**8. A place belongs to a message, not to a try; a message to a former mailbox is tried for 3 days (B-114).** For every e-mail of the worker the place is taken at the first try; a later try of the same Delivery takes none. The application still cannot lower a counter. A Delivery with a stored address is tried at once, after 1, 5 and 30 minutes and after 2, 6, 12, 24 and 24 hours, 9 tries at most (`ck_delivery_attempts` allows 10), and never after the change is 3 days old; then it is Failed with the reason of the last try. So the two ends of before (3 days without a place, about 36 minutes without a mail server) are one. Every other e-mail keeps its 4 tries. The note "Each try takes a place of the day" of the amendment above is replaced by this point.

**9. An ordinary stop is ordered (B-115).** After the web server has ended its requests and before any bean is destroyed: no new message is taken; a claimed message whose call has not started goes back to the queue; a running call is waited for, 15 seconds in all (`hsp.notification.stop-wait`), and its result is recorded; what runs longer is ended and stays `INTERRUPTED`. The worker, its pool and the dispatcher share this one stop. Rule for later code: a thread that sends for others joins it.

**What stays, unchanged:** a send whose result is not known ends as `INTERRUPTED` and is not repeated. "Never twice" comes before "never lost". After points 7 to 9 that is the case only when the process is ended at once, when the mail server gives no answer within the 15 seconds of a stop, or when the database cannot be reached for the result.

## Amended 2026-12-30 (P1 fix round, batch 8, B-044, developer): stored push tokens
Design: `docs/phases/P1-core/02-design.md` 5.7, A-13; default D-13, not approved.
- The token of a phone is stored encrypted (AES-256-GCM, `DataCipher`); the key is in the environment of the application only, its number stands beside each value (V40). It is found by its keyed hash, as before.
- The application encrypts the rows from before V40 itself, at its start and once an hour. The migration has no key.
- A token that cannot be read is never deleted: the push is skipped with `NOT_SET_UP`, the log names the number of the key. A wrong key under the number of stored tokens refuses the start.
- The change of the key: README, "The data key", and the command `rekey-data`.
