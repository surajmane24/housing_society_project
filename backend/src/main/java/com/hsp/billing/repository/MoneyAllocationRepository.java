package com.hsp.billing.repository;

import com.hsp.billing.entity.AllocationOrigin;
import com.hsp.billing.entity.MoneyAllocation;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface MoneyAllocationRepository extends HspRepository<MoneyAllocation, UUID> {

    List<MoneyAllocation> findByDueIdInAndReleasedAtIsNull(Collection<UUID> dueIds);

    List<MoneyAllocation> findByCreditIdInAndReleasedAtIsNull(Collection<UUID> creditIds);

    /** All allocations of one payment (its credit), released or not, in the order they were made. */
    List<MoneyAllocation> findByPaymentIdOrderByCreatedAtAscIdAsc(UUID paymentId);

    /** The lowest receipt number of a payment that gave money to this due when it was recorded and is not reversed; null when none (AC-8.6). */
    @Query("select min(c.receiptNumber) from MoneyAllocation a, FlatCredit c where c.id = a.creditId and a.dueId = :dueId and a.origin = :origin and c.voidedAt is null")
    String livePaymentReceiptOfDue(@Param("dueId") UUID dueId, @Param("origin") AllocationOrigin origin);

    /** Bills among these that have an allocation of this origin (released or not) whose credit is not voided (trap 9). */
    @Query("select distinct a.billId from MoneyAllocation a, FlatCredit c where c.id = a.creditId and a.billId in :billIds and a.origin = :origin and c.voidedAt is null")
    List<UUID> billIdsWithLivePayment(@Param("billIds") Collection<UUID> billIds, @Param("origin") AllocationOrigin origin);

    /** Live money on the charges of bills, per bill and date received (live credits only): the second query of a run (F-005 design 5.4). */
    @Query("""
            select a.billId as billId, c.receivedOn as receivedOn, sum(a.amount) as amount
            from MoneyAllocation a, FlatCredit c
            where c.id = a.creditId and a.part = :charges and a.releasedAt is null and c.voidedAt is null and a.billId is not null
            group by a.billId, c.receivedOn
            """)
    List<ChargeMoney> chargeMoney(@Param("charges") com.hsp.billing.entity.AllocationPart charges);

    /** Live bills of a flat that hold live money from a live payment received on or after {@code from}: a new owner sees them (AC-16.1). */
    @Query("select distinct a.billId from MoneyAllocation a, FlatCredit c where c.id = a.creditId and a.flatId = :flatId and a.billId is not null and a.releasedAt is null and c.voidedAt is null and c.kind = :payment and c.receivedOn >= :from")
    List<UUID> billIdsPaidSince(@Param("flatId") UUID flatId, @Param("from") java.time.LocalDate from, @Param("payment") com.hsp.billing.entity.CreditKind payment);

    interface ChargeMoney {
        UUID getBillId();

        java.time.LocalDate getReceivedOn();

        java.math.BigDecimal getAmount();
    }
}
