package com.hsp.common.db;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.testsupport.UniqueMobiles;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.entity.Person;
import com.hsp.people.repository.MemberRepository;
import com.hsp.people.repository.PersonRepository;
import com.hsp.society.entity.Society;
import com.hsp.society.repository.SocietyRepository;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** AC-1.3, 3.3, 6.8, BR-4: the three tables of V2 through their entities. */
class MemberPersistenceIT extends AbstractIntegrationTest {

    @Autowired SocietyRepository societies;
    @Autowired PersonRepository persons;
    @Autowired MemberRepository members;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired TransactionTemplate tx;
    @Autowired TestLogin login;

    @AfterEach
    void leave() {
        SocietyContext.clear();
    }

    private static MobileNumber randomMobile() {
        return UniqueMobiles.nextNumber();
    }

    /** F-024: a society is made inside its own transaction (the policy of society lets a transaction bound to it insert its own row). */
    private Society society() {
        return login.society();
    }

    /** F-024: a person is visible and changeable only through a membership, so person and membership are saved in ONE transaction of the society. */
    private Member member(Society s, String name, MobileNumber mobile, EnumSet<Role> roles) {
        SocietyContext.set(s.getId());
        return tx.execute(t -> members.save(new Member(persons.save(TestPeople.person(name, mobile)), roles, "A-101", MemberStatus.INVITED, null,
                Instant.now(), Instant.now().plusSeconds(3600))));
    }

    /** A person alone is inserted inside a bound transaction (the insert policy needs one); it has no membership yet. */
    private Person person(Society s, String name, MobileNumber mobile) {
        return SocietyContext.runAs(s.getId(), () -> persons.save(TestPeople.person(name, mobile)));
    }

    @Test
    void rolesRoundTripAsAnArrayAndAreFoundByRole() {
        Society s = society();
        Member saved = member(s, "Asha Test", randomMobile(), EnumSet.of(Role.OWNER, Role.TREASURER));
        assertThat(members.findById(saved.getId()).orElseThrow().getRoles()).containsExactlyInAnyOrder(Role.OWNER, Role.TREASURER);
        assertThat(jdbc.queryForObject("select count(*) from society_member where id = ? and roles @> array['TREASURER']::varchar[]",
                Integer.class, saved.getId())).isEqualTo(1);
        assertThat(saved.getSocietyId()).isEqualTo(s.getId());
        assertThat(saved.getCreatedBy()).isEqualTo("system");
    }

    @Test
    void theMobileNumberIsStoredInOneFormat() {
        Person p = person(society(), "Ravi Test", MobileNumber.of("09123456780"));
        assertThat(jdbc.queryForObject("select mobile from person where id = ?", String.class, p.getId())).isEqualTo("+919123456780");
        assertThat(p.getMobile().masked()).isEqualTo("+91 ******6780");
    }

    @Test
    void oneMobileNumberIsOnePerson() {
        MobileNumber m = randomMobile();
        Society s = society();
        person(s, "First", m);
        assertThatThrownBy(() -> SocietyContext.runAs(s.getId(), () -> persons.saveAndFlush(TestPeople.person("Second", m))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aDeletedPersonFreesTheNumberAndIsInvisible() {
        MobileNumber m = randomMobile();
        // F-024: the person is reached through a membership of the society, so the delete (an UPDATE) can see it
        Society s = society();
        Person first = member(s, "Gone", m, EnumSet.of(Role.OWNER)).getPerson();
        SocietyContext.runAs(s.getId(), () -> {
            persons.delete(first);
            assertThat(persons.findById(first.getId())).isEmpty();
            assertThat(persons.findByMobile(m.e164())).isEmpty();
            assertThat(persons.save(TestPeople.person("Back", m)).getId()).isNotEqualTo(first.getId());
        });
    }

    @Test
    void aPersonHasOneMembershipOnly() {
        Society a = society();
        Society b = society();
        Person p = member(a, "Twice", randomMobile(), EnumSet.of(Role.OWNER)).getPerson();
        SocietyContext.set(b.getId());
        assertThatThrownBy(() -> members.save(new Member(p, EnumSet.of(Role.TENANT), "A-101", MemberStatus.INVITED, null,
                Instant.now(), Instant.now().plusSeconds(3600)))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aMemberWithoutRolesOrWithAnUnknownRoleIsRefusedByTheDatabase() {
        Society s = society();
        Person p = person(s, "NoRole", randomMobile());
        String sql = "insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) "
                + "values (?, ?, now(), 's', now(), 's', ?, ?::varchar[], 'ACTIVE', now())";
        assertThatThrownBy(() -> jdbc.update(sql, UUID.randomUUID(), s.getId(), p.getId(), "{}"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(sql, UUID.randomUUID(), s.getId(), p.getId(), "{SUPER_ADMIN}"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aMemberOfAnUnknownSocietyIsRefusedByTheForeignKey() {
        Person p = person(society(), "Orphan", randomMobile());
        SocietyContext.set(UUID.randomUUID());
        assertThatThrownBy(() -> members.saveAndFlush(new Member(p, EnumSet.of(Role.OWNER), "A-1", MemberStatus.ACTIVE, null, Instant.now(), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void membersOfAnotherSocietyAreInvisible() {
        Society a = society();
        Society b = society();
        Member inA = member(a, "In A", randomMobile(), EnumSet.of(Role.OWNER));
        SocietyContext.set(b.getId());
        assertThat(members.findById(inA.getId())).isEmpty();
        assertThat(members.findAll()).extracting(Member::getId).doesNotContain(inA.getId());
    }

    @Test
    void loginTimesAreWrittenBySqlAndSurviveAnEdit() {
        Society s = society();
        Member m = member(s, "Login", randomMobile(), EnumSet.of(Role.OWNER));
        jdbc.update("update society_member set last_login_at = now(), first_login_at = now() where id = ?", m.getId());
        tx.executeWithoutResult(t -> {
            Member loaded = members.findById(m.getId()).orElseThrow();
            loaded.setFlatLabel("B-202");
        });
        Member after = members.findById(m.getId()).orElseThrow();
        assertThat(after.getFirstLoginAt()).isNotNull();
        assertThat(after.getLastLoginAt()).isNotNull();
        assertThat(after.getFlatLabel()).isEqualTo("B-202");
    }
}
