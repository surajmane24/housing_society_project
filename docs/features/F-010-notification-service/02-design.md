# F-010 Notification service: Technical design
**Author:** architect · **Date:** 2026-12-21 · **Version:** 1 · **Based on:** `01-requirements.md` v1 (19 stories, **120 ACs**; Q1 to Q20 answered "defaults OK" by the product owner, 2026-12-21) · **Branch:** `feature/F-010-notification-service` (PR #20 is merged and `housing_society_1` is merged into this branch at `f2999bf`: the branch is **no longer stacked**; it branches from `housing_society_1` like any other feature)

**Inputs:** `01-requirements.md`, F-005 `01-requirements.md` US-15 to US-17 and `06-manager-review.md` ruling 2, ADR-005, 007, 011, 012, 013, 015, `ARCHITECTURE.md`, `FEATURE_REGISTRY.md`, the code (`backend`, `packages/shared`, `web`, `mobile`). **New decision:** ADR-016 (notification service). **Amended:** ADR-007 (lists), ADR-012 (four narrow functions). **SQL, ready to copy and checked on PostgreSQL 16.16:** `design-sql/V18__notifications.sql`.

**Where to start reading**
| You are | Read |
|---|---|
| Developer | Section 9 (tasks, order, traps) first, then 0 to 8 |
| Any later feature that sends a message | Sections 0.2 (names), 2.3 (recipe), 3.1 |
| Tester | Section 10, then 3, 5 and 14 |
| Security tester | Section 11, then 3 and 7 |
| Manager | Sections 12 and 13 |

---

## 0. Decisions
### 0.1 Answers to D-1 to D-20 (requirements 13.2)
| ID | Decision (one line) | Where |
|---|---|---|
| D-1 | One entry point `NotificationService.request(NotificationRequest)` (plus `requestAll`, `requestNow`) in `com.hsp.notification.api`; it must run **inside the caller's transaction** (`Propagation.MANDATORY`) and writes one **outbox row** `notification_request` (`INSERT … ON CONFLICT DO NOTHING`); an after-commit hook only wakes the worker | 5.2 |
| D-2 | PostgreSQL only: workers claim rows with `FOR UPDATE SKIP LOCKED` in short transactions, a lease column `claimed_until`, `next_attempt_at` for Held and retries; one narrow function lists the societies with work; each society is processed with `SocietyContext.runAs` outside a transaction | 5.3, 5.4 |
| D-3 | 8 society tables + 1 technical table + 1 person column (section 4); indexes for inbox list, unread count, log, due deliveries, push-per-hour; retention by one parameterless narrow function `hsp_rls.purge_old_notifications()` | 4 |
| D-4 | Templates in a backend bundle `notifications*.properties` (en, hi, mr), not in code; the dues reminder lines carry the **same keys and texts** as F-005 `reminder.*`, guarded by a shared fixture `test-fixtures/reminder-text.json` that both `buildReminderText` (Vitest) and `DuesReminderText` (JUnit) must reproduce, plus a key-and-text parity test; server ₹ and dates through `InrFormat` and a new `DateText` (same output as `formatInr` / `formatDateOnly`, shared fixture `format-cases.json`) | 5.5 |
| D-5 | Values are **neutralised, never refused** at render time by `SafeMessageText` (new `TextRules.neutralise`, same Devanagari joiner rule); line breaks only in Placeholders marked multi-line and only in inbox and e-mail bodies; HTML escaped in the e-mail HTML part; subject and From name one line; push title 65 / body 240 code points cut at a word end with "…" | 5.5 |
| D-6 | Native push tokens (`expo-notifications` `getDevicePushTokenAsync`): **Android through FCM HTTP v1** (the token is an FCM token), **iOS through APNs** (the native iOS token is an APNs token, which FCM cannot address; ADR-016). No Expo push service. Stand-in `RecordingPushSender` in local, test, dev and CI. Real phones need an EAS development build (Q13, DC-10) | 5.7, 6.3 |
| D-7 | `EmailSender` on the existing `JavaMailSender` (Mailpit locally): multipart text + simple HTML, From `"<Society> via HSP" <no-reply address of the server>`, no Reply-To of a person, footer with the plain web address; strict profiles refuse the mail catcher (`NotificationChannelGuard`, the `LoginCodeSenderGuard` pattern); daily cap in the technical table `email_daily_count` (atomic upsert) | 5.6 |
| D-8 | Recipient rules are a small sealed set resolved by F-010 (`Persons`, `FlatResidents`, `SocietyRoles`; later kinds are new records + one resolver bean each). Recipient-specific Values (tenant amounts) are computed by the **owning feature** through the SPI `NotificationAudience`, at processing time, with the feature's own visibility code (`BillingVisibility`, `MyDuesService`) | 5.2, 5.8 |
| D-9 | Types and Categories are **definitions contributed as beans** by the owning module (`NotificationTypeDefinition`, `NotificationCategory`), collected by `NotificationCatalogue` and checked at start; Priority and "mandatory" are fields of them. A later feature adds a type without touching F-010 code paths (recipe 2.3) | 2.3, 5.1 |
| D-10 | Unique rule `(society_id, type, request_key)`; the key never repeats the type: `bill:<billId>`, `payment:<paymentId>`, `flat:<flatId>:<yyyy-MM-dd>`, `flat:<flatId>:<formKey>`, `month:<yyyy-MM>:<yyyy-MM-dd>`, `confirmation:<id>`, `test:<uuid>`; pattern `^[A-Za-z0-9:._-]{1,120}$` | 3.6 |
| D-11 | Limits are counted from the rows F-010 already writes (no counter tables), each check under a transaction advisory lock: codes from `email_confirmation`, tests and reminders from `notification_request`, pushes per hour from `delivery` (`ix_delivery_push_hour`); the daily e-mail cap in `email_daily_count`; refusals are 429 `RATE_LIMITED` with `retryAt` | 5.9 |
| D-12 | `DuesReminderJob` in `com.hsp.billing.service`, `@Scheduled` 10:00 IST, the `BillingAutoRunJob` pattern (narrow function lists societies, `runAs` per society, one failing society never stops the next, off in tests); once per day by the request keys `flat:<id>:<date>` / `bill:<id>`, so a second run the same day writes nothing | 8.2 |
| D-13 | Unread count by **polling**: TanStack `refetchInterval` 60 s + `refetchOnWindowFocus` (web), AppState "active" (phone). No server push to the web. F-008 gets `NotificationReadState.counts(sourceKind, sourceId)` (read/unread counts, no texts) now | 3.1, 5.10 |
| D-14 | "Open" = Source `(kind, id)`; the server answers `available` per Inbox item through the SPI `NotificationSourceAccess` (billing implements BILL, PAYMENT, FLAT_DUES, BILL_RUN with `BillingVisibility`); shared `notificationTarget(source)` maps to the same path on web and phone; items of a flat the person has no current link to are left out of every inbox query (BR-17) | 3.1, 6.1 |
| D-15 | New permissions `NOTIFICATIONS_OWN` (all six roles), `NOTIFICATION_SETTINGS_MANAGE`, `NOTIFICATION_LOG_VIEW`, `DUES_REMIND` (Society Admin, Treasurer), `NOTIFICATION_LOG_VIEW_ALL` (Society Admin only); without `_ALL` the log is filtered to the categories `BILLS_PAYMENTS` and `COMMITTEE_ALERTS` | 7.1 |
| D-16 | One request **per bill**, written in the run's transaction by one JDBC batch (`requestAll`, about 0.3 s for 2,000 rows against a 13 s run); expansion happens after commit in batches of 50 requests per transaction | 5.3, 8.1 |
| D-17 | The code: `HmacHasher` over row id + code, 15 min, 5 wrong tries, 3 per hour (the `LoginCodeStore` pattern), stored in `email_confirmation`; "confirmed" is `person.email_confirmed_at` (platform table: one address per person), cleared by `Person.setEmail` when the address changes | 5.11 |
| D-18 | `device_registration` keyed by installation id, tied to the login **session** (`ON DELETE CASCADE` from `login_session`, and the new `SessionsEnded` event deletes at once on logout / logout-all / deactivation); same token for another person or society is released; at most 10 per person (oldest removed); the phone registers after login and after the permission prompt, and again on token refresh | 5.7, 6.3 |
| D-19 | Contract room: `Channel` has `SMS`, `WHATSAPP` (no sender → `Skipped NOT_SET_UP`); Template can carry an external template id (`…sms.templateId`) for DLT/WhatsApp; `Priority.URGENT` built and tested with a test-only type; `notBefore` built and tested; new Recipient rule kinds = new record + resolver bean; action buttons: F-014 adds a column and an SPI (named in 2.3, not built) | 2.2, 2.3 |
| D-20 | **ADR-016** "Notification service: outbox in PostgreSQL, contributed types, per-recipient values from the owning feature, native push (FCM + APNs)" | `docs/decisions/ADR-016-notification-service.md` |

### 0.2 Name mapping (glossary name → code). Every later feature uses these names.
| Glossary name (requirements 0) | Java (package `com.hsp.notification…` unless noted) | Table / column | API (`/api/v1`) | TS type / name (`packages/shared`) |
|---|---|---|---|---|
| Notification request | `api.NotificationRequest` (what a feature builds); stored row `entity.NotificationRequestRecord` | `notification_request` | — (internal) | — |
| Notification type | `api.NotificationTypeDefinition` (code + Category + Priority + Channels + audience); codes as `String` constants in the owning module (`BillingNotificationTypes.DUES_REMINDER`) | column `type` | field `type` | `NotificationTypeCode` (string) + labels `notificationType.<CODE>` |
| type catalogue | `service.NotificationCatalogue` | — | — | `NOTIFICATION_TYPES` (constants, labels only) |
| Category | `api.NotificationCategory` (record: code, mandatory, defaultOn, shownTo) | column `category` | `category` | `NotificationCategoryCode`; labels `notificationCategory.<CODE>` |
| Priority | `api.Priority` enum `NORMAL`, `URGENT` | `priority` | `priority` | `'NORMAL' \| 'URGENT'` |
| Channel | `api.Channel` enum `IN_APP`, `PUSH`, `EMAIL`, `SMS`, `WHATSAPP` | `delivery.channel`, `notification_preference.channel` | `channel` | `Channel` |
| Template | `template.Template`, `template.TemplateCatalogue` (bundle `notifications*.properties`) | — | — | — |
| Placeholder / Value | `api.Value` (sealed: `text`, `multiLineText`, `money`, `date`, `month`, `label`, `secret`, `omit`); Placeholder = a `{name}` in a Template | `notification_request.placeholder_values` (jsonb) | — | — |
| Safe message text | `template.SafeMessageText` (uses `common.text.TextRules.neutralise`) | — | — | — (fixture `test-fixtures/safe-text.json`) |
| Source | `api.Source` (record `kind`, `id`); kinds `api.SourceKinds` (`BILL`, `PAYMENT`, `FLAT_DUES`, `BILL_RUN`) | `source_kind`, `source_id` | `source { kind, id, available }` | `NotificationSource`, `notificationTarget()` |
| Recipient rule | `api.RecipientRule` (sealed: `Persons`, `FlatResidents`, `SocietyRoles`) | `notification_request.recipient_rule` (jsonb, `kind`) | — | — |
| Recipient | `api.Recipient` (member, person, name, language, e-mail state, Values) | `recipient_member_id` | — | — |
| Notification | `entity.Notification` | `notification` | `GET /notifications` (log) | `NotificationLogItem`, `NotificationLogDetails` |
| Inbox item | `entity.InboxItem` | `inbox_item` | `/me/inbox-items` | `InboxItem`, `InboxItemDetails` |
| Delivery | `entity.Delivery` | `delivery` | in log rows: `deliveries[]` | `DeliveryView` |
| Delivery attempt | `entity.DeliveryAttempt` | `delivery_attempt` | in log detail: `attempts[]` | `DeliveryAttemptView` |
| Delivery status (+ reason) | `api.DeliveryStatus` `QUEUED`, `HELD`, `SENT`, `FAILED`, `SKIPPED`; `api.DeliveryReason` (fixed list, 3.5) | `delivery.status`, `delivery.reason` | `status`, `reason` | `DeliveryStatus`, `DeliveryReason`; labels `deliveryStatus.*`, `deliveryReason.*` |
| Preference | `entity.Preference` | `notification_preference` | `/me/notification-settings` (`preferences[]`) | `MyNotificationSettings`, `PreferenceView` |
| Society notification settings | `entity.SocietyNotificationSettings`, `service.SocietyNotificationSettingsService` | `society_notification_settings` | `/notification-settings` | `SocietyNotificationSettings` |
| Device registration | `device.DeviceRegistration` (record, no entity), `device.DeviceStore` | `device_registration` | `/me/devices/{installationId}` | `DeviceRegistrationRequest` |
| Quiet hours | `delivery.QuietHours` | — | — | — |
| Dues reminder | `com.hsp.billing.service.DuesReminderService`, `DuesReminderJob`, `DuesReminderText`; types `DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE` | — | `/flat-accounts/{flatId}/reminder`, `/dues/reminders` | `FlatReminderPreview`, `BulkReminderPreview` |
| Committee | `common.security.Role.COMMITTEE` (new constant set: `SOCIETY_ADMIN`, `TREASURER`, `COMMITTEE_MEMBER`) | — | — | `COMMITTEE_ROLES` |
| E-mail confirmation (5.6) | `email.EmailConfirmationService`, `entity.EmailConfirmation`; `Person.emailConfirmedAt` | `email_confirmation`, `person.email_confirmed_at` | `/me/email-confirmation`, `/me/email-confirmation/verify` | `MeDto.emailConfirmed` |

Category codes: `BILLS_PAYMENTS` ("Bills & payments"), `COMMITTEE_ALERTS` ("Committee alerts"), `ACCOUNT` ("Account", mandatory). Later features add theirs (`NOTICES`, `COMPLAINTS`, `VISITORS`, `EMERGENCY` mandatory, any promotional category `defaultOn = false`, BR-19).

### 0.3 Constraints C-1 to C-13 (requirements 13.1): how the design keeps them
| ID | How |
|---|---|
| C-1 | Every F-010 row has `society_id`, RLS policy and grants in V18 (8 society tables), `RlsInventoryIT` lines (9.3 T-A1); workers and jobs: narrow function → `runAs` per society outside a transaction (ADR-012 rules 2, 3) |
| C-2 | Section 7.1; five new permissions in `RolePermissions`; every own endpoint takes the member from the session, never from the request |
| C-3 | Money Recipients and amounts only through `BillingNotificationAudience`, which calls `BillingVisibility` and the extracted `MyDuesService.flatDues(link)` (the same method "My dues & payments" uses). Every refinement (13.1) checked against 4a, BR-5, BR-6 in 13.1's last column |
| C-4 | Outbox row in the caller's transaction (AC-1.2), `ON CONFLICT DO NOTHING` on `(society, type, request_key)` (AC-1.3), `ux_notification_recipient` (one per Recipient), `SKIP LOCKED` claims and leases (two servers), at-most-once for an interrupted send (R-1) |
| C-5 | 10 s connect + read limit per provider call; all sending on the worker's own threads, never in the request thread except the test message (US-12, by design) |
| C-6 | `QuietHours`, Priority, limits of 5.9 |
| C-7 | `AuditAction` + `DUES_REMINDER_SENT`, `NOTIFICATION_SETTINGS_CHANGED`, `EMAIL_CONFIRMED`; log lines carry type, Source id, society id, reason codes only (7.4) |
| C-8 | Push token only in `device_registration.push_token`, never in an answer, a log or an attempt row; code only as HMAC; addresses masked in the log; tenant Values from the audience only |
| C-9 | SMTP, FCM and APNs settings only from the environment (section 8.4); `NotificationChannelGuard` refuses the mail catcher and the recording push sender in strict profiles |
| C-10 | CI and local: Mailpit + `RecordingPushSender`; no new CI secret |
| C-11 | Contributed definitions, sealed rules + resolver beans, `ChannelSender` per Channel (recipe 2.3) |
| C-12 | **No longer applies:** PR #20 merged; the branch contains `origin/housing_society_1` (`f2999bf`). Normal rule 7 of CLAUDE.md 3a from now on |
| C-13 | Values carry `BigDecimal` and dates; Templates only format them (`InrFormat`, `DateText`) |

---

## 1. Reuse plan (reuse-check run on registry and code, 2026-12-21)
| Need | Existing component (verified in code) | Decision | Reason / note |
|---|---|---|---|
| Send e-mail | `JavaMailSender` (`spring-boot-starter-mail` in `pom.xml`), Mailpit in `compose.yaml`, `spring.mail.*` in `application-local/test/dev.yml` | **Reuse** | New `EmailSender` (MIME text + HTML); `MailCatcherLoginCodeSender` stays for login codes (Q17) |
| Strict profile refuses a test sender | `LoginCodeSenderGuard` + `StartupSettingsGuard.isStrict` | **Reuse pattern** | `NotificationChannelGuard` (same `SmartInitializingSingleton` shape, same `hsp.command` exception) |
| Stand-in sender | `RecordingLoginCodeSender` (src/test, delay and failure switches) | **Reuse pattern** | `RecordingPushSender` in **src/main** (needed in local and dev too), active only by property; `RecordingEmailSender` in src/test for unit-speed ITs |
| Run after commit on another thread | `LoginCodeDispatcher` (bounded pool, discard on full, sync in tests) | **Reuse pattern** | `NotificationDispatcher` (same shape; `hsp.notification.async=false` in tests) |
| Safe text (O-S2) | `TextRules.isSafe`, `replaceUnsafe`, Devanagari joiner rule; `test-fixtures/safe-text.json`; `TextRulesTest` reads it | **Extend** | New `TextRules.neutralise(text, allowLineBreaks)` returns the text without refused characters (not `?`) and whether it changed; same `isRefused` and joiner code, no copy |
| Who may see bills, payments, dues | `BillingVisibility` (`links`, `perFlat`, `canSeeBill`, `canSeePayment`, `credits`), `FlatBillingFacts.billViewerLinks` | **Reuse** | Audience and Source access call them; nothing re-implemented |
| Resident's dues figures | `MyDuesService.dues(caller)` (per link: visible rows, total, overdue, oldest) | **Extend** | Extract the per-link body into `MyDuesService.flatDues(BillViewerLink, LocalDate today)`; `dues(caller)` calls it. Requirements name "`DuesService`": no such class exists; the dues list is `DuesListService`, the resident view `MyDuesService` (registry row "DuesService" is out of date, fixed in T-END) |
| Committee dues of a flat | `FlatAccountService.get(flatId)` | **Reuse** | English preview text of S-40 (committee figures) and "Last reminder" field |
| Dues list filters | `DuesListService.list(view, wingId, overdueOnly, band, search, page)` | **Extend** | Extract the filtering into `flatIds(filters)` for bulk reminders (US-15), list unchanged |
| Reminder wording | `reminder.line1/overdue/oldest/closing` in `packages/shared/i18n/locales/{en,hi,mr}.json`, `buildReminderText` | **Reuse (one source of truth tested)** | Same keys and texts in `notifications*.properties`; fixture `reminder-text.json` checked by both languages (D-4) |
| Server texts in 3 languages + parity test | `I18nConfig`, `messages*.properties`, `I18nTranslationsTest` | **Extend** | Second bundle `notifications`; `I18nTranslationsTest` parameterised over both basenames |
| ₹ and dates on the server | `InrFormat.format`; `DocumentService` constants `dd-MMM-yyyy` | **Reuse / extract** | Move the date and month patterns into `common.time.DateText` (`date`, `dateTime`, `month`); `DocumentService` uses it |
| Daily job per society | `BillingAutoRunJob` + `BillingSocietyStore` + narrow function | **Reuse pattern** | `DuesReminderJob` (billing), `NotificationWorker`, `NotificationCleanupJob` |
| Society rows, RLS, inventory | `BaseEntity`, `SocietyContext`, ADR-012 rules, `RlsInventoryIT.EXPECTED` | **Reuse** | V18 copies the V16/V17 blocks |
| Audit | `AuditLog.record`, `AuditAction` | **Extend** | 3 new actions |
| Code hashing, limits | `HmacHasher.hash`, `constantTimeEquals`; `LoginCodeStore` pattern | **Reuse** | E-mail code |
| Advisory locks | `AdvisoryLock.lock/tryLock` (transaction-level) | **Reuse** | Per-member limits, per-society reminder lock |
| Lists (UI) | web `ListPage`, `DataTable` (`stackOnSmall`, `hideOnSmall`), `FilterBar`, `Pagination`; mobile `ListScreen`, `Filters`, `DetailsList`; shared `useListState` | **Reuse** | Inbox, log |
| Page frame, menu, permission guard | web `AppShell`, `RequirePermission`; mobile `AppScreen`, `RequirePermission`; shared `MENU` / `visibleMenu` | **Extend** | Bell in `AppShell` header; menu entries |
| Profile screens | web and mobile `ProfileScreen`, `ProfileEditForm` | **Extend** | Sections "E-mail", "Notification settings", "Send me a test message" |
| Countdown for "Please wait" | shared `useCountdown` | **Reuse** | Code and test limits |
| Save once | `newRequestKey()` | **Reuse** | Send reminder dialogs |
| Flat account / dues screens | web `FlatAccountScreen`, `DuesListScreen`, `ReminderDialog`; mobile `FlatAccountScreen`, `ReminderPanel` | **Extend** | "Send reminder" next to "Reminder text" |
| Session end | `SessionService.endSession`, `endAllSessions`; `AccessEnded` event pattern | **Extend** | New event `SessionsEnded` (auth) |
| Bill run, payments | `BillRunService.doRun` / `recordFailure`, `PaymentService.record` / `reverse` | **Extend** | One call each to `NotificationService` (section 8.1) |
| Push to phones | none | **New** | `PushSender` (FCM, APNs, recording); no existing code |
| Notification tables and service | none (registry row "_(planned)_ NotificationService") | **New (generic)** | The service every feature uses (BR-1) |

---

## 2. Generic building blocks (developer adds each to `FEATURE_REGISTRY.md`)
### 2.1 What becomes shared
| Block | Package / place | For whom |
|---|---|---|
| `NotificationService` (`request`, `requestAll`, `requestNow`, `preview`, `lastRequest`) + `NotificationRequest` builder | `com.hsp.notification.api` | every feature (BR-1) |
| `NotificationTypeDefinition`, `NotificationCategory`, `Priority`, `Channel`, `Source`, `RecipientRule`, `Value` | `com.hsp.notification.api` | every feature |
| SPIs `NotificationAudience`, `NotificationSourceAccess`, `RecipientRuleResolver`, `ChannelSender` | `com.hsp.notification.api` | owning features; later Channels and rule kinds |
| `NotificationReadState` | `com.hsp.notification.api` | F-008 read receipts |
| `TextRules.neutralise` | `com.hsp.common.text` | any text that goes out of HSP |
| `DateText` | `com.hsp.common.time` | PDFs, messages |
| `Role.COMMITTEE` | `com.hsp.common.security` | recipient rules, menus |
| `NotificationContacts` (port) | `com.hsp.people.service` | F-010 only (persons' language, e-mail state, status) |
| `FlatRecipients` (port) | `com.hsp.flat.service` | F-010 rule `FlatResidents`, later `WingResidents`, `AllResidents`, `OnePerFlat` |
| `api/notifications.ts`, `api/hooks/notifications.ts`, `format/notifications.ts` (`formatInboxTime`, `formatUnreadCount`, `notificationTarget`) | `packages/shared` | web + mobile |
| `NotificationBell`, `InboxScreen`, `InboxItemScreen`, `NotificationSettingsSection`, `EmailConfirmSection` | `web/src/components/notifications`, `mobile/src/components/notifications` | both apps |
| `SendReminderDialog` / `SendReminderSheet` | `web/src/components/payments`, `mobile/src/components/payments` | dues |
| `RecordingPushSender`, `RecordingEmailSender`, `NotificationTestSupport` (`awaitProcessed`, `inboxOf`, `deliveriesOf`) | backend main (recording push) and test | all later feature tests |

### 2.2 The contract (what a feature writes)
```java
// in the feature's own @Transactional method, after its change is saved
notifications.request(NotificationRequest.of(BillingNotificationTypes.PAYMENT_RECORDED)
        .key("payment:" + p.getId())
        .source(Source.of(SourceKinds.PAYMENT, p.getId()))
        .flat(p.getFlatId())
        .recipients(RecipientRule.flatResidents(p.getFlatId(), LinkRelation.OWNER, LinkRelation.TENANT))
        .value("amount", Value.money(p.getAmount()))
        .value("flat", Value.text(p.getFlatLabel()))
        .value("receiptNumber", Value.text(p.getReceiptNumber()))
        .build());
```
- `request` = one request; `requestAll(List)` = many in one JDBC batch (bill runs); `requestNow` = write and expand in the caller's transaction and return the Recipients (used when the request **is** the user's action: dues reminder, test message).
- Optional: `.notBefore(Instant)` (scheduled), `.priority(...)` only if the type allows it, `.requestedBy(memberId)` (for limits and the log).
- `Value.secret(code)` is never stored; only types with `transientValues = true` accept it (5.11).
- Not in F-010 (F-014 adds): action buttons. F-014 adds a nullable `actions jsonb` column to `notification_request` and an SPI `NotificationActionHandler`; nothing else changes.

### 2.3 How a later feature adds a Notification type (recipe)
1. **Definition bean** in the feature's module, for example `com.hsp.complaint.ComplaintNotificationTypes`:
   `@Bean NotificationTypeDefinition complaintRaised() { return NotificationTypeDefinition.of("COMPLAINT_RAISED", Categories.COMPLAINTS).channels(IN_APP, PUSH, EMAIL).placeholders("flat", "category", "number").build(); }`
   A new Category is a `@Bean NotificationCategory` (code, mandatory, `defaultOn`, `shownTo` = which roles see it in settings). Promotional categories must be `defaultOn = false` (BR-19).
2. **Templates** in `backend/src/main/resources/notifications.properties`, `_hi`, `_mr`: `notification.COMPLAINT_RAISED.inApp.title`, `.inApp.body`, `.push.title`, `.push.body`, `.email.subject`, `.email.body`. `NotificationCatalogue` refuses to start when a Channel of a type has no English Template or a Template uses a Placeholder the definition does not list (AC-2.4); `I18nTranslationsTest` keeps hi/mr keys and Placeholders equal (AC-2.6).
3. **Labels** in `packages/shared/i18n/locales/*.json`: `notificationType.COMPLAINT_RAISED`, `notificationCategory.COMPLAINTS` (+ Source kind path in `notificationTarget` if it has an "Open").
4. **Call** `NotificationService.request(...)` in the feature's own transaction with a request key from 3.6.
5. **Recipients:** use an existing rule kind; a new kind (`WingResidents`, `AllResidents`, `OnePerFlat`, `GuardsOnDuty`) is a new record implementing `RecipientRule` + one `@Component RecipientRuleResolver`. Recipient-specific Values or extra filtering: implement `NotificationAudience` for your types. "Open" visibility: implement `NotificationSourceAccess` for your Source kinds.
6. **Tests:** one IT that makes the request and checks `NotificationTestSupport.inboxOf(member)`; the catalogue test covers the Templates.
7. **New Channel** (F-025 SMS, B-001 WhatsApp): a `ChannelSender` bean for `Channel.SMS` / `WHATSAPP`, the Templates `…sms.body` (+ `…sms.templateId` for an approved DLT / WhatsApp template), a Preference column appears by itself (settings list the Channels that have a sender). No change to features.

Nothing in `com.hsp.notification` changes for steps 1 to 6.

---

## 3. API contract
All paths under `/api/v1`, JSON camelCase, money as decimal strings, instants ISO UTC, dates `YYYY-MM-DD` (ARCHITECTURE 3). Every endpoint has `@PreAuthorize`. Lists: `{ items, page, size, totalItems }`, `size` ≤ 100, default 20.

### 3.1 Endpoints
| # | Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|---|
| N1 | GET | `/me/inbox-items` | `NOTIFICATIONS_OWN` | `unreadOnly` (bool), `category`, `page`, `size` | `InboxItemPage { items: InboxItem[], page, size, totalItems }` newest first | 400 bad filter |
| N2 | GET | `/me/inbox-items/unread-count` | `NOTIFICATIONS_OWN` | — | `{ count }` (exact; the client shows "99+") | — |
| N3 | GET | `/me/inbox-items/{id}` | `NOTIFICATIONS_OWN` | — | `InboxItemDetails` (no side effect) | 404 (another person's item, a hidden item, another society) |
| N4 | POST | `/me/inbox-items/{id}/read` | `NOTIFICATIONS_OWN` | — | `InboxItemDetails` (idempotent; `readAt` set once) | 404 |
| N5 | POST | `/me/inbox-items/read-all` | `NOTIFICATIONS_OWN` | — | `{ count }` items changed | — |
| N6 | GET | `/me/notification-settings` | `NOTIFICATIONS_OWN` | — | `MyNotificationSettings` | — |
| N7 | PUT | `/me/notification-settings` | `NOTIFICATIONS_OWN` | `{ preferences: [{ category, channel, enabled }] }` | `MyNotificationSettings` | 400 unknown or not-shown category, `IN_APP`, a locked switch (`PREFERENCE_LOCKED`) |
| N8 | POST | `/me/email-confirmation` | `NOTIFICATIONS_OWN` | — | 202 `{ validUntil }` | 409 `EMAIL_MISSING`, 409 `EMAIL_ALREADY_CONFIRMED`, 429 `RATE_LIMITED {retryAt}` |
| N9 | POST | `/me/email-confirmation/verify` | `NOTIFICATIONS_OWN` | `{ code }` (6 digits) | `{ emailConfirmed: true }` | 400 `EMAIL_CODE_WRONG {triesLeft}`, 400 `EMAIL_CODE_NOT_VALID` (expired, replaced, used up, none) |
| N10 | POST | `/me/test-notification` | `NOTIFICATIONS_OWN` | — | `{ results: [{ channel, status: SENT\|NOT_SENT, reason }] }` for `IN_APP`, `PUSH`, `EMAIL` | 429 `RATE_LIMITED {retryAt}` |
| N11 | PUT | `/me/devices/{installationId}` | `NOTIFICATIONS_OWN` | `{ platform: ANDROID\|IOS, pushToken, appLanguage }` | 204 | 400 (token length 16 to 512, `[A-Za-z0-9:_\-.]`), mobile session only (`client = MOBILE`, else 403) |
| N12 | DELETE | `/me/devices/{installationId}` | `NOTIFICATIONS_OWN` | — | 204 (also when absent) | — |
| N13 | GET | `/notification-settings` | `NOTIFICATION_SETTINGS_MANAGE` | — | `SocietyNotificationSettings` (+ `channels { email: SET_UP\|NOT_SET_UP, push: … }`, `version`) | — |
| N14 | PUT | `/notification-settings` | `NOTIFICATION_SETTINGS_MANAGE` | `{ autoDuesReminders, dueSoonDays, overdueRepeatDays, tenantsIncluded, residentBillPayment, version }` | same as N13 | 400 ranges, 409 `CONCURRENT_MODIFICATION` |
| N15 | GET | `/notifications` | `NOTIFICATION_LOG_VIEW` | `type`, `category`, `status`, `flatId`, `from`, `to` (dates IST), `search` (Recipient name, ≤ 50), `page`, `size` | `NotificationLogPage` newest first | 400; a category outside the caller's allowed set gives an empty page |
| N16 | GET | `/notifications/{id}` | `NOTIFICATION_LOG_VIEW` | — | `NotificationLogDetails` (texts as sent, masked address, attempts) | 404 (other society, older than 90 days, category not allowed) |
| E1 | GET | `/flat-accounts/{flatId}/reminder` | `DUES_REMIND` | — | `FlatReminderPreview` | 404 flat |
| E2 | POST | `/flat-accounts/{flatId}/reminder` | `DUES_REMIND` | `{ requestKey: uuid }` | `{ recipients: n, sentAt }` (same key again = same answer) | 409 `REMINDER_NOT_ALLOWED {reason: NO_DUES\|NOBODY}`, 429 `RATE_LIMITED {reason: REMINDED_RECENTLY, retryAt}` |
| E3 | POST | `/dues/reminders/preview` | `DUES_REMIND` | `{ wingId?, overdueOnly?, band?, search? }` (the S-27 filters; view is always `DUES`) | `BulkReminderPreview { flatsInList, flatsToRemind, skipped: { remindedRecently, nobodyToNotify }, people }` | 400 `TOO_MANY_FLATS {max: 500}` |
| E4 | POST | `/dues/reminders` | `DUES_REMIND` | same filters + `requestKey` | `BulkReminderResult { flatsReminded, people, skipped: [{ flatId, flatLabel, reason }] }` | 400 `TOO_MANY_FLATS` |
| E5 | GET | `/flat-accounts/{flatId}` (existing) | `DUES_VIEW` | — | `FlatAccount` + new field `lastReminder { at, recipients } \| null` | — |

`/me/...` endpoints always use `CurrentUser.memberId()`; no member id is ever read from the request.

### 3.2 Answers
| Type | Fields |
|---|---|
| `InboxItem` | `id`, `type`, `category`, `title`, `bodyStart` (first 120 code points), `createdAt`, `read` (bool), `flatLabel?` |
| `InboxItemDetails` | `InboxItem` fields + `body` (full), `readAt?`, `source? { kind, id, available }` |
| `MyNotificationSettings` | `categories: [{ category, inApp: "ALWAYS", push: { enabled, locked }, email: { enabled, locked } }]` (only categories shown to the caller, AC-9.6; `locked` with reason key `notificationSettings.lockedReason`), `email { address?, confirmed }`, `channels { push, email: SET_UP\|NOT_SET_UP }`, `devices: n` (count only) |
| `SocietyNotificationSettings` | 5 fields of 3.1 N14 + `version` + `channels` |
| `NotificationLogItem` | `id`, `createdAt`, `type`, `category`, `flatId?`, `flatLabel?`, `recipientName`, `deliveries: [{ channel: IN_APP\|PUSH\|EMAIL, status, reason? }]` (IN_APP always `SENT` = item made, or `SKIPPED NO_INBOX` for e-mail-only types) |
| `NotificationLogDetails` | item fields + `title`, `body` (inbox), per Delivery `title`, `body` as sent (push cut / e-mail subject + text), `addressMasked` (`a***@gmail.com`), `attempts: [{ at, result, reason }]` |
| `FlatReminderPreview` | `flatId`, `flatLabel`, `totalDues`, `overdueAmount`, `oldestDueDate` (committee figures), `textEn` (DUES_REMINDER body for the committee figures, English), `recipients: [{ name, relation: OWNER\|TENANT, inApp: true, push: { willSend, reason? }, email: { willSend, reason? } }]`, `lastReminder? { at, recipients }`, `canSend`, `blockedReason?` (`NO_DUES`, `NOBODY`, `REMINDED_RECENTLY`), `nextAllowedAt?` |

### 3.3 Validation
- `category`, `type`: `^[A-Z][A-Z0-9_]{1,39}$` and known to the catalogue, else 400.
- `status` ∈ `DeliveryStatus`; `from` ≤ `to`, range ≤ 92 days; `search` `@SafeText` ≤ 50.
- Device `pushToken`: 16 to 512 characters of `[A-Za-z0-9:_\-.]` (FCM and hex APNs tokens), `installationId` a UUID, `appLanguage` ∈ en/hi/mr.
- Code: exactly 6 ASCII digits.
- Society settings: `dueSoonDays` 1 to 15, `overdueRepeatDays` 3 to 30 (same CHECKs in V18).

### 3.4 Sorting
Inbox and log: fixed newest first (`createdAt desc, id desc`); no client sort (no `@SortableFields`).

### 3.5 Delivery reasons (`DeliveryReason`, fixed list; labels `deliveryReason.<CODE>` in three languages)
`OFF_BY_YOU` "Switched off by you" · `NO_CONFIRMED_EMAIL` "No confirmed e-mail" · `NO_DEVICE` "No phone registered" · `NOT_SET_UP` "Not set up on this server" · `ALREADY_READ` "Already read" · `TOO_MANY` "Too many" · `DAILY_EMAIL_LIMIT` "Daily e-mail limit reached" · `PERSON_NOT_ACTIVE` "Person no longer active" · `NO_LONGER_LINKED` "No longer linked to the flat" (added at T-END for SEC-7, Manager slice E review E4 a) · `DEVICE_NOT_REGISTERED` "Device not registered" · `ADDRESS_REFUSED` "Address refused" · `PROVIDER_ERROR` · `TIMEOUT` · `NO_CONNECTION` · `PROVIDER_BUSY` · `INTERRUPTED` "Not known whether sent (server stopped)" · `NO_INBOX` (log only).

### 3.6 Request keys (D-10)
| Type | Source | Key | Effect |
|---|---|---|---|
| `BILL_ISSUED` | `BILL` | `bill:<billId>` | once per bill (AC-17.1) |
| `PAYMENT_RECORDED`, `PAYMENT_REVERSED` | `PAYMENT` | `payment:<paymentId>` | once each (two types) |
| `BILL_RUN_FAILED` | `BILL_RUN` | `month:<yyyy-MM>:<yyyy-MM-dd>` (IST today) | at most once a day (AC-17.4) |
| `DUES_DUE_SOON` | `BILL` | `bill:<billId>` | once per bill (AC-16.1) |
| `DUES_OVERDUE` | `FLAT_DUES` (flat id) | `flat:<flatId>:<yyyy-MM-dd>` | once per flat and day (AC-16.4) |
| `DUES_REMINDER` | `FLAT_DUES` | `flat:<flatId>:<form key>` | double click / repeat = same request (AC-15.4) |
| `EMAIL_CONFIRMATION_CODE` | — | `confirmation:<emailConfirmationId>` | |
| `TEST_NOTIFICATION` | — | `test:<random uuid>` | limited 3 per hour instead |

### 3.7 New error codes (backend `ErrorCode`, texts in `messages*.properties` and shared `errors.*`, three languages)
`EMAIL_MISSING` (409), `EMAIL_ALREADY_CONFIRMED` (409), `EMAIL_CODE_WRONG` (400, `triesLeft`), `EMAIL_CODE_NOT_VALID` (400), `PREFERENCE_LOCKED` (400), `REMINDER_NOT_ALLOWED` (409, `reason`), `TOO_MANY_FLATS` (400, `max`). Limits reuse `RATE_LIMITED` (429) with `retryAt` (instant) and `retryAfterSeconds` (AC-18.7).

---

## 4. Data model
### 4.1 Tables (V18, `design-sql/V18__notifications.sql`, copy unchanged)
| Table | Class | Key columns | Notes |
|---|---|---|---|
| `person` (column) | P | `email_confirmed_at timestamptz NULL`; `ck_person_email_confirmed` (only with an address) | `Person.setEmail` clears it when the address changes (case-insensitive compare) |
| `society_notification_settings` | S | 5 settings, `version`; `ux_…` one live row per society | No row = defaults (AC-11.1) |
| `notification_request` | S | `type`, `request_key`, `priority`, `source_kind/id`, `flat_id`, `recipient_rule jsonb`, `placeholder_values jsonb`, `transient_values`, `not_before`, `requested_by_member_id`, `status PENDING\|DONE\|FAILED`, `recipient_count`, `failure_code`, `processed_at` | `ux_notification_request_key (society_id, type, request_key)`; partial index on PENDING |
| `notification` | S | `request_id` (cascade), `type`, `category`, `priority`, `recipient_member_id`, `flat_id`, Source, `language`, `title`, `body` | `ux_notification_recipient (request_id, recipient_member_id)`; log index; 90 days |
| `inbox_item` | S | `notification_id` (`ON DELETE SET NULL (notification_id)`), `recipient_member_id`, `type`, `category`, `flat_id`, Source, `title`, `body`, `read_at` | list and unread partial indexes; 12 months |
| `delivery` | S | `notification_id` (cascade), `recipient_member_id`, `channel`, `priority`, `status`, `reason`, `title`, `body`, `address_masked`, `next_attempt_at`, `claimed_until`, `attempt_count`, `sent_at`, `finished_at` | `ux_delivery_channel (notification_id, channel)`; CHECKs tie status to reason/times; due and push-hour partial indexes |
| `delivery_attempt` | S | `delivery_id` (cascade), `device_registration_id` (no FK), `started_at`, `finished_at`, `result`, `reason` | no text, address or token (AC-8.7) |
| `notification_preference` | S | `member_id`, `category`, `channel` (`PUSH`, `EMAIL`, later `SMS`, `WHATSAPP`), `enabled` | no row = the category's default |
| `device_registration` | S (not a JPA entity) | `member_id`, `session_id` (FK `login_session` `ON DELETE CASCADE`), `installation_id`, `platform`, `provider`, `push_token`, `push_token_hash`, `app_language`, `last_seen_at` | unique per society: installation, token hash; **DELETE granted** (logout) |
| `email_confirmation` | S | `member_id`, `person_id`, `address_hash`, `code_hash`, `valid_until`, `wrong_tries` 0..5, `used_at` | 2 days |
| `email_daily_count` | **T** | `day` PK, `sent` | whole installation; one upsert per e-mail |

All S tables: standard column block, `UNIQUE (id, society_id)`, composite foreign keys, RLS `society_isolation`, grants `SELECT, INSERT, UPDATE` (+ `DELETE` on `device_registration`). No other DELETE: retention runs in the owner-owned function.

### 4.2 Narrow functions (ADR-012 rules 2 and 3; amendment in ADR-012)
| Function | Returns | Only caller |
|---|---|---|
| `hsp_rls.societies_with_notification_work()` | society ids with a PENDING request due or a Delivery due and not claimed | `NotificationStore.societiesWithWork` ← `NotificationWorker` |
| `hsp_rls.societies_with_auto_dues_reminders()` | society ids with automatic reminders On | `BillingSocietyStore.societiesWithAutoDuesReminders` ← `DuesReminderJob` |
| `hsp_rls.purge_old_notifications()` | number of rows removed; ages fixed inside (12 months, 90 days, 2 days, 60 days, 7 days) | `NotificationStore.purgeOld` ← `NotificationCleanupJob` |
| `hsp_rls.release_push_token(text)` | rows removed in OTHER societies with this token hash; needs a bound society | `DeviceStore.releaseTokenElsewhere` ← `DeviceRegistrationService` |

### 4.3 RlsInventoryIT lines (same commit as V18)
`society_notification_settings`, `notification_request`, `notification`, `inbox_item`, `delivery`, `delivery_attempt`, `notification_preference`, `email_confirmation`: `S, true, {society_isolation}, "SIU"`; `device_registration`: `S, true, {society_isolation}, "SIUD"`; `email_daily_count`: `T, false, {}, "SIU"`.

### 4.4 Checked on PostgreSQL 16.16 (scratch container `postgres:16.16-alpine`, V1 to V18 applied as owner, 2026-12-21)
- All 18 migrations apply cleanly; `${approle}` replaced by `hsp_app`.
- `INSERT … ON CONFLICT (society_id, type, request_key) DO NOTHING` inserts 0 rows the second time.
- CHECKs refuse a bad request key, a rule without `kind`, a `SKIPPED` delivery without reason / finish time, and an address removed from a confirmed person.
- `SELECT … FOR UPDATE SKIP LOCKED LIMIT 50` on `delivery` works with the partial index.
- As `hsp_app` without a bound society: `notification` returns 0 rows; `societies_with_notification_work()` returns the society; `release_push_token` raises `42501`; `email_daily_count` upsert returns 1 then 2; `DELETE` on it is refused.
- `purge_old_notifications()` as `hsp_app` removed a 91-day-old request; its notification, delivery and attempt went by cascade; the inbox item stayed with `notification_id` set to NULL (column-list `SET NULL` on a composite key works on 16).

---

## 5. Backend
### 5.1 Packages and classes (`com.hsp.notification`)
| Package | Classes | Responsibility |
|---|---|---|
| `api` | `NotificationService`, `NotificationRequest` (+ builder), `NotificationTypeDefinition`, `NotificationCategory`, `Categories` (`ACCOUNT`, `COMMITTEE_ALERTS` codes), `Priority`, `Channel`, `Source`, `SourceKinds`, `RecipientRule` (+ `Persons`, `FlatResidents`, `SocietyRoles`), `Value`, `Recipient`, `DeliveryStatus`, `DeliveryReason`, `NotificationAudience`, `NotificationSourceAccess`, `RecipientRuleResolver`, `ChannelSender`, `NotificationReadState`, `ChannelSetup` | The contract. The only package other modules import (ArchUnit rule `ONLY_THE_NOTIFICATION_API_IS_USED`) |
| `config` | `NotificationProperties` (`hsp.notification.*`), `NotificationChannelGuard`, `F010NotificationTypes` (`EMAIL_CONFIRMATION_CODE`, `TEST_NOTIFICATION`, categories `ACCOUNT`, `COMMITTEE_ALERTS`) | Settings, start checks, own types |
| `service` | `DefaultNotificationService`, `NotificationCatalogue`, `NotificationProcessor`, `RecipientFinder` (+ resolvers `PersonsResolver`, `FlatResidentsResolver`, `SocietyRolesResolver`), `ChannelPlanner`, `InboxService`, `PreferenceService`, `SocietyNotificationSettingsService`, `NotificationLogService`, `TestNotificationService`, `NotificationLimits`, `NotificationDispatcher`, `NotificationWorker`, `NotificationCleanupJob` | Processing and use cases |
| `template` | `TemplateCatalogue`, `Template`, `TemplateRenderer`, `SafeMessageText`, `PushText`, `ValueFormatter` | Texts (5.5) |
| `delivery` | `DeliveryWorker`, `RetryPolicy`, `QuietHours`, `EmailSender` (`ChannelSender` for EMAIL), `EmailComposer`, `PushChannelSender` (`ChannelSender` for PUSH, fans out to phones), `PushSender` (interface) + `FcmPushSender`, `ApnsPushSender`, `RecordingPushSender` | Sending (5.4, 5.6, 5.7) |
| `device` | `DeviceRegistrationService`, `DeviceStore`, `DeviceRegistration` (record), `SessionsEndedListener` | Phones (5.7) |
| `email` | `EmailConfirmationService`, `EmailConfirmationRepository` | Code (5.11) |
| `entity`, `repository` | `NotificationRequestRecord`, `Notification`, `InboxItem`, `Delivery`, `DeliveryAttempt`, `Preference`, `SocietyNotificationSettings`, `EmailConfirmation`; one repository each (`@Transactional(readOnly = true)` on the interface) | JPA |
| `store` | `NotificationStore` (direct SQL: request insert `ON CONFLICT`, batch insert, claims with `SKIP LOCKED`, the narrow functions, `email_daily_count` upsert) | On `DIRECT_SQL_ALLOWED` |
| `controller` | `MyInboxController` (N1–N5), `MyNotificationSettingsController` (N6–N10), `MyDeviceController` (N11, N12), `SocietyNotificationSettingsController` (N13, N14), `NotificationLogController` (N15, N16) | REST |
| `dto` | the records of 3.2 | |

Other modules:
| Module | Added |
|---|---|
| `people` | `NotificationContacts` (`contacts(memberIds)` → `ContactFacts(memberId, personId, name, language, email, emailConfirmed, status, roles)`; `membersWithRoles(roles)`), `Person.emailConfirmedAt` + `confirmEmail(at)`, `MeDto.emailConfirmed` |
| `flat` | `FlatRecipients.currentLinks(flatIds, relations)` → `FlatLinkFact(flatId, memberId, relation, visibleFrom)`; `currentFlatIds(memberId)` (BR-17). `visibleFrom` computed by one shared static `FlatBillingFacts.visibleFrom(FlatLink)` also used by `billViewerLinks` |
| `auth` | event `com.hsp.auth.event.SessionsEnded(personId, sessionIds)` published by `endSession` / `endAllSessions` in their transaction |
| `billing` | `BillingNotificationTypes` (definitions + category `BILLS_PAYMENTS`), `BillingNotificationAudience`, `BillingSourceAccess`, `DuesReminderService`, `DuesReminderText`, `DuesReminderJob`, `DuesReminderController` (E1–E4); `BillingSocietyStore.societiesWithAutoDuesReminders`; hooks in `BillRunService`, `PaymentService`; `MyDuesService.flatDues`; `DuesListService.flatIds`; `FlatAccount.lastReminder` |
| `common` | `TextRules.neutralise`, `DateText`, `Role.COMMITTEE`, `AuditAction` + 3, `Permission` + 5, `ErrorCode` + 7 |

Module direction: `billing → notification.api`, `notification → people.service / flat.service / auth.event` ports only. `notification` never imports `billing` (the audience and Source access are found as beans of the SPI types). ArchUnit: no cycle between `com.hsp.notification..` and `com.hsp.billing..`.

### 5.2 Request and expansion (D-1, D-8)
1. `request(r)`: `TransactionSynchronizationManager.isActualTransactionActive()` must be true (else `IllegalStateException`: a programming error). The catalogue checks the type, the Placeholders named in `values` (unknown name = programming error), and `secret` Values (only `transientValues` types). `NotificationStore.insert` writes the row with `ON CONFLICT DO NOTHING` (returns whether it was new). An after-commit synchronisation calls `NotificationWorker.wake()`. Nothing else happens in the caller's transaction (AC-1.2, budget).
2. `requestAll(list)`: one `JdbcClient` batch of the same insert (bill runs).
3. `requestNow(r)`: as 1, then `NotificationProcessor.expand(row)` in the **same** transaction, returns `List<Recipient>` (exact count for "Reminder sent to n people", the test message). Deliveries are still sent after commit by the worker (woken).
4. **Expansion** (`NotificationProcessor.expand`, in a transaction bound to the society):
   1. `RecipientFinder`: the resolver of the rule kind gives candidate member ids (batch over many requests); `NotificationContacts.contacts` keeps only `ACTIVE` members (BR-4: not Deactivated, not Invited) and removes duplicates (AC-1.5, E-2). `FlatResidents` uses `FlatRecipients.currentLinks` (current links only: ended links never match, AC-1.5).
   2. Society switches: if the type's definition names `SocietySwitch.RESIDENT_BILL_PAYMENT` and it is Off → no Recipients (AC-17.5); if it names `TENANTS` and `tenantsIncluded` is Off → Tenant-only candidates are removed (AC-17.6). (Owner link wins over a Tenant link on the same flat, as `BillingVisibility.perFlat`.)
   3. `NotificationAudience` of the type (if any) refines: may drop candidates and returns each Recipient's own Values. Money types: section 5.8.
   4. For each Recipient: language = person language if approved (R-5) else `en`; `TemplateRenderer` renders inbox title/body, push title/body (cut), e-mail subject/body. A missing Value for a Placeholder → `TemplateException` → the whole request is `FAILED` with `failure_code = TEMPLATE_ERROR`, nothing is created (AC-1.4, AC-2.4), one log line `type`, `sourceKind`, `sourceId`, `requestId`, no text.
   5. Insert `notification`, `inbox_item` (unless the type has no inbox), and per external Channel of the type one `delivery`, status from `ChannelPlanner` (5.4). Request → `DONE`, `recipient_count`.
5. **Batches:** the worker claims up to 50 PENDING requests (`not_before <= now()`; requests with `transient_values = true` are always expanded by `requestNow` and are never PENDING) with `FOR UPDATE SKIP LOCKED` ordered by `created_at`, expands them in one transaction; if that transaction fails, each request of the batch is retried alone, and the one that fails is marked `FAILED` (`INTERNAL_ERROR` or `TEMPLATE_ERROR`) in its own transaction. Order of events is kept (E-11).

### 5.3 Workers (D-2)
- `NotificationWorker`: one loop per server. `@Scheduled(fixedDelay = 5 s)` plus `wake()` (a semaphore released after commit). Each round: `NotificationStore.societiesWithWork()` → for each society `SocietyContext.runAs(id, () -> { processor.processDue(); deliveries.sendDue(); })`, outside a transaction (ADR-012 rule 2; listed in `SOCIETY_CONTEXT_ALLOWED`). A society that throws is logged with its id and never stops the next. Repeats while work was found, then waits. Off in tests (`hsp.notification.worker-enabled=false`); tests call `runOnce()`.
- Two servers: both may list the same society; `SKIP LOCKED` gives each different rows (AC-8.5).
- Restart: PENDING requests and `QUEUED`/`HELD` deliveries are just rows; the next round takes them (AC-8.4).

### 5.4 Deliveries (US-8, US-10)
**At creation (`ChannelPlanner`)**, per external Channel of the type, first match wins:
| Check | Status, reason |
|---|---|
| No `ChannelSender` set up for the Channel | `SKIPPED NOT_SET_UP` |
| Category not mandatory, Priority not Urgent (push) and Preference Off | `SKIPPED OFF_BY_YOU` (AC-9.2) |
| EMAIL: no address or not confirmed | `SKIPPED NO_CONFIRMED_EMAIL` (AC-5.4) |
| PUSH: no Device registration | `SKIPPED NO_DEVICE` (AC-7.6) |
| PUSH, Normal, now in quiet hours (22:00–07:00 IST), category not `ACCOUNT` | `HELD`, `next_attempt_at` = next 07:00 IST (AC-10.1) |
| otherwise | `QUEUED`, `next_attempt_at` = `not_before` or now |

**Sending (`DeliveryWorker.sendDue`)**:
1. Claim transaction: up to 50 due rows `FOR UPDATE SKIP LOCKED` (`status IN (QUEUED, HELD)`, `next_attempt_at <= now`, lease free); set `claimed_until = now + 2 min`, `attempt_count + 1`, and insert one `delivery_attempt` with `result = NULL` (started). Commit.
2. Before the provider call, per row (read in a short read transaction): person no longer Active → `SKIPPED PERSON_NOT_ACTIVE` (E-17); `HELD` push whose Inbox item is read → `SKIPPED ALREADY_READ` (AC-10.3); Normal push and already 10 `SENT` Normal pushes for this member in the last 60 minutes → `SKIPPED TOO_MANY` (AC-10.4); EMAIL and the day's count reached → `SKIPPED DAILY_EMAIL_LIMIT`, one WARN line per day (AC-18.6).
3. Call the `ChannelSender` on a pool of 4 threads, each call with 10 s connect and read limits (AC-8.6).
4. Result transaction: finish the attempt (`result`, `reason`, `finished_at`) and the Delivery: `ACCEPTED` → `SENT`, `sent_at`; `PERMANENT_FAILURE` → `FAILED` with reason (AC-8.3); `TEMPORARY_FAILURE` → `QUEUED` again with `next_attempt_at` +1, +5, +30 minutes after attempts 1, 2, 3, and `FAILED` with the last reason after attempt 4 (AC-8.2, `RetryPolicy`); clear `claimed_until`.
5. **Lease expired with an unfinished attempt** (the server stopped between 1 and 4): the attempt gets `INTERRUPTED`, the Delivery `FAILED INTERRUPTED`. It is **never sent again**, because it may have reached the provider (R-1, AC-8.4: "a Delivery that was Sent is never sent again"; AC-8.5).
6. Attempt rows hold no text, address or token (AC-8.7). Push and e-mail failing never touch the Inbox item (AC-8.8).

### 5.5 Templates and text (US-2, US-3, D-4, D-5)
- Bundle `notifications.properties` (+ `_hi`, `_mr`), UTF-8, loaded by `TemplateCatalogue` (not by Spring `MessageSource`, so `'` and `{0}` rules of `MessageFormat` do not apply). Keys `notification.<TYPE>.<inApp|push|email|sms>.<title|body|subject|templateId>`; a body may be a list of line keys: `notification.DUES_REMINDER.body.lines = reminder.line1,reminder.overdue,reminder.oldest,reminder.closing`. Inbox and e-mail join lines with `\n`, push with a space.
- Placeholders `{name}`; `TemplateRenderer` replaces exactly that, no other syntax. A line whose Value is `Value.omit()` is left out (overdue ₹0.00, no oldest date). A Placeholder without a Value → `TemplateException` (AC-2.4).
- `ValueFormatter`: `money` → `InrFormat.format` (₹1,23,456.50, AC-2.3); `date` → `DateText.date` (`16-Dec-2026`, English month abbreviations in every language, same as `formatDateOnly`); `month` → `DateText.month` (`Dec 2026`); `label(key)` → the bundle text in the Recipient's language (reversal kind, AC-17.3); `text` / `multiLineText` → `SafeMessageText`.
- `SafeMessageText.clean(value, allowLineBreaks)`: `TextRules.neutralise` removes every Cc, Cf, Zl, Zp and lone surrogate except ZWNJ/ZWJ between two Devanagari letters (AC-3.1); line breaks (`\r\n`, `\r`, `\n`) kept only for `multiLineText` in inbox and e-mail bodies, otherwise one space (AC-3.2). When a Value changed: one WARN line `type`, `placeholder` (AC-3.5). Tested against every case of `safe-text.json` (AC-3.6).
- `PushText.cut(text, max)`: by code points, cut at the last space before `max − 1`, append "…"; titles 65, bodies 240 (AC-2.5). Inbox and e-mail keep the full text.
- **Language (AC-2.2, R-5):** the Recipient's `person.language`; when that language is not in `hsp.notification.approved-languages` (default `en`, Q11: Hindi and Marathi are drafts until the product owner approves) or its key is missing, English. Never a key name: the catalogue start check guarantees an English Template.
- **One source for the dues reminder wording (D-4):** `notifications.properties` holds `reminder.line1`, `reminder.overdue`, `reminder.oldest`, `reminder.closing` with the same texts as `packages/shared/i18n/locales/*.json` (`{{x}}` there, `{x}` here). Guards: (a) `ReminderWordingParityTest` (JUnit) reads `../packages/shared/i18n/locales/{en,hi,mr}.json` (as `TextRulesTest` reads the shared fixture) and compares the four keys after the brace conversion; (b) new fixture `packages/shared/test-fixtures/reminder-text.json` (5 cases × 3 languages: with/without overdue, without date, lakh amounts, Devanagari society name) that `reminderText.test.ts` (`buildReminderText`) and `DuesReminderTextTest` (`DuesReminderText.build`) both reproduce exactly; (c) `format-cases.json` for `formatInr`/`InrFormat` and `formatDateOnly`/`DateText.date`.
- Push title of the dues types: `notification.DUES_REMINDER.push.title = Dues reminder: {flat}`; e-mail subject `Maintenance dues for {flat}`.

### 5.6 E-mail (US-5, D-7)
- `EmailSender implements ChannelSender(EMAIL)`, active when `hsp.notification.email.enabled=true`; set up = `spring.mail.host` and `hsp.notification.email.from-address` present.
- `EmailComposer`: `MimeMessageHelper(multipart = true, UTF-8)`; From `new InternetAddress(fromAddress, SafeMessageText.oneLine(societyName) + " via HSP", "UTF-8")` (AC-5.2, AC-3.4); To = the confirmed address only; no Reply-To, no CC/BCC; subject one line; text part = body + footer; HTML part = `HtmlUtils.htmlEscape` of every rendered text inside a fixed, tiny layout (`<p>` per line, no `<a>` except the plain footer link, no image, no remote CSS) (AC-3.3, AC-5.3); footer (three languages): "You get this because you are a member of <society> in HSP. Change your settings at <web address>/profile" with `hsp.web-app-url`, no token, no tracking (AC-5.3). Values never contain a mobile number or another resident's name: only society name, flat label, amounts, dates, numbers (AC-5.6, BR-20; checked by a test over all types).
- Errors: `MailAuthenticationException`, `SendFailedException` with invalid addresses → `PERMANENT_FAILURE ADDRESS_REFUSED`; connect/timeout (`MailSendException` caused by `SocketTimeoutException`, `ConnectException`) → `TEMPORARY_FAILURE TIMEOUT|NO_CONNECTION`; 4xx SMTP → temporary, 5xx → permanent. `spring.mail.properties.mail.smtp.connectiontimeout/timeout/writetimeout = 10000` (AC-8.6).
- Daily cap: before each send `NotificationStore.countEmail(today)` (upsert `… ON CONFLICT (day) DO UPDATE SET sent = sent + 1 RETURNING sent`); above `hsp.notification.email.daily-limit` (default 2000) → `SKIPPED DAILY_EMAIL_LIMIT` (the count is not raised). Shared by all servers of the installation (R-7).
- `address_masked` on the Delivery: first character + `***@` + domain (AC-13.4).

### 5.7 Push and phones (US-7, D-6, D-18)
- `PushChannelSender implements ChannelSender(PUSH)`: loads the member's registrations (`DeviceStore.ofMember`), calls `PushSender` per phone, one attempt row per phone (`device_registration_id`); Delivery `SENT` if any phone accepted, else the "worst" result (permanent beats temporary); a permanent "not registered" answer deletes that registration and its attempt reason is `DEVICE_NOT_REGISTERED` (AC-7.5).
- Payload (AC-7.8): `title`, `body`, data `{ "inboxItemId": "<uuid>" }` only. No session token, mobile number or other data. Android `priority` `HIGH` for Urgent, `NORMAL` otherwise; iOS `apns-priority` 10 / 5.
- `FcmPushSender` (provider `FCM`, Android): HTTP v1 `POST https://fcm.googleapis.com/v1/projects/{projectId}/messages:send`, OAuth2 access token from the service-account JSON (`HSP_FCM_CREDENTIALS_FILE`), signed as RS256 JWT with **nimbus-jose-jwt** (already on the classpath through the resource-server starter; no new library), token cached until 5 minutes before expiry. Spring `RestClient` with 10 s timeouts. Answers: 200 → accepted; 404 `UNREGISTERED`, 400 `INVALID_ARGUMENT` on the token → permanent `DEVICE_NOT_REGISTERED`; 401/403 → permanent `PROVIDER_ERROR` + one ERROR line (credentials); 429, 500, 503, timeout → temporary.
- `ApnsPushSender` (provider `APNS`, iOS): HTTP/2 Java `HttpClient`, token auth ES256 JWT (nimbus) from the `.p8` key (`HSP_APNS_KEY_FILE`, `HSP_APNS_KEY_ID`, `HSP_APNS_TEAM_ID`), topic `HSP_APNS_TOPIC`, host by `HSP_APNS_PRODUCTION`. 410 / 400 `BadDeviceToken` → permanent `DEVICE_NOT_REGISTERED`; 429, 5xx → temporary. **Cut option** (T-C3 → a new backlog item for the Manager, with DC-10): without it iOS registrations get `NOT_SET_UP`.
- `RecordingPushSender`: `hsp.notification.push.mode=recording` (local, test, dev, CI); keeps the last 1,000 messages in memory with a delay and failure switch for tests (as `RecordingLoginCodeSender`).
- **Device registration (`DeviceRegistrationService.register`)**, in one transaction: refuse a WEB session (403); hash the token (`HmacHasher`); `DeviceStore.releaseTokenElsewhere(hash)` (other societies, function) and delete the same token or the same installation for anyone else in this society (E-8, "another person logs in on the same phone"); upsert by `(society, installationId)` with the session id, platform, provider (`ANDROID→FCM`, `IOS→APNS`), language, `last_seen_at`; if the member then has more than 10, delete the oldest (AC-7.7).
- **Removal (AC-7.4):** `DELETE /me/devices/{installationId}` (the phone calls it before `/auth/logout`); `SessionsEnded` listener deletes by session ids (logout, logout-all, deactivation and number change through `AccessEnded` → `endAllSessions`); `login_session` rows going away delete by cascade; registrations not seen for 60 days are removed by the purge.

### 5.8 Money types (US-14 to US-17, BR-5, BR-6, C-3)
`BillingNotificationTypes` (in `com.hsp.billing.service`):
| Type | Category · Priority | Channels | Rule | Switches | Placeholders |
|---|---|---|---|---|---|
| `DUES_REMINDER` | `BILLS_PAYMENTS` · Normal | IN_APP, PUSH, EMAIL | `FlatResidents(flat, OWNER, TENANT)` | `TENANTS` | `society`, `flat`, `total`, `overdue`*, `date`* |
| `DUES_OVERDUE` | same | same | same | `TENANTS` (+ auto setting, job) | same |
| `DUES_DUE_SOON` | same | same | same | `TENANTS` | `amount`, `flat`, `dueDate` |
| `BILL_ISSUED` | same | same | same | `TENANTS`, `RESIDENT_BILL_PAYMENT` | `flat`, `month`, `total`, `dueDate` |
| `PAYMENT_RECORDED` | same | same | same | `TENANTS`, `RESIDENT_BILL_PAYMENT` | `amount`, `flat`, `receiptNumber` |
| `PAYMENT_REVERSED` | same | same | same | `TENANTS`, `RESIDENT_BILL_PAYMENT` | `receiptNumber`, `flat`, `reversalKind` (label) |
| `BILL_RUN_FAILED` | `COMMITTEE_ALERTS` · Normal | IN_APP, PUSH, EMAIL | `SocietyRoles(SOCIETY_ADMIN, TREASURER)` | none (always, AC-17.5) | `month` |
(* = may be `omit`.) Family links are never candidates (rule relations are OWNER, TENANT) and give no `BillViewerLink` anyway (AC-17.7).

`BillingNotificationAudience` (one bean for these six resident types): for each candidate member of the request's flat:
1. `links = BillingVisibility.perFlat(BillingVisibility.links(member))` restricted to the request's flat; none → dropped.
2. **Dues types:** `MyFlatDues d = MyDuesService.flatDues(link, today)` (the extracted body of "My dues & payments"). `d.totalDues() == 0` → dropped (AC-14.4). `DUES_OVERDUE`: `d.overdueAmount() == 0` → dropped (AC-16.2). Values: `total = d.totalDues()`, `overdue = d.overdueAmount()` or `omit` when 0, `date = min(dueDate of d.dues())` or `omit`, `society`, `flat`. For a tenant `d` has only the bills he may see and no opening dues or advance (F-005 AC-15.2), so the text can never contain, sum up or reveal them; there is no "Other dues" line in any reminder (AC-14.5, BR-6). `DUES_DUE_SOON`: drop when `!canSeeBill(links, bill)`; `amount` = that bill's outstanding as in `d.dues()` (the same row the person sees); drop when that row is absent or 0 (AC-16.6).
3. **Bill / payment types:** `BILL_ISSUED` drops when `!canSeeBill`; `PAYMENT_*` drops when `!canSeePayment` (owner since, tenant from move-in, AC-17.6). Values come from the bill or payment itself (the person sees them on the bill / payment screen).
`BillingSourceAccess` (implements `NotificationSourceAccess`): `BILL` → `canSeeBill` with the caller's links (or `BILLS_VIEW`); `PAYMENT` → `canSeePayment` (or `DUES_VIEW`); `FLAT_DUES` → caller has a current Owner/Tenant link on the flat (or `DUES_VIEW`); `BILL_RUN` → `BILLS_VIEW`.

### 5.9 Limits (D-11, BR-13, AC-18.7)
| Limit | Counted from | Lock |
|---|---|---|
| 1 Dues reminder (any of the three) per flat per 24 h | `notification_request` of the dues types for the flat, `created_at > now − 24 h` and (`status = PENDING` or `recipient_count > 0`) | `AdvisoryLock.lock("dues-reminder:" + society)` (waiting, transaction) in E2, E4 and the job |
| 10 Normal pushes per person per hour | `delivery` `SENT` PUSH NORMAL of the member, `sent_at > now − 1 h` (`ix_delivery_push_hour`) | none (soft, checked at send) |
| 3 e-mail codes per person per hour | `email_confirmation` rows of the member, last hour | `AdvisoryLock.lock("notify-member:" + member)` |
| 3 test messages per person per hour | `notification_request` type `TEST_NOTIFICATION`, `requested_by_member_id`, last hour | same |
| 500 flats per bulk action | size of the filtered list | — (`TOO_MANY_FLATS`) |
| 2,000 e-mails per installation per day | `email_daily_count` | atomic upsert |
`retryAt` = oldest counted row + window. `NotificationLimits` holds the numbers (`hsp.notification.limits.*`, defaults as BR-13).

### 5.10 Inbox (US-4)
- Queries always filter `recipient_member_id = caller.memberId` and `(flat_id IS NULL OR flat_id IN currentFlatIds(caller))` (BR-17, AC-4.7). Another person's item, a hidden item, another society: 404 (AC-4.8). The committee has no endpoint to read another inbox.
- `bodyStart`: first 120 code points (UI shows two lines).
- `read-all` updates only visible unread items of the caller.
- `NotificationReadState.counts(sourceKind, sourceId)` → `{read, unread}` over `inbox_item` (for F-008 read receipts; no texts, no names).

### 5.11 E-mail confirmation (US-6, D-17)
- N8: under `notify-member` lock: no address → `EMAIL_MISSING`; confirmed → `EMAIL_ALREADY_CONFIRMED`; limit 5.9; new `email_confirmation` row (`address_hash = HMAC(lower(address))`, `code_hash = HMAC(id + ":" + code)`, `valid_until = now + 15 min`); older open rows of the member get `used_at` (replaced). Then `requestNow(EMAIL_CONFIRMATION_CODE)` with `Value.secret(code)` (type: EMAIL only, no inbox, category `ACCOUNT` mandatory, `transientValues = true`). The secret is kept only in memory: `requestNow` expands the request at once (request `DONE`), renders the stored Delivery body with the code shown as `••••••`, and creates the e-mail Delivery **already claimed** (`claimed_until = now + 2 min`, one open attempt row), so the worker can never pick it up and send the masked text. `NotificationDispatcher` renders the real text after commit on its own thread and sends it (attempts at 0 s, 5 s, 20 s inside the lease; R-2), then records the result. If the server stops first, the lease runs out and the interruption rule of 5.4 step 5 marks the Delivery `FAILED INTERRUPTED`; the person asks again.
- N9: latest open row of the member; expired / used / replaced → `EMAIL_CODE_NOT_VALID`; `address_hash` ≠ current address → `EMAIL_CODE_NOT_VALID` (the address changed, AC-6.5); wrong → `wrong_tries + 1`, `EMAIL_CODE_WRONG {triesLeft}`, at 5 the row is dead (AC-6.3); right (constant-time compare) → `used_at`, `Person.confirmEmail(now)`, audit `EMAIL_CONFIRMED` with target `member`, no address (AC-6.6). Two persons with the same address confirm independently (AC-6.7: nothing is unique on the address).
- `Person.setEmail(x)`: if `x` differs (ignoring case and surrounding spaces) → `emailConfirmedAt = null` (AC-6.5; covers own profile and `ResidentAccessService` invites).

### 5.12 Society notification settings, Preferences, log, test (US-9, US-11 to US-13)
- `SocietyNotificationSettingsService`: get (row or defaults), update with `version` (`CONCURRENT_MODIFICATION`), audit `NOTIFICATION_SETTINGS_CHANGED` with `field`, `from`, `to` per changed field (AC-11.2). First save creates the row.
- `PreferenceService`: categories shown = those whose `shownTo` matches the caller's roles (AC-9.6: `COMMITTEE_ALERTS` → SOCIETY_ADMIN, TREASURER; `BILLS_PAYMENTS` → OWNER, TENANT, SOCIETY_ADMIN, TREASURER, COMMITTEE_MEMBER; `ACCOUNT` → everyone, locked). Channels shown = PUSH and EMAIL (Channels with a sender bean). Absent row = `defaultOn` (AC-9.4).
- `NotificationLogService`: `notification` join `delivery` (+ member names through `NotificationContacts`, flat labels through `FlatRecipients`), filters of N15, category restriction without `NOTIFICATION_LOG_VIEW_ALL` (AC-13.2), 90-day window.
- `TestNotificationService` (N10): limit, `requestNow(TEST_NOTIFICATION, Persons(caller))`, commit, then `DeliveryWorker.sendNow(notificationId)` synchronously (it claims the Deliveries by id with the same `SKIP LOCKED` claim; one already taken by the worker is awaited, at most 12 s, then answered as it stands) (category `ACCOUNT`: no quiet hours, no Preference, AC-12.1), answer per Channel from the Delivery rows (AC-12.2).
- `FlatAccount.lastReminder` (AC-13.6): `NotificationService.lastRequest(flatId, dues types)` → `{ at, recipients }`.

---

## 6. Front-end
### 6.1 Shared (`packages/shared`)
- `api/notifications.ts` + `api/hooks/notifications.ts`: `useInboxItems(filters)`, `useUnreadCount()` (`refetchInterval: 60_000`, `refetchOnWindowFocus: true`), `useInboxItem(id)`, `useMarkRead()`, `useMarkAllRead()` (both invalidate the count), `useMyNotificationSettings()`, `useUpdateMyNotificationSettings()`, `useSendEmailCode()`, `useVerifyEmailCode()`, `useSendTestNotification()`, `useRegisterDevice()`, `useUnregisterDevice()`, `useSocietyNotificationSettings()`, `useUpdateSocietyNotificationSettings()`, `useNotificationLog(filters)`, `useNotificationLogItem(id)`; `api/dues.ts` + hooks: `useFlatReminderPreview(flatId)`, `useSendFlatReminder()`, `useBulkReminderPreview(filters)`, `useSendBulkReminders()`.
- `format/notifications.ts`: `formatInboxTime(iso, now)` ("10:32" today, "Yesterday", else `formatDate`), `formatUnreadCount(n)` ("99+"), `notificationTarget(source)` (`BILL` → `/my-bills/{id}`, `PAYMENT` → `/my-payments/{id}`, `FLAT_DUES` → `/my-dues`, `BILL_RUN` → `/billing/runs`), `maskedEmail` not needed (server masks).
- `constants`: `COMMITTEE_ROLES`, `NOTIFICATION_CATEGORIES`.
- `auth/menu.ts`: `{ labelKey: 'menu.notifications', path: '/notifications', permission: 'NOTIFICATIONS_OWN' }`, `{ labelKey: 'menu.notificationLog', path: '/notification-log', permission: 'NOTIFICATION_LOG_VIEW', webOnly: true }`.
- i18n (en, hi, mr): `notifications.*` (inbox texts incl. "No notifications yet", "This is no longer available", "Mark all as read", "Unread only"), `notificationSettings.*`, `emailConfirm.*`, `notificationLog.*`, `reminderSend.*` ("Send reminder", "Reminder sent to {{n}} people", "Each person gets it in their own language, with the amounts they can see", "Nobody in this flat can receive HSP messages. Use Reminder text.", "Last reminder sent {{at}}; you can send again after {{next}}", "Narrow the list to 500 flats or fewer"), `notificationType.*`, `notificationCategory.*`, `deliveryStatus.*`, `deliveryReason.*`, `menu.notifications`, `menu.notificationLog`, `errors.<new codes>`. `translations.test.ts` keeps keys and placeholders equal.

### 6.2 Web (`web/src`)
| Screen | Route / component | Built from |
|---|---|---|
| S-35 bell | `components/notifications/NotificationBell.tsx` in `AppShell` header (count, link `/notifications`) | `useUnreadCount`, `formatUnreadCount` |
| S-34 inbox | `app/(app)/notifications/page.tsx` → `InboxScreen` | `ListPage` + `DataTable` (unread dot, category icon, title, start of body, time; `stackOnSmall`), `FilterBar` (Unread only, Category), "Mark all as read", empty text |
| Inbox item | `app/(app)/notifications/[id]/page.tsx` → `InboxItemScreen` | calls `useMarkRead` on open; full text; "Open" → `notificationTarget`, or "This is no longer available" when `source.available = false` |
| S-36, S-37 | `ProfileScreen` + `NotificationSettingsSection` (switch table; locked row with reason), `EmailConfirmSection` ("Not confirmed" / "Confirmed", Send code, code field, errors, `useCountdown` for "Please wait"), button "Send me a test message" with per-Channel result | shadcn switch, `TextField` |
| S-38 | `BillingSettingsScreen` + `ReminderSettingsSection` (`RequirePermission NOTIFICATION_SETTINGS_MANAGE`): five fields, version, channel status lines | existing form pieces |
| S-39 | `app/(app)/notification-log/page.tsx` → `NotificationLogScreen` (`ListPage`, `FilterBar`: type, category, status, flat, date range, search), row details in `NotificationLogItemScreen` (`DetailsList`) | |
| S-40 | `FlatAccountScreen`: "Send reminder" next to "Reminder text" (`DUES_REMIND`), `SendReminderDialog` (recipients table, English text, note, last reminder, disabled states, `newRequestKey()` per open), "Last reminder: …" line | `ReminderDialog` layout |
| S-41 | `DuesListScreen`: "Send reminders" (`DUES_REMIND`) → `BulkReminderDialog` (counts from E3, confirm E4, result list) | |

### 6.3 Mobile (`mobile`)
| Item | Where |
|---|---|
| Dependency `expo-notifications` (SDK 58 version via `npx expo install`), plugin in `app.config.ts`; `android.googleServicesFile` only when `GOOGLE_SERVICES_JSON` is set (EAS build), never committed | `package.json`, `app.config.ts` |
| `src/lib/push.ts`: `registerForPush(client)` after login and on app start with a session: ask permission (Android 13+ and iOS prompt); refused → return, nothing registered (AC-7.1); `getDevicePushTokenAsync()` (fails in Expo Go on Android → caught, inbox only); `installationId` = UUID in SecureStore (made once); `PUT /me/devices/{installationId}`; `addPushTokenListener` → register again; logout / logout-all: `DELETE /me/devices/{installationId}` first (best effort), then the existing logout | `src/lib/push.ts`, `providers.tsx`, `ProfileScreen` |
| Tap: `addNotificationResponseReceivedListener` and `getLastNotificationResponseAsync` → `data.inboxItemId` → `router.push('/notifications/' + id)`; logged out: store as the wanted page (`navigation/wantedPage.ts`) and go to login first (AC-7.3) | `src/lib/push.ts` |
| Screens: `app/(app)/notifications/index.tsx` (`ListScreen`, filters), `notifications/[id].tsx` (marks read, Open), unread count on `HomeScreen` menu entry and header, `ProfileScreen` sections (settings, e-mail code, test message), `FlatAccountScreen` "Send reminder" sheet (`SendReminderSheet`) | `src/components/notifications`, `src/components/payments` |
| Tests: jest mock of `expo-notifications` in `jest.setup.js` | |

No web push (Q1). No phone badge counts (section 9 of the requirements).

---

## 7. Security design
### 7.1 Permissions (`Permission`, `RolePermissions`)
| Permission | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| `NOTIFICATIONS_OWN` (N1–N12) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| `NOTIFICATION_SETTINGS_MANAGE` (N13, N14) | ✔ | ✔ | – | – | – | – |
| `NOTIFICATION_LOG_VIEW` (N15, N16) | ✔ | ✔ | – | – | – | – |
| `NOTIFICATION_LOG_VIEW_ALL` (all categories) | ✔ | – | – | – | – | – |
| `DUES_REMIND` (E1–E4) | ✔ | ✔ | – | – | – | – |
Not in `beforeWelcome()` (an invited person before the welcome step has no inbox). `PermissionMatrixIT` gets the 5 rows for all six roles (AC-18.1).

### 7.2 Endpoint and data scoping
| Endpoint / data | Who | Scoping rule |
|---|---|---|
| N1–N5 inbox | the person | `recipient_member_id = session member`, `flat_id` in current flats or null, society by RLS; 404 otherwise |
| N6–N10 settings, code, test | the person | session member; Preferences per member and society (AC-9.5) |
| N11–N12 devices | the person, mobile session | session member and session id; installation id only addresses own rows |
| N13–N14 | Admin, Treasurer | society of the session |
| N15–N16 log | Admin all; Treasurer `BILLS_PAYMENTS`, `COMMITTEE_ALERTS` | society; category filter by permission; addresses masked; no tokens; texts as sent (committee may see these flat figures, `DUES_VIEW`) |
| E1–E4 | Admin, Treasurer | society; flats by id under RLS; `CallerCheck.requireStillAllowed(DUES_REMIND)` after the lock |
| Money Recipients and Values | — | only `BillingNotificationAudience` (5.8); tenant never sees opening dues, advance, older bills (BR-6) |
| Device token, e-mail code | server only | token never in an answer, log, attempt or audit; code only as HMAC, secret Value never stored |

### 7.3 Other rules
- All F-010 data is under RLS and tested as `hsp_app` (AC-18.2): `NotificationIsolationIT` with two societies for every table and every N/E endpoint.
- Request keys and Source ids are UUID- or date-based; no free text in keys.
- E-mail headers: From name and subject neutralised to one line; `InternetAddress` encodes; To is exactly one confirmed address (AC-3.4).
- Push and e-mail bodies come only from Templates + Values; no free text of a person goes into F-010 types now; later free text (F-009 comments) uses `multiLineText` and the same cleaning.
- The recording push sender and the mail catcher are refused in strict profiles (`NotificationChannelGuard`, AC-19.3): `hsp.notification.push.mode=recording` or a mail host `localhost`, `127.0.0.1`, `::1`, `mailpit` with a strict profile → start stops with a message.

### 7.4 Logs and audit (AC-18.3, AC-18.5)
- Log lines: request id, type, Source kind and id, society id, Delivery id, Channel, status, reason code. Never: title, body, address, token, code, Value. `SafeMessageText` warning names type and Placeholder only. `FcmPushSender`/`ApnsPushSender` never log the request or answer body.
- Audit: `DUES_REMINDER_SENT` (target `flat` or `dues_list`; detail `flats`, `recipients`, `kind: ONE|BULK`), `NOTIFICATION_SETTINGS_CHANGED` (`field`, `from`, `to`), `EMAIL_CONFIRMED` (target `member`, no detail). Actor from `AuditLog.currentActor()`.

---

## 8. Jobs, events, integrations
### 8.1 Feature hooks (all in the feature's existing transaction)
| Where | What | Key |
|---|---|---|
| `BillRunService.doRun`, after `charges.issue` | `requestAll` one `BILL_ISSUED` per bill of the run (`BillRepository.idsAndFlatsOfRun(runId)`, one query) | `bill:<id>` |
| `BillRunService.recordFailure`, trigger `SYSTEM` only | `request(BILL_RUN_FAILED)` (manual failures are shown on screen, R-10) | `month:<m>:<today>` |
| `PaymentService.record`, only when `created` (not an idempotent replay) | `request(PAYMENT_RECORDED)` | `payment:<id>` |
| `PaymentService.reverse` | `request(PAYMENT_REVERSED)`, `reversalKind` as label key `notification.reversalKind.<KIND>` (the typed reason is never included) | `payment:<id>` |
| `DuesReminderService.sendOne/sendMany` (E2, E4) | `requestNow(DUES_REMINDER)` per flat | `flat:<id>:<formKey>` |
| `DuesReminderJob` | `requestAll(DUES_OVERDUE …)`, `requestAll(DUES_DUE_SOON …)` | 3.6 |
| `EmailConfirmationService`, `TestNotificationService` | `requestNow` | 3.6 |
Bill cancellation, late-fee waiver, opening-balance changes send nothing (Q4, E-10).

### 8.2 Scheduled jobs
| Job | When | What |
|---|---|---|
| `NotificationWorker` | every 5 s + wake after commit | 5.3 |
| `DuesReminderJob` (billing) | 10:00 IST daily (`hsp.billing.dues-reminder-cron`), not after start; off in tests | per society (function, `runAs`): settings; `AdvisoryLock.lock("dues-reminder:" + society)`; flats with live overdue dues (from `FlatDueRepository.sumPerFlat` as `DuesListService`): send `DUES_OVERDUE` when no `DUES_OVERDUE` in the last `overdueRepeatDays` days and no Dues reminder in the last 24 h (R-3); then bills with `due_date = today + dueSoonDays` and outstanding > 0 whose flat had no Dues reminder in the last 24 h and was not reminded today: `DUES_DUE_SOON`. Writes requests only; Recipients and amounts at processing (AC-16.6: a payment before processing removes the reminder) |
| `NotificationCleanupJob` | 03:45 IST daily | `purge_old_notifications()` (one call, all societies); log the count |

### 8.3 Events
- `SessionsEnded(personId, sessionIds)` (auth → notification, same transaction): deletes registrations of those sessions.
- `AccessEnded` (existing) already ends all sessions → `SessionsEnded`.

### 8.4 Settings (README lists them; `.env.example` gets the local ones; none in git, AC-19.1)
| Property | Env | Default |
|---|---|---|
| `hsp.notification.worker-enabled` | — | true (false in tests) |
| `hsp.notification.async` | — | true (false in tests) |
| `hsp.notification.approved-languages` | `HSP_NOTIFICATION_LANGUAGES` | `en` (Q11; set `en,hi,mr` after approval) |
| `hsp.notification.email.enabled` | `HSP_MAIL_ENABLED` | local/dev/test true (Mailpit) |
| `hsp.notification.email.from-address` | `HSP_MAIL_FROM` | local `no-reply@hsp.local` |
| `hsp.notification.email.daily-limit` | `HSP_MAIL_DAILY_LIMIT` | 2000 |
| `spring.mail.host/port/username/password` | `MAIL_HOST`, `MAIL_SMTP_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | local Mailpit |
| `hsp.notification.push.mode` | `HSP_PUSH_MODE` | `recording` (local/test/dev), `providers` (staging/prod) |
| `hsp.notification.push.fcm.project-id`, `.credentials-file` | `HSP_FCM_PROJECT_ID`, `HSP_FCM_CREDENTIALS_FILE` | none |
| `hsp.notification.push.apns.*` | `HSP_APNS_KEY_FILE`, `HSP_APNS_KEY_ID`, `HSP_APNS_TEAM_ID`, `HSP_APNS_TOPIC`, `HSP_APNS_PRODUCTION` | none |
| `hsp.billing.dues-reminder-enabled`, `-cron` | — | true, `0 0 10 * * *` (false in tests) |
Start-up line (AC-19.2): `Notification channels: in-app on, e-mail <on|off: reason>, push <recording|FCM|FCM+APNs|off>`. Missing provider settings never stop the start; the mail catcher or recording push in a strict profile does (AC-19.3).

---

## 9. Instructions for the developer
Work in this order; commit per task (`F-010: dev — T-A1 V18 notification tables`). Run `./mvnw verify` and `pnpm test` at the end of each slice; ADR-011 lighter checks apply (Playwright flows at phase end, except the one flow named in T-END).

### 9.1 Tasks
| Task | Description | Satisfies | Est. (days) |
|---|---|---|---|
| **Slice A: core and inbox** | | | **9.25** |
| T-A1 | Copy `design-sql/V18__notifications.sql`; entities + repositories; `RlsInventoryIT` lines (4.3); `GuardRails` and ADR-007 lists (`NotificationStore`, `DeviceStore` direct SQL; `NotificationWorker` `runAs`; narrow paths of 4.2; `SqlNameRules.ONLY_IN` for the four function names); `HealthAndFlywayIT` version list | AC-18.2, C-1 | 1.0 |
| T-A2 | `api` package (2.2), `NotificationCatalogue` with start checks, F-010 own types and categories, `DefaultNotificationService.request/requestAll/requestNow`, `NotificationStore` insert `ON CONFLICT`, after-commit wake, `Permission` + 5, `RolePermissions`, `AuditAction` + 3, `ErrorCode` + 7, `Role.COMMITTEE` | AC-1.1, 1.2, 1.3 | 1.25 |
| T-A3 | `RecipientFinder` + three resolvers; `NotificationContacts` (people), `FlatRecipients` (flat) with the shared `visibleFrom`; Active filter; de-duplication; `NotificationAudience` SPI | AC-1.5, E-1, E-2, E-3 | 1.0 |
| T-A4 | `TemplateCatalogue` + `notifications*.properties` (en + hi/mr drafts) for the 9 types, `TemplateRenderer`, `ValueFormatter`, `DateText` (moved from `DocumentService`), `TextRules.neutralise`, `SafeMessageText`, `PushText`; tests incl. `safe-text.json`, `format-cases.json`, `I18nTranslationsTest` for the new bundle | AC-2.1–2.6, 3.1, 3.2, 3.5, 3.6 | 1.25 |
| T-A5 | `NotificationProcessor` (batch claim, expansion, FAILED on template error), `ChannelPlanner`, `DeliveryWorker` (claim, lease, attempts, `RetryPolicy`, interruption rule, pool, 10 s), `ChannelSender` SPI, `NotificationWorker` (wake, poll, `runAs`), `NotificationDispatcher`, `NotificationTestSupport` | AC-1.4, 8.1–8.8 | 2.0 |
| T-A6 | Inbox API N1–N5, BR-17 filter, `NotificationSourceAccess` SPI, `NotificationReadState` | AC-4.1–4.9 (API) | 0.75 |
| T-A7 | Shared api/hooks/format/menu/i18n for the inbox; web bell + inbox + item pages; mobile inbox screens + count on home | AC-4.1–4.6, 4.9 (screens) | 1.5 |
| T-A8 | `NotificationCleanupJob` + purge; `NotificationIsolationIT` (two societies, `hsp_app`), log-content test | AC-4.10, 13.5, 18.2, 18.3, 18.4 | 0.5 |
| **Slice B: e-mail** | | | **3.25** |
| T-B1 | `EmailSender`, `EmailComposer` (text + HTML, From, footer), error mapping, timeouts, daily cap, masked address; `ChannelSetup` + start-up line; `NotificationChannelGuard` | AC-3.3, 3.4, 5.1–5.4, 5.6, 18.6, 19.2, 19.3 | 1.25 |
| T-B2 | `Person.emailConfirmedAt`, `setEmail` reset, `EmailConfirmationService` (N8, N9), transient Values via the dispatcher, `MeDto.emailConfirmed`, audit | AC-6.1–6.7 | 1.0 |
| T-B3 | Web + mobile `EmailConfirmSection` in the profile | AC-6.1, 6.3, 6.4 (screens) | 0.75 |
| T-B4 | `NotificationMailpitIT` (real Mailpit container as `MailCatcherIT`), README + `.env.example` settings, secret scan stays green | AC-5.5, 19.1, 19.4 | 0.25 |
| **Slice C: push** | | | **4.75** |
| T-C1 | `DeviceStore`, `DeviceRegistrationService` (N11, N12), release elsewhere, max 10, `SessionsEnded` event + listener | AC-7.1 (API), 7.4, 7.7 | 1.0 |
| T-C2 | `PushChannelSender`, `RecordingPushSender`, `FcmPushSender` (JWT with nimbus, RestClient, error mapping) tested against a local fake HTTP server | AC-7.2, 7.5, 7.6, 7.8, 8.3, 8.6, 19.4 | 1.25 |
| T-C3 | `ApnsPushSender` (cut option → a new backlog item for the Manager, with DC-10; see 13.1 R-4) | AC-7.2 (iOS) | 0.75 |
| T-C4 | `QuietHours`, Held → 07:00, Already read, 10 per hour, Urgent bypass with a test-only type `TEST_URGENT` (src/test) | AC-10.1–10.4 | 0.5 |
| T-C5 | Mobile `expo-notifications`: plugin, `push.ts` registration, token refresh, tap → item (login first), logout unregister, Expo Go fallback, jest mock | AC-7.1, 7.3, 7.4 (phone) | 1.25 |
| **Slice D: settings, test, log** | | | **3.5** |
| T-D2 | (first in slice D, before slice E) Society settings N13, N14 + web `ReminderSettingsSection` in billing settings | AC-11.1–11.4 | 0.75 |
| T-D1 | Preferences N6, N7 (`PreferenceService`), web + mobile `NotificationSettingsSection` | AC-9.1–9.6 | 1.0 |
| T-D3 | Test message N10 (sync send) + web/mobile button and result | AC-12.1–12.3 | 0.5 |
| T-D4 | Log N15, N16 + web `NotificationLogScreen`; `FlatAccount.lastReminder` + its line on web and phone | AC-13.1–13.4, 13.6 | 1.25 |
| **Slice E: money types** (Manager 2026-12-21: + T-E0, T-E0b) | | | **7.45** (design 5.5) |
| T-E0 (Manager, slice A review 4a, 4b, 4e, 5) | V19 `audience_relations`, relation-bound categories, R-6a inbox filter; UNKNOWN_TYPE stays PENDING with backoff, FAILED after 24 h; clear `placeholder_values` of DONE requests; turn round the three named tests; README runbook line | SEC-1, SEC-2, OBS-2 (slice A) | 1.5 |
| T-E0b (Manager, slices B to D review B4, B5) | SEC-5 daily e-mail slot only for a started call (worker and dispatcher), repro test on; SEC-4 `starttls.required` + `checkserveridentity` in prod / staging, README, test; M-1 start check `lease > 2 x send-wait` | SEC-4, SEC-5, M-1 | 0.45 |
| T-E1 | `BillingNotificationTypes`, `BillingNotificationAudience`, `MyDuesService.flatDues` extraction, `BillingSourceAccess`; society switches; replace slice D string constants (Treasurer categories, `DUES_*`) (Manager B4 f) | AC-14.4, 14.5, 17.5–17.7, 4.6 (money sources) | 1.25 |
| T-E2 | Hooks of 8.1 in `BillRunService` and `PaymentService`; `NotificationTimingIT` (2,000 flats: run ≤ +20 %, inbox ≤ 1 min, deliveries leave Queued ≤ 15 min) | AC-1.6, 17.1–17.4 | 0.75 |
| T-E3 | `DuesReminderText` + `reminder-text.json` fixture + parity tests; `DuesReminderService.preview/sendOne` (E1, E2), lock, 24 h rule, audit | AC-14.1–14.3, 14.6–14.8, D-4 | 1.0 |
| T-E4 | `DuesListService.flatIds`, E3, E4 (500 cap, skips, one audit) | AC-15.1–15.5 | 0.5 |
| T-E5 | `DuesReminderJob` + `societies_with_auto_dues_reminders` + `BillingSocietyStore` method; timing test 2,000 flats ≤ 5 min | AC-10.5, 16.1–16.7 | 1.0 |
| T-E6 | Web `SendReminderDialog`, `BulkReminderDialog`; mobile `SendReminderSheet` | AC-14.1, 14.2, 14.6, 14.7, 15.1, 15.2 (screens) | 1.0 |
| **End** (Manager 2026-12-21: + OBS-2 guard, log link style) | | | **1.2** (design 1.0) |
| T-END | `FEATURE_REGISTRY.md` (blocks of 2.1, fix the "DuesService" row), `03-dev-notes.md` with the AC table, README settings; Manager additions: OBS-2 `NotificationChannelGuard` by address class (loopback, any-local, link-local), log type cell styled as a link; **Manager slice E review (2026-12-22, section E5):** SEC-7 fix (`NO_LONGER_LINKED`, turn round `sec7_…`, 0.25), AC-5.6 over every money type (0.05), S-40 recipients column (0.05), notes / Javadoc fixes; full `./mvnw verify`, `pnpm test`; **one Playwright flow** in the feature (Treasurer sends a reminder → owner sees it in the inbox → Open → My dues; tenant of the same flat sees his own amount) | all | 1.55 (design 1.0; + 0.2 slices B to D review; + 0.35 slice E review) |
| **Total** | | | **29.75** after the Manager additions (design 27.25; T-C3 built; slice E review + 0.35) |

### 9.2 Size and cut options
| Slice | Days | Cut option (requirements section 3) |
|---|---|---|
| A core + inbox | 9.25 | — |
| B e-mail | 3.25 | — |
| C push | 4.75 | T-C3 APNs (−0.75) → new backlog item (Manager) |
| D settings, test, log | 3.5 | US-13 log (−1.25), US-12 test (−0.5) |
| E money types | 5.5 | US-15 bulk (−0.5 backend, −0.4 web) |
| End | 1.0 | — |
| **Total** | **27.25** | up to −3.4 with all cuts |

### 9.3 Traps
1. **Never expand or send in the caller's transaction** except `requestNow`. `request` must stay one insert (bill-run budget).
2. **`request` outside a transaction is a bug**: `Propagation.MANDATORY`; tests cover it.
3. **`ON CONFLICT` target must be exactly `(society_id, type, request_key)`** (the index is not partial on purpose).
4. **Tenant amounts only from `MyDuesService.flatDues(link)`**; do not compute totals from `flat_due` in the audience; do not add an "Other dues" line; do not add an advance or opening line to any template (BR-6, F-005 SEC-1). Owner link wins on the same flat (`perFlat`).
5. **Do not read `Person` or `FlatLink` from the notification module**: use the ports (`NotificationContacts`, `FlatRecipients`); ArchUnit and `GuardRails` K17 refuse it.
6. **`runAs` only outside a transaction** (worker, job); `SocietyContext` listed per class.
7. **Interrupted sends are never retried** (R-1); a lease is 2 minutes, a provider call at most 10 s.
8. **Secret Values are never persisted**: check `placeholder_values` and `delivery.body` of `EMAIL_CONFIRMATION_CODE` in a test (no 6 digits of the code).
9. **Push token**: not in DTOs, `toString`, logs or attempts; `DeviceRegistration` record overrides `toString`.
10. **Quiet hours use `BusinessTime.ASIA_KOLKATA`** and the injected `Clock`; tests move the clock (`TimeTravelSupport`).
11. **The bill run at 06:00 IST is inside quiet hours**: pushes of `BILL_ISSUED` are Held till 07:00; inbox and e-mail are not. AC-1.6 counts Held as "left Queued".
12. **Dues reminder lock order**: `dues-reminder:<society>` is taken after the billing lock if both are needed (the job does not take the billing lock); never the other way round.
13. **`notifications.properties` is UTF-8** and read by `TemplateCatalogue`, not `MessageSource`.
14. **Expo Go**: `getDevicePushTokenAsync` throws on Android; catch it, log once, keep the inbox. CI `expo export` must not need Firebase files.
15. **Do not weaken F-004/F-005 tests**: the hooks add rows; tests that count audit rows or query counts per run may need the notification rows filtered, not the assertion removed.

### 9.4 F-004 / F-005 code that changes on purpose
`BillRunService` (2 calls), `PaymentService` (2 calls), `MyDuesService` (extract `flatDues`, no behaviour change), `DuesListService` (extract `flatIds`), `FlatAccount` (+ `lastReminder`), `FlatBillingFacts` (extract `visibleFrom`), `DocumentService` (use `DateText`), `BillingSocietyStore` (+1 method), `Person` (+ column), `SessionService` (+ event), `MeDto` (+ `emailConfirmed`), web/mobile `FlatAccountScreen`, `DuesListScreen`, `ProfileScreen`, `AppShell`, `BillingSettingsScreen`, `HomeScreen`.

---

## 10. Instructions for the tester
### 10.1 What to run
`./mvnw verify` (all unit and IT, Testcontainers as `hsp_app`), `pnpm test` (shared, web, mobile), the Playwright flow of T-END (once; full Playwright at phase end, ADR-011 and memory "lighter testing from F-006").

### 10.2 Check by hand, with your own data
1. Flat with opening dues ₹1,500.00, one bill ₹3,837.50 overdue, owner and tenant (tenant moved in after the opening date): send a reminder. Owner: ₹5,337.50, overdue line; tenant: ₹3,837.50 only, no "opening", "advance" or "other" word in inbox, push (recording) or e-mail (Mailpit). Compare each with that person's "My dues & payments" at that moment (AC-14.4, 14.5).
2. Same flat, society setting tenants Off: tenant gets nothing; preview lists the owner only.
3. Send twice within 24 h; double click; two browser tabs with the same form key (AC-14.6, 15.4).
4. Name of the society with `U+202E`, a zero-width space and a line break: e-mail From is one line, subject one line, nothing hidden (AC-3.1–3.4); log has one warning without the value.
5. Quiet hours: set the clock to 22:30 IST, record a payment: inbox now, e-mail now, push Held; read the item, move to 07:00: push Skipped "Already read" (AC-10.1, 10.3).
6. Stop the backend while Deliveries are Queued (FCM fake slow), start again: Queued ones go out, interrupted ones are Failed `INTERRUPTED`, nothing twice (AC-8.4).
7. Two backend instances on one database (two ports): 500 Deliveries, each sent once (recording sender count) (AC-8.5).
8. Language Marathi with `approved-languages=en,hi,mr`: Marathi text; with the default `en`: English (R-5).

### 10.3 Edge cases (requirements section 8)
E-1 to E-18 each need a test or a manual check; E-10 (bill cancelled after `BILL_ISSUED`: Open shows Cancelled bill), E-11 (record + reverse in one minute: two items in order), E-16 (tenant with opening dues on the flat) are mandatory automated.

### 10.4 Concurrency (ten rounds each)
Bulk reminder twice in parallel with the same and with different form keys; worker on two servers; a reminder sent while the job runs.

### 10.5 Screens
390 px phone width for inbox, settings table (stack), send-reminder sheet; web 1280 px; Hindi and Marathi labels fit.

## 11. Instructions for the security tester
### 11.1 Access matrix
All N and E endpoints × six roles + no login + another society (expect 401/403/404 as section 7); inbox item ids of another person (404); log categories as Treasurer.
### 11.2 Database as `hsp_app`
Every new table without a bound society (no rows), with society A reading B (no rows), the four functions (ids/counts only; `release_push_token` without society fails, with a forged hash format fails); `email_daily_count` no DELETE.
### 11.3 Privacy of money
Repeat F-005 SEC-1 attacks on notifications: tenant reminder, due-soon, bill and payment notifications, inbox "Open" of an older bill, a new owner (owner since), an owner of one flat and tenant of another (`PaymentsRound3TesterIT` world), a family member, a former owner. Try to work out opening dues or advance from any tenant text (residual-risk statement required).
### 11.4 Injection
Hostile Values in every Placeholder (HTML, header injection, Cc/Cf, very long); request key and Source id tampering through the API (none accepted from clients except form keys).
### 11.5 Secrets and logs
Push token, code and address never in answers, logs, audit, attempt rows; secret scan; strict profile refuses the mail catcher and the recording sender.
### 11.6 Limits
429 with `retryAt` for codes, tests and reminders; no way around through another session or a second society.

## 12. Manager's sign-off checklist
- 120 of 120 ACs with task, code and test (section 14), plus DC-10 recorded "not passed until run" (B-007).
- `NotificationTimingIT` numbers (run +x %, inbox seconds, delivery minutes) and the reminder job timing in the dev notes.
- `RlsInventoryIT`, `PermissionMatrixIT`, `NotificationIsolationIT` green as `hsp_app`.
- Tenant privacy (11.3) passed by the security tester, with a statement on residual risk.
- ADR-016 accepted; ADR-007 and ADR-012 amendments present; registry rows added.
- Refinements R-1 to R-12 (13.1) accepted or changed.

## 13. Risks and refinements
### 13.1 Refinements for the Manager (no product-owner question needed; each checked against 4a, BR-5, BR-6)
| # | Refinement | Why | Visibility check (4a, BR-5, BR-6) |
|---|---|---|---|
| R-1 | A send interrupted by a server stop (claimed, no result) becomes `FAILED INTERRUPTED` and is not retried (at most once) | AC-8.4 "Sent never sent again" and AC-8.5 cannot both hold with "retry the unknown"; providers have no idempotency key. The window is ≤ 10 s per stop; the Inbox item exists | no effect |
| R-2 | `EMAIL_CONFIRMATION_CODE` retries after 5 s and 20 s in memory (not 1/5/30 min) and is lost on restart | The code is never stored readable (AC-6.6) and lives 15 min; the person can ask again (3 per hour) | no effect |
| R-3 | Overdue cadence counts from the last `DUES_OVERDUE` to the flat; when overdue and due-soon fall on the same day, overdue wins and due-soon for that bill is not sent later | BR-13 "one Dues reminder per flat per 24 h" + "once per bill" leave the same-day case open | per-recipient amounts unchanged; no extra figure |
| R-4 | iOS push through APNs directly (FCM cannot address the native iOS token); `ApnsPushSender` built in T-C3, or cut to a new backlog item (Manager) with DC-10 | Stack row "FCM (push)" becomes "FCM (Android) + APNs (iOS)" in ADR-016 / CLAUDE.md note | no effect |
| R-5 | Hindi and Marathi notification Templates are drafts and used only when listed in `hsp.notification.approved-languages` (default `en`) | Q11 default ("until then English is used"); AC-2.2 holds once approved; tests run with all three | no effect |
| R-6 | Inbox items of a flat disappear for a person as soon as he has **no** current link to that flat (any relation) | BR-17, Q19; a person who stays as Family member after selling keeps them (he still lives there) | Family member then sees old money items of his former ownership? **No**: items stay only while he has a current link; money items were his own as owner. Checked: shows nothing he was not sent |
| R-7 | The daily e-mail limit is per installation (all servers share one counter) | "per server" in BR-13 means the deployment | no effect |
| R-8 | `BILL_RUN_FAILED` only for automatic runs | AC-17.4 says "automatic"; a manual failure is on the screen of the person who ran it | committee only |
| R-9 | Delivery texts (push cut, e-mail subject and text) are stored 90 days for the log (AC-13.4); the code is masked | "title and body as sent" | log readers are Admin/Treasurer who may see these flat figures (`DUES_VIEW`); Treasurer limited to money and committee categories |
| R-10 | `requestNow` (synchronous expansion) for the dues reminder and the test message | exact "sent to n people" (AC-14.3) and per-Channel result (AC-12.2) | same audience code as the async path |
| R-11 | S-40 preview shows the English text with the **committee's** figures of the flat | AC-14.2 "the English text"; each person then gets his own figures (note on screen) | committee may see all figures of the flat (`DUES_VIEW`); the preview is never shown to residents |
| R-12 | Device registration is per society; a phone logged into another society releases the token in the first | one phone, one logged-in person (E-8) | no effect |

### 13.2 Risks
| Risk | Effect | Mitigation |
|---|---|---|
| Size (27.25 days, web + mobile + two providers) | Phase 1 second batch later | Cut options 9.2; slices A–B–D2 give a usable service first |
| Real push not checkable on phones now (Q13: Expo Go, no Android Studio, no Apple membership, no Firebase project) | Push proven by tests only | Recording sender, fake FCM/APNs HTTP servers in tests; DC-10 in B-007; EAS development build when the phone checks start |
| Tenant privacy (BR-6) repeats F-005 SEC-1 | Medium finding late | One audience class; tests 10.2-1 and 11.3; Trap 4 |
| Two copies of the reminder wording | Drift | Parity test + shared fixture (D-4) |
| Worker load on a large society | Slow inbox | Batches of 50, set-based resolution, partial indexes; `NotificationTimingIT` |
| FCM OAuth hand-written with nimbus | Credentials bug only visible on a real server | Unit tests against Google's documented JWT claims; fake token endpoint; DC-10 |

## 14. Every AC: task, place, test (120 rows)
Test classes are new unless marked (existing). `NTS` = `NotificationTestSupport`.
| AC | Task(s) | Endpoint / screen / class | Test |
|---|---|---|---|
| AC-1.1 | T-A2, T-A5 | `NotificationService.request`, `NotificationProcessor` | `NotificationRequestIT.oneNotificationPerRecipientWithInboxAndDeliveries` |
| AC-1.2 | T-A2 | MANDATORY tx, outbox row | `NotificationRequestIT.rolledBackChangeLeavesNoRequest` |
| AC-1.3 | T-A2, T-A5 | `ON CONFLICT`, `ux_notification_recipient` | `NotificationRequestIT.sameKeyTwiceGivesOneNotificationEach` |
| AC-1.4 | T-A5 | FAILED `TEMPLATE_ERROR`, log line | `NotificationRequestIT.brokenTemplateKeepsFeatureChangeAndLogsTypeAndSource` |
| AC-1.5 | T-A3 | `RecipientFinder`, ports | `RecipientFinderIT` (deactivated, invited, ended link, double match) |
| AC-1.6 | T-E2 | bill run hook, worker | `NotificationTimingIT` |
| AC-2.1 | T-A4 | `TemplateCatalogue` start check | `TemplateCatalogueTest.everyTypeHasEveryChannelInThreeLanguages` |
| AC-2.2 | T-A4 | language choice, fallback | `TemplateRendererTest.recipientLanguageElseEnglishNeverAKey` |
| AC-2.3 | T-A4 | `ValueFormatter`, `DateText` | `ValueFormatterTest` + `format-cases.json` (Vitest + JUnit) |
| AC-2.4 | T-A4, T-A5 | `TemplateException` | `TemplateCatalogueTest.placeholderWithoutValueIsATemplateError`, `NotificationRequestIT` |
| AC-2.5 | T-A4 | `PushText` | `PushTextTest` |
| AC-2.6 | T-A4 | bundle parity | `I18nTranslationsTest` (existing, extended), `translations.test.ts` (existing) |
| AC-3.1 | T-A4 | `SafeMessageText`, `TextRules.neutralise` | `SafeMessageTextTest` (fixture) |
| AC-3.2 | T-A4 | line-break rule | `SafeMessageTextTest.lineBreaksOnlyInMultiLineBodies` |
| AC-3.3 | T-B1 | `EmailComposer` HTML escape | `EmailComposerTest.markupIsPlainText` |
| AC-3.4 | T-B1 | From and subject | `EmailComposerTest.headersStayOneLine` |
| AC-3.5 | T-A4 | warning line | `SafeMessageTextTest.oneWarningWithTypeAndPlaceholderOnly` (log capture) |
| AC-3.6 | T-A4 | fixture | `SafeMessageTextTest.everyFixtureCase` |
| AC-4.1 | T-A6, T-A7 | N1; S-34 web + phone | `InboxIT.newestFirstTwentyPerPage`; `InboxScreen.test.tsx` (web, mobile) |
| AC-4.2 | T-A7 | N2; bell, home count | `NotificationBell.test.tsx` (99+, refetch), mobile `HomeScreen.test.tsx` (existing, extended) |
| AC-4.3 | T-A6, T-A7 | N4; item screen | `InboxIT.openingMarksRead`; `InboxItemScreen.test.tsx` |
| AC-4.4 | T-A6, T-A7 | N5 | `InboxIT.markAllRead` |
| AC-4.5 | T-A6, T-A7 | N1 filters | `InboxIT.unreadOnlyAndCategory` |
| AC-4.6 | T-A6, T-E1 | `source.available`, `BillingSourceAccess` | `InboxSourceIT.noLongerAvailableShowsNoSourceData`; `InboxItemScreen.test.tsx` |
| AC-4.7 | T-A6 | BR-17 filter | `InboxIT.itemsOfAnEndedLinkAreHidden` |
| AC-4.8 | T-A6 | 404 | `InboxIT.anotherPersonsItemIsNotFoundAlsoForTheCommittee` |
| AC-4.9 | T-A7 | empty text | `InboxScreen.test.tsx` |
| AC-4.10 | T-A8 | purge | `NotificationRetentionIT.inboxAfterTwelveMonths` |
| AC-5.1 | T-B1 | `EmailSender` | `EmailDeliveryIT.textAndHtmlInRecipientLanguage` |
| AC-5.2 | T-B1 | From, no Reply-To | `EmailComposerTest.senderIsSocietyViaHsp` |
| AC-5.3 | T-B1 | footer | `EmailComposerTest.footerPlainLinkNoTokenNoImage` |
| AC-5.4 | T-B1 | `ChannelPlanner` | `EmailDeliveryIT.skippedWithoutConfirmedAddress` |
| AC-5.5 | T-B4 | Mailpit | `NotificationMailpitIT` |
| AC-5.6 | T-B1, T-E1 | Values of all types | `EmailComposerTest.noMobileNoOtherResidentName` (all types) |
| AC-6.1 | T-B2, T-B3 | `MeDto.emailConfirmed`; profile | `EmailConfirmationIT.notConfirmedByDefault`; `EmailConfirmSection.test.tsx` (web, mobile) |
| AC-6.2 | T-B2 | N8 | `EmailConfirmationIT.sixDigitCodeEmailOnlyNoInbox` |
| AC-6.3 | T-B2, T-B3 | N9 | `EmailConfirmationIT.rightWrongAndFiveWrong` |
| AC-6.4 | T-B2, T-B3 | limit | `EmailConfirmationIT.fourthCodeInAnHourIs429WithRetryAt` |
| AC-6.5 | T-B2 | `Person.setEmail` | `EmailConfirmationIT.changedAddressIsNotConfirmedAgain` (own and invite) |
| AC-6.6 | T-B2 | HMAC, audit | `EmailConfirmationIT.codeNeverStoredLoggedOrAudited` |
| AC-6.7 | T-B2 | no unique address | `EmailConfirmationIT.twoPersonsSameAddress` |
| AC-7.1 | T-C1, T-C5 | N11; `push.ts` | `DeviceRegistrationIT.registers`; `push.test.ts` (refused permission registers nothing) |
| AC-7.2 | T-C2, T-C3 | `PushChannelSender` | `PushDeliveryIT.everyPhoneInLanguage`; `ApnsPushSenderTest` |
| AC-7.3 | T-C5 | tap handler | `push.test.ts.tapOpensItemAfterLogin` |
| AC-7.4 | T-C1, T-C5 | `SessionsEnded`, N12, release | `DeviceRegistrationIT.logoutLogoutAllDeactivationOtherPerson` |
| AC-7.5 | T-C2 | invalid token | `FcmPushSenderTest.unregisteredRemovesRegistration`, `PushDeliveryIT` |
| AC-7.6 | T-C2 | `NO_DEVICE` | `PushDeliveryIT.noPhoneIsSkipped` |
| AC-7.7 | T-C1 | max 10 | `DeviceRegistrationIT.eleventhRemovesOldest` |
| AC-7.8 | T-C2 | payload | `FcmPushSenderTest.payloadOnlyTitleBodyAndItemId`, `ApnsPushSenderTest` |
| AC-8.1 | T-A5 | statuses | `DeliveryWorkerIT.statusesAndReasons` |
| AC-8.2 | T-A5 | `RetryPolicy` | `DeliveryWorkerIT.retriesAfter1_5_30ThenFailed` |
| AC-8.3 | T-A5, T-C2 | permanent | `DeliveryWorkerIT.permanentFailureNoRetry` |
| AC-8.4 | T-A5 | restart, interruption | `DeliveryWorkerIT.afterRestartQueuedGoOutInterruptedNever` |
| AC-8.5 | T-A5 | SKIP LOCKED | `DeliveryWorkerTwoServersIT` (two workers, 500 deliveries) |
| AC-8.6 | T-A5, T-C2 | 10 s, worker threads | `SlowProviderIT.paymentNotSlowerWithStuckProvider` |
| AC-8.7 | T-A5 | attempt rows | `DeliveryWorkerIT.attemptHasNoTextAddressOrToken` |
| AC-8.8 | T-A5 | inbox independent | `DeliveryWorkerIT.inboxStaysWhenBothFail` |
| AC-9.1 | T-D1 | N6; S-36 | `PreferencesIT.categoriesByRole`; `NotificationSettingsSection.test.tsx` |
| AC-9.2 | T-D1 | `ChannelPlanner` | `PreferencesIT.pushOffSkipsButInboxMade` |
| AC-9.3 | T-D1 | locked | `PreferencesIT.accountLocked` (PUT refused) |
| AC-9.4 | T-D1 | defaults | `PreferencesIT.newPersonAllOn` |
| AC-9.5 | T-D1 | own only | `PreferencesIT.committeeCannotSeeOrChange` |
| AC-9.6 | T-D1 | `shownTo` | `PreferencesIT.committeeAlertsOnlyAdminTreasurer` |
| AC-10.1 | T-C4 | `QuietHours` | `QuietHoursIT.heldUntilSeven` |
| AC-10.2 | T-C4 | Urgent | `QuietHoursIT.urgentGoesAtOnceEvenIfOff` (`TEST_URGENT`) |
| AC-10.3 | T-C4 | Already read | `QuietHoursIT.readBeforeSevenIsSkipped` |
| AC-10.4 | T-C4 | 10/hour | `QuietHoursIT.eleventhNormalPushTooMany` |
| AC-10.5 | T-E5 | job cron | `DuesReminderJobTest.cronIsTenIst` + `DuesReminderJobIT` |
| AC-11.1 | T-D2 | N13, N14; S-38 | `SocietyNotificationSettingsIT.defaultsAndRanges`; `ReminderSettingsSection.test.tsx` |
| AC-11.2 | T-D2 | version, audit | `SocietyNotificationSettingsIT.concurrentChangeAndAudit` |
| AC-11.3 | T-D2 | 403, menu | `PermissionMatrixIT` (existing, extended); `BillingSettingsScreen.test.tsx` (existing, extended) |
| AC-11.4 | T-D2, T-B1 | `channels` | `SocietyNotificationSettingsIT.channelsSetUpOrNot` |
| AC-12.1 | T-D3 | N10 | `TestNotificationIT.allChannelsAtOnceIgnoringSwitchesAndQuietHours` |
| AC-12.2 | T-D3 | results | `TestNotificationIT.resultPerChannelWithReason`; profile tests (web, mobile) |
| AC-12.3 | T-D3 | limit | `TestNotificationIT.fourthInAnHourRefused` |
| AC-13.1 | T-D4 | N15; S-39 | `NotificationLogIT.filtersSearchPaging`; `NotificationLogScreen.test.tsx` |
| AC-13.2 | T-D4 | `_ALL` permission | `NotificationLogIT.treasurerSeesMoneyAndCommitteeOnly` |
| AC-13.3 | T-D4 | 403, menu | `PermissionMatrixIT`; `menu.test.ts` (existing, extended) |
| AC-13.4 | T-D4 | N16 | `NotificationLogIT.detailMaskedNoToken` |
| AC-13.5 | T-A8 | purge | `NotificationRetentionIT.logAfterNinetyDays` |
| AC-13.6 | T-D4 | `FlatAccount.lastReminder` | `DuesReminderIT.lastReminderOnFlatAccount`; `FlatAccountScreen.test.tsx` (existing, extended) |
| AC-14.1 | T-E3, T-E6 | E1; S-40 | `DuesReminderIT.offeredOnlyWithDuesToAdminTreasurer`; `SendReminderDialog.test.tsx`, mobile `SendReminderSheet.test.tsx` |
| AC-14.2 | T-E3, T-E6 | `FlatReminderPreview` | `DuesReminderIT.previewRecipientsChannelsTextNote` |
| AC-14.3 | T-E3 | E2, `requestNow` | `DuesReminderIT.sentWithF005WordingAndCount` |
| AC-14.4 | T-E1, T-E3 | audience = `MyDuesService.flatDues` | `DuesReminderIT.amountsEqualMyDuesPerRecipient`; `DuesReminderIT.zeroDuesRecipientGetsNone` |
| AC-14.5 | T-E1 | audience | `DuesReminderTenantIT` (opening dues, advance, pre-move-in bill; no figure, no "other") |
| AC-14.6 | T-E3, T-E6 | 24 h rule | `DuesReminderIT.secondWithin24hRefusedWithNextTime` |
| AC-14.7 | T-E3, T-E6 | `NOBODY`, `NO_DUES` | `DuesReminderIT.nobodyToReceiveAndNoDues` |
| AC-14.8 | T-E3 | audit | `DuesReminderIT.auditWithoutText` |
| AC-15.1 | T-E4, T-E6 | E3; S-41 | `BulkDuesReminderIT.previewCounts`; `BulkReminderDialog.test.tsx` |
| AC-15.2 | T-E4 | E4 | `BulkDuesReminderIT.remindsRemainingAndListsSkips` |
| AC-15.3 | T-E4 | 500 cap | `BulkDuesReminderIT.moreThan500Refused` |
| AC-15.4 | T-E4 | keys + lock | `BulkDuesReminderIT.confirmTwiceNoFlatTwice` (parallel) |
| AC-15.5 | T-E4 | audit | `BulkDuesReminderIT.oneAuditRow` |
| AC-16.1 | T-E5 | due soon | `DuesReminderJobIT.dueSoonOncePerBill` |
| AC-16.2 | T-E5, T-E1 | overdue cadence | `DuesReminderJobIT.overdueFirstDayThenEveryMNever24h` |
| AC-16.3 | T-E5 | Off, no catch-up | `DuesReminderJobIT.offSendsNothingSwitchOnNoPastDays` |
| AC-16.4 | T-E5 | keys | `DuesReminderJobIT.twiceADayOnce` |
| AC-16.5 | T-E5 | per society | `DuesReminderJobIT.oneSocietyFailingOthersRun` |
| AC-16.6 | T-E1, T-E5 | processing-time amounts | `DuesReminderJobIT.paidBeforeProcessingNoReminder` |
| AC-16.7 | T-E5 | timing | `NotificationTimingIT.reminderJob2000FlatsUnderFiveMinutes` |
| AC-17.1 | T-E2 | bill run hook | `MoneyNotificationsIT.billIssuedOncePerBillToViewers` |
| AC-17.2 | T-E2 | payment hook | `MoneyNotificationsIT.paymentRecordedOpenShowsPayment` |
| AC-17.3 | T-E2 | reversal hook | `MoneyNotificationsIT.reversedWithKindNotReason` |
| AC-17.4 | T-E2 | failed run hook | `MoneyNotificationsIT.autoRunFailedOncePerDayToAdminTreasurer` |
| AC-17.5 | T-E1 | `RESIDENT_BILL_PAYMENT` | `MoneyNotificationsIT.residentSwitchOff` |
| AC-17.6 | T-E1 | `TENANTS`, visibility | `MoneyNotificationsIT.tenantSwitchAndMoveInDate` |
| AC-17.7 | T-E1 | relations | `MoneyNotificationsIT.familyNeverGetsMoney` |
| AC-18.1 | T-A2, T-D* | `@PreAuthorize` | `PermissionMatrixIT` (existing, extended), `NotificationSecurityIT` |
| AC-18.2 | T-A1, T-A8 | RLS | `RlsInventoryIT` (existing, extended), `NotificationIsolationIT` |
| AC-18.3 | T-A8 | logs, audit | `NotificationLogContentIT` (log capture over a full run) |
| AC-18.4 | T-A8 | purge | `NotificationRetentionIT` |
| AC-18.5 | T-B2, T-D2, T-E3 | audit actions | `NotificationAuditIT` |
| AC-18.6 | T-B1 | daily cap | `EmailDeliveryIT.dailyLimitSkipsAndOneLogLine` |
| AC-18.7 | T-B2, T-D3, T-E3 | 429 | `NotificationSecurityIT.limitsAnswer429WithRetryAt` |
| AC-19.1 | T-B4 | env only | CI gitleaks (existing); README check by the tester |
| AC-19.2 | T-B1 | start line, `NOT_SET_UP` | `NotificationChannelsStartIT` |
| AC-19.3 | T-B1 | guard | `NotificationChannelGuardTest` |
| AC-19.4 | T-C2, T-B4 | recording + Mailpit | `NotificationMailpitIT`, `PushDeliveryIT` (recording); CI without new secrets |
| AC-19.5 | — | DC-10 | **Not run** (B-007); recorded in dev notes |

Check: 6 + 6 + 6 + 10 + 6 + 7 + 8 + 8 + 6 + 5 + 4 + 3 + 6 + 8 + 5 + 7 + 7 + 7 + 5 = **120 rows**.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (base `housing_society_1`; no longer stacked: PR #20 is merged and in the branch) |
| **Ready to start?** | ✅ Yes: `02-design.md`, `design-sql/V18__notifications.sql` and ADR-016 exist; status Design done; Q1 to Q20 answered "defaults OK" |
| **Command** | `/next-step F-010` |
| **Waiting on you** | none for the build. Before the phone checks (DC-10): a Firebase project and, for iPhone, an Apple Developer membership (Q13). Manager: refinements R-1 to R-12 (13.1) |

The copy-paste prompt for the developer is in `HANDOFF.md` (architect → developer, 2026-12-21).
