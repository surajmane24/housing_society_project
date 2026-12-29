package com.hsp.billing.service;

import com.hsp.billing.dto.BillAllocation;
import com.hsp.billing.dto.BillAllocation.Source;
import com.hsp.billing.dto.BillPaymentStatus;
import com.hsp.billing.dto.BillSettlement;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.MoneyAllocation;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.common.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The settlement of bills, read from the ledger (F-005 US-7): one query for the dues of a whole page, one more for the details of one
 * bill. A bill without a due (made by hand in a test) counts as unpaid.
 */
@Component
public class BillSettlements {

    /** The three facts every list row shows. */
    public record Summary(BillPaymentStatus paymentStatus, boolean overdue, BigDecimal outstanding) {}

    private final FlatDueRepository dues;
    private final MoneyAllocationRepository allocations;
    private final FlatCreditRepository credits;
    private final Clock clock;

    public BillSettlements(FlatDueRepository dues, MoneyAllocationRepository allocations, FlatCreditRepository credits, Clock clock) {
        this.dues = dues;
        this.allocations = allocations;
        this.credits = credits;
        this.clock = clock;
    }

    /** The summary of each bill of a page, by bill id. */
    @Transactional(readOnly = true)
    public Map<UUID, Summary> summaries(Collection<Bill> bills) {
        Map<UUID, Summary> out = new HashMap<>();
        if (bills.isEmpty()) {
            return out;
        }
        Map<UUID, FlatDue> dueOf = dues.findByBillIdIn(bills.stream().map(Bill::getId).toList()).stream().collect(Collectors.toMap(FlatDue::getBillId, Function.identity()));
        LocalDate today = BusinessTime.today(clock);
        for (Bill b : bills) {
            out.put(b.getId(), summary(b, dueOf.get(b.getId()), today));
        }
        return out;
    }

    static Summary summary(Bill b, FlatDue d, LocalDate today) {
        if (b.getStatus() != BillStatus.ISSUED) {
            return new Summary(null, false, null);
        }
        if (d == null) {
            return new Summary(BillPaymentStatus.UNPAID, today.isAfter(b.getDueDate()), b.getTotal());
        }
        BigDecimal out = d.getOutstanding();
        return new Summary(statusOf(d), out.signum() > 0 && today.isAfter(d.getDueDate()), out);
    }

    /** The one rule for "Unpaid", "Partly paid" and "Paid"; for opening dues too. */
    static BillPaymentStatus statusOf(FlatDue d) {
        boolean anyPaid = d.getChargesPaid().add(d.getLateFeePaid()).signum() > 0;
        return d.getOutstanding().signum() == 0 ? BillPaymentStatus.PAID : anyPaid ? BillPaymentStatus.PARTLY_PAID : BillPaymentStatus.UNPAID;
    }

    /** The committee sees every live allocation. */
    @Transactional(readOnly = true)
    public BillSettlement details(Bill b, boolean committee) {
        return details(b, committee ? c -> true : c -> false);
    }

    /**
     * Details of one bill. {@code visible} says which credits the reader may see by receipt number and date (BillingVisibility); money from
     * the others is one sum {@code earlierPayments} without number or date, and null when nothing is hidden (F-005 design 7.2).
     */
    @Transactional(readOnly = true)
    public BillSettlement details(Bill b, java.util.function.Predicate<FlatCredit> visible) {
        if (b.getStatus() != BillStatus.ISSUED) {
            return null;
        }
        FlatDue d = dues.findByBillIdIn(List.of(b.getId())).stream().findFirst().orElse(null);
        Summary s = summary(b, d, BusinessTime.today(clock));
        if (d == null) {
            return new BillSettlement(s.paymentStatus(), s.overdue(), s.outstanding(), false, List.of(), null);
        }
        List<MoneyAllocation> live = allocations.findByDueIdInAndReleasedAtIsNull(List.of(d.getId()));
        Map<UUID, BigDecimal> perCredit = new LinkedHashMap<>();
        live.forEach(a -> perCredit.merge(a.getCreditId(), a.getAmount(), BigDecimal::add));
        boolean waived = d.getLateFeeWaived().signum() > 0;
        Map<UUID, FlatCredit> creditOf = credits.findAllById(perCredit.keySet()).stream().collect(Collectors.toMap(FlatCredit::getId, Function.identity()));
        List<BillAllocation> rows = new ArrayList<>();
        BigDecimal hidden = BigDecimal.ZERO;
        for (Map.Entry<UUID, BigDecimal> e : perCredit.entrySet()) {
            FlatCredit c = creditOf.get(e.getKey());
            if (!visible.test(c)) {
                hidden = hidden.add(e.getValue());
                continue;
            }
            rows.add(c.getKind() == CreditKind.OPENING ? new BillAllocation(Source.OPENING_ADVANCE, null, null, c.getReceivedOn(), e.getValue())
                    : new BillAllocation(Source.PAYMENT, c.getPaymentId(), c.getReceiptNumber(), c.getReceivedOn(), e.getValue()));
        }
        rows.sort(Comparator.comparing(BillAllocation::receivedOn).thenComparing(r -> r.receiptNumber() == null ? "" : r.receiptNumber()));
        return new BillSettlement(s.paymentStatus(), s.overdue(), s.outstanding(), waived, rows, hidden.signum() == 0 ? null : hidden.setScale(2));
    }
}
