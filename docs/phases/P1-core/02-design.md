# Phase 1 phase-end fix round: Technical design (batches 2 to 11)
**Author:** architect · **Date:** 2026-12-28 · **Based on:** `01-requirements.md` v1 (42 items, 166 criteria) · **Plan:** `fix-round-plan.md` sections 3 and 4
**Branch:** `phase/P1-phase-end-fix-round` · **ADRs of this design:** new ADR-019; amended ADR-006, ADR-016, ADR-017, ADR-018
**After gate G-1 (2026-12-28):** section 13 holds the ratifications, the decisions for BUG-1 to BUG-3 and B-107, and what batches 5 to 11 must know about what batches 2 to 4 really built. Where a sentence above was wrong for the later batches it is corrected in its place and marked with the date.

How to read this file
- Section 0 holds every decision of plan section 4, in one or two sentences each. Sections 1 to 8 follow the design template. Section 9 is the task list for each batch. Section 12 maps all 166 criteria.
- **No default is approved.** D-1 to D-24 are used as they stand. D-25 to D-33 are new in this file (section 0.3), D-34 to D-37 are new after gate G-1 (section 13.8). Each is **"Default applied, product owner to review"**.
- The repository is public: open weaknesses are named by their effect only. All examples use invented data.
- What I read and what I did not check is in section 11.4. I wrote no product code and ran no test.

## 0. Decisions

### 0.1 The decisions of plan section 4
| # | Item | Decision |
|---|---|---|
| A-1 | B-092 | **F-025 AC-8.7 gives way** (wording (a)). The proof of step one lives as long as the code from the new mailbox that was asked for with it. A new address can be named only in the first 15 minutes, so a proof never lives longer than 30 minutes *(made exact 2026-12-28, section 14.4: the 30 minutes count from the moment step one is done; the code of step one is valid for 15 minutes before that, so a whole change takes at most 45 minutes from its first code)*. Screen, mail and server keep "15 minutes". Dated note written into F-025 `01-requirements.md`. **D-26** |
| A-2 | B-004, proxy | **Caddy 2.11** in front of web and API (ADR-019): TLS with certificates it fetches itself, HSTS, redirect from HTTP, size limits, a time limit of 150 s. The API port is not published; the API trusts the forwarded address only from the address of the proxy |
| A-3 | B-004, where limits are counted | **In PostgreSQL**, in the existing table `action_attempt` through `ActionLimiter` (F-025). One count for all servers, kept over a restart. Only "places" (exports, pictures, the message queue) are per server, because they protect the memory of one server. All figures: section 5.2 (**D-30**) |
| A-4 | B-028 | **A check in the same transaction**, not a clean-up: a deferred database trigger refuses the commit of a person who has no membership. No window in which the number is blocked, no job |
| A-5 | B-030 | **The migration is its own run of the same jar** (`--hsp.command=migrate`) with the owner's name and password. The running application has `hsp.db.migrate-at-start=false`, holds no owner password, only compares the database with its own list of migrations and refuses to start when they differ. Local development keeps the migration at start |
| A-6 | B-046 | Message sender: 4 threads, **200 waiting sends**, a full queue is answered at once with 503. Connection pool **20** for each server. Time limit for one statement **60 s** (120 s inside an export). Login codes keep their own two queues, which exist already |
| A-7 | B-089, B-090, B-095 | **One idea: "known".** A request for a code is known when it carries a valid mark of a device for the number, **or** comes from a network address that the operator has opened for the number for 30 minutes. A known request may use the reserve of the number (3 in 24 hours, unchanged) and the 2 of 10 mail places an hour that are kept for known requests. A device keeps up to 5 marks. A stranger sees no change in any answer. ADR-006 amended. **D-25** |
| A-8 | B-091 | A new mail class `CHANGED` for the message to the old mailbox: **40 places a day** taken out of the 200 account mails (which become 160), so codes can never use them up. Both classes get a share for each society. When no place is left, the message is **held and sent the next day**; the old address is kept for that time only. **D-27** |
| A-9 | B-096 | A role counts **7 days back**, and a role given within 7 days **after** the change sends the item then. **D-28** |
| A-10 | B-097 | One rule in one place: a mail names the person only when it goes to the address of that person **and** this address is confirmed. Otherwise the Template variant without a name is used |
| A-11 | B-065 | **ClamAV 1.4 (LTS)** as its own container, asked over the network (`INSTREAM`). HSP links no code of it. 2,048 MB for the container. A server starts when the scan service is away, and refuses PDFs until it is back. Locally and in the browser tests a stand-in is used that knows only the standard test file. ADR-017 amended. **D-31** |
| A-12 | B-073 | A small component `OperatorWarnings`: a WARN line in the log and a mail in English to `HSP_OPERATOR_EMAIL`, from a mail class of its own (20 a day), sent on its own thread. Figures in section 8.2. **D-29** |
| A-13 | B-044 | AES-256-GCM with a key from the environment (`HSP_DATA_KEY`, with a key number). A change of the key: the new key beside the old one, then the command `rekey-data`. Old rows are encrypted by the application at its first start |
| A-14 | B-072 | **Template variants**: when the bundle has `<key>.one` and the count is 1, that text is used. The same mechanism gives the texts without a name (`<key>.unnamed`, A-10) |
| A-15 | B-052 | One new field `earlierDuesAmount` beside the list of late bills. The list holds only the bills the reader may see. No row with empty ids |
| A-16 | B-060 | New type `EXPENSE_APPROVAL_SWITCHED`, category Committee alerts, Inbox and push, no e-mail. Made with the recipe of F-010 design 2.3; nothing in `com.hsp.notification` changes for it |
| A-17 | B-100 | **Not done in this round.** `UploadTries` and `ExportTries` hold tested limits; moving them costs a migration and new tests. It stays in Phase 2 |
| A-18 | B-062 | No other transaction rule is needed. ADR-015 is **not** changed: same transaction, same lock, `DuesLedger` stays the one writer |

### 0.2 Answers to the seven points of `01-requirements.md` section 11
1. **Society name in the same mails (B-097).** Not changed in this round. The name of a society is set by the operator (`setup`) and can be changed by a Society Admin. It is typed by a person with a role, not by anybody. The effect stays possible through that role, and I name it for the Manager as a proposal for a new Low backlog item (section 11.3). **D-33**
2. **F-025 AC-3.2 and AC-11.4.** D-21 stands. The design builds it with the Template variant `unnamed` (A-10). The feature file is not changed until the product owner has reviewed D-11 and D-21.
3. **F-025 AC-12.4.** The design needs no place on top. The 2 kept places are inside the 10 (B-095), and the address opened by the operator uses the existing reserve of 3 (B-089). At most 13 code mails in 24 hours for one number and 10 an hour for one mailbox, as today.
4. **Numbers in texts (B-077, B-067).** Built as written.
5. **Two labels (B-052).** Both stay: "Other dues of the flat" (payments) and "Earlier dues of the flat" (late fee).
6. **Login codes and a full queue (AC-B046.5).** Read in the code: login codes already have their own two queues and threads (`LoginCodeDispatcher`), apart from `NotificationDispatcher`. The design keeps them apart and adds the missing test.
7. **Draft texts (D-14).** A new mail text in Hindi or Marathi goes into the new bundle `notifications-p1*.properties`, which is listed in `hsp.notification.unapproved-bundles`. Texts of the screens and of Inbox items may be shown as drafts.

### 0.3 New defaults (none is approved)
| # | Item | Question | Default applied, product owner to review |
|---|---|---|---|
| D-25 | B-089 | How does the operator free a number without telling a stranger anything? | He opens the number for **one network address**, which the person reads out during the call back, for **30 minutes**. From there the person gets what a known device gets (up to 3 codes in 24 hours). Nothing changes for any other address |
| D-26 | B-092 | Which criterion gives way? | F-025 AC-8.7. The proof lives as long as the code asked for with it, at most 30 minutes; a new address can be named in the first 15 minutes only. *Wording made exact 2026-12-28 (section 14.4), the rule is the same: the proof is made when the code of step one is entered, and it lives at most 30 minutes from then. The code of step one is valid for 15 minutes before that (F-025 AC-8.2, unchanged). So **a whole change takes at most 45 minutes from its first code,** in three steps of at most 15 minutes each. "Up to 30 minutes in all" was not exact* |
| D-27 | B-091 | How many places are kept, and may HSP keep the old address until the next day? | 40 of the 200 account mails a day are kept for the message to the old mailbox; each society has a share (at least 5 of the 40, at least 20 of the 160). A held message keeps the old address until it is sent, at most 3 days, then it is deleted |
| D-28 | B-096 | How far back does a role count? | 7 days before the change, and 7 days after it |
| D-29 | B-073 | When is the operator warned? | A complaint that failed in 12 runs in a row (one hour); memory above 90 % for 5 minutes; memory rising by 5 MB an hour or more over 12 hours. At most 20 warning mails a day |
| D-30 | B-004 | The figures of the request limits | Table in section 5.2. JSON requests are limited to 64 KB, with 1 MB for the few addresses that carry a row for every flat |
| D-31 | B-065 | What happens without a scan service, and are stored PDFs scanned again later? | On a server: no PDF is accepted, everything else works. Locally and in the browser tests: a stand-in that refuses only the standard test file. Stored PDFs are not scanned again when the signatures change (not built; ADR-017 names it) |
| D-32 | B-050 | How is a joined emoji counted? | As its parts (code points), the same way the database counts. Server, forms and database then never disagree |
| D-33 | B-097 | Does the society name need the same care as the name of a person? | Not in this round (answer 1 above) |

**Held back, no safe default:** nothing new. Unchanged with the product owner: Q18, F-012.1, public or private repository, B-088.

## 1. Reuse plan
| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Limits for heavy requests, per person and per society (B-004) | `ActionLimiter`, `ActionTries`, `ActionLimit`, table `action_attempt` (F-025, V32) | Extend: `takeAlone(...)` in a short transaction of its own, and a count for a whole society | Counted in the database already, purged already, records a refusal once per window already |
| One society, one export place (B-004) | `ExportGate` | Extend | The places live there |
| Flat export through the gate (B-085) | `ExportGate.make` | Extend: split into `guard` (checks, place, count) and the rendering | The flat export renders its own sheet and keeps its own audit row |
| Limit of renewed-session audit rows (SEC-25) | `ActionTries`; the per-session cap of V8 | Extend | Same kind of count, the session knows member and society |
| Bounded message queue (B-046) | `NotificationDispatcher` | Change | Same class, a `Semaphore` beside the executor |
| Test message off the request thread (B-046) | `TestNotificationService`, `NotificationDispatcher` | Change | The dispatcher already sends after the commit |
| Opening balances in batches (B-062) | `OpeningBalanceService`, `DuesLedger`, Hibernate `batch_size: 50` | Change | No new writer (ADR-015) |
| Person needs a membership (B-028) | Schema `hsp_rls` with definer functions (ADR-012) | Extend: one trigger function | Same place and same style as `mobile_in_use` |
| Migration as its own step (B-030) | Flyway settings, the operator commands (`OperatorCommandIT`), `StartupSettingsGuard`, `DatabaseRoleCheck` | Extend: command `migrate`, a validating strategy | The same jar and the same Flyway settings; no second tool |
| Server definition (B-004 part 2) | None (the repository has no container file) | **New**: `infra/server/` | Nothing exists |
| Proxy tests in CI | Testcontainers, `TestImages`, `ci-images.sh` | Extend | Same way as the other images |
| Operator warning (B-073) | `SmtpMail`, `MailBudget`, `ComplaintClockJob` | **New** small component `OperatorWarnings`, reuses the mail parts | `NotificationService` sends to members of a society; the operator is none |
| Known device, several people (B-090) | `KnownDevices`, `DeviceCookie`, table `known_device` | Change, no new table | The device token becomes a short list made by the server |
| Operator frees a number (B-089) | `KnownDevices.isKnown`, `LoginCodeService.turn`, commands `change-email`, `renew-invite` | Extend + **new** table `operator_pass` | A pass is one more way to be known |
| Kept mail places (B-095) | `MailBudget.takeForLoginCode`, table `mail_address_attempt` | Extend: one column | Same count |
| Old mailbox always told (B-091) | `MailBudget`, `MailClass`, `NotificationDispatcher`, `DeliveryWorker`, `AddressChangeMessages` | Extend + **new** table `held_mail` | The old address lives in memory only today; a message for tomorrow needs a place for it |
| Role lately (B-096) | `AddressChangeMessages.tellTheOtherAdmins`, audit rows `ROLES_CHANGED` and of the changes | Extend | Same message, same type |
| No name in a mail (B-097), "1 complaint is" (B-072) | `TemplateRenderer`, `TemplateCatalogue`, `LoginCodeMail` | Extend: Template variants | One mechanism for both |
| Refused admin actions (B-094) | `ActionLimiter`, `AuditLog` | Extend | D-18: the same count |
| Count "cannot log in" (B-098) | `EmailSummary`, `EmailAddress.parse` | Change | One query |
| Virus scan (B-065) | `FileStorageService.upload`, `FileRefusal`, `StorageStartupCheck`, `StartupSettingsGuard` | Extend + **new** SPI `FileScanner` with two implementations | Sketched in ADR-017 |
| Picture time limit text (B-084), order of files (B-069) | `FileRefusal`, `FileStorageService.attach` | Change | |
| Excel character codes (B-082) | `SpreadsheetWriter`, `Cells` | Change | One writer for all sheets |
| Push token encryption (B-044) | `DeviceStore`, `DeviceRegistration`, `push_token_hash` | Change + **new** `DataCipher` in `com.hsp.common.security` | No cipher exists; `KeyedHasher` only makes hashes |
| Notice limit (B-067) | `NoticeLock` with the Urgent limit | Extend | Same lock, same pattern |
| Complaint limit (B-076), place (B-074), hashes (B-075) | The removals of F-009, the lock of a complaint | Extend | |
| Reasons (B-055, B-057) | `ExpenseRules.text`, `expense-rules.json`, `cancelReasonSchema` | Extend into **one shared rule** (section 2) | Three copies today |
| Folded row (B-052) | `BillingVisibility` (F-005 AC-15.4), `LateFeeItemView` | Extend | Same rule of who sees which bill |
| New message type (B-060) | `NotificationTypeDefinition`, `Categories.COMMITTEE_ALERTS`, `RecipientRule.persons` | Reuse | Recipe of F-010 design 2.3 |
| Natural order (B-043) | `SortableFields`, the list kits | Extend + one SQL function | Sorted in the database, so it holds across pages |

## 2. Generic opportunities
| Building block | Where | Used by |
|---|---|---|
| `ActionLimiter.takeAlone` and society-wide limits; `@RequestLimit` on a controller method, read by one advisor right behind the permission check (`RequestLimitConfig`) *(corrected 2026-12-28 after gate G-1, section 13.7)* | `com.hsp.common.limit` | Every limit of B-004 part 1; later features get a limit with one annotation |
| `RequestBodyLimitFilter` with the general limit (it existed; no second filter was built) *(corrected 2026-12-28 after gate G-1, section 13.7)* and the strict number rule (`StrictNumbersModule`) | `com.hsp.common.web`, `com.hsp.common.json` | Every JSON request of every feature |
| `ExportGate.guard` | `com.hsp.common.export` | Flat export now; every later file that is not a `ReportDocument` |
| Template variants (`one`, `unnamed`) | `com.hsp.notification.template` | B-072, B-097; every later text with a count |
| `ReasonText` (annotation + cleaner) and `reasonSchema` with one shared test list `reason-rules.json` | `com.hsp.common.text`, `packages/shared/validation` | Every reason of billing, expenses, complaints, late fee |
| `DataCipher` | `com.hsp.common.security` | Push tokens now; any later secret at rest |
| `FileScanner` | `com.hsp.common.storage` | Every feature that stores a PDF |
| `OperatorWarnings` | `com.hsp.common.ops` | Clock job and memory now; any later job |
| `hsp_natural_key(text)` | Database | Every stored flat label |
| `infra/server/` | Repository | The first server and every later one |

## 3. API contract (changes only)
All addresses stay under `/api/v1`. Roles do not change anywhere. Errors are RFC 7807 as before. A refusal by a limit is always `429 RATE_LIMITED` with `limit` (its name) and `retryAfterSeconds`, and the header `Retry-After`.

