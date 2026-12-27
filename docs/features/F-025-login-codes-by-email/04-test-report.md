# F-025 Login codes by e-mail: Test report
**Author:** tester · **Date:** 2026-12-27 · **Build/commit:** `912d9a79` (product), `5dde6dfb` (with my tests) · **Round:** 1, full

## Verdict: PASS WITH MINOR ISSUES

132 criteria: **129 passed, 3 partly (AC-8.3, AC-12.3, AC-12.11), 0 failed, 0 not run.** Two defects, both Minor: BUG-1 and BUG-2. Nothing blocks the next stage.

**For the Manager to look at:** BUG-1 can also hit the only Society Admin, and this goes further than E-10 and Q9 accept. I rate it Minor because several things must come together (section 2). If you rate it higher, it goes back to the developer.

Not run, and not counted as passed: OC-1 to OC-8, DC-15, DC-17 (section 6).

## 1. AC coverage

How: **API / operator** = calls and commands of my own against my own stack (the jar, PostgreSQL, a test mail server). **E2E** = Chrome on the production build. **automated** = a test run by me on this computer; the names say whether it is mine (`LoginEmailTesterIT`, `UpgradeFromMainTesterIT`, `login-email-tester.spec.ts`) or the developer's. **manual** = code, commits, logs or README read.

