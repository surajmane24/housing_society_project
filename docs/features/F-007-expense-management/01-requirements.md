# F-007 Expense management: Requirements
**Author:** business-analyst · **Date:** 2026-12-23 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (F-007, F-012, F-021 and F-022 rows, backlog B-041, B-051, B-055, Phase 1 phase-end checks), `docs/FEATURE_REGISTRY.md`, F-006 `06-manager-review.md` and the last note of its `HANDOFF.md`, F-010 `01-requirements.md` section 1a (row F-007: `EXPENSE_APPROVAL_NEEDED`, `EXPENSE_DECIDED`), F-005 and F-006 `01-requirements.md` (form, cancel and audit rules), `docs/architecture/ARCHITECTURE.md` (row "Files"), ADR-004 (local S3), and the code named in section 11.

**Standing decisions of the product owner that apply here:**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For F-007 (2026-12-23):** "For business questions, use the recommended defaults, record them in the requirements, and list them for me at the end. Ask me only if there is no safe default." So every question of section 10 has its default **applied**; the acceptance criteria are written on the defaults. Rules marked **[Qn]** rest on question Qn; the product owner can still change them, at the latest before the developer starts. **No question is blocking.**

## 0. Scope in one view
The plan row: "Monthly expenses with category, vendor, bill photo upload, approval by second admin (optional), monthly summary." Nothing else is added. No backlog item is carried into F-007. The rule of B-051 for new requests applies (section 13).

F-007 is the **first feature that stores uploaded files**. No file storage code exists today (section 11), so the rules of US-2 are also the first rules for every later upload (F-008, F-009, F-011, F-017).

## 1. Goal & business value
The Treasurer records what the society spends: date, category, who was paid, amount, and a photo or PDF of the bill. A society can ask that a second Admin or Treasurer approves every expense before it counts. A monthly summary shows the spending per category.
Business value: today expenses sit in a paper file and an Excel sheet of one person. With F-007 the committee has every expense with its bill in one place, checked by a second person where the society wants that, and F-012 (expense vs income) and F-022 (accounts) get their figures from it.

## 2. Roles affected
| Role | In F-007 |
|---|---|
| Society Admin | Enters, changes, cancels, approves and rejects expenses; opens bill files; sees the summary; **alone** switches "approval by a second person" on or off [Q1, Q2] |
| Treasurer | The same, except the switch (he sees it, cannot change it) |
| Committee member | No access (as bills and dues: F-004 Q4, F-005 Q13) [Q1] |
| Resident – Owner, Tenant, Family member | **No access to expenses, files or the summary** [Q5]. What the committee later reports comes with F-012 (section 9) |
| System (job) | Deletes files that belong to no expense (AC-2.10) |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Expense:** one amount the society paid (or is paying) to one vendor, with its date, category and bill files.
- **Vendor ("Paid to"):** the shop, company, authority or person who got the money. A typed name, not a list [Q7].
- **Bill file (short: file):** a photo (JPEG, PNG) or a PDF of the vendor's bill, receipt or voucher, attached to an expense.
- **Approval setting:** the society switch "Expenses need approval by a second person". Off for every society until a Society Admin turns it on.
- **Status:** **Recorded** (saved while approval was Off; counts at once), **Waiting for approval**, **Approved**, **Rejected**, **Cancelled**.
- **Counted expense:** status Recorded or Approved. Only counted expenses are in totals and summaries.
- **Sender:** the person whose save put the expense into "Waiting for approval" (he entered it, or he was the last to change it).
- **Expense month:** the calendar month of the expense date (Asia/Kolkata), never the day it was typed in. **Financial year:** 1 April to 31 March.
- "Bill" in this document means the **vendor's** bill. It is not a maintenance bill of F-004.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or section 6 puts the screen on one platform [Q15]. On mobile, "Then" is proven by automated tests. "Not found" means the same answer as for an id that does not exist. Amounts are INR with 2 decimals, shown with `formatInr`; dates dd-MMM-yyyy in Asia/Kolkata. Text lengths are counted in characters after the spaces at both ends are removed (lessons B-050, B-055).

### US-1 Enter an expense
As a Treasurer I want to record an expense with its date, category, vendor and amount so that the society's spending is complete.
- **AC-1.1** (web) Given "New expense", When I open it, Then I see the form of section 5.1 with expense date = today, nothing else filled in, and one line that says whether a second person must approve ("This expense will wait for approval by another Admin or Treasurer" or nothing).
- **AC-1.2** (web) Given valid data and the approval setting Off, When I save, Then the expense exists with status **Recorded**, "entered by" me and the time, it is in the list and in the summary of its expense month at once, and an audit row is written.
- **AC-1.3** (web) Given the approval setting On, When I save a valid expense, Then its status is **Waiting for approval**, I am its Sender, and it is in no total until it is approved (US-6).
- **AC-1.4** (web) Given no date, no category, a category outside the list, no vendor, a vendor shorter than 2 or longer than 100 characters, a description over 200 characters, a bill number over 30 characters, a payment reference over 35 characters, a payment mode outside the list, or any text with control or format characters, When I save, Then I see an error at that field, all errors at once, and nothing is saved.
- **AC-1.5** Given an amount of `0`, a negative amount, more than 2 decimals, an exponent form (`1e3`), or an amount above ₹9,99,99,999.99, When I save, Then the amount field shows an error and nothing is saved. Given `0.01` or `99999999.99`, Then it is accepted and stored exactly.
- **AC-1.6** Given an expense date after today, or more than 365 days before today, When I save, Then the date field shows an error. "Today" is the day in Asia/Kolkata: at 00:30 IST on 01-Jan-2027 the date 01-Jan-2027 is accepted, and the expense is in January 2027.
- **AC-1.7** Given I press "Save" twice, or the browser sends the same request again after a lost connection, When both arrive, Then exactly one expense exists and both answers show it. Given the same form key with other content, Then the second request is refused and nothing changes.
- **AC-1.8** Given any error while saving (a field, a file, the storage), Then nothing is saved: no expense, no file attached, no notification; the form keeps my values and my chosen files.
- **AC-1.9** Given a vendor, description or bill number such as `<script>alert(1)</script>` or `=1+1`, Then it is stored and shown as plain text everywhere (list, details, summary links, notification).

