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
        for (String command : new String[] {"change-email", "renew-invite", "mail-check", "migrate", "free-number"}) { // F-025 AC-10.2, 10.3, 10.5; B-030; B-089
            assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local", command})).isEqualTo(command);
        }
    }

    @Test
    void aNormalStartHasNoCommand() {
        assertThat(HspApplication.commandOf(new String[] {})).isNull();
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local"})).isNull();
        assertThat(HspApplication.commandOf(new String[] {"--spring.profiles.active=local", "unknown"})).isNull();
    }
}
