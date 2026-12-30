package com.hsp.flat.service;

import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatLinkRepository.MemberLinkRow;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.FlatRepository.FlatLabelRow;
import com.hsp.people.dto.Residence;
import com.hsp.people.service.ResidenceLookup;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The flat module's answer to the people module's port (ADR-009): the labels of the current flats of people. */
@Component
public class FlatResidenceLookup implements ResidenceLookup {

    private final FlatLinkRepository links;
    private final FlatRepository flats;

    public FlatResidenceLookup(FlatLinkRepository links, FlatRepository flats) {
        this.links = links;
        this.flats = flats;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Residence> residencesOf(UUID memberId) {
        return links.findAllOfMember(memberId).stream()
                .sorted(java.util.Comparator.comparing((FlatLink l) -> l.getMovedOutOn() != null)
                        .thenComparing(l -> l.getMovedOutOn() == null ? java.time.LocalDate.MIN : l.getMovedOutOn(), java.util.Comparator.reverseOrder())
                        .thenComparing(l -> l.getFlat().getLabel(), FlatLabelOrder.NATURAL))
                .map(l -> new Residence(l.getFlat().getId(), l.getFlat().getLabel(), l.getRelation().name(), l.getHousehold().name(), l.getMovedInOn(),
                        l.getMovedInOn() == null ? l.getCreatedAt().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate() : null, l.getMovedOutOn(),
                        l.getMovedOutOn() == null))
                .toList();
    }

    /**
     * Two queries, the links and then the flats by id, instead of one join (the way of F-010 BUG-7): for all 6,000 people of a large society the join
     * took 4 seconds while the database had no statistics of these tables (F-008 T-13).
     */
    @Override
    @Transactional(readOnly = true)
    public Map<UUID, List<String>> currentFlatLabels(Collection<UUID> memberIds) {
        Map<UUID, List<String>> out = new LinkedHashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        Map<UUID, TreeMap<String, String>> sorted = new LinkedHashMap<>();
        List<MemberLinkRow> current = links.findCurrentLinkRowsOfMembers(memberIds, EnumSet.allOf(LinkRelation.class));
        if (current.isEmpty()) {
            return out;
        }
        Map<UUID, String> labelOf = flats.findLabelRows(current.stream().map(MemberLinkRow::getFlatId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(FlatLabelRow::getId, f -> f.getWingCode() + "-" + f.getNumber()));
        for (MemberLinkRow link : current) {
            String label = labelOf.get(link.getFlatId());
            if (label != null) { // a deleted flat has no label
                sorted.computeIfAbsent(link.getMemberId(), k -> new TreeMap<>(FlatLabelOrder.NATURAL)).put(label, label);
            }
        }
        sorted.forEach((id, labels) -> out.put(id, List.copyOf(labels.values())));
        return out;
    }
}
