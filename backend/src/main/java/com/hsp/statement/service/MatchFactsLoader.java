package com.hsp.statement.service;

import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.service.BillQueryService;
import com.hsp.billing.service.DuesListService;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PayerKind;
import com.hsp.statement.entity.RememberedPayer;
import com.hsp.statement.matching.LineTexts;
import com.hsp.statement.matching.MatchFacts;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.matching.MatchFacts.Twin;
import com.hsp.statement.matching.MatchLine;
import com.hsp.statement.repository.RememberedPayerRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLinePartRepository.Origin;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementLineRepository.WithReference;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads what {@code LineMatcher} needs for some lines of one bank account, each thing once, at most {@link ValuesPerCall#MOST} values a question. In two parts, because a
 * record run reads the society once for a step and the payments again for each line, under the billing lock (design 5.5 step 6).
 */
@Component
@Transactional(readOnly = true)
class MatchFactsLoader {

    /** AC-4.5; the rule looks at the same number of days. */
    private static final int NEAR_DAYS = 3;

    private final FlatBillingFacts flats;
    private final DuesListService dues;
    private final BillQueryService bills;
    private final PaymentQueryService payments;
    private final RememberedPayerRepository payers;
    private final PayerKeys payerKeys;
    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;
    private final Clock clock;

    MatchFactsLoader(FlatBillingFacts flats, DuesListService dues, BillQueryService bills, PaymentQueryService payments, RememberedPayerRepository payers, PayerKeys payerKeys,
            StatementLineRepository lines, StatementLinePartRepository parts, Clock clock) {
        this.flats = flats;
        this.dues = dues;
        this.bills = bills;
        this.payments = payments;
        this.payers = payers;
        this.payerKeys = payerKeys;
        this.lines = lines;
        this.parts = parts;
        this.clock = clock;
    }

    MatchFacts load(UUID bankAccountId, Collection<MatchLine> of) {
        MatchFacts society = society(of);
        return withPayments(society, bankAccountId, of, society.flatIds());
    }

    /** Flats, names, dues, bills and remembered payers; no payments and no twins. */
    MatchFacts society(Collection<MatchLine> of) {
        Map<String, UUID> liveBills = new HashMap<>();
        inSteps(of.stream().flatMap(l -> l.texts().billNumbers().stream()).collect(Collectors.toSet()), some -> liveBills.putAll(bills.flatsOfLiveBills(some)));
        inSteps(of.stream().flatMap(l -> l.texts().billEndings().stream()).map(Integer::valueOf).collect(Collectors.toSet()), some -> liveBills.putAll(bills.flatsOfLiveBillsInAnyYear(some)));
        Map<String, List<Remembered>> upiIds = remembered(PayerKind.UPI_ID, of, l -> l.texts().upiId(), t -> t);
        Map<String, List<Remembered>> names = remembered(PayerKind.NAME, of, l -> l.texts().payerName(), MatchFacts::nameKey);
        Map<UUID, LocalDate> changed = new HashMap<>();
        inSteps(Stream.of(upiIds, names).flatMap(m -> m.values().stream()).flatMap(List::stream).map(Remembered::flatId).collect(Collectors.toSet()),
                some -> changed.putAll(flats.lastOccupancyChange(some)));
        Map<UUID, BigDecimal> owed = dues.outstandingByFlat();
        Map<UUID, List<String>> people = flats.payerNames();
        List<FlatFacts> all = flats.allRefs().stream().map(f -> flat(f, owed, people, changed)).toList();
        return new MatchFacts(BusinessTime.today(clock), all, liveBills, List.of(), upiIds, names, Map.of());
    }

    /** The code of a wing has no {@code -}, so the label says which part is which. */
    private static FlatFacts flat(FlatRef f, Map<UUID, BigDecimal> owed, Map<UUID, List<String>> people, Map<UUID, LocalDate> changed) {
        int joint = f.label().indexOf('-');
        return new FlatFacts(f.flatId(), f.label().substring(0, joint), f.label().substring(joint + 1), owed.getOrDefault(f.flatId(), BigDecimal.ZERO), people.getOrDefault(f.flatId(), List.of()),
                changed.get(f.flatId()));
    }

    /** @param nearFlats whose payments near the dates of the lines are read */
    MatchFacts withPayments(MatchFacts society, UUID bankAccountId, Collection<MatchLine> of, Collection<UUID> nearFlats) {
        Map<UUID, LivePayment> found = new HashMap<>();
        Consumer<List<LivePayment>> add = some -> some.forEach(p -> found.put(p.id(), p));
        Set<String> references = of.stream().map(MatchLine::reference).filter(Objects::nonNull).collect(Collectors.toSet());
        inSteps(references, some -> add.accept(payments.liveByReferences(some)));
        inSteps(of.stream().flatMap(l -> chequeNumbers(l.texts())).collect(Collectors.toSet()), some -> add.accept(payments.liveChequesByNumbers(some)));
        if (!of.isEmpty()) {
            LocalDate from = of.stream().map(MatchLine::date).min(LocalDate::compareTo).orElseThrow().minusDays(NEAR_DAYS);
            LocalDate to = of.stream().map(MatchLine::date).max(LocalDate::compareTo).orElseThrow().plusDays(NEAR_DAYS);
            inSteps(nearFlats, some -> add.accept(payments.liveOfFlatsBetween(some, from, to)));
        }
        Map<UUID, Origin> origins = new HashMap<>();
        inSteps(found.keySet(), some -> parts.findOrigins(some).forEach(o -> origins.put(o.paymentId(), o)));
        List<KnownPayment> known = found.values().stream().map(p -> {
            Origin o = origins.get(p.id());
            return new KnownPayment(p.id(), p.flatId(), p.receiptNumber(), p.amount(), p.receivedOn(), p.mode(), p.reference(), p.chequeNumber(), p.recordedAt(), o == null ? null : o.lineId(),
                    o == null ? null : o.statementId());
        }).toList();
        Map<UUID, UUID> paid = origins.values().stream().collect(Collectors.toMap(Origin::lineId, Origin::paymentId, (a, b) -> a.compareTo(b) <= 0 ? a : b));
        List<WithReference> same = new ArrayList<>();
        inSteps(references.stream().map(ReferenceKey::key).collect(Collectors.toSet()), some -> same.addAll(lines.findWithReferenceKey(bankAccountId, some)));
        Map<String, List<Twin>> twins = same.stream().collect(Collectors.groupingBy(l -> ReferenceKey.key(l.reference()),
                Collectors.mapping(l -> new Twin(l.id(), l.statementId(), l.date(), l.rowNumber(), paid.get(l.id()), l.state() == LineState.SET_ASIDE), Collectors.toList())));
        return society.with(known, twins);
    }

    private static Stream<String> chequeNumbers(LineTexts t) {
        return t.paddedChequeNumber() == null ? t.chequeNumbers().stream() : Stream.concat(t.chequeNumbers().stream(), Stream.of(t.paddedChequeNumber()));
    }

    private Map<String, List<Remembered>> remembered(PayerKind kind, Collection<MatchLine> of, Function<MatchLine, String> text, Function<String, String> key) {
        Map<String, String> byKey = new HashMap<>();
        of.stream().map(text).filter(Objects::nonNull).distinct().forEach(t -> byKey.put(payerKeys.of(kind, t), key.apply(t)));
        Map<String, List<Remembered>> out = new HashMap<>();
        inSteps(byKey.keySet(), some -> {
            for (RememberedPayer p : payers.findByPayerKeyIn(some)) {
                out.computeIfAbsent(byKey.get(p.getPayerKey()), k -> new ArrayList<>()).add(new Remembered(p.getFlatId(), p.getLastUsedOn()));
            }
        });
        return out;
    }

    static <T> void inSteps(Collection<T> values, Consumer<List<T>> step) {
        List<T> all = List.copyOf(values);
        for (int i = 0; i < all.size(); i += ValuesPerCall.MOST) {
            step.accept(all.subList(i, Math.min(all.size(), i + ValuesPerCall.MOST)));
        }
    }
}
