package com.hsp.flat.service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * What is known about the people of a flat without the flat entity itself: how many flats of each wing have people living in
 * them (Owner-occupied or Rented, BR-9), and whether a flat has or had residents (a flat with history cannot be deleted, AC-4.6).
 * Until the links exist (T-19 on) no flat has people and none has history; T-23 reads the real values here, so the answers of
 * the wing and flat endpoints do not change shape when they arrive.
 */
@Component
public class FlatUsage {

    public Map<UUID, Long> occupiedPerWing(Collection<UUID> wingIds) {
        return Map.of();
    }

    /** True when a link (current or ended; one removed by mistake does not count) or a tenancy exists for the flat. */
    public boolean hasHistory(UUID flatId) {
        return false;
    }
}
