package com.hsp.people.service;

import com.hsp.common.security.Role;
import com.hsp.common.text.SearchText;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.repository.MemberRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F-010 port (design 5.1, trap 5): what the notification service may know about the members of the current society, so it never
 * reads {@code Person} itself. Joins the caller's transaction. The e-mail address is for the e-mail sender only; nothing here is logged.
 */
@Service
public class NotificationContacts {

    /** A member as the notification service needs him (Recipient rules, language, e-mail state, Active filter BR-4). */
    public record ContactFacts(UUID memberId, UUID personId, String name, String language, String email, boolean emailConfirmed,
            MemberStatus status, Set<Role> roles) {

        public boolean isActive() {
            return status == MemberStatus.ACTIVE;
        }

        /** Names, numbers and addresses never go to a log (AC-18.3). */
        @Override
        public String toString() {
            return "ContactFacts[" + memberId + ", " + status + "]";
        }
    }

    private final MemberRepository members;

    public NotificationContacts(MemberRepository members) {
        this.members = members;
    }

    /** These members of the current society (another society's member, a deleted one: absent), in no particular order. */
    @Transactional(readOnly = true)
    public Map<UUID, ContactFacts> contacts(Collection<UUID> memberIds) {
        Map<UUID, ContactFacts> out = new LinkedHashMap<>();
        if (memberIds.isEmpty()) {
            return out;
        }
        for (Member m : members.findWithPersonByIdIn(Set.copyOf(memberIds))) {
            out.put(m.getId(), facts(m));
        }
        return out;
    }

    /** The Active members with at least one of these roles. Also F-007: who can approve an expense. */
    @Transactional(readOnly = true)
    public List<ContactFacts> membersWithRoles(Set<Role> roles) {
        Map<UUID, ContactFacts> out = new LinkedHashMap<>();
        for (Role role : roles) {
            for (Member m : members.findActiveWithRole(role.name())) {
                out.putIfAbsent(m.getId(), facts(m));
            }
        }
        return List.copyOf(out.values());
    }

    /**
     * US-6: the person of the member typed the right code; the address is now confirmed. The caller (e-mail confirmation) has checked the code
     * and that the address is still the one the code was sent to. In the caller's transaction.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void confirmEmail(UUID memberId, java.time.Instant at) {
        Member m = members.findWithPersonByIdIn(Set.of(memberId)).stream().findFirst().orElseThrow();
        m.getPerson().confirmEmail(at);
    }

    /** The members (any status) whose name contains the text, case-insensitive, at most 500 (the notification log search). */
    @Transactional(readOnly = true)
    public Set<UUID> memberIdsByName(String text) {
        return memberIdsByName(text, 500);
    }

    /** The same, at most {@code max}: for a search that must not lose anybody (F-009). */
    @Transactional(readOnly = true)
    public Set<UUID> memberIdsByName(String text, int max) {
        return Set.copyOf(members.findIdsByNamePattern(SearchText.contains(text), org.springframework.data.domain.PageRequest.of(0, max)));
    }

    private static ContactFacts facts(Member m) {
        var p = m.getPerson();
        return new ContactFacts(m.getId(), p.getId(), p.getName(), p.getLanguage(), p.getEmail(), p.getEmailConfirmedAt() != null,
                m.getStatus(), m.getRoles());
    }
}
