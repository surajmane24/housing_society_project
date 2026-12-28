package com.hsp.people.service;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileSearch;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.people.dto.EmailSummary;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.PersonListItem;
import com.hsp.people.entity.EmailState;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.Person;
import com.hsp.people.mapper.PeopleMapper;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads of the people of the caller's society (AC-6.1, 3.4). Every member query is filtered by the society of the
 * request ({@code @TenantId}); a member of another society is "not found". The full mobile number is shown, and found by
 * a part of it, only to a caller with {@code PEOPLE_VIEW_MOBILE} (design section 0). With the person repository, one of
 * the two classes that may use it (build rule).
 */
@Service
public class PeopleQueryService {

    static final int MAX_SEARCH = 100;
    private static final Set<String> STATUSES = Set.of("INVITED", "INVITE_EXPIRED", "ACTIVE", "DEACTIVATED");
    /** The API sort names and the entity paths behind them. */
    static final Map<String, String> SORT_PATHS = Map.of("name", "person.name", "invitedAt", "invitedAt");

    private final MemberRepository members;
    private final PersonRepository persons;
    private final Clock clock;
    private final ResidenceLookup residences;

    public PeopleQueryService(MemberRepository members, PersonRepository persons, Clock clock, ResidenceLookup residences) {
        this.members = members;
        this.persons = persons;
        this.clock = clock;
        this.residences = residences;
    }

    @Transactional(readOnly = true)
    public PageResponse<PersonListItem> list(CurrentUser caller, String search, String role, String status, Boolean linked, String emailState, PageQuery page) {
        List<FieldViolation> errors = new ArrayList<>();
        String text = search == null ? "" : search.trim();
        if (text.length() > MAX_SEARCH) {
            errors.add(FieldViolation.size("search", 0, MAX_SEARCH));
        }
        String roleName = role == null || role.isBlank() ? "" : role.trim();
        if (!roleName.isEmpty() && !isRole(roleName)) {
            errors.add(new FieldViolation("role", "validation.invalid"));
        }
        String statusName = status == null || status.isBlank() ? "" : status.trim();
        if (!statusName.isEmpty() && !STATUSES.contains(statusName)) {
            errors.add(new FieldViolation("status", "validation.invalid"));
        }
        String emailStateName = emailState == null || emailState.isBlank() ? "" : emailState.trim();
        if (!emailStateName.isEmpty() && Arrays.stream(EmailState.values()).noneMatch(e -> e.name().equals(emailStateName))) {
            errors.add(new FieldViolation("emailState", "validation.invalid"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException("invalid list filters", errors);
        }
        // INVITE_EXPIRED and INVITED are the stored status INVITED, told apart by the end of the invite
        String stored = statusName.equals("INVITE_EXPIRED") ? "INVITED" : statusName;
        int expired = statusName.equals("INVITE_EXPIRED") ? 1 : statusName.equals("INVITED") ? 2 : 0;
        Instant now = clock.instant();
        int linkedFilter = linked == null ? 0 : linked ? 1 : 2;
        Page<Member> found = members.search(stored, linkedFilter, expired, now, roleName, emailStateName, EmailAddress.SQL_FORMAT, text, namePattern(text),
                MobileSearch.pattern(text, caller.can(Permission.PEOPLE_VIEW_MOBILE)),
                page.toPageable(SORT_PATHS, Sort.by(Sort.Order.asc("person.name").ignoreCase()), "id"));
        Map<UUID, String> inviters = inviterNames(found.getContent());
        Map<UUID, List<String>> labels = residences.currentFlatLabels(found.getContent().stream().map(Member::getId).toList());
        return PageResponse.of(found, m -> PeopleMapper.toListItem(m, now, inviters.get(m.getInvitedBy()), labels.getOrDefault(m.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public PersonDetails get(CurrentUser caller, UUID id) {
        Member m = members.findById(id).orElseThrow(() -> new NotFoundException("Person not found"));
        return details(caller, m);
    }

    /** AC-7.5: the number behind the hint on the people screen. */
    @Transactional(readOnly = true)
    public EmailSummary emailSummary() {
        return new EmailSummary(members.countWithoutAddress(clock.instant(), EmailAddress.SQL_FORMAT));
    }

    /** The details of one member for the answer of a read or a change. */
    PersonDetails details(CurrentUser caller, Member m) {
        Map<UUID, String> inviters = inviterNames(List.of(m));
        List<String> labels = residences.currentFlatLabels(List.of(m.getId())).getOrDefault(m.getId(), List.of());
        return PeopleMapper.toDetails(m, clock.instant(), inviters.get(m.getInvitedBy()), caller.can(Permission.PEOPLE_VIEW_MOBILE),
                caller.can(Permission.PEOPLE_LOGIN_EMAIL), caller.memberId(), labels, residences.residencesOf(m.getId()));
    }

    /** Names of the people who invited, in one query. A person who was deleted has no name any more. */
    private Map<UUID, String> inviterNames(List<Member> list) {
        Set<UUID> ids = list.stream().map(Member::getInvitedBy).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Person p : persons.findAllById(ids)) {
                names.put(p.getId(), p.getName());
            }
        }
        return names;
    }

    private static boolean isRole(String name) {
        try {
            Role.valueOf(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** {@code %text%}, lower case, with the characters of LIKE escaped. Empty text gives an unused pattern. */
    static String namePattern(String text) {
        if (text.isEmpty()) {
            return "%";
        }
        return "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

}
