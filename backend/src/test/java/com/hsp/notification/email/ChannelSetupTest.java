package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.Channel;
import com.hsp.notification.config.ChannelSetup;
import com.hsp.notification.delivery.ChannelSenders;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC-19.2: the start-up line names every Channel and its state; a missing sender is "off", never an error. */
class ChannelSetupTest {

    @Test
    void lineNamesEveryChannel() {
        RecordingSender mail = new RecordingSender(Channel.EMAIL);
        assertThat(new ChannelSetup(new ChannelSenders(List.of(mail))).line()).isEqualTo("Notification channels: in-app on, e-mail on, push off");
        mail.setUp(false);
        assertThat(new ChannelSetup(new ChannelSenders(List.of(mail))).line()).isEqualTo("Notification channels: in-app on, e-mail off, push off");
        assertThat(new ChannelSetup(new ChannelSenders(List.of())).line()).isEqualTo("Notification channels: in-app on, e-mail off, push off");
    }
}
