# F-012.1 Bank statement upload and payment matching: Requirements
**Author:** business-analyst · **Date:** 2026-12-26 · **Version:** 1

**Inputs:** the request of the product owner of 2026-12-26 ("a feature of uploading the bank statement that auto marks who has done the payment"; "add this as F-012.1 so we can build it after this"), `docs/PROJECT_PLAN.md`, `docs/FEATURE_REGISTRY.md`, F-005 `01-requirements.md` (payments; BR-2, BR-3, BR-8, BR-9, AC-3.6, AC-3.7, section 5.1), F-004 BR-12 (bill numbers), F-003 US-11 (Excel import) and the flat label, F-010 (message "payment recorded"), ADR-010 (spreadsheets), ADR-011 (stacked branches), and the code of `PaymentService`, `PaymentRules`, `PaymentCreate`, `BillingLock`, `SpreadsheetReader`, `FlatBillingFacts`, `RolePermissions` as of commit `af40a9b`.

**Not checked:** no real bank statement was available. What banks print is taken from public descriptions of statement formats, not from a file of the society's bank (section 0.2, Q12).

**Notes of 2026-12-31 (architect, with the design):** this file was written before F-025 and the Phase 1 fix round. Section 13 at the end lists each point that no longer fits and its smallest correction. Where a criterion below carries the mark **[N-n]**, read it with note N-n. No story or criterion was added or removed.

**Notes of 2027-01-01 (architect, with section 13 of the design):** after the first half was built, three rules of US-4 were found to hide real money or to stop the second of two real payments. Notes **N-17 to N-23** at the end of section 13 say what is read differently. Each of them only makes HSP ask the Treasurer more often, except N-19 and the choice by hand in N-22. No story or criterion was added or removed.

**Notes of 2027-01-02 (architect, with section 19 of the design):** the security test showed that a remembered payer cannot be a sure sign. Notes **N-38 to N-41** in section 13.5 say what is read differently; AC-8.2 is the one criterion whose promise is taken back.

**How to read this file:** rules marked **[Qn]** rest on the recommended default of question Qn (section 10). **Default applied, product owner to review; no default is approved.** Everything else is a fixed requirement.

## 0. Scope, dependencies and overlaps

### 0.1 Scope in one view
| Part | Stories |
|---|---|
| Bank accounts of the society | US-1 |
| Upload a statement and tell HSP which column is what | US-2, US-3 |
| Never count money twice | US-4 |
| Suggest the flat for each line | US-5 |
| Check, correct, split, set aside | US-6 |
| Record the payments with receipts | US-7 |
| Remember who pays for which flat | US-8 |
| Corrections, and the list of statements | US-9, US-10 |
| Protection, privacy, audit, texts | US-11 |
| Proof that the matching is right | US-12 |

### 0.2 Dependencies (checked 2026-12-26)
| Needs | Why | State | Blocks? |
|---|---|---|---|
| F-003 Society structure | Flats, labels, owners and tenants; Excel reading was built here | Done, in the code | No |
| F-004 Billing, F-006 Extra charges | Bill numbers and dues that a payment settles | Done, in the code | No |
| F-005 Payments & dues | Recording, oldest-first settlement, receipts, reversal, reference check | Done, in the code | No |
| F-010 Notifications | "Payment recorded" message to residents | Done, in the code | No |
| Apache POI 6.0.1 check (F-012 US-2) | The upload reads Excel files from outside | Done in F-012 slice 0, not merged yet | Comes with F-012 |
| **F-012 Dashboard & reports** | Order given by the product owner ("build it after this"). F-012 also changes the dues and payments lists that this feature reads | **In development** (slice 1) | **Yes: start after F-012 is Done** |
| **Two real statements, made anonymous** | Only a real file shows what the bank prints | **Missing (product owner, Q12)** | Not the design. **Yes for the matching (US-5) and US-12** |
| F-013 Razorpay, F-025, F-026, an agreement with a bank, a payment gateway | — | — | **Not needed** |

### 0.3 Overlaps
| Feature | Line between the two |
|---|---|
| F-013 Online payments | Records payments made through Razorpay by itself. Razorpay pays the society in lump sums; such a line is not a flat payment and is set aside (AC-6.6) |
| F-022 Accounting | Bank reconciliation of the books stays there: balances, bank charges, interest, money paid out, cheques not yet cleared. F-022 can reuse the statement lines |
| F-012 | No new dashboard figure. "Received" goes up by itself, because the result is a normal payment |

## 1. Goal & business value
The Treasurer uploads the statement of the society's bank account. HSP finds the money that came in, says which flat most likely paid, and records all sure ones with one press: dues go down and receipts are made.
Business value: today he reads the statement line by line, finds the flat and types flat, amount, date and reference for every payment. For 100 flats that is about 100 forms a month, and a typing mistake puts money on the wrong flat.

**The rule above all others:** money is never put on a flat without a person seeing it first. A wrong match clears the dues of one family with the money of another. [Q1]

## 2. Roles affected
| Role | In F-012.1 |
|---|---|
| Society Admin, Treasurer | Everything in this feature (the same people who record payments today) [Q8] |
| Committee member | Nothing |
| Resident – Owner, Tenant | Nothing new: the payment, its receipt and the message appear as for a payment typed by hand |
| Family member | Nothing |
| Super Admin, Security guard | Not used |

**Words used in this document**
- **Statement:** a file with the transactions of one bank account, downloaded from the bank.
- **Line:** one transaction in which money **came in** (a credit). Money paid out is not a line.
- **Bank text:** the free text the bank prints for a transaction (narration, particulars, remarks).
- **Reference:** the UPI transaction number or UTR inside the bank text or in its own column.
- **UPI ID:** the payer's address such as `name@bank`.
- **Dues, live payment, advance, date received, flat label:** as in F-005 and F-003.

## 3. User stories & acceptance criteria
All screens are **web only** [Q11]. Amounts are INR with 2 decimals, dates dd-MMM-yyyy in Asia/Kolkata. "Not found" means the same answer as for an id that does not exist.

