package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.expense.service.ExpenseLock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** F-007 AC-6.4, 6.5, 4.7: a decision and something else at the same moment, ten rounds each. Exactly one wins. */
class ExpenseApprovalConcurrencyIT extends ExpenseApiSupport {

    private static final int ROUNDS = 10;

    @Autowired ExpenseLock lock;
    @Autowired TransactionTemplate tx;

    private LoggedIn sender;
    private LoggedIn a;
    private LoggedIn b;

    private record Answer(int status, String body) {}

    @BeforeEach
    void threePeople() {
        sender = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        a = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        b = colleague(sender, "Uma Rao", Role.TREASURER);
        approval(sender, true);
    }

    private static Callable<Answer> call(Callable<ResultActions> request) {
        return () -> {
            var r = request.call().andReturn().getResponse();
            return new Answer(r.getStatus(), r.getContentAsString());
        };
    }

    /** One 200 and one 409; the body of the 409. */
    private static String refusalOfOne(List<Answer> answers) {
        assertThat(answers).extracting(Answer::status).containsExactlyInAnyOrder(200, 409);
        return answers.stream().filter(x -> x.status() == 409).findFirst().orElseThrow().body();
    }

    private long audited(String id) {
        return audit(sender).stream().filter(r -> id.equals(r.get("target_id"))).count();
    }

    @Test
    void twoApprovers() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(sender);
            List<Answer> out = both(call(() -> approve(a, id, 0)), call(() -> approve(b, id, 0)));
            assertThat(refusalOfOne(out)).as("round %d", round).contains("EXPENSE_NOT_WAITING", "This expense is already approved.");
            assertThat(row(id)).containsEntry("status", "APPROVED").containsEntry("version", 1L).containsEntry("approved_by_member_id", (out.get(0).status() == 200 ? a : b).member().getId());
            assertThat(audited(id)).isEqualTo(2);
        }
    }

    @Test
    void approveAgainstReject() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(sender);
            List<Answer> out = both(call(() -> approve(a, id, 0)), call(() -> reject(b, id, 0, "no bill attached")));
            boolean approved = out.get(0).status() == 200;
            assertThat(refusalOfOne(out)).as("round %d", round).contains(approved ? "This expense is already approved." : "This expense is already rejected.");
            assertThat(row(id)).containsEntry("status", approved ? "APPROVED" : "REJECTED").containsEntry(approved ? "rejected_by_member_id" : "approved_by_member_id", null);
            assertThat(audited(id)).isEqualTo(2);
        }
    }

    /** E-15: never approved with the values that nobody but the Sender saw. */
    @Test
    void approveAgainstTheChangeOfTheSender() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(sender, "vendor", "Seen Vendor");
            List<Answer> out = both(call(() -> approve(a, id, 0)), call(() -> change(sender, id, 0, "vendor", "Unseen Vendor")));
            boolean approved = out.get(0).status() == 200;
            assertThat(refusalOfOne(out)).as("round %d", round).contains(approved ? "EXPENSE_APPROVED_LOCKED" : "CONCURRENT_MODIFICATION");
            assertThat(row(id)).containsEntry("status", approved ? "APPROVED" : "WAITING_APPROVAL").containsEntry("vendor", approved ? "Seen Vendor" : "Unseen Vendor");
        }
    }

    @Test
    void approveAgainstCancel() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(sender);
            List<Answer> out = both(call(() -> approve(a, id, 0)), call(() -> cancel(b, id, 0, "typed twice")));
            boolean approved = out.get(0).status() == 200;
            assertThat(refusalOfOne(out)).as("round %d", round).contains(approved ? "CONCURRENT_MODIFICATION" : "EXPENSE_NOT_WAITING");
            assertThat(row(id)).containsEntry("status", approved ? "APPROVED" : "CANCELLED").containsEntry("approved_by_member_id", approved ? a.member().getId() : null);
        }
    }

    /** E-16: the Sender with both roles never wins, not even against nobody. */
    @Test
    void theSenderNeverWins() throws Exception {
        LoggedIn both = colleague(sender, "Both Roles", Role.SOCIETY_ADMIN, Role.TREASURER);
        for (int round = 1; round <= ROUNDS; round++) {
            String id = expense(both);
            List<Answer> out = both(call(() -> approve(both, id, 0)), call(() -> approve(a, id, 0)));
            assertThat(out.get(0).status()).as("round %d", round).isEqualTo(409);
            assertThat(out.get(1).status()).isEqualTo(200);
            assertThat(row(id)).containsEntry("approved_by_member_id", a.member().getId());
        }
    }

    /** AC-6.6: the role is lost while the approval waits for the lock. */
    @Test
    void theRoleIsCheckedAgainAfterTheLock() throws Exception {
        String id = expense(sender);
        for (boolean approve : new boolean[] {true, false}) {
            LoggedIn leaving = colleague(sender, "Leaving Person", Role.TREASURER);
            Answer answer;
            try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
                Future<Answer> waiting = SocietyContext.runAs(sender.society().getId(), () -> tx.execute(s -> {
                    lock.acquire();
                    Future<Answer> f = pool.submit(call(() -> approve ? approve(leaving, id, 0) : reject(leaving, id, 0, "no bill attached")));
                    await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class) > 0);
                    db.update("update society_member set roles = '{COMMITTEE_MEMBER}' where id = ?", leaving.member().getId());
                    return f;
                }));
                answer = waiting.get();
            }
            assertThat(answer.status()).as("approve %s", approve).isEqualTo(403);
        }
        assertThat(row(id)).containsEntry("status", "WAITING_APPROVAL").containsEntry("version", 0L);
    }
}
