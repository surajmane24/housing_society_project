# F-006 Extra / one-time charges: Requirements
**Author:** business-analyst · **Date:** 2026-12-23 · **Version:** 1

**Inputs:** `docs/PROJECT_PLAN.md` (F-006 row, F-015 row "charges (reuses F-006)", backlog B-037, B-048, Phase 1 phase-end checks), F-004 `01-requirements.md` and `02-design.md` (D-3, `FlatPicker`, `FlatBillingFacts`), F-005 `01-requirements.md` (BR-3 to BR-5, BR-10, BR-14, US-7, US-15, US-16, section 9 "cheque-bounce fee → F-006"), F-010 `01-requirements.md` (section 1a row F-006: `CHARGE_ISSUED`, US-17, BR-5, BR-6) and `02-design.md` (2.3 recipe, 5.8 money types), ADR-013, ADR-015, ADR-016, `docs/FEATURE_REGISTRY.md`, and the code in `com.hsp.billing` and `V15` to `V17`.

**Standing decisions of the product owner that apply here:**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For F-006 (2026-12-23):** "For business questions, use the recommended defaults, record them in the requirements, and list them for me at the end. Ask me only if there is no safe default." So every question of section 10 has its default **applied**; the acceptance criteria are written on the defaults. Rules marked **[Qn]** rest on question Qn; the product owner can still change them, at the latest before the developer starts.

## 0. Scope in one view
The plan row: "Charge selected flats or all flats (repairs, events, penalties), reuses billing engine." Nothing else is added. No backlog item is carried into F-006 (see section 13 for B-048).

## 1. Goal & business value
The Treasurer charges an extra amount once, to all flats or to chosen flats: a contribution to a repair, a festival or event collection, a fine. Each flat gets its own bill at once, with its own due date, and the amount joins the flat's dues, payments, receipts and reminders that already exist.
Business value: today such amounts are tracked on paper or in Excel beside the monthly bills, so they are forgotten in the dues. With F-006 every rupee a flat owes is in one place. F-015 (amenity booking) will later charge through the same function.

## 2. Roles affected
| Role | In F-006 |
|---|---|
| Society Admin, Treasurer | Prepare, preview, issue and cancel one-time charges; see all of them [Q10] |
| Committee member | No access (as F-004 Q4, F-005 Q13) |
| Resident – Owner | Sees the one-time bills of his flats by the existing owner rule (F-005 US-16); gets the notification |
| Resident – Tenant | Sees the one-time bills of his flat dated on or after his move-in [Q6]; gets the notification when the society includes tenants |
| Family member | No access, no notification (F-005 Q13) |
| System (job) | Nothing new. The existing monthly run adds the late fee of an overdue one-time bill [Q5]; the existing reminder job includes one-time bills |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **One-time charge** (short: **charge**): one decision to charge an amount once: title, category, amount rule, the flats, charge date and due date. It is issued once and never changed.
- **One-time bill:** the bill one flat gets from a one-time charge. It is a bill like a monthly bill (number, dates, billed to, total, status Issued or Cancelled, payment status) with exactly one line. "Bill" without an adjective means any bill, monthly or one-time.
- **Monthly bill:** a bill of the F-004 bill run.
- **Charge date:** the day the charge is issued (Asia/Kolkata). It is the bill date of its bills.
- **Fine:** a one-time charge of the category "Fine / penalty". It is **not** the **late fee** of F-005 (the line "Late fee" on a monthly bill).
- **Live bill, due, advance, allocation, outstanding, overdue:** as in F-005.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)" or section 6 puts the screen on one platform [Q9]. On mobile, "Then" is proven by automated tests. "Not found" means the same answer as for an id that does not exist. Amounts are INR with 2 decimals, shown with `formatInr`; dates dd-MMM-yyyy in Asia/Kolkata.

### US-1 Prepare and preview a one-time charge
As a Treasurer I want to enter a charge and see what each flat will pay before anything is saved so that a wrong amount or a wrong flat is found in time.
- **AC-1.1** (web) Given "New one-time charge", When I open it, Then I see the form of section 5.1 with charge date = today (shown, not editable), due date = today + the society's due period (F-004 settings; 15 days when never saved), method "Same amount per flat", and no flats chosen.
- **AC-1.2** (web) Given valid data, When I click "Preview", Then I see the number of flats, the amount for each flat with its basis ("fixed" or "850.00 sq.ft × ₹20.00"), the "billed to" names and the total. Nothing is saved and no bill number is used.
- **AC-1.3** (web) Given a title shorter than 3 or longer than 60 characters or with control or format characters, no category, an amount or rate outside BR-5 or with more than 2 decimals, a due date before today or more than 60 days after today, a description over 200 characters, or "Selected flats" with no flat, When I preview, Then I see an error on that field and no preview.
- **AC-1.4** Given method "Per sq.ft", Then the amount of a flat is rate × the flat's area, rounded half up to the paisa: `850.00 × ₹20.00 = ₹17,000.00`; `612.75 × ₹12.35 = 7,567.4625 → ₹7,567.46`. Given "Same amount per flat", Then every flat gets exactly the amount typed.
- **AC-1.5** (web) Given "Selected flats", When I choose flats, Then I use the same chooser as for charge heads (search by label, wing filter; `FlatPicker`). Given "All flats", Then the preview has every flat of the society that is not deleted, also vacant flats and flats without an owner ("Owner not recorded").
- **AC-1.6** Given a flat whose amount would be above ₹99,99,999.99, When I preview, Then it is refused with a message that names the flat; nothing is saved.
- **AC-1.7** Given a society with 2,000 flats and "All flats", When I preview, Then the preview appears within 30 seconds on the CI machine (F-004 AC-8.4).

