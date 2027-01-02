# F-012.1 Bank statement upload and payment matching: Test report

**Author:** tester · **Date:** 2027-01-02 · **Build/commit:** `9877b9f0` (product), `33af3d0a` (with the tests of this stage) · **Round:** 1

## Verdict: FAIL

Three Major defects (BUG-1, BUG-2, BUG-3). Each can put money on the wrong flat, or count one transfer twice, after one normal press of "Record". Everything around the matching (files, recording once, locks, rights, screens, the finished features) held.

**Honest limits of this report.** The matching was tested with **made-up lines only**. No real statement was seen (Q12, T-19). How a bank really cuts a text or pads a reference is known to me only from public descriptions.

| Criteria | Count |
|---|---|
| ✅ met | 70 |
| ⚠️ partly | 5 (AC-4.3, AC-5.3, AC-6.5, AC-11.9, AC-12.2) |
| ❌ not met | 2 (AC-5.6, AC-12.1) |
| **Total** | **77** |

## 1. AC coverage

All integration, unit and browser tests named here were run by me in this stage. "Own" marks a test or a check of mine; the others are tests of the developer that I ran and whose statement I compared with the requirement.

| AC | Test cases and evidence | Type | Result |
|---|---|---|---|
| AC-1.1 to 1.3 | `BankAccountIT`; own pictures of S-66 | API, E2E | ✅ |
| AC-1.4 | `UploadStatementScreen.test.tsx`; own browser test: the only account is chosen already | unit, E2E | ✅ |
| AC-2.1 to 2.5 | `StatementPreviewIT`, `StatementKnownLinesIT`; own file checks (section 5): semicolon, UTF-16, Dr/Cr column, "Cr" behind the amount, Hindi headings ask for the row | API, E2E | ✅ |
| AC-2.6 | Own: HTML, plain text, damaged `.xlsx`, broken quote, empty, 5,001 rows, 6 MB, headings only; PDF in the browser in three languages. Password, renamed `.xls` and picture: `StatementFilesTest` | API, unit, E2E | ✅ |
| AC-2.7 | `StatementPreviewIT`, `StatementRowsTest` | API | ✅ |
| AC-3.1 | `StatementPreviewIT`; own file checks: every skipped row is shown with its reason | API | ✅ |
| AC-3.2 | Own: `1,23,456.00`, `₹5,000`, `5000.5`, `Rs. 500` read; 3 decimals, minus, zero, `1e3`, `5,00.00`, `(500.00)`, Devanagari digits are "not readable" | API | ✅ |
| AC-3.3 | Own: day first, impossible day, 29 February, American order | API | ✅ |
| AC-3.4, 3.5 | Own: the first break of the balance is named; a formula is not worked out | API | ✅ |
| AC-3.6 | `LineRecorderIT`, `StatementMatchIT` | API | ✅ |
| AC-4.1, 4.2 | Own `StatementMoneyTesterIT.aWholeMonthIsInTheBooksOnce`: same file twice, overlap, two equal payments; `StatementKnownLinesIT` | API | ✅ |
| AC-4.3 | Same reference in any mode, several payments that add up: met. Own `aTypedReferenceMeetsTheSameOneThatWasRead`: met. A reference that is padded with zeros: **BUG-3** | API, unit | ⚠️ |
| AC-4.4 to 4.6 | `StatementMatchIT`; own month with a part payment, a payment typed before and a cheque | API | ✅ |
| AC-4.7 | Own: a payment typed by hand after the upload is seen at the press | API | ✅ |
| AC-5.1, 5.2, 5.4, 5.5 | `LineMatcherSetTest`; own 74 lines | unit | ✅ |
| AC-5.3 | Two full labels in one text: Check. A label and a second flat in another form: **BUG-2** | unit, API | ⚠️ |
| AC-5.6 | Digits in a reference, a phone number, an IFSC code, a whole UPI ID: no sign. A UPI ID that is cut, wrapped or ends in a digit: **BUG-1** | unit, API | ❌ |
| AC-5.7, 5.8 | `StatementMatchIT.openLinesFollowTheDataOfTheSociety`; own pictures: "settles all dues", "leaves ₹… open", earlier lines of the flat counted in | API, E2E | ✅ |
| AC-6.1 | `StatementMatchIT`; own pictures of every tab | API, E2E | ✅ |
| AC-6.2 to 6.4, 6.6, 6.7 | `StatementLineChangeIT`; own month with a divided line; browser test of the worked example | API, E2E | ✅ |
| AC-6.5 | Own browser test and `aChequeIsTypedFromItsLine`: filled form, no value in the address, back on the line "It is this receipt" ends it. A UPI line with the word CLEARING is taken for a cheque: **BUG-4** | API, E2E | ⚠️ |
| AC-6.8 | Own browser test with two people in two browsers: the second change is refused with the existing text | E2E | ✅ |
| AC-7.1 to 7.4 | `LineRecorderIT`, `LineFaultIT`; own month: count, sum and dues agree with the books | API, E2E | ✅ |
| AC-7.5, 7.8 | Own: both people press together; the page is closed while it records; the connection breaks, then "Continue"; `RecordOnceIT`. Each line once every time | API, E2E | ✅ |
| AC-7.6 | `RecordLockIT`, `ReversalLockIT`, `BillingWaitIT`, `StatementSpeedIT` | API | ✅ |
| AC-7.7 | `StatementMatchIT`; `PaymentScreen.test.tsx`; browser test | API, E2E | ✅ |
| AC-8.1 to 8.6 | `RememberedPayerIT`; own pictures of S-67, filled and empty | API, E2E | ✅ |
| AC-8.7 | `StatementSchemaIT.theCleanUpTakesTheTextsAndKeepsTheMoney` | API | ✅ |
| AC-9.1 to 9.4 | `RememberedPayerIT`, `ReversalLockIT`; own month: a reversal and a new matching count once | API | ✅ |
| AC-10.1 to 10.4 | `StatementMatchIT`, `StatementGapsTest`, `StatementLineChangeIT`; own pictures of S-63 and of the number in the menu | API, E2E | ✅ |
| AC-11.1 | `StatementPermissionMatrixIT`; own browser test: Society Admin and Treasurer see it, a committee member and an owner get neither the menu item nor the page | API, E2E | ✅ |
| AC-11.2, 11.3 | `StatementPreviewIT`, `StatementLogIT`, `StatementSchemaIT` | API | ✅ |
| AC-11.4 to 11.6 | `LineRecorderIT.residentsReadNoBankText`, `StatementLogIT` | API | ✅ |
| AC-11.7 | Own: `<b>`, `=1+1`, a link and a word of 90 letters are plain text and stay inside the page | E2E | ✅ |
| AC-11.8 | `StatementPreviewIT`, `StatementFileGateTest` | API | ✅ |
| AC-11.9 | S-63 to S-67 in en, hi and mr at 390 and 1280 px: no missing text, nothing runs out of the page. **No native reader** has read the Hindi and Marathi texts | E2E | ⚠️ |
| AC-12.1 | The set of the developer: 327 lines, none to a wrong flat. My 74 lines: **BUG-1 and BUG-2** | unit | ❌ |
| AC-12.2 | 115 of 115 lines with a sure sign are Matched. Made-up lines only | unit | ⚠️ |
| AC-12.3, 12.4 | `MatchSetCoverageTest`, `NoRealDataTest` (they cover my file too) | unit | ✅ |
| AC-12.5 | `StatementSpeedIT`, run alone and on GitHub; see O-6 | API | ✅ |

