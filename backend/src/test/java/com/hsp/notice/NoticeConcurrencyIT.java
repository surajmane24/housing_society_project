package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notice.service.NoticeLock;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** F-008 D-6: requests at the same moment, ten rounds each. The limits and "once" hold. */
class NoticeConcurrencyIT extends NoticeApiSupport {

    private static final int ROUNDS = 10;

    @Autowired NoticeLock lock;
    @Autowired TransactionTemplate tx;

    private record Answer(int status, String body) {}

    private static Callable<Answer> call(Callable<ResultActions> request) {
        return () -> {
            var r = request.call().andReturn().getResponse();
            return new Answer(r.getStatus(), r.getContentAsString());
        };
    }

    private static Answer only(List<Answer> answers, int status) {
        assertThat(answers).filteredOn(a -> a.status() == status).hasSize(1);
        return answers.stream().filter(a -> a.status() == status).findFirst().orElseThrow();
    }

    /** AC-2.7. */
    @Test
    void twoSavesOfOneForm() throws Exception {
        LoggedIn a = manager();
        for (int round = 1; round <= ROUNDS; round++) {
            String key = UUID.randomUUID().toString();
            List<Answer> out = both(call(() -> create(a, key, form())), call(() -> create(a, key, form())));
            assertThat(only(out, 201).body()).as("round %d", round).isEqualTo(only(out, 200).body());
            assertThat(count("notice", a)).isEqualTo(round);
        }
    }

