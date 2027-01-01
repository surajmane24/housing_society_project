# F-005 Payments & dues: Requirements
**Author:** business-analyst · **Date:** 2026-12-20 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (F-005 row with the 2026-12-19 additions, backlog B-038, B-039, B-040), F-004 `01-requirements.md` (Q4, Q13, Q14, BR-16, BR-20, AC-11.5), F-004 `02-design.md`, `04-test-report.md`, `05-security-report.md` (SEC-1, OBS-1), `06-manager-review.md` section 4, ADR-005, ADR-008, ADR-011, ADR-012, ADR-013, `docs/FEATURE_REGISTRY.md`, and the F-004 code in `com.hsp.billing`.

**Standing decisions of the product owner that apply here:**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Full-scale demo for now, no real SMS before F-025 (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- F-005 wish (2026-12-20): make everything clear enough to design, build and sign off in one go.

**How to read this file:** rules marked **[Qn]** rest on the recommended default of question Qn (section 10). They are proposals until the product owner answers. Everything else is a fixed requirement.

## 0. Carry-over (first developer task) and dependency on F-010
| Item | Source | What | Story |
|---|---|---|---|
| B-039 | F-004 BUG-1, BUG-3, deviation B5, OBS-2 | Test hygiene, test code only | US-1 |
| B-040 | F-004 BUG-2, M-1, tester note | Documentation only | US-2 |
| B-038 | F-004 SEC-1 | From when does an owner see bills? Product-owner question **Q12** | US-16 |

**Reminders depend on F-010, which is not built.** The plan lists only F-004 as a dependency of F-005. HSP cannot send push, e-mail or in-app messages today, so automatic reminders **cannot** be delivered in F-005. Section 10 **Q14** asks the product owner what to do. The default: F-005 gives the Treasurer a ready reminder text to copy or share (US-17), and sending moves to F-010.

## 1. Goal & business value
The Treasurer records what each flat pays and gives a receipt; HSP keeps each flat's dues right, shows who owes what, and adds the late fee by itself. Residents see what they owe and what they paid, on web and phone.
Business value: F-004 makes the bills, but the society still tracks collections by hand. This closes the loop bill → payment → receipt → dues, and is the base for online payment (F-013), reports (F-012) and the ledger (F-022).

## 2. Roles affected
| Role | In F-005 |
|---|---|
| Society Admin, Treasurer | Everything: record and reverse payments, opening balances, late-fee settings and waivers, dues list, receipts |
| Committee member | No access to payments or dues (as F-004 Q4; reports come with F-012) [Q13] |
| Resident – Owner | Sees dues, bills, payments and receipts of the flats he currently owns [Q12] |
| Resident – Tenant | Sees bills and payments of the flat he rents, from his move-in date [Q13] |
| Family member | No access [Q13] |
| System (job) | The F-004 automatic bill run also adds late fees and uses advances |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Payment:** money received for **one flat**: amount, mode, date received, reference. Status **Recorded** or **Reversed**. A **live** payment is a Recorded one.
- **Due:** something a flat owes: its opening dues or a live bill.
- **Allocation:** the part of a payment that settles one due.
- **Advance:** money of a flat not allocated to any due.
- **Outstanding** of a bill = total − late fee waived − money allocated. Outstanding of opening dues = opening amount − money allocated.
- **Flat dues** = outstanding opening dues + outstanding of all live bills.
- **Charges** of a bill = its total without the late-fee line.
- **Overdue:** outstanding is above ₹0.00 and today (Asia/Kolkata) is after the due date.
- **Date received:** the day the society got the money. **Receipt date:** the day the payment was recorded in HSP.
- **Opening balance:** what a flat owed (opening dues) or had paid ahead (opening advance) before HSP.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)", or section 6 puts the screen on one platform [Q15]. On mobile, "Then" is proven by automated tests. "Not found" means the same answer as for an id that does not exist. Amounts are INR with 2 decimals, shown with `formatInr`; dates dd-MMM-yyyy in Asia/Kolkata.

### Slice 0: carry-over

### US-1 Test hygiene (B-039)
As the product owner I want the tests of F-004 to be complete and never fail by chance so that a red run always means a real problem.
- **AC-1.1** Given `TestLogin.randomMobile()` and the same pattern in `MemberPersistenceIT`, When any number of numbers is drawn in one test run, Then no number repeats inside that run (for example a counter with a random start). A test draws at least 100,000 numbers and finds no repeat.
- **AC-1.2** Given a bill run, When the repository throws while bills are saved, or the number limit is reached, Then automated tests prove that no bill is saved, no number is used, and the run is listed as Failed with `CONCURRENT_CHANGE`, `BILL_NUMBER_LIMIT` or `INTERNAL_ERROR` respectively.
- **AC-1.3** Given the rules of `BillingPlanner`, When the unit tests run without a database, Then a `BillingPlannerTest` covers: line order, rented-only, selected flats with units, empty rate for a use, flat skipped, ₹0.00 line left out, total over the cap, inactive head, scheduled rate.
- **AC-1.4** Given a full backend `verify`, When it ends, Then its log has no `CannotCreateTransactionException` from `BillingAutoRunJob`.
- **AC-1.5** Given US-1, Then only test code and test settings change.

### US-2 Documentation (B-040)
As the next team member I want the F-004 documents to be right so that I do not build on wrong information.
- **AC-2.1** Given F-004 `03-dev-notes.md`, When it is read, Then the summary says 78 ✅ and 4 ⚠️ (82 in total), row 1.3 says the registry rows exist, and sections 7 and 9 say the ten-round concurrency test exists (`BillingTesterIT`).
- **AC-2.2** Given `FEATURE_REGISTRY.md`, Then the row "_(planned)_ ChargeService (billing engine)" is gone and the `ChargeService.issue` row stays.
- **AC-2.3** Given `web/README.md` step 2, Then it says that the backend must have started once on a new database (Flyway) and that `SPRING_PROFILES_ACTIVE=local` is needed for `pnpm setup:first-society`.

### Slice A: payments

### US-3 Record a payment
As a Treasurer I want to record money a flat paid so that its dues go down and the payer gets a receipt.
- **AC-3.1** Given a flat, When I open "Record payment", Then I see its dues (opening dues, open bills with due dates, total, advance), and the form with date received = today and "Received from" = the primary owner's name, or empty when the flat has no owner.
- **AC-3.2** Given valid data (section 5.1), When I type the amount, Then before saving I see how it will be used: which dues it settles, in full or in part, and what becomes advance (BR-3, BR-4).
- **AC-3.3** Given that, When I save, Then the payment is Recorded with a receipt number (BR-11), the dues change at once, I see the result with "Download receipt", and an audit row is written.
- **AC-3.4** Given an amount below ₹0.01, above ₹99,99,999.99 or with more than 2 decimals, a date received in the future or more than 365 days ago, or a field that breaks section 5.1, When I save, Then I see an error on that field and nothing is saved.
- **AC-3.5** Given mode Cash and an amount of ₹2,00,000.00 or more, When I save, Then it is refused with the message that cash of ₹2 lakh or more cannot be accepted [Q18]. ₹1,99,999.99 is accepted.
- **AC-3.6** Given a cheque, UPI or bank transfer whose reference is already on a live payment of the society with the same mode (for cheques: same number and same bank, ignoring case), When I save, Then I see "This reference is already on receipt <number>, flat <label>" and it is saved only after I confirm. (One transfer may cover two flats, so it is not refused outright.) *(Changed by F-012.1, C-14, 2027-01-01: UPI and bank transfer count as one mode here, still with "save anyway". Default of Q20 of F-012.1, not approved one by one.)*
- **AC-3.7** Given I press Save twice, or the app sends the same form again after a lost connection, When both requests arrive, Then exactly one payment and one receipt number exist, and both answers show it.
- **AC-3.8** Given a bill run or another billing change is in progress, When I save, Then the payment is either saved correctly after it or refused with the existing "Billing is busy" message; my typed values stay in the form, and nothing is half saved.
- **AC-3.9** Given the dues changed between what I saw and my Save, Then the payment is allocated to the dues as they are at the moment of saving, and the result and receipt show the real allocation.
- **AC-3.10** Given a flat without any dues, When I record a payment, Then the whole amount becomes advance.