| AC | Test cases | Type | Result | Evidence |
|---|---|---|---|---|
| AC-1.1 | TC-AC-1.1-1 | automated | ✅ | Order of the two steps put back in a copy: test red; as built: green. Code read |
| AC-1.2 | TC-AC-1.2-1 | automated | ✅ | `SendTaskOrderTest`: with the old order 2 of 2 red, as built 2 of 2 green, both runs by me |
| AC-1.3 | TC-AC-1.3-1 | manual | ✅ | The record of 20 of 20 rounds for both classes is in the developer notes 2.3. I did not repeat the 20 rounds; both classes were green in every CI run I looked at |
| AC-1.4 | TC-AC-1.4-1 | manual | ✅ | CI 52008152128 read: "Cache restored from key" with the older key after a changed `pom.xml` |
| AC-1.5 | TC-AC-1.5-1 | manual | ✅ | The same log read: no answer 429 in the log; `e2e` has the download step |
| AC-1.6 | TC-AC-1.6-1 | manual | ✅ | `422298b5`, then `077fe4c1`, both before `3a87ef27`; CI 52003308521 on `077fe4c1` green in four jobs. It ended 02:05, the next commit is of 02:11 (India) |
| AC-2.1 | TC-AC-2.1-1 | automated | ✅ | `MailBudgetIT` run; counters LOGIN and ACCOUNT seen apart on my own stack |
| AC-2.2 | TC-AC-2.2-1 | API / operator | ✅ | Class OTHER full, login code arrives |
| AC-2.3 | TC-AC-2.3-1 | API / operator | ✅ | Class ACCOUNT full, login code and other mails go |
| AC-2.4 | TC-AC-2.4-1 | API / operator | ✅ | Class LOGIN full: same answer, no mail. `LoginEmailTesterIT`: the 1,000th goes, the next does not. Log lines: `MailBudgetIT` |
| AC-2.5 | TC-AC-2.5-1 | API / operator | ✅ | The 10th login mail of an hour goes, the 11th does not; confirmation codes 3 an hour; only a hash stored |
| AC-2.6 | TC-AC-2.6-1 | automated | ✅ | `MailBudgetIT`, `EmailDeliveryIT` run |
| AC-2.7 | TC-AC-2.7-1 | automated | ✅ | `MailBudgetIT`, `LimitsAcrossServersIT` run (second set of services on one database) |
| AC-2.8 | TC-AC-2.8-1 | automated | ✅ | `LoginEmailTesterIT`: full at 23:59:30 in India, free at 00:00:40 |
| AC-2.9 | TC-AC-2.9-1 | automated | ✅ | `ChannelSetupTest` run; line seen in my start log. That the sum fits a provider is OC-3, not run |
| AC-3.1 | TC-AC-3.1-1 | API / operator | ✅ | One mail, one code, only the registered address |
| AC-3.2 | TC-AC-3.2-1 | API / operator | ✅ | Text read: code, minutes, name, society, both warnings; no link, no number; sender "Green Meadows Society via HSP". Also `login-email-tester.spec.ts` |
| AC-3.3 | TC-AC-3.3-1 | automated | ✅ | `LoginEmailTesterIT`: good after 9:55, dead at 10:00. Once only, 5 tries, only its own screen: live |
| AC-3.4 | TC-AC-3.4-1 | API / operator | ✅ | Own change, admin, operator: the open code is refused. Race: `ChangeRaceIT` run. Browser: `login-email-tester.spec.ts` |
| AC-3.5 | TC-AC-3.5-1 | API / operator | ✅ | Mail server stopped: answer in 38 ms, one line `NO_CONNECTION` 20 s later, nothing arrives later, a new request works. Time limits: `LoginCodeSendIT` |
| AC-3.6 | TC-AC-3.6-1 | API / operator | ✅ | Seen under load with a slow mail server: "1 login codes were not sent: the queue was full". Once a minute: `LoginCodeDispatcherTest` |
| AC-3.7 | TC-AC-3.7-1 | E2E | ✅ | All browser and black-box logins read the code at the registered address |
| AC-3.8 | TC-AC-3.8-1 | API / operator | ✅ | People who read Hindi or Marathi get English, because the drafts are not approved. `login-email-tester.spec.ts`. With an approved text: `LoginCodeMailpitIT` |
| AC-3.9 | TC-AC-3.9-1 | API / operator | ✅ | All switches off: the code comes; no inbox item, no push |
| AC-3.10 | TC-AC-3.10-1 | API / operator | ✅ | Deactivated, expired: no mail, same answer |
| AC-3.11 | TC-AC-3.11-1 | automated | ✅ | `LoginCodeDispatcherTest.aStopEmptiesTheQueues` run; no code is stored that could be sent (table read) |
| AC-4.1 | TC-AC-4.1-1 | API / operator | ✅ | Kinds a to f compared: status, fields, headers and text are the same. Kind g: the queue is full only after the answer (code) |
| AC-4.2 | TC-AC-4.2-1 | E2E | ✅ | Text and masked number seen; no part of an address on the screen or in an answer |
| AC-4.3 | TC-AC-4.3-1 | API / operator | ✅ | 5 kinds x 200, mail server 3 s slow: medians 20.6 to 21.8 ms, spread 1.1 ms, longest 57.5 ms, also with a device mark |
| AC-4.4 | TC-AC-4.4-1 | API / operator | ✅ | Same count and same refusal for known and unknown numbers |
| AC-4.5 | TC-AC-4.5-1 | API / operator | ✅ | Same wrong-code answer with tries left for all kinds; medians 21.4 to 23.6 ms |
| AC-4.6 | TC-AC-4.6-1 | E2E | ✅ | Hint seen in three languages, the same for every number |
| AC-4.7 | TC-AC-4.7-1 | API / operator | ✅ | Address of another society is accepted without a word; no refusal shows a stored address. `SharingRulesIT` run |
| AC-4.8 | TC-AC-4.8-1 | API / operator | ✅ | Answers and the log of both kinds compared: no difference; `LoginCodeResolver` read. The security tester repeats it |
| AC-5.1 | TC-AC-5.1-1 | API / operator | ✅ | First login with an address that is not confirmed |
| AC-5.2 | TC-AC-5.2-1 | API / operator | ✅ | Confirmed by the login, record with path "login"; a wrong code confirms nothing |
| AC-5.3 | TC-AC-5.3-1 | automated | ✅ | `EmailDeliveryIT` run |
| AC-5.4 | TC-AC-5.4-1 | API / operator | ✅ | Code with another request id or number refused; the mail holds neither number nor link |
| AC-5.5 | TC-AC-5.5-1 | API / operator | ✅ | "Confirmed" after the login; the old confirmation still works for a session of before the upgrade |
| AC-6.1 | TC-AC-6.1-1 | E2E | ✅ | Form in three languages, API refuses it too |
| AC-6.2 | TC-AC-6.2-1 | API / operator | ✅ | New person needs an address; an address together with an existing person is refused, stored one unchanged |
| AC-6.3 | TC-AC-6.3-1 | API / operator | ✅ | Family by a resident and by the admin; form seen |
| AC-6.4 | TC-AC-6.4-1 | API / operator | ✅ | Row errors for a missing and a wrong address; existing people unchanged and counted; no stored address shown |
| AC-6.5 | TC-AC-6.5-1 | API / operator | ✅ | Template downloaded: the instructions say REQUIRED (the column head itself is only "Email") |
| AC-6.6 | TC-AC-6.6-1 | API / operator | ✅ | Missing and invalid: NOT DONE, exit code 2, nothing created; valid: masked |
| AC-6.7 | TC-AC-6.7-1 | automated | ✅ | `EmailAddressTest`, `PersonEmailTest`, `email.test.ts` run; bad addresses through the API |
| AC-6.8 | TC-AC-6.8-1 | automated | ✅ | `EveryWayToCreateAPersonIT` read and run; the operator command live; the database refuses it too |
| AC-6.9 | TC-AC-6.9-1 | E2E | ✅ | Text read in the three languages and on the screen; no address, no code |
| AC-7.1 | TC-AC-7.1-1 | API / operator | ✅ | Same answer, no mail |
| AC-7.2 | TC-AC-7.2-1 | E2E | ✅ | Notice and button seen at 390 and 1280 px, three languages |
| AC-7.3 | TC-AC-7.3-1 | E2E | ✅ | Question seen, "Cancel" stays logged in |
| AC-7.4 | TC-AC-7.4-1 | API / operator | ✅ | One code, saved and confirmed; inbox item and record after the upgrade test |
| AC-7.5 | TC-AC-7.5-1 | E2E | ✅ | States, filter and the count for the Society Admin only |
| AC-7.6 | TC-AC-7.6-1 | API / operator | ✅ | Set by the admin, code arrives, login works |
| AC-7.7 | TC-AC-7.7-1 | API / operator | ✅ | After the upgrade: 12 people and 1 society, equal to my own count; no name or number |
| AC-7.8 | TC-AC-7.8-1 | API / operator | ✅ | `change-email` gives the only Society Admin another address; no way through the API found |
| AC-8.1 | TC-AC-8.1-1 | API / operator | ✅ | `PUT /me` with another address changes nothing; not editable on the screen |
| AC-8.2 | TC-AC-8.2-1 | API / operator | ✅ | New address before the first code: refused. 4, 3, 2, 1 tries, the 5th right. `LoginEmailTesterIT`: 14:55 works |
| AC-8.3 | TC-AC-8.3-1 | API | ⚠️ partly | The change itself works. **BUG-2:** the second code is refused earlier than the 15 minutes shown, when the proof of step 1 ends first |
| AC-8.4 | TC-AC-8.4-1 | API / operator | ✅ | Stopped, timed out, tries used up: old address stays. `LoginEmailTesterIT`, `login-email-tester.spec.ts` |
| AC-8.5 | TC-AC-8.5-1 | API / operator | ✅ | Three messages read; no mail shows the other address |
| AC-8.6 | TC-AC-8.6-1 | API / operator | ✅ | Other session ended, own stays, open login code dead |
| AC-8.7 | TC-AC-8.7-1 | automated | ✅ | Other session refused; `LoginEmailTesterIT`: ends after 15 minutes; a renewed session goes on |
| AC-8.8 | TC-AC-8.8-1 | E2E | ✅ | Text seen in three languages; no way round step 1 found |
| AC-8.9 | TC-AC-8.9-1 | API / operator | ✅ | Three starts, the fourth is 429 with the time; `login-email-tester.spec.ts` in three languages |
| AC-8.10 | TC-AC-8.10-1 | API / operator | ✅ | Same address: nothing to change, no mail; rule of US-11 only after the proof |
| AC-8.11 | TC-AC-8.11-1 | API / operator | ✅ | Empty value refused |
| AC-8.12 | TC-AC-8.12-1 | API / operator | ✅ | Admin changes it in between: own change dead. Two at once: `MyLoginEmailIT` run. Role, number or access changed in between: `LoginEmailTesterIT` |
| AC-9.1 | TC-AC-9.1-1 | API / operator | ✅ | Each role called: Society Admin 200, others 403, other society 404 |
| AC-9.2 | TC-AC-9.2-1 | API / operator | ✅ | Full address only for the Society Admin |
| AC-9.3 | TC-AC-9.3-1 | E2E | ✅ | Tick needed on the screen and in the API |
| AC-9.4 | TC-AC-9.4-1 | API / operator | ✅ | Not confirmed, sessions, open code and open change dead |
| AC-9.5 | TC-AC-9.5-1 | API / operator | ✅ | Mails and inbox item read. The old code on the login screen: `login-email-tester.spec.ts` |
| AC-9.6 | TC-AC-9.6-1 | API / operator | ✅ | Other admin told of a changed address and of a changed number, without either; the actor is not told |
| AC-9.7 | TC-AC-9.7-1 | API / operator | ✅ | Refused with the hint; link seen |
| AC-9.8 | TC-AC-9.8-1 | API / operator | ✅ | 400 |
| AC-9.9 | TC-AC-9.9-1 | API / operator | ✅ | Old version: 409 |
| AC-9.10 | TC-AC-9.10-1 | API / operator | ✅ | Counts, and a record with hashes |
| AC-9.11 | TC-AC-9.11-1 | automated | ✅ | jest on the phone code. On a real phone: DC-17, not run |
| AC-10.1 | TC-AC-10.1-1 | API / operator | ✅ | Run on an empty database, twice |
| AC-10.2 | TC-AC-10.2-1 | API / operator | ✅ | Masked output, sessions ended, mails, record "operator" |
| AC-10.3 | TC-AC-10.3-1 | API / operator | ✅ | Expired admin renewed for 30 days; other role, active admin and unknown number refused |
| AC-10.4 | TC-AC-10.4-1 | API / operator | ✅ | NOT DONE, exit code, nothing changed |
| AC-10.5 | TC-AC-10.5-1 | API / operator | ✅ | "Accepted" with a server, `NO_CONNECTION` without; the mail has no code |
| AC-10.6 | TC-AC-10.6-1 | API / operator | ✅ | No port opened; without mail server the change is made and it says that no message was sent, also in the profile prod |
| AC-10.7 | TC-AC-10.7-1 | manual | ✅ | README read: three cases, command, call-back rule, date and case |
| AC-11.1 | TC-AC-11.1-1 | API / operator | ✅ | Two people, one address |
| AC-11.2 | TC-AC-11.2-1 | API / operator | ✅ | Four share it, the fifth is refused |
| AC-11.3 | TC-AC-11.3-1 | API / operator | ✅ | All directions refused with the hint; role given while a change is open: `LoginEmailTesterIT` |
| AC-11.4 | TC-AC-11.4-1 | automated | ✅ | `LoginEmailTesterIT`: both names, codes not mixed; `CodeMixIT` run |
| AC-11.5 | TC-AC-11.5-1 | automated | ✅ | Upper case counts as the same; `EmailAddressTest` run |
| AC-11.6 | TC-AC-11.6-1 | API / operator | ✅ | Row errors, also between rows of one file |
| AC-11.7 | TC-AC-11.7-1 | API / operator | ✅ | Admin sees it on the field; own change only after the proof |
| AC-11.8 | TC-AC-11.8-1 | E2E | ✅ | Seen on S-3 and S-62 |
| AC-12.1 | TC-AC-12.1-1 | automated | ✅ | Live 5 an hour, 60 s, 30 per address; `LoginEmailTesterIT`: 10 and 11 of a day, pause, end of each window, midnight changes nothing |
| AC-12.2 | TC-AC-12.2-1 | API / operator | ✅ | 3 of one address, then 429, another address goes on; 5 a day: `KnownDeviceIT` and `CodeLimitIT` in CI |
| AC-12.3 | TC-AC-12.3-1 | API | ⚠️ partly | Works for the last person of a device: 3 codes, protected cookie, dead after a change by somebody else. **BUG-1:** the person who logged in on the same device before him has no reserve |
| AC-12.4 | TC-AC-12.4-1 | API / operator | ✅ | 10 and 3 more accepted in a day; 10 an hour for a mailbox |
| AC-12.5 | TC-AC-12.5-1 | API / operator | ✅ | Same refusal for known and unknown numbers |
| AC-12.6 | TC-AC-12.6-1 | API / operator | ✅ | 20 wrong codes, then 429 |
| AC-12.7 | TC-AC-12.7-1 | API / operator | ✅ | 50 of five kinds, the 51st refused, one record; `LoginEmailTesterIT`: the 50th goes, free again when the oldest is an hour old; import not counted |
| AC-12.8 | TC-AC-12.8-1 | API / operator | ✅ | 5 refused, 10 added, then the same answer for every number |
| AC-12.9 | TC-AC-12.9-1 | API / operator | ✅ | 5 `FAMILY_ADD_REFUSED`, 1 `FAMILY_ADD_LIMIT_REACHED`, no number |
| AC-12.10 | TC-AC-12.10-1 | automated | ✅ | `LimitsAcrossServersIT` run; counters are rows of the database; all figures are settings |
| AC-12.11 | TC-AC-12.11-1 | API | ⚠️ partly | Written in requirements section 8 (E-10) and developer notes 12.9. The part in the security report is the next stage. BUG-1 is not in E-10 |
| AC-13.1 | TC-AC-13.1-1 | API / operator | ✅ | Started the jar as prod, staging and without a profile: every missing setting listed, no value shown; local address, no encryption, bad From refused |
| AC-13.2 | TC-AC-13.2-1 | API / operator | ✅ | Prod with delivery to the catcher: does not start |
| AC-13.3 | TC-AC-13.3-1 | API / operator | ✅ | Prod with complete mail settings starts |
| AC-13.4 | TC-AC-13.4-1 | API / operator | ✅ | Local starts with the test mail server |
| AC-13.5 | TC-AC-13.5-1 | API / operator | ✅ | `change-email` in prod without mail settings runs |
| AC-13.6 | TC-AC-13.6-1 | API / operator | ✅ | Line read in the log; README list read, all named items there |
| AC-13.7 | TC-AC-13.7-1 | API / operator | ✅ | Unknown host: starts, error line "login codes cannot be sent: mail host not found" |
| AC-13.8 | TC-AC-13.8-1 | manual | ✅ | **Confirmed.** Slice A `3a87ef27` to `de5c50a0` (02:11 to 02:51) is an ancestor of `5fe9abf9` (04:01), the first commit with the sender |
| AC-14.1 | TC-AC-14.1-1 | API / operator | ✅ | Tables read: hashes only |
| AC-14.2 | TC-AC-14.2-1 | automated | ✅ | `NoSecretAnywhereIT` (all loggers at TRACE, tables, answers) read and run; my own log searched. The security tester repeats it |
| AC-14.3 | TC-AC-14.3-1 | API / operator | ✅ | No login code in the log; messages about a change with a masked address |
| AC-14.4 | TC-AC-14.4-1 | API / operator | ✅ | Log and records searched: masked or hashed only |
| AC-14.5 | TC-AC-14.5-1 | API / operator | ✅ | Only `NO_CONNECTION`; text of the server: `NoSecretAnywhereIT` |
| AC-14.6 | TC-AC-14.6-1 | API / operator | ✅ | Records of all paths read (self, admin, operator, import, login), hashes for old and new |
| AC-14.7 | TC-AC-14.7-1 | automated | ✅ | `LoginCodeMailTest` run; no copy in the test mail server |
| AC-15.1 | TC-AC-15.1-1 | manual | ✅ | Each of the commits that touch texts changes the three languages; hi and mr are drafts |
| AC-15.2 | TC-AC-15.2-1 | E2E | ✅ | I made and looked at the pictures of my own run (390 px in the three languages, 1280 px samples); the committed set in `screenshots/` has 152 files |
| AC-15.3 | TC-AC-15.3-1 | automated | ✅ | CI `frontend`: tests and bundles for Android and iOS; mobile suite run by me. DC-15 and DC-17 not run |
| AC-15.4 | TC-AC-15.4-1 | E2E | ✅ | The five flows run by me and in CI |
| AC-15.5 | TC-AC-15.5-1 | manual | ✅ | Web `type=email` and digits; phone `email-address`. Seen on a real phone: DC-17, not run |
| AC-15.6 | TC-AC-15.6-1 | automated | ✅ | `LoginCodeMailpitIT`, `AddressChangedMailpitIT`, `AccountTextsTest` run |
| AC-16.1 | TC-AC-16.1-1 | API / operator | ✅ | Nothing above needed a provider, a domain or a phone |
| AC-16.2 | TC-AC-16.2-1 | manual | ✅ | All listed as not run (section 6) |
| AC-16.3 | TC-AC-16.3-1 | manual | ✅ | README "Mail provider" read |
| AC-16.4 | TC-AC-16.4-1 | API / operator | ✅ | Own calls per role; `LoginEmailMatrixIT` run |
| AC-16.5 | TC-AC-16.5-1 | API / operator | ✅ | 404 or empty for another society; `OtherSocietyIT` run |
| AC-16.6 | TC-AC-16.6-1 | API / operator | ✅ | 50 codes in 30 s, mail server 3 s slow: 95 % under 51.5 ms, longest 69.7 ms; `GET /me` 33.8 ms with load, 35.7 before and 30.8 after |

