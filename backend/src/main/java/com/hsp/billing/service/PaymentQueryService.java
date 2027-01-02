package com.hsp.billing.service;

import com.hsp.billing.dto.DueAllocation;
import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.dto.PaymentFilter;
import com.hsp.billing.dto.PaymentListItem;
import com.hsp.billing.dto.PaymentPage;
import com.hsp.billing.dto.PaymentPreview;
import com.hsp.billing.dto.PaymentTotals;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.billing.service.AllocationPlanner.CreditIn;
import com.hsp.billing.service.AllocationPlanner.DueIn;
import com.hsp.billing.service.AllocationPlanner.Piece;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatBillingFacts;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The committee's reads of payments (F-005 US-3, US-6): the preview, the list with totals, the details. */
@Service
public class PaymentQueryService {

    private final PaymentRepository payments;
    private final FlatDueRepository dues;
    private final BillRepository bills;
    private final FlatBillingFacts facts;
    private final PaymentViews views;
    private final Clock clock;

    public PaymentQueryService(PaymentRepository payments, FlatDueRepository dues, BillRepository bills, FlatBillingFacts facts, PaymentViews views, Clock clock) {
        this.payments = payments;
        this.dues = dues;
        this.bills = bills;
        this.facts = facts;
        this.views = views;
        this.clock = clock;
    }