### US-2 Issue the charge
As a Treasurer I want to issue the previewed charge with one action so that every flat gets its bill at once.
- **AC-2.1** (web) Given a preview, When I click "Issue" and confirm the summary (flats, total, due date), Then every flat of the preview gets one Issued one-time bill with the next bill numbers of the society's bill series (F-004 BR-12, same series as monthly bills, no gaps) [Q2], bill date = today, the due date, the "billed to" names (F-004 BR-15), one line (title, basis, amount) and total = that line; I see the result (bills made, total), and an audit row is written.
- **AC-2.2** Given a one-time bill, Then it keeps a copy of what it was based on: title, category, description, method, rate or amount, the flat's label, use, area and area basis, the "billed to" names and the society's "note on every bill" of that day. Later changes of the flat, its owners or the settings do not change the bill.
- **AC-2.3** Given any error while the charge is issued, Then nothing of it is saved: no charge, no bill, no bill number used, no due opened, no notification; the form keeps my values and I can try again (all or nothing).
- **AC-2.4** Given I press "Issue" twice, or the browser sends the same request again after a lost connection, When both requests arrive, Then exactly one charge and one set of bills exist, and both answers show it.
- **AC-2.5** Given a bill run or another billing change is in progress, When I issue, Then it is refused with the existing "Billing is busy" message and my values stay. Given a one-time charge and a monthly run (manual or automatic) start at the same moment, When both are finished, Then every bill number is used once and there is no gap.
- **AC-2.6** Given the flats or amounts are no longer those of the preview I confirmed (a flat was deleted or added, an area changed), When I issue, Then it is refused with "The flats changed. Please preview again." and nothing is saved. What I confirmed is what is issued.
- **AC-2.7** Given a flat with a live monthly bill for the current month, or with other live one-time bills, When a one-time charge is issued, Then the flat still gets its one-time bill; and when the monthly bills of that month are generated afterwards, the flat still gets its monthly bill (F-004 BR-3 counts monthly bills only).
- **AC-2.8** Given a society with 2,000 flats and "All flats", When I issue, Then it finishes within 60 seconds on the CI machine, notifications included (F-004 AC-9.8, F-010 AC-1.6).

### US-3 One-time bills in dues, payments, late fee and reminders
As a Treasurer I want a one-time bill to behave like every other bill in the flat's dues so that I collect and follow up in one place.
- **AC-3.1** Given a one-time bill was issued, Then at once the flat's dues are higher by its total; it appears in the dues list, the flat account and "Record payment" as an open due with its due date and title; its payment status is Unpaid, Partly paid or Paid, and Overdue from the day after its due date (F-005 BR-6).
- **AC-3.2** (advance) Given a flat with an advance of ₹1,662.50, When a one-time bill of ₹1,000.00 is issued, Then the bill is Paid at once and the advance is ₹662.50 (F-005 BR-4). The bill total stays ₹1,000.00.
- **AC-3.3** (allocation order) Given a December monthly bill of ₹3,837.50 due 16-Dec-2026, unpaid, and a one-time bill of ₹1,000.00 due 05-Jan-2027, When ₹4,000.00 is recorded, Then ₹3,837.50 settles the December bill and ₹162.50 goes to the one-time bill (Partly paid, ₹837.50 outstanding). One-time bills stand in the same order as all bills (F-005 BR-3: opening dues, then by due date, oldest first); nobody chooses the bill a payment goes to.
- **AC-3.4** Given any sequence of one-time charges, their cancellations, payments, reversals, monthly runs, waivers and opening-balance changes, Then the balance rule F-005 BR-5 holds to the paisa for every flat, with one-time bills counted among the live bills. The random-sequence test of F-005 AC-4.4 is extended with "issue a one-time charge" and "cancel a one-time bill or charge".
- **AC-3.5** (late fee) [Q5] Given late fee is switched on, When a one-time bill is issued, Then it carries the late-fee rule in force that day (none when late fee is Off), like a monthly bill; and when it is overdue, its late fee is worked out by F-005 section 4.2 and charged in the "Late fee" line of the flat's next monthly bill, with the one-time bill's number in the breakdown. Example: one-time bill ₹10,000.00, due 07-Jan-2027, 12 % simple interest, 0 grace days, unpaid; monthly run on 01-Feb-2027: 24 days (08 to 31 Jan) → `10,000.00 × 12 % × 24 / 365 = 78.904…` → **₹78.90**.
- **AC-3.6** Given a one-time bill, Then it never has a "Late fee" line itself; late fees are charged only on monthly bills (F-005 BR-14). A waiver (F-005 US-12) works on the monthly bill that holds the late fee, as today.
- **AC-3.7** Given the dues reminders of F-010 (by hand and automatic: due soon, overdue), Then a one-time bill counts like any other bill in their amounts and dates. No new reminder type.
- **AC-3.8** Given a payment that settles a one-time bill, Then payment details and the receipt PDF show that row with the bill number and the title of the charge (where a monthly bill shows its month).

### US-4 One-time charges for the committee
As a Treasurer I want to see every one-time charge and its bills so that I can check what was charged and what is still unpaid.
- **AC-4.1** (web) Given "One-time charges", When I open it, Then I see for each charge: title, category, charge date, due date, number of flats, total, status (Issued, Partly cancelled, Cancelled) and who issued it; newest first, 20 per page, with filters by category and charge date (from, to) and search by title. It reuses `ListPage`.
- **AC-4.2** (web) Given a charge, When I open it, Then I see all its data (section 5.1), who issued it and when, the number of live and cancelled bills, the total and the outstanding sum of its live bills, and a link "Show bills" that opens the bills list filtered by this charge.
- **AC-4.3** Given the committee bills list (F-004 S-24), Then one-time bills are in it with the title of the charge where a monthly bill shows its month; there is a filter "Kind" (Monthly, One-time); the existing filters, search and summary (count, total, outstanding) work for both kinds.
- **AC-4.4** Given a one-time bill, When I open it (S-25), Then I see society name, address and registration number, bill number, "One-time charge", title, category, description, charge date, due date, flat label, billed to, the line with its basis and amount, total, payment status, allocations and outstanding (F-005 AC-7.3), the society note, and for a cancelled bill the reason, who and when. It has no "billing month".

