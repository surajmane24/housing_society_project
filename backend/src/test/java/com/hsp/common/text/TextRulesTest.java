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

    private static final JsonNode DATA = read("safe-text.json");

    private static JsonNode read(String file) {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/" + file)));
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

    // ---- F-008 trap 12: the same spaces, lengths and line breaks as the apps (B-050, B-055, B-057)

    private static final JsonNode SPACES = read("text-spaces.json");

    private static Stream<Integer> codePoints(String list) {
        return SPACES.get(list).valueStream().map(n -> Integer.parseInt(n.asString().substring(2), 16));
    }

    @Test
    void everyKindOfSpaceIsRemovedAtBothEndsAndNothingElse() {
        assertThat(codePoints("spaces")).hasSize(25).allSatisfy(cp -> {
            String s = Character.toString(cp);
            assertThat(TextRules.strip(s + s + "a" + s + "b" + s)).as("U+%04X", cp).isEqualTo("a" + s + "b");
            assertThat(TextRules.strip(s)).as("U+%04X alone", cp).isEmpty();
        });
        assertThat(codePoints("notSpaces")).allSatisfy(cp -> {
            String text = Character.toString(cp) + "x" + Character.toString(cp);
            assertThat(TextRules.strip(text)).as("U+%04X", cp).isEqualTo(text);
        });
        assertThat(TextRules.strip(null)).isNull();
    }

    /** The list is complete: it is the Unicode property White_Space, no more and no less. */
    @Test
    void theListIsTheUnicodeProperty() {
        java.util.regex.Pattern whiteSpace = java.util.regex.Pattern.compile("\\p{IsWhite_Space}");
        java.util.Set<Integer> listed = codePoints("spaces").collect(java.util.stream.Collectors.toSet());
        for (int cp = 0; cp <= Character.MAX_CODE_POINT; cp++) {
            if (whiteSpace.matcher(Character.toString(cp)).matches() != listed.contains(cp)) {
                throw new AssertionError("U+%04X".formatted(cp));
            }
        }
    }

    @Test
    void stripLengthAndLinesGiveTheSharedAnswers() {
        SPACES.get("strip").forEach(n -> assertThat(TextRules.strip(n.get("input").asString())).as(n.get("note").asString()).isEqualTo(n.get("output").asString()));
        SPACES.get("length").forEach(n -> assertThat(TextRules.length(n.get("input").asString())).as(n.get("input").asString()).isEqualTo(n.get("length").asInt()));
        SPACES.get("lines").forEach(n -> assertThat(TextRules.lines(n.get("input").asString())).as(n.get("input").asString()).isEqualTo(n.get("output").asString()));
        assertThat(TextRules.lines(null)).isNull();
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
