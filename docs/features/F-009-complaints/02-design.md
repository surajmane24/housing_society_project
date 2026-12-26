# F-009 Complaints / helpdesk: Technical design
**Author:** architect · **Date:** 2026-12-25 · **Based on:** 01-requirements.md v1 (17 stories, 175 ACs, defaults Q1 to Q24 applied, none approved)

**Branch:** `feature/F-009-complaints` · **Migrations:** `V24__upload_attempts.sql` (slice 0), `V25__complaints.sql` (slice 1); V23 is the latest on `housing_society_1` (checked 2026-12-25) · **ADRs changed:** ADR-017 (amendment 2026-12-25, parts C, D, E), ADR-016 (amendment 2026-12-25), ADR-012 (two functions), `ARCHITECTURE.md`

**Amendment 2026-12-25 (after slice 1, before slice 2):** section 0.7, answers A-1 to A-3 to the developer's three questions: the raiser's steps compare `statusVersion`, not `stateVersion`; the limit of 10 counts what the person may see (Q30); `COMPLAINT_ALREADY_SAVED` is accepted. No schema change, no V26. New task T-10a; changed: D-8, R-14, 3.1 to 3.4, 5.4.1, 5.4.2, 5.5, 7.3, 7.6, section 9 (slice 2, traps 16 to 20), 11, 12.

**Amendment 2026-12-25 (design review after slice 6, before slice 7):** section 0.8, decisions A-4 to A-11 on every point the developer left open in slices 0 to 6. The code stays as it is; no task before T-32. Corrected: D-2, D-13, R-17, 3.1, 3.3, 6.2, 6.4, 7.2, 8.1, 8.2, section 9 (a note under slice 4), 11, 12. ADR-007 and ADR-017 E amended. New defaults Q31 and Q32, criteria AC-4.1 and AC-10.10 corrected in `01-requirements.md`.

**How to read this:** section 0 holds the decisions (D-1 to D-15, C-1 to C-11), what was tried, the refinements, the new questions and what the code showed that the requirements did not know. Sections 1 to 8 follow the template. Section 9 is the task list in eight slices; **slice 0 (US-1) is the first developer run.** Section 12 maps all 175 ACs to a task and a named test.

---

## 0. Decisions

### 0.1 Answers to the design questions
| ID | Answer |
|---|---|
| **D-1** Upload tries (B-063) | A try is one row of the new table **`upload_attempt`**, written and committed in its own short transaction as the **first step of `FileStorageService.upload`**, before the size check, the kind check and any decoder, under the advisory lock `file-upload:<society>:<member>` that `upload` uses already. Count = rows of the person in the last 60 minutes, all purposes; the 61st is 429 and is not counted. **Counted before the cheap checks**, so "a try" has one meaning. PostgreSQL is the shared place for two servers. Clean-up by a parameterless owner function called by `FilePurgeJob`. **New finding:** the count alone does not meet AC-1.4 (60 allowed tries of 6 seconds are 3 minutes of both picture places), so a person also works on **one file at a time per server** (`UploadTurns`). Details 5.1, ADR-017 amendment C |
| **D-2** The phone photo | `expo-image-picker` (camera and the system photo chooser) and `expo-image-manipulator` (longer side at most 2,000 pixels, always written new as JPEG, so HEIC becomes JPEG and no camera data is carried), `expo-file-system` (already there) for the copies. Both are in Expo Go; no own native code. One generic phone piece `usePhotoUploads` + `PhotoUploadList`. `multipart` of `packages/shared` gets one more kind of value. Copies deleted after the upload, on leaving the form, at logout and at the next start. ADR-017 amendment E; 6.4. **Amended 2026-12-25 (A-10):** the limit of 2,000 pixels is given when the picture is read, and the photo is sent as bytes |
| **D-3** Held push per person (B-064) | `NotificationSourceGate` gets one **default** method `closedFor(kind, Collection<Waiting>)` with `Waiting(sourceId, memberId, type, requestKey)`; the default falls back to `closed(kind, ids)`, so the notice gate and every Source kind without a gate behave as before. `SourceChecks` asks it once per claimed batch and kind. `ClaimedDelivery` gets `requestKey`. `ComplaintSourceGate` answers with `ComplaintVisibility` for each person and, for reminders, with "is the reminder named by the key still due". Cost: three small reads per claimed batch of up to 50. ADR-016 amendment; 2.2 |
| **D-4** Reminders and automatic closing | **One job, `ComplaintClockJob`, every 5 minutes** (and 2 minutes after a start), per society through a narrow function, one failing society never stops the next (pattern of `FilePurgeJob`). It closes, reminds, makes the weekly summary and deletes old photos. **No not-before time is used:** a request is made when the thing is due. "Once": the row of `complaint_reminder` (`ON CONFLICT DO NOTHING` on complaint, kind, target moment) is written in the same transaction as the notification request, under `FOR UPDATE SKIP LOCKED` of the complaint row; the request key repeats it. After a stop the next run finds what is still due and not yet marked. "Reason gone before sending": the gate of D-3. Section 8 |
| **D-5** Recipients | No new rule kind. Handler-directed messages use `RecipientRule.societyRoles(<the roles that hold COMPLAINTS_MANAGE>)`, raiser-directed ones `persons(raiser)`. `ComplaintNotificationAudience` decides at processing time through `ComplaintRecipients`, which asks `ComplaintVisibility` (C-1): only people who may see the complaint now; "the assignee if he is a handler now, else every handler"; never the person who did it. `AudienceRequest` carries no actor, so each request carries the id of the entry that caused it as the Value `entry` (not used by any Template) |
| **D-6** Relation-bound Category | **No, and no request of F-009 names a flat.** Read in `InboxItemRepository.VISIBLE`: an item with a flat is shown only to a person with a current link to that flat, in every Category. A flat on a complaint request would hide the item from every handler who does not live there. Without a flat the item stays in the inbox of a raiser who moved out; it holds no private detail (AC-14.7), and "Open" answers "This is no longer available" through `ComplaintSourceAccess` [Q26] |
| **D-7** One comment message in 10 minutes | Request key `c:<complaint>:cm:<R or H>:<floor(epoch seconds / 600)>`; the second comment of the same direction in the same clock window meets `ON CONFLICT DO NOTHING` |
| **D-8** Status policy and locks | `ComplaintStatusPolicy`, one pure class: action × status × who → allowed, next status; every cell in `ComplaintStatusPolicyTest`. **First statement of a write:** for a raise and for a comment or note the person lock `AdvisoryLock("complaint-person:<society>:<member>")` (limits per person); then, for everything that touches an existing complaint, the complaint row with `SELECT … FOR UPDATE`. Order always: person, complaint row, `complaint_counter`, `stored_file` rows. Under the lock: caller checked again, `stateVersion` compared (409 "changed by someone else"), policy asked. `state_version` rises only with status, assignment, category and "Work given to", never with a comment, note, photo or rating. Every write carries `Idempotency-Key`; the entry row keeps it. **Amended 2026-12-25 (A-1):** `stateVersion` is sent to handlers only and compared by H5 to H10 only. The raiser gets and sends `statusVersion`, worked out from status and round; R5 to R7 compare that one |
| **D-9** Complaint number | Table `complaint_counter` (one row per society): `INSERT … ON CONFLICT (society_id) DO UPDATE SET last_number = last_number + 1 RETURNING last_number` inside the raise. Two raisings at the same moment wait for each other for the few milliseconds of the insert and get two numbers. No `NumberSeries`, no billing lock, no society lock |
| **D-10** Target times | `ComplaintTargetTimes` (pure, `ZoneId` Asia/Kolkata): `answerBy(start, helpdeskHours)` walks the 12-hour days 08:00 to 20:00; `solveBy(start, days)` = 20:00 on the day `start` in India + days; `dueTomorrowAt(solveBy)` = 10:00 the day before. The six examples of AC-13.2 and AC-13.3 are its tests, run with the JVM in UTC. The numbers per category come only from `ComplaintTargets.of(category)` (C-8) |
| **D-11** Taking a text away | The column is set to **NULL** in the same transaction; `…_removed_at` (complaint) or `text_removed_at` (entry) says when. Who, what kind and why is a `TEXT_REMOVED` entry with audience `HANDLERS` and one audit row; neither holds the text. The search reads the generated column `search_text`, built from the two text columns, so a removed text is not in it any more. CHECKs forbid "removed and still there" |
| **D-12** Photos after 12 months | `ComplaintClockJob` finds closed complaints with `photo_count > 0` and `closed_at` at least 12 calendar months ago (India), and for each, under the row lock: `FileStorageService.attach(policy, owner, [])` for the complaint and each comment or note with photos (the files become `REMOVED`, `FilePurgeJob` deletes the bytes within the hour), the `complaint_photo` rows get `RETENTION`, `photo_count` 0, one `PHOTOS_EXPIRED` entry and one audit row with the number |
| **D-13** Permissions | Two: **`COMPLAINTS_OWN`** (Owner, Tenant, Family member) and **`COMPLAINTS_MANAGE`** (Society Admin, Committee member). No complaint code names a role: handler = `COMPLAINTS_MANAGE`; raise and follow = `COMPLAINTS_OWN` **and** a current flat link (trap 8). The upload address accepts either, then asks "handler, or has a current flat link" (**amended 2026-12-25, A-4:** not with `hasAnyAuthority`; the annotation is `hasAuthority('PROFILE_OWN')` and `ComplaintVisibility` refuses everybody else first). B-006 can move both in `RolePermissions`; "Treasurer too" (Q2) is one line |
| **D-14** List and search with 50,000 | Seven partial or plain indexes (section 4). Search: stored generated column `search_text = lower(title + ' ' + description)`, `LIKE` with the lowered pattern of `SearchText.contains`; number, flat label and raiser name are matched through ids found first. Measured (0.3): all list, filter, count and job queries 0.4 to 6 ms; search over 50,000 descriptions of 2,000 characters that cannot be compressed 1.0 s a pass (2.1 s with `ILIKE` on the two columns). No `pg_trgm`: it does not help needles of 2 characters and adds 153 MB |
| **D-15** Load test accounts | **150 accounts, 50 per upload address** (50 residents with a flat for complaints, 50 with `EXPENSES_MANAGE`, 50 with `NOTICES_MANAGE`), made by a seed script in the tool's own database. Expected about 4,000 tries an hour in total (3,126 accepted pictures an hour were measured, plus refusals); 50 accounts carry 3,000 tries an hour for one address, more than twice what one address gets. The six upload threads never share an account at the same moment (one file at a time per person). The tool logs in through the login code in the mail catcher as before, discards each accepted file, and fails its own run when more than 1 % of the upload answers are 429 |

### 0.2 Constraints C-1 to C-11
| ID | How the design keeps it |
|---|---|
| C-1 | **`ComplaintVisibility`** is the only class that answers "may this person see this complaint, and in which view". Every read goes through `find(caller, id)`, `findForUpdate(caller, id)`, `mine(caller)` (the query fragment of "My complaints") or, for people who are not the caller, `viewsOf(memberIds, complaint)`. Lists, search, numbers, details, comments, every photo, "Open", the recipients (`ComplaintRecipients`) and the gate before a waiting push all use these four. An ArchUnit rule: only `ComplaintVisibility`, `ComplaintViews` and the repositories read `raisedByMemberId`, `flatId` and `audience` to decide access (5.5) |
| C-2 | Two record types without a common parent: `ResidentComplaintView` (built from the complaint and from entries and photos read with `audience = 'ALL'` only) and `HandlerComplaintView`. Two families of addresses: `/my-complaints/**` can only return the first type. Three guards behind each other: the database CHECK `ck_complaint_entry_audience` (a note can only be stored for handlers), the resident repository methods (they cannot return a `HANDLERS` row), and `ResidentViewShapeTest` (a whitelist of the field names of the resident types) plus the marker test of 10.3 |
| C-3 | `ComplaintPhotos` holds two `FilePolicy` constants of one purpose (`COMPLAINT_PHOTO`: JPEG and PNG, 5 MB, 2,000 pixels; 3 per complaint, 2 per comment or note), two owner types and the calls to `FileStorageService`. No S3, no `javax.imageio`, no `stored_file` query in `com.hsp.complaint` (existing build rule). The controller reads the bytes with `UploadBytes.read` |
| C-4 | Requests name the type only: no `.priority`, no `.notBefore`, no `.flat`, no own switch or limit. All six types are `Priority.NORMAL`, Channels `IN_APP` and `PUSH` |
| C-5 | Web and phone show every text of a complaint through the shared `PlainText` piece (a text node; today `NoticeText`). A source test fails the build on `dangerouslySetInnerHTML`, Markdown, `Linking`, `WebView` or `dataDetectorType` under `components/complaints`. Messages get the number, labels and a date only; logs get ids only |
| C-6 | `ComplaintFigures` (shape of `ExpenseFigures`): `now(handlerIds)` gives the five counts and the 90-day rating; no permission check inside. H2 and later F-012 call it |
| C-7 | ArchUnit rule: `com.hsp.complaint..` depends on none of `com.hsp.billing..`, `com.hsp.expense..`, `com.hsp.notice..`. Its locks are its own two |
| C-8 | The enum `ComplaintCategory` lists the 11 codes; **the hours and days live in one place, `ComplaintTargets`**, and nothing else reads them. A later setting per society replaces the inside of that one class |
| C-9 | `photoIds` is `@Size(max = 3 or 2) @NoNullElements List<UUID>`; `RequestListRulesTest` covers the new request classes |
| C-10 | Section 0.4 lists every refinement with its security check; 10.3 is the table of AC-5.14 |
| C-11 | ADR-017 amendment E names `expo-image-picker` and `expo-image-manipulator`; the handoff tells the Manager |

### 0.3 What was tried (2026-12-25; scratchpad and one throw-away container `postgres:16.16-alpine` on port 55439, removed afterwards; nothing of it is in the repository except `design-sql/` and `design-load-tool/`)
| What | Result | Used for |
|---|---|---|
| V1 to V23 and the two drafts applied as owner | Apply without an error; 51 tables | Section 4 |
| 24 cases against `complaint_entry`, 15 against the other tables | All as designed: a note for all, a comment for handlers only, a note by the raiser, a closing or withdrawal by a handler, a resolution without a note, a removed text that is still there, a reason on a comment, the same request key twice, a second reminder for the same target, a seventh star, a third reopening, a sixteenth photo, an assignee of another society and a photo row without its file are **refused**; a note of 5 emoji, a withdrawal without a reason, an author's photo removal without a reason and a resolution whose note was taken away are accepted | 4, D-11, C-2 |
| As the application role, no society bound | 0 rows in every new table; `DELETE` refused on all; `UPDATE` refused on `upload_attempt` and `complaint_reminder`; an insert for a society that is not bound refused by the policy; both functions callable | AC-16.1, AC-5.10 |
| The counter upsert | Returns the next number in one statement | D-9 |
| 50,000 complaints of one society (6,050 members, 2,000 flats, 5,000 not closed, 300,100 entries), as owner, indicative | First page 1.1 ms, count 6 ms; "Past target" sorted 3.5 ms; unassigned with 50 handler ids 3.7 ms; the five numbers in one statement 2.4 ms; rating of 90 days 3.1 ms; "My complaints" of a person with 200: 1.0 ms; both raise limits under 0.5 ms; timeline of 100 entries 1.5 ms; comments of a person in an hour 0.4 ms; the three job queries 1.9 to 3.0 ms | D-14, N-2 |
| Search, every description 2,000 characters of text that cannot be compressed (169 MB) | `ILIKE` on title and description: **2.1 s** a pass. `LIKE` on the stored lowered column: **1.0 s** (table 303 MB). With a `pg_trgm` index (153 MB more): 1.5 ms without a hit, 312 ms for 1,111 hits, but 1.0 s again for a needle of 2 characters or a common word | D-14: the stored column, no trigram index |
| The load test tool | Read in full. Two accounts; it made the limits fit by moving `stored_file.created_at` back 13 hours every 2 seconds with SQL; sixth reading address `/api/v1/me/notifications` does not exist (the inbox list is `/api/v1/me/inbox-items`); no token or secret in any file, the passwords are the local ones of `.env.example`; one absolute path with a user name | 0.5, T-5, T-32 |

**Looked up, not tried:** the Expo documentation for SDK 58 (ADR-017 amendment E). **Only read, not tried:** B-063 on a server (T-1 and T-6 do it); `attach` with an empty list from a job; the notification worker with the new method (T-19); nothing on a phone.

### 0.4 Refinements (each checked against section 7; none widens who sees what)
| ID | Refinement | Why | Security check |
|---|---|---|---|
| R-1 | B-063 also brings "one file of a person at a time, per server" (wait up to 5 s, then 503) | Without it AC-1.4 fails for about the first 20 seconds of the scene (0.1 D-1) | Stricter. An honest form uploads one after the other already (`useFileUploads` queue) |
| R-2 | A try that ends in 503 or in "20 unattached files" counts [Q25] | A request that waits for a place keeps others waiting | Stricter |
| R-3 | AC-1.8: "200 with an empty page at the limit" is asserted for every list without an id in its path; for a list under a parent id the walk asserts "no 5xx and no error at `page`" | A walk that is found from the API description has no parent records | None |
| R-4 | AC-1.9: the check moves from "application ready" to the build-up of the application | At "ready" the server already answers requests; "refuses to start" must come before | Stricter |
| R-5 | Two families of addresses: `/my-complaints/**` (resident view) and `/complaints/**` (handler view), instead of one address that answers by role | C-2: the type of the answer is fixed by the address | Narrower |
| R-6 | A person without access gets **403 `COMPLAINTS_NOT_LINKED`** on `/my-complaints/**` before any id is looked at (a resident role without a flat link), 403 on `/complaints/**` without `COMPLAINTS_MANAGE`; otherwise 404 for what he may not see | One answer that says nothing about a complaint (as F-008 R-5) | No id can be probed |
| R-7 | A handler who raised a complaint himself uses `/complaints/{id}` (handler view, AC-5.9) and does the raiser's steps through `/my-complaints/{id}/…`; whether he is the raiser is decided on the server | AC-9.8 | The raiser steps check "caller is the raiser and may see it" |
| R-8 | AC-3.5: only the **camera** permission is asked. The gallery uses the system photo chooser, which hands over one picture and needs no permission to the library | Least access; current Expo documentation | Narrower |
| R-9 | AC-3.11: with upload-first a storage that does not answer shows **at the photo** ("Photos cannot be saved right now. Send the complaint without photos or try again."), and "Send" is refused until the photo is removed (B-068). A save never talks to the storage | ADR-017 rule 8; as F-008 R-4 | Nothing is saved without its photos |
| R-10 | AC-3.8: the made name is `complaint-C-1042-<place>.jpg` for a photo of the complaint and `complaint-C-1042-comment-<place>.jpg` for one of a comment or note (place inside that comment) | A running number over all photos would tell the raiser how many note photos exist (AC-4.4) | Closes a side channel |
| R-11 | "15 photos per complaint" counts the photos that are there now [Q27] | A removed photo should not block the place for ever | Bounded by 60 tries an hour and 100 comments |
| R-12 | Search text: 2 to 100 characters after the spaces at both ends are removed | A limit for the request | None |
| R-13 | `GET` of one complaint marks the caller's own unread Inbox items of it Read (a GET that writes, as F-008 R-3) | AC-4.8 | Only the caller's items; bearer login |
| R-14 | Every write takes `Idempotency-Key`; the same key with the same content answers with the state as it is and does nothing; with other content 409 | AC-2.6, AC-8.9, AC-10.9 with one mechanism | A key is bound to society, complaint and caller. **Amended 2026-12-25 (A-3):** the 409 is `COMPLAINT_ALREADY_SAVED`; a key that another person or another complaint used is "other content" too |
| R-15 | "Reopened n times" in both views counts every reopening (raiser and committee); the limit of 2 counts the raiser's only | AC-8.4, AC-9.3 | None |
| R-16 | A `COMPLAINT_ASSIGNED` push that still waits is not sent when the person is no longer the assignee | AC-13.12 names this for reminders; "assigned to you" would be untrue | Narrower |
| R-17 | The weekly summary is made on Monday from 10:00 to midnight India time only; a server that was down all Monday sends none that week [Q28]. **Amended 2026-12-25 (A-7):** and only if something was past its target at 10:00 of that Monday | A "Monday" summary on Wednesday confuses | None |
| R-18 | `upload_attempt` has no audit columns and no entity (technical table, as `login_failure`); it still has `society_id`, the policy and an inventory line | ADR-007 section 2 | Isolated like every society table |

### 0.5 New questions for the product owner (default applied, product owner to review; none blocks)
| # | Question | Default applied | If you choose otherwise |
|---|---|---|---|
| Q25 | Does an upload try count towards "60 an hour" when the server was busy (503) or the person already has 20 unsent files? | Yes. Only a try that is itself answered "too many" (429) is not counted | Not counting busy answers = a person who causes them is never limited; not recommended |
| Q26 | A resident moves out. Do the Inbox items about his complaints stay in his inbox? | Yes, as long as he can log in at all; they hold only the number, the category and the event, and "Open" says "This is no longer available" | Hiding them needs a change inside the notification service (about half a story) |
| Q27 | Does a photo that was taken away still count towards "15 photos per complaint"? | No: the photos that are there count | Counting every photo ever attached = one line |
| Q28 | The server was down on Monday at 10:00. Is the weekly summary sent later? | Later on Monday, yes; from Tuesday on, no | "Always once a week, however late" = one line |
| Q29 | How are "30 days to rate", "7 days to answer" and "12 months" counted? | 7 × 24 hours and 30 × 24 hours from the moment; 12 calendar months from the day of closing in India | Calendar days for all = small |