### US-5 Cancel a one-time bill or a whole charge
As a Treasurer I want to cancel a wrong one-time bill, or the whole charge, with a reason so that a mistake does not stay in the dues.
- **AC-5.1** (web) Given an Issued one-time bill, When I cancel it with a reason (5 to 200 characters), Then it is Cancelled, keeps its number, shows reason, who and when, its due is closed, and an audit row is written (as F-004 AC-11.1).
- **AC-5.2** Given a one-time bill to which money was allocated when a payment was recorded, and that payment is live, When I cancel it, Then it is refused with `BILL_HAS_PAYMENT` and the bill number (F-005 AC-7.4). Given it was settled only from an advance, When I cancel it, Then it is cancelled and the money goes back to the advance and is used again by F-005 BR-4 (F-005 AC-7.5).
- **AC-5.3** (web) Given a charge with live bills, When I choose "Cancel whole charge", give a reason and confirm by typing the number of live bills shown (e.g. `248`), Then all its live bills are cancelled in one action, with one audit row per bill and one for the charge, and the charge shows "Cancelled".
- **AC-5.4** Given "Cancel whole charge" and at least one bill of the first case of AC-5.2, When I confirm, Then nothing is cancelled and the message names one such bill (as F-005 AC-7.6).
- **AC-5.5** Given a cancelled one-time bill or charge, When anyone tries to cancel it again, change it or issue it again, Then it is refused. To correct a charge, cancel it and issue a new one (new bill numbers). No screen and no endpoint changes an issued charge or its bills [Q8].
- **AC-5.6** Given "Cancel all bills of <month>" (F-004 AC-11.3), Then it never cancels a one-time bill. Given "Cancel whole charge", Then it never cancels a monthly bill or a bill of another charge.
- **AC-5.7** Given a one-time bill whose late fee was already charged on a later live monthly bill, When I open "Cancel bill", Then the dialog says which bill holds the late fee and how much, and that it stays until it is waived (F-005 AC-7.7).
- **AC-5.8** Given a bill run or another billing change is in progress, When I cancel, Then it is refused with "Billing is busy" and nothing is half cancelled.

