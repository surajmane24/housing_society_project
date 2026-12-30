# Phase 1 phase-end fix round: Requirements (batches 2 to 11)
**Author:** business-analyst · **Date:** 2026-12-28 · **Version:** 1
**Plan of the round:** `fix-round-plan.md` · **History of each item:** `docs/PROJECT_PLAN.md` section 5 · **Branch:** `phase/P1-phase-end-fix-round`

How to read this file
- One block for each backlog item. Every criterion has a number `AC-B0XX.n` that the tester, the security tester and the Manager refer to.
- **No new scope.** Every criterion repairs something that an earlier feature already promised, or closes a finding. Where a criterion needs a figure or a way that the architect decides (plan section 4), it says **"Architect decides"** and gives only the effect.
- **No default is approved.** The product owner ordered the round to run "without stopping, with the recommended defaults". Every default below is marked **"Default applied, product owner to review"**. D-1 to D-14 come from the plan, D-15 to D-24 are new in this file (section 5).
- **Texts:** English is the valid text. Hindi and Marathi texts written here are **drafts (D-14)**: screens may show them, mails go out in English until the product owner approves them (as F-025 Q19).
- The repository is public. Open weaknesses are described by their effect only. All examples use invented data.

## 1. Goal & business value
Before a first real society uses HSP and before any server that other people can reach, the open findings of Phase 1 are closed: nobody can be kept out of his account by somebody else, a change of a login address is never unseen, the server holds under load and behind a proxy, and small faults of texts and screens are gone. 42 items, 166 criteria.

## 2. Roles affected
| Role | Touched by |
|---|---|
| Platform operator | B-004, B-030, B-073, B-089, B-044, B-065 (runs the server, gets warnings, frees a number) |
| Society Admin | B-089 to B-098, B-060, B-067, B-085, limits of B-004 |
| Treasurer | B-062, B-060, B-052, B-055, B-057, B-059, B-082, B-083 |
| Committee member, handler of complaints | B-067, B-074 to B-077, B-065, B-069 |
| Resident: Owner, Tenant | B-052, B-048, B-090, B-095, B-097, B-077, B-084 |
| Resident: Family member | B-090, B-095, B-097 (login only; sees no money, unchanged) |

Permissions do not change in this round. Where a criterion says "as today", the permission table of the feature that built the screen stays valid.

## 3. Items & acceptance criteria

### Batch 2: Load and stored data on the server

#### B-062 Opening balances are saved fast
As a Treasurer I want to save the opening balances of a large society in seconds so that billing is not blocked for minutes.
- **AC-B062.1** Given a society with 2,000 flats whose opening balances all changed, When an Admin or Treasurer saves them, Then the save ends within 10 seconds on the CI machine.
- **AC-B062.2** Given 5,000 changed rows, Then the save ends within 30 seconds on the CI machine.
- **AC-B062.3** Given a save, Then it is still all or nothing, still under the billing lock of that society, and writes one audit row for each changed flat; another billing write of the same society gets "Billing is busy" only while the save runs; other societies are never held up.
- **AC-B062.4** Given the old tests of opening balances and of the ledger, Then they are green without a change, and every figure (dues, advance, account of a flat) is the same as before.

Architect decides: only if the target needs another transaction rule (ADR-015).

#### B-046 Messages and odd numbers do not hold up the server
- **AC-B046.1** Given the queue of the message sender is full, When an action would add to it, Then the person gets an answer at once: "The server is busy sending messages. Please try again in a minute." Nothing is dropped without a word and no request waits for a place.
- **AC-B046.2** Given a Society Admin sends the test message (F-010 N10), Then the answer comes at once and the result (sent or the kind of error) is shown when the send is done; the request does not wait for the mail server.
- **AC-B046.3** Given a field that takes a whole number, in any feature, When the request holds `"3\u0000"`, `1e1` or `3.5`, Then it is refused with 400 and an error at that field; `3` and `"3"` behave as today.
- **AC-B046.4** Given a bulk reminder to 500 flats (about 30 seconds), Then it still fits into the limits of the queue, the connection pool and the time limit for statements.
- **AC-B046.5** Given the queue is full because of a bulk send of one society, Then a login code of any person still goes out (the way: architect).

Texts (AC-B046.1): hi (draft) "सर्वर संदेश भेजने में व्यस्त है। कृपया एक मिनट बाद फिर कोशिश करें।" · mr (draft) "सर्व्हर संदेश पाठवण्यात व्यस्त आहे. कृपया एका मिनिटानंतर पुन्हा प्रयत्न करा."
Architect decides: sizes of the queue and the pool, the time limit, the answer code.

#### B-093 No number or address in the log
- **AC-B093.1** Given any root log level, also the most detailed one, When people log in, are invited, change an address or get mails, Then the server log holds no full mobile number and no full e-mail address.
- **AC-B093.2** Given the test `NoSecretAnywhereIT`, Then it looks for both in the log at the most detailed level and is red without the change.
- **AC-B093.3** Given the masked forms of F-025 AC-14.4 (`a***@example.in`, last digits of a number), Then they stay allowed.

#### B-028 A number is never blocked for ever
- **AC-B028.1** Given a person record without any membership (which no screen can make, see B-028 in the plan), Then its mobile number does not count as "in use" for longer than the time the architect names, or such a record cannot be saved at all.
- **AC-B028.2** Given that number afterwards, When a Society Admin invites it, Then the invite works as for a new number.
- **AC-B028.3** Given the normal ways (invite, flat screens, import, `setup`), Then they work as before, and `RlsSecurityTesterIT.knownGap_sec5_…` is turned round.

Architect decides: a clean-up or a check in the same transaction.

### Batch 3: Request limits (B-004, part 1)

#### B-004 (part 1) Limits for heavy requests
As the product owner I want one person or one society not to slow the server down for the others.
- **AC-B004.1** Given the three addresses of the flat import (preview, import, error file), Then each has a limit per person and per society; the request above it is refused.
- **AC-B004.2** Given the preview of a bill run, Then it has a limit per person.
- **AC-B004.3** Given the bulk reminder, Then preview and send have a limit per person (about 6 a minute); and when a send of the same society is running, a second one is answered at once with "Reminders are being sent, try again in a minute" instead of waiting.
- **AC-B004.4** Given the dashboard and the reports, Then they have a general limit per person.
- **AC-B004.5** Given a JSON request larger than the limit (about 64 KB), Then it is refused with 413 and the text "The request is too large. Shorten the text and try again."; it is not read into memory first. Uploads of files keep their own limit of 5 MB.
- **AC-B004.6** Given one text inside a request that is longer than the largest text HSP accepts anywhere, Then the request is refused with 400 before the text is worked on.
- **AC-B004.7** Given a person whose sessions are renewed again and again (SEC-25), Then at most 60 audit rows an hour are written for it over all his sessions; the sessions behave as today.
- **AC-B004.8** Given one society makes export files, Then it holds at most one of the export places of a server, so another society can always make its file; `ExportGateSecurityIT.knownGap_sec3_…` is turned round.
- **AC-B004.9** Given two accounts upload heavy pictures together (F-009 SEC-2), Then the effect on another person's upload is measured again with the new limits and written down; if others are still refused, the architect names the remedy.
- **AC-B004.10** Given any limit of this item, Then it holds after a restart and with two servers on one database, and its figure comes from the settings.
- **AC-B004.11** Given a refusal by a limit, Then the answer is 429 with the time to try again and the text below; and the normal work of a society with 2,000 flats is never refused: the older browser and timing tests stay green without a higher limit.

