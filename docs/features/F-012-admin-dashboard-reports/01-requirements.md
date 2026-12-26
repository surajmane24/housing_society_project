# F-012 Admin dashboard & reports: Requirements
**Author:** business-analyst · **Date:** 2026-12-26 · **Version:** 1

**Added 2026-12-26 by the architect (no AC changed):** questions Q22 and Q23 in section 10, both with the default applied, product owner to review, not approved. The refinements RF-1 to RF-7 are in `02-design.md` section 0.5.

**Inputs:** `docs/PROJECT_PLAN.md` (row F-012 with its eight entry conditions; backlog B-078, B-079, B-080, B-021, B-004, B-006, B-007, B-045; Phase 1 phase-end checks), `docs/FEATURE_REGISTRY.md`, ADR-010 (spreadsheets), ADR-014 (PDF), the requirements of F-005 (payments and dues), F-007 (expenses) and F-009 (complaints, also the model for the form), `HANDOFF.md` (manager → business-analyst, 2026-12-26 11:17), and the code named in sections 11 and 13 (`ExpenseFigures`, `ComplaintFigures`, `DuesListService`, `BillController`, `PaymentController`, `RolePermissions`, `menu.ts`, `ci.yml`).

**Standing decisions of the product owner that apply here**
- Web and mobile are built together. Web is verified with screenshots, mobile with automated tests only; device checks wait until the web app is complete and are never reported as passed (2026-12-11).
- Only Critical and High security findings and Critical or Major defects block a sign-off (ADR-008).
- New English texts get Hindi and Marathi texts in the same commit (F-003 T-34 rule).
- **For F-012 (2026-12-26):** run without stopping; for each business question the recommended default is used and recorded as **"Default applied, product owner to review"**; development starts with B-078, B-079 and B-080. **No default is approved.** Rules marked **[Qn]** rest on question Qn of section 10; the product owner can still change them, at the latest before the developer starts the story concerned. **No question is blocking: every question has a safe default.**

## 0. Scope in one view
The plan row: "Collection vs pending, expense vs income, defaulters list, complaint stats, export to Excel/PDF", with eight entry conditions.

| Part | Stories |
|---|---|
| Carry-over, first developer task: B-078, B-079, B-080 | US-1 |
| Spreadsheet limits checked again with Apache POI 6.0.1 (entry condition 5) | US-2 |
| The dashboard: who sees which part, the month, links to the lists | US-3 |
| Collection against pending | US-4 |
| Expense against income | US-5 |
| Defaulters list | US-6 |
| Complaint figures and statistics | US-7 |
| Reports as Excel and as PDF | US-8, US-9 |
| The payments and the expenses list as Excel | US-10 |
| Safe exports: harmless cells, audit row, limits, memory | US-11 |
| The dashboard on the phone | US-12 |
| Protection, isolation, one source per figure, texts | US-13 |

Nothing else is added. Tempting extras are listed in section 9.

**What is new in F-012, and what is not**
1. **F-012 adds no new business data.** It writes nothing but audit rows. Every figure is read from what F-004 to F-009 already store.
2. **F-012 builds no second list.** The defaulters list is the dues list of F-005 (S-27) with "Overdue only". The expense summary is S-48 of F-007. The complaint numbers are the ones above "All complaints" (F-009 AC-6.4). F-012 adds the dashboard, two report pages, and the exports.
3. **Names and debts leave HSP for the first time as a file** (the dues list as Excel and PDF). That is why US-11 exists.

## 1. Goal & business value
The committee opens one page and sees how the society stands: what was billed and what came in this month, what all flats still owe, what was spent, which flats are overdue, and how many complaints wait. Each number leads to the list behind it. The Treasurer downloads the reports as Excel or PDF for the committee meeting and the auditor.
Business value: today the Treasurer opens five lists and adds numbers up by hand before every meeting, and copies the dues list into a spreadsheet to follow up. With F-012 the numbers are in one place, they are the same numbers as in the lists, and the files are made by HSP.

## 2. Roles affected
| Role | In F-012 |
|---|---|
| Society Admin | Sees the whole dashboard and both reports; may make every export |
| Treasurer | Sees the money parts (bills, money received, dues, expenses) and the money report; exports them. **Sees no complaint figure** (F-009 Q2) [Q2] |
| Committee member | Sees the complaint part and the complaint statistics; exports the statistics. **Sees no money figure** (F-004 Q4, F-005 Q13, F-007 Q1) [Q2, Q3] |
| Resident – Owner, Tenant, Family member | **Nothing.** No dashboard, no report, no export [Q17] |
| System | Nothing: no job, no stored figure, no message |
| Super Admin, Security guard | Not used |

A person with several roles has the union, as everywhere: a person who is Treasurer and Committee member sees both parts.

**Words used in this document**
- **Month:** a calendar month in Asia/Kolkata. **Financial year:** 1 April to 31 March.
- **Live bill:** a bill that is not cancelled, monthly or one-time (F-004, F-006). **Bill date:** the day the bill was made.
- **Live payment:** a payment with status Recorded (F-005). **Date received:** the day the society got the money.
- **Billed:** the sum of the totals of live bills, by bill date.
- **Received:** the sum of live payments, by date received. In this document "income" means Received [Q1].
- **Spent:** the sum of counted expenses (Recorded or Approved), by expense date (F-007 BR-11).
- **Total dues, Overdue, Advance:** as in F-005 (flat dues, BR-6, BR-4), for all flats together, **as on today**.
- **Overdue flat:** a flat whose overdue amount is above ₹0.00 today. The **defaulters list** is the list of overdue flats [Q4].
- **Period figure:** a figure of a month or a financial year. **Today figure:** a figure of this moment; it has no month.
- "Not found" means the same answer as for an id that does not exist. "CI machine" means the GitHub Actions runner.

## 3. User stories & acceptance criteria
Every AC applies to **web and mobile** unless it says "(web)" or "(mobile)" or section 6 puts the screen on one platform [Q12]. On mobile, "Then" is proven by automated tests. Amounts are INR with 2 decimals, shown with `formatInr`; dates dd-MMM-yyyy and times in Asia/Kolkata (IST).

### US-1 Carry-over: CI time and downloads, the slow key test, the time-zone fault of a test (B-078, B-079, B-080)
As the product owner I want the three open items of the F-009 sign-off closed before any F-012 code, so that the build F-012 stands on is reliable. **These are the first developer tasks. No F-012 code is committed before AC-1.1 to AC-1.11 are met.**

*Part A: CI (B-078)*
- **AC-1.1** Given the CI workflow, Then the time limit of the backend job is 30 minutes (it was 20). The limits of the other jobs do not change.
- **AC-1.2** Given the backend job, Then the build dependencies are downloaded in a step of their own, before any test starts, and this step is tried again up to 3 times with a pause when a download fails (for example when Maven Central answers 429). The test step is never repeated by itself: a test that fails stays red.
- **AC-1.3** Given the backlog asks to "look at splitting the job", Then the developer writes into the dev notes how long the parts of the backend job took in the last 10 green runs, and whether the job is split, with the reason. If it is split: every test still runs exactly once for each push (the number of tests run in CI is the same before and after), and a pull request needs every part to be green.

*Part B: the key test (B-079)*
- **AC-1.4** Given `packages/shared/i18n/keys.test.ts`, Then the list of all keys is built once for a run of the file, not once for each key. **The limit of 5 seconds is not raised.** The test checks the same keys as before (the number of checked keys is the same before and after), and a key that is missing in one language still fails it; the developer shows this once by taking a key away and writes the result into the dev notes.
- **AC-1.5** Given the changed test, Then it passes 10 times in a row on the developer's computer while another test run is active, and the dev notes hold its time before and after.

*Part C: the time-zone fault (B-080)*
- **AC-1.6** Given `ComplaintWeeklySummaryIT` has run, Then the time zone of the JVM is the one from before the test, and no database connection that was opened while the zone was changed is used by a later test.
- **AC-1.7** Given a JVM whose time zone is Asia/Kolkata, When `ComplaintWeeklySummaryIT` runs first and the 11 tests of notices and of the message gate that were red run after it, Then all are green. The dev notes show the same order red before the fix and green after it. A repeatable way to run this check exists (a command in the README or a short CI step), because CI runs in UTC and cannot see the fault by itself.
- **AC-1.8** Given the other backend tests, Then the developer lists in the dev notes every test that changes the time zone of the JVM, and each of them gives the zone and the connections back in the same way.
- **AC-1.9** Given the backlog asks to "look at sending these times with their zone" (`NotificationStore` sends times as text without a zone), Then the developer writes down what he found. The code is changed only if it needs no migration, changes nothing a running server writes (shown by a test in UTC and in Asia/Kolkata), and every notification test passes without a change. Otherwise he proposes a backlog item to the Manager and changes nothing.

*Order and ground rules*
- **AC-1.10** Given the three parts, Then each has its own commit or commits, the CI run of the last one is green, and all of this happens **before the first commit with F-012 code**. The dev notes list the commits in order.
- **AC-1.11** Given the existing automated tests, Then they pass without a change, except the tests US-1 changes on purpose; each changed test is listed in the dev notes with the reason, and none is removed, skipped or weakened.

