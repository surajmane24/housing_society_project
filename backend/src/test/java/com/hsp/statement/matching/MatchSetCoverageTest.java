package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** F-012.1 AC-12.1, AC-12.3: the set is large enough and holds every kind the requirements name, and every sign and state of the matching. */
class MatchSetCoverageTest {

    @Test
    void holdsTwoHundredDifferentLines() {
        assertThat(MatchSet.cases()).hasSizeGreaterThanOrEqualTo(200);
        assertThat(MatchSet.cases().stream().map(c -> c.path("id").asInt())).doesNotHaveDuplicates();
        long different = MatchSet.cases().stream().map(c -> c.path("society").asString() + c.path("text").asString().replaceAll("63370000[0-9]{4}", "") + c.path("amount").asString() + c.path("date").asString()).distinct().count();
        assertThat(different).isGreaterThanOrEqualTo(200);
    }

    @Test
    void holdsEveryKindOfTheRequirements() {
        Map<String, Long> kinds = MatchSet.cases().stream().flatMap(c -> MatchSet.list(c.path("kinds")).stream()).map(JsonNode::asString).collect(Collectors.groupingBy(k -> k, Collectors.counting()));
        assertThat(kinds).containsKeys("LABEL_DASH", "LABEL_NO_DASH", "BILL", "SAME_NUMBER_TWO_WINGS", "DIGITS_IN_REFERENCE", "DIGITS_IN_PHONE", "RELATIVE", "ONE_PAYER_TWO_FLATS", "PART", "OVER", "TYPED_BEFORE",
                "EQUAL_LINES", "CHEQUE", "CASH", "INTEREST", "GATEWAY", "NEFT", "IMPS", "UPI");
        assertThat(kinds).as("design section 13").containsKeys("REFERENCE_REPEATS", "REFERENCE_CUT", "BY_HAND_DATE", "CHOSEN", "OTHER_ROW", "CHEQUE_DAYS", "INITIAL", "SHORT_FORM", "JOINED_FLATS", "LETTER_BEHIND",
                "LABEL_OR_DAY");
        assertThat(kinds).as("design section 14.4").containsKeys("SHORT_FORM_GLUED", "INITIAL_DOT", "NUMBER_BEFORE_LABEL", "SURE_FIRST", "KNOWN_LIMIT");
        assertThat(kinds).as("design section 16").containsKeys("SECOND_NUMBER", "SECOND_LETTER", "UPI_PIECE", "WORD_IN_FRONT", "SHORT_LABEL", "NUMBER_WINGS", "BILL_BESIDE", "MONEY_BACK", "REMEMBERED_TEXT",
                "REFERENCE_ZEROS", "REFERENCE_ALIKE", "CHEQUE_ZEROS");
        assertThat(kinds).as("design section 17").containsKeys("WING_BEFORE_LABEL", "WING_BEHIND_LABEL", "REMEMBERED_WING", "REMEMBERED_NUMBER_WING", "WING_NUMBERS", "WING_WORDS", "SAME_WING", "WING_LIMIT")
                .containsEntry("SAME_WING_SURE", 13L);
        assertThat(kinds).as("design section 18").containsKeys("WING_ANY_SIGN", "WING_AS_WORD", "REMEMBERED_NUMBER_ANY_SIGN", "REMEMBERED_NUMBER_LETTER", "WING_WORD_IN_NAME", "WING_STAYS_SURE", "WING_LIMIT_LEFT",
                "WING_ASKED_BEFORE").containsEntry("SAME_WING_ANY_SIGN_SURE", 2L);
    }

    @Test
    void holdsEverySignAndEveryState() {
        List<JsonNode> expected = MatchSet.cases().stream().map(c -> c.path("expected")).toList();
        assertThat(expected.stream().map(e -> e.path("state").asString())).contains("MATCHED", "CHECK", "NO_MATCH", "ALREADY_RECORDED", "DATE_NOT_ALLOWED");
        assertThat(expected.stream().flatMap(e -> MatchSet.list(e.path("signs")).stream()).flatMap(s -> MatchSet.list(s.path("signs")).stream()).map(JsonNode::asString)).contains("BILL_NUMBER", "FLAT_LABEL",
                "REMEMBERED_UPI", "FLAT_NUMBER", "NAME", "AMOUNT", "REMEMBERED_NAME", "REMEMBERED_SEVERAL", "REMEMBERED_OLD", "TEXT_NOT_CLEAR", "MONEY_BACK");
        assertThat(expected.stream().map(e -> e.path("known").path("why").asString(""))).contains("SAME_REFERENCE", "REFERENCE_OTHER_AMOUNT", "SAME_FLAT_AMOUNT_NEAR", "CHEQUE_NUMBER", "REFERENCE_ON_OTHER_LINE",
                "REFERENCE_OTHER_DATE", "REFERENCE_ALIKE");
    }
}