Who: every limit counts the logged-in person; "per society" counts all people of that society together. Nobody sees another person's count.
Texts
| Where | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| AC-B004.11 | Too many requests. Please wait a minute and try again. | बहुत ज़्यादा अनुरोध। कृपया एक मिनट रुककर फिर कोशिश करें। | खूप जास्त विनंत्या. कृपया एक मिनिट थांबून पुन्हा प्रयत्न करा. |
| AC-B004.3 | Reminders are being sent, try again in a minute. | रिमाइंडर भेजे जा रहे हैं, एक मिनट बाद फिर कोशिश करें। | स्मरणपत्रे पाठवली जात आहेत, एका मिनिटानंतर पुन्हा प्रयत्न करा. |
| AC-B004.5, AC-B059.3 | The request is too large. Shorten the text and try again. | अनुरोध बहुत बड़ा है। पाठ छोटा करके फिर कोशिश करें। | विनंती खूप मोठी आहे. मजकूर लहान करून पुन्हा प्रयत्न करा. |

**Corrected 2026-12-28 (architect, gate G-1, BUG-2 / B-105; default D-35, product owner to review):** the text of AC-B004.11 becomes "Too many requests. Please try again in {{wait}}." with the real time of the answer (Hindi and Marathi drafts and the text of the server: `02-design.md` section 13.3). Reason: a limit of the import lasts up to 10 minutes or an hour, so "a minute" was wrong. Not built yet.

Architect decides: every figure, and where the limits are counted.

### Batch 4: Server and proxy

#### B-004 (part 2) The first definition of a server
- **AC-B004.12** Given the definition of a server in the repository, Then the API can be reached only through the proxy; a request straight to the API port from outside gets no answer.
- **AC-B004.13** Given the proxy, Then it speaks TLS and sends the HSTS header; a request without TLS never reaches a screen or the API with data.
- **AC-B004.14** Given a caller who invents his own network address in the request, Then it has no effect: every limit per network address (login codes, wrong codes, F-025 AC-12.1, 12.2, 12.6) counts the real address. All these limits are tested again behind the proxy.
- **AC-B004.15** Given an export that needs up to 120 seconds, Then the proxy does not end it earlier.
- **AC-B004.16** Given the definition, Then it sets the memory limit of the README (heap + 1,200 MB), an explicit `-Xmx`, `MALLOC_ARENA_MAX=2` and a restart by itself after a stop.
- **AC-B004.17** Given a database error about a number that exists already, Then the log of the database holds no full mobile number (short error lines).
- **AC-B004.18** Given a file above 5 MB or a JSON request above the limit of AC-B004.5, Then the proxy refuses it before HSP code runs.
- **AC-B004.19** Given the definition, Then it depends on no hosting provider; for the test it is started with its own container names and ports and stopped afterwards; the README says how to start it.
- **AC-B004.20** Given the round ends, Then "a real server, a real domain and a certificate" stay **not run** in every report. Nothing in this batch is counted as that proof.

Architect decides: the proxy (an ADR), all figures.

#### B-030 The running application does not hold the owner's password
- **AC-B030.1** Given a server, Then the owner of the tables has no superuser rights.
- **AC-B030.2** Given a server, Then the migration is its own step before the start; the application started against a database that is behind refuses to start with a clear line and changes nothing.
- **AC-B030.3** Given the running application on a server, Then its process and its settings do not hold the password of the owner.
- **AC-B030.4** Given an empty database, and a database at V33 with data, Then both come up through the new step; local development works as before.

#### B-073 The operator is warned
As the platform operator I want to be told about two things that only the log shows today. **Default D-10 applied, product owner to review:** a mail to an operator address from the settings, and a line in the log.
- **AC-B073.1** Given a complaint that fails in every run of the clock job, Then after the number of runs the architect names the operator gets a warning that names the society and the complaint by their ids only.
- **AC-B073.2** Given the memory of the server is above 90 % of its limit, Then the operator gets a warning.
- **AC-B073.3** Given the memory rises for hours (time and slope: architect), Then the operator gets a warning.
- **AC-B073.4** Given a warning, Then it is a mail in English to the operator address and a line in the log; it holds no name, no number, no address of a person and no text of a complaint.
- **AC-B073.5** Given a cause that lasts, Then the warning is sent at most once in 24 hours for that cause, and once more when it has ended ("ended"). **Default D-19 applied, product owner to review.**
- **AC-B073.6** Given no operator address is set, Then the line in the log is still written. A warning mail never takes a place that a login code needs.

### Batch 5: Nobody can be kept out

#### B-089 A stranger cannot keep a person out of his account
As a society member, and above all as the only Society Admin, I want to log in although somebody else keeps asking for codes for my number. **Default D-5 applied, product owner to review:** a command for the operator with a call back; no button for Society Admins.
- **AC-B089.1** Given somebody else asks for codes for my number without end, also from many network addresses and for more than 24 hours, When I ask for a code on a device that knows me (B-090), Then I get it and can log in.
- **AC-B089.2** Given the same scene and I have no such device, When the operator frees my number, Then my next request gets a code and I can log in, also while the other person goes on.
- **AC-B089.3** Given the operator command that frees a number, When it runs with a mobile number, Then the output shows masked values only and a record is written with "operator" and without the number.
- **AC-B089.4** Given an unknown number or a missing value, Then the command prints "NOT DONE" with the reason, ends with an error code and changes nothing (as F-025 AC-10.4). No endpoint and no screen for it exists.
- **AC-B089.5** Given the README part "The only Society Admin cannot log in", Then it has a fourth case, "somebody else keeps asking for codes for the number", with the command and the call-back rule: the operator calls back the registered mobile number of the person he frees before he acts, and notes date and case. A resident asks through a Society Admin of his society. **Default D-17 applied, product owner to review.**
- **AC-B089.6** Given a stranger who asks for codes, Then neither the answer nor the time it takes tells him whether a number is registered, before and after this change (F-025 AC-12.5 stays).
- **AC-B089.7** Given a Society Admin, Then he finds no button that frees a number (D-5).

Architect decides: the limit that does not punish the owner, with the count of network addresses; one design with B-090 and B-095; ADR-006 amended.