### US-2 Attach the bill as photo or PDF
As a Treasurer I want to attach photos or a PDF of the bill so that everybody who checks the expense sees the proof. As the product owner I want these files protected, because bills carry personal data.
- **AC-2.1** (web) Given the expense form (new or change), When I choose files, Then I can attach up to **5** files of the kinds **JPEG, PNG or PDF**, each at most **5 MB**, and I see each chosen file (a small picture, or a PDF mark) and can take it away before saving. An expense without a file is allowed [Q11].
- **AC-2.2** Given a file that is empty, larger than 5 MB, a sixth file, or a file whose **content** is not JPEG, PNG or PDF (for example an HTML, SVG, GIF, HEIC or program file named `bill.jpg`), a picture that cannot be read, or a picture of more than 50 million pixels, When I attach or save, Then that file is refused with a message that names the reason; the server decides by the content, never by the name or by the type the browser claims. The other files and my form values stay.
- **AC-2.3** (web) Given a JPEG or PNG whose longer side is more than 2,000 pixels (a phone camera photo of 12 megapixels and 8 MB), When I attach it, Then the browser makes it smaller (longer side 2,000 pixels) before sending, and it is accepted. The text of the bill stays readable in the test picture.
- **AC-2.4** Given a photo that carries location (GPS), camera model, time taken, comments or an embedded small picture, When it is saved, Then the stored file carries **none** of that data, the picture stands upright as the camera meant it, and the bytes I sent are stored nowhere. Proven with a test photo that has GPS data and a turned orientation: the file I download has no such data and is upright.
- **AC-2.5** Given a file named `Ramesh salary Dec.pdf`, When it is saved, Then the name I gave is not stored, shown or logged; a download gets a made name of safe characters, for example `expense-2026-12-23-1.pdf`.
- **AC-2.6** Given an expense with files and a person who may see it, When he opens the details, Then pictures are shown on the page and every file has "Download"; a PDF is only downloaded, never shown inside an HSP page. A file is sent as a download that is not kept by a cache and whose type the browser may not guess (as receipts today).
- **AC-2.7** Given a file of an expense, When someone asks for it who is not logged in, Then he is refused (401). Given a Committee member, Owner, Tenant or Family member, Then "You do not have access" (403). Given a person of another society, or a guessed file id, Then "not found". These are the same answers as for the expense itself.
- **AC-2.8** Given the address through which an Admin saw a file, When it is used without a valid login, Then it shows nothing. If the design uses links that work for a short time, such a link opens only that one file and stops working at most **5 minutes** after it was made; no link is written into a log, an audit row or a notification. The storage itself answers nobody who does not come through HSP (no public file, no public list).
- **AC-2.9** Given a person who was Admin or Treasurer and is deactivated or loses the role, When he asks for a file, Then he is refused from his next request on (a short-time link of AC-2.8 at most 5 minutes longer).
- **AC-2.10** Given an expense that I may change (US-4), When I take a file away and save, Then nobody can open that file from that moment, it is deleted from the storage within 24 hours (not only hidden), and the audit row of the change says that a file was removed. Given a file that was uploaded for a form that was never saved, Then it is deleted from the storage within 24 hours.
- **AC-2.11** Given an expense that is Approved or Cancelled, Then its files stay with it and cannot be added to or taken away (US-4). Given a Cancelled or Rejected expense, Then Admin and Treasurer can still open its files.
- **AC-2.12** Given the storage does not answer, When I save an expense with files, Then I see "Files cannot be saved right now. Please try again." and nothing is saved (AC-1.8). When I open the details, Then all data of the expense is shown and each file shows "This file cannot be shown right now".
- **AC-2.13** Given I already have 20 uploaded files that belong to no saved expense, When I upload another, Then it is refused until I save or the 24 hours of AC-2.10 have passed.

