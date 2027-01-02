# F-012.1 Bank statement upload and payment matching: Test report

**The current verdict is the one of round 2, at the end of this file: PASS WITH MINOR ISSUES.** Sections 1 to 7 are round 1 and stay as they were written.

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

*(The start block of round 1 stands in `HANDOFF.md`; the repair it asked for is done.)*

---

# Round 2: re-check after the rework (T-22 to T-35)

**Author:** tester · **Date:** 2027-01-02 · **Commit tested:** `55d325b5` (product) · **Replaces the verdict of round 1**

## Verdict: PASS WITH MINOR ISSUES

BUG-1 to BUG-5 are repaired and O-1 to O-3 are answered by the product, shown from the upload to the books. No Critical or Major defect is open. Three new Minor ones (BUG-6 to BUG-8) go to the backlog.

**Honest limits.** The matching is proven with **made-up lines only**. How often HSP asks on a real statement, and in which forms real texts are written, nobody knows before T-19 (Q12). That is a condition for the Manager, not something this stage can close.

| Criteria | Round 1 | Round 2 |
|---|---|---|
| ✅ met | 70 | **74** |
| ⚠️ partly | 5 | **3** (AC-11.9, AC-12.1, AC-12.2) |
| ❌ not met | 2 | **0** |
| **Total** | 77 | **77** |

## R2.1 The older lines, read again

- **The 15 lines that became sure** (600 to 612, 698, 699), answers written first: **15 of 15 agree.** In each of them only the own wing stands beside the wing word.
- **Cases 328 to 621 and the two above, all of them, in mixed order without group and expected answer.** 294 compared (466 and 467 were left out, their flat was chosen by hand): **260 agree, 34 do not.** None of the 34 is a flat other than mine; they differ in "sure" or "ask":

| Lines | The set | I | Judgement |
|---|---|---|---|
| 328, 336 to 338, 340, 348, 349, 351, 372, 378, 381, 393, 397, 402, 407 to 409, 520, 586, 593, 613, 614 (22) | Check | sure | The price of the rule (N-32, N-33, N-35): a person needs no second look. Safe |
| 450, 451, 616 to 621 (8) | Matched | ask | The pinned limits L-1, L-3, L-6, L-7. As the design says |
| 459 | Matched A-101 | not ticked | The other line with this reference was set aside, so it is no payment. The set is right |
| 469, 470 | Matched B-101 | not ticked | A padded cheque number. 469 is a cheque and is never recorded. 470: O-13 |
| 572 | Matched B-302 | ask | My mistake, `WING-B` is the own wing |

- **Cases 622 to 707 were not read blind:** I had read section 18.2 of the design, which holds their answers. I read them against the requirements afterwards. What is matched there names the flat, or is a pinned limit (700 to 704).

## R2.2 My own new lines

`tester-match-cases-round-2.json`, 149 lines, answers written before they were run, held by `TesterLinesTest`. Three answers (108, 190, 191) were mine and wrong: a remembered **name** is never a sure sign (N-7). They were corrected from the requirement before the first commit.

| Group | Lines | Result |
|---|---|---|
| Lines that try to get a wrong flat or a second record | 79 | 68 held. 10 did not: BUG-6 (1), BUG-7 (2), limit L-3 (7). One more, `FLAT 1/12` where wings are numbers, asks without need (O-11) |
| The forms of point 62 and wing words that are misspelt | 14 | 13 are matched (BUG-8), 1 asks (`A & B 302`) |
| Ordinary lines of a month in which a person is sure of the flat | 48 | 40 matched to the right flat, **8 ask without need** |
| Ordinary lines without a clear flat | 8 | 8 ask, rightly |

**How often HSP asks without need:** 8 of the 48 ordinary lines that name or remember a flat, about one in six. Five hold a number beside the label (`C-304 3 months`, `C-304 12/2026`, `C-304 maint 3500`, `Rs 3500 C-304`, `C-304 Q3 maintenance`), three write the wing apart (`B wing 203`, `203 B wing`, `203-B`). The flat stands first among the suggestions for the five; for the three see O-11. The mix of lines is mine, so the share on a real statement is unknown (T-19).

## R2.3 Point 62, point 61, line 49

**Point 62: every form is Minor, backlog.** What happens is the same each time: the line is ticked before anybody looks, the Treasurer sees the text beside the tick and presses "Record", the amount stands on the payer's own flat until it is reversed.

