package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.ProductionLikeConfig;
import com.hsp.notification.api.Channel;
import com.hsp.notification.config.ChannelSetup;
import com.hsp.notification.delivery.ChannelSenders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * AC-19.2 with the real production profile: with no mail server and no switch the server still starts, the start-up line says e-mail is
 * off (no host, no address, no secret), and the Channel has no usable sender, so its Deliveries are {@code SKIPPED NOT_SET_UP}.
 */
@ProductionLikeConfig
class NotificationChannelsStartIT extends AbstractIntegrationTest {

    @Autowired ChannelSetup setup;
    @Autowired ChannelSenders senders;

    @Test
    void serverStartsWithEmailOffAndSaysSo() {
        assertThat(setup.line()).startsWith("Notification channels: in-app on, e-mail off: switched off");
        assertThat(senders.of(Channel.EMAIL)).isEmpty();
    }
}
