# Phase 1: the choices HSP made for you, to review
**For:** the product owner · **Prepared by:** Manager, 2026-12-30 · **State: waiting for your answer. Nothing in this list is approved.**

While the features were built, some business questions had no answer yet. Each time HSP took a careful choice, a "default". There are 147 of them in six features. This page says in one sentence what HSP does now.

**Not in this list:** the 53 defaults D-1 to D-53 of the fix round. You approved those on 2026-12-30. Where one of them answers or changes a line below, the last column says so; the rest of that line is still open.

**How to answer.** One sentence is enough:
- "All as they are", or
- "All as they are, except F-006 Q5: no late fee on fines" (the number and what you want instead).

A choice you want to change becomes a change request with its own place in the plan. It does not have to be built before Phase 1 is signed off, unless you say so. The full question with reasons and costs is in `01-requirements.md`, section 10, of each feature; F-008 Q21 to Q25 and F-025 N-1 to N-17 are in the design and the developer's notes.

## 1. The ten that matter most
| # | What HSP does now | The alternative |
|---|---|---|
| **1. F-006 Q5** (money) | An unpaid one-time bill, also a fine, gets the society's late fee on the next monthly bill, like any other bill. No late fee is charged while the society has it switched off, and the Treasurer can waive it | No late fee on one-time bills |
| **2. F-006 Q6** (money, who sees) | A tenant sees the one-time bills of his flat from the day he moved in, also a repair charge that is meant for the owner | Charges that only owners see |
| **3. F-007 Q5** (who sees) | Residents see nothing of what the society spends: no expenses, no bill photos, no summary | A statement for residents, for example a yearly summary |
| **4. F-007 Q4** (money, who may do) | An approved expense cannot be changed, but any one Society Admin or Treasurer can cancel it alone, with a reason | Cancelling also needs a second person |
| **5. F-008 Q13** (privacy) | Society Admin and committee members see by name, flat and time who has opened a notice | Only numbers and no names, or names for the Society Admin only |
| **6. F-009 Q1** (privacy) | Only the person who raised a complaint sees it; nobody else of the flat does, not even the owner of a rented flat | The household sees it too, or the owner sees the complaints about his flat |
| **7. F-009 Q2** (privacy) | The Society Admin and every committee member read all complaints with name and flat, also a complaint about one of them; the Treasurer reads none | A committee member sees only the complaints given to him, or the Treasurer reads them too |
| **8. F-012 Q4** (legal) | Every flat with an unpaid amount after the due date is on the "Overdue dues (defaulters list)", from the first day and from one paisa; the page says that the committee decides who is a defaulter. "Defaulter" can have a legal meaning, and the law was not checked for this project | A limit in days or in rupees before a flat is on the list |
| **9. F-025 Q4** (who may do) | A Society Admin can change the login e-mail address of a person of his society, so a dishonest one could take over an account; it is recorded and both mailboxes are told, but it is not prevented | Only the operator of HSP may change it; every lost mailbox is then work for your team |
| **10. F-025 Q1** (privacy) | Up to four people of a society may use the same e-mail address, and everybody who reads that mailbox can log in as each of them; a person with a committee role needs an address of his own | Every person needs an own address |

If you have a little more time, look next at F-007 Q14, F-009 Q6, F-009 Q16, F-012 Q3 and F-012 Q5.

## 2. All of them, by feature
"Open" means: waiting for your answer.

### F-006 Extra and one-time charges (13)
| # | What HSP does now | State |
|---|---|---|
| Q1 | A charge is the same amount for every flat, or a rate per square foot | Open |
| Q2 | The flat gets a separate bill at once, not a line on the next monthly bill | Open |
| Q3 | The charge has the date of today, and the Treasurer chooses a due date up to 60 days later | Open |
| Q4 | There are four fixed kinds: repairs and works, event or festival, fine / penalty, other | Open |
| **Q5** | An unpaid one-time bill gets the society's late fee, also a fine | Open, **top 10** |
| **Q6** | Tenants see one-time bills from the day they moved in; family members and committee members do not | Open, **top 10** |
| Q7 | Those who may see the bill get a message in HSP, on the phone and by e-mail; there is none when a bill is cancelled | Open |
| Q8 | A wrong charge is never edited: it is cancelled with a reason and made again; a bill that was paid directly can be cancelled only after the payment is reversed | Open |
| Q9 | Charges are made and cancelled on the web only; everybody sees his bills on web and phone | Open |
| Q10 | Society Admin and Treasurer make and cancel charges without a second person | Open |
| Q11 | One-time charges work before the monthly billing is set up | Open |
| Q12 | The Hindi and Marathi texts were written by the developer and are used as they are until somebody reads them (B-024) | Open |
| Q13 | No GST is added | Open |

