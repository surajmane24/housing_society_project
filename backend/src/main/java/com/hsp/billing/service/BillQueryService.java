package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillListItem;
import com.hsp.billing.dto.BillPage;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.repository.BillRepository;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.society.service.SocietyService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import com.hsp.billing.dto.BillPaymentStatus;
import com.hsp.common.time.BusinessTime;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.repository.FlatDueRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The committee's view of bills (F-004 US-12, design 3.5). */
@Service
public class BillQueryService {

    static final Map<String, String> SORT_PATHS = Map.of("billingMonth", "billingMonth", "billNumber", "billNumber", "flatLabel", "flatLabel", "total", "total",
            "dueDate", "dueDate", "billDate", "billDate");

    /** Newest first by bill date: a one-time bill has no month (F-006 R-2). */
    static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("billDate"), Sort.Order.desc("billingMonth"), Sort.Order.asc("flatLabel"));

    private final BillRepository bills;
    private final BillMapper mapper;
    private final SocietyService societies;
    private final BillSettlements settlements;
    private final FlatDueRepository dues;
    private final java.time.Clock clock;

    public BillQueryService(BillRepository bills, BillMapper mapper, SocietyService societies, BillSettlements settlements, FlatDueRepository dues, java.time.Clock clock) {
        this.clock = clock;
        this.settlements = settlements;
        this.dues = dues;
        this.bills = bills;
        this.mapper = mapper;
        this.societies = societies;
    }

    @Transactional(readOnly = true)
    public BillPage list(YearMonth month, UUID wingId, UUID flatId, BillStatus status, BillPaymentStatus paymentStatus, Boolean overdue, String search, BillKind kind, UUID chargeId,
            PageQuery page) {
        Specification<Bill> spec = filters(month, wingId, flatId, status, search).and(ofKind(kind, chargeId)).and(paymentFilter(paymentStatus, Boolean.TRUE.equals(overdue) ? BusinessTime.today(clock) : null));
        Page<Bill> found = bills.findAll(spec, page.toPageable(SORT_PATHS, NEWEST_FIRST, "id"));
        Specification<Bill> live = spec.and((r, q, cb) -> cb.equal(r.get("status"), BillStatus.ISSUED));
        BigDecimal liveTotal = bills.findBy(live, q -> q.project("total").all()).stream().map(Bill::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<UUID, BillSettlements.Summary> sums = settlements.summaries(found.getContent());
        List<BillListItem> items = found.getContent().stream().map(b -> BillMapper.item(b, sums.get(b.getId()))).toList();
        List<UUID> liveIds = bills.findBy(live, q -> q.project("id").all()).stream().map(Bill::getId).toList();
        BigDecimal outstanding = BigDecimal.ZERO;
        for (int i = 0; i < liveIds.size(); i += 1000) {
            outstanding = outstanding.add(dues.outstandingOfBills(liveIds.subList(i, Math.min(liveIds.size(), i + 1000))));
        }
        return new BillPage(items, found.getNumber(), found.getSize(), found.getTotalElements(), liveTotal.setScale(2), outstanding.setScale(2));
    }

    @Transactional(readOnly = true)
    public BillDetails get(UUID id) {
        Bill b = bills.findWithLinesById(id).orElseThrow(() -> new NotFoundException("Bill not found"));
        return mapper.details(b, societies.letterhead(SocietyContext.require()), settlements.details(b, true), true);
    }

    /**
     * Paid, partly paid or unpaid is read from the due of the bill; a cancelled bill is never in any of them. {@code overdueBefore} (today) keeps
     * only the bills that are overdue by BR-6: something is still outstanding and the due date is before today (AC-7.2).
     */
    static Specification<Bill> paymentFilter(BillPaymentStatus wanted, LocalDate overdueBefore) {
        return (root, query, cb) -> {
            if (wanted == null && overdueBefore == null) {
                return cb.conjunction();
            }
            var sub = query.subquery(UUID.class);
            var d = sub.from(FlatDue.class);
            Predicate mine = cb.and(cb.equal(d.get("billId"), root.get("id")), cb.isNull(d.get("voidedAt")));
            var paid = cb.sum(d.<BigDecimal>get("chargesPaid"), d.<BigDecimal>get("lateFeePaid"));
            Predicate shape = wanted == null ? cb.greaterThan(d.<BigDecimal>get("outstanding"), BigDecimal.ZERO) : switch (wanted) {
                case PAID -> cb.equal(d.get("outstanding"), BigDecimal.ZERO);
                case PARTLY_PAID -> cb.and(cb.greaterThan(d.<BigDecimal>get("outstanding"), BigDecimal.ZERO), cb.greaterThan(paid, BigDecimal.ZERO));
                case UNPAID -> cb.and(cb.greaterThan(d.<BigDecimal>get("outstanding"), BigDecimal.ZERO), cb.equal(paid, BigDecimal.ZERO));
            };
            Predicate late = overdueBefore == null ? cb.conjunction() : cb.and(cb.greaterThan(d.<BigDecimal>get("outstanding"), BigDecimal.ZERO), cb.lessThan(d.<LocalDate>get("dueDate"), overdueBefore));
            sub.select(d.<UUID>get("id")).where(mine, shape, late);
            return cb.and(cb.equal(root.get("status"), BillStatus.ISSUED), cb.exists(sub));
        };
    }

    static Specification<Bill> ofKind(BillKind kind, UUID chargeId) {
        return (root, query, cb) -> cb.and(kind == null ? cb.conjunction() : cb.equal(root.get("kind"), kind),
                chargeId == null ? cb.conjunction() : cb.equal(root.get("oneTimeChargeId"), chargeId));
    }

    /** {@code month}: a monthly bill by its billing month, a one-time bill by the month of its bill date (F-006 R-3). */
    static Specification<Bill> filters(YearMonth month, UUID wingId, UUID flatId, BillStatus status, String search) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (month != null) {
                p.add(cb.or(cb.equal(root.get("billingMonth"), BillingCalendar.toDate(month)),
                        cb.and(cb.equal(root.get("kind"), BillKind.ONE_TIME), cb.between(root.<LocalDate>get("billDate"), month.atDay(1), month.atEndOfMonth()))));
            }
            if (wingId != null) {
                p.add(cb.equal(root.get("wingId"), wingId));
            }
            if (flatId != null) {
                p.add(cb.equal(root.get("flatId"), flatId));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = com.hsp.common.text.SearchText.contains(search);
                p.add(cb.or(cb.like(cb.lower(root.get("flatLabel")), pattern, '\\'), cb.like(cb.lower(root.get("billNumber")), pattern, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}
