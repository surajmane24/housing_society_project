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
- Hindi and Marathi Templates are used only once approved (`hsp.notification.approved-languages`, F-010 Q11).
- New rows in `DIRECT_SQL_ALLOWED` (`NotificationStore`, `DeviceStore`), four narrow functions (ADR-012 amendment), five permissions.
- Later: F-014 adds action buttons (a column and an SPI); F-025 / B-001 add `ChannelSender`s for SMS and WhatsApp; scheduled sends use `notBefore`, already built.
