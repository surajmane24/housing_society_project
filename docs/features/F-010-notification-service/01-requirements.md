# F-010 Notification service: Requirements
**Author:** business-analyst · **Date:** 2026-12-21 · **Version:** 1
**Branch:** `feature/F-010-notification-service`, stacked on `feature/F-005-payments-dues` (ADR-011): F-010 sends the F-005 dues reminders, and F-005 pull request #20 is not merged yet. **The F-010 pull request merges after PR #20.** **Update (architect, 2026-12-21):** PR #20 is merged and `origin/housing_society_1` is merged into this branch (`f2999bf`); the branch is no longer stacked and C-12 no longer applies. **Product owner, 2026-12-21: "defaults OK" for Q1 to Q20 (section 10).**
**Inputs:** `docs/PROJECT_PLAN.md` (§3 F-010 row with the 2026-12-21 addition, "Carried into F-003 and F-010" item O-S2, B-001, B-004, B-007, B-014, B-017, the F-025 row, the rows of every feature that depends on F-010), `docs/FEATURE_REGISTRY.md`, ADR-005, ADR-007, ADR-008, ADR-009, ADR-011, ADR-012, F-002 `01-requirements.md` (section 5 Person: e-mail not verified, language; section 7; Q6), F-003 `01-requirements.md` section 7 (ideas for F-010) and BR-17, F-004 `01-requirements.md` section 7 and Q17, F-005 `01-requirements.md` US-15, US-16, US-17, section 7, Q14, F-005 `06-manager-review.md` ruling 2 (tenant view), F-005 `HANDOFF.md` last note (manager, 2026-12-21).

---

## 0. Glossary (these names are used everywhere: requirements, design, code, tests, screens)
Every later feature, the architect and the developer use **exactly these names**. Code names in brackets are proposals for the architect; the business name is binding.

| Name | One-line definition |
|---|---|
| **Notification request** | What a feature hands to F-010 for one business event: a Notification type, a Source, a Recipient rule, the Values and a request key. One request can give many Notifications. |
| **Notification type** | A named kind of message, for example `DUES_REMINDER` or `PAYMENT_RECORDED`. It fixes the Category, the Priority, the Channels, the Templates and whether it is mandatory. The full list is the **type catalogue** (section 7). |
| **Category** | A group of Notification types that a person switches on or off together, for example "Bills & payments". |
| **Priority** | `Normal` or `Urgent`. Urgent ignores quiet hours and cannot be switched off for push (needed by F-014 and F-019; no F-010 type is Urgent). |
| **Channel** | The way a Notification reaches a person: `IN_APP` (the inbox), `PUSH` (phone app, through Firebase Cloud Messaging, FCM), `EMAIL`. Later: `SMS` (F-025), `WHATSAPP` (B-001). |
| **Template** | The text of one Notification type for one Channel in one language (English, Hindi, Marathi), with Placeholders. Push: title + body. E-mail: subject + body. Inbox: title + body. |
| **Placeholder / Value** | A named gap in a Template (`{flat}`, `{amount}`) and the Value the feature gives for it. |
| **Safe message text** | The O-S2 rule: Values never bring control or format characters (Unicode Cc and Cf) into a message (US-3). |
| **Source** | The record that caused the Notification (feature + record, for example "payment 4f2…"). Used for the "Open" link and for the request key. |
| **Recipient rule** | Who should get it, as a rule: named persons, the residents of a flat by link kind (Owner, Tenant, Family member), a society role (Society Admin, Treasurer, Committee member), later a wing, all residents, guards. |
| **Recipient** | One person found by the Recipient rule at the moment the request is processed. |
| **Notification** | One message for one Recipient from one Notification request. It has exactly one Inbox item and at most one Delivery per external Channel. |
| **Inbox item** | The in-app copy of a Notification. It is `Unread` or `Read`. Every Notification has one, whatever happens to push or e-mail. |
| **Delivery** | One Notification on one external Channel (push or e-mail). It has one Delivery status. |
| **Delivery attempt** | One try to hand a Delivery to the provider (FCM or the mail server), with time, result and reason code. |
| **Delivery status** | `Queued` (waiting), `Held` (waiting for the end of quiet hours), `Sent` (the provider accepted it), `Failed` (gave up, with reason), `Skipped` (not sent on purpose, with reason). HSP never knows whether a person read a push or an e-mail. |
| **Preference** | A person's switch, per Category and external Channel, On or Off. The inbox cannot be switched off. |
| **Society notification settings** | The society's switches: automatic dues reminders, their days, tenants included, bill and payment notifications to residents. |
| **Device registration** | One installed phone app, logged in as one person in one society, that may receive push. |
| **Quiet hours** | 22:00 to 07:00 Asia/Kolkata. Normal pushes are Held in that time. |
| **Dues reminder** | A Notification about money a flat owes. Three types: `DUES_REMINDER` (sent by hand by the committee), `DUES_DUE_SOON` (automatic, before the due date), `DUES_OVERDUE` (automatic, after it). |
| **Committee** | Society Admin, Treasurer, Committee member (F-002 roles). |

---

## 1. Goal & business value
One notification service that every feature uses to tell people what happened: in an **in-app inbox**, by **push** on the phone app and by **e-mail**, in English, Hindi or Marathi, with each person's own switches. The first real use is the money side: dues reminders, new bills and payment receipts, so that residents pay on time and the Treasurer stops chasing flats by hand. Because F-008, F-009, F-014, F-019 and later features all depend on it, the contract must be generic: a feature only names a type, a source, a recipient rule and values.

## 1a. How other features use F-010
Status of each type: **Now** = F-010 builds and tests it. **Later** = the owning feature adds the type to the catalogue (Templates, Category, Recipient rule); F-010's contract must already support what it needs (last column), so that no F-010 change is needed then.

