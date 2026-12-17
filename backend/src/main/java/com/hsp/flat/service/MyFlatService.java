package com.hsp.flat.service;

import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.LinkView;
import com.hsp.flat.dto.MyFlat;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.service.SocietyService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "My flat" (F-003 US-9): the flats where the caller has a <b>current</b> link, with his own household only. A past flat, a flat of a
 * neighbour and a flat of another society are all "not found" (AC-9.4), so a resident learns nothing about them.
 */
@Service
public class MyFlatService {

    private final FlatLinkRepository links;
    private final FlatRepository flats;
    private final LinkQueryService linkQuery;
    private final ResidentAccessService access;
    private final SocietyService societies;

    public MyFlatService(FlatLinkRepository links, FlatRepository flats, LinkQueryService linkQuery, ResidentAccessService access, SocietyService societies) {
        this.links = links;
        this.flats = flats;
        this.linkQuery = linkQuery;
        this.access = access;
        this.societies = societies;
    }

    @Transactional(readOnly = true)
    public List<MyFlat> list(CurrentUser caller) {
        return links.findCurrentOfMember(caller.memberId()).stream().map(l -> build(caller, l)).toList();
    }

    @Transactional(readOnly = true)
    public MyFlat get(CurrentUser caller, UUID flatId) {
        return build(caller, myLink(caller, flatId));
    }

    /** The caller's current link to the flat, or 404. */
    FlatLink myLink(CurrentUser caller, UUID flatId) {
        return links.findCurrentOfMember(caller.memberId()).stream().filter(l -> l.getFlat().getId().equals(flatId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Flat not found"));
    }

    MyFlat build(CurrentUser caller, FlatLink mine) {
        Flat flat = flats.findById(mine.getFlat().getId()).orElseThrow(() -> new NotFoundException("Flat not found"));
        Wing wing = flat.getWing();
        List<FlatLink> current = links.findCurrentOfFlat(flat.getId());
        boolean head = mine.getRelation() != LinkRelation.FAMILY;
        List<FlatLink> own = current.stream().filter(l -> l.getHousehold() == mine.getHousehold()).toList();
        List<LinkView> household = linkQuery.views(own, head).stream().sorted(LinkQueryService.ORDER).toList();
        FlatLink owner = primary(current, Household.OWNER);
        FlatLink tenant = primary(current, Household.TENANT);
        Map<UUID, MemberSummary> names = access.summaries(java.util.stream.Stream.of(owner, tenant).filter(java.util.Objects::nonNull).map(FlatLink::getMemberId).toList(), false);
        MemberSummary o = owner == null ? null : names.get(owner.getMemberId());
        MemberSummary t = tenant == null ? null : names.get(tenant.getMemberId());
        return new MyFlat(flat.getId(), flat.getLabel(), wing.getName() == null || wing.getName().isBlank() ? wing.getCode() : wing.getName(), flat.getFloor(),
                flat.getType(), flat.getArea(), societies.areaBasisOf(flat.getSocietyId()), mine.getId(), mine.getRelation(), mine.getHousehold(),
                mine.isPrimary(), head, household, o == null ? null : o.name(), o == null ? null : o.maskedMobile(), t == null ? null : t.name(),
                t == null ? null : t.maskedMobile());
    }

    private static FlatLink primary(List<FlatLink> current, Household household) {
        return current.stream().filter(l -> l.getHousehold() == household && l.isPrimary()).findFirst().orElse(null);
    }
}
