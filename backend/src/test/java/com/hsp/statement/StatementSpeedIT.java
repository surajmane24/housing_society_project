package com.hsp.statement;

import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 AC-12.5 and AC-7.6: the largest statement (5,000 rows) in the largest society (2,000 flats). The times are only asserted, never printed: the repository is public. */
class StatementSpeedIT extends AbstractIntegrationTest {

    private static final int FLATS = 2000;
    private static final int ROWS = 5000;
    private static final int READY = 500;
    /** Mobile numbers that no other test of this run has: {@code +91 8771...}. */
    private static final int FIRST_MOBILE = 771_000_000;
    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;

    @AfterEach
    void today() {
        clock.reset();
    }

    @Test
    void theLargestStatementIsMatchedAndRecordedInTime() throws Exception {
        StatementWorld w = new StatementWorld(mvc, login, clock);
        fillUp(w);
        LoggedIn colleague = login.active(w.admin.society(), Set.of(Role.TREASURER));

        // AC-12.5, first half: from the file to the first page of the matched list
        String[] rows = IntStream.range(0, ROWS).mapToObj(StatementSpeedIT::row).toArray(String[]::new);
        long began = System.nanoTime();
        String statement = w.upload(csv(rows));
        JsonNode matched = w.match(statement);
        w.api.get(w.treasurer, StatementsApi.API + "/" + statement + "/lines?tab=MATCHED").andExpect(status().isOk());
        figure("file to list", began);
        assertThat(ms(began)).as("the matched list within 30 s").isLessThan(30_000);
        assertThat(matched.get("lines").asInt()).isEqualTo(ROWS);
        assertThat(matched.get("counts").get("matched").asInt()).isEqualTo(READY);
        assertThat(matched.get("counts").get("check").asInt()).isEqualTo(ROWS - READY);

        // AC-7.6 (A-11): the statement is matched again and again while a colleague types payments and takes one back
        String lines = "statement-lines:" + w.society();
        List<Long> payments = Collections.synchronizedList(new ArrayList<>());
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            for (int round = 0; round < 3; round++) {
                int n = round;
                String paid = w.payByHand("A-301", "40." + (10 + n), StatementWorld.TODAY, "BEFORE00" + n);
                Future<Long> matching = pool.submit(() -> {
                    long from = System.nanoTime();
                    w.match(statement);
                    figure("matching alone", from);
                    return ms(from);
                });
                // the matching has the lines, then the reversal waits for them, then the payments are pressed: the order that refused them before A-11
                await().pollInterval(Duration.ofMillis(10)).until(() -> OwnerJdbc.isHeld(lines));
                List<Future<Integer>> answers = new ArrayList<>();
                answers.add(pool.submit(() -> {
                    long from = System.nanoTime();
                    int status = w.api.post(colleague, "/api/v1/payments/" + paid + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"Typed for the wrong flat\",\"version\":0}")
                            .andReturn().getResponse().getStatus();
                    figure("reversal beside a matching", from);
                    return status;
                }));
                await().pollInterval(Duration.ofMillis(10)).until(() -> OwnerJdbc.waitingFor(lines) == 1);
                for (String form : List.of(typed(w, "A-301", "50." + (10 + n), "BESIDE0" + n + "1"), typed(w, "A-302", "50." + (10 + n), "BESIDE0" + n + "2"))) {
                    answers.add(pool.submit(() -> {
                        long from = System.nanoTime();
                        int status = w.api.pay(colleague, form).andReturn().getResponse().getStatus();
                        payments.add(ms(from));
                        return status;
                    }));
                }
                for (Future<Integer> answer : answers) {
                    statuses.add(answer.get());
                }
                matching.get();
            }
        }
        figure("payments beside a matching " + statuses + " " + payments + " ms", 0);
        assertThat(statuses).as("answers beside a matching").containsExactly(200, 201, 201, 200, 201, 201, 200, 201, 201);
        assertThat(payments).as("ms of each payment beside a matching").hasSize(6).allMatch(ms -> ms < 3_000);