| Batch | Method and path | Change | Errors |
|---|---|---|---|
| 2 | `POST /me/test-notification` | Answers **202** at once with `{ id, results: [{channel, status: SENDING \| SENT \| NOT_SENT, reason}] }` | `429` (3 an hour, unchanged), `503 NOTIFICATIONS_BUSY` |
| 2 | `GET /me/test-notification/{id}` (new; `NOTIFICATIONS_OWN`, own tests only, kept 1 hour) | `{ id, results }` as above; the clients ask every 2 s for at most 60 s | `404` for the id of somebody else |
| 2 | Every address that starts a send through the dispatcher | New `503 NOTIFICATIONS_BUSY`, `retryAfterSeconds: 60`, text of AC-B046.1; nothing is stored | |
| 2 | Every JSON body | A whole number is a JSON integer or a string of digits only (optional minus). `3.5`, `1e1`, `"3\u0000"` give `400 VALIDATION_FAILED` with the field | |
| 3 | `POST /flat-imports/preview`, `POST /flat-imports`, `POST /flat-imports/error-file`, `GET /bill-runs/preview`, reminder preview and send, `/dashboard/**`, `/reports/**` | `429 RATE_LIMITED` with `limit` = `flat-import-preview`, `flat-import`, `flat-import-error-file`, `bill-run-preview`, `reminder-preview`, `reminder-send`, `reads`; a society-wide limit has the same name with `-society` | |
| 3 | Reminder send | `409 REMINDERS_BUSY` at once while a send of the society runs (text of AC-B004.3) | |
| 3 | Every request with a JSON body | `413 REQUEST_TOO_LARGE` above the size limit (text of AC-B004.5); `400 VALIDATION_FAILED` for one text above the largest text | |
| 3 | Every export | `429 EXPORT_SERVER_BUSY` also when the society already holds a place of this server | |
| 5 | `POST /auth/otp`, `POST /auth/login` | `deviceMark` (phone) is an opaque text of up to 219 characters that the phone stores and sends back as it is. Web: the cookie `hsp_device` holds the same text. No answer changes | |
| 6 | Start and steps of the own change of an address | `429 RATE_LIMITED` with `limit: account-mail` when no place for the code is left; nothing is changed | |
| 7 | Every upload of a PDF | `422 FILE_REFUSED` with reason `VIRUS` (text of AC-B065.2); `503 FILE_SCAN_UNAVAILABLE` (text of AC-B065.3). The developer keeps the status that refused files have today | |
| 7 | Every upload of a picture | Reason `TOOK_TOO_LONG` instead of "cannot be read" when the time limit ended the reading (text of AC-B084.1) | |
| 8 | Every export | New `EXPORT_TOOK_TOO_LONG` with the status of `EXPORT_TOO_LARGE`, detail key `.PERIOD` or `.NO_PERIOD` | |
| 8 | Flat export | Now also `EXPORT_IN_PROGRESS`, `EXPORT_SERVER_BUSY`, `429 RATE_LIMITED` | |
| 9 | Removal of a text of a complaint | The kind `PLACE` is accepted | as the other kinds |
| 9 | Publishing a normal notice | `429` with the code of the Urgent limit and the reason `NORMAL` (text of AC-B067.1 with the figure and the time) | |
| 9 | Steps of a handler that send a message | `429 RATE_LIMITED`, `limit: complaint-updates` (text of AC-B076.1) | |
| 10 | Bill details (the late-fee part) | New field `earlierDuesAmount` (money as a string, or `null`). `items` holds only the late bills the reader may see. `items` plus `earlierDuesAmount` add up to the line "Late fee" | |
| 11 | Search of payments | A zero byte in the search and a year of 9 digits give `400 VALIDATION_FAILED` with the field, not `409` | |

No endpoint exists for freeing a number, for the migration or for the change of the key. They are operator commands of the jar (section 5.9).
After each batch that changes the contract the developer runs the API sync (`scripts/api-sync.mjs`) and commits the changed contract and types with the item.

## 4. Data model
**After batch 6 the next free migration is V39** (V34 to V38 are built with the numbers below; checked 2026-12-28 before gate G-2, section 14.6). After batch 4 it was V37. When this was written it was V34. One migration for each batch that needs one, numbered in the order the batches are built. If an item needs a second migration inside a batch, it takes the next number and the later batches move up; the developer notes the real numbers in `03-dev-notes.md`.

| Migration | Batch | Item | Content |
|---|---|---|---|
| `V34__person_needs_membership.sql` | 2 | B-028 | Function `hsp_rls.person_needs_member()` (definer, fixed `search_path`) and `CREATE CONSTRAINT TRIGGER … AFTER INSERT ON person DEFERRABLE INITIALLY DEFERRED`: at the commit the person must have a row in `society_member`, else the commit fails with the constraint name `ck_person_has_member`. Before it: persons without any membership that nothing refers to are deleted; if one is referred to, the migration stops and names the count only |
| `V35__request_limits.sql` | 3 | B-004 | `ck_action_attempt_action` gets the new actions (section 5.2, at most 24 characters each); index `ix_action_attempt_society (society_id, action, attempted_at DESC)` |
| `V36__server_start.sql` | 4 | B-030, B-073 | `GRANT SELECT ON flyway_schema_history TO ${approle}`; `ck_mail_daily_count_class` gets `OPERATOR`; table `operator_warning` |
| `V37__known_requests.sql` | 5 | B-089, B-095 | Table `operator_pass`; column `mail_address_attempt.known boolean NOT NULL DEFAULT false` |
| `V38__changed_address_mail.sql` | 6 | B-091 | `ck_mail_daily_count_class` gets `CHANGED` beside the four names of V36 (`LOGIN`, `ACCOUNT`, `OTHER`, `OPERATOR`) *(corrected 2026-12-28 after gate G-1, section 13.7)*; table `held_mail` |
| `V39__file_scan.sql` | 7 | B-065 | Columns on `stored_file` and their check |
| `V40__push_token_cipher.sql` | 8 | B-044 | Columns on `device_registration` |
| `V41__complaint_place_removal.sql` | 9 | B-074 | The list of `removed_kind` gets `PLACE`; the place of a complaint can be empty after a removal, as the developer finds it done for the title |
| `V42__natural_label_order.sql` | 11 | B-043 | Function `hsp_natural_key`; a stored generated column `…_sort` beside every stored flat label that a list sorts by |

Batch 10 needs no migration. No applied migration is edited.

New tables
| Table | Column | Type | Constraints | Notes |
|---|---|---|---|---|
| `operator_warning` | `cause` | varchar(80) | PK | `COMPLAINT_CLOCK:<complaint id>`, `MEMORY_HIGH:<server name>`, `MEMORY_RISING:<server name>` |
| | `kind` | varchar(20) | CHECK in the three kinds | |
| | `society_id`, `subject_id` | uuid | NULL | ids only; no name, no text |
| | `fail_count` | integer | NOT NULL DEFAULT 0 | runs in a row that failed |
| | `first_seen_at`, `last_sent_at`, `ended_at` | timestamptz | `first_seen_at` NOT NULL | "once in 24 hours" reads `last_sent_at` |
| | | | No RLS (platform table like `mail_daily_count`); the application may SELECT, INSERT, UPDATE; rows older than 30 days after `ended_at` are deleted by the clean-up job through a definer function | |
| `operator_pass` | `id` | uuid | PK | |
| | `mobile_hash` | char(64) | NOT NULL, hex check | keyed hash, as `known_device.mobile_hash` |
| | `address_hash` | char(64) | NOT NULL, hex check | keyed hash of the network address key (`HmacHasher.addressKey`) |
| | `person_id` | uuid | NOT NULL, FK `person` | forgotten with the devices of the person |
| | `created_at`, `expires_at` | timestamptz | NOT NULL | 30 minutes |
| | | | Index `(mobile_hash, address_hash, expires_at)`; no RLS (as `known_device`); purge by a definer function after 24 hours | |
| `held_mail` | `id` | uuid | PK | |
| | `society_id` | uuid | NOT NULL, FK, RLS as every society table | |
| | `delivery_id` | uuid | NOT NULL, UNIQUE, FK to the Delivery | one held message for one Delivery |
| | `to_address` | varchar(254) | NOT NULL | the old address; the row is deleted in the transaction that records the send |
| | `send_after` | timestamptz | NOT NULL | 00:05 of the next day in India |
| | `created_at` | timestamptz | NOT NULL | rows older than 3 days are deleted and the Delivery ends as Skipped with `DAILY_EMAIL_LIMIT` |

Changed tables
| Table | Column | Type | Constraints | Notes |
|---|---|---|---|---|
| `stored_file` | `scan_required` | boolean | NOT NULL DEFAULT true; the migration sets it to false for rows that exist | D-20: stored PDFs are not scanned afterwards |
| | `scan_result` | varchar(8) | NULL, CHECK `= 'CLEAN'` | |
| | `scanned_at` | timestamptz | NULL | |
| | | | CHECK `kind <> 'PDF' OR NOT scan_required OR scan_result = 'CLEAN'` | A PDF that was not scanned cannot be stored at all (AC-B065.6) |
| `device_registration` | `push_token_cipher` | bytea | NULL | 12 bytes nonce, cipher text, 16 bytes tag |
| | `push_token_key` | smallint | NULL | number of the key |
| | `push_token` | varchar(512) | becomes NULL-able | CHECK: exactly one of `push_token` and `push_token_cipher` is set. The plain column is dropped in a later release (section 11.3) |

## 5. Backend components

### 5.1 Batch 2
**B-062 `OpeningBalanceService.save`.** One transaction and the billing lock, as today. The per-row `saveAndFlush` and `flush` go. The changed rows are worked on in chunks of 500: the dues, credits and allocations of the flats of a chunk are read with one query each, the rows are saved, `DuesLedger` runs its `settle` step for each flat on the loaded rows, and the chunk is flushed once (`batch_size: 50` is set already; add `order_updates: true`). One audit row for each changed flat stays. The developer measures first where the 45 ms a row go, and writes it down. If the target cannot be met without another transaction rule, he stops and comes back (AC-B062.3 is fixed).

**B-046.**
- `NotificationDispatcher`: 4 threads and a `Semaphore` of `hsp.notification.dispatch-queue` (default **200**) sends. `sendAfterCommit` takes a place inside the transaction; no place: `HspException(NOTIFICATIONS_BUSY)` (503), the transaction rolls back and nothing was stored. The place is given back when the send ends or the transaction rolls back.
- Test message: `TestNotificationService.send` makes the request, hands it to the dispatcher and answers `SENDING`; the result is read later by id (section 3).
- `StrictNumbersModule` (`com.hsp.common.json`): deserializers for `int`, `long`, `short` and their boxes and `BigInteger`. Accepted: a JSON integer; a string that is only digits with an optional minus. Everything else: the existing 400 with the field. Decimal fields (money) are not touched.
- Pool and time limit: `spring.datasource.hikari.maximum-pool-size: ${HSP_DB_POOL_SIZE:20}` and `connection-init-sql` that sets `statement_timeout` to `${HSP_DB_STATEMENT_TIMEOUT:60s}`. Not as a setting of the database role: `DatabaseRoleCheck` refuses a role with own settings. `ExportGate` sets `SET LOCAL statement_timeout` to its own time limit (120 s) at the start of its transaction. Why 20: about 8 connections for background work (dispatcher 4, login codes 2, workers and jobs 2), 2 for exports, 10 for requests; two servers use 40 of the 100 connections PostgreSQL allows by default. A statement that is cancelled keeps the answer it has today; no new text in this round.
- AC-B046.5: no code change. A test fills the queue of the dispatcher and shows that a login code still goes out.

**B-093.** `application.yml` keeps the category that the finding names at INFO, like the others in the list. `NoSecretAnywhereIT` runs its scenes with the root level TRACE and searches the log for a full mobile number and a full e-mail address of its test people (masked forms allowed). The developer runs it once without the change, to see it red, and notes it.

**B-028.** V34 (section 4). `ConstraintErrors` learns the name `ck_person_has_member`. The developer reads every place that inserts a `person` (invite, flat screens, import, `setup`, test fixtures) and confirms that the membership is written in the same transaction.

### 5.2 Batch 3: request limits
`ActionLimiter.takeAlone(society, member, limit)`: a short transaction of its own, advisory lock `limit:<action>:<member>`, count, insert. A society-wide limit locks `limit:<action>:<society>` and counts all members. A refusal is recorded once per window, as today. `@RequestLimit(person = …, society = …)` on the controller method names the limits; one interceptor calls the limiter after the login and the permission check, before the work. The figures are settings under `hsp.limits.*`; `StartupSettingsGuard` checks their ranges.
**As built (2026-12-28):** the "interceptor" is an advisor right behind the permission check, `JsonBodyLimitFilter` is the existing `RequestBodyLimitFilter`, and one more limit exists (`heavy-picture`). The table of what is there: `03-dev-notes.md`, batch 3, section 2; section 13.7 rows 1 to 3.

| Limit (`limit` in the answer) | Per person | Per society | Action in `action_attempt` |
|---|---|---|---|
| `flat-import-preview` | 20 in 10 minutes | 60 an hour | `IMPORT_PREVIEW` |
| `flat-import` | 10 in 10 minutes | 30 an hour | `IMPORT_RUN` |
| `flat-import-error-file` | 20 in 10 minutes | 60 an hour | `IMPORT_ERRFILE` |
| `bill-run-preview` | 6 a minute | none | `BILLRUN_PREVIEW` |
| `reminder-preview` | 6 a minute | none | `REMINDER_PREVIEW` |
| `reminder-send` | 6 a minute | one at a time (lock) | `REMINDER_SEND` |
| `reads` (`/dashboard/**`, `/reports/**`) | 120 a minute | none | `READS` |
| Audit rows `SESSION_RENEWED_AGAIN` | 60 an hour over all sessions | | `RENEWED_AGAIN` |
Each action has a second name ending in `_NOTED` for the one record per window.

- **Reminder send:** `AdvisoryLock.tryLock("dues-reminder:<society>")`; not free: `409 REMINDERS_BUSY` at once.
- **JSON size:** `JsonBodyLimitFilter` before Spring MVC. A body that is not multipart: `Content-Length` above the limit is refused with 413 before a byte is read; without a length the stream is counted and cut at the limit. Limit `hsp.web.json-max-bytes` (65,536). The addresses in `hsp.web.json-large-paths` get `hsp.web.json-large-max-bytes` (1,048,576): those that carry one row for every flat (opening balances; a one-time charge and a reminder for chosen flats; the developer lists them with a test of 5,000 rows and 2,000 flats). Multipart keeps the limits of Spring (5 MB a file).
- **One text:** `StreamReadConstraints.maxStringLength` = `hsp.web.json-max-string` (default 20,000; the developer lists the largest `@Size` of the code and raises the figure if one is larger).
- **SEC-25:** before the audit row `SESSION_RENEWED_AGAIN` is written, the rows of the person in the last hour are counted; from the 61st on none is written. The answer and the session do not change.
- **Exports:** `ExportGate` keeps the societies that hold a place. A society that holds one waits for `slot-wait` and then gets `EXPORT_SERVER_BUSY`. With `max-concurrent: 1` nothing changes.
- **AC-B004.9:** the developer repeats the measurement of F-009 SEC-2 with `tools/load-test` (two accounts with heavy pictures, a third person uploads) and writes the figures into `03-dev-notes.md`. **Remedy, built only if the third person still gets a refusal:** a person whose pictures ended at the time limit 5 times in an hour is refused further picture uploads for the rest of that hour (429, counted by `UploadTries`). No third picture place: it would cost about 145 MB more memory.