| Form | How likely in real life | Severity |
|---|---|---|
| (a) `302 DEC 2026 B`, `302 SHARMA B`, `302 DUE B`, `302 TOWERS B` | Rare. The payer must be remembered for A-302, pay for B-302 and write the wing away from the number. In `302 SHARMA B` the letter is more likely an initial, and then the match is right | Minor |
| (b) `302 A/B`, `302 A B`, `A-101 WING A/B` | Rare: one person with the same number in two wings who writes it in this short form. Money for two flats goes to one; "becomes advance" is shown | Minor, the first to repair |
| (c) `302 \| B` | Very rare sign in a remark | Minor |
| (d) `302KB`, `K302B`, `302बी` | Very rare | Minor |
| (e) `0302 B`, `FLAT302 B` | Rare | Minor |
| (f) a picture sign glued between | Rare; many banks drop such signs (an assumption) | Minor |
| (g) `B@WING` | Very rare | Minor |
| (h) `WINGS B A-101`, `AB WING A-101`, and my own `B WNG A-101`, `B BLG A-101` | Rare. Words that real statements show go into `wingWords` (T-19) | Minor |

**Why not Major as in round 1:** BUG-1 and BUG-2 needed one ordinary text of any payer. These need a remembered payer, another flat with the same number in another wing, and an unusual way to write it, all at once; `A-101 WING A/B` and (h) need an unusual text that contradicts its own label. I found no form that is Critical or Major. **The rule for wings can stay as it is.**

**Point 61 now has a test:** a wing called `SHOP`, payer remembered for A-5, `5 SHOP` and `5, SHOP DEC` ask, `5` and `5 ROOM A` stay sure. With the condition taken out of `SureSigns` for a moment both lines were matched to A-5 and the test was red; the file was put back.

**Line 49, `MAINT A-101 + PARKING 12`: my answer stays "sure", and it is no defect.** I gave the same answer again when I read line 328 blind. Since N-32 the requirement says that a number HSP cannot place asks, and C-12 is a flat there. It is counted in the 93 % of AC-12.2, and the field in the file calls it an accepted price.

## R2.4 Defects and observations of round 2

| ID | Severity | What | Steps, expected, actual |
|---|---|---|---|
| **BUG-6** | Minor | A reference typed by hand with letters **behind** it is not recognised | Type a UPI payment for A-404 with the reference `633700000805UPI`. Upload a line of the same amount ten days later with `633700000805` and the text `A-404`. Expected: not ticked (AC-4.3, N-36). Actual: Matched, ticked. Within three days of the payment AC-4.5 asks. Line 136 |
| **BUG-7** | Minor | Words that say "two flats" without naming the second one | `MAINT BOTH FLATS A-101`, `A-101 AND ADJOINING FLAT`. Expected: Check, the text says the money is for more than A-101. Actual: Matched, the whole amount on A-101. The only flat named is the right one, so AC-12.1 is not touched. Lines 76, 77 |
| **BUG-8** | Minor | The forms of point 62 | R2.3. Lines 198 to 206, 208 to 211 |

All three: backlog, Phase 2, next batch; best together with T-19.

| No. | For | Observation |
|---|---|---|
| O-10 | Product owner, T-19 | Months, amounts and dates written as numbers beside a clear label ask. It is the largest part of the questions without need. Safe |
| O-11 | Architect | `B wing 203`, `203 B wing` and `203-B` suggest A-203, B-203 and C-203 alike, although the text names the wing. Nothing wrong is recorded, but the right flat is not put first. These are common ways to write a flat. In societies with numbers as wings, `FLAT 1/12` asks as well (it can be a date) |
| O-12 | T-19 | Limit L-3, seen from another side: a code that looks like a label of the society is matched (`INVOICE NO C-304`, `BRANCH B101`, `TENDER C-304 EMD`, `BATCH C304`, `ORDER ID B-203`, and a firm called `B 302 TRADERS`). BR-4 (b) asks for exactly this, so it is no defect. Money that is not from a resident should be looked at before the press |
| O-13 | Architect | Case 470: a cheque typed by hand, then the same amount as `BY TRF` with the padded cheque number in the reference column, more than three days later, is Matched. Only a line that names itself a cheque is asked for padded numbers. Rare |
| O-14 | T-19 | The payer's name is read only from texts divided by `/`. In texts divided by `-` no name is remembered, so a payer by NEFT whose text holds no flat is "No match" every month |

