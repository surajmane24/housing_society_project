package com.hsp.complaint.service;

import com.hsp.common.ops.OperatorWarnings;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.complaint.store.ComplaintStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * What time alone does to complaints (F-009 design 8.1), every five minutes and two minutes after a start: closing what nobody answered for 7 days, the
 * reminders and the weekly summary. What each part does: {@link ComplaintClockWork}.
 *
 * <p>Safe with two servers and after a stop: a row that somebody holds is left for the next run, the state is read under the lock, and everything is done once
 * because the database says so. A society, a part or a complaint with a problem never stops the others (AC-9.10, AC-13.13).
 * A complaint that fails in run after run is told to the operator (B-073).
 */
@Component
@EnableScheduling
public class ComplaintClockJob {

    private static final Logger log = LoggerFactory.getLogger(ComplaintClockJob.class);

    static final int BATCH = 200;
    /** This many complaints one after the other cannot be done: then it is not the complaint, and the rest of the part waits for the next run. */
    static final int GIVE_UP_AFTER = 5;
    private static final UUID FIRST = new UUID(0, 0);

    /** Rows after an id, in the order of their ids, locked; at most so many. */
    @FunctionalInterface
    interface Claim<T> {
        List<T> next(UUID after, int limit);
    }

    private final ComplaintStore store;
    private final ComplaintClockWork work;
    private final TransactionTemplate tx;
    private final OperatorWarnings warnings;
    private final boolean enabled;

    public ComplaintClockJob(ComplaintStore store, ComplaintClockWork work, TransactionTemplate tx, OperatorWarnings warnings, @Value("${hsp.complaint.clock-enabled:true}") boolean enabled) {
        this.store = store;
        this.work = work;
        this.tx = tx;
        this.warnings = warnings;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${hsp.complaint.clock-cron:0 */5 * * * *}", zone = "Asia/Kolkata")
    public void everyFiveMinutes() {
        if (enabled) {
            runOnce();
        }
    }

    @Scheduled(initialDelay = 2, timeUnit = TimeUnit.MINUTES)
    public void afterStart() {
        if (enabled) {
            runOnce();
        }
    }

    public void runOnce() {
        Set<UUID> brokenOff = new HashSet<>();
        for (UUID society : store.societiesWithWork()) {
            if (!run(society)) {
                brokenOff.add(society);
            }
        }
        warnings.complaintRunDone(brokenOff);
    }

    /** One society; a problem is in the log and, for one complaint again and again, told to the operator. False when a part broke off, so nobody knows about the rest. */
    public boolean run(UUID society) {
        try {
            return SocietyContext.runAs(society, () -> {
                boolean[] whole = {true};
                work.parts().forEach((name, part) -> {
                    try {
                        int done = part.applyAsInt(this::inBatches);
                        if (done > 0) {
                            log.info("Complaint clock: society {}, {}: {}", society, name, done);
                        }
                    } catch (RuntimeException e) {
                        whole[0] = false;
                        log.error("Complaint clock: society {}, {} failed", society, name, e);
                    }
                });
                return whole[0];
            });
        } catch (RuntimeException e) {
            log.error("Complaint clock: society {} failed", society, e);
            return false;
        }
    }

    /** How a part goes through its complaints. */
    interface Batches {
        <T> int each(int size, Claim<T> claim, Function<T, UUID> id, Consumer<List<T>> handle);
    }

    /** Each batch in its own transaction. When one fails, its complaints are tried one by one, so that only the one with the problem is left out. */
    private <T> int inBatches(int size, Claim<T> claim, Function<T, UUID> id, Consumer<List<T>> handle) {
        UUID after = FIRST;
        int limit = size;
        int alone = 0;
        int done = 0;
        int failedInARow = 0;
        while (true) {
            UUID from = after;
            int most = limit;
            List<T> rows = new ArrayList<>();
            try {
                tx.executeWithoutResult(status -> {
                    rows.addAll(claim.next(from, most));
                    if (!rows.isEmpty()) {
                        handle.accept(rows);
                    }
                });
                done += rows.size();
                failedInARow = 0;
                if (rows.size() < limit) {
                    return done;
                }
            } catch (RuntimeException e) {
                if (limit == 1 && !rows.isEmpty()) {
                    warnings.complaintFailed(SocietyContext.require(), id.apply(rows.getFirst()));
                }
                if (rows.isEmpty() || limit == 1 && ++failedInARow >= GIVE_UP_AFTER) {
                    throw e;
                }
                if (limit > 1) {
                    alone = rows.size();
                    limit = 1;
                    continue;
                }
                log.error("Complaint clock: complaint {} was left out", id.apply(rows.getFirst()), e);
            }
            after = id.apply(rows.getLast());
            if (limit < size && --alone == 0) {
                limit = size;
            }
        }
    }
}