### 5.3 Batch 4: server definition (ADR-019)
**As built (2026-12-28):** the proxy does more than this section says (the body waits at the proxy, login first for a file, 40 places for uploads and for downloads, 411 without a length), and the application gets `HSP_DB_BINDING_KEY`. The valid text is ADR-019 with its two amendments and the ratification; section 13.7 rows 7 to 9 say what follows for batches 5, 7 and 8.
New folder `infra/server/`:
| File | Content |
|---|---|
| `compose.yaml` | Services `proxy` (Caddy), `api`, `web`, `migrate` (same image as `api`, runs once and ends), and behind compose profiles `db` (PostgreSQL) and `scan` (ClamAV, batch 7). Only `proxy` publishes ports (80, 443). `api` and `web` have no published port and sit on an internal network with a fixed subnet (`HSP_SERVER_SUBNET`); the proxy has a fixed address in it. Every value comes from an `.env` file; no secret and no domain is in the repository |
| `Caddyfile` | Two site blocks, `{$HSP_WEB_HOST}` → `web:3000` and `{$HSP_API_HOST}` → `api:8080`. `tls {$HSP_TLS}` (`internal` for a test; empty on a server, then Caddy fetches the certificate itself). `header Strict-Transport-Security "max-age=31536000"`. `request_body` limits: 65,536 bytes for JSON, 1,048,576 for the large paths, 5,505,024 (5 MB + 256 KB) for multipart. `response_header_timeout {$HSP_PROXY_TIMEOUT:150s}`. `/actuator/*` is not forwarded. No `trusted_proxies`: Caddy then overwrites a forwarded address that the caller sent |
| `backend.Dockerfile`, `web.Dockerfile` | They only pack what was built outside: the jar on `eclipse-temurin` 21 JRE; the stand-alone output of Next.js on `node` 24. `next.config.ts` gets `output: 'standalone'` |
| `postgres/` | Start settings `-c log_error_verbosity=terse`; a script that makes the owner role (`NOSUPERUSER NOCREATEROLE NOCREATEDB NOBYPASSRLS`, owner of the database) and the application role. The bootstrap superuser exists only in the database container |
| `smoke.sh`, `compose.smoke.yaml`, `.env.smoke` | Start the definition for a test: project name `hsp-servertest`, ports 18080 and 18443, `HSP_TLS=internal`, profile `dev` with the mail catcher and the local S3 image as extra services, invented values only. Then the checks of section 10, then `down -v`. It stops only what it started |

`api` settings in the definition: `JAVA_TOOL_OPTIONS=-Xmx${HSP_API_HEAP_MB:-512}m -XX:+ExitOnOutOfMemoryError`, `MALLOC_ARENA_MAX=2`, memory limit `${HSP_API_MEMORY_MB:-1712}m` (heap + 1,200 MB; `smoke.sh` fails when the limit is smaller than heap + 1,200), `restart: unless-stopped`, `HSP_DB_MIGRATE_AT_START=false`, no owner name or password. `server.forward-headers-strategy=native`, `server.tomcat.remoteip.remote-ip-header=X-Forwarded-For`, `protocol-header=X-Forwarded-Proto`, `internal-proxies` = exactly the address of the proxy. `StartupSettingsGuard` learns: with `native`, `internal-proxies` must be set by hand and must not be one of the wide default ranges; outside local, test and dev `migrate-at-start=true` and a present `DB_OWNER_PASSWORD` are refused.

**Migration step (B-030).** Command `migrate`: starts no web server, runs Flyway with `DB_OWNER_USERNAME` and `DB_OWNER_PASSWORD`, prints the versions, ends with 0 or an error code. In the running application with `migrate-at-start=false` a `FlywayMigrationStrategy` uses the application's own connection, runs no migration, and stops the start with one line (`The database is at V33, this version needs V42. Run the migration step first.`) when a migration is pending, unknown or changed. It writes nothing.

**B-073:** section 8.2.

### 5.4 Batch 5: nobody can be kept out (ADR-006 amended)
What stays: every figure of F-025 AC-12.1 to 12.6, the answer of `/auth/otp`, the two stages after the answer, the lock of a number.

- **B-090, the device token.** The cookie `hsp_device` (web) and `deviceMark` (phone) hold up to **5 marks** joined by `.`, newest first. The server makes and reads the text; the clients keep it as it is. After a login: the mark of the list that is known for this number is refreshed and moved to the front; if there is none, a new mark is made and put in front; the list is cut to 5. `KnownDevices.isKnown` checks all marks in **one** statement that always gets exactly 5 hashes (missing ones are filled with the hash of the empty mark), so the work is the same with and without marks. The table does not change, and nothing in the database ties the people of one device to each other. `forget(person)` removes the rows of one person; the marks of the others keep working (AC-B090.4).
- **B-089, the address opened by the operator.** Command `free-number --mobile <number> --address <network address>` *(corrected 2026-12-28, section 14.3: the two values come from the environment variables `HSP_SETUP_MOBILE` and `HSP_SETUP_NETWORK_ADDRESS`, like the other commands, so that they are in no list of processes)*: looks up the person, writes `operator_pass` (keyed hashes, 30 minutes), writes the audit row `NUMBER_FREED` with the actor `operator` and the person as target, without number and address, and prints masked values. Unknown number, missing or invalid value: `NOT DONE`, error code, nothing written. In `LoginCodeService.requestCode`: `known = a mark is known OR an open pass exists for (number, address)`; both look-ups always run. A known request is treated exactly as a known device today: when the limits of the number are used up it may take from the reserve (3 in 24 hours for the number, over devices and passes together). Requests from every other address are answered as before, so a stranger learns nothing from the answer or its time. The pass ends after 30 minutes, with the first login of the number, and when the devices of the person are forgotten.
- **B-095, kept places.** `MailBudget.takeForLoginCode(addressHash, society, known)`: at most `login-codes-per-address-hour` (10) rows in the hour in all, and at most 10 − `login-codes-kept-for-known` (2) = 8 of them from requests that are not known, in any order *(confirmed 2026-12-28, section 14.2)*. The row stores `known`. `known` travels in memory from the request to the stage that takes the place (`Pending`); no column on `login_code`.
- **Count of network addresses (asked with B-089).** Read in `HmacHasher.addressKey`: an IPv6 caller counts as its /64 network, an IPv4 caller as its address. Behind the proxy the real address is used (A-2). No figure changes.
- **README**, part "The only Society Admin cannot log in": a fourth case with the command and the rule of D-17 and D-25: the operator calls back the registered mobile number, asks the person to stay on one connection (Wi-Fi, not mobile data) and to read out the public network address of that connection, runs the command, asks the person to request a code within 30 minutes, and notes date and case. A resident asks through a Society Admin of his society.

### 5.5 Batch 6: messages about an address
- **B-092.** `DefaultAddressProofs`: a new address can be named while the proof is younger than 15 minutes (as today). The check at the last step accepts the proof when it is younger than 15 minutes **or** the code that is being entered was asked for with this proof and is still valid. No setting changes; the texts keep "15 minutes".
- **B-091.**
  - `MailClass.CHANGED` (`com.hsp.notification.api`; beside `LOGIN`, `ACCOUNT`, `OTHER` and the `OPERATOR` of batch 4 *(corrected 2026-12-28 after gate G-1, section 13.7)*) for the type `LOGIN_EMAIL_CHANGED_OLD` only. Settings: `account-per-day` 160 (was 200), `changed-per-day` 40, `account-society-floor` 20, `changed-society-floor` 5. `ACCOUNT` and `CHANGED` are shared between societies with the existing formula (the limit divided by the active societies, at least the floor, at most the limit; one society has it all).
  - No place today: the dispatcher writes `held_mail` (the address it holds in memory) and puts the Delivery back as Queued with the new reason `HELD_FOR_NEXT_DAY` and the time 00:05 of the next day in India. `DeliveryWorker` reads the address of such a Delivery from `held_mail`, takes the place first, sends, and deletes the row in the transaction that records the result. The values of this type hold no secret (`name`, `society`, `when`, `by`) and are stored with the request, so the text names the real time of the change (AC-B091.4). The lease and the rule for an interrupted send stay: never twice.
  - Codes of a change (AC-B091.5): the place of the code is taken **inside the request** (all or none, as for a login code). No place: `429` with `limit: account-mail` and the seconds until the next day; nothing is changed. The sender does not take a second place for such a code.
  - All three ways go through `AddressChangeMessages.addressChanged`, so one change covers them.
- **B-097.** `AddressChangeMessages`, `LoginCodeMail` and the code mails of a change ask one helper whether the mail may name the person: only when the target address is the stored address of the person and it is confirmed. Otherwise the request carries the variant `unnamed`, and the renderer uses `<key>.unnamed` (texts of the requirements). `TemplateCatalogue` refuses to start when an `unnamed` Template uses `{name}`.
- **B-096.** `tellTheOtherAdmins` asks "committee role now, or at any moment in the last `hsp.account.committee-lookback` (7 days)", read from the role rows and the audit rows `ROLES_CHANGED`. Second half: when a committee role is given, and somebody else changed the address or the number of that person within the last 7 days, and no item was sent for that change, the item is sent now (request key = the key of the change, so it is made once).
- **B-094.** A refused invite, change of a number or change of an address (refused because of stored data) throws inside the transaction, which rolls back. After the roll-back the same hook that records a reached limit today writes, in its own transaction, one `PEOPLE_ADMIN` row and the audit row `ADMIN_ACTION_REFUSED` (admin, kind of action; no number, no address). A validation error (wrong format) is not counted.
- **B-098.** The count and the list behind it use one condition: no address, or `EmailAddress.parse` fails. The developer puts the condition into the query (a format check in SQL that agrees with `EmailAddress` for the test list) or filters in Java; one place only.

### 5.6 Batch 7: files (ADR-017 amended)
**Read section 13.7 row 8 first** (2026-12-28): how an upload reaches the API behind the proxy since rework 1, and what that means for the scan, its two time limits, the texts and the check in `smoke.sh`. Task T-7.4 (B-107, section 13.5) is proposed for this batch.
- `FileScanner` (`com.hsp.common.storage`): `Result scan(byte[] content)` → `CLEAN`, `INFECTED`, `NOT_AVAILABLE`.
  - `ClamAvScanner`: opens a TCP connection to `hsp.storage.scan.host:port` (3310), sends `zINSTREAM` with the bytes in chunks, reads one line. `OK` → clean, `FOUND` → infected, everything else and every I/O error → not available. Connect 2 s, answer 30 s. About 60 lines, no library.
  - `EicarStubScanner`: infected when the bytes hold the standard test string, else clean. Allowed in local, test and dev only.
  - `hsp.storage.scan.mode`: `clamav` or `stub`. `StartupSettingsGuard` refuses `stub` and a missing host in staging and production.
- `FileStorageService.upload`: for a PDF, after the content check and before the store: clean → stored with `scan_result = CLEAN`, `scanned_at`; infected → `FileRefusal.VIRUS`, nothing stored, audit row `FILE_REFUSED_BY_SCAN` (who, when; no file, no name); not available → 503. The try counts in `UploadTries` as today. Pictures are not scanned (they are made anew, ADR-017 rule 6).
- `StorageStartupCheck` sends `PING`. No answer: one WARN line, the server starts (E-3). The scan service is not part of the readiness check.
- **B-084:** the listener that ends a reading at the time limit marks the refusal as `TOOK_TOO_LONG`; texts in three languages on the server and in both apps.
- **B-069:** `FileStorageService.attach` stores the position of each file as its place in the list that was sent. Same for expenses.

### 5.7 Batch 8: exports and push tokens
- **B-082:** `SpreadsheetWriter` writes a text so that Excel shows the typed characters: an underscore that starts the pattern `_xHHHH_` is written as `_x005F_`. The quote prefix rule stays and is applied to the typed text.
- **B-083:** `ExportGate` catches the end of its time limit (the time-out of the transaction or of a statement), counts the try in a transaction of its own and throws `EXPORT_TOOK_TOO_LONG`.
- **B-085:** `ExportGate.guard(caller, kind, work)` holds the checks of `make` (one at a time, place, 30 an hour, count). `make` = `guard` + rendering + the audit row `EXPORT`. The flat export calls `guard` with the new `ExportKind.FLATS` and keeps its own audit row.
- **B-044:** `DataCipher` (AES-256-GCM; the id of the row is bound in as associated data, so a cipher text copied to another row does not open). Settings `HSP_DATA_KEY` (32 bytes, base64), `HSP_DATA_KEY_ID` (1 to 32,767), `HSP_DATA_KEY_OLD` (optional list `id:key`). `StartupSettingsGuard` refuses a missing or short key and the marked local key outside local, test and dev. `DeviceStore` writes cipher and key number and reads through the cipher. A step at the start (and every hour while a plain row exists) encrypts the old rows in chunks under an advisory lock, safe with two servers. Change of the key: start with the new key and number and the old one in `HSP_DATA_KEY_OLD`, run `rekey-data`, remove the old key. The token stays out of `toString`, answers, logs, tries and audit, as today.

### 5.8 Batches 9 to 11
- **B-067:** under `NoticeLock`: the count of the steps of the last 24 hours that made an Inbox item for every reader (publishing a normal notice, and each other such step the developer lists, D-22), against `hsp.notice.normal-per-day` (20). Urgent notices keep their own count.
- **B-074:** the removals get the kind `PLACE` (V41); the place reads "Removed by the committee on <date>"; search, lists, history and messages must give nothing (the developer checks each read he finds and lists them). The hint stands beside the reason field of every removal dialog.
- **B-075:** when a text is removed, the `request_hash` of **every** row whose hash was made from that text is overwritten with a random value: title, description, place, comment, internal note, resolution note, reason, text of a rating (`RATE`, and `CONFIRM` with a rating), "Work given to". The request key stays, so the same request sent again is refused and makes no entry.
- **B-076:** one constant `ComplaintRules.NOTIFYING_HANDLER_KINDS` names the steps of a handler that send a message. The notifier and the limit both read it. Under the lock of the complaint: 10 such entries in the last hour → 429. A test shows for every kind that it sends exactly when it is in the list.
- **B-077, B-072 (text), B-059, B-049:** texts only. `DocumentService.categoryText` reads the labels that the screens use.
- **B-072 (plural):** `NotificationTypeDefinition.Builder.pluralBy("count")`; the renderer uses `<key>.one` when the value is 1 and the bundle has it. English, Hindi and Marathi need only "one" and "more".
- **B-048:** `FlatBillingFacts.billViewerLinks`: a link without a date of its own whose tenancy is deleted gives no bill (the row is skipped).
- **B-055, B-057:** `ReasonText`: every code point at both ends that is white space, a separator (Unicode Z) or an invisible format character (zero width space and joiners, word joiner, byte order mark) is removed; then 5 to 200 code points. One annotation on every reason field; the cleaned text is stored. `reason-rules.json` holds the cases for the server test and the shared `reasonSchema`. The developer lists every reason field he finds in `03-dev-notes.md`.
- **B-050:** titles are counted in code points on the server (`codePointCount`) and in the forms (`[...text].length`), as the database does (D-32).
- **B-052:** the late-fee details are built for the reader: `BillingVisibility` says which late bills he may see; the others are summed into `earlierDuesAmount`; `null` when the sum is zero (E-6). The same code feeds the API and the PDF.
- **B-060:** in the transaction that saves the switch: `notifications.request(EXPENSE_APPROVAL_SWITCHED)` to `RecipientRule.persons(...)` of every Active Society Admin and Treasurer except the one who switched. Values `who`, `state`, `when`.
- **B-043:** `hsp_natural_key` turns every run of digits into a fixed width. `SortableFields` maps the sort by flat label to the generated column, once. The "Status" cell shows the existing text of the state, or "-".
- **B-022, B-087, B-024, B-007:** as the requirements say; no design question.

### 5.9 Operator commands (new)
| Command | Needs | Does | Output |
|---|---|---|---|
| `migrate` | Owner name and password in its own environment | Runs the migrations, starts no server | Versions; error code when it fails |
| `free-number` (values in `HSP_SETUP_MOBILE`, `HSP_SETUP_NETWORK_ADDRESS`) | Application role | Section 5.4 | Masked values; `NOT DONE` with the reason |
| `rekey-data` | Application role, both keys | Section 5.7 | Counts only |
All follow the pattern of `change-email` and `renew-invite` (`OperatorCommandIT`). **Rule (2026-12-28, section 14.3):** an operator command takes a personal value or a secret from an environment variable `HSP_SETUP_…`, never from an argument.

## 6. Front-end (web and mobile)
| Batch | Web | Mobile | Shared |
|---|---|---|---|
| 2 | Test message: shows "Sending…" and asks for the result | Same | API client for the two addresses; text of `NOTIFICATIONS_BUSY` |
| 3 | Texts of the new refusals in the existing error display | Same | Texts; `Retry-After` handling exists |
| 5 | Nothing (the cookie is made and read by the server) | `secureTokenStore`: the stored mark may be up to 219 characters and is never parsed | Schema of `deviceMark` |
| 6 | Own change of an address shows the wait when no place is left; People list: new text of the count | Same where the phone has the screen | Texts |
| 7 | Texts for `VIRUS`, `FILE_SCAN_UNAVAILABLE`, `TOOK_TOO_LONG` in the upload component (one place) | Same | Texts |
| 8 | Text of `EXPORT_TOOK_TOO_LONG` in the export button (one place) | Same | Texts |
| 9 | Removal dialog: kind "place", hint beside the reason; texts of the limits | Texts of the limits; the place reads "Removed by the committee on <date>" (removal is web only, as F-009) | Texts; type of the removal kind |
| 10 | Late-fee details: row "Earlier dues of the flat"; forms use `reasonSchema` and the code-point count; Inbox label of the new type | Same | `reasonSchema`, `charges.ts`, texts, label `notificationType.EXPENSE_APPROVAL_SWITCHED` |
| 11 | "Status" cell, warnings table in file order, no left-over file name, column "Payment" at 390 px | Heading "Overdue dues (defaulters list)"; test for the renewal token | |