### US-2 The spreadsheet limits hold with Apache POI 6.0.1
As the product owner I want the guards of the spreadsheet code checked again on the new major version of the library, so that no export is built on a guard that silently stopped working (entry condition 5). **This story is done before the first task that adds an export.**
- **AC-2.1** Given Apache POI 6.0.1, Then every existing test of the reader limits passes without a change: file size, the unpacked size of a zip file (40 parts, 6 MiB a part, 8 MiB in all), a file with a password, an `.xls` file renamed to `.xlsx`, outside entities in the XML, formula cells (flagged, never worked out), hidden rows and merged cells. The dev notes list the tests with their results.
- **AC-2.2** Given a text that starts with `=`, `+`, `-`, `@`, a tab or a carriage return, When `SpreadsheetWriter` writes it with POI 6.0.1, Then a test that reads the written file back finds a text cell with exactly the same value and the "quote prefix" style, and finds no formula cell anywhere in the file.
- **AC-2.3** Given the build, Then the rule "Apache POI only in `com.hsp.common.spreadsheet`" is green, `log4j-core` is not among the dependencies, and the dependency scan of CI is green.
- **AC-2.4** Given the flat import and export of F-003, Then they work as before: an exported file imports again (F-003 AC-12.3), and the existing tests and the browser flow of the import are green without a change.
- **AC-2.5** Given ADR-010, Then it has a dated remark: the version 6.0.1, what was checked, and every limit that behaves differently from 5.x.
- **AC-2.6** Given the security stage of F-012, Then the security tester repeats AC-2.1 and AC-2.2 with his own files and writes the result into `05-security-report.md`.
- **AC-2.7** Given one of these guards no longer holds with 6.0.1, Then it is repaired before any export story starts. If it cannot be repaired in the spreadsheet component, the developer stops and reports to the Manager; no export is built meanwhile.

### US-3 The dashboard: who sees which part
As a member of the committee I want one page with the figures of my field so that I see how the society stands without opening five lists.
- **AC-3.1** Given I am a Society Admin, When I open "Dashboard" (web and phone), Then I see three parts in this order: **Bills and collections** (US-4, US-6), **Income and expenses** (US-5), **Complaints** (US-7), with the figures of section 4.1.
- **AC-3.2** Given I am a Treasurer and not a Committee member, Then I see "Bills and collections" and "Income and expenses". The part "Complaints" is not there: no heading, no zero, no lock. The answer of the server holds no complaint figure. [Q2]
- **AC-3.3** Given I am a Committee member and neither Society Admin nor Treasurer, Then I see only "Complaints". The answer of the server holds no amount and no count of bills, payments, dues or expenses. [Q2, Q3]
- **AC-3.4** Given I hold two roles (for example Treasurer and Committee member), Then I see the parts of both.
- **AC-3.5** Given I am an Owner, Tenant or Family member without a committee role, Then there is no "Dashboard" and no "Reports" in the menu on web or phone, the pages show "You do not have access", and the server refuses every dashboard, report and export address with 403. [Q17]
- **AC-3.6** Given any address that gives a figure, a report or a file, Then the server checks the permission of the person who asks for exactly that part: a Treasurer who asks for the complaint figures gets 403, a Committee member who asks for a money figure or a money file gets 403. Hiding on the screen is never the only guard. All of this is in the permission matrix test for the six roles and for the unions of AC-3.4.
- **AC-3.7** Given the dashboard, Then a month chooser shows the **current month** (Asia/Kolkata) and lets me choose any month from 59 months before it up to the current month. A month in the future or further back is refused by the server (400). The period figures follow the month; the today figures do not and carry the line "As on <date, time>". [Q6]
- **AC-3.8** Given the server clock is 31-Dec-2026 23:50 IST, Then the current month is December 2026; at 01-Jan-2027 00:10 IST it is January 2027. Tested on a machine in UTC.
- **AC-3.9** Given a figure that has a list (column "Same number on" of section 4.1), Then it is a link. A press opens that list with the filters set, and the summary of the list shows **exactly the same number**, to the paisa and to the row. A browser test follows every link once for one set of data.
- **AC-3.10** Given a payment, bill, expense or complaint was entered, changed, reversed or cancelled, When I open or reload the dashboard, Then the figures show the present state. No figure is stored; nothing can go stale.
- **AC-3.11** Given a society without bills, payments, expenses or complaints, Then every amount is ₹0.00, every count is 0, and nothing fails.
- **AC-3.12** Given one part cannot be loaded, Then that part shows the standard message with "Try again" and the other parts stay.
- **AC-3.13** Given a society with 2,000 flats with 24 bills each, 20,000 expenses and 50,000 complaints, When I open the dashboard for any month, Then every part appears within 3 seconds on the CI machine.

### US-4 Collection against pending
As a Treasurer I want to see what was billed, what was received and what is still owed so that I can report the collection to the committee.
- **AC-4.1** Given a month, Then **Billed** is the sum of the totals of all live bills whose **bill date** lies in that month, shown as one amount and split into "Monthly bills" and "One-time charges". [Q7]
- **AC-4.2** Given the rules of Billed, Then: a cancelled bill is not counted; a late-fee line counts with the bill that carries it; a waived late fee does not lower Billed (the bill total does not change, F-005 AC-12.1); opening dues are not in Billed (they are not a bill).
- **AC-4.3** Given the November bills are generated late, on 02-Dec-2026, Then they count in Billed of **December** 2026. So that the link of AC-3.9 works, the bills list (S-24) gets the filter "Bill date from / to"; its summary with that filter is the figure.
- **AC-4.4** Given a month, Then **Received** is the sum of all live payments whose **date received** lies in that month, whatever the money settled: opening dues, bills, late fees, one-time charges, or an advance. A reversed payment is in no month. An opening advance is not a payment and is not counted.
- **AC-4.5** Given a payment recorded on 02-Jan-2027 with the date received 31-Dec-2026, Then it is in Received of December 2026. Given a December payment is reversed on 05-Jan-2027, Then Received of December is lower from that moment.
- **AC-4.6** Given a month, Then "Still outstanding of these bills" is the outstanding sum, today, of the bills of AC-4.1; it equals the outstanding sum of the bills list with the same filter.
- **AC-4.7** Given today, Then the dashboard shows as today figures: **Total dues** with the number of flats that owe, **Overdue** with the number of overdue flats, and **Advances held** with the number of flats. They equal the summary of the dues list (S-27) without a filter, with "Overdue only", and in the view "flats with an advance".
- **AC-4.8** Given these figures, Then the page says in one line: "Total dues is what all flats owe today, from every month and from before HSP. It is not Billed minus Received of one month." HSP shows no figure "Billed minus Received". [Q8]
- **AC-4.9** (web) Given the report "Collections and expenses" (S-60) for a financial year, Then I see one row for each month from April up to the current month (all twelve for a past year) with Billed and Received, and a total row. Each cell equals the dashboard figure of that month, and the total row is exactly the sum of its rows. Below the table I read the today figures of AC-4.7.
- **AC-4.10** Given a bill dated 31-Mar-2027 and one dated 01-Apr-2027, Then they are in the financial years 2026-27 and 2027-28; the same holds for payments by date received.
- **AC-4.11** Given the worked example of F-005 section 4.1 (flat A-302, no other flat), When I look on 01-Feb-2027, Then: December 2026 Billed ₹3,837.50, Received ₹2,000.00; January 2027 Billed ₹3,837.50, Received ₹4,000.00; February 2027 Billed ₹3,891.12, Received ₹0.00; year so far Billed ₹11,566.12, Received ₹6,000.00; Total dues ₹7,066.12 (1 flat), Overdue ₹3,175.00 (1 flat), Advances held ₹0.00. On 02-Jan-2027, before the cheque is reversed, Received of December was ₹7,000.00. An automated test repeats this.

### US-5 Expense against income
As a Treasurer I want to see what came in beside what went out so that the committee knows whether the collections cover the spending.
- **AC-5.1** Given a month, Then **Spent** is the sum of the counted expenses (Recorded, Approved) whose expense date lies in that month. It equals the total of the expense summary S-48 for that month.
- **AC-5.2** Given the month has expenses that wait for approval, Then they are shown apart ("Waiting for approval: 1, ₹12,500.00") and are **not** in Spent. Rejected and cancelled expenses are in no figure.
- **AC-5.3** Given the part "Income and expenses", Then the income figure is **Received** of US-4 under the label "Received from flats", with the line "Income that is not recorded in HSP (for example bank interest) is not included." [Q1, Q18]
- **AC-5.4** Given Received and Spent of a month, Then "Received minus spent" is their exact difference. A negative value is shown with a minus sign (−₹12,000.00), never by colour alone. HSP does not call it profit, surplus or balance.
- **AC-5.5** (web) Given the report S-60, Then each month row also has Spent and "Received minus spent", and so has the total row.
- **AC-5.6** Given a month (dashboard) or a financial year (web, S-60), Then "Spent by category" has one row for each category with counted expenses (number, amount) and a total that equals Spent. A row of a month leads to the expenses list with that month, that category and the counted statuses (F-007 AC-7.4).
- **AC-5.7** Given the example of F-007 AC-7.1 and AC-7.2 for December 2026, Then Spent is ₹63,450.75 (Electricity ₹18,450.75, Security ₹45,000.00) and "Waiting for approval" shows 1, ₹12,500.00. With Received ₹2,000.00 "Received minus spent" is −₹61,450.75.
- **AC-5.8** Given a person who may see dues but not expenses, or expenses but not dues (not possible with the roles of today; possible after B-006), Then the answer of the server holds only the figures he may see; a figure that needs both ("Received minus spent") is left out.
- **AC-5.9** Given an expense typed in on 02-Jan-2027 with the expense date 31-Dec-2026, Then it is in Spent of December 2026 (F-007 AC-7.6).

### US-6 Defaulters list
As a Treasurer I want the flats with dues past the due date, with amounts and how long, so that I can follow up and bring the list to the committee.
- **AC-6.1** Given the part "Bills and collections", Then under "Overdue" I see four rows by the days overdue of the oldest due of a flat: **1 to 30**, **31 to 60**, **61 to 90**, **over 90**, each with the number of flats and their overdue amount. The four rows add up to the Overdue figure and the number of overdue flats of AC-4.7.
- **AC-6.2** Given a press on "Overdue" or on one of the four rows, Then the dues list (S-27) opens with "Overdue only" and that row's days filter, and shows exactly that many flats and that amount. **This list is the defaulters list. F-012 builds no second list.**
- **AC-6.3** Given the rule who is on the list, Then it is the rule of F-005 (BR-6, AC-9.5): a flat is on it when its overdue amount is above ₹0.00 today. A bill whose due date is today is not overdue; opening dues are overdue from the day after the "As on" date; a flat that owes only bills not yet due is not on it; a flat with an advance is never on it. There is no smallest amount and no smallest number of days. [Q4]
- **AC-6.4** Given the dashboard, the list with "Overdue only" and the files, Then the heading is "Overdue dues (defaulters list)", with the line: "HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide." [Q4]
- **AC-6.5** Given a flat without an owner, Then it is on the list with an empty owner. Given a flat that was sold, Then it is on the list once, with the present primary owner (dues stay with the flat, F-005 BR-1).
- **AC-6.6** Given a flat with several overdue bills, Then it is one row and counts once in every number of flats.
- **AC-6.7** Given a Committee member or a resident, Then the list, its numbers and its files are refused (403), as the dues list is today.