### US-6 Residents see their one-time charges
As an Owner or Tenant I want to see extra charges of my flat with their reason so that I know what to pay and why.
- **AC-6.1** Given I am a current Owner, When I open "My bills", Then the one-time bills of my flats are in the list by the same rule as monthly bills (F-005 US-16), with the title of the charge, total, due date, payment status and outstanding.
- **AC-6.2** Given I am a current Tenant, Then I see the one-time bills of my flat whose charge date is on or after my move-in date [Q6]. An earlier one is "not found", and in a payment or receipt I may see it is folded into "Other dues of the flat" (F-005 AC-15.4).
- **AC-6.3** Given "My dues & payments", Then a one-time bill I may see is among the open bills with its title and due date, and the totals include it (a Tenant's total only the bills he may see, F-005 AC-15.2).
- **AC-6.4** Given a one-time bill I may see, When I open it, Then I see the content of AC-4.4, and "Download PDF" gives the bill PDF (F-005 US-14) with the same content; a cancelled bill is marked "CANCELLED"; title and description appear exactly as typed, also `<b>A & B</b>` and Devanagari text (F-005 AC-13.4, AC-13.5).
- **AC-6.5** Given a one-time bill or its PDF that I may not see (another flat, ended link, before my tenancy, another society), When I open its address or call its endpoint, Then I get "not found". A person with only the Family member role gets "You do not have access" and has no menu item (F-005 AC-15.5).
- **AC-6.6** Given the resident kinds with a different rule, Then automated tests prove AC-6.1 to AC-6.5 for each of them: an owner with an "owner since" date, an owner without a date, and a tenant (Manager's rule of 2026-12-21, plan section 6).

### US-7 Notification "new charge"
As an Owner or Tenant I want to be told when my flat gets an extra charge so that it is not a surprise in the dues.
- **AC-7.1** Given a one-time charge is issued, Then each Recipient who may see the flat's one-time bill gets the Notification `CHARGE_ISSUED` "New charge for <flat>: <title>, ₹<total>, due <due date>", once per bill, in the inbox, by push and by e-mail, in his language (F-010 US-1, US-2) [Q7].
- **AC-7.2** Given such an Inbox item, When I press "Open", Then I see the one-time bill; when the bill was cancelled meanwhile, I see it as Cancelled (as for `BILL_ISSUED`). Cancelling a bill or a charge sends no Notification.
- **AC-7.3** Given the Recipients, Then they follow the rules of `BILL_ISSUED` (F-010 BR-5, AC-17.5 to AC-17.7): owners by "owner since", tenants from move-in and only when the society includes tenants, never family members, nobody when the society switch "bill and payment Notifications to residents" is Off. The type is in the Category "Bills & payments", so each person's own switches apply.
- **AC-7.4** Given a one-time bill, Then exactly one `CHARGE_ISSUED` and no `BILL_ISSUED` is requested for it; a monthly bill still gets `BILL_ISSUED` only.
- **AC-7.5** Given the issue fails or is rolled back, Then no Notification exists. Given the same issue request arrives twice (AC-2.4), Then each Recipient still has one Notification per bill.
- **AC-7.6** Given a title with control or format characters is impossible (AC-1.3), and a title such as `<b>Lift</b> & pump`, Then inbox, push and e-mail show exactly these characters and format nothing (F-010 US-3).
- **AC-7.7** Given a charge for 2,000 flats (about 6,000 Recipients), Then issuing takes at most 20 % longer than without notifications and every Inbox item exists within 1 minute (F-010 AC-1.6).
- **AC-7.8** Given the notification settings and the notification log (F-010 S-36, S-39), Then `CHARGE_ISSUED` appears under "Bills & payments" with its label in English, Hindi and Marathi, without any change to F-010 screens.

### US-8 Protection, audit and no side effects on monthly billing
As the product owner I want one-time charges protected like all money data, and the monthly billing untouched so that the new feature breaks nothing that works.
- **AC-8.1** Given every new table of F-006, Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-8.2** Given a user of society A, When he asks for a charge or a one-time bill of society B, Then he gets "not found"; the same as `hsp_app` bound to A (no rows).
- **AC-8.3** Given the actions of section 4a, Then they are in the permission matrix test for all six roles; a refused role gets "You do not have access" (403) and no menu item.
- **AC-8.4** Given every action of BR-13, Then an audit row exists; it holds no mobile number and no resident's name.
- **AC-8.5** Given any amount in the API, Then it is a decimal string (ADR-005). Logs hold no title, description or amount.
- **AC-8.6** Given every new screen text and the Templates of `CHARGE_ISSUED`, Then they exist in English, Hindi and Marathi [Q12].
- **AC-8.7** [Q11] Given a society whose only bills are one-time bills, Then the first billing month can still be set and changed (F-004 AC-4.4), a rate "effective from" month is not refused because of a one-time bill (F-004 AC-6.2), and the opening-balance rules are as before (F-005 US-8). Given a one-time charge was issued in a month before the bill day, Then the automatic monthly run of that month still happens (F-004 AC-10.1, AC-10.3), and the bill runs screen (S-22) does not list the charge as a bill run.
- **AC-8.8** Given a flat with a one-time bill (live or cancelled), When a Society Admin tries to delete the flat, Then it is refused as for any billing history (F-005 AC-7.9).
- **AC-8.9** Given the existing automated tests of F-004, F-005 and F-010, Then they pass without change; a test that must change is listed in the dev notes with the reason, and none is removed or weakened.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-11 (new) | A one-time bill is readable in "My bills", bill details and "My dues & payments" on an Android phone and the iPhone 13 (long titles wrap), and "Open" from a `CHARGE_ISSUED` inbox item shows the bill | US-6, US-7 |
Not passed until run (B-007). The Manager adds DC-11 to B-007. Real push stays with DC-10.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012). A one-time bill is for the **flat**, not for a person: it stays with the flat when the flat is sold (F-004 BR-15). |
| BR-2 | A charge has one amount rule for all its flats: **Same amount per flat**, or **Per sq.ft** (rate × the flat's area, basis from the society profile). Flats that must pay different amounts get separate charges. No separate rate for Residential and Commercial. [Q1] |
| BR-3 | A charge goes to **All flats** (every flat not deleted on the charge date, also vacant or without owner) or to **Selected flats** (1 or more). |
| BR-4 | Each flat gets **its own bill at once**, with exactly one line. A one-time charge is never a line of a monthly bill. Bill numbers come from the society's one bill series (F-004 BR-12): gapless, per financial year by bill date; a cancelled bill keeps its number. [Q2] |
| BR-5 | Limits: amount per flat ₹0.01 to ₹99,99,999.99; rate per sq.ft ₹0.01 to ₹1,000.00; at most 2 decimals. Each amount is rounded half up to the paisa; no round-off to whole rupees (F-004 BR-7, BR-10). |
| BR-6 | Charge date = the day of issuing; no charge is dated in the past or planned for a later day, and none repeats by itself. Due date = chosen by the Treasurer, from the charge date up to 60 days after it; the form proposes the society's due period. [Q3] |
| BR-7 | Category is one of a fixed list: **Repairs and works**, **Event or festival**, **Fine / penalty**, **Other**. It is a label on the bill and a filter; it changes no calculation. [Q4] |
| BR-8 | A one-time bill is a bill for dues, advances, allocation order, payment status, overdue, receipts and reminders: F-005 BR-3 to BR-6 apply unchanged. A payment cannot be aimed at one charge (F-005 Q1). |
| BR-9 | Late fee: a one-time bill copies the society's late-fee rule of its charge date and is charged like a late monthly bill, on the flat's next monthly bill. No late fee on bills issued while late fee is Off. A one-time bill never carries a "Late fee" line. [Q5] |
| BR-10 | An issued charge and its bills are never changed, only cancelled, with a reason: one bill, or the whole charge. The cancel rules of F-005 BR-10 apply (paid directly: refused; settled from an advance: allowed). A whole-charge cancel is all or nothing. [Q8] |
| BR-11 | Who sees one-time bills: exactly the rule for bills (F-005 BR-16, US-15, US-16), decided in the one place that decides it today. No "owners only" charge. [Q6] |
| BR-12 | Issuing, and every cancel, runs under the society's billing lock (ADR-013); busy = "Billing is busy". Issuing is all or nothing and safe against a repeated request. |
| BR-13 | Audit rows: charge issued (title, category, method, rate or amount, All or Selected, number of flats, total), each one-time bill cancelled (existing bill-cancelled row, reason), whole charge cancelled (reason, number of bills). No names, no mobile numbers. |
| BR-14 | One-time charges do not depend on the monthly set-up and do not change it: they need no first billing month and no charge head, and they do not count as "bills exist" or "a run exists" for the monthly rules (AC-8.7). [Q11] |
| BR-15 | Free text (title, description) follows F-003 BR-15 (no control or format characters) and is always shown as text on screens, in PDFs and in messages. Title and description are visible to the residents who may see the bill; the form says so. Cancel reasons too (F-005 BR-19). |
| BR-16 | No tax is shown or worked out (GST: B-037). [Q13] |

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| One-time charges: preview, issue, cancel bill, cancel whole charge | Yes | Yes | No | No | No | No |
| One-time charges list and details; one-time bills in the bills list | Yes | Yes | No | No | No | No |
| Own flat's one-time bills (My bills, My dues & payments, PDF) | if linked as Owner or Tenant | if linked as Owner or Tenant | if linked as Owner or Tenant | Yes (F-005 US-16) | Yes, from move-in | No |

## 5. Data (business view)
### 5.1 One-time charge
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Title | Yes | 3 to 60 characters, BR-15 | Printed as the line of the bill and in the notification, e.g. "Lift repair contribution", "Ganesh festival 2027", "Fine: parking in visitor slot" |
| Category | Yes | BR-7 | |
| Description | No | Up to 200 characters, BR-15 | Reason or resolution, e.g. "As decided in the SGM of 12-Dec-2026". Shown on the bill and PDF |
| Method | Yes | Same amount per flat, Per sq.ft | BR-2 |
| Amount per flat, or rate per sq.ft | Yes | BR-5 | |
| Applies to | Yes | All flats, Selected flats | BR-3 |
| Selected flats | For Selected flats | 1 or more existing flats | `FlatPicker` |
| Due date | Yes | Charge date to charge date + 60 days | BR-6; proposed: charge date + due period |
| Charge date, issued by, status, number of flats, total | System | | Status: Issued, Partly cancelled, Cancelled (from its bills) |
| Cancellation of the whole charge: reason, who, when | On cancel | Reason 5 to 200 characters | |

### 5.2 One-time bill (made by the system, never typed)
Bill number, flat and flat label, charge date (= bill date), due date, billed to, area, area basis and use, one line (title, method, rate or amount, area for Per sq.ft, amount), total, title, category and description of the charge, society note, late-fee rule of the day, status (Issued, Cancelled with reason, who, when), the charge it belongs to. All copied on the charge date.

## 6. Screens & flows
New screens continue after F-010 (S-34 to S-41). [Q9]: issuing and cancelling on **web only**; viewing on **web and mobile**.

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-42 | One-time charges | Admin, Treasurer | Web | AC-4.1; "New one-time charge" |
| S-43 | New one-time charge, with preview and result | Admin, Treasurer | Web | Section 5.1, Preview, Issue with confirm (US-1, US-2) |
| S-44 | One-time charge details | Admin, Treasurer | Web | AC-4.2; "Show bills"; "Cancel whole charge" |
| S-24, S-25 | Bills, bill details (extended) | Admin, Treasurer | Web, mobile | Kind filter, title instead of month (AC-4.3, AC-4.4); "Cancel bill" (web) |
| S-26, S-33 | My bills, My dues & payments (extended) | Owner, Tenant | Web, mobile | US-6 |
| S-27, S-28, S-29, S-31 | Dues, flat account, record payment, payment details (extended) | Admin, Treasurer; residents for S-31 | Web, mobile | A one-time bill row shows number and title (AC-3.1, AC-3.8) |

Menu: "Billing" gets "One-time charges" (web) for Admin and Treasurer. No new menu item for residents.

```
S-43 New one-time charge (web)                      Preview
Title        [Lift repair contribution        ]     248 flats · total ₹24,80,000.00 · due 07-Jan-2027
Category     [Repairs and works v]                  A-101  Asha Patil      fixed        ₹10,000.00
Description  [As decided in the SGM of 12-Dec ]     A-102  Owner not recorded  fixed    ₹10,000.00
Method       (•) Same amount per flat ( ) Per sq.ft ...
Amount       [ 10,000.00 ]                          [Back]  [Issue 248 bills]
Applies to   (•) All flats ( ) Selected flats [Choose flats]
Charge date  23-Dec-2026      Due date [07-Jan-2027]
Residents who may see the bill will see title and description.
[Preview]

S-25 Bill details (one-time)
Green Park CHS Ltd · Reg. No. MUM/123
Bill 2026-27/000512                 Status: Issued · Unpaid
One-time charge · Repairs and works
Charge date: 23-Dec-2026   Due date: 07-Jan-2027
Flat A-302 · 850.00 sq.ft carpet · Residential     Billed to: Asha Patil, Ravi Patil
Lift repair contribution     fixed            ₹10,000.00
Total                                         ₹10,000.00     Outstanding ₹10,000.00
As decided in the SGM of 12-Dec-2026
[Print] [Download PDF] [Cancel bill]
```

**Flows:** Billing → One-time charges → New → fill → Preview → Issue → result → charge details. Fine for one flat: New → category "Fine / penalty" → Selected flats → one flat → amount → Preview → Issue. Wrong charge: charge details → Cancel whole charge → reason → type the number of bills → confirm.

## 7. Notifications
Sent through F-010 (ADR-016); the type is added by the billing module with the recipe of F-010 design 2.3, with no change inside F-010.
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| One-time charge issued (`CHARGE_ISSUED`, one per bill) | In-app inbox, push, e-mail | Owners and tenants of the flat who may see the bill (US-7) | "New charge for A-302: Lift repair contribution, ₹10,000.00, due 07-Jan-2027" |
| Dues reminders (existing types) | as F-010 | as F-010 | Unchanged; a one-time bill counts like any bill (AC-3.7) |
| One-time bill or charge cancelled | — | — | None (AC-7.2) |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | Flat without an owner, vacant flat | Charged; "Owner not recorded" (BR-3) |
| E-2 | Flat sold after the charge | The bill stays with the flat; the new owner sees it while it is unpaid or once he pays it (F-005 US-16); the old owner loses access |
| E-3 | Tenant moved in after the charge date | Does not see the bill; no notification (AC-6.2) |
| E-4 | Same charge issued twice by mistake (two separate actions) | Allowed: HSP cannot know it is a mistake. Cancel one whole charge (AC-5.3). The same request sent twice gives one charge (AC-2.4) |
| E-5 | Wrong amount, bills not paid directly | Cancel whole charge, issue a new one |
| E-6 | Wrong amount, some bills paid directly | Whole-charge cancel refused, names one bill (AC-5.4); reverse those payments first, or cancel the other bills one by one |
| E-7 | A selected flat is deleted between preview and issue | Refused, "preview again" (AC-2.6) |
| E-8 | Charge issued on 31-Mar and another on 01-Apr | Numbers `2026-27/…` and `2027-28/000001…` (F-004 BR-12) |
| E-9 | One-time charge and automatic monthly run at the same moment | One after the other or "Billing is busy"; the automatic run tries again at its next check (AC-2.5) |
| E-10 | One-time bills exist, monthly billing never set up | Works; first billing month can still be set (AC-8.7). Late fees are charged only once monthly bills are made (F-005 E-15) |
| E-11 | Society with late fee as a fixed amount, small fine unpaid | The full fixed late fee is charged on the next monthly bill; the Treasurer may waive it (F-005 E-8) |
| E-12 | Resident pays "for the repair charge" while an older bill is open | The payment settles the oldest due first (AC-3.3); the receipt shows the real allocation |
| E-13 | Cheque-bounce fee of the bank (F-005 section 9) | A charge of the category "Fine / penalty" for that one flat, entered by hand |
| E-14 | Charge to 2,000 flats while notifications are slow | Issuing is not slowed (AC-7.7); messages follow |
| E-15 | Amount above the bill limit through a large area | Preview refused, names the flat (AC-1.6) |
| E-16 | Person is owner of one flat and tenant of another | Each flat follows its own rule (F-005 E-18) |
| E-17 | Charge or bill of another society by id | Not found (AC-8.2) |

## 9. Out of scope
- Recurring or scheduled charges, a charge dated in the past or the future, saved drafts, approval by a second admin.
- A one-time charge as a line on the monthly bill; several lines on one one-time bill.
- Different amounts per flat inside one charge, upload of amounts from Excel, separate Residential and Commercial rates, a per-unit method.
- Editing an issued charge; part cancellation of a bill; refund; re-issuing a cancelled charge.
- Categories defined by the society; reports per category or per charge (F-012); fund accounts such as a repair fund (F-022).
- A payment aimed at one charge; choosing bills by hand (F-005 Q1).
- "Owners only" charges hidden from tenants; a per-charge switch for late fee or for notifications.
- Automatic fines (for example from a complaint, a parking violation or a bounced cheque); amenity booking charges themselves (F-015, which reuses this feature).
- GST (B-037), TDS.
- Notification when a charge is cancelled; SMS and WhatsApp (F-025, B-001).
- Issuing and cancelling on the phone [Q9]; configurable permissions (B-006).
- B-048 and every other backlog item (section 13).

## 10. Open questions (for product owner)
The product owner asked for the defaults to be applied without waiting (2026-12-23). Every row is **Default applied (product owner to review)**. **No question blocks the design: each has a safe default.** To change one, say so before the developer starts; the "If changed" column shows what it costs.

| # | Question | Default applied | Why this default | If changed | Answer |
|---|---|---|---|---|---|
| Q1 | How is the amount of a charge set? | The same amount for every flat, **or** a rate per sq.ft. One rule per charge | Covers the plan's three examples: event (same amount), fine (one flat), major repair (often by area). Both methods exist in the billing engine | Per-flat amounts or an Excel upload = new story | Default applied (product owner to review) |
| Q2 | Does a flat get a separate bill at once, or a line on its next monthly bill? | A separate bill at once, numbered in the same series as monthly bills | Own due date; a fine does not wait for next month; works for societies whose monthly run is on day 1; ADR-013 planned it so | A line on the monthly bill is a different feature | Default applied (product owner to review) |
| Q3 | Which dates? | Charge date = today. Due date chosen by the Treasurer, 0 to 60 days later; proposed = the society's due period (15 days) | Same limits as monthly bills; no backdating keeps numbers and late fees clean | Longer due periods need a rule change for all bills | Default applied (product owner to review) |
| Q4 | Which categories? | Fixed list: Repairs and works, Event or festival, Fine / penalty, Other | The plan's three examples plus one; a label only | Own categories per society = new story | Default applied (product owner to review) |
| Q5 | Does an unpaid one-time bill get a late fee? | Yes, by the society's late-fee rule, exactly like a monthly bill, on the next monthly bill; none while late fee is Off; the Treasurer can waive | One rule for all dues of a flat (model bye-laws charge interest on all dues); no new setting. **This one has a money effect on residents: please look at it first.** | "No late fee on one-time bills" is a small change before development | Default applied (product owner to review) |
| Q6 | Who sees a one-time bill? | The same people as for any bill: owners by the owner rule, tenants from their move-in date, family and committee members not | One visibility rule in one place (the F-005 SEC-1 lesson); the bill is for the flat | "Owners only" charges = new story with a security review | Default applied (product owner to review) |
| Q7 | Is a message sent? | Yes: `CHARGE_ISSUED` to those who may see the bill, by inbox, push and e-mail, under the existing switches for bill messages. No message on cancel | F-010 planned this type "same as `BILL_ISSUED`" | — | Default applied (product owner to review) |
| Q8 | How is a wrong charge corrected? | Never edited: cancel one bill or the whole charge with a reason, then issue a new charge. A bill paid directly cannot be cancelled until the payment is reversed | Same rules as bills and payments (F-004 Q10, F-005 Q4, Q5) | — | Default applied (product owner to review) |
| Q9 | Which screens on the phone? | Issue and cancel on web only; one-time bills are visible wherever bills are visible on web and phone | As F-004 Q12 and F-005 Q15 (set-up and cancel on web) | Issuing on the phone = about one more story | Default applied (product owner to review) |
| Q10 | Who may issue and cancel? | Society Admin and Treasurer, without a second approval | Same as bills and payments | Approval step = new story | Default applied (product owner to review) |
| Q11 | Can a society use one-time charges before monthly billing is set up? | Yes; one-time bills do not lock the first billing month or any rate month, and do not stop the automatic monthly run | A new society may need a fine or a collection before its first bill run | — | Default applied (product owner to review) |
| Q12 | Hindi and Marathi texts and message Templates? | The developer drafts them; they are used as written (as F-010 Q-E1); native wording review with B-024 | Same as every feature so far | — | Default applied (product owner to review) |
| Q13 | GST on one-time charges? | No tax (as F-004 Q5; B-037 in Phase 2) | Consistent with monthly bills | — | Default applied (product owner to review) |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and the code (`com.hsp.billing`, `com.hsp.flat`, `web/src/components/form`). No one-time-charge code exists; `BillKind` has only `MONTHLY`.

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Write bills with numbers, open dues, use advances | `ChargeService.issue`, `BillDraft`, `NumberSeries`, `DuesLedger` | Extend (kind `ONE_TIME`, line source for a one-time charge) | ADR-013, ADR-015: one writer of bills and of the ledger; dues and advances come with it |
| Amount per flat | `ChargeCalculator` (Fixed per flat, Per sq.ft) | Reuse as-is | BR-2, BR-5 |
| No parallel billing changes | `BillingLock` | Reuse | BR-12 |
| Cancel a bill, protect paid bills | `BillCancelService`, `BillCancellationPolicy`, `BillPaymentPolicy`, `DuesLedger.cancelBills` | Extend (whole charge = the cancel-month pattern for another set of bills) | BR-10 |
| Flats with use, area, owner names | `FlatBillingFacts` | Reuse as-is (read) | No change of the flat module expected |
| Choose flats | `FlatPicker` | Reuse as-is | Built generic for this in F-004 |
| Who sees what | `BillingVisibility`, `MyBillsService`, `MyDuesService` | Reuse as-is | BR-11: no second rule |
| Late fee | `LateFeeReader`, `LateFeeCalculator`, `IssueRequest.lateFeeRule` | Reuse | BR-9 |
| Bill PDF, receipt PDF | `DocumentService`, `PdfDocument` | Extend (title instead of month) | AC-3.8, AC-6.4 |
| Notification | `NotificationService.request`, `BillingNotificationTypes`, `BillingNotifications`, `BillingNotificationAudience`, `BillingSourceAccess` (Source `BILL`) | Extend (one new type) | F-010 recipe 2.3 |
| Lists, forms, details | `ListPage`, `ListScreen`, `DetailsList`, `ConfirmDialog`, `BillingTabs`, `BillStatusBadge`, `BillLinesTable`, `TextAreaField` | Reuse / extend | Section 6 |
| Money, dates, audit, text rules, errors | `formatInr`, `BusinessTime`, `AuditLog`, `@SafeText`, `TextRules`, `ConstraintErrors`, `CallerCheck` | Reuse | |
| Isolation and permission tests | `RlsInventoryIT`, `AbstractPermissionMatrixIT`, `BillingApi`, `BillingTestData`, `BillingTimingIT` | Extend | US-8 |
| Charge from another feature (F-015) | none | Create the issue step generic | Section 13, C-1 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| Charge **selected flats** | US-1 (AC-1.5), US-2, BR-3 |
| Charge **all flats** | US-1 (AC-1.5, AC-1.7), US-2 (AC-2.8), BR-3 |
| Repairs | BR-7 category, BR-2 Per sq.ft, AC-1.4 |
| Events | BR-7 category, BR-2 Same amount per flat |
| Penalties (fines) | BR-7 category "Fine / penalty", flow "fine for one flat", E-13 (cheque-bounce fee from F-005 section 9) |
| **Reuses the billing engine** (`ChargeService.issue`, lock, numbering) | US-2 (AC-2.1, AC-2.3, AC-2.5), BR-4, BR-12, section 11 |
| Dues opening and advances (ADR-015) | US-3 (AC-3.1 to AC-3.4), BR-8 |
| Late fee (F-005) | AC-3.5, AC-3.6, BR-9, Q5 |
| Cancellation rules (F-004 US-11, F-005 US-7) | US-5, BR-10 |
| Owner, tenant, family visibility (F-005) | US-6, BR-11, Q6 |
| Notification through F-010 (`CHARGE_ISSUED`) | US-7, section 7 |
| Committee can see what was charged | US-4 |
| F-015 reuses F-006 | Section 13, C-1 |
| Security, audit, monthly billing untouched (CLAUDE.md rules 2, 8) | US-8, BR-13, BR-14 |
| B-048 (SEC-10) | Not in F-006: section 13 |

## 13. Notes for the architect
**Size:** 8 stories, 58 ACs. Suggested slices: **A** issue (US-1, US-2, US-3), **B** view and cancel (US-4, US-5, US-6), **C** notification (US-7); US-8 runs through all. Please estimate per slice.

**Constraints**
| ID | Constraint |
|---|---|
| C-1 | The step "issue a one-time bill for these flats with this title, amount, due date" must be one service operation that F-015 (amenity booking) can call for one flat without a screen, so that F-015 adds a category or source, not a copy |
| C-2 | `ChargeService.issue` stays the only writer of bills and numbers, `DuesLedger` the only writer of the ledger, `BillingVisibility` the only place that decides what a resident sees (ADR-013, ADR-015, registry) |
| C-3 | Bills are never changed: charge status, payment status and "outstanding of a charge" are read, not stored on the bill |
| C-4 | No change inside `com.hsp.notification` for `CHARGE_ISSUED` (F-010 recipe 2.3) |
| C-5 | Check every refinement against the security section before handing off (plan section 6, 2026-12-21) |

**Design questions**
| ID | Question |
|---|---|
| D-1 | Where the charge lives (title, category, method, rate, applies to, its flats) and how its bills point to it; `bill.bill_run_id` is NOT NULL today |
| D-2 | What a one-time bill carries in `billing_month` (NOT NULL), and how AC-8.7 is kept: `BillRepository.latestMonth()` and `existsBy()` look at every bill today |
| D-3 | The repeated request (AC-2.4) and "what I confirmed is what is issued" (AC-2.6) |
| D-4 | New line source and bill kind with their CHECKs in a new migration (V20); never edit V15 or V17 |
| D-5 | Where screens, DTOs, PDFs, receipts and dues rows print a month today and must print the title (AC-3.8, AC-4.3, AC-4.4); receipts are stored copies |
| D-6 | Permissions: reuse `BILLING_MANAGE` / `BILLS_VIEW`, or new ones (section 4a) |
| D-7 | **B-048:** does your design change `FlatBillingFacts` or another class of the flat module? See below |

**B-048 (F-010/SEC-10, Low): decision of the business analyst: not part of F-006.** Reason: the plan binds B-048 to "the next feature that changes the flat module, at the latest the Phase 1 phase-end fix round". The F-006 requirements need the flat module only for reading (`FlatBillingFacts`, `FlatPicker`) and add no rule to it; `CHARGE_ISSUED` only calls the batched link read that B-048 is about. Adding the fix here would be scope the Manager did not plan. **If** the design (D-7) does change `FlatBillingFacts` or `FlatRecipients`, the plan's condition is met: then add B-048 as its own small task (fail closed for a Tenant link with a soft-deleted tenancy, turn round `LinkReadsSecurityTesterIT.sec10_…_recorded`) and tell the Manager in your handoff. Otherwise it stays in the Phase 1 phase-end fix round, where the phase-end check already asks for it.

**Traps found in the code and schema**
1. `ck_bill_kind` allows only `MONTHLY`; `ck_bill_line_source` only `CHARGE_HEAD` and `PENALTY`; `ck_bill_line_basis` fixes which columns each source has. **`PENALTY` already means the late-fee line** (unique per bill): a fine of F-006 must not use it.
2. `BillDraft.LineDraft` copies from a charge head (`headId`); `ChargeService.issue` writes `chargeHeadId` and the default source.
3. `bill.bill_run_id` is NOT NULL and a `bill_run` has a billing month. If a one-time charge makes a `bill_run` row, the automatic run may think the month already has a run (F-004 AC-10.3) and S-22 lists it (AC-8.7).
4. `BillRepository.latestMonth()` (rate months, `firstOpenMonth`) and `existsBy()` (first billing month locked) count every bill (AC-8.7).
5. `LateFeeReader` reads every live bill with a late-fee rule, of any kind: BR-9 works when the issue passes the rule; without it there is silently no late fee.
6. `ck_bill_due`: due date at most 60 days after the bill date (BR-6). `bill_line.head_name` is 60 characters (title limit). `bill.note` is 500 characters and holds the society note today; the description needs its place.
7. `BillingNotifications.billsIssued` requests `BILL_ISSUED` for the bills of a run: a one-time bill must get `CHARGE_ISSUED` only (AC-7.4). The Template of `BILL_ISSUED` has a `month` Placeholder; `CHARGE_ISSUED` has a title instead, a free text (AC-7.6).
8. `BillCancelService.cancelMonth` and `BillingPlanner` already filter by `MONTHLY` (AC-2.7, AC-5.6): keep it so, with tests.
9. `ux_bill_live_month` covers monthly bills only: nothing in the database stops a second one-time bill; the guard against a repeated request (AC-2.4) must be real.

**Riskiest parts:** side effects on monthly billing (AC-8.7, traps 3 and 4); the repeated request and parallel runs (AC-2.4, AC-2.5); every place that prints a month for a bill (D-5), above all tenant views and receipts (AC-6.2); the late fee on one-time bills (Q5, money effect).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-006 Extra / one-time charges, folder `docs/features/F-006-extra-charges/` |
| **Branch** | `feature/F-006-extra-charges` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` done (8 stories, 58 ACs), status Requirements done, no blocking question |
| **Command** | `/next-step F-006` |
| **Waiting on you** | Nothing blocks. Q1 to Q13 have their defaults applied for your review (section 10); look first at Q5 (late fee on unpaid one-time bills) and Q6 (tenants see one-time bills from move-in) |

**Copy-paste prompt:**
> Use the **architect** agent for **F-006 Extra / one-time charges** (`docs/features/F-006-extra-charges/`).
> 1. Read first: `CLAUDE.md` → `docs/features/F-006-extra-charges/01-requirements.md` (all; sections 4, 10 and 13 closely) → `docs/PROJECT_PLAN.md` (F-006 and F-015 rows, B-048, Phase 1 phase-end checks) → `docs/decisions/ADR-013-billing-engine.md`, `ADR-015-dues-ledger.md`, `ADR-016-notification-service.md` → F-004 `02-design.md`, F-005 `02-design.md`, F-010 `02-design.md` (sections 2.3 and 5.8) → `docs/FEATURE_REGISTRY.md` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-23).
> 2. Work on branch `feature/F-006-extra-charges` (`git switch feature/F-006-extra-charges`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and the plan status of F-006 is Requirements done. If any is false, stop and report BLOCKED.
> 4. Your task: design F-006 on the applied defaults Q1 to Q13 → deliver `02-design.md` (and an ADR-013 amendment if the bill model changes), committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-8 (58 ACs) with an AC → task → test table; design questions D-1 to D-7, constraints C-1 to C-5 and the nine traps of section 13. Reuse: `ChargeService.issue`, `NumberSeries`, `DuesLedger`, `BillingLock`, `BillCancelService` and `BillCancellationPolicy`, `ChargeCalculator`, `FlatPicker`, `FlatBillingFacts`, `BillingVisibility`, `DocumentService`, `BillingNotificationTypes` (new type `CHARGE_ISSUED`). Watch out: one-time bills must not lock the first billing month, shift rate months or stop the automatic run (AC-8.7); line source `PENALTY` is the late fee, not a fine; exactly one of `BILL_ISSUED` / `CHARGE_ISSUED` per bill; B-048 only if you change the flat module (D-7).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
