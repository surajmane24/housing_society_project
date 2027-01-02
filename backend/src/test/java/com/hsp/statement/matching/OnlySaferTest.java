package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.LineMatcherSetTest.Society;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** F-012.1 design 16.14, T-22 (4) and (5): what stands beside a sure sign only takes sureness away, never gives it, and never moves the money to another flat. Made-up lines only. */
class OnlySaferTest {

    /** The lines of both files that were "Matched" by the rule of sections 13 and 14, written down before the rule of section 16 was built. */
    private static final Map<String, String> MATCHED_BEFORE = Map.of("match-cases.json",
            "1-18 20-23 25-55 137-143 146 154-158 174 181-186 195 197-199 206 220 225-228 233-234 237-238 240 242 249-251 254-255 257 259-261 268 270-271 278-279 281 284 294-297 305 307 312-313 318-319 324"
                    + " 326-375 379-392 401-425 428-445 447-451",
            "tester-match-cases.json", "1 3-4 7-8 10-16 20 24 26 32-37 39-41 45-46 49 53 58 60-61 63 66-73");
    /** Later cases were not run with the old rule. */
    private static final int LAST_BEFORE = 451;

    private static final String MONTHS = "(?i)(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)";

    /** @param number the piece names it as the number of a flat, or null. @param label the piece names this label, or null */
    private record Piece(String behind, String front, Kind kind, String number, String label) {}

    private enum Kind {
        /** Money that came back: never Matched. */
        ALWAYS,
        /** Never Matched when another flat has the number; when no flat has it, never Matched by the text alone. */
        NUMBER,
        /** Never Matched by the text alone. */
        UNREADABLE,
        /** Never Matched unless it is the wing of the flat. */
        WING_B,
        /** The last part of the bill of A-102 in one of the societies. */
        BILL,
        /** May be the initial of a name: only never another flat. */
        LETTER
    }

    private static final List<Piece> PIECES = List.of(new Piece(" 102", "102 ", Kind.NUMBER, "102", null), new Piece(" & 102", "102 & ", Kind.NUMBER, "102", null),
            new Piece(" AND FLAT 999", "FLAT 999 AND ", Kind.NUMBER, "999", null), new Piece(" B WING", "B WING ", Kind.WING_B, null, null), new Piece(" REFUND", "REFUND ", Kind.ALWAYS, null, null),
            new Piece(" 3500", "3500 ", Kind.NUMBER, "3500", null), new Piece("@x", "x@", Kind.UNREADABLE, null, null), new Piece(" B", "B ", Kind.LETTER, null, null),
            new Piece(" 12", "12 ", Kind.NUMBER, "12", null), new Piece("-B", "B-", Kind.LETTER, null, null), new Piece("/102", "102/", Kind.NUMBER, "102", null),
            new Piece(" TO C-12", "C-12 TO ", Kind.NUMBER, "12", "C-12"), new Piece(" 000412", "000412 ", Kind.BILL, null, null), new Piece(" D-101", "D-101 ", Kind.NUMBER, "101", null),
            new Piece(" X2", "X2 ", Kind.UNREADABLE, null, null), new Piece(" \u0969\u0966\u0968", "\u0969\u0966\u0968 ", Kind.UNREADABLE, null, null));

    private record Case(JsonNode c, Society society, JsonNode facts, String flat, boolean byPayer, String name) {}

    private static boolean wasMatched(String file, int id) {
        for (String range : MATCHED_BEFORE.get(file).split(" ")) {
            String[] ends = range.split("-");
            if (id >= Integer.parseInt(ends[0]) && id <= Integer.parseInt(ends[ends.length - 1])) {
                return true;
            }
        }
        return false;
    }

    private static MatchResult match(JsonNode c, String text, Society s) {
        MatchLine l = LineMatcherSetTest.line(c);
        return LineMatcher.match(new MatchLine(l.id(), l.statementId(), l.date(), l.amount(), LineTexts.of(text, MatchSet.text(c.path("referenceColumn"))), null, l.chosen(), l.chosenAt()), s.facts());
    }

    /** Every line of both files that HSP matches by itself now. */
    private static List<Case> matched() {
        List<Case> out = new ArrayList<>();
        for (String file : MATCHED_BEFORE.keySet()) {
            JsonNode set = MatchSet.read(file);
            LocalDate today = LocalDate.parse(set.path("today").asString());
            for (JsonNode c : MatchSet.list(set.path("cases"))) {
                JsonNode facts = set.path("societies").path(c.path("society").asString());
                Society s = LineMatcherSetTest.society(facts, today, 1).with(c);
                MatchResult r = match(c, c.path("text").asString(), s);
                if (r.state() == LineState.MATCHED && MatchSet.chosen(c).isEmpty()) {
                    out.add(new Case(c, s, facts, s.names().get(r.flatId()), r.reasons().contains(Sign.REMEMBERED_UPI), file + " " + c.path("id").asInt()));
                }
            }
        }
        return out;
    }

