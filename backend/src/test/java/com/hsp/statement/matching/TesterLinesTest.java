package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.statement.entity.LineState;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

/**
 * F-012.1 AC-12.1: the made-up lines of the tester ({@code tester-match-cases.json}). The answers were written from the requirements before the rule was run on them. A case
 * with {@code defect} is not met today: it is listed in the test report and has to be taken out of that list by whoever repairs it, so this test turns red then. The lines of
 * round 2 stand in a file of their own; among them is the wing called {@code SHOP} (point 61 of the developer: such a word beside the own number is not passed over).
 */
class TesterLinesTest {

    private static boolean fits(String answer, LineState state, String flat) {
        return switch (answer) {
            case "ASK" -> state == LineState.CHECK || state == LineState.NO_MATCH;
            case "NOT_TICKED" -> state != LineState.MATCHED;
            case "A" -> state == LineState.ALREADY_RECORDED;
            case "?" -> true;
            default -> state == LineState.MATCHED && answer.equals("M " + flat);
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"tester-match-cases.json", "tester-match-cases-round-2.json"})
    void everyLineGetsTheAnswerOfAPerson(String file) {
        JsonNode set = MatchSet.read(file);
        LocalDate today = LocalDate.parse(set.path("today").asString());
        List<String> shown = new ArrayList<>();
        SoftAssertions all = new SoftAssertions();
        for (JsonNode c : MatchSet.list(set.path("cases"))) {
            LineMatcherSetTest.Society s = LineMatcherSetTest.society(set.path("societies").path(c.path("society").asString()), today, 1);
            MatchLine line = LineMatcherSetTest.line(c);
            MatchResult r = LineMatcher.match(line, s.facts());
            String flat = r.flatId() == null ? null : s.names().get(r.flatId());
            String answer = c.path("answer").asString();
            boolean ok = fits(answer, r.state(), flat) && (!c.has("kind") || line.texts().kind().name().equals(c.path("kind").asString()));
            shown.add((ok ? "ok   " : "DIFF ") + c.path("id").asInt() + " [" + c.path("text").asString() + "] " + answer + " -> " + r.state() + " " + flat + " " + r.reasons() + " " + line.texts().kind() + " "
                    + r.suggestions().stream().map(x -> s.names().get(x.flatId()) + x.reasons()).toList() + (r.known() == null ? "" : " " + r.known().why()));
            all.assertThat(ok).as(shown.getLast()).isEqualTo(!c.has("defect"));
        }
        System.out.println(String.join("\n", shown));
        assertThat(shown).hasSizeGreaterThanOrEqualTo(40);
        all.assertAll();
    }
}
