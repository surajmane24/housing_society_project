package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/**
 * QA (tester) checks of the late fee, written from requirements 4.2, AC-10.5 (Q8 option A) and design 10.2 with the tester's OWN hand-worked
 * numbers (3,837.50 x rate x days / 36,500, rounded once, half up). Nothing here is taken from the developer's expectations.
 */
class QaLateFeeIT extends TimeTravelSupport {

    static final YearMonth DEC = YearMonth.of(2026, 12);
    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEB = YearMonth.of(2027, 2);
    static final YearMonth MAR = YearMonth.of(2027, 3);

    String waive(String billId, String reason) throws Exception {
        return api.post(admin, "/api/v1/bills/" + billId + "/waive-late-fee", "{\"reason\":\"" + reason + "\"}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** AC-10.5 with Q8 option A: 12 % on at the December run, Off on 20-Dec; 01-Jan gives 18.92 on a bill with no rule, 01-Feb gives 39.12. */
    @Test
    void whileOffTheEarlierBillIsStillChargedByItsOwnRule() throws Exception {
        society("TA", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        assertThat(JsonPath.<String>read(bill(flat, DEC), "$.lateFeeRule.method")).isEqualTo("SIMPLE_INTEREST");
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        // preview first: it must equal the run
        String preview = preview(JAN);
        assertThat(dec(preview, "$.lateFeeTotal")).isEqualByComparingTo("18.92");
        run(JAN);
        String jan = bill(flat, JAN);
        assertThat(JsonPath.<Object>read(jan, "$.lateFeeRule")).as("the January bill was made while Off: no rule").isNull();
        assertThat(JsonPath.<Integer>read(jan, "$.lines.length()")).isEqualTo(2);
        assertThat(dec(jan, "$.lines[1].amount")).isEqualByComparingTo("18.92"); // 3,837.50 x 12 x 15 / 36,500 = 18.9246
        assertThat(dec(jan, "$.total")).isEqualByComparingTo("3856.42");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        assertThat(JsonPath.<Object>read(feb, "$.lateFeeRule")).isNull();
        assertThat(JsonPath.<Integer>read(feb, "$.lines.length()")).isEqualTo(2);
        assertThat(dec(feb, "$.lines[1].amount")).as("46 days = 58.04 minus 18.92 charged").isEqualByComparingTo("39.12");
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).as("only December carries a rule; January and its fee do not").isEqualTo(1);
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems[0].days")).isEqualTo(46);
        // March: December 17-Dec to 28-Feb = 74 days = 3,837.50 x 12 x 74 / 36,500 = 93.3616 -> 93.36, minus 58.04 = 35.32
        day(LocalDate.of(2027, 3, 1));
        run(MAR);
        assertThat(dec(bill(flat, MAR), "$.lines[1].amount")).isEqualByComparingTo("35.32");
    }

    /** The same, but the fee of January is waived before the February run: a waived amount counts as charged, days after it still go on. */
    @Test
    void whileOffAWaiverDoesNotStopTheLaterDays() throws Exception {
        society("TB", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        waive(billId(flat, JAN), "Committee decision");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        assertThat(dec(bill(flat, FEB), "$.lines[1].amount")).isEqualByComparingTo("39.12");
        new LedgerSupport(null, null, null, null, null, owner).checkBalanceRule(java.util.UUID.fromString(flat));
    }

    /** Grace days (AC-11.6): 5 days, paid on 21-Dec: nothing; paid on 22-Dec: from 17-Dec (5 days); paid on 23-Dec: 6 days. */
    @Test
    void graceDaysByThreeFlats() throws Exception {
        society("TC", 3, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 5));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 21));
        pay(flats.get(0), "3837.50", "TCGRACE0001");
        day(LocalDate.of(2026, 12, 22));
        pay(flats.get(1), "3837.50", "TCGRACE0002");
        day(LocalDate.of(2026, 12, 23));
        pay(flats.get(2), "3837.50", "TCGRACE0003");
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(JsonPath.<Integer>read(bill(flats.get(0), JAN), "$.lines.length()")).as("paid on the last grace day: no line").isEqualTo(1);
        String b2 = bill(flats.get(1), JAN);
        assertThat(dec(b2, "$.lines[1].amount")).isEqualByComparingTo("6.31"); // 5 days: 3,837.50 x 12 x 5 / 36,500 = 6.3082
        assertThat(JsonPath.<Integer>read(b2, "$.lateFeeItems[0].days")).isEqualTo(5);
        assertThat(dec(bill(flats.get(2), JAN), "$.lines[1].amount")).isEqualByComparingTo("7.57"); // 6 days = 7.5699
    }

