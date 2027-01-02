package com.hsp.billing.repository;

import com.hsp.billing.entity.Bill;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.common.entity.HspRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Enum values are always passed as parameters, never as text in the JPQL (design 4.6). The list query comes with the query service. */
@Transactional(readOnly = true)
public interface BillRepository extends HspRepository<Bill, UUID>, JpaSpecificationExecutor<Bill> {

    @Query("select b.flatId from Bill b where b.billingMonth = :month and b.kind = :kind and b.status = :status")
    List<UUID> liveFlatIds(@Param("month") LocalDate month, @Param("kind") BillKind kind, @Param("status") BillStatus status);

    /** The latest billing month of any bill of this kind, live or cancelled (D-10). The month rules ask for MONTHLY: a one-time bill never moves them (F-006 AC-8.7). */
    @Query("select max(b.billingMonth) from Bill b where b.kind = :kind")
    Optional<LocalDate> latestMonth(@Param("kind") BillKind kind);

    /** Live bills that carry a late-fee rule, with the charges of their due (never the late-fee part): the first of the three queries of a run (F-005 design 5.4). */
    @Query("""
            select b.id as billId, b.flatId as flatId, b.billNumber as billNumber, b.dueDate as dueDate, b.lateFeeMethod as lateFeeMethod, b.lateFeeRate as lateFeeRate,
                   b.lateFeeAmount as lateFeeAmount, b.lateFeeGraceDays as lateFeeGraceDays, d.charges as charges
            from Bill b, FlatDue d where d.billId = b.id and d.voidedAt is null and b.status = :issued and b.lateFeeMethod is not null
            """)
    List<LateBill> lateBills(@Param("issued") BillStatus issued);

    /** What the sums above the bills list need of a bill. */
    interface Summed {
        UUID getId();

        java.math.BigDecimal getTotal();

        BillKind getKind();
    }

    interface LateBill {
        UUID getBillId();

        UUID getFlatId();

        String getBillNumber();

        LocalDate getDueDate();

        com.hsp.billing.entity.LateFeeMethod getLateFeeMethod();

        java.math.BigDecimal getLateFeeRate();

        java.math.BigDecimal getLateFeeAmount();

        Short getLateFeeGraceDays();

        java.math.BigDecimal getCharges();
    }

    /** The flats of these bills; the financial years are those of the numbers, so that the index on them is used. */
    @Query("select b.billNumber as billNumber, b.flatId as flatId from Bill b where b.financialYear in :years and b.billNumber in :numbers and b.status = :status")
    List<FlatOfBill> flatsOfBills(@Param("years") java.util.Collection<String> years, @Param("numbers") java.util.Collection<String> numbers, @Param("status") BillStatus status);

    /** The flats of the bills that have one of these numbers in some year. */
    @Query("select b.billNumber as billNumber, b.flatId as flatId from Bill b where b.numberInYear in :numbers and b.status = :status")
    List<FlatOfBill> flatsOfBillsInAnyYear(@Param("numbers") java.util.Collection<Integer> numbers, @Param("status") BillStatus status);

    interface FlatOfBill {
        String getBillNumber();

        UUID getFlatId();
    }

    boolean existsByKind(BillKind kind);

    boolean existsByFlatId(UUID flatId);

    List<Bill> findByBillingMonthAndStatusAndKind(LocalDate billingMonth, BillStatus status, BillKind kind);

    @EntityGraph(attributePaths = "lines")
    Optional<Bill> findWithLinesById(UUID id);

    /** F-010 8.1: id, flat and total of every bill of a run, in one query (one BILL_ISSUED request per bill). */
    @Query("select b.id as id, b.flatId as flatId, b.total as total from Bill b where b.billRunId = :run")
    List<RunBill> idsAndFlatsOfRun(@Param("run") UUID run);

    interface RunBill {
        UUID getId();

        UUID getFlatId();

        java.math.BigDecimal getTotal();
    }

    /** The bills of a one-time charge with this status, for "cancel whole charge" (F-006 AC-5.3). */
    List<Bill> findByOneTimeChargeIdAndStatus(UUID oneTimeChargeId, BillStatus status);

    /** Id, flat and total of every bill of a one-time charge, in one query (one CHARGE_ISSUED request per bill, F-006 design 8). */
    @Query("select b.id as id, b.flatId as flatId, b.total as total from Bill b where b.oneTimeChargeId = :charge")
    List<RunBill> chargeBills(@Param("charge") UUID charge);

    /** How many bills of each charge are live and cancelled, and what they add up to (F-006 design 5.5): the status of a charge is read here, never stored. */
    @Query("select b.oneTimeChargeId as chargeId, b.status as status, count(b) as bills, sum(b.total) as total from Bill b where b.oneTimeChargeId in :charges group by b.oneTimeChargeId, b.status")
    List<ChargeCount> chargeCounts(@Param("charges") java.util.Collection<UUID> charges);

    interface ChargeCount {
        UUID getChargeId();

        BillStatus getStatus();

        long getBills();

        java.math.BigDecimal getTotal();
    }
}
