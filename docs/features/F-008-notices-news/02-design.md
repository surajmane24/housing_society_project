# F-008 Notices & news: Technical design
**Author:** architect · **Date:** 2026-12-24 · **Based on:** 01-requirements.md v1 (13 stories, 129 ACs, defaults Q1 to Q20 applied, none approved)

**Branch:** `feature/F-008-notices-news` · **Migration:** `V23__notices.sql` (V22 is the latest on `housing_society_1`, checked 2026-12-24) · **ADRs changed:** ADR-017 (amendment 2026-12-24), ADR-016 (amendment 2026-12-24), `ARCHITECTURE.md`

**How to read this:** section 0 holds the decisions (D-1 to D-10), what was tried and the refinements. Sections 1 to 8 follow the template. Section 9 is the task list in five slices; **slice 0 (US-1) is the first developer run**, then the security re-check G-1. Section 12 maps all 129 ACs.

---

## 0. Decisions

### 0.1 Answers to the design questions
| ID | Answer |
|---|---|
| **D-1** Recipients "all readers" | **No new rule kind and no change inside `com.hsp.notification` for it.** The request uses the existing `RecipientRule.societyRoles(all six roles)`; the candidates (Active members with any role) are refined by `NoticeNotificationAudience` (the existing SPI `NotificationAudience`), which keeps exactly the readers of BR-4 through `NoticeReaders` (the same code as the feed, C-1) and drops the publisher. So a person with a resident role and no flat link gets no message (trap 11), and the rule lives in one place. `RecipientRule` stays sealed with three kinds; `RequestCodec` is not touched |
| **D-2** Read receipt | F-008's own table `notice_read` (one row per notice and person: first and newest counting opening). It is written by `GET /notices/{id}` itself, in the same transaction that answers, so no client can read a notice without the receipt (R-3). The same transaction marks the person's Inbox item of that notice Read through **one new method** `NotificationReadState.markRead(memberId, source)`. `NotificationReadState.counts` stays as it is and stays unused: Inbox items are not readings (trap 2) |
| **D-3** Waiting pushes after a withdrawal or the last day (AC-12.8) | A new small SPI `NotificationSourceGate` in `com.hsp.notification.api` ("of these Sources, which are closed?"), asked once per claimed batch just before the send, next to `LinkChecks`. A closed Source = Delivery `SKIPPED` with the new reason `SOURCE_CLOSED`. Cost: one interface, one enum value with three labels, two more columns in the claim query (`ClaimedDelivery.sourceKind`, `sourceId`), one class `SourceChecks` (about 40 lines), three lines in `DeliveryWorker.send` and in `NotificationDispatcher`. No migration (the reason column is checked by a pattern). Source kinds without a gate bean cost no query and behave as today |
| **D-4** PDFs reach residents | **No content check of PDFs is added.** Every cheap check (a byte search for `/JavaScript`, `/OpenAction`, `/Launch`, `/EmbeddedFile`, `/Encrypt`) is passed by a compressed object stream or a name written with `#` escapes, refuses honest PDFs, and would be read as "HSP checked it". Parsing or re-writing PDFs on the server puts a large parser on untrusted input and still cleans nothing reliably. The guards are around the file: only `NOTICES_MANAGE` uploads; the uploader, the SHA-256 and the notice stay in `stored_file` for ever (also after the purge); audit rows name who created, changed and published; download only (`attachment`, `nosniff`, sandbox policy), never inside a page; the two warnings (AC-3.10, AC-9.6); a file can be taken away at once in every status (AC-3.7). **What a virus scan needs later** is written in the ADR-017 amendment: an SPI `FileScanner` called in `FileStorageService.upload` between the check and the store (fail closed for PDFs), two columns on `stored_file`, a re-scan job by hash, and a scan service to operate (about 1.2 GB of memory for the usual open-source one). About one story; recommended before the first real society |
| **D-5** Expired | Not stored. `NoticeStatus` is `DRAFT`, `PUBLISHED`, `WITHDRAWN`; the **state** shown to people is `DRAFT`, `PUBLISHED`, `EXPIRED`, `WITHDRAWN`, where `EXPIRED` = `PUBLISHED` and `show_until < BusinessTime.today(clock)` (Asia/Kolkata). One method `Notice.stateOn(LocalDate)` and one query fragment `NoticeRepository.LIVE` (`n.status = PUBLISHED and (n.showUntil is null or n.showUntil >= :today)`) are the only two places. Feed, search, counts, pin count, file download, "Open" and the gate of D-3 use them, each with today's date read at that request (AC-5.9 with `MutableClock`). No job. A pin counts only while the notice is live; when a manager makes an expired notice live again, `pinned_at` is cleared in that save, so it is "no longer pinned" for good (AC-5.8) |
| **D-6** Limits under two actions at once | `NoticeLock.acquire()` = `AdvisoryLock.lock("notice:" + society)`, the first statement of **every** notice write (pattern of `ExpenseLock`). Under it: the version check, the count of live pinned notices (3) and the count of Urgent notices published in the last 24 hours (3, by `published_at`, withdrawn ones count: their push went out). A write takes milliseconds; the storage is never called inside. Second guard for "published once": the notification request key `notice:<id>` (`ON CONFLICT DO NOTHING`) |
| **D-7** B-051 | See 0.3 and 5.1. The fix is **not** only "no `@NotNull` on elements": a list of 40,000 `{}` costs the same (tried: 71.6 s). A generic `RequestListGuard` checks every list of a request body against its `@Size(max)` **before** Bean Validation runs; `@NoNullElements` reports an empty element as one error at the list; lists above 200 elements do not cascade (`@Valid`) and are checked element by element with a stop after 20 bad elements. `RequestBodyLimit` is used only for the new notice paths (honest size 64 KB). A build rule (`RequestListRulesTest`) keeps the pattern from coming back |
| **D-8** B-056 | See 0.3 and 5.2. In `com.hsp.common.storage.internal`: a hard budget of **75,000,000 samples** (what the header declares: for each colour component its width × height after its sampling factors; full detail = width × height × components), **at most 50 scans**, both read from the bytes before any decoder is called; only the **last** progressive pass is decoded; a **6-second** time limit through a read progress listener on the decoding thread. `max-concurrent` stays **2**; the memory figure "about 150 MB outside the heap per picture, 300 MB for two" becomes true because the budget enforces it. AC-1.4 is measured by the developer with the real server in a container (script in 5.2), and the security tester repeats it in G-1 |
| **D-9** Permissions | Four: `NOTICES_VIEW` (all six roles), `NOTICES_VIEW_WITHOUT_FLAT` (Society Admin, Treasurer, Committee member: a reader without a flat link), `NOTICES_MANAGE` and `NOTICE_READS_VIEW` (Society Admin, Committee member). Nothing in the notice code names a role: reader = `NOTICES_VIEW` and (`NOTICES_VIEW_WITHOUT_FLAT` or a current flat link); manager = `NOTICES_MANAGE`. B-006 can later move any of the four between roles in `RolePermissions` (or its configurable successor) without a change here. "Treasurer may publish" (Q2) and "names for the Society Admin only" (Q13) are one line each |
| **D-10** Counts and list for 6,000 readers | Three batch reads, each from its own module, no query per person: `NotificationContacts.membersWithRoles(all roles)` (Active members with name and roles), `ResidenceLookup.currentFlatLabels(memberIds)` (current flats of all of them, one query), and `notice_read` by notice. `NoticeReaders` joins them in memory; filter, search, sort and the page of 20 are cut there. For the "Read by x of y" column of 20 notices: one grouped count with the reader ids. Tried on PostgreSQL 16.16 with 240,000 receipts: 46 ms for the 20 counts, 5 ms for the 6,000 receipts of one notice |

### 0.2 Constraints C-1 to C-7
| ID | How the design keeps it |
|---|---|
| C-1 | `NoticeVisibility` is the only class that answers "may this person see this notice". Every endpoint of 3.1 that returns notice data goes through `NoticeVisibility.reader(caller)` or `.find(caller, id)`; `NoticeFiles.download`, `NoticeSourceAccess` ("Open") and the feed query use the same class and the same `LIVE` fragment. `NoticeReaders` (many people at once: counts, list, recipients) is its batch twin and shares `isReader(permissions, hasFlat)`. An ArchUnit rule keeps status and day decisions inside these classes (5.5) |
| C-2 | `NoticeFiles` holds a `FilePolicy`, an owner type and the calls to `FileStorageService`. No S3, no `javax.imageio`, no `stored_file` query in `com.hsp.notice` (existing build rule of ADR-017) |
| C-3 | The request names the type only. No `.priority(...)`, no `.notBefore(...)`, no own switch, no own limit of pushes. `NOTICE_URGENT` has `Priority.URGENT` in its definition; what Urgent does is `ChannelPlanner` and `PushChecks` of F-010, untouched |
| C-4 | One web component `NoticeText` and one mobile component `NoticeText` render title and text as a text node (`white-space: pre-wrap` / `<Text>`). No `dangerouslySetInnerHTML`, no Markdown or clean-up library, no `Linking`, no `WebView`, no `dataDetectorType`. A source test fails the build when one of these words appears under `components/notices` (5.6) |
| C-5 | `NoticeForm.fileIds` is `@Size(max = 5) @NoNullElements List<UUID>`; `RequestListRulesTest` covers every request class, old and new |
| C-6 | The feed answer is a list of **feed items with a `type`** (`"NOTICE"` today). F-011 can add `"ADVERTISEMENT"` items in the same page, and the two apps render by `type` and skip a type they do not know. F-016 and F-018 link to a notice by the stable route `/notices/{id}` and the Source kind `NOTICE`. No code for them now |
| C-7 | Section 0.4 lists every refinement with its security check; section 10.3 is the table of AC-10.11 |

### 0.3 What was tried (2026-12-24, all in the scratchpad and in throw-away containers; nothing of it is in the repository except `design-sql/`)
| What | Result | Used for |
|---|---|---|
| Hibernate Validator 9.1.6 (the version of the build), a list with `@Size(max = 5000)` and elements `@Valid @NotNull`, 5,000 / 10,000 empty ids | 0.38 s / 1.41 s (grows with the square, as F-006/SEC-1 found) | D-7 |
| The same list with **40,000 `{}`** (empty objects, the element `@NotNull` removed) | **71.6 s**, 40,001 errors. So removing `@NotNull` closes `null` only | D-7: the guard |
| A default group sequence on the class ("size first") | Does **not** stop the cascade into the elements: still 40,001 errors, 59.5 s | D-7: not used |
| `@Size` + a list-level `@NoNullElements` (one error), 40,000 `null` | 1 error, 17 ms | D-7 |
| Elements checked one by one, stop after 20 bad ones | 5,000 valid: 11 ms; 5,000 bad: 10 ms, 40 errors with their own paths | D-7: lists above 200 |
| Spring Web MVC 7.1.1 class file: `RequestResponseBodyMethodProcessor.resolveArgument` | `readWithMessageConverters` (which calls `RequestBodyAdvice.afterBodyRead`) runs before `validateIfApplicable` | D-7: where the guard sits |
| JDK 21.0.7 JPEG reader, a 24-megapixel progressive JPEG with 10 scans | All passes 1.69 s; **only the last pass** (`setSourceProgressivePasses(scans - 1, 1)`) 0.22 s, the same picture | D-8 |
| `ImageReader.abort()` from another thread | `IllegalStateException` (the JDK reader is locked to its thread). From an `IIOReadProgressListener` on the decoding thread it works: the read ends at the next progress call and `readAborted` is told | D-8: the time limit |
| A 50-megapixel 4:2:0 progressive JPEG (75 million samples, the heaviest the budget allows) in a container (`eclipse-temurin:21-jre`, `-Xmx300m`, cgroup `memory.peak`) | One: 222 MB for the whole JVM. Two at once: 429 MB. About 150 MB outside the heap each = 2 bytes per sample, which also explains both figures of F-007/SEC-1 (4:2:0 145 MB, 4:4:4 330 MB) | D-8, ADR-017 amendment |
| Draft `V23__notices.sql` on PostgreSQL 16.16 after V1 to V22 | Applies. 32 of 32 constraint cases as designed (NULL reason, emoji lengths, a deleted published notice and so on). `hsp_app` without a society sees 0 rows and has no DELETE | Section 4 |
| 2,000 notices of 4,800 characters and 240,000 receipts (as owner, no row-level security, indicative) | Feed page 3 ms; search in title and text 122 ms; 20 read counts 46 ms; `notice_read` about 330 bytes a row with its index | N-1, D-10 |

**Only read, not tried:** the notification worker with one request for 6,000 Recipients (AC-12.10: `NoticeTimingIT` in T-13 measures it; F-010 needed 52.5 s on the CI machine for 2,000 requests with 6,000 Recipients, B-047); the memory of the real server (AC-1.4, T-2); the crafted pictures of F-007/SEC-1 (not in the repository; T-1 builds them); Hermes and the explicit list of spaces (T-6 tests it in Jest); the phone screens.

