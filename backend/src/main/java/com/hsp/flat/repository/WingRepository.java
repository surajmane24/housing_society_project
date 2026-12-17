package com.hsp.flat.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.flat.entity.Wing;
import java.util.UUID;

/** Wings of the society of the request (the tenant filter of {@code BaseEntity} does the scoping). */
@Transactional(readOnly = true)
public interface WingRepository extends HspRepository<Wing, UUID> {
}