### US-4 Partial payments and advances
As a Treasurer I want HSP to spread each payment over the flat's dues by one fixed rule so that nobody has to work it out or argue about it.
- **AC-4.1** (partial) Given opening dues ₹1,500.00 and a December bill of ₹3,837.50, When ₹2,000.00 is recorded, Then ₹1,500.00 settles the opening dues, ₹500.00 goes to the December bill, its outstanding is ₹3,337.50 and its status "Partly paid".
- **AC-4.2** (overpayment) Given an outstanding of ₹3,337.50 and no other dues, When ₹5,000.00 is recorded, Then the bill is "Paid" and the flat has an advance of ₹1,662.50.
- **AC-4.3** (advance used) Given an advance of ₹1,662.50, When a new bill of ₹3,837.50 is generated (by hand or by the system), Then ₹1,662.50 is used at once, the bill is "Partly paid" with ₹2,175.00 outstanding, and the advance is ₹0.00. The bill total stays ₹3,837.50.
- **AC-4.4** Given any sequence of payments, reversals, bill runs, bill cancellations, waivers and opening-balance changes, When it is finished, Then the balance rule BR-5 holds exactly to the paisa for every flat. An automated test runs at least 200 random sequences against BR-5.
- **AC-4.5** Given two people record a payment for the same flat at the same moment, When both are finished, Then no rupee is allocated twice, no due has a negative outstanding, and every saved payment has its own receipt number.

### US-5 Reverse a wrong or bounced payment
As a Treasurer I want to reverse a payment with a reason so that a bounced cheque or a typing mistake is corrected and stays traceable.
- **AC-5.1** Given a Recorded payment, When I reverse it with a kind (**Cheque or payment failed**, **Entered by mistake**) and a reason (5 to 200 characters), Then its status is Reversed, it keeps its receipt number, its details show kind, reason, who and when, and an audit row is written.
- **AC-5.2** Given the example of section 4.1, When the ₹5,000.00 cheque is reversed on 05-Jan-2027, Then the December bill is ₹3,337.50 outstanding again, the January bill ₹3,837.50, the advance ₹0.00 and the flat dues ₹7,175.00.
- **AC-5.3** Given the flat has an advance left from another live payment, When a payment is reversed, Then that advance is used for the reopened dues at once (BR-4). Other existing allocations do not move.
- **AC-5.4** Given a Reversed payment, When anyone tries to reverse it again or to change it, Then it is refused. Two people reversing it at the same moment give one reversal.
- **AC-5.5** Given any payment, Then no screen and no endpoint changes its flat, amount, mode, dates, reference or payer. To correct it, reverse it and record it again [Q4].
- **AC-5.6** Given a payment was reversed, When the next bill run works out late fees, Then the payment counts as never received (BR-14).

### US-6 Payments list for the committee
As a Treasurer I want to find any payment so that I can check a day's collection or answer a resident.
- **AC-6.1** Given the payments list, When I open it, Then I see receipt number, date received, flat label, received from, mode, reference, amount and status, 20 per page, newest receipt first, with filters by date received (from, to), wing, mode and status, and search by flat label, receipt number or reference.
- **AC-6.2** Given filters, Then a summary shows the number and the sum of **live** payments that match; reversed ones are listed but not added.
- **AC-6.3** Given a payment, When I open it, Then I see all its data, the allocation written on the receipt, how the money is used now (dues and advance), who recorded it and when, and for a reversed one the facts of AC-5.1.
- **AC-6.4** Given flat details (F-003 S-13) or a bill, When a Treasurer or Society Admin opens it, Then a link leads to the flat account (S-28).

### US-7 Payment status on bills, and cancelling bills that have money on them
As a Treasurer I want each bill to show what is still unpaid, and bills with a payment to be protected so that money never loses its bill.
- **AC-7.1** Given a live bill, When it is shown in the committee list, bill details or My bills, Then it has one payment status: **Unpaid** (nothing allocated, outstanding above 0), **Partly paid**, or **Paid** (outstanding ₹0.00), plus **Overdue** when BR-6 applies, and its outstanding amount. A cancelled bill shows only "Cancelled".
- **AC-7.2** Given the committee bills list, Then I can filter by Unpaid, Partly paid, Paid and Overdue, and the summary also shows the outstanding sum of the filtered live bills.
- **AC-7.3** Given bill details, Then I see the allocations (receipt number, date received, amount), the late fee waived, and the outstanding amount.
- **AC-7.4** Given a bill to which money was allocated **when a payment was recorded**, and that payment is live, When I cancel the bill, Then it is refused with `BILL_HAS_PAYMENT` and the bill number (F-004 AC-11.5). To correct such a bill: reverse the payment, cancel the bill, generate again, record the payment again.
- **AC-7.5** Given a bill settled only from an **advance** (allocated later, not when the payment was recorded), When I cancel it, Then it is cancelled, the money goes back to the advance and is used again by BR-4 [Q5].
- **AC-7.6** Given "Cancel all bills of <month>" and at least one bill of AC-7.4, When I confirm, Then nothing is cancelled and the message names one such bill (F-004 behaviour).
- **AC-7.7** Given a live bill whose late fee was already charged on a later live bill, When I open "Cancel bill", Then the dialog says which bill holds the late fee and how much, and that it stays until it is waived (US-12).
- **AC-7.8** Given bills made before F-005 was installed, Then they are Unpaid (and Overdue by BR-6) without any manual step.
- **AC-7.9** Given a flat with a bill (live or cancelled), a payment (live or reversed) or an opening balance, When a Society Admin tries to delete the flat, Then it is refused with a message that the flat has billing history (extends F-003 AC-4.6).

### Slice B: opening balances, dues, late fee