    @Test
    void noLineThatAskedIsSureNow() {
        List<String> surer = new ArrayList<>();
        for (Case c : matched()) {
            String[] name = c.name().split(" ");
            int id = Integer.parseInt(name[1]);
            if (id <= LAST_BEFORE && !wasMatched(name[0], id)) {
                surer.add(c.name() + " " + c.c().path("text").asString());
            }
        }
        assertThat(surer).isEmpty();
    }

    @Test
    void aPieceBesideASureLineNeverMovesTheMoney() {
        List<Case> cases = matched();
        assertThat(cases).hasSizeGreaterThan(100);
        SoftAssertions all = new SoftAssertions();
        int asks = 0;
        for (Case c : cases) {
            String text = c.c().path("text").asString();
            for (Piece p : PIECES) {
                for (boolean behind : new boolean[] {true, false}) {
                    String longer = behind ? text + p.behind() : p.front() + text;
                    MatchResult r = match(c.c(), longer, c.society());
                    String flat = r.flatId() == null ? null : c.society().names().get(r.flatId());
                    all.assertThat(flat).as("another flat: " + c.name() + " [" + longer + "]").isIn(null, c.flat());
                    if (mustAsk(p, behind, text, c)) {
                        asks++;
                        all.assertThat(r.state()).as("must ask: " + c.name() + " [" + longer + "] " + c.flat()).isNotEqualTo(LineState.MATCHED);
                    }
                }
            }
        }
        all.assertAll();
        assertThat(asks).as("most pieces name something").isGreaterThan(cases.size() * PIECES.size());
    }

    /** What a person says, from the society alone. A payer who is remembered may write anything that names no other flat (16.6). */
    private static boolean mustAsk(Piece p, boolean behind, String text, Case c) {
        Set<String> others = new HashSet<>();
        for (JsonNode f : c.facts().path("flats")) {
            if (!(f.path("wing").asString() + "-" + f.path("number").asString()).equals(c.flat())) {
                others.add(f.path("number").asString());
            }
        }
        String wing = c.flat().substring(0, c.flat().indexOf('-'));
        String number = c.flat().substring(wing.length() + 1);
        return switch (p.kind()) {
            case ALWAYS -> true;
            case LETTER -> false;
            case WING_B -> !wing.equals("B");
            case BILL -> !c.byPayer() && !c.flat().equals("A-102") && c.facts().path("liveBills").has("2026-27/000412");
            case UNREADABLE -> !c.byPayer() && !(p.front().equals("x@") && !behind); // x@UPI is a whole UPI ID and is taken out
            case NUMBER -> {
                boolean date = p.number().equals("12") && behind && Pattern.matches("(?s).*[0-9]{1,2} " + MONTHS, text); // 26 DEC 12 is a date
                boolean ownOfPayer = c.byPayer() && number.equals(p.number()); // he writes his number without the wing (16.5 O-2)
                if (others.contains(p.number())) {
                    yield !date && !ownOfPayer;
                }
                // its own number once more names nobody else; 12 beside a month is a day or a year
                boolean day = p.label() == null && p.number().equals("12") && Pattern.matches(behind ? "(?s).*" + MONTHS : "(?s)" + MONTHS + ".*", text);
                yield !c.byPayer() && !number.equals(p.number()) && !day;
            }
        };
    }

    /** Texts that are made to keep a pattern busy: as long as a stored text can be, many digits, labels, signs or joining words. */
    @Test
    void hostileTextsAreNotSlow() {
        List<FlatFacts> flats = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            flats.add(new FlatFacts(new UUID(9, i), String.valueOf((char) ('A' + i % 26)), String.valueOf(1 + i / 26), BigDecimal.ONE, List.of("A B " + i), null));
        }
        MatchFacts facts = new MatchFacts(LocalDate.of(2026, 12, 15), flats, Map.of(), List.of(), Map.of(), Map.of(), Map.of());
        List<String> pieces = List.of("A-1 ", "A-1/", "A1-", "1-", "1 ", "12/", "A ", "A.", "& ", "& 1 ", "AND A ", "WING ", "B WING ", "1 WING.", " ", "-", ".", "..@", "@", "A@B ", "X", "*", "XX1", "X1 ", "\u0969 ", "DEC'", "1 DEC ", "2026-27", "2026-27/000001 ",
                "000001 ", "FLAT NO ", "A/C ", "A/C1", "\u2016", "\u00a6", "|", "\u2026", "REV ", "\ud83d\ude00");
        long start = System.nanoTime();
        for (int round = 0; round < 20; round++) {
            for (String p : pieces) {
                String text = p.repeat(500 / p.length() + 1).substring(0, 500);
                LineMatcher.match(new MatchLine(null, null, LocalDate.of(2026, 12, 10), BigDecimal.TEN, LineTexts.of(text, null), null, List.of(), null), facts);
            }
        }
        assertThat((System.nanoTime() - start) / 1_000_000 / (20 * pieces.size())).as("ms for one text; 5,000 lines have 30 s together (AC-12.5)").isLessThan(6);
    }
}
