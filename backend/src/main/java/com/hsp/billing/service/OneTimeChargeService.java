package com.hsp.billing.service;

import com.hsp.billing.dto.ChargeCancellation;
import com.hsp.billing.dto.ChargeDefaults;
import com.hsp.billing.dto.ChargePreview;
import com.hsp.billing.dto.ChargeStatus;
import com.hsp.billing.dto.OneTimeChargeDetails;
import com.hsp.billing.dto.OneTimeChargeForm;
import com.hsp.billing.dto.OneTimeChargeListItem;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.OneTimeCharge;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillRepository.ChargeCount;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.OneTimeChargeRepository;
import com.hsp.billing.service.OneTimeChargePlanner.ChargePlan;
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
import com.hsp.common.text.SearchText;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.common.web.RequestKeys;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The use cases of one-time charges for the committee (F-006 design 5.3, 5.5). */
@Service
public class OneTimeChargeService {

    /** The charge, and whether this call issued it (201) or the same form had been issued before (200). */
    public record Issued(OneTimeChargeDetails charge, boolean created) {}

    private static final int DEFAULT_DUE_DAYS = 15;
    private static final String NESTED = "charge.";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("chargeDate"), Sort.Order.desc("issuedAt"));

    /** What is read from the bills of one charge: never stored on the charge (C-3). */
    record Counts(int live, int cancelled, BigDecimal liveTotal) {

        static Counts of(List<ChargeCount> rows) {
            int live = 0;
            int cancelled = 0;
            BigDecimal total = new BigDecimal("0.00");
            for (ChargeCount r : rows) {
                if (r.getStatus() == BillStatus.ISSUED) {
                    live = Math.toIntExact(r.getBills());
                    total = r.getTotal();
                } else {
                    cancelled = Math.toIntExact(r.getBills());
                }
            }
            return new Counts(live, cancelled, total);
        }

        ChargeStatus status() {
            return cancelled == 0 ? ChargeStatus.ISSUED : live == 0 ? ChargeStatus.CANCELLED : ChargeStatus.PARTLY_CANCELLED;
        }
    }

    private final BillingLock lock;
    private final CallerCheck callers;
    private final OneTimeChargePlanner planner;
    private final OneTimeChargeIssuer issuer;
    private final OneTimeChargeRepository charges;
    private final BillRepository bills;
    private final FlatDueRepository dues;
    private final BillingSettingsRepository settings;
    private final SocietyService societies;
    private final ResidentAccessService access;
    private final Clock clock;
    private final BillCancelService cancels;

    public OneTimeChargeService(BillingLock lock, CallerCheck callers, OneTimeChargePlanner planner, OneTimeChargeIssuer issuer, OneTimeChargeRepository charges,
            BillRepository bills, FlatDueRepository dues, BillingSettingsRepository settings, SocietyService societies, ResidentAccessService access, Clock clock, BillCancelService cancels) {
        this.cancels = cancels;
        this.lock = lock;
        this.callers = callers;
        this.planner = planner;
        this.issuer = issuer;
        this.charges = charges;
        this.bills = bills;
        this.dues = dues;
        this.settings = settings;
        this.societies = societies;
        this.access = access;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ChargeDefaults defaults() {
        LocalDate today = BusinessTime.today(clock);
        int days = settings.findFirstBy().map(s -> (int) s.getDueDays()).orElse(DEFAULT_DUE_DAYS);
        return new ChargeDefaults(today, today.plusDays(days), today.plusDays(OneTimeChargeRules.MAX_DUE_DAYS), societies.areaBasisOf(SocietyContext.require()));
    }

    /** The charges of the society, newest first; one query for the counts of the whole page (design 5.5). */
    @Transactional(readOnly = true)
    public PageResponse<OneTimeChargeListItem> list(ChargeCategory category, LocalDate from, LocalDate to, String search, PageQuery page) {
        Page<OneTimeCharge> found = charges.findAll(filters(category, from, to, search), page.toPageable(Map.of(), NEWEST_FIRST, "id"));
        List<UUID> ids = found.getContent().stream().map(OneTimeCharge::getId).toList();
        Map<UUID, List<ChargeCount>> counts = ids.isEmpty() ? Map.of() : bills.chargeCounts(ids).stream().collect(Collectors.groupingBy(ChargeCount::getChargeId));
        Map<UUID, MemberSummary> names = names(found.getContent().stream().map(OneTimeCharge::getIssuedByMemberId).collect(Collectors.toSet()));
        return PageResponse.of(found, c -> new OneTimeChargeListItem(c.getId(), c.getTitle(), c.getCategory(), c.getChargeDate(), c.getDueDate(), c.getFlatCount(), c.getTotal(),
                Counts.of(counts.getOrDefault(c.getId(), List.of())).status(), name(names, c.getIssuedByMemberId()), c.getIssuedAt()));
    }

    @Transactional(readOnly = true)
    public OneTimeChargeDetails get(UUID id) {
        return details(charges.findById(id).orElseThrow(() -> new NotFoundException("Charge not found")));
    }

    /** The whole charge: all its live bills in one action, or none (AC-5.3, 5.4); the lock and every check are in {@link BillCancelService}. */
    @Transactional
    public OneTimeChargeDetails cancel(CurrentUser caller, UUID id, String reason, int confirmLiveBills) {
        cancels.cancelCharge(caller, id, reason, confirmLiveBills);
        return get(id);
    }

    private static Specification<OneTimeCharge> filters(ChargeCategory category, LocalDate from, LocalDate to, String search) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (category != null) {
                p.add(cb.equal(root.get("category"), category));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("chargeDate"), from));
            }
            if (to != null) {
                p.add(cb.lessThanOrEqualTo(root.get("chargeDate"), to));
            }
            if (search != null && !search.isBlank()) {
                p.add(cb.like(cb.lower(root.get("title")), SearchText.contains(search), SearchText.ESCAPE));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    /** Works everything out and saves nothing: no lock, no number (AC-1.2). */
    @Transactional(readOnly = true)
    public ChargePreview preview(OneTimeChargeForm form) {
        ChargePlan p = planner.plan(OneTimeChargeRules.clean(form), BusinessTime.today(clock));
        return new ChargePreview(p.chargeDate(), p.dueDate(), p.rows().size(), p.total(), p.token(), p.rows());
    }

    /**
     * One transaction. Order matters: the lock first (nothing is read before it, trap 6), then the repeat check, then the plan and its token
     * (trap 7: a repeat after the flats changed still returns the charge). Any failure rolls back everything, numbers included (AC-2.3).
     */
    @Transactional
    public Issued issue(CurrentUser caller, String idempotencyKey, OneTimeChargeForm form, String previewToken) {
        UUID key = RequestKeys.parse(idempotencyKey);
        lock.acquireWaiting();
        callers.requireStillAllowed(caller, Permission.BILLING_MANAGE);
        ChargeCommand c = OneTimeChargeRules.clean(form);
        String hash = hash(c, previewToken, caller.memberId());
        OneTimeCharge known = charges.findByRequestKey(key).orElse(null);
        if (known != null) {
            if (known.getRequestHash().equals(hash)) {
                return new Issued(details(known), false);
            }
            throw new HspException(ErrorCode.CHARGE_ALREADY_ISSUED, "The form key was used for another charge").with("chargeId", known.getId());
        }
        LocalDate today = BusinessTime.today(clock);
        PaymentRules.require(OneTimeChargeRules.validate(c, today, NESTED));
        ChargePlan plan = planAgain(c, today);
        if (!plan.token().equals(previewToken)) {
            throw new HspException(ErrorCode.CHARGE_PREVIEW_STALE, "The plan is not the one of the preview");
        }
        try {
            return new Issued(details(issuer.issue(c, plan, caller.memberId(), key, hash)), true);
        } catch (BillingFailure f) {
            throw new HspException(ErrorCode.CHARGE_ISSUE_FAILED, "One-time charge failed: " + f.code()).with("failureCode", f.code().name());
        }
    }

    /** The form itself is valid here, so a field error of the planner means that a flat of the preview is gone: preview again (E-7, AC-2.6). */
    private ChargePlan planAgain(ChargeCommand c, LocalDate today) {
        try {
            return planner.plan(c, today);
        } catch (HspException e) {
            throw e.code() == ErrorCode.VALIDATION_FAILED ? new HspException(ErrorCode.CHARGE_PREVIEW_STALE, "A flat of the preview is gone") : e;
        }
    }

    /** SHA-256 of the cleaned form, the token and the person who sends them: another member with a guessed key never gets this one's result. */
    private static String hash(ChargeCommand c, String previewToken, UUID memberId) {
        String flats = c.flatIds().stream().map(String::valueOf).sorted().collect(Collectors.joining(","));
        return RequestKeys.sha256(c.title(), c.category(), c.description(), c.method(), c.rate().toPlainString(), c.appliesTo(), flats, c.dueDate(), previewToken, memberId);
    }

    private OneTimeChargeDetails details(OneTimeCharge c) {
        Counts n = Counts.of(bills.chargeCounts(List.of(c.getId())));
        Set<UUID> members = new HashSet<>(Set.of(c.getIssuedByMemberId()));
        if (c.getCancelledByMemberId() != null) {
            members.add(c.getCancelledByMemberId());
        }
        Map<UUID, MemberSummary> names = names(members);
        ChargeCancellation cancellation = c.getCancelledAt() == null ? null : new ChargeCancellation(c.getCancelReason(), c.getCancelledAt(), name(names, c.getCancelledByMemberId()));
        return new OneTimeChargeDetails(c.getId(), c.getTitle(), c.getCategory(), c.getChargeDate(), c.getDueDate(), c.getFlatCount(), c.getTotal(), n.status(),
                name(names, c.getIssuedByMemberId()), c.getIssuedAt(), c.getDescription(), c.getMethod(), c.getRate(), c.getAppliesTo(), n.live(), n.cancelled(), n.liveTotal(),
                dues.outstandingOfCharge(c.getId(), BillStatus.ISSUED).setScale(2), cancellation);
    }

    private Map<UUID, MemberSummary> names(Collection<UUID> memberIds) {
        return access.summaries(memberIds, false);
    }

    private static String name(Map<UUID, MemberSummary> names, UUID memberId) {
        MemberSummary s = names.get(memberId);
        return s == null ? null : s.name();
    }
}
