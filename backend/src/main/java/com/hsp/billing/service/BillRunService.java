package com.hsp.billing.service;

import com.hsp.billing.dto.BillPreview;
import com.hsp.billing.dto.BillRunDetails;
import com.hsp.billing.dto.BillRunListItem;
import com.hsp.billing.dto.PreviewFlat;
import com.hsp.billing.dto.PreviewHead;
import com.hsp.billing.dto.PreviewLine;
import com.hsp.billing.dto.RunProblem;
import com.hsp.billing.dto.SkippedFlat;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillRun;
import com.hsp.billing.entity.BillRunSkip;
import com.hsp.billing.entity.BillRunStatus;
import com.hsp.billing.entity.BillRunTrigger;
import com.hsp.billing.entity.RunFailure;
import com.hsp.billing.entity.SkipReason;
import com.hsp.billing.repository.BillRunRepository;
import com.hsp.billing.repository.BillRunSkipRepository;
import com.hsp.billing.service.BillingPlanner.Plan;
import com.hsp.billing.service.BillingPlanner.Ready;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.service.CallerCheck;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.service.SocietyService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Preview, generate and list of bill runs (F-004 US-8, US-9, US-12, design 5.5). A run is all or nothing in ONE transaction that
 * starts with the billing lock; a failed run is recorded afterwards in a new transaction (trap 10). Only DONE and FAILED are stored.
 */
@Service
public class BillRunService {

    private static final Logger log = LoggerFactory.getLogger(BillRunService.class);
    static final Map<String, String> SORT_PATHS = Map.of("startedAt", "startedAt");

    private final BillingPlanner planner;
    private final ChargeService charges;
    private final BillingLock lock;
    private final BillingCalendar calendar;
    private final CallerCheck callers;
    private final BillRunRepository runs;
    private final BillRunSkipRepository skips;
    private final SocietyService societies;
    private final ResidentAccessService access;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final BillingNotifications notifications;

