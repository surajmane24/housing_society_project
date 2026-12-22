package com.hsp.notification.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * SPI of the owning feature (D-8, design 5.8): refines the Recipients of its types at processing time with its own visibility
 * code. It may drop candidates and gives each kept Recipient his own Values ({@link Recipient#withValues}), for example a tenant's
 * own amounts. F-010 never computes such Values itself (C-3, BR-6).
 */
public interface NotificationAudience {

    /** What the audience gets to decide on. {@code values} are the request's Values (no secret is ever among them). */
    record AudienceRequest(String type, UUID flatId, Source source, Map<String, Value> values) {}

    /** The type codes this audience refines. */
    Set<String> types();

    /** The Recipients to keep, each with his own Values. Candidates are Active and unique. */
    List<Recipient> refine(AudienceRequest request, List<Recipient> candidates);

    /**
     * {@link #refine} of several requests of one batch, in the same order, with the same answer each (BUG-7, AC-1.6): an audience may
     * read what it needs for all of them at once, but must decide each request only from its own flat, Source, Values and candidates
     * (never another request's). The default refines one after the other.
     */
    default List<List<Recipient>> refineAll(List<AudienceRequest> requests, List<List<Recipient>> candidates) {
        List<List<Recipient>> out = new ArrayList<>(requests.size());
        for (int i = 0; i < requests.size(); i++) {
            out.add(refine(requests.get(i), candidates.get(i)));
        }
        return out;
    }
}