### US-1 Bank accounts of the society
As a Treasurer I want to name the society's bank accounts so that each statement belongs to the right one.
- **AC-1.1** Given "Bank statements", When I add a bank account, Then I enter a short name (e.g. "Saraswat current") and the last 4 digits of the account number. HSP never asks for the full number.
- **AC-1.2** Given an account with the same short name (ignoring case) exists, When I save, Then I see an error on the name.
- **AC-1.3** Given an account without statements, Then I can delete it. Given one with statements, Then I can only switch it off; it is no longer offered for a new upload.
- **AC-1.4** Given a society with one active account, When I upload, Then it is already chosen.

### US-2 Upload a statement and show HSP the columns
As a Treasurer I want to upload the file as I get it from the bank so that I do not have to rebuild it first.
- **AC-2.1** **[N-3]** Given an `.xlsx` or `.csv` file of at most 5 MB and 5,000 rows [Q2, Q13], When I upload it, Then **no payment is recorded** and I see how HSP read it: which row holds the headings, and which column is the date, the bank text, the money in, the money out, the reference and the balance.
- **AC-2.2** Given rows with bank name, address or account details above the headings, Then HSP finds the heading row by itself within the first 40 rows; if it cannot, I choose the row.
- **AC-2.3** Given HSP proposed a wrong column, Then I can change it and the first 10 lines on the screen change at once. Date, bank text and money in are required; the others are optional.
- **AC-2.4** Given a file with one amount column and a "Dr/Cr" column (or "Cr" behind the amount), Then I can choose that form and money in is read correctly.
- **AC-2.5** Given I confirmed the columns once for a bank account, When I upload the next file with the same headings, Then this step is skipped; I can still open and change it. Given the headings differ, Then I am asked again.
- **AC-2.6** Given an `.xls`, a PDF, a picture, a file with a password, an empty file, or a file over the limits, When I upload it, Then it is refused with a text that says what to do (for `.xls`: "Open the file in Excel and save it as .xlsx").
- **AC-2.7** Given the rows above the headings hold an account number whose last 4 digits are not those of the chosen account, Then I see a warning and must confirm before going on.

### US-3 Read the lines correctly
As a Treasurer I want to see that nothing was lost or misread so that I can trust the list.
- **AC-3.1** Given a file, Then only money that came in becomes a line. The screen shows how many rows were read, how many are money in with their sum, how many are money out, and how many were skipped with the reason (no date, total row, not readable).
- **AC-3.2** Given amounts such as `1,23,456.00`, `₹5,000`, `5000.5` or a number cell, Then they are read exactly to the paisa. An amount with more than 2 decimals, zero, or a minus sign in the money-in column is not a line; the row is shown as "not readable".
- **AC-3.3** Given a date as `03/04/2026`, Then it is always 3 April (day first). `03-04-26`, `03-Apr-2026`, `3 Apr 2026` and a date cell are read as well.
- **AC-3.4** Given the file has a balance and a money-out column, When the running balance does not add up between two rows, Then a warning names the first place, because rows may be missing. I can go on. It works for files with the oldest row first and with the newest row first.
- **AC-3.5** Given a cell with a formula, Then that row is "not readable"; no formula is ever worked out (ADR-010).
- **AC-3.6** Given a line dated in the future, or more than 365 days ago, Then it is shown as "Date not allowed" and cannot be recorded (the rule of F-005 AC-3.4).

### US-4 Never count money twice
As a Treasurer I want HSP to notice what is already in the books so that no payment is recorded twice.
- **AC-4.1** Given I upload the same file again, or a file whose period overlaps an earlier one of the same account, Then lines HSP already knows are not added again; the screen says how many were already known.
- **AC-4.2** **[N-19]** Given two real payments that look the same (same day, amount and text, no reference) are both in one file, Then both are lines. Uploading that file again adds none.
- **AC-4.3** **[N-17]** Given a live payment has the same reference, **whatever its mode**, and the same amount, Then the line is "Already recorded" with the receipt number and flat, and cannot be recorded. The same holds when several live payments with that reference add up to the amount.
- **AC-4.4** **[N-22]** Given a live payment has the same reference but another amount, Then the line is "Check" with the receipt number and both amounts.
- **AC-4.5** **[N-19]** Given no payment has that reference, but the suggested flat has a live payment of the same amount received within 3 days before or after the line, Then the line is "Check" with "Maybe already recorded: receipt …" and is not ticked.
- **AC-4.6** **[N-18]** Given the bank text holds the 6-digit number of a live cheque payment of the same amount, Then the line is "Already recorded".
- **AC-4.7** **[N-23]** Given someone records a payment by hand after the upload, When I open the statement again or press "Record", Then AC-4.3 to AC-4.6 are checked against the payments of that moment.

### US-5 Suggest the flat
As a Treasurer I want HSP to tell me who paid so that I only look at the unclear lines.
- **AC-5.1** Given a line, Then it has exactly one state: **Matched**, **Check**, **No match**, **Already recorded**, **Recorded**, **Set aside** or **Date not allowed**.
- **AC-5.2** Given a sure sign (BR-4) and every sure sign points to the same one flat, Then the line is "Matched" with that flat, and it shows **why** ("Flat A-302 in the bank text"). AC-4.4 and AC-4.5 go before this rule.
- **AC-5.3** **[N-9]** Given only weak signs (BR-5), or sure signs that point to different flats, Then the line is "Check" with up to 3 suggested flats, each with its reason. Nothing is chosen for me.
- **AC-5.4** Given no sign at all, Then the line is "No match".
- **AC-5.5** Given flats A-302 and B-302 and the text "MAINT 302", Then the line is "Check" with both.
- **AC-5.6** Given the digits 302 are only a part of the reference, a phone number, a UPI ID, an IFSC code or a longer number, Then they are not a sign.
- **AC-5.7** Given a matched line, Then I see the dues of the flat now and what the amount does: "settles all dues", "leaves ₹… open" or "₹… becomes advance". A different amount alone never changes "Matched".
- **AC-5.8** Given I change a flat, an owner or a bill after the upload, When I open the statement again, Then lines that are still open are matched again with the new data. Flats I chose by hand stay.