### F-007 Expenses (19)
| # | What HSP does now | State |
|---|---|---|
| Q1 | Society Admin and Treasurer enter, change, cancel and approve expenses; committee members see nothing | Open |
| Q2 | Approval by a second person is one switch, off at the start, and only a Society Admin can change it; turning it on needs two people who can approve | Partly answered: D-2 keeps the rule and tells every other Society Admin and Treasurer when it is switched. "Off at the start" is open |
| Q3 | Nobody approves an expense he sent himself, and while it waits only he can change it | Open |
| **Q4** | An approved expense is never changed; one Society Admin or Treasurer can cancel it alone, with a reason | Open, **top 10** |
| **Q5** | Residents see no expenses, bill photos or summary | Open, **top 10** |
| Q6 | There is a fixed list of 14 categories | Open |
| Q7 | The vendor is a typed name; there is no list of vendors | Open |
| Q8 | The amount is the full amount paid with taxes, up to ₹9,99,99,999.99; GST and TDS are not shown apart | Open |
| Q9 | The way of payment and a reference are optional notes; unpaid bills and part payments are not followed | Open |
| Q10 | An expense may be dated up to 365 days back, and a month is never closed | Open |
| Q11 | Photos (JPEG, PNG) and PDFs can be attached, up to five files of 5 MB; a file is not required | Partly answered: D-6 keeps PDFs, with a virus check. Number, size and "not required" are open |
| Q12 | Photos are stored without the place and the camera data; a PDF is stored as it came | Partly replaced: every new PDF is now checked for viruses (D-6). The rest is open |
| Q13 | Only Society Admin and Treasurer can open a bill file, and no link works without a login | Open |
| Q14 | Files stay as long as the expense; a wrong or private file on an approved or cancelled expense cannot be removed in HSP, only by the operator | Open |
| Q15 | On the phone one can look, approve and reject; everything else is on the web | Open |
| Q16 | The other people who can approve are told that an expense waits, and the sender is told the result; residents get no message | Open |
| Q17 | The Hindi and Marathi texts are drafts in use (B-024) | Open |
| Q18 | The summary shows each month by category and the months of the financial year, on the screen | Open |
| Q19 | No expense repeats by itself | Open |

### F-008 Notices and news (25)
| # | What HSP does now | State |
|---|---|---|
| Q1 | Notices and news are the same thing; "News" is one of the categories | Open |
| Q2 | Society Admin and committee members write and publish; the Treasurer only reads | Open |
| Q3 | Every notice is for the whole society; there is none for one wing or for owners only | Open |
| Q4 | There is a fixed list of nine categories | Open |
| Q5 | The text is plain, and a web address in it cannot be clicked | Open |
| Q6 | Photos and PDFs, up to five files of 5 MB for a notice, uploaded by those who manage notices | Partly answered: D-6 keeps PDFs, with a virus check. Number and size are open |
| Q7 | At first PDFs were passed on without a virus check | **Replaced by D-6 (approved):** each PDF is checked, and without the check none is accepted. Two sentences in HSP still say the old thing (B-124) |
| Q8 | A notice can be kept as a draft, but it cannot be published by itself at a set time | Open |
| Q9 | A notice can have a last day; after it residents no longer see it, and the committee still does | Open |
| Q10 | At most three notices are pinned to the top | Open |
| Q11 | A published notice can be corrected; it then shows "Updated", and no second message is sent | Open |
| Q12 | Opening a notice counts as reading it, and the notice tells people that the committee can see this | Open |
| **Q13** | Society Admin and committee members see by name who has read a notice; nobody else sees anything about it | Open, **top 10** |
| Q14 | A new resident sees all current notices, and a person who moved out sees none | Open |
| Q15 | Each new notice sends a message in HSP and to the phone, but no e-mail | Open |
| Q16 | Society Admin and committee members may publish urgent notices, at most three in 24 hours | Partly answered: D-22 keeps the separate limit of three. Who may do it is open |
| Q17 | On the phone notices are only read; they are written on the web | Open |
| Q18 | Residents read "From the committee of …" and not who wrote it | Open |
| Q19 | Nothing is deleted by itself; the committee can take a file away at any time | Open |
| Q20 | The Hindi and Marathi texts are drafts in use (B-024) | Open |
| Q21 | Before publishing, HSP shows how many people get the message, without the person who publishes | Open |
| Q22 | A draft does not remember "Pin to the top" | Open |
| Q23 | An expired notice can be corrected without being shown again | Open |
| Q24 | When the committee reads a notice, it counts in "Read by x of y" | Open |
| Q25 | An urgent notice that was withdrawn still counts in the three | Open |