### The upgrade from the version on the main branch
A database was made and filled with the jar of `housing_society_1` (V28), then started with the jar of F-025. V29 to V33 ran in 0.3 seconds. Among the data: people without an address, addresses that break the new format, five people on one address, a Treasurer who shares his address, open sessions, an open login code, an open confirmation code.

- Nobody lost an address, a role or a session. The renewal of old sessions works.
- An old login code is refused; an old confirmation code still works.
- People whose old data breaks a new rule can still be edited. The rules count when an address is set.
- The two start lines (people without a usable address, societies without a reachable admin) equal my own count.

## 2. Defects
| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| BUG-1 | Minor (Manager to confirm) | On a shared device only the last person keeps the reserve of the known device (AC-12.3) | 1. The Society Admin logs in on a browser. 2. Another person logs in on the same browser. 3. Strangers use up the ten codes of the admin's number. 4. The admin asks for a code on that browser | 202: he logged in on this device within 90 days | 429, up to about 23 hours to wait. The device holds one mark, and the second login replaced it. With the old mark the answer is 202. On the phone the same, from reading the code | `KnownDevices.issueOrRefresh`, `DeviceCookie`, `mobile/src/lib/secureTokenStore.ts` |
| BUG-2 | Minor | The code from the new mailbox can end before the 15 minutes that the screen and the mail promise (AC-8.3) | 1. Prove the current address. 2. Wait 14 minutes 30 seconds. 3. Enter the new address, get the code. 4. Enter it 31 seconds later | The code works for 15 minutes | 409 "Please start again". The proof of step 1 is over, so the whole change starts again and one of the 3 starts of the day is used | `DefaultAddressProofs`, text `changeEmail.validFor`, the mail of the new address |

