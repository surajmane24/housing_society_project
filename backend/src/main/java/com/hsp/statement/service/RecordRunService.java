package com.hsp.statement.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.web.RequestKeys;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.RecordRun;
import com.hsp.statement.dto.RecordRun.LineResult;
import com.hsp.statement.dto.RecordRunRequest;
import com.hsp.statement.dto.RecordSummary;
import com.hsp.statement.dto.RunStop;
import com.hsp.statement.entity.RunOutcome;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.entity.StatementLinePart;
import com.hsp.statement.entity.StatementRecordRun;
import com.hsp.statement.entity.StatementRecordRun.Confirmed;
import com.hsp.statement.matching.MatchFacts;
import com.hsp.statement.matching.MatchLine;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLinePartRepository;
import com.hsp.statement.repository.StatementLinePartRepository.RunPayments;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementRecordRunRepository;
import com.hsp.statement.service.ReadyPayments.Planned;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Limit;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * One press of "Record" (US-7): the ticked lines are put into a run, and the screen moves the run forward step by step. There is no transaction around a step: each line has its
 * own in {@link LineRecorder}, and between two lines the billing lock is free for the others.
 */
@Service
public class RecordRunService {

    private final BankStatementRepository statements;
    private final StatementLineRepository lines;
    private final StatementLinePartRepository parts;
    private final StatementRecordRunRepository runs;
    private final ReadyPayments ready;
    private final StatementMatchService matching;
    private final MatchFactsLoader loader;
    private final LineRecorder recorder;
    private final LineChanges changes;
    private final SocietyWaits waits;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final StatementProperties figures;
    private final Clock clock;

    public RecordRunService(BankStatementRepository statements, StatementLineRepository lines, StatementLinePartRepository parts, StatementRecordRunRepository runs, ReadyPayments ready,
            StatementMatchService matching, MatchFactsLoader loader, LineRecorder recorder, LineChanges changes, SocietyWaits waits, CallerCheck callers, AuditLog audit, StatementProperties figures, Clock clock) {
        this.statements = statements;
        this.lines = lines;
        this.parts = parts;
        this.runs = runs;
        this.ready = ready;
        this.matching = matching;
        this.loader = loader;
        this.recorder = recorder;
        this.changes = changes;
        this.waits = waits;
        this.callers = callers;
        this.audit = audit;
        this.figures = figures;
        this.clock = clock;
    }

    public record Started(RecordRun run, boolean created) {}

    /** E20. */
    public RecordSummary summary(UUID statementId) {
        if (!statements.existsById(statementId)) {
            throw new NotFoundException("Statement not found");
        }
        return summary(ready.of(List.of(statementId)).payments());
    }

    /** The versions of the lines are in the stamp: whatever a person or HSP changed of a line since, the confirmation is shown again. */
    private RecordSummary summary(List<Planned> planned) {
        List<UUID> ids = planned.stream().map(Planned::lineId).distinct().toList();
        Map<UUID, Long> versions = new HashMap<>();
        MatchFactsLoader.inSteps(ids, some -> lines.versions(some).forEach(v -> versions.put(v.id(), v.version())));
        String all = planned.stream().map(p -> p.lineId() + ":" + versions.get(p.lineId()) + ":" + p.partId() + ":" + p.flatId() + ":" + p.amount().toPlainString()).sorted().collect(Collectors.joining(";"));
        return new RecordSummary(planned.size(), ids.size(), planned.stream().map(Planned::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add), (int) planned.stream().map(Planned::flatId).distinct().count(),
                RequestKeys.sha256(all));
    }

    /**
     * E21. The lines are matched once more first, in a transaction of their own: when that changes something the person gets the new figures, and they are true. A line that waits in an
     * older run moves to this one: a run that somebody left behind stops nobody, and only one run at a time records a line.
     */
    public Started start(CurrentUser caller, UUID statementId, String idempotencyKey, RecordRunRequest request) {
        // the key stands for the press and for the figures that were confirmed: the same key with other figures is another press, and its figures are checked
        String hash = RequestKeys.sha256(RequestKeys.parse(idempotencyKey), statementId, request.payments(), request.total().stripTrailingZeros().toPlainString(), request.stamp(), caller.memberId());
        UUID key = UUID.nameUUIDFromBytes(hash.getBytes(StandardCharsets.US_ASCII));
        StatementRecordRun known = runs.findByRequestKey(key).orElse(null);
        if (known == null) {
            matching.match(caller, statementId);
        }
        StatementRecordRun[] mine = new StatementRecordRun[1];
        boolean created = changes.run(() -> {
            changes.lock(caller.societyId());
            callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
            StatementRecordRun before = runs.findByRequestKey(key).orElse(null);
            if (before != null) {
                mine[0] = before;
                return false;
            }
            List<Planned> planned = ready.of(List.of(statementId)).payments();
            if (planned.isEmpty()) {
                throw new HspException(ErrorCode.NOTHING_TO_RECORD, "No line of the statement is ready");
            }
            RecordSummary now = summary(planned);
            if (now.payments() != request.payments() || now.total().compareTo(request.total()) != 0 || !now.stamp().equals(request.stamp())) {
                throw new HspException(ErrorCode.STATEMENT_SELECTION_CHANGED, "The ready lines are not those of the confirmation").with("summary", now);
            }
            StatementRecordRun run = runs.saveAndFlush(new StatementRecordRun(statementId, caller.memberId(), new Confirmed(now.lines(), now.payments(), now.total()), key, hash));
            MatchFactsLoader.inSteps(planned.stream().map(Planned::lineId).distinct().toList(), some -> lines.findAllById(some).forEach(l -> l.joinRun(run.getId())));
            audit.record(AuditAction.STATEMENT_RECORD_STARTED, caller.societyId(), new AuditLog.Target("bank_statement", statementId),
                    Map.of("lines", now.lines(), "payments", now.payments(), "total", now.total().toPlainString()));
            mine[0] = run;
            return true;
        });
        return new Started(view(mine[0], null, List.of()), created);
    }

