package com.hsp.notification.config;

import com.hsp.notification.api.Channel;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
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
    private final NotificationEmailProperties email;

    public ChannelSetup(ChannelSenders senders, NotificationEmailProperties email) {
        this.senders = senders;
        this.email = email;
    }

    @Override
    public void afterSingletonsInstantiated() {
        log.info(line());
        log.info(limitsLine());
    }

    /** {@code Notification channels: in-app on, e-mail on, push off}. */
    public String line() {
        return "Notification channels: in-app on, e-mail " + senders.statusOf(Channel.EMAIL) + ", push " + senders.statusOf(Channel.PUSH);
    }

    /** F-025 AC-2.9: {@code E-mails per day at most: login codes 1000, other account mails 160, messages to a former address 40, all other mails 2000}; the sum must fit the provider's plan. */
    public String limitsLine() {
        Limits limits = email.limits();
        return "E-mails per day at most: login codes " + limits.loginPerDay() + ", other account mails " + limits.accountPerDay()
                + ", messages to a former address " + limits.changedPerDay() + ", all other mails " + limits.otherPerDay();
    }
}