#### B-090 A shared device knows each of its people
- **AC-B090.1** Given person A logs in on a device and then person B logs in on the same device, When the general limit of A's number is used up, Then that device still gets the reserve of F-025 AC-12.3 for A, and for B as well.
- **AC-B090.2** Given a device, Then it keeps a mark for each of its **last 5 people**; the sixth pushes out the one who logged in longest ago. **Default D-15 applied, product owner to review.**
- **AC-B090.3** Given web and phone, Then both do this; a mark cannot be read by page scripts on the web and lies in the protected storage on the phone; it gives nothing but the reserve.
- **AC-B090.4** Given a mark of one person, Then it ends for that person as F-025 AC-12.3 says (90 days, number or address changed by somebody else, deactivated), and the marks of the other people of the device stay. `LoginEmailTesterIT.knownGap_bug1_…` is turned round; F-025 AC-12.3 is met.

#### B-095 A known device always gets its code
- **AC-B095.1** Given the login mails of one mailbox are used up by other people in this hour, When a known device of the person asks for a code, Then the mail still goes out.
- **AC-B095.2** Given the 10 login mails an hour of one mailbox (F-025 AC-12.4), Then **2 of the 10** are kept for known devices; the total stays 10. **Default D-16 applied, product owner to review.**
- **AC-B095.3** Given a device that is not known, Then it can never use a kept place. **Reading confirmed 2026-12-28 (architect, `02-design.md` 14.2):** requests that are not known get at most 8 of the 10 mails of an hour, in whatever order the requests come. When known devices have used both kept places, a request that is not known can be the ninth or tenth mail of the hour by the count; it is then one of its own 8 and takes no place that is still kept.

### Batch 6: Messages about an address

#### B-091 The old mailbox is always told
**Default D-7 applied, product owner to review:** the message to the old mailbox is always sent, if need be the next day; a share for each society.
- **AC-B091.1** Given the account mails of the day are used up, When a login address is changed, Then the message to the old mailbox (F-025 AC-8.5 a) still goes out at once from a kept place, or on the next day; it is never left out. *Dated note 2026-12-28, architect, after gate G-2 (`02-design.md` 15.1, B-113, default D-41, not approved): the place of this message is taken with the change, on today or one of the next two days. When none of these days has a place, the change is refused and nothing is changed (as AC-B091.5 says for the code); so no accepted change is left without its message. The operator's command needs no place.*
- **AC-B091.2** Given the three ways (the person himself, the Society Admin, the operator), Then AC-B091.1 holds for each; F-025 AC-8.5, AC-9.5 and AC-10.2 are met.
- **AC-B091.3** Given two societies, When one uses up its share of account mails, Then the other still gets its codes and messages.
- **AC-B091.4** Given a message that goes out the next day, Then it names the real date and time of the change and is sent once.
- **AC-B091.5** Given the places for the codes of a change are used up, Then the person sees when he can try again, and nothing is changed; the inbox item of a done change does not depend on mail.

Architect decides: the places, the share per society. `AccountMailLimitSecurityTesterIT.knownGap_…` is turned round.

#### B-092 The time on the screen is the real time
**The architect decides** which criterion gives way (plan section 4, point 1). Both ways are acceptable to the business; these hold for either:
- **AC-B092.1** Given a change of my own address, Then the screen, the mail and the server name the same time for the code from the new mailbox.
- **AC-B092.2** Given a code that the screen and the mail still call valid, When I enter it, Then it is never refused as "too late".
- **AC-B092.3** Given the architect's decision, Then F-025 AC-8.3 and AC-8.7 agree, and the one that changed carries a dated note. Wording ready for both ways: **(a)** AC-8.7: "the proof of step one lives as long as the code from the new mailbox that was asked for with it"; **(b)** AC-8.3: "the code from the new mailbox is valid until the proof of step one ends; the screen and the mail name that time".

#### B-097 No typed name in a mail to a mailbox nobody confirmed
**Default D-11 applied, product owner to review:** the name is left out until the address is confirmed; names are not refused.
- **AC-B097.1** Given an address that the person has not yet confirmed (no login and no change with a code from that mailbox), When HSP sends any mail to it (login code, "this is now your login address", the code for the new address), Then the mail holds no name of a person.
- **AC-B097.2** Given the address is confirmed, Then the mails name the person as today.
- **AC-B097.3** Given a name that looks like a web address, Then it is still accepted when a person is saved (names are not refused).
- **AC-B097.4** Given each such mail, Then a test reads it in English, Hindi and Marathi and finds no name. Two people who share a mailbox that is not confirmed cannot tell from the mail whose code it is; each code still works only for the number and the screen that asked for it. **Default D-21 applied, product owner to review** (F-025 AC-3.2 and AC-11.4 give way for these mails only).

Texts without a name (the rest of each mail stays as it is)
| | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| Greeting | Hello, | नमस्ते, | नमस्कार, |
| Login code | {code} is your HSP login code at {society}. Valid for {minutes} minutes. | {code} {society} के लिए आपका HSP लॉगिन कोड है। {minutes} मिनट तक मान्य। | {code} हा {society} साठी तुमचा HSP लॉगिन कोड आहे. {minutes} मिनिटे वैध. |
| Code for the new address | {code} makes this address the login address of an HSP account at {society}. Valid for 15 minutes. | {code} इस पते को {society} में एक HSP खाते का लॉगिन पता बनाता है। 15 मिनट तक मान्य। | {code} हा पत्ता {society} मधील एका HSP खात्याचा लॉगिन पत्ता करतो. 15 मिनिटे वैध. |

(If B-092 goes way (b), "15 minutes" becomes the real time.)

#### B-096 The other Society Admins are told also after a role change
- **AC-B096.1** Given a person who held the role Society Admin, Treasurer or Committee member within the time the architect names, When somebody else changes his login address or mobile number, Then every other active Society Admin gets the inbox item of F-025 AC-9.6, also when the role was taken away shortly before the change or given shortly after it.
- **AC-B096.2** Given that inbox item, Then it holds who, what and whose, never the address or the number; the one who made the change gets none.
- **AC-B096.3** Given a resident who held no such role in that time, Then nobody is told, as today. F-025 AC-9.6 is met.

Architect decides: how far back a role change counts.

#### B-094 Refused actions of a Society Admin count
- **AC-B094.1** Given a Society Admin whose invite, change of a number or change of an address is refused because of stored data (for example the number is in use), Then the try counts towards his 50 actions an hour (F-025 AC-12.7). **Default D-18 applied, product owner to review:** one count for done and refused actions, no second smaller limit. *Dated note 2026-12-28, architect, after gate G-2 (`02-design.md` 15.5, B-116, default D-44, not approved): on the flat screens, where one request can name several new people, every new person whose number was looked at counts as one action, also when the request changes nothing.*
- **AC-B094.2** Given such a refusal, Then a record is written that names the admin and the kind of action, without the number and without the address.
- **AC-B094.3** Given the limit is reached, Then the refusal and the one record an hour are as today; a plain mistake in a field (wrong format) is not counted. `AdminLimitIT` is extended.

#### B-098 The count "cannot log in" is complete
- **AC-B098.1** Given a person with an old address of a wrong format, Then he is in the count above the People list, and in the list behind it.
- **AC-B098.2** Given the count, Then its text is the one below.
- **AC-B098.3** Given the people who see the count today, Then the same people see it; when a Society Admin corrects the address, the count goes down by one.

