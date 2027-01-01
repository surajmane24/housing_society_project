package com.hsp.statement.matching;

import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.matching.MatchLine.Part;
import com.hsp.statement.matching.MatchResult.Known;
import com.hsp.statement.matching.MatchResult.Suggestion;
import com.hsp.statement.matching.MatchResult.Why;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * <b>The rule</b> of F-012.1 (design 5.4): which flat is this money for? The same answer for the same input. A line is {@code MATCHED} only when every sure sign names the
 * same flat; the amount, a name or a number without its wing only suggest (AC-12.1: rather ask than be wrong).
 */
public final class LineMatcher {

    /** AC-3.6, the rule of F-005 for the date of a payment. */
    private static final int OLDEST_DAYS = 365;
    /** AC-4.5. */
    private static final int NEAR_DAYS = 3;
    private static final int MOST_SUGGESTIONS = 3;
    /** D-9: in a society where a hundred flats owe the same, the amount names nobody. */
    private static final int MOST_WITH_SAME_DUES = 3;

    private LineMatcher() {}

    public static MatchResult match(MatchLine line, MatchFacts facts) {
        List<KnownPayment> sameReference = facts.withReference(line.reference()).stream().filter(p -> isOther(p, line)).sorted(BY_RECEIPT).toList();
        boolean otherAmount = false;
        if (!sameReference.isEmpty()) {
            BigDecimal sum = sameReference.stream().map(KnownPayment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.compareTo(line.amount()) == 0) {
                return new MatchResult(LineState.ALREADY_RECORDED, null, List.of(), List.of(), new Known(sameReference.getFirst().id(), Why.SAME_REFERENCE));
            }
            otherAmount = true;
        } else {
            KnownPayment cheque = line.texts().chequeNumbers().stream().flatMap(n -> facts.withCheque(n).stream()).filter(p -> isOther(p, line) && p.amount().compareTo(line.amount()) == 0)
                    .min(BY_RECEIPT).orElse(null);
            if (cheque != null) {
                return new MatchResult(LineState.ALREADY_RECORDED, null, List.of(), List.of(), new Known(cheque.id(), Why.CHEQUE_NUMBER));
            }
        }
        LocalDate today = facts.today();
        if (line.date().isAfter(today) || line.date().isBefore(today.minusDays(OLDEST_DAYS))) {
            return new MatchResult(LineState.DATE_NOT_ALLOWED, null, List.of(), List.of(), null);
        }
        MatchResult result = line.chosen().isEmpty() ? proposed(line, facts) : chosen(line, facts);
        return otherAmount ? check(result, new Known(sameReference.getFirst().id(), Why.REFERENCE_OTHER_AMOUNT)) : result;
    }

    private static final Comparator<KnownPayment> BY_RECEIPT = Comparator.comparing(KnownPayment::receiptNumber).thenComparing(KnownPayment::id);

    private static boolean isOther(KnownPayment p, MatchLine line) {
        return p.lineId() == null || !p.lineId().equals(line.id());
    }

    /** The same flats, but a person has to look. */
    private static MatchResult check(MatchResult r, Known known) {
        List<Suggestion> suggestions = r.flatId() == null || r.reasons().isEmpty() ? r.suggestions() : List.of(new Suggestion(r.flatId(), r.reasons()));
        return new MatchResult(LineState.CHECK, null, List.of(), suggestions, known);
    }

    /** A choice stays (AC-5.8). A payment that looks the same is shown; only one that came after the choice asks again (step 4). */
    private static MatchResult chosen(MatchLine line, MatchFacts facts) {
        List<KnownPayment> near = line.chosen().stream().flatMap(part -> near(line, part, facts)).toList();
        KnownPayment later = near.stream().filter(p -> p.recordedAt() != null && p.recordedAt().isAfter(line.chosenAt())).min(closest(line)).orElse(null);
        if (later != null) {
            return new MatchResult(LineState.CHECK, null, List.of(), List.of(), new Known(later.id(), Why.SAME_FLAT_AMOUNT_NEAR));
        }
        Known hint = near.stream().min(closest(line)).map(p -> new Known(p.id(), Why.SAME_FLAT_AMOUNT_NEAR)).orElse(null);
        return new MatchResult(LineState.MATCHED, line.chosen().size() == 1 ? line.chosen().getFirst().flatId() : null, List.of(), List.of(), hint);
    }

    private static MatchResult proposed(MatchLine line, MatchFacts facts) {
        Map<UUID, Set<Sign>> signs = sureSigns(line, facts);
        MatchResult result;
        if (signs.size() == 1) {
            Map.Entry<UUID, Set<Sign>> one = signs.entrySet().iterator().next();
            result = new MatchResult(LineState.MATCHED, one.getKey(), List.copyOf(one.getValue()), List.of(), null);
        } else {
            List<Suggestion> suggestions = signs.isEmpty() ? best(weakSigns(line, facts), line, facts) : best(signs, line, facts);
            result = new MatchResult(suggestions.isEmpty() ? LineState.NO_MATCH : LineState.CHECK, null, List.of(), suggestions, null);
        }
        Stream<UUID> flats = result.flatId() != null ? Stream.of(result.flatId()) : result.suggestions().stream().map(Suggestion::flatId);
        KnownPayment near = flats.flatMap(f -> near(line, new Part(f, line.amount()), facts)).min(closest(line)).orElse(null);
        return near == null ? result : check(result, new Known(near.id(), Why.SAME_FLAT_AMOUNT_NEAR));
    }