## 7. Security design
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| Every limit of batch 3 | The logged-in person | Counted per member and society in `action_attempt` (RLS by society). Nobody sees a count of another person. Counted after the permission check, so a person without the permission uses no place |
| `/auth/otp` | Public | The answer and its time do not depend on the number, on a mark or on a pass (section 5.4). The look-ups for marks and for a pass always run |
| `operator_pass`, `known_device` | The application, by keyed hash only | No number and no address is stored readable. A forged row gives code requests, not a session; codes go to the registered mailbox only |
| `free-number`, `migrate`, `rekey-data` | The operator at the server | No endpoint, no screen. Audit row with `operator`, without number and address |
| `held_mail` | The application, RLS by society | Holds one old address for at most 3 days; deleted with the send. Never in an answer, a log or the audit log |
| API port | The proxy only | Not published; forwarded address trusted from the proxy's address only |
| Owner password of the database | The migration step only | Not in the environment of the running application; the guard refuses it there |
| `GET /me/test-notification/{id}` | The person who asked | Member and society from the session; another id: 404 |
| PDF uploads | As today | Scanned before the store; a PDF without a clean scan cannot be stored (database check) |
| Push token | The application with the key | Cipher text in the database; key in the environment only |
| Late-fee details | As today | The answer holds only rows the reader may see, plus one amount |
| Operator warning | The operator address | Ids only; no name, number, address or text of a complaint |

Rate limits: section 5.2 and the limits of items B-067, B-076, B-094. Sensitive data in logs: B-093 for every root level; the proxy logs no request body and no cookie (access log off by default, or without headers).

## 8. Jobs, notifications, integrations

### 8.1 Notification types
| Type | Category | Channels | Recipients | Values | Request key |
|---|---|---|---|---|---|
| `EXPENSE_APPROVAL_SWITCHED` (new, B-060) | `COMMITTEE_ALERTS` | Inbox, push | Every other Active Society Admin and Treasurer | `who` (name), `state` (label on / off), `when` | `expense-approval:<audit id of the switch>` |
| `LOGIN_EMAIL_CHANGED_OLD` (changed, B-091) | unchanged | E-mail | unchanged | unchanged | Mail class `CHANGED`; may be held for the next day |
| `COMMITTEE_LOGIN_CHANGED` (changed, B-096) | unchanged | unchanged | Also when the role ended up to 7 days before, or began up to 7 days after | unchanged | The key of the change |
| `COMPLAINT_OVERDUE_SUMMARY` (changed, B-072) | unchanged | unchanged | unchanged | `pluralBy("count")`, Templates `.one` | unchanged |
Templates of B-060 and the `.one` and `.unnamed` variants: English in the normal bundles; Hindi and Marathi of every text that can go out as a mail in `notifications-p1_hi/_mr.properties` (unapproved, D-14). *Corrected 2026-12-28 (section 14.3, and 13.7 row 14): a text that can go out as a mail and is new in this round stands in `notifications-p1` in **all three** languages, the English one too. An unapproved bundle needs its English file, and a mail is in one language.*

### 8.2 Operator warnings (B-073)
| Cause | Begins | Ends | Read from |
|---|---|---|---|
| `COMPLAINT_CLOCK` | The same complaint was left out in `hsp.ops.clock-fail-runs` (12) runs in a row | The complaint goes through a run, or is closed | `ComplaintClockWork`, where a complaint is "left out" today |
| `MEMORY_HIGH` | Memory above 90 % of the limit in 5 samples in a row (one a minute) | Below 85 % for 15 minutes | Linux: `memory.current` and `memory.max` of the container. No such limit: `HSP_MEMORY_LIMIT_MB`. Neither: the check is off, with one INFO line at the start |
| `MEMORY_RISING` | Not in the first 6 hours after the start. The lowest sample of an hour is at least 60 MB above the one 12 hours before, and at least 9 of the 12 hours went up | The next 12 hours do not meet the rule | Same samples |
`OperatorWarnings.begin(cause, …)` and `.end(cause)`: a WARN line every time; a mail when `HSP_OPERATOR_EMAIL` is set and `last_sent_at` is older than 24 hours; one mail "ended". The mail takes a place of the class `OPERATOR` (20 a day) and is sent on a thread of its own through `SmtpMail`. It never touches the queues or the places of the login codes (AC-B073.6). Text in English, ids only.

### 8.3 Scan service and images
| Image | Version (checked 2026-12-28) | Licence | Used in |
|---|---|---|---|
| `caddy` | 2.11.9 (released 2026-11-05) | Apache-2.0 | Server definition, proxy tests |
| `clamav/clamav` | 1.4.7 (LTS line; 1.5.5 is the newest feature release, both of 2026-11-18) | GPL-2.0. HSP does not link it and ships no part of it; it talks to the running service over the network | Server definition (profile `scan`), one test class |
| `eclipse-temurin` 21 JRE, `node` 24 | The developer pins the exact tags | GPL-2.0 with Classpath Exception; MIT | Server definition |
Every new image gets a line in `.github/scripts/ci-images.sh` with its digest and two sources that need no account (the developer checks with `docker buildx imagetools inspect` that the mirror has the same digest; if no second public mirror has an image, Docker Hub is the second source, as for `ryuk`).

**Memory of the scan service.** The official page asks for at least 3 GiB and advises 4 GiB, because a reload of the signatures holds two copies for a short time. The definition switches that off (`ConcurrentDatabaseReload no`): scanning then stops for some seconds during a reload, and HSP answers "cannot be checked at the moment" in that time. Limit of the container: **2,048 MB**. The developer measures the real use after a start and after a reload in batch 7 and corrects the figure in the README and in ADR-017. It is on top of the 1,712 MB of the API.
**Locally.** The computer of batches 1 to 4 has 15.7 GB, 4.6 GB were free when I looked, and Docker has 8 GB (true for that computer only *(corrected 2026-12-28 after gate G-1, section 13.7)*). On every computer the scan service is not started by any local command by default: `stub` is the local mode, and `ClamAvScannerIT` runs locally only with `HSP_TEST_SCAN=1`. In CI it always runs.
**CI time.** Both integration jobs stood at about 11.5 to 12 minutes after batch 1; since batch 3 there are three (section 13.7 row 6). Rule for every batch: the developer writes the times of all jobs into `03-dev-notes.md`; a job above 13 minutes in a green run is brought down in the same batch (move a package in `it-part-1.txt` or `it-part-3.txt`, or add a part). The proxy tests and `ClamAvScannerIT` go into the new job `server` (below) if they would push a part above 13 minutes.

### 8.4 CI
New job **`server`** (batch 4): builds the jar and the web output, runs `infra/server/smoke.sh`. Target below 10 minutes. From batch 7 on it starts the profile `scan` too and sends the standard test file through the proxy. **The job names for B-088 are** (as built *(corrected 2026-12-28 after gate G-1, section 13.7)*): `backend`, `backend-integration-1`, `backend-integration-2`, `backend-integration-3`, `frontend`, `e2e-1`, `e2e-2`, `server`. The check of batch 7 through the proxy logs in first (section 13.7 row 8).

## 9. Task breakdown for the developer
One commit for each item (`P1: dev — B-0XX <what>`); an item with several tasks may have several commits. Each task ends with its tests green. "Turned round" means: the test that recorded the weakness now proves the repair, and loses `knownGap_` or `_recorded` in its name.

### Batch 2: Load and stored data (V34)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-2.1 | B-062: chunks of 500 in `OpeningBalanceService.save` and a bulk path in `DuesLedger`; measurement written down | AC-B062.1 to .4 | New `OpeningBalanceTimingIT` (2,000 rows in 10 s, 5,000 in 30 s; a billing write of the same society gets "busy" during the save, another society does not; one audit row a flat); the old opening-balance and ledger tests unchanged and green |
| T-2.2 | B-046: bounded dispatcher, error `NOTIFICATIONS_BUSY`, texts in three languages | AC-B046.1 | `NotificationDispatcherQueueIT`: full queue → 503 at once, nothing stored, place free again after a roll-back |
| T-2.3 | B-046: test message through the dispatcher, the read by id, web and phone | AC-B046.2 | `TestNotificationIT` extended (202 at once with a slow mail server; result by id; id of another person 404); component tests web and phone |
| T-2.4 | B-046: `StrictNumbersModule` | AC-B046.3 | `StrictNumbersTest` (unit) and `StrictNumbersIT` over one endpoint of each feature: three bad forms 400 with the field, `3` and `"3"` as before |
| T-2.5 | B-046: pool 20, statement time limit, `SET LOCAL` in `ExportGate`; test that a login code goes out while the dispatcher queue is full | AC-B046.4, AC-B046.5 | `StatementTimeLimitIT` (a statement of 61 s is cancelled, an export statement is not); the bulk reminder timing test to 500 flats green; `LoginCodeWhileBusyIT` |
| T-2.6 | B-093: log category, `NoSecretAnywhereIT` at TRACE for numbers and addresses | AC-B093.1 to .3 | `NoSecretAnywhereIT` (red without the change, noted) |
| T-2.7 | B-028: V34, `ConstraintErrors`, reading of every insert of a person | AC-B028.1 to .3 | `RlsSecurityTesterIT.sec5_…` turned round (the commit is refused; the number is free afterwards and an invite works); invite, flat, import and `setup` tests green; migration test from V33 with a person without a membership |

### Batch 3: Request limits (V35)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-3.1 | `ActionLimiter.takeAlone`, society-wide limits, `@RequestLimit` and its interceptor, settings and guard, V35, texts | AC-B004.10, AC-B004.11 | `RequestLimitIT`: after a restart of the context; two limiters on one database at the same moment take the last place once; 429 with `Retry-After`, `limit` and the text in three languages; a person without the permission uses no place |
| T-3.2 | Limits on the three import addresses | AC-B004.1 | `FlatImportLimitIT`: per person and per society, each address |
| T-3.3 | Limits on the bill-run preview, the reminder preview and send; `REMINDERS_BUSY` | AC-B004.2, AC-B004.3 | `BillRunPreviewLimitIT`, `ReminderLimitIT` (the 7th in a minute; a second send during a send gets 409 within a second) |
| T-3.4 | Limit `reads` on dashboard and reports | AC-B004.4 | `ReadsLimitIT` |
| T-3.5 | `JsonBodyLimitFilter`, large paths, largest text | AC-B004.5, AC-B004.6 | `JsonBodyLimitIT`: 413 with and without `Content-Length`, the body is not read; a text above the limit 400; opening balances of 5,000 rows and a charge for 2,000 flats pass; an upload of 5 MB passes |
| T-3.6 | SEC-25: cap of audit rows | AC-B004.7 | `SessionRenewedAgainCapIT`: 61st row not written over two sessions, the sessions behave as before |
| T-3.7 | One export place for one society | AC-B004.8 | `ExportGateSecurityIT.sec3_…` turned round |
| T-3.8 | Measurement of F-009 SEC-2 again, written down; the remedy of 5.2 only if needed | AC-B004.9 | Figures in `03-dev-notes.md`; if the remedy is built: `HeavyPictureLimitIT` |
| T-3.9 | All browser tests and timing tests with the limits on, no figure raised in a test profile | AC-B004.11 | Full `e2e` and the timing tests of 2,000 flats green; the figures in the test profile equal the defaults (a test reads the two files) |

### Batch 4: Server and proxy (V36, ADR-019)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-4.1 | Command `migrate`, `migrate-at-start`, validating strategy, guard rules, V36 (grant), owner script | AC-B030.1 to .4 | `MigrationStepIT`: empty database with an owner without superuser rights → newest version; database at V33 with data → newest version; application against a database that is behind refuses with the line and the history is unchanged; the environment and the settings of the running application hold no owner password; local start as before |
| T-4.2 | `infra/server/` (compose, Caddyfile, two container files, PostgreSQL settings), `output: 'standalone'`, guard rule for `internal-proxies`, images in `ci-images.sh`, README "Server" | AC-B004.12, .13, .15, .16, .18, .19 | `ProxyIT` (Caddy in a test container with the same Caddyfile, in front of the test server): HSTS header; HTTP is redirected and carries no data; 413 from the proxy for JSON above 64 KB and a file above 5 MB + 256 KB, and no HSP code ran (no request id in the log); with the time limit set to 6 s an answer of 4 s passes and one of 8 s is cut, and a unit test shows the default is above 120 s. `smoke.sh`: the API port gives no answer from outside; memory limit, `-Xmx`, `MALLOC_ARENA_MAX` and the restart rule are read from the running containers; a killed `api` comes back; own names and ports; everything stopped at the end |
| T-4.3 | The real address of the caller; all limits per network address again behind the proxy | AC-B004.14 | `ProxyLimitsIT`: an invented `X-Forwarded-For` changes no count, through the proxy and straight to the port; the limits of F-025 AC-12.1, 12.2 and 12.6 and of wrong codes hold behind the proxy |
| T-4.4 | Short error lines of the database | AC-B004.17 | `DatabaseLogIT`: a PostgreSQL container with the settings of the definition, a second person with the same number, the log of the container holds no full number |
| T-4.5 | `OperatorWarnings`, V36 (table, class `OPERATOR`), the three causes, settings | AC-B073.1 to .6 | `OperatorWarningsIT`: 12 failed runs → one mail and one line with ids only; a second mail only after 24 hours; "ended" once; no address set → line only; login places untouched while 20 warnings go out. `MemoryWatchTest` (unit, fed with samples): above 90 %, rising, the first 6 hours, the end |
| T-4.6 | CI job `server`; the sentence "a real server, a real domain and a certificate: not run" in the dev notes and the README | AC-B004.19, AC-B004.20 | The job green twice, times written down |

### Batch 5: Nobody can be kept out (V37, ADR-006)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-5.1 | B-090: list of 5 marks in `KnownDevices`, `DeviceCookie`, the phone store and the schema | AC-B090.1 to .4 | `LoginEmailTesterIT.bug1_…` turned round; `KnownDevicesIT`: A then B on one device, both keep the reserve; the sixth pushes out the oldest; A is forgotten and B stays; the cookie is `HttpOnly`; one statement with 5 hashes for every request; `secureTokenStore.test.ts` |
| T-5.2 | B-095: kept places, V37 column | AC-B095.1 to .3 | `MailLoginPlacesIT`: 8 places used by others, the known device gets its mail; requests that are not known never get more than 8 of the 10 of an hour, in any order *(wording corrected 2026-12-28, section 14.2; it read "never gets the 9th")*; the total is 10 |
| T-5.3 | B-089: `operator_pass`, command `free-number`, the pass in `requestCode`, audit `NUMBER_FREED`, purge | AC-B089.1 to .4 | `KeptOutIT`: the scene of the finding over more than 24 hours of the test clock and many addresses: the known device logs in; without a device and after the command the person logs in from the named address while the requests of the stranger go on. `OperatorCommandIT`: masked output, record without the number, `NOT DONE` cases, nothing changed |
| T-5.4 | B-089: nothing is told | AC-B089.6 | `SameAnswerIT` and `AnswerTimeIT` extended: the answers and the count of statements for a registered and an unknown number are the same, with and without marks, with and without an open pass, before and at the limit |
| T-5.5 | B-089: README, fourth case; no button | AC-B089.5, AC-B089.7 | Read in the README; a test that the contract has no address for freeing a number and the People screens have no such action |

