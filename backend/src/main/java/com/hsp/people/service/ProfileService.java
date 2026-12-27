package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.dto.ActivationRequest;
import com.hsp.people.dto.MeDto;
import com.hsp.people.dto.UpdateMeRequest;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.repository.MemberRepository;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The profile of the logged-in person (US-7). There is no id in any method: the person always comes from the session,
 * so nobody can ask for another person (AC-7.6). Other fields of a request are ignored (AC-7.4).
 */
@Service
public class ProfileService {

    private final MemberRepository members;
    private final SocietyService societies;
    private final AuditLog audit;
    private final Clock clock;
    private final String webAppUrl;
    private final ResidenceLookup residences;

    public ProfileService(MemberRepository members, SocietyService societies, AuditLog audit, Clock clock,
            @Value("${hsp.web-app-url:}") String webAppUrl, ResidenceLookup residences) {
        this.residences = residences;
        this.members = members;
        this.societies = societies;
        this.audit = audit;
        this.clock = clock;
        this.webAppUrl = webAppUrl;
    }

    @Transactional(readOnly = true)
    public MeDto me(CurrentUser user) {
        return toDto(load(user), user);
    }

    /**
     * The welcome step: an invited person confirms the name and the language, and becomes Active (AC-5.6). Refused with
     * INVALID_STATE when the person is not invited, and with CONCURRENT_MODIFICATION when the version is old.
     */
    @Transactional
    public MeDto activate(CurrentUser user, ActivationRequest request) {
        Member member = load(user);
        String name = request.name().trim();
        if (name.length() < 2) {
            throw new ValidationFailedException("Name too short", List.of(FieldViolation.size("name", 2, 100)));
        }
        if (member.getStatus() != MemberStatus.INVITED) {
            throw new HspException(ErrorCode.INVALID_STATE, "Member is not invited");
        }
        member.requireVersion(request.version());
        Person person = member.getPerson();
        person.setName(name);
        person.setLanguage(request.language());
        member.setStatus(MemberStatus.ACTIVE);
        member.setActivatedAt(clock.instant());
        members.saveAndFlush(member);
        audit.record(AuditAction.ACTIVATED, member.getSocietyId(), new AuditLog.Target("member", member.getId()), Map.of());
        // the permissions of an active person differ from those of an invited one
        return toDto(member, new CurrentUser(user.personId(), user.memberId(), user.societyId(), user.sessionId(),
                RolePermissions.of(member.getRoles())));
    }


    /**
     * AC-7.2, 7.4, 7.5: name, email and language of the logged-in person. The member comes from the session, never from
     * the request; the number, roles, flat label, status and society are not in the request type, so they cannot change.
     * Name and email belong to the person, so the version of the membership is raised on purpose (design 5.5).
     */
    @Transactional
    public MeDto update(CurrentUser user, UpdateMeRequest request) {
        String name = request.name() == null ? "" : request.name().trim();
        if (name.length() < 2) {
            throw new ValidationFailedException("Name too short", List.of(FieldViolation.size("name", 2, 100)));
        }
        Member checked = load(user);
        checked.requireVersion(request.version());
        Member member = checked;
        members.forceIncrementVersion(member);
        Person person = member.getPerson();
        person.setName(name);
        // F-025 BR-10: an address is replaced, never removed; a request without one leaves it as it is
        if (request.email() != null && request.email().isBlank() && person.getEmail() != null) {
            throw new ValidationFailedException("An e-mail address cannot be removed", List.of(new FieldViolation("email", "validation.required")));
        }
        EmailAddress.parse(request.email()).ifPresent(person::setEmail);
        person.setLanguage(request.language());
        members.saveAndFlush(member);
        audit.record(AuditAction.PERSON_CHANGED, member.getSocietyId(), new AuditLog.Target("member", member.getId()), Map.of("field", "profile"));
        return toDto(member, user);
    }
    private Member load(CurrentUser user) {
        return members.findById(user.memberId()).orElseThrow(() -> new NotFoundException("Member of the session not found"));
    }

    /** AC-9.6: the labels of the current flats; the old free label while the person is not linked yet. */
    private List<String> flatLabelsOf(Member m) {
        List<String> labels = residences.currentFlatLabels(List.of(m.getId())).getOrDefault(m.getId(), List.of());
        if (labels.isEmpty() && !m.isRolesFollowLinks() && m.getFlatLabel() != null) {
            return List.of(m.getFlatLabel());
        }
        return labels;
    }

    private MeDto toDto(Member m, CurrentUser user) {
        Person p = m.getPerson();
        return new MeDto(m.getId(), p.getId(), p.getName(), p.getMobile().e164(), p.getEmail(), p.getEmail() != null && p.getEmailConfirmedAt() != null, p.getLanguage(),
                new MeDto.SocietyRef(m.getSocietyId(), societies.nameOf(m.getSocietyId())), flatLabelsOf(m),
                m.getRoles().stream().map(Enum::name).sorted().toList(),
                user.permissions().stream().map(Enum::name).sorted().toList(), m.getStatus().name(), webAppUrl, m.getVersion());
    }
}