    /** AC-4.4. */
    @Test
    void twoManagersPublishOneDraft() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 1; round <= ROUNDS; round++) {
            String id = draft(a);
            List<Answer> out = both(call(() -> publish(a, id, 0, false)), call(() -> publish(b, id, 0, false)));
            only(out, 200);
            assertThat(only(out, 409).body()).as("round %d", round).contains("NOTICE_ALREADY_PUBLISHED");
            assertThat(actions(a)).filteredOn("NOTICE_PUBLISHED"::equals).hasSize(round);
        }
    }

    /** AC-5.2: two are pinned, two more at once: exactly one place. */
    @Test
    void twoPinsForOnePlace() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            LoggedIn a = manager();
            published(a, "pinned", true);
            published(a, "pinned", true);
            String x = published(a);
            String y = published(a);
            List<Answer> out = both(call(() -> pin(a, x, 0)), call(() -> pin(a, y, 0)));
            only(out, 200);
            assertThat(only(out, 409).body()).as("round %d", round).contains("NOTICE_PIN_LIMIT");
        }
    }

    /** AC-4.6. */
    @Test
    void twoUrgentNoticesForOnePlace() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            LoggedIn a = manager();
            published(a, "urgent", true);
            published(a, "urgent", true);
            String x = draft(a);
            List<Answer> out = both(call(() -> publish(a, x, 0, true)), call(() -> create(a, form("publish", true, "urgent", true))));
            assertThat(out).as("round %d", round).filteredOn(r -> r.status() < 300).hasSize(1);
            assertThat(only(out, 409).body()).contains("NOTICE_URGENT_LIMIT");
        }
    }

    /** Both limits with ten requests at once: three get through. */
    @Test
    void tenAtOnce() throws Exception {
        LoggedIn a = manager();
        List<Callable<Answer>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String field = i % 2 == 0 ? "urgent" : "pinned";
            calls.add(call(() -> create(a, form("publish", true, "urgent", true, "pinned", true, "title", "By " + field))));
        }
        assertThat(together(calls)).filteredOn(r -> r.status() == 201).hasSize(3);
        assertThat(db.queryForObject("select count(*) from notice where society_id = ? and urgent and pinned_at is not null", Integer.class, a.society().getId())).isEqualTo(3);
        assertThat(count("notice", a)).isEqualTo(3);
    }

    /** AC-6.8: the first wins and the second reads the message of AC-2.5. */
    @Test
    void aChangeAndAWithdrawal() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 1; round <= ROUNDS; round++) {
            String id = published(a);
            List<Answer> out = both(call(() -> change(a, id, 0, "title", "Changed title")), call(() -> withdraw(b, id, 0, "Wrong date")));
            boolean withdrawn = out.get(1).status() == 200;
            only(out, 200);
            assertThat(only(out, 409).body()).as("round %d", round).contains("CONCURRENT_MODIFICATION");
            assertThat(row(id)).containsEntry("status", withdrawn ? "WITHDRAWN" : "PUBLISHED").containsEntry("title", withdrawn ? "Water supply off" : "Changed title").containsEntry("version", 1L);
        }
    }

    /**
     * B-071, F-008 AC-11.3, the order forced: a change has its time already, two people open the notice, the change is committed. Both got the old
     * text, so both have read it "before the last update", although their time is later than the time of the change.
     */
    @Test
    void whoOpensANoticeWhileAChangeIsBeingSavedHasReadTheOldText() throws Exception {
        LoggedIn a = manager();
        LoggedIn fresh = owner(a, "Asha Rao");
        LoggedIn again = owner(a, "Binu Rao");
        String id = published(a, "text", "First text");
        open(again, id).andExpect(jsonPath("$.text").value("First text"));
        change(a, id, 0, "text", "Second text").andExpect(status().isOk());
        try (ExecutorService pool = Executors.newSingleThreadExecutor(); Connection holder = db.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var hold = holder.prepareStatement("select 1 from notice where id = ?::uuid for no key update")) { // stops the UPDATE of the change, no reader
                hold.setString(1, id);
                hold.execute();
            }
            Future<Answer> change = pool.submit(call(() -> change(a, id, 1, "text", "Third text")));
            try {
                await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where locktype = 'transactionid' and not granted", Integer.class) > 0);
                for (LoggedIn who : List.of(fresh, again)) {
                    open(who, id).andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Second text"));
                }
            } finally {
                holder.rollback();
            }
            assertThat(change.get().status()).isEqualTo(200);
        }
        assertThat(db.queryForObject("select count(*) from notice n join notice_read r on r.notice_id = n.id where n.id = ?::uuid and r.last_read_at > n.content_changed_at", Integer.class, id))
                .as("the order of this test: both opened after the time of the change").isEqualTo(2);

        String reads = API + "/" + id + "/reads";
        fetch(a, reads + "/summary").andExpect(jsonPath("$.read").value(2)).andExpect(jsonPath("$.readBeforeUpdate").value(2));
        assertThat(NoticeApiSupport.<List<String>>read(fetch(a, reads, "show", "READ_BEFORE_UPDATE"), "$.items[*].name")).containsExactly("Asha Rao", "Binu Rao");
        assertThat(NoticeApiSupport.<List<Boolean>>read(fetch(a, reads, "show", "READ"), "$.items[*].beforeLastUpdate")).containsExactly(true, true);
        open(fresh, id).andExpect(jsonPath("$.text").value("Third text"));
        assertThat(NoticeApiSupport.<List<String>>read(fetch(a, reads, "show", "READ_BEFORE_UPDATE"), "$.items[*].name")).containsExactly("Binu Rao");
        open(again, id).andExpect(jsonPath("$.text").value("Third text"));
        fetch(a, reads + "/summary").andExpect(jsonPath("$.read").value(2)).andExpect(jsonPath("$.readBeforeUpdate").value(0));
    }

    /** AC-4.8, trap 6: every write waits for the lock before it reads anything, and asks for the role after it. */
    @Test
    void theRoleIsCheckedAgainAfterTheLock() throws Exception {
        LoggedIn a = manager();
        String draft = draft(a);
        String live = published(a);
        String pinned = published(a, "pinned", true);
        Map<String, java.util.function.Function<LoggedIn, Callable<ResultActions>>> writes = Map.of(
                "create", b -> () -> create(b, form()), "change", b -> () -> change(b, draft, 0, "title", "By B"), "delete", b -> () -> remove(b, draft, 0),
                "publish", b -> () -> publish(b, draft, 0, false), "pin", b -> () -> pin(b, live, 0), "unpin", b -> () -> unpin(b, pinned, 0),
                "withdraw", b -> () -> withdraw(b, live, 0, "Wrong date"));
        for (var write : writes.entrySet()) {
            LoggedIn b = person(a, "Ravi Kale", Role.COMMITTEE_MEMBER);
            try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
                Future<Answer> waiting = SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> {
                    lock.acquire();
                    Future<Answer> f = pool.submit(call(write.getValue().apply(b)));
                    await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class) > 0);
                    db.update("update society_member set roles = '{TREASURER}' where id = ?", b.member().getId());
                    return f;
                }));
                assertThat(waiting.get().status()).as(write.getKey()).isEqualTo(403);
            }
        }
        assertThat(count("notice", a)).isEqualTo(3);
        assertThat(db.queryForList("select version from notice where society_id = ?", Long.class, a.society().getId())).containsOnly(0L);
    }
}
