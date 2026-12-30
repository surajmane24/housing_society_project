# F-002 Authentication & roles: Requirements
**Author:** business-analyst · **Date:** 2026-12-11 · **Version:** 1.1 (Q1 to Q5 answered by the product owner on 2026-12-11, all as the proposed default; Q6 to Q13 not answered, defaults apply. Recorded by the architect; no story or AC changed)

**Version 1.2, 2026-12-11, architect:** new texts for AC-1.6, AC-1.8, BR-5, BR-6 and E-10 stand next to the old ones, marked *Proposed*. **Version 1.3, 2026-12-11, developer: the product owner answered Q14 with "Yes"; the new texts are accepted and replace the old ones.** No story or AC was added or removed.

## 1. Goal & business value
Every person in a society logs in with their own mobile number and a one-time code (OTP), with no password to remember or share. The committee decides who gets in, and each person sees and does only what their role allows.
Business value: this is the gate for all later features. Bills, payments and complaints (F-004 onwards) can only be built safely once the system knows who is asking, for which society, and in which role.

**Decision of the product owner, 2026-12-11, word for word:**
> "we will work on mobile and web together but for web we will verify with screeen shot but for the mobile this system not support the android studio we will check this after proper web app completion."

How it is applied here:
- The mobile screens are part of F-002 and are built together with the web screens.
- Web is verified with screenshots.
- Mobile is verified now only by automated tests. Checks that need a real phone are listed in section 3a as **deferred**. They are never reported as passed.