Texts
| | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| One | {{count}} person cannot log in: no e-mail address, or one that cannot be used | {{count}} व्यक्ति लॉग इन नहीं कर सकता: ई-मेल पता नहीं है या इस्तेमाल नहीं हो सकता | {{count}} व्यक्ती लॉग इन करू शकत नाही: ई-मेल पत्ता नाही किंवा वापरता येत नाही |
| More | {{count}} people cannot log in: no e-mail address, or one that cannot be used | {{count}} लोग लॉग इन नहीं कर सकते: ई-मेल पता नहीं है या इस्तेमाल नहीं हो सकता | {{count}} लोक लॉग इन करू शकत नाहीत: ई-मेल पत्ता नाही किंवा वापरता येत नाही |

### Batch 7: Files

#### B-065 PDFs are checked for viruses
**Default D-6 applied, product owner to review:** PDFs stay allowed for the committee and are scanned; without the scan service no PDF is accepted.
- **AC-B065.1** Given a clean PDF, When a person who may attach PDFs today (expenses: Society Admin, Treasurer; notices: who manages notices) uploads it, Then it is scanned first and then stored as today.
- **AC-B065.2** Given the harmless standard test file of virus scanners inside a PDF upload, Then it is refused, nothing is stored, and the person reads the text "refused by the virus check".
- **AC-B065.3** Given the scan service cannot be reached, Then a PDF is refused with the text "cannot be checked at the moment", and JPEG and PNG uploads go on as before.
- **AC-B065.4** Given a refused PDF, Then a record says who, when and "refused by the virus check", without the file and without its name.
- **AC-B065.5** Given a resident, Then he still cannot attach a PDF anywhere.
- **AC-B065.6** Given any PDF upload, Then it counts in the upload limits as today, and nobody can download a PDF uploaded from now on that was not scanned. PDFs stored before are not scanned afterwards: no real society has data. **Default D-20 applied, product owner to review.**

Texts
| | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| AC-B065.2 | This PDF was refused by the virus check. It was not saved. | वायरस जाँच ने यह PDF अस्वीकार कर दी। इसे सहेजा नहीं गया। | व्हायरस तपासणीने ही PDF नाकारली. ती जतन केली नाही. |
| AC-B065.3 | PDF files cannot be checked at the moment. Please try again later, or attach a photo (JPEG or PNG). | अभी PDF फ़ाइलों की जाँच नहीं हो पा रही है। कृपया बाद में फिर कोशिश करें, या फ़ोटो (JPEG या PNG) जोड़ें। | सध्या PDF फाइल तपासता येत नाहीत. कृपया नंतर पुन्हा प्रयत्न करा, किंवा फोटो (JPEG किंवा PNG) जोडा. |

Architect decides: the scan service, its image and memory, its place in the start-up check; ADR-017 amended.

#### B-084 "Please try again" for a picture that took too long
- **AC-B084.1** Given a good picture whose reading goes over the time limit, Then the person reads the text below, not "This picture cannot be read".
- **AC-B084.2** Given that text, Then it exists in three languages, on web and phone.
- **AC-B084.3** Given the upload limits, Then they do not change and the try is counted as today; a picture that really cannot be read keeps the old text.

Texts: en "Reading this picture took too long. Please try again." · hi (draft) "इस तस्वीर को पढ़ने में बहुत समय लगा। कृपया फिर कोशिश करें।" · mr (draft) "हे चित्र वाचायला खूप वेळ लागला. कृपया पुन्हा प्रयत्न करा."

#### B-069 Files keep the order of the form
- **AC-B069.1** Given a notice with files, When I change the files and save, Then everybody sees them in the order of my form, on web and phone.
- **AC-B069.2** Given an expense, Then the same holds.
- **AC-B069.3** Given I remove the first of three files and add a new one at the end, Then the new one is last, not first. `NoticeFilesIT.aChangeOfTheFilesIsAContentChange` changes with it.

### Batch 8: Exports and push tokens

#### B-082 A typed character code stays what was typed
- **AC-B082.1** Given a text that somebody typed with a character code of the Excel format (for example `_x000D_` or `_x003D_1+1`), When the file is opened in Excel, Then the cell shows exactly the typed characters and stays a text.
- **AC-B082.2** Given the files of payments, expenses and dues and the flat export, Then AC-B082.1 holds for each; both `knownGap_sec1_` tests are turned round; F-012 AC-11.1 is met.
- **AC-B082.3** Given the README, Then one line says that a file which a person saves as CSV loses the protection of every text.

#### B-083 An export that takes too long says so
- **AC-B083.1** Given an export that goes over the time limit of 120 seconds, Then the person gets an answer with its own code and the text below, never a general server error.
- **AC-B083.2** Given that try, Then it is counted in "30 an hour". `ExportGateSecurityIT.knownGap_sec2_…` is turned round; F-012 AC-11.9 is met.
- **AC-B083.3** Given the text, Then it exists in three languages; an export without a period (the flat export) uses the second form.

Texts
| | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| With a period | Making this file took too long. Please choose a shorter period. | यह फ़ाइल बनाने में बहुत समय लगा। कृपया छोटी अवधि चुनें। | ही फाइल तयार करायला खूप वेळ लागला. कृपया कमी कालावधी निवडा. |
| Without a period | Making this file took too long. Please try again in a few minutes. | यह फ़ाइल बनाने में बहुत समय लगा। कृपया कुछ मिनट बाद फिर कोशिश करें। | ही फाइल तयार करायला खूप वेळ लागला. कृपया काही मिनिटांनी पुन्हा प्रयत्न करा. |

#### B-085 The flat export has the limits of every export
- **AC-B085.1** Given a person who made 30 export files in an hour (all kinds together), When he asks for the flat export, Then it is refused with the existing text "You made too many files in one hour…".
- **AC-B085.2** Given the same person has an export running, Then a second flat export at the same moment is refused with the existing text of the gate.
- **AC-B085.3** Given a flat export, Then who may make it, what it holds and its audit row are as today.

#### B-044 Push tokens are stored encrypted
**Default D-13 applied, product owner to review:** built in this round.
- **AC-B044.1** Given a device registered for push, Then its token cannot be read in the database, also not by the role of the application without the key.
- **AC-B044.2** Given devices registered before the change, Then they still get their pushes without a new login.
- **AC-B044.3** Given the key, Then it lies outside the database, never in git or a log; a server in a strict profile refuses to start without it.
- **AC-B044.4** Given answers of the API, logs, records of tries and the audit log, Then the token appears in none of them (as F-010).

Architect decides: the key and how it is changed.

### Batch 9: Notices and complaints

#### B-067 A limit for normal notices
**Default D-3 applied, product owner to review:** 20 normal notices for a society in 24 hours.
- **AC-B067.1** Given a society that published 20 normal notices in the last 24 hours, When anybody who manages notices publishes one more, Then it is refused with the text below and the time from which the next one is possible; the notice stays a draft.
- **AC-B067.2** Given two people publish at the same moment and one place is left, Then exactly one is published.
- **AC-B067.3** Given Urgent notices, Then they keep their own limit of 3 in 24 hours and are not counted in the 20. Every other step that makes an Inbox item for every reader counts. **Default D-22 applied, product owner to review.**
- **AC-B067.4** Given the text, Then it exists in three languages and takes the figure from the settings.

