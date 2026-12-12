package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The operator command is the first word that is not an option, also when the Maven plugin adds the profile before it. */
class HspApplicationCommandTest {

    @Test
    void recognisesTheCommandAfterOptions() {
        assertThat(HspApplication.commandOf(new String[] {"setup"})).isEqualTo("setup");
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local", "setup"})).isEqualTo("setup");
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local", "change-mobile", "--x=y"})).isEqualTo("change-mobile");
    }

    @Test
    void aNormalStartHasNoCommand() {
        assertThat(HspApplication.commandOf(new String[] {})).isNull();
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local"})).isNull();
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local", "unknown"})).isNull();
    }
}