### Batch 6: Messages about an address (V38)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-6.1 | B-091: class `CHANGED`, shares, V38, `held_mail`, the worker and the dispatcher, the place of a change code inside the request | AC-B091.1 to .5 | `AccountMailLimitSecurityTesterIT.atTheDailyLimit…` turned round for all three ways; `HeldMailIT`: all places used → the message goes out after midnight with the real time of the change, once, and the row is gone; two societies: one uses up its share, the other gets codes and messages; no place for a code → 429 with the wait, nothing changed, the Inbox item of a done change is there |
| T-6.2 | B-092: life of the proof; dated note in F-025 (written by the architect, checked by the developer) | AC-B092.1 to .3 | `LoginEmailChangeIT`: code asked for at minute 14 is accepted at minute 28; a new address cannot be named at minute 16; after minute 30 nothing works *(the minutes count from the moment step one is done, section 14.4)*; the screen and the mail say 15 minutes |
| T-6.3 | B-097: Template variant `unnamed`, the helper, the texts | AC-B097.1 to .4 | `UnnamedMailIT`: each of the three mails to an address that is not confirmed, in English, Hindi and Marathi, holds no name; with a confirmed address the name is there; a name that looks like a web address is saved; two people on one mailbox: each code works only for its number and screen |
| T-6.4 | B-096: 7 days back and after | AC-B096.1 to .3 | `CommitteeLoginChangedIT`: role taken away an hour before the change; role given a day after it; item without address and number; the one who changed gets none; a resident without such a role: nobody is told |
| T-6.5 | B-094: refused actions count and are recorded | AC-B094.1 to .3 | `AdminLimitIT` extended: 50 refused tries reach the limit; record without number and address; a format mistake is not counted |
| T-6.6 | B-098: the count and its text | AC-B098.1 to .3 | `EmailSummaryIT` with an old address of a wrong format: in the count and in the list; corrected → one less; component test of the text for 1 and 2 |

### Batch 7: Files (V39, ADR-017)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-7.1 | B-065: `FileScanner`, two implementations, V39, guard, start check, audit row, texts, image in `ci-images.sh`, compose profile `scan`, memory measured | AC-B065.1 to .6 | `ClamAvScannerIT` (the real service in a test container): clean PDF stored with the result; the standard test file inside a PDF upload refused, nothing stored, record without file and name; service stopped → PDF 503, JPEG and PNG go on. `FileScanIT` (stand-in): a resident cannot attach a PDF anywhere; the try counts; a PDF row without a clean scan is refused by the database; old PDFs can still be downloaded |
| T-7.2 | B-084: own reason and text | AC-B084.1 to .3 | `PictureTimeLimitIT` (time limit forced): the new text in three languages; a broken picture keeps the old text; the try is counted as before; component tests web and phone |
| T-7.3 | B-069: order of the form | AC-B069.1 to .3 | `NoticeFilesIT.aChangeOfTheFilesIsAContentChange` changed; a new case in `ExpenseFilesIT`: first of three removed, one added → it is last |
| T-7.4 | *(added 2026-12-28, proposed; the Manager places it)* B-107: places for each person, the test for SEC-G1-5, two texts | Section 13.5, 13.6 | `PersonPlacesTest`, `FileTransferPlacesIT`, a new case in `ProxyLimitsIT` |

### Batch 8: Exports and push tokens (V40)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-8.1 | B-082: `SpreadsheetWriter`, README line | AC-B082.1 to .3 | Both `knownGap_sec1_` tests turned round (payments, expenses, dues, flat export): the file is read back and holds the typed characters as a text |
| T-8.2 | B-083: own code and text, counted | AC-B083.1 to .3 | `ExportGateSecurityIT.sec2_…` turned round; texts in three languages, the form without a period for the flat export |
| T-8.3 | B-085: `ExportGate.guard`, flat export through it | AC-B085.1 to .3 | `FlatExportGateIT`: the 31st file of the hour refused; a second one at the same moment refused; rights, content and audit row as before |
| T-8.4 | B-044: `DataCipher`, V40, the step for old rows, `rekey-data`, guard | AC-B044.1 to .4 | `PushTokenCipherIT`: the application role reads no token in the table; a row from before the change still gets its push; a strict start without the key is refused; `NoSecretAnywhereIT` finds no token; `DataCipherTest`: a cipher text moved to another row does not open; change of the key |
| T-8.5 | *(added 2026-12-28, proposed; the Manager places it)* B-102: no two secrets equal, no published value | Section 13.6 | `StartupSettingsGuardTest` |
| T-8.6 | *(added 2026-12-28, proposed; the Manager places it)* B-106: the step checks before it changes, and says the truth afterwards | Section 13.4 | `MigrationStepIT`, two new cases |

### Batch 9: Notices and complaints (V41)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-9.1 | B-067: limit under `NoticeLock`, text | AC-B067.1 to .4 | `NoticeLimitIT`: the 21st refused and still a draft, with the time; two at the same moment take the last place once; Urgent apart; the figure from the settings in three languages |
| T-9.2 | B-074: V41, kind `PLACE`, the hint in every removal dialog | AC-B074.1 to .4 | `ComplaintRemovalIT`: the place is gone from the record, lists, search, history, messages and answers; audit row names the kind only; old removals readable after the migration; component test of the hint |
| T-9.3 | B-075: every hash made from a removed text | AC-B075.1 to .3 | One test for each of the nine kinds: no value that stays in the database equals a hash of the removed text; the same request again makes no entry and brings nothing back |
| T-9.4 | B-076: limit of steps that send a message | AC-B076.1 to .4 | `ComplaintUpdateLimitIT`: the 11th refused; an internal note still works; all handlers together; the raiser and HSP itself not counted; every kind sends exactly when it is in the list |
| T-9.5 | B-077, B-072: texts, Template variant `one`, `pluralBy` | AC-B077.1 to .3, AC-B072.1 to .4 | `TemplateVariantTest` for 1 and 2 in three languages; text tests on the server and in both apps that the two limit texts hold no digit; the refused-file text names JPEG and PNG only |
| T-9.6 | *(added 2026-12-28, proposed; the Manager places it)* B-105: the limit text names the real time | Section 13.3 | `describeError.test.ts`, the text test of the server bundles |

### Batch 10: Billing and expenses (no migration)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-10.1 | B-048: fail closed | AC-B048.1, .2 | `LinkReadsSecurityTesterIT.sec10_…` turned round; the bill tests of a normal Tenant and Owner green |
| T-10.2 | B-055, B-057: `ReasonText`, `reasonSchema`, `reason-rules.json`, every reason field | AC-B055.1 to .3, AC-B057.1, .2 | `ReasonRulesTest` (server) and its twin in shared read the same file; `ExpenseTesterIT.aReasonPadded…` turned round; one IT case for each place of a reason |
| T-10.3 | B-050: code points | AC-B050.1 to .3 | `OneTimeTesterIT.aTitleWithEmoji…` turned round; the shared test |
| T-10.4 | B-049, B-059: texts, the code comment | AC-B049.1, .2, AC-B059.1 to .4 | `OneTimeTesterIT.categoryOnThePdf…` turned round; text tests in three languages |
| T-10.5 | B-052: `earlierDuesAmount` in the API, web, phone, PDF | AC-B052.1 to .6 | `OneTimeSecurityTesterIT.theLateFeeBreakdown…` turned round; `LateFeeDetailsIT`: Tenant, Owner with "owner since", committee; monthly and one-time; the rows add up; no row of ₹0.00; the PDF shows the same; component tests |
| T-10.6 | B-060: the new type | AC-B060.1 to .5 | `ExpenseApprovalSwitchIT`: who gets it and who does not, on and off; the text holds no amount and no vendor; waiting expenses as before; audit rows stay |

### Batch 11: Screens (V42)
| Task | Description | Satisfies | Tests that prove it |
|---|---|---|---|
| T-11.1 | B-043: V42, `SortableFields`, the "Status" cell | AC-B043.1 to .3 | `NaturalOrderIT` over every list that sorts by flat label, across two pages; component tests of the cell |
| T-11.2 | B-022 | AC-B022.1, .2 | Browser test of the import preview |
| T-11.3 | B-087 | AC-B087.1 to .3 | Phone component test of the heading in three languages; browser test at 390 px in Hindi and Marathi; `PaymentSearchIT`: 400 with the field for both inputs |
| T-11.4 | B-024: pictures by a browser script into `docs/phases/P1-core/pictures/<hi\|mr>/<width>/` | AC-B024.1, .2 | The files exist (invented data only); the item stays open |
| T-11.5 | B-007 O-4: the test | AC-B007.1, .2 | Phone unit test: a 429 on the renewal, the stored token changes meanwhile, the one retry uses the new one and the session lives |
| T-11.6 | *(added 2026-12-28, proposed; the Manager places it)* B-104: `GET /api/v1/status` for "System status" | Section 13.2 | `StatusIT`, `useHealth.test.tsx`, `smoke.sh`, the browser test of the page |

## 10. Test strategy hints
- **Unit:** `StrictNumbersTest`, `MemoryWatchTest`, `DataCipherTest`, `TemplateVariantTest`, `ReasonRulesTest`, the share formula of `MailBudget`, the mark list of `KnownDevices`.
- **Integration (one for each endpoint that changed, and one for each limit):** the classes named in section 9. Every limit is tested at the border (the last accepted, the first refused), with two requests at the same moment, and after a restart of the context.
- **Two servers:** the pattern F-025 used for AC-12.10. Places that are per server by design (exports, pictures, the queue of messages) are named as such in the test report.
- **Behind the proxy:** `ProxyIT`, `ProxyLimitsIT` in CI; `smoke.sh` in the job `server` and by the tester at G-1.
- **Gate G-1, tester:** counts of the tests against the last run; `smoke.sh` on his machine (about 2.5 GB of memory; not together with a backend test part); the timing tests of batch 2; the update from V33 with data through the migration step.
- **Gate G-1, security tester:** tries to get around each limit of batch 3 (two sessions, two people, the society-wide count, chunked bodies); an invented caller address; B-028 and B-093 again; the workflow holds no secret; the owner password is nowhere in the running process.
- **Gate G-2, security tester:** the three items of batch 5 together; whether the answer of `/auth/otp` or its time tells anything, with marks, with a pass, at the limit; the change of an address on all three ways, with the day's places used up.
- **Final run:** as plan section 7. The load test runs again (batches 2 to 4 and 7 changed memory, pool and upload code). B-065 against the real service. B-048 and B-052 with an Owner with and without a date and a Tenant.
- **Never counted as run:** a real server, a real domain and certificate, a real mailbox, the device checks DC-1 to DC-17.

## 11. Risks, limits and decisions

### 11.1 ADRs
| ADR | Change |
|---|---|
| **ADR-019 (new)** | The server definition: Caddy as the proxy, the migration as its own step, request limits counted in the database |
| ADR-006, amended 2026-12-28 | The device keeps 5 marks; "known" also by an address the operator opened; kept mail places; the life of the proof (B-092) |
| ADR-016, amended 2026-12-28 | Mail classes `CHANGED` and `OPERATOR`, shares for account mails, held mail, the bounded dispatcher, Template variants |
| ADR-017, amended 2026-12-28 | The scan service is built: what it is, its memory, its place at the start, what is not built |
| ADR-018, amended 2026-12-28 | One place for one society, `guard`, the time-limit answer |
| ADR-015 | Not changed (A-18) |

### 11.2 Risks
| # | Risk | What is done about it |
|---|---|---|
| R-1 | The person must read out a network address to the operator (D-25). It fails on mobile data, where the address changes, and it is awkward for many people | README says Wi-Fi; the pass can be made again. The other ways I looked at either tell a stranger that a number was freed, or need a new field on the login screen. The product owner should look at D-25 first, with D-5 and D-17 |
| R-2 | Somebody on the **same** network address as the freed person (same Wi-Fi) sees that requests work again for 30 minutes | Accepted and named; the pass ends with the first login |
| R-3 | The request limits could refuse real work or the older browser tests | T-3.9; no figure may be raised in a test profile. If a test needs more, the developer stops and comes back |
| R-4 | 64 KB for JSON breaks an address that carries many rows and is not on the list | T-3.5 finds them with 5,000 rows and 2,000 flats; the proxy and the application read the same list |
| R-5 | The deferred trigger of B-028 breaks a test fixture that makes a person alone | T-2.7 reads every insert; fixtures are corrected, product code is not bent to them |
| R-6 | CI time: new tests, a proxy container and the scan service | Rule of 8.3 (13 minutes), the job `server`, a third part if needed. New job names go to the product owner for B-088 |
| R-7 | Memory of the scan service is larger than 2 GB in practice | Measured in T-7.1; the figure is corrected before G-2 ends; the service is its own container, so it cannot take memory from the API |
| R-8 | A mirror does not hold the image of the scan service or of the proxy by digest | Second source in `ci-images.sh`; if none without an account exists, the developer stops and reports before he changes the way of batch 1 |
| R-9 | An old migration needs superuser rights when run by the new owner | `MigrationStepIT` shows it in batch 4. If one does, the developer does not edit it: he stops and reports, and the remedy (a prepared database step for the operator) is decided then |
| R-10 | The held message keeps an old address for up to 3 days (D-27) | Deleted with the send; RLS; never in a log. It is the same kind of data as the stored address of a person |
| R-11 | The pull request of the round becomes very large | One commit an item, two gates (plan section 7) |
| R-12 | `smoke.sh` runs with the profile `dev`, because a strict profile refuses the mail catcher | The strict start is covered by the tests of `StartupSettingsGuard`; a real server stays "not run" |

### 11.3 For the Manager (proposals, not decided by me)
- A new Low backlog item: the name of a society in mails to a mailbox that nobody confirmed (D-33).
- A new Low backlog item: scan stored PDFs again when the signatures change (ADR-017, D-31).
- A new Low backlog item for Phase 2: drop the plain column `device_registration.push_token` once every server has run the step of B-044.
- B-088: the job names of section 8.4.

### 11.4 What I checked and what I did not
- **Read in the merged code:** `ActionLimiter`, `ActionTries`, `ExportGate`, `NotificationDispatcher`, `MailBudget`, `MailClass`, `KnownDevices`, `LoginCodeService` (request and limits), `AddressChangeMessages`, `AccountNotificationTypes`, the start of `OpeningBalanceService`, `HmacHasher.addressKey`, `application.yml`, `application-prod.yml`, `compose.yaml`, `ci-images.sh`, the migrations V25, V28, V29, V32, V33 (constraints), the recipe of F-010 design 2.3, ADR-006, ADR-015, the scan part of ADR-017.
- **Checked on official pages on 2026-12-28:** the newest releases and the licences of Caddy (2.11.9, Apache-2.0) and ClamAV (1.5.5 and 1.4.7, GPL-2.0), and the image tags on Docker Hub. The memory advice of ClamAV (3 GiB at least, 4 GiB advised) comes from a search result of its Docker page.
- **Not checked, the developer does:** the digests of the new images and whether the mirrors hold them; the exact tags of the Java and Node images; that the ClamAV image takes a `clamd.conf` with `ConcurrentDatabaseReload no` the way I describe, and until when the 1.4 line is supported; the size of that image and its start time in CI; that Flyway's check of the history works with the application role and with the placeholder `approle`; whether Spring Boot 4 uses the Jackson API the strict number module needs; how `DeliveryWorker` can read an address for a held Delivery; where roles of the past are stored; the largest `@Size` in the code; every list that sorts by flat label; whether the stored-file order and the place of a complaint need more columns than section 4 names.
- **Not run:** any test, any container, any build. The free memory of the laptop was read once (4.6 GB of 15.7 GB).