Texts: en "At most {0} notices in 24 hours. The next one is possible after {1}." · hi (draft) "24 घंटे में ज़्यादा से ज़्यादा {0} नोटिस दिए जा सकते हैं। अगला {1} के बाद संभव है।" · mr (draft) "24 तासांत जास्तीत जास्त {0} नोटिसा देता येतात. पुढची {1} नंतर देता येईल."

#### B-074 The place of a complaint can be taken away
**Default D-9 applied, product owner to review.** Corrects F-009 AC-11.2 (section 4).
- **AC-B074.1** (web) Given a common-area complaint with a place, When a handler takes the place away with a reason of 5 to 200 characters, Then the text is deleted from the record and its place reads "Removed by the committee on <date>".
- **AC-B074.2** Given the place was taken away, Then no list, search, history, message or answer of the server gives it afterwards (F-009 AC-11.4).
- **AC-B074.3** Given the dialog of any removal, Then beside the reason field stands the hint below.
- **AC-B074.4** Given who may take away, Then it is the same people as for the other texts (handlers), and the audit row names the kind "place", never the text. Old removals stay readable after the migration.

Hint: en "The reason is kept for good and cannot be removed. Do not write names, phone numbers or the removed text in it." · hi (draft) "कारण हमेशा के लिए रखा जाता है और हटाया नहीं जा सकता। इसमें नाम, फ़ोन नंबर या हटाया गया पाठ न लिखें।" · mr (draft) "कारण कायमचे ठेवले जाते आणि काढता येत नाही. त्यात नावे, फोन नंबर किंवा काढलेला मजकूर लिहू नका."

#### B-075 A removed text cannot be found again
- **AC-B075.1** Given a text of a complaint was taken away, Then nothing that stays in the database allows somebody who can read the database to find the text again by trying.
- **AC-B075.2** Given each kind of text (title, description, place, comment, internal note, resolution note, a reason, the text of a rating, "Work given to"), Then a test of its own shows AC-B075.1.
- **AC-B075.3** Given the same request is sent again after the removal, Then nothing is brought back and no second entry is made.

#### B-076 A limit for steps that send a message
**Default D-4 applied, product owner to review:** 10 steps that send a message, for a complaint and an hour.
- **AC-B076.1** Given 10 steps of handlers on one complaint in the last hour that each sent a message, When a handler does one more such step, Then it is refused with the text below.
- **AC-B076.2** Given that limit is reached, Then a step that sends no message (for example an internal note) still works.
- **AC-B076.3** Given the count, Then it counts all handlers of that complaint together; steps of the raiser and steps HSP does by itself are neither counted nor refused. **Default D-23 applied, product owner to review.**
- **AC-B076.4** Given the text, Then it exists in three languages and names no number.

Texts: en "Too many updates on this complaint in a short time. Please try again after {0}." · hi (draft) "इस शिकायत पर कम समय में बहुत से अपडेट हुए। कृपया {0} के बाद फिर कोशिश करें।" · mr (draft) "या तक्रारीवर कमी वेळात खूप अपडेट झाले. कृपया {0} नंतर पुन्हा प्रयत्न करा."

#### B-077 The texts of two limits name no number
- **AC-B077.1** Given a complaint that has reached its limit of photos, Then the text is "This complaint cannot take more photos."
- **AC-B077.2** Given a complaint that has reached its limit of entries, Then the text is "This complaint cannot take more comments. Raise a new complaint if needed."
- **AC-B077.3** Given both texts, Then they hold no number in English, Hindi and Marathi, on the server and in the apps. The limits themselves do not change.

Texts: hi (draft) "इस शिकायत में और फ़ोटो नहीं जोड़ी जा सकतीं।" / "इस शिकायत पर और टिप्पणियाँ नहीं जोड़ी जा सकतीं। ज़रूरत हो तो नई शिकायत दर्ज करें।" · mr (draft) "या तक्रारीत आणखी फोटो जोडता येणार नाहीत." / "या तक्रारीवर आणखी टिप्पण्या जोडता येणार नाहीत. गरज असल्यास नवीन तक्रार नोंदवा."

#### B-072 "1 complaint is", "2 complaints are"
- **AC-B072.1** Given one complaint past its target date, Then the weekly summary says "1 complaint is past its target date".
- **AC-B072.2** Given two or more, Then "{count} complaints are past their target date".
- **AC-B072.3** Given Hindi and Marathi, Then: hi "1 शिकायत की लक्ष्य तिथि बीत चुकी है" (draft) / "{count} शिकायतों की लक्ष्य तिथि बीत चुकी है" (exists); mr "1 तक्रारीची लक्ष्य तारीख उलटून गेली आहे" (draft) / "{count} तक्रारींची लक्ष्य तारीख उलटून गेली आहे" (exists).
- **AC-B072.4** Given a refused file at the upload of complaint photos, Then the text of the answer names JPEG and PNG only: "Use a photo (JPEG or PNG) that opens without a problem." · hi (draft) "ऐसी फ़ोटो (JPEG या PNG) चुनें जो ठीक से खुलती हो।" · mr (draft) "नीट उघडणारा फोटो (JPEG किंवा PNG) निवडा."

Architect decides: the plural form in the Templates of F-010.

### Batch 10: Billing and expenses

#### B-048 A link without a date shows no bill
- **AC-B048.1** Given a link of a person to a flat that has no date of its own and whose tenancy was deleted, Then every way that reads bills for that link gives nothing (fail closed). `LinkReadsSecurityTesterIT.sec10_…_recorded` is turned round.
- **AC-B048.2** Given a normal Tenant and a normal Owner, Then they see the same bills as before.

#### B-055 One rule for every reason
- **AC-B055.1** Given any reason with the rule "5 to 200 characters" (cancel a bill, a one-time charge, a month, an expense; reject an expense; waive a late fee; take a text or photo of a complaint away; and every other such reason the developer finds and lists), Then the server counts the characters after every kind of space at both ends is removed, and stores the reason without them.
- **AC-B055.2** Given a reason of one letter with spaces around it, Then the server refuses it at each of these places.
- **AC-B055.3** Given the web and phone forms, Then they use the same rule as the server.

#### B-057 Spaces that cannot be seen do not make a reason
- **AC-B057.1** Given a reason padded with no-break spaces or other spaces of Unicode, with one letter or nothing visible, When an expense is cancelled or rejected, Then it is refused.
- **AC-B057.2** Given the fix, Then `ExpenseTesterIT.aReasonPaddedWithNoBreakSpaces_acceptedRecorded` is turned round; F-007 AC-4.5 and AC-6.3 are met.

