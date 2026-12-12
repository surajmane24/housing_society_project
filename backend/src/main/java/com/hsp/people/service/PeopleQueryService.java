package com.hsp.people.service;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.PersonListItem;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.Person;
import com.hsp.people.mapper.PeopleMapper;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
    static final Map<String, String> SORT_PATHS = Map.of("name", "person.name", "flatLabel", "flatLabel", "invitedAt", "invitedAt");

    private final MemberRepository members;
    private final PersonRepository persons;
    private final Clock clock;

    public PeopleQueryService(MemberRepository members, PersonRepository persons, Clock clock) {
        this.members = members;
        this.persons = persons;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<PersonListItem> list(CurrentUser caller, String search, String role, String status, PageQuery page) {
        List<FieldViolation> errors = new ArrayList<>();
        String text = search == null ? "" : search.trim();
        if (text.length() > MAX_SEARCH) {
            errors.add(new FieldViolation("search", "validation.size"));
        }
        String roleName = role == null || role.isBlank() ? "" : role.trim();
        if (!roleName.isEmpty() && !isRole(roleName)) {
            errors.add(new FieldViolation("role", "validation.invalid"));
        }
        String statusName = status == null || status.isBlank() ? "" : status.trim();
        if (!statusName.isEmpty() && !STATUSES.contains(statusName)) {
            errors.add(new FieldViolation("status", "validation.invalid"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException("invalid list filters", errors);
        }
        // INVITE_EXPIRED and INVITED are the stored status INVITED, told apart by the end of the invite
        String stored = statusName.equals("INVITE_EXPIRED") ? "INVITED" : statusName;
        int expired = statusName.equals("INVITE_EXPIRED") ? 1 : statusName.equals("INVITED") ? 2 : 0;
        Instant now = clock.instant();
        Page<Member> found = members.search(stored, expired, now, roleName, text, namePattern(text),
                mobilePattern(text, caller.can(Permission.PEOPLE_VIEW_MOBILE)),
                page.toPageable(SORT_PATHS, Sort.by(Sort.Order.asc("person.name").ignoreCase()), "id"));
        Map<UUID, String> inviters = inviterNames(found.getContent());
        return PageResponse.of(found, m -> PeopleMapper.toListItem(m, now, inviters.get(m.getInvitedBy())));
    }

    @Transactional(readOnly = true)
    public PersonDetails get(CurrentUser caller, UUID id) {
        Member m = members.findById(id).orElseThrow(() -> new NotFoundException("Person not found"));
        return details(caller, m);
    }

    /** The details of one member for the answer of a read or a change. */
    PersonDetails details(CurrentUser caller, Member m) {
        Map<UUID, String> inviters = inviterNames(List.of(m));
        return PeopleMapper.toDetails(m, clock.instant(), inviters.get(m.getInvitedBy()), caller.can(Permission.PEOPLE_VIEW_MOBILE),
                caller.memberId());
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

    /**
     * What the number search may match. With {@code PEOPLE_VIEW_MOBILE}: any part of the number. Without it: only the
     * complete number, or its last 4 digits or fewer, so nobody can find a full number digit by digit (design section 0).
     * Empty means "do not search the number".
     */
    static String mobilePattern(String text, boolean mayViewMobile) {
        String digits = text.replace(" ", "").replace("-", "").replace("+", "");
        boolean onlyDigits = !digits.isEmpty() && digits.chars().allMatch(c -> c >= '0' && c <= '9');
        if (mayViewMobile) {
            return onlyDigits ? "%" + digits + "%" : "";
        }
        if (onlyDigits && digits.length() <= 4) {
            return "%" + digits;
        }
        return MobileNumber.parse(text).map(MobileNumber::e164).orElse("");
    }
}
