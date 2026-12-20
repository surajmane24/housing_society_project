package com.hsp.billing.service;

import com.hsp.billing.dto.PaymentResult.LateFeeHint;
import com.hsp.billing.entity.AllocationPart;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillLateFee;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.LateFeeMethod;
import com.hsp.billing.entity.LateFeeWaiver;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.repository.BillLateFeeRepository;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.LateFeeWaiverRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * After a payment dated in the past (F-005 AC-12.5): which late fees already charged on live bills counted days that this payment
 * would have stopped. Only a hint for the committee, who may then waive; nothing is changed here (design 5.4).
 */
@Component
public class LateFeeHints {

    private final MoneyAllocationRepository allocations;
    private final BillLateFeeRepository items;
    private final BillRepository bills;
    private final LateFeeWaiverRepository waivers;

    public LateFeeHints(MoneyAllocationRepository allocations, BillLateFeeRepository items, BillRepository bills, LateFeeWaiverRepository waivers) {
        this.allocations = allocations;
        this.items = items;
        this.bills = bills;
        this.waivers = waivers;
    }

    public List<LateFeeHint> after(Payment p) {
        Set<UUID> paidBills = allocations.findByPaymentIdOrderByCreatedAtAscIdAsc(p.getId()).stream()
                .filter(a -> a.getPart() == AllocationPart.CHARGES && a.getBillId() != null && !a.isReleased()).map(a -> a.getBillId()).collect(Collectors.toSet());
        if (paidBills.isEmpty()) {
            return List.of();
        }
        List<BillLateFee> charged = items.findByLateBillIdIn(paidBills);
        if (charged.isEmpty()) {
            return List.of();
        }
        Map<UUID, Bill> holders = bills.findAllById(charged.stream().map(BillLateFee::getBillId).collect(Collectors.toSet())).stream()
                .filter(b -> b.getStatus() == BillStatus.ISSUED).collect(Collectors.toMap(Bill::getId, b -> b));
        Set<UUID> waived = waivers.findByBillIdIn(holders.keySet()).stream().map(LateFeeWaiver::getBillId).collect(Collectors.toSet());
        Map<UUID, Bill> late = bills.findAllById(paidBills).stream().collect(Collectors.toMap(Bill::getId, b -> b));
        Map<UUID, BigDecimal> perHolder = new HashMap<>();
        for (BillLateFee i : charged) {
            Bill h = holders.get(i.getBillId());
            if (h == null || waived.contains(h.getId())) {
                continue;
            }
            boolean affected = h.getLateFeeMethod() == LateFeeMethod.FIXED_AMOUNT
                    ? !p.getReceivedOn().isAfter(late.get(i.getLateBillId()).getDueDate().plusDays(h.getLateFeeGraceDays() == null ? 0 : h.getLateFeeGraceDays()))
                    : !p.getReceivedOn().isAfter(i.getCountedTo());
            if (affected) {
                perHolder.merge(h.getId(), i.getAmount(), BigDecimal::add);
            }
        }
        List<LateFeeHint> out = new ArrayList<>();
        perHolder.forEach((id, amount) -> out.add(new LateFeeHint(id, holders.get(id).getBillNumber(), amount)));
        out.sort(Comparator.comparing(LateFeeHint::billNumber));
        return out;
    }
}
