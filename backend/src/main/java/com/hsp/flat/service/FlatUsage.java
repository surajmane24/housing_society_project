package com.hsp.flat.service;

import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * What is known about the people of a flat without the flat entity itself: how many flats of each wing have people living in
 * them (Owner-occupied or Rented, BR-9), and whether a flat has or had residents (a flat with history cannot be deleted, AC-4.6).
 */
@Component
public class FlatUsage {

    private final FlatRepository flats;
    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;

    public FlatUsage(FlatRepository flats, FlatLinkRepository links, TenancyRepository tenancies) {
        this.flats = flats;
        this.links = links;
        this.tenancies = tenancies;
    }

    public Map<UUID, Long> occupiedPerWing(Collection<UUID> wingIds) {
        Map<UUID, Long> out = new HashMap<>();
        if (wingIds.isEmpty()) {
            return out;
        }
        for (Object[] row : flats.countOccupiedPerWing(wingIds)) {
            out.put((UUID) row[0], (Long) row[1]);
        }
        return out;
    }

    /** True when a link (current or ended; one removed by mistake does not count) or a tenancy exists for the flat. */
    public boolean hasHistory(UUID flatId) {
        return links.existsByFlat_Id(flatId) || tenancies.existsByFlat_Id(flatId);
    }
}
