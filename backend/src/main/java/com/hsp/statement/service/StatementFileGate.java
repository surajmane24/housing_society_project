package com.hsp.statement.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * So many statement files are read at the same moment on this server (D-13): reading the largest one takes a good part of the memory. The next one waits a little and is then
 * refused. Only outside a transaction, so nobody holds a database connection while he waits.
 */
@Component
public class StatementFileGate {

    private final Semaphore places;
    private final StatementProperties properties;

    public StatementFileGate(StatementProperties properties) {
        this.properties = properties;
        this.places = new Semaphore(properties.readsAtATime(), true);
    }

    public <T> T read(Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A statement file is read outside a transaction");
        }
        boolean mine;
        try {
            mine = places.tryAcquire(properties.readWait().toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            mine = false;
        }
        if (!mine) {
            throw new HspException(ErrorCode.STATEMENT_READER_BUSY, "Other statement files are being read").with("retryAfterSeconds", Math.max(1, properties.readWait().toSeconds()));
        }
        try {
            return work.get();
        } finally {
            places.release();
        }
    }
}
