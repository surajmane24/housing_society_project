package com.hsp.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SEC-28 (application part): a unique index hit by a race gives the neutral answer of its constraint name, and neither the
 * answer nor the log shows the number or the text of the database ("Detail: Key (mobile)=(+91...)").
 */
@ExtendWith(OutputCaptureExtension.class)
class ConstraintErrorsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager tx;

    @Test
    void knownConstraintNamesGiveTheirCodeAndUnknownOnesGiveNothing() {
        assertThat(ConstraintErrors.lookup("ux_person_mobile")).map(ConstraintErrors::code).contains(ErrorCode.MOBILE_NOT_AVAILABLE);
        assertThat(ConstraintErrors.lookup("UX_PERSON_MOBILE")).isPresent();
        assertThat(ConstraintErrors.lookup("something_else")).isEqualTo(Optional.empty());
        assertThat(ConstraintErrors.lookup(null)).isEmpty();
    }

    /**
     * Deterministic race: this test holds an uncommitted row with the number, the invite passes its own check (it cannot see the
     * row), waits at the unique index, and fails when the row is committed. A second thread of the same kind is the "two parallel
     * invites" of AC-1.5: exactly one wins.
     */
    @Test
    void anInviteThatLosesTheRaceForANumberAnswers409WithoutTheNumberInTheAnswerOrTheLog(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String mobile = TestLogin.randomMobile().e164();
        TransactionTemplate template = new TransactionTemplate(tx);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            String[] body = new String[1];
            // the row is written inside the transaction and committed only after the invite waits at the index
            Object committed = template.execute(status -> {
                jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile) values (?, now(), 'test', now(), 'test', 'Racer', ?)",
                        UUID.randomUUID(), mobile);
                Future<Integer> f = pool.submit(() -> {
                    var result = mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Loser\",\"mobile\":\"" + mobile + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")).andReturn().getResponse();
                    body[0] = result.getContentAsString();
                    return result.getStatus();
                });
                waitUntilSomeoneWaitsForALock();
                return f;
            });
            @SuppressWarnings("unchecked")
            Future<Integer> f = (Future<Integer>) committed;
            assertThat(f.get(20, TimeUnit.SECONDS)).isEqualTo(409);
            assertThat(body[0]).contains("MOBILE_NOT_AVAILABLE").doesNotContain(mobile).doesNotContain(mobile.substring(3));
        } finally {
            pool.shutdownNow();
        }
        assertThat(output.getAll()).as("the log shows the constraint name only").contains("constraint=ux_person_mobile")
                .doesNotContain(mobile.substring(3)).doesNotContain("Detail:").doesNotContain("Key (mobile)");
    }

    private void waitUntilSomeoneWaitsForALock() {
        for (int i = 0; i < 100; i++) {
            Integer waiting = jdbc.queryForObject("select count(*) from pg_locks where not granted", Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("the invite never waited at the unique index");
    }
}
