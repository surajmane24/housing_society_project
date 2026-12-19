package com.hsp.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** O-S1, AC-1.10, BR-15: the same data file as the TypeScript test of {@code safeText}. */
class TextRulesTest {

    private static final JsonNode DATA = read();

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/safe-text.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read the shared text test data", e);
        }
    }

    static Stream<Arguments> safe() {
        return DATA.get("safe").valueStream().map(n -> Arguments.of(n.get("input").asString(), n.get("note").asString()));
    }

    static Stream<Arguments> unsafe() {
        return DATA.get("unsafe").valueStream().map(n -> Arguments.of(n.get("input").asString(), n.get("note").asString()));
    }

    static Stream<String> startsYes() {
        return DATA.get("startsWithLetterOrDigit").get("yes").valueStream().map(JsonNode::asString);
    }

    static Stream<String> startsNo() {
        return DATA.get("startsWithLetterOrDigit").get("no").valueStream().map(JsonNode::asString);
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("safe")
    void safeTextIsAccepted(String input, String note) {
        assertThat(TextRules.isSafe(input)).as(note).isTrue();
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("unsafe")
    void unsafeTextIsRefused(String input, String note) {
        assertThat(TextRules.isSafe(input)).as(note).isFalse();
    }

    static Stream<String> lineBreaksSafe() {
        return DATA.get("allowLineBreaks").get("safe").valueStream().map(JsonNode::asString);
    }

    static Stream<String> lineBreaksUnsafe() {
        return DATA.get("allowLineBreaks").get("unsafe").valueStream().map(JsonNode::asString);
    }

    @ParameterizedTest
    @MethodSource("lineBreaksSafe")
    void lineBreaksAreAllowedWithTheOption(String input) {
        assertThat(TextRules.isSafe(input, true)).isTrue();
        assertThat(TextRules.isSafe(input)).isEqualTo(!input.contains("\n") && !input.contains("\r"));
    }

    @ParameterizedTest
    @MethodSource("lineBreaksUnsafe")
    void everythingElseStaysRefusedWithTheOption(String input) {
        assertThat(TextRules.isSafe(input, true)).isFalse();
    }

    @ParameterizedTest
    @MethodSource("startsYes")
    void startsWithALetterOrADigit(String input) {
        assertThat(TextRules.startsWithLetterOrDigit(input)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("startsNo")
    void doesNotStartWithALetterOrADigit(String input) {
        assertThat(TextRules.startsWithLetterOrDigit(input)).isFalse();
    }

    @Test
    void nullIsSafeAndReplaceUnsafeKeepsGoodText() {
        assertThat(TextRules.isSafe(null)).isTrue();
        assertThat(TextRules.replaceUnsafe("ab\u0000c​d क्‍ष")).isEqualTo("ab?c?d क्?ष"); // the joiner exception is only for validation
        assertThat(TextRules.replaceUnsafe(null)).isNull();
    }

    private record Holder(@SafeText(startsWithLetterOrDigit = true) String name) {}

    @Test
    void theAnnotationGivesAFieldErrorWithTheTextKey() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(new Holder("Asha Patil"))).isEmpty();
            assertThat(validator.validate(new Holder(null))).isEmpty();
            assertThat(validator.validate(new Holder("  Asha"))).as("surrounding spaces are trimmed by the service").isEmpty();
            var bad = validator.validate(new Holder("Asha​Patil"));
            assertThat(bad).hasSize(1);
            assertThat(bad.iterator().next().getMessageTemplate()).isEqualTo("{validation.text}");
            assertThat(validator.validate(new Holder("=cmd"))).hasSize(1);
        }
    }
}