## 2. Defects

Severity by ADR-008. Steps use a made-up society with the flats A-101, A-102, A-301, A-302, B-101, B-302. Each step: upload a `.csv` with the one line, open the statement, press "Record".

| ID | Severity | Title | Steps | Expected | Actual | Location |
|---|---|---|---|---|---|---|
| **BUG-1** | **Major** | A flat label inside a cut or wrapped UPI ID is a sure sign | Bank text `UPI/CR/<reference>/MEENA/ABCD/b302@b/MAINT`. The same with `b302@/`, `meena.b302 @bank`, `b302@bank1` | AC-5.6: a part of a UPI ID is no sign; the line is not Matched by it | Matched B-302, ticked, recorded on B-302 with a receipt and a message to its residents | `LineTexts` (pattern of the UPI ID). Cases 34 to 37 |
| **BUG-2** | **Major** | Money for two flats goes wholly to the first flat | Bank text `MAINT A-101 AND FLAT NO 102`, `A-101 AND FLAT 102`, `A-101 & A WING 102`, `BILL 2026-27/000411 AND 000412`, `BILL 2026-27/000411 & 102` | AC-5.3, N-22, N-27: the text names a second flat or bill, so the line is Check | Matched to the first flat, ticked, the whole amount recorded there. The second flat stays in dues | `FlatWords`, `LineMatcher`. Cases 39, 40, 41, 45, 46 |
| **BUG-3** | **Major** | A reference padded with zeros is not recognised, one transfer counts twice | Record a UPI payment by hand with reference `633700000501`. Upload a line of the same amount with `0000633700000501` in the reference column, dated more than 3 days away or naming another flat | AC-4.3: Already recorded, or at least not ticked | Matched, ticked, recorded a second time. Without a flat in the text it is "No match" and does not mention the receipt | Comparison of references (`LineTexts`, matching with the books). Cases 66, 67. That banks pad like this comes from public descriptions, not from a real statement |
| BUG-4 | Minor | A UPI line with the word CLEARING is taken for a cheque | Bank text `UPI/CR/<reference>/MEENA/ABCD/meena@bank/CLEARING DUES B-101` | A transfer that can be recorded | "HSP does not record a cheque from the statement"; only the payment form is left | Kind of a line. Case 60 |
| BUG-5 | Minor | "A / C" and "N/A" before a number are read as a wing | Bank text `BY TRF A / C 302`, `REF N/A 302` | Check with the flats 302 | Matched C-302 and A-302, ticked | `FlatWords`. Cases 20, 53. Rare text; repair it with BUG-1 and BUG-2, because it is the same rule |