### US-8 Opening balances
As a Treasurer I want to enter what each flat owed or had paid ahead before HSP so that the dues are complete from the first day.
- **AC-8.1** (web) Given "Opening balances", When I open it, Then I see one "As on" date for the society and a table of all flats (label, primary owner, Owes, Paid in advance) with a wing filter and search; flats without an entry are empty and count as ₹0.00.
- **AC-8.2** Given amounts typed for several flats, When I save, Then all rows shown as changed are saved together or, if one has an error, none is, with an error at each wrong field; one audit row per changed flat holds the old and the new value.
- **AC-8.3** Given a flat, Then it has either "Owes" or "Paid in advance", not both; each ₹0.01 to ₹99,99,999.99 with at most 2 decimals. Both values in one row are an error.
- **AC-8.4** Given an "As on" date that is empty while an amount is entered, in the future, or on or after the first day of the first billing month (when that is set), When I save, Then I see an error on the date.
- **AC-8.5** Given a saved opening balance, Then it changes the flat's dues or advance at once; an opening advance is used by BR-4 like any other advance. It is not a payment, has no receipt, and is not in the payments list.
- **AC-8.6** Given opening dues to which a live payment was allocated when it was recorded, When I change or clear the amount, Then it is refused with the message to reverse that payment first. In every other case the change is accepted, money allocated from or to the old amount is released, and BR-4 is applied again.
- **AC-8.7** Given opening balances exist and no bill does, Then the first billing month can still be changed and charge rates behave as before (an opening balance is not a bill: F-004 AC-4.4, AC-6.2).
- **AC-8.8** Given someone else changed the same flat's opening balance after I opened the page, When I save, Then it is refused as in F-002 AC-6.7.

### US-9 Pending dues list
As a Treasurer I want to see which flats owe money, how much and for how long so that I can follow up.
- **AC-9.1** Given the dues list, When I open it, Then I see one row for each flat with dues above ₹0.00: flat label, primary owner, opening dues, bills outstanding, total dues, overdue amount, oldest due date and days overdue; highest total first, 20 per page, sortable by flat, total dues, overdue amount and days overdue.
- **AC-9.2** Given filters, Then I can filter by wing, "Overdue only", and days overdue of the oldest due (1–30, 31–60, 61–90, over 90), search by flat label, and show flats with an advance instead.
- **AC-9.3** Given the filtered list, Then a summary shows the number of flats, total dues and total overdue.
- **AC-9.4** Given a row, When I open it, Then I see the flat account: open dues oldest first with outstanding amounts, total dues, advance, the payments of the flat, and the actions "Record payment" and "Reminder text".
- **AC-9.5** Given today is the due date, Then the bill is not overdue; on the next day it is, with 1 day overdue. Opening dues are overdue from the day after the "As on" date.
- **AC-9.6** Given 2,000 flats with 24 bills each, When I open the list with any filter, Then the first page appears within 3 seconds on the CI machine.

### US-10 Late-fee settings
As a Treasurer I want to set the society's late-fee rule so that it matches what the general body decided.
- **AC-10.1** Given billing settings (S-19), When late fee was never set, Then it is **Off**.
- **AC-10.2** Given I choose **Simple interest**, Then I must enter a yearly rate (0.01 % to 21.00 %, 2 decimals) and grace days (0 to 30). The form proposes 12.00 % and shows the hint of Q9.
- **AC-10.3** Given I choose **Fixed amount**, Then I must enter an amount (₹1.00 to ₹5,000.00) and grace days (0 to 30).
- **AC-10.4** Given a value outside these limits, When I save, Then I see an error on that field and nothing is saved. A valid save writes an audit row with old and new values; a stale version is refused (F-004 AC-4.6).
- **AC-10.5** Given the late fee is changed or switched Off, When I save, Then it applies only to bills generated afterwards. Every bill keeps the late-fee rule in force when it was made, and its details and PDF show that rule in words [Q8]. **Clarification (Q8, option A, 2026-12-20):** while the setting is Off, bills already carrying a rule are still charged by that rule in every run; only the bills made while it is Off carry no rule and so are never charged. A waiver forgives only the late fee already charged on a bill (AC-12.1, AC-12.4); interest for later days goes on until the late bill is paid.

### US-11 Automatic late fee on the next monthly bill
As a Treasurer I want the late fee on overdue bills to be added to the flat's next bill by itself so that nobody has to calculate it.
- **AC-11.1** (**corrected 2026-12-28**, Phase 1 fix round, B-052, default D-1 applied, product owner to review; `docs/phases/P1-core/01-requirements.md` section 4) Given a flat with a bill paid late or still unpaid, When its next monthly bill is generated (by hand or by the system), Then the new bill has one extra last line "Late fee" with the amount of BR-14, and its details list **for each late bill the reader may see** (the committee: every bill; an Owner: US-16; a Tenant: bills dated from his move-in): bill number, days counted up to, and amount. **The parts that come from bills he may not see are one row "Earlier dues of the flat" with the amount only. The rows add up to the line. The same holds for a one-time bill.**
  - *Replaced on 2026-12-28, kept for the record:* ~~Given a flat with a bill paid late or still unpaid, When its next monthly bill is generated (by hand or by the system), Then the new bill has one extra last line "Late fee" with the amount of BR-14, and its details list for each late bill: bill number, days counted up to, and amount.~~
- **AC-11.2** (interest, first run) Given a bill with charges ₹3,837.50, due 16-Dec-2026, 12 % a year, 0 grace days, unpaid, When the January run happens on 01-Jan-2027, Then 15 days are counted (17 to 31 Dec) and the late fee is ₹18.92.
- **AC-11.3** (next run) Given the same bill still unpaid on 01-Feb-2027, Then 46 days are worth ₹58.04, ₹18.92 was already charged, and the new bill has ₹39.12.
- **AC-11.4** (part paid during the delay) Given the same bill and ₹2,000.00 received on 24-Dec-2026, Then on 01-Jan-2027 the late fee is ₹13.66 (7 days on ₹3,837.50 and 8 days on ₹1,837.50).
- **AC-11.5** (paid late) Given the same bill paid in full on 28-Dec-2026, Then the next bill has ₹13.88 (11 days, 17 to 27 Dec). A bill paid in full on or before the due date, or within the grace days, gives ₹0.00.
- **AC-11.6** (grace) Given 5 grace days and the bill still unpaid at the end of 21-Dec-2026, Then interest counts from 17-Dec-2026.
- **AC-11.7** (fixed) Given a fixed amount of ₹100.00 and charges still unpaid at the end of the last grace day, Then ₹100.00 is charged once for that bill and never again, however long it stays unpaid.
- **AC-11.8** Given a bill with a "Late fee" line, Then no late fee is ever worked out on that line (no interest on interest), nor on opening dues, nor on bills made before F-005 or while late fee was Off [Q8].
- **AC-11.9** Given a preview (F-004 US-8), Then it shows the late fee per flat and in total, worked out as if the bills were made today, and saves nothing.
- **AC-11.10** Given a flat with no charge-head line but a late fee above ₹0.00, When the run happens, Then it gets a bill with only the "Late fee" line.
- **AC-11.11** Given two months are generated on the same day, Then the late fee is on the first one only; no day is charged twice.
- **AC-11.12** Given a live bill with a late-fee line is cancelled and the month generated again, Then the late fee is worked out again and charged again on the new bill, also when it had been waived on the cancelled bill (the waiver belongs to that bill; waive again if wanted).
- **AC-11.13** Given a run with 2,000 flats, 5 heads, late fees on half the flats and advances on a quarter, Then preview stays within 30 seconds and generate within 60 seconds on the CI machine (F-004 limits), all or nothing as before.