### F-009 Complaints (32)
| # | What HSP does now | State |
|---|---|---|
| **Q1** | Only the person who raised a complaint sees it, nobody else of the flat | Open, **top 10** |
| **Q2** | Society Admin and every committee member read all complaints with name and flat; the Treasurer reads none | Open, **top 10** |
| Q3 | Residents do not see complaints of others, also not about common areas | Open |
| Q4 | Owners, tenants and family members can raise a complaint; the committee cannot raise one for somebody else | Open |
| Q5 | A complaint is given to a committee member; the worker is only a typed name that the committee sees | Open |
| Q6 | The resident closes a complaint; without an answer it closes by itself after seven days, and he can say "not solved" twice | Open |
| Q7 | Residents read "Committee" and not the name of the person who handles the complaint | Open |
| Q8 | There is a fixed list of 11 categories, and none for bills | Open |
| Q9 | The target is an answer within 4 or 12 helpdesk hours (08:00 to 20:00) and a solution within 2, 3, 7 or 15 days, by category, the same for all societies | Open |
| Q10 | Residents do not see these targets | Open |
| Q11 | Only the committee is reminded: when no answer came, the day before the target for the long categories, when the target has passed, and once a week on Monday | Open |
| Q12 | Messages come in HSP and on the phone, not by e-mail, and never show the title or the text of the complaint | Open |
| Q13 | Only photos can be attached, no PDF: three on a complaint, two on a comment, 15 in all | Open |
| Q14 | The resident can give one to five stars once, up to 30 days after closing; he and the committee see it | Open |
| Q15 | A person can raise 5 complaints in 24 hours, have 10 that are not closed, and write 20 comments an hour | Open |
| Q16 | The texts are kept as long as the society uses HSP; the photos are deleted 12 months after closing | Open |
| Q17 | The committee can remove a text or photo of a resident, with a reason; it is really deleted | Partly answered: D-9 adds the place of the complaint. The rest is open |
| Q18 | Residents can do everything on the phone; the committee does most things there and some only on the web | Open |
| Q19 | A committee member may handle a complaint he raised himself; the history shows it | Open |
| Q20 | A complaint has no priority; the category sets the targets | Open |
| Q21 | When the committee writes, "Internal note" is chosen at first and not "Reply", so nothing goes to the resident by mistake | Open |
| Q22 | The Hindi and Marathi texts are drafts in use (B-024) | Open |
| Q23 | Complaints are numbered like `C-1042` | Open |
| Q24 | A resident cannot change a complaint after sending it; he can add comments and take back his own photos | Open |
| Q25 | A photo that could not be uploaded because the server was busy still counts in the 60 tries an hour | Open |
| Q26 | A person who moved out keeps the old messages about his complaints, but can no longer open the complaints | Open |
| Q27 | A photo that was removed no longer counts in the 15 | Open |
| Q28 | When the server was down on Monday morning, the weekly summary comes later that Monday, but not on another day | Open |
| Q29 | Seven and 30 days are counted in hours from the moment, and 12 months by the calendar | Open |
| Q30 | Complaints that a person can no longer see, because he left the flat, do not count in his 10 | Open |
| Q31 | The menu says "My complaints" for everybody, and the committee also has "All complaints" | Open |
| Q32 | "Reopen" by the committee and the name of the worker can be changed on the web only | Open |

### F-012 Dashboard and reports (23)
| # | What HSP does now | State |
|---|---|---|
| Q1 | "Income" is the money received from flats; the amount billed stands beside it | Open |
| Q2 | The Society Admin sees everything, the Treasurer the money, committee members the complaint figures, residents nothing | Open |
| Q3 | Committee members do not see how much was collected, not even the total | Open |
| **Q4** | Every flat with an unpaid amount after the due date is on the defaulters list, from day one; the page says that the committee decides | Open, **top 10** |
| Q5 | Society Admin and Treasurer can save the defaulters list as a file with flat, owner's name and amounts, without phone number or e-mail; each file is recorded | Open |
| Q6 | Figures are for a month or a financial year, up to 60 months back; only the payments file takes two free dates | Open |
| Q7 | A bill belongs to the month in which it was made | Open |
| Q8 | What is still to be paid is shown as of today only | Open |
| Q9 | The files have English headings | Open |
| Q10 | Files are Excel or PDF, not CSV | Open |
| Q11 | Dues, payments and expenses can be saved as files, but not complaints and not bills | Open |
| Q12 | The phone shows the dashboard; reports and files are on the web | Open |
| Q13 | No monthly summary is sent by e-mail | Open |
| Q14 | There are figures and tables, and no charts | Open |
| Q15 | The dashboard has its own place in the menu, and the home page stays as it is | Open |
| Q16 | The complaint statistics are numbers only: no names, and nothing about single committee members | Open |
| Q17 | Residents see none of these figures | Open |
| Q18 | Other income, such as bank interest, is not in the report, and the report says so | Open |
| Q19 | One payments file holds at most 366 days and 50,000 rows, an expenses file one year and 20,000 rows, a PDF 2,000 rows; a person makes one file at a time and 30 an hour | Open |
| Q20 | The Hindi and Marathi texts are drafts in use (B-024) | Open |
| Q21 | HSP records every file that somebody makes | Open |
| Q22 | A server makes two files at a time; the next person waits up to 10 seconds and is then asked to try again | Open |
| Q23 | The expenses list can also be shown for a whole financial year | Open |

