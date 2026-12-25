package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

/** B-066, F-009 AC-1.9 to AC-1.11: a strict Linux server refuses to start without the memory setting of the README; everything else starts. */
class MallocArenaCheckTest {

    private static MockEnvironment profile(String... active) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(active);
        return env;
    }

    private static void start(MockEnvironment env, String os, String value) {
        new MallocArenaCheck(env, os, value).afterPropertiesSet();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "0", "-1", "3", "8", "96", "abc", "two", "2.0", "99999999999"})
    void aStrictLinuxServerDoesNotStart(String value) {
        for (MockEnvironment env : new MockEnvironment[] {profile("prod"), profile("staging"), profile()}) {
            assertThatThrownBy(() -> start(env, "Linux", value)).isInstanceOf(IllegalStateException.class).hasMessage(
                    "The server does not start: the environment variable MALLOC_ARENA_MAX must be 1 or 2 (recommended 2). See README, \"File storage\".");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", " 2 "})
    void withTheSettingOfTheReadmeItStarts(String value) {
        start(profile("prod"), "Linux", value);
        start(profile("staging"), "Linux", value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "dev"})
    void theProfilesOfDevelopersStart(String profile) {
        start(profile(profile), "Linux", null);
        start(profile(profile), "Linux", "8");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Windows 11", "Mac OS X"})
    void otherSystemsStart(String os) {
        start(profile("prod"), os, null);
        start(profile("prod"), os, "8");
    }

    @Test
    void anUnknownSystemStarts() {
        assertThat(MallocArenaCheck.problem(true, null, null, false)).isEmpty();
    }

    /** Trap 4: "setup" on a new server must work before anybody thought about memory. */
    @ParameterizedTest
    @CsvSource({"setup,", "setup,8", "change-mobile,", "change-mobile,abc"})
    void theOperatorCommandsStart(String command, String value) {
        start(profile("prod").withProperty("hsp.command", command), "Linux", value);
    }

    /** The whole application does not come up, with this message as the reason. */
    @Test
    void theApplicationContextIsNotBuilt() {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.registerBean(MallocArenaCheck.class, () -> new MallocArenaCheck(profile("prod"), "Linux", null));
            assertThatThrownBy(context::refresh).rootCause().isInstanceOf(IllegalStateException.class).hasMessageContaining("MALLOC_ARENA_MAX must be 1 or 2");
            assertThat(context.isActive()).isFalse();
        }
    }
}
