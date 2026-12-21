package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** AC-19.3, design 7.3: staging and production do not start with the recording push stand-in or without quiet hours; local, test, dev may. */
class PushChannelGuardTest {

    @Test
    void recordingAndNoQuietHoursAreRefusedOnlyInStrictProfiles() {
        assertThat(PushChannelGuard.problems("recording", "true", true)).singleElement().asString().contains("recording");
        assertThat(PushChannelGuard.problems(" RECORDING ", null, true)).hasSize(1);
        assertThat(PushChannelGuard.problems("providers", " FALSE", true)).singleElement().asString().contains("quiet-hours-enabled");
        assertThat(PushChannelGuard.problems("recording", "false", false)).isEmpty();
        assertThat(PushChannelGuard.problems("providers", "true", true)).isEmpty();
        assertThat(PushChannelGuard.problems(null, null, true)).isEmpty();
    }

    @Test
    void theStartStopsInProductionWithRecording() {
        MockEnvironment prod = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording");
        prod.setActiveProfiles("prod");
        assertThatThrownBy(() -> new PushChannelGuard(prod).afterSingletonsInstantiated()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hsp.notification.push.mode=recording");
        MockEnvironment noQuiet = new MockEnvironment().withProperty("hsp.notification.push.quiet-hours-enabled", "false");
        noQuiet.setActiveProfiles("staging");
        assertThatThrownBy(() -> new PushChannelGuard(noQuiet).afterSingletonsInstantiated()).hasMessageContaining("quiet-hours-enabled");
        MockEnvironment dev = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording");
        dev.setActiveProfiles("dev");
        new PushChannelGuard(dev).afterSingletonsInstantiated();
        MockEnvironment command = new MockEnvironment().withProperty("hsp.notification.push.mode", "recording").withProperty("hsp.command", "x");
        command.setActiveProfiles("prod");
        new PushChannelGuard(command).afterSingletonsInstantiated();
    }
}
