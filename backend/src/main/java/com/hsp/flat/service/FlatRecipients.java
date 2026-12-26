package com.hsp.flat.service;

import com.hsp.common.text.SearchText;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F-010 port (design 5.1, trap 5): who lives in a flat now, for the Recipient rule {@code FlatResidents} (later also wing and all
 * residents), and the flats a member has a current link to (BR-17: Inbox items of other flats are hidden). Ended links never match
 * (AC-1.5). Joins the caller's transaction; the notification module never reads {@code FlatLink} itself.
 */
@Service
public class FlatRecipients {

    /** A current link: flat, member, relation, and from when the member may see the flat's bills ({@link FlatBillingFacts#visibleFrom}). */
    public record FlatLinkFact(UUID flatId, UUID memberId, LinkRelation relation, LocalDate visibleFrom) {}

    private final FlatLinkRepository links;
    private final FlatRepository flats;

    public FlatRecipients(FlatLinkRepository links, FlatRepository flats) {
        this.links = links;
        this.flats = flats;
    }

    /** The labels ({@code A-302}) of these flats of the society (Inbox items, log). */
    @Transactional(readOnly = true)
    public Map<UUID, String> labels(Collection<UUID> flatIds) {
        Map<UUID, String> out = new HashMap<>();
        if (!flatIds.isEmpty()) {
            flats.findAllById(Set.copyOf(flatIds)).forEach(f -> out.put(f.getId(), f.getLabel()));
        }
        return out;
    }

    /** The flats whose label contains the text, in any case, with the dash ({@code a-302}) or without it ({@code a302}); for a search "by flat" in another module. */
    @Transactional(readOnly = true)
    public Set<UUID> flatIdsByLabel(String text) {
        return Set.copyOf(flats.findIdsByLabelPattern(SearchText.contains(text)));
    }

    /** The current links of these flats with one of these relations. */
    @Transactional(readOnly = true)
    public List<FlatLinkFact> currentLinks(Collection<UUID> flatIds, Set<LinkRelation> relations) {
        if (flatIds.isEmpty() || relations.isEmpty()) {
            return List.of();
        }
        // BUG-7 (AC-1.6): the links come from the link table alone and the live flats from the flat table alone; the join of both
        // was planned on the statistics of tables loaded moments before and scanned the whole society once per flat (seconds per call)
        Set<UUID> live = new HashSet<>(flats.findLiveIds(Set.copyOf(flatIds)));
        return links.findCurrentOfFlatIds(Set.copyOf(flatIds)).stream()
                .filter(l -> relations.contains(l.getRelation()) && live.contains(l.getFlat().getId()))
                .map(l -> new FlatLinkFact(l.getFlat().getId(), l.getMemberId(), l.getRelation(), FlatBillingFacts.visibleFrom(l)))
                .toList();
    }

    /** The flats the member has a current link to, of any relation (BR-17, R-6). */
    @Transactional(readOnly = true)
    public Set<UUID> currentFlatIds(UUID memberId) {
        Set<UUID> out = new LinkedHashSet<>();
        for (FlatLink l : links.findCurrentOfMember(memberId)) {
            out.add(l.getFlat().getId());
        }
        return out;
    }

    /**
     * F-010 SEC-7 (T-END): for each (flat, member) pair among these flats and members, the relations of the pair's current links; a
     * pair without a current link is missing. One query for a whole claimed batch of Deliveries.
     */
    @Transactional(readOnly = true)
    public Map<FlatMember, Set<LinkRelation>> currentRelationsBetween(Collection<UUID> flatIds, Collection<UUID> memberIds) {
        Map<FlatMember, Set<LinkRelation>> out = new HashMap<>();
        if (flatIds.isEmpty() || memberIds.isEmpty()) {
            return out;
        }
        for (FlatLinkRepository.CurrentLinkRow r : links.findCurrentLinksBetween(Set.copyOf(flatIds), Set.copyOf(memberIds))) {
            out.computeIfAbsent(new FlatMember(r.getFlatId(), r.getMemberId()), k -> java.util.EnumSet.noneOf(LinkRelation.class)).add(r.getRelation());
        }
        return out;
    }

    /** A flat and a member (the key of {@link #currentRelationsBetween}). */
    public record FlatMember(UUID flatId, UUID memberId) {}

    /** The flats the member has a current link to, each with the relations of those links (F-010 R-6a: relation-bound items). */
    @Transactional(readOnly = true)
    public Map<UUID, Set<LinkRelation>> currentRelations(UUID memberId) {
        Map<UUID, Set<LinkRelation>> out = new HashMap<>();
        for (FlatLink l : links.findCurrentOfMember(memberId)) {
            out.computeIfAbsent(l.getFlat().getId(), k -> java.util.EnumSet.noneOf(LinkRelation.class)).add(l.getRelation());
        }
        return out;
    }
}
