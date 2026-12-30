package com.hsp.common.limit;

import com.hsp.common.error.HspException;
import com.hsp.common.limit.PersonPlaces.Place;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Whoever waits for a lock of a whole society holds a database connection. So only a few requests of one society wait on this server, over all its locks together;
 * the next one is refused at once and has changed nothing (B-120, ADR-019). Every lock that all changes of a society share goes through here. A lock of one person,
 * one number or one complaint need not: {@link CallerPlaces} holds those. Operator commands and jobs are not requests and are never refused.
 */
@Component
public class SocietyWaits {

    private static final String LIMIT = "society-busy";

    private final PersonPlaces places;

    public SocietyWaits(CallerPlacesProperties figures) {
        places = new PersonPlaces(figures.societyWaits().waiting(), 0, Duration.ZERO);
    }

    /**
     * Takes a lock: at once when it is free, else after waiting for it.
     *
     * @param now  tries the lock without waiting; true also when this transaction already has it
     * @param wait waits until it has the lock
     * @throws HspException {@code RATE_LIMITED} with the limit {@code society-busy}: too many already wait
     */
    public void lock(UUID society, BooleanSupplier now, Runnable wait) {
        if (!inRequest()) {
            wait.run();
        } else if (!now.getAsBoolean()) {
            try (Place place = place(society).orElseThrow(() -> CallerPlaces.refused(LIMIT, 2))) {
                wait.run();
            }
        }
    }

    /** The refusal of {@link #lock}: nothing of the request was looked at yet, so nothing of it may be used up. */
    public static boolean isRefusal(HspException e) {
        return LIMIT.equals(e.properties().get("limit"));
    }

    /** A place to wait in, for a lock that waits in its own way. Empty: too many already wait. */
    public Optional<Place> place(UUID society) {
        return inRequest() ? places.take(society) : Optional.of(() -> {});
    }

    private static boolean inRequest() {
        return RequestContextHolder.getRequestAttributes() != null;
    }

    /** Requests of this society that wait at this moment. */
    public long waiting(UUID society) {
        return places.inUse(society);
    }
}
