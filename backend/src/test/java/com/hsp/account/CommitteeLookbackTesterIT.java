package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** Gate G-2, B-096 (AC-B096.1 to .3, D-28): the last minute of the seven days on both sides, several changes by several people, and a role that comes and goes. */
class CommitteeLookbackTesterIT extends AccountTestBase {

    private static final Duration ALMOST_A_WEEK = Duration.ofDays(7).minusMinutes(1);
    private static final Duration A_WEEK_AND_A_MINUTE = Duration.ofDays(7).plusMinutes(1);

    private LoggedIn maya;
    private LoggedIn nita;
    private LoggedIn person;

    @BeforeEach
    void society() {
        maya = login.active(Set.of(Role.SOCIETY_ADMIN));
        nita = login.active(maya.society(), Set.of(Role.SOCIETY_ADMIN));
        person = login.active(maya.society(), Set.of(Role.OWNER));
        owner.update("update person set name = 'Maya Maker' where id = ?", maya.person().getId());
        owner.update("update person set name = 'Nita Maker' where id = ?", nita.person().getId());
        owner.update("update person set name = 'Tara Target' where id = ?", person.person().getId());
    }

    private List<String> alerts(LoggedIn in) {
        nts.process(maya.society().getId());
        return nts.inboxOf(in.member().getId()).stream().filter(i -> i.get("type").equals("COMMITTEE_LOGIN_CHANGED")).map(i -> (String) i.get("body")).toList();
    }

    private void roles(LoggedIn by, String... roles) throws Exception {
        String list = String.join(",", java.util.Arrays.stream(roles).map(r -> "\"" + r + "\"").toList());
        mvc.perform(put("/api/v1/people/" + person.member().getId()).header("Authorization", sameSession(by).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Tara Target\",\"roles\":[" + list + "],\"version\":" + version(person) + "}")).andExpect(status().isOk());
    }

    private void address(LoggedIn by) throws Exception {
        adminSets(sameSession(by), person, fresh("tara")).andExpect(status().isOk());
    }

    private void number(LoggedIn by) throws Exception {
        mvc.perform(put("/api/v1/people/" + person.member().getId() + "/mobile").header("Authorization", sameSession(by).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":" + version(person) + "}")).andExpect(status().isOk());
    }

    private static String of(String who, String what) {
        return who + " Maker changed the " + what + " of Tara Target.";
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void takenAwayAlmostAWeekAgo(boolean within) throws Exception {
        roles(maya, "COMMITTEE_MEMBER");
        clock.advance(Duration.ofDays(30));
        roles(maya);
        clock.advance(within ? ALMOST_A_WEEK : A_WEEK_AND_A_MINUTE);
        address(maya);
        number(maya);
        assertThat(alerts(nita)).containsExactlyInAnyOrder(within ? new String[] {of("Maya", "login e-mail address"), of("Maya", "mobile number")} : new String[0]);
        assertThat(alerts(maya)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void givenAlmostAWeekLater(boolean within) throws Exception {
        address(maya);
        number(maya);
        clock.advance(within ? ALMOST_A_WEEK : A_WEEK_AND_A_MINUTE);
        roles(nita, "TREASURER");
        assertThat(alerts(nita)).containsExactlyInAnyOrder(within ? new String[] {of("Maya", "login e-mail address"), of("Maya", "mobile number")} : new String[0]);
        assertThat(alerts(maya)).isEmpty();
    }

    /** Two makers before the role is given: each of them is told of the change of the other one only, and every change is told once however often the role comes and goes. */
    @Test
    void eachMakerHearsOfTheOther() throws Exception {
        LoggedIn third = login.active(maya.society(), Set.of(Role.SOCIETY_ADMIN));
        address(maya);
        clock.advance(Duration.ofDays(1));
        number(nita);
        clock.advance(Duration.ofDays(1));
        address(nita);
        for (int i = 0; i < 3; i++) {
            roles(third, "TREASURER");
            clock.advance(Duration.ofHours(5));
            roles(third);
        }
        assertThat(alerts(maya)).containsExactlyInAnyOrder(of("Nita", "mobile number"), of("Nita", "login e-mail address"));
        assertThat(alerts(nita)).containsExactly(of("Maya", "login e-mail address"));
        assertThat(alerts(third)).containsExactlyInAnyOrder(of("Maya", "login e-mail address"), of("Nita", "mobile number"), of("Nita", "login e-mail address"));
        // without a role now, but he had one within the seven days: the next change is told as well, once
        address(maya);
        assertThat(alerts(third)).hasSize(4);
        assertThat(alerts(maya)).hasSize(2);
        assertThat(alerts(person)).isEmpty();
    }
}