**Proof through the real server:** lines for BUG-1, BUG-2 and BUG-3 were uploaded with others; all were ticked, and one press recorded them.

**Backlog proposal for the Minor ones:** repair them in the same round as BUG-1 to BUG-3; if not, Phase 2, next batch.

## 3. The made-up lines

### 3.1 `match-cases.json`, read blind

I wrote my answer for each of the 327 lines from the requirements before I looked at the expected one. **322 of 327 agree**, in state and flat. The five others:

| Line | Expected by the set | My answer | Judgement |
|---|---|---|---|
| 220 | Matched B-201, a cheque | Check | Harmless: a cheque is never recorded |
| 268, 281 | Matched, twin of the same statement | Check | Explained by design 13.2 and 13.4; accepted |
| 326 | Matched A-101 for `A-101 102` | Check | A known limit (design 14.4); the same family as BUG-2 |
| 307 | Matched 1-12 for `PAID ON 1-12`, wings with digits | Check | A known limit (design 13.7); I call it a risk, O-1 |

### 3.2 My own 74 lines

`packages/shared/test-fixtures/bank-statement/tester-match-cases.json`: UPI, NEFT, IMPS, RTGS, cheque, cash, charges, interest, returns, cut and wrapped texts, two flats, wings with letters and with digits. **56 fit** (for 3 of them the requirements decide nothing), **18 do not**: BUG-1 four, BUG-2 five, BUG-3 two, BUG-4 one, BUG-5 two, O-1 four.

`TesterLinesTest` holds every answer. A case with a field `defect` must differ today; **after the repair the test turns red and the field has to be removed.** The answer itself must not be changed.

## 4. Automated tests added

| File | What it proves |
|---|---|
| `backend/src/test/java/com/hsp/people/ResidentSummariesTesterIT.java` | The direct test of `summaries` the architect asked for: another society, deleted and unknown ids are absent; masked without the right, whole with it; 1,001 ids |
| `backend/src/test/java/com/hsp/statement/StatementMoneyTesterIT.java` | A whole month is in the books once; a recording that was left goes on; a typed and a read reference meet; a cheque from its line |
| `backend/src/test/java/com/hsp/statement/matching/TesterLinesTest.java` with `tester-match-cases.json` | My 74 lines |
| `web/e2e/bank-statements-tester.spec.ts` | Seven browser tests: two people, closed page, broken connection, cheque, roles, S-63 to S-67 and the T-0 screens in three languages at two widths |

Changed, tests only: helpers of `LineMatcherSetTest` are visible in their package; `NoRealDataTest` allows the cut handle `b`.

## 5. Regression

| Suite | Run | Passed | Failed |
|---|---|---|---|
| Backend unit, local | `mvnw verify` | 2,192 | 0 |
| Backend integration, local, all in one process | the same | 2,671 (2 left out by their own condition) | 1, see O-7; green when run alone |
| Backend, GitHub | run 53211831540, jobs `backend`, `backend-integration-1` to `-4` | all | 0 |
| Shared, web, phone app, unit | local, one after the other | 1,356 + 849 + 487 | 0 |
| Lint, types, format | local | all | 0 |
| Browser, local on an own stack | `bank-statements`, `bank-statements-tester`, `billing`, `payments`, `my-dues`, `one-time-charges`, `import`, `expenses`, `structure`, `layout`, `tester-f005` | 39 | 1, my own mistake, see O-9 |
| GitHub, all ten jobs | 53211831540 on `33af3d0a` | 10 of 10 | 0 |

**F-004:** cancelling bills, settings and charge heads wait for the lock (`BillingWaitIT`, `BillCancelIT`, `BillingSettingsIT`, `ChargeHeadIT`), and the browser test of billing is green.

**F-005, the changed test `PaymentsSecurityTesterIT`: the change is right.** Before, it asked for one 200 and seven 409. Now a reversal first waits for the lock of the statement lines, and a society may have only a few waiting requests, so the next one is refused at once by design (A-11). The test still asks for **exactly one** 200, allows only three named refusals for the other seven, checks the code of each, and adds that the next press answers "already reversed". The statement about money is as strong as before. For the user: one more press after "Nothing was changed".

