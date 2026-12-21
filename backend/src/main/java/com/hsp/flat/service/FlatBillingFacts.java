package com.hsp.flat.service;

import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What billing may know about flats (F-004 D-4). Billing may not use the flat repositories, so this is its one door: every live
 * flat with use, area, occupancy and owner names; flat references by id; and the flats a member may see bills of. The rules stay
 * where they are: occupancy is {@link LinkQueryService#occupancy} (BR-9). All methods join the caller's transaction.
 */
@Service
public class FlatBillingFacts {

    /** A live flat as billing needs it. {@code ownerNames}: current Owner links, primary first, then by name, then by member id. */
    public record BillableFlat(UUID flatId, UUID wingId, String label, FlatUse use, BigDecimal area, Occupancy occupancy, List<String> ownerNames) {}

    public record FlatRef(UUID flatId, UUID wingId, String label) {}

    /** A flat a member may see bills of. {@code visibleFrom} is null for an Owner; for a Tenant the first bill date he may see. */
    public record BillViewerLink(UUID flatId, String label, LinkRelation relation, LocalDate visibleFrom) {}

    private final FlatRepository flats;
    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;
    private final ResidentAccessService access;

    public FlatBillingFacts(FlatRepository flats, FlatLinkRepository links, TenancyRepository tenancies, ResidentAccessService access) {
        this.flats = flats;
        this.links = links;
        this.tenancies = tenancies;
        this.access = access;
    }

    private static final Comparator<String> BY_TEXT = String.CASE_INSENSITIVE_ORDER;

    @Transactional(readOnly = true)
    public List<BillableFlat> billableFlats() {
        List<Flat> all = new ArrayList<>(flats.findAllWithWing());
        all.sort(Comparator.comparing((Flat f) -> f.getWing().getCode(), BY_TEXT).thenComparing(Flat::getNumber, BY_TEXT).thenComparing(Flat::getId));
        if (all.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = all.stream().map(Flat::getId).toList();
        Map<UUID, List<FlatLink>> byFlat = new HashMap<>();
        links.findCurrentOfFlats(ids).forEach(l -> byFlat.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l));
        Map<UUID, Tenancy> tenancyOf = new HashMap<>();
        tenancies.findCurrentOf(ids).forEach(t -> tenancyOf.put(t.getFlat().getId(), t));
        List<UUID> ownerMembers = byFlat.values().stream().flatMap(List::stream).filter(l -> l.getRelation() == LinkRelation.OWNER)
                .map(FlatLink::getMemberId).distinct().toList();
        Map<UUID, MemberSummary> names = access.summaries(ownerMembers, false);
        List<BillableFlat> out = new ArrayList<>(all.size());
        for (Flat f : all) {
            List<FlatLink> current = byFlat.getOrDefault(f.getId(), List.of());
            List<FlatLink> owners = current.stream().filter(l -> l.getRelation() == LinkRelation.OWNER && names.containsKey(l.getMemberId()))
                    .sorted(Comparator.comparing((FlatLink l) -> !l.isPrimary())
                            .thenComparing(l -> names.get(l.getMemberId()).name(), BY_TEXT)
                            .thenComparing(FlatLink::getMemberId))
                    .toList();
            boolean hasOwner = current.stream().anyMatch(l -> l.getRelation() == LinkRelation.OWNER);
            Occupancy occupancy = LinkQueryService.occupancy(f.isOwnerLivesHere(), hasOwner, tenancyOf.containsKey(f.getId()));
            out.add(new BillableFlat(f.getId(), f.getWing().getId(), f.getLabel(), f.getUse(), f.getArea(), occupancy,
                    owners.stream().map(l -> names.get(l.getMemberId()).name()).toList()));
        }
        return out;
    }

    /** The name of the primary owner of each flat (the primary link first, then by name); a flat without a current owner is absent (F-005 US-6, US-9). */
    @Transactional(readOnly = true)
    public Map<UUID, String> primaryOwners(Collection<UUID> flatIds) {
        Map<UUID, String> out = new HashMap<>();
        if (flatIds.isEmpty()) {
            return out;
        }
        Map<UUID, List<FlatLink>> byFlat = new HashMap<>();
        links.findCurrentOfFlats(List.copyOf(flatIds)).stream().filter(l -> l.getRelation() == LinkRelation.OWNER)
                .forEach(l -> byFlat.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l));
        Map<UUID, MemberSummary> names = access.summaries(byFlat.values().stream().flatMap(List::stream).map(FlatLink::getMemberId).distinct().toList(), false);
        byFlat.forEach((flat, owners) -> owners.stream().filter(l -> names.containsKey(l.getMemberId()))
                .min(Comparator.comparing((FlatLink l) -> !l.isPrimary()).thenComparing(l -> names.get(l.getMemberId()).name(), BY_TEXT).thenComparing(FlatLink::getMemberId))
                .ifPresent(l -> out.put(flat, names.get(l.getMemberId()).name())));
        return out;
    }

    /** Every live flat of the society as a reference, ordered by wing code and flat number (F-005 US-8, US-9). */
    @Transactional(readOnly = true)
    public List<FlatRef> allRefs() {
        List<Flat> all = new ArrayList<>(flats.findAllWithWing());
        all.sort(Comparator.comparing((Flat f) -> f.getWing().getCode(), BY_TEXT).thenComparing(Flat::getNumber, BY_TEXT).thenComparing(Flat::getId));
        return all.stream().map(f -> new FlatRef(f.getId(), f.getWing().getId(), f.getLabel())).toList();
    }

    /** Live flats among these ids (a deleted flat or another society's flat is simply absent). */
    @Transactional(readOnly = true)
    public Map<UUID, FlatRef> refs(Collection<UUID> ids) {
        Map<UUID, FlatRef> out = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        for (Flat f : flats.findAllById(ids)) {
            out.put(f.getId(), new FlatRef(f.getId(), f.getWing().getId(), f.getLabel()));
        }
        return out;
    }

    /** {@link #billViewerLinks(UUID)} of many members in one query of plain rows (F-010: the Recipients of a money Notification, AC-1.6). */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, List<BillViewerLink>> billViewerLinks(java.util.Collection<UUID> memberIds) {
        java.util.Map<UUID, List<BillViewerLink>> out = new java.util.HashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        for (var l : links.findCurrentViewerLinks(memberIds, java.util.EnumSet.of(LinkRelation.OWNER, LinkRelation.TENANT))) {
            out.computeIfAbsent(l.getMemberId(), k -> new ArrayList<>()).add(new BillViewerLink(l.getFlatId(), l.getWingCode() + "-" + l.getNumber(), l.getRelation(),
                    visibleFrom(l.getRelation(), l.getMovedInOn(), l.getTenancyMovedInOn())));
        }
        return out;
    }

    /**
     * The current Owner and Tenant links of a member (D-5). An Owner sees from "owner since" (null: no limit, "before" the records start); a Tenant sees bills dated on or after {@code visibleFrom}: his own
     * move-in date, else the date of the tenancy. Family links give nothing.
     */
    @Transactional(readOnly = true)
    public List<BillViewerLink> billViewerLinks(UUID memberId) {
        List<BillViewerLink> out = new ArrayList<>();
        for (FlatLink l : links.findCurrentOfMember(memberId)) {
            if (l.getRelation() == LinkRelation.OWNER || l.getRelation() == LinkRelation.TENANT) {
                out.add(new BillViewerLink(l.getFlat().getId(), l.getFlat().getLabel(), l.getRelation(), visibleFrom(l)));
            }
        }
        return out;
    }

    /**
     * The first date a link may see bills from (D-5): an Owner from "owner since" (null: no limit), a Tenant from his own move-in date,
     * else the date of the tenancy. Family links see nothing (null is returned, the caller does not ask). Shared with
     * {@link FlatRecipients} (F-010), so both use one rule.
     */
    public static LocalDate visibleFrom(FlatLink l) {
        return visibleFrom(l.getRelation(), l.getMovedInOn(), l.getRelation() == LinkRelation.TENANT && l.getMovedInOn() == null && l.getTenancy() != null ? l.getTenancy().getMovedInOn() : null);
    }

    /** The same rule from plain values (the batched rows of {@link #billViewerLinks(java.util.Collection)}). */
    static LocalDate visibleFrom(LinkRelation relation, LocalDate movedInOn, LocalDate tenancyMovedInOn) {
        if (relation == LinkRelation.TENANT) {
            return movedInOn != null ? movedInOn : tenancyMovedInOn;
        }
        return relation == LinkRelation.OWNER ? movedInOn : null;
    }
}
