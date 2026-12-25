package com.hsp.notification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.people.entity.Member;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** What the two tests about a Source share: people with a phone and messages about a Source, at an hour the test chooses. */
@PushTest
abstract class SourceTestSupport extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired RecordingPushSender phones;
    @Autowired TestSourceGate gate;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    @BeforeEach
    @AfterEach
    void clean() {
        phones.reset();
        gate.reset();
        email.reset();
        clock.reset();
    }

    protected NotificationWorld at(LocalTime time) throws Exception {
        PushTest.Clock.at(clock, time);
        return new NotificationWorld(login, mvc);
    }

    protected Member personWithPhone(NotificationWorld w, String name) throws Exception {
        Member m = w.person(name, Role.OWNER);
        LoggedIn session = login.login(m, "MOBILE");
        mvc.perform(put("/api/v1/me/devices/" + UUID.randomUUID()).header("Authorization", session.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        return m;
    }

    /** A Normal message; {@code source} may be null. */
    protected void message(NotificationWorld w, Member m, Source source) {
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("test:" + UUID.randomUUID()).source(source)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("Q-1")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                .value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    protected Map<String, Object> push(Member m) {
        return nts.delivery(m.getId(), Channel.PUSH);
    }
}
