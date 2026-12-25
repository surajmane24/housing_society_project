# F-008 Notices & news: Requirements
**Author:** business-analyst · **Date:** 2026-12-24 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (rows F-008, F-009, F-011, F-012, F-016, F-018; backlog B-041, B-045, B-051, B-056, B-058; Phase 1 phase-end checks), `docs/FEATURE_REGISTRY.md`, ADR-017 (file storage), F-010 `01-requirements.md` (glossary, section 1a row F-008, US-9, US-10, BR-10, BR-11, BR-13), F-007 `01-requirements.md`, `05-security-report.md` (SEC-1), `06-manager-review.md` and the last note of its `HANDOFF.md`, F-006 `05-security-report.md` (SEC-1), and the code named in sections 11 and 13.

**Standing decisions of the product owner that apply here**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For F-008 (2026-12-24):** "run without stopping. For business questions, use the recommended defaults, record them in the requirements, and list them for me at the end. Ask me only if there is no safe default. Start development with B-056, B-051 and B-058." So every question of section 10 has its default **applied**, with the status "Default applied (product owner to review)". None is approved. Rules marked **[Qn]** rest on question Qn; the product owner can still change them, at the latest before the developer starts the story concerned. **No question is blocking.**

## 0. Scope in one view
The plan row: "Admin posts notices/news (text, images, PDF), categories, pin/expiry, read receipts, resident news feed. First developer task: B-056, B-051 and B-058, with a security re-check, before F-008 stores its first file. Files through `FileStorageService` (ADR-017)."

| Part | Stories |
|---|---|
| Carry-over, first developer task, then a security re-check | US-1 |
| The committee writes, publishes, pins, limits in time, corrects and withdraws notices | US-2 to US-7 |
| Residents read: news feed and notice, web and phone | US-8, US-9 |
| Who may see which notice and which file | US-10 |
| Read receipts | US-11 |
| Messages through F-010 | US-12 |
| Protection, audit, isolation, texts | US-13 |

Nothing else is added. **B-060 and B-052 are not decided here**: they wait for the product owner. Polls (F-016), complaints (F-009), the document repository (F-017), events with RSVP (F-018) and advertisements (F-011) are other plan rows (section 9).

**New ground in F-008:** for the first time **residents open stored files**. Until now only Society Admin and Treasurer could open a file (F-007). US-10 says exactly who may open what, and Q7 states the risk of PDFs.

## 1. Goal & business value
The committee puts a notice on a digital notice board: a title, a text, pictures and PDFs, in a category. A notice can be pinned to the top and can have a last day. Every resident finds the notices in one feed on the web and on the phone and gets a message when a new one is published. The committee sees how many people, and who, have opened a notice.
Business value: today notices hang on a board in the lobby and go round in chat groups, where tenants and family members are often missing and nobody knows who has seen what. With F-008 each current resident gets every notice, people who moved out get none, and the committee can show that a notice was read.

## 2. Roles affected
| Role | In F-008 |
|---|---|
| Society Admin | Writes, publishes (also as Urgent), pins, corrects and withdraws notices; uploads files; sees every notice in every status; sees the read receipts with names [Q2, Q13] |
| Committee member | The same as the Society Admin [Q2] |
| Treasurer | Reads published notices like a resident. Does not write notices and does not see drafts or read receipts [Q2] |
| Resident – Owner, Tenant, Family member | Read the feed and each live notice with its files; see only their own "New" mark. **Upload nothing.** See nobody else's reading |
| System | Works out "Expired" from the last day; deletes files that belong to no notice (existing job of F-007) |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Notice:** one post of the committee: title, category, text, 0 to 5 files. "News" is a notice of the category "News" [Q1]. There is one kind of post.
- **Manager (of notices):** a Society Admin or Committee member [Q2].
- **Reader:** any person who may see live notices (rule BR-4).
- **Status:** **Draft** (not yet published), **Published**, **Expired** (published, and the last day is over), **Withdrawn** (taken back by a manager, final).
- **Live notice:** Published and not Expired. Only live notices are in the feed.
- **Feed (news feed):** the list of live notices that every reader sees.
- **Pinned:** kept at the top of the feed.
- **Show until:** the optional last day on which a notice is live.
- **Urgent:** a notice published with the Urgent mark. Its message uses the Priority `Urgent` of F-010.
- **Content change:** a change of the title, the text or the files of a published notice. A change of category, pin or "Show until" is not a content change.
- **Read receipt:** the record that one person opened one live notice, with the time.
- **File:** a picture (JPEG, PNG) or a PDF attached to a notice.
- "Not found" means the same answer as for an id that does not exist.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or section 6 puts the screen on one platform [Q17]. On mobile, "Then" is proven by automated tests. Dates are dd-MMM-yyyy and times are shown in Asia/Kolkata (IST). Text lengths are counted in characters (an emoji is one character) after every kind of space at both ends is removed (lessons B-050, B-055, B-057). "CI machine" means the GitHub Actions runner.

### US-1 Carry-over: safe pictures, safe lists, an honest "Save" (B-056, B-051, B-058)
As the product owner I want the three open weaknesses of the file and request code closed before notices store their first file, so that F-008 and F-009 build on safe ground. **This is the first developer task. No notice file code is started before AC-1.18 has passed.**

*Part A: memory and time of picture decoding (B-056, F-007/SEC-1)*
- **AC-1.1** Given a JPEG or PNG whose header gives a width × height × number of colour components above the budget that the design sets, When it is uploaded through any file endpoint, Then it is refused as "picture too large" before any pixel is decoded. Proven with the picture of F-007/SEC-1 (178 bytes, full colour detail 4:4:4, progressive, about 50 megapixels): refused within 1 second, and the memory of the server process grows by less than 50 MB.
- **AC-1.2** Given a JPEG with more passes (scans) than the limit that the design sets (not above 100), Then it is refused before decoding. Proven with the 10 KB file of 1,000 passes: refused within 1 second.
- **AC-1.3** Given any JPEG or PNG of at most 5 MB that passes both header checks, Then its cleaning ends, accepted or refused, within 10 seconds on the CI machine. No picture holds a picture place longer than that.
- **AC-1.4** Given as many of the heaviest pictures that the checks still allow as may be cleaned at the same moment (`max-concurrent`), Then the server process needs no more memory on top of its rest state than the figure the README states. The figure is measured in a container and written in the dev notes; a container with exactly the memory the README asks for is not stopped.
- **AC-1.5** Given ordinary photos (a 12-megapixel phone photo as baseline and as progressive JPEG with a turned orientation, a full-colour 4:4:4 photo of 2,000 × 1,500 pixels, a PNG with transparency), Then they are accepted as before and stored upright without metadata. Every file test of F-007 passes without being weakened.
- **AC-1.6** Given the repository, Then automated tests pin both cases (AC-1.1, AC-1.2); each fails on the code as it was before the fix.
- **AC-1.7** Given ADR-017 (a dated amendment), the README section "File storage", the comment in `application.yml` and the comment in `ImageCleaner`, Then all four state the same measured memory per picture and for the default number of pictures at a time, and the same default. The interim advice of B-056 ("`HSP_STORAGE_IMAGE_MAX_CONCURRENT=1` and 400 MB") is either confirmed by the measurement or replaced.

*Part B: large lists of empty elements (B-051, F-006/SEC-1)*
- **AC-1.8** Given each of these requests: one-time charge preview and issue (`OneTimeChargeForm`), my notification settings (`MyNotificationSettingsUpdate`), flats of a charge head (`HeadFlatsUpdate`), confirm links (`ConfirmLinksRequest`), transfer (`TransferRequest`) and tenancy (`TenancyRequest`), When a logged-in person sends a list of 40,000 empty elements (about 200 KB), Then the request is refused (400 or 413) within 1 second on the CI machine and nothing is saved. One test per request.
- **AC-1.9** Given a list within its size limit that holds one empty element among valid ones, Then the request is refused with a field error at that list, as before, and nothing is saved.
- **AC-1.10** Given a valid list at the largest size that each request allows today (for example 5,000 flats of a charge head, or all flats of a society with 2,000 flats in a one-time charge), Then it is accepted as before.
- **AC-1.11** Given the test recorded in `OneTimeSecurityTesterIT` for F-006/SEC-1, Then it is turned round: it now asserts the fast refusal.
- **AC-1.12** Given all request classes of the backend, Then none marks the elements of a list as required in the way that caused B-051. The dev notes list the classes that were checked.

*Part C: "Save" after a failed or refused upload (B-058, F-007/BUG-2)*
- **AC-1.13** (web) Given the expense form with a chosen file whose upload failed or was refused (too large, wrong kind, storage not reachable, upload limit), When I press "Save", Then nothing is saved, the form keeps my values, and at that file I read "This file was not uploaded. Remove it or choose it again."
- **AC-1.14** (web) Given I then remove that file, or choose it again and the upload works, When I press "Save", Then the expense is saved with exactly the files shown in the list.
- **AC-1.15** (web) Given a file is still on its way, Then "Save" is not possible until it has arrived or failed (unchanged).
- **AC-1.16** Given the rule of AC-1.13, Then it lives in the shared upload piece, so that every form with uploads behaves the same. Proven on the expense form and on the notice form (AC-3.8).
- **AC-1.17** Given F-007 AC-1.8 and AC-2.12, Then both pass in full: with the storage stopped, "Save" of an expense with a chosen file saves no expense. The last step of the first test in `web/e2e/expenses-tester.spec.ts` is turned round.

