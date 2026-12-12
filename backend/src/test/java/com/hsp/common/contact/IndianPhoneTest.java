package com.hsp.common.contact;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** F-003 design 3.1: the phone of the society (mobile or landline) and the list of states. */
class IndianPhoneTest {

    @ParameterizedTest
    @ValueSource(strings = {"9876543210", "+91 98765 43210", "09876543210", "919876543210", "98765-43210", "(022) 2345 6789", "022 2345 6789",
            "+91-22-23456789", "02023456789"})
    void acceptsMobileAndLandlineInEveryNotation(String input) {
        assertThat(IndianPhone.normalise(input)).hasValueSatisfying(v -> assertThat(v).matches("\\+91[1-9][0-9]{9}"));
    }

    @Test
    void storesOneForm() {
        assertThat(IndianPhone.normalise("022 2345 6789")).contains("+912223456789");
        assertThat(IndianPhone.normalise("+91 98765 43210")).contains("+919876543210");
        assertThat(IndianPhone.normalise("919876543210")).contains("+919876543210");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "12345", "0123456789", "98765432101", "+1 9876543210", "abcdefghij", "98765 4321x", "+91 +91 9876543210"})
    void refusesEverythingElse(String input) {
        assertThat(IndianPhone.normalise(input)).isEmpty();
    }

    @Test
    void nullIsRefused() {
        assertThat(IndianPhone.normalise(null)).isEmpty();
    }

    /** The enum, the database check of V9 and the TypeScript list must be the same 36 codes. */
    @Test
    void theStatesAreTheThirtySixCodesOfTheMigration() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V9__society_profile.sql"));
        Matcher m = Pattern.compile("state_code IN \\(([^)]*)\\)", Pattern.DOTALL).matcher(sql);
        assertThat(m.find()).isTrue();
        Set<String> inSql = Arrays.stream(m.group(1).split("[,\\s]+")).map(s -> s.replace("'", "")).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
        Set<String> inEnum = Arrays.stream(IndianState.values()).map(Enum::name).collect(Collectors.toSet());
        assertThat(inEnum).hasSize(36).isEqualTo(inSql);
        assertThat(IndianState.isCode("MH")).isTrue();
        assertThat(IndianState.isCode("mh")).isFalse();
        assertThat(IndianState.isCode(null)).isFalse();
    }
}
