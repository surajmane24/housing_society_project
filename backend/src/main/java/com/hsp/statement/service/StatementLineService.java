package com.hsp.statement.service;

import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.TextRules;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.LineChangeRequest;
import com.hsp.statement.dto.LineFlatsRequest;
import com.hsp.statement.dto.LineFlatsRequest.FlatShare;
import com.hsp.statement.dto.SetAsideRequest;
import com.hsp.statement.dto.StatementLineItem;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.entity.PartStatus;
import com.hsp.statement.entity.ReceivedFromSource;
import com.hsp.statement.entity.SetAsideReason;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.matching.MatchFacts;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLineRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/**
 * What a person decides about a line (US-6): a flat, a split, a reference, a name, "not now", aside and back. Each change is one transaction with the version he saw, and the
 * line and every line with the same reference are matched again in it (13.4). A line that waits in a record run leaves the run with the change: what is recorded is what was
 * confirmed.
 */
@Service
public class StatementLineService {

    private static final Set<LineState> OPEN = Set.of(LineState.MATCHED, LineState.CHECK, LineState.NO_MATCH);
    private static final Set<LineState> OPEN_OR_DATE = Set.of(LineState.MATCHED, LineState.CHECK, LineState.NO_MATCH, LineState.DATE_NOT_ALLOWED);

    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;
    private final BankStatementRepository statements;
    private final StatementMatchService matching;
    private final StatementLineViews views;
    private final LineChanges changes;
    private final FlatBillingFacts flats;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final Clock clock;

    public StatementLineService(StatementLineRepository lines, StatementLinePartRepository parts, BankStatementRepository statements, StatementMatchService matching, StatementLineViews views,
            LineChanges changes, FlatBillingFacts flats, CallerCheck callers, AuditLog audit, Clock clock) {
        this.lines = lines;
        this.parts = parts;
        this.statements = statements;
        this.matching = matching;
        this.views = views;
        this.changes = changes;
        this.flats = flats;
        this.callers = callers;
        this.audit = audit;
        this.clock = clock;
    }

    /** E14 (AC-6.2, AC-6.3). */
    public StatementLineItem choose(CurrentUser caller, UUID id, LineFlatsRequest request) {
        return change(caller, id, request.version(), OPEN, line -> {
            check(line, request.parts());
            List<StatementLinePart> own = parts.findOfLines(List.of(id));
            takeBack(own);
            int no = own.stream().mapToInt(StatementLinePart::getPartNo).max().orElse(0);
            for (FlatShare p : request.parts()) {
                parts.save(new StatementLinePart(id, ++no, p.flatId(), p.amount().setScale(2)));
            }
            line.chosen(caller.memberId(), clock.instant());
        });
    }

    /** E15: back to what HSP suggests. */
    public StatementLineItem forgetChoice(CurrentUser caller, UUID id, Long version) {
        return change(caller, id, version, OPEN, line -> {
            takeBack(parts.findOfLines(List.of(id)));
            line.notChosen();
        });
    }

    /** E16 (AC-6.4, D-11). */
    public StatementLineItem change(CurrentUser caller, UUID id, LineChangeRequest request) {
        return change(caller, id, request.version(), OPEN, line -> {
            if (request.reference() != null) {
                String typed = request.reference().isEmpty() || request.reference().equals(line.getReference()) ? null : request.reference();
                if (typed != null && lines.findWithReferenceKey(line.getBankAccountId(), List.of(ReferenceKey.key(typed))).stream().anyMatch(o -> !o.id().equals(id) && o.state() != LineState.SET_ASIDE)) {
                    throw new HspException(ErrorCode.LINE_REFERENCE_ON_OTHER_LINE, "The reference stands on another line of the bank account");
                }
                line.referenceTyped(typed);
            }
            if (request.receivedFrom() != null) {
                String name = request.receivedFrom();
                if (!name.isEmpty() && TextRules.length(name) < 2) {
                    throw new ValidationFailedException("1 field(s) are invalid", List.of(FieldViolation.size("receivedFrom", 2, 100)));
                }
                boolean printed = line.getPayerName() != null && MatchFacts.nameKey(line.getPayerName()).equals(MatchFacts.nameKey(name));
                line.receivedFrom(name.isEmpty() ? null : name, name.isEmpty() ? null : printed ? ReceivedFromSource.BANK_TEXT : ReceivedFromSource.TYPED);
            }
            if (request.hold() != null) {
                line.hold(request.hold());
            }
        });
    }