    /** How the amount would be used by the dues of the flat as they are now (the same planner as the real allocation). Saves nothing. */
    @Transactional(readOnly = true)
    public PaymentPreview preview(UUID flatId, BigDecimal amount) {
        if (!facts.refs(List.of(flatId)).containsKey(flatId)) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, "1 field(s) are invalid", List.of(new FieldViolation("flatId", "validation.flatNotFound")), 1);
        }
        List<FlatDue> open = dues.openDues(List.of(flatId));
        List<DueIn> in = open.stream().map(d -> new DueIn(d.getId(), d.getKind(), d.getDueDate(), d.getBillNumber(), d.chargesOpen(), d.lateFeeOpen())).toList();
        CreditIn credit = new CreditIn(UUID.randomUUID(), CreditKind.PAYMENT, BusinessTime.today(clock), "~", amount);
        List<Piece> pieces = AllocationPlanner.plan(in, List.of(credit));
        Map<UUID, FlatDue> dueOf = open.stream().collect(Collectors.toMap(FlatDue::getId, Function.identity()));
        Map<UUID, BigDecimal> perDue = new HashMap<>();
        pieces.forEach(p -> perDue.merge(p.dueId(), p.amount(), BigDecimal::add));
        Map<UUID, Bill> billOf = bills.findAllById(open.stream().map(FlatDue::getBillId).filter(java.util.Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Bill::getId, Function.identity()));
        List<DueAllocation> rows = new ArrayList<>();
        for (DueIn d : in.stream().sorted(AllocationPlanner.DUE_ORDER).toList()) {
            BigDecimal given = perDue.get(d.id());
            if (given != null) {
                FlatDue due = dueOf.get(d.id());
                rows.add(PaymentViews.row(due, billOf.get(due.getBillId()), given, due.getOutstanding().subtract(given)));
            }
        }
        BigDecimal allocated = perDue.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalDues = open.stream().map(FlatDue::getOutstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal advance = amount.subtract(allocated);
        if (advance.signum() > 0) {
            rows.add(DueAllocation.of(com.hsp.billing.dto.AllocationKind.ADVANCE, advance));
        }
        return new PaymentPreview(rows, advance, totalDues.subtract(allocated));
    }

    @Transactional(readOnly = true)
    public PaymentPage list(PaymentFilter filter, PageQuery page) {
        Page<Payment> found = payments.findAll(filters(filter), pageable(page));
        List<PaymentListItem> items = found.getContent().stream().map(PaymentQueryService::item).toList();
        PaymentTotals totals = totals(filter);
        return new PaymentPage(items, found.getNumber(), found.getSize(), found.getTotalElements(), totals.liveCount(), totals.liveTotal());
    }

    /** The order of the list, also of its file. */
    static Pageable pageable(PageQuery page) {
        return page.toPageableByPaths(FlatLabelOrder.STORED_PATHS, Sort.by(Sort.Order.desc("receiptNumber")), "id");
    }

    /** The summary above the list, and the figure "Received" of the dashboard and the reports (F-012 BR-3): the only sum of payments. A reversed payment is never in it. */
    @Transactional(readOnly = true)
    public PaymentTotals totals(PaymentFilter filter) {
        Specification<Payment> live = filters(filter).and((r, q, cb) -> cb.equal(r.get("status"), PaymentStatus.RECORDED));
        List<PaymentRepository.Summed> rows = payments.findBy(live, q -> q.as(PaymentRepository.Summed.class).project("amount").all());
        return new PaymentTotals(rows.size(), rows.stream().map(PaymentRepository.Summed::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2));
    }

    @Transactional(readOnly = true)
    public PaymentDetails get(UUID id) {
        return views.committee(payments.findById(id).orElseThrow(() -> new NotFoundException("Payment not found")));
    }

    static PaymentListItem item(Payment p) {
        return new PaymentListItem(p.getId(), p.getReceiptNumber(), p.getReceivedOn(), p.getFlatId(), p.getFlatLabel(), p.getAmount(), p.getMode(),
                reference(p), p.getReceivedFrom(), p.getStatus());
    }

    /** Of a cheque its number. */
    static String reference(Payment p) {
        return p.getReference() != null ? p.getReference() : p.getChequeNumber();
    }

    static Specification<Payment> filters(PaymentFilter f) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f.receivedFrom() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("receivedOn"), f.receivedFrom()));
            }
            if (f.receivedTo() != null) {
                p.add(cb.lessThanOrEqualTo(root.get("receivedOn"), f.receivedTo()));
            }
            if (f.wingId() != null) {
                p.add(cb.equal(root.get("wingId"), f.wingId()));
            }
            if (f.flatId() != null) {
                p.add(cb.equal(root.get("flatId"), f.flatId()));
            }
            if (f.mode() != null) {
                p.add(cb.equal(root.get("mode"), f.mode()));
            }
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.search() != null && !f.search().isBlank()) {
                String pattern = com.hsp.common.text.SearchText.contains(f.search());
                p.add(cb.or(cb.like(cb.lower(root.get("flatLabel")), pattern, '\\'), cb.like(cb.lower(root.get("receiptNumber")), pattern, '\\'),
                        cb.like(cb.lower(root.get("reference")), pattern, '\\'), cb.like(cb.lower(root.get("chequeNumber")), pattern, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    /**
     * The live payments whose reference is the same as one of these or alike, whatever their mode (F-012.1 AC-4.3, design 16.9); {@link ReferenceKey#same} tells which. At most
     * {@link ValuesPerCall#MOST} references.
     */
    @Transactional(readOnly = true)
    public List<LivePayment> liveByReferences(Collection<String> references) {
        return references.isEmpty() ? List.of() : live(payments.findByReferenceKeyInAndStatus(ValuesPerCall.check(references).stream().map(ReferenceKey::key).collect(Collectors.toSet()), PaymentStatus.RECORDED));
    }

    /** The live cheque payments with one of these cheque numbers, of any bank (F-012.1 AC-4.6). */
    @Transactional(readOnly = true)
    public List<LivePayment> liveChequesByNumbers(Collection<String> chequeNumbers) {
        return chequeNumbers.isEmpty() ? List.of() : live(payments.findByChequeNumberInAndStatus(ValuesPerCall.check(chequeNumbers), PaymentStatus.RECORDED));
    }

    /** The live payments of these flats received from the first to the last day, both included (F-012.1 AC-4.5). */
    @Transactional(readOnly = true)
    public List<LivePayment> liveOfFlatsBetween(Collection<UUID> flatIds, LocalDate from, LocalDate to) {
        return flatIds.isEmpty() ? List.of() : live(payments.findByFlatIdInAndReceivedOnBetweenAndStatus(ValuesPerCall.check(flatIds), from, to, PaymentStatus.RECORDED));
    }

    /** These payments, also the reversed ones (F-012.1: the receipts of the lines of a bank statement). At most {@link ValuesPerCall#MOST}. */
    @Transactional(readOnly = true)
    public List<LivePayment> byIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : live(payments.findAllById(ValuesPerCall.check(ids)));
    }

    private static List<LivePayment> live(List<Payment> found) {
        return found.stream().sorted(Comparator.comparing(Payment::getReceiptNumber)).map(p -> new LivePayment(p.getId(), p.getFlatId(), p.getFlatLabel(), p.getReceiptNumber(), p.getAmount(),
                p.getReceivedOn(), p.getCreatedAt(), p.getMode(), p.getReference(), p.getChequeNumber())).toList();
    }
}
