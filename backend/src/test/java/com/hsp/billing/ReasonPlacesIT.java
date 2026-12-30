package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * B-055 (AC-B055.1, .2): the five places of billing where a person has to write a reason. Each refuses a reason that is short once what cannot be
 * seen is gone, changes nothing then, and stores the cleaned text. The other places: {@code ExpenseTesterIT}, {@code NoticeChangeWithdrawIT},
 * {@code ComplaintTextRemovalIT}, {@code ComplaintStepsIT}, {@code ComplaintRaiserStepsIT}.
 */
class ReasonPlacesIT extends OneTimeSupport {

    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);
    /** One letter, or nothing that can be seen, padded in every way. */
    private static final List<String> SHORT = List.of("x    ", "\u00a0\u00a0x\u00a0\u00a0\u00a0", "x\u200b\u200b\u200b\u200b", "\u00a0\u00a0\u00a0\u00a0\u00a0", "\ufeff\u2060\u200b\u200d\u200c", "\u2003four\u3000", "");

    private void place(String path, String rest, String storedIn) throws Exception {
        for (String reason : SHORT) {
            String answer = api.post(admin, path, "{\"reason\":\"" + reason + "\"" + rest + "}").andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<List<String>>read(answer, "$.fieldErrors[*].field")).as("%s with <%s>", path, reason).containsExactly("reason");
        }
        assertThat(owner.queryForObject("select count(*) from " + storedIn.split("\\.")[0] + " where society_id = ? and " + storedIn.split("\\.")[1] + " is not null", Integer.class, societyId()))
                .as("nothing happened").isZero();
        api.post(admin, path, "{\"reason\":\"\u200b\u00a0 चुकीची रक्कम \u3000\u200d\"" + rest + "}").andExpect(status().isOk());
        assertThat(owner.queryForList("select distinct " + storedIn.split("\\.")[1] + " from " + storedIn.split("\\.")[0] + " where society_id = ? and " + storedIn.split("\\.")[1] + " is not null",
                String.class, societyId())).containsExactly("चुकीची रक्कम");
    }

    @Test
    void reverseAPaymentWaiveAFeeCancelAMonth() throws Exception {
        society("RP", 1, "3837.50", LocalDate.of(2026, 12, 31), JAN, interest("12.00", 0));
        String flat = flats.get(0);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        String payment = pay(flat, "100.00", "UPI0000RP1");
        place("/api/v1/payments/" + payment + "/reverse", ",\"kind\":\"PAYMENT_FAILED\",\"version\":0", "payment.reversal_reason");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        place("/api/v1/bills/" + billId(flat, FEB) + "/waive-late-fee", "", "late_fee_waiver.reason");
        place("/api/v1/bills/cancel-month", ",\"month\":\"2027-02\",\"confirmMonth\":\"2027-02\"", "bill.cancel_reason");
    }

    @Test
    void cancelABill() throws Exception {
        society("RB", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        place("/api/v1/bills/" + oneTimeBill(charge, flats.get(0)) + "/cancel", ",\"version\":0", "bill.cancel_reason");
    }

    @Test
    void cancelACharge() throws Exception {
        society("RC", 2, "500.00", TODAY, JAN, OFF);
        useCharges();
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        place(ChargesApi.URL + "/" + charge + "/cancel", ",\"confirmLiveBills\":2", "one_time_charge.cancel_reason");
    }
}