### US-3 Expenses list and details
As an Admin or Treasurer I want to find and open every expense so that I can answer questions about the society's spending.
- **AC-3.1** Given the menu item "Expenses", When I open it, Then I see the expenses of the **current month**: expense date, category, vendor, description, amount, status and the number of files; newest date first; paged like every list.
- **AC-3.2** Given the list, When I filter, Then I can choose the month (or "All months"), the category and the status, and sort by date or amount. The line above the table shows the number of expenses found and the sum of the **counted** ones among them.
- **AC-3.3** Given the search box, When I type at least 2 characters, Then the list shows the expenses whose vendor, description or bill number contains the text, ignoring upper and lower case; `%`, `_` and `\` are taken as typed.
- **AC-3.4** Given an expense, When I open it, Then I see all fields of section 5.1, its files (AC-2.6) or "No bill attached", its status, and its history: entered by and when, last changed by and when, sent for approval by and when, approved or rejected by and when with the reason, cancelled by and when with the reason.
- **AC-3.5** Given the list is empty, the filter matches nothing, or loading fails, Then I see the standard states of the list ("Try again" on failure).
- **AC-3.6** Given a person without access to expenses, Then the menu has no "Expenses" item on web or phone.
- **AC-3.7** Given a society with 10,000 expenses, When I open the list or the summary (US-7), Then each appears within 3 seconds on the CI machine.

### US-4 Change and cancel an expense
As a Treasurer I want to correct a wrong entry, and as the product owner I want that no correction slips past the approval.
- **AC-4.1** (web) Given a **Recorded** expense and the approval setting Off, When any Admin or Treasurer changes fields or files and saves, Then it stays Recorded with the new values, "last changed by" is set, and the audit row names the changed fields (with the old and the new value for amount, date, category and status).
- **AC-4.2** (web) Given a **Recorded** expense and the approval setting On, When I change it and save, Then it becomes **Waiting for approval** with me as Sender and leaves the totals until it is approved.
- **AC-4.3** (web) Given an expense that is **Waiting for approval** or **Rejected**, When its Sender changes it and saves, Then it is Waiting for approval again when the setting is On, or Recorded when the setting is Off; an earlier rejection stays in the history. When anybody else tries to change it, Then it is refused with "Only <name of the Sender> can change this expense now", and nothing changes.
- **AC-4.4** Given an **Approved** expense, Then there is no "Change" action, and a change sent straight to the server is refused with "An approved expense cannot be changed. Cancel it and enter it again." [Q4]
- **AC-4.5** (web) Given an expense that is not Cancelled, When any Admin or Treasurer cancels it with a reason of 5 to 200 characters, Then it is **Cancelled**, leaves every total, stays in the list with the reason, who and when, and an audit row is written. A reason of fewer than 5 characters after trimming is refused by the server too.
- **AC-4.6** Given a **Cancelled** expense, Then nothing can be changed, approved or cancelled again, and it cannot be made live again.
- **AC-4.7** Given two people open the same expense and both save, or one changes it while the other approves or cancels, Then the first action wins and the second gets "This expense was changed by someone else. Please open it again."; nothing of the second action is saved.
- **AC-4.8** Given an expense dated 31-Dec-2026, When I change its date to 02-Jan-2027, Then the December summary no longer has it and the January summary has it.
- **AC-4.9** Given an expense dated more than 365 days ago, Then it cannot be changed (the date rule of AC-1.6 holds on every save); it can still be cancelled.

### US-5 Approval by a second person: the setting
As a Society Admin I want to decide whether expenses need a second person so that small societies are not slowed down and larger ones get the check.
- **AC-5.1** Given a society that never saved the setting, Then "Expenses need approval by a second person" is **Off**.
- **AC-5.2** (web) Given the expense settings, When a Society Admin switches the setting, Then it is saved and an audit row holds the old and the new value. A Treasurer sees the setting and cannot change it; a change he sends to the server is refused (403).
- **AC-5.3** (web) Given fewer than two Active people who are Society Admin or Treasurer, When the Society Admin turns the setting On, Then it is refused with "Approval needs at least two Admins or Treasurers".
- **AC-5.4** Given the setting is turned **On**, Then expenses that are Recorded stay Recorded and counted; every expense entered or changed from now on waits for approval (AC-1.3, AC-4.2).
- **AC-5.5** (**corrected 2026-12-28**, Phase 1 fix round, B-060, default D-2 applied, product owner to review; `docs/phases/P1-core/01-requirements.md` section 4) Given the setting is turned **Off**, Then expenses that are Waiting for approval or Rejected keep their status (nothing is approved by the switch); another person can still approve or reject them, and when the Sender saves one again it becomes Recorded (AC-4.3). **Every other Active Society Admin and every Active Treasurer gets a message that names who switched the setting and when; the same message goes out when it is turned On.**
  - *Replaced on 2026-12-28, kept for the record:* ~~Given the setting is turned **Off**, Then expenses that are Waiting for approval or Rejected keep their status (nothing is approved by the switch); another person can still approve or reject them, and when the Sender saves one again it becomes Recorded (AC-4.3).~~

### US-6 Approve or reject an expense
As a second Admin or Treasurer I want to approve or reject what a colleague entered so that no expense counts on one person's word alone.
- **AC-6.1** Given an expense Waiting for approval whose Sender is another person, When I (Society Admin or Treasurer) open it, Then I see its data and files and the actions "Approve" and "Reject". When I approve, Then it is **Approved**, "approved by" me and the time are stored, it is in the totals of its expense month, and an audit row is written.
- **AC-6.2** Given an expense Waiting for approval whose Sender **I** am, Then I see no "Approve" and no "Reject", only "Waiting for another Admin or Treasurer". When I send an approval or a rejection straight to the server, Then it is refused and nothing changes. This holds also when I hold both roles, and for a Society Admin.
- **AC-6.3** Given an expense Waiting for approval of another Sender, When I reject it with a reason of 5 to 200 characters, Then it is **Rejected**, stays out of the totals, and the Sender sees the reason. Without a reason, or with fewer than 5 characters after trimming, it is refused.
- **AC-6.4** Given the Sender changed the expense after I opened it, When I press "Approve" or "Reject", Then it is refused with the message of AC-4.7 and I must look again: I approve exactly what I saw.
- **AC-6.5** Given two people approve or reject the same expense at the same moment, Then one decision is stored and the other person sees "This expense is already approved" (or rejected).
- **AC-6.6** Given I was deactivated or lost the role after I opened the page, When I approve, Then it is refused. Approvals I gave before stay valid.
- **AC-6.7** Given an expense that is Recorded, Approved, Rejected or Cancelled, When someone sends an approval or a rejection, Then it is refused.
- **AC-6.8** Given expenses Waiting for approval whose Sender is another person, When I open the expenses list, Then a line above the list says "<n> expenses wait for your approval" and leads to the list filtered by that status, all months. My own waiting expenses are not counted in <n>.
- **AC-6.9** Given an expense is approved, Then nobody can change its date, category, vendor, amount, texts or files afterwards (AC-4.4, AC-2.11): what was approved is what counts.

### US-7 Monthly summary
As an Admin or Treasurer I want the spending of a month per category so that I can report it to the committee.
- **AC-7.1** (web) Given "Summary", When I open it, Then I see the **current month** and can choose any other month. For the month I see one row per category that has counted expenses, with the number of expenses and the amount, and a total row. Example December 2026: Electricity 2, ₹18,450.75; Security 1, ₹45,000.00; **Total 3, ₹63,450.75**.
- **AC-7.2** (web) Given the month has expenses Waiting for approval, Then a separate line shows their number and amount ("Waiting for approval: 1, ₹12,500.00"), and they are **not** in the total. Rejected and Cancelled expenses are in no figure.
- **AC-7.3** (web) Given the summary, Then below it I see every month of the chosen month's financial year (April to March) with its total of counted expenses and the total of the year so far. A month without expenses shows ₹0.00.
- **AC-7.4** (web) Given a category row, When I click it, Then the expenses list opens with that month, that category and the counted statuses, and its sum (AC-3.2) is the figure of the row.
- **AC-7.5** Given amounts ₹0.10, ₹0.20 and ₹1,234.56 in one category, Then its amount is exactly ₹1,234.86; figures are sums of the stored amounts, never rounded and never worked out with floating point.
- **AC-7.6** Given an expense typed in on 02-Jan-2027 with the expense date 31-Dec-2026, Then it is in the December 2026 summary. Given an expense dated 31-Mar-2027 and one dated 01-Apr-2027, Then they are in the financial years 2026-27 and 2027-28.
- **AC-7.7** (web) Given a month without any expense, Then I see "No expenses in <month>".
- **AC-7.8** Given an expense is entered, changed, approved or cancelled, When I open the summary again, Then the figures show the present state; there is no stored monthly figure that can go stale.

### US-8 Notifications about approval
As a second Admin or Treasurer I want to be told that an expense waits for me, and as the Sender I want to know the decision.
- **AC-8.1** Given an expense becomes Waiting for approval (new, changed while the setting is On, or sent again after a rejection), Then every Active Society Admin and Treasurer **except the Sender** gets one notification `EXPENSE_APPROVAL_NEEDED` by inbox, push and e-mail, under the usual switches of the Category "Committee alerts": "Expense waiting for approval: Sharma Electricals, ₹12,500.00, Repairs and maintenance". A change by the Sender that leaves the status at Waiting sends no second one.
- **AC-8.2** Given an expense is approved or rejected, Then its Sender gets one `EXPENSE_DECIDED` ("Expense approved: …" / "Expense rejected: …"), if he is still Active and still Admin or Treasurer. The message does not carry the rejection reason; he reads it on the expense.
- **AC-8.3** Given such an Inbox item, When the person presses "Open", Then the expense opens; when he no longer may see expenses, "Open" is not offered.
- **AC-8.4** Given the same save arrives twice (AC-1.7), Then there is one notification per Recipient.
- **AC-8.5** Given an expense is saved as Recorded, changed while Recorded with the setting Off, or cancelled, Then no notification is sent. No resident and no Committee member ever gets an expense notification.
- **AC-8.6** Given the two Templates, Then they exist in English, Hindi and Marathi; the vendor name goes through the safe message text rule of F-010; no message carries a file or a link to a file.
- **AC-8.7** Given the notification settings and the notification log of F-010, Then both types appear under "Committee alerts" without a change of the F-010 screens.

### US-9 Protection, audit and isolation
As the product owner I want expenses and their files protected like all money data.
- **AC-9.1** Given every new table of F-007, Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-9.2** Given a user of society A, When he asks for an expense, a file, the list, the summary or the setting of society B, Then he gets "not found" or only society A's data; the same as `hsp_app` bound to A (no rows).
- **AC-9.3** Given a file that was uploaded in society A, When its id is sent in a save of society B, or by another person than the one who uploaded it, or for a second expense, Then it is refused as "not found" and nothing is saved.
- **AC-9.4** Given the actions of section 4a, Then they are in the permission matrix test for all six roles; a refused role gets "You do not have access" (403) and no menu item.
- **AC-9.5** Given every action of BR-13, Then an audit row exists. It holds no vendor name, no description, no bill number, no payment reference and no file name.
- **AC-9.6** Given any amount in the API, Then it is a decimal string (ADR-005). Logs hold no vendor, description, amount, file name, file content or file link.
- **AC-9.7** Given a save that names more than 5 files, or a request larger than the limit, Then it is refused in under 1 second, before any other check (B-051).
- **AC-9.8** Given staging or production with no storage settings, or with the local keys of `.env.example`, Then the server refuses to start and names the setting, never a secret.
- **AC-9.9** Given every new screen text, error text and Template, Then it exists in English, Hindi and Marathi [Q17].
- **AC-9.10** Given the existing automated tests of the other features, Then they pass without change; a test that must change is listed in the dev notes with the reason, and none is removed or weakened.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-12 (new) | On an Android phone and the iPhone 13: the expenses list and details are readable, a bill photo opens and can be enlarged, a PDF can be opened through the share sheet, "Approve" and "Reject" work; in the phone's browser (web app) the file chooser offers the camera and a photo taken there is attached | US-2, US-3, US-6 |
Not passed until run (B-007). The Manager adds DC-12 to B-007. Real push stays with DC-10.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012), files included. An expense is the society's, never a flat's or a resident's. |
| BR-2 | Who may do what: section 4a. Society Admin and Treasurer enter, change, cancel, approve and reject. Committee members and residents have no access. [Q1, Q5] |
| BR-3 | Approval setting: Off by default; only a Society Admin changes it; turning it On needs at least two Active people who are Society Admin or Treasurer. When On, **every** expense needs approval, whatever the amount. [Q2] |
| BR-4 | **Nobody approves or rejects an expense of which he is the Sender**, whatever his roles. The rule is checked by the server. While an expense is Waiting for approval or Rejected, only its Sender may change it; others approve, reject or cancel. [Q3] |
| BR-5 | The status after a save follows the setting at that moment: Off gives Recorded, On gives Waiting for approval. An **Approved** expense is never changed, only cancelled; the correction is a new expense, which needs its own approval. A **Cancelled** expense is final. Any Admin or Treasurer may cancel, with a reason, without a second person. [Q4] |
| BR-6 | Category is one of a fixed list: **Electricity**, **Water**, **Security**, **Housekeeping and cleaning**, **Repairs and maintenance**, **Lift**, **Staff salaries**, **Garden and pest control**, **Insurance**, **Taxes and statutory fees**, **Audit, legal and professional fees**, **Events and festivals**, **Office and bank charges**, **Other**. It is a label, a filter and the grouping of the summary. [Q6] |
| BR-7 | Vendor ("Paid to") is a typed name on each expense; there is no vendor list in F-007 (F-021). The form says: "Do not type phone numbers, PAN or bank details here." [Q7] |
| BR-8 | Amount: ₹0.01 to ₹9,99,99,999.99, at most 2 decimals, INR. It is the **full amount paid, taxes included**; no GST or TDS is split, shown or worked out. Stored and summed exactly. [Q8] |
| BR-9 | Payment mode (Cash, Cheque, UPI, Bank transfer) and payment reference are optional notes; they change nothing. F-007 does not track unpaid vendor bills, part payments or advances to vendors. [Q9] |
| BR-10 | Expense date: not after today and not more than 365 days before today (Asia/Kolkata), on every save. It decides the expense month and the financial year. There is no closing of a month or a year in F-007: a correction changes the summary of its month, and the audit log keeps what was changed, by whom and when. [Q10] |
| BR-11 | Only counted expenses (Recorded, Approved) are in totals. Waiting for approval is shown apart. Rejected and Cancelled are in no figure. |
| BR-12 | Files: 0 to 5 per expense; JPEG, PNG or PDF by content; at most 5 MB each; a picture at most 50 million pixels. Photos are stored without location and camera data (AC-2.4); the name given by the user is not kept. A PDF is stored as it came. [Q11, Q12] |
| BR-13 | Audit rows: expense entered (category, amount, expense date, status, number of files), changed (names of the changed fields; old and new value for amount, date, category and status; files added or removed as a count), approved, rejected (reason), cancelled (reason), approval setting changed (old and new value). The actor is recorded as for every audit row. Opening or downloading a file writes no audit row. |
| BR-14 | A file can be opened only by a person who may see its expense, checked at every opening; there is no public or lasting link (AC-2.7 to AC-2.9). [Q13] |
| BR-15 | Files stay as long as their expense exists, also when it is cancelled; F-007 deletes no expense and no attached file by itself. A file taken away from an expense, or never attached to one, is really deleted within 24 hours. [Q14] |
| BR-16 | Free text (vendor, description, bill number, payment reference, reasons) follows F-003 BR-15: no control or format characters; the vendor starts with a letter or a digit. It is always shown as text. |
| BR-17 | Saving is all or nothing and safe against a repeated request (AC-1.7, AC-1.8). Two actions on the same expense never both win (AC-4.7, AC-6.5). |
| BR-18 | Expenses do not touch bills, dues, payments or the billing lock. Nothing of F-004 to F-006 changes. |

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Expenses list, details, summary; open and download bill files | Yes | Yes | No | No | No | No |
| Enter, change (by the status rules of US-4), cancel an expense; upload files | Yes | Yes | No | No | No | No |
| Approve or reject an expense | Yes, never as its Sender | Yes, never as its Sender | No | No | No | No |
| See the approval setting | Yes | Yes | No | No | No | No |
| Change the approval setting | Yes | No | No | No | No | No |

A person with several roles has the union, as everywhere; BR-4 still holds for him.

## 5. Data (business view)
### 5.1 Expense
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Expense date | Yes | Today − 365 days to today (BR-10) | The date on the vendor's bill, or the day the money was paid when there is no bill. Decides the month |
| Category | Yes | BR-6 | |
| Paid to (vendor) | Yes | 2 to 100 characters, BR-16 | "MSEDCL", "Sharma Electricals", "Watchman salary: R. Pawar" |
| Amount | Yes | BR-8 | |
| Description | No | Up to 200 characters, BR-16 | "Common area electricity, Nov 2026" |
| Bill / invoice number | No | Up to 30 characters, BR-16 | As printed on the vendor's bill |
| Payment mode | No | Cash, Cheque, UPI, Bank transfer | BR-9 |
| Payment reference | No | Up to 35 characters, BR-16 | Cheque number or UPI / bank reference, as typed; not checked |
| Bill files | No | 0 to 5, BR-12 | |
| Status | System | Recorded, Waiting for approval, Approved, Rejected, Cancelled | |
| Entered by / at; last changed by / at | System | | |
| Sent for approval by / at (Sender) | System | | BR-4 |
| Approved or rejected by / at; rejection reason | On decision | Reason 5 to 200 characters | |
| Cancelled by / at; reason | On cancel | Reason 5 to 200 characters | |

### 5.2 Bill file
Kind (JPEG, PNG, PDF), size, its position on the expense (1 to 5), who uploaded it and when. No name from the user, no location, no camera data.

### 5.3 Expense settings (one per society)
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Expenses need approval by a second person | Yes | On / Off, default Off | BR-3 |

## 6. Screens & flows
New screens continue after F-006 (S-42 to S-44). [Q15]: entering, changing, cancelling, the summary and the setting on **web only**; list, details, files and approve / reject on **web and mobile**.

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-45 | Expenses | Admin, Treasurer | Web, mobile | AC-3.1 to AC-3.3, AC-6.8; "New expense" (web); tabs or links to Summary and Settings (web) |
| S-46 | New expense / Change expense | Admin, Treasurer | Web | Section 5.1, files (US-2) |
| S-47 | Expense details | Admin, Treasurer | Web, mobile | AC-3.4; files; "Approve", "Reject" (web, mobile); "Change", "Cancel expense" (web) |
| S-48 | Expense summary | Admin, Treasurer | Web | US-7 |
| S-49 | Expense settings | Society Admin (change), Treasurer (read) | Web | US-5 |
- Web (admin): S-45 to S-49. Menu item "Expenses" for Society Admin and Treasurer.
- Web (resident): nothing.
- Mobile: S-45 and S-47 for Society Admin and Treasurer; no screen for residents.

```
S-45 Expenses (web)                                        [Summary] [Settings] [New expense]
2 expenses wait for your approval  >
Month [December 2026 v]  Category [All v]  Status [All v]  Search [            ]
14 expenses · counted total ₹1,84,300.75
Date         Category                  Paid to              Amount        Status                 Files
22-Dec-2026  Repairs and maintenance   Sharma Electricals   ₹12,500.00    Waiting for approval   2
20-Dec-2026  Electricity               MSEDCL               ₹18,200.75    Approved               1
18-Dec-2026  Staff salaries            Watchman salary      ₹15,000.00    Recorded               0

