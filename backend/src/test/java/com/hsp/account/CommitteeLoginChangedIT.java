package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.audit.AuditTrail;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.service.PeopleCommandService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-096 (D-28): the other Society Admins hear of a changed login address or number also when the committee role was taken away shortly before, or is given
 * shortly after. Who, what and whose; never the address or the number; the maker hears nothing; each change is told once.
 */
class CommitteeLoginChangedIT extends AccountTestBase {

    @Autowired PeopleCommandService people;
    @Autowired AuditTrail trail;
    @Autowired TransactionTemplate tx;

    private LoggedIn maker;
    private LoggedIn other;
    private LoggedIn person;

    @BeforeEach
    void society() {
        maker = login.active(Set.of(Role.SOCIETY_ADMIN));
        other = login.active(maker.society(), Set.of(Role.SOCIETY_ADMIN));
        person = login.active(maker.society(), Set.of(Role.OWNER));
        owner.update("update person set name = 'Mala Maker' where id = ?", maker.person().getId());
        owner.update("update person set name = 'Tara Target' where id = ?", person.person().getId());
    }

    /** The bodies of the alerts, the oldest first. */
    private List<String> alerts(LoggedIn in) {
        nts.process(maker.society().getId());
        return nts.inboxOf(in.member().getId()).stream().filter(i -> i.get("type").equals("COMMITTEE_LOGIN_CHANGED")).map(i -> (String) i.get("body")).toList();
    }

    private void roles(LoggedIn by, String roles) throws Exception {
        mvc.perform(put("/api/v1/people/" + person.member().getId()).header("Authorization", sameSession(by).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Tara Target\",\"roles\":[" + roles + "],\"version\":" + version(person) + "}")).andExpect(status().isOk());
    }

    private String address(LoggedIn by) throws Exception {
        String address = fresh("tara");
        adminSets(sameSession(by), person, address).andExpect(status().isOk());
        return address;
    }

    private String number(LoggedIn by) throws Exception {
        String number = TestLogin.randomMobile().e164();
        mvc.perform(put("/api/v1/people/" + person.member().getId() + "/mobile").header("Authorization", sameSession(by).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + number + "\",\"version\":" + version(person) + "}")).andExpect(status().isOk());
        return number;
    }

    /** The society is bound to a transaction. */
    private void in(LoggedIn who, Runnable work) {
        SocietyContext.runAs(who.society().getId(), () -> tx.executeWithoutResult(status -> work.run()));
    }

    /** AC-B096.1: taking the role away first keeps nothing secret. */
    @Test
    void theRoleWasTakenAwayAnHourBefore() throws Exception {
        roles(maker, "\"TREASURER\"");
        clock.advance(Duration.ofDays(20));
        roles(maker, "");
        clock.advance(Duration.ofHours(1));
        String address = address(maker);
        String number = number(maker);
        assertThat(alerts(other)).containsExactlyInAnyOrder("Mala Maker changed the login e-mail address of Tara Target.", "Mala Maker changed the mobile number of Tara Target.")
                .noneMatch(b -> b.contains("@") || b.contains(address) || b.contains(number.substring(3)));
        assertThat(alerts(maker)).as("the one who did it").isEmpty();
        assertThat(alerts(person)).isEmpty();
    }

    /** AC-B096.1: seven days, then the person is a resident like any other. */
    @Test
    void theRoleWasTakenAwayLongAgo() throws Exception {
        roles(maker, "\"TREASURER\"");
        roles(maker, "");
        clock.advance(Duration.ofDays(7).plusSeconds(1));
        address(maker);
        number(maker);
        assertThat(alerts(other)).isEmpty();
    }

