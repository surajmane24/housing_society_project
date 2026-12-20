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

    boolean existsBy();

    boolean existsByFlatId(UUID flatId);

    List<Bill> findByBillingMonthAndStatusAndKind(LocalDate billingMonth, BillStatus status, BillKind kind);

    @EntityGraph(attributePaths = "lines")
    Optional<Bill> findWithLinesById(UUID id);
}
