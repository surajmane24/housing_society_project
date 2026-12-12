package com.hsp.common.entity;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.domain.DeleteSpecification;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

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