## 12. AC → design mapping (166 of 166)
| Item | Criteria | Task(s) | Endpoint, screen or place |
|---|---|---|---|
| B-062 | AC-B062.1, .2, .3, .4 | T-2.1 | Save of opening balances |
| B-046 | AC-B046.1 | T-2.2 | Every send through the dispatcher |
| | AC-B046.2 | T-2.3 | `POST`, `GET /me/test-notification` |
| | AC-B046.3 | T-2.4 | Every JSON body |
| | AC-B046.4, .5 | T-2.5 | Pool, time limit, login code queues |
| B-093 | AC-B093.1, .2, .3 | T-2.6 | Server log |
| B-028 | AC-B028.1, .2, .3 | T-2.7 | V34; invite |
| B-004 part 1 | AC-B004.1 | T-3.2 | Flat import, three addresses |
| | AC-B004.2, .3 | T-3.3 | Bill-run preview; reminder preview and send |
| | AC-B004.4 | T-3.4 | Dashboard, reports |
| | AC-B004.5, .6 | T-3.5 | Every JSON body |
| | AC-B004.7 | T-3.6 | Renewal of a session |
| | AC-B004.8 | T-3.7 | Every export |
| | AC-B004.9 | T-3.8 | Picture uploads (measurement) |
| | AC-B004.10 | T-3.1 | Every limit |
| | AC-B004.11 | T-3.1, T-3.9 | Every limit; older tests |
| B-004 part 2 | AC-B004.12, .13, .15, .16, .18 | T-4.2 | `infra/server/` |
| | AC-B004.14 | T-4.3 | `/auth/otp`, `/auth/login` behind the proxy |
| | AC-B004.17 | T-4.4 | Database log |
| | AC-B004.19 | T-4.2, T-4.6 | `smoke.sh`, README |
| | AC-B004.20 | T-4.6 | Reports |
| B-030 | AC-B030.1, .2, .3, .4 | T-4.1 | Command `migrate`; start |
| B-073 | AC-B073.1, .2, .3, .4, .5, .6 | T-4.5 | `OperatorWarnings` |
| B-089 | AC-B089.1 | T-5.1, T-5.3 | `/auth/otp`, `/auth/login` |
| | AC-B089.2, .3, .4 | T-5.3 | Command `free-number` |
| | AC-B089.5, .7 | T-5.5 | README; People screens |
| | AC-B089.6 | T-5.4 | `/auth/otp` |
| B-090 | AC-B090.1, .2, .3, .4 | T-5.1 | Cookie `hsp_device`; phone store |
| B-095 | AC-B095.1, .2, .3 | T-5.2 | Mail places of a mailbox |
| B-091 | AC-B091.1, .2, .3, .4, .5 | T-6.1 | Change of an address, three ways |
| B-092 | AC-B092.1, .2, .3 | T-6.2 | Own change of an address; F-025 AC-8.7 |
| B-097 | AC-B097.1, .2, .3, .4 | T-6.3 | Three mails |
| B-096 | AC-B096.1, .2, .3 | T-6.4 | Inbox item of the other Society Admins |
| B-094 | AC-B094.1, .2, .3 | T-6.5 | Invite, change of number and address by a Society Admin |
| B-098 | AC-B098.1, .2, .3 | T-6.6 | People list |
| B-065 | AC-B065.1, .2, .3, .4, .5, .6 | T-7.1 | Every upload of a PDF |
| B-084 | AC-B084.1, .2, .3 | T-7.2 | Every upload of a picture |
| B-069 | AC-B069.1, .2, .3 | T-7.3 | Notice and expense forms |
| B-082 | AC-B082.1, .2, .3 | T-8.1 | Four Excel files; README |
| B-083 | AC-B083.1, .2, .3 | T-8.2 | Every export |
| B-085 | AC-B085.1, .2, .3 | T-8.3 | Flat export |
| B-044 | AC-B044.1, .2, .3, .4 | T-8.4 | `device_registration` |
| B-067 | AC-B067.1, .2, .3, .4 | T-9.1 | Publishing a notice |
| B-074 | AC-B074.1, .2, .3, .4 | T-9.2 | Removal dialog; complaint |
| B-075 | AC-B075.1, .2, .3 | T-9.3 | Removal of a text |
| B-076 | AC-B076.1, .2, .3, .4 | T-9.4 | Steps of a handler |
| B-077 | AC-B077.1, .2, .3 | T-9.5 | Two limit texts |
| B-072 | AC-B072.1, .2, .3, .4 | T-9.5 | Weekly summary; refused file |
| B-048 | AC-B048.1, .2 | T-10.1 | Reads of bills |
| B-055 | AC-B055.1, .2, .3 | T-10.2 | Every reason |
| B-057 | AC-B057.1, .2 | T-10.2 | Cancel and reject an expense |
| B-050 | AC-B050.1, .2, .3 | T-10.3 | One-time charge |
| B-049 | AC-B049.1, .2 | T-10.4 | Bill PDF |
| B-059 | AC-B059.1, .2, .3, .4 | T-10.4 | Expense form; code comment |
| B-052 | AC-B052.1, .2, .3, .4, .5, .6 | T-10.5 | Bill details: API, web, phone, PDF |
| B-060 | AC-B060.1, .2, .3, .4, .5 | T-10.6 | Setting of the approval; Inbox |
| B-043 | AC-B043.1, .2, .3 | T-11.1 | Every list with flat labels |
| B-022 | AC-B022.1, .2 | T-11.2 | Import preview |
| B-087 | AC-B087.1, .2, .3 | T-11.3 | Phone dues list; web bills list; payment search |
| B-024 | AC-B024.1, .2 | T-11.4 | Pictures |
| B-007 | AC-B007.1, .2 | T-11.5 | Phone renewal |

Count: batch 2: 15 · batch 3: 11 · batch 4: 19 · batch 5: 14 · batch 6: 21 · batch 7: 12 · batch 8: 13 · batch 9: 22 · batch 10: 27 · batch 11: 12 · **together 166**. Every criterion has a task and a place.
**Added 2026-12-28:** five tasks for B-102, B-104 to B-107 (T-7.4, T-8.5, T-8.6, T-9.6, T-11.6). They have no criteria of the business analyst; their conditions and places are in section 13.9.

## 13. After gate G-1 (2026-12-28): decisions, and what batches 5 to 11 must know
**Author:** architect · **Read for it:** `05-security-report.md` (both parts), `04-test-report.md`, `03-dev-notes.md` (batches 3 and 4, rework 1), `infra/server/Caddyfile` and `compose.yaml`, `DatabaseStart`, `DatabaseSocietyBinder`, `DatabaseRoleCheck`, `MigrateCommand`, `RenewedAgainAudit`, `SessionService` (the renewal), `GuardRails`, `RequestLimitConfig`, `RequestLimits`, `LimitedRequest`, `UploadTurns`, `RequestBodyLimitFilter`, `SecurityConfig`, `PublicApi`, `useHealth.ts`, `StarterStatus.tsx`, `errors.ts` (`describeError`), the limit texts in three languages, V12, V13, V34 to V36, `MailClass`, `ci.yml`. **I wrote no product code and ran no test or container.** This section is a design. Nothing in it is built.
**Batches 5 to 11 are built on another computer.** Nothing below needs a path, a tool, a container or a file that exists only on the computer of batches 1 to 4. Figures measured there (memory, times of the load test) are named as such.

### 13.1 Ratified
| What | Decision | Reason, in short |
|---|---|---|
| ADR-019, amendment of batch 4 (six points) | **Ratified**, with one addition: the binding key must not be equal to another secret (B-102) | The owner's password is out of the running application; the application role still cannot read the key (ADR-019, "Ratified", points 1 and 2) |
| ADR-019, amendment of rework 1 (the body waits at the proxy, cut after 15 s, login before a file, a body above 8 KB or a download, 40 + 40 places) | **Ratified** as built. Four rules for later changes are written into the ADR | It closes SEC-G1-1, tested twice. A time limit alone, more threads or files held at the proxy do not (table in the ADR) |
| ADR-012, amendment of batch 4 (`HSP_DB_BINDING_KEY`, `operator_warning`, the history readable) | **Ratified** | D-11 of ADR-012 named this way already |
| `RenewedAgainAudit` on the list of `GuardRails` | **Ratified**, with a rule for later classes (ADR-012) | The society comes from the session row whose seal was checked, never from the request; it writes one audit row for the member of that session |
| Batch 3, deviation 1: the limit is an advisor right behind the permission check, not a `HandlerInterceptor` | **Ratified.** Sections 2 and 5.2 are corrected | An interceptor runs before `@PreAuthorize`: a person without the permission would use places and read 429 instead of 403. The advisor also runs after the check of the request body, so a request that is refused with 400 uses no place |
| Batch 3, deviations 2 to 7 and batch 4, deviations 2 to 8 | **Accepted** as written in `03-dev-notes.md` | None changes a decision; each is narrower or equal to the design |

### 13.2 BUG-1 (B-104): "System status" gets an address of its own, with a login. `/actuator` stays closed
**Decision.** New `GET /api/v1/status`. Whoever is logged in may ask, with any role (the same rule as `GET /api/v1/me`). Answer `200` with `{ "status": "UP" }` and `Cache-Control: no-store`. Without a login: `401`, as everywhere. The proxy does not change: `/actuator` and everything below it stay unforwarded (ADR-019, point 2).
- **Why with a login.** The page is behind the login in the web app (`(app)/status`) and on the phone (`(app)/status`). So no new public address is needed (CLAUDE.md rule 8).
- **Why no cache and no look at the database.** The check of the login already reads the session from the database. An answer therefore means: the proxy, the API and the database work. The address does no work of its own, so there is nothing to cache. It gives no version, no part and no detail.
- **Why not the forward of exactly `/actuator/health`.** It would be the first address without a login that asks the database for every call, it would need the cache, and it would be the first exception in a rule that is easy to widen by mistake (SEC-G1-5 shows how path lists at the proxy differ from what the API understands).
- **Build.** A small controller in `com.hsp.common` (the developer picks the package beside the other general addresses). `useHealth` (shared) asks the new address; its name and the two `StarterStatus` components stay. Locally `/actuator/health` stays public for the waiting loop of CI and the health check inside the container network. If no client uses the `/actuator` addresses of the contract any more, the developer may take them out of the contract (`springdoc.show-actuator`) with the API sync.
- **Conditions.** (1) Behind the proxy a logged-in resident reads "Connected". (2) Without a login `401`; the answer has exactly the one field. (3) `/actuator/health` through the proxy is still `404`. (4) Web and phone show "Not reachable" when the address gives an error.
- **Tests.** `StatusIT` (every role, no login, the body, the header); `useHealth.test.tsx`; `smoke.sh`: after its login the address gives 200 through the proxy, and the existing line for `/actuator/health` stays; the browser test of the page stays green.
- **Proposed place:** batch 11 (screens), task **T-11.6**, no migration. It is due before the first server that other people use. **D-34.**

### 13.3 BUG-2 (B-105): the limit text names the real time
`describeError` already gives every limit text the value `{{wait}}`, made from `retryAfterSeconds` by the one formatter (`formatWait`: seconds, minutes, hours). So the repair is the text. One text for every limit of B-004, for a person and for a society.

| Where | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| Screens, `errors.RATE_LIMITED_REQUESTS` (web and phone) | Too many requests. Please try again in {{wait}}. | बहुत ज़्यादा अनुरोध। कृपया {{wait}} बाद फिर कोशिश करें। | खूप जास्त विनंत्या. कृपया {{wait}} नंतर पुन्हा प्रयत्न करा. |
| Server, `error.RATE_LIMITED.requests` (the `detail` of the answer, for a client without a text of its own) | Too many requests. Please wait and try again later. | बहुत ज़्यादा अनुरोध। कृपया कुछ देर बाद फिर कोशिश करें। | खूप जास्त विनंत्या. कृपया थोड्या वेळाने पुन्हा प्रयत्न करा. |

- The wording follows the texts that exist for other limits (`RATE_LIMITED_ADMIN_ACTIONS`, `uploadLimit`; on the server `error.RATE_LIMITED.uploads`). The server text names no time, like its neighbours: the time is in `retryAfterSeconds` and `Retry-After`.
- It replaces the text of AC-B004.11 in `01-requirements.md` (dated note written there). Hindi and Marathi are drafts (D-14).
- **Conditions.** (1) A person refused by `flat-import-preview` with 9 minutes left reads "in 9 minutes", with 50 minutes left for the society "in 50 minutes", with 40 seconds left for `reads` "in 40 seconds". (2) No text of a limit says "a minute" unless its wait is always one minute (`NOTIFICATIONS_BUSY` and `REMINDERS_BUSY` are; they stay).
- **Tests.** `describeError.test.ts`: the three waits in three languages; the text test of the server for the three bundles.
- **Proposed place:** batch 9, with the texts of T-9.5, task **T-9.6**. **D-35.**

### 13.4 BUG-3 (B-106): the step checks before it changes, and says the truth afterwards
Cause, read in the code: `DatabaseStart.migrate` checks the right to make temporary tables only after `flyway.migrate()`, because V13 is the migration that takes this right away; on an empty database the check cannot come first. A backup restored into a new database has V13 in its history, but the right is back (it belongs to the database, not to the backup).
1. **Before.** When the history already holds V13, the full check of the application role (with the temporary tables) runs **before** `flyway.migrate()`. A refusal then changes nothing: `NOT DONE. Nothing was changed. <reason>`, exit code 2. The reason already names the command that takes the right away.
2. **After.** For an empty database or one older than V13 the check stays after the migration. If it refuses then, the line is `The migrations are applied: the database is at V<n>. NOT READY, the server will not start: <reason>`, exit code 2. The code stays 2 on purpose: a script must not go on to start the application, and the application would refuse for the same reason.
3. The step does **not** take the right away by itself. It changes rights only through migrations, so that the history says what was done.
- README "A new version" names both lines.
- **Tests** (`MigrationStepIT`): a database at V36 whose application role may make temporary tables, with a newer migration waiting: refused, and columns, rights, functions, history and rows are the same as before (the comparison that AC-B030.2 uses); the same fault that only shows after the migration (the right comes through a second role): the line names the new version.
- **Proposed place:** batch 8, task **T-8.6** (the batch that touches the operator commands anyway). No default needed: it is a text for the operator.

### 13.5 B-107 (Medium): places for each person, in the application
**The simplest sound repair:** each person may have a few file requests running at the same time on one server. The next one is refused at once, before its body is read. Then one person holds 3 of the 40 upload places and 8 of the 40 download places, not all of them. No plugin for Caddy, no image of our own, no change of `infra/server`, no migration.
- **Reuse.** `UploadTurns` already counts per person in memory on one server ("one file of a person at a time"), but inside the service, after the whole body has arrived. The slow body is the weakness, so the count must sit one step earlier. Its counting part becomes a small shared class `PersonPlaces` (`com.hsp.common.limit`: take a place of a kind for a member, give it back); `UploadTurns` keeps its tested behaviour (it waits 5 s) and uses it only if that needs no change of its tests.
- **New `FileTransferPlacesFilter`** (`com.hsp.common.web`), in the security chain right after the login is known. It looks at exactly the requests that the proxy sends through its places: a `multipart/form-data` request and a request with a body to an address of `hsp.web.json-large-paths` count as **upload**; `GET` and `HEAD` of an address that ends in `/files/{id}` or `/photos/{id}` count as **download** (rule 4 of the ratified ADR-019). No place free for this person: at once `429 RATE_LIMITED` with `limit: file-transfers` and `retryAfterSeconds: 5`, and not one byte of the body is read. The place is given back when the request ends, also when the connection breaks. A request without a login passes and gets its 401 as today.
- **Settings** `hsp.limits.file-transfers.uploads-at-a-time` (3) and `.downloads-at-a-time` (8), each from 1 to 20 (`StartupSettingsGuard`). Per server and in memory, like the other places that protect one server (ADR-019, point 5). **D-36.**
- **Who did it.** When a person is refused, one WARN line with the ids of the member and the society, at most once in 10 minutes for one person; no name, no number. Today nothing records who holds the places.
- **Texts** (Hindi and Marathi are drafts, D-14):

| Key | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| `errors.RATE_LIMITED_file-transfers` | Too many files at the same time. Please wait until one is finished and try again. | एक साथ बहुत सी फ़ाइलें। कृपया एक के पूरा होने तक रुकें और फिर कोशिश करें। | एकाच वेळी खूप फाइल. कृपया एक पूर्ण होईपर्यंत थांबा आणि पुन्हा प्रयत्न करा. |
| `errors.SERVICE_UNAVAILABLE` (the 503 of the proxy when no place is free within 10 s; it has no text today and shows the English title) | The server is busy. Please try again in a minute. | सर्वर व्यस्त है। कृपया एक मिनट बाद फिर कोशिश करें। | सर्व्हर व्यस्त आहे. कृपया एका मिनिटानंतर पुन्हा प्रयत्न करा. |