### US-6 Check and correct the lines
As a Treasurer I want to settle the unclear lines quickly so that the statement is finished in one sitting.
- **AC-6.1** **[N-12]** Given a statement, Then I see its lines with date, amount, payer, bank text, state, flat and reason; tabs with counts for "Matched", "Check", "No match", "Done" and "Set aside"; and a search in payer, text, reference and flat label. A line "Date not allowed" is under "No match".
- **AC-6.2** Given an open line, When I choose a flat by hand, Then the line is ready to record and shows "Chosen by <name>".
- **AC-6.3** Given one transfer pays for several flats, When I split the line, Then I give 2 to 10 flats an amount each; the sum must be exactly the amount of the line. Each part becomes its own payment with the same reference (F-005 BR-2) [Q4].
- **AC-6.4** Given HSP could not read a reference, Then I must type one before the line can be recorded (F-005 needs it for UPI and bank transfer).
- **AC-6.5** Given a line for a cheque or for cash paid in at the bank, Then HSP does not record it. For a cheque it offers the normal "Record payment" form with flat, amount, date and cheque number filled in, because the cheque date and the payer's bank are not in the statement [Q7].
- **AC-6.6** **[N-20]** Given a line that is not from a flat (interest, a deposit of cash already recorded, a gateway pay-out, rent of the hall), When I set it aside with a reason from a list (Interest, Cash or cheque already recorded, Payment gateway, Other income, Other), Then it leaves the open lines. I can bring it back.
- **AC-6.7** Given I stop half way, When I or another Treasurer comes back, Then every choice is still there [Q3].
- **AC-6.8** Given two people change the same line, Then the second save is refused with the existing "changed by someone else" text.

### US-7 Record the payments
As a Treasurer I want to record all sure payments with one press so that dues and receipts are up to date in minutes.
- **AC-7.1** Given the tab "Matched", Then all its lines are ticked, except a line that still needs a reference (AC-6.4). Lines of "Check" and "No match" are never ticked by HSP; they can be ticked once a flat is chosen by hand.
- **AC-7.2** **[N-5]** Given ticked lines, When I press "Record", Then I see before anything is saved: the number of payments, the total, the number of flats, and that residents get a message. I confirm once [Q1, Q6].
- **AC-7.3** Given I confirm, Then each line becomes a normal F-005 payment: oldest dues first, own receipt number, audit row and message to the residents, exactly as if it had been typed by hand (BR-7).
- **AC-7.4** Given one line cannot be recorded (the flat was deleted, the reference was used meanwhile, a rule of F-005), Then the others are recorded, and that line stays open with the reason. The result says how many worked and how many did not.
- **AC-7.5** Given I press twice, two Treasurers press together, or the connection is lost and I try again, Then every line is recorded at most once.
- **AC-7.6** **[N-4]** Given 500 lines are recorded, Then another person can still save a payment or a bill change meanwhile; because of this feature he never waits longer than the limit that exists today (3 seconds, then "Billing is busy").
- **AC-7.7** Given a recorded line, Then it shows its receipt number with a link, and the payment details show "From bank statement <account>, line of <date>".
- **AC-7.8** Given the server stops in the middle, When I open the statement again, Then the recorded lines are "Recorded", the others are open, and no payment exists without its line.

### US-8 Remember who pays for which flat
As a Treasurer I want HSP to learn from my choices so that next month there is less to check.
- **AC-8.1** **[N-7]** Given a line was recorded for exactly one flat and has a UPI ID, or else a payer name, Then HSP remembers "this payer → this flat", also when I had chosen the flat by hand [Q5].
- **AC-8.2** **[N-7, N-38]** Given the next statement has a line of the same payer, Then this is a sure sign (BR-4).
- **AC-8.3** Given one payer was recorded for two different flats, or by a split, Then it is only a weak sign for all of them.
- **AC-8.4** **[N-21]** Given an owner or a tenant of the flat started or ended after the payer was last used, Then it is only a weak sign until I confirm it again. *(A tenant who moved out may now pay for another flat.)*
- **AC-8.5** Given "Remembered payers", Then I see payer, flat and last use, can search, and can delete each one. A deleted one is not used again until the next recorded line.
- **AC-8.6** Given a payment from a statement is reversed as "Entered by mistake", Then the payer is forgotten for that flat.
- **AC-8.7** Given a payer was not used for 24 months, or the flat was deleted, Then it is deleted by itself.

### US-9 Corrections
As a Treasurer I want to undo a wrong match so that the money reaches the right flat.
- **AC-9.1** Given a payment that came from a line, When I reverse it as "Entered by mistake" (F-005 US-5), Then the line is open again as "Check" with "Receipt … was reversed", and I can record it for the right flat.
- **AC-9.2** Given it is reversed as "Cheque or payment failed", Then the line stays "Recorded" with the mark "Reversed" and is not offered again.
- **AC-9.3** Given a split line and one of its payments is reversed as "Entered by mistake", Then only that part is open again.
- **AC-9.4** Given a payment from a statement, Then it can be changed in no other way than any payment (F-005 BR-9).

### US-10 List of statements
As a Treasurer I want to see which statements were uploaded so that no month is forgotten.
- **AC-10.1** Given "Bank statements", Then I see per upload: account, period (first to last date), file name, who and when, number and sum of the lines, recorded, already recorded, set aside, still open; newest first, 20 per page, with a filter for the account.
- **AC-10.2** **[N-11]** Given days between two statements of an account are covered by no upload, Then the list shows "No statement for 01-Nov-2026 to 05-Nov-2026".
- **AC-10.3** Given a statement of which nothing was recorded, Then I can delete it with its lines. Given one with a recorded line, Then it cannot be deleted.
- **AC-10.4** Given lines are still open, Then the menu item "Bank statements" shows their number.