### US-7 Complaint figures and statistics
As a handler I want the numbers of the helpdesk on the dashboard and by category so that the committee sees where problems are.
- **AC-7.1** Given I may handle complaints, Then the part "Complaints" shows the numbers of now: Open, In progress, Resolved and waiting for the resident, Past target, Unassigned, and the average rating of the last 90 days. They are **the same numbers** as above "All complaints" (F-009 AC-6.4), from the same place on the server. A press on a number opens "All complaints" with the matching filter.
- **AC-7.2** Given the chosen month, Then I also see **Raised** (complaints whose raising moment lies in the month, Asia/Kolkata) and **Closed** (complaints whose closing moment lies in the month), the second split by how they were closed: confirmed by the resident, closed automatically, withdrawn by the resident.
- **AC-7.3** (web) Given the report "Complaint statistics" (S-61) for a month or a financial year, Then I see one row for each of the 11 categories, also those with 0: "Raised in the period" and "of these not closed today", and a total row. A press on a "Raised" number opens "All complaints" with that category and the raised-from and raised-to days, and the list shows that many complaints.
- **AC-7.4** (web) Given the same report, Then I see the figures of AC-7.2 for the period and "Ratings given in the period: 4.2 (38 ratings)" or "No ratings in this period"; the average has one decimal, rounded half up, as in F-009.
- **AC-7.5** Given the rules of counting, Then every complaint of the society counts once: about a flat or a common area, withdrawn ones, ones whose text was taken away, ones raised by people who have left. A complaint whose category was changed counts in the category it has now.
- **AC-7.6** Given any complaint figure, statistic or file of F-012, Then it holds counts, categories and the rating average only: **no name, no flat, no title, no text, no handler**. There are no statistics per handler and none per flat. [Q16]
- **AC-7.7** Given a complaint raised on 31-Dec-2026 at 23:50 IST and one on 01-Jan-2027 at 00:10 IST, Then the first is in December 2026 and the second in January 2027. Tested on a machine in UTC.
- **AC-7.8** Given a Treasurer who is not a handler, Then every complaint figure and the statistics are refused (403). Given the code, Then `ComplaintFigures` stays the only place that counts complaints; the new counts are added there.
- **AC-7.9** Given a society with 50,000 complaints, Then the report of a financial year appears within 3 seconds on the CI machine.

### US-8 Reports as Excel (web)
As a Treasurer or handler I want the reports as an Excel file so that I can work with the numbers and send them to the committee or the auditor.
- **AC-8.1** (web) Given the report S-60 for a financial year, When I press "Download Excel", Then I get an `.xlsx` file with the month table (AC-4.9, AC-5.5), "Spent by category" of the year (AC-5.6) and the today figures (AC-4.7, AC-6.1). Its first rows say: society name, name of the report, period, "Made on <date, time> IST by <my name>", and the two lines of AC-4.8 and AC-5.3.
- **AC-8.2** Given any Excel file of F-012, Then its figures equal the screen at the moment the file was made, to the paisa. Amounts are number cells with two decimals, so they can be added up in Excel; total rows hold values written by HSP; **no cell holds a formula**.
- **AC-8.3** (web) Given the dues list (S-27) with any filters (wing, "Overdue only", days, search, or the view "flats with an advance"), When I press "Export", Then the Excel file holds **all** flats that match, not only the page shown, in the order of the list, with the columns Flat, Wing, Primary owner, Opening dues, Bills outstanding, Total dues, Overdue amount, Oldest due date, Days overdue (for the advance view: Flat, Wing, Primary owner, Advance). The summary rows (number of flats, total dues, total overdue) equal the summary of the list.
- **AC-8.4** Given the dues file, Then it holds **no mobile number, no e-mail address, and no name other than the primary owner's** (no co-owner, tenant or family member). [Q5]
- **AC-8.5** (web) Given the report S-61, When I press "Download Excel", Then the file holds the tables and figures of AC-7.1 to AC-7.4 and nothing else (AC-7.6).
- **AC-8.6** Given a download, Then the file name is `HSP-<report>-<period>-<day made>.xlsx`, for example `HSP-overdue-dues-2026-12-26.xlsx` or `HSP-collections-and-expenses-2026-27-2026-12-26.xlsx`, with the day in Asia/Kolkata and safe characters only. The society name is not in the file name.
- **AC-8.7** Given filters were set, Then the first rows of the file name them (wing, "Overdue only: Yes", days, the search text), so that nobody takes a filtered file for the whole list.
- **AC-8.8** Given nothing matches, Then the file is still made, with its first rows and the line "No rows match".
- **AC-8.9** Given the labels of the file (headings, column names, notes), Then they are in English whatever my language is; names and other typed texts appear as they were typed. Dates are shown as dd-MMM-yyyy. [Q9]

### US-9 Reports as PDF (web)
As a Treasurer or handler I want the same reports as a PDF so that I can print them or put them into the minutes unchanged.
- **AC-9.1** (web) Given S-60, S-61 or the dues list S-27, When I press "Download PDF", Then I get an A4 PDF with the same content as the Excel file of US-8, made by the existing PDF component. Every page has the society name, the name of the report, the period, "Made on <date, time> IST by <name>" and "Page x of y". The file name follows AC-8.6 with `.pdf`.
- **AC-9.2** Given amounts and names, Then amounts appear as `₹1,05,000.50` (Indian grouping) and names in Devanagari are readable (no empty boxes).
- **AC-9.3** Given a typed text such as `<b>A & B</b>` or `<img src="http://example.test/x">` in a name, Then the PDF shows exactly these characters, formats nothing, holds no link, and the server calls no outside address (as F-005 AC-13.4).
- **AC-9.4** Given a dues list of 2,000 flats, Then the table goes on over the pages, the column headings are repeated on each page, no row is split, and the PDF is ready within 20 seconds on the CI machine.
- **AC-9.5** Given more than 2,000 rows, Then no PDF is made and I read "This list is too long for a PDF. Use Excel." [Q19]
- **AC-9.6** Given every PDF of F-012 that holds names, Then it ends with the line "Names in scripts other than Latin and Devanagari appear as ? in this PDF. The Excel file shows them." (ADR-014).

### US-10 The payments list and the expenses list as Excel (web)
As a Treasurer I want the payments and the expenses of a period as Excel so that the auditor gets the registers without my copying them (left to F-012 by F-005 section 9 and F-007 section 9). [Q11]
- **AC-10.1** (web) Given the payments list (S-30) with "date received from" and "to" set and at most 366 days apart, When I press "Export", Then the Excel file holds all payments that match the filters of the list, with the columns Receipt number, Receipt date, Date received, Flat, Received from, Mode, Reference or cheque number, Cheque date, Bank, Amount, Status, Reversal kind, Reversed on, Remark. Without both dates, or with more than 366 days, I am asked to set the period and no file is made.
- **AC-10.2** Given the payments file, Then reversed payments are listed and marked and are not in the total; the total row and the number of live payments equal the summary of the list (F-005 AC-6.2). The file holds no mobile number, no e-mail address and no allocation rows.
- **AC-10.3** (web) Given the expenses list (S-45) for a month or a financial year, When I press "Export", Then the Excel file holds all expenses that match the filters of the list, with the columns Expense date, Category, Paid to, Amount, Description, Bill number, Payment mode, Payment reference, Status, Number of files. The total row is the sum of the counted expenses among them and equals the sum of the list (F-007 AC-3.2).
- **AC-10.4** Given the expenses file, Then it holds no bill file, no picture and no address of a file.
- **AC-10.5** Given more than 50,000 payments or more than 20,000 expenses match, Then no file is made and I am asked to choose a shorter period. [Q19]
- **AC-10.6** Given the permissions, Then the payments export needs the right to see dues and payments, the expenses export the right to see expenses; everybody else gets 403 and sees no button.
- **AC-10.7** Given both files, Then AC-8.2 and AC-8.6 to AC-8.9 apply to them, and every rule of US-11.

