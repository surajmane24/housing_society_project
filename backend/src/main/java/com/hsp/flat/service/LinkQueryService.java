package com.hsp.flat.service;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.dto.LinkView;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.dto.OwnerHousehold;
import com.hsp.flat.dto.TenantHousehold;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads of the households of a flat (F-003 US-5 to US-8): who lives there now, who lived there, and the occupancy of BR-9. */
@Service
public class LinkQueryService {

    /** The two households of a flat, ready for the answer. */
    public record Households(OwnerHousehold owner, TenantHousehold tenant, Occupancy occupancy) {}

    /** What a list row of the flat list needs besides the flat: occupancy (BR-9), the primary owner, the primary tenant, the agreement state. */
    public record RowFacts(Occupancy occupancy, String primaryOwnerName, String tenantName, boolean agreementExpired) {}

    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;
    private final ResidentAccessService access;
    private final Clock clock;

    public LinkQueryService(FlatLinkRepository links, TenancyRepository tenancies, ResidentAccessService access, Clock clock) {
        this.links = links;
        this.tenancies = tenancies;
        this.access = access;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Households households(Flat flat, boolean mayViewMobile) {
        List<FlatLink> current = links.findCurrentOfFlat(flat.getId());
        Optional<Tenancy> tenancy = tenancies.findByFlat_IdAndMovedOutOnIsNull(flat.getId());
        List<LinkView> views = views(current, mayViewMobile);
        List<LinkView> owner = views.stream().filter(v -> v.household() == Household.OWNER).sorted(ORDER).toList();
        List<LinkView> tenant = views.stream().filter(v -> v.household() == Household.TENANT).sorted(ORDER).toList();
        TenantHousehold tenantHousehold = tenancy.map(t -> toTenantHousehold(t, tenant)).orElse(null);
        boolean hasOwner = current.stream().anyMatch(l -> l.getRelation() == LinkRelation.OWNER);
        return new Households(new OwnerHousehold(owner), tenantHousehold, occupancy(flat.isOwnerLivesHere(), hasOwner, tenancy.isPresent()));
    }

    /** The facts of a page of flats in three queries: current links, current tenancies, names. */
    @Transactional(readOnly = true)
    public Map<UUID, RowFacts> rowFacts(List<Flat> page) {
        Map<UUID, RowFacts> out = new java.util.HashMap<>();
        if (page.isEmpty()) {
            return out;
        }
        List<UUID> ids = page.stream().map(Flat::getId).toList();
        Map<UUID, List<FlatLink>> byFlat = new java.util.HashMap<>();
        links.findCurrentOfFlats(ids).forEach(l -> byFlat.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l));
        Map<UUID, Tenancy> tenancyOf = new java.util.HashMap<>();
        tenancies.findCurrentOf(ids).forEach(t -> tenancyOf.put(t.getFlat().getId(), t));
        Set<UUID> primaries = new HashSet<>();
        byFlat.values().forEach(list -> list.stream().filter(FlatLink::isPrimary).forEach(l -> primaries.add(l.getMemberId())));
        Map<UUID, MemberSummary> names = access.summaries(primaries, false);
        LocalDate today = BusinessTime.today(clock);
        for (Flat f : page) {
            List<FlatLink> current = byFlat.getOrDefault(f.getId(), List.of());
            Tenancy tenancy = tenancyOf.get(f.getId());
            boolean hasOwner = current.stream().anyMatch(l -> l.getRelation() == LinkRelation.OWNER);
            String owner = current.stream().filter(l -> l.isPrimary() && l.getHousehold() == Household.OWNER).map(l -> names.get(l.getMemberId()))
                    .filter(java.util.Objects::nonNull).map(MemberSummary::name).findFirst().orElse(null);
            String tenant = current.stream().filter(l -> l.isPrimary() && l.getHousehold() == Household.TENANT).map(l -> names.get(l.getMemberId()))
                    .filter(java.util.Objects::nonNull).map(MemberSummary::name).findFirst().orElse(null);
            boolean expired = tenancy != null && tenancy.getAgreementEnd() != null && tenancy.getAgreementEnd().isBefore(today);
            out.put(f.getId(), new RowFacts(occupancy(f.isOwnerLivesHere(), hasOwner, tenancy != null), owner, tenant, expired));
        }
        return out;
    }

