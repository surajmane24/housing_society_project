package com.hsp.flat.service;

import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.flat.repository.WingRepository;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.people.service.ResidentAccessService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    /** A flat a member may see bills of. {@code visibleFrom}: the first bill date he may see; null (no limit) only for an Owner without "owner since", never for a Tenant (B-048). */
    public record BillViewerLink(UUID flatId, String label, LinkRelation relation, LocalDate visibleFrom) {}

    private final FlatRepository flats;
    private final WingRepository wings;
    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;
    private final ResidentAccessService access;

    public FlatBillingFacts(FlatRepository flats, WingRepository wings, FlatLinkRepository links, TenancyRepository tenancies, ResidentAccessService access) {
        this.flats = flats;
        this.wings = wings;
        this.links = links;
        this.tenancies = tenancies;
        this.access = access;
    }

    /** Who may be the payer of a flat; a family member is not asked for (BR-5 b). */
    private static final Set<LinkRelation> PAYERS = Set.of(LinkRelation.OWNER, LinkRelation.TENANT);

    private static final Comparator<String> BY_TEXT = String.CASE_INSENSITIVE_ORDER;

    @Transactional(readOnly = true)
    public List<BillableFlat> billableFlats() {
        List<Flat> all = new ArrayList<>(flats.findAllWithWing());
        all.sort(Comparator.comparing(Flat::getLabel, FlatLabelOrder.NATURAL).thenComparing(Flat::getId));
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

    /**
     * F-012.1 BR-5 b: the names of the current owners and tenants of every live flat, to find them in a bank text. A flat without one is absent. No order; whoever shows a name asks
     * {@link #primaryOwners}.
     */
    @Transactional(readOnly = true)
    public Map<UUID, List<String>> payerNames() {
        List<UUID> ids = flats.findAllWithWing().stream().map(Flat::getId).toList();
        Map<UUID, List<UUID>> members = new HashMap<>();
        for (int i = 0; i < ids.size(); i += ValuesPerCall.MOST) {
            links.findCurrentOfFlatIds(ids.subList(i, Math.min(ids.size(), i + ValuesPerCall.MOST))).stream().filter(l -> PAYERS.contains(l.getRelation()))
                    .forEach(l -> members.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l.getMemberId()));
        }
        Map<UUID, MemberSummary> names = access.summaries(members.values().stream().flatMap(List::stream).distinct().toList(), false);
        Map<UUID, List<String>> out = new HashMap<>();
        members.forEach((flat, of) -> {
            List<String> known = of.stream().filter(names::containsKey).map(m -> names.get(m).name()).distinct().toList();
            if (!known.isEmpty()) {
                out.put(flat, known);
            }
        });
        return out;
    }

    /**
     * F-012.1 AC-8.4: the last day on which an owner or tenant of the flat started or ended, also when that day is still to come; a flat where that never happened is absent. At
     * most {@link ValuesPerCall#MOST} flats.
     */
    @Transactional(readOnly = true)
    public Map<UUID, LocalDate> lastOccupancyChange(Collection<UUID> flatIds) {
        Map<UUID, LocalDate> out = new HashMap<>();
        if (ValuesPerCall.check(flatIds).isEmpty()) {
            return out;
        }
        links.findLastChanges(flatIds, PAYERS).forEach(r -> {
            later(out, r.getFlatId(), r.getLastIn());
            later(out, r.getFlatId(), r.getLastOut());
            later(out, r.getFlatId(), r.getLastEntered() == null ? null : LocalDate.ofInstant(r.getLastEntered(), BusinessTime.ASIA_KOLKATA));
        });
        tenancies.findLastChanges(flatIds).forEach(r -> {
            later(out, r.getFlatId(), r.getLastIn());
            later(out, r.getFlatId(), r.getLastOut());
        });
        return out;
    }

    private static void later(Map<UUID, LocalDate> days, UUID flat, LocalDate day) {
        if (day != null) {
            days.merge(flat, day, (a, b) -> a.isAfter(b) ? a : b);
        }
    }

    /** Every live flat of the society as a reference, ordered by wing code and flat number (F-005 US-8, US-9). */
    @Transactional(readOnly = true)
    public List<FlatRef> allRefs() {
        List<Flat> all = new ArrayList<>(flats.findAllWithWing());
        all.sort(Comparator.comparing(Flat::getLabel, FlatLabelOrder.NATURAL).thenComparing(Flat::getId));
        return all.stream().map(f -> new FlatRef(f.getId(), f.getWing().getId(), f.getLabel())).toList();
    }

    /** What the wings with a live flat are called: the name, or the code of a wing without one (F-012 AC-8.3). */
    @Transactional(readOnly = true)
    public Map<UUID, String> wingNames() {
        Map<UUID, String> out = new HashMap<>();
        flats.findAllWithWing().forEach(f -> out.put(f.getWing().getId(), name(f.getWing())));
        return out;
    }

    /** The same for one wing, also one without a flat; empty for a deleted wing or one of another society. */
    @Transactional(readOnly = true)
    public Optional<String> wingName(UUID wingId) {
        return wings.findById(wingId).map(FlatBillingFacts::name);
    }

    private static String name(Wing wing) {
        return wing.getName() != null ? wing.getName() : wing.getCode();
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

    /**
     * {@link #billViewerLinks(UUID)} of many members as plain rows (F-010: the Recipients of a money Notification, AC-1.6). Three
     * one-table queries by id instead of one join (BUG-7: a join planned on the statistics of a table loaded moments before can scan
     * the whole society once per row): the current Owner and Tenant links of the members, the labels of their live flats (a link of a
     * deleted flat or wing gives nothing, as before), and the move-in dates of their live tenancies.
     *
     * <p>B-048, fail closed: a Tenant link that gives no date (none of its own, and its tenancy is deleted) is left out, because a link
     * without a date means "no limit" for whoever reads bills.
     */
    @Transactional(readOnly = true)
    public Map<UUID, List<BillViewerLink>> billViewerLinks(Collection<UUID> memberIds) {
        Map<UUID, List<BillViewerLink>> out = new HashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        List<FlatLinkRepository.MemberLinkRow> rows = links.findCurrentLinkRowsOfMembers(memberIds, java.util.EnumSet.of(LinkRelation.OWNER, LinkRelation.TENANT));
        if (rows.isEmpty()) {
            return out;
        }
        Map<UUID, String> labels = new HashMap<>();
        flats.findLabelRows(rows.stream().map(FlatLinkRepository.MemberLinkRow::getFlatId).collect(java.util.stream.Collectors.toSet()))
                .forEach(f -> labels.put(f.getId(), f.getWingCode() + "-" + f.getNumber()));
        java.util.Set<UUID> tenancyIds = rows.stream().map(FlatLinkRepository.MemberLinkRow::getTenancyId).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        Map<UUID, LocalDate> tenancyMovedIn = new HashMap<>();
        if (!tenancyIds.isEmpty()) {
            tenancies.findMoveInDates(tenancyIds).forEach(t -> tenancyMovedIn.put(t.getId(), t.getMovedInOn()));
        }
        for (FlatLinkRepository.MemberLinkRow l : rows) {
            String label = labels.get(l.getFlatId());
            if (label == null) {
                continue; // the flat (or its wing) is deleted: no link to see bills through, as the join gave
            }
            LocalDate from = l.getMovedInOn();
            if (from == null && l.getRelation() == LinkRelation.TENANT) {
                from = l.getTenancyId() == null ? null : tenancyMovedIn.get(l.getTenancyId());
                if (from == null) {
                    continue; // B-048
                }
            }
            out.computeIfAbsent(l.getMemberId(), k -> new ArrayList<>()).add(new BillViewerLink(l.getFlatId(), label, l.getRelation(), from));
        }
        return out;
    }

    /**
     * The current Owner and Tenant links of a member (D-5). An Owner sees from "owner since" (null: no limit, "before" the records start); a Tenant sees bills dated on or after {@code visibleFrom}: his own
     * move-in date, else the date of the tenancy. Family links give nothing. The rule stands once, in the method for many members.
     */
    @Transactional(readOnly = true)
    public List<BillViewerLink> billViewerLinks(UUID memberId) {
        return billViewerLinks(List.of(memberId)).getOrDefault(memberId, List.of());
    }
}
