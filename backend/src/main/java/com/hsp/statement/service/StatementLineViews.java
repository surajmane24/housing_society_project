package com.hsp.statement.service;

import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.service.DuesListService;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.FlatRef;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.statement.dto.LineEffect;
import com.hsp.statement.dto.LineKnown;
import com.hsp.statement.dto.LineNeed;
import com.hsp.statement.dto.LinePart;
import com.hsp.statement.dto.LineReason;
import com.hsp.statement.dto.LineSetAside;
import com.hsp.statement.dto.LineSuggestion;
import com.hsp.statement.dto.StatementFlat;
import com.hsp.statement.dto.StatementLineItem;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.LineReadiness;
import com.hsp.statement.matching.LineTexts;
import com.hsp.statement.matching.MatchResult.Known;
import com.hsp.statement.matching.MatchResult.Suggestion;
import com.hsp.statement.matching.Sign;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.service.ReadyPayments.Planned;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Lines as the screen shows them: what they stand for now, in few questions for a whole page. */
@Component
@Transactional(readOnly = true)
class StatementLineViews {

    private static final Comparator<StatementLine> IN_ORDER = Comparator.comparing(StatementLine::getTxnDate).thenComparing(StatementLine::getRowNo).thenComparing(StatementLine::getId);

    private final StatementLinePartRepository parts;
    private final StatementLineRepository lines;
    private final ReadyPayments ready;
    private final FlatBillingFacts flats;
    private final DuesListService dues;
    private final PaymentQueryService payments;
    private final ResidentAccessService people;
    private final JsonMapper json;

    StatementLineViews(StatementLinePartRepository parts, StatementLineRepository lines, ReadyPayments ready, FlatBillingFacts flats, DuesListService dues, PaymentQueryService payments,
            ResidentAccessService people, JsonMapper json) {
        this.parts = parts;
        this.lines = lines;
        this.ready = ready;
        this.flats = flats;
        this.dues = dues;
        this.payments = payments;
        this.people = people;
        this.json = json;
    }

    StatementLineItem of(StatementLine line) {
        return of(List.of(line)).getFirst();
    }

    /** At most one page of lines, of one statement. */
    List<StatementLineItem> of(List<StatementLine> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        Map<UUID, StoredMatch> matches = page.stream().collect(Collectors.toMap(StatementLine::getId, l -> l.getMatch() == null ? StoredMatch.NONE : json.readValue(l.getMatch(), StoredMatch.class)));
        Map<UUID, List<StatementLinePart>> own = parts.findOfLines(page.stream().map(StatementLine::getId).toList()).stream().collect(Collectors.groupingBy(StatementLinePart::getLineId));
        Set<UUID> flatIds = new HashSet<>();
        page.forEach(l -> flatIds.add(l.getFlatId()));
        own.values().forEach(ps -> ps.forEach(p -> flatIds.add(p.getFlatId())));
        matches.values().forEach(m -> m.suggestions().forEach(s -> flatIds.add(s.flatId())));
        flatIds.remove(null);
        Map<UUID, FlatRef> refs = flats.refs(flatIds);
        Map<UUID, LivePayment> paid = new HashMap<>();
        MatchFactsLoader.inSteps(Stream.concat(own.values().stream().flatMap(List::stream).map(StatementLinePart::getPaymentId), matches.values().stream().map(m -> m.known() == null ? null : m.known().paymentId()))
                .filter(Objects::nonNull).distinct().toList(), some -> payments.byIds(some).forEach(p -> paid.put(p.id(), p)));
        Map<UUID, StatementLine> others = lines.findAllById(matches.values().stream().map(StoredMatch::known).filter(k -> k != null && k.lineId() != null).map(Known::lineId).distinct().toList()).stream()
                .collect(Collectors.toMap(StatementLine::getId, Function.identity()));
        Map<UUID, MemberSummary> names = people.summaries(page.stream().flatMap(l -> Stream.of(l.getChosenByMemberId(), l.getSetAsideByMemberId())).filter(Objects::nonNull).distinct().toList(), false);
        Map<UUID, LineEffect> effects = effects(page, own);
        return page.stream().map(l -> {
            StoredMatch m = matches.get(l.getId());
            List<StatementLinePart> ps = own.getOrDefault(l.getId(), List.of());
            LineTexts texts = LineTexts.of(l.getBankText(), l.getReference());
            return new StatementLineItem(l.getId(), l.getVersion(), l.getRowNo(), l.getTxnDate(), l.getAmount(), l.openAmount(), l.getReference(), l.getReferenceTyped(), l.getBankText(), l.getPayerName(),
                    l.getUpiId(), l.getTextsRemovedAt() != null, l.getKind(), l.getMode(), l.getState(), flat(l.getFlatId(), refs), reasons(m.reasons(), l.getFlatId(), refs, texts),
                    m.suggestions().stream().map(s -> suggestion(s, refs, texts)).toList(), ps.stream().map(p -> part(p, refs, paid)).toList(), name(names, l.getChosenByMemberId()), effects.get(l.getId()),
                    known(m.known(), paid, others), l.getReceivedFrom(), l.getReceivedFromSource(), needs(l, ps), ReadyPayments.isTicked(l), l.isHold(),
                    l.getKind() == LineKind.CHEQUE ? texts.chequeNumbers().stream().sorted().findFirst().orElse(null) : null, setAside(l, names), l.getLastFailure());
        }).toList();
    }

