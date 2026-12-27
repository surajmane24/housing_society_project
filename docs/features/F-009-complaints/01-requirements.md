# F-009 Complaints / helpdesk: Requirements
**Author:** business-analyst · **Date:** 2026-12-25 · **Version:** 2 (2026-12-26)

**Changes of version 2 (business analyst, 2026-12-26, on the Manager's decision of 2026-12-26 03:26 in `HANDOFF.md`; documents only, no code):**
- **US-17:** AC-17.1, AC-17.2, AC-17.3 and AC-17.5 take over decisions 1 to 3 of the Manager. The old text of each stays readable below it as "Replaced". **The run of 25/26 December 2026 stays recorded as not passed.**
- **AC-1.1:** wording corrected (a file above 5 MB is refused before the file store and is not a counted try). The code already behaves so.
- **AC-4.1, AC-10.10, Q31, Q32** (written by the architect on 2026-12-25) are reviewed: all four **confirmed**, each with its reason in its place. AC-10.10 names the handler who raised the complaint himself; AC-7.3 and AC-8.4 now say "web" themselves. **None of this needs a change of code.**
- The number of stories and criteria is unchanged: 17 stories, 175 ACs. Q1 to Q32 stay "default applied"; **none is approved by the product owner.**

**Inputs:** `docs/PROJECT_PLAN.md` (row F-009 with its six entry conditions; rows F-012, F-021; backlog B-004, B-006, B-007, B-024, B-041, B-045, B-054, B-062 to B-070; Phase 1 phase-end checks; risks of 2026-12-24 and 2026-12-25), `docs/FEATURE_REGISTRY.md`, ADR-017 (file storage, amendments A and B), ADR-016 (notification service, amendment of 2026-12-24), F-010 `01-requirements.md` (glossary, section 1a row F-009, BR-10, BR-11, BR-13, BR-17), F-008 `01-requirements.md` (model), `06-manager-review.md` (sections 4.1 to 4.4) and its `HANDOFF.md` (notes of 2026-12-24 14:13 and 2026-12-25 08:30), `RolePermissions.java`, and the code named in sections 11 and 13.

**Standing decisions of the product owner that apply here**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For F-009 (2026-12-25):** "run without stopping. For business questions, use the recommended defaults, record them in the requirements, and list them for me at the end. Ask me only if there is no safe default. Start development with B-063, B-054, B-066, B-068 and B-070. Continue until the manager signs off and the pull request is ready." So every question of section 10 has its default **applied**, with the status "Default applied (product owner to review)". **None is approved.** Rules marked **[Qn]** rest on question Qn; the product owner can still change them, at the latest before the developer starts the story concerned. **No question is blocking: every question has a safe default.**

## 0. Scope in one view
The plan row: "Resident raises complaint (category, photo, flat/common area), status flow Open → In progress → Resolved → Closed, comments, assign to staff, resident rating, SLA reminders", with six entry conditions (carry-over first, `UploadBytes.read`, JPEG and PNG only, the 120-minute load test, the phone photo, the held push).

| Part | Stories |
|---|---|
| Carry-over, first developer tasks, in this order: B-063, B-054, B-066, B-068, B-070 | US-1 |
| A resident raises a complaint with photos, web and phone | US-2, US-3 |
| The resident follows the own complaints | US-4 |
| Who may see which complaint, photo, comment and history | US-5 |
| The committee's list, filters, search and numbers | US-6 |
| Assignment | US-7 |
| Status flow: the committee works, the resident answers, automatic closing | US-8, US-9 |
| Comments and internal notes | US-10 |
| Taking a text or a photo away (personal data) | US-11 |
| Rating | US-12 |
| Target times (SLA) and reminders | US-13 |
| Messages through F-010 | US-14 |
| Limits against misuse, retention | US-15 |
| Protection, audit, isolation, texts | US-16 |
| The 120-minute load test before the handoff to the tester | US-17 |

Nothing else is added. Tempting extras are listed in section 9.

**New ground in F-009**
1. **Residents upload files for the first time.** Until now only committee roles could send a file to HSP. Every resident with a flat can now send pictures. That is why US-1 comes first and US-17 is an acceptance criterion.
2. **A record that is private to one person.** A notice is for everybody, a bill is for a flat. A complaint is seen by the person who raised it and by the people who handle it, and by nobody else (US-5).
3. **The phone app takes a photo.** It has no camera or photo chooser yet (US-3, design question D-2).

## 1. Goal & business value
A resident reports a problem (a leaking pipe, a lift that is stuck, garbage not collected) from the web or the phone, with photos, for the own flat or for a common area. The committee sees every complaint in one list, gives it to one of its members, answers, and marks it solved. The resident confirms or says it is not solved, and rates the handling. HSP reminds the committee when a complaint waits too long.
Business value: today complaints are made by phone call, in chat groups or in a paper register. Nobody knows which are open, who looks after them or how long they take, and private complaints are read by the whole group. With F-009 every complaint has a number, a status, a responsible person and a history, and only the people who need it can read it.

## 2. Roles affected
| Role | In F-009 |
|---|---|
| Society Admin | **Handler:** sees every complaint of the society with everything in it; assigns, works, answers, resolves, writes internal notes, takes texts and photos away; gets the reminders, also for complaints assigned to others [Q2] |
| Committee member | **Handler**, the same as the Society Admin, except that the reminder "past the target date" goes to the assigned person and the Society Admins [Q2, Q11] |
| Treasurer | Nothing as Treasurer: no list, no complaint of other people. With a flat of his own he raises and follows complaints like every resident [Q2] |
| Resident – Owner, Tenant, Family member | With a current flat link: raises complaints for that flat or a common area, attaches photos, follows **only the complaints he raised himself**, comments, confirms or reopens, withdraws, rates [Q1, Q4] |
| System | Works out the target times; closes resolved complaints after 7 days; sends the reminders; deletes photos 12 months after closing |
| Staff (plumber, electrician, housekeeping, security) | **No login and no record in HSP.** Staff management is F-021 (Phase 3) and is not built. A handler can write the name of the person who does the work as a text [Q5] |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Complaint:** one report of a problem, with a number, a category, what it is about, a title, a description and 0 to 3 photos.
- **Raiser:** the person who raised the complaint.
- **Handler:** a person who at the moment of the request is Active and holds the role Society Admin or Committee member [Q2].
- **Assignee:** the one handler who is responsible for a complaint. A complaint without one is **Unassigned**.
- **Flat complaint / common-area complaint:** a complaint about one flat, or about a place all residents share (lift, staircase, parking, garden, gate).
- **Status:** **Open** (raised, nobody works on it yet), **In progress**, **Resolved** (the committee says it is solved; the raiser can still answer), **Closed** (final). A Closed complaint says how it was closed: **Confirmed by the resident**, **Closed automatically**, or **Withdrawn by the resident**.
- **Not closed:** Open, In progress or Resolved.
- **Comment:** a text, with 0 to 2 photos, that the raiser and the handlers see.
- **Internal note:** a text, with 0 to 2 photos, that only handlers see.
- **Resident view / handler view:** what the raiser gets of a complaint, and what a handler gets (AC-4.3, AC-4.4, AC-6.5).
- **Helpdesk hours:** 08:00 to 20:00 Asia/Kolkata, every day of the week [Q9].
- **First answer:** the first thing a handler does that the raiser can see: a comment, "Start work" or "Resolve".
- **Target times (SLA):** "Answer by" (first answer) and "Solve by" (Resolved). **Past target:** the moment is over and the thing has not happened.
- "Not found" means the same answer as for an id that does not exist.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)" or section 6 puts the screen on one platform [Q18]. On mobile, "Then" is proven by automated tests. Dates are dd-MMM-yyyy and times are shown in Asia/Kolkata (IST). Text lengths are counted in characters (an emoji is one character) after every kind of space at both ends is removed (`TextRules.strip`, `stripSpaces`; lessons B-050, B-055, B-057). "CI machine" means the GitHub Actions runner. "Changed by someone else" means the text "This complaint was changed by someone else. Please open it again."

### US-1 Carry-over: honest upload limit, safe page numbers, safe start, honest file list, release notes (B-063, B-054, B-066, B-068, B-070)
As the product owner I want the five open items of F-008 closed before residents can send a file, so that the first upload address for residents stands on safe ground. **These are the first developer tasks, in this order. No task that adds an upload address for complaints starts before AC-1.1 to AC-1.19 are met.**

