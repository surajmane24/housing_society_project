package com.hsp.statement.service;

import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.LineMatcher;
import com.hsp.statement.matching.LineTexts;
import com.hsp.statement.matching.MatchFacts;
import com.hsp.statement.matching.MatchLine;
import com.hsp.statement.matching.MatchLine.Part;
import com.hsp.statement.matching.MatchResult;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Works out again what the lines that are not done are for (D-7, AC-4.7, AC-5.8), with the data as it is now, and saves only what changed. "Already recorded" is not final
 * (A-4). A choice of a person stays. Nothing is recorded here.
 */
@Service
public class StatementMatchService {

    /** The states that are worked out; the other two are final until a person or a reversal opens the line. */
    static final Set<LineState> WORKED_OUT = Collections.unmodifiableSet(EnumSet.complementOf(EnumSet.of(LineState.RECORDED, LineState.SET_ASIDE)));

    private final BankStatementRepository statements;
    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;
    private final MatchFactsLoader loader;
    private final FlatBillingFacts flats;
    private final CallerCheck callers;
    private final LineChanges changes;
    private final JsonMapper json;

    public StatementMatchService(BankStatementRepository statements, StatementLineRepository lines, StatementLinePartRepository parts, MatchFactsLoader loader, FlatBillingFacts flats, CallerCheck callers,
            LineChanges changes, JsonMapper json) {
        this.statements = statements;
        this.lines = lines;
        this.parts = parts;
        this.loader = loader;
        this.flats = flats;
        this.callers = callers;
        this.changes = changes;
        this.json = json;
    }

    /** E11: when the statement is opened and before a run. */
    public void match(CurrentUser caller, UUID statementId) {
        changes.run(() -> {
            changes.lock(caller.societyId());
            callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
            BankStatement statement = statements.findById(statementId).orElseThrow(() -> new NotFoundException("Statement not found"));
            rematch(statement.getBankAccountId(), lines.findByStatementIdAndStateIn(statementId, WORKED_OUT));
            return null;
        });
    }

    /** These lines and every other open line with one of these references: what they are depends on each other (13.2). Under {@link LineChanges#lock}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rematchWithTwins(UUID bankAccountId, Collection<StatementLine> of, Collection<String> references) {
        Map<UUID, StatementLine> all = new HashMap<>();
        of.stream().filter(l -> WORKED_OUT.contains(l.getState())).forEach(l -> all.put(l.getId(), l));
        MatchFactsLoader.inSteps(references.stream().filter(Objects::nonNull).map(ReferenceKey::key).distinct().toList(),
                some -> lines.findOpenWithReferenceKey(bankAccountId, some, WORKED_OUT).forEach(l -> all.putIfAbsent(l.getId(), l)));
        rematch(bankAccountId, all.values());
    }

    private void rematch(UUID bankAccountId, Collection<StatementLine> of) {
        if (of.isEmpty()) {
            return;
        }
        Map<UUID, List<StatementLinePart>> own = partsOf(of);
        Map<UUID, MatchLine> in = new HashMap<>();
        of.forEach(l -> in.put(l.getId(), matchLine(l, own.getOrDefault(l.getId(), List.of()))));
        MatchFacts facts = loader.load(bankAccountId, in.values());
        Map<UUID, MatchResult> results = new HashMap<>();
        in.forEach((id, l) -> results.put(id, LineMatcher.match(l, facts)));
        Set<UUID> named = new java.util.HashSet<>();
        in.forEach((id, l) -> named.addAll(flatsOf(l, results.get(id))));
        Map<UUID, String> owners = new HashMap<>();
        MatchFactsLoader.inSteps(named, some -> owners.putAll(flats.primaryOwners(some)));
        of.forEach(l -> apply(l, results.get(l.getId()), flatsOf(in.get(l.getId()), results.get(l.getId())), owners));
    }

    Map<UUID, List<StatementLinePart>> partsOf(Collection<StatementLine> of) {
        Map<UUID, List<StatementLinePart>> out = new HashMap<>();
        MatchFactsLoader.inSteps(of.stream().filter(l -> l.getChosenAt() != null || l.getRunId() != null).map(StatementLine::getId).toList(),
                some -> parts.findOfLines(some).forEach(p -> out.computeIfAbsent(p.getLineId(), k -> new ArrayList<>()).add(p)));
        return out;
    }

    /** What is still to be placed: after one payment of a split was reversed only that part (AC-9.3). */
    static MatchLine matchLine(StatementLine l, List<StatementLinePart> own) {
        List<Part> chosen = l.getChosenAt() == null ? List.of() : own.stream().filter(p -> p.getStatus() == PartStatus.PLANNED).map(p -> new Part(p.getFlatId(), p.getAmount())).toList();
        UUID reversed = !chosen.isEmpty() ? null : own.stream().filter(p -> p.getStatus() == PartStatus.REVERSED_MISTAKE).max(Comparator.comparing(StatementLinePart::getPartNo)).map(StatementLinePart::getPaymentId).orElse(null);
        return new MatchLine(l.getId(), l.getStatementId(), l.getTxnDate(), l.openAmount(), LineTexts.of(l.getBankText(), l.getReference()), l.getReferenceTyped(), chosen,
                chosen.isEmpty() ? null : l.getChosenAt(), reversed);
    }

    private static List<UUID> flatsOf(MatchLine l, MatchResult r) {
        return !l.chosen().isEmpty() ? l.chosen().stream().map(Part::flatId).toList() : r.flatId() == null ? List.of() : List.of(r.flatId());
    }

    /**
     * Without a typed name "received from" is the main owner (D-11). For a split it is shown with the owner of the first flat, and each payment gets the owner of its own flat: a
     * name of one flat is not printed on the receipt of another. One flat without an owner, and a person types the name.
     */
    void apply(StatementLine l, MatchResult r, List<UUID> named, Map<UUID, String> owners) {
        String owner = named.isEmpty() || !owners.keySet().containsAll(named) ? null : owners.get(named.getFirst());
        StoredMatch now = StoredMatch.of(r);
        String stored = l.getMatch() != null && now.equals(json.readValue(l.getMatch(), StoredMatch.class)) ? l.getMatch() : json.writeValueAsString(now); // jsonb gives the text back in another form
        l.matched(r.state(), r.flatId(), stored, r.known() == null ? null : r.known().paymentId(), owner);
    }
}
