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

/** F-025 AC-6.7, 11.5, 14.4: the same data file as the TypeScript test of {@code parseEmail}. */
class EmailAddressTest {

    private static final JsonNode DATA = read();

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/email-addresses.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read the shared e-mail address test data", e);
        }
    }

    static Stream<Arguments> valid() {
        return DATA.get("valid").valueStream()
                .map(n -> Arguments.of(n.get("input").asString(), n.get("normalised").asString(), n.get("masked").asString()));
    }

    static List<String> invalid() {
        return DATA.get("invalid").valueStream().map(JsonNode::asString).toList();
    }

    @ParameterizedTest
    @MethodSource("valid")
    void aValidAddressIsKeptAsTypedAndComparedInLowerCase(String input, String normalised, String masked) {
        EmailAddress address = EmailAddress.parse(input).orElseThrow();
        assertThat(address.value()).isEqualTo(input.trim());
        assertThat(address.normalised()).isEqualTo(normalised);
        assertThat(address.hashKey()).isEqualTo("email:" + normalised);
        assertThat(address.masked()).isEqualTo(masked);
        assertThat(address.toString()).isEqualTo(masked);
        assertThat(new ValidEmailValidator().isValid(input, null)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("invalid")
    void anythingElseIsRefused(String input) {
        assertThat(EmailAddress.parse(input)).isEmpty();
        // empty and spaces only pass the constraint: whether a value is required is another rule
        assertThat(new ValidEmailValidator().isValid(input, null)).isEqualTo(input.isBlank());
    }

    @Test
    void nothingButCaseAndSpacesIsTreatedAsEqual() {
        assertThat(EmailAddress.of(" Asha.P@Example.in ")).isEqualTo(EmailAddress.of("asha.p@example.IN"))
                .hasSameHashCodeAs(EmailAddress.of("asha.p@example.in"));
        assertThat(EmailAddress.of("asha.p@example.in")).isNotEqualTo(EmailAddress.of("ashap@example.in"))
                .isNotEqualTo(EmailAddress.of("asha.p+1@example.in"));
        assertThat(EmailAddress.hashKey(" Asha.P@Example.in")).isEqualTo(EmailAddress.of("asha.p@example.in").hashKey());
    }

    @Test
    void nullAndBlank() {
        assertThat(EmailAddress.parse(null)).isEmpty();
        assertThat(EmailAddress.normalise(null)).isNull();
        assertThat(new ValidEmailValidator().isValid(null, null)).isTrue();
        assertThat(new ValidEmailValidator().isValid("\t", null)).isFalse();
    }

    /** Moved from EmailSenderTest.maskedAddress, unchanged: also a stored text that breaks the format rule is masked. */
    @Test
    void maskOfAStoredText() {
        assertThat(EmailAddress.mask("asha@gmail.com")).isEqualTo("a***@gmail.com");
        assertThat(EmailAddress.mask("x")).isEqualTo("***");
        assertThat(EmailAddress.mask(null)).isEqualTo("***");
        assertThat(EmailAddress.mask("\u0906\u0936\u093E@example.com")).endsWith("***@example.com").doesNotContain("\u0936");
    }
}