    /** E17 (AC-6.6, A-5). A choice is kept for the day the line is brought back. */
    public StatementLineItem setAside(CurrentUser caller, UUID id, SetAsideRequest request) {
        String note = request.reason() == SetAsideReason.OTHER || request.note() != null && !request.note().isBlank() ? ReasonRules.require("note", request.note()) : null;
        return change(caller, id, request.version(), OPEN_OR_DATE, line -> {
            line.setAside(request.reason(), note, caller.memberId(), clock.instant());
            audit.record(AuditAction.STATEMENT_LINE_SET_ASIDE, caller.societyId(), new AuditLog.Target("statement_line", id), Map.of("reason", request.reason().name()));
        });
    }

    /** E18. */
    public StatementLineItem bringBack(CurrentUser caller, UUID id, Long version) {
        return change(caller, id, version, Set.of(LineState.SET_ASIDE), line -> {
            line.broughtBack();
            audit.record(AuditAction.STATEMENT_LINE_BROUGHT_BACK, caller.societyId(), new AuditLog.Target("statement_line", id), Map.of());
        });
    }

    /** E10 (AC-10.3): with its lines and their texts. Not when money was recorded from it. */
    public void deleteStatement(CurrentUser caller, UUID id, Long version) {
        changes.run(() -> {
            changes.lock(caller.societyId());
            callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
            BankStatement statement = statements.findById(id).orElseThrow(() -> new NotFoundException("Statement not found"));
            statement.requireVersion(version);
            List<StatementLine> all = lines.findByStatementId(id);
            if (all.stream().anyMatch(l -> l.getRecordedAmount().signum() > 0)) {
                throw new HspException(ErrorCode.STATEMENT_HAS_RECORDED_LINES, "Payments were recorded from the statement");
            }
            List<String> references = all.stream().map(StatementLine::usedReference).toList();
            MatchFactsLoader.inSteps(all.stream().map(StatementLine::getId).toList(), some -> takeBack(parts.findOfLines(some)));
            all.forEach(l -> l.forgetTexts(clock.instant()));
            lines.deleteAll(all);
            statements.delete(statement);
            lines.flush();
            matching.rematchWithTwins(statement.getBankAccountId(), List.of(), references);
            audit.record(AuditAction.STATEMENT_DELETED, caller.societyId(), new AuditLog.Target("bank_statement", id), Map.of("lines", all.size()));
            return null;
        });
    }

    private StatementLineItem change(CurrentUser caller, UUID id, Long version, Set<LineState> allowed, Consumer<StatementLine> work) {
        return changes.run(() -> {
            changes.lock(caller.societyId());
            callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
            StatementLine line = lines.findById(id).orElseThrow(() -> new NotFoundException("Statement line not found"));
            line.requireVersion(version);
            if (!allowed.contains(line.getState())) {
                throw new HspException(ErrorCode.LINE_NOT_OPEN, "The line is " + line.getState());
            }
            List<String> references = new ArrayList<>();
            references.add(line.usedReference());
            line.leaveRun();
            work.accept(line);
            references.add(line.usedReference());
            lines.forceIncrementVersion(line); // also when nothing of the row changed: the other person must see that somebody was here
            lines.flush();
            matching.rematchWithTwins(line.getBankAccountId(), List.of(line), references);
            lines.flush();
            return views.of(line);
        });
    }

    private void takeBack(List<StatementLinePart> own) {
        parts.deleteAll(own.stream().filter(p -> p.getStatus() == PartStatus.PLANNED).toList());
        parts.flush(); // before new parts are added
    }

    private void check(StatementLine line, List<FlatShare> shares) {
        Set<UUID> live = flats.refs(shares.stream().map(FlatShare::flatId).toList()).keySet();
        Set<UUID> seen = new HashSet<>();
        List<FieldViolation> problems = new ArrayList<>();
        for (int i = 0; i < shares.size(); i++) {
            UUID flat = shares.get(i).flatId();
            if (!live.contains(flat)) {
                problems.add(new FieldViolation("parts[" + i + "].flatId", "validation.flatNotFound"));
            } else if (!seen.add(flat)) {
                problems.add(new FieldViolation("parts[" + i + "].flatId", "validation.duplicate"));
            }
        }
        if (!problems.isEmpty()) {
            throw new ValidationFailedException(problems.size() + " field(s) are invalid", problems);
        }
        BigDecimal sum = shares.stream().map(FlatShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(line.openAmount()) != 0) {
            throw new HspException(ErrorCode.LINE_PARTS_SUM, "The parts do not add up").with("open", line.openAmount().toPlainString()).with("sum", sum.toPlainString());
        }
    }
}
