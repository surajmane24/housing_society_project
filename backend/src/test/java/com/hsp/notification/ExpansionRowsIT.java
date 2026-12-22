package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-010 BUG-6 (rework of slice E, written before the change): the expansion must write exactly the same rows after it was made cheaper
 * per Recipient. One society goes through the worker round (several requests in one batch, one of them a Template error), the
 * {@code requestNow} path and a round in quiet hours; every column of every {@code notification_request}, {@code notification},
 * {@code inbox_item} and {@code delivery} row of the society is written out with ids replaced by stable names and times replaced by
 * the phase they fall in, and compared with {@code expansion-rows.txt}, which was made with the code before the change.
 */
class ExpansionRowsIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired com.hsp.notification.service.NotificationProcessor processor;
    /** The application's own connection pool (role {@code hsp_app}): joins the transaction of {@code tx}, like the code does. */
    @Autowired JdbcTemplate appJdbc;
    final JdbcTemplate owner = OwnerJdbc.template();

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    /** Known ids and their names; phases (name, from, to) for the times. */
    private final Map<Object, String> names = new LinkedHashMap<>();
    private final List<Object[]> phases = new ArrayList<>();

    @AfterEach
    void reset() {
        clock.reset();
    }

    private <T> T inTx(UUID society, Supplier<T> action) {
        return SocietyContext.runAs(society, () -> tx.execute(s -> action.get()));
    }

    /** Runs one phase; 5 ms apart from the phase before, so a time rounded to the microsecond belongs to one phase only. */
    private void phase(String name, Runnable action) throws InterruptedException {
        Thread.sleep(5);
        Instant from = clock.instant();
        action.run();
        phases.add(new Object[] {name, from, clock.instant()});
        Thread.sleep(5);
    }

    private static NotificationRequest.Builder notice(String key, RecipientRule rule) {
        return NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(rule)
                .value("flat", Value.text("A-101")).value("amount", Value.money(new BigDecimal("123456.5")))
                .value("when", Value.date(LocalDate.of(2026, 12, 16))).value("month", Value.month(YearMonth.of(2026, 12)))
                .value("note", Value.multiLineText("line one\nline two")).value("kind", Value.label("test.kind.ONE"));
    }

    @Test
    void theExpansionWritesTheseRows() throws Exception {
        clock.setToday(LocalDate.of(2026, 12, 22)); // noon in India (quiet hours are off in the test profile; QuietHoursIT has them)
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flatA = w.flat("101");
        UUID flatB = w.flat("102");
        Member olga = w.person("Olga Owner", Role.OWNER);
        Member omkar = w.person("Omkar Joint", Role.OWNER);
        Member tara = w.person("Tara Tenant", Role.TENANT);
        Member fay = w.person("Fay Family", Role.OWNER);
        Member ann = w.person("Ann Owner", Role.OWNER);
        Member dropped = w.person("Dropped Person", Role.OWNER);
        Member ivan = w.invited("Ivan Invited", Role.OWNER);
        w.owner(flatA, olga);
        w.owner(flatA, omkar);
        w.tenant(flatA, tara, "2025-01-01");
        w.family(flatA, fay);
        w.owner(flatB, ann);
        w.owner(flatB, dropped);
        w.confirmedEmail(olga, "olga@example.com");
        w.confirmedEmail(ann, "ann@example.com");
        w.language(tara, "hi");
        w.language(omkar, "mr");
        w.preference(omkar, NotificationTestTypes.CATEGORY, "PUSH", false);
        w.preference(ann, NotificationTestTypes.CATEGORY, "EMAIL", false);
        UUID admin = w.admin.member().getId();
        names.put(w.society, "S");
        names.put(flatA, "flat101");
        names.put(flatB, "flat102");
        for (Member m : List.of(olga, omkar, tara, fay, ann, dropped, ivan)) {
            names.put(m.getId(), "member"); // the person's name, from the database in dump()
        }
        names.put(admin, "Admin");
        UUID bill = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        names.put(bill, "srcBill");
        names.put(payment, "srcPayment");
        RecipientRule flatAll = RecipientRule.flatResidents(flatA, LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY);

        // round 1: one worker batch with every kind of request
        phase("T1-request", () -> inTx(w.society, () -> {
            notifications.request(notice("k1", flatAll).flat(flatA).source(Source.of(SourceKinds.BILL, bill)).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("k2").recipients(RecipientRule.persons(admin, ivan.getId()))
                    .value("flat", Value.text("B-202")).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.BROKEN).key("k3").recipients(RecipientRule.persons(admin))
                    .source(Source.of(SourceKinds.PAYMENT, payment)).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.AUDIENCE).key("k4")
                    .recipients(RecipientRule.flatResidents(flatB, LinkRelation.OWNER)).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.MONEY_ITEM).key("k5")
                    .recipients(RecipientRule.flatResidents(flatA, LinkRelation.OWNER, LinkRelation.TENANT)).flat(flatA).value("flat", Value.text("A-101")).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.URGENT).key("k6").recipients(flatAll).flat(flatA)
                    .value("flat", Value.text("A-101")).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.TENANT_SWITCH).key("k7").recipients(flatAll).value("flat", Value.text("A-101")).build());
            notifications.request(notice("k8", RecipientRule.persons(ivan.getId())).build()); // nobody: DONE with 0
            return notifications.request(notice("k1", flatAll).flat(flatA).source(Source.of(SourceKinds.BILL, bill)).build()); // the same key: nothing
        }));
        phase("T1-expand", () -> nts.expandOnly(w.society));

        // round 2: requestNow in the caller's transaction (design 5.2 step 3), and the same key again
        phase("T2-requestNow", () -> {
            inTx(w.society, () -> notifications.requestNow(notice("k9", RecipientRule.flatResidents(flatB, LinkRelation.OWNER)).flat(flatB).build()));
            inTx(w.society, () -> notifications.requestNow(notice("k9", RecipientRule.flatResidents(flatB, LinkRelation.OWNER)).flat(flatB).build()));
        });

        // round 3: a later round of the worker (eleven hours on)
        clock.advance(Duration.ofHours(11));
        phase("T3-request", () -> inTx(w.society, () -> {
            notifications.request(notice("k10", flatAll).flat(flatA).build());
            return notifications.request(NotificationRequest.of(NotificationTestTypes.URGENT).key("k11").recipients(flatAll).flat(flatA)
                    .value("flat", Value.text("A-101")).build());
        }));
        phase("T3-expand", () -> nts.expandOnly(w.society));

        String actual = dump(w.society);
        Path out = Path.of("target", "expansion-rows.actual.txt");
        Files.createDirectories(out.getParent());
        Files.writeString(out, actual, StandardCharsets.UTF_8);
        assertThat(actual).as("rows written by the expansion (see target/expansion-rows.actual.txt)").isEqualTo(expected());
        assertThat(owner.queryForObject("select count(*) from delivery_attempt where society_id = ?", Integer.class, w.society)).isZero();
    }

    /**
     * BUG-6: the rows of a batch are written at the end of the round, inside the round's transaction. A round run inside a caller's
     * transaction (never done in the code, but possible) joins it: the rows can be read there before the commit and are kept.
     * (T-END, Manager slice E review E4 f: the test now also reads them inside the caller's transaction, as this sentence says.)
     */
    @Test
    void aRoundInsideACallersTransactionWritesItsRowsThere() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        inTx(society, () -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("own-tx")
                .recipients(RecipientRule.persons(admin.member().getId())).value("flat", Value.text("C-303")).build()));
        inTx(society, () -> {
            assertThat(processor.processDue()).isEqualTo(1);
            assertThat(appJdbc.queryForObject("select count(*) from inbox_item where society_id = ?", Integer.class, society))
                    .as("written inside the caller's transaction: readable there before the commit").isEqualTo(1);
            assertThat(owner.queryForObject("select count(*) from inbox_item where society_id = ?", Integer.class, society))
                    .as("not committed yet: invisible to another connection").isZero();
            return null;
        });
        assertThat(nts.inboxOf(admin.member().getId())).singleElement().satisfies(i -> assertThat(i.get("title")).isEqualTo("Inbox only for C-303"));
        assertThat(nts.request(society, NotificationTestTypes.INBOX_ONLY, "own-tx")).containsEntry("status", "DONE").containsEntry("recipient_count", 1);
    }

    private String expected() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("expansion-rows.txt")) {
            return in == null ? "(no expansion-rows.txt)" : new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    /** Every column of the society's rows, ids as names, times as phases; one line per row, sorted. */
    private String dump(UUID society) {
        // member names from the database (the person's name)
        for (Map<String, Object> m : owner.queryForList("select m.id, p.name from society_member m join person p on p.id = m.person_id where m.society_id = ?", society)) {
            if (names.containsKey(m.get("id")) && !"Admin".equals(names.get(m.get("id")))) {
                names.put(m.get("id"), ((String) m.get("name")).replace(' ', '_'));
            }
        }
        List<Map<String, Object>> requests = owner.queryForList("select * from notification_request where society_id = ?", society);
        for (Map<String, Object> r : requests) {
            names.put(r.get("id"), "req:" + r.get("type") + "/" + r.get("request_key"));
        }
        List<Map<String, Object>> notes = owner.queryForList("select * from notification where society_id = ?", society);
        for (Map<String, Object> n : notes) {
            names.put(n.get("id"), "n:" + names.get(n.get("request_id")).substring(4) + "/" + names.get(n.get("recipient_member_id")));
        }
        List<Map<String, Object>> inbox = owner.queryForList("select * from inbox_item where society_id = ?", society);
        for (Map<String, Object> i : inbox) {
            names.put(i.get("id"), "i:" + names.get(i.get("notification_id")).substring(2));
        }
        List<Map<String, Object>> deliveries = owner.queryForList("select * from delivery where society_id = ?", society);
        for (Map<String, Object> d : deliveries) {
            names.put(d.get("id"), "d:" + names.get(d.get("notification_id")).substring(2) + "/" + d.get("channel"));
        }
        List<String> lines = new ArrayList<>();
        requests.forEach(r -> lines.add(line("notification_request", r)));
        notes.forEach(r -> lines.add(line("notification", r)));
        inbox.forEach(r -> lines.add(line("inbox_item", r)));
        deliveries.forEach(r -> lines.add(line("delivery", r)));
        lines.sort(null);
        return String.join("\n", lines) + "\n";
    }

    private String line(String table, Map<String, Object> row) {
        StringBuilder b = new StringBuilder(table);
        new TreeMap<>(row).forEach((column, value) -> b.append(" | ").append(column).append('=').append(text(value)));
        return b.toString();
    }

    private String text(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof UUID id) {
            return names.getOrDefault(id, "UNKNOWN-ID");
        }
        if (value instanceof Timestamp t) {
            Instant at = t.toInstant();
            // the database keeps microseconds (rounded): inside a phase first, else within one microsecond of one
            for (long room : new long[] {0, 1_000}) {
                for (Object[] p : phases) {
                    if (!at.isBefore(((Instant) p[1]).minusNanos(room)) && !at.isAfter(((Instant) p[2]).plusNanos(room))) {
                        return (String) p[0];
                    }
                }
            }
            return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS").format(at.atZone(IST)) + " IST";
        }
        return ids(value.toString()).replace("\n", "\\n");
    }

    private static final java.util.regex.Pattern UUID_TEXT = java.util.regex.Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    /** Ids inside a text (the Recipient rule's JSON) as names too. */
    private String ids(String text) {
        return UUID_TEXT.matcher(text).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(names.getOrDefault(UUID.fromString(m.group()), "UNKNOWN-ID")));
    }
}