### 0.6 What the code showed that the requirements did not know
| # | Requirement or assumption | What the code says | Effect |
|---|---|---|---|
| 1 | B-063 is closed by counting tries (AC-1.1 to AC-1.3) | True for the count. But `ImageCleaner` has a fair queue for 2 places with a wait of 5 s: 60 allowed tries of 6 s still take both places for minutes | R-1; ADR-017 C.4 |
| 2 | `MallocArenaCheck` "warns at the start" | It runs at `ApplicationReadyEvent`, when the server already answers | R-4 |
| 3 | D-6 asks whether the Category should be relation-bound | The switch that matters is the flat on the request: any item with a flat is hidden from everybody without a link to that flat | D-6: no flat on any request |
| 4 | "Role minus the actor" through the audience, as F-008 | `AudienceRequest` has no actor; F-007 and F-008 read him from their record. A complaint has a different actor per step | Value `entry` (D-5) |
| 5 | The gate needs "an answer per person" | `ClaimedDelivery` already has `memberId` and `type`; only the request key is missing for "which reminder" | One join, one field (D-3) |
| 6 | The load tool "needs more accounts" | It also depends on moving `stored_file.created_at` by SQL every 2 s to stay under "20 unattached" and "60 an hour". That trick must go: the tool discards what it uploaded instead | T-5, T-32 |
| 7 | The phone piece uses the file system freely | `mobile/src/lib/noOtherStorage.test.ts` allows `expo-file-system` in `saveOrShareFile.ts` only | T-28 changes that test on purpose |
| 8 | `multipart` of `packages/shared` carries the phone photo | It takes `string` or `Blob`; React Native sends a file as `{ uri, name, type }` | One more kind of value (T-28) |
| 9 | F-010 design 2.3 names `Categories.COMPLAINTS` | No such constant; a Category is a bean of the owning module | `ComplaintNotificationTypes.CATEGORY` |
| 10 | "Lists: people, flats, … and every other address" may need several fixes | All 19 list handlers take `PageQuery`; no handler reads `page` itself | One check in `PageQueryArgumentResolver` is enough |
| 11 | B-068 "fix in `useFileUploads.add`" | Confirmed: `add` drops every item with a problem (`all.filter((i) => !i.problem)`) | T-4 |
| 12 | Trap 12 (complaints need an own policy) | Confirmed; and one purpose may have two policies with different counts per owner, because `attach` checks the count of the policy it is given | 3 photos and 2 photos with one upload address |

### 0.7 Amendment 2026-12-25 (after slice 1, before slice 2): three answers to the developer (A-1 to A-3)
Asked in `03-dev-notes.md` section 17. **No schema change:** `V25__complaints.sql` and its draft stay as they are, there is no V26. Every place of this document that changes is marked "amended 2026-12-25" with the id. The slice 1 code changes are the new task **T-10a** (section 9). Nothing here is approved by the product owner; A-2 is the new default Q30.

**A-1. Two numbers instead of one: `stateVersion` for handlers, `statusVersion` for the raiser.**
| | `stateVersion` | `statusVersion` |
|---|---|---|
| What | the column `state_version` (V25, unchanged) | **not stored.** `ComplaintStatusPolicy.statusVersion(status, round)` = `2 × (round − 1) + step`, with step OPEN 0, IN_PROGRESS 1, RESOLVED 2, CLOSED 3 |
| Rises with | every change of status (by a handler, the raiser or the clock job), assignment, category, "Work given to" | every change of status, and nothing else |
| In which answer | handler types only | `ResidentComplaintView` (in the place of `stateVersion`) and `HandlerComplaintView` (beside `stateVersion`) |
| Compared by | H5 to H10 | R5 to R7, whoever calls, also a handler who is the raiser |

