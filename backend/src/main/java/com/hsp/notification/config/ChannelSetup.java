package com.hsp.notification.config;

import com.hsp.notification.api.Channel;
import com.hsp.notification.delivery.ChannelSenders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * AC-19.2: one start-up line says which Channels are on. A Channel that is not set up never stops the start; its Deliveries are
 * {@code SKIPPED NOT_SET_UP}. The line holds no address, host or secret.
 */
@Component
public class ChannelSetup implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(ChannelSetup.class);

    private final ChannelSenders senders;

    public ChannelSetup(ChannelSenders senders) {
        this.senders = senders;
    }

    @Override
    public void afterSingletonsInstantiated() {
        log.info(line());
    }

    /** {@code Notification channels: in-app on, e-mail on, push off}. */
    public String line() {
        return "Notification channels: in-app on, e-mail " + senders.statusOf(Channel.EMAIL) + ", push " + senders.statusOf(Channel.PUSH);
    }
}
