package com.hsp.society.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.society.entity.Society;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

@Transactional(readOnly = true)
public interface SocietyRepository extends HspRepository<Society, UUID> {

    /** The row lock that serialises the changes of people inside one society (design 5.5). Needs a transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    Optional<Society> findWithLockById(UUID id);

    /** The same lock without waiting for it: empty when another transaction holds it (SKIP LOCKED). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    @Query("select s from Society s where s.id = :id")
    Optional<Society> findWithLockIfFree(UUID id);
}