    /** Fixed 100.00, three runs unpaid: once. A bill paid on the due date or inside the grace days: nothing. */
    @Test
    void fixedFeeOnceAndNotWhenPaidInTime() throws Exception {
        society("TD", 3, "3837.50", LocalDate.of(2026, 11, 30), DEC, fixed("100.00", 3));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 16));
        pay(flats.get(1), "3837.50", "TDFIX000001"); // on the due date
        day(LocalDate.of(2026, 12, 19));
        pay(flats.get(2), "3837.50", "TDFIX000002"); // last grace day (16 + 3)
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(dec(bill(flats.get(0), JAN), "$.lines[1].amount")).isEqualByComparingTo("100.00");
        assertThat(JsonPath.<Integer>read(bill(flats.get(1), JAN), "$.lines.length()")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(bill(flats.get(2), JAN), "$.lines.length()")).isEqualTo(1);
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flats.get(0), FEB);
        assertThat(dec(feb, "$.lines[1].amount")).as("January's own fee only; December's is not charged again").isEqualByComparingTo("100.00");
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(1);
    }

    /** E-6 / AC-12.5: payment recorded on 03-Jan with date received 10-Dec: the fee of 01-Jan stays, the result names the bill. */
    @Test
    void aBackdatedPaymentKeepsTheFeeAndNamesTheBill() throws Exception {
        society("TE", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        day(LocalDate.of(2027, 1, 3));
        String result = payOn(flat, "3837.50", "TEBACK00001", LocalDate.of(2026, 12, 10));
        assertThat(JsonPath.<Integer>read(result, "$.lateFeeHints.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(result, "$.lateFeeHints[0].billNumber")).isEqualTo(JsonPath.<String>read(bill(flat, JAN), "$.billNumber"));
        assertThat(dec(bill(flat, JAN), "$.lines[1].amount")).as("never lowered by itself").isEqualByComparingTo("18.92");
        // February: December was paid from 10-Dec, so nothing more is due; and the fee of 18.92 is not paid back
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        // January bill (3,837.50, due 16-Jan, unpaid after the 18.92 and the payment went to December's bill and the January bill): the payment 3,837.50
        // settled December in full, so January 3,837.50 + 18.92 are open: 15 days on 3,837.50 = 18.92
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("18.92");
        new LedgerSupport(null, null, null, null, null, owner).checkBalanceRule(java.util.UUID.fromString(flat));
    }

    /** E-5: a cheque paid on time bounces after the late-fee run; the next run charges the missing days. */
    @Test
    void aReversalAfterTheRunIsChargedInTheNextRun() throws Exception {
        society("TF", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        String pay = pay(flat, "3837.50", "TFREV000001");
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(JsonPath.<Integer>read(bill(flat, JAN), "$.lines.length()")).isEqualTo(1);
        day(LocalDate.of(2027, 1, 5));
        reverse(pay);
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        // December: 17-Dec to 31-Jan = 46 days = 58.04 (the money counts as never received); January: 17 to 31 Jan = 15 days = 18.92
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(2);
        assertThat(dec(feb, "$.lateFeeItems[0].amount")).isEqualByComparingTo("58.04");
        assertThat(dec(feb, "$.lateFeeItems[1].amount")).isEqualByComparingTo("18.92");
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("76.96");
    }

    /** Rule 12 % -> Off -> 10 % over three months: every bill keeps the rule it was made with. */
    @Test
    void ruleChangesOverThreeMonths() throws Exception {
        society("TG", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        day(LocalDate.of(2027, 1, 25));
        settings(DEC, interest("10.00", 0), null);
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        assertThat(JsonPath.<Object>read(bill(flat, DEC), "$.lateFeeRule.rate").toString()).startsWith("12");
        assertThat(JsonPath.<Object>read(bill(flat, JAN), "$.lateFeeRule")).isNull();
        assertThat(JsonPath.<Object>read(bill(flat, FEB), "$.lateFeeRule.rate").toString()).startsWith("10");
        day(LocalDate.of(2027, 3, 1));
        run(MAR);
        String mar = bill(flat, MAR);
        // December (12 %): 74 days = 93.36 minus 58.04 charged = 35.32; January has no rule: nothing; February (10 %): 17 to 28 Feb = 12 days
        // = 3,837.50 x 10 x 12 / 36,500 = 12.6164 -> 12.62
        assertThat(JsonPath.<Integer>read(mar, "$.lateFeeItems.length()")).isEqualTo(2);
        assertThat(dec(mar, "$.lateFeeItems[0].amount")).isEqualByComparingTo("35.32");
        assertThat(dec(mar, "$.lateFeeItems[1].amount")).isEqualByComparingTo("12.62");
        assertThat(dec(mar, "$.lines[1].amount")).isEqualByComparingTo("47.94");
    }

    /** E-7 / BR-11: receipt date 02-Apr-2027 with date received 30-Mar-2027 is in the series 2027-28; 31-Mar gives 2026-27; the new series starts at 000001. */
    @Test
    void receiptNumberFollowsTheReceiptDateNotTheDateReceived() throws Exception {
        society("TH", 1, "100.00", LocalDate.of(2027, 3, 31), YearMonth.of(2027, 4), null);
        String flat = flats.get(0);
        day(LocalDate.of(2027, 3, 31));
        String a = payOn(flat, "10.00", "THFY0000001", LocalDate.of(2027, 3, 30));
        assertThat(JsonPath.<String>read(a, "$.payment.receiptNumber")).isEqualTo("R/2026-27/000001");
        day(LocalDate.of(2027, 4, 2));
        String b = payOn(flat, "10.00", "THFY0000002", LocalDate.of(2027, 3, 30));
        assertThat(JsonPath.<String>read(b, "$.payment.receiptNumber")).isEqualTo("R/2027-28/000001");
        day(LocalDate.of(2027, 4, 2));
        String c = payOn(flat, "10.00", "THFY0000003", LocalDate.of(2027, 4, 2));
        assertThat(JsonPath.<String>read(c, "$.payment.receiptNumber")).isEqualTo("R/2027-28/000002");
    }
}