        // AC-12.5, second half: 500 payments in this society
        JsonNode summary = w.summary(statement);
        assertThat(summary.get("payments").asInt()).isEqualTo(READY);
        began = System.nanoTime();
        JsonNode end = w.record(statement);
        figure("500 payments", began);
        assertThat(ms(began)).as("500 payments within 120 s").isLessThan(120_000);
        assertThat(end.get("recordedPayments").asInt()).isEqualTo(READY);
        assertThat(end.get("failedLines").asInt()).isZero();
        w.booksAreRight();
    }

    private static String typed(StatementWorld w, String label, String amount, String reference) {
        return StatementsApi.form(w.flats.get(label), amount, "UPI", StatementWorld.TODAY, reference, null, null, null, "Somebody", null);
    }

    /** One line in ten names its flat; the others are as much work as a line can be: a long text, the name of an owner, and an amount that equals the dues of every flat. */
    private static String row(int i) {
        String text = i % (ROWS / READY) == 0 ? "UPI/CR/SPEED OWNER " + i + "/S-" + (i / 10 + 1) + " MAINT" : "NEFT CR FROM SPEED OWNER " + (i % 1997 + 1) + " FOR THE MONTH " + "WITH THANKS AND REGARDS ".repeat(9);
        return String.format("%02d/12/2026|%s|SPEED%07d|3500.00", 1 + i % 14, text.strip(), i);
    }

    /** As many flats as a society can have, each with an owner and open dues of 3,500.00. */
    private static void fillUp(StatementWorld w) {
        UUID society = w.society();
        UUID wing = UUID.randomUUID();
        int more = FLATS - w.flats.size();
        w.owner.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'S')", wing, society);
        w.owner.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select gen_random_uuid(), ?, " + NOW + ", ?, g::text, g % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, ?) g", society, wing, more);
        // the flat number of the owner in his name; the same id for a person, his membership and his flat
        String of = "md5(? || f.number)::uuid";
        w.owner.update("with people as (insert into person (id, " + AUDIT + ", name, mobile, email, language) select " + of + ", " + NOW + ", 'Speed Owner ' || f.number, '+918' || (? + f.number::int),"
                + " 'speed' || (? + f.number::int) || '@example.in', 'en' from flat f where f.wing_id = ? returning id)"
                + " insert into society_member (id, society_id, " + AUDIT + ", person_id, roles, status, invited_at, invite_expires_at, activated_at, roles_follow_links)"
                + " select id, ?, " + NOW + ", id, ARRAY['OWNER']::varchar[], 'ACTIVE', now(), now(), now(), true from people", wing.toString(), FIRST_MOBILE, FIRST_MOBILE, wing, society);
        w.owner.update("insert into flat_link (id, society_id, " + AUDIT + ", flat_id, member_id, relation, household, is_primary, moved_in_on)"
                + " select gen_random_uuid(), ?, " + NOW + ", f.id, " + of + ", 'OWNER', 'OWNER', true, date '2018-01-01' from flat f where f.wing_id = ?", society, wing.toString(), wing);
        w.owner.update("insert into opening_balance (id, society_id, " + AUDIT + ", flat_id, kind, amount) select gen_random_uuid(), ?, " + NOW + ", f.id, 'DUES', 3500.00 from flat f where f.wing_id = ?",
                society, wing);
        w.owner.update("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, opening_balance_id, due_date, charges, outstanding)"
                + " select gen_random_uuid(), ?, " + NOW + ", o.flat_id, 'OPENING', o.id, date '2026-11-30', 3500.00, 3500.00 from opening_balance o join flat f on f.id = o.flat_id where f.wing_id = ?",
                society, wing);
        assertThat(w.owner.queryForObject("select count(*) from flat where society_id = ?", Integer.class, society)).isEqualTo(FLATS);
    }

    private static long ms(long since) {
        return (System.nanoTime() - since) / 1_000_000;
    }

    /** Only on the computer of somebody who asks for it. */
    private static void figure(String what, long since) {
        if (System.getenv("HSP_TEST_FIGURES") != null) {
            System.out.println("F-012.1 " + what + (since == 0 ? "" : ": " + ms(since) + " ms"));
        }
    }
}
