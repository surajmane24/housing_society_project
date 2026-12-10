package com.hsp.common.contact;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AC-1.3, BR-4: the same data file as the TypeScript test of {@code normalizeMobile}. */
class MobileNumberTest {

    private static final JsonNode DATA = read();

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(
                    Files.readString(Path.of("../packages/shared/test-fixtures/mobile-numbers.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read the shared mobile number test data", e);
        }
    }

    static Stream<Arguments> valid() {
        return DATA.get("valid").valueStream()
                .map(n -> Arguments.of(n.get("input").asString(), n.get("e164").asString(), n.get("masked").asString()));
    }

    static List<String> invalid() {
        return DATA.get("invalid").valueStream().map(JsonNode::asString).toList();
    }

    @ParameterizedTest
    @MethodSource("valid")
    void validNotationsGiveOneFormat(String input, String e164, String masked) {
        MobileNumber number = MobileNumber.parse(input).orElseThrow();
        assertThat(number.e164()).isEqualTo(e164);
        assertThat(number.masked()).isEqualTo(masked);
        assertThat(number.toString()).isEqualTo(masked).doesNotContain(e164.substring(3, 9));
    }

    @ParameterizedTest
    @MethodSource("invalid")
    void invalidInputIsRefused(String input) {
        assertThat(MobileNumber.parse(input)).isEmpty();
        assertThat(new ValidMobileValidator().isValid(input, null)).isFalse();
    }

    @Test
    void nullIsNotAMobileNumberButPassesTheConstraint() {
        assertThat(MobileNumber.parse(null)).isEmpty();
        assertThat(new ValidMobileValidator().isValid(null, null)).isTrue();
    }

    @Test
    void sameNumberInTwoNotationsIsEqual() {
        assertThat(MobileNumber.of("9876543210")).isEqualTo(MobileNumber.of("+91 98765 43210"))
                .hasSameHashCodeAs(MobileNumber.of("09876543210"));
        assertThat(MobileNumber.of("9876543210").lastFour()).isEqualTo("3210");
    }

    @Test
    void storedNumbersCanBeMaskedWithoutParsing() {
        assertThat(MobileNumber.maskedOf("+919876543210")).isEqualTo("+91 ******3210");
        assertThat(MobileNumber.maskedOf(null)).isEqualTo("******");
    }
}