- **Why it cannot betray a hidden step:** it is worked out from `status` and `reopenedTimes` (= round − 1), which the resident answer holds already. It says nothing that these two fields do not say. `state_version` is never read by the class that builds the resident answer (guard rail, T-10a).
- **Why it is enough for the raiser:** the value rises at every allowed change of status (start +1; resolve +1 or +2; a reopening by either side +1; confirm and automatic closing +1; withdraw +2 or +3), so the same value means the same status in the same round. A raiser's step with an old value is refused with `COMPLAINT_CHANGED` exactly when the status changed since he read the complaint, which he can see when he opens it again: a handler resolved while he withdraws (AC-8.7); the automatic closing or a handler's "Reopen" came first (AC-9.9); resolved, reopened by a handler and resolved again with another note while his page still showed the first note. An assignment, "Work given to", an internal note or a removal in between never refuses his step.
- **Handlers stay protected from each other** exactly as in D-8: H5 to H10 compare `state_version` under the row lock, and every step of the raiser and of the clock job raises it too, because it changes the status.
- **Category is not hidden.** The raiser sees the new category (AC-8.5); only the history line with the person is for handlers. A category change does not change `statusVersion` (in Open or In progress the raiser's only step is "Withdraw", and a corrected category is no reason to refuse it) and does not move `lastUpdateAt`.
- **Not chosen:** (a) no number for the raiser, the status rule alone: then "resolve against withdraw" answers "not possible for a complaint that is Resolved" instead of "changed by someone else" (AC-8.7), and a confirm passes for a resolution the raiser never read. (b) A second stored counter in a V26: equally safe, but a migration and one more thing each step must remember to raise; a value that is worked out cannot be forgotten.

**What else in the resident answers was checked against "a hidden step or an internal note shows" (AC-4.4, AC-10.3).** "Rule" lines bind slice 2 and later.
| Thing | Finding | Rule and proof |
|---|---|---|
| `stateVersion` | **Leak** from slice 2 on | A-1; `ComplaintHiddenStepsIT` |
| `lastUpdateAt` | Right in slice 1 (the raise). Rule: `last_public_at` is set **only by a step that writes an entry with audience `ALL`**, to the moment of that entry. Not by assign, unassign, "Work given to", a category change, a note, a removal or the deletion of photos | In every resident answer `lastUpdateAt` equals `at` of the last line of `timeline` (asserted in `ComplaintHiddenStepsIT` and `ComplaintRaiserStepsIT`) |
| Order of "My complaints" | `raised_at DESC, id`, no `sort` parameter. Safe | T-14 adds the filter and the search to R1 and **no** order; never an order by `updated_at` |
| `updated_at` and the row `version` of the complaint | Rise with every hidden step. In no type today; no `ETag` or `Last-Modified` is made anywhere in the backend (searched) | They never go into a resident type or a header; `ComplaintHiddenStepsIT` asserts that R1 and R3 answer without `ETag` and `Last-Modified` |
| Ids of entries and photos | Random UUIDs (`AuditedEntity`, `UuidGenerator.Style.RANDOM`): no order and no holes to count | No running number of entries in a resident type (`ResidentViewShapeTest`). The photo `place` counts inside its own comment (R-10) |
| Counts | `commentCount`, `noteCount`, `photoCount` are in no resident type and cannot be read by `ResidentComplaintViews` (guard rail). `reopenedTimes` counts reopenings, which the raiser sees all | `actions.comment` comes from the status only, **never from the count of 100** (else the raiser would see the limit without trying) |
| Limit of 100 comments and notes | Known, R-8. **Same kind, new:** `COMPLAINT_PHOTO_LIMIT` (15) counts the photos of notes too (slice 3) | Added to R-8 for the Manager. No change |
| 20 comments an hour | Counts the caller's own entries only. Safe | |
| Answers of R5 to R7 | With A-1 `COMPLAINT_CHANGED` comes only after a change of status. `COMPLAINT_STEP_NOT_POSSIBLE` names the status, which is in the answer anyway | `ComplaintRaiserStepsIT` |
| `Idempotency-Key` | The unique index is per **society**, not per complaint. A key that anybody used for anything else must answer 409 `COMPLAINT_ALREADY_SAVED` (A-3), never the other entry and never a 500 from the index. It tells "this key exists"; keys are random UUIDs made by the client, so nobody can ask for the key of a hidden step | 5.4.2; `ComplaintStepsIT`, `ComplaintEntryIT` |
| "10 not closed" | Counted complaints the person may not see any more: a refusal told him that they are still not closed | A-2 |
| Waiting | A raiser's request can wait some milliseconds for the row that a hidden step holds. Not to be told from the network; accepted | Named for the security tester (7.6 point 2) |
| The number `C-1042` | Tells how many complaints the society has (Q23). Not a hidden step; unchanged | |

**A-2. The limit of 10 complaints that are not closed counts the complaints the person may see now as their raiser** (the predicate of "My complaints", through `ComplaintVisibility`). The limit of 5 in 24 hours goes on counting every complaint he raised. The requirements do not settle it: AC-15.2 says "10 complaints of his own that are not closed", and its text tells him to wait or to comment, which he can do only on a complaint he sees; AC-5.5 and AC-5.12 say such a complaint gives him nothing any more. **Reason:** a refusal because of complaints he cannot see would tell him their status and leave him nothing to do. The cost is small: more than 10 is possible only after the committee itself ended a flat link, and 5 a day still holds. Recorded as **Q30** in `01-requirements.md` section 10 (default applied, product owner to review). Counting all of them instead is one line.

**A-3. `COMPLAINT_ALREADY_SAVED` (409) is accepted**, for the same `Idempotency-Key` with other content at **every** write address of both families, not only the raise. It follows `PAYMENT_ALREADY_SAVED`, `EXPENSE_ALREADY_SAVED` and `NOTICE_ALREADY_SAVED`; the design asked for the 409 (R-14) and forgot the name. The answer holds no id and no number. It is in 3.4 now.

### 0.8 Amendment 2026-12-25 (design review after slice 6, before slice 7): the points the developer left open (A-4 to A-11)
Asked in `03-dev-notes.md` sections 7, 16, 25, 34, 43, 52 and 61 and in the "open questions" of each slice. **No code changes, no schema change, no change of the API.** Every decision below describes the code as it is at `eed09f5`; the tester checks against this section where it differs from an older line. Older lines that would mislead are marked "amended 2026-12-25 (A-n)" in their place. Nothing here is approved by the product owner; A-8 and A-9 are the new defaults **Q31** and **Q32**.

| ID | Point | Decision | Reason |
|---|---|---|---|
| **A-4** | Upload (U1) and take back (U2) carry `hasAuthority('PROFILE_OWN')`; the service refuses first (`ComplaintVisibility.requireMayUpload`, `requireEitherPermission`). The design asked for `hasAnyAuthority` | **Accepted as built. No permission of its own, no change of the build rule.** Recorded in ADR-007 (amendment of this date) as a named exception with a list of two addresses | Who may upload is exactly as designed (7.2), and the one class that answers "who may" (C-1) decides it before the file is looked at. A third permission would be a copy of "one of the two" that somebody must keep equal in `RolePermissions` for ever (Q2 "Treasurer too" would become two lines); `hasAnyAuthority` would loosen the SEC-15 rule for every module. Pinned by `ComplaintApiShapeTest.thePermissionOfEachPhotoAddress` (the annotation of each of the five photo addresses), `ComplaintPermissionMatrixIT` (role by role) and `ComplaintPhotoUploadIT.whoMayUpload` (a refused person writes no file and no try, and learns nothing about the file) |
| **A-5** | ADR-007 lists | **Entries added:** `ComplaintClockJob` in `SOCIETY_CONTEXT_ALLOWED` (`runAs`); the text of `ComplaintStore` in `DIRECT_SQL_ALLOWED` now names all it does (counter, photo row, claims of the clock, reminder rows, the narrow function) | The guard rail has both already; the ADR said less than the code does. The photo row needs direct SQL because its id must be the id of the stored file, and `BaseEntity` makes its own |
| **A-6** | AC-10.10 against T-13 | **The criterion is corrected, the code stays:** a note sent by the raiser is refused with **400 at R4** (`/my-complaints/{id}/comments`, a `kind` other than `COMMENT`) and with **403 at H11** (`/complaints/{id}/entries`). Nothing is stored in either case | The resident address has no notes at all: a `kind` it does not know is a wrong form like any other, and 3.1 R4 said 400 from the start. 403 is the answer of the address where notes are written, to a person without `COMPLAINTS_MANAGE`. The purpose of the criterion (refused, nothing stored, C-2) holds at both |
| **A-7** | Clock, three points against 8.1 | **All three accepted; 8.1 and 8.2 are corrected.** (a) "No answer yet" is sent **once per complaint**, not once per "Answer by": a change of category never reminds a second time. A reminder that still waits is sent after a change of category if nobody has answered and the new "Answer by" is over too. (b) "Past" means **after** the moment (`<`), for "Answer by", "Solve by", the list, the numbers and "in time" alike. (c) The weekly summary is made on a Monday from 10:00 on **only if at least one complaint was past its target at 10:00 of that Monday**; the numbers in it are those of the moment it is made | (a) AC-13.8 says "Once per complaint" and the requirements win over 8.1. (b) 5.4.2 counts "now ≤ solve by" as met, so one moment cannot be both met and past. (c) AC-13.11 says "Given it is Monday 10:00"; "Solve by" always ends at 20:00, so without this a target that ends on Monday evening would send a "Monday 10:00" summary at 20:05. **With Q28:** a server that was down at 10:00 still sends the summary later that Monday (same condition, same key `summary:<date>`), and none from Tuesday on. R-17 holds unchanged |
| **A-8** | Phone: "Reopen" (H9) and changing "Work given to" (H6) | **Web only.** The phone shows "Work given to" as text and offers no "Reopen". Default **Q32** | Q18 and section 6 of the requirements list what a handler does on the phone (list, open, assign, start, resolve, comment, note); the list is read as complete, which is the narrower reading. Both steps are rare corrections; a "Resolve" by mistake can be taken back on the web, and the raiser can answer "not solved" for 7 days. The API has both addresses, so "also on the phone" is two panels and no server work |
| **A-9** | Menu name: AC-4.1 "Complaints", design 6.2 and both apps "My complaints" | **"My complaints" stays**, for everybody, on web and phone. AC-4.1 is corrected. Default **Q31** | The requirements do not settle it: AC-4.1 says "Complaints", section 6 calls the screen S-55 "My complaints" and gives handlers "All complaints" and "My complaints". One screen has one name; a handler who lives in the society has both items and must tell them apart. It changes no access |
| **A-10** | Phone photo: sent as bytes; the limit of 2,000 pixels given when the picture is read | **Both accepted; 6.4, D-2 and ADR-017 E are corrected.** The part of the upload is `PhoneFile { name, type, bytes() }` (always `photo.jpg`, `image/jpeg`); the picture is made with `ImageManipulator.manipulate(uri, { maxWidth: 2000, maxHeight: 2000 })` and no `resize` step | The `fetch` of Expo SDK 58 refuses the old part `{ uri, name, type }`. The limit at reading is better than a `resize` afterwards: read in the installed sources (`expo-image-manipulator` 58.0.16, `expo-image-loader` 58.0.3), iOS decodes through an ImageIO thumbnail and Android through a bounded Glide target, so a 50-megapixel photo (about 200 MB as pixels) is never whole in the memory, and a smaller picture is never enlarged. Memory worked out in ADR-017 E (amended): about 25 to 70 MB at the peak for one photo, one photo at a time. **Worked out and read, not measured: DC-14** |
| **A-11** | Every other deviation of the seven sections | **Accepted**, see the table below. Six points go to the Manager | |

**The other deviations, by section of `03-dev-notes.md`.** "Accepted" means: the design is to be read as the code is.
| Section, points | Decision | Note for the reader of this design |
|---|---|---|
| 7: 1 to 4 | Accepted | The walk asserts "at least 19 lists" and compares them with the handlers found in the code (trap 3 said a fixed number) |
| 8, first point: a file above 5 MB is refused by the web server (`max-file-size: 5MB`) before HSP code runs and writes no try | **For the Manager** (AC-1.1 names "too large" as a counted reason). Architect's view: acceptable | Such a request reaches no decoder and no picture place, which is what B-063 protects; its cost is the reading of at most 6 MB. General request limits are B-004 |
| 16: 1 to 8 | Accepted | Two view classes `ResidentComplaintViews` and `HandlerComplaintViews` (C-1, C-2 and 5.5 say `ComplaintViews`); "Answer by" in whole seconds; a person without a flat gets 403 before the form is checked (R-6); the key of a refused control character is `validation.text` (3.3 corrected); `raiserActions` is a field of its own in the handler view |
| 17: `stateVersion` in the resident view; the limit of 10 | Settled before slice 2 | A-1, A-2 (0.7) |
| 25: 1 to 9 | Accepted | A step that changes nothing answers 200 without an entry, a new number or an audit row; `COMPLAINT_STEP_NOT_POSSIBLE` carries `complaintStatus` (3.1 corrected); H2 answers `HandlerComplaintFigures` (3.1 corrected); `assigned=NONE` finds complaints that are not closed only, as the number "Unassigned" does; days of the filter 2000 to 2099 |
| 25: 2 | Accepted | A handler who is not the raiser gets 403 at the raiser's steps, other residents 404. A handler reads every complaint of his society anyway, so the 403 tells him nothing |
| 25: 10 | A-6 | |
| 25: 7 and 11 | Accepted; **named for the Manager** | A query of the people module was changed (`MemberRepository.findIdsByNamePattern`, same result; the message log of F-010 uses it) and `memberIdsByName` got a version with a limit of 20,000. Golden rule 7: code of a Done feature was touched |
| 34: 1, 2 | A-4, A-5 | |
| 34: 3 to 6 | Accepted | One `ComplaintPhotoController` for U1, U2, R9, R10, H12; the permission of each address is pinned (A-4). A PNG is downloaded as `.png` (R-10 names `.jpg` as an example). "This complaint already has 15 photos." is also the answer when 14 are there and 2 are sent: nothing of the request is saved |
| 43: 1 to 3 | A-7 | |
| 43: 4 to 7 | Accepted | A comment that would reach nobody makes no request (else it would use up the 10-minute key of D-7); a raiser who is also the assignee gets one message. A failing batch of 200 is tried one by one. The types have three Placeholders no Template shows (`entry`, `to`, `reminder`): ids and codes only, covered by the marker test of AC-14.7 |
| 43: 6, "1 complaints are past their target date" | Accepted as the text of AC-13.11; **for the Manager** as a wording point (Low) | A text per number needs a plural form in the Templates of F-010 |
| 44: the 10-minute window when the assignee changes inside it; a complaint that fails in every run is only in the log | Accepted rests; **for the Manager** (backlog, Low) | The new assignee has "assigned to you" and the complaint in the list. Nothing but the log warns an operator |
| 52: 1 | A-9 | |
| 52: 2 to 8 | Accepted | S-58 has six columns with the same eleven values (6.3 lists the values, not the columns); `/complaints/{id}` is one address of the web app for both views, as 6.3 says; after "changed by someone else" the dialog keeps the text and its button is off until it is opened again; history lines for handlers only read "Only the committee sees this." |
| 61: 1, 2 | A-10 | |
| 61: 3 to 7 | Accepted | After a failed upload the **small** copy stays for "Try again" (AC-3.9 needs it); it is a new JPEG without location or camera data, and the copy the camera or gallery gave is deleted as soon as the small one exists. It goes on removal, leaving the form, logout and the next start (AC-3.7 note). A failed photo keeps its place in the limit of 3 (stricter than the web). The settings are in `app.config.ts`; there is no `app.json`. `sweep()` is part of `forgetAllPhotos()` |
| 61: 8 | A-8 | |
| 61: 9, 10 | Accepted | One status in the phone filter (AC-6.2 is a web criterion). A tap on the push of the weekly summary opens the Inbox item; "Open" leads to the late complaints (AC-4.8 is about one complaint) |

**Does any of it widen who sees what? No.** Checked one by one against section 7 and the code:
- **A-4:** the annotation lets every login reach the method, the first statement of the service refuses everybody without one of the two permissions (403 `FORBIDDEN`) and every resident without a current flat (403 `COMPLAINTS_NOT_LINKED`), before the file is looked at and before a try is counted. The same people as in 7.2 may upload; nobody more. The risk that is left is a later change that drops the service check: three tests fail then.
- **25 point 2:** only a holder of `COMPLAINTS_MANAGE` can get the 403; he may read the complaint.
- **A-7 (a):** a reminder goes to handlers only, and the gate still asks per person before a waiting push is sent.
- **43 point 4:** who gets a message is still decided when it is processed; a request that is not made reaches nobody.
- **52 point 8:** the web asks the handler address only with `COMPLAINTS_MANAGE` and falls back to the resident address once; each address decides for itself.
- **61 point 3:** the copy is on the person's own phone, in the cache of the app.
- **Known rests, unchanged:** R-8 (the texts of the limits of 100 entries and 15 photos tell a raiser that notes exist).

**For the Manager (none blocks slice 7):**
1. ADR-007 has a new named exception (A-4). It is a decision about a security rule; the security tester should try both addresses as every role.
2. AC-1.1 and files above 5 MB (table, section 8).
3. Code of Done features was touched in slice 2 (table, 25 points 7 and 11).
4. Two criteria were corrected by the architect in `01-requirements.md` (AC-10.10, AC-4.1) and two defaults added (Q31, Q32). The business analyst did not see them.
5. Low points for the backlog: "1 complaints …"; no warning to an operator when a complaint fails in every run; a comment in the 10 minutes around a change of assignee.
6. Nothing of the phone was tried on a device or an emulator (DC-14), the memory of A-10 included.

**For the tester:** AC-10.10 is 400 at R4 and 403 at H11. AC-13.8 is once per complaint. A complaint is past its target one moment after it, not at it. The summary needs something past at Monday 10:00. On the phone a handler has no "Reopen" and cannot change "Work given to" (AC-7.3 and AC-8.4 are checked on the web). The menu item reads "My complaints". The upload addresses show `PROFILE_OWN` in the API description; who may upload is 7.2.

**Task for the developer before T-32: none.** T-34 takes the two new option names into the list of AC-3.15 (`maxWidth`, `maxHeight`) and the memory check into the DC-14 list for B-007.

---

## 1. Reuse plan (reuse-check run on the registry and the code, 2026-12-25)
No complaint code exists. The table of requirements 11 was checked against the code; rows that differ or are new are marked **(new finding)**.

| Need | Existing component | Decision | Reason |
|---|---|---|---|
| Store, attach, read, delete photos | `FileStorageService` (`upload`, `discard`, `attach`, `filesOf`, `read`), `FilePolicy`, `OwnerRef`, `FilePurgeJob` | Reuse as-is | "Take one photo away" = `attach` with the remaining ids; "all photos away" = `attach` with an empty list |
| Hourly upload limit | Inside `FileStorageService.upload` (`requireRoom`, counts rows) | **Extend once** (5.1): `UploadTries`, `UploadTurns` in `storage.internal` | B-063 |
| Read an upload | `UploadBytes.read` + build rule | Reuse as-is | AC-1.18 |
| Page parameters | `PageQuery`, `PageQueryArgumentResolver` | **Extend once** (5.2) | B-054 |
| Start check | `MallocArenaCheck`, `StartupSettingsGuard.isStrict` | **Extend** (5.3) | B-066 |
| Photos in a web form | `useFileUploads`, `FileUploadList`, `shrinkImage`, `FileUpload multiple`, `FileLimits`, `fileChoiceProblem`, `acceptOf` | **Extend once** (6.1), then reuse with `PHOTO_FILE_LIMITS` (new constant: JPEG, PNG, 5 MB, 3 or 2 files) | B-068; AC-3.3 |
| Show a stored photo | web `StoredFile`, `AuthImage`, `useFilePicture`; mobile `StoredFile`, `AuthImage` (full screen, enlarges) | Reuse as-is | AC-4.3 |
| Take, choose, shrink a photo on the phone | none | **New (generic)** `usePhotoUploads`, `PhotoUploadList`, `pickPhoto`, `shrinkPhoto`, `photoCache` | D-2; F-011 later |
| File answer | `FileResponses.attachment` | Reuse as-is | AC-3.14 |
| Request size, lists | `RequestBodyLimit`, `RequestListGuard`, `@NoNullElements`, `RequestListRulesTest` | Reuse as-is (32 KB for the two JSON families) | AC-15.4, AC-16.5 |
| Text rules | `@SafeText(allowLineBreaks)`, `TextRules.strip`, `.length`, `.lines`; shared `stripSpaces`, `textLength`, `normaliseLineBreaks` | Reuse as-is | BR-9 |
| Text as text | web and mobile `NoticeText` | **Extend:** move to `components/text/PlainText` (web and mobile); `NoticeText` stays as a re-export | C-5; no copy |
| Search | `SearchText.contains`; `NotificationContacts.memberIdsByName` | Reuse as-is; **new small method** `FlatRecipients.flatIdsByLabel(text)` in the same shape **(new finding: no "flat ids by label" exists outside the flat list query)** | AC-6.3 |
| Save once | `RequestKeys.parse`, `RequestKeys.sha256` | Reuse as-is | R-14 |
| Locks | `AdvisoryLock.lock`; row lock pattern `findWithLockById` | Reuse; new `ComplaintLock` (person) | D-8 |
| Caller still allowed | `CallerCheck.requireStillAllowed` | Reuse as-is | AC-8.8 |
| Who lives where | `FlatRecipients.currentFlatIds`, `.currentRelations`, `.currentRelationsBetween`, `.labels`; `ResidenceLookup.currentFlatLabels` | Reuse as-is | BR-2, BR-4, AC-6.6 |
| People, names, roles, Active | `NotificationContacts.contacts`, `.membersWithRoles` | Reuse; **only the name and the roles are taken**, never the e-mail (AC-6.6) | Handlers list, names |
| Messages | `NotificationService.request`, `NotificationTypeDefinition`, `NotificationCategory.of`, `RecipientRule.societyRoles` / `persons`, `NotificationAudience`, `NotificationSourceAccess`, `NotificationReadState.markRead`, `Value.label` / `.text` / `.date` / `.omit` | Reuse | US-14 |
| Waiting pushes | `NotificationSourceGate`, `SourceChecks`, `DeliveryReason.SOURCE_CLOSED` | **Extend** (2.2) | D-3 |
| Job per society | Pattern of `FilePurgeJob` / `StoredFileStore` | Reuse the pattern | D-4 |
| Status policy, figures | Pattern of `ExpenseStatusPolicy`, `ExpenseFigures` | New in the same shape | D-8, C-6 |
| Number per society | `NumberSeries` / `bill_sequence` | **Not reused** (billing lock); own `complaint_counter` | D-9 |
| Audit | `AuditLog.record`, `AuditAction` | Extend: 17 actions | BR-19 |
| Permissions, matrix, menu | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, web `RequirePermission`, shared `MENU`, `visibleMenu` | Extend | D-13 |
| Isolation | `RlsInventoryIT.EXPECTED`, `RlsFixture`, `GuardRails` (`DIRECT_SQL_ALLOWED`, `NARROW_PATH_CALLERS`) | Extend: 6 lines, 3 rows | AC-16.1 |
| Dates | `BusinessTime.ASIA_KOLKATA`, `.today`, `Clock`, `MutableClock`, `TimeTravelSupport`; shared `formatDate`, `formatDateTime` | Reuse as-is | US-13 |
| Lists (UI) | web `ListPage`, `DataTable` (`stackOnSmall`), `FilterBar`, `SelectFilter`, `SearchFilter`, `DateFilter`, `Pagination`; mobile `ListScreen`, `ChoiceFilter`; shared `useListState` | Reuse as-is | S-55, S-58 |
| Forms, dialogs | `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `FormAlert`, `ConfirmDialog`, `TickField`, `DetailsList`, `CancelBillsDialog` (`reasonSchema`, `reasonLabel`, `onOpen`); mobile `ChoiceField`, `useSimpleForm`, `confirmAction`, `ExpenseDecisionSection` | Reuse as-is | S-56, S-57 |
| Stars | none | **New (generic)** `StarRating` (web and mobile `components/form`) | N-8; F-011 and F-017 can rate too |
| "Open" and push tap | shared `notificationTarget`; mobile `pushTarget`, `InboxItemScreen` (`?open=1`) | Extend: `COMPLAINT`, `COMPLAINT_LIST` | AC-4.8 |
| Test help | `NoticeApiSupport` (model), `NoticeTimingIT.residents`, `TestPhotos`, `TestStorage`, `FaultyObjectStore`, `NotificationTestSupport`, `RecordingPushSender`; e2e `logIn`, `checkScreen`, `picture`, `shot` | Reuse; `ComplaintApiSupport` as a twin | 10 |
| A complaint, its steps, photos, targets | none | **New (specific)** module `com.hsp.complaint` | The feature |

## 2. Generic opportunities
### 2.1 New shared building blocks (the developer adds each to `FEATURE_REGISTRY.md` in the task that builds it)
| Block | Place | For whom |
|---|---|---|
| `UploadTries` (tries of a person in an hour, shared by servers), `UploadTurns` (one file of a person at a time) | `com.hsp.common.storage.internal` | every upload address, old and new |
| Page limit in `PageQueryArgumentResolver`; `PageLimitWalkIT` (every list found from the API description) | `com.hsp.common.paging`; backend test | every list, also later ones |
| `NotificationSourceGate.closedFor` + `Waiting` | `com.hsp.notification.api` | every private Source (visitors F-014, bookings F-017) |
| `PlainText` | `web/src/components/text`, `mobile/src/components/text` | every free text of a person |
| `usePhotoUploads`, `PhotoUploadList`, `pickPhoto`, `shrinkPhoto`, `photoCache`; `multipart` with a phone file | `mobile/src/components/files`, `mobile/src/lib`, `packages/shared/api/files.ts` | F-011, F-014, F-017 |
| `PHOTO_FILE_LIMITS` (pictures only) | `packages/shared/validation/files.ts` | every form that takes photos but no PDF |
| `StarRating` | web and mobile `components/form` | F-011, F-017 |
| `FlatRecipients.flatIdsByLabel` | `com.hsp.flat.service` | every search "by flat label" outside the flat list |
| `tools/load-test/` | repository root | every later load run |

### 2.2 Changes inside `com.hsp.notification` (named for the Manager; ADR-016 amendment 2026-12-25)
| Change | Size | Why it is safe for the existing callers |
|---|---|---|
| `api.NotificationSourceGate`: `record Waiting(UUID sourceId, UUID memberId, String type, String requestKey)` and `default Set<Waiting> closedFor(String sourceKind, Collection<Waiting> waiting)` | about 15 lines | The default calls `closed(kind, ids)` and returns the waiting ones of closed Sources: `NoticeSourceGate` is not touched and answers as today |
| `delivery.SourceChecks.round`: builds the `Waiting` of each claimed Delivery, asks `closedFor` once per kind, `Round.of(c)` looks up the Delivery's own `Waiting` | about 20 lines changed | Same number of calls per batch; same `Answer` values; a failing gate still means `UNKNOWN` |
| `store.NotificationStore.ClaimedDelivery` + `requestKey`; the select of `claim(...)` joins `notification_request r on r.id = n.request_id` | 1 field, 1 join; the two shorter constructors stay and pass `null` | Existing tests build `ClaimedDelivery` through the shorter constructors |

Nothing else of F-010 changes: no rule kind, no codec, no planner, no quiet-hours, switch or limit code, no screen. Proof: the existing notification and notice ITs pass unchanged, plus `SourceGatePerPersonIT` with a test-only gate (two people, one Source, one closed).

---
## 3. API contract
Base `/api/v1`. Every address needs a login (401 without). Errors are RFC 7807 as everywhere. Lists answer with `PageResponse` and take `page`, `size`, `sort` through `PageQuery` (so B-054 holds for them, AC-16.8). JSON bodies of both families are limited to **32 KB** (`RequestBodyLimit`; 2,000 Devanagari characters are at most 12 KB when escaped). Every `POST`, `PUT` and `DELETE` below takes the header `Idempotency-Key` (R-14). **Amended 2026-12-25 (A-3):** each of them answers 409 `COMPLAINT_ALREADY_SAVED` when the key was used with other content; the tables below do not repeat it.

### 3.1 Endpoints
**Resident side: permission `COMPLAINTS_OWN`, then `ComplaintVisibility` (403 `COMPLAINTS_NOT_LINKED` without a current flat link; 404 for a complaint that is not the caller's or that he may no longer see). Answers are always the resident types.**
| # | Method, path | Request | Response | Errors beside 401, 403, 404 |
|---|---|---|---|---|
| R1 | `GET /my-complaints` | `show` = `NOT_CLOSED` (default), `CLOSED`, `ALL`; `q` (2 to 100); page, size | page of `ResidentComplaintListItem`, newest first | 400 |
| R2 | `POST /my-complaints` | `ComplaintForm` | 201 `ResidentComplaintView` | 400 (all field errors at once), 409 `COMPLAINT_OPEN_LIMIT`, 429 `COMPLAINT_DAILY_LIMIT` (`nextAt`), 404 `FILE_NOT_FOUND`, 413 |
| R3 | `GET /my-complaints/{id}` | | `ResidentComplaintView` | |
| R4 | `POST /my-complaints/{id}/comments` | `{ text, photoIds[0..2] }`; a body that names a `kind` other than `COMMENT` is refused (400), so a raiser can never write a note | 201 `ResidentComplaintView` | 400, 409 `COMPLAINT_CLOSED`, 409 `COMPLAINT_COMMENT_LIMIT`, 409 `COMPLAINT_PHOTO_LIMIT`, 429 `COMPLAINT_COMMENT_RATE` (`retryAfterSeconds`) |
| R5 | `POST /my-complaints/{id}/confirm` | `{ statusVersion, rating?: { stars, text? } }` (amended 2026-12-25, A-1: was `stateVersion`; the same in R6 and R7) | `ResidentComplaintView` | 400, 409 `COMPLAINT_CHANGED`, 409 `COMPLAINT_STEP_NOT_POSSIBLE` (`complaintStatus`; amended 2026-12-25, A-11: `status` is the HTTP status of every problem answer) |
| R6 | `POST /my-complaints/{id}/not-solved` | `{ statusVersion, reason }` | `ResidentComplaintView` | 400, 409 `COMPLAINT_CHANGED`, `COMPLAINT_STEP_NOT_POSSIBLE`, `COMPLAINT_REOPEN_LIMIT` |
| R7 | `POST /my-complaints/{id}/withdraw` | `{ statusVersion, reason? }` | `ResidentComplaintView` | 400, 409 `COMPLAINT_CHANGED`, `COMPLAINT_STEP_NOT_POSSIBLE` |
| R8 | `POST /my-complaints/{id}/rating` | `{ stars, text? }` | `ResidentComplaintView` | 400, 409 `COMPLAINT_ALREADY_RATED`, `COMPLAINT_RATING_NOT_POSSIBLE` |
| R9 | `GET /my-complaints/{id}/photos/{photoId}` | | the picture as a download (`FileResponses.attachment`) | 503 `FILE_STORAGE_UNAVAILABLE` |
| R10 | `DELETE /my-complaints/{id}/photos/{photoId}` | | 204 | 403 (not the caller's photo), 409 `COMPLAINT_CLOSED` |

**Handler side: permission `COMPLAINTS_MANAGE` (403 for everybody else, AC-6.8). Answers are the handler types.**
| # | Method, path | Request | Response | Errors |
|---|---|---|---|---|
| H1 | `GET /complaints` | `status` (repeatable), `category`, `about`, `assigned` = `ME`, `NONE` or a member id, `pastTarget`, `from`, `to` (days in India), `rating` = `LOW` (1 or 2), `MID` (3), `HIGH` (4 or 5), `NONE`; `q`; page, size, `sort` = `raisedAt` or `solveBy` | page of `HandlerComplaintListItem` | 400 |
| H2 | `GET /complaints/figures` | | `HandlerComplaintFigures { open, inProgress, resolved, pastTarget, unassigned, ratingAverage?, ratingCount }` (name amended 2026-12-25, A-11) | |
| H3 | `GET /complaints/{id}` | | `HandlerComplaintView` | 404 |
| H4 | `GET /complaints/handlers` | | `[{ memberId, name }]`, the people who can be assigned now | |
| H5 | `PUT /complaints/{id}/assignee` | `{ stateVersion, memberId or null }` | `HandlerComplaintView` | 400 (`memberId`: not a handler of this society, one answer for every reason), 409 `COMPLAINT_CHANGED`, `COMPLAINT_STEP_NOT_POSSIBLE` |
| H6 | `PUT /complaints/{id}/work-given-to` | `{ stateVersion, text (0 to 80) }` | `HandlerComplaintView` | 400, 409 |
| H7 | `POST /complaints/{id}/start` | `{ stateVersion }` | `HandlerComplaintView` | 409 |
| H8 | `POST /complaints/{id}/resolve` | `{ stateVersion, note (5 to 1,000) }` | `HandlerComplaintView` | 400, 409 |
| H9 | `POST /complaints/{id}/reopen` | `{ stateVersion, reason (5 to 200) }` | `HandlerComplaintView` | 400, 409 |
| H10 | `PUT /complaints/{id}/category` | `{ stateVersion, category }` | `HandlerComplaintView` | 400, 409 |
| H11 | `POST /complaints/{id}/entries` | `{ kind: NOTE or REPLY, text, photoIds[0..2] }`; **a body without `kind` is a NOTE** | 201 `HandlerComplaintView` | 400, 409 `COMPLAINT_CLOSED` (REPLY only), `COMPLAINT_COMMENT_LIMIT`, `COMPLAINT_PHOTO_LIMIT`, 429 `COMPLAINT_COMMENT_RATE` |
| H12 | `GET /complaints/{id}/photos/{photoId}` | | the picture as a download | 404, 503 |
| H13 | `POST /complaints/{id}/removals` | `{ target: TITLE, DESCRIPTION, ENTRY_TEXT, RATING_TEXT or PHOTO, targetId? (entry or photo), reason }`; the reason may be left out only for the caller's own photo of a complaint that is not closed | `HandlerComplaintView` | 400, 404 (no such entry or photo in this complaint), 409 `COMPLAINT_ALREADY_REMOVED` |

**Upload: `COMPLAINTS_OWN` or `COMPLAINTS_MANAGE` (403 `FORBIDDEN` with neither), then "handler, or has a current flat link" (403 `COMPLAINTS_NOT_LINKED`, nothing stored; AC-3.13).** **Amended 2026-12-25 (A-4):** both checks are the first statement of the service (`ComplaintVisibility.requireMayUpload` for U1, `requireEitherPermission` for U2); the annotation of U1 and U2 is `hasAuthority('PROFILE_OWN')`, which every login has, because the build rule of ADR-007 allows one permission in an annotation. The API description therefore shows `PROFILE_OWN` for these two addresses.
| # | Method, path | Request | Response | Errors |
|---|---|---|---|---|
| U1 | `POST /complaint-photos` (multipart, part `file`) | one picture | 201 `{ id, kind, width, height }` | 422 `FILE_REFUSED` (`reason`: EMPTY, TYPE, UNREADABLE, TOO_MANY_PIXELS), 413 `FILE_TOO_LARGE`, 409 `FILE_LIMIT_REACHED`, 429 `RATE_LIMITED`, 503 `FILE_STORAGE_UNAVAILABLE` |
| U2 | `DELETE /complaint-photos/{fileId}` | | 204 (an own file that nothing uses) | 404 |

19 list handlers exist today; R1 and H1 make 21, all through `PageQuery`.

### 3.2 Bodies and answers
`ComplaintForm { category, about: FLAT or COMMON_AREA, flatId?, place?, title, description, photoIds[0..3] }`.

**Resident types (the complete list of fields; `ResidentViewShapeTest` pins it):**
- `ResidentComplaintListItem { id, number, category, title?, about, flatLabel?, place?, status, closedHow?, raisedAt, lastUpdateAt }`
- `ResidentComplaintView { id, number, category, about, flatId?, flatLabel?, place?, title?, titleRemovedAt?, description?, descriptionRemovedAt?, status, closedHow?, closedAt?, raisedAt, lastUpdateAt, statusVersion, reopenedTimes, confirmUntil?, photos: ResidentPhoto[], timeline: ResidentEntry[], rating?: { stars, text?, textRemovedAt?, ratedAt }, actions: { comment, confirm, notSolved, withdraw, rate } }`
  **Amended 2026-12-25 (A-1):** `statusVersion` stands where `stateVersion` stood; no resident type has a field `stateVersion`. `lastUpdateAt` is always the `at` of the last line of `timeline`.
- `ResidentEntry { id, kind, at, by: YOU, COMMITTEE or SYSTEM, text?, textRemovedAt?, photos: ResidentPhoto[] }` with `kind` one of RAISED, STARTED, RESOLVED, REOPENED_BY_RAISER, REOPENED_BY_HANDLER, CONFIRMED, WITHDRAWN, AUTO_CLOSED, RATED, COMMENT
- `ResidentPhoto { id?, place, kind?, width?, height?, state: THERE, REMOVED or EXPIRED, mine }` (`id`, `kind`, sizes only while `THERE`)

**Handler types:** `HandlerComplaintListItem` = the resident list item + `raisedBy { memberId, name }, assignee? { memberId, name }, wasAssignedTo? (name of an assignee who is no handler any more), solveBy, pastTarget, commentCount, ratingStars?`. `HandlerComplaintView` = the fields of the resident view (so `statusVersion` too, for the raiser's steps of a handler who raised it; amended 2026-12-25, A-1) + **`stateVersion`** (for H5 to H10) + `raiser { memberId, name, flats: [{ label, relation }], mark: NONE, LEFT_FLAT or LEFT_SOCIETY }, assignee?, wasAssignedTo?, assignedBy?, assignedAt?, workGivenTo?, answerBy, firstAnswerAt?, answerMet?, solveBy, pastTarget, isRaiser, commentCount, noteCount, timeline: HandlerEntry[], actions: { assign, workGivenTo, start, resolve, reopen, changeCategory, reply, note, remove } + the raiser's actions when isRaiser }`. `HandlerEntry { id, kind (all 18), audience, at, actor? { memberId, name }, text?, textRemovedAt?, round, oldCategory?, newCategory?, assignee?, solveBy?, targetMet?, removedKind?, refEntryId?, reason?, removedCount?, photos }`.

**No type of either family has a mobile number or an e-mail address** (AC-6.6; pinned by `ComplaintApiShapeTest` over the OpenAPI schema names `Complaint*`, `Resident*`, `Handler*`).

### 3.3 Validation (server; the forms have the same rules from `packages/shared/validation/complaints.ts`)
Every text: `TextRules.strip` first, line breaks to U+000A, length in characters (`TextRules.length`), `@SafeText` (no control or format characters; line breaks only where named). Nothing is refused for its first character and nothing is changed: `<script>`, `**bold**`, `=1+1` are stored as typed (AC-2.5).
| Field | Rule | Error key |
|---|---|---|
| category | one of the 11 | `validation.required` / `validation.invalid` |
| about, flatId | `FLAT` needs a flat the caller has a current link to (checked under the person lock); `COMMON_AREA` allows none | `validation.complaint.flat` (one text for every reason, AC-2.7) |
| place | 0 to 80, one line; only with `COMMON_AREA` | `validation.size` |
| title | 3 to 120, one line | `validation.size`, `validation.text` (amended 2026-12-25, A-11: there is no key `validation.safeText`) |
| description | 10 to 2,000, line breaks | same |
| comment, note | 1 to 1,000, line breaks | same |
| resolution note 5 to 1,000 (line breaks); "not solved" 5 to 500; handler reopen 5 to 200; withdraw 0 to 200; removal 5 to 200; "Work given to" 0 to 80, one line; rating text 0 to 500 (line breaks) | | same |
| stars | 1 to 5 | `validation.range` |
| photoIds | size first (`RequestListGuard`), no empty element, no id twice; each must be the caller's own unattached `COMPLAINT_PHOTO` file, else `FILE_NOT_FOUND` for every reason (AC-3.10) | `validation.size`, `validation.invalid`, `validation.duplicate` |
| stateVersion | required for H5 to H10 (amended 2026-12-25, A-1) | `validation.required` |
| statusVersion | required for R5 to R7; 0 or more | `validation.required`, `validation.range` |
| page × size | at most 2,147,483,647 (B-054) | `validation.page.max` at `page` |

### 3.4 New error codes (texts in `messages*.properties` and shared `errors.*`, three languages)
| Code | Status | Text (English) |
|---|---|---|
| `COMPLAINTS_NOT_LINKED` | 403 | Complaints appear here once the committee has linked you to your flat. |
| `COMPLAINT_CHANGED` | 409 | This complaint was changed by someone else. Please open it again. |
| `COMPLAINT_STEP_NOT_POSSIBLE` | 409 | This is not possible for a complaint that is {status}. |
| `COMPLAINT_CLOSED` | 409 | This complaint is closed. |
| `COMPLAINT_DAILY_LIMIT` | 429 | You can raise at most 5 complaints in 24 hours. The next one is possible after {nextAt}. |
| `COMPLAINT_OPEN_LIMIT` | 409 | You have 10 complaints that are not closed. Wait until one is closed, or add a comment to one of them. |
| `COMPLAINT_REOPEN_LIMIT` | 409 | You have reopened this complaint twice. If the problem is still there, raise a new complaint and name {number}. |
| `COMPLAINT_COMMENT_RATE` | 429 | Too many comments. Try again after {time}. |
| `COMPLAINT_COMMENT_LIMIT` | 409 | This complaint has reached 100 comments. Raise a new complaint if needed. |
| `COMPLAINT_PHOTO_LIMIT` | 409 | This complaint already has 15 photos. |
| `COMPLAINT_ALREADY_RATED`, `COMPLAINT_RATING_NOT_POSSIBLE` | 409 | You have already rated this complaint. / This complaint cannot be rated. |
| `COMPLAINT_ALREADY_REMOVED` | 409 | This was removed already. |
| `COMPLAINT_ALREADY_SAVED` (added 2026-12-25, A-3; built in T-10) | 409 | This form was already sent with other values. Please open the form again. |
The form of a complaint shows `FILE_REFUSED` / `TYPE` as "Only photos (JPEG or PNG) can be attached to a complaint." (a text of the complaint screens, chosen by `PHOTO_FILE_LIMITS`; the code of the server is the existing one).

## 4. Data model
Migrations: **`V24__upload_attempts.sql`** (T-1) and **`V25__complaints.sql`** (T-7). The drafts in `design-sql/` were applied and tried (0.3); **copy them unchanged**, and if a change is needed, say so in the dev notes.

| Table | What | Grants | Notes |
|---|---|---|---|
| `upload_attempt` | one row per upload try: society, member, moment | S, I | technical, no entity; index `(society_id, member_id, attempted_at DESC)`; purged after 24 hours by `hsp_rls.purge_upload_attempts()` |
| `complaint` | the complaint and its state now | S, I, U | `state_version`; `number` unique per society; `category` CHECK of 11; `about` with flat or place; title and description nullable with `…_removed_at`; status and `closed_how` with CHECKs; assignee triple; `answer_by`, `first_answer_at`, `solve_from`, `solve_by`, `resolved_at`, `round`, `raiser_reopen_count` (0 to 2); `last_public_at`; `comment_count` + `note_count` ≤ 100; `photo_count` ≤ 15; rating; `request_key`, `request_hash`; generated `search_text` |
| `complaint_entry` | everything that happened: history, comments, internal notes | S, I, U | 18 kinds; **`audience` ALL or HANDLERS fixed by kind in a CHECK**; who may do which kind in a CHECK; text lengths per kind; removal fields; `request_key` unique when set |
| `complaint_photo` | which stored file belongs where | S, I, U | `id` = `stored_file.id` (FK); `entry_id` NULL for the complaint's own; `audience`; place 1 to 3 or 1 to 2; JPEG or PNG only; `removed_how` AUTHOR, COMMITTEE, RETENTION |
| `complaint_reminder` | a reminder was made for (complaint, kind, target moment) | S, I | unique on the three: the "once" of AC-13.8 to AC-13.10 |
| `complaint_counter` | last number of the society | S, I, U | D-9 |

Indexes of `complaint` (each with its use in the draft): `ux_complaint_number`, `ux_complaint_request`, `ix_complaint_raiser (society, raised_by, raised_at DESC, id)`, `ix_complaint_list (society, raised_at DESC, id)`, `ix_complaint_open (society, status, solve_by) WHERE status <> 'CLOSED'`, `ix_complaint_assignee … WHERE status <> 'CLOSED'`, `ix_complaint_rated`, `ix_complaint_photos_kept … WHERE status = 'CLOSED' AND photo_count > 0`, `ix_complaint_clock (society) WHERE status <> 'CLOSED' OR photo_count > 0`. For 6,000 residents and 50,000 complaints: 0.3.

Row-level security, policy `society_isolation` and grants for all six tables are in the same migration; **no table has `DELETE`**. `RlsInventoryIT.EXPECTED` gets `upload_attempt` (`"S"`, policy, `"SI"`) in T-1 and the five complaint tables in T-7 (`"SIU"`, `complaint_reminder` `"SI"`). Functions: `hsp_rls.purge_upload_attempts()` (X-11), `hsp_rls.societies_with_complaint_work()` (X-12); `GuardRails.DIRECT_SQL_ALLOWED` gets `UploadTries` and `ComplaintStore`, `NARROW_PATH_CALLERS` the two callers.

**Storage rows:** purpose `COMPLAINT_PHOTO`; owner type `COMPLAINT` (owner id = complaint id) or `COMPLAINT_ENTRY` (owner id = entry id). No change of `stored_file`.

## 5. Backend components
### 5.1 B-063: upload tries (`com.hsp.common.storage`) — T-1
```
FileStorageService.upload(policy, caller, bytes)            // signature unchanged
  requireNoTransaction
  tries.take(member)                     // NEW, first: own transaction
        AdvisoryLock "file-upload:<society>:<member>"
        newest 60 rows of the member with attempted_at > now - 1 h   (index walk)
        60 found -> 429 RATE_LIMITED, retryAfterSeconds = oldest of them + 1 h - now + 1; nothing written
        else insert (id, society, member, clock.instant()); commit
  empty -> FileRefusal EMPTY; too large -> FILE_TOO_LARGE; requirePending (the 20 unattached, as today)
  turns.oneAtATime(member, () -> check.check(bytes, policy))   // NEW: wait up to 5 s, else 503
  ... the rest as today (row under the lock with the pending count again, store, mark stored)
```
- `UploadTries` (`internal`, `JdbcClient`, on `DIRECT_SQL_ALLOWED`): `take(UUID member)`, `purge()`. The time is `Clock` of the application, so `MutableClock` moves the hour in tests.
- `UploadTurns` (`internal`, in memory): a map member → fair `Semaphore(1)` with a use count, the entry removed when nobody waits. No database call.
- `requireRoom` loses its hourly part (`uploadTimes` goes; the tries are a superset of the stored rows) and keeps the count of unattached files. `MAX_UPLOADS_PER_HOUR` moves to `UploadTries`.
- `FilePurgeJob.runOnce` calls `tries.purge()` once, before the societies; a failure is logged and does not stop the file work.
- **What the tests must show (all named in 9):** the 61st try after 60 refused ones is 429 within 1 s and `FileUploadCheck.check` was called exactly 60 times; tries at four purposes share one count; a 429 adds no row; 20 threads × 5 rounds of one person let exactly 60 through to the check; two `FileStorageService` instances on one database (the "two servers") together let 60 through; a try whose upload later fails in the storage (`FaultyObjectStore`) still counts; a try that waited for a turn and got 503 counts; `purge` deletes only rows older than 24 hours; with the clock moved 61 minutes the person can upload again; **every F-007 and F-008 file test passes unchanged** except the ones that pinned "60 stored files" (list them, AC-1.19).

### 5.2 B-054: page numbers (`com.hsp.common.paging`) — T-2
In `PageQueryArgumentResolver.resolveArgument`, after the range checks: `if ((long) page * size > Integer.MAX_VALUE) errors.add(new FieldViolation("page", "validation.page.max"))`. One place; every list uses `PageQuery` (checked: 19 handlers, none reads `page` itself). A `ValidationFailedException` is answered 400 without a log line. New text `validation.page.max` ("This page does not exist.") in three languages.

`PageLimitWalkIT`: reads `/v3/api-docs`, takes every `GET` operation with the query parameters `page` and `size`, fills path ids with a random UUID and required query parameters by their schema type, logs in once, and asserts for each: `page=2147483647&size=100` → 400, `VALIDATION_FAILED`, an error at `page`, under 1 s, and nothing at ERROR level and no stack trace in the captured log; `page=21474836&size=100` (2,147,483,600) and `page=2147483647&size=1` → no 5xx and no error at `page`, and for a list without a path id exactly 200 with no items (R-3). **A second assert makes the walk complete:** the set of handler methods with a `PageQuery` parameter (from `RequestMappingHandlerMapping`) equals the set found in the API description, so a list that forgets `@PagingParameters` fails the build. `NoticeTesterIT.knownGap_aPageNumberBehindEveryListIsAServerError` is turned round (new name, asserts the 400).

### 5.3 B-066: refuse to start (`com.hsp.common.storage.internal.MallocArenaCheck`) — T-3
`static Optional<String> problem(boolean strict, String os, String value, boolean operatorCommand)`: empty when not strict, not Linux, an operator command, or the value is 1 or 2 after `trim`; else the message "The server does not start: the environment variable MALLOC_ARENA_MAX must be 1 or 2 (recommended 2). See README, File storage." (the value is not repeated). The bean throws `IllegalStateException` with it from `afterPropertiesSet` (during the build-up, R-4); the listener on "ready" goes. Unit tests, one per case: missing, empty, `abc`, `0`, `3`, `8`, ` 2 ` (starts), `1`, `2`; profile `local`, `test`, `dev`; `Windows 11`, `Mac OS X`; `hsp.command=setup` and `change-mobile`; and one test that the bean really throws. README "File storage" and the comments in `application.yml` say "refuses to start". The ADR remark is written (amendment D).

### 5.4 Module `com.hsp.complaint` (`controller / service / repository / dto / entity`)
| Class | Responsibility |
|---|---|
| `entity`: `Complaint`, `ComplaintEntry`, `ComplaintPhoto`, enums `ComplaintCategory`, `ComplaintAbout`, `ComplaintStatus`, `ClosedHow`, `EntryKind` (with its fixed `audience()`), `EntryAudience`, `ActorSide`, `RemovedHow`, `ReminderKind` | `Complaint` has small methods for each step (`start`, `resolve`, …) that change the fields together and raise `stateVersion`; no setter for `status` |
| `ComplaintTargets` | **The only place with the hours and days** (C-8): `rule(category)` → `(answerHours, solveDays)`; `remindsDayBefore(category)` = solve days ≥ 7 |
| `ComplaintTargetTimes` | Pure time arithmetic in Asia/Kolkata (D-10) |
| `ComplaintStatusPolicy` | Pure: `allowed(action, status, side)`, `next(action)`; the table of BR-6 and of AC-7.1, AC-7.3, AC-8.5, AC-10.1, AC-10.6, AC-11.3, AC-12.1 |
| `ComplaintRules` | Text and form validation (3.3), all errors at once |
| **`ComplaintVisibility`** | C-1. `enum View { HANDLER, RAISER }`. `static Optional<View> viewOf(PersonFacts p, Complaint c)`: HANDLER when `p` is Active and has `COMPLAINTS_MANAGE`; else RAISER when `p` is Active, has `COMPLAINTS_OWN`, is `c.raisedBy` and has a current link to `c.flatId` (flat complaint) or to any flat (common area); else empty. `access(caller)` (403 `COMPLAINTS_NOT_LINKED` for the resident family when no flat), `find(caller, id, family)`, `findForUpdate(…)` (row lock first, then the same decision), `mine(caller)` (predicate of R1: `raisedBy = me and (flatId in myFlats or about = COMMON_AREA)`, nothing when no flat), `viewsOf(memberIds, complaint)` and `viewsOf(pairs)` for people who are not the caller (roles and status from `NotificationContacts.contacts`, links from `FlatRecipients.currentRelationsBetween` and `ResidenceLookup.currentFlatLabels`: three reads for any number of people) |
| `ComplaintHandlers` | The Active members whose roles give `COMPLAINTS_MANAGE`, with name and "is Society Admin"; one read per request; `isHandler(memberId)` for the assignee (AC-7.4, AC-7.5) |
| `ComplaintLock` | `person(memberId)` (D-8) |
| `ComplaintRaiseService` | R2 (5.4.1) |
| `ComplaintHandlerService` | H5 to H10 |
| `ComplaintRaiserService` | R5 to R8 |
| `ComplaintEntryService` | R4, H11: comments and notes, limits, first answer |
| `ComplaintRemovalService` | H13, R10 |
| `ComplaintPhotos` | Policies, owner types, `upload`, `discard`, `attach` (inside the caller's transaction), `download` (visibility, then the photo row of exactly this complaint, its audience against the view, then `FileStorageService.read`), `expire` (D-12) |
| `ComplaintQueryService` | R1, R3, H1, H3, H4; marks the caller's Inbox items Read (R-13) |
| `ComplaintViews` | Builds the two view types and the `actions` from `ComplaintStatusPolicy`; the only place that turns an actor into "You", "Committee" or a name |
| `ComplaintFigures` | C-6 |
| `ComplaintAudit` | BR-19: 17 actions, ids, codes and counts only; the removal reason through `TextRules.replaceUnsafe` |
| `ComplaintNotificationTypes`, `ComplaintNotifications`, `ComplaintNotificationAudience`, `ComplaintRecipients`, `ComplaintSourceAccess`, `ComplaintSourceGate`, `ComplaintMessageKeys` | Section 8 |
| `ComplaintClockJob`, `ComplaintStore` | Section 8; `ComplaintStore` is the one direct-SQL class (the counter upsert, the narrow function, the `SKIP LOCKED` claims, the reminder insert) |
| `repository`: `ComplaintRepository` (`findWithLockById`), `ComplaintEntryRepository` (**`publicTimeline(complaintId)` reads `audience = ALL` only; `fullTimeline` is used by the handler view only**), `ComplaintPhotoRepository` (the same pair) | |

#### 5.4.1 Raise (R2), one transaction
1. Body limit, validation (all errors).
2. `ComplaintLock.person(me)`. A complaint with this `Idempotency-Key`: same hash and mine → answer with it; other hash → 409 `COMPLAINT_ALREADY_SAVED` (A-3; the hash holds the person, so the key of somebody else is "other content").
3. `CallerCheck.requireStillAllowed(caller, COMPLAINTS_OWN)`; my current flats (`FlatRecipients.currentFlatIds`): none → 403; `FLAT` with a flat that is not among them → 400 at `flatId`.
4. Limits: 5 raised in the last 24 hours (429 with `nextAt` = the fifth newest + 24 h), 10 not closed (409). Both hold under requests at the same moment because of step 2. **Amended 2026-12-25 (A-2, Q30):** the 5 count every complaint the person raised; the 10 count his complaints that are not closed **and that he may see now as their raiser**: `ComplaintVisibility.countMineNotClosed(caller)`, the predicate of `mine` plus `status <> CLOSED`, with the flats read again in step 3. The count lives in `ComplaintVisibility` because it asks who raised a complaint and about which flat (C-1); a handler who raises is counted by the same raiser rule, not by what he sees as a handler.
5. Number (`ComplaintStore.nextNumber`), targets (`ComplaintTargets`, `ComplaintTargetTimes`), `Complaint` with status OPEN, entry `RAISED`.
6. Photos (slice 3): `ComplaintPhotos.attach` → `FileStorageService.attach` (all or nothing; a wrong id is `FILE_NOT_FOUND` and nothing is saved), `complaint_photo` rows, `photo_count`.
7. `ComplaintAudit.raised` (category, about, number of photos); `ComplaintNotifications.raised` (one outbox row, key `c:<id>:raised`). The storage is never called here; the messages are made by the worker (AC-2.10).

#### 5.4.2 A step on a complaint (H5 to H10, R5 to R7), one transaction
`findForUpdate(caller, id)` (row lock, then visibility: 404 or the view) → an entry with this `Idempotency-Key` in this complaint: answer with the state as it is → `CallerCheck.requireStillAllowed` → for raiser steps "caller is the raiser" (else 403, AC-9.8) → `stateVersion` equal (else 409 `COMPLAINT_CHANGED`) → `ComplaintStatusPolicy` (else 409 `COMPLAINT_STEP_NOT_POSSIBLE`) → the change, the entry (with the key), `stateVersion + 1`, targets where the step says so → audit → notification request with the key `c:<id>:e:<entry id>`. So of two steps at the same moment the second waits for the row, then meets a changed `stateVersion`; nothing of it is stored and no message is made (AC-7.6, AC-8.7, AC-9.9).

**Amended 2026-12-25 (A-1, A-3). The paragraph above stands with these four points:**
1. **Which number is compared.** H5 to H10: the body's `stateVersion` against `complaint.state_version`. R5 to R7: the body's `statusVersion` against `ComplaintStatusPolicy.statusVersion(status, round)` of the locked row, for every caller of the resident family, also a handler who is the raiser. A raiser's step never reads `state_version` to decide anything.
2. **What is raised.** Every step that changes the status raises `state_version` by one, whoever does it (handler, raiser, clock job); so do assign, unassign, "Work given to" and a category change. Nothing raises `statusVersion`: it follows from status and round.
3. **`last_public_at`** is set by a step only when the step writes an entry with audience `ALL` (start, resolve, both reopenings, confirm, withdraw, automatic closing, rating, comment), to the moment of that entry. Assign, unassign, "Work given to", a category change, a note, a removal and the deletion of photos leave it alone.
4. **The key.** One read by key in the whole society (`ComplaintEntryRepository.findByRequestKey`; the unique index `ux_complaint_entry_request` is per society), after the row lock and before the version is compared. Found, and it is an entry of **this complaint** by **this person** with the **same hash** → 200 with the complaint as it is now in the caller's family, nothing done, no message. Found otherwise → 409 `COMPLAINT_ALREADY_SAVED`; the answer names no complaint and no entry. The hash is `RequestKeys.sha256` over the kind of step, the complaint id, the member id and the content of the body **without** the version number, so the repeat of a step is recognised although its own first run changed the numbers. The same holds for R4, H11, H13, R8 and R10.

Targets per step: `start`, `resolve` and a handler's REPLY set `first_answer_at` once; `resolve` writes `target_met = now ≤ solve_by` into its entry and sets `resolved_at`; every reopening sets `solve_from = now`, a new `solve_by`, `round + 1` and clears `resolved_at`; a category change computes `answer_by` again from `raised_at` while there is no first answer, and `solve_by` again from `solve_from`.

#### 5.4.3 Comment or note (R4, H11), one transaction
`ComplaintLock.person(me)` → `findForUpdate` → key → kind: a resident address always writes COMMENT with side RAISER; H11 writes NOTE unless the body says REPLY; side HANDLER → policy (COMMENT and REPLY not when CLOSED; NOTE always) → limits: 20 comments and notes of this person in the last hour (429), 100 on the complaint (409), photos 2 here and 15 in all (409) → entry, counters and, for a comment, `last_public_at` (a note changes nothing the raiser can see) → photos → audit (`COMMENT_ADDED` or `NOTE_ADDED` with the number of photos) → for a comment the request of D-7. No message for a note.

### 5.5 Build rules (ArchUnit / tests)
1. `com.hsp.complaint..` depends on none of `billing`, `expense`, `notice` (C-7).
2. Outside `ComplaintVisibility`, `ComplaintViews` and the repositories, no class of the module calls `Complaint.getRaisedByMemberId`, `getFlatId` or `ComplaintEntry.getAudience` in a condition; the controllers of the resident family may only return types whose name starts with `Resident` (reflection test over the handler methods).
3. `ResidentViewShapeTest`: the field names of `ResidentComplaintListItem`, `ResidentComplaintView`, `ResidentEntry`, `ResidentPhoto` are exactly the lists of 3.2. A new field fails the build until the list is changed on purpose. **Amended 2026-12-25 (A-1):** the list of `ResidentComplaintView` holds `statusVersion` and not `stateVersion`; the guard rail `COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL` also forbids `Complaint.getStateVersion` (its bad example reads it).
4. The existing rules stay green without a new exception: `UploadBytes` only (AC-1.18), storage `internal`, `RequestListRulesTest`, direct SQL list.

### 5.6 Logging
Ids only: complaint id, member id, entry id. Never the number together with a name, never a title, text, flat label, place or file name (AC-16.4). `ComplaintClockJob` logs counts per run.

## 6. Front-end (web + mobile)
### 6.1 B-068: a failed file stays (`web/src/components/files/useFileUploads.ts`) — T-4
`add(files)`: failed items are **kept**. For each chosen file: an item with a problem and the same `localName` is replaced in its place by the new try; otherwise the file is added at the end. `free` counts the places that items without a problem use, as today; a file beyond the limit becomes an item with `TOO_MANY` as today. `confirmSave()` is unchanged, so "Save" stays refused while any failed item is in the list, in every order of choosing. Tests: `useFileUploads.test.ts` (failed, then another file → both in the list and `confirmSave()` false; same name again → one item, uploaded; remove → gone; a `TOO_MANY` item stays until removed) and one new step in each of `web/e2e` expense and notice flows (choose a bad file, choose a good one, press "Save" → nothing saved, the bad file named; remove it → saved). The dev notes then mark F-008 AC-1.13, AC-3.8 and F-007 AC-1.8, AC-2.12 as passing in full.

### 6.2 Shared (`packages/shared`) — T-24
`api/complaints.ts` (one function per endpoint, types from the regenerated `schema.d.ts`; `uploadComplaintPhoto(client, file)` through `multipart`) and hooks; `validation/complaints.ts` (zod, the rules of 3.3 with `stripSpaces` and `textLength`); `validation/files.ts` `PHOTO_FILE_LIMITS`; `format/complaints.ts` (`complaintNumber(1042)` = `C-1042`, status and closing words, "Past target"); `auth/menu.ts`: "My complaints" (`/my-complaints`, `COMPLAINTS_OWN`) and "All complaints" (`/complaints`, `COMPLAINTS_MANAGE`) (A-9, 2026-12-25: this name stays, AC-4.1 is corrected, default Q31); `notificationTarget`: `COMPLAINT` → `/complaints/{id}`, `COMPLAINT_LIST` → `/complaints?pastTarget=true`; i18n `complaints.*`, `complaintCategory.*`, `notificationType.COMPLAINT_*`, `notificationCategory.COMPLAINTS`, `errors.COMPLAINT_*` in en, hi, mr (drafts, Q22).

### 6.3 Web (`web/src`) — T-25 to T-27
Routes: `/my-complaints` (S-55), `/my-complaints/new` (S-56), `/complaints` (S-58), `/complaints/[id]` (S-57: handler view when `me.permissions` has `COMPLAINTS_MANAGE`, else the resident view; when the handler call is refused it tries the resident call once, then "This is no longer available").
| Screen | Built from |
|---|---|
| S-55 `MyComplaintsScreen` | `ListPage` with `renderRows` (two-line rows that wrap), `SelectFilter` (Not closed, Closed, All), `SearchFilter`, `useListState`; the three states of AC-4.5; for 403 `COMPLAINTS_NOT_LINKED` the text of AC-2.8 and no button |
| S-56 `ComplaintFormScreen` | `FormField`, `NativeSelect` (category), radio "About" with `NativeSelect` of my flats (`/my-flats`; one flat is chosen already), `TextField`, `TextAreaField` with the count, `useFileUploads` + `FileUploadList` + `FileUpload multiple` with `PHOTO_FILE_LIMITS` (the chooser offers the camera on a phone browser), the three fixed lines (AC-2.1, AC-15.6), `newRequestKey()` once per opened form |
| S-57 `ComplaintScreen` | `DetailsList` head, `PlainText`, `StoredFile` / `AuthImage` for photos (alt "Photo n of the complaint"; places for removed, deleted and "cannot be shown right now"), `ComplaintTimeline` (one component, two entry renderers by view), the question of AC-9.1, `StarRating`, `CancelBillsDialog` as the reason dialog for "not solved", withdraw, resolve, reopen and removals, `ConfirmDialog` |
| S-57 handler parts | `AssignDialog` (H4, "Assign to me"), "Work given to" with its hint, target lines with "met" / "Past target" as words, `HandlerEntryBox`: two radio choices that look different, **"Internal note" chosen at the start**, the button reads "Save note" or "Send to the resident" (AC-10.4); "Change category"; "Remove" at each text and photo (web only) |
| S-58 `AllComplaintsScreen` | `ComplaintFiguresBar` (each number a button that sets the filter), `ListPage` + `DataTable` (`stackOnSmall`), `FilterBar` with status (several), category, about, assigned, "Past target only", two `DateFilter`s, rating, `SearchFilter`; sort by raised and "Solve by" |
Statuses and marks are words (N-8). No export, no print (AC-6.10). `noHtmlInComplaints.test.ts` as for notices.

### 6.4 Mobile (`mobile`) — T-28 to T-31
New dependencies through `npx expo install`: `expo-image-picker`, `expo-image-manipulator` (ADR-017 amendment E). Plugin entry for the picker in `app.config.ts` (amended 2026-12-25: the repository has no `app.json`): camera text, photo text, microphone off.
| Piece | What it does |
|---|---|
| `src/lib/pickPhoto.ts` | `takePhoto()`: asks the camera permission now; refused → `{ refused: 'camera', canAskAgain }`; else `launchCameraAsync` (pictures, no editing, no base64, no EXIF). `choosePhoto()`: `launchImageLibraryAsync` (one picture, same options), no permission asked |
| `src/lib/shrinkPhoto.ts` | D-2 rule 1: always through the manipulator, longer side at most 2,000, JPEG 0.8, then 0.6, else "too large"; releases the contexts. **Amended 2026-12-25 (A-10):** the limit is given when the picture is read, `ImageManipulator.manipulate(uri, { maxWidth: 2000, maxHeight: 2000 })`, with no `resize` step, so a large photo is never whole in the memory and a small one is never enlarged. It also makes the tiny preview (160 pixels, kept in memory as a `data:` address), because the copy is deleted |
| `src/lib/photoCache.ts` | Remembers every copy it was given; `forget(uri)` after an upload ended or an item was removed; `forgetAll()` when the form is left and at logout; `sweep()` at the start of the app deletes what a crash left in the two cache folders of the modules. **Amended 2026-12-25 (A-11):** the names are `rememberPhoto`, `forgetPhoto`, `forgetAllPhotos` (the sweep is part of it); `photoFile(uri)` gives the part of the upload. After a failed upload the small copy stays for "Try again" until removal, leaving the form, logout or the next start |
| `src/components/files/usePhotoUploads.ts`, `PhotoUploadList.tsx` | The twin of `useFileUploads`: `items`, `add('camera' or 'gallery')`, `retry(key)`, `remove(key)`, `busy`, `notUploaded`, `saveRefused`, `confirmSave()`, `fileIds`; one upload after the other; a failed photo stays with its message and "Try again" (AC-3.9) |
| Screens | `MyComplaintsScreen` (`ListScreen`, `ChoiceFilter`), `ComplaintFormScreen` (`ChoiceField`, `useSimpleForm`, "Add photo" → "Take a photo" / "Choose from gallery" through `confirmAction`-style choice), `ComplaintScreen` (resident and handler view; `PlainText`, `StoredFile`, `StarRating`, reason input as `ExpenseDecisionSection`), `AllComplaintsScreen` (filters: status, "Assigned to me", "Unassigned", "Past target only"). Handler actions on the phone: assign, start, resolve, reply, note. Not on the phone: category change, removals of texts or other people's photos, the other filters. **Amended 2026-12-25 (A-8, Q32):** "Reopen" and changing "Work given to" are not on the phone either; "Work given to" is shown as text. The status filter takes one status. A question before a step is a panel in the page |
| Push tap | `pushTarget` → Inbox item with `?open=1` → `/complaints/{id}` (as F-008 R-6); logged out → login first (existing return path) |
`mobile/src/lib/noOtherStorage.test.ts` is changed on purpose: `photoCache.ts` and `shrinkPhoto.ts` may use the file system, nothing else.

**What can be tested without a device:** every rule of the pieces above with the three Expo modules replaced by Jest stand-ins: the permission is asked only on "Take a photo"; a refusal shows the explanation and the form can still be sent; the manipulator is called for every photo, always with the limits of 2,000 pixels for reading and always with JPEG (amended 2026-12-25, A-10: no `resize` call); a 12-megapixel, a 50-megapixel and a HEIC asset (by its type and sizes) each lead to one upload of the manipulator's result and never of the picker's address; the second try at 0.6; the copies are deleted in all four situations; the body of the upload is a phone file part named `photo.jpg` whose content is the bytes of the small copy (`PhoneFile`, A-10); all screens with React Native Testing Library. **What stays DC-14:** the real camera, chooser and permission dialogs, real HEIC and 50-megapixel pictures, orientation, memory of the phone, readability on the two phones.

## 7. Security design
### 7.1 Permissions (`Permission`, `RolePermissions`; the apps read `me.permissions`)
| Permission | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| `COMPLAINTS_OWN` | – | – | – | ✓ | ✓ | ✓ |
| `COMPLAINTS_MANAGE` | ✓ | – | ✓ | – | – | – |
A committee person with a current flat link has a resident role too (ADR-009) and so `COMPLAINTS_OWN`. A Treasurer without a flat has neither: no menu item, 403 everywhere (AC-5.8, AC-2.8).

### 7.2 Endpoints and data
| Endpoint / data | Who can access | Scoping rule |
|---|---|---|
| R1, R3, R9 | `COMPLAINTS_OWN` + a current flat link | `ComplaintVisibility.mine` / `find`: the caller raised it, and is linked to its flat (flat complaint) or to any flat (common area). Society by row-level security |
| R2 | the same | the flat must be one of the caller's current flats; limits under the person lock |
| R4 to R8, R10 | the same, and the caller is the raiser of this complaint | `findForUpdate`; status by the policy |
| H1 to H13 | `COMPLAINTS_MANAGE` | every complaint of the caller's society; the assignee must be a handler of the same society |
| U1, U2 | `COMPLAINTS_OWN` with a flat, or `COMPLAINTS_MANAGE` (decided in `ComplaintVisibility`, not in the annotation: A-4, ADR-007 amendment 2026-12-25) | a file belongs to its uploader until it is attached; purpose `COMPLAINT_PHOTO` only |
| A photo | whoever may see the record it belongs to | the photo row must name exactly this complaint; `HANDLERS` photos only in the handler family; then the storage checks owner type and id again |
| Internal notes, their photos and count, assignee, "Work given to", targets, handler names, removal reasons, the raiser's flats and relation | handlers | not in any resident type (C-2) |
| Mobile number, e-mail | nobody through a complaint address | not in any type (AC-6.6) |
| Messages | recipients chosen at processing time by `ComplaintRecipients`; a waiting push checked again per person by `ComplaintSourceGate` | number, category, kind of event, last day or a count; nothing else (AC-14.7) |
| Job | system, per society through `SocietyContext.runAs` | the narrow function returns society ids only |

### 7.3 Other rules
- **Checked at every request, nothing remembered:** permissions come from the database for this request (ADR-006); links and the handler set are read in the request; inside a write they are read again after the lock.
- **One answer for "not yours" and "not there":** 404 with the same body and, as far as the code path allows, the same work (the complaint is loaded by id in both cases).
- **Texts are data:** stored as typed, never formatted, never a link, never HTML (C-5); the content security policy of the web app is not touched.
- **Photos:** kind by content, re-encoded without metadata, a made name, download with `no-store` and `nosniff` (ADR-017 rules 5 to 7). PDF is not in the policy; no setting can add it.
- **Limits (BR-17), all on the server, all under a lock:** 5 complaints in 24 hours and 10 not closed per person (the 10 count what he may see now, A-2, amended 2026-12-25); 20 comments and notes an hour per person; 100 per complaint; 15 photos per complaint; 60 upload tries an hour, one file at a time and 20 unattached files per person; bodies of 32 KB; lists by size first.
- **Rate of reads:** no new limit; B-004 covers general request limits behind the proxy.

### 7.4 Audit (`AuditLog.record`; ids, codes, counts; the removal reason is the only free text)
`COMPLAINT_RAISED` (category, about, photos), `COMPLAINT_ASSIGNED` (assignee id), `COMPLAINT_UNASSIGNED`, `COMPLAINT_WORK_GIVEN_CHANGED` (no text), `COMPLAINT_STARTED`, `COMPLAINT_RESOLVED` (round, target met), `COMPLAINT_REOPENED` (by RAISER or HANDLER), `COMPLAINT_CATEGORY_CHANGED` (old, new), `COMPLAINT_CONFIRMED`, `COMPLAINT_WITHDRAWN`, `COMPLAINT_AUTO_CLOSED`, `COMPLAINT_RATED` (no stars, no text), `COMPLAINT_COMMENT_ADDED` (photos), `COMPLAINT_NOTE_ADDED` (photos), `COMPLAINT_TEXT_REMOVED` (kind, reason), `COMPLAINT_PHOTO_REMOVED` (by AUTHOR or COMMITTEE, reason), `COMPLAINT_PHOTOS_EXPIRED` (number). Opening a complaint or a photo writes none.

### 7.5 Does slice 0 need its own security gate before residents can upload?
**No separate round of the security tester; a hard exit check inside slice 0 instead.**
- **Why not:** nothing is deployed. No server that other people can reach exists, and none is planned before the Manager's sign-off, so "residents can upload" is true only on the feature branch. The five fixes sit in shared code (`FileStorageService.upload`, the page resolver, the start check, the web hook) that all three upload addresses use; the security stage tests them at all three, which is more than a gate before the third exists could test (AC-1.20 fixes that check). If a fix proves wrong then, the rework is in `storage.internal` or the resolver, not in complaint code, because the complaint module uses the public face only.
- **Instead (T-6, exit of slice 0):** the developer runs the scene of AC-1.4 on a running server in his own containers (20 at a time for 90 seconds with the refused 50-scan picture; a second person uploads 13 photos) and records: 13 of 13 accepted, no 503 for the second person, the first person's tries 61 and later all 429. And `page=2147483647` at three lists and a strict start without the variable. **If one of these fails, slice 3 (the upload address) does not start and the developer hands to the Manager.**
- **When a gate would be needed after all:** as soon as anybody plans a server that other people can reach before the security stage of F-009. Then the security tester checks slice 0 first.

### 7.6 For the security tester
1. **US-1 on a running server (AC-1.20):** the scene of AC-1.4 at each of the three upload addresses, the complaint one as a resident; 61 broken pictures; two accounts together (the accepted rest of ADR-017 C: how long do others wait or fail?); 60 tries, then wait for the hour; the count through two servers on one database if you can start two; `page` overflow at every list, the log read; a strict start with the variable missing, `0`, `3`, `x`.
2. **The resident view:** as the raiser, read every answer of `/my-complaints/**` after a handler wrote notes with photos, assigned, wrote "Work given to", changed the category and removed a text with a reason: none of it, no handler name and no count of it may appear, also not through timing, ids in order, photo names, `lastUpdateAt` or `commentCount`. Try the handler addresses as the raiser, and a note's photo id through R9. **Added 2026-12-25 (section 0.7):** `statusVersion` must not move with any of these steps, and a confirm, "not solved" or withdraw sent with the number read before them must pass; R1 and R3 carry no `ETag` or `Last-Modified`; a key of another person's step sent as the raiser's `Idempotency-Key` answers `COMPLAINT_ALREADY_SAVED` without an id; "10 not closed" does not count complaints of a flat the person left; the accepted rests are the texts of the limits of 100 and of 15 photos (R-8) and some milliseconds of waiting for a row a hidden step holds.
3. **Who sees what (US-5):** every row of 10.3 by hand for at least: the spouse on the same flat, the owner when the tenant raised it, the raiser after moving to another flat of the society, the handler who lost the role with the page open, another society (also as the database role).
4. **Writes by the wrong person:** a handler confirms, withdraws or rates for the raiser; a raiser assigns, resolves, writes a note (`kind: NOTE` through R4), removes a text; a Treasurer anything; an assignee id of a resident, a deactivated person, another society.
5. **Races:** two handlers resolve; resolve against withdraw; confirm against the automatic closing; 20 raisings at once against the limit of 5; 30 comments at once against 20; two ratings at once; the same `Idempotency-Key` with another body.
6. **Photos:** PDF, HEIC, GIF, SVG, HTML and a program named `photo.jpg`; a polyglot; a photo with location (read the stored bytes); ids of an expense bill, a notice file, another person's pending photo, a photo of another complaint; a removed photo by its old address; `Cache-Control` and `nosniff`.
7. **Messages:** fill every free text with a marker and read every Inbox item, push and log line; the two scenes of AC-14.9; a reminder whose reason is gone; the summary for a member who is no handler any more.
8. **Texts:** the payloads of AC-2.5 in every field, shown on web at 390 px and in the phone tests; a removed text through search, the timeline and the audit log.

## 8. Jobs / notifications / integrations
### 8.1 `ComplaintClockJob` (`@Scheduled(cron = "${hsp.complaint.clock-cron:0 */5 * * * *}", zone = "Asia/Kolkata")`, and 2 minutes after a start; `hsp.complaint.clock-enabled`, off in the test profile and called by the tests directly)
For each society of `hsp_rls.societies_with_complaint_work()`, inside `SocietyContext.runAs`, each part in its own try block and its own short transactions; `now` is `Clock` of the application.
| Part | Finds | Does, per batch of at most 200, rows taken with `FOR UPDATE SKIP LOCKED` |
|---|---|---|
| Close (AC-9.5) | `status = RESOLVED and resolved_at <= now - 7 × 24 h` | policy `AUTO_CLOSE`; `CLOSED`, `closed_how = AUTO`; entry `AUTO_CLOSED`; audit; request `COMPLAINT_STATUS_CHANGED` to the raiser, key `c:<id>:e:<entry>` |
| "No answer yet" (AC-13.8) | `status = OPEN and first_answer_at is null and answer_by < now` and no `ANSWER_DUE` row **of this complaint** (amended 2026-12-25, A-7: once per complaint, whatever the target; checked under the row lock) | insert the reminder row `ON CONFLICT DO NOTHING`; **only when a row was inserted** the request `COMPLAINT_SLA_DUE`, key `c:<id>:r:ANSWER_DUE:<epoch of answer_by>` |
| "Due tomorrow" (AC-13.9) | `status in (OPEN, IN_PROGRESS)`, category with 7 days or more, `dueTomorrowAt(solve_by) <= now < solve_by`, no `DUE_TOMORROW` row for this `solve_by` | the same with `DUE_TOMORROW` |
| "Past target" (AC-13.10) | `status in (OPEN, IN_PROGRESS) and solve_by < now` (amended 2026-12-25, A-7: past is after the moment, everywhere), no `PAST_TARGET` row for this `solve_by` | the same with `PAST_TARGET` |
| Weekly summary (AC-13.11) | it is Monday in India and 10:00 or later; at least one complaint Open or In progress whose "Solve by" was **before 10:00 of this Monday** (amended 2026-12-25, A-7; the numbers in the message are those of the moment it is made) | one request `COMPLAINT_OVERDUE_SUMMARY`, key `summary:<date of this Monday>`, Source `COMPLAINT_LIST` (id = society id); the repeat of every later run this Monday meets `ON CONFLICT DO NOTHING` |
| Photos (AC-15.5) | `status = CLOSED and photo_count > 0 and closed_at <=` 12 months ago | D-12, one complaint per transaction |
**Two servers, a restart:** a row that the other server or a person's request holds is skipped and seen again in the next run; the status and the reminder row are read under the lock, so nothing is closed or reminded twice; the request key is the third guard. A reminder whose moment passed while the server was down is made by the first run after the start, if its condition still holds; one that became pointless meanwhile is simply not found. A run for 5,000 complaints that are not closed is three index reads and at most a few batch writes (0.3: 2 to 3 ms a read).

### 8.2 Notification types (`ComplaintNotificationTypes`; Category `COMPLAINTS`: not mandatory, default On, shown to all six roles, **not** relation-bound)
All six: `Priority.NORMAL`, Channels `IN_APP`, `PUSH`; Placeholders `number`, `category`, `what`, `lastDay`, `count`, `entry`. Source `COMPLAINT` (id = complaint) for five types, `COMPLAINT_LIST` for the summary. No flat, no not-before, no e-mail.
| Type | Made in | Rule | Kept by the audience (`ComplaintRecipients`, at processing time) | Text (English) |
|---|---|---|---|---|
| `COMPLAINT_RAISED` | raise | handler roles | handlers, without the raiser | "New complaint {number}: {category}" |
| `COMPLAINT_ASSIGNED` | assign | `persons(assignee)` | he is still the assignee and a handler, and did not assign it himself | "Complaint {number} was assigned to you" |
| `COMPLAINT_STATUS_CHANGED` to the raiser | start, resolve, handler reopen, automatic closing | `persons(raiser)` | he may see the complaint now and is not the actor | "Complaint {number}: {what}" + for resolve the line "Please confirm by {lastDay}" (`Value.date`; `Value.omit` otherwise) |
| `COMPLAINT_STATUS_CHANGED` to handlers | "not solved", withdraw | handler roles | the assignee if he is a handler now, else every handler; without the actor | "Complaint {number}: {what}" |
| `COMPLAINT_COMMENT_ADDED` | comment (D-7) | to the raiser: `persons(raiser)`; to handlers: handler roles | as the two rows above | "New comment on complaint {number}" |
| `COMPLAINT_SLA_DUE` | clock | handler roles | `ANSWER_DUE`, `DUE_TOMORROW`: assignee or every handler; `PAST_TARGET`: the assignee and every Society Admin, each once; and only while the reminder is still due | "Complaint {number} ({category}): {what}" |
| `COMPLAINT_OVERDUE_SUMMARY` | clock | handler roles | a Society Admin with the number of the society; another handler with the number of his own, dropped at 0; each `Recipient.withValues(count)` | "{count} complaints are past their target date" |
`{what}` and `{category}` are `Value.label(...)` (`complaintEvent.STARTED`, `complaintReminder.PAST_TARGET`, `complaintCategory.LIFT`), so they are in the language of each recipient (AC-14.11). **No Value ever carries a text of a person, a name, a flat or a place.** Templates in `notifications*.properties` (en, hi, mr), labels in the shared locales.

- `ComplaintSourceAccess` ("Open"): `COMPLAINT` → `ComplaintVisibility.viewsOf` has the member; `COMPLAINT_LIST` → the member is a handler.
- `ComplaintSourceGate.closedFor` (D-3), for each waiting Delivery: closed when the person has no view of the complaint now; for `COMPLAINT_ASSIGNED` when he is not the assignee; for `COMPLAINT_SLA_DUE` when the complaint is not Open or In progress, the target in the key is not the current one (for `ANSWER_DUE`, amended 2026-12-25, A-7: it stays open after a change of category while nobody has answered and the new "Answer by" is over too), a first answer exists (`ANSWER_DUE`), or the person is no longer in the group the reminder goes to; for `COMPLAINT_LIST` when he is no handler or his number is 0. `closed(kind, ids)` answers the unknown ids only.
- `ComplaintMessageKeys`: builds and reads the keys (`c:<id>:raised`, `c:<id>:e:<entry>`, `c:<id>:cm:<R|H>:<window>`, `c:<id>:r:<KIND>:<epoch>`, `summary:<date>`); nobody else splits a key.
- Opening a complaint calls `NotificationReadState.markRead(caller.memberId(), Source(COMPLAINT, id))`.

### 8.3 Settings
`hsp.complaint.clock-cron`, `hsp.complaint.clock-enabled`. No secret, no new environment variable that a server must set. README gets one paragraph "Complaints (F-009)" and the release note of F-009: V24, V25, the two settings, the two phone modules.

## 9. Task breakdown for developer
**Eight slices, one developer run each, in this order.** A slice ends with green CI on the feature branch and its part of `03-dev-notes.md`. Commit per task: `F-009: dev — T-n <what>`. Estimates: S up to half a day, M up to a day, L up to two days.

```
Slice 0 (US-1) ──► Slice 1 ──► Slice 2 ──► Slice 3 (first upload address) ──► Slice 4 ──► Slice 5 ──► Slice 6 ──► Slice 7 (load test, close)
                                                └────────────────────────────────────────► Slice 7 needs slices 0 and 3 only for the run itself
```

### Slice 0: the five fixes of US-1 (no complaint code)
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-1 | **B-063.** `V24__upload_attempts.sql` (copy the draft), `UploadTries`, `UploadTurns`, the new first step of `FileStorageService.upload`, `requireRoom` without its hourly part, `FilePurgeJob` calls `purge`, `RlsInventoryIT` line, `GuardRails` rows, registry. Own commit | AC-1.1 to AC-1.3, AC-1.5, AC-1.19 | 5.1 | `UploadTriesIT` (61st after 60 refused; four purposes one count; 429 not counted; hour passes with `MutableClock`; busy and storage failure count; purge keeps 24 hours), `UploadTriesParallelIT` (20 threads × 5 rounds; two service instances on one database), `UploadTurnsTest` (second waits, third gets 503 after the wait, map is empty afterwards), existing `FileStorage*IT`, `ExpenseFile*IT`, `NoticeFile*IT` | L |
| T-2 | **B-054.** The check in `PageQueryArgumentResolver`, the text in three languages, `PageLimitWalkIT`, `NoticeTesterIT` turned round. Own commit | AC-1.6 to AC-1.8 | 5.2 | `PageQueryArgumentResolverTest` (product above, at, below the limit), `PageLimitWalkIT` (walk; completeness; log capture), `NoticeTesterIT.aPageNumberBehindEveryListIsRefused` | M |
| T-3 | **B-066.** `MallocArenaCheck` refuses the start; README and `application.yml` comments. Own commit | AC-1.9 to AC-1.11 | 5.3 | `MallocArenaCheckTest` (one test per case of 5.3) | S |
| T-4 | **B-068.** `useFileUploads.add`; the browser step in the expense and the notice form. Own commit | AC-1.12 to AC-1.14 | 6.1 | `useFileUploads.test.ts` (four cases of 6.1), `web/e2e/expenses.spec.ts` and `notices.spec.ts` step "a failed file blocks the save" | S |
| T-5 | **B-070.** README "Release notes": entries F-007 and F-008 (V21 to V23, `hsp.storage.*` with their variables, heap + 1,050 MB, `MALLOC_ARENA_MAX=2`). **Move `docs/features/F-009-complaints/design-load-tool/` to `tools/load-test/`** (`git mv`), keep the two-address `Load.java`, drop `Load.one-address.java.txt`, correct the reading address `/api/v1/me/notifications` to `/api/v1/me/inbox-items` (the inbox list of `MyInboxController`, checked), take every address, account and password from environment variables with the local defaults of `.env.example`, remove the SQL that moves `stored_file.created_at` (the tool discards each accepted file through the `DELETE` of its address instead), write `tools/load-test/README.md` (what, how to start, accounts, marks P1 to P6, own containers and ports only). No picture, class, log or result file is committed. Own commit | AC-1.15, AC-1.16 | 0.3 last row | The tool compiles (`javac`) in CI as a step of the backend job; a 2-minute smoke run on own containers recorded in the dev notes | M |
| T-6 | **Exit of slice 0.** Run the three checks of 7.5 on a server in own containers; write them into `03-dev-notes.md` with the commit ids of T-1 to T-5 in order and the CI run of the last; list every existing test that was changed and why (AC-1.19). **Stop and hand to the Manager if a check fails** | AC-1.4, AC-1.17, AC-1.19 | 7.5 | The recorded run; CI green on the commit of T-5 or T-6 | S |

### Slice 1: a complaint exists, is seen by the right people, without photos
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-7 | `V25__complaints.sql` (copy the draft), entities and enums, repositories, the two permissions and `RolePermissions`, `AuditAction` values, `RlsInventoryIT` lines, `GuardRails` rows, ArchUnit rule C-7, error codes and texts (three languages) | AC-16.1, AC-16.9, part of AC-16.2 | 4, 5.4 | `RlsInventoryIT`, `ComplaintSchemaIT` (the 39 constraint cases of 0.3 as a table), `ArchitectureRulesTest.complaintsStayAlone` | M |
| T-8 | The pure rules: `ComplaintTargets`, `ComplaintTargetTimes`, `ComplaintStatusPolicy`, `ComplaintRules`, `ComplaintMessageKeys` | AC-13.2, AC-13.3, AC-13.14, AC-8.6, AC-2.4 | D-8, D-10 | `ComplaintTargetTimesTest` (every example of AC-13.2 and AC-13.3, JVM zone UTC, month and year ends), `ComplaintTargetsTest` (table of BR-11), `ComplaintStatusPolicyTest` (every action × status × side), `ComplaintRulesTest`, `ComplaintMessageKeysTest` (build and read back) | M |
| T-9 | `ComplaintVisibility`, `ComplaintHandlers`, `ComplaintViews`, the two view families, `ComplaintQueryService`, R1, R3, H1 (without filters and search), H3, H4; `ResidentViewShapeTest`, the controller return-type rule | AC-4.1, AC-4.3 to AC-4.6, AC-5.1 to AC-5.9, AC-5.12, AC-5.13, AC-6.1, AC-6.5 to AC-6.8 | 5.4, 5.5; `FlatRecipients`, `NotificationContacts` | `ComplaintVisibilityTest` (pure `viewOf`: every person of AC-5.14), `ComplaintVisibilityIT` (moves, role changes, deactivation, at the next request), `ResidentViewShapeTest`, `ComplaintApiShapeTest` (no mobile, no e-mail), `ComplaintReadIT` | L |
| T-10 | Raise: `ComplaintLock`, `ComplaintStore.nextNumber`, `ComplaintRaiseService`, R2 without photos, limits, idempotency, audit, body limit | AC-2.2 to AC-2.9, AC-13.1, AC-15.1, AC-15.2, AC-15.4 | 5.4.1; `RequestKeys`, `RequestBodyLimit`, `CallerCheck` | `ComplaintRaiseIT` (valid; every field error at once; the payloads of AC-2.5 stored as typed; flat not mine in four kinds; not linked 403), `ComplaintRaiseParallelIT` (20 at once: 5 saved, numbers without a hole or a double; the same key 10 times: one), `ComplaintLimitsIT` (sixth with `nextAt`; eleventh; after 24 hours with the clock), `ComplaintBodyLimitIT` | L |

### Slice 2: the work on a complaint
**Amended 2026-12-25 (section 0.7):** T-10a is new and comes first, with its own commit; the tests marked "(0.7)" in T-11 to T-15 are added.

**T-10a, the complete list of changes to the slice 1 code:**
1. `ComplaintStatusPolicy`: new pure `static long statusVersion(ComplaintStatus status, int round)` = `2 × (round − 1) + step` (OPEN 0, IN_PROGRESS 1, RESOLVED 2, CLOSED 3).
2. `ResidentComplaintView`: the component `stateVersion` becomes `statusVersion` (same place, `long`, required). `ResidentComplaintViews`: one `static long statusVersion(Complaint c)` among "the same in both views", used for the field; the call of `c.getStateVersion()` goes.
3. `HandlerComplaintView`: new required component `statusVersion` beside `stateVersion`; `HandlerComplaintViews` fills it from the same static method.
4. `Complaint`: the comment at `stateVersion` says "for handler steps; never in a resident answer". No other change of the entity, and none of V25.
5. `ComplaintVisibility`: new `countMineNotClosed(CurrentUser caller)` (the predicate of `mine` plus `status <> CLOSED`; flats through `requireResident`). `ComplaintRepository`: `countOfRaiserNotIn` is replaced by a count with the condition of `mine` (one shared JPQL fragment, not a second copy of the rule). `ComplaintRaiseService.requireRoom` calls the new method; `raisedAfter` stays as it is.
6. `GuardRails.COMPLAINT_RESIDENT_VIEW_KNOWS_NOTHING_INTERNAL`: `getStateVersion` joins the forbidden getters of `Complaint`; the bad example `ResidentBadViews` reads it.
7. Tests: `ResidentViewShapeTest` (`statusVersion` in, `stateVersion` out); `ComplaintStatusPolicyTest.statusVersionRisesWithEveryChangeOfStatus` (walk every path the policy allows from Open in round 1 up to round 6: strictly greater after each action that has a next status; `round` and status alone decide it); `ComplaintReadIT` (resident answer: `statusVersion` 0 for a new complaint, no `stateVersion`; handler answer: both); `ComplaintLimitsIT.complaintsOfAFlatHeLeftDoNotCount` (10 not closed for flat A, the link to A ends, he still has flat B: the next is saved; the link to A comes back: the next is refused with `COMPLAINT_OPEN_LIMIT`) and `.theFiveInADayCountEveryComplaint` (5 for flat A within 24 hours, the link ends: the sixth, for flat B, is 429); `ComplaintRaiseIT`: the same key with other content, and the key of another person, are 409 `COMPLAINT_ALREADY_SAVED` without an id in the answer (keep the test if it exists).
8. `openapi.json` and `schema.d.ts` generated again (`OpenApiSpecExportIT`, then `pnpm --filter @hsp/shared gen:api`). No web or phone code reads the field yet.
9. `03-dev-notes.md`: the existing tests that were changed, with the reason (AC-1.19 habit).

| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-10a | **Amendment 0.7 in the slice 1 code** (the nine points above). Own commit, before T-11 | AC-4.4, AC-15.2, AC-2.6 | 0.7; `ComplaintVisibility.mine` | the tests of point 7 | S |
| T-11 | Handler steps H5 to H10 with targets, first answer, audit | US-7, AC-8.1 to AC-8.9, AC-13.4 to AC-13.6 | 5.4.2 | `ComplaintAssignIT` (assign, change, unassign, me; every wrong id of AC-7.4 with one answer; an assignee who lost the role counts as Unassigned in list, filter and numbers), `ComplaintStepsIT`, `ComplaintStepsRaceIT` (two handlers; resolve against withdraw; a handler deactivated between open and act; the same key twice), `ComplaintTargetsIT` (first answer; met or missed; new target after each reopening; category change). **(0.7)** `ComplaintHiddenStepsIT`: the raiser reads R1 and R3; then a handler assigns, assigns another, unassigns and writes "Work given to": after each, R1 and R3 are **byte for byte** what they were, `statusVersion` included, and carry no `ETag` or `Last-Modified`; after a category change R3 differs in `category` only; after "Start work" `statusVersion` and `lastUpdateAt` have changed and `lastUpdateAt` is the `at` of the last timeline line. `ComplaintStepsIT`: `state_version` rises by one with each of H5 to H10 and `last_public_at` moves only with start, resolve and reopen; a key that was used on another complaint, or by another handler, is 409 `COMPLAINT_ALREADY_SAVED` and nothing is stored; the same step again with the same key is 200 and one entry, although its `stateVersion` is old by then. `ComplaintStepsRaceIT`: a second handler with the old `stateVersion` is refused after an assignment, after "Work given to" and after a category change (handlers stay protected from each other); a comment of the raiser in between does **not** refuse a handler's step | L |
| T-12 | Raiser steps R5 to R8 | AC-9.1 to AC-9.4, AC-9.7 to AC-9.9, US-12 | 5.4.2 | `ComplaintRaiserStepsIT` (confirm with and without rating; not solved twice, third refused with the text; withdraw; a handler who is not the raiser 403; another resident 404), `ComplaintRatingIT` (once; two at the same moment; 30 days with the clock; withdrawn; not by a handler; average of 90 days, one decimal, none). **(0.7)** `ComplaintHiddenStepsIT`, second part: with the `statusVersion` read **before** a handler assigned, wrote "Work given to", changed the category and wrote a note, the raiser's withdraw passes (Open and In progress); the same for confirm and for "not solved" on a Resolved complaint after "Work given to" and a note. `ComplaintRaiserStepsIT`: an old `statusVersion` is 409 `COMPLAINT_CHANGED` after start, after resolve, and after "resolved, reopened by a handler, resolved again" (the confirm of the first page is refused); a body with `stateVersion` instead of `statusVersion` is 400 at `statusVersion`; a handler who is the raiser confirms through R5 with the `statusVersion` of his handler view; each raiser step raises `state_version`, so a handler's step with the number read before it is 409; resolve against withdraw with real threads: one wins, the other reads `COMPLAINT_CHANGED` whichever it is (AC-8.7); after every step `lastUpdateAt` is the `at` of the last timeline line | M |
| T-13 | Comments and notes R4, H11 without photos | AC-10.1, AC-10.3 to AC-10.10, part of AC-15.3 | 5.4.3 | `ComplaintEntryIT` (comment both ways; note in every status; a body without `kind` is a note; closed; a body with `kind: NOTE` sent to R4 by the raiser is refused with 400 and nothing is stored; the raiser at H11 is 403; limits 20 an hour over all complaints and 100; 30 at once; the same key twice; a note changes no field of the resident answer, byte for byte). **(0.7)** the byte-for-byte check is a case of `ComplaintHiddenStepsIT` and covers R1 too; a reply of a handler does change the answer and moves `lastUpdateAt`; `actions.comment` is still true for the raiser when notes filled the 100, and his comment is then refused with `COMPLAINT_COMMENT_LIMIT` (the accepted rest R-8, pinned so that nobody "improves" the action from the count); the raiser's key equal to the key of a handler's note is 409 `COMPLAINT_ALREADY_SAVED`, the answer holds no id, no kind and no text | M |
| T-14 | Filters, search, sort, figures, `FlatRecipients.flatIdsByLabel`; text removal (H13 for the five text kinds) | AC-4.2, AC-6.2 to AC-6.4, AC-11.2, AC-11.4 to AC-11.6, AC-12.6, AC-12.7 | D-11, D-14, C-6; `SearchText` | `ComplaintListIT` (each filter alone and two together; `%`, `_`, `\` as characters; sort; search by number, title, description, flat label, name), `ComplaintFiguresIT`, `ComplaintTextRemovalIT` (each kind; the column is NULL in the database; search does not find it; audit and entry without the text; twice is 409; the raiser is refused; status, targets and stars unchanged; no message). **(0.7)** `ComplaintListIT`: R1 stays ordered by raised time, newest first, with every filter and with the search, also after hidden steps and comments on an older complaint (no order by the time of a change). `ComplaintTextRemovalIT`: taking away the text of an internal note changes R1 and R3 by no byte; taking away a text the raiser sees changes that text and its `…RemovedAt` only, not `lastUpdateAt`, not `statusVersion`, and neither `state_version` | L |
| T-15 | Matrices and guards: permission matrix, the table of AC-5.14, isolation, audit content, logs, timing with 50,000 | AC-5.10, AC-5.14, AC-16.2 to AC-16.5, AC-2.10, AC-4.9, AC-6.9 | 10.3; `AbstractPermissionMatrixIT`, `RlsFixture`, `NoticeTimingIT.residents` | `ComplaintPermissionMatrixIT`, `ComplaintVisibilityTableIT` (10.3), `ComplaintIsolationIT` (society B through the API and as the application role), `ComplaintAuditIT` (every action of BR-19; marker texts are in no row), `ComplaintLogIT` (marker texts in no log line), `ComplaintTimingIT` (10.4), `RequestListRulesTest`. **(0.7)** `ComplaintPermissionMatrixIT` and `ResidentViewShapeTest` hold every address and resident field of the slice (no `stateVersion`, no count, no `updatedAt`, no `version` in a resident type); `ComplaintApiShapeTest`: the request types of R5 to R7 have `statusVersion` and no `stateVersion`, those of H5 to H10 the other way round | L |

### Slice 3: photos (the first commit with an upload address; only after slice 0 is green, AC-1.17)
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-16 | `ComplaintPhotos`, U1, U2, `photoIds` in R2, R9, H12, the photo parts of both views | AC-3.1 to AC-3.3, AC-3.8, AC-3.10 to AC-3.14, AC-1.18 | C-3; `FileStorageService`, `UploadBytes`, `FileResponses` | `ComplaintPhotoUploadIT` (each refusal of AC-3.2 with its reason; a PDF from a resident and from a handler; who may upload: Treasurer without a flat, not linked, another society, nobody), `ComplaintPhotoAttachIT` (every wrong id of AC-3.10 gives `FILE_NOT_FOUND` and no complaint; a fourth id), `ComplaintPhotoDownloadIT` (headers; made name; the stored bytes of a picture with location and a turned orientation carry no location and are upright), `ComplaintPhotoStorageDownIT` (`FaultyObjectStore`: upload 503, a complaint without photos is saved, an open complaint shows a place for the photo), `ArchitectureRulesTest` upload rule with the new address listed | L |
| T-17 | Photos on comments and notes; 15 per complaint; photo removal by the author (R10, H13) and by a handler (H13) | AC-10.2, AC-11.1, AC-11.3 to AC-11.6, AC-5.11, part of AC-15.3 | `attach` with the remaining ids | `ComplaintEntryPhotoIT` (2 per comment; the 16th; a note's photo is 404 through R9 and through the raiser's token at H12 is 403), `ComplaintPhotoRemovalIT` (author without a reason while not closed; handler with a reason; the old address gives nothing; the bytes are gone after `FilePurgeJob`; the place reads "removed"; the raiser cannot remove another person's photo; closed) | M |
| T-18 | Photo rows of the table of AC-5.14; photo of another complaint through this complaint's address; unattached files after 24 hours; 20 pending | AC-5.11, AC-5.12, AC-3.12, AC-15.3 | `FilePurgeJob` | `ComplaintVisibilityTableIT` photo columns, `ComplaintPhotoCrossIT`, `ComplaintPendingPhotosIT` | M |

### Slice 4: messages, reminders, automatic closing, retention
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-19 | The change of 2.2 inside `com.hsp.notification`, alone, with its own commit and green CI before T-20 | AC-14.9 (mechanism) | ADR-016 amendment | `SourceGatePerPersonIT` (test gate: two people, one closed, the other sent; a gate that throws → retried), every existing notification and notice IT unchanged | M |
| T-20 | Category, six types, templates and labels in three languages, `ComplaintNotifications` at every step, `ComplaintNotificationAudience`, `ComplaintRecipients`, `ComplaintSourceAccess`, `ComplaintSourceGate`, mark Read on open | AC-14.1 to AC-14.8, AC-14.10 to AC-14.13, AC-10.11, AC-4.8 (server), AC-7.5 (messages), AC-12.5 | 8.2 | `ComplaintNotificationIT` (one test per row of 8.2 and of AC-14.4: who gets it, who does not, the actor never, one per person with several roles), `ComplaintCommentThrottleIT` (5 comments in one window → one message per direction; next window → one more), `ComplaintMessageContentIT` (marker texts, names, flat labels and places are in no Inbox item, push or log, three languages), `ComplaintTemplatesTest` (six types × three languages × both channels render without a raw key), `ComplaintOpenIT` ("Open" for every person of 10.3; Read mark), `ComplaintNotificationTimingIT` (50 handlers: items within 1 minute; the raise within 3 seconds) | L |
| T-21 | `ComplaintClockJob` with closing, the three reminders and the weekly summary; `ComplaintStore` claims | AC-9.5, AC-9.6, AC-9.10, AC-13.7 to AC-13.13 | 8.1; pattern `FilePurgeJob` | `ComplaintAutoCloseIT` (1 minute before, after; "not solved" at the last minute; confirm against the job), `ComplaintClockTwoRunnersIT` (two job instances on one database at the same moment, and a run repeated after a simulated stop: each complaint closed once, each reminder once), `ComplaintClockIsolationIT` (one society fails, the next is done), `ComplaintReminderIT` (each kind once per target; a new target after a reopening or a category change reminds again; none for Resolved or Closed; none to the raiser; server "down" over the moment), `ComplaintWeeklySummaryIT` (Monday 10:00 India with the JVM in UTC; numbers per recipient; none at 0; once; not on Tuesday) | L |
| T-22 | Photo retention after 12 months | AC-15.5 | D-12 | `ComplaintPhotoRetentionIT` (one day before: there; after: places read "deleted", the bytes are gone after `FilePurgeJob`, one audit row with the number, the texts stay; a complaint reopened never: closed stays closed) | M |
| T-23 | The held push for complaints | AC-14.9, AC-13.12 | D-3 | `ComplaintHeldPushIT`: (a) raiser's push held for the quiet hours, he moves out, the hours end → `SKIPPED`, `SOURCE_CLOSED`, the Inbox item stays, "Open" says no longer available; (b) a handler loses the role while his push waits → skipped; (c) a "past target" reminder waits, the complaint is resolved → skipped; (d) "assigned to you" waits, another is assigned → skipped; (e) nothing changed → sent | M |

**Amended 2026-12-25 (A-7):** in T-21 read "each kind once per target" as: "due tomorrow" and "past target" once per "Solve by", "no answer yet" once per complaint (a category change does not remind again). The timing test of AC-13.13 is the class `ComplaintClockTimingIT`.

### Slice 5: shared code and web
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-24 | OpenAPI regenerated; `packages/shared`: API, hooks, validation, `PHOTO_FILE_LIMITS`, formats, menu, `notificationTarget`, i18n in three languages; `PlainText` moved (web and mobile) | AC-16.6, AC-16.7, part of AC-16.2 | 6.2 | `complaints.schema.test.ts` (same cases as `ComplaintRulesTest`), `menu.test.ts` (six roles; no item without the permission), `notificationTarget.test.ts`, the i18n key-parity test, `noHtmlInComplaints.test.ts` | M |
| T-25 | Web resident: S-55, S-56, S-57 resident view with confirm, not solved, withdraw, rating, comment, own photo removal | AC-2.1, AC-2.3, AC-2.8, AC-3.1, AC-3.4, AC-3.9, AC-4.1 to AC-4.6, AC-9.1 to AC-9.4, AC-10.1, AC-12.1 to AC-12.3, AC-15.6 | 6.3; `useFileUploads`, `ListPage` | `MyComplaintsScreen.test.tsx`, `ComplaintFormScreen.test.tsx` (one flat chosen; common area and place; the three fixed lines; a failed photo blocks "Send"; a PDF shows the complaint text), `ComplaintScreen.resident.test.tsx` (the screen takes the resident type only; buttons follow `actions`; removed and deleted photo places), `StarRating.test.tsx` | L |
| T-26 | Web handler: S-58 with numbers and filters, S-57 handler view with assign, "Work given to", steps, category, reply or note, removals | AC-6.1 to AC-6.8, AC-6.10, US-7, US-8, AC-10.3, AC-10.4, AC-11.1, AC-11.2, AC-12.5, AC-13.1 | 6.3 | `AllComplaintsScreen.test.tsx` (each number sets its filter; filters reach the request; no export), `ComplaintScreen.handler.test.tsx`, `HandlerEntryBox.test.tsx` ("Internal note" chosen at the start; the button text changes; the mark is a text), `AssignDialog.test.tsx` | L |
| T-27 | Web proof: screenshots 390 and 1280 px in three languages, the flow of AC-16.10, "Open" from the Inbox, logged-out link | AC-4.7, AC-4.8, AC-16.8, AC-16.10 | e2e `logIn`, `checkScreen`, `picture`, `shot` | `web/e2e/complaints.spec.ts` (the flow; the second resident of the flat sees nothing and gets 404 for the id; a payload title shows as characters and no dialog opens), `complaints.screens.spec.ts` (no sideways scroll, no raw key) | M |

### Slice 6: phone
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-28 | Read the two Expo pages for SDK 58 and write the option names into the dev notes. Install the two modules with `npx expo install`; `app.json` plugin; `pickPhoto`, `shrinkPhoto`, `photoCache`, `usePhotoUploads`, `PhotoUploadList`; `multipart` with a phone file; `noOtherStorage.test.ts` changed on purpose; sweep at the start and at logout | AC-3.5 to AC-3.7, AC-3.9 | 6.4; ADR-017 E | `pickPhoto.test.ts`, `shrinkPhoto.test.ts` (12 MP, 50 MP, HEIC, a small picture, the second try, too large), `photoCache.test.ts` (four situations), `usePhotoUploads.test.ts` (order of calls; the picker's address is never uploaded; failed stays; retry), `files.multipart.test.ts`, `noOtherStorage.test.ts` | L |
| T-29 | Phone resident: list, form, complaint with the raiser's steps, comment, rating, own photo removal | AC-2.1, AC-2.8, AC-3.5, AC-4.1 to AC-4.6, US-9, AC-10.1, US-12 | 6.4; `ListScreen` | `MyComplaintsScreen.test.tsx`, `ComplaintFormScreen.test.tsx` (permission refused → explanation, the form can be sent), `ComplaintScreen.resident.test.tsx` | L |
| T-30 | Phone handler: all complaints with four filters, assign, start, resolve, reply, note | AC-6.1, AC-6.8, AC-7.1, AC-8.1, AC-8.2, AC-10.3, AC-10.4 | 6.4 | `AllComplaintsScreen.test.tsx`, `ComplaintScreen.handler.test.tsx` (note chosen at the start; no category change, no removal of texts) | M |
| T-31 | Phone proof: push tap and "Open", logged out first, settings show the Category, no HTML or link reader, Maestro flow file (not run: DC-14) | AC-4.8, AC-14.1, AC-16.7 | `pushTarget`, `InboxItemScreen` | `pushTarget.test.ts`, `InboxItemScreen.test.tsx` cases for `COMPLAINT`, `noHtmlInComplaints.test.ts`, `.maestro/complaints.yaml` | S |

### Slice 7: load test and close
| # | Task | Covers | Reuse | Named tests | Est. |
|---|---|---|---|---|---|
| T-32 | `tools/load-test`: third address (complaints, as residents with a flat), `seed.sql` for 150 accounts in the tool's own database, one account per upload thread at a time, `win.py` with twelve windows and P6, the 429 share, direct memory at start and end, thread count | AC-17.1, AC-17.4 | D-15 | A 10-minute rehearsal: pictures accepted at all three addresses, 429 share reported | M |
| T-33 | **The 120-minute run** on own containers and ports (1,562 MB, `-Xmx512m`, `MALLOC_ARENA_MAX=2`, two picture places). Marks P1 to P6; on a miss fallback F1, F2 and stop rule S1 to S5 of the F-008 handoff note of 2026-12-24 14:13; the README figure is changed only by a passed run | AC-17.2, AC-17.3, AC-17.5 | F-008 `06-manager-review.md` 4.3 | The run record in `03-dev-notes.md` with every value of AC-17.3; the complete server log and the raw samples kept outside the repository, the place named | M (plus the run) |
| T-34 | Close: README "Complaints (F-009)" and the release note, registry complete (2.1 and the module), ARCHITECTURE check, `03-dev-notes.md` with the AC table and evidence, DC-14 list for B-007, handoff to the tester | AC-1.20 (what the security tester gets), AC-3.15 (dev notes name the option names used) | | Full CI green | S |

### Traps (read before the slice they belong to)
1. **Slice 0.** `tries.take` must run before `bytes.length` is looked at, in its own transaction; do not put it into the controllers. Keep the pending check where it is.
2. **Slice 0.** `UploadTurns`: release in `finally`; remove the map entry only when nobody holds or waits (count inside `compute`). A leak here is a memory leak per person.
3. **Slice 0.** The walk test must log in as a person with every permission, or half of the lists answer 403 and prove nothing. Assert the number of lists found (21 after slice 1; 19 now) so that an empty walk fails.
4. **Slice 0.** `MallocArenaCheck` must not run for `hsp.command`; `setup` on a server without the variable must still work.
5. **Slice 1.** Never build a resident answer from `fullTimeline`. The resident repository methods are the only source of the resident types.
6. **Slice 1.** `viewOf` for a handler who is also the raiser returns HANDLER; the raiser steps ask "is the caller the raiser and has the raiser conditions", separately.
7. **Slice 1.** Person lock first, complaint row second, always. A comment takes both.
8. **Slice 2.** A note must not move `last_public_at`, `state_version`, `comment_count` or anything else of the resident answer (AC-10.3; the byte-for-byte test).
9. **Slice 2.** Unassigned "everywhere" (AC-7.5): the list, the filter, the numbers, the reminders and the recipients all take the set of handler ids of this request; none reads `assignee_member_id IS NULL` alone.
10. **Slice 3.** `attach` runs inside the complaint's transaction; `upload` never does. The owner of a comment's photos is the entry id, which must exist before `attach`.
11. **Slice 4.** No `.flat(...)` on a request (D-6). No text of a person in a Value. The entry id travels as the Value `entry`.
12. **Slice 4.** The reminder row and the request are written in one transaction; the request is made only when the row was inserted.
13. **Slice 4.** `Clock` everywhere; never `Instant.now()`, `LocalDate.now()` or `now()` in SQL of the job (the tests move the clock).
14. **Slice 6.** Upload the manipulator's result, never the picker's address; release both contexts in `finally`; delete both copies.
15. **Slice 7.** Own containers and ports only. Never ports 8080, 3000, 5432, 9000, 1025, 8025 or the containers `hsp-postgres-1`, `hsp-s3-1`, `hsp-mailpit-1`.

**Added 2026-12-25 (section 0.7), all for slice 2:**

16. **Two numbers, two families.** A raiser step (R5 to R7) compares `statusVersion` and never reads `state_version` to decide; a handler step (H5 to H10) compares `state_version`. Do not "simplify" to one. On the handler screen of a handler who raised the complaint, the raiser's buttons send `statusVersion` and the handler's buttons `stateVersion` (slices 5 and 6).
17. **Every change of status raises `state_version`,** also confirm, "not solved", withdraw and the automatic closing of slice 4. If one forgets it, a handler overwrites the raiser's step without a warning.
18. **`last_public_at` belongs to the entry.** Set it where an `ALL` entry is written, to that entry's moment, and nowhere else: best inside the step methods of `Complaint`, which get the entry's moment, so that a handler step for handlers only has no way to touch it.
19. **The key is unique in the society, not in the complaint.** Read by key before the insert and answer `COMPLAINT_ALREADY_SAVED` for every entry that is not this complaint, this person and this hash. An insert that runs into `ux_complaint_entry_request` is a 500 and a bug. The version number is not part of the hash.
20. **Nothing new in a resident type without the question "can a hidden step change it?"** No count, no `updatedAt`, no row `version`, no running number of entries, no header made from them; "My complaints" has no order but the raised time; `actions` come from status, round, closing and rating only.

## 10. Test strategy hints
### 10.1 Levels
- **Unit:** the pure classes of T-8, `ComplaintVisibility.viewOf`, `UploadTurns`, `MallocArenaCheck`, the page check; shared validation; every web and phone component and hook named in section 9.
- **Integration (Testcontainers, MockMvc):** one test per endpoint at least; every race with real threads on a real database; the job with `MutableClock`; the notification worker run by the test (`NotificationTestSupport`), pushes read from `RecordingPushSender`.
- **E2E:** `web/e2e/complaints.spec.ts` (AC-16.10) and the screenshot run; the two new steps in the expense and notice flows. Mobile: the Maestro file is written, the run is DC-14.

### 10.2 Edge cases the tester must try
A raiser with two flats who leaves one; a tenant who becomes the owner of the same flat (still sees it); a raiser who comes back to the flat after a year; a handler who raised a complaint, loses the role and keeps the flat; a handler without a flat who raised nothing; the last Society Admin deactivated while a reminder is due; a complaint whose category changes one minute before "Answer by"; "not solved" at the last minute before the automatic closing; a rating on the 30th day and one minute later; a comment at 09:59:59 and one at 10:00:01 (two windows); 100 comments of which 40 are notes (the raiser must not learn the limit was reached by notes: the text of `COMPLAINT_COMMENT_LIMIT` is the same, which tells him; this is accepted and named in 11); Devanagari text of exactly 2,000 characters with emoji; a title of 120 emoji at 390 px; the storage down while a complaint with photos is opened; a server restart between the reminder row and the worker.

### 10.3 The table of AC-5.14 (`ComplaintVisibilityTableIT`; the same expectation in every column of a row)
Columns: R1 list, R1 search, R3, R9 (own photo of the complaint), a comment in R3, a note in any resident answer, a note's photo through R9, H1, H3, H12, "Open" from the Inbox. Each row against a flat complaint and a common-area complaint, each in Open, In progress, Resolved, Closed.
| Person | Resident family | Handler family | "Open" |
|---|---|---|---|
| Society Admin; Committee member | their own complaints only (those they raised and may see) | everything, notes included | opens |
| Treasurer (no flat) | 403 | 403 | no longer available |
| Raiser as owner, as tenant, as family member | sees it; never a note or its photo (404) | 403 | opens |
| Co-owner of the flat; owner when the tenant raised it; tenant when the owner raised it; family member of the flat; resident of another flat | list without it, 404 by id | 403 | no longer available |
| Raiser who left that flat and lives in another flat | flat complaint: gone, 404. Common-area complaint: sees it | 403 | by the same answer |
| Raiser who left the society (no current flat) | 403 | 403 | no longer available |
| Deactivated raiser | 401 or 403 by the login rules | the same | cannot log in |
| Person with a resident role who is not linked | 403 | 403 | no longer available |
| Person of another society | 404, list without it | list of his own society only, 404 by id | no longer available |
| Nobody logged in | 401 | 401 | 401 |

### 10.4 Timing (`ComplaintTimingIT`, CI machine, limit 3 seconds each)
Data: one society with 50,000 complaints (5,000 not closed), 6,000 residents, 50 handlers, one person with 200 complaints, one complaint with 100 comments. **Text profile:** titles of 20 to 120 characters, descriptions of 50 to 400 characters of ordinary words, and 1,000 descriptions of 2,000 characters (the measured worst case of 0.3 is far from a real society; the profile is written down so that the result can be repeated). Measured: raise without photos (AC-2.10); R1 and R3 for the person with 200 (AC-4.9); H1 without a filter, with each single filter, with the search for a word that is in 1,000 rows and for one that is in none, sorted by "Solve by"; H2 (AC-6.9). If the search misses 3 seconds on the CI machine: hand back to the architect (fallback named in 11, R-3).

## 11. Risks & decisions (ADRs)
| # | Risk | Mitigation |
|---|---|---|
| R-1 | Two accounts together can still hold both picture places for minutes (ADR-017 C, accepted rest) | Named for the security tester (7.6 point 1); next step is a smaller scan limit, not a counter |
| R-2 | The phone libraries were looked up, not tried; the pages were read as search results only | T-28 starts with reading both pages; the rules of ADR-017 E stand, the option names may differ. Real photos stay DC-14 (B-007) |
| R-3 | Search over 50,000 long descriptions: 1.0 s a pass in the worst case measured, and the list needs a page and a count | Text profile of 10.4; if it misses: the count of a search is capped ("more than 1,000"), then a trigram index. Neither is built now |
| R-4 | `upload_attempt` adds one small write per upload | About a millisecond; the load test of slice 7 runs with it |
| R-5 | One file at a time per person slows a person who uploads from two devices | Wait of 5 seconds, then 503 with "try again"; the forms upload one after the other |
| R-6 | The change in `com.hsp.notification` touches F-010 code that is Done | One default method, one field, one join; own task and commit (T-19) with the old tests unchanged |
| R-7 | An Inbox item stays with a raiser who moved out (Q26) | It holds number, category and event only; "Open" refuses |
| R-8 | The text of `COMPLAINT_COMMENT_LIMIT` at 100 tells the raiser that entries exist that he cannot see, when notes filled the count | Accepted: he learns "there are notes", not what they say; 100 is far above normal use. Named for the Manager; separate counts would be the alternative. **Added 2026-12-25 (0.7):** the same holds for `COMPLAINT_PHOTO_LIMIT`, because the 15 count the photos of notes too (slice 3); and `actions.comment` never looks at the count, so the raiser learns it only by trying |
| R-12 (added 2026-12-25, A-1) | `statusVersion` is a formula over the status flow. A new status or a new way back to an earlier status would break "the same value means the same state" | The formula lives in `ComplaintStatusPolicy` beside the flow, and `ComplaintStatusPolicyTest.statusVersionRisesWithEveryChangeOfStatus` walks every path the policy allows, so a changed flow fails the build |
| R-13 (added 2026-12-25, A-2) | With Q30 a person whose flat link ended can have more than 10 complaints that are not closed in all | Only after the committee ended the link; 5 in 24 hours still counts everything; the committee sees them all and the old ones close by the usual way. One line to change if the product owner chooses otherwise |
| R-9 | The 120-minute run can fail a mark | F1, F2 and the stop rule; F-009 does not go to the tester without a passed run (AC-17.5) |
| R-10 | The defaults Q1 to Q29 are not approved; Q1, Q2 and Q6 shape the visibility rule and the status flow | All three live in one class each (`ComplaintVisibility`, `RolePermissions`, `ComplaintStatusPolicy`) |
| R-11 | Not checked in this stage: B-063 on a server, `attach` with an empty list from a job, the worker with the new method, anything on a device | T-6, T-22, T-19, DC-14 |

ADRs: **ADR-017** amendment 2026-12-25 (C upload tries and turns, D refuse to start, E phone photo; E amended after slice 6, A-10); **ADR-016** amendment 2026-12-25 (Source gate per person); **ADR-012** amendment 2026-12-25 (X-11, X-12); **ADR-007** amendment 2026-12-25 (A-4, A-5: the upload addresses, `ComplaintClockJob`, `ComplaintStore`). No new ADR: no decision of the stack changes beyond the two Expo modules named in ADR-017 E.

## 12. AC → design mapping
All 175 criteria. "Screen" names are those of section 6; tests are those of section 9.
| AC | Task(s) | Endpoint / screen | Test |
|---|---|---|---|
| AC-1.1 | T-1 | all upload addresses (`FileStorageService.upload`) | `UploadTriesIT` |
| AC-1.2 | T-1 | the same | `UploadTriesIT` (four purposes; 429 not counted; 20 pending unchanged) |
| AC-1.3 | T-1 | the same | `UploadTriesParallelIT` |
| AC-1.4 | T-1, T-6 | running server | run record of T-6; security stage |
| AC-1.5 | T-1 | F-007, F-008 upload addresses | existing file ITs unchanged |
| AC-1.6 | T-2 | every list | `PageLimitWalkIT`, `PageQueryArgumentResolverTest` |
| AC-1.7 | T-2 | every list | `PageLimitWalkIT` (walk and completeness) |
| AC-1.8 | T-2 | every list | `PageLimitWalkIT` (at the limit, R-3), `NoticeTesterIT` turned round |
| AC-1.9 | T-3 | server start | `MallocArenaCheckTest` |
| AC-1.10 | T-3 | server start | `MallocArenaCheckTest` |
| AC-1.11 | T-3 | README, ADR-017 D | `MallocArenaCheckTest`; review |
| AC-1.12 | T-4 | expense and notice forms | `useFileUploads.test.ts` |
| AC-1.13 | T-4 | the same | `useFileUploads.test.ts`, e2e step |
| AC-1.14 | T-4 | the same | hook test and the two e2e steps |
| AC-1.15 | T-5 | README | review |
| AC-1.16 | T-5 | `tools/load-test/` | compile step, smoke run |
| AC-1.17 | T-6 | commit order | dev notes: commit ids and CI run |
| AC-1.18 | T-16 | U1 | `ArchitectureRulesTest` upload rule |
| AC-1.19 | T-1, T-6 | | dev notes list of changed tests |
| AC-1.20 | T-34 | | `05-security-report.md` (security tester) |
| AC-2.1 | T-25, T-29 | S-56 web and phone | `ComplaintFormScreen.test.tsx` (both) |
| AC-2.2 | T-10 | R2 | `ComplaintRaiseIT`, `ComplaintRaiseParallelIT` |
| AC-2.3 | T-10, T-25, T-29 | R2, S-56 | `ComplaintRaiseIT`, form tests |
| AC-2.4 | T-8, T-10, T-24 | R2 | `ComplaintRulesTest`, `ComplaintRaiseIT`, `complaints.schema.test.ts` |
| AC-2.5 | T-10, T-27 | R2, S-57 | `ComplaintRaiseIT`, `complaints.spec.ts` |
| AC-2.6 | T-10, T-20 | R2 | `ComplaintRaiseParallelIT`, `ComplaintNotificationIT` |
| AC-2.7 | T-10 | R2 | `ComplaintRaiseIT` |
| AC-2.8 | T-9, T-10, T-25, T-29 | R1, R2, S-55 | `ComplaintReadIT`, `MyComplaintsScreen.test.tsx` |
| AC-2.9 | T-10 | no such endpoint | `ComplaintPermissionMatrixIT` (no raiser address changes them), `ComplaintApiShapeTest` |
| AC-2.10 | T-15, T-20 | R2 | `ComplaintTimingIT`, `ComplaintNotificationTimingIT` |
| AC-3.1 | T-16, T-25 | U1, R2, S-56 | `ComplaintPhotoUploadIT`, `ComplaintFormScreen.test.tsx` |
| AC-3.2 | T-16 | U1 | `ComplaintPhotoUploadIT` |
| AC-3.3 | T-16, T-25 | U1, S-56 | `ComplaintPhotoUploadIT`, form test |
| AC-3.4 | T-25 | S-56 (`shrinkImage`) | `ComplaintFormScreen.test.tsx` |
| AC-3.5 | T-28, T-29 | phone S-56 | `pickPhoto.test.ts`, phone form test; device: DC-14 |
| AC-3.6 | T-28 | phone | `shrinkPhoto.test.ts`, `usePhotoUploads.test.ts`; device: DC-14 |
| AC-3.7 | T-28 | phone | `photoCache.test.ts` |
| AC-3.8 | T-16 | U1, R9, H12 | `ComplaintPhotoDownloadIT` |
| AC-3.9 | T-25, T-28 | S-56 web and phone | form tests, `usePhotoUploads.test.ts` |
| AC-3.10 | T-16 | R2, R4, H11 | `ComplaintPhotoAttachIT` |
| AC-3.11 | T-16, T-25 | U1, S-56, S-57 | `ComplaintPhotoStorageDownIT` (R-9) |
| AC-3.12 | T-18 | U1 | `ComplaintPendingPhotosIT` |
| AC-3.13 | T-16 | U1 | `ComplaintPhotoUploadIT` |
| AC-3.14 | T-16 | R9, H12 | `ComplaintPhotoDownloadIT` |
| AC-3.15 | (design), T-28, T-34 | ADR-017 E | this document; dev notes |
| AC-4.1 | T-9, T-25, T-29 | R1, S-55 | `ComplaintReadIT`, `MyComplaintsScreen.test.tsx` |
| AC-4.2 | T-14, T-25 | R1 | `ComplaintListIT` |
| AC-4.3 | T-9, T-25, T-29 | R3, S-57 | `ComplaintReadIT`, `ComplaintScreen.resident.test.tsx` |
| AC-4.4 | T-9, T-10a, T-11 to T-14 | R1, R3, R5 to R7 | `ResidentViewShapeTest`, `ComplaintEntryIT` (byte for byte), `ComplaintVisibilityTableIT`, `ComplaintHiddenStepsIT` (amended 2026-12-25, 0.7) |
| AC-4.5 | T-25, T-29 | S-55 | `MyComplaintsScreen.test.tsx` |
| AC-4.6 | T-9 | R1 | `ComplaintReadIT` |
| AC-4.7 | T-27 | S-55, S-57 | `complaints.screens.spec.ts` |
| AC-4.8 | T-20, T-27, T-31 | R3, H3, Inbox | `ComplaintOpenIT`, `complaints.spec.ts`, `pushTarget.test.ts` |
| AC-4.9 | T-15 | R1, R3 | `ComplaintTimingIT` |
| AC-5.1 | T-9 | all reads | `ComplaintVisibilityTest`, `ComplaintVisibilityIT` |
| AC-5.2 | T-9, T-15 | all | `ComplaintPermissionMatrixIT` (401 row) |
| AC-5.3 | T-9, T-15 | R1, R3 | `ComplaintVisibilityTableIT` |
| AC-5.4 | T-9, T-15 | R1 | `ComplaintVisibilityTableIT` |
| AC-5.5 | T-9 | all reads | `ComplaintVisibilityIT` |
| AC-5.6 | T-9 | all reads, H3 mark | `ComplaintVisibilityIT` |
| AC-5.7 | T-9 | R1, R3 | `ComplaintVisibilityIT` |
| AC-5.8 | T-9, T-15 | H1, R3 | `ComplaintPermissionMatrixIT`, `ComplaintVisibilityTableIT` |
| AC-5.9 | T-9 | H3, R1 | `ComplaintVisibilityIT` |
| AC-5.10 | T-15 | all | `ComplaintIsolationIT` |
| AC-5.11 | T-17, T-18 | R9, H12 | `ComplaintEntryPhotoIT`, `ComplaintPhotoCrossIT` |
| AC-5.12 | T-9, T-18 | R3, R9 | `ComplaintVisibilityIT`, `ComplaintPhotoRemovalIT` |
| AC-5.13 | T-9 | `ComplaintVisibility` | ArchUnit rule 2 of 5.5 |
| AC-5.14 | T-15, T-18, T-20 | 10.3 | `ComplaintVisibilityTableIT`, `ComplaintOpenIT` |
| AC-6.1 | T-9, T-26, T-30 | H1, S-58 | `ComplaintReadIT`, `AllComplaintsScreen.test.tsx` |
| AC-6.2 | T-14, T-26 | H1, S-58 | `ComplaintListIT`, `AllComplaintsScreen.test.tsx` |
| AC-6.3 | T-14 | H1 | `ComplaintListIT` |
| AC-6.4 | T-14, T-26 | H2, S-58 | `ComplaintFiguresIT`, `AllComplaintsScreen.test.tsx` |
| AC-6.5 | T-9, T-26 | H3, S-57 | `ComplaintReadIT`, `ComplaintScreen.handler.test.tsx` |
| AC-6.6 | T-9 | H3 | `ComplaintApiShapeTest`, `ComplaintReadIT` |
| AC-6.7 | T-26, T-30 | S-58 | `AllComplaintsScreen.test.tsx` |
| AC-6.8 | T-9, T-15, T-24 | H1 to H13, menu | `ComplaintPermissionMatrixIT`, `menu.test.ts` |
| AC-6.9 | T-15 | H1, H2 | `ComplaintTimingIT` |
| AC-6.10 | T-26 | S-58 | `AllComplaintsScreen.test.tsx`, `ComplaintApiShapeTest` (no export path) |
| AC-7.1 | T-11, T-26, T-30 | H4, H5 | `ComplaintAssignIT`, `AssignDialog.test.tsx` |
| AC-7.2 | T-11 | H5 | `ComplaintAssignIT` |
| AC-7.3 | T-11, T-26 | H6 | `ComplaintAssignIT`, `ResidentViewShapeTest` |
| AC-7.4 | T-11 | H5 | `ComplaintAssignIT` |
| AC-7.5 | T-11, T-20 | H1, H2, H3 | `ComplaintAssignIT`, `ComplaintNotificationIT` |
| AC-7.6 | T-11 | H5 | `ComplaintStepsRaceIT` |
| AC-8.1 | T-11, T-20 | H7 | `ComplaintStepsIT`, `ComplaintNotificationIT` |
| AC-8.2 | T-11, T-20 | H8 | `ComplaintStepsIT`, `ComplaintNotificationIT` |
| AC-8.3 | T-8, T-11 | H8 | `ComplaintRulesTest`, `ComplaintStepsIT` |
| AC-8.4 | T-11 | H9 | `ComplaintStepsIT` |
| AC-8.5 | T-11, T-26 | H10 | `ComplaintStepsIT`, `ComplaintTargetsIT` |
| AC-8.6 | T-8, T-11 | H5 to H10, R5 to R7 | `ComplaintStatusPolicyTest`, `ComplaintStepsIT` |
| AC-8.7 | T-11, T-12 | the same, R7 | `ComplaintStepsRaceIT`, `ComplaintRaiserStepsIT` (resolve against withdraw; amended 2026-12-25, A-1) |
| AC-8.8 | T-11 | H5 to H13 | `ComplaintStepsRaceIT` |
| AC-8.9 | T-11, T-20 | H5 to H10 | `ComplaintStepsRaceIT`, `ComplaintNotificationIT` |
| AC-9.1 | T-12, T-25, T-29 | R3 (`confirmUntil`), S-57 | `ComplaintScreen.resident.test.tsx` |
| AC-9.2 | T-12 | R5 | `ComplaintRaiserStepsIT` |
| AC-9.3 | T-12 | R6 | `ComplaintRaiserStepsIT`, `ComplaintTargetsIT` |
| AC-9.4 | T-12 | R7 | `ComplaintRaiserStepsIT` |
| AC-9.5 | T-21 | clock job | `ComplaintAutoCloseIT` |
| AC-9.6 | T-21 | clock job, R6 | `ComplaintAutoCloseIT` |
| AC-9.7 | T-8, T-12, T-13 | all writes | `ComplaintStatusPolicyTest`, `ComplaintEntryIT` |
| AC-9.8 | T-12 | R5 to R7 | `ComplaintRaiserStepsIT` |
| AC-9.9 | T-12, T-21 | R5, clock job, H9 | `ComplaintAutoCloseIT`, `ComplaintStepsRaceIT`, `ComplaintRaiserStepsIT` (old `statusVersion`; amended 2026-12-25, A-1) |
| AC-9.10 | T-21 | clock job | `ComplaintClockTwoRunnersIT`, `ComplaintClockIsolationIT` |
| AC-10.1 | T-13, T-25, T-29 | R4, H11 | `ComplaintEntryIT` |
| AC-10.2 | T-17 | R4, H11 | `ComplaintEntryPhotoIT` |
| AC-10.3 | T-13, T-26, T-30 | H11 | `ComplaintEntryIT`, `ComplaintHiddenStepsIT`, `HandlerEntryBox.test.tsx` |
| AC-10.4 | T-26, T-30 | S-57 handler | `HandlerEntryBox.test.tsx`, phone handler test |
| AC-10.5 | T-13 | no such endpoint | `ComplaintApiShapeTest` (no PUT or DELETE of an entry) |
| AC-10.6 | T-13 | R4, H11 | `ComplaintEntryIT` |
| AC-10.7 | T-13, T-27 | R4, H11 | `ComplaintEntryIT`, `complaints.spec.ts` |
| AC-10.8 | T-13 | R4, H11 | `ComplaintEntryIT` |
| AC-10.9 | T-13 | R4, H11 | `ComplaintEntryIT` |
| AC-10.10 | T-13 | R4 (400), H11 (403); criterion corrected 2026-12-25, A-6 | `ComplaintEntryIT` |
| AC-10.11 | T-20 | R4, H11 | `ComplaintNotificationIT`, `ComplaintCommentThrottleIT` |
| AC-11.1 | T-17, T-26 | H13 | `ComplaintPhotoRemovalIT` |
| AC-11.2 | T-14, T-26 | H13 | `ComplaintTextRemovalIT` |
| AC-11.3 | T-17, T-25, T-29 | R10, H13 | `ComplaintPhotoRemovalIT` |
| AC-11.4 | T-14, T-17 | H13 | `ComplaintTextRemovalIT`, `ComplaintAuditIT` |
| AC-11.5 | T-14, T-17 | R10, H13 | `ComplaintTextRemovalIT`, `ComplaintPhotoRemovalIT` |
| AC-11.6 | T-14, T-17 | H13 | `ComplaintTextRemovalIT`, `ComplaintPhotoRemovalIT` |
| AC-12.1 | T-12, T-25, T-29 | R5, R8 | `ComplaintRatingIT`, `StarRating.test.tsx` |
| AC-12.2 | T-12 | R8 | `ComplaintRatingIT` |
| AC-12.3 | T-12, T-25 | R8, `actions.rate` | `ComplaintRatingIT`, `ComplaintScreen.resident.test.tsx` |
| AC-12.4 | T-12 | R8 | `ComplaintRatingIT` |
| AC-12.5 | T-12, T-20, T-26 | R3, H1, H3 | `ComplaintRatingIT`, `ComplaintNotificationIT` (no message) |
| AC-12.6 | T-14 | H2 | `ComplaintFiguresIT` |
| AC-12.7 | T-14 | H13 | `ComplaintTextRemovalIT` |
| AC-13.1 | T-10, T-26 | R2, H1, H3 | `ComplaintRaiseIT`, `ComplaintTargetsTest` |
| AC-13.2 | T-8 | | `ComplaintTargetTimesTest` |
| AC-13.3 | T-8 | | `ComplaintTargetTimesTest` |
| AC-13.4 | T-11 | H7, H8, H11 | `ComplaintTargetsIT` |
| AC-13.5 | T-11 | H8, H9, R6 | `ComplaintTargetsIT` |
| AC-13.6 | T-11, T-21 | H10 | `ComplaintTargetsIT`, `ComplaintReminderIT` |
| AC-13.7 | T-9, T-21 | R1, R3 | `ResidentViewShapeTest`, `ComplaintReminderIT` |
| AC-13.8 | T-21 | clock job | `ComplaintReminderIT` |
| AC-13.9 | T-21 | clock job | `ComplaintReminderIT` |
| AC-13.10 | T-21 | clock job | `ComplaintReminderIT` |
| AC-13.11 | T-21 | clock job | `ComplaintWeeklySummaryIT` |
| AC-13.12 | T-21, T-23 | clock job, gate | `ComplaintReminderIT`, `ComplaintClockTwoRunnersIT`, `ComplaintHeldPushIT` (c) |
| AC-13.13 | T-21 | clock job | `ComplaintReminderIT` (down over the moment; within 15 minutes by the 5-minute run) |
| AC-13.14 | T-8 | `ComplaintTargets` | `ComplaintTargetsTest`; ArchUnit: only `ComplaintTargets` holds the numbers (review) |
| AC-14.1 | T-20, T-31 | notification settings (F-010 screens) | `ComplaintNotificationIT` (Category listed, switch), phone settings test |
| AC-14.2 | T-20 | R2 | `ComplaintNotificationIT` |
| AC-14.3 | T-20 | H5 | `ComplaintNotificationIT` |
| AC-14.4 | T-20, T-21 | H7 to H9, R6, R7, clock job | `ComplaintNotificationIT` (one test per row) |
| AC-14.5 | T-20 | R4, H11 | `ComplaintCommentThrottleIT` |
| AC-14.6 | T-20 | all | `ComplaintNotificationIT` |
| AC-14.7 | T-20 | all | `ComplaintMessageContentIT` |
| AC-14.8 | T-20 | worker | `ComplaintNotificationIT` (moved out between request and processing) |
| AC-14.9 | T-19, T-23 | worker | `SourceGatePerPersonIT`, `ComplaintHeldPushIT` |
| AC-14.10 | T-20 | Inbox "Open" | `ComplaintOpenIT` |
| AC-14.11 | T-20 | Templates | `ComplaintTemplatesTest` |
| AC-14.12 | T-20 | notification log (F-010 screen) | `ComplaintNotificationIT` (types in the log list) |
| AC-14.13 | T-20 | worker | `ComplaintNotificationTimingIT` |
| AC-15.1 | T-10 | R2 | `ComplaintLimitsIT`, `ComplaintRaiseParallelIT` |
| AC-15.2 | T-10, T-10a | R2 | `ComplaintLimitsIT` (with `complaintsOfAFlatHeLeftDoNotCount`; amended 2026-12-25, A-2, Q30) |
| AC-15.3 | T-13, T-17, T-18 | R4, H11, U1 | `ComplaintEntryIT`, `ComplaintEntryPhotoIT`, `ComplaintPendingPhotosIT` |
| AC-15.4 | T-10, T-15 | all writes | `ComplaintBodyLimitIT`, `RequestListRulesTest` |
| AC-15.5 | T-22 | clock job | `ComplaintPhotoRetentionIT` |
| AC-15.6 | T-25, T-29 | S-56, S-57 | form and screen tests |
| AC-16.1 | T-1, T-7 | V24, V25 | `RlsInventoryIT` |
| AC-16.2 | T-7, T-15, T-24 | all | `ComplaintPermissionMatrixIT`, `menu.test.ts` |
| AC-16.3 | T-15 | all writes | `ComplaintAuditIT` |
| AC-16.4 | T-15, T-20 | | `ComplaintLogIT`, `ComplaintMessageContentIT` |
| AC-16.5 | T-15 | request classes | `RequestListRulesTest` |
| AC-16.6 | T-24, T-20 | texts | i18n key-parity test, `ComplaintTemplatesTest` |
| AC-16.7 | T-24, T-31 | `PlainText` | `noHtmlInComplaints.test.ts` (web, phone) |
| AC-16.8 | T-2, T-27 | R1, H1, screens | `PageLimitWalkIT` (21 lists), `complaints.screens.spec.ts` |
| AC-16.9 | T-7 | module | `ArchitectureRulesTest.complaintsStayAlone` |
| AC-16.10 | T-27 | web | `web/e2e/complaints.spec.ts` |
| AC-17.1 | T-32, T-33 | `tools/load-test` | run record |
| AC-17.2 | T-33 | | run record: P1 to P6 |
| AC-17.3 | T-33 | | `03-dev-notes.md` |
| AC-17.4 | T-32, T-33 | | 429 share in the run record |
| AC-17.5 | T-33 | | dev notes; handoff only after a passed run |

**Self-check:** US-1 20, US-2 10, US-3 15, US-4 9, US-5 14, US-6 10, US-7 6, US-8 9, US-9 10, US-10 11, US-11 6, US-12 7, US-13 14, US-14 13, US-15 6, US-16 10, US-17 5 = 175 rows. Every row has a task and a test or a named record.

## Registry plan (the developer adds each line in the task that builds it)
| Section of `FEATURE_REGISTRY.md` | Entries |
|---|---|
| Backend, shared | `UploadTries`, `UploadTurns` (T-1); page limit in `PageQueryArgumentResolver`, `PageLimitWalkIT` (T-2); `MallocArenaCheck` refuses (T-3); `NotificationSourceGate.closedFor`, `Waiting` (T-19); `FlatRecipients.flatIdsByLabel` (T-14) |
| Backend, module `complaint` | `ComplaintVisibility`, `ComplaintHandlers`, `ComplaintStatusPolicy`, `ComplaintTargets`, `ComplaintTargetTimes`, `ComplaintFigures`, `ComplaintPhotos`, `ComplaintClockJob`, `ComplaintApiSupport` (test) |
| Database | `upload_attempt`, the five complaint tables, X-11, X-12 |
| Shared front-end | `api/complaints`, `validation/complaints`, `PHOTO_FILE_LIMITS`, `multipart` phone file, `complaintNumber` |
| Web | `PlainText`, `StarRating`, `ComplaintTimeline`, `useFileUploads` (failed files stay) |
| Mobile | `usePhotoUploads`, `PhotoUploadList`, `pickPhoto`, `shrinkPhoto`, `photoCache`, `PlainText`, `StarRating` |
| Tools | `tools/load-test/` |

*(Renewed 2026-12-25 with the amendment of section 0.7; the block for slice 0 stood here before.)*

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: slice 1 is built (CI 51738056871 green on `3a17918`), the developer's three questions are answered in `02-design.md` section 0.7, committed and pushed; status "In development" |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q30 have their defaults applied for your review; none is approved. New is Q30: the limit of 10 complaints that are not closed counts only the complaints the person may still see |

**Copy-paste prompt:**
> Use the **developer** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`), **slice 2 only (T-10a first, then T-11 to T-15)**.
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-4 to US-13, Q30) → `02-design.md` (**section 0.7 first**, then 3, 5.4.2, 5.4.3, 7, 9 slice 2 with T-10a, traps 6 to 9 and 16 to 20) → `03-dev-notes.md` (sections 11 to 19) → the latest note in `HANDOFF.md` (architect → developer, 2026-12-25, amendment).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `02-design.md` has section 0.7, `com.hsp.complaint` exists with `ComplaintVisibility`, the plan status of F-009 is "In development", the tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: T-10a (the nine changes to the slice 1 code, own commit), then T-11 to T-15, one commit per task → code, the tests named in design 9 including those marked "(0.7)", and the slice 2 part of `03-dev-notes.md`, committed and pushed, CI green.
> 5. Focus on: no hidden step may show in a resident answer (`ComplaintHiddenStepsIT`, tests first). Reuse: `ComplaintVisibility.findForUpdate` and `mine`, `ComplaintStatusPolicy`, `ComplaintLock`, `ComplaintRules.require`, `RequestKeys`, `ComplaintApiSupport`. Watch out: raiser steps compare `statusVersion`, handler steps `stateVersion`, and every change of status raises `state_version`; `last_public_at` moves only with an entry the raiser sees; the key is unique in the society, so read by key first and answer `COMPLAINT_ALREADY_SAVED`; person lock before the complaint row; `V25__complaints.sql` is not edited and there is no V26; no upload address and no messages in this slice; own containers and ports only.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: developer, slice 3).
