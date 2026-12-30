package com.hsp.notification.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * Slice E, T-E0b, M-1 (Manager ruling B4 a): the server refuses to start when the lease is not more than twice the send wait, or the
 * send wait is not above zero (else {@code DeliveryWorker.startBy} lets no call start). The message names both settings.
 */
class NotificationPropertiesTest {

    private static NotificationProperties of(Duration lease, Duration sendWait) {
        return new NotificationProperties(null, null, null, lease, null, sendWait, null, null);
    }

    @Test
    void theDefaultsAndAComfortableLeaseStart() {
        NotificationProperties p = of(null, null);
        assertThat(p.lease()).isEqualTo(Duration.ofMinutes(2));
        assertThat(p.sendWait()).isEqualTo(Duration.ofSeconds(30));
        assertThat(of(Duration.ofSeconds(6), Duration.ofSeconds(2)).lease()).isEqualTo(Duration.ofSeconds(6));
        assertThat(of(Duration.ofMillis(2001), Duration.ofSeconds(1)).lease()).isEqualTo(Duration.ofMillis(2001));
    }

    @Test
    void aLeaseOfAtMostTwiceTheSendWaitIsRefusedNamingBothSettings() {
        for (Duration lease : new Duration[] {Duration.ofMinutes(1), Duration.ofSeconds(30), Duration.ofSeconds(1)}) {
            assertThatThrownBy(() -> of(lease, Duration.ofSeconds(30))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("hsp.notification.lease").hasMessageContaining("hsp.notification.send-wait");
        }
    }

    @Test
    void aSendWaitOfZeroOrLessIsRefused() {
        for (Duration wait : new Duration[] {Duration.ZERO, Duration.ofSeconds(-5)}) {
            assertThatThrownBy(() -> of(Duration.ofMinutes(2), wait)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("hsp.notification.send-wait").hasMessageContaining("hsp.notification.lease");
        }
    }

    /** As Spring binds it at start (any profile): the bind fails, so the application context does not start. */
    @Test
    void bindingTheBadSettingsFails() {
        var source = new MapConfigurationPropertySource(java.util.Map.of("hsp.notification.lease", "1m", "hsp.notification.send-wait", "30s"));
        assertThatThrownBy(() -> new Binder(source).bind("hsp.notification", NotificationProperties.class)).isInstanceOf(BindException.class)
                .rootCause().hasMessageContaining("must be more than twice");
    }
}
