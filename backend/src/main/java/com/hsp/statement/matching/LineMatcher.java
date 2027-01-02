package com.hsp.statement.matching;

import com.hsp.billing.service.ReferenceKey;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.matching.MatchFacts.Twin;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * <b>The rule</b> of F-012.1 (design 5.4): which flat is this money for? The same answer for the same input. A line is {@code MATCHED} only when every sure sign names the
 * same flat and the rest of the text is explained ({@link SureSigns}); the amount, a name or a number without its wing only suggest (AC-12.1: rather ask than be wrong).
 */
public final class LineMatcher {

    /** AC-3.6, the rule of F-005 for the date of a payment. */
    private static final int OLDEST_DAYS = 365;
    /** AC-4.5. */
    private static final int NEAR_DAYS = 3;
    /** Design 13.5. */
    private static final int CHEQUE_DAYS_BEFORE = 100;
    private static final int MOST_SUGGESTIONS = 3;
    /** D-9: in a society where a hundred flats owe the same, the amount names nobody. */
    private static final int MOST_WITH_SAME_DUES = 3;

    private LineMatcher() {}

    public static MatchResult match(MatchLine line, MatchFacts facts) {
        InTheBooks books = InTheBooks.of(line, facts);
        if (books.certain() != null) {
            return new MatchResult(LineState.ALREADY_RECORDED, null, List.of(), List.of(), books.certain());
        }
        LocalDate today = facts.today();
        if (line.date().isAfter(today) || line.date().isBefore(today.minusDays(OLDEST_DAYS))) {
            return new MatchResult(LineState.DATE_NOT_ALLOWED, null, List.of(), List.of(), null);
        }
        if (!line.chosen().isEmpty()) {
            return chosen(line, facts, books);
        }
        MatchResult result = proposed(line, facts);
        if (books.question() != null) {
            return check(result, books.question());
        }
        // what HSP would propose is what was wrong before, so it only suggests (AC-9.1)
        return line.reversed() == null || result.known() != null ? result : check(result, new Known(line.reversed(), Why.RECEIPT_REVERSED, null));
    }

    /**
     * Step 1 (design 13.2, 13.5): is this money in the books already? One payment stands for one line. Only a payment that a person typed hides a line, and only when its day
     * fits too; a second line with the reference of the first may be new money, so it asks. Zeros in front of a reference make no difference; one that is only alike may be the
     * payment of another bank, so it asks too and never hides (16.9).
     *
     * @param certain the line is "Already recorded", or null
     * @param question a person has to look, or null
     * @param reasons every payment that gives a reason to ask, with that reason
     */
    private record InTheBooks(Known certain, Known question, Map<KnownPayment, Why> reasons) {

        static InTheBooks of(MatchLine line, MatchFacts facts) {
            List<KnownPayment> found = facts.withReference(line.reference()).stream().filter(p -> isOther(p, line)).sorted(closest(line)).toList();
            List<KnownPayment> byHand = found.stream().filter(p -> p.lineId() == null && ReferenceKey.same(p.reference(), line.reference())).toList();
            List<KnownPayment> alike = found.stream().filter(p -> p.lineId() == null && !byHand.contains(p)).toList();
            List<KnownPayment> near = byHand.stream().filter(p -> days(line, p) <= NEAR_DAYS).toList();
            List<Twin> twins = facts.twins(line.reference()).stream().filter(t -> !t.setAside() && !t.lineId().equals(line.id()))
                    .sorted(Comparator.comparingLong((Twin t) -> days(line, t.date())).thenComparing(Twin::date).thenComparing(Twin::rowNumber).thenComparing(Twin::lineId)).toList();
            boolean otherLine = !twins.isEmpty() || found.stream().anyMatch(p -> p.lineId() != null);
            List<KnownPayment> cheques = cheques(line.texts().chequeNumbers().stream(), line, facts);
            // digits with zeros in front are no cheque number (004512 keeps its zeros), so they only ask
            List<KnownPayment> padded = line.texts().kind() == LineKind.CHEQUE ? cheques(Stream.ofNullable(line.texts().paddedChequeNumber()), line, facts) : List.of();

            Map<KnownPayment, Why> reasons = new LinkedHashMap<>();
            Why byHandWhy = addUpTo(byHand, line) ? Why.REFERENCE_OTHER_DATE : Why.REFERENCE_OTHER_AMOUNT;
            found.forEach(p -> reasons.put(p, p.lineId() != null ? Why.REFERENCE_ON_OTHER_LINE : alike.contains(p) ? Why.REFERENCE_ALIKE : byHandWhy));
            Stream.concat(cheques.stream(), padded.stream()).forEach(p -> reasons.putIfAbsent(p, Why.CHEQUE_NUMBER));

            Known certain = null;
            if (!otherLine && alike.isEmpty() && addUpTo(near, line)) {
                certain = new Known(near.getFirst(), Why.SAME_REFERENCE);
            } else if (line.texts().kind() == LineKind.CHEQUE) {
                certain = cheques.stream().filter(p -> isClearedBy(p, line)).findFirst().map(p -> new Known(p, Why.CHEQUE_NUMBER)).orElse(null);
            }
            Known question = null;
            if (otherLine) {
                question = onOtherLine(found.isEmpty() ? null : found.getFirst(), twins);
            } else if (!alike.isEmpty()) {
                question = new Known(alike.getFirst(), Why.REFERENCE_ALIKE);
            } else if (!byHand.isEmpty()) {
                question = new Known(byHand.getFirst(), byHandWhy);
            } else if (!cheques.isEmpty()) {
                question = new Known(cheques.getFirst(), Why.CHEQUE_NUMBER);
            } else if (!padded.isEmpty()) {
                question = new Known(padded.getFirst(), Why.CHEQUE_NUMBER);
            }
            return new InTheBooks(certain, question, reasons);
        }