| Feature | Phase | Notification types it needs (proposed names) | Recipients | Status | What the contract must support |
|---|---|---|---|---|---|
| **F-005** Payments & dues (Done) | 1 | `DUES_REMINDER` (manual), `DUES_DUE_SOON`, `DUES_OVERDUE`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED` | Owners and tenants of the flat who may see the item (`BillingVisibility`) | **Now** (plan 2026-12-21, F-005 Q14, F-005 section 7) | Recipient-specific Values (a tenant's amounts differ from an owner's); request key per flat and day |
| **F-004** Maintenance billing (Done) | 1 | `BILL_ISSUED`, `BILL_RUN_FAILED` | Bill: owners and tenants who may see it. Run failed: Society Admin, Treasurer | **Now** (F-004 Q17, default accepted 2026-12-18: "F-010 adds them") | Fan-out of up to about 6,000 Recipients from one bill run without slowing it (AC-1.6) |
| **F-010** itself | 1 | `EMAIL_CONFIRMATION_CODE`, `TEST_NOTIFICATION` | The person | **Now** | Mandatory types (cannot be switched off), e-mail-only types without an Inbox item |
| **F-003** Society structure (Done) | 0 | `FAMILY_MEMBER_ADDED` (→ Society Admin), `TENANCY_ENDING` (agreement ends in 30 days → Society Admin, primary owner), `ACCESS_ENDED` (move-out → the person) | Role, flat by link kind, named person | **Later** (F-003 section 7 "ideas"; Q15) | Not-before time (send in 30 days); a message to a person who just lost access (e-mail only) |
| **F-006** Extra / one-time charges | 1 | `CHARGE_ISSUED` | Owners and tenants who may see it | Later | Same as `BILL_ISSUED` |
| **F-007** Expense management | 1 | `EXPENSE_APPROVAL_NEEDED`, `EXPENSE_DECIDED` | The second admin; the person who entered it | Later | Recipient rule "society role except the requester" |
| **F-008** Notices & news | 1 | `NOTICE_PUBLISHED`, `NOTICE_URGENT` | All residents, a wing, the committee | Later | Recipient rule "all residents" and "wing"; fan-out to the whole society; line breaks in the body; read state of an Inbox item available to F-008 for its read receipts (D-13); Urgent priority |
| **F-009** Complaints / helpdesk | 1 | `COMPLAINT_RAISED`, `COMPLAINT_ASSIGNED`, `COMPLAINT_STATUS_CHANGED`, `COMPLAINT_COMMENT_ADDED`, `COMPLAINT_SLA_DUE` | Committee, assigned staff, the resident who raised it | Later | Not-before time (SLA reminders); free text Values (comments) through the Safe message text rule |
| **F-011** Advertisements | 1 | None planned. Ads are shown in the feed or banner, never pushed | — | — | Rule BR-19: no promotional push or e-mail without a separate opt-in Category (Off by default) |
| **F-012** Admin dashboard & reports | 1 | Optional `MONTHLY_SUMMARY` e-mail to the committee; reminder counts in the defaulters report | Committee | Later (not in the F-012 row; F-012 decides) | Read access to Delivery counts per flat (no texts) |
| **F-025** SMS delivery of login codes | 1 (date open) | Login codes stay on `LoginCodeSender` (Q17). F-025 adds the `SMS` Channel | — | Later | A Channel can be added without changing features; a Template can carry an external approved-template id (DLT) |
| **F-013** Online payments | 2 | `ONLINE_PAYMENT_RECEIVED`, `ONLINE_PAYMENT_FAILED` | Payer, owners and tenants who may see it | Later | Same as `PAYMENT_RECORDED` |
| **F-014** Visitor management | 2 | `VISITOR_AT_GATE` (approve / deny), `VISITOR_ENTERED`, `DELIVERY_AT_GATE` | Residents of the flat; guards | Later | **Urgent** priority, push within seconds, action buttons with an answer back to F-014 (contract hook only), Recipient rule "guards on duty", persons without a flat (Security guard role) |
| **F-015** Amenity booking | 2 | `BOOKING_CONFIRMED`, `BOOKING_CANCELLED`, `BOOKING_REMINDER` | The booker | Later | Not-before time |
| **F-016** Polls & voting | 2 | `POLL_OPENED`, `POLL_CLOSING_SOON`, `POLL_RESULT` | One per flat or all residents | Later | Recipient rule "one person per flat" (primary owner) |
| **F-017** Document repository | 2 | `NOC_REQUEST_DECIDED`, `DOCUMENT_PUBLISHED` | The requester; all residents | Later | — |
| **F-018** Events & calendar | 2 | `EVENT_PUBLISHED`, `EVENT_REMINDER` | All residents; those who answered RSVP | Later | Not-before time |
| **F-019** Resident directory & emergency | 2 | `SOS_ALERT` | Committee and guards | Later | **Urgent**, mandatory (cannot be switched off), ignores quiet hours |
| **B-001** WhatsApp | 2 | — | — | Later | `WHATSAPP` Channel with approved templates |
| **F-021** Staff & vendors | 3 | `CONTRACT_EXPIRING` (AMC) | Committee | Later | Not-before time |
| **F-023** Multi-society SaaS | 3 | — | — | Later | Every row scoped by society; a person in several societies has one inbox per society; per-society e-mail sender name |
| **B-017** (F-003/SEC-3) | 1 | Possible "confirm family member by code" | — | Later (to review, not in F-010) | — |

**F-010 delivers now:** the service itself (US-1 to US-13, US-18, US-19) and the types `DUES_REMINDER`, `DUES_DUE_SOON`, `DUES_OVERDUE`, `BILL_ISSUED`, `PAYMENT_RECORDED`, `PAYMENT_REVERSED`, `BILL_RUN_FAILED`, `EMAIL_CONFIRMATION_CODE`, `TEST_NOTIFICATION` (US-14 to US-17).
**The contract only has to support later:** Urgent priority (tested with a test-only type), not-before time, the recipient rules "wing", "all residents", "one per flat", "guards", action buttons, the SMS and WhatsApp Channels.

## 2. Roles affected
| Role | What changes for them |
|---|---|
| Society Admin | Inbox, own settings; society notification settings; notification log (all); send dues reminders; gets `BILL_RUN_FAILED` |
| Treasurer | Inbox, own settings; society notification settings; notification log (money Categories); send dues reminders; gets `BILL_RUN_FAILED` |
| Committee member | Inbox, own settings. No log, no reminders (F-005 permission table) |
| Resident – Owner | Inbox, own settings, push, e-mail; gets bill, payment and dues Notifications for his flats (from "owner since", F-005 US-16) |
| Resident – Tenant | Same as owner, but only for bills and payments he may see (from move-in), never opening dues or advance (F-005 ruling 2); only when the society includes tenants (Q6) |
| Family member | Inbox, own settings, push, e-mail. No bill, payment or dues Notifications (F-005: family sees no money data) |
| Security guard | Phase 2 (F-014). Not in F-010 |
| Operator (server set-up) | Sets the e-mail and Firebase credentials per server (US-19) |

## 3. User stories & acceptance criteria
**Slices** (proposal for the architect's estimate): **A** core and inbox: US-1 to US-4, US-8, US-18. **B** e-mail: US-5, US-6, US-19. **C** push: US-7, US-10. **D** settings, test and log: US-9, US-11, US-12, US-13. **E** money types: US-14 to US-17. Cut options if the estimate is too large: US-15 (bulk reminders), US-13 (log), US-12 (test message).

### US-1 One request for every feature
As a feature of HSP I want to hand one Notification request to one service so that every feature sends messages the same way.
- **AC-1.1** Given a feature makes a Notification request with a Notification type, a Source, a Recipient rule, Values and a request key, When the change that caused it is saved, Then F-010 creates one Notification per Recipient, each with one Inbox item and one Delivery for each external Channel of the type.
- **AC-1.2** Given the change that caused the request is not saved (error, rollback), Then no Notification exists and nothing is sent.
- **AC-1.3** Given the same request (same type, Source and request key) arrives twice (double click, retry, a job that runs twice), Then each Recipient still has exactly one Notification for it.
- **AC-1.4** Given F-010 cannot process a request (for example a broken Template), Then the feature's own change stays saved, nothing half-sent goes out for that Notification, and the log has the type and the Source id (no message text).
- **AC-1.5** Given a Recipient rule (named persons; residents of a flat by link kind; a society role), Then the Recipients are the persons who match at the moment the request is processed; Deactivated persons, Invited persons who never logged in, and persons whose link has ended are left out; a person who matches twice (owner and Treasurer) gets one Notification.
- **AC-1.6** Given a bill run for 2,000 flats (about 6,000 Recipients of `BILL_ISSUED`), Then the run takes at most 20 % longer than without notifications, every Inbox item exists within 1 minute after the run, and every Delivery has left `Queued` within 15 minutes (local set-up, stand-in senders).

### US-2 Templates in three languages
As a resident I want messages in my language so that I understand them.
- **AC-2.1** Given each Notification type of the type catalogue (section 7), Then it has a Template for each of its Channels in English, Hindi and Marathi.
- **AC-2.2** Given a Recipient's language in his profile (English, Hindi, Marathi), Then the Notification uses that language; if that Template is missing, English is used, never a key name or an empty text.
- **AC-2.3** Given money and date Values, Then amounts appear as in the app (₹ with Indian grouping and two decimals, ₹1,23,456.50) and dates as DD-MMM-YYYY in Asia/Kolkata (16-Dec-2026).
- **AC-2.4** Given a Template uses a Placeholder for which the request gives no Value, Then that Notification is not sent on any Channel and is logged as a template error; a test per type with its Values catches this before release.
- **AC-2.5** Given a push, Then the filled title has at most 65 characters and the body at most 240; a longer text is cut at a word end with "…". Inbox and e-mail keep the full text.
- **AC-2.6** Given the three languages, Then an automatic test keeps the same keys and the same Placeholders in English, Hindi and Marathi (as `translations.test.ts` and `I18nTranslationsTest` do).

### US-3 Safe message text (O-S2)
As the committee I want no hidden or control characters in messages so that a name cannot fake, hide or break a message.
- **AC-3.1** Given a Value contains a character of Unicode category Cc or Cf (NUL, tab, escape, U+202E right-to-left override, zero-width space, byte order mark), Then the character is removed before the Value goes into any Template, on every Channel; ZWNJ and ZWJ between two Devanagari characters stay (same exception as `@SafeText` / `TextRules`).
- **AC-3.2** Given a Value contains a line break, Then it is kept only in e-mail and inbox bodies of Values that allow line breaks, and becomes a space in push texts, titles and e-mail subjects.
- **AC-3.3** Given a Value contains HTML or markup (`<b>`, `<script>`, `&amp;`, `](http…)`), Then the e-mail and the inbox show it as plain text; nothing is run, linked or formatted.
- **AC-3.4** Given a society name or a Value with `"`, `,`, `<` or a line break, Then the e-mail "From" name and the subject each stay one header line; no Value can add a header or a recipient.
- **AC-3.5** Given a Value was changed by AC-3.1 or AC-3.2, Then the log has one warning with the type and the Placeholder name, not the Value.
- **AC-3.6** Given the shared fixture `packages/shared/test-fixtures/safe-text.json`, Then the Safe message text rule is tested against every bad and good case of it.