    /** AC-B096.2: told when the role is given, once, with the name of the maker although he is no Society Admin any more. */
    @Test
    void theRoleIsGivenTheDayAfter() throws Exception {
        address(maker);
        number(maker);
        assertThat(alerts(other)).as("a plain resident: nobody hears of it").isEmpty();
        clock.advance(Duration.ofDays(1));
        LoggedIn third = login.active(maker.society(), Set.of(Role.SOCIETY_ADMIN));
        owner.update("update society_member set roles = array['TREASURER'] where id = ?", maker.member().getId());
        roles(other, "\"COMMITTEE_MEMBER\"");
        for (LoggedIn a : List.of(other, third)) {
            assertThat(alerts(a)).containsExactlyInAnyOrder("Mala Maker changed the login e-mail address of Tara Target.", "Mala Maker changed the mobile number of Tara Target.");
        }
        assertThat(alerts(maker)).isEmpty();
        // another role, and the same one again: the changes were told already
        roles(other, "\"COMMITTEE_MEMBER\",\"TREASURER\"");
        roles(other, "");
        roles(other, "\"SOCIETY_ADMIN\"");
        assertThat(alerts(other)).hasSize(2);
        assertThat(alerts(third)).hasSize(2);
    }

    /** AC-B096.3: told at the change, not again at the next role; an old change is not told. */
    @Test
    void onceAndNotForAnOldChange() throws Exception {
        address(maker);
        clock.advance(Duration.ofDays(7).plusSeconds(1));
        roles(maker, "\"TREASURER\"");
        assertThat(alerts(other)).isEmpty();
        address(maker);
        assertThat(alerts(other)).hasSize(1);
        roles(maker, "\"TREASURER\",\"COMMITTEE_MEMBER\"");
        assertThat(alerts(other)).hasSize(1);
    }

    /** The operator is named as such, also when the role comes later; his change of a number has no society in its record. */
    @Test
    void theOperatorDidIt() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        try {
            SocietyContext.runAs(maker.society().getId(), () -> {
                people.changeMobile(person.person().getMobile(), TestLogin.randomMobile());
                return null;
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(alerts(other)).isEmpty();
        roles(maker, "\"TREASURER\"");
        assertThat(alerts(other)).containsExactly("The platform operator changed the mobile number of Tara Target.");
        assertThat(alerts(maker)).hasSize(1);
    }

    /** What a person changes himself is his own affair, also when he joins the committee later. */
    @Test
    void anOwnChangeIsNotTold() throws Exception {
        String mine = fresh("mine");
        finish(person, mine, upToTheNewCode(person, mine)).andExpect(status().isOk());
        roles(maker, "\"TREASURER\"");
        assertThat(alerts(other)).isEmpty();
        assertThat(EmailAddress.normalise(storedAddress(person))).isEqualTo(mine);
    }

    /** The two functions answer for the bound society only, and give no address, number or hash. */
    @Test
    void theRecordOfAnotherSocietySaysNothing() throws Exception {
        roles(maker, "\"TREASURER\"");
        address(maker);
        Instant since = clock.instant().minus(Duration.ofDays(1));
        LoggedIn stranger = login.active(Set.of(Role.SOCIETY_ADMIN));
        in(stranger, () -> {
            assertThat(trail.loginChangesByOthers(person.member().getId(), since)).isEmpty();
            assertThat(trail.hadRoleSince(person.member().getId(), List.of("TREASURER"), since)).isFalse();
        });
        in(maker, () -> {
            assertThat(trail.loginChangesByOthers(person.member().getId(), since)).singleElement().satisfies(c -> assertThat(c.byMember()).isEqualTo(maker.member().getId()));
            assertThat(trail.hadRoleSince(person.member().getId(), List.of("TREASURER"), since)).isTrue();
            assertThat(trail.hadRoleSince(person.member().getId(), List.of("COMMITTEE_MEMBER"), since)).isFalse();
        });
        List<Map<String, Object>> columns = owner.queryForList("select pg_get_function_result(p.oid) as r from pg_proc p join pg_namespace n on n.oid = p.pronamespace"
                + " where n.nspname = 'hsp_rls' and p.proname = 'login_changes_by_others'");
        assertThat(columns).singleElement().satisfies(c -> assertThat(c.get("r")).isEqualTo("TABLE(change_id uuid, of_number boolean, by_member uuid, by_operator boolean)"));
    }
}