### US-11 Safe exports: harmless cells, audit row, limits, memory
As the product owner I want every file that leaves HSP to be harmless, traceable and bounded, so that an export can neither attack the person who opens it, nor leak unseen, nor bring the server down.
- **AC-11.1** Given a typed text that starts with `=`, `+`, `-`, `@`, a tab or a carriage return (for example `=1+1`, `=HYPERLINK("http://example.test","x")`, `+1`, `-2+3`, `@SUM(A1)`) in any text that can reach a file (society name, wing, flat label, owner name, "Received from", remark, bank, reference, vendor, description, bill number, search text), When the Excel file is opened, Then the cell shows exactly the typed characters and works nothing out: it is a text cell with the quote prefix and the unchanged value. For each Excel file one test puts such a value into **every** text column and reads the file back; the test finds the text columns by itself, so a column added later is covered.
- **AC-11.2** Given the exports of F-012, Then the only formats are `.xlsx` and `.pdf`. **There is no CSV export**; an address asked for another format answers 400. If a CSV is ever added, it needs the same rule for a leading `=`, `+`, `-`, `@`, tab and carriage return first. [Q10]
- **AC-11.3** Given a file was made and sent, Then exactly one audit row `EXPORT` exists: who, when, which report or list, the format, the period and the filters as codes (wing, days, statuses, "search used: yes or no"), and the number of rows. It holds **no name, no amount, no flat label and no search text**. An export that was refused or failed writes no row. This holds for every file of US-8, US-9 and US-10, also for the files without names. [Q21]
- **AC-11.4** Given F-012, Then it neither shows nor exports the audit log. B-021 therefore stays where the Manager planned it (the first feature that shows or exports the audit log), and AC-11.3 keeps free text out of the new rows.
- **AC-11.5** Given an export address, Then the server checks the same permission as for the screen the file comes from, at every request; a file never holds a row of another society; the answer is sent as a download that the browser must not keep or guess the kind of (the existing download answer).
- **AC-11.6** Given a file, Then it is made at the moment of the request from the stored data and is **not kept** on the server or in the file storage; no address gives a file without a login, and no address stays valid for later.
- **AC-11.7** Given an export of mine is still being made, When I ask for another one, Then it is refused with "Your last export is still being made. Please wait." Two presses on the button give one file.
- **AC-11.8** Given I made 30 exports within the last hour, When I ask for the 31st, Then it is refused with the existing text for too many requests and the waiting time. [Q19]
- **AC-11.9** Given the design, Then it states for each export the largest file that can be made (rows and size) and how many exports one server makes at the same moment; a request above that waits a short time or is refused with a clear text, and never ends in a server error (entry condition 8).
- **AC-11.10** Given a server with the memory the README states (heap + 1,200 MB, `MALLOC_ARENA_MAX=2`), When the largest allowed export of each kind is made again and again, as many at once as the design allows, for at least 15 minutes **while the upload load of the load tool runs**, Then no export and no upload answers 500, the server is not stopped, and the highest memory use stays at or below 90 % of the limit (mark P3 of the load tool). The developer records the run before the handoff to the tester. The 120-minute run is repeated only if the upload path, its limits or the number of pictures at a time change.
- **AC-11.11** Given the server log, Then an export writes at most the kind of file, ids and the number of rows: no name, no amount and no content of the file.

### US-12 The dashboard on the phone
As a member of the committee I want the dashboard in the phone app so that I have the figures in a meeting.
- **AC-12.1** (mobile) Given the phone app, Then "Dashboard" shows the same parts by the same rules as on the web (AC-3.1 to AC-3.5), with the month chooser, and the same figures for the same data (the same answer of the server).
- **AC-12.2** (mobile) Given a figure, Then it is a link where the phone has the list with the needed filter: Total dues and Overdue lead to the dues list, the complaint numbers of now to "All complaints". Every other figure is shown without a link.
- **AC-12.3** (mobile) Given the phone app, Then it has no "Reports" and no export button [Q12]. The server decides by permission only, so the web app in the browser of a phone can still export.
- **AC-12.4** (mobile) Given a width of 390 px, Then every amount is shown whole (₹99,99,999.99 is not cut) and long labels in Hindi and Marathi wrap. Proven by automated tests; the check on a real phone is DC-16 and is not passed.

### US-13 Protection, isolation, one source per figure, texts
As the product owner I want the reports protected like the data behind them and never in disagreement with it.
- **AC-13.1** Given a user of society A, When he asks for any figure, report or file, Then it holds only data of society A; the same as `hsp_app` bound to A. A test uses two societies with different figures.
- **AC-13.2** Given the design needs a new table (none is expected), Then it has row-level security, policy and grants in the same migration and an entry in `RlsInventoryIT`.
- **AC-13.3** Given the actions of section 4a, Then they are in the permission matrix test for all six roles and the unions; a refused role gets 403 and no menu item and no button.
- **AC-13.4** Given any amount in the API, Then it is a decimal string. Every sum is made exactly, never with floating point: amounts ₹0.10, ₹0.20 and ₹1,234.56 give ₹1,234.86 on the dashboard, in the report and in both files.
- **AC-13.5** Given the rule "one figure has one source" (entry condition 4), Then one automated test builds a society with opening dues, an opening advance, monthly and one-time bills, a cancelled bill, a late fee and a waived late fee, a reversed payment, an advance, expenses in every status and complaints in every status, and compares **every** figure of section 4.1 with the summary of the list in its last column; then it reverses a payment, cancels a bill and cancels an expense and compares again.
- **AC-13.6** Given every new screen text and error text, Then it exists in English, Hindi and Marathi (drafts, B-024). [Q20]
- **AC-13.7** (web) Given the screens S-59 to S-61 and the changed lists, Then screenshots exist at 1280 px and 390 px in English, Hindi and Marathi; nothing scrolls sideways at 390 px except a wide table inside its own frame; no raw text key is visible.
- **AC-13.8** Given the screens, Then every figure has a label in words, a link says where it leads, tables have column headings, and nothing is told by colour alone.
- **AC-13.9** Given the existing automated tests of the other features, Then they pass without a change; a test that must change is listed in the dev notes with the reason, and none is removed or weakened.
- **AC-13.10** (web) Given the browser test of F-012, Then it covers: a Treasurer opens the dashboard, follows a link and finds the same number, exports the dues list as Excel, and the test opens the file and finds the same total; a Committee member sees the complaint part only; an Owner has no "Dashboard" in the menu.

## 3a. Deferred device checks (mobile)
| ID | What | Stories |
|---|---|---|
| DC-16 (new) | On an Android phone and the iPhone 13: the dashboard is readable for a Society Admin, a Treasurer and a Committee member (amounts in ₹ with Indian grouping not cut, Hindi and Marathi labels wrap), the month can be changed, the links to the dues list and to "All complaints" open the list with the filter | US-12 |
Not passed until run (B-007). The Manager adds DC-16 to B-007. Nothing of F-012 was or can be tried on a real phone now.

## 4. Business rules
| ID | Rule |
|---|---|
| BR-1 | Everything belongs to one society (ADR-012). F-012 reads; it writes only audit rows. It changes no bill, payment, due, expense or complaint. |
| BR-2 | Who sees what: section 4a, **the permissions of today** [Q2, Q3]. Money (bills, money received, dues, expenses): Society Admin and Treasurer. Complaints: Society Admin and Committee member. Residents: nothing. Checked on the server for each part and each file. |
| BR-3 | **One figure has one source.** A number on the dashboard, in a report and in a file is the number of the list it leads to (section 4.1). Expenses are added up only by `ExpenseFigures`, complaints are counted only by `ComplaintFigures`, and bills, payments and dues by the sums the lists of F-004 and F-005 already show. Nobody adds the same thing up a second time. |
| BR-4 | No figure is stored. Every figure is worked out when it is asked for. A figure of a past month can change later (a payment entered late or reversed, a bill cancelled, an expense corrected); there is no closing of a month or a year (F-022). A file says when it was made. |
| BR-5 | **Periods** are worked out in Asia/Kolkata: a bill by its bill date, a payment by its date received, an expense by its expense date, a complaint by the moment it was raised or closed. Month, or financial year (April to March). Today figures have no period. [Q6, Q7] |
| BR-6 | **Income is money received** (live payments), not bills issued [Q1]. Billed is shown beside it and is never called income. |
| BR-7 | **Defaulters list** = flats with an overdue amount above ₹0.00 today (F-005 BR-6), with the days overdue of the oldest due. HSP does not decide who is a defaulter in the legal sense. [Q4] |
| BR-8 | Formats: Excel (`.xlsx`) and PDF for the reports and the dues list; Excel only for the payments and the expenses list; no CSV. Files have English labels. [Q9, Q10, Q11] |
| BR-9 | A file holds what its screen shows to the person who asks, never more: no mobile number, no e-mail address, in the dues file no name besides the primary owner, in complaint files no name at all. [Q5, Q16] |
| BR-10 | Every text cell of an Excel file is harmless when opened (AC-11.1). Every text in a PDF is shown as text (ADR-014). |
| BR-11 | Every export that was sent leaves one audit row without names, amounts or search text (AC-11.3). |
| BR-12 | Limits [Q19]: payments export at most 366 days and 50,000 rows; expenses export at most one financial year and 20,000 rows; PDF at most 2,000 rows; one export of a person at a time; 30 exports of a person in an hour. A file is made on request and not kept. |
| BR-13 | Exports and reports are on the web only; the dashboard is on web and phone. [Q12] |
| BR-14 | F-012 sends no message (no push, no e-mail, no inbox item). [Q13] |
| BR-15 | Free text follows F-003 BR-15 and is always shown as text. |

### 4.1 The figures, exactly
Each figure: what is counted, what is not, its period, its one source, and the list that shows the same number.

