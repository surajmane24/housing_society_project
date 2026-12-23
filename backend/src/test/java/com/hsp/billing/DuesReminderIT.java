package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-010 US-14 (E1, E2; AC-14.1 to AC-14.3, AC-14.6 to AC-14.8, AC-13.6, E-12): the committee sends the dues reminder of one flat through
 * HSP. The flat of F-005 US-15/16 (ResidentWorldSupport): new owner since 10-Jan, tenant since 15-Jan, clock on 2-Feb-2027.
 */
class DuesReminderIT extends ResidentWorldSupport {

    @Autowired NotificationTestSupport nts;

    private String path() {
        return "/api/v1/flat-accounts/" + flat + "/reminder";
    }

    private ResultActions send(LoggedIn who, String key) throws Exception {
        return api.post(who, path(), "{\"requestKey\":\"" + key + "\"}");
    }

    private String preview() throws Exception {
        return api.get(admin, path()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private int reminderRequests() {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and type = 'DUES_REMINDER'", Integer.class, admin.society().getId());
    }

    private List<Map<String, Object>> reminders(Member m) {
        return nts.inboxOf(m.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type"))).toList();
    }

    @Test
    void onlyAdminAndTreasurerOfTheSocietyMayUseIt() throws Exception {
        residentWorld("RA");
        api.get(admin, path()).andExpect(status().isOk());
        LoggedIn treasurer = as(BillsApiSupport.person(login, admin, "Tia Treasurer", Role.TREASURER));
        api.get(treasurer, path()).andExpect(status().isOk());
        for (Role role : List.of(Role.COMMITTEE_MEMBER, Role.OWNER)) {
            LoggedIn other = as(BillsApiSupport.person(login, admin, "Not Allowed", role));
            api.get(other, path()).andExpect(status().isForbidden());
            send(other, UUID.randomUUID().toString()).andExpect(status().isForbidden());
        }
        api.get(as(newOwner), path()).andExpect(status().isForbidden());
        // another society: not found, nothing sent
        LoggedIn stranger = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        api.get(stranger, path()).andExpect(status().isNotFound());
        send(stranger, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        api.get(admin, "/api/v1/flat-accounts/" + UUID.randomUUID() + "/reminder").andExpect(status().isNotFound());
        assertThat(reminderRequests()).isZero();
    }

    @Test
    void previewShowsCommitteeFiguresEnglishTextAndWhoGetsItOnWhichChannel() throws Exception {
        residentWorld("RB");
        String p = preview();
        assertThat(JsonPath.<String>read(p, "$.flatLabel")).isEqualTo("RB-1");
        assertThat(JsonPath.<Object>read(p, "$.totalDues").toString()).isEqualTo("3849.52");
        assertThat(JsonPath.<String>read(p, "$.textEn")).startsWith("Reminder from ").contains("the maintenance dues of flat RB-1 are ₹3,849.52.")
                .contains("The oldest unpaid due date is 16-Feb-2027.").endsWith("Please pay at the earliest. Thank you.");
        assertThat(JsonPath.<List<String>>read(p, "$.recipients[*].name")).containsExactlyInAnyOrder("Nina Owner", "Tara Tenant");
        assertThat(JsonPath.<List<String>>read(p, "$.recipients[?(@.name == 'Tara Tenant')].relation")).containsExactly("TENANT");
        assertThat(JsonPath.<List<String>>read(p, "$.recipients[?(@.name == 'Nina Owner')].relation")).containsExactly("OWNER");
        assertThat(JsonPath.<List<Boolean>>read(p, "$.recipients[*].inApp")).containsOnly(true);
        // no confirmed e-mail address: e-mail is not sent, with the reason
        assertThat(JsonPath.<List<Boolean>>read(p, "$.recipients[*].email.willSend")).containsOnly(false);
        assertThat(JsonPath.<List<String>>read(p, "$.recipients[*].email.reason")).containsOnly("NO_CONFIRMED_EMAIL");
        assertThat(JsonPath.<Boolean>read(p, "$.canSend")).isTrue();
        assertThat(JsonPath.<Object>read(p, "$.blockedReason")).isNull();
        // the tenant switched off by the society: the preview lists the owner only (design 10.2 check 2)
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, tenants_included, resident_bill_payment) "
                + "values (?, ?, now(), 'test', now(), 'test', false, true)", UUID.randomUUID(), admin.society().getId());
        assertThat(JsonPath.<List<String>>read(preview(), "$.recipients[*].name")).containsExactly("Nina Owner");
        // a preview writes nothing
        assertThat(reminderRequests()).isZero();
    }

    @Test
    void sendReachesEachPersonOnceAndTheSameFormAgainGivesTheSameAnswer() throws Exception {
        residentWorld("RC");
        String key = UUID.randomUUID().toString();
        String sent = send(admin, key).andExpect(status().isOk()).andExpect(jsonPath("$.recipients").value(2)).andReturn().getResponse().getContentAsString();
        // E-12: the second press gives the same answer and no second reminder
        send(admin, key).andExpect(status().isOk()).andExpect(jsonPath("$.recipients").value(2)).andExpect(jsonPath("$.sentAt").value(JsonPath.<String>read(sent, "$.sentAt")));
        assertThat(reminderRequests()).isEqualTo(1);
        // the inbox items exist at once (requestNow); each person once, with his own figures
        assertThat(reminders(newOwner)).hasSize(1);
        assertThat(reminders(tenant)).hasSize(1);
        assertThat((String) reminders(newOwner).get(0).get("body")).contains("RC-1").contains("₹3,849.52");
        nts.process(admin.society().getId());
        assertThat(reminders(newOwner)).hasSize(1);
        // AC-14.8: one audit row with the flat, the number of people and who sent it, without any text
        List<Map<String, Object>> audits = owner.queryForList("select target_type, target_id, actor, detail::text as detail from audit_log where society_id = ? and action = 'DUES_REMINDER_SENT'",
                admin.society().getId());
        assertThat(audits).hasSize(1);
        assertThat(audits.get(0).get("target_type")).isEqualTo("flat");
        assertThat(audits.get(0).get("target_id").toString()).isEqualTo(flat);
        assertThat((String) audits.get(0).get("detail")).contains("\"recipients\": 2").contains("\"flats\": 1").contains("\"kind\": \"ONE\"")
                .doesNotContain("Reminder").doesNotContain("3849").doesNotContain("Nina");
        // AC-13.6: the flat account shows the last reminder
        api.get(admin, "/api/v1/flat-accounts/" + flat).andExpect(jsonPath("$.lastReminder.recipients").value(2));
    }

    @Test
    void aSecondReminderWithin24HoursIsRefusedWithTheNextTime() throws Exception {
        residentWorld("RD");
        String sent = send(admin, UUID.randomUUID().toString()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Instant at = Instant.parse(JsonPath.read(sent, "$.sentAt"));
        String next = at.plus(Duration.ofHours(24)).toString();
        send(admin, UUID.randomUUID().toString()).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.reason").value("REMINDED_RECENTLY")).andExpect(jsonPath("$.retryAt").value(next));
        String p = preview();
        assertThat(JsonPath.<Boolean>read(p, "$.canSend")).isFalse();
        assertThat(JsonPath.<String>read(p, "$.blockedReason")).isEqualTo("REMINDED_RECENTLY");
        assertThat(Instant.parse(JsonPath.read(p, "$.nextAllowedAt"))).isEqualTo(Instant.parse(next));
        assertThat(JsonPath.<Integer>read(p, "$.lastReminder.recipients")).isEqualTo(2);
        // a Dues reminder of another kind (the job's overdue reminder) counts too (BR-13)
        day(LocalDate.of(2027, 2, 3));
        owner.update("insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, type, request_key, priority, flat_id, recipient_rule, "
                + "not_before, status) values (?, ?, ?, 'test', ?, 'test', 'DUES_OVERDUE', ?, 'NORMAL', ?::uuid, '{\"kind\":\"PERSONS\"}'::jsonb, ?, 'PENDING')", UUID.randomUUID(),
                admin.society().getId(), java.sql.Timestamp.from(clock.instant()), java.sql.Timestamp.from(clock.instant()), "flat:" + flat + ":job", flat,
                java.sql.Timestamp.from(clock.instant()));
        send(admin, UUID.randomUUID().toString()).andExpect(status().isTooManyRequests());
        // 24 h later it may go again
        day(LocalDate.of(2027, 2, 4));
        send(admin, UUID.randomUUID().toString()).andExpect(status().isOk());
    }

    @Test
    void nobodyToReceiveAndNoDues() throws Exception {
        society("RE", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        flat = flats.get(0);
        // dues, but nobody linked: NOBODY, and nothing counts against the 24 h
        String p = preview();
        assertThat(JsonPath.<String>read(p, "$.blockedReason")).isEqualTo("NOBODY");
        assertThat(JsonPath.<List<Object>>read(p, "$.recipients")).isEmpty();
        send(admin, UUID.randomUUID().toString()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REMINDER_NOT_ALLOWED"))
                .andExpect(jsonPath("$.reason").value("NOBODY"));
        assertThat(reminderRequests()).isZero();
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'DUES_REMINDER_SENT'", Integer.class, admin.society().getId())).isZero();
        // an owner who has paid everything: NO_DUES
        Member o = BillsApiSupport.person(login, admin, "Om Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, o);
        pay(flat, "1000.00", "UPI0000RE01");
        assertThat(JsonPath.<String>read(preview(), "$.blockedReason")).isEqualTo("NO_DUES");
        send(admin, UUID.randomUUID().toString()).andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("NO_DUES"));
        // with dues and a person: allowed
        flat = flats.get(1);
        BillsApiSupport.addOwner(api, admin, flat, BillsApiSupport.person(login, admin, "Asha Owner", Role.OWNER));
        assertThat(JsonPath.<Boolean>read(preview(), "$.canSend")).isTrue();
        send(admin, UUID.randomUUID().toString()).andExpect(status().isOk()).andExpect(jsonPath("$.recipients").value(1));
    }

    /** F-006 AC-3.7: a one-time bill counts like any bill, by hand (amount and oldest date) and in the automatic reminders (due soon, overdue). */
    @Test
    void countsOneTimeBill() throws Exception {
        society("RG", 1, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        flat = flats.get(0);
        Member o = BillsApiSupport.person(login, admin, "Om Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, o);
        day(LocalDate.of(2026, 12, 1));
        ChargesApi charges = new ChargesApi(mvc);
        String charge = charges.issueId(admin, ChargesApi.fixed("Lift repair", "250.00", LocalDate.of(2026, 12, 10)));
        assertThat(JsonPath.<Object>read(preview(), "$.totalDues").toString()).isEqualTo("250.00");
        run(YearMonth.of(2026, 12)); // due 16-Dec
        String p = preview();
        assertThat(JsonPath.<Object>read(p, "$.totalDues").toString()).isEqualTo("1250.00");
        assertThat(JsonPath.<String>read(p, "$.textEn")).contains("₹1,250.00").contains("The oldest unpaid due date is 10-Dec-2026.");
        // the job: due soon three days before the due date of the one-time bill, overdue the day after it
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, auto_dues_reminders, due_soon_days, overdue_repeat_days)"
                + " values (?, ?, now(), 'test', now(), 'test', true, 3, 7)", UUID.randomUUID(), admin.society().getId());
        String bill = owner.queryForObject("select id::text from bill where one_time_charge_id = ?::uuid", String.class, charge);
        day(LocalDate.of(2026, 12, 7));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(1);
        assertThat(nts.request(admin.society().getId(), "DUES_DUE_SOON", "bill:" + bill)).isNotEmpty();
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(o.getId()).stream().filter(i -> "DUES_DUE_SOON".equals(i.get("type"))).map(i -> (String) i.get("body")).toList()).containsExactly("₹250.00 for RG-1 is due on 10-Dec-2026");
        day(LocalDate.of(2026, 12, 11));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(1);
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(o.getId()).stream().filter(i -> "DUES_OVERDUE".equals(i.get("type"))).map(i -> (String) i.get("body")).toList()).singleElement().asString().contains("₹1,250.00").contains("Of this, ₹250.00 is overdue.");
    }

    @Autowired com.hsp.billing.service.DuesReminderJob job;

    @Test
    void aMissingOrBadFormKeyIsRefused() throws Exception {
        residentWorld("RF");
        api.post(admin, path(), "{}").andExpect(status().isBadRequest());
        api.post(admin, path(), "{\"requestKey\":\"not-a-uuid\"}").andExpect(status().isBadRequest());
        assertThat(reminderRequests()).isZero();
    }
}
