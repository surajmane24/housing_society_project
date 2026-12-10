package com.hsp.common.tenancy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The society (tenant) the current thread works for (ADR-005). From F-002 the authentication filter fills it from
 * the JWT; tests and background jobs use {@link #runAs}. Always restored in {@code finally}, so a pooled thread
 * never keeps a society from an earlier request.
 *
 * <p>With no society set, tenant queries return nothing and saves are refused (fail closed).
 */
public final class SocietyContext {

    /** Resolver answer when no society is set. Matches no row, and the database CHECK forbids it as a society id. */
    public static final UUID NO_SOCIETY = new UUID(0L, 0L);
    /** Marker for platform work that spans societies (Hibernate sees it as the "root" tenant). */
    public static final UUID PLATFORM = new UUID(-1L, -1L);

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private SocietyContext() {}

    /** The society of this thread, or null when none is set. */
    public static UUID current() {
        return CURRENT.get();
    }

    /** The one real society of this thread. Refused when none is set, and for {@link #PLATFORM}, which is not a society. */
    public static UUID require() {
        UUID id = CURRENT.get();
        if (id == null || id.equals(NO_SOCIETY) || id.equals(PLATFORM)) {
            throw new HspException(ErrorCode.SOCIETY_CONTEXT_MISSING, "No society in context");
        }
        return id;
    }

    public static void set(UUID societyId) {
        CURRENT.set(societyId);
    }

    public static void clear() {
        CURRENT.remove();
    }

    /**
     * Runs the action for another society. Call it outside a transaction: Hibernate fixes the society when the
     * session opens, so a switch inside a transaction would silently keep working on the first society.
     */
    public static <T> T runAs(UUID societyId, Supplier<T> action) {
        UUID previous = CURRENT.get();
        if (!Objects.equals(previous, societyId) && TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Cannot switch society inside a transaction; call runAs outside it");
        }
        CURRENT.set(societyId);
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    public static void runAs(UUID societyId, Runnable action) {
        runAs(societyId, () -> {
            action.run();
            return null;
        });
    }

    /** For jobs that really must see every society (billing runs, reports). Easy to spot in a code review. */
    public static <T> T runAsPlatform(Supplier<T> action) {
        return runAs(PLATFORM, action);
    }

    private static void restore(UUID previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