### US-12 Waive a late fee
As a Treasurer I want to waive a late fee with a reason so that a wrong or forgiven late fee does not stay in the dues.
- **AC-12.1** Given a live bill with a late-fee line, When I choose "Waive late fee", give a reason (5 to 200 characters) and confirm, Then the **whole** late fee of that bill is waived, its outstanding goes down, the bill shows "Late fee waived −₹<amount>" with reason, who and when, and an audit row is written. Bill number, lines and total do not change [Q10].
- **AC-12.2** Given part of that late fee was already paid, Then the paid part is released and used by BR-4.
- **AC-12.3** Given a late fee that is already waived, a bill without a late fee, or a cancelled bill, Then waiving is refused.
- **AC-12.4** Given a waived late fee, When the next run happens, Then the days already charged are not charged again.
- **AC-12.5** Given I record a payment whose date received lies before days already charged as late fee, When it is saved, Then the result names the bill holding that late fee and says it can be waived. HSP never lowers a late fee by itself.

### Slice C: documents and residents

### US-13 Receipt as PDF
As a Treasurer or resident I want a receipt as a PDF so that there is proof of payment.
- **AC-13.1** Given a payment, When I choose "Download receipt", Then I get an A4 PDF named `Receipt-<number with "-" instead of "/">.pdf` with the content of section 5.4.
- **AC-13.2** Given society name, address, flat label or other data change later, or the money is re-used later, When the receipt is downloaded again, Then it shows what was true when the payment was recorded.
- **AC-13.3** Given a Reversed payment, Then its PDF is clearly marked "CANCELLED" with the reversal date and kind.
- **AC-13.4** (F-004/OBS-1) Given free text such as `<b>A & B</b>`, `<img src="http://example.com/x">` or `&lt;` in the payer, society, bank or remark field, Then the PDF shows exactly these characters, formats nothing, and the server requests no outside address.
- **AC-13.5** Given names in Devanagari and the sign ₹, Then they are readable in the PDF (no empty boxes).
- **AC-13.6** Given amounts, Then the PDF shows figures with Indian grouping and words, e.g. ₹1,05,000.50 = "Rupees One Lakh Five Thousand and Fifty Paise Only".
- **AC-13.7** Given more allocations than fit on a page, Then the table goes on to the next page and every page has the receipt number.
- **AC-13.8** Given someone who may not see the payment, or who is not logged in, When he opens the PDF address, Then he gets "not found" or 401; there is no public link.

### US-14 Bill as PDF [Q17]
As an Owner or Tenant I want my bill as a PDF so that I can keep or forward it (promised by F-004 Q13).
- **AC-14.1** Given a bill I may see, When I choose "Download PDF", Then I get an A4 PDF with the facts of F-004 AC-12.2, the late-fee breakdown, the late-fee rule of the bill, and the outstanding amount with the date and time it was made. It uses the same PDF component as the receipt, so AC-13.4, 13.5 and 13.8 apply.
- **AC-14.2** Given a cancelled bill, Then its PDF is marked "CANCELLED".

### US-15 My dues and payments for residents
As an Owner or Tenant I want to see what I owe and what I paid so that I can pay on time and have my receipts.
- **AC-15.1** Given I am a current Owner, When I open "My dues & payments", Then for each of my flats I see total dues, overdue amount, advance, opening dues still outstanding (if any), and the open bills with due dates.
- **AC-15.2** Given I am a current Tenant, Then I see the outstanding sum of the bills I may see (dated from my move-in), **not** opening dues or the advance [Q13].
- **AC-15.3** Given payments of my flat, Then I see receipt number, date received, mode, amount and status, newest first, 20 per page, with a flat filter for more than one flat; an Owner by US-16, a Tenant payments received on or after his move-in date.
- **AC-15.4** Given such a payment, When I open it, Then I see amount, mode, reference, the allocation as on the receipt, status (with kind and reason if reversed) and "Download receipt". **Clarification (product owner, 2026-12-21, SEC-1; recorded by the Manager, `06-manager-review.md` round 1 ruling 2):** the allocation shows, as on the receipt, the dues the person may see (AC-15.2, US-16). Everything else the payment settled or kept as advance (opening dues, the advance, bills from before his link) is folded into one row "Other dues of the flat" with its amount and no bill number, month or due date; the rows still add up to the amount of the payment. A Tenant therefore never sees opening dues, the advance or a bill from before his move-in, in the app or in the receipt PDF. An Owner sees opening dues and the advance (AC-15.1) and the bills of US-16. The committee always sees every row. **Added 2026-12-28 (Phase 1 fix round, B-052, default D-1 applied, product owner to review):** the same holds for the late-fee details of a bill (AC-11.1): what comes from bills the person may not see is one row "Earlier dues of the flat" with the amount only. Until this date AC-11.1 and this criterion disagreed, because AC-11.1 listed every late bill for every reader.
- **AC-15.5** Given a payment I am not allowed to see, When I open its address or call its endpoint, Then I get "not found". A person with only the Family member role gets "You do not have access" (as F-004 R-1), and the menu item is not shown to him.
- **AC-15.6** Given my flat owes nothing, Then I see "No dues".

### US-16 From when an owner sees bills and payments (B-038) [Q12]
As a new owner I want to see what I have to pay for the flat but not the previous owner's payment history so that both of us keep our privacy.
- **AC-16.1** Given an Owner link with an "owner since" date, Then he sees a bill when **at least one** is true: the bill date is on or after that date; the bill is live and has an outstanding amount; a live payment received on or after that date is allocated to it.
- **AC-16.2** Given the same owner, Then he sees payments received on or after that date only.
- **AC-16.3** Given a live bill of the previous owner that the new owner pays, Then he still sees it after it is paid.
- **AC-16.4** Given an Owner link without a date (F-003 US-10, "before …"), Then he sees all bills and payments of the flat.
- **AC-16.5** Given a bill that AC-16.1 does not allow, Then list, details and PDF behave as "not found".

### US-17 Reminder text [Q14]
As a Treasurer I want a ready reminder text for a flat so that I can send it myself until HSP can send messages.
- **AC-17.1** Given a flat with dues, When I choose "Reminder text", Then I see a text with society name, flat label, total dues, overdue amount and oldest due date, in English, Hindi or Marathi (my choice), and can copy it (web) or open the phone's share sheet (mobile).
- **AC-17.2** Given the text, Then it has no mobile number, no resident's name and no link, and HSP sends nothing and says so on the screen.
- **AC-17.3** Given a flat without dues, Then the action is not offered.

