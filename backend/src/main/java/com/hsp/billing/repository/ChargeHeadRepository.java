package com.hsp.billing.repository;

import com.hsp.billing.entity.ChargeHead;
import com.hsp.common.entity.HspRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface ChargeHeadRepository extends HspRepository<ChargeHead, UUID> {

    /** {@code active} null = all heads. */
    @Query("select h from ChargeHead h where (:active is null or h.active = :active)")
    Page<ChargeHead> findByActive(@Param("active") Boolean active, Pageable pageable);

    long countByActiveTrue();

    List<ChargeHead> findByActiveTrueOrderByDisplayOrderAscNameAsc();

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    boolean existsByNameIgnoreCase(String name);
}
