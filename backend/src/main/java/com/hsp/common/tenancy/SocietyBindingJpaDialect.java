package com.hsp.common.tenancy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.sql.SQLException;
import org.hibernate.Session;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;

/**
 * Spring's {@link HibernateJpaDialect} plus the society binding right after the transaction began (ADR-012 D-6). Every
 * {@code @Transactional}, {@code TransactionTemplate}, {@code REQUIRES_NEW} and {@code JdbcClient} call inside a transaction passes
 * here, on the connection of the transaction. A failure here is cleaned up by Spring (the transaction does not start).
 */
public class SocietyBindingJpaDialect extends HibernateJpaDialect {

    private final transient DatabaseSocietyBinder binder;

    public SocietyBindingJpaDialect(DatabaseSocietyBinder binder) {
        this.binder = binder;
    }

    @Override
    public Object beginTransaction(EntityManager entityManager, TransactionDefinition definition)
            throws PersistenceException, SQLException, TransactionException {
        Object data = super.beginTransaction(entityManager, definition);
        entityManager.unwrap(Session.class).doWork(binder::bindCurrentSociety);
        return data;
    }
}