## R2.5 The points of round 1, through the real server

Own texts, other than those of the developer, in `StatementRecheckTesterIT`: uploaded together with sure lines, looked at, then one press on "Record"; the payments were read from the database afterwards.

| Point | What I did | Result |
|---|---|---|
| BUG-1 | `…/b-302@b/DEC`, `…/a301.meena @bank/DEC`, `…/b302@bank9/DEC` beside a whole UPI ID with `B-302` as the remark | Closed. Only the last one is recorded |
| BUG-2 | `A-301 + FLAT NO 302`, `MAINT A-301 WITH 302`, two bills with `PLUS`, beside one bill alone | Closed. Only the one bill is recorded |
| BUG-3 | Ten payments of three flats typed by hand on two days; then a file with twelve lines whose references are all filled up to 20 places, with the right flat, another flat or none in the text | Closed. None of the ten is ticked, each shows its receipt; exactly the two new ones are recorded, the sum is right, the same file again adds nothing |
| BUG-3, the form of F-005 | A payment that HSP recorded with zeros is typed without them | The form asks and names receipt and flat (also in the browser, 1280 and 390 px). A reference with another last digit, and a short one, ask nothing |
| BUG-3, V45 on a database that holds payments | `MigrationStepIT.referencesFromBeforeV45GetTheirKey`, run by me: a filled database of V44 is migrated | Every row gets its key, nothing else changes |
| BUG-4 | `UPI/…/CLEARING DUES B-302` | Closed. A transfer, recorded |
| BUG-5 | `PAID FROM A / C 302`, `N/A 302 DEC` | Closed. Both ask |
| O-1 | Wings called 1 and 11: `PAID ON 1-12`, `HALL BOOKING 11-12 AM`, `RENT FOR 11-12 2026` | All ask; `MAINT FLAT 11-12` and `FLAT NO 1-12 DEC` are recorded |
| O-2 | `IMPS RETURN B-302 ACCOUNT CLOSED`, `REV UPI A-302 DEPOSIT` | Both ask and say why |
| O-3 | A remembered payer of A-302 writes `MAINT B 302`, `302 B WING`, `FLAT 301`, `302 MAINT` | Only the last one is recorded |

## R2.6 All 77 criteria

Rows that are not named keep the evidence of section 1; their tests were run again in this round (R2.7).

| AC | Result | What is new |
|---|---|---|
| AC-1.1 to 1.4, 2.1 to 2.7, 3.1 to 3.6 (17) | ✅ | Unchanged |
| AC-4.1, 4.2, 4.4 to 4.7 (6) | ✅ | 4.4, 4.6 and 4.7 also with zeros and letters in front: `StatementReferenceIT` |
| **AC-4.3** | ✅ (was ⚠️) | BUG-3 closed. Letters **behind** a typed reference: BUG-6, Minor |
| AC-5.1, 5.2, 5.4, 5.5, 5.7, 5.8 (6) | ✅ | |
| **AC-5.3** | ✅ (was ⚠️) | BUG-2 closed. Two flats written in a rare form: BUG-7 and BUG-8, Minor |
| **AC-5.6** | ✅ (was ❌) | BUG-1 closed. Limit L-1 stays (a UPI ID cut exactly before its `@`) |
| AC-6.1 to 6.4, 6.6 to 6.8 (7) | ✅ | |
| **AC-6.5** | ✅ (was ⚠️) | BUG-4 closed |
| AC-7.1 to 7.8 (8) | ✅ | |
| AC-8.1 to 8.7 (7) | ✅ | O-14: a name is found only in texts divided by `/` |
| AC-9.1 to 9.4, 10.1 to 10.4, 11.1 to 11.8 (16) | ✅ | |
| **AC-11.9** | ⚠️ | The three new texts stand on the screen in en, hi and mr at 390 and 1280 px, nothing is cut. **No native reader** has read the Hindi and Marathi texts |
| **AC-12.1** | ⚠️ (was ❌) | None of the 781 older lines goes to a wrong flat. Of my 149 new ones the forms of BUG-8 and O-12 can. Made-up lines only, the anonymous real ones the criterion asks for do not exist yet |
| **AC-12.2** | ⚠️ **finding** | 126 of 135 lines with a sure sign are Matched: **93 %, expected are at least 95 %.** The criterion itself says that fewer is a finding and no reason to loosen AC-12.1 |
| AC-12.3, 12.4, 12.5 (3) | ✅ | 12.4: my new file is covered too |