#### B-050 Titles are counted in characters
- **AC-B050.1** Given a title of a one-time charge of two characters of which one is an emoji, When I preview, Then I see the error at the title (shorter than 3).
- **AC-B050.2** Given a title, Then server and forms count the same way: characters as a reader counts them, not storage units; 3 and 60 are the limits.
- **AC-B050.3** Given any title that passes the preview, Then the issue never ends in the general "conflict" answer for this reason. `OneTimeTesterIT.aTitleWithEmoji_shortOneRecorded` is turned round; F-006 AC-1.3 is met.

#### B-049 The bill PDF names the category as the screens do
- **AC-B049.1** Given a one-time bill, Then its PDF names the category "Repairs and works", "Event or festival", "Fine / penalty" or "Other", as the screens and F-006 BR-7 do.
- **AC-B049.2** Given the fix, Then `OneTimeTesterIT.categoryOnThePdf_recorded` is turned round; F-006 AC-6.4 is met.

#### B-059 Four small texts
- **AC-B059.1** Given "Paid to" begins with a character that is not a letter or a digit (for example `<` or `=`), Then the message is "Paid to must start with a letter or a digit." The rule (F-007 BR-16) stays.
- **AC-B059.2** Given an amount typed with a comma (`12,500.00`), Then the message is "Type the amount without commas, for example 12500.00."
- **AC-B059.3** Given a request without a file that is too large, Then the message is "The request is too large. Shorten the text and try again." (text at B-004), not "The file is larger than the limit".
- **AC-B059.4** Given the code comment of `ExpenseFigures`, Then it names F-012. (Read in the code; nothing a person sees.)

Texts
| | Hindi (draft) | Marathi (draft) |
|---|---|---|
| AC-B059.1 | "किसे भुगतान किया" किसी अक्षर या अंक से शुरू होना चाहिए। | "कोणाला दिले" अक्षराने किंवा अंकाने सुरू झाले पाहिजे. |
| AC-B059.2 | राशि बिना अल्पविराम के लिखें, जैसे 12500.00। | रक्कम स्वल्पविरामाशिवाय लिहा, उदा. 12500.00. |

The label inside the quotes is the existing translation of "Paid to" in each language.

#### B-052 Earlier dues of the flat in one row
**Default D-1 applied, product owner to review.** Corrects F-005 AC-11.1 with AC-15.4 (section 4).
- **AC-B052.1** Given a Tenant and a bill with a late fee that comes partly from bills dated before his move-in, When he opens the late-fee details, Then those parts are one row "Earlier dues of the flat" with the amount only: no bill number, no id, no month, no days.
- **AC-B052.2** Given an Owner and late bills from before "owner since" (F-005 US-16), Then the same holds for those bills.
- **AC-B052.3** Given a Society Admin, Treasurer or other person who sees all bills today, Then he sees every row as before.
- **AC-B052.4** Given the rows a person sees, Then they add up to the "Late fee" line of the bill; a late bill he may see keeps its own row (bill number, days, amount).
- **AC-B052.5** Given the API, the web, the phone and the bill PDF, Then all four show the same rows to the same person; the answer of the API holds nothing more than the screen shows.
- **AC-B052.6** Given monthly bills and one-time bills, Then the rule is the same for both. `OneTimeSecurityTesterIT.theLateFeeBreakdown…_recorded` is turned round. Who gets the row is recorded as **Default D-24 applied, product owner to review.**

Texts: en "Earlier dues of the flat" · hi (draft) "फ्लैट की पहले की बकाया राशि" · mr (draft) "फ्लॅटची आधीची थकबाकी". (The row "Other dues of the flat" of a payment, F-005 AC-15.4, keeps its text.)
Architect decides: the change of the API of the bill breakdown.

#### B-060 A message when the approval of expenses is switched
**Default D-2 applied, product owner to review.** The rule of F-007 AC-5.5 stays. Corrects F-007 AC-5.5 (section 4).
- **AC-B060.1** Given a Society Admin switches "Expenses need approval by a second person" **On**, Then every other Active Society Admin and every Active Treasurer of the society gets a message.
- **AC-B060.2** Given he switches it **Off**, Then the same people get a message.
- **AC-B060.3** Given the one who switched, a Committee member without these roles, a resident and a deactivated person, Then none of them gets it.
- **AC-B060.4** Given the message, Then it names who switched, on or off, and when; it holds no amount and no vendor.
- **AC-B060.5** Given the switch Off, Then waiting and rejected expenses behave as F-007 AC-5.5 says (nothing is approved by the switch); the audit rows stay.

Texts
| | English | Hindi (draft) | Marathi (draft) |
|---|---|---|---|
| Title | Approval of expenses switched {on/off} | खर्च की मंज़ूरी {चालू/बंद} की गई | खर्चाची मंजुरी {सुरू/बंद} केली |
| On | {who} switched the approval of expenses on, on {when}. Every expense now needs a second person. | {who} ने {when} को खर्च की मंज़ूरी चालू की। अब हर खर्च के लिए दूसरे व्यक्ति की ज़रूरत है। | {who} यांनी {when} रोजी खर्चाची मंजुरी सुरू केली. आता प्रत्येक खर्चासाठी दुसऱ्या व्यक्तीची गरज आहे. |
| Off | {who} switched the approval of expenses off, on {when}. Expenses that were waiting can now be saved by their sender without a second person. | {who} ने {when} को खर्च की मंज़ूरी बंद की। जो खर्च प्रतीक्षा में थे, उन्हें भेजने वाला अब दूसरे व्यक्ति के बिना सहेज सकता है। | {who} यांनी {when} रोजी खर्चाची मंजुरी बंद केली. प्रतीक्षेत असलेले खर्च आता पाठवणारा दुसऱ्या व्यक्तीशिवाय जतन करू शकतो. |

Architect decides: the new message type and its channels (Phase 1 rule for new types); at least an Inbox item.

### Batch 11: Screens

#### B-043 Flat labels in natural order, no empty status
- **AC-B043.1** Given any list that can be sorted by flat label (dues, bills, flats, payments and the others the developer lists), Then `DA-2` comes before `DA-10`; the rule is built once for all lists.
- **AC-B043.2** Given a list of more than one page, Then the order is right across the pages (the last label of page 1 comes before the first of page 2).
- **AC-B043.3** Given a due that is not overdue on the dues card and the account page, Then the cell "Status" is not empty: it shows the existing text of the state of that due ("Unpaid", "Partly paid"), or "-" where a row has no state.

#### B-022 Import warnings in the order of the file
- **AC-B022.1** Given the preview of a flat import with warnings, Then the rows of the warnings table are in the order of the file (2, 3, 4, 5).
- **AC-B022.2** Given a file was refused, Then no line "Chosen file: …" with its name stays under "No file chosen".

#### B-087 Three small screen and answer items
- **AC-B087.1** Given the dues list on the phone opened with "Overdue only", Then its heading is "Overdue dues (defaulters list)" with the line of F-012 AC-6.4, in three languages (the texts exist on the web).
- **AC-B087.2** Given the bills list on the web at 390 px in Hindi and Marathi, Then no word of the column "Payment" is broken inside the word.
- **AC-B087.3** Given a zero byte in the search of payments, or a year of 9 digits, Then the answer is 400 with a field error, not 409.

