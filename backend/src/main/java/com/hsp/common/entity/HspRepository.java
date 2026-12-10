package com.hsp.common.entity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Base of every repository. Behaves like {@link JpaRepository} except that every {@code delete*} method is a soft
 * delete (sets deleted_at / deleted_by) and the entity's {@code @SQLRestriction} hides deleted rows (BR-2).
 */
@NoRepositoryBean
public interface HspRepository<T extends AuditedEntity, ID> extends JpaRepository<T, ID> {}
