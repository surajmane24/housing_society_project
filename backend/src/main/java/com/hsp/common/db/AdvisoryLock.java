package com.hsp.common.db;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * A lock on a text key that lasts until the end of the current transaction ({@code pg_advisory_xact_lock}). Use it to
 * serialise work that no single row can lock, e.g. the first set-up or the limits per mobile number. Always take
 * several locks in the same order, or two requests can wait for each other.
 *
 * <p>On the approved list of direct SQL (ADR-007).
 */
@Component
public class AdvisoryLock {

    private final JdbcClient jdbc;

    public AdvisoryLock(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Like {@link #lock} but never waits: false when somebody else holds the key (a second import of the same society, AC-11.9). */
    public boolean tryLock(String key) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("AdvisoryLock.tryLock needs a running transaction");
        }
        return Boolean.TRUE.equals(jdbc.sql("select pg_try_advisory_xact_lock(hashtextextended(:key, 0))").param("key", key).query(Boolean.class).single());
    }

    public void lock(String key) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("AdvisoryLock.lock needs a running transaction");
        }
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))").param("key", key).query().singleValue();
    }
}
