package com.hsp.flat.service;

import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.repository.FlatLinkRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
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

    public FlatRecipients(FlatLinkRepository links) {
        this.links = links;
    }

    /** The current links of these flats with one of these relations. */
    @Transactional(readOnly = true)
    public List<FlatLinkFact> currentLinks(Collection<UUID> flatIds, Set<LinkRelation> relations) {
        if (flatIds.isEmpty() || relations.isEmpty()) {
            return List.of();
        }
        return links.findCurrentOfFlats(List.copyOf(flatIds)).stream()
                .filter(l -> relations.contains(l.getRelation()))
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
}