### F-025 Login codes by e-mail (35)
Q18 (which mail provider and which sender address) is not a default: only you can answer it, before the first real society.
| # | What HSP does now | State |
|---|---|---|
| **Q1** | Up to four people of a society may share an e-mail address; a person with a committee role needs an own one | Open, **top 10** |
| Q2 | The login page does not show to which address the code went, not even a part of it | Open |
| Q3 | To change his own address, a person needs a code from the old mailbox and one from the new one | Open. D-26 and D-41 add the time allowed and when a change must wait |
| **Q4** | Only a Society Admin of the same society, or the operator, can change the address of somebody else; all sessions of that person end and both mailboxes are told | Open, **top 10** |
| Q5 | A code is sent to an address nobody has confirmed yet, and the first login confirms it | Open |
| Q6 | A login code is valid for 10 minutes | Open |
| Q7 | HSP sends at most 1,000 login mails, 200 mails about accounts and 2,000 other mails a day | Partly answered: D-27 keeps 40 of the 200 for messages to former mailboxes. The three totals are open and depend on the mail provider |
| Q8 | With several societies, each gets an equal share of the login mails and of the other mails, never less than 200 | Open |
| Q9 | A stranger who keeps asking for codes can block logins on a new device for as long as he goes on; a device used before keeps three codes a day, and no Society Admin has a button to end the block | Partly answered: D-5 (no button; the operator frees the number after a call back). The rest is open |
| Q10 | A person without an e-mail address can go on working and sees a notice that stays | Open |
| Q11 | When somebody else changes the address or number of a committee person, every other Society Admin is told in HSP | Partly answered: D-28 also covers a role held in the 7 days before or after. The rest is open |
| Q12 | A Society Admin can make 50 invitations and changes an hour; a resident can add 10 family members a day and have five refused | Partly answered: D-18 and D-44 say what counts in the 50. The figures are open |
| Q13 | HSP does not mail the invitation; the admin still shares a text himself | Open |
| Q14 | The operator can renew the invitation of a Society Admin only | Open |
| Q15 | Before the operator changes the address of an admin, he calls back the registered number and notes date and case | Open |
| Q16 | Admins do not see in the message log that a login code was sent | Open |
| Q17 | Treasurer and committee members do not see e-mail addresses, only "yes", "not confirmed" or "missing" | Open |
| Q19 | The Hindi and Marathi texts are drafts, and mails go out in English until you approve them | Partly answered: D-14 has the same rule for the newer texts. The texts themselves are not approved |
| N-1 | An e-mail address may hold only the usual Latin letters, digits and signs | Open |
| N-2 | An invited person who has never logged in gets only mails about a change of his address, no message in HSP | Open |
| N-3 | The three extra codes a day for known devices are for the number, not for each device | Open |
| N-4 | A wrong code does not use up one of the three address changes a day | Open |
| N-5 | When the operator changes the address of a committee person, every Society Admin except that person is told | Open |
| N-6 | An old address that breaks the new rules stays until it is changed; no code is sent to one that is not a real address | Open |
| N-7 | At first all societies shared one number of mails about accounts | **Replaced by D-27 (approved):** each society has a share of these mails, and one of the messages to former mailboxes |
| N-8 | When a person is switched on again, the rule of four people for one address is checked | Open |
| N-9 | A device stays "known" after logging out, for 90 days after the last login | Open |
| N-10 | When a society has used up its mails of the day, only the operator sees it, in the log | Open |
| N-11 | A person who asks for a fourth code to the same mailbox within an hour reads when he can try again | Open |
| N-12 | The mails about a changed address begin with "Hello" and the name | Partly replaced by D-11 (approved): a mail to an address nobody has confirmed names no person |
| N-13 | "Send again" can be used after 60 seconds | Open |
| N-14 | A person whose stored address is not a real address is sent to his Society Admin | Open |
| N-15 | A change of capital letters only is no change of the address | Open |
| N-16 | A family member who is refused because of the address counts in the five refused tries of a resident; a form that is not complete does not | Open |
| N-17 | HSP remembers the ten newest devices of a person | Open |