S-46 New expense (web)
Expense date [23-Dec-2026]      Category [Repairs and maintenance v]
Paid to      [Sharma Electricals                ]   Do not type phone numbers, PAN or bank details here.
Amount       [ 12,500.00 ]      Bill number [SE/2026/118]
Description  [Pump motor rewinding, B wing     ]
Payment mode [Cheque v]         Reference   [004512]
Bill files   [Choose files]  JPEG, PNG or PDF · up to 5 files · 5 MB each
             [photo 1 x] [photo 2 x]
This expense will wait for approval by another Admin or Treasurer.
[Save]  [Back]

S-47 Expense details
Repairs and maintenance · ₹12,500.00                Status: Waiting for approval
Expense date 22-Dec-2026 · Paid to Sharma Electricals · Bill number SE/2026/118
Pump motor rewinding, B wing · Cheque 004512
[picture 1]  [picture 2]                            [Download] [Download]
Entered by Asha Patil, 22-Dec-2026 6:40 PM · Sent for approval by Asha Patil
[Approve] [Reject]                                  [Change] [Cancel expense]   (by the rules of US-4, US-6)

S-48 Expense summary (web)          Month [December 2026 v]
Category                    Expenses   Amount
Electricity                 2          ₹18,450.75
Security                    1          ₹45,000.00
Total                       3          ₹63,450.75
Waiting for approval        1          ₹12,500.00   (not in the total)
Financial year 2026-27:  Apr ₹1,52,000.00 · May ₹1,48,300.00 · … · Dec ₹63,450.75 · Year so far ₹13,90,210.25
```

**Flows:** Enter: Expenses → New expense → fill → choose files → Save → details. With approval: the second person gets the notification → Open → looks at the files → Approve, or Reject with a reason → the Sender corrects and saves → it waits again. Wrong approved expense: details → Cancel expense with a reason → New expense. Month report: Expenses → Summary → month → click a category → list.

## 7. Notifications
Sent through F-010 (ADR-016). The two types were planned in F-010 `01-requirements.md` section 1a; the expense feature adds them with the recipe of F-010 design 2.3.
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Expense waits for approval (`EXPENSE_APPROVAL_NEEDED`) | In-app inbox, push, e-mail | Active Society Admins and Treasurers except the Sender | "Expense waiting for approval: Sharma Electricals, ₹12,500.00, Repairs and maintenance" |
| Expense approved or rejected (`EXPENSE_DECIDED`) | In-app inbox, push, e-mail | The Sender | "Expense approved: Sharma Electricals, ₹12,500.00" / "Expense rejected: Sharma Electricals, ₹12,500.00. Open it to see the reason." |
| Expense recorded without approval, changed, cancelled | — | — | None (AC-8.5) |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | The society has one Admin and no Treasurer | The setting cannot be turned On (AC-5.3) |
| E-2 | Approval is On and the second person is deactivated later | Waiting expenses wait. The Society Admin turns the setting Off and the Sender saves again (AC-5.5), or a new second person is given the role |
| E-3 | The Sender of a waiting expense is deactivated | Another Admin or Treasurer approves it, rejects it or cancels it. Nobody else can change it (AC-4.3): cancel and enter again |
| E-4 | A enters, B rejects, A corrects | Waiting again; B (or any other, not A) decides (AC-4.3) |
| E-5 | Wrong amount on an Approved expense | Cancel with a reason, enter again; the new one needs approval (AC-4.4) |
| E-6 | The same bill entered twice by mistake (two separate saves) | Allowed: HSP does not know it is a mistake. Cancel one. The same request sent twice gives one expense (AC-1.7) |
| E-7 | Expense of last March entered in April | Allowed within 365 days; it counts in March and in the old financial year (AC-7.6) |
| E-8 | Bill older than 365 days | Refused (AC-1.6); out of scope until F-022 |
| E-9 | Phone photo of 8 MB | Made smaller in the browser, then accepted (AC-2.3) |
| E-10 | A file named `.jpg` that is something else | Refused by its content (AC-2.2) |
| E-11 | Photo with location data | Stored without it (AC-2.4) |
| E-12 | A wrong or private photo was attached and the expense is already Approved or Cancelled | It cannot be taken away in F-007 (AC-2.11); only Admin and Treasurer can see it. Real removal is an operator task (section 9, Q14) |
| E-13 | Form closed after choosing files, never saved | The files are deleted within 24 hours (AC-2.10) |
| E-14 | Storage down | Save with files refused; details show the data without the pictures (AC-2.12) |
| E-15 | Two people approve at once; approve while the Sender changes | One wins, the other is told (AC-6.5, AC-6.4) |
| E-16 | A person is Society Admin and Treasurer | Still cannot approve what he sent (AC-6.2) |
| E-17 | Expense, file or summary of another society by id | Not found (AC-9.2) |
| E-18 | A former Admin kept a file address | Does not work (AC-2.8, AC-2.9) |
| E-19 | Setting turned On while Recorded expenses exist | They stay counted; a later change of one needs approval (AC-5.4, AC-4.2) |
| E-20 | Refund from a vendor, or a negative amount | Not possible in F-007 (AC-1.5); cancel the expense, or wait for F-022 |

## 9. Out of scope
- **Anything for residents:** no expense, file or summary on a resident screen. **F-012** (Admin dashboard & reports) brings "expense vs income" and the export to Excel / PDF for the committee; a statement that residents can read is a decision for F-012 or F-022, not built here.
- Export, print and PDF of expenses or of the summary (F-012); income, "expense vs income", budgets, comparisons between years (F-012).
- Accounts: ledger, payment vouchers with numbers, bank reconciliation, yearly closing, closing of a month, unpaid vendor bills, part payments, advances, refunds, GST and TDS (F-022, B-037).
- A vendor list with contact, PAN, bank details or contracts (F-021); suggestions of vendor names.
- Categories defined by the society; sub-categories; cost per wing or flat.
- Recurring expenses, copying an expense, bulk entry, import from Excel.
- Approval by amount limit, by category, by more than one person, by a Committee member; approving several expenses at once; a time limit or reminder for waiting expenses.
- Entering, changing or cancelling an expense in the phone app, and the camera inside the phone app [Q15]; other file kinds (HEIC, Word, Excel); reading text from the bill (OCR); a virus scan [Q12].
- Removing a file from an Approved or Cancelled expense; deleting an expense; automatic deletion after a number of years [Q14].
- A file store for other features: F-008, F-009, F-011 and F-017 reuse what F-007 builds and add their own rules.
- SMS and WhatsApp (F-025, B-001); configurable permissions (B-006); B-051 itself (phase-end fix round).

## 10. Open questions (for product owner)
All have the default applied. **None is blocking.** Look first at **Q1 and Q5** (who sees the society's spending), **Q3 and Q4** (how strict the second-person rule is) and **Q11 to Q14** (bill files and personal data).

| # | Question | Default applied | Reason | If you choose otherwise | Answer |
|---|---|---|---|---|---|
| Q1 | Who may enter, change, cancel and approve expenses? | Society Admin and Treasurer, all four actions. Committee member: no access | Same as bills, dues and payments; least access first | "Committee members may view" is a small change before development | Default applied (product owner to review) |
| Q2 | How does the optional approval work? | One society switch, Off by default, changed only by a Society Admin; when On, every expense needs a second person; turning On needs two Admins or Treasurers | The plan says "optional"; a Treasurer should not switch off the check on himself; no amount limit keeps one simple rule | Approval only above an amount = new story | Default applied (product owner to review) |
| Q3 | How strict is "second person"? | Nobody approves what he sent, whatever his roles. While it waits or is rejected, only the Sender changes it | The check is worth nothing if one person can do both; one writer keeps "who is responsible" clear | Letting others change a waiting expense needs a rule for who may then approve | Default applied (product owner to review) |
| Q4 | How is an approved expense corrected? | Never changed. Cancel with a reason (any Admin or Treasurer, no second person) and enter again; the new one needs approval | What was approved must stay what counts; a cancel only lowers the spending shown and is in the audit log | "Cancel also needs a second person" = about one more story | Default applied (product owner to review) |
| Q5 | Do residents see expenses, bill photos or the summary? | No. Nothing for residents in F-007 | Bills carry personal data (names, phone numbers, salaries); the plan row names no resident view; least access first. F-012 brings the committee's reports | A resident statement is a decision for F-012 / F-022 | Default applied (product owner to review) |
| Q6 | Which categories? | Fixed list of 14 (BR-6) | The usual heads of a housing society; a fixed list keeps summaries comparable | Own categories per society = new story | Default applied (product owner to review) |
| Q7 | Is the vendor chosen from a list? | No: a typed name, required | The vendor register is F-021 (Phase 3); a name is enough for the plan row | Name suggestions from earlier expenses = small addition | Default applied (product owner to review) |
| Q8 | What is the amount? | The full amount paid, taxes included, up to ₹9,99,99,999.99; no GST or TDS split | As bills (F-004 Q5, B-037); tax handling belongs to F-022 | — | Default applied (product owner to review) |
| Q9 | Is the way of payment recorded? Are unpaid bills tracked? | Payment mode and reference as optional notes; no unpaid bills, no part payments | The plan row does not ask for payables; the note costs little and F-022 can use it later | Leave both fields out = slightly smaller | Default applied (product owner to review) |
| Q10 | Which dates, and is a month ever closed? | Expense date from 365 days back to today; no month or year closing; every change is in the audit log | Same window as payments (F-005); closing is F-022 | A lock after N days = new story | Default applied (product owner to review) |
| Q11 | Which files, how many, how large, required or not? | JPEG, PNG and PDF; up to 5 per expense; 5 MB each; optional | Many bills (electricity, AMC) arrive as PDF; 5 MB is the server's limit today; a salary paid in cash has no bill | Photos only (no PDF) = slightly smaller; "file required" = one rule | Default applied (product owner to review) |
| Q12 | What happens to personal data inside a file? | Photos are stored without location, camera data and the user's file name. A PDF is stored as it came. No virus scan | Location of a committee member's home or shop must not be kept; PDFs are only downloaded by Admin and Treasurer, never shown in a page | Virus scan = new story with a service to run | Default applied (product owner to review) |
| Q13 | Who may open a bill file? | Only Society Admin and Treasurer of the society, checked at every opening; no public or lasting link | Same people as for the expense; a link that works without login would leak bills | — | Default applied (product owner to review) |
| Q14 | How long are files kept? | As long as the expense exists, also when cancelled; nothing is deleted automatically. A file taken away or never attached is really deleted within 24 hours. A file on an Approved or Cancelled expense cannot be taken away | Society records are kept for years for audit; a wrong upload must not stay | A retention period, or removal after approval, = new story. **Until then a wrongly attached private file on an approved expense needs the operator** | Default applied (product owner to review) |
| Q15 | Which screens on the phone? | Phone app: list, details, files, approve / reject. Entering, changing, cancelling, summary and setting on web only. The web app in a phone's browser can take the photo with the camera | As F-006 Q9; the camera inside the app needs new phone permissions that cannot be checked before the device checks (DC-12) | Entering with the camera in the app = about one more story, after the device checks start | Default applied (product owner to review) |
| Q16 | Which notifications? | "Waits for approval" to the other Admins and Treasurers, "approved / rejected" to the Sender; inbox, push, e-mail; none to residents | Planned in F-010 section 1a; approval without a message would wait unseen | Inbox only = slightly smaller | Default applied (product owner to review) |
| Q17 | Hindi and Marathi texts and Templates? | The developer drafts them; used as written; native wording review with B-024 | Same as every feature so far (F-006 Q12) | — | Default applied (product owner to review) |
| Q18 | What is the "monthly summary"? | Per month: counted expenses per category with a total, waiting ones apart; plus the month totals of the financial year. On screen only | Both readings of "monthly summary" are covered; export is F-012 | — | Default applied (product owner to review) |
| Q19 | Are there expenses that repeat every month by themselves? | No. Each expense is entered once | "Monthly expenses" is read as "expenses per month"; automatic entries without a bill would be wrong figures | Recurring expenses = new story | Default applied (product owner to review) |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and the code. **No expense code exists** (no class, table, permission or audit action). **No file storage code exists:** the registry row `FileStorageService` is marked "planned, F-007", the package `com.hsp.common.storage` is not there, and `backend/pom.xml` has no S3 library.

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Store and read files | none (`FileStorageService` planned in the registry; S3 server in `compose.yaml`; ARCHITECTURE.md row "Files") | **Create new (generic)** in `com.hsp.common.storage` | F-008, F-009, F-011 and F-017 need the same: one component for storing, type and size check, photo cleaning, delete; the owning feature decides who may open |
| Send a file as a download | `FileResponses.attachment` | Reuse as-is | AC-2.6: attachment, no-store, nosniff, safe name |
| Choose files on the web | `FileUpload` (one file, no checks) | Extend (several files, preview, remove) | One file chooser for the app |
| Upload and download calls | `packages/shared/api/files.ts` (`multipart`, `download`, `DownloadedFile`), `saveDownload`, mobile `saveOrShareFile` | Reuse / extend | Registry: "Reuse for every later download or upload" |
| Lists | `ListPage`, `DataTable`, `FilterBar`, `DateFilter`, `useListState`; mobile `ListScreen` | Reuse as-is | S-45 |
| Search | `SearchText.contains` | Reuse as-is | AC-3.3 |
| Same form saved once | `RequestKeys`, `newRequestKey()` | Reuse (see section 13, trap 9) | AC-1.7 |
| Audit | `AuditLog`, `AuditAction` | Extend (new actions) | BR-13 |
| Permissions and matrix test | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT`, `RequirePermission`, `MENU` | Extend | Section 4a |
| Caller still allowed | `CallerCheck.requireStillAllowed` | Reuse as-is | AC-6.6 |
| Texts, money, dates, months | `@SafeText`, `TextRules`, `isSafeText`, `formatInr`, `InrFormat`, `BusinessTime.today`, `formatMonth`, `addMonths`, `currentMonthIst`, `monthRange` | Reuse as-is | BR-8, BR-10, BR-16 |
| Amount in a request | `MoneyJacksonConfig.PlainBigDecimalDeserializer` | Reuse as-is | AC-1.5 (exponent refused) |
| Cancel with a reason | `CancelBillsDialog`, `cancelReasonSchema`, `ConfirmDialog` | Reuse / extend | AC-4.5, AC-6.3; count after trimming (B-055) |
| Details, forms | `DetailsList`, `FormField`, `TextField`, `TextAreaField`, `NativeSelect`, `DateField`, `FormAlert` | Reuse as-is | S-46, S-47 |
| Notifications | `NotificationService.request`, `NotificationTypeDefinition`, `RecipientRule.societyRoles`, `NotificationAudience`, `NotificationSourceAccess`, `Categories.COMMITTEE_ALERTS`, `notificationTarget` | Extend (two types, one Source kind) | US-8; recipe F-010 design 2.3 |
| Isolation | `RlsInventoryIT`, `RlsFixture`, ADR-012 recipe | Extend | AC-9.1, AC-9.2 |
| Settings checked at start | `StartupSettingsGuard` | Extend | AC-9.8 |
| Version on change | `BaseEntity.requireVersion` | Reuse as-is | AC-4.7 |
| Figures for F-012 and F-022 | none | Create the read of "counted expenses per month and category" as one service operation | Section 13, C-2 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| **Monthly expenses** (record what is spent, per month) | US-1, US-3, BR-10, AC-7.6; "repeating expenses" Q19 |
| **Category** | BR-6, AC-1.4, AC-3.2, US-7, Q6 |
| **Vendor** | BR-7, AC-1.4, AC-3.3, Q7 |
| **Bill photo upload** | US-2 (AC-2.1 to AC-2.13), BR-12, BR-14, BR-15, Q11 to Q14 |
| **Approval by second admin** | US-6, BR-4, US-8 |
| **(optional)** | US-5, BR-3, Q2 |
| **Monthly summary** | US-7, BR-11, Q18 |
| Who may enter, approve, change, cancel (task focus) | Section 4a, BR-2 to BR-5, US-4, US-6 |
| Nobody approves his own (task focus) | BR-4, AC-6.2 |
| What residents see; what F-012 covers (task focus) | Section 2, section 9, Q5 |
| Money rules (task focus) | BR-8, BR-11, AC-1.5, AC-7.5 |
| Months and corrections after approval (task focus) | BR-5, BR-10, AC-4.4, AC-4.8, AC-4.9, AC-6.9, AC-7.6 |
| Audit (task focus) | BR-13, AC-9.5 |
| File types, size, count (task focus) | AC-2.1 to AC-2.3, AC-2.13, BR-12 |
| Personal data in photos, location data (task focus) | AC-2.4, AC-2.5, BR-12, Q12 |
| Who may open a file (task focus) | AC-2.6 to AC-2.9, BR-14, AC-9.3 |
| Notifications planned in F-010 section 1a | US-8, section 7 |
| No `@NotNull` on list elements (B-051) | AC-9.7, section 13 C-5 |
| Security, isolation (CLAUDE.md rules 2, 8) | US-9 |

