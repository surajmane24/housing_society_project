package com.hsp.people.mapper;

import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.PersonListItem;
import com.hsp.people.entity.EmailState;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Entity to DTO for the people endpoints. The one place that decides what a caller may see of a person. */
public final class PeopleMapper {

    private PeopleMapper() {}

    /** The status the API shows: an invite that is past its end is {@code INVITE_EXPIRED} (calculated, not stored). */
    public static String status(Member m, Instant now) {
        if (m.getStatus() == MemberStatus.INVITED && m.getInviteExpiresAt() != null && !m.getInviteExpiresAt().isAfter(now)) {
            return "INVITE_EXPIRED";
        }
        return m.getStatus().name();
    }

    private static List<String> roles(Member m) {
        return m.getRoles().stream().map(Enum::name).sorted().toList();
    }

    /** The old free label of F-002: shown only while the person is not linked to a flat (AC-10.3). */
    public static String legacyFlatLabel(Member m) {
        return m.isRolesFollowLinks() ? null : m.getFlatLabel();
    }

    public static PersonListItem toListItem(Member m, Instant now, String invitedByName, List<String> flatLabels) {
        return new PersonListItem(m.getId(), m.getPerson().getName(), m.getPerson().getMobile().masked(), flatLabels, legacyFlatLabel(m),
                roles(m), status(m, now), m.getInvitedAt(), invitedByName, EmailState.of(m.getPerson()));
    }

    /** {@code mobile} and {@code email} are filled only when the caller may see full numbers and login addresses. */
    public static PersonDetails toDetails(Member m, Instant now, String invitedByName, boolean mayViewMobile, boolean mayViewEmail, UUID callerMemberId,
            List<String> flatLabels, List<com.hsp.people.dto.Residence> residences) {
        return new PersonDetails(m.getId(), m.getPerson().getName(), m.getPerson().getMobile().masked(),
                mayViewMobile ? m.getPerson().getMobile().e164() : null, flatLabels, legacyFlatLabel(m), residences, roles(m), status(m, now),
                m.getInvitedAt(), invitedByName, m.getStatus() == MemberStatus.INVITED ? m.getInviteExpiresAt() : null,
                m.getFirstLoginAt(), m.getLastLoginAt(), m.getId().equals(callerMemberId), m.getVersion(),
                EmailState.of(m.getPerson()), mayViewEmail ? m.getPerson().getEmail() : null);
    }
}
