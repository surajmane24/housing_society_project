package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Gate G-2, B-098 (AC-B098.1): 240 people with stored texts that are addresses or nearly so, made at random. The number above the list, the people behind it and
 * the state of each person come from the same rule: the one the login uses.
 */
class CannotLogInCountTesterIT extends AbstractIntegrationTest {

    private static final String[] PIECES = {"a", "Z", "9", ".", "..", "-", "_", "+", "@", "@@", " ", "\t", "\n", "\u00a0", "\u200b", "example", "in", ".in", ".i", ".1n", "é", "अ", "\ud83d\ude00",
            "'", "\"", "%", "\\", "$", "^", "(", "|", "*", "xn--p1ai", "a".repeat(63), "a".repeat(64), "."};

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** The edges are not left to chance: spaces and other blanks around a good address, and the length. */
    private static final List<String> EDGES = List.of(" edge1@example.in", "edge2@example.in ", "  edge3@example.in  ", "\tedge4@example.in", "edge5@example.in\n", "\u00a0edge6@example.in",
            "edge7@example.in\u2003", " Edge8@Example.IN ", " edge9@example.in@", "a".repeat(64) + "@example.in", "a".repeat(65) + "@example.in");

    private String text(Random r) {
        if (r.nextInt(3) == 0) {
            return "p" + r.nextInt(100000) + "@example.in";
        }
        StringBuilder s = new StringBuilder(r.nextInt(6) == 0 ? "" : "a" + r.nextInt(1000) + "@example.in");
        for (int i = 0; i < 1 + r.nextInt(3); i++) {
            s.insert(s.isEmpty() ? 0 : s.offsetByCodePoints(0, r.nextInt(s.codePointCount(0, s.length()) + 1)), PIECES[r.nextInt(PIECES.length)]);
        }
        return s.toString();
    }

    @Test
    void theCountTheListAndTheStateFollowTheRuleOfTheLogin() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Random random = new Random(98);
        Map<String, String> textOf = new HashMap<>();
        while (textOf.size() < 240) {
            String text = textOf.size() < EDGES.size() ? EDGES.get(textOf.size()) : text(random);
            if (text.isBlank() || text.length() > 254) {
                continue; // the column holds none of these
            }
            Member m = login.member(admin.society(), Set.of(Role.OWNER), random.nextInt(4) == 0 ? MemberStatus.INVITED : MemberStatus.ACTIVE);
            owner.update("update person set email = ?, email_confirmed_at = case when ? then now() end where id = ?", text, random.nextBoolean(), m.getPersonId());
            textOf.put(m.getId().toString(), text);
        }
        Set<String> cannot = new HashSet<>();
        textOf.forEach((id, text) -> {
            if (EmailAddress.parse(text).isEmpty()) {
                cannot.add(id);
            }
        });
        assertThat(cannot).as("both kinds are there").hasSizeBetween(40, 200);

        int count = JsonPath.read(read(admin, "/api/v1/people/email-summary"), "$.cannotLogIn");
        Set<String> listed = new HashSet<>();
        Set<String> withTheState = new HashSet<>();
        for (int page = 0; page < 5; page++) {
            listed.addAll(JsonPath.<List<String>>read(read(admin, "/api/v1/people?emailState=MISSING&size=100&page=" + page), "$.items[*].id"));
            withTheState.addAll(JsonPath.<List<String>>read(read(admin, "/api/v1/people?size=100&page=" + page), "$.items[?(@.emailState == 'MISSING')].id"));
        }
        assertThat(listed).as("the list behind the count").isEqualTo(cannot);
        assertThat(withTheState).as("the state of each person").isEqualTo(cannot);
        assertThat(count).as("the count").isEqualTo(cannot.size());
    }

    private String read(LoggedIn admin, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", admin.bearer())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
