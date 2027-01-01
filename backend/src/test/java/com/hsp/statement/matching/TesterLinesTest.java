package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.statement.entity.LineState;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * F-012.1 AC-12.1: the made-up lines of the tester ({@code tester-match-cases.json}). The answers were written from the requirements before the rule was run on them. A case
 * with {@code defect} is not met today: it is listed in the test report and has to be taken out of that list by whoever repairs it, so this test turns red then.
 */
class TesterLinesTest {

    private static final JsonNode SET = MatchSet.read("tester-match-cases.json");

    private static boolean fits(String answer, LineState state, String flat) {
        return switch (answer) {
            case "ASK" -> state == LineState.CHECK || state == LineState.NO_MATCH;
            case "NOT_TICKED" -> state != LineState.MATCHED;
            case "A" -> state == LineState.ALREADY_RECORDED;
            case "?" -> true;
            default -> state == LineState.MATCHED && answer.equals("M " + flat);
        };
    }

    @Test
    void everyLineGetsTheAnswerOfAPerson() {
        LocalDate today = LocalDate.parse(SET.path("today").asString());
        List<String> shown = new ArrayList<>();
        SoftAssertions all = new SoftAssertions();
        for (JsonNode c : MatchSet.list(SET.path("cases"))) {
            LineMatcherSetTest.Society s = LineMatcherSetTest.society(SET.path("societies").path(c.path("society").asString()), today, 1);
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