**BUG-1, when it hurts.** All of this at once: a stranger with two or more network addresses attacks this number; the person is logged out; somebody else was the last to log in on his device; and he has no other known device. No data is shown and nobody else gets in. The developer's test `anotherPersonOnTheSameDeviceGetsHisOwnMark` fixes this behaviour on purpose, but neither the design nor "Known limits" names the consequence, and E-10 speaks only of "a device he never used before". `knownGap_bug1_onASharedBrowserOnlyTheLastPersonKeepsTheReserve` records it.

**BUG-2, a contradiction.** AC-8.7 (the proof lasts 15 minutes) and AC-8.3 (the code lasts 15 minutes) cannot both hold when the address is typed late. The strict side is the safe one. The architect should choose: let the proof live as long as the code, or show the real time.

## 3. Automated tests added
| File | What |
|---|---|
| `backend/src/test/java/com/hsp/account/LoginEmailTesterIT.java` | 12 tests: the 10 minutes, the pause, the hour and the day of a number; midnight in India for numbers and mails; the 50 actions of an admin; the 15 minutes of each step; a role, a number or an access changed in the middle of a change; a renewed session; two people of one mailbox; the only Society Admin under attack; BUG-1 as `knownGap_` |
| `backend/src/test/java/com/hsp/people/UpgradeFromMainTesterIT.java` | 1 test: V29 to V33 in one step on data of V28 |
| `web/e2e/login-email-tester.spec.ts` | 4 flows: reload and stop in the middle of a change, the fourth start; a code from before a change by the admin; the 51st action; the English mail for a person who reads Hindi |