### US-11 Protection, privacy, audit and texts
As the product owner I want bank data to be handled with care so that nobody sees more than he must.
- **AC-11.1** Given any address of this feature, When a Committee member, Owner, Tenant, Family member or a person without a login calls it, Then it is refused; an id of another society is "not found".
- **AC-11.2** **[N-13]** Given an upload, Then the file itself is **not** kept. HSP keeps only the lines (money in). Money paid out and balances are read for AC-3.1 and AC-3.4 and then forgotten.
- **AC-11.3** Given a line is older than 12 months after its upload, Then its bank text, payer name and UPI ID are deleted; date, amount, reference, state and receipt stay, and AC-4.1 and AC-4.3 still work [Q3].
- **AC-11.4** Given a resident, Then no screen, receipt, message or answer shows him a bank text, a UPI ID or a remembered payer. "Received from" on his receipt is a name, as today.
- **AC-11.5** Given the server log, Then it holds no bank text, name, UPI ID, reference or amount of a line.
- **AC-11.6** Given the audit log, Then one row records each upload (account, period, counts), each "Record" press (counts, total), each line set aside or brought back, each deleted statement and each deleted payer. The payments write their own F-005 rows.
- **AC-11.7** Given a bank text such as `=1+1` or `<script>`, Then it is shown as plain text everywhere.
- **AC-11.8** **[N-3]** Given a person uploads again and again, Then uploads are limited to 30 an hour per person, refused ones counted; the server stays inside the memory proven for uploads (the design states how).
- **AC-11.9** Given English, Hindi or Marathi, Then all texts exist in the three languages in the same commit, and the screens work at 390 px and 1280 px. The bank text is shown as it is.

### US-12 Proof that the matching is right
As the product owner I want the matching measured before I trust it with money.
- **AC-12.1** Given a test set of at least 200 lines built from the anonymous real statements (Q12) and made-up ones, with the right flat written down by a person **before** the matching is run, When HSP matches it, Then **no line is "Matched" to a flat other than the one its text or remembered payer names**.
- **AC-12.2** Given the same set, Then the report states how many of the lines that carry a sure sign are "Matched"; at least 95 % is expected. Fewer is a finding, not a reason to loosen AC-12.1.
- **AC-12.3** Given the set, Then it holds at least: flat label with and without dash, bill number, same flat number in two wings, digits inside a reference and a phone number, a relative who pays, one payer for two flats, a part payment, an overpayment, the same payment typed by hand before, two equal lines on one day, cheque, cash, interest, gateway pay-out, NEFT, IMPS and UPI.
- **AC-12.4** Given the repository, Then it holds **no real** name, account number, UPI ID, phone number or reference.
- **AC-12.5** **[N-16]** Given 5,000 rows and 2,000 flats, Then the matched list appears within 30 seconds, and 500 payments are recorded within 120 seconds on the CI machine, with a progress display.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society and one bank account of it. |
| BR-2 | Only money that came in is used. HSP never records money paid out from a statement (expenses stay in F-007). |
| BR-3 | HSP suggests, a person records. There is no automatic recording, also not as a setting. [Q1] |
| BR-4 | **[N-10, N-22, N-38]** **Sure signs**, each a whole word in the bank text, ignoring case: (a) the number of a live bill, `2026-27/000123`, also with `-` or a space instead of `/`; (b) a flat label, `A-302`, also `A302`, `A 302`, `A/302`; (c) a remembered payer (US-8). The reference, UPI IDs, IFSC codes and phone numbers are taken out of the text before (a) and (b). |
| BR-5 | **[N-9, N-38]** **Weak signs:** (a) a flat number without its wing; (b) the payer's name equals the name of a current owner or tenant; (c) the amount equals the total dues of a flat; (d) a remembered payer in the cases of AC-8.3 and AC-8.4. Weak signs never add up to a sure one. |
| BR-6 | The amount never decides alone: many flats pay the same amount. |
| BR-7 | **[N-8]** The payment made from a line: flat = the chosen one; amount = the line (or its part); date received = the transaction date in the statement; mode = UPI when the bank text says UPI, else Bank transfer; reference = from the line, F-005 format (6 to 35 letters or digits); received from = the payer's name in the bank text, else the primary owner, and I can change it before recording; recorded by = the person who pressed "Record". |
| BR-8 | Because the transaction date counts, a payment made before the due date is on time, also when the statement is uploaded later (F-005 BR-6, BR-14). Late fees already billed are not taken back by themselves; the existing hint and waiver of F-005 apply. |
| BR-9 | A line is the same line when account, date, amount, reference and bank text are the same; equal lines within one file are counted (AC-4.2). |
| BR-10 | A line is recorded at most once. It opens again only by AC-9.1 and AC-9.3. |
| BR-11 | Payments from statements keep every rule of F-005: they are never changed or deleted, only reversed. |
| BR-12 | Money nobody can identify stays as an open line. HSP keeps no "suspense account"; that belongs to F-022. [Q9] |

### 4.1 Worked example (the tester repeats it)
Society with wings A and B; flats A-301, A-302, B-302. Dues ₹3,500.00 each. Raju Patil owns B-302. Names and numbers are made up.

| # | Date | Bank text | Money in | Expected |
|---|---|---|---|---|
| 1 | 03-Dec-2026 | UPI/CR/633700000001/SUNITA RAO/ABCD/sunita@bank/A-302 DEC | 3,500.00 | Matched A-302 (label); settles all dues |
| 2 | 03-Dec-2026 | UPI/CR/633700000002/RAJU PATIL/ABCD/raju@bank/MAINTENANCE | 3,500.00 | Check: B-302 (name), and the flats with dues of ₹3,500.00 |
| 3 | 04-Dec-2026 | UPI/CR/633700000302/ANIL S/ABCD/anil@bank/PAYMENT | 3,500.00 | Check by amount only; "302" in the reference is no sign |
| 4 | 04-Dec-2026 | NEFT CR ABCDN52026120400001 MEENA JOSHI FLAT 302 | 7,000.00 | Check: A-302 and B-302 |
| 5 | 05-Dec-2026 | INT.PD 01-09-2026 TO 30-11-2026 | 812.00 | No match; the Treasurer sets it aside as Interest |
| 6 | 06-Dec-2026 | CHQ DEP 004512 | 3,500.00 | Already recorded if the live cheque payment 004512 of ₹3,500.00 exists, else the normal form |

The Treasurer chooses B-302 for line 2 and records it. In January a line of `raju@bank` is "Matched B-302 (remembered payer)". **[N-38]**

## 4a. Permission table additions
| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Bank accounts, statements, lines, remembered payers | Yes | Yes | No | No | No | No |