- **Conditions.** (1) While three uploads of one person are still arriving, his fourth is answered 429 within a second and its body is not read; another person's upload is stored meanwhile. (2) The same for downloads with 8 and 9. (3) Behind the real `Caddyfile`, one logged-in person who starts 40 slow uploads holds at most 3 places, and a second person gets his 201. (4) A place comes back after the end of a request and after a broken connection. (5) No screen of the web app or the phone asks for more files at once than the figure allows.
- **Tests.** `PersonPlacesTest` (unit); `FileTransferPlacesIT` (conditions 1, 2, 4; a slow JSON to a large address counts as an upload; no login gives 401); a new case in `ProxyLimitsIT` (condition 3); a test that reads the largest number of files of one screen against the setting (condition 5).
- **Traps.** A filter in front of this one that reads a request parameter of a form makes the server read the whole body first; condition 1 finds it. If a screen asks for more than 8 files at once, the developer does not raise the figure silently: he comes back.
- **Size.** One filter, one small class, two settings, two texts in three languages, four test classes. About half of a developer run. No migration, no change of the server definition. The contract gets the 429 on the file addresses if it lists the answers of each address.
- **When: in this fix round, with batch 7 (files), task T-7.4. Not Phase 2.** The reason: it needs only a login, a resident of the first real society has one, and today no log says who it is, so the committee and the operator could not even find the person. The cost is small and batch 7 changes and tests the uploads anyway. It does not block gate G-1 (Medium, ADR-008); the Manager places it.
- **What stays possible after it.** Several people together can still fill the places (14 for uploads, 5 for downloads); each is a member whose id is in the log. A count for each society is not built: the first server has one society. This rest is Low.

### 13.6 One line each
| Item | Decision |
|---|---|
| **AC-B004.9** (partly met) | **Acceptable; no further remedy.** 7 of 191 uploads of other people were refused, all in the first 20 seconds of an attack, each with "try again", and the next try was stored; nothing was lost, the server did not restart. The slow pictures are stopped by the limit of 5 an hour; the allowed large photos by one file of a person at a time and 60 uploads an hour. The only stronger remedy is a third place for pictures: about 145 MB more memory for every server, and the first seconds would stay. The criterion stays "partly met, the rest accepted"; the Manager closes it. The final run measures again, because batch 7 and B-107 change the uploads. **D-37** |
| **SEC-G1-5** (Low) | The proxy keeps its lists. One test with B-107 (T-7.4) sends the three other spellings of a download address to the API and expects no file: if a later setting of the framework accepts them, the test is red. Nothing else |
| **V34**, the check at the insert only | Nothing needed. The application role has no `DELETE` on `society_member` (V12), a membership is soft-deleted, and the person of a membership cannot be changed (`updatable = false`). Written into ADR-012 |
| **B-101** (SEC-G1-2), **B-103** (SEC-G1-4) | No design question. Phase 2, as the security tester proposes; B-101 with the review of D-30 |
| **B-102** (SEC-G1-3) | With batch 8, task **T-8.5**: batch 8 adds one more secret (`HSP_DATA_KEY`) to the same check. Rule: every secret of the server (token secret, hash key, binding key, data key) differs from each other one, and none is a value that the repository publishes (`.env.example`, `.env.smoke`, the local settings, the README) |