*Gate*
- **AC-1.18** Given US-1 is built, Then the security tester re-checks B-056 and B-051 on a running server (the two crafted pictures of AC-1.1 and AC-1.2, the heaviest allowed pictures at the same moment in a container with the README memory, and the request of AC-1.8 on all six requests) and writes the result into `05-security-report.md`, **before any task that lets F-008 store a file is started**. A failed re-check sends US-1 back to the developer.

### US-2 Write a notice as a draft
As a manager I want to prepare a notice and save it as a draft so that I or a colleague can check it before residents see it.
- **AC-2.1** (web) Given I am a Society Admin or Committee member, When I open "New notice", Then I see the form of section 5.1 (title, category, text, files, "Show until" empty, "Pin" off) and the line "Everybody in the society can read a published notice. Do not write phone numbers, dues of named flats or other personal data."
- **AC-2.2** (web) Given valid data, When I choose "Save as draft", Then the notice exists with status **Draft**, "created by" me and the time, it is in the list of all notices, and an audit row is written. No resident sees it and no message is sent.
- **AC-2.3** Given no title, a title shorter than 3 or longer than 120 characters, no category, a category outside the list, a text shorter than 3 or longer than 5,000 characters, control or format characters in the title or the text (line breaks are allowed in the text only), or a "Show until" day before today or more than 365 days after today, When I save, Then I see an error at each such field, all errors at once, and nothing is saved.
- **AC-2.4** Given a title or text such as `<script>alert(1)</script>`, `<img src=x onerror=alert(1)>`, `**bold**`, `[pay here](http://example.test)` or `=1+1`, When I save, Then it is stored exactly as typed.
- **AC-2.5** (web) Given a draft, Then every manager can open and change it, not only the person who created it. Given two managers save the same draft, Then the first save wins and the second person reads "This notice was changed by someone else. Please open it again."; nothing of the second save is stored.
- **AC-2.6** (web) Given a draft, When a manager deletes it after a confirmation, Then it is in no list any more, its files are deleted from the storage within 24 hours, and an audit row is written. Only a draft can be deleted.
- **AC-2.7** Given I press "Save as draft" twice, or the browser sends the same request again after a lost connection, Then exactly one draft exists.
- **AC-2.8** Given a Treasurer, Owner, Tenant or Family member, Then there is no "New notice" action, and a notice sent straight to the server is refused with "You do not have access" (403).

### US-3 Attach pictures and PDFs
As a manager I want to add pictures and PDF circulars to a notice so that residents get the whole information. As the product owner I want that only the committee can put files into HSP through notices.
- **AC-3.1** (web) Given the notice form, When I choose files, Then I can attach up to **5** files of the kinds **JPEG, PNG or PDF**, each at most **5 MB**; I see each chosen file (a small picture or a PDF mark) and can take it away before saving. A notice without files is allowed. [Q6]
- **AC-3.2** Given a file that is empty, larger than 5 MB, a sixth file, a file whose **content** is not JPEG, PNG or PDF (for example an HTML, SVG, GIF, HEIC or program file named `notice.pdf`), a picture that cannot be read, or a picture above the limits of US-1, Then that file is refused with a message that names the reason; the server decides by the content. The other files and my form values stay.
- **AC-3.3** (web) Given a photo whose longer side is more than 2,000 pixels, When I attach it, Then the browser makes it smaller before sending and it is accepted (as F-007 AC-2.3).
- **AC-3.4** Given a photo with location, camera data or a turned orientation, or a file named `Flat 302 legal notice.pdf`, When it is saved, Then the stored picture carries none of that data and stands upright, the name I gave is not stored, shown or logged, and a download gets a made name such as `notice-2026-12-24-1.pdf`.
- **AC-3.5** Given a Treasurer, Owner, Tenant or Family member, When they send a file to the upload address of notices, Then it is refused (403) and nothing is stored. **No resident can upload anything in F-008.**
- **AC-3.6** Given a file that was uploaded in another society, by another person, for another purpose (for example an expense bill), or that already belongs to another notice, When its id is sent in a save, Then it is refused as "not found" and nothing is saved.
- **AC-3.7** (web) Given a notice in status Draft, Published, Expired or Withdrawn, When a manager takes a file away (with a confirmation on a published, expired or withdrawn notice), Then nobody can open that file from that moment, it is deleted from the storage within 24 hours (not only hidden), and an audit row says that a file was removed. Files can be added to a Draft, Published or Expired notice, never to a Withdrawn one. [Q19]
- **AC-3.8** (web) Given the notice form with a chosen file whose upload failed or was refused, When I press "Save as draft", "Save" or "Publish", Then nothing is saved or published and I am asked to remove the file or choose it again (AC-1.13).
- **AC-3.9** Given the storage does not answer, When I save or publish a notice with new files, Then I see "Files cannot be saved right now. Please try again." and nothing is saved or published. When anybody opens a notice, Then its text is shown and each file shows "This file cannot be shown right now".
- **AC-3.10** (web) Given I attach a PDF, Then the form shows: "HSP does not check PDF files for viruses. Attach only files you made yourself or trust. Every resident can download this file." [Q7]
- **AC-3.11** Given files uploaded for a form that was never saved, Then they are deleted from the storage within 24 hours, and a person with 20 such files cannot upload another until they save or the time has passed (existing rules of the file store).

### US-4 Publish a notice
As a manager I want to publish a notice so that every resident can read it and is told about it.
- **AC-4.1** (web) Given a valid draft, When I choose "Publish", Then I read "This notice will be shown to <n> people of <society name>, and they get a message." When I confirm, Then the status is **Published**, "published by" me and the time are stored, the notice is in the feed, and an audit row is written.
- **AC-4.2** (web) Given the form of a new notice, When I choose "Publish" without saving a draft first, Then the notice is saved and published in one step with the same confirmation.
- **AC-4.3** Given a draft that breaks a rule of AC-2.3 (for example its "Show until" day is now in the past), When I publish, Then it is refused with the error at the field and nothing changes.
- **AC-4.4** Given I confirm twice, the request is repeated, or two managers publish the same draft at the same moment, Then the notice is published once, each person gets one message (AC-12.5), and the second manager reads "This notice is already published".
- **AC-4.5** (web) Given the tick "Publish as Urgent", When I choose "Publish", Then the confirmation reads "Urgent: <n> people get a push message at once, also at night and also when they switched off push messages for notices." After I confirm, the notice carries the mark **Urgent** in the feed and in its details. [Q16]
- **AC-4.6** Given 3 Urgent notices were published in the society in the last 24 hours, When a manager publishes a fourth as Urgent, Then it is refused with "At most 3 Urgent notices in 24 hours. The next one is possible after <date time>.", and the manager can publish it without the Urgent mark. Two managers at the same moment cannot pass the limit. [Q16]
- **AC-4.7** Given a published notice, Then its Urgent mark cannot be set or taken away any more.
- **AC-4.8** Given I was deactivated or lost my committee role after I opened the page, When I publish, Then it is refused and nothing changes.
- **AC-4.9** Given a society whose notices 6,000 people may see, When I publish, Then the answer arrives within 3 seconds on the CI machine; publishing does not wait for the messages.
- **AC-4.10** Given a published notice, Then it cannot become a draft again and cannot be deleted; it can be changed (US-6), expire (US-5) or be withdrawn (US-6).

### US-5 Pin a notice and set its last day
As a manager I want to keep important notices on top and let dated notices disappear by themselves so that the feed stays useful.
- **AC-5.1** (web) Given a live notice, When I pin it, Then it stands above all notices that are not pinned, for every reader, with the mark **Pinned**; among pinned notices the one pinned last comes first.
- **AC-5.2** (web) Given 3 notices are pinned, When I pin a fourth, Then it is refused with "At most 3 notices can be pinned. Unpin one first." [Q10]
- **AC-5.3** (web) Given a pinned notice, When I unpin it, Then it returns to its place by the time it was published.
- **AC-5.4** Given a pin or an unpin, Then no message is sent, no read receipt changes, no "Updated" line appears, and an audit row is written.
- **AC-5.5** Given a published notice with "Show until 26-Dec-2026", Then it is live until 26-Dec-2026 23:59 IST. From 27-Dec-2026 00:00 IST its status is **Expired**: it is not in the feed, a person who is not a manager cannot open it or its files (AC-10.5), and it stays in the list of all notices. [Q9]
- **AC-5.6** Given a notice without a "Show until" day, Then it never expires.
- **AC-5.7** (web) Given an Expired notice, When a manager sets "Show until" to today or later, or clears it, Then the notice is live again at its place by the time it was first published; read receipts stay and no message is sent.
- **AC-5.8** Given a pinned notice expires or is withdrawn, Then it is no longer pinned and no longer counts towards the 3.
- **AC-5.9** Given the status follows the day at the moment of each request, When a person who opened a notice at 23:58 IST on its last day asks for one of its files at 00:01 IST, Then the file is refused (proven with a clock that the test sets).

