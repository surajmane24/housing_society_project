package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillRunService;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * F-010 slice E, T-E2 (design 8.1, AC-17.1 to AC-17.4, R-8, Q4): the requests billing writes in its own transaction. One BILL_ISSUED per
 * bill of a run; BILL_RUN_FAILED only for an automatic run, once per month and day; PAYMENT_RECORDED only for a newly saved payment;
 * PAYMENT_REVERSED with the kind, never the typed reason.
 */
class MoneyHooksIT extends TimeTravelSupport {

    @Autowired NotificationTestSupport nts;
    @Autowired BillRunService runs;

    private UUID society() {
        return admin.society().getId();
    }

    private List<Map<String, Object>> requests(String type) {
        return owner.queryForList("select request_key, flat_id, source_kind, source_id, status, recipient_count, placeholder_values::text as v from notification_request "
                + "where society_id = ? and type = ? order by created_at, request_key", society(), type);
    }

    private String body(Member m, String type) {
        return nts.inboxOf(m.getId()).stream().filter(i -> type.equals(i.get("type"))).map(i -> (String) i.get("body")).findFirst().orElse(null);
    }

    @Test
    void aBillRunRequestsOneBillIssuedPerBillAndARepeatAddsNone() throws Exception {
        society("MH", 3, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member o = BillsApiSupport.person(login, admin, "Om Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), o);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        List<Map<String, Object>> made = requests("BILL_ISSUED");
        assertThat(made).hasSize(3);
        for (String f : flats) {
            String bill = billId(f, YearMonth.of(2026, 12));
            assertThat(made).anySatisfy(r -> {
                assertThat(r.get("request_key")).isEqualTo("bill:" + bill);
                assertThat(r.get("flat_id").toString()).isEqualTo(f);
                assertThat(r.get("source_kind")).isEqualTo("BILL");
                assertThat(r.get("source_id").toString()).isEqualTo(bill);
            });
        }
        nts.process(society());
        assertThat(body(o, "BILL_ISSUED")).isEqualTo("New bill for MH-1, Dec 2026: ₹3,837.50, due 16-Dec-2026");
        // flats 2 and 3 have nobody: their requests are DONE with no Recipient
        assertThat(requests("BILL_ISSUED")).extracting(r -> r.get("status")).containsOnly("DONE");
        // the same month again makes no bills and no requests
        api.post(admin, "/api/v1/bill-runs", "{\"month\":\"2026-12\"}");
        assertThat(requests("BILL_ISSUED")).hasSize(3);
    }

    @Test
    void onlyAnAutomaticRunThatFailsAlertsTheCommitteeOncePerDay() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        day(LocalDate.of(2027, 1, 1));
        Member treasurer = BillsApiSupport.person(login, admin, "Tia Treasurer", Role.TREASURER);
        Member resident = BillsApiSupport.person(login, admin, "Rae Resident", Role.OWNER);
        // no head: the run cannot be made
        settings(YearMonth.of(2027, 1), OFF, null);
        // a manual run is refused on the screen and alerts nobody (R-10)
        api.post(admin, "/api/v1/bill-runs", "{\"month\":\"2027-01\"}");
        assertThat(requests("BILL_RUN_FAILED")).isEmpty();
        // the automatic run fails: one alert to every Society Admin and Treasurer
        SocietyContext.runAs(society(), () -> runs.generateSystem(LocalDate.of(2027, 1, 1)));
        SocietyContext.runAs(society(), () -> runs.generateSystem(LocalDate.of(2027, 1, 1)));
        List<Map<String, Object>> alerts = requests("BILL_RUN_FAILED");
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("request_key")).isEqualTo("month:2027-01:2027-01-01");
        assertThat(alerts.get(0).get("source_kind")).isEqualTo("BILL_RUN");
        nts.process(society());
        String text = "The automatic bill run for Jan 2027 failed. Please open Bills and run it by hand.";
        assertThat(body(admin.member(), "BILL_RUN_FAILED")).isEqualTo(text);
        assertThat(body(treasurer, "BILL_RUN_FAILED")).isEqualTo(text);
        assertThat(nts.inboxOf(resident.getId())).isEmpty();
        // the next day: a new alert
        day(LocalDate.of(2027, 1, 2));
        SocietyContext.runAs(society(), () -> runs.generateSystem(LocalDate.of(2027, 1, 1)));
        assertThat(requests("BILL_RUN_FAILED")).extracting(r -> r.get("request_key")).containsExactly("month:2027-01:2027-01-01", "month:2027-01:2027-01-02");
    }

    @Test
    void aPaymentIsAnnouncedOnceAndItsReversalShowsTheKindNotTheReason() throws Exception {
        society("MP", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member o = BillsApiSupport.person(login, admin, "Om Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), o);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 5));
        String form = PaymentsApi.form(flats.get(0), "2000.00", "UPI", LocalDate.of(2026, 12, 5), "UPI0000MP01", null, null, null, "Om Owner", null);
        String key = UUID.randomUUID().toString();
        String id = PaymentsApi.read(api.pay(admin, key, form).andExpect(status().isCreated()), "$.payment.id");
        // the same form again (idempotent replay, 200): no second request
        api.pay(admin, key, form).andExpect(status().isOk());
        List<Map<String, Object>> recorded = requests("PAYMENT_RECORDED");
        assertThat(recorded).hasSize(1);
        assertThat(recorded.get(0).get("request_key")).isEqualTo("payment:" + id);
        nts.process(society());
        String receipt = PaymentsApi.read(api.get(admin, "/api/v1/payments/" + id).andExpect(status().isOk()), "$.receiptNumber");
        assertThat(body(o, "PAYMENT_RECORDED")).isEqualTo("₹2,000.00 received for MP-1. Receipt " + receipt);

        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced <b>secret</b>\",\"version\":0}")
                .andExpect(status().isOk());
        List<Map<String, Object>> reversed = requests("PAYMENT_REVERSED");
        assertThat(reversed).hasSize(1);
        assertThat((String) reversed.get(0).get("v")).doesNotContain("Cheque bounced").doesNotContain("secret");
        nts.process(society());
        assertThat(body(o, "PAYMENT_REVERSED")).isEqualTo("Receipt " + receipt + " for MP-1 was cancelled: the payment failed");
        assertThat(nts.inboxOf(o.getId()).toString()).doesNotContain("Cheque bounced");
    }
}