    public BillRunService(BillingPlanner planner, ChargeService charges, BillingLock lock, BillingCalendar calendar, CallerCheck callers,
            BillRunRepository runs, BillRunSkipRepository skips, SocietyService societies, ResidentAccessService access, AuditLog audit,
            TransactionTemplate tx, Clock clock, BillingNotifications notifications) {
        this.planner = planner;
        this.charges = charges;
        this.lock = lock;
        this.calendar = calendar;
        this.callers = callers;
        this.runs = runs;
        this.skips = skips;
        this.societies = societies;
        this.access = access;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------------------------------------------------ preview

    @Transactional(readOnly = true)
    public BillPreview preview(YearMonth ym) {
        LocalDate month = BillingCalendar.toDate(ym);
        Ready ready = planner.ready();
        LocalDate first = ready.settings().getFirstBillingMonth();
        LocalDate current = calendar.currentMonth();
        if (!BillingCalendar.inPreviewWindow(month, first, current)) {
            throw notAllowed(first, current.plusMonths(1));
        }
        Plan plan = planner.plan(month, BusinessTime.today(clock));
        List<PreviewFlat> flats = plan.drafts().stream().map(d -> new PreviewFlat(d.flatId(), d.label(), d.billedTo(), d.total(), lines(d), d.lateFee() == null ? null : d.lateFee().amount())).toList();
        return new BillPreview(ym, plan.billDate(), plan.dueDate(), plan.drafts().size(), plan.skipped().size(), plan.alreadyBilled(), plan.grandTotal(),
                plan.perHead().stream().map(h -> new PreviewHead(h.headId(), h.name(), h.lines(), h.total())).toList(),
                plan.skipped().stream().map(s -> new SkippedFlat(s.flatId(), s.label(), SkipReason.NOTHING_TO_CHARGE.name())).toList(),
                plan.problems().stream().map(p -> new RunProblem(p.flatId(), p.label(), RunFailure.TOTAL_TOO_LARGE.name(), p.total())).toList(), flats,
                plan.lateFeeFlats(), plan.lateFeeTotal());
    }

    private static List<PreviewLine> lines(BillDraft d) {
        List<PreviewLine> out = new ArrayList<>();
        int n = 1;
        for (BillDraft.LineDraft l : d.lines()) {
            out.add(new PreviewLine(n++, l.headId(), l.headName(), l.method(), l.rate(), l.quantity(), l.amount()));
        }
        return out;
    }

    private static HspException notAllowed(LocalDate earliest, LocalDate latest) {
        String e = BillingCalendar.toMonth(earliest).toString();
        String l = BillingCalendar.toMonth(latest).toString();
        return new HspException(ErrorCode.BILL_MONTH_NOT_ALLOWED, "Month not allowed", List.of(), e, l).with("earliest", e).with("latest", l);
    }

    // ------------------------------------------------------------------------------------------------------ generate

    /** Manual run by a person (design 5.5). Busy, not ready, month and permission refusals record no run; every other stop records a FAILED run. */
    public BillRunDetails generate(CurrentUser caller, YearMonth ym) {
        LocalDate month = BillingCalendar.toDate(ym);
        Instant startedAt = clock.instant();
        try {
            UUID id = tx.execute(s -> {
                lock.acquire();
                callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
                return doRun(month, BillRunTrigger.MANUAL, caller.memberId(), startedAt).getId();
            });
            return tx.execute(s -> details(runs.findById(id).orElseThrow()));
        } catch (BillingFailure f) {
            UUID id = recordFailure(month, BillRunTrigger.MANUAL, caller.memberId(), startedAt, f.code(), f.flatLabel());
            HspException e = new HspException(ErrorCode.BILL_RUN_FAILED, "Bill run failed: " + f.code()).with("runId", id).with("failureCode", f.code().name());
            if (f.flatLabel() != null) {
                e.with("flatLabel", f.flatLabel());
            }
            throw e;
        } catch (HspException | AccessDeniedException e) {
            throw e;
        } catch (RuntimeException e) {
            recordFailure(month, BillRunTrigger.MANUAL, caller.memberId(), startedAt, RunFailure.INTERNAL_ERROR, null);
            throw e;
        }
    }

    /** The automatic run of one society for the current month (design 5.6). Called inside {@code SocietyContext.runAs}, outside a transaction. */
    public BillRunOutcome generateSystem(LocalDate month) {
        Instant startedAt = clock.instant();
        try {
            Boolean busy = tx.execute(s -> {
                if (!lock.tryAcquire()) {
                    return true;
                }
                doRun(month, BillRunTrigger.SYSTEM, null, startedAt);
                return false;
            });
            return Boolean.TRUE.equals(busy) ? BillRunOutcome.BUSY : BillRunOutcome.DONE;
        } catch (BillingFailure f) {
            recordFailure(month, BillRunTrigger.SYSTEM, null, startedAt, f.code(), f.flatLabel());
            return BillRunOutcome.FAILED;
        } catch (HspException e) {
            RunFailure code = notReadyCode(e);
            if (code == null) {
                throw e;
            }
            recordFailure(month, BillRunTrigger.SYSTEM, null, startedAt, code, null);
            return BillRunOutcome.FAILED;
        } catch (RuntimeException e) {
            log.error("Automatic bill run failed for society {}: {}", SocietyContext.current(), e.getClass().getSimpleName());
            recordFailure(month, BillRunTrigger.SYSTEM, null, startedAt, RunFailure.INTERNAL_ERROR, null);
            return BillRunOutcome.FAILED;
        }
    }

    private static RunFailure notReadyCode(HspException e) {
        if (e.code() != ErrorCode.BILLING_NOT_READY) {
            return null;
        }
        Object missing = e.properties().get("missing");
        return missing instanceof List<?> l && !l.isEmpty() && "FIRST_BILLING_MONTH".equals(l.get(0)) ? RunFailure.NO_FIRST_BILLING_MONTH : RunFailure.NO_ACTIVE_HEAD;
    }

    /** The body of a run, inside the transaction that holds the billing lock. */
    private BillRun doRun(LocalDate month, BillRunTrigger trigger, UUID memberId, Instant startedAt) {
        Ready ready = planner.ready();
        LocalDate current = calendar.currentMonth();
        if (trigger == BillRunTrigger.MANUAL && !BillingCalendar.inGenerateWindow(month, ready.settings().getFirstBillingMonth(), current)) {
            throw notAllowed(ready.settings().getFirstBillingMonth(), current);
        }
        LocalDate today = BusinessTime.today(clock);
        Plan plan = planner.plan(month, today);
        if (!plan.problems().isEmpty()) {
            throw new BillingFailure(RunFailure.TOTAL_TOO_LARGE, plan.problems().get(0).label());
        }
        BillRun run = new BillRun();
        run.setBillingMonth(month);
        run.setTriggerKind(trigger);
        run.setStartedByMemberId(memberId);
        run.setStartedAt(startedAt);
        run.setFinishedAt(clock.instant().isBefore(startedAt) ? startedAt : clock.instant());
        run.setStatus(BillRunStatus.DONE);
        run.setBillsMade(plan.drafts().size());
        run.setFlatsSkipped(plan.skipped().size());
        run.setFlatsAlreadyBilled(plan.alreadyBilled());
        run.setTotal(plan.grandTotal());
        run = runs.saveAndFlush(run);
        for (BillingPlanner.Skipped s : plan.skipped()) {
            BillRunSkip skip = new BillRunSkip();
            skip.setBillRunId(run.getId());
            skip.setFlatId(s.flatId());
            skip.setFlatLabel(s.label());
            skip.setReason(SkipReason.NOTHING_TO_CHARGE);
            skips.save(skip);
        }
        charges.issue(run, new ChargeService.IssueRequest(BillKind.MONTHLY, month, today, plan.dueDate(), ready.settings().getBillNote(),
                societies.areaBasisOf(SocietyContext.require()), plan.drafts(), BillingPlanner.ruleOf(ready.settings())));
        notifications.billsIssued(run.getId(), BillingCalendar.toMonth(month), plan.dueDate()); // F-010 8.1, same transaction
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("month", BillingCalendar.toMonth(month).toString());
        detail.put("trigger", trigger.name());
        detail.put("status", "DONE");
        detail.put("billsMade", run.getBillsMade());
        detail.put("flatsSkipped", run.getFlatsSkipped());
        detail.put("flatsAlreadyBilled", run.getFlatsAlreadyBilled());
        detail.put("total", run.getTotal().toPlainString());
        detail.put("lateFeeTotal", plan.lateFeeTotal().setScale(2).toPlainString());
        audit.record(AuditAction.BILL_RUN, run.getSocietyId(), new AuditLog.Target("bill_run", run.getId()), detail);
        return run;
    }

    /** A FAILED run row, written after the failed transaction in a new one (trap 10). Nothing of the run itself is saved. */
    private UUID recordFailure(LocalDate month, BillRunTrigger trigger, UUID memberId, Instant startedAt, RunFailure code, String flatLabel) {
        return tx.execute(s -> {
            BillRun run = new BillRun();
            run.setBillingMonth(month);
            run.setTriggerKind(trigger);
            run.setStartedByMemberId(memberId);
            run.setStartedAt(startedAt);
            run.setFinishedAt(clock.instant().isBefore(startedAt) ? startedAt : clock.instant());
            run.setStatus(BillRunStatus.FAILED);
            run.setFailureCode(code.name());
            run.setFailureFlatLabel(flatLabel);
            run.setTotal(BigDecimal.ZERO);
            run = runs.saveAndFlush(run);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("month", BillingCalendar.toMonth(month).toString());
            detail.put("trigger", trigger.name());
            detail.put("status", "FAILED");
            detail.put("failureCode", code.name());
            if (flatLabel != null) {
                detail.put("flatLabel", flatLabel);
            }
            audit.record(AuditAction.BILL_RUN, run.getSocietyId(), new AuditLog.Target("bill_run", run.getId()), detail);
            if (trigger == BillRunTrigger.SYSTEM) {
                // F-010 8.1, R-8: only an automatic run alerts the committee; a manual failure is shown on the screen (R-10)
                notifications.billRunFailed(run.getId(), BillingCalendar.toMonth(month), BusinessTime.today(clock));
            }
            return run.getId();
        });
    }

    // ------------------------------------------------------------------------------------------------------ list

    @Transactional(readOnly = true)
    public PageResponse<BillRunListItem> list(YearMonth month, BillRunStatus status, PageQuery page) {
        Page<BillRun> found = runs.search(month == null ? null : BillingCalendar.toDate(month), status,
                page.toPageable(SORT_PATHS, Sort.by(Sort.Order.desc("startedAt")), "id"));
        Map<UUID, MemberSummary> names = names(found.getContent());
        return PageResponse.of(found, r -> item(r, names));
    }

    @Transactional(readOnly = true)
    public BillRunDetails get(UUID id) {
        return details(runs.findById(id).orElseThrow(() -> new NotFoundException("Bill run not found")));
    }

    private Map<UUID, MemberSummary> names(List<BillRun> list) {
        List<UUID> members = list.stream().map(BillRun::getStartedByMemberId).filter(java.util.Objects::nonNull).distinct().toList();
        return access.summaries(members, false);
    }

    private static BillRunListItem item(BillRun r, Map<UUID, MemberSummary> names) {
        MemberSummary who = r.getStartedByMemberId() == null ? null : names.get(r.getStartedByMemberId());
        return new BillRunListItem(r.getId(), BillingCalendar.toMonth(r.getBillingMonth()), r.getTriggerKind(), who == null ? null : who.name(), r.getStartedAt(),
                r.getFinishedAt(), r.getStatus(), r.getFailureCode(), r.getFailureFlatLabel(), r.getBillsMade(), r.getFlatsSkipped(), r.getFlatsAlreadyBilled(), r.getTotal());
    }

    private BillRunDetails details(BillRun r) {
        BillRunListItem i = item(r, names(List.of(r)));
        List<SkippedFlat> skipped = skips.findByBillRunIdOrderByFlatLabelSortAscFlatLabelAscIdAsc(r.getId()).stream()
                .map(s -> new SkippedFlat(s.getFlatId(), s.getFlatLabel(), s.getReason().name())).toList();
        return new BillRunDetails(i.id(), i.month(), i.trigger(), i.startedByName(), i.startedAt(), i.finishedAt(), i.status(), i.failureCode(), i.failureFlatLabel(),
                i.billsMade(), i.flatsSkipped(), i.flatsAlreadyBilled(), i.total(), skipped);
    }
}
