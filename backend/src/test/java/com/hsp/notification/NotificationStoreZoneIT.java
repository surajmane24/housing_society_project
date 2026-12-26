package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.JvmTimeZone;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.Priority;
import com.hsp.notification.store.NotificationStore;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-012 AC-1.9 (B-080): the times that {@link NotificationStore} writes for many rows at once are the right moments, to the microsecond, on
 * a server in UTC and on one in India, and also on a connection that was opened in another zone than the JVM has now.
 */
class NotificationStoreZoneIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationStore store;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "Asia/Kolkata"})
    void aServerInThisZoneWritesTheRightMoments(String zone) {
        JvmTimeZone.in(zone, () -> writesTheRightMoments(zone));
    }

    @Test
    void alsoOnAConnectionThatWasOpenedInAnotherZone() {
        boolean utc = ZoneId.systemDefault().getRules().getOffset(Instant.now()).equals(ZoneOffset.UTC);
        String other = utc ? "Asia/Kolkata" : "UTC";
        JvmTimeZone.withConnectionsOf(other, () -> writesTheRightMoments(other));
    }

    /** One row through each of the four bulk inserts, with a different time in every column. */
    private void writesTheRightMoments(String zoneOfTheConnection) {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID member = admin.member().getId();
        UUID request = UUID.randomUUID();
        UUID notification = UUID.randomUUID();
        UUID held = UUID.randomUUID();
        UUID skipped = UUID.randomUUID();
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            // the control: the rows really go through a connection of this zone
            assertThat(ZoneId.of(jdbc.queryForObject("select current_setting('TimeZone')", String.class)).getRules().getOffset(Instant.now()))
                    .isEqualTo(ZoneId.of(zoneOfTheConnection).getRules().getOffset(Instant.now()));
            store.insertAll(List.of(new NotificationStore.RequestRow(request, society, Instant.parse("2026-12-26T18:30:00Z"), "test", "NOTICE_PUBLISHED", "zone:" + request,
                    Priority.NORMAL, null, null, null, "{\"kind\":\"PERSONS\"}", "{}", false, Instant.parse("2027-03-31T18:29:59.999999Z"), null)));
            NotificationStore.ExpansionRows rows = new NotificationStore.ExpansionRows();
            rows.add(new NotificationStore.NotificationRow(notification, society, Instant.parse("2026-12-26T18:30:01.5Z"), "test", request, "NOTICE_PUBLISHED", "NOTICES",
                    Priority.NORMAL, member, null, null, null, "en", "Title", "Body", ""));
            rows.add(new NotificationStore.InboxRow(UUID.randomUUID(), society, Instant.parse("2026-12-26T18:30:02.000001Z"), "test", notification, member, "NOTICE_PUBLISHED",
                    "NOTICES", null, null, null, "Title", "Body", ""));
            rows.add(new NotificationStore.DeliveryRow(held, society, Instant.parse("2026-12-26T18:30:03Z"), "test", notification, member, Channel.PUSH, Priority.NORMAL,
                    DeliveryStatus.HELD, null, "Title", "Body", Instant.parse("2026-12-27T01:30:00Z"), null));
            rows.add(new NotificationStore.DeliveryRow(skipped, society, Instant.parse("2026-12-26T18:30:04Z"), "test", notification, member, Channel.EMAIL, Priority.NORMAL,
                    DeliveryStatus.SKIPPED, com.hsp.notification.api.DeliveryReason.OFF_BY_YOU, "Title", "Body", null, Instant.parse("2026-12-26T18:30:04.123456Z")));
            store.insertExpansion(rows);
            return null;
        }));
        assertMoment("notification_request", "created_at", request, "2026-12-26T18:30:00Z");
        assertMoment("notification_request", "updated_at", request, "2026-12-26T18:30:00Z");
        assertMoment("notification_request", "not_before", request, "2027-03-31T18:29:59.999999Z");
        assertMoment("notification", "created_at", notification, "2026-12-26T18:30:01.5Z");
        assertThat(moment("select created_at from inbox_item where notification_id = ?", notification)).isEqualTo(Instant.parse("2026-12-26T18:30:02.000001Z"));
        assertMoment("delivery", "created_at", held, "2026-12-26T18:30:03Z");
        assertMoment("delivery", "next_attempt_at", held, "2026-12-27T01:30:00Z");
        assertThat(moment("select finished_at from delivery where id = ?", held)).isNull();
        assertMoment("delivery", "finished_at", skipped, "2026-12-26T18:30:04.123456Z");
        assertThat(moment("select next_attempt_at from delivery where id = ?", skipped)).isNull();
    }

    private static void assertMoment(String table, String column, UUID id, String expected) {
        assertThat(moment("select " + column + " from " + table + " where id = ?", id)).as(table + "." + column).isEqualTo(Instant.parse(expected));
    }

    /** Read as microseconds since 1970, so that no zone of the reader plays a part. */
    private static Instant moment(String select, UUID id) {
        Long micros = OwnerJdbc.template().queryForObject("select (extract(epoch from t.v) * 1000000)::bigint from (" + select.replaceFirst("select (\\w+)", "select $1 as v") + ") t",
                Long.class, id);
        return micros == null ? null : Instant.EPOCH.plus(micros, java.time.temporal.ChronoUnit.MICROS);
    }
}
