package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillRunOutcome;
import com.hsp.billing.service.BillRunService;
import com.hsp.common.tenancy.SocietyContext;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * F-005 US-11 (AC-11.1 to 11.12, 5.6, 10.5; design 9.5): the late fee on the next monthly bill, with the clock set to given days.
 * Amounts are the hand-worked ones of requirements 4.1 and 4.2: 3,837.50 at 12 % over 365 days, due 16 of the month, bills on day 1.
 */
class LateFeeRunIT extends TimeTravelSupport {

    static final YearMonth DEC = YearMonth.of(2026, 12);
    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEB = YearMonth.of(2027, 2);
    static final YearMonth MAR = YearMonth.of(2027, 3);

    @Autowired BillRunService runs;

    String num(String bill) {
        return JsonPath.read(bill, "$.billNumber");
    }

    @Test
    void lineAndItemsByHandAndBySystemAndCumulative() throws Exception {
        society("LA", 2, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        pay(flats.get(1), "3837.50", "UPI0000011"); // flat 2 pays Dec on time
        // 01-Jan by hand: flat 1 is late for December: 15 days, 18.92; flat 2 has no late fee line
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String jan1 = bill(flats.get(0), JAN);
        assertThat(dec(jan1, "$.total")).isEqualByComparingTo("3856.42");
        assertThat(JsonPath.<Integer>read(jan1, "$.lines.length()")).isEqualTo(2);
        assertThat(JsonPath.<String>read(jan1, "$.lines[1].source")).isEqualTo("PENALTY");
        assertThat(JsonPath.<String>read(jan1, "$.lines[1].headName")).isEqualTo("Late fee");
        assertThat(dec(jan1, "$.lines[1].amount")).isEqualByComparingTo("18.92");
        assertThat(JsonPath.<Object>read(jan1, "$.lines[1].method")).isNull();
        assertThat(JsonPath.<Integer>read(jan1, "$.lateFeeItems[0].days")).isEqualTo(15);
        assertThat(JsonPath.<String>read(jan1, "$.lateFeeItems[0].countedTo")).isEqualTo("2026-12-31");
        String jan2 = bill(flats.get(1), JAN);
        assertThat(JsonPath.<Integer>read(jan2, "$.lines.length()")).isEqualTo(1);
        assertThat(dec(jan2, "$.total")).isEqualByComparingTo("3837.50");
        // 01-Feb by the system: December 46 days = 58.04 - 18.92 = 39.12, January 15 days = 18.92, together 58.04 (AC-11.3)
        day(LocalDate.of(2027, 2, 1));
        BillRunOutcome outcome = SocietyContext.runAs(admin.society().getId(), () -> runs.generateSystem(LocalDate.of(2027, 2, 1)));
        assertThat(outcome).isEqualTo(BillRunOutcome.DONE);
        String feb1 = bill(flats.get(0), FEB);
        assertThat(dec(feb1, "$.lines[1].amount")).isEqualByComparingTo("58.04");
        assertThat(JsonPath.<Integer>read(feb1, "$.lateFeeItems.length()")).isEqualTo(2);
        assertThat(JsonPath.<String>read(feb1, "$.lateFeeItems[0].billNumber")).isEqualTo(num(bill(flats.get(0), DEC)));
        assertThat(JsonPath.<Integer>read(feb1, "$.lateFeeItems[0].days")).isEqualTo(46);
        assertThat(dec(feb1, "$.lateFeeItems[0].amount")).isEqualByComparingTo("39.12");
        assertThat(dec(feb1, "$.lateFeeItems[1].amount")).isEqualByComparingTo("18.92");
        // the audit row of the run holds the late-fee total: flat 1 58.04 + flat 2 (its January bill, 15 days) 18.92
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'BILL_RUN' and detail->>'lateFeeTotal' = '76.96'", Integer.class,
                admin.society().getId())).isEqualTo(1);
    }

    @Test
    void fixedAmountIsChargedOncePerLateBill() throws Exception {
        society("LB", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, fixed("100.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(dec(bill(flats.get(0), JAN), "$.lines[1].amount")).isEqualByComparingTo("100.00"); // December, once
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flats.get(0), FEB);
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("100.00"); // only January now: December is not charged again
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(feb, "$.lateFeeItems[0].billNumber")).isEqualTo(num(bill(flats.get(0), JAN)));
        day(LocalDate.of(2027, 3, 1));
        run(MAR);
        assertThat(dec(bill(flats.get(0), MAR), "$.lines[1].amount")).isEqualByComparingTo("100.00"); // only February
    }

    @Test
    void notOnTheLateFeeLineNorOnOpeningDuesNorOnBillsMadeWhileOff() throws Exception {
        society("LC", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, null); // late fee never set: Off (AC-10.1)
        String flat = flats.get(0);
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "1000.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(DEC); // made while Off: carries no rule
        assertThat(JsonPath.<Object>read(bill(flat, DEC), "$.lateFeeRule")).isNull();
        // switched on before January: the December bill has no rule, so it is never charged; neither are the opening dues
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, interest("12.00", 0), null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String jan = bill(flat, JAN);
        assertThat(JsonPath.<Integer>read(jan, "$.lines.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(jan, "$.lateFeeRule.method")).isEqualTo("SIMPLE_INTEREST");
        // February: the January bill is late for 15 days on ITS charges 3,837.50 (not on 3,837.50 plus a late fee): 18.92
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("18.92");
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(1);
        // March: January 43 days at 3,837.50 = 54.2, minus 18.92 = 35.3x; February 15 days = 18.92 (late fee of 18.92 on the February bill is not in its base)
        day(LocalDate.of(2027, 3, 1));
        run(MAR);
        String mar = bill(flat, MAR);
        assertThat(JsonPath.<Integer>read(mar, "$.lateFeeItems.length()")).isEqualTo(2);
        assertThat(dec(mar, "$.lateFeeItems[1].amount")).isEqualByComparingTo("15.14"); // Feb due 16-Feb, run 1-Mar: 17-28 Feb = 12 days: 3,837.50 x 12 x 12 / 36,500 = 15.14
    }

    @Test
    void previewEqualsTheRunAndSavesNothing() throws Exception {
        society("LD", 2, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        pay(flats.get(1), "3837.50", "UPI0000021");
        day(LocalDate.of(2027, 1, 1));
        long billsBefore = owner.queryForObject("select count(*) from bill where society_id = ?", Long.class, admin.society().getId());
        long auditBefore = owner.queryForObject("select count(*) from audit_log where society_id = ?", Long.class, admin.society().getId());
        String preview = preview(JAN);
        assertThat(JsonPath.<Integer>read(preview, "$.lateFeeFlats")).isEqualTo(1);
        assertThat(dec(preview, "$.lateFeeTotal")).isEqualByComparingTo("18.92");
        assertThat(dec(preview, "$.grandTotal")).isEqualByComparingTo("7693.92"); // 3,856.42 + 3,837.50
        assertThat(dec(preview, "$.flats[0].lateFee")).isEqualByComparingTo("18.92");
        assertThat(JsonPath.<Object>read(preview, "$.flats[1].lateFee")).isNull();
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ?", Long.class, admin.society().getId())).isEqualTo(billsBefore);
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ?", Long.class, admin.society().getId())).isEqualTo(auditBefore);
        String run = run(JAN);
        assertThat(dec(run, "$.total")).isEqualByComparingTo(dec(preview, "$.grandTotal"));
    }

    @Test
    void aFlatWithOnlyALateFeeGetsABillWithOnlyThatLine() throws Exception {
        society("LE", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        // from January the head has a rate for commercial flats only: the (residential) flat has no charge line
        String head = PaymentsApi.read(api.get(admin, "/api/v1/charge-heads"), "$.items[0].id");
        long version = api.headVersion(admin, head);
        day(LocalDate.of(2026, 12, 20));
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-01\",\"residentialRate\":null,\"commercialRate\":\"500.00\",\"unitRate\":null,\"version\":" + version + "}")
                .andExpect(status().isCreated());
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String jan = bill(flats.get(0), JAN);
        assertThat(JsonPath.<Integer>read(jan, "$.lines.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(jan, "$.lines[0].source")).isEqualTo("PENALTY");
        assertThat(dec(jan, "$.total")).isEqualByComparingTo("18.92");
    }

    @Test
    void twoMonthsOnTheSameDayChargeTheLateFeeOnTheFirstOnly() throws Exception {
        society("LF", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2027, 2, 1));
        run(JAN);
        run(FEB);
        String jan = bill(flats.get(0), JAN);
        String feb = bill(flats.get(0), FEB);
        assertThat(dec(jan, "$.lines[1].amount")).isEqualByComparingTo("58.04"); // December, 46 days
        assertThat(JsonPath.<Integer>read(feb, "$.lines.length()")).isEqualTo(1);
        assertThat(dec(feb, "$.total")).isEqualByComparingTo("3837.50");
    }

    @Test
    void aReversedPaymentCountsAsNeverReceivedAndTheNextRunChargesTheMissingDays() throws Exception {
        society("LG", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        String paid = pay(flat, "3837.50", "UPI0000031"); // late: 17 to 19 Dec = 3 days = 3.78
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(dec(bill(flat, JAN), "$.lines[1].amount")).isEqualByComparingTo("3.78");
        // the January bill is paid on its due date; then the December payment bounces (E-5)
        day(LocalDate.of(2027, 1, 16));
        pay(flat, "3837.50", "UPI0000032");
        day(LocalDate.of(2027, 1, 20));
        reverse(paid);
        // the reversed payment never happened: January's 3,837.50 first settles December (oldest), so now both are open
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isGreaterThanOrEqualTo(1);
        // the payment of 16-Jan went to January (money never moves): December is unpaid from 17-Dec to 31-Jan = 46 days = 58.04, minus 3.78 already charged = 54.26
        assertThat(JsonPath.<String>read(feb, "$.lateFeeItems[0].billNumber")).isEqualTo(num(bill(flat, DEC)));
        assertThat(dec(feb, "$.lateFeeItems[0].amount")).isEqualByComparingTo("54.26");
    }

    @Test
    void eachBillKeepsTheRuleInForceWhenItWasMade() throws Exception {
        society("LH", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN); // Off: the new bill carries no rule, but the December bill is still late by ITS rule (Q8 option A, AC-10.5)
        String jan = bill(flat, JAN);
        assertThat(JsonPath.<Object>read(jan, "$.lateFeeRule")).isNull();
        assertThat(JsonPath.<Integer>read(jan, "$.lines.length()")).isEqualTo(2);
        assertThat(dec(jan, "$.lines[1].amount")).isEqualByComparingTo("18.92"); // 17 to 31 Dec = 15 days: 3,837.50 x 15 x 12 / 36,500
        assertThat(JsonPath.<Integer>read(jan, "$.lateFeeItems.length()")).isEqualTo(1);
        day(LocalDate.of(2027, 1, 20));
        settings(DEC, interest("10.00", 0), null);
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        assertThat(dec(feb, "$.lateFeeRule.rate")).isEqualByComparingTo("10.00");
        // the December bill keeps ITS 12 %: 17-Dec to 31-Jan = 46 days = 58.04, minus 18.92 charged on January = 39.12; the January bill has no rule: nothing
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("39.12");
        assertThat(JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(feb, "$.lateFeeItems[0].billNumber")).isEqualTo(num(bill(flat, DEC)));
        assertThat(dec(bill(flat, DEC), "$.lateFeeRule.rate")).isEqualByComparingTo("12.00");
    }

    @Test
    void whileOffThePreviewEqualsTheRunAndTheFeeOfEarlierBillsGoesOn() throws Exception {
        society("LK", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        String preview = preview(JAN);
        assertThat(JsonPath.<Integer>read(preview, "$.lateFeeFlats")).isEqualTo(1);
        assertThat(dec(preview, "$.lateFeeTotal")).isEqualByComparingTo("18.92");
        assertThat(dec(preview, "$.flats[0].lateFee")).isEqualByComparingTo("18.92");
        assertThat(dec(preview, "$.grandTotal")).isEqualByComparingTo("3856.42");
        String run = run(JAN);
        assertThat(dec(run, "$.total")).isEqualByComparingTo(dec(preview, "$.grandTotal"));
        assertThat(JsonPath.<Object>read(bill(flats.get(0), JAN), "$.lateFeeRule")).isNull();
    }

    @Test
    void whileOffTheAutomaticRunChargesTheEarlierBillsToo() throws Exception {
        society("LL", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        BillRunOutcome outcome = SocietyContext.runAs(admin.society().getId(), () -> runs.generateSystem(LocalDate.of(2027, 1, 1)));
        assertThat(outcome).isEqualTo(BillRunOutcome.DONE);
        String jan = bill(flats.get(0), JAN);
        assertThat(dec(jan, "$.lines[1].amount")).isEqualByComparingTo("18.92");
        assertThat(JsonPath.<Object>read(jan, "$.lateFeeRule")).isNull();
        // and the next one charges the missing days of December only, never the January bill
        day(LocalDate.of(2027, 2, 1));
        outcome = SocietyContext.runAs(admin.society().getId(), () -> runs.generateSystem(LocalDate.of(2027, 2, 1)));
        assertThat(outcome).isEqualTo(BillRunOutcome.DONE);
        assertThat(dec(bill(flats.get(0), FEB), "$.lines[1].amount")).isEqualByComparingTo("39.12");
    }

    @Test
    void whileOffAFixedAmountBillThatIsLateIsChargedOnce() throws Exception {
        society("LM", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, fixed("100.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String jan = bill(flats.get(0), JAN);
        assertThat(dec(jan, "$.lines[1].amount")).isEqualByComparingTo("100.00");
        assertThat(JsonPath.<Object>read(jan, "$.lateFeeRule")).isNull();
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flats.get(0), FEB);
        assertThat(JsonPath.<Integer>read(feb, "$.lines.length()")).isEqualTo(1); // December is not charged a second time; January carries no rule
        assertThat(JsonPath.<Object>read(feb, "$.lateFeeItems.length()")).isEqualTo(0);
    }

    @Test
    void whileOffAWaivedLateFeeIsNotOwedAndNotChargedAgain() throws Exception {
        society("LN", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 20));
        settings(DEC, OFF, null);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String janId = billId(flat, JAN);
        api.post(admin, "/api/v1/bills/" + janId + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andExpect(status().isOk());
        assertThat(outstanding(account(flat), num(bill(flat, JAN)))).isEqualByComparingTo("3837.50"); // the 18.92 is waived
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        // the waived 18.92 counts as charged: only the days after it are charged for December
        assertThat(dec(bill(flat, FEB), "$.lines[1].amount")).isEqualByComparingTo("39.12");
    }

    @Test
    void theDayBoundariesWithTheClockOnEachDay() throws Exception {
        society("LI", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 5));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        // due 16-Dec, 5 grace days: last grace day 21-Dec
        for (String[] c : new String[][] {{"2026-12-16", "0.00"}, {"2026-12-17", "0.00"}, {"2026-12-21", "0.00"}, {"2026-12-22", "6.31"}, {"2026-12-31", "17.66"}, {"2027-01-01", "18.92"}}) {
            day(LocalDate.parse(c[0]));
            assertThat(dec(preview(JAN), "$.lateFeeTotal")).as("preview on " + c[0]).isEqualByComparingTo(c[1]);
        }
    }

    @Test
    void fixedAmountOnTheDayAfterTheDueDateHasNoDays() throws Exception {
        society("LJ", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, fixed("100.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 16));
        assertThat(dec(preview(JAN), "$.lateFeeTotal")).isEqualByComparingTo("0.00");
        day(LocalDate.of(2026, 12, 17));
        assertThat(dec(preview(JAN), "$.lateFeeTotal")).isEqualByComparingTo("100.00");
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        assertThat(JsonPath.<Integer>read(bill(flats.get(0), JAN), "$.lateFeeItems[0].days")).isEqualTo(15);
    }

    @Test
    void theFinancialYearBoundaryAndALeapDay() throws Exception {
        society("LK", 1, "3837.50", LocalDate.of(2027, 2, 28), YearMonth.of(2027, 3), interest("12.00", 0));
        day(LocalDate.of(2027, 3, 1));
        run(YearMonth.of(2027, 3));
        day(LocalDate.of(2027, 3, 31));
        assertThat(dec(preview(YearMonth.of(2027, 4)), "$.lateFeeTotal")).isEqualByComparingTo("17.66"); // 17 to 30 March = 14 days
        day(LocalDate.of(2027, 4, 1));
        run(YearMonth.of(2027, 4));
        String apr = bill(flats.get(0), YearMonth.of(2027, 4));
        assertThat(num(apr)).startsWith("2027-28/000001");
        assertThat(dec(apr, "$.lines[1].amount")).isEqualByComparingTo("18.92"); // 17 to 31 March = 15 days
        // 29 February 2028
        society("LL", 1, "3837.50", LocalDate.of(2028, 1, 31), YearMonth.of(2028, 2), interest("12.00", 0));
        day(LocalDate.of(2028, 2, 1));
        run(YearMonth.of(2028, 2));
        day(LocalDate.of(2028, 2, 28));
        assertThat(dec(preview(YearMonth.of(2028, 3)), "$.lateFeeTotal")).isEqualByComparingTo("13.88"); // 17 to 27 Feb = 11 days
        day(LocalDate.of(2028, 3, 1));
        assertThat(dec(preview(YearMonth.of(2028, 3)), "$.lateFeeTotal")).isEqualByComparingTo("16.40"); // 17 to 29 Feb = 13 days: 3,837.50 x 13 x 12 / 36,500 = 16.4014
    }
}
