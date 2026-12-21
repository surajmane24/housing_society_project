package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.PushChannelSender;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.notification.delivery.RecordingPushSender.RecordedPush;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * T-C2 end to end (design 5.7) with the real PUSH Channel and the recording phone sender (AC-19.4: no Firebase account in tests and CI):
 * every phone in the person's language (AC-7.2), no phone (AC-7.6), a phone the provider no longer knows (AC-7.5), payload (AC-7.8),
 * phones that log out before the send, and the "never twice" rule with several phones (R-1, AC-8.2, AC-8.3).
 */
@PushTest
@ExtendWith(OutputCaptureExtension.class)
class PushDeliveryIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired RecordingPushSender phones;
    @Autowired PushChannelSender pushChannel;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    void clean() {
        phones.reset();
        // quiet hours are on in this context: these tests run at noon India time, whatever the hour of the build
        PushTest.Clock.at(clock, java.time.LocalTime.NOON);
    }

    @AfterEach
    void resetClock() {
        phones.reset();
        clock.reset();
    }

    /** A phone of the member registered through N11 with a phone-app session; its installation id. */
    private UUID phone(Member m, String token) throws Exception {
        LoggedIn session = login.login(m, "MOBILE");
        UUID installation = UUID.randomUUID();
        mvc.perform(put("/api/v1/me/devices/" + installation).header("Authorization", session.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        sessions.put(installation, session);
        return installation;
    }

    private final Map<UUID, LoggedIn> sessions = new java.util.HashMap<>();

    private UUID phone(Member m) throws Exception {
        return phone(m, "tok-" + UUID.randomUUID());
    }

    private void notice(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("C-303")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    private Map<String, Object> push(Member m) {
        return nts.delivery(m.getId(), Channel.PUSH);
    }

    /** AC-19.2 (start-up label), AC-19.4: tests and CI push to the recording stand-in. */
    @Test
    void theRecordingSenderIsThePushChannel() {
        assertThat(pushChannel.isSetUp()).isTrue();
        assertThat(pushChannel.setUpLabel()).isEqualTo("recording");
    }

    /** AC-7.2: each registered phone gets the push, title and body in the person's language; AC-7.8 payload = title, body, item id. */
    @Test
    void everyPhoneInLanguage() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = login.member(admin.society(), TestLogin.randomMobile(), "Hema Hindi", java.util.Set.of(Role.OWNER),
                com.hsp.people.entity.MemberStatus.ACTIVE);
        owner.update("update person set language = 'hi' where id = ?", m.getPersonId());
        UUID one = phone(m);
        UUID two = phone(m);
        SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> notifications.request(NotificationRequest
                .of(F010NotificationTypes.TEST_NOTIFICATION).key("test:" + UUID.randomUUID()).recipients(RecipientRule.persons(m.getId())).build())));
        nts.process(admin.society().getId());

        assertThat(push(m)).containsEntry("status", "SENT");
        List<RecordedPush> got = phones.sentTo(m.getId());
        assertThat(got).extracting(RecordedPush::installationId).containsExactlyInAnyOrder(one, two);
        UUID item = (UUID) nts.inboxOf(m.getId()).get(0).get("id");
        assertThat(got).allSatisfy(p -> {
            assertThat(p.title()).isEqualTo("परीक्षण संदेश");
            assertThat(p.body()).startsWith("यह HSP का एक परीक्षण संदेश है।");
            assertThat(p.inboxItemId()).isEqualTo(item);
        });
        assertThat(nts.attemptsOf((UUID) push(m).get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "ACCEPTED"));
    }

    /** AC-7.6, E-4: no registered phone → push Skipped "No phone registered"; the Inbox item is made. */
    @Test
    void noPhoneIsSkipped() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        notice(admin.society().getId(), m, "test:nophone");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_DEVICE");
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(phones.sent()).isEmpty();
    }

    /** AC-7.5, E-7: the provider no longer knows the phone → its registration is removed, the Delivery Failed "Device not registered". */
    @Test
    void unregisteredRemovesRegistration() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID gone = phone(m);
        phones.answerFor(gone, SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED));
        notice(admin.society().getId(), m, "test:gone1");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "FAILED").containsEntry("reason", "DEVICE_NOT_REGISTERED");
        assertThat(owner.queryForObject("select count(*) from device_registration where installation_id = ?", Long.class, gone)).isZero();
        assertThat(nts.attemptsOf((UUID) push(m).get("id"))).singleElement()
                .satisfies(a -> assertThat(a).containsEntry("result", "PERMANENT_FAILURE").containsEntry("reason", "DEVICE_NOT_REGISTERED"));
        notice(admin.society().getId(), m, "test:gone2");
        nts.process(admin.society().getId());
        assertThat(nts.deliveriesOf(m.getId())).filteredOn(d -> d.get("channel").equals("PUSH")).extracting(d -> d.get("reason"))
                .containsExactly("DEVICE_NOT_REGISTERED", "NO_DEVICE");
    }

    /** R-1: one phone took it, the other was busy → Sent; nothing is sent again later (the first phone never gets it twice). */
    @Test
    void oneAcceptedOneBusyIsSentOnceAndNeverAgain() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID ok = phone(m);
        UUID busy = phone(m);
        phones.answerFor(busy, SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        notice(admin.society().getId(), m, "test:mix");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "SENT");
        clock.advance(Duration.ofHours(2));
        nts.process(admin.society().getId());
        assertThat(phones.sentTo(m.getId())).extracting(RecordedPush::installationId).containsExactly(ok);
    }

    /** A gone phone and a busy one → tried again later for the phone that is left only (nobody had it). */
    @Test
    void goneAndBusyIsTriedAgainForThePhoneThatIsLeft() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID busy = phone(m);
        UUID gone = phone(m);
        phones.answerFor(busy, SendResult.temporary(DeliveryReason.NO_CONNECTION));
        phones.answerFor(gone, SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED));
        notice(admin.society().getId(), m, "test:gonebusy");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "QUEUED");
        clock.advance(Duration.ofMinutes(1).plusSeconds(1));
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "SENT");
        assertThat(phones.sentTo(m.getId())).extracting(RecordedPush::installationId).containsExactly(busy);
    }

    /** R-1, slice A observation 3: "may have been sent" on one phone (TIMEOUT) beats "busy" on another: never tried again. */
    @Test
    void unknownOnOnePhoneIsNeverTriedAgain() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID unknown = phone(m);
        UUID busy = phone(m);
        phones.answerFor(unknown, SendResult.permanent(DeliveryReason.TIMEOUT));
        phones.answerFor(busy, SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        notice(admin.society().getId(), m, "test:unknown");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "FAILED").containsEntry("reason", "TIMEOUT");
        clock.advance(Duration.ofHours(1));
        nts.process(admin.society().getId());
        assertThat(phones.sent()).isEmpty();
        assertThat(((Number) push(m).get("attempt_count")).intValue()).isEqualTo(1);
    }

    /** AC-7.4: a phone that logged out after the Notification was made gets nothing; the Delivery fails "No phone registered". */
    @Test
    void aPhoneThatLoggedOutBeforeTheSendGetsNothing() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID installation = phone(m);
        notice(admin.society().getId(), m, "test:logout");
        nts.expandOnly(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "QUEUED");
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", sessions.get(installation).bearer())).andExpect(status().isNoContent());
        nts.sendOnly(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "FAILED").containsEntry("reason", "NO_DEVICE");
        assertThat(phones.sent()).isEmpty();
    }

    /** A session that ended without the event (for example in another society, or past its end) never gets a push either. */
    @Test
    void aRegistrationOfAnEndedSessionIsNotUsed() throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        UUID installation = phone(m);
        owner.update("update login_session set expires_at = ? where id = ?", java.sql.Timestamp.from(clock.instant().minusSeconds(60)),
                sessions.get(installation).sessionId());
        notice(admin.society().getId(), m, "test:expired");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_DEVICE");
        assertThat(phones.sent()).isEmpty();
    }

    /** An exception of the phone sender is a permanent PROVIDER_ERROR (never twice); C-8: no token in any log line of the run. */
    @Test
    void senderExceptionIsPermanentAndTheTokenIsNeverLogged(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        Member m = admin.member();
        String token = "secret-token-" + UUID.randomUUID();
        phone(m, token);
        phones.failWith(new IllegalStateException("boom " + token));
        notice(admin.society().getId(), m, "test:boom");
        nts.process(admin.society().getId());
        assertThat(push(m)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_ERROR");
        assertThat(output.getAll()).doesNotContain(token);
        assertThat(owner.queryForObject("select count(*) from delivery_attempt a join delivery d on d.id = a.delivery_id "
                + "where d.recipient_member_id = ? and (a::text like '%' || ? || '%')", Long.class, m.getId(), token)).isZero();
    }
}
