package com.hsp.billing.repository;

import com.hsp.billing.entity.BillLine;
import com.hsp.common.entity.HspRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface BillLineRepository extends HspRepository<BillLine, UUID> {

    /** True when the head is on any bill (live or cancelled): it can then not be deleted or change its method (AC-5.7, AC-5.8). */
    boolean existsByChargeHeadId(UUID chargeHeadId);
}