## R2.7 Regression

| Suite | Run | Result |
|---|---|---|
| Unit tests of the matching | local | green; the two property tests read the older 781 lines |
| Integration tests of statement, billing and people, and `MigrationStepIT` | local, one after the other on one database | 680 tests, 679 green, 1 left out by its own condition (`PeopleTesterIT`, as before), 0 red |
| `StatementSpeedIT`, with nothing beside it | local | green, both limits kept |
| Browser: `bank-statements`, `bank-statements-tester` (8, one new), `billing`, `payments`, `tester-f005`, `my-dues`, `one-time-charges` and `-tester` | local, own stack | 29 of 29 |
| Everything else | GitHub, run 53265971075 (product unchanged since `55d325b5`), ten jobs | green. The run of the last commit stands in the report of the stage |

Recording, two people at once, a closed page, a broken connection, reversal, the cheque form, roles and the lists in three languages were run again in the browser with the new rule.

## R2.8 Tests added

| File | What it proves |
|---|---|
| `packages/shared/test-fixtures/bank-statement/tester-match-cases-round-2.json`, read by `TesterLinesTest` | 149 lines, among them a wing called `SHOP` (point 61). The field `defect` marks what is not met today |
| `backend/src/test/java/com/hsp/statement/StatementRecheckTesterIT.java` | R2.5 |
| `web/e2e/bank-statements-tester.spec.ts`, test "round 2" | The three new texts in three languages at two widths, one press, the question of the payment form |

One thing in my own new test was wrong at first: two flats without an owner. Such a line is matched but not ticked, because "received from" is empty; that is right.

## R2.9 Not run

- **Real bank statements** (T-19, Q12).
- A real phone, a screen reader, a native reader of Hindi and Marathi, Maestro.
- The full backend suite and the other browser tests locally; GitHub runs them.
- V45 on a database of a million payments; the memory under many uploads at once.

## ▶ START NEXT AGENT

| | |
|---|---|
| **Next agent** | `security-tester` |
| **Feature** | F-012.1 Bank statement upload and payment matching, folder `docs/features/F-012.1-bank-statement-payments/` |
| **Branch** | `feature/F-012.1-bank-statement-payments` (base `housing_society_1`) |
| **Ready to start?** | ✅ Yes: round 2 is PASS WITH MINOR ISSUES, status "Testing done" |
| **Command** | `/next-step F-012.1` |
| **Waiting on you** | Nothing blocks the security test. Q12: two real statements, made anonymous, for T-19, before the sign-off. To review when you like: Q21 to Q47 |

**Copy-paste prompt:**

> Use the **security-tester** agent for **F-012.1 Bank statement upload and payment matching** (`docs/features/F-012.1-bank-statement-payments/`).
>
> 1. Read first: `CLAUDE.md` → `01-requirements.md` → `02-design.md` (sections 0 to 12, then 15 to 18) → `03-dev-notes.md` → `04-test-report.md` (part "Round 2") → the latest note in `HANDOFF.md` (tester → security-tester, 2027-01-02).
> 2. Work on branch `feature/F-012.1-bank-statement-payments`. Never commit to `housing_society_1`.
> 3. Check before starting: status "Testing done", working tree clean, the last GitHub run of the branch green in ten jobs. If not, stop and report BLOCKED.
> 4. Your task: the security test of the whole feature → `05-security-report.md`, committed and pushed on the feature branch.
> 5. Focus on: the 25 addresses with every role and a second society; the upload (hostile `.xlsx` and `.csv`, limits, many at once); the six tables of V43, V44 and V45 under row level security, and the rights of the functions; bank texts, names and UPI IDs in logs, audit, messages and exports; the clean-up after 12 and 24 months; what a resident can read of a payment from a statement; the question of the payment form, which names receipt and flat. Watch out: the repository is public, every line made up, weaknesses described by effect only. Only Critical and High findings block (ADR-008).
> 6. Finish with `plan-check`, `handoff` and your own ▶ START NEXT AGENT block.
