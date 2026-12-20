package com.hsp.billing.service;

import com.hsp.billing.entity.AllocationPart;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.repository.BillLateFeeRepository;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillRepository.LateBill;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.billing.service.BillDraft.LateFeeDraft;
import com.hsp.billing.service.BillDraft.LateFeeItem;
import com.hsp.billing.service.LateFeeCalculator.Money;
import com.hsp.billing.service.LateFeeCalculator.Result;
import com.hsp.billing.service.LateFeeCalculator.Rule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Works out the late fee of every flat for a run on day R (design 5.4, D-6): THREE read queries for the whole society, all projections,
 * and no query per bill: the late bills, the money on their charges, and what was charged already (waived fees count as charged).
 */
@Component
public class LateFeeReader {

    private final BillRepository bills;
    private final MoneyAllocationRepository allocations;
    private final BillLateFeeRepository lateFees;

    public LateFeeReader(BillRepository bills, MoneyAllocationRepository allocations, BillLateFeeRepository lateFees) {
        this.bills = bills;
        this.allocations = allocations;
        this.lateFees = lateFees;
    }

    /** The late fee to charge on a bill made on {@code run}, by flat. A flat without a late fee is not in the map. */
    @Transactional(readOnly = true)
    public Map<UUID, LateFeeDraft> forRun(LocalDate run) {
        List<LateBill> late = bills.lateBills(BillStatus.ISSUED);
        Map<UUID, LateFeeDraft> out = new HashMap<>();
        if (late.isEmpty()) {
            return out;
        }
        Map<UUID, List<Money>> money = new HashMap<>();
        allocations.chargeMoney(AllocationPart.CHARGES).forEach(m -> money.computeIfAbsent(m.getBillId(), k -> new ArrayList<>()).add(new Money(m.getReceivedOn(), m.getAmount())));
        Map<UUID, BigDecimal> charged = new HashMap<>();
        lateFees.alreadyCharged(BillStatus.ISSUED).forEach(c -> charged.put(c.getLateBillId(), c.getAmount()));
        Map<UUID, List<LateFeeItem>> perFlat = new HashMap<>();
        for (LateBill b : late) {
            Rule rule = new Rule(b.getLateFeeMethod(), b.getLateFeeRate(), b.getLateFeeAmount(), b.getLateFeeGraceDays());
            Result r = LateFeeCalculator.compute(b.getDueDate(), rule, b.getCharges(), money.getOrDefault(b.getBillId(), List.of()), run, charged.getOrDefault(b.getBillId(), BigDecimal.ZERO));
            if (r != null) {
                perFlat.computeIfAbsent(b.getFlatId(), k -> new ArrayList<>()).add(new LateFeeItem(b.getBillId(), b.getBillNumber(), r.days(), r.countedTo(), r.dueSoFar(), r.alreadyCharged(), r.amount()));
            }
        }
        perFlat.forEach((flat, items) -> {
            items.sort(Comparator.comparing(LateFeeItem::billNumber));
            out.put(flat, new LateFeeDraft(items.stream().map(LateFeeItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add), items));
        });
        return out;
    }
}
