package com.hsp.billing.repository;

import com.hsp.billing.entity.BillRunSkip;
import com.hsp.common.entity.HspRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface BillRunSkipRepository extends HspRepository<BillRunSkip, UUID> {

    List<BillRunSkip> findByBillRunIdOrderByFlatLabelSortAscFlatLabelAscIdAsc(UUID billRunId);
}