### US-18 Money data stays protected and traceable
As the product owner I want payment data protected like bills so that nobody sees another's money.
- **AC-18.1** Given every new table, Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-18.2** Given a user of society A, When he asks for a payment, receipt, opening balance or dues of society B, Then he gets "not found"; the same as `hsp_app` bound to A (no rows).
- **AC-18.3** Given the actions of section 4a, Then they are in the permission matrix test for all six roles; a refused role gets 403 and no menu item.
- **AC-18.4** Given every action of BR-17, Then an audit row exists; it holds no mobile number and no resident's name.
- **AC-18.5** Given any amount in the API, Then it is a decimal string (ADR-005). Logs hold no payer name, reference or amount.
- **AC-18.6** Given every new text, Then it exists in English, Hindi and Marathi.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-9 (new) | Dues list, record payment, My dues & payments are readable and usable; the receipt PDF opens or can be shared; the share sheet opens with the reminder text, on an Android phone and the iPhone 13 | US-3, US-9, US-13, US-15, US-17 |
Not passed until run (B-007). The Manager adds DC-9 to B-007.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012). Dues and advance belong to the **flat**, not to a person: they stay with the flat when it is sold (F-004 BR-15). |
| BR-2 | A payment is for exactly one flat. An owner of two flats who pays once is recorded as two payments, with the same reference (AC-3.6). [Q1] |
| BR-3 | **Allocation order:** first opening dues, then live bills by due date (oldest first), then by financial year and bill number. Inside a bill: first the charges, then the late fee. Each due is settled in full before the next one gets money. Nobody chooses the bills by hand. [Q1] |
| BR-4 | **Advance:** what is left after all dues is advance. Whenever a flat has both an advance and an open due (new bill, reversal, cancelled bill, waiver, opening-balance change), the advance is used at once in the order of BR-3; the money received first is used first (opening advance before payments, then by date received, then by receipt number). So a flat never has an advance and an open due at the same time. Existing allocations do not move except where BR-9, BR-10, BR-13 or BR-15 releases them. [Q2] |
| BR-5 | **Balance rule**, always true for every flat: `flat dues − advance = opening dues − opening advance + totals of live bills − late fees waived on live bills − live payments`. |
| BR-6 | Overdue: from the day after the due date while outstanding is above ₹0.00. A payment received on the due date is on time. |
| BR-7 | Amounts: ₹0.01 to ₹99,99,999.99, at most 2 decimals, never floating point. No rounding to whole rupees. |
| BR-8 | Every mode counts as paid from the **date received**, also a cheque that has not cleared yet. The receipt of a cheque says "Subject to clearance of the cheque". Clearance is not tracked; a bounced cheque is reversed (US-5). [Q3] |
| BR-9 | A payment is never changed or deleted, only reversed, once, for its whole amount. A reversal releases all its money: dues open again. [Q4] |
| BR-10 | A bill with money allocated when a payment was recorded cannot be cancelled while that payment is live. A bill settled only from an advance can be cancelled; its money is released (AC-7.4, 7.5). [Q5] |
| BR-11 | Receipt numbers: `R/<financial year>/<6-digit number>`, e.g. `R/2026-27/000001`; unique per society, start at 000001 each 1 April **by receipt date** (not date received), no gaps; a failed save uses none; a reversed payment keeps its number. Separate from bill numbers. [Q16] |
| BR-12 | Late-fee settings: Off, Simple interest, or Fixed amount per bill, with grace days. A bill copies the rule in force when it is made and keeps it. [Q6, Q8] |
| BR-13 | Waiver: the whole late fee of one bill, once, with a reason; it cannot be undone. Waived late fee counts as charged (AC-12.4). [Q10] |
| BR-14 | **Late-fee calculation**, see section 4.2. It is charged only as a line of a monthly bill, through `ChargeService.issue` and under the billing lock (ADR-013), never as a change of an old bill. [Q7] |
| BR-15 | Opening balance: at most one per flat, dues or advance; one "As on" date per society. No late fee on it. Changes as in AC-8.6. [Q8, Q11] |
| BR-16 | Who sees what: section 4a, US-15, US-16. A person whose link ended sees nothing more of that flat (F-004 BR-16). |
| BR-17 | Audit rows: payment recorded, payment reversed (kind, reason), opening balance set, changed or cleared (old, new), "As on" date changed, late-fee settings changed (old, new), late fee waived (reason). Late fees and advances used in a run are covered by the F-004 `BILL_RUN` row, which also gets the total late fee. |
| BR-18 | Free text follows F-003 BR-15 (no control or format characters). It is always shown as text, on screens and in PDFs. |
| BR-19 | Reversal and cancel reasons are visible to residents who may see the record. The form says so. |

### 4.1 Worked example (one flat; the tester repeats it step by step)
Flat A-302. Charges ₹3,837.50 a month, bills on day 1, due after 15 days, late fee 12.00 % simple interest, 0 grace days, switched on before the December bills.

| Date | What happens | Opening dues | Dec bill | Jan bill | Feb bill | Advance | Flat dues |
|---|---|---|---|---|---|---|---|
| 30-Nov-2026 | Opening dues ₹1,500.00 | 1,500.00 | | | | 0.00 | 1,500.00 |
| 01-Dec-2026 | December bill ₹3,837.50, due 16-Dec | 1,500.00 | 3,837.50 | | | 0.00 | 5,337.50 |
| 10-Dec-2026 | UPI ₹2,000.00: 1,500.00 + 500.00 | 0.00 | 3,337.50 | | | 0.00 | 3,337.50 |
| 12-Dec-2026 | Cheque ₹5,000.00: 3,337.50 + advance | 0.00 | 0.00 | | | 1,662.50 | 0.00 |
| 01-Jan-2027 | January bill ₹3,837.50, due 16-Jan; advance used; no late fee | 0.00 | 0.00 | 2,175.00 | | 0.00 | 2,175.00 |
| 05-Jan-2027 | The cheque bounced: ₹5,000.00 reversed | 0.00 | 3,337.50 | 3,837.50 | | 0.00 | 7,175.00 |
| 20-Jan-2027 | UPI ₹4,000.00: 3,337.50 + 662.50 | 0.00 | 0.00 | 3,175.00 | | 0.00 | 3,175.00 |
| 01-Feb-2027 | February bill ₹3,891.12 = 3,837.50 + late fee 53.62 | 0.00 | 0.00 | 3,175.00 | 3,891.12 | 0.00 | 7,066.12 |

Late fee on 01-Feb-2027:
- December bill: ₹3,337.50 unpaid from 17-Dec to 19-Jan = 34 days → `3,337.50 × 12 % × 34 / 365 = 37.3068…` → **₹37.31**.
- January bill: ₹3,837.50 from 17 to 19 Jan (3 days) and ₹3,175.00 from 20 to 31 Jan (12 days) → `(3,837.50 × 3 + 3,175.00 × 12) × 12 % / 365 = 16.3110…` → **₹16.31**.
- Balance rule: `1,500.00 + 3,837.50 + 3,837.50 + 3,891.12 − 2,000.00 − 4,000.00 = 7,066.12` ✔.

### 4.2 Late-fee calculation (exact)
For a run on day **R** (the bill date), for every **live** bill of the flat that carries a late-fee rule:
1. **Unpaid charges on a day D** = charges of the bill − money allocated to its charges **today** whose date received is on or before D. The state of payments at the moment of the run counts: a reversed payment counts as never received, a payment recorded late counts from its date received. An opening advance counts from the "As on" date.
2. **Was it late?** Only if R is after the last grace day (due date + grace days) **and** unpaid charges at the end of that day were above ₹0.00. If not, the late fee due is ₹0.00.
3. **Late fee due so far:**
   - Simple interest: the sum over every day D from due date + 1 to **R − 1** of `unpaid charges on D × rate / 100 / 365` (always 365, also in a leap year). Work it out exactly and round the **sum** once, half up to the paisa.
   - Fixed amount: the amount, once.
4. **To charge now** = late fee due so far − late fee already charged for this bill on live bills (waived late fees count as charged). If that is zero or less, nothing is charged and nothing is paid back.
5. The "Late fee" line of the new bill = the sum of step 4 over all late bills of the flat. ₹0.00 means no line. The breakdown per late bill is kept with the new bill.