| # | Figure | Counted | Not counted | Period | Source (the only one) | Same number on |
|---|---|---|---|---|---|---|
| F1 | **Billed** (and its parts "Monthly bills", "One-time charges") | Totals of live bills, with their late-fee lines | Cancelled bills; opening dues; a waived late fee does not lower it | Month or financial year of the **bill date** | The sum of the bills list | Bills list S-24: "Bill date from / to" (new filter), status live, optionally the kind: sum of live bills |
| F2 | **Still outstanding of these bills** | Outstanding today of the bills of F1 (total − late fee waived − money allocated) | Cancelled bills; opening dues | Bills of the period, state of today | The outstanding sum of the bills list | Bills list S-24 with the same filter: outstanding sum |
| F3 | **Received** ("Received from flats") | Live payments of every mode, whatever they settled, an advance included | Reversed payments (in no month, also when reversed later); opening advances; income outside HSP | Month or financial year of the **date received** | The sum of the payments list | Payments list S-30: date received from / to, status Recorded: sum and number of live payments |
| F4 | **Total dues**, number of flats that owe | Outstanding opening dues + outstanding of all live bills, monthly and one-time, late fees included | Advances (not set off: a flat never has both, F-005 BR-4); cancelled bills; waived late fees | Today | The summary of the dues list | Dues list S-27 without a filter: number of flats, total dues |
| F5 | **Overdue**, number of overdue flats; the four rows by days | The part of F4 whose due date is before today; opening dues from the day after the "As on" date; days of the oldest due of the flat | Dues that are due today or later | Today | The summary of the dues list | Dues list S-27 with "Overdue only" (and the days filter): number of flats, total overdue |
| F6 | **Advances held**, number of flats | Money of flats not allocated to any due, opening advances included | — | Today | The summary of the dues list | Dues list S-27, view "flats with an advance": total advance |
| F7 | **Spent** | Counted expenses (Recorded, Approved), full amount, taxes included | Waiting for approval, Rejected, Cancelled | Month or financial year of the **expense date** | `ExpenseFigures` | Expense summary S-48 (total of the month, month row of the year); expenses list S-45 with month and counted statuses |
| F8 | **Spent by category** | F7 by category | as F7 | as F7 | `ExpenseFigures` | S-48 category rows; S-45 with month, category, counted statuses |
| F9 | **Waiting for approval** (number, amount) | Expenses with that status | Everything else; never part of F7 | Month of the expense date | `ExpenseFigures` | S-48 line "Waiting for approval"; S-45 with month and that status |
| F10 | **Received minus spent** | F3 − F7 of the same period, exact, may be negative | — | Month or financial year | Worked out from F3 and F7, nothing new is added up | — (S-60 shows both parts) |
| F11 | Complaints **now**: Open, In progress, Resolved and waiting, Past target, Unassigned, average rating of 90 days | As F-009 AC-6.4, every complaint of the society | — | Today (rating: last 90 days) | `ComplaintFigures` | "All complaints" S-58: the numbers above the list and the list behind each |
| F12 | Complaints **raised**, in all and by category; "of these not closed today" | Every complaint by the moment it was raised, withdrawn ones included, in the category it has now | — | Month or financial year of the raising moment | `ComplaintFigures` (extended) | "All complaints" S-58 (web) with raised from / to and the category (and the statuses not closed) |
| F13 | Complaints **closed**, by how (confirmed, automatically, withdrawn) | Every complaint by the moment it was closed | Resolved but not closed | Month or financial year of the closing moment | `ComplaintFigures` (extended) | None: the list has no filter by closing day. The figure is on the dashboard and S-61 only |
| F14 | **Ratings given** (average, number) | Ratings by the moment they were given | Complaints without a rating | Month or financial year | `ComplaintFigures` (extended) | None for the average; it is on S-61 only |

Not shown anywhere in F-012, on purpose: "Billed minus Received" [Q8]; dues as they stood at the end of a past month (needs the ledger, F-022); a percentage "collected"; any figure per person.

## 4a. Permission table additions
The business view; the architect decides whether these are new permissions or the existing ones (D-4). [Q2, Q3, Q5]

| Action | Society Admin | Treasurer | Committee member | Owner | Tenant | Family member |
|---|---|---|---|---|---|---|
| Open the dashboard | Yes | Yes | Yes | No | No | No |
| Dashboard part "Bills and collections" (F1 to F6); report S-60 Billed and Received; its files | Yes | Yes | No | No | No | No |
| Dashboard part "Income and expenses" (F7 to F10); report S-60 Spent; its files | Yes | Yes | No | No | No | No |
| Dashboard part "Complaints" (F11 to F13); report S-61 (F11 to F14); its files | Yes | No | Yes | No | No | No |
| Export the dues list (defaulters list) as Excel or PDF | Yes | Yes | No | No | No | No |
| Export the payments list as Excel | Yes | Yes | No | No | No | No |
| Export the expenses list as Excel | Yes | Yes | No | No | No | No |

A person with several roles has the union. The new bills-list filter "Bill date from / to" follows the right of the bills list (unchanged).

## 5. Data (business view)
F-012 stores nothing new except audit rows. What a person can set:

| Field | Required | Validation / format | Notes |
|---|---|---|---|
| Month (dashboard, S-61) | Yes | A month from 59 months before the current month up to the current month (Asia/Kolkata) | Default: the current month |
| Financial year (S-60, S-61) | Yes | A financial year that touches the same 60 months | Default: the current financial year |
| Format of a file | Yes | Excel or PDF, by the button; PDF only where section 6 offers it | Anything else is refused |
| Filters of an exported list | As the list | The filters of S-27, S-30, S-45 as they are; S-30 needs both dates, at most 366 days | The file holds all rows that match |
| Bill date from / to (new filter of S-24) | No | Two days, "from" not after "to" | Needed for F1 and F2 |

**What each file holds**
| File | Content | Never in it |
|---|---|---|
| Collections and expenses (Excel, PDF) | First rows (AC-8.1); months with Billed, Received, Spent, Received minus spent; Spent by category; today figures F4 to F6 with the four rows of F5 | Any name, flat or single payment |
| Overdue dues / dues list (Excel, PDF) | First rows with the filters; one row per flat (AC-8.3); summary rows | Mobile number, e-mail, names besides the primary owner, single bills |
| Complaint statistics (Excel, PDF) | First rows; F11 to F14, F12 by category | Any name, flat, title, text, handler |
| Payments (Excel) | First rows with the filters; one row per payment (AC-10.1); total row | Mobile number, e-mail, allocation rows |
| Expenses (Excel) | First rows with the filters; one row per expense (AC-10.3); total row | Bill files, pictures, file addresses |

**Audit row of an export:** who, when, report or list, format, period, filters as codes, number of rows (AC-11.3).

## 6. Screens & flows
New screens continue after F-009 (S-55 to S-58).

| ID | Screen | Who | Platform | Content |
|---|---|---|---|---|
| S-59 | Dashboard | Society Admin, Treasurer, Committee member (each his parts) | Web, mobile | US-3 to US-7, US-12 |
| S-60 | Report "Collections and expenses" | Society Admin, Treasurer | Web | AC-4.9, AC-5.5, AC-5.6; "Download Excel", "Download PDF" |
| S-61 | Report "Complaint statistics" | Society Admin, Committee member | Web | AC-7.3, AC-7.4; "Download Excel", "Download PDF" |
| S-24 | Bills (extended) | as F-004 | Web | + filter "Bill date from / to" (AC-4.3) |
| S-27 | Dues (extended) | Society Admin, Treasurer | Web | + heading and line of AC-6.4 when "Overdue only" is set; "Export" (Excel), "Download PDF" |
| S-30 | Payments (extended) | Society Admin, Treasurer | Web | + "Export" (Excel) |
| S-45 | Expenses (extended) | Society Admin, Treasurer | Web | + "Export" (Excel) |

- Web (admin): menu items "Dashboard" (for whoever sees at least one part) and "Reports" (web only; S-60 and S-61 by permission). The home page stays as it is. [Q15]
- Web (resident): nothing.
- Mobile: "Dashboard" only (S-59). No reports, no export.

```
S-59 Dashboard (web, Society Admin)                         Month [December 2026 v]

BILLS AND COLLECTIONS                                       As on 26-Dec-2026, 11:40 AM
December 2026
  Billed                    ₹7,71,337.50 >     Monthly bills ₹7,21,337.50 · One-time charges ₹50,000.00
  Still outstanding of these bills   ₹2,10,500.00 >
  Received from flats       ₹6,02,300.00 >
Today
  Total dues                ₹4,85,120.00 >     61 flats
  Overdue (defaulters list) ₹2,74,620.00 >     37 flats
     1 to 30 days    21 flats   ₹96,400.00 >      61 to 90 days    4 flats   ₹38,220.00 >
     31 to 60 days    9 flats   ₹71,000.00 >      over 90 days     3 flats   ₹69,000.00 >
  Advances held             ₹18,400.00 >       6 flats
Total dues is what all flats owe today, from every month and from before HSP.
It is not Billed minus Received of one month.

INCOME AND EXPENSES · December 2026
  Received from flats       ₹6,02,300.00
  Spent                     ₹1,84,300.75 >     Waiting for approval: 2, ₹27,500.00 (not in Spent)
  Received minus spent      ₹4,17,999.25
  Spent by category:  Security ₹45,000.00 > · Electricity ₹18,450.75 > · …
Income that is not recorded in HSP (for example bank interest) is not included.

COMPLAINTS                                                  As on 26-Dec-2026, 11:40 AM
  Open 7 >   In progress 12 >   Resolved, waiting for the resident 4 >
  Past target 3 >   Unassigned 2 >   Average rating of the last 90 days: 4.2 (38 ratings)
  December 2026:  Raised 31 · Closed 26 (confirmed 15, automatically 9, withdrawn 2)

S-60 Collections and expenses (web)      Financial year [2026-27 v]     [Download Excel] [Download PDF]
Month      Billed          Received        Spent           Received minus spent
Apr 2026   ₹7,20,000.00    ₹6,90,500.00    ₹1,52,000.00    ₹5,38,500.00
…
Dec 2026   ₹7,71,337.50    ₹6,02,300.00    ₹1,84,300.75    ₹4,17,999.25
Total      ₹65,10,337.50   ₹61,48,900.00   ₹13,90,210.25   ₹47,58,689.75
Spent by category (2026-27): …      Today: Total dues … · Overdue … · Advances held …

S-61 Complaint statistics (web)          Period [December 2026 v]       [Download Excel] [Download PDF]
Category                 Raised in the period   Of these not closed today
Plumbing and water       9 >                    2
Lift                     4 >                    1
…                        (all 11 categories)
Total                    31                     6
Closed in the period: 26 (confirmed 15, automatically 9, withdrawn 2)
Ratings given in the period: 4.2 (19 ratings)
```

**Flows:** Meeting: Dashboard → month → read; Reports → Collections and expenses → Download PDF. Follow-up: Dashboard → "over 90 days" → dues list with the filter → Export → Excel. Check of a number: Dashboard → Received → payments list of the month → the same sum. Auditor: Payments → dates of the year → Export; Expenses → financial year → Export.

## 7. Notifications
**None.** F-012 sends nothing. F-010 left "a monthly summary by e-mail" to F-012; it is not built [Q13].
| Event | Channel | To whom | Message idea |
|---|---|---|---|
| — | — | — | — |