### US-4 My inbox
As any logged-in person I want an inbox in the app so that I see every message even without push or e-mail.
- **AC-4.1** Given I am logged in, When I open "Notifications" (web and phone), Then I see the Inbox items of my current society, newest first, 20 per page, each with Category icon, title, the start of the body, time ("10:32", "Yesterday" or the date) and an unread mark.
- **AC-4.2** Given unread items, Then the bell in the web header and the phone's menu or home screen show the unread count ("99+" above 99); it updates within 60 seconds of a new item and when I return to the window or app.
- **AC-4.3** When I open an item, Then it becomes Read and I see the full text and "Open" if the item has a Source screen (bill, payment, flat dues).
- **AC-4.4** When I choose "Mark all as read", Then all my items become Read and the count shows 0.
- **AC-4.5** Given the filters, Then I can show "Unread only" and filter by Category.
- **AC-4.6** Given the Source no longer exists or I may no longer see it, When I choose "Open", Then I see "This is no longer available" and no data of the Source.
- **AC-4.7** Given my link to a flat ends (move-out, sale, end of tenancy), Then Inbox items about that flat are no longer shown to me (Q19).
- **AC-4.8** Given another person's Inbox item, When I ask for it by id (screen or API), Then the answer is "not found"; nobody, also not the committee, can read another person's inbox.
- **AC-4.9** Given I have no items, Then I see "No notifications yet".
- **AC-4.10** Given an Inbox item older than 12 months, Then it is removed (Q12).

### US-5 E-mail
As a resident I want important messages by e-mail so that I have them outside the app.
- **AC-5.1** Given a Notification with an e-mail Delivery, a confirmed address and my Preference On, Then one e-mail is sent with the subject and body in my language, as plain text and simple HTML.
- **AC-5.2** Given the e-mail, Then the sender name is "<Society name> via HSP" and the address is a no-reply address set per server; no person's address is the reply address.
- **AC-5.3** Given the e-mail, Then the footer says why I get it and where to change my settings, with a plain link to the HSP web address: no login token, no tracking image, no shortened link.
- **AC-5.4** Given I have no e-mail address or it is not confirmed, Then the Delivery is `Skipped` with reason "No confirmed e-mail".
- **AC-5.5** Given the local and test set-up, Then every e-mail goes to the local mail catcher (Mailpit) and can be read there.
- **AC-5.6** Given any e-mail, Then it contains no mobile number and no name of another resident.

### US-6 Confirm my e-mail address
As a person I want to confirm my e-mail address so that messages about my money never go to a mistyped address.
- **AC-6.1** Given my profile has an e-mail address that is not confirmed, Then the profile (web and phone) shows "Not confirmed" and "Send code".
- **AC-6.2** When I choose "Send code", Then a 6-digit code goes to that address (`EMAIL_CONFIRMATION_CODE`: e-mail only, no Inbox item, cannot be switched off), valid for 15 minutes.
- **AC-6.3** When I type the right code in time, Then the address shows "Confirmed" and receives e-mails from now on; a wrong code shows "This code is not right"; after 5 wrong codes that code no longer works.
- **AC-6.4** Given I ask for codes, Then at most 3 codes per person per hour are sent; a 4th try shows "Please wait" with the time when I can ask again.
- **AC-6.5** Given I or the Society Admin change the address, Then it is "Not confirmed" again, and nothing but the code goes to the new address.
- **AC-6.6** Given codes, Then they are stored only in a non-readable form and never appear in logs or audit rows; confirming writes an audit row `EMAIL_CONFIRMED` without the address.
- **AC-6.7** Given two persons (for example a couple) use the same address, Then both may confirm it.

### US-7 Push on the phone
As a resident I want push messages on my phone so that I notice them at once.
- **AC-7.1** Given I log in on the phone app and allow notifications, Then a Device registration is made for me in my society; if I refuse the phone's permission, nothing is registered and the app works as before (inbox).
- **AC-7.2** Given a Notification with a push Delivery and my Preference On, Then each of my registered phones receives it, title and body in my language.
- **AC-7.3** When I tap the push, Then the app opens that Inbox item and marks it Read; if I am logged out, the login comes first, then the item.
- **AC-7.4** Given I log out, log out of all devices, am deactivated, or another person logs in on the same phone, Then my registration on that phone is removed and it gets no more pushes for me.
- **AC-7.5** Given FCM answers that a registration is no longer valid, Then the registration is removed and that Delivery is `Failed` with reason "Device not registered".
- **AC-7.6** Given I have no registered phone, Then the push Delivery is `Skipped` with reason "No device".
- **AC-7.7** Given a person registers an 11th phone, Then the oldest registration is removed (at most 10 per person).
- **AC-7.8** Given a push, Then it carries only the title, the body and the Inbox item id: no session token, no mobile number, no other data.

### US-8 Delivery, retries and statuses
As the committee I want each message to be tried properly and its result kept so that messages are not lost or sent twice.
- **AC-8.1** Given a Delivery, Then it has one Delivery status: `Queued`, `Held`, `Sent`, `Failed` or `Skipped`, and `Failed` and `Skipped` have a reason. `Sent` means the provider accepted it.
- **AC-8.2** Given a temporary failure (no connection, time-out, provider busy or limiting), Then the Delivery is tried again after about 1, 5 and 30 minutes; after the 4th failed attempt it is `Failed` with the last reason.
- **AC-8.3** Given a permanent failure (address refused, registration not valid), Then there is no retry and the Delivery is `Failed`.
- **AC-8.4** Given the server stops while Deliveries are `Queued` or `Held`, Then they are sent after the restart, and a Delivery that was `Sent` is never sent again.
- **AC-8.5** Given two servers run at the same time, Then each Delivery is sent once.
- **AC-8.6** Given a slow or broken provider, Then each call has a time limit of about 10 seconds, and the action that caused the request (record a payment, run bills) is not slower and does not fail because of it.
- **AC-8.7** Given each Delivery attempt, Then its time, result and reason code are kept, without message text, full e-mail address or registration token.
- **AC-8.8** Given push and e-mail both fail or are skipped, Then the Inbox item still exists.

### US-9 My notification settings
As a person I want to choose how I get each kind of message so that I am not disturbed by what I do not need.
- **AC-9.1** Given "Notification settings" in my profile (web and phone), Then I see each Category that applies to my roles with switches for Push and E-mail; In-app is shown as always on.
- **AC-9.2** When I switch Push Off for "Bills & payments", Then later Notifications of that Category get a push Delivery `Skipped` with reason "Switched off by you"; the Inbox item is still made.
- **AC-9.3** Given the Category "Account" (e-mail code, test message), Then its switches are shown locked with the reason "Needed for your account".
- **AC-9.4** Given a new person, Then every switch is On.
- **AC-9.5** Given my settings, Then they belong to me in this society; only I can change them; the committee cannot see or change them.
- **AC-9.6** Given my roles, Then "Committee alerts" is shown only to a Society Admin or Treasurer, and "Bills & payments" only to persons with an Owner or Tenant link or a committee role.

