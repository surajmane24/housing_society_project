package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.config.ChannelSetup;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import com.hsp.notification.delivery.ChannelSenders;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC-19.2: the start-up line names every Channel and its state; a missing sender is "off", never an error. */
class ChannelSetupTest {

    @Test
    void lineNamesEveryChannel() {
        RecordingSender mail = new RecordingSender(Channel.EMAIL);
        assertThat(setup(List.of(mail)).line()).isEqualTo("Notification channels: in-app on, e-mail on, push off");
        mail.setUp(false);
        assertThat(setup(List.of(mail)).line()).isEqualTo("Notification channels: in-app on, e-mail off, push off");
        assertThat(setup(List.of()).line()).isEqualTo("Notification channels: in-app on, e-mail off, push off");
    }

    /** F-025 AC-2.9: the four daily limits (B-091: one more), no address and no host. */
    @Test
    void limitsLineShowsTheFourLimits() {
        assertThat(setup(List.of()).limitsLine()).isEqualTo("E-mails per day at most: login codes 1000, other account mails 160, messages to a former address 40, all other mails 2000");
        assertThat(new ChannelSetup(new ChannelSenders(List.of()), new NotificationEmailProperties(true, "no-reply@example.in", new Limits(5, 6, 3, 7, null, null, null, null, null, null))).limitsLine())
                .isEqualTo("E-mails per day at most: login codes 5, other account mails 6, messages to a former address 3, all other mails 7");
    }

    private static ChannelSetup setup(List<ChannelSender> senders) {
        return new ChannelSetup(new ChannelSenders(senders), new NotificationEmailProperties(true, "", null));
    }
}