## 8. Edge cases & errors
| ID | Case | Expected |
|---|---|---|
| E-1 | A cheque of December bounces in January and is reversed | Received of December goes down from that moment (AC-4.5); a file made before shows the old figure and its date |
| E-2 | A payment is entered in January with a date received in December | It counts in December (AC-4.5) |
| E-3 | Bills of a month are cancelled and generated again | Only the live bills count, by their new bill date (AC-4.2) |
| E-4 | Two months are generated on the same day | Both count in the month of that day (AC-4.3); the billing month is a filter of the bills list, not the period of F1 |
| E-5 | A flat paid ahead | The payment is in Received of its month; the advance is in "Advances held"; the flat is in no dues figure |
| E-6 | Opening dues only, no bill yet | Billed ₹0.00; Total dues and, after the "As on" date, Overdue hold the opening dues |
| E-7 | A late fee was waived | Billed unchanged, outstanding and dues lower (AC-4.2) |
| E-8 | An expense waits for approval at the month end and is approved later | It moves from "Waiting for approval" into Spent of the month of its expense date |
| E-9 | Received is lower than Spent | A negative "Received minus spent" with a minus sign (AC-5.4) |
| E-10 | The society has no Treasurer, or a Committee member is the only one who is active | Each sees his parts only; a Society Admin sees all |
| E-11 | A person loses a role while the dashboard is open | The next request is refused (the existing check of every request) |
| E-12 | A flat on the dues list has no owner | Empty owner cell on screen and in the file (AC-6.5) |
| E-13 | An owner's name in Tamil or with an emoji | Excel shows it; the PDF shows "?" for the characters and carries the line of AC-9.6 |
| E-14 | A vendor description `=1+1`, a remark that starts with `@` | Text in Excel, text in the PDF (AC-11.1, AC-9.3) |
| E-15 | The filter matches nothing | A file with the first rows and "No rows match" (AC-8.8) |
| E-16 | Too many rows, or a period that is too long | No file, a clear message (AC-9.5, AC-10.1, AC-10.5) |
| E-17 | Two presses on "Export", or a second export while the first runs | One file; the second is refused with a text (AC-11.7) |
| E-18 | The data changes while a file is made | The file shows one consistent state (its rows add up to its total rows) |
| E-19 | A month before the society used HSP | ₹0.00 and 0 everywhere; a month more than 59 months back is refused (AC-3.7) |
| E-20 | A file cannot be made (an error on the server) | An error message, no half file, no audit row; the export can be tried again |
| E-21 | A complaint's category is changed after the month end | It counts in the new category in every period (AC-7.5) |
| E-22 | A report, figure or file of another society by a made-up address | Only the own society's data (AC-13.1) |

## 8a. Non-functional needs
| ID | Need |
|---|---|
| N-1 | **Size:** up to 2,000 flats with 24 bills each, 50,000 payments in a year, 20,000 expenses, 50,000 complaints per society. |
| N-2 | **Speed (CI machine):** the dashboard and each report within 3 s (AC-3.13, AC-7.9); the dues file with 2,000 rows as Excel within 10 s and as PDF within 20 s (AC-9.4); the payments file with 50,000 rows within 60 s. |
| N-3 | **Memory:** exports never break the proven figure of heap + 1,200 MB (AC-11.9, AC-11.10). |
| N-4 | **Security:** every address needs a login and checks the part asked for; no file without a login; nothing kept on the server; harmless cells; text as text in PDFs. |
| N-5 | **Privacy:** no mobile number or e-mail in any file; complaint figures without names; the audit row and the log without names and amounts. |
| N-6 | **Languages and screens:** screen texts in English, Hindi and Marathi (drafts); file labels in English; web at 390 px and 1280 px with screenshots. |
| N-7 | **Time:** every period is worked out in Asia/Kolkata and tested on a machine in UTC and, for US-1, in Asia/Kolkata. |
| N-8 | **Tests:** service-layer unit tests and one integration test per endpoint at least (CLAUDE.md 6); the comparison test of AC-13.5; the file tests of AC-11.1; the browser flow of AC-13.10. |

## 9. Out of scope
- **Accounts:** flat ledger with a running balance, income and expenditure statement, balance sheet, bank reconciliation, yearly or monthly closing, Tally export, dues as they stood at a past date (F-022).
- **Anything for residents:** a statement residents can read, a public notice of defaulters, figures in the resident app [Q17].
- **Other income:** recording bank interest, hall rent or any income that is not a payment of a flat [Q18].
- **Messages:** a monthly summary by e-mail, a scheduled report, a message when a figure passes a limit [Q13]; sending a file from HSP by e-mail or WhatsApp.
- **Login codes by e-mail (F-025), SMS (F-026), advertisements (F-011).**
- **Charts and percentages:** graphs, a "collected" percentage, comparisons between years, budgets and targets [Q14].
- **More statistics:** complaints solved in time as a rate, time to solve, figures per handler, per flat or per wing; ratings by category [Q16].
- **More exports:** the complaints list with its texts, the bills list, the people list, notices, the notification log, the audit log (B-021); CSV; exports from the phone app [Q10, Q11, Q12].
- **A custom date range** for the dashboard and the reports; a period longer than 60 months [Q6].
- **Settings:** an own threshold for "defaulter", own columns, saved reports, a logo on files, files in Hindi or Marathi [Q4, Q9].
- **Configurable permissions** (B-006); showing money totals to Committee members [Q3].
- **Stored figures** or a job that prepares them.
- The Phase 1 phase-end fix round items (B-048, B-049, B-050, B-055, B-057, B-059, B-062, B-067, B-069, B-072, B-074 to B-077), B-004, and the product owner's open decisions B-052 and B-060.

## 10. Open questions (for product owner)
All have the default applied. **None is blocking, and none is without a safe default.** Look first at **Q1** (what "income" is), **Q2 and Q3** (who sees which part), **Q4 and Q5** (who is on the defaulters list, who may export it and what the file holds), **Q11** (which lists can be exported) and **Q13** (no monthly e-mail).

| # | Question | Default applied | Reason | If you choose otherwise | Answer |
|---|---|---|---|---|---|
| **Q1** | **What is "income" in "expense vs income": money received or bills issued?** | Money received from flats (live payments, by the date received). Billed is shown beside it and is not called income | Expenses are entered when they are paid; comparing them with money that came in answers "do the collections cover the spending". A bill is not money | "Bills issued" swaps one column of the report; "both differences" is one more column. Small, before development | Default applied, product owner to review |
| **Q2** | **Who sees which part?** | The permissions of today: Society Admin all; Treasurer money, no complaints; Committee member complaints, no money; residents nothing | Entry condition 3 of the plan; least access first; no person sees more than his lists show today | Each change is one line of the permission table and the matrix test | Default applied, product owner to review |
| **Q3** | **Do Committee members see the collection numbers** (totals only, no names), which F-004, F-005 and F-007 left to F-012? | No | The safe default named in the plan. Totals of a small society can point at single flats | "Totals of F1, F3, F4, F7 without the lists" = about half a story and a new line in the permission table | Default applied, product owner to review |
| **Q4** | **Who is a defaulter: from which amount, after how many days?** | Every flat with dues past the due date today, from ₹0.01 and from day 1, shown with the days overdue in four groups (1 to 30, 31 to 60, 61 to 90, over 90). The heading says "Overdue dues (defaulters list)" and that the committee decides who is a defaulter under the bye-laws | It is the rule the dues list has since F-005, so list and dashboard cannot disagree. "Defaulter" can have a legal meaning (in some states a member counts as a defaulter only after a period and a notice; not checked for this project), which HSP must not decide | A threshold of the society (days or amount) = a setting and about one story; it must then also change the dues list | Default applied, product owner to review |
| **Q5** | **Who may export the defaulters list, and what is in the file?** | Society Admin and Treasurer, who see the list today. Flat, wing, primary owner, amounts, oldest due date, days. No mobile number, no e-mail, no other names. Each export leaves an audit row | The file leaves HSP and can be passed on; it holds what is needed to follow up and nothing more | "Society Admin only" is one line; "with mobile numbers" needs a decision on personal data and one more column | Default applied, product owner to review |
| Q6 | Which periods? | A month (dashboard, statistics) or a financial year April to March (reports, statistics), up to 60 months back. No free date range for reports; the payments export takes two dates, at most 366 days | Societies report by month and by financial year; a fixed period keeps every figure equal to a list | A free date range = about half a story | Default applied, product owner to review |
| Q7 | To which month does a bill belong: the day it was made, or the month it is for? | The bill date (the day it was made), for monthly and one-time bills alike | One-time bills have no billing month; one rule for all bills. They differ only when bills are generated late | "By billing month" needs a second rule for one-time bills | Default applied, product owner to review |
| Q8 | Is "pending" shown per month, or as of today? | As of today only: Total dues, Overdue, Advances held. No "Billed minus Received" and no dues at a past month end | Dues come from opening balances, advances, waivers and older bills too; a difference of two month figures would be wrong. Dues at a past date need the ledger (F-022) | Dues at each month end = F-022 | Default applied, product owner to review |
| Q9 | In which language are the files? | English labels in every file; names and typed texts as they were typed. Screens in English, Hindi and Marathi | As receipts and bills (F-005 Q16); files go to auditors and banks | Hindi and Marathi labels = texts for every column and a check of the PDF font, about half a story | Default applied, product owner to review |
| Q10 | Which formats? | Excel (`.xlsx`) and PDF. No CSV | The plan says Excel and PDF. A CSV has no cell types, so a text such as `=1+1` is harder to make harmless | CSV = a small story with its own safety rule (AC-11.2) | Default applied, product owner to review |
| **Q11** | **Which lists can be exported besides the two reports?** | The dues list (Excel, PDF), the payments list (Excel), the expenses list (Excel). Not the complaints list, not the bills list | F-005 and F-007 left exactly these three to F-012; an auditor asks for them. Complaints are private texts of residents (F-009 Q1) | Leaving out the payments and the expenses export removes US-10 (about one story). The complaints list as a file needs a decision on private texts | Default applied, product owner to review |
| Q12 | What does the phone show? | The dashboard, with links to the dues list and "All complaints". Reports and exports on the web only | Figures are read in a meeting; files are made at a desk. Nothing can be tried on a real phone now (DC-16) | Exports on the phone through the share sheet = about one story, after the device checks | Default applied, product owner to review |
| **Q13** | **Is a monthly summary by e-mail wanted** (left to F-012 by F-010)? | No. F-012 sends no message | One server sends at most 2,000 e-mails a day for everything (B-045), and from F-025 on the login codes need that mail; money figures in a mailbox are a new risk | A monthly e-mail to Society Admin and Treasurer = one story with a new Notification type, after B-045 | Default applied, product owner to review |
| Q14 | Charts or figures? | Figures and tables only | No chart library is in the stack (it would be a stack addition); a figure can be checked against its list, a bar cannot | A bar chart per month = a library decision (ADR) and about one story | Default applied, product owner to review |
| Q15 | Where is the dashboard? | An own menu item "Dashboard" for the committee; the home page stays as it is | The home page is the same for everybody today; changing it for some roles is a wider change | "The dashboard is the home page of the committee" = small | Default applied, product owner to review |
| Q16 | What do the complaint statistics hold? | Counts only: the numbers of now, raised by category, closed by how, ratings given. No name, flat or text; nothing per handler; no "solved in time" rate | Complaints are private; a figure per handler judges volunteers; a rate "in time" is disputed after a reopening | "Solved in time" as a rate = about half a story with its own rule for reopened complaints; per handler = a business decision first | Default applied, product owner to review |
| Q17 | Do residents see any figure (for example income and expenses of the year)? | No | F-007 Q5 and the plan give residents nothing here; a statement for members is part of the accounts (F-022) | A read-only yearly summary for owners = a new story and a decision of the committee | Default applied, product owner to review |
| Q18 | Is income that is not a payment of a flat (bank interest, rent for the hall paid outside HSP) part of the report? | No; the report says so | HSP has no place to record it; a typed-in figure would not have a list behind it | Recording other income belongs to F-022 | Default applied, product owner to review |
| Q19 | Which limits for exports? | Payments 366 days and 50,000 rows; expenses one financial year and 20,000 rows; PDF 2,000 rows; one export of a person at a time; 30 in an hour | Far above the use of a society of 2,000 flats; they keep one person from using up the server | Other numbers are small, as long as the memory check of AC-11.10 passes | Default applied, product owner to review |
| Q20 | Hindi and Marathi screen texts? | The developer drafts them; used as written; native wording review with B-024 | As every feature so far | — | Default applied, product owner to review |
| Q21 | Does every export leave an audit row, also a file without names? | Yes, every file that was sent | One simple rule; it shows later who took which figures out | "Only files with names" = slightly smaller, less traceable | Default applied, product owner to review |
| Q22 | *(added by the architect, 2026-12-26, design 0.4; AC-11.9)* How many files may one server make at the same moment, and what happens to the next person? | 2 at once on a server. The next request waits up to 10 seconds and then reads "The server is making other files. Please try again in a minute." | AC-11.9 asks the design for the number; two keeps what an export adds to the memory small beside the uploads | 1 is safer and slower; 3 or more needs a new memory run (AC-11.10). One setting | Default applied, product owner to review |
| Q23 | *(added by the architect, 2026-12-26, design 0.4; AC-10.3)* The expenses list has only a month filter. May it get a "Financial year" filter, so that the year can be exported? | Yes: "Financial year" beside "Month" on S-45 (web), one of the two at a time | A file must be a state of its list (BR-3); without the filter the year file would have no list behind it | Exporting a year from a dialog without a list filter: file and list can disagree | Default applied, product owner to review |