## 13. Notes for the architect
**Size:** 9 stories, 77 ACs. Suggested slices: **A** file storage (US-2, the generic component with its own tests), **B** expenses (US-1, US-3, US-4, US-7), **C** approval (US-5, US-6, US-8); US-9 runs through all. Please estimate per slice. Slice A is the new ground; B and C are ordinary.

**Constraints**
| ID | Constraint |
|---|---|
| C-1 | The file component is generic (`com.hsp.common.storage`, registry row): store, check kind and size by content, clean photos, delete, hand out for reading. **It never decides who may read**: the owning feature does (as `NotificationSourceAccess`). F-008, F-009, F-011 and F-017 must be able to use it with other limits and kinds without a copy |
| C-2 | "Counted expenses of a month, per category" is one service operation that F-012 and F-022 can call; the rule of BR-11 lives in one place |
| C-3 | The "not the Sender" rule (BR-4) is decided in one place on the server, under the same protection against two actions at once as every other change of the expense |
| C-4 | No change inside `com.hsp.notification` if the contract allows it (F-010 recipe 2.3; section 1a promised the rule "society role except the requester") |
| C-5 | **B-051:** no `@NotNull` on list elements in any new request; a list (file ids) is checked for its size first, then its elements (AC-9.7) |
| C-6 | Check every refinement against the security section before handing off (plan section 6, 2026-12-21) |