**Changed tests (test only, nothing loosened):** `people-tester`, `residents-tester` and `structure-tester.spec.ts` had a clean-up of their own that did not forget the ten codes an hour of a mailbox. In my first run two tests of `residents-tester` got no code for the admin: his mailbox had its ten of the hour, as designed. They now use `clearLoginLimits` like the others.

## 4. Regression
| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend unit (CI 52092335293) | full | 1,624 | 0 |
| Backend integration (CI) | full | 2,113 of 2,114 | 0. One is skipped as before F-025: `PeopleTesterIT`, BUG-5 of F-002 |
| Browser (CI `e2e`) | full | 135 | 0 |
| `shared` and `web` (CI, both vitest), `mobile` (CI, jest) | full | 1,089, 717, 454 | 0 |
| Chosen developer classes, on this computer | 10 unit and 15 integration classes | 242 and 75 | 0 |
| Browser, on this computer, my own stack | three runs: 38 tests; 67 tests after the change of section 3; my 4 flows | 34, 67, 4 | 2 in the first run, and 2 did not run after them: cause in section 3; all 4 green in the second run |
| `shared`, `web`, `mobile` on this computer | full | 1,089, 717, 454 | 0 |

Login, people, residents, import, notifications, notices, billing, payments and complaints were part of the browser runs.