        private static List<KnownPayment> cheques(Stream<String> numbers, MatchLine line, MatchFacts facts) {
            return numbers.flatMap(n -> facts.withCheque(n).stream()).filter(p -> isOther(p, line) && p.amount().compareTo(line.amount()) == 0).distinct().sorted(closest(line)).toList();
        }

        /** The line the payment came from, when it is one of them; else the closest one. */
        private static Known onOtherLine(KnownPayment payment, List<Twin> twins) {
            UUID from = payment == null ? null : payment.lineId();
            UUID twin = twins.stream().map(Twin::lineId).filter(t -> t.equals(from)).findFirst().orElse(twins.isEmpty() ? null : twins.getFirst().lineId());
            return new Known(payment == null ? null : payment.id(), Why.REFERENCE_ON_OTHER_LINE, twin);
        }

        private static boolean addUpTo(List<KnownPayment> payments, MatchLine line) {
            return !payments.isEmpty() && payments.stream().map(KnownPayment::amount).reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(line.amount()) == 0;
        }

        /** A cheque is paid in within three months of its date and clears some days later. */
        private static boolean isClearedBy(KnownPayment cheque, MatchLine line) {
            return !cheque.receivedOn().isBefore(line.date().minusDays(CHEQUE_DAYS_BEFORE)) && !cheque.receivedOn().isAfter(line.date().plusDays(NEAR_DAYS));
        }
    }

    private static final Comparator<KnownPayment> BY_RECEIPT = Comparator.comparing(KnownPayment::receiptNumber).thenComparing(KnownPayment::id);

    private static boolean isOther(KnownPayment p, MatchLine line) {
        return p.lineId() == null || !p.lineId().equals(line.id());
    }

    /** Recorded from another row of the same file: that is another entry of the bank, so it says nothing about this one (13.3). */
    private static boolean isOfSameStatement(KnownPayment p, MatchLine line) {
        return p.statementId() != null && p.statementId().equals(line.statementId());
    }

    /** The same flats, but a person has to look. */
    private static MatchResult check(MatchResult r, Known known) {
        List<Suggestion> suggestions = r.flatId() == null || r.reasons().isEmpty() ? r.suggestions() : List.of(new Suggestion(r.flatId(), r.reasons()));
        return new MatchResult(LineState.CHECK, null, List.of(), suggestions, known);
    }

    /** A choice stays (AC-5.8) and answers every question of its moment; the hint is still shown. Only a payment that was recorded after it asks again (13.4). */
    private static MatchResult chosen(MatchLine line, MatchFacts facts, InTheBooks books) {
        Map<KnownPayment, Why> reasons = new LinkedHashMap<>(books.reasons());
        line.chosen().stream().flatMap(part -> near(line, part, facts)).forEach(p -> reasons.putIfAbsent(p, Why.SAME_FLAT_AMOUNT_NEAR));
        Known later = reasons.entrySet().stream().filter(e -> !isOfSameStatement(e.getKey(), line) && e.getKey().recordedAt() != null && e.getKey().recordedAt().isAfter(line.chosenAt()))
                .min(Comparator.comparing((Map.Entry<KnownPayment, Why> e) -> e.getValue()).thenComparing(Map.Entry::getKey, closest(line))).map(e -> known(e.getKey(), e.getValue(), line, facts)).orElse(null);
        if (later != null) {
            return new MatchResult(LineState.CHECK, null, List.of(), List.of(), later);
        }
        Known hint = books.question() != null ? books.question() : reasons.keySet().stream().min(closest(line)).map(p -> new Known(p, Why.SAME_FLAT_AMOUNT_NEAR)).orElse(null);
        return new MatchResult(LineState.MATCHED, line.chosen().size() == 1 ? line.chosen().getFirst().flatId() : null, List.of(), List.of(), hint);
    }

