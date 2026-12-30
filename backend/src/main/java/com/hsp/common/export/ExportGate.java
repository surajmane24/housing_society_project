package com.hsp.common.export;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.export.ReportDocument.Head;
import com.hsp.common.pdf.PdfException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The one way a report or a list leaves HSP as a file (F-012 US-11, ADR-018 point 5). In this order: one file of a person at a time, one file of a society at a
 * time on this server (B-004: one society cannot take all places), a place on this server, the number of files in the last hour, the work, the count and the audit
 * row. All reads of a file see one moment (REPEATABLE READ), and the count row and the audit row commit with it: a file that was refused or failed leaves nothing.
 * One exception: a file that went over the time limit counts, so that nobody can ask for it again and again (B-083). The gate checks no permission; the address does.
 */
@Component
public class ExportGate {

    private static final Logger log = LoggerFactory.getLogger(ExportGate.class);
    /** Told to a person who found both places of the server, or the one of his society, taken. */
    private static final int BUSY_RETRY_SECONDS = 60;

    /**
     * What a feature gives.
     *
     * @param fileReport the report in the file name
     * @param filePeriod the period in the file name; null: a file about today
     * @param rows       how many rows of data the file holds
     * @param period     for the audit row: codes and days only; empty: today
     * @param filters    for the audit row: codes, ids, days and yes or no only, never what somebody typed
     */
    public record Content(ReportDocument document, String fileReport, String filePeriod, long rows, Map<String, ?> period, Map<String, ?> filters) {}

    private final Set<UUID> inWork = ConcurrentHashMap.newKeySet();
    /** The societies that hold a place of this server now. A person who waits for the place of his own society takes none of the others. */
    private final Set<UUID> societies = new HashSet<>();
    private final Semaphore places;
    private final ExportProperties properties;
    private final TransactionTemplate snapshot;
    private final TransactionTemplate counting;
    private final AdvisoryLock locks;
    private final ExportTries tries;
    private final AuditLog audit;
    private final ExportNames names;
    private final Clock clock;

    public ExportGate(ExportProperties properties, PlatformTransactionManager transactions, AdvisoryLock locks, ExportTries tries, AuditLog audit, ExportNames names, Clock clock) {
        this.properties = properties;
        this.places = new Semaphore(properties.maxConcurrent(), true);
        this.snapshot = new TransactionTemplate(transactions);
        this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.snapshot.setTimeout(Math.toIntExact(properties.timeLimit().toSeconds()));
        this.counting = new TransactionTemplate(transactions);
        this.locks = locks;
        this.tries = tries;
        this.audit = audit;
        this.names = names;
        this.clock = clock;
    }

    /**
     * @param work reads the data and describes the file; runs in the transaction of the file. It counts the rows and calls {@link #refuseTooLarge} before it reads them.
     * @throws HspException as {@link #guard}
     */
    public ExportedFile make(CurrentUser caller, ExportKind kind, ExportFormat format, Supplier<Content> work) {
        return guard(caller, kind, () -> rendered(caller, kind, format, work));
    }

