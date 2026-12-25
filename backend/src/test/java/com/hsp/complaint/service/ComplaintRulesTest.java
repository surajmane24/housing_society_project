package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.service.ComplaintRules.Text;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Design 3.3 (AC-2.4, AC-2.5, AC-8.3, BR-7, BR-9). */
class ComplaintRulesTest {

    private static final String EMOJI = "\uD83D\uDE00";
    private static final UUID FLAT = UUID.randomUUID();
    private static final String TITLE = "Water leaking";
    private static final String TEXT = "It drips since morning.";

    private static List<String> errors(String category, String about, UUID flat, String place, String title, String description) {
        return ComplaintRules.validate(ComplaintRules.clean(category, about, flat, place, title, description)).stream().map(v -> v.field() + " " + v.messageKey()).toList();
    }

    @Test
    void aValidFormOfEachKind() {
        assertThat(errors("LIFT", "FLAT", FLAT, null, TITLE, TEXT)).isEmpty();
        assertThat(errors("LIFT", "FLAT", FLAT, " \u00a0 ", TITLE, TEXT)).as("a place of spaces is no place").isEmpty();
        assertThat(errors("LIFT", "COMMON_AREA", null, "B wing lift, 3rd floor", TITLE, TEXT)).isEmpty();
        assertThat(errors("LIFT", "COMMON_AREA", null, null, TITLE, TEXT)).isEmpty();
    }

    @Test
    void allErrorsAtOnce() {
        assertThat(errors(null, null, null, "x".repeat(81), " ", null)).containsExactly("category validation.required", "about validation.required", "place validation.size",
                "title validation.required", "description validation.required");
        assertThat(errors("BILLS", "FLAT", null, null, "ab", "short")).containsExactly("category validation.invalid", "flatId validation.complaint.flat", "title validation.size",
                "description validation.size");
        assertThat(errors("lift", "GARDEN", null, null, TITLE, TEXT)).as("the names as they are, no guessing").containsExactly("category validation.invalid", "about validation.invalid");
    }

    @Test
    void aFlatAndACommonAreaExcludeEachOther() {
        assertThat(errors("LIFT", "COMMON_AREA", FLAT, null, TITLE, TEXT)).containsExactly("flatId validation.complaint.flat");
        assertThat(errors("LIFT", "FLAT", FLAT, "Kitchen", TITLE, TEXT)).containsExactly("place validation.invalid");
    }

    @Test
    void theTextsStayAsTyped() {
        for (String typed : List.of("<script>alert(1)</script>", "<img src=x onerror=alert(1)>", "**bold** text", "[pay here](http://example.test)", "=1+1 and more")) {
            ComplaintContent c = ComplaintRules.clean("LIFT", "COMMON_AREA", null, typed, typed, typed);
            assertThat(ComplaintRules.validate(c)).as(typed).isEmpty();
            assertThat(List.of(c.place(), c.title(), c.description())).containsOnly(typed);
        }
    }

    @Test
    void spacesAtTheEndsGoAndLineBreaksAreOne() {
        ComplaintContent c = ComplaintRules.clean("LIFT", "COMMON_AREA", null, "\u2007Gate ", "\u00a0Lift stops\u202f", "\r\nFirst line\r\nsecond\rthird \u3000");
        assertThat(c).isEqualTo(new ComplaintContent(ComplaintCategory.LIFT, false, ComplaintAbout.COMMON_AREA, false, null, "Gate", "Lift stops", "First line\nsecond\nthird"));
        assertThat(c.toString()).doesNotContain("Lift stops");
    }

    @Test
    void lineBreaksOnlyInTheDescription() {
        assertThat(errors("LIFT", "COMMON_AREA", null, "Gate\n2", "Lift\nstops", "First line\nsecond line")).containsExactly("place validation.text", "title validation.text");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u0000", "\u0007", "\t", "\u200b", "\u202e", "\ufeff", "\u2028", "\ud800"})
    void controlAndFormatCharactersAreRefusedEverywhere(String bad) {
        String text = "Water" + bad + "leaking here";
        assertThat(errors("LIFT", "COMMON_AREA", null, text, text, text)).containsExactly("place validation.text", "title validation.text", "description validation.text");
        for (Text rule : Text.values()) {
            refused(rule, text, "validation.text");
        }
    }

    /** Every length of BR-7 and BR-9, written out; an emoji is one character. */
    @ParameterizedTest
    @CsvSource({"TITLE,3,120", "DESCRIPTION,10,2000", "PLACE,0,80", "COMMENT,1,1000", "RESOLUTION_NOTE,5,1000", "NOT_SOLVED_REASON,5,500", "HANDLER_REOPEN_REASON,5,200",
        "WITHDRAW_REASON,0,200", "REMOVAL_REASON,5,200", "WORK_GIVEN_TO,0,80", "RATING_TEXT,0,500"})
    void theLengthOfEveryText(Text rule, int min, int max) {
        if (min == 0) {
            assertThat(ComplaintRules.require(rule, "text", null)).isNull();
            assertThat(ComplaintRules.require(rule, "text", " \u00a0\n")).isNull();
        } else {
            refused(rule, null, "validation.required");
            refused(rule, " \u00a0\n", "validation.required");
        }
        String shortest = EMOJI.repeat(Math.max(min, 1));
        assertThat(ComplaintRules.require(rule, "text", " " + shortest + " ")).isEqualTo(shortest);
        assertThat(ComplaintRules.require(rule, "text", EMOJI.repeat(max))).hasSize(2 * max);
        if (min > 1) {
            refused(rule, " " + "x".repeat(min - 1) + "      ", "validation.size");
        }
        refused(rule, EMOJI.repeat(max + 1), "validation.size");
    }

    @Test
    void whereALineBreakIsAllowed() {
        for (Text rule : Text.values()) {
            if (List.of(Text.DESCRIPTION, Text.COMMENT, Text.RESOLUTION_NOTE, Text.RATING_TEXT).contains(rule)) {
                assertThat(ComplaintRules.require(rule, "text", "First line\r\nsecond")).isEqualTo("First line\nsecond");
            } else {
                refused(rule, "First line\r\nsecond", "validation.text");
            }
        }
    }

    private static void refused(Text rule, String raw, String key) {
        assertThatThrownBy(() -> ComplaintRules.require(rule, "text", raw)).as(rule.name()).isInstanceOfSatisfying(ValidationFailedException.class, e -> {
            FieldViolation v = e.violations().getFirst();
            assertThat(e.violations()).hasSize(1);
            assertThat(v.field()).isEqualTo("text");
            assertThat(v.messageKey()).isEqualTo(key);
            if (key.equals("validation.size")) {
                assertThat(v.params()).isNotEqualTo(Map.of());
            }
        });
    }
}
