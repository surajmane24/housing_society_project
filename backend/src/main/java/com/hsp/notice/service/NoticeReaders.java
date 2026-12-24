package com.hsp.notice.service;

import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.people.service.ResidenceLookup;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who can read the live notices of the society now, for many people at once (F-008 D-10): the Active members that {@link NoticeVisibility}
 * lets in, by the same two conditions ({@link NoticeVisibility#isReader}). {@code NoticeReadersIT} compares both, person by person. Two queries
 * whatever the number of people.
 */
@Component
public class NoticeReaders {

    /**
     * @param roles as they are now
     * @param flats the labels of the current flats, empty for a committee person without one
     */
    public record Reader(UUID memberId, String name, Set<Role> roles, List<String> flats) {

        /** Never a name in a log (AC-11.10). */
        @Override
        public String toString() {
            return "Reader[" + memberId + "]";
        }
    }

    private final NotificationContacts contacts;
    private final ResidenceLookup residences;

    public NoticeReaders(NotificationContacts contacts, ResidenceLookup residences) {
        this.contacts = contacts;
        this.residences = residences;
    }

    @Transactional(readOnly = true)
    public List<Reader> all() {
        return only(contacts.membersWithRoles(EnumSet.allOf(Role.class)));
    }

    /** Those of these members who are readers now. */
    @Transactional(readOnly = true)
    public List<Reader> among(Collection<UUID> memberIds) {
        return only(contacts.contacts(memberIds).values());
    }

    @Transactional(readOnly = true)
    public int count() {
        return all().size();
    }

    private List<Reader> only(Collection<ContactFacts> people) {
        Map<UUID, List<String>> flats = residences.currentFlatLabels(people.stream().map(ContactFacts::memberId).toList());
        return people.stream()
                .filter(p -> p.isActive() && NoticeVisibility.isReader(RolePermissions.of(p.roles()), flats.containsKey(p.memberId())))
                .map(p -> new Reader(p.memberId(), p.name(), p.roles(), flats.getOrDefault(p.memberId(), List.of())))
                .toList();
    }
}