### US-10 Quiet hours, priority and push limit
As a resident I want no pushes at night so that the app does not wake me for routine messages.
- **AC-10.1** Given a Normal Notification whose push would go out between 22:00 and 07:00 Asia/Kolkata, Then the push is `Held` and sent at 07:00; e-mail and the Inbox item are not held.
- **AC-10.2** Given an Urgent type (tested with a test-only type, since no F-010 type is Urgent), Then the push goes out at once at any hour, and a Preference Off does not stop its push.
- **AC-10.3** Given a `Held` push whose Inbox item was read before 07:00, Then the push is `Skipped` with reason "Already read".
- **AC-10.4** Given a person already got 10 Normal pushes in the last hour, Then further Normal pushes in that hour are `Skipped` with reason "Too many"; the Inbox items are still made.
- **AC-10.5** Given automatic dues reminders (US-16), Then they are made at 10:00 Asia/Kolkata, outside quiet hours.

### US-11 Society notification settings
As a Society Admin or Treasurer I want to set how the society reminds and informs residents so that it fits our society.
- **AC-11.1** Given I am a Society Admin or Treasurer, When I open Billing settings → "Reminders and notifications" (web), Then I can set: automatic dues reminders On/Off (default Off); days before the due date (1 to 15, default 3); repeat overdue reminders every (3 to 30 days, default 7); tenants get bill, payment and dues Notifications (default On); bill and payment Notifications to residents (default On).
- **AC-11.2** Given I save, Then a change by somebody else in between is refused with the usual "changed by someone else" message, and an audit row `NOTIFICATION_SETTINGS_CHANGED` with field, from and to is written.
- **AC-11.3** Given a Committee member or a resident, Then the screen is not in the menu and the API answers 403.
- **AC-11.4** Given the screen, Then it shows which Channels this server has set up: "E-mail: set up / not set up", "Push: set up / not set up".

### US-12 Test message
As any person I want to send myself a test message so that I can check that my phone and e-mail receive HSP messages.
- **AC-12.1** When I choose "Send me a test message" in my notification settings, Then I get `TEST_NOTIFICATION` in the inbox, by push on each registered phone and by e-mail if confirmed, at once (Category "Account": switches and quiet hours do not apply).
- **AC-12.2** Given the test was processed, Then the screen shows per Channel "Sent" or "Not sent" with the reason ("No confirmed e-mail", "No phone registered", "Not set up on this server").
- **AC-12.3** Given I sent 3 tests in the last hour, Then a 4th is refused with "Please wait" and the time.

### US-13 Notification log for the committee
As a Society Admin I want to see what was sent to whom and whether it worked so that I can answer "I never got a reminder".
- **AC-13.1** Given I am a Society Admin, When I open "Notification log" (web), Then I see the Notifications of my society, newest first, 20 per page: time, type, flat (if any), Recipient name and, per Channel, the Delivery status with reason; filters type, Category, status, flat, date range; search by Recipient name.
- **AC-13.2** Given I am a Treasurer, Then I see only the Categories "Bills & payments" and "Committee alerts".
- **AC-13.3** Given a Committee member or a resident, Then the log is not in the menu and the API answers 403.
- **AC-13.4** Given a row's details, Then I see the title and body as sent; e-mail addresses are masked (`a***@gmail.com`) and no registration tokens are shown.
- **AC-13.5** Given entries older than 90 days, Then they are removed (Q12).
- **AC-13.6** Given the flat account (F-005 S-28), Then it shows "Last reminder: <date and time>, <n> people" when a dues reminder was sent.

### US-14 Send a dues reminder to one flat
As a Treasurer I want HSP to send the dues reminder to the flat's residents so that I do not have to copy and send it myself.
- **AC-14.1** Given a flat with dues and I am a Society Admin or Treasurer, When I open the flat account (S-28, web and phone), Then next to "Reminder text" (F-005 US-17, unchanged) I see "Send reminder".
- **AC-14.2** When I choose it, Then I see who will get it (name, Owner or Tenant, and per person: inbox always; push if a phone is registered; e-mail if confirmed and switched on), the English text, and the note "Each person gets it in their own language, with the amounts they can see".
- **AC-14.3** When I confirm, Then each Recipient gets `DUES_REMINDER` with the wording of F-005 US-17 (society, flat, total dues, overdue amount if above ₹0.00, oldest due date, closing line), and I see "Reminder sent to <n> people".
- **AC-14.4** Given a Recipient, Then the amounts and the oldest due date in his reminder equal what his "My dues & payments" (F-005 US-15, US-16) shows for that flat at that moment; a Recipient who sees ₹0.00 dues gets no reminder.
- **AC-14.5** Given a tenant Recipient, Then his reminder never contains or lets him work out opening dues, advance or bills from before his move-in (F-005 ruling 2); it has no "Other dues" amount.
- **AC-14.6** Given any Dues reminder went to the flat in the last 24 hours, Then "Send reminder" is disabled with "Last reminder sent <date time>; you can send again after <date time>".
- **AC-14.7** Given the flat has no Active owner or tenant who may receive it, Then "Send reminder" is disabled with "Nobody in this flat can receive HSP messages. Use Reminder text." A flat without dues gets neither action (as F-005 AC-17.3).
- **AC-14.8** Given a reminder is sent, Then an audit row `DUES_REMINDER_SENT` with flat, number of Recipients and who sent it is written (no message text).

### US-15 Send dues reminders to many flats (web)
As a Treasurer I want to remind all flats of a filtered dues list at once so that monthly follow-up takes one click.
- **AC-15.1** Given the dues list (S-27, web) with any filters, When I choose "Send reminders", Then I see the number of flats in the list, how many are skipped (reminded in the last 24 hours, nobody to notify) and the number of people.
- **AC-15.2** When I confirm, Then every remaining flat is reminded as in AC-14.3 to AC-14.5, and I see flats reminded and flats skipped with the reason.
- **AC-15.3** Given more than 500 flats in the list, Then the action is refused with "Narrow the list to 500 flats or fewer".
- **AC-15.4** Given I press confirm twice, or the request is repeated, Then no flat gets two reminders.
- **AC-15.5** Given the action, Then one audit row `DUES_REMINDER_SENT` with the number of flats and Recipients is written.

### US-16 Automatic dues reminders
As a Treasurer I want HSP to remind residents before and after the due date by itself so that I only follow up on the hard cases.
- **AC-16.1** Given automatic reminders are On, When the daily run at 10:00 Asia/Kolkata finds a live bill with outstanding above ₹0.00 whose due date is exactly the set number of days ahead, Then each Recipient who may see that bill gets `DUES_DUE_SOON` "₹<outstanding> for <flat> is due on <due date>", once per bill.
- **AC-16.2** Given a flat whose overdue amount as seen by a Recipient is above ₹0.00 (overdue = from the day after the due date, F-005 BR-6), Then that Recipient gets `DUES_OVERDUE` on the first run on which the flat is overdue and then every set number of days while it stays overdue, but never within 24 hours of another Dues reminder to the flat.
- **AC-16.3** Given automatic reminders are Off, Then nothing automatic is sent; switching them On does not send reminders for past days.
- **AC-16.4** Given the run happens twice on one day (restart), Then nobody gets a second reminder for the same bill or day.
- **AC-16.5** Given the run fails for one society, Then the other societies still run and the failure is logged with the society id.
- **AC-16.6** Given a payment brings the outstanding to ₹0.00 before the run, Then no reminder is sent for it.
- **AC-16.7** Given a society with 2,000 flats, Then the daily run finishes within 5 minutes on the local set-up.

### US-17 Bill and payment notifications
As an owner or tenant I want to be told about a new bill and about a recorded payment so that I know what to pay and that my payment was booked.
- **AC-17.1** Given a bill is issued (manual or automatic run, F-004), Then each Recipient who may see it gets `BILL_ISSUED` "New bill for <flat>, <month>: ₹<total>, due <due date>", once per bill.
- **AC-17.2** Given a payment is recorded (F-005), Then each Recipient who may see it gets `PAYMENT_RECORDED` "₹<amount> received for <flat>. Receipt <receipt number>", and "Open" shows the payment.
- **AC-17.3** Given a payment is reversed, Then each Recipient who may see it gets `PAYMENT_REVERSED` "Receipt <receipt number> for <flat> was cancelled: <reversal kind>" (the typed reason is not included).
- **AC-17.4** Given the automatic bill run failed for the society, Then every Society Admin and Treasurer gets `BILL_RUN_FAILED` (Category "Committee alerts"), at most once a day.
- **AC-17.5** Given the society setting "bill and payment Notifications to residents" is Off, Then AC-17.1 to AC-17.3 send nothing; dues reminders follow their own setting and committee alerts are always sent.
- **AC-17.6** Given the society setting "tenants" is Off, Then tenants get no Notification of US-14 to US-17; given it is On, tenants get only those about items they may see (from move-in).
- **AC-17.7** Given a family member of the flat, Then he never gets a Notification of US-14 to US-17.