## 11. Reuse notes
Reuse check run on `docs/FEATURE_REGISTRY.md` and the code. **No dashboard, report or export code exists besides the flat export of F-003**: no figure endpoint, no menu item, no screen. The web home page (`HomeScreen`) holds no figure.

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| Spent by month and by category, waiting ones | `ExpenseFigures` (`countedByCategory(month)`, `countedByMonth(first, last)`, `waiting(month)`) | **Extend** (categories of a financial year) inside the same class | BR-3; the only place that adds up expenses |
| Complaint numbers of now | `ComplaintFigures.now(handlerIds)` with `ComplaintHandlers` | Reuse as-is | F11 |
| Complaints raised, closed, ratings of a period | `ComplaintFigures` | **Extend** inside the same class | F12 to F14; AC-7.8 |
| Total dues, overdue, advances, the four day groups | `DuesListService` (summary of `list`, `OverdueBand`, `DuesView`) | Reuse; **extend** so that the summary and all rows can be read without a page | F4 to F6, AC-8.3; no second sum |
| Received | `PaymentQueryService.list` (`PaymentPage.liveTotal`, `liveCount`; filters `receivedFrom`, `receivedTo`) | Reuse the same sum | F3 |
| Billed, outstanding of these bills | `BillQueryService.list` (`BillPage.liveTotal`, `outstandingTotal`; filter `kind`) | **Extend**: a filter by bill date (today only the billing month `month` exists, which one-time bills do not have) | F1, F2, AC-4.3 |
| Financial year, month, today in India | `FinancialYear`, `BusinessTime`, shared `formatMonth`, `monthRange`, `currentMonthIst` | Reuse as-is | BR-5 |
| Excel file | `SpreadsheetWriter`, `SheetSpec` (streaming, text cells with quote prefix) | Reuse; **extend** if it has no number and date cells (AC-8.2) | BR-10; POI stays in one package |
| Pattern of an export | `FlatExportService` (filters of the list, `EXPORT` audit row, `FLATS_EXPORT`), `AuditAction.EXPORT` | Reuse the pattern | US-8, AC-11.3 |
| PDF file | `PdfDocument` (heading, rows, table over pages, "Page x of y", Mukta) | Reuse; extend only if a wide table does not fit (D-6) | US-9 |
| Money in files | `InrFormat` | Reuse as-is | AC-9.2 |
| Send a file | `FileResponses.attachment` / `.pdf` | Reuse as-is | AC-11.5 |
| Download on the web | `saveDownload`, `DownloadPdfButton`, `api/files.ts` (`DownloadedFile`, `fileNameFrom`), `useExportFlats` as the model | Reuse | US-8 to US-10 |
| Download on the phone | `saveOrShareFile` | **Not used**: no export on the phone [Q12] | AC-12.3 |
| Lists and links with filters | `ListPage`, `DataTable`, `FilterBar`, `DateFilter`, `useListState` (`base`, `setFilters`), `COMPLAINT_FIGURE_FILTERS`; mobile `ListScreen` | Reuse as-is | AC-3.9, AC-12.2 |
| Details and figures on a page | `DetailsList`, shadcn `card`; mobile `DetailsList` | Reuse; one small generic "figure with a link" piece for web and one for the phone | S-59 |
| Menu | `MENU`, `visibleMenu`, `webOnly`; `RequirePermission permission={[…]}` (one of several) | Extend (two items) | Section 6 |
| Permissions and the matrix test | `Permission`, `RolePermissions`, `AbstractPermissionMatrixIT` | Extend or reuse (D-4) | Section 4a |
| Limits of requests | `RequestKeys`, `AdvisoryLock`, the pattern of `UploadTries` and `UploadTurns` (a count per person shared by servers, one at a time) | Reuse the pattern, do not copy the classes | AC-11.7, AC-11.8 |
| Audit | `AuditLog.record` | Reuse as-is | BR-11 |
| Memory check | Load tool `tools/load-test/` | Reuse: its upload load beside the exports | AC-11.10 |
| Formats on screens | `formatInr`, `formatDate`, `formatDateTime`, `ratingAverageText` | Reuse as-is | Section 3 |
| Test data | `BillingTestData`, `PaymentsTestData`, `TimeTravelSupport`, `ExpenseApiSupport`, `ComplaintApiSupport`, `PdfText`, `checkScreen`, `logIn` | Reuse | AC-4.11, AC-13.5, AC-13.10 |

