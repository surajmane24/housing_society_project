package com.hsp.common.error;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import java.sql.Connection;
import java.sql.PreparedStatement;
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

/**
 * SEC-28 (application part): a unique index hit by a race gives the neutral answer of its constraint name, and neither the
 * answer nor the log shows the number or the text of the database ("Detail: Key (mobile)=(+91...)").
 */
@ExtendWith(OutputCaptureExtension.class)
class ConstraintErrorsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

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
        UUID racer = UUID.randomUUID();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            String[] body = new String[1];
            // F-024: the row is written on an OWNER connection with an open transaction (row-level security does not bind it, and the
            // application cannot see it) and committed only after the invite waits at the index
            Future<Integer> f;
            try (Connection owner = OwnerJdbc.dataSource().getConnection()) {
                owner.setAutoCommit(false);
                try (PreparedStatement insert = owner.prepareStatement("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 'test', now(), 'test', 'Racer', ?, ?)")) {
                    insert.setObject(1, racer);
                    insert.setString(2, mobile);
                    insert.setString(3, TestPeople.emailOf(mobile));
                    insert.executeUpdate();
                }
                try (PreparedStatement insert = owner.prepareStatement("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) values (gen_random_uuid(), ?, now(), 'test', now(), 'test', ?, '{OWNER}', 'ACTIVE', now())")) {
                    insert.setObject(1, admin.society().getId());
                    insert.setObject(2, racer);
                    insert.executeUpdate();
                }
                f = pool.submit(() -> {
                    var result = mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Loser\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")).andReturn().getResponse();
                    body[0] = result.getContentAsString();
                    return result.getStatus();
                });
                waitUntilSomeoneWaitsForALock();
                owner.commit();
            }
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