### US-6 Correct or withdraw a published notice
As a manager I want to correct a mistake in a published notice or take a wrong notice back, and as the product owner I want that a read receipt always says what was read.
- **AC-6.1** (web) Given a Published or Expired notice, When a manager changes its title, text, category, files or "Show until" and saves, Then the new values are shown to everybody at once, "last changed by" and the time are stored, **no message is sent** and all read receipts stay. [Q11]
- **AC-6.2** Given the change was a content change (title, text, or a file added or removed), Then everybody reads "Updated <date time>" on the notice. Given only the category, the pin or "Show until" changed, Then no "Updated" line appears.
- **AC-6.3** Given a change, Then the rules of AC-2.3, AC-2.5 (changed by someone else) and US-3 hold as for a draft.
- **AC-6.4** (web) Given a Published or Expired notice, When a manager withdraws it with a reason of 5 to 200 characters, Then its status is **Withdrawn**: at once it is not in the feed and a person who is not a manager cannot open it or its files; the list of all notices shows it with the reason, who and when; an audit row is written. A reason shorter than 5 characters after the spaces are removed is refused by the server too.
- **AC-6.5** Given a Withdrawn notice, Then it cannot be changed, published, pinned or made live again; only its files can be taken away (AC-3.7). To tell residents something new, the manager writes a new notice.
- **AC-6.6** Given a notice that is Withdrawn or Expired, When a reader chooses "Open" on its Inbox item, Then they read "This is no longer available" and see no data of the notice (F-010 AC-4.6).
- **AC-6.7** Given the audit row of a change, Then it names the changed fields and the number of files added and removed; it never holds the title, the text or a file name.
- **AC-6.8** Given a manager changes a notice while another withdraws it, Then the first action wins and the second person reads the message of AC-2.5.

