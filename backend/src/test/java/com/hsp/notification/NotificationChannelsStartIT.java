package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.config.StartupNotice;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.ProductionLikeConfig;
import com.hsp.notification.api.Channel;
import com.hsp.notification.config.ChannelSetup;
import com.hsp.notification.delivery.ChannelSenders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * AC-19.2 with the real production profile. Since F-025 (AC-13.1) a strict server needs its mail settings to start, so e-mail is on; the start-up
 * line holds no host, no address and no secret. The state "off" is tested on the parts ({@code EmailSenderTest}).
 */
@ProductionLikeConfig
@ExtendWith(OutputCaptureExtension.class)
class NotificationChannelsStartIT extends AbstractIntegrationTest {

    @Autowired ChannelSetup setup;
    @Autowired ChannelSenders senders;
    @Autowired StartupNotice notice;

    @Test
    void serverStartsWithEmailOnAndSaysSo() {
        assertThat(setup.line()).startsWith("Notification channels: in-app on, e-mail on, push").doesNotContain("example");
        assertThat(senders.of(Channel.EMAIL)).isPresent();
    }

    /** F-025 AC-13.6. */
    @Test
    void theStrictStartNamesTheListInTheReadme(CapturedOutput output) {
        notice.afterTheStart();
        assertThat(output.getAll()).contains("The start-up check looks at settings only. Before other people can reach this server, the list "
                + "'Before any server' in the README must be done.");
    }
}
