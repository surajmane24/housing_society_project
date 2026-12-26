package com.hsp.common.entity;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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

    /**
     * Every match in this order, read {@code size} at a time while the caller goes through them, so that 50,000 rows do not lie in memory (F-012 design 5.6). The id
     * is the last order, so no row comes twice or is left out. Each step forgets the entities of the step before: only in a transaction that changes no entity, and
     * with REPEATABLE READ when others may write meanwhile.
     */
    Iterable<T> inChunks(Specification<T> spec, Sort sort, int size);

    /**
     * The same for a query that is no specification, or for rows that need more than the entity: {@code step} reads one page and may add to all its rows at once
     * what they need.
     */
    <R> Iterable<R> inSteps(Function<Pageable, List<R>> step, Sort sort, int size);
}