### US-7 All notices (the committee's list)
As a manager I want to see every notice with its status so that I can find, correct and follow up on them.
- **AC-7.1** Given I am a manager, When I open "All notices", Then I see every notice of the society in every status: title, category, status, the marks Urgent and Pinned, published on (or "Not published"), "Show until", number of files and, for published, expired and withdrawn notices, "Read by <x> of <y>". Newest first (published time; drafts by their last change); paged like every list.
- **AC-7.2** Given the list, When I filter, Then I can choose status and category and sort by the published time. When I type at least 2 characters into the search box, Then I see the notices whose title or text contains them, ignoring upper and lower case; `%`, `_` and `\` are taken as typed.
- **AC-7.3** Given a notice, When I open it as a manager, Then I see all fields, the files, the history (created by and when, published by and when, last changed by and when, withdrawn by and when with the reason), the read-receipt line (US-11) and the actions that its status allows.
- **AC-7.4** Given the list is empty, the filter matches nothing, or loading fails, Then I see the standard states of the list ("Try again" on failure).
- **AC-7.5** Given a person who is not a manager, Then there is no "All notices" and no "New notice" on web or phone, and the server refuses both (403).
- **AC-7.6** Given a society with 2,000 notices, When I open the list, Then it appears within 3 seconds on the CI machine.

### US-8 News feed for residents
As a resident I want one place with all current notices of my society so that I miss nothing.
- **AC-8.1** Given I am a reader (BR-4), When I open the menu item "Notices" (web and phone), Then I see the live notices: pinned first (AC-5.1), then newest published first. Each shows title, category, published date, the first 200 characters of the text as plain text, the marks Urgent, Pinned and **New** (I have not opened it), and the number of pictures and PDFs. 20 per page.
- **AC-8.2** Given the feed, When I filter, Then I can choose a category and "Unread only". When I type at least 2 characters into the search box, Then I see the live notices whose title or text contains them (rules of AC-7.2).
- **AC-8.3** Given notices in status Draft, Expired or Withdrawn, Then the feed, its search and its counts never show them, also not to a manager who looks at the feed.
- **AC-8.4** Given no live notice, a filter that matches nothing, or a failed load, Then I see "No notices yet", the no-match state, or "Try again".
- **AC-8.5** Given I am linked to several flats, or I am a resident and a committee member, Then I see each notice once.
- **AC-8.6** Given a notice that was published before I joined the society and is still live, Then I see it, marked New. [Q14]
- **AC-8.7** Given I open a notice and go back, Then it is no longer marked New and "Unread only" leaves it out.
- **AC-8.8** (web) Given the feed at 390 px and 1280 px in English, Hindi and Marathi, Then nothing scrolls sideways, long titles wrap and no raw text key is shown (screenshots).
- **AC-8.9** Given 2,000 live notices, When I open the feed, Then it appears within 3 seconds on the CI machine.

### US-9 Read a notice
As a resident I want to read a notice with its pictures and download its PDFs.
- **AC-9.1** Given a live notice, When I open it, Then I see the title, the category, the published date and time, "Updated <date time>" if there was a content change, the marks, the whole text with its line breaks, the pictures on the page, and "Download" at every file. A PDF is only downloaded, never shown inside an HSP page.
- **AC-9.2** Given the text holds `<b>`, `<script>`, `<img onerror=…>`, Markdown marks or a web address, Then all of it is shown as the characters that were typed: nothing is run, nothing is formatted, and a web address is plain text, not a link. [Q5]
- **AC-9.3** Given I am not a manager, Then the notice shows "From the committee of <society name>" and no name of the person who wrote or published it. [Q18]
- **AC-9.4** Given a live notice, When I open its details, Then my read receipt is recorded with the time, and my Inbox item about this notice, if I have one, becomes Read. Seeing the notice in the feed, getting the push or reading the Inbox item without "Open" records nothing.
- **AC-9.5** Given the details of a notice, Then I read the line "The committee can see that you opened this notice." [Q12]
- **AC-9.6** Given a notice with a PDF, Then next to its download I read "Attached by the committee. HSP does not check files for viruses." [Q7]
- **AC-9.7** (mobile) Given a picture, When I tap it, Then it opens full screen and can be enlarged. Given a PDF, When I choose "Download", Then it goes through the share sheet of the phone and the copy HSP made is deleted afterwards (existing behaviour, B-041).
- **AC-9.8** Given any file of a notice, Then it is sent as a download that is not kept by a cache and whose type the browser may not guess, and a picture is shown without any address that works without my login (ADR-017).
- **AC-9.9** Given the storage does not answer, Then the text is shown, each file shows "This file cannot be shown right now", and my read receipt is still recorded.
- **AC-9.10** Given "Open" on the Inbox item or a tap on the push of a notice, Then the same details open; if I am logged out, the login comes first, then the notice.

### US-10 Who may see which notice and which file
As the product owner I want one exact rule for who sees a notice and its files, because residents open stored files here for the first time.
- **AC-10.1** Given a live notice, Then it and each of its files can be seen by exactly these people: Active persons of the society who at that moment have a current link to any flat as Owner, Tenant or Family member, **or** hold a committee role (Society Admin, Treasurer, Committee member). Proven for each of the six roles.
- **AC-10.2** Given nobody is logged in, When the feed, a notice or a file is asked for, Then the answer is 401. No address of a notice or a file works without a login.
- **AC-10.3** Given a person whose last current flat link in the society has ended (move-out, sale, end of tenancy) and who holds no committee role, Then from their next request the feed, every notice and every file are refused. Given a person who left one flat and still has a current link to another flat of the society, Then they keep seeing the notices. The rule looks at the links at each request; it does not rely only on a role having been taken away.
- **AC-10.4** Given a Deactivated person, Then they are refused from their next request. Given a person with a resident role whom the committee has not yet linked to a flat, Then they see no notice and read "Notices appear here once the committee has linked you to your flat."
- **AC-10.5** Given a notice that is Draft, Expired or Withdrawn, When a person who is not a manager (Treasurer, Owner, Tenant, Family member) asks for it or for one of its files by id, Then the answer is "not found". No list, search, count or mark shows such a notice to them.
- **AC-10.6** Given a manager, Then they see the notices of every status and their files.
- **AC-10.7** Given a person of society A, When they ask for a notice, a file, the feed or the read receipts of society B, Then they get "not found" or only the data of society A; the same holds for the application database role bound to A (no rows).
- **AC-10.8** Given a file of a notice, Then it can be opened only through the notice it belongs to and by the rule of that notice. Given the id of an expense bill is asked for through a notice address, or the id of a notice file through an expense address, Then the answer is "not found".
- **AC-10.9** Given a person kept the address or the id of a notice or a file, When their access ends (they moved out, the notice was withdrawn or expired, the file was taken away), Then the next request gives nothing. The check runs at every request.
- **AC-10.10** Given a manager loses the committee role, Then from their next request they see what a resident sees if they still have a current flat link, and nothing otherwise.
- **AC-10.11** Given the rules above, Then one test table of persons (Society Admin, Treasurer, Committee member, Owner, Tenant, Family member, moved out, deactivated, not linked, other society, not logged in) against statuses (Draft, Published, Expired, Withdrawn) proves the same answer for the feed, the search, the details, each file, the "New" mark and "Open" from the Inbox.

### US-11 Read receipts
As a manager I want to see how many people, and who, have opened a notice so that I can follow up on important notices. As a resident I want that no neighbour can see what I read.
- **AC-11.1** Given a Published, Expired or Withdrawn notice, When a manager looks at it (web and phone), Then they see "Read by <x> of <y> people · <a> of <b> flats". <y> is the number of readers of the society now (AC-10.1), <x> those among them with a read receipt. <b> is the number of flats with at least one such reader; a flat counts in <a> when at least one of its current residents has a read receipt.
- **AC-11.2** (web) Given the same notice, When a manager opens "Read receipts", Then they see one row per reader: name, flat labels (all current flats of the person; "—" for a committee person without a flat), relation (Owner, Tenant, Family member, Committee), and "Read <date time>" or "Not read". Filters: Read, Not read, Read before the last update; search by name or flat; 20 per page. The list shows no mobile number and no e-mail address. [Q13]
- **AC-11.3** Given a person opened the notice at 10:00 and a content change was saved at 11:00, Then their row reads "Read <date> 10:00, before the last update" and the line of AC-11.1 adds "<n> of them before the last update". When the person opens the notice again, Then the addition is gone for them and the time of their first reading is kept.
- **AC-11.4** Given a person linked to two flats, Then they have one row, count once in the people, and both flats count as read.
- **AC-11.5** Given a person who read the notice and has since left the society or was deactivated, Then they are in no row and no count. Given a person who joined after the notice was published, Then they are in the list as "Not read" until they open it.
- **AC-11.6** Given a Treasurer, Owner, Tenant or Family member, Then they see no count and no list, and the server refuses both. No screen and no answer of the server gives a person who is not a manager the reading of another person or a number of readers.
- **AC-11.7** Given a Draft, Then it has no read receipts. Given an Expired or Withdrawn notice, Then its read receipts stay as they were; nobody can add one.
- **AC-11.8** Given one person opens the same notice on two devices at the same moment, Then one read receipt exists, with the earlier time.
- **AC-11.9** Given 6,000 readers, When a manager opens the line of AC-11.1 or a page of the list, Then it appears within 3 seconds on the CI machine.
- **AC-11.10** Given read receipts, Then they appear in no log line, no message and no export; F-008 has no export.

### US-12 Messages about notices
As a resident I want to be told about a new notice. As the product owner I want that notices follow the notification rules of F-010 and add none of their own.
- **AC-12.1** Given a notice is published without the Urgent mark, Then every reader (AC-10.1) except the person who published it gets one `NOTICE_PUBLISHED`: an Inbox item and a push, Category "Notices", Priority Normal, "New notice: <title of the notice>". Quiet hours, the person's own push switch and the push limit apply **exactly as F-010 defines them** for Normal messages (F-010 BR-10, BR-11, BR-13).
- **AC-12.2** Given a notice is published as Urgent, Then the same people get one `NOTICE_URGENT` with the Priority `Urgent` **exactly as F-010 defines it** (F-010 glossary "Priority", AC-10.2, BR-11); F-008 changes nothing of it. Proven: published at 23:30 IST, the push goes out at once and also reaches a person whose push switch for "Notices" is Off, while the push of a notice published without the mark at 23:30 IST is Held until 07:00.
- **AC-12.3** Given the Category "Notices", Then every person finds it in their notification settings (web and phone) with a push switch that is On at the start and can be switched Off, and the Society Admin finds both types in the notification log, without a change of the F-010 screens.
- **AC-12.4** Given the Inbox item of a notice, When the person chooses "Open", Then the notice opens; "Open" leads to the notice only while the person may see it (AC-6.6).
- **AC-12.5** Given one notice, Then each person gets at most one message about it, ever: a repeated publish request, a change, a pin, a new "Show until" day or a notice that becomes live again send nothing.
- **AC-12.6** Given a person linked to several flats, Then they get one message. Given a person who joins the society after the notice was published, Then they get no message about it and find it in the feed.
- **AC-12.7** Given the messages, Then no e-mail is sent for a notice [Q15]; the message holds the title, never the text, a file or a link to a file; the title passes the safe message text rule of F-010.
- **AC-12.8** Given a notice is withdrawn or expires while pushes about it still wait (Held for the quiet hours, or Queued), Then those pushes are not sent.
- **AC-12.9** Given the two Templates, Then they exist in English, Hindi and Marathi. The title of the notice is sent as the committee wrote it; HSP does not translate it.
- **AC-12.10** Given 6,000 readers, Then the Inbox items exist within 1 minute after publishing (as F-010 AC-1.6) and publishing itself is not slower (AC-4.9).

### US-13 Protection, audit, isolation and texts
As the product owner I want notices protected and recorded like every other part of HSP.
- **AC-13.1** Given every new table of F-008, Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-13.2** Given the actions of section 4a, Then they are in the permission matrix test for all six roles; a refused role gets "You do not have access" (403) and sees no menu item or button for it.
- **AC-13.3** Given every action of BR-18, Then an audit row exists with who and when. It holds no title, no text and no file name. Opening a notice or a file writes no audit row (the read receipt is the record of an opening).
- **AC-13.4** Given the logs, Then they hold no title, no text, no file name, no file content, no file address and no name of a reader.
- **AC-13.5** Given a save that names more than 5 files, or a request larger than the limit that the design sets for a notice, Then it is refused within 1 second, before any other check. A text of 5,000 Devanagari characters with 5 files is within the limit.
- **AC-13.6** Given every new request of F-008, Then no list in it marks its elements as required in the way of B-051; a list is checked for its size first.
- **AC-13.7** Given every new screen text, error text and Template, Then it exists in English, Hindi and Marathi. [Q20]
- **AC-13.8** Given the web app, Then its content security policy is not widened for notices; pictures are shown as in F-007.
- **AC-13.9** Given the existing automated tests of the other features, Then they pass without change, except the tests that US-1 turns round on purpose (AC-1.11, AC-1.17); each changed test is listed in the dev notes with the reason, and none is removed or weakened.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-13 (new) | On an Android phone and the iPhone 13: the feed and a notice are readable (long titles and Devanagari text wrap), a picture opens and can be enlarged, a PDF of a notice opens through the share sheet and arrives whole in another app, a tap on the push of a notice opens the notice | US-8, US-9, US-12 |
Not passed until run (B-007). The Manager adds DC-13 to B-007. Real push stays with DC-10; the deletion of shared copies stays with B-041.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012), files and read receipts included. |
| BR-2 | There is one kind of post, the notice. "News" is a category. [Q1] |
| BR-3 | Managers of notices are Society Admin and Committee member. They write, publish, pin, change, withdraw, upload and see read receipts. Treasurer and residents only read. [Q2] |
| BR-4 | **Readers:** an Active person of the society who at the moment of the request has a current link to any flat as Owner, Tenant or Family member, or holds a committee role. Every notice is for all readers of the society; there is no notice for one wing, for owners only or for the committee only. [Q3] |
| BR-5 | A person who is not a manager sees only live notices. Draft, Expired and Withdrawn notices and their files are "not found" for them. Managers see all. Every check runs at every request, for the notice and for each file. |
| BR-6 | Statuses: Draft → Published → (Expired ⇄ Published by the "Show until" day) → Withdrawn. Withdrawn is final. A published notice never becomes a draft and is never deleted. Only a draft can be deleted. There is no publishing at a later time. [Q8] |
| BR-7 | Category is one of a fixed list: **General**, **Maintenance and repairs**, **Water and electricity**, **Security and safety**, **Meetings**, **Events and festivals**, **Rules and reminders**, **News**, **Other**. It is a label and a filter; it changes no rule. [Q4] |
| BR-8 | Title: 3 to 120 characters, one line. Text: 3 to 5,000 characters, line breaks allowed. Both are plain text: no control or format characters, no HTML, no Markdown, no formatting. They are always shown as the characters typed; a web address is not a link. [Q5] |
| BR-9 | Files: 0 to 5 per notice; JPEG, PNG or PDF by content; at most 5 MB each; pictures within the limits of US-1 and stored without metadata; the user's file name is not kept. **Only managers upload.** A PDF is stored as it came, is not scanned for viruses and is only ever downloaded. [Q6, Q7] |
| BR-10 | "Show until" is optional: today up to 365 days ahead. The notice is live through the end of that day in Asia/Kolkata. The status follows the day at each request. A manager can change or clear the day at any time before a withdrawal. [Q9] |
| BR-11 | At most 3 live notices are pinned at a time. Pinned notices come first in the feed. An expired or withdrawn notice is not pinned. [Q10] |
| BR-12 | After publishing, a manager may change title, text, category, files and "Show until", and pin or unpin. The Urgent mark is fixed. A change sends no message and keeps the read receipts. A content change shows "Updated <date time>" to everybody and marks earlier readings as "before the last update". [Q11] |
| BR-13 | Withdrawing needs a reason of 5 to 200 characters, hides the notice and its files from everybody but managers at once, and is final. The reason is shown to managers only. [Q11] |
| BR-14 | A read receipt is made when a reader opens the details of a live notice: one per person and notice, with the time of the first opening and whether the person has opened it since the last content change. Nothing else makes a read receipt. Readers are told on the notice that the committee can see it. [Q12] |
| BR-15 | Read receipts with names are seen by managers only. Counts and lists cover the readers of the society at the moment of looking. A person who is not a manager sees only their own "New" mark, never another person's reading and never a number of readers. [Q13] |
| BR-16 | Messages: one per notice and person, sent when the notice is published, to every reader except the publisher: Inbox item and push, no e-mail. `NOTICE_PUBLISHED` is Normal, `NOTICE_URGENT` is Urgent. Quiet hours, the personal switches, the push limit and the meaning of Urgent are those of F-010; F-008 defines none of them. [Q15] |
| BR-17 | A manager may publish as Urgent; at most 3 Urgent notices per society in any 24 hours. [Q16] |
| BR-18 | Audit rows: notice created (category, number of files), draft deleted, published (Urgent yes or no, number of files, number of readers), changed (names of the changed fields, files added and removed as counts), pinned, unpinned, withdrawn (reason), file removed. Never the title, the text or a file name. |
| BR-19 | Notices and their read receipts are kept as long as the society uses HSP; F-008 deletes none by itself. A file can be taken away from a notice in any status and is then really deleted within 24 hours. A deleted draft loses its files the same way. [Q19] |
| BR-20 | Residents see no name of the person who wrote or published a notice. Managers see it in the history. [Q18] |
| BR-21 | Saving and publishing are all or nothing and safe against a repeated request. Two actions on the same notice never both win. |
| BR-22 | Notices do not touch bills, dues, payments, expenses or their locks. Nothing of F-004 to F-007 changes, except the three fixes of US-1. |

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Feed; open a live notice and its files; own "New" marks | Yes | Yes | Yes | Yes, with a current flat link | Yes, with a current flat link | Yes, with a current flat link |
| List of all notices; open Draft, Expired, Withdrawn notices and their files | Yes | No | Yes | No | No | No |
| Create, change, delete a draft; upload files | Yes | No | Yes | No | No | No |
| Publish, also as Urgent | Yes | No | Yes | No | No | No |
| Change a published notice; pin, unpin; set "Show until"; take a file away; withdraw | Yes | No | Yes | No | No | No |
| Read-receipt counts and the list with names | Yes | No | Yes | No | No | No |
| Receive `NOTICE_PUBLISHED`, `NOTICE_URGENT` | Yes | Yes | Yes | Yes | Yes | Yes |

A person with several roles has the union, as everywhere. A committee person without a flat is a reader through the role.

## 5. Data (business view)
### 5.1 Notice
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Title | Yes | 3 to 120 characters, one line, BR-8 | "Water supply shut on 26 December" |
| Category | Yes | BR-7 | |
| Text | Yes | 3 to 5,000 characters, line breaks, BR-8 | Written by the committee in any language; HSP does not translate it |
| Files | No | 0 to 5, BR-9 | Pictures and PDFs, in the order chosen |
| Show until | No | A day, today to today + 365, BR-10 | |
| Pinned | No | Yes / No, BR-11 | Only a live notice can be pinned |
| Urgent | At publishing | Yes / No, BR-17 | Fixed after publishing |
| Status | System | Draft, Published, Expired, Withdrawn | Expired is worked out from "Show until" |
| Created by / at; last changed by / at; last content change at | System | | |
| Published by / at | System | | |
| Pinned at | System | | Order among pinned notices |
| Withdrawn by / at; reason | On withdrawal | Reason 5 to 200 characters | |

### 5.2 File of a notice
Kind (JPEG, PNG, PDF), size, its position on the notice (1 to 5), who uploaded it and when. No name from the user, no location, no camera data.

### 5.3 Read receipt
The notice, the person, the time of the first opening, and the time of the latest opening that counts for "after the last update". Nothing about the device or the place.

## 6. Screens & flows
New screens continue after F-007 (S-45 to S-49). [Q17]: writing, changing, publishing, pinning, withdrawing and the list of names on **web only**; the feed, the notice, the list of all notices and the read-receipt line on **web and mobile**.

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-50 | Notices (feed) | Every reader | Web, mobile | US-8 |
| S-51 | Notice | Every reader; managers with history and actions | Web, mobile (actions web only) | US-9; AC-7.3 |
| S-52 | All notices | Managers | Web, mobile | US-7; "New notice" (web) |
| S-53 | New notice / Change notice | Managers | Web | Section 5.1, US-2 to US-6 |
| S-54 | Read receipts | Managers | Web | AC-11.2, AC-11.3 |
- Web (admin): S-50 to S-54. Menu item "Notices"; managers also see "All notices" and "New notice" there.
- Web (resident): S-50, S-51.
- Mobile: S-50, S-51 for every reader; S-52 and the read-receipt line on S-51 for managers. No writing on the phone.

```
S-50 Notices                                              [All notices] [New notice]   (managers, web)
Category [All v]   [ ] Unread only   Search [            ]
PINNED  URGENT  Water supply shut on 26 December                         NEW
        Water and electricity · 24-Dec-2026
        The tank will be cleaned on Saturday. No water from 10 AM to 4 PM ...   1 picture
