package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** B-061: the operator of a Linux server reads one line when the memory setting of the README is missing. */
class MallocArenaCheckTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "0", "-1", "3", "96", "two", "99999999999"})
    void aStrictLinuxServerIsWarnedInOneLine(String value) {
        assertThat(MallocArenaCheck.warning(true, "Linux", value)).hasValueSatisfying(line -> assertThat(line)
                .contains("MALLOC_ARENA_MAX=2", "README").doesNotContain("\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", " 2 "})
    void theSettingOfTheReadmeIsSilent(String value) {
        assertThat(MallocArenaCheck.warning(true, "Linux", value)).isEmpty();
    }

    @Test
    void localProfilesAndOtherSystemsAreSilent() {
        assertThat(MallocArenaCheck.warning(false, "Linux", null)).isEmpty();
        assertThat(MallocArenaCheck.warning(true, "Windows 11", null)).isEmpty();
        assertThat(MallocArenaCheck.warning(true, "Mac OS X", null)).isEmpty();
        assertThat(MallocArenaCheck.warning(true, null, null)).isEmpty();
    }
}
