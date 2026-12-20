package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.repository.PaymentRepository;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.DuesLedger;
import com.hsp.billing.service.NumberSeries;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-005 requirements 4.1 as ONE automated test (design 10.2, AC-4.1 to 4.3, 5.2, 11.1): flat A-302 lives through eight business days,
 * with the clock set to each day. After every step all six amounts of the row are compared (opening dues, December, January and
 * February bills, advance, flat dues) and the balance rule BR-5 is checked from the documents.
 */
class WorkedExampleIT extends TimeTravelSupport {

    @Autowired TransactionTemplate tx;
    @Autowired BillingLock lock;
    @Autowired NumberSeries numbers;
    @Autowired PaymentRepository payments;
    @Autowired DuesLedger ledger;

    record Row(String opening, String dec, String jan, String feb, String advance, String dues) {}

    void check(String step, Row want, String decNo, String janNo, String febNo) throws Exception {
        String a = account(flats.get(0));
        Row got = new Row(openingOutstanding(a).toPlainString(), decNo == null ? "0.00" : outstanding(a, decNo).toPlainString(), janNo == null ? "0.00" : outstanding(a, janNo).toPlainString(),
                febNo == null ? "0.00" : outstanding(a, febNo).toPlainString(), dec(a, "$.advance").toPlainString(), dec(a, "$.totalDues").toPlainString());
        assertThat(got).as(step).isEqualTo(want);
        new LedgerSupport(tx, lock, numbers, payments, ledger, owner).checkBalanceRule(UUID.fromString(flats.get(0)));
    }

    @Test
    void theEightRowsOfTheWorkedExample() throws Exception {
        society("A", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        String flat = flats.get(0);
        String yearStart = "2026-27/";

        // 30-Nov-2026: opening dues 1,500.00
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "1500.00", null, null))).andExpect(status().isOk());
        check("30-Nov", new Row("1500.00", "0.00", "0.00", "0.00", "0.00", "1500.00"), null, null, null);

        // 01-Dec-2026: December bill 3,837.50, due 16-Dec
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        String dec = bill(flat, YearMonth.of(2026, 12));
        assertThat(dec).contains("\"dueDate\":\"2026-12-16\"");
        String decNo = com.jayway.jsonpath.JsonPath.read(dec, "$.billNumber");
        assertThat(decNo).startsWith(yearStart);
        check("01-Dec", new Row("1500.00", "3837.50", "0.00", "0.00", "0.00", "5337.50"), decNo, null, null);

        // 10-Dec-2026: UPI 2,000.00 = 1,500.00 + 500.00
        day(LocalDate.of(2026, 12, 10));
        pay(flat, "2000.00", "UPI0000001");
        check("10-Dec", new Row("0.00", "3337.50", "0.00", "0.00", "0.00", "3337.50"), decNo, null, null);

        // 12-Dec-2026: cheque 5,000.00 = 3,337.50 + advance 1,662.50
        day(LocalDate.of(2026, 12, 12));
        String cheque = com.jayway.jsonpath.JsonPath.read(api.pay(admin, PaymentsApi.form(flat, "5000.00", "CHEQUE", LocalDate.of(2026, 12, 12), null, "000321", LocalDate.of(2026, 12, 12), "State Bank", "Asha Patil", null))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.payment.id");
        check("12-Dec", new Row("0.00", "0.00", "0.00", "0.00", "1662.50", "0.00"), decNo, null, null);

        // 01-Jan-2027: January bill 3,837.50, due 16-Jan; the advance is used, and there is no late fee (December was paid on 12-Dec)
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        String jan = bill(flat, YearMonth.of(2027, 1));
        String janNo = com.jayway.jsonpath.JsonPath.read(jan, "$.billNumber");
        assertThat(dec(jan, "$.total")).isEqualByComparingTo("3837.50");
        assertThat(jan).contains("\"lateFeeItems\":[]");
        assertThat(dec(jan, "$.settlement.outstanding")).isEqualByComparingTo("2175.00");
        check("01-Jan", new Row("0.00", "0.00", "2175.00", "0.00", "0.00", "2175.00"), decNo, janNo, null);

        // 05-Jan-2027: the cheque bounced and is reversed
        day(LocalDate.of(2027, 1, 5));
        api.post(admin, "/api/v1/payments/" + cheque + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}").andExpect(status().isOk());
        check("05-Jan", new Row("0.00", "3337.50", "3837.50", "0.00", "0.00", "7175.00"), decNo, janNo, null);

        // 20-Jan-2027: UPI 4,000.00 = 3,337.50 + 662.50
        day(LocalDate.of(2027, 1, 20));
        pay(flat, "4000.00", "UPI0000002");
        check("20-Jan", new Row("0.00", "0.00", "3175.00", "0.00", "0.00", "3175.00"), decNo, janNo, null);

        // 01-Feb-2027: February bill 3,891.12 = 3,837.50 + late fee 53.62 (December 37.31 + January 16.31)
        day(LocalDate.of(2027, 2, 1));
        run(YearMonth.of(2027, 2));
        String feb = bill(flat, YearMonth.of(2027, 2));
        String febNo = com.jayway.jsonpath.JsonPath.read(feb, "$.billNumber");
        assertThat(dec(feb, "$.total")).isEqualByComparingTo("3891.12");
        assertThat(dec(feb, "$.lines[0].amount")).isEqualByComparingTo("3837.50");
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lines[1].source")).isEqualTo("PENALTY");
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lines[1].headName")).isEqualTo("Late fee");
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("53.62");
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(feb, "$.lateFeeItems.length()")).isEqualTo(2);
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lateFeeItems[0].billNumber")).isEqualTo(decNo);
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(feb, "$.lateFeeItems[0].days")).isEqualTo(34);
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lateFeeItems[0].countedTo")).isEqualTo("2027-01-19");
        assertThat(dec(feb, "$.lateFeeItems[0].amount")).isEqualByComparingTo("37.31");
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lateFeeItems[1].billNumber")).isEqualTo(janNo);
        assertThat(com.jayway.jsonpath.JsonPath.<Integer>read(feb, "$.lateFeeItems[1].days")).isEqualTo(15);
        assertThat(dec(feb, "$.lateFeeItems[1].amount")).isEqualByComparingTo("16.31");
        assertThat(com.jayway.jsonpath.JsonPath.<String>read(feb, "$.lateFeeRule.method")).isEqualTo("SIMPLE_INTEREST");
        check("01-Feb", new Row("0.00", "0.00", "3175.00", "3891.12", "0.00", "7066.12"), decNo, janNo, febNo);
        // BR-5 by hand: 1,500.00 + 3,837.50 + 3,837.50 + 3,891.12 - 2,000.00 - 4,000.00 = 7,066.12
        assertThat(new BigDecimal("1500.00").add(new BigDecimal("3837.50")).add(new BigDecimal("3837.50")).add(new BigDecimal("3891.12")).subtract(new BigDecimal("6000.00")))
                .isEqualByComparingTo("7066.12");
        assertThat(owner.queryForObject("select late_fee_total from bill where bill_number = ? and society_id = ?", BigDecimal.class, febNo, admin.society().getId())).isEqualByComparingTo("53.62");
    }
}
