package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AC-18.3 (design 7.4): over a whole run (processing, sending, retries, permanent failure, sender exception, template error, cleaned
 * Value, inbox calls) the log names types, ids, reasons and counts, never a person's name, an address, a message text or a Value.
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationLogContentIT extends AbstractIntegrationTest {

    private static final String NAME = "Xavier Logsworth";
    private static final String ADDRESS = "xavier.logsworth@example.com";
    private static final String FLAT = "ZQX-991";
    private static final String NOTE = "Pineapple confidential note";

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        clock.reset();
    }

    @Test
    void aFullRunLogsNoNameAddressTextOrValue(CapturedOutput output) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person(NAME, Role.OWNER);
        w.confirmedEmail(m, ADDRESS);
        push.answer(SendResult.temporary(DeliveryReason.TIMEOUT), SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED));
        email.failWith(new IllegalStateException("smtp said no to " + ADDRESS));
        SocietyContext.runAs(w.society, () -> tx.execute(s -> {
            notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("log:1").recipients(RecipientRule.persons(m.getId()))
                    .source(Source.of(SourceKinds.BILL, UUID.randomUUID())).value("flat", Value.text(FLAT))
                    .value("amount", Value.money(new BigDecimal("98765.43"))).value("when", Value.omit()).value("month", Value.omit())
                    .value("note", Value.multiLineText(NOTE + "\u202E")).value("kind", Value.omit()).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.BROKEN).key("log:2").recipients(RecipientRule.persons(m.getId()))
                    .build());
            return null;
        }));
        nts.process(w.society);
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        var me = w.as(m);
        w.api.get(me, "/api/v1/me/inbox-items");
        w.api.post(me, "/api/v1/me/inbox-items/read-all", "");

        assertThat(nts.delivery(m.getId(), com.hsp.notification.api.Channel.PUSH).get("reason")).isEqualTo("DEVICE_NOT_REGISTERED");
        String log = output.getAll();
        assertThat(log).contains("TEST_BROKEN").contains("the Value of note had characters that were removed");
        assertThat(log).doesNotContain(NAME, ADDRESS, "xavier.logsworth", FLAT, "Pineapple", "98,765.43", "98765.43", "Notice for");
    }
}