**F-006, import of flats, expenses, structure:** their integration and browser tests are green, S-17 with wrong files, a double click and a reload included.

**Names and masked numbers** after the change of `summaries`: own direct test, and the tests of bills, payments, expenses and flats.

**T-0 screens** (B-129, B-131, B-133): my dues, account of a flat, dues, bills, one bill, my bills, bill runs, payments and a list refused by a limit, looked at in hi or mr and checked in all three languages, at 390 and 1280 px. No amount, date or status is cut off; the refused list names the seconds. **B-129, B-131 and the screens of B-133 can be closed.**

## 6. Notes / observations

| No. | For | Observation |
|---|---|---|
| O-1 | Architect, product owner | Societies whose wings are digits: `PAID ON 1-12`, `RENT FOR 11-12 2026`, `2-3 MONTHS MAINT`, `HALL BOOKING 11-12 AM` are Matched surely and ticked. BR-4 and design 13.7 accept it, so it is no defect against the letter, but the money goes to a wrong flat. Proposal: in such a society a label without the word "flat" is only a weak sign |
| O-2 | Product owner | Returned money of the society itself (`REV-UPI-…-B-302 DEPOSIT REFUND`, `NEFT RETURN … B-101`) is Matched and ticked as a payment of that flat. The requirements do not decide it. Proposal: words such as REV, RETURN and REFUND make it Check |
| O-3 | Architect | A remembered payer of A-302 whose text says "302 B WING" stays Matched A-302. This is the letter of AC-5.2 |
| O-4 | Developer, cosmetic | In some lists the heading of an amount stands left and the amounts right (bills, my dues). Not new and nothing is cut |
| O-5 | Product owner | A date written `2026-12-05` is skipped as "no date", and one amount column with plus and minus is "not readable". Both are shown, neither is asked for |
| O-6 | Manager | The largest statement keeps its limit with nothing beside it, with some reserve. On a small or busy computer the reserve is small, so `StatementSpeedIT` can be red once without a fault in the product. The limit is set for the CI machine; the recording of 500 payments has much reserve. Risk: low for users (a rare size, nothing is lost), medium for a red CI run. A red run is to be examined, not repeated |
| O-7 | Manager, test only, Minor | `OperatorWarningsIT.aComplaintThatFailsInEveryRunIsToldOnceADayAndWhenItEnds` was red in the local run with all classes in one process. Cause: the clock of the tests is the real time plus an offset. After the timing tests of complaints the database holds a very large society, so the 288 played runs of this test need many real minutes, and its "one day" ends three runs early. Green alone and on GitHub, where the order is another one. Not caused by F-012.1, nothing wrong in the product. Proposal: with B-140 |
| O-8 | Manager, test only, Minor | F-10 again, and the same kind in `lint-rule.test.ts`: both load much inside their own time and went over it while the full backend run worked beside them. Green when run without it |
| O-9 | For information | `tester-f005` "AC-9.4" was red once in my local browser run. Cause: I started my next browser run some seconds before this one had ended, on the same database; the start of a run deletes all logins, so this test was signed out. Shown by the log of the server. The test is green on GitHub on the same commit; I did not run it again locally |

**Keyboard:** the browser test of the developer records the worked example with the keyboard alone; I ran it. I did not test every dialog by keyboard.

## 7. Not run

- **Real bank statements** (T-19, Q12), so AC-12.1 and AC-12.2 cannot be met fully today even after the repairs.
- A real phone, a screen reader, a native reader of Hindi and Marathi.
- The phone app: this feature adds no screen there. The effect of the changed texts and lists is covered by its unit tests only; Maestro was not run.
- The memory under many uploads at once was not measured again.
- The browser tests of complaints, notices, dashboard, reports and login were not run locally in this stage.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `developer` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: `04-test-report.md` is there, status "Rework – developer" |
| **Command** | `/next-step F-012.1` |
| **Waiting on you** | Nothing blocks the repair. To answer when you like: O-1, O-2, Q12 |

**Copy-paste prompt:**

> Use the **developer** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `04-test-report.md` (sections 2, 3, 6) → `02-design.md` sections 7, 13, 14 → the latest note in `HANDOFF.md` (tester → developer, 2027-01-02 06:14).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: the working tree is clean and the status is "Rework – developer". If not, stop and report BLOCKED.
> 4. Your task: repair BUG-1, BUG-2 and BUG-3 (Major), and BUG-4 and BUG-5 (Minor) with them → code, tests, `03-dev-notes.md`, committed and pushed.
> 5. Watch out: in `tester-match-cases.json` remove only the field `defect` of a repaired case, never change an `answer`; no sure line of `match-cases.json` may be lost; cheque numbers keep their zeros; leave O-1 and O-2 alone.
> 6. Afterwards the **tester** checks these defects again (re-check round). Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
