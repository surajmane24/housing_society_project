package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.DuesReminderJob;
import com.hsp.common.security.Role;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * F-010 US-16 (AC-16.1 to AC-16.4, AC-16.6; design 8.2): the automatic Dues reminders of the day. Two flats with an owner each, a
 * December bill of 1,000.00 due on 16-Dec-2026; automatic reminders On with 3 days before the due date and every 7 days while overdue.
 */
class DuesReminderJobIT extends TimeTravelSupport {

    @Autowired DuesReminderJob job;
    @Autowired NotificationTestSupport nts;

    Member first;
    Member second;

    private void world(String wing, boolean on) throws Exception {
        society(wing, 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        first = BillsApiSupport.person(login, admin, "First Owner", Role.OWNER);
        second = BillsApiSupport.person(login, admin, "Second Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), first);
        BillsApiSupport.addOwner(api, admin, flats.get(1), second);
        settings(on);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
    }

    private void settings(boolean on) {
        owner.update("delete from society_notification_settings where society_id = ?", admin.society().getId());
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, auto_dues_reminders, due_soon_days, "
                + "overdue_repeat_days) values (?, ?, now(), 'test', now(), 'test', ?, 3, 7)", UUID.randomUUID(), admin.society().getId(), on);
    }

    private List<String> keys(String type) {
        return owner.queryForList("select request_key from notification_request where society_id = ? and type = ? order by created_at, request_key", String.class,
                admin.society().getId(), type);
    }

    private Integer mine() {
        return job.runOnce().get(admin.society().getId());
    }

    private List<Map<String, Object>> inbox(Member m, String type) {
        return nts.inboxOf(m.getId()).stream().filter(i -> type.equals(i.get("type"))).toList();
    }

    @Test
    void dueSoonOncePerBillThreeDaysBefore() throws Exception {
        world("JA", true);
        day(LocalDate.of(2026, 12, 12));
        assertThat(mine()).isZero();
        day(LocalDate.of(2026, 12, 13));
        assertThat(mine()).isEqualTo(2);
        assertThat(keys("DUES_DUE_SOON")).containsExactlyInAnyOrder("bill:" + billId(flats.get(0), YearMonth.of(2026, 12)), "bill:" + billId(flats.get(1), YearMonth.of(2026, 12)));
        nts.process(admin.society().getId());
        assertThat((String) inbox(first, "DUES_DUE_SOON").get(0).get("body")).isEqualTo("₹1,000.00 for JA-1 is due on 16-Dec-2026");
        assertThat(inbox(second, "DUES_DUE_SOON")).hasSize(1);
        assertThat(inbox(first, "DUES_DUE_SOON").toString()).doesNotContain("JA-2");
        // AC-16.4: twice the same day writes nothing more
        assertThat(mine()).isZero();
        day(LocalDate.of(2026, 12, 14));
        assertThat(mine()).isZero();
        assertThat(keys("DUES_DUE_SOON")).hasSize(2);
    }

    @Test
    void overdueOnTheFirstOverdueDayThenEvery7DaysNeverWithin24HoursOfAnother() throws Exception {
        world("JB", true);
        day(LocalDate.of(2026, 12, 16));
        assertThat(mine()).isZero(); // due today, not overdue
        day(LocalDate.of(2026, 12, 17));
        assertThat(mine()).isEqualTo(2);
        for (int d = 18; d <= 23; d++) {
            day(LocalDate.of(2026, 12, d));
            assertThat(mine()).as("day " + d).isZero();
        }
        day(LocalDate.of(2026, 12, 24));
        assertThat(mine()).isEqualTo(2);
        assertThat(keys("DUES_OVERDUE")).hasSize(4).contains("flat:" + flats.get(0) + ":2026-12-17", "flat:" + flats.get(0) + ":2026-12-24");
        // a manual reminder to flat 1 at noon on 30-Dec: the overdue reminder of 31-Dec at 08:00 is not sent to it (R-3), flat 2 gets its own
        day(LocalDate.of(2026, 12, 30));
        api.post(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
        clock.advance(Duration.ofHours(20));
        assertThat(mine()).isEqualTo(1);
        assertThat(keys("DUES_OVERDUE")).contains("flat:" + flats.get(1) + ":2026-12-31").doesNotContain("flat:" + flats.get(0) + ":2026-12-31");
    }

    @Test
    void offSendsNothingAndSwitchingOnSendsNoPastDays() throws Exception {
        world("JC", false);
        day(LocalDate.of(2026, 12, 13));
        assertThat(job.runOnce()).doesNotContainKey(admin.society().getId());
        day(LocalDate.of(2026, 12, 20));
        assertThat(job.runOnce()).doesNotContainKey(admin.society().getId());
        assertThat(keys("DUES_DUE_SOON")).isEmpty();
        assertThat(keys("DUES_OVERDUE")).isEmpty();
        // switched On on 20-Dec: no due-soon of the past (13-Dec), only today's overdue reminders
        settings(true);
        assertThat(mine()).isEqualTo(2);
        assertThat(keys("DUES_DUE_SOON")).isEmpty();
        assertThat(keys("DUES_OVERDUE")).containsExactlyInAnyOrder("flat:" + flats.get(0) + ":2026-12-20", "flat:" + flats.get(1) + ":2026-12-20");
    }

    @Test
    void paidBeforeProcessingMeansNoReminder() throws Exception {
        world("JD", true);
        day(LocalDate.of(2026, 12, 17));
        assertThat(mine()).isEqualTo(2);
        pay(flats.get(0), "1000.00", "UPI0000JD01");
        nts.process(admin.society().getId());
        assertThat(inbox(first, "DUES_OVERDUE")).isEmpty();
        assertThat(inbox(second, "DUES_OVERDUE")).hasSize(1);
        assertThat((String) inbox(second, "DUES_OVERDUE").get(0).get("body")).contains("₹1,000.00").contains("Of this, ₹1,000.00 is overdue.");
        assertThat(nts.request(admin.society().getId(), "DUES_OVERDUE", "flat:" + flats.get(0) + ":2026-12-17").get("recipient_count")).isEqualTo(0);
    }
}
