package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Design 5.11 and trap 8: the e-mail code is sent by the dispatcher after the commit, from memory only. The Delivery is claimed in the
 * transaction (so the worker cannot send the masked text), attempts after 0 / 5 / 20 s (here shortened), a rollback sends nothing, and a
 * send that may have been delivered is never repeated. The sender is the recording stand-in of the test profile.
 */
class EmailCodeDispatchIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcClient jdbc;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        email.reset();
    }

    private LoggedIn person() {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        owner.update("update person set email = ?, email_confirmed_at = null where id = ?", "p." + UUID.randomUUID() + "@example.com", in.person().getId());
        return in;
    }

    private void ask(LoggedIn in) throws Exception {
        mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer())).andExpect(status().isAccepted());
    }

    private Map<String, Object> delivery(LoggedIn in) {
        return owner.queryForMap("select id, status, reason, attempt_count, claimed_until, next_attempt_at, body from delivery where recipient_member_id = ?", in.member().getId());
    }

    /** The first attempt is temporary, the second is taken: Sent after two calls, one attempt row, never Queued for the worker. */
    @Test
    void temporaryFailureIsRetriedInsideTheLeaseAndEndsSent() throws Exception {
        LoggedIn in = person();
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION), SendResult.accepted());
        ask(in);
        assertThat(email.calls()).hasSize(2);
        assertThat(delivery(in)).containsEntry("status", "SENT").containsEntry("claimed_until", null);
        assertThat(nts.attemptsOf((java.util.UUID) delivery(in).get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "ACCEPTED"));
        // the worker finds nothing to send: the masked text can never go out
        assertThat(nts.sendOnly(in.society().getId())).isZero();
        assertThat(email.calls()).hasSize(2);
    }

    /** Three temporary answers: Failed with the last reason, not Queued (the worker would send the masked text); the person asks again. */
    @Test
    void stillTemporaryAfterTheLastAttemptIsFailedNotQueued() throws Exception {
        LoggedIn in = person();
        email.answer(SendResult.temporary(DeliveryReason.NO_CONNECTION), SendResult.temporary(DeliveryReason.PROVIDER_BUSY),
                SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        ask(in);
        assertThat(email.calls()).hasSize(3);
        assertThat(delivery(in)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_BUSY").containsEntry("next_attempt_at", null);
        assertThat(nts.sendOnly(in.society().getId())).isZero();
        assertThat(email.calls()).hasSize(3);
    }

    /** A permanent answer or an exception (it may have been sent) is one call only. */
    @Test
    void permanentAnswerOrExceptionIsOneCall() throws Exception {
        LoggedIn refused = person();
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        ask(refused);
        assertThat(email.callsFor(refused.member().getId())).hasSize(1);
        assertThat(delivery(refused)).containsEntry("status", "FAILED").containsEntry("reason", "ADDRESS_REFUSED");

        LoggedIn crashed = person();
        email.failWith(new IllegalStateException("boom asha@example.com"));
        ask(crashed);
        assertThat(email.callsFor(crashed.member().getId())).hasSize(1);
        assertThat(delivery(crashed)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_ERROR");
    }

    /**
     * BR-2: the code is sent only after the change that asked for it is saved. Inside the transaction the Delivery is already claimed
     * (lease and an open attempt); a rollback leaves no row and sends nothing.
     */
    @Test
    void claimedInTheTransactionAndNothingSentOnRollback() {
        LoggedIn in = person();
        UUID society = in.society().getId();
        try {
            SocietyContext.runAs(society, () -> tx.execute(s -> {
                notifications.requestNow(NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE).key("confirmation:" + UUID.randomUUID())
                        .recipients(RecipientRule.persons(in.member().getId())).value("code", Value.secret("123456")).build());
                List<Map<String, Object>> rows = jdbc.sql("select status, claimed_until, attempt_count, body from delivery where recipient_member_id = :m")
                        .param("m", in.member().getId()).query().listOfRows();
                assertThat(rows).singleElement().satisfies(r -> {
                    assertThat(r.get("status")).isEqualTo("QUEUED");
                    assertThat(r.get("claimed_until")).isNotNull();
                    assertThat(r.get("body").toString()).startsWith("\u2022\u2022\u2022\u2022\u2022\u2022").doesNotContain("123456");
                });
                assertThat(jdbc.sql("select count(*) from delivery_attempt a join delivery d on d.id = a.delivery_id where d.recipient_member_id = :m and a.result is null")
                        .param("m", in.member().getId()).query(Integer.class).single()).isEqualTo(1);
                throw new IllegalStateException("the caller's change failed");
            }));
        } catch (IllegalStateException expected) {
            assertThat(expected.getMessage()).isEqualTo("the caller's change failed");
        }
        assertThat(email.calls()).isEmpty();
        assertThat(owner.queryForObject("select count(*) from delivery where recipient_member_id = ?", Integer.class, in.member().getId())).isZero();
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and type = 'EMAIL_CONFIRMATION_CODE'", Integer.class,
                society)).isZero();
    }

    /** Programming errors: a secret in a type that does not accept it, and a type with secrets sent with {@code request}, are refused. */
    @Test
    void secretsOnlyWhereAllowedAndOnlyByRequestNow() {
        LoggedIn in = person();
        UUID society = in.society().getId();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(
                NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE)
                    .key("x:" + UUID.randomUUID()).recipients(RecipientRule.persons(in.member().getId())).value("code", Value.secret("123456")).build())))).isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestNow(
                NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION)
                    .key("y:" + UUID.randomUUID()).recipients(RecipientRule.persons(in.member().getId())).value("code", Value.secret("123456")).build())))).isInstanceOf(IllegalArgumentException.class);
        assertThat(email.calls()).isEmpty();
    }
}
