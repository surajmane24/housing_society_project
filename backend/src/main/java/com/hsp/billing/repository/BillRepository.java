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

    /** The latest billing month of any bill, live or cancelled (D-10). */
    @Query("select max(b.billingMonth) from Bill b")
    Optional<LocalDate> latestMonth();

    /** Live bills that carry a late-fee rule, with the charges of their due (never the late-fee part): the first of the three queries of a run (F-005 design 5.4). */
    @Query("""
            select b.id as billId, b.flatId as flatId, b.billNumber as billNumber, b.dueDate as dueDate, b.lateFeeMethod as lateFeeMethod, b.lateFeeRate as lateFeeRate,
                   b.lateFeeAmount as lateFeeAmount, b.lateFeeGraceDays as lateFeeGraceDays, d.charges as charges
            from Bill b, FlatDue d where d.billId = b.id and d.voidedAt is null and b.status = :issued and b.lateFeeMethod is not null
            """)
    List<LateBill> lateBills(@Param("issued") BillStatus issued);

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

    boolean existsBy();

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
}