    private static Known known(KnownPayment p, Why why, MatchLine line, MatchFacts facts) {
        boolean twin = why == Why.REFERENCE_ON_OTHER_LINE && facts.twins(line.reference()).stream().anyMatch(t -> t.lineId().equals(p.lineId()));
        return new Known(p.id(), why, twin ? p.lineId() : null);
    }

    private static MatchResult proposed(MatchLine line, MatchFacts facts) {
        SureSigns found = new SureSigns(line.texts().words(), surePayer(line, facts), facts);
        Map<UUID, Set<Sign>> signs = found.signs();
        MatchResult result;
        if (found.isSure()) {
            Map.Entry<UUID, Set<Sign>> one = signs.entrySet().iterator().next();
            result = new MatchResult(LineState.MATCHED, one.getKey(), List.copyOf(one.getValue()), List.of(), null);
        } else {
            List<Suggestion> suggestions = best(signs.isEmpty() ? weakSigns(line, facts) : signs, line, facts);
            result = new MatchResult(suggestions.isEmpty() ? LineState.NO_MATCH : LineState.CHECK, null, List.of(), suggestions, null);
        }
        Stream<UUID> flats = result.flatId() != null ? Stream.of(result.flatId()) : result.suggestions().stream().map(Suggestion::flatId);
        KnownPayment near = flats.flatMap(f -> near(line, new Part(f, line.amount()), facts)).min(closest(line)).orElse(null);
        return near == null ? result : check(result, new Known(near, Why.SAME_FLAT_AMOUNT_NEAR));
    }

    /** The flat of a remembered UPI ID that is a sure sign, or null. */
    private static UUID surePayer(MatchLine line, MatchFacts facts) {
        List<Remembered> payer = facts.rememberedUpiId(line.texts().upiId());
        boolean sure = isSure(payer, flat -> facts.flat(flat) == null ? null : facts.flat(flat).occupancyChanged());
        return sure && facts.flat(payer.getFirst().flatId()) != null ? payer.getFirst().flatId() : null;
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

    /** AC-8.4. A change on the day of the last use counts: who left that day may pay for another flat now. */
    private static boolean isOld(Remembered r, MatchFacts facts) {
        FlatFacts flat = facts.flat(r.flatId());
        return flat != null && isOld(r, flat.occupancyChanged());
    }

    private static boolean isOld(Remembered r, LocalDate changed) {
        return changed != null && !changed.isBefore(r.lastUsedOn());
    }

    /**
     * D-10: whether a remembered UPI ID is a sure sign: it paid for one flat only, and nobody of that flat changed since.
     *
     * @param occupancyChanged the day an owner or tenant of the flat last started or ended, or null
     */
    public static boolean isSure(List<Remembered> payer, Function<UUID, LocalDate> occupancyChanged) {
        return payer.size() == 1 && !isOld(payer.getFirst(), occupancyChanged.apply(payer.getFirst().flatId()));
    }

    private static void add(Map<UUID, Set<Sign>> signs, UUID flat, Sign sign) {
        signs.computeIfAbsent(flat, k -> EnumSet.noneOf(Sign.class)).add(sign);
    }

    /** A flat with a sure sign first (Y-4), then most signs, then by label. When too many flats owe the amount for it to be a sign, it still puts those that do before the others (D-9). */
    private static List<Suggestion> best(Map<UUID, Set<Sign>> signs, MatchLine line, MatchFacts facts) {
        Set<UUID> same = facts.owingIds(line.amount());
        Set<UUID> owing = same.size() <= MOST_WITH_SAME_DUES ? Set.of() : same;
        return signs.keySet().stream().sorted(Comparator.comparing((UUID f) -> signs.get(f).stream().noneMatch(Sign::isSure)).thenComparingInt(f -> -signs.get(f).size()).thenComparing(f -> !owing.contains(f)).thenComparing(facts.byLabel()))
                .limit(MOST_SUGGESTIONS).map(f -> new Suggestion(f, List.copyOf(signs.get(f)))).toList();
    }

    private static String withoutBills(MatchLine line) {
        return LineTexts.BILL.matcher(line.texts().words()).replaceAll("|");
    }

    private static Stream<KnownPayment> near(MatchLine line, Part part, MatchFacts facts) {
        return facts.ofFlat(part.flatId()).stream().filter(p -> isOther(p, line) && !isOfSameStatement(p, line) && p.amount().compareTo(part.amount()) == 0 && days(line, p) <= NEAR_DAYS);
    }

    private static long days(MatchLine line, KnownPayment p) {
        return days(line, p.receivedOn());
    }

    private static long days(MatchLine line, LocalDate day) {
        return Math.abs(ChronoUnit.DAYS.between(line.date(), day));
    }

    private static Comparator<KnownPayment> closest(MatchLine line) {
        return Comparator.comparingLong((KnownPayment p) -> days(line, p)).thenComparing(BY_RECEIPT);
    }
}
