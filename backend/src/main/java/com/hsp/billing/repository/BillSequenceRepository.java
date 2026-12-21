package com.hsp.billing.repository;

import com.hsp.billing.entity.BillSequence;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface BillSequenceRepository extends HspRepository<BillSequence, UUID> {

    Optional<BillSequence> findBySeriesAndFinancialYear(SeriesKind series, String financialYear);
}
