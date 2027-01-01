package com.hsp.statement.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.statement.entity.RememberedPayer;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.transaction.annotation.Transactional;

/** Who paid for which flat (US-8). Only {@code com.hsp.statement} uses it (guard rail {@code STATEMENT_STAYS_ALONE}). */
@Transactional(readOnly = true)
public interface RememberedPayerRepository extends HspRepository<RememberedPayer, UUID>, JpaSpecificationExecutor<RememberedPayer> {

    /** At most {@link com.hsp.common.entity.ValuesPerCall#MOST} keys. */
    List<RememberedPayer> findByPayerKeyIn(Collection<String> keys);

    List<RememberedPayer> findByFlatId(UUID flatId);
}