**Time of `backend-integration`:** 18 minutes 6 seconds of 30 in CI 52092335293, with my 13 tests. The run before them (52083144346) took 22 minutes 12 seconds. The spread between the runners is larger than what my tests cost.

## 5. Notes / observations
No defects; for the stage named.

1. **People with an old address that breaks the format** (security tester, Manager): they get no code, like people without one. The list shows "Not confirmed" and the number "N people cannot log in" leaves them out: 12 in the start line, 7 on the screen. By design (N-6) and known limit 10.11, but nobody in the society sees that they cannot log in.
2. **A full mailbox:** strangers can use the ten mails an hour of a mailbox, also through a second number or society with the same address. Then a request from a known device is accepted, but no mail comes for up to an hour.
3. **Refused actions of an admin** do not count towards the 50 (the criterion counts accepted ones). So the limit does not slow somebody who tries out numbers or addresses. For the security tester, with B-014.
4. **"Send again" in step 1** counts as one of the three starts of a day.
5. **S-3 "Your data"** says that the committee sees name and mobile number. A Society Admin now also sees the e-mail address.
6. **Speed (AC-16.6):** a first short measurement on a health check gave 4.9 ms without and 6.1 ms with load. That is within the noise of so small a figure. The second one, on `GET /me`, shows no slowdown.