#### B-024 (part) Pictures for a native reader
- **AC-B024.1** Given the main screens of Phase 1 on the web (login, home, flats, people, bills and a bill, dues, record a payment, my dues and payments, one-time charges, expenses, notices and a notice, complaints and a complaint, inbox and notification settings, my profile with the change of the address), Then a picture of each exists in Hindi and in Marathi, at 1280 px and at 390 px, in the phase folder.
- **AC-B024.2** Given the pictures, Then they show invented data only (the repository is public), and the item stays **open** until the product owner or a reader he names has read them. Pictures of the phone app wait for the device checks (B-007).

#### B-007, point O-4 only
- **AC-B007.1** Given a renewal on the phone that gets 429 while another part of the app stored a new renewal token in the meantime, Then a test shows that the one retry uses the token stored **now**, not the old one, and the session does not end.
- **AC-B007.2** Given this round, Then DC-1 to DC-17 stay **open and not run**; the test is no device check.

## 4. Corrections to old criteria
The corrected wording is also written into the feature files, with the old wording kept as replaced.

| Old criterion | Item | New wording (valid from 2026-12-28; default applied, product owner to review) | Old wording (replaced 2026-12-28) |
|---|---|---|---|
| F-009 AC-11.2 | B-074, D-9 | (web) Given the title, the description, **the place of a common-area complaint**, a comment, an internal note, a resolution note, a reason or the text of a rating, When a handler takes it away with a reason of 5 to 200 characters, Then **the text itself is deleted from the record** (not only hidden) and its place reads "Removed by the committee on <date>"; the rest of the complaint stays. The reason is seen by handlers only **and is kept for good; a hint beside the reason field says so**. A removed text cannot be brought back. [Q17] | The same sentence without "the place of a common-area complaint" and without the words on the hint |
| F-005 AC-11.1 | B-052, D-1 | Given a flat with a bill paid late or still unpaid, When its next monthly bill is generated (by hand or by the system), Then the new bill has one extra last line "Late fee" with the amount of BR-14, and its details list **for each late bill the reader may see** (the committee: every bill; an Owner: US-16; a Tenant: bills dated from his move-in): bill number, days counted up to, and amount. **The parts that come from bills he may not see are one row "Earlier dues of the flat" with the amount only. The rows add up to the line. The same holds for a one-time bill.** | "…and its details list for each late bill: bill number, days counted up to, and amount." |
| F-005 AC-15.4 | B-052, D-1 | Unchanged, with one sentence added: **"The same holds for the late-fee details of a bill (AC-11.1): what comes from bills the person may not see is one row 'Earlier dues of the flat' with the amount only."** | No word on the late-fee details; AC-11.1 and AC-15.4 disagreed |
| F-007 AC-5.5 | B-060, D-2 | Given the setting is turned **Off**, Then expenses that are Waiting for approval or Rejected keep their status (nothing is approved by the switch); another person can still approve or reject them, and when the Sender saves one again it becomes Recorded (AC-4.3). **Every other Active Society Admin and every Active Treasurer gets a message that names who switched the setting and when; the same message goes out when it is turned On.** | The same sentence without the message |

Not corrected by me: **F-025 AC-8.3 / AC-8.7** (B-092), the architect decides and notes it (AC-B092.3). **F-025 AC-3.2 / AC-11.4** give way for mails to a mailbox that is not confirmed (D-21, AC-B097.4); the feature file is not changed until the product owner has reviewed D-11 and D-21.

## 5. Defaults applied, product owner to review (none is approved)
D-1 to D-14: `fix-round-plan.md` section 5, used above at B-052, B-060, B-067, B-076, B-089, B-065, B-091, (D-8: batch 1), B-074, B-073, B-097, (D-12: not in this round), B-044 and at every Hindi and Marathi text.

New in this file
| # | Item | Question | Default (the safest one that stops nothing) |
|---|---|---|---|
| D-15 | B-090 | How many people does a shared device remember? | The last 5 |
| D-16 | B-095 | How many of the 10 login mails an hour are kept for known devices? | 2; the total stays 10, so no mailbox gets more mail than today |
| D-17 | B-089 | Whose number may the operator free, and whom does he call back? | Any registered person; he calls back the registered number of that person; a resident asks through a Society Admin of his society |
| D-18 | B-094 | Do refused actions of a Society Admin have a limit of their own? | No: they count in the same 50 an hour |
| D-19 | B-073 | How often is a warning repeated? | At most once in 24 hours for one cause, and once when it ended; in English |
| D-20 | B-065 | Are PDFs stored before the scan checked afterwards? | No: no real society has data. Before a society with older PDFs goes live, this must be asked again |
| D-21 | B-097 | A mailbox that is not confirmed and shared by two people: whose code is it? | The mail names nobody; each code works only where it was asked for |
| D-22 | B-067 | Do Urgent notices count in the 20? | No: they keep their own limit of 3 |
| D-23 | B-076 | Whose steps count in the 10? | All handlers of the complaint together; not the raiser, not HSP itself |
| D-24 | B-052 | Who gets the row "Earlier dues of the flat"? | A Tenant for bills before his move-in, an Owner for bills before "owner since"; the committee sees every row |

## 6. Open questions
None is held back by me: every new question had a safe default (D-15 to D-24). Still with the product owner and not touched by this file: mail provider and sender domain (F-025 Q18), F-012.1, public or private repository, required CI jobs (B-088), the reading of the Hindi and Marathi texts (B-024, Q19).

## 7. Edge cases
| # | Case | What happens |
|---|---|---|
| E-1 | The operator frees a number while the stranger goes on | AC-B089.2: the owner's next request gets a code |
| E-2 | The old mailbox no longer exists | The mail is handed over once; a failure is in the delivery record, the change stays (as F-025) |
| E-3 | The scan service comes back | The next PDF upload works; nothing was queued while it was away |
| E-4 | The 20th notice and an Urgent one at the same moment | Each takes a place of its own limit (AC-B067.2, AC-B067.3) |
| E-5 | A reason of only spaces of Unicode | Refused as empty (AC-B055.1, AC-B057.1) |
| E-6 | A Tenant who moved in before every late bill | He sees every row; no row "Earlier dues of the flat" with ₹0.00 |
| E-7 | The approval is switched by the only Society Admin and there is no Treasurer | Nobody gets a message; the audit rows stay (known rest, F-025 Q11 has the same) |
| E-8 | A place was removed and a handler searches for a word of it | Nothing is found (AC-B074.2) |

## 8. Out of scope
B-001, B-006, B-013, B-014 (rest), B-021, B-031, B-036, B-037, B-041, B-042, B-053, B-088, B-100 (plan section 6); batch 1 (built); DC-1 to DC-17; a real server, domain, certificate and mail provider; a button for Society Admins that frees a number; PDFs for residents; a change of any permission; a new approval rule for expenses.