The day the money is received is not counted as a late day. A backdated or reversed payment therefore corrects itself in the next run upwards; downwards the Treasurer waives (AC-12.5).

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Record and reverse payments | Yes | Yes | No | No | No | No |
| All payments, receipts, dues, flat accounts; reminder text | Yes | Yes | No | No | No | No |
| Opening balances: view, change | Yes | Yes | No | No | No | No |
| Late-fee settings, waive late fee | Yes | Yes | No | No | No | No |
| My dues & payments, own receipts, own bill PDF | if linked as Owner or Tenant | if linked as Owner or Tenant | if linked as Owner or Tenant | Yes (US-16) | Yes, from move-in | No |

## 5. Data (business view)
### 5.1 Payment
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Flat | Yes | A flat of the society, not deleted | Fixed after saving |
| Amount | Yes | BR-7; cash below ₹2,00,000.00 [Q18] | |
| Mode | Yes | Cash, Cheque, UPI, Bank transfer (NEFT / RTGS / IMPS) | |
| Date received | Yes | Today or up to 365 days back (Asia/Kolkata) | Default today |
| Reference | UPI and Bank transfer | 6 to 35 letters or digits (UTR / transaction id), kept in capitals | Not shown for Cash |
| Cheque number | Cheque | Exactly 6 digits (leading zeros kept) | |
| Cheque date | Cheque | Not after the date received and not more than 3 months before it | No post-dated cheques: record on the day the cheque can be paid in |
| Bank name | Cheque | 2 to 60 characters | |
| Received from | Yes | 2 to 100 characters, BR-18 | Proposed: primary owner; may be anyone |
| Remark | No | Up to 200 characters, BR-18 | Shown on the receipt |
| Receipt number, receipt date, recorded by, status | System | BR-11 | |
| Reversal: kind, reason, who, when | On reversal | Kind from AC-5.1; reason 5 to 200 characters | |

### 5.2 Opening balance
"As on" date (one per society, AC-8.4); per flat: Owes **or** Paid in advance (AC-8.3).

### 5.3 Late fee
Settings: method (Off, Simple interest, Fixed amount), yearly rate or amount, grace days (US-10). On each bill: the copied rule. On a late-fee line: per late bill its number, counted up to which day, days, amount. Waiver: amount, reason, who, when.

### 5.4 Receipt (PDF, English labels) [Q16]
Society name, registration number, address · "RECEIPT" · receipt number, receipt date, date received · flat label · received from · amount in figures and words · mode with reference, or cheque number, cheque date and bank · allocation table (opening dues as "Dues before <As-on date + 1>", each bill with number and month, "Advance") with amounts adding up to the payment · remark · for a cheque "Subject to clearance of the cheque" · "Recorded by <name>" · "This is a computer-generated receipt and needs no signature". All facts are copies from the moment of recording.

## 6. Screens & flows
| ID | Screen | Who | Platform [Q15] | Content |
|---|---|---|---|---|
| S-19 | Billing settings (extended) | Admin, Treasurer | Web | + Late fee: method, rate or amount, grace days |
| S-24, S-25, S-26 | Bills, bill details, My bills (extended) | as F-004 | Web, mobile | + status, outstanding, allocations, PDF; "Waive late fee" (web) |
| S-27 | Dues | Admin, Treasurer | Web, mobile | US-9 |
| S-28 | Flat account | Admin, Treasurer | Web, mobile | AC-9.4; Record payment, Reminder text |
| S-29 | Record payment | Admin, Treasurer | Web, mobile | US-3 |
| S-30 | Payments | Admin, Treasurer | Web, mobile | US-6 |
| S-31 | Payment details | Admin, Treasurer; Owner, Tenant (own) | Web, mobile | AC-6.3, AC-15.4; "Reverse payment" (Admin, Treasurer, web) |
| S-32 | Opening balances | Admin, Treasurer | Web | US-8 |
| S-33 | My dues & payments | Owner, Tenant | Web, mobile | US-15 |

Menu: "Billing" gets Dues, Payments and (web) Opening balances; new item "My dues & payments" next to "My bills".

```
S-28 Flat account A-302                      S-29 Record payment · A-302
Asha Patil                                   Dues ₹5,337.50 · advance ₹0.00
Total dues ₹5,337.50 · overdue ₹1,500.00     Amount        [ 2,000.00 ]
Advance ₹0.00                                Mode          (•) UPI ( ) Cash ( ) Cheque ( ) Bank transfer
-------------------------------------------  Date received [10-Dec-2026]
Dues before 01-Dec-2026          ₹1,500.00   UPI reference [434512345678]
2026-27/000123 Dec 2026                      Received from [Asha Patil]
  due 16-Dec-2026                ₹3,837.50   Remark        [            ]
-------------------------------------------  ------------------------------------------
Payments: none                               This payment will be used for:
[Record payment]  [Reminder text]              Dues before 01-Dec-2026   ₹1,500.00 (in full)
                                               2026-27/000123 Dec 2026   ₹500.00 (₹3,337.50 left)
                                             [Save and create receipt]
```

**Flows:** Dues → flat → Record payment → result → Download receipt. Bounced cheque: Payments → search cheque number → details → Reverse payment → kind, reason, confirm (the dialog shows which dues open again).

## 7. Notifications
**None are sent in F-005** (F-010 not built). For the F-010 business analyst:
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| Payment recorded | Push, e-mail, in-app | Current owners (and the tenant, if he may see it) | "₹2,000.00 received for A-302. Receipt R/2026-27/000001" |
| Payment reversed | Push, e-mail, in-app | same | "Receipt … was cancelled: cheque or payment failed" |
| Due-date reminder (some days before), overdue reminder (repeated) | Push, e-mail, in-app | Owners and tenants with outstanding bills they may see | "₹3,837.50 for A-302 is due on 16-Dec-2026" |
Free text in e-mails must be escaped (F-004/OBS-1).

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | Flat without an owner | Payment can be recorded; "Received from" typed by hand |
| E-2 | Flat sold with dues | Dues and advance stay with the flat; new owner sees them (US-16); old owner sees nothing more |
| E-3 | Payment for the wrong flat | Reverse ("Entered by mistake"), record on the right flat |
| E-4 | Cheque bounces after its money settled two bills | Both reopen (section 4.1, 05-Jan) |
| E-5 | Cheque bounces after the late-fee run | The next run charges the missing days (BR-14 step 4) |
| E-6 | Payment recorded on 03-Jan with date received 10-Dec, late fee charged on 01-Jan | Late fee stays; message as AC-12.5; Treasurer waives |
| E-7 | Receipt date 02-Apr-2027, date received 30-Mar-2027 | Number `R/2027-28/…` (BR-11) |
| E-8 | Very small rest unpaid with a fixed late fee | The full fixed fee is charged; the Treasurer may waive it |
| E-9 | Late fee of some days is below ₹0.005 | ₹0.00, no line; the days stay uncharged and count in a later run |
| E-10 | Wrong bills of a month, some flats have an advance, none paid directly | "Cancel all" works, advances come back, the new bills use them again |
| E-11 | Wrong bill already paid directly | Refused; way of correction in the message (AC-7.4) |
| E-12 | Bill cancelled whose late fee is on a later bill | Late fee stays until waived (AC-7.7) |
| E-13 | Automatic run while a payment is being saved | One after the other or "Billing is busy"; the automatic run tries again at its next check (F-004) |
| E-14 | Late fee pushes a bill above ₹99,99,999.99 | Run Failed with the flat, nothing saved (F-004 E-14) |
| E-15 | Society stops making monthly bills | No late fee is charged any more (BR-14) |
| E-16 | PDF cannot be made | Error message; the payment stays recorded; the download can be tried again |
| E-17 | Co-owner added later with a later "owner since" date | Sees bills by his own date (US-16) |
| E-18 | Person is owner of one flat and tenant of another | Each flat follows its own rule |