### 0.4 Refinements (each checked against section 7; none widens who sees what)
| ID | Refinement | Why | Security check |
|---|---|---|---|
| R-1 | AC-1.1 says "width × height × number of colour components". The budget counts the **samples the header declares** (sampling factors included). For a full-detail picture that is exactly width × height × components | A 50-megapixel 4:2:0 photo (75 million samples) stays accepted as before (AC-1.5); the memory follows the samples, not the pixels | Stricter than today for every picture; the picture of AC-1.1 (150 million samples) is refused |
| R-2 | B-051 covers `{}` elements and a seventh class, `OpeningBalancesUpdate` (5,000 rows, `@Valid` on elements) | Tried: 71.6 s (0.3) | Closes more than AC-1.8 asks |
| R-3 | `GET /notices/{id}` writes the read receipt (a GET that writes one row) | AC-9.4: opening **is** the receipt; a separate "mark read" call could be left out by any client, and "The committee can see that you opened this notice" would not be true. Bearer login, so no other site can cause it; the first time is kept, a repeat changes nothing | The receipt is the caller's own; nothing is returned about others |
| R-4 | AC-3.9: with the upload-first design a storage that does not answer shows **at the upload** ("Files cannot be saved right now. Please try again."), and the rule of B-058 then refuses "Save" and "Publish". A save never talks to the storage | ADR-017 rule 8 | Nothing is saved without its files |
| R-5 | A person who is no reader gets **403 `NOTICES_NOT_LINKED`** on every notice address, before any id is looked at; a reader gets 404 for what they may not see | AC-10.3, AC-10.4: one answer that says nothing about a notice | No id can be probed by a non-reader |
| R-6 | AC-9.10: the push carries only the Inbox item id (F-010). A tap opens the Inbox item route with `?open=1`, which forwards at once to the notice when "Open" is available | No change of the push content (F-010 AC-7.8) | The forward uses the same availability check as "Open" |
| R-7 | The number in the publish confirmation is the readers **other than the publisher** (the people who get the message) | "…and they get a message" must be true | A count, managers only |
| R-8 | "Pin to the top" on the form is used when publishing; a saved draft does not keep it. Pin and unpin of a published notice are the two buttons on S-51, not part of "Change" | Only a live notice can be pinned (requirements 5.1); AC-5.4 wants pin and unpin as their own audit rows | — |
| R-9 | Changing an Expired notice without touching "Show until" is allowed (the day stays in the past, the notice stays Expired). The day is checked (today to today + 365) when it is set or changed, and always at publishing (AC-4.3) | A typing error in an expired notice must be correctable without making it live | — |
| R-10 | A manager who opens a live notice gets a read receipt like every reader, the publisher too | They are readers (BR-4); "y" counts them | — |
| R-11 | Line breaks are stored as U+000A only; the server turns CR LF and CR into LF before it counts | Server, web and phone count the same | — |
| R-12 | Search: 2 to 100 characters after the spaces at both ends are removed | A limit for the request | — |
| R-13 | The made file name is `notice-<published day, or created day for a draft, in IST>-<position>.<ext>` | AC-3.4 | No user text in a header |

### 0.5 New questions for the product owner (default applied, product owner to review; none blocks)
| # | Question | Default applied | If you choose otherwise |
|---|---|---|---|
| Q21 | Which number does the publish confirmation show? | The people who get the message: all readers except the publisher (R-7) | "All readers" is one line |
| Q22 | Does a draft remember "Pin to the top"? | No. The tick is used at publishing; later the notice is pinned with the button (R-8) | Remembering it = a column and one rule |
| Q23 | May an Expired notice be corrected without making it live again? | Yes (R-9) | "Every change needs a valid day" = one line; a typo fix then makes the notice live |
| Q24 | Does the committee's own reading count in "Read by x of y"? | Yes, managers and the publisher are readers like everybody (R-10) | Leaving the publisher out = one line |
| Q25 | A withdrawn Urgent notice still counts towards "3 Urgent in 24 hours"? | Yes: its push already reached everybody | Not counting it = one line, and a manager could send more than 3 Urgent pushes a day |

---

## 1. Reuse plan (reuse-check run on the registry and the code, 2026-12-24)
No notice code exists. The BA's table (requirements 11) was confirmed against the code; decisions that differ or are new are marked **(new finding)**.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Store, attach, read, delete files | `FileStorageService` (`upload`, `discard`, `attach`, `filesOf`, `countsOf`, `read`), `FilePolicy`, `OwnerRef`, `FilePurgeJob` | Reuse as-is | `attach(policy, owner, ids, member)` already keeps attached files of another manager and removes the ones left out; "take one file away" = `attach` with the remaining ids. No change of the storage API |
| File answer | `FileResponses.attachment` | Reuse as-is | AC-9.8 |
| Picture cleaning | `ImageCleaner`, `JpegSegments` | **Extend** (B-056, 5.2) | New `ImageHeader` next to them |
| Request size | `RequestBodyLimit`, `RequestBodyLimitFilter` | Reuse for `/api/v1/notices/**` (64 KB) | AC-13.5 |
| Lists in requests | none | **New (generic)** `RequestListGuard`, `@NoNullElements`, `RequestListRulesTest` in `com.hsp.common.web` / `common.validation` | B-051 (5.1); for every later request |
| Text rules | `TextRules.isSafe(text, allowLineBreaks)`, `@SafeText`, shared `isSafeText` | **Extend**: `TextRules.strip`, `TextRules.length`, `TextRules.lines`; shared `stripSpaces`, `textLength`, `normaliseLineBreaks`; one fixture `text-spaces.json` **(new finding: no helper for "every kind of space" or for counting characters exists; B-050, B-055, B-057 will reuse these at the phase end)** | Trap 12. `startsWithLetterOrDigit` is **not** used for notices (AC-2.4: `=1+1` is stored as typed) |
| Search | `SearchText.contains` + `escape '\'` | Reuse as-is | AC-7.2, AC-8.2 |
| Save once | `RequestKeys.parse`, `RequestKeys.sha256`, columns `request_key`, `request_hash` (pattern of `Expense`) | Reuse as-is | AC-2.7 |
| Serial writes and limits | `AdvisoryLock.lock`; pattern `ExpenseLock` | New `NoticeLock` (8 lines, same pattern) | D-6 |
| Caller still allowed | `CallerCheck.requireStillAllowed(caller, permission)` | Reuse as-is, after `NoticeLock` | AC-4.8 |
| Who is a reader, many at once | `NotificationContacts.membersWithRoles`, `.contacts`; `ResidenceLookup.currentFlatLabels`; `FlatRecipients.currentFlatIds(member)` | Reuse as-is **(new finding: no new method in `people` or `flat` is needed)** | D-10, BR-4 |
| Messages | `NotificationService.request`, `NotificationTypeDefinition`, `NotificationCategory.of`, `RecipientRule.societyRoles`, `NotificationAudience`, `NotificationSourceAccess`, `Value.text`; example `ExpenseNotificationTypes`, `ExpenseSourceAccess` | Reuse; **extend the api by three small things** (2.2) | D-1, D-2, D-3 |
| Dates | `BusinessTime.today(clock)`, `Clock`, `MutableClock` (tests), shared `formatDate`, `formatDateTime`, `todayIst` | Reuse as-is | D-5 |
| Audit | `AuditLog.record`, `AuditAction` | Extend: 8 actions | BR-18 |
| Permissions, matrix, menu | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, web `RequirePermission`, shared `MENU`, `visibleMenu` | Extend | D-9 |
| Isolation | `RlsInventoryIT.EXPECTED`, `RlsFixture`, ADR-012 recipe | Extend: 2 lines | AC-13.1 |
| Uploads in a web form | `useFileUploads`, `FileUploadList`, `FileUpload multiple`, `shrinkImage`, shared `FileLimits`, `fileChoiceProblem`, `fileProblemText` | **Extend once** (B-058, 6.1) | AC-1.13 to AC-1.16 |
| Show a picture, download | web `AuthImage`, `useFilePicture`; mobile `AuthImage` (already opens full screen and enlarges 2.5 times), `DownloadButton`, `saveOrShareFile` | Reuse as-is | AC-9.1, AC-9.7 |
| Lists | web `ListPage`, `DataTable`, `FilterBar`, `SelectFilter`, `SearchFilter`, `Pagination`; mobile `ListScreen`, `ChoiceFilter`; shared `useListState` | Reuse as-is (columns with `stackOnSmall`) | S-50, S-52, S-54 |
| Forms and dialogs | `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `DateField` (`min`), `FormAlert`, `ConfirmDialog`, `CancelBillsDialog` (`reasonSchema`, `reasonLabel`, `onOpen`), `DetailsList` | Reuse as-is | S-51, S-53 |
| "Open" from the Inbox | shared `notificationTarget` | Extend: `NOTICE` → `/notices/{id}` | AC-12.4 |
| Push tap | mobile `push.ts` `pushTarget`, `InboxItemScreen` | Extend: `?open=1` forward (R-6) | AC-9.10 |
| Test help | `TestPhotos`, `TestStorage`, `FaultyObjectStore`, `FileStorageSupport`, `NotificationTestSupport` (`awaitProcessed`, `inboxOf`, `deliveriesOf`), `RecordingPushSender`, `ExpenseApiSupport` (as a model) | Reuse; `TestPhotos` gets the two crafted pictures | AC-1.6 |
| A notice, its statuses, the feed, read receipts | none | **New (specific)** module `com.hsp.notice` | The feature itself |

## 2. Generic opportunities
### 2.1 New shared building blocks (the developer adds each to `FEATURE_REGISTRY.md` in the task that builds it)
| Block | Place | For whom |
|---|---|---|
| `RequestListGuard` (size of every list of a request body before validation; bounded check of large lists), `@NoNullElements`, the rule "every list of a request has `@Size(max)`" with its test `RequestListRulesTest` | `com.hsp.common.web`, `com.hsp.common.validation`, backend test | every request with a list, old and new |
| `TextRules.strip`, `.length`, `.lines`; shared `stripSpaces`, `textLength`, `normaliseLineBreaks`; fixture `packages/shared/test-fixtures/text-spaces.json` | `com.hsp.common.text`, `packages/shared/validation/text.ts` | every free text with a length (B-050, B-055, B-057 at the phase end) |
| `ImageHeader` (samples and scans of a JPEG or PNG from its bytes) | `com.hsp.common.storage.internal` | every upload |
| `useFileUploads` `confirmSave()` / `notUploaded`; `FileUploadList` shows the line | `web/src/components/files` | every form with uploads (F-009, F-011, F-017) |
| `NotificationSourceGate`, `DeliveryReason.SOURCE_CLOSED`, `NotificationReadState.markRead` | `com.hsp.notification.api` | every feature whose Source can be taken back (F-009 complaint closed, F-018 event cancelled) or opened outside the inbox |
| Feed items with a `type` (web `FeedList`, mobile the same render map) | `web/src/components/notices`, `mobile/src/components/notices` | F-011 (C-6) |

### 2.2 Changes inside `com.hsp.notification` (named for the Manager; ADR-016 amendment 2026-12-24)
| Change | Size | Why it is safe for the existing callers |
|---|---|---|
| `api.NotificationSourceGate` (new interface: `sourceKinds()`, `closed(kind, ids)`), `delivery.SourceChecks`, call in `DeliveryWorker.send` and `NotificationDispatcher`, `DeliveryReason.SOURCE_CLOSED`, `ClaimedDelivery` + `sourceKind`, `sourceId` (two more columns in the two claim queries of `NotificationStore`) | about 90 lines | A Source kind without a gate bean is never asked and never skipped: bills, payments, dues, expenses, account and test messages behave as before. Proven by the existing notification ITs unchanged and by `SourceGateIT` (a test-only gate) |
| `api.NotificationReadState.markRead(UUID memberId, Source source)` → number of items marked; `InboxItemRepository.markReadOfSource` (JPQL update of the member's unread items of that Source), implemented in `InboxService` | about 20 lines | A new method; `counts` is unchanged. It marks only the given member's items, never by a caller-sent member id (the notice service passes `caller.memberId()`) |
| Labels `deliveryReason.SOURCE_CLOSED` ("No longer available") in en, hi, mr | 3 lines | The notification log shows it like every reason |

Nothing else of F-010 changes: no rule kind, no codec, no planner, no quiet-hours or limit code, no screen of settings or log.

---

## 3. API contract
Base `/api/v1`. Every endpoint needs a login (401 without). Errors are RFC 7807 with `code`. Lists answer `{ items, page, size, totalItems }`. Times are ISO-8601 UTC, days `YYYY-MM-DD`. "Reader" and "sees it" are decided by `NoticeVisibility` at every request (section 7).

### 3.1 Endpoints
| # | Method | Path | Permission | Request | Response | Errors |
|---|---|---|---|---|---|---|
| N1 | GET | `/notices` | `NOTICES_VIEW` + reader | `page`, `size` (default 20, max 100), `category`, `unreadOnly` (default false), `q` (2 to 100) | Page of `NoticeFeedItem`, live notices only, pinned first (newest pin first), then newest published | 400 bad filter; 403 `NOTICES_NOT_LINKED` |
| N2 | GET | `/notices/{id}` | `NOTICES_VIEW` + sees it | — | `NoticeDetails`. **Side effect:** for a live notice the caller's read receipt is recorded and their Inbox item of this notice becomes Read (R-3) | 403 `NOTICES_NOT_LINKED`; 404 |
| N3 | GET | `/all-notices` | `NOTICES_MANAGE` | `page`, `size`, `status` (`DRAFT`, `PUBLISHED`, `EXPIRED`, `WITHDRAWN`), `category`, `q`, `sort=publishedAt,asc\|desc` (default: newest first; a draft is ordered by its last change) | Page of `NoticeListItem` | 400; 403 |
| N4 | POST | `/notices` | `NOTICES_MANAGE` | Header `Idempotency-Key`; `NoticeForm` | 201 `NoticeDetails`. Same key and content again: the same notice, 200, nothing sent twice | 400 `VALIDATION_FAILED` (all field errors at once); 404 `FILE_NOT_FOUND`; 409 `NOTICE_ALREADY_SAVED` (same key, other content), `NOTICE_PIN_LIMIT`, `NOTICE_URGENT_LIMIT`; 413 |
| N5 | PUT | `/notices/{id}` | `NOTICES_MANAGE` | `NoticeChange` | `NoticeDetails` | 400; 404; 409 `CONCURRENT_MODIFICATION`, `NOTICE_WITHDRAWN`; 413 |
| N6 | POST | `/notices/{id}/publish` | `NOTICES_MANAGE` | `{ version, urgent }` | `NoticeDetails` | 400 (a rule of AC-2.3 broken, with the field); 404; 409 `NOTICE_ALREADY_PUBLISHED` (checked first), `CONCURRENT_MODIFICATION`, `NOTICE_URGENT_LIMIT` (`retryAt`) |
| N7 | DELETE | `/notices/{id}?version=` | `NOTICES_MANAGE` | — | 204 | 404; 409 `NOTICE_NOT_DRAFT`, `CONCURRENT_MODIFICATION` |
| N8 | POST | `/notices/{id}/pin`, `/notices/{id}/unpin` | `NOTICES_MANAGE` | `{ version }` | `NoticeDetails` | 404; 409 `NOTICE_NOT_LIVE`, `NOTICE_PIN_LIMIT`, `CONCURRENT_MODIFICATION` |
| N9 | POST | `/notices/{id}/withdraw` | `NOTICES_MANAGE` | `{ version, reason }` (5 to 200) | `NoticeDetails` | 400; 404; 409 `NOTICE_NOT_PUBLISHED` (a draft), `NOTICE_WITHDRAWN`, `CONCURRENT_MODIFICATION` |
| N10 | GET | `/notices/audience` | `NOTICES_MANAGE` | — | `{ recipients, urgentLeft, urgentNextAt }` for the two confirmations | 403 |
| N11 | POST | `/notice-files` (multipart, part `file`) | `NOTICES_MANAGE` | one file | 201 `{ id, kind, sizeBytes, width, height }` | 413 `FILE_TOO_LARGE`; 422 `FILE_REFUSED` (`reason`); 409 `FILE_LIMIT_REACHED`; 429 `RATE_LIMITED`; 503 `FILE_STORAGE_UNAVAILABLE` |
| N12 | DELETE | `/notice-files/{fileId}` | `NOTICES_MANAGE` | — | 204 (own unattached upload only) | 404 `FILE_NOT_FOUND` |
| N13 | GET | `/notices/{id}/files/{fileId}` | `NOTICES_VIEW` + sees the notice | — | The bytes through `FileResponses.attachment`, name by R-13 | 403 `NOTICES_NOT_LINKED`; 404 (notice not visible, file not of this notice, removed); 503 |
| N14 | DELETE | `/notices/{id}/files/{fileId}?version=` | `NOTICES_MANAGE` | — | 204. Any status, also Withdrawn. Published or Expired: a content change ("Updated") | 404; 409 `CONCURRENT_MODIFICATION` |
| N15 | GET | `/notices/{id}/reads/summary` | `NOTICE_READS_VIEW` | — | `NoticeReadSummary` | 404; 409 `NOTICE_NOT_PUBLISHED` (a draft) |
| N16 | GET | `/notices/{id}/reads` | `NOTICE_READS_VIEW` | `page`, `size`, `show` (`ALL`, `READ`, `NOT_READ`, `READ_BEFORE_UPDATE`), `q` (name or flat, 2 to 100) | Page of `NoticeReadRow`, ordered by name | 400; 404; 409 `NOTICE_NOT_PUBLISHED` |

### 3.2 Bodies and answers
```
NoticeForm        { title, category, text, showUntil?, fileIds[0..5], publish: boolean, urgent: boolean, pinned: boolean }
                  urgent and pinned are read only with publish = true (R-8); publish = false saves a draft
