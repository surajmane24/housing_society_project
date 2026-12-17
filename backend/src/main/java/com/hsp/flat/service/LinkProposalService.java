package com.hsp.flat.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.flat.dto.ConfirmLinksRequest;
import com.hsp.flat.dto.ConfirmLinksResult;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.dto.Proposal;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.UnlinkedResident;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-10: the people of F-002 (a resident role and a free flat label, no link yet) are proposed a flat and linked on the admin's word.
 * Nobody loses access (AC-10.4): until the link the roles stay as they are; with the link {@code roles_follow_links} turns on and the
 * roles are synced to what the link says (normally the same role). The links are written through {@link LinkCommandService}, the only
 * writer of links (G-F3-3).
 */
@Service
public class LinkProposalService {

    private static final List<Role> ORDER = List.of(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER);

    private final ResidentAccessService access;
    private final FlatRepository flats;
    private final FlatLinkRepository links;
    private final LinkCommandService commands;

    public LinkProposalService(ResidentAccessService access, FlatRepository flats, FlatLinkRepository links,
            LinkCommandService commands) {
        this.access = access;
        this.flats = flats;
        this.links = links;
        this.commands = commands;
    }

    /** Lower case without spaces, {@code -} and {@code /} (AC-10.1). */
    static String normalise(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[\\s/\\-]", "");
    }

    @Transactional(readOnly = true)
    public PageResponse<Proposal> list(CurrentUser caller, PageQuery page) {
        PageResponse<UnlinkedResident> people = access.unlinkedResidents(page);
        Map<String, List<Flat>> byLabel = flats.findAllWithWing().stream()
                .collect(Collectors.groupingBy(f -> normalise(f.getWing().getCode() + f.getNumber())));
        List<Proposal> items = people.items().stream().map(p -> proposal(p, byLabel)).toList();
        return new PageResponse<>(items, people.page(), people.size(), people.totalItems());
    }

    private static Proposal proposal(UnlinkedResident p, Map<String, List<Flat>> byLabel) {
        Role first = ORDER.stream().filter(r -> p.roles().contains(r.name())).findFirst().orElse(Role.FAMILY_MEMBER);
        LinkRelation relation = first == Role.OWNER ? LinkRelation.OWNER : first == Role.TENANT ? LinkRelation.TENANT : LinkRelation.FAMILY;
        Household household = relation == LinkRelation.TENANT ? Household.TENANT : Household.OWNER;
        List<Flat> matches = p.legacyFlatLabel() == null ? List.of() : byLabel.getOrDefault(normalise(p.legacyFlatLabel()), List.of());
        Proposal.ProposedFlat flat = matches.size() == 1 ? new Proposal.ProposedFlat(matches.get(0).getId(), matches.get(0).getLabel()) : null;
        List<String> dropped = p.roles().stream().filter(r -> !r.equals(first.name())).toList();
        return new Proposal(p.memberId(), p.version(), p.name(), p.maskedMobile(), p.roles(), p.legacyFlatLabel(), flat, relation, household,
                matches.size(), dropped);
    }

    /**
     * AC-10.2: the links are created with the move-in date "unknown" and one audit row each; a tenant gets the current tenancy of the
     * flat, or a new one that starts today (the tenancy row needs a date, design trap 9). Owners and tenants come before family, so a
     * family member of the same batch finds his household. Anything wrong in any item and nothing is saved.
     */
    @Transactional
    public ConfirmLinksResult confirm(CurrentUser caller, ConfirmLinksRequest request) {
        commands.lockSociety(caller);
        Set<UUID> seen = new HashSet<>();
        for (ConfirmLinksRequest.Item item : request.items()) {
            if (!seen.add(item.memberId())) {
                throw new HspException(ErrorCode.ALREADY_LINKED, "The same person twice in the confirmation");
            }
            if (item.relation() == LinkRelation.OWNER && item.household() != Household.OWNER
                    || item.relation() == LinkRelation.TENANT && item.household() != Household.TENANT) {
                throw LinkCommandService.invalid("household", "validation.invalid");
            }
        }
        List<ConfirmLinksRequest.Item> ordered = new ArrayList<>(request.items());
        ordered.sort(Comparator.comparing(i -> i.relation() == LinkRelation.FAMILY ? 1 : 0));
        Set<UUID> synced = new LinkedHashSet<>();
        for (ConfirmLinksRequest.Item item : ordered) {
            UnlinkedResident person = access.requireUnlinked(item.memberId(), item.memberVersion());
            Flat flat = commands.begin(caller, item.flatId(), null);
            List<FlatLink> current = links.findCurrentOfFlat(flat.getId());
            LinkCommandService.Who who = new LinkCommandService.Who(person.memberId(), person.name(), false, false);
            if (item.relation() == LinkRelation.FAMILY) {
                Tenancy tenancy = commands.requireHousehold(flat, current, item.household());
                commands.requireRoom(current, item.household());
                FamilyRelation relation = item.familyRelation() == null ? FamilyRelation.OTHER_RELATIVE : item.familyRelation();
                commands.create(flat, who, tenancy, LinkRelation.FAMILY, item.household(), relation, false, null, caller.memberId());
            } else {
                boolean primary = current.stream().noneMatch(l -> l.isPrimary() && l.getHousehold() == item.household());
                Tenancy tenancy = null;
                if (item.relation() == LinkRelation.TENANT) {
                    tenancy = commands.currentOrNewTenancy(flat);
                }
                commands.create(flat, who, tenancy, item.relation(), item.household(), null, primary, null, caller.memberId());
            }
            synced.add(person.memberId());
        }
        flats.flush();
        commands.syncRoles(synced, Set.of());
        return new ConfirmLinksResult(synced.size());
    }

}