## 6. Not run
| Check | State |
|---|---|
| OC-1 to OC-8 (real mail provider) | not run |
| DC-15, DC-17 (real phone) | not run |
| The 20 rounds of AC-1.3 | not repeated by me; the developer's record was read |
| Maestro on a phone or emulator | not run: phase end (ADR-011) |

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-025 Login codes by e-mail, folder `docs/features/F-025-login-codes-by-email/` |
| **Branch** | `feature/F-025-login-codes-by-email` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is there, verdict PASS WITH MINOR ISSUES, CI 52092335293 is green in all four jobs on `5dde6dfb`, status Testing done |
| **Command** | `/next-step F-025` |
| **Waiting on you** | Nothing blocks. The Manager confirms the severity of BUG-1. To review, none approved: Q1 to Q17, Q19, N-1 to N-17. Before the first real society: Q18 (mail provider and sender domain) and the Hindi and Marathi texts |

**Copy-paste prompt:**

> Use the **security-tester** agent for **F-025 Login codes by e-mail** (`docs/features/F-025-login-codes-by-email/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` (US-4, US-8, US-9, US-12, US-14, section 4a, section 8) → `02-design.md` section 7 → `03-dev-notes.md` 12.9 and 12.10 → `04-test-report.md` → the latest note in `HANDOFF.md` (tester → security-tester, 2026-12-27).
> 2. Work on branch `feature/F-025-login-codes-by-email` (`git switch feature/F-025-login-codes-by-email`). Never commit to `housing_society_1`.
> 3. Check before starting: `5dde6dfb` is in the history, CI 52092335293 is green, the plan says Testing done, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: test the security of the login by e-mail and of every change of a login address → deliver `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: the list "stays possible" (design 7.2) with E-7, E-8, E-10, E-11; the exposure of `hsp_rls.login_by_mobile` (design 7.5); AC-4.8 and AC-14.2 with your own search; AC-12.11: write what stays possible, BUG-1 included; observations 1 to 3 of the test report. Reuse: `LoginEmailTesterIT`, `AccountTestBase`, `AuthApi`, `NoSecretAnywhereIT`. Watch out: the repository is public, so describe a serious weakness by effect and place only; the limits also meet your own tests; OC-1 to OC-8, DC-15 and DC-17 are "not run", never "passed".
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: manager, or developer if a Critical or High finding is open).

