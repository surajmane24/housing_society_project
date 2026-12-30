# F-025 Login codes by e-mail: Requirements
**Author:** business-analyst · **Date:** 2026-12-27 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (the four decisions of 2026-12-26; row F-025 with its 12 entry conditions; row F-026; Phase 1 phase-end checks; backlog B-004, B-010, B-014, B-017, B-045, B-081, B-086; risks of 2026-12-26), `docs/FEATURE_REGISTRY.md`, ADR-006 (login sessions), ADR-016 (notification service), the requirements of F-002 (login, invite, profile) and of F-012 (model for the form), the latest note in the F-012 `HANDOFF.md` (manager, 2026-12-27 00:10), and the code named in section 13 (login, invite, import, profile, the operator's `setup` command, the e-mail sender and the two start-up guards).

**Decided by the product owner on 2026-12-26 ("defaults OK, start", to exactly these four points). Nothing else in this document is decided by him.**
1. People still type their mobile number, and the login code goes to their registered e-mail address. SMS is added later.
2. An e-mail address is required for new people.
3. F-011 Advertisements moves to Phase 2.
4. Order: F-012 first, then F-025 with e-mail codes. SMS with the DLT registration is F-026.

**Standing decisions that apply here**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For this run (2026-12-27):** run without stopping; for each business question the recommended default is used and recorded as **"Default applied, product owner to review"**. **No default is approved.** Because this feature is the key to every account, the more secure default was taken wherever convenience and safety conflict, and section 10 says what each one costs. Rules marked **[Qn]** rest on question Qn of section 10; the product owner can still change them, at the latest before the developer starts the story concerned. **No question is blocking: every question has a safe default.**
- A real mail provider and a sender domain do not exist yet. Everything here must be buildable and testable with a test mail server. What can only be checked with a real provider is a named open check (section 3b) and is **never reported as passed**.
- The repository is public: this document holds no personal data and no secret. All names and addresses are made up (`example.in`).

## 0. Scope in one view
| Part | Stories |
|---|---|
| Carry-over, first developer tasks, in this order: B-081, then B-086 | US-1 |
| Mail limits (B-045): logins can never be stopped by bills | US-2 |
| The login code goes to the registered e-mail address | US-3 |
| The answer reveals nothing | US-4 |
| An address that is not confirmed; the first login confirms it | US-5 |
| An address is required wherever a new person is made | US-6 |
| People without an address; nobody is locked out | US-7 |
| I change my own address, without a takeover | US-8 |
| The Society Admin sets or corrects an address | US-9 |
| The operator: `setup` with an address, `change-email`, `renew-invite` (B-010) | US-10 |
| Two people share an address | US-11 |
| Limits against misuse: review of E-10, B-014, B-017 | US-12 |
| The start-up guard asks for real e-mail delivery | US-13 |
| A code is never readable; what the records hold | US-14 |
| Screens and texts in three languages, web and phone | US-15 |
| Proven with a test mail server; open checks with a real provider | US-16 |

**What changes in one sentence:** the mobile number stays the name a person types, and **the mailbox becomes the key to the account**. Until SMS exists (F-026) nothing proves that a person holds the number. Whoever can read the mailbox, or can change the address in HSP, can log in as that person. Every rule below follows from this.

**What happens today (read from the code, section 13)**
| Point | Today |
|---|---|
| Where a code goes | Only to the local mail catcher, to a made-up address built from the number. No real mailbox, no SMS |
| A real server | Cannot start: the start-up guard refuses a strict start without a sender "that reaches real phones", and none exists. So no real person has ever logged in, and all people in any database are test or demonstration data |
| `person.email` | Optional, not unique. Set only by the Excel import (optional column) and by the person's own profile |
| Invite form, flat screens, "Add family member", `setup` command | Have no address field |
| Own profile | A logged-in person replaces his address without any check; the audit row says only "profile"; the confirmation is cleared |
| Other people's addresses | Nobody can see or set them, not even the Society Admin |
| Confirming an address | A 6-digit code by mail, 15 minutes, 5 tries, 3 an hour; needs a login |
| Daily mail cap | One counter for the whole installation (2,000), shared by bills, reminders and account mails. Over it, a mail is skipped, not sent later |
| Queue of codes | 200 places; when it is full a code is dropped without a log line |
| Mail text | English only |

## 1. Goal & business value
Real people can log in. They type their mobile number as before and receive the 6-digit code in the mailbox registered for them. No SMS contract and no DLT registration is needed for the first real society.
Business value: this removes the last technical stop before a real society can use HSP. It must do so without opening a new way to take over an account, without locking anybody out (first of all the only Society Admin), and without letting a bill run stop the logins of the day.

## 2. Roles affected
| Role | In F-025 |
|---|---|
| Everyone who logs in | Receives the code by e-mail; proves a new address before it replaces the old one |
| Society Admin | Types an address for every new person; sets or corrects the address of a person of his society; sees who has no address |
| Treasurer, Committee member | See whether a person has an address, never the address itself |
| Resident – Owner, Resident – Tenant (household head) | Type an address when they add a family member |
| Family member | As everyone |
| Platform operator (not an app role) | `setup` with the admin's address; `change-email`; `renew-invite`; `mail-check` |
| Super Admin, Security guard | Not used yet |

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says otherwise. "Test mail server" means the local mail catcher or the test stand-in for a mail server. Limits and times come from settings; the figures here are the defaults.

### US-1 Carry-over: a message given up at once (B-081), CI downloads (B-086)
As the product owner I want the two carried-over faults repaired before any login code depends on the same code, so that a login code is not lost by a known fault and CI is not red without a cause.

First developer tasks, **in this order, each its own commit, before any F-025 code.**
- **AC-1.1** (B-081) Given a message is being sent, When another thread looks at it at any moment, Then the waiting time is counted from the real start of the sending, never from zero (the start time is set before the state "started").
- **AC-1.2** (B-081) Given a test that forces the two steps into the faulty order, When it runs against the old code, Then it is red; against the repaired code it is green. Both results are recorded in the developer's notes.
- **AC-1.3** (B-081) Given no provider is slow, When a message is sent, Then it is never marked "no answer from the provider in time" before the waiting limit (30 seconds) has passed. `NoticeTimingIT` and `EmailNoDoubleSendIT.connectionRefusedIsRetriedLater` each run 20 times in a row without this failure; the count is recorded. (A chance fault cannot be proven absent by repetition; AC-1.2 is the proof, AC-1.3 the watch.)
- **AC-1.4** (B-086) Given a change of `pom.xml`, When CI runs, Then each job starts from the last Maven cache instead of an empty one, and the log of that run shows the restored cache.
- **AC-1.5** (B-086) Given the `e2e` job, When it runs, Then it uses the same download step as the other jobs. A run after a `pom.xml` change shows no answer 429 from the download server; if one still appears it is reported as it is.
- **AC-1.6** Given the two commits, When the first F-025 commit is made, Then both are already pushed, in the order B-081 then B-086, with CI green in all four jobs. Product behaviour is unchanged except for the repair of B-081.

### US-2 Mail limits: logins have their own share (B-045)
As the product owner I want login codes, other account mails and all other mails to have separate daily limits, so that a bill run can never stop logins and nobody can use up the mails of others.

Built **before the first login code can go to a real mail host** (entry condition 1).
- **AC-2.1** Given the mails HSP sends, When they are counted, Then each belongs to exactly one of three classes with its own counter and its own daily limit: **Login codes** (1,000), **Other account mails** (confirmation codes, messages about a changed address, the test message; 200), **All other mails** (bills, receipts, reminders, notices, complaints; 2,000, as today). **[Q7]**
- **AC-2.2** Given "All other mails" has reached its limit (for example after a bill run), When a person asks for a login code, Then the code mail is sent.
- **AC-2.3** Given "Other account mails" has reached its limit, When bills are sent or a login code is asked for, Then those mails are sent.
- **AC-2.4** Given "Login codes" has reached its limit, When a person asks for a code, Then no mail is sent, the person sees the same answer as always (US-4), and bills and reminders go on. One log line at 80 % of the limit and one when it is reached, per day, without a number or an address.
- **AC-2.5** Given one target address, When confirmation codes are asked for it, whoever asks, Then at most 3 an hour are mailed to it in the whole installation. When login codes are asked for it, Then at most 10 an hour are mailed to it (US-11: up to four people may share it). Over the limit nothing is sent. The address is counted by a keyed hash, never stored readable for this.
- **AC-2.6** Given more than one active society, When one society has used its share of "All other mails" or of "Login codes" (limit ÷ active societies, never less than 200), Then its further mails of that class are skipped for the day and the other societies' mails are sent. With one society the share is the whole limit. **[Q8]**
- **AC-2.7** Given two servers or a restart, When mails are counted, Then no counter is lost or counted twice (each place is taken once, before the mail is handed over).
- **AC-2.8** Given the counters, When the day changes in Asia/Kolkata, Then they start again, as today.
- **AC-2.9** Given a start of the server, When it logs its channels, Then the three limits are shown (no secret, no address). The sum must fit the provider's plan: that is the operator's setting and open check OC-3.

### US-3 The login code goes to the registered e-mail address
As a society member I want the login code in my own mailbox so that I can log in without an SMS.
- **AC-3.1** Given my number is registered (status Invited or Active) and I have an address, When I type the number and ask for a code, Then exactly one mail with one 6-digit code goes to that address and to no other address. No SMS is sent.
- **AC-3.2** Given that mail, When I read it, Then it holds: the code, how long it is valid, my name, the name of my society, "Do not share it. HSP and your committee never ask for it", and "If you did not ask for it, do nothing". It holds **no link**, no mobile number, no flat, no other person. The sender name is "<Society name> via HSP" at the server's no-reply address.
- **AC-3.3** Given a code, When I enter it within **10 minutes**, Then I am logged in. It works once, allows 5 tries, and only on the screen that asked for it (F-002 BR-5 otherwise unchanged). **[Q6]**
- **AC-3.4** Given a code was mailed to my address, When my address is changed (by me, an admin or the operator) before I enter the code, Then the code is refused like any code that is not valid.
- **AC-3.5** Given the mail server is slow or cannot be reached, When a code is sent, Then one try gives up after 10 seconds at the latest (5 seconds to connect), at most 3 tries are made within 60 seconds and only when it is certain that the server did not take the mail, and then it is given up with one warning in the log (kind of error only). I see the normal code screen and can ask again after 60 seconds.
- **AC-3.6** Given more codes wait to be sent than the queue holds (200), When one more comes, Then it is not sent and a warning is logged, at most once a minute, with the number of codes dropped since the last line and nothing else. The answer to the person is unchanged.
- **AC-3.7** Given local development, test or CI, When a code is asked for, Then it can be read in the test mail server **at the person's registered address** (no longer at an address built from the number), so testers and the browser tests log in without a real mailbox. Every person in the test and demonstration data has an address.
- **AC-3.8** Given my language is Hindi or Marathi and the mail texts of that language are approved, When the code is mailed, Then the mail is in my language; otherwise in English.
- **AC-3.9** Given my notification switches, the quiet hours or a society switch, When I ask for a code, Then none of them holds the code mail back. A login code creates no inbox item and no push.
- **AC-3.10** Given a number that is deactivated, whose invite expired or was cancelled, or whose person is deleted, When a code is asked for, Then no mail is sent (F-002 AC-1.4 stays).
- **AC-3.11** Given the server stops between my request and the sending, When it starts again, Then that code is not sent later; I ask again.

### US-4 The answer reveals nothing
As a society member I want nobody to learn from the login screen whether my number is in HSP or where my mail goes, so that a stranger cannot collect facts about me.
- **AC-4.1** Given a code request, When the number is (a) unknown, (b) registered without an address, (c) registered with an address, (d) deactivated or with an expired or cancelled invite, or when (e) the mail could not be sent, (f) a daily or per-address mail limit is reached, (g) the queue is full, Then the answer is the same in status, fields, headers and text.
- **AC-4.2** Given the code screen, When it opens, Then it says "If this number is registered, we sent a code to the e-mail address registered for it" and shows the number I typed, masked. It shows **no part of any address**, masked or not, and no answer of the API contains one. **[Q2]**
- **AC-4.3** Given the time of the answer, When the tester measures 200 requests of each kind (a), (b), (c) with the test mail server delayed by 3 seconds, Then every answer comes in under 1 second, and the middle values of the three kinds differ by less than 20 milliseconds or 10 %, whichever is larger. Nothing that depends on the kind is done before the answer is given. (The architect may refine the method of measuring, not drop the check.)
- **AC-4.4** Given the limits of code requests (US-12), When they are counted, Then every request for a number counts the same, known or not, with or without an address.
- **AC-4.5** Given a number of kind (a), (b) or (d), When a code is entered for it, Then the answer is the same as for a wrong code of a registered number, with tries left.
- **AC-4.6** Given the login screens, When I look at them, Then a fixed hint says: "No mail? Look in the spam folder. Still nothing? Ask your society's committee to check your e-mail address." It is the same for every number.
- **AC-4.7** Given the screens where an address is typed (profile, invite, flat screens, family, import), When an address is refused, Then the answer never says whether that address is used in another society, and never shows a stored address to a person who may not see it (US-11, section 4a).
- **AC-4.8** Given all of the above, When the security tester reads every answer and the logs, Then no answer and no log line tells kind (b) from kind (a).

### US-5 An address that is not confirmed
As an invited person I want my first login to work although nobody has confirmed my address, and I want that login to count as the confirmation.
- **AC-5.1** Given my address is not confirmed, When I ask for a login code, Then the code goes to it. (Otherwise no new person could ever log in: confirming needs a login today.) **[Q5]**
- **AC-5.2** Given a code was mailed to address X, When I log in with it while my address is still X, Then X is confirmed at that moment and the record `EMAIL_CONFIRMED` is written with the path "login". A wrong code confirms nothing.
- **AC-5.3** Given my address was confirmed by a login, When bills, receipts and notices are mailed, Then they go to it according to my switches, without a second confirmation (F-010 BR-9 is met: the mailbox was proven).
- **AC-5.4** Given a wrongly typed address belongs to a stranger, When the code lands there, Then the stranger cannot log in with it: it works only on the screen that asked for it, and the mail holds no number and no link (AC-3.2).
- **AC-5.5** Given the "Confirm your e-mail" part of the profile (F-010 S-37), When my address is already confirmed, Then it shows "confirmed"; for a logged-in person whose address is not confirmed it works as before.

### US-6 An address is required wherever a new person is made
As a Society Admin I want every form that creates a person to ask for the e-mail address, so that nobody is created who cannot log in.
- **AC-6.1** Given the invite form of a committee person (S-6), When I leave the address empty or type an invalid one, Then I see an error on the field and nothing is saved; a direct API request without it is refused.
- **AC-6.2** Given the add or move-in form of a flat (S-14), When I enter a **new** person (name and number), Then the address is required in the same way. When I choose an existing person, Then there is no address field and the stored address does not change.
- **AC-6.3** Given "Add family member" in "My flat" (S-18), When a household head adds a new person, Then the address is required in the same way.
- **AC-6.4** Given the Excel import, When a row creates a new person, Then its e-mail column is required; a missing or invalid address is an error of that row in the preview and in the error file, like other errors. When a row matches an existing person, Then the stored address is never changed by the import, and the preview shows how many such rows there are, without showing a stored address.
- **AC-6.5** Given the import template and its instructions, When I download them, Then the e-mail column is marked as required.
- **AC-6.6** Given the operator's `setup` command, When the admin's address is missing or invalid, Then it stops with a clear message and creates nothing. With a valid address the output shows it masked (US-10).
- **AC-6.7** Given any of these forms, When an address is checked, Then the same rule applies on web, phone and server: one address, at most 254 characters, usual format, no hidden characters, no spaces around it. It is stored as typed and compared without regard to upper and lower case.
- **AC-6.8** Given every way to create a person through the API, the import and the operator commands, When one test goes through the list of them, Then none creates a person without a valid address.
- **AC-6.9** Given a new person was saved, When I choose "Copy invitation text", Then the text says "log in with this mobile number; the code comes to the e-mail address you gave the committee". It contains no address, no code and no link to a login. The system still sends no invitation itself. **[Q13]**

### US-7 People without an address; nobody is locked out
As the product owner I want everyone who has no address to get one in a safe way, and I want no society to end up without an admin who can log in.
- **AC-7.1** Given a registered person without an address, When he asks for a code, Then US-4 applies: the same answer, no mail, no login.
- **AC-7.2** Given I am logged in and have no address, When I open the home screen, Then a notice that I cannot remove says "Add your e-mail address. Without it you cannot log in again", with a button to "Change e-mail address" (S-62). The rest of the app keeps working. **[Q10]**
- **AC-7.3** Given I am logged in and have no address, When I choose "Log out" or "Log out of all devices", Then I am asked first: "You have no e-mail address. After logging out you cannot log in again until your committee adds one."
- **AC-7.4** Given I am logged in and have no address, When I add one, Then a code goes to it; after I enter the code the address is saved and confirmed, a record is written, and I see an inbox item about it (US-8 without the first step).
- **AC-7.5** Given the People list (S-5), When the Society Admin, the Treasurer or a Committee member opens it, Then each person shows "E-mail: yes / not confirmed / missing", a filter "No e-mail address" exists, and the Society Admin sees above the list "N people cannot log in: no e-mail address" when N is above 0.
- **AC-7.6** Given a person without an address, When the Society Admin sets one (US-9), Then the person can log in with a code sent there.
- **AC-7.7** Given a server start, When there are invited or active people without an address, Then one log line gives their number, and an error line gives the number of societies in which no invited or active Society Admin has an address. No name, number or society name is logged.
- **AC-7.8** Given the only Society Admin of a society has no address, a wrong address, or no access to his mailbox, When nobody in the society can help, Then the operator corrects it with `change-email` (US-10), following the README procedure. There is no way through the app or the API.

### US-8 I change my own address, without a takeover
As a society member I want to replace my address only after proving both mailboxes, so that somebody who holds my unlocked phone cannot move my account to his mailbox.
- **AC-8.1** Given "My profile" (S-8), When I look at it, Then my address is shown and cannot be typed over; "Change" opens S-62. A direct API request that saves the profile with another address does not change the address.
- **AC-8.2** Given I have an address, When I start a change, Then a code goes to my **current** address; only after I enter it (15 minutes, 5 tries) can I type the new address. **[Q3]**
- **AC-8.3** Given step one is done, When I type the new address, Then a code goes to the **new** address; when I enter it (15 minutes, 5 tries), the new address replaces the old one and is confirmed.
- **AC-8.4** Given a change that is not finished (I stop, the time runs out, the tries are used up), When I log in the next time, Then the old address is still the one that receives the code. Nothing changed.
- **AC-8.5** Given the change is done, When it is saved, Then (a) the old address gets a mail "The login e-mail address of your HSP account at <society> was changed on <date, time>. If this was not you, contact your committee at once", without the new address; (b) the new address gets a mail that it is now the login address; (c) I get an inbox item. *Dated note 2026-12-28 (Phase 1 fix round, architect, after gate G-2; `docs/phases/P1-core/02-design.md` 15.1 and 15.2, defaults D-41 and D-42, not approved): the mail of (a) has its place of the day from the moment of the change, today or on one of the next two days, and is tried for 3 days from the change. A change by the person or by a Society Admin that finds no place on these days is refused and changes nothing; the person reads when to try again. The same holds for AC-9.5. The operator's command (AC-10.2) needs no place.*
- **AC-8.6** Given the change is done, When it is saved, Then all my **other** sessions end with their next request, the session in which I made the change stays, and every open login code of my number stops working.
- **AC-8.7** (**corrected 2026-12-28**, Phase 1 fix round, B-092, decided by the architect, default D-26 applied, product owner to review; `docs/phases/P1-core/02-design.md` A-1) Given the proof of step one, When I use it, Then it works only in the session that made it. **A new address can be named for 15 minutes. The proof of step one lives as long as the code from the new mailbox that was asked for with it, so 30 minutes at the latest.** *(Made exact 2026-12-28, architect, `docs/phases/P1-core/02-design.md` 14.4; the rule is the same: the 30 minutes count from the moment the code of step one is entered. That code is valid for 15 minutes before, so a whole change takes at most 45 minutes from its first code, in three steps of at most 15 minutes.)* AC-8.3 is unchanged: the code from the new mailbox is valid for 15 minutes, as the screen and the mail say. _Old wording (replaced 2026-12-28): "…Then it works only in the session that made it and only for 15 minutes."_
- **AC-8.8** Given I cannot read my old mailbox any more, When I open S-62, Then the screen says "Ask your Society Admin to change the address". There is no way round step one for a person who has an address.
- **AC-8.9** Given limits, When I start changes, Then at most 3 in 24 hours are accepted; the mail limits of AC-2.5 apply to both codes; over a limit I see when I can try again.
- **AC-8.10** Given the new address is the same as the old one, Then "nothing to change" and no mail. Given the new address breaks a rule of US-11, Then it is refused **after** I proved the new mailbox, not before.
- **AC-8.11** Given my profile, When I try to remove my address (empty value), also by a direct API request, Then it is refused.
- **AC-8.12** Given I change my address on two devices at once, or an admin changes it while my change is open, Then one change wins, the other is refused with "this was changed, please reload", and its codes stop working.

### US-9 The Society Admin sets or corrects an address
As a Society Admin I want to add or correct the address of a person of my society, so that a person with a wrong or lost mailbox can log in again; and as the product owner I want this never to happen unseen.
- **AC-9.1** Given the permission table (section 4a), When anyone but a Society Admin of the same society sets or changes another person's address, Then it is refused (403; a person of another society: not found). **[Q4]**
- **AC-9.2** Given the person details (S-7), When a Society Admin opens them, Then he sees the full address and "confirmed / not confirmed". Treasurer and Committee member see only "E-mail: yes / not confirmed / missing". Residents see nothing.
- **AC-9.3** Given I change a person's address, When I press Save, Then I must confirm a text that says: all sessions of the person end, the next login code goes to the new address, and the old and the new address are both told.
- **AC-9.4** Given the change is saved, Then the new address is "not confirmed", all sessions of that person end with their next request, every open login code of his number stops working, and an open change of his own (US-8) is cancelled.
- **AC-9.5** Given the change is saved, Then the old address (if there was one) gets the mail of AC-8.5 (a) with "by your Society Admin", the new address gets the mail of AC-8.5 (b), and the person finds an inbox item at his next login. No mail shows the other address.
- **AC-9.6** Given the person holds the role Society Admin, Treasurer or Committee member, When his address **or his mobile number** is changed by somebody else, Then every other active Society Admin of the society gets an inbox item "<who> changed the login e-mail address (or: the mobile number) of <person>", without the address or the number. **[Q11]**
- **AC-9.7** Given I am a Society Admin, When I try to change **my own** address on the person details or through that API, Then it is refused with the hint to use "My profile" (US-8). So an admin cannot skip the proof of his old mailbox.
- **AC-9.8** Given an address, When I try to save an empty one for a person, Then it is refused.
- **AC-9.9** Given another admin changed the same person after I opened the form, When I save, Then it is refused with "someone changed this, please reload".
- **AC-9.10** Given each change, When it is saved, Then it counts towards the limit per admin (AC-12.7) and writes the record of AC-14.6.
- **AC-9.11** Given the phone app, When a Society Admin opens the person details, Then the same function exists there.

### US-10 The operator: first admin, lost mailbox, expired invite (B-010)
As the platform operator I want commands for the cases nobody in a society can solve, so that the only Society Admin is never locked out for good.
- **AC-10.1** Given an empty system, When the operator runs `setup` with society name, admin name, mobile number **and e-mail address**, Then the society and its first Society Admin (Invited, with that address) exist, and the output shows the number and the address masked. Running it again changes nothing ("already set up").
- **AC-10.2** Given a person, When the operator runs `change-email` with the person's mobile number and a new address, Then the address is replaced and not confirmed, all sessions of the person end, open login codes stop working, the old and the new address get the mails of AC-9.5 with "by the platform operator", and a record is written with "operator". The output shows masked values only.
- **AC-10.3** (B-010) Given a person with the role Society Admin whose invite is open or expired, When the operator runs `renew-invite` with the mobile number, Then the invite is valid for another 30 days and a record is written. For a person without that role, or with another status, it is refused. **[Q14]**
- **AC-10.4** Given an unknown number, an invalid address or a missing value, When a command runs, Then it prints "NOT DONE" with the reason, ends with an error code and changes nothing. No output shows a full number, a full address or a secret.
- **AC-10.5** Given the operator wants to know whether mail leaves the server, When he runs `mail-check` with a target address, Then one fixed test mail without a code is handed to the mail server (class "Other account mails") and the output says "accepted" or the kind of error. It does not prove that the mail arrives (OC-1).
- **AC-10.6** Given any command, When it runs, Then no port is opened and no endpoint for it exists in the web app or the API (F-002 AC-4.4). If the mail settings are missing, `change-email` still makes the change and says "no message was sent".
- **AC-10.7** Given the README, When the operator reads "The only Society Admin cannot log in", Then it lists the three cases (no or wrong address, lost mailbox, expired invite), the command for each, and the rule for checking who asks: the operator calls back the registered mobile number of that admin before he acts, and notes date and case. **[Q15]**

### US-11 Two people share an address
As a family that uses one mailbox we want each of us to log in with his own number, and as the product owner I want a shared mailbox never to hold a committee account by accident.
- **AC-11.1** Given two people, When the same address is saved for both, Then it is allowed: an address is not unique. **[Q1]**
- **AC-11.2** Given an address already used by 4 invited or active people of my society, When a fifth is to get it, Then it is refused. **[Q1]**
- **AC-11.3** Given a person with the role Society Admin, Treasurer or Committee member, When his address is saved, Then no other person of the society may use it; and when such a role is given to a person whose address is shared, or a resident is to get the address of such a person, Then it is refused with a clear hint. **[Q1]**
- **AC-11.4** Given a shared mailbox, When two people ask for codes, Then each mail names the person it is for (AC-3.2), and each code works only for the number and the screen that asked for it.
- **AC-11.5** Given two addresses, When they are compared, Then upper and lower case and spaces around them do not matter; nothing else is treated as equal (`asha.p@example.in` and `ashap@example.in` are two addresses).
- **AC-11.6** Given the import, When rows would break AC-11.2 or AC-11.3 (also together with each other), Then they are row errors in the preview.
- **AC-11.7** Given a refusal under AC-11.2 or AC-11.3, When an admin types the address, Then he sees it on the field; when a person changes his own address, Then he sees it only after he proved the mailbox (AC-8.10). Addresses of other societies are never compared.
- **AC-11.8** Given the screens where a person sees or proves his own address (S-3 welcome, S-62), When they open, Then they say: "Everyone who can read this mailbox can log in as you."

### US-12 Limits against misuse: E-10, B-014, B-017
As a society member I do not want a stranger to stop my logins or fill my mailbox; as the product owner I want invites, changes and family tries limited.

*Code requests (review of E-10)*
- **AC-12.1** Given one number, When codes are asked for, Then at most 5 in 60 minutes and 10 in 24 hours are accepted, at least 60 seconds apart (unchanged), and at most 30 per network address in 60 minutes over all numbers (unchanged). **Amended 2026-12-28** (Phase 1 fix round, B-111, decided by the architect, default D-38 applied, product owner to review; `docs/phases/P1-core/02-design.md` 14.1; built with task T-5.6): a code from the reserve of AC-12.3 does not delay a request that is not known. So two codes of one number can be less than 60 seconds apart when exactly one of them came from the reserve, at most 3 times in 24 hours. A known request still waits 60 seconds after every code. No count of AC-12.1 to AC-12.4 changes. The reason is AC-12.5: nobody else may notice that a code from the reserve was sent.
- **AC-12.2** Given one number and one network address, When that address asks again and again, Then it can use at most 3 of the number's requests in 60 minutes and 5 in 24 hours. One connection alone cannot use up the number's day. **[Q9]**
- **AC-12.3** Given a device on which this person logged in with success in the last 90 days, When the general limit of his number is used up, Then that device still gets up to 3 codes in 24 hours for that number. The mark on the device cannot be read by page scripts on web and lies in the protected storage on the phone; it gives nothing but this reserve; it stops working when the person's number or address is changed by somebody else or the person is deactivated. **[Q9]**
- **AC-12.4** Given AC-12.1 to AC-12.3, When a stranger does his worst, Then a person's mailbox gets at most 13 code mails in 24 hours for one number, and at most 10 an hour in all (AC-2.5).
- **AC-12.5** Given a limit is reached, When a code is asked for, Then the refusal with the time to try again is the same for known and unknown numbers.
- **AC-12.6** Given the limits for wrong codes per network address (20 in 60 minutes, 60 in 24 hours), Then they are unchanged.

*Per admin (B-014)*
- **AC-12.7** Given one Society Admin, When he invites (committee form and flat screens), renews invites, changes numbers and sets or changes addresses, Then at most 50 such actions in 60 minutes are accepted, counted together; the next one is refused with the time to try again, and one record `ADMIN_LIMIT_REACHED` is written per hour. The Excel import is not counted here (its own limits, B-004). **[Q12]**

*Family members (B-017)*
- **AC-12.8** Given one resident, When he adds family members, Then at most 5 refused tries and at most 10 added people in 24 hours are accepted; after that every try is refused with the same answer and the time to try again, whatever the number. **[Q12]**
- **AC-12.9** Given a refused try, Then a record `FAMILY_ADD_REFUSED` is written without the number; when the limit is reached, one record `FAMILY_ADD_LIMIT_REACHED`.
- **AC-12.10** Given all limits of this story, When the server restarts or two servers run, Then they still hold; all figures come from settings.
- **AC-12.11** Given what is still possible after this story, Then it is written in section 8 (E-10) and in the security report, not hidden.

### US-13 The start-up guard asks for real e-mail delivery
As the product owner I want a real server to refuse to start when login codes cannot reach real mailboxes, and I do not want the guard to be read as a permission to go live.
- **AC-13.1** Given staging, production or no profile, When the server starts, Then it refuses to start unless all of these are set: the e-mail sender is switched on, a mail host is named, the host is not a local mail catcher or a local address (rule of F-010, unchanged), the From address is valid, the connection to the mail host is encrypted, and a user name and password (or key) for it are present. The message lists every problem and never a value.
- **AC-13.2** Given staging or production, When the delivery of codes to the mail catcher, a fixed code or "show me the code" is switched on, Then the server refuses to start (as today).
- **AC-13.3** Given no SMS sender exists, When a strict server starts with correct mail settings, Then the missing SMS sender does not stop it.
- **AC-13.4** Given local, test or dev, When the server starts, Then it starts as today with the mail catcher.
- **AC-13.5** Given an operator command, When it runs, Then this guard does not stop it (as today).
- **AC-13.6** Given a strict start that passes, When the server logs its start, Then one fixed line says: "The start-up check looks at settings only. Before other people can reach this server, the list 'Before any server' in the README must be done." The README holds that list (today: B-004 with B-015, B-028, B-030, B-046; B-045; B-062; B-073; and before the first real society B-010, B-017, B-065, B-067, B-074 to B-077, a real mail provider with an own sender domain, a login tried with a code in a real mailbox). **The list is kept by hand; the guard does not check it.**
- **AC-13.7** Given a mail host whose name cannot be found at the start, When a strict server starts, Then it starts and logs an error line "login codes cannot be sent: mail host not found" (as F-010 decided for missing provider settings).
- **AC-13.8** Given a build without US-2, When the sender for real mailboxes is added, Then the order of the commits shows US-2 before it; the tester confirms the order.

### US-14 A code is never readable; what the records hold
As the product owner I want no code and no full address in any place where somebody could read it later.
- **AC-14.1** Given a login code or a code of an address change, When it is stored, Then only a keyed hash is stored; the code itself exists in memory and in the mail only.
- **AC-14.2** Given all logs at every level, the audit records, every API answer, the notification log (F-010 S-39), the inbox, the stored messages and their attempts, and error texts, When the security tester searches them after logins and changes, Then no code appears.
- **AC-14.3** Given the notification log (S-39), When an admin opens it, Then login-code mails are not listed there, so that nobody sees when a person asked for a code or where it went. The messages about a changed address are listed like other account messages, with the address masked. **[Q16]**
- **AC-14.4** Given an address, When it is logged or recorded, Then only its masked form (`a***@example.in`) or a keyed hash is used; the full address is given only to the person himself and to a Society Admin of his society (section 4a).
- **AC-14.5** Given an error of the mail server, When it is logged, Then only the kind of error is logged, never the text of the server (it can hold an address).
- **AC-14.6** Given these events, When they happen, Then each is recorded with who, when, for whom and by which path (self, admin, operator, import, login), without a code and without a full address: address set, address changed, change refused, address confirmed, limit reached (admin, family, change), invite renewed by the operator. A change holds the keyed hashes of the old and the new address, so that two records can be compared without reading an address.
- **AC-14.7** Given HSP sends a code mail, Then it keeps no copy of it and sends no hidden copy to anybody.

### US-15 Screens and texts in three languages
As a society member I want the changed screens and the mails in my language, on web and phone.
- **AC-15.1** Given every new or changed text of screens, errors and mails, When the commit that adds the English text is made, Then the Hindi and Marathi texts are in the same commit, marked as drafts until the product owner approves them (mails use a language only when it is approved, AC-3.8).
- **AC-15.2** (web) Given the screens S-1, S-2, S-3, S-5, S-6, S-7, S-8, S-14, S-18, S-17 (preview with an address error) and the new S-62, When the tester opens each at desktop width and at 390 px, Then screenshots of the normal state and the main error state are stored in this feature's `screenshots/` folder.
- **AC-15.3** (mobile) Given the same screens on the phone (the import is web only), When CI runs, Then automated tests cover them and the app bundles for Android and iOS. DC-15 and the new DC-17 (section 3a) are not passed by this.
- **AC-15.4** Given the browser tests in CI, When they run, Then at least these pass by reading mails from the test mail server: a login with a code from the person's address; a login try of a number without an address (same screen, no mail); my own address change with both codes; an address set by the admin followed by the person's login; an invite without an address refused.
- **AC-15.5** Given an address field, When I use it on a phone or in a browser, Then the keyboard for e-mail addresses opens; the code field offers the keyboard for digits.
- **AC-15.6** Given the three mails (login code, address changed: old, address changed: new), When they are shown in the test mail server in English, Hindi and Marathi, Then name and society are in place, special characters in a name cannot change the layout or add a link, and the subject is one line.

### US-16 Proven with a test mail server; open checks stay open
As the product owner I want to know exactly what was proven without a real provider and what was not.
- **AC-16.1** Given AC-1.1 to AC-15.6, When they are tested, Then none needs a real mail provider, a real domain or a real phone.
- **AC-16.2** Given the open checks OC-1 to OC-8 (section 3b), When any stage reports, Then each is listed as "not run" until it was run with a real provider, and none is counted as an AC that passed.
- **AC-16.3** Given the README, When the operator reads "Mail provider", Then it names the settings a provider needs, the three daily limits, the records the sender domain needs (OC-2) and the list OC-1 to OC-8.
- **AC-16.4** Given the permission table of section 4a, When each role calls each new action through the API, Then allowed actions succeed and all others are refused; one automated test covers every cell.
- **AC-16.5** Given people in society A and society B, When a user of A sets, changes, reads or filters by an address of a person of B, also with a known id, Then the answer is "not found" or empty.
- **AC-16.6** Given 50 code requests in one minute for different numbers while the test mail server answers after 3 seconds, When the tester measures, Then 95 of 100 answers come in under 1 second and other requests of the app are not slowed by more than 20 %.

## 3a. Device checks: DEFERRED, not passed
| ID | Check | From |
|---|---|---|
| DC-15 (exists in the plan) | A login on a real phone with a code read from a real mailbox | US-3 |
| **DC-17 (new, for B-007; the Manager adds it)** | On a real phone: change my own address with both codes (switching to the mail app and back keeps the screen and what was typed), the notice "Add your e-mail address", the e-mail keyboard | US-7, US-8, AC-15.5 |

## 3b. Open checks that need a real mail provider: NOT RUN, never reported as passed
Owner: the product owner names the provider and the sender domain (entry condition 12). Until then each check is "not run".
| ID | Check |
|---|---|
| OC-1 | A code mail arrives in the inbox (not the spam folder) of at least three common mailbox services within 60 seconds |
| OC-2 | The sender domain passes SPF, DKIM and DMARC for mails sent by the provider |
| OC-3 | The provider's limits per day and per hour are at least the sum of the three daily limits of AC-2.1; the limits are set to fit the plan |
| OC-4 | What the provider answers for an address that does not exist, and whether HSP learns of a mail that came back later (HSP does not read such answers in F-025) |
| OC-5 | A full login on a computer with a code from a real mailbox (also in the Phase 1 phase-end checks); the phone part is DC-15 |
| OC-6 | Hindi and Marathi mails show correctly (subject and text) in real mail programs |
| OC-7 | The provider's contract: where mails are stored, for how long, who can read them (a code is valid for 10 minutes, but the mail stays); for the product owner and his legal adviser |
| OC-8 | The encrypted connection to the provider works with its real certificate and a wrong certificate is refused |

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | A person types his mobile number; the code goes only to the e-mail address registered for that person. No SMS (F-026). *Decided 2026-12-26* |
| BR-2 | A new person cannot be created without a valid address, on any path. *Decided 2026-12-26* |
| BR-3 | The login proves that somebody can read the registered mailbox. It does not prove who holds the mobile number. Whoever types the address of a new person decides which mailbox owns the account |
| BR-4 | A code: 6 random digits, valid 10 minutes, once, 5 tries, only on the screen that asked, only while the address it was mailed to is still the person's address **[Q6]** |
| BR-5 | The answer to a code request is the same for every number, and shows no part of an address **[Q2]** |
| BR-6 | A code goes to an address whether it is confirmed or not; a login with that code confirms it **[Q5]** |
| BR-7 | A person changes his own address only after a code from the current address and a code from the new one. A person without an address needs only the new one **[Q3]** |
| BR-8 | Besides the person, only a Society Admin of the same society and the platform operator set or change an address. A Society Admin changes his own only as a person (BR-7) **[Q4]** |
| BR-9 | Every change of an address: the old and the new address are told, a record is written, open login codes stop working. Changed by somebody else: all sessions of the person end. Changed by the person: all other sessions end |
| BR-10 | An address cannot be removed, only replaced |
| BR-11 | An address may be shared by at most 4 people of a society. A person with a committee role shares his address with nobody in the society **[Q1]** |
| BR-12 | Mails are counted in three classes with separate daily limits; a class never uses the share of another. Each society has its share of a class **[Q7, Q8]** |
| BR-13 | Code requests: 5 per number in 60 minutes, 10 in 24 hours, 60 seconds apart, 30 per network address in 60 minutes; one network address at most 3 in 60 minutes and 5 in 24 hours per number; a known device has a reserve of 3 in 24 hours **[Q9]** |
| BR-14 | At most 50 invites, renewals, number changes and address changes per admin in 60 minutes, together. At most 5 refused tries and 10 added family members per resident in 24 hours **[Q12]** |
| BR-15 | No code and no full address in logs, records, the message log or any answer to a person who may not see it |
| BR-16 | A strict server does not start without settings for real e-mail delivery. The guard checks settings only; the list "Before any server" is kept by hand |
| BR-17 | A login code is not held back by notification switches or quiet hours, and makes no inbox item |
| BR-18 | What needs a real mail provider is an open check and never passed without it |

## 4a. Permission table additions
"Person" always means a person of the own society.

| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Change own address (two proofs) | Yes | Yes | Yes | Yes | Yes | Yes |
| See whether a person has an address (yes / not confirmed / missing); filter "No e-mail address" | Yes | Yes | Yes | No | No | No |
| See the full address of another person | Yes | No | No | No | No | No |
| Set or change the address of another person | Yes | No | No | No | No | No |
| Type the address of a new person on the invite form and the flat forms | Yes | No | No | No | No | No |
| Type the address of a new family member of the own household | Yes (as admin, flat forms) | No | No | Yes (household head) | Yes (household head) | No |
| Import with addresses | Yes | No | No | No | No | No |

No role can read the address of a person of another society. The operator commands are not app actions.

## 5. Data (business view)
**Person (changed)**
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| E-mail address | **Yes for every new person**; may be empty only for people who existed before | One address, at most 254 characters, usual format, no hidden characters; compared without upper and lower case | The place login codes go. Not unique (BR-11). Never removed, only replaced |
| Address confirmed on | System | Date and time | Set by a login with a code from that address, by a finished own change, or by the old confirm function. Cleared when somebody else changes the address |

**New, kept only as long as needed**
| Item | Holds | Notes |
|---|---|---|
| Open change of an address | Person, proof of step one (session, time), keyed hash of the new address, keyed hash of the code, tries, valid until | 15 minutes; never the code |
| Login code (changed) | As today, plus the keyed hash of the address it was mailed to | A changed address makes the code worthless |
| Known device | A random mark on the device; on the server only its keyed hash, the person, last login | 90 days after the last login; gives only the reserve of AC-12.3 |
| Mail counters | Per day, class and society; per target address (keyed hash) and hour | No address readable |
| Counters of limits | Per admin and hour; per resident and day | |

**Operator `setup` (changed):** society name, admin name, admin mobile number, **admin e-mail address** (all required).
**Import (changed):** the e-mail column is required for rows that create a person.

## 6. Screens & flows
Same screens on web and phone unless noted. New screen: **S-62**. All others are changed screens of F-002, F-003 and F-010.

| # | Screen | Who | Change |
|---|---|---|---|
| S-1 | Login: number | Everyone | New hint (AC-4.6) |
| S-2 | Login: code | Everyone | New text (AC-4.2), "valid for 10 minutes", no address shown |
| S-3 | Welcome (first login) | Invited person | Shows my address and the line of AC-11.8 |
| S-4 | Home | A logged-in person without an address | Notice of AC-7.2 |
| S-5 | People | Admin, Treasurer, Committee | E-mail state per person, filter "No e-mail address", count for the Society Admin |
| S-6 | Invite | Society Admin | Field "E-mail address" (required); new invitation text |
| S-7 | Person details | As S-5 | Society Admin: full address, "Change e-mail address" with the confirm text; others: state only |
| S-8 | My profile | Everyone | Address read-only, "Change"; log-out question of AC-7.3 |
| S-14 | Add / move-in form | Admin; household head for family | Field "E-mail address" for a new person |
| S-17 | Import (web) | Society Admin | E-mail column required; new row errors; count of unchanged addresses |
| S-18 | My flat | Household head | "Add family member" with the address field; limit message |
| S-37 | Confirm e-mail (in profile) | Everyone | Unchanged; rarely needed |
| **S-62** | **Change e-mail address** | Everyone | Step 1: code from the current address (skipped without an address). Step 2: new address and its code. Done: what happened and who was told |

```
 S-2 Login: code                      S-62 Change e-mail address (step 1 of 2)   S-62 (step 2 of 2)
+--------------------------------+   +-------------------------------------+   +-------------------------------------+
| Number: +91 ******3210         |   | We sent a code to your current      |   | New e-mail address                  |
| If this number is registered,  |   | e-mail address.                     |   | [________________________] [Send]   |
| we sent a code to the e-mail   |   | [_][_][_][_][_][_]   [Continue]     |   | Code from the new address           |
| address registered for it.     |   | Send again in 0:42                  |   | [_][_][_][_][_][_]   [Change]       |
| [_][_][_][_][_][_]  [Log in]   |   | Cannot read that mailbox any more?  |   | Everyone who can read this mailbox  |
| Valid for 10 minutes.          |   | Ask your Society Admin to change    |   | can log in as you.                  |
| Send again in 0:42             |   | the address.                        |   | Other devices will be logged out.   |
| No mail? Look in the spam      |   +-------------------------------------+   +-------------------------------------+
| folder. Still nothing? Ask     |
| your society's committee to    |    S-7 Person details (Society Admin)
| check your e-mail address.     |   +---------------------------------------------------------------+
| Change number                  |   | E-mail  asha@example.in  (not confirmed)   [Change e-mail address] |
+--------------------------------+   | Confirm: all sessions of this person end. The next login code  |
                                     | goes to the new address. The old and the new address are told. |
                                     +---------------------------------------------------------------+
```
Flows
1. **New person:** admin or household head types name, number and address → shares the invitation text → the person types the number → the code arrives at the address → welcome (S-3) → the address is confirmed.
2. **Own change:** profile → S-62 step 1 (code from the old mailbox) → step 2 (code from the new mailbox) → done; other devices are logged out; both mailboxes are told.
3. **Lost mailbox:** the person asks the Society Admin → S-7 "Change e-mail address" → the person logs in with a code at the new address. The only Society Admin asks the operator (`change-email`).
4. **No address:** logged in: notice on the home screen → S-62 step 2 only. Not logged in: the committee adds the address (S-7).

## 7. Notifications
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Login code asked for | E-mail only (class "Login codes"); never inbox or push; not in the notification log | The registered address of the person | "<code> is the HSP login code for <name> at <society>. Valid for 10 minutes. Do not share it. HSP and your committee never ask for it. If you did not ask for it, do nothing." |
| Code for an address change, step 1 | E-mail ("Other account mails") | Current address | "<code> confirms that <name> wants to change the HSP login e-mail address. Valid for 15 minutes. If this was not you, do nothing and tell your committee." |
| Code for an address change, step 2 | E-mail ("Other account mails") | New address | "<code> makes this address the HSP login address of <name> at <society>. Valid for 15 minutes." |
| Address changed (by the person, the Society Admin or the operator) | E-mail to the old address; e-mail to the new address; inbox item | The person | AC-8.5; never the other address |
| Address or number of a committee person changed by somebody else | Inbox item (push by the usual rules) | Every other active Society Admin | "<who> changed the login e-mail address of <person>." No address, no number |
| Person invited | None from the system (as F-002 Q6) | — | The admin shares the text of AC-6.9 |

The messages about a change cannot be switched off by the person. SMS and WhatsApp: none (F-026, B-001).

## 8. Edge cases & errors
| # | Case | Expected |
|---|---|---|
| E-1 | The mail does not arrive (spam folder, slow provider, wrong address) | The person sees the normal screen and the hint; can ask again after 60 seconds; the committee checks the address on S-7. HSP does not know whether a mail arrived (OC-1, OC-4) |
| E-2 | The mail arrives after the code ran out | "Code not valid", ask again. Ten minutes were chosen for this reason (Q6) |
| E-3 | An admin mistypes the address of a new person | The code lands with a stranger and is useless there (AC-5.4). The person gets nothing; the admin corrects the address on S-7 |
| E-4 | A household head types his own address for a family member | Allowed within BR-11. He can then log in as that family member; this follows from BR-3 and is stated on the form ("Everyone who can read this mailbox can log in as this person") |
| E-5 | The person lost his mailbox | Society Admin (US-9); the only Society Admin: operator (US-10) |
| E-6 | The only Society Admin has no address after the update to this version | AC-7.7 logs it at the start; the operator runs `change-email`. Release note: give every Society Admin an address before the update |
| E-7 | A thief holds an unlocked phone with an open session | He cannot change the address without a code from the current mailbox (AC-8.2). If the mailbox is open on the same phone, he can: the old address still gets the mail, and the other devices' sessions end |
| E-8 | A Society Admin (or somebody who took over his account) changes the address of the Treasurer to his own mailbox | It works, as a number change did before. The Treasurer's old mailbox is told, every other Society Admin gets an inbox item, the record names the admin, the Treasurer's sessions end. A society with one Society Admin has no second pair of eyes: see Q11 |
| E-9 | The person's address is changed while his code is on the way | The code is refused (AC-3.4) |
| E-10 | **Somebody asks for codes for another person's number again and again** | Limits per number and per network address (BR-13); the person's known devices keep a reserve of 3; the mailbox gets at most 13 mails in 24 hours. **Still possible (corrected by the Manager 2026-12-27 after the security test, SEC-5):** the person can be kept from logging in **on a device he never used, and on a shared device where somebody else was the last to log in (BUG-1)**, for as long as the requests go on, and up to 24 hours after the last one. Not "24 hours at most", as this row said before. A new e-mail address does not lift it, a new mobile number does. Nobody in the society can lift it (Q9). People who are logged in notice nothing. Repairs: B-089, B-090 |
| E-11 | Somebody uses up the daily limit of login mails | The limits per number and per network address slow him down; at 80 % a log line warns. **Still possible:** no new login that day for the society concerned (AC-2.6). Reported to the security tester |
| E-12 | The daily limit of "All other mails" is reached by a bill run | Logins are not touched (AC-2.2). Bills over the limit are skipped as today (F-010) |
| E-13 | Two servers send the same code | Not possible: one request makes one code and one mail (AC-3.1, AC-2.7) |
| E-14 | The address of the person holds characters that could break a mail header | Refused when typed (AC-6.7); the mail is not sent to an address that fails the check |
| E-15 | The person asked for a code on the phone and reads the mail on a computer | He types the code on the phone; the code works only on the screen that asked |
| E-16 | An import file from before, without the e-mail column or with empty cells | Row errors for new people; rows for existing people pass (AC-6.4) |
| E-17 | A person who existed before has an address he typed himself without any check | It is used as his address. No real person exists yet (section 0), so no real account is at risk; the first login confirms it |
| E-18 | The person is invited, never logs in, and the invite expires | As today (30 days); the Society Admin renews it; for the first admin the operator does (AC-10.3) |

## 8a. Non-functional needs
| # | Need |
|---|---|
| N-1 | The answer to a code request does not wait for the mail server (AC-4.3, AC-16.6) |
| N-2 | A code mail is handed to the mail server within 5 seconds of the request in the normal case (test mail server) |
| N-3 | The limits and counters hold with two servers and after a restart (AC-2.7, AC-12.10) |
| N-4 | The memory figure proven in F-009 and F-012 (heap + 1,200 MB) is not changed by this feature; no new load run is asked for unless the design adds something heavy |
| N-5 | Every figure of sections 3 and 4 is a setting with the default named here |

## 9. Out of scope
- **SMS of any kind, the DLT registration, WhatsApp** (F-026, B-001). The choice between SMS and e-mail per person.
- **F-012.1** (bank statement upload) and everything in the untracked folder `Claude outputs/`. **Advertisements** (F-011).
- Choosing the mail provider and the sender domain, and setting up its records (product owner; OC-1 to OC-8).
- Passwords, login links ("magic links"), authenticator apps, fingerprint login, a second factor.
- An invitation mail sent by HSP (Q13). A mail to the person at every login.
- Reading mails that come back from the provider; marking an address as "does not exist" (OC-4).
- A button for an admin to lift the code limit of a person (Q9).
- Changing one's own mobile number (still admin only, F-002). Foreign mobile numbers (F-002 Q10).
- A screen for the audit records. A list of a person's devices and sessions.
- The per-admin SMS budget and the SMS part of E-10 (F-026). The "hold" part of B-014 (F-023).
- The request limits and proxy rules of B-004, and B-062, B-073: they stay their own items and are **not** done by F-025.
- Starting a server that other people can reach. F-025 is not a permission for it (AC-13.6).

## 10. Open questions (for product owner)
All have the default applied. **None is blocking, and none is without a safe default.** Look first at **Q1** (shared mailboxes), **Q3** (own change needs the old mailbox), **Q4** (the Society Admin may change an address), **Q2** (no hint of the address on the code screen), **Q5** (the first login confirms), **Q9** (how far a stranger can block logins) and **Q7** (the mail limits).

| # | Question | Default applied | Reason | What it costs / if you choose otherwise | Answer |
|---|---|---|---|---|---|
| **Q1** | **May two people use the same e-mail address?** | Yes, up to 4 people of a society. A person with a committee role must have an address of his own | Couples and parents often share one mailbox; forbidding it would lock them out. A committee account holds money and people data and must not sit in a family mailbox by accident | Cost: everyone who reads a shared mailbox can log in as each of them. "Never shared" is safer and simpler, but every family member needs an own mailbox. "No limit" drops AC-11.2 and 11.3 | Default applied, product owner to review |
| **Q2** | **Does the code screen show where the code went (for example `a***@gmail.com`)?** | No. No part of the address is shown | Otherwise anybody who types a number learns whether it is registered and a part of the address | Cost: a person with several mailboxes does not know which one to open, and a mistyped address is not noticed by the person. Showing a masked address is the usual comfort and breaks entry condition 7 | Default applied, product owner to review |
| **Q3** | **What must a person prove to change his own address?** | A code from the current mailbox and a code from the new one | Without the first, a stolen open session moves the account to the thief's mailbox for good | Cost: a person who lost the old mailbox must ask the Society Admin. "New mailbox only" is easier and reopens the takeover | Default applied, product owner to review |
| **Q4** | **Who may set or change another person's address?** | Only a Society Admin of the same society, and the platform operator. All sessions of the person end; the old and the new address are told | Somebody must be able to help a person with a lost mailbox. A Society Admin can already change a person's number, so this is no new power | Cost: a dishonest admin can take over an account of his society (E-8); it is recorded and told, not prevented. "Operator only" is safer and makes every lost mailbox your team's work | Default applied, product owner to review |
| **Q5** | **May a code go to an address nobody confirmed, and does the login confirm it?** | Yes to both | Without it no new person could ever log in. A login with the code proves the mailbox | Cost: from the first login, bills and notices are mailed to that address without a second step. There is no safe alternative that still lets people in | Default applied, product owner to review |
| Q6 | How long is a login code valid? | 10 minutes (was 5) | E-mail is slower than SMS; a code that arrives too late only produces new requests. The chance to guess is unchanged (5 tries per code) | 5 minutes: more "code not valid" and more mails. The text of the mail names the time | Default applied, product owner to review |
| Q7 | What are the daily mail limits? | Login codes 1,000; other account mails 200; all other mails 2,000 (as today) | Three separate counters, so that nothing can use up the logins. The figures are placeholders until a provider is chosen | The sum (3,200) must fit the provider's plan (OC-3). If the plan allows less, lower "all other mails" first | Default applied, product owner to review |
| Q8 | With several societies, how are the limits divided? | Each active society gets an equal share of "login codes" and of "all other mails", never less than 200 | One society's bill run or an attack on it must not stop the others | Matters only from the second society (F-023). A share per society by size is fairer and more work | Default applied, product owner to review |
| Q9 | How far may a stranger block somebody's logins (E-10)? | One connection may use half of a number's requests; a device the person used before keeps a reserve of 3 codes a day. No button for an admin to lift a limit | It keeps people on their own devices able to log in whatever a stranger does | Cost: about 2 developer days for the known device; a small mark stays on each device. Without it (cut option) a stranger can keep a person out on every device. **Read it with E-10 (corrected 2026-12-27): on a new device the block lasts as long as the requests go on, not 24 hours at most.** A lift button for admins is a further option, with its own misuse | Default applied, product owner to review |
| Q10 | Must a logged-in person without an address add one before he can go on? | No: a notice that stays, and a warning before logging out | Blocking the whole app for demonstration data helps nobody | Blocking is stricter; it matters only for people from before this feature | Default applied, product owner to review |
| Q11 | Who is told when the address or number of a committee person is changed by somebody else? | Every other active Society Admin, by an inbox item | A second pair of eyes on the most powerful accounts | A society with a single Society Admin has no second pair of eyes. Stronger options, not built: a waiting time before the change works, or a second admin who must agree | Default applied, product owner to review |
| Q12 | Are the limits right: 50 invites and changes per admin an hour; 5 refused tries and 10 added family members per resident a day? | Yes | B-014 named about 50; a household rarely adds more than a few people a day | Lower figures hinder the first days of a new society (most people come by import, which is not counted) | Default applied, product owner to review |
| Q13 | Does HSP now mail the invitation itself? | No. The admin still shares a text | A new sender domain that mails many unproven addresses is soon treated as spam, and login codes then land in the spam folder | An invitation mail is convenient and would show a wrong address early; possible later, when the provider is known | Default applied, product owner to review |
| Q14 | Whose invite may the operator renew? | Only that of a person with the role Society Admin | The least power: everything else is the committee's work | "Anyone" is one line more and makes the operator a helpdesk | Default applied, product owner to review |
| Q15 | How does the operator make sure the right person asks for `change-email`? | He calls back the registered mobile number of that admin and notes date and case | It is the only thing HSP knows about the person outside the mailbox | A written request of the committee is stricter and slower. This is your team's procedure; say if it should differ | Default applied, product owner to review |
| Q16 | Do admins see login-code mails in the notification log? | No. Changes of an address are listed | The log would show when each person logs in | Cost: an admin cannot see "a code was sent" when a resident says no mail came; he can only check the address | Default applied, product owner to review |
| Q17 | May a Treasurer or Committee member see addresses? | No, only "yes / not confirmed / missing" | The address is now the key to the account; the fewest eyes | They see full numbers (Treasurer) today; giving them the address too is a table change | Default applied, product owner to review |
| Q18 | Which mail provider and which sender domain? | None named; everything is built and tested with a test mail server; OC-1 to OC-8 stay "not run" | No provider exists yet (entry condition 12) | Needed before the first real person logs in, not before development. **Only you can answer this** | Open, product owner |
| Q19 | Who approves the Hindi and Marathi texts of the mails and screens? | Drafts are written with the English texts; mails use a language only after your approval | Rule of F-003 and F-010 | Until approved, mails are in English | Default applied, product owner to review |

## 11. Reuse notes
Reuse check: registry and code searched for login codes, mail sending, limits, address handling, operator commands, guards.

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Login codes, limits per number and address, "same answer" | `LoginCodeService`, `LoginCodeStore`, `WrongCodeWatch`, `HmacHasher` | Extend | Same rules; add the address binding and the new limits |
| The one place where codes leave | `LoginCodeSender`, `LoginCodeDispatcher`, `MailCatcherLoginCodeSender` | Extend / replace the local sender | The interface carries only a number today; the dispatcher drops without a log line |
| Sending a mail to real mailboxes, masked address, error kinds, From name | `EmailSender`, `EmailComposer`, `EmailErrors`, `EmailStore` (F-010) | Reuse or extend; the architect decides whether codes go through the notification service (ADR-016) or beside it | One mail path, not two copies |
| A secret that is never stored | `Value.secret`, `NotificationDispatcher.requestNow` | Reuse if the notification service sends the code | Built for the confirmation code |
| Proving a mailbox with a code | `EmailConfirmationService`, N8/N9, S-37 `EmailConfirmSection` | Extend (generic "prove this address") for both steps of S-62 | Same code rules (15 minutes, 5 tries, 3 an hour) |
| Daily mail counter | `email_daily_count`, `EmailStore.takeDailySlot`, `DAILY_EMAIL_LIMIT` | Extend to classes, societies and target addresses | B-045 |
| Templates in three languages, approved languages, safe values | `TemplateCatalogue`, `notifications*.properties`, `TextRules.neutralise` | Reuse | |
| Inbox items for "address changed" and for the admins | `NotificationService.request`, Category `ACCOUNT` | Reuse; new types contributed by this feature | ADR-016 point 3 |
| Start-up checks | `LoginCodeSenderGuard`, `NotificationChannelGuard`, `StartupSettingsGuard` | Extend; one guard for "codes reach real mailboxes" | Entry condition 9 |
| Operator commands | `SetupCommand`, `FirstSetupService`, `change-mobile` | Extend with `change-email`, `renew-invite`, `mail-check` | Same pattern, no endpoint |
| Creating people | `PeopleCommandService` (invite), `ResidentAccessService.inviteResident(…, email)`, `LinkCommandService`, `FlatImportValidator` | Extend: the address becomes required on all | The import already carries it |
| Ending sessions, audit | `SessionService`, `SessionsEnded`, `AuditLog`, `AuditAction` | Reuse; new audit actions | |
| Limits per actor | The pattern "store + lock + `waitFor`" of `LoginCodeService` (registry) | Reuse for the admin, resident and change limits | |
| Forms, validation, lists | `packages/shared/validation`, `FormBuilder`, `ListPage` / `ListScreen`, `emailCodeSchema` | Reuse; one shared address rule | |
| Test help | `AuthApi`, `TestLogin`, `RecordingLoginCodeSender`, `RecordingSender`, `MutableClock`, the browser tests' way to read a code | Extend: codes are read at the person's address | Every test that logs in is touched |

Nothing new and specific is needed. New and generic: the mail classes with their limits, and "prove this address".

## 12. Traceability (request → stories)
**The 12 entry conditions of the plan row**
| # | Entry condition | Answer | Covered by |
|---|---|---|---|
| 1 | F-012 Done; B-081 then B-086 first; B-045 before the first code to a real host | F-012 is Done (#28). Order fixed | US-1, US-2, AC-1.6, AC-13.8 |
| 2 | People without an address; the only Society Admin | Same answer at the login, no code. Logged in: notice and own add. Otherwise the Society Admin adds it; for the only admin the operator. The start logs societies without a reachable admin | US-7, US-9, US-10, E-6 |
| 3 | Where an address comes from | Required on the invite form, the flat forms, "Add family member", the import (new people) and `setup` | US-6, AC-10.1 |
| 4 | Two people share an address | Allowed, up to 4 per society; never for committee roles; each mail names the person; a code works only for its number and screen | US-11, Q1 |
| 5 | An address that is not confirmed | The code goes there; the login confirms it | US-5, Q5 |
| 6 | Who may set or change an address; takeover | The person (two proofs), the Society Admin, the operator. Old and new address told, record with path and hashes, open codes die, sessions end | US-8, US-9, US-10, AC-14.6, BR-7 to BR-10 |
| 7 | The answer reveals nothing, also not by time | One answer for all kinds, no part of the address, time measured | US-4, Q2 |
| 8 | The shared daily cap | Three classes with own limits; per society; per target address | US-2, Q7, Q8 |
| 9 | The start-up guard | Asks for real e-mail delivery, still refuses the catcher; fixed reminder line; list by hand in the README | US-13 |
| 10 | An ADR is needed; a code never readable | Requirements for the content: US-14, BR-3, BR-15. The ADRs are the architect's (section 13, point 1) | US-14 |
| 11 | Texts in three languages | Screens, errors and mails; drafts with the English texts | US-15, AC-3.8, Q19 |
| 12 | Real provider and sender domain | Not needed to build or test; OC-1 to OC-8 never passed without it | US-16, section 3b, Q18 |

**Scope of the plan row and the points of this task**
| Request point | Covered by |
|---|---|
| A sender of login codes for real mailboxes behind `LoginCodeSender` | US-3 |
| The address as a required field wherever a new person is made | US-6 |
| Review of E-10 (lock for 24 hours, a filled mailbox) | AC-12.1 to AC-12.6, E-10, Q9 |
| B-014: limit of invites and number changes per admin | AC-12.7 |
| Time limits for the mail server call | AC-3.5 |
| A log line when the queue of codes is full | AC-3.6 |
| B-010: invite of the first admin; the address in `setup` | AC-10.1, AC-10.3 |
| B-017: a resident can try out numbers | AC-12.8, AC-12.9 |
| B-045: mail limits | US-2 |
| B-081, then B-086, first | US-1 |
| Buildable and testable with a test mail server; real-provider checks named and never passed | US-16, section 3b |
| Out of scope: SMS, F-012.1, advertisements | Section 9 |
| Public repository: no personal data, no secrets | Made-up names and `example.in` only; AC-14.2 to AC-14.5 |
| Risk of 2026-12-26 "the mailbox becomes the key" | BR-3, US-8, US-9, US-11 |
| Risk of 2026-12-26 "the guard no longer stops a server" | AC-13.6, section 9 |

## 13. Notes for the architect
Not design; findings from the code and the points where this document changes an earlier one.

1. **ADRs before any code (entry condition 10).** ADR-006: the second step now proves "can read the registered mailbox" (BR-3), the 10 minutes, the address binding of a code, the known device, what ends sessions. ADR-016 if the notification service sends the codes. In either case AC-14.1 to AC-14.3 hold: no stored message body, no line in S-39, no inbox item.
2. **`LoginCodeSender.send(MobileNumber, code)` carries only the number**, and `deliversToRealPhones()` is what `LoginCodeSenderGuard` asks. `MailCatcherLoginCodeSender` builds an address from the number; `AuthApi`, `RecordingLoginCodeSender` and the browser tests read codes by number. Every test that logs in is touched by AC-3.7: plan this cost.
3. **`LoginCodeDispatcher`** uses a queue of 200 with a silent discard (AC-3.6).
4. **`LoginCodeService.requestCode`** decides "deliverable" by `findByMobile` inside the request. With an address, three kinds exist (unknown, no address, address); AC-4.3 asks that nothing kind-dependent runs before the answer, including the address look-up, the per-address mail limit and the daily limit.
5. **`ProfileService.update`** sets the address from `PUT /me` without a check and audits only `field=profile`; `Person.setEmail` clears the confirmation. AC-8.1 changes this contract.
6. **`EmailSender.prepare`** reads the person's address at the moment of sending and refuses unconfirmed addresses unless the type allows it. The mail to the **old** address (AC-8.5 a, AC-9.5) must be addressed before the change replaces it; a person has only one address.
7. **`EmailSender.skipBeforeSend`** uses one counter for everything (`email_daily_count`); over the limit a mail is skipped, not delayed (US-2).
8. **`NotificationChannelGuard`** does not refuse a missing mail host today; AC-13.1 does. An unknown host name still starts (AC-13.7).
9. **No address field** in `InviteRequest`, in `LinkCommandService` (calls `inviteResident` without an address, about line 686), in "Add family member", and in `FirstSetupService.Input` (three values). `PersonDetails` shows no address to others (AC-9.2 changes it for the Society Admin).
10. **`OtpResponse`** returns the masked number the person typed; that stays. No address may be added to it.
11. **Whether the database refuses a new person without an address** while old rows may be empty is a design choice; AC-6.8 asks for the outcome.
12. **Earlier criteria this feature changes** (add dated remarks to those documents, do not rewrite them): F-002 AC-1.1 ("sent to that number"), AC-1.2 and BR-5 (5 → 10 minutes), AC-5.1 and AC-5.5 (invite form, text), AC-6.6 (a changed number: the code still goes to the address), AC-7.2 (address not freely editable), AC-8.3 and AC-8.5 (guard, catcher address), E-1, E-6, E-10, section 7; F-003 S-14, S-17, S-18 and the import column (optional → required); F-010 US-6 (confirmation also by login), AC-18.6 (one cap → classes), BR-9.
13. **B-017** keeps F-003 decision D-1 (the answer 409 for a number that is in HSP); only the limit and the records are added.
14. **Size.** 16 stories. My rough view, not an estimate: US-3 with US-4, US-8, US-9 and US-12 are each likely to exceed 2 developer days with web and phone. Proposed slices on the one branch: **0** US-1; **A** US-2; **B** US-3, US-4, US-5, US-13, US-14 (login by mail works locally); **C** US-6, US-7, US-10, US-11 (addresses exist); **D** US-8, US-9 (changes); **E** US-12 (limits); **End** US-15, US-16. Cut option if the Manager needs one: the known device of AC-12.3 (Q9), about 2 days.
15. **For the Manager:** DC-17 into B-007; the README list "Before any server" (AC-13.6) is new work of this feature and must match the Phase 1 phase-end checks.

## 14. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Feature is in the plan, dependencies Done | Done | Row F-025; F-002, F-003, F-010, F-012 Done |
| Each of the 12 entry conditions answered | Done | Section 12, first table |
| First story = B-081 then B-086; B-045 before the first code to a real host | Done | US-1, US-2, AC-1.6, AC-13.8 |
| Out of scope: SMS, F-012.1, advertisements | Done | Section 9 |
| Buildable with a test mail server; real-provider checks named, never passed | Done | US-16, section 3b |
| Only the four points of 2026-12-26 are called decided; every other question has a default "applied, to review" | Done | Section 10 (Q18 is open and not blocking) |
| The more secure default where safety and convenience conflict, with its cost | Done | Q1 to Q5, Q9, Q16, Q17, column "What it costs" |
| Today's behaviour from evidence | Done | Section 0 table, section 13 |
| No personal data, no secret | Done | Made-up names, `example.in` |
| Reuse check | Done | Section 11 |
| Not done here | — | Nothing was run or measured; the figures of limits and times are proposals, not test results |

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-27). Next: `architect`. Ready: yes.
