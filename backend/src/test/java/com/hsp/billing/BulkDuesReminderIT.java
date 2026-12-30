package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * F-010 US-15 (E3, E4; AC-15.1 to AC-15.5): dues reminders to every flat of the dues list. Four flats with a December bill; flats 1 to 3
 * have an owner, flat 4 nobody.
 */
class BulkDuesReminderIT extends TimeTravelSupport {

    private static final String PREVIEW = "/api/v1/dues/reminders/preview";
    private static final String SEND = "/api/v1/dues/reminders";

    private void world(String wing) throws Exception {
        society(wing, 4, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        for (int i = 0; i < 3; i++) {
            BillsApiSupport.addOwner(api, admin, flats.get(i), BillsApiSupport.person(login, admin, "Owner " + (i + 1), Role.OWNER));
        }
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 2));
    }

    private String body(String key) {
        return key == null ? "{}" : "{\"requestKey\":\"" + key + "\"}";
    }

    private int bulkAudits() {
        return owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'DUES_REMINDER_SENT' and detail->>'kind' = 'BULK'", Integer.class,
                admin.society().getId());
    }

    private Map<String, Object> remindersPerFlat() {
        return owner.queryForMap("select count(*) as requests, count(distinct flat_id) as flats from notification_request where society_id = ? and type = 'DUES_REMINDER' "
                + "and recipient_count > 0", admin.society().getId());
    }

    @Test
    void previewCountsFlatsSkipsAndPeople() throws Exception {
        world("BA");
        String p = api.post(admin, PREVIEW, "{}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(p, "$.flatsInList")).isEqualTo(4);
        assertThat(JsonPath.<Integer>read(p, "$.flatsToRemind")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(p, "$.skipped.remindedRecently")).isZero();
        assertThat(JsonPath.<Integer>read(p, "$.skipped.nobodyToNotify")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(p, "$.people")).isEqualTo(3);
        // the filters of the dues list apply (search)
        api.post(admin, PREVIEW, "{\"search\":\"BA-1\"}").andExpect(jsonPath("$.flatsInList").value(1)).andExpect(jsonPath("$.flatsToRemind").value(1));
        // a flat reminded by hand counts as reminded recently
        api.post(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder", body(UUID.randomUUID().toString())).andExpect(status().isOk());
        api.post(admin, PREVIEW, "{}").andExpect(jsonPath("$.skipped.remindedRecently").value(1)).andExpect(jsonPath("$.flatsToRemind").value(2))
                .andExpect(jsonPath("$.people").value(2));
        // residents and other committee members may not use it
        api.post(as(BillsApiSupport.person(login, admin, "Cy Committee", Role.COMMITTEE_MEMBER)), PREVIEW, "{}").andExpect(status().isForbidden());
    }

    LoggedIn as(com.hsp.people.entity.Member m) {
        return login.login(m, "WEB");
    }

    @Test
    void sendRemindsTheRestListsSkipsWritesOneAuditAndARepeatChangesNothing() throws Exception {
        world("BB");
        api.post(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder", body(UUID.randomUUID().toString())).andExpect(status().isOk());
        String key = UUID.randomUUID().toString();
        String r = api.post(admin, SEND, body(key)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(r, "$.flatsReminded")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(r, "$.people")).isEqualTo(2);
        assertThat(JsonPath.<List<String>>read(r, "$.skipped[*].flatLabel")).containsExactly("BB-1", "BB-4");
        assertThat(JsonPath.<List<String>>read(r, "$.skipped[*].reason")).containsExactly("REMINDED_RECENTLY", "NOBODY");
        assertThat(bulkAudits()).isEqualTo(1);
        assertThat((String) owner.queryForObject("select detail::text from audit_log where society_id = ? and detail->>'kind' = 'BULK'", String.class, admin.society().getId()))
                .contains("\"flats\": 2").contains("\"recipients\": 2");
        // AC-15.4: the same request again reminds nobody twice and writes no second audit row
        api.post(admin, SEND, body(key)).andExpect(status().isOk()).andExpect(jsonPath("$.flatsReminded").value(2)).andExpect(jsonPath("$.people").value(2));
        assertThat(remindersPerFlat()).containsEntry("requests", 3L).containsEntry("flats", 3L);
        assertThat(bulkAudits()).isEqualTo(1);
        // a new press within 24 h: every flat is skipped as reminded recently
        String again = api.post(admin, SEND, body(UUID.randomUUID().toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(again, "$.flatsReminded")).isZero();
        assertThat(remindersPerFlat()).containsEntry("requests", 3L);
        // the form key is required
        api.post(admin, SEND, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void twoPressesAtTheSameTimeRemindNoFlatTwice() throws Exception {
        world("BC");
        CyclicBarrier start = new CyclicBarrier(2);
        List<CompletableFuture<Integer>> calls = List.of(UUID.randomUUID(), UUID.randomUUID()).stream().map(k -> CompletableFuture.supplyAsync(() -> {
            try {
                start.await(10, TimeUnit.SECONDS);
                return api.post(admin, SEND, body(k.toString())).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        List<Integer> answers = new java.util.ArrayList<>();
        for (CompletableFuture<Integer> c : calls) {
            answers.add(c.get(60, TimeUnit.SECONDS));
        }
        // B-004: the one that comes while the other is sending is told at once (REMINDERS_BUSY) instead of waiting
        assertThat(answers).contains(200).allMatch(a -> a == 200 || a == 409);
        assertThat(remindersPerFlat()).containsEntry("requests", 3L).containsEntry("flats", 3L);
    }

    @Test
    void moreThan500FlatsAreRefused() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        UUID society = admin.society().getId();
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        UUID wing = UUID.randomUUID();
        owner.update("insert into wing (id, society_id, " + audit + ", code) values (?, ?, " + now + ", 'BM')", wing, society);
        owner.update("insert into flat (id, society_id, " + audit + ", wing_id, number, floor, type, use, area, owner_lives_here) select gen_random_uuid(), ?, " + now
                + ", ?, g::text, 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, 501) g", society, wing);
        UUID run = UUID.randomUUID();
        owner.update("insert into bill_run (id, society_id, " + audit + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total) values (?, ?, " + now
                + ", date '2026-11-01', 'SYSTEM', now(), now(), 'DONE', 501, 1000)", run, society);
        owner.update("insert into bill (id, society_id, " + audit + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year, number_in_year,"
                + " bill_number, bill_date, due_date, billed_to, total) select gen_random_uuid(), ?, " + now + ", ?, f.id, ?, 'BM-' || f.number, 'RESIDENTIAL', 850.00, 'CARPET',"
                + " date '2026-11-01', '2026-27', f.number::int, '2026-27/' || lpad(f.number, 6, '0'), date '2026-11-01', date '2026-11-16', ARRAY[]::varchar[], 500.00"
                + " from flat f where f.society_id = ?", society, run, wing, society);
        owner.update("insert into flat_due (id, society_id, " + audit + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding) select gen_random_uuid(), ?, " + now
                + ", b.flat_id, 'BILL', b.id, b.bill_number, b.due_date, 500.00, 500.00 from bill b where b.society_id = ?", society, society);
        api.post(admin, PREVIEW, "{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TOO_MANY_FLATS")).andExpect(jsonPath("$.max").value(500));
        api.post(admin, SEND, body(UUID.randomUUID().toString())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TOO_MANY_FLATS"));
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ?", Integer.class, society)).isZero();
        // narrowed to 500 or fewer: allowed (BM-2, BM-20 to BM-29, BM-200 to BM-299 = 111 flats, nobody to notify)
        api.post(admin, PREVIEW, "{\"search\":\"BM-2\"}").andExpect(status().isOk()).andExpect(jsonPath("$.flatsInList").value(111))
                .andExpect(jsonPath("$.skipped.nobodyToNotify").value(111));
    }
}