PINNED  Parking rules from January                                        
        Rules and reminders · 20-Dec-2026 · 1 PDF
        New Year programme                                                NEW
        Events and festivals · 23-Dec-2026 · 3 pictures

S-51 Notice
URGENT · PINNED                Water and electricity
Water supply shut on 26 December
From the committee of Green Park CHS · 24-Dec-2026 6:40 PM · Updated 24-Dec-2026 8:05 PM
The tank will be cleaned on Saturday.
No water from 10 AM to 4 PM. Please store water.
[picture 1]
circular.pdf  [Download]   Attached by the committee. HSP does not check files for viruses.
The committee can see that you opened this notice.
--- managers only ---
Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)   [Read receipts]
Created by Asha Patil 24-Dec-2026 6:10 PM · Published by Asha Patil 24-Dec-2026 6:40 PM
[Change] [Pin / Unpin] [Withdraw]                                         (web)

S-52 All notices                                                         [New notice] (web)
Status [All v]  Category [All v]  Search [          ]
Title                             Category              Status      Published     Show until    Files  Read
Water supply shut on 26 Dec  U P  Water and electricity Published   24-Dec-2026   26-Dec-2026   2      132 of 410
AGM agenda (draft)                Meetings              Draft       Not published —             1      —
Lift repair on 12 Dec             Maintenance, repairs  Expired     10-Dec-2026   12-Dec-2026   0      301 of 405

S-53 New notice (web)
Title      [Water supply shut on 26 December                    ]
Category   [Water and electricity v]
Text       [The tank will be cleaned on Saturday.               ]
           [No water from 10 AM to 4 PM. Please store water.    ]      58 / 5,000
Files      [Choose files]  JPEG, PNG or PDF · up to 5 files · 5 MB each
           [photo 1 x] [circular.pdf x]
           HSP does not check PDF files for viruses. Attach only files you made yourself or trust.
Show until [26-Dec-2026]      [ ] Pin to the top      [ ] Publish as Urgent
Everybody in the society can read a published notice. Do not write phone numbers, dues of named flats or other personal data.
[Save as draft]  [Publish]  [Back]

