package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.dto.AddOwnerRequest;
import com.hsp.flat.dto.CoTenantRequest;
import com.hsp.flat.dto.DatedVersionRequest;
import com.hsp.flat.dto.EndPreview;
import com.hsp.flat.dto.EndPreviewRequest;
import com.hsp.flat.dto.FamilyAddRequest;
import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.LinkDatesRequest;
import com.hsp.flat.dto.LinkResult;
import com.hsp.flat.dto.MyFamilyRequest;
import com.hsp.flat.dto.MyFamilyResult;
import com.hsp.flat.dto.MyFlat;
import com.hsp.flat.dto.PersonChoice;
import com.hsp.flat.dto.TenancyRequest;
import com.hsp.flat.dto.TenancyUpdate;
import com.hsp.flat.dto.TransferRequest;
import com.hsp.flat.dto.VersionOnly;
import com.hsp.flat.entity.EndReason;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.PoliceVerification;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.people.service.CallerCheck;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberRef;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only writer of links and tenancies (build rule G-F3-3). Every write runs in the order of design 5.3: society lock, the
 * caller checked again, the flat (404), the version, the rules, the change, flush (the unique indexes fire now and
 * {@code ConstraintErrors} turns them into answers), then the role sync of every person whose links changed (ADR-009, BR-8, BR-11),
 * the audit rows, the answer. The roles are written by {@code ResidentAccessService}, never here (build rule G-F3-2).
 */
@Service
public class LinkCommandService {

    static final LocalDate EARLIEST = LocalDate.of(1950, 1, 1);

    /** A person resolved for a link: an existing member or a newly invited one. */
    record Who(UUID memberId, String name, boolean invited, boolean reactivate) {}

    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;
    private final FlatRepository flats;
    private final ResidentAccessService access;
    private final SocietyService societies;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final FlatQueryService query;
    private final LinkQueryService linkQuery;
    private final Clock clock;
    private final MyFlatService myFlats;
    private final FamilyAddLimit familyLimit;
    private final int maxFamily;

