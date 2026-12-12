package com.hsp.flat.service;

import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.people.service.ResidenceLookup;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The flat module's answer to the people module's port (ADR-009): the labels of the current flats of people. */
@Component
public class FlatResidenceLookup implements ResidenceLookup {

    private final FlatLinkRepository links;

    public FlatResidenceLookup(FlatLinkRepository links) {
        this.links = links;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, List<String>> currentFlatLabels(Collection<UUID> memberIds) {
        Map<UUID, List<String>> out = new LinkedHashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        Map<UUID, TreeMap<String, String>> sorted = new LinkedHashMap<>();
        for (Object[] row : links.currentLabelsOf(memberIds)) {
            String label = row[1] + "-" + row[2];
            sorted.computeIfAbsent((UUID) row[0], k -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)).put(label, label);
        }
        sorted.forEach((id, labels) -> out.put(id, List.copyOf(labels.values())));
        return out;
    }
}
