package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.LineReadiness.Effect;
import com.hsp.statement.matching.LineReadiness.EffectKind;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.matching.MatchFacts.Twin;
import com.hsp.statement.matching.MatchLine.Part;
import com.hsp.statement.matching.MatchResult.Known;
import com.hsp.statement.matching.MatchResult.Why;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-012.1 T-5, what the test set cannot say: choices by hand, payments of the line itself, properties of the rule, and its speed. */
class LineMatcherTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);
    private static final Instant CHOSEN = Instant.parse("2026-12-14T10:00:00Z");
    private static final UUID A = new UUID(1, 1);
    private static final UUID B = new UUID(1, 2);
    private static final UUID GONE = new UUID(1, 3);
    private static final UUID LINE = new UUID(2, 1);
    private static final UUID SAME_FILE = new UUID(2, 3);
    private static final UUID STATEMENT = new UUID(4, 1);
    private static final UUID OTHER_STATEMENT = new UUID(4, 2);
    private static final List<FlatFacts> FLATS = List.of(new FlatFacts(A, "A", "1", new BigDecimal("100.00"), List.of("Asha Nair"), null), new FlatFacts(B, "B", "2", new BigDecimal("200.00"), List.of("Ravi"), null));

    private static BigDecimal rupees(String s) {
        return new BigDecimal(s);
    }

    private static KnownPayment payment(int n, UUID flat, String amount, LocalDate on, String reference, Instant recordedAt, UUID line) {
        return new KnownPayment(new UUID(3, n), flat, "R/2026-27/00000" + n, rupees(amount), on, PaymentMode.UPI, reference, null, recordedAt, line, line == null ? null : line.equals(SAME_FILE) ? STATEMENT : OTHER_STATEMENT);
    }

    private static MatchFacts facts(KnownPayment... payments) {
        return new MatchFacts(TODAY, FLATS, Map.of(), List.of(payments), Map.of(), Map.of(), Map.of());
    }

    private static MatchFacts facts(List<KnownPayment> payments, List<Twin> twins) {
        return new MatchFacts(TODAY, FLATS, Map.of(), payments, Map.of(), Map.of(), Map.of("633700000001", twins));
    }

    private static MatchLine chosen(String amount, String reference, Part... parts) {
        return new MatchLine(LINE, STATEMENT, DAY, rupees(amount), LineTexts.of("MAINT A-1", reference), null, List.of(parts), CHOSEN);
    }

    private static MatchLine line(String text, String amount) {
        return new MatchLine(LINE, STATEMENT, DAY, rupees(amount), LineTexts.of(text, null), null, List.of(), null);
    }

    /** AC-5.8, AC-6.2, AC-6.3. */
    @Test
    void aChoiceStays() {
        assertThat(LineMatcher.match(chosen("50", "633700000001", new Part(B, rupees("50"))), facts())).isEqualTo(new MatchResult(LineState.MATCHED, B, List.of(), List.of(), null));
        assertThat(LineMatcher.match(chosen("50", "633700000001", new Part(A, rupees("20")), new Part(B, rupees("30"))), facts())).isEqualTo(new MatchResult(LineState.MATCHED, null, List.of(), List.of(), null));
    }

    /** Step 4 for a choice: an older payment is a hint, a later one asks again. For a split the amount of the part counts. */
    @Test
    void aPaymentNearAChoice() {
        KnownPayment before = payment(1, B, "30.00", DAY.minusDays(3), "OTHER1", CHOSEN.minusSeconds(1), null);
        KnownPayment after = payment(2, B, "30.00", DAY.plusDays(3), "OTHER2", CHOSEN.plusSeconds(1), null);
        MatchLine line = chosen("50", "633700000001", new Part(A, rupees("20")), new Part(B, rupees("30")));
        assertThat(LineMatcher.match(line, facts(before))).isEqualTo(new MatchResult(LineState.MATCHED, null, List.of(), List.of(), new Known(before, Why.SAME_FLAT_AMOUNT_NEAR)));
        assertThat(LineMatcher.match(line, facts(before, after))).isEqualTo(new MatchResult(LineState.CHECK, null, List.of(), List.of(), new Known(after, Why.SAME_FLAT_AMOUNT_NEAR)));
        assertThat(LineMatcher.match(line, facts(payment(3, B, "50.00", DAY, "OTHER3", CHOSEN.plusSeconds(1), null))).known()).isNull();
        KnownPayment sameFile = payment(4, B, "30.00", DAY, "OTHER4", CHOSEN.plusSeconds(1), SAME_FILE);
        assertThat(LineMatcher.match(line, facts(sameFile))).as("another row of the file is another entry of the bank").isEqualTo(new MatchResult(LineState.MATCHED, null, List.of(), List.of(), null));
    }

    /** Step 1 goes before a choice, and a typed reference before the one that was read. */
    @Test
    void theReferenceGoesBeforeAChoice() {
        KnownPayment p = payment(1, B, "50.00", DAY.minusDays(3), "633700000001", CHOSEN.minusSeconds(1), null);
        assertThat(LineMatcher.match(chosen("50", "633700000001", new Part(A, rupees("50"))), facts(p)).state()).isEqualTo(LineState.ALREADY_RECORDED);
        MatchLine otherAmount = chosen("60", "633700000001", new Part(A, rupees("60")));
        assertThat(LineMatcher.match(otherAmount, facts(p))).as("the choice answers the question, the hint stays (A-3)").isEqualTo(new MatchResult(LineState.MATCHED, A, List.of(), List.of(), new Known(p, Why.REFERENCE_OTHER_AMOUNT)));
        KnownPayment later = payment(2, B, "50.00", DAY.minusDays(40), "633700000001", CHOSEN.plusSeconds(1), null);
        assertThat(LineMatcher.match(otherAmount, facts(later))).as("a payment after the choice asks again").isEqualTo(new MatchResult(LineState.CHECK, null, List.of(), List.of(), new Known(later, Why.REFERENCE_OTHER_AMOUNT)));
        MatchLine typed = new MatchLine(LINE, STATEMENT, DAY, rupees("50"), LineTexts.of("MAINT A-1", "633700000001"), "633700000002", List.of(), null);
        assertThat(LineMatcher.match(typed, facts(p)).state()).isEqualTo(LineState.MATCHED);
    }

    /** AC-9.1: HSP must not put the money back where a person took it away. */
    @Test
    void aReversedPaymentAsksUntilAPersonChooses() {
        UUID reversed = new UUID(9, 9);
        MatchLine open = new MatchLine(LINE, STATEMENT, DAY, rupees("50"), LineTexts.of("MAINT A-1", "633700000001"), null, List.of(), null, reversed);
        MatchResult r = LineMatcher.match(open, facts());
        assertThat(r.state()).isEqualTo(LineState.CHECK);
        assertThat(r.known()).isEqualTo(new Known(reversed, Why.RECEIPT_REVERSED, null));
        assertThat(r.suggestions()).singleElement().satisfies(s -> assertThat(s.flatId()).isEqualTo(A));
        MatchLine nothing = new MatchLine(LINE, STATEMENT, DAY, rupees("51"), LineTexts.of("SOMETHING", "633700000001"), null, List.of(), null, reversed);
        assertThat(LineMatcher.match(nothing, facts()).state()).isEqualTo(LineState.CHECK);
        KnownPayment typed = payment(1, B, "50.00", DAY, "633700000001", CHOSEN, null);
        assertThat(LineMatcher.match(open, facts(typed)).state()).as("typed again by hand").isEqualTo(LineState.ALREADY_RECORDED);
        MatchLine chosen = new MatchLine(LINE, STATEMENT, DAY, rupees("50"), LineTexts.of("MAINT A-1", "633700000001"), null, List.of(new Part(B, rupees("50"))), CHOSEN, null);
        assertThat(LineMatcher.match(chosen, facts()).state()).isEqualTo(LineState.MATCHED);
    }

    /** One of two parts is recorded already: its own payment is never "another one" (AC-9.3). */
    @Test
    void paymentsOfTheLineItselfDoNotCount() {
        KnownPayment own = payment(1, A, "50.00", DAY, "633700000001", CHOSEN.plusSeconds(1), LINE);
        KnownPayment other = payment(2, A, "50.00", DAY, "633700000001", CHOSEN.plusSeconds(1), new UUID(2, 2));
        MatchLine line = chosen("50", "633700000001", new Part(A, rupees("50")));
        assertThat(LineMatcher.match(line, facts(own))).isEqualTo(new MatchResult(LineState.MATCHED, A, List.of(), List.of(), null));
        assertThat(LineMatcher.match(line, facts(own, other)).known()).isEqualTo(new Known(other, Why.REFERENCE_ON_OTHER_LINE));
    }

    /** E-10: a deleted flat is no fact; a payer of a live and a deleted flat stays a payer of several. */
    @Test
    void aDeletedFlatIsNeverNamed() {
        MatchFacts facts = new MatchFacts(TODAY, FLATS, Map.of("2026-27/000001", GONE), List.of(), Map.of("gone@bank", List.of(new Remembered(GONE, DAY)), "two@bank", List.of(new Remembered(GONE, DAY), new Remembered(A, DAY))), Map.of(), Map.of());
        assertThat(LineMatcher.match(line("2026-27/000001 gone@bank C-3", "7"), facts).state()).isEqualTo(LineState.NO_MATCH);
        assertThat(LineMatcher.match(line("two@bank", "7"), facts).suggestions()).containsExactly(new MatchResult.Suggestion(A, List.of(Sign.REMEMBERED_SEVERAL)));
    }

    /** AC-12.1 as a property: random texts of everything except a sure sign are never Matched, and a weak sign taken away never makes one Matched. */
    @Test
    void withoutASureSignNothingIsMatched() {
        List<String> words = List.of("1", "2", "A", "B", "ASHA NAIR", "RAVI", "MAINT", "/", "-", "|", "A1B", "AB-1", "B2X", "2026", "DEC", "11-1", "1-A", "633700000001", "ravi@bank", "FLAT", "\u0905");
        Random random = new Random(12);
        for (int i = 0; i < 20_000; i++) {
            List<String> chosen = new ArrayList<>();
            for (int n = random.nextInt(8); n >= 0; n--) {
                chosen.add(words.get(random.nextInt(words.size())));
            }
            String text = String.join(" ; ", chosen); // with a space alone "A 1" would be the label
            MatchResult r = LineMatcher.match(line(text, random.nextBoolean() ? "100" : "7"), facts());
            assertThat(r.state()).as(text).isIn(LineState.CHECK, LineState.NO_MATCH);
            assertThat(r.suggestions()).hasSizeLessThanOrEqualTo(3).allSatisfy(s -> assertThat(s.reasons()).isNotEmpty().noneMatch(Sign::isSure));
            assertThat(r.state() == LineState.NO_MATCH).isEqualTo(r.suggestions().isEmpty());
        }
    }

    /**
     * What is known more never makes a line ready (design 13.9): a payment or another line with the reference only asks or hides. With a choice this holds for what came after it.
     */
    @Test
    void aPaymentOrATwinNeverMakesALineMatched() {
        Random random = new Random(7);
        String[] references = {"633700000001", "633700000002", null};
        for (int i = 0; i < 20_000; i++) {
            List<KnownPayment> payments = new ArrayList<>();
            List<Twin> twins = new ArrayList<>();
            MatchLine line = random.nextBoolean() ? line(random.nextBoolean() ? "MAINT A-1" : "CHQ 004512 B-2", "50") : chosen("50", references[0], new Part(random.nextBoolean() ? A : B, rupees("50")));
            MatchResult before = LineMatcher.match(line, facts(payments, twins));
            for (int n = 0; n < 4; n++) {
                UUID from = random.nextBoolean() ? null : new UUID(2, 10 + n); // never a row of the same file: that is the one exception (A-2)
                if (random.nextInt(4) == 0) {
                    twins.add(new Twin(new UUID(2, 20 + n), random.nextBoolean() ? STATEMENT : OTHER_STATEMENT, DAY, n, null, false));
                } else {
                    boolean cheque = random.nextInt(4) == 0;
                    payments.add(new KnownPayment(new UUID(3, n), random.nextBoolean() ? A : B, "R/2026-27/00000" + n, rupees(random.nextBoolean() ? "50.00" : "25.00"), DAY.plusDays(random.nextInt(-120, 6)),
                            cheque ? PaymentMode.CHEQUE : PaymentMode.UPI, cheque ? null : references[random.nextInt(3)], cheque ? "004512" : null, CHOSEN.plusSeconds(1 + n), from, from == null ? null : OTHER_STATEMENT));
                }
                MatchResult after = LineMatcher.match(line, facts(payments, twins));
                if (after.state() == LineState.MATCHED) {
                    assertThat(before.state()).as(payments + " " + twins).isEqualTo(LineState.MATCHED);
                }
                before = after;
            }
        }
    }

    /** F-1 and A-1: which line, and which payment, is shown. */
    @Test
    void theOtherLineIsNamed() {
        Twin far = new Twin(new UUID(2, 5), OTHER_STATEMENT, DAY.minusDays(9), 4, null, false);
        Twin close = new Twin(new UUID(2, 6), OTHER_STATEMENT, DAY.minusDays(1), 9, null, false);
        Twin itself = new Twin(LINE, STATEMENT, DAY, 1, null, false);
        KnownPayment ofFar = payment(1, B, "70.00", DAY.minusDays(9), "633700000001", CHOSEN, far.lineId());
        MatchLine line = new MatchLine(LINE, STATEMENT, DAY, rupees("50"), LineTexts.of("MAINT A-1", "633700000001"), null, List.of(), null);
        assertThat(LineMatcher.match(line, facts(List.of(), List.of(itself))).state()).isEqualTo(LineState.MATCHED);
        assertThat(LineMatcher.match(line, facts(List.of(), List.of(itself, far, close))).known()).isEqualTo(new Known(null, Why.REFERENCE_ON_OTHER_LINE, close.lineId()));
        assertThat(LineMatcher.match(line, facts(List.of(ofFar), List.of(itself, far, close))).known()).as("the line of the payment that is shown").isEqualTo(new Known(ofFar.id(), Why.REFERENCE_ON_OTHER_LINE, far.lineId()));
    }

    /** The rows of design 16.4 and 16.5 at their borders; the answers are written from the rule. */
    @Test
    void labelsAtTheBorder() {
        List<FlatFacts> flats = List.of(new FlatFacts(A, "A", "12", BigDecimal.ZERO, List.of(), null), new FlatFacts(B, "A", "12/B", BigDecimal.ZERO, List.of(), null), new FlatFacts(GONE, "TA", "7", BigDecimal.ZERO, List.of(), null));
        MatchFacts facts = new MatchFacts(TODAY, flats, Map.of(), List.of(), Map.of(), Map.of(), Map.of());
        for (String matched : List.of("A-12", "a-12", "A-12/MAINT", "A-12/B", "DEC A 12", "flat no. A 12", "RAVI-TA 7", "A-12 &", "12, A-12", "A-12, A-12", "payment. A 12", "MAINT #A-12", "A-12 DEC 2026", "TA 7 DUES", "RAVI/A12")) {
            assertThat(LineMatcher.match(line(matched, "5"), facts).state()).as(matched).isEqualTo(LineState.MATCHED);
        }
        for (String asked : List.of("A-12 & 7", "A-12 & 99 & 7", "A-12 and 7", "A-12,12/B", "A-12/C", "A-12-X", "RAVI A 12", "9 A 12", "RAVI A 12 TA-7", "TA-7 FOR A-12-X", "A-12/B-9", "7, A-12", "7,99, A-12", "7 & 99 and A-12", "TA-7, A-12",
                "RAVI. A 12", "R.A 12", "A/C A 12", "S/O. A 12", "A/C7 A-12 & 7", "A/C12", "a/c12",
                // sure before design section 16
                "A-12 & 99", "A-12 AND SONS", "A-12 ANDHERI 7", "RAVI TA 7", "RAVI A 12 A-12", "99, A-12", "B-99 & A-12", "7 A-12", "7, MAINT, A-12", "7/ A-12", "7 SAND A-12", "A/C A-12")) {
            assertThat(LineMatcher.match(line(asked, "5"), facts).state()).as(asked).isEqualTo(LineState.CHECK);
        }
        for (String nothing : List.of("RAVI A12", "A/C 55 A12", "XA-12B")) {
            assertThat(LineMatcher.match(line(nothing, "5"), facts).state()).as(nothing).isEqualTo(LineState.NO_MATCH);
        }
    }

    /** W-9: HSP cuts a stored text at 500 characters; the label at its end may be the begin of a longer one. */
    @Test
    void aLabelAtTheCutIsNoSureSign() {
        String text = "MAINT " + "AND ".repeat(122) + " A-12"; // 499 characters, the two blanks count as one afterwards
        List<FlatFacts> flats = List.of(new FlatFacts(A, "A", "12", BigDecimal.ZERO, List.of(), null));
        MatchFacts facts = new MatchFacts(TODAY, flats, Map.of(), List.of(), Map.of(), Map.of(), Map.of());
        assertThat(text).hasSize(499);
        assertThat(LineMatcher.match(line(text.replace("AND  A", "DUES A"), "5"), facts).state()).isEqualTo(LineState.MATCHED);
        assertThat(LineMatcher.match(line("X" + text.replace("AND  A", "DUES A"), "5"), facts).state()).isEqualTo(LineState.CHECK);
    }

    /** AC-7.1, AC-6.5, D-16. */
    @Test
    void whatIsTicked() {
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.TRANSFER, "633700000001", "Asha", rupees("9999999.99"), false)).isTrue();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.TRANSFER, "633700000001", "Asha", rupees("10000000.00"), false)).isFalse();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.TRANSFER, "633700000001", "Asha", rupees("1"), true)).isFalse();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.TRANSFER, null, "Asha", rupees("1"), false)).isFalse();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.TRANSFER, "633700000001", " ", rupees("1"), false)).isFalse();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.CHEQUE, "633700000001", "Asha", rupees("1"), false)).isFalse();
        assertThat(LineReadiness.isTicked(LineState.MATCHED, LineKind.CASH, "633700000001", "Asha", rupees("1"), false)).isFalse();
        for (LineState s : LineState.values()) {
            assertThat(LineReadiness.isTicked(s, LineKind.TRANSFER, "633700000001", "Asha", rupees("1"), false)).isEqualTo(s == LineState.MATCHED);
        }
    }

    /** AC-5.7. */
    @Test
    void whatTheAmountDoes() {
        assertThat(LineReadiness.effect(rupees("3500.00"), rupees("3500"))).isEqualTo(new Effect(EffectKind.SETTLES, rupees("0.00")));
        assertThat(LineReadiness.effect(rupees("3500.00"), rupees("1000.00"))).isEqualTo(new Effect(EffectKind.LEAVES_OPEN, rupees("2500.00")));
        assertThat(LineReadiness.effect(rupees("3500.00"), rupees("4000.50"))).isEqualTo(new Effect(EffectKind.ADVANCE, rupees("500.50")));
        assertThat(LineReadiness.effect(rupees("-10.00"), rupees("4.00"))).isEqualTo(new Effect(EffectKind.ADVANCE, rupees("4.00")));
    }

    /** AC-12.5, the part of the rule: 5,000 lines against 2,000 flats. */
    @Test
    void isFastEnoughForTheLargestStatement() {
        List<FlatFacts> flats = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            flats.add(new FlatFacts(new UUID(9, i), "W" + (char) ('A' + i / 100), String.valueOf(100 + i % 100), rupees("3500.00"), List.of("Name Number" + i), null));
        }
        MatchFacts facts = new MatchFacts(TODAY, flats, Map.of(), List.of(), Map.of(), Map.of(), Map.of());
        long start = System.nanoTime();
        for (int i = 0; i < 5000; i++) {
            LineMatcher.match(line("NEFT/6337000" + (10000 + i) + "/SOMEBODY ELSE/ABCD/FLAT " + (100 + i % 100) + "/" + "MAINT NOV AND DEC ".repeat(20), "3500"), facts);
        }
        assertThat((System.nanoTime() - start) / 1_000_000).as("ms; half of the 30 s that AC-12.5 gives to the whole answer").isLessThan(15_000);
    }
}
