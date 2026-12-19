package com.hsp.billing.repository;

import com.hsp.billing.entity.BillRun;
import com.hsp.billing.entity.BillRunStatus;
import com.hsp.common.entity.HspRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface BillRunRepository extends HspRepository<BillRun, UUID> {

    boolean existsByBillingMonthAndStatus(LocalDate billingMonth, BillRunStatus status);

    @Query("select r from BillRun r where (:month is null or r.billingMonth = :month) and (:status is null or r.status = :status)")
    Page<BillRun> search(@Param("month") LocalDate month, @Param("status") BillRunStatus status, Pageable pageable);
}
