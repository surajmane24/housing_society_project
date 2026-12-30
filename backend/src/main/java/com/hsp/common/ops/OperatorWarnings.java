package com.hsp.common.ops;

import com.hsp.common.ops.OperatorWarningStore.Ended;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Tells the person who runs the server about a problem that only the log shows (B-073, design 8.2): a WARN line, and a mail in English when {@code HSP_OPERATOR_EMAIL}
 * is set. One cause is told at most once in 24 hours, and once more when it has ended, also with two servers and after a restart. Everything holds ids and figures only.
 *
 * <p>The mail is sent on a thread of its own from a mail class of its own, so it can neither delay nor use up a login code (AC-B073.6). A problem here never reaches the
 * caller. Call it outside a transaction.
 */
@Component
public class OperatorWarnings {

    /** The kinds of the table {@code operator_warning}. */
    public enum Kind { COMPLAINT_CLOCK, MEMORY_HIGH, MEMORY_RISING }

    /** @param key what "the same cause" is; society and subject are ids or null */
    public record Cause(Kind kind, String key, UUID society, UUID subject) {

        public static Cause complaint(UUID society, UUID complaint) {
            return new Cause(Kind.COMPLAINT_CLOCK, Kind.COMPLAINT_CLOCK + ":" + complaint, society, complaint);
        }

        static Cause memory(Kind kind, String server) {
            return new Cause(kind, kind + ":" + server, null, null);
        }
    }

    static final Duration NOT_AGAIN_FOR = Duration.ofHours(24);
    /** The clock of the complaints runs every 5 minutes on every server: what two servers see within 4 minutes is one run. */
    static final Duration ONE_RUN = Duration.ofMinutes(4);
    /** Not seen for so long: a whole run went by without the problem, on every server. */
    static final Duration A_RUN_WITHOUT = Duration.ofMinutes(9);

    private static final Logger log = LoggerFactory.getLogger(OperatorWarnings.class);

    private final OperatorWarningStore store;
    private final OperatorMail mail;
    private final OpsProperties settings;
    private final Clock clock;
    private final ThreadPoolExecutor thread;

    public OperatorWarnings(OperatorWarningStore store, OperatorMail mail, OpsProperties settings, Clock clock) {
        this.store = store;
        this.mail = mail;
        this.settings = settings;
        this.clock = clock;
        this.thread = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(40), r -> {
            Thread t = new Thread(r, "operator-warnings");
            t.setDaemon(true);
            return t;
        });
        this.thread.allowCoreThreadTimeOut(true);
    }

    @PreDestroy
    void stop() {
        thread.shutdownNow();
    }

    /** AC-B073.1: this complaint could not be done in this run. The warning comes after {@code clock-fail-runs} runs in a row. */
    public void complaintFailed(UUID society, UUID complaint) {
        quietly(() -> {
            Cause cause = Cause.complaint(society, complaint);
            Instant now = clock.instant();
            OptionalInt runs = store.seen(cause, now, ONE_RUN);
            if (runs.isPresent() && runs.getAsInt() >= settings.clockFailRuns() && store.claim(cause, now, NOT_AGAIN_FOR)) {
                tell("a complaint fails in every run", "The clock of the complaints could not do its work for one complaint in " + runs.getAsInt()
                        + " runs in a row. Complaint " + complaint + " of society " + society + ". The other complaints are not affected.",
                        "The error itself is in the log of the server: look for \"Complaint clock: complaint " + complaint + " was left out\".");
            }
        });
    }

    /** After a run of all societies: a complaint that went through, was closed or is gone is told as ended. Not those of a society whose run broke off: nobody knows. */
    public void complaintRunDone(Collection<UUID> societiesNotLookedAt) {
        quietly(() -> {
            Instant now = clock.instant();
            for (Ended e : store.end(Kind.COMPLAINT_CLOCK, null, now, now.minus(A_RUN_WITHOUT), societiesNotLookedAt)) {
                if (e.warned()) {
                    tell("ended: a complaint fails in every run", "Complaint " + e.cause().subject() + " of society " + e.cause().society()
                            + " does not fail any more, or is closed.", "Nothing to do.");
                }
            }
        });
    }

    /** AC-B073.2, .3: the cause is there. Called again as long as it lasts; the figures are those of this moment. */
    void memory(Kind kind, long usedMb, long limitMb, String what) {
        quietly(() -> {
            Cause cause = Cause.memory(kind, settings.serverName());
            Instant now = clock.instant();
            store.seen(cause, now, Duration.ZERO);
            if (store.claim(cause, now, NOT_AGAIN_FOR)) {
                tell(kind == Kind.MEMORY_HIGH ? "the memory is almost full" : "the memory rises for hours",
                        "Server " + settings.serverName() + ": " + what + " It uses " + usedMb + " of " + limitMb + " MB.",
                        "A server that reaches its limit is stopped and started again; whoever works at that moment has to try again. See README, \"Warnings to the operator\".");
            }
        });
    }

    void memoryEnded(Kind kind, long usedMb, long limitMb) {
        quietly(() -> {
            Instant now = clock.instant();
            for (Ended e : store.end(kind, Cause.memory(kind, settings.serverName()).key(), now, now, Set.of())) {
                if (e.warned()) {
                    tell("ended: " + (kind == Kind.MEMORY_HIGH ? "the memory is almost full" : "the memory rises for hours"),
                            "Server " + settings.serverName() + " uses " + usedMb + " of " + limitMb + " MB.", "Nothing to do.");
                }
            }
        });
    }

    /** The line now, the mail on its own thread. */
    private void tell(String subject, String what, String next) {
        log.warn("Operator warning: {}. {}", subject, what);
        if (settings.operatorEmail().isEmpty()) {
            return;
        }
        try {
            thread.execute(() -> quietly(() -> send("HSP warning: " + subject, what + "\n\n" + next)));
        } catch (RejectedExecutionException e) {
            log.error("Operator warning: the mail was not sent (too many are waiting)");
        }
    }

    private void send(String subject, String text) {
        if (!mail.takePlace()) {
            log.error("Operator warning: the mail was not sent (the limit of warning mails of this day is reached)");
            return;
        }
        List<Duration> tries = settings.mailTries();
        for (Duration pause : tries) {
            try {
                Thread.sleep(pause);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            OperatorMail.Result result = mail.send(settings.operatorEmail(), subject, text);
            if (result == OperatorMail.Result.ACCEPTED) {
                return;
            }
            if (result == OperatorMail.Result.NOT_SENT) {
                break;
            }
        }
        log.error("Operator warning: the mail was not sent (the mail server did not take it, or e-mail is off)");
    }

    private static void quietly(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("Operator warning: a warning could not be handled", e);
        }
    }
}
