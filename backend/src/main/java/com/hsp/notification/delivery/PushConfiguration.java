package com.hsp.notification.delivery;

import com.hsp.notification.device.DeviceStore;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * The push beans by {@code hsp.notification.push.mode} (design 5.7, 8.4): {@code recording} → {@link RecordingPushSender};
 * {@code providers} → {@link FcmPushSender} and {@link ApnsPushSender}; both → {@link PushChannelSender}, the PUSH Channel. Any
 * other mode makes no PUSH Channel (its Deliveries are {@code NOT_SET_UP}); the test profile uses it for its scripted test sender.
 */
@Configuration
public class PushConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PushConfiguration.class);
    static final String MODE = "hsp.notification.push.mode";

    @Bean
    @ConditionalOnProperty(name = MODE, havingValue = PushProperties.RECORDING)
    RecordingPushSender recordingPushSender(Clock clock) {
        return new RecordingPushSender(clock);
    }

    @Bean
    @ConditionalOnProperty(name = MODE, havingValue = PushProperties.PROVIDERS, matchIfMissing = true)
    FcmPushSender fcmPushSender(PushProperties properties, JsonMapper json, Clock clock) {
        return new FcmPushSender(properties, json, clock);
    }

    @Bean
    @ConditionalOnProperty(name = MODE, havingValue = PushProperties.PROVIDERS, matchIfMissing = true)
    ApnsPushSender apnsPushSender(PushProperties properties, JsonMapper json, Clock clock) {
        return new ApnsPushSender(properties, json, clock);
    }

    @Bean
    @ConditionalOnExpression("'${" + MODE + ":providers}' == 'recording' or '${" + MODE + ":providers}' == 'providers'")
    PushChannelSender pushChannelSender(DeviceStore devices, List<PushSender> senders, PlatformTransactionManager transactions, Clock clock,
            PushProperties properties) {
        PushChannelSender channel = new PushChannelSender(devices, senders, transactions, clock, properties);
        log.info("Push channel: {}", channel.setUpLabel());
        return channel;
    }
}