## 9. Reuse notes
| Need | Existing piece to reuse |
|---|---|
| Limits that hold with two servers | `ActionTries` (F-025), `ExportGate`, `NoticeLock` with the Urgent limit, `UploadTries` |
| Folded row | The row "Other dues of the flat" of payments (`BillingVisibility`, F-005 AC-15.4) |
| Operator command | `OperatorCommandIT`, the commands `change-email`, `renew-invite` (F-025 US-10) |
| New message type | Templates and the Source gate of F-010; the draft bundle of F-025 for texts that are not approved |
| Reasons | `cancelReasonSchema`, `ExpenseRules.text`, `expense-rules.json` |
| Natural order | The list kits (one place for every list) |
| Removal of a text | The removals of F-009 (V25 list of kinds) |

## 10. Traceability (plan → criteria)
| Batch | Item → criteria |
|---|---|
| 2 | B-062 → AC-B062.1 to .4 · B-046 → AC-B046.1 to .5 · B-093 → AC-B093.1 to .3 · B-028 → AC-B028.1 to .3 |
| 3 | B-004 part 1 → AC-B004.1 to .11 |
| 4 | B-004 part 2 → AC-B004.12 to .20 · B-030 → AC-B030.1 to .4 · B-073 → AC-B073.1 to .6 |
| 5 | B-089 → AC-B089.1 to .7 · B-090 → AC-B090.1 to .4 · B-095 → AC-B095.1 to .3 |
| 6 | B-091 → AC-B091.1 to .5 · B-092 → AC-B092.1 to .3 · B-097 → AC-B097.1 to .4 · B-096 → AC-B096.1 to .3 · B-094 → AC-B094.1 to .3 · B-098 → AC-B098.1 to .3 |
| 7 | B-065 → AC-B065.1 to .6 · B-084 → AC-B084.1 to .3 · B-069 → AC-B069.1 to .3 |
| 8 | B-082 → AC-B082.1 to .3 · B-083 → AC-B083.1 to .3 · B-085 → AC-B085.1 to .3 · B-044 → AC-B044.1 to .4 |
| 9 | B-067 → AC-B067.1 to .4 · B-074 → AC-B074.1 to .4 · B-075 → AC-B075.1 to .3 · B-076 → AC-B076.1 to .4 · B-077 → AC-B077.1 to .3 · B-072 → AC-B072.1 to .4 |
| 10 | B-048 → AC-B048.1, .2 · B-055 → AC-B055.1 to .3 · B-057 → AC-B057.1, .2 · B-050 → AC-B050.1 to .3 · B-049 → AC-B049.1, .2 · B-059 → AC-B059.1 to .4 · B-052 → AC-B052.1 to .6 · B-060 → AC-B060.1 to .5 |
| 11 | B-043 → AC-B043.1 to .3 · B-022 → AC-B022.1, .2 · B-087 → AC-B087.1 to .3 · B-024 part → AC-B024.1, .2 · B-007 O-4 → AC-B007.1, .2 |

42 items, 166 criteria. Old criteria corrected: F-009 AC-11.2, F-005 AC-11.1, F-005 AC-15.4, F-007 AC-5.5.

## 11. For the architect: what I saw and did not decide
1. **B-097:** the name of the society is also typed by another person and stands in the same mails. The finding and D-11 speak of the person's name only; I did not widen it. Please say in the design whether the society name needs the same care.
2. **B-097 against F-025 AC-3.2 and AC-11.4** ("each mail names the person it is for"): they cannot both hold for a mailbox that is not confirmed. D-21 lets the old criteria give way there.
3. **B-095 against F-025 AC-12.4** ("at most 10 an hour in all"): D-16 keeps the total at 10. If your design needs places on top, AC-12.4 changes and the product owner must be told.
4. **B-077 and B-067:** the complaint texts lose their numbers; the notice limit names its figure, as the Urgent limit does. This is meant: only handlers and managers read the notice text.
5. **B-052:** two labels will exist, "Other dues of the flat" (payments) and "Earlier dues of the flat" (late fee). D-1 names the second; I kept both.
6. **B-046.5:** a full queue must not stop login codes. The item does not say it in these words; it follows from F-025 (the same queue now decides whether people can log in).
7. **D-14:** new mail texts in Hindi and Marathi must sit where they are not sent before approval (as the draft bundle of F-025).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | Phase 1 phase-end fix round, step 3 (design for batches 2 to 11), folder `docs/phases/P1-core/` |
| **Branch** | `phase/P1-phase-end-fix-round` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes, once `01-requirements.md` is committed and pushed by the coordinator (the business analyst has no shell) |
| **Command** | No slash command knows a phase folder. Use the prompt below |
| **Waiting on you** | Nothing blocks. To review: defaults D-1 to D-24 (none approved), first D-5 with D-17 (B-089) |

**Copy-paste prompt:**
> Use the **architect** agent for the **Phase 1 phase-end fix round, step 3 (design for batches 2 to 11)** (`docs/phases/P1-core/`).
> 1. Read first: `CLAUDE.md` → `docs/phases/P1-core/fix-round-plan.md` (sections 2 to 6) → `docs/phases/P1-core/01-requirements.md` (all of it; section 11 is written for you) → the latest note in `docs/phases/P1-core/HANDOFF.md` (business-analyst → architect, 2026-12-28) → the rows of the items in `docs/PROJECT_PLAN.md` section 5 → ADR-006, ADR-015, ADR-017 and the designs of F-025, F-010, F-009 and F-005 where an item changes them.
> 2. Work on branch `phase/P1-phase-end-fix-round`. Never commit to `housing_society_1`, never force-push, never merge, never delete a branch, never change a repository setting.
> 3. Check before starting: the branch is checked out and pushed, step 2 in `fix-round-plan.md` says Done, `01-requirements.md` exists, no uncommitted change in tracked files (the untracked folder `Claude outputs/` belongs to another matter: leave it, never commit it). If any is false, stop and report BLOCKED.
> 4. Your task: write `docs/phases/P1-core/02-design.md`: the decisions of plan section 4 (B-092: which criterion gives way, with the dated note in F-025; the proxy as an ADR; where limits are counted so that they hold with two servers, and every figure; B-028; migration as its own step; pool and queue; one design for B-089, B-090 and B-095 with ADR-006 amended; the places and the share per society for B-091, how far back a role counts for B-096; the scan service with ADR-017 amended; the way of the warning; key and change of the key; the plural in Templates; the API change of the bill breakdown; the new message type), a task list for each batch with the criteria `AC-B0XX.n` each task meets, and the numbers of the new migrations (the next free one is V34; B-074 needs one).
> 5. Use the defaults D-1 to D-24 as they stand; none is approved, mark each "Default applied, product owner to review". Do not widen the scope. Answer the seven points of `01-requirements.md` section 11. A design must not tell a stranger whether a number is registered.
> 6. Watch out: the repository is public. Describe open weaknesses by their effect only, no personal data, no secret. No hosting provider is chosen: the server definition must not depend on one. Stage files by name, no `git add -A`. Use Node 24 for commits.
> 7. Set step 3 in `fix-round-plan.md`, append your note to `HANDOFF.md`, commit (`P1: design — 02-design.md`) and push. The round runs without stopping: the next agent is **developer** (step 4, batches 2, 3, 4). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
