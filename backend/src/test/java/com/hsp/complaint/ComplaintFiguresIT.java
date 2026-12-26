package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintFigures;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** AC-6.4, AC-12.6: every number is what its filter finds. */
class ComplaintFiguresIT extends ComplaintApiSupport {

    @Autowired ComplaintFigures figures;
    @Autowired TransactionTemplate tx;

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() {
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
    }

    private Map<String, Object> numbers() throws Exception {
        return read(fetch(handler, ALL + "/figures").andExpect(status().isOk()), "$");
    }

    /** What the list finds when somebody presses the number. */
    private Map<String, Object> pressed() throws Exception {
        Map<String, Object> out = new LinkedHashMap<>();
        Object[][] filters = {{"open", "status", "OPEN"}, {"inProgress", "status", "IN_PROGRESS"}, {"resolved", "status", "RESOLVED"}, {"pastTarget", "pastTarget", "true"}, {"unassigned", "assigned", "NONE"}};
        for (Object[] f : filters) {
            out.put((String) f[0], read(fetch(handler, ALL, f[1], f[2]), "$.totalItems"));
        }
        return out;
    }

    @Test
    void withoutAnything() throws Exception {
        assertThat(numbers()).containsAllEntriesOf(Map.of("open", 0, "inProgress", 0, "resolved", 0, "pastTarget", 0, "unassigned", 0, "ratingCount", 0)).containsEntry("ratingAverage", null);
    }

    @Test
    void theNumbersAreWhatTheListShows() throws Exception {
        LoggedIn gone = person(handler, "Asha Patil", Role.COMMITTEE_MEMBER);
        Instant late = now().minusSeconds(1);
        int count = 1;
        for (String status : STATUSES) {
            for (int i = 0; i < count; i++) {
                complaint(raiser, null, state(status));
                UUID assigned = complaint(raiser, null, state(status));
                db.update("update complaint set solve_by = ?, assignee_member_id = ?, assigned_by_member_id = ?, assigned_at = now() where id = ?", Timestamp.from(late),
                        (i == 0 ? handler : gone).member().getId(), handler.member().getId(), assigned);
            }
            count++;
        }
        assertThat(numbers()).containsAllEntriesOf(Map.of("open", 2, "inProgress", 4, "resolved", 6, "pastTarget", 3, "unassigned", 6)).containsAllEntriesOf(pressed());
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        assertThat(numbers()).as("the complaints of somebody who left have nobody (AC-7.5)").containsEntry("unassigned", 9).containsAllEntriesOf(pressed());
        assertThat(ComplaintFiguresIT.<Map<String, Object>>read(fetch(handler(), ALL + "/figures"), "$")).as("another society").containsEntry("open", 0).containsEntry("unassigned", 0);
        refused(fetch(raiser, ALL + "/figures"), 403, "FORBIDDEN");
        assertThat(inSociety(handler, () -> figures.now(List.of())).unassigned()).as("when nobody handles complaints, nobody is assigned").isEqualTo(12);
    }

    private <T> T inSociety(LoggedIn of, java.util.function.Supplier<T> read) {
        return com.hsp.common.tenancy.SocietyContext.runAs(of.society().getId(), () -> tx.execute(s -> read.get()));
    }

    private void rated(int stars, Instant at) {
        UUID id = complaint(raiser, null, state("CLOSED"));
        db.update("update complaint set rating_stars = ?, rated_at = ? where id = ?", stars, Timestamp.from(at), id);
    }

    /** AC-12.6: one decimal place, half up, of the last 90 days. */
    @Test
    void theAverageOfNinetyDays() throws Exception {
        rated(1, now().minus(Duration.ofDays(90)).minusSeconds(5));
        assertThat(numbers()).containsEntry("ratingCount", 0).containsEntry("ratingAverage", null);
        rated(4, now().minus(Duration.ofDays(90)).plusSeconds(60));
        assertThat(numbers()).containsEntry("ratingCount", 1).containsEntry("ratingAverage", 4.0);
        rated(4, now());
        rated(4, now());
        rated(5, now());
        assertThat(numbers()).as("4.25").containsEntry("ratingCount", 4).containsEntry("ratingAverage", 4.3);
        // a rating counts whatever happens to its text
        db.update("update complaint set rating_text_removed_at = now() where rating_stars = 5 and society_id = ?", handler.society().getId());
        assertThat(numbers()).containsEntry("ratingCount", 4).containsEntry("ratingAverage", 4.3);
    }
}