    /** E23. */
    public RecordRun get(CurrentUser caller, UUID runId) {
        return view(own(caller, runId), null, List.of());
    }

    /** E22: at most {@code hsp.statements.record-step} lines. Asking again is always safe: it goes on with the lines that have no outcome yet. */
    public RecordRun next(CurrentUser caller, UUID runId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A record run must not run inside a transaction: the billing lock would be held to its end");
        }
        StatementRecordRun run = own(caller, runId);
        List<StatementLine> step = lines.findWaiting(runId, Limit.of(figures.recordStep()));
        List<LineResult> results = new ArrayList<>();
        RunStop stopped = null;
        MatchFacts society = step.isEmpty() ? null : loader.society(matchLines(step));
        for (int i = 0; i < step.size() && stopped == null; i++) {
            try {
                results.add(recorder.record(caller, runId, step.get(i).getId(), society));
            } catch (HspException e) {
                if (e.code() != ErrorCode.BILLING_BUSY) {
                    throw e;
                }
                stopped = RunStop.BILLING_BUSY;
            } catch (AccessDeniedException | OptimisticLockingFailureException e) {
                throw e; // the caller may not do it any more, or somebody changes the line again and again: nothing is wrong with the line
            } catch (RuntimeException e) {
                results.add(recorder.fault(runId, step.get(i).getId(), e));
                stopped = RunStop.LINE_FAULT;
            }
            if (stopped == null && i + 1 < step.size() && (waits.waiting(caller.societyId()) > 0 || (i + 1) % figures.recordPauseEvery() == 0)) {
                pause();
            }
        }
        return view(run, stopped, results);
    }

    private Collection<MatchLine> matchLines(List<StatementLine> step) {
        Map<UUID, List<StatementLinePart>> own = matching.partsOf(step);
        return step.stream().map(l -> StatementMatchService.matchLine(l, own.getOrDefault(l.getId(), List.of()))).toList();
    }

    /** Longer than the time between two tries of a waiting request, so whoever waits has the lock before the next line (AC-7.6). */
    private void pause() {
        try {
            Thread.sleep(figures.recordPause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HspException(ErrorCode.BILLING_BUSY, "Interrupted between two lines");
        }
    }

    private StatementRecordRun own(CurrentUser caller, UUID runId) {
        return runs.findById(runId).filter(r -> r.getStartedByMemberId().equals(caller.memberId())).orElseThrow(() -> new NotFoundException("Record run not found"));
    }

    private RecordRun view(StatementRecordRun run, RunStop stopped, List<LineResult> results) {
        int recorded = 0;
        int failed = 0;
        int changed = 0;
        int remaining = 0;
        for (StatementLineRepository.OutcomeCount c : lines.outcomes(run.getId())) {
            if (c.outcome() == null) {
                remaining = (int) c.lines();
            } else if (c.outcome() == RunOutcome.RECORDED) {
                recorded = (int) c.lines();
            } else if (c.outcome() == RunOutcome.FAILED) {
                if (c.lastFailure() == null) {
                    changed += (int) c.lines();
                } else {
                    failed += (int) c.lines();
                }
            }
        }
        RunPayments paid = parts.ofRun(run.getId(), run.getCreatedAt());
        boolean finished = remaining == 0;
        if (finished && run.getFinishedAt() == null) {
            changes.run(() -> {
                runs.findById(run.getId()).filter(r -> r.getFinishedAt() == null).ifPresent(r -> r.finish(clock.instant()));
                return null;
            });
        }
        return new RecordRun(run.getId(), run.getStatementId(), run.getLines(), run.getPayments(), run.getTotal(), recorded, (int) paid.payments(), paid.total() == null ? BigDecimal.ZERO.setScale(2) : paid.total(),
                failed, run.getLines() - recorded - failed - changed - remaining, changed, remaining, stopped, finished, results);
    }
}