### US-18 Security, privacy, audit and limits
As the society I want messages to be private and controlled so that nobody sees or triggers what they should not.
- **AC-18.1** Given any F-010 endpoint, Then it needs a login; a resident reaches only his own inbox, settings and phones; committee endpoints only the roles of section 4a.
- **AC-18.2** Given two societies, Then a person of one never sees any F-010 data of the other; all F-010 data is protected by the society row rules (ADR-012), tested as the application role `hsp_app`.
- **AC-18.3** Given logs and audit rows, Then they contain no message text, no full e-mail address, no registration token and no code.
- **AC-18.4** Given the daily clean-up, Then Inbox items older than 12 months and Deliveries and Delivery attempts older than 90 days are removed.
- **AC-18.5** Given the audit log, Then F-010 writes `DUES_REMINDER_SENT`, `NOTIFICATION_SETTINGS_CHANGED` and `EMAIL_CONFIRMED`, each with who and when.
- **AC-18.6** Given the server's daily e-mail limit (default 2,000) is reached, Then further e-mail Deliveries that day are `Skipped` with reason "Daily e-mail limit reached", the log has one line per day, and inbox and push go on.
- **AC-18.7** Given an action with a limit (send code, test message, send reminder), When the limit is passed, Then the answer is 429 with a clear message and the time when it can be used again.

### US-19 Channels set up per server
As the operator I want the e-mail and push credentials to come from the server's settings so that no secret is in the code and the demo runs without real providers.
- **AC-19.1** Given the mail server and Firebase credentials, Then they are read only from environment variables or a secret store; none is in git (the secret scan passes) and README lists the settings.
- **AC-19.2** Given a Channel is not set up on a server, Then the server still starts, a start-up log line says which Channels are on, and Deliveries on that Channel are `Skipped` with reason "Not set up on this server".
- **AC-19.3** Given a staging or production server set to the local mail catcher, Then it refuses to start (same pattern as `LoginCodeSenderGuard`).
- **AC-19.4** Given local, test and CI, Then push goes to a stand-in sender that records it (no Firebase account needed) and e-mail to Mailpit; CI needs no new secret.
- **AC-19.5** Given a real phone, Then a real push received on an Android phone and the iPhone 13 is device check **DC-10** (for B-007), not passed until run.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Every message in HSP goes through F-010. No feature sends push or e-mail by itself. Exception: login codes stay on `LoginCodeSender` (Q17). |
| BR-2 | A Notification is made only after the change that caused it is saved. One Notification per Recipient per request key. |
| BR-3 | Every Notification has an Inbox item. Push and e-mail are extra Channels, each with a Delivery. |
| BR-4 | Recipients are found when the request is processed. Only Active persons; never Deactivated, never Invited persons who have not logged in, never persons whose link has ended. |
| BR-5 | Money Notifications (Category "Bills & payments") go only to persons who may see the item by `BillingVisibility` (F-005): owners from "owner since", tenants from move-in and only when the society includes tenants, never family members. The amounts are those the Recipient may see. |
| BR-6 | A tenant's Notification never shows, sums up or lets him work out opening dues, advance or bills from before his move-in (F-005 ruling 2, SEC-1). |
| BR-7 | Language = the Recipient's profile language; English when a Template is missing. Amounts ₹ with Indian grouping, dates DD-MMM-YYYY, Asia/Kolkata. |
| BR-8 | Safe message text (O-S2): Cc and Cf characters are removed from every Value (Devanagari joiner exception); line breaks only where allowed; HTML is escaped; headers stay one line. |
| BR-9 | E-mail only to a confirmed address (Q3). |
| BR-10 | The inbox cannot be switched off. Push and e-mail can be switched off per Category, except mandatory Categories ("Account"; later "Emergency"). |
| BR-11 | Quiet hours 22:00 to 07:00 Asia/Kolkata hold Normal pushes until 07:00. Urgent types ignore them. E-mail and inbox are never held. |
| BR-12 | Temporary failure: retries after about 1, 5 and 30 minutes, then `Failed`. Permanent failure: `Failed` at once. A `Sent` Delivery is never sent again. |
| BR-13 | Limits: one Dues reminder (any kind) per flat per 24 hours; 10 Normal pushes per person per hour; 3 e-mail codes and 3 test messages per person per hour; 500 flats per bulk reminder action; e-mail per server per day 2,000 (setting). |
| BR-14 | Automatic dues reminders: Off by default; daily at 10:00 Asia/Kolkata; due-soon N days before (default 3, once per bill); overdue from the first overdue day, then every M days (default 7). |
| BR-15 | Who sends reminders and sees the log: section 4a. |
| BR-16 | Retention: Inbox items 12 months; Deliveries, Delivery attempts and log 90 days. |
| BR-17 | Inbox items about a flat are hidden from a person when his link to that flat ends (Q19). |
| BR-18 | No secret in code. Mail server and Firebase credentials per server from the environment. Staging and production never use the mail catcher. |
| BR-19 | No promotional or advertising messages by push or e-mail (F-011) unless a later feature adds a separate opt-in Category, Off by default. |
| BR-20 | Push and e-mail never carry a mobile number, a login or session token, or another resident's name; e-mail links carry no token. |
| BR-21 | Templates are fixed in the app (not editable by a society) in English, Hindi and Marathi; Hindi and Marathi are drafts until the product owner approves them (Q11). |
| BR-22 | All F-010 data belongs to one society (`societyId`); a person in several societies (later) has one inbox and one set of Preferences per society. |

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Own inbox, own Preferences, test message, confirm own e-mail, own phones | Yes | Yes | Yes | Yes | Yes | Yes |
| Society notification settings (view, change) | Yes | Yes | No | No | No | No |
| Send dues reminders (one flat, many flats) | Yes | Yes | No | No | No | No |
| Notification log | Yes, all Categories | Yes, "Bills & payments" and "Committee alerts" | No | No | No | No |
| Receive "Bills & payments" Notifications | if linked as Owner or Tenant | same | same | Yes (BR-5) | Yes, when the society includes tenants (BR-5) | No |
| Receive "Committee alerts" | Yes | Yes | No | No | No | No |

## 5. Data (business view)
### 5.1 Notification and Inbox item
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Notification type | Yes | One of the type catalogue | Fixes Category, Priority, Channels |
| Source | Yes for types with "Open" | Feature + record | For "Open" and the request key |
| Request key | Yes | Text set by the feature | Same key = same request (BR-2) |
| Recipient | Yes | Active person of the society | |
| Flat | When the type is about a flat | A flat of the society | For BR-17, the log filter and "Last reminder" |
| Language | Yes | en, hi, mr | Copied from the Recipient at creation |
| Title, body | Yes | Filled Template after BR-8 | Inbox copy as created |
| Created at, read at | System | Asia/Kolkata on screen | |

### 5.2 Delivery and Delivery attempt
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Channel | Yes | PUSH, EMAIL (later SMS, WHATSAPP) | |
| Delivery status, reason | Yes | Section 0; reason code from a fixed list | |
| Not before | No | Date-time | Quiet hours (and later scheduled types) |
| Attempts | System | Time, result, reason code | No text, address or token (AC-8.7) |

### 5.3 Preference
Per person and society: per Category × (Push, E-mail): On / Off. Default On.

### 5.4 Society notification settings
Automatic dues reminders (On/Off, default Off), days before due date (1 to 15, default 3), overdue repeat days (3 to 30, default 7), tenants included (default On), bill and payment Notifications to residents (default On). Version for concurrent changes.

### 5.5 Device registration
Person, society, push registration from the phone (secret-like: never shown or logged), platform (Android / iOS), app language, last seen. At most 10 per person.