**Design questions**
| ID | Question |
|---|---|
| D-1 | How a file reaches the storage (through HSP, or straight to the storage with a signed address) and how it is read. **BA recommendation: both through HSP**, with the login and permission check on every read. Files are at most 5 MB; it meets AC-2.7 to AC-2.9 without any link that works without a login, and needs no storage host in the content security policy. ARCHITECTURE.md says "signed URLs": if you keep them, AC-2.8 gives the limits (one file, 5 minutes, never logged) |
| D-2 | Upload first and attach on save, or everything in one request; either way AC-1.8 (all or nothing), AC-2.10 (clean-up of unattached files within 24 hours) and AC-9.3 (a file id belongs to its uploader, its society and one expense) |
| D-3 | How photos lose their metadata and get upright (AC-2.4): re-encoding on the server is the sure way; protect it against huge pictures (AC-2.2, 50 million pixels) |
| D-4 | How a PDF is recognised (AC-2.2) without breaking the build rule that only `com.hsp.common.pdf` uses PDFBox |
| D-5 | "Really deleted within 24 hours" (AC-2.10) against the soft-delete rule of `BaseEntity` / `HspRepository`: the row may stay, the stored bytes must go |
| D-6 | Where the approval setting lives (billing settings belong to billing) and the permissions (section 4a needs at least: view, manage, approve, change setting) |
| D-7 | The module: `com.hsp.expense` is new. `RequestKeys` lives in `com.hsp.billing.service` today |
| D-8 | Storage in tests and CI (trap 2) |