## 9. Out of scope
- Sending reminders or any message (F-010) [Q14]; online payment (F-013); residents reporting "I have paid".
- Refund of an advance, moving money between flats, part reversal, choosing bills by hand.
- Cheque clearance tracking, post-dated cheques, bank deposit slips, bank reconciliation (F-022).
- Charging the bank's cheque-bounce fee to the flat (F-006 one-time charge).
- Flat ledger with running balance, statements, Tally export (F-022); dues or payments as Excel or PDF list, collection report (F-012).
- Excel import of opening balances [Q11]; separate opening interest.
- Late fee on opening dues or on bills made before F-005 [Q8]; daily, compound or stepped late fees; late fee as a separate bill.
- GST (B-037), TDS, revenue stamps, digital signature, logo on PDFs; receipt text in Hindi or Marathi [Q16].
- Edit of a payment; waiving charges other than late fee; discounts for early payment.
- Configurable permissions (B-006); every backlog item not listed in section 0.

## 10. Open questions (for product owner)
Answer **"defaults OK"** to accept every recommended default. "Blocks design" = the architect waits for it.

| # | Question | Recommended default | Blocks design | Answer |
|---|---|---|---|---|
| Q1 | Which dues does a payment settle? | Always the oldest first, worked out by HSP; inside a bill the charges before the late fee; one payment = one flat. The Treasurer cannot pick bills | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q2 | What happens when a flat pays too much? | It stays as an advance and is used by itself for the next bill. No refund function | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q3 | When does a cheque count as paid? | At once, from the date received; the receipt says "subject to clearance". If it bounces, the Treasurer reverses it | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q4 | How is a wrong or bounced payment corrected? | Never edited or deleted: reversed with a reason, then recorded again. The receipt number stays, marked "Cancelled" | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q5 | F-004 says a bill with a payment cannot be cancelled. Does that also hold when only an advance was used on it? | No: such a bill can be cancelled and the advance comes back. Otherwise one flat with an advance would block correcting a whole wrong month | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q6 | What kind of late fee? | The society chooses: Off (start value), simple interest per year counted by day, or a fixed amount once per late bill; each with grace days | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q7 | Where is the late fee charged? | As a line on the flat's next monthly bill, not as a separate bill | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q8 | Which dues get a late fee? | Only bills made after late fee was switched on; each bill keeps the rule it was made with. No late fee on opening dues, older bills, or on late fees | Yes | **Default accepted** (product owner, 2026-12-20). **Clarification (product owner, 2026-12-20, option A):** switching the setting to Off affects only bills made afterwards; those carry no late-fee rule. Every live bill that already carries a rule keeps being charged by its own rule in every later run, also while the setting is Off. A waiver forgives only what was already charged (AC-12.1, AC-12.4); interest for later days goes on until the late bill is paid, a fixed fee is charged once only. Days that were Off are therefore not skipped: the next run charges them for bills that carry a rule |
| Q9 | Highest interest rate and the proposed value? | Field allows up to 21 %, proposes 12 %. Hint: "Check the limit for your society. In Maharashtra the 2026 rules are reported to allow at most 12 % simple interest, fixed by the general body." HSP does not enforce it. (Reported by [TaxGuru](https://taxguru.in/corporate-law/maharashtra-overhauls-co-operative-housing-society-rules.html) and the [Free Press Journal](https://www.freepressjournal.in/amp/mumbai/maharashtra-notifies-new-co-operative-housing-society-rules-bringing-dedicated-legal-framework); the official gazette was not checked. Please confirm with your society's auditor, also whether a fixed late fee is allowed) | No | **Default accepted** (product owner, 2026-12-20) |
| Q10 | May the Treasurer waive a late fee? | Yes, Treasurer or Society Admin, the whole late fee of one bill, with a reason | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q11 | How are opening balances entered? | One table of all flats on the web, one total per flat (owes or advance) and one "As on" date. No Excel import, no split by month or interest | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q12 | (B-038) What does a new owner see from before he bought the flat? | Bills from his "owner since" date, plus older bills that are still unpaid or that he paid; payments only from his date. Other choices: **(b)** everything, as today; **(c)** strictly from his date, which would hide old dues he has to pay | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q13 | What do others see? | Tenant: bills and payments from his move-in date, no opening dues and no advance. Committee member and Family member: nothing | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q14 | Reminders need the notification service (F-010), which is not built. What now? | F-005 gives a reminder text to copy or share; automatic reminders become part of F-010. F-005 is signed off without sent reminders. Other choice: **(b)** build F-010 first and wait with this part | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q15 | Which screens on the phone? | Phone: dues, flat account, record payment, payments, reminder text, My dues & payments, PDFs. Web only: reverse, waive, settings, opening balances | Yes | **Default accepted** (product owner, 2026-12-20) |
| Q16 | Receipt number and language? | `R/2026-27/000001`, new series each April; English only; no revenue stamp (the society checks if one is needed, for example on larger cash receipts) | No | **Default accepted** (product owner, 2026-12-20) |
| Q17 | Bill as PDF in F-005 too (F-004 Q13 said it comes with the receipt PDF)? | Yes (US-14, small: same PDF component). "No" only removes US-14 | No | **Default accepted** (product owner, 2026-12-20) |
| Q18 | Refuse cash of ₹2,00,000 or more per payment (the [income-tax limit for cash receipts, section 269ST](https://www.incometaxindia.gov.in/w/section-269st))? | Yes, refuse. Several cash payments on one day are not added up | No | **Default accepted** (product owner, 2026-12-20) |

## 11. Reuse notes
Reuse check run on `FEATURE_REGISTRY.md` and the code: no payment, receipt or PDF code exists (only the reserved `BILL_HAS_PAYMENT`).

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Late-fee line | `ChargeService.issue`, `BillDraft`, `BillingPlanner`, `bill_line.source` | Extend (source `PENALTY`) | ADR-013: one writer of bills |
| No parallel money changes | `BillingLock` | Reuse | BR-4, AC-3.8, AC-4.5 |
| Protect paid bills | `BillCancellationPolicy`, `BILL_HAS_PAYMENT` | Implement the hook | AC-7.4 |
| Gapless receipt numbers | `bill_sequence`, `FinancialYear` | Extend the pattern | BR-11 |
| Owners, viewers, "owner since" | `FlatBillingFacts.billViewerLinks`, `MyBillsService` | Extend (one rule for bills, payments, PDFs) | US-16 |
| Flat deletion guard | `FlatUsage.hasHistory` | Extend without making the flat module depend on billing (pattern `ResidenceLookup`) | AC-7.9 |
| PDF | none | Create new (generic), for receipt, bill, later reports (F-012) | One component; escaping in one place |
| Downloads | `api/files.ts`, `saveDownload` (web) | Reuse; phone save/share is new | US-13 |
| Reminder text | `buildInviteText` pattern, share sheet | Reuse pattern | US-17 |
| Lists, forms, details | `ListPage`, `ListScreen`, `DetailsList`, `ConfirmDialog`, `TextAreaField`, `BillingTabs`, `BillStatusBadge`, `BillLinesTable` | Reuse / extend | Section 6 |
| Money, dates, audit, errors, text | `formatInr`, `BusinessTime`, `AuditLog`, `ConstraintErrors`, `@SafeText`, `CallerCheck` | Reuse | |
| Isolation and permission tests | `RlsInventoryIT`, `AbstractPermissionMatrixIT`, `BillingApi`, `BillingTestData`, `BillingTimingIT` | Extend | US-18 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| Admin marks payment (cash, cheque, UPI, NEFT + reference) | US-3, US-6, section 5.1 |
| Partial payments, overpayment, advance | US-4, BR-3 to BR-5, section 4.1 |
| Wrong or bounced payment | US-5, E-3 to E-5 |
| Pending dues list | US-9, US-7 |
| Auto late fee / penalty | US-10, US-11, US-12, section 4.2 |
| PDF receipt | US-13 |
| Bill PDF (F-004 Q13) | US-14 |
| Resident payment history | US-15 |
| Reminders | US-17, section 0, Q14 (sending depends on F-010) |
| Opening balances (F-004 Q14) | US-8 |
| B-039, B-040 first | US-1, US-2 |
| B-038 | US-16, Q12 |
| Reuse `ChargeService.issue` and the billing lock | BR-14, AC-3.8, section 13 |
| `BillCancellationPolicy` / `BILL_HAS_PAYMENT` | AC-7.4 to 7.6, BR-10 |
| Receipt PDF escapes free text (OBS-1) | AC-13.4, BR-18 |
| Security and audit (CLAUDE.md rule 8) | US-18 |

## 13. Notes for the architect
**Size:** 18 stories, 109 ACs. Slices: **0** (US-1, US-2), **A** payments (US-3 to US-7), **B** opening balances, dues, late fee (US-8 to US-12), **C** documents and residents (US-13 to US-17); US-18 runs through all. Opening balances are part of the allocation rule, so plan for them when building slice A. Please estimate per slice.

**F-004 behaviour that changes on purpose:** cancel (AC-7.4 to 7.7), My bills scope for owners (US-16), a flat with only a late fee is billed instead of skipped (AC-11.10), preview and bill totals include the late fee, flat deletion (AC-7.9). F-004 tests that assert the old behaviour are changed, not removed, and listed in the dev notes.

**Design questions**
| ID | Question |
|---|---|
| D-1 | How allocations and releases are stored so that BR-5, "recorded with the payment" versus "from advance" (AC-7.4, 7.5) and the receipt copy (AC-13.2) all hold |
| D-2 | Which lock every payment, reversal, waiver and opening-balance write takes, so it cannot cross a bill run; `BillingLock` refuses at once, it does not wait (AC-3.8) |
| D-3 | Same request sent twice (AC-3.7) |
| D-4 | Where the late-fee rule, the breakdown and the waiver live. `Bill` is "never changed afterwards, only cancelled" (ADR-013): the waiver must not rewrite the bill |
| D-5 | PDF library (new dependency, so an ADR): licence, Devanagari shaping, ₹, no outside requests, no HTML from user text |
| D-6 | Speed of the dues list (AC-9.6) and of runs with late fee and advances (AC-11.13) |
| D-7 | One visibility rule for bills, payments and PDFs (US-15, US-16) |

**Traps found in the F-004 code and schema**
1. Do not store opening dues as a `bill`: `existsBy()` would lock the first billing month, `latestMonth()` would shift the rate months (AC-8.7), and `ck_bill_due` and `bill_run_id` do not fit.
2. `V15` checks that need a new migration for a late-fee line: `ck_bill_line_source` (only `CHARGE_HEAD`), `ck_bill_line_method`, `rate` and `quantity` NOT NULL and above 0. Never edit V15.
3. `BillDraft.LineDraft` has no source, and `ChargeService.issue` does not set one. `BillingPlanner` sums per `headId`; a late-fee line has none.
4. `BillingPlanner.plan` skips a flat without lines before any late fee is looked at (AC-11.10).
5. `BillCancelService.cancelMonth` asks the policies for all bills first; keep that order (AC-7.6).
6. Use the late bill's **current** allocations with **date received**, not the time of allocation (section 4.2 step 1).
7. Receipt year by receipt date, bill year by bill date; both in Asia/Kolkata.

**Riskiest parts:** allocation and release under parallel changes (AC-4.4, 4.5); the late-fee sum after reversals and backdated payments (section 4.2); Devanagari and escaping in the PDF; the owner visibility rule (US-16).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | **You, the product owner** (answer Q1 to Q18 in section 10, or "defaults OK"); then `architect` |
| **Feature** | F-005 Payments & dues, folder `docs/features/F-005-payments-dues/` |
| **Branch** | `feature/F-005-payments-dues` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes for the product owner: `01-requirements.md` done, status Requirements done. Architect: ❌ until every blocking question is answered or the defaults are accepted |
| **Command** | After the answers: `/next-step F-005` (→ architect) |
| **Waiting on you** | Q1 to Q18 (blocking: Q1 to Q8, Q10 to Q15; not blocking: Q9, Q16, Q17, Q18). "defaults OK" accepts every recommended default. Look first at Q12 (new owner) and Q14 (reminders) |

After that, run: `/next-step F-005` (→ architect)

**Copy-paste prompt (after the answers):**
> Use the **architect** agent for **F-005 Payments & dues** (`docs/features/F-005-payments-dues/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-005-payments-dues/01-requirements.md` (all; sections 4.1, 4.2, 10 with the answers, 13) → `docs/PROJECT_PLAN.md` (F-005 row, B-038 to B-040) → `docs/decisions/ADR-013-billing-engine.md`, ADR-005, ADR-007, ADR-012 → F-004 `02-design.md` → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → product owner, then architect, 2026-12-20).
> 2. Work on branch `feature/F-005-payments-dues` (`git switch feature/F-005-payments-dues`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists, status is Requirements done, and section 10 has answers (or "defaults OK") for Q1 to Q8 and Q10 to Q15. If any is false, stop and report BLOCKED.
> 4. Your task: design F-005 with B-039 and B-040 (US-1, US-2) as the first developer task, then slices A to C → deliver `02-design.md` and the ADRs it needs (at least the PDF library), committed and pushed on the feature branch.
> 5. Focus on: D-1 to D-7 and the seven traps of section 13; an AC → task → test table for all 109 ACs; the worked example 4.1 as one automated test. Reuse: `ChargeService.issue`, `BillingLock`, `BillCancellationPolicy`, `FlatBillingFacts`, `ListPage`/`ListScreen`. Watch out: opening dues are not a bill; the waiver must not rewrite a bill; the late fee is cumulative; the PDF escapes free text.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
