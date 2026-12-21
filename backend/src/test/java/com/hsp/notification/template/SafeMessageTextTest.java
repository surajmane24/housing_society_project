package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.text.TextRules;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AC-3.1, AC-3.2, AC-3.6 (O-S2): every case of the shared {@code safe-text.json} is neutralised to safe text, never refused. */
class SafeMessageTextTest {

    private static final JsonNode DATA = read();

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/safe-text.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read the shared text test data", e);
        }
    }

    static Stream<String> everyCase() {
        return Stream.of(DATA.get("safe").valueStream().map(n -> n.get("input").asString()),
                DATA.get("unsafe").valueStream().map(n -> n.get("input").asString()),
                DATA.get("allowLineBreaks").get("safe").valueStream().map(JsonNode::asString),
                DATA.get("allowLineBreaks").get("unsafe").valueStream().map(JsonNode::asString)).flatMap(s -> s);
    }

    static Stream<String> safeCases() {
        return DATA.get("safe").valueStream().map(n -> n.get("input").asString());
    }

    @ParameterizedTest
    @MethodSource("everyCase")
    void theResultIsAlwaysSafeText(String input) {
        assertThat(TextRules.isSafe(SafeMessageText.clean(input, false).text())).isTrue();
        assertThat(TextRules.isSafe(SafeMessageText.clean(input, true).text(), true)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("safeCases")
    void safeTextStaysAsItIs(String input) {
        SafeMessageText.Cleaned c = SafeMessageText.clean(input, false);
        assertThat(c.text()).isEqualTo(input);
        assertThat(c.changed()).isFalse();
    }

    @Test
    void lineBreaksOnlyInMultiLineBodies() {
        assertThat(SafeMessageText.clean("one\r\ntwo\rthree\nfour", true).text()).isEqualTo("one\ntwo\nthree\nfour");
        SafeMessageText.Cleaned oneLine = SafeMessageText.clean("one\ntwo", false);
        assertThat(oneLine.text()).isEqualTo("one two");
        assertThat(oneLine.changed()).isTrue();
        assertThat(SafeMessageText.oneLine("Subject\r\nBcc: x@example.com")).doesNotContain("\n", "\r");
    }

    @Test
    void controlAndFormatCharactersAreRemovedTheDevanagariJoinerStays() {
        SafeMessageText.Cleaned c = SafeMessageText.clean("A\u0000B\u202EC\u200BD", false);
        assertThat(c.text()).isEqualTo("ABCD");
        assertThat(c.changed()).isTrue();
        assertThat(SafeMessageText.clean("क्\u200Dष", false).text()).isEqualTo("क्\u200Dष");
        assertThat(SafeMessageText.clean("a\u200Db", false).text()).isEqualTo("ab");
        assertThat(SafeMessageText.clean(null, false).text()).isEmpty();
    }
}