    public LinkCommandService(FlatLinkRepository links, TenancyRepository tenancies, FlatRepository flats, ResidentAccessService access,
            SocietyService societies, CallerCheck callers, AuditLog audit, FlatQueryService query, LinkQueryService linkQuery, Clock clock, MyFlatService myFlats, FamilyAddLimit familyLimit,
            @org.springframework.beans.factory.annotation.Value("${hsp.flat.max-family-per-household:20}") int maxFamily) {
        this.links = links;
        this.tenancies = tenancies;
        this.flats = flats;
        this.access = access;
        this.societies = societies;
        this.callers = callers;
        this.audit = audit;
        this.query = query;
        this.linkQuery = linkQuery;
        this.clock = clock;
        this.myFlats = myFlats;
        this.familyLimit = familyLimit;
        this.maxFamily = Math.max(1, Math.min(50, maxFamily)); // design 4.4: 1 to 50
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Role sync (ADR-009)
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Sets the resident roles of these people to those of their current links. The links must already be flushed. People in
     * {@code reactivate} were confirmed by the admin to get access back.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void syncRoles(Collection<UUID> memberIds, Set<UUID> reactivate) {
        links.flush();
        for (UUID memberId : new LinkedHashSet<>(memberIds)) {
            Set<Role> roles = EnumSet.noneOf(Role.class);
            for (LinkRelation relation : links.currentRelationsOf(memberId)) {
                roles.add(relation.role());
            }
            access.applyResidentRoles(memberId, roles, reactivate.contains(memberId));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Owners (US-5)
    // ---------------------------------------------------------------------------------------------------------------

    /** AC-5.1, 5.4: an owner joins the flat; the first owner is primary; a chosen primary replaces the old one. */
    @Transactional
    public LinkResult addOwner(CurrentUser caller, UUID flatId, AddOwnerRequest request) {
        Flat flat = begin(caller, flatId, request.flatVersion());
        LocalDate since = pastDate(request.ownerSince(), "ownerSince");
        Who who = resolve(caller, request.person(), "person", Role.OWNER);
        List<FlatLink> current = links.findCurrentOfFlat(flatId);
        FlatLink oldPrimary = primaryOf(current, Household.OWNER);
        boolean primary = oldPrimary == null || Boolean.TRUE.equals(request.primary());
        if (primary && oldPrimary != null) {
            demote(flat, oldPrimary);
        }
        FlatLink link = create(flat, who, null, LinkRelation.OWNER, Household.OWNER, null, primary, since, caller.memberId());
        flats.forceIncrementVersion(flat);
        syncRoles(List.of(who.memberId()), reactivation(who));
        return new LinkResult(linkQuery.views(List.of(link), caller.can(Permission.PEOPLE_VIEW_MOBILE)).get(0), who.invited(), query.details(caller, flat));
    }

    /**
     * AC-5.6, E-8: the flat is sold on {@code date}. Every current owner link and every family link of the owner household ends on that
     * date (reason TRANSFER); the new owners start the same day. A new owner who is a current tenant of the flat moves out of the
     * tenancy on the same date first.
     */
    @Transactional
    public FlatDetails transfer(CurrentUser caller, UUID flatId, TransferRequest request) {
        Flat flat = begin(caller, flatId, request.flatVersion());
        LocalDate date = pastDate(request.date(), "date");
        int primaryIndex = request.primaryIndex() == null ? 0 : request.primaryIndex();
        if (primaryIndex < 0 || primaryIndex >= request.newOwners().size()) {
            throw invalid("primaryIndex", "validation.invalid");
        }
        List<FlatLink> current = links.findCurrentOfFlat(flatId);
        List<FlatLink> leaving = current.stream().filter(l -> l.getHousehold() == Household.OWNER).toList();
        requireNotBeforeMoveIn(leaving, date, "date");
        // people first (a new person is invited, a deactivated one needs the confirmation), then the changes
        List<Who> owners = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < request.newOwners().size(); i++) {
            Who who = resolve(caller, request.newOwners().get(i), "newOwners[" + i + "]", Role.OWNER);
            if (!seen.add(who.memberId())) {
                throw new HspException(ErrorCode.ALREADY_LINKED, "The same person twice in the new owners");
            }
            owners.add(who);
        }
        Set<UUID> affected = new LinkedHashSet<>();
        // E-8: a new owner who is a tenant of the flat leaves the tenancy on the same date
        Tenancy tenancy = tenancies.findByFlat_IdAndMovedOutOnIsNull(flatId).orElse(null);
        if (tenancy != null) {
            List<FlatLink> tenantLinks = current.stream().filter(l -> l.getHousehold() == Household.TENANT).toList();
            boolean newOwnerIsTenant = tenantLinks.stream().anyMatch(l -> seen.contains(l.getMemberId()) && l.getRelation() != LinkRelation.FAMILY);
            if (newOwnerIsTenant) {
                requireNotBeforeMoveIn(tenantLinks, date, "date");
                requireNotBefore(tenancy.getMovedInOn(), date, "date");
                affected.addAll(endAll(flat, tenantLinks, date, EndReason.MOVED_OUT));
                tenancy.setMovedOutOn(date);
                tenancies.saveAndFlush(tenancy);
                auditTenancy(flat, tenancy, "moveOut");
            }
        }
        affected.addAll(endAll(flat, leaving, date, EndReason.TRANSFER));
        List<FlatLink> created = new ArrayList<>();
        for (int i = 0; i < owners.size(); i++) {
            created.add(create(flat, owners.get(i), null, LinkRelation.OWNER, Household.OWNER, null, i == primaryIndex, date, caller.memberId()));
            affected.add(owners.get(i).memberId());
        }
        flats.forceIncrementVersion(flat);
        Set<UUID> reactivate = new HashSet<>();
        owners.forEach(o -> reactivate.addAll(reactivation(o)));
        syncRoles(affected, reactivate);
        return query.details(caller, flat);
    }

    /**
     * AC-5.5, 5.7, 6.3: one person leaves. The last owner takes the owner household with him (family included); the last tenant
     * ends the tenancy; the primary person cannot leave while others of the same relation stay (E-10).
     */
    @Transactional
    public FlatDetails endLink(CurrentUser caller, UUID flatId, UUID linkId, DatedVersionRequest request) {
        Flat flat = begin(caller, flatId, null);
        FlatLink link = currentLink(flatId, linkId);
        link.requireVersion(request.version());
        LocalDate date = pastDate(request.date(), "date");
        List<FlatLink> current = links.findCurrentOfFlat(flatId);
        List<FlatLink> ending = endingWith(link, current);
        requireNotBeforeMoveIn(ending, date, "date");
        long tenantHousehold = current.stream().filter(l -> l.getHousehold() == Household.TENANT).count();
        boolean endsTenancy = link.getHousehold() == Household.TENANT && link.getRelation() == LinkRelation.TENANT && ending.size() == tenantHousehold;
        Tenancy tenancy = endsTenancy ? link.getTenancy() : null;
        if (tenancy != null) {
            requireNotBefore(tenancy.getMovedInOn(), date, "date");
        }
        EndReason reason = link.getRelation() == LinkRelation.FAMILY ? EndReason.LEFT : EndReason.MOVED_OUT;
        Set<UUID> affected = endAll(flat, ending, date, reason);
        if (tenancy != null) {
            tenancy.setMovedOutOn(date);
            tenancies.saveAndFlush(tenancy);
            auditTenancy(flat, tenancy, "moveOut");
        }
        flats.forceIncrementVersion(flat);
        syncRoles(affected, Set.of());
        return query.details(caller, flat);
    }

    /** AC-5.4: another owner or tenant becomes the primary person of the household. */
    @Transactional
    public FlatDetails makePrimary(CurrentUser caller, UUID flatId, UUID linkId, VersionOnly request) {
        Flat flat = begin(caller, flatId, null);
        FlatLink link = currentLink(flatId, linkId);
        link.requireVersion(request.version());
        if (link.getRelation() == LinkRelation.FAMILY) {
            throw new HspException(ErrorCode.INVALID_STATE, "A family member cannot be the primary person");
        }
        if (!link.isPrimary()) {
            FlatLink old = primaryOf(links.findCurrentOfFlat(flatId), link.getHousehold());
            if (old != null) {
                demote(flat, old);
            }
            link.setPrimary(true);
            links.saveAndFlush(link);
            auditLink(AuditAction.LINK_PRIMARY_CHANGED, flat, link, Map.of("primary", false), Map.of("primary", true));
            flats.forceIncrementVersion(flat);
        }
        return query.details(caller, flat);
    }

    /** S-15: what would happen, without changing anything: the links that would end and the people who would lose access (BR-11). */
    @Transactional(readOnly = true)
    public EndPreview endPreview(CurrentUser caller, UUID flatId, EndPreviewRequest request) {
        Flat flat = flats.findById(flatId).orElseThrow(() -> new NotFoundException("Flat not found"));
        List<FlatLink> current = links.findCurrentOfFlat(flat.getId());
        List<FlatLink> ending;
        switch (request.scope()) {
            case OWNER_HOUSEHOLD -> ending = current.stream().filter(l -> l.getHousehold() == Household.OWNER).toList();
            case TENANT_HOUSEHOLD -> ending = current.stream().filter(l -> l.getHousehold() == Household.TENANT).toList();
            default -> {
                if (request.linkId() == null) {
                    throw invalid("linkId", "validation.required");
                }
                FlatLink link = currentLink(flatId, request.linkId());
                ending = request.scope() == EndPreviewRequest.Scope.REMOVE_LINK ? List.of(link) : endingWith(link, current);
            }
        }
        Set<UUID> endingIds = new HashSet<>();
        ending.forEach(l -> endingIds.add(l.getId()));
        Set<UUID> newOwners = request.scope() == EndPreviewRequest.Scope.OWNER_HOUSEHOLD && request.newOwnerIds() != null ? new HashSet<>(request.newOwnerIds()) : Set.<UUID>of();
        Map<UUID, Set<Role>> after = new LinkedHashMap<>();
        for (FlatLink l : ending) {
            after.computeIfAbsent(l.getMemberId(), memberId -> {
                Set<Role> roles = EnumSet.noneOf(Role.class);
                links.findCurrentOfMember(memberId).stream().filter(other -> !endingIds.contains(other.getId()))
                        .forEach(other -> roles.add(other.getRelation().role()));
                if (newOwners.contains(memberId)) {
                    roles.add(Role.OWNER);
                }
                return roles;
            });
        }
        Set<UUID> losing = access.wouldLoseAccess(after);
        Map<UUID, ResidentAccessService.MemberSummary> names = access.summaries(losing, false);
        List<EndPreview.Person> people = losing.stream().filter(names::containsKey).map(id -> new EndPreview.Person(id, names.get(id).name())).toList();
        return new EndPreview(linkQuery.views(ending, caller.can(Permission.PEOPLE_VIEW_MOBILE)), people);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tenancy (US-6)
    // ---------------------------------------------------------------------------------------------------------------

    /** AC-6.1: tenants move in. The flat must have no current tenancy (BR-4); one tenant is primary. */
    @Transactional
    public FlatDetails startTenancy(CurrentUser caller, UUID flatId, TenancyRequest request) {
        Flat flat = begin(caller, flatId, request.flatVersion());
        LocalDate movedIn = pastDate(request.movedInOn(), "movedInOn");
        checkAgreement(request.agreementStart(), request.agreementEnd(), request.policeVerification(), request.policeVerifiedOn());
        int primaryIndex = request.primaryIndex() == null ? 0 : request.primaryIndex();
        if (primaryIndex < 0 || primaryIndex >= request.tenants().size()) {
            throw invalid("primaryIndex", "validation.invalid");
        }
        if (tenancies.findByFlat_IdAndMovedOutOnIsNull(flatId).isPresent()) {
            throw new HspException(ErrorCode.TENANCY_EXISTS, "The flat has a current tenancy");
        }
        List<Who> tenants = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < request.tenants().size(); i++) {
            Who who = resolve(caller, request.tenants().get(i), "tenants[" + i + "]", Role.TENANT);
            if (!seen.add(who.memberId())) {
                throw new HspException(ErrorCode.ALREADY_LINKED, "The same person twice in the tenants");
            }
            tenants.add(who);
        }
        Tenancy tenancy = new Tenancy(flat, movedIn);
        tenancy.setAgreement(request.agreementStart(), request.agreementEnd(),
                request.policeVerification() == null ? PoliceVerification.NOT_RECORDED : request.policeVerification(), request.policeVerifiedOn());
        tenancy = tenancies.saveAndFlush(tenancy);
        Set<UUID> reactivate = new HashSet<>();
        for (int i = 0; i < tenants.size(); i++) {
            create(flat, tenants.get(i), tenancy, LinkRelation.TENANT, Household.TENANT, null, i == primaryIndex, movedIn, caller.memberId());
            reactivate.addAll(reactivation(tenants.get(i)));
        }
        auditTenancy(flat, tenancy, "moveIn");
        flats.forceIncrementVersion(flat);
        syncRoles(seen, reactivate);
        return query.details(caller, flat);
    }

    /** AC-6.4: the agreement dates and the police verification of the current tenancy. {@code version} is the tenancy's. */
    @Transactional
    public FlatDetails updateTenancy(CurrentUser caller, UUID flatId, UUID tenancyId, TenancyUpdate request) {
        Flat flat = begin(caller, flatId, null);
        Tenancy tenancy = currentTenancy(flatId, tenancyId);
        tenancy.requireVersion(request.version());
        checkAgreement(request.agreementStart(), request.agreementEnd(), request.policeVerification(), request.policeVerifiedOn());
        tenancy.setAgreement(request.agreementStart(), request.agreementEnd(), request.policeVerification(), request.policeVerifiedOn());
        tenancies.saveAndFlush(tenancy);
        auditTenancy(flat, tenancy, "agreement");
        return query.details(caller, flat);
    }

    /** AC-6.2: one more tenant joins the current tenancy. */
    @Transactional
    public LinkResult addCoTenant(CurrentUser caller, UUID flatId, UUID tenancyId, CoTenantRequest request) {
        Flat flat = begin(caller, flatId, null);
        Tenancy tenancy = currentTenancy(flatId, tenancyId);
        tenancy.requireVersion(request.version());
        LocalDate movedIn = pastDate(request.movedInOn(), "movedInOn");
        Who who = resolve(caller, request.person(), "person", Role.TENANT);
        FlatLink link = create(flat, who, tenancy, LinkRelation.TENANT, Household.TENANT, null, false, movedIn, caller.memberId());
        tenancies.forceIncrementVersion(tenancy);
        syncRoles(List.of(who.memberId()), reactivation(who));
        return new LinkResult(linkQuery.views(List.of(link), caller.can(Permission.PEOPLE_VIEW_MOBILE)).get(0), who.invited(), query.details(caller, flat));
    }

    /** AC-6.3: the tenancy ends; every person of the tenant household moves out on the date. {@code version} is the tenancy's. */
    @Transactional
    public FlatDetails moveOut(CurrentUser caller, UUID flatId, UUID tenancyId, DatedVersionRequest request) {
        Flat flat = begin(caller, flatId, null);
        Tenancy tenancy = currentTenancy(flatId, tenancyId);
        tenancy.requireVersion(request.version());
        LocalDate date = pastDate(request.date(), "date");
        requireNotBefore(tenancy.getMovedInOn(), date, "date");
        List<FlatLink> ending = links.findCurrentOfFlat(flatId).stream().filter(l -> l.getHousehold() == Household.TENANT).toList();
        requireNotBeforeMoveIn(ending, date, "date");
        Set<UUID> affected = endAll(flat, ending, date, EndReason.MOVED_OUT);
        tenancy.setMovedOutOn(date);
        tenancies.saveAndFlush(tenancy);
        auditTenancy(flat, tenancy, "moveOut");
        flats.forceIncrementVersion(flat);
        syncRoles(affected, Set.of());
        return query.details(caller, flat);
    }

    private Tenancy currentTenancy(UUID flatId, UUID tenancyId) {
        Tenancy tenancy = tenancies.findById(tenancyId).orElseThrow(() -> new NotFoundException("Tenancy not found"));
        if (!tenancy.getFlat().getId().equals(flatId)) {
            throw new NotFoundException("Tenancy not found");
        }
        if (!tenancy.isCurrent()) {
            throw new HspException(ErrorCode.INVALID_STATE, "The tenancy has ended");
        }
        return tenancy;
    }

    /** AC-6.4, BR-6: the agreement ends after it starts; the police date only with "Done", not in the future. */
    private void checkAgreement(LocalDate start, LocalDate end, PoliceVerification police, LocalDate verifiedOn) {
        if (start != null && start.isBefore(EARLIEST)) {
            throw invalid("agreementStart", "validation.dateOld");
        }
        if (end != null && end.isBefore(EARLIEST)) {
            throw invalid("agreementEnd", "validation.dateOld");
        }
        if (start != null && end != null && !end.isAfter(start)) {
            throw invalid("agreementEnd", "validation.dateOrder");
        }
        if (verifiedOn != null) {
            if (police != PoliceVerification.DONE) {
                throw invalid("policeVerifiedOn", "validation.invalid");
            }
            pastDate(verifiedOn, "policeVerifiedOn");
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Family (US-7)
    // ---------------------------------------------------------------------------------------------------------------

    /** AC-7.8: an admin adds a family member to the owner or the tenant household (existing or new person). */
    @Transactional
    public LinkResult addFamily(CurrentUser caller, UUID flatId, FamilyAddRequest request) {
        Flat flat = begin(caller, flatId, null);
        LocalDate movedIn = request.movedInOn() == null ? BusinessTime.today(clock) : pastDate(request.movedInOn(), "movedInOn");
        List<FlatLink> current = links.findCurrentOfFlat(flatId);
        Tenancy tenancy = requireHousehold(flat, current, request.household());
        requireRoom(current, request.household());
        Who who = resolve(caller, request.person(), "person", Role.FAMILY_MEMBER);
        FlatLink link = create(flat, who, tenancy, LinkRelation.FAMILY, request.household(), request.familyRelation(), false, movedIn, caller.memberId());
        flats.forceIncrementVersion(flat);
        syncRoles(List.of(who.memberId()), reactivation(who));
        return new LinkResult(linkQuery.views(List.of(link), caller.can(Permission.PEOPLE_VIEW_MOBILE)).get(0), who.invited(), query.details(caller, flat));
    }

    /**
     * AC-7.1 to 7.7: an Owner or Tenant adds a family member to <b>his own household</b>. A family member of the flat may not (403). A
     * number that is already in HSP is refused with the neutral answer (decision D-1), except a person already linked to this flat
     * (AC-7.6): the resident learns nothing about who else is in the society. Refusals because of the number or the address are counted
     * and come back as a result, see {@link FamilyTry} (F-025 AC-12.8).
     */
    @Transactional
    public FamilyTry addFamilyAsResident(CurrentUser caller, UUID flatId, MyFamilyRequest request) {
        FlatLink mine = beginResident(caller, flatId);
        familyLimit.requireRoom(caller);
        Flat flat = mine.getFlat();
        LocalDate movedIn = request.movedInOn() == null ? BusinessTime.today(clock) : pastDate(request.movedInOn(), "movedInOn");
        MobileNumber mobile = MobileNumber.of(request.mobile());
        List<FlatLink> current = links.findCurrentOfFlat(flatId);
        EmailAddress email = EmailAddress.of(request.email());
        Optional<UUID> existing = access.findMemberIdByMobile(mobile);
        if (existing.isPresent() && current.stream().anyMatch(l -> l.getMemberId().equals(existing.get()) && sameHousehold(l, mine))) {
            return refused(caller, new HspException(ErrorCode.ALREADY_LINKED, "The person already lives in this household"));
        }
        requireRoom(current, mine.getHousehold());
        Optional<HspException> refusal = access.familyRefusal(mobile, email, "email");
        if (refusal.isPresent()) {
            return refused(caller, refusal.get());
        }
        Who who = invited(access.inviteResident(caller, request.name(), mobile, email, "email", Role.FAMILY_MEMBER, true));
        create(flat, who, mine.getTenancy(), LinkRelation.FAMILY, mine.getHousehold(), request.familyRelation(), false, movedIn, caller.memberId());
        flats.forceIncrementVersion(flat);
        syncRoles(List.of(who.memberId()), Set.of());
        familyLimit.countAdded(caller);
        return new FamilyTry(new MyFamilyResult(myFlats.get(caller, flatId), who.invited()), null);
    }

    private FamilyTry refused(CurrentUser caller, HspException refusal) {
        familyLimit.countRefused(caller, refusal.code());
        return new FamilyTry(null, refusal);
    }

    /** AC-7.4, 7.5: the head of a household ends a family member of his own household; never his own link and never another household's. */
    @Transactional
    public MyFlat endFamilyAsResident(CurrentUser caller, UUID flatId, UUID linkId, DatedVersionRequest request) {
        FlatLink mine = beginResident(caller, flatId);
        Flat flat = mine.getFlat();
        FlatLink target = links.findById(linkId).orElseThrow(() -> new NotFoundException("Link not found"));
        boolean sameHousehold = sameHousehold(target, mine);
        if (!target.getFlat().getId().equals(flatId) || !target.isCurrent() || target.getRelation() != LinkRelation.FAMILY || !sameHousehold) {
            throw new NotFoundException("Link not found");
        }
        target.requireVersion(request.version());
        LocalDate date = pastDate(request.date(), "date");
        requireNotBefore(target.getMovedInOn(), date, "date");
        Set<UUID> affected = endAll(flat, List.of(target), date, EndReason.LEFT);
        flats.forceIncrementVersion(flat);
        syncRoles(affected, Set.of());
        return myFlats.get(caller, flatId);
    }

    /** The same household of the same tenancy (F-003/SEC-4): the only people a resident may learn about. */
    private static boolean sameHousehold(FlatLink a, FlatLink b) {
        return a.getHousehold() == b.getHousehold()
                && java.util.Objects.equals(a.getTenancy() == null ? null : a.getTenancy().getId(), b.getTenancy() == null ? null : b.getTenancy().getId());
    }

    /** Society lock, the caller once more with the right to change family, then his own current link to the flat; a family member gets 403. */
    private FlatLink beginResident(CurrentUser caller, UUID flatId) {
        societies.lock(caller.societyId());
        callers.requireStillAllowed(caller, Permission.HOUSEHOLD_FAMILY);
        FlatLink mine = myFlats.myLink(caller, flatId);
        if (mine.getRelation() == LinkRelation.FAMILY) {
            throw new ForbiddenException("A family member cannot change the household");
        }
        return mine;
    }

    /** The household must exist: an owner household needs a current owner, a tenant household a current tenancy. */
    Tenancy requireHousehold(Flat flat, List<FlatLink> current, Household household) {
        if (household == Household.OWNER) {
            if (current.stream().noneMatch(l -> l.getHousehold() == Household.OWNER && l.getRelation() == LinkRelation.OWNER)) {
                throw new HspException(ErrorCode.INVALID_STATE, "The flat has no current owner");
            }
            return null;
        }
        return tenancies.findByFlat_IdAndMovedOutOnIsNull(flat.getId()).orElseThrow(() -> new HspException(ErrorCode.INVALID_STATE, "The flat has no current tenancy"));
    }

    /** The current tenancy of the flat, or a new one that starts today when a person of the upgrade (US-10) is the first tenant; the row needs a date. */
    Tenancy currentOrNewTenancy(Flat flat) {
        Optional<Tenancy> current = tenancies.findByFlat_IdAndMovedOutOnIsNull(flat.getId());
        if (current.isPresent()) {
            return current.get();
        }
        Tenancy created = tenancies.saveAndFlush(new Tenancy(flat, BusinessTime.today(clock)));
        auditTenancy(flat, created, "moveIn");
        return created;
    }

    /** BR-12: a household has at most the number of family members the settings allow. */
    void requireRoom(List<FlatLink> current, Household household) {
        long family = current.stream().filter(l -> l.getHousehold() == household && l.getRelation() == LinkRelation.FAMILY).count();
        if (family >= maxFamily) {
            throw new HspException(ErrorCode.FAMILY_LIMIT, "The household has the most family members", List.of(), maxFamily).with("limit", maxFamily);
        }
    }

    /** One link of an import (T-31): the person exists already (an invited one is created first by the import). */
    public record ImportLink(Flat flat, UUID memberId, String name, LinkRelation relation, Household household,
            com.hsp.flat.entity.FamilyRelation familyRelation, boolean primary, LocalDate movedIn) {}

    /** The new tenancy of a flat in an import, with its agreement data (police verification is never "done" here: no date column). */
    public record ImportTenancy(Flat flat, LocalDate movedIn, LocalDate agreementStart, LocalDate agreementEnd, PoliceVerification police) {}

    /**
     * ADR-010, design 5.5 step 5: the tenancies and links of an import, through the same code as the screens (audit row per link,
     * role sync). The import holds the society lock already. Owners and tenants must come before the family of their household in
     * {@code items}. A flat that was there before gets a new version.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void importLinks(CurrentUser caller, List<ImportTenancy> newTenancies, List<ImportLink> items, Set<UUID> flatsThatExisted, Set<UUID> newPeople) {
        Map<UUID, Tenancy> created = new HashMap<>();
        for (ImportTenancy t : newTenancies) {
            Tenancy tenancy = new Tenancy(t.flat(), t.movedIn());
            tenancy.setAgreement(t.agreementStart(), t.agreementEnd(), t.police(), null);
            tenancy = tenancies.save(tenancy);
            auditTenancy(t.flat(), tenancy, "moveIn");
            created.put(t.flat().getId(), tenancy);
        }
        tenancies.flush();
        Set<UUID> members = new LinkedHashSet<>();
        Map<UUID, Flat> touched = new LinkedHashMap<>();
        Map<UUID, Set<Role>> rolesOf = new HashMap<>();
        for (ImportLink item : items) {
            Tenancy tenancy = null;
            if (item.household() == Household.TENANT) {
                tenancy = created.get(item.flat().getId());
                if (tenancy == null) {
                    tenancy = tenancies.findByFlat_IdAndMovedOutOnIsNull(item.flat().getId()).orElseThrow(() -> new HspException(ErrorCode.INVALID_STATE, "The flat has no current tenancy"));
                }
            }
            create(item.flat(), new Who(item.memberId(), item.name(), false, false), tenancy, item.relation(), item.household(), item.familyRelation(),
                    item.primary(), item.movedIn(), caller.memberId(), false);
            members.add(item.memberId());
            rolesOf.computeIfAbsent(item.memberId(), k -> EnumSet.noneOf(Role.class)).add(item.relation().role());
            touched.put(item.flat().getId(), item.flat());
        }
        links.flush(); // one flush: the unique indexes fire here, the rows go out in batches
        touched.values().stream().filter(f -> flatsThatExisted.contains(f.getId())).forEach(flats::forceIncrementVersion);
        // a person who is new has no other link: his roles are those of this import, no query needed (a query would flush and check every saved row)
        for (UUID memberId : members) {
            if (newPeople.contains(memberId)) {
                access.applyResidentRoles(memberId, rolesOf.get(memberId), false);
            } else {
                syncRoles(List.of(memberId), Set.of());
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Corrections (US-8)
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * AC-8.2: correct the move-in and move-out dates of a link, also of an ended one. A current link keeps no move-out date (end it
     * instead); an ended link keeps one. The move-out is on or after the move-in.
     */
    @Transactional
    public FlatDetails correctDates(CurrentUser caller, UUID flatId, UUID linkId, LinkDatesRequest request) {
        Flat flat = begin(caller, flatId, null);
        FlatLink link = anyLink(flatId, linkId);
        link.requireVersion(request.version());
        LocalDate movedIn = pastDate(request.movedInOn(), "movedInOn");
        LocalDate movedOut = request.movedOutOn();
        if (link.isCurrent()) {
            if (movedOut != null) {
                throw invalid("movedOutOn", "validation.invalid");
            }
        } else {
            movedOut = pastDate(movedOut, "movedOutOn");
            requireNotBefore(movedIn, movedOut, "movedOutOn");
        }
        Map<String, Object> from = state(link);
        link.setMovedInOn(movedIn);
        link.setMovedOutOn(movedOut);
        links.saveAndFlush(link);
        auditLink(AuditAction.LINK_DATES_CORRECTED, flat, link, from, state(link));
        return query.details(caller, flat);
    }

    /**
     * AC-8.3: a link that was entered by mistake disappears from the flat and from the history (the audit row keeps what it was). The
     * primary person cannot be removed while others of his relation stay; the last owner or tenant cannot be removed while family stays
     * in his household. A tenancy whose last link is removed is removed too.
     */
    @Transactional
    public FlatDetails removeByMistake(CurrentUser caller, UUID flatId, UUID linkId, Long version) {
        Flat flat = begin(caller, flatId, null);
        FlatLink link = anyLink(flatId, linkId);
        link.requireVersion(version);
        if (link.isCurrent() && link.getRelation() != LinkRelation.FAMILY) {
            List<FlatLink> current = links.findCurrentOfFlat(flatId);
            boolean othersOfRelation = current.stream().anyMatch(l -> !l.getId().equals(link.getId()) && l.getHousehold() == link.getHousehold()
                    && l.getRelation() == link.getRelation());
            if (othersOfRelation && link.isPrimary()) {
                throw new HspException(ErrorCode.PRIMARY_MUST_CHANGE, "The primary person cannot be removed while others of the household stay");
            }
            boolean familyStays = current.stream().anyMatch(l -> l.getHousehold() == link.getHousehold() && l.getRelation() == LinkRelation.FAMILY);
            if (!othersOfRelation && familyStays) {
                throw new HspException(ErrorCode.INVALID_STATE, "Remove or end the family members of the household first");
            }
        }
        Map<String, Object> from = state(link);
        Tenancy tenancy = link.getTenancy();
        links.delete(link);
        links.flush();
        auditLink(AuditAction.LINK_REMOVED_BY_MISTAKE, flat, link, from, null);
        if (tenancy != null && links.findByTenancy_Id(tenancy.getId()).isEmpty()) {
            tenancies.delete(tenancy);
            tenancies.flush();
            auditTenancy(flat, tenancy, "removedByMistake");
        }
        flats.forceIncrementVersion(flat);
        syncRoles(List.of(link.getMemberId()), Set.of());
        return query.details(caller, flat);
    }

    private FlatLink anyLink(UUID flatId, UUID linkId) {
        FlatLink link = links.findById(linkId).orElseThrow(() -> new NotFoundException("Link not found"));
        if (!link.getFlat().getId().equals(flatId)) {
            throw new NotFoundException("Link not found");
        }
        return link;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Shared steps
    // ---------------------------------------------------------------------------------------------------------------

    /** O-F3-9: the society lock first, before anything is read that a parallel request can change. */
    void lockSociety(CurrentUser caller) {
        societies.lock(caller.societyId());
    }

    /** Society lock first, then the caller once more, then the flat and its version (design 5.3, trap 2). */
    Flat begin(CurrentUser caller, UUID flatId, Long flatVersion) {
        lockSociety(caller);
        callers.requireStillAllowed(caller, Permission.RESIDENTS_MANAGE);
        Flat flat = flats.findById(flatId).orElseThrow(() -> new NotFoundException("Flat not found"));
        if (flatVersion != null) {
            flat.requireVersion(flatVersion);
        }
        return flat;
    }

    /**
     * An existing person of this society, or a new one invited as in F-002 (no message is sent, BR-17). A new one needs an e-mail address; one for an
     * existing person is refused, because his stored address is never changed here (F-025 AC-6.2). {@code path} is where the choice is in the request.
     */
    Who resolve(CurrentUser caller, PersonChoice choice, String path, Role role) {
        boolean existing = choice.memberId() != null;
        boolean fresh = choice.name() != null && !choice.name().isBlank() && choice.mobile() != null && !choice.mobile().isBlank();
        boolean address = choice.email() != null && !choice.email().isBlank();
        if (existing == fresh || existing && address) {
            throw invalid("person", "validation.personChoice");
        }
        if (existing) {
            MemberRef ref = access.requireLinkable(choice.memberId(), choice.reactivates());
            return new Who(ref.memberId(), ref.name(), false, choice.reactivates());
        }
        if (!address) {
            throw invalid(path + ".email", "validation.required");
        }
        return invited(access.inviteResident(caller, choice.name(), MobileNumber.of(choice.mobile()), EmailAddress.of(choice.email()), path + ".email", role, false));
    }

    private static Who invited(MemberRef ref) {
        return new Who(ref.memberId(), ref.name(), true, false);
    }

    static Set<UUID> reactivation(Who who) {
        return who.reactivate() ? Set.of(who.memberId()) : Set.of();
    }

    /** Saves a new link and flushes (the unique indexes fire here), then writes its audit row. */
    FlatLink create(Flat flat, Who who, Tenancy tenancy, LinkRelation relation, Household household,
            com.hsp.flat.entity.FamilyRelation familyRelation, boolean primary, LocalDate movedIn, UUID addedBy) {
        return create(flat, who, tenancy, relation, household, familyRelation, primary, movedIn, addedBy, true);
    }

    /** {@code flush = false} is for the import: the caller flushes once at the end. */
    FlatLink create(Flat flat, Who who, Tenancy tenancy, LinkRelation relation, Household household,
            com.hsp.flat.entity.FamilyRelation familyRelation, boolean primary, LocalDate movedIn, UUID addedBy, boolean flush) {
        FlatLink link = new FlatLink(flat, who.memberId(), tenancy, relation, household, familyRelation, primary, movedIn, addedBy);
        link = flush ? links.saveAndFlush(link) : links.save(link);
        auditLink(AuditAction.LINK_CREATED, flat, link, null, state(link));
        return link;
    }

    /** Ends links on a date and writes one audit row each; returns the people they belong to. The caller syncs the roles. */
    Set<UUID> endAll(Flat flat, Collection<FlatLink> ending, LocalDate date, EndReason reason) {
        Set<UUID> affected = new LinkedHashSet<>();
        for (FlatLink l : ending) {
            Map<String, Object> from = state(l);
            l.end(date, reason);
            links.saveAndFlush(l);
            auditLink(AuditAction.LINK_ENDED, flat, l, from, state(l));
            affected.add(l.getMemberId());
        }
        return affected;
    }

    private void demote(Flat flat, FlatLink old) {
        old.setPrimary(false);
        links.saveAndFlush(old);
        auditLink(AuditAction.LINK_PRIMARY_CHANGED, flat, old, Map.of("primary", true), Map.of("primary", false));
    }

    /** The links that end together with this one: itself, plus the whole household when it is the last owner or tenant (AC-5.5, 6.3). */
    List<FlatLink> endingWith(FlatLink link, List<FlatLink> current) {
        if (link.getRelation() == LinkRelation.FAMILY) {
            return List.of(link);
        }
        boolean lastOfRelation = current.stream().noneMatch(l -> !l.getId().equals(link.getId()) && l.getHousehold() == link.getHousehold()
                && l.getRelation() == link.getRelation());
        if (!lastOfRelation) {
            if (link.isPrimary()) {
                throw new HspException(ErrorCode.PRIMARY_MUST_CHANGE, "The primary person cannot leave while others of the household stay");
            }
            return List.of(link);
        }
        return current.stream().filter(l -> l.getHousehold() == link.getHousehold()).toList();
    }

    FlatLink currentLink(UUID flatId, UUID linkId) {
        FlatLink link = links.findById(linkId).orElseThrow(() -> new NotFoundException("Link not found"));
        if (!link.getFlat().getId().equals(flatId) || !link.isCurrent()) {
            throw new NotFoundException("Link not found");
        }
        return link;
    }

    static FlatLink primaryOf(List<FlatLink> current, Household household) {
        return current.stream().filter(l -> l.getHousehold() == household && l.isPrimary()).findFirst().orElse(null);
    }

    LocalDate pastDate(LocalDate date, String field) {
        if (date == null) {
            throw invalid(field, "validation.required");
        }
        if (date.isAfter(BusinessTime.today(clock))) {
            throw invalid(field, "validation.dateFuture");
        }
        if (date.isBefore(EARLIEST)) {
            throw invalid(field, "validation.dateOld");
        }
        return date;
    }

    static void requireNotBefore(LocalDate start, LocalDate date, String field) {
        if (start != null && date.isBefore(start)) {
            throw invalid(field, "validation.dateOrder");
        }
    }

    static void requireNotBeforeMoveIn(Collection<FlatLink> ending, LocalDate date, String field) {
        for (FlatLink l : ending) {
            requireNotBefore(l.getMovedInOn(), date, field);
        }
    }

    static ValidationFailedException invalid(String field, String messageKey) {
        return new ValidationFailedException("invalid " + field, List.of(new FieldViolation(field, messageKey)));
    }

    // ---- audit (SEC-27, BR-16): one row per link, with the state before and after; never a full number ----

    static Map<String, Object> state(FlatLink l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("relation", l.getRelation().name());
        m.put("household", l.getHousehold().name());
        m.put("movedInOn", l.getMovedInOn() == null ? null : l.getMovedInOn().toString());
        m.put("movedOutOn", l.getMovedOutOn() == null ? null : l.getMovedOutOn().toString());
        return m;
    }

    void auditLink(AuditAction action, Flat flat, FlatLink link, Map<String, ?> from, Map<String, ?> to) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("memberId", link.getMemberId());
        detail.put("field", "residence");
        detail.put("flat", flat.getLabel());
        detail.put("from", from);
        detail.put("to", to);
        audit.record(action, flat.getSocietyId(), new AuditLog.Target("flat_link", link.getId()), detail);
    }

    void auditTenancy(Flat flat, Tenancy tenancy, String change) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("flat", flat.getLabel());
        detail.put("change", change);
        detail.put("movedInOn", tenancy.getMovedInOn().toString());
        detail.put("movedOutOn", tenancy.getMovedOutOn() == null ? null : tenancy.getMovedOutOn().toString());
        audit.record(AuditAction.TENANCY_CHANGED, flat.getSocietyId(), new AuditLog.Target("tenancy", tenancy.getId()), detail);
    }
}