S-54 Read receipts (web)          Water supply shut on 26 December
Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)
Show [All v]  Search [name or flat   ]
Name            Flat          Relation        Read
Ramesh Kulkarni A-302, B-101  Owner           24-Dec-2026 7:02 PM
Sunita Rao      A-304         Tenant          24-Dec-2026 6:55 PM, before the last update
Imran Shaikh    B-201         Family member   Not read
```

**Flows:** Write: Notices → New notice → fill → choose files → Save as draft or Publish → confirm → notice. Read: message or menu → Notices → notice → Download. Correct: notice → Change → save ("Updated" appears). Wrong notice: notice → Withdraw with a reason → New notice. Follow up: All notices → notice → Read receipts → filter "Not read".

## 7. Notifications
Sent through F-010 (ADR-016). The two types were planned in F-010 `01-requirements.md` section 1a; F-008 adds them with the recipe of F-010 design 2.3. A new Category "Notices": shown to everybody, push On at the start, can be switched Off, not mandatory.
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Notice published (`NOTICE_PUBLISHED`, Normal) | In-app inbox, push | Every reader except the publisher | "New notice: Water supply shut on 26 December" |
| Notice published as Urgent (`NOTICE_URGENT`, Urgent) | In-app inbox, push | Every reader except the publisher | "Urgent notice: Water supply shut on 26 December" |
| Notice changed, pinned, expired, live again, withdrawn; draft saved or deleted | — | — | None (AC-12.5) |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | A resident moves out; they had notices open in a browser tab | The next request for the feed, a notice or a file is refused (AC-10.3, AC-10.9) |
| E-2 | A person owns A-302 and rents B-101; the tenancy of B-101 ends | They keep seeing notices through A-302 (AC-10.3) |
| E-3 | A person has a resident role from before the flat links and is not linked yet | No notices until the committee links them (AC-10.4) |
| E-4 | A committee person lives outside the society | Reader through the role; counted in the people, no flat (AC-11.2) |
| E-5 | A wrong notice was published at 23:00 | Withdraw: hidden at once; pushes that still wait are not sent (AC-12.8). **The Inbox items that already exist keep the title**; "Open" says "no longer available" (AC-6.6). HSP cannot take a delivered push back |
| E-6 | A private or wrong file was attached to a published notice | Take the file away: nobody can open it from that moment, deleted within 24 hours (AC-3.7). A copy that a resident already downloaded cannot be taken back |
| E-7 | Typing error in a published notice | Change it; "Updated" is shown; no second message (AC-6.1, AC-6.2) |
| E-8 | A manager changes the text after 200 people read it | Their rows say "before the last update" until they open it again (AC-11.3) |
| E-9 | "Show until" is today and it is 23:59 IST | Still live; from 00:00 IST Expired (AC-5.5, AC-5.9) |
| E-10 | A notice expired by mistake | A manager sets a later day; live again, no message (AC-5.7) |
| E-11 | Four notices should be pinned | The fourth is refused (AC-5.2) |
| E-12 | A fourth Urgent notice within 24 hours | Refused as Urgent; can be published without the mark (AC-4.6) |
| E-13 | Many notices are published within one hour | Each person gets every Inbox item; Normal pushes above the limit of F-010 (10 an hour) are skipped by F-010 |
| E-14 | A file named `.pdf` that is something else | Refused by its content (AC-3.2) |
| E-15 | Storage down | Saving with new files refused; notices open without their files (AC-3.9, AC-9.9) |
| E-16 | Two managers publish, change or withdraw at once | One wins, the other is told (AC-4.4, AC-6.8) |
| E-17 | A notice or file of another society by id | Not found (AC-10.7) |
| E-18 | The title is written in Marathi and the reader's language is English | The message frame is English, the title stays Marathi (AC-12.9) |
| E-19 | A person joins after a notice was published | Sees it in the feed as New, gets no message, is "Not read" in the list (AC-8.6, AC-12.6, AC-11.5) |
| E-20 | The publisher is deactivated later | The notice stays; any other manager changes or withdraws it |
| E-21 | A person opens a notice, then the notice is withdrawn | Their read receipt stays in the record for managers (AC-11.7) |
| E-22 | A resident switched off push for "Notices" | Normal: Inbox item only. Urgent: push is sent, as F-010 defines (AC-12.2) |

## 8a. Non-functional needs
| ID | Need |
|---|---|
| N-1 | **Speed (CI machine):** feed and list of all notices with 2,000 notices within 3 s (AC-8.9, AC-7.6); publish for 6,000 readers within 3 s and Inbox items within 1 minute (AC-4.9, AC-12.10); read-receipt line and one page of the list for 6,000 readers within 3 s (AC-11.9). |
| N-2 | **Size:** up to 2,000 flats and 6,000 readers per society, 2,000 notices per society, 5 files of 5 MB per notice. |
| N-3 | **Security:** every address needs a login and the role or reader check; the rule of US-10 is decided on the server at every request; no file address works without a login; the content security policy of the web app is not widened; the text is never interpreted as HTML on web or phone. |
| N-4 | **Privacy:** read receipts are personal data: managers only, no mobile number or e-mail in the list, nothing in logs, messages or exports; residents are told that openings are recorded (AC-9.5). |
| N-5 | **Availability:** the weaknesses of US-1 are closed and re-checked before the first notice file is stored; a storage that does not answer never blocks reading the text of a notice. |
| N-6 | **Languages and screens:** all fixed texts in English, Hindi and Marathi; web checked at 390 px and 1280 px with screenshots; Devanagari titles and texts wrap. |
| N-7 | **Accessibility:** marks (Urgent, Pinned, New) are words, not only colours; pictures have a text such as "Picture 1 of the notice"; forms follow the existing form pieces (labels, error lines). |
| N-8 | **Audit:** BR-18, without titles, texts or file names. |
| N-9 | **Tests:** service-layer unit tests and one integration test per endpoint at least (CLAUDE.md 6); the matrix of AC-10.11; browser flow "publish → resident reads → read receipt". |

## 9. Out of scope
- **Other plan rows:** polls and voting (F-016); complaints, also "reply to a notice" (F-009); a document repository, bye-laws, AGM minutes, NOC (F-017); events with RSVP and a calendar (F-018); advertisements and vendor banners in the feed (F-011); reports and exports of notices or read receipts (F-012).
- **Comments, likes, reactions, an "I agree" or "I have understood" button**, questions to the committee under a notice.
- **Anything uploaded by residents.** Residents upload nothing in F-008.
- Notices for one wing, one flat, owners only, tenants only or the committee only [Q3]; publishing at a later time [Q8]; repeating notices; templates of notices; copying a notice.
- Formatted text: HTML, Markdown, bold, lists, tables, clickable links, pictures inside the text [Q5]; a version history of the text; translation of a notice into other languages.
- Other file kinds (Word, Excel, video, audio, HEIC); files above 5 MB; more than 5 files; **a virus scan** [Q7]; reading or showing a PDF inside HSP.
- E-mail, SMS and WhatsApp for notices [Q15] (B-045, F-025, B-001); sending a notice again; a reminder to people who have not read.
- Writing, changing, publishing, pinning or withdrawing in the phone app, and the list of names on the phone [Q17].
- An archive of expired notices for residents [Q9]; automatic deletion after a number of years [Q19]; deleting a published notice.
- A notices block on the home screen; pictures in the feed list.
- Configurable permissions (B-006); **B-060 and B-052** (product owner decides); B-057, B-059 and the other items of the Phase 1 phase-end fix round.

## 10. Open questions (for product owner)
All have the default applied. **None is blocking.** Look first at **Q7** (PDFs without a virus scan reach every resident), **Q13 and Q12** (who sees who has read; residents are told), **Q3** (every notice is for the whole society), **Q11** (what may change after publishing) and **Q2** (who may publish).

| # | Question | Default applied | Reason | If you choose otherwise | Answer |
|---|---|---|---|---|---|
| Q1 | Are "notice" and "news" two different things? | No: one kind of post, the notice; "News" is one of the categories | The plan row names them together; two kinds would double the screens for no gain | Two kinds with own lists = about one more story | Default applied (product owner to review) |
| Q2 | Who may write and publish notices? | Society Admin and Committee member. The Treasurer reads like a resident | Plan section 2 gives notices to the Committee member and money to the Treasurer; least access first | "Treasurer too" is one line of the permission table, before development | Default applied (product owner to review) |
| Q3 | Can a notice be meant for a part of the society (a wing, owners only, the committee only)? | No: every notice is for all current residents and the committee | The plan row names no audience; one audience keeps "who may see which file" simple and safe. **So owner-only matters must not be posted as a notice** | Audience by wing or by owner = about two more stories (a new recipient rule in F-010, visibility and read receipts per audience) | Default applied (product owner to review) |
| Q4 | Which categories? | Fixed list of 9 (BR-7) | The usual subjects of a society board; a fixed list keeps the filter comparable | Own categories per society = new story | Default applied (product owner to review) |
| Q5 | How may the text be formatted? | Plain text with line breaks. No HTML, no Markdown, no bold. A web address is shown as text and is not a link | The safest form: nothing typed can run or mislead; a link in a message from "the committee" is the usual way of fraud if one committee account is misused | Clickable `https` links with a "you are leaving HSP" step = about half a story; bold and lists = one story plus a safe renderer on web and phone | Default applied (product owner to review) |
| Q6 | Which files, how many, how large? | JPEG, PNG and PDF; up to 5 per notice; 5 MB each; only managers upload | Same as expense bills (F-007 Q11), so one set of limits; circulars arrive as PDF | More or larger files need an ADR-017 amendment | Default applied (product owner to review) |
| Q7 | **A PDF is stored as it came, without a virus scan, and every resident can now download it. Accept this?** | Yes, with guards: only Society Admin and Committee member can upload; the audit log names who attached and who published; a PDF is only downloaded, never shown inside HSP; the form warns the manager and the notice tells residents that HSP does not check files for viruses (AC-3.10, AC-9.6); a manager can take a file away at once (AC-3.7) | The plan row asks for PDFs; a scan needs a new service to run and an ADR-017 amendment. **Risk that stays:** a careless manager or a misused committee account can spread a harmful PDF to every resident with the society's name on it. Pictures do not have this risk (they are re-made by HSP) | "No PDFs until a virus scan exists" = smaller, but the plan row is then only partly met. "Virus scan now" = a new story and a service to operate. Recommended in any case: the Manager plans a virus scan before the first real society | Default applied (product owner to review) |
| Q8 | Can a notice be prepared and published later by itself? | Draft: yes. Publishing at a set time: no; a manager presses "Publish" | The plan row names pin and expiry, not scheduling | Scheduled publishing = about one more story (until its time it is seen like a draft) | Default applied (product owner to review) |
| Q9 | What does "expiry" mean? | An optional last day ("Show until"). After it, residents no longer see the notice or its files; managers keep it and can set a later day | A notice board: what is taken down is gone; least access to files | An archive of past notices for residents = about one more story | Default applied (product owner to review) |
| Q10 | How many notices can be pinned? | 3 at a time | More would push every new notice off the first screen of a phone | Another number is a setting | Default applied (product owner to review) |
| Q11 | What may be changed after publishing, and what happens to read receipts and messages? | Title, text, category, files, last day and pin may be changed. No second message is sent. Read receipts stay; after a change of title, text or files the notice shows "Updated" and earlier readings are marked "before the last update". A wrong notice is withdrawn with a reason (final) | A typing error must not send 400 pushes again; the mark keeps the read receipt honest about what was read | "Nothing may change, only withdraw and post again" = smaller and stricter, but every correction sends a second message. "Tell everybody again after a change" = about one more story | Default applied (product owner to review) |
| Q12 | What counts as "read", and do residents know that it is recorded? | Opening the notice (web or phone), once per person, with the time. The notice says "The committee can see that you opened this notice." | Opening is the only thing HSP can know; telling people is fair and expected by data-protection rules | A button "I have read this" instead = about one more story | Default applied (product owner to review) |
| Q13 | **Who sees who has read a notice?** | Society Admin and Committee member see the counts and the list with name, flat and time. The Treasurer and residents see nothing about other people, not even a number | Read receipts are personal data; the people who publish are the ones who follow up | "Counts only, no names" = smaller. "Society Admin only for names" = one line of the permission table | Default applied (product owner to review) |
| Q14 | Does a new resident see notices from before they joined? Does a person who moved out see anything? | A new resident sees every live notice. A person without a current flat link and without a committee role sees nothing, from their next request | The feed is the notice board of today; the board is for people who live there now | "Only notices from the move-in day" = a rule like the one for bills, about half a story | Default applied (product owner to review) |
| Q15 | Which messages does a new notice send? | Every publish sends one Inbox item and one push to every reader except the publisher. No e-mail | A notice nobody is told about is not read. E-mail: one server has a limit of 2,000 e-mails a day for all societies (F-010 BR-13, B-045); one notice of a large society would use it up and stop bill e-mails | E-mail for notices after B-045 = small addition; "publish without a message" as a choice = small addition | Default applied (product owner to review) |
| Q16 | Who may publish an Urgent notice, and how often? | Society Admin and Committee member; at most 3 per society in 24 hours; the confirmation says that it reaches people at night and past their switch. What Urgent does is defined by F-010 and not changed | An Urgent push overrides people's own choice, so it must stay rare | "Society Admin only" = one line; another limit is a setting | Default applied (product owner to review) |
| Q17 | Which screens on the phone? | Everybody reads the feed and notices on the phone. Managers also see the list of all notices and the read-receipt line. Writing, changing, publishing, pinning, withdrawing and the list of names are on the web only | As F-007 Q15: the phone app has no file or photo chooser yet, and none can be checked on a device now | Writing a text-only notice and withdrawing on the phone = about one more story | Default applied (product owner to review) |
| Q18 | Do residents see which person wrote a notice? | No: "From the committee of <society>". Managers see the names in the history | A notice speaks for the committee; a name invites private pressure on one member | Showing the name = one line | Default applied (product owner to review) |
| Q19 | How long are notices, files and read receipts kept? | As long as the society uses HSP; nothing is deleted by itself. A manager can take a file away from any notice at any time (really deleted within 24 hours); a draft can be deleted | Society records are kept for years; a wrong file must be removable (lesson of F-007 Q14) | A retention period = new story | Default applied (product owner to review) |
| Q20 | Hindi and Marathi texts and Templates? | The developer drafts them; used as written; native wording review with B-024 | Same as every feature so far | — | Default applied (product owner to review) |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and the code. **No notice code exists** (no class, table, permission, Category or audit action; the only mention is a comment in `LinkChecks`).

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Store, read, attach and delete files | `FileStorageService`, `FilePolicy`, `OwnerRef`, `FilePurgeJob` (ADR-017); example `ExpenseFiles` | Reuse as-is with an own policy and owner type | BR-9; the notice feature brings its endpoints and the "may read" rule of US-10 |
| Send a file as a download | `FileResponses.attachment` | Reuse as-is | AC-9.8 |
| Files in a web form | `useFileUploads`, `FileUploadList`, `shrinkImage`, `FileUpload multiple` | **Extend once** (B-058: failed items block "Save") | AC-1.13 to AC-1.16, AC-3.8 |
| Show a stored picture | web `AuthImage`, `useFilePicture`; mobile `AuthImage`, `DownloadButton`, `saveOrShareFile` | Reuse as-is | AC-9.1, AC-9.7; no change of the content security policy |
| File checks in the browser | `FileLimits`, `fileKindOf`, `fileChoiceProblem`, `fileProblemText`, `multipart` | Reuse as-is | AC-3.2 |
| Picture cleaning | `ImageCleaner` (inside the file store) | **Extend** (B-056) | AC-1.1 to AC-1.7 |
| Size limit of a request | `RequestBodyLimit` | Reuse with an own limit for notices; part of the B-051 fix where it fits | AC-13.5, AC-1.8 |
| Messages | `NotificationService.request`, `NotificationTypeDefinition`, `NotificationCategory`, `NotificationSourceAccess`, `notificationTarget`, Priority `URGENT`, `QuietHours`; example `ExpenseNotificationTypes` | Extend: two types, one Category, one Source kind. **A recipient rule "all readers of the society" does not exist** (section 13, trap 1) | US-12 |
| Read state | `NotificationReadState.counts` | **Not enough as it is** (section 13, trap 2); the read receipt is F-008's own record | US-11 |
| Lists | `ListPage`, `DataTable`, `FilterBar`, `SelectFilter`, `SearchFilter`, `useListState`; mobile `ListScreen`, `ChoiceFilter` | Reuse as-is | S-50, S-52, S-54 |
| Search | `SearchText.contains` | Reuse as-is | AC-7.2, AC-8.2 |
| Text rules | `@SafeText` (`allowLineBreaks`), `TextRules`, `isSafeText` | Reuse as-is | BR-8 |
| Details and forms | `DetailsList`, `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `DateField` (`min`), `FormAlert`, `ConfirmDialog` | Reuse as-is | S-51, S-53 |
| Withdraw with a reason | `CancelBillsDialog` (`reasonSchema`, `reasonLabel`, `onOpen`) | Reuse | AC-6.4 |
| Same form saved once | `RequestKeys`, `newRequestKey()` | Reuse as-is | AC-2.7, AC-4.4 |
| Limits under two actions at once | `AdvisoryLock`; pattern of `ExpenseLock` | Reuse the pattern | AC-4.4, AC-4.6, AC-5.2 |
| Who is a current resident | `FlatRecipients`, `ResidenceLookup`, `Role.COMMITTEE` | Reuse; batch reads by the one-table pattern of F-010 BUG-7 | BR-4, AC-11.9 |
| Audit | `AuditLog`, `AuditAction` | Extend (new actions) | BR-18 |
| Permissions, matrix test, menu | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, `RequirePermission`, `MENU`, `visibleMenu` | Extend | Section 4a |
| Caller still allowed | `CallerCheck.requireStillAllowed` | Reuse as-is | AC-4.8 |
| Dates and times | `BusinessTime.today`, `formatDate`, `formatDateTime`, `todayIst`, `MutableClock` | Reuse as-is | BR-10, AC-5.9 |
| Isolation | `RlsInventoryIT`, `RlsFixture`, ADR-012 recipe | Extend | AC-13.1, AC-10.7 |
| Test files | `TestPhotos`, `TestStorage`, `FaultyObjectStore`, `FileStorageSupport` | Reuse; add the two crafted pictures | AC-1.1, AC-1.2, AC-1.6 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| **Admin posts notices / news** | US-2, US-4, US-7; BR-2, BR-3; Q1, Q2 |
| **Text** | AC-2.3, AC-2.4, AC-9.1, AC-9.2; BR-8; Q5 |
| **Images** | US-3, AC-9.1, AC-9.7; BR-9; Q6 |
| **PDF** | US-3 (AC-3.10), AC-9.1, AC-9.6; BR-9; Q7 |
| **Categories** | BR-7, AC-2.3, AC-7.2, AC-8.2; Q4 |
| **Pin** | AC-5.1 to AC-5.4, AC-5.8; BR-11; Q10 |
| **Expiry** | AC-5.5 to AC-5.9; BR-10; Q9 |
| **Read receipts** | US-11, AC-9.4, AC-9.5; BR-14, BR-15; Q12, Q13 |
| **Resident news feed (web and phone)** | US-8, US-9; S-50, S-51; Q17 |
| **B-056** picture memory and time, corrected documents | AC-1.1 to AC-1.7, AC-1.18 |
| **B-051** large lists of empty elements, every named request | AC-1.8 to AC-1.12, AC-1.18, AC-13.6 |
| **B-058** "Save" after a failed upload; closes F-007 AC-1.8 and AC-2.12 | AC-1.13 to AC-1.17, AC-3.8 |
| Security re-check before the first stored file | AC-1.18, N-5 |
| Files through `FileStorageService` (ADR-017) | US-3, section 11 |
| Who may see which notice and its files: owners, tenants, family members | AC-10.1, BR-4 |
| … people who moved out | AC-10.3, AC-10.9, E-1, E-2 |
| … several flats | AC-8.5, AC-11.4, AC-12.6, E-2 |
| … draft, expired, withdrawn notices | AC-10.5, AC-10.6, BR-5 |
| … scheduled notices | Not built: BR-6, Q8 |
| … committee members | AC-10.1, AC-10.6, AC-10.10, section 4a |
| … other societies | AC-10.7 |
| PDF without a virus scan reaches residents: risk and default | Q7, AC-3.10, AC-9.6, BR-9 |
| Residents upload nothing | AC-3.5, BR-9, section 9 |
| What may change after publishing; read receipts and messages then | US-6, BR-12, BR-13, AC-11.3, AC-12.5; Q11 |
| Who sees who has read; residents never each other's | AC-11.2, AC-11.6, BR-15, N-4; Q13 |
| Safe text, no raw HTML | BR-8, AC-2.4, AC-9.2, N-3; Q5 |
| Urgent notices by the F-010 rules, not redefined | AC-12.1, AC-12.2, BR-16, BR-17; Q16 |
| Polls, complaints, documents, events kept out | Section 9 |
| B-060, B-052 not decided here | Sections 0 and 9 |
| Notifications planned in F-010 section 1a | US-12, section 7 |
| Security, isolation (CLAUDE.md rules 2, 8) | US-10, US-13 |