NoticeChange      { version, title, category, text, showUntil?, fileIds[0..5] }
NoticeFeedItem    { type: "NOTICE", id, title, category, publishedAt, textStart, urgent, pinned, isNew, pictures, pdfs }
                  textStart = the first 200 characters of the text, line breaks as one space each
NoticeListItem    { id, title, category, state, urgent, pinned, publishedAt?, showUntil?, files, read?: { read, readers } }
                  read is null for a draft and for a caller without NOTICE_READS_VIEW
NoticeDetails     { id, title, category, text, publishedAt?, updatedAt?, urgent, pinned,
                    files: [{ id, kind, sizeBytes, width?, height?, position }],
                    manage?: { version, state, showUntil?, createdBy, createdAt, publishedBy?, changedBy?, changedAt?,
                               withdrawnBy?, withdrawnAt?, withdrawReason?,
                               actions: { change, publish, delete, pin, unpin, withdraw, addFiles, removeFiles } } }
                  manage is null unless the caller has NOTICES_MANAGE; updatedAt = content_changed_at;
                  createdBy and the other "by" fields are { memberId, name } (names from the people module)
NoticeReadSummary { readers, read, readBeforeUpdate, flats, flatsRead }
NoticeReadRow     { memberId, name, flats: [label], relations: [OWNER|TENANT|FAMILY_MEMBER|COMMITTEE], readAt?, beforeLastUpdate }
```
A person who is not a manager never gets `state`, `showUntil`, a version, a name, a reason or a count: these fields exist only inside `manage` and in N3, N10, N15, N16.

### 3.3 Validation (server; the web form has the same rules from `packages/shared/validation/notices.ts`)
| Field | Rule | Error key |
|---|---|---|
| `title` | After `TextRules.strip`: 3 to 120 characters (`TextRules.length`, code points); `TextRules.isSafe(text, false)` (no control or format character, no line break) | `validation.required`, `validation.size`, `validation.text` |
| `text` | `TextRules.lines` (CR LF, CR → LF), then strip: 3 to 5,000 characters; `isSafe(text, true)` | same |
| `category` | One of the 9 codes of BR-7 | `validation.required`, `validation.invalid` |
| `showUntil` | Today (IST) to today + 365; checked when set or changed, and always at publishing (R-9) | `validation.dateRange` |
| `fileIds` | `@Size(max = 5)` (by the guard, before everything), no empty element, no id twice; each id by `FileStorageService.attach` | `validation.size`, `validation.invalid`, `validation.duplicate`; `FILE_NOT_FOUND` |
| `reason` (withdraw) | strip: 5 to 200 characters; `isSafe(text, false)` | `validation.size`, `validation.text` |
| `q` | strip: 2 to 100 characters | `validation.size` |
| `version` | required | `validation.required` |
| `Idempotency-Key` | `RequestKeys.parse` | field `idempotencyKey` |
The stored title and text are the stripped values; nothing else is changed (AC-2.4: `<script>`, `**bold**`, `=1+1` stay as typed). All field errors of a form come in one answer (AC-2.3); only a list above its size is answered alone and at once (AC-13.5).

### 3.4 New error codes (texts in `messages*.properties` and shared `errors.*`, three languages)
| Code | Status | Text (en) |
|---|---|---|
| `NOTICES_NOT_LINKED` | 403 | Notices appear here once the committee has linked you to your flat. |
| `NOTICE_ALREADY_PUBLISHED` | 409 | This notice is already published. |
| `NOTICE_ALREADY_SAVED` | 409 | This form was already saved with other values. Please open the notice again. |
| `NOTICE_WITHDRAWN` | 409 | A withdrawn notice cannot be changed. Write a new notice. |
| `NOTICE_NOT_DRAFT` | 409 | Only a draft can be deleted. |
| `NOTICE_NOT_PUBLISHED` | 409 | This notice is not published yet. |
| `NOTICE_NOT_LIVE` | 409 | Only a notice that residents can see can be pinned. |
| `NOTICE_PIN_LIMIT` | 409 | At most 3 notices can be pinned. Unpin one first. |
| `NOTICE_URGENT_LIMIT` | 409 | At most 3 Urgent notices in 24 hours. The next one is possible after {retryAt}. |
`CONCURRENT_MODIFICATION` on a notice path is shown by both apps as "This notice was changed by someone else. Please open it again." (`notices.changedBySomeoneElse`).

---

## 4. Data model
Draft: `design-sql/V23__notices.sql` (copy unchanged into `backend/src/main/resources/db/migration/`; applied on PostgreSQL 16.16 after V1 to V22, 32 constraint cases tried, 0.3).

| Table | Column | Type | Constraints | Notes |
|---|---|---|---|---|
| `notice` | standard block | | `ck_notice_deleted_pair`, `ck_notice_only_draft_deleted` | Only a draft is ever soft-deleted (AC-2.6) |
| | `title` | `varchar(120)` | NOT NULL, 3 to 120 characters, no line break | |
| | `category` | `varchar(30)` | NOT NULL, one of 9 | `NoticeCategory` enum (BR-7, Q4: a fixed list; own categories per society would be a table) |
| | `body` | `text` | NOT NULL, 3 to 5,000 characters, no CR | The text. Never HTML |
| | `status` | `varchar(20)` | `DRAFT`, `PUBLISHED`, `WITHDRAWN` | Expired is worked out (D-5) |
| | `urgent` | `boolean` | not on a draft | Fixed at publishing |
| | `show_until` | `date` | NULL allowed | Last live day, IST |
| | `pinned_at` | `timestamptz` | only with `PUBLISHED` | |
| | `created_by_member_id` | `uuid` | NOT NULL, FK | |
| | `changed_by_member_id`, `changed_at` | | both or none | Last save by a manager (not a pin) |
| | `content_changed_at` | `timestamptz` | not before `published_at` | "Updated" (AC-6.2) |
| | `published_by_member_id`, `published_at` | | both, exactly when not a draft | |
| | `withdrawn_by_member_id`, `withdrawn_at`, `withdraw_reason` | `varchar(200)` | all three, exactly when `WITHDRAWN`; reason `IS NOT NULL` and 5 to 200 | |
| | `request_key`, `request_hash` | `uuid`, `varchar(64)` | unique `(society_id, request_key)` | AC-2.7 |
| `notice_read` | standard block | | never soft-deleted | |
| | `notice_id`, `member_id` | `uuid` | FKs with `society_id`; unique `(society_id, notice_id, member_id)` | One receipt per person and notice |
| | `first_read_at` | `timestamptz` | NOT NULL | Never changed |
| | `last_read_at` | `timestamptz` | `>= first_read_at` | Moved forward only after a content change |

- **Indexes:** `ux_notice_request`; `ix_notice_feed (society_id, published_at DESC, id) WHERE status = 'PUBLISHED' AND deleted_at IS NULL`; `ix_notice_urgent (society_id, published_at) WHERE urgent`; `ux_notice_read_notice_member`. No index for the text search: 2,000 notices are read in 122 ms (0.3); `pg_trgm` is not needed.
- **Row-level security:** both tables in V23 with `ENABLE ROW LEVEL SECURITY`, policy `society_isolation`, `GRANT SELECT, INSERT, UPDATE` to `${approle}` (no DELETE), composite foreign keys, `UNIQUE (id, society_id)`. Two lines in `RlsInventoryIT.EXPECTED` in the same commit. No new function in `hsp_rls`, no job that crosses societies.
- **Files:** rows of `stored_file` with purpose `NOTICE_FILE`, owner type `NOTICE`. No column on `notice`.
- **"Before the last update"** = `notice_read.last_read_at < notice.content_changed_at`.
- **Size:** a receipt row is about 330 bytes with its index. 2,000 notices read by 6,000 people each would be 12 million rows (about 4 GB); a real society reaches a small part of that. Noted as a risk (11), not solved now (BR-19: nothing is deleted by itself).

---

## 5. Backend components

### 5.1 B-051: lists in requests (`com.hsp.common.web`, `com.hsp.common.validation`) — T-3
**Cause (F-006/SEC-1, confirmed 0.3):** Hibernate Validator compares every new error with the earlier ones, so the time grows with the square of the number of errors. Many errors come from a required-mark on list elements **and** from `@Valid` elements that are empty objects.

1. **`RequestListGuard`** — a `@ControllerAdvice` that implements `RequestBodyAdvice` (`afterBodyRead`, which Spring calls after the JSON is read and before validation). It walks the body object (records and beans of `com.hsp`, by reflection, cached per class):
   - a `Collection` or `Map` component **must** carry `@Size(max = n)`; the build rule refuses a class without it, and at run time a list without it is treated as `n = 200`, never as unlimited;
   - `size > n` → at once `400 VALIDATION_FAILED` with one field error (`<path>`, `validation.size`). Nothing else is checked. 40,000 elements of any kind cost the JSON read only;
   - `n > 200` ("large list"): the elements are checked here, one by one, with the injected `Validator`; after **20** bad elements the guard stops and answers 400 with those errors, each with its usual path (`flats[17].flatId`) and key. A large list must **not** carry `@Valid` on its elements (build rule);
   - `n <= 200`: nothing more; Bean Validation cascades as before (at most 200 elements).
2. **`@NoNullElements`** — a list-level constraint with one error at the list (`validation.invalid`), whatever the number of empty elements. It replaces every element `@NotNull` / `@NotBlank` / `@NotEmpty`.
3. **The requests** (all in one commit; each keeps its paths and keys for honest mistakes):

| Request | Today | After |
|---|---|---|
| `OneTimeChargeForm.flatIds` | `List<@NotNull UUID>`, no size | `@Size(max = 5000) @NoNullElements List<UUID>`; `OneTimeChargeRules` keeps its own checks; `hash()` must accept an empty id (F-006/SEC-1 note) |
| `MyNotificationSettingsUpdate.preferences` | max 100, `@Valid @NotNull` | `@NoNullElements`, `@Valid` stays (100) |
| `HeadFlatsUpdate.flats` | max 5,000, `@Valid @NotNull` | `@NoNullElements`, **no `@Valid`** (large list: the guard checks the elements) |
| `ConfirmLinksRequest.items` | max 200, `@Valid @NotNull` | `@NoNullElements`, `@Valid` stays (200) |
| `TransferRequest.newOwners`, `TenancyRequest.tenants` | max 10, `@Valid @NotNull` | `@NoNullElements`, `@Valid` stays |
| `OpeningBalancesUpdate.rows` (**seventh, R-2**) | max 5,000, `@Valid` | `@NoNullElements`, **no `@Valid`** (large list) |
| `ExpenseForm` / `ExpenseChange.fileIds` | no size at the field (checked in `FileStorageService.attach`), 16 KB body | `@Size(max = 5)` added so that the build rule holds; behaviour unchanged |
4. **Build rule `RequestListRulesTest`** (backend test, reflection over every `@RequestBody` parameter type of every controller and the types reachable from it): every `Collection` / `Map` has `@Size(max)`; no type-use annotation `NotNull`, `NotBlank` or `NotEmpty` on an element; a list with `max > 200` has no `@Valid` on its elements. The dev notes list the classes it visited (AC-1.12).
5. **No `RequestBodyLimit` for the old paths.** A valid `HeadFlatsUpdate` is about 200 KB, a valid one-time charge for 2,000 flats about 80 KB; a body limit would either refuse honest requests or stop nothing (trap 5). The general body limit stays with B-004 (SEC-31).
6. **Tests:** `HeavyListRequestIT` (one test per request: 40,000 `null` and 40,000 `{}` where the elements are objects → 400 or 413 within 1 s, nothing saved; AC-1.9 one empty element among valid ones → the field error at the list; AC-1.10 the largest valid list accepted: 5,000 head flats, 2,000 flats in a one-time charge); `RequestListGuardTest`; `OneTimeSecurityTesterIT` turned round (AC-1.11).

### 5.2 B-056: picture budget, scans and time (`com.hsp.common.storage.internal`) — T-1, T-2
1. **`ImageHeader`** (new, bytes only, never past the end, gives up quietly like `JpegSegments`):
   - JPEG: the frame header (SOF0 to SOF15 except DHT, JPG, DAC) gives precision, height, width and for each component its sampling factors. `samples = Σ ceil(width × h_i / h_max) × ceil(height × v_i / v_max)`. `scans` = the number of byte pairs `FF DA` from the first start of scan to the end of the file (inside picture data `FF` is always followed by `00` or a restart mark, so the count is never below the real number). No frame header, more than one, or components other than 1 or 3 → `UNREADABLE`.
   - PNG: `IHDR` gives width, height, bit depth and colour type. `samples = width × height × channels × (bit depth 16 ? 2 : 1)`.
2. **`ImageCleaner.decode`**, before a reader is asked for anything but width and height: `samples > MAX_SAMPLES` (75,000,000) → `FileRefusal(TOO_MANY_PIXELS)`; `scans > MAX_SCANS` (50; a usual progressive JPEG has 10) → `FileRefusal(UNREADABLE)`. Both are constants of the storage component, not of a `FilePolicy`: they protect the server, not a feature. `policy.maxPixels()` and `MAX_SOURCE_SIDE` stay.
3. **Only the last pass:** `param.setSourceProgressivePasses(Math.max(0, scans - 1), 1)` for a JPEG. The picture is the same and the time no longer grows with the number of scans (0.3: 1.69 s → 0.22 s).
4. **Time limit:** an `IIOReadProgressListener` whose `imageProgress` calls `reader.abort()` when `System.nanoTime()` is past the deadline (`DECODE_LIMIT` = 6 s), and whose `readAborted` sets a flag. After `reader.read` the flag is checked: set → `FileRefusal(UNREADABLE)`. `abort()` from a second thread is not possible with the JDK reader (0.3). With the place wait of 5 s unchanged, a picture leaves its place within 10 s (AC-1.3: drawing and writing at most 16 million pixels take about a second).
5. **`max-concurrent` stays 2.** Worst case per picture: about 150 MB outside the heap (2 bytes per sample) and about 50 MB inside it. Tried with the JDK alone: 222 MB for one, 429 MB for two, whole JVM (0.3).
6. **AC-1.4, measured by the developer (T-2), by hand, written into the dev notes:** build the jar into a copy; run it in a container of the Java image the README names with `-Xmx` as the README says and a memory limit of exactly heap + the README figure; own PostgreSQL and storage containers on own ports (never the product owner's 8080, 3000, 5432, 9000, 1025, 8025); read `/sys/fs/cgroup/memory.peak` at rest; upload `max-concurrent` pictures of 75 million samples at the same moment (4:2:0 7,071 × 7,071 progressive from `TestPhotos`, and a 4:4:4 5,000 × 5,000); read `memory.peak` again; the container must still run. Then the **same four places** get the measured figures (AC-1.7): ADR-017 amendment (the line "Measured on the server"), README "File storage", the comment in `application.yml`, the comment in `ImageCleaner`. If the figure is above 300 MB for two, the default of `max-concurrent` becomes 1 in the same commit and the four places say so.
7. **Tests (AC-1.6, each fails on the code before the fix):** `TestPhotos.fullDetailHuge()` (progressive, 4:4:4, about 50 megapixels, under 1 KB, as F-007/SEC-1) and `TestPhotos.manyScans(1000)` (about 10 KB); `ImageCleanerTest`: both refused within 1 s; on Linux the test also reads `VmHWM` from `/proc/self/status` before and after and asserts less than 50 MB more (AC-1.1; skipped on other systems, the CI machine is Linux); `ImageHeaderTest` (sampling factors, 16-bit PNG, a thumbnail before the first scan, cut-off files); the pictures of AC-1.5 accepted, upright, without metadata; a slow picture ends by the listener (a test reader clock); every F-007 file test unchanged.

### 5.3 Module `com.hsp.notice`
```
controller  NoticeController (N1, N2, N4 to N10) · AllNoticesController (N3) · NoticeFileController (N11 to N14)
            NoticeReadController (N15, N16) · NoticeRequestLimits (RequestBodyLimit 64 KB for /api/v1/notices and /api/v1/notices/**)
dto         NoticeForm · NoticeChange · NoticePublishRequest · NoticeVersionRequest · NoticeWithdrawRequest · NoticeFeedItem
            NoticeListItem · NoticeDetails (+ ManageView, Actions, FileView, PersonRef) · UploadedNoticeFile · NoticeAudience
            NoticeReadSummary · NoticeReadRow · the page records
entity      Notice · NoticeStatus (DRAFT, PUBLISHED, WITHDRAWN) · NoticeState (+ EXPIRED) · NoticeCategory (9) · NoticeRead
repository  NoticeRepository (LIVE fragment, feed, list, counts) · NoticeReadRepository
service     NoticeRules · NoticeLock · NoticeVisibility · NoticeReaders · NoticeCommandService · NoticeQueryService
            NoticeReadService · NoticeFiles · NoticeAudit · NoticeViews
            NoticeNotificationTypes · NoticeNotifications · NoticeNotificationAudience · NoticeSourceAccess (also the gate)
```
| Class | Responsibility |
|---|---|
| `NoticeRules` | Static. `clean(form)` → stripped title and text or the list of field errors (3.3); `reason(text)`; `search(q)`. Uses only `TextRules`. The cases come from `packages/shared/test-fixtures/notice-rules.json`, the same file the TypeScript test reads |
| `NoticeLock` | `acquire()` = `AdvisoryLock.lock("notice:" + SocietyContext.require())`; first statement of every write (D-6) |
| `NoticeVisibility` | **The one rule (C-1).** `Access reader(CurrentUser)`: `MANAGER` when `NOTICES_MANAGE`; `READER` when `NOTICES_VIEW` and (`NOTICES_VIEW_WITHOUT_FLAT` or `FlatRecipients.currentFlatIds(member)` is not empty); else `403 NOTICES_NOT_LINKED`. `Notice find(CurrentUser, id)`: `reader`, then the notice (not deleted); a `READER` gets it only when `stateOn(today) == PUBLISHED`, else `NotFoundException`. `boolean maySee(UUID memberId, Notice)` for "Open" (member facts from `NotificationContacts.contacts`, permissions from `RolePermissions.of(roles)`, the same two conditions). `static boolean isReader(Set<Permission>, boolean hasFlat)` is shared with `NoticeReaders`. The caller's permissions are the ones read from the database for this request (ADR-006), so a lost role or an ended link counts from the next request (AC-10.3, AC-10.10) |
| `NoticeReaders` | The readers of the society now, for many people at once (D-10): `all()` → `Reader(memberId, name, roles, flats)`, `among(memberIds)`, `count()`. Active members only. Relations of a row: the resident roles of a person with a flat, plus `COMMITTEE` for a committee role |
| `NoticeCommandService` | `create`, `change`, `publish`, `delete`, `pin`, `unpin`, `withdraw`, `removeFile`. Each: `@Transactional`; `NoticeLock.acquire()`; `CallerCheck.requireStillAllowed(caller, NOTICES_MANAGE)`; load; state and version checks; `NoticeRules`; save; `NoticeFiles.attach`; `NoticeAudit`; for a publish `NoticeNotifications.published`. All or nothing (BR-21). No storage call inside |
| `NoticeQueryService` | `feed` (N1), `all` (N3), `open` (N2: `NoticeVisibility.find`, then for a live notice `NoticeReadService.record` and `NotificationReadState.markRead`, in one write transaction), `audience` (N10) |
| `NoticeReadService` | `record(notice, memberId, now)`: read the row; missing → `AdvisoryLock.lock("notice-read:" + notice + ":" + member)`, read again, insert (two devices at once: one row, the earlier time, AC-11.8); present and `content_changed_at` after `last_read_at` → move `last_read_at`; else nothing (a repeat opening writes nothing). `summary`, `list` (D-10), `readCounts(noticeIds)` for N3. Never logs a member |
| `NoticeFiles` | `FILES = FilePolicy.of("NOTICE_FILE").kinds(JPEG, PNG, PDF).maxBytes(5 MB).maxPerOwner(5).maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20)`; `OWNER_TYPE = "NOTICE"`. `upload`, `discard` (no transaction); `attach` (in the save); `of`, `counts`; `download(caller, noticeId, fileId)` = `NoticeVisibility.find(caller, noticeId)` then `storage.read(owner(noticeId), fileId)`: the storage checks that the file is attached to **this** notice, so an expense bill id or a file of another notice is "not found" (AC-10.8) |
| `NoticeAudit` | BR-18 (7.4) |
| `NoticeNotificationTypes` | `@Configuration`: Category bean `NotificationCategory.of("NOTICES", false, true, all six roles)` (not relation-bound, trap 3); types `NOTICE_PUBLISHED` (`IN_APP`, `PUSH`, placeholder `title`) and `NOTICE_URGENT` (the same, `.priority(Priority.URGENT)`); `SOURCE_KIND = "NOTICE"` |
| `NoticeNotifications` | `published(notice, caller)`: `NotificationService.request(NotificationRequest.of(type).key("notice:" + id).source(Source.of("NOTICE", id)).recipients(RecipientRule.societyRoles(Role.values())).value("title", Value.text(title)).requestedBy(caller.memberId()).build())`. No flat, no priority, no `notBefore` (C-3). One row in the publish transaction; the Recipients are found by the worker after the commit (AC-4.9) |
| `NoticeNotificationAudience` | `NotificationAudience` for the two types: keeps the candidates that `NoticeReaders.among` returns, minus `notice.publishedByMemberId` (D-1) |
| `NoticeSourceAccess` | `NotificationSourceAccess` for `NOTICE`: `available(member, source)` = the notice exists and `NoticeVisibility.maySee(member, notice)` (AC-6.6, AC-12.4). Also `NotificationSourceGate`: `closed("NOTICE", ids)` = the ids that are not live now (withdrawn, expired, deleted, unknown) (AC-12.8) |

**Rules of the writes**
| Action | Allowed when | What happens |
|---|---|---|
| create | — | Same `request_key` and hash → the existing notice; other hash → `NOTICE_ALREADY_SAVED`. Status `DRAFT`; with `publish` the steps of publish (and pin) in the same transaction, else nothing of it is saved |
| change | state `DRAFT`, `PUBLISHED`, `EXPIRED`; version matches | Title, category, text, "Show until", files. `changed_by/at` set. Published or Expired and title, text or files differ → `content_changed_at = now`. An Expired notice whose new day makes it live → `pinned_at = NULL` (D-5). No message, receipts untouched |
| publish | status `DRAFT` (else `NOTICE_ALREADY_PUBLISHED`, checked before the version) | `NoticeRules` again with today's date (AC-4.3); `urgent` → at most 3 with `urgent` and `published_at > now − 24 h` (else `NOTICE_URGENT_LIMIT`, `retryAt` = the third newest + 24 h); `PUBLISHED`, `published_by/at`; audit with the number of readers (`NoticeReaders.count()`, a read); one notification request |
| delete | status `DRAFT` | Soft delete; `attach(FILES, owner, [], member)` removes its files (purged within 24 hours by `FilePurgeJob`) |
| pin | state `PUBLISHED`, not pinned | Fewer than 3 live pinned notices (else `NOTICE_PIN_LIMIT`); `pinned_at = now`. `changed_*`, `content_changed_at` untouched (AC-5.4) |
| unpin | pinned | `pinned_at = NULL` |
| withdraw | state `PUBLISHED` or `EXPIRED` | Reason by `NoticeRules.reason`; `WITHDRAWN`, who, when, reason; `pinned_at = NULL` |
| remove file | any status, the file is attached to this notice | `attach` with the other ids; Published or Expired → `content_changed_at = now`; audit `NOTICE_FILE_REMOVED` |
Adding files: through `change`, so never on a Withdrawn notice (AC-3.7).

**Queries (JPQL in `NoticeRepository`, no native SQL):** feed = `LIVE` + filters, `left join NoticeRead r on r.noticeId = n.id and r.memberId = :me` for `isNew`, `order by case when n.pinnedAt is null then 1 else 0 end, n.pinnedAt desc, n.publishedAt desc, n.id`; "Unread only" = `r.id is null`; search = `lower(n.title) like :p escape '\' or lower(n.body) like :p escape '\'` with `SearchText.contains`. All notices: the state filter as a status and a day condition; order `coalesce(n.publishedAt, n.updatedAt)`.

### 5.4 Logging
`Notice.toString()` and `NoticeRead.toString()` print the id only. No log line of the module takes a title, a text, a reason, a file id with a name, or a member of a receipt (AC-13.4, AC-11.10). `NoticeLogIT` publishes, opens, changes and withdraws a notice with marker words in title, text and reason and a named reader, and asserts that the captured log holds none of them.

### 5.5 Build rules (ArchUnit / tests)
- Only `com.hsp.notice.service.NoticeVisibility`, `NoticeReaders`, `NoticeCommandService` and `Notice` itself call `Notice.getStatus()`, `getShowUntil()` or `stateOn`; the controllers and the other services never decide visibility (C-1).
- `RequestListRulesTest` (5.1). The existing rules of ADR-017 (`internal`, SDK, `javax.imageio`) and ADR-007 (no direct SQL, `@PreAuthorize` on every endpoint) hold unchanged; no new entry in `DIRECT_SQL_ALLOWED` or `SOCIETY_CONTEXT_ALLOWED`.

### 5.6 The text is never HTML (C-4)
Server: stored and returned as a JSON string; no template engine, no e-mail (Q15). Web and phone: `NoticeText` only. A source test in each app (`noHtmlInNotices.test.ts`, like `noOtherStorage.test.ts`) fails when a file under `components/notices` contains `dangerouslySetInnerHTML`, `innerHTML`, `WebView`, `Linking`, `dataDetectorType`, `marked`, `markdown` or `DOMPurify`. The web root layout sets `formatDetection: { telephone: false, email: false, address: false }` so that a phone browser does not turn typed text into links (AC-9.2).

---

## 6. Front-end (web + mobile)

### 6.1 B-058: "Save" after a failed or refused upload (`web/src/components/files`) — T-4
`useFileUploads` today returns `fileIds` without the items that failed, so "Save" goes on without them (trap 6). Change, in the shared hook only:
- new `notUploaded: boolean` (an item has a `problem`) and `confirmSave(): boolean`. `confirmSave` returns `false` while `busy` or `notUploaded`; when it is `false` because of a problem it sets `saveRefused`, and `FileUploadList` then shows **at each such item** "This file was not uploaded. Remove it or choose it again." (`files.notUploaded`, en / hi / mr) with `role="alert"`. Removing the item or choosing files again (the hook already drops earlier refusals on a new choice) clears it.
- every form calls `if (!uploads.confirmSave()) return;` as the first line of its submit, before its own validation result is sent. `ExpenseFormScreen` now, `NoticeFormScreen` in T-20. The form values are untouched (no reset, no navigation).
- `busy` keeps "Save" disabled as today (AC-1.15).
- Tests: `useFileUploads.test.ts` (failed, refused, too many, storage down, removed, chosen again), `ExpenseFormScreen.test.tsx`, and the last step of the first test in `web/e2e/expenses-tester.spec.ts` turned round: with the storage stopped, "Save" saves no expense (AC-1.17). Mobile has no upload form.

### 6.2 Shared (`packages/shared`) — T-6, T-14
| File | Content |
|---|---|
| `validation/text.ts` | `stripSpaces(text)` (removes at both ends the code points of `test-fixtures/text-spaces.json`: U+0009 to U+000D, U+0020, U+0085, U+00A0, U+1680, U+2000 to U+200A, U+2028, U+2029, U+202F, U+205F, U+3000; an explicit list, not a regular-expression class, so that Java, the browser and the phone engine agree), `textLength(text)` (`Array.from(text).length`), `normaliseLineBreaks(text)`. The Java twins are `TextRules.strip`, `.length`, `.lines`; `TextRulesTest` and `text.test.ts` read the same fixture |
| `validation/notices.ts` | `NOTICE_LIMITS` (3, 120, 5,000, reason 5 to 200, search 2 to 100, 5 files, 365 days), `NOTICE_FILE_LIMITS: FileLimits` (JPEG, PNG, PDF; 5 MB; 5; 2,000 px), `noticeFormSchema(today)`, `withdrawReasonSchema`, `noticeSearchSchema`. Cases from `test-fixtures/notice-rules.json`, shared with `NoticeRulesTest` (an emoji title of 3, 120 and 121 astral characters, a title and a reason padded with U+00A0, U+2003 and U+3000, CR LF in the text, `<script>` kept) |
| `api/notices.ts`, `api/hooks/notices.ts` | The calls of 3.1 through the generated client; `useNoticeFeed`, `useNotice`, `useAllNotices`, `useNoticeAudience`, `useNoticeReadSummary`, `useNoticeReads`, the mutations (each invalidates the feed, the list, the notice and the inbox count); `uploadNoticeFile` with the existing `multipart` helper; `downloadNoticeFile` |
| `format/notices.ts` | `noticeStateKey`, `noticeMarks(item)`, `noticeFileCounts(pictures, pdfs)`, `readLine(summary)`, `notificationTarget` gets `case 'NOTICE': return '/notices/' + id` |
| `constants` | `NOTICE_CATEGORIES` (9 codes, order of BR-7) |
| `auth/menu.ts` | `{ labelKey: 'menu.notices', path: '/notices', permission: 'NOTICES_VIEW' }` after "Home". "All notices" and "New notice" are buttons on S-50 behind `NOTICES_MANAGE`, not menu items |
| `i18n/locales/{en,hi,mr}.json` | `notices.*`, `noticeCategory.*`, `noticeState.*`, `notificationType.NOTICE_PUBLISHED`, `.NOTICE_URGENT`, `notificationCategory.NOTICES`, `deliveryReason.SOURCE_CLOSED`, `errors.NOTICE_*`, `errors.NOTICES_NOT_LINKED`, `files.notUploaded`, `menu.notices`. Hindi and Marathi in the same commit (Q20); the existing key and placeholder parity tests cover them |

### 6.3 Web (`web/src`)
| Route | Screen (`components/notices/`) | Built from | Notes |
|---|---|---|---|
| `/notices` | `NoticesFeedScreen` (S-50) | `ListPage`, `FilterBar` (`SelectFilter` category, a tick "Unread only", `SearchFilter`), `useListState`, `FeedList` → `NoticeFeedCard` by `type` | Marks as words (`NoticeMarks`: Urgent, Pinned, New). States: "No notices yet", no match, "Try again"; `NOTICES_NOT_LINKED` → the sentence of AC-10.4 instead of the list. Buttons "All notices", "New notice" inside `RequirePermission NOTICES_MANAGE` |
| `/notices/[id]` | `NoticeScreen` (S-51) | `NoticeText`, `NoticeMarks`, `NoticeFilesList` (`AuthImage` for pictures with the text "Picture n of the notice", a "Download" button at every file, the PDF line of AC-9.6), `DetailsList` for the history, `NoticeReadLine`, `ConfirmDialog`, `CancelBillsDialog` for "Withdraw" (`reasonSchema = withdrawReasonSchema`) | "From the committee of <society>" from `me`; the line of AC-9.5 always; the block "managers only" only when `manage` is not null; actions from `manage.actions`. 404 → "This is no longer available" (AC-6.6) |
| `/notices/all` | `AllNoticesScreen` (S-52) | `ListPage` + `DataTable` (columns title with marks, category, state, published, show until, files, read; `hideOnSmall` / `stackOnSmall`), filters status and category, search, sort | `RequirePermission NOTICES_MANAGE` |
| `/notices/new`, `/notices/[id]/edit` | `NoticeFormScreen` (S-53) | `FormField`, `TextField`, `NativeSelect`, `TextAreaField` with the counter "58 / 5,000" (`textLength`), `DateField min={todayIst()}`, `FileUpload multiple` + `useFileUploads` + `FileUploadList`, `FormAlert`, `PublishDialog` (`ConfirmDialog` with the text of AC-4.1 or AC-4.5 from `useNoticeAudience`) | One `Idempotency-Key` (`newRequestKey()`) per opened form. "Pin to the top" and "Publish as Urgent" are shown only for a new notice or a draft (R-8). The line of AC-2.1 always, the line of AC-3.10 when a PDF is in the list. `confirmSave()` first (AC-3.8) |
| `/notices/[id]/reads` | `NoticeReadsScreen` (S-54) | `ListPage`, `DataTable`, `SelectFilter` (All, Read, Not read, Read before the last update), `SearchFilter`, `NoticeReadLine` | `RequirePermission NOTICE_READS_VIEW`. No mobile number, no e-mail column |
- `NoticeText`: `<p className="whitespace-pre-wrap [overflow-wrap:anywhere]">{text}</p>`; the title the same without `pre-wrap`. Nothing else renders a title or a text (5.6).
- Pictures are `data:` addresses built by `AuthImage`; `web/src/proxy.ts` and `next.config.ts` are **not** changed (AC-13.8; the E2E test compares the `Content-Security-Policy` header of `/notices` with the one of `/expenses`).
- After a login the web returns to `?next=` as today (AC-9.10).

### 6.4 Mobile (`mobile`)
| Route | Screen (`src/components/notices/`) | Built from |
|---|---|---|
| `(app)/notices/index.tsx` | `NoticesFeedScreen` (S-50) | `ListScreen`, `ChoiceFilter` (category, unread), the search box of `ListScreen`, `NoticeFeedCard` by `type` |
| `(app)/notices/[id].tsx` | `NoticeScreen` (S-51) | `NoticeText` (`<Text selectable>`), `NoticeMarks`, `AuthImage` (tap → full screen, enlarge; exists), `DownloadButton` + `saveOrShareFile` for every file (a PDF goes through the share sheet, the copy is deleted afterwards, B-041), the lines of AC-9.5 and AC-9.6, for managers the read line and the history. **No action buttons** (Q17) |
| `(app)/notices/all.tsx` | `AllNoticesScreen` (S-52) | `ListScreen`, `ChoiceFilter` (status, category); opened from a button on the feed behind `NOTICES_MANAGE` |
- Push tap (R-6): `pushTarget` returns `/notifications/<id>?open=1`; `InboxItemScreen` with `open=1` calls `router.replace(notificationTarget(item.source))` once when the target is not null, else it stays on the item (which then says "This is no longer available"). The developer checks that the stored push target survives the login (F-010 behaviour) and adds the Jest case.
- Tests are Jest with stand-ins only; DC-13 stays open with B-007 and is never reported as passed.

---

## 7. Security design

### 7.1 Permissions (`Permission`, `RolePermissions`; the apps read `me.permissions`)
| Permission | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| `NOTICES_VIEW` | yes | yes | yes | yes | yes | yes |
| `NOTICES_VIEW_WITHOUT_FLAT` | yes | yes | yes | — | — | — |
| `NOTICES_MANAGE` | yes | — | yes | — | — | — |
| `NOTICE_READS_VIEW` | yes | — | yes | — | — | — |

### 7.2 Endpoints and data
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| N1 feed | Readers | Society by row-level security and `@TenantId`; `LIVE` fragment; a manager sees live notices only here too (AC-8.3). `isNew` and "Unread only" from the caller's own receipts |
| N2 details | Readers: live notices. Managers: every status | `NoticeVisibility.find` at every request. `manage` only with `NOTICES_MANAGE`. The receipt is written for `caller.memberId()`, never for an id from the request |
| N13 file | The same as N2 for that notice | `NoticeVisibility.find(caller, noticeId)` first, then `FileStorageService.read(OwnerRef("NOTICE", noticeId), fileId)`: the file must be attached to this notice now. Removed file, other notice, expense bill, other society: 404. No address without a login, no pre-signed address (ADR-017) |
| N3 all notices, N4 to N10, N14 | `NOTICES_MANAGE` | `@PreAuthorize`, then `CallerCheck.requireStillAllowed` inside the write after the lock (AC-4.8). No reader condition is needed: a manager is a reader by `NOTICES_VIEW_WITHOUT_FLAT` in today's table, and N3 to N10 ask for `NOTICES_MANAGE` only |
| N11, N12 upload, discard | `NOTICES_MANAGE` | The storage ties a pending file to uploader, society and purpose; limits 20 unattached, 60 an hour (ADR-017). Residents: 403, nothing stored (AC-3.5) |
| N15, N16 read receipts | `NOTICE_READS_VIEW` | Rows are built from the readers of this society now; no mobile number, no e-mail. No other endpoint returns a count or a name of readers (AC-11.6) |
| Inbox "Open", push | The Recipient | `NoticeSourceAccess.available` = `NoticeVisibility.maySee`; `NotificationSourceGate.closed` before a send |
| Not logged in | — | 401 everywhere (default-deny, ADR-006) |
| Other society | — | 404 or only own data; `NoticeIsolationIT` also as `hsp_app` bound to society A: no row of B in `notice`, `notice_read` |

### 7.3 Other rules
- **Input:** the body of every notice path is at most 64 KB (`RequestBodyLimit`; a text of 5,000 astral characters written as JSON escapes is about 60 KB, 5,000 Devanagari characters about 15 KB). Lists by 5.1. Title and text are data: JPQL parameters, JSON strings, text nodes; never SQL, HTML, a header or a file name.
- **Mass assignment:** `status`, `urgent` after publishing, `pinned_at`, every "by" and "at", `society_id` and `request_hash` are set by the server. `NoticeChange` has no `urgent`, `pinned` or `status`.
- **Sensitive data:** read receipts are personal data: managers only, not in logs, messages, audit rows or exports (AC-11.10); residents are told (AC-9.5). Residents get no author name (AC-9.3): `createdBy` and the others exist only inside `manage`.
- **Rate limits:** uploads (ADR-017: 20 unattached, 60 an hour per person); Urgent notices 3 per society in 24 hours; pushes by F-010. Reading has no limit of its own (paged, 100 at most).
- **Files:** kind by content; pictures re-encoded; the limits of 5.2; PDFs stored as they came, download only, with the warnings (D-4). The user's file name is never read (ADR-017 rule 5).
- **Messages:** the title only, as a `Value.text` that F-010 cleans; never the text, a file or an address (AC-12.7).

### 7.4 Audit (`AuditLog.record`; no title, text or file name; the withdraw reason is the only free text, cleaned with `TextRules.replaceUnsafe`)
| Action | Details |
|---|---|
| `NOTICE_CREATED` | notice id, category, files |
| `NOTICE_DRAFT_DELETED` | notice id, files removed |
| `NOTICE_PUBLISHED` | notice id, urgent, files, readers |
| `NOTICE_CHANGED` | notice id, fields (`title`, `text`, `category`, `showUntil`, `files`), filesAdded, filesRemoved |
| `NOTICE_PINNED`, `NOTICE_UNPINNED` | notice id |
| `NOTICE_WITHDRAWN` | notice id, reason |
| `NOTICE_FILE_REMOVED` | notice id, kind, position |
Opening a notice or a file writes no audit row (AC-13.3).

### 7.5 For the security tester
**G-1, the re-check of US-1 (after slice 0, on a running server in own containers and ports):** (1) the 178-byte picture of F-007/SEC-1 and the 1,000-scan picture: refused within 1 s, memory growth below 50 MB; (2) `max-concurrent` pictures of 75 million samples at the same moment in a container with exactly the README memory: not stopped; a third waits and gets 503; (3) pictures just under the budget with 50 scans, and 16-bit and interlaced PNGs: done within 10 s; (4) all seven requests of 5.1 with 40,000 `null` and 40,000 `{}`: 400 or 413 within 1 s, also as a Tenant; 200 and 5,000 bad elements inside the limit: bounded (20 errors for the large lists); the largest valid lists still accepted; (5) B-058 in the browser with the storage stopped. Result in `05-security-report.md`, section "G-1"; **slice 4 does not start without PASS**.
**Final run:** the matrix of 10.3 over HTTP; file ids across notices, expenses and societies; a kept file address after withdrawal, the last day (clock) and a removed file; Draft, Expired, Withdrawn by id as each role; `<script>` and friends in title, text, reason and search on web (and read in the phone code); the Urgent limit and the pin limit under 10 parallel requests; two publishes at once; the body limit; read receipts as Treasurer and resident (403) and that no answer of N1, N2 or the inbox holds a count or a name; the logs.

---

## 8. Jobs / notifications / integrations
- **No new job.** Expiry is worked out at each request (D-5). Removed and abandoned files are deleted by the existing `FilePurgeJob` (hourly); messages by the existing `NotificationWorker`.
- **Category** `NOTICES`: not mandatory, push On at the start, shown to all six roles, not relation-bound. It appears in the notification settings of both apps and in the log filter without a change of those screens (AC-12.3).
- **Types** (Channels `IN_APP`, `PUSH`; no e-mail, Q15):

| Type | Priority | Request key | Recipients | Templates (en; hi and mr in the same commit) |
|---|---|---|---|---|
| `NOTICE_PUBLISHED` | Normal | `notice:<id>` | Every reader except the publisher (D-1) | `inApp.title` "New notice: {title}" · `push.title` "New notice" · `push.body` "{title}" · `body` "The committee has published a new notice. Open it to read it." |
| `NOTICE_URGENT` | Urgent | `notice:<id>` | the same | `inApp.title` "Urgent notice: {title}" · `push.title` "Urgent notice" · `push.body` "{title}" · `body` "The committee has published an urgent notice. Open it to read it." |
- One request row in the publish transaction; a notice is published once and has one type, so `(society, type, key)` gives at most one message per person for ever (AC-12.5). Nothing else in F-008 calls `request`.
- Quiet hours, the person's switch, the limit of 10 Normal pushes an hour and "Urgent passes them" are F-010 code (`ChannelPlanner`, `QuietHours`, `PushChecks`), reached only through the type's Priority (C-3).
- A Delivery that still waits when the notice is withdrawn or its last day is over is `SKIPPED SOURCE_CLOSED` at the send (D-3). An Inbox item that exists keeps the title (E-5, trap 9); "Open" then says "This is no longer available".
- The developer checks the Template keys against `TemplateCatalogue` (it refuses to start when a Channel of a type has no English Template).

---

## 9. Task breakdown for developer
**Order: slice 0 → gate G-1 (security tester) → slices 1, 2, 3 → slice 4.** Slices 1 to 3 store no file and **may start before the result of G-1**; **slice 4 (T-19 to T-22) starts only after G-1 says PASS**. Until T-19, `NoticeForm.fileIds` and `NoticeChange.fileIds` exist in the contract with `@Size(max = 0)` and `files` is always empty: no policy, no file endpoint, no call of the storage. One developer run per slice. Commit per task: `F-008: dev — T-n <what>`. Hindi and Marathi texts in the commit that adds the English ones.

| Task | Description | Satisfies (US/AC) | Est. |
|---|---|---|---|
| **Slice 0: carry-over (US-1). First developer run** | | | **3.5 d** |
| T-1 | B-056 code (5.2 points 1 to 4, 7): `ImageHeader`, budget, scan limit, last pass, time limit; `TestPhotos.fullDetailHuge`, `.manyScans`; `ImageHeaderTest`, `ImageCleanerTest`, `FileStorageServiceIT` case; comment in `ImageCleaner` | AC-1.1, 1.2, 1.3, 1.5, 1.6 | 1 d |
| T-2 | B-056 measurement in a container (5.2 point 6) and the same figures in ADR-017 (line "Measured on the server"), README, `application.yml`, `ImageCleaner`; default of `max-concurrent` confirmed or changed | AC-1.4, 1.7 | 0.5 d |
| T-3 | B-051 (5.1): `RequestListGuard`, `@NoNullElements`, the seven requests and the two expense requests, `RequestListRulesTest`, `RequestListGuardTest`, `HeavyListRequestIT`, `OneTimeSecurityTesterIT` turned round; dev notes list the classes checked | AC-1.8 to 1.12; base of AC-13.6 | 1.5 d |
| T-4 | B-058 (6.1): `useFileUploads.confirmSave`, `FileUploadList`, `ExpenseFormScreen`, text `files.notUploaded` × 3, unit tests, `expenses-tester.spec.ts` turned round | AC-1.13 to 1.17 (AC-1.16 notice half in T-20) | 0.5 d |
| **G-1** | **Security tester:** re-check of 7.5 → `05-security-report.md` | AC-1.18 | — |
| **Slice 1: notices on the server, without files** | | | **5.5 d** |
| T-5 | `V23__notices.sql` (copy of `design-sql/`), `Notice`, `NoticeRead`, enums, repositories with `LIVE`; 4 permissions + `RolePermissions`; `RlsInventoryIT` 2 lines; 8 `AuditAction`s; 9 error codes with texts × 3; `ConstraintErrors` entries | AC-13.1; base of US-2 to US-11 | 1 d |
| T-6 | `TextRules.strip` / `.length` / `.lines` + shared twins + `text-spaces.json`; `NoticeRules` + `notice-rules.json` + `validation/notices.ts`; `NoticeRequestLimits` (64 KB) | AC-2.3, 2.4, 6.4 (reason), 13.5; trap 12 | 1 d |
| T-7 | `NoticeLock`, `NoticeCommandService.create / change (draft) / delete`, `Idempotency-Key`, `NoticeAudit`; `AllNoticesController` list with filters, search, sort; `NoticeDraftIT`, `NoticeListIT` | US-2; AC-7.1, 7.2, 7.4 (server), 7.5; AC-13.3 | 1.5 d |
| T-8 | `publish` (also in `create`), Urgent limit, `change` of published and expired, expiry by the clock, `pin`, `unpin`, `withdraw`; `NoticePublishIT`, `NoticePinExpiryIT`, `NoticeChangeWithdrawIT`, `NoticeConcurrencyIT` (two publishes, two pins at the limit, two Urgent at the limit, change against withdraw; 10 rounds each) | US-4 (without the message), US-5, US-6 | 1 d |
| T-9 | `NoticeVisibility`, `NoticeReaders`, feed N1, details N2 with `NoticeReadService.record`, audience N10, manager view and actions; ArchUnit rule 5.5; `NoticeFeedIT`, `NoticeDetailsIT`, `NoticeIsolationIT` | US-8 and US-9 (server); AC-10.1 to 10.7, 10.9, 10.10; AC-7.3; AC-11.7, 11.8 | 1 d |
| **Slice 2: messages and read receipts on the server** | | | **4 d** |
| T-10 | Notification module (2.2): `NotificationSourceGate`, `SourceChecks`, `SOURCE_CLOSED` + labels, `ClaimedDelivery` fields, `NotificationReadState.markRead`; `SourceGateIT`, `InboxSourceReadIT`; every existing notification test unchanged | AC-12.8, AC-9.4 (inbox part); AC-13.9 | 1 d |
| T-11 | `NoticeNotificationTypes`, Templates × 3, `NoticeNotifications`, `NoticeNotificationAudience`, `NoticeSourceAccess` (access and gate), the call in `publish`, `markRead` in `open`; `NoticeNotificationIT` (23:30 IST Urgent sent at once and past a switch Off; Normal Held until 07:00; once per notice; joiner later; several flats; no e-mail) | US-12; AC-4.1 (message), 4.4, 6.6, 9.4 | 1.5 d |
| T-12 | `NoticeReadService.summary`, `.list`, `.readCounts`; N15, N16; "Read by" in N3; `NoticeReadReceiptIT` | US-11 (server); AC-7.1 (read column) | 1 d |
| T-13 | `NoticeVisibilityMatrixIT` (10.3, without the file column), `NoticePermissionMatrixIT` (`AbstractPermissionMatrixIT`), `NoticeTimingIT` (N-1), `NoticeLogIT` | AC-10.11, 13.2, 13.4; AC-4.9, 7.6, 8.9, 11.9, 12.10 | 0.5 d |
| **Slice 3: web and phone, without files** | | | **6 d** |
| T-14 | OpenAPI export and generated client; shared 6.2 (api, hooks, format, constants, menu, `notificationTarget`, i18n × 3) | AC-12.3, 12.4, 13.7; base of the screens | 1 d |
| T-15 | Web S-50 feed and S-51 notice (reader and manager view; pin, unpin, withdraw, delete, publish from the notice); `NoticeText`; `noHtmlInNotices.test.ts`; `formatDetection` | US-8, US-9 (web, without files); AC-5.1 to 5.3, 6.4, 6.6, 7.3, 9.2, 9.3, 9.5, 10.4 | 1.5 d |
| T-16 | Web S-52 all notices and S-53 form (without the files part): draft, change, publish confirmation with the number, Urgent tick and its limit, pin tick, "changed by someone else" | US-2, US-4, US-6, US-7 (web) | 1.5 d |
| T-17 | Web S-54 read receipts and `NoticeReadLine` on S-51 and S-52 | AC-11.1 to 11.6 (web) | 0.5 d |
| T-18 | Mobile S-50, S-51, S-52, read line for managers, push forward (R-6), Jest tests | US-8, US-9 (mobile, without files); AC-7.1, 7.5, 9.10, 11.1 (mobile) | 1.5 d |
| **Slice 4: files. Only after G-1 PASS** | | | **4 d** |
| T-19 | `NoticeFiles`, N11 to N14, `fileIds` up to 5 with `attach` in create and change, files removed with a deleted draft, `removeFile`, counts in feed and list; `NoticeFilesIT` (kinds by content, limits, other uploader, other purpose, other notice, expense bill through a notice address and the reverse, storage down with `FaultyObjectStore`, removed file not readable, purge), the file column of `NoticeVisibilityMatrixIT`, file rows of the permission matrix | US-3 (server); AC-2.6, 5.9, 9.8, 9.9, 10.8, 10.9 | 1.5 d |
| T-20 | Web: files in S-53 (`useFileUploads` with `confirmSave`, PDF warning), pictures and downloads on S-51, "Remove file" with confirmation (also on a withdrawn notice) | AC-1.16, 3.1 to 3.4, 3.7 to 3.11, 9.1, 9.6 | 1 d |
| T-21 | Mobile: pictures (`AuthImage`) and downloads (`DownloadButton`) on S-51, "cannot be shown right now" | AC-9.1, 9.6, 9.7, 9.9 (mobile) | 0.5 d |
| T-22 | Playwright `web/e2e/notices.spec.ts` (publish with a picture and a PDF → resident reads and downloads → read receipt; storage stopped; CSP unchanged); screenshots 390 px and 1280 px in en, hi, mr; `FEATURE_REGISTRY.md`; README (notices need nothing new; "File storage" already done in T-2); `03-dev-notes.md` with the AC table and the list of changed old tests | AC-8.8, 13.7, 13.8, 13.9; N-9 | 1 d |

**Size:** 22 tasks, about 23 developer days. **Cut options if time is short (each needs the Manager):** S-52 on the phone (T-18, a quarter); the filter "Read before the last update" (T-12, T-17).

### 9.1 Traps for the developer
1. **Slice 4 before G-1 PASS is not allowed**, and before T-19 no `FilePolicy`, endpoint or storage call for notices exists (US-1, AC-1.18).
2. `RequestListGuard` must answer with the same problem format as a validation error (`VALIDATION_FAILED`, `fieldErrors` with path and key), or the forms lose their field errors. `OneTimeChargeRules.hash()` reads the ids before the rules run: it must accept an empty id.
3. `HeadFlatsUpdate` and `OpeningBalancesUpdate` lose `@Valid`; their element errors now come from the guard, at most 20. Check that the web forms still show them at the row.
4. `ImageReader.abort()` only from the listener on the decoding thread. After `read` returns, check the flag: an aborted read returns a half picture without an exception.
5. `scans` is counted from the first real start of scan (`JpegSegments.of`), never from the start of the file: a thumbnail in an APP segment has its own.
6. `FileStorageService.upload` and `.read` refuse to run inside a transaction; `NoticeFiles.download` therefore has none: `NoticeVisibility.find` runs in its own read transaction first, then the read.
7. `GET /notices/{id}` is a write transaction (R-3). Keep `NoticeReadService.record` free of writes for a repeat opening, or every page view costs a row lock.
8. The feed for a manager shows live notices only (AC-8.3); the manager's list is N3.
9. `publish` checks the status before the version, so the second of two managers reads "already published", not "changed by someone else" (AC-4.4).
10. `show_until` is compared with `BusinessTime.today(clock)`; inject `Clock` everywhere (AC-5.9 uses `MutableClock`). Never `LocalDate.now()`.
11. Do not put `startsWithLetterOrDigit` on title or text (AC-2.4), and do not `trim()` or `strip()` with the JDK or JavaScript methods: both leave U+00A0 (B-057). Use `TextRules.strip` / `stripSpaces`.
12. Lengths are code points (`TextRules.length`, `textLength`), also for the counter on the form and for `textStart` (cut at 200 code points, never inside a surrogate pair).
13. The audience gets candidates from `SocietyRoles`: people with a resident role and no flat link are among them and must be dropped by `NoticeReaders.among` (trap 11 of the requirements).
14. Do not set `.flat(...)` or `.priority(...)` on the notification request, and do not make the Category relation-bound (trap 3).
15. Inside `com.hsp.notification` change only what 2.2 lists. Both claim queries of `NotificationStore` need the two new columns; `NotificationDispatcher` calls the checks too.
16. In a CHECK write `IS NOT NULL` in words (already so in `design-sql/V23__notices.sql`; keep it when anything is added).
17. Never touch the product owner's servers and containers (8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`), `backend/target` or `web/.next` for the measurement of T-2: build in a copy, own containers, own ports.

### 9.2 Existing code and tests that change on purpose (list them in the dev notes, AC-13.9)
`ImageCleaner`, `JpegSegments` (reused), `TestPhotos`; the seven request records of 5.1, `ExpenseForm`, `ExpenseChange`; `OneTimeSecurityTesterIT` (turned round); `useFileUploads`, `FileUploadList`, `ExpenseFormScreen`, `web/e2e/expenses-tester.spec.ts` (last step of the first test turned round); `NotificationStore` (claim queries), `DeliveryWorker`, `NotificationDispatcher`, `DeliveryReason`, `NotificationReadState`, `InboxService`, `InboxItemRepository`; `Permission`, `RolePermissions`, `AuditAction`, `ErrorCode`, `RlsInventoryIT`; shared `menu.ts`, `notifications.ts` (`notificationTarget`), `text.ts`; mobile `push.ts`, `InboxItemScreen`; README, `application.yml`. No other test is changed, removed or weakened.

---

## 10. Test strategy hints

### 10.1 Unit
`ImageHeaderTest`, `ImageCleanerTest` (both crafted pictures, the ordinary photos of AC-1.5, the time limit); `RequestListGuardTest`, `RequestListRulesTest`; `TextRulesTest` and `text.test.ts` on `text-spaces.json`; `NoticeRulesTest` and `validation/notices.test.ts` on `notice-rules.json` (the same answers on server and client, case by case); `Notice.stateOn` at 23:59:59 and 00:00:00 IST; `NoticeVisibility.isReader` for every permission set; `NoticeReaders` (several flats, committee without a flat, resident role without a flat, deactivated); `useFileUploads.test.ts`; the screen tests of web and mobile (states empty, no match, failed load, not linked, no longer available; no manager block for a reader; marks as words).

### 10.2 Integration (one per endpoint at least; Testcontainers PostgreSQL and SeaweedFS as today)
The classes named in section 9. Must include: all errors at once for a form (AC-2.3); `<script>`, `**bold**`, `=1+1` stored and returned unchanged (AC-2.4); same `Idempotency-Key` twice → one draft, one message; publish twice and two managers at once → one notice published, one request row, the second answer `NOTICE_ALREADY_PUBLISHED`; the fourth pin and the fourth Urgent refused, also with 10 parallel requests; expiry with `MutableClock` at 23:58 and 00:01 IST for the details and, in slice 4, for a file (AC-5.9); a pinned notice that expires no longer counts and is not pinned after it is made live again; change against withdraw; receipts: first time kept, "before the last update", two devices at once, a person who left is in no count, a joiner is "Not read"; messages: the cases of T-11 with `NotificationTestSupport` and `RecordingPushSender`; `SourceGateIT`: a Held push of a withdrawn and of an expired notice is `SKIPPED SOURCE_CLOSED`, a push of a bill is untouched.

### 10.3 The table of AC-10.11 (`NoticeVisibilityMatrixIT`, one parameterised test; 11 kinds of person × 4 states × 6 doors)
Doors: feed (N1), search (N1 with `q`), details (N2), each file (N13, from T-19), the "New" mark, "Open" from the Inbox (`NoticeSourceAccess.available`).

| Person | Draft | Published | Expired | Withdrawn |
|---|---|---|---|---|
| Society Admin, Committee member | Not in feed or search. Details and files: yes. Open: yes | Everywhere: yes | As Draft | As Draft |
| Treasurer; Owner, Tenant, Family member with a current flat link | Not found everywhere; Open: not available | Everywhere: yes | Not found; not available | Not found; not available |
| Owner of two flats who left one | as the row above | yes | — | — |
| Moved out (no current link, no committee role: deactivated by ADR-009) | 401 / 403 on every door | the same | the same | the same |
| Deactivated | 401 / 403 on every door | the same | the same | the same |
| Resident role, not linked yet | 403 `NOTICES_NOT_LINKED` on every door; Open: not available | the same | the same | the same |
| Manager who lost the committee role, still linked | as an Owner | yes | Not found | Not found |
| Other society | 404 on every door | 404 | 404 | 404 |
| Not logged in | 401 | 401 | 401 | 401 |
The test also asserts that a manager's feed and search never show Draft, Expired or Withdrawn (AC-8.3).

### 10.4 Timing (`NoticeTimingIT`, on the CI machine, data loaded with SQL as owner like `MoneyTypesTesterIT`)
2,000 flats and 6,000 readers; 2,000 live notices of 5,000 characters. Feed first page and all-notices first page ≤ 3 s; publish ≤ 3 s; all Inbox items ≤ 60 s after the publish (`NotificationTestSupport.awaitProcessed`); read summary and one page of the list ≤ 3 s with 6,000 receipts. If the Inbox time is above 45 s, report it to the Manager with B-047 instead of raising the limit.

### 10.5 End to end and screens
Playwright `notices.spec.ts`: a Committee member writes a draft, attaches a picture and a PDF, publishes with the confirmation; an Owner sees it in the feed as New, opens it, sees the picture, downloads the PDF, goes back (no longer New); the Committee member sees "Read by 1 of n" and the row; change → "Updated" and "before the last update"; withdraw → the Owner's kept address says "no longer available" and the file address gives 404; a Tenant has no "New notice"; with the storage stopped the text is shown and each file says "This file cannot be shown right now". Screenshots of S-50 to S-54 at 390 px and 1280 px in en, hi and mr with a long Devanagari title. Phone: Jest only; **DC-13 is not run and not reported as passed**.

---

## 11. Risks & decisions (ADRs)
**ADRs:** ADR-017 amendment 2026-12-24 (A: B-056 limits and figures; B: PDFs now reach residents, no content check, what a scan needs). ADR-016 amendment 2026-12-24 (the gate, `SOURCE_CLOSED`, `markRead`; "all readers" without a new rule kind). `ARCHITECTURE.md`: module `notice`, rows "Request lists" and "Text input", "Files" row. No stack change, no new library.

| # | Risk | What is done | Owner |
|---|---|---|---|
| 1 | A PDF is not scanned and reaches every resident (Q7, D-4) | Guards around the file only; warnings; instant removal. **A virus scan should be planned before the first real society** (ADR-017 amendment B says what it needs) | Product owner, Manager |
| 2 | AC-12.10: one request for 6,000 Recipients was never measured; F-010's inbox time has little margin (B-047) | `NoticeTimingIT` in T-13; one request renders three Templates only, so it should be well below the bill run. If not: report, do not raise the limit | Developer, Manager |
| 3 | The memory figures of B-056 come from the JDK alone (0.3), not from the server | T-2 measures the server; G-1 repeats it. If two pictures need more than 300 MB, `max-concurrent` becomes 1 | Developer, Security tester |
| 4 | B-051: the guard changes the errors of two large lists (at most 20, no `@Valid`) and adds `@Size` to `flatIds` of a one-time charge | Tests of AC-1.9 and AC-1.10 per request; the web forms checked (trap 3) | Developer, Tester |
| 5 | The budget refuses a full-detail (4:4:4) picture above 25 megapixels and a 4:2:2 one above 37 megapixels that was accepted before | The web app makes every photo smaller before sending (2,000 px), so a person does not meet it; a phone upload in F-009 must shrink too | Architect of F-009 |
| 6 | `GET /notices/{id}` writes (R-3) | One row at the first opening, nothing at a repeat; documented in the OpenAPI description | — |
| 7 | 20 defaults of the BA and 5 of this design (Q21 to Q25) are applied, not approved | Each is one place in the code (D-9, 0.5); the product owner reviews before the story concerned is built | Product owner |
| 8 | `notice_read` grows with notices × readers (up to 12 million rows at the limits of N-2) | Indexed by notice; no retention (BR-19, Q19). Revisit with the first real society | Manager |
| 9 | The Inbox item of a withdrawn notice keeps its title (E-5, trap 9) | Accepted by the requirements; "Open" says "no longer available" | — |
| 10 | Phone screens and the PDF share path are not tried on a device (B-041, DC-13) | Jest only; DC-13 goes to B-007 | Manager |
| 11 | A space-like character that is not a Unicode white space (U+3164, U+2800) still passes as text | Out of the list on purpose (they are letters or symbols by category); format characters such as U+200B are refused by `TextRules.isSafe` | — |

---

## 12. AC → design mapping (129 rows)
"Screen" names S-50 to S-54; "N" the endpoints of 3.1.

| AC | Task(s) | Endpoint / screen | Test |
|---|---|---|---|
| AC-1.1 | T-1 | every upload (`ImageCleaner`) | `ImageCleanerTest.fullDetailHuge_refusedBeforeDecoding` (time, memory on Linux) |
| AC-1.2 | T-1 | the same | `ImageCleanerTest.manyScans_refused` |
| AC-1.3 | T-1 | the same | `ImageCleanerTest` (time limit, heaviest allowed pictures) |
| AC-1.4 | T-2 | server in a container | Dev notes (measurement); G-1 |
| AC-1.5 | T-1 | the same | `ImageCleanerTest` photos; all F-007 file tests unchanged |
| AC-1.6 | T-1 | — | The two tests above, shown failing on the old code in the dev notes |
| AC-1.7 | T-2 | ADR-017, README, `application.yml`, `ImageCleaner` | Review of the four places |
| AC-1.8 | T-3 | the six requests + `OpeningBalancesUpdate` | `HeavyListRequestIT` (one per request, `null` and `{}`) |
| AC-1.9 | T-3 | the same | `HeavyListRequestIT.oneEmptyElement_*` |
| AC-1.10 | T-3 | the same | `HeavyListRequestIT.largestValidList_*` |
| AC-1.11 | T-3 | — | `OneTimeSecurityTesterIT` turned round |
| AC-1.12 | T-3 | — | `RequestListRulesTest`; list in the dev notes |
| AC-1.13 | T-4 | Expense form (S-46) | `useFileUploads.test.ts`, `ExpenseFormScreen.test.tsx` |
| AC-1.14 | T-4 | the same | the same |
| AC-1.15 | T-4 | the same | the same (unchanged case) |
| AC-1.16 | T-4, T-20 | `useFileUploads`; S-53 | `useFileUploads.test.ts`, `NoticeFormScreen.test.tsx` |
| AC-1.17 | T-4 | Expense form | `expenses-tester.spec.ts` (turned round) |
| AC-1.18 | G-1 | — | `05-security-report.md` section G-1 |
| AC-2.1 | T-16 | S-53 | `NoticeFormScreen.test.tsx` |
| AC-2.2 | T-7, T-16 | N4; S-53 | `NoticeDraftIT` |
| AC-2.3 | T-6, T-7 | N4, N5 | `NoticeRulesTest`, `NoticeDraftIT.allErrorsAtOnce` |
| AC-2.4 | T-6, T-7 | N4, N2 | `NoticeDraftIT.storedAsTyped` |
| AC-2.5 | T-7, T-16 | N5; S-53 | `NoticeDraftIT.anotherManager`, `.staleVersion` |
| AC-2.6 | T-7, T-19 | N7 | `NoticeDraftIT.delete`; `NoticeFilesIT.deletedDraftLosesFiles` |
| AC-2.7 | T-7 | N4 | `NoticeDraftIT.sameKeyTwice` |
| AC-2.8 | T-5, T-7 | N4; S-50 | `NoticePermissionMatrixIT`; screen tests |
| AC-3.1 | T-19, T-20 | N11; S-53 | `NoticeFilesIT`, `NoticeFormScreen.test.tsx` |
| AC-3.2 | T-19 | N11, N4, N5 | `NoticeFilesIT.refusedByContent`, `.sixthFile` |
| AC-3.3 | T-20 | S-53 (`shrinkImage`) | `NoticeFormScreen.test.tsx` |
| AC-3.4 | T-19 | N11, N13 | `NoticeFilesIT.noMetadataNoName` |
| AC-3.5 | T-19 | N11 | `NoticePermissionMatrixIT` |
| AC-3.6 | T-19 | N4, N5 | `NoticeFilesIT.foreignFileId_*` (4 cases) |
| AC-3.7 | T-19, T-20 | N5, N14; S-51, S-53 | `NoticeFilesIT.removedFile_*`, `.noFileOnWithdrawn` |
| AC-3.8 | T-20 | S-53 | `NoticeFormScreen.test.tsx` |
| AC-3.9 | T-19, T-20, T-21 | N11, N13; S-51, S-53 | `NoticeFilesIT.storageDown`; E2E (R-4) |
| AC-3.10 | T-20 | S-53 | `NoticeFormScreen.test.tsx` |
| AC-3.11 | T-19 | N11 (existing rules) | `NoticeFilesIT.pendingLimit`, purge |
| AC-4.1 | T-8, T-11, T-16 | N6, N10; S-53 | `NoticePublishIT`; `PublishDialog` test |
| AC-4.2 | T-8, T-16 | N4 (`publish: true`) | `NoticePublishIT.createAndPublish` |
| AC-4.3 | T-8 | N6 | `NoticePublishIT.pastDay` |
| AC-4.4 | T-8, T-11 | N6 | `NoticeConcurrencyIT.twoPublishes`; `NoticeNotificationIT.once` |
| AC-4.5 | T-8, T-16 | N6; S-53, S-50, S-51 | `NoticePublishIT.urgent`; dialog test |
| AC-4.6 | T-8 | N6, N10 | `NoticePublishIT.fourthUrgent`; `NoticeConcurrencyIT.urgentLimit` |
| AC-4.7 | T-8 | N5 (no `urgent` field) | `NoticeChangeWithdrawIT.urgentFixed` |
| AC-4.8 | T-8 | N6 | `NoticePublishIT.callerLostRole` |
| AC-4.9 | T-11, T-13 | N6 | `NoticeTimingIT.publish` |
| AC-4.10 | T-8 | N5, N7 | `NoticePublishIT.neverDraftAgain` |
| AC-5.1 | T-8, T-9, T-15 | N8, N1; S-50 | `NoticePinExpiryIT.order` |
| AC-5.2 | T-8 | N8 | `NoticePinExpiryIT.fourthPin`; `NoticeConcurrencyIT.pinLimit` |
| AC-5.3 | T-8 | N8 | `NoticePinExpiryIT.unpin` |
| AC-5.4 | T-8 | N8 | `NoticePinExpiryIT.pinChangesNothingElse` |
| AC-5.5 | T-8, T-9 | N1, N2, N3 | `NoticePinExpiryIT.lastDay` (clock) |
| AC-5.6 | T-8 | — | `NoticePinExpiryIT.noDay` |
| AC-5.7 | T-8 | N5 | `NoticePinExpiryIT.liveAgain` |
| AC-5.8 | T-8 | N8, N9 | `NoticePinExpiryIT.expiredOrWithdrawnNotPinned` |
| AC-5.9 | T-9, T-19 | N2, N13 | `NoticeDetailsIT.midnight`; `NoticeFilesIT.midnight` |
| AC-6.1 | T-8, T-16 | N5 | `NoticeChangeWithdrawIT.change` |
| AC-6.2 | T-8, T-15 | N5, N2; S-51 | `NoticeChangeWithdrawIT.updatedLine` |
| AC-6.3 | T-8 | N5 | `NoticeChangeWithdrawIT.rulesHold` |
| AC-6.4 | T-6, T-8, T-15 | N9; S-51 | `NoticeChangeWithdrawIT.withdraw`, `.shortReasonPadded` |
| AC-6.5 | T-8 | N5, N6, N8 | `NoticeChangeWithdrawIT.withdrawnIsFinal` |
| AC-6.6 | T-11, T-15, T-18 | `NoticeSourceAccess`; Inbox, S-51 | `NoticeNotificationIT.openNotAvailable`; screen tests |
| AC-6.7 | T-7, T-8 | audit | `NoticeChangeWithdrawIT.auditNamesFieldsOnly` |
| AC-6.8 | T-8 | N5, N9 | `NoticeConcurrencyIT.changeAgainstWithdraw` |
| AC-7.1 | T-7, T-12, T-16, T-18 | N3; S-52 | `NoticeListIT`; screen tests |
| AC-7.2 | T-7 | N3 | `NoticeListIT.filters`, `.searchWildcards` |
| AC-7.3 | T-9, T-15 | N2 (`manage`); S-51 | `NoticeDetailsIT.managerView` |
| AC-7.4 | T-16, T-18 | S-52 | screen tests |
| AC-7.5 | T-7, T-15, T-18 | N3, N4; S-50 | `NoticePermissionMatrixIT`; screen tests |
| AC-7.6 | T-13 | N3 | `NoticeTimingIT.allNotices` |
| AC-8.1 | T-9, T-15, T-18 | N1; S-50 | `NoticeFeedIT.order`; screen tests |
| AC-8.2 | T-9 | N1 | `NoticeFeedIT.filters` |
| AC-8.3 | T-9 | N1 | `NoticeFeedIT.onlyLive`; matrix |
| AC-8.4 | T-15, T-18 | S-50 | screen tests |
| AC-8.5 | T-9 | N1 | `NoticeFeedIT.onceForSeveralFlats` |
| AC-8.6 | T-9 | N1 | `NoticeFeedIT.joinerSeesOlder` |
| AC-8.7 | T-9, T-15, T-18 | N2, N1 | `NoticeFeedIT.newMarkGone` |
| AC-8.8 | T-22 | S-50 | screenshots |
| AC-8.9 | T-13 | N1 | `NoticeTimingIT.feed` |
| AC-9.1 | T-15, T-18, T-20, T-21 | N2, N13; S-51 | `NoticeScreen.test.tsx` (web, mobile) |
| AC-9.2 | T-15, T-18 | S-51 (`NoticeText`) | `NoticeText.test.tsx`, `noHtmlInNotices.test.ts`, E2E |
| AC-9.3 | T-9, T-15 | N2 (no name outside `manage`) | `NoticeDetailsIT.noAuthorForReaders` |
| AC-9.4 | T-9, T-10, T-11 | N2 | `NoticeDetailsIT.receipt`; `InboxSourceReadIT` |
| AC-9.5 | T-15, T-18 | S-51 | screen tests |
| AC-9.6 | T-20, T-21 | S-51 | screen tests |
| AC-9.7 | T-21 | S-51 mobile (`AuthImage`, `DownloadButton`) | `NoticeScreen.test.tsx` (mobile); DC-13 open |
| AC-9.8 | T-19 | N13 | `NoticeFilesIT.downloadHeaders` |
| AC-9.9 | T-19, T-20, T-21 | N2, N13 | `NoticeFilesIT.storageDown_textAndReceipt` |
| AC-9.10 | T-14, T-18 | `notificationTarget`, `push.ts` | `notifications.test.ts`, `push.test.ts`, `InboxItemScreen.test.tsx` |
| AC-10.1 | T-9 | `NoticeVisibility` | `NoticeVisibilityMatrixIT` |
| AC-10.2 | T-9, T-19 | all | matrix (not logged in) |
| AC-10.3 | T-9 | all | matrix (moved out, two flats) |
| AC-10.4 | T-9, T-15, T-18 | all; S-50 | matrix (deactivated, not linked); screen tests |
| AC-10.5 | T-9, T-19 | N2, N13 | matrix |
| AC-10.6 | T-9, T-19 | N2, N13, N3 | matrix |
| AC-10.7 | T-9, T-12 | all | `NoticeIsolationIT` (HTTP and `hsp_app`) |
| AC-10.8 | T-19 | N13, expense file address | `NoticeFilesIT.crossOwner_*` |
| AC-10.9 | T-9, T-19 | N2, N13 | `NoticeFilesIT.keptAddress_*` |
| AC-10.10 | T-9 | all | matrix (manager who lost the role) |
| AC-10.11 | T-13, T-19 | — | `NoticeVisibilityMatrixIT` (10.3) |
| AC-11.1 | T-12, T-17, T-18 | N15; S-51, S-52 | `NoticeReadReceiptIT.summary` |
| AC-11.2 | T-12, T-17 | N16; S-54 | `NoticeReadReceiptIT.list`, `.noContactData` |
| AC-11.3 | T-9, T-12 | N2, N15, N16 | `NoticeReadReceiptIT.beforeLastUpdate` |
| AC-11.4 | T-12 | N15, N16 | `NoticeReadReceiptIT.twoFlats` |
| AC-11.5 | T-12 | N15, N16 | `NoticeReadReceiptIT.leftAndJoined` |
| AC-11.6 | T-12, T-13 | N15, N16, N1, N2 | `NoticePermissionMatrixIT`; `NoticeDetailsIT.noCountsForReaders` |
| AC-11.7 | T-9, T-12 | N2, N15 | `NoticeReadReceiptIT.draftNone`, `.noneAfterWithdraw` |
| AC-11.8 | T-9 | N2 | `NoticeConcurrencyIT.twoDevices` |
| AC-11.9 | T-13 | N15, N16 | `NoticeTimingIT.reads` |
| AC-11.10 | T-13 | — | `NoticeLogIT`; no export endpoint exists |
| AC-12.1 | T-11 | publish | `NoticeNotificationIT.normal` |
| AC-12.2 | T-11 | publish | `NoticeNotificationIT.urgentAtNight`, `.normalHeld` |
| AC-12.3 | T-11, T-14 | Category bean; labels | `NoticeNotificationIT.category`; label tests |
| AC-12.4 | T-11, T-14 | `NoticeSourceAccess`, `notificationTarget` | `NoticeNotificationIT.open` |
| AC-12.5 | T-8, T-11 | — | `NoticeNotificationIT.once` (repeat, change, pin, day, live again) |
| AC-12.6 | T-11 | — | `NoticeNotificationIT.severalFlats`, `.joinerGetsNone` |
| AC-12.7 | T-11 | — | `NoticeNotificationIT.noEmailTitleOnly` |
| AC-12.8 | T-10, T-11 | gate | `SourceGateIT`; `NoticeNotificationIT.withdrawnNotSent` |
| AC-12.9 | T-11 | Templates | catalogue test; `I18nTranslationsTest` |
| AC-12.10 | T-13 | — | `NoticeTimingIT.inbox` |
| AC-13.1 | T-5 | V23 | `RlsInventoryIT` |
| AC-13.2 | T-13, T-19 | all | `NoticePermissionMatrixIT`; menu and screen tests |
| AC-13.3 | T-7, T-8, T-19 | audit | the ITs of each action; `NoticeDetailsIT.openingWritesNoAudit` |
| AC-13.4 | T-13 | — | `NoticeLogIT` |
| AC-13.5 | T-3, T-6 | N4, N5 | `NoticeDraftIT.sixFileIds_fast`, `.bodyTooLarge`, `.devanagari5000` |
| AC-13.6 | T-3, T-7 | all | `RequestListRulesTest` |
| AC-13.7 | T-14, T-22 | all | i18n parity tests; screenshots |
| AC-13.8 | T-22 | web headers | E2E header comparison |
| AC-13.9 | T-22 | — | Full suites; list in the dev notes (9.2) |

**Self-check:** 18 + 8 + 11 + 10 + 9 + 8 + 6 + 9 + 10 + 11 + 10 + 10 + 9 = 129 rows; every AC has at least one task and one endpoint, screen or document. AC-1.18 is the security tester's (G-1). AC-9.7 and the phone parts of US-8 and US-9 are proven by Jest only; DC-13 stays open.

---

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `02-design.md` done (22 tasks in 5 slices, 129 ACs mapped), `design-sql/V23__notices.sql` tried, ADR-017 and ADR-016 amended, status Design done, committed and pushed. This run is **slice 0 only** (T-1 to T-4) |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q20 (requirements section 10) and Q21 to Q25 (design 0.5) have their defaults applied for your review. B-060 and B-052 still wait for you; they are not part of F-008 |

**Copy-paste prompt:**
> Use the **developer** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`), **slice 0 only: T-1, T-2, T-3, T-4**.
> 1. Read first: `CLAUDE.md` → `docs/features/F-008-notices-news/02-design.md` (sections 0.1 D-7 and D-8, 0.3, 5.1, 5.2, 6.1, 9, 9.1, 9.2; the rest for context) → `01-requirements.md` (US-1, section 13 traps 5, 6, 13) → `docs/decisions/ADR-017-file-storage.md` (amendment of 2026-12-24, part A) → `docs/PROJECT_PLAN.md` (backlog B-051, B-056, B-058) → F-007 `05-security-report.md` (section 2.1) and F-006 `05-security-report.md` (section 2.1) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (architect → developer, 2026-12-24).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` exists, is committed, and the plan status of F-008 is Design done. If any is false, stop and report BLOCKED.
> 4. Your task: build slice 0 (US-1: B-056 in T-1 and T-2, B-051 in T-3, B-058 in T-4) → deliver the code with its tests, `03-dev-notes.md` (AC-1.1 to AC-1.17 with evidence, the measured memory figures, the request classes checked, the old tests turned round), one commit per task, pushed on the feature branch.
> 5. Focus on: AC-1.1 to AC-1.17. Reuse: `ImageCleaner`, `JpegSegments`, `TestPhotos`, `FileStorageServiceIT`, `RequestBodyLimitFilter` (as a model for the problem answer), `GlobalExceptionHandler` field errors, `useFileUploads`, `FileUploadList`, `ExpenseFormScreen`. Watch out: a list of 40,000 `{}` is as slow as 40,000 `null`, so the size check must run before Bean Validation (`RequestListGuard`), and `HeadFlatsUpdate` with 5,000 valid flats must still pass; `ImageReader.abort()` works only from the listener on the decoding thread, and an aborted read returns a half picture without an exception; count the scans from the first real start of scan; write the measured memory into ADR-017, README, `application.yml` and `ImageCleaner` with the same figures; for the measurement use your own containers and ports, never the product owner's (8080, 3000, 5432, 9000, 1025, 8025; `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`), and never `backend/target` or `web/.next`. **Do not start any notice code and no notice file code in this run.**
> 6. Finish with `plan-check` (status stays "Design done" with the note "slice 0 built, waiting for the security re-check G-1"), `handoff` (developer → security-tester for the re-check G-1 of design 7.5, AC-1.18) and your own ▶ START NEXT AGENT block.