### 5.6 E-mail confirmation
Person: e-mail confirmed (yes/no), confirmed at. Code: non-readable form, valid until, wrong tries.

## 6. Screens & flows
| ID | Screen | Who | Platform [Q18] | Content |
|---|---|---|---|---|
| S-34 | Inbox | Everyone | Web, mobile | US-4 |
| S-35 | Bell with unread count | Everyone | Web header; phone menu / home | AC-4.2 |
| S-36 | My notification settings | Everyone | Web, mobile (in profile) | US-9, "Send me a test message" (US-12) |
| S-37 | Confirm e-mail | Everyone | Web, mobile (in profile) | US-6 |
| S-38 | Reminders and notifications (society) | Society Admin, Treasurer | Web (part of Billing settings S-19) | US-11 |
| S-39 | Notification log | Society Admin, Treasurer | Web | US-13 |
| S-40 | Send reminder (one flat) | Society Admin, Treasurer | Web dialog, phone sheet on S-28 | US-14 |
| S-41 | Send reminders (many flats) | Society Admin, Treasurer | Web, on S-27 | US-15 |

```
S-34 Inbox (web)                                   S-40 Send reminder · A-302
[Bell 3]                                           Dues ₹5,337.50 · overdue ₹1,500.00
Notifications        [Unread only] [Category v]    Will be sent to:
[Mark all as read]                                   Asha Patil (Owner)   inbox · push · e-mail
* New bill for A-302, Dec 2026: ₹3,837.50   10:32    R. Kulkarni (Tenant) inbox · push
* ₹2,000.00 received for A-302. Receipt R/…  Yesterday Text (English):
  Reminder from Sai Heights: the maintenance  12-Dec  "Reminder from Sai Heights: the maintenance
  dues of flat A-302 are ₹5,337.50.                  dues of flat A-302 are ₹5,337.50. …"
1-20 of 46                              < 1 2 3 >  Each person gets it in their own language, with
                                                   the amounts they can see.
S-36 Notification settings                         Last reminder: none
                   Push   E-mail   In-app          [Cancel]  [Send reminder]
Bills & payments   [on]   [on]     always
Committee alerts   [on]   [off]    always
Account            locked locked   always
E-mail: asha@example.com  Not confirmed [Send code]
[Send me a test message]
```

**Flows:** (1) Treasurer: Dues → flat → Send reminder → confirm → result; later the log shows Sent / Skipped per person. (2) Resident: push on the phone → tap → Inbox item → Open → bill or payment. (3) Resident: Profile → Notification settings → confirm e-mail by code → Send me a test message.

## 7. Notifications (type catalogue of F-010)
English wording; Hindi and Marathi drafts by the developer (Q11). Category "Bills & payments" = BP, "Committee alerts" = CA, "Account" = AC.

| Type | Event | Channels | Category · Priority | To whom | Message (English) |
|---|---|---|---|---|---|
| `DUES_REMINDER` | Treasurer sends (US-14, US-15) | In-app, push, e-mail | BP · Normal | Owners, tenants who see dues (BR-5) | Same wording as F-005 US-17: "Reminder from {society}: the maintenance dues of flat {flat} are {total}. Of this, {overdue} is overdue. The oldest unpaid due date is {date}. Please pay at the earliest. Thank you." |
| `DUES_DUE_SOON` | N days before the due date (US-16) | In-app, push, e-mail | BP · Normal | Who may see the bill | "{amount} for {flat} is due on {dueDate}" |
| `DUES_OVERDUE` | Overdue, repeated (US-16) | In-app, push, e-mail | BP · Normal | Who sees overdue dues | As `DUES_REMINDER` |
| `BILL_ISSUED` | Bill issued (F-004) | In-app, push, e-mail | BP · Normal | Who may see the bill | "New bill for {flat}, {month}: {total}, due {dueDate}" |
| `PAYMENT_RECORDED` | Payment recorded (F-005) | In-app, push, e-mail | BP · Normal | Who may see the payment | "{amount} received for {flat}. Receipt {receiptNumber}" |
| `PAYMENT_REVERSED` | Payment reversed (F-005) | In-app, push, e-mail | BP · Normal | Who may see the payment | "Receipt {receiptNumber} for {flat} was cancelled: {reversalKind}" |
| `BILL_RUN_FAILED` | Automatic bill run failed (F-004) | In-app, push, e-mail | CA · Normal | Society Admin, Treasurer | "The automatic bill run for {month} failed. Please open Bills and run it by hand." |
| `EMAIL_CONFIRMATION_CODE` | Person asks for a code (US-6) | E-mail only | AC · mandatory | The person | "{code} is your HSP code to confirm this e-mail address. Valid for 15 minutes." |
| `TEST_NOTIFICATION` | Person sends a test (US-12) | In-app, push, e-mail | AC · mandatory | The person | "This is a test message from HSP. If you see it, messages reach you here." |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | Flat sold between request and processing | Recipients found at processing (BR-4); the old owner gets nothing |
| E-2 | Owner who is also Treasurer | One Notification (AC-1.5) |
| E-3 | Same person owner of one flat, tenant of another | Each flat by its own rule; tenant flat only if tenants included |
| E-4 | Recipient has no phone, no e-mail | Inbox item only; push and e-mail `Skipped` with reasons |
| E-5 | E-mail address mistyped | Not confirmed, so nothing is sent but the code (BR-9) |
| E-6 | Firebase or mail server down for hours | Retries, then `Failed`; inbox works; the log shows it |
| E-7 | Phone reinstalled, app data cleared | Old registration fails at FCM → removed (AC-7.5); new login registers again |
| E-8 | Phone shared by two family members with two logins | Only the person logged in last gets pushes on it (AC-7.4) |
| E-9 | Name with a right-to-left override or a zero-width space from data saved before F-003 | Removed by BR-8, warning in the log (AC-3.5) |
| E-10 | Bill cancelled after `BILL_ISSUED` | No new Notification (Q4); "Open" shows the bill as Cancelled |
| E-11 | Payment reversed the same minute it was recorded | Both Notifications, in order of the events |
| E-12 | Treasurer double-clicks "Send reminder" | One reminder (AC-1.3, AC-15.4) |
| E-13 | Language of a person changes after the Notification was made | The Inbox item stays in the old language |
| E-14 | Daily e-mail limit reached in the middle of a bill run | Rest `Skipped` (AC-18.6); inbox and push go on |
| E-15 | A society switches automatic reminders On on the 20th | First run next 10:00; no catch-up for past days (AC-16.3) |
| E-16 | Tenant sees only one bill; the flat also has opening dues | Tenant's amounts = that bill only; no "Other dues" line (AC-14.5) |
| E-17 | Person deactivated while Deliveries are Queued | Pending Deliveries for him `Skipped` ("Person no longer active") |
| E-18 | Template missing in Marathi | English used (AC-2.2); test of AC-2.6 should prevent it |

## 9. Out of scope
- SMS (F-025) and WhatsApp (B-001, Phase 2) Channels; login codes (stay on `LoginCodeSender`, Q17); DLT registration.
- Push in the web browser (web push) (Q1). Phone app icon badge counts.
- Templates edited by a society; free messages typed by the committee to residents (that is F-008 notices).
- Notification types of other features (section 1a "Later"), including the F-003 ideas (Q15) and invitation e-mails (Q16).
- Action buttons in a push (F-014), scheduled sends by date for features (only the contract).
- E-mail bounce processing after acceptance, read tracking of e-mails, unsubscribe without login.
- Per-person quiet hours. Digest e-mails.
- Device checks on real phones (DC-10, B-007).

## 10. Open questions (for product owner)
Every question has a default. "Defaults OK" accepts all. **Needed before design** = the answer changes data or main flows; the architect starts on the defaults unless you override them first.

