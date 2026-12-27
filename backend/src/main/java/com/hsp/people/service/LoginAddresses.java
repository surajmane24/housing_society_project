package com.hsp.people.service;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import com.hsp.people.repository.MemberRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The rules for the address a login code goes to (F-025 BR-11, US-11). The same address may belong to at most {@code
 * hsp.people.max-people-per-email} (4) invited or active people of a society, and a person with a committee role shares his with nobody. Only the
 * own society is looked at (society filter and row-level security), so an answer never says anything about another one (AC-4.7, 11.7), and the
 * texts name no person. Deactivated people do not count; they are checked when they come back (N-8).
 */
@Service
public class LoginAddresses {

    /** What the import has to know about an address that is in use: by how many invited or active people, and whether one has a committee role. */
    public record Use(int people, boolean committee) {
        public static final Use NONE = new Use(0, false);
    }

    private static final int CHUNK = 1000;

    private final MemberRepository members;
    private final int maxPeople;

    public LoginAddresses(MemberRepository members, @Value("${hsp.people.max-people-per-email:4}") int maxPeople) {
        this.members = members;
        this.maxPeople = Math.max(1, maxPeople);
    }

    /**
     * Refuses the address when the person may not have it. Needs the society lock of the change, so that two changes at once cannot both take the
     * last place.
     *
     * @param exceptPersonId the person himself when he exists already, else null
     * @param rolesAfter his roles after the change
     * @param field where the address is in the request; the refusal is shown there
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void check(EmailAddress address, UUID exceptPersonId, Set<Role> rolesAfter, String field) {
        refusal(address.normalised(), exceptPersonId, rolesAfter).ifPresent(code -> {
            throw new HspException(code, "The sharing rules refuse the e-mail address", List.of(new FieldViolation(field, fieldKey(code))));
        });
    }

    /**
     * The same rules for the address a person has already, when his roles change or he comes back (AC-11.3, N-8). There is no address field on
     * those screens, so the refusal names no field. A person without an address passes.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkStored(Member member, Set<Role> rolesAfter) {
        String stored = member.getPerson().getEmail();
        if (stored == null) {
            return;
        }
        refusal(EmailAddress.normalise(stored), member.getPersonId(), rolesAfter).ifPresent(code -> {
            throw new HspException(code, "The sharing rules refuse the change");
        });
    }

    private Optional<ErrorCode> refusal(String normalised, UUID exceptPersonId, Set<Role> rolesAfter) {
        List<Member> others = members.findLiveByEmailIn(List.of(normalised)).stream().filter(m -> !m.getPersonId().equals(exceptPersonId)).toList();
        return refusal(new Use(others.size(), others.stream().anyMatch(m -> hasCommitteeRole(m.getRoles()))), 1, hasCommitteeRole(rolesAfter));
    }

    /**
     * BR-11 for {@code newPeople} (one or more) who want an address with the given use by others.
     *
     * @param committee one of the new people has a committee role
     */
    public Optional<ErrorCode> refusal(Use others, int newPeople, boolean committee) {
        if (others.committee() || committee && others.people() + newPeople > 1) {
            return Optional.of(ErrorCode.EMAIL_COMMITTEE_SHARED);
        }
        return others.people() + newPeople > maxPeople ? Optional.of(ErrorCode.EMAIL_SHARE_LIMIT) : Optional.empty();
    }

    /** The use of these addresses ({@link EmailAddress#normalised()}) in this society; an address of nobody is absent. */
    @Transactional(readOnly = true)
    public Map<String, Use> uses(Collection<String> normalised) {
        Map<String, Use> out = new HashMap<>();
        List<String> all = List.copyOf(Set.copyOf(normalised));
        for (int from = 0; from < all.size(); from += CHUNK) {
            for (Member m : members.findLiveByEmailIn(all.subList(from, Math.min(all.size(), from + CHUNK)))) {
                out.merge(EmailAddress.normalise(m.getPerson().getEmail()), new Use(1, hasCommitteeRole(m.getRoles())),
                        (a, b) -> new Use(a.people() + b.people(), a.committee() || b.committee()));
            }
        }
        return out;
    }

    public int maxPeople() {
        return maxPeople;
    }

    static boolean hasCommitteeRole(Set<Role> roles) {
        return roles.stream().anyMatch(r -> !r.isResident());
    }

    private static String fieldKey(ErrorCode code) {
        return code == ErrorCode.EMAIL_SHARE_LIMIT ? "validation.emailShareLimit" : "validation.emailCommitteeShared";
    }
}