## 13. Notes for the architect
**Size:** 13 stories, 129 ACs. Suggested slices: **0** carry-over (US-1), then the security re-check of AC-1.18; **A** notices without messages (US-2 to US-10); **B** read receipts and messages (US-11, US-12); US-13 runs through all. Work that stores no file (statuses, lists, visibility) may be built while the re-check runs. Please estimate per slice.

**Constraints**
| ID | Constraint |
|---|---|
| C-1 | The rule "who may see this notice" (BR-4, BR-5) lives in **one** place on the server and is used by the feed, the search, the details, every file, the "New" marks, the read-receipt counts and "Open" from the Inbox (as `BillingVisibility` for money). |
| C-2 | No storage code in the notice feature: a policy, an owner type, the endpoints and the "may read" rule only (ADR-017 consequence 1). |
| C-3 | F-010 decides quiet hours, switches, the push limit and Urgent. F-008 only names the type and the Priority. |
| C-4 | The text is never given to anything that interprets HTML, on web or phone. |
| C-5 | No `@NotNull` on list elements in a new request; size first (B-051). |
| C-6 | The feed is built so that F-011 can later place an advertisement between notices and F-016 / F-018 can link to a notice, without a second feed. No code for them now. |
| C-7 | Check every refinement against the security section before handing off (plan section 6, 2026-12-21); test every resident AC for each kind of person with a different rule (AC-10.11). |

