package com.hsp.billing.service;

import com.hsp.billing.dto.AllocationKind;
import com.hsp.billing.dto.DueAllocation;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.dto.PaymentDetails.PaymentReversal;
import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.MoneyAllocation;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Builds {@link PaymentDetails} and the rows of "how a payment is used" from the documents and the ledger (F-005 design 5.2, trap 10). */
@Component
public class PaymentViews {

    private final MoneyAllocationRepository allocations;
    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;
    private final BillRepository bills;
    private final ResidentAccessService access;

    public PaymentViews(MoneyAllocationRepository allocations, FlatDueRepository dues, FlatCreditRepository credits, BillRepository bills, ResidentAccessService access) {
        this.allocations = allocations;
        this.dues = dues;
        this.credits = credits;
        this.bills = bills;
        this.access = access;
    }

    /** The committee's view with the current use and the version. */
    @Transactional(readOnly = true)
    public PaymentDetails committee(Payment p) {
        List<MoneyAllocation> all = allocations.findByPaymentIdOrderByCreatedAtAscIdAsc(p.getId());
        List<MoneyAllocation> atRecording = all.stream().filter(a -> a.getOrigin() == AllocationOrigin.PAYMENT).toList();
        BigDecimal given = sum(atRecording);
        List<DueAllocation> receipt = rows(atRecording, p.getAmount().subtract(given));
        List<DueAllocation> current;
        if (p.getStatus() == PaymentStatus.REVERSED) {
            current = List.of();
        } else {
            List<MoneyAllocation> live = all.stream().filter(a -> !a.isReleased()).toList();
            FlatCredit c = credits.findByPaymentId(p.getId()).orElse(null);
            current = rows(live, c == null ? BigDecimal.ZERO : c.getRemaining());
        }
        return details(p, receipt, current, p.getVersion());
    }

    /** The resident's view: the receipt rows only, no current use, no version (design 7.2). */
    @Transactional(readOnly = true)
    public PaymentDetails resident(Payment p) {
        List<MoneyAllocation> atRecording = allocations.findByPaymentIdOrderByCreatedAtAscIdAsc(p.getId()).stream().filter(a -> a.getOrigin() == AllocationOrigin.PAYMENT).toList();
        return details(p, rows(atRecording, p.getAmount().subtract(sum(atRecording))), null, null);
    }

    private PaymentDetails details(Payment p, List<DueAllocation> receipt, List<DueAllocation> current, Long version) {
        PaymentReversal reversal = null;
        if (p.getStatus() == PaymentStatus.REVERSED) {
            String by = null;
            if (p.getReversedByMemberId() != null) {
                MemberSummary s = access.summaries(Set.of(p.getReversedByMemberId()), false).get(p.getReversedByMemberId());
                by = s == null ? null : s.name();
            }
            reversal = new PaymentReversal(p.getReversalKind(), p.getReversalReason(), p.getReversedAt(), by);
        }
        return new PaymentDetails(p.getId(), p.getReceiptNumber(), p.getReceiptDate(), p.getReceivedOn(), p.getFlatId(), p.getFlatLabel(), p.getAmount(), p.getMode(),
                p.getReference(), p.getChequeNumber(), p.getChequeDate(), p.getBankName(), p.getReceivedFrom(), p.getRemark(), p.getStatus(), p.getRecordedByName(),
                p.getCreatedAt(), receipt, current, reversal, version);
    }

    private static BigDecimal sum(List<MoneyAllocation> list) {
        return list.stream().map(MoneyAllocation::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** One row per due (charges and late fee added) in the order of BR-3, then the advance row when there is one. */
    List<DueAllocation> rows(List<MoneyAllocation> list, BigDecimal advance) {
        Map<UUID, BigDecimal> perDue = new LinkedHashMap<>();
        list.forEach(a -> perDue.merge(a.getDueId(), a.getAmount(), BigDecimal::add));
        Map<UUID, FlatDue> dueOf = dues.findAllById(perDue.keySet()).stream().collect(Collectors.toMap(FlatDue::getId, Function.identity()));
        Map<UUID, Bill> billOf = bills.findAllById(dueOf.values().stream().map(FlatDue::getBillId).filter(java.util.Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Bill::getId, Function.identity()));
        List<FlatDue> ordered = new ArrayList<>(dueOf.values());
        ordered.sort(Comparator.comparing((FlatDue d) -> d.getKind() == DueKind.OPENING ? 0 : 1).thenComparing(FlatDue::getDueDate)
                .thenComparing(d -> d.getBillNumber() == null ? "" : d.getBillNumber()).thenComparing(FlatDue::getId));
        List<DueAllocation> out = new ArrayList<>();
        for (FlatDue d : ordered) {
            out.add(row(d, billOf.get(d.getBillId()), perDue.get(d.getId()), null));
        }
        if (advance.signum() > 0) {
            out.add(new DueAllocation(AllocationKind.ADVANCE, null, null, null, null, null, advance, null));
        }
        return out;
    }

    static DueAllocation row(FlatDue d, Bill bill, BigDecimal amount, BigDecimal outstandingAfter) {
        if (d.getKind() == DueKind.OPENING) {
            return new DueAllocation(AllocationKind.OPENING, d.getDueDate().plusDays(1), null, null, null, d.getDueDate(), amount, outstandingAfter);
        }
        return new DueAllocation(AllocationKind.BILL, null, d.getBillId(), d.getBillNumber(), bill == null ? null : BillingCalendar.toMonth(bill.getBillingMonth()),
                d.getDueDate(), amount, outstandingAfter);
    }
}
