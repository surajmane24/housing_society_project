package com.hsp.billing.service;

import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.AllocationPart;
import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.entity.MoneyAllocation;
import com.hsp.billing.entity.OpeningBalance;
import com.hsp.billing.entity.OpeningKind;
import com.hsp.billing.entity.Payment;
import com.hsp.billing.entity.ReleaseReason;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.MoneyAllocationRepository;
import com.hsp.billing.service.AllocationPlanner.CreditIn;
import com.hsp.billing.service.AllocationPlanner.DueIn;
import com.hsp.billing.service.AllocationPlanner.Piece;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ONLY writer of {@code flat_due}, {@code flat_credit} and {@code money_allocation} (ADR-015, build guard
 * ONE_WRITER_OF_THE_LEDGER). Every operation runs in the caller's transaction while the billing lock is held, and ends with
 * {@link #settle}, so a flat never keeps an advance and an open due together (BR-4). Nothing is deleted: money is released with a
 * reason, a due or credit is voided.
 *
 * <p>Order of writes (trap 6): a payment, bill or opening balance is saved and flushed by its caller; here the credit or due is
 * flushed before an allocation points at it. A voided opening row is flushed before its replacement is inserted (trap 5).
 * The CHECKs of the tables need paid, waived and outstanding to change together (trap 7): the entities do that in memory.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class DuesLedger {

    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;
    private final MoneyAllocationRepository allocations;
    private final BillingLock lock;
    private final Clock clock;

    public DuesLedger(FlatDueRepository dues, FlatCreditRepository credits, MoneyAllocationRepository allocations, BillingLock lock, Clock clock) {
        this.dues = dues;
        this.credits = credits;
        this.allocations = allocations;
        this.lock = lock;
        this.clock = clock;
    }

    /** Bills issued: one due per bill (its late fee comes from {@code lateFeeOf}, by bill id), then advances are used. */
    public void openForBills(List<Bill> bills, Map<UUID, java.math.BigDecimal> lateFeeOf) {
        lock.requireHeld();
        List<FlatDue> created = new ArrayList<>(bills.size());
        for (Bill b : bills) {
            java.math.BigDecimal fee = lateFeeOf.getOrDefault(b.getId(), java.math.BigDecimal.ZERO);
            created.add(FlatDue.forBill(b.getFlatId(), b.getId(), b.getBillNumber(), b.getDueDate(), b.getTotal().subtract(fee), fee));
        }
        dues.saveAllAndFlush(created);
        settle(created.stream().map(FlatDue::getFlatId).collect(Collectors.toCollection(LinkedHashSet::new)), null);
    }

    public void openForBills(List<Bill> bills) {
        openForBills(bills, Map.of());
    }

    /** A payment was saved (and flushed) by the caller: its money becomes a credit and settles the oldest dues. */
    public FlatCredit addPayment(Payment p) {
        lock.requireHeld();
        FlatCredit credit = credits.saveAndFlush(FlatCredit.forPayment(p.getFlatId(), p.getId(), p.getReceiptNumber(), p.getReceivedOn(), p.getAmount()));
        settle(Set.of(p.getFlatId()), credit.getId());
        return credit;
    }

    /** The payment was marked reversed by the caller: every allocation of its credit is released, the credit is voided. */
    public void reversePayment(Payment p) {
        lock.requireHeld();
        FlatCredit credit = credits.findByPaymentId(p.getId()).orElseThrow(() -> new IllegalStateException("A payment without a credit: " + p.getId()));
        releaseCredits(List.of(credit), ReleaseReason.PAYMENT_REVERSED);
        credit.voidIt(clock.instant());
        credits.saveAndFlush(credit);
        settle(Set.of(p.getFlatId()), null);
    }

    /**
     * Bills cancelled (one or a whole month): release the money of ALL their dues and void them FIRST, then settle once (trap 8),
     * so money freed by one bill is not given to another bill that is cancelled in the same call.
     */
    public void cancelBills(List<Bill> bills) {
        lock.requireHeld();
        if (bills.isEmpty()) {
            return;
        }
        List<FlatDue> due = dues.findByBillIdIn(bills.stream().map(Bill::getId).toList());
        releaseDues(due, ReleaseReason.BILL_CANCELLED);
        due.forEach(d -> d.voidIt(clock.instant()));
        dues.saveAllAndFlush(due);
        settle(due.stream().map(FlatDue::getFlatId).collect(Collectors.toCollection(LinkedHashSet::new)), null);
    }


    /**
     * An opening balance of a flat is set, changed or cleared. {@code oldRow} and {@code newRow} are saved (and flushed, the old one
     * soft-deleted) by the caller; either may be null. Money from or to the old amount is released (OPENING_CHANGED), then the new
     * dues or advance are inserted and settled.
     */
    public void replaceOpening(UUID flatId, OpeningBalance oldRow, OpeningBalance newRow, LocalDate asOn) {
        lock.requireHeld();
        if (oldRow != null) {
            if (oldRow.getKind() == OpeningKind.DUES) {
                FlatDue d = dues.findByOpeningBalanceId(oldRow.getId()).orElseThrow(() -> new IllegalStateException("Opening dues without a due"));
                releaseDues(List.of(d), ReleaseReason.OPENING_CHANGED);
                d.voidIt(clock.instant());
                dues.saveAndFlush(d);
            } else {
                FlatCredit c = credits.findByOpeningBalanceId(oldRow.getId()).orElseThrow(() -> new IllegalStateException("Opening advance without a credit"));
                releaseCredits(List.of(c), ReleaseReason.OPENING_CHANGED);
                c.voidIt(clock.instant());
                credits.saveAndFlush(c);
            }
        }
        if (newRow != null) {
            if (newRow.getKind() == OpeningKind.DUES) {
                dues.saveAndFlush(FlatDue.forOpening(flatId, newRow.getId(), asOn, newRow.getAmount()));
            } else {
                credits.saveAndFlush(FlatCredit.forOpening(flatId, newRow.getId(), asOn, newRow.getAmount()));
            }
        }
        settle(Set.of(flatId), null);
    }

    /**
     * The whole late fee of a bill is waived (BR-13). The late-fee money already given to it is released (LATE_FEE_WAIVED) and
     * becomes free again, then the due waives its whole late fee and the flat is settled (the freed money pays the oldest dues, or
     * stays as advance). The bill row is never touched.
     */
    public java.math.BigDecimal waiveLateFee(UUID billId) {
        lock.requireHeld();
        FlatDue d = dues.findByBillId(billId).orElseThrow(() -> new IllegalStateException("A bill without a due: " + billId));
        List<MoneyAllocation> live = allocations.findByDueIdInAndReleasedAtIsNull(List.of(d.getId())).stream().filter(a -> a.getPart() == AllocationPart.LATE_FEE).toList();
        release(live, ReleaseReason.LATE_FEE_WAIVED);
        java.math.BigDecimal waived = d.getLateFee();
        d.waiveLateFee();
        dues.saveAndFlush(d);
        settle(Set.of(d.getFlatId()), null);
        return waived;
    }

    /** The "As on" date changed: live opening dues get the new due date, live opening credits the new date received. */
    public void moveAsOn(LocalDate asOn) {
        lock.requireHeld();
        List<FlatDue> d = dues.findByKindAndVoidedAtIsNull(DueKind.OPENING);
        d.forEach(x -> x.setDueDate(asOn));
        dues.saveAllAndFlush(d);
        List<FlatCredit> c = credits.findByKindAndVoidedAtIsNull(CreditKind.OPENING);
        c.forEach(x -> x.setReceivedOn(asOn));
        credits.saveAllAndFlush(c);
    }

    /** Releases the live allocations of these dues: the money goes back to its credits. */
    private void releaseDues(Collection<FlatDue> due, ReleaseReason reason) {
        if (due.isEmpty()) {
            return;
        }
        release(allocations.findByDueIdInAndReleasedAtIsNull(due.stream().map(FlatDue::getId).toList()), reason);
    }

    /** Releases the live allocations of these credits: the money goes back to the dues. */
    private void releaseCredits(Collection<FlatCredit> credit, ReleaseReason reason) {
        if (credit.isEmpty()) {
            return;
        }
        release(allocations.findByCreditIdInAndReleasedAtIsNull(credit.stream().map(FlatCredit::getId).toList()), reason);
    }

    private void release(List<MoneyAllocation> live, ReleaseReason reason) {
        if (live.isEmpty()) {
            return;
        }
        Map<UUID, FlatDue> dueOf = dues.findAllById(live.stream().map(MoneyAllocation::getDueId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(FlatDue::getId, Function.identity()));
        Map<UUID, FlatCredit> creditOf = credits.findAllById(live.stream().map(MoneyAllocation::getCreditId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(FlatCredit::getId, Function.identity()));
        var now = clock.instant();
        for (MoneyAllocation a : live) {
            dueOf.get(a.getDueId()).removePaid(a.getPart(), a.getAmount());
            creditOf.get(a.getCreditId()).addUsed(a.getAmount().negate());
            a.release(reason, now);
        }
        allocations.saveAll(live);
        dues.saveAll(dueOf.values());
        credits.saveAll(creditOf.values());
        // flush the release before anything is voided or settled, so the CHECKs see paid and used already lowered
        allocations.flush();
    }

    /**
     * Gives the open credits of the flats to their open dues (BR-3, BR-4). {@code newCreditId} marks the pieces of the payment that was
     * just recorded as origin PAYMENT; every other piece is ADVANCE.
     */
    void settle(Set<UUID> flatIds, UUID newCreditId) {
        if (flatIds.isEmpty()) {
            return;
        }
        Map<UUID, FlatDue> dueById = new HashMap<>();
        Map<UUID, List<DueIn>> dueIn = new HashMap<>();
        for (FlatDue d : dues.openDues(flatIds)) {
            dueById.put(d.getId(), d);
            dueIn.computeIfAbsent(d.getFlatId(), k -> new ArrayList<>()).add(new DueIn(d.getId(), d.getKind(), d.getDueDate(), d.getBillNumber(), d.chargesOpen(), d.lateFeeOpen()));
        }
        Map<UUID, FlatCredit> creditById = new HashMap<>();
        Map<UUID, List<CreditIn>> creditIn = new HashMap<>();
        for (FlatCredit c : credits.openCredits(flatIds)) {
            creditById.put(c.getId(), c);
            creditIn.computeIfAbsent(c.getFlatId(), k -> new ArrayList<>()).add(new CreditIn(c.getId(), c.getKind(), c.getReceivedOn(), c.getReceiptNumber(), c.getRemaining()));
        }
        List<MoneyAllocation> made = new ArrayList<>();
        for (UUID flat : flatIds) {
            if (!dueIn.containsKey(flat) || !creditIn.containsKey(flat)) {
                continue;
            }
            for (Piece p : AllocationPlanner.plan(dueIn.get(flat), creditIn.get(flat))) {
                FlatDue d = dueById.get(p.dueId());
                FlatCredit c = creditById.get(p.creditId());
                AllocationOrigin origin = p.creditId().equals(newCreditId) ? AllocationOrigin.PAYMENT : AllocationOrigin.ADVANCE;
                made.add(new MoneyAllocation(c, d, p.part(), origin, p.amount()));
                d.addPaid(p.part(), p.amount());
                c.addUsed(p.amount());
            }
        }
        if (made.isEmpty()) {
            return;
        }
        dues.saveAll(dueById.values());
        credits.saveAll(creditById.values());
        allocations.saveAll(made);
        allocations.flush();
    }
}