No new permission is asked for: whoever may record payments may do this [Q8].

## 5. Data (business view)
| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Bank account: short name | Yes | 2 to 40 characters, unique in the society | No full account number |
| Bank account: last 4 digits | Yes | exactly 4 digits | |
| Bank account: columns | System | heading row and column per field | Remembered after AC-2.1 |
| Statement: file name, period, who, when, counts | System | | The file is not kept |
| Line: date, amount | Yes | AC-3.2, AC-3.3 | |
| Line: bank text | Yes | up to 500 characters, longer is cut | Deleted after 12 months |
| Line: reference | No | 6 to 35 letters or digits, capitals | Needed before recording |
| Line: payer name, UPI ID | No | up to 100 characters | Read from the bank text; deleted after 12 months |
| Line: state, flat(s) with amounts, reason, chosen by, receipt(s) | System / Treasurer | US-5, US-6 | |
| Set aside: reason | Yes, when set aside | list of AC-6.6; "Other" needs 5 to 200 characters | |
| Remembered payer: UPI ID or name, flat, last use | System | US-8 | |

## 6. Screens & flows
- **Web (Society Admin, Treasurer):** new menu item "Bank statements" beside "Payments".
  - **S-62 Bank statements:** list (US-10), "Upload statement", links to bank accounts (US-1) and remembered payers (US-8).
  - **S-63 Upload:** choose account and file → columns with the first 10 lines (first time only) → counts → "Continue".
  - **S-64 Statement:** the lines (US-6), "Record", result.
```
Saraswat current ··4821   01-Dec-2026 to 24-Dec-2026        96 lines  ₹3,41,250.00
[ Matched 71 ] [ Check 14 ] [ No match 5 ] [ Done 4 ] [ Set aside 2 ]
☑ 03-Dec  ₹3,500.00  SUNITA RAO   → A-302   Flat label in the text · settles all dues
☑ 03-Dec  ₹4,000.00  V KULKARNI   → A-105   Remembered payer · ₹500.00 becomes advance
                                    71 payments  ₹2,52,300.00   [ Record ]
```
- **Web (resident):** nothing new.
- **Mobile:** nothing new. The payments appear on the phone like any other [Q11].

## 7. Notifications
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| A line is recorded | As for every payment today (F-010, "payment recorded") | The residents of the flat who get it today | No new text [Q6] |

Nothing is sent for an upload, for open lines or for a line set aside.

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | A son abroad pays for his parents | No match or Check the first time, Matched after it (US-8) |
| E-2 | A tenant writes his old flat number after moving | The label is a sure sign, so the line is Matched to the old flat. Payer name and reason are shown; the Treasurer corrects it (US-9). A remembered payer for another flat makes it "Check" (AC-5.3) |
| E-3 | One transfer for two flats | Split (AC-6.3) |
| E-4 | A payment is returned by the bank some days later | Money out, not a line. The Treasurer reverses the payment as today |
| E-5 | The resident sent ₹1.00 as a test and then the rest | Two lines, two payments |
| E-6 | A bill run is going on | Lines that cannot be recorded stay open with "Billing is busy, try again" (AC-7.4) |
| E-7 | Overlapping files of the same account | AC-4.1 |
| E-8 | The bank changed the text of an old line in a later file | **[N-17]** It looks like a new line; the same reference makes it "Already recorded" (AC-4.3) |
| E-9 | A flat label that is also a common word or code | Only whole words count; the reason is always shown |
| E-10 | Money for a deleted flat | No match |
| E-11 | A cancelled bill's number in the text | No sign (BR-4 a: live bills only) |
| E-12 | The file has only money out | "No money came in in this file"; the statement is listed with 0 lines |
| E-13 | The same person pays through two UPI IDs | Two remembered payers for one flat |
| E-14 | Names in Devanagari or with initials | Shown as they are; a name that is not equal is no sign |
| E-15 | A Razorpay pay-out once F-013 exists | Set aside as "Payment gateway"; F-013 may do it by itself later |

## 9. Out of scope
- Recording without a person's confirmation; a direct connection to a bank; reading PDF statements, pictures or `.xls`.
- Bank reconciliation of the books, closing balances, bank charges, interest as income, expenses from money paid out, a suspense account, Tally export (F-022).
- Online payment and Razorpay (F-013). A UPI QR code on bills is a separate idea and not in the plan. It could raise the share of "Matched" lines, because the bill number could be filled in for the payer.
- Clearing of cheques (F-005 Q3 stays). Refunds. Messages to unknown payers.
- Phone screens for the upload. Matching by an outside service: no statement data leaves HSP.

## 10. Open questions (for product owner)
**None blocks the design. Default applied for each, product owner to review, none approved.** Please look first at Q1, Q10 and Q12.

| # | Question | Recommended default | Effect of the other answer |
|---|---|---|---|
| **Q1** | May HSP record sure matches without anybody pressing a button? | **No.** All sure lines are ticked; one press records them all | Faster by one press, but a wrong label or an old payer moves money unseen and sends a wrong receipt |
| Q2 | Which file types? | `.xlsx` and `.csv` | `.xls` and PDF need another reader and more safety work |
| Q3 | How long are lines kept? | Open work is kept; bank text and payer names are deleted 12 months after the upload | Shorter = less personal data; longer = easier to look up old lines |
| Q4 | Can one transfer be split over several flats? | Yes, up to 10 | Without it such lines are typed by hand |
| Q5 | Should HSP remember payers? | Yes, can be seen and deleted | Without it the same unclear lines come back every month |
| Q6 | Do residents get the usual message for each payment? | Yes, as today; the number of payments is shown before | "No" for old statements needs an extra choice on the screen |
| Q7 | Cheques and cash in the statement? | Not recorded from the statement; matched with what was typed, else the normal form | A cheque needs its date and bank, which the statement does not have |
| Q8 | Who may do it? | Society Admin and Treasurer | — |
| Q9 | Money nobody can identify? | Stays as an open line, with a number in the menu | A suspense account belongs to F-022 |
| **Q10** | Where in the order, and does the Phase 1 sign-off wait for it? | After F-012 and **before F-025** (login codes by e-mail); it is part of Phase 1 and M1 | F-025 is needed before the first real user, so building F-012.1 first moves that day back. Turn the two round if a real society comes soon |
| Q11 | On the phone too? | No, web only, like the flat import | — |
| **Q12** | Which banks do the first societies use, and can you get two real statements (`.xlsx` or `.csv`)? | Needed before the matching is built. Names, account numbers, UPI IDs, phone numbers and references replaced by made-up ones of the same form. **Never put a real statement into the repository** | Without them AC-12.1 is proven with made-up lines only, and the report must say so |
| Q13 | Limits of a file? | 5 MB and 5,000 rows | — |

