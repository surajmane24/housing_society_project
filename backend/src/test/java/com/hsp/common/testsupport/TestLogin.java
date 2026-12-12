package com.hsp.common.testsupport;

import com.hsp.auth.service.AccessTokenService;
import com.hsp.auth.store.SessionStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import com.hsp.society.entity.Society;
import com.hsp.society.repository.SocietyRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * Test helper: makes a society, a person with a membership and a logged-in session, without the code step. Use a new
 * random number per call, because all tests share one database (trap 8). Not for production code.
 */
@Component
public class TestLogin {

    /** A person who is logged in: ids and the ready {@code Authorization} header value. */
    public record LoggedIn(Society society, Person person, Member member, UUID sessionId, String bearer) {}

    private final SocietyRepository societies;
    private final PersonRepository persons;
    private final MemberRepository members;
    private final SessionStore sessions;
    private final AccessTokenService tokens;
    private final Clock clock;

    public TestLogin(SocietyRepository societies, PersonRepository persons, MemberRepository members,
            SessionStore sessions, AccessTokenService tokens, Clock clock) {
        this.societies = societies;
        this.persons = persons;
        this.members = members;
        this.sessions = sessions;
        this.tokens = tokens;
        this.clock = clock;
    }

    public static MobileNumber randomMobile() {
        return MobileNumber.of("9" + String.format("%09d", ThreadLocalRandom.current().nextLong(1_000_000_000L)));
    }

    public static String randomAddress() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return "10." + r.nextInt(256) + "." + r.nextInt(256) + "." + (1 + r.nextInt(254));
    }

    public Society society() {
        return societies.save(new Society("Test Society " + UUID.randomUUID().toString().substring(0, 8)));
    }

    public Member member(Society society, Set<Role> roles, MemberStatus status) {
        return member(society, randomMobile(), "Test Person", roles, status);
    }

    public Member member(Society society, MobileNumber mobile, String name, Set<Role> roles, MemberStatus status) {
        Person person = persons.save(new Person(name, mobile));
        boolean resident = roles.stream().anyMatch(Role::isResident);
        var now = clock.instant();
        return SocietyContext.runAs(society.getId(), () -> members.save(new Member(person, EnumSet.copyOf(roles),
                resident ? "A-101" : null, status, null, now, status == MemberStatus.INVITED ? now.plus(Duration.ofDays(30)) : null)));
    }

    /** A session for the member and the matching access token, as the login would have made them. */
    public LoggedIn login(Member member, String client) {
        UUID sessionId = UUID.randomUUID();
        var now = clock.instant();
        sessions.insert(sessionId, member.getPersonId(), member.getId(), member.getSocietyId(), client, now, now.plus(Duration.ofDays(90)));
        return new LoggedIn(null, member.getPerson(), member, sessionId, "Bearer " + tokens.issue(member.getPersonId(), sessionId));
    }

    /** Society, person with the roles, active, logged in on web. */
    public LoggedIn active(Set<Role> roles) {
        Society society = society();
        LoggedIn in = login(member(society, roles, MemberStatus.ACTIVE), "WEB");
        return new LoggedIn(society, in.person(), in.member(), in.sessionId(), in.bearer());
    }

    public LoggedIn active(Society society, Set<Role> roles) {
        LoggedIn in = login(member(society, roles, MemberStatus.ACTIVE), "WEB");
        return new LoggedIn(society, in.person(), in.member(), in.sessionId(), in.bearer());
    }
}