    /**
     * The checks and the count of every export, for one that makes its file and writes its audit row itself (B-085: the flats).
     *
     * @param work makes the whole file; runs in the transaction of the file
     * @throws HspException {@code EXPORT_IN_PROGRESS}, {@code EXPORT_SERVER_BUSY}, {@code RATE_LIMITED}, {@code EXPORT_TOOK_TOO_LONG}, or what {@code work} throws
     */
    public <T> T guard(CurrentUser caller, ExportKind kind, Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("An export runs in a transaction of its own; call the gate outside one");
        }
        UUID member = caller.memberId();
        if (!inWork.add(member)) {
            throw inProgress();
        }
        try {
            if (!takePlace(caller.societyId())) {
                throw new HspException(ErrorCode.EXPORT_SERVER_BUSY, "All places for exports are taken").with("retryAfterSeconds", BUSY_RETRY_SECONDS);
            }
            try {
                return snapshot.execute(status -> counted(caller, work));
            } catch (HspException e) {
                throw e;
            } catch (RuntimeException e) {
                if (!TimeLimitReached.in(e)) {
                    throw e;
                }
                log.warn("Export {} went over the time limit of {} s ({})", kind, properties.timeLimit().toSeconds(), e.getClass().getSimpleName());
                throw tookTooLong(caller, kind);
            } finally {
                givePlaceBack(caller.societyId());
            }
        } finally {
            inWork.remove(member);
        }
    }

    /** At most {@code max} rows, and at most 2,000 in a PDF (AC-9.5, RF-3). */
    public void refuseTooLarge(ExportFormat format, long rows, int max) {
        refuseTooLarge(format, rows, max, "ROWS");
    }

    /** @param reason says in the answer which limit it was */
    public void refuseTooLarge(ExportFormat format, long rows, int max, String reason) {
        if (format == ExportFormat.PDF && rows > properties.maxRows().pdf()) {
            throw new HspException(ErrorCode.EXPORT_TOO_LARGE, "Too many rows for a PDF").withDetail("error.EXPORT_TOO_LARGE.PDF_ROWS").with("reason", "PDF_ROWS")
                    .with("limit", properties.maxRows().pdf());
        }
        if (rows > max) {
            throw new HspException(ErrorCode.EXPORT_TOO_LARGE, "Too many rows for a file").with("reason", reason).with("limit", max);
        }
    }

    /** For a list that is exported only for a period (AC-10.1, AC-10.3); called before {@link #make}, so it takes no place. */
    public static HspException periodMissing() {
        return new HspException(ErrorCode.EXPORT_PERIOD_REQUIRED, "The export needs a period").with("reason", "MISSING");
    }

    public static HspException periodTooLong(int maxDays) {
        return new HspException(ErrorCode.EXPORT_PERIOD_REQUIRED, "The period of the export is too long", List.of(), String.valueOf(maxDays))
                .withDetail("error.EXPORT_PERIOD_REQUIRED.TOO_LONG").with("reason", "TOO_LONG").with("maxDays", maxDays);
    }

    /** The answer after the roll-back; the try is counted in a transaction of its own, by the error handler. */
    private HspException tookTooLong(CurrentUser caller, ExportKind kind) {
        HspException answer = new HspException(ErrorCode.EXPORT_TOOK_TOO_LONG, "The export went over its time limit")
                .recordAfterRollback(() -> counting.executeWithoutResult(status -> tries.record(caller.societyId(), caller.memberId())));
        return kind.hasShorterPeriod() ? answer : answer.withDetail("error.EXPORT_TOOK_TOO_LONG.NO_PERIOD").with("reason", "NO_PERIOD");
    }

    private <T> T counted(CurrentUser caller, Supplier<T> work) {
        UUID society = caller.societyId();
        UUID member = caller.memberId();
        tries.allowStatements(properties.timeLimit());
        if (!locks.tryLock("export:" + society + ":" + member)) {
            throw inProgress(); // on another server
        }
        tries.requireRoom(society, member);
        T result = work.get();
        tries.record(society, member);
        return result;
    }

    private ExportedFile rendered(CurrentUser caller, ExportKind kind, ExportFormat format, Supplier<Content> work) {
        long start = System.nanoTime();
        UUID society = caller.societyId();
        Instant now = clock.instant();
        Content content = work.get();
        Head head = new Head(names.society(society), "Made on " + DateText.dateTime(now) + " IST by " + names.person(caller.memberId()));
        byte[] bytes = render(head, content.document(), format);
        audit.record(AuditAction.EXPORT, society, new AuditLog.Target("export", null), detail(kind, format, content));
        log.info("Export {} {}: {} rows, {} ms, {} bytes", kind, format, content.rows(), (System.nanoTime() - start) / 1_000_000, bytes.length);
        return new ExportedFile(bytes, ExportFileName.of(content.fileReport(), content.filePeriod(), now.atZone(BusinessTime.ASIA_KOLKATA).toLocalDate(), format), format);
    }

    private static byte[] render(Head head, ReportDocument document, ExportFormat format) {
        try {
            return switch (format) {
                case XLSX -> XlsxReportRenderer.render(head, document);
                case PDF -> PdfReportRenderer.render(head, document);
            };
        } catch (PdfException e) {
            throw new HspException(ErrorCode.DOCUMENT_FAILED, "The PDF could not be made");
        }
    }

    private static Map<String, Object> detail(ExportKind kind, ExportFormat format, Content content) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("report", kind.name());
        detail.put("format", format.name());
        detail.put("rows", content.rows());
        if (!content.period().isEmpty()) {
            detail.put("period", content.period());
        }
        if (!content.filters().isEmpty()) {
            detail.put("filters", content.filters());
        }
        return detail;
    }

    private static HspException inProgress() {
        return new HspException(ErrorCode.EXPORT_IN_PROGRESS, "Another export of the same person is still being made");
    }

    /** Waits at most {@code slot-wait} for both together. */
    private boolean takePlace(UUID society) {
        long end = System.nanoTime() + properties.slotWait().toNanos();
        try {
            synchronized (societies) {
                while (societies.contains(society)) {
                    long left = end - System.nanoTime();
                    if (left <= 0) {
                        return false;
                    }
                    TimeUnit.NANOSECONDS.timedWait(societies, left);
                }
                societies.add(society);
            }
            boolean taken = false;
            try {
                taken = places.tryAcquire(Math.max(0, end - System.nanoTime()), TimeUnit.NANOSECONDS);
                return taken;
            } finally {
                if (!taken) {
                    leave(society);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void givePlaceBack(UUID society) {
        places.release();
        leave(society);
    }

    private void leave(UUID society) {
        synchronized (societies) {
            societies.remove(society);
            societies.notifyAll();
        }
    }
}
