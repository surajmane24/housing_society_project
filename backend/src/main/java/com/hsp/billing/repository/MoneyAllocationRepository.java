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
}