## 11. Reuse notes
| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Record a payment, receipt, settlement, message, audit | `PaymentService`, `PaymentRules`, `DuesLedger`, `NumberSeries` (F-005) | Reuse, no second way to write money | Build rule: one writer of the ledger |
| "At most once" | `Idempotency-Key` / `RequestKeys` | Reuse | AC-7.5 |
| "Reference already used" | F-005 AC-3.6 | Extend | Today it compares inside one mode; AC-4.3 needs all modes |
| Read `.xlsx` safely | `SpreadsheetReader` (ADR-010) | Reuse / extend | Only place that may read Excel. No reader for `.csv` was found |
| Read the upload | `UploadBytes.read` | Reuse | Build rule |
| Upload screen, file checks | flat import page (F-003) | Extend into a general part | Same steps: file → check → confirm |
| List, filters, tabs, texts, amounts | `ListPage`, `formatInr`, the payments list | Reuse | |
| Flats, labels, primary owner | `FlatBillingFacts` | Reuse / extend | Current tenant names may be missing |
| Dues of a flat now | dues list and flat account (F-005, changed by F-012) | Reuse | Same figure as on the dues list |
| Matching of lines, statement lines, bank accounts, remembered payers | none found in the registry or in `com.hsp.billing` | New | — |

**Notes for the architect** (facts and traps, no design): (1) ADR-010 point 5 stores nothing at a preview; this feature must keep the lines, so say why it differs. (2) Saving 5,000 opening balances held the billing lock for about 224 s (B-062); AC-7.6 forbids that here. (3) A cheque payment needs cheque date and bank in form, code and database, hence AC-6.5. (4) A payment has no field for its origin today (AC-7.7). (5) Limits and memory of uploads were proven for three addresses; this is a new one (AC-11.8). (6) Bank texts and UPI IDs are personal data of people who may not live in the society. (7) AC-11.3 deletes the text that BR-9 compares, so something else must recognise the line afterwards; a plain hash of a short text can be guessed (B-075).

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| "uploading the bank statement" | US-1, US-2, US-3, US-10 |
| "auto marks who has done the payment" | US-5, US-7, US-8 (with one confirming press, Q1) |
| No wrong or double marks | US-4, US-6, US-9, US-12 |
| "add this as F-012.1 so we can build it after this" | Plan row F-012.1; section 0.2; Q10 |
| "BA verifies the dependencies" | Sections 0.2 and 0.3 |
| "requirements, and list it down" | Sections 3 to 8 |
| CLAUDE.md rule 8 (security), F-003 T-34 (texts) | US-11 |

## 13. Notes of 2026-12-31 (architect): what changed since this file was written

The numbers are the ones of `02-design.md` section 0 (C-n there = N-n here). **Default applied, product owner to review** for N-7 to N-11 (questions Q14 to Q20 of the design, section 11.6).

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-1 | Section 0.2, Q10, plan row | F-012, F-025 and the Phase 1 fix round are merged. F-012.1 is the next feature and is planned in Phase 2 by the Manager. The sentences "part of Phase 1 and M1" and "before F-025" are out of date | Q10 is answered by events |
| N-2 | Section 6 | S-62 is a screen of F-025 | S-63 Bank statements, S-64 Upload, S-65 Statement, S-66 Bank accounts, S-67 Remembered payers |
| N-3 | AC-2.1, AC-11.8 | Limits of heavy requests are counted per person and society for all servers (B-004); a statement needs the file twice, once to look and once to save | 60 sends of a file in an hour per person (= 30 statements), 240 per society, refused ones counted; one file is read at a time per server |
| N-4 | AC-7.6, note 2 of section 11 | B-062 is closed (chunks of 500). Only 3 requests of a society wait for the billing lock, the next is refused at once (B-120) | The criterion stays; the recording gives the lock back after each line and pauses for others |
| N-5 | AC-7.2, AC-7.5 | A request body is at most 64 KB; one person has 4 requests at work | The ticks are kept on the server; one press starts a run that goes on in steps of 25 lines |
| N-6 | Section 11, `SpreadsheetReader` | It reads only HSP's own template | A second way in for files HSP did not make (ADR-010, remark of 2026-12-31) |
| N-7 | AC-8.1, AC-8.2 | A general reader cannot know for sure which part of a bank text is the name | A UPI ID is remembered as a sure sign, a name as a weak sign only (Q16) |
| N-8 | BR-7 | The same; the name is printed on a resident's receipt | "Received from" is the primary owner; the name from the bank text can be taken with one press (Q17) |
| N-9 | BR-5 (c), AC-5.3 | Many flats often owe the same amount | The amount is a sign on its own only when at most 3 flats owe exactly it (Q14) |
| N-10 | BR-4 (b) | A wing code may be digits only | `A302` and `A 302` count only when a letter meets a digit; otherwise `-` or `/` is needed (Q15) |
| N-11 | AC-10.2 | HSP knows the first and last row of a file, not the period asked for | Text: "No lines between … and …. Check that no statement is missing." (Q19) |
| N-12 | AC-6.1 | After 12 months text and payer are deleted (AC-11.3) | Such a line is found by reference and flat only |
| N-13 | AC-11.2 | A file name from a bank often holds the account number | The file name is kept with runs of 5 or more digits masked |
| N-14 | Section 11, "Reference already used" | A line gets its mode from a word in the bank text | For the form of F-005, UPI and Bank transfer become one space of references (Q20) |
| N-16 | AC-12.5 | Nothing is measured; the pause of N-4 costs time on purpose | The criterion stays; a longer time on CI is a finding |

