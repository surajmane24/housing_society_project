package com.hsp.common.testsupport;

import com.hsp.common.storage.FileScanner;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * TEST ONLY (B-065). The virus check of the settings (the stand-in, with the prod profile the real one), which a test can switch off or hold. Every call also
 * proves that no transaction and no connection is held while a file is checked. Call {@link #repair()} in {@code @AfterEach}.
 */
@Component
@Primary
public class ScriptedScanner implements FileScanner {

    /** A PDF with this text waits in the check while {@link #holdSlowFiles()} is on. */
    public static final String SLOW = "a slow file";

    private final FileScanner real;
    private final AtomicInteger waiting = new AtomicInteger();
    private volatile boolean away;
    private volatile CountDownLatch held;

    public ScriptedScanner(@Qualifier("fileScanner") FileScanner real) {
        this.real = real;
    }

    /** From now on the scan service is not available. */
    public void goAway() {
        away = true;
    }

    /** From now on a PDF with {@link #SLOW} in it is not answered before {@link #repair()}, at most a minute. */
    public void holdSlowFiles() {
        held = new CountDownLatch(1);
    }

    /** Files that are held right now. */
    public int waiting() {
        return waiting.get();
    }

    public void repair() {
        CountDownLatch h = held;
        held = null;
        if (h != null) {
            h.countDown();
        }
        away = false;
    }

    @Override
    public Result scan(byte[] content) {
        if (TransactionSynchronizationManager.isActualTransactionActive() || !TransactionSynchronizationManager.getResourceMap().isEmpty()) {
            throw new AssertionError("a database connection is held while a file is checked for viruses");
        }
        CountDownLatch h = held;
        if (h != null && new String(content, StandardCharsets.ISO_8859_1).contains(SLOW)) {
            waiting.incrementAndGet();
            try {
                h.await(1, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                waiting.decrementAndGet();
            }
        }
        return away ? Result.NOT_AVAILABLE : real.scan(content);
    }

    @Override
    public boolean answers() {
        return !away && real.answers();
    }
}
