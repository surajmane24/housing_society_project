package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** AC-19.3, design 7.3: staging and production do not start with the recording push stand-in; local, test and dev may. */
class PushChannelGuardTest {

    @Test
    void recordingIsRefusedOnlyInStrictProfiles() {
        assertThat(PushChannelGuard.problem("recording", true)).contains("recording");
        assertThat(PushChannelGuard.problem(" RECORDING ", true)).isNotNull();
        assertThat(PushChannelGuard.problem("recording", false)).isNull();
        assertThat(PushChannelGuard.problem("providers", true)).isNull();
        assertThat(PushChannelGuard.problem(null, true)).isNull();
    }

    @Test
    void theStartStopsInProductionWithRecording() {
        MockEnvironment prod = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording");
        prod.setActiveProfiles("prod");
        assertThatThrownBy(() -> new PushChannelGuard(prod).afterSingletonsInstantiated()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hsp.notification.push.mode=recording");
        MockEnvironment dev = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording");
        dev.setActiveProfiles("dev");
        new PushChannelGuard(dev).afterSingletonsInstantiated();
        MockEnvironment command = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording").withProperty("hsp.command", "x");
        command.setActiveProfiles("prod");
        new PushChannelGuard(command).afterSingletonsInstantiated();
    }
}
