package com.hsp.billing.service;

import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillFilter;
import com.hsp.billing.dto.BillListItem;
import com.hsp.billing.dto.BillPage;
import com.hsp.billing.dto.BillPaymentStatus;
import com.hsp.billing.dto.BillTotals;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DayRange;
import com.hsp.society.service.SocietyService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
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

/** The committee's view of bills (F-004 US-12, design 3.5). */
@Service
public class BillQueryService {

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

    /** @throws com.hsp.common.error.ValidationFailedException for a bill date out of bounds, or a last one before the first */
    @Transactional(readOnly = true)
    public BillPage list(BillFilter filter, PageQuery page) {
        List<FieldViolation> problems = new ArrayList<>();
        DayRange.check(problems, "billDateFrom", filter.billDateFrom(), "billDateTo", filter.billDateTo());
        if (!problems.isEmpty()) {
            throw new ValidationFailedException("The filter of the bills list is not valid", problems);
        }
        Page<Bill> found = bills.findAll(filters(filter), page.toPageableByPaths(FlatLabelOrder.STORED_PATHS, NEWEST_FIRST, "id"));
        Map<UUID, BillSettlements.Summary> sums = settlements.summaries(found.getContent());
        List<BillListItem> items = found.getContent().stream().map(b -> BillMapper.item(b, sums.get(b.getId()))).toList();
        BillTotals totals = totals(filter);
        return new BillPage(items, found.getNumber(), found.getSize(), found.getTotalElements(), totals.liveTotal(), totals.outstandingTotal());
    }

    /** The summary above the list, and the figure "Billed" of the dashboard and the reports (F-012 BR-3): the only sum of bills. A cancelled bill is never in it. */
    @Transactional(readOnly = true)
    public BillTotals totals(BillFilter filter) {
        Specification<Bill> live = filters(filter).and((r, q, cb) -> cb.equal(r.get("status"), BillStatus.ISSUED));
        // one read for all sums, of three columns only: the report of a year asks this for each of its months
        List<BillRepository.Summed> rows = bills.findBy(live, q -> q.as(BillRepository.Summed.class).project("id", "total", "kind").all());
        BigDecimal liveTotal = rows.stream().map(BillRepository.Summed::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal monthly = rows.stream().filter(r -> r.getKind() == BillKind.MONTHLY).map(BillRepository.Summed::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<UUID> liveIds = rows.stream().map(BillRepository.Summed::getId).toList();
        BigDecimal outstanding = BigDecimal.ZERO;
        for (int i = 0; i < liveIds.size(); i += 1000) {
            outstanding = outstanding.add(dues.outstandingOfBills(liveIds.subList(i, Math.min(liveIds.size(), i + 1000))));
        }
        return new BillTotals(liveIds.size(), liveTotal.setScale(2), monthly.setScale(2), outstanding.setScale(2));
    }

    @Transactional(readOnly = true)
    public BillDetails get(UUID id) {
        Bill b = bills.findWithLinesById(id).orElseThrow(() -> new NotFoundException("Bill not found"));
        return mapper.forCommittee(b, societies.letterhead(SocietyContext.require()), settlements.details(b, true));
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

    private Specification<Bill> filters(BillFilter f) {
        return facts(f).and(ofKind(f.kind(), f.chargeId())).and(paymentFilter(f.paymentStatus(), Boolean.TRUE.equals(f.overdue()) ? BusinessTime.today(clock) : null));
    }

    /** What the bill itself says; {@link BillFilter} explains the month and the bill dates. */
    private static Specification<Bill> facts(BillFilter f) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            YearMonth month = f.month();
            if (month != null) {
                p.add(cb.or(cb.equal(root.get("billingMonth"), BillingCalendar.toDate(month)),
                        cb.and(cb.equal(root.get("kind"), BillKind.ONE_TIME), cb.between(root.<LocalDate>get("billDate"), month.atDay(1), month.atEndOfMonth()))));
            }
            if (f.billDateFrom() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("billDate"), f.billDateFrom()));
            }
            if (f.billDateTo() != null) {
                p.add(cb.lessThanOrEqualTo(root.get("billDate"), f.billDateTo()));
            }
            if (f.wingId() != null) {
                p.add(cb.equal(root.get("wingId"), f.wingId()));
            }
            if (f.flatId() != null) {
                p.add(cb.equal(root.get("flatId"), f.flatId()));
            }
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.search() != null && !f.search().isBlank()) {
                String pattern = com.hsp.common.text.SearchText.contains(f.search());
                p.add(cb.or(cb.like(cb.lower(root.get("flatLabel")), pattern, '\\'), cb.like(cb.lower(root.get("billNumber")), pattern, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    /** The flat of each of these bill numbers ({@code 2026-27/000123}); a cancelled or unknown one is absent (F-012.1 BR-4 a). At most {@link ValuesPerCall#MOST} numbers. */
    @Transactional(readOnly = true)
    public Map<String, UUID> flatsOfLiveBills(Collection<String> numbers) {
        Set<String> years = ValuesPerCall.check(numbers).stream().map(n -> n.substring(0, Math.max(0, n.indexOf('/')))).collect(Collectors.toSet());
        return numbers.isEmpty() ? Map.of() : bills.flatsOfBills(years, numbers, BillStatus.ISSUED).stream().collect(Collectors.toMap(BillRepository.FlatOfBill::getBillNumber, BillRepository.FlatOfBill::getFlatId));
    }

    /** The live bills of every year with one of these numbers in their year, by the whole bill number: {@code 412} gives {@code 2026-27/000412} (F-012.1 design 16.5 U-3). At most {@link ValuesPerCall#MOST}. */
    @Transactional(readOnly = true)
    public Map<String, UUID> flatsOfLiveBillsInAnyYear(Collection<Integer> numbersInYear) {
        return numbersInYear.isEmpty() ? Map.of() : bills.flatsOfBillsInAnyYear(ValuesPerCall.check(numbersInYear), BillStatus.ISSUED).stream()
                .collect(Collectors.toMap(BillRepository.FlatOfBill::getBillNumber, BillRepository.FlatOfBill::getFlatId));
    }
}