| # | Question | Default | Needed before design | Answer |
|---|---|---|---|---|
| Q1 | Channels in F-010? | In-app inbox (web and phone), push on the phone app, e-mail. **No push in the web browser** (the web gets the bell and e-mail) | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q2 | SMS and WhatsApp? | Not in F-010: SMS with F-025, WhatsApp with B-001 (Phase 2). The contract leaves room | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q3 | E-mail addresses in HSP were never checked (F-002). Send only to confirmed addresses? | Yes: the person confirms with a 6-digit code (US-6); until then no e-mails | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q4 | Which bill and payment events notify residents? | Manual dues reminder, due-soon, overdue, new bill, payment recorded, payment reversed; automatic bill run failed to the committee. Not: bill cancelled, late fee waived, opening balance changes | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q5 | Automatic reminders: default and timing? | Off until the society switches them on; 3 days before the due date; overdue on the first overdue day, then every 7 days, no end while overdue; at 10:00 | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q6 | Do tenants get bill, payment and dues messages? | Yes, only for what they may see (from move-in, no opening dues or advance), with a society switch, default On. In Indian societies the owner is liable, so a society may switch tenants off | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q7 | Family members and money messages? | Never (F-005: family sees no money data) | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q8 | Quiet hours? | 22:00 to 07:00 for push, the same for everyone, not changeable by a person; e-mail and inbox not held | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q9 | Can residents switch messages off? | Push and e-mail per Category; inbox always on; "Account" cannot be switched off | Yes | Default (product owner, 2026-12-21: "defaults OK") |
| Q10 | May a push show amounts on the lock screen? | Yes, like bank SMS ("₹2,000.00 received for A-302") | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q11 | Who writes the Hindi and Marathi texts? | The developer drafts them, you approve (as B-002); until then English is used for those types | No | Default (product owner, 2026-12-21: "defaults OK"); **Product owner 2026-12-21: hi and mr texts approved (Q11)** |
| Q12 | How long are messages kept? | Inbox 12 months; delivery log 90 days | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q13 | Real push needs a Firebase project, and iPhone push needs a paid Apple Developer membership and its push key. Expo Go cannot receive remote push on Android since SDK 53, so a development build is needed. Who sets this up, and when? | You create a free Firebase project when the phone checks start (B-007); until then push is built and tested with a stand-in sender. iPhone push waits for the Apple membership. Real push on phones is device check DC-10, not passed until run | No | Default (product owner, 2026-12-21: "defaults OK"); Apple membership and other paid items: after full development is done (product owner 2026-12-21); a free Firebase project may be created earlier if needed |
| Q14 | Which mail server for a real server? | None needed for the demo: local e-mails go to Mailpit. A provider is chosen before the first deployment (with B-004 / F-025) | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q15 | F-003 ideas (family member added, tenant agreement ends in 30 days, access ended): add now? | No. Later, as a backlog item for the Manager; the contract supports them | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q16 | Send invitation e-mails to invited persons? | No. The copy-and-share invitation text stays (F-002 Q6); the address is unconfirmed | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q17 | Move login codes into F-010? | No. Login codes stay on `LoginCodeSender` (never held, never switched off); F-025 adds SMS there | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q18 | Which screens on the phone? | Phone: inbox, bell/count, notification settings, confirm e-mail, test message, "Send reminder" for one flat, push. Web only: society settings, notification log, reminders to many flats | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q19 | When a person leaves a flat, hide his old messages about it? | Yes (as F-005 E-2: the old owner sees nothing more) | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q20 | Are the limits right? (one reminder per flat per 24 h; 10 pushes per person per hour; 3 codes and 3 tests per hour; 500 flats per bulk action; 2,000 e-mails per server per day) | Yes | No | Default (product owner, 2026-12-21: "defaults OK") |
| Q-M1 | (Manager, slices B to D review, OBS-5) Should money push bodies carry no amount, so nothing shows on a locked phone? | Keep as designed (AC-7.8, Q10): amounts shown | No | Product owner 2026-12-21: Option A, keep as designed |

**Note on Q13** (web search, 2026-12-21; I read search summaries, not every page): Expo's documentation says remote push from `expo-notifications` is unavailable in Expo Go on Android from SDK 53 and recommends a development build ([Expo push FAQ](https://docs.expo.dev/push-notifications/faq/), [Expo SDK 53 changelog](https://expo.dev/changelog/sdk-53)). The product owner's computer cannot run Android Studio (2026-12-11), so a development build would come from EAS cloud builds.

## 11. Reuse notes
Reuse check: searched `docs/FEATURE_REGISTRY.md`, `docs/architecture/ARCHITECTURE.md` and the code (`backend`, `packages/shared`, `web`, `mobile`). No notification code exists; the registry has the planned row "_(planned)_ NotificationService, `com.hsp.notification`, F-010", and ARCHITECTURE.md names "`NotificationService` + templates + user preferences (F-010)".

| Need | Existing piece | Decision |
|---|---|---|
| Sending e-mail | `JavaMailSender` (Spring Mail), Mailpit in `compose.yaml`, used by `MailCatcherLoginCodeSender` | Reuse the mail set-up; F-010 has its own e-mail sender. `MailCatcherLoginCodeSender` stays for login codes (Q17) |
| Strict profiles refuse a test sender | `LoginCodeSenderGuard`, `StartupSettingsGuard.isStrict` | Same pattern for AC-19.3 |
| Stand-in sender for tests | `RecordingLoginCodeSender` | Same pattern for push and e-mail in tests (AC-19.4) |
| Safe text (O-S2) | `@SafeText`, `TextRules` (Devanagari joiner exception), `isSafeText`, fixture `safe-text.json` | Reuse `TextRules` for Values (US-3); extend, do not copy |
| Who may see bills, payments, dues | `BillingVisibility`, `FlatBillingFacts` (`billViewerLinks`) | Reuse for Recipients and amounts of money types (BR-5, BR-6) |
| Dues amounts, oldest due date, overdue | `DuesService`, `FlatAccountService`, "My dues & payments" (F-005) | Reuse; AC-14.4 compares with them |
| Reminder wording | `reminder.*` keys in `packages/shared/i18n/locales` (en, hi, mr), `buildReminderText` | Same wording as the sent reminder (one source, D-4) |
| Server texts in three languages | `I18nConfig`, `messages(_hi,_mr).properties`, `I18nTranslationsTest` | Reuse or extend for Templates (D-4) |
| Money and dates in texts | `formatInr`, `formatDateOnly` (shared); `BusinessTime` (backend) | Same formats on the server (AC-2.3) |
| Daily job per society | `BillingAutoRunJob` pattern (`@Scheduled` IST, `SocietyContext.runAs`, one society failing does not stop others, off in tests) | Same pattern for automatic reminders and the clean-up |
| Society rows, RLS | `BaseEntity`, `SocietyContext`, ADR-012 policies, `RlsInventoryIT` | Every new table classified and protected |
| Audit | `AuditLog.record`, `AuditAction` | New actions (AC-18.5) |
| Codes stored safely, attempt limits | `HmacHasher`, `LoginCodeStore` patterns | Reuse for the e-mail code (US-6) |
| Lists | `ListPage`, `DataTable` (`stackOnSmall`), `FilterBar`, `ListScreen`, `useListState` | Inbox and log lists |
| Page frame, menu, permission guard | `AppShell`, `RequirePermission` | Bell in the header, new menu items |
| Profile screens | `ProfileScreen` (web, mobile) | Add settings and e-mail confirmation there |
| API calls | `packages/shared/api` hooks | New hooks there only |
| Logout clears the phone | `ProfileScreen` logout (mobile) | Removes the Device registration (AC-7.4); B-041 touches the same code |
| Request key for forms that must save once | `newRequestKey()` (F-005) | Send-reminder dialogs (AC-15.4) |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| One generic service | US-1, BR-1, section 1a |
| Push (FCM) | US-7, US-10, US-19 |
| E-mail | US-5, US-6, US-19 |
| In-app inbox | US-4 |
| Templates (en, hi, mr) | US-2, section 7, BR-21 |
| User preferences | US-9, US-11 |
| Sending the F-005 dues reminders | US-14, US-15, US-16 |
| O-S2 (no Cc / Cf characters in message texts) | US-3, BR-8 |
| WhatsApp and SMS not in F-010 | Section 9, Q2 |
| F-004 Q17 (new bill, run failed) and F-005 section 7 ideas | US-17 |
| Glossary with fixed names | Section 0 |
| How other features use F-010 | Section 1a |
| Constraints for the architect (multi-society, roles, own inbox, retries, idempotency, quiet hours, rate limits, audit, privacy, secrets, demo status) | Section 13, US-8, US-10, US-18, US-19, BR-22 |
| Open questions with defaults | Section 10 |