    private static Map<UUID, Set<Sign>> sureSigns(MatchLine line, MatchFacts facts) {
        Map<UUID, Set<Sign>> signs = new HashMap<>();
        Matcher bills = LineTexts.BILL.matcher(line.texts().words());
        while (bills.find()) {
            UUID flat = facts.flatOfLiveBill(bills.group(1) + "/" + bills.group(2));
            if (flat != null && facts.flat(flat) != null) {
                add(signs, flat, Sign.BILL_NUMBER);
            }
        }
        String text = withoutBills(line);
        facts.labels().standingAloneIn(text).forEach(f -> add(signs, f.id(), Sign.FLAT_LABEL));
        List<Remembered> payer = facts.rememberedUpiId(line.texts().upiId());
        if (payer.size() == 1 && !isOld(payer.getFirst(), facts) && facts.flat(payer.getFirst().flatId()) != null) {
            add(signs, payer.getFirst().flatId(), Sign.REMEMBERED_UPI);
        }
        return signs;
    }

    private static Map<UUID, Set<Sign>> weakSigns(MatchLine line, MatchFacts facts) {
        Map<UUID, Set<Sign>> signs = new HashMap<>();
        String text = withoutBills(line);
        facts.numbers().in(text).forEach(f -> add(signs, f.id(), Sign.FLAT_NUMBER));
        facts.names().in(text).forEach(f -> add(signs, f.id(), Sign.NAME));
        List<FlatFacts> owing = facts.owing(line.amount());
        if (owing.size() <= MOST_WITH_SAME_DUES) {
            owing.forEach(f -> add(signs, f.id(), Sign.AMOUNT));
        }
        weakPayer(signs, facts.rememberedUpiId(line.texts().upiId()), Sign.REMEMBERED_UPI, facts);
        weakPayer(signs, facts.rememberedName(line.texts().payerName()), Sign.REMEMBERED_NAME, facts);
        return signs;
    }

    /** D-10: a payer of several flats, or one from before a change of owner or tenant, is only a hint. */
    private static void weakPayer(Map<UUID, Set<Sign>> signs, List<Remembered> payer, Sign one, MatchFacts facts) {
        for (Remembered r : payer) {
            Sign sign = payer.size() > 1 ? Sign.REMEMBERED_SEVERAL : isOld(r, facts) ? Sign.REMEMBERED_OLD : one;
            if (facts.flat(r.flatId()) != null && !sign.isSure()) {
                add(signs, r.flatId(), sign);
            }
        }
    }

    private static boolean isOld(Remembered r, MatchFacts facts) {
        FlatFacts flat = facts.flat(r.flatId());
        return flat != null && flat.occupancyChanged() != null && flat.occupancyChanged().isAfter(r.lastUsedOn());
    }

    private static void add(Map<UUID, Set<Sign>> signs, UUID flat, Sign sign) {
        signs.computeIfAbsent(flat, k -> EnumSet.noneOf(Sign.class)).add(sign);
    }

    /** Most signs first, then by label. When too many flats owe the amount for it to be a sign, it still puts those that do before the others (D-9). */
    private static List<Suggestion> best(Map<UUID, Set<Sign>> signs, MatchLine line, MatchFacts facts) {
        List<FlatFacts> same = facts.owing(line.amount());
        Set<UUID> owing = same.size() <= MOST_WITH_SAME_DUES ? Set.of() : same.stream().map(FlatFacts::id).collect(Collectors.toSet());
        return signs.keySet().stream().sorted(Comparator.comparingInt((UUID f) -> -signs.get(f).size()).thenComparing(f -> !owing.contains(f)).thenComparing(facts.byLabel()))
                .limit(MOST_SUGGESTIONS).map(f -> new Suggestion(f, List.copyOf(signs.get(f)))).toList();
    }

    private static String withoutBills(MatchLine line) {
        return LineTexts.BILL.matcher(line.texts().words()).replaceAll("|");
    }

    private static Stream<KnownPayment> near(MatchLine line, Part part, MatchFacts facts) {
        return facts.ofFlat(part.flatId()).stream().filter(p -> isOther(p, line) && p.amount().compareTo(part.amount()) == 0 && days(line, p) <= NEAR_DAYS);
    }

    private static long days(MatchLine line, KnownPayment p) {
        return Math.abs(ChronoUnit.DAYS.between(line.date(), p.receivedOn()));
    }

    private static Comparator<KnownPayment> closest(MatchLine line) {
        return Comparator.comparingLong((KnownPayment p) -> days(line, p)).thenComparing(BY_RECEIPT);
    }
}
