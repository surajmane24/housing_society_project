package com.hsp.complaint.service;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who handles complaints now: the Active members whose roles give {@code COMPLAINTS_MANAGE}. No role is named here (C-1). An assignee who is not in this set
 * counts as no assignee, everywhere (AC-7.5).
 */
@Component
public class ComplaintHandlers {

    /** The roles that give it, for the Recipient rule of a message. */
    static final Set<Role> ROLES = Arrays.stream(Role.values()).filter(r -> RolePermissions.of(r).contains(Permission.COMPLAINTS_MANAGE)).collect(Collectors.toUnmodifiableSet());

    private final NotificationContacts contacts;

    public ComplaintHandlers(NotificationContacts contacts) {
        this.contacts = contacts;
    }

    /**
     * The handlers of this moment, by id.
     *
     * @param admins the Society Admins among them, who are told about everything that is past its target (AC-13.10, AC-13.11)
     */
    record Team(Set<UUID> all, Set<UUID> admins) {}

    /** AC-7.4: can be made the assignee now. */
    @Transactional(readOnly = true)
    public boolean isHandler(UUID member) {
        return current().containsKey(member);
    }

    /** Member id and name, ordered by name. Read it once per request. */
    @Transactional(readOnly = true)
    public Map<UUID, String> current() {
        Map<UUID, String> out = new LinkedHashMap<>();
        contacts.membersWithRoles(ROLES).stream().sorted(Comparator.comparing(ContactFacts::name, String.CASE_INSENSITIVE_ORDER).thenComparing(ContactFacts::memberId))
                .forEach(m -> out.put(m.memberId(), m.name()));
        return out;
    }

    @Transactional(readOnly = true)
    Team team() {
        List<ContactFacts> now = contacts.membersWithRoles(ROLES);
        return new Team(now.stream().map(ContactFacts::memberId).collect(Collectors.toUnmodifiableSet()),
                now.stream().filter(m -> m.roles().contains(Role.SOCIETY_ADMIN)).map(ContactFacts::memberId).collect(Collectors.toUnmodifiableSet()));
    }
}