## 13. For the architect
### 13.1 Constraints (must hold)
| ID | Constraint |
|---|---|
| C-1 | **Multi-society:** every F-010 row has a `societyId` and is under the society row rules (ADR-012); jobs run per society with `SocietyContext.runAs` outside a transaction (ADR-012 rule 2). Every new table appears in `RlsInventoryIT`. |
| C-2 | **Roles and permissions:** section 4a; fixed permission table (configurable later with B-006). Residents see only their own inbox, settings and phones (CLAUDE.md rule 8). |
| C-3 | **Visibility:** money types use `BillingVisibility` and the same amounts as "My dues & payments" (BR-5, BR-6). F-005 SEC-1 came from a refinement that broke the visibility table: check every refinement against section 4a and BR-5/BR-6 (risk rule of 2026-12-21). |
| C-4 | **After commit, exactly one Notification per Recipient and request key** (BR-2); `Sent` never repeated (BR-12), also with two servers and after a restart. |
| C-5 | **Retries** with time limits; a slow provider never slows the causing action (AC-8.6). |
| C-6 | **Quiet hours and limits** (BR-11, BR-13). |
| C-7 | **Audit and logs:** AC-18.3, AC-18.5. |
| C-8 | **Privacy:** BR-6, BR-20; registration tokens and e-mail codes treated like secrets; masked addresses in the log. |
| C-9 | **No secrets in code:** SMTP and FCM credentials from the environment (AC-19.1); strict profiles refuse the mail catcher (AC-19.3). |
| C-10 | **Demo status:** full-scale demo; no real users before F-025; business SMS and DLT later (product owner's own company, not started). CI and local runs need no Firebase or mail account (AC-19.4). |
| C-11 | **Generic contract:** later features add types (Templates, Category, Recipient rule) without changing F-010 code paths (section 1a "What the contract must support"). |
| C-12 | **Stacked branch:** branch from F-005 (ADR-011); the F-010 pull request merges after PR #20. |
| C-13 | Money stays `BigDecimal`; amounts are formatted, never computed, in Templates. |

### 13.2 Design questions
| ID | Question |
|---|---|
| D-1 | Shape of the one entry point for features (for example `NotificationService.request(NotificationRequest)` in `com.hsp.notification`) and how it is tied to the caller's transaction (after-commit hook or outbox row written in the same transaction). |
| D-2 | Queue and worker without new infrastructure (PostgreSQL, no Redis yet): how two servers avoid sending one Delivery twice, how `Held` and retry times are stored, and how the worker binds the society under RLS. |
| D-3 | Tables for Notification, Inbox item, Delivery, Delivery attempt, Preference, Society notification settings, Device registration, e-mail confirmation: which are society tables, indexes for the inbox, unread count and log; retention clean-up. |
| D-4 | Where Templates live (backend message bundles or separate template files), and how the sent dues reminder keeps the **same wording** as F-005 `reminder.*` in `packages/shared` (one source or a test that compares them). Server-side ₹ and date formatting equal to `formatInr` / `formatDateOnly`. |
| D-5 | Safe message text: reuse `TextRules` to neutralise Values at render time (remove, not refuse, so a message is never lost); line-break rule per Placeholder; HTML escaping; header safety; push length cut (AC-2.5). |
| D-6 | Push: FCM HTTP v1 directly with the device's native token (`expo-notifications` `getDevicePushTokenAsync`) or the Expo push service; Expo Go limits on Android (Q13); development builds via EAS; stand-in sender for tests. |
| D-7 | E-mail: reuse `JavaMailSender`; HTML + text; sender identity per society; strict-profile guard; daily cap counter. |
| D-8 | Recipient rules as a small set of kinds (persons, flat by link kind, society role; later wing, all residents, one per flat, guards) and Recipient-specific Values (tenant amounts): who computes them, F-010 or the requesting feature through a provider interface? |
| D-9 | Categories, Priority and "mandatory" as a fixed catalogue in code; how a later feature adds a type (registration, Templates, tests). |
| D-10 | Request key format per type (for example `DUES_OVERDUE:<flatId>:<date>`, `BILL_ISSUED:<billId>`) and the unique rule. |
| D-11 | Limits (per person pushes, per flat reminders, codes, tests, daily e-mail cap) and where the counters live; 429 answers. |
| D-12 | Automatic reminder job: 10:00 IST, per society, reuses `DuesService` and the `BillingAutoRunJob` pattern; once per day even after a restart. |
| D-13 | Unread count: polling (every 60 s and on focus) or server push to the web; read state of an Inbox item available to F-008 read receipts later. |
| D-14 | "Open" link: target kind + id, mapped to web paths and phone routes; visibility checked when opened (AC-4.6), hiding items after a link ends (BR-17). |
| D-15 | New permission names (for example `NOTIFICATIONS_LOG_VIEW`, `DUES_REMIND`) in the fixed table; Treasurer's Category filter on the log. |
| D-16 | Bill run fan-out (AC-1.6): one request per bill or one per run; budget of at most 20 % extra time on F-004's 2,000-flat run. |
| D-17 | E-mail confirmation code: reuse `HmacHasher` and the login-code limits pattern; storage of "confirmed" on `Person` (platform table) or per membership. |
| D-18 | Device registration lifecycle: logout, logout-all, deactivation, another person on the same phone, token refresh by the phone; where on the phone the registration happens (after login, after the permission prompt). |
| D-19 | Contract room for later Channels (SMS with DLT template ids, WhatsApp templates), Urgent priority, not-before time, action buttons (F-014), without rework. |
| D-20 | A new ADR (next free number ADR-016) for the notification design, as ADR-013 did for billing. |

### 13.3 Risks seen by the BA
- **Size:** 19 stories, 120 ACs, web + mobile + two providers. Estimate per slice (section 3); cut options US-15, US-13, US-12.
- **Real push cannot be checked on a phone now** (Expo Go, no Android Studio, no Apple membership): push is proven by automated tests with a stand-in; DC-10 stays open (B-007).
- **Privacy of tenant amounts** (BR-6): the same mistake as F-005 SEC-1 is easy to repeat in Recipient-specific Values.
- **Two copies of the reminder wording** (shared front-end keys and server Templates) can drift (D-4).

## Remark 2026-12-27 (architect, F-025 design): what F-025 changes here
Nothing above is rewritten. F-025 "Login codes by e-mail" (`docs/features/F-025-login-codes-by-email/02-design.md` sections 5.3, 5.6, 5.7 and 7.5; ADR-016 amendment of 2026-12-27) changes these points once it is built:
- **US-6, BR-9:** an address is also confirmed by a login with a code that was mailed to it. The confirm function of the profile (N8, N9, S-37) stays as it is. Bills, receipts and notices still go only to a confirmed address.
- **AC-18.6:** the one daily cap becomes three classes with own limits: login codes 1,000, other account mails 200, all other mails 2,000 (as before), with a share per society for the first and the last, and limits per target address.
- **BR-4:** four new e-mail-only account types (codes and messages of an address change) also reach a person who is not Active. Every other type is unchanged.
- **AC-19.1, AC-19.3:** a strict start is refused without a mail host, encryption, credentials and a valid From address; a local mail catcher is still refused; a host name that cannot be found still starts.
- **S-39:** login-code mails are not Notifications and never appear in the notification log.
The figures are defaults that are applied and not approved by the product owner.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-010 Notification service, folder `docs/features/F-010-notification-service/` |
| **Branch** | `feature/F-010-notification-service` (stacked on `feature/F-005-payments-dues`, ADR-011; its PR merges after PR #20) |
| **Ready to start?** | ✅ Yes: this file exists (19 stories, 120 ACs), status Requirements done, all questions have defaults |
| **Command** | `/next-step F-010` |
| **Waiting on you** | Q1 to Q20 (section 10). Defaults apply unless you override; Q1 to Q6 and Q9 change the design. "Defaults OK" accepts all |

The copy-paste prompt for the architect is in `HANDOFF.md` (business-analyst → architect, 2026-12-21).
