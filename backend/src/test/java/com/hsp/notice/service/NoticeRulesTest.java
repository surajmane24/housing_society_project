package com.hsp.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.notice.entity.NoticeCategory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-008 AC-2.3, 2.4, 6.4, 7.2 at their limits: the same cases and the same answers as {@code notices.test.ts}. */
class NoticeRulesTest {

    private static final JsonNode DATA = read();
    private static final LocalDate TODAY = LocalDate.parse(DATA.get("today").asString());

    private static JsonNode read() {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/notice-rules.json")));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Stream<Arguments> of(String list) {
        return DATA.get(list).valueStream().map(n -> Arguments.of(n.has("field") ? n.get("field").asString() : list,
                n.get("value").asString().repeat(n.has("repeat") ? n.get("repeat").asInt() : 1), n.get("key").isNull() ? null : n.get("key").asString(), n.get("note").asString()));
    }

    static Stream<Arguments> cases() {
        return of("cases");
    }

    static Stream<Arguments> reasons() {
        return of("reasons");
    }

    static Stream<Arguments> searches() {
        return of("searches");
    }

    private static List<String> problems(NoticeContent c, boolean checkDay) {
        return NoticeRules.validate(c, TODAY, checkDay).stream().map(v -> v.field() + ":" + v.messageKey()).toList();
    }

    @ParameterizedTest(name = "{0}: {3}")
    @MethodSource("cases")
    void theFormAnswersAsTheApps(String field, String value, String key, String note) {
        Map<String, String> f = new HashMap<>(Map.of("title", "Water supply", "category", "GENERAL", "text", "No water", "showUntil", ""));
        f.put(field, value);
        NoticeContent c = NoticeRules.clean(f.get("title"), f.get("category"), f.get("text"), f.get("showUntil").isEmpty() ? null : LocalDate.parse(f.get("showUntil")));
        assertThat(problems(c, true)).as(note).isEqualTo(key == null ? List.of() : List.of(field + ":" + key));
    }

    private static void same(Consumer<String> rule, String field, String value, String key, String note) {
        if (key == null) {
            assertThatCode(() -> rule.accept(value)).as(note).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> rule.accept(value)).as(note).isInstanceOfSatisfying(HspException.class,
                    e -> assertThat(e.violations()).extracting(FieldViolation::field, FieldViolation::messageKey).containsExactly(org.assertj.core.groups.Tuple.tuple(field, key)));
        }
    }

    @ParameterizedTest(name = "{3}")
    @MethodSource("reasons")
    void theReasonAnswersAsTheApps(String list, String value, String key, String note) {
        same(NoticeRules::requireReason, "reason", value, key, note);
    }

    @ParameterizedTest(name = "{3}")
    @MethodSource("searches")
    void theSearchAnswersAsTheApps(String list, String value, String key, String note) {
        same(NoticeRules::requireSearch, "q", value, key, note);
    }

    @Test
    void everyErrorAtOnce() {
        assertThat(problems(NoticeRules.clean(null, null, null, null), true)).containsExactlyInAnyOrder("title:validation.required", "category:validation.required", "text:validation.required");
        assertThat(problems(NoticeRules.clean("ab", "FOOD", "a\tb", TODAY.minusDays(1)), true)).containsExactlyInAnyOrder("title:validation.size", "category:validation.invalid",
                "text:validation.text", "showUntil:validation.dateRange");
    }

    /** AC-2.4: only the spaces at the ends and the kind of the line breaks change. */
    @Test
    void cleaningChangesNothingElse() {
        assertThat(NoticeRules.clean("\u00a0 <b>Lift</b>  =1+1\u3000", "NEWS", "\r\n **bold**\r\n\rnext\u00a0line  \n", TODAY))
                .isEqualTo(new NoticeContent("<b>Lift</b>  =1+1", NoticeCategory.NEWS, false, "**bold**\n\nnext\u00a0line", TODAY));
        assertThat(NoticeRules.requireReason("\u2003Wrong date\u00a0")).isEqualTo("Wrong date");
        assertThat(NoticeRules.requireSearch("\u00a0100% \u3000")).isEqualTo("100%");
        assertThat(NoticeRules.requireSearch(null)).isNull();
        assertThat(NoticeRules.requireSearch("\u00a0")).isNull();
    }

    /** R-9: an old last day that nobody touched is no error. */
    @Test
    void anOldDayIsOnlyCheckedWhenAsked() {
        NoticeContent c = NoticeRules.clean("Lift", "GENERAL", "text", TODAY.minusDays(1));
        assertThat(problems(c, false)).isEmpty();
        assertThat(problems(c, true)).containsExactly("showUntil:validation.dateRange");
        assertThat(NoticeRules.validate(c, TODAY, true).get(0).params()).isEqualTo(Map.of("min", "2026-12-24", "max", "2027-12-24"));
    }

    @Test
    void theContentNeverPrintsItself() {
        assertThat(NoticeRules.clean("Secret", "NEWS", "Secret", null).toString()).doesNotContain("Secret");
    }
}