**Traps found in the code and settings**
1. `backend/pom.xml` has no S3 library and no image library; ADR-004 names "AWS SDK v2 from F-007". A new dependency needs the usual advisory check.
2. `compose.yaml` has an S3 server (SeaweedFS, `127.0.0.1:9000`, keys in `.env.example`), but ADR-004 records that the image was chosen without Docker and **not verified**, and `.github/workflows/ci.yml` starts only `postgres` and `mailpit`. Nothing has ever talked to this server.
3. `application.yml`: `multipart.max-file-size: 5MB`, `max-request-size: 6MB`, shared with the flat import. Five files of 5 MB do not fit into one request of 6 MB.
4. `web/src/lib/csp.ts`: `img-src 'self' data:`. A picture loaded with the login token and shown from a `blob:` address, or from a storage host, is blocked today. Any widening must stay as narrow as possible.
5. `FileUpload` (web) takes one file and checks nothing; `multipart` in `packages/shared/api/files.ts` is a private helper of the import calls.
6. The phone app has `expo-file-system` and `expo-sharing` only: no image picker, no camera (so Q15). Files opened on the phone must not repeat B-041 (shared PDFs stay in the phone cache).
7. `StartupSettingsGuard` knows no storage settings (AC-9.8).
8. `RecipientRule` has `Persons`, `FlatResidents` and `SocietyRoles`; "every Admin and Treasurer except the Sender" (AC-8.1) is not there as a rule. `NotificationAudience.refine` may be the way without touching the module (C-4).
9. `RequestKeys` and `CallerCheck` sit in `com.hsp.billing.service` and `com.hsp.people.service`; check the module rules (ArchUnit) before a new module calls them.
10. Amounts are `numeric(12,2)` (up to ₹999 crore). A sum over a year can be larger than one amount: do not sum into the same width without thinking (AC-7.3).
11. The audit detail must not hold the vendor (it can be a person's name), and `AuditLog` forbids full numbers in `detail`: the payment reference stays out (AC-9.5).
12. The orphan clean-up (AC-2.10) is a job over all societies: it needs the cross-society pattern of ADR-012 (a narrow function), not a wider policy.

**Riskiest parts:** the first file storage (AC-2.2, AC-2.4, AC-2.7 to AC-2.10: content check, metadata, access, real deletion, nothing running against S3 yet); self-approval and races (AC-6.2, AC-6.4, AC-6.5, AC-4.3); status after a change when the setting is On (AC-4.2), because a mistake there lets a change skip the approval.

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-007 Expense management, folder `docs/features/F-007-expense-management/` |
| **Branch** | `feature/F-007-expense-management` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (9 stories, 77 ACs), status Requirements done, no blocking question |
| **Command** | `/next-step F-007` |
| **Waiting on you** | Nothing blocks. Q1 to Q19 have their defaults applied for your review (section 10); look first at Q1 and Q5 (who sees the spending), Q3 and Q4 (second-person rule), Q11 to Q14 (bill files and personal data) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-007 Expense management** (`docs/features/F-007-expense-management/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-007-expense-management/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (F-007, F-012, F-022 rows, B-041, B-051, Phase 1 phase-end checks) → `docs/architecture/ARCHITECTURE.md` (row "Files") → `docs/decisions/ADR-004-monorepo-and-frontend-tooling.md` (local S3), `ADR-007`, `ADR-012`, `ADR-016` → F-010 `02-design.md` (section 2.3) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-23).
> 2. Work on branch `feature/F-007-expense-management` (`git switch feature/F-007-expense-management`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and the plan status of F-007 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-007 on the applied defaults Q1 to Q19 → deliver `02-design.md` (and an ADR for file storage), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-9 (77 ACs) with an AC → task → test table; design questions D-1 to D-8, constraints C-1 to C-6 and the twelve traps of section 13. Reuse: `ListPage`, `AuditLog`, `RequestKeys`, `SearchText`, `FileResponses`, `FileUpload`, `CallerCheck`, `NotificationService`, `RlsInventoryIT`, `AbstractPermissionMatrixIT`. Watch out: no file storage code and no S3 library exist, and CI starts no S3 server; the content security policy blocks pictures from `blob:` and other hosts; nobody approves what he sent (BR-4); a change while approval is On must wait for approval again (AC-4.2); no `@NotNull` on list elements (B-051).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