*Part A: refused pictures count towards the hourly limit (B-063, F-008/SEC-1)*
- **AC-1.1** Given one person sent 60 files that **reached the file store** within the last hour, accepted or refused by the file store for any reason (too large by the file store's own checks, wrong kind, cannot be read, too many scans, time limit), When the same person sends the 61st, Then the answer is 429 with the existing text for too many uploads and the waiting time, **before any picture is decoded**. Proven with 60 refused pictures of 50 scans followed by a 61st: the 61st is answered within 1 second and no decoder is called for it. This is the test the backlog asks for. **A file above 5 MB does not reach the file store:** the web server refuses it as too large before any HSP code runs (the message of AC-3.2 stays), it is not counted as a try, and it reaches no decoder and no picture place, which is what B-063 protects. What is left, the reading of at most 6 MB per such request, belongs to the general request limits of B-004.
  - *Wording corrected by the business analyst 2026-12-26 (Manager 2026-12-26, decision 5; design 0.8, row "8, first point"). Before, this line said "sent 60 files to the file store …, accepted or refused for any reason (too large, wrong kind, …)", which read as if a file above 5 MB were a counted try. The behaviour is as built; no code changes.*
- **AC-1.2** Given the limit, Then it counts tries, not stored files, and it is one count per person for all upload addresses together (expenses, notices, and later complaints). A try that is itself answered with 429 is not counted. The limit of 20 files that belong to no record stays as it is.
- **AC-1.3** Given one person sends 20 uploads at the same moment again and again, Then never more than 60 of them in any hour reach the picture decoder; the rest get 429. The count holds when two servers run at the same time (the place where tries are counted is shared; design question D-1).
- **AC-1.4** Given the scene of F-008/SEC-1 on a running server (one account sends the refused 50-scan picture 20 at a time for 90 seconds, a second person uploads 13 ordinary photos meanwhile), Then all 13 photos of the second person are accepted; none is answered with 503. The security tester repeats this at every upload address in the security stage.
- **AC-1.5** Given ordinary use (a person uploads up to 5 good files for a form), Then nothing changes: every file test of F-007 and F-008 passes without being weakened.

*Part B: very large page numbers (B-054, F-008/SEC-2 = BUG-3)*
- **AC-1.6** Given any list of HSP, When it is asked for with a page number and page size whose product is above 2,147,483,647 (for example `page=2147483647`), Then the answer is 400 with a field error at `page`, within 1 second, and the server writes no stack trace and no error line for it. No list answers 500.
- **AC-1.7** Given the lists that exist (people, flats, bills, bill runs, payments, dues, one-time charges, expenses, notices, all notices, read receipts, inbox, notification log, and every other address that takes the page parameters), Then one test walks all of them, found from the API description and not from a hand-written list, and asserts AC-1.6 for each; a list added later is covered without a change of the test.
- **AC-1.8** Given a page number and size whose product is exactly at the limit, Then the answer is 200 with an empty page, as before. `NoticeTesterIT.knownGap_aPageNumberBehindEveryListIsAServerError` is turned round: it now asserts the 400.

*Part C: the server refuses to start without `MALLOC_ARENA_MAX=2` (B-066)*
- **AC-1.9** Given a strict profile (staging, production) on Linux, When the server starts and `MALLOC_ARENA_MAX` is missing, is not a number, or is above 2, Then the server **refuses to start**. The message names the variable, the value that is needed and the README section. With the value 1 or 2 it starts.
- **AC-1.10** Given the profiles `local`, `test` or `dev`, or Windows or macOS, or an operator command (`hsp.command`, for example `setup` or `change-mobile`), Then the start is not refused, whatever the variable holds.
- **AC-1.11** Given the repository, Then a unit test exists for each case of AC-1.9 and AC-1.10; the README section "File storage" and a dated remark in ADR-017 say "refuses to start" where they said "warns".

*Part D: a failed file never leaves the list without a word (B-068, F-008/BUG-1)*
- **AC-1.12** (web) Given a form with uploads in which one chosen file failed or was refused, When I choose another file, Then the failed file **stays in the list** with its message. It leaves the list only when I remove it, or when I choose a file with the same name again (the new try takes its place).
- **AC-1.13** (web) Given that state, When I press "Save" (or "Publish"), Then nothing is saved and I am asked to remove the file or choose it again (the rule of F-008 AC-1.13 now holds in every order of choosing).
- **AC-1.14** Given the rule, Then it lives in the shared upload piece (`useFileUploads.add`), proven by a test of the hook and by **one browser step in each of the two existing forms** (expense, notice). F-008 AC-1.13 and AC-3.8 and F-007 AC-1.8 and AC-2.12 then pass in full; the dev notes say so with the evidence.

*Part E: release notes and the load test tool (B-070)*
- **AC-1.15** Given the README section "Release notes", Then it has an entry for F-007 and one for F-008: the migrations V21 to V23, the storage settings (`hsp.storage.*` and their environment variables), the memory a server needs (the figure that passed the load test) and `MALLOC_ARENA_MAX=2`.
- **AC-1.16** Given the repository, Then the tool of the load test T-23b is in it, with a short description: what it does, how it is started, which accounts it needs, which marks it reports. Its reading address `/me/notifications`, which does not exist, is corrected to an address that exists. If the temporary folder is gone, the tool is built again from F-008 `03-dev-notes.md` 13.1 and 14.2. The tool holds no secret and no real person's data.

*Order and ground rules*
- **AC-1.17** Given the five parts, Then they are built in the order A, B, C, D, E, each with its own commit or commits, and the CI run of the last one is green, **before the first commit that adds an upload address for complaints**. The dev notes list the commits in order.
- **AC-1.18** Given every address that takes an uploaded file, the complaint address included, Then the bytes are read through `UploadBytes.read` only; the build rule that forbids every other way is green and gets no new exception (entry condition 3).
- **AC-1.19** Given the existing automated tests, Then they pass without change, except the tests that US-1 turns round on purpose (AC-1.8) and the tests that pinned the old behaviour of the limit or the list; each changed test is listed in the dev notes with the reason, and none is removed or weakened.
- **AC-1.20** Given US-1 is merged into the feature branch, Then the security tester checks AC-1.1 to AC-1.4, AC-1.6 and AC-1.9 on a running server in the security stage of F-009 and writes the result into `05-security-report.md`.

### US-2 Raise a complaint
As a resident I want to report a problem in my flat or in a common area so that the committee knows about it and I can follow what happens.
- **AC-2.1** Given I am Active and have a current link to at least one flat as Owner, Tenant or Family member, When I choose "Raise a complaint" (web and phone), Then I see the form of section 5.1 and these two lines: "The Society Admin and the Committee members of <society name> can read this complaint and see your name and flat. Other residents cannot." and "For an emergency (fire, a person stuck in the lift, a smell of gas) call the security desk or the emergency numbers. HSP is not watched at night."
- **AC-2.2** Given valid data, When I send the form, Then the complaint exists with status **Open**, a number that is unique in the society and rises with each complaint (shown as `C-1042`) [Q23], "raised by" me and the time, and its target times (US-13). I see it in "My complaints", an audit row is written, and the handlers get a message (AC-14.2).
- **AC-2.3** Given the field "About", Then I choose **My flat** or **Common area**. For "My flat" I can choose only among the flats I have a current link to; with one flat it is already chosen. For "Common area" I can add a place of up to 80 characters ("B wing lift, 3rd floor").
- **AC-2.4** Given no category or a category outside the list, no "About", a flat for "My flat" missing, a title shorter than 3 or longer than 120 characters, a description shorter than 10 or longer than 2,000 characters, a place longer than 80 characters, or control or format characters in any text (line breaks are allowed in the description only), When I send, Then I see an error at each such field, all errors at once, and nothing is saved.
- **AC-2.5** Given a title or description such as `<script>alert(1)</script>`, `<img src=x onerror=alert(1)>`, `**bold**`, `[pay here](http://example.test)` or `=1+1`, When I send, Then it is stored exactly as typed and every screen shows it as the characters that were typed: nothing is run, nothing is formatted, a web address is not a link.
- **AC-2.6** Given I press "Send" twice, or the app sends the same request again after a lost connection, Then exactly one complaint exists and the handlers get one message.
- **AC-2.7** Given a flat id that I have no current link to (a neighbour's flat, a flat of another society, a flat I moved out of), When it is sent as the flat of a complaint, Then the request is refused and nothing is saved. Given my link to the flat ended after I opened the form, Then the same.
- **AC-2.8** Given a person with a resident role whom the committee has not yet linked to a flat, Then "My complaints" shows "Complaints appear here once the committee has linked you to your flat." and no "Raise a complaint". Given a Society Admin, Treasurer or Committee member without a current flat link, Then there is no "Raise a complaint", and a complaint sent straight to the server is refused (403). [Q4]
- **AC-2.9** Given a complaint was raised, Then the raiser cannot change its category, "About", title or description any more; he adds comments (US-10). [Q24]
- **AC-2.10** Given a society with 50,000 complaints and 50 handlers, When I send a complaint without photos, Then the answer arrives within 3 seconds on the CI machine; raising does not wait for the messages.

### US-3 Attach photos, on the web and with the phone
As a resident I want to show the problem with photos. As the product owner I want that residents can send pictures only, that the phone makes them small before sending, and that no photo carries where it was taken.
- **AC-3.1** Given the form of a complaint, When I add photos, Then I can attach up to **3** photos of the kinds **JPEG or PNG**, each at most **5 MB** as it is sent; I see each photo small and can take it away before sending. A complaint without a photo is allowed. [Q13]
- **AC-3.2** Given a file that is empty, larger than 5 MB, a fourth photo, a file whose **content** is not JPEG or PNG (a PDF, HEIC, GIF, SVG, HTML or program file, also when it is named `photo.jpg`), a picture that cannot be read, or a picture above the server limits of ADR-017 amendment A, Then that file is refused with a message that names the reason; the server decides by the content. The other photos and my form values stay.
- **AC-3.3** Given a **PDF**, When anybody (a resident or a handler) sends it to the upload address of complaints, Then it is refused with "Only photos (JPEG or PNG) can be attached to a complaint." and nothing is stored. No setting allows PDFs for complaints while B-065 is open (entry condition 4).
- **AC-3.4** (web) Given a photo whose longer side is more than 2,000 pixels, When I attach it, Then the browser makes it smaller before sending (existing `shrinkImage`) and it is accepted. In the browser of a phone the file chooser offers the camera (existing `FileUpload`).
- **AC-3.5** (mobile) Given the form on the phone, When I choose "Add photo", Then I can choose **"Take a photo"** or **"Choose from gallery"**. The app asks for the camera or the photo permission of the phone only at that moment. Given I refuse the permission, Then I read why it is needed and how to allow it, and I can send the complaint without a photo.
- **AC-3.6** (mobile) Given a photo from the camera or the gallery, Then the app makes it smaller on the phone, to at most 2,000 pixels on the longer side, and sends it as JPEG, **before** anything is sent. Proven with a 12-megapixel and a 50-megapixel photo and with a photo in the HEIC format of an iPhone: each arrives as a JPEG of at most 2,000 pixels and is accepted. The app never sends the photo as the camera made it.
- **AC-3.7** (mobile) Given the copy that the app made of a photo, Then it is deleted when the upload has ended, when I leave the form, at logout and at the next start of the app (lesson B-041). The app does not save a taken photo into the gallery of the phone. (Note of the architect 2026-12-25, design 0.8: after an upload that failed, the small copy stays for "Try again" of AC-3.9 until one of the other moments; it holds no location and no camera data.)
- **AC-3.8** Given a photo with location, camera data or a turned orientation, sent by a resident through the complaint address from the web or the phone, When it is stored, Then the stored picture carries **no location and no camera data** and stands upright; the name the file had is not stored, shown or logged; a download gets a made name such as `complaint-C-1042-1.jpg`.
- **AC-3.9** Given the form with a photo whose upload failed or was refused, When I press "Send", Then nothing is sent and I am asked to remove the photo or choose it again; the failed photo stays in the list until I do (AC-1.12, AC-1.13), on the web and on the phone.
- **AC-3.10** Given a file that was uploaded by another person, in another society, for another purpose (an expense bill, a notice file), or that already belongs to another complaint or comment, When its id is sent with a complaint or a comment, Then it is refused as "not found" and nothing is saved.
- **AC-3.11** Given the storage does not answer, When I send a complaint with new photos, Then I read "Photos cannot be saved right now. Send the complaint without photos or try again." and nothing is saved; after I take the photos away I can send it. When anybody opens a complaint, Then its texts are shown and each photo shows "This photo cannot be shown right now".
- **AC-3.12** Given photos uploaded for a form that was never sent, Then they are deleted from the storage within 24 hours; a person with 20 such files cannot upload another, and the limit of AC-1.1 applies (existing rules of the file store).
- **AC-3.13** Given the upload address of complaints, Then it accepts a file only from a person who may raise a complaint (AC-2.1) or who is a handler. Everybody else (a Treasurer without a flat, a person who is not linked, a deactivated person) gets 403 and nothing is stored.
- **AC-3.14** Given any photo of a complaint, Then it is sent as a download that no cache keeps and whose type the browser may not guess; a screen shows it without any address that works without my login; the content security policy of the web app is not widened (ADR-017).
- **AC-3.15** Given the design, Then it says how the phone takes, chooses and shrinks a photo, which library does it and why, as a dated amendment of ADR-017 (entry condition 6), **before** the developer starts AC-3.5 to AC-3.7.

### US-4 My complaints
As a resident I want to see my complaints and what the committee did with each so that I do not have to ask.
- **AC-4.1** Given I may raise complaints, When I open the menu item "My complaints" (web and phone; corrected by the architect 2026-12-25, design 0.8 A-9: this line said "Complaints", section 6 says "My complaints"; **confirmed by the business analyst 2026-12-26:** "Complaints" was a slip of version 1, since AC-2.2, AC-2.8, AC-4.5, AC-4.7, section 4a and screen S-55 all say "My complaints"; no access changes and no code changes) [Q31], Then I see the complaints I raised and may see (US-5), newest first: number, category, title, "About" (flat label, or "Common area" with the place), status, raised on, and the date of the last thing that happened which I can see. 20 per page.
- **AC-4.2** Given the list, When I filter, Then I can choose "Not closed" (shown at the start), "Closed" or "All". When I type at least 2 characters into the search box, Then I see my complaints whose number or title contains them, ignoring upper and lower case; `%`, `_` and `\` are taken as typed.
- **AC-4.3** Given one of my complaints, When I open it, Then I see the **resident view**: number, category, "About", title, description with its line breaks, the photos, the status with the date and time of each change of status, each resolution note, my own reasons (not solved, withdrawn), the reason when the committee reopened it, how it was closed, the comments (US-10), my rating (US-12), and the actions its status allows me.
- **AC-4.4** Given I am not a handler, Then the resident view never holds: an internal note or its photos, the number of internal notes, the assignee, the text "Work given to", the target times or a "Past target" mark, the name of any handler (a handler's comment and every action of a handler read "Committee"), or the reason why a text or photo was taken away. **The answer of the server does not contain them**; they are not only hidden on the screen. The "last thing that happened" date of AC-4.1 changes only through things I can see. [Q7, Q10]
- **AC-4.5** Given I have raised no complaint, the filter matches nothing, or loading fails, Then I see "You have not raised a complaint yet", the no-match state, or "Try again".
- **AC-4.6** Given I am linked to several flats, Then the list shows my complaints of all my current flats and my common-area complaints, each once, with the flat label.
- **AC-4.7** (web) Given "My complaints" and a complaint at 390 px and 1280 px in English, Hindi and Marathi, Then nothing scrolls sideways, long titles and Devanagari text wrap, and no raw text key is shown (screenshots).
- **AC-4.8** Given "Open" on an Inbox item or a tap on the push about one of my complaints, Then the complaint opens; if I am logged out, the login comes first, then the complaint. Opening a complaint marks my own unread Inbox items about it Read.
- **AC-4.9** Given a person with 200 complaints of his own in a society with 50,000, Then the list and one complaint with 100 comments each appear within 3 seconds on the CI machine.

### US-5 Who may see which complaint, photo, comment and history
As the product owner I want one exact and narrow rule for who sees a complaint, because a complaint can be private and residents' photos are stored here for the first time.
- **AC-5.1** Given a complaint, Then it, its photos, its comments and its history can be seen by exactly these people, and the check runs at every request:
  1. **Handlers** (Active, role Society Admin or Committee member at that moment): every complaint of the society, in the handler view.
  2. **The raiser**, in the resident view, while he is Active and, for a **flat complaint**, has a current link to **that flat** (as Owner, Tenant or Family member; the relation may have changed), or, for a **common-area complaint**, has a current link to **any flat** of the society.
  Nobody else. [Q1, Q2, Q3]
- **AC-5.2** Given nobody is logged in, When a list, a complaint, a comment or a photo is asked for, Then the answer is 401. No address of a complaint or a photo works without a login.
- **AC-5.3** Given a flat complaint raised by one person of a flat, Then **no other person of that flat** sees it or learns that it exists: not a co-owner, not the owner when a tenant raised it, not the tenant when the owner raised it, not a co-tenant, not a family member of either household. For them it is "not found", and no list, search, count or message shows it. [Q1]
- **AC-5.4** Given a common-area complaint, Then no other resident sees it; there is no list of common-area complaints for residents. [Q3]
- **AC-5.5** Given the raiser's link to the flat of a flat complaint ends (move-out, sale, end of tenancy) while the complaint is not closed or after it, Then from his next request the complaint, its comments and its photos are "not found" for him, also when he still has a current link to another flat of the society. His complaints of that other flat and his common-area complaints stay visible to him.
- **AC-5.6** Given the raiser's last current flat link in the society ends, or he is deactivated, Then from his next request he sees no complaint at all. The complaints stay for the handlers, who see the mark "The person who raised this no longer lives in this flat" (or "… in the society") and go on working; the automatic closing still applies (AC-9.5).
- **AC-5.7** Given a person moves into a flat, Then he sees nothing of the complaints that earlier or other residents raised for that flat. Given the raiser gets a current link to the same flat again later, Then he sees his own complaints of that flat again.
- **AC-5.8** Given a Treasurer without another committee role, Then there is no list of all complaints for him and the server refuses it (403); a complaint of another person asked for by id is "not found". His own complaints follow rule 2 of AC-5.1.
- **AC-5.9** Given a handler loses the role Society Admin or Committee member, Then from his next request he sees only what rule 2 gives him. Given a handler is also the raiser of a complaint, Then he gets the handler view of it. [Q19]
- **AC-5.10** Given a person of society A, When he asks for a complaint, a comment, a photo, a list or the numbers of society B, Then he gets "not found" or only the data of society A; the same holds for the application database role bound to A (no rows).
- **AC-5.11** Given a photo, Then it can be opened only through the complaint, comment or internal note it belongs to and by the rule of that record: a photo of an internal note is "not found" for the raiser. Given the id of an expense bill or a notice file is asked for through a complaint address, or the id of a complaint photo through an expense or notice address, Then the answer is "not found".
- **AC-5.12** Given a person kept the address or the id of a complaint or a photo, When his access ends (AC-5.5, AC-5.6, AC-5.9) or the photo was taken away (US-11), Then the next request gives nothing.
- **AC-5.13** Given the rules above, Then they live in **one** place on the server, used by both lists, the search, the numbers, the details, the comments, every photo, "Open" from the Inbox and the choice of who gets a message (as `BillingVisibility` for money and `NoticeVisibility` for notices).
- **AC-5.14** Given that rule, Then one test table proves the same answer for the list, the search, the details, each photo, a comment, an internal note and "Open" from the Inbox, for these people: Society Admin, Committee member, Treasurer, the raiser as owner, as tenant and as family member, a co-owner of the same flat, the owner of the flat when the tenant raised it, the tenant when the owner raised it, a family member of the same flat, a resident of another flat, the raiser after he left that flat but lives in another flat of the society, the raiser after he left the society, a deactivated raiser, a person who is not linked, a person of another society, nobody logged in; against a flat complaint and a common-area complaint in each of the four statuses.

### US-6 All complaints: the committee's list, filters, search and numbers
As a handler I want every complaint of the society in one list with filters and a few numbers so that nothing is forgotten.
- **AC-6.1** Given I am a handler, When I open "All complaints" (web and phone), Then I see every complaint of the society: number, category, title, "About" (flat label or "Common area"), raised by (name), raised on, status, assignee or "Unassigned", "Solve by" with the mark **Past target** where it applies, the number of comments, and the rating if there is one. Newest first; paged like every list.
- **AC-6.2** (web) Given the list, When I filter, Then I can choose: status (one or several), category, "About" (flat, common area), assigned to (me, unassigned, one handler), "Past target only", raised from and to (days), and rating (1 or 2, 3, 4 or 5, not rated). I can sort by the raised time and by "Solve by". On the phone the filters are status, "Assigned to me", "Unassigned" and "Past target only".
- **AC-6.3** Given the search box, When I type at least 2 characters, Then I see the complaints whose number, title, description, flat label or raiser's name contains them, ignoring upper and lower case; `%`, `_` and `\` are taken as typed. A text that was taken away (US-11) is never found.
- **AC-6.4** Given the list, Then above it I read the numbers of the society now: **Open**, **In progress**, **Resolved, waiting for the resident**, **Past target** (Open or In progress and past "Solve by"), **Unassigned** (not closed and without an Active assignee), and "Average rating of the last 90 days: 4.2 (38 ratings)" or "No ratings yet". A press on a number sets the matching filter, and the list then shows exactly that many complaints. The numbers come from one place on the server that F-012 will use too (section 13, C-6).
- **AC-6.5** Given a complaint, When I open it as a handler, Then I see the **handler view**: everything of the resident view, and the raiser (AC-6.6), the assignee, "Work given to", the target times with what was met and what was missed, the internal notes, the whole history with the names of the people (raised, assigned, started, resolved, reopened with the reason, category changed, text or photo taken away with the reason, closed and how), and the actions its status allows.
- **AC-6.6** Given the raiser on the handler view, Then I see his name, his current flat labels and his relation (Owner, Tenant, Family member), and the mark of AC-5.6 where it applies. **No mobile number and no e-mail address** is shown on any complaint screen, in any complaint answer of the server or in the list.
- **AC-6.7** Given the list is empty, the filter matches nothing, or loading fails, Then I see the standard states of the list ("Try again" on failure).
- **AC-6.8** Given a person who is not a handler, Then there is no "All complaints" on web or phone, and the server refuses the list, the numbers and every handler action (403).
- **AC-6.9** Given a society with 50,000 complaints, When I open the list with any filter, the search or the numbers, Then each appears within 3 seconds on the CI machine.
- **AC-6.10** Given the list, Then F-009 has no export and no print of complaints (F-012).

### US-7 Assign a complaint
As a handler I want one responsible person on each complaint so that everybody knows who looks after it.
- **AC-7.1** Given a complaint that is Open or In progress, When a handler chooses "Assign", Then he can choose among the Active Society Admins and Committee members of the society, or "Assign to me". The complaint then shows the assignee; who assigned and when is in the history; the new assignee gets a message unless he assigned it to himself (AC-14.3). The status does not change.
- **AC-7.2** Given an assigned complaint, When a handler assigns it to another handler or chooses "Unassign", Then the assignee changes or the complaint is Unassigned, and the history keeps every step.
- **AC-7.3** Given a complaint that is not closed, When a handler fills "Work given to" (0 to 80 characters, for example "Ramesh, plumber"), Then the text is stored and shown to handlers only, with the hint "A name is enough. Do not write phone numbers." It is never in the resident view and never in a message. It creates no person, no login and no staff record. [Q5] Filling or changing the text is done on the **web**; the phone shows it to handlers as text (section 6) [Q32].
- **AC-7.4** Given a person who is not an Active Society Admin or Committee member of this society (a Treasurer, a resident, a deactivated person, a person of another society, an id that does not exist), When his id is sent as the assignee, Then the request is refused and nothing changes. Given a Resolved or Closed complaint, Then it cannot be assigned.
- **AC-7.5** Given the assignee is deactivated or loses the role Society Admin and Committee member, Then from the next request the complaint counts as **Unassigned** everywhere (list, filter, numbers, reminders, messages); the history still names him, and the handler view reads "Unassigned (was <name>)". No job is needed for it.
- **AC-7.6** Given two handlers assign the same complaint at the same moment, Then the first wins and the second reads "changed by someone else"; one message is sent.

### US-8 The committee works on a complaint
As a handler I want to show that work has started and to mark a complaint solved with a note so that the resident knows where it stands.
- **AC-8.1** Given an Open complaint, When a handler chooses "Start work", Then the status is **In progress**, who and when are stored, and the raiser gets a message (AC-14.4).
- **AC-8.2** Given an Open or In progress complaint, When a handler chooses "Resolve" and writes a resolution note of 5 to 1,000 characters, Then the status is **Resolved**, who and when are stored, the note is shown to the raiser, and the raiser gets a message that says until which day he can answer (AC-9.5). A complaint can be resolved without having been In progress.
- **AC-8.3** Given a resolution note that is missing, or shorter than 5 characters after the spaces are removed, or longer than 1,000, or holds control or format characters (line breaks are allowed), Then the server refuses it with the error at the field and nothing changes.
- **AC-8.4** Given a Resolved complaint, When a handler chooses "Reopen" with a reason of 5 to 200 characters (it was resolved by mistake), Then the status is In progress, the reason is shown to the raiser, the raiser gets a message, and this does not count towards the raiser's own limit of AC-9.3. "Reopen" is offered on the **web** only (section 6) [Q32].
- **AC-8.5** (web) Given an Open or In progress complaint, When a handler changes its category, Then the new category is shown to everybody, the target times are worked out again (AC-13.6), the history keeps the old and the new category, and no message is sent.
- **AC-8.6** Given any other step, Then the server refuses it with "This is not possible for a complaint that is <status>." and nothing changes: a Closed complaint never changes its status again; a Resolved complaint cannot be started or resolved; an In progress complaint cannot become Open; **a handler cannot close a complaint and cannot withdraw it** (US-9). [Q6]
- **AC-8.7** Given two people act on the same complaint at the same moment (two handlers; or a handler resolves while the raiser withdraws), Then the first action wins, the second person reads "changed by someone else", nothing of the second action is stored, and no message of it is sent.
- **AC-8.8** Given a handler was deactivated or lost his role after he opened the page, When he acts, Then it is refused and nothing changes.
- **AC-8.9** Given a handler presses a button twice, or the same request arrives again, Then the step happens once and one message is sent.

### US-9 The resident answers; a complaint closes
As a resident I want to say whether my problem is really solved, and to take a complaint back that is no longer needed. As the product owner I want that no complaint stays "Resolved" for ever.
- **AC-9.1** Given my complaint is Resolved, When I open it, Then I read "The committee marked this as solved on <date>. Is it solved? If you do not answer by <date>, it is closed automatically." with the actions "Yes, it is solved" and "No, it is not solved".
- **AC-9.2** Given I choose "Yes, it is solved", Then the status is **Closed (confirmed by the resident)** with the time, and in the same step I can give my rating (US-12) or leave it out.
- **AC-9.3** Given I choose "No, it is not solved" with a reason of 5 to 500 characters, Then the status is **In progress** again, the assignee stays, the complaint shows "Reopened <n> times", a new "Solve by" is set (AC-13.5), and the assignee, or every handler when it is Unassigned, gets a message. Given I have already reopened this complaint **2 times**, Then "No, it is not solved" is not offered, the server refuses it, and I read "You have reopened this complaint twice. If the problem is still there, raise a new complaint and name C-1042." [Q6]
- **AC-9.4** Given my complaint is Open or In progress, When I choose "Withdraw" (with a confirmation, and a reason of at most 200 characters that I may leave empty), Then the status is **Closed (withdrawn by the resident)**, and the assignee, or every handler when it is Unassigned, gets a message. A Resolved complaint cannot be withdrawn; I confirm it instead.
- **AC-9.5** Given a complaint has been Resolved for 7 times 24 hours and nobody reopened it, Then HSP sets it to **Closed (closed automatically)** within 1 hour after that moment, and the raiser gets a message if he may still see the complaint. This also happens when the raiser has left the flat or the society. [Q6]
- **AC-9.6** Given a clock that the test sets, Then: 1 minute before the end of the 7 days the complaint is still Resolved and "No, it is not solved" works; after the end and the run of the job it is Closed and "No, it is not solved" is refused.
- **AC-9.7** Given a Closed complaint, Then nobody can change its status, reopen it or comment on it (AC-10.6); the raiser can raise a new complaint. Rating follows US-12.
- **AC-9.8** Given "Yes, it is solved", "No, it is not solved" and "Withdraw", Then only the raiser, while he may see the complaint, can do them. A handler who is not the raiser is refused (403); for everybody else the complaint is "not found".
- **AC-9.9** Given the raiser confirms at the moment at which the automatic closing or a handler's "Reopen" happens, Then one of them wins, the complaint has one final state, and the raiser reads the result or "changed by someone else".
- **AC-9.10** Given two servers run the closing job at the same time, or the job is started again after a stop, Then each complaint is closed once and one message is sent. A society in which the job fails does not stop the job for the next society.

### US-10 Comments and internal notes
As a resident and as a handler I want to write to each other on the complaint. As a handler I want to keep notes that the resident does not see.
- **AC-10.1** Given a complaint that is Open, In progress or Resolved, When the raiser or a handler writes a **comment** of 1 to 1,000 characters, Then it is stored with the author and the time and shown to the raiser and to the handlers, oldest first. The raiser reads "You" at his own comments and "Committee" at a handler's; handlers read the names. A comment does not change the status.
- **AC-10.2** Given a comment or an internal note, Then it can carry 0 to 2 photos by the rules of US-3 (JPEG or PNG, 5 MB, shrunk first, no location). A complaint holds at most **15 photos** in all, its own 3 included; a photo above that is refused with "This complaint already has 15 photos." [Q13]
- **AC-10.3** Given a complaint in any status, When a handler writes an **internal note** of 1 to 1,000 characters, Then only handlers see it, marked "Internal note: the resident cannot see this". It is in no answer the raiser gets, changes no date or count the raiser sees, and sends no message to anybody.
- **AC-10.4** Given the handler's form under a complaint, Then "Internal note" and "Reply to the resident" are two choices that look different, **"Internal note" is chosen at the start**, and with "Reply to the resident" the button reads "Send to the resident". So a text typed without a choice never reaches the resident. [Q21]
- **AC-10.5** Given a comment or an internal note was saved, Then its author cannot change its text or delete it (US-11 says what can be taken away).
- **AC-10.6** Given a Closed complaint, When anybody sends a comment, Then it is refused with "This complaint is closed." A handler can still add an internal note.
- **AC-10.7** Given a comment or note with HTML, Markdown marks or a web address, Then it is stored as typed and shown as the characters that were typed (AC-2.5). Line breaks are allowed.
- **AC-10.8** Given one person has written 20 comments and notes in the last hour (over all complaints), or a complaint already has 100 comments and notes, When another is sent, Then it is refused with "Too many comments. Try again after <time>." or "This complaint has reached 100 comments. Raise a new complaint if needed." [Q15]
- **AC-10.9** Given the same comment request arrives twice, Then one comment exists.
- **AC-10.10** Given a person who may not see the complaint, When he sends a comment or a note to it, Then the answer is "not found" and nothing is stored. Given a raiser **who is not a handler** sends an internal note, Then it is refused and nothing is stored: with 400 at the address of his own complaints, which has no notes (a wrong form), and with 403 at the address of the handlers. A handler who raised the complaint himself writes notes as a handler, at the address of the handlers [Q19]. (Corrected by the architect 2026-12-25, design 0.8 A-6: this line said "refused (403)"; design 3.1 R4 and T-13 said 400 for the first address.)
  - *Confirmed by the business analyst 2026-12-26. The purpose of the line is: a resident can never write or read an internal note, and a refused try stores nothing (BR-5, C-2). Both answers keep it. Which number refuses is not a business rule; 400 for a form the address does not know and 403 at the address of the handlers are the usual meanings, and neither tells the raiser anything about notes that exist. Added by me: the words "who is not a handler", because Q19 lets a handler handle his own complaint; the old words could be read as forbidding him his own notes. No code changes.*
- **AC-10.11** Given a comment was written, Then the other side gets a message by AC-14.5.

### US-11 Take a text or a photo away
As a handler I want to remove a text or a photo that shows another person's data or abuse. As a resident I want to take back a photo I sent by mistake.
- **AC-11.1** (web) Given a photo of a complaint, a comment or an internal note, When a handler takes it away (with a confirmation and a reason of 5 to 200 characters), Then nobody can open it from that moment, it is deleted from the storage within 24 hours (not only hidden), and its place reads "Photo removed". [Q17]
- **AC-11.2** (web; **corrected 2026-12-28**, Phase 1 fix round, B-074, default D-9 applied, product owner to review; `docs/phases/P1-core/01-requirements.md` section 4) Given the title, the description, **the place of a common-area complaint**, a comment, an internal note, a resolution note, a reason or the text of a rating, When a handler takes it away with a reason of 5 to 200 characters, Then **the text itself is deleted from the record** (not only hidden) and its place reads "Removed by the committee on <date>"; the rest of the complaint stays. The reason is seen by handlers only **and is kept for good; a hint beside the reason field says so**. A removed text cannot be brought back. [Q17]
  - *Replaced on 2026-12-28, kept for the record:* ~~(web) Given the title, the description, a comment, an internal note, a resolution note, a reason or the text of a rating, When a handler takes it away with a reason of 5 to 200 characters, Then **the text itself is deleted from the record** (not only hidden) and its place reads "Removed by the committee on <date>"; the rest of the complaint stays. The reason is seen by handlers only. A removed text cannot be brought back. [Q17]~~
- **AC-11.3** Given a photo I attached myself (as the raiser or as a handler) to a complaint that is not closed, When I take it away with a confirmation, Then AC-11.1 holds without a reason, on the web and on the phone.
- **AC-11.4** Given a text or photo was taken away, Then an audit row says what kind of thing it was, on which complaint, by whom and the reason; it never holds the removed text or a file name. No search, message, list or answer of the server gives the removed text afterwards.
- **AC-11.5** Given the raiser, Then he cannot take away a text, and he cannot take away a photo that somebody else attached; the server refuses both.
- **AC-11.6** Given a text or photo was taken away, Then the status, the target times and the rating stars do not change and no message is sent.

### US-12 Rating
As a resident I want to say how well my complaint was handled. As a handler I want to see the ratings so that the committee can improve.
- **AC-12.1** Given my complaint is being confirmed (AC-9.2), or is Closed as confirmed or closed automatically and not more than 30 days have passed since it was closed, When I rate, Then I give 1 to 5 stars and, if I want, a text of at most 500 characters. The rating is stored with the time. [Q14]
- **AC-12.2** Given I have rated a complaint, Then I cannot rate it again and cannot change or remove the rating; the server refuses a second rating, also when two requests arrive at the same moment.
- **AC-12.3** Given a complaint that is Open, In progress or Resolved (outside the confirming step), that was withdrawn, or that was closed more than 30 days ago, Then it cannot be rated and no rating action is shown.
- **AC-12.4** Given a rating, Then only the raiser, while he may see the complaint, can give it. A handler cannot rate a complaint for the raiser.
- **AC-12.5** Given a rating, Then the raiser sees his own, and handlers see the stars, the text and the time on the complaint and the stars in the list. Nobody else sees a rating or an average. A rating sends no message.
- **AC-12.6** Given the average of AC-6.4, Then it counts the ratings given in the last 90 days, is shown with one decimal place and the number of ratings, and is "No ratings yet" without any.
- **AC-12.7** Given the text of a rating, Then it is plain text (AC-2.5) and a handler can take it away (AC-11.2); the stars stay.

### US-13 Target times (SLA) and reminders
As a handler I want to see by when a complaint should be answered and solved, and to be reminded when one waits too long. As the product owner I want that reminders are few and never tell a resident anything.
- **AC-13.1** Given a complaint is raised, Then it gets two target times from the table of BR-11 by its category: **"Answer by"** and **"Solve by"**. Handlers see both on the complaint and "Solve by" in the list, with the mark **Past target** when the moment is over and the thing has not happened.
- **AC-13.2** Given "Answer by" is counted in helpdesk hours (08:00 to 20:00 IST, every day), Then: raised at 07:00 IST with 4 hours gives 12:00 the same day; raised at 19:00 gives 11:00 the next day; raised at 23:30 gives 12:00 the next day; raised at 10:00 with 12 hours gives 10:00 the next day. So "Answer by" always lies between 08:00 and 20:00 IST.
- **AC-13.3** Given "Solve by" is counted in days, Then it is 20:00 IST on the Nth day after the day of raising, the day read in Asia/Kolkata: raised on 24-Dec-2026 at 23:30 IST with 2 days gives 26-Dec-2026 20:00 IST; raised 40 minutes later, on 25-Dec-2026 at 00:10 IST, gives 27-Dec-2026 20:00 IST. Proven with a clock that the test sets, on a machine whose own time zone is UTC.
- **AC-13.4** Given the first answer, Then it is met by the first of: a comment of a handler, "Start work", "Resolve". Assigning, an internal note and a change of category do **not** count. The time of the first answer is stored and shown to handlers.
- **AC-13.5** Given a complaint becomes Resolved, Then "Solve by" is met or missed at that moment and the clock stops. Given it is reopened (by the raiser or a handler), Then a new "Solve by" is set: 20:00 IST on the Nth day after the day of reopening, with the days of its category; the history keeps for each round whether the target was met. "Answer by" is not started again.
- **AC-13.6** Given a handler changes the category, Then both targets that are still running are worked out again from their own start (the raising, or the last reopening) with the times of the new category. Reminders that were already sent are not taken back; later ones follow the new targets.
- **AC-13.7** Given the raiser, Then he never sees a target time or a "Past target" mark and gets no reminder about one (AC-4.4). [Q10]
- **AC-13.8** **Reminder "no answer yet":** Given "Answer by" has passed and no first answer exists, Then the assignee, or every handler when the complaint is Unassigned, gets one `COMPLAINT_SLA_DUE`. Once per complaint.
- **AC-13.9** **Reminder "due tomorrow":** Given a complaint whose category has 7 days or more to solve, When it is 10:00 IST on the day before "Solve by" and the complaint is Open or In progress, Then the assignee, or every handler when Unassigned, gets one `COMPLAINT_SLA_DUE`. Once per "Solve by".
- **AC-13.10** **Reminder "past target":** Given "Solve by" has passed and the complaint is Open or In progress, Then the assignee, if there is one, and every Society Admin get one `COMPLAINT_SLA_DUE`. Once per "Solve by". A person who is both gets one.
- **AC-13.11** **Weekly summary:** Given it is Monday 10:00 IST, Then, when the society has at least one complaint that is Open or In progress and past "Solve by", every Society Admin gets one `COMPLAINT_OVERDUE_SUMMARY` "<n> complaints are past their target date" with the number of the whole society, and every Committee member who is the assignee of at least one such complaint gets one with the number of his own. Nobody gets two. "Open" leads to the list with the filter "Past target only". No summary is sent when the number is 0. [Q11]
- **AC-13.12** Given the reminders, Then: none goes to a raiser as raiser; none is sent about a Resolved or Closed complaint; none is sent twice for the same moment, also with two servers or after a restart; and a reminder that still waits (held for the quiet hours, queued, waiting for a retry) is **not sent** when its reason is gone before the sending (an answer was given, the complaint was resolved, closed or assigned to somebody else) or when the person may no longer see the complaint (AC-14.9).
- **AC-13.13** Given a reminder is due, Then its Inbox item exists within 15 minutes after the moment. Given the server was down at the moment, Then the reminder is sent once after the restart if its reason still holds. Given a society with 5,000 complaints that are not closed, Then one run of the reminder work for that society ends within 60 seconds on the CI machine, and a society in which it fails does not stop the next one.
- **AC-13.14** Given the target times, Then they are the same for every society in F-009 and there is no screen to change them; they are kept as data, not spread through the code, so that a later feature can make them a setting of the society. There is no holiday calendar and no "waiting for the resident" pause. [Q9, Q20]

### US-14 Messages about complaints
As a resident and as a handler I want to be told when something happens on a complaint. As the product owner I want that a message never shows a private detail and never reaches a person who may not see the complaint.
- **AC-14.1** Given the new Category "Complaints", Then every person finds it in the notification settings (web and phone) with a push switch that is On at the start and can be switched Off; the inbox cannot be switched off. Every message of F-009 is an **Inbox item and a push**, Priority **Normal**. **No e-mail** is sent for a complaint. Quiet hours, the person's switch and the push limit apply exactly as F-010 defines them (F-010 BR-10, BR-11, BR-13); F-009 defines none of them and has no Urgent message. [Q12]
- **AC-14.2** Given a complaint is raised, Then every handler except the raiser himself gets one `COMPLAINT_RAISED`: "New complaint C-1042: Lift".
- **AC-14.3** Given a complaint is assigned to a handler by somebody else, Then the new assignee gets one `COMPLAINT_ASSIGNED`: "Complaint C-1042 was assigned to you". Unassigning sends nothing.
- **AC-14.4** Given a change of status, Then one `COMPLAINT_STATUS_CHANGED` goes to:

  | Event | To whom | Text idea |
  |---|---|---|
  | Start work | The raiser | "Complaint C-1042: the committee has started work" |
  | Resolve | The raiser | "Complaint C-1042 was marked as solved. Please confirm by 02-Jan-2027" |
  | Reopened by a handler | The raiser | "Complaint C-1042 was reopened by the committee" |
  | Closed automatically | The raiser | "Complaint C-1042 was closed" |
  | "No, it is not solved" by the raiser | The assignee, or every handler when Unassigned | "Complaint C-1042 was reopened by the resident" |
  | Withdrawn by the raiser | The assignee, or every handler when Unassigned | "Complaint C-1042 was withdrawn" |
  | "Yes, it is solved"; rating; category changed; text or photo taken away | Nobody | — |
- **AC-14.5** Given a comment, Then one `COMPLAINT_COMMENT_ADDED` "New comment on complaint C-1042" goes to: the raiser when a handler wrote it; the assignee, or every handler when Unassigned, when the raiser wrote it; and the assignee when another handler wrote it. For one complaint and one direction (to the raiser, to the handlers) at most one such message is made in any 10-minute window of the clock, however many comments are written. An internal note sends nothing.
- **AC-14.6** Given any event, Then the person who did it gets no message about it, and a person with several roles or flats gets one message per event.
- **AC-14.7** Given every message of F-009 (Inbox item and push, in every language), Then it holds only the number of the complaint, its category and the kind of event, and for AC-14.4 the last day to answer. It **never** holds the title, the description, a comment, a note, a resolution note, a reason, a rating, a name of a person, a flat label, a place, a photo or a link to a photo. Proven by a test that fills every free text of a complaint with a marker and finds the marker in no message row and in no log line.
- **AC-14.8** Given the recipients of a message, Then they are worked out when the message is processed, and only people who may see the complaint at that moment by the one rule of US-5 get one. A raiser who has left the flat gets nothing; an assignee who is no longer a handler gets nothing, and the message then goes to every handler (AC-7.5).
- **AC-14.9** **Held push (design question B-064):** Given a push about a complaint that still waits (held for the quiet hours, queued, or waiting for a retry), When its moment of sending comes, Then it is sent only if **its own recipient may still see that complaint at that moment** by the rule of US-5; otherwise it is Skipped and never sent. The question is asked for each person, not once for the complaint. Proven: a complaint is raised at 22:30 IST; at 23:00 one handler loses the committee role and another stays; at 07:00 the first gets no push and the second gets his. And: a complaint is resolved at 22:30 IST, the raiser's link to the flat ends at 23:00; at 07:00 no push goes to him.
- **AC-14.10** Given an Inbox item about a complaint, When the person chooses "Open", Then the complaint opens only while he may see it; otherwise he reads "This is no longer available" and sees no data of the complaint. The Inbox item itself holds no private detail (AC-14.7); whether it stays in the inbox or is hidden when a flat link ends follows F-010 (BR-17).
- **AC-14.11** Given the Templates of the six types (`COMPLAINT_RAISED`, `COMPLAINT_ASSIGNED`, `COMPLAINT_STATUS_CHANGED`, `COMPLAINT_COMMENT_ADDED`, `COMPLAINT_SLA_DUE`, `COMPLAINT_OVERDUE_SUMMARY`), Then they exist in English, Hindi and Marathi, and the category is named in the language of the recipient.
- **AC-14.12** Given the Society Admin, Then he finds the six types in the notification log without a change of the F-010 screens.
- **AC-14.13** Given a society with 50 handlers, Then the Inbox items of `COMPLAINT_RAISED` exist within 1 minute after the raising, and raising is not slower for it (AC-2.10).

### US-15 Limits against misuse, and how long things are kept
As the product owner I want that one person cannot flood the committee or the storage, and that residents' photos are not kept for ever.
- **AC-15.1** Given one person raised 5 complaints in the last 24 hours, When he sends a sixth, Then it is refused with "You can raise at most 5 complaints in 24 hours. The next one is possible after <date time>." Two requests at the same moment cannot pass the limit. [Q15]
- **AC-15.2** Given one person has 10 complaints of his own that are not closed, When he sends another, Then it is refused with "You have 10 complaints that are not closed. Wait until one is closed, or add a comment to one of them." [Q15, Q30]
- **AC-15.3** Given the limits of comments (AC-10.8), of photos (AC-3.1, AC-10.2) and of uploads (AC-1.1, AC-3.12), Then each is checked on the server, for a resident and for a handler alike; the limits of AC-15.1 and AC-15.2 apply to every raiser, a handler included.
- **AC-15.4** Given a request for a complaint, a comment or any handler action, Then a body larger than the limit the design sets, or one that names more photos than allowed, is refused within 1 second, before any other check. A description of 2,000 Devanagari characters with 3 photos is within the limit.
- **AC-15.5** Given a complaint was closed 12 months ago, Then its photos (its own and those of its comments and notes) are taken away by HSP and really deleted from the storage within 24 hours; their places read "Photo deleted 12 months after closing". The texts, the history and the rating stay as long as the society uses HSP. Proven with a clock that the test sets. [Q16]
- **AC-15.6** Given the comment form and the photo chooser, Then the raiser reads once: "Do not add photos of other people, of vehicle numbers or of documents unless the problem cannot be shown otherwise."

### US-16 Protection, audit, isolation and texts
As the product owner I want complaints protected and recorded like every other part of HSP.
- **AC-16.1** Given every new table of F-009, Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-16.2** Given the actions of section 4a, Then they are in the permission matrix test for all six roles; a refused role gets "You do not have access" (403) and sees no menu item or button for it.
- **AC-16.3** Given every action of BR-19, Then an audit row exists with who and when. It holds no title, no description, no comment, no note, no reason text except the reason for taking something away, and no file name. Opening a complaint or a photo writes no audit row.
- **AC-16.4** Given the logs, Then they hold no text of a complaint, no name of a raiser or handler, no flat label, no file name, no file content and no file address.
- **AC-16.5** Given every new request of F-009, Then no list in it marks its elements as required in the way of B-051; a list is checked for its size first (`RequestListGuard`, `@NoNullElements`), and the build rule stays green.
- **AC-16.6** Given every new screen text, error text and Template, Then it exists in English, Hindi and Marathi. The Hindi and Marathi texts are drafts (B-024). [Q22]
- **AC-16.7** Given the web and the phone app, Then no text of a complaint is ever given to anything that reads HTML, and the content security policy of the web app is not widened.
- **AC-16.8** Given both new lists, Then AC-1.6 holds for them, and statuses and marks ("Past target", "Internal note", "Unassigned") are words, not only colours.
- **AC-16.9** Given F-009, Then it does not touch bills, dues, payments, expenses, notices or their locks. Nothing of F-004 to F-008 changes, except the five fixes of US-1 and one more owner type of the file store.
- **AC-16.10** Given the browser tests, Then one flow passes in CI: a resident raises a complaint with a photo, a Committee member assigns it to himself, answers and resolves it, the resident confirms and rates it; and a second resident of the same flat sees nothing of it.

### US-17 The 120-minute load test, before the handoff to the tester
As the product owner I want proof that a server stays up while residents upload without a pause, because the last test passed one mark by 2.2 MB only.

**State on 2026-12-26 (Manager 2026-12-26, `HANDOFF.md` note of 03:26).** The first full run (T-33, 25 December 23:23 to 26 December 01:23 IST, at 1,562 MB) is recorded as **not passed**: it missed the old mark P6 (+44.2 MB, allowed +20) and met the old mark P3 by 3.4 MB only (1,402.4 of 1,405.8 MB). No growth was found, and the run does not prove that there is none. The Manager then fixed the rule below **before the next run; it holds for that run whatever comes out**. The new rule is **not** applied to the run of 25/26 December: the rule was chosen after that run was seen, so that run cannot be its proof. **One new run has to pass.** AC-17.1, AC-17.2, AC-17.3 and AC-17.5 below are the Manager's decisions 1 to 3; the text each of them replaces stays readable under it. AC-17.4 is unchanged.

- **AC-17.1** *(changed 2026-12-26, Manager 2026-12-26, decisions 2 and 3)* Given the complaint upload address is built, US-1 is merged and the fix of B-071 is in the code, **before the developer hands F-009 to the tester**, Then the load test T-23b is repeated in **one** new full run of **120 minutes under load (7,200 s)**, with uploads to **three addresses** (expenses, notices and complaints), **the complaint address used by accounts that are residents**, in a container of **1,712 MB**. **The figure to prove is heap + 1,200 MB** (1,712 MB with `-Xmx512m`). README "File storage", `application.yml`, ADR-017 and the note of B-004 keep heap + 1,050 MB until a run has passed, and follow after the pass (AC-17.5).
  - Server: container 1,712 MB, `-Xmx512m -Xms512m`, `MALLOC_ARENA_MAX=2`, 6 processors, `max-concurrent` 2 (two pictures at a time), own containers and ports 48xxx.
  - Load, the same as in the run of 25/26 December: 6 upload and 200 reading threads, 150 accounts, complaints as residents; a sample every 5 s.
  - No build and no test next to the run; mains power, with a power log.
  - No Java native memory tracking in this run: it adds memory to every allocation and would falsify P3.
  - A higher limit does not help a leak to pass: G1 and G2 do not depend on the limit.
  - (Entry condition 5; F-008 `06-manager-review.md` 4.3.)
  - *Replaced on 2026-12-26: "… in a container with exactly the memory the README then states (today heap + 1,050 MB, that is 1,562 MB with `-Xmx512m`), `MALLOC_ARENA_MAX=2`, two pictures at a time, own containers and ports". Reason of the Manager: 1,562 MB was met by 3.4 MB, by one sample; a repeat can miss it by chance, and samples are 5 seconds apart, so the true highest value may already have been above. 1,712 MB is the step that fallback F1 names. It costs an operator 150 MB.*
- **AC-17.2** *(changed 2026-12-26, Manager 2026-12-26, decision 1: **P4 and P6 are replaced by G1 and G2**. What is allowed stays 20 MB an hour, as P6 meant; only the way of measuring changes. G1 is stricter: the trend plus its uncertainty must stay below.)* Given that run, Then it passes only when **all** marks hold. The table and the four lines under it are copied word for word from the Manager's note:

  | Mark | The run passes when **all** are true |
  |---|---|
  | P1 | `oom_kill` 0, container not restarted |
  | P2 | no HTTP 500, no `OutOfMemoryError` in the complete log |
  | P3 | highest `anon` of the whole run at most 90 % of the limit: **1,540.8 MB of 1,712** |
  | P5 | at least 120 minutes and 2,000 accepted pictures, some at each of the three addresses in every 10 minutes; at most 1 % of the upload answers 429 (AC-17.4) |
  | **G1** | straight line (least squares) through **all** `anon` samples of minutes 20 to 120: **slope + 2 × standard error at most +20.0 MB an hour** |
  | **G2** | 5 % value of minutes 90 to 120 minus 5 % value of minutes 20 to 50: **at most +15.0 MB** |

  - **Standard error in G1:** the larger of (a) the ordinary one of the line and (b) the one from blocks of 3 minutes: with x in hours, mean m, residual r, Sx = sum of (x−m)²: for each block the sum of (x−m)·r; (b) = square root of (sum of the squares of these sums × k / (k−2)) / Sx, k = number of blocks (block = whole part of x × 20).
  - **5 % value in G2:** samples sorted upwards, the one at place `int(0.05 × (n − 1))`, counted from 0.
  - MB = 1,048,576 bytes. Minute 0 is the `START` of the load. No sample is left out.
  - P4 and P6 are still printed "for information, not a mark".

  **Known limit of the pair, accepted by the Manager:** a constant leak of 15 MB an hour or more is found (95 % of simulated runs at 15, 99.8 % at 20); a smaller one can stay unseen (found in only 34 % of simulated runs at 10 MB an hour and in 5 % at 5). A false alarm without any growth comes in 0.3 to 1.4 % of simulated runs. The simulation takes its scatter from one run. B-073 lets an operator see a slow rise.

  **Replaced on 2026-12-26. These were the marks until then. The run of 25/26 December did not pass them: it met P1, P2, P3 (1,402.4 of 1,405.8 MB), P4 (−18.0 MB) and P5 (7,200 s, 5,260 pictures) and missed P6 (+44.2 MB).** They are kept here so that the record of that run can be read:

  | Old mark | Passed when | Now |
  |---|---|---|
  | P1 | `oom_kill` is 0 and the container was not restarted | stays (wording above) |
  | P2 | no HTTP 500 at all, and no `OutOfMemoryError` in the log | stays (wording above) |
  | P3 | the highest memory use of the process (`anon`) in the whole run is at most 90 % of the limit (1,406 MB at 1,562) | stays at 90 %, of the new limit |
  | P4 | the median of minutes 50 to 60 is at most 15 MB above the median of minutes 20 to 30 | **replaced by G1 and G2**; printed for information |
  | P5 | at least 120 minutes under load and at least 2,000 accepted pictures; pictures are accepted at each of the three addresses during the whole run | stays (wording above) |
  | P6 | the median of minutes 110 to 120 is at most 20 MB above the median of minutes 50 to 60 | **replaced by G1 and G2**; printed for information |

  *Reason of the Manager: the samples lie in groups about 50 to 100 MB apart, so the median of a 10-minute window can jump. Worked out from the samples of the run, a server without any growth misses P4 or P6 by chance in 38 to 47 % of runs.*
- **AC-17.3** *(changed 2026-12-26, Manager 2026-12-26, decisions 1 and 3)* Given the run, Then the dev notes record: the duration, the accepted pictures per address, the highest value, the medians of all twelve 10-minute windows, `memory.peak`, `oom_kill`, the number of HTTP 500 and of 429 answers, the number of server threads, **Java's direct memory at the start and at the end**, and where the **complete server log** and the raw samples are kept; **and in addition: the slope of G1, its standard error and the value "slope + 2 × standard error"; both 5 % values of G2 and their difference; P4 and P6 "for information, not a mark"; and where the raw `/proc/1/smaps` files are kept, one taken every 10 minutes of the run**, so that growth can be assigned to an area. Taking them changes no setting of the server. The record is a new section of the dev notes; the sections about the run of 25/26 December stay as they are, and the raw files go into a new folder next to those of that run.
  - *Until 2026-12-26 the line ended after "the raw samples are kept".*
- **AC-17.4** Given refused pictures count since AC-1.1, Then the tool uses enough accounts that it measures uploads, not refusals: at most 1 % of its upload answers are 429. It is the tool from the repository (AC-1.16) with the corrected reading address.
- **AC-17.5** *(changed 2026-12-26, Manager 2026-12-26, decision 3)* **F-009 does not go to the tester before a run has passed.**
  - **Given the run misses any mark,** Then it is recorded as not passed; there is no second full run and no other setting.
    - When G1, G2, P1 or P2 is missed: **one** measuring run of at most 60 minutes with Java's memory tracking (test image or start option; not a counted run), to name what grows. Then stop, handoff to the Manager.
    - When only P3 is missed: stop at once, handoff to the Manager.
    - This replaces fallback F1 and F2 for this run. The stop rule S1 to S5 of the F-008 handoff note of 2026-12-24 14:13 stays.
    - The marks are not changed a second time to make a run pass: then the cause is corrected, or the architect changes the design (the Manager's words).
  - **Given a run breaks for an outside reason** (sleep of the computer, Docker, power), Then it does not count and is repeated once if the time allows; it is written down.
  - **Time (S5, 6 hours in all):** 2 hours 12 minutes are used, 3 hours 48 minutes are left. The rehearsal takes at most 10 minutes and does not count; the run takes 2 hours; then 1 hour 38 minutes are left.
  - **Given the run has passed,** Then README (File storage, Complaints, release note), the comments in `application.yml`, ADR-017 (a dated remark) and the note of B-004 take **heap + 1,200 MB**, with the date and the highest value of the run. Until then they are not changed.
  - *Replaced on 2026-12-26: "Given a mark is missed, Then fallback F1 and F2 and the stop rule S1 to S5 of the F-008 handoff note of 2026-12-24 14:13 apply, and F-009 does not go to the tester before a run has passed. Given the figure that passes is higher than heap + 1,050 MB, Then README "File storage", ADR-017 (a dated remark) and the note of B-004 take the new figure."*

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-14 (new) | On an Android phone and the iPhone 13: raise a complaint with a photo taken by the camera and with one chosen from the gallery (on the iPhone a HEIC photo); the permission question appears and a refusal is explained; the photo arrives small and upright; "My complaints" and a complaint with comments are readable (long titles and Devanagari text wrap); a photo opens and can be enlarged; a handler assigns, answers and resolves on the phone; a tap on the push of a complaint opens it | US-2 to US-4, US-7 to US-10, US-14 |
Not passed until run (B-007). The Manager adds DC-14 to B-007. Real push stays with DC-10.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012): complaints, comments, notes, photos, ratings. |
| BR-2 | **Who raises:** an Active person with a current link to a flat as Owner, Tenant or Family member, for one of his current flats or for a common area. A committee person without a flat raises nothing; nobody raises a complaint for another person. [Q4] |
| BR-3 | **Handlers** are the Active Society Admins and Committee members. They see every complaint of the society and do every handler action. The Treasurer is not a handler. [Q2] |
| BR-4 | **Who sees a complaint:** handlers, and the raiser while he is Active and still linked (to that flat for a flat complaint, to any flat for a common-area complaint). Nobody else: no other person of the same flat, no other resident, no Treasurer. Checked at every request, for the complaint, each comment and each photo. [Q1, Q3] |
| BR-5 | **Two views:** the raiser gets the resident view, a handler the handler view. Internal notes, the assignee, "Work given to", target times, handler names and removal reasons are handler view only and are not in any answer the raiser gets. Residents read "Committee" instead of a handler's name. [Q7, Q10] |
| BR-6 | **Statuses:** Open → In progress → Resolved → Closed. Allowed steps: Open → In progress (handler); Open or In progress → Resolved (handler, resolution note); Resolved → In progress (raiser "not solved", at most 2 times per complaint, or handler "reopen"; both with a reason); Resolved → Closed (raiser confirms, or automatically after 7 times 24 hours); Open or In progress → Closed (raiser withdraws). Closed is final. A handler never closes and never withdraws. [Q6] |
| BR-7 | **Reasons:** resolution note 5 to 1,000 characters (shown to the raiser); "not solved" 5 to 500; handler reopen 5 to 200 (shown to the raiser); withdraw 0 to 200; taking something away 5 to 200 (handlers only). Checked on the server after the spaces are removed. |
| BR-8 | **Category** is one of a fixed list (BR-11). The raiser chooses it; a handler can correct it while the complaint is Open or In progress. [Q8] |
| BR-9 | **Texts:** title 3 to 120 characters, one line; description 10 to 2,000 with line breaks; place 0 to 80; comment and internal note 1 to 1,000 with line breaks; rating text 0 to 500. All plain text: no control or format characters, never shown as HTML, a web address is not a link. The raiser cannot change a text after sending. [Q24] |
| BR-10 | **Photos:** JPEG or PNG by content, **no PDF**; at most 5 MB each as sent; shrunk to at most 2,000 pixels on the web and on the phone before sending; within the server limits of ADR-017; stored without location or camera data; the file name is not kept. Up to 3 on a complaint, up to 2 on a comment or note, at most 15 per complaint in all. Residents and handlers upload. [Q13] |
| BR-11 | **Target times by category** (table below). "Answer by" in helpdesk hours (08:00 to 20:00 IST, every day); "Solve by" at 20:00 IST on the Nth day after the day of raising or reopening. No holiday calendar, no pause. The same for every society in F-009. [Q9, Q20] |
| BR-12 | **Assignment:** one assignee at a time, an Active Society Admin or Committee member; optional text "Work given to" (0 to 80, handlers only). An assignee who stops being a handler counts as no assignee. Staff get no login, no record and no message in F-009. [Q5] |
| BR-13 | **Automatic closing:** a complaint that has been Resolved for 7 times 24 hours without a reopening is closed within 1 hour. [Q6] |
| BR-14 | **Rating:** 1 to 5 stars and an optional text, by the raiser only, when he confirms or within 30 days after a confirmed or automatic closing; once, never changed; not for a withdrawn complaint. Seen by the raiser and by handlers. [Q14] |
| BR-15 | **Reminders** go to handlers only: "no answer yet" (once), "due tomorrow" (once, categories of 7 days or more), "past target" (once, assignee and Society Admins), and a weekly summary on Monday 10:00 IST. None about a Resolved or Closed complaint; none whose reason is gone. [Q11] |
| BR-16 | **Messages:** Inbox item and push, Normal, no e-mail, Category "Complaints". A message holds the number, the category and the kind of event, never a text, a name, a flat or a photo. Only people who may see the complaint get one, checked when the message is made and again when a waiting push is sent. The person who acted gets none. [Q12] |
| BR-17 | **Limits:** 5 new complaints per person in 24 hours; 10 complaints not closed per person; 20 comments and notes per person in an hour; 100 comments and notes per complaint; 15 photos per complaint; 60 upload tries per person in an hour and 20 unattached files (file store). [Q15] |
| BR-18 | **Taking away:** a handler can take away any photo and any text of a complaint with a reason; the author can take away his own photo while the complaint is not closed. What is taken away is really deleted (a photo within 24 hours, a text at once). [Q17] |
| BR-19 | **Audit rows:** complaint raised (category, flat or common area, number of photos), assigned, unassigned, "Work given to" changed (never its text), started, resolved, reopened (by whom: raiser or handler), category changed (old, new), confirmed, withdrawn, closed automatically, rated (never the stars or the text), comment added, internal note added (counts of photos only), text taken away (kind, reason), photo taken away (kind, reason), photos deleted after 12 months (number). Never a title, a description, a comment, a note or a file name. |
| BR-20 | **Kept how long:** complaints, comments, notes, history and ratings as long as the society uses HSP; photos until 12 months after the closing, then really deleted. [Q16] |
| BR-21 | Every change of a complaint is all or nothing and safe against a repeated request. Two actions on the same complaint never both win. |
| BR-22 | A complaint never changes money: no fine, no charge, no bill comes from it. |

**Table of BR-11: categories and target times** [Q8, Q9]
| Category | Answer by (helpdesk hours) | Solve by (days) |
|---|---|---|
| Water supply and plumbing | 4 | 2 |
| Electricity | 4 | 2 |
| Lift | 4 | 2 |
| Security and safety | 4 | 2 |
| Cleaning and garbage | 12 | 3 |
| Parking | 12 | 7 |
| Garden, clubhouse and common amenities | 12 | 7 |
| Noise and nuisance | 12 | 7 |
| Pest control | 12 | 7 |
| Building repairs and leakage | 12 | 15 |
| Other | 12 | 7 |

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Raise a complaint for an own current flat or a common area; upload photos for it | Only with a current flat link | Only with a current flat link | Only with a current flat link | Yes, with a current flat link | Yes, with a current flat link | Yes, with a current flat link |
| "My complaints"; open an own complaint in the resident view; comment on it; take away an own photo | As above | As above | As above | Yes (rule BR-4) | Yes (rule BR-4) | Yes (rule BR-4) |
| Confirm, "not solved", withdraw, rate an own complaint | As above | As above | As above | Yes | Yes | Yes |
| A complaint of another person of the same flat | Through the handler role only | No | Through the handler role only | No | No | No |
| List of all complaints, numbers, search; open any complaint in the handler view | Yes | No | Yes | No | No | No |
| Assign, unassign, "Work given to" | Yes | No | Yes | No | No | No |
| Start work, resolve, reopen as handler, change category | Yes | No | Yes | No | No | No |
| Comment on any complaint; internal notes; upload photos for them | Yes | No | Yes | No | No | No |
| Take away a text or any photo | Yes | No | Yes | No | No | No |
| Close a complaint, withdraw it, rate it for the raiser | No | No | No | No | No | No |
| Receive `COMPLAINT_RAISED`, `COMPLAINT_ASSIGNED`, `COMPLAINT_SLA_DUE` | Yes | No | Yes | No | No | No |
| Receive `COMPLAINT_OVERDUE_SUMMARY` | Yes | No | Only for complaints assigned to him | No | No | No |
| Receive `COMPLAINT_STATUS_CHANGED`, `COMPLAINT_COMMENT_ADDED` | As raiser, as assignee, or as handler of an Unassigned complaint | As raiser only | As raiser, as assignee, or as handler of an Unassigned complaint | As raiser | As raiser | As raiser |

A person with several roles has the union, as everywhere. A committee person with a current flat link has a resident role too (ADR-009), so he raises complaints through it. The table is fixed in F-009; B-006 (configurable permissions) can change it later.

## 5. Data (business view)
### 5.1 Complaint
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Number | System | Unique in the society, rising; shown as `C-1042` | Gaps are allowed (it is not a money document) |
| Category | Yes | BR-11 list | A handler can correct it |
| About | Yes | "My flat" or "Common area" | |
| Flat | For "My flat" | A flat the raiser has a current link to | Label shown as A-302 |
| Place | No, for "Common area" | 0 to 80 characters, one line | "B wing lift, 3rd floor" |
| Title | Yes | 3 to 120 characters, one line | "Water leaking from the ceiling" |
| Description | Yes | 10 to 2,000 characters, line breaks | Any language; HSP does not translate it |
| Photos | No | 0 to 3, BR-10 | |
| Status; how it was closed | System | Open, In progress, Resolved, Closed; Confirmed by the resident, Closed automatically, Withdrawn by the resident | |
| Raised by / at | System | | |
| Assignee; assigned by / at | No | An Active Society Admin or Committee member | Handler view only |
| Work given to | No | 0 to 80 characters | Handler view only |
| Answer by; first answer at | System | BR-11 | Handler view only |
| Solve by (per round); met or missed | System | BR-11 | Handler view only |
| Started by / at | System | | The raiser sees the time, not the name |
| Resolved by / at; resolution note (per round) | On resolving | Note 5 to 1,000 characters | Note shown to the raiser |
| Reopened by / at; reason; number of reopenings by the raiser | On reopening | Reason 5 to 500 (raiser) or 5 to 200 (handler) | |
| Closed at; withdraw reason | On closing | Reason 0 to 200 | |
| Rating: stars, text, time | No | 1 to 5; text 0 to 500 | Once |

### 5.2 Comment and internal note
The complaint, the kind (comment or internal note), the author, the time, the text (1 to 1,000 characters) and 0 to 2 photos. For a text that was taken away: that it was, when, by whom and the reason; not the text.

### 5.3 Photo
Kind (JPEG, PNG), size, what it belongs to (complaint, comment or note) and its position there, who uploaded it and when; if taken away: when, by whom, why. No name from the user, no location, no camera data.

### 5.4 History
One line per step of BR-19 with the person and the time, kept with the complaint.

## 6. Screens & flows
New screens continue after F-008 (S-50 to S-54). [Q18]

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-55 | My complaints | Residents with a flat | Web, mobile | US-4; "Raise a complaint" |
| S-56 | Raise a complaint | Residents with a flat | Web, mobile (camera and gallery) | Section 5.1, US-2, US-3 |
| S-57 | Complaint | The raiser (resident view); handlers (handler view) | Web, mobile | US-4, US-6 (AC-6.5), US-7 to US-12 |
| S-58 | All complaints | Handlers | Web, mobile (fewer filters) | US-6 |

- Web (admin): S-57 in the handler view with every action; S-58 with all filters and the numbers. Menu items: handlers see "All complaints", and "My complaints" too when they have a flat; a resident sees "My complaints" [Q31].
- Web (resident): S-55, S-56, S-57 in the resident view.
- Mobile, resident: S-55, S-56 with "Take a photo" and "Choose from gallery", S-57 with comment, photo, confirm, "not solved", withdraw, rate.
- Mobile, handler: S-58, S-57 with assign, "Start work", "Resolve", comment and internal note. **Web only:** change of category, taking away a text or another person's photo, the filters category, "About", days, rating and one handler; also "Reopen" (AC-8.4) and changing "Work given to" (AC-7.3), which the phone shows as text [Q32]. (The two menu names and this web-only list were reviewed and confirmed by the business analyst on 2026-12-26; reasons at Q31 and Q32.)

```
S-55 My complaints                                                   [Raise a complaint]
Show [Not closed v]   Search [ number or title ]
C-1042  Water leaking from the ceiling            Resolved      24-Dec-2026
        Water supply and plumbing · A-302         Last update 26-Dec-2026
C-1031  Lift stops between floors                 In progress   20-Dec-2026
        Lift · Common area (B wing lift)          Last update 21-Dec-2026

S-56 Raise a complaint
Category     [Water supply and plumbing v]
About        (o) My flat [A-302 v]    ( ) Common area   Place [                    ]
Title        [Water leaking from the ceiling                     ]
Description  [Water drips from the bathroom ceiling since morning. ]     52 / 2,000
Photos       [Add photo]   JPEG or PNG · up to 3 · 5 MB each         (phone: Take a photo / Choose from gallery)
             [photo 1 x] [photo 2 x]
Do not add photos of other people, of vehicle numbers or of documents unless the problem cannot be shown otherwise.
The Society Admin and the Committee members of Green Park CHS can read this complaint and see your name and flat. Other residents cannot.
For an emergency (fire, a person stuck in the lift, a smell of gas) call the security desk or the emergency numbers. HSP is not watched at night.
[Send]  [Back]

S-57 Complaint, resident view
C-1042 · Water supply and plumbing · A-302                               RESOLVED
Water leaking from the ceiling
Water drips from the bathroom ceiling since morning.
[photo 1] [photo 2]
24-Dec-2026 9:10 AM   Raised by you
24-Dec-2026 11:30 AM  Committee: work started
24-Dec-2026 11:32 AM  Committee: The plumber comes at 4 PM today.
26-Dec-2026 5:00 PM   Committee: marked as solved. "Pipe joint in A-402 replaced."
The committee marked this as solved on 26-Dec-2026. Is it solved? If you do not answer by 02-Jan-2027, it is closed automatically.
[Yes, it is solved]  [No, it is not solved]
Comment [                                   ] [Add photo] [Send]

S-57 Complaint, handler view (added parts)
Raised by Ramesh Kulkarni · A-302 · Owner
Assigned to Asha Patil  [Assign] [Unassign]      Work given to [Ramesh, plumber     ]
Answer by 24-Dec-2026 1:10 PM (met 11:30 AM)     Solve by 26-Dec-2026 8:00 PM (met)
[Start work] [Resolve] [Reopen] [Change category]                       (by status)
(o) Internal note: the resident cannot see this   ( ) Reply to the resident
[                                              ] [Add photo] [Save note]
INTERNAL NOTE  24-Dec-2026 11:25 AM  Asha Patil: Leak comes from A-402, owner informed by phone.
History: raised, assigned by Vijay Rao to Asha Patil, started by Asha Patil, resolved by Asha Patil ...

S-58 All complaints
Open 12 · In progress 7 · Resolved, waiting for the resident 4 · Past target 3 · Unassigned 5 · Average rating of the last 90 days: 4.2 (38 ratings)
Status [Not closed v] Category [All v] About [All v] Assigned [All v] [ ] Past target only  From [ ] To [ ]  Search [        ]
No.     Title                        Category         About     Raised by        Raised       Status       Assigned     Solve by             Comments  Rating
C-1042  Water leaking from the ...   Water, plumbing  A-302     Ramesh Kulkarni  24-Dec-2026  Resolved     Asha Patil   26-Dec-2026          3         —
C-1031  Lift stops between floors    Lift             Common    Sunita Rao       20-Dec-2026  In progress  Unassigned   22-Dec-2026 PAST TARGET  5     —
```

**Flows:** Raise: Complaints → Raise a complaint → fill → add photos → Send → complaint. Handle: message or All complaints → complaint → Assign to me → Start work → reply → Resolve with a note. Answer: message → complaint → "Yes, it is solved" → stars; or "No, it is not solved" with a reason. Follow up: All complaints → number "Past target" → complaint.

## 7. Notifications
Sent through F-010 (ADR-016), added with the recipe of F-010 design 2.3. A new Category "Complaints": shown to everybody, push On at the start, can be switched Off, not mandatory. All types: in-app inbox and push, Priority Normal, no e-mail. Texts hold the number, the category and the event only (AC-14.7).

| Event | Type | To whom | Message idea |
|---|---|---|---|
| Complaint raised | `COMPLAINT_RAISED` | Every handler except the raiser | "New complaint C-1042: Lift" |
| Assigned by somebody else | `COMPLAINT_ASSIGNED` | The new assignee | "Complaint C-1042 was assigned to you" |
| Start work, resolve, reopened by a handler, closed automatically | `COMPLAINT_STATUS_CHANGED` | The raiser | "Complaint C-1042 was marked as solved. Please confirm by 02-Jan-2027" |
| "Not solved" or withdrawn by the raiser | `COMPLAINT_STATUS_CHANGED` | The assignee, or every handler when Unassigned | "Complaint C-1042 was reopened by the resident" |
| Comment | `COMPLAINT_COMMENT_ADDED` | The other side (AC-14.5); at most one per complaint and direction in 10 minutes | "New comment on complaint C-1042" |
| No answer yet; due tomorrow; past target | `COMPLAINT_SLA_DUE` | The assignee or every handler; past target: assignee and Society Admins | "Complaint C-1042 (Lift) is past its target date" |
| Monday 10:00 IST, complaints past target exist | `COMPLAINT_OVERDUE_SUMMARY` | Society Admins; assignees for their own | "3 complaints are past their target date" |
| Confirmed, rated, category changed, internal note, something taken away, unassigned | — | — | None |

**Where this differs from the F-010 table (section 1a, row F-009):** (1) "assigned staff" as a recipient means the assigned **handler**; staff have no login (BR-12). (2) "free text Values (comments)": **no comment text is put into a message** (AC-14.7), so the Safe message text rule is needed for the category name only. (3) A sixth type, `COMPLAINT_OVERDUE_SUMMARY`, is added. (4) The example in F-010 `02-design.md` 2.3 gives `COMPLAINT_RAISED` an e-mail Channel and a flat Placeholder: F-009 sends no e-mail and names no flat. (5) "Not-before time" may be used for the reminders or not; the architect decides (D-4).

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | A tenant raises a complaint about a leak; the owner of the flat logs in | The owner sees nothing of it (AC-5.3) |
| E-2 | Husband and wife are both linked to A-302; he raises a complaint | She does not see it; she can raise her own. The committee may get two complaints about one problem and resolves one with a note that names the other [Q1] |
| E-3 | The raiser moves out while the complaint is In progress | He loses sight of it at once; the handlers see the mark and go on; when it is resolved it closes automatically after 7 days; no message goes to him (AC-5.5, AC-5.6, AC-9.5, AC-14.8) |
| E-4 | A new tenant moves into the flat | Sees none of the earlier complaints (AC-5.7) |
| E-5 | The raiser owns A-302 and rents B-101; the tenancy of B-101 ends | His complaints of B-101 are gone for him; those of A-302 and his common-area complaints stay (AC-5.5) |
| E-6 | A tenant becomes the owner of the same flat | Still linked to the flat: he keeps his complaints (AC-5.1) |
| E-7 | The assignee leaves the committee | The complaint counts as Unassigned; reminders and comments go to every handler (AC-7.5, AC-14.8) |
| E-8 | A society has one Society Admin and no Committee member, and he raises a complaint himself | He handles his own complaint; the history shows it [Q19] |
| E-9 | A handler types a remark about the resident into the box and presses the button without choosing | It is saved as an internal note; the resident sees nothing (AC-10.4) |
| E-10 | A resident uploads a PDF of a letter | Refused: photos only (AC-3.3). He can take a photo of the letter |
| E-11 | A photo taken on an iPhone (HEIC) | The phone app turns it into a JPEG before sending (AC-3.6). On the web a HEIC file is refused with the reason |
| E-12 | The upload of the second photo fails, the resident adds a third and presses "Send" | Nothing is sent; the failed photo is still in the list (AC-3.9, AC-1.12) |
| E-13 | Storage down | A complaint can be sent without photos; open complaints show their texts (AC-3.11) |
| E-14 | A resident sends 61 broken pictures in an hour | The 61st gets 429 before any decoding (AC-1.1) |
| E-15 | A photo shows a neighbour's face or car number | A handler takes it away; really deleted within 24 hours (AC-11.1). A copy somebody already saved cannot be taken back |
| E-16 | A description names a neighbour and accuses him | A handler takes the text away; the complaint and its history stay (AC-11.2) |
| E-17 | The resident does not answer a Resolved complaint | Closed automatically after 7 days; he can rate for 30 more days (AC-9.5, AC-12.1) |
| E-18 | The resident says "not solved" a third time | Not possible; he raises a new complaint and names the number (AC-9.3) |
| E-19 | Resident confirms and handler reopens at the same moment | One wins; the other reads "changed by someone else" (AC-9.9) |
| E-20 | A complaint is raised at 23:30 IST on 24 December | "Answer by" 25-Dec 12:00; "Solve by" counts from 24 December (AC-13.2, AC-13.3) |
| E-21 | A complaint is answered 5 minutes after "Answer by"; the reminder push was held | The reminder is not sent: its reason is gone (AC-13.12) |
| E-22 | 40 complaints are past target | Each sent one reminder at its own moment; on Monday one summary per person (AC-13.10, AC-13.11). Pushes above 10 an hour per person are skipped by F-010; the Inbox items exist |
| E-23 | A handler loses the role at 23:00; a push of 22:30 is held | Not sent at 07:00 (AC-14.9). The Inbox item he got at 22:30 stays and holds no private detail; "Open" says "no longer available" |
| E-24 | A complaint or photo of another society by id | Not found (AC-5.10) |
| E-25 | A sixth complaint within 24 hours | Refused with the next possible time (AC-15.1) |
| E-26 | A list is asked for with `page=2147483647` | 400, no server error, no stack trace (AC-1.6) |
| E-27 | The category was chosen wrongly | A handler corrects it; the targets follow (AC-8.5, AC-13.6) |
| E-28 | A complaint about a bill | Category "Other"; the handlers pass it to the Treasurer outside HSP, who does not see complaints [Q2, Q8] |
| E-29 | The title is written in Marathi and the handler's language is English | The message frame and the category are English; the title is not in any message (AC-14.7, AC-14.11) |
| E-30 | A photo of a complaint closed 12 months ago | Deleted; the place says so (AC-15.5) |

## 8a. Non-functional needs
| ID | Need |
|---|---|
| N-1 | **Size:** up to 2,000 flats and 6,000 residents per society, 50 handlers, 50,000 complaints per society, 100 comments and 15 photos per complaint. |
| N-2 | **Speed (CI machine):** raising within 3 s (AC-2.10); "My complaints" and one complaint with 100 comments within 3 s (AC-4.9); the committee's list, search and numbers with 50,000 complaints within 3 s (AC-6.9); Inbox items for 50 handlers within 1 minute (AC-14.13); one reminder run for 5,000 complaints not closed within 60 s (AC-13.13). |
| N-3 | **Availability:** US-1 is merged before the complaint upload address exists; the server passes the 120-minute load test with residents uploading (US-17); a storage that does not answer never blocks raising or reading a complaint without photos. |
| N-4 | **Security:** every address needs a login; the one rule of US-5 is decided on the server at every request, for the record and each photo; the resident view is made on the server; no file address works without a login; the content security policy is not widened; no text is read as HTML. |
| N-5 | **Privacy:** a complaint is seen by its raiser and the handlers only; no mobile number or e-mail on any complaint screen; no text, name or flat in a message or a log line; photos without location data, deleted 12 months after closing; a text or photo with another person's data can be really deleted. |
| N-6 | **Fair use:** the limits of BR-17 are enforced on the server and hold under requests at the same moment. |
| N-7 | **Languages and screens:** all fixed texts in English, Hindi and Marathi (drafts); web checked at 390 px and 1280 px with screenshots; Devanagari texts wrap. |
| N-8 | **Accessibility:** statuses and marks are words, not only colours; photos have a text such as "Photo 1 of the complaint"; the stars of a rating can be chosen with the keyboard and are read as "4 of 5"; forms follow the existing form pieces. |
| N-9 | **Time:** every day and hour rule is worked out in Asia/Kolkata and tested on a machine in UTC (lesson F-003/BUG-13). |
| N-10 | **Audit:** BR-19, without texts or file names. |
| N-11 | **Tests:** service-layer unit tests and one integration test per endpoint at least (CLAUDE.md 6); the matrix of AC-5.14; the browser flow of AC-16.10. |

## 9. Out of scope
- **Staff management:** staff and vendor records, logins for staff, attendance, a staff app, messages to staff, work orders (F-021, Phase 3). F-009 has the assignee among the committee and the text "Work given to" only.
- **Reports and exports:** complaint statistics by month, category or handler, charts, Excel or PDF export (F-012). F-009 gives the six numbers of AC-6.4 only.
- **Wider visibility:** a complaint shared with the household or the owner; a public list of common-area complaints; "me too" or votes on a complaint; merging duplicates [Q1, Q3].
- **A complaint raised by the committee for a resident** (phone call, paper register), or by the committee itself without a flat; anonymous complaints [Q4].
- **More statuses or fields:** "Rejected", "On hold" or "Waiting for the resident"; a priority field; sub-categories; own categories per society; a due date typed by a handler [Q8, Q20].
- **Settings:** target times, helpdesk hours, holidays, the 7 days of automatic closing or any limit as a setting of the society [Q9].
- **Escalation chains** beyond the reminders of US-13; reminders to the resident; showing target times to residents [Q10, Q11].
- **Other files:** PDF (blocked while B-065 is open), video, audio, HEIC as it is, files above 5 MB; drawing on a photo; a virus scan (B-065).
- **E-mail, SMS and WhatsApp** for complaints (B-045, F-025, B-001); Urgent messages; an emergency or SOS function (F-019).
- **Money:** a fine or charge from a complaint (F-006 keeps it out too); the cost of a repair (F-007 holds expenses).
- **Changing or deleting a complaint or a comment** by its author; a version history of texts; translation of texts.
- **A reply to a notice** as a complaint; links between complaints and notices, visitors or amenities.
- **Configurable permissions** (B-006); the Treasurer as a handler [Q2].
- The Phase 1 phase-end fix round items (B-048, B-049, B-050, B-055, B-057, B-059, B-062, B-067, B-069) and the product owner's open decisions B-052 and B-060.

## 10. Open questions (for product owner)
All have the default applied. **None is blocking, and none is without a safe default.** Look first at **Q1** (only the person who raised a complaint sees it, nobody else of the flat), **Q2** (Society Admin and Committee members read every complaint; the Treasurer none), **Q5** ("assign to staff" without staff management), **Q6** (who closes, automatic closing, reopening), **Q9** (target times) and **Q16** (photos deleted 12 months after closing).

| # | Question | Default applied | Reason | If you choose otherwise | Answer |
|---|---|---|---|---|---|
| **Q1** | **Who of a flat sees a complaint?** | Only the person who raised it. No other owner, no tenant or owner of the other side, no family member | A complaint can be private (a dispute at home, a tenant against the owner). The narrower rule cannot leak; a wider one can | "Shared with the raiser's own household" = about half a story and a wider test table; "the owner sees the tenant's flat complaints" = a business decision with the same cost | Default applied (product owner to review) |
| **Q2** | **Who handles complaints and reads all of them?** | Society Admin and Committee member, each sees every complaint with the raiser's name and flat. The Treasurer sees none | Plan section 2 gives complaints to the Committee member and money to the Treasurer; least access first. The raiser is told who can read (AC-2.1) | "Treasurer too" is one line of the permission table; "a Committee member sees only complaints assigned to him" = about one more story | Default applied (product owner to review) |
| Q3 | Can residents see the common-area complaints of others (to avoid duplicates)? | No. A common-area complaint is as private as a flat complaint | Texts and photos of residents are not checked; a public list would publish them | A public list with number, category and status only = about one story | Default applied (product owner to review) |
| Q4 | Who may raise a complaint? | Owner, Tenant and Family member with a current flat link, for an own flat or a common area. The committee raises none for others | Plan section 2 gives "raise complaints" to all three; a complaint needs a person who can follow it | "The committee records a complaint for a resident" = about one story | Default applied (product owner to review) |
| **Q5** | **"Assign to staff": staff management (F-021) is not built. What does assigning mean now?** | A complaint is assigned to one Society Admin or Committee member, who is responsible. The name of the worker can be written as a text "Work given to", seen by the committee only. Staff get no login and no message | It works with the people HSP knows today and puts no new kind of person into the system. **Later (F-021):** the text becomes a choice from the staff list, and staff with a login can get their own narrow view; that is a change request on F-009 then | "No text field" is smaller; "a simple staff list now" pulls part of F-021 forward (about two stories) | Default applied (product owner to review) |
| **Q6** | **Who closes a complaint, and can it be reopened?** | The committee only resolves. The resident closes by confirming; without an answer it closes by itself after 7 days. The resident can say "not solved" up to 2 times while it is Resolved, and withdraw while it is Open or In progress. Closed is final | The resident keeps the last word, and nothing stays open for ever. A limit stops endless back and forth | Other numbers (days, reopenings) are small; "the committee can close at once" = one line, but takes the resident's answer away | Default applied (product owner to review) |
| Q7 | Do residents see which committee person handles their complaint? | No: they read "Committee". Handlers see the names | As F-008 Q18: a name invites private pressure on one member | Showing the assignee's name = one line | Default applied (product owner to review) |
| Q8 | Which categories? | Fixed list of 11 (BR-11). No category for bills | The usual subjects of a society helpdesk; the Treasurer does not handle complaints (Q2) | Own categories per society = a new story; "Bills and payments" seen by the Treasurer = about one story | Default applied (product owner to review) |
| **Q9** | **Which target times?** | Table of BR-11: answer within 4 or 12 helpdesk hours (08:00 to 20:00, every day), solve within 2, 3, 7 or 15 days by category. Same for all societies, no holidays | Committees are volunteers; the times are aims for reminders, not promises, and are not shown to residents (Q10) | Other numbers before development are free; a settings screen per society = about one story | Default applied (product owner to review) |
| Q10 | Do residents see the target times? | No. Handlers only | A fixed time that a volunteer committee misses leads to disputes; the committee can state a date in a comment | Showing "Expected by <date>" = one line plus texts | Default applied (product owner to review) |
| Q11 | Who is reminded, and how often? | Handlers only: once when no answer came in time, once the day before (long categories), once when the target has passed (assignee and Society Admins), and one summary each Monday 10:00 | Few reminders are read, many are switched off | Daily summary, or other people, are small changes | Default applied (product owner to review) |
| Q12 | Which messages, on which channel? | Inbox and push, no e-mail. The text names the number, the category and the event, never a title, text, name or flat | A push is read on a locked phone by whoever holds it; one server sends at most 2,000 e-mails a day for all societies (B-045) | E-mail after B-045 = small; the title in the Inbox item only = small, but then an item kept by a person who moved out shows it | Default applied (product owner to review) |
| Q13 | Photos: how many, which kinds? | JPEG and PNG only, no PDF (B-065). 3 on a complaint, 2 on a comment, 15 per complaint; 5 MB each; made small first; no location data | The plan condition; small photos are enough to show a problem | More photos = numbers; PDF only after the virus scan (B-065) | Default applied (product owner to review) |
| Q14 | Rating: who, when, can it change, who sees it? | The raiser, 1 to 5 stars and an optional text, when confirming or within 30 days after closing; once, final; seen by the raiser and by the committee with the complaint. Not for withdrawn complaints | A rating that can be changed can be pressed for; the committee needs to know which complaint it is about | "Changeable", or "the committee sees only the average" = small | Default applied (product owner to review) |
| Q15 | Limits per person? | 5 new complaints in 24 hours; 10 not closed; 20 comments an hour; 100 comments and 15 photos per complaint | Far above honest use, far below what floods a committee | Other numbers are small; limits per flat = about half a story | Default applied (product owner to review) |
| **Q16** | **How long are complaints and photos kept?** | Texts, history and ratings as long as the society uses HSP. **Photos are really deleted 12 months after the complaint was closed** | Photos of residents can show people and homes; the record of the complaint is enough later | "Keep photos for ever" is simpler (one job less); another period is a number | Default applied (product owner to review) |
| Q17 | May the committee delete a resident's text or photo? | Yes, a handler can take away any photo or text with a reason; it is really deleted and the place says "Removed by the committee". The author can take back his own photo | Personal data of other people and abuse must be removable (lesson F-007 Q14) | "Photos only, never texts" is smaller | Default applied (product owner to review) |
| Q18 | Which screens on the phone? | Residents do everything on the phone, with the camera. Handlers list, open, assign, start, resolve, comment and note on the phone; category change, taking a text away and the larger filters are web only | Complaints are made where the problem is; committee members walk the building | "Handlers web only" saves about one story | Default applied (product owner to review). "Reopen" and "Work given to", which this list did not name: Q32 |
| Q19 | May a handler handle a complaint he raised himself? | Yes; the history shows who did what | A small society may have one admin only | "Not allowed when another handler exists" = about half a story | Default applied (product owner to review) |
| Q20 | Does a complaint have a priority? | No. The category sets the target times | One field less to argue about; residents would mark everything urgent | A priority set by the handler = about half a story | Default applied (product owner to review) |
| Q21 | What is chosen at the start in the handler's box: note or reply? | "Internal note" | A reply saved as a note harms nobody; a note sent to the resident cannot be taken back | "Reply" at the start = one line | Default applied (product owner to review) |
| Q22 | Hindi and Marathi texts and Templates? | The developer drafts them; used as written; native wording review with B-024 | Same as every feature so far | — | Default applied (product owner to review) |
| Q23 | How does a complaint number look? | `C-1042`: one rising number per society, gaps allowed | Short to say on the phone; it is not a money document | A number per year (`C-2026-0042`) = small | Default applied (product owner to review) |
| Q24 | May the resident change the complaint after sending? | No; he adds comments and can take back his own photos | The committee must answer what was written | "Change while Open" = about half a story | Default applied (product owner to review) |
| Q25 | (architect, design 0.5) Does an upload try count towards "60 an hour" when the server was busy or the person already has 20 unsent files? | Yes; only a try that is itself answered "too many" is not counted | A person who causes busy answers would never be limited otherwise | See design 0.5 | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q26 | (architect) After a resident moves out, do the Inbox items about his complaints stay in his inbox? | Yes; they hold only the number, the category and the event, and "Open" says "This is no longer available" | Hiding them needs a change inside the notification service | See design 0.5 | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q27 | (architect) Does a photo that was taken away still count towards "15 photos per complaint"? | No; the photos that are there count | A removed photo should not block the place for ever | See design 0.5 | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q28 | (architect) The server was down on Monday at 10:00. Is the weekly summary sent later? | Later on that Monday, yes; from Tuesday on, no | A "Monday" summary on Wednesday confuses | See design 0.5 | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q29 | (architect) How are "7 days", "30 days" and "12 months" counted? | 7 × 24 and 30 × 24 hours from the moment; 12 calendar months from the day of closing in India | One clear rule that a test can set a clock for | See design 0.5 | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q30 | (architect, design 0.7 A-2) Does the limit of 10 complaints that are not closed (AC-15.2) also count complaints the person can no longer see, because he left the flat they are about? | No. It counts his complaints that are not closed and that he may see now. The limit of 5 in 24 hours (AC-15.1) counts every complaint he raised | He can neither wait for, comment on nor withdraw a complaint he cannot see, and a refusal because of it would tell him that it is still not closed (AC-5.5, AC-5.12). More than 10 is possible only after the committee itself ended a flat link | "Count all of them" = one line; a person who moved inside the society can then be refused until the committee has resolved his old complaints | Default applied (product owner to review) (added by the architect 2026-12-25) |
| Q31 | (architect, design 0.8 A-9) What is the menu item called under which a resident finds his complaints? AC-4.1 said "Complaints", section 6 "My complaints" | "My complaints", for everybody, on web and phone. A handler has "All complaints" beside it | One screen has one name, and a handler who lives in the society has both items and must tell them apart. It changes no access | "Complaints" for people who are not handlers = one line and one text in three languages | Default applied, product owner to review (added by the architect 2026-12-25; **reviewed and confirmed by the business analyst 2026-12-26:** every other line of version 1 already said "My complaints", and the name tells a resident that the list holds his own complaints only, which fits Q1 and Q3. Not approved by the product owner) |
| Q32 | (architect, design 0.8 A-8) Can a handler use "Reopen" and change "Work given to" on the phone? Q18 names them in neither list | No, web only. The phone shows "Work given to" as text | The list of Q18 for the phone is read as complete, the narrower reading. Both are rare corrections; a "Resolve" by mistake can be taken back on the web, and the resident can answer "not solved" for 7 days | "Also on the phone" = two small panels, no server work (about half a day) | Default applied, product owner to review (added by the architect 2026-12-25; **reviewed and confirmed by the business analyst 2026-12-26** as the safe default: version 1 named neither step for the phone, so the question was really open; web only takes no right away (the same handler does both on the web, also in the browser of his phone), shows nothing to anybody new, and costs about half a day to widen later, while building both now would be scope nobody asked for. **What the product owner should know before deciding:** (1) a "Resolve" pressed by mistake on the phone can be taken back by the handler on the web only; if the resident answers "not solved" first, that uses one of his 2 answers (AC-9.3), which a handler's "Reopen" would not; (2) "Work given to" is likely to be wanted on the phone, because a committee member hands the work to the plumber while he walks the building. If one of the two is wanted, "Work given to" is the first to add. Not approved by the product owner) |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and the code. **No complaint code exists**: no class, table, permission, Category, audit action or screen (the word appears only in comments and in the architecture example `com.hsp.complaint`).

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Store, read, attach, delete photos | `FileStorageService`, `FilePolicy`, `OwnerRef`, `FilePurgeJob` (ADR-017); examples `ExpenseFiles`, `NoticeFiles` | Reuse as-is with an own policy (JPEG and PNG only) and owner types | BR-10; the complaint feature brings its endpoints and the "may read" rule of US-5 |
| Hourly upload limit | Inside `FileStorageService.upload` | **Extend once** (B-063: count tries before decoding, shared by servers) | AC-1.1 to AC-1.4 |
| Read an upload | `UploadBytes.read` and its build rule | Reuse as-is | AC-1.18 |
| Page parameters | `PageQuery`, `PageQueryArgumentResolver` | **Extend once** (B-054) | AC-1.6 to AC-1.8 |
| Start check | `MallocArenaCheck`, `StartupSettingsGuard` | **Extend** (B-066: refuse) | AC-1.9 to AC-1.11 |
| Photos in a web form | `useFileUploads`, `FileUploadList`, `shrinkImage`, `FileUpload multiple`, `FileLimits`, `fileChoiceProblem`, `acceptOf` | **Extend once** (B-068), then reuse with limits for pictures only | AC-1.12 to AC-1.14, AC-3.1 to AC-3.4, AC-3.9 |
| Show a stored photo | `StoredFile`, web `AuthImage`, `useFilePicture`; mobile `AuthImage`, `DownloadButton` | Reuse as-is | AC-4.3, AC-3.14 |
| Take or choose a photo on the phone, shrink it | **None** (no camera, gallery or picture library in `mobile/package.json`) | **Create new (generic)**: one phone piece "photo in a form", the twin of `useFileUploads`, for F-011 and later features too | AC-3.5 to AC-3.7, AC-3.15; D-2 |
| Send a file as a download | `FileResponses.attachment` | Reuse as-is | AC-3.14 |
| Messages | `NotificationService.request` / `requestAll`, `NotificationTypeDefinition`, `NotificationCategory`, `RecipientRule.societyRoles` / `persons`, `NotificationAudience`, `NotificationSourceAccess`, `notificationTarget`; examples `NoticeNotificationTypes`, `ExpenseNotificationAudience` (role minus the actor) | Extend: six types, one Category, Source kinds | US-14 |
| Waiting pushes | `NotificationSourceGate`, `SourceChecks`, `LinkChecks` | **Not enough as it is**: the gate asks per Source, AC-14.9 needs an answer per person (section 13, trap 2) | AC-13.12, AC-14.9; D-3 |
| Mark Inbox items read on opening | `NotificationReadState.markRead` | Reuse as-is | AC-4.8 |
| Scheduled work per society | Pattern of `DuesReminderJob`, `BillingAutoRunJob`, `FilePurgeJob` (narrow function for the societies, one failing society never stops the next); `NotificationRequest` not-before time | Reuse the pattern | AC-9.5, AC-13.8 to AC-13.13, AC-15.5; D-4 |
| Who is a current resident of which flat | `FlatRecipients`, `ResidenceLookup`, `MyFlatService`, `Role.COMMITTEE` | Reuse; batch reads by the one-table pattern of F-010 BUG-7 | BR-2, BR-4 |
| One visibility rule | Pattern of `NoticeVisibility`, `BillingVisibility` | Reuse the pattern (a new class of the complaint module) | AC-5.13 |
| Lists | `ListPage` (`renderRows`), `DataTable` (`stackOnSmall`), `FilterBar`, `SelectFilter`, `SearchFilter`, `DateFilter`, `useListState`; mobile `ListScreen`, `ChoiceFilter` | Reuse as-is | S-55, S-58 |
| Search | `SearchText.contains` | Reuse as-is | AC-4.2, AC-6.3 |
| Text rules and lengths | `@SafeText` (`allowLineBreaks`), `TextRules.strip` / `.length`, `stripSpaces`, `textLength`; showing text as text: `NoticeText` | Reuse; make `NoticeText` a shared piece instead of copying it | BR-9, AC-2.5 |
| Details and forms | `DetailsList`, `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `FormAlert`, `ConfirmDialog`, `TickField`; mobile `ChoiceField`, `useSimpleForm`, `confirmAction` | Reuse as-is | S-56, S-57 |
| An action with a reason | `CancelBillsDialog` (`reasonSchema`, `reasonLabel`, `onOpen`); mobile `ExpenseDecisionSection` | Reuse | Resolve, reopen, withdraw, take away |
| Same form saved once | `RequestKeys`, `newRequestKey()` | Reuse as-is | AC-2.6, AC-8.9, AC-10.9 |
| Limits and steps under two actions at once | `AdvisoryLock`; pattern of `NoticeLock`, `ExpenseLock`; version check `requireVersion` | Reuse the pattern | AC-8.7, AC-15.1 |
| A rising number per society | `NumberSeries` (billing, gapless, needs the billing lock) | **Do not reuse**: complaints must not take the billing lock (AC-16.9); gaps are allowed | AC-2.2; D-9 |
| Numbers for the committee and F-012 | Pattern of `ExpenseFigures` | Create new in the same shape (one place that counts complaints) | AC-6.4; C-6 |
| Size of requests and lists | `RequestBodyLimit`, `RequestListGuard`, `@NoNullElements` | Reuse as-is | AC-15.4, AC-16.5 |
| Audit | `AuditLog`, `AuditAction` | Extend (new actions) | BR-19 |
| Permissions, matrix test, menu | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT` (`prepare`), `RequirePermission`, `MENU`, `visibleMenu` (`requiresFlat`) | Extend | Section 4a |
| Caller still allowed | `CallerCheck.requireStillAllowed` | Reuse as-is | AC-8.8 |
| Dates and times | `BusinessTime` (`ASIA_KOLKATA`, `today`), `formatDate`, `formatDateTime`, `MutableClock`, `TimeTravelSupport` | Reuse as-is | US-13, AC-9.6 |
| Isolation | `RlsInventoryIT`, `RlsFixture`, ADR-012 recipe | Extend | AC-16.1, AC-5.10 |
| Test data and files | `NoticeApiSupport` (flats and links by SQL, `together`), `NoticeTimingIT.residents` (6,000 residents), `TestPhotos`, `TestStorage`, `FaultyObjectStore` | Reuse; a complaint twin of the support class | AC-5.14, N-2 |
| Browser test helpers | `logIn`, `checkScreen`, `picture`, `shot` | Reuse as-is | AC-16.10, AC-4.7 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| **Resident raises a complaint** | US-2; BR-2; Q4 |
| **Category** | AC-2.4, AC-8.5; BR-8, BR-11; Q8 |
| **Photo** | US-3, AC-10.2; BR-10; Q13 |
| **Flat or common area** | AC-2.3, AC-2.7; section 5.1 |
| **Status flow Open → In progress → Resolved → Closed** | US-8, US-9; BR-6, BR-13; Q6 |
| **Comments** | US-10; Q21 |
| **Assign to staff** | US-7; BR-12; Q5 |
| **Resident rating** | US-12; BR-14; Q14 |
| **SLA reminders** | US-13; BR-11, BR-15; Q9, Q10, Q11 |
| 1. Carry-over first, in order: **B-063** | AC-1.1 to AC-1.5, AC-1.17, AC-1.20 |
| … **B-054** | AC-1.6 to AC-1.8, AC-16.8 |
| … **B-066** | AC-1.9 to AC-1.11 |
| … **B-068** | AC-1.12 to AC-1.14, AC-3.9 |
| … **B-070** | AC-1.15, AC-1.16, AC-17.4 |
| … all before an upload address for residents exists (entry condition 2) | AC-1.17 |
| Every upload through `UploadBytes.read` (entry condition 3) | AC-1.18 |
| 2. Who sees what: roles, people of a flat, owner against tenant, family | US-5 (AC-5.1, AC-5.3), BR-4; Q1 |
| … common-area against flat complaints | AC-5.1, AC-5.4; Q3 |
| … people who move out or in while a complaint is open | AC-5.5 to AC-5.7, E-3 to E-6 |
| … Treasurer, assigned staff, other society | AC-5.8, AC-7.3, AC-7.5, AC-5.10; Q2, Q5 |
| … internal committee remarks against comments the resident sees | AC-10.3, AC-10.4, AC-4.4, BR-5; Q21 |
| 3. Status flow: who does each step, reopening and its limits, cancelling, closing, reasons, races | US-8, US-9, BR-6, BR-7, AC-8.7, AC-9.9 |
| 4. "Assign to staff" without staff management, and how it changes later | US-7, BR-12; Q5 |
| 5. SLA: targets, clock and calendar in Asia/Kolkata, who is reminded, how often, what stops the clock, scheduler and `NotificationService` | US-13, BR-11, BR-15; section 11; D-4 |
| 6. Messages: event, recipient, channel, quiet hours, no private detail in a push | US-14, section 7, BR-16; Q12 |
| … B-064: a held push to someone no longer allowed to see it | AC-14.9, AC-13.12; D-3 |
| 7. Photos: JPEG and PNG only, no PDF (entry condition 4) | AC-3.2, AC-3.3, BR-10 |
| … number and size; residents upload for the first time | AC-3.1, AC-3.13, AC-10.2; US-1, US-17 |
| … photo taken or chosen on the phone and shrunk there first (entry condition 6) | AC-3.5 to AC-3.7, AC-3.15; D-2 |
| … location data removed | AC-3.8 |
| 8. Rating: who, when, once or changeable, who sees it | US-12; Q14 |
| 9. Limits against misuse per person or flat | US-15, BR-17, AC-10.8; Q15 |
| … personal data of others in text and photos | US-11, AC-15.6, AC-6.6; Q17 |
| … retention | AC-15.5, BR-20; Q16 |
| 10. Web and phone scope per role | Section 6; Q18 |
| … en, hi, mr (drafts) | AC-16.6, AC-14.11; Q22 |
| … lists, filters, search and numbers for the committee | US-6 |
| 11. Load test: 120 minutes, three addresses, residents, marks, before the tester (entry condition 5) | US-17 |
| Entry condition 1: the F-008 pull request is merged | Met: branch made from `61cd22c`, the merge of pull request #26 |
| Permission table per role | Section 4a |
| Non-functional targets (up to 6,000 residents) | Section 8a |
| Reuse check | Section 11 |
| Where the F-010 table or an older requirement disagrees | Section 7 (last paragraph), section 13 "Differences" |
| Security, isolation (CLAUDE.md rules 2, 8) | US-5, US-16 |

## 13. Notes for the architect
**Size:** 17 stories, 175 ACs. Suggested slices: **0** carry-over (US-1); **1** complaints on the server without photos and messages (US-2, US-4 to US-12, US-15, US-16); **2** photos (US-3, the parts of US-10 and US-11 with photos) with the phone piece; **3** targets, reminders and messages (US-13, US-14); **4** web and phone screens; **5** the load test (US-17) and the browser flow. Work that adds no upload address may be built while US-1 is in CI, but the order of AC-1.17 holds for the first upload address. Please estimate per slice.

**Constraints**
| ID | Constraint |
|---|---|
| C-1 | The rule "who may see this complaint, and in which view" (BR-4, BR-5) lives in **one** place and is used by both lists, the search, the numbers, the details, comments, every photo, "Open" from the Inbox, the recipients of every message and the check before a waiting push is sent. |
| C-2 | The resident view is built on the server as its own answer. A handler-only field must be impossible to send to a raiser by forgetting to hide it (AC-4.4). |
| C-3 | No storage code in the complaint feature: a policy (JPEG and PNG only), owner types, the endpoints and the "may read" rule (ADR-017 consequence 1). Every upload through `UploadBytes.read`. |
| C-4 | F-010 decides quiet hours, switches and the push limit. F-009 names types and recipients only; no Urgent type. |
| C-5 | No text of a complaint is ever given to anything that reads HTML, on web or phone, and none goes into a message or a log line. |
| C-6 | One place counts complaints (as `ExpenseFigures`): the numbers of AC-6.4 now, the complaint statistics of F-012 later. No permission check inside; the caller decides. |
| C-7 | Complaints never use billing, expenses or notices, or their locks (AC-16.9). |
| C-8 | Target times and categories are data in one place, not constants spread through the code (AC-13.14), so that a later setting per society needs no change of the rules. |
| C-9 | No `@NotNull` on list elements in a new request; size first (B-051). |
| C-10 | Check every refinement against the security section before handing off (plan section 6, 2026-12-21); test every resident AC for each kind of person with a different rule (AC-5.14). |
| C-11 | A new library for the phone (camera, gallery, picture work) is a stack addition: name it in the ADR-017 amendment and tell the Manager (golden rule 7). |

**Design questions**
| ID | Question |
|---|---|
| D-1 | B-063: where upload tries are counted so that the count holds with two servers and costs nothing before the decoding (AC-1.1 to AC-1.3); whether a try is counted before or after the cheap checks. |
| D-2 | **The phone photo (entry condition 6, AC-3.15):** which library takes and chooses a photo and which shrinks and turns it into JPEG (HEIC on the iPhone); whether it works in Expo Go and in a development build; where the temporary copy lives and how it is deleted; how the result goes through `multipart` of `packages/shared`. ADR-017 amendment. |
| D-3 | **B-064 (AC-14.9, AC-13.12):** whether the Source gate of F-010 asks per person (ADR-016 amendment), or the complaint feature answers through another hook; and how "the reason of a reminder is gone" is asked at the moment of sending. What it costs per claimed batch. |
| D-4 | Reminders and automatic closing: a job per society in the pattern of `DuesReminderJob`, or requests with a not-before time that the gate drops when they are no longer due, or both; how "once" holds with two servers and after a restart (AC-13.12, AC-13.13, AC-9.10). |
| D-5 | Recipients "every handler except the actor" and "the assignee, or every handler when there is none", worked out at processing time (`societyRoles` plus a `NotificationAudience`, as F-008 did), without a new rule kind if possible. |
| D-6 | Whether the Category "Complaints" is relation-bound (F-010 R-6a), so that Inbox items of a flat complaint are hidden when the link ends; it must not hide items of handlers or of common-area complaints (AC-14.10). |
| D-7 | "At most one comment message per complaint and direction in 10 minutes" through the request key (AC-14.5). |
| D-8 | The steps of BR-6 as one pure policy with every cell tested (as `ExpenseStatusPolicy`), and what the first statement of every complaint write locks (AC-8.7, AC-9.9, AC-15.1). |
| D-9 | The complaint number: rising per society without the billing lock; what happens under two raisings at the same moment. |
| D-10 | Target times in Asia/Kolkata: helpdesk hours and "20:00 on the Nth day" as one small pure piece with the examples of AC-13.2 and AC-13.3 as tests. |
| D-11 | Taking a text away (AC-11.2): the text column is emptied for real; what the history and the audit keep; how the search stops finding it. |
| D-12 | Photos deleted 12 months after closing (AC-15.5): through `FileStorageService` (status `REMOVED`, then `FilePurgeJob`), found by which job. |
| D-13 | Permissions (at least: raise and follow own complaints, manage complaints) and how B-006 can change them later; the upload address must accept both (AC-3.13). |
| D-14 | The committee's list with 50,000 complaints and the search over title and description within 3 seconds (AC-6.9): which indexes. |
| D-15 | The load test tool: how many resident accounts it needs so that at most 1 % of the answers are 429 (AC-17.4), and how it logs in as residents. |

**Traps found in the code and settings**
1. `Role` has six values; there is no staff role, no staff table and no vendor record. F-021 is Phase 3.
2. `NotificationSourceGate` answers "is this Source closed", once per claimed batch and kind, not "may this person still see it". F-008 accepted that gap for notices (B-064); for complaints it is not acceptable (AC-14.9).
3. `RecipientRule` is sealed with `Persons`, `FlatResidents`, `SocietyRoles`. "The raiser" is `persons`; "every handler" is `societyRoles(SOCIETY_ADMIN, COMMITTEE_MEMBER)`; neither knows about the visibility rule, so the audience must apply it.
4. The Committee member has no `PEOPLE_VIEW_MOBILE`. A complaint screen must not become a second way to a resident's number (AC-6.6).
5. `mobile/package.json` has no camera, gallery, document or picture library. `saveOrShareFile` and the cache clean-up of B-041 were never tried on a device.
6. The upload limit of 60 an hour lives inside `FileStorageService.upload` and counts rows that exist; B-063 must move the count before the picture work.
7. `NumberSeries` is billing code behind the billing lock; do not use it for complaint numbers.
8. People from before the flat links can hold a resident role without a link (F-003 US-10): BR-2 and BR-4 ask for the link, not the role (AC-2.8).
9. F-010 cannot change or take back an Inbox item. That is why no message holds a private detail (AC-14.7).
10. `MutableClock` was UTC-only once (F-003/BUG-13); the day rules of US-13 need tests at 23:30 and 00:10 IST.
11. A phone photo straight from the camera can be above the server limits of ADR-017 amendment A (a 4:4:4 picture above 25 megapixels is refused): the phone must shrink first, always (AC-3.6).
12. The `FilePolicy` of expenses and notices allows PDF (`DOCUMENT_FILE_LIMITS`); complaints need an own policy and own front-end limits without PDF, on the server and in both apps (AC-3.3).

**Differences to older documents (for the Manager to note)**
| Where | It says | F-009 says |
|---|---|---|
| F-010 `01-requirements.md` 1a, row F-009 | Recipients "Committee, assigned staff, the resident who raised it" | Handlers (Society Admin, Committee member; not the Treasurer), the assigned handler, the raiser. Staff get nothing |
| Same row | "free text Values (comments) through the Safe message text rule" | No free text in any message |
| Same row | Five types | Six: `COMPLAINT_OVERDUE_SUMMARY` added |
| F-010 `02-design.md` 2.3 (example) | `COMPLAINT_RAISED` with e-mail and Placeholders flat, category, number | Inbox and push only; number and category only |
| F-008 `02-design.md` 2.2 | The Source gate is enough for "F-009 complaint closed" | A per-person check is required (AC-14.9) |
| `.claude/agents/architect.md` | "complaint categories as data, not enums" | A fixed list in F-009, kept as data in one place (C-8); no screen to change it |
| ADR-017 rule 8 | 60 uploads an hour per uploader | 60 tries an hour, refused ones included (B-063); needs a dated remark |
| Plan section 2, Treasurer | "billing, payments, expenses" | Consistent: the Treasurer sees no complaint of others |

**Riskiest parts:** (1) the visibility rule and the two views (US-5, AC-4.4): a mistake shows a private complaint to the other people of the flat, or an internal note to the resident; (2) residents uploading for the first time (US-1, US-3, US-17): B-063 and the memory of the server; (3) the phone photo, a new library that cannot be tried on a device now (AC-3.5 to AC-3.7, DC-14); (4) the held push per person (AC-14.9), which needs a change inside F-010; (5) the time rules in Asia/Kolkata and reminders that must be sent once and only while their reason holds (US-13); (6) taking texts away for real while the history stays honest (US-11).

*Note of 2026-12-26: the block below is the one of version 1 (business analyst → architect, 2026-12-25) and is kept as it was. The block that holds now is at the end of the newest note in `HANDOFF.md` (business analyst → developer, 2026-12-26).*

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-009 Complaints / helpdesk, folder `docs/features/F-009-complaints/` |
| **Branch** | `feature/F-009-complaints` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (17 stories, 175 ACs), status Requirements done, no blocking question. The files are written but not committed: the coordinator commits and pushes them first |
| **Command** | `/next-step F-009` |
| **Waiting on you** | Nothing blocks. Q1 to Q24 have their defaults applied for your review (section 10); look first at Q1 (only the raiser sees a complaint), Q2 (who handles and reads all), Q5 (assign to staff), Q6 (closing and reopening), Q9 (target times), Q16 (photos deleted after 12 months). None is approved |

**Copy-paste prompt:**
> Use the **architect** agent for **F-009 Complaints / helpdesk** (`docs/features/F-009-complaints/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-009-complaints/01-requirements.md` (all; sections 4, 4a, 7, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (row F-009 with its six entry conditions; backlog B-054, B-063 to B-070, B-004, B-007; Phase 1 phase-end checks) → `docs/decisions/ADR-017-file-storage.md`, `ADR-016-notification-service.md`, `ADR-012`, `ADR-007` → F-008 `02-design.md` (sections 2.2, 5.2, 6.1), `06-manager-review.md` (4.1 to 4.4) and `HANDOFF.md` (note of 2026-12-24 14:13: marks, fallback, stop rule) → F-010 `02-design.md` (2.3, R-6a) → `docs/FEATURE_REGISTRY.md` → the latest note in `docs/features/F-009-complaints/HANDOFF.md` (business-analyst → architect, 2026-12-25).
> 2. Work on branch `feature/F-009-complaints` (`git switch feature/F-009-complaints`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, is committed, and the plan status of F-009 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-009 on the applied defaults Q1 to Q24 → deliver `02-design.md`, the dated ADR-017 amendment (phone photo, upload tries, refuse to start) and, if the held push needs it, an ADR-016 amendment, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-17 (175 ACs) with an AC → task → test table; US-1 (B-063, B-054, B-066, B-068, B-070, in this order) as the first developer tasks, before any task that adds an upload address for complaints; the 120-minute load test (US-17) as a task before the handoff to the tester; design questions D-1 to D-15, constraints C-1 to C-11 and the twelve traps of section 13. Reuse: `FileStorageService`, `UploadBytes.read`, `useFileUploads`, `StoredFile`, `AuthImage`, `NotificationService`, `NotificationSourceGate`, `ListPage`, `ListScreen`, `SearchText`, `RequestKeys`, `AuditLog`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: one visibility rule with two views, made on the server (only the raiser and the handlers see a complaint; nobody else of the flat); residents upload JPEG and PNG only, never PDF; the phone has no photo library yet and must shrink before sending; a waiting push is checked per person; no text, name or flat in any message; staff do not exist (F-021), the assignee is a committee person; do not use `NumberSeries` or the billing lock.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
