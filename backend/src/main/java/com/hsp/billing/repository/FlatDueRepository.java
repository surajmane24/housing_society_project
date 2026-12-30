package com.hsp.billing.repository;

import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatDue;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface FlatDueRepository extends HspRepository<FlatDue, UUID> {

    /** Dues of these flats that still need money: not voided, outstanding above zero. */
    @Query("select d from FlatDue d where d.flatId in :flatIds and d.voidedAt is null and d.outstanding > 0")
    List<FlatDue> openDues(@Param("flatIds") Collection<UUID> flatIds);

    List<FlatDue> findByBillIdIn(Collection<UUID> billIds);

    /** F-010 AC-16.1: the live bill dues that fall due on this day and are not paid (one DUES_DUE_SOON per bill). */
    @Query("select d from FlatDue d where d.kind = :bill and d.dueDate = :due and d.voidedAt is null and d.outstanding > 0")
    List<FlatDue> openBillDuesOn(@Param("bill") DueKind bill, @Param("due") java.time.LocalDate due);

    /** Live bills of a flat that still have something to pay: a new owner sees them whatever their date (AC-16.1). */
    @Query("select d.billId from FlatDue d where d.flatId = :flatId and d.kind = :bill and d.voidedAt is null and d.outstanding > 0")
    List<UUID> openBillIdsOfFlat(@Param("flatId") UUID flatId, @Param("bill") DueKind bill);

    Optional<FlatDue> findByBillId(UUID billId);

    List<FlatDue> findByOpeningBalanceIdIn(Collection<UUID> openingBalanceIds);

    List<FlatDue> findByKindAndVoidedAtIsNull(DueKind kind);

    boolean existsByFlatId(UUID flatId);

    /** What every flat with an open due owes: one row per flat (D-6). Interface projection; the enum values come as parameters. */
    @Query("""
            select d.flatId as flatId,
                   coalesce(sum(case when d.kind = :opening then d.outstanding else 0 end), 0) as openingDues,
                   coalesce(sum(case when d.kind = :bill then d.outstanding else 0 end), 0) as billsOutstanding,
                   coalesce(sum(d.outstanding), 0) as totalDues,
                   coalesce(sum(case when d.dueDate < :today then d.outstanding else 0 end), 0) as overdueAmount,
                   min(d.dueDate) as oldestDueDate
            from FlatDue d where d.voidedAt is null and d.outstanding > 0 group by d.flatId
            """)
    List<FlatDues> sumPerFlat(@Param("opening") DueKind opening, @Param("bill") DueKind bill, @Param("today") java.time.LocalDate today);

    interface FlatDues {
        UUID getFlatId();

        java.math.BigDecimal getOpeningDues();

        java.math.BigDecimal getBillsOutstanding();

        java.math.BigDecimal getTotalDues();

        java.math.BigDecimal getOverdueAmount();

        java.time.LocalDate getOldestDueDate();
    }

    /** Sum of what is still unpaid on these bills (live dues only). */
    @Query("select coalesce(sum(d.outstanding), 0) from FlatDue d where d.billId in :billIds and d.voidedAt is null")
    java.math.BigDecimal outstandingOfBills(@Param("billIds") Collection<UUID> billIds);

    /** Sum of what is still unpaid on the live bills of a one-time charge (F-006 AC-4.2). */
    @Query("select coalesce(sum(d.outstanding), 0) from FlatDue d, Bill b where b.id = d.billId and b.oneTimeChargeId = :charge and b.status = :issued and d.voidedAt is null")
    java.math.BigDecimal outstandingOfCharge(@Param("charge") UUID charge, @Param("issued") com.hsp.billing.entity.BillStatus issued);
}