## 12. Traceability (request → stories)
| Request point | Covered by |
|---|---|
| **Collection vs pending** | US-4; F1 to F6; Q7, Q8 |
| **Expense vs income** | US-5; F7 to F10; Q1, Q18 |
| **Defaulters list** | US-6; BR-7; Q4, Q5 |
| **Complaint stats** | US-7; F11 to F14; Q16 |
| **Export to Excel** | US-8, US-10, US-11 |
| **Export to PDF** | US-9, US-11 |
| Product owner: development starts with B-078, B-079, B-080 (US-1) | US-1: B-078 = AC-1.1 to 1.3; B-079 = AC-1.4, 1.5; B-080 = AC-1.6 to 1.9; order AC-1.10, 1.11 |
| Entry condition 1: F-005, F-007, F-009 merged | Met (#27, `0d01235`); checked before starting |
| Entry condition 2: B-078 to B-080 first, own commits | AC-1.10 |
| Entry condition 3: each figure and export checked on the server for the role; permissions of today | AC-3.2 to AC-3.6, AC-6.7, AC-7.8, AC-10.6, AC-11.5, AC-13.3; section 4a; Q2, Q3 |
| … expense figures only through `ExpenseFigures`; complaint figures only through `ComplaintFigures`, which check nothing themselves | BR-3, AC-5.1, AC-7.1, AC-7.8, AC-3.6; C-1, C-2 |
| … `=1+1` harmless in every text cell, also in a CSV | AC-11.1, AC-11.2, AC-2.2; Q10 |
| Entry condition 4: one figure, one source | BR-3, section 4.1, AC-3.9, AC-13.5 |
| Entry condition 5: Apache POI 6.0.1 checked again, ADR-010 remark, security tester repeats | US-2 |
| Entry condition 6: defaulters list: who sees, what the file holds, audit row; B-021 | AC-6.7, AC-8.3, AC-8.4, AC-11.3, AC-11.4; Q5, Q21 |
| Entry condition 7: out of scope | Section 9 |
| Entry condition 8: a large export does not break the memory figure | AC-11.7 to AC-11.10, BR-12; D-5; Q19 |
| Handoff 3: for every figure what is counted, what not, which period, which list | Section 4.1; AC-4.2, AC-4.4, AC-5.2 |
| Handoff 4: income; defaulter; who sees what; periods; content and language of files; phone; monthly e-mail | Q1; Q4; Q2, Q3; Q6, Q7; Q5, Q9, Q11; Q12; Q13 |
| Handoff 6: a person with two roles sees both parts | AC-3.4 |
| Handoff 6: nothing can be tried on a real phone | US-12, DC-16 |
| Permission table per role | Section 4a |
| Non-functional needs | Section 8a |
| Reuse check | Section 11 |
| Security, isolation (CLAUDE.md rules 2, 8) | US-11, US-13 |

## 13. Notes for the architect
**Size:** 13 stories, 114 ACs. Suggested slices: **0** carry-over (US-1) and the POI check (US-2); **1** figures on the server with the permission checks (US-3 to US-7, US-13 server part); **2** web dashboard and the two report pages, the new bills filter (S-59 to S-61); **3** Excel and PDF with US-11; **4** the list exports (US-10), the part that can be cut [Q11]; **5** the phone dashboard (US-12); **6** the memory check (AC-11.10), the browser flow and the screenshots. Please estimate per slice.

**Constraints**
| ID | Constraint |
|---|---|
| C-1 | One figure, one source (BR-3). The dashboard never runs its own sum over bills, payments, dues, expenses or complaints: it asks the place that the list asks. Where a list sum is used, list and dashboard call the same query, not two that look alike. AC-13.5 is the proof. |
| C-2 | `ExpenseFigures` and `ComplaintFigures` check no permission. Every caller in F-012 checks first, per part (AC-3.6). A dashboard answer is put together per person; a part he may not see is not worked out at all. |
| C-3 | Apache POI only in `com.hsp.common.spreadsheet`, PDFBox only in `com.hsp.common.pdf`. No formula is written, ever. |
| C-4 | The build rule "expenses never use billing" (`EXPENSE_DOES_NOT_USE_BILLING`) and the other module rules stay as they are. The report code reads billing, expenses and complaints through their figure and list services, and none of them learns about the others. |
| C-5 | Nothing is stored: no figure table, no file in the file storage, no job. If the design needs a table (for example for the count of exports), AC-13.2 applies. |
| C-6 | No free text in the audit row or the log (AC-11.3, AC-11.11): the search text of a filter is recorded as "used: yes or no". |
| C-7 | No name, flat or text in any complaint answer of F-012 (AC-7.6). |
| C-8 | US-1 and US-2 before any F-012 code and any export (AC-1.10, AC-2.7). |
| C-9 | No `@NotNull` on list elements in a new request; size first (B-051). |
| C-10 | Check every refinement against the security section before handing off; test every figure address for each role and the unions (AC-3.6). |

**Design questions**
| ID | Question |
|---|---|
| D-1 | One dashboard address that answers per person, or one address per part (AC-3.2, AC-3.3, AC-3.12)? Per part makes "one part fails" and the permission check simple. |
| D-2 | How the dashboard reaches the sums of the bills, payments and dues lists without a page (C-1): a method of the same services that the lists call too. |
| D-3 | The new filter "bill date from / to" of the bills list, and the index it needs for 48,000 bills within 3 seconds. |
| D-4 | Permissions: new ones (for example for the dashboard parts and for exports) or the existing `DUES_VIEW`, `EXPENSES_VIEW`, `COMPLAINTS_MANAGE`, `BILLS_VIEW`. Note: `FLATS_EXPORT` exists as a separate export right; B-006 will make permissions configurable. |
| D-5 | Entry condition 8: the largest file of each kind, streaming, how many exports at once per server, how "one of a person at a time" and "30 an hour" hold with two servers (AC-11.7 to AC-11.10). |
| D-6 | The PDF tables: nine columns of the dues list on A4, repeated headings, 2,000 rows within 20 seconds; whether `PdfDocument` needs a landscape page. |
| D-7 | Number and date cells in `SpreadsheetWriter` (AC-8.2), exact to the paisa for amounts up to the sums of a year; what the reader of the flat import sees is unchanged. |
| D-8 | The new counts of `ComplaintFigures` (raised, closed by how, ratings of a period, not closed of those raised) with 50,000 complaints within 3 seconds: which indexes; where the closing moment and the way of closing are stored. |
| D-9 | A consistent file while data changes (E-18): one read-only transaction per file. |
| D-10 | B-078: whether the backend job is split, and how the download step is repeated without repeating tests. B-080: how the connections are given back, and the repeatable check in Asia/Kolkata. |
| D-11 | The memory check of AC-11.10: how the load tool gets an export line beside its upload load, and which accounts it needs. |

**Traps found in the code and settings**
1. The bills list filters by **billing month** (`month`), which a one-time bill does not have. F1 and F2 are by bill date, so the list needs the new filter before the link of AC-3.9 can work.
2. `ComplaintFigures` has only `now(handlerIds)`. Its class comment already names F-012. `ExpenseFigures` has no sum by category for a year; its comment names F-021 and F-022, the registry names F-012.
3. `DuesListService` filters, sorts and pages in Java over one row per flat and looks the owner names up for the shown page only. An export of all rows needs the names of all rows without one query per flat.
4. The Committee member has no `DUES_VIEW`, `BILLS_VIEW` or `EXPENSES_VIEW`; the Treasurer has no `COMPLAINTS_MANAGE`. A dashboard address guarded by "any of these" would hand each of them the other part unless every part is checked by itself.
5. The Treasurer holds `FLATS_EXPORT` today; nothing else is exported yet. `AuditAction.EXPORT` exists and is used by the flat export.
6. The expense summary S-48 and the bills-list filters are web only; the phone has no payments filter by date. That is why AC-12.2 links only two kinds of figures on the phone.
7. `PdfDocument` shows a character without a glyph as "?" (ADR-014). Names in other scripts are legal in HSP.
8. ADR-010 was written for POI 5.x and the F-003 security check ran on 5.5.1; the repository now has 6.0.1 (#25).
9. CI runs in UTC. The fault of B-080 shows only on a machine in Asia/Kolkata, which is where the product owner's computer runs.
10. `SpreadsheetWriter` is described as "every text a string cell". Amounts as text cells could not be added up in Excel (AC-8.2); amounts as number cells must not lose a paisa.

**Riskiest parts:** (1) the permission check per part (AC-3.2, AC-3.3, AC-3.6): a mistake shows complaints to the Treasurer or money to a Committee member; (2) one source per figure (C-1, AC-13.5): a second sum that drifts from its list by a reversed payment or a cancelled bill; (3) the dues file with names and debts (US-11): harmless cells, the audit row, no personal data beyond the list; (4) memory under exports (AC-11.9, AC-11.10) next to the upload load that was proven with little room; (5) Apache POI 6.0.1, a major version nobody checked yet (US-2); (6) periods in Asia/Kolkata on a server in UTC (AC-3.8, AC-7.7).

## ▶ START NEXT AGENT
| | |
|---|---|
| **Next agent** | `architect` |
| **Feature** | F-012 Admin dashboard & reports, folder `docs/features/F-012-admin-dashboard-reports/` |
| **Branch** | `feature/F-012-admin-dashboard-reports` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `01-requirements.md` exists (13 stories, 114 ACs), plan status "Requirements done", no question blocks the design. The two changed files and the new one must be committed and pushed first (the business analyst had no shell) |
| **Command** | `/next-step F-012` |
| **Waiting on you** | Nothing blocks. Q1 to Q21 have the default applied, product owner to review, none approved; look first at Q1, Q2, Q3, Q4, Q5, Q11, Q13 |

**Copy-paste prompt:**
> Use the **architect** agent for **F-012 Admin dashboard & reports** (`docs/features/F-012-admin-dashboard-reports/`).
> 1. Read first: `CLAUDE.md` → `docs/PROJECT_PLAN.md` (row F-012 with its eight entry conditions; B-078 to B-080, B-021, B-004) → `docs/features/F-012-admin-dashboard-reports/01-requirements.md` (section 4.1 first, then sections 4a, 11 and 13) → `docs/FEATURE_REGISTRY.md` → `docs/decisions/ADR-010-spreadsheet-import-export.md`, `ADR-014-pdf-documents.md`, `ADR-017` (memory figure) → `02-design.md` of F-005, F-007 and F-009 (the list sums, `ExpenseFigures`, `ComplaintFigures`) → the latest note in `HANDOFF.md` (business-analyst → architect, 2026-12-26).
> 2. Work on branch `feature/F-012-admin-dashboard-reports` (`git switch feature/F-012-admin-dashboard-reports`). Never commit to `housing_society_1`.
> 3. Check before starting: `01-requirements.md` exists and is committed, the plan status of F-012 is "Requirements done", the working tree is clean. If any is false, stop and report BLOCKED.
> 4. Your task: design F-012 → deliver `docs/features/F-012-admin-dashboard-reports/02-design.md` (tasks in slices with estimates, every one of the 114 ACs mapped to a task and a test), an ADR-010 remark plan for Apache POI 6.0.1, plan status "Design done", committed and pushed on the feature branch.
> 5. Focus on: US-1 (B-078, B-079, B-080) and US-2 as slice 0 before any F-012 code; then US-3 to US-13. Answer D-1 to D-11. Reuse: `ExpenseFigures` and `ComplaintFigures` (extend inside, never a second count), the sums of the bills, payments and dues lists, `DuesListService`, `SpreadsheetWriter`, `PdfDocument`, `InrFormat`, `FileResponses`, `FlatExportService` as the pattern, `ListPage`, `ListScreen`, `saveDownload`, `MenuItem.webOnly`. Watch out: every part and every file is checked on the server for the person who asks (the Treasurer no complaints, a Committee member no money); one figure has one source (AC-13.5); the bills list has no filter by bill date yet; names and debts in the dues file need harmless cells and an audit row without free text; state the largest file and the number of exports at once and keep heap + 1,200 MB (AC-11.9, AC-11.10); no CSV, no stored figure, no message, nothing for residents; nothing can be tried on a real phone (DC-16).
> 6. Business defaults Q1 to Q21 are applied, not approved: do not treat any as decided by the product owner; a new question gets a default and the mark "Default applied, product owner to review".
> 7. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block (next: `developer`).
