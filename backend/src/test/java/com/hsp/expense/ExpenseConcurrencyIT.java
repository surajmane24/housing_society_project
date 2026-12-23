package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.expense.service.ExpenseLock;
import java.time.Duration;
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

/** F-007 BR-17, trap 2: two requests at the same moment, ten rounds each. Never both win. */
class ExpenseConcurrencyIT extends ExpenseApiSupport {

    private static final int ROUNDS = 10;

    @Autowired ExpenseLock lock;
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

    /** AC-1.7: "Save" pressed twice, with a file. */
    @Test
    void twoSaves() throws Exception {
        LoggedIn a = treasurer();
        approval(a, true);
        for (int round = 1; round <= ROUNDS; round++) {
            String key = UUID.randomUUID().toString();
            Map<String, Object> form = form("fileIds", List.of(pdf(a)));
            List<Answer> out = both(call(() -> create(a, key, form)), call(() -> create(a, key, form)));
            assertThat(only(out, 201).body()).as("round %d", round).isEqualTo(only(out, 200).body());
            assertThat(count("expense", a)).as("round %d", round).isEqualTo(round);
            assertThat(audit(a)).as("round %d", round).hasSize(round);
        }
    }

    /** AC-9.3: one file, two forms. */
    @Test
    void oneFileGoesToOneExpense() throws Exception {
        LoggedIn a = treasurer();
        for (int round = 1; round <= ROUNDS; round++) {
            String file = pdf(a);
            List<Answer> out = both(call(() -> create(a, form("fileIds", List.of(file)))), call(() -> create(a, form("fileIds", List.of(file)))));
            only(out, 201);
            assertThat(only(out, 404).body()).contains("FILE_NOT_FOUND");
            assertThat(count("expense", a)).as("round %d", round).isEqualTo(round);
        }
    }

    /** AC-4.7. */
    @Test
    void twoChangesOfOneExpense() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = expense(a);
        for (int round = 0; round < ROUNDS; round++) {
            long version = round;
            List<Answer> out = both(call(() -> change(a, id, version, "vendor", "By A")), call(() -> change(b, id, version, "vendor", "By B")));
            String winner = only(out, 200).body().contains("By A") ? "By A" : "By B";
            assertThat(only(out, 409).body()).contains("CONCURRENT_MODIFICATION");
            assertThat(row(id)).as("round %d", round).containsEntry("vendor", winner).containsEntry("version", version + 1);
        }
        assertThat(audit(a)).hasSize(1 + ROUNDS);
    }

    /** AC-4.7: a cancelled expense never gets the values of the other person, and a changed one is not cancelled unseen. */
    @Test
    void aChangeAndACancel() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(a);
            List<Answer> out = both(call(() -> change(a, id, 0, "vendor", "Changed Vendor")), call(() -> cancel(b, id, 0, "typed twice")));
            only(out, 200);
            assertThat(only(out, 409).body()).containsAnyOf("CONCURRENT_MODIFICATION", "EXPENSE_CANCELLED");
            boolean cancelled = out.get(1).status() == 200;
            assertThat(row(id)).as("round %d", round).containsEntry("status", cancelled ? "CANCELLED" : "RECORDED")
                    .containsEntry("vendor", cancelled ? "Sharma Electricals" : "Changed Vendor");
        }
    }

    /** The other person's change with the approval On: he becomes the Sender and the slower one is told so. */
    @Test
    void twoChangesWhileApprovalIsOnHaveOneSender() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 1; round <= ROUNDS; round++) {
            approval(a, false);
            String id = expense(a);
            approval(a, true);
            List<Answer> out = both(call(() -> change(a, id, 0)), call(() -> change(b, id, 0)));
            only(out, 200);
            assertThat(only(out, 409).body()).contains("EXPENSE_SENDER_ONLY");
            assertThat(row(id)).as("round %d", round).containsEntry("submission_no", 1).containsEntry("status", "WAITING_APPROVAL")
                    .containsEntry("sender_member_id", (out.get(0).status() == 200 ? a : b).member().getId());
        }
    }

    /** The person loses the role while his request waits for the lock: he is asked again after it, and nothing is written. */
    @Test
    void theRoleIsCheckedAgainAfterTheLock() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        for (String what : new String[] {"create", "change", "cancel"}) {
            LoggedIn b = colleague(a, "Ravi Kale", Role.TREASURER);
            Answer answer;
            try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
                Future<Answer> waiting = SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> {
                    lock.acquire();
                    Future<Answer> f = pool.submit(call(() -> switch (what) {
                        case "create" -> create(b, form());
                        case "change" -> change(b, id, 0, "vendor", "By B");
                        default -> cancel(b, id, 0, "typed twice");
                    }));
                    await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class) > 0);
                    db.update("update society_member set roles = '{COMMITTEE_MEMBER}' where id = ?", b.member().getId());
                    return f;
                }));
                answer = waiting.get();
            }
            assertThat(answer.status()).as(what).isEqualTo(403);
        }
        assertThat(count("expense", a)).isEqualTo(1);
        assertThat(row(id)).containsEntry("version", 0L).containsEntry("status", "RECORDED");
    }
}