**Design questions**
| ID | Question |
|---|---|
| D-1 | The recipients "all readers of the society": a new rule kind inside `com.hsp.notification.api` plus a resolver, or the existing rules with a `NotificationAudience`. Name any change inside the notification module for the Manager. |
| D-2 | The read receipt as F-008's own record (BR-14); how opening a notice also marks the person's Inbox item Read (AC-9.4); whether `NotificationReadState` stays unused. |
| D-3 | AC-12.8: pushes that still wait must not go out after a withdrawal or the last day. This probably needs a "still available" check before sending, like `LinkChecks`; say what it costs. |
| D-4 | **ADR-017 amendment:** its reason not to look into PDFs was "only downloaded by committee roles". Residents download them now (Q7). Decide whether any cheap guard is added and what a later virus scan needs; the amendment of B-056 (AC-1.7) goes into the same ADR. |
| D-5 | "Expired" worked out at each request from the day in Asia/Kolkata (AC-5.9), also for the pin count (AC-5.8) and the feed order. |
| D-6 | The limits of 3 pinned and 3 Urgent notices under two actions at the same moment (AC-4.6, AC-5.2). |
| D-7 | B-051: the shape of the fix for the six requests (element check after the size check; `RequestBodyLimit` only with honest sizes, see trap 5) and whether a build rule keeps the pattern from coming back. |
| D-8 | B-056: where the budget, the limit of passes and the time limit sit; the default of `max-concurrent`; how AC-1.4 is measured in CI or by hand. |
| D-9 | Permissions (at least: read notices, manage notices, see read receipts) and how B-006 can later change them. |
| D-10 | Read-receipt counts and the list for 6,000 readers (AC-11.9) without one query per person. |

**Traps found in the code and settings**
1. `RecipientRule` is a sealed interface with `Persons`, `FlatResidents` and `SocietyRoles` only. "All residents" does not exist, although F-010 section 1a said the contract would support it without a change of F-010.
2. `NotificationReadState.counts(Source)` gives two numbers about Inbox items, no names. An Inbox item is not a reading of the notice: people who joined later have none, items are removed after 12 months, and reading the Inbox item is not opening the notice.
3. The Category "Notices" does not exist (`Categories` has `ACCOUNT`, `COMMITTEE_ALERTS`, `BILLS_PAYMENTS`). It must not be relation-bound: a notice is not about one flat.
4. Web and mobile have no Markdown or clean-up library, and none is wanted (C-4).
5. `RequestBodyLimit` for expenses is 16 KB. A notice with 5,000 Devanagari characters is larger, and `HeadFlatsUpdate` allows 5,000 flats (a valid body of about 200 KB): a body limit alone does not close B-051 there (AC-1.10).
6. `useFileUploads.fileIds` leaves out the items that failed, so "Save" goes on without them: that is B-058.
7. The mobile app has no file or photo chooser (so Q17).
8. One server sends at most 2,000 e-mails a day for all societies (B-045): no e-mail for notices (Q15).
9. F-010 cannot change or take back an Inbox item: after a withdrawal the title stays in the inboxes (E-5).
10. B-041 is not closed: PDFs shared on a phone were never tried on a device, and from F-008 on every resident uses that path (DC-13).
11. People from before the flat links can hold a resident role without a link (F-003 US-10): BR-4 asks for the link, not the role (AC-10.4).
12. Title and text lengths in characters, not UTF-16 units (B-050); reasons without any kind of space at the ends (B-057).
13. The six B-051 requests were confirmed in the code on 2026-12-24: `OneTimeChargeForm`, `MyNotificationSettingsUpdate`, `HeadFlatsUpdate`, `ConfirmLinksRequest`, `TransferRequest`, `TenancyRequest` all carry the mark on their list elements.

**Riskiest parts:** the visibility rule and its use for every file (US-10: a mistake shows a draft, a withdrawn notice or a file to residents, or a notice to a person who moved out); PDFs without a scan reaching every resident (Q7, D-4); read receipts as personal data (AC-11.6); the Urgent message (AC-12.2: it passes people's own switches, so the limit and the "once per notice" rule must hold); US-1, because it changes shared code that F-007 and four older requests use.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-008 Notices & news, folder `docs/features/F-008-notices-news/` |
| **Branch** | `feature/F-008-notices-news` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (13 stories, 129 ACs), status Requirements done, no blocking question. The files are written but not committed: the coordinator commits and pushes them first |
| **Command** | `/next-step F-008` |
| **Waiting on you** | Nothing blocks. Q1 to Q20 have their defaults applied for your review (section 10); look first at Q7 (PDFs without a virus scan), Q13 and Q12 (read receipts), Q3 (whole society only), Q11 (changes after publishing), Q2 (who publishes). B-060 and B-052 still wait for you; they are not part of F-008 |

**Copy-paste prompt:**
> Use the **architect** agent for **F-008 Notices & news** (`docs/features/F-008-notices-news/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-008-notices-news/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (rows F-008, F-009, F-011; backlog B-041, B-045, B-051, B-056, B-058; Phase 1 phase-end checks) → `docs/decisions/ADR-017-file-storage.md`, `ADR-016`, `ADR-012`, `ADR-007` → F-010 `02-design.md` (section 2.3) and `01-requirements.md` (US-10, BR-10, BR-11, BR-13) → F-007 `02-design.md` (file storage), `05-security-report.md` (SEC-1) and F-006 `05-security-report.md` (SEC-1) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-24).
> 2. Work on branch `feature/F-008-notices-news` (`git switch feature/F-008-notices-news`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, is committed, and the plan status of F-008 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-008 on the applied defaults Q1 to Q20 → deliver `02-design.md` and the ADR-017 amendment (B-056 figures; PDFs now downloaded by residents), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-13 (129 ACs) with an AC → task → test table; US-1 (B-056, B-051, B-058) as the first developer task, followed by the security re-check of AC-1.18 before any task that stores a notice file; design questions D-1 to D-10, constraints C-1 to C-7 and the thirteen traps of section 13. Reuse: `FileStorageService`, `useFileUploads`, `AuthImage`, `NotificationService` (`NOTICE_PUBLISHED`, `NOTICE_URGENT`), `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: one visibility rule for the feed, the details and every file (US-10); residents upload nothing; no recipient rule "all residents" exists and `NotificationReadState` gives counts only; the text is never treated as HTML; quiet hours, switches and Urgent stay as F-010 defines them; a body limit alone does not close B-051 for `HeadFlatsUpdate`; do not decide B-060 or B-052.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
