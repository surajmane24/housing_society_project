package com.hsp.common.entity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Base of every repository. Behaves like {@link JpaRepository} except that every {@code delete*} method is a soft
 * delete (sets deleted_at / deleted_by) and the entity's {@code @SQLRestriction} hides deleted rows (BR-2).
 */
@NoRepositoryBean
public interface HspRepository<T extends AuditedEntity, ID> extends JpaRepository<T, ID> {

    /**
     * Raises the version of a loaded entity by one, now, whatever else is changed or not. Use it when a change touches
     * only a related record (the name of the person of a membership), so that the version the client holds is outdated
     * anyway (design 5.5). Needs a transaction.
     */
    void forceIncrementVersion(T entity);
}
