package com.hsp.society.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.society.entity.Society;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;

@Transactional(readOnly = true)
public interface SocietyRepository extends HspRepository<Society, UUID> {

    /** The row lock that serialises the changes of people inside one society (design 5.5). Needs a transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    Optional<Society> findWithLockById(UUID id);
}
