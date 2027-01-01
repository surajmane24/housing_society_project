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
    private static final List<FlatFacts> FLATS = List.of(new FlatFacts(A, "A", "1", new BigDecimal("100.00"), List.of("Asha Nair"), null), new FlatFacts(B, "B", "2", new BigDecimal("200.00"), List.of("Ravi"), null));

    private static BigDecimal rupees(String s) {
        return new BigDecimal(s);
    }

    private static KnownPayment payment(int n, UUID flat, String amount, LocalDate on, String reference, Instant recordedAt, UUID line) {
        return new KnownPayment(new UUID(3, n), flat, "R/2026-27/00000" + n, rupees(amount), on, PaymentMode.UPI, reference, null, recordedAt, line);
    }

    private static MatchFacts facts(KnownPayment... payments) {
        return new MatchFacts(TODAY, FLATS, Map.of(), List.of(payments), Map.of(), Map.of());
    }

    private static MatchLine chosen(String amount, String reference, Part... parts) {
        return new MatchLine(LINE, DAY, rupees(amount), LineTexts.of("MAINT A-1", reference), null, List.of(parts), CHOSEN);
    }

    private static MatchLine line(String text, String amount) {
        return new MatchLine(LINE, DAY, rupees(amount), LineTexts.of(text, null), null, List.of(), null);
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
        assertThat(LineMatcher.match(line, facts(before))).isEqualTo(new MatchResult(LineState.MATCHED, null, List.of(), List.of(), new Known(before.id(), Why.SAME_FLAT_AMOUNT_NEAR)));
        assertThat(LineMatcher.match(line, facts(before, after))).isEqualTo(new MatchResult(LineState.CHECK, null, List.of(), List.of(), new Known(after.id(), Why.SAME_FLAT_AMOUNT_NEAR)));
        assertThat(LineMatcher.match(line, facts(payment(3, B, "50.00", DAY, "OTHER3", CHOSEN.plusSeconds(1), null))).known()).isNull();
    }

    /** Step 1 goes before a choice, and a typed reference before the one that was read. */
    @Test
    void theReferenceGoesBeforeAChoice() {
        KnownPayment p = payment(1, B, "50.00", DAY.minusDays(40), "633700000001", CHOSEN.minusSeconds(1), null);
        assertThat(LineMatcher.match(chosen("50", "633700000001", new Part(A, rupees("50"))), facts(p)).state()).isEqualTo(LineState.ALREADY_RECORDED);
        assertThat(LineMatcher.match(chosen("60", "633700000001", new Part(A, rupees("60"))), facts(p))).isEqualTo(new MatchResult(LineState.CHECK, null, List.of(), List.of(), new Known(p.id(), Why.REFERENCE_OTHER_AMOUNT)));
        MatchLine typed = new MatchLine(LINE, DAY, rupees("50"), LineTexts.of("MAINT A-1", "633700000001"), "633700000002", List.of(), null);
        assertThat(LineMatcher.match(typed, facts(p)).state()).isEqualTo(LineState.MATCHED);
    }

    /** One of two parts is recorded already: its own payment is never "another one" (AC-9.3). */
    @Test
    void paymentsOfTheLineItselfDoNotCount() {
        KnownPayment own = payment(1, A, "50.00", DAY, "633700000001", CHOSEN.plusSeconds(1), LINE);
        KnownPayment other = payment(2, A, "50.00", DAY, "633700000001", CHOSEN.plusSeconds(1), new UUID(2, 2));
        MatchLine line = chosen("50", "633700000001", new Part(A, rupees("50")));
        assertThat(LineMatcher.match(line, facts(own))).isEqualTo(new MatchResult(LineState.MATCHED, A, List.of(), List.of(), null));
        assertThat(LineMatcher.match(line, facts(own, other)).known()).isEqualTo(new Known(other.id(), Why.SAME_REFERENCE));
    }

    /** E-10: a deleted flat is no fact; a payer of a live and a deleted flat stays a payer of several. */
    @Test
    void aDeletedFlatIsNeverNamed() {
        MatchFacts facts = new MatchFacts(TODAY, FLATS, Map.of("2026-27/000001", GONE), List.of(), Map.of("gone@bank", List.of(new Remembered(GONE, DAY)), "two@bank", List.of(new Remembered(GONE, DAY), new Remembered(A, DAY))), Map.of());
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
        MatchFacts facts = new MatchFacts(TODAY, flats, Map.of(), List.of(), Map.of(), Map.of());
        long start = System.nanoTime();
        for (int i = 0; i < 5000; i++) {
            LineMatcher.match(line("NEFT/6337000" + (10000 + i) + "/SOMEBODY ELSE/ABCD/FLAT " + (100 + i % 100) + "/" + "MAINT NOV AND DEC ".repeat(20), "3500"), facts);
        }
        assertThat((System.nanoTime() - start) / 1_000_000).as("ms; half of the 30 s that AC-12.5 gives to the whole answer").isLessThan(15_000);
    }
}