Also new since 2026-12-31: the product owner decided "go with one general reader" (no code for a single bank, no outside service, no AI; PDF and `.xls` not in the first version), and a made-up sample statement with the expected result of each line is in `samples/`. It is not a real bank file; Q12 stays open.

### 13.1 Notes of 2027-01-01 (architect): what the first half of the build showed

The reasons, the alternatives and the exact rules are in `02-design.md` section 13. **Default applied, product owner to review** (questions Q21 to Q25 there, section 13.10); none blocks.

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-17 | AC-4.3, E-8 | A "reference" is not always unique: it can be the payer's account number in the text, or a column in which the bank writes the same words on many rows. Read as written, the next equal payment is "Already recorded" and nobody is asked | The same reference and amount make a line "Already recorded" only against a payment typed by hand that was received within 3 days of the line, and only when no other line has that reference. In every other case the line is "Check" with the receipt or the other line shown. A line whose text the bank changed (E-8) is therefore asked when its first form was recorded from a statement |
| N-18 | AC-4.6 | The check looked at neither the date nor the kind of the line: an old cheque with the same number and amount hid a new one, and a six-digit word in any text could hide a transfer | "Already recorded" only for a cheque line whose cheque payment was received from 100 days before to 3 days after it; otherwise "Check" with the receipt. The bank of the cheque is not in a statement and is not compared |
| N-19 | AC-4.2, AC-4.5 | Of two real equal payments in one file the second went to "Check" as soon as the first was recorded, and failed in the same run | A payment that HSP recorded from another line of the **same statement** is no reason for AC-4.5. A payment typed by hand, and one from a line of another statement, still are |
| N-20 | AC-6.6 | There was no plain way to answer "Maybe already recorded" with "yes" | A sixth reason, "Already recorded", offered as one press on a line with such a hint |
| N-21 | AC-8.4 | "After the payer was last used" left the same day open, and did not say which day "last used" is | A change on the same day counts. "Last used" is the bank date of the latest recorded line, not the day of recording |
| N-22 | BR-4 (b), AC-4.4, AC-6.2 | `B 302` behind a name is an initial and a number; `A/C 101` is an account; `A-101 & 102` is money for two flats; `A-101-B` may be another flat. And a line with a hint about its reference could never be made ready by a choice | These four forms are no sure sign; the line is "Check". A choice by hand makes every "Check" line ready (AC-6.2), the hint stays visible; only a payment recorded after the choice asks again |
| N-23 | AC-4.7, US-9 | A line that was "Already recorded" because of a payment typed by hand stayed so after that payment was reversed | "Already recorded" is checked again like an open line, and the line is "Check" at once when its payment is reversed |

### 13.2 Notes of 2027-01-01 (architect), second round: what the second half of the build showed

The reasons and the exact rules are in `02-design.md` section 14. **Default applied, product owner to review** (questions Q26 to Q29 there, section 14.9); none blocks.

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-24 | AC-7.6 | Cancelling a bill and changing the billing set-up did not wait for the billing lock (F-004), so during a long recording they were refused at the press | "A bill change" is a cancellation or a change of the billing set-up. These wait up to 3 seconds, as payments do. Starting a bill run is not a bill change: it still answers "Billing is busy" at once |
| N-25 | AC-9.1 | After "Entered by mistake" the next matching would tick the line for the same flat again | The line stays "Check" until a person chooses. The flat HSP would propose is shown as a suggestion only |
| N-26 | AC-8.6 | More than 12 months after the upload the texts of the line are deleted (AC-11.3), so the payer of the reversed payment cannot be named any more | Then every remembered payer of that flat is forgotten. They are learnt again with their next recorded line |
| N-27 | BR-4 (b), AC-7.4 | `A/C101` and `S/B302` are accounts, `M. B 302` may be two initials, `101 & A-102` is money for two flats. And a fault of the server at one line stopped a run for good | These forms are no sure sign; the line is "Check". A line with such a fault is marked "could not be recorded" and skipped, and the run stops there until the Treasurer presses "Continue" |

### 13.3 Notes of 2027-01-02 (architect), third round: what the screens and the measurement showed

The reasons and the exact rules are in `02-design.md` section 15. **Default applied, product owner to review** (questions Q30 to Q33 there, section 15.10); none blocks, and none is a question about money without a safe default.

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-28 | AC-7.6 | While the largest statement was matched or saved and a receipt was reversed in the same seconds, a payment could be answered "Billing is busy" | Because of a matching or a saving no payment waits. The reversal itself waits until the matching or saving has ended and is not refused because of it (Q30) |
| N-29 | AC-6.5 | The filled "Record payment" form of a cheque got amount, day and cheque number through the address of the page, where the history of the browser keeps them | The form is filled inside the tab where "Record cheque" was pressed. The address holds only the flat, and no address fills the form. In a new tab the form is empty (Q31) |
| N-30 | AC-7.2, AC-7.5 | The recording goes on only while the page of the statement is open | The page says: leaving stops the recording, what is recorded stays, and "Record" goes on with the rest (Q32) |
| N-31 | AC-4.1, AC-10.2 | A file whose lines are all known | It is kept as a statement without lines, so that its days are not shown as a gap. The screen says so before and after saving, and the statement can be deleted (Q33) |

### 13.4 Notes of 2027-01-02 (architect), fourth round: what the tester's lines showed