    /** For a line with one flat; the parts of a split are not worked out. */
    private Map<UUID, LineEffect> effects(List<StatementLine> page, Map<UUID, List<StatementLinePart>> own) {
        List<StatementLine> matched = page.stream().filter(l -> l.getState() == LineState.MATCHED && l.getFlatId() != null).toList();
        Map<UUID, LineEffect> out = new HashMap<>();
        if (matched.isEmpty()) {
            return out;
        }
        Map<UUID, BigDecimal> now = dues.outstandingByFlat();
        Map<UUID, List<Planned>> byFlat = ready.of(matched.stream().map(StatementLine::getStatementId).distinct().toList()).payments().stream().collect(Collectors.groupingBy(Planned::flatId));
        Map<UUID, StatementLine> before = lines.findAllById(byFlat.values().stream().flatMap(List::stream).filter(p -> matched.stream().anyMatch(l -> l.getFlatId().equals(p.flatId()))).map(Planned::lineId).distinct().toList())
                .stream().collect(Collectors.toMap(StatementLine::getId, Function.identity()));
        for (StatementLine l : matched) {
            BigDecimal owed = now.getOrDefault(l.getFlatId(), BigDecimal.ZERO.setScale(2));
            BigDecimal earlier = byFlat.getOrDefault(l.getFlatId(), List.of()).stream().filter(p -> IN_ORDER.compare(before.get(p.lineId()), l) < 0).map(Planned::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            LineReadiness.Effect e = LineReadiness.effect(owed.subtract(earlier), l.openAmount());
            out.put(l.getId(), new LineEffect(owed, e.kind(), e.amount()));
        }
        return out;
    }

    private static List<LineNeed> needs(StatementLine l, List<StatementLinePart> own) {
        List<LineNeed> out = new ArrayList<>();
        if (l.getKind() != LineKind.TRANSFER || !Set.of(LineState.MATCHED, LineState.CHECK, LineState.NO_MATCH).contains(l.getState())) {
            return out;
        }
        boolean flat = l.getFlatId() != null || own.stream().anyMatch(p -> p.getStatus() == PartStatus.PLANNED);
        if (!flat) {
            out.add(LineNeed.FLAT);
        }
        if (l.usedReference() == null) {
            out.add(LineNeed.REFERENCE);
        }
        if (flat && l.getReceivedFrom() == null) {
            out.add(LineNeed.RECEIVED_FROM);
        }
        return out;
    }

    private static StatementFlat flat(UUID id, Map<UUID, FlatRef> refs) {
        return id == null ? null : new StatementFlat(id, refs.containsKey(id) ? refs.get(id).label() : null);
    }

    private static LinePart part(StatementLinePart p, Map<UUID, FlatRef> refs, Map<UUID, LivePayment> paid) {
        LivePayment payment = p.getPaymentId() == null ? null : paid.get(p.getPaymentId());
        StatementFlat flat = flat(p.getFlatId(), refs);
        return new LinePart(flat.label() == null && payment != null ? new StatementFlat(flat.id(), payment.flatLabel()) : flat, p.getAmount(), p.getStatus(), payment == null ? null : payment.receiptNumber(),
                p.getPaymentId());
    }

    private static LineSuggestion suggestion(Suggestion s, Map<UUID, FlatRef> refs, LineTexts texts) {
        return new LineSuggestion(flat(s.flatId(), refs), reasons(s.reasons(), s.flatId(), refs, texts));
    }

    private static List<LineReason> reasons(List<Sign> signs, UUID flatId, Map<UUID, FlatRef> refs, LineTexts texts) {
        String label = flatId != null && refs.containsKey(flatId) ? refs.get(flatId).label() : null;
        return signs.stream().map(s -> new LineReason(s, switch (s) {
            case FLAT_LABEL -> label;
            case FLAT_NUMBER -> label == null ? null : label.substring(label.indexOf('-') + 1);
            case BILL_NUMBER -> texts.billNumbers().size() == 1 ? texts.billNumbers().iterator().next() : null; // with several it is not said which
            case REMEMBERED_UPI, NAME, AMOUNT, REMEMBERED_NAME, REMEMBERED_SEVERAL, REMEMBERED_OLD, TEXT_NOT_CLEAR, MONEY_BACK -> null;
        })).toList();
    }

    private static LineKnown known(Known k, Map<UUID, LivePayment> paid, Map<UUID, StatementLine> others) {
        if (k == null) {
            return null;
        }
        LivePayment p = k.paymentId() == null ? null : paid.get(k.paymentId());
        StatementLine o = k.lineId() == null ? null : others.get(k.lineId());
        return new LineKnown(k.why(), k.paymentId(), p == null ? null : p.receiptNumber(), p == null ? null : p.flatLabel(), p == null ? null : p.amount(), p == null ? null : p.receivedOn(),
                o == null ? null : new LineKnown.OtherLine(o.getId(), o.getStatementId(), o.getTxnDate(), o.getRowNo()));
    }

    private static LineSetAside setAside(StatementLine l, Map<UUID, MemberSummary> names) {
        return l.getSetAsideReason() == null ? null : new LineSetAside(l.getSetAsideReason(), l.getSetAsideNote(), name(names, l.getSetAsideByMemberId()), l.getSetAsideAt());
    }

    private static String name(Map<UUID, MemberSummary> names, UUID member) {
        return member == null || !names.containsKey(member) ? null : names.get(member).name();
    }
}
