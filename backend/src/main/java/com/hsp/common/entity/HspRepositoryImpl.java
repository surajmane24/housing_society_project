package com.hsp.common.entity;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.Clock;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.Function;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.DeleteSpecification;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Soft-delete implementation behind {@link HspRepository} (built by {@link HspRepositoryFactoryBean}). */
public class HspRepositoryImpl<T extends AuditedEntity, ID> extends SimpleJpaRepository<T, ID>
        implements HspRepository<T, ID> {

    private final Clock clock;
    private final AuditorAware<String> auditor;
    private final EntityManager entityManager;

    public HspRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager em, Clock clock,
            AuditorAware<String> auditor) {
        super(entityInformation, em);
        this.clock = clock;
        this.auditor = auditor;
        this.entityManager = em;
    }

    @Override
    @Transactional
    public void forceIncrementVersion(T entity) {
        entityManager.lock(entity, jakarta.persistence.LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    @Override
    public Iterable<T> inChunks(Specification<T> spec, Sort sort, int size) {
        return inSteps(page -> query(spec, page.getSort()).setFirstResult(Math.toIntExact(page.getOffset())).setMaxResults(page.getPageSize()).getResultList(), sort, size);
    }

    @Override
    public <R> Iterable<R> inSteps(Function<Pageable, List<R>> step, Sort sort, int size) {
        Sort stable = sort.getOrderFor("id") != null ? sort : sort.and(Sort.by("id"));
        return () -> new Iterator<>() {

            private Iterator<R> chunk = Collections.emptyIterator();
            private int steps;
            private boolean last;

            @Override
            public boolean hasNext() {
                if (!chunk.hasNext() && !last) {
                    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
                        throw new IllegalStateException("inChunks is read inside a transaction");
                    }
                    if (steps > 0) {
                        entityManager.clear();
                    }
                    List<R> next = step.apply(PageRequest.of(steps++, size, stable));
                    last = next.size() < size;
                    chunk = next.iterator();
                }
                return chunk.hasNext();
            }

            @Override
            public R next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return chunk.next();
            }
        };
    }

    /** Not {@code getQuery} of the base class: that works only inside a call of the repository, and the steps are read after it. */
    private TypedQuery<T> query(Specification<T> spec, Sort sort) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(getDomainClass());
        Root<T> root = query.from(getDomainClass());
        Predicate match = spec.toPredicate(root, query, cb);
        if (match != null) {
            query.where(match);
        }
        return entityManager.createQuery(query.select(root).orderBy(QueryUtils.toOrders(sort, root, cb)));
    }

    @Override
    @Transactional
    public void delete(T entity) {
        // a lazy reference (member.getPerson()) is a proxy: the mark must be set on the real object, not on the proxy
        @SuppressWarnings("unchecked")
        T real = (T) org.hibernate.Hibernate.unproxy(entity);
        if (real.isDeleted()) {
            return;
        }
        real.markDeleted(clock.instant(), auditor.getCurrentAuditor().orElse("system"));
        save(real);
    }

    @Override
    @Transactional
    public void deleteById(ID id) {
        findById(id).ifPresent(this::delete);
    }

    @Override
    @Transactional
    public void deleteAllById(Iterable<? extends ID> ids) {
        ids.forEach(this::deleteById);
    }

    @Override
    @Transactional
    public void deleteAll(Iterable<? extends T> entities) {
        entities.forEach(this::delete);
    }

    @Override
    @Transactional
    public void deleteAll() {
        findAll().forEach(this::delete);
    }

    @Override
    @Transactional
    public void deleteAllInBatch(Iterable<T> entities) {
        deleteAll(entities);
    }

    @Override
    @Transactional
    public void deleteAllInBatch() {
        deleteAll();
    }

    @Override
    @Transactional
    public void deleteAllByIdInBatch(Iterable<ID> ids) {
        deleteAllById(ids);
    }

    /** Would be a physical bulk delete (BR-2). Load the records and use {@link #deleteAll(Iterable)} instead. */
    @Override
    public long delete(DeleteSpecification<T> spec) {
        throw new UnsupportedOperationException("Physical bulk delete is not allowed; use deleteAll(entities)");
    }
}
