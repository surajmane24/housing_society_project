package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** QA (tester), F-006: cases of the requirements that the developer's tests leave open, with the tester's own numbers. */
class OneTimeTesterIT extends OneTimeSupport {

    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);

    @Autowired NotificationTestSupport nts;

    private String json(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletResponse cancelBill(String bill) throws Exception {
        return api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Issued by mistake\",\"version\":0}").andReturn().getResponse();
    }

    private MockHttpServletResponse cancelCharge(String charge, int live) throws Exception {
        return api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"Issued by mistake\",\"confirmLiveBills\":" + live + "}").andReturn().getResponse();
    }

    private LoggedIn as(Member m) {
        return login.login(m, "WEB");
    }

    private void ownerSince(String flat, Member m, String since) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isCreated());
    }

    /** TC-1.4: exactly half a paisa goes up (0.50 x 100.01 = 50.005 -> 50.01), just below it goes down, on the bill as in the preview. */
    @Test
    void halfAPaisaIsRoundedUp() throws Exception {
        society("QA", 3, "500.00", TODAY, JAN, OFF);
        useCharges();
        owner.update("update flat set area = 100.01 where id = ?::uuid", flats.get(0));
        owner.update("update flat set area = 100.00 where id = ?::uuid", flats.get(1));
        owner.update("update flat set area = 612.75 where id = ?::uuid", flats.get(2));
        String half = ChargesApi.form("Half", "OTHER", null, "PER_SQFT", "\"0.50\"", "ALL_FLATS", null, DUE);
        assertThat((List<String>) JsonPath.read(charges.preview(admin, half).andReturn().getResponse().getContentAsString(), "$.flats[*].amount")).containsExactly("50.01", "50.00", "306.38");
        assertThat(dec(charges.issue(admin, half), "$.total")).isEqualByComparingTo("406.39");
        String example = ChargesApi.form("Example", "OTHER", null, "PER_SQFT", "\"12.35\"", "SELECTED_FLATS", List.of(flats.get(2)), DUE);
        assertThat(dec(charges.issue(admin, example), "$.total")).isEqualByComparingTo("7567.46");
    }

    /** TC-3.1: the title is in the flat account, in "Record payment" and in the payment, not only the number. */
    @Test
    void everyDueRowNamesTheCharge() throws Exception {
        society("QB", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        String flat = flats.get(0);
        charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        assertThat((String) JsonPath.read(account(flat), "$.dues[0].title")).isEqualTo("Lift repair");
        String preview = api.post(admin, "/api/v1/payments/preview", "{\"flatId\":\"" + flat + "\",\"amount\":\"400.00\"}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(preview).contains("\"title\":\"Lift repair\"").contains("\"dueDate\":\"2027-01-07\"");
        String payment = pay(flat, "400.00", "UPI0000QB01");
        assertThat(json(admin, "/api/v1/payments/" + payment)).contains("\"title\":\"Lift repair\"");
        assertThat(PdfText.of(api.get(admin, "/api/v1/payments/" + payment + "/receipt").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())).contains("Lift repair");
    }

    /** TC-3.5: 10,000.00 due 07-Jan, 5 grace days, run on 01-Feb. The days count as for a monthly bill with the same dates and rule. */
    @Test
    void lateFeeWithGraceDaysIsTheSameAsForAMonthlyBill() throws Exception {
        society("QC", 2, "10000.00", LocalDate.of(2026, 12, 31), JAN, interest("12.00", 5));
        useCharges();
        day(LocalDate.of(2027, 1, 1));
        run(JAN); // due 16-Jan, both flats
        charges.issue(admin, ChargesApi.fixed("Lift repair", "10000.00", LocalDate.of(2027, 1, 16), flats.get(1)));
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String monthlyOnly = bill(flats.get(0), FEB);
        String both = bill(flats.get(1), FEB);
        List<String> one = JsonPath.read(monthlyOnly, "$.lateFeeItems[*].amount");
        List<String> two = JsonPath.read(both, "$.lateFeeItems[*].amount");
        assertThat(one).hasSize(1);
        assertThat(two).containsExactly(one.get(0), one.get(0));
        for (String f : flats) {
            Br5Check.check(owner, account(f), f, "late fee");
        }
    }

    /** TC-5.1: cancelling one bill writes one audit row with number, reason and charge; no title and no name. */
    @Test
    void cancelOfOneBillIsAudited() throws Exception {
        society("QD", 2, "500.00", TODAY, JAN, OFF);
        useCharges();
        String charge = charges.issueId(admin, ChargesApi.fixed("Quokka levy", "1000.00", DUE));
        String bill = oneTimeBill(charge, flats.get(0));
        assertThat(cancelBill(bill).getStatus()).isEqualTo(200);
        var rows = owner.queryForList("select detail::text from audit_log where society_id = ? and action = 'BILL_CANCELLED' and target_id = ?::uuid", String.class, societyId(), bill);
        assertThat(rows).singleElement().satisfies(d -> {
            assertThat((String) JsonPath.read(d, "$.reason")).isEqualTo("Issued by mistake");
            assertThat((Boolean) JsonPath.read(d, "$.bulk")).isFalse();
            assertThat((String) JsonPath.read(d, "$.chargeId")).isEqualTo(charge);
            assertThat(d).doesNotContain("Quokka").doesNotContain("Test Person").doesNotContain("+91");
        });
        api.get(admin, ChargesApi.URL + "/" + charge).andExpect(jsonPath("$.status").value("PARTLY_CANCELLED")).andExpect(jsonPath("$.liveBills").value(1)).andExpect(jsonPath("$.outstanding").value("1000.00"));
    }

    /** TC-5.2, 5.4: a bill settled partly from an advance and partly by a payment recorded for it is refused; only from an advance is allowed. */
    @Test
    void advanceAndPaymentOnOneCharge() throws Exception {
        society("QE", 3, "500.00", TODAY, JAN, OFF);
        useCharges();
        pay(flats.get(0), "300.00", "UPI0000QE01"); // advances of flat 1 and 2
        pay(flats.get(1), "1200.00", "UPI0000QE02");
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        String direct = pay(flats.get(0), "200.00", "UPI0000QE03"); // recorded for the bill
        String first = oneTimeBill(charge, flats.get(0));
        assertThat(cancelBill(first).getContentAsString()).contains("BILL_HAS_PAYMENT");
        assertThat(cancelCharge(charge, 3).getContentAsString()).contains("BILL_HAS_PAYMENT").contains(owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, first));
        assertThat(count("bill", "status = 'CANCELLED'")).isZero();
        reverse(direct);
        assertThat(cancelCharge(charge, 3).getStatus()).isEqualTo(200);
        assertThat(dec(account(flats.get(0)), "$.advance")).isEqualByComparingTo("300.00");
        assertThat(dec(account(flats.get(1)), "$.advance")).isEqualByComparingTo("1200.00");
        assertThat(dec(account(flats.get(2)), "$.totalDues")).isEqualByComparingTo("0.00");
        for (String f : flats) {
            Br5Check.check(owner, account(f), f, "whole charge cancelled");
        }
        // the freed money pays the next bill
        String next = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Painting", "250.00", DUE, flats.get(0))), flats.get(0));
        api.get(admin, "/api/v1/bills/" + next).andExpect(jsonPath("$.settlement.paymentStatus").value("PAID"));
        assertThat(dec(account(flats.get(0)), "$.advance")).isEqualByComparingTo("50.00");
    }

    /** TC-5.8 (design 10.3): "Cancel whole charge" and a payment on one of its bills at the same moment, ten rounds: one wins, nothing half done. */
    @Test
    void cancelWholeChargeAgainstAPayment() throws Exception {
        for (int round = 1; round <= 10; round++) {
            society("QF" + round, 2, "500.00", TODAY, JAN, OFF);
            useCharges();
            String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "100.00", DUE));
            String form = PaymentsApi.form(flats.get(0), "40.00", "UPI", TODAY, "QARACE" + round, null, null, null, "Asha Patil", null);
            CountDownLatch go = new CountDownLatch(1);
            var pool = Executors.newFixedThreadPool(2);
            try {
                Callable<MockHttpServletResponse> cancel = () -> {
                    go.await();
                    return cancelCharge(charge, 2);
                };
                Callable<Integer> pay = () -> {
                    go.await();
                    return api.pay(admin, form).andReturn().getResponse().getStatus();
                };
                var c = pool.submit(cancel);
                var p = pool.submit(pay);
                go.countDown();
                assertThat(p.get()).as("payment, round %d", round).isEqualTo(201);
                MockHttpServletResponse cancelled = c.get();
                assertThat(cancelled.getStatus()).as("round %d", round).isIn(200, 409);
                boolean done = cancelled.getStatus() == 200;
                assertThat(count("bill", "status = 'CANCELLED'")).as("all or none, round %d", round).isEqualTo(done ? 2 : 0);
                assertThat(count("one_time_charge", "cancelled_at is not null")).isEqualTo(done ? 1 : 0);
                if (!done) {
                    assertThat(cancelled.getContentAsString()).containsAnyOf("BILLING_BUSY", "BILL_HAS_PAYMENT");
                }
                for (String f : flats) {
                    Br5Check.check(owner, account(f), f, "round " + round);
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }

    /** TC-6.2, 7.3, E-3: the day of moving in counts, the day before does not; for the bill, the PDF, the dues and the message, also when it is sent later. */
    @Test
    void theDayOfMovingInIsTheBoundary() throws Exception {
        society("QG", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        String flat = flats.get(0);
        String before = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Day before", "10.00", DUE)), flat);
        Member tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        Member dated = BillsApiSupport.person(login, admin, "Dina Dated", Role.OWNER);
        day(TODAY.plusDays(1));
        BillsApiSupport.addTenant(api, admin, flat, tenant, TODAY.plusDays(1).toString());
        ownerSince(flat, dated, TODAY.plusDays(1).toString());
        nts.process(societyId()); // the message of "Day before" goes out only now
        String same = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Same day", "20.00", DUE)), flat);
        nts.process(societyId());
        LoggedIn t = as(tenant);
        assertThat((List<String>) JsonPath.read(json(t, "/api/v1/my-bills"), "$.items[*].title")).containsExactly("Same day");
        api.get(t, "/api/v1/my-bills/" + same + "/pdf").andExpect(status().isOk());
        api.get(t, "/api/v1/my-bills/" + before).andExpect(status().isNotFound());
        api.get(t, "/api/v1/my-bills/" + before + "/pdf").andExpect(status().isNotFound());
        assertThat(dec(json(t, "/api/v1/my-dues"), "$.flats[0].totalDues")).isEqualByComparingTo("20.00");
        assertThat(bodies(tenant)).singleElement().asString().contains("Same day");
        // the new owner sees the open bill from before his date (F-005 US-16)
        assertThat((List<String>) JsonPath.read(json(as(dated), "/api/v1/my-bills"), "$.items[*].title")).containsExactly("Same day", "Day before");
        assertThat(bodies(dated)).filteredOn(b -> b.contains("Same day")).hasSize(1);
    }

    /** TC-8.7: a one-time bill in January does not close January for the rates: a new rate from January is saved and used by the bills of January. */
    @Test
    void aRateFromTheMonthOfTheChargeIsAllowed() throws Exception {
        society("QJ", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        day(LocalDate.of(2027, 1, 5));
        charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", LocalDate.of(2027, 1, 20)));
        String head = owner.queryForObject("select id::text from charge_head where society_id = ?", String.class, societyId());
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-01\",\"residentialRate\":\"600.00\",\"version\":" + api.headVersion(admin, head) + "}").andExpect(status().isCreated());
        run(JAN);
        String page = json(admin, "/api/v1/bills?kind=MONTHLY&flatId=" + flats.get(0));
        assertThat((List<String>) JsonPath.read(page, "$.items[*].total")).containsExactly("600.00");
    }

    private List<String> bodies(Member m) {
        return nts.inboxOf(m.getId()).stream().filter(i -> "CHARGE_ISSUED".equals(i.get("type"))).map(i -> (String) i.get("body")).toList();
    }

    /** TC-1.3: what counts as a character. A title that the rules let through must also be saved: never a server error. */
    @Test
    void aTitleWithEmoji_countedInCharacters() throws Exception {
        society("QH", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        List<String> good = List.of("Holi \uD83C\uDF89 party", "\uD83C\uDF89".repeat(30), "a".repeat(60), "abc", "\uD83C\uDF89".repeat(60), "\uD83C\uDF89".repeat(3), "लिफ्ट दुरुस्ती", "र".repeat(60));
        for (String title : good) {
            charges.issue(admin, ChargesApi.fixed(title, "10.00", DUE));
        }
        // B-050: two characters of which one is an emoji are refused at the title by the preview already, never by the database
        for (String title : List.of("a".repeat(61), "ab", "\uD83C\uDF89".repeat(61), "\uD83C\uDF89a", "\uD83C\uDF89\uD83C\uDF89", "कर", "र".repeat(61))) {
            charges.preview(admin, ChargesApi.fixed(title, "10.00", DUE)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("title"))
                    .andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.size"));
        }
        assertThat(count("one_time_charge")).isEqualTo(good.size());
        assertThat(owner.queryForList("select title from one_time_charge where society_id = ?", String.class, societyId())).containsExactlyInAnyOrderElementsOf(good);
    }

    /** TC-6.4, B-049 (AC-B049.1): the PDF names the category with the words of the screens (BR-7), read here from the English texts of web and phone. */
    @Test
    void categoryOnThePdf_asOnTheScreens() throws Exception {
        society("QI", 1, "500.00", TODAY, JAN, OFF);
        useCharges();
        Map<String, String> words = JsonPath.read(Files.readString(Path.of("../packages/shared/i18n/locales/en.json")), "$.billing.chargeCategory");
        assertThat(words).containsExactlyInAnyOrderEntriesOf(Map.of("REPAIRS", "Repairs and works", "EVENT", "Event or festival", "FINE", "Fine / penalty", "OTHER", "Other"));
        for (var c : words.entrySet()) {
            String b = oneTimeBill(charges.issueId(admin, ChargesApi.form("Levy", c.getKey(), null, "FIXED_PER_FLAT", "\"10.00\"", "ALL_FLATS", null, DUE)), flats.get(0));
            String t = PdfText.of(api.get(admin, "/api/v1/bills/" + b + "/pdf").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
            assertThat(t.replaceAll("\\s+", " ")).contains("Category " + c.getValue() + " Charge date");
        }
    }
}