### 13.7 What batches 2 to 4 and the rework really built: corrections for batches 5 to 11
| # | The design said | What is there | What a later batch does with it |
|---|---|---|---|
| 1 | `@RequestLimit` is read by a `HandlerInterceptor` (sections 2, 5.2) | An advisor right behind the permission check (`RequestLimitConfig`); the kinds are the enum `LimitedRequest`, the figures `hsp.limits.<name>` | A new limit of this kind: a value in `LimitedRequest`, its figures, and its action with the names `_NOTED` and `_SOC_NOTED` in `ck_action_attempt_action`. That needs a migration that repeats the whole list of V35 (names of at most 24 characters). Batches 5 to 11 as designed need none: B-094 uses the existing `PEOPLE_ADMIN`, B-067 and B-076 count their own rows under their locks, B-107 counts in memory |
| 2 | `JsonBodyLimitFilter` (sections 2, 5.2) | `RequestBodyLimitFilter` existed and has the general limit now; the code is `REQUEST_TOO_LARGE` | T-10.4 (B-059): the server part for these requests is done; the developer checks what is left of B-059 |
| 3 | Limits of batch 3 (table of 5.2) | One more: `heavy-picture`, 5 an hour for one person (the remedy of AC-B004.9); an `-society` limit records its refusal as `…_SOC_NOTED` | T-7.2 (B-084): after 5 pictures that ended at the time limit the person reads the limit text of 13.3, not `TOOK_TOO_LONG` |
| 4 | Migrations V34 to V36 | Built with these numbers. **The next free one is V37**; V37 to V42 stand as in section 4 | Every new migration is run by an owner **without** superuser rights (`MigrationStepIT`). The lists that name the newest version or every table are updated with it: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`. The tests have their own migrations from V9001 on. A server refuses to start until the step ran, so the job `server` must be green for every batch with a migration |
| 5 | `MailClass.CHANGED` and `ck_mail_daily_count_class` (5.5, V38) | `MailClass` lives in `com.hsp.notification.api` and has `LOGIN`, `ACCOUNT`, `OTHER`, `OPERATOR`. V36 wrote the check with these four. `sharedBetweenSocieties()` is true for `LOGIN` and `OTHER` only | V38 writes the check with **five** names (the four and `CHANGED`). `sharedBetweenSocieties()` becomes true for `ACCOUNT` and `CHANGED` with their floors (5.5); `OPERATOR` never has a share. `SmtpOperatorMail` and its 20 places are not touched by the held mail |
| 6 | CI jobs (8.4): `backend-integration-1`, `-2`, `e2e`, `server` | **Eight jobs:** `backend`, `backend-integration-1`, `-2`, `-3`, `frontend`, `e2e-1`, `e2e-2`, `server`. The parts are the files `backend/src/test/it-part-1.txt` (billing, complaints) and `it-part-3.txt` (expenses, notices, notifications, reports); part 2 takes every other class, also `com.hsp.server` (the proxy tests) | Batches 5 to 8 add to part 2 (9:11 in run 52239053802). **Batches 9 and 10 add to part 1, which took 12:55 in that run:** expect to move a package or to add a fourth part there; the rule of 13 minutes stands. New job names go to the product owner for B-088 |
| 7 | The proxy only checks sizes and times (5.3) | ADR-019 as ratified: the body of an ordinary request waits at the proxy; a file, a body above 8 KB and a download need the login first (one `GET /api/v1/me`); 40 places for uploads and 40 for downloads; a body without its length is 411 | **Batch 5:** the bodies of `/auth/otp`, `/auth/login` and `/auth/refresh` stay far below 8 KB with a `deviceMark` of 219 characters; the cookie `hsp_device` fits into the 8 KB of headers that the API takes. The address for `free-number` is an IPv4 address (the definition is IPv4 only). On a server the command runs as README "Server" says for `setup` (`docker compose run --rm --no-deps api free-number …`). **Batch 7:** next row |
| 8 | Batch 7, the scan (5.6, 8.3, 8.4) | Nothing of batch 7 is built. The way of an upload on a server is now: size and length at the proxy, login first, one of the 40 places, the body at 8 KB a second or more (5 MB may take 11 minutes), then the API | (a) The scan (2 s to connect, 30 s for the answer) runs after the API has the whole file, inside the 150 s of the proxy. These two figures are not raised without ADR-019. (b) The upload holds its place and its thread during the scan; the scan runs inside the turn of the person (`UploadTurns.oneAtATime`), so one person has one scan at a time. (c) `503 FILE_SCAN_UNAVAILABLE` comes from the API with its code; the 503 of the proxy has the code `SERVICE_UNAVAILABLE`: the upload component tells them apart by the code, not by the status. (d) The check in `smoke.sh` logs in first (it has a login already) and sends the test file as a form with its length; without a login the proxy answers 401 and the scan is never asked. (e) The service of the profile `scan` gets no published port and sits on the internal network; its address goes into `.env.example` and `.env.smoke`. (f) No file in the repository is the standard test file: a test builds the string at run time from two halves, so that no scanner on a developer's computer or at the host of the repository removes or reports a file |
| 9 | Batch 8, the data key (5.7) | The server takes its secrets from `infra/server/.env` (`HSP_DB_BINDING_KEY`, `HSP_JWT_SECRET`, `HSP_AUTH_HASH_KEY`); `migrate` is a small application of its own without the settings of the application | `HSP_DATA_KEY`, `HSP_DATA_KEY_ID` and `HSP_DATA_KEY_OLD` go into `.env.example`, `.env.smoke` (invented values), the service `api` of `compose.yaml`, README "Server" and the test settings (`ProductionLikeConfig`). The step `migrate` must not need them: old rows are encrypted by the application, not by the step. `rekey-data` runs like the other operator commands. The check of the key is built together with B-102 (13.6) |
| 10 | B-083, the end of the time limit of an export (5.7) | The time limit of a statement is set on the connection: 60 s, and 120 s inside an export (`SET LOCAL`) | T-8.2 catches both ends: the time-out of the transaction and a statement that the database cancelled |
| 11 | "This laptop has 15.7 GB …" (8.3) and the figures of `tools/load-test` | True for the computer of batches 1 to 4 only | On another computer: the scan service is still not started by any local command by default (`stub` is the local mode, `ClamAvScannerIT` runs locally only with `HSP_TEST_SCAN=1`, in CI always). The load test of the final run is compared with a run of the state before on the **same** computer, not with the figures in `03-dev-notes.md` |
| 12 | The ▶ START NEXT AGENT block at the end of this file (batch 2) | Out of date | Replaced by a pointer to `HANDOFF.md` |

**Added 2026-12-28 before gate G-2: what batches 5 and 6 built** (read in the code; decisions in section 14). Nothing here changes a task, a criterion or a migration number of batches 7 to 11.

| # | The design said | What is there | What a later batch does with it |
|---|---|---|---|
| 13 | V37 and V38 (section 4) | Built with these numbers. **The next free migration is V39;** V39 to V42 stand as in section 4. The rework before gate G-2 (section 14.5) needs none | As row 4. The lists that follow each migration are now seven: `HealthAndFlywayIT`, `RlsInventoryIT`, `PlatformTablesRlsIT`, `GuardRails`, `SqlNameRules`, `NoSecretAnywhereIT`, and `MigrationStepIT` runs it as an owner without superuser rights. A narrow function that gets another answer is dropped and created again in one migration, with its rights, and its callers are written beside it and in ADR-012 (as V38 did for `login_by_mobile`) |
| 14 | New mail texts: English in the normal bundles, Hindi and Marathi in `notifications-p1` (8.1) | `notifications-p1` is a bundle of its own with all three languages. While a bundle is on the list of unapproved bundles, every mail that uses one of its texts is English as a whole | **Batches 9 and 10:** a new or changed text that can go out as a **mail** (T-9.5: the `.one` variants of B-072, if that type has a mail) goes into `notifications-p1` in three languages, never the same key in two bundles. Texts for the Inbox and for push only (B-060) stay in the normal bundles, as designed. `TemplateCatalogue` refuses to start when the English text is missing |
| 15 | `free-number --mobile --address` (5.4, 5.9) | The values come from `HSP_SETUP_MOBILE` and `HSP_SETUP_NETWORK_ADDRESS` | **Batch 8, `rekey-data`:** the keys come from the environment of the server (row 9), no argument carries a value. The rule is in 5.9 now |
| 16 | Four mail classes (row 5) | Five: `LOGIN` 1,000 a day, `ACCOUNT` 160, `CHANGED` 40, `OTHER` 2,000, `OPERATOR` 20. `ACCOUNT` and `CHANGED` have a share for each society | The new type of batch 10 (`EXPENSE_APPROVAL_SWITCHED`) has no mail. A later type with a mail is `OTHER` unless its design says otherwise. `MailBudget.takeInRequest` has one caller (`DefaultAddressProofs`); a second one needs a line in ADR-007 |
| 17 | A refusal that must be counted although its transaction rolls back (B-094, 5.5) | `HspException.recordAfterRollback` with the hook of `ActionLimiter`: the count and the audit row are written in a transaction of their own after the roll-back | **T-8.2 (B-083)** counts a try in a transaction of its own after the time limit: look at this piece before writing another. B-067 and B-076 count their own rows under their locks, as designed and do not need it |
| 18 | The application only writes the record of actions | `AuditLog.record` gives back the id of its row; `AuditTrail` asks two narrow questions (section 14.3) | **T-10.6 (B-060):** the request key `expense-approval:<audit id of the switch>` uses the id that `AuditLog.record` gives back. No batch of 7 to 11 needs a new question to the record; if one does, the developer comes back (rule in ADR-012) |
| 19 | Limit texts name the real time (13.3) | Batch 6 added the limit `account-mail` with its own text ("… Please try again tomorrow."), which names no minute | **T-9.6:** condition (2) of 13.3 holds for it as it stands; the test of the server texts lists it with the others |
| 20 | CI times (row 6) | Run 52299124309: part 1 9:46, part 2 10:00, part 3 7:35, the longest other job 9:05 | Batches 7 and 8 add to part 2, batches 9 and 10 to part 1. The rule of 13 minutes stands; move a package before a job reaches it |

### 13.8 New defaults (none is approved)
| # | Item | Question | Default applied, product owner to review |
|---|---|---|---|
| D-34 | B-104 (BUG-1) | What may "System status" ask, and who? | An address of its own, `GET /api/v1/status`, for a logged-in person with any role; it says only "UP". The addresses for the operator stay closed at the proxy |
| D-35 | B-105 (BUG-2) | What does a person read when a limit lasts longer than a minute? | "Too many requests. Please try again in 9 minutes." (the real time). One text for all limits of B-004; Hindi and Marathi are drafts |
| D-36 | B-107 | How many files may one person move at the same time, and when is it built? | 3 uploads and 8 downloads at a time for one person on one server; the next one is refused at once. Built in this round with batch 7, before a society uses a server |
| D-37 | AC-B004.9 | Is a short refusal of other people during an attack with heavy pictures acceptable? | Yes: 7 of 191 uploads in the first 20 seconds, the next try works. No third picture place (about 145 MB more memory for every server) |

### 13.9 New tasks and where the changes show
These items have no criteria of the business analyst; the conditions of 13.2 to 13.6 take their place. The batch is my proposal, **the Manager places them**. The 166 criteria of section 12 are unchanged.

| Task | Item | Proposed batch | Conditions | Address, screen or place |
|---|---|---|---|---|
| T-7.4 | B-107, with the test for SEC-G1-5 | 7 | 13.5 (1) to (5), 13.6 | Every upload and download; `FileTransferPlacesFilter`; the upload component (text) |
| T-8.5 | B-102 | 8 | 13.6 | `StartupSettingsGuard`; `StartupSettingsGuardTest` (equal secrets, each published value) |
| T-8.6 | B-106 (BUG-3) | 8 | 13.4 | Command `migrate`; README |
| T-9.6 | B-105 (BUG-2) | 9 | 13.3 (1), (2) | Every limit text, web and phone; server bundles |
| T-11.6 | B-104 (BUG-1) | 11 | 13.2 (1) to (4) | `GET /api/v1/status`; page "System status", web and phone |

Contract (addition to section 3):
| Batch | Method and path | Roles | Change | Errors |
|---|---|---|---|---|
| 11 | `GET /status` (new) | Any logged-in person | `{ "status": "UP" }`, `Cache-Control: no-store` | `401` |
| 7 | Every upload, every download of a stored file, the four large addresses | as today | | `429 RATE_LIMITED` with `limit: file-transfers`, `retryAfterSeconds: 5` |

Security (addition to section 7):
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| `GET /status` | Any logged-in person | Says only "UP"; nothing of a society, a person or the server |
| Places for files | The logged-in person | Counted per member in the memory of one server; nobody sees the count of another person; the log line names ids only |

## 14. Before gate G-2 (2026-12-28): decisions on batches 5 and 6
**Author:** architect · **Read for it:** `03-dev-notes.md` (batches 5 and 6), the two newest notes in `HANDOFF.md`, the notes of 2026-12-28 in ADR-006, ADR-007, ADR-012 and ADR-016, F-025 AC-8.7 and AC-12.1 to 12.5, and in the code `LoginCodeService`, `LoginCodeStore`, `MailBudget`, `MailLoginPlacesIT`, `DefaultAddressProofs`, `LoginEmailChangeService`, `NotificationDispatcher`, `DeliveryWorker` (the held message), `NotificationStore`, `HeldMails`, `AuditTrail`, `TemplateCatalogue`, V38, `application.yml`, `infra/server/compose.yaml`. **I wrote no product code and ran no test or container.** This section is a design; 14.5 is not built.
**Defaults D-38, D-39 and D-40 are new, and the wording of D-26 is made exact. None is approved: "Default applied, product owner to review".**

### 14.1 The 60 seconds between two codes (question of batch 5, section 8, point 1): repaired, B-111
**What it is.** F-025 AC-12.1 keeps two codes of one number at least 60 seconds apart. The pause is counted from the last code of the number, also when that code came from the reserve of a known request. Only a registered number can have such a code. So for at most one minute after it, the answer to somebody else who asks for the same number can differ from the answer he would get for a number that nobody has. He can read from it that the number is registered and that its owner is logging in just now.

**How serious: Low.** It gives no code, no login and no name. It needs somebody who asks for exactly this number in exactly this minute, and he has few requests an hour for a number. It existed since F-025 (the known device) and batch 5 did not make it wider. **It does not block gate G-2 (ADR-008).**

**Decision: repair it, because the repair is one rule in one method and gate G-2 asks exactly this question** ("does the answer or its time tell that a number is registered"). After it the statement holds by the build and not by the odds:

> **What a request that is not known is answered depends only on rows that every number can have:** the general codes of the number, the codes of its network address, the wrong codes of that address. A code from the reserve, a mark and a pass never enter it.

- **Rule.** For a request that is **not known**, the 60 seconds count from the last code of the number that did **not** come from the reserve. For a **known** request they count from the last code of the number of any kind, as today.
- **Build.** `LoginCodeService.turn`: the pause is read from the list `general` when the request is not known, and from `asked` when it is known. Both lists are there already. No new statement, no column, no setting, no migration; the statements of a request and their order stay the same for everybody.
- **What changes for F-025 AC-12.1.** Two codes of one number can be less than 60 seconds apart when exactly one of them came from the reserve. That can happen at most 3 times in 24 hours. Every count stays: 5 in 60 minutes and 10 in 24 hours, 3 from the reserve, at most 13 code mails in 24 hours and 10 an hour for a mailbox (AC-12.4). Dated note written at AC-12.1. **D-38.**
- **Why not the other ways.** *Leave it and name it:* allowed for a Low, but then AC-B089.6 holds "almost". *No pause at all for codes from the reserve:* a known device could fetch its three mails within seconds, for no gain. *The same pause for a number nobody has, made up at random:* a made-up answer that must look like a real one is the kind of rule that breaks with the next change.
- **Still possible afterwards, and named in ADR-006 already:** somebody on the same network address as the person shares the count of that address.

| Criterion | Text |
|---|---|
| AC-B111.1 | Given two numbers with the same general codes, one of them registered, When a known request has just got a code from the reserve for the registered one, and somebody who is not known asks for each of them from another network address within the next 60 seconds, Then both answers are the same: both accepted, or both refused with the same time (the seconds may differ by 5, as in `SameAnswerIT`). This holds when the general codes of the number are used up, when one of them comes free in that minute, and when they are not used up |
| AC-B111.2 | Given a code of any kind for a number in the last 60 seconds, When a known request asks, Then it waits for the rest of the 60 seconds. Two codes from the reserve are at least 60 seconds apart |
| AC-B111.3 | Given the repair, Then no figure of F-025 AC-12.1 to 12.6 has changed except the dated note at AC-12.1, the SQL statements of a request are the same as before for every kind of request, and every test of batch 5 is green without a changed expectation |

**Tests.** `SameAnswerIT`: one new test for AC-B111.1 with its three states, red on the code of today. `KnownDeviceIT` (or the unit test of the turn, where the developer finds the 60 seconds tested today): AC-B111.2. `AnswerTimeIT`, `KeptOutIT`, `MailLoginPlacesIT` unchanged and green.

### 14.2 "Never gets the 9th or 10th place": the formula as built is confirmed
**At most 10 login mails an hour for a mailbox in all, and at most 8 of them for requests that are not known, in any order.** That is what `MailBudget.takeAddress` does and what `MailLoginPlacesIT.atMostTenInAllAndAtMostEightNotKnown` shows in three orders.
- **Why this and not "by position".** The aim of B-095: other people alone can never fill the mailbox, so a known request finds a place as long as the 10 are not used. Counting positions would give a request that is not known only 6 places once the person himself used 2. That takes mails away from the person (his new phone is "not known", too) and protects nothing.
- **What the wording must not promise.** When known requests have used both kept places, a request that is not known can be the ninth or the tenth mail of the hour by the count. It is then one of its own 8. It never takes a place that is still kept.
- **Wording.** `01-requirements.md` AC-B095.3 has a dated note with this reading; the test text of T-5.2 in section 9 is corrected. AC-B095.2 is unchanged. No default changes (D-16 stays as it is).
- A known request is not promised a mail when the 10 of the hour are used up by known and other requests together: the total of AC-12.4 comes first.

### 14.3 The dated notes of the ADRs and the deviations: ratified
| What | Decision | Reason, and the rule that goes with it |
|---|---|---|
| **`AuditTrail`: the application asks the record of actions two narrow questions** (ADR-012, ADR-007; batch 6, deviation 3) | **Ratified** | The roles a person had in the last days are kept nowhere else, and a second store of them could disagree with the record. Both functions answer for one member of the bound society and give a yes or no, or ids; no address, no number, no hash, no other detail. **Rules (ADR-012):** the application gets no right to read `audit_log`; each further question is a narrow function of its own, with its caller, decided by the architect. The record is now also read for a decision, so its rows are kept at least as long as the look-back (7 days); a later rule that deletes old rows must respect that |
| **`login_by_mobile` gives one more column,** whether the address is confirmed (ADR-012; batch 6, deviation 2) | **Ratified** | A yes or no about the person that the function returns already; same rights, same three callers. Dropped and created again in one migration, which is the only way to change what a function returns |
| **`regexp_like` on the list of functions a query may use** (ADR-007; batch 6, deviation 7) | **Ratified, with a rule** | The design asked for one condition for the count and the list. **Rule (ADR-007):** the pattern is a constant in the code and never a value of a request; the text it reads is a stored column with a length limit. A pattern that a person can send is a new decision |
| **`notifications-p1` is a bundle of its own with the English texts** (ADR-016; batch 6, deviation 4) | **Ratified.** Section 8.1 is corrected | An unapproved bundle needs its English file, and a mail is in one language. While the drafts are not approved the whole mail is English, which is what D-14 wants |
| **`HSP_NOTIFICATION_UNAPPROVED_BUNDLES` is passed on by the server definition** | **Ratified** | Without it the operator could not switch the drafts on after the approval. It is no secret. An unset variable gives the safe default (both bundles unapproved). The tester checks both states on the started definition (note for gate G-2) |
| **`free-number` reads `HSP_SETUP_MOBILE` and `HSP_SETUP_NETWORK_ADDRESS`** (ADR-006; batch 5, deviation 1) | **Ratified;** it is better than the design. Sections 5.4 and 5.9 are corrected | An argument stands in the list of processes of the server; a number is personal data. It is the rule for every operator command now (5.9) |
| **"Waiting for the next day" stands on the attempt,** the Delivery stays Queued (ADR-016; batch 6, deviation 1) | **Ratified** | F-010 knows no reason on a waiting Delivery; a new state of a Delivery would touch every list and filter of the notification log. The log shows the reason, and the tries of a held message are not used up |
| **A change can live 45 minutes instead of 30** (ADR-006; batch 6, deviation 6) | **No deviation: built as designed.** The wording of D-26 is made exact, section 14.4 | |
| Batch 5, deviations 2 and 3 (one address at a time, the command refuses a person a code could not help, the 30 minutes are a constant; an ended mark leaves the text; the phone sends its text with the login) | **Accepted** | Each is narrower than the design or equal to it. The 30 minutes are the figure of D-25; if the product owner changes it, it becomes a setting then |
| Batch 6, deviation 5: a text of the developer, the code to the present address of a person who has not confirmed it | **Accepted as a draft. D-39** | The requirements have no text for this case and the mail must not name the person (D-11). It is a default like the other texts |
| Batch 6, deviation 8: which refusals of a Society Admin count (B-094) | **Accepted** | Counted is what tells something about stored data: a number or an address that is in use, and the two sharing rules. A wrong format, an old version, the same address again and the own access tell nothing |
| `operator_pass` without a policy, `purge_operator_passes`, the third caller of `findForLogin`, the column `known`, `held_mail` with a policy, `purge_held_mail`, `OperatorPasses.open` from `SetupCommand` only (ADR-007, ADR-012) | **Ratified** | `operator_pass` holds keyed hashes and a person id and belongs to no society, like `known_device`; a forged row gives code requests for 30 minutes and no session. `held_mail` is a society table with the usual policy |

### 14.4 D-26: the times of a change of the own address, said exactly
**Built as designed. The rule does not change; the sentence does.** A change has three steps, each at most 15 minutes:

| Step | Starts | Ends at the latest |
|---|---|---|
| 1. The code from the mailbox the person has | when he asks for it | 15 minutes later (F-025 AC-8.2, unchanged) |
| 2. The proof: a new address can be named | when the code of step 1 is entered | 15 minutes later |
| 3. The code from the new mailbox | when the new address is named | 15 minutes later (AC-8.3, unchanged) |

- **The proof** lives at most **30 minutes** from the moment step 1 is done. That is what A-1, D-26, ADR-006 point 5 and F-025 AC-8.7 say, and what `DefaultAddressProofs` and `LoginEmailChangeService` do.
- **The whole change** takes at most **45 minutes** from its first code. No text said that. "Up to 30 minutes in all", as the product owner was told, is not exact: it left out the 15 minutes of the first code.
- After the 15 minutes of step 2 no other address can be named and no new code can be asked for; a code that was sent before stays valid for its own 15 minutes. The screen and the mails say "15 minutes" at each step, and each is true.
- **Corrected:** D-26 in section 0.3, A-1, the test text of T-6.2, F-025 AC-8.7 (one more sentence), ADR-006, `fix-round-plan.md` section 5 and `pause-handover.md` section 5. **D-26 keeps its number,** because the rule is the same; the product owner is told the exact sentence again with the other defaults.

### 14.5 The message to the former mailbox when the server stops (batch 6, section 8, point 3): repaired, B-112
**What it is.** The former address of a changed login is stored only when the day has no place left; otherwise it is in the memory of the server until the first try. If the server stops in the seconds between the change and that try, the message is not sent. The notification log shows it, the record of actions has the change, and the person has his Inbox item.

**How serious: Low.** Nobody outside can choose the moment, and the time is short. **It does not block gate G-2.** But a stop is no rare accident: every new version stops the server, and D-7 promises the former mailbox "always". That message is the one thing a person hears when somebody else changed his login address, and he may not be able to open his Inbox any more.

**Decision: repair it, with what batch 6 built. Store first.**
- **Rule.** The address of a message to a former mailbox is written to `held_mail` **in the transaction of the change**, for every such message, with `send_after` = now. The row is deleted in the transaction that records the result of the send, whatever the result is. The 3 days of D-27 stay the longest time. **D-40.**
- **Build (the simplest way, and the one I ask for).** For the mail class `CHANGED` the dispatcher makes no try of its own from memory. The Delivery stays Queued and due at once, and the `DeliveryWorker` sends it the way it sends a held message today: it takes the Delivery with its lease, reads the address from `held_mail`, takes the place first, sends, and records the result and deletes the row together. No place: it waits for the next day, as today. The worker looks for work every 5 seconds and is woken by a commit, so the message is not later than before in any way a person notices. One path instead of two for this message; the branch of the dispatcher that holds a message goes away.
- If the developer finds a reason to keep the first try from memory, he may, as long as the four criteria hold; he says why in his notes.
- **No migration:** `held_mail`, its rights and its clean-up are enough. If one is needed after all, it is V39 and the later numbers move up by one (rule of section 4).
- **What stays as it is:** a send whose result is not known (the server stopped while the mail server was being called) ends as "Interrupted" and is not repeated, as for every e-mail: never twice comes before never lost at that one point. The codes of a change stay in memory only; a code that is lost is asked for again.

| Criterion | Text |
|---|---|
| AC-B112.1 | Given a login address was changed on any of the three ways, When the server stops after the change is saved and before the message to the former mailbox was handed to the mail server, Then after the next start the message goes out, once, and names the time of the change |
| AC-B112.2 | Given two servers, or a server that stops while it hands the message over, Then the message is never sent twice; the notification log says "Interrupted" in the second case, as for every e-mail |
| AC-B112.3 | Given such a message, Then its address stands in `held_mail` only, from the change until the result of the send, 3 days at most, and in no log line; the row is gone with the result (sent, failed, skipped, interrupted) |
| AC-B112.4 | Given a day with a place and a mail server that answers, Then the message is with the mail server within 10 seconds after the change. Given no place, Then it waits for the next day, as AC-B091.1 to .4 say; every test of batch 6 for B-091 is green without a changed expectation |

**Tests.** `HeldMailIT`: the stop before the hand-over (the change commits, no thread sends, a new worker finds the message), two servers, the row gone with each result, the 10 seconds with the test clock. `AccountMailLimitSecurityTesterIT` and `UnnamedMailIT` stay green; the mail to the former mailbox is still unnamed or named by the rule of `MailNaming`.

### 14.6 Batches 7 to 11: nothing in their design changes
Checked against what batches 5 and 6 built: the migration numbers, the mail classes, the text bundles, the operator commands, the record of actions, the limit texts, the lists that follow a migration, the CI times. **No task, criterion or migration of batches 7 to 11 changes. The next migration is V39 (batch 7).** What a later batch must know stands in the rows 13 to 20 added to section 13.7; section 8.1 (where a new mail text goes) and sections 5.4 and 5.9 (how a command gets its values) are corrected in place.

### 14.7 The rework before gate G-2: two tasks, seven criteria
Both are Low and neither blocks the gate. **I place them before the tester starts,** because gate G-2 is the deep look at exactly this code (the answer to a stranger; the message to a former mailbox, never lost and never twice). Built later, they would be judged by the final run only, whose security part goes over the whole phase and not into this depth. Together they are about half a developer run. The Manager confirms the places at the gate; if the coordinator starts the tester at once instead, both go to batch 8 unchanged (T-8.7, T-8.8) and the tester marks AC-B111 and AC-B112 as "not built yet".

| Task | Item | Description | Satisfies | Address, screen or place |
|---|---|---|---|---|
| T-5.6 | B-111 | The pause of a request that is not known is read from the general codes only (14.1) | AC-B111.1 to .3 | `POST /auth/otp`; `LoginCodeService.turn` |
| T-6.7 | B-112 | The address of a message to a former mailbox is stored first; the worker sends it (14.5) | AC-B112.1 to .4 | The three ways that change a login address; `NotificationDispatcher`, `DeliveryWorker`, `held_mail`; notification log |

No endpoint, no screen, no text and no part of the contract changes. Security: no right changes; `held_mail` keeps its policy and its rights (`SELECT, INSERT, DELETE`, `UPDATE` of `send_after`). The count of criteria of the round is 186 + 7 = **193**; gate G-2 judges 35 + 7 = **42**.

### 14.8 New defaults (none is approved)
| # | Item | Question | Default applied, product owner to review |
|---|---|---|---|
| D-38 | B-111 (F-025 AC-12.1) | May two codes of one number be less than 60 seconds apart? | Yes, when exactly one of them is from the reserve of a known request, at most 3 times in 24 hours. In return nobody else can notice that such a code was sent. No count changes |
| D-39 | B-097 | What does the code mail to the present address of a person say when he has not confirmed that address? | The developer's draft: "{code} confirms the change of the HSP login e-mail address of an account at {society}. Valid for 15 minutes." Hindi and Marathi are drafts (D-14) |
| D-40 | B-112 (changes D-27) | May HSP store the former address for every message to a former mailbox, not only when the day has no place? | Yes: from the change until the result of the send, normally a few seconds, 3 days at most, in the one table with its policy, never in a log. In return a restart of the server does not lose the message |
| D-26 (wording) | B-092 | | The rule is the same. Exact: the proof lives at most 30 minutes from the moment step one is done; a whole change takes at most 45 minutes from its first code (14.4) |

### 14.9 What I checked and what I did not
- **Read in the code:** every point of 14.1 to 14.5 (classes in the head of this section). The formula of 14.2 and the times of 14.4 are read from the code and its tests, not from the notes.
- **Not run:** no test, no container, no server. The effect of 14.1 is taken from the code and from the developer's note that he saw it once; the developer shows it with the test of AC-B111.1, red before the repair and green after it; the tester repeats it with a test of his own.
- **Not checked:** how the worker renders the name in the message to a former mailbox on its own path (the developer checks it against `UnnamedMailIT`); the time a real mail server needs.

## ▶ START NEXT AGENT
See the end of the newest note of the architect in `HANDOFF.md` ("architect → developer, before gate G-2"). The block for batch 2 that stood here is out of date (section 13.7, row 12).
