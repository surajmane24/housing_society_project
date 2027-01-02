package com.hsp.statement.matching;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.paging.FlatLabelOrder;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Everything of the society that {@link LineMatcher} needs, read once for all lines of a statement and made ready to look up (5,000 lines, 2,000 flats).
 */
public final class MatchFacts {

    /**
     * A live flat.
     *
     * @param dues what it owes now; zero when it owes nothing
     * @param names its current owners and tenants
     * @param occupancyChanged the last day an owner or tenant started or ended, or null
     */
    public record FlatFacts(UUID id, String wing, String number, BigDecimal dues, List<String> names, LocalDate occupancyChanged) {
        String label() {
            return wing + "-" + number;
        }
    }

    /**
     * A live payment.
     *
     * @param lineId the line of a statement it was recorded from, or null for a payment that a person typed
     * @param statementId the statement of that line, or null
     */
    public record KnownPayment(UUID id, UUID flatId, String receiptNumber, BigDecimal amount, LocalDate receivedOn, PaymentMode mode, String reference, String chequeNumber, Instant recordedAt, UUID lineId,
            UUID statementId) {}

    /**
     * A live line of the same bank account whose reference (the typed one first) is the same as this one or alike.
     *
     * @param rowNumber of its statement
     * @param paymentId null when nothing was recorded from it
     * @param setAside then it is no reason to ask
     */
    public record Twin(UUID lineId, UUID statementId, LocalDate date, int rowNumber, UUID paymentId, boolean setAside) {}

    /** "This payer pays for this flat" (US-8). */
    public record Remembered(UUID flatId, LocalDate lastUsedOn) {}

    private final LocalDate today;
    private final Map<UUID, FlatFacts> flats;
    private final FlatWords labels;
    private final FlatWords numbers;
    private final FlatWords names;
    private final Map<BigDecimal, List<FlatFacts>> dues;
    private final Map<BigDecimal, Set<UUID>> owingIds;
    /** The place of each flat in the order of the labels. */
    private final Map<UUID, Integer> places;
    private final Map<String, UUID> liveBills;
    /** The flats of these bills by the last part of the number, {@code 000123}. */
    private final Map<String, Set<UUID>> billEndings;
    private final Set<String> wings;
    private final Map<String, List<KnownPayment>> byReference;
    private final Map<String, List<KnownPayment>> byCheque;
    private final Map<UUID, List<KnownPayment>> byFlat;
    private final Map<String, List<Remembered>> upiIds;
    private final Map<String, List<Remembered>> payerNames;
    private final Map<String, List<Twin>> twins;

    /**
     * @param liveBills number of a live bill, written {@code 2026-27/000123}, to its flat: those that the texts name, whole or only by the last part
     * @param payments live payments: with a reference or cheque number of the lines, and those of the flats near the dates of the lines
     * @param upiIds by the UPI ID in small letters, as {@link LineTexts#upiId}
     * @param payerNames by {@link #nameKey}
     * @param twins by {@link ReferenceKey#key}: every line of the bank account whose reference has the key of the reference of a line, also that line itself
     */
    public MatchFacts(LocalDate today, Collection<FlatFacts> flats, Map<String, UUID> liveBills, Collection<KnownPayment> payments, Map<String, List<Remembered>> upiIds, Map<String, List<Remembered>> payerNames,
            Map<String, List<Twin>> twins) {
        this.today = today;
        this.labels = new FlatWords();
        this.numbers = new FlatWords();
        this.names = new FlatWords();
        this.dues = new HashMap<>();
        this.flats = flats.stream().collect(Collectors.toMap(FlatFacts::id, f -> f));
        this.liveBills = Map.copyOf(liveBills);
        this.billEndings = liveBills.entrySet().stream().filter(b -> this.flats.containsKey(b.getValue()))
                .collect(Collectors.groupingBy(b -> b.getKey().substring(b.getKey().indexOf('/') + 1), Collectors.mapping(Map.Entry::getValue, Collectors.toSet())));
        this.wings = flats.stream().map(f -> lower(f.wing())).collect(Collectors.toSet());
        this.upiIds = Map.copyOf(upiIds);
        this.payerNames = Map.copyOf(payerNames);
        this.twins = Map.copyOf(twins);
        for (FlatFacts f : flats) {
            labelForms(f).forEach(form -> labels.add(form, f));
            numbers.add(f.number(), f);
            f.names().stream().map(MatchFacts::nameKey).filter(n -> !n.isEmpty()).distinct().forEach(n -> names.add(n, f));
            if (f.dues().signum() > 0) {
                dues.computeIfAbsent(f.dues().stripTrailingZeros(), k -> new ArrayList<>()).add(f);
            }
        }
        // worked out once: a line with the amount that every flat owes would do it again for 2,000 flats (T-18)
        this.owingIds = new HashMap<>();
        dues.forEach((amount, owing) -> owingIds.put(amount, owing.stream().map(FlatFacts::id).collect(Collectors.toUnmodifiableSet())));
        this.places = new HashMap<>();
        flats.stream().sorted(Comparator.comparing(FlatFacts::label, FlatLabelOrder.NATURAL)).forEach(f -> places.put(f.id(), places.size()));
        byReference = byReference(payments);
        byCheque = byCheque(payments);
        byFlat = byFlat(payments);
    }