## 2. Roles affected
| Role | In F-002 |
|---|---|
| Society Admin | Logs in, invites and manages people, assigns roles |
| Treasurer, Committee member | Log in, view the people list, own profile |
| Resident – Owner, Resident – Tenant, Family member | Log in after an invite, own profile |
| Platform operator (the product owner's team, not an app role) | Creates the first society and its first admin (Q2) |
| Super Admin, Security guard | Not used yet: F-023 and F-014 |

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says otherwise. On mobile, "Then" is proven by automated tests with a simulated device; what they cannot prove is in section 3a.

### US-1 Log in with mobile number and OTP
As a society member I want to log in with my mobile number and a one-time code so that I need no password.
- **AC-1.1** Given my number is registered (status Invited or Active), When I enter it and ask for a code, Then exactly one 6-digit code is sent to that number and I see the code screen with my number masked (`+91 ******3210`).
- **AC-1.2** Given I received a code, When I enter it within 5 minutes, Then I am logged in and see my home screen with my name, my society and my roles.
- **AC-1.3** Given the number field, When I enter `9876543210`, `+91 98765 43210` or `09876543210`, Then all three are treated as the same number. When the number is not a valid Indian mobile number (10 digits, first digit 6 to 9), Then I see an error on the field and no code is sent. (Q10)
- **AC-1.4** Given a number that is unknown, deactivated, or whose invite was cancelled or expired, When someone asks for a code or enters one, Then the answers (status, text, tries left, waiting times) are the same as for a registered number, and no code is sent.
- **AC-1.5** Given a code, When I enter a wrong one, Then I see "wrong code" and the number of tries left. After the 5th wrong try that code no longer works, even if I then enter it correctly.
- **AC-1.6** Given a code that is older than 5 minutes, already used, or replaced by a newer one, When I enter it, Then login is refused and I can ask for a new code.
  - *Accepted by the product owner on 2026-12-11 (Q14, answer "Yes"). This text replaces the old text before it, which no longer applies:* Given a code that is older than 5 minutes or already used, When I enter it, Then login is refused and I can ask for a new code. Given I pressed "Send again", Then only the newest code works on this screen. Given somebody else, or I on another device, asked for another code for my number, Then my code still works on the screen where I asked for it, and the other code does not work there.
- **AC-1.7** Given I asked for a code, When less than 60 seconds have passed, Then "Send again" is disabled and shows a countdown, and a direct API request is refused too.
- **AC-1.8** Given a number or network address has reached a limit in BR-6, When another code is requested, Then it is refused with a message that says when to try again, and no code is sent.
  - *Accepted by the product owner on 2026-12-11 (Q14, answer "Yes"). This text replaces the old text before it, which no longer applies:* in addition: Given my network address has reached the limit for wrong codes in BR-6, When I ask for a code or enter one, also the right one, Then it is refused with a message that says when to try again and that another internet connection works. Devices that are already logged in notice nothing.
- **AC-1.9** Given one valid code, When it is sent twice at the same moment, Then only one login succeeds.

### US-2 Stay signed in and log out
As a society member I want to stay signed in on my own device and log out when I want so that daily use is easy and a shared computer stays safe.
- **AC-2.1** Given I am logged in, When I close and reopen the browser or the app within the limits of BR-8, Then I am still logged in.
- **AC-2.2** Given I keep using the app, also in two browser tabs at once, When my short-lived access runs out, Then it is renewed without my noticing, and no tab is logged out.
- **AC-2.3** Given my session has ended (BR-8), When I open a page, Then I see the login screen with "Please log in again", and after login I land on the page I wanted.
- **AC-2.4** Given I am logged in, When I log out, Then every further request with that session is refused, the device keeps no login data, and the browser's Back button shows no personal data.
- **AC-2.5** Given I am logged in on several devices, When I choose "Log out of all devices", Then all my sessions end, including this one.
- **AC-2.6** Given a renewal token that was already used, When someone uses it again later, Then it is refused and that session ends. (Two tabs renewing at the same moment, AC-2.2, must not trigger this.)
- **AC-2.7** Given I am not logged in, When I open any page other than login, Then I am sent to login; and when I call any API endpoint that is not listed as public, Then I get 401 in the standard error format.
- **AC-2.8** Given the login data on the device, When the Tester inspects it, Then on web no renewal token can be read by page scripts (so not in `localStorage` or `sessionStorage`), and on mobile it is written only to the phone's protected storage, never to ordinary app storage.

### US-3 Roles and permissions
As a Society Admin I want each role to have clear permissions so that nobody sees or changes what is not theirs.
- **AC-3.1** Given the permission table in section 4a, When each role calls each protected action through the API, Then allowed actions succeed and all others answer 403. One automated test covers every cell of the table. (Q5)
- **AC-3.2** Given my roles, When I open the home screen, Then the menu shows only what I may use, and opening a forbidden page by its address shows "You do not have access".
- **AC-3.3** Given I have two roles (for example Owner and Treasurer), When I log in once, Then I have the permissions of both, with no switching. (Q4)
- **AC-3.4** Given people in society A and society B, When a user of A asks for, lists, searches or changes a person of B, also with a known id, Then the answer is "not found" or an empty list, never B's data.
- **AC-3.5** Given an admin changes my roles, When I make my next request, Then the new permissions apply without a new login.
- **AC-3.6** Given a developer adds an endpoint without a permission rule and without marking it public, When the build runs, Then it fails.
- **AC-3.7** Given a developer adds direct database access that bypasses the society filter outside the approved list, When the build runs, Then it fails (SEC-1).
- **AC-3.8** Given a logged-in user creates or changes a record, When the record is saved, Then "created by / changed by" holds that user, no longer `system`.

### US-4 First society and first admin
As the platform operator I want a one-time set-up step so that the first Society Admin can log in and invite everyone else. (Q2)
- **AC-4.1** Given an empty system, When the operator runs the documented set-up step with a society name, an admin name and a mobile number, Then one society and one person with role Society Admin (status Invited) exist.
- **AC-4.2** Given the set-up was already done, When it runs again with the same or other data, Then nothing is created or changed and the operator sees "already set up".
- **AC-4.3** Given a missing name or an invalid number, When the set-up runs, Then it stops with a clear message and creates nothing.
- **AC-4.4** Given a running system, When anyone looks for the set-up through the web app or the API, Then there is no page and no endpoint for it.
- **AC-4.5** Given the set-up was done, When the first admin logs in with a code, Then the home screen shows the society name and the menu item "People".

### US-5 Admin invites a person
As a Society Admin I want to invite residents and committee members by mobile number so that only people we know get in.
- **AC-5.1** Given I am a Society Admin, When I enter name, mobile number and at least one role and save, Then the person appears in the people list as "Invited" with my name and the date.
- **AC-5.2** Given a resident role is chosen (Owner, Tenant, Family member), When I leave the flat label empty, Then I see an error on the field. For committee roles alone the flat label is optional. (Q3)
- **AC-5.3** Given the role list on the form, When I open it, Then it offers Society Admin, Treasurer, Committee member, Owner, Tenant and Family member, and not Super Admin or Security guard; a direct API request with those two is refused.
- **AC-5.4** Given the number already belongs to an Invited, Active or Deactivated person in my society, When I save, Then it is refused, with the name of that person and the hint to edit that entry instead.
- **AC-5.5** Given the invite is saved, When I choose "Copy invitation text", Then I get a ready text with the society name, the address of the app and "log in with this mobile number". It contains no code and no secret link. The system itself sends nothing. (Q6)
- **AC-5.6** Given I am invited, When I log in for the first time, Then I see a welcome screen where I check my name, choose my language and see the privacy note (Q11); after I confirm, my status is "Active".
- **AC-5.7** Given an invite is older than 30 days and unused, When the person tries to log in, Then AC-1.4 applies and the list shows "Invite expired"; When I renew the invite, Then it is valid for another 30 days.
- **AC-5.8** Given an unused invite, When I cancel it, Then the person cannot log in and is gone from the list, and I can invite the same number again later.

### US-6 Admin manages people
As a Society Admin I want to see everyone with access and change or remove it so that people who leave can no longer get in.
- **AC-6.1** Given people exist, When I open "People", Then I see name, masked number, flat label, roles and status, 20 per page, with search by name or number and filters by role and status.
- **AC-6.2** Given a person, When I add or remove roles and save, Then the list shows it and AC-3.5 applies. At least one role must remain.
- **AC-6.3** Given an Active person, When I deactivate them and confirm, Then their next request on any device is refused and they cannot log in (AC-1.4).
- **AC-6.4** Given a Deactivated person, When I reactivate them, Then they can log in again with the same roles.
- **AC-6.5** Given I am a Society Admin, When I try to deactivate myself or remove my own admin role, Then it is refused. Given two admins deactivate each other at the same moment, Then at least one active Society Admin remains.
- **AC-6.6** Given a person has a new number, When I change it and confirm, Then all their sessions end, the old number no longer works, and login works with a code sent to the new number. (Q8)
- **AC-6.7** Given another admin changed the same person after I opened the form, When I save, Then my change is refused with "someone changed this, please reload".
- **AC-6.8** Given a person was deleted in the database (soft delete), When they ask for a code or use an old session, Then both are refused. The build fails if a platform-level record type lacks the soft-delete rule (SEC-11).

### US-7 My profile
As a society member I want to see and correct my own details so that the committee has the right information.
- **AC-7.1** Given I am logged in, When I open "My profile", Then I see my name, mobile number, email, language, society, flat label and roles.
- **AC-7.2** Given my profile, When I change name, email or language and save, Then the new values show on web and mobile. (Q8)
- **AC-7.3** Given I chose Hindi or Marathi, When I log in on another device, Then the app opens in that language; texts without a translation show in English. (Q9)
- **AC-7.4** Given my profile, When I try to change my number, roles, flat label, status or society, also with a direct API request, Then they do not change.
- **AC-7.5** Given an empty name or an invalid email, When I save, Then I see an error on that field and nothing is saved.
- **AC-7.6** Given any role, When I ask for the profile of another person through the profile function, Then I only ever get my own.

### US-8 Safe by default and properly checked
As the product owner I want the login to be safe even when somebody makes a set-up mistake, and the open checks of F-001 done or clearly recorded, so that real resident data can be trusted to the system.
- **AC-8.1** (web) Given the production build of the web app, When I load the login page or any other page, Then the response has a content security policy that forbids embedding in other sites, `X-Content-Type-Options: nosniff` and a `Referrer-Policy`, and does not show `X-Powered-By`; all F-002 screens work without policy errors in the browser console (SEC-7).
- **AC-8.2** Given no environment setting at all, When the server is started from the built package, Then API docs are closed, no login shortcut works, and health shows only the status (SEC-2). The README's local start command still gives the developer the local mode.
- **AC-8.3** Given staging or production, When a fixed code, a "show me the code" option or the local code delivery is switched on, or no real way to send codes is set, Then the server refuses to start with a clear message.
- **AC-8.4** Given logins, failed logins and errors, When the Tester reads the logs and all API answers, Then no code and no token appears in the logs, mobile numbers are masked there, and no API answer contains a code.
- **AC-8.5** Given local development, When a code is requested, Then it can be read in the local mail catcher, so that the Tester can log in and take screenshots without sending an SMS. (Q1)
- **AC-8.6** (web) Given every screen in section 6, When the Tester opens it in Chrome at desktop width and at phone width (390 px), Then screenshots of the normal and the main error state are stored in this feature's `screenshots/` folder.
- **AC-8.7** (mobile) Given the mobile code, When CI runs, Then automated tests cover login, session, home, people and profile screens, and the app bundles for Android and iOS without errors.
- **AC-8.8** Given the new screens and messages, When I look at the code, Then every visible text comes from a translation key and the English file is complete.
- **AC-8.9** (= F-001 AC-1.6) Given a clean machine with only the prerequisites installed, When a person follows the README from start to finish, Then backend, web and the mobile development server run in under 30 minutes. The start and end times are recorded. Who and where: Q12. Until done, the status is "open, not tested".

## 3a. Device checks: DEFERRED, not passed
Needs a real phone. Product owner's decision of 2026-12-11: after the web app is complete. Who: the product owner holds the phone, the Tester writes the steps and records the result. No stage of F-002 may mark these as passed. The exact moment and the phones are in Q7.

| ID | Check | From |
|---|---|---|
| DC-1 | The starter/status screen runs on an Android phone and on the iPhone 13 and shows "Connected" | F-001 AC-7.3 |
| DC-2 | The Hindi and Marathi test lines show correctly, with no boxes or broken characters | F-001 AC-7.5 (phone part) |
| DC-3 | Full login on the phone: number keypad, code entry, pasting a code, keyboard does not cover the button | US-1 |
| DC-4 | Still logged in after the app was closed and the phone restarted; logged out stays logged out | AC-2.1, 2.4, 2.8 |
| DC-5 | Home, people, invite and profile screens are readable and usable on both phones | US-3, 5, 6, 7 |
| DC-6 | A code sent as a real SMS arrives and works (also needs the SMS provider, Q1) | US-1 |

DC-1 and DC-2 need the status screen of F-001, so it must stay reachable after the login screens are added.

## 4. Business rules
Numbers in BR-5 to BR-8 and BR-12 are proposals (Q8). The server must take them from settings, so they can change without new code.

| ID | Rule |
|---|---|
| BR-1 | Nobody sees or changes data of another society, on any path, including direct database access, jobs and reports (SEC-1). |
| BR-2 | If a server setting is missing, the system starts in the safe mode or does not start (SEC-2). No test shortcut, such as a fixed code, ever works in staging or production. |
| BR-3 | Only invited people can log in. There is no self-registration. |
| BR-4 | One mobile number is one person and one login. A person can have several roles in the same society (Q4). |
| BR-5 | A code has 6 random digits, is valid for 5 minutes, works once, and allows 5 tries. Only the newest code for a number works.<br>*Accepted by the product owner on 2026-12-11 (Q14, answer "Yes"). This text replaces the old text before it, which no longer applies:* A code has 6 random digits, is valid for 5 minutes, works once, and allows 5 tries. It works only on the screen that asked for it. A newer code for the same number does not make it useless. |
| BR-6 | Code requests: at least 60 seconds apart, at most 5 per number in 60 minutes, at most 10 per number in 24 hours, at most 30 per network address in 60 minutes. The limits also count requests for unknown numbers, and survive a server restart.<br>*Accepted by the product owner on 2026-12-11 (Q14, answer "Yes"). This text replaces the old text before it, which no longer applies:* in addition: at most 20 wrong codes per network address in 60 minutes and at most 60 in 24 hours. Over the limit, code requests and all codes from this address are refused, also correct ones. |
| BR-7 | Login answers never reveal whether a number is registered. |
| BR-8 | A session ends after 7 days without use on web, after 30 days without use on mobile, and 90 days after login in any case. |
| BR-9 | Logout, deactivation, a number change and a role change take effect with the person's next request. |
| BR-10 | Only a Society Admin invites people and changes access. |
| BR-11 | A society always has at least one active Society Admin. Admins cannot remove their own access; another admin does it. |
| BR-12 | An invite is valid for 30 days. |
| BR-13 | These events are recorded with who, when and for whom: set-up, invite, renew, cancel, role change, deactivate, reactivate, number change, login, failed login, logout. The records hold no codes or tokens. A screen for them is not in F-002. |
| BR-14 | Everything is refused unless it is explicitly allowed. Public without login are only: asking for a code, entering a code, renewing a session, and health. |

## 4a. Permission table (fixed in F-002, Q5)
Person-related rows always mean "in my own society". Later features add their own rows.

| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Own profile: view, change | Yes | Yes | Yes | Yes | Yes | Yes |
| Own sessions: log out, log out of all devices | Yes | Yes | Yes | Yes | Yes | Yes |
| People list and person details: view | Yes | Yes | Yes | No | No | No |
| See the full mobile number of a person | Yes | Yes | No | No | No | No |
| Invite, renew, cancel | Yes | No | No | No | No | No |
| Change roles, name, flat label or number of a person | Yes | No | No | No | No | No |
| Deactivate, reactivate | Yes | No | No | No | No | No |

The list shows masked numbers to everybody. The full number is on the person details, for the roles in the table.

## 5. Data (business view)
**Person**
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Name | Yes | 2 to 100 characters, any script | Set by the admin, corrected by the person |
| Mobile number | Yes | Indian mobile number, stored in one format with country code | Unique for all non-deleted persons. Changed only by an admin |
| Email | No | Valid email, up to 254 characters | Not verified in F-002 and not used for login |
| Language | Yes | English, Hindi, Marathi | Default English |
| Roles | Yes | At least one | Per society |
| Flat label | For resident roles | 1 to 30 characters, e.g. `A-302` | Text only until F-003 links it to a real flat (Q3) |
| Status | System | Invited, Invite expired, Active, Deactivated | |
| Invited by, invited on, valid until, first login, last login | System | Date and time | Shown in Asia/Kolkata time |

**Society:** name (required, 2 to 150 characters). All other details come with F-003.
**Login code and session:** kept only as long as needed. Codes and renewal tokens are never stored in readable form.

## 6. Screens & flows
Same screens on web and mobile. On web, one app for admins and residents; the menu depends on the role.

| # | Screen | Who | Content |
|---|---|---|---|
| S-1 | Login: number | Everyone | Number, "Send code", language choice, hint "No code? Ask your society's committee" |
| S-2 | Login: code | Everyone | 6 digits, "Log in", countdown and "Send again", "Change number" |
| S-3 | Welcome (first login) | Invited person | Check name, choose language, privacy note, "Continue" |
| S-4 | Home | Logged-in | Name, society, roles, menu |
| S-5 | People | Society Admin, Treasurer, Committee member | List, search, filters; "Invite" only for the Society Admin |
| S-6 | Invite | Society Admin | Name, number, roles, flat label, then "Copy invitation text" |
| S-7 | Person details | As S-5; actions only for the Society Admin | Details, roles, number, deactivate / reactivate, renew / cancel |
| S-8 | My profile | Logged-in | US-7, "Log out", "Log out of all devices" |
| S-9 | System status | As decided in the design | Starter screen of F-001, needed for DC-1 and DC-2 |

```
 S-1                          S-2                          S-5 (web)
+------------------------+   +------------------------+   +------------------------------------------+
| HSP           [English]|   | Code sent to           |   | People                        [+ Invite] |
| Mobile number          |   | +91 ******3210         |   | Search [______]  Role [v]  Status [v]    |
| +91 [______________]   |   | [_][_][_][_][_][_]     |   | Asha Patil  ******3210  A-302  Owner  Act|
| [      Send code     ] |   | [       Log in       ] |   | R. Kulkarni ******8841  B-101  Tenant Inv|
| No code? Ask your      |   | Send again in 0:42     |   | 1-20 of 84                        < 1 2 >|
| society's committee.   |   | Change number          |   +------------------------------------------+
+------------------------+   +------------------------+
```
Flow: invite saved (S-6) → admin shares the text → person logs in (S-1, S-2) → welcome (S-3, once) → home (S-4).

## 7. Notifications
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Code requested | Local mail catcher in F-002; SMS before real users (Q1) | The number that asked | "123456 is your HSP login code. Valid for 5 minutes. Do not share it with anyone." |
| Person invited | None from the system. The admin copies the text and shares it, e.g. on WhatsApp (Q6) | Invited person | "You are invited to <society> on HSP. Open <address> and log in with this mobile number." |

All other notifications belong to F-010.

## 8. Edge cases & errors
| # | Case | Expected |
|---|---|---|
| E-1 | Sending the code fails | The person sees the normal code screen (BR-7) and can send again after 60 seconds; the failure is in the log without the code |
| E-2 | No network, or server not reachable | Clear message; the number typed in stays; no blank page; the person is not logged out because of it |
| E-3 | Two family members share one mobile number | Only one login per number (BR-4). The second person cannot be invited until they have their own number |
| E-4 | The invited number already belongs to a person in another society | Refused with a neutral message that does not name the other society or person (Q4) |
| E-5 | A mobile number is given to a new owner by the telecom company | The admin deactivates the person or changes the number (AC-6.3, 6.6) |
| E-6 | The only Society Admin loses their number | No self-service in F-002. The operator corrects it with a documented procedure that is recorded (BR-13) |
| E-7 | Clock of the phone or PC is wrong | Validity of codes and sessions depends only on the server's clock |
| E-8 | Person is deactivated while filling in a form | Next request is refused, login screen is shown, nothing is saved |
| E-9 | Login page opened while logged in | Goes to the home screen |
| E-10 | Many wrong codes for someone else's number, to lock them out | Limits slow down new codes only; sessions that already exist keep working.<br>*Accepted by the product owner on 2026-12-11 (Q14, answer "Yes"). This text replaces the old text before it, which no longer applies:* Wrong codes from a stranger no longer use up the person's tries. **Still possible:** asking for codes again and again can block new logins of a number for up to 24 hours. This must be solved with the SMS work (F-025), before the first real user |

## 9. Out of scope
- Societies' details, wings, flats, real flat links, move-in and move-out, bulk import, owners adding their own family (F-003).
- Sending real SMS, and the SMS provider contract (Q1). WhatsApp (B-001).
- Notifications in general (F-010). Guard role and screens (F-014). Super Admin and adding more societies (F-023).
- A screen to configure permissions (Q5). Switching between societies (Q4).
- Password, email, social or fingerprint login. Profile photo (file upload arrives with F-007).
- Changing one's own mobile number. Screens for the event records of BR-13.
- App-store builds. Device checks (section 3a).

## 10. Open questions (for product owner)
"Needed before design" means the answer changes the data or the main flow. If you agree with all defaults, answer "defaults OK".

**Answers of 2026-12-11:** the product owner pasted back the table of suggested defaults and asked for the next step. The texts are word for word. "Not answered" is not an approval.

| # | Question | Proposed default | Needed before design | Answer |
|---|---|---|---|---|
| Q1 | How do real users receive the code, and who registers for it? Business SMS in India needs a registration of the sending organisation, the sender name and each message text on a telecom operator's platform (DLT). See the note below | SMS. In F-002 codes go only to the local mail catcher. You choose the organisation that registers and start the registration early. The real SMS connection is a separate piece of work before the first real user | **Yes** | "By SMS. For now, codes go only to a test mailbox on your PC; real SMS is separate work before the first real user". **Organisation for DLT, answered 2026-12-11, word for word: "my own company will register for the DLT but for now this doing for the full scale demo project".** The product owner's own company registers; the registration is not started and has no date, because the project is a full-scale demo for now. No rule is loosened by this: strict profiles still refuse to start without an SMS sender, and F-025 is still required before the first real user |
| Q2 | How are the first society and the first admin created? | One-time set-up step by your team, with only the society name (US-4) | **Yes** | "A one-time setup step that your team runs, with no public sign-up page" |
| Q3 | Flats do not exist before F-003. What does an invited resident belong to? | A text label such as `A-302`. F-003 links it to a real flat | **Yes** | "A text label such as A-302, linked to a real flat in F-003" |
| Q4 | Can one number have several roles, flats or societies? | Several roles in one society: yes. Several flats: with F-003. Several societies: not in F-002, but the design leaves room for it | **Yes** | "Several roles: yes. Several flats: in F-003. Several societies: not yet, but the design leaves room" |
| Q5 | The plan says committee and tenant permissions are "configurable". Is a fixed table enough now? | Yes, the fixed table in section 4a. Configuration becomes a later item in the plan | **Yes** | "Yes. Making it configurable comes later" |
| Q6 | How does an invited person hear about it? | The admin copies a text and shares it. The system sends nothing until SMS or F-010 exists | No | Not answered, default applies |
| Q7 | Phone checks: does "proper web app completion" mean milestone M1 (F-004 to F-012 on web)? May the iPhone 13 with Expo Go be used earlier? Do you have an Android phone? | M1. No phone check earlier unless you say so. My advice: allow a 10-minute iPhone check of DC-1 to DC-3 at the end of F-002, because font or network problems cost more to fix later | No | **Answered 2026-12-11, word for word: "yes to the iPhone check after the fix round".** The 10-minute iPhone 13 check with Expo Go is allowed after the fix round; steps in `03-dev-notes.md`, section "iPhone check". Not done yet, no DC item is passed |
| Q8 | Are the limits (BR-5, 6, 8, 12) right? May only an admin change a mobile number? | Yes to both | No | Not answered, default applies |
| Q9 | Should the new screens be translated to Hindi and Marathi now? | English now. Hindi and Marathi fall back to English until you provide or approve the texts | No | **Answered 2026-12-11, word for word: "Hindi and Marathi texts after part B".** English stays as the fallback for now; the texts are handled in one go after slice B. **Not decided:** who writes the Hindi and Marathi texts (open, for after slice B). No translations written; AC-7.3 stays "partly" |
| Q10 | Do some owners live abroad and have only a foreign number? | Indian numbers only in F-002 | No | Not answered, default applies |
| Q11 | Who writes the privacy note and what does it say? India's data protection rules (DPDP Rules 2025) come into force in phases; see the note below | A short neutral placeholder with "what we store and why". You supply the final text before the first real user | No | Not answered, default applies |
| Q12 | Who does the timed clean-machine setup (AC-8.9), and on which machine? | You or a helper, on a PC that never had the project. Without such a PC it stays open | No | Not answered, default applies |
| Q13 | "Mobile and web together": I included all screens on mobile, also People and Invite for admins. Is that what you want? | Yes, all screens on both. Leaving People and Invite out of mobile until M2 would make F-002 smaller | No | **Answered 2026-12-11, word for word: "People and Invite on mobile now".** Matches the default; no story, AC or design task changes (T-18 stays as planned) |
| Q14 | Added in the fix round. Do you agree with two changed login rules? (1) A code works only on the screen where it was asked for, and a newer code no longer cancels it. Today a stranger who knows a number can make that person's code useless. (2) After 20 wrong codes in an hour, or 60 in a day, from one internet connection, nobody on that connection can log in with a code until the waiting time is over. People who are already logged in notice nothing. Today somebody can guess codes for many residents without a limit per connection | Yes to both | **Needed before the fix round (FR-1 to FR-11)** | **Answered 2026-12-11, word for word: "Yes"** (written into point 3 of the start prompt of the developer; the question covered both rules, so it means yes to both). The new rule texts in AC-1.6, AC-1.8, BR-5, BR-6 and E-10 are accepted |

**Note on Q1** (web search, 2026-12-11; I saw search summaries, not the full pages):
- The steps are confirmed by the regulator: register the organisation, the sender name and the message template, then send ([TRAI, advice to senders](https://trai.gov.in/advice-to-senders)).
- Vendors name about 2 to 7 working days for the organisation, 1 to 3 for the sender name and 1 to 7 for each template ([EnableX guide](https://www.enablex.io/insights/a-step-by-step-guide-to-dlt-registration/), [Plivo](https://www.plivo.com/docs/sms/concepts/dlt-registration-process)). Plan two to four weeks. Fees differ between the sources; ask the operator.
- A PAN is needed. Operators differ on further documents ([Exotel](https://developer.exotel.com/docs/sms-support/dlt-entity-registration)). An approved text cannot be edited, so fix the message text in section 7 before registering.
- Not confirmed: whether WhatsApp codes avoid this registration.

**Note on Q11:** the government announced an 18-month phased introduction in November 2025 ([press note](https://static.pib.gov.in/WriteReadData/specificdocs/documents/2025/nov/doc20251117695301.pdf)). Secondary sources give May 2027 for most duties. I did not confirm this in the official text; please ask a legal adviser before real residents use the system.

## 11. Reuse notes
Reuse check: searched the registry and the code of all four parts. No login, user, role or society code and no business table exists.

| Need | Existing candidate | Decision |
|---|---|---|
| Refuse by default, public paths, 401 and 403 answers | `SecurityConfig`, `HspSecurityProperties`, problem handlers | Extend, never replace |
| Current society for each request | `SocietyContext`, `SocietyTenantResolver` | Reuse; fill it from the login |
| Who created / changed | Auditor in `JpaConfig` (returns `system`) | Extend with the logged-in user |
| Records, soft delete, "someone changed this" | `AuditedEntity`, `BaseEntity`, `HspRepository` | Reuse; extend the build rule to `AuditedEntity` (SEC-11) |
| Errors | `GlobalExceptionHandler`, `ErrorCode`, message files in en, hi, mr | Extend with the new codes |
| People list | `PageQuery`, `PageResponse`, `@SortableFields` | Reuse as-is |
| API calls with login | `createHspClient` (`getAccessToken`), `ApiError`, `useHealth` pattern | Extend with session renewal, once for both apps |
| Form rules | `packages/shared/validation` | Add number, code, invite and profile rules, used by both apps |
| Texts, dates | `createI18n`, locale files, `formatDateTime` | Reuse; add keys |
| List and form components | `DataTable / ListPage`, `FormBuilder`, `ListScreen` are planned for F-003 | The People screen needs them now. The Architect decides whether to create the generic version in F-002; no one-off copy |
| Current user helper | `CurrentUser / SocietyScope` (planned, F-002) | Create new (generic); all later features use it |
| Sending codes | `NotificationService` (planned, F-010) | Small exchangeable sender for codes only; F-010 can take it over |
| Tests | `AbstractIntegrationTest`, `MutableClock`, `ArchitectureRulesTest` | Reuse; `MutableClock` for expiry and limits |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| Mobile-number OTP login | US-1, BR-3 to BR-7 |
| JWT + refresh, logout | US-2, BR-8, BR-9 |
| Roles & permissions | US-3, US-6, section 4a |
| Invite resident by admin | US-5, US-4 (first admin) |
| Profile | US-7 |
| F-001 AC-7.3, AC-7.5 (phone part) | DC-1, DC-2 (deferred) |
| F-001 AC-1.6 | AC-8.9, Q12 |
| SEC-1 | BR-1, AC-3.4, AC-3.7; row-level security is a decision for the Architect |
| SEC-2 | BR-2, AC-8.2, AC-8.3 |
| SEC-7 | AC-8.1, AC-2.8 |
| SEC-11 | AC-6.8 |
| B-003 | No story; proposed first developer task, see `HANDOFF.md` |
| Mobile and web together, web by screenshots, phone later | Section 1, section 3a, AC-8.6, AC-8.7, Q7, Q13 |
| Gaps noted by the Manager (OTP sender, first society, flat link, several roles, configurable permissions) | Q1 to Q5 |

## 13. Size and proposed split
8 stories, the agreed maximum. My rough view, not an estimate: with web and mobile together, US-1, US-2, US-5 and US-6 are each likely to exceed 2 developer days. If the Architect's estimate confirms this, I propose two slices on the same branch, each usable on its own:
- **Slice A, "log in safely":** US-1, US-2, US-3, US-4, US-8
- **Slice B, "people":** US-5, US-6, US-7

The Manager decides.

## 14. Self-verification
| Instruction | Status | Evidence |
|---|---|---|
| Five scope points | ✅ | Section 12 |
| Every "Carried into F-002" row | ✅ written down, ⚠️ phone checks deferred and AC-8.9 open by decision | Section 12, section 3a |
| At most 8 stories, or a split | ✅ | 8 stories, split in section 13 |
| OTP limits as rules with numbers | ✅ | BR-5, BR-6 |
| Business questions not decided here | ✅ | Q1 to Q13, each with a default. Q1 to Q5 answered on 2026-12-11 |
| Product owner's answer word for word | ✅ | Section 1 |
| Reuse check | ✅ | Section 11 |

## Remark 2026-12-27 (architect, F-025 design): what F-025 changes here
Nothing above is rewritten. F-025 "Login codes by e-mail" (`docs/features/F-025-login-codes-by-email/01-requirements.md` and `02-design.md` section 7.5, ADR-006 amendment of 2026-12-27) changes these points once it is built:
- **AC-1.1, section 7, E-1:** the code is mailed to the person's registered e-mail address, not sent to the number. The login proves that somebody reads that mailbox.
- **AC-1.2, BR-5:** a code is valid 10 minutes (was 5). New: it works only while the address it was mailed to is still the person's address.
- **AC-5.1, AC-5.5:** the invite form asks for an e-mail address (required); the invitation text names it.
- **AC-6.6, E-6:** after a number change the code still goes to the same address; known devices are forgotten; for a committee person the other Society Admins get an inbox item.
- **AC-7.2:** the profile no longer saves an e-mail address; a change needs a code from the current and from the new mailbox (F-025 US-8).
- **AC-8.3:** a strict start asks for real e-mail delivery, not for a sender "that reaches real phones". **AC-8.5:** no sender for the mail catcher and no address built from a number exist any more; tests read the code at the person's registered address.
- **E-10, BR-6:** new limits per number and network address, and a reserve for a known device (F-025 US-12). What stays possible is written in F-025 design 7.2.
- **SEC-29 (B-014):** at most 50 invites, renewals, number and address changes per admin and hour.
All of this rests on defaults that are applied and not approved by the product owner, except his four decisions of 2026-12-26.

## ▶ START NEXT AGENT
See the block at the end of the latest note in `HANDOFF.md`. Next: **You, the product owner** (Q1 to Q5), then `architect`.
