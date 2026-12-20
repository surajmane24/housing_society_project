package com.hsp.billing.service;

import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * F-005 US-7 (AC-7.4, trap 9): a bill that got money from a payment WHEN that payment was recorded (allocation origin PAYMENT) cannot
 * be cancelled while the payment is live. Released allocations count too: a waiver may have released part of the money, and the
 * payment still paid this bill. A bill settled only from an advance (origin ADVANCE) can be cancelled. One query for all bills; the
 * message names the bill with the lowest number.
 */
@Component
public class BillPaymentPolicy implements BillCancellationPolicy {

    private final MoneyAllocationRepository allocations;

    public BillPaymentPolicy(MoneyAllocationRepository allocations) {
        this.allocations = allocations;
    }

    @Override
    public void check(List<Bill> bills) {
        if (bills.isEmpty()) {
            return;
        }
        Set<UUID> paid = Set.copyOf(allocations.billIdsWithLivePayment(bills.stream().map(Bill::getId).toList(), AllocationOrigin.PAYMENT));
        bills.stream().filter(b -> paid.contains(b.getId())).min(Comparator.comparing(Bill::getBillNumber)).ifPresent(b -> {
            throw new HspException(ErrorCode.BILL_HAS_PAYMENT, "Bill " + b.getBillNumber() + " has a payment", List.of(), b.getBillNumber()).with("billNumber", b.getBillNumber());
        });
    }
}