The reasons and the exact rules are in `02-design.md` section 16. **Default applied, product owner to review** (questions Q34 to Q40 there, section 16.15); none blocks. Q34 and Q35 are the careful defaults the product owner asked for (O-1 and O-2 of `04-test-report.md`). Every one of them only asks the Treasurer more often; no payment is recorded, changed or left out by either answer.

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-32 | BR-4 (a), (b), AC-5.2, AC-5.3, AC-5.6 | Three readers in a row found texts in which a label was wrongly a sure sign: inside a cut or wrapped UPI ID, beside a second flat written in a form nobody had listed, behind the letters of "A / C". A rule that lists what must ask leaves the next form sure | The rule is turned round. A flat label or a bill number is a sure sign only when (1) the label stands whole, with nothing hanging on it and a known kind of thing on each side, and (2) HSP can say of every other piece of the text what it is: no second label, no number that could be a flat or a bill, no other wing, no piece of a UPI ID. Everything else is "Check" with the flat of the label as the first suggestion and the reason "the bank text holds more that HSP cannot read for sure". N-22 and N-27 are cases of this rule. Of 135 made-up lines that were sure, 126 stay sure (Q37, Q38) |
| N-33 | BR-4 (b), N-10 | In a society whose wings are numbers, `1-12`, `11-12` and `2-3` are also a date, a period or a time (O-1) | Such a label is a sure sign only behind the word "flat" (or "room", "unit"), or when the flat number has three or more digits and is not a year (Q34) |
| N-34 | BR-2, AC-5.2 | Money of the society itself that came back ("REV", "RETURN", "REFUND") named the flat it had been sent to and was matched as a payment of that flat (O-2) | A line with such a word is never "Matched" by HSP; the flat is suggested with the reason "the bank text says that money came back" (Q35) |
| N-35 | AC-5.2, AC-8.3 | A remembered payer stayed "Matched" to his flat when the text named another wing or another flat number (O-3) | Then the line is "Check". Words and numbers that name no flat do not change a remembered payer (Q36) |
| N-36 | AC-4.3, AC-4.4, AC-4.6, N-14, N-17 | A bank writes zeros or letters in front of a reference (`0000633700000501`, `UTR633700000302`); a person types it without them. The two were not recognised as one transfer | References that differ only in zeros in front are the same one everywhere: for "Already recorded", for two lines of one file, and in the form "Record payment" of F-005. References that are equal except for letters in front are never "Already recorded" by themselves: the line is "Check" with the receipt, and the form of F-005 asks as it does for a used reference. Nothing that is stored is changed; a cheque number keeps its zeros and is compared as six digits (Q39) |
| N-37 | AC-6.5, Q7 | A UPI transfer whose remark held the word "clearing" was taken for a cheque | The first word of the text that says what the line is (a cheque word, a cash word, or UPI, NEFT, IMPS, RTGS) decides |

O-5 of the test report (a date written with the year first, one amount column with plus and minus) stays as built: such rows are shown with their reason and are not read (Q40, backlog B-147).

### 13.5 Notes of 2027-01-02 (architect), fifth round: what the security test showed

The reasons and the exact rules are in `02-design.md` section 19. **Default applied, product owner to review** (questions Q48 to Q50 there, section 19.9); none blocks. Q48 is the one to look at: it takes away something that US-8 promised, because it cannot be given safely with what HSP knows today.

| Note | Where | What is different now | Smallest correction |
|---|---|---|---|
| N-38 | AC-8.2, BR-4 (c), BR-5 (d), the last sentence of 4.1 | A remembered payer was a sure sign, so a line was ticked because an earlier line had been recorded for that flat. HSP cannot know from a bank text who wrote which part of it; a remembered payer could be made wrong, and the money of one family was then ticked for the flat of another (SEC-1 of `05-security-report.md`) | **A remembered payer is a hint and never a sure sign.** The line is "Check" with the flat of the payer suggested, and a flat that the text names by the name of an owner or tenant in front of it; a person chooses. Only a whole flat label or a live bill number in the text of the line itself ticks a line. Learning, AC-8.1 and AC-8.3 to AC-8.7 stay as they are. In 4.1 the line of January is "Check" with B-302 first (Q48) |
| N-39 | AC-8.5 | The list "Remembered payers" said "Sure" or "Only a hint" | It says "Suggested first" or "One hint among others", and the text above the list says that a remembered payer never ticks a line |
| N-40 | AC-2.6, AC-3.x (limits of a file, Q13) | A file could be inside every limit and still hold more than the server can take, or take very long to read (SEC-2, SEC-3) | Two more limits, each with the refusal and the text that exist: what all cells of a file hold together, and the time of reading. A workbook with more than 20 sheets is refused. The flat import (F-003) gets the same limits (Q49) |
| N-41 | AC-2.2, AC-2.5 | A heading with characters that cannot be seen could be looked at and not saved (SEC-5) | Headings are cleaned as every other cell; such a file is saved, and its columns are found again next time |

B-155 (a remembered payer that may tick again, with something that only the bank or the society can have written) is a proposal for the backlog (Q50).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (stacked on `feature/F-012-admin-dashboard-reports`, ADR-011; base `housing_society_1` once F-012 is merged) |
| **Ready to start?** | ❌ No: waiting on F-012 being Done (order of the product owner). `01-requirements.md` is complete |
| **Command** | After F-012 is Done: `/next-step F-012.1` (→ architect) |
| **Waiting on you** | Q12: two real bank statements, made anonymous, before the matching is built. Please also look at Q1 (one press, no recording by itself) and Q10 (before F-025). The defaults are OK to use for the design; none is approved |

**Copy-paste prompt (when F-012 is Done):**
> Use the **architect** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012.1) → `01-requirements.md` → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md`, `ADR-013`, `ADR-015`, `ADR-017`, `ADR-018` → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-26).
> 2. Work on branch `feature/F-012.1-bank-statement-payments` (`git switch feature/F-012.1-bank-statement-payments`, only with a clean working tree). Then bring in the finished F-012: `git fetch origin` and `git merge origin/housing_society_1` (or the F-012 branch, if its pull request is not merged yet). Never commit to `housing_society_1`.
> 3. Check before starting: F-012 is Done in the plan after that merge, F-012.1 is "Requirements done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: design F-012.1 → deliver `docs/features/F-012.1-bank-statement-payments/02-design.md`, committed and pushed on the feature branch.
> 5. Focus on: US-1 to US-12, all 77 ACs, and the seven notes for the architect in section 11. Reuse: `PaymentService`, `PaymentRules`, `RequestKeys`, `SpreadsheetReader`, `UploadBytes.read`, `FlatBillingFacts`, the flat import page, `ListPage`. Watch out: no second way to write money; the billing lock is never held for the whole batch (AC-7.6); there is no `.csv` reader yet; the lines are kept although ADR-010 keeps nothing at a preview; bank texts are personal data and must not reach a log or a resident.
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