    /** The same society with other payments and twins; what was made ready for the flats is used again. */
    public MatchFacts with(Collection<KnownPayment> payments, Map<String, List<Twin>> sameReference) {
        return new MatchFacts(this, payments, sameReference);
    }

    private MatchFacts(MatchFacts society, Collection<KnownPayment> payments, Map<String, List<Twin>> sameReference) {
        this.today = society.today;
        this.flats = society.flats;
        this.labels = society.labels;
        this.numbers = society.numbers;
        this.names = society.names;
        this.dues = society.dues;
        this.owingIds = society.owingIds;
        this.places = society.places;
        this.liveBills = society.liveBills;
        this.billEndings = society.billEndings;
        this.wings = society.wings;
        this.upiIds = society.upiIds;
        this.payerNames = society.payerNames;
        this.twins = Map.copyOf(sameReference);
        this.byReference = byReference(payments);
        this.byCheque = byCheque(payments);
        this.byFlat = byFlat(payments);
    }

    private static Map<String, List<KnownPayment>> byReference(Collection<KnownPayment> payments) {
        return payments.stream().filter(p -> p.reference() != null).collect(Collectors.groupingBy(p -> ReferenceKey.key(p.reference())));
    }

    private static Map<String, List<KnownPayment>> byCheque(Collection<KnownPayment> payments) {
        return payments.stream().filter(p -> p.mode() == PaymentMode.CHEQUE && p.chequeNumber() != null).collect(Collectors.groupingBy(KnownPayment::chequeNumber));
    }

    private static Map<UUID, List<KnownPayment>> byFlat(Collection<KnownPayment> payments) {
        return payments.stream().collect(Collectors.groupingBy(KnownPayment::flatId));
    }

    public Set<UUID> flatIds() {
        return flats.keySet();
    }

    /** D-8: {@code A-302} and {@code A/302}; {@code A302} and {@code A 302} only when a letter meets a digit, else {@code 1302} would be flat 302 of wing 1. */
    private static Set<String> labelForms(FlatFacts f) {
        String wing = lower(f.wing());
        String number = lower(f.number());
        boolean joint = Character.isDigit(wing.charAt(wing.length() - 1)) != Character.isDigit(number.charAt(0));
        return joint ? Set.of(wing + "-" + number, wing + "/" + number, wing + number, wing + " " + number) : Set.of(wing + "-" + number, wing + "/" + number);
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /** How names are compared: small letters, single spaces, everything else as it is (E-14). */
    public static String nameKey(String name) {
        return lower(name.strip().replaceAll("\\s+", " "));
    }

    LocalDate today() {
        return today;
    }

    FlatFacts flat(UUID id) {
        return flats.get(id);
    }

    /** Every form of every label (D-8). */
    FlatWords labels() {
        return labels;
    }

    FlatWords numbers() {
        return numbers;
    }

    /** The full names of owners and tenants. */
    FlatWords names() {
        return names;
    }

    List<FlatFacts> owing(BigDecimal amount) {
        return dues.getOrDefault(amount.stripTrailingZeros(), List.of());
    }

    Set<UUID> owingIds(BigDecimal amount) {
        return owingIds.getOrDefault(amount.stripTrailingZeros(), Set.of());
    }

    UUID flatOfLiveBill(String number) {
        return liveBills.get(number);
    }

    /** {@code 000412} beside the bill of another flat (16.5 U-3 b). */
    boolean isLastPartOfAnotherBill(String digits, UUID flat) {
        return billEndings.getOrDefault(digits, Set.of()).stream().anyMatch(f -> !f.equals(flat));
    }

    /** @param code in small letters */
    boolean isWing(String code) {
        return wings.contains(code);
    }

    /** With the same reference or one that is alike (16.9). */
    List<KnownPayment> withReference(String reference) {
        return reference == null ? List.of() : byReference.getOrDefault(ReferenceKey.key(reference), List.of());
    }

    List<Twin> twins(String reference) {
        return reference == null ? List.of() : twins.getOrDefault(ReferenceKey.key(reference), List.of());
    }

    List<KnownPayment> withCheque(String number) {
        return byCheque.getOrDefault(number, List.of());
    }

    List<KnownPayment> ofFlat(UUID flatId) {
        return byFlat.getOrDefault(flatId, List.of());
    }

    List<Remembered> rememberedUpiId(String upiId) {
        return upiId == null ? List.of() : upiIds.getOrDefault(upiId, List.of());
    }

    List<Remembered> rememberedName(String payerName) {
        return payerName == null ? List.of() : payerNames.getOrDefault(nameKey(payerName), List.of());
    }

    /** {@code A-2} before {@code A-10}. */
    Comparator<UUID> byLabel() {
        return Comparator.comparing(places::get);
    }
}