    /** BR-9: Rented with a current tenancy; Owner-occupied when the owner lives there and has a current link; else Vacant. */
    public static Occupancy occupancy(boolean ownerLivesHere, boolean hasOwner, boolean hasTenancy) {
        if (hasTenancy) {
            return Occupancy.RENTED;
        }
        return ownerLivesHere && hasOwner ? Occupancy.OWNER_OCCUPIED : Occupancy.VACANT;
    }

    /** Past residents of a flat, newest move-out first (AC-8.1, 8.2). */
    @Transactional(readOnly = true)
    public PageResponse<LinkView> history(UUID flatId, PageQuery page, boolean mayViewMobile) {
        Page<FlatLink> found = links.findEndedOfFlat(flatId, page.toPageable(Map.of("movedOutOn", "movedOutOn"), Sort.by(Sort.Order.desc("movedOutOn"), Sort.Order.desc("createdAt")), "id"));
        List<LinkView> views = views(found.getContent(), mayViewMobile);
        return new PageResponse<>(views, found.getNumber(), found.getSize(), found.getTotalElements());
    }

    /** One view per link, with names, masked numbers and who added it, in two queries. */
    @Transactional(readOnly = true)
    public List<LinkView> views(List<FlatLink> list, boolean mayViewMobile) {
        Set<UUID> ids = new HashSet<>();
        list.forEach(l -> {
            ids.add(l.getMemberId());
            if (l.getAddedByMemberId() != null) {
                ids.add(l.getAddedByMemberId());
            }
        });
        Map<UUID, MemberSummary> people = access.summaries(ids, mayViewMobile);
        List<LinkView> out = new ArrayList<>();
        for (FlatLink l : list) {
            out.add(view(l, people, mayViewMobile));
        }
        return out;
    }

    LinkView view(FlatLink l, Map<UUID, MemberSummary> people, boolean mayViewMobile) {
        MemberSummary who = people.get(l.getMemberId());
        MemberSummary by = l.getAddedByMemberId() == null ? null : people.get(l.getAddedByMemberId());
        LocalDate before = l.getMovedInOn() == null ? l.getCreatedAt().atZone(BusinessTime.ASIA_KOLKATA).toLocalDate() : null;
        return new LinkView(l.getId(), l.getMemberId(), who == null ? "" : who.name(), who == null ? "" : who.maskedMobile(),
                who == null || !mayViewMobile ? null : who.mobile(), l.getRelation(), l.getFamilyRelation(), l.getHousehold(), l.isPrimary(),
                l.getMovedInOn(), before, l.getMovedOutOn(), l.getEndReason(), who == null ? "" : who.status(), by == null ? null : by.name(),
                l.getCreatedAt(), l.getVersion());
    }

    private TenantHousehold toTenantHousehold(Tenancy t, List<LinkView> members) {
        boolean expired = t.getAgreementEnd() != null && t.getAgreementEnd().isBefore(BusinessTime.today(clock));
        return new TenantHousehold(t.getId(), t.getMovedInOn(), t.getAgreementStart(), t.getAgreementEnd(), expired, t.getPoliceVerification(),
                t.getPoliceVerifiedOn(), t.getVersion(), members);
    }

    /** Primary first, then owners or tenants, then family by name (design 3.3). */
    static final Comparator<LinkView> ORDER = Comparator.comparing((LinkView v) -> !v.primary())
            .thenComparing(v -> v.relation() == LinkRelation.FAMILY)
            .thenComparing(LinkView::name, String.CASE_INSENSITIVE_ORDER);
}
